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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperPreset
import im.yunluo7.hikaria.data.ChatWallpaperPresets
import im.yunluo7.hikaria.data.ChatWallpaperStorage
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.ChatWallpaperBackground
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.theme.themeSliderColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatWallpaperScreen(
    store: AppStore,
    insets: WindowInsets,
    initialRoomId: Long? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = store.prefsState

    var selectedRoomId by remember(initialRoomId) { mutableStateOf(initialRoomId) }
    var draft by remember(initialRoomId) {
        mutableStateOf(
            initialRoomId?.let { prefs.effectiveWallpaperFor(it) } ?: prefs.globalChatWallpaper,
        )
    }
    var showRoomPicker by remember { mutableStateOf(false) }

    val selectedRoom = selectedRoomId?.let { rid -> store.rooms.firstOrNull { it.roomId == rid } }
    val hasRoomOverride = selectedRoomId != null && selectedRoomId in prefs.roomChatWallpapers

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tag = selectedRoomId?.toString() ?: "global"
            val savedPath = withContext(Dispatchers.IO) {
                val targetDir = store.wallpapersDir ?: java.io.File(context.filesDir, "wallpapers")
                ChatWallpaperStorage.importFromUri(context, uri, tag, targetDir)
            }
            if (savedPath != null) {
                draft = ChatWallpaper(
                    type = ChatWallpaperType.IMAGE,
                    imagePath = savedPath,
                    dimAlpha = if (draft.type == ChatWallpaperType.IMAGE) draft.dimAlpha else 0.18f,
                    blurDp = if (draft.type == ChatWallpaperType.IMAGE) draft.blurDp else 0f,
                )
            } else {
                Toast.makeText(context, "读取图片失败，请重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    SettingsSubPageScaffold(
        title = "聊天背景",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "wallpaper_scope") {
            SectionGroup(title = "生效范围") {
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
                            if (idx == 0) {
                                selectedRoomId = null
                                draft = prefs.globalChatWallpaper
                            } else {
                                if (selectedRoomId == null) {
                                    val firstRoom = store.rooms.firstOrNull()
                                    if (firstRoom != null) {
                                        selectedRoomId = firstRoom.roomId
                                        draft = prefs.effectiveWallpaperFor(firstRoom.roomId)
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
                                name = selectedRoom?.roomName ?: "会话 ${selectedRoomId}",
                                isGroup = selectedRoom?.isGroup ?: false,
                                size = 32.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedRoom?.roomName ?: "会话 ${selectedRoomId}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (hasRoomOverride) "当前已设置独立背景" else "当前跟随全局背景",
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
            SectionGroup(title = "实时预览") {
                Box(modifier = Modifier.padding(12.dp)) {
                    ChatPreviewCard(
                        wallpaper = draft,
                        fontSizeSp = prefs.chatFontSizeSp,
                    )
                }
            }
        }

        item(key = "wallpaper_presets") {
            SectionGroup(title = "预设与图片") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        maxItemsInEachRow = 3,
                    ) {
                        ChatWallpaperPresets.all.forEach { preset ->
                            val isSelected = isPresetSelected(draft, preset)
                            WallpaperPresetTile(
                                preset = preset,
                                selected = isSelected,
                                onClick = { draft = preset.wallpaper },
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
                GroupDivider()
                BasicComponent(
                    title = "从相册选择图片",
                    summary = if (draft.type == ChatWallpaperType.IMAGE) "已选择自定义图片，点击可更换" else "挑选本地照片作为聊天壁纸",
                    startAction = { SettingIcon(MiuixIcons.Image) },
                    endActions = { ValueText("相册") },
                    onClick = { imagePickerLauncher.launch("image/*") },
                )
            }
        }

        if (draft.type == ChatWallpaperType.IMAGE) {
            item(key = "wallpaper_image_tuning") {
                SectionGroup(title = "图片效果调整") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "暗角遮罩深度",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ValueText("${(draft.dimAlpha * 100f).roundToInt()}%")
                        }
                        Slider(
                            value = draft.dimAlpha,
                            onValueChange = { draft = draft.copy(dimAlpha = it.coerceIn(0f, 0.6f)) },
                            valueRange = 0f..0.6f,
                            colors = themeSliderColors(),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "背景高斯模糊",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ValueText("${draft.blurDp.roundToInt()} dp")
                        }
                        Slider(
                            value = draft.blurDp,
                            onValueChange = { draft = draft.copy(blurDp = it.roundToInt().toFloat().coerceIn(0f, 16f)) },
                            valueRange = 0f..16f,
                            steps = 15,
                            colors = themeSliderColors(),
                        )
                    }
                }
            }
        }

        item(key = "wallpaper_apply") {
            SectionGroup(title = "应用设置") {
                if (selectedRoomId != null) {
                    val rid = selectedRoomId!!
                    val roomLabel = selectedRoom?.roomName ?: "该会话"
                    BasicComponent(
                        title = "应用到此聊天",
                        summary = "仅将当前背景应用到「$roomLabel」",
                        startAction = { SettingIcon(MiuixIcons.Ok, tint = MiuixTheme.colorScheme.primary) },
                        onClick = {
                            store.setRoomChatWallpaper(rid, draft)
                            Toast.makeText(context, "已为「$roomLabel」设置聊天背景", Toast.LENGTH_SHORT).show()
                        },
                    )
                    GroupDivider()
                    BasicComponent(
                        title = "应用到所有聊天",
                        summary = "设为全局默认背景，并清除所有会话的单独设置",
                        startAction = { SettingIcon(MiuixIcons.Image) },
                        onClick = {
                            store.setGlobalChatWallpaper(draft, clearRoomOverrides = true)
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
                                store.setRoomChatWallpaper(rid, null)
                                draft = store.prefsState.globalChatWallpaper
                                Toast.makeText(context, "已恢复跟随全局背景", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                } else {
                    BasicComponent(
                        title = "应用到所有聊天",
                        summary = if (prefs.roomChatWallpapers.isNotEmpty()) {
                            "更新全局默认背景（已单独设置的 ${prefs.roomChatWallpapers.size} 个会话保持独立）"
                        } else {
                            "将当前背景设置为全局默认背景"
                        },
                        startAction = { SettingIcon(MiuixIcons.Ok, tint = MiuixTheme.colorScheme.primary) },
                        onClick = {
                            store.setGlobalChatWallpaper(draft, clearRoomOverrides = false)
                            Toast.makeText(context, "已更新全局聊天背景", Toast.LENGTH_SHORT).show()
                        },
                    )
                    if (prefs.roomChatWallpapers.isNotEmpty()) {
                        GroupDivider()
                        BasicComponent(
                            title = "应用并覆盖所有单独设置",
                            summary = "设为全局背景并重置全部 ${prefs.roomChatWallpapers.size} 个已单独设置的会话",
                            startAction = { SettingIcon(MiuixIcons.Refresh) },
                            onClick = {
                                store.setGlobalChatWallpaper(draft, clearRoomOverrides = true)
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
                                selectedRoomId = rid
                                draft = roomWp
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRoomPicker) {
        CenteredDialog(
            show = true,
            title = "选择会话",
            summary = "为指定好友或群聊单独设置聊天背景",
            onDismissRequest = { showRoomPicker = false },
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
                        .heightIn(max = 360.dp)
                        .verticalScrollbar(roomPickerState, compact = true),
                ) {
                    items(store.rooms, key = { it.roomId }) { room ->
                        val hasCustom = room.roomId in prefs.roomChatWallpapers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedRoomId = room.roomId
                                    draft = prefs.effectiveWallpaperFor(room.roomId)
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
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showRoomPicker = false },
                )
            }
        }
    }
}

@Composable
private fun WallpaperPresetTile(
    preset: ChatWallpaperPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)
    Column(
        modifier = modifier
            .width(92.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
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
