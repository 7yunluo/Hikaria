// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.LocalTextContextMenu
import androidx.compose.foundation.text.TextContextMenu
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.channels.Channel
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.ComposerFormatAction
import im.yunluo7.hikaria.protocol.ComposerMarkdownFormatter
import im.yunluo7.hikaria.ui.components.ComposerFormatIcons
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeleteResult
import im.yunluo7.hikaria.ui.components.ComposerMarkdownDeletionEngine
import im.yunluo7.hikaria.ui.components.ComposerMarkdownEditResult
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.components.LiuliContextMenuRepresentation
import im.yunluo7.hikaria.ui.dialogs.DesktopModalDialog
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Cut
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor

internal fun readDesktopClipboardText(): String? = runCatching {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
        clipboard.getData(DataFlavor.stringFlavor) as? String
    } else {
        null
    }
}.getOrNull()

internal fun computeCommonPrefixAndSuffixLengths(
    oldText: String,
    newText: String,
): Pair<Int, Int> {
    val minLen = minOf(oldText.length, newText.length)
    var prefix = 0
    while (prefix < minLen && oldText[prefix] == newText[prefix]) {
        prefix++
    }
    var suffix = 0
    val remainingMin = minLen - prefix
    while (suffix < remainingMin &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) {
        suffix++
    }
    return prefix to suffix
}

internal fun applyFormatActionToTextFieldState(
    textState: TextFieldState,
    action: ComposerFormatAction,
    linkUrl: String? = null,
    overrideRange: Pair<Int, Int>? = null,
): Boolean {
    val fullText = textState.text.toString()
    val rawStart = overrideRange?.first ?: textState.selection.min
    val rawEnd = overrideRange?.second ?: textState.selection.max
    val selMin = minOf(rawStart, rawEnd).coerceIn(0, fullText.length)
    val selMax = maxOf(rawStart, rawEnd).coerceIn(selMin, fullText.length)
    if (selMax <= selMin) return false

    val formatted = ComposerMarkdownFormatter.applyAction(
        fullText = fullText,
        selectionStart = selMin,
        selectionEnd = selMax,
        action = action,
        linkUrl = linkUrl,
    )
    val nextStart = formatted.selectionStart.coerceIn(0, formatted.text.length)
    val nextEnd = formatted.selectionEnd.coerceIn(nextStart, formatted.text.length)
    if (formatted.text == fullText &&
        nextStart == textState.selection.min &&
        nextEnd == textState.selection.max
    ) {
        return false
    }
    textState.edit {
        if (formatted.text != fullText) {
            val (prefixLen, suffixLen) = computeCommonPrefixAndSuffixLengths(fullText, formatted.text)
            replace(
                prefixLen,
                length - suffixLen,
                formatted.text.substring(prefixLen, formatted.text.length - suffixLen),
            )
        }
        selection = TextRange(
            nextStart.coerceIn(0, length),
            nextEnd.coerceIn(0, length),
        )
    }
    return true
}

internal fun applyComposerDeleteResultToTextFieldState(
    textState: TextFieldState,
    result: ComposerMarkdownDeleteResult,
) {
    replaceTextFieldStateMinimal(
        textState = textState,
        nextText = result.text,
        selectionStart = result.selectionStart,
        selectionEnd = result.selectionEnd,
    )
}

internal fun applyComposerEditResultToTextFieldState(
    textState: TextFieldState,
    result: ComposerMarkdownEditResult,
) {
    replaceTextFieldStateMinimal(
        textState = textState,
        nextText = result.text,
        selectionStart = result.selectionStart,
        selectionEnd = result.selectionEnd,
    )
}

private fun replaceTextFieldStateMinimal(
    textState: TextFieldState,
    nextText: String,
    selectionStart: Int,
    selectionEnd: Int,
) {
    val fullText = textState.text.toString()
    val nextStart = selectionStart.coerceIn(0, nextText.length)
    val nextEnd = selectionEnd.coerceIn(nextStart, nextText.length)
    textState.edit {
        if (nextText != fullText) {
            val (prefixLen, suffixLen) = computeCommonPrefixAndSuffixLengths(fullText, nextText)
            replace(
                prefixLen,
                length - suffixLen,
                nextText.substring(prefixLen, nextText.length - suffixLen),
            )
        }
        selection = TextRange(
            nextStart.coerceIn(0, length),
            nextEnd.coerceIn(0, length),
        )
    }
}

internal fun cutSelectionFromTextFieldState(
    textState: TextFieldState,
    selMin: Int,
    selMax: Int,
    composerMarkdownEnabled: Boolean,
): String? {
    val fullText = textState.text.toString()
    val start = minOf(selMin, selMax).coerceIn(0, fullText.length)
    val end = maxOf(selMin, selMax).coerceIn(start, fullText.length)
    if (end <= start) return null

    val adjusted = if (composerMarkdownEnabled) {
        ComposerMarkdownDeletionEngine.transformDeletion(
            beforeText = fullText,
            beforeSelectionStart = start,
            beforeSelectionEnd = end,
            deletedStart = start,
            deletedEnd = end,
        )
    } else {
        null
    }

    if (adjusted != null) {
        val (prefixLen, suffixLen) = computeCommonPrefixAndSuffixLengths(fullText, adjusted.text)
        val delEnd = fullText.length - suffixLen
        val copied = if (prefixLen < delEnd) {
            fullText.substring(prefixLen, delEnd)
        } else {
            fullText.substring(start, end)
        }
        applyComposerDeleteResultToTextFieldState(textState, adjusted)
        return copied
    }

    val copied = fullText.substring(start, end)
    textState.edit {
        replace(start, end, "")
        selection = TextRange(start.coerceIn(0, length))
    }
    return copied
}

internal fun deleteSelectionFromTextFieldState(
    textState: TextFieldState,
    selMin: Int,
    selMax: Int,
    composerMarkdownEnabled: Boolean,
): Boolean = cutSelectionFromTextFieldState(
    textState = textState,
    selMin = selMin,
    selMax = selMax,
    composerMarkdownEnabled = composerMarkdownEnabled,
) != null

internal fun applyFormatActionToDesktopField(
    textState: TextFieldState,
    action: ComposerFormatAction,
    linkUrl: String? = null,
    overrideRange: Pair<Int, Int>? = null,
    onSyncDraft: () -> Unit,
    onRequestFocus: () -> Unit,
    onEndComposition: () -> Unit = {},
) {
    if (textState.composition != null) {
        onEndComposition()
    }
    val changed = applyFormatActionToTextFieldState(
        textState = textState,
        action = action,
        linkUrl = linkUrl,
        overrideRange = overrideRange,
    )
    if (changed) {
        onSyncDraft()
    }
    onRequestFocus()
}

private fun buildDesktopFormattingSubmenuItems(
    textState: TextFieldState,
    onSyncDraft: () -> Unit,
    onRequestFocus: () -> Unit,
    onEndComposition: () -> Unit,
    onOpenLinkDialog: (selMin: Int, selMax: Int) -> Unit,
): List<LiuliContextMenuItem> {
    val fullText = textState.text.toString()
    val selMin = textState.selection.min.coerceIn(0, fullText.length)
    val selMax = textState.selection.max.coerceIn(selMin, fullText.length)
    val canClear = ComposerMarkdownFormatter.hasFormatting(fullText, selMin, selMax)

    fun resolveOverrideRange(): Pair<Int, Int>? =
        if (textState.selection.collapsed && textState.text.toString() == fullText && selMax > selMin) {
            selMin to selMax
        } else {
            null
        }

    fun styleItem(action: ComposerFormatAction): LiuliContextMenuItem = LiuliContextMenuItem(
        label = action.label,
        icon = ComposerFormatIcons.iconFor(action),
        onClick = {
            applyFormatActionToDesktopField(
                textState = textState,
                action = action,
                overrideRange = resolveOverrideRange(),
                onSyncDraft = onSyncDraft,
                onRequestFocus = onRequestFocus,
                onEndComposition = onEndComposition,
            )
        },
    )

    return listOf(
        styleItem(ComposerFormatAction.BOLD),
        styleItem(ComposerFormatAction.ITALIC),
        styleItem(ComposerFormatAction.UNDERLINE),
        styleItem(ComposerFormatAction.STRIKETHROUGH),
        styleItem(ComposerFormatAction.QUOTE),
        styleItem(ComposerFormatAction.MONOSPACE),
        styleItem(ComposerFormatAction.SPOILER),
        styleItem(ComposerFormatAction.HIGHLIGHT),
        styleItem(ComposerFormatAction.MATH),
        LiuliContextMenuItem(
            label = ComposerFormatAction.LINK.label,
            icon = ComposerFormatIcons.Link,
            dividerBefore = true,
            onClick = { onOpenLinkDialog(selMin, selMax) },
        ),
        LiuliContextMenuItem(
            label = ComposerFormatAction.CLEAR_FORMATTING.label,
            icon = ComposerFormatIcons.ClearFormatting,
            isEnabled = canClear,
            dividerBefore = true,
            onClick = {
                applyFormatActionToDesktopField(
                    textState = textState,
                    action = ComposerFormatAction.CLEAR_FORMATTING,
                    overrideRange = resolveOverrideRange(),
                    onSyncDraft = onSyncDraft,
                    onRequestFocus = onRequestFocus,
                    onEndComposition = onEndComposition,
                )
            },
        ),
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun buildDesktopComposerContextMenuItems(
    textState: TextFieldState,
    composerMarkdownEnabled: Boolean,
    onSyncDraft: () -> Unit,
    onTryPasteMedia: () -> Boolean,
    onTextPasted: (pastedText: String, fullDraft: String, forcePlainText: Boolean) -> Unit,
    onRequestFocus: () -> Unit,
    onEndComposition: () -> Unit,
    onOpenLinkDialog: (selMin: Int, selMax: Int) -> Unit,
): List<ContextMenuItem> {
    val fullText = textState.text.toString()
    val selMin = textState.selection.min.coerceIn(0, fullText.length)
    val selMax = textState.selection.max.coerceIn(selMin, fullText.length)
    val hasSelection = selMax > selMin
    val canUndo = textState.undoState.canUndo
    val canRedo = textState.undoState.canRedo
    val hasText = fullText.isNotEmpty()

    return buildList {
        add(
            LiuliContextMenuItem(
                label = "撤消",
                icon = ComposerFormatIcons.Undo,
                isEnabled = canUndo,
                onClick = {
                    textState.undoState.undo()
                    onSyncDraft()
                    onRequestFocus()
                },
            ),
        )
        add(
            LiuliContextMenuItem(
                label = "恢复",
                icon = ComposerFormatIcons.Redo,
                isEnabled = canRedo,
                onClick = {
                    textState.undoState.redo()
                    onSyncDraft()
                    onRequestFocus()
                },
            ),
        )
        add(
            LiuliContextMenuItem(
                label = "剪切",
                icon = MiuixIcons.Cut,
                isEnabled = hasSelection,
                dividerBefore = true,
                onClick = {
                    if (hasSelection) {
                        if (textState.composition != null) onEndComposition()
                        val copied = cutSelectionFromTextFieldState(
                            textState = textState,
                            selMin = selMin,
                            selMax = selMax,
                            composerMarkdownEnabled = composerMarkdownEnabled,
                        )
                        if (copied != null) {
                            DesktopPlatform.copyTextToClipboard(copied)
                            onSyncDraft()
                        }
                    }
                    onRequestFocus()
                },
            ),
        )
        add(
            LiuliContextMenuItem(
                label = "复制",
                icon = MiuixIcons.Copy,
                isEnabled = hasSelection,
                onClick = {
                    if (hasSelection) {
                        DesktopPlatform.copyTextToClipboard(fullText.substring(selMin, selMax))
                    }
                    onRequestFocus()
                },
            ),
        )
        add(
            LiuliContextMenuItem(
                label = "粘贴",
                icon = MiuixIcons.Paste,
                onClick = {
                    if (!onTryPasteMedia()) {
                        val rawPasted = readDesktopClipboardText()
                        if (!rawPasted.isNullOrEmpty()) {
                            if (textState.composition != null) onEndComposition()
                            val pasted = rawPasted.replace("\r\n", "\n").replace('\r', '\n')
                            textState.edit {
                                val s = selection.min.coerceIn(0, length)
                                val e = selection.max.coerceIn(s, length)
                                replace(s, e, pasted)
                                selection = TextRange((s + pasted.length).coerceIn(0, length))
                            }
                            onSyncDraft()
                            onTextPasted(pasted, textState.text.toString(), false)
                        }
                    }
                    onRequestFocus()
                },
            ),
        )
        add(
            LiuliContextMenuItem(
                label = "删除",
                icon = ComposerFormatIcons.DeleteText,
                isEnabled = hasSelection,
                onClick = {
                    if (hasSelection) {
                        if (textState.composition != null) onEndComposition()
                        if (deleteSelectionFromTextFieldState(
                                textState = textState,
                                selMin = selMin,
                                selMax = selMax,
                                composerMarkdownEnabled = composerMarkdownEnabled,
                            )
                        ) {
                            onSyncDraft()
                        }
                    }
                    onRequestFocus()
                },
            ),
        )
        if (hasSelection) {
            add(
                LiuliContextMenuItem(
                    label = "格式设置",
                    icon = ComposerFormatIcons.FormatMenu,
                    dividerBefore = true,
                    cascadingSubmenu = true,
                    children = buildDesktopFormattingSubmenuItems(
                        textState = textState,
                        onSyncDraft = onSyncDraft,
                        onRequestFocus = onRequestFocus,
                        onEndComposition = onEndComposition,
                        onOpenLinkDialog = onOpenLinkDialog,
                    ),
                ),
            )
        }
        add(
            LiuliContextMenuItem(
                label = "全选",
                icon = MiuixIcons.SelectAll,
                isEnabled = hasText,
                dividerBefore = true,
                onClick = {
                    textState.edit { selectAll() }
                    onRequestFocus()
                },
            ),
        )
    }
}

private class ActiveDesktopDropdownSession(
    val session: TextContextMenuSession,
    val dataProvider: TextContextMenuDataProvider,
)

private class DesktopComposerDropdownProvider : TextContextMenuProvider {
    var active by mutableStateOf<ActiveDesktopDropdownSession?>(null)
        private set

    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        val closeGate = Channel<Unit>(Channel.CONFLATED)
        val session = object : TextContextMenuSession {
            override fun close() {
                closeGate.trySend(Unit)
            }
        }
        val entry = ActiveDesktopDropdownSession(session = session, dataProvider = dataProvider)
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

@Suppress("DEPRECATION")
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopComposerContextMenuHost(
    textState: TextFieldState,
    composerMarkdownEnabled: Boolean = false,
    onSyncDraft: () -> Unit,
    onTryPasteMedia: () -> Boolean,
    onTextPasted: (pastedText: String, fullDraft: String, forcePlainText: Boolean) -> Unit = { _, _, _ -> },
    onRequestFocus: () -> Unit,
    onEndComposition: () -> Unit = {},
    externalLinkDialogRequest: Pair<Long, Pair<Int, Int>>? = null,
    onConsumeExternalLinkDialogRequest: (Long) -> Unit = {},
    content: @Composable () -> Unit,
) {
    var pendingLinkRange by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var anchorCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dropdownProvider = remember { DesktopComposerDropdownProvider() }
    LaunchedEffect(externalLinkDialogRequest) {
        val req = externalLinkDialogRequest ?: return@LaunchedEffect
        pendingLinkRange = req.second
        onConsumeExternalLinkDialogRequest(req.first)
    }
    val itemsProvider: () -> List<ContextMenuItem> = {
        buildDesktopComposerContextMenuItems(
            textState = textState,
            composerMarkdownEnabled = composerMarkdownEnabled,
            onSyncDraft = onSyncDraft,
            onTryPasteMedia = onTryPasteMedia,
            onTextPasted = onTextPasted,
            onRequestFocus = onRequestFocus,
            onEndComposition = onEndComposition,
            onOpenLinkDialog = { s, e -> pendingLinkRange = s to e },
        )
    }

    val legacyTextContextMenu = remember(textState) {
        object : TextContextMenu {
            @Composable
            override fun Area(
                textManager: TextContextMenu.TextManager,
                state: ContextMenuState,
                content: @Composable () -> Unit,
            ) {
                ContextMenuArea(
                    items = itemsProvider,
                    state = state,
                    content = content,
                )
            }
        }
    }

    Box(
        modifier = Modifier.onGloballyPositioned { anchorCoords = it },
    ) {
        CompositionLocalProvider(
            LocalTextContextMenuDropdownProvider provides dropdownProvider,
            LocalTextContextMenu provides legacyTextContextMenu,
        ) {
            content()
        }
        dropdownProvider.active?.let { activeEntry ->
            val coords = anchorCoords
            if (coords != null && coords.isAttached) {
                val menuState = remember(activeEntry) {
                    val pos = activeEntry.dataProvider.position(coords)
                    ContextMenuState().apply {
                        status = ContextMenuState.Status.Open(
                            Rect(pos.x, pos.y, pos.x, pos.y),
                        )
                    }
                }
                LaunchedEffect(menuState.status) {
                    if (menuState.status is ContextMenuState.Status.Closed) {
                        activeEntry.session.close()
                    }
                }
                LiuliContextMenuRepresentation.Representation(
                    state = menuState,
                    items = itemsProvider,
                )
            }
        }
    }

    pendingLinkRange?.let { (selMin, selMax) ->
        val fullText = textState.text.toString()
        val safeStart = selMin.coerceIn(0, fullText.length)
        val safeEnd = selMax.coerceIn(safeStart, fullText.length)
        val selectedLabel = fullText.substring(safeStart, safeEnd)
        DesktopCreateLinkDialog(
            selectedLabel = selectedLabel,
            onConfirm = { url ->
                pendingLinkRange = null
                applyFormatActionToDesktopField(
                    textState = textState,
                    action = ComposerFormatAction.LINK,
                    linkUrl = url,
                    overrideRange = safeStart to safeEnd,
                    onSyncDraft = onSyncDraft,
                    onRequestFocus = onRequestFocus,
                    onEndComposition = onEndComposition,
                )
            },
            onDismiss = {
                pendingLinkRange = null
                onRequestFocus()
            },
        )
    }
}

@Composable
private fun DesktopCreateLinkDialog(
    selectedLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    var urlInput by remember { mutableStateOf("") }
    val normalized = remember(urlInput) { ComposerMarkdownFormatter.normalizeLinkUrl(urlInput) }

    val subtitleText = remember(selectedLabel) {
        val compact = selectedLabel.replace(Regex("\\s+"), " ").trim()
        when {
            compact.isEmpty() -> null
            compact.length > 60 -> "文字：${compact.take(60)}…"
            else -> "文字：$compact"
        }
    }

    DesktopModalDialog(
        title = "创建链接",
        subtitle = subtitleText,
        onDismiss = onDismiss,
        width = 400.dp,
        maxHeight = 260.dp,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "确定",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = normalized != null,
                    onClick = { normalized?.let(onConfirm) },
                )
            }
        },
    ) {
        Text(
            text = "链接地址",
            fontSize = 12.5.sp,
            color = liuli.onGlassSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        TextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = "https://example.com",
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                        normalized != null
                    ) {
                        onConfirm(normalized)
                        true
                    } else {
                        false
                    }
                },
        )
    }
}
