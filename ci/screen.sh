#!/usr/bin/env bash
# 仮の端末でアプリを開き、画面を写す（描画は lavapipe。swiftshader_indirect は仮の端末のほうが落ちる・2026-12-28）。使い方：ci/screen.sh <API の番号。36＝Android 16> <描画の方式> <CPU の数>
set -euo pipefail
mkdir -p shots
sudo chmod 666 /dev/kvm
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
IMG="system-images;android-${1:-36};google_apis;x86_64"
(yes || true) | sdkmanager --licenses >/dev/null || true
sdkmanager --install "$IMG" emulator platform-tools >/dev/null
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_7 --force
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu "${2:-lavapipe}" -memory 4096 -cores "${3:-2}" > shots/emulator.log 2>&1 &
EMU=$!
# 起動を待つ（最大4分）。仮の端末が落ちたら、待たずにすぐ止まる
for i in $(seq 120); do
  kill -0 $EMU 2>/dev/null || { cat shots/emulator.log; exit 1; }
  [ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
  [ "$i" = 120 ] && { tail -30 shots/emulator.log; exit 1; }
  sleep 2
done
# 端末の記録を、切れてもつなぎ直して最後まで残す
( while kill -0 $EMU 2>/dev/null; do adb wait-for-device logcat >> shots/all.txt 2>/dev/null || true; echo "=== 記録が切れた $(date -u +%T) ===" >> shots/all.txt; sleep 1; done ) &
owari() {
  # 終わったばかりのプログラムも「ある」と数えられるので、ps の様子で見る
  if ps -o stat= -p $EMU | grep -qv Z; then echo "仮の端末は動いている"; else rc=0; wait $EMU || rc=$?; echo "仮の端末が落ちた（終わりの番号 $rc）"; sudo dmesg | tail -5; fi
}
trap owari EXIT
BAD=""
adb install -r app-debug.apk
shot() { adb exec-out screencap -p > "shots/$1.png"; }
open() { adb shell am start -W -n com.irotoha.app/.MainActivity; }
# ネットが落ち着くのを待つ（最大2分）。起動のすぐあとは Wi-Fi がつながり直すので、続けて5回つながっているまで見る
ok=0
for i in $(seq 60); do
  if adb shell dumpsys connectivity 2>/dev/null | grep -qE "Active default network: [0-9]+"; then ok=$((ok+1)); else ok=0; fi
  [ "$ok" = 5 ] && break
  [ "$i" = 60 ] && { echo "仮の端末がネットにつながらない"; exit 1; }
  sleep 2
done
sleep 5
adb logcat -c
open; sleep 2; shot 1_kidou
sleep 40; shot 2_hiraita
adb shell pidof com.irotoha.app
adb logcat -d > shots/logcat_net.txt
if grep -q "https://localhost/index.html" shots/logcat_net.txt; then
  echo "サイトではなく、電波なしの案内が出た"; grep -E "Capacitor|chromium" shots/logcat_net.txt | tail -40; exit 1
fi
# 橋の試験（ウィジェットの文・写真・お知らせの予約・行き先）。ここで入れた「今日の色」を、次の電波なしの札で使う
adb install -r app-debug-androidTest.apk
adb shell pm grant com.irotoha.app android.permission.POST_NOTIFICATIONS
adb shell am instrument -w com.irotoha.app.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee shots/test.txt || true
grep -q "^OK (" shots/test.txt || { BAD="$BAD 橋の試験"; timeout 60 adb wait-for-device; }
# 電波なし：同梱の画面に「今日の色」が出るか。電波が戻ったら、押さなくてもサイトがひらくか
adb shell am force-stop com.irotoha.app
adb shell cmd connectivity airplane-mode enable; sleep 5
adb logcat -c
open; sleep 6; shot 3_denpa_nashi
adb logcat -d | grep -q "https://localhost/index.html" || { echo "電波なしの画面が出ていない"; exit 1; }
adb shell cmd connectivity airplane-mode disable; sleep 45; shot 4_modotta
# アイコン長押しの行き先・戻る操作（アプリは落ちずに後ろへ下がる）
adb shell am start -W -a android.intent.action.VIEW -d irotoha://today com.irotoha.app; sleep 5; shot 5_today
adb shell input keyevent BACK; sleep 3; shot 6_modoru
adb shell pidof com.irotoha.app
# ウィジェットの見た目：選ぶ画面には出せないので、置き場の登録だけを見る
adb shell dumpsys appwidget > shots/widget.txt; adb shell dumpsys shortcut > shots/shortcut.txt
grep -E "com\.irotoha\.app.*TodayWidget" shots/widget.txt || BAD="$BAD ウィジェットの登録"
for k in today iro; do grep -E "id=$k[,}]" shots/shortcut.txt || BAD="$BAD 長押しの$k"; done
adb logcat -d > shots/logcat.txt
if grep -q "FATAL EXCEPTION" shots/logcat.txt; then grep -A20 "FATAL EXCEPTION" shots/logcat.txt; exit 1; fi
# ストアに出す形と同じ縮め方のもの：落ちずにひらくか
adb uninstall com.irotoha.app.test >/dev/null; adb uninstall com.irotoha.app >/dev/null
adb install app-tameshi.apk; adb logcat -c
open; sleep 40; shot 7_chijimeta
adb shell pidof com.irotoha.app
if adb logcat -d | grep -A20 "FATAL EXCEPTION"; then exit 1; fi
[ -z "$BAD" ] || { echo "通らなかったもの：$BAD"; exit 1; }
