#!/usr/bin/env bash
# un giro: apre il canale finto e gli fa capitare gli stessi guai, poi conta quanto è rimasto fermo
set -u; N="$1"; export RC="$2"; P=com.kairos.xc.locale
node prova/finto.mjs > "srv-$N.log" 2>&1 & S=$!; sleep 3
adb shell pm clear $P >/dev/null; adb logcat -c; adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 30
adb exec-out screencap -p > "casa-$N.png"
adb shell am start -n $P/com.kairos.xc.PlayerActivity --es kind live --es cat all --el rowId 1 >/dev/null 2>&1; sleep 40
c() { curl -s "localhost:8808/_c?c=$1&ms=${2:-0}" >/dev/null; }
adb exec-out screencap -p > "video-$N.png"
c cade; sleep 35; c chiude; sleep 35; c muto 5000; sleep 40; c rifiuta 3000; sleep 40; c cade; sleep 6; c cade; sleep 40
adb exec-out screencap -p > "fine-$N.png"
adb logcat -d -s KXP > "kxp-$N.log"; adb logcat -d | grep -E "FATAL|Process: $P" > "crash-$N.log"; kill $S; pkill -f 'prova.ts -c copy'; true
