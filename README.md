# Hikaria 琉光

**Hikaria**（Hikaria 琉光）是一款基于 Kotlin、Compose Multiplatform 与 Miuix 构建的跨平台第三方即时通讯客户端统一仓库（Monorepo），包含 **Android** 与 **Desktop（Linux / macOS / Windows）** 双端客户端以及共享 KMP 模块，配合中继服务 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)（Icalingua Socket.IO 协议）使用。

## 仓库结构

```text
Hikaria/
├── shared/        # Kotlin Multiplatform 共享模块（模型、Bridge 协议、消息解析、基础组件与共享单测）
├── androidApp/    # Android 客户端（Jetpack Compose + Miuix + Media3 + Lottie + 后台保活/通知）
├── desktopApp/    # 桌面客户端（Compose Desktop + 桌面托盘/富媒体通知/原生桥接与安装包脚本）
├── docs/          # 架构与平台适配文档
└── gradle/        # Gradle 9.8.2 Wrapper 与 libs.versions.toml 统一版本目录
```

## 特性亮点

* **共享核心与双端一致体验**：协议层（`BridgeClient`、`BridgeJsonMapper`、Ed25519 认证、GFS/群相册/公告/精华/荣誉客户端）、消息格式化与 Markdown/LaTeX 解析、缓存策略及共享单测统一收拢于 `:shared`。
* **Android 端（`:androidApp`）**：
  * 基于 Miuix (`0.9.4`) 与 Jetpack Compose (`1.12.0`)，支持液态玻璃导航栏、自定义聊天壁纸与平板/折叠屏自适应双栏布局。
  * Coil 3 (`3.6.3`) + Media3 (`1.11.1`) + Lottie Compose (`6.7.1`)，支持图片编辑、视频播放、语音录制与波形播放、前台保活及通知栏快速回复。
  * 最低支持 Android 12（API 31），`compileSdk` / `targetSdk` 37，Java 21 字节码目标。
* **Desktop 端（`:desktopApp`）**：
  * 基于 Compose Multiplatform Desktop (`1.12.0`) 与 Miuix Desktop (`0.9.4`)，支持可拖拽多栏布局、窗口控制栏、剪贴板粘贴与文件拖拽。
  * 原生桌面集成：Linux StatusNotifier / `gdbus` 通知、Windows 原生 UTF-16 系统托盘 / DWM 集成、macOS 原生 Swift 桥接（`NSStatusItem`、`UNUserNotificationCenter`、融合标题栏、`AVFoundation`、`SMAppService`）。
  * JDK 25 运行与 `jpackage` 打包（支持 AppImage / Deb / Arch PKGBUILD / Windows `.exe` 安装器 / macOS `.dmg`）。
* **Hikaria-Voice 实时语音通话（可选）**：
  * 配合 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost) 的可选 `Hikaria-Voice` 模块，双端原生支持 WebRTC 实时语音通话、动态流体渐变界面、随音量呼吸的头像波纹光环及精致悬浮窗。

## 技术栈

| 维度 | 版本 / 说明 |
| :--- | :--- |
| Gradle | `9.8.2` |
| Kotlin / Compose | `2.4.21` / `1.12.0` |
| Miuix KMP | `0.9.4` |
| 图片加载 | Coil 3 (`3.6.3`) + `coil-network-okhttp` |
| 网络与加密 | OkHttp `4.12.0`、Socket.IO `2.1.2`、BouncyCastle `1.80`、Coroutines `1.10.2` |
| 实时语音（Hikaria-Voice） | Android `stream-webrtc-android:1.3.10` / Desktop `webrtc-java:1.0.2` |
| 工具链与目标 | 全仓库统一 **JDK 25 (`>= 25.0.5.1`)**；`:shared` 与 `:androidApp` 为 **Java 21** 字节码，`:desktopApp` 为 **JDK 25** |

## 构建与测试

> 请确保使用 **JDK 25 (`>= 25.0.5.1`)** 运行 Gradle。若需要构建 Android 模块，请配置 `ANDROID_HOME` 或在根目录 `local.properties` 中设置 `sdk.dir`。

```bash
# 运行共享模块与双端全部单元测试 + Android Debug APK
./gradlew :shared:desktopTest :shared:testAndroidHostTest :desktopApp:test :androidApp:testDebugUnitTest :androidApp:assembleDebug

# 仅构建/测试桌面端（无 Android SDK 环境会自动跳过 :androidApp，也可显式指定）
./gradlew :shared:desktopTest :desktopApp:test -Phikaria.desktopOnly=true

# 运行桌面客户端
./gradlew :desktopApp:run -Phikaria.desktopOnly=true

# 打包当前桌面平台应用分发包
./gradlew :desktopApp:createDistributable -Phikaria.desktopOnly=true

# 构建 Android Release APK（含 R8 混淆）
./gradlew :androidApp:assembleRelease
```

各桌面平台安装包构建脚本：

* **macOS DMG（含原生 Swift 桥接编译与可选签名公证）**：`bash desktopApp/packaging/macos/build-dmg.sh --arch arm64`
* **Windows Setup 安装器（需 Rust + MSVC）**：`pwsh -File desktopApp/packaging/windows/build-installer.ps1`
* **Arch Linux 打包**：`bash desktopApp/packaging/arch/build-pkg.sh`

## 服务端配合

本客户端需连接兼容 Icalingua Socket.IO 协议的 Bridge 中继服务，推荐使用配套服务端：

* [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)

## Hikaria-Voice 使用方式

**Hikaria-Voice** 作为可选模块接入服务端 Bridge（默认关闭）：

1. **服务端启用**：按 [Hikaria-Bifröst 的 Hikaria-Voice 文档](https://github.com/7yunluo/Hikaria-Bifrost/tree/develop/icalingua-voice-sidecar) 部署 Sidecar 并在 `config.yaml` 中设置 `voiceSidecar.enabled: true`。
2. **客户端自动识别**：客户端连接鉴权后自动接收 `voiceCall` 能力并在私聊顶栏右上角显示电话按钮；若服务端未启用该模块，通话入口保持隐藏，对日常聊天零侵入。
3. **Android 端**：
   * 首次拨打或接听时会请求麦克风权限；通话中支持听筒 / 扬声器 / 耳机 / 蓝牙路由切换。
   * 点击左上角最小化或按返回键可切换为**应用内可拖拽磁吸悬浮窗**（免权限）；切到后台后配合前台通话服务与来电通知保持音频不断，授予「显示在其他应用上层」权限后自动切换为**系统全局悬浮窗**（首次最小化时提供一键授权提示）。
4. **Desktop 端**：
   * 拨出或接听时弹出**独立无边框圆角通话窗口**，支持实时切换系统麦克风与扬声器设备。
   * 点击最小化（或关闭通话窗）会切换为**桌面置顶透明迷你悬浮胶囊**（可任意拖拽到屏幕任意位置，支持快捷静音、挂断和点击还原），同时主窗口聊天顶部也会显示动态渐变通话条。
5. **多端协同**：来电会同步推送到所有在线设备，先接听的设备接管语音通道，其余设备自动停止振铃；接管端异常断连 15 秒未恢复时服务端会自动挂断，防止幽灵通话。

## License

本项目基于 **GPL-3.0-or-later** 许可证开源，详见源码文件头声明。

## 免责声明

本开源项目仅用于学习和交流跨平台客户端架构与协议适配实现，请勿用于非法用途。因使用本项目产生的任何问题与后果由使用者自行承担，项目开发者不承担任何责任。
