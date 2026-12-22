use crc32fast::Hasher;
use lzma_rust2::{Lzma2Options, Lzma2Reader, Lzma2Writer, Lzma2WriterMt};
use std::collections::HashSet;
use std::fs::{self, File};
use std::io::{self, BufReader, BufWriter, Read, Seek, SeekFrom, Write};
use std::path::{Component, Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::thread;
use std::time::Duration;
use zip::ZipArchive;

pub const SFX_MAGIC: [u8; 8] = *b"HKRINST1";
pub const SFX_VERSION_ZIP: u32 = 1;
pub const SFX_VERSION_LZMA2: u32 = 2;
pub const SFX_VERSION: u32 = SFX_VERSION_LZMA2;
pub const SFX_FOOTER_SIZE: usize = 40;

const SOLID_STREAM_MAGIC: [u8; 8] = *b"HKRSOLID";
const EMBEDDED_ICON_PNG: &[u8] = include_bytes!("../../../../src/main/resources/icons/hikaria.png");
const STREAM_BUF_SIZE: usize = 256 * 1024;
const MANAGED_SUBDIRS: [&str; 2] = ["app", "runtime"];
static TMP_COUNTER: AtomicU64 = AtomicU64::new(1);

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct SfxFooter {
    pub magic: [u8; 8],
    pub version: u32,
    pub flags: u32,
    pub payload_offset: u64,
    pub payload_len: u64,
    pub payload_crc32: u32,
    /// v1 (ZIP): 0; v2 (Solid LZMA2): dictionary size in bytes.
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
        if version != SFX_VERSION_ZIP && version != SFX_VERSION_LZMA2 {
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

#[derive(Debug, Clone, Copy)]
pub enum ExtractProgress<'a> {
    Verifying {
        done: u64,
        total: u64,
    },
    Extracting {
        entry: &'a str,
        done: u64,
        total: u64,
    },
}

/// 零拷贝文件区间读取器，使解压器可以直接流式读取内嵌负载而无需将数百 MB 全部加载进内存。
struct BoundedFileReader {
    file: File,
    start: u64,
    len: u64,
    pos: u64,
}

impl BoundedFileReader {
    fn new(mut file: File, start: u64, len: u64) -> io::Result<Self> {
        file.seek(SeekFrom::Start(start))?;
        Ok(Self {
            file,
            start,
            len,
            pos: 0,
        })
    }
}

impl Read for BoundedFileReader {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        if self.pos >= self.len {
            return Ok(0);
        }
        let max_to_read = (self.len - self.pos).min(buf.len() as u64) as usize;
        let read_bytes = self.file.read(&mut buf[..max_to_read])?;
        self.pos = self.pos.saturating_add(read_bytes as u64);
        Ok(read_bytes)
    }
}

impl Seek for BoundedFileReader {
    fn seek(&mut self, style: SeekFrom) -> io::Result<u64> {
        let target: i128 = match style {
            SeekFrom::Start(off) => off as i128,
            SeekFrom::End(off) => self.len as i128 + off as i128,
            SeekFrom::Current(off) => self.pos as i128 + off as i128,
        };
        if target < 0 {
            return Err(io::Error::new(
                io::ErrorKind::InvalidInput,
                "cannot seek before start of SFX payload",
            ));
        }
        let new_pos = target as u64;
        let clamped_file_off = self
            .start
            .checked_add(new_pos.min(self.len))
            .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidInput, "seek offset overflow"))?;
        self.file.seek(SeekFrom::Start(clamped_file_off))?;
        self.pos = new_pos;
        Ok(self.pos)
    }
}

/// 边写入文件边统计字节数与 CRC32，打包阶段也无需将整个压缩负载缓存在内存中。
struct CountingCrcWriter<W: Write> {
    inner: W,
    hasher: Hasher,
    bytes_written: u64,
}

impl<W: Write> CountingCrcWriter<W> {
    fn new(inner: W) -> Self {
        Self {
            inner,
            hasher: Hasher::new(),
            bytes_written: 0,
        }
    }

    fn into_parts(self) -> (W, u64, u32) {
        (self.inner, self.bytes_written, self.hasher.finalize())
    }
}

impl<W: Write> Write for CountingCrcWriter<W> {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        let n = self.inner.write(buf)?;
        self.hasher.update(&buf[..n]);
        self.bytes_written = self.bytes_written.saturating_add(n as u64);
        Ok(n)
    }

    fn flush(&mut self) -> io::Result<()> {
        self.inner.flush()
    }
}

pub fn read_sfx_footer(exe_path: &Path) -> io::Result<Option<SfxFooter>> {
    let mut file = File::open(to_io_path(exe_path))?;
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

/// 将 `app_dir` 打包为固实 LZMA2 SFX 安装程序（`SFX_VERSION_LZMA2 = 2`）。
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

    let mut files = Vec::new();
    collect_files_sorted(app_dir, app_dir, &mut files)?;
    // 按扩展名分组排序，使同类二进制（DLL/EXE/JAR/文本）紧邻，显著提升固实 LZMA2 压缩率
    files.sort_by(|a, b| {
        let ext_a = Path::new(&a.0)
            .extension()
            .and_then(|e| e.to_str())
            .unwrap_or("")
            .to_ascii_lowercase();
        let ext_b = Path::new(&b.0)
            .extension()
            .and_then(|e| e.to_str())
            .unwrap_or("")
            .to_ascii_lowercase();
        ext_a.cmp(&ext_b).then_with(|| a.0.cmp(&b.0))
    });

    let mut total_uncompressed = 0u64;
    let mut sized_files: Vec<(String, PathBuf, u64)> = Vec::with_capacity(files.len());
    for (rel, abs) in files {
        let len = fs::metadata(&abs)?.len();
        total_uncompressed = total_uncompressed.saturating_add(len);
        sized_files.push((rel, abs, len));
    }

    let mut out = BufWriter::with_capacity(STREAM_BUF_SIZE, File::create(output_path)?);
    out.write_all(&stub_bytes)?;
    out.flush()?;

    let counting = CountingCrcWriter::new(out);
    let dict_size: u32;
    let counting = if total_uncompressed <= 1024 * 1024 {
        let mut opts = Lzma2Options::with_preset(3);
        opts.lzma_options.dict_size = 256 * 1024;
        dict_size = opts.lzma_options.dict_size;
        let mut writer = Lzma2Writer::new(counting, opts);
        write_solid_stream(&mut writer, &sized_files, total_uncompressed)?;
        writer.finish()?
    } else {
        let mut opts = Lzma2Options::with_preset(6);
        opts.lzma_options.dict_size = 16 << 20; // 16 MiB 字典：高压缩率且解压内存占用低
        opts.chunk_size = std::num::NonZeroU64::new((opts.lzma_options.dict_size as u64) * 3);
        dict_size = opts.lzma_options.dict_size;
        let workers = thread::available_parallelism()
            .map(|n| n.get() as u32)
            .unwrap_or(4)
            .clamp(1, 8);
        let mut writer = Lzma2WriterMt::new(counting, opts, workers)?;
        write_solid_stream(&mut writer, &sized_files, total_uncompressed)?;
        writer.finish()?
    };

    let (mut out, payload_len, payload_crc32) = counting.into_parts();
    let footer = SfxFooter {
        magic: SFX_MAGIC,
        version: SFX_VERSION_LZMA2,
        flags: 0,
        payload_offset,
        payload_len,
        payload_crc32,
        reserved: dict_size,
    };
    out.write_all(&footer.encode())?;
    out.flush()?;

    Ok(PackSummary {
        payload_offset,
        payload_len,
        payload_crc32,
        total_bytes: payload_offset + payload_len + SFX_FOOTER_SIZE as u64,
        file_count: sized_files.len(),
    })
}

fn write_solid_stream<W: Write>(
    writer: &mut W,
    files: &[(String, PathBuf, u64)],
    total_uncompressed: u64,
) -> io::Result<()> {
    writer.write_all(&SOLID_STREAM_MAGIC)?;
    writer.write_all(&(files.len() as u32).to_le_bytes())?;
    writer.write_all(&total_uncompressed.to_le_bytes())?;
    for (rel, abs, len) in files {
        let path_bytes = rel.as_bytes();
        writer.write_all(&(path_bytes.len() as u32).to_le_bytes())?;
        writer.write_all(path_bytes)?;
        writer.write_all(&len.to_le_bytes())?;
        let mut src = BufReader::with_capacity(64 * 1024, File::open(abs)?);
        let copied = io::copy(&mut src, writer)?;
        if copied != *len {
            return Err(io::Error::new(
                io::ErrorKind::UnexpectedEof,
                format!("file size changed while packing: {}", abs.display()),
            ));
        }
    }
    writer.flush()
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
    extract_sfx_payload_with_hooks(
        exe_path,
        target_dir,
        |_| Ok(()),
        |event| {
            if let ExtractProgress::Extracting { entry, done, total } = event {
                on_progress(entry, done, total);
            }
        },
    )
}

pub fn extract_sfx_payload_with_hooks<FS, FE>(
    exe_path: &Path,
    target_dir: &Path,
    check_space: FS,
    mut on_event: FE,
) -> io::Result<ExtractSummary>
where
    FS: FnOnce(u64) -> io::Result<()>,
    FE: FnMut(ExtractProgress<'_>),
{
    let footer = read_sfx_footer(exe_path)?.ok_or_else(|| {
        io::Error::new(
            io::ErrorKind::InvalidData,
            "安装包数据缺失（未检测到内嵌应用负载）",
        )
    })?;

    // 1. 流式校验 CRC32，避免一次性在内存中分配数百 MB 缓冲区
    {
        let mut file = File::open(to_io_path(exe_path))?;
        file.seek(SeekFrom::Start(footer.payload_offset))?;
        let mut hasher = Hasher::new();
        let mut buf = vec![0u8; STREAM_BUF_SIZE];
        let mut remaining = footer.payload_len;
        let mut verified = 0u64;
        while remaining > 0 {
            let to_read = (remaining as usize).min(buf.len());
            file.read_exact(&mut buf[..to_read])?;
            hasher.update(&buf[..to_read]);
            remaining -= to_read as u64;
            verified += to_read as u64;
            on_event(ExtractProgress::Verifying {
                done: verified,
                total: footer.payload_len.max(1),
            });
        }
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
    }

    match footer.version {
        SFX_VERSION_LZMA2 => {
            extract_solid_lzma2_payload(exe_path, footer, target_dir, check_space, on_event)
        }
        SFX_VERSION_ZIP => {
            extract_legacy_zip_payload(exe_path, footer, target_dir, check_space, on_event)
        }
        other => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            format!("unsupported SFX version: {other}"),
        )),
    }
}

fn validate_safe_rel_path(rel_str: &str) -> io::Result<PathBuf> {
    if rel_str.is_empty()
        || rel_str.contains('\0')
        || rel_str.contains('\\')
        || rel_str.starts_with('/')
    {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            format!("unsafe archive entry path: {rel_str}"),
        ));
    }
    let mut out = PathBuf::new();
    for seg in rel_str.split('/') {
        if seg.is_empty() || seg == "." || seg == ".." || seg.contains(':') {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                format!("unsafe archive entry path: {rel_str}"),
            ));
        }
        out.push(seg);
    }
    if out.as_os_str().is_empty() {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            format!("unsafe archive entry path: {rel_str}"),
        ));
    }
    Ok(out)
}

fn read_u32_le<R: Read>(r: &mut R) -> io::Result<u32> {
    let mut b = [0u8; 4];
    r.read_exact(&mut b)?;
    Ok(u32::from_le_bytes(b))
}

fn read_u64_le<R: Read>(r: &mut R) -> io::Result<u64> {
    let mut b = [0u8; 8];
    r.read_exact(&mut b)?;
    Ok(u64::from_le_bytes(b))
}

fn extract_solid_lzma2_payload<FS, FE>(
    exe_path: &Path,
    footer: SfxFooter,
    target_dir: &Path,
    check_space: FS,
    mut on_event: FE,
) -> io::Result<ExtractSummary>
where
    FS: FnOnce(u64) -> io::Result<()>,
    FE: FnMut(ExtractProgress<'_>),
{
    let file = File::open(to_io_path(exe_path))?;
    let bounded = BoundedFileReader::new(file, footer.payload_offset, footer.payload_len)?;
    let dict_size = if footer.reserved >= 4096 {
        footer.reserved
    } else {
        16 << 20
    };
    let mut decoder = Lzma2Reader::new(BufReader::with_capacity(64 * 1024, bounded), dict_size, None);

    let mut magic = [0u8; 8];
    decoder.read_exact(&mut magic)?;
    if magic != SOLID_STREAM_MAGIC {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "invalid solid LZMA2 stream header",
        ));
    }
    let file_count = read_u32_le(&mut decoder)? as usize;
    let total_uncompressed = read_u64_le(&mut decoder)?;

    let required_bytes = total_uncompressed
        .saturating_add(footer.payload_offset)
        .saturating_add(16 * 1024 * 1024);
    check_space(required_bytes)?;

    create_dir_all_resilient(target_dir)?;

    let mut expected_rel_files: HashSet<String> = HashSet::with_capacity(file_count);
    let mut extracted_bytes = 0u64;
    let mut extracted_files = 0usize;

    for _ in 0..file_count {
        let path_len = read_u32_le(&mut decoder)? as usize;
        if path_len == 0 || path_len > 4096 {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "invalid archive path length",
            ));
        }
        let mut path_bytes = vec![0u8; path_len];
        decoder.read_exact(&mut path_bytes)?;
        let entry_name = String::from_utf8(path_bytes).map_err(|_| {
            io::Error::new(io::ErrorKind::InvalidData, "non-UTF8 archive entry path")
        })?;
        let rel = validate_safe_rel_path(&entry_name)?;
        let file_len = read_u64_le(&mut decoder)?;

        expected_rel_files.insert(normalize_rel_key(&rel));
        let out_path = target_dir.join(&rel);
        let mut limited = (&mut decoder).take(file_len);
        let copied = write_stream_resilient(&mut limited, &out_path).map_err(|e| {
            io::Error::new(e.kind(), format!("写入文件 {} 失败: {}", entry_name, e))
        })?;
        if copied != file_len {
            return Err(io::Error::new(
                io::ErrorKind::UnexpectedEof,
                format!("解压文件 {} 时数据提前结束", entry_name),
            ));
        }
        extracted_bytes = extracted_bytes.saturating_add(copied);
        extracted_files += 1;
        on_event(ExtractProgress::Extracting {
            entry: &entry_name,
            done: extracted_bytes,
            total: total_uncompressed.max(1),
        });
    }

    cleanup_stale_managed_files(target_dir, &expected_rel_files);

    Ok(ExtractSummary {
        payload_offset: footer.payload_offset,
        file_count: extracted_files,
        total_bytes: extracted_bytes,
    })
}

fn extract_legacy_zip_payload<FS, FE>(
    exe_path: &Path,
    footer: SfxFooter,
    target_dir: &Path,
    check_space: FS,
    mut on_event: FE,
) -> io::Result<ExtractSummary>
where
    FS: FnOnce(u64) -> io::Result<()>,
    FE: FnMut(ExtractProgress<'_>),
{
    let file = File::open(to_io_path(exe_path))?;
    let bounded = BoundedFileReader::new(file, footer.payload_offset, footer.payload_len)?;
    let mut archive = ZipArchive::new(BufReader::with_capacity(64 * 1024, bounded))
        .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;

    let mut total_uncompressed = 0u64;
    let mut expected_rel_files: HashSet<String> = HashSet::with_capacity(archive.len());
    for i in 0..archive.len() {
        let entry = archive
            .by_index_raw(i)
            .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
        let Some(rel) = entry.enclosed_name() else {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                format!("unsafe zip entry path: {}", entry.name()),
            ));
        };
        if !entry.is_dir() {
            total_uncompressed = total_uncompressed.saturating_add(entry.size());
            expected_rel_files.insert(normalize_rel_key(&rel));
        }
    }

    let required_bytes = total_uncompressed
        .saturating_add(footer.payload_offset)
        .saturating_add(16 * 1024 * 1024);
    check_space(required_bytes)?;

    create_dir_all_resilient(target_dir)?;

    let mut extracted_bytes = 0u64;
    let mut extracted_files = 0usize;
    for i in 0..archive.len() {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
        let rel = entry
            .enclosed_name()
            .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidData, "unsafe zip path"))?;
        let out_path = target_dir.join(&rel);
        let entry_name = entry.name().to_string();
        if entry.is_dir() {
            create_dir_all_resilient(&out_path)?;
        } else {
            let copied = write_stream_resilient(&mut entry, &out_path).map_err(|e| {
                io::Error::new(e.kind(), format!("写入文件 {} 失败: {}", entry_name, e))
            })?;
            extracted_bytes = extracted_bytes.saturating_add(copied);
            extracted_files += 1;
            on_event(ExtractProgress::Extracting {
                entry: &entry_name,
                done: extracted_bytes,
                total: total_uncompressed.max(1),
            });
        }
    }

    cleanup_stale_managed_files(target_dir, &expected_rel_files);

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
    let mut src = BufReader::new(File::open(to_io_path(exe_path))?);
    let mut limited = src.by_ref().take(payload_offset);
    let written = write_stream_resilient(&mut limited, dest_path)?;
    if written != payload_offset {
        let _ = fs::remove_file(to_io_path(dest_path));
        return Err(io::Error::new(
            io::ErrorKind::UnexpectedEof,
            "failed to write complete uninstaller stub",
        ));
    }
    Ok(())
}

/// 写入流到同目录临时文件，再通过重试与占用退避替换目标文件。
pub fn write_stream_resilient<R: Read>(reader: &mut R, dest_path: &Path) -> io::Result<u64> {
    if let Some(parent) = dest_path.parent() {
        create_dir_all_resilient(parent)?;
    }

    let io_dest = to_io_path(dest_path);
    if let Ok(meta) = fs::symlink_metadata(&io_dest) {
        if meta.is_dir() {
            fs::remove_dir_all(&io_dest)?;
        } else if meta.permissions().readonly() {
            let mut perms = meta.permissions();
            perms.set_readonly(false);
            let _ = fs::set_permissions(&io_dest, perms);
        }
    }

    let tmp_path = make_sibling_temp_path(dest_path, "hikaria_tmp");
    let io_tmp = to_io_path(&tmp_path);

    let write_res = (|| -> io::Result<u64> {
        let file = retry_io(|| File::create(&io_tmp))?;
        let mut dst = BufWriter::with_capacity(64 * 1024, file);
        let copied = io::copy(reader, &mut dst)?;
        dst.flush()?;
        Ok(copied)
    })();

    let copied = match write_res {
        Ok(n) => n,
        Err(err) => {
            let _ = fs::remove_file(&io_tmp);
            return Err(err);
        }
    };

    if let Err(err) = replace_file_resilient(&tmp_path, dest_path) {
        let _ = fs::remove_file(&io_tmp);
        return Err(err);
    }

    Ok(copied)
}

pub fn create_dir_all_resilient(dir: &Path) -> io::Result<()> {
    let io_dir = to_io_path(dir);
    retry_io(|| {
        if let Ok(meta) = fs::symlink_metadata(&io_dir) {
            if meta.is_file() {
                let _ = clear_readonly(&io_dir);
                fs::remove_file(&io_dir)?;
            }
        }
        fs::create_dir_all(&io_dir)
    })
}

pub fn clear_readonly(path: &Path) -> io::Result<()> {
    let meta = fs::symlink_metadata(path)?;
    let mut perms = meta.permissions();
    if perms.readonly() {
        perms.set_readonly(false);
        fs::set_permissions(path, perms)?;
    }
    Ok(())
}

fn make_sibling_temp_path(dest_path: &Path, tag: &str) -> PathBuf {
    let pid = std::process::id();
    let seq = TMP_COUNTER.fetch_add(1, Ordering::Relaxed);
    let file_name = dest_path
        .file_name()
        .map(|n| n.to_string_lossy().into_owned())
        .unwrap_or_else(|| "file".to_string());
    let tmp_name = format!(".{file_name}.{tag}.{pid}.{seq}");
    match dest_path.parent() {
        Some(parent) => parent.join(tmp_name),
        None => PathBuf::from(tmp_name),
    }
}

fn is_retryable_windows_io_error(err: &io::Error) -> bool {
    if matches!(
        err.kind(),
        io::ErrorKind::PermissionDenied | io::ErrorKind::WouldBlock | io::ErrorKind::Interrupted
    ) {
        return true;
    }
    matches!(err.raw_os_error(), Some(5 | 32 | 33 | 1224))
}

fn retry_io<T, F>(mut op: F) -> io::Result<T>
where
    F: FnMut() -> io::Result<T>,
{
    const DELAYS_MS: [u64; 12] = [30, 50, 80, 120, 160, 220, 300, 400, 500, 600, 700, 800];
    let mut attempt = 0usize;
    loop {
        match op() {
            Ok(val) => return Ok(val),
            Err(err) if attempt < DELAYS_MS.len() && is_retryable_windows_io_error(&err) => {
                thread::sleep(Duration::from_millis(DELAYS_MS[attempt]));
                attempt += 1;
            }
            Err(err) => return Err(err),
        }
    }
}

fn replace_file_resilient(tmp_path: &Path, dest_path: &Path) -> io::Result<()> {
    let io_tmp = to_io_path(tmp_path);
    let io_dest = to_io_path(dest_path);

    let first_attempt = retry_io(|| {
        let _ = clear_readonly(&io_dest);
        replace_file_atomic(&io_tmp, &io_dest)
    });

    match first_attempt {
        Ok(()) => Ok(()),
        Err(err) if is_retryable_windows_io_error(&err) && io_dest.exists() => {
            // Windows 允许对被资源管理器/杀毒软件映射的旧 EXE/DLL 先改名让位，再把新文件放入原位
            let displaced = make_sibling_temp_path(dest_path, "hikaria_old");
            let io_displaced = to_io_path(&displaced);
            let _ = clear_readonly(&io_dest);
            if replace_file_atomic(&io_dest, &io_displaced).is_ok() {
                if let Err(move_new_err) = retry_io(|| replace_file_atomic(&io_tmp, &io_dest)) {
                    let _ = replace_file_atomic(&io_displaced, &io_dest);
                    return Err(move_new_err);
                }
                if fs::remove_file(&io_displaced).is_err() {
                    schedule_delete_on_reboot(&io_displaced);
                }
                return Ok(());
            }
            Err(err)
        }
        Err(err) => Err(err),
    }
}

#[cfg(windows)]
fn replace_file_atomic(src: &Path, dst: &Path) -> io::Result<()> {
    use std::os::windows::ffi::OsStrExt;
    use windows::core::PCWSTR;
    use windows::Win32::Storage::FileSystem::{
        MoveFileExW, MOVEFILE_REPLACE_EXISTING, MOVEFILE_WRITE_THROUGH,
    };

    let src_w: Vec<u16> = src.as_os_str().encode_wide().chain(Some(0)).collect();
    let dst_w: Vec<u16> = dst.as_os_str().encode_wide().chain(Some(0)).collect();
    unsafe {
        MoveFileExW(
            PCWSTR(src_w.as_ptr()),
            PCWSTR(dst_w.as_ptr()),
            MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH,
        )
        .map_err(|_| io::Error::last_os_error())
    }
}

#[cfg(not(windows))]
fn replace_file_atomic(src: &Path, dst: &Path) -> io::Result<()> {
    fs::rename(src, dst)
}

#[cfg(windows)]
fn schedule_delete_on_reboot(path: &Path) {
    use std::os::windows::ffi::OsStrExt;
    use windows::core::PCWSTR;
    use windows::Win32::Storage::FileSystem::{MoveFileExW, MOVEFILE_DELAY_UNTIL_REBOOT};

    let path_w: Vec<u16> = path.as_os_str().encode_wide().chain(Some(0)).collect();
    unsafe {
        let _ = MoveFileExW(
            PCWSTR(path_w.as_ptr()),
            PCWSTR::null(),
            MOVEFILE_DELAY_UNTIL_REBOOT,
        );
    }
}

#[cfg(not(windows))]
fn schedule_delete_on_reboot(_path: &Path) {}

/// 为超长 Windows 路径透明补上 `\\?\` 扩展前缀，避免触发 260 字符 `MAX_PATH` 错误。
#[cfg(windows)]
pub fn to_io_path(path: &Path) -> PathBuf {
    use std::os::windows::ffi::OsStrExt;
    let raw = path.as_os_str();
    let utf16_len = raw.encode_wide().count();
    if utf16_len < 240 || !path.is_absolute() {
        return path.to_path_buf();
    }
    let s = path.to_string_lossy();
    if s.starts_with(r"\\?\") || s.starts_with(r"\\.\") {
        return path.to_path_buf();
    }
    let mut normalized = PathBuf::new();
    for comp in path.components() {
        match comp {
            Component::CurDir => {}
            Component::ParentDir => {
                normalized.pop();
            }
            other => normalized.push(other.as_os_str()),
        }
    }
    let norm_str = normalized.to_string_lossy().replace('/', "\\");
    if let Some(unc_rest) = norm_str.strip_prefix(r"\\") {
        PathBuf::from(format!(r"\\?\UNC\{unc_rest}"))
    } else {
        PathBuf::from(format!(r"\\?\{norm_str}"))
    }
}

#[cfg(not(windows))]
pub fn to_io_path(path: &Path) -> PathBuf {
    path.to_path_buf()
}

fn normalize_rel_key(rel: &Path) -> String {
    rel.components()
        .filter_map(|c| match c {
            Component::Normal(s) => Some(s.to_string_lossy().to_ascii_lowercase()),
            _ => None,
        })
        .collect::<Vec<_>>()
        .join("/")
}

fn cleanup_stale_managed_files(target_dir: &Path, expected_rel_files: &HashSet<String>) {
    if let Ok(entries) = fs::read_dir(to_io_path(target_dir)) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().into_owned();
            if name.contains(".hikaria_tmp.") || name.contains(".hikaria_old.") {
                let p = entry.path();
                let _ = clear_readonly(&p);
                let _ = fs::remove_file(&p);
            }
        }
    }

    for sub in MANAGED_SUBDIRS {
        let sub_dir = target_dir.join(sub);
        if sub_dir.is_dir() {
            prune_stale_in_dir(&sub_dir, Path::new(sub), expected_rel_files);
        }
    }
}

fn prune_stale_in_dir(
    current: &Path,
    rel_prefix: &Path,
    expected_rel_files: &HashSet<String>,
) {
    let Ok(entries) = fs::read_dir(to_io_path(current)) else {
        return;
    };
    for entry in entries.flatten() {
        let file_name = entry.file_name();
        let path = current.join(&file_name);
        let rel = rel_prefix.join(&file_name);
        let io_p = to_io_path(&path);
        let Ok(meta) = fs::symlink_metadata(&io_p) else {
            continue;
        };
        if meta.is_dir() {
            prune_stale_in_dir(&path, &rel, expected_rel_files);
            let _ = fs::remove_dir(&io_p);
        } else if meta.is_file() {
            let key = normalize_rel_key(&rel);
            if !expected_rel_files.contains(&key) {
                let _ = clear_readonly(&io_p);
                let _ = fs::remove_file(&io_p);
            }
        }
    }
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
