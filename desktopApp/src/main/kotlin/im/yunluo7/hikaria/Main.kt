// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.ui.platform.LocalPlatformPrefetchScheduler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryCodec
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.DesktopAccountRegistryStore
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.data.GithubActionsUpdateClient
import im.yunluo7.hikaria.data.GithubActionsUpdateController
import im.yunluo7.hikaria.data.MAX_RIGHT_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MAX_ROOMS_PANE_WIDTH_DP
import im.yunluo7.hikaria.data.MAX_UI_SCALE
import im.yunluo7.hikaria.data.MIN_RIGHT_PANEL_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_ROOMS_PANE_WIDTH_DP
import im.yunluo7.hikaria.data.MIN_UI_SCALE
import im.yunluo7.hikaria.data.SharedMemoryCaches
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.platform.DesktopDisplayScale
import im.yunluo7.hikaria.platform.DesktopMemoryTrimmer
import im.yunluo7.hikaria.platform.DesktopNotificationService
import im.yunluo7.hikaria.platform.DesktopPrefetchScheduler
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DetectedDisplayScale
import im.yunluo7.hikaria.platform.DisplayMonitorHint
import im.yunluo7.hikaria.platform.macos.MacOsAppLifecycle
import im.yunluo7.hikaria.platform.macos.MacOsApplicationMenuBar
import im.yunluo7.hikaria.platform.macos.MacOsKeyboardPolicy
import im.yunluo7.hikaria.platform.macos.MacOsNativeBridge
import im.yunluo7.hikaria.platform.macos.MacOsStatusBarTray
import im.yunluo7.hikaria.platform.macos.MacOsWindowIntegration
import im.yunluo7.hikaria.platform.snapUiScale
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.platform.DesktopPaths
import im.yunluo7.hikaria.platform.DesktopExternalDropCodec
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.ExternalDropHintKind
import im.yunluo7.hikaria.platform.DesktopAppRestarter
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.DesktopTouchBridge
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.platform.LocalWindowDeepHibernating
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.DesktopVoicePlaybackController
import im.yunluo7.hikaria.platform.DesktopVoicePlayer
import im.yunluo7.hikaria.platform.LinuxSkikoFrameLimiterGuard
import im.yunluo7.hikaria.platform.LinuxStatusNotifierTray
import im.yunluo7.hikaria.platform.SkikoMonotonicFrameTimeGuard
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.platform.TraySnapshot
import im.yunluo7.hikaria.platform.WindowsAutoStartManager
import im.yunluo7.hikaria.platform.WindowsNativeTray
import im.yunluo7.hikaria.platform.WindowsSkikoRenderGuard
import im.yunluo7.hikaria.platform.WindowsWindowIntegration
import im.yunluo7.hikaria.platform.computeEffectiveWindowMinimumSizeDp
import im.yunluo7.hikaria.platform.currentDesktopAppBuild
import im.yunluo7.hikaria.platform.desktopUpdateController
import im.yunluo7.hikaria.ui.chat.ChatPane
import im.yunluo7.hikaria.ui.chat.ComposerTextInsertRequest
import im.yunluo7.hikaria.ui.chat.DesktopDragAndDropController
import im.yunluo7.hikaria.ui.chat.DesktopDragOverlay
import im.yunluo7.hikaria.ui.chat.DesktopVideoViewerTarget
import im.yunluo7.hikaria.ui.chat.ExternalDragVisualState
import im.yunluo7.hikaria.ui.chat.ImageViewerDialog
import im.yunluo7.hikaria.ui.chat.LocalDesktopDragController
import im.yunluo7.hikaria.ui.chat.PendingAttachmentItem
import im.yunluo7.hikaria.ui.chat.RoomsPane
import im.yunluo7.hikaria.ui.chat.StickerPanel
import im.yunluo7.hikaria.ui.chat.VideoViewerDialog
import im.yunluo7.hikaria.ui.chat.applyExternalDropPayloadToComposer
import im.yunluo7.hikaria.ui.chat.applyInAppDragPayloadToComposer
import im.yunluo7.hikaria.ui.chat.externalDropBannerText
import im.yunluo7.hikaria.ui.chat.resolveEffectiveWindowFocused
import im.yunluo7.hikaria.ui.chat.shouldAutoFocusComposer
import im.yunluo7.hikaria.ui.chat.tryPasteClipboardMediaToAttachments
import im.yunluo7.hikaria.ui.components.LeftNavAutoHideOverlay
import im.yunluo7.hikaria.ui.components.LeftNavPinnedIsland
import im.yunluo7.hikaria.ui.components.LocalAiAssistantAvatarBase64
import im.yunluo7.hikaria.ui.components.ResizerHandle
import im.yunluo7.hikaria.ui.components.RightSidePanel
import im.yunluo7.hikaria.ui.components.WallpaperLayer
import im.yunluo7.hikaria.ui.components.rememberDecodedWallpaperImageBitmap
import im.yunluo7.hikaria.ui.components.rememberStaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.components.WindowControlsOverlay
import im.yunluo7.hikaria.ui.components.HikariaWindowDragArea
import im.yunluo7.hikaria.ui.dialogs.AddAccountDialog
import im.yunluo7.hikaria.ui.dialogs.BridgeLoginDialog
import im.yunluo7.hikaria.ui.dialogs.ChatGroupManagerDialog
import im.yunluo7.hikaria.ui.dialogs.ContactsDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopRoomMediaGalleryDialog
import im.yunluo7.hikaria.ui.dialogs.DesktopUpdateCheckPanel
import im.yunluo7.hikaria.ui.dialogs.AiForwardSummaryDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardMessagesDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetDialog
import im.yunluo7.hikaria.ui.dialogs.ForwardTargetRequest
import im.yunluo7.hikaria.ui.dialogs.GlobalSearchDialog
import im.yunluo7.hikaria.ui.dialogs.GroupActiveDataDialog
import im.yunluo7.hikaria.ui.dialogs.GroupAlbumDialog
import im.yunluo7.hikaria.ui.dialogs.GroupAnnouncementsDialog
import im.yunluo7.hikaria.ui.dialogs.GroupEssenceDialog
import im.yunluo7.hikaria.ui.dialogs.GroupFilesDialog
import im.yunluo7.hikaria.ui.dialogs.GroupHonorDialog
import im.yunluo7.hikaria.ui.dialogs.GroupManagementDialog
import im.yunluo7.hikaria.ui.dialogs.GroupProfileDialog
import im.yunluo7.hikaria.ui.dialogs.GroupMemberCustomMuteDialog
import im.yunluo7.hikaria.ui.dialogs.GroupMemberManageDialog
import im.yunluo7.hikaria.ui.dialogs.SETTINGS_TAB_ACCOUNTS
import im.yunluo7.hikaria.ui.dialogs.SETTINGS_TAB_AI
import im.yunluo7.hikaria.ui.dialogs.SettingsDialog
import im.yunluo7.hikaria.ui.dialogs.UserProfileDialog
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalPreBlurredPanelSnapshot
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalWindowLiveResizing
import im.yunluo7.hikaria.ui.liquid.LocalWindowSceneBackdrop
import im.yunluo7.hikaria.ui.liquid.WindowSceneBackdropController
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.DesktopImageLoaderHolder
import im.yunluo7.hikaria.ui.media.LocalDesktopImageLoader
import im.yunluo7.hikaria.ui.media.LocalLoadOriginalImagesByDefault
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import im.yunluo7.hikaria.voice.DesktopVoiceCallWindows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.Text
import java.awt.Color as AwtColor
import java.awt.Dimension
import java.awt.Frame
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.beans.PropertyChangeListener
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.system.exitProcess

private fun loadBundledAppIconPainter(): BitmapPainter? = runCatching {
    DesktopPlatform::class.java.getResourceAsStream("/icons/hikaria.png")?.use { stream ->
        val bmp = SkiaImage.makeFromEncoded(stream.readBytes()).use { it.toComposeImageBitmap() }
        BitmapPainter(bmp)
    }
}.getOrNull()

private fun buildPendingAttachmentFromFile(file: File): PendingAttachmentItem {
    val mime = DesktopPlatform.guessMimeType(file)
    val (isImage, isVideo) = DesktopExternalDropCodec.classifyPendingAttachmentKind(file, mime)
    return PendingAttachmentItem(
        id = UUID.randomUUID().toString(),
        file = file,
        mimeType = mime,
        isImage = isImage,
        isVideo = isVideo,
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

@Immutable
private data class MainWindowChromePrefs(
    val themeMode: ThemeMode,
    val colorSource: ColorSource,
    val seedColor: Int,
    val liquidGlassEnabled: Boolean,
    val dropletAnimationEnabled: Boolean,
    val followSystemUiScale: Boolean,
    val uiScale: Float,
    val chatFontSizeSp: Float,
    val chatMediaPreviewScale: Float,
    val showMessageSeconds: Boolean,
    val chatTextDisplayOptions: ChatTextDisplayOptions,
    val animatedEmojiEnabled: Boolean,
    val globalChatWallpaper: ChatWallpaper,
    val roomChatWallpapers: Map<Long, ChatWallpaper>,
    val colorRoles: LiuliColorRoles,
    val glassSettings: LiuliGlassSettings,
    val titleBarMode: WindowTitleBarMode,
    val leftNavMode: LeftNavMode,
    val rightSidePanelExpanded: Boolean,
    val roomsPaneWidthDp: Float,
    val rightSidePanelWidthDp: Float,
    val loadOriginalImagesByDefault: Boolean,
) {
    fun effectiveWallpaperFor(roomId: Long): ChatWallpaper = roomChatWallpapers[roomId] ?: globalChatWallpaper

    companion object {
        fun from(prefs: AppPreferencesState): MainWindowChromePrefs = MainWindowChromePrefs(
            themeMode = prefs.themeMode,
            colorSource = prefs.colorSource,
            seedColor = prefs.seedColor,
            liquidGlassEnabled = prefs.liquidGlassEnabled,
            dropletAnimationEnabled = prefs.dropletAnimationEnabled,
            followSystemUiScale = prefs.followSystemUiScale,
            uiScale = prefs.uiScale,
            chatFontSizeSp = prefs.chatFontSizeSp,
            chatMediaPreviewScale = prefs.chatMediaPreviewScale,
            showMessageSeconds = prefs.showMessageSeconds,
            chatTextDisplayOptions = prefs.chatTextDisplayOptions,
            animatedEmojiEnabled = prefs.animatedEmojiEnabled,
            globalChatWallpaper = prefs.globalChatWallpaper,
            roomChatWallpapers = prefs.roomChatWallpapers,
            colorRoles = prefs.colorRoles,
            glassSettings = prefs.glassSettings,
            titleBarMode = prefs.titleBarMode,
            leftNavMode = prefs.leftNavMode,
            rightSidePanelExpanded = prefs.rightSidePanelExpanded,
            roomsPaneWidthDp = prefs.roomsPaneWidthDp,
            rightSidePanelWidthDp = prefs.rightSidePanelWidthDp,
            loadOriginalImagesByDefault = prefs.loadOriginalImagesByDefault,
        )
    }
}

/**
 * 串行化原生托盘的 start / update / close 生命周期，避免并发无序更新与退出中途启动导致的原生资源泄漏。
 */
private class NativeTrayLifecycleController(
    private val linuxTray: LinuxStatusNotifierTray?,
    private val windowsTray: WindowsNativeTray?,
    private val macTray: MacOsStatusBarTray?,
) {
    private val lock = Any()
    private val closed = AtomicBoolean(false)
    val dispatcher = Dispatchers.IO.limitedParallelism(1)

    fun startLinux(snapshot: TraySnapshot, onAction: (TrayAction) -> Unit): Boolean {
        val tray = linuxTray ?: return false
        return synchronized(lock) {
            if (closed.get()) return@synchronized false
            val ok = runCatching { tray.start(snapshot, onAction) }.getOrDefault(false)
            if (ok && closed.get()) {
                runCatching { tray.close() }
                return@synchronized false
            }
            ok
        }
    }

    fun updateLinux(snapshot: TraySnapshot) {
        val tray = linuxTray ?: return
        synchronized(lock) {
            if (closed.get()) return
            runCatching { tray.update(snapshot) }
        }
    }

    fun startWindows(snapshot: TraySnapshot, onAction: (TrayAction) -> Unit): Boolean {
        val tray = windowsTray ?: return false
        return synchronized(lock) {
            if (closed.get()) return@synchronized false
            val ok = runCatching { tray.start(snapshot, onAction) }.getOrDefault(false)
            if (ok && closed.get()) {
                runCatching { tray.close() }
                return@synchronized false
            }
            ok
        }
    }

    fun updateWindows(snapshot: TraySnapshot) {
        val tray = windowsTray ?: return
        synchronized(lock) {
            if (closed.get()) return
            runCatching { tray.update(snapshot) }
        }
    }

    fun startMac(snapshot: TraySnapshot, onAction: (TrayAction) -> Unit): Boolean {
        val tray = macTray ?: return false
        return synchronized(lock) {
            if (closed.get()) return@synchronized false
            val ok = runCatching { tray.start(snapshot, onAction) }.getOrDefault(false)
            if (ok && closed.get()) {
                runCatching { tray.close() }
                return@synchronized false
            }
            ok
        }
    }

    fun updateMac(snapshot: TraySnapshot) {
        val tray = macTray ?: return
        synchronized(lock) {
            if (closed.get()) return
            runCatching { tray.update(snapshot) }
        }
    }

    fun closeAll() {
        closed.set(true)
        synchronized(lock) {
            runCatching { linuxTray?.close() }
            runCatching { windowsTray?.close() }
            runCatching { macTray?.close() }
        }
    }
}

@Composable
private fun ApplicationScope.DesktopTrayHost(
    store: AppStore,
    isLinuxOs: Boolean,
    isWindowsOs: Boolean,
    isMacOs: Boolean,
    trayController: NativeTrayLifecycleController,
    hasLinuxTray: Boolean,
    hasWindowsTray: Boolean,
    hasMacTray: Boolean,
    awtTraySupported: Boolean,
    trayState: TrayState,
    isTrayActiveRef: AtomicBoolean,
    useAwtTrayForNotifRef: AtomicBoolean,
    onShowMainWindow: () -> Unit,
    onDispatchTrayAction: (TrayAction) -> Unit,
) {
    var linuxTrayActive by remember { mutableStateOf(false) }
    var linuxTrayChecked by remember { mutableStateOf(!isLinuxOs) }
    var windowsTrayActive by remember { mutableStateOf(false) }
    var macTrayActive by remember { mutableStateOf(false) }
    var macTrayChecked by remember { mutableStateOf(!isMacOs) }

    val useAwtTray = !isWindowsOs && linuxTrayChecked && !linuxTrayActive && macTrayChecked && !macTrayActive && awtTraySupported
    val isTrayActive = linuxTrayActive || windowsTrayActive || macTrayActive || useAwtTray

    SideEffect {
        isTrayActiveRef.set(isTrayActive)
        useAwtTrayForNotifRef.set(!isWindowsOs && !isMacOs && linuxTrayChecked && !linuxTrayActive && awtTraySupported)
    }

    val latestDispatch by rememberUpdatedState(onDispatchTrayAction)

    val traySnapshotState = remember(store) {
        derivedStateOf {
            DesktopTrayMenuBuilder.buildSnapshot(
                accountNick = store.selfAccount?.nick,
                accountUin = store.selfAccount?.uin,
                rooms = store.rooms,
                prefs = store.prefsState,
                isBridgeConnected = store.isBridgeConnected,
                onlineStatus = store.currentOnlineStatus,
                notificationMode = store.effectiveNotificationMode,
            )
        }
    }
    val latestSnapshotState by rememberUpdatedState(traySnapshotState)

    DisposableEffect(Unit) {
        onDispose {
            linuxTrayActive = false
            windowsTrayActive = false
            macTrayActive = false
            trayController.closeAll()
        }
    }

    if (isLinuxOs && hasLinuxTray) {
        LaunchedEffect(Unit) {
            val initialSnapshot = latestSnapshotState.value
            val active = withContext(trayController.dispatcher) {
                trayController.startLinux(initialSnapshot) { action -> latestDispatch(action) }
            }
            linuxTrayActive = active
            linuxTrayChecked = true
            if (!active) return@LaunchedEffect
            snapshotFlow { latestSnapshotState.value }
                .distinctUntilChanged()
                .conflate()
                .collect { next ->
                    withContext(trayController.dispatcher) {
                        trayController.updateLinux(next)
                    }
                }
        }
    }

    if (isWindowsOs && hasWindowsTray) {
        LaunchedEffect(Unit) {
            val initialSnapshot = latestSnapshotState.value
            val active = withContext(trayController.dispatcher) {
                trayController.startWindows(initialSnapshot) { action -> latestDispatch(action) }
            }
            windowsTrayActive = active
            if (!active) return@LaunchedEffect
            snapshotFlow { latestSnapshotState.value }
                .distinctUntilChanged()
                .conflate()
                .collect { next ->
                    withContext(trayController.dispatcher) {
                        trayController.updateWindows(next)
                    }
                }
        }
    }

    if (isMacOs && hasMacTray) {
        LaunchedEffect(Unit) {
            val initialSnapshot = latestSnapshotState.value
            val active = withContext(trayController.dispatcher) {
                trayController.startMac(initialSnapshot) { action -> latestDispatch(action) }
            }
            macTrayActive = active
            macTrayChecked = true
            if (!active) return@LaunchedEffect
            snapshotFlow { latestSnapshotState.value }
                .distinctUntilChanged()
                .conflate()
                .collect { next ->
                    withContext(trayController.dispatcher) {
                        trayController.updateMac(next)
                    }
                }
        }
    }

    if (useAwtTray) {
        val traySnapshot = traySnapshotState.value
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
            onAction = onShowMainWindow,
            menu = { renderTrayMenuNodes(menuNodes, onAction = { latestDispatch(it) }) },
        )
    }
}

@Composable
private fun ExternalDragBannerOverlay(
    dragController: DesktopDragAndDropController,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    val hintKind by remember(dragController) {
        derivedStateOf { dragController.externalDragState?.hintKind }
    }
    AnimatedVisibility(
        visible = hintKind != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val hoveredRoom = dragController.hoveredRoomDropTarget
        GlassPanel(elevated = true, shape = RoundedCornerShape(16.dp)) {
            Text(
                text = if (hoveredRoom != null) {
                    "松开添加到「${hoveredRoom.roomName}」"
                } else {
                    externalDropBannerText(hintKind ?: ExternalDropHintKind.MIXED_OR_GENERIC)
                },
                fontSize = 15.sp,
                color = liuli.brand,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun MainToastOverlay(
    store: AppStore,
    activeAccountId: String,
    modifier: Modifier = Modifier,
) {
    val liuli = LocalLiuliPalette.current
    var toastMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(store, activeAccountId) {
        toastMessage = null
        store.toastEvents.collectLatest { msg ->
            toastMessage = msg
            delay(2600L)
            if (toastMessage == msg) {
                toastMessage = null
            }
        }
    }
    AnimatedVisibility(
        visible = toastMessage != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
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
}

@Composable
private fun LoginDialogHost(store: AppStore) {
    val setupState by remember(store) {
        derivedStateOf {
            if (store.showLoginDialog) store.activeLoginDialogState else null
        }
    }
    val active = setupState
    if (active != null) {
        BridgeLoginDialog(
            state = active,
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
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MacOsAppLifecycle.configurePreLaunchSystemProperties()
    WindowsSkikoRenderGuard.configurePreLaunchSystemProperties(DesktopPaths.default().globalPrefsFile)
    LinuxSkikoFrameLimiterGuard.install()
    SkikoMonotonicFrameTimeGuard.install()
    DesktopTouchBridge.install()
    DesktopInputFocusBridge.install()
    thread(isDaemon = true, name = "hikaria-restarter-preload") {
        runCatching { DesktopAppRestarter.preload() }
        runCatching { WindowsAutoStartManager.repairRegisteredPathIfNeeded() }
    }
    application {
        val basePaths = remember { DesktopPaths.default().apply { ensureDirectories() } }
        val registryStore = remember { DesktopAccountRegistryStore(basePaths.accountsRegistryFile) }
        var accountRegistry by remember {
            mutableStateOf(registryStore.load(DesktopPreferences(basePaths.globalPrefsFile)))
        }
        val activeAccountId = accountRegistry.activeId
        val paths = remember(activeAccountId) {
            basePaths.forAccount(activeAccountId).apply { ensureDirectories() }
        }
        val prefs = remember(paths) {
            DesktopPreferences(prefsFile = paths.prefsFile, globalPrefsFile = paths.globalPrefsFile)
        }
        val iconPainter = remember { loadBundledAppIconPainter() }
        remember(basePaths.cacheDir) {
            DesktopImageLoaderHolder.registerCacheRootDir(basePaths.cacheDir)
            Unit
        }

        val isLinuxOs = remember { LinuxStatusNotifierTray.isLinuxOs() }
        val linuxTray = remember { if (isLinuxOs) LinuxStatusNotifierTray() else null }
        val isWindowsOs = remember { WindowsNativeTray.isWindowsOs() }
        val windowsTray = remember { if (isWindowsOs) WindowsNativeTray() else null }
        val isMacOs = remember { DesktopPlatform.isMacOs() }
        val macTray = remember { if (isMacOs) MacOsStatusBarTray() else null }
        val trayController = remember { NativeTrayLifecycleController(linuxTray, windowsTray, macTray) }
        val awtTraySupported = remember {
            if (!isWindowsOs && !isMacOs) runCatching { SystemTray.isSupported() }.getOrDefault(false) else false
        }
        val isTrayActiveRef = remember { AtomicBoolean(false) }
        val useAwtTrayForNotifRef = remember { AtomicBoolean(false) }
        val trayState = rememberTrayState()
        var isWindowFocused by remember { mutableStateOf(true) }
        var isWindowVisible by remember { mutableStateOf(true) }
        var isWindowIconified by remember { mutableStateOf(false) }
        val isWindowHibernating = !isWindowVisible || isWindowIconified
        var isWindowDeepHibernating by remember { mutableStateOf(false) }
        var awtWindowRef by remember { mutableStateOf<java.awt.Window?>(null) }
        var storeRef by remember { mutableStateOf<AppStore?>(null) }
        var pendingNotificationRoom by remember { mutableStateOf<Pair<String, Long>?>(null) }
        var showAddAccountDialog by remember { mutableStateOf(false) }

        val notificationService = remember {
            DesktopNotificationService(
                trayStateProvider = {
                    if (useAwtTrayForNotifRef.get()) {
                        trayState
                    } else {
                        null
                    }
                },
                trayNotificationSender = if (isWindowsOs) {
                    { roomId: Long, title: String, body: String, iconPath: String? ->
                        windowsTray?.showNotification(title, body, roomId, iconPath)
                    }
                } else {
                    null
                },
                isWindowFocusedProvider = { isWindowVisible && isWindowFocused },
                onPermissionChanged = { granted -> storeRef?.onNotificationPermissionChanged(granted) },
                onMacBackgroundRoomNotification = { macTray?.requestAttention(critical = false) },
            )
        }
        val store = remember(activeAccountId) {
            AppStore(
                prefs = prefs,
                paths = paths,
                notificationHook = notificationService,
                accountId = activeAccountId,
                onAccountIdentityChanged = { id, uin, nick, url ->
                    var next = accountRegistry.withIdentity(id, uin, nick)
                    if (url.isNotBlank()) {
                        next = next.withServerUrl(id, url)
                    }
                    if (next != accountRegistry) {
                        accountRegistry = next
                        registryStore.save(next)
                    }
                },
            ).also {
                storeRef = it
                DesktopVoicePlaybackController.initSpeed(it.prefsState.voicePlaybackSpeed)
                DesktopVideoEngine.setCustomFfmpegPath(it.prefsState.customFfmpegPath)
            }
        }
        DisposableEffect(store) {
            onDispose {
                store.close()
            }
        }

    val initialWindowWidthDp = remember { store.prefsState.windowWidthDp.dp }
    val initialWindowHeightDp = remember { store.prefsState.windowHeightDp.dp }
    val windowState = rememberWindowState(
        width = initialWindowWidthDp,
        height = initialWindowHeightDp,
        position = WindowPosition.Aligned(Alignment.Center),
    )

    // 全局 UI 与弹窗状态（放在 application 级，确保切换无边框/原生标题栏时不丢失会话上下文）
    val pendingAttachments = remember { mutableStateListOf<PendingAttachmentItem>() }
    var showSessionSearch by remember { mutableStateOf(false) }
    var showStickerPanel by remember { mutableStateOf(false) }
    var stickerPanelPressInside by remember { mutableStateOf(false) }
    var externalMentionRequest by remember { mutableStateOf<Pair<Long, GroupMember>?>(null) }
    var mentionSeq by remember { mutableIntStateOf(0) }
    var externalSenderHistoryRequest by remember { mutableStateOf<Pair<Long, Pair<Long, String>>?>(null) }
    var senderHistorySeq by remember { mutableIntStateOf(0) }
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
    var forwardTargetRequest by remember { mutableStateOf<ForwardTargetRequest?>(null) }
    var profileTarget by remember { mutableStateOf<UserProfileTarget?>(null) }
    var groupProfileRoomId by remember { mutableStateOf<Long?>(null) }
    var viewerState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var videoViewerTarget by remember { mutableStateOf<DesktopVideoViewerTarget?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val dragController = remember { DesktopDragAndDropController() }
    var dropTextRequest by remember { mutableStateOf<ComposerTextInsertRequest?>(null) }
    var dropTextSeq by remember { mutableLongStateOf(0L) }
    var skipNextRoomClearForRoomId by remember { mutableStateOf<Long?>(null) }
    val appScope = rememberCoroutineScope()

    val isLoginSetupOpen by remember(store) {
        derivedStateOf {
            store.showLoginDialog && store.activeLoginDialogState != null
        }
    }

    fun hasAnyModalOpen(): Boolean = showSettingsTab != null ||
        showAddAccountDialog ||
        showAboutDialog ||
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
        forwardTargetRequest != null ||
        profileTarget != null ||
        groupProfileRoomId != null ||
        viewerState != null ||
        videoViewerTarget != null ||
        isLoginSetupOpen

    val chromePrefs by remember(store) {
        derivedStateOf { MainWindowChromePrefs.from(store.prefsState) }
    }

    var lastNonNativeTitleBarMode by remember {
        mutableStateOf(
            chromePrefs.titleBarMode.takeIf { it != WindowTitleBarMode.NATIVE }
                ?: WindowTitleBarMode.HOVER_CAPSULE,
        )
    }
    LaunchedEffect(chromePrefs.titleBarMode) {
        if (chromePrefs.titleBarMode != WindowTitleBarMode.NATIVE) {
            lastNonNativeTitleBarMode = chromePrefs.titleBarMode
        }
    }

    fun showMainWindow(roomId: Long? = null, openSettings: Boolean = false) {
        isWindowDeepHibernating = false
        isWindowIconified = false
        isWindowVisible = true
        isWindowFocused = true
        DesktopMemoryTrimmer.cancelPendingGcHint()
        SkikoMonotonicFrameTimeGuard.cancelGpuCachePurge(awtWindowRef)
        val currentStore = storeRef ?: store
        currentStore.setAppInForeground(true)
        if (isMacOs) {
            MacOsNativeBridge.activateApp()
        }
        awtWindowRef?.let { win ->
            if (win is Frame) {
                win.extendedState = win.extendedState and Frame.ICONIFIED.inv()
            }
            win.isVisible = true
            win.toFront()
            DesktopInputFocusBridge.focusComposeWindow(win)
        }
        if (roomId != null && roomId != 0L) {
            currentStore.openRoom(roomId)
        }
        if (openSettings) {
            showSettingsTab = 0
        } else {
            windowFocusGainSeq += 1L
        }
    }

    fun switchAccount(targetId: String) {
        if (targetId == activeAccountId || accountRegistry.find(targetId) == null) return
        SharedMemoryCaches.clearAll()
        DesktopMemoryTrimmer.trim(store = null, aggressive = true, scheduleGcHintOnAggressive = false)
        val nextRegistry = accountRegistry.withActive(targetId)
        accountRegistry = nextRegistry
        registryStore.save(nextRegistry)
        showSettingsTab = null
    }

    fun addAccount(serverUrl: String, privateKey: String, label: String) {
        val cleanUrl = serverUrl.trim().ifEmpty { BridgeConfig.DEFAULT_BRIDGE_URL }
        val cleanKey = privateKey.trim()
        val cleanLabel = label.replace("\n", " ").trim().take(AccountRegistryState.MAX_LABEL_LENGTH)
        val newId = AccountRegistryCodec.newAccountId(accountRegistry.accounts.map { it.id })
        val newPaths = basePaths.forAccount(newId).apply { ensureDirectories() }
        val newPrefs = DesktopPreferences(prefsFile = newPaths.prefsFile, globalPrefsFile = newPaths.globalPrefsFile)
        val baseState = newPrefs.load()
        newPrefs.save(
            baseState.copy(
                bridgeConfig = BridgeConfig(serverUrl = cleanUrl, privateKey = cleanKey),
            ),
        )
        val created = AccountProfile(
            id = newId,
            label = cleanLabel,
            serverUrl = cleanUrl,
            createdAtMs = System.currentTimeMillis(),
        )
        val nextRegistry = accountRegistry.withAdded(created, activate = true)
        accountRegistry = nextRegistry
        registryStore.save(nextRegistry)
        showAddAccountDialog = false
        showSettingsTab = null
    }

    fun renameAccount(targetId: String, label: String) {
        val nextRegistry = accountRegistry.withRenamed(targetId, label)
        if (nextRegistry != accountRegistry) {
            accountRegistry = nextRegistry
            registryStore.save(nextRegistry)
        }
    }

    fun deleteAccount(targetId: String): Boolean {
        val nextRegistry = accountRegistry.withRemoved(targetId)
        if (nextRegistry == accountRegistry) return false
        if (targetId == activeAccountId) {
            // 先释放当前账号的数据库与缓存连接，避免 Windows 文件锁阻止删除
            storeRef?.close()
        }
        accountRegistry = nextRegistry
        registryStore.save(nextRegistry)
        basePaths.deleteAccountStorage(targetId)
        return true
    }

    LaunchedEffect(activeAccountId) {
        pendingAttachments.forEach { it.cleanupTempFile?.delete() }
        pendingAttachments.clear()
        DesktopVoicePlaybackController.stop()
        DesktopVoicePlayer.stop()
        externalMentionRequest = null
        externalSenderHistoryRequest = null
        showSessionSearch = false
        showStickerPanel = false
        showContactsDialog = false
        showGlobalSearch = false
        showGroupManager = false
        showGroupAssistant = false
        groupManagementRoomId = null
        managingGroupMember = null
        customMuteGroupMember = null
        groupAnnouncementsRoomId = null
        groupEssenceRoomId = null
        groupAlbumRoomId = null
        groupHonorRoomId = null
        groupActiveDataRoomId = null
        groupFilesRoomId = null
        mediaGalleryRoomId = null
        forwardCardDialog = null
        forwardTargetRequest = null
        profileTarget = null
        groupProfileRoomId = null
        viewerState = null
        videoViewerTarget = null
        dragController.clearAll()
    }

    LaunchedEffect(store, notificationService) {
        notificationService.bindRuntimeHandlers(
            mediaCacheProvider = { store.mediaCache },
            onOpenRoom = { notifAccountId, roomId ->
                if (notifAccountId != activeAccountId && accountRegistry.find(notifAccountId) != null) {
                    if (roomId != 0L) {
                        pendingNotificationRoom = notifAccountId to roomId
                    }
                    switchAccount(notifAccountId)
                    showMainWindow()
                } else {
                    showMainWindow(roomId = roomId)
                }
            },
            onMarkRoomRead = { notifAccountId, roomId ->
                if (notifAccountId == store.accountId && roomId != 0L) {
                    store.markRoomRead(roomId)
                }
            },
            onReplyRoom = { notifAccountId, roomId, reply ->
                if (notifAccountId == store.accountId && roomId != 0L && reply.isNotBlank()) {
                    store.markRoomRead(roomId)
                    store.sendMessageFromNotification(roomId, reply)
                }
            },
        )
    }

    LaunchedEffect(store) {
        store.setAppInForeground(isWindowVisible && isWindowFocused)
        store.connectIfConfigured()
        val pending = pendingNotificationRoom
        if (pending != null && pending.first == store.accountId && pending.second != 0L) {
            pendingNotificationRoom = null
            store.openRoom(pending.second)
        }
    }

    val autoCheckUpdates by remember(store) {
        derivedStateOf { store.prefsState.autoCheckUpdates }
    }
    LaunchedEffect(autoCheckUpdates, isWindowVisible) {
        if (!autoCheckUpdates || !isWindowVisible) return@LaunchedEffect
        val currentBuild = currentDesktopAppBuild()
        delay(GithubActionsUpdateController.DEFAULT_AUTO_CHECK_INITIAL_DELAY_MS)
        while (true) {
            desktopUpdateController.checkIfDue(currentBuild)
            delay(GithubActionsUpdateController.DEFAULT_AUTO_CHECK_POLL_TICK_MS)
        }
    }

    LaunchedEffect(store) {
        launch {
            snapshotFlow { store.selectedFilter }
                .distinctUntilChanged()
                .collect { showGroupAssistant = false }
        }
        launch {
            snapshotFlow { store.effectiveNotificationMode }
                .distinctUntilChanged()
                .collect { mode ->
                    if (mode != NotificationMode.QQ_NATIVE) {
                        showGroupAssistant = false
                    }
                }
        }
        launch {
            snapshotFlow { store.selectedRoomId }
                .distinctUntilChanged()
                .collect { currentRoomId ->
                    if (currentRoomId != null && skipNextRoomClearForRoomId == currentRoomId) {
                        skipNextRoomClearForRoomId = null
                    } else {
                        skipNextRoomClearForRoomId = null
                        pendingAttachments.forEach { it.cleanupTempFile?.delete() }
                        pendingAttachments.clear()
                    }
                    dragController.clearAll()
                    showSessionSearch = false
                    showStickerPanel = false
                }
        }
        if (isMacOs) {
            launch {
                snapshotFlow { store.prefsState.notificationsEnabled }
                    .distinctUntilChanged()
                    .collect { enabled ->
                        if (enabled) {
                            notificationService.requestPermissionIfSupported()
                        }
                    }
            }
        }
    }

    val quitInvoked = remember { AtomicBoolean(false) }

    fun cleanupBeforeExit() {
        val currentStore = storeRef ?: store
        currentStore.setWindowSizeDp(
            windowState.size.width.value,
            windowState.size.height.value,
        )
        trayController.closeAll()
        notificationService.close()
        currentStore.close()
        DesktopVoicePlaybackController.stop()
        DesktopVoicePlayer.stop()
    }

    fun quitApplication() {
        if (!quitInvoked.compareAndSet(false, true)) return
        cleanupBeforeExit()
        exitApplication()
    }

    fun restartApplication() {
        val currentStore = storeRef ?: store
        val command = DesktopAppRestarter.resolveRestartCommand()
        if (command == null) {
            currentStore.emitLocalToast("无法确定重启启动路径，请手动重启")
            return
        }
        if (!quitInvoked.compareAndSet(false, true)) return
        val relaunchResult = DesktopAppRestarter.relaunchDetachedAfterExit(command)
        if (relaunchResult.isFailure) {
            quitInvoked.set(false)
            val reason = relaunchResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "拉起新进程失败"
            currentStore.emitLocalToast("重启失败：$reason")
            return
        }
        cleanupBeforeExit()
        exitApplication()
        thread(isDaemon = true, name = "hikaria-restart-hard-exit") {
            runCatching { Thread.sleep(500L) }
            exitProcess(0)
        }
    }

    fun handleCloseRequest() {
        val currentStore = storeRef ?: store
        if (currentStore.prefsState.closeToTray && isTrayActiveRef.get()) {
            // Hide the window first so Tier-1 hibernation never flashes a blank frame before hiding.
            isWindowVisible = false
            isWindowFocused = false
            isWindowDeepHibernating = false
            awtWindowRef?.let { win ->
                if (win.isVisible) {
                    win.isVisible = false
                }
            }
            currentStore.setAppInForeground(false)
            DesktopMemoryTrimmer.trim(
                store = currentStore,
                aggressive = true,
                deepHibernation = false,
            )
        } else {
            quitApplication()
        }
    }

    fun dispatchTrayAction(action: TrayAction) {
        val currentStore = storeRef ?: store
        when (action) {
            TrayAction.ShowWindow -> showMainWindow()
            is TrayAction.OpenRoom -> showMainWindow(roomId = action.roomId)
            TrayAction.MarkAllRead -> currentStore.markNotifiedRoomsRead()
            TrayAction.OpenSettings -> showMainWindow(openSettings = true)
            is TrayAction.SetNotificationsEnabled -> currentStore.setNotificationsEnabled(action.enabled)
            is TrayAction.SetDisableAtAll -> currentStore.setDisableAtAll(action.disabled)
            is TrayAction.SetNotifyPriority -> currentStore.setNotifyPriority(action.priority)
            is TrayAction.SetTitleBarHidden -> {
                currentStore.setTitleBarMode(
                    if (action.hidden) lastNonNativeTitleBarMode else WindowTitleBarMode.NATIVE,
                )
            }
            is TrayAction.SetOnlineStatus -> currentStore.setOnlineStatus(action.status)
            TrayAction.Restart -> restartApplication()
            TrayAction.Quit -> quitApplication()
        }
    }

    LaunchedEffect(isWindowVisible, isWindowFocused, isWindowIconified, store) {
        if (isWindowVisible && !isWindowFocused && !isWindowIconified) {
            delay(60_000L)
            DesktopMemoryTrimmer.trim(
                store = storeRef ?: store,
                aggressive = false,
                deepHibernation = false,
            )
        }
    }

    // Tier-2 deep hibernation: only after the main window has remained continuously hidden to
    // the system tray or minimized for 3 minutes.
    LaunchedEffect(isWindowHibernating, store) {
        if (isWindowHibernating) {
            delay(180_000L)
            if (!isWindowVisible || isWindowIconified) {
                isWindowDeepHibernating = true
                val currentStore = storeRef ?: store
                DesktopMemoryTrimmer.trim(
                    store = currentStore,
                    aggressive = true,
                    deepHibernation = true,
                )
                SkikoMonotonicFrameTimeGuard.requestGpuCachePurge(
                    root = awtWindowRef,
                    renderImmediatelyIfDisplayable = true,
                    requestRedrawIfDisplayable = false,
                    purgeFontCache = true,
                )
            }
        } else {
            isWindowDeepHibernating = false
            DesktopMemoryTrimmer.cancelPendingGcHint()
        }
    }

    DesktopTrayHost(
        store = store,
        isLinuxOs = isLinuxOs,
        isWindowsOs = isWindowsOs,
        isMacOs = isMacOs,
        trayController = trayController,
        hasLinuxTray = linuxTray != null,
        hasWindowsTray = windowsTray != null,
        hasMacTray = macTray != null,
        awtTraySupported = awtTraySupported,
        trayState = trayState,
        isTrayActiveRef = isTrayActiveRef,
        useAwtTrayForNotifRef = useAwtTrayForNotifRef,
        onShowMainWindow = { showMainWindow() },
        onDispatchTrayAction = { dispatchTrayAction(it) },
    )

    CompositionLocalProvider(
        LocalMediaCache provides store.mediaCache,
        LocalDesktopImageLoader provides null,
        LocalWindowHibernating provides false,
        LocalWindowDeepHibernating provides false,
    ) {
        DesktopVoiceCallWindows(
            controller = store.voiceCallController,
            resolveGroupMemberName = { groupCode, uin ->
                val member = store.groupMembersByRoom[-groupCode]?.firstOrNull { it.userId == uin }
                member?.card?.takeIf(String::isNotBlank)
                    ?: member?.nickname?.takeIf(String::isNotBlank)
                    ?: store.rooms.firstOrNull { !it.isGroup && it.roomId == uin }?.roomName?.takeIf(String::isNotBlank)
                    ?: store.contacts.firstOrNull { !it.isGroup && it.id == uin }?.let { it.remark.ifBlank { it.name } }?.takeIf(String::isNotBlank)
            },
        )
    }

    LaunchedEffect(isMacOs) {
        if (isMacOs) {
            MacOsAppLifecycle.registerDesktopHandlers(
                onReopen = { showMainWindow() },
                onQuit = { quitApplication() },
                onPreferences = { showMainWindow(openSettings = true) },
                onAbout = {
                    showMainWindow()
                    showAboutDialog = true
                },
            )
        }
    }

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

    val effectiveUiScale = if (chromePrefs.followSystemUiScale) {
        detectedDisplayScale.additionalUiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    } else {
        chromePrefs.uiScale
    }

    val isUndecorated = chromePrefs.titleBarMode != WindowTitleBarMode.NATIVE
    val isMaximized = windowState.placement == WindowPlacement.Maximized
    var isMacFullscreen by remember { mutableStateOf(false) }
    val safeInsets = MacOsWindowIntegration.resolveTrafficLightSafeInsets(
        isMacOs = isMacOs,
        titleBarMode = chromePrefs.titleBarMode,
        isFullscreen = isMacFullscreen,
    )
    val applyWindowRounding = (isWindowsOs || isMacOs) && isUndecorated && !isMaximized && !isMacFullscreen
    val latestApplyRounding by rememberUpdatedState(applyWindowRounding)

    fun restoreWindowBeforeDrag() {
        windowState.placement = WindowPlacement.Floating
    }

    fun toggleWindowMaximize() {
        if (isMacOs) {
            awtWindowRef?.let { MacOsWindowIntegration.performZoom(it) }
            return
        }
        windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
            WindowPlacement.Floating
        } else {
            WindowPlacement.Maximized
        }
    }

    fun switchAdjacentRoom(delta: Int) {
        val list = if (showGroupAssistant) store.groupAssistantRooms() else store.filteredRooms()
        if (list.isNotEmpty()) {
            val idx = list.indexOfFirst { it.roomId == store.selectedRoomId }
            val nextIdx = if (idx < 0) 0 else (idx + delta + list.size) % list.size
            store.openRoom(list[nextIdx].roomId)
        }
    }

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
                val mod = if (isMacOs) event.isMetaPressed else (event.isCtrlPressed || event.isMetaPressed)
                when {
                    MacOsKeyboardPolicy.isMacFullscreenShortcut(
                        isMacOs = isMacOs,
                        isMetaPressed = event.isMetaPressed,
                        isCtrlPressed = event.isCtrlPressed,
                        isShiftPressed = event.isShiftPressed,
                        key = event.key,
                    ) -> {
                        awtWindowRef?.let { MacOsWindowIntegration.toggleFullscreen(it) }
                        true
                    }
                    MacOsKeyboardPolicy.isMacCloseWindowShortcut(
                        isMacOs = isMacOs,
                        isMetaPressed = event.isMetaPressed,
                        isCtrlPressed = event.isCtrlPressed,
                        isAltPressed = event.isAltPressed,
                        key = event.key,
                    ) -> {
                        handleCloseRequest()
                        true
                    }
                    MacOsKeyboardPolicy.isMacMinimizeWindowShortcut(
                        isMacOs = isMacOs,
                        isMetaPressed = event.isMetaPressed,
                        isCtrlPressed = event.isCtrlPressed,
                        isAltPressed = event.isAltPressed,
                        key = event.key,
                    ) -> {
                        awtWindowRef?.let { win ->
                            if (win is Frame) win.extendedState = Frame.ICONIFIED
                        }
                        true
                    }
                    MacOsKeyboardPolicy.isMacHideAppShortcut(
                        isMacOs = isMacOs,
                        isMetaPressed = event.isMetaPressed,
                        isCtrlPressed = event.isCtrlPressed,
                        isAltPressed = event.isAltPressed,
                        key = event.key,
                    ) -> {
                        MacOsNativeBridge.hideApp()
                        true
                    }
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
                        if (store.selectedRoomId != null && !hasAnyModalOpen() && !showSessionSearch) {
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
                        (MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs, event.isCtrlPressed, event.isMetaPressed) && event.key == Key.Tab) -> {
                        val delta = when {
                            event.isAltPressed && event.key == Key.DirectionUp -> -1
                            event.isAltPressed && event.key == Key.DirectionDown -> 1
                            event.isShiftPressed -> -1
                            else -> 1
                        }
                        switchAdjacentRoom(delta)
                        true
                    }
                    event.key == Key.Escape -> {
                        when {
                            videoViewerTarget != null -> videoViewerTarget = null
                            viewerState != null -> viewerState = null
                            showStickerPanel -> {
                                showStickerPanel = false
                                if (store.selectedRoomId != null && !hasAnyModalOpen() && !showSessionSearch) {
                                    focusComposerSeq += 1L
                                }
                            }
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
            if (isMacOs) {
                MacOsApplicationMenuBar(
                    hasSelectedRoom = store.selectedRoomId != null,
                    isRightPanelExpanded = chromePrefs.rightSidePanelExpanded,
                    onGlobalSearch = { showGlobalSearch = true },
                    onToggleSessionSearch = {
                        if (store.selectedRoomId != null) {
                            showSessionSearch = !showSessionSearch
                        }
                    },
                    onMarkAllRead = { store.markNotifiedRoomsRead() },
                    onZoomIn = { store.setUiScale(snapUiScale(effectiveUiScale + 0.10f)) },
                    onZoomOut = { store.setUiScale(snapUiScale(effectiveUiScale - 0.10f)) },
                    onZoomReset = {
                        store.setFollowSystemUiScale(true)
                        scaleDetectSeq += 1
                    },
                    onToggleRightPanel = { store.toggleRightSidePanel() },
                    onToggleFullscreen = { MacOsWindowIntegration.toggleFullscreen(window) },
                    onPreviousRoom = { switchAdjacentRoom(-1) },
                    onNextRoom = { switchAdjacentRoom(1) },
                    onMinimizeWindow = { window.extendedState = Frame.ICONIFIED },
                    onZoomWindow = { MacOsWindowIntegration.performZoom(window) },
                    onCloseWindow = { handleCloseRequest() },
                )
            }
            val currentBaseDensity = LocalDensity.current.density
            LaunchedEffect(currentBaseDensity) {
                windowBaseDensity = currentBaseDensity
            }

            val currentStore by rememberUpdatedState(store)
            val currentHasModalOpen by rememberUpdatedState(hasAnyModalOpen())
            val currentBaseDensityState by rememberUpdatedState(currentBaseDensity)
            val currentAppScope by rememberUpdatedState(appScope)

            val modalBlocked = hasAnyModalOpen()
            LaunchedEffect(modalBlocked) {
                dragController.updateModalBlocking(modalBlocked)
            }

            fun prepareRoomForDrop(activeStore: AppStore, targetRoomId: Long) {
                if (activeStore.selectedRoomId != targetRoomId) {
                    pendingAttachments.forEach { it.cleanupTempFile?.delete() }
                    pendingAttachments.clear()
                    skipNextRoomClearForRoomId = targetRoomId
                    activeStore.openRoom(targetRoomId)
                }
            }

            SideEffect {
                dragController.onDropPayload = { payload, explicitRoomId ->
                    val targetRoomId = explicitRoomId ?: store.selectedRoomId
                    if (targetRoomId != null) {
                        prepareRoomForDrop(store, targetRoomId)
                        applyInAppDragPayloadToComposer(
                            payload = payload,
                            store = store,
                            targetRoomId = targetRoomId,
                            pendingAttachments = pendingAttachments,
                            scope = appScope,
                            onInsertText = { text, mentions ->
                                dropTextSeq += 1L
                                dropTextRequest = ComposerTextInsertRequest(
                                    seq = dropTextSeq,
                                    text = text,
                                    mentions = mentions,
                                    requestFocus = true,
                                    targetRoomId = targetRoomId,
                                )
                            },
                            onFocusComposer = { focusComposerSeq += 1L },
                        )
                    }
                }
            }

            val latestBackdropAwtColorRef = remember(window) { java.util.concurrent.atomic.AtomicReference<AwtColor?>(null) }
            var isWindowLiveResizing by remember(window) { mutableStateOf(false) }

            DisposableEffect(window) {
                awtWindowRef = window
                LinuxSkikoFrameLimiterGuard.patchWindowHierarchy(window)
                SkikoMonotonicFrameTimeGuard.patchWindowHierarchy(window)
                DesktopTouchBridge.attachToWindow(window)
                DesktopInputFocusBridge.attachToWindow(window)
                WindowsWindowIntegration.installMaximizeWorkAreaHook(window)
                fun syncMonitorHint() {
                    val gc = window.graphicsConfiguration
                    val bounds = gc?.bounds
                    val insets = gc?.let { runCatching { Toolkit.getDefaultToolkit().getScreenInsets(it) }.getOrNull() }
                    val workWidthDp = bounds?.let { it.width - (insets?.left ?: 0) - (insets?.right ?: 0) }
                    val workHeightDp = bounds?.let { it.height - (insets?.top ?: 0) - (insets?.bottom ?: 0) }
                    val (minW, minH) = computeEffectiveWindowMinimumSizeDp(
                        workWidthDp = workWidthDp,
                        workHeightDp = workHeightDp,
                    )
                    val nextMinSize = Dimension(minW, minH)
                    if (window.minimumSize != nextMinSize) {
                        window.minimumSize = nextMinSize
                    }
                    WindowsWindowIntegration.syncWindowMetrics(window)
                    if (gc == null || bounds == null) return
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
                fun wireWindowsResizeHooks() {
                    WindowsWindowIntegration.installMaximizeWorkAreaHook(window)
                    WindowsWindowIntegration.setSizeMoveCallbacks(
                        window = window,
                        onLiveResizeChanged = { resizing -> isWindowLiveResizing = resizing },
                        onSizeMoveFinished = {
                            syncMonitorHint()
                            WindowsWindowIntegration.applyWindowCornerRegion(
                                window = window,
                                roundedCorners = latestApplyRounding,
                            )
                        },
                    )
                    if (isWindowsOs && isUndecorated && WindowsWindowIntegration.isNativeFramelessResizeActive(window)) {
                        window.undecoratedResizerThickness = 0.dp
                    }
                    latestBackdropAwtColorRef.get()?.let { color ->
                        WindowsWindowIntegration.syncWindowBackground(window, color)
                    }
                }
                wireWindowsResizeHooks()
                SwingUtilities.invokeLater {
                    LinuxSkikoFrameLimiterGuard.patchWindowHierarchy(window)
                    SkikoMonotonicFrameTimeGuard.patchWindowHierarchy(window)
                    DesktopTouchBridge.attachToWindow(window)
                    DesktopInputFocusBridge.attachToWindow(window)
                    wireWindowsResizeHooks()
                }
                syncMonitorHint()

                val gcListener = PropertyChangeListener {
                    syncMonitorHint()
                }
                window.addPropertyChangeListener("graphicsConfiguration", gcListener)

                val componentListener = object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent?) {
                        if (!WindowsWindowIntegration.isInNativeSizeMove(window)) {
                            syncMonitorHint()
                        }
                    }

                    override fun componentResized(e: ComponentEvent?) {
                        if (WindowsWindowIntegration.isInNativeSizeMove(window)) {
                            return
                        }
                        syncMonitorHint()
                        WindowsWindowIntegration.applyWindowCornerRegion(
                            window = window,
                            roundedCorners = latestApplyRounding,
                        )
                    }
                }
                window.addComponentListener(componentListener)

                val focusListener = object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) {
                        isWindowDeepHibernating = false
                        isWindowFocused = true
                        windowFocusGainSeq += 1L
                        DesktopMemoryTrimmer.cancelPendingGcHint()
                        SkikoMonotonicFrameTimeGuard.cancelGpuCachePurge(window)
                        DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(window)
                        val currentStore = storeRef ?: store
                        currentStore.setAppInForeground(true)
                        syncMonitorHint()
                        if (currentStore.prefsState.followSystemUiScale &&
                            System.currentTimeMillis() - lastScaleProbeMs >= 2000L
                        ) {
                            scaleDetectSeq += 1
                        }
                    }

                    override fun windowLostFocus(e: WindowEvent?) {
                        isWindowFocused = false
                        (storeRef ?: store).setAppInForeground(false)
                    }
                }
                window.addWindowFocusListener(focusListener)
                val windowListener = object : WindowAdapter() {
                    override fun windowOpened(e: WindowEvent?) {
                        WindowsWindowIntegration.installMaximizeWorkAreaHook(window)
                        WindowsWindowIntegration.setSizeMoveCallbacks(
                            window = window,
                            onLiveResizeChanged = { resizing -> isWindowLiveResizing = resizing },
                            onSizeMoveFinished = {
                                syncMonitorHint()
                                WindowsWindowIntegration.applyWindowCornerRegion(
                                    window = window,
                                    roundedCorners = latestApplyRounding,
                                )
                            },
                        )
                        if (isWindowsOs && isUndecorated && WindowsWindowIntegration.isNativeFramelessResizeActive(window)) {
                            window.undecoratedResizerThickness = 0.dp
                        }
                        latestBackdropAwtColorRef.get()?.let { color ->
                            WindowsWindowIntegration.syncWindowBackground(window, color)
                        }
                        val focused = window.isFocused || window.isActive
                        isWindowFocused = focused
                        (storeRef ?: store).setAppInForeground(focused)
                        if (focused) {
                            windowFocusGainSeq += 1L
                        }
                    }

                    override fun windowActivated(e: WindowEvent?) {
                        isWindowDeepHibernating = false
                        isWindowFocused = true
                        windowFocusGainSeq += 1L
                        DesktopMemoryTrimmer.cancelPendingGcHint()
                        SkikoMonotonicFrameTimeGuard.cancelGpuCachePurge(window)
                        (storeRef ?: store).setAppInForeground(true)
                        if (!window.isFocused) {
                            DesktopInputFocusBridge.focusComposeWindow(window)
                        } else {
                            DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(window)
                        }
                    }

                    override fun windowDeactivated(e: WindowEvent?) {
                        if (!window.isFocused) {
                            isWindowFocused = false
                            (storeRef ?: store).setAppInForeground(false)
                        }
                    }

                    override fun windowIconified(e: WindowEvent?) {
                        isWindowIconified = true
                        isWindowFocused = false
                        isWindowDeepHibernating = false
                        val currentStore = storeRef ?: store
                        currentStore.setAppInForeground(false)
                        DesktopMemoryTrimmer.trim(
                            store = currentStore,
                            aggressive = true,
                            deepHibernation = false,
                        )
                    }

                    override fun windowDeiconified(e: WindowEvent?) {
                        isWindowIconified = false
                        isWindowDeepHibernating = false
                        DesktopMemoryTrimmer.cancelPendingGcHint()
                        SkikoMonotonicFrameTimeGuard.cancelGpuCachePurge(window)
                        if (window.isFocused || window.isActive) {
                            isWindowFocused = true
                            windowFocusGainSeq += 1L
                            (storeRef ?: store).setAppInForeground(true)
                        }
                    }
                }
                window.addWindowListener(windowListener)
                if (window.isFocused || window.isActive) {
                    isWindowFocused = true
                    windowFocusGainSeq += 1L
                    (storeRef ?: store).setAppInForeground(true)
                }

                onDispose {
                    WindowsWindowIntegration.uninstallMaximizeWorkAreaHook(window)
                    window.removePropertyChangeListener("graphicsConfiguration", gcListener)
                    window.removeComponentListener(componentListener)
                    window.removeWindowFocusListener(focusListener)
                    window.removeWindowListener(windowListener)
                }
            }

            val selectedRoom by remember(store) {
                derivedStateOf { store.roomById(store.selectedRoomId) }
            }
            val activeWallpaper = selectedRoom?.let { chromePrefs.effectiveWallpaperFor(it.roomId) }
                ?: chromePrefs.globalChatWallpaper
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
                themeMode = chromePrefs.themeMode,
                colorSource = chromePrefs.colorSource,
                seedColor = chromePrefs.seedColor,
                liquidGlassEnabled = chromePrefs.liquidGlassEnabled,
                dropletAnimationEnabled = chromePrefs.dropletAnimationEnabled,
                uiScale = effectiveUiScale,
                chatFontSizeSp = chromePrefs.chatFontSizeSp,
                chatMediaPreviewScale = chromePrefs.chatMediaPreviewScale,
                showMessageSeconds = chromePrefs.showMessageSeconds,
                chatTextDisplayOptions = chromePrefs.chatTextDisplayOptions,
                animatedEmojiEnabled = chromePrefs.animatedEmojiEnabled,
                wallpaper = activeWallpaper,
                colorRoles = chromePrefs.colorRoles,
                glassSettings = chromePrefs.glassSettings,
            ) {
                CompositionLocalProvider(
                    LocalWindowHibernating provides isWindowHibernating,
                    LocalWindowDeepHibernating provides isWindowDeepHibernating,
                ) {
                val liuli = LocalLiuliPalette.current
                val isLiquidMaterial = liuli.materialStyle == GlassMaterialStyle.LIQUID
                val sharedRootBackdrop = if (chromePrefs.liquidGlassEnabled) {
                    rememberSinglePassLayerBackdrop()
                } else {
                    null
                }
                val windowSceneBackdrop = if (chromePrefs.liquidGlassEnabled) {
                    rememberSinglePassLayerBackdrop()
                } else {
                    null
                }
                val windowSceneBackdropController = remember(windowSceneBackdrop) {
                    windowSceneBackdrop?.let { WindowSceneBackdropController(it) }
                }
                val rootBackdrop = if (!isLiquidMaterial) sharedRootBackdrop else null
                val liquidRootBackdrop = if (isLiquidMaterial) sharedRootBackdrop else null
                val wallpaperCoordsRef = remember { java.util.concurrent.atomic.AtomicReference<LayoutCoordinates?>(null) }
                val decodedWallpaperBitmap = rememberDecodedWallpaperImageBitmap(activeWallpaper)
                val staticPanelSnapshot = rememberStaticPanelWallpaperSnapshot(
                    wallpaper = activeWallpaper,
                    imageBitmap = decodedWallpaperBitmap,
                    liuli = liuli,
                    rootCoordsProvider = { wallpaperCoordsRef.get() },
                )
                val windowBackdropAwtColor = remember(
                    liuli.isDark,
                    liuli.acrylicBase,
                    activeWallpaper.type,
                    activeWallpaper.primaryColor,
                ) {
                    val usePrimary = activeWallpaper.type == im.yunluo7.hikaria.data.ChatWallpaperType.SOLID ||
                        activeWallpaper.type == im.yunluo7.hikaria.data.ChatWallpaperType.GRADIENT
                    val rgb = im.yunluo7.hikaria.platform.resolveWindowBackdropRgb(
                        isSolidOrGradient = usePrimary,
                        primaryColorArgb = activeWallpaper.primaryColor,
                        fallbackRgb = liuli.acrylicBase.toArgb(),
                    )
                    AwtColor((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
                }

                LaunchedEffect(
                    window,
                    liuli.isDark,
                    windowBackdropAwtColor,
                    applyWindowRounding,
                    chromePrefs.titleBarMode,
                    chromePrefs.themeMode,
                ) {
                    latestBackdropAwtColorRef.set(windowBackdropAwtColor)
                    WindowsWindowIntegration.installMaximizeWorkAreaHook(window)
                    if (isWindowsOs && isUndecorated && WindowsWindowIntegration.isNativeFramelessResizeActive(window)) {
                        window.undecoratedResizerThickness = 0.dp
                    }
                    WindowsWindowIntegration.syncWindowBackground(window, windowBackdropAwtColor)
                    WindowsWindowIntegration.applyWindowAppearance(
                        window = window,
                        isDark = liuli.isDark,
                        roundedCorners = applyWindowRounding,
                    )
                    MacOsWindowIntegration.applyWindowAppearance(
                        window = window,
                        titleBarMode = chromePrefs.titleBarMode,
                        themeMode = chromePrefs.themeMode,
                        isDark = liuli.isDark,
                        onFullscreenChanged = { isMacFullscreen = it },
                    )
                }

                var roomsWidthDp by remember { mutableStateOf(chromePrefs.roomsPaneWidthDp) }
                var rightWidthDp by remember { mutableStateOf(chromePrefs.rightSidePanelWidthDp) }
                LaunchedEffect(chromePrefs.roomsPaneWidthDp) { roomsWidthDp = chromePrefs.roomsPaneWidthDp }
                LaunchedEffect(chromePrefs.rightSidePanelWidthDp) { rightWidthDp = chromePrefs.rightSidePanelWidthDp }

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
                @OptIn(InternalComposeUiApi::class)
                val desktopPrefetchScheduler = remember(window) { DesktopPrefetchScheduler() }
                DisposableEffect(desktopPrefetchScheduler) {
                    onDispose { desktopPrefetchScheduler.dispose() }
                }

                @OptIn(InternalComposeUiApi::class)
                CompositionLocalProvider(
                    LocalHostAwtWindow provides window,
                    LocalWindowInfo provides effectiveWindowInfo,
                    LocalPlatformPrefetchScheduler provides desktopPrefetchScheduler,
                    LocalRootBackdrop provides rootBackdrop,
                    LocalLiquidRootBackdrop provides liquidRootBackdrop,
                    LocalWindowSceneBackdrop provides windowSceneBackdropController,
                    LocalPreBlurredPanelSnapshot provides staticPanelSnapshot,
                    LocalWindowLiveResizing provides isWindowLiveResizing,
                    LocalMediaCache provides store.mediaCache,
                    LocalDesktopImageLoader provides null,
                    LocalLoadOriginalImagesByDefault provides chromePrefs.loadOriginalImagesByDefault,
                    LocalDesktopDragController provides dragController,
                    LocalAiAssistantAvatarBase64 provides store.aiAssistantProfile.avatarBase64,
                ) {
                    key(activeAccountId) {
                    val windowShape = if (applyWindowRounding) RoundedCornerShape(14.dp) else RectangleShape
                    val windowOutlineColor = if (liuli.isDark) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        Color.Black.copy(alpha = 0.10f)
                    }
                    fun extractEventFlavors(event: DragAndDropEvent): Array<DataFlavor>? =
                        when (val native = event.nativeEvent) {
                            is DropTargetDragEvent -> native.currentDataFlavors
                            is DropTargetDropEvent -> native.currentDataFlavors
                            else -> runCatching { event.awtTransferable.transferDataFlavors }.getOrNull()
                        }
                    fun extractEventPointerInRoot(event: DragAndDropEvent): Offset? {
                        val point = when (val native = event.nativeEvent) {
                            is DropTargetDragEvent -> native.location
                            is DropTargetDropEvent -> native.location
                            else -> null
                        } ?: return null
                        val scale = currentBaseDensityState
                        return Offset(point.x * scale, point.y * scale)
                    }
                    val externalDropTarget = remember(dragController) {
                        object : DragAndDropTarget {
                            private fun updateDragHint(event: DragAndDropEvent) {
                                if (currentHasModalOpen) {
                                    dragController.externalDragState = null
                                    return
                                }
                                val flavors = extractEventFlavors(event)
                                val hintKind = flavors?.let {
                                    DesktopExternalDropCodec.classifyExternalDragFlavors(it)
                                } ?: ExternalDropHintKind.MIXED_OR_GENERIC
                                dragController.externalDragState = ExternalDragVisualState(
                                    hintKind = hintKind,
                                    pointerInRoot = extractEventPointerInRoot(event),
                                )
                            }

                            override fun onStarted(event: DragAndDropEvent) = updateDragHint(event)

                            override fun onEntered(event: DragAndDropEvent) = updateDragHint(event)

                            override fun onMoved(event: DragAndDropEvent) = updateDragHint(event)

                            override fun onExited(event: DragAndDropEvent) {
                                dragController.externalDragState = null
                            }

                            override fun onEnded(event: DragAndDropEvent) {
                                dragController.externalDragState = null
                            }

                            override fun onDrop(event: DragAndDropEvent): Boolean {
                                dragController.externalDragState = null
                                if (currentHasModalOpen) return false
                                val activeStore = currentStore
                                val hoveredRoom = extractEventPointerInRoot(event)
                                    ?.let { dragController.resolveRoomDropTargetAt(it) }
                                val targetRoomId = hoveredRoom?.roomId ?: activeStore.selectedRoomId
                                if (targetRoomId == null) {
                                    activeStore.emitLocalToast("请先选择一个会话后再拖入内容")
                                    return false
                                }
                                val transferable = (event.nativeEvent as? DropTargetDropEvent)?.transferable
                                    ?: runCatching { event.awtTransferable }.getOrNull()
                                    ?: return false
                                val payload = DesktopExternalDropCodec.extractExternalDropPayload(transferable)
                                    ?: return false
                                prepareRoomForDrop(activeStore, targetRoomId)
                                applyExternalDropPayloadToComposer(
                                    payload = payload,
                                    store = activeStore,
                                    targetRoomId = targetRoomId,
                                    pendingAttachments = pendingAttachments,
                                    scope = currentAppScope,
                                    onInsertText = { text ->
                                        dropTextSeq += 1L
                                        dropTextRequest = ComposerTextInsertRequest(
                                            seq = dropTextSeq,
                                            text = text,
                                            requestFocus = true,
                                            targetRoomId = targetRoomId,
                                        )
                                    },
                                    onFocusComposer = { focusComposerSeq += 1L },
                                )
                                return true
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(windowShape)
                            .then(
                                if (windowSceneBackdropController != null) {
                                    Modifier.singlePassLayerBackdrop(
                                        backdrop = windowSceneBackdropController.backdrop,
                                        enabledProvider = { windowSceneBackdropController.hasActivePopup },
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .let { base ->
                                if (applyWindowRounding) base.border(1.dp, windowOutlineColor, windowShape) else base
                            }
                            .dragAndDropTarget(
                                shouldStartDragAndDrop = { event ->
                                    if (currentHasModalOpen) {
                                        false
                                    } else if (currentStore.selectedRoomId == null && !dragController.hasAnyRoomDropTarget) {
                                        false
                                    } else {
                                        val flavors = extractEventFlavors(event)
                                        flavors != null &&
                                            DesktopExternalDropCodec.classifyExternalDragFlavors(flavors) != null
                                    }
                                },
                                target = externalDropTarget,
                            )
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
                        // 底层唯一壁纸采样层（单趟录制 + 静态内容复用）
                        WallpaperLayer(
                            wallpaper = activeWallpaper,
                            singlePassBackdrop = sharedRootBackdrop,
                            preDecodedImageBitmap = decodedWallpaperBitmap,
                            onRootCoordinatesChanged = { wallpaperCoordsRef.set(it) },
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

                        // 四岛主布局（中间 ChatPane 纵贯顶底，左右浮岛各自保留上下外边距）
                        val islandTopInset = safeInsets.topRowPaddingDp.dp
                        val islandBottomInset = 8.dp
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                        ) {
                            if (chromePrefs.leftNavMode == LeftNavMode.PINNED) {
                                LeftNavPinnedIsland(
                                    store = store,
                                    accountRegistry = accountRegistry,
                                    onOpenSelfProfile = openSelfProfile,
                                    onOpenContacts = { showContactsDialog = true },
                                    onOpenGlobalSearch = { showGlobalSearch = true },
                                    onOpenGroupManager = { showGroupManager = true },
                                    onOpenSettings = { showSettingsTab = 0 },
                                    onSwitchAccount = { switchAccount(it) },
                                    onOpenAddAccount = { showAddAccountDialog = true },
                                    onOpenManageAccounts = { showSettingsTab = SETTINGS_TAB_ACCOUNTS },
                                    onFilterSelected = { showGroupAssistant = false },
                                    hasAvailableUpdateProvider = {
                                        desktopUpdateController.hasAvailableUpdate || store.hasServerUpdateAvailable
                                    },
                                    modifier = Modifier.padding(top = islandTopInset, bottom = islandBottomInset),
                                )
                                Box(modifier = Modifier.width(8.dp))
                            }

                            RoomsPane(
                                store = store,
                                accountRegistry = accountRegistry,
                                showGroupAssistant = showGroupAssistant,
                                onOpenGroupAssistant = { showGroupAssistant = true },
                                onCloseGroupAssistant = { showGroupAssistant = false },
                                onOpenSelfProfile = openSelfProfile,
                                onOpenBridgeConfig = { showSettingsTab = 0 },
                                onOpenAiSettings = { showSettingsTab = SETTINGS_TAB_AI },
                                onOpenGroupManager = { showGroupManager = true },
                                onSwitchAccount = { switchAccount(it) },
                                onOpenAddAccount = { showAddAccountDialog = true },
                                onOpenManageAccounts = { showSettingsTab = SETTINGS_TAB_ACCOUNTS },
                                isUndecorated = isUndecorated || safeInsets.isFusedTitleBar,
                                onToggleWindowMaximize = { toggleWindowMaximize() },
                                onRestoreBeforeDrag = { restoreWindowBeforeDrag() },
                                modifier = Modifier
                                    .padding(top = islandTopInset, bottom = islandBottomInset)
                                    .width(roomsWidthDp.dp),
                            )

                            ResizerHandle(
                                onDragDeltaDp = { delta ->
                                    roomsWidthDp = (roomsWidthDp + delta)
                                        .coerceIn(MIN_ROOMS_PANE_WIDTH_DP, MAX_ROOMS_PANE_WIDTH_DP)
                                },
                                onDragFinished = { store.setRoomsPaneWidthDp(roomsWidthDp) },
                                modifier = Modifier.padding(top = islandTopInset, bottom = islandBottomInset),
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
                                externalSenderHistoryRequest = externalSenderHistoryRequest,
                                onConsumeExternalSenderHistory = { seq ->
                                    if (externalSenderHistoryRequest?.first == seq) {
                                        externalSenderHistoryRequest = null
                                    }
                                },
                                externalDropTextRequest = dropTextRequest,
                                onConsumeExternalDropText = { seq ->
                                    if (dropTextRequest?.seq == seq) {
                                        dropTextRequest = null
                                    }
                                },
                                focusComposerRequest = focusComposerSeq,
                                canAutoFocusComposer = canAutoFocusComposer,
                                isRightPanelExpanded = chromePrefs.rightSidePanelExpanded,
                                onToggleRightPanel = { store.toggleRightSidePanel() },
                                onToggleWindowMaximize = { toggleWindowMaximize() },
                                onRestoreBeforeDrag = { restoreWindowBeforeDrag() },
                                onOpenGroupProfile = { gid -> groupProfileRoomId = gid },
                                onManageGroupMember = { gid, member -> managingGroupMember = gid to member },
                                onCustomMuteGroupMember = { gid, member -> customMuteGroupMember = gid to member },
                                onOpenMediaGallery = { gid -> mediaGalleryRoomId = gid },
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onOpenVideoViewer = { target -> videoViewerTarget = target },
                                onOpenForward = { card -> forwardCardDialog = card },
                                onOpenForwardTargets = { req -> forwardTargetRequest = req },
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onOpenAiSettings = { showSettingsTab = SETTINGS_TAB_AI },
                                stickerPanelContent = { onInsertFace, onBackspace, onClose, maxHeightDp, maxWidthDp ->
                                    val stickerRoom = selectedRoom
                                    if (stickerRoom != null) {
                                        StickerPanel(
                                            store = store,
                                            roomId = stickerRoom.roomId,
                                            isVisible = showStickerPanel,
                                            maxHeightDp = maxHeightDp,
                                            maxWidthDp = maxWidthDp,
                                            onInsertFaceToken = onInsertFace,
                                            onBackspace = onBackspace,
                                            onSendSuperEmoji = { faceId ->
                                                val lottieCode = QqFaceCatalog.buildSuperEmojiMessage(faceId)
                                                if (lottieCode != null) {
                                                    store.recordRecentQqFace(faceId)
                                                    if (store.sendMessage(stickerRoom.roomId, lottieCode)) {
                                                        if (!store.prefsState.emojiPanelPinned) {
                                                            onClose()
                                                        }
                                                        focusComposerSeq += 1L
                                                    }
                                                }
                                            },
                                            onAfterSendSticker = { focusComposerSeq += 1L },
                                            onClose = onClose,
                                            onPanelPress = { stickerPanelPressInside = true },
                                        )
                                    }
                                },
                                topSafeInsetDp = islandTopInset,
                                bottomSafeInsetDp = islandBottomInset,
                                modifier = Modifier.weight(1f),
                            )

                            val rightPanelRoom = selectedRoom
                            if (rightPanelRoom != null && chromePrefs.rightSidePanelExpanded) {
                                ResizerHandle(
                                    onDragDeltaDp = { delta ->
                                        rightWidthDp = (rightWidthDp - delta)
                                            .coerceIn(MIN_RIGHT_PANEL_WIDTH_DP, MAX_RIGHT_PANEL_WIDTH_DP)
                                    },
                                    onDragFinished = { store.setRightSidePanelWidthDp(rightWidthDp) },
                                    modifier = Modifier.padding(top = islandTopInset, bottom = islandBottomInset),
                                )
                                RightSidePanel(
                                    store = store,
                                    room = rightPanelRoom,
                                    onOpenGroupProfile = { gid -> groupProfileRoomId = gid },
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
                                    onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                    onMentionMember = { member ->
                                        mentionSeq += 1
                                        externalMentionRequest = mentionSeq.toLong() to member
                                    },
                                    onOpenAiSettings = { showSettingsTab = SETTINGS_TAB_AI },
                                    isUndecorated = isUndecorated || safeInsets.isFusedTitleBar,
                                    onToggleWindowMaximize = { toggleWindowMaximize() },
                                    onRestoreBeforeDrag = { restoreWindowBeforeDrag() },
                                    modifier = Modifier
                                        .padding(top = islandTopInset, bottom = islandBottomInset)
                                        .width(rightWidthDp.dp),
                                )
                            }
                        }

                        // 左缘自动隐藏导航岛
                        LeftNavAutoHideOverlay(
                            mode = chromePrefs.leftNavMode,
                            store = store,
                            accountRegistry = accountRegistry,
                            onOpenSelfProfile = openSelfProfile,
                            onOpenContacts = { showContactsDialog = true },
                            onOpenGlobalSearch = { showGlobalSearch = true },
                            onOpenGroupManager = { showGroupManager = true },
                            onOpenSettings = { showSettingsTab = 0 },
                            onSwitchAccount = { switchAccount(it) },
                            onOpenAddAccount = { showAddAccountDialog = true },
                            onOpenManageAccounts = { showSettingsTab = SETTINGS_TAB_ACCOUNTS },
                            onFilterSelected = { showGroupAssistant = false },
                            hasAvailableUpdateProvider = {
                                desktopUpdateController.hasAvailableUpdate || store.hasServerUpdateAvailable
                            },
                        )

                        // 无边框模式 / macOS 融合标题栏顶部外边距条支持拖动与双击缩放
                        if (isUndecorated || safeInsets.trafficLightDragStripDp > 0) {
                            val stripHeightDp = if (safeInsets.trafficLightDragStripDp > 0) {
                                safeInsets.trafficLightDragStripDp
                            } else {
                                8
                            }
                            HikariaWindowDragArea(
                                enabled = true,
                                onDoubleClick = { toggleWindowMaximize() },
                                onRestoreBeforeDrag = { restoreWindowBeforeDrag() },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(start = if (safeInsets.trafficLightDragStripDp > 0) 76.dp else 0.dp)
                                    .height(stripHeightDp.dp),
                            )
                        }

                        // 无边框右上角窗口控制胶囊（悬浮唤出 / 常驻；macOS 融合模式由原生红绿灯负责）
                        if (!safeInsets.isFusedTitleBar) {
                            WindowControlsOverlay(
                                mode = chromePrefs.titleBarMode,
                                isMaximized = isMaximized,
                                onMinimize = { window.extendedState = Frame.ICONIFIED },
                                onToggleMaximize = { toggleWindowMaximize() },
                                onClose = { handleCloseRequest() },
                            )
                        }

                        // 拖拽外部内容悬浮提示（隔离高频 pointer 更新，避免重绘整个主窗口）
                        ExternalDragBannerOverlay(
                            dragController = dragController,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        // 悬浮 Toast 胶囊（独立重组域，避免 Toast 显隐触发主窗口重组）
                        MainToastOverlay(
                            store = store,
                            activeAccountId = activeAccountId,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 18.dp),
                        )

                        // 应用内拖拽实时悬浮预览
                        DesktopDragOverlay(
                            controller = dragController,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // 全部桌面弹窗宿主
                        LoginDialogHost(store = store)

                        val settingsTab = showSettingsTab
                        if (settingsTab != null) {
                            SettingsDialog(
                                store = store,
                                paths = paths,
                                accountRegistry = accountRegistry,
                                onSwitchAccount = { switchAccount(it) },
                                onOpenAddAccount = { showAddAccountDialog = true },
                                onRenameAccount = { targetId, label -> renameAccount(targetId, label) },
                                onDeleteAccount = { deleteAccount(it) },
                                initialTab = settingsTab,
                                detectedDisplayScale = detectedDisplayScale,
                                onRedetectDisplayScale = { scaleDetectSeq += 1 },
                                onRestartApplication = { restartApplication() },
                                onOpenSelfProfile = {
                                    val uin = store.selfAccount?.uin
                                    if (uin != null && uin > 0L) {
                                        profileTarget = UserProfileTarget(uin, store.selfAccount?.nick.orEmpty())
                                    }
                                },
                                onDismiss = { showSettingsTab = null },
                            )
                        }

                        if (showAddAccountDialog) {
                            AddAccountDialog(
                                onDismiss = { showAddAccountDialog = false },
                                onAdd = { serverUrl, privateKey, label -> addAccount(serverUrl, privateKey, label) },
                            )
                        }

                        if (showContactsDialog) {
                            ContactsDialog(
                                store = store,
                                onOpenContact = { contact -> store.openContact(contact) },
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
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
                            store.roomById(gid)
                        }
                        if (activeManageRoom != null) {
                            GroupManagementDialog(
                                room = activeManageRoom,
                                store = store,
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onDismiss = { groupManagementRoomId = null },
                            )
                        }

                        val activeMemberPair = managingGroupMember
                        if (activeMemberPair != null) {
                            val (gid, targetMember) = activeMemberPair
                            val gName = store.roomById(gid)?.roomName ?: gid.toString()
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
                            val gName = store.roomById(gid)?.roomName ?: gid.toString()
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
                            val gName = store.roomById(activeAnnounceRoom)?.roomName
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
                            val gName = store.roomById(activeEssenceRoom)?.roomName
                                ?: activeEssenceRoom.toString()
                            GroupEssenceDialog(
                                roomId = activeEssenceRoom,
                                groupName = gName,
                                store = store,
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onDismiss = { groupEssenceRoomId = null },
                            )
                        }

                        val activeAlbumRoom = groupAlbumRoomId
                        if (activeAlbumRoom != null) {
                            val gName = store.roomById(activeAlbumRoom)?.roomName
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
                            val gName = store.roomById(activeHonorRoom)?.roomName
                                ?: activeHonorRoom.toString()
                            GroupHonorDialog(
                                roomId = activeHonorRoom,
                                groupName = gName,
                                store = store,
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onDismiss = { groupHonorRoomId = null },
                            )
                        }

                        val activeDataRoom = groupActiveDataRoomId
                        if (activeDataRoom != null) {
                            val gName = store.roomById(activeDataRoom)?.roomName
                                ?: activeDataRoom.toString()
                            GroupActiveDataDialog(
                                roomId = activeDataRoom,
                                groupName = gName,
                                store = store,
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onDismiss = { groupActiveDataRoomId = null },
                            )
                        }

                        val activeGfsRoom = groupFilesRoomId
                        if (activeGfsRoom != null) {
                            val gName = store.roomById(activeGfsRoom)?.roomName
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
                            val galleryRoomName = store.roomById(activeMediaGalleryRoom)?.roomName.orEmpty()
                            DesktopRoomMediaGalleryDialog(
                                roomId = activeMediaGalleryRoom,
                                store = store,
                                roomName = galleryRoomName,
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
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onOpenVideoViewer = { target -> videoViewerTarget = target },
                                onOpenForwardTargets = { msgs ->
                                    forwardTargetRequest = ForwardTargetRequest(msgs, merged = false)
                                },
                                onDismiss = { forwardCardDialog = null },
                            )
                        }

                        val activeFwdSummary = store.activeForwardSummaryDialog
                        if (activeFwdSummary != null) {
                            AiForwardSummaryDialog(
                                request = activeFwdSummary,
                                store = store,
                                onOpenAiSettings = {
                                    store.closeAiForwardSummaryDialog()
                                    showSettingsTab = SETTINGS_TAB_AI
                                },
                                onDismiss = { store.closeAiForwardSummaryDialog() },
                            )
                        }

                        val fwdReq = forwardTargetRequest
                        if (fwdReq != null && fwdReq.messages.isNotEmpty()) {
                            ForwardTargetDialog(
                                messages = fwdReq.messages,
                                sourceRoomId = selectedRoom?.roomId ?: fwdReq.messages.first().roomId,
                                store = store,
                                initialMerged = fwdReq.merged,
                                onDismiss = { forwardTargetRequest = null },
                            )
                        }

                        val profTgt = profileTarget
                        if (profTgt != null && !AiAssistantIds.isAiAssistantRoom(profTgt.userId)) {
                            val curSelectedRoom = selectedRoom
                            UserProfileDialog(
                                target = profTgt,
                                store = store,
                                isAlreadyInPrivateChat = curSelectedRoom != null &&
                                    !curSelectedRoom.isGroup &&
                                    curSelectedRoom.roomId == profTgt.userId &&
                                    profTgt.sourceGroupId == null,
                                onStartPrivateChat = { uid, nick -> store.openPrivateChat(uid, nick) },
                                onMentionInGroup = if (curSelectedRoom != null && curSelectedRoom.roomId == profTgt.sourceGroupId) {
                                    { uid, nick ->
                                        mentionSeq += 1
                                        externalMentionRequest = mentionSeq.toLong() to GroupMember(
                                            userId = uid,
                                            nickname = nick,
                                        )
                                    }
                                } else null,
                                onViewGroupMessages = if (curSelectedRoom != null && curSelectedRoom.isGroup && curSelectedRoom.roomId == profTgt.sourceGroupId) {
                                    { uid, nick ->
                                        senderHistorySeq += 1
                                        externalSenderHistoryRequest = senderHistorySeq.toLong() to (uid to nick)
                                    }
                                } else null,
                                onManageGroupMember = { gid, member -> managingGroupMember = gid to member },
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { profileTarget = null },
                            )
                        }

                        val activeGroupProfileRoomId = groupProfileRoomId
                        if (activeGroupProfileRoomId != null) {
                            val groupRoom = store.roomById(activeGroupProfileRoomId)
                            val curSelectedRoom = selectedRoom
                            GroupProfileDialog(
                                roomId = activeGroupProfileRoomId,
                                nameHint = groupRoom?.roomName.orEmpty(),
                                store = store,
                                isAlreadyInGroupChat = curSelectedRoom != null &&
                                    curSelectedRoom.isGroup &&
                                    curSelectedRoom.roomId == activeGroupProfileRoomId,
                                onOpenGroupChat = { gid -> store.openRoom(gid) },
                                onOpenUserProfile = { tgt ->
                                    if (AiAssistantIds.isAiAssistantRoom(tgt.userId)) {
                                        if (!chromePrefs.rightSidePanelExpanded) {
                                            store.toggleRightSidePanel()
                                        }
                                    } else {
                                        profileTarget = tgt
                                    }
                                },
                                onOpenGroupAnnouncements = { gid -> groupAnnouncementsRoomId = gid },
                                onOpenImageViewer = { urls, idx -> viewerState = urls to idx },
                                onDismiss = { groupProfileRoomId = null },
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

                        if (showAboutDialog) {
                            val aboutBuild = remember { currentDesktopAppBuild() }
                            val aboutScrollState = rememberScrollState()
                            DesktopModalDialog(
                                title = "关于 Hikaria 琉光",
                                subtitle = aboutBuild.buildTagLabel,
                                onDismiss = { showAboutDialog = false },
                                width = 480.dp,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(aboutScrollState),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Hikaria 琉光 是一款基于 Kotlin 与 Compose Multiplatform 构建的跨平台第三方即时通讯桌面客户端。",
                                        fontSize = 13.sp,
                                        color = liuli.onGlass,
                                    )
                                    Text(
                                        text = "许可证：GNU General Public License v3.0 or later (GPL-3.0-or-later)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = liuli.onGlassSecondary,
                                    )
                                    Text(
                                        text = "项目主页：${GithubActionsUpdateClient.REPO_WEB_URL}",
                                        fontSize = 12.sp,
                                        color = liuli.brand,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                DesktopPlatform.openUrlInBrowser(GithubActionsUpdateClient.REPO_WEB_URL)
                                            }
                                            .padding(vertical = 2.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(liuli.hairline),
                                    )
                                    DesktopUpdateCheckPanel(
                                        updatesDir = remember(paths.cacheDir) { File(paths.cacheDir, "updates") },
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
    }
    }
}
