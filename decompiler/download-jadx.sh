#!/usr/bin/env bash
set -euo pipefail

VERSION="1.5.7"
ARCHIVE="jadx-${VERSION}.zip"
URL="https://github.com/skylot/jadx/releases/download/v${VERSION}/${ARCHIVE}"
SHA256="1755e4242ade71a077438723689f404079592ec7764a3a0572f98fef94ebcbf3"

ROOT="$(cd "$(dirname "$0")" && pwd)"
DEST="$ROOT/jadx-${VERSION}"
TMP="$ROOT/$ARCHIVE"

command -v java >/dev/null 2>&1 || { echo "Java 11+ required" >&2; exit 2; }
command -v curl >/dev/null 2>&1 || { echo "curl required" >&2; exit 2; }
command -v unzip >/dev/null 2>&1 || { echo "unzip required" >&2; exit 2; }

if [ ! -x "$DEST/bin/jadx" ]; then
  curl -fL --retry 3 --connect-timeout 20 "$URL" -o "$TMP"
  echo "$SHA256  $TMP" | sha256sum -c -
  mkdir -p "$DEST"
  unzip -q -o "$TMP" -d "$DEST"
  rm -f "$TMP"
fi

"$DEST/bin/jadx" --version
