# Hikaria 琉光

**Hikaria**（Hikaria 琉光）是一款基于 Kotlin、Compose Multiplatform 与 Miuix 构建的跨平台第三方即时通讯客户端统一仓库（Monorepo），包含 **Android** 与 **Desktop（Linux / macOS / Windows）** 双端客户端以及共享 KMP 模块，配合中继服务 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost)（Icalingua Socket.IO 协议）使用。

## 仓库结构

```text
Hikaria/
├── shared/        # Kotlin Multiplatform 共享模块（模型、Bridge 协议、消息解析、语音 UI/状态与共享单测）
├── androidApp/    # Android 客户端（Jetpack Compose + Miuix + Media3 + Lottie + 后台保活/通知）
├── desktopApp/    # 桌面客户端（Compose Desktop + 托盘/通知/原生桥接、内置 FFmpeg 与安装包脚本）
├── docs/          # 架构与平台适配文档
└── gradle/        # Gradle 9.8.2 Wrapper 与 libs.versions.toml 统一版本目录
```

## 核心功能特性

### AI 助手与智能工具

* **内置 AI 助手（双端）**：依托 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost) 服务端运行，支持**定时简报**与**排队插话**，可直接发送**图文看图**，并提供全宽气泡与全屏两种显示模式。
* **BYOK 与独立「AI」设置**：支持自定义 AI 服务提供商与模型分离管理，通过独立「AI」设置页集中配置助手、接口与工具权限。
* **隔离工作区与联网技能**：双端接入沙盒化 AI 工作区（支持文件读写、**Bash 终端与实时输出控制台**）以及联网搜索与网页抓取技能（含 `v1/tools/search` 连通测试，由模型按需自主决定条数与正文抓取）。
* **多模态总结与模糊检索**：
  * **后台消息总结**：支持可跳转的多模态后台消息总结、从「未读开始总结」、多级合并转发右键/长按快速总结及窗口内 AI 总结入口。
  * **AI 模糊聊天记录检索**：支持无缝流光动效，并兼容推理模型输出。

### 聊天与检索体验

* **Markdown、数学公式与格式化编辑器**：
  * 普通聊天消息支持**自动 Markdown 渲染**与一键「显示原文」切换，并支持通过 **`mirai` 私有协议**实现新老版本互通。
  * 支持扩展**数学公式（LaTeX）**、GFM 语法、自适应通栏网格表格、圆角行内代码胶囊与代码块高亮排版；双端输入框提供**格式化菜单**。
* **Quote 透明引用图片**：双端支持将引用消息生成透明引用图片（提供功能开关），并支持 Quote 内容 Markdown 渲染。
* **跨设备同步**：配合 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost) 支持**表情包双向同步**与**草稿实时同步**（双端提供设置开关）。
* **历史浏览与定位**：
  * **悬浮日期胶囊与日历子界面**：滚动时展示日期胶囊，支持按日期浏览并快速跳转历史消息。
  * **「只看 TA 的发言」双端全屏子视图**：从对话框升级为独立全屏/子视图，支持分页浏览与一键定位跳回原消息。
  * **会话图片墙**：自适应多列布局与动态加载，按 QQ 协议准确区分图片与表情。
  * **群聊 `@` 提及追踪与备注检索**：支持 `@` 提及追踪与一键跳转，支持通过好友/群备注检索联系人、群成员与 `@` 候选。
* **消息互动、表情与未读管理**：
  * **聊天记录截图导出**：支持多选消息生成聊天记录截图，并支持用户信息脱敏。
  * **批量转发、多选连选与复读**：转发弹窗支持多选目标（覆盖图片/视频/文件/语音/卡片等类型）；多选模式新增底部**「选到这里（xx 条）」**分界线与快捷连选按钮；支持 `+1` 复读队列与图片内容哈希匹配。
  * **撤回消散与重新编辑**：本人撤回消息自动触发粒子消散并删除原记录，保留灰条与会话内重新编辑；同样支持删除消息消散动画。
  * **表情回应与 QQ 表情资产**：双端支持右键/长按表情回应查看回应成员；内置 QQ 表情与超级表情资产已更新至 **540 个**。
  * **未读统计与会话筛选**：提供账号级「统计免打扰会话的未读」开关（默认关闭），免打扰群仅 `@我` 穿透强提醒（不计 `@全体成员`）；Android 会话列表新增「私聊」筛选标签。
  * **显示细节**：支持自定义图片/表情消息外显透传；非今日消息显示日期并跟随系统 12/24 小时制。

### 媒体与文件传输

* **群文件流式并发上传**：支持流式分片、并发任务队列、实时进度反馈、取消上传与大文件提交超时自适应。
* **看图、视频与表情**：支持大图分块渲染与高清缩放、查看器内一键转发、原生视频压缩缓存与秒传、发送后本地视频缓存复用、过期视频直链自动刷新重试、输入框待发媒体/附件预览与退格移除、表情面板当前页动图预览及低内存解码；Desktop 端视频播放采用音频主时钟驱动帧节奏，保障 60fps 音画同步；Android 端支持无上限图库快滑日期胶囊与聊天文件一键保存至 `Downloads`。

### 连接、登录与社交管理

* **多 Bridge 地址与自动更新**：支持配置多个 Bridge 服务地址、自动测速与手动切换；双端内置**自动检测更新**，有新版本时在设置图标显示红色感叹号气泡。
* **发送可靠性与幂等去重**：接入服务端发送幂等去重、状态查询、连接代际校验与两阶段回声对账，防止断线重连或卡顿重试导致重复发消息；隔离媒体上传连接池避免连接复用异常。
* **登录与鉴权**：Ed25519 公私钥认证、二维码登录与刷新、自选协议版本/自定义协议与签名服务器配置。
* **社交与群管理**：支持添加/删除好友、邀请好友进群，以及群管理、群公告、群相册、精华消息、群荣誉与群通知模式同步。

### 平台专属体验与性能优化

* **Android 端（`:androidApp`）**：
  * 基于 Miuix (`0.9.4`)、Jetpack Compose (`1.12.0`) 与液态玻璃（`kyant0/backdrop 2.0.1`），支持自定义聊天壁纸（自适应布局、裁剪编辑与深色压暗开关）和平板/折叠屏双栏自适应。
  * Coil 3 (`3.6.3`) + Media3 (`1.11.1`) + Lottie Compose (`6.7.1`)，支持图片编辑、视频播放、语音录制波形、前台保活与通知栏快速回复。
  * 最低支持 Android 12（API 31），`compileSdk` / `targetSdk` 37，Java 21 字节码目标。
* **Desktop 端（`:desktopApp`）**：
  * 基于 Compose Multiplatform Desktop (`1.12.0`) 与 Miuix Desktop (`0.9.4`)，支持可拖拽多栏布局、剪贴板粘贴、站内外拖拽投放至会话列表与输入框、原生触控滚动桥接。
  * 支持 Windows 图形渲染引擎自动切换与手动配置（规避虚拟屏 D3D12 垂直同步问题）、**Windows 开机自启管理与安装器选项配置**；Windows 安装包内置 FFmpeg 解码器。
  * 原生桌面集成：Linux StatusNotifier / `gdbus` 通知、Windows 原生 UTF-16 系统托盘 / DWM 集成、macOS 原生 Swift 桥接（`NSStatusItem`、`UNUserNotificationCenter`、融合标题栏、`AVFoundation`、`SMAppService`）。
  * JDK 25 运行与 `jpackage` 打包（支持 AppImage / Deb / Arch PKGBUILD 与 `pacman.ltd` 软件源 / Windows `.exe` 安装器 / macOS `.dmg`）。
* **共享架构与性能**：协议层（`BridgeClient`、`BridgeJsonMapper`、Ed25519 认证、GFS/群相册/公告/精华/荣誉客户端）、缓存策略及共享单测统一收拢于 `:shared`；双端均已落地 Compose 跨模块稳定性注解与重组隔离、SQLite WAL 本地缓存、媒体像素级降采样及动图离屏暂停。

## Hikaria-Voice 实时语音通话（可选）

**Hikaria-Voice** 作为可选模块接入服务端 Bridge（默认关闭），同时支持 **1v1 私聊与群语音通话**：

1. **服务端启用**：按 [Hikaria-Bifröst 的 Hikaria-Voice 文档](https://github.com/7yunluo/Hikaria-Bifrost/tree/develop/Hikaria-Voice-Sidecar) 部署 `Hikaria-Voice-Sidecar` 容器，并在 Bridge 的 `config.yaml` 中设置 `voiceSidecar.enabled: true`。
2. **客户端自动识别**：客户端鉴权后自动接收 `voiceCall` 能力，在私聊与群聊顶栏提供语音入口；若服务端未启用该模块，所有通话入口保持隐藏，对日常聊天零侵入。
3. **会话列表置顶语音区（双端）**：在会话列表「搜索会话」下方、置顶会话上方**内联**展示当前活跃通话与进行中的群语音（非浮层遮挡），点击即可回到通话或直接加入。
4. **群语音体验**：
   * 被动感知所有群的进行中语音状态；点击群聊语音入口弹出加入面板。
   * 群语音通话页面展示成员头像网格并实时同步发言/静音状态；个人退出群语音不会中断其他成员通话。
   * 当群语音全部结束时，群聊时间线会自动展示并持久化居中的「语音通话已结束」系统提示条。
5. **Android 端**：
   * 首次拨打/接听或加入时会请求麦克风权限；支持听筒 / 扬声器 / 耳机 / 蓝牙路由切换。
   * 采用动态流体渐变通话界面与随音量呼吸的头像波纹光环；最小化或按返回键切换为**应用内可拖拽磁吸悬浮窗**（免权限），授予「显示在其他应用上层」权限后自动升级为**系统全局悬浮窗**，配合前台通话服务与来电通知保持音频不断。
6. **Desktop 端**：
   * 拨出、接听或加入时弹出**独立无边框圆角通话窗口**，支持实时切换系统麦克风与扬声器设备。
   * 最小化或关闭通话窗后切换为**桌面置顶透明迷你悬浮胶囊**（可拖拽至屏幕任意位置，支持快捷静音、挂断与点击还原）。聊天面板顶部不重复展示已加入通话的横条，统一由左侧消息列表置顶卡片与悬浮胶囊承接（进入尚未加入的进行中群聊时保留蓝色加入提示条）。
7. **多端协同**：私聊来电会同步推送到所有在线设备，先接听的设备接管语音通道，其余设备自动停止振铃；持有端异常断连 15 秒未恢复时，服务端自动执行私聊挂断或群语音退出，防止幽灵通话。

## 技术栈

| 维度 | 版本 / 说明 |
| :--- | :--- |
| Gradle / AGP | `9.8.2` / `9.5.1` |
| Kotlin / Compose | `2.4.21` / `1.12.0` |
| Miuix KMP / Backdrop | `0.9.4` / `io.github.kyant0:backdrop:2.0.1` |
| 图片与媒体 | Coil 3 (`3.6.3`) + `coil-network-okhttp` + `coil-gif`、Media3 (`1.11.1`)、Lottie Compose (`6.7.1`) |
| 网络与加密 | OkHttp `4.12.0`、Socket.IO `2.1.2`、BouncyCastle `1.80`、Coroutines `1.10.2` |
| 本地存储与桌面集成 | `sqlite-jdbc:3.49.1.0`、`dbus-java:5.1.1`、`jna:5.19.1`、`TinyPinyin:2.0.3.RELEASE` |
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

## 更新日志

### v1.1.0 (2027-01-01)

以下更新汇总自 `v1.0.0..v1.1.0` 的全部提交（共 41 个 commit）。

#### AI 助手与总结

* **内置 AI 助手（双端）**：新增内置 AI 助手、定时简报与排队插话功能，迁移至 [Hikaria-Bifröst](https://github.com/7yunluo/Hikaria-Bifrost) 服务端运行。
* **提供商与模型管理**：新增 BYOK 自定义 AI 配置，分离 AI 服务提供商与模型管理；拆分独立「AI」设置项集中管理助手、接口与工具权限，并适配双端设置入口、右键/长按菜单与状态守卫。
* **对话与展示优化**：支持直接发送图文看图，新增全宽气泡与全屏显示模式（气泡模式保留右侧头像安全边界，全屏模式移除深色遮罩）；优化 AI 搜索切换胶囊的液态玻璃主题自适应样式；移除 Android 顶栏 AI 快捷入口。
* **沙盒工作区与联网技能**：双端支持隔离工作区文件读写、Bash 终端与实时输出控制台；新增联网搜索与网页抓取技能配置及 `v1/tools/search` 连通测试，并精简设置项由模型按需自动决定条数与正文抓取。
* **AI 总结与检索**：新增可跳转多模态后台消息总结、AI 模糊聊天记录检索（含无缝流光动效并兼容推理模型输出）；双端新增多级合并转发右键/长按快速总结与窗口内 AI 总结入口（支持后台总结）。
* **稳定性修复**：修复侧边栏排版与服务端流式回复落盘被吞问题；修复查看中收到新回复与退出会话时未读红点回弹（同步推进已读时间）；修复从「未读开始总结」时未携带进房前未读条数与锚点消息 ID 的问题。

#### Markdown、数学公式与聊天渲染

* **普通聊天自动 Markdown 与私有协议互通**：普通聊天支持自动 Markdown 渲染与「显示原文」切换，并支持通过 `mirai` 私有协议互通。
* **Quote 引用图片**：双端新增 Quote 透明引用图片生成功能及更多功能开关，并支持 Quote 内容 Markdown 渲染。
* **排版与编辑器增强**：重绘自适应通栏网格表格、圆角行内代码胶囊与代码块高亮排版；扩展数学公式与 GFM 语法支持，并在双端输入框新增格式化菜单。

#### 聊天交互、表情与会话管理

* **消息撤回与重编辑**：本人撤回消息自动消散删除原记录，保留灰条并支持会话内重新编辑；消除编辑重发撤回时的列表跳动，优化灰条淡入与粒子坐标对齐。
* **消息多选连选**：双端新增底部「选到这里（xx 条）」分界线与快捷连选按钮。
* **表情回应与资产更新**：双端新增表情回应右键/长按查看回应成员弹出菜单；更新双端 QQ 表情与超级表情资产至 540 个并补齐 360–524 中文名称；修复部分动态表情播放结束或暂停后停留在空白帧的问题。
* **未读统计与会话筛选**：
  * 新增「统计免打扰会话的未读」开关（默认关闭，账号级跨端偏好同步），未读筛选、群助手过滤、悬浮胶囊及角标同步生效，并修复悬浮胶囊在优先级模式下未按阈值过滤的问题。
  * 将 `@全体成员` 移出未读统计与强提醒筛选器，仅保留 `@我` 穿透免打扰（系统通知弹窗与「屏蔽 `@全体成员` 强提醒」开关保持原逻辑不变）。
  * Android 会话列表新增「私聊」筛选标签。

#### 自动更新与桌面平台集成

* **自动检测更新**：双端新增自动检测更新功能，有新版本时在设置图标显示红色感叹号气泡。
* **Windows 体验增强**：支持开机自启管理、系统托盘集成增强与安装器选项配置。
* **Arch Linux 发行源**：CI 支持自动将 Arch 软件包发布至 `pacman.ltd` 源，区分 `hikaria-desktop` 与 `hikaria-desktop-nightly` 并补充 OIDC 发布权限。

#### 稳定性、音视频、协议与构建修复

* **发送可靠性与防重复**：接入服务端发送幂等去重与状态查询，增加连接代际校验、原子重试锁、两阶段回声对账及重试前历史校验，防止卡顿或重试导致重复发送；隔离媒体上传连接池并关闭连接复用，修复发图触发 `unexpected end of stream`；修复发送后草稿残留粘滞问题。
* **视频播放与缓存**：桌面端视频播放改为音频主时钟驱动帧节奏，新增有效帧率上限、4 槽帧缓冲池与过载降级，修复 60fps 视频慢动作、音画不同步及子进程泄漏竞态；完善双端本地视频缓存复用与别名映射，避免刚发送的视频播放时重复下载；修复 `MediaCacheManager` 启动索引加载与 `aliasCachedEntry` 并发竞态；自动刷新过期视频直链重试并隔离 NT 图片与视频 URL 解析。
* **崩溃与 CI 修复**：修复桌面端 Skiko OpenGL 重绘混用帧时钟导致弹簧动画 `NaN` 崩溃；修复多文本选区跨 RTL 边界拖选触发 `getPathForRange` 崩溃；修复 ARM64 Skottie 末帧空白单测失败与 macOS DMG 打包 `Resource busy` 问题。

## License

本项目基于 **GPL-3.0-or-later** 许可证开源，详见源码文件头声明。

## 免责声明

本开源项目仅用于学习和交流跨平台客户端架构与协议适配实现，请勿用于非法用途。因使用本项目产生的任何问题与后果由使用者自行承担，项目开发者不承担任何责任。
