#!/usr/bin/env bash
#
# Runs the device tests on the running emulator with the APKs built by the
# "checks" job, instead of compiling everything a second time:
#
#     bash tools/ci_device_tests.sh <app.apk> <androidTest.apk> <log file>
#
# "am instrument" always exits with 0, even after a crash, so success is
# decided here: the final report must say OK for exactly as many tests as
# there are @Test methods in app/src/androidTest. Anything else fails.

set -euo pipefail

APP=$1
TEST=$2
LOG=$3
PKG=com.zoffcc.applications.aod

want=$(grep -rhE '^[[:space:]]*@Test\b' app/src/androidTest --include='*.java' --include='*.kt' | wc -l)
[ "$want" -gt 0 ] || { echo "ERROR: no device tests found" >&2; exit 1; }

adb install -r -t "$APP"
adb install -r -t "$TEST"

adb shell am instrument -w -r \
    "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tr -d '\r' > "$LOG" || true
grep -E '^(INSTRUMENTATION_STATUS: (class|test|stack)=|INSTRUMENTATION_(RESULT|CODE|FAILED|ABORTED)|OK|FAILURES|Tests run)' "$LOG" || true

if ! grep -qx "OK ($want tests\?)" "$LOG" || ! grep -qx 'INSTRUMENTATION_CODE: -1' "$LOG" \
    || grep -qE '^FAILURES|^INSTRUMENTATION_(FAILED|ABORTED)|shortMsg=|^INSTRUMENTATION_STATUS_CODE: -' "$LOG"
then
    echo "ERROR: device tests failed, expected OK ($want tests). Full output:" >&2
    cat "$LOG" >&2
    exit 1
fi
echo "device tests: all $want passed"

# As the Gradle task did: the screenshots start from a fresh install.
adb uninstall "$PKG.test" || true
adb uninstall "$PKG" || true
