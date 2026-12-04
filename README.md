# FocusLock

FocusLock is a native Android app for digital wellbeing. You give each app a daily time budget. When an app's budget runs out, FocusLock blocks it with a full-screen wall. To get back in before midnight, you need your PIN, and every override is logged.

- **Real foreground time**: time is counted from Android's usage-event log, per local calendar day. It's correct across reboots, time-zone changes and daylight-saving days.
- **Blocking works in any app**: Instagram, YouTube, WhatsApp, Chrome, games and so on. It uses an AccessibilityService that only reads which app is in front.
- **PIN overrides with limits**: you choose how long an unlock lasts, how many are allowed per day, and whether a confirmation step comes first. Every override shows up in the app's history.
- **Strict Focus Mode**: blocks every app except the ones you choose for a set time. Calls, emergency services, SMS, contacts, the keyboard, the launcher and Settings always stay available.
- **Private**: the manifest has no INTERNET permission, and the data is excluded from cloud backup.

| | |
|---|---|
| Language / UI | Kotlin 2.0.21 · Jetpack Compose (Material 3, BOM 2024.12.01) |
| Architecture | MVVM · Hilt DI · Coroutines/Flow |
| Storage | Room 2.6.1 (usage, apps, settings, unlock history, block events) · DataStore (preferences) |
| System APIs | UsageStatsManager · AccessibilityService · WorkManager · Android Keystore |
| Build | AGP 8.10.1 · Gradle 8.11.1 · compileSdk/targetSdk 36 (Google Play requirement) · **minSdk 26 (Android 8.0)** |
| Package | `com.thejasraghu.focuslock` |

---

## 1. Build and install

### Option A: Android Studio (recommended)
1. Install **Android Studio** (Ladybug 2024.2 or newer). It comes with JDK 17+ and the Android SDK.
2. **File → Open** and choose the `FocusLock` folder. Wait for the Gradle sync to finish. The first sync downloads dependencies and takes a few minutes.
3. Connect your phone with USB debugging on (**Settings → About phone → tap Build number 7×**, then **Developer options → USB debugging**).
4. Press **Run ▶**. Or build an installable file with **Build → Build App Bundle(s) / APK(s) → Build APK(s)**. The APK ends up at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: command line
```bash
# Needs JDK 17+ and the Android SDK (set ANDROID_HOME or create local.properties with sdk.dir=...)
./gradlew assembleDebug            # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # JVM unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Option C: GitHub Actions (no Android Studio needed)
Every push to `main` runs `.github/workflows/build-apk.yml`. It runs the unit tests, builds the debug APK and the release APK/AAB, and runs an end-to-end test on Android 14 and Android 8 emulators. Download `FocusLock-debug.apk` from the **latest-build** release. Emulator screenshots and test results are in the **e2e-api-34** and **e2e-api-26** releases.

### Installing the APK file on your phone
1. Copy `app-debug.apk` to the phone (Drive, USB, Telegram-to-self…) and tap it.
2. Allow **Install unknown apps** for the app you opened it with, when Android asks.
3. If **Play Protect** warns about an unknown developer, choose **More details → Install anyway**. This warning is normal for any APK that didn't come from the Play Store.

---

## 2. Permission setup (on the phone)

FocusLock walks you through these on first launch (**Onboarding → Permissions → Create PIN**). The Permissions screen shows a live status for each one and notices if one gets revoked.

| Permission | Required? | Why | Where |
|---|---|---|---|
| **Usage access** | Required | Measures per-app on-screen time | Settings → Apps → Special app access → **Usage access** → FocusLock → Allow |
| **Accessibility service** | Required | Detects which app was opened, so it can show the block screen | Settings → **Accessibility** → Installed/Downloaded apps → **FocusLock app blocker** → On |
| **Notifications** (Android 13+) | Recommended | 5-min / 1-min warnings, "locked" and "reset" notices | Asked in-app |
| **Battery: Unrestricted** | Recommended | Stops aggressive OEMs from killing the service | Settings → Apps → FocusLock → Battery → **Unrestricted**. On Xiaomi, also turn on **Autostart** |

### ⚠️ "Restricted setting" on Android 13+ (important for APK installs)
Android 13 and newer grey out the Accessibility switch for apps installed from an APK. To unlock it:
1. Try to turn on **FocusLock app blocker** in Accessibility once. You'll see a "Restricted setting" dialog.
2. Open **Settings → Apps → FocusLock** (the in-app *Open App info* button takes you there).
3. Tap **⋮** (top-right) → **Allow restricted settings** → confirm with your screen lock.
4. Go back to Accessibility and turn the service on.

Apps installed from the Play Store don't hit this step.

---

## 3. How it works

```
 UsageStatsManager events ─► UsageCalculator ─► per-app foreground ms (local day)
                                                    │
 AccessibilityService (window changes) ─► RestrictionEngine.evaluate(pkg)
        │                                 limit · usage · overrides · Focus Mode
        │                                           │
        └─ blocked? ─► GLOBAL_ACTION_HOME + BlockActivity (full screen, countdown, PIN)
```

- **Foreground detection.** `FocusAccessibilityService` listens only to `TYPE_WINDOW_STATE_CHANGED`, with `canRetrieveWindowContent=false`. It ignores keyboards, the status bar and pop-ups that aren't activities.
- **Live enforcement.** While a limited app is in front, the service re-checks at the exact moment the limit runs out, at the 5-minute and 1-minute marks, when an override expires, and at least every 60 seconds. It never blocks on an estimated number: it re-reads the system log first.
- **Usage maths.** `UsageCalculator` replays resume/pause events. It follows one foreground app at a time, merges activity-to-activity transitions inside an app, stops counting when the screen turns off or the lock screen shows, and clips sessions to midnight. It's covered by unit tests.
- **Daily reset.** Every decision is computed for the *current local calendar day*, so limits reset at midnight even if no background job runs. `MidnightResetWorker` then finalizes yesterday's stored totals, clears the blocked flags and sends the "limits reset" notification.
- **Persistence.** Room stores per-day totals, so weekly and monthly reports keep working after Android purges old usage events (usually after about 7–10 days). On first run, FocusLock backfills the last 9 days.
- **Reboots.** Android restarts an enabled accessibility service automatically. `SystemEventsReceiver` restores WorkManager schedules after a reboot, an app update, a clock change or a time-zone change. No foreground service is needed, because the system keeps the bound accessibility service alive.

### PIN security
- 4–6 digits. Trivial PINs such as 1111 or 1234 are rejected.
- Stored as a **salted PBKDF2-HMAC-SHA256 hash (60,000 iterations)**. That hash is then **encrypted with an AES-256-GCM key in the Android Keystore**, so the PIN itself is never stored.
- After 5 wrong attempts you wait 30 seconds. The wait doubles with each further miss, up to 15 minutes.
- Overrides have a daily cap (1–10, default 3), last a set time (5/10/15/30 minutes), can require an extra confirmation step, and are recorded in `unlock_history`. You can see them per app and on the Statistics screen.
- After you enter your PIN, changing limits stays unlocked for 5 minutes, in memory only. During Focus Mode, changing limits always needs the PIN.

### Database (Room)
| Table | Columns |
|---|---|
| `apps` (AppEntity) | packageName, appName, appIconReference, isSelected, dailyLimitMinutes, isBlocked, allowedInFocus, isInstalled, limitSinceDate |
| `daily_usage` (UsageEntity) | id, packageName, date (yyyy-MM-dd), totalUsageSeconds (unique per app and day) |
| `settings` (SettingsEntity) | id, strictModeEnabled, strictModeStartedAt, strictModeEndsAt, strictAllowOverride, pinHash, theme, notificationEnabled |
| `unlock_history` (UnlockHistoryEntity) | id, packageName, unlockTimestamp, unlockDuration (minutes), unlockType |
| `block_events` | id, packageName, timestamp, reason |

---

## 4. Honest limitations (Android policy)
- No regular app can stop the user from turning off its accessibility service, revoking usage access, force-stopping it, clearing its data or uninstalling it. FocusLock is a strong commitment device, not an unbreakable lock. A forgotten PIN can only be reset by clearing the app's data, which also removes your limits.
- FocusLock never blocks the dialer or emergency calls, SMS, contacts, keyboards, the launcher, System UI, Settings or permission dialogs. Android requires this, and it's also the safe choice.
- Some phones (MIUI/HyperOS, ColorOS, Funtouch, older One UI) kill background work aggressively. Setting the battery mode to *Unrestricted* (and turning on *Autostart* on Xiaomi) makes blocking reliable.
- The PIN lockout timer uses the device clock. Changing the clock can shorten it.
- Split-screen and picture-in-picture: time counts for whichever app last came to the front.
- Publishing on Google Play: apps that use the Accessibility API must fill in Play's *Accessibility API declaration* and show a prominent disclosure. The onboarding and permission screens already explain the use. The declaration itself has to be completed in Play Console.

---

## 5. Release build
1. Create a keystore (once):
   `keytool -genkeypair -v -keystore focuslock-release.jks -alias focuslock -keyalg RSA -keysize 4096 -validity 10000`
2. Copy `keystore.properties.example` to `keystore.properties` and fill in the values. This file is git-ignored.
3. Run `./gradlew assembleRelease` for an APK or `./gradlew bundleRelease` for a Play Store AAB.

Release builds use R8 minification and resource shrinking. Without `keystore.properties`, they are signed with the debug key so you can still install and test them.

---

## 6. Project layout
```
app/src/main/java/com/focuslock/app/
├── FocusLockApp.kt, MainActivity.kt
├── block/            BlockActivity · BlockScreen · BlockViewModel
├── service/          FocusAccessibilityService (enforcement)
├── domain/           UsageCalculator · RestrictionEngine · TimeUtils · models
├── data/db|prefs|repo  Room entities/DAOs · DataStore · repositories
├── security/         PinHasher · KeystoreCipher · PinManager · AuthSession
├── notifications/    NotificationHelper (4 channels)
├── permissions/      PermissionChecker · PermissionIntents
├── system/           SystemPackages (never-blocked apps)
├── work/             UsageSync · MidnightReset · FocusEnd workers · WorkScheduler
├── receiver/         SystemEventsReceiver (boot, update, time/time-zone)
└── ui/               theme · components (charts, PIN pad, gate) · navigation · screens/*
```

Testing instructions are in [TESTING.md](TESTING.md). Google Play publishing steps, store listing text and policy answers are in [play-store/PLAY_STORE.md](play-store/PLAY_STORE.md). The privacy policy is [PRIVACY.md](PRIVACY.md) (also published at https://thejasraghu.github.io/FocusLock/privacy-policy.html once GitHub Pages is on).
