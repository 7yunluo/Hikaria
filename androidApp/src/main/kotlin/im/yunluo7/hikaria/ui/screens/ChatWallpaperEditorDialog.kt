// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperStorage
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.data.MAX_WALLPAPER_IMAGE_SCALE
import im.yunluo7.hikaria.data.MIN_WALLPAPER_IMAGE_SCALE
import im.yunluo7.hikaria.data.WallpaperCropMath
import im.yunluo7.hikaria.data.effectiveWallpaperDimAlpha
import im.yunluo7.hikaria.data.normalizeWallpaperRotation
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.components.chatSenderNameColor
import im.yunluo7.hikaria.ui.media.OutgoingImageOptimizer
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.Locale

sealed interface WallpaperEditorSource {
    data class NewUri(val uri: Uri) : WallpaperEditorSource

    data class ExistingFile(
        val filePath: String,
        val initialScale: Float,
        val initialOffsetX: Float,
        val initialOffsetY: Float,
        val initialRotation: Int,
    ) : WallpaperEditorSource
}

data class WallpaperEditorExport(
    val croppedPath: String,
    val sourcePath: String,
    val scale: Float,
    val normOffsetX: Float,
    val normOffsetY: Float,
    val rotationDegrees: Int,
)

@Composable
fun ChatWallpaperEditorDialog(
    source: WallpaperEditorSource,
    wallpapersDir: File,
    scopeTag: String,
    previewDimAlpha: Float,
    previewDimInDarkMode: Boolean,
    previewFontSizeSp: Float,
    onDismiss: () -> Unit,
    onConfirm: (WallpaperEditorExport) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val chatColors = LocalChatColors.current

    var originalBitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    var displayBitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    val trackedBitmaps = remember(source) { mutableListOf<Bitmap>() }
    var loadError by remember(source) { mutableStateOf<String?>(null) }
    var isExporting by remember(source) { mutableStateOf(false) }

    val initialScale = when (source) {
        is WallpaperEditorSource.NewUri -> MIN_WALLPAPER_IMAGE_SCALE
        is WallpaperEditorSource.ExistingFile -> source.initialScale.coerceIn(
            MIN_WALLPAPER_IMAGE_SCALE,
            MAX_WALLPAPER_IMAGE_SCALE,
        )
    }
    val initialRotation = when (source) {
        is WallpaperEditorSource.NewUri -> 0
        is WallpaperEditorSource.ExistingFile -> normalizeWallpaperRotation(source.initialRotation)
    }

    var userScale by remember(source) { mutableFloatStateOf(initialScale) }
    var offsetX by remember(source) { mutableFloatStateOf(0f) }
    var offsetY by remember(source) { mutableFloatStateOf(0f) }
    var rotationDegrees by remember(source) { mutableIntStateOf(initialRotation) }
    var appliedInitialNormalizedOffsets by remember(source) { mutableStateOf(source is WallpaperEditorSource.NewUri) }
    var showPreviewBubbles by remember(source) { mutableStateOf(true) }

    var latestViewportW by remember { mutableFloatStateOf(0f) }
    var latestViewportH by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(source) {
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            when (source) {
                is WallpaperEditorSource.NewUri -> {
                    OutgoingImageOptimizer.decodeEditableBitmap(context, source.uri, maxEdgePx = 2560)
                }

                is WallpaperEditorSource.ExistingFile -> {
                    OutgoingImageOptimizer.decodeEditableBitmapFromFile(File(source.filePath), maxEdgePx = 2560)
                }
            }
        }
        decoded.onSuccess { rawBmp ->
            trackedBitmaps.add(rawBmp)
            val rotated = if (initialRotation != 0) {
                withContext(Dispatchers.IO) {
                    OutgoingImageOptimizer.rotateBitmap(rawBmp, initialRotation)
                }.also { if (it !== rawBmp) trackedBitmaps.add(it) }
            } else {
                rawBmp
            }
            originalBitmap = rawBmp
            displayBitmap = rotated
            userScale = initialScale
            rotationDegrees = initialRotation
            offsetX = 0f
            offsetY = 0f
            appliedInitialNormalizedOffsets = source is WallpaperEditorSource.NewUri
        }.onFailure { err ->
            loadError = err.message ?: "无法加载图片"
        }
    }

    DisposableEffect(source) {
        onDispose {
            originalBitmap = null
            displayBitmap = null
            trackedBitmaps.forEach { if (!it.isRecycled) it.recycle() }
            trackedBitmaps.clear()
        }
    }

    val previewScrimAlpha = remember(previewDimAlpha, previewDimInDarkMode, chatColors.isDark) {
        effectiveWallpaperDimAlpha(
            wallpaper = ChatWallpaper(
                type = ChatWallpaperType.IMAGE,
                dimAlpha = previewDimAlpha,
                dimInDarkMode = previewDimInDarkMode,
            ),
            isDarkTheme = chatColors.isDark,
        )
    }

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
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
                .background(Color.Black),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val viewportW = constraints.maxWidth.toFloat()
                val viewportH = constraints.maxHeight.toFloat()
                latestViewportW = viewportW
                latestViewportH = viewportH

                val activeBitmap = displayBitmap
                if (activeBitmap != null && viewportW > 0f && viewportH > 0f) {
                    val bmpW = activeBitmap.width.toFloat().coerceAtLeast(1f)
                    val bmpH = activeBitmap.height.toFloat().coerceAtLeast(1f)

                    LaunchedEffect(activeBitmap, viewportW, viewportH, appliedInitialNormalizedOffsets) {
                        if (!appliedInitialNormalizedOffsets && source is WallpaperEditorSource.ExistingFile) {
                            val (restoredX, restoredY) = WallpaperCropMath.denormalizeOffsets(
                                normX = source.initialOffsetX,
                                normY = source.initialOffsetY,
                                bmpW = bmpW,
                                bmpH = bmpH,
                                viewportW = viewportW,
                                viewportH = viewportH,
                                userScale = userScale,
                            )
                            offsetX = restoredX
                            offsetY = restoredY
                            appliedInitialNormalizedOffsets = true
                        } else {
                            val (clampedX, clampedY) = WallpaperCropMath.clampOffsets(
                                offsetX = offsetX,
                                offsetY = offsetY,
                                bmpW = bmpW,
                                bmpH = bmpH,
                                viewportW = viewportW,
                                viewportH = viewportH,
                                userScale = userScale,
                            )
                            offsetX = clampedX
                            offsetY = clampedY
                        }
                    }

                    val baseScale = WallpaperCropMath.baseCoverScale(bmpW, bmpH, viewportW, viewportH)
                    val totalScale = baseScale * userScale
                    val bmpWidthDp = with(density) { bmpW.toDp() }
                    val bmpHeightDp = with(density) { bmpH.toDp() }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeBitmap, viewportW, viewportH) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val (nextScale, nextX, nextY) = WallpaperCropMath.applyTransformGesture(
                                        oldScale = userScale,
                                        zoomChange = zoom,
                                        panX = pan.x,
                                        panY = pan.y,
                                        centroidX = centroid.x,
                                        centroidY = centroid.y,
                                        offsetX = offsetX,
                                        offsetY = offsetY,
                                        bmpW = bmpW,
                                        bmpH = bmpH,
                                        viewportW = viewportW,
                                        viewportH = viewportH,
                                    )
                                    userScale = nextScale
                                    offsetX = nextX
                                    offsetY = nextY
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "聊天背景编辑预览",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredSize(bmpWidthDp, bmpHeightDp)
                                .graphicsLayer {
                                    scaleX = totalScale
                                    scaleY = totalScale
                                    translationX = offsetX
                                    translationY = offsetY
                                },
                        )
                        if (previewScrimAlpha > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = previewScrimAlpha)),
                            )
                        }
                        if (showPreviewBubbles) {
                            WallpaperEditorSampleBubbles(
                                fontSizeSp = previewFontSizeSp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 16.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        text = loadError ?: "正在加载图片…",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                    )
                }
            }

            // Top floating toolbar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.68f),
                                Color.Black.copy(alpha = 0.34f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "调整背景",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp, end = 8.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EditorTopChip(
                            label = "气泡",
                            active = showPreviewBubbles,
                            enabled = displayBitmap != null && !isExporting,
                            onClick = { showPreviewBubbles = !showPreviewBubbles },
                        )
                        EditorTopChip(
                            label = "旋转",
                            active = false,
                            enabled = displayBitmap != null && !isExporting,
                            onClick = {
                                val current = displayBitmap ?: return@EditorTopChip
                                val rotated = OutgoingImageOptimizer.rotateBitmap90(current)
                                if (rotated !== current) trackedBitmaps.add(rotated)
                                displayBitmap = rotated
                                rotationDegrees = normalizeWallpaperRotation(rotationDegrees + 90)
                                userScale = MIN_WALLPAPER_IMAGE_SCALE
                                offsetX = 0f
                                offsetY = 0f
                            },
                        )
                        EditorTopChip(
                            label = "重置",
                            active = false,
                            enabled = displayBitmap != null && !isExporting,
                            onClick = {
                                val raw = originalBitmap
                                if (raw != null && rotationDegrees != 0) {
                                    displayBitmap = raw
                                    rotationDegrees = 0
                                }
                                userScale = MIN_WALLPAPER_IMAGE_SCALE
                                offsetX = 0f
                                offsetY = 0f
                            },
                        )
                    }
                }
            }

            // Bottom floating zoom & confirm bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.86f),
                            ),
                        ),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (displayBitmap != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "缩放",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f×", userScale),
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Slider(
                            value = userScale,
                            onValueChange = { nextScale ->
                                val active = displayBitmap ?: return@Slider
                                val safeNext = nextScale.coerceIn(
                                    MIN_WALLPAPER_IMAGE_SCALE,
                                    MAX_WALLPAPER_IMAGE_SCALE,
                                )
                                val (nextX, nextY) = WallpaperCropMath.zoomAroundViewportCenter(
                                    oldScale = userScale,
                                    newScale = safeNext,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                    bmpW = active.width.toFloat().coerceAtLeast(1f),
                                    bmpH = active.height.toFloat().coerceAtLeast(1f),
                                    viewportW = latestViewportW,
                                    viewportH = latestViewportH,
                                )
                                userScale = safeNext
                                offsetX = nextX
                                offsetY = nextY
                            },
                            valueRange = MIN_WALLPAPER_IMAGE_SCALE..MAX_WALLPAPER_IMAGE_SCALE,
                            colors = SliderDefaults.sliderColors(
                                thumbColor = Color.White,
                                foregroundColor = MiuixTheme.colorScheme.primary,
                                backgroundColor = Color.White.copy(alpha = 0.24f),
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        text = "取消",
                        enabled = !isExporting,
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = Color.White.copy(alpha = 0.88f),
                            disabledColor = Color.Transparent,
                            disabledTextColor = Color.White.copy(alpha = 0.4f),
                        ),
                        onClick = onDismiss,
                    )
                    Text(
                        text = "双指缩放 · 拖动调整位置",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                    TextButton(
                        text = if (isExporting) "保存中…" else "完成",
                        enabled = displayBitmap != null && originalBitmap != null && !isExporting,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = {
                            val active = displayBitmap ?: return@TextButton
                            val rawSource = originalBitmap ?: return@TextButton
                            val vpW = latestViewportW.takeIf { it > 0f } ?: return@TextButton
                            val vpH = latestViewportH.takeIf { it > 0f } ?: return@TextButton

                            val cropRect = WallpaperCropMath.computeCropRect(
                                bmpW = active.width,
                                bmpH = active.height,
                                viewportW = vpW,
                                viewportH = vpH,
                                userScale = userScale,
                                offsetX = offsetX,
                                offsetY = offsetY,
                            )
                            val (normX, normY) = WallpaperCropMath.normalizeOffsets(
                                offsetX = offsetX,
                                offsetY = offsetY,
                                bmpW = active.width.toFloat().coerceAtLeast(1f),
                                bmpH = active.height.toFloat().coerceAtLeast(1f),
                                viewportW = vpW,
                                viewportH = vpH,
                                userScale = userScale,
                            )
                            val existingSourcePath = (source as? WallpaperEditorSource.ExistingFile)?.filePath
                            val finalScale = userScale
                            val finalRotation = rotationDegrees

                            isExporting = true
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    ChatWallpaperStorage.cropAndSaveWallpaper(
                                        sourceBitmap = rawSource,
                                        displayBitmap = active,
                                        existingSourcePath = existingSourcePath,
                                        cropRect = cropRect,
                                        scopeTag = scopeTag,
                                        wallpapersDir = wallpapersDir,
                                    )
                                }
                                isExporting = false
                                if (saved != null) {
                                    onConfirm(
                                        WallpaperEditorExport(
                                            croppedPath = saved.first,
                                            sourcePath = saved.second,
                                            scale = finalScale,
                                            normOffsetX = normX,
                                            normOffsetY = normY,
                                            rotationDegrees = finalRotation,
                                        ),
                                    )
                                } else {
                                    Toast.makeText(context, "保存背景图片失败，请重试", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorTopChip(
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = when {
        !enabled -> Color.White.copy(alpha = 0.08f)
        active -> MiuixTheme.colorScheme.primary.copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    val contentColor = when {
        !enabled -> Color.White.copy(alpha = 0.4f)
        active -> MiuixTheme.colorScheme.onPrimary
        else -> Color.White
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun WallpaperEditorSampleBubbles(
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalChatColors.current
    val lineHeightSp = fontSizeSp * 1.4f
    val incomingShape = remember {
        ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false)
    }
    val outgoingShape = remember {
        ChatBubbleShape(isSelf = true, isTopNear = false, isBottomNear = false)
    }
    val hairlineBorderColor = if (!chatColors.isDark) Color.Black.copy(alpha = 0.06f) else null
    val previewSenderColor = remember(chatColors.isDark) {
        chatSenderNameColor(10001L, chatColors.isDark)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Start)
                .widthIn(max = 266.dp)
                .clip(incomingShape)
                .background(chatColors.otherBubble)
                .then(
                    if (hairlineBorderColor != null) {
                        Modifier.border(0.6.dp, hairlineBorderColor, incomingShape)
                    } else {
                        Modifier
                    },
                )
                .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "林清",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = previewSenderColor,
            )
            Text(
                text = "拖动或双指缩放，把画面调到最舒服的位置",
                fontSize = fontSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                color = chatColors.onOtherBubble,
            )
            Text(
                text = "17:22",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = chatColors.onOtherBubble.copy(alpha = 0.52f),
                modifier = Modifier.align(Alignment.End),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.End)
                .widthIn(max = 266.dp)
                .clip(outgoingShape)
                .background(chatColors.myBubble)
                .then(
                    if (hairlineBorderColor != null) {
                        Modifier.border(0.6.dp, hairlineBorderColor, outgoingShape)
                    } else {
                        Modifier
                    },
                )
                .padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "点击完成后会自动保存并立即生效！",
                fontSize = fontSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                color = chatColors.onMyBubble,
            )
            Text(
                text = "17:22",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = chatColors.onMyBubble.copy(alpha = 0.52f),
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
