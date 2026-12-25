# Privacy Policy for FixVol

**Last updated: December 25, 2026**

FixVol is designed with privacy as a foundational principle.

---

## 1. No Data Collection

FixVol is designed to process information locally rather than send it to a remote service. Playback monitoring handles package names, Android app UIDs (when the platform exposes them), audio usage/category and route metadata. Local Android diagnostic logs may include these identifiers and metadata. User-defined per-app rules are saved on-device.

The app does not request:

- Microphone access or audio-content recording
- Location access

The application source does not implement analytics or remote crash reporting.

---

## 2. No Network Access

FixVol is an entirely offline Android system utility. The app manifest does not declare `INTERNET`; application functionality is designed to operate without connectivity.

---

## 3. No Advertising or Tracking

FixVol contains no advertising SDKs, no analytics libraries, and no tracking code of any kind. The application source does not include an advertising or analytics integration.

---

## 4. Local On-Device Storage

FixVol stores user preferences (such as global audio category toggles, per-app rules, and cooldown settings) exclusively on your device using Android's Jetpack DataStore framework. Successful screenshots requested through the app are saved as local image files under its app-specific external-files `screenshots` directory. Screenshots may contain sensitive on-screen information and require Android's capture consent.

---

## 5. Permissions

The app's manifest declares the following permissions:

- `FOREGROUND_SERVICE`: Used to keep playback event monitoring active when configured by the user.
- `FOREGROUND_SERVICE_SPECIAL_USE`: Declares the foreground service subtype required by Android 14+.
- `POST_NOTIFICATIONS`: Used for the ongoing foreground-service status notification and its quick-control actions.
- `SYSTEM_ALERT_WINDOW`: Required for the separate floating quick-controls feature to display over other apps. This feature can be disabled.
- `RECEIVE_BOOT_COMPLETED`: Allows configured monitoring and floating controls to restart after the device boots.

Screen capture uses Android's MediaProjection permission prompt; the manifest does not currently declare a microphone permission.

---

## 6. Contact & Open Source Transparency

FixVol is 100% open source under the Apache License 2.0. The complete source code is publicly inspectable at [https://github.com/ziuus/FixVol](https://github.com/ziuus/FixVol).
