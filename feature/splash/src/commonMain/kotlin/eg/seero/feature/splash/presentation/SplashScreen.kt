package eg.seero.feature.splash.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eg.seero.core.designsystem.components.SeeroLogoMark
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.app_name
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Held only long enough for the stored language to load, so the first real
 * screen is already in the right script and direction. It is not a brand
 * animation with a fixed duration.
 *
 * Since LOGO-M1 it continues the system's launch screen: the same mark, size and ground (the brand teal in every
 * theme), centred in the whole window as the launch screen centres it. Read out as the app's name.
 */
@Composable
internal fun SplashScreen(
    onReady: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready by rememberUpdatedState(onReady)
    LaunchedEffect(Unit) {
        delay(MINIMUM_VISIBLE_MILLIS)
        ready()
    }

    Box(
        modifier = modifier.fillMaxSize().background(SeeroTheme.colors.logoGround),
        contentAlignment = Alignment.Center,
    ) {
        SeeroLogoMark(contentDescription = stringResource(Res.string.app_name))
    }
}

/** Short enough not to be felt, long enough to avoid a one-frame flash. */
private const val MINIMUM_VISIBLE_MILLIS = 450L
