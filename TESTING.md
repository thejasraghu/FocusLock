# FocusLock test plan

## Automated tests

| Command | What it covers |
|---|---|
| `./gradlew testDebugUnitTest` | `UsageCalculatorTest` (11 cases: sessions, activity hand-off inside an app, missing pause events, screen off, keyguard/shutdown, midnight clipping, open sessions), `TimeUtilsTest` (23-hour and 25-hour DST days, local midnight, formatting), `PinHasherTest` (PIN format, weak PINs, salted hash, corrupt data, lockout back-off) |
| CI: `.github/scripts/e2e.sh` | Runs on Android 14 and 8 emulators on every push: onboarding, accessibility disclosure, PIN creation, setting a 1–4 minute limit, automatic block when time runs out, block on reopen, wrong-PIN rejection, PIN override, dashboard/stats/focus/settings screens, crash check |
| `./gradlew connectedDebugAndroidTest` | `DatabaseTest` on a device or emulator: Room day replacement, selected apps, override history |

> Tip: for quick manual tests, set a limit of **1–2 minutes** so you don't have to wait half an hour.

## Manual test cases (real device)

| # | Area | Steps | Expected |
|---|---|---|---|
| 1 | Installed app detection | Open **Apps** | All apps with a launcher icon are listed with icons. Search filters by name. Dialer, Settings, launcher and keyboard are not listed |
| 2 | Multiple limits | Tick Instagram, YouTube, WhatsApp. Set 2m, 3m, 5m with ✎ | Dashboard shows each as `used / limit` with coloured bars |
| 3 | Foreground counting | Use YouTube for 1 minute, lock the screen for 2 minutes, unlock | Dashboard shows about 1 minute, not 3 |
| 4 | Warnings | Set a 6-minute limit and use the app | "5 min left" and "1 min left" notifications arrive |
| 5 | Lock on limit | Keep using the app past its limit | Within about 1 second, the app goes home and the block screen shows the limit, today's usage and a countdown to midnight. "Limit reached" and "locked" notifications arrive |
| 6 | Re-open blocked app | Open it from the launcher, from Recents and from a notification | The block screen appears every time. Back goes to the home screen |
| 7 | PIN verification | Tap **Unlock with PIN**, enter a wrong PIN 5 times | Error with remaining tries, then a 30-second wait with a countdown. The wait doubles on further misses |
| 8 | Temporary unlock | Enter the correct PIN (confirm if asked) | The app opens. An override entry appears in Stats → Override history and on the app's limit screen. The overrides-left count goes down |
| 9 | Auto re-lock | Wait out the override (set 5 min in Settings) | The app is blocked again and a "re-locked" notification arrives |
| 10 | Override cap | Use up all daily overrides | The block screen says you've used all overrides. No unlock button |
| 11 | Midnight reset | Set the phone clock to 23:58 (or wait for midnight) with a blocked app | After 00:00 the app opens again. A "limits reset" notification arrives. Yesterday's totals are stored (Stats → Week) |
| 12 | Reboot recovery | Hit a limit, then reboot the phone | After unlocking, the app is still blocked and the usage totals are unchanged. The service comes back without opening FocusLock |
| 13 | Permission revocation | Turn off Usage access or the Accessibility service in Settings | Dashboard shows "Blocking is paused" with a Fix button. The Permissions screen shows *Not granted* |
| 14 | Focus Mode | Keep only WhatsApp, start a 15-minute session | Instagram is blocked with the Focus wall. WhatsApp, the dialer, Messages and Settings still open. Editing limits asks for the PIN. Ending early needs the PIN |
| 15 | Focus end | Let a 5-minute session finish | Focus ends on its own and a "Focus Mode ended" notification arrives |
| 16 | Time-zone change | Change the time zone while a limit is close | Usage is recalculated for the new local day. No wrong blocks |
| 17 | Dark/light mode | Settings → Theme → Light / Dark / System | Every screen and the block screen stay readable. Status-bar icons switch colour |
| 18 | Screen sizes | Test a small phone (≈5"), a large phone and a tablet or foldable, portrait and landscape | Layouts scroll. Nothing is cut off. The keypad stays usable |
| 19 | PIN protection of settings | Settings → turn off overrides | PIN dialog first. The change applies only after the correct PIN |
| 20 | Change PIN | Settings → Change PIN | The current PIN is required, then a new PIN is entered twice |

## OEM matrix to cover
Background-execution behaviour differs between manufacturers. Test at least:

| Vendor / skin | Extra setup to verify |
|---|---|
| Google Pixel (stock Android 14/15) | Restricted-settings flow for the sideloaded APK |
| Samsung (One UI 6/7) | Battery → Unrestricted. Not in "Sleeping apps" |
| Xiaomi / Redmi / POCO (HyperOS/MIUI) | Autostart on. Battery saver → No restrictions |
| OnePlus / Oppo / Realme (ColorOS/OxygenOS) | Battery → Allow background activity |
| Vivo (Funtouch/OriginOS) | High background power consumption allowed |
| Android 8.0 / 9 device (or emulator) | Usage counting without screen-state events (minSdk path) |

Note each device's results for cases 5, 9, 11 and 12. Those are the cases most affected by OEM power management.
