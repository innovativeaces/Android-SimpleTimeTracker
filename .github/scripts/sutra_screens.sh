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

# Sutra flow: pretend the phone applies "restricted settings" so the unlock interstitial is exercised.
adb shell pm clear $PKG >/dev/null
adb shell appops set $PKG ACCESS_RESTRICTED_SETTINGS ignore || echo "appops op not available on this image"
launch
$TAP "Dashboard" exact || $TAP "Dashboard"
shot "sutra-1-consent"
$TAP "I understand and agree"
$TAP "Start" exact
shot "sutra-2-first-permission-page-restricted-interstitial"
$TAP "Allow usage access"; shot "sutra-2a-system-usage-access-page"
adb shell input keyevent KEYCODE_BACK; sleep 3
shot "sutra-2b-after-return-restricted-guide"
$TAP "Not now"
shot "sutra-3-dashboard"
$TAP "Settings" exact
shot "sutra-4-sutra-settings"
$TAP "Count notifications per app" exact
shot "sutra-5-notification-disclosure-or-interstitial"
adb logcat -d -s AndroidRuntime:E > "$OUT/logcat-errors.txt" || true
ls -l "$OUT"
