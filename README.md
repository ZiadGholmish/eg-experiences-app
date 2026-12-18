# Seero — mobile app

Kotlin Multiplatform app for booking day trips in Egypt (package root `eg.seero`).
Android and iOS share one Compose Multiplatform UI.

Client of the Seero backend (`../seero-be`). One `/api/v1/**` contract serves this app
and the web client — no route exists for one client only. The contract is
`../seero-be/docs/api/openapi.yaml` (`../docs/api/openapi.yaml` is a symlink to it);
the plan is `../docs/PLAN.md`.

## Tech stack

| | |
|---|---|
| Language | Kotlin 2.4 |
| UI | Compose Multiplatform 1.12 |
| Targets | Android (minSdk 24, compileSdk 37, targetSdk 36), iOS (arm64 + simulator arm64) |
| Build | Gradle 9.7, Android Gradle Plugin 9.3 (KMP modules on `com.android.kotlin.multiplatform.library`) |
| DI | Koin |
| Networking | Ktor 3 (OkHttp on Android, Darwin on iOS) |
| Navigation | AndroidX Navigation Compose, type-safe routes |
| Storage | DataStore Preferences |
| Images | Coil 3 |
| Format | Spotless + ktlint |
| Static checks | detekt 1.23 + Compose rules, Android Lint (see Testing → Static checks) |

## Project structure

```
mobile-app/
├── build-logic/           # Convention plugins: seero.kmp.library / .feature / .app, seero.android.app, …
├── androidApp/            # The Android application: manifest, flavors, BuildConfig, Application/Activity shells
├── composeApp/            # Shared app (KMP library): entry points, DI wiring, nav graph (no screens); the iOS framework
├── core/
│   ├── common/            # AppResult, AppError, AppLanguage
│   ├── network/           # ApiEnvelope, MoneyDto, callApi, HttpClient factory
│   ├── designsystem/      # SeeroTheme, tokens, SeeroFormat, shared components
│   ├── localization/      # ar/en strings, RTL provider, error messages
│   ├── datastore/         # Persisted settings
│   └── testing/           # Test-only: runViewModelTest, screenshot helper
├── feature/
│   ├── splash/
│   ├── trips/             # GET /trips, /trips/{slug}, /trips/{slug}/departures
│   └── booking/           # POST /bookings, GET+cancel /bookings/{ref}
├── architecture-tests/    # JVM: ModuleGraphTest (Konsist), the module rules
└── docs/design-language.md
```

AGP 9 does not let the Kotlin Multiplatform plugin share a module with
`com.android.application`, so the APK is built by `:androidApp`, which depends on
`:composeApp` only and calls its `startApp` / `onDeepLink` (`composeApp/src/androidMain`),
as Swift calls the iOS ones. A `core` module never depends on a `feature` module, and a feature never depends
on another feature; `./gradlew :architecture-tests:test` enforces the whole graph
(see `../.claude/skills/seero-modularization/SKILL.md`).

## Getting started

Prerequisites: JDK 17+ (Gradle 9 runs on 17+), an Android Studio that supports AGP 9.3, Xcode 26 for iOS.

```bash
cp local.properties.example local.properties   # then set sdk.dir
./gradlew installGitHooks                      # once: pre-commit runs spotlessCheck + detekt on staged modules
./gradlew build
```

Run Android against a local backend — start the api deployable first, which
listens on **8084** (see `../seero-be/AGENTS.md`):

```bash
cd ../seero-be && make infra-up
SECURITY_JWT_SECRET='local-dev-signing-key-at-least-32-bytes!!' ./gradlew :api:bootRun
```

Then:

```bash
./gradlew :androidApp:installLocalDebug
```

`10.0.2.2` is the host machine as seen from the Android emulator.

#### A physical Android phone

The `localDebug` build allows plain HTTP only to `10.0.2.2`, `localhost` and
`127.0.0.1` (`androidApp/src/localDebug/network_security_config.xml`), plus one
host of your own: set `LOCAL_LAN_HOST` in `local.properties` to the Mac's LAN
address (`ipconfig getifaddr en0`; a bare IP or hostname, no scheme or port).
The build adds it to that variant's network security config in a generated
resource, so the address never lands in git; without it the build is the same
as before. Every other variant still allows no plain HTTP. It matters for photos:
when the local api's `ASSET_BASE_URL` is the Mac's LAN address (so a physical
iPhone can load them), the image URLs it serves point there, and without
`LOCAL_LAN_HOST` the phone shows only the blurred LQIP placeholders.

```properties
# local.properties (gitignored)
LOCAL_LAN_HOST=192.168.1.20
# Either the api through USB …
LOCAL_BASE_URL=http://localhost:8084/api/v1/   # with: adb reverse tcp:8084 tcp:8084
# … or straight over Wi-Fi (phone and Mac on the same network):
# LOCAL_BASE_URL=http://192.168.1.20:8084/api/v1/
```

The photos load from `LOCAL_LAN_HOST` over Wi-Fi either way (one cleartext
domain covers every port on that host). The address comes from DHCP, so update
it when the router hands the Mac a new one. `./gradlew -p build-logic test`
(also part of `./gradlew build`) checks the generated config.

### Flavors

| Flavor | Base URL | Share-link host (App Links) |
|---|---|---|
| `local` | `LOCAL_BASE_URL` from `local.properties`, default `http://10.0.2.2:8084/api/v1/`; plain HTTP also to `LOCAL_LAN_HOST` when set (localDebug) | `LOCAL_APP_LINK_HOST`, default `localhost`; http and https |
| `dev` | `https://d1epegbe1ipzwy.cloudfront.net/api/v1/` (the deployed dev api) | `d1epegbe1ipzwy.cloudfront.net` |
| `prod` | placeholder — no prod host deployed yet | `seero.eg` |

### iOS

Open `iosApp/iosApp.xcodeproj` in Xcode, pick a simulator and run. The `Compile
Kotlin Framework` build phase calls
`./gradlew :composeApp:embedAndSignAppleFrameworkForXcode` before Swift
compiles, so there is no separate Gradle step. From the command line:

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -configuration Debug -sdk iphonesimulator \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro' build
```

`Configuration/*.xcconfig` are the iOS counterpart of the Android product
flavors: `Debug` builds against `Local.xcconfig`, `Dev` (scheme `iosApp Dev`,
bundle id `eg.seero.app.dev`, M3-M19a) against `Dev.xcconfig`, `LocalOptimized`
(the Local app with the optimised Kotlin framework, see below) against
`LocalOptimized.xcconfig`, `Release` against `Prod.xcconfig`. Real Google/Apple sign-in and push need ids and files only the
account owner has; `docs/setup-signin-push.md` lists each one and where it goes,
and the app builds without any of them. `BASE_URL` reaches Swift through `Info.plist`, and
`ContentView` hands it to the shared entry point:

```swift
MainViewControllerKt.startApp(baseUrl: "…", isDebug: true, appLinkHost: "…", mapViews: …, tabBar: …, selectedTab: …)
// then one Compose root per tab of the SwiftUI TabView (M4-M8):
MainViewControllerKt.TabViewController(tab: AppTab.home)
```

> The simulator reaches a local backend at **`localhost:8084`**, not
> `10.0.2.2` — that alias only means anything to the Android emulator.

### Running on a physical iPhone

A phone cannot reach the Mac's `localhost`, so point it at the Mac's LAN
address — the same problem `LOCAL_BASE_URL` solves for Android:

```bash
cp iosApp/Configuration/Local.private.xcconfig.example \
   iosApp/Configuration/Local.private.xcconfig
ipconfig getifaddr en0     # put this address in the file you just copied
```

`Local.xcconfig` pulls it in with an optional `#include?`, so the simulator
still builds when the file is absent. It is gitignored, and the address is
DHCP — it changes when the router reassigns it.

For a one-off build, pass `BASE_URL` on the `xcodebuild` line instead: a build
setting given on the command line overrides every xcconfig, and the `/$()/`
trick is only needed inside xcconfig files (where `//` starts a comment):

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration LocalOptimized \
  -destination 'platform=iOS,name=<your iPhone>' -allowProvisioningUpdates \
  BASE_URL="http://$(ipconfig getifaddr en0):8084/api/v1/" build
```

Plain HTTP to the LAN address (the api, and the photos when the local api's
`ASSET_BASE_URL` is that address) needs no per-IP setting: `Info.plist` sets
`NSAllowsLocalNetworking`, which Apple documents as letting ATS connect to
"unqualified domains, `.local` domains, and IP addresses using IPv4 or IPv6"
(iOS 17 stopped allowing IP addresses by default, so the key is what does it).
Confirmed on a physical iPhone. This is the iOS side of Android's `LOCAL_LAN_HOST`.

Signing is automatic against `DEVELOPMENT_TEAM = 474WXSCVBC`. Simulator builds
are ad-hoc signed (`CODE_SIGNING_ALLOWED[sdk=iphonesimulator*] = NO`), so
anyone can run one without that team; a device build needs their own.

### The optimised Kotlin framework (`LocalOptimized`, MV-M16)

**Use `LocalOptimized` for any iPhone build you try or show.** A `Debug` build links the **debug** Kotlin/Native framework: unoptimised, it
scrolls with hitches and runs warm by itself, so never judge smoothness or heat
on it. A `Release` build signs only with the `eg.seero.app` profile (push, Sign
in with Apple, associated domains). The `LocalOptimized` configuration is the
Local app (bundle id `eg.seero.app.local`, the LAN api, development signing,
fake sign-in) with the **release** framework:

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -configuration LocalOptimized \
  -destination 'id=<xcodebuild device id>' -allowProvisioningUpdates \
  BASE_URL="http://$(ipconfig getifaddr en0):8084/api/v1/" build
xcrun devicectl device install app --device <devicectl id> \
  <derived data>/Build/Products/LocalOptimized-iphoneos/Seero.app
```

`-configuration LocalOptimized` picks `Configuration/LocalOptimized.xcconfig`
(Local plus `KOTLIN_FRAMEWORK_BUILD_TYPE = release`); `-allowProvisioningUpdates`
lets Xcode make the development profile; `devicectl … install` replaces the app
and keeps its data (the signed-in session). It is not a Release build in every
respect: Swift keeps `DEBUG` (fake sign-in needs it), so the app also runs with
`isDebug` and Ktor's request logging (INFO) on. Keep that in mind when reading
its numbers. Expect the release link
(`linkReleaseFrameworkIosArm64`) to take several minutes.

Why a configuration of its own: `embedAndSignAppleFrameworkForXcode` takes the
framework's build type from `CONFIGURATION` when it is named `Debug` or
`Release` and reads `KOTLIN_FRAMEWORK_BUILD_TYPE` only for any other name, so
`-configuration Debug KOTLIN_FRAMEWORK_BUILD_TYPE=release` still links debug.

### Measuring scrolling (`iosAppUITests`, MV-M16)

`iosAppUITests/ScrollHitchTests` (scheme `iosAppScrollTests`, LocalOptimized by
default; the `iosApp` scheme's Test action stays empty, so it needs no api) opens
Home, a trip page, My trips, Hosts and host
mode (Departures, a manifest, Earnings: it signs in with the host account given
as `TEST_RUNNER_SEERO_UITEST_HOST_EMAIL`/`TEST_RUNNER_SEERO_UITEST_HOST_PASSWORD`
on the xcodebuild line, and skips them without one; the manifest is the row whose
day label `TEST_RUNNER_SEERO_UITEST_MANIFEST_DAY` gives, e.g. `"Fri 20 Nov"`, else the
first). Each test first waits for something only the loaded list shows and fails
on a skeleton or an error page; My trips is skipped when signed out
and flings each down and back up at a fixed speed. It measures nothing itself
(`XCTHitchMetric` reported zero hitches even for a Debug build on the iPhone: it
does not see Compose's Metal layer); something outside the app does. Not part of
any gate: it needs a running local api with data.

**On the simulator**, the app's frame probe (Debug and LocalOptimized only, and
only with `TEST_RUNNER_SEERO_UITEST_FRAME_PROBE=1`: on a phone its 120 Hz display
link would itself cost frames) logs the main thread's late frames every 5 s while
the tests run; Instruments' Animation
Hitches does not run on a simulator. Good for comparing two builds, not for
absolute numbers:

```bash
TEST_RUNNER_SEERO_UITEST_FRAME_PROBE=1 xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosAppScrollTests \
  -configuration LocalOptimized \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro Max' BASE_URL="http://localhost:8084/api/v1/" \
  -only-testing:iosAppUITests/ScrollHitchTests/testHomeScroll test
xcrun simctl spawn booted log show --last 10m --predicate 'eventMessage CONTAINS "SeeroFrameProbe"'
```

**On the iPhone** (the real numbers), Instruments' Animation Hitches records the
app while the test scrolls it:

1. Once, on the phone: unlock it, turn on Settings → Developer → Enable UI
   Automation and enter the passcode when the first run asks. A locked phone fails
   with "Authentication cancelled" or "Not authorized for performing UI testing
   actions".
2. Over Wi-Fi, XCUITest could not launch the app itself ("Failed to get launch
   progress"), so build once with `xcodebuild -scheme iosAppScrollTests
   -configuration LocalOptimized -destination 'id=<xcodebuild id>'
   -allowProvisioningUpdates BASE_URL=… build-for-testing` and run the test in
   attach mode: `TEST_RUNNER_SEERO_UITEST_ATTACH=1
   xcodebuild test-without-building -xctestrun <…>.xctestrun -destination
   'id=<xcodebuild id>' -only-testing:iosAppUITests/ScrollHitchTests/testHostsScroll`
   (`TEST_RUNNER_` hands the variable to the test; the test waits up to 2 min for
   the app). Once xcodebuild has installed the app (its log says "Start Test at"),
   start it with `xcrun devicectl device process launch --device <devicectl id>
   --terminate-existing --json-output launch.json eg.seero.app.local` and take the
   pid from `launch.json` (`result.process.processIdentifier`).
3. At once: `xcrun xctrace record --template 'Animation Hitches' --device
   <xcodebuild id> --attach <pid> --time-limit 100s --output hosts.trace`.
   `xctrace` takes the xcodebuild id (`xcrun xctrace list devices`), not the
   devicectl one. Let it end on `--time-limit`: a recording stopped with Ctrl-C
   keeps no frames.
4. `xcrun xctrace export --input hosts.trace --xpath
   '/trace-toc/run[@number="1"]/data/table[@schema="hitches"]'` lists each hitch
   (start, duration, cause); the hitch ratio is their total over the scrolling
   time, in ms per s (Apple: under 5 good, over 10 bad).

## Deep links

`https://<host>/t/{slug}` opens the trip page, with the trip list under it so back goes to the list.
`https://<host>/c/{slug}` (MC-M1) opens a campaign's page (a collection of trips) the same way.
Since MDL-M2: `https://<host>/h/{slug}` opens a host's page; `https://<host>/s?q=&category=` opens search
with `q` in the field and searched (`+` is a space, as the server writes it), or with a `category` alone that
category's page (a `category` beside a `q` is not applied: search draws no category chips); `https://<host>/b/{ref}`
opens the booking's ticket when the phone keeps it, otherwise the browser. Each has a `seero://` form, the page's
letter as the host: `seero://t/{slug}`, `seero://c/{slug}`, `seero://h/{slug}`, `seero://s?q=…`, `seero://b/{ref}`
(one scheme in every flavor: with two flavors installed, Android asks which app opens it, iOS picks one arbitrarily). Android claims the https forms with an App Links intent filter (`autoVerify="true"`), iOS with the Associated
Domains entitlement (`applinks:<host>`). The backend proves the app owns the host by serving
`/.well-known/assetlinks.json` and `/.well-known/apple-app-site-association` (seero-be M1-B5).

- **One parser for both platforms**: `composeApp/.../deeplink/DeepLink.kt`. It accepts only the
  flavor's host (any port), https (plus http in `local`), `/t/{slug}`, `/c/{slug}`, `/h/{slug}` or `/b/{ref}`
  with an optional trailing slash, or `/s`, and a slug that passes the backend's `chk_trip_slug` rule
  (`^[a-z0-9]+(-[a-z0-9]+)*$`, at most 160 characters for a trip, 80 for a campaign or a host). It reads `?lang=`
  (`ar`/`en`) on a trip, host or search link and switches the app to it first. Anything else opens the trip list.
- **Host per environment**: the `appLinks(...)` call per flavor in `androidApp/build.gradle.kts`
  fills both the manifest placeholder and `BuildConfig.APP_LINK_HOST`. On iOS it is `APP_LINK_HOST`
  in `Configuration/*.xcconfig`, which fills both `Info.plist` and `iosApp/iosApp.entitlements`.
- **Cold and warm start**: `MainActivity` is `singleTask`, so a link tapped while the app runs
  arrives in `onNewIntent`. The link waits in `DeepLinkInbox` until splash has handed over to the
  list, and `AppNavHost` opens it then.

### Trying it on the emulator

With the api running locally (it serves the share page itself at `http://localhost:8084/t/{slug}`):

```bash
./gradlew :androidApp:installLocalDebug
# -W waits for the launch to finish; -a/-d are the VIEW action and the link;
# the trailing package name sends the intent straight to this app, so it works
# before (and without) App Links verification.
adb shell am start -W -a android.intent.action.VIEW \
  -d "https://localhost/t/burullus-dawn" eg.seero.app.local
```

The trip page opens over the list; back goes to the list. Run it again while the app is open and it
navigates there (`am start` reports the intent was delivered to the running instance). A bad slug
(`/t/Bad_Slug`) opens the list. The other kinds (MDL-M2), in the scheme form, which needs no verification. Quote
the whole command for `adb shell`, which runs it through the phone's shell, where a bare `&` would end it:

```bash
adb shell "am start -W -a android.intent.action.VIEW -d 'seero://h/burullus-travels' eg.seero.app.local"
adb shell "am start -W -a android.intent.action.VIEW -d 'seero://s?q=lake+birds&lang=en' eg.seero.app.local"
adb shell "am start -W -a android.intent.action.VIEW -d 'seero://b/BRL-7K4M2X9P' eg.seero.app.local"
```

### Verifying App Links (`autoVerify`) locally

Without verification Android shows a chooser or opens the browser for a link that does not name the
package. Verification needs three things to match:

1. **The fingerprint.** Local builds are signed with the debug keystore. Get its SHA-256:

   ```bash
   ./gradlew :androidApp:signingReport   # the `localDebug` variant's "SHA-256" line
   ```

   and start the api with it (the package name already defaults to `eg.seero.app.local` in
   `api-local.yml`):

   ```bash
   SITE_APP_LINKS_ANDROID_SHA256_CERT_FINGERPRINTS='AB:CD:…' \
   SECURITY_JWT_SECRET='local-dev-signing-key-at-least-32-bytes!!' ./gradlew :api:bootRun
   ```

   Check it: `curl -s localhost:8084/.well-known/assetlinks.json`.
2. **A public https host on port 443.** Android fetches `https://<host>/.well-known/assetlinks.json`
   with no redirects, so `localhost`, `10.0.2.2` and plain http never verify. Put the api behind an
   https tunnel (e.g. `ngrok http 8084`), start it with `SITE_PUBLIC_BASE_URL=https://<tunnel host>`,
   and set `LOCAL_APP_LINK_HOST=<tunnel host>` in `local.properties`, then reinstall.
3. **Ask Android to verify**, then read the result:

   ```bash
   adb shell pm verify-app-links --re-verify eg.seero.app.local
   adb shell pm get-app-links eg.seero.app.local      # want: <tunnel host>: verified
   ```

To skip verification while developing, approve the host by hand instead:
`adb shell pm set-app-links-user-selection --user 0 --package eg.seero.app.local true localhost`.

### Universal Links (iOS)

Universal Links need a public https host serving the AASA with the real team id
(`SITE_APP_LINKS_IOS_TEAM_ID`; `api-local.yml` ships `TEAMID0000`) and bundle id, and a signing
team whose profile has the Associated Domains capability. So only `Dev.xcconfig` and
`Prod.xcconfig` set `CODE_SIGN_ENTITLEMENTS`; the local Debug build has no entitlement, which keeps
it signable by a personal team. `ContentView` hands every URL from `onOpenURL` /
`onContinueUserActivity` to `MainViewControllerKt.onDeepLink(url:)`.

## Testing

| What | Command |
|---|---|
| All unit tests, Android JVM + iOS simulator | `./gradlew allTests` |
| Screenshot check against the committed goldens | `./gradlew verifyRoborazziAndroidHostTest` |
| Re-record goldens after an intended UI change | `./gradlew recordRoborazziAndroidHostTest` (then review the PNG diff before staging) |
| Android app against a local backend | `./gradlew :androidApp:assembleLocalDebug` |
| Static checks (detekt, Android Lint, Spotless) | `./gradlew spotlessCheck detekt lint` (all part of `check`); see Static checks below |
| Coverage, `core:*` + view models | `./gradlew koverHtmlReportMobile` → `build/reports/kover/htmlMobile/index.html` |
| Coverage gate | `./gradlew koverVerifyMobile` (also part of `check`) |
| String-resource lint (`\'`, bare `%s`/`%d`) | `./gradlew checkStringResources` (every module; also part of `check`) |
| Module graph, no screens in `:composeApp`, no design literals in features, feature layout + `internal` | `./gradlew :architecture-tests:test` (also part of `build`) |

- **View models:** `commonTest`, hand-written fake repositories, and
  `runViewModelTest { … }` from `core:testing`, which points `Dispatchers.Main`
  at the test scheduler. Template: `feature/trip-listing/.../CategoryTripsViewModelTest.kt`
  with `FakeTripRepository`.
- **Screenshots:** Roborazzi on Robolectric (Android JVM, native graphics), in
  each module's `src/androidHostTest/` (AGP 9's name for Android unit tests); goldens are committed in
  `src/androidHostTest/screenshots/`. The shots render through
  `ProvideAppLanguage` + `SeeroTheme` like the app, on an English "device", so the
  Arabic goldens also prove the app language beats the device language and that
  the real Manrope / IBM Plex Sans Arabic faces load. Plain `testAndroidHostTest`
  (part of `build`) renders them without comparing; only `verify…` fails on a
  pixel difference.
- **Static checks (M3-M17):**
  - **detekt** runs on every module and every source set (`commonMain`, `androidMain`, `iosMain` and the
    tests), from the `seero.kmp.library` / `seero.kmp.app` / `seero.android.app` conventions (build-logic
    `Detekt.kt`), with mrmans0n's Compose rules. One config, `config/detekt/detekt.yml`, on top of detekt's
    defaults like seero-be's; every override there says why. `./gradlew detekt` (or `:module:detekt`);
    reports in `<module>/build/reports/detekt/`. A module's `detekt-baseline.xml`, when there is one, lists
    findings that are known and deferred; each is explained in the table below.
  - **Android Lint** on the Android side of every module (`lint`), and on the app with its dependencies
    (`:androidApp:lintLocalDebug`, `checkDependencies`, so unused resources are seen across modules).
    Warnings are errors; `lint.xml` turns off only the checks that disagree with a deliberate choice
    (each with its reason). Reports in `<module>/build/reports/lint-results*.html`. In-code suppressions, each with
    its reason next to it: `@SuppressLint`/`@Suppress` on `PushPermissions.NOTIFICATIONS` (InlinedApi),
    `holdRemindersInUse` and `ContinueBookingViewModel.lifecycle` (StaticFieldLeak), `seeroAnimateItem`
    (ModifierFactoryExtensionFunction), and `tools:ignore="UnusedAttribute"` on the manifest's `<application>`
    (`enableOnBackInvokedCallback`, read from API 33 only).
  - **detekt baseline** (M3-M17): 17 findings known and deferred, in the modules' `detekt-baseline.xml`. Each is
    real but its fix is a refactor of its own (with screenshot risk, or Swift changes this step could not build
    and run), not a static-check fix. Remove an entry when its code is reworked; never add one without a line here.

    | Rule | Where | Why it waits |
    |---|---|---|
    | CyclomaticComplexMethod (9) | `SeeroFormField`, `PhotoCorners` (TripCard), `TripListScreen`, `HoldScreen`, `DateRow` (BookingFormParts), `LineCard` (HostEarningsPane), `SeatBar` (ManifestParts), `TripMap` (iOS), `TripFacts` (TripOverview) | Deferred: each composable branches on its screen's state; splitting it is a refactor of its own, with a review of its goldens |
    | ContentSlotReused (2) | `TripListScreen` (`header`), `HostModeScreen` (`earnings`) | The fix (`movableContentOf`) keeps the slot's state across the loading/loaded switch: a behaviour change |
    | LongParameterList (2) | `startApp` (Android `AndroidEntry.kt`, iOS `MainViewController.kt`) | The platform entry points `:androidApp` and Swift call; a config object means changing both shells, iOS untestable here |
    | LongParameterList (2) | `TripMapNativeStart`, `TripMapNativeMarker` (feature:map iosMain, `TripMapNativeViews.kt`) | Plain values Swift builds (the Google Maps SDK bridge); same as above |
    | LongParameterList (1) | `InstallRegistrar` constructor | Koin constructor injection of its collaborators; grouping them is a DI change |
    | LongParameterList (1) | `listBody` (PagedTripList) | The shared paged list's state and callbacks; a holder type is a core:catalog API change for every list |
  - **Pre-commit hook** (`.githooks/pre-commit`): `./gradlew installGitHooks` once per clone sets
    `git config core.hooksPath .githooks`. On commit it runs `spotlessCheck` + `detekt` on the modules whose
    Kotlin is staged (the whole app when `config/detekt/`, the version catalog or `build-logic/` changes), and
    stops the commit with the findings. Lint is too slow for a commit: it runs in `check` and CI.
    `git commit --no-verify` skips the hook; `./gradlew check` runs the same checks (and the CI job, once M7 adds
    it). The hook checks those modules' working tree, so stage whole files. `core.hooksPath` is set in the
    repository's shared git config, so it applies to every worktree: a worktree on a branch from before M3-M17
    (no `.githooks/`) runs no pre-commit hook at all.
- **Transient errors** (the screen stays usable): inject `AppErrorController`
  into the view model and call `show(error)`; the app root's `SeeroErrorHost`
  shows it as a localized snackbar. A message leaves the queue only when its
  snackbar times out, so one on screen during a language switch or an Activity
  recreation is shown again (in the new language, for a fresh 4 s); process
  death drops the queue. Errors that *are* the screen's state stay in
  the `UiState`.

### End to end against the e2e stack (ME-3)

`maestro/run.sh` runs the app on the Android emulator and the iOS simulator against seero-be's e2e stack (fresh images,
empty volumes, fixed clock from Mon 4 Jan 2027 08:00 Cairo, no internet; `../seero-be/AGENTS.md` → End-to-end system
tests). Five Maestro flows, each in Arabic and in English, on each platform:

- `maestro/flows/sign-in.yaml`: Profile → "Continue with Google" (the local build's fake sign-in) → profile put off →
  Profile shows the account and "Sign out".
- `maestro/flows/book-and-pay.yaml`: Home → the suite's seeded trip → its date, two people, name and mobile → hold →
  pay: the fake sign-in at the payment gate, Vodafone Cash → the stack's fake checkout page, **Pay** → back in the app
  through the return link → the confirmation, whose reference must be the page's and CONFIRMED on the server.
- `maestro/flows/declined.yaml` (ME-3c): the same way to the payment with the fake provider's declining payer
  `01000000402` (402 `PAYMENT_DECLINED`): the app's "didn't go through" line, Pay ready again, the booking HELD.
- `maestro/flows/provider-down.yaml` (ME-3c): payer `01000000503` (the fake provider unreachable: 500
  `INTERNAL_ERROR`): the app's generic "Something went wrong. Try again." line, the booking HELD.
- `maestro/flows/page-fail.yaml` (ME-3c): the checkout page's **Fail** → back in the app through the return link →
  the "didn't go through" line (the app reads HELD after a started payment), the booking HELD.

The booking flows share `common/hold-and-pay.yaml` (browse → hold → the sign-in gate → pay), `common/checkout.yaml`
(the page) and `common/payment-refused.yaml` (the failure end).

```bash
cd ../seero-be
docker compose -p seero-e2e ps            # must be empty (or: make e2e-down)
make e2e KEEP=1 ONLY=SEED                # build, start, seed SEED-01, keep it up (SKIP_BUILD=1 reuses the images)
cd ../mobile-app
~/Library/Android/sdk/emulator/emulator -avd Pixel_9_Pro_XL &   # an emulator; never a physical phone
maestro/run.sh                           # android and ios (or: maestro/run.sh android | ios)
cd ../seero-be && make e2e-down           # remove the stack (containers, networks, volumes)
```

Run it again on a fresh stack (`make e2e-down && make e2e KEEP=1 ONLY=SEED SKIP_BUILD=1`): the seed refuses a stack
that already holds its data (fixed names). Reports (JUnit per flow) and screenshots land in `build/maestro/`.

How it works:

- **Seed over HTTP** (`maestro/support/stack.mjs setup`, Node, no dependencies): as staff (the stack's fixture ADMIN), a
  host "Lagoon Boats", its published trip "Sunrise sail on Burullus" (`maestro-sunrise-sail`, 300 EGP, SEED-01's places
  and photo) and one date, Thu 7 Jan 2027 06:00, 40 seats. Each booking flow takes 2 (32 in a run; the failure
  flows keep theirs held).
- **The app against the stack, no committed default changed.** Android: `-PLOCAL_BASE_URL=http://10.0.2.2:18084/api/v1/
  -PLOCAL_PAYMENT_RETURN_URL=eg.seero.app.local://checkout` (a `-P` beats `local.properties`,
  `androidApp/build.gradle.kts`); iOS: `xcodebuild … BASE_URL=http://127.0.0.1:18084/api/v1/
  PAYMENT_RETURN_URL=eg.seero.app.local://checkout` (on the command line `//` is not an xcconfig comment). The stack
  lists that return prefix (seero-be ME-3b). Both are the `local`/Debug builds, whose fake sign-in makes the ID tokens
  the stack's fake verifier takes. Note that a Gradle property also comes from `~/.gradle/gradle.properties` or an
  `ORG_GRADLE_PROJECT_LOCAL_BASE_URL` variable, and then beats `local.properties` too; it only ever reaches the `local`
  flavor's BuildConfig. Each flow starts with `clearState`, so a fresh install (a new device id in DataStore) signs in
  as a fresh customer.
- **Paying with the fake provider (ME-3c).** The app starts a Vodafone Cash payment with its return link; the stack's
  fake provider answers with its hosted checkout page, `/e2e/checkout/<providerRef>?returnUrl=…` on the address the app
  reached the api at (`10.0.2.2:18084` from the emulator, `127.0.0.1:18084` from the simulator). It opens in a Custom
  Tab / `ASWebAuthenticationSession` (on iOS after the system's "… Wants to Use … to Sign In" alert, Continue). The
  flow taps the page's Pay or Fail button: the page posts the provider's signed callback itself and redirects (302) to
  `eg.seero.app.local://checkout/<ref>`. Android's Custom Tab hands that link to the app (`MainActivity`, `singleTask`),
  iOS's session closes on its scheme; the app then reads the booking from the server. Nothing runs on the runner's side
  and nothing is pressed to leave the browser. `scripts/booking.js` checks the result on the server: the guest's booking
  (one phone per platform, language and flow) read through the console as the stack's fixture staff account.
  `test_cash` is not used: the e2e profile does not offer it, and the step is about the provider path.
- **Selectors**: test tags (Android reports them as resource ids in debug builds only: `composeApp`'s root sets
  `testTagsAsResourceId` when `startApp` gets `isDebug`; iOS as accessibility identifiers), the seeded trip's tag
  `trip_row:maestro-sunrise-sail`, and, where there is no tag (a modal sheet is its own window on Android), the app's
  copy from `maestro/flows/scripts/strings.js`. Each copy entry names its `core:localization` key, and
  `node maestro/support/check-strings.mjs` (run first by `run.sh`) fails when one no longer matches either `strings.xml`.
- **iOS system alert**: the checkout's "… Wants to Use … to Sign In" alert (Continue) is in the simulator's language; `run.sh` sets
  the simulator to English (and restarts it) when it is not.
- **Rate limits**: every request reaches the stack from one forwarder address. A full run is 20 flows (16 holds, 2 seats each on the
  suite's 40-seat date, the failure flows' held to the end): within the api's per-address budgets (60 sign-ins, holds
  and device registrations per 10 minutes).

Env: `ANDROID_SERIAL` (default `emulator-5554`; anything not `emulator-…` is refused), `IOS_SIMULATOR` (`iPhone 17
Pro`), `E2E_API_URL`/`E2E_ADMIN_URL`, `SKIP_BUILD=1` (install the last build). The runner neither
starts nor stops the stack or the emulator; it boots the simulator if needed (shut it down with
`xcrun simctl shutdown all`). It installs its builds as `eg.seero.app.local` on the emulator and the simulator, replacing a local
install there: afterwards "Seero Local" points at the (removed) stack until you reinstall a local build.

## Known gaps

- **No payment step.** `BookingScreen` goes from a seat *hold* straight to the
  confirmation screen, because the backend has no payment endpoint yet. Until
  Paymob lands, a "confirmed" booking is an unpaid hold.
- **No prod host.** The `prod` base URL is an `example.invalid` placeholder on both
  platforms; `local` and `dev` reach real backends.
- **Trip photos 404.** `AssetUrlResolver` builds `/assets/<key>` URLs, but the
  api deployable serves no such route and answers 401, so every card renders an
  empty image box.
- **Neither app is signable for a store.** The Android release build (`:androidApp`) uses the
  debug keystore, and the iOS target has an empty `AppIcon` asset.
- **No install referrer.** The Play Store link carries `referrer=slug%3D<slug>` (a campaign page's
  `referrer=collection%3D<slug>`, a host page's `referrer=host%3D<slug>`), and `DeepLinkParser.parseInstallReferrer`
  reads all three (MDL-M2), but nothing calls it yet: the Play Install Referrer client is M7-M1's. A first launch after
  installing from a share link opens the list, not the trip, campaign or host.
- **A `/b/{ref}` link** (MDL-M2) opens the booking's ticket only when the phone keeps that booking (the signed-in
  account's, once My trips or its details have read it) or holds its seats; otherwise it goes on to the browser
  (Android: a browser by package; iOS: Safari's sheet), where the page asks for the phone number.
- **Design tokens are provisional** until the claude.ai/design system is synced
  — see `docs/design-language.md`.

## Contributing

1. Branch: `git checkout -b feature/thing`.
2. `./gradlew spotlessApply && ./gradlew build`.
3. Read `AGENTS.md` — especially the RTL, seat-inventory and hold-timer rules.
