// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.data.MAX_RIGHT_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MAX_ROOMS_PANE_WIDTH_DP
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_RIGHT_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_ROOMS_PANE_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopDisplayScale
import im.yunluo7.hikaria.platform.DesktopNotificationService
import im.yunluo7.hikaria.platform.DetectedDisplayScale
import im.yunluo7.hikaria.platform.DisplayMonitorHint
import im.yunluo7.hikaria.platform.snapUiScale
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.platform.DesktopVoicePlayer
import im.yunluo7.hikaria.platform.LinuxStatusNotifierTray
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.ui.chat.ChatPane
import im.yunluo7.hikaria.ui.chat.DesktopVideoViewerTarget
import im.yunluo7.hikaria.ui.chat.ImageViewerDialog
import im.yunluo7.hikaria.ui.chat.PendingAttachmentItem
import im.yunluo7.hikaria.ui.chat.RoomsPane
import im.yunluo7.hikaria.ui.chat.StickerPanel
import im.yunluo7.hikaria.ui.chat.VideoViewerDialog
import im.yunluo7.hikaria.ui.chat.resolveEffectiveWindowFocused
import im.yunluo7.hikaria.ui.chat.shouldAutoFocusComposer
import im.yunluo7.hikaria.ui.chat.tryPasteClipboardMediaToAttachments
import im.yunluo7.hikaria.ui.components.LeftNavAutoHideOverlay
import im.yunluo7.hikaria.ui.components.LeftNavPinnedIsland
import im.yunluo7.hikaria.ui.components.ResizerHandle
import im.yunluo7.hikaria.ui.components.RightSidePanel
import im.yunluo7.hikaria.ui.components.WallpaperLayer
import im.yunluo7.hikaria.ui.components.WindowControlsOverlay
import im.yunluo7.hikaria.ui.dialogs.BridgeLoginDialog
import im.yunluo7.hikaria.ui.dialogs.ChatGroupManagerDialog
import im.yunluo7.hikaria.ui.dialogs.ContactsDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopRoomMediaGalleryDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardMessagesDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetDialog
import im.yunluo7.hikaria.ui.dialogs.GlobalSearchDialog
import im.yunluo7.hikaria.ui.dialogs.GroupActiveDataDialog
import im.yunluo7.hikaria.ui.dialogs.GroupAlbumDialog
import im.yunluo7.hikaria.ui.dialogs.GroupAnnouncementsDialog
import im.yunluo7.hikaria.ui.dialogs.GroupEssenceDialog
import im.yunluo7.hikaria.ui.dialogs.GroupFilesDialog
import im.yunluo7.hikaria.ui.dialogs.GroupHonorDialog
import im.yunluo7.hikaria.ui.dialogs.GroupManagementDialog
import im.yunluo7.hikaria.ui.dialogs.GroupMemberCustomMuteDialog
import im.yunluo7.hikaria.ui.dialogs.GroupMemberManageDialog
import im.yunluo7.hikaria.ui.dialogs.SettingsDialog
import im.yunluo7.hikaria.ui.dialogs.UserProfileDialog
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import im.yunluo7.hikaria.ui.media.LocalDesktopImageLoader
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import java.awt.Dimension
import java.awt.Frame
import java.awt.SystemTray
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.dnd.DropTargetListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.beans.PropertyChangeListener
import java.io.File
import java.util.UUID

private fun loadBundledAppIconPainter(): BitmapPainter? = runCatching {
    DesktopPlatform::class.java.getResourceAsStream("/icons/hikaria.png")?.use { stream ->
        val bmp = SkiaImage.makeFromEncoded(stream.readBytes()).use { it.toComposeImageBitmap() }
        BitmapPainter(bmp)
    }
}.getOrNull()

private fun buildPendingAttachmentFromFile(file: File): PendingAttachmentItem {
    val mime = DesktopPlatform.guessMimeType(file)
    return PendingAttachmentItem(
        id = UUID.randomUUID().toString(),
        file = file,
        mimeType = mime,
        isImage = mime.startsWith("image/"),
        isVideo = mime.startsWith("video/"),
    )
}

@Composable
private fun MenuScope.renderTrayMenuNodes(
    nodes: List<TrayMenuNode>,
    onAction: (TrayAction) -> Unit,
) {
    nodes.forEach { node ->
        when (node) {
            is TrayMenuNode.Item -> {
                Item(
                    text = node.label,
                    enabled = node.enabled && node.action != null,
                    onClick = { node.action?.let(onAction) },
                )
            }
            is TrayMenuNode.Checkbox -> {
                CheckboxItem(
                    text = node.label,
                    checked = node.checked,
                    enabled = node.enabled,
                    onCheckedChange = { onAction(node.action) },
                )
            }
            is TrayMenuNode.Radio -> {
                // Compose Desktop 的 Tray 在所有平台均基于 AwtMenuScope (java.awt.PopupMenu)，不支持 RadioButtonItem
                CheckboxItem(
                    text = node.label,
                    checked = node.checked,
                    enabled = node.enabled,
                    onCheckedChange = { onAction(node.action) },
                )
            }
            is TrayMenuNode.Submenu -> {
                Menu(
                    text = node.label,
                    enabled = node.enabled,
                ) {
                    renderTrayMenuNodes(node.children, onAction)
                }
            }
            is TrayMenuNode.Separator -> Separator()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() = application {
    val paths = remember { DesktopPaths.default().apply { ensureDirectories() } }
    val prefs = remember { DesktopPreferences(paths.prefsFile) }
    val iconPainter = remember { loadBundledAppIconPainter() }
    val imageLoader = remember { DesktopImageLoaderHolder.getOrCreate(paths.cacheDir) }

    val awtTraySupported = remember { runCatching { SystemTray.isSupported() }.getOrDefault(false) }
    val isLinuxOs = remember { LinuxStatusNotifierTray.isLinuxOs() }
    val linuxTray = remember { LinuxStatusNotifierTray() }
    var linuxTrayActive by remember { mutableStateOf(false) }
    var linuxTrayChecked by remember { mutableStateOf(!isLinuxOs) }
    val useAwtTray = linuxTrayChecked && !linuxTrayActive && awtTraySupported
    val isTrayActive = linuxTrayActive || useAwtTray
    val trayState = rememberTrayState()
    var isWindowFocused by remember { mutableStateOf(true) }
    var isWindowVisible by remember { mutableStateOf(true) }
    var awtWindowRef by remember { mutableStateOf<java.awt.Window?>(null) }

    val notificationService = remember {
        DesktopNotificationService(
            trayStateProvider = {
                if (linuxTrayChecked && !linuxTrayActive && awtTraySupported) {
                    trayState
                } else {
                    null
                }
            },
            isWindowFocusedProvider = { isWindowVisible && isWindowFocused },
        )
    }
    val store = remember {
        AppStore(
            prefs = prefs,
            paths = paths,
            notificationHook = notificationService,
        ).also {
            DesktopVoicePlaybackController.initSpeed(it.prefsState.voicePlaybackSpeed)
        }
    }

    val windowState = rememberWindowState(
        width = store.prefsState.windowWidthDp.dp,
        height = store.prefsState.windowHeightDp.dp,
        position = WindowPosition.Aligned(Alignment.Center),
    )

    // 全局 UI 与弹窗状态（放在 application 级，确保切换无边框/原生标题栏时不丢失会话上下文）
    val pendingAttachments = remember { mutableStateListOf<PendingAttachmentItem>() }
    var showSessionSearch by remember { mutableStateOf(false) }
    var showStickerPanel by remember { mutableStateOf(false) }
    var stickerPanelPressInside by remember { mutableStateOf(false) }
    var externalMentionRequest by remember { mutableStateOf<Pair<Long, GroupMember>?>(null) }
    var mentionSeq by remember { mutableIntStateOf(0) }
    var focusComposerSeq by remember { mutableLongStateOf(0L) }
    var windowFocusGainSeq by remember { mutableLongStateOf(0L) }

    var showSettingsTab by remember { mutableStateOf<Int?>(null) }
    var showContactsDialog by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showGroupManager by remember { mutableStateOf(false) }
    var showGroupAssistant by remember { mutableStateOf(false) }
    var groupManagementRoomId by remember { mutableStateOf<Long?>(null) }
    var managingGroupMember by remember { mutableStateOf<Pair<Long, GroupMember>?>(null) }
    var customMuteGroupMember by remember { mutableStateOf<Pair<Long, GroupMember>?>(null) }
    var groupAnnouncementsRoomId by remember { mutableStateOf<Long?>(null) }
    var groupEssenceRoomId by remember { mutableStateOf<Long?>(null) }
    var groupAlbumRoomId by remember { mutableStateOf<Long?>(null) }
    var groupHonorRoomId by remember { mutableStateOf<Long?>(null) }
    var groupActiveDataRoomId by remember { mutableStateOf<Long?>(null) }
    var groupFilesRoomId by remember { mutableStateOf<Long?>(null) }
    var mediaGalleryRoomId by remember { mutableStateOf<Long?>(null) }
    var forwardCardDialog by remember { mutableStateOf<ForwardCardInfo?>(null) }
    var forwardTargetsMessages by remember { mutableStateOf<List<Message>?>(null) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }
    var viewerState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var videoViewerTarget by remember { mutableStateOf<DesktopVideoViewerTarget?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var isDraggingFilesOver by remember { mutableStateOf(false) }

    fun hasAnyModalOpen(): Boolean = showSettingsTab != null ||
        showContactsDialog ||
        showGlobalSearch ||
        showGroupManager ||
        groupManagementRoomId != null ||
        managingGroupMember != null ||
        customMuteGroupMember != null ||
        groupAnnouncementsRoomId != null ||
        groupEssenceRoomId != null ||
        groupAlbumRoomId != null ||
        groupHonorRoomId != null ||
        groupActiveDataRoomId != null ||
        groupFilesRoomId != null ||
        mediaGalleryRoomId != null ||
        forwardCardDialog != null ||
        forwardTargetsMessages != null ||
        profileTarget != null ||
        viewerState != null ||
        videoViewerTarget != null ||
        (store.showLoginDialog && store.sessionState is BridgeSessionState.NeedSetup)

    var lastNonNativeTitleBarMode by remember {
        mutableStateOf(
            store.prefsState.titleBarMode.takeIf { it != WindowTitleBarMode.NATIVE }
                ?: WindowTitleBarMode.HOVER_CAPSULE,
        )
    }
    LaunchedEffect(store.prefsState.titleBarMode) {
        if (store.prefsState.titleBarMode != WindowTitleBarMode.NATIVE) {
            lastNonNativeTitleBarMode = store.prefsState.titleBarMode
        }
    }

    fun showMainWindow(roomId: Long? = null, openSettings: Boolean = false) {
        isWindowVisible = true
        isWindowFocused = true
        store.setAppInForeground(true)
        awtWindowRef?.let { win ->
            if (win is Frame) {
                win.extendedState = win.extendedState and Frame.ICONIFIED.inv()
            }
            win.isVisible = true
            win.toFront()
            win.requestFocus()
        }
        if (roomId != null && roomId != 0L) {
            store.openRoom(roomId)
        }
        if (openSettings) {
            showSettingsTab = 0
        } else {
            windowFocusGainSeq += 1L
        }
    }

    LaunchedEffect(store, notificationService) {
        notificationService.bindRuntimeHandlers(
            mediaCacheProvider = { store.mediaCache },
            onOpenRoom = { roomId -> showMainWindow(roomId = roomId) },
            onMarkRoomRead = { roomId ->
                if (roomId != 0L) {
                    store.markRoomRead(roomId)
                }
            },
            onReplyRoom = { roomId, reply ->
                if (roomId != 0L && reply.isNotBlank()) {
                    store.markRoomRead(roomId)
                    store.sendMessageFromNotification(roomId, reply)
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        store.setAppInForeground(true)
        store.connectIfConfigured()
    }

    LaunchedEffect(store.selectedFilter) {
        showGroupAssistant = false
    }

    LaunchedEffect(store.effectiveNotificationMode) {
        if (store.effectiveNotificationMode != NotificationMode.QQ_NATIVE) {
            showGroupAssistant = false
        }
    }

    LaunchedEffect(store) {
        store.toastEvents.collectLatest { msg ->
            toastMessage = msg
            delay(2600L)
            if (toastMessage == msg) {
                toastMessage = null
            }
        }
    }

    LaunchedEffect(store.selectedRoomId) {
        pendingAttachments.forEach { it.cleanupTempFile?.delete() }
        pendingAttachments.clear()
        showSessionSearch = false
        showStickerPanel = false
    }

    fun quitApplication() {
        store.setWindowSizeDp(
            windowState.size.width.value,
            windowState.size.height.value,
        )
        linuxTray.close()
        notificationService.close()
        store.close()
        DesktopVoicePlaybackController.stop()
        DesktopVoicePlayer.stop()
        exitApplication()
    }

    fun handleCloseRequest() {
        if (store.prefsState.closeToTray && isTrayActive) {
            isWindowVisible = false
            isWindowFocused = false
            store.setAppInForeground(false)
            DesktopImageLoaderHolder.trimMemory(aggressive = true)
        } else {
            quitApplication()
        }
    }

    fun dispatchTrayAction(action: TrayAction) {
        when (action) {
            TrayAction.ShowWindow -> showMainWindow()
            is TrayAction.OpenRoom -> showMainWindow(roomId = action.roomId)
            TrayAction.MarkAllRead -> store.markNotifiedRoomsRead()
            TrayAction.OpenSettings -> showMainWindow(openSettings = true)
            is TrayAction.SetNotificationsEnabled -> store.setNotificationsEnabled(action.enabled)
            is TrayAction.SetDisableAtAll -> store.setDisableAtAll(action.disabled)
            is TrayAction.SetNotifyPriority -> store.setNotifyPriority(action.priority)
            is TrayAction.SetTitleBarHidden -> {
                store.setTitleBarMode(
                    if (action.hidden) lastNonNativeTitleBarMode else WindowTitleBarMode.NATIVE,
                )
            }
            is TrayAction.SetOnlineStatus -> store.setOnlineStatus(action.status)
            TrayAction.Quit -> quitApplication()
        }
    }

    val traySnapshot = DesktopTrayMenuBuilder.buildSnapshot(
        accountNick = store.selfAccount?.nick,
        accountUin = store.selfAccount?.uin,
        rooms = store.rooms,
        prefs = store.prefsState,
        isBridgeConnected = store.isBridgeConnected,
        onlineStatus = store.currentOnlineStatus,
        notificationMode = store.effectiveNotificationMode,
    )

    DisposableEffect(Unit) {
        if (isLinuxOs) {
            try {
                linuxTrayActive = linuxTray.start(traySnapshot) { action ->
                    dispatchTrayAction(action)
                }
            } finally {
                linuxTrayChecked = true
            }
        }
        onDispose {
            linuxTrayActive = false
            linuxTray.close()
        }
    }

    LaunchedEffect(linuxTrayActive, traySnapshot) {
        if (linuxTrayActive) {
            linuxTray.update(traySnapshot)
        }
    }

    if (useAwtTray) {
        val hasUnread = traySnapshot.totalUnread > 0
        val awtTrayPainter = remember(hasUnread) {
            BitmapPainter(TrayIconRenderer.renderIcon(size = 32, hasUnread = hasUnread).toComposeImageBitmap())
        }
        val tooltip = DesktopTrayMenuBuilder.buildTooltip(traySnapshot)
        val menuNodes = DesktopTrayMenuBuilder.buildMenu(traySnapshot)
        Tray(
            state = trayState,
            icon = awtTrayPainter,
            tooltip = "${tooltip.title}\n${tooltip.description}",
            onAction = { showMainWindow() },
            menu = { renderTrayMenuNodes(menuNodes, ::dispatchTrayAction) },
        )
    }

    val prefsState = store.prefsState
    var detectedDisplayScale by remember { mutableStateOf(DetectedDisplayScale.DEFAULT) }
    var activeMonitorHint by remember { mutableStateOf<DisplayMonitorHint?>(null) }
    var windowBaseDensity by remember { mutableFloatStateOf(1f) }
    var scaleDetectSeq by remember { mutableIntStateOf(0) }
    var lastScaleProbeMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(activeMonitorHint, windowBaseDensity, scaleDetectSeq) {
        val detected = withContext(Dispatchers.IO) {
            DesktopDisplayScale.detect(
                baseDensity = windowBaseDensity,
                monitorHint = activeMonitorHint,
            )
        }
        lastScaleProbeMs = System.currentTimeMillis()
        detectedDisplayScale = detected
    }

    val effectiveUiScale = if (prefsState.followSystemUiScale) {
        detectedDisplayScale.additionalUiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    } else {
        prefsState.uiScale
    }

    val isUndecorated = prefsState.titleBarMode != WindowTitleBarMode.NATIVE

    key(isUndecorated) {
        Window(
            visible = isWindowVisible,
            onCloseRequest = { handleCloseRequest() },
            state = windowState,
            undecorated = isUndecorated,
            title = "Hikaria 琉光",
            icon = iconPainter,
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    mod && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> {
                        store.setUiScale(snapUiScale(effectiveUiScale + 0.10f))
                        true
                    }
                    mod && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                        store.setUiScale(snapUiScale(effectiveUiScale - 0.10f))
                        true
                    }
                    mod && (event.key == Key.Zero || event.key == Key.NumPad0) -> {
                        store.setFollowSystemUiScale(true)
                        scaleDetectSeq += 1
                        true
                    }
                    mod && event.key == Key.Backslash -> {
                        store.toggleRightSidePanel()
                        true
                    }
                    mod && event.key == Key.Comma -> {
                        showSettingsTab = 0
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.F -> {
                        showGlobalSearch = true
                        true
                    }
                    mod && !event.isShiftPressed && event.key == Key.F -> {
                        if (store.selectedRoomId != null) {
                            showSessionSearch = !showSessionSearch
                        }
                        true
                    }
                    mod && !event.isAltPressed && event.key == Key.V -> {
                        if (store.selectedRoomId != null && !hasAnyModalOpen()) {
                            if (tryPasteClipboardMediaToAttachments(pendingAttachments)) {
                                focusComposerSeq += 1L
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    }
                    (event.isAltPressed && (event.key == Key.DirectionUp || event.key == Key.DirectionDown)) ||
                        (mod && event.key == Key.Tab) -> {
                        val list = if (showGroupAssistant) store.groupAssistantRooms() else store.filteredRooms()
                        if (list.isNotEmpty()) {
                            val idx = list.indexOfFirst { it.roomId == store.selectedRoomId }
                            val delta = when {
                                event.isAltPressed && event.key == Key.DirectionUp -> -1
                                event.isAltPressed && event.key == Key.DirectionDown -> 1
                                event.isShiftPressed -> -1
                                else -> 1
                            }
                            val nextIdx = if (idx < 0) 0 else (idx + delta + list.size) % list.size
                            store.openRoom(list[nextIdx].roomId)
                        }
                        true
                    }
                    event.key == Key.Escape -> {
                        when {
                            videoViewerTarget != null -> videoViewerTarget = null
                            viewerState != null -> viewerState = null
                            showStickerPanel -> showStickerPanel = false
                            showSessionSearch -> showSessionSearch = false
                            showGroupAssistant -> showGroupAssistant = false
                            else -> Unit
                        }
                        false
                    }
                    else -> false
                }
            },
        ) {
            val currentBaseDensity = LocalDensity.current.density
            LaunchedEffect(currentBaseDensity) {
                windowBaseDensity = currentBaseDensity
            }

            DisposableEffect(window) {
                awtWindowRef = window
                window.minimumSize = Dimension(820, 560)
                fun syncMonitorHint() {
                    val gc = window.graphicsConfiguration ?: return
                    val bounds = gc.bounds
                    val awtScaleX = gc.defaultTransform.scaleX.toFloat().takeIf { it.isFinite() && it > 0f } ?: 1f
                    val nextHint = DisplayMonitorHint(
                        deviceId = gc.device?.iDstring.orEmpty(),
                        widthPx = bounds.width,
                        heightPx = bounds.height,
                        awtScaleX = awtScaleX,
                    )
                    if (activeMonitorHint != nextHint) {
                        activeMonitorHint = nextHint
                    }
                }
                syncMonitorHint()

                val gcListener = PropertyChangeListener {
                    syncMonitorHint()
                }
                window.addPropertyChangeListener("graphicsConfiguration", gcListener)

                val componentListener = object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent?) = syncMonitorHint()
                    override fun componentResized(e: ComponentEvent?) = syncMonitorHint()
                }
                window.addComponentListener(componentListener)

                val focusListener = object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) {
                        isWindowFocused = true
                        windowFocusGainSeq += 1L
                        store.setAppInForeground(true)
                        syncMonitorHint()
                        if (store.prefsState.followSystemUiScale &&
                            System.currentTimeMillis() - lastScaleProbeMs >= 2000L
                        ) {
                            scaleDetectSeq += 1
                        }
                    }

                    override fun windowLostFocus(e: WindowEvent?) {
                        isWindowFocused = false
                        store.setAppInForeground(false)
                    }
                }
                window.addWindowFocusListener(focusListener)
                val windowListener = object : WindowAdapter() {
                    override fun windowOpened(e: WindowEvent?) {
                        val focused = window.isFocused || window.isActive
                        isWindowFocused = focused
                        store.setAppInForeground(focused)
                        if (focused) {
                            windowFocusGainSeq += 1L
                        }
                    }

                    override fun windowActivated(e: WindowEvent?) {
                        isWindowFocused = true
                        windowFocusGainSeq += 1L
                        store.setAppInForeground(true)
                        if (!window.isFocused) {
                            window.requestFocus()
                        }
                    }

                    override fun windowDeactivated(e: WindowEvent?) {
                        if (!window.isFocused) {
                            isWindowFocused = false
                            store.setAppInForeground(false)
                        }
                    }

                    override fun windowDeiconified(e: WindowEvent?) {
                        if (window.isFocused || window.isActive) {
                            isWindowFocused = true
                            windowFocusGainSeq += 1L
                            store.setAppInForeground(true)
                        }
                    }
                }
                window.addWindowListener(windowListener)
                if (window.isFocused || window.isActive) {
                    isWindowFocused = true
                    windowFocusGainSeq += 1L
                    store.setAppInForeground(true)
                }

                val dropListener = object : DropTargetListener {
                    override fun dragEnter(dtde: DropTargetDragEvent?) {
                        if (dtde != null && DesktopPlatform.isFileTransferableSupported(dtde.currentDataFlavors)) {
                            dtde.acceptDrag(DnDConstants.ACTION_COPY)
                            isDraggingFilesOver = true
                        } else {
                            dtde?.rejectDrag()
                        }
                    }

                    override fun dragOver(dtde: DropTargetDragEvent?) {
                        if (dtde != null && DesktopPlatform.isFileTransferableSupported(dtde.currentDataFlavors)) {
                            dtde.acceptDrag(DnDConstants.ACTION_COPY)
                        }
                    }

                    override fun dropActionChanged(dtde: DropTargetDragEvent?) = Unit

                    override fun dragExit(dte: DropTargetEvent?) {
                        isDraggingFilesOver = false
                    }

                    override fun drop(dtde: DropTargetDropEvent?) {
                        isDraggingFilesOver = false
                        val event = dtde ?: return
                        if (!DesktopPlatform.isFileTransferableSupported(event.currentDataFlavors)) {
                            event.rejectDrop()
                            return
                        }
                        event.acceptDrop(DnDConstants.ACTION_COPY)
                        val files = DesktopPlatform.extractFilesFromTransferable(event.transferable)
                        event.dropComplete(files.isNotEmpty())
                        if (files.isNotEmpty()) {
                            if (store.selectedRoomId == null) {
                                store.emitLocalToast("请先选择一个会话后再拖入文件")
                            } else {
                                files.forEach { pendingAttachments.add(buildPendingAttachmentFromFile(it)) }
                                focusComposerSeq += 1L
                            }
                        }
                    }
                }
                val oldDropTarget = window.contentPane.dropTarget
                window.contentPane.dropTarget = DropTarget(window.contentPane, dropListener)

                onDispose {
                    window.removePropertyChangeListener("graphicsConfiguration", gcListener)
                    window.removeComponentListener(componentListener)
                    window.removeWindowFocusListener(focusListener)
                    window.removeWindowListener(windowListener)
                    window.contentPane.dropTarget = oldDropTarget
                }
            }

            val selectedRoom = store.rooms.firstOrNull { it.roomId == store.selectedRoomId }
            val activeWallpaper = selectedRoom?.let { prefsState.effectiveWallpaperFor(it.roomId) }
                ?: prefsState.globalChatWallpaper
            val canAutoFocusComposer = shouldAutoFocusComposer(
                isWindowVisible = isWindowVisible,
                isWindowFocused = isWindowFocused,
                hasSelectedRoom = selectedRoom != null,
                hasModalOpen = hasAnyModalOpen(),
                showSessionSearch = showSessionSearch,
            )
            LaunchedEffect(canAutoFocusComposer, windowFocusGainSeq, selectedRoom?.roomId) {
                if (canAutoFocusComposer) {
                    focusComposerSeq += 1L
                }
            }

            HikariaDesktopTheme(
                themeMode = prefsState.themeMode,
                colorSource = prefsState.colorSource,
                seedColor = prefsState.seedColor,
                liquidGlassEnabled = prefsState.liquidGlassEnabled,
                uiScale = effectiveUiScale,
                chatFontSizeSp = prefsState.chatFontSizeSp,
                wallpaper = activeWallpaper,
                colorRoles = prefsState.colorRoles,
                glassSettings = prefsState.glassSettings,
            ) {
                val rootBackdrop = rememberLayerBackdrop()
                val liuli = LocalLiuliPalette.current

                var roomsWidthDp by remember { mutableStateOf(prefsState.roomsPaneWidthDp) }
                var rightWidthDp by remember { mutableStateOf(prefsState.rightSidePanelWidthDp) }
                LaunchedEffect(prefsState.roomsPaneWidthDp) { roomsWidthDp = prefsState.roomsPaneWidthDp }
                LaunchedEffect(prefsState.rightSidePanelWidthDp) { rightWidthDp = prefsState.rightSidePanelWidthDp }

                val baseWindowInfo = LocalWindowInfo.current
                val effectiveWindowInfo = remember(baseWindowInfo) {
                    object : WindowInfo by baseWindowInfo {
                        override val isWindowFocused: Boolean
                            get() = resolveEffectiveWindowFocused(
                                platformWindowFocused = baseWindowInfo.isWindowFocused,
                                awtWindowFocused = isWindowFocused,
                            )
                    }
                }

                CompositionLocalProvider(
                    LocalWindowInfo provides effectiveWindowInfo,
                    LocalRootBackdrop provides rootBackdrop,
                    LocalMediaCache provides store.mediaCache,
                    LocalDesktopImageLoader provides imageLoader,
                    LocalLoadOriginalImagesByDefault provides prefsState.loadOriginalImagesByDefault,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // 表情面板展开时，点击面板以外的区域收起面板
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    var pressStartedOutside = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                        when (event.type) {
                                            PointerEventType.Press -> {
                                                pressStartedOutside = showStickerPanel && !stickerPanelPressInside
                                                stickerPanelPressInside = false
                                            }

                                            PointerEventType.Release -> {
                                                if (pressStartedOutside && showStickerPanel) {
                                                    showStickerPanel = false
                                                }
                                                pressStartedOutside = false
                                            }

                                            else -> Unit
                                        }
                                    }
                                }
                            },
                    ) {
                        // 底层唯一壁纸采样层
                        WallpaperLayer(
                            wallpaper = activeWallpaper,
                            rootBackdrop = rootBackdrop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        val openSelfProfile: () -> Unit = {
                            val uin = store.selfAccount?.uin
                            if (uin != null && uin > 0L) {
                                profileTarget = UserProfileTarget(uin, store.selfAccount?.nick.orEmpty())
                            } else {
                                showSettingsTab = 0
                            }
                        }

                        // 四岛主布局
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                        ) {
                            if (prefsState.leftNavMode == LeftNavMode.PINNED) {
                                LeftNavPinnedIsland(
                                    store = store,
                                    onOpenSelfProfile = openSelfProfile,
                                    onOpenContacts = { showContactsDialog = true },
                                    onOpenGlobalSearch = { showGlobalSearch = true },
                                    onOpenGroupManager = { showGroupManager = true },
                                    onOpenSettings = { showSettingsTab = 0 },
                                    onFilterSelected = { showGroupAssistant = false },
                                )
                                Box(modifier = Modifier.width(8.dp))
                            }

                            RoomsPane(
                                store = store,
                                showGroupAssistant = showGroupAssistant,
                                onOpenGroupAssistant = { showGroupAssistant = true },
                                onCloseGroupAssistant = { showGroupAssistant = false },
                                onOpenSelfProfile = openSelfProfile,
                                onOpenBridgeConfig = { showSettingsTab = 0 },
                                onOpenGroupManager = { showGroupManager = true },
                                modifier = Modifier.width(roomsWidthDp.dp),
                            )

                            ResizerHandle(
                                onDragDeltaDp = { delta ->
                                    roomsWidthDp = (roomsWidthDp + delta)
                                        .coerceIn(MIN_ROOMS_PANE_WIDTH_DP, MAX_ROOMS_PANE_WIDTH_DP)
                                },
                                onDragFinished = { store.setRoomsPaneWidthDp(roomsWidthDp) },
                            )

                            ChatPane(
                                store = store,
                                room = selectedRoom,
                                pendingAttachments = pendingAttachments,
                                showSessionSearch = showSessionSearch,
                                onSetShowSessionSearch = { showSessionSearch = it },
                                showStickerPanel = showStickerPanel,
                                onSetShowStickerPanel = { showStickerPanel = it },
                                externalMentionRequest = externalMentionRequest,
                                onMentionMember = { member ->
                                    mentionSeq += 1
                                    externalMentionRequest = mentionSeq.toLong() to member
                                },
                                onConsumeExternalMention = { seq ->
                                    if (externalMentionRequest?.first == seq) {
                                        externalMentionRequest = null
                                    }
                                },
                                focusComposerRequest = focusComposerSeq,
                                canAutoFocusComposer = canAutoFocusComposer,
                                isRightPanelExpanded = prefsState.rightSidePanelExpanded,
                                onToggleRightPanel = { store.toggleRightSidePanel() },
                                onToggleWindowMaximize = {
                                    windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                        WindowPlacement.Floating
                                    } else {
                                        WindowPlacement.Maximized
                                    }
                                },
                                onOpenGroupManagement = { gid -> groupManagementRoomId = gid },
                                onManageGroupMember = { gid, member -> managingGroupMember = gid to member },
                                onCustomMuteGroupMember = { gid, member -> customMuteGroupMember = gid to member },
                                onOpenGroupAnnouncements = { gid -> groupAnnouncementsRoomId = gid },
                                onOpenGroupEssence = { gid -> groupEssenceRoomId = gid },
                                onOpenGroupAlbum = { gid -> groupAlbumRoomId = gid },
                                onOpenGroupFiles = { gid -> groupFilesRoomId = gid },
                                onOpenMediaGallery = { gid -> mediaGalleryRoomId = gid },
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onOpenVideoViewer = { target -> videoViewerTarget = target },
                                onOpenForward = { card -> forwardCardDialog = card },
                                onOpenForwardTargets = { msgs -> forwardTargetsMessages = msgs },
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                stickerPanelContent = { onInsertFace, onBackspace, onClose ->
                                    if (selectedRoom != null) {
                                        StickerPanel(
                                            store = store,
                                            roomId = selectedRoom.roomId,
                                            onInsertFaceToken = onInsertFace,
                                            onBackspace = onBackspace,
                                            onSendSuperEmoji = { faceId ->
                                                val lottieCode = QqFaceCatalog.buildSuperEmojiMessage(faceId)
                                                if (lottieCode != null) {
                                                    store.recordRecentQqFace(faceId)
                                                    store.sendMessage(selectedRoom.roomId, lottieCode)
                                                    onClose()
                                                }
                                            },
                                            onClose = onClose,
                                            onPanelPress = { stickerPanelPressInside = true },
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )

                            if (selectedRoom != null && prefsState.rightSidePanelExpanded) {
                                ResizerHandle(
                                    onDragDeltaDp = { delta ->
                                        rightWidthDp = (rightWidthDp - delta)
                                            .coerceIn(MIN_RIGHT_PANEL_WIDTH_DP, MAX_RIGHT_PANEL_WIDTH_DP)
                                    },
                                    onDragFinished = { store.setRightSidePanelWidthDp(rightWidthDp) },
                                )
                                RightSidePanel(
                                    store = store,
                                    room = selectedRoom,
                                    onOpenGroupManagement = { gid -> groupManagementRoomId = gid },
                                    onManageGroupMember = { gid, member -> managingGroupMember = gid to member },
                                    onCustomMuteMember = { gid, member -> customMuteGroupMember = gid to member },
                                    onOpenGroupAnnouncements = { gid -> groupAnnouncementsRoomId = gid },
                                    onOpenGroupEssence = { gid -> groupEssenceRoomId = gid },
                                    onOpenGroupAlbum = { gid -> groupAlbumRoomId = gid },
                                    onOpenGroupHonor = { gid -> groupHonorRoomId = gid },
                                    onOpenGroupActiveData = { gid -> groupActiveDataRoomId = gid },
                                    onOpenGroupFiles = { gid -> groupFilesRoomId = gid },
                                    onOpenMediaGallery = { gid -> mediaGalleryRoomId = gid },
                                    onOpenSessionSearch = { showSessionSearch = true },
                                    onOpenUserProfile = { tgt -> profileTarget = tgt },
                                    onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                    onMentionMember = { member ->
                                        mentionSeq += 1
                                        externalMentionRequest = mentionSeq.toLong() to member
                                    },
                                    modifier = Modifier.width(rightWidthDp.dp),
                                )
                            }
                        }

                        // 左缘自动隐藏导航岛
                        LeftNavAutoHideOverlay(
                            mode = prefsState.leftNavMode,
                            store = store,
                            onOpenSelfProfile = openSelfProfile,
                            onOpenContacts = { showContactsDialog = true },
                            onOpenGlobalSearch = { showGlobalSearch = true },
                            onOpenGroupManager = { showGroupManager = true },
                            onOpenSettings = { showSettingsTab = 0 },
                            onFilterSelected = { showGroupAssistant = false },
                        )

                        // 无边框右上角窗口控制胶囊（悬浮唤出 / 常驻）
                        WindowControlsOverlay(
                            mode = prefsState.titleBarMode,
                            isMaximized = windowState.placement == WindowPlacement.Maximized,
                            onMinimize = { window.extendedState = Frame.ICONIFIED },
                            onToggleMaximize = {
                                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                    WindowPlacement.Floating
                                } else {
                                    WindowPlacement.Maximized
                                }
                            },
                            onClose = { handleCloseRequest() },
                        )

                        // 拖拽文件悬浮提示
                        AnimatedVisibility(
                            visible = isDraggingFilesOver,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            GlassPanel(elevated = true, shape = RoundedCornerShape(16.dp)) {
                                Text(
                                    text = "松开鼠标以添加附件到当前会话",
                                    fontSize = 15.sp,
                                    color = liuli.brand,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                                )
                            }
                        }

                        // 悬浮 Toast 胶囊
                        AnimatedVisibility(
                            visible = toastMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 18.dp),
                        ) {
                            GlassPanel(elevated = true, shape = RoundedCornerShape(20.dp)) {
                                Text(
                                    text = toastMessage.orEmpty(),
                                    fontSize = 12.sp,
                                    color = liuli.onGlass,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // 全部桌面弹窗宿主
                        val setupState = store.sessionState as? BridgeSessionState.NeedSetup
                        if (store.showLoginDialog && setupState != null) {
                            BridgeLoginDialog(
                                state = setupState,
                                onDismiss = store::dismissLoginDialog,
                                onSubmitLogin = store::submitBridgeLogin,
                                onConfirmQrScanned = store::confirmQrScanned,
                                onSendSmsCode = store::sendSmsCode,
                                onSubmitSms = store::submitSmsCode,
                                onCompleteNtVerify = store::completeNtOrUrlVerify,
                                onCompleteDeviceVerify = store::completeDeviceVerify,
                                onSubmitSliderTicket = store::submitSliderTicket,
                                onCancelSliderChallenge = store::cancelSliderChallenge,
                                onRandomDevice = store::randomDevice,
                                onToast = store::emitLocalToast,
                            )
                        }

                        val settingsTab = showSettingsTab
                        if (settingsTab != null) {
                            SettingsDialog(
                                store = store,
                                paths = paths,
                                initialTab = settingsTab,
                                detectedDisplayScale = detectedDisplayScale,
                                onRedetectDisplayScale = { scaleDetectSeq += 1 },
                                onOpenSelfProfile = {
                                    val uin = store.selfAccount?.uin
                                    if (uin != null && uin > 0L) {
                                        profileTarget = UserProfileTarget(uin, store.selfAccount?.nick.orEmpty())
                                    }
                                },
                                onDismiss = { showSettingsTab = null },
                            )
                        }

                        if (showContactsDialog) {
                            ContactsDialog(
                                store = store,
                                onOpenContact = { contact -> store.openContact(contact) },
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onDismiss = { showContactsDialog = false },
                            )
                        }

                        if (showGlobalSearch) {
                            GlobalSearchDialog(
                                store = store,
                                onJumpToMessage = { rId, mId, nameHint ->
                                    store.openRoomAndJumpToMessage(rId, mId, nameHint)
                                },
                                onDismiss = { showGlobalSearch = false },
                            )
                        }

                        if (showGroupManager) {
                            ChatGroupManagerDialog(
                                store = store,
                                onDismiss = { showGroupManager = false },
                            )
                        }

                        val activeManageRoom = groupManagementRoomId?.let { gid ->
                            store.rooms.firstOrNull { it.roomId == gid }
                        }
                        if (activeManageRoom != null) {
                            GroupManagementDialog(
                                room = activeManageRoom,
                                store = store,
                                onOpenAnnouncements = { groupAnnouncementsRoomId = activeManageRoom.roomId },
                                onOpenEssence = { groupEssenceRoomId = activeManageRoom.roomId },
                                onOpenAlbum = { groupAlbumRoomId = activeManageRoom.roomId },
                                onOpenHonor = { groupHonorRoomId = activeManageRoom.roomId },
                                onOpenActiveData = { groupActiveDataRoomId = activeManageRoom.roomId },
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onDismiss = { groupManagementRoomId = null },
                            )
                        }

                        val activeMemberPair = managingGroupMember
                        if (activeMemberPair != null) {
                            val (gid, targetMember) = activeMemberPair
                            val gName = store.rooms.firstOrNull { it.roomId == gid }?.roomName ?: gid.toString()
                            GroupMemberManageDialog(
                                roomId = gid,
                                groupName = gName,
                                member = targetMember,
                                store = store,
                                onDismiss = { managingGroupMember = null },
                            )
                        }

                        val activeCustomMutePair = customMuteGroupMember
                        if (activeCustomMutePair != null) {
                            val (gid, targetMember) = activeCustomMutePair
                            val gName = store.rooms.firstOrNull { it.roomId == gid }?.roomName ?: gid.toString()
                            GroupMemberCustomMuteDialog(
                                roomId = gid,
                                groupName = gName,
                                member = targetMember,
                                store = store,
                                onDismiss = { customMuteGroupMember = null },
                            )
                        }

                        val activeAnnounceRoom = groupAnnouncementsRoomId
                        if (activeAnnounceRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeAnnounceRoom }?.roomName
                                ?: activeAnnounceRoom.toString()
                            GroupAnnouncementsDialog(
                                roomId = activeAnnounceRoom,
                                groupName = gName,
                                store = store,
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { groupAnnouncementsRoomId = null },
                            )
                        }

                        val activeEssenceRoom = groupEssenceRoomId
                        if (activeEssenceRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeEssenceRoom }?.roomName
                                ?: activeEssenceRoom.toString()
                            GroupEssenceDialog(
                                roomId = activeEssenceRoom,
                                groupName = gName,
                                store = store,
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onDismiss = { groupEssenceRoomId = null },
                            )
                        }

                        val activeAlbumRoom = groupAlbumRoomId
                        if (activeAlbumRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeAlbumRoom }?.roomName
                                ?: activeAlbumRoom.toString()
                            GroupAlbumDialog(
                                roomId = activeAlbumRoom,
                                groupName = gName,
                                store = store,
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { groupAlbumRoomId = null },
                            )
                        }

                        val activeHonorRoom = groupHonorRoomId
                        if (activeHonorRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeHonorRoom }?.roomName
                                ?: activeHonorRoom.toString()
                            GroupHonorDialog(
                                roomId = activeHonorRoom,
                                groupName = gName,
                                store = store,
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onDismiss = { groupHonorRoomId = null },
                            )
                        }

                        val activeDataRoom = groupActiveDataRoomId
                        if (activeDataRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeDataRoom }?.roomName
                                ?: activeDataRoom.toString()
                            GroupActiveDataDialog(
                                roomId = activeDataRoom,
                                groupName = gName,
                                store = store,
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onDismiss = { groupActiveDataRoomId = null },
                            )
                        }

                        val activeGfsRoom = groupFilesRoomId
                        if (activeGfsRoom != null) {
                            val gName = store.rooms.firstOrNull { it.roomId == activeGfsRoom }?.roomName
                                ?: activeGfsRoom.toString()
                            GroupFilesDialog(
                                roomId = activeGfsRoom,
                                groupName = gName,
                                store = store,
                                onDismiss = { groupFilesRoomId = null },
                            )
                        }

                        val activeMediaGalleryRoom = mediaGalleryRoomId
                        if (activeMediaGalleryRoom != null) {
                            DesktopRoomMediaGalleryDialog(
                                roomId = activeMediaGalleryRoom,
                                store = store,
                                fallbackMessages = store.messagesFor(activeMediaGalleryRoom),
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { mediaGalleryRoomId = null },
                            )
                        }

                        val fwdCard = forwardCardDialog
                        if (fwdCard != null) {
                            ForwardMessagesDialog(
                                initialCard = fwdCard,
                                store = store,
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onOpenUserProfile = { tgt -> profileTarget = tgt },
                                onOpenVideoViewer = { target -> videoViewerTarget = target },
                                onOpenForwardTargets = { msgs -> forwardTargetsMessages = msgs },
                                onDismiss = { forwardCardDialog = null },
                            )
                        }

                        val fwdMsgs = forwardTargetsMessages
                        if (fwdMsgs != null && fwdMsgs.isNotEmpty()) {
                            ForwardTargetDialog(
                                messages = fwdMsgs,
                                sourceRoomId = selectedRoom?.roomId ?: fwdMsgs.first().roomId,
                                store = store,
                                onDismiss = { forwardTargetsMessages = null },
                            )
                        }

                        val profTgt = profileTarget
                        if (profTgt != null) {
                            UserProfileDialog(
                                target = profTgt,
                                store = store,
                                onStartPrivateChat = { uid, nick -> store.openPrivateChat(uid, nick) },
                                onMentionInGroup = if (selectedRoom != null && selectedRoom.roomId == profTgt.sourceGroupId) {
                                    { uid, nick ->
                                        mentionSeq += 1
                                        externalMentionRequest = mentionSeq.toLong() to GroupMember(
                                            userId = uid,
                                            nickname = nick,
                                        )
                                    }
                                } else null,
                                onManageGroupMember = { gid, member -> managingGroupMember = gid to member },
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { profileTarget = null },
                            )
                        }

                        val imgViewer = viewerState
                        if (imgViewer != null) {
                            ImageViewerDialog(
                                urls = imgViewer.first,
                                initialIndex = imgViewer.second,
                                store = store,
                                onOpenPhotoWall = selectedRoom?.let { r ->
                                    { mediaGalleryRoomId = r.roomId }
                                },
                                onDismiss = { viewerState = null },
                            )
                        }

                        val vidViewer = videoViewerTarget
                        if (vidViewer != null) {
                            VideoViewerDialog(
                                target = vidViewer,
                                store = store,
                                onDismiss = { videoViewerTarget = null },
                            )
                        }
                    }
                }
            }
        }
    }
}
