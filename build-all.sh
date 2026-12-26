#!/usr/bin/env bash
# NAFEZ - build both: the APK and the desktop JAR, from the same version.txt
set -euo pipefail
cd "$(dirname "$0")"
bash build-apk.sh
bash build-jar.sh
