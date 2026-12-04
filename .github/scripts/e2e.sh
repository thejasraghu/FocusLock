#!/usr/bin/env bash
# End-to-end test of FocusLock on an emulator (run by .github/workflows/build-apk.yml).
# Walks through real user flows with adb + uiautomator, takes screenshots and records the
# accessibility-disclosure flow as a video (needed for the Google Play declaration).
set -u

APK="${1:-out/FocusLock-debug.apk}"
PKG="com.thejasraghu.focuslock"
SERVICE="$PKG/com.focuslock.app.service.FocusAccessibilityService"
PIN_DIGITS="4 8 2 9"
OUT="e2e"
UI=".github/scripts/ui.py"
mkdir -p "$OUT"
: > "$OUT/summary.txt"
PASS=0
FAIL=0

log() { echo "[e2e] $*" | tee -a "$OUT/summary.txt"; }
pass() { PASS=$((PASS + 1)); log "PASS: $*"; }
fail() { FAIL=$((FAIL + 1)); log "FAIL: $*"; }

dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  # Slow CI emulators sometimes show "<system app> isn't responding" dialogs; dismiss them with "Wait".
  if python3 "$UI" has "$OUT/ui.xml" "isn't responding" contains; then
    local xy
    xy=$(python3 "$UI" center "$OUT/ui.xml" "Wait" exact)
    if [ -n "$xy" ]; then adb shell input tap $xy; log "dismissed a system 'isn't responding' dialog"; sleep 2; fi
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  fi
}
# has TEXT [mode] [tries]
has() {
  local tries="${3:-8}"
  for _ in $(seq 1 "$tries"); do
    dump
    if python3 "$UI" has "$OUT/ui.xml" "$1" "${2:-exact}"; then return 0; fi
    sleep 1.5
  done
  return 1
}
# tap TEXT [mode]
tap() {
  for _ in $(seq 1 8); do
    dump
    local xy
    xy=$(python3 "$UI" center "$OUT/ui.xml" "$1" "${2:-exact}")
    if [ -n "$xy" ]; then
      adb shell input tap $xy
      sleep 1.2
      return 0
    fi
    sleep 1.5
  done
  log "could not find '$1' to tap. Visible texts:"
  python3 "$UI" texts "$OUT/ui.xml" | head -40 | sed 's/^/    /' | tee -a "$OUT/summary.txt"
  return 1
}
expect() { # expect TEXT MODE TRIES DESCRIPTION
  if has "$1" "$2" "$3"; then pass "$4"; else fail "$4 (did not see '$1')"; python3 "$UI" texts "$OUT/ui.xml" | head -30 | sed 's/^/    /' >> "$OUT/summary.txt"; fi
}
shot() { sleep 0.8; adb exec-out screencap -p > "$OUT/$1.png"; }
scroll_down() { adb shell input swipe 540 1700 540 700 350; sleep 1.2; }
foreground() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
enter_pin() { for d in $PIN_DIGITS; do tap "$d"; done; tap "Confirm PIN"; }
open_focuslock() { adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 3; }
a11y_enabled() { adb shell settings get secure enabled_accessibility_services | grep -q "$PKG"; }

# ---------------------------------------------------------------------------------------------
log "Device: $(adb shell getprop ro.product.model) / Android $(adb shell getprop ro.build.version.release) (API $(adb shell getprop ro.build.version.sdk))"
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
# Let the freshly booted emulator settle (launcher, Play services) before driving the UI.
for _ in $(seq 1 30); do
  [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break
  sleep 2
done
sleep 25
adb shell input keyevent KEYCODE_HOME
sleep 3
dump

if adb install -r -g "$APK" >/dev/null; then pass "APK installs"; else fail "APK install"; exit 1; fi
adb shell appops set "$PKG" GET_USAGE_STATS allow
adb logcat -c

# Pick an app to limit that exists on this emulator image.
TARGET_PKG=""; TARGET_LABEL=""
for cand in "com.google.android.calculator:Calculator" "com.android.calculator2:Calculator" \
            "com.google.android.deskclock:Clock" "com.android.deskclock:Clock" \
            "com.android.chrome:Chrome" "com.google.android.apps.maps:Maps" "com.google.android.youtube:YouTube" \
            "com.android.camera2:Camera"; do
  p="${cand%%:*}"
  if adb shell pm list packages "$p" | grep -qx "package:$p"; then TARGET_PKG="$p"; TARGET_LABEL="${cand##*:}"; break; fi
done
log "Target app for limit test: $TARGET_LABEL ($TARGET_PKG)"

# ---- 1. Onboarding + accessibility disclosure (recorded for the Play declaration) -------------
adb shell screenrecord --bit-rate 6000000 --time-limit 150 /sdcard/disclosure.mp4 >/dev/null 2>&1 &
REC_PID=$!
sleep 1
open_focuslock
expect "Give each app a daily budget" exact 12 "Splash -> onboarding shown"
shot 01-onboarding
tap "Next"; tap "Next"; tap "Next"; shot 01b-onboarding-last; tap "Get started"
expect "Set up permissions" exact 8 "Permissions screen shown"
shot 02-permissions
tap "Open Accessibility settings"
expect "FocusLock uses the Accessibility Service API" exact 6 "Prominent accessibility disclosure shown before settings"
shot 03-accessibility-disclosure
sleep 2
tap "Agree"
sleep 2
# Try to enable the service through the real Settings UI (labels differ slightly per Android version).
tap "Downloaded apps" || tap "Installed apps" || true
tap "FocusLock app blocker" || true
tap "Use FocusLock app blocker" || tap "FocusLock app blocker" || true
tap "Allow" || { tap "OFF" && tap "OK"; } || true
sleep 2
if a11y_enabled; then pass "Accessibility service enabled through Settings UI"; else
  log "Settings UI path not found on this image; enabling the service with adb instead"
  adb shell settings put secure enabled_accessibility_services "$SERVICE"
  adb shell settings put secure accessibility_enabled 1
fi
open_focuslock
expect "Granted" exact 8 "Permissions detected as granted after returning"
sleep 2
adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
wait $REC_PID 2>/dev/null || true
sleep 2
adb pull /sdcard/disclosure.mp4 "$OUT/accessibility-disclosure-flow.mp4" >/dev/null 2>&1 || true

# ---- 2. Create PIN -------------------------------------------------------------------------------
tap "Continue"
expect "digit PIN" contains 8 "Create PIN screen shown"
shot 04-create-pin
enter_pin
expect "Confirm your PIN" exact 6 "PIN confirmation step"
enter_pin
expect "Screen time today" exact 20 "Dashboard shown after setup"
shot 05-dashboard-first-run

# ---- 3. Set a short limit ------------------------------------------------------------------------
tap "Apps"
expect "android.widget.EditText" class 10 "Installed apps list loaded"
tap "android.widget.EditText" class
adb shell input text "$TARGET_LABEL"
sleep 2
shot 06-apps-search
tap "Set limit for $TARGET_LABEL"
expect "Limit this app" exact 8 "Limit configuration screen shown"
LIMIT_TEXT=""
for frac in 0.03 0.045 0.06 0.08 0.10; do
  dump
  read -r x1 y1 x2 y2 < <(python3 "$UI" bounds "$OUT/ui.xml" android.widget.SeekBar class)
  if [ -z "${x1:-}" ]; then break; fi
  x=$(python3 -c "print(int($x1 + ($x2 - $x1) * $frac))"); y=$(( (y1 + y2) / 2 ))
  adb shell input tap "$x" "$y"; sleep 1; dump
  LIMIT_TEXT=$(python3 "$UI" value "$OUT/ui.xml" '[1-4]m' regex || true)
  if [ -n "$LIMIT_TEXT" ]; then break; fi
done
LIMIT_MIN="${LIMIT_TEXT%m}"
if [ -n "$LIMIT_MIN" ]; then pass "Custom limit set with the minute slider: ${LIMIT_MIN} min"; else fail "Could not set a 1-4 minute limit"; LIMIT_MIN=2; fi
shot 07-limit-config
tap "Save limit"
sleep 2

# ---- 4. Use the app until the limit is reached ---------------------------------------------------
adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell monkey -p "$TARGET_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 5
if foreground | grep -q "$TARGET_PKG"; then pass "$TARGET_LABEL opens normally before the limit"; else fail "$TARGET_LABEL did not open: $(foreground)"; fi
shot 08-app-in-use
WAIT=$(( LIMIT_MIN * 60 - 15 ))
log "Waiting ${WAIT}s while $TARGET_LABEL stays in the foreground…"
sleep "$WAIT"
BLOCKED=0
for _ in $(seq 1 18); do
  if foreground | grep -q "BlockActivity"; then BLOCKED=1; break; fi
  sleep 5
done
if [ "$BLOCKED" = 1 ]; then pass "Block screen appeared automatically when the ${LIMIT_MIN}-minute limit ran out"; else fail "Block screen did not appear (foreground: $(foreground))"; fi
expect "Daily time limit reached!" exact 6 "Block screen shows the limit message"
expect "Limits reset in" exact 3 "Block screen shows the reset countdown"
shot 09-block-screen
if adb shell dumpsys notification --noredact 2>/dev/null | grep -qE "min left|Daily limit reached"; then pass "Warning / limit notifications posted"; else log "note: no warning notification seen (non-fatal)"; fi

# ---- 5. Re-opening the blocked app is blocked again ----------------------------------------------
tap "Close app"
sleep 2
adb shell monkey -p "$TARGET_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 4
if foreground | grep -q "BlockActivity"; then pass "Re-opening the blocked app shows the block screen again"; else fail "Blocked app could be reopened: $(foreground)"; fi

# ---- 6. Wrong PIN, then PIN override -------------------------------------------------------------
tap "Unlock with PIN"
has "Continue" exact 4 && tap "Continue"
if has "Unlock $TARGET_LABEL" exact 6; then
  pass "PIN override pad shown"
  for d in 1 3 5 7; do tap "$d"; done; tap "Confirm PIN"
  expect "Wrong PIN" contains 6 "Wrong PIN is rejected"
  shot 10-wrong-pin
  enter_pin
  sleep 5
  if foreground | grep -q "$TARGET_PKG"; then pass "Correct PIN grants a temporary unlock and opens the app"; else fail "App did not open after correct PIN: $(foreground)"; fi
else
  fail "PIN override pad shown (did not see 'Unlock $TARGET_LABEL')"
  shot 10-pin-pad-missing
  python3 "$UI" texts "$OUT/ui.xml" | head -30 | sed 's/^/    /' >> "$OUT/summary.txt"
  adb shell dumpsys window windows | grep -E "Window #|mCurrentFocus|mFocusedApp" | head -12 | sed 's/^/    /' >> "$OUT/summary.txt"
fi
shot 11-after-override

# ---- 7. Main screens -----------------------------------------------------------------------------
adb shell input keyevent KEYCODE_HOME
sleep 1
open_focuslock
tap "Today" || true
expect "Screen time today" exact 10 "Dashboard shows today's usage"
expect "Blocked" exact 3 "Dashboard marks the app as blocked"
shot 12-dashboard
tap "Stats"
expect "Screen time · last 7 days" exact 12 "Statistics screen (weekly report)"
shot 13-statistics
scroll_down; scroll_down
expect "Override history" exact 6 "Override history section"
expect "+10 min" exact 4 "Override recorded in history"
shot 13b-statistics-history
tap "Focus"
expect "Session length" exact 8 "Focus Mode screen"
shot 14-focus-mode
tap "Settings"
expect "Appearance" exact 8 "Settings screen"
shot 15-settings
tap "Dark" || true
sleep 1
tap "Today" || true
sleep 2
shot 16-dashboard-dark

# ---- 8. Crash check ------------------------------------------------------------------------------
adb logcat -d > "$OUT/logcat.txt" 2>/dev/null
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -qE "$PKG|com\.focuslock"; then
  fail "App crashed (see logcat.txt)"
  grep -A25 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60 >> "$OUT/summary.txt"
else
  pass "No crashes in logcat"
fi

log "RESULT: $PASS passed, $FAIL failed"
echo "$FAIL" > "$OUT/failures.txt"
exit 0
