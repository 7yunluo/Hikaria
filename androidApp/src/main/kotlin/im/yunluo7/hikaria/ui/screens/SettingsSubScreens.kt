// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import im.yunluo7.hikaria.HikariaApplication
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
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.DEFAULT_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.DEFAULT_COMPOSER_PLACEHOLDER
import im.yunluo7.hikaria.data.DEFAULT_UI_SCALE
import im.yunluo7.hikaria.data.MAX_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MAX_COMPOSER_PLACEHOLDER_LENGTH
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_CHAT_FONT_SIZE_SP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.model.BridgeDeploymentMode
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeServerUpdateUiState
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.BridgeUpdatePhase
import im.yunluo7.hikaria.model.BridgeUpdateSourceType
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.formatBridgeUpdateEpochMillis
import im.yunluo7.hikaria.model.formatBridgeUpdateInterval
import im.yunluo7.hikaria.model.formatBridgeVersionLabel
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.service.BridgeForegroundService
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.KeepAliveHelper
import im.yunluo7.hikaria.ui.components.BackButton
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatWallpaperBackground
import im.yunluo7.hikaria.ui.components.CollapsibleTopBar
import im.yunluo7.hikaria.ui.components.GlassSwitch
import im.yunluo7.hikaria.ui.components.GlassSwitchPreference
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.QuoteIcon
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.UPDATE_ALERT_BADGE_COLOR
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.filterEndpointsWithLocalNetworkPermission
import im.yunluo7.hikaria.ui.components.hasLocalNetworkPermission
import im.yunluo7.hikaria.ui.components.isLocalNetworkPermissionEnforcedBySystem
import im.yunluo7.hikaria.ui.components.needsLocalNetworkPermission
import im.yunluo7.hikaria.ui.components.rememberLocalNetworkAction
import im.yunluo7.hikaria.ui.components.chatSenderNameColor
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.AnimatedEmojiLottie
import im.yunluo7.hikaria.ui.media.CHAT_MEDIA_PREVIEW_SCALE_STEPS
import im.yunluo7.hikaria.ui.media.ChatMediaPreviewSampleContent
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MAX_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MIN_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.formatChatMediaPreviewScalePercent
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.media.snapChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.LocalAnimatedEmojiEnabled
import im.yunluo7.hikaria.ui.theme.LocalBackdropBlurSupported
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalChatTextDisplayOptions
import im.yunluo7.hikaria.ui.theme.LocalShowMessageSeconds
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.themeSliderColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

sealed interface SettingsDestination {
    data object Accounts : SettingsDestination
    data object Bridge : SettingsDestination
    data object Chat : SettingsDestination
    data object Appearance : SettingsDestination
    data object Notifications : SettingsDestination
    data object Features : SettingsDestination
    data object Ai : SettingsDestination
    data object Storage : SettingsDestination
    data object KeepAlive : SettingsDestination
    data class ChatWallpaper(val roomId: Long? = null) : SettingsDestination
}

@Composable
fun SettingsSubPageScaffold(
    title: String,
    insets: WindowInsets,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val pageBg = MiuixTheme.colorScheme.background
    val backdrop = if (LocalBackdropBlurSupported.current) {
        rememberLayerBackdrop {
            drawRect(pageBg)
            drawContent()
        }
    } else {
        null
    }
    val collapse = remember { TitleCollapse() }
    val bottomInset = insets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = insets,
        topBar = {
            CollapsibleTopBar(
                insets = insets,
                title = title,
                collapse = collapse,
                backdrop = backdrop,
                navigationIcon = {
                    BackButton(onClick = onBack, backdrop = backdrop)
                },
                actions = actions,
            )
        },
        containerColor = pageBg,
    ) { padding ->
        val topPadding = padding.calculateTopPadding()
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(collapse.connection)
                .verticalScrollbar(listState),
            contentPadding = PaddingValues(top = topPadding + 6.dp, bottom = bottomInset + 24.dp),
            content = content,
        )
    }
}

@Composable
fun ChatPreviewCard(
    wallpaper: ChatWallpaper,
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
    showMessageSeconds: Boolean = LocalShowMessageSeconds.current,
    textOptions: ChatTextDisplayOptions = LocalChatTextDisplayOptions.current,
    animatedEmojiEnabled: Boolean = LocalAnimatedEmojiEnabled.current,
) {
    val pageBg = MiuixTheme.colorScheme.background
    val chatColors = LocalChatColors.current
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
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = 0.8.dp,
                color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f),
                shape = RoundedCornerShape(18.dp),
            ),
    ) {
        ChatWallpaperBackground(
            wallpaper = wallpaper,
            fallbackColor = pageBg,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Start)
                    .widthIn(max = 266.dp)
                    .clip(incomingShape)
                    .background(chatColors.otherBubble)
                    .then(
                        if (hairlineBorderColor != null) {
                            Modifier.border(0.6.dp, hairlineBorderColor, incomingShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "林清",
                    fontSize = 12.sp,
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
                    .widthIn(max = 266.dp)
                    .clip(outgoingShape)
                    .background(chatColors.myBubble)
                    .then(
                        if (hairlineBorderColor != null) {
                            Modifier.border(0.6.dp, hairlineBorderColor, outgoingShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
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
                        AnimatedEmojiLottie(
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
                AnimatedEmojiLottie(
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
fun AccountsSettingsScreen(
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? HikariaApplication
    val registry = app?.accountRegistry ?: AccountRegistryState()
    var showAddDialog by remember { mutableStateOf(false) }
    var renamingAccount by remember { mutableStateOf<AccountProfile?>(null) }
    var deletingAccount by remember { mutableStateOf<AccountProfile?>(null) }

    SettingsSubPageScaffold(
        title = "账号管理",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "accounts_add_group") {
            SectionGroup(title = "多账号") {
                BasicComponent(
                    title = "添加新账号",
                    summary = "独立存储聊天缓存、壁纸与 Bifröst 凭证；长按主页顶部状态栏可快速切换",
                    startAction = { SettingIcon(MiuixIcons.Add) },
                    endActions = { ValueText("添加") },
                    onClick = { showAddDialog = true },
                )
            }
        }

        item(key = "accounts_list_group") {
            val canDeleteAny = registry.accounts.size > 1
            SectionGroup(title = "已保存账号 (${registry.accounts.size})") {
                registry.accounts.forEachIndexed { idx, profile ->
                    if (idx > 0) {
                        GroupDivider()
                    }
                    val isActive = profile.id == registry.activeId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (profile.uin > 0L) {
                                ChatAvatar(
                                    id = profile.uin,
                                    name = profile.displayName,
                                    isGroup = false,
                                    size = 40.dp,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = profile.displayName.take(1).uppercase(),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.primary,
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
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    if (isActive) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "当前",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = profile.subtitle,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!isActive) {
                                TextButton(
                                    text = "切换",
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    minHeight = 34.dp,
                                    onClick = { app?.switchAccount(profile.id) },
                                )
                            }
                            TextButton(
                                text = "重命名",
                                minHeight = 34.dp,
                                onClick = { renamingAccount = profile },
                            )
                            if (!isActive && canDeleteAny) {
                                TextButton(
                                    text = "删除",
                                    minHeight = 34.dp,
                                    onClick = { deletingAccount = profile },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && app != null) {
        AddAccountDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { serverUrl, privateKey, label ->
                showAddDialog = false
                app.addAccount(serverUrl, privateKey, label, activate = true)
            },
        )
    }

    val renameTarget = renamingAccount
    if (renameTarget != null && app != null) {
        var labelInput by remember(renameTarget.id) { mutableStateOf(renameTarget.label) }
        CenteredDialog(
            show = true,
            title = "重命名账号",
            summary = "留空将自动使用 QQ 昵称或 QQ 号显示",
            onDismissRequest = { renamingAccount = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { renamingAccount = null })
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        app.renameAccount(renameTarget.id, labelInput)
                        renamingAccount = null
                    },
                )
            },
        ) {
            TextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "账号备注名（可选）",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    val deleteTarget = deletingAccount
    if (deleteTarget != null && app != null) {
        CenteredDialog(
            show = true,
            title = "删除账号",
            summary = "确定删除「${deleteTarget.displayName}」？该账号的本地缓存与凭证将被清理且不可恢复。",
            onDismissRequest = { deletingAccount = null },
            footer = {
                TextButton(text = "取消", onClick = { deletingAccount = null })
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        app.removeAccount(deleteTarget.id)
                        deletingAccount = null
                    },
                )
            },
        )
    }
}

@Composable
fun BridgeSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = store.prefsState
    val scope = rememberCoroutineScope()
    val showLocalNetworkPermissionItem = remember(context) {
        isLocalNetworkPermissionEnforcedBySystem(context)
    }
    var hasLocalNetworkPerm by remember(context) {
        mutableStateOf(hasLocalNetworkPermission(context))
    }
    val withLocalNetwork = rememberLocalNetworkAction(
        hasPromptedBefore = prefs.hasPromptedLocalNetworkPermission,
        onPrompted = { store.markLocalNetworkPermissionPrompted() },
        onPermissionResult = { granted -> hasLocalNetworkPerm = granted },
        onPartialDenied = {
            Toast.makeText(context, "未授予本地网络权限，已跳过局域网地址", Toast.LENGTH_SHORT).show()
        },
        onDenied = {
            Toast.makeText(context, "未授予本地网络权限，无法访问局域网 Bifröst", Toast.LENGTH_SHORT).show()
        },
    )
    var showPrivateKeyDialog by remember { mutableStateOf(false) }
    var showAddEndpointDialog by remember { mutableStateOf(false) }
    var editingEndpointUrl by remember { mutableStateOf<String?>(null) }
    var showVoiceReloginConfirm by remember { mutableStateOf(false) }
    var showServerUpdateConfirm by remember { mutableStateOf(false) }
    var activeServerUpdateLogId by remember { mutableStateOf<String?>(null) }
    var showServerUpdateLogDialog by remember { mutableStateOf(false) }

    val endpoints = prefs.bridgeConfig.serverUrls
    val pinnedUrl = prefs.bridgeConfig.pinnedServerUrl
    val isAutoMode = prefs.bridgeConfig.autoSelectEndpoint
    val serverUpdateState = store.serverUpdateState
    val connectedSession = store.sessionState as? BridgeSessionState.Connected

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && showLocalNetworkPermissionItem) {
                val updated = hasLocalNetworkPermission(context)
                val newlyGranted = !hasLocalNetworkPerm && updated
                hasLocalNetworkPerm = updated
                if (newlyGranted) {
                    val currentUrls = store.prefsState.bridgeConfig.serverUrls
                    scope.launch { store.probeBridgeEndpoints(currentUrls) }
                    store.connectIfConfigured()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (store.endpointLatencies.isEmpty() && !store.isProbingEndpoints) {
            val probeTargets = filterEndpointsWithLocalNetworkPermission(context, endpoints)
            if (probeTargets.isNotEmpty()) {
                store.probeBridgeEndpoints(probeTargets)
            }
        }
    }

    LaunchedEffect(store.supportsVoiceCall) {
        if (store.supportsVoiceCall) {
            store.voiceCallController?.refreshStatus()
        }
    }

    LaunchedEffect(store.supportsServerUpdate) {
        val currentUpdateState = store.serverUpdateState
        if (store.supportsServerUpdate &&
            !currentUpdateState.isLoadingInfo &&
            !currentUpdateState.isUpdateInFlight &&
            !currentUpdateState.isAwaitingReconnectAfterRestart
        ) {
            store.refreshServerUpdateInfo()
        }
    }

    SettingsSubPageScaffold(
        title = "Bifröst 服务端",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "bridge_endpoints") {
            SectionGroup(title = "连接地址") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (endpoints.size > 1) {
                        AndroidEndpointAutoTile(
                            selected = isAutoMode,
                            activeEndpoint = store.activeEndpoint,
                            onClick = {
                                withLocalNetwork(endpoints) {
                                    store.selectBridgeEndpoint("")
                                }
                            },
                        )
                    }

                    endpoints.forEach { url ->
                        val latencyBadge = BridgeEndpointPolicy.describeLatency(
                            url = url,
                            latencies = store.endpointLatencies,
                            unreachable = store.endpointUnreachable,
                            isProbing = store.isProbingEndpoints,
                        )
                        val isActive = url == store.activeEndpoint && store.activeEndpoint.isNotBlank()
                        val isPinned = !isAutoMode && pinnedUrl == url
                        AndroidEndpointTile(
                            url = url,
                            showRadio = endpoints.size > 1,
                            selected = isPinned,
                            isActive = isActive,
                            isConnecting = isActive && (
                                store.sessionState is BridgeSessionState.Connecting ||
                                    store.sessionState is BridgeSessionState.Authenticating
                                ),
                            latencyBadge = latencyBadge,
                            onSelect = {
                                if (endpoints.size > 1) {
                                    val target = if (isPinned) "" else url
                                    val checkUrls = if (target.isEmpty()) endpoints else listOf(target)
                                    withLocalNetwork(checkUrls) { store.selectBridgeEndpoint(target) }
                                } else {
                                    editingEndpointUrl = url
                                }
                            },
                            onEdit = { editingEndpointUrl = url },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (endpoints.size < BridgeEndpointPolicy.MAX_ENDPOINTS) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .border(
                                        width = 1.dp,
                                        color = MiuixTheme.colorScheme.primary.copy(alpha = 0.24f),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { showAddEndpointDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Add,
                                    contentDescription = "添加地址",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "添加地址",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        val isTesting = store.isProbingEndpoints || store.connectionState == ConnectionState.Testing
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .clickable(enabled = !isTesting) {
                                    withLocalNetwork(endpoints) {
                                        scope.launch { store.testBridgeConnection() }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = "测速",
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (isTesting) "测速中…" else "测速",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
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
                            fontSize = 12.sp,
                            color = if (store.connectionState is ConnectionState.Unreachable) {
                                Color(0xFFE53935)
                            } else {
                                Color(0xFF16A34A)
                            },
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }

        item(key = "bridge_connection") {
            SectionGroup(title = "认证与连接") {
                val derivedPub = remember(prefs.bridgeConfig.privateKey) {
                    if (Ed25519Auth.isValidPrivateKeyHex(prefs.bridgeConfig.privateKey)) {
                        Ed25519Auth.derivePublicKeyHex(prefs.bridgeConfig.privateKey)
                    } else {
                        ""
                    }
                }
                ArrowPreference(
                    title = "Ed25519 私钥",
                    summary = if (derivedPub.isNotBlank()) {
                        "已配置 · 公钥 ${derivedPub.take(16)}…"
                    } else if (prefs.bridgeConfig.privateKey.isNotBlank()) {
                        "私钥格式异常，点击重新配置"
                    } else {
                        "未配置私钥，点击填写"
                    },
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    onClick = { showPrivateKeyDialog = true },
                )
                GroupDivider()
                val sessionTitle = when (val s = store.sessionState) {
                    BridgeSessionState.Disconnected -> if (prefs.bridgeConfig.privateKey.isBlank()) "连接实时 Bifröst" else "已断开（点击重连）"
                    BridgeSessionState.Connecting -> "正在建立 WebSocket 连接…"
                    is BridgeSessionState.Authenticating -> "正在 Ed25519 鉴权…"
                    is BridgeSessionState.NeedSetup -> "待登录 QQ（点击打开登录面板）"
                    is BridgeSessionState.Connected -> if (s.account.online) {
                        "已连接 · ${s.account.nick} (${s.account.uin})"
                    } else {
                        "Bifröst 已连接 · QQ 已掉线 (${s.account.uin})"
                    }
                    is BridgeSessionState.AuthFailed -> "鉴权失败（点击重试）"
                    is BridgeSessionState.Error -> "连接失败（点击重连）"
                }
                val sessionSummary = when (val s = store.sessionState) {
                    BridgeSessionState.Disconnected -> "使用 Socket.IO v4 + Ed25519 接入实时会话与消息"
                    BridgeSessionState.Connecting -> store.activeEndpoint.ifBlank { prefs.bridgeConfig.serverUrl }
                    is BridgeSessionState.Authenticating -> "Bifröst 协议 ${s.protocolVersion}"
                    is BridgeSessionState.NeedSetup -> "Bifröst 认证已通过，需要在服务器登录 QQ"
                    is BridgeSessionState.Connected -> {
                        val verLabel = formatBridgeVersionLabel(s.bridgeVersion, s.shortSha)
                        if (verLabel.isNotEmpty()) {
                            "Bifröst $verLabel · 协议 ${s.protocolVersion} · 点击可断开实时连接"
                        } else {
                            "协议 ${s.protocolVersion} · 点击可断开实时连接"
                        }
                    }
                    is BridgeSessionState.AuthFailed -> s.reason
                    is BridgeSessionState.Error -> s.reason
                }
                BasicComponent(
                    title = sessionTitle,
                    summary = sessionSummary,
                    startAction = { SettingIcon(MiuixIcons.CloudFill) },
                    endActions = {
                        val badge = when (store.sessionState) {
                            is BridgeSessionState.Connected -> "断开"
                            is BridgeSessionState.NeedSetup -> "登录"
                            BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> "取消"
                            else -> "连接"
                        }
                        ValueText(badge)
                    },
                    onClick = {
                        when (store.sessionState) {
                            is BridgeSessionState.Connected -> store.disconnectBridge()
                            is BridgeSessionState.NeedSetup -> store.openLoginDialog()
                            BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> store.disconnectBridge()
                            else -> {
                                val targetUrls = pinnedUrl.trim()
                                    .takeIf { !isAutoMode && it.isNotEmpty() && it in endpoints }
                                    ?.let { listOf(it) }
                                    ?: endpoints
                                withLocalNetwork(targetUrls) { store.connectBridge() }
                            }
                        }
                    },
                )
                if (showLocalNetworkPermissionItem) {
                    GroupDivider()
                    BasicComponent(
                        title = "本地网络权限",
                        summary = if (hasLocalNetworkPerm) {
                            "已授予（支持访问局域网 Bifröst 地址）"
                        } else {
                            "Android 17+ 访问局域网 Bifröst 需要本地网络权限，点击授予"
                        },
                        startAction = { SettingIcon(MiuixIcons.Info) },
                        endActions = { ValueText(if (hasLocalNetworkPerm) "已授予" else "去授权") },
                        onClick = {
                            if (hasLocalNetworkPerm) {
                                KeepAliveHelper.launchSettingsIntent(
                                    context,
                                    KeepAliveHelper.createAppDetailsIntent(context),
                                )
                            } else {
                                withLocalNetwork.requestPermission {
                                    hasLocalNetworkPerm = hasLocalNetworkPermission(context)
                                    val currentUrls = store.prefsState.bridgeConfig.serverUrls
                                    scope.launch { store.probeBridgeEndpoints(currentUrls) }
                                    store.connectIfConfigured()
                                }
                            }
                        },
                    )
                }
                val connected = store.sessionState as? BridgeSessionState.Connected
                if (connected != null) {
                    GroupDivider()
                    BasicComponent(
                        title = "重新登录 QQ",
                        summary = if (connected.account.online) {
                            "当前 QQ 在线 (${connected.account.uin})，如异常掉线可点击重新登录"
                        } else {
                            store.qqOfflineReason ?: "QQ 协议端当前已掉线，点击尝试重新登录"
                        },
                        startAction = { SettingIcon(MiuixIcons.Refresh) },
                        endActions = { ValueText(if (store.isReLoggingInQq) "重登中…" else "重登") },
                        onClick = { store.reLoginQq() },
                    )
                    GroupDivider()
                    BasicComponent(
                        title = "QQ 协议与签名配置",
                        summary = "自选设备协议、配置签名服务器 API 与自定义登录参数",
                        startAction = { SettingIcon(MiuixIcons.Tune) },
                        endActions = { ValueText("配置") },
                        onClick = { store.openLoginDialog() },
                    )
                }
            }
        }

        val showServerUpdateSection = connectedSession != null ||
            serverUpdateState.info != null ||
            serverUpdateState.isUpdateInFlight ||
            serverUpdateState.isAwaitingReconnectAfterRestart
        if (showServerUpdateSection) {
            item(key = "bridge_server_update") {
                BridgeServerUpdateSection(
                    store = store,
                    connectedSession = connectedSession,
                    state = serverUpdateState,
                    onRequestApplyConfirm = { showServerUpdateConfirm = true },
                    onOpenLog = { updateId ->
                        activeServerUpdateLogId = updateId
                        showServerUpdateLogDialog = true
                    },
                    onManualReconnect = {
                        val targetUrls = pinnedUrl.trim()
                            .takeIf { !isAutoMode && it.isNotEmpty() && it in endpoints }
                            ?.let { listOf(it) }
                            ?: endpoints
                        withLocalNetwork(targetUrls) { store.connectBridge() }
                    },
                )
            }
        }

        if (store.supportsVoiceCall) {
            item(key = "bridge_voice_module") {
                val voiceController = store.voiceCallController
                val voiceState = voiceController?.state?.collectAsState()?.value
                val sidecarStatus = voiceState?.sidecarStatus ?: VoiceSidecarStatus(enabled = true)
                val activePhase = voiceState?.phase ?: VoiceCallPhase.IDLE
                val isInActiveCall = activePhase != VoiceCallPhase.IDLE && activePhase != VoiceCallPhase.ENDED
                val callStateLabel = when (sidecarStatus.callState) {
                    VoiceCallPhase.IDLE, VoiceCallPhase.ENDED -> "空闲"
                    VoiceCallPhase.DIALING -> "呼叫中"
                    VoiceCallPhase.RINGING -> "振铃中"
                    VoiceCallPhase.CONNECTING -> "连接中"
                    VoiceCallPhase.ACTIVE -> "通话中"
                }
                val statusTitle = when {
                    !sidecarStatus.connected -> "语音模块离线"
                    sidecarStatus.ntqqLoggedIn -> buildString {
                        append("已登录")
                        sidecarStatus.selfUin?.let { append(" · QQ $it") }
                    }
                    else -> "未登录 QQ"
                }
                val statusSummary = when {
                    !sidecarStatus.connected -> "Bifröst 已启用语音模块，但当前未连接到 Voice Sidecar 服务"
                    sidecarStatus.ntqqLoggedIn -> "Voice Sidecar 在线 · 当前状态：$callStateLabel"
                    else -> "Voice Sidecar 在线，扫码登录后即可发起或接听语音通话"
                }
                SectionGroup(title = "语音通话模块 (Voice Sidecar)") {
                    BasicComponent(
                        title = statusTitle,
                        summary = statusSummary,
                        startAction = { SettingIcon(MiuixIcons.Info) },
                        endActions = { ValueText("刷新") },
                        onClick = {
                            voiceController?.refreshStatus()
                            Toast.makeText(context, "已刷新语音模块状态", Toast.LENGTH_SHORT).show()
                        },
                    )
                    if (sidecarStatus.connected) {
                        GroupDivider()
                        if (!sidecarStatus.ntqqLoggedIn) {
                            BasicComponent(
                                title = "扫码登录",
                                summary = "获取 Voice Sidecar 登录二维码，使用手机 QQ 扫描完成登录",
                                startAction = { SettingIcon(MiuixIcons.Refresh) },
                                endActions = { ValueText("扫码") },
                                onClick = {
                                    voiceController?.requestLoginQr(forceRefresh = true)
                                },
                            )
                        } else {
                            BasicComponent(
                                title = "重新登录",
                                summary = if (isInActiveCall) {
                                    "当前正在通话中，请先结束通话后再重新登录"
                                } else {
                                    "退出当前语音模块登录态并重新扫码登录"
                                },
                                startAction = { SettingIcon(MiuixIcons.Refresh) },
                                endActions = { ValueText("重登") },
                                onClick = {
                                    if (isInActiveCall) {
                                        Toast.makeText(context, "当前正在通话中，请先结束通话", Toast.LENGTH_SHORT).show()
                                    } else {
                                        showVoiceReloginConfirm = true
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "bridge_sticker_sync") {
            SectionGroup(title = "Bifröst 同步") {
                GlassSwitchPreference(
                    title = "通过 Bifröst 同步表情包",
                    summary = "开启后与 Bifröst 双向同步本地表情目录",
                    checked = prefs.bridgeStickerSync,
                    onCheckedChange = { store.setBridgeStickerSyncEnabled(it) },
                )
                if (prefs.bridgeStickerSync) {
                    GroupDivider()
                    val syncSummary = when {
                        store.isSyncingStickers -> "正在同步表情包…"
                        !store.isBridgeConnected -> "当前 Bifröst 尚未连接"
                        !store.supportsBridgeStickerSync -> "当前 Bifröst 暂不支持表情包同步"
                        else -> "立即与 Bifröst 双向同步本地表情目录"
                    }
                    BasicComponent(
                        title = "立即同步",
                        summary = syncSummary,
                        startAction = { SettingIcon(MiuixIcons.Refresh) },
                        endActions = {
                            ValueText(if (store.isSyncingStickers) "同步中…" else "同步")
                        },
                        onClick = {
                            if (!store.isSyncingStickers) {
                                val syncUrls = store.activeEndpoint.trim()
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { listOf(it) }
                                    ?: endpoints
                                withLocalNetwork(syncUrls) {
                                    store.syncLocalStickersWithBridge(manual = true)
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (showAddEndpointDialog) {
        BridgeEndpointEditDialog(
            initialUrl = "",
            isEditing = false,
            canDelete = false,
            onDismiss = { showAddEndpointDialog = false },
            onSave = { rawUrl ->
                val res = store.addBridgeEndpoint(rawUrl)
                res.onSuccess { savedUrl ->
                    showAddEndpointDialog = false
                    if (needsLocalNetworkPermission(context, savedUrl)) {
                        withLocalNetwork(listOf(savedUrl)) {
                            scope.launch { store.probeBridgeEndpoints(store.prefsState.bridgeConfig.serverUrls) }
                        }
                    }
                }
                res.exceptionOrNull()?.message
            },
            onDelete = {},
        )
    }

    val activeEditingUrl = editingEndpointUrl
    if (activeEditingUrl != null) {
        BridgeEndpointEditDialog(
            initialUrl = activeEditingUrl,
            isEditing = true,
            canDelete = endpoints.size > 1,
            onDismiss = { editingEndpointUrl = null },
            onSave = { rawUrl ->
                val res = store.replaceBridgeEndpoint(activeEditingUrl, rawUrl)
                res.onSuccess { savedUrl ->
                    editingEndpointUrl = null
                    if (needsLocalNetworkPermission(context, savedUrl)) {
                        withLocalNetwork(listOf(savedUrl)) {
                            scope.launch { store.probeBridgeEndpoints(store.prefsState.bridgeConfig.serverUrls) }
                        }
                    }
                }
                res.exceptionOrNull()?.message
            },
            onDelete = {
                store.removeBridgeEndpoint(activeEditingUrl)
                editingEndpointUrl = null
            },
        )
    }

    if (showPrivateKeyDialog) {
        BridgePrivateKeyDialog(
            initialKey = prefs.bridgeConfig.privateKey,
            onDismiss = { showPrivateKeyDialog = false },
            onSave = { key ->
                store.updateBridgePrivateKey(key, autoConnect = false)
                showPrivateKeyDialog = false
                if (Ed25519Auth.isValidPrivateKeyHex(key)) {
                    val cfg = store.prefsState.bridgeConfig
                    val targetUrls = cfg.pinnedServerUrl.trim()
                        .takeIf { !cfg.autoSelectEndpoint && it.isNotEmpty() && it in cfg.serverUrls }
                        ?.let { listOf(it) }
                        ?: cfg.serverUrls
                    withLocalNetwork(targetUrls) { store.connectBridge() }
                }
            },
        )
    }

    if (showVoiceReloginConfirm) {
        CenteredDialog(
            show = true,
            title = "重新登录语音模块",
            summary = "确定退出当前 Voice Sidecar 的 QQ 登录态并重新获取扫码二维码吗？",
            onDismissRequest = { showVoiceReloginConfirm = false },
            footer = {
                TextButton(text = "取消", onClick = { showVoiceReloginConfirm = false })
                TextButton(
                    text = "重新登录",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        showVoiceReloginConfirm = false
                        store.voiceCallController?.reloginSidecar()
                    },
                )
            },
        )
    }

    val confirmUpdateInfo = serverUpdateState.info
    val canApplyConfirmedUpdate = confirmUpdateInfo?.canApplyNow == true
    LaunchedEffect(canApplyConfirmedUpdate) {
        if (!canApplyConfirmedUpdate) {
            showServerUpdateConfirm = false
        }
    }
    if (showServerUpdateConfirm && confirmUpdateInfo != null) {
        BridgeServerUpdateConfirmDialog(
            info = confirmUpdateInfo,
            onDismiss = { showServerUpdateConfirm = false },
            onConfirm = {
                showServerUpdateConfirm = false
                store.applyServerUpdate(
                    targetCommitSha = confirmUpdateInfo.check.latestCommitSha.takeIf { it.isNotBlank() },
                    targetVersion = confirmUpdateInfo.check.latestVersion.takeIf { it.isNotBlank() },
                )
            },
        )
    }

    if (showServerUpdateLogDialog) {
        BridgeServerUpdateLogDialog(
            store = store,
            updateId = activeServerUpdateLogId,
            onDismiss = { showServerUpdateLogDialog = false },
        )
    }
}

private const val BIFROST_GITHUB_REPO_URL = "https://github.com/7yunluo/Hikaria-Bifrost"
private val SERVER_UPDATE_INTERVAL_MINUTE_OPTIONS = listOf(10, 15, 30, 60, 360)
private val SERVER_UPDATE_CHANNEL_OPTIONS = listOf(
    BridgeUpdateChannel.AUTO to "自动",
    BridgeUpdateChannel.RELEASE to "正式发布",
    BridgeUpdateChannel.BRANCH to "开发分支",
)

private fun copyServerUpdateText(context: Context, label: String, text: String, toastMessage: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

private fun resolveBifrostRepoUrl(rawRepo: String): String {
    val clean = rawRepo.trim()
    if (clean.isEmpty()) return BIFROST_GITHUB_REPO_URL
    if (clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)) {
        return clean
    }
    return "https://github.com/${clean.trimStart('/')}"
}

@Composable
private fun ServerUpdateStatusPill(
    text: String,
    color: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun BridgeServerUpdateActionChip(
    text: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val primaryColor = MiuixTheme.colorScheme.primary
    val bgColor = when {
        primary && enabled -> primaryColor
        primary -> primaryColor.copy(alpha = 0.45f)
        enabled -> MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        else -> MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    }
    val fgColor = when {
        primary -> Color.White
        enabled -> MiuixTheme.colorScheme.onSurface
        else -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BridgeServerUpdateSection(
    store: AppStore,
    connectedSession: BridgeSessionState.Connected?,
    state: BridgeServerUpdateUiState,
    onRequestApplyConfirm: () -> Unit,
    onOpenLog: (String?) -> Unit,
    onManualReconnect: () -> Unit,
) {
    val context = LocalContext.current
    val info = state.info
    val isLegacyUnsupported = !state.supported &&
        info == null &&
        !state.isUpdateInFlight &&
        !state.isAwaitingReconnectAfterRestart

    SectionGroup(title = "服务端版本与更新") {
        if (isLegacyUnsupported) {
            val legacyVersion = connectedSession?.let {
                formatBridgeVersionLabel(it.bridgeVersion, it.shortSha)
            }.orEmpty()
            val protocolLabel = connectedSession?.protocolVersion.orEmpty()
            val sysInfo = connectedSession?.account?.sysInfo.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (legacyVersion.isNotEmpty()) "当前版本 $legacyVersion" else "Bifröst 服务端",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    ServerUpdateStatusPill(
                        text = "旧版服务端",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                val metaParts = buildList {
                    if (protocolLabel.isNotEmpty()) add("协议 $protocolLabel")
                    if (sysInfo.isNotEmpty()) add(sysInfo)
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                Text(
                    text = "当前连接的 Bifröst 版本暂不支持远程一键更新，请手动前往 GitHub 仓库升级至最新版本以启用自动检测与安全一键更新。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BridgeServerUpdateActionChip(
                        text = "打开 GitHub 仓库",
                        primary = true,
                        onClick = { openExternalUrl(context, BIFROST_GITHUB_REPO_URL) },
                    )
                    BridgeServerUpdateActionChip(
                        text = "复制仓库地址",
                        onClick = {
                            copyServerUpdateText(
                                context = context,
                                label = "Bifröst GitHub",
                                text = BIFROST_GITHUB_REPO_URL,
                                toastMessage = "已复制 GitHub 仓库地址",
                            )
                        },
                    )
                }
            }
            return@SectionGroup
        }

        if (info == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.isLoadingInfo || state.isUpdateInFlight || state.isAwaitingReconnectAfterRestart) {
                        MediaLoadingSpinner(
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = state.statusSummaryText,
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.isAwaitingReconnectAfterRestart && state.reconnectTimedOut) {
                    BridgeServerUpdateActionChip(
                        text = "立即重连",
                        primary = true,
                        onClick = onManualReconnect,
                    )
                } else if (!state.isLoadingInfo && state.transientError.isNotBlank()) {
                    BridgeServerUpdateActionChip(
                        text = "重试获取",
                        primary = true,
                        onClick = { store.refreshServerUpdateInfo() },
                    )
                }
            }
            return@SectionGroup
        }

        val current = info.current
        val deployment = info.deployment
        val config = info.config
        val check = info.check
        val job = info.job
        val isBusy = state.isUpdateInFlight || state.isAwaitingReconnectAfterRestart
        val controlsEnabled = !isBusy && !state.isSavingConfig && store.isBridgeConnected
        val repoUrl = resolveBifrostRepoUrl(deployment.repo)

        // 1) 版本与部署信息概览卡片
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val versionTitle = current.displayLabel.ifBlank {
                    connectedSession?.let { formatBridgeVersionLabel(it.bridgeVersion, it.shortSha) }.orEmpty()
                        .ifBlank { "Bifröst 服务端" }
                }
                Text(
                    text = versionTitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                when {
                    state.isAwaitingReconnectAfterRestart -> ServerUpdateStatusPill(
                        text = if (state.reconnectTimedOut) "重连超时" else "重启验证中",
                        color = if (state.reconnectTimedOut) Color(0xFFD97706) else MiuixTheme.colorScheme.primary,
                    )
                    state.isUpdateInFlight -> ServerUpdateStatusPill(
                        text = "更新中",
                        color = MiuixTheme.colorScheme.primary,
                    )
                    job.phase == BridgeUpdatePhase.ROLLED_BACK -> ServerUpdateStatusPill(
                        text = "已自动回滚",
                        color = Color(0xFFD97706),
                    )
                    job.phase == BridgeUpdatePhase.FAILED -> ServerUpdateStatusPill(
                        text = "更新失败",
                        color = Color(0xFFDC2626),
                    )
                    state.isCheckingEffective -> ServerUpdateStatusPill(
                        text = "检查中",
                        color = MiuixTheme.colorScheme.primary,
                    )
                    check.hasUpdate -> ServerUpdateStatusPill(
                        text = "有新版本",
                        color = UPDATE_ALERT_BADGE_COLOR,
                    )
                    job.phase == BridgeUpdatePhase.SUCCEEDED -> ServerUpdateStatusPill(
                        text = "已更新",
                        color = Color(0xFF16A34A),
                    )
                    check.lastCheckedAt > 0L && check.error.isBlank() -> ServerUpdateStatusPill(
                        text = "已是最新",
                        color = Color(0xFF16A34A),
                    )
                }
            }

            val branchAndProtocol = buildList {
                if (current.branch.isNotBlank()) add("分支 ${current.branch}")
                if (current.protocolVersion.isNotBlank()) add("协议 ${current.protocolVersion}")
            }
            if (branchAndProtocol.isNotEmpty()) {
                Text(
                    text = branchAndProtocol.joinToString(" · "),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "部署方式：${deployment.effectiveModeLabel} · ${deployment.supervisorDisplayLabel}",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                val envText = buildList {
                    if (deployment.platform.isNotBlank()) add(deployment.platform)
                    if (deployment.nodeVersion.isNotBlank()) add("Node ${deployment.nodeVersion}")
                }.joinToString(" · ")
                if (envText.isNotEmpty()) {
                    Text(
                        text = "运行环境：$envText",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                val repoLabel = deployment.repo.ifBlank { "7yunluo/Hikaria-Bifrost" }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "GitHub：$repoLabel",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { openExternalUrl(context, repoUrl) },
                    )
                }
            }

            // 2) 更新中 / 重启等待进度卡片
            if (isBusy) {
                val fraction = job.progressFraction
                val phaseLabel = state.effectivePhase.label
                val pctText = if (job.progress in 1..100 && !state.isAwaitingReconnectAfterRestart) {
                    "${job.progress}%"
                } else {
                    ""
                }
                val accentColor = if (state.reconnectTimedOut) Color(0xFFD97706) else MiuixTheme.colorScheme.primary
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.09f))
                        .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MediaLoadingSpinner(
                            progress = if (state.isAwaitingReconnectAfterRestart) null else fraction,
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            showBackdrop = false,
                            ringColor = accentColor,
                            trackColor = accentColor.copy(alpha = 0.2f),
                        )
                        Text(
                            text = if (pctText.isNotEmpty()) "$phaseLabel ($pctText)" else phaseLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    if (state.isAwaitingReconnectAfterRestart) {
                                        0.85f
                                    } else {
                                        fraction ?: 0.25f
                                    },
                                )
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accentColor),
                        )
                    }
                    Text(
                        text = state.statusSummaryText,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "安全保护已启用：若新版本启动或健康检查失败，将自动回滚至原可用版本。",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    if (state.isAwaitingReconnectAfterRestart && state.reconnectTimedOut) {
                        BridgeServerUpdateActionChip(
                            text = "立即重连",
                            primary = true,
                            onClick = onManualReconnect,
                        )
                    }
                }
            }

            // 3) 终端结果卡片（成功 / 自动回滚 / 失败）
            if (!isBusy && job.isTerminal) {
                val (bannerColor, bannerTitle, bannerDetail) = when (job.phase) {
                    BridgeUpdatePhase.SUCCEEDED -> Triple(
                        Color(0xFF16A34A),
                        "服务端更新成功",
                        job.message.ifBlank {
                            val ver = current.displayLabel.ifBlank { job.targetDisplayLabel }
                            if (ver.isNotEmpty()) "Bifröst 已安全升级至 $ver 并通过健康验证。" else "Bifröst 已完成更新并通过健康验证。"
                        },
                    )
                    BridgeUpdatePhase.ROLLED_BACK -> Triple(
                        Color(0xFFD97706),
                        "更新未通过验证，已自动回滚至原版本",
                        buildString {
                            val prev = current.displayLabel.ifBlank { job.previousDisplayLabel }
                            if (prev.isNotEmpty()) {
                                append("新版本健康检查未通过，已自动回滚并恢复运行原工作版本（")
                                append(prev)
                                append("）。")
                            } else {
                                append("新版本健康检查未通过，已自动回滚至原工作版本。")
                            }
                            if (job.error.isNotBlank()) {
                                append("\n失败原因：")
                                append(job.error)
                            }
                        },
                    )
                    BridgeUpdatePhase.FAILED -> Triple(
                        Color(0xFFDC2626),
                        "更新失败（当前运行版本未受影响）",
                        buildString {
                            append("更新在切换前已安全中止，正在运行的 Bifröst 服务未受影响。")
                            val errDetail = job.error.ifBlank { job.message }
                            if (errDetail.isNotBlank()) {
                                append("\n原因：")
                                append(errDetail)
                            }
                        },
                    )
                    else -> Triple(MiuixTheme.colorScheme.primary, job.phase.label, job.message)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerColor.copy(alpha = 0.10f))
                        .border(1.dp, bannerColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = bannerTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = bannerColor,
                    )
                    Text(
                        text = bannerDetail,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    if (job.logAvailable) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BridgeServerUpdateActionChip(
                                text = "查看更新日志",
                                enabled = store.isBridgeConnected,
                                onClick = { onOpenLog(job.updateId.takeIf { it.isNotBlank() }) },
                            )
                        }
                    }
                }
            }

            // 4) 临时错误提示
            if (state.transientError.isNotBlank() && !isBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFDC2626).copy(alpha = 0.10f))
                        .border(1.dp, Color(0xFFDC2626).copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.transientError,
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "关闭",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.clickable { store.clearServerUpdateFeedback() },
                    )
                }
            }

            // 5) 发现可用更新详情卡片
            if (check.hasUpdate && !isBusy) {
                val targetLabel = check.targetDisplayLabel.ifBlank { check.latestVersion.ifBlank { "最新版本" } }
                val aheadBy = check.aheadBy
                val publishedLabel = formatBridgeUpdateEpochMillis(check.publishedAtMs)
                    .ifBlank { check.publishedAt.trim() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.07f))
                        .border(1.dp, MiuixTheme.colorScheme.primary.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "可更新至 $targetLabel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (aheadBy != null && aheadBy > 0) {
                            ServerUpdateStatusPill(
                                text = "领先 $aheadBy 个提交",
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                    val metaLine = buildList {
                        if (check.sourceType != BridgeUpdateSourceType.NONE && check.sourceType.label.isNotBlank()) {
                            add(check.sourceType.label)
                        }
                        if (check.latestBranch.isNotBlank()) add("分支 ${check.latestBranch}")
                        if (publishedLabel.isNotEmpty()) add(publishedLabel)
                    }.joinToString(" · ")
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    if (check.migrationWarning.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFD97706).copy(alpha = 0.14f))
                                .border(1.dp, Color(0xFFD97706).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "迁移注意事项",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD97706),
                            )
                            Text(
                                text = check.migrationWarning,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (check.releaseNotes.isNotBlank()) {
                        Text(
                            text = check.releaseNotes.trim(),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (check.commits.isNotEmpty()) {
                        Text(
                            text = "近期提交",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            check.commits.take(6).forEach { commit ->
                                val authorPart = commit.author.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                Text(
                                    text = "• ${commit.effectiveShortSha} ${commit.titleLine}$authorPart",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (info.canApplyNow) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BridgeServerUpdateActionChip(
                                text = "一键安全更新",
                                primary = true,
                                enabled = store.isBridgeConnected,
                                onClick = onRequestApplyConfirm,
                            )
                            val releaseUrl = check.releaseUrl.ifBlank { repoUrl }
                            BridgeServerUpdateActionChip(
                                text = "查看 GitHub",
                                onClick = { openExternalUrl(context, releaseUrl) },
                            )
                        }
                    } else {
                        val reason = info.effectiveCantUpdateReason
                        if (reason.isNotBlank()) {
                            Text(
                                text = reason,
                                fontSize = 12.sp,
                                color = Color(0xFFD97706),
                            )
                        }
                        if (deployment.manualUpdateHint.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = deployment.manualUpdateHint,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (deployment.manualUpdateHint.isNotBlank()) {
                                BridgeServerUpdateActionChip(
                                    text = "复制安全更新命令",
                                    primary = true,
                                    onClick = {
                                        copyServerUpdateText(
                                            context = context,
                                            label = "Bifröst 更新命令",
                                            text = deployment.manualUpdateHint,
                                            toastMessage = "已复制手动更新命令",
                                        )
                                    },
                                )
                            }
                            val releaseUrl = check.releaseUrl.ifBlank { repoUrl }
                            BridgeServerUpdateActionChip(
                                text = "查看 GitHub",
                                onClick = { openExternalUrl(context, releaseUrl) },
                            )
                        }
                    }
                }
            } else if (!isBusy && (!deployment.canSelfUpdate || !config.allowRemoteApply)) {
                val reason = info.effectiveCantUpdateReason
                if (reason.isNotBlank() || deployment.manualUpdateHint.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (reason.isNotBlank()) {
                            Text(
                                text = reason,
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        if (deployment.manualUpdateHint.isNotBlank()) {
                            Text(
                                text = deployment.manualUpdateHint,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            BridgeServerUpdateActionChip(
                                text = "复制更新命令",
                                onClick = {
                                    copyServerUpdateText(
                                        context = context,
                                        label = "Bifröst 更新命令",
                                        text = deployment.manualUpdateHint,
                                        toastMessage = "已复制手动更新命令",
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        // 6) 检查更新操作行
        GroupDivider()
        val lastCheckedLabel = formatBridgeUpdateEpochMillis(check.lastCheckedAt)
        val checkSummary = buildString {
            append(state.statusSummaryText)
            if (lastCheckedLabel.isNotEmpty() && !state.isCheckingEffective && !isBusy) {
                append(" · 上次检查 ")
                append(lastCheckedLabel)
            }
        }
        BasicComponent(
            title = "立即检查更新",
            summary = checkSummary,
            startAction = { SettingIcon(MiuixIcons.Refresh) },
            endActions = {
                if (state.isCheckingEffective) {
                    MediaLoadingSpinner(
                        size = 18.dp,
                        strokeWidth = 2.dp,
                        showBackdrop = false,
                        ringColor = MiuixTheme.colorScheme.primary,
                    )
                } else {
                    ValueText("检查")
                }
            },
            onClick = {
                if (!state.isCheckingEffective && !isBusy && store.isBridgeConnected) {
                    store.checkServerUpdate(force = true)
                }
            },
        )

        // 7) 服务端自动更新检查配置
        GroupDivider()
        GlassSwitchPreference(
            title = "自动检测服务端更新",
            summary = "由 Bifröst 后台定期检查 GitHub 最新版本并推送通知（跨端共享）",
            startAction = { SettingIcon(MiuixIcons.Refresh) },
            checked = config.autoCheckEnabled,
            enabled = controlsEnabled,
            onCheckedChange = { enabled ->
                if (controlsEnabled) {
                    store.saveServerUpdateConfig(autoCheckEnabled = enabled)
                }
            },
        )

        GroupDivider()
        val effectiveIntervalMinutes = config.effectiveIntervalMinutes
        val intervalOptions = remember(effectiveIntervalMinutes) {
            if (effectiveIntervalMinutes in SERVER_UPDATE_INTERVAL_MINUTE_OPTIONS) {
                SERVER_UPDATE_INTERVAL_MINUTE_OPTIONS
            } else {
                (SERVER_UPDATE_INTERVAL_MINUTE_OPTIONS + effectiveIntervalMinutes).sorted()
            }
        }
        val intervalLabels = remember(intervalOptions) {
            intervalOptions.map { minutes -> "每 ${formatBridgeUpdateInterval(minutes)}" }
        }
        val selectedIntervalIdx = intervalOptions.indexOf(effectiveIntervalMinutes).coerceAtLeast(0)
        OverlayDropdownPreference(
            items = intervalLabels,
            selectedIndex = selectedIntervalIdx,
            title = "自动检测频率",
            summary = intervalLabels.getOrElse(selectedIntervalIdx) {
                "每 ${formatBridgeUpdateInterval(effectiveIntervalMinutes)}"
            },
            startAction = { SettingIcon(MiuixIcons.Tune) },
            enabled = controlsEnabled,
            onSelectedIndexChange = { idx ->
                val chosen = intervalOptions.getOrNull(idx)
                if (controlsEnabled && chosen != null && chosen != effectiveIntervalMinutes) {
                    store.saveServerUpdateConfig(checkIntervalMinutes = chosen)
                }
            },
        )

        GroupDivider()
        val channelLabels = remember { SERVER_UPDATE_CHANNEL_OPTIONS.map { it.second } }
        val selectedChannelIdx = SERVER_UPDATE_CHANNEL_OPTIONS
            .indexOfFirst { it.first == config.channel }
            .coerceAtLeast(0)
        OverlayDropdownPreference(
            items = channelLabels,
            selectedIndex = selectedChannelIdx,
            title = "更新通道",
            summary = config.channel.label,
            startAction = { SettingIcon(MiuixIcons.CloudFill) },
            enabled = controlsEnabled,
            onSelectedIndexChange = { idx ->
                val chosen = SERVER_UPDATE_CHANNEL_OPTIONS.getOrNull(idx)?.first
                if (controlsEnabled && chosen != null && chosen != config.channel) {
                    store.saveServerUpdateConfig(channel = chosen)
                }
            },
        )

        if (!job.isTerminal && job.logAvailable && !isBusy) {
            GroupDivider()
            BasicComponent(
                title = "查看最近更新日志",
                summary = "查看服务端最近一次自更新执行与校验记录",
                startAction = { SettingIcon(MiuixIcons.File) },
                endActions = { ValueText("查看") },
                onClick = {
                    if (store.isBridgeConnected) {
                        onOpenLog(job.updateId.takeIf { it.isNotBlank() })
                    }
                },
            )
        }
    }
}

@Composable
private fun BridgeServerUpdateConfirmDialog(
    info: BridgeServerUpdateInfo,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val currentLabel = info.current.displayLabel.ifBlank { "当前版本" }
    val targetLabel = info.check.targetDisplayLabel.ifBlank { info.check.latestVersion.ifBlank { "最新版本" } }
    CenteredDialog(
        show = true,
        title = "确认更新 Bifröst 服务端",
        summary = "$currentLabel → $targetLabel",
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(
                text = "开始安全更新",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onConfirm,
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "部署方式：${info.deployment.effectiveModeLabel}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = "进程管理：${info.deployment.supervisorDisplayLabel}",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
                val sourceLabel = info.check.sourceType
                    .takeIf { it != BridgeUpdateSourceType.NONE && it.label.isNotBlank() }
                    ?.label
                    .orEmpty()
                if (sourceLabel.isNotEmpty()) {
                    val sourceMeta = buildList {
                        add(sourceLabel)
                        if (info.check.latestBranch.isNotBlank()) add("分支 ${info.check.latestBranch}")
                    }.joinToString(" · ")
                    Text(
                        text = "更新来源：$sourceMeta",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }

            if (info.check.migrationWarning.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFD97706).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFFD97706).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "迁移提醒",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFD97706),
                    )
                    Text(
                        text = info.check.migrationWarning,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }

            if (info.check.releaseNotes.isNotBlank() || info.check.commits.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "更新内容摘要",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    if (info.check.releaseNotes.isNotBlank()) {
                        Text(
                            text = info.check.releaseNotes.trim(),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    info.check.commits.take(5).forEach { commit ->
                        Text(
                            text = "• ${commit.effectiveShortSha} ${commit.titleLine}",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF16A34A).copy(alpha = 0.09f))
                    .border(1.dp, Color(0xFF16A34A).copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "事务级安全更新保障",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF16A34A),
                )
                val safetyCopy = if (info.deployment.mode == BridgeDeploymentMode.PREBUILT_BUNDLE) {
                    "• 先下载预编译产物并完成 SHA-256 校验、安全解压与 --verify-only 干跑校验，失败前绝不触碰运行中的服务。\n" +
                        "• 切换前自动备份当前版本产物、配置与数据库。\n" +
                        "• 重启期间会短暂断开连接并自动重连；若新版本健康检查失败，将自动回滚至原可用版本。"
                } else {
                    "• 先在隔离工作区完成构建与冒烟测试，失败前绝不触碰运行中的服务。\n" +
                        "• 切换前自动备份当前版本产物、配置与数据库。\n" +
                        "• 重启期间会短暂断开连接并自动重连；若新版本健康检查失败，将自动回滚至原可用版本。"
                }
                Text(
                    text = safetyCopy,
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun BridgeServerUpdateLogDialog(
    store: AppStore,
    updateId: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var logResult by remember { mutableStateOf<BridgeServerUpdateLog?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableStateOf(0) }

    LaunchedEffect(updateId, reloadNonce) {
        isLoading = true
        errorMessage = null
        val res = store.fetchServerUpdateLog(updateId = updateId, maxLines = 200)
        res.onSuccess { fetched ->
            logResult = fetched
            isLoading = false
        }.onFailure { err ->
            errorMessage = err.message ?: "获取更新日志失败"
            isLoading = false
        }
    }

    val loadedLog = logResult
    val logContent = loadedLog?.log.orEmpty()
    CenteredDialog(
        show = true,
        title = "服务端更新日志",
        summary = loadedLog?.updateId?.takeIf { it.isNotBlank() }?.let { "任务 ID：$it" }
            ?: updateId?.takeIf { it.isNotBlank() }?.let { "任务 ID：$it" },
        onDismissRequest = onDismiss,
        scrollableBody = false,
        footer = {
            if (logContent.isNotBlank()) {
                TextButton(
                    text = "复制日志",
                    onClick = {
                        copyServerUpdateText(
                            context = context,
                            label = "Bifröst 更新日志",
                            text = logContent,
                            toastMessage = "已复制更新日志",
                        )
                    },
                )
            }
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MediaLoadingSpinner(
                        size = 20.dp,
                        strokeWidth = 2.dp,
                        showBackdrop = false,
                        ringColor = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "正在加载更新日志…",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            }
            errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = errorMessage ?: "获取更新日志失败",
                        fontSize = 13.sp,
                        color = Color(0xFFDC2626),
                    )
                    BridgeServerUpdateActionChip(
                        text = "重新加载",
                        primary = true,
                        onClick = { reloadNonce++ },
                    )
                }
            }
            else -> {
                val logScroll = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 360.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(
                            1.dp,
                            MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
                            RoundedCornerShape(10.dp),
                        )
                        .verticalScroll(logScroll)
                        .padding(10.dp),
                ) {
                    Text(
                        text = logContent.ifBlank { "暂无更新日志内容" },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AndroidEndpointRadioDot(
    selected: Boolean,
) {
    val primary = MiuixTheme.colorScheme.primary
    val subtleBorder = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) primary else subtleBorder,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(primary),
            )
        }
    }
}

@Composable
private fun AndroidEndpointPillTag(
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
private fun AndroidEndpointLatencyPill(badge: BridgeEndpointLatencyBadge) {
    val primary = MiuixTheme.colorScheme.primary
    val muted = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val (fg, bg) = when (badge.status) {
        BridgeEndpointStatus.GOOD -> Color(0xFF16A34A) to Color(0xFF16A34A).copy(alpha = 0.12f)
        BridgeEndpointStatus.MODERATE -> Color(0xFFD97706) to Color(0xFFD97706).copy(alpha = 0.12f)
        BridgeEndpointStatus.SLOW -> Color(0xFFEA580C) to Color(0xFFEA580C).copy(alpha = 0.12f)
        BridgeEndpointStatus.UNREACHABLE -> Color(0xFFDC2626) to Color(0xFFDC2626).copy(alpha = 0.12f)
        BridgeEndpointStatus.PROBING -> primary to primary.copy(alpha = 0.10f)
        BridgeEndpointStatus.UNKNOWN -> muted to MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    AndroidEndpointPillTag(text = badge.label, color = fg, backgroundColor = bg)
}

@Composable
private fun AndroidEndpointAutoTile(
    selected: Boolean,
    activeEndpoint: String,
    onClick: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val bgColor = if (selected) {
        primary.copy(alpha = 0.09f)
    } else {
        MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val borderColor = if (selected) {
        primary.copy(alpha = 0.40f)
    } else {
        MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AndroidEndpointRadioDot(selected = selected)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "自动选择（延迟最低）",
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = if (selected && activeEndpoint.isNotBlank()) {
                    "当前自动使用 $activeEndpoint"
                } else {
                    "按实时延迟自动择优，不可达时顺延切换"
                },
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            AndroidEndpointPillTag(text = "自动", color = primary)
        }
    }
}

@Composable
private fun AndroidEndpointTile(
    url: String,
    showRadio: Boolean,
    selected: Boolean,
    isActive: Boolean,
    isConnecting: Boolean,
    latencyBadge: BridgeEndpointLatencyBadge,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val liveGreen = Color(0xFF16A34A)
    val bgColor = when {
        selected -> primary.copy(alpha = 0.09f)
        isActive -> liveGreen.copy(alpha = 0.06f)
        else -> MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val borderColor = when {
        selected -> primary.copy(alpha = 0.40f)
        isActive -> liveGreen.copy(alpha = 0.35f)
        else -> MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showRadio) {
            AndroidEndpointRadioDot(selected = selected)
        } else {
            val dotColor = when {
                isActive && !isConnecting -> liveGreen
                isConnecting -> primary
                latencyBadge.status == BridgeEndpointStatus.GOOD -> liveGreen
                latencyBadge.status == BridgeEndpointStatus.UNREACHABLE -> Color(0xFFDC2626)
                else -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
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
                fontSize = 14.sp,
                fontWeight = if (selected || isActive) FontWeight.Medium else FontWeight.Normal,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isActive || selected) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        AndroidEndpointPillTag(
                            text = if (isConnecting) "连接中" else "当前连接",
                            color = if (isConnecting) primary else liveGreen,
                        )
                    }
                    if (selected) {
                        AndroidEndpointPillTag(text = "已固定", color = primary)
                    }
                }
            }
        }

        AndroidEndpointLatencyPill(badge = latencyBadge)

        Icon(
            imageVector = MiuixIcons.Edit,
            contentDescription = "编辑地址",
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onEdit)
                .padding(5.dp),
        )
    }
}

@Composable
private fun BridgeEndpointEditDialog(
    initialUrl: String,
    isEditing: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> String?,
    onDelete: () -> Unit,
) {
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var errorText by remember(initialUrl) { mutableStateOf<String?>(null) }

    CenteredDialog(
        show = true,
        title = if (isEditing) "编辑连接地址" else "添加连接地址",
        summary = "支持多个使用同一私钥的 Bifröst 地址，系统会自动择优连接",
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            if (isEditing && canDelete) {
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFE53935)),
                    onClick = onDelete,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(
                text = if (isEditing) "保存" else "添加",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    val err = onSave(urlInput)
                    if (err != null) {
                        errorText = err
                    }
                },
            )
        },
    ) {
        TextField(
            value = urlInput,
            onValueChange = {
                urlInput = it
                errorText = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = "Bifröst 地址 (如 https://bifrost.example.com)",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        if (!errorText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = errorText.orEmpty(),
                fontSize = 12.sp,
                color = Color(0xFFE53935),
            )
        }
    }
}

@Composable
private fun BridgePrivateKeyDialog(
    initialKey: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val context = LocalContext.current
    var keyInput by remember(initialKey) { mutableStateOf(initialKey) }
    var showKey by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val normalizedKey = remember(keyInput) { Ed25519Auth.normalizePrivateKeyHex(keyInput) }
    val derivedPub = remember(normalizedKey) {
        if (Ed25519Auth.isValidPrivateKeyHex(normalizedKey)) Ed25519Auth.derivePublicKeyHex(normalizedKey) else ""
    }

    CenteredDialog(
        show = true,
        title = "配置 Ed25519 私钥",
        summary = "用于与 Bifröst 服务端建立安全鉴权连接",
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(
                text = if (showKey) "隐藏私钥" else "显示私钥",
                onClick = { showKey = !showKey },
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(text = "取消", onClick = onDismiss)
            TextButton(
                text = "保存",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    if (normalizedKey.isNotEmpty() && !Ed25519Auth.isValidPrivateKeyHex(normalizedKey)) {
                        errorText = "私钥格式无效，请输入 64 位十六进制 Ed25519 私钥（或留空清除）"
                        return@TextButton
                    }
                    errorText = null
                    onSave(normalizedKey)
                },
            )
        },
    ) {
        TextField(
            value = keyInput,
            onValueChange = {
                keyInput = it
                errorText = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = "Ed25519 私钥 (64 位 Hex)",
            useLabelAsPlaceholder = true,
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        )
        errorText?.let { err ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = err,
                fontSize = 11.5.sp,
                color = MiuixTheme.colorScheme.error,
            )
        }
        if (derivedPub.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "派生公钥（点击复制）：$derivedPub",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Ed25519 Public Key", derivedPub))
                        Toast.makeText(context, "已复制公钥", Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
fun ChatSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
    onOpenWallpaper: () -> Unit,
) {
    val prefs = store.prefsState
    val roundedFontSize = prefs.chatFontSizeSp.roundToInt()
    val effectiveMediaScale = sanitizeChatMediaPreviewScale(prefs.chatMediaPreviewScale)
    val mediaScalePercent = formatChatMediaPreviewScalePercent(effectiveMediaScale)
    val photoMaxWidthDp = (260f * effectiveMediaScale).roundToInt()
    val stickerMaxDimDp = (148f * effectiveMediaScale).roundToInt()

    SettingsSubPageScaffold(
        title = "聊天设置",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "chat_preview") {
            SectionGroup(title = "效果预览") {
                Box(modifier = Modifier.padding(12.dp)) {
                    ChatPreviewCard(
                        wallpaper = prefs.globalChatWallpaper,
                        fontSizeSp = prefs.chatFontSizeSp,
                        showMessageSeconds = prefs.showMessageSeconds,
                        textOptions = prefs.chatTextDisplayOptions,
                        animatedEmojiEnabled = prefs.animatedEmojiEnabled,
                    )
                }
            }
        }

        item(key = "chat_wallpaper_and_font") {
            SectionGroup(title = "聊天背景与显示大小") {
                val wpName = ChatWallpaperPresets.displayName(prefs.globalChatWallpaper)
                val customCount = prefs.roomChatWallpapers.size
                val wpSummary = if (customCount > 0) {
                    "当前全局：$wpName · 已为 $customCount 个会话单独设置"
                } else {
                    "当前全局：$wpName · 支持设置到单个或所有聊天"
                }
                ArrowPreference(
                    title = "聊天背景",
                    summary = wpSummary,
                    startAction = { SettingIcon(MiuixIcons.Image) },
                    endActions = { ValueText(wpName) },
                    onClick = onOpenWallpaper,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "深色模式自动压暗背景",
                    summary = "深色模式下自动压暗自定义聊天背景避免刺眼，浅色模式保持原样",
                    startAction = { SettingIcon(MiuixIcons.Theme) },
                    checked = prefs.dimChatWallpaperInDarkMode,
                    onCheckedChange = store::setDimChatWallpaperInDarkMode,
                )
                GroupDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "消息文字大小",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ValueText("$roundedFontSize sp")
                    }
                    Slider(
                        value = prefs.chatFontSizeSp,
                        onValueChange = { next -> store.setChatFontSizeSp(next.roundToInt().toFloat()) },
                        valueRange = MIN_CHAT_FONT_SIZE_SP..MAX_CHAT_FONT_SIZE_SP,
                        steps = (MAX_CHAT_FONT_SIZE_SP - MIN_CHAT_FONT_SIZE_SP).toInt() - 1,
                        colors = themeSliderColors(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "较小 (${MIN_CHAT_FONT_SIZE_SP.toInt()} sp)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        if (roundedFontSize != DEFAULT_CHAT_FONT_SIZE_SP.toInt()) {
                            Text(
                                text = "恢复默认 (${DEFAULT_CHAT_FONT_SIZE_SP.toInt()} sp)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { store.setChatFontSizeSp(DEFAULT_CHAT_FONT_SIZE_SP) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = "较大 (${MAX_CHAT_FONT_SIZE_SP.toInt()} sp)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
                GroupDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "图片与表情预览大小",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "单图上限 $photoMaxWidthDp dp · 表情上限 $stickerMaxDimDp dp，仅缩放聊天流中的图片与表情包贴图",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        ValueText("$mediaScalePercent%")
                    }
                    Slider(
                        value = effectiveMediaScale,
                        onValueChange = { next ->
                            store.setChatMediaPreviewScale(snapChatMediaPreviewScale(next))
                        },
                        valueRange = MIN_CHAT_MEDIA_PREVIEW_SCALE..MAX_CHAT_MEDIA_PREVIEW_SCALE,
                        steps = CHAT_MEDIA_PREVIEW_SCALE_STEPS,
                        colors = themeSliderColors(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "较小 (${formatChatMediaPreviewScalePercent(MIN_CHAT_MEDIA_PREVIEW_SCALE)}%)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        if (mediaScalePercent != 100) {
                            Text(
                                text = "恢复默认 (100%)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        store.setChatMediaPreviewScale(DEFAULT_CHAT_MEDIA_PREVIEW_SCALE)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = "较大 (${formatChatMediaPreviewScalePercent(MAX_CHAT_MEDIA_PREVIEW_SCALE)}%)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = 0.8.dp,
                                color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                            ),
                    ) {
                        ChatWallpaperBackground(
                            wallpaper = prefs.globalChatWallpaper,
                            fallbackColor = MiuixTheme.colorScheme.background,
                            modifier = Modifier.matchParentSize(),
                        )
                        ChatMediaPreviewSampleContent(
                            previewScale = effectiveMediaScale,
                            showMessageSeconds = prefs.showMessageSeconds,
                            isDark = LocalChatColors.current.isDark,
                        )
                    }
                }
            }
        }

        item(key = "chat_behavior") {
            SectionGroup(title = "交互与显示") {
                GlassSwitchPreference(
                    title = "对话中显示双方头像",
                    summary = "开启后在私聊与群聊中同时显示双方头像，关闭时仅群聊显示对方头像",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    checked = prefs.showSelfAvatarInChat,
                    onCheckedChange = store::setShowSelfAvatarInChat,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "消息时间显示秒",
                    summary = "开启后在聊天气泡与图片时间中显示秒数（如 17:22:32），关闭时仅显示时分（17:22）",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    checked = prefs.showMessageSeconds,
                    onCheckedChange = store::setShowMessageSeconds,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "回车键发送消息",
                    summary = "开启后按输入法或键盘回车直接发送消息（Shift+Enter 仍可换行）",
                    startAction = { SettingIcon(MiuixIcons.Send) },
                    checked = prefs.enterToSend,
                    onCheckedChange = store::setEnterToSend,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "Markdown 渲染",
                    summary = "自动识别并渲染聊天中的 Markdown（标题、粗体、代码、表格、流程图等），可在长按菜单切换原文",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    checked = prefs.markdownEnabled,
                    onCheckedChange = store::setMarkdownEnabled,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "输入框 Markdown 渲染",
                    summary = "开启后在聊天输入框中实时渲染 Markdown 格式并隐藏语法标记，关闭后显示原始文本",
                    startAction = { SettingIcon(MiuixIcons.Edit) },
                    checked = prefs.composerMarkdownEnabled,
                    onCheckedChange = store::setComposerMarkdownEnabled,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "动态emoji",
                    summary = "开启后聊天与回应中的 emoji 将以动态效果展示，单独发送 1~9 个 emoji 时无气泡放大播放",
                    startAction = { SettingIcon(MiuixIcons.Theme) },
                    checked = prefs.animatedEmojiEnabled,
                    onCheckedChange = store::setAnimatedEmojiEnabled,
                )
            }
        }

        item(key = "chat_input_and_text_processing") {
            var newBlockedWord by remember { mutableStateOf("") }
            SectionGroup(title = "输入与消息处理") {
                val draftSyncSummary = when {
                    !prefs.bridgeDraftSync -> "关闭后草稿仅保存在本地，不与其他设备同步"
                    !store.isBridgeConnected -> "开启后将通过 Bifröst 在多设备间同步私聊与群聊草稿（当前 Bifröst 未连接）"
                    !store.supportsBridgeDraftSync -> "开启后将通过 Bifröst 在多设备间同步私聊与群聊草稿（当前 Bifröst 暂不支持）"
                    else -> "开启后在私聊与群聊中输入的草稿将通过 Bifröst 跨设备实时同步"
                }
                GlassSwitchPreference(
                    title = "跨设备同步草稿",
                    summary = draftSyncSummary,
                    startAction = { SettingIcon(MiuixIcons.CloudFill) },
                    checked = prefs.bridgeDraftSync,
                    onCheckedChange = store::setBridgeDraftSyncEnabled,
                )
                if (prefs.bridgeDraftSync && store.isBridgeConnected && store.supportsBridgeDraftSync) {
                    GroupDivider()
                    BasicComponent(
                        title = "立即同步草稿",
                        summary = if (store.isSyncingDrafts) "正在与 Bifröst 同步草稿…" else "立即拉取并合并 Bifröst 云端草稿",
                        startAction = { SettingIcon(MiuixIcons.Refresh) },
                        endActions = {
                            ValueText(if (store.isSyncingDrafts) "同步中…" else "同步")
                        },
                        onClick = {
                            if (!store.isSyncingDrafts) {
                                store.syncDraftsWithBridge(manual = true)
                            }
                        },
                    )
                }
                GroupDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "输入框提示文本",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "自定义聊天输入框为空时显示的提示文字，留空则恢复默认“$DEFAULT_COMPOSER_PLACEHOLDER”",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                        if (prefs.composerPlaceholder.isNotEmpty()) {
                            TextButton(
                                text = "恢复默认",
                                onClick = { store.setComposerPlaceholder("") },
                            )
                        }
                    }
                    TextField(
                        value = prefs.composerPlaceholder,
                        onValueChange = { store.setComposerPlaceholder(it.take(MAX_COMPOSER_PLACEHOLDER_LENGTH)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = DEFAULT_COMPOSER_PLACEHOLDER,
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                }
                GroupDivider()
                GlassSwitchPreference(
                    title = "消息 Pangu 化",
                    summary = "按标准 Pangu 规则自动在中日韩文字与英文、数字及符号间补充空格（仅影响展示，默认关闭）",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    checked = prefs.panguEnabled,
                    onCheckedChange = store::setPanguEnabled,
                )
                GroupDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "屏蔽词",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "从聊天消息展示文字中直接削除已设置的词条（如屏蔽“可惜”后，“那真的很可惜了”会显示为“那真的很了”）",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextField(
                            value = newBlockedWord,
                            onValueChange = { newBlockedWord = it },
                            modifier = Modifier.weight(1f),
                            label = "输入要屏蔽的词条",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                        )
                        TextButton(
                            text = "添加",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (newBlockedWord.isNotBlank()) {
                                    store.addBlockedWord(newBlockedWord)
                                    newBlockedWord = ""
                                }
                            },
                        )
                    }
                    if (prefs.blockedWords.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "已添加 ${prefs.blockedWords.size} 个屏蔽词",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                            TextButton(
                                text = "清空全部",
                                onClick = store::clearBlockedWords,
                            )
                        }
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            prefs.blockedWords.forEach { word ->
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                        .border(0.75.dp, MiuixTheme.colorScheme.dividerLine, CircleShape)
                                        .clickable { store.removeBlockedWord(word) }
                                        .padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = word,
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Icon(
                                        imageVector = MiuixIcons.Close,
                                        contentDescription = "删除屏蔽词 $word",
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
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
fun AppearanceSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val prefs = store.prefsState
    val glassSupported = remember { isRuntimeShaderSupported() }
    val fontPickerState = rememberAppearanceFontPickerState(store = store)
    var sliderScale by remember { mutableFloatStateOf(prefs.uiScale) }
    LaunchedEffect(prefs.uiScale) {
        sliderScale = prefs.uiScale
    }
    val scalePercent = (sliderScale * 100f).roundToInt()

    SettingsSubPageScaffold(
        title = "外观与显示",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "theme_and_palette") {
            SectionGroup(title = "主题与配色") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "主题模式",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    SegmentedSelector(
                        options = ThemeMode.entries.map { it.label },
                        selectedIndex = ThemeMode.entries.indexOf(prefs.themeMode),
                        onSelect = { idx -> ThemeMode.entries.getOrNull(idx)?.let(store::setThemeMode) },
                    )
                }
                GroupDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "配色来源 (Material 3 TonalSpot)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    SegmentedSelector(
                        options = ColorSource.entries.map { it.label },
                        selectedIndex = ColorSource.entries.indexOf(prefs.colorSource),
                        onSelect = { idx -> ColorSource.entries.getOrNull(idx)?.let(store::setColorSource) },
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        maxItemsInEachRow = 6,
                    ) {
                        PaletteSeeds.presets.forEach { seed ->
                            val selected = prefs.colorSource == ColorSource.CUSTOM && prefs.seedColor == seed
                            PaletteSwatch(
                                seed = seed,
                                selected = selected,
                                onClick = { store.setSeedColor(seed) },
                            )
                        }
                    }
                }
                GroupDivider()
                GlassSwitchPreference(
                    title = "液态玻璃",
                    summary = if (glassSupported) "开启后启用实时折射液态玻璃；关闭后改为普通毛玻璃并保留顶底模糊淡出" else "当前设备不支持 RuntimeShader，已自动降级为实色界面",
                    startAction = { SettingIcon(MiuixIcons.Theme) },
                    checked = glassSupported && prefs.liquidGlassEnabled,
                    onCheckedChange = store::setLiquidGlassEnabled,
                    enabled = glassSupported,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "水滴动画效果",
                    summary = "开启后浮窗、面板与菜单采用水滴凝结与液桥吸附形变；关闭后切换为传统缩放淡入动效",
                    startAction = { SettingIcon(MiuixIcons.Theme) },
                    checked = prefs.dropletAnimationEnabled,
                    onCheckedChange = store::setDropletAnimationEnabled,
                )
            }
        }

        item(key = "ui_scale_group") {
            SectionGroup(
                title = "界面缩放",
                hint = "松手后生效",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "全局显示比例",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        ValueText("$scalePercent%")
                    }
                    Slider(
                        value = sliderScale,
                        onValueChange = { raw ->
                            val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
                            sliderScale = snapped
                        },
                        onValueChangeFinished = {
                            store.setUiScale(sliderScale)
                        },
                        valueRange = MIN_UI_SCALE..MAX_UI_SCALE,
                        steps = 6,
                        colors = themeSliderColors(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "紧凑 (85%)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        if ((prefs.uiScale * 100f).roundToInt() != 100) {
                            Text(
                                text = "恢复 100%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        sliderScale = DEFAULT_UI_SCALE
                                        store.setUiScale(DEFAULT_UI_SCALE)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = "放大 (120%)",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
            }
        }

        appearanceFontSettingsItems(
            store = store,
            state = fontPickerState,
        )
    }

    AppearanceFontDialogs(
        store = store,
        state = fontPickerState,
    )
}

@Composable
fun NotificationSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = store.prefsState
    val effectiveMode = store.effectiveNotificationMode
    var showModeDialog by remember { mutableStateOf(false) }
    var showPriorityDialog by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember { mutableStateOf(KeepAliveHelper.hasNotificationPermission(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = KeepAliveHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        store.markNotificationPermissionPrompted()
        hasNotificationPermission = KeepAliveHelper.hasNotificationPermission(context)
        store.onNotificationPermissionChanged(granted)
        if (!granted) {
            Toast.makeText(context, "未授予通知权限，可在系统设置中开启通知", Toast.LENGTH_SHORT).show()
        }
    }

    SettingsSubPageScaffold(
        title = "通知与声音",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "notif_general") {
            SectionGroup(title = "通知开关与权限") {
                GlassSwitchPreference(
                    title = "启用消息通知",
                    summary = "收到好友、群聊消息或系统验证请求时弹出系统通知",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    checked = prefs.notificationsEnabled,
                    onCheckedChange = { enabled ->
                        store.setNotificationsEnabled(enabled)
                        if (enabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KeepAliveHelper.hasPostNotificationRuntimePermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "系统通知权限",
                    summary = if (hasNotificationPermission) {
                        "已开启（支持新消息、@ 提醒与快捷回复）"
                    } else {
                        "未授予或已在系统设置关闭，点击前往开启"
                    },
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    endActions = { ValueText(if (hasNotificationPermission) "已开启" else "去开启") },
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KeepAliveHelper.hasPostNotificationRuntimePermission(context) &&
                            !prefs.hasPromptedNotificationPermission
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            KeepAliveHelper.launchSettingsIntent(
                                context,
                                KeepAliveHelper.createAppNotificationSettingsIntent(context),
                            )
                        }
                    },
                )
                GroupDivider()
                ArrowPreference(
                    title = "通知渠道与铃声设置",
                    summary = "前往系统设置调整新消息、@ 提醒与后台连接通知通道",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    onClick = {
                        KeepAliveHelper.launchSettingsIntent(
                            context,
                            KeepAliveHelper.createAppNotificationSettingsIntent(context),
                        )
                    },
                )
            }
        }

        item(key = "notif_rules") {
            SectionGroup(title = "提醒规则") {
                if (store.canSwitchNotificationMode) {
                    BasicComponent(
                        title = "通知模式",
                        summary = if (effectiveMode == NotificationMode.QQ_NATIVE) {
                            "按会话的 QQ 通知设置过滤提醒并支持群助手折叠"
                        } else {
                            "按 Icalingua 数值优先级与全局阈值过滤消息通知"
                        },
                        startAction = { SettingIcon(MiuixIcons.Tune) },
                        endActions = { ValueText(effectiveMode.label) },
                        onClick = { showModeDialog = true },
                    )
                    GroupDivider()
                }
                if (effectiveMode == NotificationMode.PRIORITY) {
                    val threshold = prefs.notifyPriority.coerceIn(1, 5)
                    BasicComponent(
                        title = "通知优先级",
                        summary = "大等于级别 $threshold 的会话会弹出消息通知",
                        startAction = { SettingIcon(MiuixIcons.Info) },
                        endActions = { ValueText("级别 $threshold") },
                        onClick = { showPriorityDialog = true },
                    )
                    GroupDivider()
                }
                if (store.canSyncNotificationSettings) {
                    BasicComponent(
                        title = "同步 QQ 通知设置",
                        summary = if (store.isSyncingNotificationSettings) {
                            "正在从 QQ 拉取群聊与私聊消息提醒设置…"
                        } else {
                            "从 QQ 拉取群聊与私聊的消息提醒、免打扰、群助手与屏蔽设置（新会话将自动同步）"
                        },
                        startAction = { SettingIcon(MiuixIcons.Refresh) },
                        endActions = {
                            ValueText(if (store.isSyncingNotificationSettings) "同步中" else "立即同步")
                        },
                        enabled = store.isBridgeConnected && !store.isSyncingNotificationSettings,
                        onClick = store::syncNotificationSettings,
                    )
                    GroupDivider()
                }
                GlassSwitchPreference(
                    title = "前台时提醒其他会话",
                    summary = "应用在前台打开时，仍为其他非当前聊天的会话弹出通知",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    checked = prefs.notifyWhenAppForegroundOtherRoom,
                    onCheckedChange = store::setNotifyWhenAppForegroundOtherRoom,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "屏蔽 @全体成员 提醒",
                    summary = "群聊触发 @全体成员 时不弹出强提醒",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    checked = prefs.disableAtAll,
                    onCheckedChange = store::setDisableAtAll,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "统计免打扰会话的未读",
                    summary = "关闭后，未读筛选、新消息提示条与未读角标仅统计当前开启通知的会话",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    checked = prefs.includeMutedInUnread,
                    onCheckedChange = store::setIncludeMutedInUnread,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "好友与群验证通知",
                    summary = "收到新的加好友或入群申请时发送系统通知",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    checked = prefs.notifySystemRequests,
                    onCheckedChange = store::setNotifySystemRequests,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "显示拉取消息提示",
                    summary = "从服务端拉取历史消息时弹出「开始拉取消息 / 已拉取 X 条消息」提示",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    checked = prefs.showFetchMessageToast,
                    onCheckedChange = store::setShowFetchMessageToast,
                )
            }
        }

        item(key = "notif_test") {
            SectionGroup(title = "诊断") {
                BasicComponent(
                    title = "发送测试通知",
                    summary = "立即发送一条测试消息，验证当前通知权限与弹窗是否正常",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    endActions = { ValueText("测试") },
                    onClick = {
                        val sent = BridgeNotificationManager.sendTestNotification(context)
                        if (sent) {
                            Toast.makeText(context, "已发送测试通知，请下拉通知栏查看", Toast.LENGTH_SHORT).show()
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KeepAliveHelper.hasPostNotificationRuntimePermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            Toast.makeText(context, "系统通知开关未开启，请前往系统设置授权", Toast.LENGTH_SHORT).show()
                            KeepAliveHelper.launchSettingsIntent(
                                context,
                                KeepAliveHelper.createAppNotificationSettingsIntent(context),
                            )
                        }
                    },
                )
            }
        }
    }

    CenteredDialog(
        show = showModeDialog,
        title = "选择通知模式",
        onDismissRequest = { showModeDialog = false },
        scrollableBody = true,
    ) {
        NotificationMode.entries.forEachIndexed { idx, mode ->
            if (idx > 0) GroupDivider()
            val selected = effectiveMode == mode
            BasicComponent(
                title = mode.label,
                summary = if (mode == NotificationMode.QQ_NATIVE) {
                    "按允许提醒 / 免打扰 / 群助手 / 屏蔽管理会话"
                } else {
                    "按 1–5 通知优先级与全局阈值过滤提醒"
                },
                endActions = {
                    if (selected) {
                        Icon(
                            imageVector = MiuixIcons.Ok,
                            contentDescription = "已选中",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                onClick = {
                    store.setNotificationMode(mode)
                    showModeDialog = false
                },
            )
        }
    }

    CenteredDialog(
        show = showPriorityDialog,
        title = "全局通知优先级",
        summary = "大等于所选优先级的会话会弹出通知",
        onDismissRequest = { showPriorityDialog = false },
        scrollableBody = true,
    ) {
        val current = prefs.notifyPriority.coerceIn(1, 5)
        (1..5).forEach { level ->
            if (level > 1) GroupDivider()
            BasicComponent(
                title = "级别 $level",
                endActions = {
                    if (current == level) {
                        Icon(
                            imageVector = MiuixIcons.Ok,
                            contentDescription = "已选中",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                onClick = {
                    store.setNotifyPriority(level)
                    showPriorityDialog = false
                },
            )
        }
    }
}

@Composable
fun FeatureSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val prefs = store.prefsState
    var showIgnoredChatsDialog by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(
        title = "更多功能",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "feature_enhancements") {
            SectionGroup(title = "消息增强") {
                GlassSwitchPreference(
                    title = "消息防撤回",
                    summary = "开启后保留被撤回的消息，并以虚线边框与已撤回提示标识",
                    startAction = { SettingIcon(MiuixIcons.Undo) },
                    checked = prefs.antiRecallEnabled,
                    onCheckedChange = store::setAntiRecallEnabled,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "过滤群名特殊表情",
                    summary = "自动清理群名称中的 QQ 表情占位符",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    checked = prefs.removeGroupEmotes,
                    onCheckedChange = store::setRemoveGroupEmotes,
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "自定义消息外显",
                    summary = "开启后，发送的图片与表情将以自定义文案作为对方会话列表与通知外显（留空则使用默认）",
                    startAction = { SettingIcon(MiuixIcons.Messages) },
                    checked = prefs.customMessageSummaryEnabled,
                    onCheckedChange = store::setCustomMessageSummaryEnabled,
                )
                if (prefs.customMessageSummaryEnabled) {
                    GroupDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "外显文案",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "图片与表情共用，留空则沿用 QQ 默认外显（[图片] / [动画表情]）",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                            if (prefs.customMessageSummary.isNotEmpty()) {
                                TextButton(
                                    text = "清空",
                                    onClick = { store.setCustomMessageSummary("") },
                                )
                            }
                        }
                        TextField(
                            value = prefs.customMessageSummary,
                            onValueChange = {
                                store.setCustomMessageSummary(
                                    it.take(BridgeJsonMapper.MAX_CUSTOM_MESSAGE_SUMMARY_LENGTH),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = "例如：[图片] 或 自定义外显",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                        )
                    }
                }
                GroupDivider()
                GlassSwitchPreference(
                    title = "Quote",
                    summary = "开启后可在消息弹出菜单与多选底栏中生成透明背景的 Quote 图片",
                    startAction = { SettingIcon(QuoteIcon) },
                    checked = prefs.quoteEnabled,
                    onCheckedChange = store::setQuoteEnabled,
                )
            }
        }

        item(key = "feature_interface") {
            SectionGroup(title = "界面与标题") {
                GlassSwitchPreference(
                    title = "主界面标题显示 Hikaria",
                    summary = "开启后主界面顶部标题将显示“Hikaria”而非“琉光”",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    checked = prefs.useHikariaMainTitle,
                    onCheckedChange = store::setUseHikariaMainTitle,
                )
            }
        }

        item(key = "privacy_chats") {
            SectionGroup(title = "会话管理") {
                ArrowPreference(
                    title = "已忽略的会话",
                    summary = if (store.ignoredChats.isNotEmpty()) "${store.ignoredChats.size} 个已忽略会话" else "管理或恢复已忽略的好友与群聊",
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    onClick = { showIgnoredChatsDialog = true },
                )
            }
        }
    }

    if (showIgnoredChatsDialog) {
        IgnoredChatsDialog(
            store = store,
            onDismiss = { showIgnoredChatsDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
    onOpenAiAssistant: () -> Unit = {},
) {
    val assistantProfile = store.aiAssistantProfile
    val bridgeSyncHint = if (store.isBridgeConnected && store.supportsBridgeAiAssistantSync) {
        "已通过 Bifröst 实时同步"
    } else {
        "连接 Bifröst 后自动跨端同步"
    }

    SettingsSubPageScaffold(
        title = "AI",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "ai_assistant_section") {
            SectionGroup(
                title = "内置 AI 助手",
                hint = if (assistantProfile.enabled) assistantProfile.name else "已关闭",
            ) {
                GlassSwitchPreference(
                    title = "启用内置 AI 助手（${assistantProfile.name}）",
                    summary = "全局开关 · 关闭后隐藏快捷入口与助手会话并暂停定时简报（$bridgeSyncHint）",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    checked = assistantProfile.enabled,
                    onCheckedChange = { enabled ->
                        store.setAiAssistantEnabled(enabled)
                    },
                )
                if (assistantProfile.enabled) {
                    GroupDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "开启后会在消息列表显示助手会话，也可以直接从这里打开",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                text = "打开助手",
                                onClick = onOpenAiAssistant,
                            )
                        }
                    }
                    GroupDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "消息显示模式",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AiAssistantDisplayStyle.entries.forEach { style ->
                                AndroidAiChip(
                                    label = style.label,
                                    selected = assistantProfile.displayStyle == style,
                                ) {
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
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    GroupDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "生成中发送消息",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AiFollowUpMode.entries.forEach { mode ->
                                AndroidAiChip(
                                    label = mode.label,
                                    selected = assistantProfile.followUpMode == mode,
                                ) {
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
                            fontSize = 11.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                }
            }
        }

        item(key = "ai_provider_config") {
            AndroidAiConfigSection(store = store)
        }

        item(key = "ai_web_search_config") {
            AndroidAiWebSearchSection(store = store)
        }

        if (assistantProfile.enabled) {
            item(key = "ai_tool_permissions") {
                SectionGroup(
                    title = "助手工具权限",
                    hint = "跨端同步",
                ) {
                    GlassSwitchPreference(
                        title = "查看会话列表",
                        summary = "允许 AI 助手检索你的好友与群聊名称以定位目标会话",
                        startAction = { SettingIcon(MiuixIcons.Messages) },
                        checked = assistantProfile.allowListChatsTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowListChatsTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "读取聊天记录原文",
                        summary = "允许 AI 助手在回答问题时读取指定会话的近期消息上下文",
                        startAction = { SettingIcon(MiuixIcons.File) },
                        checked = assistantProfile.allowReadMessagesTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowReadMessagesTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "调用消息总结引擎",
                        summary = "允许 AI 助手直接总结指定群聊/私聊或生成定时早晚报",
                        startAction = { SettingIcon(MiuixIcons.Tune) },
                        checked = assistantProfile.allowSummarizeTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowSummarizeTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "调用 AI 模糊检索",
                        summary = "允许 AI 助手跨会话检索历史聊天记录并返回消息跳转链接",
                        startAction = { SettingIcon(MiuixIcons.Info) },
                        checked = assistantProfile.allowSearchHistoryTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowSearchHistoryTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "工作区文件读写",
                        summary = "允许 AI 助手在隔离云端沙箱工作区内读取、整理、修改与打包文件",
                        startAction = { SettingIcon(MiuixIcons.CloudFill) },
                        checked = assistantProfile.allowWorkspaceFilesTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowWorkspaceFilesTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "工作区终端执行（Bash）",
                        summary = "允许 AI 助手在隔离工作区内使用专属 Bash 终端执行或组合执行命令（如 python3 / node / jq / ffmpeg）",
                        startAction = { SettingIcon(MiuixIcons.Tune) },
                        checked = assistantProfile.allowWorkspaceShellTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowWorkspaceShellTool = checked) }
                        },
                    )
                    GroupDivider()
                    GlassSwitchPreference(
                        title = "联网搜索与网页抓取",
                        summary = "允许 AI 助手调用已配置的联网搜索接口（v1/tools/search、v1/tools/fetch 等）检索实时信息",
                        startAction = { SettingIcon(MiuixIcons.CloudFill) },
                        checked = assistantProfile.allowWebSearchTool,
                        onCheckedChange = { checked ->
                            store.updateAiAssistantProfile { it.copy(allowWebSearchTool = checked) }
                        },
                    )
                    GroupDivider()
                    Text(
                        text = "更多个性化设置（头像、人设提示词、定时早晚报与隐私排除会话）可在 AI 助手会话详情中配置。",
                        fontSize = 11.5.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AndroidAiWebSearchSection(
    store: AppStore,
) {
    val context = LocalContext.current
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

    SectionGroup(title = "联网搜索技能", hint = hintText) {
        GlassSwitchPreference(
            title = "启用联网搜索与网页抓取",
            summary = "为所有已接入模型提供实时搜索与网页阅读能力，返回条数与是否读正文由 AI 按需自动决定（跨端同步 Bifröst）",
            startAction = { SettingIcon(MiuixIcons.CloudFill) },
            checked = savedWs.enabled,
            onCheckedChange = { checked ->
                store.setAiConfig(savedAiConfig.copy(webSearch = draft.copy(enabled = checked)).sanitized())
            },
        )
        if (savedWs.enabled) {
            GroupDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "搜索接口协议",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AiWebSearchFormat.entries.forEach { item ->
                        AndroidAiChip(label = item.label, selected = format == item) {
                            format = item
                            if (item != AiWebSearchFormat.TOOLS_SEARCH) {
                                useCustomUrl = true
                            }
                            testResult = null
                        }
                    }
                }

                if (format == AiWebSearchFormat.TOOLS_SEARCH) {
                    Text(
                        text = "服务来源（可直接复用上方提供商）",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AndroidAiChip(label = "跟随主力提供商", selected = !useCustomUrl && providerId.isEmpty()) {
                            useCustomUrl = false
                            providerId = ""
                            testResult = null
                        }
                        savedProviders.forEach { prov ->
                            AndroidAiChip(label = "复用 ${prov.displayName}", selected = !useCustomUrl && providerId == prov.id) {
                                useCustomUrl = false
                                providerId = prov.id
                                testResult = null
                            }
                        }
                        AndroidAiChip(label = "自定义地址", selected = useCustomUrl) {
                            useCustomUrl = true
                            testResult = null
                        }
                    }
                }

                if (useCustomUrl || format != AiWebSearchFormat.TOOLS_SEARCH) {
                    TextField(
                        value = searchEndpointUrl,
                        onValueChange = {
                            searchEndpointUrl = it
                            testResult = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = format.urlPlaceholder,
                        useLabelAsPlaceholder = true,
                        singleLine = true,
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
                        fontSize = 11.5.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }

                if (useCustomUrl || format != AiWebSearchFormat.TOOLS_SEARCH || apiKey.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "搜索接口 API Key（可选）",
                            fontSize = 12.5.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                        TextButton(
                            text = if (showKey) "隐藏" else "显示",
                            minHeight = 30.dp,
                            onClick = { showKey = !showKey },
                        )
                    }
                    TextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            testResult = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "填写搜索接口密钥（如 sk-... / tvly-...）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = if (testing) "测试中…" else "测试搜索",
                        enabled = !testing && resolvedSearchUrl != null,
                        minHeight = 36.dp,
                        onClick = {
                            testing = true
                            testResult = null
                            scope.launch {
                                val res = store.testAiWebSearch(draft)
                                testing = false
                                testResult = res
                            }
                        },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        text = if (isDirty) "保存搜索配置" else "已保存",
                        colors = if (isDirty) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                        enabled = isDirty,
                        minHeight = 36.dp,
                        onClick = {
                            store.setAiConfig(savedAiConfig.copy(webSearch = draft).sanitized())
                            Toast.makeText(context, "已保存联网搜索配置", Toast.LENGTH_SHORT).show()
                        },
                    )
                }

                testResult?.let { res ->
                    Text(
                        text = buildString {
                            append(res.message)
                            if (res.ok && res.topTitle.isNotBlank()) {
                                append(" · 首条：${res.topTitle.take(40)}")
                            }
                        },
                        fontSize = 12.sp,
                        color = if (res.ok) Color(0xFF16A34A) else Color(0xFFE53935),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AndroidAiConfigSection(
    store: AppStore,
) {
    val context = LocalContext.current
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

    var newModelId by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf("") }
    var newModelAlias by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf("") }
    var modelValidationError by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf<String?>(null) }
    var editingModelProfileId by remember(activeSavedProvider?.id, creatingProvider) { mutableStateOf<String?>(null) }
    var editingModelName by remember { mutableStateOf("") }
    var editingModelAlias by remember { mutableStateOf("") }

    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchModelsError by remember { mutableStateOf<String?>(null) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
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
        Toast.makeText(context, "已添加模型「${newProfile.displayName}」", Toast.LENGTH_SHORT).show()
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
            store.setAiConfig(savedAiConfig.copy(profiles = nextProfiles).sanitized())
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
        store.setAiConfig(baseConfig.copy(profiles = baseConfig.profiles + newProfile).sanitized())
    }

    val currentProviderTitle = if (creatingProvider || activeSavedProvider == null) {
        draftProvider.displayName.ifBlank { "当前提供商" }
    } else {
        activeSavedProvider.displayName
    }

    val configuredCount = savedProfiles.count { it.isConfigured }
    val hintText = when {
        configuredCount > 1 -> "${savedProviders.size} 个提供商 · $configuredCount 个模型"
        savedAiConfig.isConfigured -> savedAiConfig.resolveProfile(AiModelSlot.CHAT)?.displayName ?: "已配置"
        savedProviders.isNotEmpty() -> "${savedProviders.size} 个提供商 · 待添加模型"
        else -> "未配置"
    }

    SectionGroup(
        title = "AI 服务商与模型配置",
        hint = hintText,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (store.supportsBridgeAiRuntime) {
                    "纯自有接口（BYOK）。提供商与模型分离管理，同一接口只需填写一次地址与 API Key 即可复用多个模型；当前由 Bifröst 服务端 24×7 运行并跨端共享。"
                } else {
                    "纯自有接口（BYOK），API Key 仅保存在本机。先添加服务提供商，再在其下添加多个模型并分配到不同场景槽位。"
                },
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )

            // 1. 服务提供商选择
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "1. 服务提供商（API 地址与密钥）",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedProviders.forEach { provider ->
                        val count = savedProfiles.count { it.providerId == provider.id }
                        val label = if (count > 0) "${provider.displayName} ($count)" else provider.displayName
                        AndroidAiChip(label = label, selected = !creatingProvider && selectedProviderId == provider.id) {
                            creatingProvider = false
                            selectedProviderId = provider.id
                            providerValidationError = null
                            modelValidationError = null
                            fetchModelsError = null
                            fetchedModels = emptyList()
                            modelFilterQuery = ""
                            showModelPickerDialog = false
                            editingModelProfileId = null
                        }
                    }
                    AndroidAiChip(label = "+ 新增提供商", selected = creatingProvider) {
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
                        showModelPickerDialog = false
                        editingModelProfileId = null
                    }
                }
            }

            // 提供商编辑卡片
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "提供商名称（可选）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    TextField(
                        value = providerName,
                        onValueChange = {
                            providerName = it
                            providerValidationError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "例如 OpenAI / DeepSeek / 中转站 A",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "接口格式",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    SegmentedSelector(
                        options = AiApiFormat.entries.map { it.label },
                        selectedIndex = AiApiFormat.entries.indexOf(apiFormat),
                        onSelect = { idx ->
                            AiApiFormat.entries.getOrNull(idx)?.let { fmt ->
                                apiFormat = fmt
                                providerValidationError = null
                                fetchModelsError = null
                            }
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "API 地址",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    TextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            providerValidationError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = apiFormat.urlPlaceholder,
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    if (baseUrl.isNotBlank()) {
                        val isValidUrl = resolvedEndpoint != null
                        Text(
                            text = if (isValidUrl) "请求地址：$resolvedEndpoint" else "API 地址格式无效，请检查协议与域名",
                            fontSize = 11.5.sp,
                            color = if (isValidUrl) {
                                MiuixTheme.colorScheme.onBackgroundVariant
                            } else {
                                Color(0xFFE53935)
                            },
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
                        Text(
                            text = "API Key",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (showApiKey) "隐藏" else "显示",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showApiKey = !showApiKey }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    TextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            providerValidationError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "填写 API Key（本地 Ollama 可留空）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                }

                providerValidationError?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = Color(0xFFE53935))
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!creatingProvider && activeSavedProvider != null) {
                        TextButton(
                            text = if (savedProviders.size > 1) "删除提供商" else "清空全部",
                            minHeight = 36.dp,
                            onClick = {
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
                                val msg = when {
                                    remainingProviders.isEmpty() -> "已清空 AI 配置"
                                    removedCount > 0 -> "已删除提供商及其 $removedCount 个模型"
                                    else -> "已删除提供商"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                    TextButton(
                        text = if (creatingProvider) "添加提供商" else if (providerIsDirty) "保存提供商" else "已保存",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = providerIsDirty && draftProvider.isConfigured,
                        minHeight = 36.dp,
                        onClick = {
                            persistCurrentProvider { nextConfig, savedProvider ->
                                store.setAiConfig(nextConfig)
                                val count = nextConfig.profiles.count { it.providerId == savedProvider.id }
                                val hint = if (count > 0) "（已同步 $count 个模型）" else ""
                                Toast.makeText(context, "已保存提供商「${savedProvider.displayName}」$hint", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            // 2. 当前提供商下的模型
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "2. 「$currentProviderTitle」下的模型",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isFetchingModels) "获取中…" else "获取模型列表",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (!isFetchingModels && draftProvider.isConfigured) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isFetchingModels && draftProvider.isConfigured) {
                                isFetchingModels = true
                                fetchModelsError = null
                                scope.launch {
                                    val res = store.fetchAiModelList(draftProvider.toModelConfig())
                                    isFetchingModels = false
                                    res.fold(
                                        onSuccess = { list ->
                                            fetchedModels = list
                                            modelFilterQuery = ""
                                            showModelPickerDialog = true
                                        },
                                        onFailure = { err ->
                                            fetchModelsError = err.message ?: "获取模型列表失败"
                                        },
                                    )
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                if (providerModels.isEmpty()) {
                    Text(
                        text = "该提供商下暂无模型。可直接输入模型名称添加，或点右上角「获取模型列表」一键勾选多个模型。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (isEditingThis) {
                                    TextField(
                                        value = editingModelName,
                                        onValueChange = { editingModelName = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = "模型 ID",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                    )
                                    TextField(
                                        value = editingModelAlias,
                                        onValueChange = { editingModelAlias = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = "显示别名（可选）",
                                        useLabelAsPlaceholder = true,
                                        singleLine = true,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            text = "保存",
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                            enabled = editingModelName.isNotBlank(),
                                            minHeight = 32.dp,
                                            onClick = {
                                                val cleanM = editingModelName.trim()
                                                val updated = prof.copy(
                                                    name = editingModelAlias.trim().ifEmpty { cleanM },
                                                    model = cleanM,
                                                    config = prof.config.copy(model = cleanM),
                                                )
                                                store.setAiConfig(
                                                    savedAiConfig.copy(
                                                        profiles = savedProfiles.map { if (it.id == prof.id) updated else it },
                                                    ).sanitized(),
                                                )
                                                editingModelProfileId = null
                                                testResultByProfileId = testResultByProfileId - prof.id
                                            },
                                        )
                                        TextButton(
                                            text = "取消",
                                            minHeight = 32.dp,
                                            onClick = { editingModelProfileId = null },
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Text(
                                                    text = prof.displayName,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                slotTags.forEach { tag ->
                                                    Text(
                                                        text = tag,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MiuixTheme.colorScheme.primary,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                            if (prof.displayName != prof.effectiveModel) {
                                                Text(
                                                    text = prof.effectiveModel,
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TextButton(
                                            text = if (isTestingThis) "测试中…" else "测试连接",
                                            enabled = !isTestingThis && prof.isConfigured,
                                            minHeight = 32.dp,
                                            onClick = {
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
                                            },
                                        )
                                        TextButton(
                                            text = "编辑",
                                            minHeight = 32.dp,
                                            onClick = {
                                                editingModelProfileId = prof.id
                                                editingModelName = prof.effectiveModel
                                                editingModelAlias = if (prof.name == prof.effectiveModel) "" else prof.name
                                            },
                                        )
                                        TextButton(
                                            text = "删除",
                                            minHeight = 32.dp,
                                            onClick = {
                                                store.setAiConfig(
                                                    savedAiConfig.copy(
                                                        profiles = savedProfiles.filterNot { it.id == prof.id },
                                                    ).sanitized(),
                                                )
                                                testResultByProfileId = testResultByProfileId - prof.id
                                                Toast.makeText(context, "已删除模型「${prof.displayName}」", Toast.LENGTH_SHORT).show()
                                            },
                                        )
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
                                        fontSize = 11.5.sp,
                                        color = if (res.ok) Color(0xFF16A34A) else Color(0xFFE53935),
                                    )
                                }
                            }
                        }
                    }
                }

                // 快捷新增模型输入
                TextField(
                    value = newModelId,
                    onValueChange = {
                        newModelId = it
                        modelValidationError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = apiFormat.modelPlaceholder,
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = newModelAlias,
                        onValueChange = { newModelAlias = it },
                        modifier = Modifier.weight(1f),
                        label = "显示别名（可选）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                    )
                    TextButton(
                        text = "添加模型",
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        enabled = newModelId.isNotBlank() && draftProvider.isConfigured,
                        minHeight = 36.dp,
                        onClick = { addModelToCurrentProvider(newModelId, newModelAlias) },
                    )
                }

                modelValidationError?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = Color(0xFFE53935))
                }
                fetchModelsError?.let { err ->
                    Text(text = err, fontSize = 12.sp, color = Color(0xFFE53935))
                }
            }

            // 3. 场景模型槽位分配
            val configuredProfiles = savedProfiles.filter { it.isConfigured }
            if (configuredProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "3. 场景模型槽位分配",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    AiModelSlot.entries.forEach { slot ->
                        val assignedId = savedAiConfig.slots.profileIdFor(slot)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "${slot.label} · ${slot.description}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (slot != AiModelSlot.CHAT) {
                                    AndroidAiChip("跟随主力", assignedId.isEmpty()) {
                                        store.setAiConfig(savedAiConfig.copy(slots = savedAiConfig.slots.withSlot(slot, "")))
                                    }
                                }
                                configuredProfiles.forEach { prof ->
                                    AndroidAiChip(savedAiConfig.modelDisplayLabel(prof), assignedId == prof.id) {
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

    if (showModelPickerDialog) {
        val filtered = remember(fetchedModels, modelFilterQuery) {
            val q = modelFilterQuery.trim()
            if (q.isEmpty()) fetchedModels else fetchedModels.filter { it.contains(q, ignoreCase = true) }
        }
        CenteredDialog(
            show = true,
            title = "选择要添加的模型",
            summary = "从「$currentProviderTitle」获取到 ${fetchedModels.size} 个模型，点击即可多选添加或移除",
            onDismissRequest = { showModelPickerDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(text = "完成", colors = ButtonDefaults.textButtonColorsPrimary(), onClick = { showModelPickerDialog = false })
            },
        ) {
            if (fetchedModels.size > 8) {
                TextField(
                    value = modelFilterQuery,
                    onValueChange = { modelFilterQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = "筛选模型名称…",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (filtered.isEmpty()) {
                Text(
                    text = "没有匹配的模型",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                filtered.forEachIndexed { idx, itemModel ->
                    if (idx > 0) GroupDivider()
                    val added = providerModels.any { it.effectiveModel.equals(itemModel, ignoreCase = true) }
                    BasicComponent(
                        title = itemModel,
                        endActions = {
                            if (added) {
                                Icon(
                                    imageVector = MiuixIcons.Ok,
                                    contentDescription = "已添加",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Text(
                                    text = "+ 添加",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                        },
                        onClick = { toggleFetchedModel(itemModel) },
                    )
                }
            }
        }
    }
}

@Composable
fun KeepAliveSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = store.prefsState
    var ignoringBatteryOptimizations by remember { mutableStateOf(KeepAliveHelper.isIgnoringBatteryOptimizations(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ignoringBatteryOptimizations = KeepAliveHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        store.markNotificationPermissionPrompted()
        store.onNotificationPermissionChanged(granted)
    }

    val keepAliveStatus = store.currentKeepAliveStatus()
    val keepAliveSummary = if (!prefs.backgroundKeepAlive) {
        "已关闭，切到后台后长连接可能被系统回收"
    } else {
        val serviceLabel = if (BridgeForegroundService.isRunning) "前台保活运行中" else "等待连接激活"
        "${keepAliveStatus.subtitle} · $serviceLabel"
    }

    SettingsSubPageScaffold(
        title = "后台与保活",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "keep_alive_options") {
            SectionGroup(title = "后台运行保障") {
                GlassSwitchPreference(
                    title = "后台常驻保活",
                    summary = keepAliveSummary,
                    startAction = { SettingIcon(MiuixIcons.CloudFill) },
                    checked = prefs.backgroundKeepAlive,
                    onCheckedChange = { enabled ->
                        store.setBackgroundKeepAlive(enabled)
                        if (enabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !KeepAliveHelper.hasPostNotificationRuntimePermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "开机与更新后自动启动",
                    summary = "设备重启或应用更新后自动拉起 Bifröst 保活与重连服务",
                    startAction = { SettingIcon(MiuixIcons.Refresh) },
                    checked = prefs.autoStartOnBoot,
                    onCheckedChange = store::setAutoStartOnBoot,
                )
                GroupDivider()
                BasicComponent(
                    title = "电池优化白名单",
                    summary = if (ignoringBatteryOptimizations) {
                        "已设为不受限制，有助于息屏后持续接收消息"
                    } else {
                        "当前受系统省电限制，息屏后可能断连，建议设为无限制"
                    },
                    startAction = { SettingIcon(MiuixIcons.Tune) },
                    endActions = { ValueText(if (ignoringBatteryOptimizations) "已忽略" else "去设置") },
                    onClick = {
                        KeepAliveHelper.launchSettingsIntent(
                            context,
                            KeepAliveHelper.createRequestIgnoreBatteryOptimizationsIntent(context),
                        )
                    },
                )
                GroupDivider()
                ArrowPreference(
                    title = "系统自启动与后台权限",
                    summary = "前往系统安全中心或应用详情允许自启动与后台运行",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    onClick = {
                        KeepAliveHelper.launchSettingsIntent(
                            context,
                            KeepAliveHelper.createAutoStartSettingsIntent(context),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun AndroidAiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) {
        MiuixTheme.colorScheme.primaryContainer
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (selected) {
        MiuixTheme.colorScheme.onPrimaryContainer
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PaletteSwatch(seed: Int, selected: Boolean, onClick: () -> Unit) {
    val ring = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(seed))
            .then(if (selected) Modifier.border(2.5.dp, ring, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = MiuixIcons.Ok,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (luminanceOf(seed) > 0.55f) Color(0xFF1B1B1F) else Color.White,
            )
        }
    }
}

private fun luminanceOf(color: Int): Float {
    val r = (color shr 16) and 0xFF
    val g = (color shr 8) and 0xFF
    val b = color and 0xFF
    return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
}
