#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SWIFT_SRC="$ROOT_DIR/native/macos/HikariaMacBridge.swift"
OUT_PATH="$ROOT_DIR/packaging/app-resources/macos/libhikaria_macos.dylib"
ARCH="$(uname -m)"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --arch)
      ARCH="${2:-}"
      shift 2
      ;;
    --output)
      OUT_PATH="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

if [[ "$(uname -s)" != "Darwin" ]]; then
  echo "Skipping native macOS dylib build on non-Darwin host ($(uname -s))."
  exit 0
fi

if ! command -v swiftc >/dev/null 2>&1; then
  echo "swiftc is required to build libhikaria_macos.dylib" >&2
  exit 1
fi

mkdir -p "$(dirname "$OUT_PATH")"

FRAMEWORKS=(
  -framework AppKit
  -framework UserNotifications
  -framework AVFoundation
  -framework UniformTypeIdentifiers
  -framework ServiceManagement
  -framework CoreGraphics
)

compile_arch() {
  local target_arch="$1"
  local dest="$2"
  swiftc \
    -emit-library \
    -O \
    -module-name HikariaMacBridge \
    -target "${target_arch}-apple-macos13.0" \
    "${FRAMEWORKS[@]}" \
    "$SWIFT_SRC" \
    -o "$dest"
}

case "$ARCH" in
  arm64|aarch64)
    compile_arch "arm64" "$OUT_PATH"
    ;;
  x86_64|amd64|x64)
    compile_arch "x86_64" "$OUT_PATH"
    ;;
  universal)
    TMP_DIR="$(mktemp -d)"
    trap 'rm -rf "$TMP_DIR"' EXIT
    compile_arch "arm64" "$TMP_DIR/lib_arm64.dylib"
    compile_arch "x86_64" "$TMP_DIR/lib_x86_64.dylib"
    lipo -create "$TMP_DIR/lib_arm64.dylib" "$TMP_DIR/lib_x86_64.dylib" -output "$OUT_PATH"
    ;;
  *)
    echo "Unsupported macOS arch: $ARCH" >&2
    exit 1
    ;;
esac

install_name_tool -id "@rpath/libhikaria_macos.dylib" "$OUT_PATH" || true
echo "Built $OUT_PATH ($ARCH)"
lipo -info "$OUT_PATH" || true
