package eg.seero.feature.auth.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.account_name_invalid
import eg.seero.core.localization.generated.resources.account_phone_placeholder
import eg.seero.core.localization.generated.resources.auth_profile_body
import eg.seero.core.localization.generated.resources.auth_profile_body_name
import eg.seero.core.localization.generated.resources.auth_profile_body_phone
import eg.seero.core.localization.generated.resources.auth_profile_later
import eg.seero.core.localization.generated.resources.auth_profile_later_note
import eg.seero.core.localization.generated.resources.auth_profile_name
import eg.seero.core.localization.generated.resources.auth_profile_name_from
import eg.seero.core.localization.generated.resources.auth_profile_phone
import eg.seero.core.localization.generated.resources.auth_profile_save
import eg.seero.core.localization.generated.resources.auth_profile_saved
import eg.seero.core.localization.generated.resources.auth_profile_title
import eg.seero.core.localization.generated.resources.edit_saving
import eg.seero.core.localization.generated.resources.provider_apple
import eg.seero.core.localization.generated.resources.provider_google
import eg.seero.core.localization.localizedMessage
import eg.seero.core.localization.mobileDigitsCounter
import eg.seero.feature.auth.model.AuthProvider
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * "Complete your profile" as a modal bottom sheet (M3-M0b, handoff §2; it replaces M3-M0's full-screen
 * step): shown over whatever screen is up after a sign-in without a name or phone. Draws nothing while
 * nothing is asked. A [SeeroBottomSheet] (review R4-3): Save is the coral step, Later the way out, and
 * swiping it away is Later too, except while saving (the sheet stays to show the answer).
 */
@Composable
internal fun CompleteProfileSheet(viewModel: CompleteProfileViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Before the early return: the sheet has closed by the time the snackbar shows.
    if (state.saved) SavedSnackbarHost(onShown = viewModel::savedShown)
    if (state.prompt == null) return
    val actions =
        CompleteProfileActions(
            onName = viewModel::setName,
            onPhone = viewModel::setPhone,
            onSave = viewModel::save,
            onLater = viewModel::later,
        )
    SeeroBottomSheet(props = sheetProps(state, actions)) { CompleteProfileForm(state, actions) }
}

internal class CompleteProfileActions(
    val onName: (String) -> Unit = {},
    val onPhone: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onLater: () -> Unit = {},
)

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun CompleteProfileContent(
    state: CompleteProfileUiState,
    actions: CompleteProfileActions,
) {
    SeeroBottomSheetContent(sheetProps(state, actions)) { CompleteProfileForm(state, actions) }
}

@Composable
private fun sheetProps(
    state: CompleteProfileUiState,
    actions: CompleteProfileActions,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.auth_profile_title),
    onDismiss = actions.onLater,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(if (state.saving) Res.string.edit_saving else Res.string.auth_profile_save),
                onClick = actions.onSave,
                loading = state.saving,
                testTag = PROFILE_SAVE_TAG,
            ),
        ),
    cancel =
        SeeroBottomSheet.Action(
            text = stringResource(Res.string.auth_profile_later),
            onClick = actions.onLater,
            enabled = !state.saving,
        ),
    dismissible = !state.saving,
    footnote = stringResource(Res.string.auth_profile_later_note),
)

/** The `how_to_reg` disc, why, the name (prefilled) and the mobile (each only if the account lacks it), and an error if the save failed. */
@Composable
private fun ColumnScope.CompleteProfileForm(
    state: CompleteProfileUiState,
    actions: CompleteProfileActions,
) {
    val c = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(SeeroSize.avatar).clip(SeeroTheme.shapes.full).background(c.primaryContainer),
    ) {
        Icon(
            SeeroIcons.HowToReg.filled(),
            contentDescription = null,
            tint = c.onPrimaryContainer,
            modifier = Modifier.size(SeeroSize.iconNav),
        )
    }
    Text(
        text =
            stringResource(
                when {
                    // GAP-M1: the why names only what is asked.
                    !state.askPhone -> Res.string.auth_profile_body_name
                    !state.askName -> Res.string.auth_profile_body_phone
                    else -> Res.string.auth_profile_body
                },
            ),
        style = MaterialTheme.typography.bodyLarge,
        color = SeeroTheme.colors.onSurfaceSecondary,
    )
    if (state.askName) NameField(state, actions)
    if (state.askPhone) PhoneField(state, actions)
    state.error?.let { error ->
        Text(
            text = error.localizedMessage(),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

@Composable
private fun NameField(
    state: CompleteProfileUiState,
    actions: CompleteProfileActions,
) {
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.auth_profile_name),
                value = state.name,
                onValueChange = actions.onName,
                enabled = !state.saving,
                // Only for the account's own name: a booking's (GAP-M1) did not come from the provider.
                support =
                    state.prompt
                        ?.takeIf { it.nameFromAccount }
                        ?.provider
                        ?.let { stringResource(Res.string.auth_profile_name_from, it.providerName()) },
                error = if (state.nameInvalid) stringResource(Res.string.account_name_invalid) else null,
                keyboard = SeeroFormField.Keyboard.Name,
                // The last field asked: Done saves.
                imeAction = if (state.askPhone) ImeAction.Next else ImeAction.Done,
                onImeAction = if (state.askPhone) ({}) else actions.onSave,
                testTag = PROFILE_NAME_TAG,
            ),
    )
}

@Composable
private fun PhoneField(
    state: CompleteProfileUiState,
    actions: CompleteProfileActions,
) {
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.auth_profile_phone),
                value = state.phone,
                onValueChange = actions.onPhone,
                enabled = !state.saving,
                leadingIcon = SeeroIcons.Smartphone,
                placeholder = stringResource(Res.string.account_phone_placeholder),
                counter = if (state.checked) mobileDigitsCounter(state.digits) else null,
                error = state.phoneProblem?.localizedMessage(),
                leftToRight = true,
                keyboard = SeeroFormField.Keyboard.Phone,
                imeAction = ImeAction.Done,
                onImeAction = actions.onSave,
                testTag = PROFILE_PHONE_TAG,
            ),
    )
}

/**
 * "Your profile is saved" (M3-M8b, user decision 2026-10-25): the sheet closes at once on a good Save, and
 * this snackbar says so over whatever screen is under it, placed like the app's error snackbar. [onShown]
 * once it has gone; only then, as Profile's "Saved" (M3-M0b review #1): clearing the flag first would
 * cancel `showSnackbar`, which takes the snackbar away.
 */
@Composable
private fun SavedSnackbarHost(onShown: () -> Unit) {
    val hostState = remember { SnackbarHostState() }
    val text = stringResource(Res.string.auth_profile_saved)
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(hostState) {
        try {
            hostState.showSnackbar(text)
        } finally {
            currentOnShown()
        }
    }
    Box(Modifier.fillMaxSize()) {
        SnackbarHost(
            hostState = hostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(SeeroSpacing.gutter),
        ) { ProfileSavedSnackbar() }
    }
}

/**
 * The snackbar itself: the success check drawn in once (reduced motion: its last frame), then the line.
 * Decorative check: the line says it. Split out for the screenshot tests.
 */
@Composable
internal fun ProfileSavedSnackbar(modifier: Modifier = Modifier) {
    Snackbar(
        modifier = modifier,
        shape = SeeroTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeeroLottie(
                modifier = Modifier.width(SeeroSize.lottieInline),
                // On the snackbar's own ground: the gap round the disc and the tick take its colour.
                props = SeeroLottie.Props(SeeroLottie.Animation.SuccessCheck, ground = SeeroLottie.Ground.InverseSurface),
            )
            Text(stringResource(Res.string.auth_profile_saved), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The provider's own name for a `providers` entry ("From your Google account"). */
@Composable
internal fun String.providerName(): String =
    when (this) {
        AuthProvider.Apple.wire -> stringResource(Res.string.provider_apple)
        else -> stringResource(Res.string.provider_google)
    }

internal const val PROFILE_NAME_TAG = "profile_name"
internal const val PROFILE_PHONE_TAG = "profile_phone"
internal const val PROFILE_SAVE_TAG = "profile_save"
