#!/usr/bin/env bash
# Fails the run if the app crashed or hung at any point during the screenshot pass.
set -uo pipefail
adb logcat -d > logcat.txt
n=$(grep -cE "FATAL EXCEPTION|ANR in com.hybridsix.app|Process com.hybridsix.app .* has died" logcat.txt || true)
if [ "$n" -gt 0 ]; then
  echo "::error::$n crash/ANR signature(s) in logcat:"
  grep -A 25 -E "FATAL EXCEPTION|ANR in com.hybridsix.app" logcat.txt | head -120
  exit 1
fi
missing=0; for f in shots/*-a.png; do [ -s "$f" ] || missing=1; done
[ "$missing" = 0 ] || { echo "::error::a screen failed to capture"; exit 1; }
echo "no crashes, $(ls shots/*.png | wc -l) screenshots"
