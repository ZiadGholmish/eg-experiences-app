# Design language

The source of truth is the **Seero design system handoff**, vendored in the
workspace at `../docs/design/` (paths below are relative to `mobile-app/`):

- `../docs/design/design-system/tokens.json` — **the single source of truth** for
  every value (palette, colour roles, type scale, shape, elevation, spacing, motion).
- `../docs/design/design-system/tokens.css` — the same tokens for the web, plus the
  values of the two alternate themes (`dusk`, `highcontrast`), which `tokens.json`
  only names.
- `../docs/design/compose-reference/` — the Kotlin port this module was built from.
- `../docs/design/HANDOFF.md` — screen-by-screen specs and the token tables;
  `../docs/design/prototype/Burullus Color.dc.html` — the prototype (EN + AR copy,
  states).

`core:designsystem` (package `eg.seero.core.designsystem`) is that port. When a
value changes, change `tokens.json` first, then `tokens.css`, then the Kotlin file
in the table below. If the Kotlin and `tokens.json` ever disagree, `tokens.json`
wins.

## Token mapping

| tokens.json | Compose | File |
|---|---|---|
| `ref.palette.*` | `SeeroPalette.*` (never used by screens) | `theme/SeeroColors.kt` |
| `sys.color.primary / secondary / tertiary / error` (+ `on*`, `*Container`) | `MaterialTheme.colorScheme.*` | `theme/SeeroColors.kt` |
| `surface / surfaceLowest / surfaceLow / surfaceContainer / surfaceDim` | `colorScheme.surface / surfaceContainerLowest / surfaceContainerLow / surfaceContainer / surfaceDim` | `theme/SeeroColors.kt` |
| `onSurface / onSurfaceVariant / outline / outlineVariant` | `colorScheme.*` | `theme/SeeroColors.kt` |
| *(not in tokens.json)* page background | `colorScheme.background` = `ref.palette.neutral.97` (Dusk: its warm `surfaceLow`, `#f8f7f5`), M4-M12 | `theme/SeeroColors.kt` |
| `primaryDim, primaryBright, primaryDeep, secondaryDim, tertiaryHover, quaternary*, success*, onSurfaceSecondary, onSurfaceDisabled, track, surfaceTranslucent`, `seatHeld` (code-side, M6-M6: a held seat on the host's seat bars, amber, ≥3:1 on `track`), scrims | `SeeroTheme.colors.*` | `theme/SeeroColors.kt` |
| `typescale.display` | `typography.displaySmall` / `SeeroTheme.type.display` | `theme/SeeroType.kt` |
| `typescale.headline / titleLarge / title` | `typography.headlineMedium / titleLarge / titleMedium` | `theme/SeeroType.kt` |
| `typescale.body / bodySmall` | `typography.bodyLarge / bodyMedium` | `theme/SeeroType.kt` |
| `typescale.label / labelSmall` | `typography.labelLarge / labelMedium` | `theme/SeeroType.kt` |
| `typescale.overline` | `SeeroTheme.type.overline` + `Overline()` | `theme/SeeroType.kt` |
| (no token) | `typography.displayLarge / displayMedium / headlineLarge / headlineSmall / titleSmall / labelSmall`: Material's sizes and weights on the Seero family and Arabic rules (GAP-M2; before, Roboto) | `theme/SeeroType.kt` |
| price (product style) | `SeeroTheme.type.price` | `theme/SeeroType.kt` |
| wordmark (Home app bar, M4-M1) | `SeeroTheme.type.wordmark` | `theme/SeeroType.kt` |
| `ref.typeface.plain / arabic` | Manrope / IBM Plex Sans Arabic, chosen by `SeeroLocale` | `theme/SeeroFonts.kt` |
| `shape.*` | `SeeroTheme.shapes.*` (M3 `Shapes` gets extraSmall–extraLarge) | `theme/SeeroShapeElevationMotion.kt` |
| `elevation.*` | `Modifier.seeroShadow(SeeroElevation.X, shape, SeeroTheme.colors)` | `theme/SeeroShapeElevationMotion.kt` |
| `spacing` (4dp base, 18dp gutter) | `SeeroSpacing.xs…xxl`, `SeeroSpacing.gutter` | `theme/SeeroShapeElevationMotion.kt` |
| `motion` | `SeeroMotion` (+ `Shimmer*`, `EaseInOut` for the handoff's loading shimmer; `ListSlideFraction`, M4-M6; the screen transitions `ScreenIos`, `IosNavigation`, `ScreenUnderlayShift`, `ScreenUnderlayDim`, `ScreenAndroid`, `ScreenSlideFraction`, per platform in `theme/SeeroScreenTransitions.kt`, every destination on an opaque `SeeroDestination`, M3-M12; `CountdownPulse`, `CountdownPulseScale`, the hold countdown's last minute, M4-M4; `PagerPillEdgeShare`, `PagerPillStretchThickness`, `PagerDotPassScale`, the Home carousel's liquid dots, M4-M14: drawn from the pager's live scroll position, not animated by a tween, and under reduce motion the pill snaps to the nearer dot with a `Short` cross-fade, a bare `tween` on purpose, since `seeroTween` would snap it), animated through `seeroTween` / `seeroTweenOrNull` | `theme/SeeroShapeElevationMotion.kt`, `theme/SeeroReducedMotion.kt` |
| *(not in tokens.json)* reduce motion | `SeeroTheme.reducedMotion` (platform setting, M4-M6); screen transitions `seeroPushEnter/…` (M3-M12), header morphs `seeroSharedBounds` | `theme/SeeroReducedMotion.kt`, `theme/SeeroScreenTransitions.kt`, `theme/SeeroSharedElements.kt` |
| *(not in tokens.json)* see-through states | `SeeroAlpha.stale` (a list's old cards while the new ones load, M4-M6), `SeeroAlpha.onImageSecondary` (a hero slide's meta line over the scrim, M4-M7) | `theme/SeeroShapeElevationMotion.kt` |
| *(not in tokens.json)* component sizes from the handoff's px | `SeeroSize.*`, `SeeroBorder.*`, `SeeroSpacing.minTouch` | `theme/SeeroShapeElevationMotion.kt` |
| `[data-theme=dusk / highcontrast]` | `SeeroTheme(theme = SeeroThemeName.Dusk / HighContrast)` | `theme/SeeroColors.kt` |
| `themeOverrides.dark` / `[data-theme=dark]` (Oct 2026) | `SeeroThemeName.Dark`, picked by the app root from Profile → Appearance (M3-M0b; Light is the default) | `theme/SeeroColors.kt` |
| `badge, onBadge, errorStrong, navSurface, navIndicator, unread` (Oct 2026) | `SeeroTheme.colors.*` (`errorStrong` pairs with `colorScheme.onError`), set per theme because tokens.json aliases them | `theme/SeeroColors.kt` |
| `brand.google.*`, `brand.apple.*` / `--seero-brand-*` (Oct 2026) | `SeeroTheme.colors.brand` (light or dark form, never a Seero theme), used by `SeeroSignInButton` | `theme/SeeroColors.kt` |
| `sys.size.touchTarget / navBar / topBar` (Oct 2026) | `SeeroSize.touchTarget / navBar / topBar` | `theme/SeeroShapeElevationMotion.kt` |
| `meta.currency`, `meta.timeFormat` | `SeeroFormat` (EGP, 24h, Western digits) | `format/SeeroFormat.kt` |

**Page vs surface (M4-M12, user decision 2026-10-12).** tokens.json names no page colour: the prototype
draws white cards on a white page and lets the CSS `level1` shadow set them apart. Compose draws that
shadow far fainter, so on Android the cards' white bodies melted into the page. The page
(`colorScheme.background`, painted by the tab `Scaffold` on Android and by the app root on iOS) is
therefore a very light off-white, the palette's existing `neutral.97`, and everything raised off it keeps
`surface` white with its usual shadow: cards, sheets, dialogs, the bottom bar. No new palette tone was
needed. Elements the handoff tints with `surfaceLow` / `surfaceLowest` *directly on the page* (the
itinerary panel, the booking price and total panels, the map's panel ground, the search fields, the
booking inputs, Settings' unselected language) are `surface` white instead, since the tint would vanish
into the page; inside a card, or on a coloured notice, the tints stay as the handoff has them. HighContrast
keeps its 1dp outline in place of shadows. To feed back into the handoff: a `background` role in
tokens.json.

**Dark (M3-M0b).** `SeeroThemeName.Dark` is `themeOverrides.dark`. Roles tokens.json leaves out of the
dark overrides are code-side, each keeping its light role's job: the page (`background`) is the darkest
ground, `surfaceLowest` (`#0b1417`), so `surface` cards and `surfaceLow` groups sit a step lighter on it;
`secondary`, `onSecondary`, `onTertiary`, `secondaryDim`, `tertiaryHover`, `primaryBright` and
`primaryDeep` keep their light values; `primaryDim` takes `onSurfaceVariant`; the M3 slots with no
token (`surfaceContainerHigh/Highest`, `surfaceBright`, the inverse roles) come from the dark ramp so no
Material baseline colour shows. Profile, the Alerts tab and Edit personal info paint `surface` as their
page with `surfaceLow` groups, as the account handoff draws them, in both modes. The map's tiles stay
light. To feed back into the handoff: a `background` role for dark too.

**Code-only sizes.** `SeeroSize` holds fixed sizes the handoff draws with but tokens.json does not
name: the icon sizes (`iconSmall/Medium/Large`, M1-M1a review #9) and component dimensions from the
trip page (`marker`, `avatar`, `avatarSmall`, `timeColumn`, `connector`, `dateCard`, `skeletonLine`) and
the date + party screen (`radio`, `stepSegmentWidth/Height`, `stepperValue`, M2-M1), the thin
`progressBar` over a refreshing list (M4-M6), and the map's pins and legend from map.html
(`pinStem`, `pinDot`, `legendDot`, M4-M2; the drive line's `route*` sizes went with the drive, M4-M9), and Home's
`logoTile` and hero-slide `heroForward` circle (M4-M1, M4-M7), and the host page's `avatarLarge` and
rating bars (`ratingBarHeight`, `ratingStarColumn`, M4-M10; the handoff has no host page), and the
notifications page's row (`notificationRow`, `notificationDisc`, `iconNotification`, `unreadDot`, its skeleton's
`skeletonLineSmall` and `skeletonLabelWidth`) and the push pre-prompt's `sheetDisc` (account handoff §3, M3-M6), and the private-account page's
`stateHalo`, `stateBadge`, `stateBadgeRing`, `stateTextMaxWidth` and the sleeping cat's `lottieWide` (MP-M3; no
handoff).
They exist so `feature/*` holds no `.dp` (ModuleGraphTest). They are not design tokens: changing one
changes a component, not the theme, and none has a Dusk/HighContrast variant. If design adds a size
to tokens.json, move it to the token's own group and port it from there.

`SeeroTheme(locale = …)` is set once at the app root from the stored language. It
picks the font, applies the Arabic type rules (one weight heavier at display
sizes, looser leading, no tracking, no uppercase) and sets the layout direction.

**Reduce motion (M4-M6).** `SeeroTheme` reads the platform setting (Android: "Remove animations", the
animator duration scale at 0; iOS: Reduce Motion) and hands it down as `SeeroTheme.reducedMotion`.
Animate through `seeroTween` (a `snap()` when reduced) or `seeroTweenOrNull` (null = no animation, for
`animateItem`) rather than a bare `tween`, or branch on the flag yourself, so every animation is
instant with the setting on. (The trip page's scroll-in and the skeleton shimmer predate this and
still use `tween` directly.) Screen
transitions take it as a value (navigation builds them outside composition) and return `None`;
`seeroSharedBounds` does nothing. Android Compose also scales durations by the animator scale on its
own; iOS Compose does not, which is why the flag exists. A looping animation (`rememberInfiniteTransition`,
e.g. the countdown's last-minute pulse) ignores `seeroTween`: do not start it at all when the flag is on.

The typography also sets Material's `bodySmall` (not a token): text fields animate their label between
`bodyLarge` and `bodySmall`, and Material's default `bodySmall` has its letter-spacing in sp where ours
is in em, which throws the moment a labelled field gets text or focus (found in M2-M1).

## Components

From the handoff (`../docs/design/compose-reference/components/SeeroComponents.kt`): `SeeroPrimaryButton`,
`SeeroFilterChip`, `SeatBadge` (copy now from `core:localization`), `HoldCountdown`, `StickyActionBar`, `ImageGround`,
`Overline`, `SeeroCard`.

Kept from the provisional set and rebuilt on Seero tokens, because the handoff has
no equivalent: `SeeroBadge` (tone-driven status pill) and `SeeroLoadingView` /
`SeeroErrorView` / `SeeroEmptyView`.

Added since: `SeeroBackButton` (M4-M1b) and `SeeroPillButton` (M4-M2: the app bar's icon + label pill on
`primaryContainer`, Home's "Map" and the map's "List"). M3-M0b: `SeeroNavigationBar` is the account
handoff's bar on Android (iOS keeps its SwiftUI `TabView`, fed the same labels, badge and colours) (`navSurface`, a 64x32 `navIndicator`, an unread `badge` read inside the
item's label), `SeeroFormField` (label above, 56dp box, counter, help or announced error; the
first-sign-in sheet and Edit personal info) and `SeeroProviderMark` (the Google "G" / Apple mark).
2026-12-18: `SeeroTopBar`, the pinned app bar of every pushed screen (Back at the start, an optional title with a
leading tile or photo, actions at the end; status-bar inset included). Its surface (`surfaceTranslucent` plus an
`outlineVariant` hairline) and its title are driven by two `() -> Float` progress lambdas the screen derives from its
scroll state, read only in the draw phase; they sit outside `Props` for that reason. `Style.OverImage` floats the
buttons over a hero photo (the trip page). `ListTopBar` (core:catalog) and booking's `BookingTopBar` build on it.

New components use `interface X { @Immutable data class Props(…) }` +
`@Composable fun X(modifier, props)`, and enter the design system only once a
second caller exists.

## Fonts and icons

All assets live in `core/designsystem/src/commonMain/composeResources/`. Its `Res` class is
internal, so features reach them only through `SeeroTheme` (fonts) and `SeeroIcons` (icons). The
licence texts ship in the app under `files/licenses/`.

**Fonts** (`font/`, SIL OFL 1.1, static cuts because Android honours variable weight axes only
from API 26). Each file is byte-identical to the upstream file (sha256 checked 2026-10-08):

| Family | Weights | Source |
|---|---|---|
| Manrope 4.505 | 400 500 600 700 800 | `googlefonts/manrope` @ `468c0dbe38efa331b80bfe9448256abe27be44c3`, `fonts/ttf/manrope-<weight>.ttf` |
| IBM Plex Sans Arabic 1.101 | 400 500 600 700 | `google/fonts` @ `5e8a3ba899557829a76cfdac30fa512bda91d7ca`, `ofl/ibmplexsansarabic/IBMPlexSansArabic-<Weight>.ttf` |

| File | sha256 |
|---|---|
| `manrope_regular.ttf` | `d23d6eedf51dd495138aa1a83588027d4a63549cdfcc2fa5e0d8e84e09cf4cb1` |
| `manrope_medium.ttf` | `502ee33a6e140ad6ef10ef8b762a8e5cf01f33316f318800795725f4cfd539d9` |
| `manrope_semibold.ttf` | `f43edb46a08e1538413ea2383ef01ed93cdab191a2c57d2489d9590985858cf7` |
| `manrope_bold.ttf` | `484d10f0683e9e9f588de978f70cd3ad17cb3522bc0ca6efc4491c83429d323c` |
| `manrope_extrabold.ttf` | `c5c0faa3c3a1b1a184f6bb2e405931bdbf51d21c72d8162309118e91304988e0` |
| `ibm_plex_sans_arabic_regular.ttf` | `6f611412270a132bbac838da9259d4c68569b4175f3b3b8fa3fa36a30b56dab9` |
| `ibm_plex_sans_arabic_medium.ttf` | `b8363ab9f733dfa4f8e96b8b2102c24b5cf4110fb96d1d3d9a9412f6fb49cf74` |
| `ibm_plex_sans_arabic_semibold.ttf` | `597bd5502e5997be4414e4c9c88834b30ff3784250c84f20bce2b20e53ebd467` |
| `ibm_plex_sans_arabic_bold.ttf` | `691e0c891a38637ae6bbdb69700f8042cb0724a137bee615068ffdb92244f61f` |

Plex Arabic stops at 700, so `SeeroFonts.kt` maps ExtraBold and Black to the Bold cut. The Arabic
rule "one weight heavier at display sizes" therefore has no visible effect: every style it bumps
already asks for 700 or more. The app ships whole fonts. Subsetting is a web concern only
(HANDOFF "Web performance").

**Icons** (`drawable/ic_<name>.xml`, `ic_<name>_filled.xml`, Apache 2.0): Material Symbols
Rounded 24px, weight 400, grade 0, from `google/material-design-icons` @
`737e3324305806514d7909874fa1818ae1808232`, `symbols/android/<name>/materialsymbolsrounded/`.
`scripts/import-material-symbols.sh` fetches them and makes them Compose-safe. It replaces the
Android-only `@android:color/white` fill and removes the `?attr/` tint, because both throw at draw
time in Compose resources. It writes one file when the outlined and filled forms are identical.
The list is every icon in the prototype and HANDOFF. `place` is the icon font's alias for
`location_on` (`SeeroIcons.Place`). The prototype's `ios_share` is used rather than `share`.

Directional icons mirror by themselves in RTL (`android:autoMirrored`, set by Google on
`arrow_back`, `arrow_forward`, `chat`, `event_upcoming` and `format_list_bulleted`). Use
`SeeroIcons.ArrowBack` for back in both languages. Do not copy the prototype's per-language swap
of `arrow_back` and `arrow_forward`: it exists only because a web icon font cannot mirror.

## Rules

**Bottom sheets, not dialogs (user decision 2026-10-14).** Every confirm or choice is a modal bottom
sheet, `SeeroBottomSheet` (`core:designsystem`): the drag handle, a title, the body, then the actions
stacked full width, the step (coral) or the destructive one (`errorStrong`) first and the way out
(cancel) last, with the default focus on the safe action. No `AlertDialog`, `BasicAlertDialog` or
`dialog<…>` destination in feature code; a dialog is only the OS's own permission prompt. Screenshot
tests draw `SeeroBottomSheetContent` (a sheet is a second window).

**Appearance (M3-M0b, user decision 2026-10-14).** Light is the default; dark is opt-in. Profile →
Appearance stores Light, Dark or Same as phone (`AppAppearance`, core:datastore), and the app root
picks the theme from it on both platforms (Android: AppCompat's night mode as well, for the window and
system bars; iOS: every Compose root and the SwiftUI tab bar's `preferredColorScheme`). `SeeroTheme`'s
own default is the light theme.

- **No literals in feature code.** No `Color(0x…)`, raw `.dp`/`.sp`, or
  `FontFamily` in `feature/*` or `composeApp`. Screens read `MaterialTheme.*`,
  `SeeroTheme.*`, `SeeroSpacing` and `SeeroMotion` only. Check:
  `grep -rnE --exclude-dir=build "Color\(0x|[^a-zA-Z_][0-9]+(\.[0-9]+)?\.dp\b|FontFamily\(" feature/ composeApp/src`.
- **Coral (`tertiary`) is the action colour and nothing else.** Only
  `SeeroPrimaryButton`, and the hold / sold-out notices on `tertiaryContainer`.
- **Arabic is its own layout.** Use `start`/`end` and `Arrangement`, never
  `left`/`right`. Times and phone numbers stay LTR inside RTL.
- **Western digits, 24h, EGP** in both languages, through `SeeroFormat`. Never a
  platform formatter with the `ar` locale.
- **Images never block.** `ImageGround` paints `surfaceDim` first; title, price,
  duration and CTA render without waiting on images.
