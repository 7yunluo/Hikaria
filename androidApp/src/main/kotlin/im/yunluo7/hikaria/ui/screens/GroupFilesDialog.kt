// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.GroupFileUploadStatus
import im.yunluo7.hikaria.data.GroupFileUploadTask
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.protocol.GfsClient
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupFilesDialog(
    roomId: Long,
    groupName: String,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val groupId = abs(roomId)

    val clientHolder = remember(groupId) { arrayOfNulls<GfsClient>(1) }
    var disposedFlag by remember(groupId) { mutableStateOf(false) }
    var gfsClient by remember(groupId) { mutableStateOf<GfsClient?>(null) }

    DisposableEffect(groupId) {
        onDispose {
            disposedFlag = true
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
    var downloadProgressByFid by remember(groupId) { mutableStateOf<Map<String, Float>>(emptyMap()) }

    var showMkdirDialog by remember(groupId) { mutableStateOf(false) }
    var mkdirInput by remember(groupId) { mutableStateOf("") }
    var actionEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var renamingEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var renameInput by remember(groupId) { mutableStateOf("") }
    var movingEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var deletingEntry by remember(groupId) { mutableStateOf<GfsEntry?>(null) }
    var dirLoadSeq by remember(groupId) { mutableIntStateOf(0) }

    suspend fun loadDirectory(client: GfsClient, fid: String) {
        val seq = ++dirLoadSeq
        isLoading = true
        errorText = null
        val res = client.ls(fid)
        if (disposedFlag || seq != dirLoadSeq) return
        isLoading = false
        res.onSuccess { list ->
            entries = list
            if (fid == "/") {
                rootFolders = list.filter { it.isDir }
            }
        }.onFailure { err ->
            errorText = err.message ?: "读取群文件列表失败"
        }
    }

    LaunchedEffect(groupId) {
        isLoading = true
        errorText = null
        val conn = store.openGfsClient(groupId)
        conn.onSuccess { client ->
            if (disposedFlag) {
                client.disconnect()
                return@onSuccess
            }
            clientHolder[0] = client
            gfsClient = client
            loadDirectory(client, "/")
        }.onFailure { err ->
            isLoading = false
            errorText = err.message ?: "连接群文件服务失败"
        }
    }

    LaunchedEffect(groupId, currentFid) {
        store.groupFileUploadCompleted.collect { (doneGroupId, donePid) ->
            if (!disposedFlag && doneGroupId == groupId && donePid == currentFid) {
                gfsClient?.let { loadDirectory(it, currentFid) }
            }
        }
    }

    fun startDownloadAndOpen(entry: GfsEntry) {
        val mediaMgr = store.mediaCache
        if (mediaMgr == null) {
            Toast.makeText(context, "缓存管理器不可用", Toast.LENGTH_SHORT).show()
            return
        }
        val cacheKey = "gfs_${roomId}_${entry.fid}"
        val cached = mediaMgr.getCachedFile(cacheKey, touchAccess = true)
        if (cached != null) {
            openLocalFileWithIntent(context, mediaMgr.getFileProviderUri(cached), guessMimeTypeFromName(entry.name))
            return
        }
        val client = gfsClient
        if (client == null || !client.isConnected) {
            Toast.makeText(context, "群文件连接未就绪", Toast.LENGTH_SHORT).show()
            return
        }
        if (downloadProgressByFid.containsKey(entry.fid)) {
            Toast.makeText(context, "正在下载该文件，请稍候…", Toast.LENGTH_SHORT).show()
            return
        }
        downloadProgressByFid = downloadProgressByFid + (entry.fid to 0f)
        scope.launch {
            val urlRes = client.download(entry.fid)
            urlRes.onSuccess { (_, downloadUrl) ->
                store.downloadGfsFile(
                    roomId = roomId,
                    entry = entry,
                    downloadUrl = downloadUrl,
                    onProgress = { ratio ->
                        if (disposedFlag) return@downloadGfsFile
                        if (downloadProgressByFid.containsKey(entry.fid)) {
                            downloadProgressByFid = downloadProgressByFid + (entry.fid to ratio.coerceIn(0f, 1f))
                        }
                    },
                    onComplete = { fileRes ->
                        if (disposedFlag) return@downloadGfsFile
                        downloadProgressByFid = downloadProgressByFid - entry.fid
                        fileRes.onSuccess { localFile ->
                            openLocalFileWithIntent(
                                context,
                                mediaMgr.getFileProviderUri(localFile),
                                guessMimeTypeFromName(entry.name),
                            )
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "下载文件失败", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }.onFailure { err ->
                downloadProgressByFid = downloadProgressByFid - entry.fid
                Toast.makeText(context, err.message ?: "获取下载链接失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val uploadPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        store.enqueueGroupFileUploads(groupId, currentFid, uris)
    }

    CenteredDialog(
        show = true,
        title = "群文件 · $groupName",
        summary = "点击文件夹进入目录，长按可管理；上传支持多选并在后台继续",
        onDismissRequest = {
            if (dirStack.size > 1) {
                val nextStack = dirStack.dropLast(1)
                dirStack = nextStack
                gfsClient?.let { client ->
                    scope.launch { loadDirectory(client, nextStack.last().first) }
                }
            } else {
                onDismiss()
            }
        },
        footer = {
            if (dirStack.size > 1) {
                TextButton(
                    text = "返回上级",
                    onClick = {
                        val nextStack = dirStack.dropLast(1)
                        dirStack = nextStack
                        val client = gfsClient ?: return@TextButton
                        scope.launch { loadDirectory(client, nextStack.last().first) }
                    },
                )
            }
            TextButton(
                text = "关闭",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
            )
        },
    ) {
        // Breadcrumbs + toolbar
        val breadcrumbScrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollbar(breadcrumbScrollState, compact = true, bottomPadding = 0.dp)
                .horizontalScroll(breadcrumbScrollState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            dirStack.forEachIndexed { idx, (fid, label) ->
                if (idx > 0) {
                    Text(
                        text = "/",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                val isCurrent = idx == dirStack.lastIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isCurrent) MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                        )
                        .clickable(enabled = !isCurrent && gfsClient != null) {
                            val nextStack = dirStack.take(idx + 1)
                            dirStack = nextStack
                            val client = gfsClient ?: return@clickable
                            scope.launch { loadDirectory(client, fid) }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GfsToolbarChip(
                label = "刷新",
                enabled = !isLoading && gfsClient != null,
                onClick = {
                    val client = gfsClient ?: return@GfsToolbarChip
                    scope.launch { loadDirectory(client, currentFid) }
                },
            )
            GfsToolbarChip(
                label = "新建文件夹",
                enabled = gfsClient != null && gfsClient?.isConnected == true,
                onClick = {
                    mkdirInput = ""
                    showMkdirDialog = true
                },
            )
            GfsToolbarChip(
                label = if (activeUploadCount > 0) "上传文件 ($activeUploadCount)" else "上传文件",
                enabled = store.isBridgeConnected,
                onClick = { uploadPickerLauncher.launch(arrayOf("*/*")) },
            )
        }

        if (groupUploadTasks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)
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
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                            color = MiuixTheme.colorScheme.primary,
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
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    groupUploadTasks.forEach { task ->
                        AndroidGfsUploadTaskRow(
                            task = task,
                            onCancel = { store.cancelGroupFileUpload(task.taskId) },
                            onRetry = { store.retryGroupFileUpload(task.taskId) },
                            onRemove = { store.removeGroupFileUploadTask(task.taskId) },
                        )
                    }
                }
            }
        }

        if (errorText != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorText!!,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading && entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "正在加载群文件…",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (currentFid == "/") "当前群暂无群文件" else "该文件夹为空",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                )
            }
        } else {
            val filesListState = rememberLazyListState()
            LazyColumn(
                state = filesListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 380.dp)
                    .verticalScrollbar(filesListState, compact = true),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.fid }) { entry ->
                    val dlProgress = downloadProgressByFid[entry.fid]
                    val timeLabel = formatGfsTime(entry.modifyTime.takeIf { it > 0L } ?: entry.createTime)
                    val isCached = !entry.isDir &&
                        store.mediaCache?.isCached("gfs_${roomId}_${entry.fid}") == true
                    val extBadge = if (entry.isDir) {
                        "DIR"
                    } else {
                        entry.name.substringAfterLast('.', "").uppercase(Locale.ROOT).take(4)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(
                                onClick = {
                                    if (entry.isDir) {
                                        val client = gfsClient ?: return@combinedClickable
                                        dirStack = dirStack + (entry.fid to entry.name)
                                        scope.launch { loadDirectory(client, entry.fid) }
                                    } else {
                                        startDownloadAndOpen(entry)
                                    }
                                },
                                onLongClick = { actionEntry = entry },
                            )
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (entry.isDir) MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MiuixTheme.colorScheme.surfaceContainer,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (extBadge.isNotEmpty() && !entry.isDir) {
                                Text(
                                    text = extBadge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MiuixTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            } else {
                                Icon(
                                    imageVector = MiuixIcons.File,
                                    contentDescription = if (entry.isDir) "文件夹" else "文件",
                                    tint = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val metaText = if (entry.isDir) {
                                buildString {
                                    if (entry.fileCount > 0) append("${entry.fileCount} 项") else append("文件夹")
                                    if (timeLabel.isNotEmpty()) append(" · $timeLabel")
                                }
                            } else {
                                buildString {
                                    append(formatStorageSize(entry.size))
                                    val uploader = entry.userName.ifBlank {
                                        if (entry.userId > 0L) entry.userId.toString() else ""
                                    }
                                    if (uploader.isNotEmpty()) append(" · $uploader")
                                    if (entry.downloadTimes > 0) append(" · ${entry.downloadTimes}次")
                                    if (isCached) append(" · 已缓存")
                                    if (timeLabel.isNotEmpty()) append(" · $timeLabel")
                                }
                            }
                            Text(
                                text = metaText,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (dlProgress != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(MiuixTheme.colorScheme.dividerLine),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(dlProgress.coerceIn(0.05f, 1f))
                                            .height(3.dp)
                                            .background(MiuixTheme.colorScheme.primary),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMkdirDialog) {
        CenteredDialog(
            show = true,
            title = "新建群文件夹",
            summary = if (currentFid != "/") "注：Bifröst 协议将在群根目录创建此文件夹" else "输入新建文件夹名称",
            onDismissRequest = { showMkdirDialog = false },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { showMkdirDialog = false })
                TextButton(
                    text = "创建",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = mkdirInput.isNotBlank(),
                    onClick = {
                        val name = mkdirInput.trim()
                        val client = gfsClient ?: return@TextButton
                        showMkdirDialog = false
                        scope.launch {
                            client.mkdir(name).onSuccess {
                                Toast.makeText(context, "已创建文件夹：$name", Toast.LENGTH_SHORT).show()
                                loadDirectory(client, currentFid)
                                if (currentFid != "/") {
                                    client.ls("/").onSuccess { rootList ->
                                        rootFolders = rootList.filter { it.isDir }
                                    }
                                }
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "创建文件夹失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            },
        ) {
            TextField(
                value = mkdirInput,
                onValueChange = { mkdirInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "文件夹名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    actionEntry?.let { target ->
        CenteredDialog(
            show = true,
            title = target.name,
            summary = if (target.isDir) "文件夹操作" else formatStorageSize(target.size),
            onDismissRequest = { actionEntry = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { actionEntry = null })
            },
        ) {
            if (!target.isDir) {
                BasicComponent(
                    title = "下载并打开",
                    onClick = {
                        actionEntry = null
                        startDownloadAndOpen(target)
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "移动到文件夹",
                    onClick = {
                        actionEntry = null
                        movingEntry = target
                        val client = gfsClient
                        if (client != null && rootFolders.isEmpty() && currentFid != "/") {
                            scope.launch {
                                client.ls("/").onSuccess { list ->
                                    rootFolders = list.filter { it.isDir }
                                }
                            }
                        }
                    },
                )
                GroupDivider()
            }
            BasicComponent(
                title = "重命名",
                onClick = {
                    actionEntry = null
                    renameInput = target.name
                    renamingEntry = target
                },
            )
            GroupDivider()
            BasicComponent(
                title = "删除",
                summary = if (target.isDir) "删除文件夹及其内容" else "从群文件中永久删除",
                onClick = {
                    actionEntry = null
                    deletingEntry = target
                },
            )
        }
    }

    renamingEntry?.let { target ->
        CenteredDialog(
            show = true,
            title = "重命名",
            summary = target.name,
            onDismissRequest = { renamingEntry = null },
            scrollableBody = true,
            footer = {
                TextButton(text = "取消", onClick = { renamingEntry = null })
                TextButton(
                    text = "确定",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = renameInput.isNotBlank() && renameInput.trim() != target.name,
                    onClick = {
                        val newName = renameInput.trim()
                        val client = gfsClient ?: return@TextButton
                        renamingEntry = null
                        scope.launch {
                            client.rename(target.fid, newName).onSuccess {
                                Toast.makeText(context, "已重命名为 $newName", Toast.LENGTH_SHORT).show()
                                loadDirectory(client, currentFid)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "重命名失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            },
        ) {
            TextField(
                value = renameInput,
                onValueChange = { renameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "新名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
        }
    }

    movingEntry?.let { target ->
        val destinations = buildList {
            if (currentFid != "/") add("/" to "根目录 (/)")
            rootFolders
                .filter { it.fid != currentFid && it.fid != target.pid }
                .forEach { add(it.fid to it.name) }
        }
        CenteredDialog(
            show = true,
            title = "移动文件",
            summary = "选择「${target.name}」的目标文件夹",
            onDismissRequest = { movingEntry = null },
            footer = {
                TextButton(text = "取消", onClick = { movingEntry = null })
            },
        ) {
            if (destinations.isEmpty()) {
                Text(
                    text = "当前群暂无其他可移动的目标文件夹",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                val destListState = rememberLazyListState()
                LazyColumn(
                    state = destListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 300.dp)
                        .verticalScrollbar(destListState, compact = true),
                ) {
                    items(destinations, key = { it.first }) { (dirFid, dirName) ->
                        BasicComponent(
                            title = dirName,
                            onClick = {
                                val client = gfsClient ?: return@BasicComponent
                                movingEntry = null
                                scope.launch {
                                    client.move(target.fid, dirFid).onSuccess {
                                        Toast.makeText(context, "已移动至 $dirName", Toast.LENGTH_SHORT).show()
                                        loadDirectory(client, currentFid)
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "移动失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                        GroupDivider()
                    }
                }
            }
        }
    }

    deletingEntry?.let { target ->
        CenteredDialog(
            show = true,
            title = "确认删除",
            summary = "确定删除「${target.name}」？此操作不可撤销。",
            onDismissRequest = { deletingEntry = null },
            footer = {
                TextButton(text = "取消", onClick = { deletingEntry = null })
                TextButton(
                    text = "删除",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val client = gfsClient ?: return@TextButton
                        deletingEntry = null
                        scope.launch {
                            client.remove(target.fid).onSuccess {
                                Toast.makeText(context, "已删除「${target.name}」", Toast.LENGTH_SHORT).show()
                                loadDirectory(client, currentFid)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "删除失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            },
        )
    }
}

@Composable
private fun AndroidGfsUploadTaskRow(
    task: GroupFileUploadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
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
        task.status == GroupFileUploadStatus.COMMITTING ||
        (task.status == GroupFileUploadStatus.PREPARING && task.fileSize > 0L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer)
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
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subText,
                    fontSize = 11.sp,
                    color = if (task.status == GroupFileUploadStatus.FAILED) {
                        MiuixTheme.colorScheme.error
                    } else {
                        MiuixTheme.colorScheme.onBackgroundVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (task.isActive) {
                Text(
                    text = "取消",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.primary,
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
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRetry)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "移除",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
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
                    .background(MiuixTheme.colorScheme.dividerLine),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            if (task.status == GroupFileUploadStatus.COMMITTING) 1f
                            else task.progress.coerceIn(0.02f, 1f),
                        )
                        .height(3.dp)
                        .background(
                            if (task.status == GroupFileUploadStatus.COMMITTING) {
                                MiuixTheme.colorScheme.primary.copy(alpha = 0.65f)
                            } else {
                                MiuixTheme.colorScheme.primary
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun GfsToolbarChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled) MiuixTheme.colorScheme.surfaceContainerHigh
                else MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onBackgroundVariant,
            maxLines = 1,
        )
    }
}

private fun formatGfsTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA).format(Date(epochMs))
}

internal fun guessMimeTypeFromName(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    if (ext.isBlank()) return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
}

internal fun openLocalFileWithIntent(context: Context, contentUri: Uri, mimeType: String) {
    val resolvedMime = mimeType.takeIf {
        it.isNotBlank() && it != "application/octet-stream"
    } ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, resolvedMime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(fallbackIntent)
        }.onFailure {
            Toast.makeText(context, "未找到可打开该文件的应用", Toast.LENGTH_SHORT).show()
        }
    }
}
