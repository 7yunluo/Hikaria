// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.DesktopVideoEngine
import im.yunluo7.hikaria.platform.DesktopVideoInfo
import im.yunluo7.hikaria.platform.DesktopVideoPlaybackSession
import im.yunluo7.hikaria.platform.DesktopVideoPosterManager
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.media.LocalMediaCache
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.mediaFileIoDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.VolumeOff
import top.yukonga.miuix.kmp.icon.extended.VolumeUp
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class DesktopVideoViewerTarget(
    val roomId: Long,
    val messageId: String,
    val file: MessageFile,
    val localFileOverride: File? = null,
)

private val VIDEO_SPEED_STEPS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

internal fun clampVideoSeekTargetMs(targetMs: Long, durationMs: Long): Long {
    val safeTarget = targetMs.coerceAtLeast(0L)
    return if (durationMs > 0L) safeTarget.coerceAtMost(durationMs) else safeTarget
}

internal fun nextDesktopVideoSpeed(currentSpeed: Float): Float {
    val idx = VIDEO_SPEED_STEPS.indexOfFirst { abs(it - currentSpeed) < 0.05f }
    return if (idx >= 0) VIDEO_SPEED_STEPS[(idx + 1) % VIDEO_SPEED_STEPS.size] else 1.0f
}

internal fun formatDesktopVideoSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return if (abs(rounded - rounded.roundToInt()) < 0.01f) {
        "${rounded.roundToInt()}x"
    } else if (abs(rounded * 10f - (rounded * 10f).roundToInt()) < 0.05f) {
        String.format(Locale.US, "%.1fx", rounded)
    } else {
        String.format(Locale.US, "%.2fx", rounded)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VideoViewerDialog(
    target: DesktopVideoViewerTarget,
    store: AppStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val mediaCache = LocalMediaCache.current

    var showChrome by remember { mutableStateOf(true) }
    var isDismissing by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val latestFile = remember(target, store.messagesByRoom[target.roomId]) {
        val roomFiles = store.messagesByRoom[target.roomId]
            ?.firstOrNull { it.id == target.messageId }
            ?.files
            .orEmpty()
        roomFiles.firstOrNull { it == target.file }
            ?: target.file.order?.let { ord -> roomFiles.firstOrNull { it.order == ord } }
            ?: target.file.fid?.takeIf { it.isNotBlank() }?.let { fid -> roomFiles.firstOrNull { it.fid == fid } }
            ?: roomFiles.singleOrNull { it.isVideo }
            ?: target.file
    }

    var localVideoFile by remember(target, reloadNonce) {
        mutableStateOf<File?>(null)
    }
    var videoInfo by remember(target, reloadNonce) { mutableStateOf<DesktopVideoInfo?>(null) }
    var downloadProgress by remember(target, reloadNonce) { mutableStateOf<Float?>(null) }
    var loadError by remember(target, reloadNonce) { mutableStateOf<String?>(null) }
    var isResolving by remember(target, reloadNonce) { mutableStateOf(true) }
    var posterBitmap by remember(target) { mutableStateOf<ImageBitmap?>(null) }

    val ffmpegAvailable = remember { DesktopVideoEngine.isFfmpegAvailable() }
    var session by remember { mutableStateOf<DesktopVideoPlaybackSession?>(null) }

    LaunchedEffect(target, reloadNonce) {
        val override = target.localFileOverride ?: return@LaunchedEffect
        val valid = withContext(mediaFileIoDispatcher) {
            override.takeIf { it.exists() && it.isFile }
        }
        if (valid != null && localVideoFile == null) {
            localVideoFile = valid
        }
    }

    val enterProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }

    fun dismissWithAnimation() {
        if (isDismissing) return
        isDismissing = true
        session?.pause()
        scope.launch {
            enterProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
            onDismiss()
        }
    }

    // Load or extract poster preview quickly
    LaunchedEffect(target, localVideoFile) {
        val poster = DesktopVideoPosterManager.loadOrExtractPoster(
            mediaCache = mediaCache,
            roomId = target.roomId,
            messageId = target.messageId,
            file = latestFile,
            localFileOverride = localVideoFile ?: target.localFileOverride,
            resolveUrl = { store.resolveVideoPlaybackUrl(target.roomId, target.messageId, latestFile) },
            resolveFreshUrl = { failedUrl ->
                store.refreshRemoteMediaUrl(
                    roomId = target.roomId,
                    messageId = target.messageId,
                    file = latestFile,
                    previousUrl = failedUrl,
                    persistToMessage = true,
                )
            },
        )
        if (poster != null) {
            posterBitmap = poster.bitmap
        }
    }

    // Resolve and cache video file, then start decoding session
    LaunchedEffect(target, reloadNonce) {
        isResolving = true
        loadError = null
        downloadProgress = null
        val oldSession = session
        session = null
        oldSession?.release()

        val result = store.resolveAndCacheVideoFile(
            roomId = target.roomId,
            messageId = target.messageId,
            file = latestFile,
            localFileOverride = target.localFileOverride,
            forceRefreshUrl = reloadNonce > 0,
            onProgress = { ratio -> downloadProgress = ratio },
        )
        result.fold(
            onSuccess = { resolvedFile ->
                localVideoFile = resolvedFile
                val (probed, resolvedLen) = withContext(mediaFileIoDispatcher) {
                    DesktopVideoEngine.probeVideo(resolvedFile.absolutePath) to resolvedFile.length()
                }
                val cachedMeta = MediaVisualMetaCache.get(null, target.file.url)
                val fallbackInfo = DesktopVideoInfo(
                    width = probed?.width ?: target.file.width ?: cachedMeta?.width ?: 1280,
                    height = probed?.height ?: target.file.height ?: cachedMeta?.height ?: 720,
                    durationMs = probed?.durationMs?.takeIf { it > 0L }
                        ?: ((target.file.durationSec ?: 0) * 1000L).takeIf { it > 0L }
                        ?: (cachedMeta?.durationMs ?: 0L),
                    fps = probed?.fps ?: 30.0,
                    hasAudio = probed?.hasAudio ?: true,
                    fileSizeBytes = probed?.fileSizeBytes?.takeIf { it > 0L } ?: resolvedLen,
                )
                videoInfo = fallbackInfo
                isResolving = false
                if (ffmpegAvailable) {
                    val created = DesktopVideoPlaybackSession(resolvedFile, fallbackInfo)
                    session = created
                    created.start(autoPlay = true)
                }
            },
            onFailure = { err ->
                loadError = err.message ?: "视频加载失败"
                isResolving = false
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            session?.release()
            session = null
        }
    }

    val activeSession = session
    val activeFile = localVideoFile
    val displayTitle = target.file.name?.takeIf { it.isNotBlank() }
        ?: activeFile?.name
        ?: "视频查看"
    val durationMs = activeSession?.durationMs?.takeIf { it > 0L }
        ?: videoInfo?.durationMs?.takeIf { it > 0L }
        ?: ((target.file.durationSec ?: 0) * 1000L)
    val sizeBytes = videoInfo?.fileSizeBytes?.takeIf { it > 0L }
        ?: target.file.size?.takeIf { it > 0L }
        ?: 0L

    fun openExternal() {
        val file = activeFile
        if (file == null) {
            store.emitLocalToast("视频仍在加载中，请稍候")
            return
        }
        scope.launch {
            val ok = withContext(mediaFileIoDispatcher) {
                file.exists() && DesktopPlatform.openFileWithSystem(file)
            }
            if (!ok) store.emitLocalToast("未能启动外部系统播放器")
        }
    }

    fun saveVideoCopy() {
        val file = activeFile ?: run {
            store.emitLocalToast("视频仍在加载中")
            return
        }
        val defaultName = OutgoingMediaPolicy.ensureVideoFileName(displayTitle, target.file.type)
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                DesktopPlatform.saveFileToDestination(defaultName, file)
            }
            res.fold(
                onSuccess = { out -> store.emitLocalToast("已保存至 ${out.name}") },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    if (!msg.contains("取消")) {
                        store.emitLocalToast("保存失败: ${msg.ifBlank { "未知错误" }}")
                    }
                },
            )
        }
    }

    val viewerFocusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = { dismissWithAnimation() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { viewerFocusRequester.requestFocus() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(viewerFocusRequester)
                .focusable()
                .drawBehind {
                    val alpha = enterProgress.value.coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(Color.Black.copy(alpha = alpha * 0.94f))
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            dismissWithAnimation()
                            true
                        }
                        Key.Spacebar -> {
                            activeSession?.togglePlayPause()
                            true
                        }
                        Key.DirectionLeft -> {
                            activeSession?.let { s ->
                                s.seekTo(clampVideoSeekTargetMs(s.positionMs - 5_000L, s.durationMs))
                            }
                            true
                        }
                        Key.DirectionRight -> {
                            activeSession?.let { s ->
                                s.seekTo(clampVideoSeekTargetMs(s.positionMs + 5_000L, s.durationMs))
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            activeSession?.let { s -> s.updateVolume((s.volume + 0.1f).coerceAtMost(1f)) }
                            true
                        }
                        Key.DirectionDown -> {
                            activeSession?.let { s -> s.updateVolume((s.volume - 0.1f).coerceAtLeast(0f)) }
                            true
                        }
                        Key.M -> {
                            activeSession?.let { s -> s.updateMuted(!s.isMuted) }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            // Video stage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = enterProgress.value
                        val s = lerp(0.94f, 1f, p)
                        scaleX = s
                        scaleY = s
                        alpha = p
                    }
                    .pointerInput(activeSession) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = { activeSession?.togglePlayPause() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Isolated composable scope so 30-60fps video frame ticks never recompose the entire dialog.
                VideoFrameStage(
                    session = activeSession,
                    posterBitmap = posterBitmap,
                    contentDescription = displayTitle,
                )

                when {
                    isResolving -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MediaLoadingSpinner(
                                progress = downloadProgress,
                                size = 54.dp,
                            )
                            val pctText = downloadProgress
                                ?.let { "正在缓存视频 ${(it * 100).roundToInt()}%" }
                                ?: "正在准备视频…"
                            Text(
                                text = pctText,
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                    loadError != null -> {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = loadError ?: "视频加载失败",
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.9f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ViewerPillAction(
                                    label = "重试",
                                    icon = MiuixIcons.Refresh,
                                    onClick = { reloadNonce++ },
                                )
                                if (latestFile.url.startsWith("http", ignoreCase = true)) {
                                    ViewerPillAction(
                                        label = "浏览器打开",
                                        onClick = { DesktopPlatform.openUrlInBrowser(latestFile.url) },
                                    )
                                }
                            }
                        }
                    }
                    !ffmpegAvailable && activeFile != null -> {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "未检测到 ffmpeg，无法使用内置解码器播放此视频",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ViewerPillAction(
                                    label = "用外部播放器打开",
                                    onClick = { openExternal() },
                                )
                                ViewerPillAction(
                                    label = "保存视频",
                                    icon = MiuixIcons.Download,
                                    onClick = { saveVideoCopy() },
                                )
                            }
                        }
                    }
                    activeSession?.playbackError != null -> {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = activeSession.playbackError ?: "播放出错",
                                fontSize = 13.sp,
                                color = Color.White,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ViewerPillAction(
                                    label = "用外部播放器打开",
                                    onClick = { openExternal() },
                                )
                                ViewerPillAction(
                                    label = "重试",
                                    icon = MiuixIcons.Refresh,
                                    onClick = { reloadNonce++ },
                                )
                            }
                        }
                    }
                    activeSession != null && activeSession.isBuffering -> {
                        MediaLoadingSpinner(size = 50.dp)
                    }
                    activeSession != null && !activeSession.isPlaying -> {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable { activeSession.play() },
                            contentAlignment = Alignment.Center,
                        ) {
                            VideoVectorPlayIcon(
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }

            val chromeVisible = showChrome && !isDismissing

            // Top bar
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaParts = buildList {
                            videoInfo?.takeIf { it.width > 0 && it.height > 0 }?.let {
                                add("${it.width} × ${it.height}")
                            }
                            if (durationMs > 0L) {
                                add(OutgoingMediaPolicy.formatDurationClock(durationMs))
                            }
                            if (sizeBytes > 0L) {
                                add(formatStorageSize(sizeBytes))
                            }
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString(" · "),
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { dismissWithAnimation() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "关闭视频",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Bottom transport & actions bar
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f)),
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (activeSession != null) {
                        VideoProgressTimeline(
                            session = activeSession,
                            fallbackDurationMs = durationMs,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (activeSession != null) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .clickable { activeSession.togglePlayPause() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (activeSession.isPlaying) {
                                    VideoVectorPauseIcon(
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(text = "暂停", fontSize = 12.sp, color = Color.White)
                                } else {
                                    VideoVectorPlayIcon(
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(text = "播放", fontSize = 12.sp, color = Color.White)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .clickable { activeSession.updateMuted(!activeSession.isMuted) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (activeSession.isMuted || activeSession.volume <= 0.01f) {
                                        MiuixIcons.VolumeOff
                                    } else {
                                        MiuixIcons.VolumeUp
                                    },
                                    contentDescription = "静音切换",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            DesktopSeekBar(
                                fraction = if (activeSession.isMuted) 0f else activeSession.volume,
                                enabled = true,
                                onSeekFraction = { v -> activeSession.updateVolume(v) },
                                trackHeightDp = 3f,
                                thumbRadiusDp = 5f,
                                modifier = Modifier.width(72.dp),
                            )

                            ViewerPillAction(
                                label = formatDesktopVideoSpeedLabel(activeSession.playbackSpeed),
                                onClick = {
                                    activeSession.updatePlaybackSpeed(nextDesktopVideoSpeed(activeSession.playbackSpeed))
                                },
                            )

                            ViewerPillAction(
                                label = if (activeSession.isLooping) "循环: 开" else "循环",
                                onClick = { activeSession.updateLooping(!activeSession.isLooping) },
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        ViewerPillAction(
                            label = "用外部播放器打开",
                            enabled = activeFile != null,
                            onClick = { openExternal() },
                        )
                        ViewerPillAction(
                            label = "保存",
                            icon = MiuixIcons.Download,
                            enabled = activeFile != null,
                            onClick = { saveVideoCopy() },
                        )
                        ViewerPillAction(
                            label = "文件夹",
                            icon = MiuixIcons.Folder,
                            enabled = activeFile != null,
                            onClick = {
                                activeFile?.let { f ->
                                    if (!DesktopPlatform.openDirectoryInFileManager(f)) {
                                        store.emitLocalToast("无法打开所在目录")
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSeekBar(
    fraction: Float,
    enabled: Boolean,
    onSeekFraction: (Float) -> Unit,
    onDragStart: ((Float) -> Unit)? = null,
    onDragEnd: ((Float) -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null,
    trackHeightDp: Float = 4f,
    thumbRadiusDp: Float = 6f,
    modifier: Modifier = Modifier,
) {
    val widthPxState = remember { mutableIntStateOf(1) }
    val currentOnSeekFraction by rememberUpdatedState(onSeekFraction)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(22.dp)
            .onSizeChanged { widthPxState.intValue = it.width.coerceAtLeast(1) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val w = widthPxState.intValue.coerceAtLeast(1).toFloat()
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    currentOnSeekFraction(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var lastDragFraction = clamped
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val w = widthPxState.intValue.coerceAtLeast(1).toFloat()
                        val f = (startOffset.x / w).coerceIn(0f, 1f)
                        lastDragFraction = f
                        currentOnDragStart?.invoke(f)
                        currentOnSeekFraction(f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = widthPxState.intValue.coerceAtLeast(1).toFloat()
                        val f = (change.position.x / w).coerceIn(0f, 1f)
                        lastDragFraction = f
                        currentOnSeekFraction(f)
                    },
                    onDragEnd = {
                        currentOnDragEnd?.invoke(lastDragFraction)
                    },
                    onDragCancel = {
                        currentOnDragCancel?.invoke()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            val cy = size.height / 2f
            val strokePx = trackHeightDp.dp.toPx()
            val radiusPx = thumbRadiusDp.dp.toPx()
            val endX = (size.width * clamped).coerceIn(0f, size.width)
            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF4FA8FF),
                start = Offset(0f, cy),
                end = Offset(endX, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = Color.White,
                radius = radiusPx,
                center = Offset(endX, cy),
            )
        }
    }
}

@Composable
private fun VideoFrameStage(
    session: DesktopVideoPlaybackSession?,
    posterBitmap: ImageBitmap?,
    contentDescription: String,
) {
    if (session != null && session.hasFirstFrame) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { this.contentDescription = contentDescription },
        ) {
            // Read frameVersion strictly inside draw scope so 60fps video frames skip recomposition.
            val ver = session.frameVersion
            if (ver > 0L) {
                drawIntoCanvas { composeCanvas ->
                    val drew = session.drawCurrentFrame(
                        skiaCanvas = composeCanvas.skiaCanvas,
                        dstWidth = size.width,
                        dstHeight = size.height,
                    )
                    if (!drew && posterBitmap != null) {
                        val skBmp = posterBitmap.asSkiaBitmap()
                        val srcW = skBmp.width.toFloat()
                        val srcH = skBmp.height.toFloat()
                        if (srcW > 0f && srcH > 0f && size.width > 0f && size.height > 0f) {
                            val scale = minOf(size.width / srcW, size.height / srcH)
                            val fittedW = srcW * scale
                            val fittedH = srcH * scale
                            val left = (size.width - fittedW) * 0.5f
                            val top = (size.height - fittedH) * 0.5f
                            SkiaImage.makeFromBitmap(skBmp).use { img ->
                                composeCanvas.skiaCanvas.drawImageRect(
                                    image = img,
                                    src = SkiaRect.makeWH(srcW, srcH),
                                    dst = SkiaRect.makeXYWH(left, top, fittedW, fittedH),
                                    samplingMode = SamplingMode.LINEAR,
                                    paint = null,
                                    strict = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    } else if (posterBitmap != null) {
        Image(
            bitmap = posterBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun VideoProgressTimeline(
    session: DesktopVideoPlaybackSession,
    fallbackDurationMs: Long,
) {
    val posMs = session.positionMs
    val totalMs = session.durationMs.coerceAtLeast(1L)
    val displayDurationMs = session.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    var isScrubbing by remember(session) { mutableStateOf(false) }
    var scrubFraction by remember(session) { mutableFloatStateOf(0f) }
    val playbackFraction = (posMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isScrubbing) scrubFraction else playbackFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * totalMs).roundToLong() else posMs
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = OutgoingMediaPolicy.formatDurationClock(displayPosMs),
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.84f),
        )
        DesktopSeekBar(
            fraction = displayFraction,
            enabled = displayDurationMs > 0L,
            onDragStart = { f ->
                isScrubbing = true
                scrubFraction = f
            },
            onSeekFraction = { f ->
                if (isScrubbing) {
                    scrubFraction = f
                    session.scrubPreviewTo((f * totalMs).roundToLong())
                } else {
                    session.seekTo((f * totalMs).roundToLong())
                }
            },
            onDragEnd = { f ->
                scrubFraction = f
                isScrubbing = false
                session.seekTo((f * totalMs).roundToLong())
            },
            onDragCancel = {
                val targetMs = (scrubFraction * totalMs).roundToLong()
                isScrubbing = false
                session.seekTo(targetMs)
            },
            modifier = Modifier.weight(1f),
        )
        Text(
            text = OutgoingMediaPolicy.formatDurationClock(displayDurationMs),
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.72f),
        )
    }
}

@Composable
internal fun VideoVectorPlayIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        path.reset()
        path.moveTo(w * 0.24f, h * 0.14f)
        path.lineTo(w * 0.88f, h * 0.50f)
        path.lineTo(w * 0.24f, h * 0.86f)
        path.close()
        drawPath(path = path, color = tint)
    }
}

@Composable
internal fun VideoVectorPauseIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val barW = size.width * 0.24f
        val barH = size.height * 0.72f
        val top = size.height * 0.14f
        drawRect(
            color = tint,
            topLeft = Offset(size.width * 0.18f, top),
            size = androidx.compose.ui.geometry.Size(barW, barH),
        )
        drawRect(
            color = tint,
            topLeft = Offset(size.width * 0.58f, top),
            size = androidx.compose.ui.geometry.Size(barW, barH),
        )
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
