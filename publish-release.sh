#!/usr/bin/env bash
# NAFEZ - prepare a GitHub release from a finished, signed APK.
#
# This runs on the build machine, next to the build. It never runs in CI:
# there is no GitHub Actions workflow in this repository and there must not be
# one. GitHub only ever receives finished files.
#
#   ./publish-release.sh dist/nafez-0.11.73.apk [drugs-YYYY-MM-DD.csv.gz] [index-vN.bin]
#
# It writes update.json from the files themselves (size + sha256), then prints
# the one command that publishes the release. Add --push to run it.
set -euo pipefail
cd "$(dirname "$0")"

PUSH=0
ARGS=()
for a in "$@"; do
  if [ "$a" = "--push" ]; then PUSH=1; else ARGS+=("$a"); fi
done
APK="${ARGS[0]:-}"
DRUGS="${ARGS[1]:-}"
INDEX="${ARGS[2]:-}"

die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
[ -n "$APK" ] && [ -f "$APK" ] || die "usage: ./publish-release.sh dist/nafez-<ver>.apk [drugs-<date>.csv.gz] [index-vN.bin]"
[ -f version.txt ] || die "version.txt is missing"

CODE=$(sed -n 1p version.txt | tr -d '[:space:]')
VER=$(sed -n 2p version.txt | tr -d '[:space:]')
[ -n "$CODE" ] && [ -n "$VER" ] || die "version.txt must hold two lines: version code, then version name"

# The APK must be the build of exactly this version. This is what stops a
# published update.json describing one file while pointing at another.
case "$APK" in
  *"/nafez-$VER.apk") ;;
  *) die "the APK is $APK but version.txt says $VER" ;;
esac

# The APK must be signed. An unsigned APK publishes as a broken update.
SIGNER=$(command -v apksigner || true)
if [ -z "$SIGNER" ]; then
  for c in tools/android-sdk/build-tools/*/apksigner "${ANDROID_HOME:-/nonexistent}"/build-tools/*/apksigner; do
    [ -x "$c" ] && SIGNER="$c" && break
  done
fi
if [ -n "$SIGNER" ]; then
  "$SIGNER" verify "$APK" >/dev/null 2>&1 || die "the APK is not signed (apksigner verify failed)"
  printf 'signature: %s\n' "$("$SIGNER" verify --print-certs "$APK" | grep -m1 'SHA-256 digest' || true)"
else
  printf 'WARNING: apksigner not found, could not verify the APK is signed\n' >&2
fi

# The drug database must carry its date in the name: it is never replaced in
# place, that is exactly what broke the pharmacy download on 26 Dec.
if [ -n "$DRUGS" ]; then
  [ -f "$DRUGS" ] || die "no such file: $DRUGS"
  case "$(basename "$DRUGS")" in
    drugs-[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9].csv.gz) ;;
    *) die "the drug file must be named drugs-YYYY-MM-DD.csv.gz, got $(basename "$DRUGS")" ;;
  esac
fi

size_of() { wc -c < "$1" | tr -d ' '; }
sha_of() {
  if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | awk '{print $1}'
  else shasum -a 256 "$1" | awk '{print $1}'; fi
}

APK_SIZE=$(size_of "$APK")
APK_SHA=$(sha_of "$APK")

json_opt=""
if [ -n "$DRUGS" ]; then
  D_NAME=$(basename "$DRUGS"); D_SIZE=$(size_of "$DRUGS"); D_SHA=$(sha_of "$DRUGS")
  D_DATE=$(printf '%s' "$D_NAME" | sed 's/^drugs-//; s/\.csv\.gz$//')
  json_opt="$json_opt,
  \"drugs\": {\"name\": \"$D_NAME\", \"size\": $D_SIZE, \"sha256\": \"$D_SHA\", \"date\": \"$D_DATE\"}"
fi
if [ -n "$INDEX" ]; then
  [ -f "$INDEX" ] || die "no such file: $INDEX"
  I_NAME=$(basename "$INDEX"); I_SIZE=$(size_of "$INDEX"); I_SHA=$(sha_of "$INDEX")
  json_opt="$json_opt,
  \"index\": {\"name\": \"$I_NAME\", \"size\": $I_SIZE, \"sha256\": \"$I_SHA\"}"
fi

MIN=$(sed -n 3p version.txt 2>/dev/null | tr -d '[:space:]')
[ -n "$MIN" ] || MIN=12

cat > update.json <<JEOF
{
  "versionCode": $CODE,
  "versionName": "$VER",
  "minSupported": $MIN,
  "generatedAt": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "apk": {"name": "$(basename "$APK")", "size": $APK_SIZE, "sha256": "$APK_SHA"}$json_opt
}
JEOF

printf 'update.json written:\n'
cat update.json
printf '\n'

ASSETS=("$APK" update.json)
[ -n "$DRUGS" ] && ASSETS+=("$DRUGS")
[ -n "$INDEX" ] && ASSETS+=("$INDEX")

CMD="gh release create \"v$VER\" ${ASSETS[*]} --title \"$VER\" --notes-file CHANGES-$VER.md"
printf 'publish with:\n  %s\n' "$CMD"
if [ "$PUSH" = "1" ]; then
  command -v gh >/dev/null 2>&1 || die "gh is not installed on this machine"
  [ -f "CHANGES-$VER.md" ] || die "CHANGES-$VER.md is missing (the release notes)"
  eval "$CMD"
fi
