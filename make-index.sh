#!/usr/bin/env bash
# يبني assets/nafez-index.bin من assets/nafez-index.tsv (أداة سطح مكتب، مش كود أندرويد)
set -euo pipefail
cd "$(dirname "$0")"
JC=""
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then JC="$JAVA_HOME/bin/javac"; fi
if [ -z "$JC" ]; then for c in tools/jdk-*/bin/javac tools/jdk/bin/javac; do [ -x "$c" ] && JC="$c" && break; done; fi
if [ -z "$JC" ]; then JC=$(command -v javac || true); fi
[ -n "$JC" ] || { echo "no javac found" >&2; exit 1; }
JAVA="$(cd "$(dirname "$JC")" && pwd)/java"
OUT=build/index-classes
rm -rf "$OUT"; mkdir -p "$OUT"
"$JC" -encoding UTF-8 -nowarn -d "$OUT" src/com/nafez/app/BinIndex.java src/com/nafez/app/NafezIndex.java src/com/nafez/app/MakeBin.java
"$JAVA" -cp "$OUT" nafez.MakeBin assets/nafez-index.tsv assets/nafez-index.bin
ls -l assets/nafez-index.bin
