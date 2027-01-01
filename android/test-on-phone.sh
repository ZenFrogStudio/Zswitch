#!/bin/bash
# Tests on a connected phone, from Android's request to the press in (a stand-in for) Claude. Recordings take the place of the microphone.
# Not covered, because a virtual phone has neither: a real headset, and the real Claude app.
# Needs the trial build with the samples inside, and the stand-in (see the workflow).
cd "$(dirname "$0")"
app=com.zenfrogstudio.zswitch
voice=android.intent.action.VOICE_COMMAND
bad=0
link=https://claude.ai/project/00000000-0000-4000-8000-00000000000
adb install -r standin/build/outputs/apk/debug/standin-debug.apk
adb install -r -g app/build/outputs/apk/trial/app-trial.apk
adb shell pm set-app-links --package com.anthropic.claude 1 all
adb shell settings put secure enabled_accessibility_services $app/$app.Hands
adb shell settings put secure accessibility_enabled 1
adb shell cmd role add-role-holder android.app.role.ASSISTANT $app
result() { if [ "$1" = 0 ]; then echo "ok    $2"; else echo "WRONG $2"; bad=1; fi; }
log() { adb logcat -d -s ZSwitch StandIn AndroidRuntime:E; }
wait_for() { for n in $(seq "${2:-40}"); do log | grep -q "$1" && return 0; sleep 1; done; return 1; }
ask() { adb shell "am start -a $1 --es sample $2.wav" > /dev/null; } # Without naming the app: Android has to find it.
check() { # what is tested, a line that has to come in the log, a line that must not
  wait_for "$2"; sleep 2
  local all; all=$(log)
  if grep -q "$2" <<< "$all" && ! grep -qE "FATAL EXCEPTION|${3:-FATAL EXCEPTION}" <<< "$all"; then result 0 "$1"; else result 1 "$1"; echo "$all"; fi
}
fresh() { adb shell am force-stop com.anthropic.claude; adb shell input keyevent HOME; sleep 1; adb logcat -c; }

add() { adb shell "am start -W -a android.intent.action.SEND -t text/plain -n $app/.ui.MainActivity --es android.intent.extra.TEXT '$1'" > /dev/null; }

# A single project: no question, and no need for the microphone.
mkdir -p ../shots
adb shell pm revoke $app android.permission.RECORD_AUDIO; sleep 1
add "Caldera ${link}1"; sleep 8; adb exec-out screencap -p > ../shots/single.png
fresh; adb shell "am start -a $voice" > /dev/null
check "A single project: straight there, without asking" "Jump to Caldera: DONE" "Heard|Which project|Pressed '(Dictate|Voice mode for|Fix)"
adb shell pm grant $app android.permission.RECORD_AUDIO

add "Caldera ${link}1
SpoKreate ${link}2
Cinestorm ${link}3
Computer Maintenance ${link}4
Studio 2048 ${link}5
GameNight ${link}6"
sleep 8; adb exec-out screencap -p > ../shots/main.png

adb shell cmd role get-role-holders android.app.role.ASSISTANT | grep -q $app; result $? "It is the phone's assistant"
adb shell cmd package resolve-activity --brief -a $voice | grep -q $app/; result $? "It answers a headset's long press"

fresh; ask $voice caldera
check "A project, and voice in it" "Jump to Caldera: DONE" "Pressed '(Dictate|Voice mode for|Fix)"
adb logcat -c; ask $voice spokreate
check "On to another while voice is on: the old one ends first" "Jump to SpoKreate: DONE" "Pressed 'Start voice mode' in Caldera"
log | grep -q "Pressed 'End voice mode' in Caldera"; result $? "  and it did end"
fresh; ask android.intent.action.ASSIST spokreate
check "A made-up name, from the assistant slot" "Pressed 'Start voice mode' in SpoKreate"
fresh; ask $voice cinestorm
check "A list of projects opened instead: no voice there" "Jump to Cinestorm: WRONG_PLACE" "Pressed '"
fresh; ask $voice computer
check "The button doesn't start voice: it says so" "Jump to Computer Maintenance: NOT_STARTED"
fresh; ask $voice studio
check "The button was renamed: it says so" "Jump to Studio 2048: NO_BUTTON" "Pressed '"
fresh; ask $voice newchat
check "A new chat outside any project" "Jump to New chat: DONE"
fresh; ask $voice gamenight; wait_for "Says: GameNight"; ask $voice cancel
wait_for "Heard: .*never mind"; result $? "Asked again on the way to a slow page"
sleep 9; ! log | grep -q "Pressed '"; result $? "  and never mind means never"
fresh; adb shell input keyevent SLEEP; sleep 3
! adb shell dumpsys power | grep -q "mWakefulness=Awake"; result $? "The phone is asleep"
ask $voice caldera
check "  and wakes up for it" "Jump to Caldera: DONE"
fresh; ask $voice silence; sleep 3; adb exec-out screencap -p > ../shots/listening.png
check "Nothing said: it doesn't just vanish" "Says: I didn't hear anything"
adb logcat -d > ../phone.log
exit $bad
