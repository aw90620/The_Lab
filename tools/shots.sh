#!/usr/bin/env bash
# Captures every screen of the debug build on the running emulator. Used by .github/workflows/screenshots.yml.
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.hybridsix.app android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure show_ime_with_hard_keyboard 0 || true
mkdir -p shots
shot() { # tab day name seed
  adb shell am start -S -W -n com.hybridsix.app/.MainActivity --es seed "${4:-demo}" --es tab "$1" ${2:+--es day "$2"} >/dev/null
  sleep 8
  adb exec-out screencap -p > "shots/$3-a.png"
  for i in b c d; do adb shell input swipe 540 1900 540 500 400; sleep 1.5; adb exec-out screencap -p > "shots/$3-$i.png"; done
  echo "captured $3"
}
shot TODAY "" 01-today
shot TRAIN MON 02-train-mon
shot FUEL "" 03-fuel demo-food
shot PROG "" 04-progress
shot SETUP "" 05-setup
