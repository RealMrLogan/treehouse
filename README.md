# Treehouse

A locked-down launcher for kids' tablets running LineageOS. Kids see only the apps a parent approved. Everything else is
behind a parent PIN.

**In development.** So far there is only the lock, the parent PIN and the ways back out. Do not rely on it yet.

It is built for the Fire HD 10 (2023) with LineageOS 24 (Android 17), and has no dependencies beyond Kotlin's own library.

## Set up a tablet

You need a computer with `adb`, USB debugging on, and no accounts on the tablet.

```sh
adb install -t app-debug.apk
adb shell dpm set-device-owner io.github.realmrlogan.treehouse/.AdminReceiver
```

Open Treehouse and choose a parent PIN. The tablet locks right after that.

## Get back in

- **With the PIN:** tap Parents, enter it, then tap "Exit to the normal launcher". After a restart, the tablet is locked again.
- **Without the PIN:** connect the tablet to a computer that it already trusts and run the command below. It ends kids mode
  and clears the PIN. Other apps cannot do this.

  ```sh
  adb shell am broadcast --include-stopped-packages -n io.github.realmrlogan.treehouse/.RecoveryReceiver
  ```

- **If Treehouse itself is broken:** test builds can be removed with
  `adb shell dpm remove-active-admin io.github.realmrlogan.treehouse/.AdminReceiver`.
  Release builds cannot. Install a repaired version with `adb install -r`, or erase the tablet.

After five wrong PINs, the next try has to wait 30 seconds. The wait doubles each time, up to 15 minutes, and starts again
after a restart.

## Building

You need JDK 21 and the Android SDK with platform 37.1.

```sh
./gradlew :app:assembleDebug      # installable test build
./gradlew :app:testDebugUnitTest  # PIN and waiting time
./gradlew :app:lintDebug
```

A release build is signed if `keystore.properties` exists, with `storeFile`, `storePassword`, `keyAlias` and
`keyPassword`. Keep a copy of the key somewhere safe: Android refuses an update that is signed with another one.
