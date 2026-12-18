package eg.seero.feature.notifications.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.push_prompt_allow
import eg.seero.core.localization.generated.resources.push_prompt_body
import eg.seero.core.localization.generated.resources.push_prompt_hold_body
import eg.seero.core.localization.generated.resources.push_prompt_hold_point_time
import eg.seero.core.localization.generated.resources.push_prompt_hold_title
import eg.seero.core.localization.generated.resources.push_prompt_not_now
import eg.seero.core.localization.generated.resources.push_prompt_point_first
import eg.seero.core.localization.generated.resources.push_prompt_point_no_ads
import eg.seero.core.localization.generated.resources.push_prompt_title
import eg.seero.feature.notifications.data.PushPermissions
import eg.seero.feature.notifications.data.rememberPushPermissions
import eg.seero.feature.notifications.navigation.PushPromptReason
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The push pre-prompt (M3-M5, handoff §3) for one waiting-list join: decides whether to ask, shows the sheet if so,
 * and calls [onDone] once it is answered or not needed. The screen that placed it removes it then.
 */
@Composable
internal fun PushPromptSheet(
    onDone: () -> Unit,
    reason: PushPromptReason = PushPromptReason.WaitingList,
    viewModel: PushPromptViewModel = koinViewModel { parametersOf(reason) },
    permissions: PushPermissions = rememberPushPermissions(),
) {
    // One decision per placement: the screen places the sheet again for its next join.
    LaunchedEffect(viewModel, permissions) { viewModel.offer(permissions) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state) {
        if (state == PushPromptUiState.Done) {
            viewModel.finished()
            done()
        }
    }
    if (state == PushPromptUiState.Showing) {
        SeeroBottomSheet(
            props = props(reason, onAllow = { viewModel.allow(permissions) }, onNotNow = viewModel::notNow),
            header = { BellDisc() },
        ) { PushPromptBody(reason) }
    }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun PushPromptContent(
    reason: PushPromptReason = PushPromptReason.WaitingList,
    onAllow: () -> Unit = {},
    onNotNow: () -> Unit = {},
) {
    SeeroBottomSheetContent(props(reason, onAllow, onNotNow), header = { BellDisc() }) { PushPromptBody(reason) }
}

/**
 * "Yes, notify me" is the sheet's step (coral); "Not now" the way out. Swiping the sheet away or tapping the scrim is
 * "Not now" too: the person chose not to answer, and it counts towards the two after which the app stops asking.
 */
@Composable
private fun props(
    reason: PushPromptReason,
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
) = SeeroBottomSheet.Props(
    title =
        stringResource(
            when (reason) {
                PushPromptReason.WaitingList -> Res.string.push_prompt_title
                PushPromptReason.HoldReminder -> Res.string.push_prompt_hold_title
            },
        ),
    onDismiss = onNotNow,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.push_prompt_allow),
                onClick = onAllow,
                testTag = PUSH_PROMPT_ALLOW_TAG,
            ),
        ),
    cancel =
        SeeroBottomSheet.Action(
            text = stringResource(Res.string.push_prompt_not_now),
            onClick = onNotNow,
            testTag = PUSH_PROMPT_NOT_NOW_TAG,
        ),
)

/** The prototype's 56px `notifications_active` disc, above the title (M3-M5 review #6). */
@Composable
private fun BellDisc() {
    val c = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(SeeroSize.sheetDisc).clip(SeeroTheme.shapes.full).background(c.primaryContainer),
    ) {
        Icon(
            SeeroIcons.NotificationsActive.filled(),
            contentDescription = null,
            tint = c.onPrimaryContainer,
            modifier = Modifier.size(SeeroSize.iconSheet),
        )
    }
}

/**
 * The prototype's sheet under its title: the promise, then why it matters (no seat is held, first to
 * book gets it) and what it will never be (ads).
 */
@Composable
private fun ColumnScope.PushPromptBody(reason: PushPromptReason) {
    val body =
        when (reason) {
            PushPromptReason.WaitingList -> Res.string.push_prompt_body
            PushPromptReason.HoldReminder -> Res.string.push_prompt_hold_body
        }
    Text(
        text = stringResource(body),
        style = MaterialTheme.typography.bodyLarge,
        color = SeeroTheme.colors.onSurfaceSecondary,
    )
    when (reason) {
        PushPromptReason.WaitingList -> Point(SeeroIcons.Bolt, stringResource(Res.string.push_prompt_point_first))
        // Under a live hold "the seat isn't held for you" would be wrong: the point is the time left (M3-M7).
        PushPromptReason.HoldReminder -> Point(SeeroIcons.Timer, stringResource(Res.string.push_prompt_hold_point_time))
    }
    Point(SeeroIcons.DoNotDisturbOn, stringResource(Res.string.push_prompt_point_no_ads))
}

@Composable
private fun Point(
    icon: SeeroIcons,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
    }
}

internal const val PUSH_PROMPT_ALLOW_TAG = "push_prompt_allow"
internal const val PUSH_PROMPT_NOT_NOW_TAG = "push_prompt_not_now"
