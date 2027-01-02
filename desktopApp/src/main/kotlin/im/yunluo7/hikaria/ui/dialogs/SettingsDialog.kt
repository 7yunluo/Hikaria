// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.ai.AiApiFormat
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConnectionTestResult
import im.yunluo7.hikaria.ai.AiEndpointPolicy
import im.yunluo7.hikaria.ai.AiFollowUpMode
import im.yunluo7.hikaria.ai.AiModelConfig
import im.yunluo7.hikaria.ai.AiModelProfile
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ai.AiProviderConfig
import im.yunluo7.hikaria.ai.AiWebSearchConfig
import im.yunluo7.hikaria.ai.AiWebSearchFormat
import im.yunluo7.hikaria.ai.AiWebSearchTestResult
import im.yunluo7.hikaria.ai.DEFAULT_AI_MODEL_PROFILE_ID
import im.yunluo7.hikaria.ai.inferAiProviderLabel
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.BridgeEndpointLatencyBadge
import im.yunluo7.hikaria.data.BridgeEndpointPolicy
import im.yunluo7.hikaria.data.BridgeEndpointStatus
import im.yunluo7.hikaria.data.CacheSizeLimit
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.DEFAULT_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.DEFAULT_COMPOSER_PLACEHOLDER
import im.yunluo7.hikaria.data.KeepMediaPeriod
import im.yunluo7.hikaria.data.MAX_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.GithubActionsUpdateClient
import im.yunluo7.hikaria.data.UpdateCheckStatus
import im.yunluo7.hikaria.data.UpdateDownloadState
import im.yunluo7.hikaria.data.UpdatePlatform
import im.yunluo7.hikaria.data.VideoPlaybackMode
import im.yunluo7.hikaria.data.directAssetFormatLabel
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.data.formatUpdateEpochSeconds
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.formatBridgeUpdateEpochMillis
import im.yunluo7.hikaria.model.formatBridgeUpdateInterval
import im.yunluo7.hikaria.model.formatBridgeVersionLabel
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DetectedDisplayScale
import im.yunluo7.hikaria.platform.WindowsAutoStartManager
import im.yunluo7.hikaria.platform.WindowsAutoStartState
import im.yunluo7.hikaria.platform.WindowsNativeTray
import im.yunluo7.hikaria.platform.WindowsRenderBackend
import im.yunluo7.hikaria.platform.WindowsSkikoRenderGuard
import im.yunluo7.hikaria.platform.currentDesktopAppBuild
import im.yunluo7.hikaria.platform.desktopUpdateController
import im.yunluo7.hikaria.platform.desktopUpdateScope
import im.yunluo7.hikaria.platform.macos.MacOsLoginItemManager
import im.yunluo7.hikaria.platform.macos.MacOsLoginItemState
import im.yunluo7.hikaria.platform.snapUiScale
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.components.AiSparkleIcon
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopSearchField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.QuoteIcon
import im.yunluo7.hikaria.ui.components.SafeSelectionContainer
import im.yunluo7.hikaria.ui.components.UPDATE_ALERT_BADGE_COLOR
import im.yunluo7.hikaria.ui.components.UpdateAlertBadge
import im.yunluo7.hikaria.ui.components.blurImageBitmapOnce
import im.yunluo7.hikaria.ui.components.computeWallpaperBlurSigmaForContainerPx
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import im.yunluo7.hikaria.ui.components.chatSenderNameColor
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.media.ChatMediaPreviewSampleContent
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.DesktopAnimatedEmojiView
import im.yunluo7.hikaria.ui.media.MAX_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MIN_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.formatChatMediaPreviewScalePercent
import im.yunluo7.hikaria.ui.media.loadCachedLocalStaticBitmap
import im.yunluo7.hikaria.ui.media.quantizeDecodeDimensionPx
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.media.snapChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.AccentSlotChoice
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.LIULI_DEFAULT_SEED
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalEffectiveSeedArgb
import im.yunluo7.hikaria.ui.theme.LocalLiquidGlass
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextButtonColors
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

const val SETTINGS_TAB_ACCOUNTS = 1
const val SETTINGS_TAB_FEATURES = 5
const val SETTINGS_TAB_AI = 6

private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val badgeColor: Color,
) {
    BRIDGE("Bifröst 服务端", MiuixIcons.CloudFill, Color(0xFF0088CC)),
    ACCOUNTS("账号管理", MiuixIcons.ContactsCircle, Color(0xFF00A67E)),
    CHAT("聊天设置", MiuixIcons.Messages, Color(0xFF2AABEE)),
    APPEARANCE("外观与显示", MiuixIcons.Theme, Color(0xFF8E5AF7)),
    NOTIFICATIONS("通知与声音", MiuixIcons.Tune, Color(0xFFE53935)),
    FEATURES("更多功能", MiuixIcons.Undo, Color(0xFF34A853)),
    AI("AI", MiuixIcons.Info, Color(0xFF7C3AED)),
    STORAGE("数据与存储", MiuixIcons.File, Color(0xFFFB8C00)),
    ABOUT("关于", MiuixIcons.Info, Color(0xFF607D8B)),
}

private val APPEARANCE_SUB_TABS = listOf(
    "材质",
    "壁纸",
    "配色",
    "显示与布局",
)

private val COMPACT_BTN_PADDING = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

@Composable
fun SettingsDialog(
    store: AppStore,
    paths: DesktopPaths? = null,
    accountRegistry: AccountRegistryState = AccountRegistryState(),
    onSwitchAccount: (String) -> Unit = {},
    onOpenAddAccount: () -> Unit = {},
    onRenameAccount: (String, String) -> Unit = { _, _ -> },
    onDeleteAccount: (String) -> Boolean = { false },
    initialTab: Int = 0,
    detectedDisplayScale: DetectedDisplayScale = DetectedDisplayScale.DEFAULT,
    onRedetectDisplayScale: () -> Unit = {},
    onRestartApplication: () -> Unit = {},
    onOpenSelfProfile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val categories = SettingsCategory.entries
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, categories.lastIndex)) }
    var appearanceSubTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(activeTab) {
        if (activeTab == SettingsCategory.FEATURES.ordinal && store.isBridgeConnected) {
            store.refreshIgnoredChats(showErrorToast = false)
        }
        if (activeTab == SettingsCategory.STORAGE.ordinal) {
            store.refreshStorageUsage()
        }
    }

    DesktopModalDialog(
        title = "设置",
        subtitle = "琉光 · Hikaria · ${categories[activeTab].title}",
        onDismiss = onDismiss,
        width = 900.dp,
        maxHeight = 700.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 左侧导航栏（对齐移动端卡片分组与彩色角标风格）
            val navScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .width(212.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(navScrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                val connectedSession = store.sessionState as? BridgeSessionState.Connected
                if (connectedSession != null) {
                    val account = connectedSession.account
                    val displayNick = store.selfProfile?.nickname?.takeIf { it.isNotBlank() } ?: account.nick
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(liuli.surfaceCard)
                            .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onOpenSelfProfile()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChatAvatar(
                            id = account.uin,
                            name = displayNick,
                            isGroup = false,
                            size = 40.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = displayNick.ifBlank { account.uin.toString() },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (account.online) {
                                    "QQ ${account.uin} · ${store.currentOnlineStatus.label}"
                                } else {
                                    "QQ ${account.uin} · 已掉线"
                                },
                                fontSize = 11.sp,
                                color = if (account.online) liuli.onGlassSecondary else Color(0xFFE67E22),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                val hasAvailableUpdate by remember {
                    derivedStateOf { desktopUpdateController.hasAvailableUpdate }
                }
                val hasServerUpdateAvailable by remember(store) {
                    derivedStateOf { store.hasServerUpdateAvailable }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(16.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    categories.forEachIndexed { idx, category ->
                        val selected = idx == activeTab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) liuli.selectedContainer else Color.Transparent)
                                .clickable { activeTab = idx }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (category == SettingsCategory.AI) {
                                SettingsAiCategoryBadge()
                            } else {
                                SettingsCategoryBadge(
                                    icon = category.icon,
                                    color = category.badgeColor,
                                )
                            }
                            Text(
                                text = category.title,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (category == SettingsCategory.BRIDGE && hasServerUpdateAvailable) {
                                UpdateAlertBadge(size = 16.dp, contentDescription = "Bifröst 服务端有可用更新")
                            }
                            if (category == SettingsCategory.ABOUT && hasAvailableUpdate) {
                                UpdateAlertBadge(size = 16.dp)
                            }
                        }
                    }
                }
                }
                DesktopVerticalScrollbarOverlay(scrollState = navScrollState, compact = true)
            }

            // 右侧详情内容区
            val contentScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(contentScrollState)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                when (categories[activeTab]) {
                    SettingsCategory.BRIDGE -> BridgeSettingsTab(store, onOpenSelfProfile, onDismiss)
                    SettingsCategory.ACCOUNTS -> AccountsSettingsTab(
                        accountRegistry = accountRegistry,
                        onSwitchAccount = onSwitchAccount,
                        onOpenAddAccount = onOpenAddAccount,
                        onRenameAccount = onRenameAccount,
                        onDeleteAccount = onDeleteAccount,
                    )
                    SettingsCategory.CHAT -> ChatSettingsTab(
                        store = store,
                        onOpenWallpaperSettings = {
                            appearanceSubTab = 1
                            activeTab = SettingsCategory.APPEARANCE.ordinal
                        },
                    )
                    SettingsCategory.APPEARANCE -> AppearanceSettingsTab(
                        store = store,
                        subTab = appearanceSubTab,
                        onSubTabChange = { appearanceSubTab = it },
                        detectedDisplayScale = detectedDisplayScale,
                        onRedetectDisplayScale = onRedetectDisplayScale,
                        onRestartApplication = onRestartApplication,
                    )
                    SettingsCategory.NOTIFICATIONS -> NotificationSettingsTab(store)
                    SettingsCategory.FEATURES -> FeatureSettingsTab(store = store)
                    SettingsCategory.AI -> AiSettingsTab(
                        store = store,
                        onOpenAiAssistant = {
                            onDismiss()
                            store.openAiAssistantRoom()
                        },
                    )
                    SettingsCategory.STORAGE -> StorageSettingsTab(store, paths)
                    SettingsCategory.ABOUT -> AboutSettingsTab(store, paths)
                }
                }
                DesktopVerticalScrollbarOverlay(scrollState = contentScrollState)
            }
        }
    }
}

@Composable
private fun SettingsCategoryBadge(
    icon: ImageVector,
    color: Color,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun SettingsAiCategoryBadge() {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF38BDF8),
                        Color(0xFF6366F1),
                        Color(0xFF9333EA),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        AiSparkleIcon(
            modifier = Modifier.size(15.dp),
            tint = Color.White,
        )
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
    val endpoints = prefs.bridgeConfig.serverUrls
    val pinnedUrl = prefs.bridgeConfig.pinnedServerUrl
    val isAutoMode = prefs.bridgeConfig.autoSelectEndpoint

    var privateKey by remember(prefs.bridgeConfig.privateKey) { mutableStateOf(prefs.bridgeConfig.privateKey) }
    var privateKeyError by remember(prefs.bridgeConfig.privateKey) { mutableStateOf<String?>(null) }
    var showKey by remember { mutableStateOf(false) }

    var editingUrl by remember { mutableStateOf<String?>(null) }
    var editingDraft by remember { mutableStateOf("") }
    var editingError by remember { mutableStateOf<String?>(null) }

    var isAddingEndpoint by remember { mutableStateOf(false) }
    var addingDraft by remember { mutableStateOf("") }
    var addingError by remember { mutableStateOf<String?>(null) }
    var confirmVoiceRelogin by remember { mutableStateOf(false) }

    LaunchedEffect(endpoints) {
        if (editingUrl != null && editingUrl !in endpoints) {
            editingUrl = null
            editingDraft = ""
            editingError = null
        }
    }

    LaunchedEffect(Unit) {
        if (store.endpointLatencies.isEmpty() && !store.isProbingEndpoints) {
            store.probeBridgeEndpoints(endpoints)
        }
    }

    LaunchedEffect(store.supportsVoiceCall) {
        if (store.supportsVoiceCall) {
            store.voiceCallController.refreshStatus()
        } else {
            confirmVoiceRelogin = false
        }
    }

    LaunchedEffect(store.supportsServerUpdate) {
        val serverUpdateState = store.serverUpdateState
        if (store.supportsServerUpdate &&
            !serverUpdateState.isUpdateInFlight &&
            !serverUpdateState.isAwaitingReconnectAfterRestart
        ) {
            store.refreshServerUpdateInfo(isReconnect = false)
        }
    }

    val normalizedPrivateKey = remember(privateKey) { Ed25519Auth.normalizePrivateKeyHex(privateKey) }
    val derivedPub = remember(normalizedPrivateKey) {
        if (Ed25519Auth.isValidPrivateKeyHex(normalizedPrivateKey)) {
            Ed25519Auth.derivePublicKeyHex(normalizedPrivateKey)
        } else {
            ""
        }
    }
    val keyDirty = normalizedPrivateKey != Ed25519Auth.normalizePrivateKeyHex(prefs.bridgeConfig.privateKey)

    SettingsSectionGroup(
        title = "连接地址",
        hint = if (endpoints.size > 1) {
            "${endpoints.size}/${BridgeEndpointPolicy.MAX_ENDPOINTS} · 点击切换"
        } else {
            "可添加多个地址自动择优"
        },
    ) {
        if (endpoints.size > 1) {
            DesktopEndpointAutoTile(
                selected = isAutoMode,
                activeEndpoint = store.activeEndpoint,
                onClick = { store.selectBridgeEndpoint("") },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            endpoints.forEach { url ->
                val isEditingThis = editingUrl == url
                if (isEditingThis) {
                    DesktopEndpointInlineEditor(
                        value = editingDraft,
                        placeholder = "Bifröst 地址 (如 https://bifrost.example.com)",
                        errorText = editingError,
                        confirmLabel = "保存",
                        onValueChange = {
                            editingDraft = it
                            editingError = null
                        },
                        onConfirm = {
                            store.replaceBridgeEndpoint(url, editingDraft).fold(
                                onSuccess = {
                                    editingUrl = null
                                    editingDraft = ""
                                    editingError = null
                                },
                                onFailure = { err ->
                                    editingError = err.message ?: "地址无效"
                                },
                            )
                        },
                        onCancel = {
                            editingUrl = null
                            editingDraft = ""
                            editingError = null
                        },
                    )
                } else {
                    val latencyBadge = BridgeEndpointPolicy.describeLatency(
                        url = url,
                        latencies = store.endpointLatencies,
                        unreachable = store.endpointUnreachable,
                        isProbing = store.isProbingEndpoints,
                    )
                    val isActive = url == store.activeEndpoint && store.activeEndpoint.isNotBlank()
                    val isPinned = !isAutoMode && pinnedUrl == url
                    DesktopEndpointTile(
                        url = url,
                        showRadio = endpoints.size > 1,
                        selected = isPinned,
                        isActive = isActive,
                        isConnecting = isActive && (
                            store.sessionState is BridgeSessionState.Connecting ||
                                store.sessionState is BridgeSessionState.Authenticating
                            ),
                        latencyBadge = latencyBadge,
                        canDelete = endpoints.size > 1,
                        onSelect = {
                            if (endpoints.size > 1) {
                                store.selectBridgeEndpoint(if (isPinned) "" else url)
                            } else {
                                isAddingEndpoint = false
                                addingError = null
                                editingUrl = url
                                editingDraft = url
                                editingError = null
                            }
                        },
                        onEdit = {
                            isAddingEndpoint = false
                            addingError = null
                            editingUrl = url
                            editingDraft = url
                            editingError = null
                        },
                        onDelete = {
                            store.removeBridgeEndpoint(url)
                        },
                    )
                }
            }

            if (isAddingEndpoint) {
                DesktopEndpointInlineEditor(
                    value = addingDraft,
                    placeholder = "输入新地址 (如 http://192.168.1.10:6789 或 https://...)",
                    errorText = addingError,
                    confirmLabel = "添加",
                    onValueChange = {
                        addingDraft = it
                        addingError = null
                    },
                    onConfirm = {
                        store.addBridgeEndpoint(addingDraft).fold(
                            onSuccess = {
                                isAddingEndpoint = false
                                addingDraft = ""
                                addingError = null
                            },
                            onFailure = { err ->
                                addingError = err.message ?: "地址无效"
                            },
                        )
                    },
                    onCancel = {
                        isAddingEndpoint = false
                        addingDraft = ""
                        addingError = null
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isAddingEndpoint && endpoints.size < BridgeEndpointPolicy.MAX_ENDPOINTS) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(liuli.brand.copy(alpha = 0.10f))
                        .border(1.dp, liuli.brand.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
                        .clickable {
                            editingUrl = null
                            editingError = null
                            isAddingEndpoint = true
                            addingDraft = ""
                            addingError = null
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Add,
                        contentDescription = "添加地址",
                        tint = liuli.brand,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "添加地址",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            SettingsActionBtn(
                text = if (store.isProbingEndpoints || store.connectionState == ConnectionState.Testing) {
                    "测速中…"
                } else {
                    "测速"
                },
                enabled = !store.isProbingEndpoints && store.connectionState != ConnectionState.Testing,
            ) {
                scope.launch { store.testBridgeConnection() }
            }
        }

        val connStatusText = when (val cs = store.connectionState) {
            ConnectionState.Idle, ConnectionState.Testing -> null
            is ConnectionState.Reachable -> "连通正常 · 最优响应 ${cs.latencyMs}ms"
            is ConnectionState.Unreachable -> "连通探测失败：${cs.error}"
        }
        if (connStatusText != null) {
            Text(
                text = connStatusText,
                fontSize = 11.sp,
                color = if (store.connectionState is ConnectionState.Unreachable) {
                    Color(0xFFE53935)
                } else {
                    Color(0xFF16A34A)
                },
            )
        }
    }

    SettingsSectionGroup("认证密钥") {
        DesktopCompactTextField(
            value = privateKey,
            onValueChange = {
                privateKey = it
                privateKeyError = null
            },
            placeholder = "Ed25519 私钥 (64 位 Hex)",
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        privateKeyError?.let { err ->
            Text(
                text = err,
                fontSize = 11.sp,
                color = Color(0xFFE53935),
            )
        }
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
            Spacer(modifier = Modifier.weight(1f))
            SettingsActionBtn(
                text = if (keyDirty) "保存并连接" else "重新连接",
                primary = true,
            ) {
                if (normalizedPrivateKey.isNotEmpty() && !Ed25519Auth.isValidPrivateKeyHex(normalizedPrivateKey)) {
                    privateKeyError = "私钥格式无效，请输入 64 位十六进制 Ed25519 私钥"
                    return@SettingsActionBtn
                }
                privateKeyError = null
                store.updateBridgePrivateKey(normalizedPrivateKey, autoConnect = true)
            }
        }
    }

    SettingsSectionGroup("账号与登录状态") {
        val sessionSnapshot = store.sessionState
        val statusLabel = when (sessionSnapshot) {
            BridgeSessionState.Disconnected -> "未连接"
            BridgeSessionState.Connecting -> "正在连接 Bifröst…"
            is BridgeSessionState.Authenticating -> "正在 Ed25519 鉴权…"
            is BridgeSessionState.NeedSetup -> "等待登录 QQ (${sessionSnapshot.errorMessage ?: "扫码/密码"})"
            is BridgeSessionState.Connected -> "已在线：${sessionSnapshot.account.nick} (${sessionSnapshot.account.uin}) · 状态：${store.currentOnlineStatus.label}"
            is BridgeSessionState.AuthFailed -> "鉴权失败：${sessionSnapshot.reason}"
            is BridgeSessionState.Error -> "连接异常：${sessionSnapshot.reason}"
        }
        Text(text = statusLabel, fontSize = 13.sp, color = liuli.onGlass)

        if (sessionSnapshot is BridgeSessionState.Connected) {
            val versionTag = formatBridgeVersionLabel(sessionSnapshot.bridgeVersion, sessionSnapshot.shortSha)
            val metaLine = buildList {
                if (versionTag.isNotEmpty()) add("Bifröst $versionTag")
                if (sessionSnapshot.branch.isNotBlank()) add("分支 ${sessionSnapshot.branch}")
                if (sessionSnapshot.protocolVersion.isNotBlank()) add("协议 ${sessionSnapshot.protocolVersion}")
            }.joinToString(" · ")
            if (metaLine.isNotEmpty()) {
                Text(
                    text = metaLine,
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
            SettingsGroupDivider()
            SettingsLabelRow("QQ 在线状态")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QqOnlineStatus.entries.forEach { st ->
                    ChoiceChip(st.label, store.currentOnlineStatus == st) {
                        store.setOnlineStatus(st)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (store.sessionState) {
                is BridgeSessionState.Connected -> {
                    SettingsActionBtn("个人资料与状态", primary = true) {
                        onDismiss()
                        onOpenSelfProfile()
                    }
                    SettingsActionBtn("重新登录 QQ") { store.reLoginQq() }
                    SettingsActionBtn("协议与签名配置") { store.openLoginDialog() }
                    SettingsActionBtn("断开连接") { store.disconnectBridge() }
                }
                is BridgeSessionState.NeedSetup -> {
                    SettingsActionBtn("打开 QQ 登录窗", primary = true) { store.openLoginDialog() }
                    SettingsActionBtn("断开连接") { store.disconnectBridge() }
                }
                BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> {
                    SettingsActionBtn("取消连接") { store.disconnectBridge() }
                }
                else -> {
                    SettingsActionBtn("立即连接", primary = true) {
                        if (keyDirty) {
                            if (normalizedPrivateKey.isNotEmpty() && !Ed25519Auth.isValidPrivateKeyHex(normalizedPrivateKey)) {
                                privateKeyError = "私钥格式无效，请输入 64 位十六进制 Ed25519 私钥"
                                return@SettingsActionBtn
                            }
                            privateKeyError = null
                            store.updateBridgePrivateKey(normalizedPrivateKey, autoConnect = true)
                        } else {
                            store.connectBridge()
                        }
                    }
                }
            }
        }
    }

    val serverUpdateState = store.serverUpdateState
    val showServerUpdateSection = store.sessionState is BridgeSessionState.Connected ||
        serverUpdateState.info != null ||
        serverUpdateState.isUpdateInFlight ||
        serverUpdateState.isAwaitingReconnectAfterRestart
    if (showServerUpdateSection) {
        BridgeServerUpdateSection(store = store)
    }

    if (store.supportsVoiceCall) {
        val voiceState by store.voiceCallController.state.collectAsState()
        val sidecarStatus = voiceState.sidecarStatus
        val isInActiveCall = voiceState.phase != VoiceCallPhase.IDLE && voiceState.phase != VoiceCallPhase.ENDED
        val callStateLabel = when (sidecarStatus.callState) {
            VoiceCallPhase.IDLE, VoiceCallPhase.ENDED -> "空闲"
            VoiceCallPhase.DIALING -> "呼叫中"
            VoiceCallPhase.RINGING -> "振铃中"
            VoiceCallPhase.CONNECTING -> "连接中"
            VoiceCallPhase.ACTIVE -> "通话中"
        }
        val dotColor = when {
            !sidecarStatus.connected -> Color(0xFFE53935)
            sidecarStatus.ntqqLoggedIn -> Color(0xFF16A34A)
            else -> Color(0xFFD97706)
        }
        val statusHeadline = when {
            !sidecarStatus.connected -> "Voice Sidecar 离线"
            sidecarStatus.ntqqLoggedIn -> buildString {
                append("已登录")
                sidecarStatus.selfUin?.let { append(" · QQ $it") }
            }
            else -> "未登录 QQ"
        }
        val statusDetail = when {
            !sidecarStatus.connected -> "Bifröst 已启用语音模块，但当前未能连接到 Voice Sidecar 容器"
            sidecarStatus.ntqqLoggedIn -> "语音模块在线 · 当前状态：$callStateLabel"
            else -> "语音模块在线，请使用手机 QQ 扫码登录以启用语音与群语音通话"
        }
        val statusHint = when {
            !sidecarStatus.connected -> "离线"
            sidecarStatus.ntqqLoggedIn -> "已登录"
            else -> "待扫码"
        }
        SettingsSectionGroup(
            title = "语音通话模块 (Voice Sidecar)",
            hint = statusHint,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = statusHeadline,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
            }
            Text(
                text = statusDetail,
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
            )
            if (confirmVoiceRelogin && sidecarStatus.connected && sidecarStatus.ntqqLoggedIn) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFD97706).copy(alpha = 0.12f))
                        .border(1.dp, Color(0xFFD97706).copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "确认退出当前语音模块登录态并重新扫码？",
                        fontSize = 12.sp,
                        color = liuli.onGlass,
                        modifier = Modifier.weight(1f),
                    )
                    SettingsActionBtn("确认重登", primary = true) {
                        confirmVoiceRelogin = false
                        store.voiceCallController.reloginSidecar()
                    }
                    SettingsActionBtn("取消") {
                        confirmVoiceRelogin = false
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sidecarStatus.connected) {
                    if (!sidecarStatus.ntqqLoggedIn) {
                        SettingsActionBtn("扫码登录", primary = true) {
                            store.voiceCallController.requestLoginQr(forceRefresh = true)
                        }
                    } else {
                        SettingsActionBtn(
                            text = "重新登录",
                            enabled = !isInActiveCall && !confirmVoiceRelogin,
                        ) {
                            confirmVoiceRelogin = true
                        }
                    }
                }
                SettingsActionBtn("刷新状态") {
                    store.voiceCallController.refreshStatus()
                    store.emitLocalToast("已刷新语音模块状态")
                }
            }
        }
    }

    SettingsSectionGroup("Bifröst 同步") {
        SettingsSwitchRow(
            title = "通过 Bifröst 同步表情包",
            summary = "开启后与 Bifröst 双向同步本地表情目录",
            icon = MiuixIcons.CloudFill,
            checked = prefs.bridgeStickerSync,
            onCheckedChange = { store.setBridgeStickerSyncEnabled(it) },
        )
        if (prefs.bridgeStickerSync && store.isBridgeConnected && store.supportsBridgeStickerSync) {
            SettingsGroupDivider()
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
}

private const val BIFROST_REPO_WEB_URL = "https://github.com/7yunluo/Hikaria-Bifrost"
internal val SERVER_UPDATE_INTERVAL_MINUTES = listOf(10, 15, 30, 60, 360)
private val SAFE_GITHUB_REPO_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

internal fun buildServerUpdateIntervalOptions(effectiveMinutes: Int): List<Int> {
    return if (effectiveMinutes > 0 && effectiveMinutes !in SERVER_UPDATE_INTERVAL_MINUTES) {
        (SERVER_UPDATE_INTERVAL_MINUTES + effectiveMinutes).sorted()
    } else {
        SERVER_UPDATE_INTERVAL_MINUTES
    }
}

internal fun buildServerUpdateSafetyGuaranteeText(mode: BridgeDeploymentMode): String {
    return if (mode == BridgeDeploymentMode.PREBUILT_BUNDLE) {
        "• 下载预编译产物后先执行 SHA-256 完整性校验、安全解压与 --verify-only 干跑校验，未通过前绝不触动当前运行服务。\n" +
            "• 切换前自动备份当前版本与关键数据，再重启并通过独立看门狗校验健康状态。\n" +
            "• 若重启后健康校验失败，将自动回滚至原可用版本，重启期间连接会短暂断开并自动恢复。"
    } else {
        "• 先在隔离工作区拉取代码、构建产物并完成冒烟验证，未通过前绝不触动当前运行服务。\n" +
            "• 切换前自动备份当前版本与关键数据，再重启并通过独立看门狗校验健康状态。\n" +
            "• 若重启后健康校验失败，将自动回滚至原可用版本，重启期间连接会短暂断开并自动恢复。"
    }
}

private fun resolveBifrostRepoUrl(repo: String): String {
    val clean = repo.trim().trimStart('/')
    return if (SAFE_GITHUB_REPO_REGEX.matches(clean)) {
        "https://github.com/$clean"
    } else {
        BIFROST_REPO_WEB_URL
    }
}

private fun serverUpdateChannelShortLabel(channel: BridgeUpdateChannel): String = when (channel) {
    BridgeUpdateChannel.AUTO -> "自动"
    BridgeUpdateChannel.RELEASE -> "正式发布"
    BridgeUpdateChannel.BRANCH -> "开发分支"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BridgeServerUpdateSection(
    store: AppStore,
) {
    val liuli = LocalLiuliPalette.current
    val updateState = store.serverUpdateState
    val info = updateState.info
    val connected = store.sessionState as? BridgeSessionState.Connected

    var showConfirmDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var logDialogUpdateId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(info?.canApplyNow) {
        if (info?.canApplyNow != true) {
            showConfirmDialog = false
        }
    }

    val sectionHint = when {
        info != null -> info.current.displayLabel.ifBlank { info.deployment.effectiveModeLabel }
        connected != null -> formatBridgeVersionLabel(connected.bridgeVersion, connected.shortSha)
            .ifBlank { connected.protocolVersion }
        else -> null
    }

    SettingsSectionGroup(
        title = "服务端版本与更新",
        hint = sectionHint,
    ) {
        if (!updateState.supported && info == null) {
            val versionLabel = connected?.let {
                formatBridgeVersionLabel(it.bridgeVersion, it.shortSha)
            }.orEmpty()
            val protocolLabel = connected?.protocolVersion.orEmpty()
            val sysInfoLabel = connected?.account?.sysInfo.orEmpty()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val infoLine = buildList {
                    if (versionLabel.isNotEmpty()) add("当前版本：$versionLabel")
                    if (protocolLabel.isNotEmpty()) add("协议 $protocolLabel")
                }.joinToString(" · ")
                if (infoLine.isNotEmpty()) {
                    Text(
                        text = infoLine,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                    )
                }
                if (sysInfoLabel.isNotBlank()) {
                    Text(
                        text = "运行环境：$sysInfoLabel",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                Text(
                    text = "当前连接的 Bifröst 服务端暂不支持远程一键更新，请手动升级至支持在线自更新的新版本。",
                    fontSize = 12.sp,
                    color = liuli.onGlassSecondary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsActionBtn("打开 GitHub") {
                        DesktopPlatform.openUrlInBrowser(BIFROST_REPO_WEB_URL)
                    }
                    SettingsActionBtn("复制仓库地址") {
                        DesktopPlatform.copyTextToClipboard(BIFROST_REPO_WEB_URL)
                        store.emitLocalToast("已复制 Bifröst 仓库地址")
                    }
                }
            }
            return@SettingsSectionGroup
        }

        if (info == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (updateState.isLoadingInfo) {
                    MediaLoadingSpinner(
                        size = 16.dp,
                        strokeWidth = 2.dp,
                        showBackdrop = false,
                        ringColor = liuli.brand,
                    )
                    Text(
                        text = "正在获取 Bifröst 版本与部署信息…",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(
                        text = updateState.transientError.ifBlank { "未能获取 Bifröst 更新信息" },
                        fontSize = 12.sp,
                        color = if (updateState.transientError.isNotBlank()) Color(0xFFDC2626) else liuli.onGlassSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    SettingsActionBtn("重试", primary = true) {
                        store.refreshServerUpdateInfo(isReconnect = false)
                    }
                }
            }
            return@SettingsSectionGroup
        }

        val current = info.current
        val deployment = info.deployment
        val config = info.config
        val check = info.check
        val job = info.job
        val repoUrl = resolveBifrostRepoUrl(deployment.repo)
        val isBusy = updateState.isUpdateInFlight || updateState.isAwaitingReconnectAfterRestart

        // 1) 当前版本与部署信息卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(liuli.surfaceCardSubtle)
                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Bifröst ${current.displayLabel.ifBlank { "未知版本" }}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (current.branch.isNotBlank()) {
                    DesktopEndpointPillTag(text = current.branch, color = liuli.brand)
                }
                when {
                    updateState.isAwaitingReconnectAfterRestart -> DesktopEndpointPillTag(
                        text = if (updateState.reconnectTimedOut) "重连超时" else "等待重启",
                        color = Color(0xFFD97706),
                    )
                    updateState.isUpdateInFlight -> DesktopEndpointPillTag(
                        text = "更新中",
                        color = liuli.brand,
                    )
                    job.phase == BridgeUpdatePhase.ROLLED_BACK -> DesktopEndpointPillTag(
                        text = "已自动回滚",
                        color = Color(0xFFD97706),
                    )
                    job.phase == BridgeUpdatePhase.FAILED -> DesktopEndpointPillTag(
                        text = "更新失败",
                        color = Color(0xFFDC2626),
                    )
                    check.hasUpdate -> DesktopEndpointPillTag(
                        text = "有新版本",
                        color = UPDATE_ALERT_BADGE_COLOR,
                    )
                    check.error.isNotBlank() -> DesktopEndpointPillTag(
                        text = "检查失败",
                        color = Color(0xFFDC2626),
                    )
                    job.phase == BridgeUpdatePhase.SUCCEEDED -> DesktopEndpointPillTag(
                        text = "已更新",
                        color = Color(0xFF16A34A),
                    )
                    check.lastCheckedAt > 0L -> DesktopEndpointPillTag(
                        text = "已是最新",
                        color = Color(0xFF16A34A),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (deployment.repo.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(liuli.brand.copy(alpha = 0.10f))
                            .clickable { DesktopPlatform.openUrlInBrowser(repoUrl) }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = deployment.repo,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.brand,
                            maxLines = 1,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "部署方式：${deployment.effectiveModeLabel}",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
                Text(
                    text = "进程管理：${deployment.supervisorDisplayLabel}",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
                val runtimeEnv = buildList {
                    if (deployment.platform.isNotBlank()) add(deployment.platform)
                    if (deployment.nodeVersion.isNotBlank()) add("Node ${deployment.nodeVersion}")
                }.joinToString(" · ")
                if (runtimeEnv.isNotEmpty()) {
                    Text(
                        text = "运行环境：$runtimeEnv",
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
            }
        }

        // 2) 进行中 / 等待重启与健康校验卡片
        if (isBusy) {
            val activeAccent = if (updateState.reconnectTimedOut) Color(0xFFD97706) else liuli.brand
            val jobFraction = job.progressFraction
            val displayFraction = when {
                updateState.isAwaitingReconnectAfterRestart -> 0.90f
                jobFraction != null -> jobFraction
                else -> 0.20f
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(activeAccent.copy(alpha = 0.08f))
                    .border(1.dp, activeAccent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!updateState.reconnectTimedOut) {
                        MediaLoadingSpinner(
                            size = 16.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = activeAccent,
                        )
                    }
                    Text(
                        text = updateState.effectivePhase.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = activeAccent,
                        modifier = Modifier.weight(1f),
                    )
                    if (!updateState.isAwaitingReconnectAfterRestart && job.progress in 1..100) {
                        Text(
                            text = "${job.progress}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = activeAccent,
                        )
                    }
                }
                Text(
                    text = updateState.statusSummaryText,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(activeAccent.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(displayFraction.coerceIn(0.05f, 1f))
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(activeAccent),
                    )
                }
                if (updateState.reconnectTimedOut) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsActionBtn("立即重连", primary = true) {
                            store.connectBridge()
                        }
                        if (job.logAvailable && store.isBridgeConnected) {
                            SettingsActionBtn("查看更新日志") {
                                logDialogUpdateId = job.updateId.takeIf { it.isNotBlank() }
                                showLogDialog = true
                            }
                        }
                    }
                }
            }
        }

        // 3) 终态结果反馈横幅（成功 / 已自动回滚 / 失败）
        if (!isBusy && job.isTerminal) {
            val (bannerColor, bannerTitle, bannerDetail) = when (job.phase) {
                BridgeUpdatePhase.SUCCEEDED -> Triple(
                    Color(0xFF16A34A),
                    "服务端更新成功",
                    job.message.ifBlank {
                        val ver = current.displayLabel.ifBlank { job.targetDisplayLabel }
                        if (ver.isNotEmpty()) "当前已安全切换并运行 $ver" else "Bifröst 已完成更新并健康运行"
                    },
                )
                BridgeUpdatePhase.ROLLED_BACK -> Triple(
                    Color(0xFFD97706),
                    "更新未通过健康检查，已自动回滚至原版本",
                    buildString {
                        val ver = current.displayLabel.ifBlank { job.previousDisplayLabel }
                        if (ver.isNotEmpty()) append("当前仍稳定运行原版本 $ver。")
                        else append("已恢复至更新前的可用版本。")
                        if (job.error.isNotBlank()) {
                            append("原因：").append(job.error)
                        } else if (job.message.isNotBlank()) {
                            append(job.message)
                        }
                    },
                )
                else -> Triple(
                    Color(0xFFE53935),
                    "更新失败（当前运行版本未受影响）",
                    job.error.ifBlank { job.message.ifBlank { "更新在切换前已中止，当前运行的服务保持原状。" } },
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bannerColor.copy(alpha = 0.10f))
                    .border(1.dp, bannerColor.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = bannerTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = bannerColor,
                        modifier = Modifier.weight(1f),
                    )
                    if (job.logAvailable) {
                        SettingsActionBtn("查看更新日志") {
                            logDialogUpdateId = job.updateId.takeIf { it.isNotBlank() }
                            showLogDialog = true
                        }
                    }
                }
                Text(
                    text = bannerDetail,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                )
            }
        }

        // 4) 临时错误或操作提示
        if (!isBusy && updateState.transientError.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFE53935).copy(alpha = 0.10f))
                    .border(1.dp, Color(0xFFE53935).copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = updateState.transientError,
                    fontSize = 11.sp,
                    color = Color(0xFFDC2626),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "关闭",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { store.clearServerUpdateFeedback() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        } else if (updateState.lastActionNotice.isNotBlank() && !job.isTerminal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(liuli.brand.copy(alpha = 0.08f))
                    .border(1.dp, liuli.brand.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = updateState.lastActionNotice,
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "关闭",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { store.clearServerUpdateFeedback() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        // 5) 立即检查更新操作行
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsRowIcon(MiuixIcons.Refresh)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "检查 Bifröst 更新",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
                val lastCheckedLabel = formatBridgeUpdateEpochMillis(check.lastCheckedAt)
                val subline = when {
                    updateState.isCheckingEffective -> "正在从 GitHub 获取最新版本信息…"
                    check.error.isNotBlank() -> "上次检查失败：${check.error}"
                    lastCheckedLabel.isNotEmpty() -> "上次检查：$lastCheckedLabel"
                    else -> "点击查询 GitHub 最新版本与提交记录"
                }
                Text(
                    text = subline,
                    fontSize = 11.sp,
                    color = if (check.error.isNotBlank()) Color(0xFFDC2626) else liuli.onGlassSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (updateState.isCheckingEffective) {
                MediaLoadingSpinner(
                    size = 16.dp,
                    strokeWidth = 2.dp,
                    showBackdrop = false,
                    ringColor = liuli.brand,
                )
            }
            SettingsActionBtn(
                text = if (updateState.isCheckingEffective) "检查中…" else "立即检查更新",
                primary = !check.hasUpdate && !isBusy,
                enabled = !updateState.isCheckingEffective && !isBusy && store.isBridgeConnected,
            ) {
                store.checkServerUpdate(force = true)
            }
        }

        // 6) 发现新版本详情与一键安全更新入口
        if (check.hasUpdate) {
            val aheadBy = check.aheadBy
            val publishedLabel = formatBridgeUpdateEpochMillis(check.publishedAtMs)
                .ifBlank { check.publishedAt.trim() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCardSubtle)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "目标版本：${check.targetDisplayLabel.ifBlank { "最新版本" }}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.onGlass,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (publishedLabel.isNotEmpty()) {
                        Text(
                            text = publishedLabel,
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                            maxLines = 1,
                        )
                    }
                }
                if (check.sourceType != BridgeUpdateSourceType.NONE || (aheadBy != null && aheadBy > 0)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (check.sourceType != BridgeUpdateSourceType.NONE) {
                            DesktopEndpointPillTag(text = check.sourceType.label, color = liuli.brand)
                        }
                        if (aheadBy != null && aheadBy > 0) {
                            DesktopEndpointPillTag(text = "领先 $aheadBy 个提交", color = Color(0xFF16A34A))
                        }
                    }
                }

                if (check.migrationWarning.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFFD97706).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.34f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "迁移与兼容性提醒",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD97706),
                        )
                        Text(
                            text = check.migrationWarning,
                            fontSize = 11.sp,
                            color = liuli.onGlass,
                        )
                    }
                }

                if (check.releaseNotes.isNotBlank()) {
                    Text(
                        text = check.releaseNotes.trim(),
                        fontSize = 11.sp,
                        color = liuli.onGlass,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (check.commits.isNotEmpty()) {
                    Text(
                        text = "近期提交记录",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        check.commits.take(6).forEach { commit ->
                            val line = buildString {
                                append("• ")
                                if (commit.effectiveShortSha.isNotEmpty()) {
                                    append(commit.effectiveShortSha).append(' ')
                                }
                                append(commit.titleLine)
                                if (commit.author.isNotBlank()) {
                                    append("  (").append(commit.author).append(')')
                                }
                            }
                            Text(
                                text = line,
                                fontSize = 11.sp,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (info.canApplyNow) {
                        SettingsActionBtn(
                            text = "一键安全更新",
                            primary = true,
                            enabled = store.isBridgeConnected && !isBusy,
                        ) {
                            showConfirmDialog = true
                        }
                    }
                    if (check.releaseUrl.isNotBlank()) {
                        SettingsActionBtn("查看 GitHub") {
                            DesktopPlatform.openUrlInBrowser(check.releaseUrl)
                        }
                    }
                    if (job.logAvailable && !job.isTerminal && store.isBridgeConnected) {
                        SettingsActionBtn("查看日志") {
                            logDialogUpdateId = job.updateId.takeIf { it.isNotBlank() }
                            showLogDialog = true
                        }
                    }
                }
            }
        }

        // 7) 不可在线自更新提示与手动命令
        if (!deployment.canSelfUpdate || !config.allowRemoteApply) {
            val reason = info.effectiveCantUpdateReason
            val hint = deployment.manualUpdateHint.trim()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFD97706).copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFFD97706).copy(alpha = 0.26f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = reason.ifBlank { "当前部署方式暂不支持一键在线自更新" },
                    fontSize = 11.sp,
                    color = liuli.onGlass,
                )
                if (hint.isNotEmpty()) {
                    SafeSelectionContainer {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = hint,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = liuli.onGlass,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsActionBtn("复制更新命令") {
                            DesktopPlatform.copyTextToClipboard(hint)
                            store.emitLocalToast("已复制更新命令")
                        }
                    }
                }
            }
        }

        // 8) 自动检测与更新渠道配置（服务端持久化）
        SettingsGroupDivider()
        val canEditConfig = store.isBridgeConnected && !updateState.isSavingConfig && !isBusy
        SettingsSwitchRow(
            title = "自动检测服务端更新",
            summary = if (updateState.isSavingConfig) {
                "正在保存服务端更新设置…"
            } else {
                "由 Bifröst 服务端后台定时检查 GitHub 新版本并同步推送通知"
            },
            icon = MiuixIcons.Refresh,
            checked = config.autoCheckEnabled,
            onCheckedChange = { enabled ->
                if (canEditConfig) {
                    store.saveServerUpdateConfig(autoCheckEnabled = enabled)
                }
            },
        )
        if (config.autoCheckEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "检查间隔",
                    fontSize = 12.sp,
                    color = liuli.onGlassSecondary,
                )
                val effectiveMinutes = config.effectiveIntervalMinutes
                val intervalOptions = remember(effectiveMinutes) {
                    buildServerUpdateIntervalOptions(effectiveMinutes)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    intervalOptions.forEach { minutes ->
                        ChoiceChip(
                            label = formatBridgeUpdateInterval(minutes),
                            selected = effectiveMinutes == minutes,
                            onClick = {
                                if (canEditConfig && effectiveMinutes != minutes) {
                                    store.saveServerUpdateConfig(checkIntervalMinutes = minutes)
                                }
                            },
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "更新渠道",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BridgeUpdateChannel.entries.forEach { channel ->
                    ChoiceChip(
                        label = serverUpdateChannelShortLabel(channel),
                        selected = config.channel == channel,
                        onClick = {
                            if (canEditConfig && config.channel != channel) {
                                store.saveServerUpdateConfig(channel = channel)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showConfirmDialog && info != null) {
        BridgeServerUpdateConfirmDialog(
            info = info,
            onConfirm = {
                showConfirmDialog = false
                val targetSha = info.check.latestCommitSha.takeIf { it.isNotBlank() }
                val targetVer = info.check.latestVersion.takeIf { it.isNotBlank() }
                store.applyServerUpdate(targetCommitSha = targetSha, targetVersion = targetVer)
            },
            onDismiss = { showConfirmDialog = false },
        )
    }

    if (showLogDialog) {
        BridgeServerUpdateLogDialog(
            store = store,
            updateId = logDialogUpdateId,
            onDismiss = { showLogDialog = false },
        )
    }
}

@Composable
private fun BridgeServerUpdateConfirmDialog(
    info: BridgeServerUpdateInfo,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val current = info.current
    val deployment = info.deployment
    val check = info.check
    val aheadBy = check.aheadBy
    val scrollState = rememberScrollState()

    DesktopModalDialog(
        title = "确认更新 Bifröst 服务端",
        subtitle = "当前 ${current.displayLabel.ifBlank { "未知" }} → 目标 ${check.targetDisplayLabel.ifBlank { "最新" }}",
        onDismiss = onDismiss,
        width = 560.dp,
        maxHeight = 620.dp,
        footer = {
            SettingsActionBtn("取消") { onDismiss() }
            SettingsActionBtn("确认并开始安全更新", primary = true) { onConfirm() }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(liuli.surfaceCardSubtle)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "部署方式：${deployment.effectiveModeLabel}（${deployment.supervisorDisplayLabel}）",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        if (check.sourceType != BridgeUpdateSourceType.NONE) {
                            DesktopEndpointPillTag(
                                text = check.sourceType.label,
                                color = liuli.brand,
                            )
                        }
                    }
                    val versionSummary = buildString {
                        append(current.displayLabel.ifBlank { "当前版本" })
                        append("  →  ")
                        append(check.targetDisplayLabel.ifBlank { "最新版本" })
                        if (aheadBy != null && aheadBy > 0) {
                            append("（领先 $aheadBy 个提交）")
                        }
                    }
                    Text(
                        text = versionSummary,
                        fontSize = 12.sp,
                        color = liuli.brand,
                    )
                }

                if (check.migrationWarning.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFD97706).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.34f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "迁移与兼容性提醒",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD97706),
                        )
                        Text(
                            text = check.migrationWarning,
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF16A34A).copy(alpha = 0.08f))
                        .border(1.dp, Color(0xFF16A34A).copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "安全更新与自动回滚保障",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF16A34A),
                    )
                    Text(
                        text = buildServerUpdateSafetyGuaranteeText(deployment.mode),
                        fontSize = 11.sp,
                        color = liuli.onGlass,
                    )
                }

                if (check.releaseNotes.isNotBlank()) {
                    Text(
                        text = "更新说明",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                    )
                    Text(
                        text = check.releaseNotes.trim(),
                        fontSize = 12.sp,
                        color = liuli.onGlass,
                    )
                }

                if (check.commits.isNotEmpty()) {
                    Text(
                        text = "包含提交（最近 ${minOf(check.commits.size, 8)} 条）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        check.commits.take(8).forEach { commit ->
                            val line = buildString {
                                append("• ")
                                if (commit.effectiveShortSha.isNotEmpty()) {
                                    append(commit.effectiveShortSha).append(' ')
                                }
                                append(commit.titleLine)
                                if (commit.author.isNotBlank()) {
                                    append("  (").append(commit.author).append(')')
                                }
                            }
                            Text(
                                text = line,
                                fontSize = 11.sp,
                                color = liuli.onGlass,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            DesktopVerticalScrollbarOverlay(scrollState = scrollState, compact = true)
        }
    }
}

@Composable
private fun BridgeServerUpdateLogDialog(
    store: AppStore,
    updateId: String?,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var reloadSeq by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var logContent by remember { mutableStateOf("") }
    var resolvedUpdateId by remember { mutableStateOf(updateId.orEmpty()) }
    val scrollState = rememberScrollState()

    LaunchedEffect(updateId, reloadSeq) {
        isLoading = true
        errorText = null
        val res = store.fetchServerUpdateLog(updateId = updateId, maxLines = 200)
        res.onSuccess { data ->
            resolvedUpdateId = data.updateId.ifBlank { updateId.orEmpty() }
            logContent = data.log
            isLoading = false
        }.onFailure { err ->
            errorText = err.message ?: "获取更新日志失败"
            isLoading = false
        }
    }

    DesktopModalDialog(
        title = "Bifröst 更新日志",
        subtitle = resolvedUpdateId.takeIf { it.isNotBlank() }?.let { "任务 ID：$it" },
        onDismiss = onDismiss,
        width = 680.dp,
        maxHeight = 600.dp,
        footer = {
            if (logContent.isNotBlank()) {
                SettingsActionBtn("复制日志") {
                    DesktopPlatform.copyTextToClipboard(logContent)
                    store.emitLocalToast("已复制更新日志")
                }
            }
            SettingsActionBtn("刷新", enabled = !isLoading) {
                reloadSeq += 1
            }
            SettingsActionBtn("关闭", primary = true) { onDismiss() }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp, max = 440.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(liuli.surfaceCardSubtle)
                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            when {
                isLoading -> {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = liuli.brand,
                        )
                        Text(
                            text = "正在加载更新日志…",
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                }
                !errorText.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            fontSize = 12.sp,
                            color = Color(0xFFDC2626),
                        )
                        SettingsActionBtn("重试") { reloadSeq += 1 }
                    }
                }
                logContent.isBlank() -> {
                    Text(
                        text = "暂无更新日志内容",
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    SafeSelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(end = 10.dp),
                        ) {
                            Text(
                                text = logContent,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                color = liuli.onGlass,
                            )
                        }
                    }
                    DesktopVerticalScrollbarOverlay(scrollState = scrollState, compact = true)
                }
            }
        }
    }
}

@Composable
private fun AccountsSettingsTab(
    accountRegistry: AccountRegistryState,
    onSwitchAccount: (String) -> Unit,
    onOpenAddAccount: () -> Unit,
    onRenameAccount: (String, String) -> Unit,
    onDeleteAccount: (String) -> Boolean,
) {
    val liuli = LocalLiuliPalette.current
    var renamingAccount by remember { mutableStateOf<AccountProfile?>(null) }
    var deletingAccount by remember { mutableStateOf<AccountProfile?>(null) }

    SettingsSectionGroup("多账号管理") {
        Text(
            text = "每个账号的聊天缓存、壁纸、设置与 Bifröst 登录凭证彼此独立；外观与窗口布局全局共享。右键左下角头像或顶部账号胶囊也可快速切换。",
            fontSize = 12.sp,
            color = liuli.onGlassSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionBtn("添加新账号", primary = true) {
                onOpenAddAccount()
            }
        }
    }

    SettingsSectionGroup("已保存账号 (${accountRegistry.accounts.size})") {
        val canDeleteAny = accountRegistry.accounts.size > 1
        accountRegistry.accounts.forEachIndexed { idx, profile ->
            if (idx > 0) {
                SettingsGroupDivider()
            }
            val isActive = profile.id == accountRegistry.activeId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (profile.uin > 0L) {
                    ChatAvatar(
                        id = profile.uin,
                        name = profile.displayName,
                        isGroup = false,
                        size = 38.dp,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(liuli.brand.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = profile.displayName.take(1).uppercase(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.brand,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = profile.displayName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(liuli.brand.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "当前",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liuli.brand,
                                )
                            }
                        }
                    }
                    Text(
                        text = profile.subtitle,
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!isActive) {
                        SettingsActionBtn("切换", primary = true) {
                            onSwitchAccount(profile.id)
                        }
                    }
                    SettingsActionBtn("重命名") {
                        renamingAccount = profile
                    }
                    if (!isActive && canDeleteAny) {
                        SettingsActionBtn("删除") {
                            deletingAccount = profile
                        }
                    }
                }
            }
        }
    }

    val renameTarget = renamingAccount
    if (renameTarget != null) {
        var labelInput by remember(renameTarget.id) { mutableStateOf(renameTarget.label) }
        DesktopModalDialog(
            title = "重命名账号",
            subtitle = "留空将自动使用 QQ 昵称或 QQ 号显示",
            onDismiss = { renamingAccount = null },
            width = 380.dp,
            footer = {
                TextButton(
                    text = "取消",
                    onClick = { renamingAccount = null },
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = COMPACT_BTN_PADDING,
                    textStyle = MiuixTheme.textStyles.button,
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = COMPACT_BTN_PADDING,
                    textStyle = MiuixTheme.textStyles.button,
                    onClick = {
                        onRenameAccount(renameTarget.id, labelInput)
                        renamingAccount = null
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                placeholder = "账号备注名（可选）",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val deleteTarget = deletingAccount
    if (deleteTarget != null) {
        DesktopModalDialog(
            title = "删除账号",
            subtitle = "确定删除「${deleteTarget.displayName}」？该账号本地缓存与凭证将被清理且不可恢复。",
            onDismiss = { deletingAccount = null },
            width = 400.dp,
            footer = {
                TextButton(
                    text = "取消",
                    onClick = { deletingAccount = null },
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = COMPACT_BTN_PADDING,
                    textStyle = MiuixTheme.textStyles.button,
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    cornerRadius = 10.dp,
                    minHeight = 34.dp,
                    insideMargin = COMPACT_BTN_PADDING,
                    textStyle = MiuixTheme.textStyles.button,
                    onClick = {
                        onDeleteAccount(deleteTarget.id)
                        deletingAccount = null
                    },
                )
            },
        ) {
            Text(
                text = "账号标识：${deleteTarget.id} · ${deleteTarget.subtitle}",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatSettingsTab(
    store: AppStore,
    onOpenWallpaperSettings: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val prefs = store.prefsState
    val roundedFontSize = prefs.chatFontSizeSp.roundToInt()
    val effectiveMediaScale = sanitizeChatMediaPreviewScale(prefs.chatMediaPreviewScale)
    val mediaScalePercent = formatChatMediaPreviewScalePercent(effectiveMediaScale)
    val photoMaxWidthDp = (260f * effectiveMediaScale).roundToInt()
    val stickerMaxDimDp = (148f * effectiveMediaScale).roundToInt()
    var newBlockedWord by remember { mutableStateOf("") }

    SettingsSectionGroup("效果预览") {
        DesktopChatPreviewCard(
            wallpaper = prefs.globalChatWallpaper,
            fontSizeSp = prefs.chatFontSizeSp,
            showMessageSeconds = prefs.showMessageSeconds,
            textOptions = prefs.chatTextDisplayOptions,
            animatedEmojiEnabled = prefs.animatedEmojiEnabled,
        )
    }

    SettingsSectionGroup("聊天背景与显示大小") {
        val wpName = ChatWallpaperPresets.displayName(prefs.globalChatWallpaper)
        val customCount = prefs.roomChatWallpapers.size
        val wpSummary = if (customCount > 0) {
            "当前全局：$wpName · 已为 $customCount 个会话单独设置"
        } else {
            "当前全局：$wpName · 支持设置到单个或所有聊天"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenWallpaperSettings)
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsRowIcon(MiuixIcons.Image)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "聊天背景", fontSize = 13.sp, color = liuli.onGlass)
                Text(text = wpSummary, fontSize = 11.sp, color = liuli.onGlassSecondary)
            }
            SettingsActionBtn("前往壁纸设置", onClick = onOpenWallpaperSettings)
        }

        SettingsGroupDivider()

        SettingsSliderRow(
            label = "消息文字大小",
            valueText = "$roundedFontSize sp",
            value = prefs.chatFontSizeSp,
            range = MIN_CHAT_FONT_SIZE_SP..MAX_CHAT_FONT_SIZE_SP,
            onValueChange = { store.setChatFontSizeSp(it.roundToInt().toFloat()) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "较小 (${MIN_CHAT_FONT_SIZE_SP.toInt()} sp)",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            if (roundedFontSize != DEFAULT_CHAT_FONT_SIZE_SP.toInt()) {
                Text(
                    text = "恢复默认 (${DEFAULT_CHAT_FONT_SIZE_SP.toInt()} sp)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { store.setChatFontSizeSp(DEFAULT_CHAT_FONT_SIZE_SP) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "较大 (${MAX_CHAT_FONT_SIZE_SP.toInt()} sp)",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
        }

        SettingsGroupDivider()

        SettingsSliderRow(
            label = "图片与表情预览大小",
            hint = "单图上限 $photoMaxWidthDp dp · 表情上限 $stickerMaxDimDp dp，仅缩放聊天流中的图片与表情包贴图",
            valueText = "$mediaScalePercent%",
            value = effectiveMediaScale,
            range = MIN_CHAT_MEDIA_PREVIEW_SCALE..MAX_CHAT_MEDIA_PREVIEW_SCALE,
            onValueChange = { store.setChatMediaPreviewScale(snapChatMediaPreviewScale(it)) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "较小 (${formatChatMediaPreviewScalePercent(MIN_CHAT_MEDIA_PREVIEW_SCALE)}%)",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            if (mediaScalePercent != 100) {
                Text(
                    text = "恢复默认 (100%)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            store.setChatMediaPreviewScale(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "较大 (${formatChatMediaPreviewScalePercent(MAX_CHAT_MEDIA_PREVIEW_SCALE)}%)",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                .background(if (liuli.isDark) Color(0xFF14161A) else Color(0xFFF3F5F8)),
        ) {
            DesktopWallpaperPreviewBackdrop(
                wallpaper = prefs.globalChatWallpaper,
                modifier = Modifier.matchParentSize(),
            )
            ChatMediaPreviewSampleContent(
                previewScale = effectiveMediaScale,
                showMessageSeconds = prefs.showMessageSeconds,
                isDark = liuli.isDark,
                basePhotoWidthDp = 112f,
                basePhotoHeightDp = 84f,
                baseStickerSizeDp = 70f,
            )
        }
    }

    SettingsSectionGroup("交互与显示") {
        SettingsSwitchRow(
            title = "消息时间显示秒",
            summary = "开启后在聊天气泡与图片时间中显示秒数（如 17:22:32），关闭时仅显示时分（17:22）",
            icon = MiuixIcons.Info,
            checked = prefs.showMessageSeconds,
            onCheckedChange = store::setShowMessageSeconds,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "对话中显示双方头像",
            summary = "默认关闭，开启后在气泡右侧同步显示自己头像",
            icon = MiuixIcons.Messages,
            checked = prefs.showSelfAvatarInChat,
            onCheckedChange = store::setShowSelfAvatarInChat,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "回车键发送消息（Shift+Enter 换行）",
            summary = "关闭后需按 ${DesktopPlatform.primaryModifierLabel()}Enter 发送消息",
            icon = MiuixIcons.Send,
            checked = prefs.enterToSend,
            onCheckedChange = store::setEnterToSend,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "Markdown 渲染",
            summary = "自动识别并渲染聊天中的 Markdown（标题、粗体、代码、表格、Mermaid 图表等），可在右键菜单切换原文",
            icon = MiuixIcons.Tune,
            checked = prefs.markdownEnabled,
            onCheckedChange = store::setMarkdownEnabled,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "输入框 Markdown 渲染",
            summary = "开启后在聊天输入框中实时渲染 Markdown 格式并隐藏语法标记，关闭后显示原始文本",
            icon = MiuixIcons.Tune,
            checked = prefs.composerMarkdownEnabled,
            onCheckedChange = store::setComposerMarkdownEnabled,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "动态emoji",
            summary = "开启后聊天与回应中的 emoji 将以动态效果展示，单独发送 1~9 个 emoji 时无气泡放大播放",
            icon = MiuixIcons.Theme,
            checked = prefs.animatedEmojiEnabled,
            onCheckedChange = store::setAnimatedEmojiEnabled,
        )
        SettingsGroupDivider()
        SettingsLabelRow("群成员昵称着色")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SenderNameColorMode.entries.forEach { m ->
                ChoiceChip(m.label, prefs.senderNameColorMode == m) { store.setSenderNameColorMode(m) }
            }
        }
    }

    SettingsSectionGroup("输入与消息处理") {
        val draftSyncSummary = when {
            !prefs.bridgeDraftSync -> "关闭后草稿仅保存在本地，不与其他设备同步"
            !store.isBridgeConnected -> "开启后将通过 Bifröst 在多设备间同步私聊与群聊草稿（当前 Bifröst 未连接）"
            !store.supportsBridgeDraftSync -> "开启后将通过 Bifröst 在多设备间同步私聊与群聊草稿（当前 Bifröst 暂不支持）"
            else -> "开启后在私聊与群聊中输入的草稿将通过 Bifröst 跨设备实时同步"
        }
        SettingsSwitchRow(
            title = "跨设备同步草稿",
            summary = draftSyncSummary,
            icon = MiuixIcons.CloudFill,
            checked = prefs.bridgeDraftSync,
            onCheckedChange = store::setBridgeDraftSyncEnabled,
        )
        if (prefs.bridgeDraftSync && store.isBridgeConnected && store.supportsBridgeDraftSync) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsActionBtn(
                    text = if (store.isSyncingDrafts) "同步中…" else "立即同步草稿",
                    primary = true,
                    enabled = !store.isSyncingDrafts,
                ) {
                    store.syncDraftsWithBridge(manual = true)
                }
            }
        }

        SettingsGroupDivider()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "输入框提示文本", fontSize = 13.sp, color = liuli.onGlass)
                if (prefs.composerPlaceholder.isNotEmpty()) {
                    Text(
                        text = "恢复默认",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { store.setComposerPlaceholder("") }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "自定义聊天输入框为空时显示的文本，留空则显示默认「$DEFAULT_COMPOSER_PLACEHOLDER」",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            DesktopCompactTextField(
                value = prefs.composerPlaceholder,
                onValueChange = store::setComposerPlaceholder,
                placeholder = DEFAULT_COMPOSER_PLACEHOLDER,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsGroupDivider()

        SettingsSwitchRow(
            title = "消息 Pangu 化",
            summary = "默认关闭，开启后按 Pangu 标准在中英文、数字与标点之间自动添加空格并规范标点",
            icon = MiuixIcons.Tune,
            checked = prefs.panguEnabled,
            onCheckedChange = store::setPanguEnabled,
        )

        SettingsGroupDivider()

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "屏蔽词", fontSize = 13.sp, color = liuli.onGlass)
                if (prefs.blockedWords.isNotEmpty()) {
                    Text(
                        text = "清空全部 (${prefs.blockedWords.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { store.clearBlockedWords() }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = "从聊天文字中直接削除已设置的屏蔽词（如屏蔽「可惜」后，「那真的很可惜了」显示为「那真的很了」）",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            val submitBlockedWord = {
                val candidate = newBlockedWord.trim()
                if (candidate.isNotEmpty()) {
                    if (store.addBlockedWord(candidate)) {
                        newBlockedWord = ""
                    } else {
                        store.emitLocalToast("该屏蔽词已存在或已达上限")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopCompactTextField(
                    value = newBlockedWord,
                    onValueChange = { newBlockedWord = it },
                    placeholder = "输入要屏蔽的词语，回车添加…",
                    onSubmit = submitBlockedWord,
                    modifier = Modifier.weight(1f),
                )
                SettingsActionBtn(
                    text = "添加",
                    primary = true,
                    enabled = newBlockedWord.isNotBlank(),
                    onClick = submitBlockedWord,
                )
            }
            if (prefs.blockedWords.isEmpty()) {
                Text(
                    text = "暂未设置屏蔽词",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    prefs.blockedWords.forEach { word ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(liuli.surfaceCardSubtle)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = word,
                                fontSize = 12.sp,
                                color = liuli.onGlass,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .clickable { store.removeBlockedWord(word) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Close,
                                    contentDescription = "移除屏蔽词",
                                    tint = liuli.onGlassSecondary,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberSettingsWallpaperPreviewBitmap(
    wallpaper: ChatWallpaper,
    maxDimensionPx: Int,
    containerSizePx: IntSize,
    fitCover: Boolean,
    fallbackWidthDp: Float = 480f,
    fallbackHeightDp: Float = 180f,
): ImageBitmap? {
    val density = LocalDensity.current.density
    val effectiveContainerW = containerSizePx.width.takeIf { it > 1 }?.toFloat() ?: (fallbackWidthDp * density)
    val effectiveContainerH = containerSizePx.height.takeIf { it > 1 }?.toFloat() ?: (fallbackHeightDp * density)
    // Bucket measured size to 16px steps so tiny layout jitter doesn't re-run blur on every pixel.
    val bucketW = ((effectiveContainerW / 16f).roundToInt().coerceAtLeast(1) * 16).toFloat()
    val bucketH = ((effectiveContainerH / 16f).roundToInt().coerceAtLeast(1) * 16).toFloat()
    return produceState<ImageBitmap?>(
        initialValue = null,
        key1 = wallpaper.type,
        key2 = wallpaper.imagePath to (maxDimensionPx to fitCover),
        key3 = Triple(wallpaper.blurDp, density, bucketW to bucketH),
    ) {
        value = if (wallpaper.type == ChatWallpaperType.IMAGE) {
            val path = wallpaper.imagePath?.takeIf { it.isNotBlank() }
            if (path != null) {
                val raw = loadCachedLocalStaticBitmap(path, maxDimensionPx = maxDimensionPx)
                if (raw != null && wallpaper.blurDp > 0.5f) {
                    val sigmaPx = computeWallpaperBlurSigmaForContainerPx(
                        blurDp = wallpaper.blurDp,
                        density = density,
                        bitmapWidthPx = raw.width,
                        bitmapHeightPx = raw.height,
                        containerWidthPx = bucketW,
                        containerHeightPx = bucketH,
                        fitCover = fitCover,
                    )
                    withContext(Dispatchers.Default) {
                        blurImageBitmapOnce(raw, sigmaPx) ?: raw
                    }
                } else {
                    raw
                }
            } else {
                null
            }
        } else {
            null
        }
    }.value
}

@Composable
private fun DesktopWallpaperPreviewBackdrop(
    wallpaper: ChatWallpaper,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val baseColor = if (liuli.isDark) Color(0xFF14161A) else Color(0xFFF3F5F8)
    var cardSizePx by remember { mutableStateOf(IntSize.Zero) }
    val wallpaperPreviewMaxDimPx = quantizeDecodeDimensionPx(480f, LocalDensity.current.density, minPx = 384, maxPx = 960)
    val imageBitmap = rememberSettingsWallpaperPreviewBitmap(
        wallpaper = wallpaper,
        maxDimensionPx = wallpaperPreviewMaxDimPx,
        containerSizePx = cardSizePx,
        fitCover = liuli.wallpaperFitCover,
        fallbackWidthDp = 480f,
        fallbackHeightDp = 180f,
    )

    Box(modifier = modifier.onSizeChanged { if (it.width > 0 && it.height > 0) cardSizePx = it }) {
        when (wallpaper.type) {
            ChatWallpaperType.DEFAULT -> {
                val tint = MiuixTheme.colorScheme.primary.copy(alpha = if (liuli.isDark) 0.12f else 0.08f)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Brush.radialGradient(colors = listOf(tint, baseColor))),
                )
            }
            ChatWallpaperType.SOLID -> {
                val c = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else baseColor
                Box(modifier = Modifier.matchParentSize().background(c))
            }
            ChatWallpaperType.GRADIENT -> {
                val c1 = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else baseColor
                val c2 = if (wallpaper.secondaryColor != 0) Color(wallpaper.secondaryColor) else c1
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Brush.linearGradient(colors = listOf(c1, c2))),
                )
            }
            ChatWallpaperType.IMAGE -> {
                if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = if (liuli.wallpaperFitCover) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.matchParentSize(),
                    )
                    if (wallpaper.dimAlpha > 0.005f) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = wallpaper.dimAlpha)),
                        )
                    }
                }
            }
        }
        if (liuli.hasWallpaper && liuli.scrimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(liuli.scrimColor.copy(alpha = liuli.scrimAlpha)),
            )
        }
    }
}

@Composable
private fun DesktopChatPreviewCard(
    wallpaper: ChatWallpaper,
    fontSizeSp: Float,
    showMessageSeconds: Boolean,
    textOptions: ChatTextDisplayOptions,
    animatedEmojiEnabled: Boolean = LocalAnimatedEmojiEnabled.current,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val baseColor = if (liuli.isDark) Color(0xFF14161A) else Color(0xFFF3F5F8)
    val lineHeightSp = fontSizeSp * 1.4f
    val incomingShape = remember {
        ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false)
    }
    val outgoingShape = remember {
        ChatBubbleShape(isSelf = true, isTopNear = false, isBottomNear = false)
    }
    val hairlineBorderColor = if (!chatColors.isDark) Color.Black.copy(alpha = 0.06f) else null
    val previewSenderColor = remember(chatColors.isDark) {
        chatSenderNameColor(10001L, chatColors.isDark)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
            .background(baseColor),
    ) {
        DesktopWallpaperPreviewBackdrop(
            wallpaper = wallpaper,
            modifier = Modifier.matchParentSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Start)
                    .widthIn(max = 320.dp)
                    .clip(incomingShape)
                    .background(chatColors.otherBubble)
                    .then(
                        if (hairlineBorderColor != null) {
                            Modifier.border(0.6.dp, hairlineBorderColor, incomingShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "林清",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = previewSenderColor,
                )
                Text(
                    text = MessageTextPostProcessor.processPlainText(
                        "你好，这套Hikaria2.0聊天外观看起来如何？",
                        textOptions,
                    ),
                    fontSize = fontSizeSp.sp,
                    lineHeight = lineHeightSp.sp,
                    color = chatColors.onOtherBubble,
                )
                Text(
                    text = if (showMessageSeconds) "17:22:31" else "17:22",
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = chatColors.onOtherBubble.copy(alpha = 0.52f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.End)
                    .widthIn(max = 320.dp)
                    .clip(outgoingShape)
                    .background(chatColors.myBubble)
                    .then(
                        if (hairlineBorderColor != null) {
                            Modifier.border(0.6.dp, hairlineBorderColor, outgoingShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = MessageTextPostProcessor.processPlainText(
                            "清晰又舒服，背景与字号正好！",
                            textOptions,
                        ),
                        fontSize = fontSizeSp.sp,
                        lineHeight = lineHeightSp.sp,
                        color = chatColors.onMyBubble,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (animatedEmojiEnabled) {
                        DesktopAnimatedEmojiView(
                            codepoint = "1f60a",
                            fallbackEmoji = "😊",
                            fallbackFontSizeSp = fontSizeSp,
                            modifier = Modifier.size(lineHeightSp.dp),
                        )
                    } else {
                        Text(
                            text = "😊",
                            fontSize = fontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                        )
                    }
                }
                Text(
                    text = if (showMessageSeconds) "17:22:32" else "17:22",
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = chatColors.onMyBubble.copy(alpha = 0.52f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
            if (animatedEmojiEnabled) {
                DesktopAnimatedEmojiView(
                    codepoint = "2764_fe0f",
                    fallbackEmoji = "❤️",
                    fallbackFontSizeSp = 34f,
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(44.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(outgoingShape)
                        .background(chatColors.myBubble)
                        .then(
                            if (hairlineBorderColor != null) {
                                Modifier.border(0.6.dp, hairlineBorderColor, outgoingShape)
                            } else {
                                Modifier
                            },
                        )
                        .padding(start = 12.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
                ) {
                    Text(
                        text = "❤️",
                        fontSize = fontSizeSp.sp,
                        lineHeight = lineHeightSp.sp,
                        color = chatColors.onMyBubble,
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassMaterialPreviewCard(
    wallpaper: ChatWallpaper,
    glass: LiuliGlassSettings,
) {
    val liuli = LocalLiuliPalette.current
    val realtimeEnabled = LocalLiquidGlass.current
    val isLiquid = glass.materialStyle == GlassMaterialStyle.LIQUID
    val previewBackdrop = if (!isLiquid && realtimeEnabled) rememberLayerBackdrop() else null
    val previewLiquidBackdrop = if (isLiquid && realtimeEnabled) rememberKyantLayerBackdrop() else null
    val cardShape = RoundedCornerShape(14.dp)

    var glassCardSizePx by remember { mutableStateOf(IntSize.Zero) }
    val wallpaperPreviewMaxDimPx = quantizeDecodeDimensionPx(480f, LocalDensity.current.density, minPx = 384, maxPx = 960)
    val imageBitmap = rememberSettingsWallpaperPreviewBitmap(
        wallpaper = wallpaper,
        maxDimensionPx = wallpaperPreviewMaxDimPx,
        containerSizePx = glassCardSizePx,
        fitCover = liuli.wallpaperFitCover,
        fallbackWidthDp = 480f,
        fallbackHeightDp = 112f,
    )

    val summaryText = if (!realtimeEnabled) {
        "实时玻璃 Backdrop 已关闭 · 当前使用实色降级面板"
    } else if (isLiquid) {
        val parts = buildList {
            add("模糊 ${glass.liquidBlurDp.roundToInt()}dp")
            add("折射 ${glass.liquidRefractionHeightDp.roundToInt()}/${glass.liquidRefractionAmountDp.roundToInt()}dp")
            if (glass.liquidDispersion) add("色散")
            if (glass.liquidVibrancy) add("活力")
        }
        parts.joinToString(" · ")
    } else {
        val opacity = if (liuli.isDark) glass.opacityDark else glass.opacityLight
        "模糊 ${glass.blurDp.roundToInt()}dp · 不透明 ${(opacity * 100).roundToInt()}% · 泛光 ${(glass.glowStrength * 100).roundToInt()}%"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .onSizeChanged { if (it.width > 0 && it.height > 0) glassCardSizePx = it }
            .clip(cardShape)
            .border(1.dp, liuli.hairline, cardShape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (previewBackdrop != null) Modifier.layerBackdrop(previewBackdrop) else Modifier)
                .then(if (previewLiquidBackdrop != null) Modifier.kyantLayerBackdrop(previewLiquidBackdrop) else Modifier),
        ) {
            when (wallpaper.type) {
                ChatWallpaperType.IMAGE if imageBitmap != null -> {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = if (liuli.wallpaperFitCover) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (wallpaper.dimAlpha > 0.005f) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = wallpaper.dimAlpha)))
                    }
                }
                ChatWallpaperType.SOLID -> {
                    val c = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else liuli.brand
                    Box(modifier = Modifier.fillMaxSize().background(c))
                }
                ChatWallpaperType.GRADIENT -> {
                    val c1 = if (wallpaper.primaryColor != 0) Color(wallpaper.primaryColor) else liuli.brand
                    val c2 = if (wallpaper.secondaryColor != 0) Color(wallpaper.secondaryColor) else liuli.tertiary
                    Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(colors = listOf(c1, c2))))
                }
                else -> {
                    val gradColors = if (liuli.isDark) {
                        listOf(Color(0xFF102042), Color(0xFF28437A), Color(0xFF6A2E5E), Color(0xFFD2644B))
                    } else {
                        listOf(Color(0xFF5FA8F5), Color(0xFF83C5BE), Color(0xFFE994B2), Color(0xFFF6BD60))
                    }
                    Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(colors = gradColors)))
                }
            }
            if (liuli.hasWallpaper && liuli.scrimAlpha > 0.005f) {
                Box(modifier = Modifier.fillMaxSize().background(liuli.scrimColor.copy(alpha = liuli.scrimAlpha)))
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 28.dp.toPx()
                val lineColor = (if (liuli.isDark) Color.White else Color.Black).copy(alpha = 0.10f)
                var x = step
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                    y += step
                }
                drawCircle(
                    color = liuli.brand.copy(alpha = 0.42f),
                    radius = 44.dp.toPx(),
                    center = Offset(size.width * 0.22f, size.height * 0.48f),
                )
                drawCircle(
                    color = liuli.tertiary.copy(alpha = 0.40f),
                    radius = 52.dp.toPx(),
                    center = Offset(size.width * 0.78f, size.height * 0.56f),
                )
            }
        }

        CompositionLocalProvider(
            LocalBackdrop provides previewBackdrop,
            LocalLiquidBackdrop provides previewLiquidBackdrop,
        ) {
            GlassPanel(
                role = GlassPanelRole.CAPSULE,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${glass.materialStyle.label}预览",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = liuli.onGlass,
                    )
                    Text(
                        text = summaryText,
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsTab(
    store: AppStore,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    detectedDisplayScale: DetectedDisplayScale,
    onRedetectDisplayScale: () -> Unit,
    onRestartApplication: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val prefs = store.prefsState
    val glass = prefs.glassSettings
    val roles = prefs.colorRoles
    val analysis = LocalWallpaperAnalysis.current
    val effectiveSeed = LocalEffectiveSeedArgb.current
    val mismatch = WallpaperSeedExtractor.isWallpaperThemeMismatch(analysis?.averageLuminance, liuli.isDark)

    val systemFonts = remember { DesktopPlatform.listSystemFontFamilies() }
    var fontQuery by remember { mutableStateOf("") }
    var showFontList by remember { mutableStateOf(false) }
    var draftUiScale by remember { mutableStateOf<Float?>(null) }

    // 顶部分段切换：材质 / 壁纸 / 配色 / 显示与布局
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(liuli.surfaceCard)
            .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        APPEARANCE_SUB_TABS.forEachIndexed { idx, label ->
            val selected = subTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) liuli.brand else Color.Transparent)
                    .clickable { onSubTabChange(idx) }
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
            SettingsSectionGroup("主题与材质") {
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
                        onSelect = { mode -> store.setThemeMode(mode) },
                    )
                }
                SettingsGroupDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "玻璃材质",
                            fontSize = 13.sp,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        SegmentedPillRow(
                            options = GlassMaterialStyle.entries.map { it to it.label },
                            selected = glass.materialStyle,
                            onSelect = { style -> store.setGlassSettings(glass.copy(materialStyle = style)) },
                        )
                    }
                    Text(
                        text = if (prefs.liquidGlassEnabled) {
                            glass.materialStyle.hint
                        } else {
                            "${glass.materialStyle.hint}（需开启下方实时玻璃材质）"
                        },
                        fontSize = 11.sp,
                        color = liuli.onGlassSecondary,
                    )
                }
                SettingsGroupDivider()
                SettingsSwitchRow(
                    title = "实时玻璃材质 Backdrop",
                    summary = "开启后由 GPU 实时采样底层壁纸与消息流；关闭后降级为轻量纯色面板",
                    icon = MiuixIcons.Theme,
                    checked = prefs.liquidGlassEnabled,
                    onCheckedChange = { enabled -> store.setLiquidGlassEnabled(enabled) },
                )
            }

            GlassMaterialPreviewCard(
                wallpaper = prefs.globalChatWallpaper,
                glass = glass,
            )

            SettingsSectionGroup(
                title = if (glass.materialStyle == GlassMaterialStyle.LIQUID) "液态玻璃参数" else "磨砂玻璃参数",
            ) {
                if (glass.materialStyle == GlassMaterialStyle.LIQUID) {
                    val isClearPreset = glass.liquidBlurDp in 2.5f..3.5f &&
                        glass.liquidRefractionHeightDp in 15.5f..16.5f &&
                        glass.liquidRefractionAmountDp in 31.5f..32.5f &&
                        glass.liquidDispersion
                    val isBalancedPreset = glass.liquidBlurDp in 3.5f..4.5f &&
                        glass.liquidRefractionHeightDp in 13.5f..14.5f &&
                        glass.liquidRefractionAmountDp in 27.5f..28.5f &&
                        glass.liquidDispersion
                    val isSoftPreset = glass.liquidBlurDp in 9.5f..10.5f &&
                        glass.liquidRefractionHeightDp in 9.5f..10.5f &&
                        glass.liquidRefractionAmountDp in 17.5f..18.5f &&
                        !glass.liquidDispersion

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("预设风格", fontSize = 12.sp, color = liuli.onGlassSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ChoiceChip("清透透镜", isClearPreset) {
                                store.setGlassSettings(
                                    glass.copy(
                                        liquidBlurDp = 3f,
                                        liquidRefractionHeightDp = 16f,
                                        liquidRefractionAmountDp = 32f,
                                        liquidSurfaceAlphaLight = 0.14f,
                                        liquidSurfaceAlphaDark = 0.18f,
                                        liquidHighlightStrength = 0.85f,
                                        liquidShadowStrength = 0.55f,
                                        liquidVibrancy = true,
                                        liquidDispersion = true,
                                    ),
                                )
                            }
                            ChoiceChip("均衡标准", isBalancedPreset) {
                                store.setGlassSettings(
                                    glass.copy(
                                        liquidBlurDp = 4f,
                                        liquidRefractionHeightDp = 14f,
                                        liquidRefractionAmountDp = 28f,
                                        liquidSurfaceAlphaLight = 0.18f,
                                        liquidSurfaceAlphaDark = 0.22f,
                                        liquidHighlightStrength = 0.75f,
                                        liquidShadowStrength = 0.55f,
                                        liquidVibrancy = true,
                                        liquidDispersion = true,
                                    ),
                                )
                            }
                            ChoiceChip("柔润护眼", isSoftPreset) {
                                store.setGlassSettings(
                                    glass.copy(
                                        liquidBlurDp = 10f,
                                        liquidRefractionHeightDp = 10f,
                                        liquidRefractionAmountDp = 18f,
                                        liquidSurfaceAlphaLight = 0.28f,
                                        liquidSurfaceAlphaDark = 0.34f,
                                        liquidHighlightStrength = 0.55f,
                                        liquidShadowStrength = 0.50f,
                                        liquidVibrancy = true,
                                        liquidDispersion = false,
                                    ),
                                )
                            }
                        }
                    }

                    SettingsSliderRow(
                        label = "通透模糊",
                        hint = "液态透镜下层背景模糊半径（侧边与大面板会自动增强柔化）",
                        valueText = "${glass.liquidBlurDp.roundToInt()} dp",
                        value = glass.liquidBlurDp,
                        range = 0f..32f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidBlurDp = it)) },
                    )
                    SettingsSliderRow(
                        label = "折射边缘厚度",
                        hint = "曲面边缘向内弯曲的光学折射带宽",
                        valueText = "${glass.liquidRefractionHeightDp.roundToInt()} dp",
                        value = glass.liquidRefractionHeightDp,
                        range = 0f..32f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidRefractionHeightDp = it)) },
                    )
                    SettingsSliderRow(
                        label = "折射强度",
                        hint = "光线经过曲面边缘时的偏移幅度",
                        valueText = "${glass.liquidRefractionAmountDp.roundToInt()} dp",
                        value = glass.liquidRefractionAmountDp,
                        range = 0f..64f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidRefractionAmountDp = it)) },
                    )
                    SettingsSliderRow(
                        label = "表面膜层（浅色）",
                        hint = "浅色模式下液态玻璃表面的通透着色浓度",
                        valueText = "${(glass.liquidSurfaceAlphaLight * 100).roundToInt()}%",
                        value = glass.liquidSurfaceAlphaLight,
                        range = 0.02f..0.60f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidSurfaceAlphaLight = it)) },
                    )
                    SettingsSliderRow(
                        label = "表面膜层（深色）",
                        hint = "深色模式下液态玻璃表面的通透着色浓度",
                        valueText = "${(glass.liquidSurfaceAlphaDark * 100).roundToInt()}%",
                        value = glass.liquidSurfaceAlphaDark,
                        range = 0.02f..0.60f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidSurfaceAlphaDark = it)) },
                    )
                    SettingsSliderRow(
                        label = "镜面高光",
                        hint = "玻璃轮廓上的斜向光学高光强度",
                        valueText = formatDec(glass.liquidHighlightStrength),
                        value = glass.liquidHighlightStrength,
                        range = 0f..1.0f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidHighlightStrength = it)) },
                    )
                    SettingsSliderRow(
                        label = "阴影强度",
                        hint = "液态浮岛卡片的环境投影浓度",
                        valueText = formatDec(glass.liquidShadowStrength),
                        value = glass.liquidShadowStrength,
                        range = 0f..1.0f,
                        onValueChange = { store.setGlassSettings(glass.copy(liquidShadowStrength = it)) },
                    )
                    SettingsSwitchRow(
                        title = "色彩活力 (Vibrancy)",
                        summary = "提升透过液态玻璃的底层色彩饱和度与明亮度",
                        checked = glass.liquidVibrancy,
                        onCheckedChange = { store.setGlassSettings(glass.copy(liquidVibrancy = it)) },
                    )
                    SettingsSwitchRow(
                        title = "边缘色散 (Dispersion)",
                        summary = "在曲面边缘呈现红蓝折射色散光晕",
                        checked = glass.liquidDispersion,
                        onCheckedChange = { store.setGlassSettings(glass.copy(liquidDispersion = it)) },
                    )
                } else {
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
                }

                SettingsGroupDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("气泡背景", fontSize = 13.sp, color = liuli.onGlass)
                        Text("不透明为实心底色，透明时跟随当前材质的模糊与透明度", fontSize = 11.sp, color = liuli.onGlassSecondary)
                    }
                    SegmentedPillRow(
                        options = listOf(false to "不透明", true to "透明"),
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
                        text = "恢复当前材质默认",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                store.setGlassSettings(glass.resetActiveMaterialDefaults())
                                store.emitLocalToast("已恢复${glass.materialStyle.label}与遮罩默认值")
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
                                store.setDropletAnimationEnabled(true)
                                store.setGlobalChatWallpaper(ChatWallpaper())
                                store.setSenderNameColorMode(SenderNameColorMode.ANDROID_SEVEN_COLOR)
                                store.setMarkdownEnabled(true)
                                store.setComposerMarkdownEnabled(true)
                                store.emitLocalToast("已恢复全部外观设置")
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            SettingsSectionGroup("动效风格") {
                SettingsSwitchRow(
                    title = "水滴动画效果",
                    summary = "开启后浮窗、面板与菜单采用水滴凝结与液桥吸附形变；关闭后切换为传统缩放淡入动效",
                    icon = MiuixIcons.Theme,
                    checked = prefs.dropletAnimationEnabled,
                    onCheckedChange = { enabled -> store.setDropletAnimationEnabled(enabled) },
                )
            }
        }

        1 -> {
            // ── 壁纸页 ──
            if (mismatch) {
                SettingsSectionGroup("壁纸亮度与主题冲突") {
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

            SettingsSectionGroup("壁纸选择与填充") {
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
                SettingsGroupDivider()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChatWallpaperPresets.all.forEach { preset ->
                        val active = prefs.globalChatWallpaper.presetId == preset.id
                        ChoiceChip(preset.name, active) { store.setGlobalChatWallpaper(preset.wallpaper) }
                    }
                }
                if (prefs.globalChatWallpaper.type == ChatWallpaperType.IMAGE) {
                    SettingsGroupDivider()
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

        2 -> {
            // ── 配色页 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(liuli.surfaceCard)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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

            SettingsSectionGroup("取色来源 (Material 3 TonalSpot)") {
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

            SettingsSectionGroup("配色角色分配") {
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

        else -> {
            // ── 显示与布局页 ──
            val isMacOs = remember { DesktopPlatform.isMacOs() }
            val isWindowsOs = remember { WindowsNativeTray.isWindowsOs() }
            SettingsSectionGroup("窗口标题栏模式") {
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
                                text = mode.displayLabel(isMacOs),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                            )
                            Text(
                                text = mode.displayHint(isMacOs),
                                fontSize = 11.sp,
                                color = if (selected) liuli.onSelectedContainer.copy(alpha = 0.8f) else liuli.onGlassSecondary,
                            )
                        }
                    }
                }
            }

            SettingsSectionGroup("四岛布局控制") {
                SettingsLabelRow("最左侧导航岛显示方式")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LeftNavMode.entries.forEach { m ->
                        ChoiceChip(m.label, prefs.leftNavMode == m) { store.setLeftNavMode(m) }
                    }
                }
                SettingsGroupDivider()
                SettingsSwitchRow(
                    title = "默认展开右侧群成员/信息栏 (${DesktopPlatform.shortcutLabel("\\")})",
                    summary = "可拖拽分隔条自由调整列表与侧栏宽度",
                    checked = prefs.rightSidePanelExpanded,
                    onCheckedChange = store::setRightSidePanelExpanded,
                )
            }

            SettingsSectionGroup("界面缩放与系统字体", hint = "松手后生效") {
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
                val modPrefix = DesktopPlatform.primaryModifierLabel()
                SettingsSliderRow(
                    label = "全局界面缩放 (快捷键 $modPrefix+ / - / 0)",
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

                SettingsGroupDivider()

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
                        placeholder = if (systemFonts.isNotEmpty()) {
                            "搜索系统已安装字体（共 ${systemFonts.size} 款）"
                        } else {
                            "搜索系统已安装字体"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val filtered = remember(systemFonts, fontQuery) {
                        val q = fontQuery.trim().lowercase(Locale.ROOT)
                        val defaultEntry = if (q.isEmpty() || "系统默认".contains(q)) listOf("") else emptyList()
                        val matched = systemFonts
                            .filter { q.isEmpty() || it.lowercase(Locale.ROOT).contains(q) }
                            .sortedWith(String.CASE_INSENSITIVE_ORDER)
                        defaultEntry + matched
                    }
                    val fontListState = rememberLazyListState()
                    LaunchedEffect(fontQuery) {
                        fontListState.scrollToItem(0)
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            text = "未找到匹配的字体",
                            fontSize = 12.sp,
                            color = liuli.onGlassSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                        ) {
                            LazyColumn(
                                state = fontListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(
                                    items = filtered,
                                    key = { it.ifEmpty { "__system_default__" } },
                                ) { family ->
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
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            DesktopVerticalScrollbarOverlay(listState = fontListState, compact = true)
                        }
                    }
                }
            }

            if (isWindowsOs) {
                val resolvedRenderConfig = WindowsSkikoRenderGuard.lastResolvedConfig
                val needsRestart = resolvedRenderConfig != null &&
                    resolvedRenderConfig.requestedBackend != prefs.windowsRenderBackend
                val sectionHint = if (resolvedRenderConfig != null) {
                    "当前：${resolvedRenderConfig.effectiveBackendLabel}"
                } else {
                    "重启后生效"
                }
                SettingsSectionGroup("图形渲染引擎", hint = sectionHint) {
                    if (resolvedRenderConfig != null && resolvedRenderConfig.reason.isNotEmpty()) {
                        Text(
                            text = "${resolvedRenderConfig.reason}，修改需重启生效",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WindowsRenderBackend.entries.forEach { backend ->
                            val selected = prefs.windowsRenderBackend == backend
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
                                    .clickable { store.setWindowsRenderBackend(backend) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = backend.label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) liuli.onSelectedContainer else liuli.onGlass,
                                )
                                Text(
                                    text = backend.hint,
                                    fontSize = 11.sp,
                                    color = if (selected) liuli.onSelectedContainer.copy(alpha = 0.8f) else liuli.onGlassSecondary,
                                )
                            }
                        }
                    }
                    if (needsRestart) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "重启应用后生效",
                                fontSize = 12.sp,
                                color = liuli.brand,
                            )
                            SettingsActionBtn("立即重启") {
                                onRestartApplication()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationSettingsTab(store: AppStore) {
    val prefs = store.prefsState
    val liuli = LocalLiuliPalette.current
    val effectiveMode = store.effectiveNotificationMode

    SettingsSectionGroup("通知开关与提醒规则") {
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
            SettingsGroupDivider()
        }
        SettingsSwitchRow(
            title = "启用新消息桌面通知",
            summary = "通过${DesktopPlatform.notificationBackendSummary()}与提示音提醒",
            icon = MiuixIcons.Messages,
            checked = prefs.notificationsEnabled,
            onCheckedChange = store::setNotificationsEnabled,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "窗口聚焦时也提醒非当前会话消息",
            summary = "当前正在查看的会话永远不重复弹出桌面通知",
            icon = MiuixIcons.Messages,
            checked = prefs.notifyWhenAppForegroundOtherRoom,
            onCheckedChange = store::setNotifyWhenAppForegroundOtherRoom,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "好友与入群申请提醒",
            summary = "收到系统验证请求时发出桌面通知",
            icon = MiuixIcons.Info,
            checked = prefs.notifySystemRequests,
            onCheckedChange = store::setNotifySystemRequests,
        )
        if (effectiveMode == NotificationMode.PRIORITY) {
            SettingsGroupDivider()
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
            SettingsGroupDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("同步 QQ 通知设置", fontSize = 13.sp, color = liuli.onGlass)
                    Text(
                        text = if (store.isSyncingNotificationSettings) {
                            "正在从 QQ 拉取群聊与私聊消息提醒设置…"
                        } else {
                            "从 QQ 拉取群聊与私聊的消息提醒、免打扰、群助手与屏蔽设置（新会话将自动同步）"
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
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "屏蔽 @全体成员 强提醒",
            summary = "仍然接收群消息，但不因 @全体成员 触发强制通知",
            icon = MiuixIcons.Tune,
            checked = prefs.disableAtAll,
            onCheckedChange = store::setDisableAtAll,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "统计免打扰会话的未读",
            summary = "关闭后，未读筛选、新消息提示条与未读角标仅统计当前开启通知的会话",
            icon = MiuixIcons.Messages,
            checked = prefs.includeMutedInUnread,
            onCheckedChange = store::setIncludeMutedInUnread,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "显示同步消息提示 Toast",
            summary = "拉取云端消息完成时显示简短悬浮提示",
            icon = MiuixIcons.Info,
            checked = prefs.showFetchMessageToast,
            onCheckedChange = store::setShowFetchMessageToast,
        )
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

    SettingsSectionGroup("后台与系统托盘") {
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
        if (DesktopPlatform.isMacOs()) {
            SettingsGroupDivider()
            var macLoginItemRefreshTick by remember { mutableIntStateOf(0) }
            val loginItemState = remember(prefs.autoStartOnBoot, macLoginItemRefreshTick) {
                MacOsLoginItemManager.currentStatus()
            }
            val effectiveAutoStart = when (loginItemState) {
                MacOsLoginItemState.ENABLED -> true
                MacOsLoginItemState.NOT_REGISTERED -> false
                else -> prefs.autoStartOnBoot
            }
            val loginSummary = when {
                !MacOsLoginItemManager.isSupported() -> "打包为 Hikaria.app 后支持通过 macOS 登录项开机自启"
                loginItemState == MacOsLoginItemState.REQUIRES_APPROVAL -> "需要在系统设置 → 通用 → 登录项中允许 Hikaria"
                else -> "登录 macOS 时自动在后台启动 Hikaria 琉光"
            }
            SettingsSwitchRow(
                title = "开机自动启动（登录项）",
                summary = loginSummary,
                icon = MiuixIcons.Info,
                checked = effectiveAutoStart,
                onCheckedChange = { enabled ->
                    store.setAutoStartOnBoot(enabled)
                    macLoginItemRefreshTick += 1
                },
            )
        } else if (DesktopPlatform.isWindowsOs()) {
            SettingsGroupDivider()
            var winAutoStartRefreshTick by remember { mutableIntStateOf(0) }
            val winAutoStartState = remember(prefs.autoStartOnBoot, winAutoStartRefreshTick) {
                WindowsAutoStartManager.currentStatus()
            }
            val effectiveAutoStart = when (winAutoStartState) {
                WindowsAutoStartState.ENABLED -> true
                WindowsAutoStartState.NOT_REGISTERED,
                WindowsAutoStartState.DISABLED_BY_SYSTEM,
                -> false
                WindowsAutoStartState.UNAVAILABLE -> prefs.autoStartOnBoot
            }
            val winAutoStartSummary = when {
                !WindowsAutoStartManager.isSupported() ->
                    "打包安装为 Hikaria.exe 后支持通过 Windows 启动项开机自启"
                winAutoStartState == WindowsAutoStartState.DISABLED_BY_SYSTEM ->
                    "已在 Windows 任务管理器或系统设置「启动应用」中禁用，打开此开关可重新启用"
                else -> "登录 Windows 时自动启动 Hikaria 琉光"
            }
            SettingsSwitchRow(
                title = "开机自动启动",
                summary = winAutoStartSummary,
                icon = MiuixIcons.Info,
                checked = effectiveAutoStart,
                onCheckedChange = { enabled ->
                    store.setAutoStartOnBoot(enabled)
                    winAutoStartRefreshTick += 1
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeatureSettingsTab(
    store: AppStore,
) {
    val prefs = store.prefsState
    val liuli = LocalLiuliPalette.current

    SettingsSectionGroup("消息增强") {
        SettingsSwitchRow(
            title = "消息防撤回",
            summary = "收到撤回通知时保留本地已收到的原始消息内容与虚线标注",
            icon = MiuixIcons.Undo,
            checked = prefs.antiRecallEnabled,
            onCheckedChange = store::setAntiRecallEnabled,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "过滤群名特殊表情",
            summary = "列表及部分卡片中弱化或移除冗长的群名称 QQ 表情占位符",
            icon = MiuixIcons.Tune,
            checked = prefs.removeGroupEmotes,
            onCheckedChange = store::setRemoveGroupEmotes,
        )
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "自定义消息外显",
            summary = "开启后，发送的图片与表情将以自定义文案作为对方会话列表与通知外显（留空则使用默认）",
            icon = MiuixIcons.Messages,
            checked = prefs.customMessageSummaryEnabled,
            onCheckedChange = store::setCustomMessageSummaryEnabled,
        )
        if (prefs.customMessageSummaryEnabled) {
            SettingsGroupDivider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = "外显文案", fontSize = 13.sp, color = liuli.onGlass)
                    if (prefs.customMessageSummary.isNotEmpty()) {
                        Text(
                            text = "清空",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.brand,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { store.setCustomMessageSummary("") }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "图片与表情共用，留空则沿用 QQ 默认外显（[图片] / [动画表情]）",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
                DesktopCompactTextField(
                    value = prefs.customMessageSummary,
                    onValueChange = {
                        store.setCustomMessageSummary(
                            it.take(BridgeJsonMapper.MAX_CUSTOM_MESSAGE_SUMMARY_LENGTH),
                        )
                    },
                    placeholder = "例如：[图片] 或 自定义外显",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SettingsGroupDivider()
        SettingsSwitchRow(
            title = "Quote",
            summary = "开启后可在消息弹出菜单与多选底栏中生成透明背景的 Quote 图片",
            icon = QuoteIcon,
            checked = prefs.quoteEnabled,
            onCheckedChange = store::setQuoteEnabled,
        )
    }

    SettingsSectionGroup(
        title = "会话管理",
        hint = if (store.ignoredChats.isNotEmpty()) "${store.ignoredChats.size} 个已忽略" else null,
    ) {
        if (store.ignoredChats.isEmpty()) {
            Text(
                text = "当前没有已忽略的好友或群聊会话",
                fontSize = 12.sp,
                color = liuli.onGlassSecondary,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                store.ignoredChats.forEachIndexed { idx, ignored ->
                    if (idx > 0) SettingsGroupDivider()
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
private fun AiSettingsTab(
    store: AppStore,
    onOpenAiAssistant: () -> Unit = {},
) {
    val liuli = LocalLiuliPalette.current
    val assistantProfile = store.aiAssistantProfile
    val bridgeSyncHint = if (store.isBridgeConnected && store.supportsBridgeAiAssistantSync) {
        "已通过 Bifröst 与所有设备实时同步"
    } else {
        "连接支持同步的 Bifröst 后自动跨端同步"
    }

    SettingsSectionGroup(
        title = "内置 AI 助手",
        hint = if (assistantProfile.enabled) assistantProfile.name else "已关闭",
    ) {
        SettingsSwitchRow(
            title = "启用内置 AI 助手（${assistantProfile.name}）",
            summary = "全局开关 · 关闭后隐藏左侧快捷入口与助手会话并暂停定时简报（$bridgeSyncHint）",
            icon = MiuixIcons.Info,
            checked = assistantProfile.enabled,
            onCheckedChange = { enabled ->
                store.setAiAssistantEnabled(enabled)
            },
        )
        if (assistantProfile.enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "可随时从左侧导航栏的 ✦ 按钮或会话列表直达 AI 助手",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                SettingsActionBtn("打开 AI 助手") {
                    onOpenAiAssistant()
                }
            }
            SettingsGroupDivider()
            SettingsLabelRow("消息显示模式")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiAssistantDisplayStyle.entries.forEach { style ->
                    ChoiceChip(style.label, assistantProfile.displayStyle == style) {
                        store.setAiAssistantDisplayStyle(style)
                    }
                }
            }
            Text(
                text = if (assistantProfile.displayStyle == AiAssistantDisplayStyle.FULLSCREEN) {
                    "全屏显示：无边框通栏 Markdown 排版，适合长文、表格与代码阅读（跨端同步）"
                } else {
                    "气泡模式：宽幅扩展聊天气泡并保留右侧头像边界（跨端同步）"
                },
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            SettingsGroupDivider()
            SettingsLabelRow("生成中发送消息")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiFollowUpMode.entries.forEach { mode ->
                    ChoiceChip(mode.label, assistantProfile.followUpMode == mode) {
                        store.setAiAssistantFollowUpMode(mode)
                    }
                }
            }
            Text(
                text = if (assistantProfile.followUpMode == AiFollowUpMode.QUEUE) {
                    "当前回复或工具完成后按序发送，不打断进行中的任务"
                } else {
                    "工具执行中自动注入引导；输出正文时立即插话改向"
                },
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }

    AiConfigSettingsSection(store = store)

    AiWebSearchSettingsSection(store = store)

    if (assistantProfile.enabled) {
        SettingsSectionGroup(
            title = "助手工具权限",
            hint = "跨端同步",
        ) {
            SettingsSwitchRow(
                title = "查看会话列表",
                summary = "允许 AI 助手检索你的好友与群聊名称以定位目标会话",
                icon = MiuixIcons.Messages,
                checked = assistantProfile.allowListChatsTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowListChatsTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "读取聊天记录原文",
                summary = "允许 AI 助手在回答问题时读取指定会话的近期消息上下文",
                icon = MiuixIcons.File,
                checked = assistantProfile.allowReadMessagesTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowReadMessagesTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "调用消息总结引擎",
                summary = "允许 AI 助手直接总结指定群聊/私聊或生成定时早晚报",
                icon = MiuixIcons.Tune,
                checked = assistantProfile.allowSummarizeTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowSummarizeTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "调用 AI 模糊检索",
                summary = "允许 AI 助手跨会话检索历史聊天记录并返回消息跳转链接",
                icon = MiuixIcons.Info,
                checked = assistantProfile.allowSearchHistoryTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowSearchHistoryTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "工作区文件读写",
                summary = "允许 AI 助手在隔离云端沙箱工作区内读取、整理、修改与打包文件",
                icon = MiuixIcons.CloudFill,
                checked = assistantProfile.allowWorkspaceFilesTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowWorkspaceFilesTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "工作区终端执行（Bash）",
                summary = "允许 AI 助手在隔离工作区内使用专属 Bash 终端执行或组合执行命令（如 python3 / node / jq / ffmpeg）",
                icon = MiuixIcons.Tune,
                checked = assistantProfile.allowWorkspaceShellTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowWorkspaceShellTool = checked) }
                },
            )
            SettingsGroupDivider()
            SettingsSwitchRow(
                title = "联网搜索与网页抓取",
                summary = "允许 AI 助手调用已配置的联网搜索接口（v1/tools/search、v1/tools/fetch 等）检索实时信息",
                icon = MiuixIcons.CloudFill,
                checked = assistantProfile.allowWebSearchTool,
                onCheckedChange = { checked ->
                    store.updateAiAssistantProfile { it.copy(allowWebSearchTool = checked) }
                },
            )
            Text(
                text = "更多个性化设置（头像、人设提示词、定时早晚报与隐私排除会话）可在 AI 助手窗口右侧面板中配置。",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiWebSearchSettingsSection(
    store: AppStore,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val savedAiConfig = store.prefsState.aiConfig.sanitized()
    val savedProviders = savedAiConfig.effectiveProviders
    val savedWs = savedAiConfig.webSearch
    val activeChatProviderId = savedAiConfig.resolveProfile(AiModelSlot.CHAT)?.providerId.orEmpty()

    var format by remember(savedWs) { mutableStateOf(savedWs.format) }
    var providerId by remember(savedWs) { mutableStateOf(savedWs.providerId) }
    var useCustomUrl by remember(savedWs) {
        mutableStateOf(savedWs.format != AiWebSearchFormat.TOOLS_SEARCH || savedWs.searchEndpointUrl.isNotBlank())
    }
    var searchEndpointUrl by remember(savedWs) { mutableStateOf(savedWs.searchEndpointUrl) }
    var fetchEndpointUrl by remember(savedWs) { mutableStateOf(savedWs.fetchEndpointUrl) }
    var apiKey by remember(savedWs) { mutableStateOf(savedWs.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<AiWebSearchTestResult?>(null) }

    val draft = remember(
        savedWs.enabled,
        format,
        providerId,
        useCustomUrl,
        searchEndpointUrl,
        fetchEndpointUrl,
        apiKey,
    ) {
        AiWebSearchConfig(
            enabled = savedWs.enabled,
            format = format,
            providerId = if (format == AiWebSearchFormat.TOOLS_SEARCH && !useCustomUrl) providerId else "",
            searchEndpointUrl = if (format == AiWebSearchFormat.TOOLS_SEARCH && !useCustomUrl) "" else searchEndpointUrl.trim(),
            fetchEndpointUrl = fetchEndpointUrl.trim(),
            apiKey = apiKey.trim(),
        ).sanitized()
    }
    val isDirty = draft.format != savedWs.format ||
        draft.providerId != savedWs.providerId ||
        draft.searchEndpointUrl != savedWs.searchEndpointUrl ||
        draft.fetchEndpointUrl != savedWs.fetchEndpointUrl ||
        draft.apiKey != savedWs.apiKey
    val resolvedSearchUrl = remember(draft, savedProviders, activeChatProviderId) {
        draft.resolvePreviewSearchUrl(savedProviders, activeChatProviderId)
    }
    val resolvedFetchUrl = remember(draft, savedProviders, activeChatProviderId) {
        draft.resolvePreviewFetchUrl(savedProviders, activeChatProviderId)
    }

    val hintText = when {
        !savedWs.enabled -> "未启用"
        resolvedSearchUrl != null -> "${savedWs.format.label} · 已就绪"
        else -> "待配置地址"
    }

    SettingsSectionGroup(title = "联网搜索技能", hint = hintText) {
        SettingsSwitchRow(
            title = "启用联网搜索与网页抓取",
            summary = "为所有已接入模型提供实时搜索与网页阅读能力，返回条数与是否读正文由 AI 按需自动决定（跨端同步 Bifröst）",
            icon = MiuixIcons.CloudFill,
            checked = savedWs.enabled,
            onCheckedChange = { checked ->
                val next = draft.copy(enabled = checked)
                store.setAiConfig(savedAiConfig.copy(webSearch = next).sanitized())
            },
        )
        if (savedWs.enabled) {
            SettingsGroupDivider()
            SettingsLabelRow("搜索接口协议")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiWebSearchFormat.entries.forEach { item ->
                    ChoiceChip(item.label, format == item) {
                        format = item
                        if (item != AiWebSearchFormat.TOOLS_SEARCH) {
                            useCustomUrl = true
                        }
                        testResult = null
                    }
                }
            }

            if (format == AiWebSearchFormat.TOOLS_SEARCH) {
                SettingsLabelRow("服务来源（支持直接复用上方提供商）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ChoiceChip("跟随主力提供商", !useCustomUrl && providerId.isEmpty()) {
                        useCustomUrl = false
                        providerId = ""
                        testResult = null
                    }
                    savedProviders.forEach { prov ->
                        ChoiceChip("复用 ${prov.displayName}", !useCustomUrl && providerId == prov.id) {
                            useCustomUrl = false
                            providerId = prov.id
                            testResult = null
                        }
                    }
                    ChoiceChip("自定义地址", useCustomUrl) {
                        useCustomUrl = true
                        testResult = null
                    }
                }
            }

            if (useCustomUrl || format != AiWebSearchFormat.TOOLS_SEARCH) {
                SettingsLabelRow("搜索接口地址")
                DesktopCompactTextField(
                    value = searchEndpointUrl,
                    onValueChange = {
                        searchEndpointUrl = it
                        testResult = null
                    },
                    placeholder = format.urlPlaceholder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (resolvedSearchUrl != null) {
                Text(
                    text = buildString {
                        append("搜索端点：$resolvedSearchUrl")
                        if (!resolvedFetchUrl.isNullOrBlank()) {
                            append("\n网页抓取：$resolvedFetchUrl")
                        }
                    },
                    fontSize = 10.5.sp,
                    color = liuli.onGlassSecondary,
                )
            }

            if (useCustomUrl || format != AiWebSearchFormat.TOOLS_SEARCH || apiKey.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (format == AiWebSearchFormat.TOOLS_SEARCH && !useCustomUrl) {
                            "独立 API Key（可选，留空沿用所选提供商密钥）"
                        } else {
                            "搜索接口 API Key（可选）"
                        },
                        fontSize = 11.5.sp,
                        color = liuli.onGlassSecondary,
                    )
                    Text(
                        text = if (showKey) "隐藏" else "显示",
                        fontSize = 11.sp,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showKey = !showKey }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                DesktopCompactTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        testResult = null
                    },
                    placeholder = "填写搜索接口密钥（如 sk-... / tvly-...）",
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsActionBtn(
                    text = if (testing) "测试中…" else "测试搜索",
                    enabled = !testing && resolvedSearchUrl != null,
                ) {
                    testing = true
                    testResult = null
                    scope.launch {
                        val res = store.testAiWebSearch(draft)
                        testing = false
                        testResult = res
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                SettingsActionBtn(
                    text = if (isDirty) "保存搜索配置" else "已保存",
                    primary = isDirty,
                    enabled = isDirty,
                ) {
                    store.setAiConfig(savedAiConfig.copy(webSearch = draft).sanitized())
                    store.emitLocalToast("已保存联网搜索配置")
                }
            }

            testResult?.let { res ->
                Text(
                    text = buildString {
                        append(res.message)
                        if (res.ok && res.topTitle.isNotBlank()) {
                            append(" · 首条：${res.topTitle.take(40)}")
                        }
                    },
                    fontSize = 11.sp,
                    color = if (res.ok) Color(0xFF16A34A) else Color(0xFFE53935),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiConfigSettingsSection(
    store: AppStore,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val savedAiConfig = store.prefsState.aiConfig.sanitized()
    val savedProviders = savedAiConfig.effectiveProviders
    val savedProfiles = savedAiConfig.effectiveProfiles

    var selectedProviderId by remember {
        mutableStateOf(
            savedAiConfig.resolveProfile(AiModelSlot.CHAT)?.providerId
                ?.takeIf { pid -> savedProviders.any { it.id == pid } }
                ?: savedProviders.firstOrNull()?.id.orEmpty(),
        )
    }
    var creatingProvider by remember { mutableStateOf(savedProviders.isEmpty()) }

    val activeSavedProvider = remember(savedProviders, selectedProviderId, creatingProvider) {
        if (creatingProvider) null else savedProviders.firstOrNull { it.id == selectedProviderId }
    }

    var providerName by remember(activeSavedProvider, creatingProvider) {
        mutableStateOf(activeSavedProvider?.name.orEmpty())
    }
    var apiFormat by remember(activeSavedProvider, creatingProvider) {
        mutableStateOf(activeSavedProvider?.apiFormat ?: AiApiFormat.OPENAI_COMPATIBLE)
    }
    var baseUrl by remember(activeSavedProvider, creatingProvider) {
        mutableStateOf(activeSavedProvider?.baseUrl.orEmpty())
    }
    var apiKey by remember(activeSavedProvider, creatingProvider) {
        mutableStateOf(activeSavedProvider?.apiKey.orEmpty())
    }
    var showApiKey by remember { mutableStateOf(false) }
    var providerValidationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(savedProviders) {
        if (savedProviders.isEmpty()) {
            creatingProvider = true
            selectedProviderId = ""
        } else if (creatingProvider && providerName.isBlank() && baseUrl.isBlank() && apiKey.isBlank()) {
            creatingProvider = false
            val primaryPid = savedAiConfig.resolveProfile(AiModelSlot.CHAT)?.providerId
            selectedProviderId = primaryPid?.takeIf { pid -> savedProviders.any { it.id == pid } }
                ?: savedProviders.first().id
        } else if (!creatingProvider && savedProviders.none { it.id == selectedProviderId }) {
            selectedProviderId = savedProviders.first().id
        }
    }

    // 旗下模型添加与编辑状态
    var newModelId by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf("") }
    var newModelAlias by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf("") }
    var modelValidationError by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf<String?>(null) }
    var editingModelProfileId by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf<String?>(null) }
    var editingModelName by remember { mutableStateOf("") }
    var editingModelAlias by remember { mutableStateOf("") }

    // 获取模型列表 & 模型连通性测试状态
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchModelsError by remember { mutableStateOf<String?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
    var modelFilterQuery by remember { mutableStateOf("") }
    var testingProfileId by remember { mutableStateOf<String?>(null) }
    var testResultByProfileId by remember { mutableStateOf<Map<String, AiConnectionTestResult>>(emptyMap()) }

    val draftProvider = remember(activeSavedProvider?.id, creatingProvider, providerName, apiFormat, baseUrl, apiKey) {
        AiProviderConfig(
            id = if (creatingProvider || activeSavedProvider == null) "" else activeSavedProvider.id,
            name = providerName.trim(),
            apiFormat = apiFormat,
            baseUrl = baseUrl.trim().trimEnd('/'),
            apiKey = apiKey.trim(),
        )
    }
    val providerIsDirty = creatingProvider ||
        activeSavedProvider == null ||
        draftProvider.apiFormat != activeSavedProvider.apiFormat ||
        draftProvider.baseUrl != activeSavedProvider.baseUrl ||
        draftProvider.apiKey != activeSavedProvider.apiKey ||
        draftProvider.displayName != activeSavedProvider.displayName

    val resolvedEndpoint = remember(apiFormat, baseUrl) {
        AiEndpointPolicy.resolveChatEndpoint(
            format = apiFormat,
            rawBaseUrl = baseUrl,
            model = "",
            allowPlaceholderModel = true,
        )
    }

    val providerModels = remember(savedProfiles, activeSavedProvider?.id, creatingProvider) {
        if (creatingProvider || activeSavedProvider == null) {
            emptyList()
        } else {
            savedProfiles.filter { it.providerId == activeSavedProvider.id }
        }
    }

    fun persistCurrentProvider(onSaved: (AiConfig, AiProviderConfig) -> Unit = { _, _ -> }): Pair<AiConfig, AiProviderConfig>? {
        if (draftProvider.baseUrl.isEmpty() || AiEndpointPolicy.normalizeBaseUrl(draftProvider.baseUrl) == null) {
            providerValidationError = "请填写有效的 API 地址"
            return null
        }
        providerValidationError = null
        val targetId = if (creatingProvider || activeSavedProvider == null) {
            "provider_${System.currentTimeMillis()}"
        } else {
            activeSavedProvider.id
        }
        val cleanProvider = draftProvider.copy(
            id = targetId,
            name = providerName.trim().ifEmpty { inferAiProviderLabel(draftProvider.baseUrl, draftProvider.apiFormat) },
        ).sanitized(fallbackId = targetId)
        val nextProviders = if (creatingProvider || activeSavedProvider == null) {
            savedProviders + cleanProvider
        } else {
            savedProviders.map { if (it.id == targetId) cleanProvider else it }
        }
        val nextConfig = savedAiConfig.copy(providers = nextProviders).sanitized()
        creatingProvider = false
        selectedProviderId = cleanProvider.id
        onSaved(nextConfig, cleanProvider)
        return nextConfig to cleanProvider
    }

    fun addModelToCurrentProvider(rawModelId: String, rawAlias: String = "") {
        val cleanModel = rawModelId.trim()
        if (cleanModel.isEmpty()) {
            modelValidationError = "请填写模型名称"
            return
        }
        modelValidationError = null
        val (baseConfig, provider) = if (!creatingProvider && activeSavedProvider != null && !providerIsDirty) {
            savedAiConfig to activeSavedProvider
        } else {
            persistCurrentProvider() ?: return
        }
        val existing = baseConfig.profiles.firstOrNull {
            it.providerId == provider.id && it.effectiveModel.equals(cleanModel, ignoreCase = true)
        }
        if (existing != null) {
            modelValidationError = "模型「$cleanModel」已在该提供商下存在"
            return
        }
        val newProfileId = "model_${System.currentTimeMillis()}_${(Math.random() * 1000).toInt()}"
        val newProfile = AiModelProfile(
            id = newProfileId,
            name = rawAlias.trim().ifEmpty { cleanModel },
            providerId = provider.id,
            model = cleanModel,
            config = provider.toModelConfig(cleanModel),
        )
        val nextConfig = baseConfig.copy(profiles = baseConfig.profiles + newProfile).sanitized()
        store.setAiConfig(nextConfig)
        newModelId = ""
        newModelAlias = ""
        store.emitLocalToast("已添加模型「${newProfile.displayName}」")
    }

    fun toggleFetchedModel(itemModel: String) {
        val cleanModel = itemModel.trim()
        if (cleanModel.isEmpty()) return
        val existing = if (!creatingProvider && activeSavedProvider != null) {
            savedProfiles.firstOrNull {
                it.providerId == activeSavedProvider.id && it.effectiveModel.equals(cleanModel, ignoreCase = true)
            }
        } else {
            null
        }
        if (existing != null) {
            val nextProfiles = savedProfiles.filterNot { it.id == existing.id }
            val nextConfig = savedAiConfig.copy(profiles = nextProfiles).sanitized()
            store.setAiConfig(nextConfig)
            store.emitLocalToast("已移除模型「${existing.displayName}」")
            return
        }
        val (baseConfig, provider) = if (!creatingProvider && activeSavedProvider != null && !providerIsDirty) {
            savedAiConfig to activeSavedProvider
        } else {
            persistCurrentProvider() ?: return
        }
        val newProfileId = "model_${System.currentTimeMillis()}_${(Math.random() * 1000).toInt()}"
        val newProfile = AiModelProfile(
            id = newProfileId,
            name = cleanModel,
            providerId = provider.id,
            model = cleanModel,
            config = provider.toModelConfig(cleanModel),
        )
        val nextConfig = baseConfig.copy(profiles = baseConfig.profiles + newProfile).sanitized()
        store.setAiConfig(nextConfig)
    }

    val configuredCount = savedProfiles.count { it.isConfigured }
    val sectionHint = when {
        configuredCount > 1 -> "${savedProviders.size} 个提供商 · $configuredCount 个模型"
        savedAiConfig.isConfigured -> savedAiConfig.resolveProfile(AiModelSlot.CHAT)?.displayName ?: "已配置"
        savedProviders.isNotEmpty() -> "${savedProviders.size} 个提供商 · 待添加模型"
        else -> "未配置"
    }

    SettingsSectionGroup(title = "AI 服务商与模型配置", hint = sectionHint) {
        Text(
            text = if (store.supportsBridgeAiRuntime) {
                "纯自有接口（BYOK）。提供商与模型分离管理，同一接口只需填写一次地址与 API Key 即可复用多个模型；当前由 Bifröst 服务端 24×7 运行并跨端共享。"
            } else {
                "纯自有接口（BYOK），API Key 仅保存在本机。先添加服务提供商，再在其下按需添加多个模型并分配到不同场景槽位。"
            },
            fontSize = 11.sp,
            color = liuli.onGlassSecondary,
        )

        // 1. 服务提供商选择栏
        SettingsLabelRow("1. 服务提供商（API 地址与密钥）")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            savedProviders.forEach { provider ->
                val count = savedProfiles.count { it.providerId == provider.id }
                val label = if (count > 0) "${provider.displayName} ($count)" else provider.displayName
                ChoiceChip(label, !creatingProvider && selectedProviderId == provider.id) {
                    creatingProvider = false
                    selectedProviderId = provider.id
                    providerValidationError = null
                    modelValidationError = null
                    fetchModelsError = null
                    fetchedModels = emptyList()
                    modelFilterQuery = ""
                    editingModelProfileId = null
                    showModelPicker = false
                }
            }
            ChoiceChip("+ 新增提供商", creatingProvider) {
                creatingProvider = true
                providerName = ""
                apiFormat = AiApiFormat.OPENAI_COMPATIBLE
                baseUrl = ""
                apiKey = ""
                providerValidationError = null
                modelValidationError = null
                fetchModelsError = null
                fetchedModels = emptyList()
                modelFilterQuery = ""
                editingModelProfileId = null
                showModelPicker = false
            }
        }

        // 提供商编辑卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SettingsLabelRow("提供商名称（可选）")
                DesktopCompactTextField(
                    value = providerName,
                    onValueChange = {
                        providerName = it
                        providerValidationError = null
                    },
                    placeholder = "例如 OpenAI / DeepSeek / 中转站 A / 本地 Ollama（留空自动按域名命名）",
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SettingsLabelRow("接口格式")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiApiFormat.entries.forEach { fmt ->
                    ChoiceChip(fmt.label, apiFormat == fmt) {
                        apiFormat = fmt
                        providerValidationError = null
                        fetchModelsError = null
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SettingsLabelRow("API 地址")
                DesktopCompactTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        providerValidationError = null
                    },
                    placeholder = apiFormat.urlPlaceholder,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (baseUrl.isNotBlank()) {
                    val isValidUrl = resolvedEndpoint != null
                    Text(
                        text = if (isValidUrl) "请求地址：$resolvedEndpoint" else "API 地址格式无效，请检查协议与域名",
                        fontSize = 11.sp,
                        color = if (isValidUrl) liuli.onGlassSecondary else Color(0xFFE53935),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SettingsLabelRow("API Key")
                    Text(
                        text = if (showApiKey) "隐藏" else "显示",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showApiKey = !showApiKey }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                DesktopCompactTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        providerValidationError = null
                    },
                    placeholder = "填写 API Key（本地 Ollama 等免鉴权接口可留空）",
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            providerValidationError?.let { err ->
                Text(text = err, fontSize = 11.5.sp, color = Color(0xFFE53935))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!creatingProvider && activeSavedProvider != null) {
                    SettingsActionBtn(if (savedProviders.size > 1) "删除提供商" else "清空全部") {
                        val removedCount = savedProfiles.count { it.providerId == activeSavedProvider.id }
                        val remainingProviders = savedProviders.filterNot { it.id == activeSavedProvider.id }
                        val remainingProfiles = savedProfiles.filterNot { it.providerId == activeSavedProvider.id }
                        val nextConfig = if (remainingProviders.isEmpty()) {
                            AiConfig()
                        } else {
                            savedAiConfig.copy(
                                providers = remainingProviders,
                                profiles = remainingProfiles,
                            ).sanitized()
                        }
                        store.setAiConfig(nextConfig)
                        selectedProviderId = nextConfig.providers.firstOrNull()?.id.orEmpty()
                        creatingProvider = nextConfig.providers.isEmpty()
                        providerValidationError = null
                        modelValidationError = null
                        fetchModelsError = null
                        showModelPicker = false
                        val msg = when {
                            remainingProviders.isEmpty() -> "已清空 AI 配置"
                            removedCount > 0 -> "已删除提供商「${activeSavedProvider.displayName}」及其 $removedCount 个模型"
                            else -> "已删除提供商「${activeSavedProvider.displayName}」"
                        }
                        store.emitLocalToast(msg)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                SettingsActionBtn(
                    text = if (creatingProvider) "添加提供商" else if (providerIsDirty) "保存提供商" else "已保存",
                    primary = true,
                    enabled = providerIsDirty && draftProvider.isConfigured,
                ) {
                    persistCurrentProvider { nextConfig, savedProvider ->
                        store.setAiConfig(nextConfig)
                        val count = nextConfig.profiles.count { it.providerId == savedProvider.id }
                        val hint = if (count > 0) "（已同步更新旗下 $count 个模型）" else ""
                        store.emitLocalToast("已保存提供商「${savedProvider.displayName}」$hint")
                    }
                }
            }
        }

        // 2. 当前提供商下的模型管理
        val currentProviderTitle = if (creatingProvider || activeSavedProvider == null) {
            draftProvider.displayName.ifBlank { "当前提供商" }
        } else {
            activeSavedProvider.displayName
        }
        SettingsLabelRow("2. 「$currentProviderTitle」下的模型")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(liuli.surfaceCardSubtle)
                .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (providerModels.isEmpty()) {
                Text(
                    text = "该提供商下暂无模型。可直接输入模型名称添加，或点击「获取模型列表」一键勾选多个模型。",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    providerModels.forEach { prof ->
                        val isEditingThis = editingModelProfileId == prof.id
                        val isTestingThis = testingProfileId == prof.id
                        val testRes = testResultByProfileId[prof.id]
                        val slotTags = buildList {
                            if (savedAiConfig.slots.chatProfileId == prof.id) add("主力")
                            if (savedAiConfig.slots.summaryProfileId == prof.id) add("总结")
                            if (savedAiConfig.slots.searchProfileId == prof.id) add("检索")
                            if (savedAiConfig.slots.briefingProfileId == prof.id) add("简报")
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(liuli.surfaceCard)
                                .border(1.dp, liuli.hairline, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isEditingThis) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DesktopCompactTextField(
                                        value = editingModelName,
                                        onValueChange = { editingModelName = it },
                                        placeholder = "模型 ID",
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    DesktopCompactTextField(
                                        value = editingModelAlias,
                                        onValueChange = { editingModelAlias = it },
                                        placeholder = "显示别名（可选）",
                                        modifier = Modifier.weight(1f),
                                    )
                                    SettingsActionBtn("保存", primary = true, enabled = editingModelName.isNotBlank()) {
                                        val cleanM = editingModelName.trim()
                                        val updated = prof.copy(
                                            name = editingModelAlias.trim().ifEmpty { cleanM },
                                            model = cleanM,
                                            config = prof.config.copy(model = cleanM),
                                        )
                                        val nextConfig = savedAiConfig.copy(
                                            profiles = savedProfiles.map { if (it.id == prof.id) updated else it },
                                        ).sanitized()
                                        store.setAiConfig(nextConfig)
                                        editingModelProfileId = null
                                        testResultByProfileId = testResultByProfileId - prof.id
                                    }
                                    SettingsActionBtn("取消") {
                                        editingModelProfileId = null
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = prof.displayName,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = liuli.onGlass,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            slotTags.forEach { tag ->
                                                Text(
                                                    text = tag,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = liuli.brand,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(liuli.selectedContainer)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        if (prof.displayName != prof.effectiveModel) {
                                            Text(
                                                text = prof.effectiveModel,
                                                fontSize = 10.5.sp,
                                                color = liuli.onGlassSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    SettingsActionBtn(
                                        text = if (isTestingThis) "测试中…" else "测试",
                                        enabled = !isTestingThis && prof.isConfigured,
                                    ) {
                                        testingProfileId = prof.id
                                        val effectiveModelCfg = if (draftProvider.isConfigured) {
                                            draftProvider.toModelConfig(prof.effectiveModel)
                                        } else {
                                            prof.config
                                        }
                                        scope.launch {
                                            val result = store.testAiModelConfig(effectiveModelCfg)
                                            testingProfileId = null
                                            testResultByProfileId = testResultByProfileId + (prof.id to result)
                                        }
                                    }
                                    SettingsActionBtn("编辑") {
                                        editingModelProfileId = prof.id
                                        editingModelName = prof.effectiveModel
                                        editingModelAlias = if (prof.name == prof.effectiveModel) "" else prof.name
                                    }
                                    SettingsActionBtn("删除") {
                                        val nextConfig = savedAiConfig.copy(
                                            profiles = savedProfiles.filterNot { it.id == prof.id },
                                        ).sanitized()
                                        store.setAiConfig(nextConfig)
                                        testResultByProfileId = testResultByProfileId - prof.id
                                        store.emitLocalToast("已删除模型「${prof.displayName}」")
                                    }
                                }
                            }
                            testRes?.let { res ->
                                Text(
                                    text = if (res.ok) {
                                        val previewSuffix = res.replyPreview.takeIf { it.isNotBlank() }?.let { " · 回复：$it" }.orEmpty()
                                        "${res.message}$previewSuffix"
                                    } else {
                                        res.message
                                    },
                                    fontSize = 11.sp,
                                    color = if (res.ok) Color(0xFF16A34A) else Color(0xFFE53935),
                                )
                            }
                        }
                    }
                }
            }

            // 快捷新增模型行（免重复填地址与 Key）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DesktopCompactTextField(
                    value = newModelId,
                    onValueChange = {
                        newModelId = it
                        modelValidationError = null
                    },
                    placeholder = apiFormat.modelPlaceholder,
                    modifier = Modifier.weight(1.3f),
                )
                DesktopCompactTextField(
                    value = newModelAlias,
                    onValueChange = { newModelAlias = it },
                    placeholder = "别名（可选）",
                    modifier = Modifier.weight(0.8f),
                )
                SettingsActionBtn(
                    text = "添加模型",
                    primary = true,
                    enabled = newModelId.isNotBlank() && draftProvider.isConfigured,
                ) {
                    addModelToCurrentProvider(newModelId, newModelAlias)
                }
                SettingsActionBtn(
                    text = if (isFetchingModels) "获取中…" else "获取模型",
                    enabled = !isFetchingModels && draftProvider.isConfigured,
                ) {
                    isFetchingModels = true
                    fetchModelsError = null
                    scope.launch {
                        val res = store.fetchAiModelList(draftProvider.toModelConfig())
                        isFetchingModels = false
                        res.fold(
                            onSuccess = { list ->
                                fetchedModels = list
                                modelFilterQuery = ""
                                showModelPicker = true
                            },
                            onFailure = { err ->
                                fetchModelsError = err.message ?: "获取模型列表失败"
                            },
                        )
                    }
                }
            }

            modelValidationError?.let { err ->
                Text(text = err, fontSize = 11.sp, color = Color(0xFFE53935))
            }
            fetchModelsError?.let { err ->
                Text(text = err, fontSize = 11.sp, color = Color(0xFFE53935))
            }

            if (showModelPicker && fetchedModels.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(liuli.surfaceCard)
                        .border(1.dp, liuli.hairline, RoundedCornerShape(9.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "点击一键添加或取消模型（共 ${fetchedModels.size} 个）",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlassSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "收起",
                            fontSize = 11.sp,
                            color = liuli.brand,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showModelPicker = false }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (fetchedModels.size > 8) {
                        DesktopSearchField(
                            query = modelFilterQuery,
                            onQueryChange = { modelFilterQuery = it },
                            placeholder = "筛选模型名称…",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val filtered = remember(fetchedModels, modelFilterQuery) {
                        val q = modelFilterQuery.trim().lowercase(Locale.ROOT)
                        if (q.isEmpty()) fetchedModels else fetchedModels.filter { it.lowercase(Locale.ROOT).contains(q) }
                    }
                    val listState = rememberLazyListState()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 188.dp),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(items = filtered, key = { it }) { itemModel ->
                                val added = providerModels.any { it.effectiveModel.equals(itemModel, ignoreCase = true) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (added) liuli.selectedContainer else Color.Transparent)
                                        .clickable { toggleFetchedModel(itemModel) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = itemModel,
                                        fontSize = 12.sp,
                                        color = if (added) liuli.onSelectedContainer else liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (added) "✓ 已添加" else "+ 添加",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (added) liuli.brand else liuli.onGlassSecondary,
                                    )
                                }
                            }
                        }
                        DesktopVerticalScrollbarOverlay(listState = listState, compact = true)
                    }
                }
            }
        }

        // 3. 场景模型槽位分配
        val configuredProfiles = savedProfiles.filter { it.isConfigured }
        if (configuredProfiles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            SettingsLabelRow("3. 场景模型槽位分配")
            Text(
                text = "可跨提供商为不同 AI 功能指定独立模型（如日常对话用主力模型，总结/检索/早报用轻量快模型）。",
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiModelSlot.entries.forEach { slot ->
                    val assignedId = savedAiConfig.slots.profileIdFor(slot)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.surfaceCardSubtle)
                            .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = slot.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liuli.onGlass,
                            )
                            Text(
                                text = slot.description,
                                fontSize = 10.5.sp,
                                color = liuli.onGlassSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (slot != AiModelSlot.CHAT) {
                                ChoiceChip("跟随主力", assignedId.isEmpty()) {
                                    store.setAiConfig(savedAiConfig.copy(slots = savedAiConfig.slots.withSlot(slot, "")))
                                }
                            }
                            configuredProfiles.forEach { prof ->
                                ChoiceChip(savedAiConfig.modelDisplayLabel(prof), assignedId == prof.id) {
                                    store.setAiConfig(savedAiConfig.copy(slots = savedAiConfig.slots.withSlot(slot, prof.id)))
                                }
                            }
                        }
                    }
                }
            }
        }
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

    SettingsSectionGroup("视频播放") {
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
            color = liuli.onGlassSecondary,
        )
        SettingsGroupDivider()
        var ffmpegPathDraft by remember(prefs.customFfmpegPath) { mutableStateOf(prefs.customFfmpegPath) }
        val resolvedFfmpeg = remember(prefs.customFfmpegPath) { DesktopVideoEngine.findExecutable("ffmpeg") }
        val isBundledFfmpeg = remember(resolvedFfmpeg) { DesktopVideoEngine.isBundledExecutable(resolvedFfmpeg) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "自定义 ffmpeg 路径（可选）",
                fontSize = 13.sp,
                color = liuli.onGlass,
            )
            Text(
                text = when {
                    resolvedFfmpeg != null && isBundledFfmpeg -> "当前检测：内置解码器（$resolvedFfmpeg）"
                    resolvedFfmpeg != null -> "当前检测：$resolvedFfmpeg"
                    else -> "当前检测：未检测到（可安装 ffmpeg 或手动指定可执行文件）"
                },
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
            )
            DesktopCompactTextField(
                value = ffmpegPathDraft,
                onValueChange = { ffmpegPathDraft = it },
                placeholder = "留空则自动使用内置或系统 PATH 中的 ffmpeg",
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsActionBtn("浏览文件") {
                    val picked = DesktopPlatform.pickOpenFiles(
                        title = "选择 ffmpeg 可执行文件或目录",
                        multiSelection = false,
                        extensions = null,
                    ).firstOrNull()
                    if (picked != null) {
                        ffmpegPathDraft = picked.absolutePath
                        store.setCustomFfmpegPath(picked.absolutePath)
                    }
                }
                SettingsActionBtn("应用路径") {
                    store.setCustomFfmpegPath(ffmpegPathDraft)
                }
                if (prefs.customFfmpegPath.isNotBlank() || ffmpegPathDraft.isNotBlank()) {
                    SettingsActionBtn("恢复自动") {
                        ffmpegPathDraft = ""
                        store.setCustomFfmpegPath("")
                    }
                }
            }
        }
    }

    SettingsSectionGroup("存储策略") {
        SettingsSwitchRow(
            title = "默认加载原图",
            summary = "关闭时列表与看图优先加载缩略图以节省内存和带宽，大图页可点击「查看原图」按需加载",
            icon = MiuixIcons.Image,
            checked = prefs.loadOriginalImagesByDefault,
            onCheckedChange = store::setLoadOriginalImagesByDefault,
        )
        SettingsGroupDivider()
        SettingsLabelRow("媒体保留周期")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            KeepMediaPeriod.entries.forEach { p ->
                ChoiceChip(p.label, prefs.keepMediaPeriod == p) { store.setKeepMediaPeriod(p) }
            }
        }
        SettingsGroupDivider()
        SettingsLabelRow("最大媒体缓存上限")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CacheSizeLimit.entries.forEach { l ->
                ChoiceChip(l.label, prefs.maxCacheSize == l) { store.setMaxCacheSize(l) }
            }
        }
    }

    SettingsSectionGroup("空间占用明细") {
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
            SettingsGroupDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsActionBtn("清理全部媒体缓存") {
                    store.clearMediaCacheByCategories(MediaCacheCategory.entries.toSet())
                }
                SettingsActionBtn("清空本地消息数据库") { store.clearLocalDatabase() }
            }
        }
    }

    if (paths != null) {
        SettingsSectionGroup("本地数据目录") {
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
private fun AboutSettingsTab(
    store: AppStore,
    paths: DesktopPaths?,
) {
    val liuli = LocalLiuliPalette.current
    val currentBuild = remember { currentDesktopAppBuild() }
    val updatesDir = remember(paths?.cacheDir) {
        File(paths?.cacheDir ?: DesktopPaths.default().cacheDir, "updates")
    }

    SettingsSectionGroup("应用信息") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsRowIcon(MiuixIcons.Info)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "琉光·Hikaria ${currentBuild.buildTagLabel}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                )
                Text(
                    text = "${currentBuild.platform.displayName} (${currentBuild.arch}) · 目标 Bifröst 协议 ${BridgeConfig.PROTOCOL_VERSION}",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        }
        SettingsGroupDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("项目主页", fontSize = 13.sp, color = liuli.onGlass)
                Text(
                    text = GithubActionsUpdateClient.REPO_WEB_URL,
                    fontSize = 11.sp,
                    color = liuli.brand,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SettingsActionBtn("打开主页") {
                DesktopPlatform.openUrlInBrowser(GithubActionsUpdateClient.REPO_WEB_URL)
            }
        }
    }

    SettingsSectionGroup("应用更新", hint = currentBuild.platform.workflowFile) {
        SettingsSwitchRow(
            title = "自动检查更新",
            summary = "启动及窗口可见期间定期静默检查新构建，有更新时在设置图标显示提示",
            icon = MiuixIcons.Refresh,
            checked = store.prefsState.autoCheckUpdates,
            onCheckedChange = store::setAutoCheckUpdates,
        )
        SettingsGroupDivider()
        DesktopUpdateCheckPanel(updatesDir = updatesDir)
    }

    SettingsSectionGroup("开源组件与致谢") {
        listOf(
            "compose-miuix-ui/miuix" to "Apache 2.0",
            "JetBrains Compose Multiplatform" to "Apache 2.0",
            "Icalingua++" to "AGPL-3.0",
            "OkHttp" to "Apache 2.0",
        ).forEachIndexed { idx, (name, license) ->
            if (idx > 0) SettingsGroupDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = license,
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopUpdateCheckPanel(
    updatesDir: File = remember { File(DesktopPaths.default().cacheDir, "updates") },
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val currentBuild = remember { currentDesktopAppBuild() }
    val isChecking = desktopUpdateController.isChecking
    val updateResult = desktopUpdateController.lastResult
    val downloadState = desktopUpdateController.downloadState
    val isDownloading = downloadState is UpdateDownloadState.Downloading ||
        downloadState is UpdateDownloadState.Verifying

    val statusSubtitle = when (downloadState) {
        is UpdateDownloadState.Downloading -> {
            val pct = downloadState.progress.fraction?.let { " ${(it * 100f).roundToInt()}%" }.orEmpty()
            "正在直接下载 ${downloadState.progress.assetName}$pct…"
        }
        is UpdateDownloadState.Verifying -> "正在校验 ${downloadState.assetName} 的 SHA-256…"
        is UpdateDownloadState.Downloaded -> "已下载并完成校验，点击下方按钮立即安装"
        else -> when {
            isChecking -> "正在查询 main 分支 ${currentBuild.platform.workflowFile} 最新成功构建…"
            updateResult != null -> updateResult.message
            else -> "检查并直接下载 main 分支 ${currentBuild.platform.workflowFile} 最新成功构建"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsRowIcon(MiuixIcons.Refresh)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "检查 GitHub Actions 更新",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlass,
                    )
                    if (downloadState is UpdateDownloadState.Downloaded) {
                        DesktopEndpointPillTag(text = "待安装", color = liuli.brand)
                    } else if (!isChecking && !isDownloading && updateResult != null) {
                        when (updateResult.status) {
                            UpdateCheckStatus.UPDATE_AVAILABLE -> DesktopEndpointPillTag(
                                text = "有新构建",
                                color = UPDATE_ALERT_BADGE_COLOR,
                            )
                            UpdateCheckStatus.UP_TO_DATE, UpdateCheckStatus.CURRENT_IS_NEWER -> DesktopEndpointPillTag(
                                text = "已是最新",
                                color = Color(0xFF16A34A),
                            )
                            UpdateCheckStatus.ERROR -> DesktopEndpointPillTag(
                                text = "检查失败",
                                color = Color(0xFFDC2626),
                            )
                            else -> Unit
                        }
                    }
                }
                Text(
                    text = statusSubtitle,
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isChecking) {
                MediaLoadingSpinner(
                    size = 18.dp,
                    strokeWidth = 2.dp,
                    showBackdrop = false,
                    ringColor = liuli.brand,
                )
            }
            SettingsActionBtn(
                text = when {
                    isChecking -> "检查中…"
                    updateResult == null -> "检查更新"
                    else -> "重新检查"
                },
                primary = updateResult == null || updateResult.status == UpdateCheckStatus.ERROR,
                enabled = !isChecking && !isDownloading,
            ) {
                desktopUpdateScope.launch {
                    desktopUpdateController.check(currentBuild)
                }
            }
        }

        val activeResult = updateResult
        if (activeResult != null) {
            val latestRun = activeResult.latestRun
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(liuli.surfaceCardSubtle)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (latestRun != null) {
                    val timeLabel = formatUpdateEpochSeconds(latestRun.displayEpochSeconds)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "最新构建 #${latestRun.runNumber} · ${latestRun.shortSha}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = liuli.onGlass,
                            modifier = Modifier.weight(1f),
                        )
                        if (timeLabel.isNotEmpty()) {
                            Text(
                                text = timeLabel,
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                    }
                    if (latestRun.commitTitle.isNotEmpty()) {
                        val titleLine = if (latestRun.commitAuthor.isNotEmpty()) {
                            "${latestRun.commitTitle}  (${latestRun.commitAuthor})"
                        } else {
                            latestRun.commitTitle
                        }
                        Text(
                            text = titleLine,
                            fontSize = 12.sp,
                            color = liuli.onGlass,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (latestRun.recentCommits.isNotEmpty()) {
                        val commitsHeader = latestRun.aheadBy?.takeIf { it > 0 }?.let {
                            "更新记录（领先 $it 个提交）"
                        } ?: "近期提交记录"
                        Text(
                            text = commitsHeader,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.onGlassSecondary,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            latestRun.recentCommits.forEach { commit ->
                                Text(
                                    text = "• ${commit.shortSha} ${commit.title}",
                                    fontSize = 11.sp,
                                    color = liuli.onGlass,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val directAssets = latestRun.recommendedDirectAssets.ifEmpty { latestRun.directAssets }
                    if (directAssets.isNotEmpty()) {
                        var selectedAssetName by remember(latestRun.headSha, directAssets) {
                            mutableStateOf(directAssets.first().name)
                        }
                        val selectedAsset = directAssets.firstOrNull { it.name == selectedAssetName }
                            ?: directAssets.first()

                        if (directAssets.size > 1) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                directAssets.forEach { asset ->
                                    ChoiceChip(
                                        label = directAssetFormatLabel(asset.name),
                                        selected = asset.name == selectedAsset.name,
                                        onClick = {
                                            if (!isDownloading) {
                                                selectedAssetName = asset.name
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        Text(
                            text = "直链安装包：${selectedAsset.name} (${formatStorageSize(selectedAsset.sizeInBytes)})",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary,
                        )

                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> {
                                val fraction = downloadState.progress.fraction
                                val pctText = fraction?.let { "${(it * 100f).roundToInt()}%" } ?: "下载中…"
                                val progressText = if (downloadState.progress.totalBytes > 0L) {
                                    "${formatStorageSize(downloadState.progress.downloadedBytes)} / ${formatStorageSize(downloadState.progress.totalBytes)} ($pctText)"
                                } else {
                                    "${formatStorageSize(downloadState.progress.downloadedBytes)} ($pctText)"
                                }
                                Text(
                                    text = "正在下载：$progressText",
                                    fontSize = 11.sp,
                                    color = liuli.brand,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(liuli.brand.copy(alpha = 0.16f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction ?: 0.25f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(liuli.brand),
                                    )
                                }
                            }
                            is UpdateDownloadState.Verifying -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MediaLoadingSpinner(
                                        size = 14.dp,
                                        strokeWidth = 2.dp,
                                        showBackdrop = false,
                                        ringColor = liuli.brand,
                                    )
                                    Text(
                                        text = "正在校验 SHA-256 完整性…",
                                        fontSize = 11.sp,
                                        color = liuli.brand,
                                    )
                                }
                            }
                            is UpdateDownloadState.Downloaded -> {
                                Text(
                                    text = "已下载并通过 SHA-256 校验：${File(downloadState.localPath).name}",
                                    fontSize = 11.sp,
                                    color = Color(0xFF16A34A),
                                )
                            }
                            is UpdateDownloadState.Failed -> {
                                Text(
                                    text = downloadState.message,
                                    fontSize = 11.sp,
                                    color = Color(0xFFDC2626),
                                )
                            }
                            UpdateDownloadState.Idle -> {
                                Text(
                                    text = "支持应用内直接下载并自动校验 SHA-256，无需跳转 GitHub 登录。",
                                    fontSize = 11.sp,
                                    color = liuli.onGlassSecondary.copy(alpha = 0.8f),
                                )
                            }
                        }

                        val isUpdatePrimary = activeResult.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                            activeResult.status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (downloadState) {
                                is UpdateDownloadState.Downloading -> {
                                    SettingsActionBtn("取消下载") {
                                        desktopUpdateController.cancelDownload()
                                    }
                                }
                                is UpdateDownloadState.Verifying -> {
                                    SettingsActionBtn("校验中…", primary = true, enabled = false) {}
                                }
                                is UpdateDownloadState.Downloaded -> {
                                    val downloadedFile = File(downloadState.localPath)
                                    val installLabel = when (currentBuild.platform) {
                                        UpdatePlatform.WINDOWS -> "运行安装程序"
                                        UpdatePlatform.MACOS -> "打开 DMG 安装包"
                                        else -> "打开安装包"
                                    }
                                    SettingsActionBtn(installLabel, primary = true) {
                                        DesktopPlatform.openFileWithSystem(downloadedFile)
                                    }
                                    SettingsActionBtn("打开所在目录") {
                                        DesktopPlatform.openDirectoryInFileManager(downloadedFile)
                                    }
                                }
                                is UpdateDownloadState.Failed, UpdateDownloadState.Idle -> {
                                    val downloadLabel = when {
                                        downloadState is UpdateDownloadState.Failed -> "重新下载"
                                        isUpdatePrimary -> "直接下载更新"
                                        else -> "下载此构建"
                                    }
                                    SettingsActionBtn(downloadLabel, primary = isUpdatePrimary) {
                                        desktopUpdateController.startDownload(
                                            scope = desktopUpdateScope,
                                            asset = selectedAsset,
                                            shortSha = latestRun.shortSha,
                                            destDir = updatesDir,
                                            versionName = currentBuild.versionName,
                                        )
                                    }
                                }
                            }
                            SettingsActionBtn("查看 GitHub") {
                                DesktopPlatform.openUrlInBrowser(latestRun.htmlUrl)
                            }
                        }
                    } else {
                        if (latestRun.recommendedArtifacts.isNotEmpty()) {
                            Text(
                                text = "对应构建产物：" + latestRun.recommendedArtifacts.joinToString(" / ") { artifact ->
                                    "${artifact.name} (${formatStorageSize(artifact.sizeInBytes)})"
                                },
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        } else if (latestRun.artifacts.isNotEmpty() && !latestRun.hasActiveArtifacts) {
                            Text(
                                text = "该次运行的产物已过期，请查看全部构建记录。",
                                fontSize = 11.sp,
                                color = liuli.onGlassSecondary,
                            )
                        }
                        Text(
                            text = "当前暂未检测到直链预览包，可先前往 GitHub Actions 下载。",
                            fontSize = 11.sp,
                            color = liuli.onGlassSecondary.copy(alpha = 0.8f),
                        )
                        val isActionPrimary = activeResult.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                            activeResult.status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsActionBtn(
                                text = if (isActionPrimary) "前往 Actions 下载" else "打开本次构建页",
                                primary = isActionPrimary,
                            ) {
                                DesktopPlatform.openUrlInBrowser(latestRun.htmlUrl)
                            }
                            SettingsActionBtn("查看全部构建") {
                                DesktopPlatform.openUrlInBrowser(activeResult.workflowRunsUrl)
                            }
                        }
                    }
                } else {
                    Text(
                        text = activeResult.message,
                        fontSize = 12.sp,
                        color = liuli.onGlassSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SettingsActionBtn("打开 GitHub Actions") {
                            DesktopPlatform.openUrlInBrowser(activeResult.workflowRunsUrl)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    hint: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = liuli.onGlassSecondary,
                modifier = Modifier.weight(1f),
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary.copy(alpha = 0.72f),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(liuli.surfaceCard)
                .border(1.dp, liuli.hairline, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsGroupDivider() {
    val liuli = LocalLiuliPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(liuli.hairline),
    )
}

@Composable
private fun SettingsRowIcon(icon: ImageVector) {
    val liuli = LocalLiuliPalette.current
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = liuli.onGlassSecondary,
        modifier = Modifier.size(20.dp),
    )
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
private fun DesktopEndpointRadioDot(
    selected: Boolean,
    accentColor: Color,
    borderColor: Color,
) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else borderColor,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
        }
    }
}

@Composable
private fun DesktopEndpointPillTag(
    text: String,
    color: Color,
    backgroundColor: Color = color.copy(alpha = 0.12f),
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun DesktopEndpointLatencyPill(badge: BridgeEndpointLatencyBadge) {
    val liuli = LocalLiuliPalette.current
    val (fg, bg) = when (badge.status) {
        BridgeEndpointStatus.GOOD -> Color(0xFF16A34A) to Color(0xFF16A34A).copy(alpha = 0.12f)
        BridgeEndpointStatus.MODERATE -> Color(0xFFD97706) to Color(0xFFD97706).copy(alpha = 0.12f)
        BridgeEndpointStatus.SLOW -> Color(0xFFEA580C) to Color(0xFFEA580C).copy(alpha = 0.12f)
        BridgeEndpointStatus.UNREACHABLE -> Color(0xFFDC2626) to Color(0xFFDC2626).copy(alpha = 0.12f)
        BridgeEndpointStatus.PROBING -> liuli.brand to liuli.brand.copy(alpha = 0.10f)
        BridgeEndpointStatus.UNKNOWN -> liuli.onGlassSecondary to liuli.surfaceCardSubtle
    }
    DesktopEndpointPillTag(text = badge.label, color = fg, backgroundColor = bg)
}

@Composable
private fun DesktopEndpointAutoTile(
    selected: Boolean,
    activeEndpoint: String,
    onClick: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val bgColor = if (selected) liuli.brand.copy(alpha = 0.09f) else liuli.surfaceCardSubtle
    val borderColor = if (selected) liuli.brand.copy(alpha = 0.42f) else liuli.hairline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DesktopEndpointRadioDot(
            selected = selected,
            accentColor = liuli.brand,
            borderColor = liuli.onGlassSecondary.copy(alpha = 0.45f),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "自动选择（延迟最低）",
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = liuli.onGlass,
            )
            Text(
                text = if (selected && activeEndpoint.isNotBlank()) {
                    "当前自动使用 $activeEndpoint"
                } else {
                    "按实时延迟自动择优，不可达时顺延切换"
                },
                fontSize = 11.sp,
                color = liuli.onGlassSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            DesktopEndpointPillTag(text = "自动", color = liuli.brand)
        }
    }
}

@Composable
private fun DesktopEndpointTile(
    url: String,
    showRadio: Boolean,
    selected: Boolean,
    isActive: Boolean,
    isConnecting: Boolean,
    latencyBadge: BridgeEndpointLatencyBadge,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val liveGreen = Color(0xFF16A34A)
    val bgColor = when {
        selected -> liuli.brand.copy(alpha = 0.09f)
        isActive -> liveGreen.copy(alpha = 0.06f)
        else -> liuli.surfaceCardSubtle
    }
    val borderColor = when {
        selected -> liuli.brand.copy(alpha = 0.42f)
        isActive -> liveGreen.copy(alpha = 0.35f)
        else -> liuli.hairline
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showRadio) {
            DesktopEndpointRadioDot(
                selected = selected,
                accentColor = liuli.brand,
                borderColor = liuli.onGlassSecondary.copy(alpha = 0.45f),
            )
        } else {
            val dotColor = when {
                isActive && !isConnecting -> liveGreen
                isConnecting -> liuli.brand
                latencyBadge.status == BridgeEndpointStatus.GOOD -> liveGreen
                latencyBadge.status == BridgeEndpointStatus.UNREACHABLE -> Color(0xFFDC2626)
                else -> liuli.onGlassSecondary.copy(alpha = 0.5f)
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = url,
                fontSize = 13.sp,
                fontWeight = if (selected || isActive) FontWeight.Medium else FontWeight.Normal,
                color = liuli.onGlass,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isActive || selected) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        DesktopEndpointPillTag(
                            text = if (isConnecting) "连接中" else "当前连接",
                            color = if (isConnecting) liuli.brand else liveGreen,
                        )
                    }
                    if (selected) {
                        DesktopEndpointPillTag(text = "已固定", color = liuli.brand)
                    }
                }
            }
        }

        DesktopEndpointLatencyPill(badge = latencyBadge)

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Edit,
                contentDescription = "编辑地址",
                tint = liuli.onGlassSecondary,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit)
                    .padding(5.dp),
            )
            if (canDelete) {
                Icon(
                    imageVector = MiuixIcons.Delete,
                    contentDescription = "删除地址",
                    tint = liuli.onGlassSecondary,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete)
                        .padding(5.dp),
                )
            }
        }
    }
}

@Composable
private fun DesktopEndpointInlineEditor(
    value: String,
    placeholder: String,
    errorText: String?,
    confirmLabel: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(liuli.brand.copy(alpha = 0.06f))
            .border(1.dp, liuli.brand.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DesktopCompactTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                fontSize = 11.sp,
                color = Color(0xFFE53935),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsActionBtn("取消") { onCancel() }
            Spacer(modifier = Modifier.width(6.dp))
            SettingsActionBtn(confirmLabel, primary = true) { onConfirm() }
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
    icon: ImageVector? = null,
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
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            SettingsRowIcon(icon)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.sp, color = liuli.onGlass)
            if (!summary.isNullOrBlank()) {
                Text(text = summary, fontSize = 11.sp, color = liuli.onGlassSecondary)
            }
        }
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
