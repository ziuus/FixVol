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

When the notification or floating controls are active, tapping **Volume** explicitly requests Android's media volume panel, independently of automatic playback category rules and cooldown. A rejected request reports failure rather than silently pretending the panel appeared; whether Android actually displays it remains device-dependent.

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
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.fixvol.app%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fziuus%252FFixVol%2522%252C%2522author%2522%253A%2522ziuus%2522%252C%2522name%2522%253A%2522FixVol%2522%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255EFixVol-v%255B0-9%255D%252B%255C%255C%255C%255C.%255B0-9%255D%252B%255C%255C%255C%255C.%255B0-9%255D%252B%255C%255C%255C%255C.apk%2524%255C%2522%252C%255C%2522includePrereleases%255C%2522%253Afalse%257D%2522%257D">
    <img src="assets/badge_obtainium.png" alt="Install with Obtainium" width="260">
  </a>
</p>

Tap the badge above and review the app configuration in Obtainium before confirming. The preset filters stable, named FixVol release APKs so the separate CI/debug APK is not selected. If Obtainium is not installed, the redirect offers its download page.

### Manual setup

1. Install Obtainium from its [GitHub Releases](https://github.com/ImranR98/Obtainium/releases) or [F-Droid](https://f-droid.org/packages/dev.imranr.obtainium.fdroid/).
2. Tap **Add App**.
3. Enter the source URL: `https://github.com/ziuus/FixVol`
4. Under **Filter APKs by Regular Expression**, enter `^FixVol-v[0-9]+\.[0-9]+\.[0-9]+\.apk$`. The stable named release APK is the intended install asset; the current release also contains a distinct `app-debug.apk` for testing. This filter avoids picking the debug APK.
5. Review the matching version and tap **Install** when prompted. Alternatively, download the named `FixVol-vX.Y.Z.apk` directly from [GitHub Releases](https://github.com/ziuus/FixVol/releases/latest).

Obtainium can check for subsequent updates using this filter. Background installation depends on Android and your Obtainium settings. If Android reports a signing-certificate mismatch, do not uninstall your existing app or erase its settings just to force an update; report the issue so the release-signing path can be checked.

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

### 4 — Prepare a new release (read-only preflight)

Choose an explicit stable version strictly newer than the currently released version, add reviewed notes for it in `CHANGELOG.md`, and independently verify the previous **signed stable** APK's package ID, signing certificate and versionCode (not its debug APK or an inferred versionCode). Then inspect the local preflight usage:

```bash
bash release.sh --help
```

Supply `--version vX.Y.Z`, `--previous-version vA.B.C`, and `--previous-version-code` from that verified prior release. After a local release build, supply `--metadata /path/to/release/output-metadata.json` to check the declared release variant, package, exact version/code and expected single `app-release.apk` output. The helper does not build, sign, edit the changelog, create a tag, push, publish or install anything. The reported asset name is `FixVol-vX.Y.Z.apk`; a passing metadata check alone does **not** verify an APK's actual manifest, signature, installability or compatibility.

The old hardcoded tag/push/changelog Makefile helpers are disabled. Before any separately authorized publication, verify the actual signed APK against the existing signing certificate and app ID, and complete a native upgrade without uninstalling or losing settings. The existing GitHub release workflow is tag-triggered; this preflight does not trigger it.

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
