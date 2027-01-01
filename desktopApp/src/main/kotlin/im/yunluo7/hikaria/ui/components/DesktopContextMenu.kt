// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.rememberPopupPositionProviderAtPosition
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.ui.animation.DropletAdhesionConfig
import im.yunluo7.hikaria.ui.animation.DropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.DropletExpandDirection
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalWindowSceneBackdrop
import im.yunluo7.hikaria.ui.liquid.PopupWindowAlignedBackdrop
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.channels.Channel
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Cut
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.MicSlash
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Unlock
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val DESKTOP_CONTEXT_MENU_SHAPE = RoundedCornerShape(14.dp)
private val DESKTOP_CONTEXT_MENU_ROW_SHAPE = RoundedCornerShape(8.dp)

@Composable
internal fun DesktopContextMenuDivider(
    color: Color = LocalLiuliPalette.current.hairline,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .height(0.6.dp)
            .background(color),
    )
}

@Composable
internal fun DesktopContextMenuRow(
    icon: ImageVector?,
    label: String,
    textColor: Color,
    hoverBg: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onHoverEnter: (() -> Unit)? = null,
    reserveIconSlot: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingIcon: ImageVector? = null,
    trailingIconTint: Color = textColor,
) {
    val effectiveTextColor = if (enabled) textColor else textColor.copy(alpha = 0.36f)
    val effectiveTrailingTint = if (enabled) trailingIconTint else trailingIconTint.copy(alpha = 0.36f)
    val iconSlot: (@Composable () -> Unit)? = when {
        leadingContent != null -> {
            {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingContent()
                }
            }
        }
        icon != null -> {
            {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = effectiveTextColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        reserveIconSlot -> {
            {
                Spacer(modifier = Modifier.size(20.dp))
            }
        }
        else -> null
    }
    val trailingSlot: (@Composable () -> Unit)? = if (trailingIcon != null) {
        {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = effectiveTrailingTint,
                modifier = Modifier.size(16.dp),
            )
        }
    } else {
        null
    }
    DesktopContextMenuCustomRow(
        label = label,
        textColor = effectiveTextColor,
        hoverBg = hoverBg,
        onClick = onClick,
        enabled = enabled,
        highlighted = highlighted,
        onHoverEnter = onHoverEnter,
        iconContent = iconSlot,
        trailingContent = trailingSlot,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopContextMenuCustomRow(
    label: String,
    textColor: Color,
    hoverBg: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onHoverEnter: (() -> Unit)? = null,
    iconContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var hovered by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(DESKTOP_CONTEXT_MENU_ROW_SHAPE)
            .background(if ((hovered && enabled) || highlighted) hoverBg else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) {
                hovered = true
                onHoverEnter?.invoke()
            }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .height(34.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconContent != null) {
            iconContent()
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = label,
            fontSize = 13.5.sp,
            color = textColor,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}

class LiuliContextMenuItem(
    label: String,
    val icon: ImageVector? = null,
    val isEnabled: Boolean = true,
    val isDanger: Boolean = false,
    val isSelected: Boolean = false,
    val dividerBefore: Boolean = false,
    val leadingContent: (@Composable () -> Unit)? = null,
    val children: List<LiuliContextMenuItem> = emptyList(),
    val cascadingSubmenu: Boolean = false,
    onClick: () -> Unit = {},
) : ContextMenuItem(label = label, enabled = isEnabled, onClick = onClick)

internal fun buildGroupMuteMenuItems(
    isMuted: Boolean,
    dividerBefore: Boolean = false,
    onMuteDuration: (Int) -> Unit,
    onCustomMute: () -> Unit,
    onUnmute: () -> Unit,
): List<LiuliContextMenuItem> = buildList {
    val submenuChildren = buildList {
        GroupManagementPolicy.MUTE_PRESETS.forEach { preset ->
            add(
                LiuliContextMenuItem(
                    label = preset.label,
                    icon = MiuixIcons.Recent,
                ) {
                    onMuteDuration(preset.durationSec)
                },
            )
        }
        add(
            LiuliContextMenuItem(
                label = "自定义禁言时长…",
                icon = MiuixIcons.Edit,
                dividerBefore = true,
            ) {
                onCustomMute()
            },
        )
        add(
            LiuliContextMenuItem(
                label = "解除禁言",
                icon = MiuixIcons.Unlock,
                dividerBefore = true,
            ) {
                onUnmute()
            },
        )
    }
    add(
        LiuliContextMenuItem(
            label = "禁言…",
            icon = MiuixIcons.MicSlash,
            dividerBefore = dividerBefore,
            children = submenuChildren,
        ),
    )
    if (isMuted) {
        add(
            LiuliContextMenuItem(
                label = "解除禁言",
                icon = MiuixIcons.Unlock,
            ) {
                onUnmute()
            },
        )
    }
}

internal fun resolveDefaultContextMenuIcon(label: String): ImageVector? =
    when (label.trim().lowercase()) {
        "cut", "剪切", "剪贴" -> MiuixIcons.Cut
        "copy", "复制" -> MiuixIcons.Copy
        "paste", "粘贴" -> MiuixIcons.Paste
        "select all", "全选" -> MiuixIcons.SelectAll
        else -> null
    }

private class ContextMenuOpenCache {
    var openStatus: ContextMenuState.Status.Open? = null
    var items: List<ContextMenuItem> = emptyList()
    var openSeq: Int = 0
    var wasOpen: Boolean = false
    var clickedAction: Boolean = false
}

object LiuliContextMenuRepresentation : ContextMenuRepresentation {
    @Composable
    override fun Representation(
        state: ContextMenuState,
        items: () -> List<ContextMenuItem>,
    ) {
        val openStatus = state.status as? ContextMenuState.Status.Open
        // Zero-idle fast path: closed ContextMenuAreas (80+ cells in StickerPanel, avatars,
        // room rows, etc.) must NEVER allocate DropletAdhesionState, Channels, or LaunchedEffect
        // coroutines until the user actually right-clicks that item.
        var activeSession by remember { mutableStateOf(false) }
        if (openStatus != null && !activeSession) {
            activeSession = true
        }
        if (!activeSession) {
            return
        }
        LiuliActiveContextMenuRepresentation(
            state = state,
            openStatus = openStatus,
            items = items,
            onSessionFinished = { activeSession = false },
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LiuliActiveContextMenuRepresentation(
    state: ContextMenuState,
    openStatus: ContextMenuState.Status.Open?,
    items: () -> List<ContextMenuItem>,
    onSessionFinished: () -> Unit,
) {
    val openCache = remember { ContextMenuOpenCache() }
    if (openStatus != null) {
        if (!openCache.wasOpen || openCache.openStatus != openStatus) {
            openCache.openStatus = openStatus
            openCache.items = items()
            openCache.openSeq += 1
            openCache.clickedAction = false
        }
        openCache.wasOpen = true
    } else {
        openCache.wasOpen = false
    }

    val activeStatus = openStatus ?: openCache.openStatus
    val cachedItems = openCache.items
    val dropletState = rememberDropletAdhesionState(
        targetOpen = openStatus != null && cachedItems.isNotEmpty(),
        resetKey = openCache.openSeq,
        config = DropletAdhesionConfig.ContextMenu,
        buttonRadiusDp = 14f,
        initialOpen = false,
    )
    // Read granular boolean isVisible (NOT dropletState.frame) so Popup does NOT recompose at 60-120Hz!
    val isVisible = dropletState.isVisible
    val hostWindow = LocalHostAwtWindow.current
    val windowSceneBackdrop = LocalWindowSceneBackdrop.current
    val isPopupSessionActive = activeStatus != null && cachedItems.isNotEmpty() && (openStatus != null || isVisible)
    var sceneSnapshotCaptured by remember(openCache.openSeq) { mutableStateOf(false) }
    var captureRetryTick by remember(openCache.openSeq) { mutableIntStateOf(0) }
    val snapshotStateChannel = remember(openCache.openSeq) { Channel<Boolean>(Channel.CONFLATED) }
    val shouldCaptureScene = isPopupSessionActive && !sceneSnapshotCaptured

    LaunchedEffect(snapshotStateChannel, isPopupSessionActive) {
        if (!isPopupSessionActive) return@LaunchedEffect
        for (captured in snapshotStateChannel) {
            if (sceneSnapshotCaptured != captured) {
                sceneSnapshotCaptured = captured
            }
        }
    }

    // Acquire window scene recording on Frame 0 and release IMMEDIATELY after the popup captures
    // its tight cropped region snapshot on Frame 1 — eliminating continuous whole-window recording
    // and nested full-window RenderNode replay while the context menu is open or hovered!
    DisposableEffect(shouldCaptureScene, windowSceneBackdrop) {
        if (shouldCaptureScene) {
            windowSceneBackdrop?.acquire()
        }
        onDispose {
            if (shouldCaptureScene) {
                windowSceneBackdrop?.release()
            }
        }
    }

    // Ensure static submenu expansions or non-animated popups redraw once after root finishes
    // recording so the fresh cropped snapshot is captured and root recording releases promptly.
    LaunchedEffect(shouldCaptureScene, isVisible, openCache.openSeq) {
        if (!shouldCaptureScene || !isVisible) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (shouldCaptureScene && !sceneSnapshotCaptured) {
            captureRetryTick += 1
        }
    }

    // Restore keyboard/IME focus strictly when the context menu session actually closes.
    DisposableEffect(isPopupSessionActive, hostWindow) {
        onDispose {
            if (isPopupSessionActive && !openCache.clickedAction) {
                DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow)
            }
        }
    }

    SideEffect {
        if (openStatus == null && !isVisible) {
            openCache.openStatus = null
            openCache.items = emptyList()
            onSessionFinished()
        }
    }

    if (activeStatus == null || cachedItems.isEmpty() || !isVisible) {
        return
    }

        val density = LocalDensity.current
        // 28.dp outer pad accommodates 18.dp POPOVER drop-shadow tail + spring overshoot without hard clipping
        val outerPad = 28.dp
        val outerPadPx = with(density) { outerPad.roundToPx() }
        val snapshotPadPx = with(density) { 48.dp.roundToPx() }
        var flippedLeft by remember(openCache.openSeq) { mutableStateOf(false) }
        var flippedUp by remember(openCache.openSeq) { mutableStateOf(false) }
        val popupWindowOriginRef = remember(openCache.openSeq) { arrayOf<IntOffset?>(null) }
        val popupWindowSizeRef = remember(openCache.openSeq) { arrayOf<IntSize?>(null) }
        val basePositionProvider = rememberPopupPositionProviderAtPosition(
            positionPx = activeStatus.rect.center,
            windowMargin = 8.dp,
        )

        val popupPositionProvider = remember(basePositionProvider, outerPadPx, openCache.openSeq) {
            var pinnedOrigin: IntOffset? = null
            var pinnedPrimaryW: Int? = null
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset {
                    val menuW = (popupContentSize.width - outerPadPx * 2).coerceAtLeast(1)
                    val menuH = (popupContentSize.height - outerPadPx * 2).coerceAtLeast(1)
                    val prevOrigin = pinnedOrigin
                    val prevPrimaryW = pinnedPrimaryW
                    if (prevOrigin != null && prevPrimaryW != null && menuW > prevPrimaryW + 40) {
                        // Keep primary menu anchored in place while cascading submenu opens beside it
                        val marginPx = 8
                        val targetX = if (flippedLeft) {
                            (prevOrigin.x - (menuW - prevPrimaryW)).coerceAtLeast(marginPx - outerPadPx)
                        } else {
                            val maxX = (windowSize.width - popupContentSize.width + outerPadPx - marginPx)
                                .coerceAtLeast(marginPx - outerPadPx)
                            prevOrigin.x.coerceAtMost(maxX)
                        }
                        val targetY = if (flippedUp) {
                            val clickPos = basePositionProvider.calculatePosition(
                                anchorBounds = anchorBounds,
                                windowSize = windowSize,
                                layoutDirection = layoutDirection,
                                popupContentSize = IntSize(1, 1),
                            )
                            val bottomEdge = clickPos.y.coerceAtMost(windowSize.height - marginPx)
                            (bottomEdge - menuH - outerPadPx).coerceAtLeast(marginPx - outerPadPx)
                        } else {
                            val maxY = (windowSize.height - popupContentSize.height + outerPadPx - marginPx)
                                .coerceAtLeast(marginPx - outerPadPx)
                            prevOrigin.y.coerceAtMost(maxY)
                        }
                        val expandedOrigin = IntOffset(targetX, targetY)
                        popupWindowOriginRef[0] = expandedOrigin
                        popupWindowSizeRef[0] = popupContentSize
                        return expandedOrigin
                    }

                    val clickPos = basePositionProvider.calculatePosition(
                        anchorBounds = anchorBounds,
                        windowSize = windowSize,
                        layoutDirection = layoutDirection,
                        popupContentSize = IntSize(1, 1),
                    )
                    val menuPos = basePositionProvider.calculatePosition(
                        anchorBounds = anchorBounds,
                        windowSize = windowSize,
                        layoutDirection = layoutDirection,
                        popupContentSize = IntSize(menuW, menuH),
                    )
                    val willFlipLeft = menuPos.x < clickPos.x - 4
                    val willFlipUp = menuPos.y < clickPos.y - 4
                    if (flippedLeft != willFlipLeft) flippedLeft = willFlipLeft
                    if (flippedUp != willFlipUp) flippedUp = willFlipUp

                    val popupOrigin = IntOffset(menuPos.x - outerPadPx, menuPos.y - outerPadPx)
                    if (pinnedOrigin == null) {
                        pinnedOrigin = popupOrigin
                        pinnedPrimaryW = menuW
                    }
                    popupWindowOriginRef[0] = popupOrigin
                    popupWindowSizeRef[0] = popupContentSize
                    return popupOrigin
                }
            }
        }

        val minRecordVersion = remember(openCache.openSeq, windowSceneBackdrop) {
            windowSceneBackdrop?.backdrop?.recordVersion ?: 0L
        }
        val alignedSceneBackdrop = remember(
            windowSceneBackdrop,
            popupWindowOriginRef,
            popupWindowSizeRef,
            snapshotPadPx,
            minRecordVersion,
            snapshotStateChannel,
        ) {
            windowSceneBackdrop?.let { controller ->
                PopupWindowAlignedBackdrop(
                    delegate = controller.backdrop,
                    popupWindowOriginProvider = { popupWindowOriginRef[0] },
                    popupWindowSizeProvider = { popupWindowSizeRef[0] },
                    snapshotPaddingPx = snapshotPadPx,
                    minRecordVersionForCapture = minRecordVersion,
                    onSnapshotStateChanged = { captured ->
                        snapshotStateChannel.trySend(captured)
                    },
                )
            }
        }
        DisposableEffect(alignedSceneBackdrop) {
            onDispose {
                alignedSceneBackdrop?.dispose()
            }
        }
        val fallbackFrostedBackdrop = LocalBackdrop.current ?: LocalRootBackdrop.current
        val fallbackLiquidBackdrop = LocalLiquidBackdrop.current ?: LocalLiquidRootBackdrop.current
        val popupFrostedBackdrop = alignedSceneBackdrop ?: fallbackFrostedBackdrop
        val popupLiquidBackdrop = alignedSceneBackdrop ?: fallbackLiquidBackdrop

        Popup(
            popupPositionProvider = popupPositionProvider,
            onDismissRequest = { state.status = ContextMenuState.Status.Closed },
            properties = PopupProperties(focusable = true),
        ) {
            var submenuStack by remember(openCache.openSeq) {
                mutableStateOf<List<Pair<String, List<ContextMenuItem>>>>(emptyList())
            }
            var activeCascadingItem by remember(openCache.openSeq) {
                mutableStateOf<LiuliContextMenuItem?>(null)
            }

            val liuli = LocalLiuliPalette.current
            val dangerColor = MiuixTheme.colorScheme.error
            val activeTitle = submenuStack.lastOrNull()?.first
            val activeItems = submenuStack.lastOrNull()?.second ?: cachedItems
            val hasAnyIcon = remember(activeItems) {
                activeItems.any { item ->
                    val styled = item as? LiuliContextMenuItem
                    styled?.leadingContent != null ||
                        (styled?.icon ?: resolveDefaultContextMenuIcon(item.label)) != null
                }
            }

            val menuScrollState = rememberScrollState()
            val cascadingPanel: (@Composable () -> Unit)? = activeCascadingItem?.takeIf { it.children.isNotEmpty() }?.let { parentItem ->
                {
                    val subItems = parentItem.children
                    val subHasIcons = remember(subItems) {
                        subItems.any { child ->
                            child.leadingContent != null ||
                                (child.icon ?: resolveDefaultContextMenuIcon(child.label)) != null
                        }
                    }
                    val subScrollState = rememberScrollState()
                    GlassPanel(
                        role = GlassPanelRole.POPOVER,
                        elevated = true,
                        shape = DESKTOP_CONTEXT_MENU_SHAPE,
                    ) {
                        Box {
                            Column(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .widthIn(min = 164.dp, max = 236.dp)
                                    .heightIn(max = 460.dp)
                                    .verticalScroll(subScrollState)
                                    .padding(vertical = 4.dp),
                            ) {
                                subItems.forEachIndexed { subIdx, child ->
                                    if (subIdx > 0 && child.dividerBefore) {
                                        DesktopContextMenuDivider(liuli.hairline)
                                    }
                                    val childIcon = child.icon ?: resolveDefaultContextMenuIcon(child.label)
                                    val childTextColor = if (child.isDanger) dangerColor else liuli.onGlass
                                    DesktopContextMenuRow(
                                        icon = childIcon,
                                        label = child.label,
                                        textColor = childTextColor,
                                        hoverBg = liuli.hoverOverlay,
                                        enabled = child.isEnabled,
                                        reserveIconSlot = subHasIcons,
                                        leadingContent = child.leadingContent,
                                        trailingIcon = if (child.isSelected) MiuixIcons.Ok else null,
                                        trailingIconTint = liuli.brand,
                                        onClick = {
                                            openCache.clickedAction = true
                                            state.status = ContextMenuState.Status.Closed
                                            child.onClick()
                                        },
                                    )
                                }
                            }
                            DesktopVerticalScrollbarOverlay(scrollState = subScrollState, compact = true)
                        }
                    }
                }
            }

            val primaryPanel: @Composable () -> Unit = {
                GlassPanel(
                    role = GlassPanelRole.POPOVER,
                    elevated = true,
                    shape = DESKTOP_CONTEXT_MENU_SHAPE,
                ) {
                    Box {
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .widthIn(min = 188.dp, max = 264.dp)
                                .verticalScroll(menuScrollState)
                                .padding(vertical = 4.dp),
                        ) {
                            if (activeTitle != null) {
                                DesktopContextMenuRow(
                                    icon = MiuixIcons.ChevronBackward,
                                    label = activeTitle.trimEnd('…', '.').ifBlank { "返回" },
                                    textColor = liuli.onGlassSecondary,
                                    hoverBg = liuli.hoverOverlay,
                                    reserveIconSlot = true,
                                    onClick = { submenuStack = submenuStack.dropLast(1) },
                                )
                                DesktopContextMenuDivider(liuli.hairline)
                            }
                            activeItems.forEachIndexed { index, item ->
                                val styled = item as? LiuliContextMenuItem
                                if (index > 0 && styled?.dividerBefore == true) {
                                    DesktopContextMenuDivider(liuli.hairline)
                                }
                                val icon = styled?.icon ?: resolveDefaultContextMenuIcon(item.label)
                                val textColor = if (styled?.isDanger == true) dangerColor else liuli.onGlass
                                val children = styled?.children.orEmpty()
                                val hasChildren = children.isNotEmpty()
                                val isCascading = hasChildren && styled?.cascadingSubmenu == true
                                val isEnabled = styled?.isEnabled ?: true
                                val trailingIcon = when {
                                    hasChildren -> MiuixIcons.ChevronForward
                                    styled?.isSelected == true -> MiuixIcons.Ok
                                    else -> null
                                }
                                DesktopContextMenuRow(
                                    icon = icon,
                                    label = item.label,
                                    textColor = textColor,
                                    hoverBg = liuli.hoverOverlay,
                                    enabled = isEnabled,
                                    highlighted = isCascading && activeCascadingItem === styled,
                                    onHoverEnter = {
                                        if (isCascading && isEnabled) {
                                            activeCascadingItem = styled
                                        } else if (activeCascadingItem != null) {
                                            activeCascadingItem = null
                                        }
                                    },
                                    reserveIconSlot = hasAnyIcon,
                                    leadingContent = styled?.leadingContent,
                                    trailingIcon = trailingIcon,
                                    trailingIconTint = if (hasChildren) liuli.onGlassSecondary else liuli.brand,
                                    onClick = {
                                        if (isCascading) {
                                            activeCascadingItem = styled
                                        } else if (hasChildren) {
                                            submenuStack = submenuStack + (item.label to children)
                                        } else {
                                            openCache.clickedAction = true
                                            state.status = ContextMenuState.Status.Closed
                                            item.onClick()
                                        }
                                    },
                                )
                            }
                        }
                        DesktopVerticalScrollbarOverlay(scrollState = menuScrollState, compact = true)
                    }
                }
            }

            CompositionLocalProvider(
                LocalBackdrop provides popupFrostedBackdrop,
                LocalLiquidBackdrop provides popupLiquidBackdrop,
            ) {
                Box(
                    modifier = Modifier
                        .drawBehind {
                            @Suppress("UNUSED_EXPRESSION")
                            captureRetryTick
                        }
                        .padding(outerPad),
                ) {
                    DropletAdhesionPanelHost(
                        state = dropletState,
                        direction = if (flippedUp) DropletExpandDirection.UP else DropletExpandDirection.DOWN,
                        anchorPivotX = if (flippedLeft) 0.88f else 0.12f,
                        panelCornerRadius = 14.dp,
                        anchorBelowGap = 0.dp,
                        shadowBleed = 0.dp,
                        includeButtonCap = false,
                        enableBridge = false,
                    ) {
                        if (cascadingPanel != null) {
                            Row(
                                verticalAlignment = if (flippedUp) Alignment.Bottom else Alignment.Top,
                            ) {
                                if (flippedLeft) {
                                    cascadingPanel()
                                    Spacer(modifier = Modifier.width(6.dp))
                                    primaryPanel()
                                } else {
                                    primaryPanel()
                                    Spacer(modifier = Modifier.width(6.dp))
                                    cascadingPanel()
                                }
                            }
                        } else {
                            primaryPanel()
                        }
                    }
                }
            }
        }
}
