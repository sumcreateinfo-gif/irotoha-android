#!/usr/bin/env bash
# 仮の端末（Android 16）でアプリを開き、画面を写す
set -euo pipefail
mkdir -p shots
sudo chmod 666 /dev/kvm
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
IMG="system-images;android-36;google_apis;x86_64"
(yes || true) | sdkmanager --licenses >/dev/null || true
sdkmanager --install "$IMG" emulator platform-tools >/dev/null
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_7 --force
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > shots/emulator.log 2>&1 &
EMU=$!
# 起動を待つ（最大4分）。仮の端末が落ちたら、待たずにすぐ止まる
for i in $(seq 120); do
  kill -0 $EMU 2>/dev/null || { cat shots/emulator.log; exit 1; }
  [ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
  [ "$i" = 120 ] && { tail -30 shots/emulator.log; exit 1; }
  sleep 2
done
adb install -r app-debug.apk
shot() { adb exec-out screencap -p > "shots/$1.png"; }
open() { adb shell am start -W -n com.irotoha.app/.MainActivity; }
# ネットがつながるのを待つ（最大1分）
for i in $(seq 30); do
  adb shell ping -c 1 -W 2 irotoha.com >/dev/null 2>&1 && break
  adb shell dumpsys connectivity 2>/dev/null | grep -q "VALIDATED" && break
  [ "$i" = 30 ] && { echo "仮の端末がネットにつながらない"; exit 1; }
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
# 電波なし：同梱の案内の画面が出るか
adb shell am force-stop com.irotoha.app
adb shell cmd connectivity airplane-mode enable; sleep 5
open; sleep 12; shot 3_denpa_nashi
adb logcat -d > shots/logcat.txt
if grep -q "FATAL EXCEPTION" shots/logcat.txt; then grep -A20 "FATAL EXCEPTION" shots/logcat.txt; exit 1; fi
