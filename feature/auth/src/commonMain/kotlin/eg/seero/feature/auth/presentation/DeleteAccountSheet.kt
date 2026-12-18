package eg.seero.feature.auth.presentation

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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.auth_delete_body
import eg.seero.core.localization.generated.resources.auth_delete_cancel
import eg.seero.core.localization.generated.resources.auth_delete_confirm
import eg.seero.core.localization.generated.resources.auth_delete_gone
import eg.seero.core.localization.generated.resources.auth_delete_host
import eg.seero.core.localization.generated.resources.auth_delete_kept
import eg.seero.core.localization.generated.resources.auth_delete_title
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.auth.data.rememberProviderSignIn
import eg.seero.feature.auth.model.AuthProvider
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * "Delete your account?" (M3-M0; Apple requires account deletion in the app), as a bottom sheet since
 * M3-M0b (user decision 2026-10-14: sheets instead of dialogs). Profile places it through
 * `DeleteAccountSheetSlot`, so the Apple re-authentication stays in this feature. [onDismiss] when kept,
 * swiped away, or once the account is deleted (the session is then signed out and Profile follows it).
 */
@Suppress(
    // ViewModelForwarding reads `SideEffect(viewModel)` below as handing the view model on; it is only the effect's key.
    "ViewModelForwarding",
)
@Composable
internal fun DeleteAccountSheet(
    onDismiss: () -> Unit,
    viewModel: DeleteAccountViewModel = koinViewModel(),
) {
    // The view model lives as long as the screen that places the sheet: each opening starts afresh.
    // Synchronous, so a keyed SideEffect (Compose 1.12) rather than a coroutine (Compose audit L9).
    SideEffect(viewModel) { viewModel.reset() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val providerSignIn = rememberProviderSignIn()
    RunsProviderRequest(state.request, providerSignIn, viewModel::onProviderResult)

    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(state.done) { if (state.done) dismiss() }

    val appleAvailable = AuthProvider.Apple in providerSignIn.providers
    SeeroBottomSheet(
        props = props(state, onConfirm = { viewModel.confirm(appleAvailable) }, onCancel = onDismiss),
    ) { DeleteAccountBody(state) }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun DeleteAccountContent(
    state: DeleteAccountUiState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    SeeroBottomSheetContent(props(state, onConfirm, onCancel)) { DeleteAccountBody(state) }
}

/**
 * The handoff's delete confirm (§2): "Delete account" filled `errorStrong` (coral means go forward),
 * then "Keep account", which takes the default focus so a stray Enter keeps it.
 */
@Composable
private fun props(
    state: DeleteAccountUiState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.auth_delete_title),
    onDismiss = onCancel,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.auth_delete_confirm),
                style = SeeroBottomSheet.Action.Style.Destructive,
                onClick = onConfirm,
                loading = state.deleting,
                testTag = DELETE_CONFIRM_TAG,
            ),
        ),
    cancel =
        SeeroBottomSheet.Action(
            text = stringResource(Res.string.auth_delete_cancel),
            onClick = onCancel,
            enabled = !state.deleting,
            testTag = DELETE_CANCEL_TAG,
        ),
    // Stays up while deleting: it closes when done, or shows why not (review R4-2).
    dismissible = !state.deleting,
)

/** The `delete` disc, "This can't be undone.", what goes and what stays, and an error if there is one. */
@Composable
private fun ColumnScope.DeleteAccountBody(state: DeleteAccountUiState) {
    val c = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(SeeroSize.touchTarget).clip(SeeroTheme.shapes.full).background(c.errorContainer),
    ) {
        Icon(
            SeeroIcons.Delete.outlined(),
            contentDescription = null,
            tint = c.onErrorContainer,
            modifier = Modifier.size(SeeroSize.iconNav),
        )
    }
    Text(text = stringResource(Res.string.auth_delete_body), style = MaterialTheme.typography.labelLarge, color = c.onErrorContainer)
    Fact(SeeroIcons.PersonRemove, c.onErrorContainer, stringResource(Res.string.auth_delete_gone))
    Fact(SeeroIcons.ConfirmationNumber, c.primary, stringResource(Res.string.auth_delete_kept))
    state.error?.let { error ->
        Text(
            text = deleteErrorText(error),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

/** One line of what deleting does: an icon in its colour, then the sentence. */
@Composable
private fun Fact(
    icon: SeeroIcons,
    tint: Color,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Icon(icon.outlined(), contentDescription = null, tint = tint, modifier = Modifier.size(SeeroSize.iconMedium))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
    }
}

/** CONFLICT: the account is also a host's sign-in, removed through the back-office (openapi `deleteMe`). */
@Composable
private fun deleteErrorText(error: AppError): String =
    if ((error as? AppError.Api)?.code == ApiErrorCodes.CONFLICT) {
        stringResource(Res.string.auth_delete_host)
    } else {
        error.localizedMessage()
    }

internal const val DELETE_CONFIRM_TAG = "delete_account_confirm"
internal const val DELETE_CANCEL_TAG = "delete_account_cancel"
