package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.hostworkspace.data.GroupInviteLink
import eg.seero.feature.hostworkspace.data.HostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.outcomeUnclear
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Why a group-link action did not go through (MW2-M1), from the error's code and reason only. */
internal sealed interface GroupLinkProblem {
    /** Not a WhatsApp group invite link: the app's own check, or the server's VALIDATION_FAILED. */
    data object Invalid : GroupLinkProblem

    /** "Paste" found no text on the clipboard. */
    data object NothingToPaste : GroupLinkProblem

    /** DEPARTURE_NOT_OPEN: the date was called off or has run; the manifest is read again. */
    data object NotOpen : GroupLinkProblem

    /** RATE_LIMITED: [at] from `retryAfter` (null when the server gave none). */
    data class TooSoon(
        val at: Instant?,
    ) : GroupLinkProblem

    /** CONFLICT NO_GROUP_LINK on a send: the link was removed meanwhile (another device); nothing was sent. */
    data object NoLink : GroupLinkProblem

    /** A send without a clear answer: "Try again" sends the same key, so nobody gets the link twice. */
    data object NoAnswer : GroupLinkProblem

    data class Other(
        val error: AppError,
    ) : GroupLinkProblem
}

/** The sheet where the host pastes the invite link: a first one, or one that replaces the date's link. */
internal data class GroupLinkEditor(
    val input: String = "",
    /** The date has a link already: saving another means it must be sent again. */
    val replacing: Boolean = false,
    val checked: Boolean = false,
    val saving: Boolean = false,
    val problem: GroupLinkProblem? = null,
) {
    /** The link as the server would store it; null while [input] is not one. */
    val canonical: String? get() = GroupInviteLink.canonical(input)
}

/** The confirm sheet before the date's link is removed. */
internal data class GroupLinkRemoval(
    val removing: Boolean = false,
    val problem: GroupLinkProblem? = null,
)

/** The group-link card's state (MW2-M1); the link itself is the manifest's (`HostDeparture.groupLink`). */
internal data class GroupLinkUi(
    val editor: GroupLinkEditor? = null,
    val removal: GroupLinkRemoval? = null,
    val sending: Boolean = false,
    val sendProblem: GroupLinkProblem? = null,
)

/** The date [GroupLinkFlows] works on ([id]) and how it hands the manifest back: a new one to [show], or a [reload]. */
internal class ManifestHooks(
    val id: String,
    val show: (HostDepartureDto) -> Unit,
    val reload: () -> Unit,
)

/**
 * The WhatsApp group link of one of the host's dates (MW2-M1, `setGroupLink` / `removeGroupLink` / `sendGroupLink`),
 * kept apart from [HostDepartureViewModel] so the manifest's own flows stay readable; it writes into the same one UI
 * state. The rules (the web's MW2-W1 and M5-M5's boarding):
 *
 * - **Save** sends nothing; a different link is a new one nobody has been sent, so the sheet says it must be sent again.
 *   The app checks the link like the server before asking; the same link again is no change and asks nothing.
 * - **Send** takes one `Idempotency-Key` per press. After no clear answer the key is kept, and the host's "Try again"
 *   sends it again (the server then answers what it answered first and sends nothing twice); any clear answer drops
 *   it. Never retried on its own. The manifest is read again after every send, so the counts and the per-traveller
 *   "queued" marks are the server's.
 * - **Remove** asks first, works on any date (the server allows it), and reads the manifest again.
 */
internal class GroupLinkFlows(
    private val repository: HostWorkspaceRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<HostDepartureUiState>,
    private val clock: Clock,
    private val newKey: () -> String,
    private val manifest: ManifestHooks,
) {
    /** The key of the send that ended without a clear answer: what "Try again" sends. */
    private var sendKey: String? = null

    // ---------- save / replace ----------

    fun openEditor() {
        val current = state.value
        if (!current.open) return
        update { it.copy(editor = GroupLinkEditor(replacing = current.departure?.groupLink != null)) }
    }

    fun onInput(value: String) = updateEditor { if (it.saving) it else it.copy(input = value.take(INPUT_MAX), problem = null) }

    /** What "Paste" read from the clipboard ([text] null or blank: nothing there to paste; the field is kept). */
    fun onPasted(text: String?) =
        updateEditor {
            when {
                it.saving -> it
                text.isNullOrBlank() -> it.copy(problem = GroupLinkProblem.NothingToPaste)
                else -> it.copy(input = text.trim().take(INPUT_MAX), problem = null)
            }
        }

    fun closeEditor() {
        if (state.value.groupLink.editor
                ?.saving == true
        ) {
            return
        }
        update { it.copy(editor = null) }
    }

    fun save() {
        val editor = state.value.groupLink.editor ?: return
        if (editor.saving) return
        val link = editor.canonical
        if (link == null) {
            updateEditor { it.copy(checked = true, problem = GroupLinkProblem.Invalid) }
            return
        }
        // The same link again changes nothing on the server (who was sent it stands): nothing to ask.
        if (link ==
            state.value.departure
                ?.groupLink
                ?.url
        ) {
            update { it.copy(editor = null) }
            return
        }
        updateEditor { it.copy(checked = true, saving = true, problem = null) }
        scope.launch {
            when (val result = repository.setGroupLink(manifest.id, link)) {
                is AppResult.Success -> {
                    // A new link is a new send: a kept "Try again" key would replay the old link's answer and send nothing.
                    sendKey = null
                    state.update {
                        it.copy(
                            groupLink = it.groupLink.copy(editor = null, sendProblem = null),
                            notice = ManifestNotice.GroupLinkSaved(replaced = editor.replacing),
                        )
                    }
                    manifest.show(result.data)
                }
                is AppResult.Failure -> {
                    val problem = result.error.groupLinkProblem()
                    updateEditor { it.copy(saving = false, problem = problem) }
                    if (problem != GroupLinkProblem.Invalid) manifest.reload()
                }
            }
        }
    }

    // ---------- remove ----------

    fun openRemoval() {
        if (state.value.departure?.groupLink == null) return
        update { it.copy(removal = GroupLinkRemoval()) }
    }

    fun closeRemoval() {
        if (state.value.groupLink.removal
                ?.removing == true
        ) {
            return
        }
        update { it.copy(removal = null) }
    }

    fun confirmRemoval() {
        val removal = state.value.groupLink.removal ?: return
        if (removal.removing) return
        update { it.copy(removal = removal.copy(removing = true, problem = null)) }
        scope.launch {
            when (val result = repository.removeGroupLink(manifest.id)) {
                is AppResult.Success -> {
                    sendKey = null
                    state.update {
                        it.copy(groupLink = it.groupLink.copy(removal = null, sendProblem = null), notice = ManifestNotice.GroupLinkRemoved)
                    }
                }
                is AppResult.Failure -> {
                    val problem = result.error.groupLinkProblem()
                    update { it.copy(removal = it.removal?.copy(removing = false, problem = problem)) }
                }
            }
            manifest.reload()
        }
    }

    // ---------- send ----------

    /** "Send to all" (a new key), or "Try again" after no answer (the same key). */
    fun send() {
        val current = state.value
        if (!current.open || current.departure?.groupLink == null || current.groupLink.sending) return
        val key = sendKey ?: newKey().also { sendKey = it }
        update { it.copy(sending = true, sendProblem = null) }
        scope.launch {
            when (val result = repository.sendGroupLink(manifest.id, key)) {
                is AppResult.Success -> {
                    sendKey = null
                    val receipt = result.data
                    state.update {
                        it.copy(
                            groupLink = it.groupLink.copy(sending = false),
                            notice = ManifestNotice.GroupLinkSent(receipt.sentTo, receipt.alreadySent, receipt.unreachable),
                        )
                    }
                }
                is AppResult.Failure -> {
                    val problem = result.error.sendProblem()
                    if (problem != GroupLinkProblem.NoAnswer) sendKey = null
                    update { it.copy(sending = false, sendProblem = problem) }
                }
            }
            manifest.reload()
        }
    }

    fun dismissSendProblem() {
        // A dismissed "no answer" is the end of that press: the next one is a new key.
        if (state.value.groupLink.sending) return
        sendKey = null
        update { it.copy(sendProblem = null) }
    }

    // ---------- internals ----------

    private fun update(change: (GroupLinkUi) -> GroupLinkUi) = state.update { it.copy(groupLink = change(it.groupLink)) }

    private fun updateEditor(change: (GroupLinkEditor) -> GroupLinkEditor) =
        update { ui ->
            ui.editor?.let { ui.copy(editor = change(it)) }
                ?: ui
        }

    private fun AppError.groupLinkProblem(): GroupLinkProblem {
        val api = this as? AppError.Api ?: return GroupLinkProblem.Other(this)
        return when (api.code) {
            ApiErrorCodes.VALIDATION_FAILED -> GroupLinkProblem.Invalid
            ApiErrorCodes.DEPARTURE_NOT_OPEN -> GroupLinkProblem.NotOpen
            ApiErrorCodes.RATE_LIMITED -> GroupLinkProblem.TooSoon(api.retryAfterSeconds?.let { clock.now() + it.seconds })
            else -> GroupLinkProblem.Other(this)
        }
    }

    private fun AppError.sendProblem(): GroupLinkProblem {
        val api = this as? AppError.Api
        return when {
            // Another request had this key (it never should: one per press): nothing was sent by this one.
            api?.reason == ApiErrorReasons.IDEMPOTENCY_KEY_REUSED -> GroupLinkProblem.Other(this)
            api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.NO_GROUP_LINK -> GroupLinkProblem.NoLink
            outcomeUnclear() -> GroupLinkProblem.NoAnswer
            // VALIDATION_FAILED on a send is about the key, not a link the host can fix.
            api?.code == ApiErrorCodes.VALIDATION_FAILED -> GroupLinkProblem.Other(this)
            else -> groupLinkProblem()
        }
    }

    private companion object {
        /** Room past the contract's 200 so a long paste still shows (and is refused) rather than being cut silently. */
        const val INPUT_MAX = GroupInviteLink.MAX_INPUT * 2
    }
}
