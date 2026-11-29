// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.CacheSizeLimit
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.KeepMediaPeriod
import im.yunluo7.hikaria.data.MAX_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.VideoPlaybackMode
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DetectedDisplayScale
import im.yunluo7.hikaria.platform.snapUiScale
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.theme.AccentSlotChoice
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.LIULI_DEFAULT_SEED
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.LocalEffectiveSeedArgb
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.LocalWallpaperAnalysis
import im.yunluo7.hikaria.ui.theme.OtherBubbleChoice
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import im.yunluo7.hikaria.ui.theme.SelfBubbleChoice
import im.yunluo7.hikaria.ui.theme.SenderNameColorMode
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.WallpaperSeedExtractor
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import im.yunluo7.hikaria.ui.theme.themeSliderColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextButtonColors
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

private val SETTINGS_TABS = listOf(
    "Bridge 与账号",
    "外观",
    "布局与排版",
    "通知与托盘",
    "存储与缓存",
)

private val APPEARANCE_SUB_TABS = listOf(
    "材质",
    "壁纸",
    "配色",
)

private val COMPACT_BTN_PADDING = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

@Composable
fun SettingsDialog(
    store: AppStore,
    paths: DesktopPaths? = null,
    initialTab: Int = 0,
    detectedDisplayScale: DetectedDisplayScale = DetectedDisplayScale.DEFAULT,
    onRedetectDisplayScale: () -> Unit = {},
    onOpenSelfProfile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, SETTINGS_TABS.lastIndex)) }

    LaunchedEffect(activeTab) {
        if (activeTab == 0 && store.isBridgeConnected) {
            store.refreshIgnoredChats(showErrorToast = false)
        }
        if (activeTab == 4) {
            store.refreshStorageUsage()
        }
    }

    DesktopModalDialog(
        title = "偏好设置",
        subtitle = "Hikaria 桌面端 · ${SETTINGS_TABS[activeTab]}",
        onDismiss = onDismiss,
        width = 840.dp,
        maxHeight = 680.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 540.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(156.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SETTINGS_TABS.forEachIndexed { idx, label ->
                    val selected = idx == activeTab
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) liuli.brand else Color.Transparent)
                            .clickable { activeTab = idx }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) liuli.onBrand else liuli.onGlass,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (activeTab) {
                    0 -> BridgeSettingsTab(store, onOpenSelfProfile, onDismiss)
                    1 -> AppearanceSettingsTab(store)
                    2 -> LayoutTypographyTab(store, detectedDisplayScale, onRedetectDisplayScale)
                    3 -> NotificationTrayTab(store)
                    4 -> StorageSettingsTab(store, paths)
                }
            }
        }
    }
}

@Composable
private fun BridgeSettingsTab(
    store: AppStore,
    onOpenSelfProfile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val prefs = store.prefsState

    var serverUrl by remember(prefs.bridgeConfig.serverUrl) { mutableStateOf(prefs.bridgeConfig.serverUrl) }
    var privateKey by remember(prefs.bridgeConfig.privateKey) { mutableStateOf(prefs.bridgeConfig.privateKey) }
    var showKey by remember { mutableStateOf(false) }

    val derivedPub = remember(privateKey) {
        if (Ed25519Auth.isValidPrivateKeyHex(privateKey)) Ed25519Auth.derivePublicKeyHex(privateKey) else ""
    }

    SettingsGroupCard("Bridge 服务连接") {
        DesktopCompactTextField(
            value = serverUrl,
            onValueChange = { serverUrl = it },
            placeholder = "Bridge 地址 (http/https)",
            modifier = Modifier.fillMaxWidth(),
        )
        DesktopCompactTextField(
            value = privateKey,
            onValueChange = { privateKey = it },
            placeholder = "Ed25519 私钥 (64 位 Hex)",
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (derivedPub.isNotBlank()) {
            Text(
                text = "派生公钥：$derivedPub",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        DesktopPlatform.copyTextToClipboard(derivedPub)
                        store.emitLocalToast("已复制公钥")
                    }
                    .padding(vertical = 2.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsActionBtn(if (showKey) "隐藏私钥" else "显示私钥") { showKey = !showKey }
            SettingsActionBtn("测试连通性") {
                store.updateBridgeConfig(serverUrl, privateKey, autoConnect = false)
                scope.launch { store.testBridgeConnection() }
            }
            SettingsActionBtn("保存并连接", primary = true) {
                store.updateBridgeConfig(serverUrl, privateKey, autoConnect = true)
            }
        }

        val connStatusText = when (val cs = store.connectionState) {
            ConnectionState.Idle -> null
            ConnectionState.Testing -> "正在探测 Bridge…"
            is ConnectionState.Reachable -> "服务可达 (${cs.latencyMs}ms · ${cs.detail})"
            is ConnectionState.Unreachable -> "连接探测失败：${cs.error}"
        }
        if (connStatusText != null) {
            Text(text = connStatusText, fontSize = 12.sp, color = liuli.brand)
        }
    }

    SettingsGroupCard("账号与登录状态") {
        val statusLabel = when (val ss = store.sessionState) {
            BridgeSessionState.Disconnected -> "未连接"
            BridgeSessionState.Connecting -> "正在连接 Bridge…"
            is BridgeSessionState.Authenticating -> "正在 Ed25519 鉴权…"
            is BridgeSessionState.NeedSetup -> "等待登录 QQ (${ss.errorMessage ?: "扫码/密码"})"
            is BridgeSessionState.Connected -> "已在线：${ss.account.nick} (${ss.account.uin}) · 状态：${store.currentOnlineStatus.label}"
            is BridgeSessionState.AuthFailed -> "鉴权失败：${ss.reason}"
            is BridgeSessionState.Error -> "连接异常：${ss.reason}"
        }
        Text(text = statusLabel, fontSize = 13.sp, color = liuli.onGlass)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (store.isBridgeConnected) {
                SettingsActionBtn("个人资料与状态", primary = true) {
                    onDismiss()
                    onOpenSelfProfile()
                }
                SettingsActionBtn("重新登录 QQ") { store.reLoginQq() }
                SettingsActionBtn("断开连接") { store.disconnectBridge() }
            } else {
                SettingsActionBtn("立即连接", primary = true) { store.connectBridge() }
                if (store.sessionState is BridgeSessionState.NeedSetup) {
                    SettingsActionBtn("打开 QQ 登录窗") { store.openLoginDialog() }
                }
            }
        }
    }

    SettingsGroupCard("Bridge 同步") {
        SettingsSwitchRow(
            title = "通过 Bridge 同步表情包",
            summary = "开启后与 Bridge 双向同步本地表情目录",
            checked = prefs.bridgeStickerSync,
            onCheckedChange = { store.setBridgeStickerSyncEnabled(it) },
        )
        if (prefs.bridgeStickerSync && store.isBridgeConnected && store.supportsBridgeStickerSync) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsActionBtn(
                    text = if (store.isSyncingStickers) "同步中…" else "立即同步",
                    primary = true,
                    enabled = !store.isSyncingStickers,
                ) {
                    store.syncLocalStickersWithBridge(manual = true)
                }
            }
        }
    }

    if (store.ignoredChats.isNotEmpty()) {
        SettingsGroupCard("已忽略的会话 (${store.ignoredChats.size})") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                store.ignoredChats.forEach { ignored ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${ignored.name} (${ignored.id})",
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        SettingsActionBtn("恢复显示") { store.unignoreChat(ignored.id) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsTab(store: AppStore) {
    val liuli = LocalLiuliPalette.current
    val prefs = store.prefsState
    val glass = prefs.glassSettings
    val roles = prefs.colorRoles
    val analysis = LocalWallpaperAnalysis.current
    val effectiveSeed = LocalEffectiveSeedArgb.current
    val mismatch = WallpaperSeedExtractor.isWallpaperThemeMismatch(analysis?.averageLuminance, liuli.isDark)

    var subTab by remember { mutableIntStateOf(0) }

    // 顶部分段切换：材质 / 壁纸 / 配色
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        APPEARANCE_SUB_TABS.forEachIndexed { idx, label ->
            val selected = subTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) liuli.brand else Color.Transparent)
                    .clickable { subTab = idx }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) liuli.onBrand else liuli.onGlass,
                )
            }
        }
    }

    when (subTab) {
        0 -> {
            // ── 材质页 ──
            SettingsGroupCard("主题") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "明暗主题",
                        fontSize = 13.sp,
                        color = liuli.onGlass,
                        modifier = Modifier.weight(1f),
                    )
                    SegmentedPillRow(
                        options = ThemeMode.entries.map { it to it.label },
                        selected = prefs.themeMode,
                        onSelect = store::setThemeMode,
                    )
                }
                SettingsSwitchRow(
                    title = "实时毛玻璃 Backdrop",
                    summary = "外层浮窗面板采样底层壁纸，内层气泡与卡片保持清晰对比",
                    checked = prefs.liquidGlassEnabled,
                    onCheckedChange = store::setLiquidGlassEnabled,
                )
            }

            SettingsGroupCard("材质") {
                SettingsSliderRow(
                    label = "材质模糊",
                    hint = "玻璃层的背景模糊半径",
                    valueText = "${glass.blurDp.roundToInt()} px",
                    value = glass.blurDp,
                    range = 0f..40f,
                    onValueChange = { store.setGlassSettings(glass.copy(blurDp = it)) },
                )
                SettingsSliderRow(
                    label = "不透明度（浅色）",
                    hint = "浅色模式下亚克力底的实底比例，过低会影响可读性",
                    valueText = formatDec(glass.opacityLight),
                    value = glass.opacityLight,
                    range = 0.10f..0.92f,
                    onValueChange = { store.setGlassSettings(glass.copy(opacityLight = it)) },
                )
                SettingsSliderRow(
                    label = "不透明度（深色）",
                    hint = "深色模式下亚克力底的实底比例，过低会影响可读性",
                    valueText = formatDec(glass.opacityDark),
                    value = glass.opacityDark,
                    range = 0.10f..0.92f,
                    onValueChange = { store.setGlassSettings(glass.copy(opacityDark = it)) },
                )
                SettingsSliderRow(
                    label = "泛光强度",
                    hint = "品牌色在面板边缘的发光量",
                    valueText = formatDec(glass.glowStrength),
                    value = glass.glowStrength,
                    range = 0f..1.0f,
                    onValueChange = { store.setGlassSettings(glass.copy(glowStrength = it)) },
                )
                SettingsSliderRow(
                    label = "阴影强度",
                    hint = "玻璃卡片的投影浓度",
                    valueText = formatDec(glass.shadowStrength),
                    value = glass.shadowStrength,
                    range = 0f..1.0f,
                    onValueChange = { store.setGlassSettings(glass.copy(shadowStrength = it)) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("气泡背景", fontSize = 13.sp, color = liuli.onGlass)
                        Text("透明时按不透明度降低气泡底色", fontSize = 11.sp, color = liuli.onGlassSecondary)
                    }
                    SegmentedPillRow(
                        options = listOf(false to "有底色", true to "透明"),
                        selected = glass.bubbleClear,
                        onSelect = { store.setGlassSettings(glass.copy(bubbleClear = it)) },
                    )
                }

                SettingsSliderRow(
                    label = "亮色主题遮罩",
                    hint = "亮色主题下盖在壁纸上的遮罩，过低会影响可读性",
                    valueText = formatDec(glass.scrimLightAlpha),
                    value = glass.scrimLightAlpha,
                    range = 0f..0.80f,
                    onValueChange = { store.setGlassSettings(glass.copy(scrimLightAlpha = it)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("遮罩颜色", fontSize = 12.sp, color = liuli.onGlassSecondary, modifier = Modifier.weight(1f))
                    SegmentedPillRow(
                        options = listOf(false to "亮", true to "暗"),
                        selected = glass.scrimLightDarkTint,
                        onSelect = { store.setGlassSettings(glass.copy(scrimLightDarkTint = it)) },
                    )
                }

                SettingsSliderRow(
                    label = "暗色主题遮罩",
                    hint = "暗色主题下盖在壁纸上的遮罩，过低会影响可读性",
                    valueText = formatDec(glass.scrimDarkAlpha),
                    value = glass.scrimDarkAlpha,
                    range = 0f..0.80f,
                    onValueChange = { store.setGlassSettings(glass.copy(scrimDarkAlpha = it)) },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("遮罩颜色", fontSize = 12.sp, color = liuli.onGlassSecondary, modifier = Modifier.weight(1f))
                    SegmentedPillRow(
                        options = listOf(false to "暗", true to "亮"),
                        selected = glass.scrimDarkLightTint,
                        onSelect = { store.setGlassSettings(glass.copy(scrimDarkLightTint = it)) },
                    )
                }
                Text(
                    text = "遮罩颜色：「亮」盖一层白，「暗」盖一层黑。",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "恢复默认",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                store.setGlassSettings(
                                    LiuliGlassSettings(
                                        followWallpaperSeed = glass.followWallpaperSeed,
                                        wallpaperFitCover = glass.wallpaperFitCover,
                                        fontFamilyName = glass.fontFamilyName,
                                    ),
                                )
                                store.emitLocalToast("已恢复材质与遮罩默认值")
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                    Text(
                        text = "恢复全部外观默认",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                store.setThemeMode(ThemeMode.SYSTEM)
                                store.setColorSource(ColorSource.SYSTEM)
                                store.setSeedColor(LIULI_DEFAULT_SEED)
                                store.setColorSource(ColorSource.SYSTEM)
                                store.setColorRoles(LiuliColorRoles())
                                store.setGlassSettings(LiuliGlassSettings())
                                store.setGlobalChatWallpaper(ChatWallpaper())
                                store.setSenderNameColorMode(SenderNameColorMode.ANDROID_SEVEN_COLOR)
                                store.setMarkdownEnabled(true)
                                store.emitLocalToast("已恢复全部外观设置")
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }

        1 -> {
            // ── 壁纸页 ──
            if (mismatch) {
                SettingsGroupCard("壁纸亮度与主题冲突") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (liuli.isDark) {
                                "当前壁纸偏亮而处于深色模式，建议切换浅色模式或调高遮罩"
                            } else {
                                "当前壁纸偏暗而处于浅色模式，建议切换深色模式或调高遮罩"
                            },
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        SettingsActionBtn(if (liuli.isDark) "切为浅色" else "切为深色", primary = true) {
                            store.setThemeMode(if (liuli.isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                        }
                    }
                }
            }

            SettingsGroupCard("壁纸选择与填充") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "当前：${ChatWallpaperPresets.displayName(prefs.globalChatWallpaper)}",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    SettingsActionBtn("选择图片…", primary = true) {
                        val file = DesktopPlatform.pickOpenFiles(
                            title = "选择壁纸图片",
                            multiSelection = false,
                            extensions = listOf("png", "jpg", "jpeg", "webp"),
                        ).firstOrNull()
                        if (file != null && !store.importWallpaperFromFile(file, roomId = null)) {
                            store.emitLocalToast("导入壁纸失败")
                        }
                    }
                    if (prefs.globalChatWallpaper.type != ChatWallpaperType.DEFAULT) {
                        SettingsActionBtn("清除壁纸") {
                            store.setGlobalChatWallpaper(ChatWallpaper())
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("填充方式", fontSize = 12.sp, color = liuli.onGlassSecondary, modifier = Modifier.weight(1f))
                    SegmentedPillRow(
                        options = listOf(true to "铺满裁剪", false to "完整居中"),
                        selected = glass.wallpaperFitCover,
                        onSelect = { store.setGlassSettings(glass.copy(wallpaperFitCover = it)) },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChatWallpaperPresets.all.forEach { preset ->
                        val active = prefs.globalChatWallpaper.presetId == preset.id
                        ChoiceChip(preset.name, active) { store.setGlobalChatWallpaper(preset.wallpaper) }
                    }
                }
                if (prefs.globalChatWallpaper.type == ChatWallpaperType.IMAGE) {
                    SettingsSliderRow(
                        label = "图片暗化叠加",
                        valueText = "${(prefs.globalChatWallpaper.dimAlpha * 100).roundToInt()}%",
                        value = prefs.globalChatWallpaper.dimAlpha,
                        range = 0f..0.7f,
                        onValueChange = { store.setGlobalChatWallpaper(prefs.globalChatWallpaper.copy(dimAlpha = it)) },
                    )
                    SettingsSliderRow(
                        label = "底层壁纸模糊",
                        valueText = "${prefs.globalChatWallpaper.blurDp.roundToInt()} dp",
                        value = prefs.globalChatWallpaper.blurDp,
                        range = 0f..24f,
                        onValueChange = { store.setGlobalChatWallpaper(prefs.globalChatWallpaper.copy(blurDp = it)) },
                    )
                }
            }
        }

        else -> {
            // ── 配色页 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(liuli.brand),
                )
                Text(
                    text = "壁纸取色 ${formatHexRgb(effectiveSeed)} → 品牌 ${formatHexRgb(liuli.brand.toArgb())}",
                    fontSize = 12.sp,
                    color = liuli.onGlass,
                )
            }

            SettingsGroupCard("取色来源") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ColorSource.entries.forEach { src ->
                        ChoiceChip(src.label, prefs.colorSource == src) { store.setColorSource(src) }
                    }
                }
                if (prefs.colorSource == ColorSource.SYSTEM) {
                    SettingsSwitchRow(
                        title = "从壁纸主色自动派生 M3 色板",
                        summary = "更换图片或渐变壁纸时自动提取主色与 +60° 第三色",
                        checked = glass.followWallpaperSeed,
                        onCheckedChange = { store.setGlassSettings(glass.copy(followWallpaperSeed = it)) },
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaletteSeeds.presets.forEach { argb ->
                            val selected = prefs.seedColor == argb
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) liuli.onGlass else Color.White.copy(alpha = 0.4f),
                                        shape = CircleShape,
                                    )
                                    .clickable { store.setSeedColor(argb) },
                            )
                        }
                    }
                }
            }

            SettingsGroupCard("配色角色分配") {
                RoleSlotSection(
                    label = "强调色",
                    hint = "链接、按钮、@ 提及、开关等使用的颜色。",
                ) {
                    AccentSlotChoice.entries.forEach { slot ->
                        ChoiceChip(slot.label, roles.accent == slot) { store.setColorRoles(roles.copy(accent = slot)) }
                    }
                }
                RoleSlotSection(
                    label = "选中项",
                    hint = "会话列表、侧边栏、分段按钮中当前选中项的底色。",
                ) {
                    AccentSlotChoice.entries.forEach { slot ->
                        ChoiceChip(slot.label, roles.selected == slot) { store.setColorRoles(roles.copy(selected = slot)) }
                    }
                }
                RoleSlotSection(
                    label = "自己的气泡",
                    hint = "主色 / 次色 / 第三色为柔和底色；实底为高对比主色；中性与对方一致；反相为相反明暗。",
                ) {
                    SelfBubbleChoice.entries.forEach { c ->
                        ChoiceChip(c.label, roles.selfBubble == c) { store.setColorRoles(roles.copy(selfBubble = c)) }
                    }
                }
                RoleSlotSection(
                    label = "对方的气泡",
                    hint = "中性为半透明玻璃，选主/次/第三色即为实底气泡。",
                ) {
                    OtherBubbleChoice.entries.forEach { c ->
                        ChoiceChip(c.label, roles.otherBubble == c) { store.setColorRoles(roles.copy(otherBubble = c)) }
                    }
                }

                SettingsLabelRow("群成员昵称着色")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SenderNameColorMode.entries.forEach { m ->
                        ChoiceChip(m.label, prefs.senderNameColorMode == m) { store.setSenderNameColorMode(m) }
                    }
                }
                SettingsSwitchRow(
                    title = "Markdown 渲染",
                    summary = "支持标题、粗体、行内代码、代码块与表格",
                    checked = prefs.markdownEnabled,
                    onCheckedChange = store::setMarkdownEnabled,
                )

                // 实时气泡与选中预览
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(liuli.otherBubble)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("对方消息气泡示例 · 次色/中性槽", fontSize = 12.sp, color = liuli.onOtherBubble)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(12.dp))
                            .background(liuli.selfBubble)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("我方消息气泡示例 · 品牌强调色", fontSize = 12.sp, color = liuli.onSelfBubble)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(liuli.selectedContainer)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("选中会话预览条目", fontSize = 12.sp, color = liuli.onSelectedContainer, modifier = Modifier.weight(1f))
                        Text("Brand", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = liuli.brand)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutTypographyTab(
    store: AppStore,
    detectedDisplayScale: DetectedDisplayScale,
    onRedetectDisplayScale: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val prefs = store.prefsState
    val systemFonts = remember { DesktopPlatform.listSystemFontFamilies() }
    var fontQuery by remember { mutableStateOf("") }
    var showFontList by remember { mutableStateOf(false) }
    var draftUiScale by remember { mutableStateOf<Float?>(null) }

    SettingsGroupCard("窗口标题栏模式") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WindowTitleBarMode.entries.forEach { mode ->
                val selected = prefs.titleBarMode == mode
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) liuli.selectedContainer else liuli.surfaceCardSubtle)
                        .border(
                            1.dp,
                            if (selected) liuli.brand.copy(alpha = 0.55f) else liuli.hairline,
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { store.setTitleBarMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                    )
                    Text(
                        text = mode.hint,
                        fontSize = 11.sp,
                        color = if (selected) liuli.onSelectedContainer.copy(alpha = 0.8f) else liuli.onGlassSecondary,
                    )
                }
            }
        }
    }

    SettingsGroupCard("四岛布局控制") {
        SettingsLabelRow("最左侧导航岛显示方式")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LeftNavMode.entries.forEach { m ->
                ChoiceChip(m.label, prefs.leftNavMode == m) { store.setLeftNavMode(m) }
            }
        }
        SettingsSwitchRow(
            title = "默认展开右侧群成员/信息栏 (Ctrl + \\)",
            summary = "可拖拽分隔条自由调整列表与侧栏宽度",
            checked = prefs.rightSidePanelExpanded,
            onCheckedChange = store::setRightSidePanelExpanded,
        )
    }

    SettingsGroupCard("界面缩放与字体排版") {
        val detectedPercent = (detectedDisplayScale.effectiveSystemScale * 100).roundToInt()
        val autoScale = detectedDisplayScale.additionalUiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
        val activeScale = if (prefs.followSystemUiScale) autoScale else prefs.uiScale
        val followSummary = if (detectedDisplayScale.additionalUiScale == 1.0f &&
            detectedDisplayScale.effectiveSystemScale > 1.02f
        ) {
            "已检测到系统缩放 $detectedPercent%（${detectedDisplayScale.source}），应用已由系统/桌面环境缩放"
        } else {
            "当前检测结果：$detectedPercent%（${detectedDisplayScale.source}）"
        }

        SettingsSwitchRow(
            title = "跟随系统缩放（自动检测）",
            summary = followSummary,
            checked = prefs.followSystemUiScale,
            onCheckedChange = { enabled ->
                draftUiScale = null
                store.setFollowSystemUiScale(enabled)
                if (enabled) {
                    onRedetectDisplayScale()
                }
            },
        )

        val sliderValue = draftUiScale ?: activeScale
        val previewSnapped = snapUiScale(sliderValue)
        SettingsSliderRow(
            label = "全局界面缩放 (快捷键 Ctrl + / - / 0)",
            valueText = when {
                draftUiScale != null -> "${(previewSnapped * 100).roundToInt()}% (松开生效)"
                prefs.followSystemUiScale -> "自动 ${(activeScale * 100).roundToInt()}%"
                else -> "${(prefs.uiScale * 100).roundToInt()}%"
            },
            hint = when {
                draftUiScale != null -> "松开鼠标后应用新的界面缩放"
                prefs.followSystemUiScale -> "当前自动跟随系统缩放；拖动滑块可切换为手动缩放"
                else -> "拖动滑块预览比例，松开后生效"
            },
            value = sliderValue,
            range = MIN_UI_SCALE..MAX_UI_SCALE,
            onValueChange = { raw ->
                draftUiScale = raw.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
            },
            onValueChangeFinished = {
                val target = draftUiScale?.let(::snapUiScale)
                draftUiScale = null
                if (target != null) {
                    store.setUiScale(target)
                }
            },
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsActionBtn("重新检测系统缩放") {
                draftUiScale = null
                store.setFollowSystemUiScale(true)
                onRedetectDisplayScale()
            }
            SettingsActionBtn("还原 100% 缩放") {
                draftUiScale = null
                store.setUiScale(1.0f)
            }
        }

        SettingsSliderRow(
            label = "聊天消息字号",
            valueText = "${prefs.chatFontSizeSp.roundToInt()} sp",
            value = prefs.chatFontSizeSp,
            range = MIN_CHAT_FONT_SIZE_SP..MAX_CHAT_FONT_SIZE_SP,
            onValueChange = { store.setChatFontSizeSp(it.roundToInt().toFloat()) },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("系统字体族", fontSize = 13.sp, color = liuli.onGlass)
                Text(
                    text = prefs.glassSettings.fontFamilyName.ifBlank { "系统默认" },
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            SettingsActionBtn(if (showFontList) "收起字体列表" else "选择系统字体") {
                showFontList = !showFontList
            }
        }
        if (showFontList) {
            DesktopSearchField(
                query = fontQuery,
                onQueryChange = { fontQuery = it },
                placeholder = "搜索系统已安装字体",
                modifier = Modifier.fillMaxWidth(),
            )
            val filtered = remember(systemFonts, fontQuery) {
                val q = fontQuery.trim().lowercase()
                (listOf("") + systemFonts.filter { q.isEmpty() || it.lowercase().contains(q) }).take(40)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                filtered.forEach { family ->
                    val label = family.ifBlank { "系统默认" }
                    val selected = prefs.glassSettings.fontFamilyName == family
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) liuli.selectedContainer else Color.Transparent)
                            .clickable {
                                store.setGlassSettings(prefs.glassSettings.copy(fontFamilyName = family))
                                showFontList = false
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                        )
                    }
                }
            }
        }
    }

    SettingsGroupCard("聊天交互偏好") {
        SettingsSwitchRow(
            title = "Enter 发送消息（Shift+Enter 换行）",
            summary = "关闭后需按 Ctrl+Enter 发送消息",
            checked = prefs.enterToSend,
            onCheckedChange = store::setEnterToSend,
        )
        SettingsSwitchRow(
            title = "气泡右侧显示自己头像",
            summary = "Telegram 桌面模式默认关闭，开启后在右侧显示自己头像",
            checked = prefs.showSelfAvatarInChat,
            onCheckedChange = store::setShowSelfAvatarInChat,
        )
        SettingsSwitchRow(
            title = "防撤回保留原文",
            summary = "收到撤回通知时保留本地已收到的原始消息内容与虚线标注",
            checked = prefs.antiRecallEnabled,
            onCheckedChange = store::setAntiRecallEnabled,
        )
    }
}

@Composable
private fun NotificationTrayTab(store: AppStore) {
    val prefs = store.prefsState
    val liuli = LocalLiuliPalette.current
    val effectiveMode = store.effectiveNotificationMode

    SettingsGroupCard("桌面通知策略") {
        if (store.canSwitchNotificationMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("通知模式", fontSize = 13.sp, color = liuli.onGlass)
                    Text(
                        text = if (effectiveMode == NotificationMode.QQ_NATIVE) {
                            "按会话的 QQ 通知设置过滤提醒并支持群助手折叠"
                        } else {
                            "按 Icalingua 数值优先级与全局阈值过滤桌面通知"
                        },
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SegmentedPillRow(
                    options = listOf(
                        NotificationMode.QQ_NATIVE to NotificationMode.QQ_NATIVE.label,
                        NotificationMode.PRIORITY to NotificationMode.PRIORITY.label,
                    ),
                    selected = effectiveMode,
                    onSelect = store::setNotificationMode,
                )
            }
        }
        SettingsSwitchRow(
            title = "启用新消息桌面通知",
            summary = "通过系统通知（Linux libnotify / 托盘弹窗）与提示音提醒",
            checked = prefs.notificationsEnabled,
            onCheckedChange = store::setNotificationsEnabled,
        )
        SettingsSwitchRow(
            title = "窗口聚焦时也提醒非当前会话消息",
            summary = "当前正在查看的会话永远不重复弹出桌面通知",
            checked = prefs.notifyWhenAppForegroundOtherRoom,
            onCheckedChange = store::setNotifyWhenAppForegroundOtherRoom,
        )
        SettingsSwitchRow(
            title = "好友与入群申请提醒",
            summary = "收到系统验证请求时发出桌面通知",
            checked = prefs.notifySystemRequests,
            onCheckedChange = store::setNotifySystemRequests,
        )
        if (effectiveMode == NotificationMode.PRIORITY) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("通知优先级", fontSize = 13.sp, color = liuli.onGlass)
                    Text(
                        text = "大等于本优先级的会话会弹出桌面通知并在托盘计数",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SegmentedPillRow(
                    options = (1..5).map { it to it.toString() },
                    selected = prefs.notifyPriority.coerceIn(1, 5),
                    onSelect = store::setNotifyPriority,
                )
            }
        }
        if (store.canSyncNotificationSettings) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("同步 QQ 通知设置", fontSize = 13.sp, color = liuli.onGlass)
                    Text(
                        text = if (store.isSyncingNotificationSettings) {
                            "正在从 QQ 拉取群消息设置…"
                        } else {
                            "从 QQ 拉取群消息提醒、免打扰、群助手与屏蔽设置"
                        },
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SettingsActionBtn(
                    text = if (store.isSyncingNotificationSettings) "同步中…" else "立即同步",
                    enabled = store.isBridgeConnected && !store.isSyncingNotificationSettings,
                    onClick = store::syncNotificationSettings,
                )
            }
        }
        Text(
            text = if (effectiveMode == NotificationMode.QQ_NATIVE) {
                "桌面通知与系统托盘未读列表均遵循各会话的 QQ 通知模式（允许消息提醒 / 免打扰 / 群助手 / 屏蔽）；免打扰或群助手会话仅在 @我 或未被屏蔽的 @全体成员 时提醒。"
            } else {
                "桌面通知与系统托盘未读列表将依据会话优先级（1–5）是否大等于全局「通知优先级」进行提醒，低于阈值的会话仅在 @我 或未被屏蔽的 @全体成员 时提醒。"
            },
            fontSize = 11.sp,
            color = liuli.onGlassSecondary,
        )
    }

    SettingsGroupCard("后台与系统托盘") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("关闭主窗口时", fontSize = 13.sp, color = liuli.onGlass)
                Text(
                    text = "选择「最小化到托盘」后，点叉将隐藏窗口并在后台保持接收消息，可从系统托盘重新打开或彻底退出",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SegmentedPillRow(
                options = listOf(true to "最小化到托盘", false to "直接退出应用"),
                selected = prefs.closeToTray,
                onSelect = store::setCloseToTray,
            )
        }
    }

    SettingsGroupCard("消息过滤") {
        SettingsSwitchRow(
            title = "忽略 @全体成员 强提醒",
            summary = "仍然接收群消息，但不因 @全体成员 触发强制通知",
            checked = prefs.disableAtAll,
            onCheckedChange = store::setDisableAtAll,
        )
        SettingsSwitchRow(
            title = "精简群成员头衔",
            summary = "列表及部分卡片中弱化或移除冗长的群专属头衔后缀",
            checked = prefs.removeGroupEmotes,
            onCheckedChange = store::setRemoveGroupEmotes,
        )
        SettingsSwitchRow(
            title = "显示同步消息提示 Toast",
            summary = "拉取云端消息完成时显示简短悬浮提示",
            checked = prefs.showFetchMessageToast,
            onCheckedChange = store::setShowFetchMessageToast,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageSettingsTab(
    store: AppStore,
    paths: DesktopPaths?,
) {
    val liuli = LocalLiuliPalette.current
    val prefs = store.prefsState
    val usage = store.storageUsage

    SettingsGroupCard("视频播放") {
        SettingsLabelRow("视频点击打开方式")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VideoPlaybackMode.entries.forEach { mode ->
                ChoiceChip(mode.label, prefs.videoPlaybackMode == mode) {
                    store.setVideoPlaybackMode(mode)
                }
            }
        }
        Text(
            text = "内置查看器支持快捷键控制，也可随时点击底部「用外部播放器打开」或右键切换外部播放器。",
            fontSize = 11.sp,
            color = LocalLiuliPalette.current.onGlassSecondary,
        )
    }

    SettingsGroupCard("存储策略") {
        SettingsSwitchRow(
            title = "默认加载原图",
            summary = "关闭时列表与看图优先加载缩略图以节省内存和带宽，大图页可点击「查看原图」按需加载",
            checked = prefs.loadOriginalImagesByDefault,
            onCheckedChange = store::setLoadOriginalImagesByDefault,
        )
        SettingsLabelRow("媒体保留周期")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            KeepMediaPeriod.entries.forEach { p ->
                ChoiceChip(p.label, prefs.keepMediaPeriod == p) { store.setKeepMediaPeriod(p) }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        SettingsLabelRow("最大媒体缓存上限")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CacheSizeLimit.entries.forEach { l ->
                ChoiceChip(l.label, prefs.maxCacheSize == l) { store.setMaxCacheSize(l) }
            }
        }
    }

    SettingsGroupCard("空间占用明细") {
        if (store.isCalculatingStorage && usage == null) {
            Text("正在统计本地磁盘缓存…", fontSize = 12.sp, color = liuli.onGlassSecondary)
        } else if (usage == null) {
            SettingsActionBtn("计算缓存占用") { store.refreshStorageUsage() }
        } else {
            Text(
                text = "媒体缓存总计：${formatStorageSize(usage.totalMediaBytes)} · 数据库：${formatStorageSize(usage.databaseStats.dbBytes)} (${usage.databaseStats.messageCount} 条消息 / ${usage.databaseStats.roomCount} 会话)",
                fontSize = 12.sp,
                color = liuli.onGlass,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MediaCacheCategory.entries.forEach { cat ->
                    val info = usage.byCategory[cat]
                    val bytes = info?.bytes ?: 0L
                    val count = info?.fileCount ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(cat.colorArgb)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${cat.label} · $count 项",
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatStorageSize(bytes),
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SettingsActionBtn("清理", enabled = bytes > 0L) {
                            store.clearMediaCacheByCategories(setOf(cat))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsActionBtn("清理全部媒体缓存") {
                    store.clearMediaCacheByCategories(MediaCacheCategory.entries.toSet())
                }
                SettingsActionBtn("清空本地消息数据库") { store.clearLocalDatabase() }
            }
        }
    }

    if (paths != null) {
        SettingsGroupCard("本地数据目录") {
            Text("配置目录：${paths.configDir.absolutePath}", fontSize = 11.sp, color = liuli.onGlassSecondary)
            Text("数据目录：${paths.dataDir.absolutePath}", fontSize = 11.sp, color = liuli.onGlassSecondary)
            Text("缓存目录：${paths.cacheDir.absolutePath}", fontSize = 11.sp, color = liuli.onGlassSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsActionBtn("打开数据目录") { DesktopPlatform.openDirectoryInFileManager(paths.dataDir) }
                SettingsActionBtn("打开缓存目录") { DesktopPlatform.openDirectoryInFileManager(paths.cacheDir) }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = liuli.brand,
        )
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleSlotSection(
    label: String,
    hint: String,
    chips: @Composable () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = liuli.onGlass)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            chips()
        }
        Text(text = hint, fontSize = 11.sp, color = liuli.onGlassSecondary)
    }
}

@Composable
private fun <T> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(liuli.surfaceCardSubtle)
            .border(1.dp, liuli.hairline, RoundedCornerShape(9.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) liuli.brand else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) liuli.onBrand else liuli.onGlass,
                )
            }
        }
    }
}

@Composable
private fun SettingsActionBtn(
    text: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors: TextButtonColors = if (primary) {
        ButtonDefaults.textButtonColorsPrimary()
    } else {
        ButtonDefaults.textButtonColors()
    }
    TextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        cornerRadius = 10.dp,
        minHeight = 34.dp,
        colors = colors,
        insideMargin = COMPACT_BTN_PADDING,
        textStyle = MiuixTheme.textStyles.button,
    )
}

@Composable
private fun SettingsLabelRow(label: String) {
    val liuli = LocalLiuliPalette.current
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = liuli.onGlassSecondary,
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.sp, color = liuli.onGlass)
            if (!summary.isNullOrBlank()) {
                Text(text = summary, fontSize = 11.sp, color = liuli.onGlassSecondary)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    hint: String? = null,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, fontSize = 12.sp, color = liuli.onGlass, modifier = Modifier.weight(1f))
            Text(text = valueText, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = liuli.brand)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
            colors = themeSliderColors(),
        )
        if (!hint.isNullOrBlank()) {
            Text(text = hint, fontSize = 11.sp, color = liuli.onGlassSecondary)
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) liuli.brand else liuli.surfaceCardSubtle)
            .border(
                width = 1.dp,
                color = if (selected) liuli.brand else liuli.hairline,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) liuli.onBrand else liuli.onGlass,
        )
    }
}

private fun formatDec(v: Float): String = String.format(Locale.US, "%.2f", v)

private fun formatHexRgb(argb: Int): String = String.format(Locale.US, "#%06x", argb and 0xFFFFFF)
