# BETTER MIGRANE

A native Kotlin Android Studio project for Meta Quest refresh-rate and frame-cadence controls, with on-headset Wireless ADB pairing and a GitHub Releases updater.

## What it does

- Detects the headset model and reports the Android display mode visible to the app.
- Uses Meta's documented `debug.oculus.refreshRate` and `debug.oculus.swapInterval` system properties through an explicitly paired Wireless ADB session.
- Offers Quest refresh-rate presets and a custom FPS target field. A custom target is accepted only when it maps to an advertised Quest refresh rate divided by a supported swap interval (1–3); otherwise it is rejected without issuing a change.
- Restores Meta's documented default property values: 72 Hz and swap interval 1.
- Uses the direct Android ADB client library Kadb (`com.flyfishxu:kadb:1.3.0`) rather than a bundled desktop ADB executable, Shizuku, or root.
- Checks the official GitHub Releases API and downloads an APK release asset only when a SHA-256 digest can be validated. Android's normal package installer handles the update.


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
