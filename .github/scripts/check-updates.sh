#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/device.sh"
old=(org.billthefarmer.scope_139 org.billthefarmer.diary_1105 org.billthefarmer.editor_197)
new() { for p in scope:140 diary:1106 editor:198; do adb shell dumpsys package org.billthefarmer.${p%:*} | grep -q "versionCode=${p#*:} " && echo -n "${p%:*} "; done || true; }
expect_new() { for _ in $(seq 60); do n=$(new); [ "$(wc -w <<<"$n")" -ge "$1" ] && { echo "Updated: $n"; return; }; sleep 1; done; picture failure; fail "Only updated: $n"; }
prepare_device
adb install -t "$1"
for f in "${old[@]}"; do curl -sSfO "https://f-droid.org/repo/$f.apk"; adb install "$f.apk"; done
become_owner
open; enter_pin; tap "Enter the new PIN again"; enter_pin
expect_lock LOCKED "after choosing a PIN"
tap Admin; enter_pin
word="Search all apps"
for name in Oscilloscope Diary Editor; do
  tap "$word"; sleep 1
  for _ in $(seq 14); do adb shell input keyevent KEYCODE_DEL KEYCODE_FORWARD_DEL; done
  adb shell input text $name; word=$name; sleep 2
  tap "Switch [0-9]* on"; sleep 1
done
picture admin
adb shell input keyevent KEYCODE_BACK; sleep 1
[ -n "$(find_text 'Back to user mode')" ] && tap "Back to user mode"
tap Store; sleep 6; picture tablet-browse
tap Updates; sleep 2; picture tablet-updates
adb shell "wm size 1920x1200"; sleep 5; picture wide-updates
adb shell "wm size 1080x2280; wm density 480"; sleep 8
open; tap Store; sleep 5; picture phone-browse
tap Updates; sleep 2; picture phone-updates
prepare_device; sleep 8
open; tap Store; tap Updates; sleep 2
adb shell cmd wifi set-wifi-enabled disabled; adb shell svc data disable; sleep 5; picture offline
adb shell cmd wifi set-wifi-enabled enabled; adb shell svc data enable; sleep 15
[ "$(new | wc -w)" = 0 ] || fail "Updated too early: $(new)"
tap Update; expect_new 1; [ "$(new | wc -w)" = 1 ] || fail "Updated too many"
sleep 3; picture one-updated
tap "Update all"; picture updating; expect_new 3; sleep 4; picture all-updated
[ -z "$(find_text 'Update all')" ] || fail "Update all is still there"
adb shell input keyevent KEYCODE_BACK; sleep 3; tap Store; sleep 6; picture reopened
[ -z "$(find_text 'Updates')" ] || fail "Updates is still there"
expect_lock LOCKED "after the updates"
echo "Every way in and out works. Updates work."
