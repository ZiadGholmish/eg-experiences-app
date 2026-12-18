package eg.seero.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.account.PersonName
import eg.seero.core.common.phone.MobileProblem
import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.auth.data.AuthRepository
import eg.seero.feature.auth.data.ProfileDraft
import eg.seero.feature.auth.data.ProfilePrompt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class CompleteProfileUiState(
    /** The ask the sheet answers; null: no sheet. */
    val prompt: ProfilePrompt? = null,
    /** As typed; the phone is normalised only to check and to send. */
    val name: String = "",
    val phone: String = "",
    /** Off until the first Save; then every edit re-checks (handoff §2: "on Save, then live"). */
    val checked: Boolean = false,
    val saving: Boolean = false,
    val error: AppError? = null,
    /**
     * A save just went through (M3-M8b): the sheet is gone and "Your profile is saved" shows as a snackbar
     * until [CompleteProfileViewModel.savedShown]. Outlives the ask itself, which closes at once.
     */
    val saved: Boolean = false,
) {
    /** GAP-M1: only what the account lacks is shown, checked and sent. */
    val askName: Boolean get() = prompt?.askName ?: true
    val askPhone: Boolean get() = prompt?.askPhone ?: true

    val nameInvalid: Boolean get() = checked && askName && !PersonName.isValid(name)
    val phoneProblem: MobileProblem?
        get() = if (checked && askPhone) PhoneNumbers.mobileProblem(PhoneNumbers.normalizeMobile(phone)) else null
    val digits: Int get() = PhoneNumbers.normalizeMobile(phone).length
}

/**
 * "Complete your profile" (M3-M0b, handoff §2): the modal sheet shown after a sign-in that came back
 * without a name or phone, over whatever screen is showing. The name is prefilled from the provider.
 * Save checks the name (2–60) and the Egyptian mobile ([PhoneNumbers]) first, then sends them
 * normalised; Later closes it, and checkout asks again.
 *
 * GAP-M1 (user 2026-12-18): only the fields the account lacks ([ProfilePrompt.askName], [ProfilePrompt.askPhone]) are
 * shown, checked and sent; checkout's sign-in prefills them with the booking's contact.
 *
 * Follows the repository's app-wide [AuthRepository.profilePrompt]: a new ask starts the form over.
 */
internal class CompleteProfileViewModel(
    private val repository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CompleteProfileUiState())
    val uiState: StateFlow<CompleteProfileUiState> = _uiState.asStateFlow()

    // Drafts this sheet wrote itself. Their echo through the repository arrives a frame later, after more
    // typing; applying it would put older text back into the field, losing letters and throwing the cursor
    // to the start. Only a draft typed in another sheet (another iOS tab) is taken over.
    private val ownDrafts = mutableSetOf<ProfileDraft>()

    init {
        // The ask and its draft are the repository's, so every sheet (one per iOS tab root, each with its
        // own long-lived view model) shows the same text, whichever tab it was typed in (review R3-1).
        combine(repository.profilePrompt, repository.profileDraft) { prompt, draft -> prompt to draft }
            .onEach { (prompt, draft) ->
                _uiState.update { state ->
                    when {
                        // The ask closing keeps a snackbar that is still showing.
                        prompt == null -> {
                            ownDrafts.clear()
                            CompleteProfileUiState(saved = state.saved)
                        }
                        // A new ask starts the form over.
                        prompt != state.prompt -> {
                            ownDrafts.clear()
                            CompleteProfileUiState(
                                prompt = prompt,
                                name = draft?.name ?: prompt.name,
                                phone = draft?.phone ?: PhoneNumbers.normalizeMobile(prompt.phone),
                                saved = state.saved,
                            )
                        }
                        draft != null && draft !in ownDrafts -> {
                            ownDrafts.clear()
                            state.copy(name = draft.name, phone = draft.phone)
                        }
                        else -> state
                    }
                }
            }.launchIn(viewModelScope)
        // The session ended while asking (a refused refresh, a deletion): the ask and what was typed go
        // with it, never to be shown to the next account (review R3-2).
        repository.session
            .onEach { if (it is SessionState.SignedOut) repository.closeProfilePrompt() }
            .launchIn(viewModelScope)
    }

    fun setName(name: String) {
        _uiState.update { it.copy(name = name, error = null) }
        keepDraft()
    }

    fun setPhone(phone: String) {
        _uiState.update { it.copy(phone = phone, error = null) }
        keepDraft()
    }

    private fun keepDraft() {
        val state = _uiState.value
        if (state.prompt != null) {
            val draft = ProfileDraft(state.name, state.phone)
            ownDrafts += draft
            repository.setProfileDraft(draft)
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.saving || state.prompt == null) return
        val checked = state.copy(checked = true)
        _uiState.value = checked
        if (checked.nameInvalid || checked.phoneProblem != null) return
        _uiState.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result =
                repository.updateProfile(
                    name = PersonName.clean(state.name).takeIf { state.askName },
                    phone = PhoneNumbers.normalizeMobile(state.phone).takeIf { state.askPhone },
                )
            when (result) {
                is AppResult.Success -> {
                    // Flagged before the ask closes, so the reset that follows the closing keeps it.
                    _uiState.update { it.copy(saved = true) }
                    repository.closeProfilePrompt()
                }
                is AppResult.Failure -> _uiState.update { it.copy(saving = false, error = result.error) }
            }
        }
    }

    /** The "saved" snackbar has gone (timed out, or its host left the screen). */
    fun savedShown() {
        _uiState.update { it.copy(saved = false) }
    }

    /** "Later" (or the sheet swiped away): signed in without the details; checkout asks again. */
    fun later() {
        if (_uiState.value.saving) return
        repository.closeProfilePrompt()
    }
}
