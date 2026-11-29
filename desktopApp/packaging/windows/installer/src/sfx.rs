use crc32fast::Hasher;
use std::fs::{self, File};
use std::io::{self, BufReader, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::{Path, PathBuf};
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipArchive, ZipWriter};

pub const SFX_MAGIC: [u8; 8] = *b"HKRINST1";
pub const SFX_VERSION: u32 = 1;
pub const SFX_FOOTER_SIZE: usize = 40;

const EMBEDDED_ICON_PNG: &[u8] = include_bytes!("../../../../src/main/resources/icons/hikaria.png");

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct SfxFooter {
    pub magic: [u8; 8],
    pub version: u32,
    pub flags: u32,
    pub payload_offset: u64,
    pub payload_len: u64,
    pub payload_crc32: u32,
    pub reserved: u32,
}

impl SfxFooter {
    pub fn encode(&self) -> [u8; SFX_FOOTER_SIZE] {
        let mut out = [0u8; SFX_FOOTER_SIZE];
        out[0..8].copy_from_slice(&self.magic);
        out[8..12].copy_from_slice(&self.version.to_le_bytes());
        out[12..16].copy_from_slice(&self.flags.to_le_bytes());
        out[16..24].copy_from_slice(&self.payload_offset.to_le_bytes());
        out[24..32].copy_from_slice(&self.payload_len.to_le_bytes());
        out[32..36].copy_from_slice(&self.payload_crc32.to_le_bytes());
        out[36..40].copy_from_slice(&self.reserved.to_le_bytes());
        out
    }

    pub fn decode(bytes: &[u8; SFX_FOOTER_SIZE]) -> io::Result<Self> {
        let mut magic = [0u8; 8];
        magic.copy_from_slice(&bytes[0..8]);
        if magic != SFX_MAGIC {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "invalid SFX footer magic",
            ));
        }
        let version = u32::from_le_bytes(bytes[8..12].try_into().unwrap());
        if version != SFX_VERSION {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                format!("unsupported SFX version: {version}"),
            ));
        }
        Ok(Self {
            magic,
            version,
            flags: u32::from_le_bytes(bytes[12..16].try_into().unwrap()),
            payload_offset: u64::from_le_bytes(bytes[16..24].try_into().unwrap()),
            payload_len: u64::from_le_bytes(bytes[24..32].try_into().unwrap()),
            payload_crc32: u32::from_le_bytes(bytes[32..36].try_into().unwrap()),
            reserved: u32::from_le_bytes(bytes[36..40].try_into().unwrap()),
        })
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct PackSummary {
    pub payload_offset: u64,
    pub payload_len: u64,
    pub payload_crc32: u32,
    pub total_bytes: u64,
    pub file_count: usize,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ExtractSummary {
    pub payload_offset: u64,
    pub file_count: usize,
    pub total_bytes: u64,
}

pub fn read_sfx_footer(exe_path: &Path) -> io::Result<Option<SfxFooter>> {
    let mut file = File::open(exe_path)?;
    let file_len = file.metadata()?.len();
    if file_len < SFX_FOOTER_SIZE as u64 {
        return Ok(None);
    }
    file.seek(SeekFrom::End(-(SFX_FOOTER_SIZE as i64)))?;
    let mut buf = [0u8; SFX_FOOTER_SIZE];
    file.read_exact(&mut buf)?;
    if buf[0..8] != SFX_MAGIC {
        return Ok(None);
    }
    let footer = SfxFooter::decode(&buf)?;
    let expected_end = footer
        .payload_offset
        .checked_add(footer.payload_len)
        .and_then(|v| v.checked_add(SFX_FOOTER_SIZE as u64));
    if footer.payload_len == 0 || expected_end != Some(file_len) {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "corrupted SFX footer bounds",
        ));
    }
    Ok(Some(footer))
}

pub fn pack_directory_to_sfx(
    stub_path: &Path,
    app_dir: &Path,
    output_path: &Path,
) -> io::Result<PackSummary> {
    if !app_dir.is_dir() {
        return Err(io::Error::new(
            io::ErrorKind::NotFound,
            format!("app directory does not exist: {}", app_dir.display()),
        ));
    }
    if let Some(parent) = output_path.parent() {
        if !parent.as_os_str().is_empty() {
            fs::create_dir_all(parent)?;
        }
    }

    let stub_bytes = fs::read(stub_path)?;
    let payload_offset = stub_bytes.len() as u64;

    let mut payload_buf: Vec<u8> = Vec::new();
    let file_count = {
        let cursor = io::Cursor::new(&mut payload_buf);
        let mut zip = ZipWriter::new(cursor);
        let options = SimpleFileOptions::default()
            .compression_method(CompressionMethod::Deflated)
            .compression_level(Some(6));
        let mut files = Vec::new();
        collect_files_sorted(app_dir, app_dir, &mut files)?;
        for (rel, abs) in &files {
            zip.start_file(rel, options)
                .map_err(|e| io::Error::new(io::ErrorKind::Other, e))?;
            let mut src = BufReader::new(File::open(abs)?);
            io::copy(&mut src, &mut zip)?;
        }
        zip.finish()
            .map_err(|e| io::Error::new(io::ErrorKind::Other, e))?;
        files.len()
    };

    let mut hasher = Hasher::new();
    hasher.update(&payload_buf);
    let payload_crc32 = hasher.finalize();
    let payload_len = payload_buf.len() as u64;

    let footer = SfxFooter {
        magic: SFX_MAGIC,
        version: SFX_VERSION,
        flags: 0,
        payload_offset,
        payload_len,
        payload_crc32,
        reserved: 0,
    };

    let mut out = BufWriter::new(File::create(output_path)?);
    out.write_all(&stub_bytes)?;
    out.write_all(&payload_buf)?;
    out.write_all(&footer.encode())?;
    out.flush()?;

    Ok(PackSummary {
        payload_offset,
        payload_len,
        payload_crc32,
        total_bytes: payload_offset + payload_len + SFX_FOOTER_SIZE as u64,
        file_count,
    })
}

fn collect_files_sorted(
    root: &Path,
    current: &Path,
    out: &mut Vec<(String, PathBuf)>,
) -> io::Result<()> {
    let mut entries: Vec<_> = fs::read_dir(current)?.collect::<Result<Vec<_>, _>>()?;
    entries.sort_by_key(|e| e.file_name());
    for entry in entries {
        let path = entry.path();
        if path.is_dir() {
            collect_files_sorted(root, &path, out)?;
        } else if path.is_file() {
            let rel = path
                .strip_prefix(root)
                .map_err(|e| io::Error::new(io::ErrorKind::Other, e))?;
            let rel_str = rel
                .components()
                .map(|c| c.as_os_str().to_string_lossy().into_owned())
                .collect::<Vec<_>>()
                .join("/");
            out.push((rel_str, path));
        }
    }
    Ok(())
}

pub fn extract_sfx_payload<F>(
    exe_path: &Path,
    target_dir: &Path,
    mut on_progress: F,
) -> io::Result<ExtractSummary>
where
    F: FnMut(&str, u64, u64),
{
    let footer = read_sfx_footer(exe_path)?.ok_or_else(|| {
        io::Error::new(
            io::ErrorKind::InvalidData,
            "安装包数据缺失（未检测到内嵌应用负载）",
        )
    })?;

    let mut file = File::open(exe_path)?;
    file.seek(SeekFrom::Start(footer.payload_offset))?;

    let mut payload = vec![0u8; footer.payload_len as usize];
    file.read_exact(&mut payload)?;

    let mut hasher = Hasher::new();
    hasher.update(&payload);
    let actual_crc = hasher.finalize();
    if actual_crc != footer.payload_crc32 {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            format!(
                "安装包校验失败 (CRC32 不匹配: expected={:#010x}, actual={:#010x})",
                footer.payload_crc32, actual_crc
            ),
        ));
    }

    fs::create_dir_all(target_dir)?;

    let mut archive = ZipArchive::new(io::Cursor::new(payload))
        .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;

    let mut total_uncompressed = 0u64;
    for i in 0..archive.len() {
        let entry = archive
            .by_index(i)
            .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
        if entry.enclosed_name().is_none() {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                format!("unsafe zip entry path: {}", entry.name()),
            ));
        }
        if !entry.is_dir() {
            total_uncompressed = total_uncompressed.saturating_add(entry.size());
        }
    }

    let mut extracted_bytes = 0u64;
    let mut extracted_files = 0usize;
    for i in 0..archive.len() {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
        let rel = entry
            .enclosed_name()
            .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidData, "unsafe zip path"))?;
        let out_path = target_dir.join(rel);
        let entry_name = entry.name().to_string();
        if entry.is_dir() {
            fs::create_dir_all(&out_path)?;
        } else {
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent)?;
            }
            let mut dst = BufWriter::new(File::create(&out_path)?);
            let copied = io::copy(&mut entry, &mut dst)?;
            dst.flush()?;
            extracted_bytes = extracted_bytes.saturating_add(copied);
            extracted_files += 1;
            on_progress(&entry_name, extracted_bytes, total_uncompressed.max(1));
        }
    }

    Ok(ExtractSummary {
        payload_offset: footer.payload_offset,
        file_count: extracted_files,
        total_bytes: extracted_bytes,
    })
}

/// 仅复制 PE 存根部分（不包含压缩包正文）到 `<install_dir>\Uninstall.exe`。
pub fn copy_stub_binary(
    exe_path: &Path,
    payload_offset: u64,
    dest_path: &Path,
) -> io::Result<()> {
    if let Some(parent) = dest_path.parent() {
        fs::create_dir_all(parent)?;
    }
    let mut src = BufReader::new(File::open(exe_path)?);
    let mut limited = src.by_ref().take(payload_offset);
    let mut dst = BufWriter::new(File::create(dest_path)?);
    let written = io::copy(&mut limited, &mut dst)?;
    dst.flush()?;
    if written != payload_offset {
        return Err(io::Error::new(
            io::ErrorKind::UnexpectedEof,
            "failed to write complete uninstaller stub",
        ));
    }
    Ok(())
}

/// 解码内嵌 `hikaria.png` 为 Direct2D 预乘 BGRA8 像素数据。
pub fn decode_embedded_icon_premultiplied_bgra() -> Option<(u32, u32, Vec<u8>)> {
    let mut decoder = png::Decoder::new(io::Cursor::new(EMBEDDED_ICON_PNG));
    decoder.set_transformations(png::Transformations::EXPAND | png::Transformations::STRIP_16);
    let mut reader = decoder.read_info().ok()?;
    let buf_size = reader.output_buffer_size()?;
    let mut buf = vec![0u8; buf_size];
    let info = reader.next_frame(&mut buf).ok()?;
    let raw = &buf[..info.buffer_size()];

    let pixel_count = (info.width as usize) * (info.height as usize);
    let mut bgra = Vec::with_capacity(pixel_count * 4);
    match info.color_type {
        png::ColorType::Rgba => {
            for px in raw.chunks_exact(4) {
                let a = px[3] as u16;
                let r = ((px[0] as u16 * a) / 255) as u8;
                let g = ((px[1] as u16 * a) / 255) as u8;
                let b = ((px[2] as u16 * a) / 255) as u8;
                bgra.extend_from_slice(&[b, g, r, px[3]]);
            }
        }
        png::ColorType::Rgb => {
            for px in raw.chunks_exact(3) {
                bgra.extend_from_slice(&[px[2], px[1], px[0], 255]);
            }
        }
        png::ColorType::GrayscaleAlpha => {
            for px in raw.chunks_exact(2) {
                let a = px[1] as u16;
                let v = ((px[0] as u16 * a) / 255) as u8;
                bgra.extend_from_slice(&[v, v, v, px[1]]);
            }
        }
        png::ColorType::Grayscale => {
            for &v in raw {
                bgra.extend_from_slice(&[v, v, v, 255]);
            }
        }
        png::ColorType::Indexed => return None,
    }
    Some((info.width, info.height, bgra))
}
