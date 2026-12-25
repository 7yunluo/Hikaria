// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AndroidFontManager
import im.yunluo7.hikaria.data.AppFontFaceSpec
import im.yunluo7.hikaria.data.AppFontSelection
import im.yunluo7.hikaria.data.AppFontSource
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.DeviceFontFamily
import im.yunluo7.hikaria.data.FontImportResult
import im.yunluo7.hikaria.data.GenericFontOption
import im.yunluo7.hikaria.data.ImportedFontEntry
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.GroupedListRowContainer
import im.yunluo7.hikaria.ui.components.SectionGroup
import im.yunluo7.hikaria.ui.components.SettingIcon
import im.yunluo7.hikaria.ui.components.ValueText
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

private enum class FontFilterCategory(val label: String) {
    ALL("全部"),
    IMPORTED("已导入"),
    CJK("含中文"),
    LATIN("拉丁/英文"),
    GENERIC("系统通用"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontSettingsScreen(
    store: AppStore,
    insets: WindowInsets,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = store.prefsState
    val currentFont = prefs.appFont
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(FontFilterCategory.ALL) }
    var importedFonts by remember { mutableStateOf<List<ImportedFontEntry>>(emptyList()) }
    var deviceFonts by remember { mutableStateOf<List<DeviceFontFamily>>(emptyList()) }
    var isLoadingDeviceFonts by remember { mutableStateOf(true) }
    var isImporting by remember { mutableStateOf(false) }
    var deletingImported by remember { mutableStateOf<ImportedFontEntry?>(null) }

    LaunchedEffect(Unit) {
        importedFonts = withContext(Dispatchers.IO) {
            AndroidFontManager.loadImportedFonts(context)
        }
        isLoadingDeviceFonts = true
        deviceFonts = AndroidFontManager.loadDeviceFontFamilies(forceRefresh = false)
        isLoadingDeviceFonts = false
    }

    val fontFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        coroutineScope.launch {
            val result = AndroidFontManager.importFontFromUri(context, uri)
            isImporting = false
            when (result) {
                is FontImportResult.Success -> {
                    importedFonts = withContext(Dispatchers.IO) {
                        AndroidFontManager.loadImportedFonts(context)
                    }
                    store.setAppFont(result.selection)
                    val msg = if (result.alreadyExisted) {
                        "该字体已导入，已切换为：${result.entry.displayName}"
                    } else {
                        "已导入并应用字体：${result.entry.displayName}"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                is FontImportResult.Failure -> {
                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)

    val filteredImported = remember(importedFonts, selectedFilter, normalizedQuery) {
        if (selectedFilter == FontFilterCategory.GENERIC) {
            emptyList()
        } else {
            importedFonts.filter { entry ->
                val matchesCat = when (selectedFilter) {
                    FontFilterCategory.ALL, FontFilterCategory.IMPORTED -> true
                    FontFilterCategory.CJK -> entry.supportsCjk
                    FontFilterCategory.LATIN -> !entry.supportsCjk && entry.supportsLatin
                    FontFilterCategory.GENERIC -> false
                }
                matchesCat && entry.matchesQuery(normalizedQuery)
            }
        }
    }

    val showSystemDefaultRow = remember(selectedFilter, normalizedQuery) {
        val inCat = selectedFilter == FontFilterCategory.ALL || selectedFilter == FontFilterCategory.GENERIC
        inCat && (
            normalizedQuery.isEmpty() ||
                "系统默认".contains(normalizedQuery) ||
                "default".contains(normalizedQuery)
            )
    }

    val filteredGenerics = remember(selectedFilter, normalizedQuery) {
        if (selectedFilter != FontFilterCategory.ALL && selectedFilter != FontFilterCategory.GENERIC) {
            emptyList()
        } else {
            GenericFontOption.entries.filter { option ->
                normalizedQuery.isEmpty() ||
                    option.label.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                    option.id.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                    option.subtitle.lowercase(Locale.ROOT).contains(normalizedQuery)
            }
        }
    }

    val filteredDeviceFonts = remember(deviceFonts, selectedFilter, normalizedQuery) {
        if (selectedFilter == FontFilterCategory.IMPORTED || selectedFilter == FontFilterCategory.GENERIC) {
            emptyList()
        } else {
            deviceFonts.filter { font ->
                val matchesCat = when (selectedFilter) {
                    FontFilterCategory.ALL -> true
                    FontFilterCategory.CJK -> font.supportsCjk
                    FontFilterCategory.LATIN -> !font.supportsCjk && font.supportsLatin
                    FontFilterCategory.IMPORTED, FontFilterCategory.GENERIC -> false
                }
                matchesCat && font.matchesQuery(normalizedQuery)
            }
        }
    }

    val currentSourceLabel = when (currentFont.source) {
        AppFontSource.SYSTEM_DEFAULT -> "跟随系统"
        AppFontSource.GENERIC -> "系统通用"
        AppFontSource.SYSTEM_FONT -> "手机字体"
        AppFontSource.IMPORTED_FILE -> "本地导入"
    }

    SettingsSubPageScaffold(
        title = "应用字体",
        insets = insets,
        onBack = onBack,
    ) {
        item(key = "font_preview") {
            SectionGroup(title = "效果预览", hint = "选择后实时生效") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = currentFont.effectiveDisplayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                FontBadgePill(
                                    text = currentSourceLabel,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "常规 Aa",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Text(
                                    text = "中等 Aa",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Text(
                                    text = "粗体 Aa",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                                Text(
                                    text = "0123456789",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                                )
                            }
                        }
                        if (!currentFont.isSystemDefault) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .clickable { store.setAppFont(AppFontSelection.DEFAULT) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "恢复默认",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    ChatPreviewCard(
                        wallpaper = prefs.globalChatWallpaper,
                        fontSizeSp = prefs.chatFontSizeSp,
                        showMessageSeconds = prefs.showMessageSeconds,
                        textOptions = prefs.chatTextDisplayOptions,
                        animatedEmojiEnabled = prefs.animatedEmojiEnabled,
                    )
                }
            }
        }

        item(key = "font_import_action") {
            SectionGroup(title = "本地字体文件") {
                BasicComponent(
                    title = "从字体文件导入",
                    summary = if (isImporting) {
                        "正在解析并校验字体文件…"
                    } else {
                        "支持 .ttf / .otf / .ttc，自动识别中文字体名与多字重"
                    },
                    startAction = { SettingIcon(MiuixIcons.Folder) },
                    endActions = {
                        if (isImporting) {
                            MediaLoadingSpinner(
                                size = 18.dp,
                                strokeWidth = 2.dp,
                                showBackdrop = false,
                                ringColor = MiuixTheme.colorScheme.primary,
                            )
                        } else {
                            ValueText("选择文件")
                        }
                    },
                    enabled = !isImporting,
                    onClick = {
                        runCatching {
                            fontFilePicker.launch(arrayOf("*/*"))
                        }.onFailure {
                            Toast.makeText(context, "无法打开系统文件选择器", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }

        item(key = "font_search_and_filters") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FontSearchInput(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = if (deviceFonts.isNotEmpty()) {
                        "搜索字体名称（共 ${importedFonts.size + deviceFonts.size + GenericFontOption.entries.size + 1} 款）"
                    } else {
                        "搜索字体名称"
                    },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FontFilterCategory.entries.forEach { category ->
                        val isSelected = selectedFilter == category
                        val label = when (category) {
                            FontFilterCategory.IMPORTED -> if (importedFonts.isNotEmpty()) {
                                "${category.label} (${importedFonts.size})"
                            } else {
                                category.label
                            }
                            else -> category.label
                        }
                        FontFilterChip(
                            label = label,
                            selected = isSelected,
                            onClick = { selectedFilter = category },
                        )
                    }
                }
            }
        }

        if (filteredImported.isNotEmpty()) {
            item(key = "header_imported_fonts") {
                SmallTitle(text = "已导入字体 (${filteredImported.size})")
            }
            itemsIndexed(
                items = filteredImported,
                key = { _, entry -> "imported_${entry.id}" },
            ) { index, entry ->
                val file = remember(entry.fileName) {
                    AndroidFontManager.importedFontFile(context, entry)
                }
                val resolvedFaces = remember(entry, file.absolutePath) {
                    if (entry.faces.isNotEmpty()) {
                        entry.faces.map { it.copy(filePath = file.absolutePath) }
                    } else {
                        listOf(AppFontFaceSpec(filePath = file.absolutePath))
                    }
                }
                val isSelected = currentFont.source == AppFontSource.IMPORTED_FILE && currentFont.value == entry.id
                val previewKey = "preview_imported_${entry.id}"
                val previewFamily by produceState<FontFamily?>(
                    initialValue = AndroidFontManager.getCachedPreviewFontFamily(previewKey),
                    key1 = previewKey,
                    key2 = resolvedFaces,
                ) {
                    if (value == null) {
                        value = AndroidFontManager.loadPreviewFontFamily(previewKey, resolvedFaces)
                    }
                }
                val tags = remember(entry) {
                    buildList {
                        if (entry.supportsCjk) add("含中文") else if (entry.supportsLatin) add("拉丁")
                        if (entry.isVariable) add("可变字体") else if (entry.faces.size > 1) add("${entry.faces.size} 字重")
                        if (entry.fileSizeBytes > 0L) add(formatStorageSize(entry.fileSizeBytes))
                    }
                }
                GroupedListRowContainer(
                    isFirst = index == 0,
                    isLast = index == filteredImported.lastIndex,
                ) {
                    FontOptionRow(
                        title = entry.displayName,
                        secondaryName = entry.originalFileName.takeUnless {
                            it.substringBeforeLast('.').equals(entry.displayName, ignoreCase = true)
                        },
                        previewText = if (entry.supportsCjk) {
                            "琉光 Hikaria · 轻舟已过万重山 2026"
                        } else {
                            "Hikaria 2026 · The quick brown fox（中文跟随系统）"
                        },
                        previewFontFamily = previewFamily,
                        tags = tags,
                        selected = isSelected,
                        onClick = {
                            store.setAppFont(entry.toSelection(file.absolutePath))
                        },
                        onDelete = { deletingImported = entry },
                    )
                }
            }
        } else if (selectedFilter == FontFilterCategory.IMPORTED) {
            item(key = "empty_imported_fonts") {
                SectionGroup(title = "已导入字体") {
                    Text(
                        text = if (normalizedQuery.isNotEmpty()) {
                            "没有匹配「$searchQuery」的已导入字体"
                        } else {
                            "暂未导入字体文件，点击上方「从字体文件导入」添加 .ttf / .otf / .ttc 字体"
                        },
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }

        if (showSystemDefaultRow || filteredGenerics.isNotEmpty()) {
            val genericRowCount = (if (showSystemDefaultRow) 1 else 0) + filteredGenerics.size
            item(key = "header_builtin_fonts") {
                SmallTitle(text = "系统默认与通用字体")
            }
            if (showSystemDefaultRow) {
                item(key = "builtin_system_default") {
                    GroupedListRowContainer(
                        isFirst = true,
                        isLast = genericRowCount == 1,
                    ) {
                        FontOptionRow(
                            title = "系统默认",
                            secondaryName = "跟随手机系统当前字体设置",
                            previewText = "琉光 Hikaria · 轻舟已过万重山 2026",
                            previewFontFamily = FontFamily.Default,
                            tags = listOf("默认"),
                            selected = currentFont.isSystemDefault,
                            onClick = { store.setAppFont(AppFontSelection.DEFAULT) },
                        )
                    }
                }
            }
            itemsIndexed(
                items = filteredGenerics,
                key = { _, opt -> "generic_${opt.id}" },
            ) { idx, option ->
                val overallIdx = idx + if (showSystemDefaultRow) 1 else 0
                val isSelected = currentFont.source == AppFontSource.GENERIC &&
                    currentFont.value.equals(option.id, ignoreCase = true)
                val previewFamily = remember(option) {
                    when (option) {
                        GenericFontOption.SANS_SERIF -> FontFamily.SansSerif
                        GenericFontOption.SERIF -> FontFamily.Serif
                        GenericFontOption.MONOSPACE -> FontFamily.Monospace
                        GenericFontOption.CURSIVE -> FontFamily.Cursive
                    }
                }
                GroupedListRowContainer(
                    isFirst = overallIdx == 0,
                    isLast = overallIdx == genericRowCount - 1,
                ) {
                    FontOptionRow(
                        title = option.label,
                        secondaryName = option.subtitle,
                        previewText = "琉光 Hikaria · 轻舟已过万重山 2026",
                        previewFontFamily = previewFamily,
                        tags = emptyList(),
                        selected = isSelected,
                        onClick = { store.setAppFont(AppFontSelection.generic(option)) },
                    )
                }
            }
        }

        if (selectedFilter != FontFilterCategory.IMPORTED && selectedFilter != FontFilterCategory.GENERIC) {
            item(key = "header_device_fonts") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isLoadingDeviceFonts) {
                            "手机里的字体"
                        } else {
                            "手机里的字体 (${filteredDeviceFonts.size})"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (!isLoadingDeviceFonts) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    isLoadingDeviceFonts = true
                                    coroutineScope.launch {
                                        deviceFonts = AndroidFontManager.loadDeviceFontFamilies(forceRefresh = true)
                                        isLoadingDeviceFonts = false
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Refresh,
                                contentDescription = "重新扫描系统字体",
                                tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "重新扫描",
                                fontSize = 11.5.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }
            }

            if (isLoadingDeviceFonts) {
                item(key = "device_fonts_loading") {
                    GroupedListRowContainer(isFirst = true, isLast = true) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MediaLoadingSpinner(
                                size = 18.dp,
                                strokeWidth = 2.dp,
                                showBackdrop = false,
                                ringColor = MiuixTheme.colorScheme.primary,
                            )
                            Text(
                                text = "正在扫描手机系统字体…",
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                            )
                        }
                    }
                }
            } else if (filteredDeviceFonts.isEmpty()) {
                item(key = "device_fonts_empty") {
                    GroupedListRowContainer(isFirst = true, isLast = true) {
                        Text(
                            text = if (normalizedQuery.isNotEmpty()) {
                                "未找到匹配「$searchQuery」的系统字体"
                            } else {
                                "当前分类下未扫描到可用的系统字体，可切换分类或从本地导入字体文件"
                            },
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredDeviceFonts,
                    key = { _, font -> "device_${font.canonicalName}" },
                ) { index, font ->
                    val isSelected = currentFont.source == AppFontSource.SYSTEM_FONT &&
                        currentFont.value.equals(font.canonicalName, ignoreCase = true)
                    val previewKey = "preview_device_${font.canonicalName}"
                    val previewFamily by produceState<FontFamily?>(
                        initialValue = AndroidFontManager.getCachedPreviewFontFamily(previewKey),
                        key1 = previewKey,
                        key2 = font.faces,
                    ) {
                        if (value == null) {
                            value = AndroidFontManager.loadPreviewFontFamily(previewKey, font.faces)
                        }
                    }
                    val tags = remember(font) {
                        buildList {
                            if (font.supportsCjk) add("含中文") else if (font.supportsLatin) add("拉丁")
                            if (font.isVariable) add("可变字体") else if (font.faces.size > 1) add("${font.faces.size} 字重")
                        }
                    }
                    GroupedListRowContainer(
                        isFirst = index == 0,
                        isLast = index == filteredDeviceFonts.lastIndex,
                    ) {
                        FontOptionRow(
                            title = font.displayName,
                            secondaryName = font.canonicalName.takeUnless {
                                it.equals(font.displayName, ignoreCase = true)
                            },
                            previewText = if (font.supportsCjk) {
                                "琉光 Hikaria · 轻舟已过万重山 2026"
                            } else {
                                "Hikaria 2026 · The quick brown fox（中文跟随系统）"
                            },
                            previewFontFamily = previewFamily,
                            tags = tags,
                            selected = isSelected,
                            onClick = { store.setAppFont(font.toSelection()) },
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = deletingImported
    if (deleteTarget != null) {
        CenteredDialog(
            show = true,
            title = "删除已导入字体",
            summary = "确定删除「${deleteTarget.displayName}」吗？删除后将释放 ${formatStorageSize(deleteTarget.fileSizeBytes)} 本地存储空间。",
            onDismissRequest = { deletingImported = null },
            footer = {
                TextButton(text = "取消", onClick = { deletingImported = null })
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColors(textColor = Color(0xFFE53935)),
                    onClick = {
                        val targetId = deleteTarget.id
                        val wasActive = currentFont.source == AppFontSource.IMPORTED_FILE &&
                            currentFont.value == targetId
                        deletingImported = null
                        coroutineScope.launch {
                            importedFonts = AndroidFontManager.deleteImportedFont(context, targetId)
                            if (wasActive) {
                                store.setAppFont(AppFontSelection.DEFAULT)
                                Toast.makeText(context, "已删除字体并恢复系统默认", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "已删除字体", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            },
        )
    }
}

@Composable
private fun FontSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
) {
    val body1 = MiuixTheme.textStyles.body1
    val onSurface = MiuixTheme.colorScheme.onSurface
    val textStyle = remember(body1, onSurface) {
        body1.copy(fontSize = 14.sp, color = onSurface)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.75.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = MiuixIcons.Search,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.size(16.dp),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHighest)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "清除搜索",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun FontFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val primary = MiuixTheme.colorScheme.primary
    val bgColor = if (selected) primary.copy(alpha = 0.14f) else MiuixTheme.colorScheme.surfaceContainer
    val borderColor = if (selected) primary.copy(alpha = 0.45f) else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.6f)
    val textColor = if (selected) primary else MiuixTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontOptionRow(
    title: String,
    secondaryName: String?,
    previewText: String,
    previewFontFamily: FontFamily?,
    tags: List<String>,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val primary = MiuixTheme.colorScheme.primary
    val effectivePreviewFamily = previewFontFamily ?: FontFamily.Default
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = effectivePreviewFamily,
                    color = if (selected) primary else MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!secondaryName.isNullOrBlank()) {
                    Text(
                        text = secondaryName,
                        fontSize = 11.5.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = previewText,
                fontSize = 13.sp,
                fontFamily = effectivePreviewFamily,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tags.forEach { tag ->
                        FontBadgePill(
                            text = tag,
                            color = if (tag == "含中文") primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            backgroundColor = if (tag == "含中文") {
                                primary.copy(alpha = 0.11f)
                            } else {
                                MiuixTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                        )
                    }
                }
            }
        }

        if (onDelete != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Delete,
                    contentDescription = "删除字体 $title",
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (selected) {
            Icon(
                imageVector = MiuixIcons.Ok,
                contentDescription = "当前选中",
                tint = primary,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FontBadgePill(
    text: String,
    color: Color,
    backgroundColor: Color = color.copy(alpha = 0.12f),
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(backgroundColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}
