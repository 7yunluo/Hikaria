// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import kotlinx.coroutines.delay

@Immutable
enum class ComposerMarkdownBannerMode {
    HIDDEN,
    EXPANDED_PASTE_TOAST,
    COMPACT_CHIP,
}

/**
 * Pure per-draft state machine for [ComposerMarkdownModeBanner].
 *
 * Supports two presentation states above the composer:
 * 1. [ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST]: 2-line floating paste pill
 *    showing mode status and a 1-click switch action, auto-collapsing after [DEFAULT_TOAST_DURATION_MS]
 *    or on subsequent non-paste edits.
 * 2. [ComposerMarkdownBannerMode.COMPACT_CHIP]: sleek compact switcher capsule shown while
 *    the current draft contains Markdown syntax.
 */
@Immutable
data class ComposerMarkdownBannerState(
    val draftMarkdownOverride: Boolean? = null,
    val mode: ComposerMarkdownBannerMode = ComposerMarkdownBannerMode.HIDDEN,
    val toastToken: Int = 0,
    val hasMarkdownInDraft: Boolean = false,
    val toastDraftSnapshot: String? = null,
    val pendingPasteToast: Boolean = false,
) {
    fun effectiveMarkdownEnabled(settingEnabled: Boolean): Boolean =
        draftMarkdownOverride ?: settingEnabled

    fun onDraftChanged(
        draft: String,
        settingEnabled: Boolean,
        isFromPaste: Boolean = false,
    ): ComposerMarkdownBannerState {
        if (draft.isBlank()) {
            return ComposerMarkdownBannerState()
        }
        val hasMd = MessageMarkdownParser.hasMarkdownSyntax(draft)
        if (!hasMd) {
            return copy(
                mode = ComposerMarkdownBannerMode.HIDDEN,
                hasMarkdownInDraft = false,
                toastDraftSnapshot = null,
                pendingPasteToast = false,
            )
        }
        if (pendingPasteToast) {
            return copy(
                mode = ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST,
                hasMarkdownInDraft = true,
                toastDraftSnapshot = draft,
                pendingPasteToast = false,
            )
        }
        if (mode == ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST) {
            if (isFromPaste || draft == toastDraftSnapshot) {
                return copy(
                    hasMarkdownInDraft = true,
                    toastDraftSnapshot = draft,
                )
            }
            return copy(
                mode = ComposerMarkdownBannerMode.COMPACT_CHIP,
                hasMarkdownInDraft = true,
                toastDraftSnapshot = null,
            )
        }
        return copy(
            mode = ComposerMarkdownBannerMode.COMPACT_CHIP,
            hasMarkdownInDraft = true,
            toastDraftSnapshot = null,
        )
    }

    /**
     * Call when explicit paste occurs (e.g., Ctrl+V, Ctrl+Shift+V plain paste, or context menu paste)
     * and the resulting [fullDraft] is already known.
     */
    fun onPaste(
        pastedText: String,
        fullDraft: String,
        settingEnabled: Boolean,
        forcePlainText: Boolean = false,
    ): ComposerMarkdownBannerState {
        if (fullDraft.isBlank()) {
            return ComposerMarkdownBannerState()
        }
        val pastedHasMd = MessageMarkdownParser.hasMarkdownSyntax(pastedText)
        val draftHasMd = pastedHasMd || MessageMarkdownParser.hasMarkdownSyntax(fullDraft)
        val nextOverride = if (forcePlainText && pastedHasMd) false else draftMarkdownOverride
        if (!pastedHasMd) {
            return copy(
                draftMarkdownOverride = nextOverride,
                mode = if (draftHasMd) ComposerMarkdownBannerMode.COMPACT_CHIP else ComposerMarkdownBannerMode.HIDDEN,
                hasMarkdownInDraft = draftHasMd,
                toastDraftSnapshot = null,
                pendingPasteToast = false,
            )
        }
        return copy(
            draftMarkdownOverride = nextOverride,
            mode = ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST,
            toastToken = toastToken + 1,
            hasMarkdownInDraft = true,
            toastDraftSnapshot = fullDraft,
            pendingPasteToast = false,
        )
    }

    /**
     * Call from `ComposerMarkdownInputTransformation.onMarkdownPasteDetected` when paste
     * originates from the system IME / clipboard directly into `BasicTextField` before the
     * surrounding Composable observes the updated draft text.
     */
    fun onPasteDetected(
        pastedText: String,
        settingEnabled: Boolean,
        fullDraft: String? = null,
    ): ComposerMarkdownBannerState {
        if (!MessageMarkdownParser.hasMarkdownSyntax(pastedText)) return this
        return copy(
            mode = ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST,
            toastToken = toastToken + 1,
            hasMarkdownInDraft = true,
            toastDraftSnapshot = fullDraft,
            pendingPasteToast = fullDraft == null,
        )
    }

    fun onToggleMode(settingEnabled: Boolean): ComposerMarkdownBannerState {
        val nextEnabled = !effectiveMarkdownEnabled(settingEnabled)
        return when (mode) {
            ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST -> copy(
                draftMarkdownOverride = nextEnabled,
                toastToken = toastToken + 1,
            )

            ComposerMarkdownBannerMode.COMPACT_CHIP -> copy(
                draftMarkdownOverride = nextEnabled,
            )

            ComposerMarkdownBannerMode.HIDDEN -> copy(
                draftMarkdownOverride = nextEnabled,
                mode = if (hasMarkdownInDraft) ComposerMarkdownBannerMode.COMPACT_CHIP else ComposerMarkdownBannerMode.HIDDEN,
            )
        }
    }

    fun onToastTimeout(): ComposerMarkdownBannerState {
        if (mode != ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST) return this
        return copy(
            mode = if (hasMarkdownInDraft) ComposerMarkdownBannerMode.COMPACT_CHIP else ComposerMarkdownBannerMode.HIDDEN,
            toastDraftSnapshot = null,
            pendingPasteToast = false,
        )
    }

    fun onSettingChanged(
        newSettingEnabled: Boolean,
        currentDraft: String,
    ): ComposerMarkdownBannerState {
        if (currentDraft.isBlank()) return ComposerMarkdownBannerState()
        val hasMd = MessageMarkdownParser.hasMarkdownSyntax(currentDraft)
        return ComposerMarkdownBannerState(
            draftMarkdownOverride = null,
            mode = if (hasMd) ComposerMarkdownBannerMode.COMPACT_CHIP else ComposerMarkdownBannerMode.HIDDEN,
            toastToken = toastToken,
            hasMarkdownInDraft = hasMd,
            toastDraftSnapshot = null,
            pendingPasteToast = false,
        )
    }

    companion object {
        const val DEFAULT_TOAST_DURATION_MS: Long = 9000L
    }
}

private val DefaultExpandedBannerShape: Shape = RoundedCornerShape(20.dp)
private val DefaultCompactBannerShape: Shape = RoundedCornerShape(50)
private val DefaultBannerSurfaceColor = Color(0xCC1C222D)
private val DefaultBannerBorderColor = Color.White.copy(alpha = 0.16f)
private val BannerTitleColor = Color.White
private val BannerSubtitleColor = Color.White.copy(alpha = 0.76f)
private val BannerDefaultActionAccent = Color(0xFF64B5F6)
private val BannerDividerColor = Color.White.copy(alpha = 0.16f)

/**
 * Floating pill banner hovered directly above the chat composer for instant toggling between
 * live Markdown rendering and plain-text editing without stealing focus from the text field.
 *
 * Platform callers can provide [surface] (e.g., native translucent glass panels) along with
 * theme-matched [titleColor], [subtitleColor], [dividerColor], and [accentColor].
 */
@Composable
fun ComposerMarkdownModeBanner(
    state: ComposerMarkdownBannerState,
    settingEnabled: Boolean,
    onToggleMode: () -> Unit,
    onToastTimeout: () -> Unit,
    accentColor: Color = BannerDefaultActionAccent,
    titleColor: Color = BannerTitleColor,
    subtitleColor: Color = BannerSubtitleColor,
    dividerColor: Color = BannerDividerColor,
    expandedShape: Shape = DefaultExpandedBannerShape,
    compactShape: Shape = DefaultCompactBannerShape,
    appFontFamily: FontFamily = FontFamily.Default,
    autoCollapseMs: Long = ComposerMarkdownBannerState.DEFAULT_TOAST_DURATION_MS,
    modifier: Modifier = Modifier,
    surface: @Composable (shape: Shape, content: @Composable () -> Unit) -> Unit = { shape, content ->
        DefaultComposerMarkdownBannerSurface(
            shape = shape,
            content = content,
        )
    },
) {
    val effectiveEnabled = state.effectiveMarkdownEnabled(settingEnabled)
    val resolvedAccent = remember(accentColor) {
        if (accentColor == Color.Unspecified) BannerDefaultActionAccent else accentColor
    }
    val resolvedTitle = remember(titleColor) {
        if (titleColor == Color.Unspecified) BannerTitleColor else titleColor
    }
    val resolvedSubtitle = remember(subtitleColor, resolvedTitle) {
        if (subtitleColor == Color.Unspecified) resolvedTitle.copy(alpha = 0.74f) else subtitleColor
    }
    val resolvedDivider = remember(dividerColor, resolvedTitle) {
        if (dividerColor == Color.Unspecified) resolvedTitle.copy(alpha = 0.16f) else dividerColor
    }

    LaunchedEffect(state.mode, state.toastToken, autoCollapseMs) {
        if (state.mode == ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST && autoCollapseMs > 0L) {
            delay(autoCollapseMs)
            onToastTimeout()
        }
    }

    AnimatedVisibility(
        visible = state.mode != ComposerMarkdownBannerMode.HIDDEN,
        enter = slideInVertically(animationSpec = tween(durationMillis = 160)) { it / 2 } +
            fadeIn(animationSpec = tween(durationMillis = 200)),
        exit = slideOutVertically(animationSpec = tween(durationMillis = 160)) { it / 2 } +
            fadeOut(animationSpec = tween(durationMillis = 160)),
        modifier = modifier.focusProperties { canFocus = false },
    ) {
        val shape = if (state.mode == ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST) {
            expandedShape
        } else {
            compactShape
        }
        Box(modifier = Modifier.focusProperties { canFocus = false }) {
            surface(shape) {
                Box(
                    modifier = Modifier
                        .focusProperties { canFocus = false }
                        .animateContentSize(animationSpec = tween(durationMillis = 180)),
                ) {
                    if (state.mode == ComposerMarkdownBannerMode.EXPANDED_PASTE_TOAST) {
                        ExpandedPasteToastContent(
                            markdownEnabled = effectiveEnabled,
                            titleColor = resolvedTitle,
                            subtitleColor = resolvedSubtitle,
                            actionColor = resolvedAccent,
                            appFontFamily = appFontFamily,
                            onToggleMode = onToggleMode,
                        )
                    } else {
                        CompactModeChipContent(
                            markdownEnabled = effectiveEnabled,
                            titleColor = resolvedTitle,
                            subtitleColor = resolvedSubtitle,
                            dividerColor = resolvedDivider,
                            actionColor = resolvedAccent,
                            appFontFamily = appFontFamily,
                            onToggleMode = onToggleMode,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultComposerMarkdownBannerSurface(
    shape: Shape,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.24f),
                spotColor = Color.Black.copy(alpha = 0.30f),
            )
            .clip(shape)
            .background(DefaultBannerSurfaceColor)
            .border(0.75.dp, DefaultBannerBorderColor, shape),
    ) {
        content()
    }
}

@Composable
private fun ExpandedPasteToastContent(
    markdownEnabled: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    actionColor: Color,
    appFontFamily: FontFamily,
    onToggleMode: () -> Unit,
) {
    val title = if (markdownEnabled) "已应用 Markdown 格式" else "以纯文字形式粘贴"
    val subtitle = if (markdownEnabled) "切换为纯文字形式" else "应用 Markdown 格式"
    val actionLabel = if (markdownEnabled) "纯文本" else "应用"
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val actionBg = when {
        isPressed -> actionColor.copy(alpha = 0.20f)
        isHovered -> actionColor.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .padding(start = 18.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BasicText(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = titleColor,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFontFamily,
                ),
            )
            BasicText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = subtitleColor,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = appFontFamily,
                ),
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(actionBg)
                .focusProperties { canFocus = false }
                .hoverable(interactionSource = interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onToggleMode,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = actionLabel,
                maxLines = 1,
                style = TextStyle(
                    color = actionColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFontFamily,
                ),
            )
        }
    }
}

@Composable
private fun CompactModeChipContent(
    markdownEnabled: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    dividerColor: Color,
    actionColor: Color,
    appFontFamily: FontFamily,
    onToggleMode: () -> Unit,
) {
    val statusLabel = if (markdownEnabled) "Markdown" else "纯文本"
    val actionLabel = if (markdownEnabled) "纯文本" else "应用 Markdown"
    val dotColor = if (markdownEnabled) actionColor else subtitleColor.copy(alpha = 0.62f)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val actionBg = when {
        isPressed -> actionColor.copy(alpha = 0.20f)
        isHovered -> actionColor.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .height(32.dp)
            .padding(start = 13.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            BasicText(
                text = statusLabel,
                maxLines = 1,
                style = TextStyle(
                    color = titleColor.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = appFontFamily,
                ),
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(12.dp)
                .background(dividerColor),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(actionBg)
                .focusProperties { canFocus = false }
                .hoverable(interactionSource = interactionSource)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onToggleMode,
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = actionLabel,
                maxLines = 1,
                style = TextStyle(
                    color = actionColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFontFamily,
                ),
            )
        }
    }
}
