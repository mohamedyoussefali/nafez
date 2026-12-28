#!/usr/bin/env bash
# NAFEZ - build the Android APK (Linux / macOS)
# tools used: JDK 17, Android build-tools (aapt2, d8, zipalign, apksigner)
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
say() { printf '%s\n' "$*"; }

[ -f version.txt ] || die "version.txt is missing"
CODE=$(head -1 version.txt | tr -d '[:space:]')
VER=$(sed -n 2p version.txt | tr -d '[:space:]')
[ -n "$CODE" ] && [ -n "$VER" ] || die "version.txt must hold two lines: version code, then version name"
say "NAFEZ $VER ($CODE)"

# ---- Java 17: JAVA_HOME, then a JDK inside tools/, then PATH
JC=""
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then JC="$JAVA_HOME/bin/javac"; fi
if [ -z "$JC" ]; then for c in tools/jdk-*/bin/javac tools/jdk/bin/javac; do [ -x "$c" ] && JC="$c" && break; done; fi
if [ -z "$JC" ]; then JC=$(command -v javac || true); fi
[ -n "$JC" ] || die "no javac found: install JDK 17, or put a JDK in tools/"
JDIR=$(cd "$(dirname "$JC")/.." && pwd)
JAR=$(command -v jar || true); [ -n "$JAR" ] || JAR="$JDIR/bin/jar"
JAVABIN="$JDIR/bin/java"
say "java:    $JDIR"

# ---- Android SDK: tools/android-sdk, then ANDROID_HOME, then the usual spots
SDK=""
for c in "${NAFEZ_ANDROID_SDK:-}" "$ROOT/tools/android-sdk" "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/android-sdk" "$HOME/Android/Sdk"; do
  [ -n "$c" ] && [ -d "$c/build-tools" ] && SDK="$c" && break
done
[ -n "$SDK" ] || die "no Android SDK found: put one in tools/android-sdk, or set ANDROID_HOME"
say "sdk:     $SDK"

pick() { ls -1 "$1" 2>/dev/null | sort -V | tail -1; }
BTV=$(pick "$SDK/build-tools"); [ -n "$BTV" ] || die "no build-tools inside $SDK"
BT="$SDK/build-tools/$BTV"
PLV=$(pick "$SDK/platforms"); [ -n "$PLV" ] || die "no platforms inside $SDK"
AJ="$SDK/platforms/$PLV/android.jar"; [ -f "$AJ" ] || die "missing $AJ"

exe() { for f in "$1" "$1.exe" "$1.bat"; do [ -e "$f" ] && { printf '%s' "$f"; return; }; done; printf '%s' "$1"; }
AAPT2=$(exe "$BT/aapt2"); D8=$(exe "$BT/d8"); ZALIGN=$(exe "$BT/zipalign"); SIGN=$(exe "$BT/apksigner")
say "tools:   build-tools $BTV, platform $PLV"

# ---- signing key
KS="${NAFEZ_KS:-$ROOT/key/nafez-trial.jks}"
[ -f "$KS" ] || die "signing key not found at $KS"
PW="${NAFEZ_KS_PASS:-}"
if [ -z "$PW" ] && [ -f "$ROOT/key/keystore-password.txt" ]; then PW=$(head -1 "$ROOT/key/keystore-password.txt" | tr -d '\r\n'); fi
if [ -z "$PW" ]; then printf 'keystore password: '; read -rs PW; printf '\n'; fi
[ -n "$PW" ] || die "no keystore password"

W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/cls" "$W/dex" "$W/gen"
cp src/com/nafez/app/*.java "$W/"
cp AndroidManifest.xml "$W/AndroidManifest.xml"
sed -i.bak "s/android:versionCode=\"[0-9]*\"/android:versionCode=\"$CODE\"/; s/android:versionName=\"[^\"]*\"/android:versionName=\"$VER\"/" "$W/AndroidManifest.xml"
rm -f "$W/AndroidManifest.xml.bak"

# الفهرس الثنائي لازم يكون موجود وحديث قبل أي بناء — ده اللي كان ناقص وخلّى
# الشاشة الرئيسية تقول «تعذّر التحميل» وهي شايلة الـTSV بس.
if [ ! -f assets/nafez-index.bin ] || [ assets/nafez-index.tsv -nt assets/nafez-index.bin ]; then
  say "0/5 index (nafez-index.bin من الـTSV)"
  bash "$ROOT/make-index.sh" || die "بناء الفهرس فشل"
fi

say "1/5 resources (shrink + compile)"
python3 "$ROOT/shrink-res.py" res "$W/res-shrunk"
"$AAPT2" compile --dir "$W/res-shrunk" -o "$W/res.zip"
RESARGS=(-R "$W/res.zip")
EXTRAPKGS=""
if [ -d "$ROOT/tools/mlkit-res" ]; then
  i=0
  for d in "$ROOT"/tools/mlkit-res/*/; do
    [ -d "$d" ] || continue
    "$AAPT2" compile --dir "$d" -o "$W/resx$i.zip" || die "mlkit res compile failed: $d"
    RESARGS+=(-R "$W/resx$i.zip")
    i=$((i+1))
  done
fi
# مكتبات ML Kit بتستخدم R بتاعها، فلازم نولّد R لكل باكدج فيه موارد
if [ -f "$ROOT/tools/mlkit-res/packages.txt" ]; then
  EXTRAPKGS=$(paste -sd: "$ROOT/tools/mlkit-res/packages.txt")
fi
LINKEXTRA=""
[ -n "$EXTRAPKGS" ] && LINKEXTRA="--extra-packages $EXTRAPKGS"
"$AAPT2" link -o "$W/base.apk" -I "$AJ" --manifest "$W/AndroidManifest.xml" -A assets \
  --min-sdk-version 24 --target-sdk-version 34 "${RESARGS[@]}" --auto-add-overlay $LINKEXTRA --java "$W/gen"

LIBDIR="${NAFEZ_LIB:-$ROOT/tools/libs}"
[ -d "$LIBDIR" ] || die "missing third-party libs folder: $LIBDIR (tesseract4android classes.jar, zxing core.jar)"

say "2/5 java"
CP="$AJ"; for j in "$LIBDIR"/*.jar; do CP="$CP:$j"; done
if ! "$JC" -encoding UTF-8 -nowarn -source 8 -target 8 -bootclasspath "$AJ" -cp "$CP" -d "$W/cls" \
  "$W"/*.java $(find "$W/gen" -name '*.java') > "$W/javac.log" 2>&1; then
  grep -v '^Note:' "$W/javac.log" || true
  die "javac failed, the APK was not built"
fi
grep -v '^Note:' "$W/javac.log" || true

say "3/5 dex (R8: minify + shrink + optimize)"
(cd "$W/cls" && "$JAR" cf "$W/classes.jar" .)
[ -f "$ROOT/proguard-rules.pro" ] || die "proguard-rules.pro is missing"
"$JDIR/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 \
  --release --min-api 24 --lib "$AJ" --output "$W/dex" \
  --pg-conf "$ROOT/proguard-rules.pro" --pg-conf "$ROOT/tools/mlkit-proguard.pro" \
  --pg-map-output "$W/mapping.txt" "$W/classes.jar" "$LIBDIR"/*.jar
(cd "$W/dex" && "$JAR" ufM "$W/base.apk" classes.dex)

# مكتبات Tesseract الأصلية: arm64-v8a وarmeabi-v7a بس (x86 للإيموليتور مش محتاجينه)
JNI="${NAFEZ_JNI:-$ROOT/tools/jni}"
if [ -d "$JNI" ]; then
  for abi in arm64-v8a armeabi-v7a; do
    [ -d "$JNI/$abi" ] || continue
    mkdir -p "$W/lib/$abi"
    cp "$JNI/$abi"/*.so "$W/lib/$abi/"
    (cd "$W" && "$JAR" ufM base.apk lib/$abi/*.so)
  done
fi

say "3b/5 check: كل كلاس في المانيفست موجود في الـdex"
MISSING=""
unzip -p "$W/base.apk" classes.dex > "$W/dexcheck.bin"
for name in $(grep -o 'android:name="\.[A-Za-z0-9_]*"' "$W/AndroidManifest.xml" | sed 's/.*="\.//; s/"//'); do
  if ! grep -a -q "com/nafez/app/$name;" "$W/dexcheck.bin"; then
    MISSING="$MISSING $name"
  fi
done
[ -z "$MISSING" ] || die "R8 شال كلاسات المانيفست دي: $MISSING"
say "manifest classes: ok"

say "3c/5 check: الأصول والمكتبات اللي الصيدلية والكاميرا محتاجينها"
unzip -l "$W/base.apk" > "$W/list.txt"
for need in assets/drugs.csv.gz assets/tessdata/ara.traineddata assets/tessdata/eng.traineddata \
            assets/nafez-index.bin assets/nafez-index.tsv assets/sections.json assets/sources.json \
            assets/feed.json assets/mlkit-google-ocr-models/gocr/gocr_models/line_recognition_legacy_mobile/tflite_langid.tflite \
            lib/arm64-v8a/libtesseract.so lib/armeabi-v7a/libtesseract.so \
            lib/arm64-v8a/libmlkit_google_ocr_pipeline.so lib/armeabi-v7a/libmlkit_google_ocr_pipeline.so; do
  grep -q " $need\$" "$W/list.txt" || die "ناقص في الـAPK: $need"
done
grep -q 'android.permission.CAMERA' "$W/AndroidManifest.xml" || die "إذن الكاميرا مش في المانيفست"
say "assets/libs: ok"

say "4/5 align"
"$ZALIGN" -f -p 4 "$W/base.apk" "$W/aligned.apk"

say "5/5 sign"
mkdir -p dist
rm -f dist/*.apk dist/*.idsig
printf '%s\n%s\n' "$PW" "$PW" | "$SIGN" sign --ks "$KS" --ks-pass stdin --key-pass stdin \
  --out "dist/nafez-$VER.apk" "$W/aligned.apk"

say ""
say "built:   dist/nafez-$VER.apk  ($(wc -c < "dist/nafez-$VER.apk") bytes)"
say "sha256:  $( (command -v sha256sum >/dev/null && sha256sum "dist/nafez-$VER.apk") || shasum -a 256 "dist/nafez-$VER.apk" | awk '{print $1}')"
