// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.horizontalScrollbar
import im.yunluo7.hikaria.ui.media.CropAspectPreset
import im.yunluo7.hikaria.ui.media.CropHandle
import im.yunluo7.hikaria.ui.media.EditedImageExportResult
import im.yunluo7.hikaria.ui.media.NormalizedPoint
import im.yunluo7.hikaria.ui.media.NormalizedRect
import im.yunluo7.hikaria.ui.media.PhotoAdjustTool
import im.yunluo7.hikaria.ui.media.PhotoAdjustmentState
import im.yunluo7.hikaria.ui.media.PhotoBrushType
import im.yunluo7.hikaria.ui.media.PhotoCropState
import im.yunluo7.hikaria.ui.media.PhotoEditState
import im.yunluo7.hikaria.ui.media.PhotoEditorMath
import im.yunluo7.hikaria.ui.media.PhotoEditorRenderer
import im.yunluo7.hikaria.ui.media.PhotoEditorTab
import im.yunluo7.hikaria.ui.media.PhotoEditorUndoStack
import im.yunluo7.hikaria.ui.media.PhotoFilterPreset
import im.yunluo7.hikaria.ui.media.PhotoShapeEntity
import im.yunluo7.hikaria.ui.media.PhotoShapeType
import im.yunluo7.hikaria.ui.media.PhotoStroke
import im.yunluo7.hikaria.ui.media.PhotoTextAlign
import im.yunluo7.hikaria.ui.media.PhotoTextEntity
import im.yunluo7.hikaria.ui.media.PhotoTextFont
import im.yunluo7.hikaria.ui.media.PhotoTextStyle
import im.yunluo7.hikaria.ui.media.PHOTO_EDITOR_PALETTE
import im.yunluo7.hikaria.ui.media.fillAndroidMatrix
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val EditorBgColor = Color(0xFF0A0B0F)
private val EditorPanelBg = Color(0xFF14161D)
private val EditorChipBg = Color(0xFF21242F)
private val EditorSnapGuideColor = Color(0xFF4DA3FF).copy(alpha = 0.75f)
private val EditorSnapGuideEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
private val EditorMirrorDashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
private val EditorComparePaint = android.graphics.Paint(
    android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG,
)
private val EditorCropScrimColor = Color.Black.copy(alpha = 0.58f)
private val EditorCropGridColor = Color.White.copy(alpha = 0.42f)
private val EditorCropBorderColor = Color.White.copy(alpha = 0.9f)
private val EditorRounded10Shape = RoundedCornerShape(10.dp)
private val EditorRounded14Shape = RoundedCornerShape(14.dp)
private val EditorAdjustKnobXs = floatArrayOf(0.24f, 0.5f, 0.76f)
private val EditorAdjustKnobYs = floatArrayOf(0.36f, 0.68f, 0.45f)

@Composable
fun PhotoEditorDialog(
    sourceUri: Uri,
    isGif: Boolean = false,
    sendOriginal: Boolean = false,
    initialEditState: PhotoEditState = PhotoEditState(),
    initialTab: PhotoEditorTab = PhotoEditorTab.CROP,
    onConfirm: (EditedImageExportResult?, PhotoEditState) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val undoStack = remember(sourceUri) { PhotoEditorUndoStack(initialEditState) }
    var editState by remember(sourceUri) { mutableStateOf(initialEditState) }
    var activeTab by remember(sourceUri) { mutableStateOf(initialTab) }

    var sourceBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var pixelAdjustedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var blurredBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var mosaicBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceUri) { mutableStateOf<String?>(null) }
    var isExporting by remember(sourceUri) { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }

    // Draw state
    var nextEntityId by remember(sourceUri) { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedBrush by remember { mutableStateOf(PhotoBrushType.PEN) }
    var brushColor by remember { mutableStateOf(PHOTO_EDITOR_PALETTE.first()) }
    var brushWidthFraction by remember { mutableFloatStateOf(0.014f) }
    var activeStroke by remember { mutableStateOf<PhotoStroke?>(null) }
    var activeStrokeRevision by remember { mutableIntStateOf(0) }
    var isShapeSubMode by remember { mutableStateOf(false) }
    var selectedShapeType by remember { mutableStateOf(PhotoShapeType.RECTANGLE) }
    var shapeFilled by remember { mutableStateOf(false) }
    var selectedShapeId by remember { mutableStateOf<Long?>(null) }
    var isEyedropperActive by remember { mutableStateOf(false) }
    var eyedropperPreviewColor by remember { mutableStateOf<Int?>(null) }
    var eyedropperTouchPos by remember { mutableStateOf<Offset?>(null) }

    // Text state
    var selectedTextId by remember { mutableStateOf<Long?>(null) }
    var editingTextEntity by remember { mutableStateOf<PhotoTextEntity?>(null) }
    var defaultTextColor by remember { mutableStateOf(0xFFFFFFFF.toInt()) }
    var defaultTextStyle by remember { mutableStateOf(PhotoTextStyle.OUTLINE) }
    var defaultTextAlign by remember { mutableStateOf(PhotoTextAlign.CENTER) }
    var defaultTextFont by remember { mutableStateOf(PhotoTextFont.SANS) }
    var snapGuidesActive by remember { mutableStateOf(false) }

    // Adjust state
    var selectedAdjustTool by remember { mutableStateOf(PhotoAdjustTool.ENHANCE) }
    var activeAdjustDragBaseState by remember { mutableStateOf<PhotoAdjustmentState?>(null) }

    // Crop interaction transient state (committed to undoStack on gesture end)
    var transientCrop by remember { mutableStateOf<PhotoCropState?>(null) }

    fun commitEditState(next: PhotoEditState) {
        editState = undoStack.push(next)
    }

    fun performUndo() {
        if (!undoStack.canUndo) return
        editState = undoStack.undo()
        if (selectedShapeId != null && editState.shapes.none { it.id == selectedShapeId }) {
            selectedShapeId = null
        }
        if (selectedTextId != null && editState.texts.none { it.id == selectedTextId }) {
            selectedTextId = null
        }
    }

    fun performRedo() {
        if (!undoStack.canRedo) return
        editState = undoStack.redo()
    }

    fun attemptDismiss() {
        if (isExporting) return
        if (editingTextEntity != null) {
            editingTextEntity = null
            return
        }
        if (editState != initialEditState) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(sourceUri) {
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            PhotoEditorRenderer.decodeEditorBitmap(context, sourceUri, maxEdgePx = 1440)
        }
        decoded.onSuccess { bmp ->
            sourceBitmap = bmp
            pixelAdjustedBitmap = bmp
        }.onFailure { err ->
            loadError = err.message ?: "无法加载图片"
        }
    }

    // Lazily create blur/mosaic caches when selected or already in strokes, and drop references
    // cleanly (without synchronous recycle) once unused so GC reclaims native memory safely.
    val hasBlurStroke = remember(editState.strokes) {
        editState.strokes.any { it.brushType == PhotoBrushType.BLUR }
    }
    val hasMosaicStroke = remember(editState.strokes) {
        editState.strokes.any { it.brushType == PhotoBrushType.MOSAIC }
    }
    val needsBlurCache = (activeTab == PhotoEditorTab.DRAW && !isShapeSubMode && selectedBrush == PhotoBrushType.BLUR) ||
        hasBlurStroke ||
        activeStroke?.brushType == PhotoBrushType.BLUR
    val needsMosaicCache = (activeTab == PhotoEditorTab.DRAW && !isShapeSubMode && selectedBrush == PhotoBrushType.MOSAIC) ||
        hasMosaicStroke ||
        activeStroke?.brushType == PhotoBrushType.MOSAIC

    LaunchedEffect(sourceBitmap, needsBlurCache) {
        if (!needsBlurCache) {
            if (blurredBitmap != null) {
                blurredBitmap = null
                PhotoEditorRenderer.clearPreviewScratch(removeThreadLocal = false)
            }
            return@LaunchedEffect
        }
        val base = sourceBitmap ?: return@LaunchedEffect
        if (blurredBitmap == null) {
            val blurred = withContext(Dispatchers.Default) {
                PhotoEditorRenderer.createBlurredBitmap(base)
            }
            blurredBitmap = blurred
        }
    }

    LaunchedEffect(sourceBitmap, needsMosaicCache) {
        if (!needsMosaicCache) {
            if (mosaicBitmap != null) {
                mosaicBitmap = null
                PhotoEditorRenderer.clearPreviewScratch(removeThreadLocal = false)
            }
            return@LaunchedEffect
        }
        val base = sourceBitmap ?: return@LaunchedEffect
        if (mosaicBitmap == null) {
            val mosaic = withContext(Dispatchers.Default) {
                PhotoEditorRenderer.createMosaicBitmap(base)
            }
            mosaicBitmap = mosaic
        }
    }

    // Debounced pixel-pass (Highlights / Shadows / Sharpen) for smooth 60fps UI
    val highlights = editState.adjustments.highlights
    val shadows = editState.adjustments.shadows
    val sharpen = editState.adjustments.sharpen
    LaunchedEffect(sourceBitmap, highlights, shadows, sharpen) {
        val base = sourceBitmap ?: return@LaunchedEffect
        if (!editState.adjustments.needsPixelPass) {
            pixelAdjustedBitmap = base
            return@LaunchedEffect
        }
        delay(35L)
        val processed = withContext(Dispatchers.Default) {
            PhotoEditorRenderer.applyPixelAdjustments(base, editState.adjustments)
        }
        pixelAdjustedBitmap = processed
    }

    DisposableEffect(sourceUri) {
        onDispose {
            sourceBitmap = null
            pixelAdjustedBitmap = null
            blurredBitmap = null
            mosaicBitmap = null
            PhotoEditorRenderer.clearPreviewScratch(removeThreadLocal = true)
        }
    }

    Dialog(
        onDismissRequest = { attemptDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogSystemBarAppearance(
            darkStatusBar = true,
            darkNavigationBar = true,
        )

        BackHandler(enabled = !isExporting) {
            attemptDismiss()
        }

        val effectiveCrop = transientCrop ?: editState.crop
        val effectiveEditState = if (transientCrop != null) editState.copy(crop = effectiveCrop) else editState

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(EditorBgColor)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top toolbar: Undo, Redo, Info/GIF warning, Compare, Reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EditorTopActionButton(
                        enabled = undoStack.canUndo && !isExporting,
                        onClick = { performUndo() },
                    ) { tint ->
                        UndoIcon(tint = tint, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    EditorTopActionButton(
                        enabled = undoStack.canRedo && !isExporting,
                        onClick = { performRedo() },
                    ) { tint ->
                        RedoIcon(tint = tint, modifier = Modifier.size(20.dp))
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = sourceBitmap
                        when {
                            isGif -> {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFD166).copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "GIF 编辑后将发送静态图",
                                        fontSize = 11.sp,
                                        color = Color(0xFFFFD166),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            activeTab == PhotoEditorTab.CROP && bmp != null -> {
                                val maxEdge = if (sendOriginal) 4096 else OutgoingMediaPolicy.MAX_IMAGE_EDGE_PX
                                val (outW, outH) = PhotoEditorMath.computeOutputDimensions(
                                    srcW = bmp.width,
                                    srcH = bmp.height,
                                    crop = effectiveCrop,
                                    maxEdgePx = maxEdge,
                                )
                                Text(
                                    text = "$outW × $outH",
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.68f),
                                )
                            }
                        }
                    }

                    if (effectiveEditState.hasEdits) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isComparingOriginal) MiuixTheme.colorScheme.primary.copy(alpha = 0.28f)
                                    else Color.White.copy(alpha = 0.12f),
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        isComparingOriginal = true
                                        try {
                                            do {
                                                val event = awaitPointerEvent()
                                            } while (event.changes.any { it.pressed })
                                        } finally {
                                            isComparingOriginal = false
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "对比",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable(enabled = !isExporting) {
                                    transientCrop = null
                                    selectedShapeId = null
                                    selectedTextId = null
                                    commitEditState(PhotoEditState())
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "重置",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFFF7B7B),
                            )
                        }
                    }
                }

                // Main Editor Stage
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    val activePreviewBmp = pixelAdjustedBitmap ?: sourceBitmap
                    val rawBmp = sourceBitmap
                    if (loadError != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = loadError.orEmpty(),
                                fontSize = 14.sp,
                                color = Color(0xFFFF7B7B),
                            )
                            TextButton(
                                text = "关闭",
                                onClick = onDismiss,
                                colors = ButtonDefaults.textButtonColors(
                                    color = EditorChipBg,
                                    textColor = Color.White,
                                ),
                            )
                        }
                    } else if (activePreviewBmp == null || rawBmp == null) {
                        Text(
                            text = "正在载入图片…",
                            fontSize = 13.5.sp,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    } else {
                        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val srcW = activePreviewBmp.width.toFloat().coerceAtLeast(1f)
                        val srcH = activePreviewBmp.height.toFloat().coerceAtLeast(1f)
                        val (orientedW, orientedH) = PhotoEditorMath.computeOrientedSize(
                            srcW = srcW,
                            srcH = srcH,
                            rotationSteps90 = effectiveCrop.normalizedSteps90,
                        )
                        val stageAspect = if (isComparingOriginal) {
                            srcW / srcH
                        } else if (activeTab == PhotoEditorTab.CROP) {
                            orientedW / orientedH
                        } else {
                            (orientedW * effectiveCrop.cropRect.width) /
                                (orientedH * effectiveCrop.cropRect.height).coerceAtLeast(1f)
                        }

                        val (drawW, drawH) = remember(stageW, stageH, stageAspect) {
                            if (stageW / stageH > stageAspect) {
                                val h = stageH
                                val w = h * stageAspect
                                w to h
                            } else {
                                val w = stageW
                                val h = w / stageAspect.coerceAtLeast(0.05f)
                                w to h
                            }
                        }
                        val drawLeft = (stageW - drawW) * 0.5f
                        val drawTop = (stageH - drawH) * 0.5f

                        val latestEditState by rememberUpdatedState(effectiveEditState)
                        val latestActiveTab by rememberUpdatedState(activeTab)
                        val latestBrush by rememberUpdatedState(selectedBrush)
                        val latestBrushColor by rememberUpdatedState(brushColor)
                        val latestBrushWidth by rememberUpdatedState(brushWidthFraction)
                        val latestIsShapeMode by rememberUpdatedState(isShapeSubMode)
                        val latestSelectedShapeId by rememberUpdatedState(selectedShapeId)
                        val latestSelectedTextId by rememberUpdatedState(selectedTextId)
                        val latestIsEyedropper by rememberUpdatedState(isEyedropperActive)
                        val latestDrawW by rememberUpdatedState(drawW)
                        val latestDrawH by rememberUpdatedState(drawH)
                        val latestDrawLeft by rememberUpdatedState(drawLeft)
                        val latestDrawTop by rememberUpdatedState(drawTop)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(
                                    activePreviewBmp,
                                    activeTab,
                                    isShapeSubMode,
                                    isEyedropperActive,
                                    isComparingOriginal,
                                ) {
                                    if (isComparingOriginal || latestActiveTab == PhotoEditorTab.CROP ||
                                        latestActiveTab == PhotoEditorTab.ADJUST
                                    ) {
                                        return@pointerInput
                                    }

                                    // DRAW / TEXT gestures
                                    awaitEachGesture {
                                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                                        val localX = firstDown.position.x - latestDrawLeft
                                        val localY = firstDown.position.y - latestDrawTop
                                        val dW = latestDrawW.coerceAtLeast(1f)
                                        val dH = latestDrawH.coerceAtLeast(1f)
                                        val sW = activePreviewBmp.width.toFloat().coerceAtLeast(1f)
                                        val sH = activePreviewBmp.height.toFloat().coerceAtLeast(1f)
                                        val currentEdit = latestEditState
                                        val transform = PhotoEditorMath.buildSourceToOutputTransform(
                                            srcW = sW,
                                            srcH = sH,
                                            crop = currentEdit.crop,
                                            dstW = dW,
                                            dstH = dH,
                                            applyCrop = true,
                                        )
                                        val inverse = transform.invert() ?: return@awaitEachGesture

                                        if (latestActiveTab == PhotoEditorTab.DRAW && latestIsEyedropper) {
                                            fun sampleColorAt(pos: Offset): Int? {
                                                val lx = (pos.x - latestDrawLeft).coerceIn(0f, dW - 1f)
                                                val ly = (pos.y - latestDrawTop).coerceIn(0f, dH - 1f)
                                                val sx = inverse.mapX(lx, ly)
                                                val sy = inverse.mapY(lx, ly)
                                                val px = sx.roundToInt().coerceIn(0, activePreviewBmp.width - 1)
                                                val py = sy.roundToInt().coerceIn(0, activePreviewBmp.height - 1)
                                                return activePreviewBmp.getPixel(px, py)
                                            }
                                            eyedropperTouchPos = firstDown.position
                                            eyedropperPreviewColor = sampleColorAt(firstDown.position)
                                            firstDown.consume()
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == firstDown.id }
                                                    ?: event.changes.firstOrNull()
                                                    ?: break
                                                if (!change.pressed) break
                                                eyedropperTouchPos = change.position
                                                eyedropperPreviewColor = sampleColorAt(change.position)
                                                change.consume()
                                            }
                                            eyedropperPreviewColor?.let { picked ->
                                                brushColor = picked
                                                selectedShapeId?.let { selId ->
                                                    commitEditState(
                                                        latestEditState.copy(
                                                            shapes = latestEditState.shapes.map {
                                                                if (it.id == selId) it.copy(colorArgb = picked) else it
                                                            },
                                                        ),
                                                    )
                                                }
                                            }
                                            isEyedropperActive = false
                                            eyedropperPreviewColor = null
                                            eyedropperTouchPos = null
                                            return@awaitEachGesture
                                        }

                                        if (latestActiveTab == PhotoEditorTab.DRAW && !latestIsShapeMode) {
                                            // Freehand stroke drawing: mutate backing ArrayList in-place during drag
                                            // and bump activeStrokeRevision (read in Draw phase) to avoid O(N^2) copies.
                                            val clampedX0 = localX.coerceIn(0f, dW)
                                            val clampedY0 = localY.coerceIn(0f, dH)
                                            val sx0 = inverse.mapX(clampedX0, clampedY0)
                                            val sy0 = inverse.mapY(clampedX0, clampedY0)
                                            val pts = ArrayList<NormalizedPoint>(64).apply {
                                                add(
                                                    NormalizedPoint(
                                                        (sx0 / sW).coerceIn(0f, 1f),
                                                        (sy0 / sH).coerceIn(0f, 1f),
                                                    ),
                                                )
                                            }
                                            val strokeId = nextEntityId++
                                            val liveStroke = PhotoStroke(
                                                id = strokeId,
                                                brushType = latestBrush,
                                                colorArgb = latestBrushColor,
                                                widthFraction = latestBrushWidth,
                                                points = pts,
                                            )
                                            activeStroke = liveStroke
                                            activeStrokeRevision++
                                            firstDown.consume()

                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val activeChange = event.changes.firstOrNull { it.id == firstDown.id }
                                                        ?: event.changes.firstOrNull()
                                                        ?: break
                                                    if (!activeChange.pressed) break
                                                    val lx = (activeChange.position.x - latestDrawLeft).coerceIn(0f, dW)
                                                    val ly = (activeChange.position.y - latestDrawTop).coerceIn(0f, dH)
                                                    val sx = inverse.mapX(lx, ly)
                                                    val sy = inverse.mapY(lx, ly)
                                                    val nx = (sx / sW).coerceIn(0f, 1f)
                                                    val ny = (sy / sH).coerceIn(0f, 1f)
                                                    val prev = pts[pts.lastIndex]
                                                    if (hypot(nx - prev.x, ny - prev.y) >= 0.002f) {
                                                        pts.add(NormalizedPoint(nx, ny))
                                                        activeStrokeRevision++
                                                    }
                                                    activeChange.consume()
                                                }
                                            } finally {
                                                activeStroke = null
                                            }
                                            if (pts.isNotEmpty()) {
                                                val finished = liveStroke.copy(points = pts.toList())
                                                commitEditState(
                                                    latestEditState.copy(
                                                        strokes = latestEditState.strokes + finished,
                                                    ),
                                                )
                                            }
                                            return@awaitEachGesture
                                        }

                                        // Entity hit-testing & manipulation (Shapes in DRAW shape sub-mode, or Texts in TEXT tab)
                                        val minSrcEdge = min(sW, sH)
                                        val avgScale = transform.averageScale().coerceAtLeast(0.01f)
                                        val hitSlop = with(density) { 24.dp.toPx() }

                                        if (latestActiveTab == PhotoEditorTab.DRAW && latestIsShapeMode) {
                                            val hitShape = currentEdit.shapes.lastOrNull { shape ->
                                                val (cx, cy) = transform.mapPoint(shape.centerX * sW, shape.centerY * sH)
                                                val halfW = (shape.widthFraction * minSrcEdge * avgScale * 0.5f) + hitSlop
                                                val halfH = (shape.heightFraction * minSrcEdge * avgScale * 0.5f) + hitSlop
                                                abs(localX - cx) <= halfW && abs(localY - cy) <= halfH
                                            } ?: run {
                                                selectedShapeId = null
                                                return@awaitEachGesture
                                            }
                                            selectedShapeId = hitShape.id
                                            firstDown.consume()
                                            var workingShape: PhotoShapeEntity = hitShape
                                            var hasMoved = false

                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.none { it.pressed }) break
                                                val pan = event.calculatePan()
                                                val zoom = event.calculateZoom()
                                                val rot = event.calculateRotation()
                                                if (pan != Offset.Zero || abs(zoom - 1f) > 0.002f || abs(rot) > 0.1f) {
                                                    hasMoved = true
                                                    val (curOutX, curOutY) = transform.mapPoint(
                                                        workingShape.centerX * sW,
                                                        workingShape.centerY * sH,
                                                    )
                                                    val (nextSrcX, nextSrcY) = inverse.mapPoint(
                                                        (curOutX + pan.x).coerceIn(0f, dW),
                                                        (curOutY + pan.y).coerceIn(0f, dH),
                                                    )
                                                    workingShape = workingShape.copy(
                                                        centerX = (nextSrcX / sW).coerceIn(0.02f, 0.98f),
                                                        centerY = (nextSrcY / sH).coerceIn(0.02f, 0.98f),
                                                        widthFraction = (workingShape.widthFraction * zoom).coerceIn(0.06f, 1.4f),
                                                        heightFraction = (workingShape.heightFraction * zoom).coerceIn(0.06f, 1.4f),
                                                        rotationDegrees = workingShape.rotationDegrees + rot,
                                                    )
                                                    editState = latestEditState.copy(
                                                        shapes = latestEditState.shapes.map {
                                                            if (it.id == workingShape.id) workingShape else it
                                                        },
                                                    )
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                            if (hasMoved) {
                                                commitEditState(editState)
                                            }
                                            return@awaitEachGesture
                                        }

                                        if (latestActiveTab == PhotoEditorTab.TEXT) {
                                            val hitText = currentEdit.texts.lastOrNull { entity ->
                                                val (cx, cy) = transform.mapPoint(entity.centerX * sW, entity.centerY * sH)
                                                val estHalfW = (minSrcEdge * 0.064f * avgScale * entity.scale *
                                                    max(3f, entity.text.length * 0.45f)) + hitSlop
                                                val estHalfH = (minSrcEdge * 0.064f * avgScale * entity.scale *
                                                    max(1, entity.text.count { it == '\n' } + 1) * 0.9f) + hitSlop
                                                abs(localX - cx) <= estHalfW && abs(localY - cy) <= estHalfH
                                            } ?: run {
                                                selectedTextId = null
                                                return@awaitEachGesture
                                            }
                                            val wasAlreadySelected = latestSelectedTextId == hitText.id
                                            selectedTextId = hitText.id
                                            firstDown.consume()

                                            var workingText: PhotoTextEntity = hitText
                                            var totalDragPx = 0f
                                            var hasChanged = false
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.none { it.pressed }) break
                                                val pan = event.calculatePan()
                                                val zoom = event.calculateZoom()
                                                val rot = event.calculateRotation()
                                                totalDragPx += hypot(pan.x, pan.y)
                                                if (totalDragPx > 6f || abs(zoom - 1f) > 0.002f || abs(rot) > 0.1f) {
                                                    hasChanged = true
                                                    val (curOutX, curOutY) = transform.mapPoint(
                                                        workingText.centerX * sW,
                                                        workingText.centerY * sH,
                                                    )
                                                    val (rawSrcX, rawSrcY) = inverse.mapPoint(
                                                        (curOutX + pan.x).coerceIn(0f, dW),
                                                        (curOutY + pan.y).coerceIn(0f, dH),
                                                    )
                                                    var nx = (rawSrcX / sW).coerceIn(0.03f, 0.97f)
                                                    var ny = (rawSrcY / sH).coerceIn(0.03f, 0.97f)
                                                    // Gentle center snap in output coordinates
                                                    val outCenterX = curOutX + pan.x
                                                    val outCenterY = curOutY + pan.y
                                                    val snapX = abs(outCenterX - dW * 0.5f) < dW * 0.025f
                                                    val snapY = abs(outCenterY - dH * 0.5f) < dH * 0.025f
                                                    snapGuidesActive = snapX || snapY
                                                    if (snapX || snapY) {
                                                        val (snappedSx, snappedSy) = inverse.mapPoint(
                                                            if (snapX) dW * 0.5f else outCenterX.coerceIn(0f, dW),
                                                            if (snapY) dH * 0.5f else outCenterY.coerceIn(0f, dH),
                                                        )
                                                        nx = (snappedSx / sW).coerceIn(0.03f, 0.97f)
                                                        ny = (snappedSy / sH).coerceIn(0.03f, 0.97f)
                                                    }
                                                    workingText = workingText.copy(
                                                        centerX = nx,
                                                        centerY = ny,
                                                        scale = (workingText.scale * zoom).coerceIn(0.4f, 3.6f),
                                                        rotationDegrees = workingText.rotationDegrees + rot,
                                                    )
                                                    editState = latestEditState.copy(
                                                        texts = latestEditState.texts.map {
                                                            if (it.id == workingText.id) workingText else it
                                                        },
                                                    )
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                            snapGuidesActive = false
                                            if (hasChanged) {
                                                commitEditState(editState)
                                            } else if (wasAlreadySelected && totalDragPx <= 6f) {
                                                editingTextEntity = hitText
                                            }
                                        }
                                    }
                                },
                        ) {
                            // Rendered photo canvas
                            val compareMatrix = remember { android.graphics.Matrix() }
                            val compareMatrixTmp = remember { FloatArray(9) }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val liveActiveStroke = if (activeStrokeRevision >= 0) activeStroke else null
                                val bmpToDraw = if (isComparingOriginal) rawBmp else activePreviewBmp
                                drawIntoCanvas { canvas ->
                                    val nc = canvas.nativeCanvas
                                    nc.save()
                                    nc.translate(drawLeft, drawTop)
                                    nc.clipRect(0f, 0f, drawW, drawH)
                                    if (isComparingOriginal) {
                                        PhotoEditorMath.buildSourceToOutputTransform(
                                            srcW = rawBmp.width.toFloat(),
                                            srcH = rawBmp.height.toFloat(),
                                            crop = PhotoCropState(),
                                            dstW = drawW,
                                            dstH = drawH,
                                            applyCrop = false,
                                        ).fillAndroidMatrix(compareMatrix, compareMatrixTmp)
                                        nc.drawBitmap(rawBmp, compareMatrix, EditorComparePaint)
                                    } else {
                                        PhotoEditorRenderer.drawPhotoEditorScene(
                                            canvas = nc,
                                            baseBitmap = bmpToDraw,
                                            blurredBitmap = blurredBitmap,
                                            mosaicBitmap = mosaicBitmap,
                                            editState = effectiveEditState,
                                            dstWidth = drawW,
                                            dstHeight = drawH,
                                            applyCrop = activeTab != PhotoEditorTab.CROP,
                                            applyColorMatrix = true,
                                            activeStroke = liveActiveStroke,
                                            selectedShapeId = if (activeTab == PhotoEditorTab.DRAW && isShapeSubMode) {
                                                selectedShapeId
                                            } else {
                                                null
                                            },
                                            selectedTextId = if (activeTab == PhotoEditorTab.TEXT) {
                                                selectedTextId
                                            } else {
                                                null
                                            },
                                            drawSelectionOverlay = activeTab == PhotoEditorTab.DRAW ||
                                                activeTab == PhotoEditorTab.TEXT,
                                        )
                                    }
                                    nc.restore()
                                }

                                if (snapGuidesActive && activeTab == PhotoEditorTab.TEXT && !isComparingOriginal) {
                                    drawLine(
                                        color = EditorSnapGuideColor,
                                        start = Offset(drawLeft + drawW * 0.5f, drawTop),
                                        end = Offset(drawLeft + drawW * 0.5f, drawTop + drawH),
                                        strokeWidth = 1.5f,
                                        pathEffect = EditorSnapGuideEffect,
                                    )
                                    drawLine(
                                        color = EditorSnapGuideColor,
                                        start = Offset(drawLeft, drawTop + drawH * 0.5f),
                                        end = Offset(drawLeft + drawW, drawTop + drawH * 0.5f),
                                        strokeWidth = 1.5f,
                                        pathEffect = EditorSnapGuideEffect,
                                    )
                                }
                            }

                            // Interactive crop overlay when on CROP tab
                            if (activeTab == PhotoEditorTab.CROP && !isComparingOriginal) {
                                CropAreaOverlay(
                                    drawLeft = drawLeft,
                                    drawTop = drawTop,
                                    drawWidth = drawW,
                                    drawHeight = drawH,
                                    cropState = effectiveCrop,
                                    orientedAspect = orientedW / orientedH,
                                    onCropChanging = { updated ->
                                        transientCrop = updated
                                    },
                                    onCropCommit = { committed ->
                                        transientCrop = null
                                        commitEditState(editState.copy(crop = committed))
                                    },
                                )
                            }

                            // Compare badge
                            if (isComparingOriginal) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "原图",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                    )
                                }
                            }

                            // Eyedropper loupe indicator
                            val eyeColor = eyedropperPreviewColor
                            val eyePos = eyedropperTouchPos
                            if (isEyedropperActive && eyeColor != null && eyePos != null) {
                                val loupeOffsetPx = with(density) { 56.dp.toPx() }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            IntOffset(
                                                (eyePos.x - with(density) { 26.dp.toPx() }).roundToInt(),
                                                (eyePos.y - loupeOffsetPx - with(density) { 26.dp.toPx() }).roundToInt(),
                                            )
                                        }
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color(eyeColor))
                                        .border(3.dp, Color.White, CircleShape),
                                )
                            } else if (isEyedropperActive) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = "在图片上拖动以吸取颜色",
                                        fontSize = 12.sp,
                                        color = Color.White,
                                    )
                                }
                            }

                            // Floating entity actions for selected Text or Shape
                            val selectedText = if (activeTab == PhotoEditorTab.TEXT) {
                                editState.texts.firstOrNull { it.id == selectedTextId }
                            } else {
                                null
                            }
                            if (selectedText != null && !isComparingOriginal) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FloatingEntityPill("编辑") { editingTextEntity = selectedText }
                                    FloatingEntityPill("复制") {
                                        val dup = selectedText.copy(
                                            id = nextEntityId++,
                                            centerX = (selectedText.centerX + 0.05f).coerceAtMost(0.92f),
                                            centerY = (selectedText.centerY + 0.05f).coerceAtMost(0.92f),
                                        )
                                        commitEditState(editState.copy(texts = editState.texts + dup))
                                        selectedTextId = dup.id
                                    }
                                    FloatingEntityPill("删除", isDanger = true) {
                                        commitEditState(
                                            editState.copy(
                                                texts = editState.texts.filterNot { it.id == selectedText.id },
                                            ),
                                        )
                                        selectedTextId = null
                                    }
                                }
                            }

                            val selectedShape = if (activeTab == PhotoEditorTab.DRAW && isShapeSubMode) {
                                editState.shapes.firstOrNull { it.id == selectedShapeId }
                            } else {
                                null
                            }
                            if (selectedShape != null && !isComparingOriginal) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FloatingEntityPill("复制") {
                                        val dup = selectedShape.copy(
                                            id = nextEntityId++,
                                            centerX = (selectedShape.centerX + 0.06f).coerceAtMost(0.92f),
                                            centerY = (selectedShape.centerY + 0.06f).coerceAtMost(0.92f),
                                        )
                                        commitEditState(editState.copy(shapes = editState.shapes + dup))
                                        selectedShapeId = dup.id
                                    }
                                    FloatingEntityPill("删除", isDanger = true) {
                                        commitEditState(
                                            editState.copy(
                                                shapes = editState.shapes.filterNot { it.id == selectedShape.id },
                                            ),
                                        )
                                        selectedShapeId = null
                                    }
                                }
                            }
                        }
                    }
                }

                // Active tab sub-panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EditorPanelBg)
                        .padding(top = 8.dp, bottom = 4.dp),
                ) {
                    when (activeTab) {
                        PhotoEditorTab.CROP -> {
                            val bmp = sourceBitmap
                            val (orientedW, orientedH) = if (bmp != null) {
                                PhotoEditorMath.computeOrientedSize(
                                    bmp.width.toFloat(),
                                    bmp.height.toFloat(),
                                    effectiveCrop.normalizedSteps90,
                                )
                            } else {
                                1f to 1f
                            }
                            CropSubPanel(
                                cropState = effectiveCrop,
                                orientedW = orientedW,
                                orientedH = orientedH,
                                onSelectPreset = { preset ->
                                    val nextPortrait = if (preset == effectiveCrop.aspectPreset &&
                                        preset != CropAspectPreset.FREE &&
                                        preset != CropAspectPreset.SQUARE_1_1
                                    ) {
                                        !effectiveCrop.aspectPortrait
                                    } else {
                                        orientedH > orientedW
                                    }
                                    val locked = PhotoEditorMath.resolveLockedAspectRatio(
                                        preset = preset,
                                        orientedW = orientedW,
                                        orientedH = orientedH,
                                        portrait = nextPortrait,
                                    )
                                    val nextRect = PhotoEditorMath.constrainCropRect(
                                        rect = effectiveCrop.cropRect,
                                        lockedAspect = locked,
                                        orientedAspect = orientedW / orientedH,
                                    )
                                    commitEditState(
                                        editState.copy(
                                            crop = effectiveCrop.copy(
                                                cropRect = nextRect,
                                                aspectPreset = preset,
                                                aspectPortrait = nextPortrait,
                                            ),
                                        ),
                                    )
                                },
                                onToggleOrientation = {
                                    val nextPortrait = !effectiveCrop.aspectPortrait
                                    val locked = PhotoEditorMath.resolveLockedAspectRatio(
                                        preset = effectiveCrop.aspectPreset,
                                        orientedW = orientedW,
                                        orientedH = orientedH,
                                        portrait = nextPortrait,
                                    )
                                    val nextRect = PhotoEditorMath.constrainCropRect(
                                        rect = effectiveCrop.cropRect,
                                        lockedAspect = locked,
                                        orientedAspect = orientedW / orientedH,
                                    )
                                    commitEditState(
                                        editState.copy(
                                            crop = effectiveCrop.copy(
                                                cropRect = nextRect,
                                                aspectPortrait = nextPortrait,
                                            ),
                                        ),
                                    )
                                },
                                onRotate90 = {
                                    val nextSteps = (effectiveCrop.normalizedSteps90 + 1) % 4
                                    // Rotate normalized crop rect 90° clockwise: (l, t, r, b) -> (1-b, l, 1-t, r)
                                    val old = effectiveCrop.cropRect
                                    val rotatedRect = NormalizedRect(
                                        left = (1f - old.bottom).coerceIn(0f, 1f),
                                        top = old.left.coerceIn(0f, 1f),
                                        right = (1f - old.top).coerceIn(0f, 1f),
                                        bottom = old.right.coerceIn(0f, 1f),
                                    ).coerced()
                                    commitEditState(
                                        editState.copy(
                                            crop = effectiveCrop.copy(
                                                rotationSteps90 = nextSteps,
                                                cropRect = rotatedRect,
                                            ),
                                        ),
                                    )
                                },
                                onMirrorHorizontal = {
                                    val old = effectiveCrop.cropRect
                                    val mirroredRect = NormalizedRect(
                                        left = (1f - old.right).coerceIn(0f, 1f),
                                        top = old.top,
                                        right = (1f - old.left).coerceIn(0f, 1f),
                                        bottom = old.bottom,
                                    ).coerced()
                                    commitEditState(
                                        editState.copy(
                                            crop = effectiveCrop.copy(
                                                mirroredHorizontal = !effectiveCrop.mirroredHorizontal,
                                                cropRect = mirroredRect,
                                            ),
                                        ),
                                    )
                                },
                                onStraightenChanging = { deg ->
                                    transientCrop = effectiveCrop.copy(straightenDegrees = deg)
                                },
                                onStraightenCommit = { deg ->
                                    transientCrop = null
                                    commitEditState(editState.copy(crop = editState.crop.copy(straightenDegrees = deg)))
                                },
                            )
                        }

                        PhotoEditorTab.DRAW -> {
                            DrawSubPanel(
                                selectedBrush = selectedBrush,
                                isShapeMode = isShapeSubMode,
                                selectedShapeType = selectedShapeType,
                                shapeFilled = shapeFilled,
                                activeColor = selectedShapeId?.let { id ->
                                    editState.shapes.firstOrNull { it.id == id }?.colorArgb
                                } ?: brushColor,
                                brushWidthFraction = selectedShapeId?.let { id ->
                                    editState.shapes.firstOrNull { it.id == id }?.strokeWidthFraction
                                } ?: brushWidthFraction,
                                isEyedropperActive = isEyedropperActive,
                                onSelectBrush = { brush ->
                                    isShapeSubMode = false
                                    selectedShapeId = null
                                    isEyedropperActive = false
                                    selectedBrush = brush
                                },
                                onEnterShapeMode = {
                                    isShapeSubMode = true
                                    isEyedropperActive = false
                                },
                                onAddShape = { type ->
                                    selectedShapeType = type
                                    val newShape = PhotoShapeEntity(
                                        id = nextEntityId++,
                                        type = type,
                                        colorArgb = brushColor,
                                        strokeWidthFraction = brushWidthFraction.coerceIn(0.006f, 0.03f),
                                        filled = shapeFilled,
                                    )
                                    commitEditState(editState.copy(shapes = editState.shapes + newShape))
                                    selectedShapeId = newShape.id
                                },
                                onToggleShapeFilled = {
                                    val nextFilled = !shapeFilled
                                    shapeFilled = nextFilled
                                    selectedShapeId?.let { selId ->
                                        commitEditState(
                                            editState.copy(
                                                shapes = editState.shapes.map {
                                                    if (it.id == selId) it.copy(filled = nextFilled) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onToggleEyedropper = {
                                    isEyedropperActive = !isEyedropperActive
                                },
                                onSelectColor = { color ->
                                    isEyedropperActive = false
                                    brushColor = color
                                    selectedShapeId?.let { selId ->
                                        commitEditState(
                                            editState.copy(
                                                shapes = editState.shapes.map {
                                                    if (it.id == selId) it.copy(colorArgb = color) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onChangeWidth = { width ->
                                    brushWidthFraction = width
                                    selectedShapeId?.let { selId ->
                                        editState = editState.copy(
                                            shapes = editState.shapes.map {
                                                if (it.id == selId) it.copy(strokeWidthFraction = width) else it
                                            },
                                        )
                                    }
                                },
                                onCommitWidth = {
                                    if (selectedShapeId != null) {
                                        commitEditState(editState)
                                    }
                                },
                            )
                        }

                        PhotoEditorTab.TEXT -> {
                            val selectedText = editState.texts.firstOrNull { it.id == selectedTextId }
                            TextSubPanel(
                                selectedText = selectedText,
                                activeColor = selectedText?.colorArgb ?: defaultTextColor,
                                activeStyle = selectedText?.style ?: defaultTextStyle,
                                activeAlign = selectedText?.align ?: defaultTextAlign,
                                activeFont = selectedText?.font ?: defaultTextFont,
                                onAddNewText = {
                                    editingTextEntity = PhotoTextEntity(
                                        id = nextEntityId++,
                                        text = "",
                                        colorArgb = defaultTextColor,
                                        style = defaultTextStyle,
                                        align = defaultTextAlign,
                                        font = defaultTextFont,
                                    )
                                },
                                onCycleStyle = {
                                    val all = PhotoTextStyle.entries
                                    val next = all[((selectedText?.style ?: defaultTextStyle).ordinal + 1) % all.size]
                                    defaultTextStyle = next
                                    if (selectedText != null) {
                                        commitEditState(
                                            editState.copy(
                                                texts = editState.texts.map {
                                                    if (it.id == selectedText.id) it.copy(style = next) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onCycleAlign = {
                                    val all = PhotoTextAlign.entries
                                    val next = all[((selectedText?.align ?: defaultTextAlign).ordinal + 1) % all.size]
                                    defaultTextAlign = next
                                    if (selectedText != null) {
                                        commitEditState(
                                            editState.copy(
                                                texts = editState.texts.map {
                                                    if (it.id == selectedText.id) it.copy(align = next) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onSelectFont = { font ->
                                    defaultTextFont = font
                                    if (selectedText != null) {
                                        commitEditState(
                                            editState.copy(
                                                texts = editState.texts.map {
                                                    if (it.id == selectedText.id) it.copy(font = font) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onSelectColor = { color ->
                                    defaultTextColor = color
                                    if (selectedText != null) {
                                        commitEditState(
                                            editState.copy(
                                                texts = editState.texts.map {
                                                    if (it.id == selectedText.id) it.copy(colorArgb = color) else it
                                                },
                                            ),
                                        )
                                    }
                                },
                                onChangeScale = { scale ->
                                    if (selectedText != null) {
                                        editState = editState.copy(
                                            texts = editState.texts.map {
                                                if (it.id == selectedText.id) it.copy(scale = scale) else it
                                            },
                                        )
                                    }
                                },
                                onCommitScale = {
                                    if (selectedText != null) {
                                        commitEditState(editState)
                                    }
                                },
                            )
                        }

                        PhotoEditorTab.ADJUST -> {
                            AdjustSubPanel(
                                adjustments = editState.adjustments,
                                selectedTool = selectedAdjustTool,
                                onSelectPreset = { preset ->
                                    activeAdjustDragBaseState = null
                                    commitEditState(editState.copy(adjustments = preset.state))
                                },
                                onSelectTool = { tool ->
                                    activeAdjustDragBaseState = null
                                    selectedAdjustTool = tool
                                },
                                onToolValueChanging = { value ->
                                    if (activeAdjustDragBaseState == null) {
                                        activeAdjustDragBaseState = editState.adjustments
                                    }
                                    editState = editState.copy(
                                        adjustments = selectedAdjustTool.set(editState.adjustments, value),
                                    )
                                },
                                onToolValueFinished = {
                                    val base = activeAdjustDragBaseState
                                    activeAdjustDragBaseState = null
                                    if (base != null && editState.adjustments != base) {
                                        // Restore undo stack baseline and push new state once
                                        val finalAdjust = editState.adjustments
                                        editState = undoStack.current
                                        commitEditState(editState.copy(adjustments = finalAdjust))
                                    }
                                },
                                onResetTool = {
                                    activeAdjustDragBaseState = null
                                    commitEditState(
                                        editState.copy(
                                            adjustments = selectedAdjustTool.set(editState.adjustments, 0f),
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    // Bottom bar: Cancel | 4 Tabs | Confirm
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            enabled = !isExporting,
                            onClick = { attemptDismiss() },
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Close,
                                contentDescription = "取消",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PhotoEditorTab.entries.forEach { tab ->
                                val selected = tab == activeTab
                                val hasEditsForTab = when (tab) {
                                    PhotoEditorTab.CROP -> effectiveEditState.hasCropEdits
                                    PhotoEditorTab.DRAW -> effectiveEditState.hasDrawEdits
                                    PhotoEditorTab.TEXT -> effectiveEditState.hasTextEdits
                                    PhotoEditorTab.ADJUST -> effectiveEditState.hasAdjustEdits
                                }
                                val tint = if (selected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.72f)
                                }
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isExporting) {
                                            isEyedropperActive = false
                                            activeTab = tab
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box {
                                        EditorTabIcon(
                                            tab = tab,
                                            tint = tint,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        if (hasEditsForTab) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 4.dp, y = (-2).dp)
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MiuixTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = tint,
                                    )
                                }
                            }
                        }

                        val canConfirm = sourceBitmap != null && !isExporting
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canConfirm) MiuixTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.16f),
                                )
                                .clickable(enabled = canConfirm) {
                                    val finalState = effectiveEditState
                                    if (!finalState.hasEdits) {
                                        onConfirm(null, PhotoEditState())
                                    } else {
                                        isExporting = true
                                        scope.launch {
                                            val result = PhotoEditorRenderer.exportEditedImage(
                                                context = context,
                                                sourceUri = sourceUri,
                                                editState = finalState,
                                                sendOriginal = sendOriginal,
                                            )
                                            isExporting = false
                                            result.onSuccess { exported ->
                                                onConfirm(exported, finalState)
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "图片保存失败",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Ok,
                                contentDescription = "完成编辑",
                                tint = MiuixTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Full-screen Text Input Overlay
            editingTextEntity?.let { target ->
                TextInputOverlay(
                    initialEntity = target,
                    onDone = { finished ->
                        editingTextEntity = null
                        val clean = finished.text.trimEnd()
                        val exists = editState.texts.any { it.id == finished.id }
                        if (clean.isBlank()) {
                            if (exists) {
                                commitEditState(
                                    editState.copy(
                                        texts = editState.texts.filterNot { it.id == finished.id },
                                    ),
                                )
                                if (selectedTextId == finished.id) selectedTextId = null
                            }
                        } else {
                            val updatedEntity = finished.copy(text = clean)
                            defaultTextColor = updatedEntity.colorArgb
                            defaultTextStyle = updatedEntity.style
                            defaultTextAlign = updatedEntity.align
                            defaultTextFont = updatedEntity.font
                            val nextTexts = if (exists) {
                                editState.texts.map { if (it.id == updatedEntity.id) updatedEntity else it }
                            } else {
                                editState.texts + updatedEntity
                            }
                            commitEditState(editState.copy(texts = nextTexts))
                            selectedTextId = updatedEntity.id
                        }
                    },
                    onCancel = { editingTextEntity = null },
                )
            }

            // Exporting overlay
            if (isExporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(EditorRounded14Shape)
                            .background(EditorPanelBg)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = "正在处理图片…",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        if (showDiscardConfirm) {
            CenteredDialog(
                show = true,
                title = "放弃图片修改？",
                summary = "当前裁剪、涂鸦、文字或调色改动尚未保存。",
                onDismissRequest = { showDiscardConfirm = false },
                footer = {
                    TextButton(
                        text = "继续编辑",
                        onClick = { showDiscardConfirm = false },
                    )
                    TextButton(
                        text = "放弃",
                        colors = ButtonDefaults.textButtonColors(
                            color = Color(0xFFFF453A).copy(alpha = 0.16f),
                            textColor = Color(0xFFFF453A),
                        ),
                        onClick = {
                            showDiscardConfirm = false
                            onDismiss()
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun CropAreaOverlay(
    drawLeft: Float,
    drawTop: Float,
    drawWidth: Float,
    drawHeight: Float,
    cropState: PhotoCropState,
    orientedAspect: Float,
    onCropChanging: (PhotoCropState) -> Unit,
    onCropCommit: (PhotoCropState) -> Unit,
) {
    val density = LocalDensity.current
    val handleHitRadius = with(density) { 26.dp.toPx() }
    val latestCrop by rememberUpdatedState(cropState)
    val latestAspect by rememberUpdatedState(orientedAspect)
    val latestLeft by rememberUpdatedState(drawLeft)
    val latestTop by rememberUpdatedState(drawTop)
    val latestW by rememberUpdatedState(drawWidth)
    val latestH by rememberUpdatedState(drawHeight)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val rect = latestCrop.cropRect
                    val dw = latestW.coerceAtLeast(1f)
                    val dh = latestH.coerceAtLeast(1f)
                    val leftPx = latestLeft + rect.left * dw
                    val topPx = latestTop + rect.top * dh
                    val rightPx = latestLeft + rect.right * dw
                    val bottomPx = latestTop + rect.bottom * dh
                    val midX = (leftPx + rightPx) * 0.5f
                    val midY = (topPx + bottomPx) * 0.5f
                    val px = down.position.x
                    val py = down.position.y

                    val handle: CropHandle? = when {
                        hypot(px - leftPx, py - topPx) <= handleHitRadius -> CropHandle.TOP_LEFT
                        hypot(px - rightPx, py - topPx) <= handleHitRadius -> CropHandle.TOP_RIGHT
                        hypot(px - leftPx, py - bottomPx) <= handleHitRadius -> CropHandle.BOTTOM_LEFT
                        hypot(px - rightPx, py - bottomPx) <= handleHitRadius -> CropHandle.BOTTOM_RIGHT
                        abs(px - leftPx) <= handleHitRadius && py in (topPx - 12f)..(bottomPx + 12f) -> CropHandle.LEFT
                        abs(px - rightPx) <= handleHitRadius && py in (topPx - 12f)..(bottomPx + 12f) -> CropHandle.RIGHT
                        abs(py - topPx) <= handleHitRadius && px in (leftPx - 12f)..(rightPx + 12f) -> CropHandle.TOP
                        abs(py - bottomPx) <= handleHitRadius && px in (leftPx - 12f)..(rightPx + 12f) -> CropHandle.BOTTOM
                        else -> null
                    }
                    val isInside = px in leftPx..rightPx && py in topPx..bottomPx
                    if (handle == null && !isInside) return@awaitEachGesture

                    down.consume()
                    val startRect = rect
                    var totalDx = 0f
                    var totalDy = 0f
                    var currentWorking = latestCrop
                    val locked = PhotoEditorMath.resolveLockedAspectRatio(
                        preset = latestCrop.aspectPreset,
                        orientedW = latestAspect,
                        orientedH = 1f,
                        portrait = latestCrop.aspectPortrait,
                    )

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break
                        if (!change.pressed) break
                        val delta = change.position - change.previousPosition
                        if (delta != Offset.Zero) {
                            totalDx += delta.x / dw
                            totalDy += delta.y / dh
                            val nextRect = if (handle != null) {
                                PhotoEditorMath.resizeCropRect(
                                    start = startRect,
                                    handle = handle,
                                    dx = totalDx,
                                    dy = totalDy,
                                    lockedAspect = locked,
                                    orientedAspect = latestAspect,
                                )
                            } else {
                                PhotoEditorMath.moveCropRect(
                                    start = startRect,
                                    dx = totalDx,
                                    dy = totalDy,
                                )
                            }
                            currentWorking = currentWorking.copy(cropRect = nextRect)
                            onCropChanging(currentWorking)
                            change.consume()
                        }
                    }
                    if (currentWorking.cropRect != startRect) {
                        onCropCommit(currentWorking)
                    }
                }
            },
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val gridStrokePx = 1.dp.toPx()
                    val borderStroke = Stroke(width = 1.5.dp.toPx())
                    val maxCornerLenPx = 20.dp.toPx()
                    val cornerStrokePx = 3.2.dp.toPx()
                    val maxEdgeLenPx = 18.dp.toPx()
                    onDrawBehind {
                        val rect = cropState.cropRect
                        val cLeft = drawLeft + rect.left * drawWidth
                        val cTop = drawTop + rect.top * drawHeight
                        val cRight = drawLeft + rect.right * drawWidth
                        val cBottom = drawTop + rect.bottom * drawHeight
                        val cW = (cRight - cLeft).coerceAtLeast(1f)
                        val cH = (cBottom - cTop).coerceAtLeast(1f)

                        // Scrim outside crop rectangle (within photo bounds)
                        if (cTop > drawTop) {
                            drawRect(EditorCropScrimColor, Offset(drawLeft, drawTop), Size(drawWidth, cTop - drawTop))
                        }
                        if (cBottom < drawTop + drawHeight) {
                            drawRect(EditorCropScrimColor, Offset(drawLeft, cBottom), Size(drawWidth, drawTop + drawHeight - cBottom))
                        }
                        if (cLeft > drawLeft) {
                            drawRect(EditorCropScrimColor, Offset(drawLeft, cTop), Size(cLeft - drawLeft, cH))
                        }
                        if (cRight < drawLeft + drawWidth) {
                            drawRect(EditorCropScrimColor, Offset(cRight, cTop), Size(drawLeft + drawWidth - cRight, cH))
                        }

                        // 3x3 rule-of-thirds grid
                        for (i in 1..2) {
                            val gx = cLeft + cW * (i / 3f)
                            val gy = cTop + cH * (i / 3f)
                            drawLine(EditorCropGridColor, Offset(gx, cTop), Offset(gx, cBottom), strokeWidth = gridStrokePx)
                            drawLine(EditorCropGridColor, Offset(cLeft, gy), Offset(cRight, gy), strokeWidth = gridStrokePx)
                        }

                        // Crisp border
                        drawRect(
                            color = EditorCropBorderColor,
                            topLeft = Offset(cLeft, cTop),
                            size = Size(cW, cH),
                            style = borderStroke,
                        )

                        // L-shaped corner brackets and edge mid bars
                        val minCropDim = min(cW, cH)
                        val cornerLen = min(maxCornerLenPx, minCropDim * 0.35f)
                        val edgeLen = min(maxEdgeLenPx, minCropDim * 0.25f)

                        // Top-left
                        drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft + cornerLen, cTop), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cLeft, cTop), Offset(cLeft, cTop + cornerLen), strokeWidth = cornerStrokePx)
                        // Top-right
                        drawLine(Color.White, Offset(cRight - cornerLen, cTop), Offset(cRight, cTop), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cRight, cTop), Offset(cRight, cTop + cornerLen), strokeWidth = cornerStrokePx)
                        // Bottom-left
                        drawLine(Color.White, Offset(cLeft, cBottom), Offset(cLeft + cornerLen, cBottom), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cLeft, cBottom - cornerLen), Offset(cLeft, cBottom), strokeWidth = cornerStrokePx)
                        // Bottom-right
                        drawLine(Color.White, Offset(cRight - cornerLen, cBottom), Offset(cRight, cBottom), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cRight, cBottom - cornerLen), Offset(cRight, cBottom), strokeWidth = cornerStrokePx)

                        // Mid edge bars
                        val midX = (cLeft + cRight) * 0.5f
                        val midY = (cTop + cBottom) * 0.5f
                        drawLine(Color.White, Offset(midX - edgeLen * 0.5f, cTop), Offset(midX + edgeLen * 0.5f, cTop), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(midX - edgeLen * 0.5f, cBottom), Offset(midX + edgeLen * 0.5f, cBottom), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cLeft, midY - edgeLen * 0.5f), Offset(cLeft, midY + edgeLen * 0.5f), strokeWidth = cornerStrokePx)
                        drawLine(Color.White, Offset(cRight, midY - edgeLen * 0.5f), Offset(cRight, midY + edgeLen * 0.5f), strokeWidth = cornerStrokePx)
                    }
                },
        )
    }
}

@Composable
private fun CropSubPanel(
    cropState: PhotoCropState,
    orientedW: Float,
    orientedH: Float,
    onSelectPreset: (CropAspectPreset) -> Unit,
    onToggleOrientation: () -> Unit,
    onRotate90: () -> Unit,
    onMirrorHorizontal: () -> Unit,
    onStraightenChanging: (Float) -> Unit,
    onStraightenCommit: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Aspect ratio row
        val aspectRowState = rememberLazyListState()
        LazyRow(
            state = aspectRowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScrollbar(aspectRowState, compact = true, bottomPadding = 0.dp),
        ) {
            items(
                items = CropAspectPreset.entries,
                key = { it.name },
                contentType = { "aspect_preset" },
            ) { preset ->
                val selected = cropState.aspectPreset == preset
                val label = when {
                    preset == CropAspectPreset.FREE || preset == CropAspectPreset.ORIGINAL || preset == CropAspectPreset.SQUARE_1_1 -> preset.label
                    cropState.aspectPortrait -> {
                        val parts = preset.label.split(":")
                        if (parts.size == 2) "${parts[1]}:${parts[0]}" else preset.label
                    }
                    else -> preset.label
                }
                EditorPillChip(
                    label = label,
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                )
            }
            if (cropState.aspectPreset != CropAspectPreset.FREE &&
                cropState.aspectPreset != CropAspectPreset.SQUARE_1_1
            ) {
                item(key = "flip_aspect", contentType = "aspect_flip") {
                    EditorPillChip(
                        label = if (cropState.aspectPortrait) "竖向" else "横向",
                        selected = false,
                        onClick = onToggleOrientation,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // CropRotationWheel: Rotate 90 | Straighten ruler | Mirror horizontal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(EditorChipBg)
                    .clickable(onClick = onRotate90),
                contentAlignment = Alignment.Center,
            ) {
                Rotate90Icon(tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val displayDeg = (cropState.straightenDegrees * 10f).roundToInt() / 10f
                Text(
                    text = if (abs(displayDeg) < 0.05f) "0°" else "${if (displayDeg > 0f) "+" else ""}$displayDeg°",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (abs(displayDeg) < 0.05f) Color.White.copy(alpha = 0.68f) else MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onStraightenCommit(0f) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                StraightenTickWheel(
                    degrees = cropState.straightenDegrees,
                    onChanging = onStraightenChanging,
                    onCommit = onStraightenCommit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (cropState.mirroredHorizontal) MiuixTheme.colorScheme.primary.copy(alpha = 0.28f)
                        else EditorChipBg,
                    )
                    .clickable(onClick = onMirrorHorizontal),
                contentAlignment = Alignment.Center,
            ) {
                MirrorHorizontalIcon(
                    tint = if (cropState.mirroredHorizontal) MiuixTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun StraightenTickWheel(
    degrees: Float,
    onChanging: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestDeg by rememberUpdatedState(degrees)
    val latestOnChanging by rememberUpdatedState(onChanging)
    val latestOnCommit by rememberUpdatedState(onCommit)
    var dragAccumDeg by remember { mutableFloatStateOf(degrees) }
    val primaryColor = MiuixTheme.colorScheme.primary

    Spacer(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { dragAccumDeg = latestDeg },
                    onDragEnd = { latestOnCommit(dragAccumDeg) },
                    onDragCancel = { latestOnCommit(dragAccumDeg) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val deltaDeg = -(dragAmount.x / size.width.coerceAtLeast(1)) * 60f
                        val raw = (dragAccumDeg + deltaDeg).coerceIn(-45f, 45f)
                        dragAccumDeg = if (abs(raw) < 0.8f && abs(deltaDeg) < 1.2f) 0f else raw
                        latestOnChanging(dragAccumDeg)
                    },
                )
            }
            .drawWithCache {
                val midX = size.width * 0.5f
                val midY = size.height * 0.55f
                val pxPerDegree = size.width / 56f
                val zeroTickH = 15.dp.toPx()
                val majorTickH = 12.dp.toPx()
                val minorTickH = 7.dp.toPx()
                val majorStroke = 1.6.dp.toPx()
                val minorStroke = 1.dp.toPx()
                val needleTop = 2.dp.toPx()
                val needleBottom = size.height - 2.dp.toPx()
                val needleStroke = 2.dp.toPx()
                onDrawBehind {
                    for (tickDeg in -45..45 step 2) {
                        val x = midX + (tickDeg - degrees) * pxPerDegree
                        if (x < 0f || x > size.width) continue
                        val isMajor = tickDeg % 10 == 0
                        val isZero = tickDeg == 0
                        val distRatio = (1f - abs(x - midX) / midX).coerceIn(0.15f, 1f)
                        val tickH = if (isZero) zeroTickH else if (isMajor) majorTickH else minorTickH
                        val color = when {
                            isZero -> primaryColor.copy(alpha = distRatio)
                            isMajor -> Color.White.copy(alpha = 0.85f * distRatio)
                            else -> Color.White.copy(alpha = 0.42f * distRatio)
                        }
                        drawLine(
                            color = color,
                            start = Offset(x, midY - tickH * 0.5f),
                            end = Offset(x, midY + tickH * 0.5f),
                            strokeWidth = if (isMajor || isZero) majorStroke else minorStroke,
                        )
                    }
                    // Center indicator triangle/needle
                    drawLine(
                        color = primaryColor,
                        start = Offset(midX, needleTop),
                        end = Offset(midX, needleBottom),
                        strokeWidth = needleStroke,
                    )
                }
            },
    )
}

@Composable
private fun DrawSubPanel(
    selectedBrush: PhotoBrushType,
    isShapeMode: Boolean,
    selectedShapeType: PhotoShapeType,
    shapeFilled: Boolean,
    activeColor: Int,
    brushWidthFraction: Float,
    isEyedropperActive: Boolean,
    onSelectBrush: (PhotoBrushType) -> Unit,
    onEnterShapeMode: () -> Unit,
    onAddShape: (PhotoShapeType) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onToggleEyedropper: () -> Unit,
    onSelectColor: (Int) -> Unit,
    onChangeWidth: (Float) -> Unit,
    onCommitWidth: () -> Unit,
) {
    val usesColor = isShapeMode ||
        (selectedBrush != PhotoBrushType.BLUR &&
            selectedBrush != PhotoBrushType.MOSAIC &&
            selectedBrush != PhotoBrushType.ERASER)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Brush & shape mode row
        val brushRowState = rememberLazyListState()
        LazyRow(
            state = brushRowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScrollbar(brushRowState, compact = true, bottomPadding = 0.dp),
        ) {
            items(
                items = PhotoBrushType.entries,
                key = { it.name },
                contentType = { "brush_type" },
            ) { brush ->
                EditorPillChip(
                    label = brush.label,
                    selected = !isShapeMode && selectedBrush == brush,
                    onClick = { onSelectBrush(brush) },
                )
            }
            item(key = "shape_mode", contentType = "shape_mode") {
                EditorPillChip(
                    label = "图形+",
                    selected = isShapeMode,
                    onClick = onEnterShapeMode,
                )
            }
        }

        if (isShapeMode) {
            Spacer(modifier = Modifier.height(6.dp))
            val shapeRowState = rememberLazyListState()
            LazyRow(
                state = shapeRowState,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScrollbar(shapeRowState, compact = true, bottomPadding = 0.dp),
            ) {
                items(
                    items = PhotoShapeType.entries,
                    key = { it.name },
                    contentType = { "shape_type" },
                ) { shapeType ->
                    EditorPillChip(
                        label = "+ ${shapeType.label}",
                        selected = selectedShapeType == shapeType,
                        onClick = { onAddShape(shapeType) },
                    )
                }
                item(key = "shape_fill_toggle", contentType = "shape_fill") {
                    EditorPillChip(
                        label = if (shapeFilled) "实心" else "空心",
                        selected = shapeFilled,
                        onClick = onToggleShapeFilled,
                    )
                }
            }
        }

        if (usesColor) {
            Spacer(modifier = Modifier.height(8.dp))
            ColorPaletteStrip(
                selectedColor = activeColor,
                showEyedropper = true,
                isEyedropperActive = isEyedropperActive,
                onToggleEyedropper = onToggleEyedropper,
                onSelectColor = onSelectColor,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dotDp = (6f + ((brushWidthFraction - 0.004f) / 0.036f).coerceIn(0f, 1f) * 14f).dp
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(dotDp)
                        .clip(CircleShape)
                        .background(if (usesColor) Color(activeColor) else Color.White)
                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Slider(
                value = brushWidthFraction.coerceIn(0.004f, 0.04f),
                onValueChange = onChangeWidth,
                onValueChangeFinished = onCommitWidth,
                valueRange = 0.004f..0.04f,
                colors = editorSliderColors(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TextSubPanel(
    selectedText: PhotoTextEntity?,
    activeColor: Int,
    activeStyle: PhotoTextStyle,
    activeAlign: PhotoTextAlign,
    activeFont: PhotoTextFont,
    onAddNewText: () -> Unit,
    onCycleStyle: () -> Unit,
    onCycleAlign: () -> Unit,
    onSelectFont: (PhotoTextFont) -> Unit,
    onSelectColor: (Int) -> Unit,
    onChangeScale: (Float) -> Unit,
    onCommitScale: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val textStyleRowState = rememberLazyListState()
        LazyRow(
            state = textStyleRowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScrollbar(textStyleRowState, compact = true, bottomPadding = 0.dp),
        ) {
            item(key = "add_text", contentType = "text_action") {
                EditorPillChip(
                    label = "+ 添加文字",
                    selected = true,
                    onClick = onAddNewText,
                )
            }
            item(key = "style_cycle", contentType = "text_action") {
                EditorPillChip(
                    label = "样式: ${activeStyle.label}",
                    selected = false,
                    onClick = onCycleStyle,
                )
            }
            item(key = "align_cycle", contentType = "text_action") {
                EditorPillChip(
                    label = "对齐: ${activeAlign.label}",
                    selected = false,
                    onClick = onCycleAlign,
                )
            }
            items(
                items = PhotoTextFont.entries,
                key = { it.name },
                contentType = { "text_font" },
            ) { font ->
                EditorPillChip(
                    label = font.label,
                    selected = activeFont == font,
                    onClick = { onSelectFont(font) },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        ColorPaletteStrip(
            selectedColor = activeColor,
            showEyedropper = false,
            isEyedropperActive = false,
            onToggleEyedropper = {},
            onSelectColor = onSelectColor,
        )

        if (selectedText != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "字号",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Slider(
                    value = selectedText.scale.coerceIn(0.4f, 3.0f),
                    onValueChange = onChangeScale,
                    onValueChangeFinished = onCommitScale,
                    valueRange = 0.4f..3.0f,
                    colors = editorSliderColors(),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${(selectedText.scale * 100f).roundToInt()}%",
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
    }
}

@Composable
private fun AdjustSubPanel(
    adjustments: PhotoAdjustmentState,
    selectedTool: PhotoAdjustTool,
    onSelectPreset: (PhotoFilterPreset) -> Unit,
    onSelectTool: (PhotoAdjustTool) -> Unit,
    onToolValueChanging: (Float) -> Unit,
    onToolValueFinished: () -> Unit,
    onResetTool: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Quick filter presets
        val presetRowState = rememberLazyListState()
        LazyRow(
            state = presetRowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScrollbar(presetRowState, compact = true, bottomPadding = 0.dp),
        ) {
            items(
                items = PhotoFilterPreset.entries,
                key = { it.name },
                contentType = { "filter_preset" },
            ) { preset ->
                val isSelected = preset.state == adjustments
                EditorPillChip(
                    label = preset.label,
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Parameter carousel
        val toolRowState = rememberLazyListState()
        LazyRow(
            state = toolRowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScrollbar(toolRowState, compact = true, bottomPadding = 0.dp),
        ) {
            items(
                items = PhotoAdjustTool.entries,
                key = { it.name },
                contentType = { "adjust_tool" },
            ) { tool ->
                val active = tool == selectedTool
                val rawVal = tool.get(adjustments)
                val intVal = (rawVal * 100f).roundToInt()
                val hasValue = abs(intVal) > 0
                Column(
                    modifier = Modifier
                        .clip(EditorRounded10Shape)
                        .clickable { onSelectTool(tool) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> MiuixTheme.colorScheme.primary
                                    hasValue -> MiuixTheme.colorScheme.primary.copy(alpha = 0.24f)
                                    else -> EditorChipBg
                                },
                            )
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.14f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (hasValue) {
                                if (intVal > 0 && tool.min < 0f) "+$intVal" else "$intVal"
                            } else {
                                tool.label.take(1)
                            },
                            fontSize = if (hasValue) 11.sp else 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) MiuixTheme.colorScheme.onPrimary else Color.White,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tool.label,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MiuixTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }

        // Precision slider for active tool
        val activeValue = selectedTool.get(adjustments).coerceIn(selectedTool.min, selectedTool.max)
        val activeInt = (activeValue * 100f).roundToInt()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedTool.label,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.width(46.dp),
            )
            Slider(
                value = activeValue,
                onValueChange = onToolValueChanging,
                onValueChangeFinished = onToolValueFinished,
                valueRange = selectedTool.min..selectedTool.max,
                colors = editorSliderColors(),
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (activeInt != 0) EditorChipBg else Color.Transparent)
                    .clickable(enabled = activeInt != 0, onClick = onResetTool)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (activeInt > 0 && selectedTool.min < 0f) "+$activeInt" else "$activeInt",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (activeInt != 0) MiuixTheme.colorScheme.primary else Color.White.copy(alpha = 0.55f),
                )
            }
        }
    }
}

@Composable
private fun ColorPaletteStrip(
    selectedColor: Int,
    showEyedropper: Boolean,
    isEyedropperActive: Boolean,
    onToggleEyedropper: () -> Unit,
    onSelectColor: (Int) -> Unit,
) {
    val paletteRowState = rememberLazyListState()
    LazyRow(
        state = paletteRowState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScrollbar(paletteRowState, compact = true, bottomPadding = 0.dp),
    ) {
        if (showEyedropper) {
            item(key = "eyedropper", contentType = "eyedropper") {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (isEyedropperActive) MiuixTheme.colorScheme.primary
                            else EditorChipBg,
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = onToggleEyedropper),
                    contentAlignment = Alignment.Center,
                ) {
                    EyedropperIcon(
                        tint = if (isEyedropperActive) MiuixTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        items(
            items = PHOTO_EDITOR_PALETTE,
            key = { it },
            contentType = { "palette_color" },
        ) { colorArgb ->
            val selected = colorArgb == selectedColor
            Box(
                modifier = Modifier
                    .size(if (selected) 28.dp else 24.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                        shape = CircleShape,
                    )
                    .clickable { onSelectColor(colorArgb) },
            )
        }
    }
}

@Composable
private fun TextInputOverlay(
    initialEntity: PhotoTextEntity,
    onDone: (PhotoTextEntity) -> Unit,
    onCancel: () -> Unit,
) {
    var text by remember(initialEntity.id) { mutableStateOf(initialEntity.text) }
    var colorArgb by remember(initialEntity.id) { mutableStateOf(initialEntity.colorArgb) }
    var style by remember(initialEntity.id) { mutableStateOf(initialEntity.style) }
    var align by remember(initialEntity.id) { mutableStateOf(initialEntity.align) }
    var font by remember(initialEntity.id) { mutableStateOf(initialEntity.font) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(initialEntity.id) {
        focusRequester.requestFocus()
    }

    val previewTextColor = when (style) {
        PhotoTextStyle.FILLED -> Color(PhotoEditorMath.contrastForegroundFor(colorArgb))
        PhotoTextStyle.SEMI_TRANSPARENT -> Color.White
        PhotoTextStyle.REGULAR, PhotoTextStyle.OUTLINE -> Color(colorArgb)
    }
    val previewBgColor = when (style) {
        PhotoTextStyle.FILLED -> Color(colorArgb)
        PhotoTextStyle.SEMI_TRANSPARENT -> Color.Black.copy(alpha = 0.56f)
        PhotoTextStyle.REGULAR, PhotoTextStyle.OUTLINE -> Color.Transparent
    }
    val composeAlign = when (align) {
        PhotoTextAlign.LEFT -> TextAlign.Start
        PhotoTextAlign.CENTER -> TextAlign.Center
        PhotoTextAlign.RIGHT -> TextAlign.End
    }
    val composeFamily = when (font) {
        PhotoTextFont.SERIF -> FontFamily.Serif
        PhotoTextFont.MONO -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val composeWeight = if (font == PhotoTextFont.BOLD) FontWeight.Bold else FontWeight.SemiBold
    val composeFontStyle = if (font == PhotoTextFont.ITALIC) FontStyle.Italic else FontStyle.Normal

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(top = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                text = "取消",
                onClick = onCancel,
                colors = ButtonDefaults.textButtonColors(
                    color = Color.Transparent,
                    textColor = Color.White,
                ),
            )
            Text(
                text = "编辑文字",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            TextButton(
                text = "完成",
                onClick = {
                    onDone(
                        initialEntity.copy(
                            text = text,
                            colorArgb = colorArgb,
                            style = style,
                            align = align,
                            font = font,
                        ),
                    )
                },
                colors = ButtonDefaults.textButtonColors(
                    color = MiuixTheme.colorScheme.primary,
                    textColor = MiuixTheme.colorScheme.onPrimary,
                ),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(EditorRounded14Shape)
                    .background(previewBgColor)
                    .then(
                        if (style == PhotoTextStyle.OUTLINE) {
                            Modifier.border(
                                1.dp,
                                Color.White.copy(alpha = 0.28f),
                                EditorRounded14Shape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = TextStyle(
                        color = previewTextColor,
                        fontSize = 26.sp,
                        fontWeight = composeWeight,
                        fontStyle = composeFontStyle,
                        fontFamily = composeFamily,
                        textAlign = composeAlign,
                    ),
                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        if (text.isEmpty()) {
                            Text(
                                text = "输入文字…",
                                fontSize = 26.sp,
                                fontWeight = composeWeight,
                                fontStyle = composeFontStyle,
                                color = Color.White.copy(alpha = 0.42f),
                                textAlign = composeAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        inner()
                    },
                )
            }
        }

        val textToolbarScrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScrollbar(textToolbarScrollState, compact = true, bottomPadding = 0.dp)
                .horizontalScroll(textToolbarScrollState)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EditorPillChip(
                label = "样式: ${style.label}",
                selected = false,
                onClick = {
                    val all = PhotoTextStyle.entries
                    style = all[(style.ordinal + 1) % all.size]
                },
            )
            EditorPillChip(
                label = "对齐: ${align.label}",
                selected = false,
                onClick = {
                    val all = PhotoTextAlign.entries
                    align = all[(align.ordinal + 1) % all.size]
                },
            )
            PhotoTextFont.entries.forEach { f ->
                EditorPillChip(
                    label = f.label,
                    selected = font == f,
                    onClick = { font = f },
                )
            }
        }

        ColorPaletteStrip(
            selectedColor = colorArgb,
            showEyedropper = false,
            isEyedropperActive = false,
            onToggleEyedropper = {},
            onSelectColor = { colorArgb = it },
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun EditorPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) MiuixTheme.colorScheme.primary
                else EditorChipBg,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MiuixTheme.colorScheme.onPrimary else Color.White,
        )
    }
}

@Composable
private fun FloatingEntityPill(
    label: String,
    isDanger: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (isDanger) Color(0xFFFF7B7B) else Color.White,
        )
    }
}

@Composable
private fun EditorTopActionButton(
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val tint = if (enabled) Color.White else Color.White.copy(alpha = 0.3f)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

@Composable
private fun editorSliderColors() = SliderDefaults.sliderColors(
    thumbColor = Color.White,
    foregroundColor = MiuixTheme.colorScheme.primary,
    backgroundColor = Color.White.copy(alpha = 0.22f),
)

@Composable
private fun EditorTabIcon(
    tab: PhotoEditorTab,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val w = size.width
            val h = size.height
            val drawPath = if (tab == PhotoEditorTab.DRAW) {
                Path().apply {
                    moveTo(w * 0.16f, h * 0.84f)
                    lineTo(w * 0.24f, h * 0.56f)
                    lineTo(w * 0.72f, h * 0.12f)
                    lineTo(w * 0.88f, h * 0.28f)
                    lineTo(w * 0.44f, h * 0.76f)
                    close()
                }
            } else {
                null
            }
            val knobRadiusPx = 2.6.dp.toPx()
            onDrawBehind {
                when (tab) {
                    PhotoEditorTab.CROP -> {
                        drawLine(tint, Offset(w * 0.25f, h * 0.08f), Offset(w * 0.25f, h * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.25f, h * 0.75f), Offset(w * 0.92f, h * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.08f, h * 0.25f), Offset(w * 0.75f, h * 0.25f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.75f, h * 0.25f), Offset(w * 0.75f, h * 0.92f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }

                    PhotoEditorTab.DRAW -> {
                        drawPath?.let { drawPath(it, tint, style = stroke) }
                    }

                    PhotoEditorTab.TEXT -> {
                        drawLine(tint, Offset(w * 0.18f, h * 0.22f), Offset(w * 0.82f, h * 0.22f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.84f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(tint, Offset(w * 0.36f, h * 0.84f), Offset(w * 0.64f, h * 0.84f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }

                    PhotoEditorTab.ADJUST -> {
                        for (idx in EditorAdjustKnobXs.indices) {
                            val x = w * EditorAdjustKnobXs[idx]
                            val ky = h * EditorAdjustKnobYs[idx]
                            drawLine(tint, Offset(x, h * 0.14f), Offset(x, h * 0.86f), strokeWidth = stroke.width * 0.85f, cap = StrokeCap.Round)
                            drawCircle(EditorPanelBg, radius = knobRadiusPx, center = Offset(x, ky))
                            drawCircle(tint, radius = knobRadiusPx, center = Offset(x, ky), style = stroke)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun UndoIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sw = 1.9.dp.toPx()
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val path = Path().apply {
                moveTo(w * 0.22f, h * 0.42f)
                lineTo(w * 0.58f, h * 0.42f)
                cubicTo(w * 0.84f, h * 0.42f, w * 0.84f, h * 0.78f, w * 0.58f, h * 0.78f)
                lineTo(w * 0.38f, h * 0.78f)
            }
            onDrawBehind {
                drawPath(path, tint, style = stroke)
                drawLine(tint, Offset(w * 0.36f, h * 0.26f), Offset(w * 0.18f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.36f, h * 0.58f), Offset(w * 0.18f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        },
    )
}

@Composable
private fun RedoIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sw = 1.9.dp.toPx()
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val path = Path().apply {
                moveTo(w * 0.78f, h * 0.42f)
                lineTo(w * 0.42f, h * 0.42f)
                cubicTo(w * 0.16f, h * 0.42f, w * 0.16f, h * 0.78f, w * 0.42f, h * 0.78f)
                lineTo(w * 0.62f, h * 0.78f)
            }
            onDrawBehind {
                drawPath(path, tint, style = stroke)
                drawLine(tint, Offset(w * 0.64f, h * 0.26f), Offset(w * 0.82f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.58f), Offset(w * 0.82f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        },
    )
}

@Composable
private fun Rotate90Icon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sw = 1.8.dp.toPx()
            val rectStroke = Stroke(width = sw)
            val arcStroke = Stroke(width = sw, cap = StrokeCap.Round)
            val cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
            val arc = Path().apply {
                moveTo(w * 0.54f, h * 0.18f)
                cubicTo(w * 0.78f, h * 0.18f, w * 0.84f, h * 0.34f, w * 0.84f, h * 0.52f)
            }
            onDrawBehind {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.38f),
                    size = Size(w * 0.48f, h * 0.46f),
                    cornerRadius = cornerRadius,
                    style = rectStroke,
                )
                drawPath(arc, tint, style = arcStroke)
                drawLine(tint, Offset(w * 0.74f, h * 0.42f), Offset(w * 0.84f, h * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.94f, h * 0.42f), Offset(w * 0.84f, h * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        },
    )
}

@Composable
private fun MirrorHorizontalIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sw = 1.8.dp.toPx()
            val triStroke = Stroke(width = sw, join = StrokeJoin.Round)
            val leftTri = Path().apply {
                moveTo(w * 0.38f, h * 0.24f)
                lineTo(w * 0.14f, h * 0.74f)
                lineTo(w * 0.38f, h * 0.74f)
                close()
            }
            val rightTri = Path().apply {
                moveTo(w * 0.62f, h * 0.24f)
                lineTo(w * 0.86f, h * 0.74f)
                lineTo(w * 0.62f, h * 0.74f)
                close()
            }
            onDrawBehind {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.5f, h * 0.14f),
                    end = Offset(w * 0.5f, h * 0.86f),
                    strokeWidth = sw,
                    pathEffect = EditorMirrorDashEffect,
                )
                drawPath(leftTri, tint, style = triStroke)
                drawPath(rightTri, tint, style = triStroke)
            }
        },
    )
}

@Composable
private fun EyedropperIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val sw = 1.6.dp.toPx()
            val stroke = Stroke(width = sw, join = StrokeJoin.Round)
            val path = Path().apply {
                moveTo(w * 0.18f, h * 0.82f)
                lineTo(w * 0.28f, h * 0.58f)
                lineTo(w * 0.64f, h * 0.22f)
                lineTo(w * 0.78f, h * 0.36f)
                lineTo(w * 0.42f, h * 0.72f)
                close()
            }
            onDrawBehind {
                drawPath(path, tint, style = stroke)
                drawLine(tint, Offset(w * 0.56f, h * 0.18f), Offset(w * 0.82f, h * 0.44f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        },
    )
}
