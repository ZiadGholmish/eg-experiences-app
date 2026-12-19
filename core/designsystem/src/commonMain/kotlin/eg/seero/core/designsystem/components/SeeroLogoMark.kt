package eg.seero.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eg.seero.core.designsystem.generated.resources.Res
import eg.seero.core.designsystem.generated.resources.seero_logo_mark
import eg.seero.core.designsystem.theme.SeeroSize
import org.jetbrains.compose.resources.painterResource

/**
 * The Seero mark, "The Route" (LOGO-M1), in its own colours (off-white route, amber stop): drawn on
 * `SeeroTheme.colors.logoGround` only. An [Image], not an `Icon`, so the stop keeps its amber. In the design system
 * because the drawable is the brand's and this module's resources are internal; its one caller is the splash route.
 */
@Composable
fun SeeroLogoMark(
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(Res.drawable.seero_logo_mark),
        contentDescription = contentDescription,
        modifier = modifier.size(SeeroSize.logoSplash),
    )
}
