# Treehouse

A locked-down launcher for kids' tablets running LineageOS. Kids see only the apps a parent approved. Everything else is
behind a parent PIN.

**Early version.** The checks run on an Android 17 emulator. It has not been tried on a real tablet yet.

It is built for the Fire HD 10 (2023) with LineageOS 24 (Android 17), and has no dependencies beyond Kotlin's own library.

## What it does

- Kids see the time, the battery and the apps a parent ticked. Settings, notifications, recents, safe mode, factory reset
  from the settings, new users and uninstalling are blocked. An approved app cannot open one that is not.
- A new app stays hidden until a parent ticks it.
- Approved apps can update themselves while the tablet is locked. Treehouse takes the place of Android's installer, and
  accepts only newer versions of approved apps.
- Kids can download apps from the Store page without the PIN, but only those a parent ticked. It offers the games of
  [Toybox](https://github.com/RealMrLogan/toybox), checks every download against the catalog, and keeps the installed ones
  up to date while nobody uses the tablet. The Toybox app is not needed.
- Treehouse updates itself from its [releases](https://github.com/RealMrLogan/treehouse/releases) while nobody uses the
  tablet, or when a parent taps "Update Treehouse".

Still to come: Wi-Fi, volume and brightness in the parent settings.

## Set up a tablet

You need a computer with `adb`, USB debugging on, and no accounts on the tablet. Download the APK file from the
[latest release](https://github.com/RealMrLogan/treehouse/releases/latest), then:

```sh
adb install treehouse-*.apk
adb shell dpm set-device-owner io.github.realmrlogan.treehouse/.AdminReceiver
```

Open Treehouse and choose a parent PIN. The tablet locks right after that. To choose the apps, tap Parents, enter the PIN,
then tap "Choose apps".

## Get back in

- **With the PIN:** tap Parents, enter it, then tap "Exit to the normal launcher". After a restart, the tablet is locked again.
- **Without the PIN:** connect the tablet to a computer that it already trusts and run the command below. It ends kids mode
  and clears the PIN. Other apps cannot do this.

  ```sh
  adb shell am broadcast --include-stopped-packages -n io.github.realmrlogan.treehouse/.RecoveryReceiver
  ```

- **If Treehouse itself is broken:** install a repaired version with `adb install -r`, or erase the tablet. Test builds
  (`adb install -t`) can also be removed with
  `adb shell dpm remove-active-admin io.github.realmrlogan.treehouse/.AdminReceiver`.

After five wrong PINs, the next try has to wait 30 seconds. The wait doubles each time, up to 15 minutes, and starts again
after a restart.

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
