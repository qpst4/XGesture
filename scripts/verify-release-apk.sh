#!/usr/bin/env bash
# Verify release APK versionCode/versionName match app/build.gradle.kts.
# Usage:
#   verify-release-apk.sh [full|lite|all] [gradle-file]
#   verify-release-apk.sh <apk-path> [full|lite]
#   verify-release-apk.sh lite --tag=v1.95.0     # 额外校验 tag 与 versionName 一致
set -euo pipefail

# 体积阈值只有一个来源（scripts/release-limits.env）：
# 以前 .sh 写 40 MiB、.ps1 写 35 MiB，同一个包在 CI 与本地会得出相反结论。
LIMITS_FILE="${RELEASE_LIMITS_FILE:-$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/release-limits.env}"
if [[ ! -f "$LIMITS_FILE" ]]; then
  echo "ERROR: release limits file not found: $LIMITS_FILE" >&2
  echo "       它是 lite/full 体积阈值的唯一来源，不能用脚本内写死的数字代替。" >&2
  exit 2
fi
# shellcheck disable=SC1090
source "$LIMITS_FILE"

EXPECTED_TAG=""
POSITIONAL=()
for arg in "$@"; do
  case "$arg" in
    --tag=*) EXPECTED_TAG="${arg#--tag=}" ;;
    --tag)   echo "ERROR: 请用 --tag=v1.2.3 形式（避免与位置参数混淆）" >&2; exit 2 ;;
    *)       POSITIONAL+=("$arg") ;;
  esac
done
if [[ ${#POSITIONAL[@]} -gt 0 ]]; then
  set -- "${POSITIONAL[@]}"
else
  set --
fi

GRADLE_FILE="${GRADLE_FILE:-app/build.gradle.kts}"
TARGET="all"
APK_PATH=""

if [[ $# -ge 1 ]]; then
  case "$1" in
    full|lite|all)
      TARGET="$1"
      GRADLE_FILE="${2:-$GRADLE_FILE}"
      ;;
    *)
      APK_PATH="$1"
      TARGET="${2:-auto}"
      GRADLE_FILE="${3:-$GRADLE_FILE}"
      ;;
  esac
fi

if [[ ! -f "$GRADLE_FILE" ]]; then
  echo "ERROR: Gradle file not found: $GRADLE_FILE" >&2
  exit 1
fi

expected_code="$(grep -E 'versionCode[[:space:]]*=' "$GRADLE_FILE" | head -1 | sed -E 's/.*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/')"
expected_name="$(grep -E 'versionName[[:space:]]*=' "$GRADLE_FILE" | head -1 | sed -E 's/.*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/')"

if [[ -z "$expected_code" || -z "$expected_name" ]]; then
  echo "ERROR: Failed to parse version from $GRADLE_FILE" >&2
  exit 1
fi

# tag 与 versionName 必须一致：update-release-manifest.py 直接用 tag 名当版本号写进
# update.json，而 APK 里的 versionName 来自 gradle。两者不一致时，更新弹窗会显示
# 一个版本、装的却是另一个版本。
if [[ -n "$EXPECTED_TAG" ]]; then
  expected_tag="v${expected_name}"
  if [[ "$EXPECTED_TAG" != "$expected_tag" ]]; then
    echo "ERROR: tag '$EXPECTED_TAG' 与 versionName 不一致（期望 '$expected_tag'，来自 $GRADLE_FILE）。" >&2
    echo "       要么改 app/build.gradle.kts 的 versionName，要么重打 tag；不要带着不一致发版。" >&2
    exit 1
  fi
  echo "OK: tag $EXPECTED_TAG 与 versionName $expected_name 一致"
fi

find_aapt() {
  local bases=(
    "${ANDROID_SDK_ROOT:-}/build-tools"
    "${ANDROID_HOME:-}/build-tools"
    "${HOME}/.android/sdk/build-tools"
    "${HOME}/Android/Sdk/build-tools"
  )
  local base aapt
  for base in "${bases[@]}"; do
    [[ -d "$base" ]] || continue
    aapt="$(find "$base" -name aapt -type f 2>/dev/null | sort -V | tail -1)"
    if [[ -n "$aapt" ]]; then
      echo "$aapt"
      return 0
    fi
  done
  return 1
}

AAPT="$(find_aapt || true)"
if [[ -z "$AAPT" ]]; then
  echo "ERROR: aapt not found. Set ANDROID_SDK_ROOT or install Android build-tools." >&2
  exit 1
fi

detect_variant() {
  local path="$1"
  if [[ "$path" == *"-lite.apk" ]]; then
    echo "lite"
  elif [[ "$path" == *"-full.apk" ]]; then
    echo "full"
  else
    echo "unknown"
  fi
}

verify_one_apk() {
  local apk="$1"
  local variant="$2"

  if [[ ! -f "$apk" ]]; then
    echo "ERROR: APK not found: $apk" >&2
    exit 1
  fi

  if [[ "$variant" == "auto" ]]; then
    variant="$(detect_variant "$apk")"
  fi
  if [[ "$variant" != "full" && "$variant" != "lite" ]]; then
    echo "ERROR: Unknown APK variant for: $apk (expected -full.apk or -lite.apk suffix)" >&2
    exit 1
  fi

  echo "==> Verifying $variant APK: $apk"

  badging="$("$AAPT" dump badging "$apk")"
  actual_code="$(printf '%s\n' "$badging" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -1)"
  actual_name="$(printf '%s\n' "$badging" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"

  if [[ -z "$actual_code" || -z "$actual_name" ]]; then
    echo "ERROR: Failed to parse APK version from: $apk" >&2
    exit 1
  fi

  echo "Expected: versionCode=$expected_code versionName=$expected_name"
  echo "Actual:   versionCode=$actual_code versionName=$actual_name"

  if [[ "$actual_code" != "$expected_code" || "$actual_name" != "$expected_name" ]]; then
    echo "ERROR: Release APK version mismatch." >&2
    exit 1
  fi

  echo "OK: Release APK version matches $GRADLE_FILE"

  apk_bytes="$(wc -c < "$apk" | tr -d ' ')"
  echo "APK size: $apk_bytes bytes"

  if ! command -v unzip >/dev/null 2>&1; then
    echo "ERROR: unzip not found; required to verify bundled native engine assets." >&2
    exit 1
  fi

  required_packs=(onnx-runtime ocr-engine translate-engine)
  if [[ "$variant" == "full" ]]; then
    for pack in "${required_packs[@]}"; do
      asset_path="assets/bundled-native-engine/${pack}.zip"
      if ! unzip -l "$apk" "$asset_path" >/dev/null 2>&1; then
        echo "ERROR: Missing bundled asset in full APK: $asset_path" >&2
        exit 1
      fi
      echo "OK: Found $asset_path"
    done
    echo "OK: Full release APK bundled native engine assets verified"
    local min_bytes="${MIN_RELEASE_FULL_APK_BYTES:-$FULL_MIN_APK_BYTES}"
    if [[ "$apk_bytes" -lt "$min_bytes" ]]; then
      echo "ERROR: Full release APK too small (min ${min_bytes} bytes); bundled native engine packs may be missing or empty." >&2
      exit 1
    fi
  else
    for pack in "${required_packs[@]}"; do
      asset_path="assets/bundled-native-engine/${pack}.zip"
      if unzip -l "$apk" "$asset_path" >/dev/null 2>&1; then
        echo "ERROR: Lite release APK must not bundle native engine asset: $asset_path" >&2
        exit 1
      fi
    done
    echo "OK: Lite release APK has no bundled native engine assets"
    local max_bytes="${MAX_RELEASE_LITE_APK_BYTES:-$LITE_MAX_APK_BYTES}"
    if [[ "$apk_bytes" -gt "$max_bytes" ]]; then
      echo "ERROR: Lite release APK too large (max ${max_bytes} bytes)." >&2
      exit 1
    fi
  fi
}

if [[ -n "$APK_PATH" ]]; then
  verify_one_apk "$APK_PATH" "$TARGET"
  exit 0
fi

if [[ "$TARGET" == "all" || "$TARGET" == "full" ]]; then
  verify_one_apk "app/build/outputs/apk/full/release/xgesture-${expected_name}-full.apk" "full"
fi
if [[ "$TARGET" == "all" || "$TARGET" == "lite" ]]; then
  verify_one_apk "app/build/outputs/apk/lite/release/xgesture-${expected_name}-lite.apk" "lite"
fi
