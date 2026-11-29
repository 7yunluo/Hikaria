# Hikaria-Desktop macOS 全面适配计划书（与 Linux 功能 100% 对等）

> **目标基线**：使 **Hikaria-Desktop** 在 macOS（Apple Silicon `arm64` 与 Intel `x86_64`，最低支持 macOS 13 Ventura）上达到与 Linux 端 **100% 功能对等**，同时全面遵循 macOS 人机交互规范（HIG），具备完整的 `.dmg` 打包、代码签名、Apple 公证（Notarization）与 GitHub Actions 自动化构建发布能力。  
> **明确原则**：本方案面向正式生产交付，**不做最小可用（MVP）妥协**，所有 Linux 已实现的系统集成能力在 macOS 上均提供等价或更优的原生实现。

---

## 1. 当前工程基线与目标原则

### 1.1 技术栈与构建基线

基于当前仓库（[`build.gradle.kts`](../build.gradle.kts)、[`gradle/wrapper/gradle-wrapper.properties`](../gradle/wrapper/gradle-wrapper.properties)）：

| 组件 | 当前版本 / 约束 | macOS 适配说明 |
| :--- | :--- | :--- |
| Kotlin / Compose Plugin | `2.4.21` | 原生支持 macOS ARM64/x64 |
| Compose Multiplatform | `1.12.0` | macOS 下使用 Skiko Metal 后端 |
| Miuix Desktop | `0.9.4`（含 `miuix-blur-desktop`） | 需在 macOS Metal 下实测 RuntimeShader 毛玻璃 |
| JDK Toolchain | JDK `25`（强校验 `>= 25.0.5.1`，防 CVE-2026-114938） | macOS CI 需校验 Temurin/Zulu JDK 25 版本下限 |
| Gradle | `9.8.2` | 无跨平台打包能力，必须在 macOS 宿主机打包 `.dmg` |
| JNA / SQLite / BouncyCastle | `5.19.1` / `3.49.1.0` / `1.80` | 均原生内置 `darwin-aarch64` 与 `darwin-x86-64` 二进制 |
| 窗口与主题系统 | 琉光四岛布局 + `WindowTitleBarMode` | 需适配 macOS 红绿灯融合标题栏、原生圆角与外观实时监听 |

### 1.2 核心对齐原则

1. **体验完全对等**：Linux 端拥有的系统托盘菜单结构、富媒体交互通知（头像/预览图/内联回复/标为已读/撤回清除）、原生文件与目录选择器、富剪贴板（含 GIF 动图与文件 URL）、外部文件定位、深浅色自动跟随、音视频编解码与录制能力，macOS 必须逐一全量落地。
2. **原生优先，拒绝半残回退**：不依赖行为残缺的 Java AWT 兜底（如模糊且无单选/无暗色适配的 `SystemTray`、无响应操作的 `TrayIcon.displayMessage`、Swing `JFileChooser`、丢失 GIF 的 `DataFlavor.imageFlavor`）。
3. **开发态与打包态双态安全**：在 `./gradlew run`（非 `.app` Bundle 环境，`Bundle.main.bundleIdentifier == nil`）下，所有仅限 Bundle 生效的系统 API（如 `UNUserNotificationCenter`、`SMAppService`）必须有安全判定与优雅降级，严禁启动崩溃。
4. **三平台完全解耦**：Linux（`dbus-java` / Portal / `gdbus` / `wl-copy`）与 Windows（`WindowsNativeTray` / `WindowsWindowIntegration`）逻辑零侵入，macOS 原生代码与打包产物按平台隔离。

---

## 2. Linux vs macOS 完整能力对齐矩阵

| 编号 | 功能域 | Linux 现状 | 当前 macOS 状态 | 目标 macOS 完整方案 | 涉及核心文件 |
| :---: | :--- | :--- | :--- | :--- | :--- |
| 1 | **配置 / 数据 / 缓存路径** | XDG 目录（`~/.config`, `~/.local/share`, `~/.cache`） | 已适配 `~/Library/Application Support` 与 `~/Library/Caches` | 保持现有规则并补充启动迁移/符号链接兼容测试 | [`DesktopPaths.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPaths.kt) |
| 2 | **系统托盘 / 菜单栏常驻** | `LinuxStatusNotifierTray`（DBus SNI + `dbusmenu`，含账号状态、未读会话、子菜单、单选、红点图标） | 回退 AWT `Tray`，模糊、无暗色/Template 适配、不支持真单选、部分菜单响应受限 | `NSStatusItem` + `NSMenu` 原生菜单栏常驻，完整映射 `TraySnapshot`/`TrayMenuNode`/`TrayAction`，支持 Retina 18pt 图标、未读红点与原生勾选/单选 | [`DesktopTrayModel.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopTrayModel.kt), [`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt), 新增 `MacOsStatusBarTray.kt` |
| 3 | **桌面通知与交互** | `DesktopSystemIntegration` 通过 `gdbus` 调用 `org.freedesktop.Notifications`，支持头像、图片预览、点击进房、标为已读、内联回复、撤回清除 | 走 `trayState.sendNotification()`，现代 macOS 常不弹窗，无头像/图片/交互按钮/撤回清除 | `UNUserNotificationCenter` 全功能实现：授权闭环、头像与图片 `UNNotificationAttachment`、点击进房、`标为已读`、**内联文本回复**（`UNTextInputNotificationAction`）、按 `threadIdentifier`/`identifier` 撤回清除；非 Bundle 开发态降级 `osascript` | [`DesktopSystemIntegration.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt), [`DesktopNotificationHook.kt`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopNotificationHook.kt), 新增 `MacOsNotificationBackend.kt` |
| 4 | **文件与目录选择器** | `xdg-desktop-portal`（Python GI）优先，`zenity` 次之，支持扩展名过滤、多选、保存与选目录 | 仅 `save` 用 AWT `FileDialog`，`pickOpenFiles` 与 `pickDirectory` 落回 Swing `JFileChooser` | 原生 `NSOpenPanel` / `NSSavePanel`（`UTType` 过滤、多选、目录选择），`FileDialog`（含 `apple.awt.fileDialogForDirectories`）作为回退，彻底淘汰 `JFileChooser` | [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt), 新增 `MacOsClipboardAndFiles.kt` |
| 5 | **剪贴板（图/GIF/文件）** | `wl-copy`/`wl-paste`/`xclip` 原生支持 GIF/PNG/WebP 与 `text/uri-list` 文件列表 | 仅走 AWT `Toolkit`，**破坏 GIF 动图**、无法读取 Finder 复制的文件列表或 TIFF 截图 | 原生 `NSPasteboard`：写入支持 `com.compuserve.gif` + `public.png`；读取按 `GIF > PNG > WebP > JPEG > TIFF`（TIFF 无损转 PNG）及文件 URL 列表 | [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt), 新增 `MacOsClipboardAndFiles.kt` |
| 6 | **窗口拖拽文件** | AWT `DropTarget` 支持 `javaFileListFlavor` 与 `text/uri-list` | 基本可用，但 Finder 特殊拖拽/沙盒或别名文件需兼容校验 | 兼容 `javaFileListFlavor`、`public.file-url` 与 `text/uri-list`，过滤文件夹/无效句柄并给出明确提示 | [`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt), [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt) |
| 7 | **打开链接 / 文件 / 定位** | `xdg-open` + `gdbus FileManager1.ShowItems` 高亮选中文件 | `open` 可打开链接和目录，但**无法在 Finder 中高亮定位文件** | 使用 `NSWorkspace.shared.activateFileViewerSelecting([url])`（降级 `open -R`）在 Finder 中高亮选中文件 | [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt) |
| 8 | **窗口标题栏与无边框行为** | 默认 `HOVER_CAPSULE`（`undecorated=true`），自定义拖动与右上角控制胶囊 | `undecorated=true` 在 macOS 丢失原生圆角、阴影、边缘缩放、全屏绿灯与 Spaces 集成，按钮在右上角与 macOS 习惯相反 | **macOS 默认透明融合标题栏**（Full-Size Content View + 原生左上角红绿灯 + 壁纸铺满整窗），顶部安全区避让；同时补全显式切换无边框模式时的 `NSWindow` 圆角阴影与边缘缩放 | [`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt), [`DesktopPreferences.kt`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopPreferences.kt), [`WindowControlsOverlay.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/components/WindowControlsOverlay.kt), [`WindowDragArea.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/components/WindowDragArea.kt) |
| 9 | **深浅色模式跟随** | 检测 `gsettings` / `GTK_THEME` / `kdeglobals` | `detectSystemDarkTheme()` 返回 `null`，仅靠 Compose 启动兜底，**无法实时响应系统外观切换** | 启动时设置 `apple.awt.application.appearance=system`，通过 `NSApp.effectiveAppearance` 检测并监听 `AppleInterfaceThemeChangedNotification` 实时刷新 Compose 与 `NSWindow` | [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt), [`DesktopTheme.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/theme/DesktopTheme.kt), 新增 `MacOsThemeObserver.kt` |
| 10 | **HiDPI / Retina 缩放** | 探测 Wayland 合成器 / Xft / GSettings / KDE DPI | 走系统原生 DPI 分支，单屏 Retina 可用，多屏切换需验证 | 保持 `DesktopDisplayScale` 原生分支，验证外接非 Retina 屏与内置 Retina 屏间拖动实时重算与窗口尺寸保存 | [`DesktopDisplayScale.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopDisplayScale.kt) |
| 11 | **语音录制与音频播放** | `TargetDataLine` + `parecord` / `ffmpeg -f pulse`；播放支持 `Clip`/`SourceDataLine` + `ffplay`/`mpv`/`paplay` | 缺少 TCC 麦克风权限声明，`.app` 运行态会直接拒绝或 `SIGABRT`；外部回退无 `avfoundation` 与 `afplay` | `Info.plist` 声明 `NSMicrophoneUsageDescription` + Entitlements + `AVCaptureDevice` 授权请求与拒权引导；录音回退加入 `ffmpeg -f avfoundation -i :default`；播放回退加入 `/usr/bin/afplay` | [`DesktopVoiceEngine.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVoiceEngine.kt), [`DesktopSystemIntegration.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt), 新增 `MacOsAudioPermission.kt` |
| 12 | **视频与 ffmpeg 探测** | 探测系统 `PATH`、`ffmpeg`/`ffprobe` | 已含 `/opt/homebrew/bin` 与 `/usr/local/bin`，但 Finder 启动丢 shell `PATH`，MacPorts/内置二进制未覆盖 | 扩展查找 `.app/Contents/Resources/bin`、`/opt/local/bin` 等路径，支持设置页手动指定路径或构建期可选内嵌精简 `ffmpeg`/`ffprobe` | [`DesktopVideoEngine.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVideoEngine.kt) |
| 13 | **生命周期 / Dock / 菜单 / 快捷键** | `closeToTray` 隐藏窗口由托盘唤出，`Ctrl+` 快捷键 | **点 Dock 图标无法唤出隐藏窗口**；`Cmd+Q` 不走 `quitApplication()`；`Cmd+Tab` 与切会话冲突；无顶部 `MenuBar`；UI 文案写死 `Ctrl+` | 注册 `AppReopenedListener`、`QuitHandler`、`PreferencesHandler`、`AboutHandler`；Dock 未读角标；原生 `MenuBar`；修复 `Cmd+Tab` 冲突；动态显示 `⌘`/`Ctrl` 提示文案；打通 `SMAppService` 开机自启 | [`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt), [`ChatPane.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/ChatPane.kt), [`SettingsDialog.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/dialogs/SettingsDialog.kt), 新增 `MacOsAppLifecycle.kt` |
| 14 | **打包、图标、签名、公证与 CI** | `AppImage` / `Deb` + Arch `PKGBUILD`，`.png` 图标 | 仅声明 `TargetFormat.Dmg`，无 `macOS {}` DSL、无 `.icns`、无 Entitlements、无签名公证、无 macOS CI | 新增 `hikaria.icns`、`build.gradle.kts` `macOS {}`、DMG 美化脚本、`entitlements.plist`、条件化 `codesign` + `notarytool` 公证及 `.github/workflows/build-macos.yml` | [`build.gradle.kts`](../build.gradle.kts), 新增 `packaging/macos/*`, `.github/workflows/build-macos.yml` |

---

## 3. 总体技术架构：原生桥接层设计

### 3.1 为什么必须引入轻量原生桥接库（而非纯 JVM/AWT）

项目已固定依赖 `net.java.dev.jna:jna:5.19.1`（[`build.gradle.kts`](../build.gradle.kts#L66)），但仅靠纯 Java/AWT API 无法实现与 Linux 端对等的桌面体验，存在 6 项硬性天花板：

1. **AWT `SystemTray` 缺陷**：在 macOS Retina 屏下图标模糊、无法随系统外观自动切换/反色、不支持带勾选态之外的真实单选样式，且与菜单栏常驻间距和暗黑弹窗风格不协调。
2. **通知能力断层**：`java.awt.TrayIcon.displayMessage()` 在现代 macOS 上常被通知中心静默吞掉，完全无法实现类似 Linux `gdbus` 的头像展示、大图预览、点击跳转对应会话、操作按钮与**内联回复**，也无法在消息撤回或进房已读时清除通知。
3. **剪贴板与文件面板缺失**：`Toolkit.getDefaultToolkit().systemClipboard` 在 macOS 上读取不到 Finder 复制的文件对象，写入图片会丢失 GIF 动画帧；`JFileChooser` 为 Swing 自绘界面，与 macOS 访达格格不入。
4. **无边框窗口与融合标题栏**：Compose/AWT `undecorated = true` 会直接剥离 `NSWindow` 的圆角遮罩、系统投影、边缘缩放（`NSWindowStyleMask.resizable`）以及 macOS 全屏/Spaces 行为，且 AWT 未暴露 `titlebarAppearsTransparent` 与红绿灯位置微调接口。
5. **外观变化无回调**：`isSystemInDarkTheme()` 在部分 JVM/AWT 组合下无法感知 macOS 运行时外观实时切换，需监听 `NSDistributedNotificationCenter` 的 `AppleInterfaceThemeChangedNotification`。
6. **TCC 隐私权限不可控**：Java `AudioSystem.getLine()` 无法区分“无麦克风硬件”和“用户拒绝 TCC 麦克风权限”，也无法提前触发系统授权弹窗或引导用户跳转“系统设置 → 隐私与安全性 → 麦克风”。

### 3.2 原生桥接架构图

```mermaid
flowchart TD
    UI["Compose UI / AppStore"] --> PlatformLayer["Kotlin 平台抽象层 (platform/* & platform/macos/*)"]
    PlatformLayer -->|"isMacOs() 且本地库可用"| JNA["MacOsNativeBridge (JNA 懒加载 C-ABI)"]
    PlatformLayer -->|"非 macOS / 非 .app 降级"| Fallback["AWT Desktop / FileDialog / osascript / afplay"]
    JNA --> Dylib["libhikaria_macos.dylib (Universal / 按架构打包进 .app)"]
    Dylib --> AppKit["AppKit (NSStatusItem, NSMenu, NSWindow, NSOpenPanel, NSPasteboard)"]
    Dylib --> UN["UserNotifications (UNUserNotificationCenter 富通知 & 内联回复)"]
    Dylib --> AVF["AVFoundation (AVCaptureDevice 麦克风权限)"]
    Dylib --> SM["ServiceManagement (SMAppService 开机自启)"]
```

### 3.3 规划新增目录与文件清单

* **原生源码与编译脚本**
  * `native/macos/HikariaMacBridge.swift`（或按功能拆分为多文件 Swift Package / 单目标编译，导出 `@_cdecl` C ABI）
  * `native/macos/HikariaMacBridge.h`（C 接口头文件，便于审计签名）
  * `native/macos/build-dylib.sh`（支持 `--arch arm64|x86_64|universal`，零第三方依赖，仅链接系统框架 `-framework AppKit -framework UserNotifications -framework AVFoundation -framework UniformTypeIdentifiers -framework ServiceManagement`）
* **Kotlin macOS 平台实现（`src/main/kotlin/im/yunluo7/hikaria/platform/macos/`）**
  * `MacOsNativeBridge.kt`：JNA 接口映射、库定位（优先 `.app/Contents/app/resources` 或 `java.library.path`，其次资源目录解包到缓存）、非 macOS 懒加载保护、`isRunningInsideAppBundle()` 判定
  * `MacOsStatusBarTray.kt`：状态栏常驻、菜单增量更新与 Dock 角标
  * `MacOsNotificationBackend.kt`：通知中心后端实现及非 Bundle 开发态降级
  * `MacOsWindowIntegration.kt`：`NSWindow` 融合标题栏、红绿灯微调、无边框圆角/阴影/缩放补全
  * `MacOsAppLifecycle.kt`：`AppReopenedListener`、`QuitHandler`、`PreferencesHandler`、`AboutHandler`、顶部 `MenuBar`、`SMAppService` 开机自启
  * `MacOsClipboardAndFiles.kt`：`NSPasteboard` 读写与 `NSOpenPanel`/`NSSavePanel` 封装
  * `MacOsThemeObserver.kt`：系统外观实时检测与通知订阅
  * `MacOsAudioPermission.kt`：麦克风 TCC 状态探测、请求与系统设置跳转
* **打包与图标资源**
  * `src/main/resources/icons/hikaria.icns`
  * `packaging/macos/generate-icns.sh`
  * `packaging/macos/entitlements.plist`
  * `packaging/macos/runtime-entitlements.plist`
  * `packaging/macos/build-dmg.sh`
  * `.github/workflows/build-macos.yml`

### 3.4 懒加载与双运行态边界

* **非 macOS 隔离**：参考 [`WindowsNativeTray.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/WindowsNativeTray.kt#L285)，所有 JNA `Native.load` 必须封装在 `isMacOs()` 判断后的 `by lazy` 中，确保 Linux/Windows 永远不触发加载。
* **非 `.app` 开发态安全**：通过原生方法 `hikaria_mac_has_bundle_id()`（判断 `Bundle.main.bundleIdentifier != nil`）识别 `./gradlew run` 场景：
  * 菜单栏 `NSStatusItem`、剪贴板 `NSPasteboard`、`NSOpenPanel`/`NSSavePanel`、`NSWindow` 外观、深浅色监听均在开发态正常生效；
  * `UNUserNotificationCenter` 与 `SMAppService` 在 `bundleIdentifier == nil` 时**直接跳过调用**（Apple 框架在无 Bundle ID 进程调用 `UNUserNotificationCenter.current()` 会抛出 NSInternalInconsistencyException 导致进程终止），自动切换到开发态 `osascript` / AWT 回退通道。

---

## 4. 各子系统详细改造方案

### 4.1 原生菜单栏托盘与 Dock 角标（对齐 `LinuxStatusNotifierTray`）

#### 目标能力
与 [`LinuxStatusNotifierTray.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/LinuxStatusNotifierTray.kt) 和 [`DesktopTrayModel.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopTrayModel.kt) 完全对齐：显示账号状态、未读会话（最多 12 条）+ 单行摘要、一键全部已读、打开设置、通知优先级/开关/屏蔽 `@全体`、隐藏标题栏切换、QQ 在线状态切换、退出。

#### 实现设计
1. **图标渲染与 Retina 适配**：
   * 扩展 [`TrayIconRenderer`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopTrayModel.kt#L338)：提供 macOS 菜单栏专用 18pt 逻辑尺寸（生成 `36x36` 与 `54x54` PNG 传入 `NSImage` 并设置 `image.size = NSSize(width: 18, height: 18)`）。
   * 图标模式：提供标准彩色图标 + 红点状态；若后续支持纯单色模板图标（`isTemplate = true`），未读红点或数字角标需通过独立图层或动态非模板切换实现，避免红点被系统染成纯黑/纯白。
2. **原生 `NSMenu` 全量映射**：
   * 将 `DesktopTrayMenuBuilder.buildMenu(snapshot)` 生成的 `List<TrayMenuNode>` 序列化为紧凑 JSON 传给原生层，在 AppKit 主线程构建/增量刷新 `NSMenuItem`：
     * `TrayMenuNode.Item` -> `NSMenuItem`（`enabled = false` 对应账号标题和消息摘要行）
     * `TrayMenuNode.Checkbox` -> `NSMenuItem`（`state = checked ? .on : .off`）
     * `TrayMenuNode.Radio` -> `NSMenuItem`（利用 macOS 原生 `onStateImage` / 互斥勾选状态呈现“通知优先级 1-5”和“在线状态”，解决 [`Main.kt:211`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L211) 中 AWT 不支持单选的妥协）
     * `TrayMenuNode.Submenu` -> 挂载子 `NSMenu`
     * `TrayMenuNode.Separator` -> `NSMenuItem.separator()`
   * 点击回调通过 JNA Callback 仅携带整数 `nodeId`，Kotlin 侧查 `menuActionsById[nodeId]` 并经 `SwingUtilities.invokeLater` 派发给 `dispatchTrayAction`，避免跨线程阻塞 AppKit。
3. **Dock 未读角标与图标提醒**：
   * 每次 `traySnapshot` 更新时同步调用 `hikaria_mac_set_dock_badge(label)`：当 `traySnapshot.totalUnread > 0` 时设置 `NSApp.dockTile.badgeLabel = "${traySnapshot.totalUnread}"`（或超过 999 显示 `999+`），清零时设为空。
   * 收到高优先级新消息且应用处于后台时，支持按需触发一次非抢占式弹跳：`NSApp.requestUserAttention(.informationalRequest)`（可在偏好设置中开关或默认开启）。
4. **托盘路由改造（[`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L239-L269)）**：
   * 新增 `isMacOs`、`macTray = remember { MacOsStatusBarTray() }` 与 `macTrayActive`。
   * `useAwtTray` 仅在非 Linux/非 Windows/非 macOS 或原生托盘启动失败时作为最终兜底；`isTrayActive = linuxTrayActive || windowsTrayActive || macTrayActive || useAwtTray`。

---

### 4.2 原生富媒体交互通知（对齐 `DesktopSystemIntegration` Linux D-Bus）

#### 架构重构
当前 [`DesktopNotificationService`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt#L334) 内部硬编码了 `hasGdbus` / `hasNotifySend` / `trayNotificationSender`。建议在不破坏现有方法签名和单元测试的前提下，抽取内部后端委托：
* 保持 `DesktopNotificationPolicy`（[`DesktopSystemIntegration.kt:40`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt#L40)）与 `FreedesktopNotificationCodec` 及其现有测试不变；
* 新增 `MacOsNotificationBackend`，由 `DesktopNotificationService` 在 `isMacOs()` 时优先路由过去，并把 `onRecalledMessage`、`onCancelRoomNotification` 完整接通。

#### `UNUserNotificationCenter` 全功能映射

| Linux D-Bus 能力 | macOS `UNUserNotificationCenter` 对应实现 |
| :--- | :--- |
| `GetCapabilities` 检测与权限 | 启动首次发送或用户开启通知开关时调用 `requestAuthorization(options: [.alert, .sound, .badge])`；权限变更后同步回调 `AppStore.onNotificationPermissionChanged(granted)` |
| 应用图标 + 发送者/群头像 | 将 [`resolveAvatarFilePath(roomId)`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt#L745) 产出的本地头像拷贝至临时目录（`File.createTempFile`），封装为 `UNNotificationAttachment`（注：系统展示后会移动附件文件，**严禁直接传入缓存原文件路径**，否则缓存会被系统移走） |
| 图片消息大图预览 (`x-kde-urls`) | 优先使用消息图片作为主预览附件，或在 `userInfo` + 附件数组中附上本地图片副本（macOS 通知右侧缩略图 / 长按展开大图） |
| 点击通知打开对应会话 (`default`) | `UNNotificationResponse.actionIdentifier == UNNotificationDefaultActionIdentifier` -> 解析 `userInfo["roomId"]` -> `SwingUtilities.invokeLater { onOpenRoom(roomId) }` 并激活应用 |
| **标为已读**按钮 (`read`) | 注册 `UNNotificationAction(identifier: "MARK_READ", title: "标为已读", options: [])` -> 回调 `onMarkRoomRead(roomId)` |
| **内联快捷回复** (`inline-reply`) | 注册 `UNTextInputNotificationAction(identifier: "INLINE_REPLY", title: "回复", options: [], textInputButtonTitle: "发送", textInputPlaceholder: "发送回复…")` -> 回调 `onReplyRoom(roomId, userText)` |
| 进房 / 全部已读时清除通知 (`onCancelRoomNotification`) | 发送通知时设置 `content.threadIdentifier = "room_$roomId"`；撤回或已读时调用 `getDeliveredNotifications` 过滤匹配 `threadIdentifier` 并批量 `removeDeliveredNotifications` + `removePendingNotificationRequests` |
| 对方撤回消息时撤回通知 (`onRecalledMessage`) | 发送消息通知时设 `identifier = "msg_${message.id}"`（同时维护 `messageId -> notifId` 映射）；收到 [`onRecalledMessage`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopNotificationHook.kt#L38) 时精确移除对应通知 |
| 系统验证请求 & 服务端告警 | 使用独立的 `HIKARIA_SIMPLE_CATEGORY`，点击激活主窗口 |
| 非 `.app` 开发态降级 | 当 `hikaria_mac_has_bundle_id() == false` 时，降级调用 `osascript -e 'display notification ... with title ...'`（若检测到用户安装了 `terminal-notifier` 亦可优先使用支持点击的版本） |

> **关键细节**：`UNUserNotificationCenter.delegate` 必须在应用启动早期（`application` 组装完成前或 `bindRuntimeHandlers` 时）注册，且实现 `userNotificationCenter(_:willPresent:withCompletionHandler:)`。当 [`DesktopNotificationPolicy`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt#L41) 已经判定需要弹出通知（例如勾选了“窗口聚焦时也提醒非当前会话消息”）时，macOS 默认前台不弹窗，必须在 `willPresent` 中显式返回 `[.banner, .sound, .list]`，否则聚焦其他会话时通知不会展示。

---

### 4.3 窗口标题栏、红绿灯、圆角缩放与毛玻璃

#### 问题分析
* 当前 [`DesktopPreferences.kt:83`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopPreferences.kt#L83) 默认 `titleBarMode = WindowTitleBarMode.HOVER_CAPSULE`（`undecorated = true`）。
* 在 macOS 上，直接设 `undecorated = true` 会导致四个严重问题：① 失去原生红绿灯与全屏按钮；② 失去窗口圆角与 Drop Shadow；③ 失去系统四边/四角拖动调整窗口大小能力；④ 右上角出现 Windows/Linux 风格的最小化/最大化/关闭胶囊。

#### 完整适配方案
1. **macOS 默认平台行为与 `WindowTitleBarMode` 语义升级**：
   * 在 [`DesktopPreferences.kt`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopPreferences.kt) 与 [`LiuliAppearance.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/theme/LiuliAppearance.kt) 中，区分平台默认模式：Linux / Windows 仍默认 `HOVER_CAPSULE`；**macOS 在未显式配置时默认使用融合/原生标题栏策略**（可将 `NATIVE` 在 macOS 上直接升级为“透明融合标题栏”——即保留原生红绿灯、圆角、阴影、边缘缩放与全屏，同时隐藏标题文字并让琉光壁纸延伸至顶部全窗）。
   * 若需要区分“传统带灰条原生标题栏”和“macOS 透明融合标题栏”，可在 `WindowTitleBarMode` 中合理映射或由 macOS 默认启用透明融合效果（`apple.awt.fullWindowContent = true` + `apple.awt.transparentTitleBar = true` + `apple.awt.windowTitleVisible = false`），并通过原生 `NSWindow` API 进行兜底设置：
     * `window.styleMask.insert(.fullSizeContentView)`
     * `window.titlebarAppearsTransparent = true`
     * `window.titleVisibility = .hidden`
     * 可选微调红绿灯位置使其与琉光四岛左上角 `8.dp` 边距和内岛圆角视觉居中对齐。
2. **红绿灯安全区避让（仅 macOS 融合模式）**：
   * 当 macOS 处于融合标题栏模式（非全屏、非纯无边框）时：
     * 若 [`LeftNavPinnedIsland`](../src/main/kotlin/im/yunluo7/hikaria/ui/components/LeftNavDrawer.kt#L61) 处于 `PINNED` 模式，左岛顶部需要预留约 `28.dp~32.dp` 顶部内边距；或者将红绿灯横向安置在左侧留白区，对 [`RoomsPane.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/RoomsPane.kt#L229) 顶部工具条左侧 [`ConnectionBadgeButton`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/RoomsPane.kt#L240) 左侧预留 `68.dp~76.dp`（或顶部预留 `26.dp`）安全空间，避免遮挡头像与连接状态按钮。
     * 进入 macOS 原生全屏时（`NSWindow.styleMask.contains(.fullScreen)`），红绿灯自动隐藏进顶部菜单栏，通过原生窗口状态回调实时将顶部安全区收起为 `0.dp`。
   * 顶部拖动区：在融合标题栏模式下，[`RoomsPane.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/RoomsPane.kt#L223)、[`ChatPane.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/ChatPane.kt#L1570)、[`RightSidePanel.kt`](../src/main/kotlin/im/yunluo7/hikaria/ui/components/RightSidePanel.kt#L170) 与 [`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L1091) 的窗口拖动与双击标题栏行为（macOS 上双击标题栏应遵循系统设置“缩放”或“最小化”，可通过 `NSWindow.performZoom(nil)` 实现原生行为）。
3. **无边框模式兼容（`HOVER_CAPSULE` / `PINNED_BUTTONS` / `FRAMELESS_CLEAN`）**：
   * 当用户在设置中显式选择无边框模式时，通过 `MacOsWindowIntegration` 为无边框 `NSWindow` 强制开启：
     * `window.hasShadow = true`、`window.isOpaque = false`、`window.backgroundColor = .clear`
     * `window.contentView?.wantsLayer = true`、`cornerRadius = 14.0`、`masksToBounds = true`
     * 保留/启用 `NSWindow.StyleMask.resizable`（或 Compose 四边缩放热区），避免无边框窗口在 macOS 无法调整大小。
   * 在 [`Main.kt:580`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L580) `key(isUndecorated)` 重建 AWT 窗口后，必须在 `DisposableEffect(window)` 与 `LaunchedEffect` 中重新应用 `MacOsWindowIntegration.applyWindowAppearance(...)`。
4. **毛玻璃与材质检查**：
   * 实机验证 `top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported()` 在 macOS Metal（Skiko）上的返回值与帧率，确认 `GlassPanel` 与 `WallpaperLayer`（[`DesktopTheme.kt:319-320`](../src/main/kotlin/im/yunluo7/hikaria/ui/theme/DesktopTheme.kt#L319-L320)）在高刷 ProMotion（120Hz）下的渲染稳定性；如 Metal 下某类阴影/模糊组合存在性能毛刺，在 `LiuliPalette` 提供温和降采样参数。

---

### 4.4 应用生命周期、Dock 交互、原生菜单栏与快捷键适配

1. **`main()` 启动前系统属性（[`Main.kt`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L232) 最顶部）**：
   在调用 `application { ... }` 之前（必须早于任何 AWT/Swing 类加载），当 `isMacOs()` 时设置：
   * `System.setProperty("apple.laf.useScreenMenuBar", "true")`
   * `System.setProperty("apple.awt.application.name", "Hikaria 琉光")`
   * `System.setProperty("apple.awt.application.appearance", "system")`
   * `System.setProperty("apple.awt.fullWindowContent", "true")` / `apple.awt.transparentTitleBar` / `apple.awt.windowTitleVisible`（按当前 `prefs` 初始配置或由原生窗口层动态控制）
2. **AWT `Desktop` 事件监听器（`MacOsAppLifecycle.kt`）**：
   * **`AppReopenedListener`**：当 `closeToTray = true` 隐藏主窗口后（`isWindowVisible = false`），用户点击 Dock 图标或聚焦应用时触发 `appReopened()` -> 调用 `showMainWindow()` 恢复窗口。
   * **`QuitHandler`**：接管 `Cmd+Q` 与 Dock 右键“退出”，调用 `quitApplication()` 完成窗口尺寸保存、托盘关闭、通知服务清理、SQLite WAL `store.close()` 与语音线程释放，然后执行 `response.performQuit()`（绝不让 JVM 直接硬杀）。
   * **`PreferencesHandler`**：响应系统菜单中的“设置… (`Cmd+,`)”，打开 `showSettingsTab = 0`。
   * **`AboutHandler`**：显示版本、开源协议（GPL-3.0-or-later）及项目信息。
3. **macOS 原生顶部菜单栏（`MenuBar`）**：
   * 在 `Main.kt` 的 `Window` 内部仅当 `isMacOs` 时挂载 Compose `MenuBar`，符合 macOS 用户习惯：
     * **文件 / 对话**：全局搜索 (`⌘⇧F`)、会话内搜索 (`⌘F`)、标为全部已读
     * **视图**：放大 (`⌘+`)、缩小 (`⌘-`)、跟随系统缩放 (`⌘0`)、切换右侧边栏 (`⌘\`)、进入全屏 (`⌃⌘F`)
     * **会话**：上一个会话 (`⌃⇧Tab` / `⌥↑`)、下一个会话 (`⌃Tab` / `⌥↓`)
     * **窗口**：最小化 (`⌘M`)、缩放、关闭窗口 (`⌘W`，遵循 `closeToTray` 逻辑)
4. **关键快捷键冲突修复与文案平台化**：
   * **修复 `Cmd+Tab` 冲突**：[`Main.kt:636`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L636) 当前写成 `(mod && event.key == Key.Tab)`，其中 `mod = event.isCtrlPressed || event.isMetaPressed`。在 macOS 上，`Meta+Tab` 是系统级应用切换，绝不能拦截！必须改为：
     * 非 macOS：`(event.isCtrlPressed || event.isMetaPressed) && event.key == Key.Tab`
     * macOS：`event.isCtrlPressed && !event.isMetaPressed && event.key == Key.Tab`（即 `Ctrl+Tab` / `Ctrl+Shift+Tab` 切换会话，同时保留 `Option+Up/Down`）
   * **补全 macOS 常用窗口键**：`Cmd+W` 触发 `handleCloseRequest()`、`Cmd+M` 最小化窗口、`Cmd+H` 调用原生隐藏应用。
   * **动态快捷键提示文案**：在 [`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt) 提供 `primaryModifierLabel`（macOS 返回 `"⌘"`，其余返回 `"Ctrl+"`）与 `notificationBackendSummary`（macOS 返回 `"系统通知中心"`），替换 [`ChatPane.kt:256/1668/1678`](../src/main/kotlin/im/yunluo7/hikaria/ui/chat/ChatPane.kt#L256)、[`SettingsDialog.kt:591/1629`](../src/main/kotlin/im/yunluo7/hikaria/ui/dialogs/SettingsDialog.kt#L591) 等多处硬编码文案。
5. **开机自启动（`autoStartOnBoot`）**：
   * 补全 [`DesktopPreferences.kt:67`](../src/main/kotlin/im/yunluo7/hikaria/data/DesktopPreferences.kt#L67) 的 `autoStartOnBoot` 实际系统同步能力：在 macOS 13+ `.app` 运行态通过 `SMAppService.mainApp.register()` / `unregister()` 管理登录项（并在系统设置被用户手动关闭时能准确回读真实状态）。

---

### 4.5 原生文件面板、Finder 高亮定位与富剪贴板

1. **原生文件与目录选择器（[`DesktopPlatform.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L695-L861)）**：
   * `pickOpenFiles`：macOS 下优先调用原生 `NSOpenPanel`（`canChooseFiles = true`、`canChooseDirectories = false`、`allowsMultipleSelection = multiSelection`、通过 `UTType(filenameExtension:)` 精确设置 `allowedContentTypes` 过滤扩展名，且确保在模态运行时置于主窗口前）；原生不可用时降级到 AWT `FileDialog(LOAD)`。
   * `pickDirectory`：macOS 下调用 `NSOpenPanel`（`canChooseFiles = false`、`canChooseDirectories = true`、`canCreateDirectories = true`）；降级时使用 `System.setProperty("apple.awt.fileDialogForDirectories", "true")` + `FileDialog`（用后恢复属性）。
   * `pickSaveDestinationFile`：macOS 下调用 `NSSavePanel`（预设 `nameFieldStringValue = defaultFileName`、`canCreateDirectories = true`）；降级 `FileDialog(SAVE)`。
2. **Finder 高亮定位文件（[`DesktopPlatform.kt:663`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L663-L693)）**：
   * `openDirectoryInFileManager(dirOrFile)` 在 `isMacOs() && dirOrFile.isFile` 时，优先调用原生 `NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: path)])`，失败则回退 `ProcessBuilder("open", "-R", dirOrFile.absolutePath)`，与 Linux `gdbus FileManager1.ShowItems`、Windows `explorer.exe /select,` 完全对等。
3. **富剪贴板（对齐 Linux `wl-copy`/`wl-paste`/`xclip`）**：
   * **`copyImageToClipboard(imageBytes)`**（[`DesktopPlatform.kt:869`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L869)）：
     * 动图 GIF：同时向 `NSPasteboard.general` 写入 `com.compuserve.gif` 原始字节与 `public.png` / `public.tiff` 首帧兜底，保证粘贴到微信/QQ/浏览器保留动图、粘贴到旧应用也有图像。
     * 静态图（PNG/WebP/JPEG）：转码 PNG 后写入 `public.png`（及 `public.tiff` 兼容旧 AppKit 程序）。
   * **`readClipboardImage()`**（[`DesktopPlatform.kt:952`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L952)）：
     * macOS 截图（`Cmd+Ctrl+Shift+4`）和部分浏览器复制图片默认写入 `public.tiff` 或 `public.png` 或 `com.compuserve.gif`。
     * 原生层按 `com.compuserve.gif` -> `public.png` -> `org.webmproject.webp` -> `public.jpeg` -> `public.tiff` 优先级读取原始字节，跳过 AWT `DataFlavor.imageFlavor` 的重采样损耗；若拿到 TIFF 则经 Skia/ImageIO 转为无损 PNG 返回。
   * **`readClipboardFiles()`**（[`DesktopPlatform.kt:905`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L905)）：
     * 通过 `NSPasteboard.readObjects(forClasses: [NSURL.self], options: [.urlReadingFileURLsOnly: true])` 读取 Finder 中 `Cmd+C` 复制的多文件列表（返回标准化真实路径，处理中文及空格 URL 编码），与 Linux `text/uri-list` 完全对齐。

---

### 4.6 深浅色实时监听与系统字体

1. **系统暗色检测（[`DesktopPlatform.kt:1070`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopPlatform.kt#L1070-L1124)）**：
   * 在 `detectSystemDarkTheme()` 中增加 `isMacOs()` 分支：
     * 优先通过 `MacOsNativeBridge` 查询 `NSApp.effectiveAppearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua`；
     * 若桥接不可用，降级执行 `defaults read -g AppleInterfaceStyle`（返回 `"Dark"` 为 `true`，不存在该键返回 `false`）。
2. **运行时实时监听（[`DesktopTheme.kt:217-231`](../src/main/kotlin/im/yunluo7/hikaria/ui/theme/DesktopTheme.kt#L217-L231)）**：
   * 当前 `produceState(..., key1 = themeMode)` 只在 `themeMode` 变更时检测一次。
   * 新增 `MacOsThemeObserver`（订阅 `NSDistributedNotificationCenter` 的 `AppleInterfaceThemeChangedNotification`），暴露一个 `Flow<Boolean>` 或触发 Compose 重组信号；当 `themeMode == ThemeMode.SYSTEM` 时，用户切换 macOS 浅色/深色（或随日落自动切换）无需重启即刻联动：
     * 切换 Compose `LiuliPalette` 与 `MiuixTheme`；
     * 同步更新 `NSWindow.appearance`（`DARK` -> `NSAppearance(named: .darkAqua)`，`LIGHT` -> `NSAppearance(named: .aqua)`，`SYSTEM` -> `nil`），保证系统红绿灯底色、原生对话框、菜单与应用程序主题严格一致。
3. **系统字体与 Emoji 渲染**：
   * 检查 [`DesktopTheme.kt:301-309`](../src/main/kotlin/im/yunluo7/hikaria/ui/theme/DesktopTheme.kt#L301-L309)：目前当 `glassSettings.fontFamilyName` 非空且不是 `Serif`/`Monospace` 时，直接回退为 `FontFamily.SansSerif`，**并未真正应用用户在设置里选中的系统字体名称**。建议在 macOS（及全平台）完善通过 AWT/Skiko 加载选定系统字体族或默认优先 `PingFang SC` / `SF Pro Text` + `Apple Color Emoji` 的回退验证，避免中英文混排或系统 Emoji 渲染异常。

---

### 4.7 语音录制（TCC 权限闭环）、音频播放与视频引擎

1. **麦克风 TCC 权限闭环（`MacOsAudioPermission.kt` + [`DesktopVoiceEngine.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVoiceEngine.kt)）**：
   * `Info.plist` 必须写入 `NSMicrophoneUsageDescription`（例：`"Hikaria 需要访问麦克风以录制语音消息"`）；
   * `entitlements.plist` 必须包含 `com.apple.security.device.audio-input = true`；
   * 录音前先检查 `AVCaptureDevice.authorizationStatus(for: .audio)`：
     * `.notDetermined`：异步调用 `AVCaptureDevice.requestAccess(for: .audio)` 弹出系统标准授权框，授权通过后再打开 `TargetDataLine`；
     * `.denied` / `.restricted`：向 UI 返回明确提示并提供“打开系统设置 → 隐私与安全性 → 麦克风”一键跳转（`open "x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone"`）。
2. **外部录音与播放回退补齐**：
   * 录音回退（[`DesktopVoiceEngine.kt:1092-1127`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVoiceEngine.kt#L1092-L1127)）：在 `isMacOs()` 时，`TargetDataLine` 失败后不尝试 `parecord` 或 `-f pulse`，改为调用 `ffmpeg -loglevel error -f avfoundation -i :default -f s16le -ac 1 -ar 24000 -`；
   * 音频播放回退（[`DesktopVoiceEngine.kt:794-805`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVoiceEngine.kt#L794-L805) 与 [`DesktopSystemIntegration.kt:860-871`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopSystemIntegration.kt#L860-L871)）：候选列表末尾为 macOS 增加内置命令 `/usr/bin/afplay`，确保即使用户未安装 `ffmpeg`/`mpv` 也能兜底播放语音。
3. **视频引擎与 Finder 启动 `PATH` 隔离解决（[`DesktopVideoEngine.kt`](../src/main/kotlin/im/yunluo7/hikaria/platform/DesktopVideoEngine.kt#L79-L128)）**：
   * 从 Finder 双击 `.app` 启动的进程只有极简 `PATH`（`/usr/bin:/bin:/usr/sbin:/sbin`），`which ffmpeg` 必然失败。
   * 虽然现有 `commonDirs` 已包含 `/opt/homebrew/bin` 与 `/usr/local/bin`，建议进一步完善：
     1. 增加 App 包内资源目录探测（`System.getProperty("compose.application.resources.dir")` 下的 `bin/`）与 MacPorts `/opt/local/bin`；
     2. 结合 `launchctl getenv PATH` 或登录 shell 兜底探测自定义安装路径；
     3. **可选增强（体验彻底开箱即用）**：支持在设置页指定自定义 `ffmpeg`/`ffprobe` 路径，并在发布打包脚本中支持按架构可选打包 LGPL 精简版静态 `ffmpeg`/`ffprobe`（需注意与项目 GPL-3.0-or-later 的许可证兼容性，GPLv3 允许打包 GPL/LGPL `ffmpeg` 并附带对应源码声明）。

---

### 4.8 构建脚本、图标、签名、公证与 CI/CD

#### 4.8.1 应用图标生成（`packaging/macos/generate-icns.sh`）
* 从 [`src/main/resources/icons/hikaria.png`](../src/main/resources/icons/hikaria.png)（需确认源图分辨率 `>= 1024x1024`，若不足需先提供高清母版）在 macOS 使用 `sips` + `iconutil -c icns` 生成包含 `16x16`、`32x32`、`128x128`、`256x256`、`512x512` 及其 `@2x` 全部 10 档的 `src/main/resources/icons/hikaria.icns`（按 macOS 图标规范建议保留标准圆角矩形边距）。

#### 4.8.2 Entitlements 权限清单
* `packaging/macos/entitlements.plist`（主应用与 Hardened Runtime 所需，JVM 应用必须包含 JIT/内存权限，否则 JDK 25 在 Hardened Runtime 下会直接 `SIGSEGV`/`SIGBUS`）：
  * `com.apple.security.cs.allow-jit` = `true`
  * `com.apple.security.cs.allow-unsigned-executable-memory` = `true`
  * `com.apple.security.cs.disable-library-validation` = `true`（允许加载内嵌 `libhikaria_macos.dylib`、Skiko 与 `sqlite-jdbc` 本地库）
  * `com.apple.security.device.audio-input` = `true`（麦克风录音）
  * `com.apple.security.network.client` = `true`
* `packaging/macos/runtime-entitlements.plist`（供内嵌 JRE runtime 二进制签名使用，保留 JIT 与内存相关 entitlements）。

#### 4.8.3 [`build.gradle.kts`](../build.gradle.kts) 完整改造要点
1. **按平台裁剪 Linux 专用依赖**：
   ```kotlin
   val hostOs = System.getProperty("os.name").lowercase()
   if (hostOs.contains("linux") || hostOs.contains("nix")) {
       implementation("com.github.hypfvieh:dbus-java-core:5.1.1")
       implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.1.1")
   }
   ```
   *(注：需确认 Linux 相关单元测试未在 macOS 直接引用 `org.freedesktop.dbus.*` 类；如有引用则保持 `testImplementation` 或仅做运行期打包排除，确保跨平台 `./gradlew test` 编译通过。)*
2. **集成原生动态库构建任务**：
   * 新增 Gradle task `buildMacOsNativeBridge`（仅在 `hostOs.contains("mac")` 时执行 `native/macos/build-dylib.sh`），产出放入 `appResourcesRootDir`（`packaging/macos/app-resources/macos/` 或按架构 `macos-arm64` / `macos-x64`），由 Compose Desktop `appResourcesRootDir.set(...)` 自动打入 `.app/Contents/app/resources`。
3. **补全 `nativeDistributions.macOS {}`**：
   ```kotlin
   macOS {
       bundleID = "im.yunluo7.hikaria"
       dockName = "Hikaria 琉光"
       packageName = "Hikaria"
       iconFile.set(project.file("src/main/resources/icons/hikaria.icns"))
       entitlementsFile.set(project.file("packaging/macos/entitlements.plist"))
       runtimeEntitlementsFile.set(project.file("packaging/macos/runtime-entitlements.plist"))
       infoPlist {
           extraKeysRawXml = """
               <key>NSMicrophoneUsageDescription</key>
               <string>Hikaria 需要访问您的麦克风以录制语音消息</string>
               <key>NSRequiresAquaSystemAppearance</key>
               <false/>
               <key>LSApplicationCategoryType</key>
               <string>public.app-category.social-networking</string>
               <key>NSHighResolutionCapable</key>
               <true/>
           """.trimIndent()
       }
       // 环境变量存在证书时启用正式签名与公证
       val macSignIdentity = System.getenv("MACOS_SIGN_IDENTITY")?.takeIf { it.isNotBlank() }
       if (macSignIdentity != null) {
           signing {
               sign.set(true)
               identity.set(macSignIdentity)
           }
           val appleId = System.getenv("APPLE_ID")?.takeIf { it.isNotBlank() }
           val applePwd = System.getenv("APPLE_APP_SPECIFIC_PASSWORD")?.takeIf { it.isNotBlank() }
           val teamId = System.getenv("APPLE_TEAM_ID")?.takeIf { it.isNotBlank() }
           if (appleId != null && applePwd != null && teamId != null) {
               notarization {
                   appleID.set(appleId)
                   password.set(applePwd)
                   teamID.set(teamId)
               }
           }
       }
   }
   ```
4. **自定义 DMG 打包脚本（`packaging/macos/build-dmg.sh`）**：
   * 执行 `./gradlew createDistributable`（或 `packageReleaseDmg`）产出 `.app`；
   * 使用 `create-dmg` 或原生 `hdiutil` 生成包含 `Hikaria.app` 与 `/Applications` 快捷方式的规范安装镜像，命名为 `Hikaria-${version}-macos-${arch}.dmg`；
   * 若存在签名环境变量，执行 `codesign` 全深层校验 + `xcrun notarytool submit --wait` + `xcrun stapler staple`。

#### 4.8.4 GitHub Actions 工作流（`.github/workflows/build-macos.yml`）
参考 [`build-windows.yml`](../.github/workflows/build-windows.yml) 结构新增 macOS 流水线：
* **构建矩阵**：
  * `macos-15` / `macos-latest`（`arm64` Apple Silicon）
  * `macos-13` 或 `macos-15-intel`（`x86_64` Intel；若 GitHub 逐步下线 Intel Runner，可改为单 `macos-latest` 上编译通用 dylib 或按可用 Runner 调整）
* **关键步骤**：
  1. `actions/setup-java@v4` 安装 JDK 25（如 `temurin` 或 `zulu`，并增加一步版本检查确保满足 `build.gradle.kts` 中 `>= 25.0.5.1` 的校验要求）；
  2. 执行 `native/macos/build-dylib.sh` 编译对应架构 `libhikaria_macos.dylib`；
  3. 执行 `./gradlew test --no-daemon --console=plain`；
  4. 执行 `packaging/macos/build-dmg.sh` 构建并可选签名公证 `.dmg`；
  5. 运行自动化二进制审计（架构校验、Info.plist 校验、动态库依赖校验）；
  6. 上传 `build/distributions/Hikaria-*-macos-*.dmg` 作为 Artifact（Tag 发布时同步关联 Release）。

---

## 5. 分阶段实施路线图（Phase 1 ~ Phase 5）

| 阶段 | 主题 | 核心交付物 | 依赖关系 | 退出 / 验收门槛 |
| :---: | :--- | :--- | :--- | :--- |
| **Phase 1** | **构建底座与打包基线** | `hikaria.icns`、`entitlements.plist`、`build.gradle.kts` `macOS {}`、`native/macos/` 骨架与 `build-dylib.sh`、`.github/workflows/build-macos.yml` | 无 | macOS CI 能成功产出可双击启动的 `.dmg`，`Info.plist` 含麦克风描述，`lipo` 与 `plutil` 校验通过 |
| **Phase 2** | **生命周期、窗口与主题交互** | `MacOsAppLifecycle.kt`（Dock 重开、`Cmd+Q`/`Cmd+,`、`MenuBar`、`SMAppService`）、`MacOsWindowIntegration.kt`（融合标题栏 + 红绿灯避让 + 无边框补全）、`MacOsThemeObserver.kt`、`Main.kt` 快捷键冲突修复与文案平台化 | Phase 1 | 关闭到托盘后点击 Dock 可唤出；融合标题栏红绿灯与四岛布局无遮挡；切换系统深浅色实时生效；`Cmd+Tab` 不被拦截 |
| **Phase 3** | **菜单栏托盘与富媒体交互通知** | `MacOsStatusBarTray.kt`（`NSStatusItem` + `NSMenu` + Dock 角标）、`MacOsNotificationBackend.kt`（`UNUserNotificationCenter` 头像/图片/标为已读/内联回复/撤回清除 + 开发态降级） | Phase 1 | 托盘全菜单与 Linux 对齐（含单选、在线状态、未读列表）；通知可显示头像与图片、支持直接输入回复与撤回清除 |
| **Phase 4** | **原生文件面板、剪贴板与音视频引擎** | `MacOsClipboardAndFiles.kt`（`NSOpenPanel`/`NSSavePanel`、`NSPasteboard` GIF/PNG/TIFF/文件、Finder 高亮定位）、`MacOsAudioPermission.kt`（TCC 闭环）、`DesktopVoiceEngine.kt` & `DesktopVideoEngine.kt`（`avfoundation`/`afplay`/Finder 路径探测） | Phase 1 | 可从 Finder 复制粘贴多文件与 GIF 动图；Mac 截图粘贴无损；无 `ffmpeg` 时可 `afplay` 播放语音；麦克风拒权可引导设置页 |
| **Phase 5** | **双架构签名公证与全量回归** | `arm64`/`x86_64` 签名公证联调、DMG 美化封装、全平台单测补齐、macOS 实机全 Checklist 验收与 README 更新 | Phase 2~4 | Gatekeeper（`spctl`）验证通过（有证书环境），Linux/Windows/macOS 三端测试全绿，逐项通过实机回归 |

---

## 6. 测试与验收体系

### 6.1 跨平台单元测试（Linux & macOS CI 同步执行）

在保持 [`DesktopPlatformTest.kt`](../src/test/kotlin/im/yunluo7/hikaria/platform/DesktopPlatformTest.kt) 等既有单测全绿的前提下，新增：
* `MacOsPlatformHelpersTest.kt`（纯逻辑，Linux 下也可运行）：
  * `TrayMenuNode` -> 原生菜单序列化结构校验（含 `Radio` 互斥组、`Checkbox`、嵌套 `Submenu`、`Separator`）；
  * `DesktopPaths.default(osName = "Mac OS X", ...)` 路径验证；
  * `DesktopDisplayScale.detect(..., osName = "Mac OS X")` Retina 缩放分支验证；
  * 快捷键平台判定测试（验证 macOS 下 `Cmd+Tab` 放行、`Ctrl+Tab` 切会话、`Cmd+W` 关闭、`primaryModifierLabel == "⌘"`）；
  * `NSPasteboard` MIME 优先级（GIF > PNG > WebP > JPEG > TIFF）与文件 URL 解析测试；
  * `DesktopVideoEngine.findExecutable` 对 macOS Homebrew / MacPorts / App Resources 路径优先级测试（可通过构造临时目录或注入探针测试）。

### 6.2 macOS CI 自动化制品校验命令

在 `.github/workflows/build-macos.yml` 打包完成后自动执行：

```bash
# 1. 校验 Info.plist 格式与关键权限键
plutil -lint Hikaria.app/Contents/Info.plist
/usr/libexec/PlistBuddy -c "Print :NSMicrophoneUsageDescription" Hikaria.app/Contents/Info.plist
/usr/libexec/PlistBuddy -c "Print :CFBundleIdentifier" Hikaria.app/Contents/Info.plist

# 2. 校验原生 dylib 架构与系统框架链接（确保零非系统三方动态库依赖）
lipo -info Hikaria.app/Contents/app/resources/libhikaria_macos.dylib
otool -L Hikaria.app/Contents/app/resources/libhikaria_macos.dylib

# 3. 校验代码签名与 Gatekeeper（启用正式证书时）
codesign --verify --deep --strict --verbose=2 Hikaria.app
spctl -a -t exec -vv Hikaria.app
xcrun stapler validate Hikaria-*.dmg
```

### 6.3 端到端 macOS 实机验收 Checklist（对照 Linux）

* [ ] **安装与启动**：双击 `.dmg` 拖入 `/Applications`，从 Finder 启动成功（无 Gatekeeper 报错、无缺少依赖闪退）；从终端 `./gradlew run` 非 Bundle 启动同样不崩溃。
* [ ] **窗口与外观**：默认透明融合标题栏显示红绿灯且不遮挡左上角控件；拖到外接非 Retina 显示器布局与清晰度正常；切换 4 种 `WindowTitleBarMode` 均正常缩放与拖动；切换 macOS 系统深/浅色模式，应用界面与窗口外观**实时跟随**；Miuix 毛玻璃无花屏或严重掉帧。
* [ ] **Dock 与菜单栏**：隐藏到托盘后点击 Dock 图标立即恢复窗口；`Cmd+Q` 优雅退出并保存窗口大小与 SQLite 状态；顶部系统菜单栏各项快捷键可用；`Cmd+Tab` 正常切换系统应用不被吞。
* [ ] **托盘菜单**：菜单栏图标清晰无锯齿，有未读消息时出现红点，Dock 图标同步显示未读数字；展开菜单中的账号信息、未读会话、全部已读、设置、通知优先级单选、隐藏标题栏、在线状态切换、退出全部生效。
* [ ] **桌面通知**：收到消息弹出 macOS 系统通知并显示头像/图片；点击通知唤起应用并切入对应会话；点击“标为已读”消除未读；使用“回复”输入框直接发送消息成功；当消息被撤回或用户在客户端打开该会话时，通知中心历史卡片自动消失。
* [ ] **文件与剪贴板**：上传文件/选壁纸/选缓存目录/保存图片全部弹出原生访达面板；聊天中 `Cmd+V` 可直接粘贴 macOS 截图（TIFF）、本地复制的图片/GIF 与 Finder 复制的文件；右键复制 GIF 发送给好友/其他应用保留动画；“在访达中显示”高亮选中目标文件。
* [ ] **语音与视频**：首次录音弹出系统麦克风授权框；拒权后提示清晰并能直达系统设置；录制、试听、倍速播放及无 `ffmpeg` 时的 `afplay` 兜底均正常；从 Finder 启动后能正确探测 `/opt/homebrew/bin/ffmpeg` 完成视频封面与压缩播放。

---

## 7. 关键技术风险与避坑指南

| 风险点 | 触发场景 | 预防与规避措施 |
| :--- | :--- | :--- |
| **AppKit 主线程与 AWT EDT 死锁** | JNA 在 AWT EDT 同步派发 `DispatchQueue.main.sync` 到 AppKit 主线程，同时 AppKit 正等待 AWT 完成窗口绘制或回调 | Kotlin -> Swift 调用若涉及 UI（状态栏/窗口/面板），在 Swift 侧尽量使用 `DispatchQueue.main.async`（对于需阻塞返回结果的文件面板，仅在明确无互斥锁且非通知回调链时使用安全模态等待）；Swift -> Kotlin 回调**一律立即转交 `SwingUtilities.invokeLater`** 再返回 |
| **非 `.app` 环境调用 `UNUserNotificationCenter` 崩溃** | 开发者运行 `./gradlew run` 调试时进程无 `CFBundleIdentifier` | 原生层所有 `UNUserNotificationCenter` 与 `SMAppService` 入口必须先检查 `Bundle.main.bundleIdentifier != nil`，否则安全返回错误码并由 Kotlin 走 `osascript` 降级 |
| **Hardened Runtime 下 JVM 崩溃** | 启用签名和公证后运行 JDK 25，出现启动即 `SIGSEGV` | `entitlements.plist` 与 `runtime-entitlements.plist` 必须同时配置 `allow-jit`、`allow-unsigned-executable-memory` 与 `disable-library-validation` |
| **无 `NSMicrophoneUsageDescription` 导致闪退** | 打包成 `.app` 后在 macOS 点击语音录制按钮 | 必须在 `build.gradle.kts` 的 `macOS.infoPlist` 注入描述键，并在 CI 用 `PlistBuddy` 强校验 |
| **`key(isUndecorated)` 重建窗口丢失原生属性** | 用户在设置页切换标题栏模式触发 [`Main.kt:580`](../src/main/kotlin/im/yunluo7/hikaria/Main.kt#L580) 重建 `Window` | 将 `MacOsWindowIntegration.applyWindowAppearance` 绑定到 `DisposableEffect(window)` 及 `titleBarMode`/`liuli.isDark` 状态上，每次窗口重建立即重刷 `NSWindow` |
| **通知附件移走缓存文件** | 直接把 `MediaCacheManager` 内的缓存头像路径传给 `UNNotificationAttachment` | `UNNotificationAttachment` 初始化时系统会把源文件**移动（move）**进通知沙盒目录，必须先复制一份到临时目录 |
| **Finder 启动丢失 shell `PATH`** | 双击 `.app` 打开后视频封面/压缩报错“未检测到 ffmpeg” | 依赖 `DesktopVideoEngine.findExecutable` 显式扫描 `/opt/homebrew/bin`、`/usr/local/bin`、`/opt/local/bin` 及 App 包内资源目录，不依赖进程继承的 `PATH` |
| **JDK 25 补丁版本号校验失败** | CI 拉取的 JDK 25 版本低于 `25.0.5.1`（[`build.gradle.kts:33-39`](../build.gradle.kts#L33-L39)） | 在 macOS CI 中明确选用更新后的 Temurin/Zulu JDK 25 发行版并在构建前打印 `java -version` 验证 |
