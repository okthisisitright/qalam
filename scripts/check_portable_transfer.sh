#!/usr/bin/env bash
set -euo pipefail

# Use only a disposable emulator. This creates and clears a synthetic Qalam vault.
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" = 1 ]]

package=com.qalam.privatejournal
runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
archive=/sdcard/Download/Qalam-portable-verification.qalam
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
report="${1:-app/build/reports/portable-transfer}"
mkdir -p "$report"
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell rm -f "$archive"
adb shell pm clear "$package"

run_phase() {
    local method=$1
    adb shell am instrument -w -e qalamTransfer true \
        -e class "$package.PortableTransferInstrumentedTest#$method" "$runner" | tee "$report/$method.txt"
    grep -q 'OK (1 test)' "$report/$method.txt"
}

run_phase exportThroughDocumentsUi
adb pull "$archive" "$fixture/backup.qalam"
test -s "$fixture/backup.qalam"
adb shell pm clear "$package"
adb push "$fixture/backup.qalam" "$archive"
run_phase restoreThroughDocumentsUiIntoFreshInstall
