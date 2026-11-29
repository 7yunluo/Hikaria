#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd -- "${SCRIPT_DIR}/../.." && pwd)"

cd "${ROOT_DIR}"
./gradlew createDistributable --no-daemon

APP_IMAGE_DIR="${ROOT_DIR}/build/compose/binaries/main/app/Hikaria"
if [[ ! -d "${APP_IMAGE_DIR}" ]]; then
  echo "Expected app-image at ${APP_IMAGE_DIR}, found:" >&2
  find "${ROOT_DIR}/build/compose/binaries" -maxdepth 4 >&2 || true
  exit 1
fi

STAGE_DIR="${ROOT_DIR}/build/arch-pkg"
OUT_DIR="${ROOT_DIR}/build/distributions"
rm -rf "${STAGE_DIR}"
mkdir -p "${STAGE_DIR}" "${OUT_DIR}"

cp "${SCRIPT_DIR}/PKGBUILD" "${STAGE_DIR}/PKGBUILD"
cp "${SCRIPT_DIR}/hikaria.desktop" "${STAGE_DIR}/hikaria.desktop"
cp "${ROOT_DIR}/src/main/resources/icons/hikaria.png" "${STAGE_DIR}/hikaria.png"

cd "${STAGE_DIR}"
HIKARIA_APP_IMAGE_DIR="${APP_IMAGE_DIR}" \
  PKGEXT='.pkg.tar.zst' \
  PKGDEST="${OUT_DIR}" \
  BUILDDIR="${STAGE_DIR}/src-build" \
  makepkg -f --noconfirm

echo "Generated package:"
ls -lh "${OUT_DIR}"/hikaria-desktop-*.pkg.tar.zst
