# One Clean Pro

One Clean Pro is a cache cleaner for Android. It uses Android Accessibility to open the system settings page for each selected app and tap the system's **Clear cache** button. It does not request internet access and has no ads or analytics.

**Status:** Work in progress. This repository contains version 1.4.7 (version code 13). Cleaning depends on the layout and language of system Settings and may skip apps when it cannot find the right button. Use Dry Run to check what it finds without clearing cache.

## Permissions

- **Accessibility:** navigates the system Settings pages. Grant it only if you want the app to automate these taps. The first run can start when you return from granting this permission.
- **Usage access:** allows the app to estimate cache sizes. If Android does not provide a size, the app may display it as unavailable.
- **Display over other apps:** lets the optional cleaning progress overlay display while Settings is open.

## Build

Use JDK 17 and Android SDK Platform 36 with Build Tools 36.0.0. Set `ANDROID_HOME` or put `sdk.dir` in a local `local.properties` file, then run `./gradlew :app:assembleDebug`. The debug APK is written to `app/build/outputs/apk/debug/`.

For a release build, run `./gradlew :app:assembleRelease` and supply your own signing configuration if needed. Do not commit local configuration, keystores, or passwords.

## Licence

All rights reserved for the original project code. Third-party components retain their own licences.
