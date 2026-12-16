#!/usr/bin/env bash
#
# Reproducible Android build for GitHub Codespaces and Linux runners.
# Installs JDK 21 and Android SDK command-line tools when they are absent, accepts SDK licences,
# installs the API 37 platform plus Build Tools 37.0.0, runs tests and both APK variants, and hashes
# every APK copied into release/APK.
#
# Usage:
#   scripts/build_in_codespace.sh
#   scripts/build_in_codespace.sh --setup-only
#
# Environment:
#   ANDROID_SDK_ROOT or ANDROID_HOME selects an existing SDK.
#   IOS27CC_KEYSTORE_FILE, IOS27CC_KEYSTORE_PASSWORD, IOS27CC_KEY_ALIAS and
#   IOS27CC_KEY_PASSWORD may be used by downstream release-signing automation.

set -Eeuo pipefail

readonly ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PLATFORM_PACKAGE_REQUESTED="platforms;android-37.0"
readonly PLATFORM_PACKAGE_CANONICAL="platforms;android-37"
readonly BUILD_TOOLS_PACKAGE="build-tools;37.0.0"
readonly REPOSITORY_XML_URL="https://dl.google.com/android/repository/repository2-3.xml"
readonly REPOSITORY_BASE_URL="https://dl.google.com/android/repository"
readonly CMDLINE_TOOLS_FALLBACK_ZIP="commandlinetools-linux-14742923_latest.zip"
readonly TEMURIN_21_URL="https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse"
readonly LOCAL_JDK_DIR="${HOME}/.local/share/ios27cc/jdk-21"

SDK_DIR="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-${HOME}/android-sdk}}"
SETUP_ONLY=0
INSTALLED_PLATFORM_PACKAGE=""

log() { printf '[ios27cc-build] %s\n' "$*"; }
die() { printf '[ios27cc-build] ERROR: %s\n' "$*" >&2; exit 1; }

require_tool() {
  command -v "$1" >/dev/null 2>&1 || die "Required executable '$1' is missing"
}

java_major_of() {
  local version
  version="$("$1" -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')"
  [[ -n "$version" ]] || { echo 0; return; }
  if [[ "$version" == 1.* ]]; then
    echo "$version" | cut -d. -f2
  else
    echo "$version" | cut -d. -f1 | cut -d- -f1
  fi
}

ensure_java() {
  local candidate=""
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    candidate="${JAVA_HOME}/bin/java"
  elif command -v java >/dev/null 2>&1; then
    candidate="$(command -v java)"
  fi

  if [[ -n "$candidate" ]]; then
    local major
    major="$(java_major_of "$candidate")"
    if (( major >= 21 )); then
      export JAVA_HOME
      JAVA_HOME="$(cd "$(dirname "$(readlink -f "$candidate")")/.." && pwd)"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      log "Using JDK ${major}"
      return
    fi
    log "JDK ${major} found; JDK 21 or newer is required"
  fi

  mkdir -p "$(dirname "$LOCAL_JDK_DIR")"
  if [[ ! -x "${LOCAL_JDK_DIR}/bin/java" ]]; then
    local temp_jdk
    temp_jdk="$(mktemp -d)"
    log "Downloading Temurin 21"
    curl -fsSL "$TEMURIN_21_URL" | tar -xz -C "$temp_jdk" --strip-components=1
    rm -rf "$LOCAL_JDK_DIR"
    mv "$temp_jdk" "$LOCAL_JDK_DIR"
  fi
  export JAVA_HOME="$LOCAL_JDK_DIR"
  export PATH="${JAVA_HOME}/bin:${PATH}"
  log "Using downloaded JDK 21"
}

resolve_cmdline_tools_zip() {
  local discovered
  discovered="$(curl -fsSL "$REPOSITORY_XML_URL" 2>/dev/null \
    | grep -oE 'commandlinetools-linux-[0-9]+_latest\.zip' \
    | sort -t- -k3,3n -u \
    | tail -n 1 || true)"
  if [[ -n "$discovered" ]]; then
    printf '%s\n' "$discovered"
  else
    printf '%s\n' "$CMDLINE_TOOLS_FALLBACK_ZIP"
  fi
}

ensure_cmdline_tools() {
  local sdkmanager="${SDK_DIR}/cmdline-tools/latest/bin/sdkmanager"
  [[ -x "$sdkmanager" ]] && return

  local zip_name temporary
  zip_name="$(resolve_cmdline_tools_zip)"
  temporary="$(mktemp -d)"
  log "Downloading Android command-line tools: ${zip_name}"
  curl -fsSL -o "${temporary}/cmdline-tools.zip" "${REPOSITORY_BASE_URL}/${zip_name}"
  unzip -q "${temporary}/cmdline-tools.zip" -d "$temporary"
  mkdir -p "${SDK_DIR}/cmdline-tools"
  rm -rf "${SDK_DIR}/cmdline-tools/latest"
  mv "${temporary}/cmdline-tools" "${SDK_DIR}/cmdline-tools/latest"
  rm -rf "$temporary"
  [[ -x "$sdkmanager" ]] || die "sdkmanager was not created by the downloaded archive"
}

ensure_sdk_packages() {
  local sdkmanager="${SDK_DIR}/cmdline-tools/latest/bin/sdkmanager"
  export ANDROID_HOME="$SDK_DIR"
  export ANDROID_SDK_ROOT="$SDK_DIR"

  log "Accepting Android SDK licences"
  set +o pipefail
  yes | "$sdkmanager" --sdk_root="$SDK_DIR" --licenses >/dev/null 2>&1
  set -o pipefail

  log "Installing platform-tools and Build Tools 37.0.0"
  "$sdkmanager" --sdk_root="$SDK_DIR" --install "platform-tools" "$BUILD_TOOLS_PACKAGE" >/dev/null

  log "Requesting ${PLATFORM_PACKAGE_REQUESTED}"
  if "$sdkmanager" --sdk_root="$SDK_DIR" --install "$PLATFORM_PACKAGE_REQUESTED" >/dev/null 2>&1 \
      && [[ -f "${SDK_DIR}/platforms/android-37.0/android.jar" ]]; then
    INSTALLED_PLATFORM_PACKAGE="$PLATFORM_PACKAGE_REQUESTED"
  elif "$sdkmanager" --sdk_root="$SDK_DIR" --install "$PLATFORM_PACKAGE_CANONICAL" >/dev/null \
      && [[ -f "${SDK_DIR}/platforms/android-37/android.jar" ]]; then
    INSTALLED_PLATFORM_PACKAGE="$PLATFORM_PACKAGE_CANONICAL"
    log "The SDK repository publishes API 37 as android-37; the canonical package was installed"
  else
    die "Neither API package android-37.0 nor android-37 could be installed"
  fi

  [[ -f "${SDK_DIR}/build-tools/37.0.0/source.properties" ]] \
    || die "Build Tools 37.0.0 are missing after sdkmanager finished"
  log "Android SDK ready: ${SDK_DIR} (${INSTALLED_PLATFORM_PACKAGE})"
}

write_local_properties() {
  printf 'sdk.dir=%s\n' "$SDK_DIR" > "${ROOT_DIR}/local.properties"
}

run_gradle() {
  chmod +x "${ROOT_DIR}/gradlew"
  log "Running clean, unit tests, debug APK and release APK tasks"
  (cd "$ROOT_DIR" && ./gradlew clean test assembleDebug assembleRelease --stacktrace)
}

write_checksums() {
  local release_dir="${ROOT_DIR}/release"
  mkdir -p "${release_dir}/APK" "${release_dir}/checksums"
  : > "${release_dir}/checksums/SHA256SUMS.txt"
  if command -v sha256sum >/dev/null 2>&1; then
    (cd "$release_dir" && sha256sum APK/*.apk > checksums/SHA256SUMS.txt)
  else
    (cd "$release_dir" && shasum -a 256 APK/*.apk > checksums/SHA256SUMS.txt)
  fi
}

collect_apks() {
  local output="${ROOT_DIR}/release/APK"
  mkdir -p "$output"
  find "$output" -maxdepth 1 -type f -name '*.apk' -delete
  local found=0
  while IFS= read -r -d '' apk; do
    cp "$apk" "$output/"
    found=$((found + 1))
  done < <(find "${ROOT_DIR}/app/build/outputs/apk" -type f -name '*.apk' -print0 2>/dev/null || true)
  (( found > 0 )) || die "Gradle reported success but no app APK was found"
  write_checksums
  log "Copied ${found} APK file(s) to release/APK"
  cat "${ROOT_DIR}/release/checksums/SHA256SUMS.txt"
}

main() {
  for argument in "$@"; do
    case "$argument" in
      --setup-only) SETUP_ONLY=1 ;;
      --help|-h)
        sed -n '2,15p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
        exit 0
        ;;
      *) die "Unsupported argument: ${argument}" ;;
    esac
  done

  require_tool curl
  require_tool unzip
  require_tool tar
  require_tool awk
  require_tool grep
  require_tool sort

  ensure_java
  mkdir -p "$SDK_DIR"
  ensure_cmdline_tools
  ensure_sdk_packages
  write_local_properties

  if (( SETUP_ONLY == 1 )); then
    log "SDK setup completed"
    return
  fi

  run_gradle
  collect_apks
  log "Build and artifact collection completed"
}

main "$@"
