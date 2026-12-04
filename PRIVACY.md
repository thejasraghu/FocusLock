# FocusLock Privacy Policy

_Effective 4 December 2026 · Applies to the FocusLock Android app (package `com.thejasraghu.focuslock`)_

## Summary

FocusLock helps you limit how long you use apps on your own phone. Everything it needs is processed and stored only on your device. FocusLock does not collect, upload, sell or share any personal data. The app does not request internet access, so it cannot send data anywhere.

## Information the app uses on your device

- **App usage time** (through Android's Usage Access permission): how long each app was in the foreground, used to enforce the daily limits you set and to draw your statistics.
- **Which app is currently open** (through the Accessibility Service API): only the package name of the app in front, used to show the block screen when that app's limit is used up or it isn't allowed during Focus Mode.

- **List of installed apps**: names and icons of apps with a launcher icon, so you can choose which ones to limit.
- **Your settings**: limits, Focus Mode sessions, a history of PIN overrides and blocked opens, and notification preferences.

- **Your PIN**: never stored. FocusLock keeps only a salted, one-way hash of it, encrypted with a key held in the Android Keystore.

## Accessibility Service API

FocusLock uses the AccessibilityService API solely to know which app has come to the foreground, so it can block apps according to the rules you created. It does not read screen content, text you type, passwords, messages, or anything inside other apps, and it does not perform actions on your behalf other than returning to the home screen when a blocked app is opened. Before you enable the service, the app shows a disclosure and asks for your consent. You can turn the service off at any time in Settings > Accessibility.

## Sharing and third parties

FocusLock contains no advertising, analytics, crash-reporting or tracking SDKs. No data is shared with the developer or any third party. App data is excluded from Android cloud backup and device-to-device transfer.

## Data retention and deletion

Data stays on your device until you delete it. Daily usage history older than about 400 days is removed automatically. You can delete all FocusLock data at any time with Settings > Apps > FocusLock > Storage > Clear data, or by uninstalling the app.

## Children

FocusLock is not directed at children under 13 and does not knowingly collect information from anyone.

## Changes and contact

If this policy changes, the updated version will be published at this address with a new effective date. Questions: open an issue at [github.com/thejasraghu/FocusLock/issues](https://github.com/thejasraghu/FocusLock/issues).

    FocusLock is an independent app and is not affiliated with Google or the makers of the apps it can limit.
