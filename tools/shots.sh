#!/usr/bin/env bash
# Captures every screen of the debug build on the running emulator. Used by .github/workflows/screenshots.yml.
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
mkdir -p shots
shot() { # tab day name seed
  adb shell am start -S -W -n com.hybridsix.app/.MainActivity --es seed "${4:-demo}" --es tab "$1" ${2:+--es day "$2"} >/dev/null
  sleep 8
  adb exec-out screencap -p > "shots/$3.png"
  echo "captured $3 ($(stat -c %s "shots/$3.png") bytes)"
}
shot TODAY "" 01-today
shot TRAIN WED 02-train-wed
shot FUEL "" 03-fuel demo-food
shot PROG "" 04-progress
shot SETUP "" 05-setup
