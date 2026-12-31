#!/usr/bin/env bash
set -euo pipefail

DESKTOP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
REPO_ROOT="$(cd "$DESKTOP_DIR/.." && pwd)"
ARCH="$(uname -m)"
VERSION=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --arch)
      ARCH="${2:-}"
      shift 2
      ;;
    --version)
      VERSION="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

case "$ARCH" in
  arm64|aarch64)
    ARCH="arm64"
    ;;
  x86_64|amd64|x64)
    ARCH="x86_64"
    ;;
  universal)
    ARCH="universal"
    ;;
  *)
    echo "Unsupported macOS arch: $ARCH" >&2
    exit 1
    ;;
esac

if [[ -z "$VERSION" ]]; then
  VERSION="$(sed -n 's/^[[:space:]]*packageVersion[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$DESKTOP_DIR/build.gradle.kts" | head -n 1)"
  VERSION="${VERSION:-1.0.0}"
fi

cd "$REPO_ROOT"

echo "==> Building native macOS bridge ($ARCH)..."
bash "$DESKTOP_DIR/native/macos/build-dylib.sh" --arch "$ARCH"

echo "==> Building Hikaria.app distributable..."
if ! ./gradlew :desktopApp:createReleaseDistributable -Phikaria.desktopOnly=true --no-daemon --console=plain; then
  echo "createReleaseDistributable unavailable or failed, trying createDistributable..."
  ./gradlew :desktopApp:createDistributable -Phikaria.desktopOnly=true --no-daemon --console=plain
fi

APP_PATH="$(find "$DESKTOP_DIR/build/compose/binaries" -maxdepth 5 -type d -name "Hikaria.app" | head -n 1)"
if [[ -z "$APP_PATH" || ! -d "$APP_PATH" ]]; then
  echo "Hikaria.app was not found under desktopApp/build/compose/binaries" >&2
  exit 1
fi
echo "Found app bundle: $APP_PATH"
/usr/libexec/PlistBuddy -c "Set :CFBundleShortVersionString $VERSION" "$APP_PATH/Contents/Info.plist" 2>/dev/null || true

SIGN_IDENTITY="${MACOS_SIGN_IDENTITY:-}"
ENTITLEMENTS="$DESKTOP_DIR/packaging/macos/entitlements.plist"
RUNTIME_ENTITLEMENTS="$DESKTOP_DIR/packaging/macos/runtime-entitlements.plist"

if [[ -n "$SIGN_IDENTITY" ]]; then
  echo "==> Code signing nested binaries and Hikaria.app with identity: $SIGN_IDENTITY"
  while IFS= read -r -d '' bin_file; do
    codesign --force --options runtime --timestamp --entitlements "$RUNTIME_ENTITLEMENTS" --sign "$SIGN_IDENTITY" "$bin_file"
  done < <(find "$APP_PATH/Contents" -type f \( -name "*.dylib" -o -name "*.jnilib" -o -perm -111 \) -print0)

  codesign --force --deep --options runtime --timestamp --entitlements "$ENTITLEMENTS" --sign "$SIGN_IDENTITY" "$APP_PATH"
  codesign --verify --deep --strict --verbose=2 "$APP_PATH"
fi

DIST_DIR="$DESKTOP_DIR/build/distributions"
mkdir -p "$DIST_DIR"
DMG_NAME="Hikaria-${VERSION}-macos-${ARCH}.dmg"
DMG_PATH="$DIST_DIR/$DMG_NAME"
rm -f "$DMG_PATH"

detach_existing_volumes() {
  local vol
  for vol in "/Volumes/Hikaria 琉光"*; do
    if [[ -e "$vol" ]]; then
      hdiutil detach -force "$vol" 2>/dev/null || true
    fi
  done
}

run_with_retry() {
  local attempt=1
  local max_attempts=5
  while true; do
    if "$@"; then
      return 0
    fi
    if (( attempt >= max_attempts )); then
      echo "Command failed after ${max_attempts} attempts: $*" >&2
      return 1
    fi
    echo "==> DMG creation attempt ${attempt}/${max_attempts} failed; cleaning up and retrying in 5s..." >&2
    rm -f "$DMG_PATH"
    detach_existing_volumes
    sleep 5
    attempt=$((attempt + 1))
  done
}

if command -v create-dmg >/dev/null 2>&1; then
  echo "==> Creating DMG via create-dmg: $DMG_PATH"
  run_with_retry create-dmg \
    --volname "Hikaria 琉光" \
    --window-pos 200 120 \
    --window-size 620 400 \
    --icon-size 104 \
    --icon "Hikaria.app" 160 190 \
    --hide-extension "Hikaria.app" \
    --app-drop-link 460 190 \
    "$DMG_PATH" \
    "$APP_PATH"
else
  echo "==> Creating DMG via hdiutil: $DMG_PATH"
  STAGE_DIR="$(mktemp -d)"
  trap 'rm -rf "$STAGE_DIR"' EXIT
  cp -R "$APP_PATH" "$STAGE_DIR/Hikaria.app"
  # 清除扩展属性，减少 Spotlight/XProtect 短暂占用 staged 目录引发 Resource busy 的概率
  xattr -cr "$STAGE_DIR/Hikaria.app" 2>/dev/null || true
  ln -s /Applications "$STAGE_DIR/Applications"
  run_with_retry hdiutil create \
    -volname "Hikaria 琉光" \
    -srcfolder "$STAGE_DIR" \
    -ov \
    -format UDZO \
    "$DMG_PATH"
fi

if [[ -n "$SIGN_IDENTITY" ]]; then
  codesign --force --timestamp --sign "$SIGN_IDENTITY" "$DMG_PATH"
  if [[ -n "${APPLE_ID:-}" && -n "${APPLE_APP_SPECIFIC_PASSWORD:-}" && -n "${APPLE_TEAM_ID:-}" ]]; then
    echo "==> Submitting DMG for Apple notarization..."
    xcrun notarytool submit "$DMG_PATH" \
      --apple-id "$APPLE_ID" \
      --password "$APPLE_APP_SPECIFIC_PASSWORD" \
      --team-id "$APPLE_TEAM_ID" \
      --wait
    xcrun stapler staple "$DMG_PATH"
    xcrun stapler validate "$DMG_PATH"
  fi
fi

echo "==> DMG ready: $DMG_PATH"
