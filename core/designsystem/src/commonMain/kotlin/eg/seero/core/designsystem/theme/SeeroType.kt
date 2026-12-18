package eg.seero.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * Mirrors `sys.typescale` in tokens.json. Sizes, weights and tracking come from there; line
 * heights tokens.json leaves open come from the handoff port. Font files: see SeeroFonts.kt.
 */

/** Product-specific styles beyond the M3 Typography slots. */
@Immutable
data class SeeroExtendedType(
    /** 40 / 800 — the booking reference. */
    val display: TextStyle,
    /** 10.5 / 600 / +0.1em, uppercase in English only (see [overlineCase]). */
    val overline: TextStyle,
    /** 17 / 800 — prices, with tabular figures. */
    val price: TextStyle,
    /** 19 / 800 / -0.02em — the "Seero" wordmark in Home's app bar (HANDOFF Home, M4-M1). */
    val wordmark: TextStyle,
)

private const val MAX_FONT_WEIGHT = 900
private const val WEIGHT_STEP = 100

/** Arabic leading is looser than Latin by this much (README: body 1.65 → 1.8 in Arabic). */
private const val ARABIC_EXTRA_LEADING = 0.15f

/**
 * Arabic rules, from the design: one weight heavier at display/headline sizes,
 * looser leading, no letter-spacing, no uppercase.
 */
private fun FontWeight.heavier(): FontWeight = FontWeight((weight + WEIGHT_STEP).coerceAtMost(MAX_FONT_WEIGHT))

@Suppress("LongParameterList")
private fun style(
    family: FontFamily,
    size: Float,
    weight: FontWeight,
    lineHeight: Float,
    tracking: Float = 0f,
    arabic: Boolean,
    bumpWeight: Boolean = false,
) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    fontWeight = if (arabic && bumpWeight) weight.heavier() else weight,
    lineHeight = (size * if (arabic) lineHeight + ARABIC_EXTRA_LEADING else lineHeight).sp,
    letterSpacing = if (arabic) 0.em else tracking.em,
    // Tabular numerals everywhere: prices, times and seat counts line up in columns.
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

private const val TRACKING_TIGHT = -.02f
private const val TRACKING_OVERLINE = .1f

// Material's 0.1sp on 14sp and 0.5sp on 11sp, in em like every other Seero style.
private const val TRACKING_TITLE_SMALL = .007f
private const val TRACKING_LABEL_SMALL = .045f

internal fun seeroTypography(
    family: FontFamily,
    arabic: Boolean,
) = Typography(
    // typescale.display
    displaySmall =
        style(
            family,
            size = 40f,
            weight = FontWeight.ExtraBold,
            lineHeight = 1.05f,
            tracking = TRACKING_TIGHT,
            arabic = arabic,
            bumpWeight = true,
        ),
    // typescale.headline
    headlineMedium =
        style(
            family,
            size = 26f,
            weight = FontWeight.ExtraBold,
            lineHeight = 1.15f,
            tracking = TRACKING_TIGHT,
            arabic = arabic,
            bumpWeight = true,
        ),
    // typescale.titleLarge (no tracking in tokens.json)
    titleLarge = style(family, size = 21f, weight = FontWeight.Bold, lineHeight = 1.2f, arabic = arabic, bumpWeight = true),
    // typescale.title (no tracking in tokens.json)
    titleMedium = style(family, size = 17f, weight = FontWeight.Bold, lineHeight = 1.3f, arabic = arabic),
    // typescale.body
    bodyLarge = style(family, size = 14f, weight = FontWeight.Normal, lineHeight = 1.65f, arabic = arabic),
    // typescale.bodySmall
    bodyMedium = style(family, size = 13f, weight = FontWeight.Normal, lineHeight = 1.6f, arabic = arabic),
    // typescale.label
    labelLarge = style(family, size = 12f, weight = FontWeight.Bold, lineHeight = 1.3f, arabic = arabic),
    // typescale.labelSmall
    labelMedium = style(family, size = 11f, weight = FontWeight.SemiBold, lineHeight = 1.3f, arabic = arabic),
    // Not a token: Material's text fields animate their label between bodyLarge and bodySmall. Left at
    // Material's default, bodySmall's letter-spacing is in sp while ours is in em, and that animation
    // throws ("Cannot perform operation for Em and Sp") the moment a labelled field gets text or
    // focus. Sized as Material's floating label (12sp), on the Seero family and rules.
    bodySmall = style(family, size = 12f, weight = FontWeight.Normal, lineHeight = 1.4f, arabic = arabic),
    // Not tokens either (GAP-M2): the slots tokens.json leaves open. Left to Material they were drawn in Roboto, with sp
    // letter-spacing and no Arabic rules ("My trips", "Sign in to Seero", the inbox rows, every titleSmall label). Each
    // keeps Material's own size, leading, weight and tracking (converted to em), on the Seero family and rules.
    displayLarge = style(family, size = 57f, weight = FontWeight.Normal, lineHeight = 1.12f, arabic = arabic),
    displayMedium = style(family, size = 45f, weight = FontWeight.Normal, lineHeight = 1.16f, arabic = arabic),
    headlineLarge = style(family, size = 32f, weight = FontWeight.Normal, lineHeight = 1.25f, arabic = arabic),
    headlineSmall = style(family, size = 24f, weight = FontWeight.Normal, lineHeight = 1.33f, arabic = arabic),
    titleSmall =
        style(family, size = 14f, weight = FontWeight.Medium, lineHeight = 1.43f, tracking = TRACKING_TITLE_SMALL, arabic = arabic),
    labelSmall =
        style(family, size = 11f, weight = FontWeight.Medium, lineHeight = 1.45f, tracking = TRACKING_LABEL_SMALL, arabic = arabic),
)

internal fun seeroExtendedType(
    family: FontFamily,
    arabic: Boolean,
) = SeeroExtendedType(
    display =
        style(
            family,
            size = 40f,
            weight = FontWeight.ExtraBold,
            lineHeight = 1.05f,
            tracking = TRACKING_TIGHT,
            arabic = arabic,
            bumpWeight = true,
        ),
    overline =
        style(
            family,
            size = 10.5f,
            weight = FontWeight.SemiBold,
            lineHeight = 1.3f,
            tracking = TRACKING_OVERLINE,
            arabic = arabic,
        ),
    price = style(family, size = 17f, weight = FontWeight.ExtraBold, lineHeight = 1.1f, arabic = arabic),
    wordmark = style(family, size = 19f, weight = FontWeight.ExtraBold, lineHeight = 1.1f, tracking = TRACKING_TIGHT, arabic = arabic),
)

/** Use instead of `.uppercase()` so Arabic stays caseless. */
fun String.overlineCase(arabic: Boolean) = if (arabic) this else uppercase()

internal val LocalSeeroType = staticCompositionLocalOf<SeeroExtendedType> { error("SeeroTheme not set") }
