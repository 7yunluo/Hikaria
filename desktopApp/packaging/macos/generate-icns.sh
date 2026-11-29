#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SRC_PNG="${1:-$ROOT_DIR/src/main/resources/icons/hikaria.png}"
OUT_ICNS="${2:-$ROOT_DIR/src/main/resources/icons/hikaria.icns}"

if [[ ! -f "$SRC_PNG" ]]; then
  echo "Source PNG not found: $SRC_PNG" >&2
  exit 1
fi

mkdir -p "$(dirname "$OUT_ICNS")"

if [[ "$(uname -s)" == "Darwin" ]] && command -v sips >/dev/null 2>&1 && command -v iconutil >/dev/null 2>&1; then
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' EXIT
  ICONSET_DIR="$TMP_DIR/hikaria.iconset"
  mkdir -p "$ICONSET_DIR"

  BASE_1024="$TMP_DIR/base_1024.png"
  if command -v python3 >/dev/null 2>&1 && python3 -c "import PIL" >/dev/null 2>&1; then
    python3 - "$SRC_PNG" "$BASE_1024" <<'PY'
import sys
from PIL import Image, ImageDraw

src_path, dst_path = sys.argv[1], sys.argv[2]
im = Image.open(src_path).convert("RGBA")
canvas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
inner = int(1024 * 0.805)  # ~824px per macOS HIG icon grid
resized = im.resize((inner, inner), Image.Resampling.LANCZOS)
mask = Image.new("L", (inner, inner), 0)
draw = ImageDraw.Draw(mask)
draw.rounded_rectangle((0, 0, inner - 1, inner - 1), radius=int(inner * 0.223), fill=255)
offset = (1024 - inner) // 2
canvas.paste(resized, (offset, offset), mask)
canvas.save(dst_path, "PNG")
PY
  else
    sips -z 1024 1024 "$SRC_PNG" --out "$BASE_1024" >/dev/null
  fi

  sips -z 16 16     "$BASE_1024" --out "$ICONSET_DIR/icon_16x16.png" >/dev/null
  sips -z 32 32     "$BASE_1024" --out "$ICONSET_DIR/icon_16x16@2x.png" >/dev/null
  sips -z 32 32     "$BASE_1024" --out "$ICONSET_DIR/icon_32x32.png" >/dev/null
  sips -z 64 64     "$BASE_1024" --out "$ICONSET_DIR/icon_32x32@2x.png" >/dev/null
  sips -z 128 128   "$BASE_1024" --out "$ICONSET_DIR/icon_128x128.png" >/dev/null
  sips -z 256 256   "$BASE_1024" --out "$ICONSET_DIR/icon_128x128@2x.png" >/dev/null
  sips -z 256 256   "$BASE_1024" --out "$ICONSET_DIR/icon_256x256.png" >/dev/null
  sips -z 512 512   "$BASE_1024" --out "$ICONSET_DIR/icon_256x256@2x.png" >/dev/null
  sips -z 512 512   "$BASE_1024" --out "$ICONSET_DIR/icon_512x512.png" >/dev/null
  cp "$BASE_1024"                      "$ICONSET_DIR/icon_512x512@2x.png"

  iconutil -c icns "$ICONSET_DIR" -o "$OUT_ICNS"
else
  python3 - "$SRC_PNG" "$OUT_ICNS" <<'PY'
import io
import struct
import sys
from PIL import Image, ImageDraw

src_path, out_path = sys.argv[1], sys.argv[2]
im = Image.open(src_path).convert("RGBA")

# Render 1024x1024 macOS HIG rounded-square master icon
master = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
inner = int(1024 * 0.805)
resized = im.resize((inner, inner), Image.Resampling.LANCZOS)
mask = Image.new("L", (inner, inner), 0)
draw = ImageDraw.Draw(mask)
draw.rounded_rectangle((0, 0, inner - 1, inner - 1), radius=int(inner * 0.223), fill=255)
offset = (1024 - inner) // 2
master.paste(resized, (offset, offset), mask)

# Standard PNG-encoded Apple ICNS chunk types
entries = [
    (b"icp4", 16),
    (b"icp5", 32),
    (b"icp6", 64),
    (b"ic07", 128),
    (b"ic08", 256),
    (b"ic09", 512),
    (b"ic10", 1024),
    (b"ic11", 32),   # 16x16@2x
    (b"ic12", 64),   # 32x32@2x
    (b"ic13", 256),  # 128x128@2x
    (b"ic14", 512),  # 256x256@2x
]

chunks = []
for ostype, size in entries:
    buf = io.BytesIO()
    icon_img = master if size == 1024 else master.resize((size, size), Image.Resampling.LANCZOS)
    icon_img.save(buf, format="PNG")
    png_data = buf.getvalue()
    chunks.append(ostype + struct.pack(">I", 8 + len(png_data)) + png_data)

body = b"".join(chunks)
icns_bytes = b"icns" + struct.pack(">I", 8 + len(body)) + body
with open(out_path, "wb") as f:
    f.write(icns_bytes)
PY
fi

echo "Generated ICNS icon: $OUT_ICNS"
