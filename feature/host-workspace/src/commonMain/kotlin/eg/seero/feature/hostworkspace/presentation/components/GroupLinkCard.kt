package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_dismiss
import eg.seero.core.localization.generated.resources.host_group_add
import eg.seero.core.localization.generated.resources.host_group_all_sent
import eg.seero.core.localization.generated.resources.host_group_auto_note
import eg.seero.core.localization.generated.resources.host_group_change_note
import eg.seero.core.localization.generated.resources.host_group_closed
import eg.seero.core.localization.generated.resources.host_group_intro
import eg.seero.core.localization.generated.resources.host_group_no_phone
import eg.seero.core.localization.generated.resources.host_group_nobody
import eg.seero.core.localization.generated.resources.host_group_queued_at
import eg.seero.core.localization.generated.resources.host_group_queued_of
import eg.seero.core.localization.generated.resources.host_group_remove
import eg.seero.core.localization.generated.resources.host_group_replace
import eg.seero.core.localization.generated.resources.host_group_saved_at
import eg.seero.core.localization.generated.resources.host_group_send_cta
import eg.seero.core.localization.generated.resources.host_group_title
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostGroupLinkDto
import eg.seero.feature.hostworkspace.presentation.GroupLinkProblem
import eg.seero.feature.hostworkspace.presentation.GroupLinkUi
import eg.seero.feature.hostworkspace.presentation.HostOutlinedButton
import eg.seero.feature.hostworkspace.presentation.groupLinkProblemText
import eg.seero.feature.hostworkspace.presentation.parseInstant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** What the WhatsApp group card's buttons do (MW2-M1), all the view model's. */
internal class GroupLinkCardActions(
    val onAdd: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

/**
 * The date's WhatsApp group (MW2-M1, the web's MW2-W1 card): with no link, a two-line card (what it is for, "Add
 * link" beside the title, so the travellers stay in view); with
 * one, the link (left to right), when it was saved and how many bookings it is on its way to, "Send to all" with the
 * bookings not sent it yet, and Replace / Remove. All buttons are outlined: the manifest's coral is the broadcast's.
 * A called-off or completed date shows its link with Remove only (the server takes nothing else then), and no card when
 * it has none. "On its way" and "queued", never "received": the server knows a message left, not that it arrived.
 */
@Composable
internal fun GroupLinkCard(
    departure: HostDepartureDto,
    ui: GroupLinkUi,
    actions: GroupLinkCardActions,
    modifier: Modifier = Modifier,
) {
    val link = departure.groupLink
    val open = departure.status == HostDepartureStatus.OPEN
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md)
                .testTag(GROUP_CARD_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Icon(
                SeeroIcons.Chat.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
            Text(
                stringResource(Res.string.host_group_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // No link yet: the card stays two lines high, so who is on the bus stays in view (the manifest's point).
            if (link == null) CardTextButton(stringResource(Res.string.host_group_add), actions.onAdd, GROUP_ADD_TAG)
        }
        if (link == null) {
            // A send refused with NO_GROUP_LINK (removed on another device) is said here, where the link was.
            ui.sendProblem?.let { SendProblem(groupLinkProblemText(it), actions.onDismissProblem) }
            Note(stringResource(Res.string.host_group_intro))
            return@Column
        }
        LinkFacts(link, departure.bookings.size)
        if (open) {
            SendPart(departure, ui, actions)
        } else {
            Note(stringResource(Res.string.host_group_closed))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            if (open) CardTextButton(stringResource(Res.string.host_group_replace), actions.onAdd, GROUP_REPLACE_TAG)
            CardTextButton(
                stringResource(Res.string.host_group_remove),
                actions.onRemove,
                GROUP_REMOVE_TAG,
                MaterialTheme.colorScheme.error,
            )
        }
        if (open) Note(stringResource(Res.string.host_group_change_note))
    }
}

/** The link as saved (one left-to-right line), when, and how many of the date's bookings it is on its way to. */
@Composable
private fun LinkFacts(
    link: HostGroupLinkDto,
    bookings: Int,
) = Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
    Text(
        text = link.url,
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().testTag(GROUP_URL_TAG),
    )
    parseInstant(link.setAt)?.let { Note(stringResource(Res.string.host_group_saved_at, cairoMoment(it))) }
    if (bookings > 0) {
        Text(
            pluralStringResource(Res.plurals.host_group_queued_of, bookings, link.sentCount, bookings),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(GROUP_COUNT_TAG),
        )
    }
}

/**
 * "Send to all (N not sent yet)", N the bookings with a phone and no `groupLinkSentAt` (a hint: the server counts again
 * and answers how many it queued). After no answer the button is "Try again" with the same key; a problem is said above it.
 */
@Composable
private fun SendPart(
    departure: HostDepartureDto,
    ui: GroupLinkUi,
    actions: GroupLinkCardActions,
) = Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
    val pending = departure.bookings.count { it.groupLinkSentAt == null && it.phone != null }
    // Not sent and no phone (an erased guest): the server counts them unreachable, so they are said apart, never as sent.
    val noPhone = departure.bookings.count { it.groupLinkSentAt == null && it.phone == null }
    ui.sendProblem?.let { SendProblem(groupLinkProblemText(it), actions.onDismissProblem) }
    val retry = ui.sendProblem == GroupLinkProblem.NoAnswer
    when {
        departure.bookings.isEmpty() -> Note(stringResource(Res.string.host_group_nobody))
        pending == 0 && !retry && noPhone == 0 -> Note(stringResource(Res.string.host_group_all_sent))
        pending == 0 && !retry -> Unit
        else ->
            HostOutlinedButton(
                text = if (retry) stringResource(Res.string.action_retry) else stringResource(Res.string.host_group_send_cta, pending),
                onClick = actions.onSend,
                enabled = !ui.sending,
                leadingIcon = SeeroIcons.Chat,
                modifier = Modifier.testTag(GROUP_SEND_TAG),
            )
    }
    if (noPhone > 0) {
        Text(
            pluralStringResource(Res.plurals.host_group_no_phone, noPhone, noPhone),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(GROUP_NO_PHONE_TAG),
        )
    }
    Note(stringResource(Res.string.host_group_auto_note))
}

@Composable
private fun SendProblem(
    text: String,
    onDismiss: () -> Unit,
) {
    val content = MaterialTheme.colorScheme.onErrorContainer
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(start = SeeroSpacing.md, top = SeeroSpacing.xs, bottom = SeeroSpacing.xs)
                .semantics { liveRegion = LiveRegionMode.Assertive }
                .testTag(GROUP_PROBLEM_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = content, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.Close.outlined(),
                contentDescription = stringResource(Res.string.host_dismiss),
                tint = content,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
        }
    }
}

@Composable
private fun CardTextButton(
    text: String,
    onClick: () -> Unit,
    tag: String,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(tag)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * A traveller's "Group link queued 19 Nov · 20:16" (MW2-M1, `groupLinkSentAt`, Cairo date and time: a link queued on an
 * earlier day must not read as today): in words, on the neutral ground, so it never reads as the green "Boarded" or as delivered.
 */
@Composable
internal fun GroupLinkQueued(
    at: Instant,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        modifier =
            modifier
                .clip(SeeroTheme.shapes.full)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs)
                .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            SeeroIcons.Chat.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(
            text = stringResource(Res.string.host_group_queued_at, cairoMoment(at)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal const val GROUP_CARD_TAG = "host_group_card"
internal const val GROUP_ADD_TAG = "host_group_add"
internal const val GROUP_URL_TAG = "host_group_url"
internal const val GROUP_COUNT_TAG = "host_group_count"
internal const val GROUP_SEND_TAG = "host_group_send"
internal const val GROUP_REPLACE_TAG = "host_group_replace"
internal const val GROUP_REMOVE_TAG = "host_group_remove"
internal const val GROUP_PROBLEM_TAG = "host_group_problem"
internal const val GROUP_NO_PHONE_TAG = "host_group_no_phone"
