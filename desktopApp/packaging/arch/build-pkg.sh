#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd -- "${SCRIPT_DIR}/../.." && pwd)"
REPO_ROOT="$(cd -- "${DESKTOP_DIR}/.." && pwd)"

cd "${REPO_ROOT}"

SKIP_GRADLE=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --skip-gradle)
      SKIP_GRADLE=1
      shift
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

java_major_version() {
  local java_bin="$1"
  local ver
  ver="$("${java_bin}" -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')"
  echo "${ver%%.*}"
}

ensure_jdk_25() {
  local current_java=""
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    current_java="${JAVA_HOME}/bin/java"
  elif command -v java >/dev/null 2>&1; then
    current_java="$(command -v java)"
  fi

  if [[ -n "${current_java}" ]]; then
    local major
    major="$(java_major_version "${current_java}")"
    if [[ "${major}" =~ ^[0-9]+$ ]] && (( major >= 25 )); then
      return 0
    fi
  fi

  local candidate major
  for candidate in /usr/lib/jvm/zulu-25 /usr/lib/jvm/java-25-* /usr/lib/jvm/*25*; do
    [[ -x "${candidate}/bin/java" ]] || continue
    major="$(java_major_version "${candidate}/bin/java")"
    if [[ "${major}" =~ ^[0-9]+$ ]] && (( major >= 25 )); then
      export JAVA_HOME="${candidate}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      echo "Using JDK ${major} from ${JAVA_HOME}"
      return 0
    fi
  done

  echo "Error: JDK 25+ is required for Hikaria builds, but no suitable JDK was found in JAVA_HOME, PATH, or /usr/lib/jvm." >&2
  exit 1
}

if [[ "${SKIP_GRADLE}" -eq 0 ]]; then
  ensure_jdk_25
  ./gradlew :desktopApp:createDistributable -Phikaria.desktopOnly=true --no-daemon
fi

APP_IMAGE_DIR="${HIKARIA_APP_IMAGE_DIR:-${DESKTOP_DIR}/build/compose/binaries/main/app/Hikaria}"
if [[ ! -d "${APP_IMAGE_DIR}" ]]; then
  echo "Expected app-image at ${APP_IMAGE_DIR}, found:" >&2
  find "${DESKTOP_DIR}/build/compose/binaries" -maxdepth 4 >&2 || true
  exit 1
fi

STAGE_DIR="${DESKTOP_DIR}/build/arch-pkg"
OUT_DIR="${DESKTOP_DIR}/build/distributions"
rm -rf "${STAGE_DIR}"
mkdir -p "${STAGE_DIR}" "${OUT_DIR}"

cp "${SCRIPT_DIR}/PKGBUILD" "${STAGE_DIR}/PKGBUILD"
cp "${SCRIPT_DIR}/hikaria.desktop" "${STAGE_DIR}/hikaria.desktop"
cp "${DESKTOP_DIR}/src/main/resources/icons/hikaria.png" "${STAGE_DIR}/hikaria.png"

cd "${STAGE_DIR}"
HIKARIA_APP_IMAGE_DIR="${APP_IMAGE_DIR}" \
  PKGEXT='.pkg.tar.zst' \
  PKGDEST="${OUT_DIR}" \
  BUILDDIR="${STAGE_DIR}/src-build" \
  makepkg -f --noconfirm

echo "Generated package:"
ls -lh "${OUT_DIR}"/hikaria-desktop-*.pkg.tar.zst
