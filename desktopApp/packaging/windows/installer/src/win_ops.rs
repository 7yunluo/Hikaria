use crate::config::{
    CliOptions, InstallOptions, APP_DISPLAY_NAME, APP_PUBLISHER, APP_VERSION, EXE_NAME,
    RUN_REG_SUBKEY, RUN_VALUE_NAME, SHORTCUT_NAME, UNINSTALL_EXE_NAME, UNINSTALL_REG_SUBKEY,
};
use crate::sfx::{copy_stub_binary, extract_sfx_payload};
use std::ffi::OsStr;
use std::fs;
use std::os::windows::ffi::OsStrExt;
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::Command;
use windows::core::{Interface, HSTRING, PCWSTR, PWSTR};
use windows::Win32::Foundation::{CloseHandle, HWND, MAX_PATH};
use windows::Win32::System::Com::{
    CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize, IPersistFile,
    CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED,
};
use windows::Win32::System::Diagnostics::ToolHelp::{
    CreateToolhelp32Snapshot, Process32FirstW, Process32NextW, PROCESSENTRY32W, TH32CS_SNAPPROCESS,
};
use windows::Win32::System::Registry::{
    RegCloseKey, RegCreateKeyExW, RegDeleteTreeW, RegDeleteValueW, RegGetValueW, RegSetValueExW,
    HKEY, HKEY_CURRENT_USER, KEY_WRITE, REG_DWORD, REG_OPTION_NON_VOLATILE, REG_SZ, RRF_RT_REG_DWORD,
    RRF_RT_REG_SZ,
};
use windows::Win32::System::Threading::{
    OpenProcess, TerminateProcess, WaitForSingleObject, CREATE_NO_WINDOW, PROCESS_SYNCHRONIZE,
    PROCESS_TERMINATE,
};
use windows::Win32::UI::Shell::{
    FOLDERID_Desktop, FOLDERID_Programs, FileOpenDialog, IFileOpenDialog, IShellItem, IShellLinkW,
    SHCreateItemFromParsingName, SHGetKnownFolderPath, ShellExecuteW, ShellLink,
    FOS_FORCEFILESYSTEM, FOS_PATHMUSTEXIST, FOS_PICKFOLDERS, KF_FLAG_DEFAULT, SIGDN_FILESYSPATH,
};
use windows::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;

pub fn to_wide_null(s: &str) -> Vec<u16> {
    OsStr::new(s).encode_wide().chain(Some(0)).collect()
}

pub fn path_to_wide_null(p: &Path) -> Vec<u16> {
    p.as_os_str().encode_wide().chain(Some(0)).collect()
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

pub fn pick_install_folder(owner: HWND, initial_dir: &Path) -> Option<PathBuf> {
    unsafe {
        let com_ok = CoInitializeEx(None, COINIT_APARTMENTTHREADED).is_ok();
        let result = (|| -> Option<PathBuf> {
            let dialog: IFileOpenDialog =
                CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER).ok()?;
            let mut opts = dialog.GetOptions().ok()?;
            opts |= FOS_PICKFOLDERS | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST;
            dialog.SetOptions(opts).ok()?;
            let title = HSTRING::from("选择 Hikaria 琉光安装目录");
            let _ = dialog.SetTitle(&title);
            if initial_dir.exists() {
                let wide = path_to_wide_null(initial_dir);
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
        })();
        if com_ok {
            CoUninitialize();
        }
        result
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

pub fn terminate_running_hikaria() {
    unsafe {
        let Ok(snapshot) = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0) else {
            return;
        };
        let mut entry = PROCESSENTRY32W {
            dwSize: std::mem::size_of::<PROCESSENTRY32W>() as u32,
            ..Default::default()
        };
        let self_pid = std::process::id();
        if Process32FirstW(snapshot, &mut entry).is_ok() {
            loop {
                if entry.th32ProcessID != self_pid {
                    let len = entry
                        .szExeFile
                        .iter()
                        .position(|&c| c == 0)
                        .unwrap_or(entry.szExeFile.len());
                    let exe_name = String::from_utf16_lossy(&entry.szExeFile[..len]);
                    if exe_name.eq_ignore_ascii_case(EXE_NAME) {
                        if let Ok(proc_handle) = OpenProcess(
                            PROCESS_TERMINATE | PROCESS_SYNCHRONIZE,
                            false,
                            entry.th32ProcessID,
                        ) {
                            let _ = TerminateProcess(proc_handle, 0);
                            let _ = WaitForSingleObject(proc_handle, 3000);
                            let _ = CloseHandle(proc_handle);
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
        fs::create_dir_all(parent).map_err(|e| format!("创建快捷方式目录失败: {e}"))?;
    }
    unsafe {
        let com_ok = CoInitializeEx(None, COINIT_APARTMENTTHREADED).is_ok();
        let res = (|| -> Result<(), String> {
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
        })();
        if com_ok {
            CoUninitialize();
        }
        res
    }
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

fn set_auto_start(enabled: bool, exe_path: &Path) -> Result<(), String> {
    unsafe {
        let subkey = to_wide_null(RUN_REG_SUBKEY);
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

        let res = if enabled {
            let cmd = format!("\"{}\"", exe_path.display());
            reg_set_sz(hkey, RUN_VALUE_NAME, &cmd)
        } else {
            let name_w = to_wide_null(RUN_VALUE_NAME);
            let _ = RegDeleteValueW(hkey, PCWSTR(name_w.as_ptr()));
            Ok(())
        };
        let _ = RegCloseKey(hkey);
        res
    }
}

pub fn perform_install<F>(options: &InstallOptions, mut on_progress: F) -> Result<PathBuf, String>
where
    F: FnMut(f32, &str, &str),
{
    let self_exe = std::env::current_exe().map_err(|e| format!("无法获取安装程序路径: {e}"))?;
    on_progress(0.04, "正在检查运行中的进程…", "");
    terminate_running_hikaria();

    on_progress(0.08, "正在校验并解压应用文件…", "");
    let summary = extract_sfx_payload(&self_exe, &options.install_dir, |entry, done, total| {
        let ratio = (done as f32 / total.max(1) as f32).clamp(0.0, 1.0);
        let progress = 0.08 + ratio * 0.74;
        on_progress(progress, "正在安装 Hikaria 琉光…", entry);
    })
    .map_err(|e| format!("解压安装文件失败: {e}"))?;

    let main_exe = options.install_dir.join(EXE_NAME);
    if !main_exe.exists() {
        return Err(format!("安装目录中未找到主程序 {}", main_exe.display()));
    }

    on_progress(0.86, "正在生成卸载程序…", UNINSTALL_EXE_NAME);
    let uninstall_exe = options.install_dir.join(UNINSTALL_EXE_NAME);
    copy_stub_binary(&self_exe, summary.payload_offset, &uninstall_exe)
        .map_err(|e| format!("写入卸载程序失败: {e}"))?;

    on_progress(0.92, "正在创建系统快捷方式…", "");
    if options.create_desktop_shortcut {
        if let Some(desktop) = known_folder(&FOLDERID_Desktop) {
            let lnk = desktop.join(SHORTCUT_NAME);
            create_shortcut(
                &lnk,
                &main_exe,
                "",
                &options.install_dir,
                APP_DISPLAY_NAME,
                &main_exe,
            )?;
        }
    }
    if options.create_start_menu {
        if let Some(programs) = known_folder(&FOLDERID_Programs) {
            let folder = programs.join("Hikaria");
            let lnk = folder.join(SHORTCUT_NAME);
            create_shortcut(
                &lnk,
                &main_exe,
                "",
                &options.install_dir,
                APP_DISPLAY_NAME,
                &main_exe,
            )?;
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

    on_progress(0.95, "正在配置启动与卸载信息…", "");
    set_auto_start(options.auto_start, &main_exe)?;

    let estimated_kb = (summary.total_bytes / 1024).clamp(1, u32::MAX as u64) as u32;
    write_uninstall_registry(&options.install_dir, &main_exe, &uninstall_exe, estimated_kb)?;

    on_progress(1.0, "安装完成", "");
    Ok(main_exe)
}

pub fn perform_uninstall<F>(
    install_dir: &Path,
    remove_user_data: bool,
    mut on_progress: F,
) -> Result<(), String>
where
    F: FnMut(f32, &str, &str),
{
    on_progress(0.12, "正在停止运行中的 Hikaria 琉光…", "");
    terminate_running_hikaria();

    on_progress(0.32, "正在清理快捷方式与注册表…", "");
    if let Some(desktop) = known_folder(&FOLDERID_Desktop) {
        let _ = fs::remove_file(desktop.join(SHORTCUT_NAME));
    }
    if let Some(programs) = known_folder(&FOLDERID_Programs) {
        let _ = fs::remove_dir_all(programs.join("Hikaria"));
    }
    let _ = set_auto_start(false, &install_dir.join(EXE_NAME));
    remove_uninstall_registry();

    on_progress(0.55, "正在移除程序文件…", "");
    let current_exe = std::env::current_exe().ok();
    remove_dir_contents_except(install_dir, current_exe.as_deref());

    if remove_user_data {
        on_progress(0.85, "正在清理本地配置与缓存…", "");
        if let Some(roaming) = std::env::var_os("APPDATA") {
            let _ = fs::remove_dir_all(PathBuf::from(roaming).join("hikaria-desktop"));
        }
        if let Some(local) = std::env::var_os("LOCALAPPDATA") {
            let _ = fs::remove_dir_all(PathBuf::from(local).join("hikaria-desktop"));
        }
    }

    on_progress(0.96, "正在完成最终清理…", "");
    if let Some(ref self_exe) = current_exe {
        schedule_self_cleanup(self_exe, install_dir);
    }
    on_progress(1.0, "卸载完成", "");
    Ok(())
}

fn remove_dir_contents_except(dir: &Path, skip_file: Option<&Path>) {
    let Ok(entries) = fs::read_dir(dir) else {
        return;
    };
    for entry in entries.flatten() {
        let path = entry.path();
        if path.is_dir() {
            let _ = fs::remove_dir_all(&path);
        } else if let Some(skip) = skip_file {
            if !paths_equal_ci(&path, skip) {
                let _ = fs::remove_file(&path);
            }
        } else {
            let _ = fs::remove_file(&path);
        }
    }
}

fn paths_equal_ci(a: &Path, b: &Path) -> bool {
    a.to_string_lossy()
        .eq_ignore_ascii_case(&b.to_string_lossy())
}

fn schedule_self_cleanup(self_exe: &Path, install_dir: &Path) {
    let exe_str = self_exe.to_string_lossy().replace('"', "");
    let dir_str = install_dir.to_string_lossy().replace('"', "");
    let script = format!(
        "ping 127.0.0.1 -n 3 >nul & del /f /q \"{exe_str}\" & rmdir /s /q \"{dir_str}\""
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
        match perform_uninstall(&target, cli.remove_data, |_, _, _| {}) {
            Ok(()) => 0,
            Err(_) => 1,
        }
    } else {
        let opts = InstallOptions {
            install_dir: cli.custom_dir.clone().unwrap_or_else(default_install_dir),
            create_desktop_shortcut: true,
            create_start_menu: true,
            auto_start: false,
            launch_after_install: false,
        };
        match perform_install(&opts, |_, _, _| {}) {
            Ok(_) => 0,
            Err(_) => 1,
        }
    }
}

pub fn is_embedded_uninstaller_only() -> bool {
    std::env::current_exe()
        .ok()
        .and_then(|p| crate::sfx::read_sfx_footer(&p).ok().flatten())
        .is_none()
}
