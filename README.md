# Hikaria-Desktop

**Hikaria-Desktop**（Hikaria 琉光 桌面客户端）是一款基于 Kotlin 与 Compose Multiplatform 构建的跨平台第三方即时通讯桌面客户端，配合中继服务 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)（Icalingua Socket.IO 协议）使用。

## 特性

* **现代桌面界面**
  * 基于 **Compose Multiplatform Desktop** 与 **Miuix** 构建，提供自定义窗口控制栏、可拖拽调节宽度的多栏布局、玻璃拟态面板与自定义聊天壁纸。
* **完整的消息与富媒体体验**
  * 支持文本、Markdown、经典表情与 Lottie 动画表情、本地贴纸面板、图片查看器、视频播放、语音录制与播放、文件及卡片消息。
  * 支持剪贴板图片粘贴、文件拖拽发送、消息回复、撤回、表情回应与合并转发。
* **会话与群组管理**
  * 支持会话分组、置顶/屏蔽、全局消息搜索、云端历史记录回溯与本地 SQLite 缓存。
  * 支持群文件（GFS）管理、群公告、群相册、群精华消息、群荣誉、群活跃数据与群管理。
* **系统集成与认证**
  * 支持 Linux StatusNotifier、Windows 原生 UTF-16 系统托盘与 macOS 原生 `NSStatusItem` 菜单栏托盘及 Dock 未读角标。
  * 支持 Linux `gdbus` 与 macOS `UNUserNotificationCenter` 富媒体交互通知（头像/图片预览、标为已读、内联回复、撤回清除）。
  * 支持融合透明标题栏（macOS）、深浅色实时跟随、原生访达/Portal 文件选择器、富剪贴板（含 GIF/TIFF/文件列表）、麦克风 TCC 权限闭环与开机自启。
  * 支持 Ed25519 私钥认证连接 Bridge。

## 技术栈

* **语言与 UI**：Kotlin `2.4.21`、Compose Multiplatform `1.12.0`、Miuix Desktop (`0.9.4`)
* **网络与协议**：OkHttp、Socket.IO Client、BouncyCastle（Ed25519）
* **媒体与存储**：Coil 3、SQLite JDBC
* **桌面集成**：`dbus-java`（Linux 通知与托盘）、JNA（Windows DWM/原生托盘）、Swift 原生桥接 `libhikaria_macos.dylib`（macOS AppKit / UserNotifications / AVFoundation / SMAppService）
* **JDK 要求**：JDK 25（要求 `>= 25.0.5.1`）

## 构建与运行

```bash
# 运行单元测试
./gradlew test

# 直接运行桌面客户端
./gradlew run

# 打包当前平台安装包（AppImage / Deb / EXE / DMG）
./gradlew packageDistributionForCurrentOS

# 在 macOS 上编译原生桥接动态库并构建 DMG（可选签名与公证）
bash native/macos/build-dylib.sh --arch arm64
bash packaging/macos/build-dmg.sh --arch arm64
```

Arch Linux 打包脚本位于 [`packaging/arch/`](packaging/arch/)。
Windows 自定义琉光主题 `.exe` 安装器（需 Rust 与 MSVC 工具链）构建脚本位于 [`packaging/windows/build-installer.ps1`](packaging/windows/build-installer.ps1)。
macOS 原生 Swift 桥接源码与 DMG 打包/签名公证脚本位于 [`native/macos/`](native/macos/) 与 [`packaging/macos/`](packaging/macos/)。

## 服务端配合

本客户端需连接兼容 Icalingua Socket.IO 协议的 Bridge 中继服务，推荐使用配套服务端：

* [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)

在设置中填入 Bridge 服务地址与 Ed25519 私钥即可完成连接与登录。

## License

本项目基于 **GPL-3.0-or-later** 许可证开源，详见源码文件头声明。

## 免责声明

本开源项目仅用于学习和交流桌面端架构与协议适配实现，请勿用于非法用途。因使用本项目产生的任何问题与后果由使用者自行承担，项目开发者不承担任何责任。
