#!/usr/bin/env bash
# ME-3: the app end to end, Maestro on the Android emulator and the iOS simulator against seero-be's e2e stack.
#
#   maestro/run.sh [android|ios|all]      (default: all)
#
# Needs: the e2e stack up and unused by this suite (seero-be: `make e2e KEEP=1 ONLY=SEED`), and for Android a running
# emulator (never a physical phone: the runner refuses any serial that is not `emulator-…`). The iOS simulator is booted
# here if it is not. See README → "End to end against the e2e stack (ME-3)".
#
# What it does:
#   1. seeds this suite's host, trip and date through the console's API (maestro/support/stack.mjs setup);
#   2. per platform: builds the app against the stack with its payment return link (a command-line override;
#      local.properties and the xcconfigs stay as they are), installs it, and runs each flow in Arabic and in English:
#      sign-in, book-and-pay (Pay on the stack's fake checkout page), declined, provider-down and page-fail.
# Reports and screenshots: build/maestro/<platform>/ (JUnit: build/maestro/<platform>-<flow>-<lang>.xml).
#
# Env: ANDROID_SERIAL (emulator-5554), IOS_SIMULATOR (iPhone 17 Pro), E2E_API_URL / E2E_ADMIN_URL
# (http://127.0.0.1:18084 / :18082), SKIP_BUILD=1 (install the last build).
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)
PLATFORMS=${1:-all}
ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
IOS_SIMULATOR=${IOS_SIMULATOR:-iPhone 17 Pro}
API_URL=${E2E_API_URL:-http://127.0.0.1:18084}
ADMIN_URL=${E2E_ADMIN_URL:-http://127.0.0.1:18082}
OUT=$ROOT/build/maestro
APP_ID=eg.seero.app.local
# The checkout page sends the browser back here (the manifest / CFBundleURLTypes claim the scheme; the e2e stack lists
# the prefix in PAYMENT_RETURN_URL_PREFIXES, ME-3b). The app adds /<ref>.
PAYMENT_RETURN_URL=eg.seero.app.local://checkout
FLOWS=(sign-in book-and-pay declined provider-down page-fail)

# The stack's api as each platform reaches it: the emulator's 10.0.2.2 is the Mac; the simulator shares the Mac's network.
ANDROID_BASE_URL="http://10.0.2.2:${API_URL##*:}/api/v1/"
IOS_BASE_URL="$API_URL/api/v1/"

case $PLATFORMS in
  android | ios | all) ;;
  *)
    echo "usage: maestro/run.sh [android|ios|all]" >&2
    exit 2
    ;;
esac

say() { printf '\n== maestro: %s\n' "$*"; }

if ! curl -fsS "$API_URL/e2e/clock" >/dev/null; then
  echo "The e2e stack is not up at $API_URL. In seero-be: make e2e KEEP=1 ONLY=SEED" >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT"

say "checking the flows' copy against core:localization"
node maestro/support/check-strings.mjs

say "seeding the suite's trip"
node maestro/support/stack.mjs setup

# One guest phone per platform, language and flow (the guest's mobile finds the flow's booking on the server, and a
# phone's own holds never meet another flow's): 0100000<flow>8<platform><language>. Never a fake provider's scripted
# payer (…202, …402, …503).
phone_for() {
  local platform=$1 lang=$2 flow=$3 p l f
  case $platform in android) p=1 ;; ios) p=2 ;; esac
  case $lang in ar) l=1 ;; en) l=2 ;; esac
  case $flow in sign-in | book-and-pay) f=0 ;; declined) f=1 ;; provider-down) f=2 ;; page-fail) f=3 ;; esac
  echo "0100000${f}8${p}${l}"
}

FAILED=0

run_flows() {
  local platform=$1 device=$2
  for lang in ar en; do
    for flow in "${FLOWS[@]}"; do
      say "$platform $lang $flow"
      if ! maestro --device "$device" test "maestro/flows/$flow.yaml" \
        -e APP_ID="$APP_ID" -e PLATFORM="$platform" -e LANG="$lang" -e FLOW="$flow" \
        -e PHONE="$(phone_for "$platform" "$lang" "$flow")" -e GUEST="Maestro Traveller" -e ADMIN_URL="$ADMIN_URL" \
        --format junit --output "$OUT/$platform-$flow-$lang.xml" \
        --test-output-dir "$OUT/$platform"; then
        FAILED=1
      fi
    done
  done
}

run_android() {
  case $ANDROID_SERIAL in
    emulator-*) ;;
    *)
      echo "ANDROID_SERIAL=$ANDROID_SERIAL is not an emulator: this suite never installs on a physical phone" >&2
      exit 1
      ;;
  esac
  if ! adb -s "$ANDROID_SERIAL" get-state >/dev/null 2>&1; then
    echo "No emulator $ANDROID_SERIAL. Start one: ~/Library/Android/sdk/emulator/emulator -avd <name>" >&2
    exit 1
  fi
  if [[ ${SKIP_BUILD:-} != 1 ]]; then
    say "android: building against $ANDROID_BASE_URL"
    # -P beats local.properties (androidApp/build.gradle.kts): the stack's api and the app's payment return link.
    ./gradlew :androidApp:assembleLocalDebug -PLOCAL_BASE_URL="$ANDROID_BASE_URL" \
      -PLOCAL_PAYMENT_RETURN_URL="$PAYMENT_RETURN_URL" -q
  fi
  adb -s "$ANDROID_SERIAL" install -r androidApp/build/outputs/apk/local/debug/androidApp-local-debug.apk
  # An emulator left alone turns its screen off, and Maestro then sees only black: wake it and keep it on while charging.
  adb -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_WAKEUP
  adb -s "$ANDROID_SERIAL" shell wm dismiss-keyguard
  adb -s "$ANDROID_SERIAL" shell svc power stayon true
  run_flows android "$ANDROID_SERIAL"
}

run_ios() {
  local udid
  udid=$(xcrun simctl list devices available -j | node -e '
    const name = process.argv[1];
    const all = Object.values(JSON.parse(require("fs").readFileSync(0, "utf8")).devices).flat();
    const device = all.find((d) => d.name === name);
    if (!device) process.exit(1);
    console.log(device.udid);' "$IOS_SIMULATOR") || {
    echo "No simulator named \"$IOS_SIMULATOR\"" >&2
    exit 1
  }
  if [[ ${SKIP_BUILD:-} != 1 ]]; then
    say "ios: building against $IOS_BASE_URL"
    # A build setting on the command line beats every xcconfig (README → Running on a physical iPhone); unlike in an
    # xcconfig, its `//` is not a comment.
    xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -sdk iphonesimulator \
      -destination "id=$udid" -derivedDataPath build/maestro-ios-derived \
      BASE_URL="$IOS_BASE_URL" PAYMENT_RETURN_URL="$PAYMENT_RETURN_URL" build -quiet
  fi
  xcrun simctl boot "$udid" 2>/dev/null || true
  xcrun simctl bootstatus "$udid" -b >/dev/null
  # The checkout's system alert ("… Wants to Use … to Sign In", Continue) is in the simulator's language, and
  # checkout.yaml matches its English text: pin the simulator to English (the app's own language is set in the app).
  # A changed system language needs a restart to take effect.
  if [[ $(xcrun simctl spawn "$udid" defaults read -g AppleLanguages 2>/dev/null | tr -d ' \n"()') != en* ]]; then
    say "ios: setting the simulator's language to English"
    xcrun simctl spawn "$udid" defaults write -g AppleLanguages -array en
    xcrun simctl spawn "$udid" defaults write -g AppleLocale -string en_US
    xcrun simctl shutdown "$udid"
    xcrun simctl boot "$udid"
    xcrun simctl bootstatus "$udid" -b >/dev/null
  fi
  xcrun simctl install "$udid" build/maestro-ios-derived/Build/Products/Debug-iphonesimulator/Seero.app
  run_flows ios "$udid"
}

[[ $PLATFORMS == android || $PLATFORMS == all ]] && run_android
[[ $PLATFORMS == ios || $PLATFORMS == all ]] && run_ios

if [[ $FAILED == 1 ]]; then
  say "FAILED: reports in $OUT"
  exit 1
fi
say "all flows passed: reports and screenshots in $OUT"
