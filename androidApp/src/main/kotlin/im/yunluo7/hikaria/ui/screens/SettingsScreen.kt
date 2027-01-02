// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.FileProvider
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.BuildConfig
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.CurrentAppBuild
import im.yunluo7.hikaria.data.DirectDownloadAsset
import im.yunluo7.hikaria.data.GithubActionsUpdateController
import im.yunluo7.hikaria.data.UpdateCheckResult
import im.yunluo7.hikaria.data.UpdateCheckStatus
import im.yunluo7.hikaria.data.UpdateDownloadState
import im.yunluo7.hikaria.data.UpdatePlatform
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.data.formatUpdateEpochSeconds
import java.io.File
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.service.BridgeForegroundService
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ui.components.AiSparkleIcon
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GlassSwitchPreference
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.TitleCollapse
import im.yunluo7.hikaria.ui.components.UPDATE_ALERT_BADGE_COLOR
import im.yunluo7.hikaria.ui.components.UpdateAlertBadge
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.formatChatMediaPreviewScalePercent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Undo
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    store: AppStore,
    topPadding: Dp,
    bottomSpacer: Dp,
    collapse: TitleCollapse,
    onOpenDestination: (SettingsDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        store.refreshStorageUsage()
    }

    val context = LocalContext.current
    val app = context.applicationContext as? HikariaApplication
    val accountRegistry = app?.accountRegistry ?: AccountRegistryState()
    val prefs = store.prefsState
    val coroutineScope = rememberCoroutineScope()
    val currentBuild = remember { currentAndroidAppBuild() }
    val isCheckingUpdates = androidUpdateController.isChecking
    val updateResult = androidUpdateController.lastResult
    val updateDownloadState = androidUpdateController.downloadState
    var showSelfProfileDialog by remember { mutableStateOf(false) }
    var activeSettingsWebApp by remember { mutableStateOf<im.yunluo7.hikaria.model.QqWebAppTarget?>(null) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val triggerUpdateCheck: (Boolean) -> Unit = { autoOpenOnUpdate ->
        if (!androidUpdateController.isChecking) {
            coroutineScope.launch {
                val res = androidUpdateController.check(currentBuild)
                if (autoOpenOnUpdate &&
                    (res.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                        res.status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD)
                ) {
                    showUpdateDialog = true
                }
            }
        }
    }

    val connectedSession = store.sessionState as? BridgeSessionState.Connected
    LaunchedEffect(connectedSession?.account?.uin) {
        if (connectedSession != null) {
            store.loadSelfProfile()
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingAvatarUri = uri
        }
    }
    val bridgeStatusBadge = when (val s = store.sessionState) {
        is BridgeSessionState.Connected -> if (s.account.online) "已连接" else "QQ 已掉线"
        is BridgeSessionState.NeedSetup -> "待登录"
        BridgeSessionState.Connecting, is BridgeSessionState.Authenticating -> "连接中"
        is BridgeSessionState.AuthFailed -> "鉴权失败"
        is BridgeSessionState.Error -> "异常"
        BridgeSessionState.Disconnected -> "未连接"
    }

    val summary = store.storageUsage
    val totalCacheLabel = when {
        summary != null -> formatStorageSize(summary.totalMediaBytes + summary.databaseStats.dbBytes)
        store.isCalculatingStorage -> "计算中…"
        else -> "查看"
    }

    val chatSummary = buildString {
        append(ChatWallpaperPresets.displayName(prefs.globalChatWallpaper))
        append(" · 字号 ")
        append(prefs.chatFontSizeSp.roundToInt())
        append("sp")
        val mediaScalePercent = formatChatMediaPreviewScalePercent(prefs.chatMediaPreviewScale)
        if (mediaScalePercent != 100) {
            append(" · 图片/表情 ")
            append(mediaScalePercent)
            append("%")
        }
        if (prefs.showMessageSeconds) append(" · 时间显示秒")
        if (prefs.enterToSend) append(" · 回车发送")
        if (prefs.bridgeDraftSync) append(" · 草稿同步")
    }
    val appearanceSummary = buildString {
        append(prefs.themeMode.label)
        append(" · 缩放 ")
        append((prefs.uiScale * 100f).roundToInt())
        append("%")
        if (!prefs.appFont.isSystemDefault) {
            append(" · ")
            append(prefs.appFont.effectiveDisplayName)
        }
    }
    val notificationSummary = if (prefs.notificationsEnabled) {
        if (prefs.disableAtAll) "已开启 · 屏蔽 @全体" else "已开启"
    } else {
        "已关闭"
    }
    val featureSummary = buildString {
        append(if (prefs.antiRecallEnabled) "防撤回已开启" else "防撤回已关闭")
        if (prefs.useHikariaMainTitle) {
            append(" · Hikaria 标题")
        }
        if (prefs.effectiveCustomMessageSummary != null) {
            append(" · 自定义外显")
        }
        if (store.ignoredChats.isNotEmpty()) {
            append(" · ${store.ignoredChats.size} 个忽略会话")
        }
    }
    val aiConfigSanitized = prefs.aiConfig.sanitized()
    val aiConfiguredModels = aiConfigSanitized.effectiveProfiles.count { it.isConfigured }
    val aiAssistantProfile = store.aiAssistantProfile
    val aiSummary = buildString {
        when {
            aiConfiguredModels > 1 -> append("${aiConfigSanitized.effectiveProviders.size} 个提供商 · $aiConfiguredModels 个模型")
            aiConfigSanitized.isConfigured -> append(aiConfigSanitized.resolveProfile(AiModelSlot.CHAT)?.displayName ?: "已配置模型")
            else -> append("未配置接口")
        }
        append(if (aiAssistantProfile.enabled) " · 助手已开启" else " · 助手已关闭")
    }
    val keepAliveSummary = if (!prefs.backgroundKeepAlive) {
        "已关闭"
    } else if (BridgeForegroundService.isRunning) {
        "前台保活运行中"
    } else {
        "已开启"
    }

    val settingsListState = rememberLazyListState()
    LazyColumn(
        state = settingsListState,
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(collapse.connection)
            .verticalScrollbar(settingsListState),
        contentPadding = PaddingValues(top = topPadding + 6.dp, bottom = bottomSpacer),
    ) {
        if (connectedSession != null) {
            item(key = "profile_hero") {
                val account = connectedSession.account
                val displayNick = store.selfProfile?.nickname?.takeIf { it.isNotBlank() } ?: account.nick
                val profileSig = store.selfProfile?.signature?.trim().orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 20.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !store.isUpdatingSelfAvatar) {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                        ) {
                            ChatAvatar(
                                id = account.uin,
                                name = displayNick,
                                isGroup = false,
                                size = 96.dp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.primary)
                                .border(2.5.dp, MiuixTheme.colorScheme.background, CircleShape)
                                .clickable(enabled = !store.isUpdatingSelfAvatar) {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Image,
                                contentDescription = "更换头像",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showSelfProfileDialog = true }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = displayNick.ifBlank { account.uin.toString() },
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (account.online) "QQ ${account.uin}" else "QQ ${account.uin} · 已掉线",
                            fontSize = 14.sp,
                            color = if (account.online) {
                                MiuixTheme.colorScheme.onBackgroundVariant
                            } else {
                                Color(0xFFE67E22)
                            },
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = profileSig.ifEmpty {
                                if (store.isLoadingSelfProfile && store.selfProfile == null) {
                                    "正在加载个性签名…"
                                } else {
                                    "点击编辑昵称与个性签名"
                                }
                            },
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant.copy(
                                alpha = if (profileSig.isEmpty()) 0.72f else 0.9f,
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        item(key = "account_and_bridge_group") {
            SectionGroup(title = "账号与连接") {
                if (connectedSession != null) {
                    if (!connectedSession.account.online) {
                        BasicComponent(
                            title = "QQ 账号已掉线",
                            summary = store.qqOfflineReason ?: "Bifröst 已连接，但 QQ 协议端未在线",
                            startAction = { SettingIcon(MiuixIcons.Refresh) },
                            endActions = { ValueText(if (store.isReLoggingInQq) "重登中…" else "重登 QQ") },
                            onClick = { store.reLoginQq() },
                        )
                        GroupDivider()
                    }
                    val statusLabels = QqOnlineStatus.entries.map { it.label }
                    OverlayDropdownPreference(
                        items = statusLabels,
                        selectedIndex = QqOnlineStatus.entries.indexOf(store.currentOnlineStatus).coerceAtLeast(0),
                        title = "QQ 在线状态",
                        summary = store.currentOnlineStatus.label,
                        startAction = { SettingIcon(MiuixIcons.Tune) },
                        onSelectedIndexChange = { idx ->
                            QqOnlineStatus.entries.getOrNull(idx)?.let(store::setOnlineStatus)
                        },
                    )
                    GroupDivider()
                }
                ArrowPreference(
                    title = "账号管理",
                    summary = "当前：${accountRegistry.active.displayName} · 共 ${accountRegistry.accounts.size} 个账号",
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.ContactsCircle,
                            color = Color(0xFF00A67E),
                        )
                    },
                    endActions = { ValueText("${accountRegistry.accounts.size}") },
                    onClick = { onOpenDestination(SettingsDestination.Accounts) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "Bifröst 服务端",
                    summary = run {
                        val urls = prefs.bridgeConfig.serverUrls
                        val active = store.activeEndpoint.takeIf { it.isNotBlank() }
                        when {
                            urls.size <= 1 -> urls.first()
                            active != null -> "$active · 共 ${urls.size} 个地址"
                            else -> "${urls.first()} 等 ${urls.size} 个地址"
                        }
                    },
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.CloudFill,
                            color = Color(0xFF0088CC),
                        )
                    },
                    endActions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (store.hasServerUpdateAvailable) {
                                UpdateAlertBadge(
                                    size = 15.dp,
                                    contentDescription = "Bifröst 服务端有可用更新",
                                )
                            }
                            ValueText(bridgeStatusBadge)
                        }
                    },
                    onClick = { onOpenDestination(SettingsDestination.Bridge) },
                )
            }
        }

        item(key = "settings_categories_group") {
            SectionGroup(title = "设置") {
                ArrowPreference(
                    title = "聊天设置",
                    summary = chatSummary,
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.Messages,
                            color = Color(0xFF2AABEE),
                        )
                    },
                    onClick = { onOpenDestination(SettingsDestination.Chat) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "外观与显示",
                    summary = appearanceSummary,
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.Theme,
                            color = Color(0xFF8E5AF7),
                        )
                    },
                    onClick = { onOpenDestination(SettingsDestination.Appearance) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "通知与声音",
                    summary = notificationSummary,
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.Tune,
                            color = Color(0xFFE53935),
                        )
                    },
                    onClick = { onOpenDestination(SettingsDestination.Notifications) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "更多功能",
                    summary = featureSummary,
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.Undo,
                            color = Color(0xFF34A853),
                        )
                    },
                    onClick = { onOpenDestination(SettingsDestination.Features) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "AI",
                    summary = aiSummary,
                    startAction = { SettingsAiCategoryBadge() },
                    onClick = { onOpenDestination(SettingsDestination.Ai) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "数据与存储",
                    summary = "管理本地消息库与媒体文件缓存",
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.File,
                            color = Color(0xFFFB8C00),
                        )
                    },
                    endActions = { ValueText(totalCacheLabel) },
                    onClick = { onOpenDestination(SettingsDestination.Storage) },
                )
                GroupDivider()
                ArrowPreference(
                    title = "后台与保活",
                    summary = keepAliveSummary,
                    startAction = {
                        SettingsCategoryBadge(
                            icon = MiuixIcons.CloudFill,
                            color = Color(0xFF00ACC1),
                        )
                    },
                    onClick = { onOpenDestination(SettingsDestination.KeepAlive) },
                )
            }
        }

        item(key = "about_group") {
            val updateSummary = when (val dl = updateDownloadState) {
                is UpdateDownloadState.Downloading -> {
                    val pct = dl.progress.fraction?.let { " ${(it * 100f).roundToInt()}%" }.orEmpty()
                    val sizeText = if (dl.progress.totalBytes > 0L) {
                        "${formatStorageSize(dl.progress.downloadedBytes)} / ${formatStorageSize(dl.progress.totalBytes)}"
                    } else {
                        formatStorageSize(dl.progress.downloadedBytes)
                    }
                    "正在下载更新包$pct · $sizeText"
                }
                is UpdateDownloadState.Verifying -> "正在校验更新包 SHA-256…"
                is UpdateDownloadState.Downloaded -> "更新包已下载完成，点击立即安装"
                else -> when {
                    isCheckingUpdates -> "正在查询 GitHub Actions (${currentBuild.platform.workflowFile})…"
                    updateResult != null -> updateResult.message
                    else -> "检查并直接下载最新构建（${currentBuild.platform.workflowFile}）"
                }
            }
            SectionGroup(title = "关于") {
                BasicComponent(
                    title = "版本信息",
                    summary = "琉光·Hikaria ${currentBuild.buildTagLabel} · 目标 Bifröst 协议 ${BridgeConfig.PROTOCOL_VERSION}",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                )
                GroupDivider()
                BasicComponent(
                    title = "检查更新",
                    summary = updateSummary,
                    startAction = { SettingIcon(MiuixIcons.Refresh) },
                    endActions = {
                        when (val dl = updateDownloadState) {
                            is UpdateDownloadState.Downloading -> {
                                MediaLoadingSpinner(
                                    progress = dl.progress.fraction,
                                    size = 20.dp,
                                    strokeWidth = 2.dp,
                                    showBackdrop = false,
                                    ringColor = MiuixTheme.colorScheme.primary,
                                    trackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.2f),
                                )
                            }
                            is UpdateDownloadState.Verifying -> {
                                MediaLoadingSpinner(
                                    size = 18.dp,
                                    strokeWidth = 2.dp,
                                    showBackdrop = false,
                                    ringColor = MiuixTheme.colorScheme.primary,
                                )
                            }
                            is UpdateDownloadState.Downloaded -> {
                                UpdateStatusPill(
                                    text = "待安装",
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                            else -> when {
                                isCheckingUpdates -> {
                                    MediaLoadingSpinner(
                                        size = 18.dp,
                                        strokeWidth = 2.dp,
                                        showBackdrop = false,
                                        ringColor = MiuixTheme.colorScheme.primary,
                                    )
                                }
                                updateResult?.status == UpdateCheckStatus.UPDATE_AVAILABLE -> {
                                    UpdateStatusPill(
                                        text = "有新构建",
                                        color = UPDATE_ALERT_BADGE_COLOR,
                                    )
                                }
                                updateResult?.status == UpdateCheckStatus.UP_TO_DATE ||
                                    updateResult?.status == UpdateCheckStatus.CURRENT_IS_NEWER -> {
                                    UpdateStatusPill(
                                        text = "已是最新",
                                        color = Color(0xFF16A34A),
                                    )
                                }
                                updateResult?.status == UpdateCheckStatus.ERROR ||
                                    updateResult?.status == UpdateCheckStatus.NO_BUILDS_FOUND -> {
                                    ValueText("重试")
                                }
                                updateResult != null -> {
                                    ValueText("查看")
                                }
                                else -> {
                                    ValueText("检查")
                                }
                            }
                        }
                    },
                    onClick = {
                        if (isCheckingUpdates) return@BasicComponent
                        val existing = updateResult
                        if (existing != null && existing.latestRun != null) {
                            showUpdateDialog = true
                        } else {
                            triggerUpdateCheck(true)
                        }
                    },
                )
                GroupDivider()
                GlassSwitchPreference(
                    title = "自动检查更新",
                    summary = "启动及前台运行期间定期静默检查新构建，有更新时在设置图标显示提示",
                    startAction = { SettingIcon(MiuixIcons.Refresh) },
                    checked = prefs.autoCheckUpdates,
                    onCheckedChange = store::setAutoCheckUpdates,
                )
                GroupDivider()
                ArrowPreference(
                    title = "开源组件与致谢",
                    summary = "Miuix · Material 3 · OkHttp · Icalingua++",
                    startAction = { SettingIcon(MiuixIcons.Info) },
                    onClick = { showLicensesDialog = true },
                )
            }
        }
    }

    if (showSelfProfileDialog && connectedSession != null) {
        SelfProfileDialog(
            store = store,
            account = connectedSession.account,
            onOpenWebApp = { target ->
                showSelfProfileDialog = false
                activeSettingsWebApp = target
            },
            onDismiss = { showSelfProfileDialog = false },
        )
    }

    activeSettingsWebApp?.let { target ->
        QqWebAppDialog(
            target = target,
            store = store,
            onDismiss = { activeSettingsWebApp = null },
        )
    }

    val cropUri = pendingAvatarUri
    if (cropUri != null) {
        AvatarCropDialog(
            uri = cropUri,
            onDismiss = { pendingAvatarUri = null },
            onConfirm = { croppedBytes ->
                pendingAvatarUri = null
                store.updateSelfAvatarBytes(croppedBytes)
            },
        )
    }

    val activeUpdateResult = updateResult
    if (showUpdateDialog && activeUpdateResult != null) {
        AndroidUpdateResultDialog(
            result = activeUpdateResult,
            isChecking = isCheckingUpdates,
            downloadState = updateDownloadState,
            onRecheck = { triggerUpdateCheck(false) },
            onStartDownload = { asset ->
                val shortSha = activeUpdateResult.latestRun?.shortSha.orEmpty()
                val appContext = context.applicationContext
                val updatesDir = File(appContext.cacheDir, "updates")
                androidUpdateController.startDownload(
                    scope = androidUpdateScope,
                    asset = asset,
                    shortSha = shortSha,
                    destDir = updatesDir,
                    versionName = currentBuild.versionName,
                    onDownloaded = { apkFile ->
                        installDownloadedApk(appContext, apkFile)
                    },
                )
            },
            onCancelDownload = { androidUpdateController.cancelDownload() },
            onInstallFile = { apkFile -> installDownloadedApk(context, apkFile) },
            onOpenUrl = { url -> openExternalUrl(context, url) },
            onDismiss = { showUpdateDialog = false },
        )
    }

    if (showLicensesDialog) {
        CenteredDialog(
            show = true,
            title = "开源组件",
            onDismissRequest = { showLicensesDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showLicensesDialog = false },
                )
            },
        ) {
            listOf(
                "compose-miuix-ui/miuix" to "Apache 2.0",
                "Icalingua++" to "AGPL-3.0",
                "OkHttp" to "Apache 2.0",
                "AndroidX & Jetpack Compose" to "Apache 2.0",
            ).forEachIndexed { index, (name, license) ->
                if (index > 0) GroupDivider()
                Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = license,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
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
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsAiCategoryBadge() {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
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
            modifier = Modifier.size(18.dp),
            tint = Color.White,
        )
    }
}

internal val androidUpdateController = GithubActionsUpdateController()
private val androidUpdateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

internal fun currentAndroidAppBuild(): CurrentAppBuild = CurrentAppBuild(
    versionName = BuildConfig.VERSION_NAME,
    platform = UpdatePlatform.ANDROID,
    arch = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
    commitSha = BuildConfig.GIT_COMMIT_SHA,
    commitEpochSeconds = BuildConfig.GIT_COMMIT_EPOCH_SECONDS,
    githubRunId = BuildConfig.GITHUB_RUN_ID,
    githubRunNumber = BuildConfig.GITHUB_RUN_NUMBER,
    githubWorkflowFile = BuildConfig.GITHUB_WORKFLOW_FILE,
    isDebugBuild = BuildConfig.DEBUG,
)

@Composable
private fun UpdateStatusPill(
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

private fun installDownloadedApk(context: Context, apkFile: File): Boolean {
    if (!apkFile.isFile) {
        Toast.makeText(context, "更新包文件不存在，请重新下载", Toast.LENGTH_SHORT).show()
        return false
    }
    if (!context.packageManager.canRequestPackageInstalls()) {
        Toast.makeText(context, "请先允许 Hikaria 安装应用，授权后返回点击「立即安装」", Toast.LENGTH_LONG).show()
        runCatching {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
        }.onFailure {
            Toast.makeText(context, "无法打开安装权限设置，请在系统设置中手动开启", Toast.LENGTH_SHORT).show()
        }
        return false
    }
    return runCatching {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        true
    }.onFailure { error ->
        Toast.makeText(
            context,
            "无法调起系统安装器：${error.message ?: error.javaClass.simpleName}",
            Toast.LENGTH_SHORT,
        ).show()
    }.getOrDefault(false)
}

@Composable
private fun AndroidUpdateResultDialog(
    result: UpdateCheckResult,
    isChecking: Boolean,
    downloadState: UpdateDownloadState,
    onRecheck: () -> Unit,
    onStartDownload: (DirectDownloadAsset) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallFile: (File) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val latestRun = result.latestRun
    val directAsset = latestRun?.primaryDirectAsset
    val isDownloading = downloadState is UpdateDownloadState.Downloading ||
        downloadState is UpdateDownloadState.Verifying
    val dialogTitle = when (result.status) {
        UpdateCheckStatus.UPDATE_AVAILABLE -> "发现新构建"
        UpdateCheckStatus.UP_TO_DATE -> "已是最新构建"
        UpdateCheckStatus.CURRENT_IS_NEWER -> "当前构建领先"
        UpdateCheckStatus.UNKNOWN_CURRENT_BUILD -> "GitHub Actions 最新构建"
        UpdateCheckStatus.NO_BUILDS_FOUND -> "暂无成功构建"
        UpdateCheckStatus.ERROR -> "检查更新失败"
    }
    val primaryUrl = latestRun?.htmlUrl ?: result.workflowRunsUrl

    CenteredDialog(
        show = true,
        title = dialogTitle,
        summary = "当前构建：${result.currentBuild.buildTagLabel} · ${result.currentBuild.platform.workflowFile}",
        onDismissRequest = onDismiss,
        scrollableBody = true,
        footer = {
            TextButton(
                text = "关闭",
                onClick = onDismiss,
            )
            if (directAsset != null) {
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        TextButton(
                            text = "取消下载",
                            onClick = onCancelDownload,
                        )
                    }
                    is UpdateDownloadState.Verifying -> {
                        TextButton(
                            text = "校验中…",
                            enabled = false,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {},
                        )
                    }
                    is UpdateDownloadState.Downloaded -> {
                        TextButton(
                            text = "立即安装",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { onInstallFile(File(downloadState.localPath)) },
                        )
                    }
                    is UpdateDownloadState.Failed, UpdateDownloadState.Idle -> {
                        val label = when {
                            downloadState is UpdateDownloadState.Failed -> "重新下载"
                            result.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                                result.status == UpdateCheckStatus.UNKNOWN_CURRENT_BUILD -> "直接下载更新"
                            else -> "下载此构建"
                        }
                        TextButton(
                            text = label,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { onStartDownload(directAsset) },
                        )
                    }
                }
            } else {
                val fallbackLabel = when (result.status) {
                    UpdateCheckStatus.UPDATE_AVAILABLE, UpdateCheckStatus.UNKNOWN_CURRENT_BUILD -> "前往 Actions 下载"
                    else -> "打开 GitHub Actions"
                }
                TextButton(
                    text = fallbackLabel,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { onOpenUrl(primaryUrl) },
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (latestRun != null) {
                val timeLabel = formatUpdateEpochSeconds(latestRun.displayEpochSeconds)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "构建 #${latestRun.runNumber} · ${latestRun.shortSha}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    if (timeLabel.isNotEmpty() || latestRun.commitAuthor.isNotEmpty()) {
                        val meta = buildList {
                            if (timeLabel.isNotEmpty()) add(timeLabel)
                            if (latestRun.commitAuthor.isNotEmpty()) add(latestRun.commitAuthor)
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                        )
                    }
                    if (latestRun.commitTitle.isNotEmpty()) {
                        Text(
                            text = latestRun.commitTitle,
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }

                if (latestRun.recentCommits.isNotEmpty()) {
                    val commitsHeader = latestRun.aheadBy?.takeIf { it > 0 }?.let {
                        "更新记录（领先 $it 个提交）"
                    } ?: "近期提交记录"
                    Text(
                        text = commitsHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        latestRun.recentCommits.forEach { item ->
                            Text(
                                text = "• ${item.shortSha} ${item.title}",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (directAsset != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "直链安装包：${directAsset.name} (${formatStorageSize(directAsset.sizeInBytes)})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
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
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction ?: 0.25f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MiuixTheme.colorScheme.primary),
                                    )
                                }
                            }
                            is UpdateDownloadState.Verifying -> {
                                Text(
                                    text = "正在校验 SHA-256 完整性…",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                            is UpdateDownloadState.Downloaded -> {
                                Text(
                                    text = "下载完成并已通过 SHA-256 校验，点击「立即安装」即可升级。",
                                    fontSize = 12.sp,
                                    color = Color(0xFF16A34A),
                                )
                            }
                            is UpdateDownloadState.Failed -> {
                                Text(
                                    text = downloadState.message,
                                    fontSize = 12.sp,
                                    color = Color(0xFFDC2626),
                                )
                            }
                            UpdateDownloadState.Idle -> {
                                Text(
                                    text = "支持应用内直接下载、SHA-256 校验并调起系统安装器，无需登录 GitHub。",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                        }
                    }
                } else if (latestRun.recommendedArtifacts.isNotEmpty()) {
                    Text(
                        text = "对应构建产物",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        latestRun.recommendedArtifacts.forEach { artifact ->
                            Text(
                                text = "• ${artifact.name} (${formatStorageSize(artifact.sizeInBytes)})",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Text(
                        text = "当前暂未检测到直链预览包，可先前往 GitHub Actions 下载。",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                } else if (latestRun.artifacts.isNotEmpty() && !latestRun.hasActiveArtifacts) {
                    Text(
                        text = "该次运行的产物已过期，请前往 GitHub Actions 查看最新记录。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
            } else {
                Text(
                    text = result.message,
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    text = if (isChecking) "检查中…" else "重新检查",
                    enabled = !isChecking && !isDownloading,
                    onClick = onRecheck,
                )
                TextButton(
                    text = "查看 GitHub",
                    onClick = { onOpenUrl(primaryUrl) },
                )
            }
        }
    }
}
