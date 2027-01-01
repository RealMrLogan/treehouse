# Treehouse

A locked-down launcher for shared devices running LineageOS. Users see only the apps an admin approved. Everything else is
behind an admin PIN.

**Early version.** The checks run on an Android 17 emulator, and it is only just being tried on a real device.

It is built for the Fire HD 10 (2023) with LineageOS 24 (Android 17), and has no dependencies beyond Kotlin's own library.

## What it does

- Users see a home screen with a wallpaper, a clock, the Wi-Fi, the battery, a dock and pages of the apps an admin ticked.
  Holding an app moves it.
- Users can change the look under Customize: wallpaper, colors, font, icons, clock and dock.
- Users can set the brightness from the sun at the top of the home screen, or leave it to auto brightness on a device with a
  light sensor.
- Settings, notifications, recents, safe mode, factory reset from the settings, new users and uninstalling are blocked. An
  approved app cannot open one that is not.
- When the battery falls to 15% and again to 5%, a chime and a "Time to charge" message appear over any app.
- A new app stays hidden until an admin ticks it.
- Approved apps can update themselves while the device is locked. Treehouse takes the place of Android's installer, and
  accepts only newer versions of approved apps.
- Users can download apps from the Store page without the PIN, but only those an admin ticked. It offers apps from
  [F-Droid](https://f-droid.org), GitHub releases and [Toybox](https://github.com/RealMrLogan/toybox) by category, checks
  every download against the catalog, and keeps the installed ones up to date while nobody uses the device. Users can
  also update an app there themselves, or all of them at once.
- Treehouse updates itself from its [releases](https://github.com/RealMrLogan/treehouse/releases) while nobody uses the
  device, or when an admin taps "Check now".
- Admins choose the apps one by one or a whole category at once, limit the volume, set the brightness, open Android's Wi-Fi
  settings and change the PIN. Admin mode closes by itself after five minutes without a touch.

## Set up a device

You need no accounts on the device and, best of all, a computer with `adb` and USB debugging on. Download the APK file from the
[latest release](https://github.com/RealMrLogan/treehouse/releases/latest), then:

```sh
adb install treehouse-*.apk
adb shell dpm set-device-owner io.github.realmrlogan.treehouse/.AdminReceiver
```

Without a computer, tap "No computer?" on Treehouse's first screen instead. It connects to Android's own wireless debugging on
the same device, asks for the pairing code in a notification, runs that command itself and switches wireless debugging off.

Open Treehouse and choose an admin PIN. The device locks right after that. To choose the apps, tap Admin and enter the PIN.

## Get back in

- **With the PIN:** tap Admin, enter it, then tap "Device" and "Exit user mode". After a restart, the device is locked again.
- **Without the PIN:** connect the device to a computer that it already trusts and run the command below. It ends user mode
  and clears the PIN. Other apps cannot do this.

  ```sh
  adb shell am broadcast --include-stopped-packages -n io.github.realmrlogan.treehouse/.RecoveryReceiver
  ```

- **If Treehouse itself is broken:** install a repaired version with `adb install -r`, or erase the device. Test builds
  (`adb install -t`) can also be removed with
  `adb shell dpm remove-active-admin io.github.realmrlogan.treehouse/.AdminReceiver`.

After five wrong PINs, the next try has to wait 30 seconds. The wait doubles each time, up to 15 minutes, and starts again
after a restart.

## The Store's list

The Store offers what is in [`catalog/apps.json`](catalog/apps.json). GitHub turns it into a catalog after every change and
twice a day, and devices pick that up by themselves. To add an app:

- **From F-Droid:** add its package name under a category in `fdroid`. The name is at the end of the app's address on
  f-droid.org.
- **From a GitHub project's releases:** add an entry to `github` with `repo`, `package`, `name`, `category` and, if you like,
  `summary` and `icon`. If a release has more than one APK file, `file` is a pattern for the right name.

Icons come from F-Droid's listing or from inside the APK file. If the build warns that an app has none, add a square PNG
picture named after its package to `catalog/icons`.

A new category needs nothing more than its name.

## The code

`rules` holds what Treehouse decides: PINs, updates, the store's search, the look and the order of the home screen. It
is plain Kotlin and knows nothing of Android. `device` controls Android: the lock, the apps and installing. `data`
stores and downloads. `ui` draws. `MainActivity` picks the screen, `AdminPages` does so behind the PIN and `SetupPages`
before the first one, and `TreehouseApp` creates and connects the parts. A test fails if a layer uses one that it should
not know.

The fonts are under the SIL Open Font License. Their licenses are in `app/src/main/assets/licenses` and in every APK file.

## Building

You need JDK 21 and the Android SDK with platform 37.1.

```sh
./gradlew :app:assembleDebug      # installable test build
./gradlew :app:testDebugUnitTest  # PIN, updates and the store
./gradlew :app:lintDebug
```

To test the store or updates against a server of your own, add `-PstoreUrl=` or `-PreleasesUrl=` to a debug build.

Every commit on `main` becomes a release: GitHub builds and signs it, then locks, updates, restarts and unlocks an emulator
with it, and publishes it only if all of that works. The key is in the secrets `SIGNING_KEYSTORE_BASE64` and
`SIGNING_KEYSTORE_PROPERTIES`. Keep a copy of it somewhere safe: Android refuses an update that is signed with another one.
