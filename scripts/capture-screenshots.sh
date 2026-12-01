#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="$ROOT_DIR/docs/screenshots"
DEVICE_DIR="/sdcard/Pictures/RegimenScreenshots"

ADB_CMD=(adb)
if [[ -n "${ADB_SERIAL:-}" ]]; then
  ADB_CMD=(adb -s "$ADB_SERIAL")
fi

cleanup() {
  "${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  "${ADB_CMD[@]}" shell rm -rf "$DEVICE_DIR" >/dev/null 2>&1 || true
}
trap cleanup EXIT

mkdir -p "$OUT_DIR"
"${ADB_CMD[@]}" shell rm -rf "$DEVICE_DIR"

# Enable Android System UI Demo Mode for clean, consistent status bars.
"${ADB_CMD[@]}" shell settings put global sysui_demo_allowed 1
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0900 >/dev/null
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true >/dev/null
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e datatype 5g -e level 4 -e fully true >/dev/null
"${ADB_CMD[@]}" shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null

"$ROOT_DIR/gradlew" -p "$ROOT_DIR" connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.exaclast.regimen.ScreenshotCaptureTest \
  -Pandroid.testInstrumentationRunnerArguments.captureScreenshots=true

rm -f "$OUT_DIR"/*.webp
"${ADB_CMD[@]}" pull "$DEVICE_DIR/." "$OUT_DIR/"

ls -lh "$OUT_DIR"/*.webp
