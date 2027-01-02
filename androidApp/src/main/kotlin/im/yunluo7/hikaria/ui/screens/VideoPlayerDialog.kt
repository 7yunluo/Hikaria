// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.formatStorageSize
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.media.VideoPosterManager
import im.yunluo7.hikaria.ui.media.saveVideoFileToGallery
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Forward
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private val VIDEO_SPEED_OPTIONS = floatArrayOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
private val VideoTopScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
)
private val VideoBottomScrimBrush = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
)

internal const val VIDEO_STREAMING_MIN_BUFFER_MS = 10_000
internal const val VIDEO_STREAMING_MAX_BUFFER_MS = 30_000
internal const val VIDEO_STREAMING_BUFFER_FOR_PLAYBACK_MS = 1_000
internal const val VIDEO_STREAMING_BUFFER_AFTER_REBUFFER_MS = 2_000
internal const val VIDEO_LOCAL_MIN_BUFFER_MS = 2_000
internal const val VIDEO_LOCAL_MAX_BUFFER_MS = 15_000
internal const val VIDEO_LOCAL_BUFFER_FOR_PLAYBACK_MS = 500
internal const val VIDEO_LOCAL_BUFFER_AFTER_REBUFFER_MS = 1_000
internal const val VIDEO_TARGET_BUFFER_BYTES = 32 * 1024 * 1024
internal const val VIDEO_BACK_BUFFER_MS = 12_000
internal const val VIDEO_RETAIN_BACK_BUFFER_FROM_KEYFRAME = true

@OptIn(UnstableApi::class)
internal fun buildVideoPlayerLoadControl(): DefaultLoadControl =
    DefaultLoadControl.Builder()
        .setBufferDurationsMsForStreaming(
            /* minBufferMs = */ VIDEO_STREAMING_MIN_BUFFER_MS,
            /* maxBufferMs = */ VIDEO_STREAMING_MAX_BUFFER_MS,
            /* bufferForPlaybackMs = */ VIDEO_STREAMING_BUFFER_FOR_PLAYBACK_MS,
            /* bufferForPlaybackAfterRebufferMs = */ VIDEO_STREAMING_BUFFER_AFTER_REBUFFER_MS,
        )
        .setBufferDurationsMsForLocalPlayback(
            /* minBufferMs = */ VIDEO_LOCAL_MIN_BUFFER_MS,
            /* maxBufferMs = */ VIDEO_LOCAL_MAX_BUFFER_MS,
            /* bufferForPlaybackMs = */ VIDEO_LOCAL_BUFFER_FOR_PLAYBACK_MS,
            /* bufferForPlaybackAfterRebufferMs = */ VIDEO_LOCAL_BUFFER_AFTER_REBUFFER_MS,
        )
        .setPrioritizeTimeOverSizeThresholdsForStreaming(false)
        .setPrioritizeTimeOverSizeThresholdsForLocalPlayback(true)
        .setTargetBufferBytes(VIDEO_TARGET_BUFFER_BYTES)
        .setBackBuffer(
            /* backBufferDurationMs = */ VIDEO_BACK_BUFFER_MS,
            /* retainBackBufferFromKeyframe = */ VIDEO_RETAIN_BACK_BUFFER_FROM_KEYFRAME,
        )
        .build()

internal fun clampSeekTargetMs(targetMs: Long, durationMs: Long): Long {
    val safeDuration = durationMs.coerceAtLeast(0L)
    return if (safeDuration > 0L) targetMs.coerceIn(0L, safeDuration) else targetMs.coerceAtLeast(0L)
}

internal fun nextVideoPlaybackSpeed(current: Float): Float {
    val idx = VIDEO_SPEED_OPTIONS.indexOfFirst { abs(it - current) < 0.05f }
    val nextIdx = if (idx < 0) 1 else (idx + 1) % VIDEO_SPEED_OPTIONS.size
    return VIDEO_SPEED_OPTIONS[nextIdx]
}

/**
 * Builds a message carrying only the video being played, for forwarding.
 */
internal fun buildVideoForwardMessage(message: Message, file: MessageFile, videoUrl: String): Message =
    buildSingleMediaForwardMessage(
        message = message,
        file = if (file.url.isBlank()) file.copy(url = videoUrl) else file,
    )

internal fun formatVideoSpeedLabel(speed: Float): String = when {
    abs(speed - 0.5f) < 0.05f -> "0.5x"
    abs(speed - 1.25f) < 0.05f -> "1.25x"
    abs(speed - 1.5f) < 0.05f -> "1.5x"
    abs(speed - 2.0f) < 0.05f -> "2x"
    else -> "1x"
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerDialog(
    title: String,
    videoUrl: String,
    roomId: Long = 0L,
    messageId: String = "",
    file: MessageFile? = null,
    mediaCache: MediaCacheManager? = null,
    onRefreshUrl: (() -> Unit)? = null,
    onResolveFreshUrl: (suspend (failedUrl: String) -> String?)? = null,
    onForward: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    val verticalLockThresholdPx = with(density) { 30.dp.toPx() }
    val minFlingDistancePx = with(density) { 24.dp.toPx() }

    var currentVideoUrl by remember(videoUrl) { mutableStateOf(videoUrl) }
    var activeRemoteUrl by remember(videoUrl) { mutableStateOf(videoUrl) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    val isLocalUri = remember(currentVideoUrl) {
        currentVideoUrl.startsWith("content://", ignoreCase = true) || currentVideoUrl.startsWith("file://", ignoreCase = true)
    }

    var localVideoFile by remember { mutableStateOf<File?>(null) }
    var localVideoSizeBytes by remember { mutableLongStateOf(0L) }
    var posterFile by remember {
        mutableStateOf(
            if (file != null) {
                VideoPosterManager.peekCachedPoster(roomId, messageId, file, mediaCache)?.posterFile
            } else {
                null
            },
        )
    }
    var activeUri by remember {
        mutableStateOf<Uri?>(if (isLocalUri || mediaCache == null || file == null) Uri.parse(currentVideoUrl) else null)
    }
    var loadingText by remember {
        mutableStateOf<String?>(if (isLocalUri) null else "正在准备视频…")
    }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var savingVideo by remember { mutableStateOf(false) }

    var showChrome by remember { mutableStateOf(true) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(((file?.durationSec ?: 0) * 1000L).coerceAtLeast(0L)) }
    var videoWidth by remember { mutableIntStateOf(file?.width ?: 0) }
    var videoHeight by remember { mutableIntStateOf(file?.height ?: 0) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var seekFeedbackToken by remember { mutableIntStateOf(0) }

    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var dismissingByDrag by remember { mutableStateOf(false) }
    val enterProgress = remember { Animatable(0f) }
    val verticalDragOffsetY = remember { Animatable(0f) }
    var dragReturnJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(seekFeedbackToken) {
        if (seekFeedbackToken > 0) {
            delay(650L)
            seekFeedbackText = null
        }
    }

    LaunchedEffect(showChrome, isPlaying, isScrubbing, firstFrameRendered) {
        if (showChrome && isPlaying && !isScrubbing && firstFrameRendered) {
            delay(3200L)
            if (isPlaying && !isScrubbing) {
                showChrome = false
            }
        }
    }

    var loadedMediaIdentity by remember { mutableStateOf<String?>(null) }

    // Load cached poster and download video locally if needed
    LaunchedEffect(currentVideoUrl, roomId, messageId, file?.fid, file?.order, file?.url, reloadNonce) {
        val effectiveUrl = currentVideoUrl
        activeRemoteUrl = effectiveUrl
        val currentIdentity = if (roomId != 0L && messageId.isNotBlank() && file != null) {
            "$roomId:$messageId:${file.order ?: -1}:${file.name.orEmpty()}"
        } else {
            effectiveUrl
        }
        if (loadedMediaIdentity == currentIdentity &&
            activeUri?.scheme.equals("file", ignoreCase = true) &&
            localVideoFile?.let { f -> withContext(Dispatchers.IO) { f.exists() && f.length() > 0L } } == true
        ) {
            return@LaunchedEffect
        }

        val resolvedLocal = if (effectiveUrl.startsWith("file://", ignoreCase = true)) {
            withContext(Dispatchers.IO) {
                Uri.parse(effectiveUrl).path?.let(::File)?.takeIf { it.exists() }?.let { f -> f to f.length() }
            }
        } else {
            null
        }
        localVideoFile = resolvedLocal?.first
        localVideoSizeBytes = resolvedLocal?.second ?: 0L
        posterFile = if (file != null) {
            VideoPosterManager.peekCachedPoster(roomId, messageId, file, mediaCache)?.posterFile
        } else {
            null
        }
        activeUri = if (isLocalUri || mediaCache == null || file == null) Uri.parse(effectiveUrl) else null
        loadingText = if (isLocalUri) null else "正在准备视频…"
        downloadProgress = 0f
        savingVideo = false
        firstFrameRendered = false
        isPlaying = false
        isBuffering = false
        positionMs = 0L
        bufferedMs = 0L
        durationMs = ((file?.durationSec ?: 0) * 1000L).coerceAtLeast(0L)
        videoWidth = file?.width ?: 0
        videoHeight = file?.height ?: 0

        if (!isLocalUri && mediaCache != null && file != null) {
            val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
            val cachedWithSize = withContext(Dispatchers.IO) {
                mediaCache.getCachedFileForMessageFile(
                    roomId = roomId,
                    messageId = messageId,
                    file = file,
                    resolvedUrl = effectiveUrl,
                    touchAccess = true,
                )?.let { it to it.length() }
            }
            if (cachedWithSize != null) {
                val (cached, cachedSize) = cachedWithSize
                localVideoFile = cached
                localVideoSizeBytes = cachedSize
                activeUri = Uri.fromFile(cached)
                loadedMediaIdentity = currentIdentity
                loadingText = null
                if (posterFile == null) {
                    val existingPoster = withContext(Dispatchers.IO) {
                        VideoPosterManager.getCachedPosterIfPresent(roomId, messageId, file, mediaCache)
                    }
                    val posterMeta = existingPoster ?: withContext(Dispatchers.IO) {
                        VideoPosterManager.extractAndCacheFromLocalFile(
                            file = cached,
                            videoCacheKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            mediaCache = mediaCache,
                            sourceUrl = effectiveUrl,
                        )
                    }
                    if (posterMeta != null) {
                        if (posterMeta.posterFile != null) posterFile = posterMeta.posterFile
                        if (videoWidth <= 0 && posterMeta.width > 0) videoWidth = posterMeta.width
                        if (videoHeight <= 0 && posterMeta.height > 0) videoHeight = posterMeta.height
                        if (durationMs <= 0L && posterMeta.durationMs > 0L) durationMs = posterMeta.durationMs
                    }
                }
                return@LaunchedEffect
            }
        }

        if (file != null && posterFile == null) {
            val posterMeta = VideoPosterManager.ensurePoster(
                context = context,
                roomId = roomId,
                messageId = messageId,
                file = file,
                mediaCache = mediaCache,
                resolveRemoteUrl = { effectiveUrl },
                resolveFreshUrl = onResolveFreshUrl?.let { resolver ->
                    { failedUrl ->
                        resolver(failedUrl)?.also { fresh ->
                            activeRemoteUrl = fresh
                        }
                    }
                },
            )
            if (posterMeta != null) {
                if (posterMeta.posterFile != null) posterFile = posterMeta.posterFile
                if (videoWidth <= 0 && posterMeta.width > 0) videoWidth = posterMeta.width
                if (videoHeight <= 0 && posterMeta.height > 0) videoHeight = posterMeta.height
                if (durationMs <= 0L && posterMeta.durationMs > 0L) durationMs = posterMeta.durationMs
            }
        }

        val activeDownloadUrl = activeRemoteUrl
        if (isLocalUri || mediaCache == null || file == null) {
            activeUri = Uri.parse(activeDownloadUrl)
            loadedMediaIdentity = currentIdentity
            loadingText = if (isLocalUri) null else "正在缓冲视频…"
            return@LaunchedEffect
        }

        val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        var refreshedUrl: String? = null
        loadingText = "正在缓存视频…"
        val res = mediaCache.downloadAndCache(
            cacheKey = cacheKey,
            roomId = roomId,
            messageId = messageId,
            category = MediaCacheCategory.VIDEOS,
            url = activeDownloadUrl,
            suggestedName = file.name,
            mimeType = file.type,
            refreshUrlOnFailure = onResolveFreshUrl?.let { resolver ->
                { failedUrl, _ ->
                    loadingText = "视频链接已过期，正在刷新…"
                    resolver(failedUrl)?.also { fresh ->
                        refreshedUrl = fresh
                        activeRemoteUrl = fresh
                        loadingText = "正在缓存视频…"
                    }
                }
            },
            onProgress = { ratio ->
                downloadProgress = ratio
            },
        )
        res.onSuccess { downloaded ->
            val finalUrl = refreshedUrl ?: activeDownloadUrl
            val refreshedKey = MediaCacheKey.forMessageFile(roomId, messageId, file.copy(url = finalUrl))
            if (refreshedKey != cacheKey) {
                withContext(Dispatchers.IO) {
                    mediaCache.aliasCachedEntry(
                        fromKey = cacheKey,
                        toKey = refreshedKey,
                        roomId = roomId,
                        messageId = messageId,
                        sourceUrl = finalUrl,
                    )
                }
            }
            localVideoFile = downloaded
            localVideoSizeBytes = withContext(Dispatchers.IO) { downloaded.length() }
            activeUri = Uri.fromFile(downloaded)
            loadedMediaIdentity = currentIdentity
            loadingText = null
            if (posterFile == null) {
                val extracted = withContext(Dispatchers.IO) {
                    VideoPosterManager.extractAndCacheFromLocalFile(
                        file = downloaded,
                        videoCacheKey = cacheKey,
                        roomId = roomId,
                        messageId = messageId,
                        mediaCache = mediaCache,
                        sourceUrl = finalUrl,
                    )
                }
                if (extracted?.posterFile != null) posterFile = extracted.posterFile
            }
        }.onFailure { err ->
            val fallbackUrl = refreshedUrl ?: activeDownloadUrl
            activeUri = Uri.parse(fallbackUrl)
            loadingText = err.message?.takeIf { it.isNotBlank() }?.let { "$it，尝试在线流式播放…" }
                ?: "本地缓存失败，尝试在线流式播放…"
        }
    }

    val exoPlayer = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(MediaCacheManager.BROWSER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
        val loadControl = buildVideoPlayerLoadControl()
        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    loadingText = null
                    val d = exoPlayer.duration
                    if (d > 0L && d != C.TIME_UNSET) {
                        durationMs = d
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    showChrome = true
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                loadingText = null
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                loadingText = "视频播放失败（${error.errorCodeName}），可刷新链接或用外部应用打开"
                showChrome = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.clearVideoSurface() }
            runCatching { exoPlayer.release() }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(activeUri) {
        val uri = activeUri ?: return@LaunchedEffect
        firstFrameRendered = false
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(exoPlayer, activeUri, isPlaying, isBuffering, isScrubbing) {
        if (activeUri == null || isScrubbing) return@LaunchedEffect
        fun syncPosition() {
            val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
            val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (positionMs != cur) positionMs = cur
            if (bufferedMs != buf) bufferedMs = buf
            if (dur > 0L && dur != C.TIME_UNSET && durationMs != dur) {
                durationMs = dur
            }
        }
        syncPosition()
        if (!isPlaying && !isBuffering) return@LaunchedEffect
        while (true) {
            delay(200L)
            syncPosition()
        }
    }

    fun dismissWithAnimation(
        dragDirectionY: Float? = null,
        velocityY: Float = 0f,
        afterDismiss: (() -> Unit)? = null,
    ) {
        if (isDismissing) return
        isDismissing = true
        dismissingByDrag = dragDirectionY != null
        isVerticalDragging = false
        dragReturnJob?.cancel()
        runCatching { exoPlayer.pause() }
        scope.launch {
            if (dragDirectionY != null) {
                val heightFallback = rootSize.height.toFloat().coerceAtLeast(800f)
                val targetY = if (dragDirectionY >= 0f) heightFallback else -heightFallback
                val remaining = abs(targetY - verticalDragOffsetY.value)
                val speed = abs(velocityY).coerceAtLeast(1800f)
                val duration = ((remaining / speed) * 1000f).roundToInt().coerceIn(120, 220)
                coroutineScope {
                    launch {
                        verticalDragOffsetY.animateTo(
                            targetValue = targetY,
                            animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                        )
                    }
                    launch {
                        enterProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                        )
                    }
                }
            } else {
                enterProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            }
            onDismiss()
            afterDismiss?.invoke()
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0L)
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val target = clampSeekTargetMs(exoPlayer.currentPosition + deltaMs, durationMs)
        exoPlayer.seekTo(target)
        positionMs = target
        seekFeedbackText = if (deltaMs < 0) "-10s" else "+10s"
        seekFeedbackToken += 1
    }

    Dialog(
        onDismissRequest = { dismissWithAnimation(null) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogSystemBarAppearance(
            darkStatusBar = true,
            darkNavigationBar = true,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
                .drawBehind {
                    val offsetY = verticalDragOffsetY.value
                    val dragAlpha = if (isVerticalDragging || offsetY != 0f) {
                        computeDragDismissBackgroundAlpha(
                            dragOffsetY = offsetY,
                            containerWidth = rootSize.width.toFloat(),
                        )
                    } else {
                        1f
                    }
                    val effectiveAlpha = (enterProgress.value * dragAlpha).coerceIn(0f, 1f)
                    if (effectiveAlpha > 0f) {
                        drawRect(Color.Black.copy(alpha = effectiveAlpha))
                    }
                },
        ) {
            // Video Surface + Vertical Swipe-to-dismiss + Double Tap Seek + Single Tap Chrome
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val enterP = enterProgress.value
                        val enterScale = if (dismissingByDrag) 1f else androidx.compose.ui.util.lerp(0.92f, 1f, enterP)
                        translationY = verticalDragOffsetY.value
                        scaleX = enterScale
                        scaleY = enterScale
                        alpha = if (dismissingByDrag) 1f else enterP
                    }
                    .pointerInput(rootSize) {
                        detectTapGestures(
                            onTap = { showChrome = !showChrome },
                            onDoubleTap = { offset ->
                                val width = rootSize.width.toFloat().coerceAtLeast(1f)
                                when {
                                    offset.x < width / 3f -> seekByDelta(-10_000L)
                                    offset.x > width * 2f / 3f -> seekByDelta(10_000L)
                                    else -> togglePlayPause()
                                }
                            },
                        )
                    }
                    .pointerInput(touchSlopPx, verticalLockThresholdPx) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            var totalDx = 0f
                            var totalDy = 0f
                            var trackingDismiss = false
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)

                            while (true) {
                                val event = awaitPointerEvent()
                                val activePointers = event.changes.count { it.pressed }
                                if (activePointers > 1) {
                                    if (trackingDismiss) {
                                        trackingDismiss = false
                                        isVerticalDragging = false
                                        dragReturnJob = scope.launch {
                                            verticalDragOffsetY.animateTo(
                                                0f,
                                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                            )
                                        }
                                    }
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == firstDown.id } ?: event.changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    if (trackingDismiss) {
                                        val velY = velocityTracker.calculateVelocity().y
                                        val curY = verticalDragOffsetY.value
                                        if (shouldDismissOnVerticalDragRelease(curY, velY, rootSize.height.toFloat(), minFlingDistancePx)) {
                                            dismissWithAnimation(dragDirectionY = curY, velocityY = velY)
                                        } else {
                                            isVerticalDragging = false
                                            dragReturnJob = scope.launch {
                                                verticalDragOffsetY.animateTo(
                                                    0f,
                                                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                                )
                                            }
                                        }
                                    }
                                    break
                                }
                                if (change.positionChanged()) {
                                    val delta = change.position - change.previousPosition
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    if (!trackingDismiss) {
                                        if (shouldAbortVerticalDismissDrag(totalDx, totalDy, touchSlopPx)) {
                                            break
                                        }
                                        if (shouldLockVerticalDismissDrag(totalDx, totalDy, verticalLockThresholdPx)) {
                                            trackingDismiss = true
                                            dragReturnJob?.cancel()
                                            isVerticalDragging = true
                                        }
                                    }
                                    if (trackingDismiss) {
                                        change.consume()
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            verticalDragOffsetY.snapTo(verticalDragOffsetY.value + delta.y)
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val activePoster = posterFile
                if (!firstFrameRendered && activePoster != null) {
                    val posterRequest = remember(context, activePoster) {
                        ImageRequest.Builder(context)
                            .data(activePoster)
                            .size(1280, 1280)
                            .scale(Scale.FIT)
                            .precision(Precision.INEXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = posterRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        onError = { posterFile = null },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (activeUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            val view = LayoutInflater.from(ctx).inflate(
                                R.layout.view_hikaria_video_surface,
                                null,
                                false,
                            ) as PlayerView
                            view.player = exoPlayer
                            view.keepScreenOn = true
                            view
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                            view.keepScreenOn = isPlaying
                        },
                        onRelease = { view ->
                            view.keepScreenOn = false
                            view.player = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Center loading spinner / status
                val showSpinner = loadingText != null || isBuffering || activeUri == null
                if (showSpinner) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        val dlProg = if (localVideoFile == null && downloadProgress > 0.01f && downloadProgress < 1f) {
                            downloadProgress
                        } else {
                            null
                        }
                        MediaLoadingSpinner(
                            progress = dlProg,
                            size = 44.dp,
                            showBackdrop = false,
                        )
                        val displayStatus = when {
                            dlProg != null -> "正在缓存视频 ${(dlProg * 100).toInt()}%…"
                            loadingText != null -> loadingText!!
                            else -> "正在缓冲…"
                        }
                        Text(
                            text = displayStatus,
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                } else if (!isPlaying && showChrome && firstFrameRendered) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.54f))
                            .clickable { togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Spacer(
                            modifier = Modifier
                                .size(26.dp)
                                .drawWithCache {
                                    val left = size.width * 0.28f
                                    val right = size.width * 0.84f
                                    val top = size.height * 0.16f
                                    val bottom = size.height * 0.84f
                                    val path = Path().apply {
                                        moveTo(left, top)
                                        lineTo(right, size.height * 0.5f)
                                        lineTo(left, bottom)
                                        close()
                                    }
                                    onDrawBehind {
                                        drawPath(path, Color.White)
                                    }
                                },
                        )
                    }
                }

                seekFeedbackText?.let { feedback ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = feedback,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }

            val chromeVisible = showChrome && !isVerticalDragging && !isDismissing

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
                        .background(VideoTopScrimBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.ifBlank { "视频播放" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaLine = remember(videoWidth, videoHeight, durationMs, localVideoSizeBytes, file?.size) {
                            buildList {
                                if (videoWidth > 0 && videoHeight > 0) add("${videoWidth}×${videoHeight}")
                                if (durationMs > 0L) add(OutgoingMediaPolicy.formatDurationClock(durationMs))
                                val sz = localVideoSizeBytes.takeIf { it > 0L } ?: file?.size?.takeIf { it > 0L }
                                if (sz != null) add(formatStorageSize(sz))
                            }.joinToString(" · ")
                        }
                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = { dismissWithAnimation(null) }) {
                        Icon(
                            imageVector = MiuixIcons.Close,
                            contentDescription = "关闭视频",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // Bottom playback controls & actions
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VideoBottomScrimBrush)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {}
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Seekbar row
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    val displayPos = if (isScrubbing) {
                        (scrubFraction * safeDuration).toLong()
                    } else {
                        positionMs.coerceIn(0L, safeDuration)
                    }
                    val sliderFraction = if (isScrubbing) {
                        scrubFraction.coerceIn(0f, 1f)
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val bufferedFraction = if (durationMs > 0L) {
                        (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = OutgoingMediaPolicy.formatDurationClock(displayPos),
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.90f),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Subtle buffered track behind Slider
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .padding(horizontal = 6.dp),
                            ) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                )
                                if (bufferedFraction > 0f) {
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = 0.42f),
                                        size = Size(size.width * bufferedFraction, size.height),
                                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                    )
                                }
                            }
                            Slider(
                                value = sliderFraction,
                                onValueChange = { value ->
                                    isScrubbing = true
                                    scrubFraction = value.coerceIn(0f, 1f)
                                },
                                onValueChangeFinished = {
                                    val target = (scrubFraction * safeDuration).toLong()
                                    exoPlayer.seekTo(target)
                                    positionMs = target
                                    isScrubbing = false
                                },
                                enabled = durationMs > 0L,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Text(
                            text = OutgoingMediaPolicy.formatDurationClock(durationMs),
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }

                    // Controls + action pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .clickable { togglePlayPause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Spacer(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .drawWithCache {
                                            val barW = size.width * 0.26f
                                            val gap = size.width * 0.24f
                                            val startX = (size.width - (barW * 2 + gap)) / 2f
                                            val barTop = size.height * 0.15f
                                            val barSize = Size(barW, size.height * 0.70f)
                                            val corner = CornerRadius(2f, 2f)
                                            val playPath = Path().apply {
                                                moveTo(size.width * 0.25f, size.height * 0.15f)
                                                lineTo(size.width * 0.85f, size.height * 0.50f)
                                                lineTo(size.width * 0.25f, size.height * 0.85f)
                                                close()
                                            }
                                            onDrawBehind {
                                                if (isPlaying) {
                                                    drawRoundRect(
                                                        color = Color.White,
                                                        topLeft = Offset(startX, barTop),
                                                        size = barSize,
                                                        cornerRadius = corner,
                                                    )
                                                    drawRoundRect(
                                                        color = Color.White,
                                                        topLeft = Offset(startX + barW + gap, barTop),
                                                        size = barSize,
                                                        cornerRadius = corner,
                                                    )
                                                } else {
                                                    drawPath(playPath, Color.White)
                                                }
                                            }
                                        },
                                )
                            }
                            ViewerPillButton(
                                label = if (isMuted) "静音" else "声音",
                                onClick = { isMuted = !isMuted },
                            )
                            ViewerPillButton(
                                label = formatVideoSpeedLabel(playbackSpeed),
                                onClick = { playbackSpeed = nextVideoPlaybackSpeed(playbackSpeed) },
                            )
                        }

                        val actionScrollState = rememberScrollState()
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 6.dp)
                                    .horizontalScrollbar(
                                        state = actionScrollState,
                                        compact = true,
                                        bottomPadding = 0.dp,
                                        color = Color.White.copy(alpha = 0.5f),
                                    )
                                    .horizontalScroll(actionScrollState),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if ((onRefreshUrl != null || onResolveFreshUrl != null) && !isLocalUri) {
                                    ViewerPillButton(
                                        label = "刷新",
                                        onClick = {
                                            onRefreshUrl?.invoke()
                                            if (onResolveFreshUrl != null) {
                                                scope.launch {
                                                    loadingText = "正在刷新视频链接…"
                                                    val fresh = runCatching { onResolveFreshUrl(activeRemoteUrl) }.getOrNull()
                                                    if (!fresh.isNullOrBlank()) {
                                                        activeRemoteUrl = fresh
                                                        currentVideoUrl = fresh
                                                    }
                                                    loadedMediaIdentity = null
                                                    reloadNonce += 1
                                                }
                                            }
                                        },
                                    )
                                }
                                val cachedLocal = localVideoFile
                                if (cachedLocal != null) {
                                    ViewerPillButton(
                                        label = if (savingVideo) "保存中…" else "保存",
                                        enabled = !savingVideo,
                                        onClick = {
                                            savingVideo = true
                                            scope.launch {
                                                val res = saveVideoFileToGallery(context, cachedLocal, file?.name ?: title)
                                                savingVideo = false
                                                Toast.makeText(
                                                    context,
                                                    res.getOrElse { it.message ?: "保存视频失败" },
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                    )
                                }
                                if (onForward != null) {
                                    ViewerPillButton(
                                        label = "转发",
                                        icon = MiuixIcons.Forward,
                                        onClick = { dismissWithAnimation(afterDismiss = onForward) },
                                    )
                                }
                                ViewerPillButton(
                                    label = "外部打开",
                                    onClick = {
                                        exoPlayer.pause()
                                        runCatching {
                                            if (cachedLocal != null && mediaCache != null) {
                                                val contentUri = mediaCache.getFileProviderUri(cachedLocal)
                                                val mime = file?.type?.takeIf { it.startsWith("video/") } ?: "video/*"
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(contentUri, mime)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(intent)
                                            } else {
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(Uri.parse(activeRemoteUrl), file?.type?.takeIf { it.startsWith("video/") } ?: "video/*")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(intent)
                                            }
                                        }.onFailure {
                                            Toast.makeText(context, "未找到可用的视频播放器", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
