#!/usr/bin/env bash
set -euo pipefail
export MSYS_NO_PATHCONV=1

PACKAGE="${FOCUS_PACKAGE:-com.android.purebilibili.focus}"
MAIN_ACTIVITY="$PACKAGE/com.android.purebilibili.MainActivity"
REPORT_FILE=".local/focus-smoke.md"
RAW_DIR=".local/focus-smoke"
TIMESTAMP="$(date +%Y%m%d-%H%M%S)"
VIDEO_URL="https://www.bilibili.com/video/BV1fs411N7nE"

mkdir -p "$RAW_DIR"

show_help() {
  cat <<USAGE
Usage: ./scripts/release_smoke_gate.sh [--device SERIAL] [--skip-unit]

Options:
  --device SERIAL   Run on a specific device. Can be used multiple times.
  --skip-unit       Skip unit policy tests.
USAGE
}

devices=()
skip_unit=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --device)
      [[ $# -ge 2 ]] || { echo "--device requires a serial" >&2; exit 1; }
      devices+=("$2")
      shift 2
      ;;
    --skip-unit)
      skip_unit=1
      shift
      ;;
    -h|--help)
      show_help
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      show_help
      exit 1
      ;;
  esac
done

if [[ ${#devices[@]} -eq 0 ]]; then
  while read -r serial state _; do
    if [[ "$state" == "device" ]]; then
      devices+=("$serial")
    fi
  done < <(adb devices)
fi

if [[ ${#devices[@]} -eq 0 ]]; then
  echo "No adb devices found." >&2
  exit 1
fi

unit_status="PASS"
unit_detail=""
if [[ "$skip_unit" -eq 0 ]]; then
  if ./gradlew :app:testDebugUnitTest \
      --tests com.android.purebilibili.feature.video.player.BackgroundPlaybackPolicyTest \
      --tests com.android.purebilibili.ShortcutDeepLinkRouteTest \
      --tests com.android.purebilibili.core.util.BilibiliUrlParserRegressionTest >"$RAW_DIR"/release-smoke-unit-${TIMESTAMP}.log 2>&1; then
    unit_detail="Background/PiP policy + shortcut/deeplink parser unit tests passed"
  else
    unit_status="FAIL"
    unit_detail="Unit tests failed. See $RAW_DIR/release-smoke-unit-${TIMESTAMP}.log"
  fi
else
  unit_status="SKIP"
  unit_detail="Skipped by --skip-unit"
fi

overall_status="PASS"
if [[ "$unit_status" == "FAIL" ]]; then
  overall_status="FAIL"
fi

{
  echo "# BiliPai Focus 功能回归报告"
  echo
  echo "> 时间: $(date '+%Y-%m-%d %H:%M:%S')"
  echo "> 检查包名 $PACKAGE"
  echo
  echo "## 单测门禁"
  echo
  echo "| 项目 | 状态 | 说明 |"
  echo "|---|---|---|"
  echo "| 背景音频/PiP 策略 + 快捷深链 + URL 解析 | ${unit_status} | ${unit_detail} |"
  echo
  echo "## 设备回归"
  echo
  echo "| 设备 | 登录 | 播放 | 后台音频/PiP | DeepLink | 插件中心 | 崩溃簇门禁 | 证据 |"
  echo "|---|---|---|---|---|---|---|---|"
} > "$REPORT_FILE"

run_intent() {
  local device="$1"
  shift
  adb -s "$device" shell am start -W "$@" >"$RAW_DIR"/release-smoke-${device_label}-${TIMESTAMP}.intent.log 2>&1 || true
}

dump_ui_contains() {
  local device="$1"
  local label="$2"
  local pattern="$3"
  local remote_xml="/sdcard/focus-smoke-${TIMESTAMP}-$label.xml"
  local local_xml="$RAW_DIR/${device_label}-${TIMESTAMP}-${label}-uidump.xml"
  adb -s "$device" shell uiautomator dump "$remote_xml" >"$RAW_DIR"/release-smoke-${device_label}-${label}-${TIMESTAMP}.dump.log 2>&1 || true
  adb -s "$device" pull "$remote_xml" "$local_xml" >"$RAW_DIR"/release-smoke-${device_label}-${label}-${TIMESTAMP}.pull.log 2>&1 || true
  adb -s "$device" shell rm -f "$remote_xml" >/dev/null 2>&1 || true
  if [[ ! -f "$local_xml" ]]; then
    return 1
  fi
  local found=1
  rg -q "$pattern" "$local_xml" && found=0
  rm -f -- "$local_xml"
  return "$found"
}

logcat_contains() {
  local log_file="$1"
  local pattern="$2"
  rg -q "$pattern" "$log_file"
}

device_index=0
for device in "${devices[@]}"; do
  device_index=$((device_index + 1))
  device_label="device-$device_index"
  adb -s "$device" shell pm path "$PACKAGE" | grep -q '^package:' || {
    echo "Focus is missing on $device_label" >&2
    exit 1
  }
  login_status="FAIL"
  playback_status="FAIL"
  bg_pip_status="FAIL"
  deeplink_status="FAIL"
  plugin_status="FAIL"
  crash_status="FAIL"
  login_ui_ok=0
  playback_ui_ok=0
  plugin_ui_ok=0

  since="$(adb -s "$device" shell 'date "+%m-%d %H:%M:%S.000"' | tr -d '\r')"
  adb -s "$device" shell am force-stop "$PACKAGE"

  run_intent "$device" -n "$MAIN_ACTIVITY"
  sleep 2

  run_intent "$device" -a android.intent.action.VIEW -d "bilipai://login" "$PACKAGE"
  sleep 2
  if dump_ui_contains "$device" "login" "扫码登录|高画质登录|立即登录"; then
    login_ui_ok=1
  fi

  run_intent "$device" -a android.intent.action.VIEW -d "bilipai://playback" "$PACKAGE"
  sleep 2
  if dump_ui_contains "$device" "playback" "播放设置"; then
    playback_ui_ok=1
  fi

  run_intent "$device" -a android.intent.action.VIEW -d "bilipai://plugins" "$PACKAGE"
  sleep 2
  if dump_ui_contains "$device" "plugins" "插件中心|已安装插件"; then
    plugin_ui_ok=1
  fi

  run_intent "$device" -a android.intent.action.VIEW -d "$VIDEO_URL" "$PACKAGE"
  sleep 3
  run_intent "$device" -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "$VIDEO_URL" "$PACKAGE"
  sleep 2
  adb -s "$device" shell input keyevent 3 || true
  sleep 1
  run_intent "$device" -a android.intent.action.VIEW -d "bilipai://search" "$PACKAGE"
  sleep 1

  log_file="$RAW_DIR/${device_label}-${TIMESTAMP}-logcat.txt"
  app_uid="$(adb -s "$device" shell pm list packages -U "$PACKAGE" | tr -d '\r' | awk -v p="package:$PACKAGE" '$1==p {sub(/^uid:/,"",$2); print $2; exit}')"
  [[ "$app_uid" =~ ^[0-9]+$ ]] || { echo "Cannot determine Focus UID" >&2; exit 1; }
  adb -s "$device" logcat --uid="$app_uid" -T "$since" -d '*:V' \
    | rg -o '导航到快捷入口: (login|plugins|playback)|从 Deep Link 提取到视频|导航到视频|收到分享文本|onUserLeaveHint|shouldTriggerPip|PiP 模式变化|FATAL EXCEPTION:|Process: [[:alnum:]_.:]+' \
    > "$log_file" || true

  if [[ "$login_ui_ok" -eq 1 ]] || logcat_contains "$log_file" "导航到快捷入口: login"; then
    login_status="PASS"
  fi

  if [[ "$playback_ui_ok" -eq 1 ]] || logcat_contains "$log_file" "导航到快捷入口: playback"; then
    playback_status="PASS"
  fi

  if [[ "$plugin_ui_ok" -eq 1 ]] || logcat_contains "$log_file" "导航到快捷入口: plugins"; then
    plugin_status="PASS"
  fi

  if logcat_contains "$log_file" "从 Deep Link 提取到视频|导航到视频|收到分享文本"; then
    deeplink_status="PASS"
  fi

  if logcat_contains "$log_file" "onUserLeaveHint|shouldTriggerPip|PiP 模式变化"; then
    bg_pip_status="PASS"
  fi

  if [[ ! -s "$log_file" ]] || grep -Fxq "Process: $PACKAGE" "$log_file"; then
    crash_status="FAIL"
  else
    crash_status="PASS"
  fi

  if [[ "$login_status" == "FAIL" || "$playback_status" == "FAIL" || "$bg_pip_status" == "FAIL" || "$deeplink_status" == "FAIL" || "$plugin_status" == "FAIL" || "$crash_status" == "FAIL" ]]; then
    overall_status="FAIL"
  fi

  echo "| ${device_label} | ${login_status} | ${playback_status} | ${bg_pip_status} | ${deeplink_status} | ${plugin_status} | ${crash_status} | ${log_file} |" >> "$REPORT_FILE"
done

{
  echo
  echo "## 结论"
  echo
  echo "- 总体结果: ${overall_status}"
  echo "- 原始日志目录: ${RAW_DIR}"
  echo "- 建议: 如有 FAIL，先修复后再重跑本脚本。"
} >> "$REPORT_FILE"

echo "Smoke report written to ${REPORT_FILE}"
[[ "$overall_status" == "PASS" ]]
