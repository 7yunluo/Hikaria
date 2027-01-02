// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.ui.media.OutgoingImageOptimizer
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import kotlin.math.roundToInt

@Composable
fun AvatarCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var originalBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var rotationDegrees by remember(uri) { mutableIntStateOf(0) }
    var loadError by remember(uri) { mutableStateOf<String?>(null) }
    var isExporting by remember(uri) { mutableStateOf(false) }

    var userScale by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(uri) {
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            OutgoingImageOptimizer.decodeEditableBitmap(context, uri)
        }
        decoded.onSuccess { bmp ->
            originalBitmap = bmp
            bitmap = bmp
            rotationDegrees = 0
            userScale = 1f
            offsetX = 0f
            offsetY = 0f
        }.onFailure { err ->
            loadError = err.message ?: "无法加载图片"
        }
    }

    DisposableEffect(uri) {
        onDispose {
            // Release Compose references without synchronous recycle() so RenderThread never draws a recycled Bitmap.
            bitmap = null
            originalBitmap = null
        }
    }

    var latestCropSizePx by remember { mutableFloatStateOf(0f) }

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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "裁剪头像",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        text = "旋转",
                        enabled = bitmap != null && !isExporting,
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = Color.White,
                            disabledColor = Color.Transparent,
                            disabledTextColor = Color.White.copy(alpha = 0.4f),
                        ),
                        onClick = {
                            val raw = originalBitmap ?: return@TextButton
                            val nextRot = (rotationDegrees + 90) % 360
                            val rotated = if (nextRot == 0) raw else OutgoingImageOptimizer.rotateBitmap(raw, nextRot)
                            rotationDegrees = nextRot
                            bitmap = rotated
                            userScale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                    )
                    TextButton(
                        text = "重置",
                        enabled = bitmap != null && !isExporting,
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = Color.White,
                            disabledColor = Color.Transparent,
                            disabledTextColor = Color.White.copy(alpha = 0.4f),
                        ),
                        onClick = {
                            userScale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val viewportW = constraints.maxWidth.toFloat()
                val viewportH = constraints.maxHeight.toFloat()
                val marginPx = with(density) { 48.dp.toPx() }
                val cropSizePx = (minOf(viewportW, viewportH) - marginPx).coerceAtLeast(1f)
                latestCropSizePx = cropSizePx

                val activeBitmap = bitmap
                if (activeBitmap != null) {
                    val bmpW = activeBitmap.width.toFloat().coerceAtLeast(1f)
                    val bmpH = activeBitmap.height.toFloat().coerceAtLeast(1f)
                    val baseScale = cropSizePx / minOf(bmpW, bmpH)
                    val totalScale = baseScale * userScale

                    val bmpWidthDp = with(density) { bmpW.toDp() }
                    val bmpHeightDp = with(density) { bmpH.toDp() }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeBitmap, cropSizePx) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val oldScale = userScale
                                    val nextScale = (oldScale * zoom).coerceIn(1f, 5f)
                                    val appliedZoom = nextScale / oldScale

                                    val cX = centroid.x - viewportW / 2f
                                    val cY = centroid.y - viewportH / 2f
                                    val nextTotalScale = baseScale * nextScale
                                    val maxOffsetX = ((bmpW * nextTotalScale - cropSizePx) / 2f).coerceAtLeast(0f)
                                    val maxOffsetY = ((bmpH * nextTotalScale - cropSizePx) / 2f).coerceAtLeast(0f)

                                    userScale = nextScale
                                    offsetX = ((offsetX - cX) * appliedZoom + cX + pan.x)
                                        .coerceIn(-maxOffsetX, maxOffsetX)
                                    offsetY = ((offsetY - cY) * appliedZoom + cY + pan.y)
                                        .coerceIn(-maxOffsetY, maxOffsetY)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "裁剪头像预览",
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

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val left = (size.width - cropSizePx) / 2f
                            val top = (size.height - cropSizePx) / 2f
                            val cropRect = Rect(left, top, left + cropSizePx, top + cropSizePx)

                            val scrimPath = Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(0f, 0f, size.width, size.height))
                                addOval(cropRect)
                            }
                            drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.65f))

                            drawOval(
                                color = Color.White.copy(alpha = 0.9f),
                                topLeft = Offset(left, top),
                                size = androidx.compose.ui.geometry.Size(cropSizePx, cropSizePx),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )

                            val gridColor = Color.White.copy(alpha = 0.22f)
                            val gridStroke = 0.75.dp.toPx()
                            val third = cropSizePx / 3f
                            for (i in 1..2) {
                                val x = left + third * i
                                val y = top + third * i
                                drawLine(
                                    color = gridColor,
                                    start = Offset(x, top + cropSizePx * 0.08f),
                                    end = Offset(x, top + cropSizePx * 0.92f),
                                    strokeWidth = gridStroke,
                                )
                                drawLine(
                                    color = gridColor,
                                    start = Offset(left + cropSizePx * 0.08f, y),
                                    end = Offset(left + cropSizePx * 0.92f, y),
                                    strokeWidth = gridStroke,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = loadError ?: "正在加载图片…",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    text = "取消",
                    enabled = !isExporting,
                    colors = ButtonDefaults.textButtonColors(
                        color = Color.Transparent,
                        textColor = Color.White.copy(alpha = 0.85f),
                        disabledColor = Color.Transparent,
                        disabledTextColor = Color.White.copy(alpha = 0.4f),
                    ),
                    onClick = onDismiss,
                )
                Text(
                    text = "双指缩放 · 拖动调整位置",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
                TextButton(
                    text = if (isExporting) "处理中…" else "完成",
                    enabled = bitmap != null && !isExporting,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val active = bitmap ?: return@TextButton
                        val cropSizePx = latestCropSizePx.takeIf { it > 0f } ?: return@TextButton
                        val bmpW = active.width.toFloat().coerceAtLeast(1f)
                        val bmpH = active.height.toFloat().coerceAtLeast(1f)
                        val baseScale = cropSizePx / minOf(bmpW, bmpH)
                        val totalScale = baseScale * userScale
                        val srcLeft = (bmpW / 2f + (-cropSizePx / 2f - offsetX) / totalScale).roundToInt()
                        val srcTop = (bmpH / 2f + (-cropSizePx / 2f - offsetY) / totalScale).roundToInt()
                        val srcSize = (cropSizePx / totalScale).roundToInt().coerceAtLeast(1)

                        isExporting = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                OutgoingImageOptimizer.cropAndEncodeAvatar(active, srcLeft, srcTop, srcSize)
                            }
                            isExporting = false
                            result.onSuccess(onConfirm).onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "裁剪头像失败",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                )
            }
        }
    }
}
