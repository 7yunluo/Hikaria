use std::path::PathBuf;

pub const APP_DISPLAY_NAME: &str = "Hikaria 琉光";
pub const APP_PUBLISHER: &str = "7yunluo";
pub const APP_VERSION: &str = env!("CARGO_PKG_VERSION");
pub const EXE_NAME: &str = "Hikaria.exe";
pub const UNINSTALL_EXE_NAME: &str = "Uninstall.exe";
pub const SHORTCUT_NAME: &str = "Hikaria 琉光.lnk";
pub const UNINSTALL_REG_SUBKEY: &str =
    "Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\HikariaDesktop";
pub const RUN_REG_SUBKEY: &str = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
pub const STARTUP_APPROVED_RUN_REG_SUBKEY: &str =
    "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run";
pub const RUN_VALUE_NAME: &str = "HikariaDesktop";
pub const STARTUP_APPROVED_ENABLED_BYTES: [u8; 12] = [0x02, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CliOptions {
    pub uninstall: bool,
    pub silent: bool,
    pub remove_data: bool,
    pub auto_install: bool,
    pub create_desktop_shortcut: bool,
    pub create_start_menu: bool,
    /// `None` 表示沿用系统中已有的开机自启配置（首次安装默认为关闭）；`Some(v)` 表示显式指定开关。
    pub auto_start: Option<bool>,
    pub custom_dir: Option<PathBuf>,
}

impl Default for CliOptions {
    fn default() -> Self {
        Self {
            uninstall: false,
            silent: false,
            remove_data: false,
            auto_install: false,
            create_desktop_shortcut: true,
            create_start_menu: true,
            auto_start: None,
            custom_dir: None,
        }
    }
}

pub fn parse_cli_args<I, S>(args: I) -> CliOptions
where
    I: IntoIterator<Item = S>,
    S: AsRef<str>,
{
    let mut opts = CliOptions::default();
    let mut iter = args.into_iter().skip(1);
    while let Some(raw) = iter.next() {
        let arg = raw.as_ref().trim();
        let lower = arg.to_ascii_lowercase();
        if lower == "--uninstall" || lower == "/uninstall" {
            opts.uninstall = true;
        } else if lower == "--silent" || lower == "/s" || lower == "-s" {
            opts.silent = true;
        } else if lower == "--remove-data" || lower == "/removedata" {
            opts.remove_data = true;
        } else if lower == "--auto-install" {
            opts.auto_install = true;
        } else if lower == "--no-desktop" {
            opts.create_desktop_shortcut = false;
        } else if lower == "--no-start-menu" {
            opts.create_start_menu = false;
        } else if lower == "--auto-start" {
            opts.auto_start = Some(true);
        } else if lower == "--no-auto-start" {
            opts.auto_start = Some(false);
        } else if let Some(rest) = arg.strip_prefix("--dir=") {
            let trimmed = rest.trim().trim_matches('"').trim();
            if !trimmed.is_empty() {
                opts.custom_dir = Some(PathBuf::from(trimmed));
            }
        } else if lower == "--dir" {
            if let Some(next_arg) = iter.next() {
                let trimmed = next_arg.as_ref().trim().trim_matches('"').trim();
                if !trimmed.is_empty() {
                    opts.custom_dir = Some(PathBuf::from(trimmed));
                }
            }
        }
    }
    opts
}

pub fn strip_extended_path_prefix(path: &std::path::Path) -> String {
    let raw = path.to_string_lossy().replace('/', "\\");
    if let Some(unc) = raw.strip_prefix(r"\\?\UNC\") {
        format!(r"\\{unc}")
    } else if let Some(stripped) = raw.strip_prefix(r"\\?\") {
        stripped.to_string()
    } else {
        raw
    }
}

pub fn format_run_command(exe_path: &std::path::Path) -> String {
    format!("\"{}\"", strip_extended_path_prefix(exe_path))
}

/// Windows `StartupApproved\Run` 二进制值的首字节为偶数（如 `0x02`/`0x06`）或无记录时表示允许启动，
/// 为奇数（如 `0x03`/`0x07`）表示已在任务管理器或系统设置中被禁用。
pub fn is_startup_approved_enabled(bytes: &[u8]) -> bool {
    bytes.first().map_or(true, |first| (first & 0x01) == 0)
}

pub fn extract_exe_path_from_run_command(cmd: &str) -> Option<String> {
    let trimmed = cmd.trim();
    if trimmed.is_empty() {
        return None;
    }
    if let Some(rest) = trimmed.strip_prefix('"') {
        let end = rest.find('"')?;
        let path = rest[..end].trim();
        return (!path.is_empty()).then(|| path.to_string());
    }
    if trimmed.to_ascii_lowercase().ends_with(".exe") {
        return Some(trimmed.to_string());
    }
    let lower = trimmed.to_ascii_lowercase();
    if let Some(idx) = lower.find(".exe") {
        let end = idx + 4;
        let next = trimmed.as_bytes().get(end).copied();
        if next.is_none() || next.is_some_and(|b| b.is_ascii_whitespace()) {
            let path = trimmed[..end].trim();
            if !path.is_empty() {
                return Some(path.to_string());
            }
        }
    }
    trimmed
        .split_whitespace()
        .next()
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

pub fn normalize_picked_install_dir(picked: PathBuf) -> PathBuf {
    let ends_with_hikaria = picked
        .file_name()
        .and_then(|n| n.to_str())
        .is_some_and(|n| n.eq_ignore_ascii_case("Hikaria"));
    if ends_with_hikaria {
        picked
    } else {
        picked.join("Hikaria")
    }
}

pub fn validate_install_dir(dir: &std::path::Path) -> Result<(), String> {
    let raw = dir.to_string_lossy();
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("安装目录不能为空，请选择有效的目标文件夹。".to_string());
    }
    // Reject bare drive roots such as "C:\" or "D:"
    let normalized_slash = trimmed.replace('/', "\\");
    let without_trailing = normalized_slash.trim_end_matches('\\');
    if without_trailing.len() <= 2 && without_trailing.ends_with(':') {
        return Err("不能直接安装到磁盘根目录，请选择子文件夹（例如 D:\\Hikaria）。".to_string());
    }
    // Reject Windows system root directory directly
    if let Ok(win_dir) = std::env::var("SystemRoot") {
        let win_norm = win_dir.replace('/', "\\").trim_end_matches('\\').to_ascii_lowercase();
        let target_norm = without_trailing.to_ascii_lowercase();
        if !win_norm.is_empty()
            && (target_norm == win_norm || target_norm.starts_with(&format!("{win_norm}\\")))
        {
            return Err("不能将应用程序安装到 Windows 系统目录中，请选择其他目录。".to_string());
        }
    }
    Ok(())
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct InstallOptions {
    pub install_dir: PathBuf,
    pub create_desktop_shortcut: bool,
    pub create_start_menu: bool,
    pub auto_start: bool,
    pub launch_after_install: bool,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct RgbaColor {
    pub r: f32,
    pub g: f32,
    pub b: f32,
    pub a: f32,
}

impl RgbaColor {
    pub const fn rgba(r: u8, g: u8, b: u8, a: f32) -> Self {
        Self {
            r: r as f32 / 255.0,
            g: g as f32 / 255.0,
            b: b as f32 / 255.0,
            a,
        }
    }

    pub const fn rgb(r: u8, g: u8, b: u8) -> Self {
        Self::rgba(r, g, b, 1.0)
    }
}

/// 与客户端 `LiuliAppearance.kt` 对齐的琉光色彩方案。
#[derive(Debug, Clone, Copy)]
pub struct LiuliThemePalette {
    pub is_dark: bool,
    pub bg: RgbaColor,
    pub window_border: RgbaColor,
    pub aurora_primary: RgbaColor,
    pub aurora_lavender: RgbaColor,
    pub aurora_pink: RgbaColor,
    pub card_bg: RgbaColor,
    pub card_border: RgbaColor,
    pub input_bg: RgbaColor,
    pub input_border: RgbaColor,
    pub brand: RgbaColor,
    pub brand_hover: RgbaColor,
    pub brand_press: RgbaColor,
    pub secondary_bg: RgbaColor,
    pub secondary_hover: RgbaColor,
    pub danger: RgbaColor,
    pub danger_hover: RgbaColor,
    pub text_primary: RgbaColor,
    pub text_secondary: RgbaColor,
    pub text_muted: RgbaColor,
    pub on_brand: RgbaColor,
    pub track_bg: RgbaColor,
    pub checkbox_border: RgbaColor,
    pub success: RgbaColor,
    pub close_hover: RgbaColor,
}

impl LiuliThemePalette {
    pub const fn dark() -> Self {
        Self {
            is_dark: true,
            bg: RgbaColor::rgb(0x11, 0x16, 0x22),
            window_border: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.12),
            aurora_primary: RgbaColor::rgba(0x1D, 0x9B, 0xF0, 0.24),
            aurora_lavender: RgbaColor::rgba(0x8F, 0xA8, 0xFF, 0.18),
            aurora_pink: RgbaColor::rgba(0xE6, 0xA8, 0xF7, 0.14),
            card_bg: RgbaColor::rgba(0x1D, 0x25, 0x36, 0.78),
            card_border: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.10),
            input_bg: RgbaColor::rgba(0x0E, 0x13, 0x1D, 0.72),
            input_border: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.14),
            brand: RgbaColor::rgb(0x1D, 0x9B, 0xF0),
            brand_hover: RgbaColor::rgb(0x38, 0xAC, 0xF7),
            brand_press: RgbaColor::rgb(0x16, 0x82, 0xCC),
            secondary_bg: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.08),
            secondary_hover: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.14),
            danger: RgbaColor::rgb(0xE5, 0x48, 0x4D),
            danger_hover: RgbaColor::rgb(0xF2, 0x5E, 0x62),
            text_primary: RgbaColor::rgb(0xF1, 0xF5, 0xFA),
            text_secondary: RgbaColor::rgb(0xA6, 0xB4, 0xC8),
            text_muted: RgbaColor::rgb(0x74, 0x83, 0x9B),
            on_brand: RgbaColor::rgb(0xFF, 0xFF, 0xFF),
            track_bg: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.10),
            checkbox_border: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.30),
            success: RgbaColor::rgb(0x3D, 0xD6, 0x8C),
            close_hover: RgbaColor::rgba(0xE5, 0x48, 0x4D, 0.88),
        }
    }

    pub const fn light() -> Self {
        Self {
            is_dark: false,
            bg: RgbaColor::rgb(0xF4, 0xF7, 0xFC),
            window_border: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.10),
            aurora_primary: RgbaColor::rgba(0x1D, 0x9B, 0xF0, 0.18),
            aurora_lavender: RgbaColor::rgba(0x8F, 0xA8, 0xFF, 0.16),
            aurora_pink: RgbaColor::rgba(0xE6, 0xA8, 0xF7, 0.14),
            card_bg: RgbaColor::rgba(0xFF, 0xFF, 0xFF, 0.84),
            card_border: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.08),
            input_bg: RgbaColor::rgba(0xEC, 0xF1, 0xF8, 0.90),
            input_border: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.12),
            brand: RgbaColor::rgb(0x1D, 0x9B, 0xF0),
            brand_hover: RgbaColor::rgb(0x11, 0x87, 0xD8),
            brand_press: RgbaColor::rgb(0x0D, 0x6E, 0xB3),
            secondary_bg: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.06),
            secondary_hover: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.11),
            danger: RgbaColor::rgb(0xD9, 0x30, 0x25),
            danger_hover: RgbaColor::rgb(0xC0, 0x26, 0x1C),
            text_primary: RgbaColor::rgb(0x14, 0x1C, 0x2B),
            text_secondary: RgbaColor::rgb(0x4E, 0x5C, 0x73),
            text_muted: RgbaColor::rgb(0x7B, 0x88, 0x9E),
            on_brand: RgbaColor::rgb(0xFF, 0xFF, 0xFF),
            track_bg: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.10),
            checkbox_border: RgbaColor::rgba(0x0F, 0x17, 0x2A, 0.28),
            success: RgbaColor::rgb(0x1A, 0x9E, 0x5C),
            close_hover: RgbaColor::rgba(0xD9, 0x30, 0x25, 0.90),
        }
    }
}
