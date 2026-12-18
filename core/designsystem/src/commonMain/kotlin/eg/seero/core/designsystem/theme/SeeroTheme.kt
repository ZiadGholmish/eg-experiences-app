package eg.seero.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

enum class SeeroLocale(
    val tag: String,
    val direction: LayoutDirection,
) {
    Arabic("ar-EG", LayoutDirection.Rtl),
    English("en", LayoutDirection.Ltr),
    ;

    val isArabic get() = this == Arabic
}

internal val LocalSeeroLocale = staticCompositionLocalOf { SeeroLocale.Arabic }

/**
 * Wrap every screen in this. Changing [theme] or [locale] re-themes / re-flows the whole app —
 * screens must only read `MaterialTheme.*` and `SeeroTheme.*`, never literals.
 *
 * [locale] defaults to Arabic because Arabic is the product's default; the app root must still
 * pass the stored language, or English users get RTL and the Arabic face.
 *
 * [reducedMotion] is the platform's reduce-motion setting by default (M4-M6); tests pass it to pin
 * either way. Read it through `SeeroTheme.reducedMotion`, or animate through `seeroTween`.
 *
 * [theme] is the Lake Burullus light theme by default. The app root passes [SeeroThemeName.Dark] when
 * the person picked Dark in Profile → Appearance, or System with the phone in dark mode (M3-M0b, user
 * decision 2026-10-14: dark is opt-in). Tests pass a theme to pin either.
 */
@Composable
fun SeeroTheme(
    locale: SeeroLocale = SeeroLocale.Arabic,
    theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    reducedMotion: Boolean = systemReducesMotion(),
    content: @Composable () -> Unit,
) {
    val colors = seeroColorTheme(theme)
    val family = seeroFontFamily(locale)
    val shapes = SeeroShapes()
    // One loading-shimmer clock for everything under this theme (M3-M14, SeeroShimmer.kt). It asks
    // for frames only while a placeholder is on screen.
    val shimmer = remember { SeeroShimmerClock() }
    LaunchedEffect(shimmer, reducedMotion) { shimmer.run(reducedMotion) }
    CompositionLocalProvider(
        LocalSeeroLocale provides locale,
        LocalLayoutDirection provides locale.direction,
        LocalSeeroColors provides colors.extended,
        LocalSeeroType provides seeroExtendedType(family, locale.isArabic),
        LocalSeeroShapes provides shapes,
        LocalSeeroReducedMotion provides reducedMotion,
        LocalSeeroShimmerClock provides shimmer,
    ) {
        MaterialTheme(
            colorScheme = colors.scheme,
            typography = seeroTypography(family, locale.isArabic),
            shapes = shapes.toMaterial(),
            content = content,
        )
    }
}

/** `SeeroTheme.colors.success`, `SeeroTheme.shapes.card`, `SeeroTheme.type.overline` … */
object SeeroTheme {
    val colors: SeeroExtendedColors
        @Composable @ReadOnlyComposable
        get() = LocalSeeroColors.current
    val type: SeeroExtendedType
        @Composable @ReadOnlyComposable
        get() = LocalSeeroType.current
    val shapes: SeeroShapes
        @Composable @ReadOnlyComposable
        get() = LocalSeeroShapes.current
    val locale: SeeroLocale
        @Composable @ReadOnlyComposable
        get() = LocalSeeroLocale.current
    val spacing = SeeroSpacing
    val motion = SeeroMotion
}
