#!/usr/bin/env bash
set -euo pipefail

PKG="${FOCUS_PACKAGE:-com.android.purebilibili.focus}"
ACTIVITY="com.android.purebilibili.MainActivity"
DEVICE=""
WARMUP_SECONDS=8
LOOPS=20
SWIPE_DELAY_SECONDS="0.20"

usage() {
  cat <<'EOF'
Usage:
  ./scripts/mobile_perf_collect.sh [--device SERIAL] [--warmup-seconds N] [--loops N] [--swipe-delay SEC]

Notes:
  1) Script returns to launcher, opens Home, then swipes feed with fixed gestures.
  2) Output raw files are written to .local/perf/raw.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --device)
      DEVICE="${2:-}"
      shift 2
      ;;
    --warmup-seconds)
      WARMUP_SECONDS="${2:-8}"
      shift 2
      ;;
    --loops)
      LOOPS="${2:-20}"
      shift 2
      ;;
    --swipe-delay)
      SWIPE_DELAY_SECONDS="${2:-0.20}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage
      exit 1
      ;;
  esac
done

if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found in PATH" >&2
  exit 1
fi

if [[ -z "$DEVICE" ]]; then
  DEVICE="$(adb devices | awk '$2=="device"{serial=$1; count++} END{if(count==1)print serial}')"
fi

if [[ -z "$DEVICE" ]]; then
  echo "No online adb device found." >&2
  exit 1
fi

adb_cmd() {
  adb -s "$DEVICE" "$@"
}

adb_cmd shell pm path "$PKG" | grep -q '^package:' || { echo "Focus is missing" >&2; exit 1; }
TIMESTAMP="$(date '+%Y-%m-%d %H:%M:%S')"
SAFE_TIMESTAMP="$(date '+%Y%m%d-%H%M%S')"
RAW_DIR=".local/perf/raw"
mkdir -p "$RAW_DIR"

echo "[mobile-perf] package=$PKG warmup=${WARMUP_SECONDS}s loops=$LOOPS"
echo "[mobile-perf] launching app and collecting feed swipe metrics..."
adb_cmd shell input keyevent 3 >/dev/null
adb_cmd shell am start -W -n "$PKG/$ACTIVITY" | grep -q 'Status: ok'
sleep "$WARMUP_SECONDS"

SIZE_LINE="$(adb_cmd shell wm size | tr -d '\r' | tail -n1)"
SIZE="${SIZE_LINE##*: }"
WIDTH="${SIZE%x*}"
HEIGHT="${SIZE#*x}"
if [[ -z "$WIDTH" || -z "$HEIGHT" || "$WIDTH" == "$SIZE" ]]; then
  WIDTH=1080
  HEIGHT=2400
fi

# wm size 使用自然方向，平板横放时需要按当前窗口调整滑动轨迹。
rotation="$(adb_cmd shell dumpsys input | tr -d '\r' | awk '/SurfaceOrientation:/{print $2; exit}')"
if [[ "$rotation" == "1" || "$rotation" == "3" ]]; then
  read -r WIDTH HEIGHT <<< "$HEIGHT $WIDTH"
fi
X=$((WIDTH / 2))
Y_START=$((HEIGHT * 7 / 10))
Y_END=$((HEIGHT * 3 / 10))

adb_cmd shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1 || true

for ((i=0; i<LOOPS; i++)); do
  adb_cmd shell input swipe "$X" "$Y_START" "$X" "$Y_END" 220 >/dev/null
  sleep "$SWIPE_DELAY_SECONDS"
done

sleep 2

GFX_FILE="$RAW_DIR/mobile-${SAFE_TIMESTAMP}-gfxinfo.txt"
MEM_FILE="$RAW_DIR/mobile-${SAFE_TIMESTAMP}-meminfo.txt"
adb_cmd shell dumpsys gfxinfo "$PKG" > "$GFX_FILE"
adb_cmd shell dumpsys meminfo "$PKG" > "$MEM_FILE"

TOTAL_FRAMES="$(awk -F: '/Total frames rendered:/{gsub(/ /,"",$2); print $2; exit}' "$GFX_FILE")"
JANKY_COUNT="$(sed -nE 's/.*Janky frames:[[:space:]]*([0-9]+).*/\1/p' "$GFX_FILE" | head -n1)"
JANKY_PERCENT="$(sed -nE 's/.*Janky frames:[[:space:]]*[0-9]+[[:space:]]*\(([0-9.]+)%.*/\1/p' "$GFX_FILE" | head -n1)"
TOTAL_PSS_KB="$(sed -nE 's/.*TOTAL PSS:[[:space:]]*([0-9,]+).*/\1/p' "$MEM_FILE" | head -n1 | tr -d ',')"
ROOT_VISIBILITY="$(sed -nE 's/.*visibility=([0-9]+).*/\1/p' "$GFX_FILE" | head -n1)"
SAMPLE_VALID="yes"

TOTAL_FRAMES="${TOTAL_FRAMES:-N/A}"
JANKY_COUNT="${JANKY_COUNT:-N/A}"
JANKY_PERCENT="${JANKY_PERCENT:-N/A}"
TOTAL_PSS_KB="${TOTAL_PSS_KB:-N/A}"
ROOT_VISIBILITY="${ROOT_VISIBILITY:-N/A}"

if [[ "$TOTAL_FRAMES" == "0" || "$ROOT_VISIBILITY" == "8" ]]; then
  SAMPLE_VALID="no"
fi
if [[ "$TOTAL_FRAMES" == "N/A" || "$TOTAL_PSS_KB" == "N/A" || "$JANKY_PERCENT" == "N/A" ]]; then
  SAMPLE_VALID="no"
fi

echo "[mobile-perf] result: frames=$TOTAL_FRAMES jank=$JANKY_COUNT (${JANKY_PERCENT}%) pss=${TOTAL_PSS_KB}KB"
if [[ "$SAMPLE_VALID" == "no" ]]; then
  echo "[mobile-perf] warning: sample likely invalid (frames=$TOTAL_FRAMES, root_visibility=$ROOT_VISIBILITY). Keep app in foreground and screen unlocked."
fi
echo "[mobile-perf] raw: $GFX_FILE"
echo "[mobile-perf] raw: $MEM_FILE"
echo "[mobile-perf] timestamp: $TIMESTAMP"
echo "[mobile-perf] sample_valid: $SAMPLE_VALID"
[[ "$SAMPLE_VALID" == "yes" ]]
