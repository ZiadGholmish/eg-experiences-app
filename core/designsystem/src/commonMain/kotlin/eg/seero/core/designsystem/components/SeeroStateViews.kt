package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.error_offline_body
import eg.seero.core.localization.generated.resources.error_offline_title
import org.jetbrains.compose.resources.stringResource

/*
 * Full-screen loading / error / empty states. Not in the handoff; kept from the provisional
 * `Eg*View`s (every screen uses them) with the same signatures, rebuilt on Seero tokens.
 */

@Composable
fun SeeroLoadingView(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Failure state with one way out.
 *
 * [onRetry] is nullable because not every failure is retryable — a
 * serialization error means the contract moved and retrying just fails again.
 *
 * With [art] or [title] (M6-M4) it is the illustrated state, as the handoff's centred states: the picture,
 * the title, [message] under it, and "Try again" as the screen's one primary action (coral). Without them it
 * stays the plain line and text button every other failure shows.
 */
@Composable
fun SeeroErrorView(
    message: String,
    retryLabel: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    title: String? = null,
    art: (@Composable () -> Unit)? = null,
) {
    if (title != null || art != null) {
        IllustratedError(message, retryLabel, modifier, onRetry, title, art)
        return
    }
    Column(
        modifier = modifier.fillMaxSize().padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry, modifier = Modifier.wrapContentWidth()) {
                Text(
                    text = retryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * No route to the server (M6-M4, user 2026-11-17): the traveller looking out from a paper boat, "No connection",
 * what to check, and "Try again". Only for a network failure (`AppError.isOffline` in core:localization); every
 * other failure keeps the plain [SeeroErrorView], whose message says what went wrong.
 *
 * [ground] is what the page under it is, so the picture's `surface` parts (the lifebuoy's light bands) match it:
 * `Background` on the app's off-white pages (Home, the lists, the trip page, booking, My trips), `Surface` on the white
 * ones (Alerts, settings forms, host mode, the map's panel).
 */
@Composable
fun SeeroNoConnectionView(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    ground: SeeroLottie.Ground = SeeroLottie.Ground.Surface,
) = SeeroErrorView(
    message = stringResource(Res.string.error_offline_body),
    retryLabel = stringResource(Res.string.action_retry),
    modifier = modifier.testTag(SEERO_NO_CONNECTION_TAG),
    onRetry = onRetry,
    title = stringResource(Res.string.error_offline_title),
    art = { SeeroNoConnectionArt(ground = ground) },
)

/**
 * [SeeroNoConnectionView]'s picture, on its own for a screen that lays out its own state (Alerts): a loop while
 * on screen, its still frame under reduced motion, and the cloud-off disc if the file cannot be read.
 */
@Suppress(
    // The modifier is used twice but applied once: SeeroLottie draws `fallback` instead of its own box (never inside it), so
    // either the player or the disc takes the caller's modifier, never both.
    "ModifierReused",
    "ModifierNotUsedAtRoot",
)
@Composable
fun SeeroNoConnectionArt(
    modifier: Modifier = Modifier,
    ground: SeeroLottie.Ground = SeeroLottie.Ground.Surface,
) {
    SeeroLottie(
        modifier = modifier.width(SeeroSize.lottieScene),
        props = SeeroLottie.Props(SeeroLottie.Animation.NoConnection, playback = SeeroLottie.Playback.Loop, ground = ground),
        // The player draws the fallback in place of its own box, so the disc keeps the picture's box itself.
        fallback = { CloudOffDisc(modifier.width(SeeroSize.lottieScene).aspectRatio(SeeroLottie.Animation.NoConnection.aspectRatio)) },
    )
}

/** For tests: a [SeeroNoConnectionView] on screen. */
const val SEERO_NO_CONNECTION_TAG = "seero_no_connection"

/** The still picture when the animation's file cannot be read: Alerts' error disc before M6-M4. */
@Composable
private fun CloudOffDisc(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(SeeroSize.stateDisc)
                    .clip(SeeroTheme.shapes.full)
                    .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                SeeroIcons.CloudOff.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(SeeroSize.iconState),
            )
        }
    }
}

@Composable
private fun IllustratedError(
    message: String,
    retryLabel: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)?,
    title: String?,
    art: (@Composable () -> Unit)?,
) {
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        // On a page (a bounded height) it scrolls, so "Try again" stays reachable when the picture, two lines and the
        // button outgrow a short window (landscape, large text, under Home's bar). A paged list shows it as a lazy item,
        // with no height to fill, where a nested vertical scroll cannot be measured: there it takes its own height.
        val scroll =
            if (constraints.hasBoundedHeight) Modifier.verticalScroll(scrollState).heightIn(min = maxHeight) else Modifier
        IllustratedErrorColumn(message, retryLabel, onRetry, title, art, Modifier.fillMaxWidth().then(scroll))
    }
}

@Composable
private fun IllustratedErrorColumn(
    message: String,
    retryLabel: String,
    onRetry: (() -> Unit)?,
    title: String?,
    art: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        art?.invoke()
        Column(
            modifier = Modifier.widthIn(max = SeeroSize.stateTextMaxWidth),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) {
                SeeroPrimaryButton(
                    text = retryLabel,
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth().padding(top = SeeroSpacing.md),
                )
            }
        }
    }
}

/**
 * Nothing to show, said in one line; [art] (M3-M8b: a looping [SeeroLottie]) goes above it, when given.
 */
@Composable
fun SeeroEmptyView(
    message: String,
    modifier: Modifier = Modifier,
    art: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        art?.invoke()
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
