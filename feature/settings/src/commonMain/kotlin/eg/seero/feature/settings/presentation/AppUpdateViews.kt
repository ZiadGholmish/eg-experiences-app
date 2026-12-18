package eg.seero.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.update_offer_action
import eg.seero.core.localization.generated.resources.update_offer_body
import eg.seero.core.localization.generated.resources.update_offer_dismiss
import eg.seero.core.localization.generated.resources.update_offer_title
import eg.seero.core.localization.generated.resources.update_ready_action
import eg.seero.core.localization.generated.resources.update_ready_body
import eg.seero.core.localization.generated.resources.update_ready_title
import eg.seero.core.localization.generated.resources.update_required_action
import eg.seero.core.localization.generated.resources.update_required_body
import eg.seero.core.localization.generated.resources.update_required_tickets
import eg.seero.core.localization.generated.resources.update_required_tickets_hint
import eg.seero.core.localization.generated.resources.update_required_title
import eg.seero.feature.settings.data.AppUpdateState
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The forced update (MU-M1) while this build is below the server's minimum; nothing otherwise. Full screen over
 * whatever is under it, which it keeps from being touched.
 */
@Composable
internal fun UpdateRequiredGate(
    onMyTickets: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppUpdateViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val required = state.update as? AppUpdateState.Required ?: return
    val updater = rememberStoreUpdater()
    // Each time the screen comes back to the front, an immediate update Play had started goes on (Android).
    LifecycleResumeEffect(updater) {
        updater.resumeInterrupted()
        onPauseOrDispose { }
    }
    UpdateRequiredScreen(
        onUpdate = { updater.update(immediate = true, storeUrl = required.storeUrl) },
        onMyTickets = onMyTickets,
        modifier = modifier,
    )
}

/**
 * The offered update's banner (MU-M1), once per version, and Android's "ready, restart" once a flexible update has
 * downloaded; nothing otherwise. Never while the update is forced (the full screen says it).
 */
@Composable
internal fun UpdateOfferBanner(
    modifier: Modifier = Modifier,
    viewModel: AppUpdateViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updater = rememberStoreUpdater()
    val offered = state.update as? AppUpdateState.Offered
    when {
        state.update is AppUpdateState.Required -> Unit
        updater.downloaded -> UpdateBanner(kind = UpdateBannerKind.Ready, onAction = updater::install, modifier = modifier)
        offered != null ->
            UpdateBanner(
                kind = UpdateBannerKind.Offer,
                onAction = {
                    viewModel.answerOffer(offered.version)
                    updater.update(immediate = false, storeUrl = offered.storeUrl)
                },
                onDismiss = { viewModel.answerOffer(offered.version) },
                modifier = modifier,
            )
    }
}

/**
 * "Time to update Seero": the sail in a disc, why, the store button (the screen's one coral action) and "My tickets",
 * which opens My trips so a traveller on the trip day still reaches the ticket kept on the phone. No design in the
 * handoff: laid out as the app's other centred states (`SeeroErrorView`'s illustrated one).
 */
@Composable
internal fun UpdateRequiredScreen(
    onUpdate: () -> Unit,
    onMyTickets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A Surface takes every touch, so nothing under the screen can be reached around it.
    Surface(modifier = modifier.fillMaxSize().testTag(UPDATE_REQUIRED_TAG), color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = SeeroSize.stateTextMaxWidth).padding(SeeroSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(SeeroSize.stateDisc)
                            .clip(SeeroTheme.shapes.full)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        SeeroIcons.Sailing.outlined(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(SeeroSize.iconState),
                    )
                }
                Text(
                    text = stringResource(Res.string.update_required_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(Res.string.update_required_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                SeeroPrimaryButton(
                    text = stringResource(Res.string.update_required_action),
                    onClick = onUpdate,
                    modifier = Modifier.fillMaxWidth().padding(top = SeeroSpacing.md).testTag(UPDATE_REQUIRED_ACTION_TAG),
                )
                SeeroSecondaryButton(
                    props =
                        SeeroSecondaryButton.Props(
                            text = stringResource(Res.string.update_required_tickets),
                            onClick = onMyTickets,
                            testTag = UPDATE_REQUIRED_TICKETS_TAG,
                        ),
                )
                Text(
                    text = stringResource(Res.string.update_required_tickets_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Which banner: a new version on offer, or (Android) one downloaded and waiting for a restart. */
internal enum class UpdateBannerKind { Offer, Ready }

/**
 * The offered update (MU-M1): a floating card over the bottom of a tab's root, above the bar. "Update" in `primary`, not
 * coral: the screen under it keeps its own one step forward. A live region, so a screen reader says it when it appears.
 */
@Composable
internal fun UpdateBanner(
    kind: UpdateBannerKind,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    val offer = kind == UpdateBannerKind.Offer
    SeeroCard(modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(UPDATE_BANNER_TAG)) {
        Row(
            modifier = Modifier.padding(start = SeeroSpacing.lg, end = SeeroSpacing.lg, top = SeeroSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            Icon(
                SeeroIcons.Smartphone.outlined(),
                // The title says it.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
            Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    text = stringResource(if (offer) Res.string.update_offer_title else Res.string.update_ready_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(if (offer) Res.string.update_offer_body else Res.string.update_ready_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = SeeroSpacing.sm),
            horizontalArrangement = Arrangement.End,
        ) {
            if (onDismiss != null) {
                TextButton(onClick = onDismiss, modifier = Modifier.testTag(UPDATE_BANNER_DISMISS_TAG)) {
                    Text(
                        stringResource(Res.string.update_offer_dismiss),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(onClick = onAction, modifier = Modifier.testTag(UPDATE_BANNER_ACTION_TAG)) {
                Text(
                    stringResource(if (offer) Res.string.update_offer_action else Res.string.update_ready_action),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

internal const val UPDATE_REQUIRED_TAG = "update_required"
internal const val UPDATE_REQUIRED_ACTION_TAG = "update_required_action"
internal const val UPDATE_REQUIRED_TICKETS_TAG = "update_required_tickets"
internal const val UPDATE_BANNER_TAG = "update_banner"
internal const val UPDATE_BANNER_ACTION_TAG = "update_banner_action"
internal const val UPDATE_BANNER_DISMISS_TAG = "update_banner_dismiss"
