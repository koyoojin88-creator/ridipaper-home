#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
# launcher/ 를 Gradle 없이 빌드해 build/launcher/home.apk 를 만든다.
# 쓰는 것: Android Studio 내장 JDK, SDK build-tools 36.0.0, platforms/android-36 의 android.jar(컴파일용), d8 --min-api 19.
# 서명은 build/launcher/debug.keystore(없으면 만든다). 기기 4.4 는 v1(JAR) 서명이 필요하다.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
JAVAC="$JAVA_HOME/bin/javac"
KEYTOOL="$JAVA_HOME/bin/keytool"
OUT="$ROOT/build/launcher"
rm -rf "$OUT/classes" "$OUT/dex" "$OUT"/*.apk
mkdir -p "$OUT/classes" "$OUT/dex"

"$BT/aapt2" link --manifest "$ROOT/launcher/AndroidManifest.xml" -I "$JAR" \
  -A "$ROOT/launcher/assets" --min-sdk-version 19 --target-sdk-version 19 -o "$OUT/base.apk"

find "$ROOT/launcher/src" -name '*.java' > "$OUT/sources.txt"
# 컴파일이 실패하면 멈춘다. 그러지 않으면 클래스가 빠진 APK 가 나온다.
set +e
jout=$("$JAVAC" --release 8 -nowarn -encoding UTF-8 -classpath "$JAR" -d "$OUT/classes" @"$OUT/sources.txt" 2>&1); jrc=$?
set -e
echo "$jout" | grep -v -E 'source value 8 is obsolete|target value 8 is obsolete|To suppress warnings|^warning: \[options\]|^[0-9]+ warnings?$' || true
(( jrc == 0 )) || { echo "javac 실패(종료 $jrc). APK 를 만들지 않는다."; exit 1; }
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --min-api 19 --release --lib "$JAR" --output "$OUT/dex" @"$OUT/classes.txt"

cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [[ ! -f "$OUT/debug.keystore" ]]; then
  "$KEYTOOL" -genkeypair -keystore "$OUT/debug.keystore" -storepass android -keypass android \
    -alias home -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=ridipaper home" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$OUT/debug.keystore" --ks-pass pass:android --key-pass pass:android \
  --v1-signing-enabled true --v2-signing-enabled false --min-sdk-version 19 \
  --out "$OUT/home.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --min-sdk-version 19 "$OUT/home.apk" && ls -la "$OUT/home.apk"
