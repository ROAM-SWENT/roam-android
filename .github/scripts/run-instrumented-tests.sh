#!/usr/bin/env bash
# Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
#
# Runs the instrumented tests on the CI emulator. Called by the "Run
# instrumented tests" step of .github/workflows/CI.yml.
#
# A cold-booted emulator's launcher often hits an ANR ("Pixel Launcher isn't
# responding"), and its modal dialog covers the app under test (#451). This
# script hides system error dialogs before the tests run and, if they fail,
# saves logcat and the ANR traces for the "Upload emulator diagnostics" step.
set -uo pipefail

DIAGNOSTICS_DIR="emulator-diagnostics"
mkdir -p "$DIAGNOSTICS_DIR"

adb wait-for-device

# Hide ANR and crash dialogs. An app that stops responding is then killed
# instead of showing a dialog, so a Roam ANR still fails the run loudly.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0

# Wake the screen and dismiss the keyguard so nothing covers the app.
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell input keyevent KEYCODE_MENU

# The app reaches the Firebase emulators on the host through 127.0.0.1.
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080

adb logcat -c
adb logcat -v threadtime > "$DIAGNOSTICS_DIR/logcat.txt" 2>&1 &
LOGCAT_PID=$!

./gradlew connectedDebugAndroidTest --build-cache
STATUS=$?

kill "$LOGCAT_PID" 2>/dev/null || true

if [ "$STATUS" -ne 0 ]; then
  echo "Instrumented tests failed; saving emulator diagnostics."
  # The dropbox holds every ANR and crash report and needs no root.
  adb shell dumpsys dropbox --print > "$DIAGNOSTICS_DIR/dropbox.txt" 2>&1 || true
  adb shell dumpsys window windows > "$DIAGNOSTICS_DIR/windows.txt" 2>&1 || true
  # /data/anr is only readable on some images; the dropbox above has the same traces.
  adb pull /data/anr "$DIAGNOSTICS_DIR/anr" > /dev/null 2>&1 \
    || echo "/data/anr is not readable on this image; see dropbox.txt."
fi

exit "$STATUS"
