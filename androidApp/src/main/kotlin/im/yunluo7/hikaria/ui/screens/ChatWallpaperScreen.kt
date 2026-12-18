// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPreset
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.MAX_WALLPAPER_DIM_ALPHA
import im.yunluo7.hikaria.data.MIN_WALLPAPER_DIM_ALPHA
import im.yunluo7.hikaria.data.computeWallpaperPresetColumns
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatWallpaperBackground
import im.yunluo7.hikaria.ui.components.GlassSwitchPreference
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.themeSliderColors
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ChatWallpaperScreen(
    store: AppStore,
    insets: WindowInsets,
    initialRoomId: Long? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = store.prefsState
    val isDarkTheme = LocalChatColors.current.isDark

    var selectedRoomId by remember(initialRoomId) { mutableStateOf(initialRoomId) }
    var pendingSliderWallpaper by remember(initialRoomId) { mutableStateOf<ChatWallpaper?>(null) }
    var showRoomPicker by remember { mutableStateOf(false) }
    var editorSource by remember { mutableStateOf<WallpaperEditorSource?>(null) }

    val persistedWallpaper = selectedRoomId?.let { prefs.effectiveWallpaperFor(it) } ?: prefs.globalChatWallpaper
    val currentWallpaper = pendingSliderWallpaper ?: persistedWallpaper
    val selectedRoom = selectedRoomId?.let { rid -> store.rooms.firstOrNull { it.roomId == rid } }
    val hasRoomOverride = selectedRoomId != null && selectedRoomId in prefs.roomChatWallpapers

    fun commitWallpaper(targetRoomId: Long?, next: ChatWallpaper) {
        pendingSliderWallpaper = null
        if (targetRoomId != null) {
            store.setRoomChatWallpaper(targetRoomId, next)
        } else {
            store.setGlobalChatWallpaper(next, clearRoomOverrides = false)
        }
    }

    fun flushPendingSlider(targetRoomId: Long?) {
        val pending = pendingSliderWallpaper ?: return
        commitWallpaper(targetRoomId, pending)
    }

    val latestSelectedRoomId by rememberUpdatedState(selectedRoomId)
    val latestPendingSlider by rememberUpdatedState(pendingSliderWallpaper)
    DisposableEffect(Unit) {
        onDispose {
            val pending = latestPendingSlider ?: return@onDispose
            val targetRoomId = latestSelectedRoomId
            if (targetRoomId != null) {
                store.setRoomChatWallpaper(targetRoomId, pending)
            } else {
                store.setGlobalChatWallpaper(pending, clearRoomOverrides = false)
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        flushPendingSlider(selectedRoomId)
        editorSource = WallpaperEditorSource.NewUri(uri)
    }

    val currentImageExists = remember(currentWallpaper.type, currentWallpaper.imagePath, currentWallpaper.sourceImagePath) {
        currentWallpaper.type == ChatWallpaperType.IMAGE && (
            currentWallpaper.sourceImagePath?.takeIf { it.isNotBlank() }?.let { File(it).exists() } == true ||
                currentWallpaper.imagePath?.takeIf { it.isNotBlank() }?.let { File(it).exists() } == true
            )
    }

    val previewHint = if (
        isDarkTheme &&
        prefs.dimChatWallpaperInDarkMode &&
        currentWallpaper.type != ChatWallpaperType.DEFAULT
    ) {
        "深色模式已自动压暗"
    } else {
        null
    }

    SettingsSubPageScaffold(
        title = "聊天背景",
        insets = insets,
        onBack = {
            flushPendingSlider(selectedRoomId)
            onBack()
        },
    ) {
        item(key = "wallpaper_scope") {
            SectionGroup(title = "生效范围", hint = "修改自动保存") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SegmentedSelector(
                        options = listOf("所有聊天", "单个聊天"),
                        selectedIndex = if (selectedRoomId == null) 0 else 1,
                        onSelect = { idx ->
                            flushPendingSlider(selectedRoomId)
                            if (idx == 0) {
                                selectedRoomId = null
                            } else {
                                if (selectedRoomId == null) {
                                    val firstRoom = store.rooms.firstOrNull()
                                    if (firstRoom != null) {
                                        selectedRoomId = firstRoom.roomId
                                    }
                                }
                                showRoomPicker = true
                            }
                        },
                    )
                    if (selectedRoomId != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                                .clickable { showRoomPicker = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChatAvatar(
                                id = selectedRoomId ?: 0L,
                                name = selectedRoom?.roomName ?: "会话 $selectedRoomId",
                                isGroup = selectedRoom?.isGroup ?: false,
                                size = 32.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedRoom?.roomName ?: "会话 $selectedRoomId",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (hasRoomOverride) {
                                        "已设置独立背景 · 修改即时生效"
                                    } else {
                                        "当前跟随全局 · 修改后自动单独保存"
                                    },
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                            ValueText("切换")
                        }
                    }
                }
            }
        }

        item(key = "wallpaper_preview") {
            SectionGroup(title = "实时预览", hint = previewHint) {
                Box(modifier = Modifier.padding(12.dp)) {
                    ChatPreviewCard(
                        wallpaper = currentWallpaper,
                        fontSizeSp = prefs.chatFontSizeSp,
                    )
                }
            }
        }

        item(key = "wallpaper_presets") {
            SectionGroup(title = "预设与图片") {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    val horizontalSpacing = 10.dp
                    val columns = computeWallpaperPresetColumns(
                        availableWidthDp = maxWidth.value,
                        minTileWidthDp = 82f,
                        horizontalSpacingDp = horizontalSpacing.value,
                        minColumns = 2,
                        maxColumns = ChatWallpaperPresets.all.size,
                    )
                    val presetRows = remember(columns) { ChatWallpaperPresets.all.chunked(columns) }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        presetRows.forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                            ) {
                                rowPresets.forEach { preset ->
                                    val isSelected = isPresetSelected(currentWallpaper, preset)
                                    WallpaperPresetTile(
                                        preset = preset,
                                        dimInDarkMode = prefs.dimChatWallpaperInDarkMode,
                                        selected = isSelected,
                                        onClick = {
                                            commitWallpaper(selectedRoomId, preset.wallpaper)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(columns - rowPresets.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                GroupDivider()
                BasicComponent(
                    title = "从相册选择图片",
                    summary = if (currentWallpaper.type == ChatWallpaperType.IMAGE) {
                        "已选择自定义图片，选择后可缩放裁剪并自动保存"
                    } else {
                        "挑选本地照片并调整缩放与位置"
                    },
                    startAction = { SettingIcon(MiuixIcons.Image) },
                    endActions = { ValueText(if (currentWallpaper.type == ChatWallpaperType.IMAGE) "更换" else "相册") },
                    onClick = { imagePickerLauncher.launch("image/*") },
                )
                if (currentImageExists) {
                    GroupDivider()
                    BasicComponent(
                        title = "调整图片缩放与位置",
                        summary = "双指缩放、拖动构图或旋转当前背景图片",
                        startAction = { SettingIcon(MiuixIcons.Edit) },
                        endActions = { ValueText("编辑") },
                        onClick = {
                            flushPendingSlider(selectedRoomId)
                            val sourceFilePath = currentWallpaper.sourceImagePath
                                ?.takeIf { it.isNotBlank() && File(it).exists() }
                            val fallbackPath = currentWallpaper.imagePath
                                ?.takeIf { it.isNotBlank() && File(it).exists() }
                            if (sourceFilePath != null) {
                                editorSource = WallpaperEditorSource.ExistingFile(
                                    filePath = sourceFilePath,
                                    initialScale = currentWallpaper.imageScale,
                                    initialOffsetX = currentWallpaper.imageOffsetX,
                                    initialOffsetY = currentWallpaper.imageOffsetY,
                                    initialRotation = currentWallpaper.imageRotation,
                                )
                            } else if (fallbackPath != null) {
                                editorSource = WallpaperEditorSource.ExistingFile(
                                    filePath = fallbackPath,
                                    initialScale = 1f,
                                    initialOffsetX = 0f,
                                    initialOffsetY = 0f,
                                    initialRotation = 0,
                                )
                            }
                        },
                    )
                }
            }
        }

        item(key = "wallpaper_tuning") {
            SectionGroup(title = "背景效果调整") {
                if (currentWallpaper.type == ChatWallpaperType.IMAGE) {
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
                                text = "深色遮罩",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ValueText("${(currentWallpaper.dimAlpha * 100f).roundToInt()}%")
                        }
                        Slider(
                            value = currentWallpaper.dimAlpha.coerceIn(
                                MIN_WALLPAPER_DIM_ALPHA,
                                MAX_WALLPAPER_DIM_ALPHA,
                            ),
                            onValueChange = { next ->
                                pendingSliderWallpaper = currentWallpaper.copy(
                                    dimAlpha = next.coerceIn(MIN_WALLPAPER_DIM_ALPHA, MAX_WALLPAPER_DIM_ALPHA),
                                )
                            },
                            onValueChangeFinished = { flushPendingSlider(selectedRoomId) },
                            valueRange = MIN_WALLPAPER_DIM_ALPHA..MAX_WALLPAPER_DIM_ALPHA,
                            colors = themeSliderColors(),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "背景高斯模糊",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ValueText("${currentWallpaper.blurDp.roundToInt()} dp")
                        }
                        Slider(
                            value = currentWallpaper.blurDp.coerceIn(0f, 16f),
                            onValueChange = { next ->
                                pendingSliderWallpaper = currentWallpaper.copy(
                                    blurDp = next.roundToInt().toFloat().coerceIn(0f, 16f),
                                )
                            },
                            onValueChangeFinished = { flushPendingSlider(selectedRoomId) },
                            valueRange = 0f..16f,
                            steps = 15,
                            colors = themeSliderColors(),
                        )
                    }
                    GroupDivider()
                }
                GlassSwitchPreference(
                    title = "深色模式自动压暗",
                    summary = "深色模式下自动压暗聊天背景避免刺眼，浅色模式保持原样",
                    startAction = { SettingIcon(MiuixIcons.Theme) },
                    checked = prefs.dimChatWallpaperInDarkMode,
                    onCheckedChange = store::setDimChatWallpaperInDarkMode,
                )
            }
        }

        val showMoreActions = selectedRoomId != null || prefs.roomChatWallpapers.isNotEmpty()
        if (showMoreActions) {
            item(key = "wallpaper_actions") {
                SectionGroup(title = "更多操作") {
                    if (selectedRoomId != null) {
                        val rid = selectedRoomId!!
                        val roomLabel = selectedRoom?.roomName ?: "该会话"
                        BasicComponent(
                            title = "应用到所有聊天",
                            summary = "将当前背景同步设为全局默认，并清除所有单独设置",
                            startAction = { SettingIcon(MiuixIcons.Image) },
                            onClick = {
                                val target = pendingSliderWallpaper ?: persistedWallpaper
                                pendingSliderWallpaper = null
                                store.setGlobalChatWallpaper(target, clearRoomOverrides = true)
                                Toast.makeText(context, "已应用到所有聊天", Toast.LENGTH_SHORT).show()
                            },
                        )
                        if (hasRoomOverride) {
                            GroupDivider()
                            BasicComponent(
                                title = "恢复跟随全局背景",
                                summary = "移除「$roomLabel」的单独背景设置",
                                startAction = { SettingIcon(MiuixIcons.Refresh) },
                                onClick = {
                                    pendingSliderWallpaper = null
                                    store.setRoomChatWallpaper(rid, null)
                                    Toast.makeText(context, "已恢复跟随全局背景", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    } else if (prefs.roomChatWallpapers.isNotEmpty()) {
                        BasicComponent(
                            title = "覆盖所有单独设置",
                            summary = "将当前全局背景同步到全部 ${prefs.roomChatWallpapers.size} 个已单独设置的会话",
                            startAction = { SettingIcon(MiuixIcons.Refresh) },
                            onClick = {
                                val target = pendingSliderWallpaper ?: persistedWallpaper
                                pendingSliderWallpaper = null
                                store.setGlobalChatWallpaper(target, clearRoomOverrides = true)
                                Toast.makeText(context, "已覆盖全部聊天背景", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }

        if (selectedRoomId == null && prefs.roomChatWallpapers.isNotEmpty()) {
            item(key = "wallpaper_custom_rooms") {
                SectionGroup(title = "已单独设置背景的会话") {
                    val entries = prefs.roomChatWallpapers.entries.toList()
                    entries.forEachIndexed { index, (rid, roomWp) ->
                        if (index > 0) GroupDivider()
                        val roomObj = store.rooms.firstOrNull { it.roomId == rid }
                        val roomName = roomObj?.roomName ?: "会话 $rid"
                        BasicComponent(
                            title = roomName,
                            summary = ChatWallpaperPresets.displayName(roomWp),
                            startAction = {
                                ChatAvatar(
                                    id = rid,
                                    name = roomName,
                                    isGroup = roomObj?.isGroup ?: false,
                                    size = 34.dp,
                                )
                            },
                            endActions = {
                                Text(
                                    text = "重置",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { store.setRoomChatWallpaper(rid, null) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            },
                            onClick = {
                                flushPendingSlider(selectedRoomId)
                                selectedRoomId = rid
                            },
                        )
                    }
                }
            }
        }
    }

    val activeEditorSource = editorSource
    if (activeEditorSource != null) {
        val targetRoomId = selectedRoomId
        val targetDir = store.wallpapersDir ?: File(context.filesDir, "wallpapers")
        val scopeTag = targetRoomId?.toString() ?: "global"
        val isReplacingWithNewImage = activeEditorSource is WallpaperEditorSource.NewUri
        val editorPreviewDimAlpha = if (isReplacingWithNewImage && currentWallpaper.type != ChatWallpaperType.IMAGE) {
            0f
        } else if (currentWallpaper.type == ChatWallpaperType.IMAGE) {
            currentWallpaper.dimAlpha
        } else {
            0f
        }
        ChatWallpaperEditorDialog(
            source = activeEditorSource,
            wallpapersDir = targetDir,
            scopeTag = scopeTag,
            previewDimAlpha = editorPreviewDimAlpha,
            previewDimInDarkMode = prefs.dimChatWallpaperInDarkMode,
            previewFontSizeSp = prefs.chatFontSizeSp,
            onDismiss = { editorSource = null },
            onConfirm = { exported ->
                val nextWallpaper = ChatWallpaper(
                    type = ChatWallpaperType.IMAGE,
                    imagePath = exported.croppedPath,
                    sourceImagePath = exported.sourcePath,
                    dimAlpha = editorPreviewDimAlpha,
                    blurDp = if (currentWallpaper.type == ChatWallpaperType.IMAGE) currentWallpaper.blurDp else 0f,
                    dimInDarkMode = prefs.dimChatWallpaperInDarkMode,
                    imageScale = exported.scale,
                    imageOffsetX = exported.normOffsetX,
                    imageOffsetY = exported.normOffsetY,
                    imageRotation = exported.rotationDegrees,
                )
                commitWallpaper(targetRoomId, nextWallpaper)
                editorSource = null
                val msg = if (targetRoomId != null) {
                    val label = store.rooms.firstOrNull { it.roomId == targetRoomId }?.roomName ?: "该会话"
                    "已保存「$label」的聊天背景"
                } else {
                    "已保存全局聊天背景"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showRoomPicker) {
        CenteredDialog(
            show = true,
            title = "选择会话",
            summary = "为指定好友或群聊单独设置聊天背景",
            onDismissRequest = { showRoomPicker = false },
            footer = {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showRoomPicker = false },
                )
            },
        ) {
            if (store.rooms.isEmpty()) {
                Text(
                    text = "暂无可选会话",
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            } else {
                val roomPickerState = rememberLazyListState()
                LazyColumn(
                    state = roomPickerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 380.dp)
                        .verticalScrollbar(roomPickerState, compact = true),
                ) {
                    items(store.rooms, key = { it.roomId }) { room ->
                        val hasCustom = room.roomId in prefs.roomChatWallpapers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    flushPendingSlider(selectedRoomId)
                                    selectedRoomId = room.roomId
                                    showRoomPicker = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChatAvatar(
                                id = room.roomId,
                                name = room.roomName,
                                isGroup = room.isGroup,
                                size = 34.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = room.roomName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                if (hasCustom) {
                                    Text(
                                        text = "已单独设置",
                                        fontSize = 11.sp,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }
                            if (room.roomId == selectedRoomId) {
                                Icon(
                                    imageVector = MiuixIcons.Ok,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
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
private fun WallpaperPresetTile(
    preset: ChatWallpaperPreset,
    dimInDarkMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.38f)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (selected) 2.2.dp else 0.8.dp,
                    color = ring,
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            ChatWallpaperBackground(
                wallpaper = preset.wallpaper,
                fallbackColor = MiuixTheme.colorScheme.background,
                dimInDarkMode = dimInDarkMode,
                modifier = Modifier.matchParentSize(),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Ok,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Text(
            text = preset.name,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun isPresetSelected(current: ChatWallpaper, preset: ChatWallpaperPreset): Boolean {
    if (current.type != preset.wallpaper.type) return false
    if (current.type == ChatWallpaperType.DEFAULT) return true
    return current.presetId == preset.id
}
