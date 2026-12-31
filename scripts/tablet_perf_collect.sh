#!/usr/bin/env bash
set -euo pipefail

PKG="${FOCUS_PACKAGE:-com.android.purebilibili.focus}"
ACTIVITY="com.android.purebilibili.MainActivity"
DEVICE=""
WARMUP_SECONDS=8
LOOPS=16
SWIPE_DELAY_SECONDS="0.18"

usage() {
  cat <<'EOF'
Usage:
  ./scripts/tablet_perf_collect.sh [--device SERIAL] [--warmup-seconds N] [--loops N] [--swipe-delay SEC]

Notes:
  1) Script collects startup + scroll jank + PSS on tablet device/emulator.
  2) Raw files are written to .local/perf/raw and summary table to .local/perf/focus-tablet-benchmark.md.
  3) Omit --device only when exactly one device is online.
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
      LOOPS="${2:-16}"
      shift 2
      ;;
    --swipe-delay)
      SWIPE_DELAY_SECONDS="${2:-0.18}"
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
REPORT_FILE=".local/perf/focus-tablet-benchmark.md"
mkdir -p "$RAW_DIR"
mkdir -p ".local/perf"

echo "[tablet-perf] package=$PKG warmup=${WARMUP_SECONDS}s loops=$LOOPS"
echo "[tablet-perf] launching app and collecting feed swipe metrics..."
adb_cmd shell input keyevent 3 >/dev/null
adb_cmd shell am force-stop "$PKG" || true
adb_cmd shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1 || true

START_FILE="$RAW_DIR/tablet-${SAFE_TIMESTAMP}-start.txt"
adb_cmd shell am start -W -n "$PKG/$ACTIVITY" | tee "$START_FILE" >/dev/null
grep -q "Status: ok" "$START_FILE"
sleep "$WARMUP_SECONDS"

# 多屏设备的第一块屏幕可能是虚拟显示。只使用默认屏幕当前的逻辑宽高。
SIZE="$(adb_cmd shell dumpsys window displays | tr -d '\r' | awk '
  /Display: mDisplayId=/ { active = ($0 ~ /mDisplayId=0([^0-9]|$)/) }
  active && !size && match($0, /cur=[0-9]+x[0-9]+/) { size = substr($0, RSTART+4, RLENGTH-4) }
  END { print size }
')"
if [[ -z "$SIZE" ]]; then
  SIZE="$(adb_cmd shell wm size | tr -d '\r' | awk '/size:/{size=$NF} END {print size}')"
  rotation="$(adb_cmd shell dumpsys input | tr -d '\r' | awk '
    /SurfaceOrientation:/ && !found { angle = $2; found = 1 }
    /displayId=0,/ && match($0, /orientation=[0-3]/) { angle = substr($0, RSTART+12, 1); found = 1 }
    END { if (found) print angle }
  ')"
  [[ "$rotation" =~ ^[0-3]$ ]] || { echo "Unable to resolve display rotation" >&2; exit 1; }
  if [[ "$rotation" == 1 || "$rotation" == 3 ]]; then SIZE="$(echo "$SIZE" | awk -Fx '{print $2"x"$1}')"; fi
fi
[[ "$SIZE" =~ ^([1-9][0-9]*)x([1-9][0-9]*)$ ]] || { echo "Invalid display size" >&2; exit 1; }
WIDTH="${BASH_REMATCH[1]}"
HEIGHT="${BASH_REMATCH[2]}"
echo "Using display 0 at $SIZE"
X=$((WIDTH / 2))
Y_START=$((HEIGHT * 7 / 10))
Y_END=$((HEIGHT * 3 / 10))

for ((i=0; i<LOOPS; i++)); do
  adb_cmd shell input swipe "$X" "$Y_START" "$X" "$Y_END" 220 >/dev/null
  sleep "$SWIPE_DELAY_SECONDS"
done

sleep 2

GFX_FILE="$RAW_DIR/tablet-${SAFE_TIMESTAMP}-gfxinfo.txt"
MEM_FILE="$RAW_DIR/tablet-${SAFE_TIMESTAMP}-meminfo.txt"
adb_cmd shell dumpsys gfxinfo "$PKG" > "$GFX_FILE"
adb_cmd shell dumpsys meminfo "$PKG" > "$MEM_FILE"

TOTAL_FRAMES="$(awk -F: '/Total frames rendered:/{gsub(/ /,"",$2); print $2; exit}' "$GFX_FILE")"
JANKY_COUNT="$(sed -nE 's/.*Janky frames:[[:space:]]*([0-9]+).*/\1/p' "$GFX_FILE" | head -n1)"
JANKY_PERCENT="$(sed -nE 's/.*Janky frames:[[:space:]]*[0-9]+[[:space:]]*\(([0-9.]+)%.*/\1/p' "$GFX_FILE" | head -n1)"
TOTAL_PSS_KB="$(sed -nE 's/.*TOTAL PSS:[[:space:]]*([0-9,]+).*/\1/p' "$MEM_FILE" | head -n1 | tr -d ',')"
TOTAL_TIME_MS="$(sed -nE 's/.*TotalTime:[[:space:]]*([0-9]+).*/\1/p' "$START_FILE" | head -n1)"
THIS_TIME_MS="$(sed -nE 's/.*ThisTime:[[:space:]]*([0-9]+).*/\1/p' "$START_FILE" | head -n1)"
WAIT_TIME_MS="$(sed -nE 's/.*WaitTime:[[:space:]]*([0-9]+).*/\1/p' "$START_FILE" | head -n1)"
ROOT_VISIBILITY="$(sed -nE 's/.*visibility=([0-9]+).*/\1/p' "$GFX_FILE" | head -n1)"
SAMPLE_VALID="yes"

TOTAL_FRAMES="${TOTAL_FRAMES:-N/A}"
JANKY_COUNT="${JANKY_COUNT:-N/A}"
JANKY_PERCENT="${JANKY_PERCENT:-N/A}"
TOTAL_PSS_KB="${TOTAL_PSS_KB:-N/A}"
TOTAL_TIME_MS="${TOTAL_TIME_MS:-N/A}"
if [[ -z "${THIS_TIME_MS:-}" ]]; then
  THIS_TIME_MS="$TOTAL_TIME_MS"
fi
THIS_TIME_MS="${THIS_TIME_MS:-N/A}"
ROOT_VISIBILITY="${ROOT_VISIBILITY:-N/A}"

if [[ "$TOTAL_FRAMES" == "0" || "$ROOT_VISIBILITY" == "8" ]]; then
  SAMPLE_VALID="no"
fi
if [[ "$TOTAL_FRAMES" == "N/A" || "$TOTAL_PSS_KB" == "N/A" || "$JANKY_PERCENT" == "N/A" || "$THIS_TIME_MS" == "N/A" ]]; then
  SAMPLE_VALID="no"
fi

if [[ ! -f "$REPORT_FILE" ]]; then
  cat > "$REPORT_FILE" <<'EOF'
# Focus 平板性能记录

> 目的：跟踪平板端（尤其 600-839dp 中屏策略）在启动、滚动与内存上的稳定性。

## 采集方法

- 命令：`./scripts/tablet_perf_collect.sh --device <tablet-serial>`
- 场景：启动 App 后固定轨迹上/下滑 feed
- 原始数据：`.local/perf/raw/`

## 结果表

| 时间 | 应用 | ThisTime(ms) | TotalTime(ms) | Total Frames | Janky Frames | Janky % | TOTAL PSS (KB) | 原始数据 |
|---|---|---:|---:|---:|---:|---:|---:|---|
EOF
fi

START_BASENAME="$(basename "$START_FILE")"
GFX_BASENAME="$(basename "$GFX_FILE")"
MEM_BASENAME="$(basename "$MEM_FILE")"
ROW="| $TIMESTAMP | $PKG | $THIS_TIME_MS | $TOTAL_TIME_MS | $TOTAL_FRAMES | $JANKY_COUNT | $JANKY_PERCENT | $TOTAL_PSS_KB | $START_BASENAME / $GFX_BASENAME / $MEM_BASENAME |"
echo "$ROW" >> "$REPORT_FILE"

echo "[tablet-perf] result: startup=${THIS_TIME_MS}/${TOTAL_TIME_MS}ms frames=$TOTAL_FRAMES jank=$JANKY_COUNT (${JANKY_PERCENT}%) pss=${TOTAL_PSS_KB}KB"
if [[ "$SAMPLE_VALID" == "no" ]]; then
  echo "[tablet-perf] warning: sample likely invalid (frames=$TOTAL_FRAMES, root_visibility=$ROOT_VISIBILITY). Keep app in foreground and screen unlocked."
fi
echo "[tablet-perf] report: $REPORT_FILE"
echo "[tablet-perf] raw: $START_FILE"
echo "[tablet-perf] raw: $GFX_FILE"
echo "[tablet-perf] raw: $MEM_FILE"
echo "[tablet-perf] sample_valid: $SAMPLE_VALID"
[[ "$SAMPLE_VALID" == "yes" ]]
