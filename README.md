<p align="center">
  <img src="docs/assets/holdon-icon.png" alt="HoldOn icon" width="96" />
</p>

<h1 align="center">HoldOn</h1>

<p align="center">
  <strong>Mindful Android unlock gate to stop autopilot phone usage.</strong><br/>
  100% offline, zero ads, open-source Android app (Android 9 - 15).
</p>

<p align="center">
  <a href="https://github.com/JannatulAdon/HoldOn/releases/latest"><strong>Download HoldOn-v1.0.apk (2.5 MB)</strong></a><br/>
  <a href="#how-it-works">How it works</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#install-guide">Install guide</a> ·
  <a href="#for-developers">For developers</a>
</p>

---

**HoldOn** adds a calm 3-second pause right when you unlock your phone: pick why you picked it up, choose how many minutes you need, and get a gentle **Time's up** prompt when your timer ends so you can put your phone down instead of drifting into endless scrolling.

## How It Works

1. **Unlock pause:** Whenever you unlock your phone, HoldOn opens a quiet floating prompt with nothing pre-selected, or one tap on **Lock phone** to put it right back down.
2. **Pick your reason & time:** Tap what you came to do (`Quick look`, `Reply`, `Study`, etc.) and pick `1` to `120` minutes.
3. **Intentional friction on distractions:** Tempting categories (`YouTube`, `Just bored`, `Something else`) add a short breathing pause, a quick verification code, or a typed reason before unlocking.
4. **Gentle Time's up:** A live countdown stays in your notification shade. When time runs out, **Time's up** pops up so you can lock your phone in one tap or intentionally extend.

## Screenshots

| Dashboard | Unlock Gate (Beat 1) | Duration Pick (Beat 2) | Friction Challenge | Time's Up |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/assets/dashboard.png" alt="HoldOn Dashboard" width="180" /> | <img src="docs/assets/unlock-popup.png" alt="HoldOn Unlock Gate" width="180" /> | <img src="docs/assets/unlock-selected.png" alt="HoldOn Duration Picker" width="180" /> | <img src="docs/assets/friction-popup.png" alt="HoldOn Friction Challenge" width="180" /> | <img src="docs/assets/times-up-popup.png" alt="HoldOn Time's Up" width="180" /> |

## Features

- **Two-Beat Floating Unlock Prompt:** Appears immediately after unlock over a dimmed, blurred backdrop (Android 12+) and ignores accidental Back presses. Beat 1 opens unselected with an unmistakable **Lock phone** button; tapping a tile glides open the duration bar, and tapping it a second time starts right away.
- **6 Thoughtful Categories (Plus Custom):**
  - `Quick look` (`2m`, `5s` pause)
  - `Reply` (`5m`, instant)
  - `Study` (`20m`, instant)
  - `YouTube` (`15m`, `20s` wait, extra wait to extend)
  - `Just bored` (`5m`, `35s` wait + 8-character code, extra wait to extend)
  - `Something else` (`5m`, 15+ character genuine reason required)
- **Built-In Anti-Autopilot Friction:** Smooth breathing countdown ring, copy-paste-blocked verification codes (with ambiguous `0/O/1/I/L` characters removed), and smart reason checks that reject gibberish or keyboard mashing.
- **Live Countdown & One-Tap Lock:** Keeps a quiet countdown in your notification shade with an **End & Lock** shortcut, and surfaces a **Time's up** prompt when your minutes end with `+2m`, `+5m`, `+10m`, and `+15m` extensions.
- **Call-Safe & Practical:** Never blocks incoming or active phone and VoIP calls. Supports **Resume active**, **Always ask**, or **15s grace** for quick re-locks, plus a friction-gated **Pause HoldOn** (`15m`, `30m`, or `1h`) when you need a break.

## Privacy Guarantees

HoldOn runs strictly on your phone with zero cloud dependencies:

- **100% offline:** Zero internet permission, zero analytics, zero telemetry, zero ads.
- **Never reads your screen:** HoldOn does not inspect app contents, notifications, messages, or passwords.
- **On-device storage only:** Categories, settings, and unlock history stay local on your phone with device/cloud backups disabled.
- **Call-safe without invasive permissions:** Detects active calls without asking for call logs or phone-state permissions.

## Install Guide

Download **[HoldOn-v1.0.apk (2.5 MB)](https://github.com/JannatulAdon/HoldOn/releases/latest)** on your Android 9 - 15 phone.

1. **Allow "Install unknown apps":** Tap the downloaded `HoldOn-v1.0.apk`. If Android asks, allow your browser or Files app to install apps (**Settings -> Apps -> your browser/Files -> Install unknown apps -> Allow from this source**).
2. **If Google Play Protect pauses the install:**
   - If you see **More details**, tap **More details -> Install anyway**.
   - If Play Protect only shows **Got it** (common on newer Android versions for sideloaded Accessibility apps), open **Play Store -> Profile icon -> Play Protect -> Gear icon -> temporarily turn off "Scan apps with Play Protect"**, install `HoldOn-v1.0.apk`, and turn **Scan apps with Play Protect** right back ON afterward.
   - *(USB alternative)* Installing via `adb install -r HoldOn-v1.0.apk` skips both Play Protect and Restricted Settings.
3. **Turn on Accessibility:** Open **HoldOn** and tap **Enable Accessibility**.
4. **Android 13 - 15 "Restricted settings" step (if HoldOn is greyed out):**
   - First tap the greyed-out **HoldOn** row in Accessibility Settings (under **Installed apps** or **Downloaded apps**).
   - Return to **HoldOn**, expand **Can't turn it on? Restricted settings guide**, and tap **Open App Info**.
   - Tap the **3-dot menu** in the top-right corner of App Info -> **Allow restricted settings** (confirm with fingerprint or PIN).
   - Return to **Accessibility Settings** -> **HoldOn** -> turn **Use HoldOn** ON.
5. **Reliability permissions & test:** Allow **Notifications**, **Exact Alarms**, and **Unrestricted Battery** when prompted so Android does not delay timers or stop the service, then tap **Test Gate** on the Dashboard.

<details>
<summary><strong>Tips for Samsung, Xiaomi / HyperOS, and OnePlus / Oppo phones</strong></summary>

- **Samsung (One UI):** Look under **Accessibility -> Installed apps -> HoldOn**. In **App Info -> Battery**, choose **Unrestricted**, and ensure HoldOn is not listed under **Battery -> Background usage limits -> Sleeping apps / Deep sleeping apps** (add it to **Never auto sleeping apps**).
- **Xiaomi / Redmi / POCO (MIUI / HyperOS):** Look under **Accessibility -> Downloaded apps -> HoldOn**. In **App Info**, enable **Autostart**, set **Battery saver** to **No restrictions**, and under **Other permissions** turn ON **Display pop-up windows while running in the background**.
- **OnePlus / Oppo / Realme (OxygenOS / ColorOS):** Look under **Accessibility -> Downloaded apps -> HoldOn**. In **App Info -> Battery usage**, enable **Allow background activity** (and **Allow auto launch** if present).

</details>

---

## For Developers

### Architecture & Tech Stack

- **Stack:** Kotlin, Jetpack Compose, Material 3 (`minSdk = 28`, `targetSdk = 35`), R8-minified & resource-shrunk (`2.5 MB` release APK).
- **Package Layout** (`app/src/main/java/com/sureapp/android/`):
  - `data/` - `Models.kt`, `DefaultCategories.kt`, `SureRepository.kt` (JSON `SharedPreferences` storage, non-destructive v1->v2 category migration, persisted `ActiveSession` recovery).
  - `domain/` - `SessionStateMachine.kt` (pure session & gate state transitions), `FrictionValidator.kt` (anti-paste and genuine-reason validation).
  - `service/` - `SureAccessibilityService.kt`, `OverlayController.kt`, `NotificationHelper.kt`, `SessionExpiryReceiver.kt`.
  - `ui/` - `theme/` (Quiet Mineral design tokens), `overlay/` (`GateOverlayScreen.kt`), `screens/` (`DashboardScreen.kt`, `CategoriesScreen.kt`, `HistoryScreen.kt`, `SettingsScreen.kt`), `components/` (`SureComponents.kt`).
- **Under the Hood & Privacy Verification:**
  - **Overlay & Key Blocking:** Uses `TYPE_ACCESSIBILITY_OVERLAY` with `flagRequestFilterKeyEvents` + `onKeyEvent` and API 33+ `OnBackInvokedCallback`, while keeping `android:canRetrieveWindowContent="false"` in `app/src/main/res/xml/accessibility_service_config.xml`.
  - **Timers & Notifications:** Uses `SystemClock.elapsedRealtime()` + exact `AlarmManager` expiry + native SystemUI countdown chronometer (`setUsesChronometer(true)`, `setChronometerCountDown(true)`) with zero 1Hz IPC polling.
  - **Call Safety:** Listens to `AudioManager.mode` (`OnModeChangedListener` on API 31+, 1s overlay polling on API 28-30) without requesting `READ_PHONE_STATE`.
  - **Manifest Hardening:** `android:allowBackup="false"` in `app/src/main/AndroidManifest.xml`.
  - **Package ID Note:** `app/build.gradle.kts` retains `applicationId = "com.sureapp.android"` in `v1.0.0` so existing installs and Accessibility Service grants upgrade without data loss; renaming to `com.holdon.android` is queued post-midterm.

### Build from Source

Requirements: JDK 21 (or JDK 17+) and Android SDK (`compileSdk = 35`, `minSdk = 28`).

```bash
# Run unit tests (25/25)
bash ./gradlew testDebugUnitTest --no-daemon

# Build a debug APK
bash ./gradlew assembleDebug --no-daemon
```

### Signed Release Builds

`app/build.gradle.kts` reads signing credentials from a gitignored `app/keystore.properties` (or root `keystore.properties`), or from environment variables `HOLDON_STORE_PASS`, `HOLDON_KEY_ALIAS` (defaults to `"sure"`), and `HOLDON_KEY_PASS` (with legacy `SURE_STORE_PASS` / `SURE_KEY_PASS` env fallbacks). No signing credentials are stored in git.

```properties
# app/keystore.properties (gitignored)
storePassword=your-store-password
keyAlias=sure
keyPassword=your-key-password
```

Place your keystore at `app/sure-release.keystore` (also gitignored) and build:

```bash
bash ./gradlew assembleRelease --no-daemon
```

## License

Licensed under the [MIT License](LICENSE).
