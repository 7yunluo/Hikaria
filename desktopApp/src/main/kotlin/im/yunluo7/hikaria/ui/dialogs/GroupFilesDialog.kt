// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.GroupFileUploadStatus
import im.yunluo7.hikaria.data.GroupFileUploadTask
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GfsClient
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopHorizontalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.MoveFile
import top.yukonga.miuix.kmp.icon.extended.Rename
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.ZoneId
import kotlin.math.abs

@Composable
fun GroupFilesDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val scope = rememberCoroutineScope()
    val groupId = abs(roomId)

    val clientHolder = remember(groupId) { arrayOfNulls<GfsClient>(1) }
    var disposed by remember(groupId) { mutableStateOf(false) }
    var gfsClient by remember(groupId) { mutableStateOf<GfsClient?>(null) }

    DisposableEffect(groupId) {
        onDispose {
            disposed = true
            clientHolder[0]?.disconnect()
            clientHolder[0] = null
        }
    }

    var dirStack by remember(groupId) { mutableStateOf(listOf("/" to "根目录")) }
    val currentFid = dirStack.last().first
    var entries by remember(groupId) { mutableStateOf<List<GfsEntry>>(emptyList()) }
    var rootFolders by remember(groupId) { mutableStateOf<List<GfsEntry>>(emptyList()) }
    var isLoading by remember(groupId) { mutableStateOf(true) }
    var errorText by remember(groupId) { mutableStateOf<String?>(null) }
    val groupUploadTasks = remember(store.groupFileUploadTasks, groupId) {
        store.groupFileUploadTasks.filter { it.groupId == groupId }.asReversed()
    }
    val activeUploadCount = remember(groupUploadTasks) { groupUploadTasks.count { it.isActive } }
    val finishedUploadCount = remember(groupUploadTasks) { groupUploadTasks.count { it.isFinished } }
    var downloadProgress by remember(groupId) { mutableStateOf<Map<String, Float>>(emptyMap()) }

    var showMkdirDialog by remember(groupId) { mutableStateOf(false) }
    var mkdirName by remember(groupId) { mutableStateOf("") }
    var renamingEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var renameInput by remember(groupId) { mutableStateOf("") }
    var movingEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var loadSeq by remember(groupId) { mutableIntStateOf(0) }

    suspend fun loadDir(client: GfsClient, fid: String) {
        val seq = ++loadSeq
        isLoading = true
        errorText = null
        val res = client.ls(fid)
        if (disposed || seq != loadSeq) return
        isLoading = false
        res.onSuccess { list ->
            entries = list
            if (fid == "/") rootFolders = list.filter { it.isDir }
        }.onFailure { err ->
            errorText = err.message ?: "读取群文件列表失败"
        }
    }

    LaunchedEffect(groupId) {
        isLoading = true
        errorText = null
        store.openGfsClient(groupId).onSuccess { client ->
            if (disposed) {
                client.disconnect()
                return@onSuccess
            }
            clientHolder[0] = client
            gfsClient = client
            loadDir(client, "/")
        }.onFailure { err ->
            isLoading = false
            errorText = err.message ?: "连接群文件服务失败"
        }
    }

    LaunchedEffect(groupId, currentFid) {
        store.groupFileUploadCompleted.collect { (doneGroupId, donePid) ->
            if (!disposed && doneGroupId == groupId && donePid == currentFid) {
                gfsClient?.let { c -> loadDir(c, currentFid) }
            }
        }
    }

    fun downloadAndOpen(entry: GfsEntry) {
        val cacheMgr = store.mediaCache
        if (cacheMgr == null) {
            store.emitLocalToast("缓存管理器不可用")
            return
        }
        val cacheKey = "gfs_${roomId}_${entry.fid}"
        scope.launch {
            val cached = withContext(mediaFileIoDispatcher) {
                cacheMgr.getCachedFile(cacheKey, touchAccess = true)?.takeIf { it.exists() }
            }
            if (cached != null) {
                withContext(mediaFileIoDispatcher) { DesktopPlatform.openFileWithSystem(cached) }
                return@launch
            }
            val client = gfsClient ?: return@launch
            if (!client.isConnected) {
                store.emitLocalToast("群文件连接未就绪")
                return@launch
            }
            if (downloadProgress.containsKey(entry.fid)) return@launch
            downloadProgress = downloadProgress + (entry.fid to 0f)
            client.download(entry.fid).onSuccess { (_, url) ->
                store.downloadGfsFile(
                    roomId = roomId,
                    entry = entry,
                    downloadUrl = url,
                    onProgress = { p ->
                        if (!disposed && downloadProgress.containsKey(entry.fid)) {
                            downloadProgress = downloadProgress + (entry.fid to p.coerceIn(0f, 1f))
                        }
                    },
                    onComplete = { res ->
                        if (disposed) return@downloadGfsFile
                        downloadProgress = downloadProgress - entry.fid
                        res.onSuccess { f -> DesktopPlatform.openFileWithSystem(f) }
                            .onFailure { store.emitLocalToast(it.message ?: "下载失败") }
                    },
                )
            }.onFailure { err ->
                downloadProgress = downloadProgress - entry.fid
                store.emitLocalToast(err.message ?: "获取下载链接失败")
            }
        }
    }

    DesktopModalDialog(
        title = "群文件 · $groupName",
        subtitle = "点击文件夹进入目录，右键可管理；上传支持多选并在后台继续",
        onDismiss = {
            if (dirStack.size > 1) {
                val next = dirStack.dropLast(1)
                dirStack = next
                gfsClient?.let { c -> scope.launch { loadDir(c, next.last().first) } }
            } else {
                onDismiss()
            }
        },
        width = 640.dp,
        maxHeight = 680.dp,
        headerActions = {
            TextButton(
                text = "刷新",
                enabled = gfsClient != null,
                onClick = { gfsClient?.let { c -> scope.launch { loadDir(c, currentFid) } } },
            )
            TextButton(
                text = "新建文件夹",
                enabled = gfsClient != null && currentFid == "/",
                onClick = {
                    mkdirName = ""
                    showMkdirDialog = true
                },
            )
            TextButton(
                text = if (activeUploadCount > 0) "上传文件 ($activeUploadCount)" else "上传文件",
                enabled = store.isBridgeConnected,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    scope.launch {
                        val targetPid = currentFid
                        val picked = withContext(mediaFileIoDispatcher) {
                            DesktopPlatform.pickOpenFiles("选择要上传的群文件", multiSelection = true)
                        }
                        if (picked.isNotEmpty()) {
                            store.enqueueGroupFileUploads(groupId, targetPid, picked)
                        }
                    }
                },
            )
        },
    ) {
        // 面包屑导航
        val breadcrumbScrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(breadcrumbScrollState)
                    .padding(bottom = if (breadcrumbScrollState.maxValue > 0) 6.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                dirStack.forEachIndexed { idx, (fid, label) ->
                    if (idx > 0) {
                        Text("/", fontSize = 12.sp, color = liuli.onGlassSecondary)
                    }
                    val isCurrent = idx == dirStack.lastIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isCurrent) liuli.brand.copy(alpha = 0.18f) else liuli.hoverOverlay)
                            .clickable(enabled = !isCurrent && gfsClient != null) {
                                val next = dirStack.take(idx + 1)
                                dirStack = next
                                gfsClient?.let { c -> scope.launch { loadDir(c, fid) } }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) liuli.brand else liuli.onGlass,
                        )
                    }
                }
            }
            DesktopHorizontalScrollbarOverlay(scrollState = breadcrumbScrollState, compact = true)
        }

        if (groupUploadTasks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(liuli.surfaceCardSubtle)
                    .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (activeUploadCount > 0) {
                            "后台上传（进行中 $activeUploadCount，关闭窗口后继续）"
                        } else {
                            "上传任务"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.onGlassSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (finishedUploadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "清理已完成",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = liuli.brand,
                            modifier = Modifier.clickable { store.clearFinishedGroupFileUploads(groupId) },
                        )
                    }
                }
                val taskScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .verticalScroll(taskScrollState),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    groupUploadTasks.forEach { task ->
                        DesktopGfsUploadTaskRow(
                            task = task,
                            onCancel = { store.cancelGroupFileUpload(task.taskId) },
                            onRetry = { store.retryGroupFileUpload(task.taskId) },
                            onRemove = { store.removeGroupFileUploadTask(task.taskId) },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    Text("正在读取群文件…", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            errorText != null -> {
                Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    Text(errorText.orEmpty(), fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            entries.isEmpty() -> {
                Box(modifier = Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    Text("该目录下暂无文件", fontSize = 13.sp, color = liuli.onGlassSecondary)
                }
            }
            else -> {
                val filesListState = rememberLazyListState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (groupUploadTasks.isNotEmpty()) 330.dp else 460.dp),
                ) {
                    LazyColumn(
                        state = filesListState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                    items(
                        items = entries,
                        key = { it.fid },
                        contentType = { if (it.isDir) "gfs_dir" else "gfs_file" },
                    ) { entry ->
                        val dlProg = downloadProgress[entry.fid]
                        val dateText = remember(entry.modifyTime, entry.createTime) {
                            formatGfsEntryDateText(entry)
                        }
                        val sub = buildList {
                            if (entry.isDir) {
                                add("${entry.fileCount} 项")
                            } else {
                                add(formatStorageSize(entry.size))
                            }
                            if (entry.userName.isNotBlank()) add(entry.userName)
                            if (dateText.isNotBlank()) add(dateText)
                            if (dlProg != null) add("下载 ${(dlProg * 100).toInt()}%")
                        }.joinToString(" · ")

                        ContextMenuArea(
                            items = {
                                buildList {
                                    if (!entry.isDir) {
                                        add(
                                            LiuliContextMenuItem("下载并用默认程序打开", icon = MiuixIcons.Download) {
                                                downloadAndOpen(entry)
                                            },
                                        )
                                        val cached = store.mediaCache?.getCachedFile("gfs_${roomId}_${entry.fid}", touchAccess = false)
                                        if (cached != null && cached.exists()) {
                                            add(
                                                LiuliContextMenuItem("在文件管理器中显示", icon = MiuixIcons.Folder) {
                                                    DesktopPlatform.openDirectoryInFileManager(cached)
                                                },
                                            )
                                        }
                                    } else {
                                        add(
                                            LiuliContextMenuItem("进入文件夹", icon = MiuixIcons.Folder) {
                                                dirStack = dirStack + (entry.fid to entry.name)
                                                gfsClient?.let { c -> scope.launch { loadDir(c, entry.fid) } }
                                            },
                                        )
                                    }
                                    add(
                                        LiuliContextMenuItem("重命名", icon = MiuixIcons.Rename) {
                                            renamingEntry = entry
                                            renameInput = entry.name
                                        },
                                    )
                                    if (!entry.isDir) {
                                        add(
                                            LiuliContextMenuItem("移动到目录…", icon = MiuixIcons.MoveFile) {
                                                movingEntry = entry
                                            },
                                        )
                                    }
                                    add(
                                        LiuliContextMenuItem(
                                            label = "删除",
                                            icon = MiuixIcons.Delete,
                                            isDanger = true,
                                            dividerBefore = true,
                                        ) {
                                            val c = gfsClient ?: return@LiuliContextMenuItem
                                            scope.launch {
                                                c.remove(entry.fid)
                                                    .onSuccess {
                                                        store.emitLocalToast("已删除 ${entry.name}")
                                                        loadDir(c, currentFid)
                                                    }
                                                    .onFailure { store.emitLocalToast(it.message ?: "删除失败") }
                                            }
                                        },
                                    )
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liuli.surfaceCardSubtle)
                                    .clickable {
                                        if (entry.isDir) {
                                            dirStack = dirStack + (entry.fid to entry.name)
                                            gfsClient?.let { c -> scope.launch { loadDir(c, entry.fid) } }
                                        } else {
                                            downloadAndOpen(entry)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (entry.isDir) MiuixIcons.Folder else MiuixIcons.File,
                                    contentDescription = null,
                                    tint = if (entry.isDir) liuli.brand else liuli.onGlassSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = liuli.onGlass,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            fontSize = 11.sp,
                                            color = liuli.onGlassSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                DesktopVerticalScrollbarOverlay(listState = filesListState)
            }
        }
        }
    }

    if (showMkdirDialog) {
        DesktopModalDialog(
            title = "新建群文件夹",
            onDismiss = { showMkdirDialog = false },
            width = 360.dp,
            footer = {
                TextButton(text = "取消", onClick = { showMkdirDialog = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "创建",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val clean = mkdirName.trim()
                        val c = gfsClient
                        if (clean.isNotEmpty() && c != null) {
                            scope.launch {
                                c.mkdir(clean)
                                    .onSuccess {
                                        showMkdirDialog = false
                                        loadDir(c, currentFid)
                                    }
                                    .onFailure { store.emitLocalToast(it.message ?: "新建文件夹失败") }
                            }
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = mkdirName,
                onValueChange = { mkdirName = it },
                placeholder = "文件夹名称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val targetRename = renamingEntry
    if (targetRename != null) {
        DesktopModalDialog(
            title = "重命名",
            onDismiss = { renamingEntry = null },
            width = 360.dp,
            footer = {
                TextButton(text = "取消", onClick = { renamingEntry = null })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "确定",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val clean = renameInput.trim()
                        val c = gfsClient
                        if (clean.isNotEmpty() && c != null) {
                            scope.launch {
                                c.rename(targetRename.fid, clean)
                                    .onSuccess {
                                        renamingEntry = null
                                        loadDir(c, currentFid)
                                    }
                                    .onFailure { store.emitLocalToast(it.message ?: "重命名失败") }
                            }
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = renameInput,
                onValueChange = { renameInput = it },
                placeholder = "新名称",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val targetMove = movingEntry
    if (targetMove != null) {
        val destinations = remember(rootFolders, targetMove.pid) {
            (listOf("/" to "根目录") + rootFolders.map { it.fid to it.name }).filter { it.first != targetMove.pid }
        }
        DesktopModalDialog(
            title = "移动「${targetMove.name}」到…",
            onDismiss = { movingEntry = null },
            width = 360.dp,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                destinations.forEach { (fid, label) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(liuli.hoverOverlay)
                            .border(1.dp, liuli.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                val c = gfsClient ?: return@clickable
                                scope.launch {
                                    c.move(targetMove.fid, fid)
                                        .onSuccess {
                                            movingEntry = null
                                            loadDir(c, currentFid)
                                        }
                                        .onFailure { store.emitLocalToast(it.message ?: "移动失败") }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(label, fontSize = 13.sp, color = liuli.onGlass)
                    }
                }
            }
        }
    }
}

internal fun formatGfsEntryDateText(
    entry: GfsEntry,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val raw = entry.modifyTime.takeIf { it > 0L } ?: entry.createTime
    if (raw <= 0L) return ""
    val epochMs = if (raw < 10_000_000_000L) raw * 1000L else raw
    return formatDialogEpochMsYmdHm(epochMs, zoneId)
}

@Composable
private fun DesktopGfsUploadTaskRow(
    task: GroupFileUploadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val statusText = when (task.status) {
        GroupFileUploadStatus.QUEUED -> "等待上传"
        GroupFileUploadStatus.PREPARING -> if (task.fileSize > 0L) {
            "准备文件 ${(task.progress * 100).toInt()}%"
        } else {
            "正在准备文件…"
        }
        GroupFileUploadStatus.UPLOADING -> "上传到中继 ${(task.progress * 100).toInt()}%"
        GroupFileUploadStatus.COMMITTING -> "正在同步到 QQ 群…"
        GroupFileUploadStatus.SUCCEEDED -> "上传成功"
        GroupFileUploadStatus.FAILED -> "失败：${task.errorMessage ?: "未知错误"}"
        GroupFileUploadStatus.CANCELLED -> "已取消"
    }
    val subText = if (task.fileSize > 0L && task.status != GroupFileUploadStatus.FAILED) {
        "${formatStorageSize(task.fileSize)} · $statusText"
    } else {
        statusText
    }
    val showBar = task.status == GroupFileUploadStatus.UPLOADING ||
        task.status == GroupFileUploadStatus.COMMITTING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(liuli.hoverOverlay)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.fileName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subText,
                    fontSize = 11.sp,
                    color = if (task.status == GroupFileUploadStatus.FAILED) MiuixTheme.colorScheme.error else liuli.onGlassSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (task.isActive) {
                Text(
                    text = "取消",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = liuli.brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            } else {
                if (task.canRetry) {
                    Text(
                        text = "重试",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = liuli.brand,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRetry)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "移除",
                    fontSize = 11.sp,
                    color = liuli.onGlassSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRemove)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        if (showBar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(liuli.hairline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            if (task.status == GroupFileUploadStatus.COMMITTING) 1f
                            else task.progress.coerceIn(0.02f, 1f),
                        )
                        .height(3.dp)
                        .background(
                            if (task.status == GroupFileUploadStatus.COMMITTING) liuli.brand.copy(alpha = 0.65f)
                            else liuli.brand,
                        ),
                )
            }
        }
    }
}