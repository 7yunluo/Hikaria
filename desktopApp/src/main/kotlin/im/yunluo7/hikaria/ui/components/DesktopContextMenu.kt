// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.rememberPopupPositionProviderAtPosition
import im.yunluo7.hikaria.platform.DesktopInputFocusBridge
import im.yunluo7.hikaria.platform.LocalHostAwtWindow
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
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
    reserveIconSlot: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingIcon: ImageVector? = null,
    trailingIconTint: Color = textColor,
) {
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
                        tint = textColor,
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
                tint = trailingIconTint,
                modifier = Modifier.size(16.dp),
            )
        }
    } else {
        null
    }
    DesktopContextMenuCustomRow(
        label = label,
        textColor = textColor,
        hoverBg = hoverBg,
        onClick = onClick,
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
    iconContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var hovered by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(DESKTOP_CONTEXT_MENU_ROW_SHAPE)
            .background(if (hovered) hoverBg else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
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
    val isDanger: Boolean = false,
    val isSelected: Boolean = false,
    val dividerBefore: Boolean = false,
    val leadingContent: (@Composable () -> Unit)? = null,
    val children: List<LiuliContextMenuItem> = emptyList(),
    onClick: () -> Unit = {},
) : ContextMenuItem(label = label, onClick = onClick)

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

object LiuliContextMenuRepresentation : ContextMenuRepresentation {
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    override fun Representation(
        state: ContextMenuState,
        items: () -> List<ContextMenuItem>,
    ) {
        val status = state.status
        if (status !is ContextMenuState.Status.Open) return
        val menuItems = remember(status) { items() }
        if (menuItems.isEmpty()) return

        val popupPositionProvider = rememberPopupPositionProviderAtPosition(
            positionPx = status.rect.center,
            windowMargin = 8.dp,
        )
        val hostWindow = LocalHostAwtWindow.current
        DisposableEffect(status, hostWindow) {
            onDispose {
                DesktopInputFocusBridge.ensureCanvasFocusedAndImeReady(hostWindow)
            }
        }

        Popup(
            popupPositionProvider = popupPositionProvider,
            onDismissRequest = { state.status = ContextMenuState.Status.Closed },
            properties = PopupProperties(focusable = true),
        ) {
            var submenuStack by remember(status) {
                mutableStateOf<List<Pair<String, List<ContextMenuItem>>>>(emptyList())
            }
            val openProgress = remember(status) { Animatable(0f) }
            LaunchedEffect(status) {
                openProgress.snapTo(0f)
                openProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
                )
            }

            val liuli = LocalLiuliPalette.current
            val dangerColor = MiuixTheme.colorScheme.error
            val activeTitle = submenuStack.lastOrNull()?.first
            val activeItems = submenuStack.lastOrNull()?.second ?: menuItems
            val hasAnyIcon = remember(activeItems) {
                activeItems.any { item ->
                    val styled = item as? LiuliContextMenuItem
                    styled?.leadingContent != null ||
                        (styled?.icon ?: resolveDefaultContextMenuIcon(item.label)) != null
                }
            }

            val menuScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val p = openProgress.value.coerceAtLeast(0f)
                        scaleX = 0.88f + 0.12f * p
                        scaleY = 0.76f + 0.24f * p
                        alpha = (p * 1.4f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.15f, 0f)
                    }
                    .shadow(16.dp, DESKTOP_CONTEXT_MENU_SHAPE, clip = false)
                    .clip(DESKTOP_CONTEXT_MENU_SHAPE)
                    .background(liuli.dialogSurface)
                    .border(0.6.dp, liuli.hairline, DESKTOP_CONTEXT_MENU_SHAPE),
            ) {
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
                            reserveIconSlot = hasAnyIcon,
                            leadingContent = styled?.leadingContent,
                            trailingIcon = trailingIcon,
                            trailingIconTint = if (hasChildren) liuli.onGlassSecondary else liuli.brand,
                            onClick = {
                                if (hasChildren) {
                                    submenuStack = submenuStack + (item.label to children)
                                } else {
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
}
