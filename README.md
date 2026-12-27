# ScrollOut

**Calm, offline-first screen time tracking and app blocking for Android.**

ScrollOut helps you break mindless scrolling loops without accounts, subscriptions, cloud servers, or telemetry. It has **no `INTERNET` permission** — everything stays on your device.

---

## Key Features

- **Active Mid-Video Session Monitor:** Tracks your active session in restricted apps and shows a quiet status-bar countdown before your per-open or daily budget runs out.
- **Flexible App Limits:** Set daily time limits, per-open session limits, and max daily opens per app.
- **Beast Mode:** Lock distracting apps and `com.android.settings` for a timed focus session so limits cannot be bypassed mid-session.
- **Daily, Weekly & Monthly Analytics:** Native Canvas charts and per-app breakdowns backed by `UsageStatsManager` and local Room snapshots.
- **XP & Daily Streaks:** Earn XP and maintain daily streaks when you stay within your screen-time goals.
- **Material 3 Design:** Clean Green & White Light theme and Deep-Forest Dark Mode (with System, Light, and Dark toggle).

---

## Screenshots

| Dashboard | Statistics | App Limits | Focus Shield |
| :---: | :---: | :---: | :---: |
| *Screenshot placeholder* | *Screenshot placeholder* | *Screenshot placeholder* | *Screenshot placeholder* |

---

## Download & Automatic Updates

- **Direct APK Download:** [Latest GitHub Release](https://github.com/deybdandygo-lgtm/ScrollOut/releases/latest)
- **Verify Integrity (Optional):** Each release includes a `SHA256SUMS.txt` file:
  ```bash
  sha256sum -c SHA256SUMS.txt
  ```
- **Automatic Updates with [Obtainium](https://github.com/ImranR98/Obtainium):** Add `https://github.com/deybdandygo-lgtm/ScrollOut` as an app source in Obtainium to receive update notifications and install new releases directly from GitHub Releases.

---

## Android 13+ Installation Note (Restricted Settings)

Because ScrollOut is sideloaded outside Google Play, Android 13+ restricts **Accessibility Service** access until you explicitly allow it:

1. Install the ScrollOut APK, then open **Settings → Apps → ScrollOut** (tap *See all apps* if needed).
2. Tap the **⋮** menu icon in the top-right corner and select **Allow restricted settings**.
3. Return to ScrollOut's onboarding screen and grant **Usage Access** and enable the **App Blocker Accessibility Service**.

---

## Privacy & Permissions

- **Zero Network Access:** `INTERNET` is intentionally omitted from `AndroidManifest.xml`.
- **No Screen Content Reading:** `AppBlockerService` subscribes only to `typeWindowStateChanged` with `canRetrieveWindowContent="false"`. It only sees which app package entered the foreground.
- **Optional Permissions:** *Display over other apps* (improves Shield launch reliability on Android 14+) and *Notifications* (shows the live session countdown).

---

## Building Locally

### Prerequisites
- JDK 17+ (JDK 21 LTS recommended; `compileOptions` targets Java 11 bytecode)
- Android SDK (compileSdk 37 / minSdk 26)

### Debug Build & Unit Tests
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

### Signed Release Build (Optional)
Create an untracked `keystore.properties` in the repository root (already ignored in `.gitignore`):
```properties
storeFile=path/to/your-release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```
Or pass `SIGNING_KEYSTORE_PATH`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` as environment variables, then run:
```bash
./gradlew :app:assembleRelease
```
Outputs `app/build/outputs/apk/release/ScrollOut-v<versionName>.apk`.

---

## License

Licensed under the [MIT License](LICENSE).
