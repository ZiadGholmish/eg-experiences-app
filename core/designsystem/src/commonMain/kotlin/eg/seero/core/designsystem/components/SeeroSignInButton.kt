package eg.seero.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import eg.seero.core.designsystem.generated.resources.Res
import eg.seero.core.designsystem.generated.resources.ic_brand_apple
import eg.seero.core.designsystem.generated.resources.ic_brand_google
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroBrandColors
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.a11y_busy
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eg.seero.core.localization.generated.resources.Res as Strings

/**
 * "Continue with Apple" / "Continue with Google" (M3-M0), drawn to each provider's own rules rather
 * than the app's: Apple's black button with the white Apple mark (Human Interface Guidelines, Sign in
 * with Apple), Google's white button with a grey border and the four-colour "G" (Google's sign-in
 * branding guidelines). Since M3-M0b their colours are tokens.json's `brand` values
 * (`SeeroTheme.colors.brand`, `--seero-brand-*`), which follow dark mode (Google's dark button, Apple's
 * white one) and no Seero theme. The labels are the platform's own face, as both guidelines ask (Google:
 * Roboto Medium 14, Android's default; Apple: the system font, iOS's default).
 *
 * Callers: the sign-in sheet, Profile signed out and the Alerts tab signed out (M3-M0b). Equal width and
 * height for both, as both guidelines ask when shown together. The label is the caller's (localised),
 * so the component holds no copy.
 */
interface SeeroSignInButton {
    enum class Provider { Apple, Google }

    @Immutable
    data class Props(
        val provider: Provider,
        val text: String,
        val loading: Boolean = false,
        val enabled: Boolean = true,
        val onClick: () -> Unit = {},
    )
}

@Composable
fun SeeroSignInButton(
    modifier: Modifier = Modifier,
    props: SeeroSignInButton.Props,
) {
    val look = props.provider.look(SeeroTheme.colors.brand)
    val shape = SeeroTheme.shapes.full
    val busy = stringResource(Strings.string.a11y_busy)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clip(shape)
                .background(look.background)
                .then(look.border?.let { Modifier.border(SeeroBorder.hairline, it, shape) } ?: Modifier)
                .clickable(enabled = props.enabled && !props.loading, role = Role.Button, onClick = props.onClick)
                .then(if (props.loading) Modifier.semantics { stateDescription = busy } else Modifier)
                .padding(horizontal = SeeroSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm, Alignment.CenterHorizontally),
    ) {
        Box(Modifier.size(SeeroSize.iconMedium), contentAlignment = Alignment.Center) {
            when {
                props.loading ->
                    CircularProgressIndicator(
                        modifier = Modifier.size(SeeroSize.iconSmall),
                        color = look.content,
                        strokeWidth = SeeroBorder.selected,
                    )
                props.provider == SeeroSignInButton.Provider.Google ->
                    // The "G" keeps its own colours: never tinted.
                    Image(
                        painterResource(Res.drawable.ic_brand_google),
                        contentDescription = null,
                        modifier = Modifier.size(SeeroSize.iconSmall),
                    )
                else ->
                    Icon(
                        painterResource(Res.drawable.ic_brand_apple),
                        contentDescription = null,
                        tint = look.content,
                        modifier = Modifier.size(SeeroSize.iconMedium),
                    )
            }
        }
        Text(text = props.text, style = look.label, color = look.content, maxLines = 1)
    }
}

private class ProviderLook(
    val background: Color,
    val content: Color,
    val label: TextStyle,
    val border: Color? = null,
)

/** The providers' own colours and label faces (see [SeeroSignInButton]). */
private fun SeeroSignInButton.Provider.look(brand: SeeroBrandColors): ProviderLook =
    when (this) {
        SeeroSignInButton.Provider.Apple ->
            ProviderLook(background = brand.appleSurface, content = brand.appleText, label = APPLE_LABEL)
        SeeroSignInButton.Provider.Google ->
            ProviderLook(background = brand.googleSurface, content = brand.googleText, label = GOOGLE_LABEL, border = brand.googleOutline)
    }

/** tokens.json `brand.google.font`: Roboto Medium 14/20 (Android's default face). */
private val GOOGLE_LABEL = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)

/** The prototype's Apple label: the system face, 600 15px (`--seero-brand-apple-font`). */
private val APPLE_LABEL = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)

/**
 * The provider's own mark, small, in front of the provider line on Profile (M3-M0b, handoff §2): the
 * four-colour "G" as it is, the Apple mark in the text colour. Silent for screen readers (the line says
 * the provider's name).
 */
@Composable
fun SeeroProviderMark(
    provider: SeeroSignInButton.Provider,
    modifier: Modifier = Modifier,
) {
    when (provider) {
        SeeroSignInButton.Provider.Google ->
            Image(painterResource(Res.drawable.ic_brand_google), contentDescription = null, modifier = modifier.size(SeeroSize.iconSmall))
        SeeroSignInButton.Provider.Apple ->
            Icon(
                painterResource(Res.drawable.ic_brand_apple),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = modifier.size(SeeroSize.iconSmall),
            )
    }
}
