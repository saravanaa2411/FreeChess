#!/usr/bin/env bash
# Builds the Stockfish engine for Android and copies the binaries into
# app/src/main/jniLibs/<abi>/libstockfish.so.
#
# Needs: an Android NDK r27c or newer, GNU make, bash, curl and git.
# Set ANDROID_NDK_HOME to the NDK folder before you run this.
#
# Pins (keep in sync with THIRD_PARTY.md):
#   SF_TAG      Stockfish git tag
#   NDK_VERSION NDK release used for the checked-in result
#
# Env:
#   ANDROID_NDK_HOME  NDK folder (required)
#   ABIS              space separated list, default all three
#   WORK              work folder for the source clone, default: temp dir
#
# Stockfish is GPLv3. See THIRD_PARTY.md.
set -euo pipefail

SF_TAG="sf_19"
NDK_VERSION="r29"
SF_REPO="https://github.com/official-stockfish/Stockfish.git"

NDK="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK folder}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${WORK:-$(mktemp -d)}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a x86_64}"

case "$(uname -s)" in
  Linux) HOST_TAG="linux-x86_64" ;;
  Darwin) HOST_TAG="darwin-x86_64" ;;
  MINGW* | MSYS* | CYGWIN*) HOST_TAG="windows-x86_64" ;;
  *)
    echo "Unsupported host: $(uname -s)" >&2
    exit 1
    ;;
esac

TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
NDK_MAKE="$NDK/prebuilt/$HOST_TAG/bin"
if [ ! -d "$TOOLCHAIN" ]; then
  echo "NDK toolchain not found: $TOOLCHAIN" >&2
  exit 1
fi

# Use the NDK's own make and clang first. This works the same on all hosts.
export PATH="$TOOLCHAIN:$NDK_MAKE:$PATH"
if ! command -v make >/dev/null 2>&1; then
  echo "GNU make not found (looked in $NDK_MAKE and PATH)" >&2
  exit 1
fi

if [ ! -d "$WORK/Stockfish" ]; then
  git clone --depth 1 --branch "$SF_TAG" "$SF_REPO" "$WORK/Stockfish"
fi

ARCH_OF_ABI() {
  case "$1" in
    arm64-v8a) echo "armv8" ;;
    armeabi-v7a) echo "armv7" ;;
    x86_64) echo "x86-64" ;;
    *)
      echo "Unknown ABI: $1" >&2
      return 1
      ;;
  esac
}

JOBS="$(nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo 4)"
SRC="$WORK/Stockfish/src"

for abi in $ABIS; do
  arch="$(ARCH_OF_ABI "$abi")"
  echo "=== Building $abi (ARCH=$arch) with NDK $NDK_VERSION"
  # Always start clean: make does not track flag changes between ABIs.
  make -C "$SRC" clean >/dev/null 2>&1 || true
  rm -f "$SRC/stockfish"
  make -C "$SRC" -j"$JOBS" build ARCH="$arch" COMP=ndk
  mkdir -p "$ROOT/app/src/main/jniLibs/$abi"
  cp "$SRC/stockfish" "$ROOT/app/src/main/jniLibs/$abi/libstockfish.so"
  "$TOOLCHAIN/llvm-strip" --strip-all "$ROOT/app/src/main/jniLibs/$abi/libstockfish.so"
done

make -C "$SRC" clean >/dev/null 2>&1 || true
ls -l "$ROOT"/app/src/main/jniLibs/*/libstockfish.so
