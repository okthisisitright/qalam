#!/usr/bin/env bash
set -euo pipefail

package=com.qalam.privatejournal
report=app/build/qalam-profile
runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
test_class="$package.InteractionProfileTest"
recording=/sdcard/qalam-synthetic-motion.mp4
mkdir -p "$report"
adb install -r app/build/outputs/apk/profile/app-profile.apk
adb install -r app/build/outputs/apk/androidTest/profile/app-profile-androidTest.apk
adb shell cmd package compile -m speed -f "$package"
adb shell cmd connectivity airplane-mode enable
adb shell settings put system peak_refresh_rate 60.0

adb shell wm size > "$report/emulator.txt"
adb shell wm density >> "$report/emulator.txt"
adb shell getprop ro.build.version.sdk >> "$report/emulator.txt"
for trial in 1 2 3 4 5; do
    adb shell am force-stop "$package"
    adb shell am start -W -n "$package/.MainActivity"
done > "$report/cold-launch.txt"

run_profile() {
    local mode=$1
    adb shell pm clear "$package"
    local target=$test_class
    if [[ $mode == record ]]; then target="$package.MotionRecordingTest"; fi
    timeout 135s adb shell am instrument -w -e class "$target" -e qalamProfile "$mode" "$runner" |
        tee "$report/$mode.txt"
    grep -q 'OK (1 test)' "$report/$mode.txt"
}
adb logcat -c
if ! run_profile measure; then
    adb logcat -d > "$report/emulator-log.txt"
    exit 1
fi
adb logcat -d -s QalamProfile:I > "$report/frame-times.txt"
adb push app/src/main/res/drawable-nodpi/reverie_art.webp /sdcard/Download/qalam-synthetic-art.webp
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/qalam-synthetic-art.webp
adb shell rm -f "$recording"
adb shell cat /proc/uptime > "$report/recording-start.txt"
adb shell screenrecord --time-limit 70 --bit-rate 4500000 "$recording" &
recorder=$!
stop_recording() {
    adb shell pkill -INT -x screenrecord || true
    wait "$recorder" || true
    adb pull "$recording" "$report/qalam-motion.mp4" || true
    adb logcat -d -s QalamMotion:I > "$report/motion-cues.txt"
}
trap stop_recording EXIT
if ! run_profile record; then
    adb logcat -d > "$report/recording-log.txt"
    exit 1
fi
