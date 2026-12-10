#!/bin/bash
# Full detox round test. Each step: launch -> wait -> capture focus + logs + screenshot.
ADB="$LOCALAPPDATA/Microsoft/WinGet/Packages/Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe/platform-tools/adb"
D=$("$ADB" devices | tr -d '\r' | grep -o 'adb-[0-9A-Za-z._-]*' | head -1)
BASE=/c/Users/ffaay/detox_round
rm -rf "$BASE"; mkdir -p "$BASE"
N=0

step() { N=$((N+1)); echo ""; echo "########## STEP $N: $* ##########"; }
focus() { "$ADB" -s "$D" shell dumpsys window 2>/dev/null | grep "mCurrentFocus" | head -1 | sed 's/.*u0 //;s/}//'; }
logs()  { "$ADB" -s "$D" logcat -d -s DetoxPoll TollGateActivity 2>/dev/null | grep -E "blocked foreground|render pkg|onNewIntent|no live activation|onCreate finished" | tail -4; }
shot()  { "$ADB" -s "$D" exec-out screencap -p > "$BASE/step$N.png" 2>/dev/null; sleep 1; }
verify() { echo "  FOCUS: $(focus)"; echo "  LOGS:"; logs | sed 's/^/    /'; shot; echo "  SHOT: $BASE/step$N.png"; }

launch() { "$ADB" -s "$D" shell monkey -p "$1" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; }

echo "device=$D"

step "cold start app"
"$ADB" -s "$D" shell am force-stop com.privacyhub.app.debug
"$ADB" -s "$D" shell am start -n com.privacyhub.app.debug/com.privacyhub.app.MainActivity >/dev/null
sleep 7; "$ADB" -s "$D" logcat -c; verify

step "navigate to detox profile + START detox"
"$ADB" -s "$D" shell input swipe 389 1460 389 1460 150; sleep 3
"$ADB" -s "$D" shell input tap 389 1460; sleep 3
"$ADB" -s "$D" shell input swipe 360 614 360 614 200; sleep 4
"$ADB" -s "$D" shell input tap 597 559; sleep 7; verify

step "A: open Al Quran -> expect GATE 'Al Quran'"
launch com.greentech.quran; sleep 8; verify

step "B: gate visible, open Blinkit -> expect REPLACE 'Blinkit'"
launch com.grofers.customerapp; sleep 8; verify

step "C: gate visible, home -> expect gate GONE"
"$ADB" -s "$D" shell input keyevent KEYCODE_HOME; sleep 6; verify

step "D: open FocusMap -> expect FocusMap, NO gate"
"$ADB" -s "$D" shell am start -n com.privacyhub.app.debug/com.privacyhub.app.MainActivity
sleep 7; verify

step "E: open 1DM -> expect GATE '1DM'"
launch idm.internet.download.manager; sleep 8; verify

step "F: cancel the gate (back key) -> expect gate closes"
"$ADB" -s "$D" shell input keyevent KEYCODE_BACK; sleep 7; verify

step "G: reopen 1DM -> expect GATE again (still blocked, no pass)"
launch idm.internet.download.manager; sleep 8; verify

step "H: grant BREATH toll -> expect gate closes"
"$ADB" -s "$D" shell input tap 308 610; sleep 2
"$ADB" -s "$D" shell input tap 570 1270; sleep 8; verify

step "I: reopen 1DM -> expect NO gate (10-min pass live)"
launch idm.internet.download.manager; sleep 8; verify

step "J: allowed app Clock -> expect NO gate"
launch com.android.deskclock; sleep 8; verify

step "K: blocked Al Quran -> expect GATE 'Al Quran' (no pass for it)"
launch com.greentech.quran; sleep 8; verify

step "L: gate visible, switch to Blinkit -> expect REPLACE 'Blinkit'"
launch com.grofers.customerapp; sleep 8; verify

echo ""; echo "ALL STEPS DONE. artefacts: $BASE"