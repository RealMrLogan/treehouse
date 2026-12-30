#!/usr/bin/env bash
# Usage: check-lock.sh new.apk [current.apk]
# Sets up a device as an admin would, updates it to the new version, and checks every way in and out.
set -euo pipefail

new=$1
current=${2:-}
[ -f "$current" ] || current=$new
app=io.github.realmrlogan.treehouse
pin=2468

fail() { echo "::error::$1"; exit 1; }
screen() { adb shell uiautomator dump /data/local/tmp/screen.xml > /dev/null 2>&1 || true; adb shell cat /data/local/tmp/screen.xml 2>/dev/null || true; }

# Prints the middle of the button or text $1
find_text() {
  screen | grep -oE '<node [^>]*>' | grep -iE " text=\"$1\"" | head -1 |
    sed -E 's/.* bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' |
    awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }'
}

tap() {
  local at
  for _ in $(seq 30); do
    at=$(find_text "$1" || true)
    if [ -n "$at" ]; then
      # shellcheck disable=SC2086 # Two numbers.
      adb shell input tap $at
      return
    fi
    sleep 1
  done
  fail "'$1' is not on the screen"
}

enter_pin() {
  tap "${pin:0:1}"
  for ((i = 1; i < ${#pin}; i++)); do tap "${pin:$i:1}"; done
  tap OK
}

expect_lock() {
  for _ in $(seq 60); do
    adb shell dumpsys activity activities | grep "mLockTaskModeState=$1" > /dev/null && return
    sleep 1
  done
  fail "Expected lock mode $1: $2"
}

open() { adb shell am start -W -n $app/.MainActivity > /dev/null; }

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

adb shell locksettings set-disabled true
adb shell svc power stayon true
adb shell wm size 1200x1920
adb shell wm density 224
adb install "$current"
become_owner
open
enter_pin
tap "Enter the new PIN again" # Waits for the second question.
enter_pin
expect_lock LOCKED "after choosing a PIN"

adb install -r "$new"
expect_lock LOCKED "after the update"
open
tap Admin
enter_pin
tap "Exit to the normal launcher"
expect_lock NONE "after leaving with the PIN"

adb reboot
sleep 5
wait_for_boot
expect_lock LOCKED "after a restart"

adb shell am broadcast --include-stopped-packages -n $app/.RecoveryReceiver
expect_lock NONE "after the recovery command"
echo "Every way in and out works."
