// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.channels.Channel
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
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
import im.yunluo7.hikaria.protocol.ComposerFormatAction
import im.yunluo7.hikaria.protocol.ComposerMarkdownFormatter
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ComposerFormatIcons
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeletionEngine
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private val AndroidToolbarPillShape = RoundedCornerShape(14.dp)
private val AndroidFormatMenuShape = RoundedCornerShape(16.dp)
private val AndroidFormatRowShape = RoundedCornerShape(10.dp)

internal data class AndroidComposerCutResult(
    val copiedText: String,
    val nextText: String,
    val selectionStart: Int,
    val selectionEnd: Int,
)

internal fun applyAndroidComposerCut(
    fullText: String,
    selectionStart: Int,
    selectionEnd: Int,
    composerMarkdownEnabled: Boolean,
): AndroidComposerCutResult {
    val selMin = minOf(selectionStart, selectionEnd).coerceIn(0, fullText.length)
    val selMax = maxOf(selectionStart, selectionEnd).coerceIn(selMin, fullText.length)
    if (selMin == selMax) {
        return AndroidComposerCutResult(
            copiedText = "",
            nextText = fullText,
            selectionStart = selMin,
            selectionEnd = selMax,
        )
    }
    if (composerMarkdownEnabled) {
        val adjusted = ComposerMarkdownDeletionEngine.transformDeletion(
            beforeText = fullText,
            beforeSelectionStart = selMin,
            beforeSelectionEnd = selMax,
            deletedStart = selMin,
            deletedEnd = selMax,
        )
        if (adjusted != null) {
            var prefix = 0
            val minLen = minOf(fullText.length, adjusted.text.length)
            while (prefix < minLen && fullText[prefix] == adjusted.text[prefix]) {
                prefix++
            }
            var suffix = 0
            val maxSuffix = minLen - prefix
            while (suffix < maxSuffix &&
                fullText[fullText.length - 1 - suffix] == adjusted.text[adjusted.text.length - 1 - suffix]
            ) {
                suffix++
            }
            val delEnd = fullText.length - suffix
            val copied = if (prefix < delEnd) {
                fullText.substring(prefix, delEnd)
            } else {
                fullText.substring(selMin, selMax)
            }
            return AndroidComposerCutResult(
                copiedText = copied,
                nextText = adjusted.text,
                selectionStart = adjusted.selectionStart.coerceIn(0, adjusted.text.length),
                selectionEnd = adjusted.selectionEnd.coerceIn(0, adjusted.text.length),
            )
        }
    }
    return AndroidComposerCutResult(
        copiedText = fullText.substring(selMin, selMax),
        nextText = fullText.substring(0, selMin) + fullText.substring(selMax),
        selectionStart = selMin,
        selectionEnd = selMin,
    )
}

private fun replaceTextFieldStateMinimal(
    textFieldState: TextFieldState,
    fullText: String,
    targetText: String,
    selectionStart: Int,
    selectionEnd: Int,
) {
    var prefixLen = 0
    val minLen = minOf(fullText.length, targetText.length)
    while (prefixLen < minLen && fullText[prefixLen] == targetText[prefixLen]) {
        prefixLen++
    }
    var suffixLen = 0
    val maxSuffix = minLen - prefixLen
    while (suffixLen < maxSuffix &&
        fullText[fullText.length - 1 - suffixLen] == targetText[targetText.length - 1 - suffixLen]
    ) {
        suffixLen++
    }
    textFieldState.edit {
        val replaceEnd = (length - suffixLen).coerceIn(prefixLen, length)
        val replacementEnd = (targetText.length - suffixLen).coerceIn(prefixLen, targetText.length)
        if (prefixLen != replaceEnd || prefixLen != replacementEnd) {
            replace(prefixLen, replaceEnd, targetText.substring(prefixLen, replacementEnd))
        }
        selection = TextRange(
            selectionStart.coerceIn(0, length),
            selectionEnd.coerceIn(0, length),
        )
    }
}

private fun applyFormatActionToAndroidField(
    textFieldState: TextFieldState,
    action: ComposerFormatAction,
    linkUrl: String? = null,
    overrideRange: Pair<Int, Int>? = null,
    onSyncDraft: (String) -> Unit,
) {
    val fullText = textFieldState.text.toString()
    val rawStart = overrideRange?.first ?: textFieldState.selection.min
    val rawEnd = overrideRange?.second ?: textFieldState.selection.max
    val selMin = minOf(rawStart, rawEnd).coerceIn(0, fullText.length)
    val selMax = maxOf(rawStart, rawEnd).coerceIn(selMin, fullText.length)
    val formatted = ComposerMarkdownFormatter.applyAction(
        fullText = fullText,
        selectionStart = selMin,
        selectionEnd = selMax,
        action = action,
        linkUrl = linkUrl,
    )
    if (formatted.text != fullText ||
        formatted.selectionStart != selMin ||
        formatted.selectionEnd != selMax
    ) {
        replaceTextFieldStateMinimal(
            textFieldState = textFieldState,
            fullText = fullText,
            targetText = formatted.text,
            selectionStart = formatted.selectionStart,
            selectionEnd = formatted.selectionEnd,
        )
        onSyncDraft(textFieldState.text.toString())
    }
}

private class ActiveAndroidTextMenuSession(
    val session: TextContextMenuSession,
    val dataProvider: TextContextMenuDataProvider,
)

private class AndroidComposerMenuProvider : TextContextMenuProvider {
    var active by mutableStateOf<ActiveAndroidTextMenuSession?>(null)
        private set

    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        val closeGate = Channel<Unit>(Channel.CONFLATED)
        val session = object : TextContextMenuSession {
            override fun close() {
                closeGate.trySend(Unit)
            }
        }
        val entry = ActiveAndroidTextMenuSession(session = session, dataProvider = dataProvider)
        active = entry
        try {
            closeGate.receive()
        } finally {
            if (active === entry) {
                active = null
            }
        }
    }
}

@Composable
internal fun AndroidComposerTextToolbarHost(
    textFieldState: TextFieldState,
    composerMarkdownEnabled: Boolean = false,
    onSyncDraft: (String) -> Unit,
    onPasteText: (pastedText: String, fullDraft: String) -> Unit = { _, _ -> },
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    var pendingLinkRange by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var anchorCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val menuProvider = remember { AndroidComposerMenuProvider() }

    Box(
        modifier = Modifier.onGloballyPositioned { anchorCoords = it },
    ) {
        CompositionLocalProvider(
            LocalTextContextMenuToolbarProvider provides menuProvider,
            LocalTextContextMenuDropdownProvider provides menuProvider,
        ) {
            content()
        }
        menuProvider.active?.let { activeEntry ->
            val coords = anchorCoords
            if (coords != null && coords.isAttached) {
                AndroidComposerSelectionPopup(
                    session = activeEntry.session,
                    dataProvider = activeEntry.dataProvider,
                    anchorLayoutCoordinates = { coords },
                    textFieldState = textFieldState,
                    composerMarkdownEnabled = composerMarkdownEnabled,
                    clipboard = clipboard,
                    onSyncDraft = onSyncDraft,
                    onPasteText = onPasteText,
                    onOpenLinkDialog = { s, e ->
                        activeEntry.session.close()
                        pendingLinkRange = s to e
                    },
                )
            }
        }
    }

    pendingLinkRange?.let { (selMin, selMax) ->
        val fullText = textFieldState.text.toString()
        val safeStart = selMin.coerceIn(0, fullText.length)
        val safeEnd = selMax.coerceIn(safeStart, fullText.length)
        val selectedLabel = fullText.substring(safeStart, safeEnd)
        AndroidCreateLinkDialog(
            selectedLabel = selectedLabel,
            onConfirm = { url ->
                pendingLinkRange = null
                applyFormatActionToAndroidField(
                    textFieldState = textFieldState,
                    action = ComposerFormatAction.LINK,
                    linkUrl = url,
                    overrideRange = safeStart to safeEnd,
                    onSyncDraft = onSyncDraft,
                )
            },
            onDismiss = { pendingLinkRange = null },
        )
    }
}

@Composable
private fun AndroidComposerSelectionPopup(
    session: TextContextMenuSession,
    dataProvider: TextContextMenuDataProvider,
    anchorLayoutCoordinates: () -> LayoutCoordinates,
    textFieldState: TextFieldState,
    composerMarkdownEnabled: Boolean,
    clipboard: ClipboardManager?,
    onSyncDraft: (String) -> Unit,
    onPasteText: (pastedText: String, fullDraft: String) -> Unit,
    onOpenLinkDialog: (selMin: Int, selMax: Int) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val gapPx = with(density) { 10.dp.roundToPx() }
    val marginPx = with(density) { 10.dp.roundToPx() }
    var showFormattingMenu by remember(session) { mutableStateOf(false) }

    val fullText = textFieldState.text.toString()
    val selMin = textFieldState.selection.min.coerceIn(0, fullText.length)
    val selMax = textFieldState.selection.max.coerceIn(selMin, fullText.length)
    val hasSelection = selMax > selMin
    val clipboardText = remember(session, clipboard, context) {
        runCatching {
            val clip = clipboard?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }.getOrNull()
    }
    val canSelectAll = fullText.isNotEmpty() && (selMax - selMin) < fullText.length

    val positionProvider = remember(dataProvider, anchorLayoutCoordinates, gapPx, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val coords = anchorLayoutCoordinates()
                val contentRect = runCatching { dataProvider.contentBounds(coords) }.getOrNull()
                val targetLeft = if (contentRect != null) {
                    anchorBounds.left + contentRect.left.roundToInt()
                } else {
                    anchorBounds.left
                }
                val targetRight = if (contentRect != null) {
                    anchorBounds.left + contentRect.right.roundToInt()
                } else {
                    anchorBounds.right
                }
                val targetTop = if (contentRect != null) {
                    anchorBounds.top + contentRect.top.roundToInt()
                } else {
                    anchorBounds.top
                }
                val targetBottom = if (contentRect != null) {
                    anchorBounds.top + contentRect.bottom.roundToInt()
                } else {
                    anchorBounds.bottom
                }

                val centerX = (targetLeft + targetRight) / 2
                val x = (centerX - popupContentSize.width / 2)
                    .coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                val aboveY = targetTop - popupContentSize.height - gapPx
                val y = if (aboveY >= marginPx) {
                    aboveY
                } else {
                    (targetBottom + gapPx)
                        .coerceIn(marginPx, (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx))
                }
                return IntOffset(x, y)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = { session.close() },
        properties = PopupProperties(focusable = false),
    ) {
        val surfaceBg = MiuixTheme.colorScheme.surfaceContainerHigh
        val borderColor = MiuixTheme.colorScheme.dividerLine
        val fgColor = MiuixTheme.colorScheme.onSurface
        val secondaryFg = MiuixTheme.colorScheme.onSurfaceVariantSummary

        if (!showFormattingMenu) {
            Row(
                modifier = Modifier
                    .shadow(8.dp, AndroidToolbarPillShape)
                    .clip(AndroidToolbarPillShape)
                    .background(surfaceBg)
                    .border(0.6.dp, borderColor, AndroidToolbarPillShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (hasSelection) {
                    AndroidToolbarPillAction(label = "剪切", textColor = fgColor) {
                        val cut = applyAndroidComposerCut(
                            fullText = fullText,
                            selectionStart = selMin,
                            selectionEnd = selMax,
                            composerMarkdownEnabled = composerMarkdownEnabled,
                        )
                        clipboard?.setPrimaryClip(ClipData.newPlainText("text", cut.copiedText))
                        replaceTextFieldStateMinimal(
                            textFieldState = textFieldState,
                            fullText = fullText,
                            targetText = cut.nextText,
                            selectionStart = cut.selectionStart,
                            selectionEnd = cut.selectionEnd,
                        )
                        onSyncDraft(textFieldState.text.toString())
                        session.close()
                    }
                    AndroidToolbarPillAction(label = "复制", textColor = fgColor) {
                        clipboard?.setPrimaryClip(ClipData.newPlainText("text", fullText.substring(selMin, selMax)))
                        session.close()
                    }
                }
                if (clipboardText != null) {
                    AndroidToolbarPillAction(label = "粘贴", textColor = fgColor) {
                        val normalizedClip = clipboardText.replace("\r\n", "\n").replace('\r', '\n')
                        textFieldState.edit {
                            val s = selection.min.coerceIn(0, length)
                            val e = selection.max.coerceIn(s, length)
                            replace(s, e, normalizedClip)
                            selection = TextRange((s + normalizedClip.length).coerceIn(0, length))
                        }
                        val updated = textFieldState.text.toString()
                        onSyncDraft(updated)
                        onPasteText(normalizedClip, updated)
                        session.close()
                    }
                }
                if (canSelectAll) {
                    AndroidToolbarPillAction(label = "全选", textColor = fgColor) {
                        textFieldState.edit { selectAll() }
                    }
                }
                if (hasSelection) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .width(0.6.dp)
                            .height(18.dp)
                            .background(borderColor),
                    )
                    AndroidToolbarPillAction(
                        label = "格式设置",
                        icon = ComposerFormatIcons.FormatMenu,
                        textColor = MiuixTheme.colorScheme.primary,
                    ) {
                        showFormattingMenu = true
                    }
                }
            }
        } else {
            val canClear = ComposerMarkdownFormatter.hasFormatting(fullText, selMin, selMax)
            Column(
                modifier = Modifier
                    .shadow(10.dp, AndroidFormatMenuShape)
                    .clip(AndroidFormatMenuShape)
                    .background(surfaceBg)
                    .border(0.6.dp, borderColor, AndroidFormatMenuShape)
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 186.dp, max = 240.dp)
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .clip(AndroidFormatRowShape)
                        .clickable { showFormattingMenu = false }
                        .height(38.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MiuixIcons.ChevronBackward,
                        contentDescription = "返回",
                        tint = secondaryFg,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "格式设置",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = secondaryFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .height(0.6.dp)
                        .background(borderColor),
                )

                val styleActions = listOf(
                    ComposerFormatAction.BOLD,
                    ComposerFormatAction.ITALIC,
                    ComposerFormatAction.UNDERLINE,
                    ComposerFormatAction.STRIKETHROUGH,
                    ComposerFormatAction.QUOTE,
                    ComposerFormatAction.MONOSPACE,
                    ComposerFormatAction.SPOILER,
                    ComposerFormatAction.HIGHLIGHT,
                    ComposerFormatAction.MATH,
                )
                styleActions.forEach { action ->
                    AndroidFormatMenuRow(
                        icon = ComposerFormatIcons.iconFor(action),
                        label = action.label,
                        textColor = fgColor,
                        enabled = true,
                        onClick = {
                            applyFormatActionToAndroidField(
                                textFieldState = textFieldState,
                                action = action,
                                onSyncDraft = onSyncDraft,
                            )
                            session.close()
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .height(0.6.dp)
                        .background(borderColor),
                )
                AndroidFormatMenuRow(
                    icon = ComposerFormatIcons.Link,
                    label = ComposerFormatAction.LINK.label,
                    textColor = fgColor,
                    enabled = true,
                    onClick = { onOpenLinkDialog(selMin, selMax) },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .height(0.6.dp)
                        .background(borderColor),
                )
                AndroidFormatMenuRow(
                    icon = ComposerFormatIcons.ClearFormatting,
                    label = ComposerFormatAction.CLEAR_FORMATTING.label,
                    textColor = fgColor,
                    enabled = canClear,
                    onClick = {
                        applyFormatActionToAndroidField(
                            textFieldState = textFieldState,
                            action = ComposerFormatAction.CLEAR_FORMATTING,
                            onSyncDraft = onSyncDraft,
                        )
                        session.close()
                    },
                )
            }
        }
    }
}

@Composable
private fun AndroidToolbarPillAction(
    label: String,
    textColor: Color,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AndroidFormatMenuRow(
    icon: ImageVector,
    label: String,
    textColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val effectiveColor = if (enabled) textColor else textColor.copy(alpha = 0.36f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(AndroidFormatRowShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .height(40.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = effectiveColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            color = effectiveColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AndroidCreateLinkDialog(
    selectedLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var urlInput by remember { mutableStateOf("") }
    val normalized = remember(urlInput) { ComposerMarkdownFormatter.normalizeLinkUrl(urlInput) }
    val summaryPreview = remember(selectedLabel) {
        val compact = selectedLabel.replace(Regex("\\s+"), " ").trim()
        if (compact.isEmpty()) {
            null
        } else if (compact.length > 60) {
            "文字：${compact.take(60)}…"
        } else {
            "文字：$compact"
        }
    }

    CenteredDialog(
        show = true,
        title = "创建链接",
        summary = summaryPreview,
        onDismissRequest = onDismiss,
        footer = {
            TextButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            TextButton(
                text = "确定",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = normalized != null,
                onClick = { normalized?.let(onConfirm) },
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        TextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = "https://example.com",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
