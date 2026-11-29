# Hikaria-Android

**Hikaria-Android**（Hikaria 琉光 Android 客户端）是一款基于 Kotlin 与 Jetpack Compose 构建的现代第三方即时通讯客户端，配合中继服务 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)（Icalingua Socket.IO 协议）使用。

## 特性

* **现代界面与宽屏适配**
  * 基于 **Miuix** 与 Jetpack Compose 构建，包含液态玻璃风格导航栏与毛玻璃组件。
  * 支持自定义聊天壁纸，以及平板 / 折叠屏设备的自适应双栏布局。
* **完整的消息与富媒体体验**
  * 支持文本、Markdown、经典表情与 Lottie 动画表情、本地贴纸库、图片（多图预览与原图发送）、视频、语音录制与波形播放、文件及卡片消息。
  * 支持消息回复、撤回、表情回应、多选合并转发与系统分享接收。
* **会话与群组管理**
  * 支持会话分组、置顶/屏蔽会话、未读跳转、全局跨会话消息搜索与单聊/群聊云端历史回溯。
  * 支持群文件（GFS）浏览与上传下载、群公告、群相册、群精华消息、群荣誉与群管理功能。
* **后台保活与安全认证**
  * 内置前台服务、WorkManager 保活及通知栏快速回复。
  * 支持 Ed25519 私钥认证连接 Bridge，支持本地缓存与媒体存储占用管理。

## 技术栈

* **语言与 UI**：Kotlin、Jetpack Compose、Miuix (`0.9.4`)
* **网络与协议**：OkHttp、Socket.IO Client、BouncyCastle（Ed25519）
* **媒体与动画**：Coil（含 GIF）、Media3 ExoPlayer / Transformer、Lottie Compose
* **最低系统要求**：Android 12（API 31）及以上（`compileSdk` / `targetSdk` 37，JDK 17）

## 构建与测试

1. 在项目根目录确保已配置 Android SDK（可通过 `ANDROID_HOME` 环境变量或 `local.properties` 中的 `sdk.dir` 指定）。
2. 运行单元测试与构建：

```bash
# 运行本地单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK
./gradlew assembleRelease
```

## 服务端配合

本客户端需连接兼容 Icalingua Socket.IO 协议的 Bridge 中继服务，推荐使用配套服务端：

* [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)

在应用设置中填入 Bridge 服务地址与 Ed25519 私钥即可完成连接与登录。

## License

本项目基于 **GPL-3.0-or-later** 许可证开源，详见源码文件头声明。

## 免责声明

本开源项目仅用于学习和交流移动端架构与协议适配实现，请勿用于非法用途。因使用本项目产生的任何问题与后果由使用者自行承担，项目开发者不承担任何责任。
