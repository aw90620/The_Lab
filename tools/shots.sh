#!/usr/bin/env bash
# Captures every screen and state of the debug build on the running emulator. Used by .github/workflows/screenshots.yml.
set -euo pipefail
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.hybridsix.app android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
mkdir -p shots
# shot <name> <seed> <extras...>   e.g. shot today-plain plain --es tab TODAY
shot() {
  local name="$1" seed="$2"; shift 2
  adb shell am start -S -W -n com.hybridsix.app/.MainActivity --es seed "$seed" "$@" >/dev/null
  sleep 8
  adb exec-out screencap -p > "shots/$name-a.png"
  for i in b c d; do adb shell input swipe 540 1900 540 500 400; sleep 1.5; adb exec-out screencap -p > "shots/$name-$i.png"; done
  echo "captured $name"
}
shot 01-today-plain       plain     --es tab TODAY
shot 02-today-connected   demo      --es tab TODAY
shot 03-train-mon-swapped demo      --es tab TRAIN --es day MON
shot 04-train-tue-run     plain     --es tab TRAIN --es day TUE
shot 05-fuel              demo-food --es tab FUEL
shot 06-progress          done      --es tab PROG
shot 07-setup             demo      --es tab SETUP
shot 08-library           demo      --es tab LIB
shot 09-flow-mon-lift     demo      --es open 1,MON --es step 0
shot 10-flow-mon-swap     demo      --es open 1,MON --es step 2
shot 11-workout           demo      --es open 1,MON --es step 0 --es lift 1
shot 12-summary-lift      done      --es open 1,MON --es step 0 --es lift 1 --es summary 1
shot 13-summary-run       done      --es open 1,TUE --es step 0 --es lift 1 --es summary 1
shot 14-day-complete      done      --es open 1,MON
shot 20-light-today       demo-light --es tab TODAY
shot 21-light-train        demo-light --es tab TRAIN --es day MON
shot 22-light-fuel         demo-food-light --es tab FUEL
shot 23-light-progress     done-light --es tab PROG
shot 24-light-summary      done-light --es open 1,MON --es step 0 --es lift 1 --es summary 1
shot 15-summary-fb-wed    fb        --es open 1,WED --es step 1 --es lift 1 --es summary 1 --es share 1
adb pull /sdcard/Android/data/com.hybridsix.app/files/share.png shots/16-share-card.png || adb shell run-as com.hybridsix.app cat files/../share.png > /dev/null || echo "no share.png"
