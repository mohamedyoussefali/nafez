#!/usr/bin/env bash
# NAFEZ - مقياس البحث على الكمبيوتر (من غير أندرويد)
# الاستخدام: ./test-search.sh /path/to/nafez-drugs-YYYY-MM-DD.csv [عدد الحالات] [seed]
set -euo pipefail
cd "$(dirname "$0")"
CSV="${1:-/downloads/nafez-drugs-2026-12-21.csv}"
CASES="${2:-50}"
SEED="${3:-7}"
JAVAC="${JAVAC:-javac}"; JAVA="${JAVA:-java}"
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
"$JAVAC" -encoding UTF-8 -d "$OUT" \
  src/com/nafez/app/Arabic.java src/com/nafez/app/Csv.java src/com/nafez/app/DrugIndex.java \
  test/com/nafez/app/DrugSearchTest.java
"$JAVA" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" com.nafez.app.DrugSearchTest "$CSV" "$CASES" "$SEED"
