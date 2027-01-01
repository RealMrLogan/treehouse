# What the checks on a device share: reading the screen, tapping, and waiting for the lock.
# shellcheck shell=bash

app=io.github.realmrlogan.treehouse
pin=2468

fail() { echo "::error::$1"; adb logcat -d -b crash | tail -40; adb logcat -d -b events | grep "wm_.*treehouse" | tail -40; exit 1; }
# Prints what is on the screen, or nothing if Android could not tell.
screen() {
  adb shell 'rm -f /data/local/tmp/screen.xml; uiautomator dump /data/local/tmp/screen.xml > /dev/null 2>&1; cat /data/local/tmp/screen.xml 2> /dev/null' || true
}

# Prints the middle of the button or text $1 in the screen $2
find_text() {
  printf '%s' "$2" | grep -oE '<node [^>]*>' | grep -iE " text=\"$1\"" | head -1 |
    sed -E 's/.* bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' |
    awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }'
}

# Waits for the text $1. Sets $at to its middle and $seen to the whole screen.
wait_for() {
  for _ in $(seq 30); do
    seen=$(screen)
    at=$(find_text "$1" "$seen" || true)
    [ -z "$at" ] || return 0
    sleep 1
  done
  picture failure
  echo "On the screen instead:"
  screen | grep -oE ' (text|content-desc)="[^"]+"' || true
  fail "'$1' is not on the screen"
}

# For a tap that changes nothing that Android can tell, such as a switch, and for one that opens the normal launcher:
# that crashes in the emulator after a moment, so there is no time to look at the screen in between.
tap_once() {
  echo "Tap '$1'"
  wait_for "$1"
  # shellcheck disable=SC2086 # Two numbers.
  adb shell input tap $at
}

# Taps again if nothing happens: a busy emulator can lose a tap.
tap() {
  local before after
  for _ in 1 2 3; do
    tap_once "$1"
    before=$seen
    for _ in 1 2 3 4; do
      after=$(screen)
      [ -z "$after" ] || [ "$after" = "$before" ] || return 0
      sleep 1
    done
    echo "::warning::Nothing happened after a tap on '$1'"
  done
  picture failure
  fail "'$1' does nothing"
}

picture() { mkdir -p screens; adb exec-out screencap -p > "screens/$1.png" || true; }

enter_pin() {
  tap "${pin:0:1}"
  for ((i = 1; i < ${#pin}; i++)); do tap "${pin:$i:1}"; done
  tap OK
}

# Opens admin mode. Just after a restart the home screen changes by itself, such as when the Wi-Fi connects, so a change
# alone does not show that the tap on Admin arrived.
enter_admin() {
  for _ in 1 2 3; do
    tap Admin
    for _ in 1 2 3 4 5; do
      [ -z "$(find_text "Admin PIN" "$(screen)" || true)" ] || { enter_pin; return; }
      sleep 1
    done
    echo "::warning::The tap on 'Admin' got lost"
  done
  picture failure
  fail "'Admin' does not ask for the PIN"
}

# Makes Treehouse crash for real. "am crash" does nothing to an app in control of the device.
crash() {
  local before after
  adb root > /dev/null
  sleep 3
  adb wait-for-device
  before=$(adb shell pidof $app)
  adb shell kill -ABRT "$before"
  for _ in $(seq 30); do
    after=$(adb shell pidof $app || true)
    [ -n "$after" ] && [ "$after" != "$before" ] && { sleep 5; return; }
    sleep 1
  done
  fail "Treehouse did not restart after a crash: $before, then $after"
}

expect_lock() {
  for _ in $(seq 60); do
    adb shell dumpsys activity activities | grep "mLockTaskModeState=$1" > /dev/null && return
    sleep 1
  done
  fail "Expected lock mode $1: $2"
}

expect_front() {
  for _ in $(seq 20); do
    adb shell dumpsys activity activities | grep "topResumedActivity=.*$1" > /dev/null && return
    sleep 1
  done
  picture failure
  fail "Expected $1 in front: $2"
}

open() { adb shell am start -W -n $app/.MainActivity > /dev/null; }

# Waits until the normal launcher is in front. After a restart, Android's own lock screen comes up first.
expect_normal_launcher() {
  for _ in $(seq 30); do
    adb shell wm dismiss-keyguard
    sleep 2
    adb shell dumpsys activity activities | grep "topResumedActivity=.*launcher" > /dev/null && { sleep 3; return; }
  done
  picture failure
  fail "The normal launcher did not open"
}

wait_for_boot() {
  timeout 300 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
  adb shell input keyevent KEYCODE_WAKEUP
}

# Just after its first start, Android says that there are accounts until it has finished loading them.
become_owner() {
  for _ in $(seq 12); do
    adb shell dpm set-device-owner $app/.AdminReceiver && return
    sleep 10
  done
  adb shell dumpsys account | head -20
  fail "Android refused to make Treehouse the device owner"
}

# The size of a Fire HD 10, without a lock screen
prepare_device() {
  # Android's own launcher crashes in the emulator when the size changes, and its message would cover the screen.
  adb shell settings put global hide_error_dialogs 1
  adb shell locksettings set-disabled true
  adb shell svc power stayon true
  adb shell wm size 1200x1920
  adb shell wm density 224
}
