#!/usr/bin/env bash
# ME-3: the app end to end, Maestro on the Android emulator and the iOS simulator against bahr-be's e2e stack.
#
#   maestro/run.sh [android|ios|all]      (default: all)
#
# Needs: the e2e stack up and unused by this suite (bahr-be: `make e2e KEEP=1 ONLY=SEED`), and for Android a running
# emulator (never a physical phone: the runner refuses any serial that is not `emulator-…`). The iOS simulator is booted
# here if it is not. See README → "End to end against the e2e stack (ME-3)".
#
# What it does:
#   1. seeds this suite's host, trip and date through the console's API (maestro/support/stack.mjs setup);
#   2. starts the fake payment provider's "the payer paid" endpoint on 127.0.0.1:$PROVIDER_PORT (stopped on exit);
#   3. per platform: builds the app against the stack (a command-line override; local.properties and the xcconfigs
#      stay as they are), installs it, and runs sign-in.yaml and book-and-pay.yaml in Arabic and in English.
# Reports and screenshots: build/maestro/<platform>/ (JUnit: build/maestro/<platform>-<flow>-<lang>.xml).
#
# Env: ANDROID_SERIAL (emulator-5554), IOS_SIMULATOR (iPhone 17 Pro), PROVIDER_PORT (18090), E2E_API_URL / E2E_ADMIN_URL
# (http://127.0.0.1:18084 / :18082), E2E_WEBHOOK_SECRET (read from the stack's api container by default),
# SKIP_BUILD=1 (install the last build).
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)
PLATFORMS=${1:-all}
ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
IOS_SIMULATOR=${IOS_SIMULATOR:-iPhone 17 Pro}
export PROVIDER_PORT=${PROVIDER_PORT:-18090}
API_URL=${E2E_API_URL:-http://127.0.0.1:18084}
OUT=$ROOT/build/maestro
APP_ID=eg.bahr.app.local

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
  echo "The e2e stack is not up at $API_URL. In bahr-be: make e2e KEEP=1 ONLY=SEED" >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT"

say "checking the flows' copy against core:localization"
node maestro/support/check-strings.mjs

say "seeding the suite's trip"
node maestro/support/stack.mjs setup

say "starting the fake provider on 127.0.0.1:$PROVIDER_PORT"
node maestro/support/stack.mjs provider >"$OUT/provider.log" 2>&1 &
PROVIDER_PID=$!
trap 'kill "$PROVIDER_PID" 2>/dev/null || true' EXIT
for _ in $(seq 1 20); do
  curl -fsS "http://127.0.0.1:$PROVIDER_PORT/health" >/dev/null 2>&1 && break
  sleep 0.5
done
curl -fsS "http://127.0.0.1:$PROVIDER_PORT/health" >/dev/null

# One guest phone per platform and language: the fake provider finds the booking to pay by it.
phone_for() {
  case "$1-$2" in
    android-ar) echo 01000000811 ;;
    android-en) echo 01000000812 ;;
    ios-ar) echo 01000000821 ;;
    ios-en) echo 01000000822 ;;
  esac
}

FAILED=0

run_flows() {
  local platform=$1 device=$2
  for lang in ar en; do
    for flow in sign-in book-and-pay; do
      say "$platform $lang $flow"
      if ! maestro --device "$device" test "maestro/flows/$flow.yaml" \
        -e APP_ID="$APP_ID" -e PLATFORM="$platform" -e LANG="$lang" \
        -e PHONE="$(phone_for "$platform" "$lang")" -e GUEST="Maestro Traveller" -e PROVIDER_PORT="$PROVIDER_PORT" \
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
    # -P beats local.properties (androidApp/build.gradle.kts): the stack's api, and no payment return link (the stack
    # takes return links only under http://site.e2e.invalid).
    ./gradlew :androidApp:assembleLocalDebug -PLOCAL_BASE_URL="$ANDROID_BASE_URL" -PLOCAL_PAYMENT_RETURN_URL= -q
  fi
  adb -s "$ANDROID_SERIAL" install -r androidApp/build/outputs/apk/local/debug/androidApp-local-debug.apk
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
    # A build setting on the command line beats every xcconfig (README → Running on a physical iPhone).
    xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -sdk iphonesimulator \
      -destination "id=$udid" -derivedDataPath build/maestro-ios-derived \
      BASE_URL="$IOS_BASE_URL" PAYMENT_RETURN_URL= build -quiet
  fi
  xcrun simctl boot "$udid" 2>/dev/null || true
  xcrun simctl bootstatus "$udid" -b >/dev/null
  # The checkout's system alert ("… Wants to Use … to Sign In", Cancel) is in the simulator's language, and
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
  xcrun simctl install "$udid" build/maestro-ios-derived/Build/Products/Debug-iphonesimulator/Bahr.app
  run_flows ios "$udid"
}

[[ $PLATFORMS == android || $PLATFORMS == all ]] && run_android
[[ $PLATFORMS == ios || $PLATFORMS == all ]] && run_ios

if [[ $FAILED == 1 ]]; then
  say "FAILED: reports in $OUT"
  exit 1
fi
say "all flows passed: reports and screenshots in $OUT"
