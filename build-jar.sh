#!/usr/bin/env bash
# NAFEZ - build the universal desktop JAR.
# The JAR carries the JavaFX libraries for Windows, Linux, macOS (Intel and Apple
# silicon) and picks the right ones when it starts, so one file runs on all of them.
set -euo pipefail
cd "$(dirname "$0")"
ROOT="$(pwd)"
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
say() { printf '%s\n' "$*"; }

CODE=$(head -1 version.txt | tr -d '[:space:]')
VER=$(sed -n 2p version.txt | tr -d '[:space:]')
[ -n "$CODE" ] && [ -n "$VER" ] || die "version.txt must hold two lines: version code, then version name"
say "NAFEZ $VER ($CODE)"

JC=""
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then JC="$JAVA_HOME/bin/javac"; fi
if [ -z "$JC" ]; then for c in tools/jdk-*/bin/javac tools/jdk/bin/javac; do [ -x "$c" ] && JC="$c" && break; done; fi
if [ -z "$JC" ]; then JC=$(command -v javac || true); fi
[ -n "$JC" ] || die "no javac found: install JDK 17, or put a JDK in tools/"
JARBIN=$(command -v jar || true); [ -n "$JARBIN" ] || JARBIN="$(cd "$(dirname "$JC")/.." && pwd)/bin/jar"

LIB="${JFX_LIB:-$ROOT/tools/javafx/lib}"
NAT="${JFX_NAT:-$ROOT/tools/javafx/natives}"
[ -f "$LIB/javafx.web.jar" ] || die "JavaFX class files not found in $LIB"
[ -d "$NAT" ] || die "JavaFX native files not found in $NAT"
for p in win-x64 linux-x64 mac-x64 mac-aarch64; do
  [ -d "$NAT/$p" ] || say "warning: no native files for $p, that system will not run this JAR"
done
say "javafx:  $LIB"
say "natives: $NAT"

W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/cls/nafez"
cd "$W/cls"
for j in javafx.base javafx.graphics javafx.controls javafx.web javafx.media javafx.fxml; do "$JARBIN" xf "$LIB/$j.jar"; done
find . -name module-info.class -delete
cat > nafez/BuildInfo.java <<JAVA
package nafez;
public class BuildInfo { public static final int CODE = $CODE; public static final String NAME = "$VER"; }
JAVA
say "compile"
"$JC" -encoding UTF-8 -nowarn -cp "$LIB/javafx.base.jar:$LIB/javafx.graphics.jar:$LIB/javafx.controls.jar:$LIB/javafx.web.jar" \
  -d "$W/cls" nafez/BuildInfo.java "$ROOT/desktop/src/nafez/Desktop.java" "$ROOT/desktop/src/nafez/Launcher.java" "$ROOT/shared/NafezIndex.java"
rm -f nafez/BuildInfo.java
mkdir -p assets/fonts
cp "$ROOT"/assets/support.json assets/
cp "$ROOT"/assets/*.json assets/
cp "$ROOT/assets/fonts/Almarai-ExtraBold.ttf" assets/fonts/
printf 'Main-Class: nafez.Launcher\n' > "$W/manifest.txt"
mkdir -p "$ROOT/dist"
rm -f "$ROOT"/dist/*.jar
cd "$ROOT"
say "pack"
"$JARBIN" cfm "$ROOT/dist/nafez-universal-$VER.jar" "$W/manifest.txt" -C "$W/cls" . -C "$(dirname "$NAT")" "$(basename "$NAT")"
say ""
say "built:   dist/nafez-universal-$VER.jar  ($(wc -c < "dist/nafez-universal-$VER.jar") bytes)"
say "sha256:  $( (command -v sha256sum >/dev/null && sha256sum "dist/nafez-universal-$VER.jar") || shasum -a 256 "dist/nafez-universal-$VER.jar" | awk '{print $1}')"
say "run:     java -jar dist/nafez-universal-$VER.jar"
