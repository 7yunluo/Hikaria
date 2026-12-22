#!/usr/bin/env bash
set -euo pipefail

PLATFORM=""
ARCH=""
WORKFLOW_FILE=""
VERSION=""
RELEASE_TAG="nightly"
declare -a ASSETS=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    --platform)
      PLATFORM="${2:-}"
      shift 2
      ;;
    --arch)
      ARCH="${2:-}"
      shift 2
      ;;
    --workflow-file)
      WORKFLOW_FILE="${2:-}"
      shift 2
      ;;
    --version)
      VERSION="${2:-}"
      shift 2
      ;;
    --tag)
      RELEASE_TAG="${2:-nightly}"
      shift 2
      ;;
    --asset)
      ASSETS+=("${2:-}")
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

if [[ -z "$PLATFORM" || -z "$WORKFLOW_FILE" || ${#ASSETS[@]} -eq 0 ]]; then
  echo "Usage: publish-nightly.sh --platform <android|macos|linux> --arch <arch> --workflow-file <file.yml> --version <ver> --asset <src=targetName> [--asset ...]" >&2
  exit 1
fi

REPO="${GITHUB_REPOSITORY:-7yunluo/Hikaria}"
COMMIT_SHA="${GITHUB_SHA:-$(git rev-parse HEAD)}"
COMMIT_EPOCH="$(git show -s --format=%ct HEAD 2>/dev/null || echo 0)"
COMMIT_TITLE="$(git show -s --format=%s HEAD 2>/dev/null || echo '')"
COMMIT_AUTHOR="$(git show -s --format=%an HEAD 2>/dev/null || echo '')"
RUN_ID="${GITHUB_RUN_ID:-0}"
RUN_NUMBER="${GITHUB_RUN_NUMBER:-0}"
WORKFLOW_NAME="${GITHUB_WORKFLOW:-$WORKFLOW_FILE}"
UPDATED_EPOCH="$(date -u +%s)"

if [[ "$PLATFORM" == "android" ]]; then
  MANIFEST_NAME="build-meta-android.json"
else
  MANIFEST_NAME="build-meta-${PLATFORM}-${ARCH}.json"
fi

STAGE_DIR="${RUNNER_TEMP:-/tmp}/hikaria-nightly-${PLATFORM}-${ARCH:-all}"
rm -rf "$STAGE_DIR"
mkdir -p "$STAGE_DIR"

declare -a STAGED_FILES=()
ASSET_RECORDS_FILE="${STAGE_DIR}/assets.tsv"
: > "$ASSET_RECORDS_FILE"

compute_sha256() {
  local file="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file" | awk '{print tolower($1)}'
  else
    shasum -a 256 "$file" | awk '{print tolower($1)}'
  fi
}

for spec in "${ASSETS[@]}"; do
  src="${spec%%=*}"
  target="${spec#*=}"
  if [[ -z "$src" || -z "$target" || ! -f "$src" ]]; then
    echo "Missing asset source file for spec: $spec" >&2
    exit 1
  fi
  staged="${STAGE_DIR}/${target}"
  cp "$src" "$staged"
  STAGED_FILES+=("$staged")
  sha="$(compute_sha256 "$staged")"
  size="$(python3 -c 'import os,sys; print(os.path.getsize(sys.argv[1]))' "$staged")"
  printf '%s\t%s\t%s\n' "$target" "$size" "$sha" >> "$ASSET_RECORDS_FILE"
done

MANIFEST_PATH="${STAGE_DIR}/${MANIFEST_NAME}"

export REPO RELEASE_TAG RUN_ID RUN_NUMBER COMMIT_EPOCH UPDATED_EPOCH PLATFORM ARCH VERSION COMMIT_SHA COMMIT_TITLE COMMIT_AUTHOR WORKFLOW_FILE WORKFLOW_NAME

python3 - "$ASSET_RECORDS_FILE" "$MANIFEST_PATH" <<'PY'
import json
import os
import sys

records_path, manifest_path = sys.argv[1], sys.argv[2]
repo = os.environ.get("REPO", "7yunluo/Hikaria")
tag = os.environ.get("RELEASE_TAG", "nightly")
run_id = int(os.environ.get("RUN_ID", "0") or "0")
run_number = int(os.environ.get("RUN_NUMBER", "0") or "0")
commit_epoch = int(os.environ.get("COMMIT_EPOCH", "0") or "0")
updated_epoch = int(os.environ.get("UPDATED_EPOCH", "0") or "0")

assets = []
with open(records_path, "r", encoding="utf-8") as f:
    for line in f:
        line = line.rstrip("\n")
        if not line:
            continue
        name, size_str, sha256 = line.split("\t")
        assets.append({
            "name": name,
            "sizeBytes": int(size_str),
            "sha256": sha256,
            "downloadUrl": f"https://github.com/{repo}/releases/download/{tag}/{name}",
        })

html_url = (
    f"https://github.com/{repo}/actions/runs/{run_id}"
    if run_id > 0
    else f"https://github.com/{repo}/actions/workflows/{os.environ.get('WORKFLOW_FILE', '')}"
)

manifest = {
    "schemaVersion": 1,
    "platform": os.environ.get("PLATFORM", ""),
    "arch": os.environ.get("ARCH", ""),
    "versionName": os.environ.get("VERSION", "0.3.0"),
    "commitSha": os.environ.get("COMMIT_SHA", ""),
    "commitEpochSeconds": commit_epoch,
    "commitTitle": os.environ.get("COMMIT_TITLE", ""),
    "commitAuthor": os.environ.get("COMMIT_AUTHOR", ""),
    "runId": run_id,
    "runNumber": run_number,
    "workflowFile": os.environ.get("WORKFLOW_FILE", ""),
    "workflowName": os.environ.get("WORKFLOW_NAME", ""),
    "branch": "main",
    "updatedEpochSeconds": updated_epoch,
    "htmlUrl": html_url,
    "releaseTag": tag,
    "assets": assets,
}

with open(manifest_path, "w", encoding="utf-8") as f:
    json.dump(manifest, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY

ensure_release() {
  if gh release view "$RELEASE_TAG" >/dev/null 2>&1; then
    return 0
  fi
  gh release create "$RELEASE_TAG" \
    --prerelease \
    --title "Hikaria Nightly (CI Builds)" \
    --notes "由 GitHub Actions 自动构建并同步的 main 分支滚动预览包，供客户端在「关于」页面直接检查并下载更新。" \
    --target "$COMMIT_SHA" >/dev/null 2>&1 || true

  for attempt in 1 2 3 4 5; do
    if gh release view "$RELEASE_TAG" >/dev/null 2>&1; then
      return 0
    fi
    sleep 2
  done
  echo "Failed to ensure GitHub release '$RELEASE_TAG'" >&2
  return 1
}

upload_with_retry() {
  local attempt
  for attempt in 1 2 3 4; do
    if gh release upload "$RELEASE_TAG" "$@" --clobber; then
      return 0
    fi
    echo "gh release upload failed (attempt ${attempt}/4), retrying..." >&2
    sleep $((attempt * 3))
  done
  return 1
}

cat "$MANIFEST_PATH"
ensure_release
# Upload binary assets first, then manifest atomically
upload_with_retry "${STAGED_FILES[@]}"
upload_with_retry "$MANIFEST_PATH"
