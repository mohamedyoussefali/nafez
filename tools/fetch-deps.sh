#!/usr/bin/env bash
# بينزّل المكتبات الخارجية اللي البناء محتاجها (مش بتتحفظ في المستودع).
#   tools/libs/tess4android-classes.jar  Tesseract4Android 4.7.0 (Apache-2.0)
#   tools/libs/zxing-core.jar            ZXing core 3.5.3 (Apache-2.0)
#   tools/jni/<abi>/*.so                 مكتبات Tesseract الأصلية (arm64-v8a, armeabi-v7a)
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p libs jni
TESS_URL="https://jitpack.io/com/github/adaptech-cz/Tesseract4Android/tesseract4android/4.7.0/tesseract4android-4.7.0.aar"
ZX_URL="https://repo1.maven.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar"
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
if [ ! -f libs/tess4android-classes.jar ] || [ ! -d jni/arm64-v8a ]; then
  echo "downloading Tesseract4Android 4.7.0 ..."
  curl -sSL -o "$TMP/tess.aar" "$TESS_URL"
  (cd "$TMP" && unzip -q tess.aar classes.jar 'jni/*')
  cp "$TMP/classes.jar" libs/tess4android-classes.jar
  for abi in arm64-v8a armeabi-v7a; do mkdir -p "jni/$abi"; cp "$TMP/jni/$abi"/*.so "jni/$abi/"; done
fi
if [ ! -f libs/zxing-core.jar ]; then
  echo "downloading ZXing core 3.5.3 ..."
  curl -sSL -o libs/zxing-core.jar "$ZX_URL"
fi
echo "deps ready: $(ls libs) | $(ls jni)"
