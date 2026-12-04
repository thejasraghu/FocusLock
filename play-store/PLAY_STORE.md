# Publishing FocusLock on Google Play

Everything here is ready to copy and paste into Play Console. The steps marked **(you)** need your Google account, payment or phone and can't be done for you.

| Item | Value |
|---|---|
| Package name | `com.thejasraghu.focuslock` |
| App bundle | `FocusLock-1.0.0-release.aab`, signed with the upload key |
| Upload key | `focuslock-upload.jks` + `keystore.properties`. **Back these up privately. Never put them on GitHub.** |
| Privacy policy URL | https://github.com/thejasraghu/FocusLock/blob/main/PRIVACY.md (or, after you turn on GitHub Pages: https://thejasraghu.github.io/FocusLock/privacy-policy.html) |
| Target API | 36 (Android 16), which Play requires for new apps since 31 Aug 2026 |
| Store icon / feature graphic | `play-store/icon-512.png`, `play-store/feature-graphic-1024x500.png` |

---

## 1. Create the developer account (you)
1. Go to https://play.google.com/console/signup and sign in with the Google account you want to publish under.
2. Choose **Personal** account (unless you have a registered business with a D-U-N-S number).
3. Pay the one-time **US $25** fee and finish **identity verification**: government ID, plus phone and email checks. Verification can take a few days.

> **Personal accounts created after 13 Nov 2023 must run a closed test with at least 12 testers who stay opted in for 14 days in a row** before Google unlocks Production. Plan about 3 weeks for the first launch. Organization accounts are exempt.

## 2. Create the app
Play Console → **Create app**
- App name: **FocusLock: App Time Limits**
- Default language: English (United States), or English (India) if you prefer
- App or game: **App** · Free or paid: **Free**
- Tick both declarations → **Create app**

## 3. Store listing (Grow → Store presence → Main store listing)
**App name** (26/30):
```
FocusLock: App Time Limits
```
**Short description** (80/80):
```
Set a daily time limit for each app. Blocked when time is up. Unlock with a PIN.
```
**Full description**:
```
FocusLock helps you take back control of your screen time. Give each app its own daily budget — 30 minutes of Instagram, 45 of YouTube — and FocusLock blocks the app when the time is used up.

DAILY LIMITS THAT ACTUALLY HOLD
• Pick any installed app and set a limit in hours and minutes
• Counts real on-screen time, not time the phone is merely on
• Warnings at 5 minutes and 1 minute left
• Full-screen block when the limit is reached, with a countdown to the midnight reset

PIN-PROTECTED, NOT EASY TO CHEAT
• Create a 4–6 digit PIN during setup
• Unlock a blocked app for a few minutes only with your PIN
• You choose how long an unlock lasts and how many you get per day
• Every override is logged in your history
• Changing limits requires your PIN

STRICT FOCUS MODE
• Block everything except the apps you choose for a set time
• Calls, emergency services, SMS, contacts and Settings always stay available
• Ending early requires your PIN

INSIGHTS
• Today's screen time, remaining time and blocked apps on one dashboard
• Daily, weekly and monthly charts, most-used apps and per-app history
• Estimated time saved since you set your limits

PRIVATE BY DESIGN
• No accounts, no ads, no tracking
• FocusLock has no internet permission — your usage data never leaves your phone

ACCESSIBILITY SERVICE DISCLOSURE
FocusLock uses Android's AccessibilityService API only to detect which app you open, so it can show the block screen when that app's daily limit is used up or when it isn't allowed during Focus Mode. It does not read screen content, text you type or anything inside other apps, and no data is collected or shared. You are asked for consent before enabling it and can turn it off any time.

FocusLock also needs Usage Access to measure how long each app is used. Both permissions are explained in the app before you grant them.
```
**Graphics**
- App icon: `play-store/icon-512.png`
- Feature graphic: `play-store/feature-graphic-1024x500.png`
- Phone screenshots: the six images in `screenshots/` from the store kit (1080×2160, taken from the app running on an Android 14 emulator). Upload all six in order.

**Category**: Productivity · **Tags**: Productivity, Digital wellbeing (if offered) · **Contact email**: your email (shown publicly)

## 4. App content (Policy → App content)

| Section | Answer |
|---|---|
| **Privacy policy** | https://github.com/thejasraghu/FocusLock/blob/main/PRIVACY.md |
| **App access** | *All functionality is available without special access.* Note for reviewers: "No login. On first launch, create any 4–6 digit PIN (for example 4829). Grant Usage access and the FocusLock accessibility service when asked." |
| **Ads** | No, my app does not contain ads |
| **Content rating** | Category **Utility, Productivity, Communication or Other**. Answer **No** to every question (no violence, sexuality, gambling, user interaction, location sharing, or purchases). Expected rating: Everyone / 3+ |
| **Target audience** | 13–15, 16–17, 18 and over. Don't select under 13 |
| **News app** | No |
| **Data safety** | See below |
| **Government app** | No |
| **Financial features** | None |
| **Health apps** | No health features |
| **Advertising ID** | No, the app does not use advertising ID |

### Data safety form
- *Does your app collect or share any of the required user data types?* → **No**.
  Reason: Play's definition of "collected" means sent off the device. FocusLock processes app usage and the foreground app name only on the device, with no internet permission.
- *Is all user data encrypted in transit?* → not asked when nothing is collected. If it is asked, answer "Yes" (no data is transmitted).
- *Do you provide a way for users to request that their data is deleted?* → Data is stored only on the device. Users delete it by clearing app storage or uninstalling.

### Sensitive permissions → **Accessibility API declaration**
FocusLock is **not** an accessibility tool (`isAccessibilityTool` is not set). Complete the declaration:
- **Core functionality using the API**: *"FocusLock is a digital-wellbeing app blocker. The user sets daily time limits for chosen apps and optional Focus Mode sessions. The AccessibilityService listens only to TYPE_WINDOW_STATE_CHANGED events to read the package name of the app in the foreground. When that app has exhausted its user-defined daily limit, or is not on the user's allowed list during Focus Mode, FocusLock opens its own full-screen block screen on top of it. The service performs no actions on the user's behalf (no gestures, clicks or global actions). canRetrieveWindowContent is false; no screen content, keystrokes or personal data are read, stored off-device or shared. The app has no INTERNET permission."*
- **Prominent disclosure**: shown in-app on the Permissions screen. Tapping *Open Accessibility settings* first opens the dialog "FocusLock uses the Accessibility Service API", which explains the purpose and data use and needs an explicit **Agree** tap.
- **Video**: `accessibility-declaration-video.mp4` in the store kit is a 64-second recording of exactly this flow, made on an Android 14 emulator. **(you)** Upload it to YouTube as **Unlisted** and paste the link into the declaration. It shows:
  1. Opening FocusLock → Onboarding → *Get started* → Permissions screen
  2. Tapping *Open Accessibility settings* → the disclosure dialog → **Agree**
  3. Enabling *FocusLock app blocker* in Android Accessibility settings
  4. Returning to FocusLock with both permissions shown as granted

## 5. Upload the build: closed testing (you)
1. **Test and release → Testing → Closed testing → Create track** (or use the default *Alpha* track).
2. **Testers**: create an email list with **at least 12** Gmail addresses of people with Android phones (friends, classmates, family). They must opt in through the link Play gives you and keep the app installed for 14 days.
3. **Create new release** → Play App Signing: accept **Use Google-generated key** (recommended).
4. Upload `FocusLock-1.0.0-release.aab`. Release name `1.0.0 (1)`. Release notes: `First release of FocusLock.`
5. **Countries/regions**: select where testers are, or all.
6. Review → **Start rollout to Closed testing**. Google reviews it, usually within 1–7 days because of the Accessibility declaration.
7. Share the opt-in link with your testers.

## 6. Go to production (you, after 14 days)
**Dashboard → Apply for production**. Answer the short questionnaire about your test (what feedback you got, what you changed). After approval: **Production → Create release** → add the same (or a newer) AAB → roll out.

## 7. Shipping updates later
1. Increase `versionCode` (and `versionName`) in `app/build.gradle.kts` and push. GitHub builds a new unsigned AAB.
2. Sign it with the upload key:
   ```bash
   jarsigner -keystore focuslock-upload.jks -storepass <password> FocusLock-release-unsigned.aab focuslock-upload
   ```
   Or build locally with `keystore.properties` in the project root and run `./gradlew bundleRelease`.
3. Upload the signed AAB as a new release.

> Lost the upload key? With Play App Signing, Google can reset it (Play Console → Setup → App signing → *Request upload key reset*). Keep a backup anyway.

## Phones that already have the test APK
The `FocusLock-debug.apk` you sideloaded is signed with a different key than the Play version. **Uninstall it before installing from Play.**
