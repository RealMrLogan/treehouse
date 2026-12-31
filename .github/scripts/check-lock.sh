#!/usr/bin/env bash
# Usage: check-lock.sh new.apk [current.apk]
# Sets up a device as an admin would, updates it to the new version, and checks every way in and out.
# Leaves pictures of the screens it passes in ./screens.
set -euo pipefail

new=$1
current=${2:-}
[ -f "$current" ] || current=$new
source "$(dirname "$0")/device.sh"

prepare_device
adb install -t "$current"
become_owner
open
enter_pin
wait_for "Enter the new PIN again"
enter_pin
expect_lock LOCKED "after choosing a PIN"

adb install -r -t "$new"
expect_lock LOCKED "after the update"
open
tap Admin
enter_pin
tap "Search all apps"
adb shell input text cloc # Not the whole name, or the next tap would find the search itself.
tap_once Clock
tap "Back to user mode"

# The battery gets low in an approved app.
tap Clock
expect_front deskclock "after opening it"
adb shell dumpsys battery unplug
adb shell dumpsys battery set level 15
expect_front BatteryActivity "at 15%"
picture battery-low
tap OK
expect_front deskclock "after the battery warning"
adb shell dumpsys battery set level 5
expect_front BatteryActivity "at 5%"
expect_front deskclock "once the battery warning closed by itself"
adb shell dumpsys battery reset
expect_lock LOCKED "after the battery warnings"

# The normal launcher is still open from before the setup, and must not be what a crash leads to.
open
expect_front MainActivity "before the crash"
crash
expect_lock LOCKED "after Treehouse crashed"
expect_front MainActivity "after Treehouse crashed"

open
tap Admin
enter_pin
tap Device
tap_once "Exit user mode"
expect_lock NONE "after leaving with the PIN"
expect_normal_launcher

adb reboot
sleep 5
wait_for_boot
expect_lock LOCKED "after a restart"

tap Admin
enter_pin
tap Device
picture device
tap_once "Exit user mode"
expect_lock NONE "after leaving with the PIN again"
expect_normal_launcher
open
wait_for "Admin PIN" # Treehouse has to stay open, although the Home button started it.
enter_pin
tap Device
tap "Stop locking"
wait_for "Stop locking this device."
tap "Stop locking"
enter_pin
expect_lock NONE "after giving up control"
for _ in $(seq 30); do
  owners=$(adb shell dpm list-owners)
  [[ "$owners" == *$app* ]] || break
  sleep 1
done
[[ "$owners" != *$app* ]] || fail "Treehouse still controls the device: $owners"

# The first setup once more, now with the new version.
open
wait_for "Set up Treehouse"
picture setup
tap "I ran the command"
wait_for "Treehouse is not in control yet.*"
picture setup-too-early
become_owner
tap "I ran the command"
wait_for "Choose an admin PIN"
picture choose-pin
enter_pin
wait_for "Enter the new PIN again"
enter_pin
expect_lock LOCKED "after setting it up again"

adb shell am broadcast --include-stopped-packages -n $app/.RecoveryReceiver
expect_lock NONE "after the recovery command"
echo "Every way in and out works."
