package eg.seero.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Ported from the design handoff, vendored at `../docs/design/compose-reference/theme/SeeroColors.kt`
 * (relative to mobile-app). Source of truth: `../docs/design/design-system/tokens.json`
 * (`ref.palette`, `sys.color`, `themeOverrides.dark`, `brand`), plus `tokens.css` next to it for the two
 * alternate themes, which tokens.json only names. If a value changes, change it there first, then here.
 */

/**
 * Reference palette — hues sampled from Lake Burullus.
 * Mirrors `ref.palette` in tokens.json. Screens never use these directly.
 */
internal object SeeroPalette {
    val Teal30 = Color(0xFF0A5B63)
    val Teal40 = Color(0xFF0E7C86)
    val Teal50 = Color(0xFF12A09A)
    val Teal60 = Color(0xFF2AB7C9)
    val Teal80 = Color(0xFF9FE3E8)
    val Teal95 = Color(0xFFEAF7F8)
    val Coral30 = Color(0xFFA93C1C)
    val Coral40 = Color(0xFFD94F28)
    val Coral50 = Color(0xFFF2562F)
    val Coral60 = Color(0xFFFF6B4A)
    val Coral95 = Color(0xFFFFF0E9)
    val Gold30 = Color(0xFF7A5A0E)
    val Gold40 = Color(0xFFC98A0E)
    val Gold60 = Color(0xFFF2B33D)
    val Gold95 = Color(0xFFFFF6E3)
    val Magenta30 = Color(0xFF8E2A62)
    val Magenta50 = Color(0xFFC2478F)
    val Magenta95 = Color(0xFFFBEAF4)
    val Green30 = Color(0xFF1A6B4E)
    val Green40 = Color(0xFF1F8A63)
    val Green50 = Color(0xFF2F8F7F)
    val Green95 = Color(0xFFE5F6EF)
    val Neutral10 = Color(0xFF12232A)
    val Neutral30 = Color(0xFF41585F)
    val Neutral50 = Color(0xFF5C6F77)
    val Neutral70 = Color(0xFF8B9B9F)
    val Neutral85 = Color(0xFFC9D6D8)
    val Neutral90 = Color(0xFFDDE7E8)
    val Neutral94 = Color(0xFFF2F6F6)
    val Neutral97 = Color(0xFFF7FAFA)
    val Neutral99 = Color(0xFFF9FBFB)
    val Neutral100 = Color(0xFFFFFFFF)

    /** `rgba(9,22,26,…)` — the base of every scrim over photography. */
    val Ink = Color(0xFF09161A)
}

/**
 * Roles Material 3's ColorScheme has no slot for. Read via `SeeroTheme.colors.x`.
 * Coral (`tertiary` in the M3 scheme) is the action colour and nothing else.
 */
@Immutable
data class SeeroExtendedColors(
    val primaryDim: Color,
    val primaryBright: Color,
    val primaryDeep: Color,
    val secondaryDim: Color,
    val tertiaryHover: Color,
    val quaternary: Color,
    val quaternaryContainer: Color,
    val onQuaternaryContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceDim: Color,
    val surfaceTranslucent: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceDisabled: Color,
    val track: Color,
    /**
     * A seat that is held but not paid yet (it lapses unless paid), on the host's seat bars: the manifest's and each
     * date's in "Your dates" (M6-M6, user decision 2026-11-18). Code-side, not tokens: tokens.json has no role for it.
     * Amber, so it reads as "pending" beside the teal booked seats (`primary`) by hue, never coral (coral is the action
     * colour), and at least 3:1 against [track] so a held seat never looks free: light 3.67:1 (on the card, 4.51:1),
     * dark 6.11:1 (on the card, 8.87:1).
     */
    val seatHeld: Color,
    val scrim: Color,
    /** Base of the top/bottom image gradients. */
    val scrimInk: Color,
    /** `elevation.cta` — coral-tinted, so the CTA reads as lifted off the page. */
    val ctaShadow: Color,
    /** `elevation.chip` — teal-tinted, under a selected filter chip. */
    val chipShadow: Color,
    /** `elevation.raised` — teal-tinted, under the selected availability card. */
    val raisedShadow: Color,
    /** `elevation.float` — plain black, under buttons floating over photos. */
    val floatShadow: Color,
    /**
     * Ink of the untinted shadows (`level1..3`, `sticky`). Each level applies its own alpha from
     * tokens.json, so this carries the hue only.
     */
    val shadowInk: Color,
    /** HighContrast replaces `level1..3` shadows with a 1dp outline (`tokens.css`). */
    val outlinedElevation: Boolean,
    /**
     * Destructive fill (Delete account), with the scheme's `onError` on it (tokens.json `errorStrong`,
     * Oct 2026). Coral is never destructive: coral means go forward.
     */
    val errorStrong: Color,
    /** An unread count: Home's Alerts bell since M3-M6a, the Alerts tab before (`badge` / `onBadge`, Oct 2026): 6.3:1 in light. */
    val badge: Color,
    val onBadge: Color,
    /** The bottom bar's ground (`navSurface`, Oct 2026). */
    val navSurface: Color,
    /** The selected tab's 64x32 pill (`navIndicator`, Oct 2026). */
    val navIndicator: Color,
    /** An unread notification row's tint, always paired with a dot (`unread`, Oct 2026). */
    val unread: Color,
    /** The sign-in buttons' colours, set by Apple and Google, never by a Seero theme (`brand`, Oct 2026). */
    val brand: SeeroBrandColors,
    /**
     * The booking confirmation's header (HANDOFF §6, MV-M5): a `160deg` gradient from [heroStart] through [heroMid] (at
     * 60%) to [heroEnd], with [onHero] (white) text. Code-side, not tokens: tokens.json has no gradient role and no dark
     * value for it (see [Dark]).
     *
     * The handoff's stops are the theme's `primary`, then `teal-50` and `teal-60`, but white is only 3.2:1 on `teal-50`
     * and 2.4:1 on `teal-60`, and the overline and the "show this screen" line are small text (MV-M5 review #1). So
     * [heroStart] stays the theme's primary and [heroMid] / [heroEnd] are the same two hues (the green teal, then the
     * bluer one) taken deep enough for 4.5:1 with white at every point of the gradient, including under the header's
     * 4% white disc. White contrast, worst point / under the disc: Lake Burullus 4.95 / 4.61, Dusk and HighContrast
     * 5.01 / 4.67, Dark 6.35 / 5.82.
     */
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val onHero: Color,
    /**
     * The full-screen photo and video viewer's ground and what sits on it (MV-M3): black and white in every theme and
     * mode, as a photo is judged against black. Code-only, not tokens (the handoff has no viewer).
     */
    val mediaGround: Color = Color(MEDIA_GROUND),
    val onMediaGround: Color = Color(ON_MEDIA_GROUND),
    /**
     * The ticket's boarding QR code (M5-M4): black modules on a white ground in every theme and mode. Scanners read dark
     * on light most reliably; an inverted code in dark mode fails on some, and a host scans in sun or a dark bus.
     * Code-only, not tokens (the handoff has no QR).
     */
    val qrInk: Color = Color(QR_INK),
    val qrGround: Color = Color(QR_GROUND),
    /**
     * The ground under the Seero mark (LOGO-M1): the brand teal in every theme and mode, as the launcher icon and the
     * launch screens (androidApp `seero_brand_teal`, iOS `LaunchBackground`) draw it, so the splash route continues
     * the system's splash without a change of colour. `ref.palette` teal-40.
     */
    val logoGround: Color = SeeroPalette.Teal40,
)

private const val MEDIA_GROUND = 0xFF000000
private const val ON_MEDIA_GROUND = 0xFFFFFFFF
private const val QR_INK = 0xFF000000
private const val QR_GROUND = 0xFFFFFFFF

/**
 * tokens.json `brand` (`--seero-brand-*`): "Continue with Google" and "Continue with Apple" as their
 * owners' guidelines draw them. They change with dark mode only (Google's dark button, Apple's white
 * one), never with a Seero theme. The Google "G" keeps its four colours inside its drawable.
 */
@Immutable
data class SeeroBrandColors(
    val googleSurface: Color,
    val googleOutline: Color,
    val googleText: Color,
    val appleSurface: Color,
    val appleText: Color,
)

/** `brand.google.light` / `brand.apple.light`. */
private val BrandLight =
    SeeroBrandColors(
        googleSurface = Color(0xFFFFFFFF),
        googleOutline = Color(0xFF747775),
        googleText = Color(0xFF1F1F1F),
        appleSurface = Color(0xFF000000),
        appleText = Color(0xFFFFFFFF),
    )

/** `brand.google.dark` / `brand.apple.dark`. */
private val BrandDark =
    SeeroBrandColors(
        googleSurface = Color(0xFF131314),
        googleOutline = Color(0xFF8E918F),
        googleText = Color(0xFFE3E3E3),
        appleSurface = Color(0xFFFFFFFF),
        appleText = Color(0xFF000000),
    )

internal data class SeeroColorTheme(
    val scheme: ColorScheme,
    val extended: SeeroExtendedColors,
)

private val P = SeeroPalette

/** The light confirmation header's middle and end stops (see [SeeroExtendedColors.heroStart]); Dusk and HighContrast share them. */
private val HERO_MID = Color(0xFF0B7D73)
private val HERO_END = Color(0xFF0A6F87)

/**
 * The light themes' held seat (see [SeeroExtendedColors.seatHeld]): the gold ramp's hue between `gold-40` (2.29:1 on the
 * track, too faint) and `gold-30` (olive brown, reads as dirt not "pending"), at 3.67:1 on the track.
 */
private val SEAT_HELD_LIGHT = Color(0xFF9A6A08)

private const val SURFACE_TRANSLUCENT_ALPHA = .94f
private const val SCRIM_ALPHA = .5f
private const val CTA_SHADOW_ALPHA = .34f
private const val CHIP_SHADOW_ALPHA = .26f
private const val RAISED_SHADOW_ALPHA = .3f
private const val FLOAT_SHADOW_ALPHA = .18f
private const val DUSK_CTA_SHADOW_ALPHA = .3f

/** Dusk's `surfaceLow` (`tokens.css`), also its page background (M4-M12). */
private val DUSK_SURFACE_LOW = Color(0xFFF8F7F5)

/** Dusk's `primaryContainer` (`tokens.css`), which its `navIndicator` and `unread` alias. */
private val DUSK_PRIMARY_CONTAINER = Color(0xFFE7EFF5)

internal val LakeBurullus =
    SeeroColorTheme(
        scheme =
            lightColorScheme(
                primary = P.Teal40,
                onPrimary = P.Neutral100,
                primaryContainer = P.Teal95,
                onPrimaryContainer = P.Teal30,
                secondary = P.Gold60,
                onSecondary = Color(0xFF3B2C06),
                secondaryContainer = P.Gold95,
                onSecondaryContainer = P.Gold30,
                tertiary = P.Coral60,
                onTertiary = P.Neutral100,
                tertiaryContainer = P.Coral95,
                onTertiaryContainer = P.Coral30,
                error = P.Coral40,
                onError = P.Neutral100,
                errorContainer = P.Coral95,
                onErrorContainer = P.Coral30,
                // M4-M12 (user decision 2026-10-12): the page is a very light off-white so the white
                // cards, sheets and bars on it stand out; on a white page `level1` (much fainter in
                // Compose than in the CSS) was all that set a card apart. tokens.json has no page role
                // (the prototype is white on white), so this one is code-side: see design-language.md.
                background = P.Neutral97,
                onBackground = P.Neutral10,
                surface = P.Neutral100,
                onSurface = P.Neutral10,
                surfaceVariant = P.Neutral94,
                onSurfaceVariant = P.Neutral50,
                surfaceContainerLowest = P.Neutral99,
                surfaceContainerLow = P.Neutral97,
                surfaceContainer = P.Neutral94,
                surfaceDim = Color(0xFFDFE9EA),
                outline = P.Neutral85,
                outlineVariant = P.Neutral90,
                scrim = P.Ink,
            ),
        extended =
            SeeroExtendedColors(
                primaryDim = Color(0xFF4A6E73),
                primaryBright = P.Teal80,
                primaryDeep = Color(0xFF062126),
                secondaryDim = P.Gold40,
                tertiaryHover = P.Coral50,
                quaternary = P.Magenta50,
                quaternaryContainer = P.Magenta95,
                onQuaternaryContainer = P.Magenta30,
                success = P.Green50,
                successContainer = P.Green95,
                onSuccessContainer = P.Green30,
                surfaceLowest = P.Neutral99,
                surfaceLow = P.Neutral97,
                surfaceDim = Color(0xFFDFE9EA),
                surfaceTranslucent = P.Neutral100.copy(alpha = SURFACE_TRANSLUCENT_ALPHA),
                onSurfaceSecondary = P.Neutral30,
                onSurfaceDisabled = P.Neutral70,
                track = Color(0xFFD9E5E6),
                seatHeld = SEAT_HELD_LIGHT,
                scrim = P.Ink.copy(alpha = SCRIM_ALPHA),
                scrimInk = P.Ink,
                ctaShadow = P.Coral60.copy(alpha = CTA_SHADOW_ALPHA),
                chipShadow = P.Teal40.copy(alpha = CHIP_SHADOW_ALPHA),
                raisedShadow = P.Teal40.copy(alpha = RAISED_SHADOW_ALPHA),
                floatShadow = Color.Black.copy(alpha = FLOAT_SHADOW_ALPHA),
                shadowInk = P.Neutral10,
                outlinedElevation = false,
                errorStrong = P.Coral30,
                badge = P.Coral30,
                onBadge = P.Neutral100,
                // `navSurface` is `surfaceLow`, and `navIndicator` and `unread` are `primaryContainer`
                // (tokens.json aliases): each theme below sets them again with its own values.
                navSurface = P.Neutral97,
                navIndicator = P.Teal95,
                unread = P.Teal95,
                brand = BrandLight,
                heroStart = P.Teal40,
                // `teal-50` and `teal-60`'s hues, deep enough for white small text (white 5.01:1 and 5.77:1).
                heroMid = HERO_MID,
                heroEnd = HERO_END,
                onHero = P.Neutral100,
            ),
    )

/** Alternate theme: cooler navy primary, brick action colour. Matches `[data-theme="dusk"]`. */
internal val Dusk =
    LakeBurullus.let { base ->
        SeeroColorTheme(
            scheme =
                base.scheme.copy(
                    primary = Color(0xFF1B4A6B),
                    primaryContainer = DUSK_PRIMARY_CONTAINER,
                    onPrimaryContainer = Color(0xFF12324A),
                    tertiary = Color(0xFFC8552F),
                    tertiaryContainer = Color(0xFFFBEBE4),
                    secondary = Color(0xFFD99B3F),
                    // The page takes Dusk's own warm off-white, as LakeBurullus takes its neutral one.
                    background = DUSK_SURFACE_LOW,
                    surfaceContainerLow = DUSK_SURFACE_LOW,
                    surfaceContainer = Color(0xFFF1EFEC),
                    onSurface = Color(0xFF1C1F22),
                ),
            extended =
                base.extended.copy(
                    primaryDim = Color(0xFF4D6A80),
                    primaryBright = Color(0xFFA7CBE3),
                    tertiaryHover = Color(0xFFAD4523),
                    surfaceLow = DUSK_SURFACE_LOW,
                    // tokens.json aliases (navSurface = surfaceLow, navIndicator/unread = primaryContainer).
                    navSurface = DUSK_SURFACE_LOW,
                    navIndicator = DUSK_PRIMARY_CONTAINER,
                    unread = DUSK_PRIMARY_CONTAINER,
                    ctaShadow = Color(0xFFC8552F).copy(alpha = DUSK_CTA_SHADOW_ALPHA),
                    chipShadow = Color(0xFF1B4A6B).copy(alpha = CHIP_SHADOW_ALPHA),
                    raisedShadow = Color(0xFF1B4A6B).copy(alpha = RAISED_SHADOW_ALPHA),
                    // The handoff's gradient starts on the theme's own primary.
                    heroStart = Color(0xFF1B4A6B),
                ),
        )
    }

/**
 * Alternate theme: darker ink; cards use a 1dp outline instead of shadow.
 * Matches `[data-theme="highcontrast"]`.
 */
internal val HighContrast =
    LakeBurullus.let { base ->
        SeeroColorTheme(
            scheme =
                base.scheme.copy(
                    primary = Color(0xFF045A63),
                    onSurfaceVariant = Color(0xFF3B4C52),
                    outline = Color(0xFF7F9296),
                    outlineVariant = Color(0xFFB4C4C6),
                    tertiary = Color(0xFFD6421C),
                    onTertiaryContainer = Color(0xFF7C2A13),
                ),
            extended =
                base.extended.copy(
                    onSurfaceSecondary = Color(0xFF1D2F35),
                    outlinedElevation = true,
                    // The handoff's gradient starts on the theme's own primary.
                    heroStart = Color(0xFF045A63),
                ),
        )
    }

/**
 * Dark mode (M3-M0b): `themeOverrides.dark` in tokens.json, every role re-tuned on a lake-ink ground.
 * Opt-in: the app root picks it from Profile → Appearance (Dark, or System with the phone in dark mode).
 *
 * tokens.json leaves some roles out of the dark overrides; these are code-side, chosen so each keeps
 * its light role's job (see docs/design-language.md → "Dark"):
 * - the page (`background`, M4-M12's code-side role) is `surfaceLowest`, the darkest ground, so cards
 *   (`surface`) and grouped rows (`surfaceLow`) sit a step lighter on it, as they sit a step apart in light;
 * - `secondary`, `onSecondary`, `onTertiary`, `secondaryDim`, `tertiaryHover`, `primaryBright`,
 *   `primaryDeep` keep their light values (gold and coral fills read on the dark ground as they are);
 * - `primaryDim` (overline labels inside a primary container) takes `onSurfaceVariant`;
 * - the confirmation header's gradient (MV-M5) starts on `teal-30` and runs through the light gradient's two hues one
 *   step deeper, with white text: dark `primary` is a pale teal that white text would not read on, and the light
 *   gradient would glare on the dark page;
 * - the M3 slots tokens.json has no role for (`surfaceContainerHigh/Highest`, `surfaceBright`, the
 *   inverse roles) are set from the dark ramp, so no Material baseline purple shows through.
 */
internal val Dark =
    SeeroColorTheme(
        scheme =
            darkColorScheme(
                primary = Color(0xFF5FD0D9),
                onPrimary = Color(0xFF00363B),
                primaryContainer = DarkTokens.PrimaryContainer,
                onPrimaryContainer = P.Teal80,
                inversePrimary = P.Teal40,
                secondary = P.Gold60,
                onSecondary = Color(0xFF3B2C06),
                secondaryContainer = Color(0xFF3D2F0E),
                onSecondaryContainer = Color(0xFFF7D48A),
                tertiary = P.Coral60,
                onTertiary = P.Neutral100,
                tertiaryContainer = DarkTokens.CoralContainer,
                onTertiaryContainer = DarkTokens.OnCoralContainer,
                error = Color(0xFFFF8A6B),
                onError = DarkTokens.OnErrorStrong,
                errorContainer = DarkTokens.CoralContainer,
                onErrorContainer = DarkTokens.OnCoralContainer,
                background = DarkTokens.SurfaceLowest,
                onBackground = DarkTokens.OnSurface,
                surface = DarkTokens.Surface,
                onSurface = DarkTokens.OnSurface,
                surfaceVariant = DarkTokens.SurfaceContainer,
                onSurfaceVariant = DarkTokens.OnSurfaceVariant,
                surfaceTint = Color(0xFF5FD0D9),
                inverseSurface = DarkTokens.OnSurface,
                inverseOnSurface = DarkTokens.Surface,
                surfaceContainerLowest = DarkTokens.SurfaceLowest,
                surfaceContainerLow = DarkTokens.SurfaceLow,
                surfaceContainer = DarkTokens.SurfaceContainer,
                surfaceContainerHigh = DarkTokens.SurfaceDim,
                surfaceContainerHighest = DarkTokens.Track,
                surfaceBright = DarkTokens.SurfaceDim,
                surfaceDim = DarkTokens.SurfaceDim,
                outline = Color(0xFF3A4F55),
                outlineVariant = Color(0xFF263A40),
                scrim = P.Ink,
            ),
        extended =
            LakeBurullus.extended.copy(
                primaryDim = DarkTokens.OnSurfaceVariant,
                quaternary = Color(0xFFE48BBD),
                quaternaryContainer = Color(0xFF42182F),
                onQuaternaryContainer = Color(0xFFF5BFDC),
                success = Color(0xFF5FC3A8),
                successContainer = Color(0xFF123A31),
                onSuccessContainer = Color(0xFF9FE0CC),
                surfaceLowest = DarkTokens.SurfaceLowest,
                surfaceLow = DarkTokens.SurfaceLow,
                surfaceDim = DarkTokens.SurfaceDim,
                surfaceTranslucent = DarkTokens.Surface.copy(alpha = SURFACE_TRANSLUCENT_ALPHA),
                onSurfaceSecondary = Color(0xFFC3D3D6),
                onSurfaceDisabled = Color(0xFF63777C),
                track = DarkTokens.Track,
                // `gold-60` (the scheme's secondary) holds 6.11:1 on the dark track.
                seatHeld = P.Gold60,
                errorStrong = DarkTokens.ErrorStrong,
                badge = DarkTokens.ErrorStrong,
                onBadge = DarkTokens.OnErrorStrong,
                navSurface = DarkTokens.SurfaceLow,
                navIndicator = DarkTokens.PrimaryContainer,
                unread = Color(0xFF12313A),
                brand = BrandDark,
                heroStart = P.Teal30,
                heroMid = Color(0xFF0B6A70),
                heroEnd = Color(0xFF0A6478),
            ),
    )

/** `themeOverrides.dark` values used by more than one role above. */
private object DarkTokens {
    val PrimaryContainer = Color(0xFF0F3D43)
    val CoralContainer = Color(0xFF4A1E12)
    val OnCoralContainer = Color(0xFFFFB9A4)
    val ErrorStrong = Color(0xFFFFB4A0)
    val OnErrorStrong = Color(0xFF5A1A08)
    val Surface = Color(0xFF0F1A1E)
    val SurfaceLowest = Color(0xFF0B1417)
    val SurfaceLow = Color(0xFF132126)
    val SurfaceContainer = Color(0xFF1A2A30)
    val SurfaceDim = Color(0xFF22343A)
    val Track = Color(0xFF2A3D43)
    val OnSurface = Color(0xFFE3EEF0)
    val OnSurfaceVariant = Color(0xFF93A7AC)
}

/** [Dark] is the system's dark mode (M3-M0b); the others are light. */
enum class SeeroThemeName { LakeBurullus, Dusk, HighContrast, Dark }

internal fun seeroColorTheme(name: SeeroThemeName) =
    when (name) {
        SeeroThemeName.LakeBurullus -> LakeBurullus
        SeeroThemeName.Dusk -> Dusk
        SeeroThemeName.HighContrast -> HighContrast
        SeeroThemeName.Dark -> Dark
    }

internal val LocalSeeroColors = staticCompositionLocalOf { LakeBurullus.extended }
