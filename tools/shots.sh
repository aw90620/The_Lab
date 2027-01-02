#!/usr/bin/env bash
# Captures every screen, sheet and state of the debug build on the running emulator, dark and light. Used by .github/workflows/android.yml.
set -euo pipefail
set -x
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.hybridsix.app android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
mkdir -p shots
# shot <name> <seed> <extras...>: first frame, then swipe until the screen stops changing (max 9 frames).
shot() {
  local name="$1" seed="$2"; shift 2
  adb logcat -c || true
  timeout 90 adb shell am start -S -n com.hybridsix.app/.MainActivity --es seed "$seed" "$@" >/dev/null || echo "am start timed out for $name"
  for w in $(seq 1 40); do if adb logcat -d -s LabHarness:I 2>/dev/null | grep -q READY; then break; fi; sleep 0.5; done
  # Wait until the screen has stopped changing (splash gone, lists loaded): two identical frames a second apart, up to 15 s.
  sleep 1
  local prev=""; local same=0
  for w in 1 2 3 4 5 6 7 8 9 10 11 12 13; do
    timeout 30 adb exec-out screencap -p > "shots/$name-a.png"
    local cur; cur=$(md5sum "shots/$name-a.png" | cut -c1-32)
    if [ "$cur" = "$prev" ]; then same=$((same+1)); [ $same -ge 1 ] && break; else same=0; fi
    prev=$cur; sleep 1
  done
  prev=$(md5sum "shots/$name-a.png" | cut -c1-32)
  for i in b c d e f g h; do
    adb shell input swipe 540 1900 540 500 300; sleep 0.9
    timeout 30 adb exec-out screencap -p > "shots/$name-$i.png" || break
    local cur; cur=$(md5sum "shots/$name-$i.png" | cut -c1-32)
    if [ "$cur" = "$prev" ]; then rm "shots/$name-$i.png"; break; fi
    prev=$cur
  done
  echo "captured $name"
}
run_theme() { # $1 = suffix ("" or "-light"), $2 = name prefix
  local T="$1" N="$2"
  shot ${N}01-welcome          fresh$T
  shot ${N}02-tour             tour$T       --es tab TODAY
  shot ${N}03-today-plain      plain$T      --es tab TODAY
  shot ${N}04-today            demo$T       --es tab TODAY
  shot ${N}04b-today-cant      demo$T       --es tab TODAY --es cant 1
  shot ${N}05-train-mon-swap   demo$T       --es tab TRAIN --es day MON
  shot ${N}06-train-tue        plain$T      --es tab TRAIN --es day TUE
  shot ${N}07-train-sun        demo$T       --es tab TRAIN --es day SUN
  shot ${N}08-train-editor     demo$T       --es tab TRAIN --es day TUE --es editor 1
  shot ${N}09-fuel             demo-food$T  --es tab FUEL
  shot ${N}10-fuel-add         demo-food$T  --es tab FUEL --es fuel search
  shot ${N}11-fuel-custom      demo$T       --es tab FUEL --es fuel custom
  shot ${N}12-fuel-recipe      demo$T       --es tab FUEL --es fuel recipe
  shot ${N}13-progress         done$T       --es tab PROG
  shot ${N}14-progress-empty   plain$T      --es tab PROG
  shot ${N}15-setup            demo$T       --es tab SETUP
  shot ${N}16-library          demo$T       --es tab LIB
  shot ${N}17-library-guide    demo$T       --es tab LIB --es lib 1
  shot ${N}18-flow-lift        demo$T       --es open 1,MON --es step 0
  shot ${N}18b-flow-cardio     demo$T       --es open 1,MON --es step 0 --es cardio 1
  shot ${N}19-flow-cond        demo$T       --es open 1,MON --es step 1
  shot ${N}20-flow-swap        demo$T       --es open 1,MON --es step 2
  shot ${N}21-flow-run         plain$T      --es open 1,TUE --es step 1
  shot ${N}22-workout          demo$T       --es open 1,MON --es step 0 --es lift 1
  shot ${N}23-workout-guide    demo$T       --es open 1,MON --es step 0 --es lift 1 --es guide 1
  shot ${N}24-workout-history  done$T       --es open 1,MON --es step 0 --es lift 1 --es history 1
  shot ${N}25-summary-lift     done$T       --es open 1,MON --es step 0 --es lift 1 --es summary 1
  shot ${N}26-summary-run      done$T       --es open 1,TUE --es step 0 --es lift 1 --es summary 1
  shot ${N}27-summary-fb       fb$T         --es open 1,WED --es step 1 --es lift 1 --es summary 1 --es share 1
  shot ${N}28-hyrox-today      hyrox$T      --es tab TODAY
  shot ${N}38-fcut-today       fcut$T       --es tab TODAY
  shot ${N}39-fcut-train       fcut$T       --es tab TRAIN --es day THU
  shot ${N}40-fcut-flow        fcut$T       --es open 1,THU --es step 0
  shot ${N}41-fcut-fuel        fcut$T       --es tab FUEL
  shot ${N}42-fcut-setup       fcut$T       --es tab SETUP
  shot ${N}43-fcut-progress    fcut$T       --es tab PROG
  shot ${N}29-hyrox-train      hyrox$T      --es tab TRAIN --es day WED
  shot ${N}30-hyrox-flow       hyrox$T      --es open 1,WED --es step 0
  shot ${N}31-hyrox-setup      hyrox$T      --es tab SETUP
  shot ${N}32-hyrox-progress   hyrox$T      --es tab PROG
  shot ${N}33-hyrox-fuel       hyrox$T      --es tab FUEL
  shot ${N}34-hyrox-library    hyrox$T      --es tab LIB
  shot ${N}35-fb-setup         fb$T         --es tab SETUP
  shot ${N}36-fb-progress      fb$T         --es tab PROG
  shot ${N}37-fb-today         fb$T         --es tab TODAY
}
run_theme "" "d"
run_theme "-light" "l"
adb pull /sdcard/Android/data/com.hybridsix.app/files/share.png shots/d31-share-card.png || echo "no share.png"
ls shots | wc -l
