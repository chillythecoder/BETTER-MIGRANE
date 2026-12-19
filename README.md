# BETTER MIGRANE

A native Kotlin Android Studio project for Meta Quest refresh-rate and frame-cadence controls, with on-headset Wireless ADB pairing and a GitHub Releases updater.

## What it does

- Detects the headset model and reports the Android display mode visible to the app.
- Uses Meta's documented `debug.oculus.refreshRate` and `debug.oculus.swapInterval` system properties through an explicitly paired Wireless ADB session.
- Offers Quest refresh-rate presets and a custom FPS target field. A custom target is accepted only when it maps to an advertised Quest refresh rate divided by a supported swap interval (1–3); otherwise it is rejected without issuing a change.
- Restores Meta's documented default property values: 72 Hz and swap interval 1.
- Uses the direct Android ADB client library Kadb (`com.flyfishxu:kadb:1.3.0`) rather than a bundled desktop ADB executable, Shizuku, or root.
- Checks the official GitHub Releases API and downloads an APK release asset only when a SHA-256 digest can be validated. Android's normal package installer handles the update.

## Important behavior and limitations

**This does not guarantee that every game renders at the chosen FPS.** Display refresh rate (Hz), app render rate (FPS), and compositor reprojection/spacewarp are separate. The app writes documented Quest developer properties and confirms that `getprop` returns the requested values; that confirmation is not proof that every game's renderer follows the target. The app also displays the Android display mode returned by the platform API where available.

The Meta Quest 3S officially supports 72, 80, 90, and 120 Hz. Other Quest models have different capabilities; the app selects a model-based list and rejects custom frame cadences it cannot represent. Quest 3 extended refresh rates depend on Horizon OS version and hardware; this first version sticks to the standard set.

Meta documents the system properties as developer/testing controls. Property changes do not persist across headset reboot. Wireless Debugging must be enabled manually in Quest Developer settings, and Android may rotate its connection port. Pairing and connection ports are separate. ADB permission/behavior is subject to Horizon OS and must be validated on a physical headset.

The default reset action writes 72 Hz, swap interval 1, and disables the developer sysPropDebug flag, matching the default property state used by the app. It does not reset unrelated headset settings or alter a game's own settings.

## Wireless ADB setup on the headset

1. Enable Developer Mode for the headset and enable Wireless Debugging in Quest Settings → System → Developer.
2. In the Wireless Debugging screen, open the pairing-code dialog and copy the headset IP, **pairing port**, and six-digit code.
3. Return to the main Wireless Debugging screen and note its separate **connection port**.
4. Enter the same headset IP, pairing port, code, and connection port in BETTER MIGRANE, then choose **Pair and Connect**.
5. Approve the Android authorization prompt if shown. The app verifies its session by executing a harmless `echo` command.
6. For later sessions, use **Connect Using Saved Authorization** with the current connection port. If the port changed, update it or pair again.

The ADB connection is to the headset itself over its Wi-Fi interface. It requires no external computer, root, or Shizuku, but it still requires the headset's own Developer Mode/Wireless Debugging authorization.

## Build

- Android Studio with JDK 17 or newer.
- Android SDK Platform 36 and Build Tools installed.
- Network access for Gradle/Maven Central dependencies.

Open this directory in Android Studio and allow Gradle sync. Or run:

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows:

```bat
gradlew.bat testDebugUnitTest assembleDebug
```

The Gradle launcher in this project bootstraps Gradle 8.11.1 from the official Gradle distribution URL on first use. It needs network access on first launch. Build output: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub updater release format

The app checks:

`https://api.github.com/repos/chillythecoder/BETTER-MIGRANE/releases/latest`

Publish a non-draft GitHub Release with a tag matching the app version (for example `v1.0.1`) and attach one APK asset. GitHub's release asset API should provide a `digest` field with a `sha256:<64-hex>` value. For compatibility, the updater also accepts a sidecar named exactly `<apk-file-name>.sha256` containing the SHA-256 hash. The updater refuses to install an APK if no valid digest is available or if the digest mismatches.

The updater compares semantic numeric versions, downloads only an HTTPS GitHub release asset, saves it in app-private storage, verifies SHA-256, then opens Android's package installer. Updates must be signed with the same Android signing key as the installed app or Android will reject the update. The app does not silently install APKs.

The repository is initially empty and has no releases. Until the first APK release is published, the updater correctly reports that no update/release asset is available.

## Project structure

- `MainActivity.kt` — dashboard, ADB pairing/connection, property application, default reset, and updater UI.
- `CadencePlanner.kt` — pure custom FPS-to-refresh/swap-interval planner.
- `CadencePlannerTest.kt` — JVM unit tests for supported and unsupported targets.
- `app/src/main/res/drawable-nodpi/better_migrane_logo.png` — exact user-provided logo.
- `app/src/main/res/mipmap-*` — launcher icon variants generated from the supplied logo.
- `app/src/main/AndroidManifest.xml` — application permissions and FileProvider.

## Third-party dependency

Kadb 1.3.0 is licensed under Apache License 2.0. See `THIRD_PARTY_NOTICES.md` and the upstream project: https://github.com/flyfishxu/Kadb.
