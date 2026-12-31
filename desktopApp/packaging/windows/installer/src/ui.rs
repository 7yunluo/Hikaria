use crate::config::{
    normalize_picked_install_dir, CliOptions, InstallOptions, LiuliThemePalette, RgbaColor,
    APP_DISPLAY_NAME, APP_VERSION,
};
use crate::sfx::decode_embedded_icon_premultiplied_bgra;
use crate::win_ops::{
    check_dir_writable, default_install_dir, detect_payload_mode, detect_uninstall_target,
    detect_windows_dark_mode, launch_app, perform_install, perform_uninstall, pick_install_folder,
    read_existing_auto_start_enabled, relaunch_elevated_for_install, schedule_self_cleanup,
    to_wide_null, ComGuard, DirAccessError, InstallOutcome, PayloadMode,
};
use std::cell::RefCell;
use std::path::PathBuf;
use std::rc::Rc;
use std::sync::{Arc, Mutex};
use windows::core::{w, PCWSTR};
use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, RECT, WPARAM};
use windows::Win32::Graphics::Direct2D::Common::{
    D2D1_ALPHA_MODE_PREMULTIPLIED, D2D1_COLOR_F, D2D1_GRADIENT_STOP, D2D1_PIXEL_FORMAT,
    D2D_RECT_F, D2D_SIZE_U,
};
use windows::Win32::Graphics::Direct2D::{
    D2D1CreateFactory, ID2D1Bitmap, ID2D1Factory, ID2D1HwndRenderTarget, ID2D1SolidColorBrush,
    D2D1_BITMAP_PROPERTIES, D2D1_DRAW_TEXT_OPTIONS_CLIP, D2D1_FACTORY_TYPE_SINGLE_THREADED,
    D2D1_HWND_RENDER_TARGET_PROPERTIES, D2D1_LINEAR_GRADIENT_BRUSH_PROPERTIES,
    D2D1_PRESENT_OPTIONS_NONE, D2D1_RADIAL_GRADIENT_BRUSH_PROPERTIES,
    D2D1_RENDER_TARGET_PROPERTIES, D2D1_ROUNDED_RECT,
};
use windows::Win32::Graphics::DirectWrite::{
    DWriteCreateFactory, IDWriteFactory, IDWriteTextFormat, DWRITE_FACTORY_TYPE_SHARED,
    DWRITE_FONT_STRETCH_NORMAL, DWRITE_FONT_STYLE_NORMAL, DWRITE_FONT_WEIGHT_BOLD,
    DWRITE_FONT_WEIGHT_MEDIUM, DWRITE_FONT_WEIGHT_NORMAL, DWRITE_FONT_WEIGHT_SEMI_BOLD,
    DWRITE_PARAGRAPH_ALIGNMENT_CENTER, DWRITE_PARAGRAPH_ALIGNMENT_NEAR,
    DWRITE_TEXT_ALIGNMENT_CENTER, DWRITE_TEXT_ALIGNMENT_LEADING, DWRITE_TEXT_ALIGNMENT_TRAILING,
    DWRITE_WORD_WRAPPING_NO_WRAP, DWRITE_WORD_WRAPPING_WRAP,
};
use windows::Win32::Graphics::Dwm::{
    DwmExtendFrameIntoClientArea, DwmSetWindowAttribute, DWMWA_USE_IMMERSIVE_DARK_MODE,
    DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND,
};
use windows::Win32::Graphics::Dxgi::Common::DXGI_FORMAT_B8G8R8A8_UNORM;
use windows::Win32::Graphics::Gdi::{
    BeginPaint, CreateRoundRectRgn, DeleteObject, EndPaint, InvalidateRect, SetWindowRgn,
    PAINTSTRUCT,
};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::Controls::MARGINS;
use windows::Win32::UI::HiDpi::{
    GetDpiForWindow, SetProcessDpiAwarenessContext, DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2,
};
use windows::Win32::UI::Input::KeyboardAndMouse::{ReleaseCapture, SetCapture};
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DestroyWindow, DispatchMessageW, GetClientRect, GetMessageW,
    GetSystemMetrics, GetWindowLongPtrW, GetWindowRect, KillTimer, LoadCursorW, PostMessageW,
    PostQuitMessage, RegisterClassExW, SetCursor, SetTimer, SetWindowLongPtrW, SetWindowPos,
    ShowWindow, TranslateMessage, CREATESTRUCTW, CW_USEDEFAULT, GWLP_USERDATA, HTCAPTION, HTCLIENT,
    IDC_ARROW, IDC_HAND, MSG, SM_CXSCREEN, SM_CYSCREEN, SWP_NOZORDER, SW_MINIMIZE, SW_SHOW,
    WM_APP, WM_CANCELMODE, WM_CAPTURECHANGED, WM_CLOSE, WM_CREATE, WM_DESTROY, WM_ERASEBKGND,
    WM_LBUTTONDOWN, WM_LBUTTONUP, WM_MOUSEMOVE, WM_NCHITTEST, WM_PAINT, WM_SETTINGCHANGE, WM_SIZE,
    WM_TIMER, WNDCLASSEXW, WS_EX_APPWINDOW, WS_POPUP, WS_VISIBLE,
};
use windows_numerics::Vector2;

const WIN_W: f32 = 560.0;
const WIN_H: f32 = 380.0;
const WM_APP_PROGRESS: u32 = WM_APP + 1;
const WM_APP_DONE: u32 = WM_APP + 2;
const WM_APP_ERROR: u32 = WM_APP + 3;
const WM_APP_AUTO_INSTALL: u32 = WM_APP + 4;
const TIMER_SHIMMER_ID: usize = 1;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum ControlId {
    CloseBtn,
    MinBtn,
    BrowseDir,
    ChkDesktop,
    ChkStartMenu,
    ChkAutoStart,
    InstallNow,
    ChkLaunchAfter,
    FinishBtn,
    ChkRemoveData,
    CancelUninstall,
    ConfirmUninstall,
    BackFromError,
    CloseAfterDone,
}

/// 所有可能触发同步 Win32 消息或嵌套模态消息循环的操作，必须在释放 `RefCell` 借用之后再执行。
enum ClickAction {
    None,
    CloseWindow,
    MinimizeWindow,
    BrowseInstallDir(PathBuf),
    RelaunchElevated(InstallOptions),
    LaunchAndClose(PathBuf),
}

#[derive(Debug, Clone)]
enum Page {
    InstallWelcome,
    Installing,
    InstallDone {
        exe_path: PathBuf,
        warnings: Vec<String>,
    },
    UninstallConfirm,
    Uninstalling,
    UninstallDone,
    Error(String),
}

#[derive(Debug, Clone)]
enum WorkerOutcome {
    Install(InstallOutcome),
    Uninstall,
}

#[derive(Debug, Clone)]
struct WorkerUpdate {
    progress: f32,
    status: String,
    detail: String,
}

struct AppState {
    hwnd: HWND,
    dpi: u32,
    palette: LiuliThemePalette,
    page: Page,
    payload_corrupted: bool,
    error_origin_uninstall: bool,
    uninstall_completed_dir: Option<PathBuf>,
    modal_dialog_open: bool,
    notice_text: String,

    install_dir: PathBuf,
    uninstall_dir: PathBuf,
    create_desktop_shortcut: bool,
    create_start_menu: bool,
    auto_start: bool,
    launch_after_install: bool,
    remove_user_data: bool,
    progress: f32,
    status_text: String,
    detail_text: String,
    shimmer_phase: f32,
    hovered: Option<ControlId>,
    pressed: Option<ControlId>,
    hit_rects: Vec<(ControlId, D2D_RECT_F)>,
    worker_latest: Arc<Mutex<Option<WorkerUpdate>>>,
    worker_result: Arc<Mutex<Option<Result<WorkerOutcome, String>>>>,

    d2d_factory: ID2D1Factory,
    dwrite_factory: IDWriteFactory,
    render_target: Option<ID2D1HwndRenderTarget>,
    icon_bitmap: Option<ID2D1Bitmap>,
    icon_data: Option<(u32, u32, Vec<u8>)>,

    fmt_title: IDWriteTextFormat,
    fmt_badge: IDWriteTextFormat,
    fmt_section: IDWriteTextFormat,
    fmt_pct: IDWriteTextFormat,
    fmt_body: IDWriteTextFormat,
    fmt_error: IDWriteTextFormat,
    fmt_small: IDWriteTextFormat,
    fmt_button: IDWriteTextFormat,
    fmt_symbol: IDWriteTextFormat,
}

impl AppState {
    fn new(hwnd: HWND, cli: &CliOptions) -> Result<Self, String> {
        unsafe {
            let d2d_factory: ID2D1Factory =
                D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, None)
                    .map_err(|e| format!("D2D1CreateFactory failed: {e}"))?;
            let dwrite_factory: IDWriteFactory =
                DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED)
                    .map_err(|e| format!("DWriteCreateFactory failed: {e}"))?;

            let fmt_title = make_text_format(
                &dwrite_factory,
                21.0,
                DWRITE_FONT_WEIGHT_BOLD,
                DWRITE_TEXT_ALIGNMENT_LEADING,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_badge = make_text_format(
                &dwrite_factory,
                11.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                DWRITE_TEXT_ALIGNMENT_CENTER,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_section = make_text_format(
                &dwrite_factory,
                13.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                DWRITE_TEXT_ALIGNMENT_LEADING,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_pct = make_text_format(
                &dwrite_factory,
                13.0,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                DWRITE_TEXT_ALIGNMENT_TRAILING,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_body = make_text_format(
                &dwrite_factory,
                13.0,
                DWRITE_FONT_WEIGHT_NORMAL,
                DWRITE_TEXT_ALIGNMENT_LEADING,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                false,
            )?;
            let fmt_error = make_text_format(
                &dwrite_factory,
                12.5,
                DWRITE_FONT_WEIGHT_NORMAL,
                DWRITE_TEXT_ALIGNMENT_LEADING,
                DWRITE_PARAGRAPH_ALIGNMENT_NEAR,
                false,
            )?;
            let fmt_small = make_text_format(
                &dwrite_factory,
                11.5,
                DWRITE_FONT_WEIGHT_NORMAL,
                DWRITE_TEXT_ALIGNMENT_LEADING,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_button = make_text_format(
                &dwrite_factory,
                13.5,
                DWRITE_FONT_WEIGHT_SEMI_BOLD,
                DWRITE_TEXT_ALIGNMENT_CENTER,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;
            let fmt_symbol = make_text_format(
                &dwrite_factory,
                13.0,
                DWRITE_FONT_WEIGHT_MEDIUM,
                DWRITE_TEXT_ALIGNMENT_CENTER,
                DWRITE_PARAGRAPH_ALIGNMENT_CENTER,
                true,
            )?;

            let (initial_page, payload_corrupted, error_origin_uninstall) = if cli.uninstall {
                (Page::UninstallConfirm, false, true)
            } else {
                match detect_payload_mode() {
                    PayloadMode::Installer => (Page::InstallWelcome, false, false),
                    PayloadMode::UninstallerOnly => (Page::UninstallConfirm, false, true),
                    PayloadMode::Corrupted(msg) => (Page::Error(msg), true, false),
                }
            };

            let palette = if detect_windows_dark_mode() {
                LiuliThemePalette::dark()
            } else {
                LiuliThemePalette::light()
            };
            let install_dir = cli.custom_dir.clone().unwrap_or_else(default_install_dir);
            let uninstall_dir = detect_uninstall_target(cli);
            let dpi = GetDpiForWindow(hwnd).max(96);

            Ok(Self {
                hwnd,
                dpi,
                palette,
                page: initial_page,
                payload_corrupted,
                error_origin_uninstall,
                uninstall_completed_dir: None,
                modal_dialog_open: false,
                notice_text: String::new(),
                install_dir,
                uninstall_dir,
                create_desktop_shortcut: cli.create_desktop_shortcut,
                create_start_menu: cli.create_start_menu,
                auto_start: cli.auto_start.unwrap_or_else(read_existing_auto_start_enabled),
                launch_after_install: true,
                remove_user_data: cli.remove_data,
                progress: 0.0,
                status_text: String::new(),
                detail_text: String::new(),
                shimmer_phase: 0.0,
                hovered: None,
                pressed: None,
                hit_rects: Vec::new(),
                worker_latest: Arc::new(Mutex::new(None)),
                worker_result: Arc::new(Mutex::new(None)),
                d2d_factory,
                dwrite_factory,
                render_target: None,
                icon_bitmap: None,
                icon_data: decode_embedded_icon_premultiplied_bgra(),
                fmt_title,
                fmt_badge,
                fmt_section,
                fmt_pct,
                fmt_body,
                fmt_error,
                fmt_small,
                fmt_button,
                fmt_symbol,
            })
        }
    }

    fn is_busy(&self) -> bool {
        matches!(self.page, Page::Installing | Page::Uninstalling)
    }

    fn current_install_options(&self) -> InstallOptions {
        InstallOptions {
            install_dir: self.install_dir.clone(),
            create_desktop_shortcut: self.create_desktop_shortcut,
            create_start_menu: self.create_start_menu,
            auto_start: self.auto_start,
            launch_after_install: self.launch_after_install,
        }
    }

    fn ensure_render_target(&mut self) -> Result<(), String> {
        if self.render_target.is_some() {
            return Ok(());
        }
        unsafe {
            let mut rc = RECT::default();
            let _ = GetClientRect(self.hwnd, &mut rc);
            let width = (rc.right - rc.left).max(1) as u32;
            let height = (rc.bottom - rc.top).max(1) as u32;

            let mut rt_props = D2D1_RENDER_TARGET_PROPERTIES::default();
            rt_props.dpiX = self.dpi as f32;
            rt_props.dpiY = self.dpi as f32;
            rt_props.pixelFormat = D2D1_PIXEL_FORMAT {
                format: DXGI_FORMAT_B8G8R8A8_UNORM,
                alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
            };

            let hwnd_props = D2D1_HWND_RENDER_TARGET_PROPERTIES {
                hwnd: self.hwnd,
                pixelSize: D2D_SIZE_U { width, height },
                presentOptions: D2D1_PRESENT_OPTIONS_NONE,
            };

            let rt = self
                .d2d_factory
                .CreateHwndRenderTarget(&rt_props, &hwnd_props)
                .map_err(|e| format!("CreateHwndRenderTarget failed: {e}"))?;

            if let Some((w, h, ref bytes)) = self.icon_data {
                let bmp_props = D2D1_BITMAP_PROPERTIES {
                    pixelFormat: D2D1_PIXEL_FORMAT {
                        format: DXGI_FORMAT_B8G8R8A8_UNORM,
                        alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
                    },
                    dpiX: 96.0,
                    dpiY: 96.0,
                };
                self.icon_bitmap = rt
                    .CreateBitmap(
                        D2D_SIZE_U {
                            width: w,
                            height: h,
                        },
                        Some(bytes.as_ptr() as *const core::ffi::c_void),
                        w * 4,
                        &bmp_props,
                    )
                    .ok();
            }
            self.render_target = Some(rt);
        }
        Ok(())
    }

    fn resize_target(&mut self, width: u32, height: u32) {
        if let Some(ref rt) = self.render_target {
            unsafe {
                rt.SetDpi(self.dpi as f32, self.dpi as f32);
                let _ = rt.Resize(&D2D_SIZE_U {
                    width: width.max(1),
                    height: height.max(1),
                });
            }
        }
    }

    fn px_to_dip(&self, px: i32) -> f32 {
        (px as f32) * 96.0 / (self.dpi.max(96) as f32)
    }

    fn invalidate(&self) {
        unsafe {
            let _ = InvalidateRect(Some(self.hwnd), None, false);
        }
    }

    fn hit_test(&self, dip_x: f32, dip_y: f32) -> Option<ControlId> {
        self.hit_rects.iter().rev().find_map(|(id, r)| {
            if dip_x >= r.left && dip_x <= r.right && dip_y >= r.top && dip_y <= r.bottom {
                Some(*id)
            } else {
                None
            }
        })
    }

    fn try_begin_install(&mut self) -> ClickAction {
        match check_dir_writable(&self.install_dir) {
            Ok(()) => {
                self.notice_text.clear();
                self.error_origin_uninstall = false;
                self.start_install();
                ClickAction::None
            }
            Err(DirAccessError::NeedsElevation(_)) => {
                ClickAction::RelaunchElevated(self.current_install_options())
            }
            Err(DirAccessError::Other(msg)) => {
                self.error_origin_uninstall = false;
                self.page = Page::Error(msg);
                self.invalidate();
                ClickAction::None
            }
        }
    }

    fn start_install(&mut self) {
        self.page = Page::Installing;
        self.progress = 0.02;
        self.status_text = "正在准备安装环境…".to_string();
        self.detail_text.clear();
        self.hovered = None;
        self.pressed = None;
        self.invalidate();

        let opts = self.current_install_options();
        let hwnd_raw = self.hwnd.0 as usize;
        let latest = Arc::clone(&self.worker_latest);
        let result_slot = Arc::clone(&self.worker_result);

        unsafe {
            let _ = SetTimer(Some(self.hwnd), TIMER_SHIMMER_ID, 16, None);
        }

        std::thread::spawn(move || {
            let target_hwnd = HWND(hwnd_raw as *mut core::ffi::c_void);
            let res = perform_install(&opts, |p, status, detail| {
                if let Ok(mut guard) = latest.lock() {
                    *guard = Some(WorkerUpdate {
                        progress: p,
                        status: status.to_string(),
                        detail: detail.to_string(),
                    });
                }
                unsafe {
                    let _ = PostMessageW(Some(target_hwnd), WM_APP_PROGRESS, WPARAM(0), LPARAM(0));
                }
            });
            match res {
                Ok(outcome) => {
                    if let Ok(mut guard) = result_slot.lock() {
                        *guard = Some(Ok(WorkerOutcome::Install(outcome)));
                    }
                    unsafe {
                        let _ = PostMessageW(Some(target_hwnd), WM_APP_DONE, WPARAM(0), LPARAM(0));
                    }
                }
                Err(err) => {
                    if let Ok(mut guard) = result_slot.lock() {
                        *guard = Some(Err(err));
                    }
                    unsafe {
                        let _ = PostMessageW(Some(target_hwnd), WM_APP_ERROR, WPARAM(0), LPARAM(0));
                    }
                }
            }
        });
    }

    fn start_uninstall(&mut self) {
        self.page = Page::Uninstalling;
        self.error_origin_uninstall = true;
        self.progress = 0.05;
        self.status_text = "正在准备卸载…".to_string();
        self.detail_text.clear();
        self.hovered = None;
        self.pressed = None;
        self.invalidate();

        let target_dir = self.uninstall_dir.clone();
        let remove_data = self.remove_user_data;
        let hwnd_raw = self.hwnd.0 as usize;
        let latest = Arc::clone(&self.worker_latest);
        let result_slot = Arc::clone(&self.worker_result);

        unsafe {
            let _ = SetTimer(Some(self.hwnd), TIMER_SHIMMER_ID, 16, None);
        }

        std::thread::spawn(move || {
            let target_hwnd = HWND(hwnd_raw as *mut core::ffi::c_void);
            // GUI 模式下延迟到窗口关闭时再触发自清理脚本，避免与“卸载完成”界面竞争
            let res = perform_uninstall(&target_dir, remove_data, false, |p, status, detail| {
                if let Ok(mut guard) = latest.lock() {
                    *guard = Some(WorkerUpdate {
                        progress: p,
                        status: status.to_string(),
                        detail: detail.to_string(),
                    });
                }
                unsafe {
                    let _ = PostMessageW(Some(target_hwnd), WM_APP_PROGRESS, WPARAM(0), LPARAM(0));
                }
            });
            match res {
                Ok(()) => {
                    if let Ok(mut guard) = result_slot.lock() {
                        *guard = Some(Ok(WorkerOutcome::Uninstall));
                    }
                    unsafe {
                        let _ = PostMessageW(Some(target_hwnd), WM_APP_DONE, WPARAM(0), LPARAM(0));
                    }
                }
                Err(err) => {
                    if let Ok(mut guard) = result_slot.lock() {
                        *guard = Some(Err(err));
                    }
                    unsafe {
                        let _ = PostMessageW(Some(target_hwnd), WM_APP_ERROR, WPARAM(0), LPARAM(0));
                    }
                }
            }
        });
    }

    fn handle_click(&mut self, id: ControlId) -> ClickAction {
        match id {
            ControlId::CloseBtn => {
                if self.is_busy() {
                    ClickAction::None
                } else {
                    ClickAction::CloseWindow
                }
            }
            ControlId::CancelUninstall | ControlId::CloseAfterDone => ClickAction::CloseWindow,
            ControlId::MinBtn => ClickAction::MinimizeWindow,
            ControlId::BrowseDir => {
                if self.modal_dialog_open {
                    ClickAction::None
                } else {
                    self.modal_dialog_open = true;
                    ClickAction::BrowseInstallDir(self.install_dir.clone())
                }
            }
            ControlId::ChkDesktop => {
                self.create_desktop_shortcut = !self.create_desktop_shortcut;
                self.invalidate();
                ClickAction::None
            }
            ControlId::ChkStartMenu => {
                self.create_start_menu = !self.create_start_menu;
                self.invalidate();
                ClickAction::None
            }
            ControlId::ChkAutoStart => {
                self.auto_start = !self.auto_start;
                self.invalidate();
                ClickAction::None
            }
            ControlId::InstallNow => self.try_begin_install(),
            ControlId::ChkLaunchAfter => {
                self.launch_after_install = !self.launch_after_install;
                self.invalidate();
                ClickAction::None
            }
            ControlId::FinishBtn => {
                if let Page::InstallDone { ref exe_path, .. } = self.page {
                    if self.launch_after_install {
                        return ClickAction::LaunchAndClose(exe_path.clone());
                    }
                }
                ClickAction::CloseWindow
            }
            ControlId::ChkRemoveData => {
                self.remove_user_data = !self.remove_user_data;
                self.invalidate();
                ClickAction::None
            }
            ControlId::ConfirmUninstall => {
                self.start_uninstall();
                ClickAction::None
            }
            ControlId::BackFromError => {
                if !self.payload_corrupted {
                    self.page = if self.error_origin_uninstall {
                        Page::UninstallConfirm
                    } else {
                        Page::InstallWelcome
                    };
                    self.hovered = None;
                    self.pressed = None;
                    self.invalidate();
                }
                ClickAction::None
            }
        }
    }

    fn paint(&mut self) {
        if self.ensure_render_target().is_err() {
            return;
        }
        self.hit_rects.clear();
        let Some(rt) = self.render_target.clone() else {
            return;
        };
        let p = self.palette;

        unsafe {
            rt.BeginDraw();
            rt.Clear(Some(&to_d2d_color(p.bg)));

            // 顶部琉光极光渐变光晕
            self.draw_aurora_backdrop(&rt);

            // 窗口内衬描边
            if let Ok(border_brush) = rt.CreateSolidColorBrush(&to_d2d_color(p.window_border), None)
            {
                let border_rect = D2D1_ROUNDED_RECT {
                    rect: rect_f(0.5, 0.5, WIN_W - 0.5, WIN_H - 0.5),
                    radiusX: 14.0,
                    radiusY: 14.0,
                };
                rt.DrawRoundedRectangle(&border_rect, &border_brush, 1.0, None);
            }

            // 头部：图标 + 标题 + 版本徽章 + 窗口控制按钮
            self.draw_header(&rt);

            // 主玻璃卡片内容区
            let card_rect = rect_f(24.0, 108.0, WIN_W - 24.0, WIN_H - 22.0);
            self.draw_rounded_card(&rt, card_rect, 18.0, p.card_bg, p.card_border);

            match self.page.clone() {
                Page::InstallWelcome => self.draw_install_welcome(&rt, card_rect),
                Page::Installing => self.draw_progress_page(&rt, card_rect, false),
                Page::InstallDone { warnings, .. } => {
                    self.draw_install_done(&rt, card_rect, &warnings)
                }
                Page::UninstallConfirm => self.draw_uninstall_confirm(&rt, card_rect),
                Page::Uninstalling => self.draw_progress_page(&rt, card_rect, true),
                Page::UninstallDone => self.draw_uninstall_done(&rt, card_rect),
                Page::Error(msg) => self.draw_error_page(&rt, card_rect, &msg),
            }

            if rt.EndDraw(None, None).is_err() {
                self.render_target = None;
                self.icon_bitmap = None;
            }
        }
    }

    unsafe fn draw_aurora_backdrop(&self, rt: &ID2D1HwndRenderTarget) {
        let p = self.palette;
        self.draw_radial_glow(rt, 96.0, 48.0, 260.0, 180.0, p.aurora_primary);
        self.draw_radial_glow(rt, 360.0, 28.0, 240.0, 160.0, p.aurora_lavender);
        self.draw_radial_glow(rt, 500.0, 80.0, 210.0, 150.0, p.aurora_pink);
    }

    unsafe fn draw_radial_glow(
        &self,
        rt: &ID2D1HwndRenderTarget,
        cx: f32,
        cy: f32,
        rx: f32,
        ry: f32,
        color: RgbaColor,
    ) {
        let stops = [
            D2D1_GRADIENT_STOP {
                position: 0.0,
                color: to_d2d_color(color),
            },
            D2D1_GRADIENT_STOP {
                position: 1.0,
                color: D2D1_COLOR_F {
                    r: color.r,
                    g: color.g,
                    b: color.b,
                    a: 0.0,
                },
            },
        ];
        let Ok(coll) = rt.CreateGradientStopCollection(
            &stops,
            windows::Win32::Graphics::Direct2D::D2D1_GAMMA_2_2,
            windows::Win32::Graphics::Direct2D::D2D1_EXTEND_MODE_CLAMP,
        ) else {
            return;
        };
        let props = D2D1_RADIAL_GRADIENT_BRUSH_PROPERTIES {
            center: pt(cx, cy),
            gradientOriginOffset: pt(0.0, 0.0),
            radiusX: rx,
            radiusY: ry,
        };
        if let Ok(brush) = rt.CreateRadialGradientBrush(&props, None, &coll) {
            rt.FillRectangle(&rect_f(0.0, 0.0, WIN_W, 240.0), &brush);
        }
    }

    unsafe fn draw_header(&mut self, rt: &ID2D1HwndRenderTarget) {
        let p = self.palette;
        let busy = self.is_busy();

        // 右上角最小化与关闭胶囊按钮
        let close_rect = rect_f(WIN_W - 44.0, 16.0, WIN_W - 16.0, 44.0);
        let min_rect = rect_f(WIN_W - 80.0, 16.0, WIN_W - 52.0, 44.0);
        self.hit_rects.push((ControlId::MinBtn, min_rect));
        if !busy {
            self.hit_rects.push((ControlId::CloseBtn, close_rect));
        }

        let min_bg = if self.hovered == Some(ControlId::MinBtn) {
            p.secondary_hover
        } else {
            p.secondary_bg
        };
        self.draw_rounded_card(rt, min_rect, 14.0, min_bg, p.card_border);
        self.draw_text(rt, "—", &self.fmt_symbol, min_rect, p.text_secondary);

        let close_bg = if !busy && self.hovered == Some(ControlId::CloseBtn) {
            p.close_hover
        } else {
            p.secondary_bg
        };
        let close_fg = if busy {
            p.text_muted
        } else if self.hovered == Some(ControlId::CloseBtn) {
            p.on_brand
        } else {
            p.text_secondary
        };
        self.draw_rounded_card(rt, close_rect, 14.0, close_bg, p.card_border);
        self.draw_text(rt, "✕", &self.fmt_symbol, close_rect, close_fg);

        // 图标光环与主图标
        let icon_rect = rect_f(28.0, 26.0, 88.0, 86.0);
        self.draw_rounded_card(
            rt,
            rect_f(25.0, 23.0, 91.0, 89.0),
            18.0,
            p.card_bg,
            p.card_border,
        );
        if let Some(ref bmp) = self.icon_bitmap {
            rt.DrawBitmap(
                bmp,
                Some(&icon_rect),
                1.0,
                windows::Win32::Graphics::Direct2D::D2D1_BITMAP_INTERPOLATION_MODE_LINEAR,
                None,
            );
        }

        // 标题与版本徽章（与左侧图标垂直居中对齐）
        let title_rect = rect_f(104.0, 41.0, 260.0, 71.0);
        self.draw_text(rt, APP_DISPLAY_NAME, &self.fmt_title, title_rect, p.text_primary);

        let badge_rect = rect_f(238.0, 45.0, 298.0, 67.0);
        self.draw_rounded_card(
            rt,
            badge_rect,
            11.0,
            RgbaColor::rgba(0x1D, 0x9B, 0xF0, if p.is_dark { 0.22 } else { 0.14 }),
            RgbaColor::rgba(0x1D, 0x9B, 0xF0, 0.35),
        );
        let ver = format!("v{APP_VERSION}");
        self.draw_text(rt, &ver, &self.fmt_badge, badge_rect, p.brand);
    }

    unsafe fn draw_install_welcome(&mut self, rt: &ID2D1HwndRenderTarget, card: D2D_RECT_F) {
        let p = self.palette;
        let left = card.left + 22.0;
        let right = card.right - 22.0;

        self.draw_text(
            rt,
            "安装位置",
            &self.fmt_section,
            rect_f(left, card.top + 18.0, right, card.top + 38.0),
            p.text_primary,
        );

        let path_box = rect_f(left, card.top + 44.0, right - 92.0, card.top + 78.0);
        self.draw_rounded_card(rt, path_box, 10.0, p.input_bg, p.input_border);
        let dir_str = self.install_dir.to_string_lossy().into_owned();
        self.draw_text(
            rt,
            &dir_str,
            &self.fmt_small,
            rect_f(
                path_box.left + 12.0,
                path_box.top + 8.0,
                path_box.right - 10.0,
                path_box.bottom - 6.0,
            ),
            p.text_primary,
        );

        let browse_btn = rect_f(right - 82.0, card.top + 44.0, right, card.top + 78.0);
        self.draw_button(rt, ControlId::BrowseDir, browse_btn, "更改...", false, false);

        // 选项复选框
        let chk_y1 = card.top + 96.0;
        let chk_y2 = card.top + 128.0;
        self.draw_checkbox(
            rt,
            ControlId::ChkDesktop,
            rect_f(left, chk_y1, left + 220.0, chk_y1 + 24.0),
            "创建桌面快捷方式",
            self.create_desktop_shortcut,
        );
        self.draw_checkbox(
            rt,
            ControlId::ChkStartMenu,
            rect_f(left + 240.0, chk_y1, right, chk_y1 + 24.0),
            "添加到开始菜单",
            self.create_start_menu,
        );
        self.draw_checkbox(
            rt,
            ControlId::ChkAutoStart,
            rect_f(left, chk_y2, left + 260.0, chk_y2 + 24.0),
            "开机自动启动 Hikaria 琉光",
            self.auto_start,
        );

        // 底部提示（含 UAC 取消等状态提示）+ 主安装按钮
        let (footer_text, footer_color) = if !self.notice_text.is_empty() {
            (self.notice_text.as_str(), p.danger)
        } else {
            (
                "开源协议：GPL-3.0-or-later · 用户级安装（无需管理员权限）",
                p.text_muted,
            )
        };
        self.draw_text(
            rt,
            footer_text,
            &self.fmt_small,
            rect_f(left, card.bottom - 42.0, right - 150.0, card.bottom - 20.0),
            footer_color,
        );
        let install_btn = rect_f(right - 140.0, card.bottom - 52.0, right, card.bottom - 14.0);
        self.draw_button(rt, ControlId::InstallNow, install_btn, "立即安装", true, false);
    }

    unsafe fn draw_progress_page(
        &self,
        rt: &ID2D1HwndRenderTarget,
        card: D2D_RECT_F,
        is_uninstall: bool,
    ) {
        let p = self.palette;
        let left = card.left + 26.0;
        let right = card.right - 26.0;

        let heading = if is_uninstall {
            "正在卸载 Hikaria 琉光"
        } else {
            "正在安装 Hikaria 琉光"
        };
        self.draw_text(
            rt,
            heading,
            &self.fmt_title,
            rect_f(left, card.top + 32.0, right, card.top + 64.0),
            p.text_primary,
        );

        let pct = format!("{:.0}%", (self.progress.clamp(0.0, 1.0) * 100.0));
        self.draw_text(
            rt,
            &self.status_text,
            &self.fmt_section,
            rect_f(left, card.top + 86.0, right - 60.0, card.top + 108.0),
            p.text_secondary,
        );
        self.draw_text(
            rt,
            &pct,
            &self.fmt_pct,
            rect_f(right - 64.0, card.top + 86.0, right, card.top + 108.0),
            p.brand,
        );

        // 进度条轨道与极光渐变填充
        let track = rect_f(left, card.top + 122.0, right, card.top + 134.0);
        self.draw_rounded_card(rt, track, 6.0, p.track_bg, p.card_border);

        let fill_w = ((track.right - track.left) * self.progress.clamp(0.03, 1.0)).max(12.0);
        let fill = rect_f(track.left, track.top, track.left + fill_w, track.bottom);
        let shift = (self.shimmer_phase.sin() * 0.5 + 0.5) * 0.25;
        let stops = [
            D2D1_GRADIENT_STOP {
                position: 0.0,
                color: to_d2d_color(p.brand),
            },
            D2D1_GRADIENT_STOP {
                position: (0.55 + shift).clamp(0.1, 0.9),
                color: to_d2d_color(RgbaColor::rgb(0x8F, 0xA8, 0xFF)),
            },
            D2D1_GRADIENT_STOP {
                position: 1.0,
                color: to_d2d_color(RgbaColor::rgb(0xE6, 0xA8, 0xF7)),
            },
        ];
        if let Ok(coll) = rt.CreateGradientStopCollection(
            &stops,
            windows::Win32::Graphics::Direct2D::D2D1_GAMMA_2_2,
            windows::Win32::Graphics::Direct2D::D2D1_EXTEND_MODE_CLAMP,
        ) {
            let lg = D2D1_LINEAR_GRADIENT_BRUSH_PROPERTIES {
                startPoint: pt(fill.left, fill.top),
                endPoint: pt(track.right, fill.bottom),
            };
            if let Ok(brush) = rt.CreateLinearGradientBrush(&lg, None, &coll) {
                let rr = D2D1_ROUNDED_RECT {
                    rect: fill,
                    radiusX: 6.0,
                    radiusY: 6.0,
                };
                rt.FillRoundedRectangle(&rr, &brush);
            }
        }

        if !self.detail_text.is_empty() {
            self.draw_text(
                rt,
                &self.detail_text,
                &self.fmt_small,
                rect_f(left, card.top + 150.0, right, card.top + 172.0),
                p.text_muted,
            );
        }
    }

    unsafe fn draw_install_done(
        &mut self,
        rt: &ID2D1HwndRenderTarget,
        card: D2D_RECT_F,
        warnings: &[String],
    ) {
        let p = self.palette;
        let left = card.left + 26.0;
        let right = card.right - 26.0;

        self.draw_text(
            rt,
            "安装完成",
            &self.fmt_title,
            rect_f(left, card.top + 26.0, right, card.top + 58.0),
            p.success,
        );
        let msg = format!(
            "Hikaria 琉光 v{APP_VERSION} 已安装至：\n{}",
            self.install_dir.display()
        );
        self.draw_text(
            rt,
            &msg,
            &self.fmt_body,
            rect_f(left, card.top + 66.0, right, card.top + 118.0),
            p.text_secondary,
        );

        if !warnings.is_empty() {
            let warn_line = format!("提示：{}（不影响正常使用）", warnings[0]);
            self.draw_text(
                rt,
                &warn_line,
                &self.fmt_small,
                rect_f(left, card.top + 120.0, right, card.top + 140.0),
                p.text_muted,
            );
        }

        self.draw_checkbox(
            rt,
            ControlId::ChkLaunchAfter,
            rect_f(left, card.top + 148.0, left + 260.0, card.top + 172.0),
            "完成后立即启动 Hikaria 琉光",
            self.launch_after_install,
        );

        let btn_label = if self.launch_after_install {
            "完成并启动"
        } else {
            "完成"
        };
        let finish_btn = rect_f(right - 144.0, card.bottom - 54.0, right, card.bottom - 16.0);
        self.draw_button(rt, ControlId::FinishBtn, finish_btn, btn_label, true, false);
    }

    unsafe fn draw_uninstall_confirm(&mut self, rt: &ID2D1HwndRenderTarget, card: D2D_RECT_F) {
        let p = self.palette;
        let left = card.left + 24.0;
        let right = card.right - 24.0;

        self.draw_text(
            rt,
            "卸载 Hikaria 琉光",
            &self.fmt_title,
            rect_f(left, card.top + 24.0, right, card.top + 56.0),
            p.text_primary,
        );
        let msg = format!(
            "将从以下目录移除应用程序、快捷方式和开机自启配置：\n{}",
            self.uninstall_dir.display()
        );
        self.draw_text(
            rt,
            &msg,
            &self.fmt_body,
            rect_f(left, card.top + 66.0, right, card.top + 120.0),
            p.text_secondary,
        );

        self.draw_checkbox(
            rt,
            ControlId::ChkRemoveData,
            rect_f(left, card.top + 136.0, right, card.top + 160.0),
            "同时删除本地聊天缓存、配置、壁纸与表情包数据",
            self.remove_user_data,
        );

        let cancel_btn = rect_f(right - 252.0, card.bottom - 54.0, right - 152.0, card.bottom - 16.0);
        let uninstall_btn = rect_f(right - 140.0, card.bottom - 54.0, right, card.bottom - 16.0);
        self.draw_button(rt, ControlId::CancelUninstall, cancel_btn, "取消", false, false);
        self.draw_button(rt, ControlId::ConfirmUninstall, uninstall_btn, "确认卸载", true, true);
    }

    unsafe fn draw_uninstall_done(&mut self, rt: &ID2D1HwndRenderTarget, card: D2D_RECT_F) {
        let p = self.palette;
        let left = card.left + 26.0;
        let right = card.right - 26.0;

        self.draw_text(
            rt,
            "卸载完成",
            &self.fmt_title,
            rect_f(left, card.top + 34.0, right, card.top + 68.0),
            p.success,
        );
        self.draw_text(
            rt,
            "Hikaria 琉光 已从您的计算机中移除。感谢使用，期待再次相见。",
            &self.fmt_body,
            rect_f(left, card.top + 82.0, right, card.top + 132.0),
            p.text_secondary,
        );
        let close_btn = rect_f(right - 128.0, card.bottom - 54.0, right, card.bottom - 16.0);
        self.draw_button(rt, ControlId::CloseAfterDone, close_btn, "关闭", true, false);
    }

    unsafe fn draw_error_page(&mut self, rt: &ID2D1HwndRenderTarget, card: D2D_RECT_F, msg: &str) {
        let p = self.palette;
        let left = card.left + 26.0;
        let right = card.right - 26.0;

        self.draw_text(
            rt,
            "操作未能完成",
            &self.fmt_title,
            rect_f(left, card.top + 24.0, right, card.top + 56.0),
            p.danger,
        );
        self.draw_text(
            rt,
            msg,
            &self.fmt_error,
            rect_f(left, card.top + 68.0, right, card.bottom - 66.0),
            p.text_secondary,
        );
        if !self.payload_corrupted {
            let back_btn = rect_f(right - 252.0, card.bottom - 54.0, right - 140.0, card.bottom - 16.0);
            self.draw_button(rt, ControlId::BackFromError, back_btn, "返回修改", true, false);
        }
        let close_btn = rect_f(right - 128.0, card.bottom - 54.0, right, card.bottom - 16.0);
        self.draw_button(rt, ControlId::CloseAfterDone, close_btn, "关闭", false, false);
    }

    unsafe fn draw_button(
        &mut self,
        rt: &ID2D1HwndRenderTarget,
        id: ControlId,
        rect: D2D_RECT_F,
        label: &str,
        primary: bool,
        danger: bool,
    ) {
        self.hit_rects.push((id, rect));
        let p = self.palette;
        let hovered = self.hovered == Some(id);
        let pressed = self.pressed == Some(id);

        let (bg, border, fg) = if primary && danger {
            let c = if hovered { p.danger_hover } else { p.danger };
            (c, c, p.on_brand)
        } else if primary {
            let c = if pressed {
                p.brand_press
            } else if hovered {
                p.brand_hover
            } else {
                p.brand
            };
            (c, c, p.on_brand)
        } else {
            let c = if hovered {
                p.secondary_hover
            } else {
                p.secondary_bg
            };
            (c, p.card_border, p.text_primary)
        };

        let radius = (rect.bottom - rect.top) * 0.5;
        self.draw_rounded_card(rt, rect, radius, bg, border);
        self.draw_text(rt, label, &self.fmt_button, rect, fg);
    }

    unsafe fn draw_checkbox(
        &mut self,
        rt: &ID2D1HwndRenderTarget,
        id: ControlId,
        rect: D2D_RECT_F,
        label: &str,
        checked: bool,
    ) {
        self.hit_rects.push((id, rect));
        let p = self.palette;
        let box_rect = rect_f(rect.left, rect.top + 3.0, rect.left + 18.0, rect.top + 21.0);
        let bg = if checked {
            p.brand
        } else if self.hovered == Some(id) {
            p.secondary_hover
        } else {
            p.input_bg
        };
        let border = if checked { p.brand } else { p.checkbox_border };
        self.draw_rounded_card(rt, box_rect, 5.5, bg, border);

        if checked {
            if let Ok(tick_brush) = rt.CreateSolidColorBrush(&to_d2d_color(p.on_brand), None) {
                rt.DrawLine(
                    pt(box_rect.left + 4.2, box_rect.top + 9.2),
                    pt(box_rect.left + 7.8, box_rect.top + 12.8),
                    &tick_brush,
                    2.0,
                    None,
                );
                rt.DrawLine(
                    pt(box_rect.left + 7.8, box_rect.top + 12.8),
                    pt(box_rect.left + 13.8, box_rect.top + 5.6),
                    &tick_brush,
                    2.0,
                    None,
                );
            }
        }

        let label_rect = rect_f(rect.left + 26.0, rect.top + 2.0, rect.right, rect.bottom);
        self.draw_text(rt, label, &self.fmt_body, label_rect, p.text_primary);
    }

    unsafe fn draw_rounded_card(
        &self,
        rt: &ID2D1HwndRenderTarget,
        rect: D2D_RECT_F,
        radius: f32,
        fill: RgbaColor,
        border: RgbaColor,
    ) {
        let rr = D2D1_ROUNDED_RECT {
            rect,
            radiusX: radius,
            radiusY: radius,
        };
        if let Ok(brush) = rt.CreateSolidColorBrush(&to_d2d_color(fill), None) {
            rt.FillRoundedRectangle(&rr, &brush);
        }
        if border.a > 0.0 {
            if let Ok(border_brush) = rt.CreateSolidColorBrush(&to_d2d_color(border), None) {
                rt.DrawRoundedRectangle(&rr, &border_brush, 1.0, None);
            }
        }
    }

    unsafe fn draw_text(
        &self,
        rt: &ID2D1HwndRenderTarget,
        text: &str,
        fmt: &IDWriteTextFormat,
        rect: D2D_RECT_F,
        color: RgbaColor,
    ) {
        let utf16: Vec<u16> = text.encode_utf16().collect();
        let w = (rect.right - rect.left).max(1.0);
        let h = (rect.bottom - rect.top).max(1.0);
        let Ok(layout) = self.dwrite_factory.CreateTextLayout(&utf16, fmt, w, h) else {
            return;
        };
        let Ok(brush): Result<ID2D1SolidColorBrush, _> =
            rt.CreateSolidColorBrush(&to_d2d_color(color), None)
        else {
            return;
        };
        rt.DrawTextLayout(
            pt(rect.left, rect.top),
            &layout,
            &brush,
            D2D1_DRAW_TEXT_OPTIONS_CLIP,
        );
    }
}

fn pt(x: f32, y: f32) -> Vector2 {
    Vector2 { X: x, Y: y }
}

fn rect_f(left: f32, top: f32, right: f32, bottom: f32) -> D2D_RECT_F {
    D2D_RECT_F {
        left,
        top,
        right,
        bottom,
    }
}

fn to_d2d_color(c: RgbaColor) -> D2D1_COLOR_F {
    D2D1_COLOR_F {
        r: c.r,
        g: c.g,
        b: c.b,
        a: c.a,
    }
}

unsafe fn make_text_format(
    factory: &IDWriteFactory,
    size: f32,
    weight: windows::Win32::Graphics::DirectWrite::DWRITE_FONT_WEIGHT,
    align: windows::Win32::Graphics::DirectWrite::DWRITE_TEXT_ALIGNMENT,
    paragraph_align: windows::Win32::Graphics::DirectWrite::DWRITE_PARAGRAPH_ALIGNMENT,
    no_wrap: bool,
) -> Result<IDWriteTextFormat, String> {
    let fmt = factory
        .CreateTextFormat(
            w!("Microsoft YaHei UI"),
            None,
            weight,
            DWRITE_FONT_STYLE_NORMAL,
            DWRITE_FONT_STRETCH_NORMAL,
            size,
            w!("zh-CN"),
        )
        .map_err(|e| format!("CreateTextFormat failed: {e}"))?;
    let _ = fmt.SetTextAlignment(align);
    let _ = fmt.SetParagraphAlignment(paragraph_align);
    let _ = fmt.SetWordWrapping(if no_wrap {
        DWRITE_WORD_WRAPPING_NO_WRAP
    } else {
        DWRITE_WORD_WRAPPING_WRAP
    });
    Ok(fmt)
}

fn apply_dwm_window_style(hwnd: HWND, is_dark: bool) {
    unsafe {
        let dark: i32 = if is_dark { 1 } else { 0 };
        let _ = DwmSetWindowAttribute(
            hwnd,
            DWMWA_USE_IMMERSIVE_DARK_MODE,
            &dark as *const i32 as *const core::ffi::c_void,
            std::mem::size_of::<i32>() as u32,
        );
        let corner = DWMWCP_ROUND.0;
        let corner_res = DwmSetWindowAttribute(
            hwnd,
            DWMWA_WINDOW_CORNER_PREFERENCE,
            &corner as *const i32 as *const core::ffi::c_void,
            std::mem::size_of::<i32>() as u32,
        );
        if corner_res.is_ok() {
            let _ = SetWindowRgn(hwnd, None, false);
        } else {
            apply_win10_round_region(hwnd);
        }
        let margins = MARGINS {
            cxLeftWidth: 1,
            cxRightWidth: 1,
            cyTopHeight: 1,
            cyBottomHeight: 1,
        };
        let _ = DwmExtendFrameIntoClientArea(hwnd, &margins);
    }
}

unsafe fn apply_win10_round_region(hwnd: HWND) {
    let mut rc = RECT::default();
    if GetWindowRect(hwnd, &mut rc).is_err() {
        return;
    }
    let w = (rc.right - rc.left).max(1);
    let h = (rc.bottom - rc.top).max(1);
    let dpi = GetDpiForWindow(hwnd).max(96) as f32;
    let arc = ((28.0 * dpi / 96.0).round() as i32).clamp(2, w.min(h));
    let rgn = CreateRoundRectRgn(0, 0, w + 1, h + 1, arc, arc);
    if !rgn.is_invalid() && SetWindowRgn(hwnd, Some(rgn), false) == 0 {
        let _ = DeleteObject(rgn.into());
    }
}

struct WindowUserData {
    cli: CliOptions,
    state: Rc<RefCell<Option<AppState>>>,
}

pub fn run(cli: CliOptions) {
    let _com = ComGuard::init_sta();
    let auto_install = cli.auto_install;

    unsafe {
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
        let hmodule = GetModuleHandleW(None).unwrap_or_default();
        let hinstance = HINSTANCE(hmodule.0);
        let class_name = w!("HikariaInstallerWindow");

        let wc = WNDCLASSEXW {
            cbSize: std::mem::size_of::<WNDCLASSEXW>() as u32,
            lpfnWndProc: Some(wnd_proc),
            hInstance: hinstance,
            hCursor: LoadCursorW(None, IDC_ARROW).unwrap_or_default(),
            lpszClassName: class_name,
            ..Default::default()
        };
        if RegisterClassExW(&wc) == 0 {
            return;
        }

        let user_data = Box::new(WindowUserData {
            cli,
            state: Rc::new(RefCell::new(None)),
        });
        let user_data_ptr = Box::into_raw(user_data);

        let title = to_wide_null(APP_DISPLAY_NAME);
        let hwnd = CreateWindowExW(
            WS_EX_APPWINDOW,
            class_name,
            PCWSTR(title.as_ptr()),
            WS_POPUP | WS_VISIBLE,
            CW_USEDEFAULT,
            CW_USEDEFAULT,
            WIN_W as i32,
            WIN_H as i32,
            None,
            None,
            Some(hinstance),
            Some(user_data_ptr as *const core::ffi::c_void),
        );
        let Ok(hwnd) = hwnd else {
            let _ = Box::from_raw(user_data_ptr);
            return;
        };

        let dpi = GetDpiForWindow(hwnd).max(96) as f32;
        let phys_w = (WIN_W * dpi / 96.0).round() as i32;
        let phys_h = (WIN_H * dpi / 96.0).round() as i32;
        let screen_w = GetSystemMetrics(SM_CXSCREEN);
        let screen_h = GetSystemMetrics(SM_CYSCREEN);
        let pos_x = ((screen_w - phys_w) / 2).max(0);
        let pos_y = ((screen_h - phys_h) / 2).max(0);
        let _ = SetWindowPos(hwnd, None, pos_x, pos_y, phys_w, phys_h, SWP_NOZORDER);
        let _ = ShowWindow(hwnd, SW_SHOW);

        if auto_install {
            let _ = PostMessageW(Some(hwnd), WM_APP_AUTO_INSTALL, WPARAM(0), LPARAM(0));
        }

        let mut msg = MSG::default();
        while GetMessageW(&mut msg, None, 0, 0).as_bool() {
            let _ = TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }

        let _ = Box::from_raw(user_data_ptr);
    }
}

unsafe fn execute_click_action(hwnd: HWND, user_data: &WindowUserData, action: ClickAction) {
    match action {
        ClickAction::None => {}
        ClickAction::CloseWindow => {
            let _ = DestroyWindow(hwnd);
        }
        ClickAction::MinimizeWindow => {
            let _ = ShowWindow(hwnd, SW_MINIMIZE);
        }
        ClickAction::BrowseInstallDir(initial_dir) => {
            let picked = pick_install_folder(hwnd, &initial_dir);
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    st.modal_dialog_open = false;
                    st.pressed = None;
                    st.hovered = None;
                    if let Some(dir) = picked {
                        st.install_dir = normalize_picked_install_dir(dir);
                        st.notice_text.clear();
                    }
                    st.invalidate();
                }
            }
        }
        ClickAction::RelaunchElevated(opts) => match relaunch_elevated_for_install(hwnd, &opts) {
            Ok(true) => {
                let _ = DestroyWindow(hwnd);
            }
            Ok(false) => {
                if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                    if let Some(ref mut st) = *guard {
                        st.notice_text =
                            "已取消管理员授权，请改选无需权限的目录或重试。".to_string();
                        st.invalidate();
                    }
                }
            }
            Err(err) => {
                if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                    if let Some(ref mut st) = *guard {
                        st.error_origin_uninstall = false;
                        st.page = Page::Error(err);
                        st.invalidate();
                    }
                }
            }
        },
        ClickAction::LaunchAndClose(exe_path) => {
            launch_app(&exe_path);
            let _ = DestroyWindow(hwnd);
        }
    }
}

unsafe extern "system" fn wnd_proc(
    hwnd: HWND,
    msg: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    if msg == WM_CREATE {
        let cs = &*(lparam.0 as *const CREATESTRUCTW);
        let user_data = &*(cs.lpCreateParams as *const WindowUserData);
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, cs.lpCreateParams as isize);
        if let Ok(state) = AppState::new(hwnd, &user_data.cli) {
            let is_dark = state.palette.is_dark;
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                *guard = Some(state);
            }
            apply_dwm_window_style(hwnd, is_dark);
        }
        return LRESULT(0);
    }

    let raw_ptr = GetWindowLongPtrW(hwnd, GWLP_USERDATA);
    if raw_ptr == 0 {
        return DefWindowProcW(hwnd, msg, wparam, lparam);
    }
    let user_data = &*(raw_ptr as *const WindowUserData);

    match msg {
        WM_ERASEBKGND => LRESULT(1),
        WM_SIZE => {
            let w = (lparam.0 & 0xFFFF) as u32;
            let h = ((lparam.0 >> 16) & 0xFFFF) as u32;
            if w == 0 || h == 0 {
                return LRESULT(0);
            }
            let is_dark = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    st.dpi = GetDpiForWindow(hwnd).max(96);
                    st.resize_target(w, h);
                    Some(st.palette.is_dark)
                } else {
                    None
                }
            } else {
                None
            };
            if let Some(dark) = is_dark {
                apply_dwm_window_style(hwnd, dark);
                let _ = InvalidateRect(Some(hwnd), None, false);
            }
            LRESULT(0)
        }
        WM_PAINT => {
            let mut ps = PAINTSTRUCT::default();
            let _ = BeginPaint(hwnd, &mut ps);
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    st.paint();
                }
            }
            let _ = EndPaint(hwnd, &ps);
            LRESULT(0)
        }
        WM_NCHITTEST => {
            let mut cursor_x = (lparam.0 & 0xFFFF) as i16 as i32;
            let mut cursor_y = ((lparam.0 >> 16) & 0xFFFF) as i16 as i32;
            let mut rc = RECT::default();
            let _ = GetWindowRect(hwnd, &mut rc);
            cursor_x -= rc.left;
            cursor_y -= rc.top;
            if let Ok(guard) = user_data.state.try_borrow() {
                if let Some(ref st) = *guard {
                    if !st.modal_dialog_open {
                        let dip_x = st.px_to_dip(cursor_x);
                        let dip_y = st.px_to_dip(cursor_y);
                        if dip_y < 98.0 && st.hit_test(dip_x, dip_y).is_none() {
                            return LRESULT(HTCAPTION as isize);
                        }
                    }
                }
            }
            LRESULT(HTCLIENT as isize)
        }
        WM_MOUSEMOVE => {
            let x = (lparam.0 & 0xFFFF) as i16 as i32;
            let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as i32;
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    if !st.modal_dialog_open {
                        let dip_x = st.px_to_dip(x);
                        let dip_y = st.px_to_dip(y);
                        let hit = st.hit_test(dip_x, dip_y);
                        let cursor = if hit.is_some() { IDC_HAND } else { IDC_ARROW };
                        if let Ok(hc) = LoadCursorW(None, cursor) {
                            SetCursor(Some(hc));
                        }
                        if st.hovered != hit {
                            st.hovered = hit;
                            st.invalidate();
                        }
                    }
                }
            }
            LRESULT(0)
        }
        WM_LBUTTONDOWN => {
            let x = (lparam.0 & 0xFFFF) as i16 as i32;
            let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as i32;
            let should_capture = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    if st.modal_dialog_open {
                        false
                    } else {
                        let dip_x = st.px_to_dip(x);
                        let dip_y = st.px_to_dip(y);
                        st.pressed = st.hit_test(dip_x, dip_y);
                        st.invalidate();
                        st.pressed.is_some()
                    }
                } else {
                    false
                }
            } else {
                false
            };
            if should_capture {
                let _ = SetCapture(hwnd);
            }
            LRESULT(0)
        }
        WM_LBUTTONUP => {
            let x = (lparam.0 & 0xFFFF) as i16 as i32;
            let y = ((lparam.0 >> 16) & 0xFFFF) as i16 as i32;
            let action = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    if st.modal_dialog_open {
                        st.pressed = None;
                        ClickAction::None
                    } else {
                        let dip_x = st.px_to_dip(x);
                        let dip_y = st.px_to_dip(y);
                        let hit = st.hit_test(dip_x, dip_y);
                        let was_pressed = st.pressed.take();
                        st.invalidate();
                        if let Some(id) = hit {
                            if Some(id) == was_pressed {
                                st.handle_click(id)
                            } else {
                                ClickAction::None
                            }
                        } else {
                            ClickAction::None
                        }
                    }
                } else {
                    ClickAction::None
                }
            } else {
                ClickAction::None
            };
            // 必须在读取 `st.pressed` 并释放 RefCell 借用之后再调用 `ReleaseCapture()`，
            // 因为 `ReleaseCapture()` 会同步触发 `WM_CAPTURECHANGED` 清空 `st.pressed`。
            let _ = ReleaseCapture();
            // 重要：此时 `user_data.state` 的 RefCell 借用已完全释放，可安全执行模态对话框或同步消息
            execute_click_action(hwnd, user_data, action);
            LRESULT(0)
        }
        WM_CAPTURECHANGED | WM_CANCELMODE => {
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    if st.pressed.take().is_some() {
                        st.invalidate();
                    }
                }
            }
            LRESULT(0)
        }
        WM_TIMER => {
            if wparam.0 == TIMER_SHIMMER_ID {
                if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                    if let Some(ref mut st) = *guard {
                        st.shimmer_phase += 0.14;
                        st.invalidate();
                    }
                }
            }
            LRESULT(0)
        }
        WM_APP_AUTO_INSTALL => {
            let action = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    if matches!(st.page, Page::InstallWelcome) {
                        st.try_begin_install()
                    } else {
                        ClickAction::None
                    }
                } else {
                    ClickAction::None
                }
            } else {
                ClickAction::None
            };
            execute_click_action(hwnd, user_data, action);
            LRESULT(0)
        }
        WM_APP_PROGRESS => {
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    let update = st.worker_latest.lock().ok().and_then(|mut g| g.take());
                    if let Some(u) = update {
                        st.progress = u.progress;
                        st.status_text = u.status;
                        st.detail_text = u.detail;
                        st.invalidate();
                    }
                }
            }
            LRESULT(0)
        }
        WM_APP_DONE => {
            let _ = KillTimer(Some(hwnd), TIMER_SHIMMER_ID);
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    let res = st.worker_result.lock().ok().and_then(|mut g| g.take());
                    st.progress = 1.0;
                    st.page = match res {
                        Some(Ok(WorkerOutcome::Install(outcome))) => Page::InstallDone {
                            exe_path: outcome.exe_path,
                            warnings: outcome.warnings,
                        },
                        Some(Ok(WorkerOutcome::Uninstall)) => {
                            st.uninstall_completed_dir = Some(st.uninstall_dir.clone());
                            Page::UninstallDone
                        }
                        Some(Err(err)) => Page::Error(err),
                        None => Page::Error("未知状态".to_string()),
                    };
                    st.invalidate();
                }
            }
            LRESULT(0)
        }
        WM_APP_ERROR => {
            let _ = KillTimer(Some(hwnd), TIMER_SHIMMER_ID);
            if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    let res = st.worker_result.lock().ok().and_then(|mut g| g.take());
                    let msg_text = match res {
                        Some(Err(err)) => err,
                        _ => "安装或卸载过程中出现错误".to_string(),
                    };
                    st.page = Page::Error(msg_text);
                    st.invalidate();
                }
            }
            LRESULT(0)
        }
        WM_SETTINGCHANGE => {
            let new_dark = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                if let Some(ref mut st) = *guard {
                    let is_dark = detect_windows_dark_mode();
                    if st.palette.is_dark != is_dark {
                        st.palette = if is_dark {
                            LiuliThemePalette::dark()
                        } else {
                            LiuliThemePalette::light()
                        };
                        Some(is_dark)
                    } else {
                        None
                    }
                } else {
                    None
                }
            } else {
                None
            };
            if let Some(is_dark) = new_dark {
                apply_dwm_window_style(hwnd, is_dark);
                let _ = InvalidateRect(Some(hwnd), None, false);
            }
            DefWindowProcW(hwnd, msg, wparam, lparam)
        }
        WM_CLOSE => {
            let block_close = if let Ok(guard) = user_data.state.try_borrow() {
                guard
                    .as_ref()
                    .is_some_and(|st| st.is_busy() || st.modal_dialog_open)
            } else {
                false
            };
            if block_close {
                LRESULT(0)
            } else {
                DefWindowProcW(hwnd, msg, wparam, lparam)
            }
        }
        WM_DESTROY => {
            let _ = KillTimer(Some(hwnd), TIMER_SHIMMER_ID);
            let cleanup_dir = if let Ok(mut guard) = user_data.state.try_borrow_mut() {
                let dir = guard
                    .as_ref()
                    .and_then(|st| st.uninstall_completed_dir.clone());
                *guard = None;
                dir
            } else {
                None
            };
            if let Some(dir) = cleanup_dir {
                if let Ok(self_exe) = std::env::current_exe() {
                    schedule_self_cleanup(&self_exe, &dir);
                }
            }
            PostQuitMessage(0);
            LRESULT(0)
        }
        _ => DefWindowProcW(hwnd, msg, wparam, lparam),
    }
}
