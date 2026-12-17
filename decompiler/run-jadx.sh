#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "Usage: $0 /path/to/Opexgram.apk /path/to/output-directory" >&2
  exit 2
fi

APK="$(realpath "$1")"
OUT="$(mkdir -p "$2" && cd "$2" && pwd)"
ROOT="$(cd "$(dirname "$0")" && pwd)"
JADX="${JADX_BIN:-}"

if [ -z "$JADX" ]; then
  if command -v jadx >/dev/null 2>&1; then
    JADX="$(command -v jadx)"
  elif [ -x "$ROOT/jadx-1.5.7/bin/jadx" ]; then
    JADX="$ROOT/jadx-1.5.7/bin/jadx"
  else
    "$ROOT/download-jadx.sh"
    JADX="$ROOT/jadx-1.5.7/bin/jadx"
  fi
fi

mkdir -p "$OUT/java-source"
set +e
"$JADX" --log-level ERROR --show-bad-code --deobf -d "$OUT/java-source" "$APK" 2>&1 | tee "$OUT/jadx.log"
STATUS=${PIPESTATUS[0]}
set -e

find "$OUT/java-source" -type f -name '*.java' | wc -l > "$OUT/java-file-count.txt"
printf 'jadx_exit_code=%s\n' "$STATUS" > "$OUT/jadx-status.txt"

if [ "$STATUS" -eq 0 ]; then
  echo "JADX completed without reported decompilation errors."
elif [ "$STATUS" -eq 3 ]; then
  echo "JADX generated partial Java output with decompilation errors; details are in jadx.log." >&2
else
  echo "JADX failed before a usable complete processing stage; inspect jadx.log." >&2
fi

# Keep the process exit code in jadx-status.txt; the workflow decides whether
# partial output is usable and preserves the report as an artifact.
exit 0
