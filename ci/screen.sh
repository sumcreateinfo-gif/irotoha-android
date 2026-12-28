#!/usr/bin/env bash
# 仮の端末（Android 16）でアプリを開き、画面を写す
set -euo pipefail
mkdir -p shots
sudo chmod 666 /dev/kvm
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
IMG="system-images;android-36;google_apis;x86_64"
(yes || true) | sdkmanager --licenses >/dev/null || true
sdkmanager --install "$IMG" emulator platform-tools >/dev/null
echo no | avdmanager create avd -n t -k "$IMG" -d pixel_7 --force
emulator -avd t -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect > shots/emulator.log 2>&1 &
timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb install -r app-debug.apk
shot() { adb exec-out screencap -p > "shots/$1.png"; }
open() { adb shell am start -W -n com.irotoha.app/.MainActivity; }
adb logcat -c
open; sleep 2; shot 1_kidou
sleep 40; shot 2_hiraita
adb shell pidof com.irotoha.app
# 電波なし：同梱の案内の画面が出るか
adb shell am force-stop com.irotoha.app
adb shell cmd connectivity airplane-mode enable; sleep 5
open; sleep 12; shot 3_denpa_nashi
adb logcat -d > shots/logcat.txt
if grep -q "FATAL EXCEPTION" shots/logcat.txt; then grep -A20 "FATAL EXCEPTION" shots/logcat.txt; exit 1; fi
