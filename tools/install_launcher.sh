#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
# 빌드한 런처(build/launcher/home.apk)를 평소 모드 ADB 로 덮어 깐다.
#
# 런처가 화면에 떠 있을 때 그냥 `adb install -r` 하면, 패키지가 잠깐 빠진 틈에 시스템이 홈을 다시 띄우려다
# "홈(이)가 중지되었습니다" 창이 뜬다. 그 창이 키 입력을 가로채서 버튼이 안 먹는 것처럼 보인다.
# 그래서 설정 화면을 앞에 세운 뒤 깔고, 끝나면 홈으로 돌아온다. 그래도 창이 남으면 알려 준다.
set -e
cd "$(dirname "$0")/.."
A=${ADB:-adb}
APK=build/launcher/home.apk
[ -f "$APK" ] || { echo "먼저 tools/build_launcher.sh 를 돌린다: $APK 없음"; exit 1; }
. tools/_device.sh
pick_device "$A" || { echo "기기가 평소 모드로 연결돼 있지 않다"; exit 2; }

$A shell 'am start -n com.android.settings/.Settings >/dev/null 2>&1; sleep 2'
$A install -r "$APK" | tail -1
$A shell 'sleep 2; am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1; sleep 3'
$A shell 'dumpsys package local.ridipaper.home | grep -m1 versionName; dumpsys window windows | grep mCurrentFocus'
if $A shell 'dumpsys window windows | grep mCurrentFocus' | grep -q "Application Error"; then
  echo "오류 창이 떠 있다. 화면의 '확인'을 누르거나: $A shell input tap 780 790"
fi
