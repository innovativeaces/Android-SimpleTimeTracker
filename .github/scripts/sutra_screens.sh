#!/usr/bin/env bash
# Screenshots of the installed Sutra debug build, taken with adb only (no test code in the app).
# Never fails the job because a tap target is missing: a missing screen shows up as a missing/blank image.
OUT=${1:-screens}
PKG=in.itechfixr.sutra.debug
mkdir -p "$OUT"
TAP="python3 .github/scripts/ui_tap.py"
shot() { sleep 2; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
launch() {
  adb shell am force-stop $PKG; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 6
  # First run shows the welcome pages: skip them (no-op once done).
  $TAP "Skip" exact >/dev/null && sleep 3
}

adb shell settings put global window_animation_scale 0
for mode in light dark; do
  adb shell cmd uimode night $([ $mode = dark ] && echo yes || echo no)
  for size in wide narrow; do
    if [ $size = narrow ]; then adb shell wm size 720x1560; adb shell wm density 320; else adb shell wm size 1080x2400; adb shell wm density 420; fi
    launch
    shot "tabs-$mode-$size-1-timers"
    $TAP "Records" exact && shot "tabs-$mode-$size-2-records"
    $TAP "Stats" exact && shot "tabs-$mode-$size-3-stats"
    $TAP "Settings" exact && shot "tabs-$mode-$size-4-settings"
    $TAP "Timers" exact && shot "tabs-$mode-$size-5-timers-again"
  done
done
adb shell wm size 1080x2400; adb shell wm density 420; adb shell cmd uimode night no

# The consent page is long: scroll to the bottom so the checkbox and Start button are on screen before tapping them.
scroll_bottom() { for i in 1 2 3 4 5; do adb shell input swipe 540 1800 540 300 250; done; sleep 1; }

# Normal runtime permissions are granted up front in the screenshot job, so the chain starts at the Settings pages.
grant_runtime() {
  for perm in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACTIVITY_RECOGNITION POST_NOTIFICATIONS; do
    adb shell pm grant $PKG android.permission.$perm >/dev/null 2>&1 || true
  done
}

# Sutra flow 1: consent with every feature ON, then the automatic chain with Android "restricted settings" applied,
# so the usage-access page and the App Info unlock guide open on their own (no page of ours in between).
adb shell pm clear $PKG >/dev/null
adb shell appops set $PKG ACCESS_RESTRICTED_SETTINGS ignore || echo "appops op not available on this image"
launch
shot "sutra-1-consent-all-on"
scroll_bottom; shot "sutra-1b-consent-toggles-and-start"
$TAP "I understand and agree"
$TAP "Start" exact
grant_runtime
shot "sutra-2-chain-setup-progress"
sleep 3; shot "sutra-2a-system-page-opened-by-chain"
for n in 1 2 3 4; do adb shell input keyevent KEYCODE_BACK; sleep 4; shot "sutra-2b-chain-after-back-$n"; done
shot "sutra-2c-activity-picker"
$TAP "Keep these"; sleep 2
shot "sutra-3-today-after-chain"

# Sutra flow 2 (light and dark): every grant already present, so there is no setup page at all, then every main screen.
for mode in light dark; do
  adb shell cmd uimode night $([ $mode = dark ] && echo yes || echo no)
  adb shell pm clear $PKG >/dev/null
  adb shell appops set $PKG GET_USAGE_STATS allow
  grant_runtime
  adb shell cmd notification allow_listener $PKG/com.example.util.simpletimetracker.feature_phone_insights.collector.InsightsNotificationListener >/dev/null 2>&1 || true
  adb shell dumpsys deviceidle whitelist +$PKG >/dev/null 2>&1 || true
  # Some real app use for the timeline.
  adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 4
  adb shell input keyevent KEYCODE_HOME; sleep 2
  adb shell am force-stop $PKG; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 6
  shot "setup-$mode-1-welcome"
  $TAP "Next" exact; shot "setup-$mode-2-welcome-2"
  $TAP "Skip" exact || $TAP "go" ; sleep 2
  shot "setup-$mode-3-consent-all-on"
  scroll_bottom; shot "setup-$mode-3b-consent-bottom"
  $TAP "I understand and agree"; $TAP "Start" exact
  sleep 5; shot "setup-$mode-4-activity-picker"
  adb shell input swipe 540 1700 540 700 300; sleep 1; shot "setup-$mode-4b-activity-picker-scrolled"
  $TAP "Keep these"
  sleep 3
  shot "main-$mode-1-today"
  adb shell input swipe 540 1500 540 500 400; sleep 1; shot "main-$mode-1b-today-scrolled"
  adb shell input swipe 540 500 540 1500 400; sleep 1
  # Off-phone recording: quick switch card, fill-gap sheet, typed activity saved with Enter (66).
  $TAP "Lab / Practice" exact; sleep 2; shot "main-$mode-1c-now-doing-started"
  adb shell input swipe 540 1600 540 300 300; sleep 1
  $TAP "What were you doing"; sleep 2; shot "main-$mode-1d-fill-gap-sheet"
  $TAP "Type what you did"; adb shell input text "Bank%svisit"; shot "main-$mode-1e-fill-gap-typed-text"
  adb shell input keyevent 66; sleep 3; shot "main-$mode-1f-after-typed-save"
  $TAP "Preview and share report"
  sleep 3; shot "main-$mode-2-report-preview"
  adb shell input swipe 540 1700 540 500 400; sleep 1; shot "main-$mode-3-preview-pages"
  adb shell input swipe 540 1700 540 300 400; adb shell input swipe 540 1700 540 300 400; sleep 1; shot "main-$mode-4-preview-hide-choices"
  $TAP "Share on WhatsApp"; sleep 3; shot "main-$mode-5-share-step"
  # The share sheet or WhatsApp is now in front: start Sutra again (it lands on Today) instead of guessing how many Backs.
  adb shell am force-stop $PKG; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 6
  $TAP "Report" exact; shot "main-$mode-6-report-today"
  $TAP "Yesterday" exact; shot "main-$mode-6b-report-yesterday"
  $TAP "Weekly" exact; shot "main-$mode-6c-report-weekly"
  adb shell input swipe 540 1500 540 400 400; sleep 1; shot "main-$mode-6c2-report-weekly-heatmap"
  $TAP "Share report"; sleep 4; shot "main-$mode-6d-weekly-preview"
  adb shell input swipe 540 1700 540 500 400; sleep 1; shot "main-$mode-6e-weekly-preview-pages"
  adb shell am force-stop $PKG; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 6
  $TAP "Settings" exact; shot "main-$mode-7-settings"
  $TAP "Timers" exact; shot "main-$mode-8-timers"
  # The Timers screen has its own Settings tab (after the cut-down): open it and expand each section.
  $TAP "Settings" exact; shot "main-$mode-9-timers-settings"
  $TAP "Notification settings"; shot "main-$mode-9b-timers-settings-notifications"
  adb shell input swipe 540 1700 540 500 400; $TAP "Display settings"; shot "main-$mode-9c-timers-settings-display"
  adb shell input swipe 540 1700 540 300 400; $TAP "Additional settings"; shot "main-$mode-9d-timers-settings-additional"
  adb shell input swipe 540 1700 540 300 400; sleep 1; shot "main-$mode-9e-timers-settings-more"
  $TAP "Records" exact; shot "main-$mode-9f-timers-records"
done
adb shell cmd uimode night no
adb logcat -d -s AndroidRuntime:E > "$OUT/logcat-errors.txt" || true
ls -l "$OUT"
