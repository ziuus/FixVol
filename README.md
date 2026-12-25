# FixVol

**The most user-friendly and privacy-respecting volume control for Android devices with broken, unreliable physical volume buttons.**

Play audio. FixVol detects it. Android's native volume panel appears.

> Building this in the open — if it saves you time, a star helps others find it.
> Found a bug, or have an idea? [Open an issue](https://github.com/ziuus/FixVol/issues).
> Bug reports with your device and Android version help most.

---

> **Fix the volume-button problem without replacing Android.**

FixVol is a tiny, open-source Android utility that restores convenient volume control on phones whose physical volume buttons are broken, unreliable, inaccessible, or inconvenient.

FixVol uses the **real Android SystemUI volume controller** rather than replacing Android's volume slider. The separate floating quick-controls feature can be disabled; displaying it over other apps requires Android's overlay permission.

---

## ⚡ How It Works

```text
Spotify / YouTube / Media starts playing
        ↓
FixVol detects playback via AudioPlaybackCallback
        ↓
Identify package & audio usage category
        ↓
Evaluate deterministic user rules
        ↓
Request Android native volume UI (adjustStreamVolume)
        ↓
Android SystemUI volume panel appears
```

The automatic native-panel request uses `ADJUST_SAME` to ask Android to leave the volume unchanged. Explicit volume-up, volume-down and mute controls are separate actions.

---

## ✨ Features

- **Genuine SystemUI Controller**: Triggers Android's native volume slider without altering volume levels.
- **Deterministic Rule Engine**: Custom rules per audio type (Media, Alarm, Ringtone, Calls) and per application.
- **Smart Debouncing**: Prevents repetitive volume UI triggers on audio state changes.
- **100% Offline & Private**: Zero analytics, zero cloud services, zero remote configuration, zero tracking, zero advertising.
- **Material 3 Design**: Built using Kotlin, Jetpack Compose, and DataStore.
- **Permissions**: No accessibility service or microphone permission is declared. Floating controls require display-over-other-apps permission; screenshots request Android's screen-capture consent.

---

## ⚠️ Important Operating & Device Notes

> **Warning**: Android restricts background audio interactions differently across OS versions and device manufacturers. Some devices may require additional configuration or may expose less playback information than others.

### Supported Android Versions Matrix

The current Android build declares `minSdk = 26` (Android 8) and `targetSdk = 35` (Android 15). Those settings indicate install eligibility and the targeted API, not proven compatibility on each Android or OEM version. Playback monitoring and floating controls use foreground services; screenshots require screen-capture consent. In particular, the current manifest does not yet declare the `mediaProjection` foreground-service type required for target API 34+, so screenshots on Android 14+ remain unverified and may fail.

Device-specific validation of background monitoring, native-panel triggering, screenshots, and power/lock controls is still needed.

---

## 🏗️ Architecture

Read the complete technical architecture guide in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

```text
PlaybackMonitor (AudioPlaybackCallback)
        ↓
PlaybackClassifier
        ↓
AppResolver (In-Memory Cache)
        ↓
RuleEngine (Deterministic Rules)
        ↓
EventCoordinator (Debouncing & Prioritization)
        ↓
NativeVolumeController (SystemUI adjustStreamVolume)
        ↓
Android SystemUI
```

---

## 🛠️ Building from Source

### Prerequisites

- JDK 17
- Android SDK 35 / 37

### Commands

```bash
# Clone the repository
git clone https://github.com/ziuus/FixVol.git
cd FixVol

# Run unit tests
./gradlew test

# Build debug APK (unsigned, for local testing only)
./gradlew assembleDebug

# Build signed release APK (requires signing secrets — see below)
./gradlew assembleRelease
```

---

## 📲 Installing via Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) lets you install and auto-update FixVol directly from GitHub — no Play Store required.

### One-tap install

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%253Fid%253Dcom.fixvol.app%2526url%253Dhttps%253A%252F%252Fgithub.com%252Fziuus%252FFixVol%2526author%253Dziuus%2526name%253DFixVol">
    <img src="assets/badge_obtainium.png" alt="Install with Obtainium" width="260">
  </a>
</p>

Tap the badge above. If you have Obtainium installed, it imports FixVol immediately. If not, you'll get a link to install Obtainium first.

### Manual setup

1. Install Obtainium from its [GitHub Releases](https://github.com/ImranR98/Obtainium/releases) or [F-Droid](https://f-droid.org/packages/dev.imranr.obtainium.fdroid/).
2. Tap **Add App**.
3. Enter the source URL: `https://github.com/ziuus/FixVol`
4. Obtainium detects the latest GitHub Release and downloads `FixVol-vX.Y.Z.apk` automatically.
5. Tap **Install** when prompted.

Future releases are downloaded and applied automatically in the background.

---

## 🔑 Setting Up Release Signing (for maintainers)

The release workflow requires a Java keystore uploaded as GitHub Secrets. **Without this, the release workflow will fail intentionally** — unsigned APKs cannot be installed on Android.

### 1 — Generate a keystore (one-time setup)

```bash
keytool -genkey -v \
  -keystore fixvol-release.jks \
  -keyalg RSA -keysize 4096 \
  -validity 10000 \
  -alias fixvol \
  -storepass YOUR_STORE_PASSWORD \
  -keypass YOUR_KEY_PASSWORD \
  -dname "CN=FixVol, O=FixVol, C=IN"
```

> **Keep `fixvol-release.jks` safe and backed up.** Losing it means you can never ship an update that installs over the existing app.

### 2 — Encode the keystore as base64

```bash
base64 -w 0 fixvol-release.jks > fixvol-release.jks.b64
cat fixvol-release.jks.b64   # copy this output
```

### 3 — Add GitHub Secrets

Go to **GitHub → Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret name | Value |
|---|---|
| `KEYSTORE_BASE64` | The base64 string from step 2 |
| `KEYSTORE_PASSWORD` | Your `--storepass` value |
| `KEY_ALIAS` | `fixvol` |
| `KEY_PASSWORD` | Your `--keypass` value |

### 4 — Publish a new release

```bash
git tag v1.3.0
git push origin v1.3.0
```

The release workflow triggers automatically, builds a signed APK named `FixVol-v1.3.0.apk`, and publishes a GitHub Release that Obtainium picks up.

---

## 🔒 Privacy Policy

FixVol:

- Does not upload personal data; playback metadata and app rules are handled locally.
- Does not send data to any server.
- Does not require an account.
- Does not use advertising.
- Does not use analytics or crash reporting.
- Does not record microphone audio or inspect media contents.
- Operates fully offline — no internet permission is declared in the app manifest.
- Stores user settings locally on-device using Jetpack DataStore; successful user-requested screenshots are written to app-specific storage. Local diagnostic logs can include app identifiers and playback metadata.

Read the full [`PRIVACY.md`](PRIVACY.md).

---

## 📄 License

FixVol is open-source software licensed under the [Apache License 2.0](LICENSE).
