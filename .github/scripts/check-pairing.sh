#!/usr/bin/env bash
# Usage: check-pairing.sh treehouse.apk
# Sets up a new device without a computer, as an admin would: Treehouse pairs with the device's own wireless debugging.
# Leaves pictures of the screens it passes in ./screens.
set -euo pipefail
source "$(dirname "$0")/device.sh"

# The code that Android shows
pairing_code() {
  for _ in $(seq 30); do
    code=$(screen | grep -oE ' text="[0-9]{6}"' | grep -oE '[0-9]{6}' | head -1 || true)
    [ -z "$code" ] || return 0
    sleep 1
  done
  picture failure
  fail "Android shows no pairing code"
}

# Types $1 into Treehouse's notification
answer() {
  adb shell cmd statusbar expand-notifications
  sleep 2
  tap "Enter code"
  sleep 1
  adb shell input text "$1"
  picture "notification-$1"
  adb shell input keyevent KEYCODE_ENTER
}

prepare_device
# Its own notification would fold the one from Treehouse together.
adb shell settings put system notification_cooldown_enabled 0
adb install -t "$1"
open
sleep 5 # Android can still be busy with the new screen size, and a tap would get lost.
tap "No computer."
picture pairing-checks
tap Start
for _ in 1 2; do tap "Allow"; sleep 2; done
picture pairing-start
adb shell settings put global development_settings_enabled 1
adb shell am force-stop $app
open
tap "No computer."
tap Start
tap "Turn on wireless debugging"
picture pairing-wireless
tap "Open settings"
sleep 3
picture settings
tap "Wireless debugging"
sleep 2
picture wireless-off
tap "Use wireless debugging"
tap Allow
tap "Pair device with pairing code"
pairing_code
picture code
answer 000000
sleep 20
picture wrong-code
adb shell cmd statusbar collapse
open
tap "That didn.t work"
picture failed
tap "Try again" # Android is still on the page for wireless debugging.
tap "Pair device with pairing code"
pairing_code
answer "$code"
tap "Treehouse is in control.*"
tap "Choose an admin PIN"
picture paired
enter_pin
tap "Enter the new PIN again"
enter_pin
expect_lock LOCKED "after setting up without a computer"
[ "$(adb shell settings get global adb_wifi_enabled | tr -d '\r')" = 0 ] || fail "Wireless debugging is still on"
echo "Setup works without a computer."
