#!/usr/bin/env bash
set -euo pipefail

# Build script for hev-socks5-tunnel native Android libraries (libhev-socks5-tunnel.so)
# Usage: ANDROID_NDK_HOME=/path/to/ndk bash Complie-hevtun.sh

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="${ROOT_DIR}/.hev-build"
JNI_OUT_DIR="${ROOT_DIR}/app/src/main/jniLibs"
HEV_REPO_URL="${HEV_REPO_URL:-https://github.com/heiher/hev-socks5-tunnel.git}"
HEV_BRANCH="${HEV_BRANCH:-main}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a x86 x86_64}"

if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  if [[ -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT}/ndk" ]]; then
    ANDROID_NDK_HOME="$(ls -d "${ANDROID_SDK_ROOT}/ndk/"* 2>/dev/null | sort -V | tail -n 1 || true)"
  fi
fi

if [[ -z "${ANDROID_NDK_HOME:-}" || ! -d "${ANDROID_NDK_HOME}" ]]; then
  echo "ERROR: ANDROID_NDK_HOME is not set or does not exist." >&2
  echo "Please install Android NDK and export ANDROID_NDK_HOME." >&2
  exit 1
fi

NDK_BUILD="${ANDROID_NDK_HOME}/ndk-build"
if [[ ! -x "${NDK_BUILD}" ]]; then
  echo "ERROR: ndk-build not found at ${NDK_BUILD}" >&2
  exit 1
fi

echo "==> Using NDK: ${ANDROID_NDK_HOME}"
mkdir -p "${BUILD_DIR}" "${JNI_OUT_DIR}"

SRC_DIR="${BUILD_DIR}/hev-socks5-tunnel"
if [[ ! -d "${SRC_DIR}/.git" ]]; then
  echo "==> Cloning hev-socks5-tunnel (${HEV_BRANCH})..."
  git clone --recursive --depth 1 -b "${HEV_BRANCH}" "${HEV_REPO_URL}" "${SRC_DIR}"
else
  echo "==> Updating existing hev-socks5-tunnel checkout..."
  git -C "${SRC_DIR}" pull --ff-only || true
  git -C "${SRC_DIR}" submodule update --init --recursive
fi

JOBS="$(nproc 2>/dev/null || echo 4)"
echo "==> Compiling libhev-socks5-tunnel.so for ABIs: ${ABIS}"
"${NDK_BUILD}" \
  -C "${SRC_DIR}" \
  -j"${JOBS}" \
  NDK_PROJECT_PATH="${SRC_DIR}" \
  APP_BUILD_SCRIPT="${SRC_DIR}/Android.mk" \
  APP_ABI="${ABIS}" \
  APP_PLATFORM="android-24" \
  NDK_LIBS_OUT="${JNI_OUT_DIR}" \
  NDK_OUT="${BUILD_DIR}/obj" \
  LIB_NAME="hev-socks5-tunnel"

for abi in ${ABIS}; do
  SO_FILE="${JNI_OUT_DIR}/${abi}/libhev-socks5-tunnel.so"
  if [[ -f "${SO_FILE}" ]]; then
    echo "OK: ${SO_FILE}"
  fi
done

echo "==> Done building hev-socks5-tunnel native libraries."
