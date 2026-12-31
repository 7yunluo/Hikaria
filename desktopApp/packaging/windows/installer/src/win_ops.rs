use crate::config::{
    extract_exe_path_from_run_command, format_run_command, is_startup_approved_enabled,
    validate_install_dir, CliOptions, InstallOptions, APP_DISPLAY_NAME, APP_PUBLISHER, APP_VERSION,
    EXE_NAME, RUN_REG_SUBKEY, RUN_VALUE_NAME, SHORTCUT_NAME, STARTUP_APPROVED_ENABLED_BYTES,
    STARTUP_APPROVED_RUN_REG_SUBKEY, UNINSTALL_EXE_NAME, UNINSTALL_REG_SUBKEY,
};
use crate::sfx::{
    clear_readonly, copy_stub_binary, extract_sfx_payload_with_hooks, read_sfx_footer, to_io_path,
    ExtractProgress,
};
use std::ffi::OsStr;
use std::fs::{self, File};
use std::io;
use std::os::windows::ffi::OsStrExt;
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::thread;
use std::time::Duration;
use windows::core::{Interface, HSTRING, PCWSTR, PWSTR};
use windows::Win32::Foundation::{CloseHandle, GetLastError, HANDLE, HWND, MAX_PATH};
use windows::Win32::Security::{GetTokenInformation, TokenElevation, TOKEN_ELEVATION, TOKEN_QUERY};
use windows::Win32::Storage::FileSystem::GetDiskFreeSpaceExW;
use windows::Win32::System::Com::{
    CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize, IPersistFile,
    CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED, COINIT_DISABLE_OLE1DDE,
};
use windows::Win32::System::Diagnostics::ToolHelp::{
    CreateToolhelp32Snapshot, Process32FirstW, Process32NextW, PROCESSENTRY32W, TH32CS_SNAPPROCESS,
};
use windows::Win32::System::Registry::{
    RegCloseKey, RegCreateKeyExW, RegDeleteTreeW, RegDeleteValueW, RegGetValueW, RegOpenKeyExW,
    RegSetValueExW, HKEY, HKEY_CURRENT_USER, KEY_WRITE, REG_BINARY, REG_DWORD,
    REG_OPTION_NON_VOLATILE, REG_SZ, RRF_RT_REG_BINARY, RRF_RT_REG_DWORD, RRF_RT_REG_EXPAND_SZ,
    RRF_RT_REG_SZ,
};
use windows::Win32::System::Threading::{
    GetCurrentProcess, OpenProcess, OpenProcessToken, QueryFullProcessImageNameW, TerminateProcess,
    WaitForSingleObject, CREATE_NO_WINDOW, PROCESS_NAME_WIN32, PROCESS_QUERY_LIMITED_INFORMATION,
    PROCESS_SYNCHRONIZE, PROCESS_TERMINATE,
};
use windows::Win32::UI::Shell::{
    FOLDERID_Desktop, FOLDERID_Programs, FileOpenDialog, IFileOpenDialog, IShellItem, IShellLinkW,
    SHCreateItemFromParsingName, SHGetKnownFolderPath, ShellExecuteW, ShellLink,
    FOS_FORCEFILESYSTEM, FOS_PATHMUSTEXIST, FOS_PICKFOLDERS, KF_FLAG_DEFAULT, SIGDN_FILESYSPATH,
};
use windows::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;

/// STA COM 生命周期守卫，确保线程退出时配对调用 `CoUninitialize`。
pub struct ComGuard {
    initialized: bool,
}

impl ComGuard {
    pub fn init_sta() -> Self {
        let hr = unsafe {
            CoInitializeEx(None, COINIT_APARTMENTTHREADED | COINIT_DISABLE_OLE1DDE)
        };
        Self {
            initialized: hr.is_ok(),
        }
    }
}

impl Drop for ComGuard {
    fn drop(&mut self) {
        if self.initialized {
            unsafe {
                CoUninitialize();
            }
        }
    }
}

#[derive(Debug, Clone)]
pub struct InstallOutcome {
    pub exe_path: PathBuf,
    pub warnings: Vec<String>,
}

#[derive(Debug, Clone)]
pub enum PayloadMode {
    Installer,
    UninstallerOnly,
    Corrupted(String),
}

#[derive(Debug, Clone)]
pub enum DirAccessError {
    NeedsElevation(String),
    Other(String),
}

pub fn to_wide_null(s: &str) -> Vec<u16> {
    OsStr::new(s).encode_wide().chain(Some(0)).collect()
}

pub fn path_to_wide_null(p: &Path) -> Vec<u16> {
    p.as_os_str().encode_wide().chain(Some(0)).collect()
}

pub fn detect_payload_mode() -> PayloadMode {
    let Ok(exe) = std::env::current_exe() else {
        return PayloadMode::UninstallerOnly;
    };
    match read_sfx_footer(&exe) {
        Ok(Some(_)) => PayloadMode::Installer,
        Ok(None) => PayloadMode::UninstallerOnly,
        Err(err) => PayloadMode::Corrupted(format!(
            "安装包数据已损坏或不完整，请重新下载安装包后再试。\n\n详细信息：{err}"
        )),
    }
}

pub fn is_process_elevated() -> bool {
    unsafe {
        let mut token = HANDLE::default();
        if OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY, &mut token).is_err() {
            return false;
        }
        let mut elevation = TOKEN_ELEVATION::default();
        let mut ret_len = 0u32;
        let ok = GetTokenInformation(
            token,
            TokenElevation,
            Some(&mut elevation as *mut TOKEN_ELEVATION as *mut core::ffi::c_void),
            std::mem::size_of::<TOKEN_ELEVATION>() as u32,
            &mut ret_len,
        )
        .is_ok();
        let _ = CloseHandle(token);
        ok && elevation.TokenIsElevated != 0
    }
}

pub fn detect_windows_dark_mode() -> bool {
    unsafe {
        let subkey = to_wide_null("Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize");
        let value_name = to_wide_null("AppsUseLightTheme");
        let mut data: u32 = 1;
        let mut size: u32 = std::mem::size_of::<u32>() as u32;
        let err = RegGetValueW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            PCWSTR(value_name.as_ptr()),
            RRF_RT_REG_DWORD,
            None,
            Some(&mut data as *mut u32 as *mut core::ffi::c_void),
            Some(&mut size),
        );
        if err.is_ok() {
            data == 0
        } else {
            false
        }
    }
}

pub fn read_installed_location() -> Option<PathBuf> {
    unsafe {
        let subkey = to_wide_null(UNINSTALL_REG_SUBKEY);
        let value_name = to_wide_null("InstallLocation");
        let mut buf = vec![0u16; MAX_PATH as usize * 2];
        let mut size = (buf.len() * 2) as u32;
        let err = RegGetValueW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            PCWSTR(value_name.as_ptr()),
            RRF_RT_REG_SZ,
            None,
            Some(buf.as_mut_ptr() as *mut core::ffi::c_void),
            Some(&mut size),
        );
        if err.is_err() {
            return None;
        }
        let len = buf.iter().position(|&c| c == 0).unwrap_or(buf.len());
        let path_str = String::from_utf16_lossy(&buf[..len]);
        let trimmed = path_str.trim();
        if trimmed.is_empty() {
            None
        } else {
            Some(PathBuf::from(trimmed))
        }
    }
}

pub fn read_existing_auto_start_enabled() -> bool {
    unsafe {
        let subkey = to_wide_null(RUN_REG_SUBKEY);
        let value_name = to_wide_null(RUN_VALUE_NAME);
        let mut buf = vec![0u16; MAX_PATH as usize * 4];
        let mut size = (buf.len() * 2) as u32;
        let run_err = RegGetValueW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            PCWSTR(value_name.as_ptr()),
            RRF_RT_REG_SZ | RRF_RT_REG_EXPAND_SZ,
            None,
            Some(buf.as_mut_ptr() as *mut core::ffi::c_void),
            Some(&mut size),
        );
        if run_err.is_err() {
            return false;
        }
        let len = buf.iter().position(|&c| c == 0).unwrap_or(buf.len());
        let raw_cmd = String::from_utf16_lossy(&buf[..len]);
        if extract_exe_path_from_run_command(&raw_cmd).is_none() {
            return false;
        }

        let approved_subkey = to_wide_null(STARTUP_APPROVED_RUN_REG_SUBKEY);
        let mut approved_buf = [0u8; 64];
        let mut approved_size = approved_buf.len() as u32;
        let approved_err = RegGetValueW(
            HKEY_CURRENT_USER,
            PCWSTR(approved_subkey.as_ptr()),
            PCWSTR(value_name.as_ptr()),
            RRF_RT_REG_BINARY,
            None,
            Some(approved_buf.as_mut_ptr() as *mut core::ffi::c_void),
            Some(&mut approved_size),
        );
        if approved_err.is_ok() && approved_size > 0 {
            let valid_len = (approved_size as usize).min(approved_buf.len());
            return is_startup_approved_enabled(&approved_buf[..valid_len]);
        }
        true
    }
}

pub fn default_install_dir() -> PathBuf {
    if let Some(existing) = read_installed_location() {
        return existing;
    }
    if let Some(local) = std::env::var_os("LOCALAPPDATA") {
        return PathBuf::from(local).join("Programs").join("Hikaria");
    }
    if let Some(profile) = std::env::var_os("USERPROFILE") {
        return PathBuf::from(profile)
            .join("AppData")
            .join("Local")
            .join("Programs")
            .join("Hikaria");
    }
    PathBuf::from("C:\\Hikaria")
}

pub fn detect_uninstall_target(cli: &CliOptions) -> PathBuf {
    if let Some(ref custom) = cli.custom_dir {
        return custom.clone();
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(parent) = exe.parent() {
            if parent.join(EXE_NAME).exists() {
                return parent.to_path_buf();
            }
        }
    }
    default_install_dir()
}

fn nearest_existing_dir(path: &Path) -> Option<PathBuf> {
    for ancestor in path.ancestors() {
        if !ancestor.as_os_str().is_empty() && ancestor.is_dir() {
            return Some(ancestor.to_path_buf());
        }
    }
    None
}

pub fn check_dir_writable(target_dir: &Path) -> Result<(), DirAccessError> {
    if let Err(msg) = validate_install_dir(target_dir) {
        return Err(DirAccessError::Other(msg));
    }

    let Some(probe_parent) = nearest_existing_dir(target_dir) else {
        return Err(DirAccessError::Other(format!(
            "目标驱动器或路径不存在：{}，请重新选择有效的安装目录。",
            target_dir.display()
        )));
    };

    let probe_file = probe_parent.join(format!(".hikaria_write_probe_{}", std::process::id()));
    let io_probe = to_io_path(&probe_file);
    match File::create(&io_probe) {
        Ok(f) => {
            drop(f);
            let _ = fs::remove_file(&io_probe);
            Ok(())
        }
        Err(err) => {
            let is_perm = err.kind() == io::ErrorKind::PermissionDenied
                || matches!(err.raw_os_error(), Some(5));
            if is_perm && !is_process_elevated() {
                Err(DirAccessError::NeedsElevation(format!(
                    "安装到 {} 需要管理员权限。",
                    target_dir.display()
                )))
            } else if is_perm {
                Err(DirAccessError::Other(format!(
                    "无法写入目标目录 {}（拒绝访问）。请检查文件夹权限或安全软件拦截，或更换其他安装目录。",
                    target_dir.display()
                )))
            } else {
                Err(DirAccessError::Other(format!(
                    "无法访问安装目录 {}：{err}",
                    target_dir.display()
                )))
            }
        }
    }
}

/// 通过 UAC (`runas`) 以管理员身份重启当前安装程序，并继承当前页面选择的参数自动开始安装。
/// 返回 `Ok(true)` 表示提权进程已启动；`Ok(false)` 表示用户在 UAC 弹窗点了取消。
pub fn relaunch_elevated_for_install(
    owner: HWND,
    options: &InstallOptions,
) -> Result<bool, String> {
    let self_exe = std::env::current_exe().map_err(|e| format!("无法获取安装程序路径: {e}"))?;
    let mut args = Vec::new();
    let dir_escaped = options.install_dir.to_string_lossy().replace('"', "");
    args.push(format!("--dir=\"{dir_escaped}\""));
    args.push("--auto-install".to_string());
    if !options.create_desktop_shortcut {
        args.push("--no-desktop".to_string());
    }
    if !options.create_start_menu {
        args.push("--no-start-menu".to_string());
    }
    if options.auto_start {
        args.push("--auto-start".to_string());
    } else {
        args.push("--no-auto-start".to_string());
    }
    let params = args.join(" ");

    unsafe {
        let verb = to_wide_null("runas");
        let file = path_to_wide_null(&self_exe);
        let params_w = to_wide_null(&params);
        let work_dir = self_exe.parent().map(path_to_wide_null);
        let res = ShellExecuteW(
            Some(owner),
            PCWSTR(verb.as_ptr()),
            PCWSTR(file.as_ptr()),
            PCWSTR(params_w.as_ptr()),
            work_dir
                .as_ref()
                .map_or(PCWSTR::null(), |v| PCWSTR(v.as_ptr())),
            SW_SHOWNORMAL,
        );
        let code = res.0 as isize;
        if code > 32 {
            Ok(true)
        } else {
            let last_err = GetLastError().0;
            if code == 5 || last_err == 1223 {
                // ERROR_CANCELLED (1223) / SE_ERR_ACCESSDENIED (5)
                Ok(false)
            } else {
                Err(format!(
                    "请求管理员权限失败（代码 {code} / os error {last_err}），请右键以管理员身份运行或改选无需权限的目录。"
                ))
            }
        }
    }
}

pub fn check_disk_space(target_dir: &Path, required_bytes: u64) -> io::Result<()> {
    let Some(existing) = nearest_existing_dir(target_dir) else {
        return Err(io::Error::new(
            io::ErrorKind::NotFound,
            format!("目标驱动器不存在：{}", target_dir.display()),
        ));
    };
    let wide = path_to_wide_null(&existing);
    let mut free_available = 0u64;
    let ok = unsafe {
        GetDiskFreeSpaceExW(
            PCWSTR(wide.as_ptr()),
            Some(&mut free_available),
            None,
            None,
        )
        .is_ok()
    };
    if ok && free_available < required_bytes {
        let req_mb = (required_bytes / (1024 * 1024)).max(1);
        let avail_mb = free_available / (1024 * 1024);
        return Err(io::Error::new(
            io::ErrorKind::Other,
            format!(
                "目标磁盘剩余空间不足（约需 {req_mb} MB，当前可用 {avail_mb} MB），请更换安装目录或清理磁盘后重试。"
            ),
        ));
    }
    Ok(())
}

pub fn pick_install_folder(owner: HWND, initial_dir: &Path) -> Option<PathBuf> {
    let _com = ComGuard::init_sta();
    unsafe {
        let dialog: IFileOpenDialog =
            CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER).ok()?;
        let mut opts = dialog.GetOptions().ok()?;
        opts |= FOS_PICKFOLDERS | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST;
        dialog.SetOptions(opts).ok()?;
        let title = HSTRING::from("选择 Hikaria 琉光安装目录");
        let _ = dialog.SetTitle(&title);
        if let Some(start_dir) = nearest_existing_dir(initial_dir) {
            let wide = path_to_wide_null(&start_dir);
            if let Ok(folder_item) =
                SHCreateItemFromParsingName::<PCWSTR, _, IShellItem>(PCWSTR(wide.as_ptr()), None)
            {
                let _ = dialog.SetFolder(&folder_item);
            }
        }
        if dialog.Show(Some(owner)).is_err() {
            return None;
        }
        let item = dialog.GetResult().ok()?;
        let raw_path: PWSTR = item.GetDisplayName(SIGDN_FILESYSPATH).ok()?;
        let picked = pwstr_to_string(raw_path);
        CoTaskMemFree(Some(raw_path.0 as *const core::ffi::c_void));
        if picked.is_empty() {
            None
        } else {
            Some(PathBuf::from(picked))
        }
    }
}

unsafe fn pwstr_to_string(ptr: PWSTR) -> String {
    if ptr.is_null() {
        return String::new();
    }
    let mut len = 0usize;
    while *ptr.0.add(len) != 0 {
        len += 1;
    }
    String::from_utf16_lossy(std::slice::from_raw_parts(ptr.0, len))
}

fn known_folder(id: &windows::core::GUID) -> Option<PathBuf> {
    unsafe {
        let raw = SHGetKnownFolderPath(id, KF_FLAG_DEFAULT, None).ok()?;
        let s = pwstr_to_string(raw);
        CoTaskMemFree(Some(raw.0 as *const core::ffi::c_void));
        if s.is_empty() {
            None
        } else {
            Some(PathBuf::from(s))
        }
    }
}

fn normalize_dir_prefix_ci(dir: &Path) -> String {
    let mut s = dir
        .to_string_lossy()
        .replace('/', "\\")
        .trim_end_matches('\\')
        .to_ascii_lowercase();
    if let Some(rest) = s.strip_prefix(r"\\?\") {
        s = rest.to_string();
    }
    s.push('\\');
    s
}

unsafe fn query_process_image_path(pid: u32) -> Option<String> {
    let handle = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid).ok()?;
    let mut buf = vec![0u16; 1024];
    let mut size = buf.len() as u32;
    let res = QueryFullProcessImageNameW(
        handle,
        PROCESS_NAME_WIN32,
        PWSTR(buf.as_mut_ptr()),
        &mut size,
    );
    let _ = CloseHandle(handle);
    if res.is_ok() && size > 0 {
        Some(String::from_utf16_lossy(&buf[..size as usize]))
    } else {
        None
    }
}

/// 终止所有运行中的 `Hikaria.exe` 以及位于 `install_dir` 内部的子进程（例如内置 `ffmpeg.exe`、`ffprobe.exe`、`Uninstall.exe`）。
pub fn terminate_running_hikaria(install_dir: &Path) -> Result<(), String> {
    let dir_prefix_ci = normalize_dir_prefix_ci(install_dir);
    let self_pid = std::process::id();
    let mut unterminated: Vec<String> = Vec::new();

    for pass in 0..2 {
        let mut killed_any = false;
        unterminated.clear();

        unsafe {
            let Ok(snapshot) = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0) else {
                return Ok(());
            };
            let mut entry = PROCESSENTRY32W {
                dwSize: std::mem::size_of::<PROCESSENTRY32W>() as u32,
                ..Default::default()
            };
            if Process32FirstW(snapshot, &mut entry).is_ok() {
                loop {
                    if entry.th32ProcessID != self_pid && entry.th32ProcessID != 0 {
                        let len = entry
                            .szExeFile
                            .iter()
                            .position(|&c| c == 0)
                            .unwrap_or(entry.szExeFile.len());
                        let exe_name = String::from_utf16_lossy(&entry.szExeFile[..len]);
                        let is_main = exe_name.eq_ignore_ascii_case(EXE_NAME);
                        let is_in_dir = if is_main {
                            true
                        } else if let Some(img_path) = query_process_image_path(entry.th32ProcessID)
                        {
                            img_path
                                .replace('/', "\\")
                                .to_ascii_lowercase()
                                .starts_with(&dir_prefix_ci)
                        } else {
                            false
                        };

                        if is_main || is_in_dir {
                            match OpenProcess(
                                PROCESS_TERMINATE | PROCESS_SYNCHRONIZE,
                                false,
                                entry.th32ProcessID,
                            ) {
                                Ok(proc_handle) => {
                                    let _ = TerminateProcess(proc_handle, 0);
                                    let _ = WaitForSingleObject(proc_handle, 5000);
                                    let _ = CloseHandle(proc_handle);
                                    killed_any = true;
                                }
                                Err(_) => {
                                    unterminated.push(exe_name);
                                }
                            }
                        }
                    }
                    if Process32NextW(snapshot, &mut entry).is_err() {
                        break;
                    }
                }
            }
            let _ = CloseHandle(snapshot);
        }

        if killed_any {
            // 等待内核与安全软件释放已映射 DLL / EXE 句柄
            thread::sleep(Duration::from_millis(260));
        } else if pass == 0 {
            break;
        }
    }

    if !unterminated.is_empty() {
        unterminated.sort();
        unterminated.dedup();
        return Err(format!(
            "检测到以下程序正在运行且无法自动结束：{}。\n请先手动完全退出 Hikaria 琉光后重试。",
            unterminated.join(", ")
        ));
    }
    Ok(())
}

fn create_shortcut(
    lnk_path: &Path,
    target_exe: &Path,
    args: &str,
    working_dir: &Path,
    description: &str,
    icon_path: &Path,
) -> Result<(), String> {
    if let Some(parent) = lnk_path.parent() {
        fs::create_dir_all(to_io_path(parent))
            .map_err(|e| format!("创建快捷方式目录失败: {e}"))?;
    }

    const RETRY_DELAYS_MS: [u64; 5] = [60, 120, 200, 350, 500];
    let mut last_err = String::new();
    for attempt in 0..=RETRY_DELAYS_MS.len() {
        let io_lnk = to_io_path(lnk_path);
        let _ = clear_readonly(&io_lnk);

        let res = (|| -> Result<(), String> {
            let _com = ComGuard::init_sta();
            unsafe {
                let link: IShellLinkW = CoCreateInstance(&ShellLink, None, CLSCTX_INPROC_SERVER)
                    .map_err(|e| format!("创建 IShellLinkW 失败: {e}"))?;
                let target_w = path_to_wide_null(target_exe);
                let work_w = path_to_wide_null(working_dir);
                let desc_w = to_wide_null(description);
                let icon_w = path_to_wide_null(icon_path);
                let args_w = to_wide_null(args);

                link.SetPath(PCWSTR(target_w.as_ptr()))
                    .map_err(|e| format!("SetPath 失败: {e}"))?;
                link.SetWorkingDirectory(PCWSTR(work_w.as_ptr()))
                    .map_err(|e| format!("SetWorkingDirectory 失败: {e}"))?;
                link.SetDescription(PCWSTR(desc_w.as_ptr()))
                    .map_err(|e| format!("SetDescription 失败: {e}"))?;
                link.SetIconLocation(PCWSTR(icon_w.as_ptr()), 0)
                    .map_err(|e| format!("SetIconLocation 失败: {e}"))?;
                if !args.is_empty() {
                    link.SetArguments(PCWSTR(args_w.as_ptr()))
                        .map_err(|e| format!("SetArguments 失败: {e}"))?;
                }

                let persist: IPersistFile = link
                    .cast()
                    .map_err(|e| format!("获取 IPersistFile 失败: {e}"))?;
                let lnk_w = path_to_wide_null(lnk_path);
                persist
                    .Save(PCWSTR(lnk_w.as_ptr()), true)
                    .map_err(|e| format!("保存快捷方式失败: {e}"))?;
                Ok(())
            }
        })();

        match res {
            Ok(()) => return Ok(()),
            Err(err) => {
                last_err = err;
                if attempt < RETRY_DELAYS_MS.len() {
                    thread::sleep(Duration::from_millis(RETRY_DELAYS_MS[attempt]));
                }
            }
        }
    }

    Err(last_err)
}

fn reg_set_sz(hkey: HKEY, name: &str, value: &str) -> Result<(), String> {
    unsafe {
        let name_w = to_wide_null(name);
        let value_w = to_wide_null(value);
        let bytes = std::slice::from_raw_parts(value_w.as_ptr() as *const u8, value_w.len() * 2);
        RegSetValueExW(hkey, PCWSTR(name_w.as_ptr()), None, REG_SZ, Some(bytes))
            .ok()
            .map_err(|e| format!("写入注册表字符串 {name} 失败: {e}"))
    }
}

fn reg_set_dword(hkey: HKEY, name: &str, value: u32) -> Result<(), String> {
    unsafe {
        let name_w = to_wide_null(name);
        let bytes = value.to_le_bytes();
        RegSetValueExW(hkey, PCWSTR(name_w.as_ptr()), None, REG_DWORD, Some(&bytes))
            .ok()
            .map_err(|e| format!("写入注册表整数 {name} 失败: {e}"))
    }
}

fn write_uninstall_registry(
    install_dir: &Path,
    exe_path: &Path,
    uninstall_exe: &Path,
    estimated_kb: u32,
) -> Result<(), String> {
    unsafe {
        let subkey = to_wide_null(UNINSTALL_REG_SUBKEY);
        let mut hkey = HKEY::default();
        RegCreateKeyExW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            None,
            None,
            REG_OPTION_NON_VOLATILE,
            KEY_WRITE,
            None,
            &mut hkey,
            None,
        )
        .ok()
        .map_err(|e| format!("创建卸载注册表键失败: {e}"))?;

        let uninstall_cmd = format!("\"{}\" --uninstall", uninstall_exe.display());
        let quiet_cmd = format!("\"{}\" --uninstall --silent", uninstall_exe.display());
        let res = (|| {
            reg_set_sz(hkey, "DisplayName", APP_DISPLAY_NAME)?;
            reg_set_sz(hkey, "DisplayVersion", APP_VERSION)?;
            reg_set_sz(hkey, "Publisher", APP_PUBLISHER)?;
            reg_set_sz(hkey, "DisplayIcon", &exe_path.display().to_string())?;
            reg_set_sz(hkey, "InstallLocation", &install_dir.display().to_string())?;
            reg_set_sz(hkey, "UninstallString", &uninstall_cmd)?;
            reg_set_sz(hkey, "QuietUninstallString", &quiet_cmd)?;
            reg_set_dword(hkey, "EstimatedSize", estimated_kb)?;
            reg_set_dword(hkey, "NoModify", 1)?;
            reg_set_dword(hkey, "NoRepair", 1)?;
            Ok(())
        })();
        let _ = RegCloseKey(hkey);
        res
    }
}

fn remove_uninstall_registry() {
    unsafe {
        let subkey = to_wide_null(UNINSTALL_REG_SUBKEY);
        let _ = RegDeleteTreeW(HKEY_CURRENT_USER, PCWSTR(subkey.as_ptr()));
    }
}

fn set_startup_approved_state(enabled: bool) {
    unsafe {
        let subkey = to_wide_null(STARTUP_APPROVED_RUN_REG_SUBKEY);
        let name_w = to_wide_null(RUN_VALUE_NAME);
        let mut hkey = HKEY::default();
        if RegOpenKeyExW(
            HKEY_CURRENT_USER,
            PCWSTR(subkey.as_ptr()),
            None,
            KEY_WRITE,
            &mut hkey,
        )
        .is_err()
        {
            return;
        }
        if enabled {
            let _ = RegSetValueExW(
                hkey,
                PCWSTR(name_w.as_ptr()),
                None,
                REG_BINARY,
                Some(&STARTUP_APPROVED_ENABLED_BYTES),
            );
        } else {
            let _ = RegDeleteValueW(hkey, PCWSTR(name_w.as_ptr()));
        }
        let _ = RegCloseKey(hkey);
    }
}

fn set_auto_start(enabled: bool, exe_path: &Path) -> Result<(), String> {
    unsafe {
        let subkey = to_wide_null(RUN_REG_SUBKEY);
        if enabled {
            let mut hkey = HKEY::default();
            RegCreateKeyExW(
                HKEY_CURRENT_USER,
                PCWSTR(subkey.as_ptr()),
                None,
                None,
                REG_OPTION_NON_VOLATILE,
                KEY_WRITE,
                None,
                &mut hkey,
                None,
            )
            .ok()
            .map_err(|e| format!("打开开机启动注册表键失败: {e}"))?;

            let cmd = format_run_command(exe_path);
            let res = reg_set_sz(hkey, RUN_VALUE_NAME, &cmd);
            let _ = RegCloseKey(hkey);
            if res.is_ok() {
                set_startup_approved_state(true);
            }
            res
        } else {
            let mut hkey = HKEY::default();
            if RegOpenKeyExW(
                HKEY_CURRENT_USER,
                PCWSTR(subkey.as_ptr()),
                None,
                KEY_WRITE,
                &mut hkey,
            )
            .is_ok()
            {
                let name_w = to_wide_null(RUN_VALUE_NAME);
                let _ = RegDeleteValueW(hkey, PCWSTR(name_w.as_ptr()));
                let _ = RegCloseKey(hkey);
            }
            set_startup_approved_state(false);
            Ok(())
        }
    }
}

fn format_install_io_error(stage: &str, err: &io::Error) -> String {
    let raw = err.to_string();
    if err.kind() == io::ErrorKind::PermissionDenied || matches!(err.raw_os_error(), Some(5)) {
        format!(
            "{stage}：权限不足或文件被安全软件拦截。\n请尝试更换到用户目录，或以管理员身份运行安装程序。\n（{raw}）"
        )
    } else if matches!(err.raw_os_error(), Some(32 | 33 | 1224)) {
        format!(
            "{stage}：目标文件正被其他程序占用，请完全退出 Hikaria 琉光及相关进程后重试。\n（{raw}）"
        )
    } else if matches!(err.raw_os_error(), Some(112)) {
        format!("{stage}：目标磁盘空间不足，请清理空间或更换安装目录后重试。\n（{raw}）")
    } else {
        format!("{stage}：{raw}")
    }
}

pub fn perform_install<F>(
    options: &InstallOptions,
    mut on_progress: F,
) -> Result<InstallOutcome, String>
where
    F: FnMut(f32, &str, &str),
{
    let self_exe = std::env::current_exe().map_err(|e| format!("无法获取安装程序路径: {e}"))?;

    on_progress(0.02, "正在检查安装目录…", "");
    validate_install_dir(&options.install_dir)?;
    if let Err(access_err) = check_dir_writable(&options.install_dir) {
        return Err(match access_err {
            DirAccessError::NeedsElevation(msg) => {
                format!("{msg}\n请以管理员身份重新运行安装程序，或选择其他无需管理员权限的目录。")
            }
            DirAccessError::Other(msg) => msg,
        });
    }

    let main_exe = options.install_dir.join(EXE_NAME);
    let uninstall_exe = options.install_dir.join(UNINSTALL_EXE_NAME);
    if paths_equal_ci(&self_exe, &main_exe) || paths_equal_ci(&self_exe, &uninstall_exe) {
        return Err(
            "安装程序不能与目标程序路径重合，请将安装包移动到其他位置或更换安装目录。".to_string(),
        );
    }

    on_progress(0.05, "正在检查运行中的进程…", "");
    terminate_running_hikaria(&options.install_dir)?;

    on_progress(0.07, "正在校验安装包完整性…", "");
    let mut last_verify_bucket = 0u32;
    let summary = extract_sfx_payload_with_hooks(
        &self_exe,
        &options.install_dir,
        |required_bytes| check_disk_space(&options.install_dir, required_bytes),
        |event| match event {
            ExtractProgress::Verifying { done, total } => {
                let ratio = (done as f32 / total.max(1) as f32).clamp(0.0, 1.0);
                let bucket = (ratio * 20.0) as u32;
                if bucket != last_verify_bucket || done >= total {
                    last_verify_bucket = bucket;
                    let progress = 0.07 + ratio * 0.09;
                    on_progress(progress, "正在校验安装包完整性…", "");
                }
            }
            ExtractProgress::Extracting { entry, done, total } => {
                let ratio = (done as f32 / total.max(1) as f32).clamp(0.0, 1.0);
                let progress = 0.16 + ratio * 0.68;
                on_progress(progress, "正在安装 Hikaria 琉光…", entry);
            }
        },
    )
    .map_err(|e| format_install_io_error("解压安装文件失败", &e))?;

    if !to_io_path(&main_exe).exists() {
        return Err(format!("安装目录中未找到主程序 {}", main_exe.display()));
    }

    on_progress(0.87, "正在生成卸载程序…", UNINSTALL_EXE_NAME);
    copy_stub_binary(&self_exe, summary.payload_offset, &uninstall_exe)
        .map_err(|e| format_install_io_error("写入卸载程序失败", &e))?;

    let mut warnings = Vec::new();
    on_progress(0.92, "正在创建系统快捷方式…", "");
    if options.create_desktop_shortcut {
        if let Some(desktop) = known_folder(&FOLDERID_Desktop) {
            let lnk = desktop.join(SHORTCUT_NAME);
            if let Err(err) = create_shortcut(
                &lnk,
                &main_exe,
                "",
                &options.install_dir,
                APP_DISPLAY_NAME,
                &main_exe,
            ) {
                warnings.push(format!("桌面快捷方式创建失败（{err}）"));
            }
        }
    }
    if options.create_start_menu {
        if let Some(programs) = known_folder(&FOLDERID_Programs) {
            let folder = programs.join("Hikaria");
            let lnk = folder.join(SHORTCUT_NAME);
            if let Err(err) = create_shortcut(
                &lnk,
                &main_exe,
                "",
                &options.install_dir,
                APP_DISPLAY_NAME,
                &main_exe,
            ) {
                warnings.push(format!("开始菜单快捷方式创建失败（{err}）"));
            }
            let uninst_lnk = folder.join("卸载 Hikaria 琉光.lnk");
            let _ = create_shortcut(
                &uninst_lnk,
                &uninstall_exe,
                "--uninstall",
                &options.install_dir,
                "卸载 Hikaria 琉光",
                &uninstall_exe,
            );
        }
    }

    on_progress(0.96, "正在配置启动与卸载信息…", "");
    if let Err(err) = set_auto_start(options.auto_start, &main_exe) {
        if options.auto_start {
            warnings.push(format!("开机自启配置失败（{err}）"));
        }
    }

    let estimated_kb = (summary.total_bytes / 1024).clamp(1, u32::MAX as u64) as u32;
    write_uninstall_registry(&options.install_dir, &main_exe, &uninstall_exe, estimated_kb)?;

    on_progress(1.0, "安装完成", "");
    Ok(InstallOutcome {
        exe_path: main_exe,
        warnings,
    })
}

pub fn perform_uninstall<F>(
    install_dir: &Path,
    remove_user_data: bool,
    schedule_cleanup_now: bool,
    mut on_progress: F,
) -> Result<(), String>
where
    F: FnMut(f32, &str, &str),
{
    on_progress(0.12, "正在停止运行中的 Hikaria 琉光…", "");
    terminate_running_hikaria(install_dir)?;

    on_progress(0.32, "正在清理快捷方式与注册表…", "");
    if let Some(desktop) = known_folder(&FOLDERID_Desktop) {
        let lnk = desktop.join(SHORTCUT_NAME);
        let _ = clear_readonly(&lnk);
        let _ = fs::remove_file(lnk);
    }
    if let Some(programs) = known_folder(&FOLDERID_Programs) {
        let _ = remove_dir_all_resilient(&programs.join("Hikaria"));
    }
    let _ = set_auto_start(false, &install_dir.join(EXE_NAME));
    remove_uninstall_registry();

    on_progress(0.55, "正在移除程序文件…", "");
    let current_exe = std::env::current_exe().ok();
    remove_dir_contents_except(install_dir, current_exe.as_deref());
    let _ = fs::remove_dir(to_io_path(install_dir));

    if remove_user_data {
        on_progress(0.85, "正在清理本地配置与缓存…", "");
        if let Some(roaming) = std::env::var_os("APPDATA") {
            let _ = remove_dir_all_resilient(&PathBuf::from(roaming).join("hikaria-desktop"));
        }
        if let Some(local) = std::env::var_os("LOCALAPPDATA") {
            let _ = remove_dir_all_resilient(&PathBuf::from(local).join("hikaria-desktop"));
        }
    }

    on_progress(0.96, "正在完成最终清理…", "");
    if schedule_cleanup_now {
        if let Some(ref self_exe) = current_exe {
            schedule_self_cleanup(self_exe, install_dir);
        }
    }
    on_progress(1.0, "卸载完成", "");
    Ok(())
}

fn remove_dir_all_resilient(dir: &Path) -> io::Result<()> {
    let io_dir = to_io_path(dir);
    if !io_dir.exists() {
        return Ok(());
    }
    if let Ok(entries) = fs::read_dir(&io_dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            let _ = clear_readonly(&p);
            if p.is_dir() {
                let _ = remove_dir_all_resilient(&p);
            } else {
                let _ = fs::remove_file(&p);
            }
        }
    }
    let _ = clear_readonly(&io_dir);
    fs::remove_dir_all(&io_dir)
}

fn remove_dir_contents_except(dir: &Path, skip_file: Option<&Path>) {
    let io_dir = to_io_path(dir);
    let Ok(entries) = fs::read_dir(&io_dir) else {
        return;
    };
    for entry in entries.flatten() {
        let path = entry.path();
        if path.is_dir() {
            let _ = remove_dir_all_resilient(&path);
        } else if let Some(skip) = skip_file {
            if !paths_equal_ci(&path, skip) {
                let _ = clear_readonly(&path);
                let _ = fs::remove_file(&path);
            }
        } else {
            let _ = clear_readonly(&path);
            let _ = fs::remove_file(&path);
        }
    }
}

fn normalize_path_for_compare(p: &Path) -> String {
    let s = p.to_string_lossy().replace('/', "\\");
    let stripped = s.strip_prefix(r"\\?\").unwrap_or(&s);
    stripped.trim_end_matches('\\').to_ascii_lowercase()
}

fn paths_equal_ci(a: &Path, b: &Path) -> bool {
    normalize_path_for_compare(a) == normalize_path_for_compare(b)
}

/// 仅当卸载程序本身位于 `install_dir` 内时，在退出后重试删除自身并尝试移除已空的安装目录。
pub fn schedule_self_cleanup(self_exe: &Path, install_dir: &Path) {
    let self_norm = normalize_path_for_compare(self_exe);
    let dir_prefix = normalize_dir_prefix_ci(install_dir);
    if !self_norm.starts_with(&dir_prefix) {
        return;
    }
    let exe_str = self_exe.to_string_lossy().replace('"', "");
    let dir_str = install_dir.to_string_lossy().replace('"', "");
    // 使用 cmd 循环等待卸载进程退出后删除 Uninstall.exe，再仅当目录已空时移除目录（不加 /s 避免误删用户文件）
    let script = format!(
        "for /L %i in (1,1,20) do (ping 127.0.0.1 -n 2 >nul & del /f /q \"{exe_str}\" >nul 2>&1 & if not exist \"{exe_str}\" (rmdir /q \"{dir_str}\" >nul 2>&1 & exit /b 0))"
    );
    let _ = Command::new("cmd.exe")
        .args(["/C", &script])
        .creation_flags(CREATE_NO_WINDOW.0)
        .spawn();
}

pub fn launch_app(exe_path: &Path) {
    unsafe {
        let verb = to_wide_null("open");
        let file = path_to_wide_null(exe_path);
        let dir = exe_path.parent().map(path_to_wide_null);
        let _ = ShellExecuteW(
            None,
            PCWSTR(verb.as_ptr()),
            PCWSTR(file.as_ptr()),
            PCWSTR::null(),
            dir.as_ref().map_or(PCWSTR::null(), |v| PCWSTR(v.as_ptr())),
            SW_SHOWNORMAL,
        );
    }
}

pub fn run_silent(cli: &CliOptions) -> i32 {
    if cli.uninstall {
        let target = detect_uninstall_target(cli);
        match perform_uninstall(&target, cli.remove_data, true, |_, _, _| {}) {
            Ok(()) => 0,
            Err(_) => 1,
        }
    } else {
        let opts = InstallOptions {
            install_dir: cli.custom_dir.clone().unwrap_or_else(default_install_dir),
            create_desktop_shortcut: cli.create_desktop_shortcut,
            create_start_menu: cli.create_start_menu,
            auto_start: cli.auto_start.unwrap_or_else(read_existing_auto_start_enabled),
            launch_after_install: false,
        };
        match perform_install(&opts, |_, _, _| {}) {
            Ok(_) => 0,
            Err(_) => 1,
        }
    }
}
