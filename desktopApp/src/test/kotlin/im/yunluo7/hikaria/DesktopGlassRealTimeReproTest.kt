// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.platform.LocalWindowDeepHibernating
import im.yunluo7.hikaria.platform.LocalWindowHibernating
import im.yunluo7.hikaria.ui.animation.ComposerListDisplacement
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementHandle
import im.yunluo7.hikaria.ui.animation.ComposerPanelDisplacementSlice
import im.yunluo7.hikaria.ui.animation.WarmDropletAdhesionPanelHost
import im.yunluo7.hikaria.ui.animation.rememberDropletAdhesionState
import im.yunluo7.hikaria.ui.chat.ChatListScrollMath
import im.yunluo7.hikaria.ui.components.WallpaperLayer
import im.yunluo7.hikaria.ui.components.rememberStaticPanelWallpaperSnapshot
import im.yunluo7.hikaria.ui.liquid.CachedCombinedRegionBackdrop
import im.yunluo7.hikaria.ui.liquid.CombinedBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassBackdropRegionSources
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalGlassBackdropRegionSources
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalPreBlurredPanelSnapshot
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.PopupWindowAlignedBackdrop
import im.yunluo7.hikaria.ui.liquid.SinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.WindowSceneBackdropController
import im.yunluo7.hikaria.ui.liquid.WithCachedRegionBackdrop
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeFadeAndBackdrop
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.media.DesktopMediaDecodeClock
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopGlassRealTimeReproTest {

    private data class AvgRgb(val r: Double, val g: Double, val b: Double) {
        override fun toString(): String = "RGB(${r.toInt()}, ${g.toInt()}, ${b.toInt()})"
    }

    private data class ReproMessage(
        val id: String,
        val color: Color,
        val heightDp: Int = 100,
        val content: String = id,
        val reactions: String = "",
        val deleted: Boolean = false,
        val transparentWallpaper: Boolean = false,
    )

    private data class ReproSnapshotKey(
        val roomId: Long,
        val rootVersion: Long,
        val chatWidth: Int,
        val chatHeight: Int,
        val firstVisibleIndex: Int,
        val firstVisibleOffset: Int,
        val visibleItemCount: Int,
        val bottomMessageId: String?,
        val bottomMessageContentHash: Int,
        val bottomMessageReactionsHash: Int,
        val bottomMessageDeleted: Boolean,
        val topVisibleIndex: Int,
        val topVisibleOffset: Int,
        val topVisibleSize: Int,
        val topVisibleKey: Any?,
        val topMessageId: String?,
        val topMessageContentHash: Int,
        val topMessageReactionsHash: Int,
        val topMessageDeleted: Boolean,
        val messageCount: Int,
        val lastMessageId: String?,
        val lastMessageReactions: Any?,
        val lastMessageContentHash: Int,
        val lastMessageDeleted: Boolean,
        val mediaDecodeVersion: Long,
        val panelShiftPx: Int,
        val settledBottomPaddingDp: Int,
        val contentRevealSettled: Boolean,
    )

    private fun readRegionAvgRgb(
        image: SkiaImage,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): AvgRgb {
        val info = ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val bmp = Bitmap()
        bmp.allocPixels(info)
        check(image.readPixels(bmp, 0, 0)) { "Failed to read pixels from rendered Skia image" }
        val x0 = left.coerceIn(0, image.width - 1)
        val x1 = right.coerceIn(x0 + 1, image.width)
        val y0 = top.coerceIn(0, image.height - 1)
        val y1 = bottom.coerceIn(y0 + 1, image.height)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val argb = bmp.getColor(x, y)
                sumR += (argb ushr 16) and 0xFF
                sumG += (argb ushr 8) and 0xFF
                sumB += argb and 0xFF
                count++
            }
        }
        bmp.close()
        val n = count.coerceAtLeast(1L).toDouble()
        return AvgRgb(sumR / n, sumG / n, sumB / n)
    }

    private fun readField(target: Any, name: String): Any? {
        var cls: Class<*>? = target.javaClass
        while (cls != null) {
            try {
                val f = cls.getDeclaredField(name)
                f.isAccessible = true
                return f.get(target)
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            }
        }
        return "<missing:$name>"
    }

    private fun dumpSinglePass(label: String, bd: SinglePassLayerBackdrop?): String {
        if (bd == null) return "$label=null"
        return "$label(hasRec=${bd.hasRecordedOnce}, recVer=${bd.recordVersion}, verifiedSnap=${bd.lastVerifiedSnapshotId}, staticVer=${bd.staticRecordVersion}, size=${bd.lastRecordedSize})"
    }

    private fun dumpPreBlurredImages(bd: CachedCombinedRegionBackdrop?): String {
        if (bd == null) return "none"
        @Suppress("UNCHECKED_CAST")
        val preMap = readField(bd, "preBlurredSnapshots") as? Map<Any, Any> ?: return "none"
        if (preMap.isEmpty()) return "empty"
        return preMap.entries.joinToString(";") { (k, v) ->
            val img = readField(v, "image") as? SkiaImage
            val ver = readField(v, "version")
            val cTop = readField(v, "cropTop")
            val cH = readField(v, "cropHeight")
            val v1 = readField(v, "firstRecordVersion")
            val v2 = readField(v, "secondRecordVersion")
            val rgb = if (img != null && !img.isClosed) {
                readRegionAvgRgb(img, img.width / 4, img.height / 4, (img.width * 3) / 4, (img.height * 3) / 4).toString()
            } else {
                "closed"
            }
            "$k->(ver=$ver,top=$cTop,h=$cH,v1=$v1,v2=$v2,imgRgb=$rgb)"
        }
    }

    private fun readGraphicsLayerTopRgb(bd: SinglePassLayerBackdrop?, densityScale: Float): String {
        if (bd == null || !bd.hasRecordedOnce || bd.graphicsLayer.isReleased) return "unrecorded"
        val w = bd.lastRecordedSize.width.coerceAtLeast(1)
        val h = bd.lastRecordedSize.height.coerceAtLeast(1)
        val bmp = androidx.compose.ui.graphics.ImageBitmap(w, h)
        val canvas = androidx.compose.ui.graphics.Canvas(bmp)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            density = Density(densityScale),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            canvas = canvas,
            size = androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat()),
        ) {
            drawLayer(bd.graphicsLayer)
        }
        val skBmp = bmp.asSkiaBitmap()
        val img = SkiaImage.makeFromBitmap(skBmp)
        val topRgb = readRegionAvgRgb(img, w / 4, (10 * densityScale).toInt(), (w * 3) / 4, (45 * densityScale).toInt())
        val midRgb = readRegionAvgRgb(img, w / 4, h / 2, (w * 3) / 4, h / 2 + (30 * densityScale).toInt())
        img.close()
        skBmp.close()
        return "layerTop=$topRgb layerMid=$midRgb"
    }

    private fun dumpCachedBackdrop(label: String, bd: CachedCombinedRegionBackdrop?): String {
        if (bd == null) return "$label=null"
        val defTok = readField(bd, "deferredCaptureToken")
        val defReady = readField(bd, "deferredCaptureReadyToken")
        val wasBypass = readField(bd, "wasBypassing")
        val awaitingAdv = readField(bd, "awaitingRecordVersionAdvance")
        val pendingCap = readField(bd, "pendingTransitionCapture")
        val lastKey = readField(bd, "lastObservedContentKey")
        return "$label(caps=${bd.snapshotCaptureCount}, hits=${bd.snapshotHitCount}, live=${bd.liveReplayCount}, defTok=$defTok/$defReady, wasBypass=$wasBypass, awaitAdv=$awaitingAdv, pending=$pendingCap, pre=[${dumpPreBlurredImages(bd)}], key=${lastKey.toString().take(120)})"
    }

    private fun resolvePlatformScrollConfigOverride(platformName: String?): androidx.compose.runtime.ProvidedValue<*>? {
        if (platformName == null) return null
        val scrollableKt = Class.forName("androidx.compose.foundation.gestures.DesktopScrollable_desktopKt")
        @Suppress("UNCHECKED_CAST")
        val localScrollConfig = scrollableKt.getMethod("getLocalScrollConfig").invoke(null)
            as androidx.compose.runtime.ProvidableCompositionLocal<Any>
        val configClassName = when (platformName) {
            "macos" -> "androidx.compose.foundation.gestures.MacOSCocoaConfig"
            "windows" -> "androidx.compose.foundation.gestures.WindowsWinUIConfig"
            "linux" -> "androidx.compose.foundation.gestures.LinuxGnomeConfig"
            else -> error("Unknown platform scroll config: $platformName")
        }
        val instance = Class.forName(configClassName).getField("INSTANCE").get(null)
        return localScrollConfig provides instance
    }

    private fun buildExactChatScrollScene(
        materialStyle: GlassMaterialStyle,
        densityScale: Float = 1f,
        wallpaperColor: Int = 0xFF00C853.toInt(), // Distinct GREEN wallpaper
        initialMessages: List<ReproMessage>,
        useLazyColumnGraphicsLayer: Boolean = true,
        usePerItemGraphicsLayer: Boolean = true,
        contentRevealInitial: Float = 1f,
        scrollConfigPlatform: String? = null,
    ): ChatSceneHarness {
        val harness = ChatSceneHarness(
            initialMessages = initialMessages,
            contentRevealInitial = contentRevealInitial,
            wallpaperColor = wallpaperColor,
        )
        val scrollConfigProvided = resolvePlatformScrollConfigOverride(scrollConfigPlatform)
        val scene = ImageComposeScene(
            width = (480 * densityScale).toInt(),
            height = (500 * densityScale).toInt(),
            density = Density(densityScale),
        ) {
            val wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                primaryColor = harness.wallpaperColor,
                secondaryColor = harness.wallpaperColor,
            )
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(
                    materialStyle = materialStyle,
                    bubbleClear = true,
                ),
            ) {
                val baseProviders = buildList {
                    add(LocalWindowHibernating provides false)
                    add(LocalWindowDeepHibernating provides false)
                    if (scrollConfigProvided != null) add(scrollConfigProvided)
                }.toTypedArray()
                CompositionLocalProvider(*baseProviders) {
                    val liuli = LocalLiuliPalette.current
                    val isLiquid = liuli.materialStyle == GlassMaterialStyle.LIQUID
                    val sharedRootBackdrop = rememberSinglePassLayerBackdrop()
                    val rootBackdrop = if (!isLiquid) sharedRootBackdrop else null
                    val liquidRootBackdrop = if (isLiquid) sharedRootBackdrop else null
                    harness.rootBackdrop = sharedRootBackdrop

                    CompositionLocalProvider(
                        LocalRootBackdrop provides rootBackdrop,
                        LocalLiquidRootBackdrop provides liquidRootBackdrop,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            WallpaperLayer(
                                wallpaper = wallpaper,
                                singlePassBackdrop = sharedRootBackdrop,
                                modifier = Modifier.fillMaxSize(),
                            )

                            val listState = rememberLazyListState()
                            val scope = rememberCoroutineScope()
                            harness.listState = listState
                            harness.scope = scope

                            val chatContentBackdrop = rememberSinglePassLayerBackdrop()
                            harness.chatBackdrop = chatContentBackdrop

                            val currentRoomIdState = rememberUpdatedState(harness.roomId)
                            val messagesState = rememberUpdatedState(harness.messages)
                            val topOverlayHeightDp = 54.dp
                            val bottomOverlayHeightDp = 66.dp
                            val topFadeHeightDp = topOverlayHeightDp + 12.dp
                            val bottomFadeHeightDp = bottomOverlayHeightDp + 12.dp

                            val stickerDropletState = rememberDropletAdhesionState(
                                targetOpen = harness.showStickerPanel,
                                resetKey = Unit,
                            )
                            val stickerDisplacement = remember { ComposerPanelDisplacementHandle(defaultExtraGapDp = 6.dp) }
                            SideEffect {
                                if (stickerDisplacement.state !== stickerDropletState) {
                                    stickerDisplacement.state = stickerDropletState
                                }
                            }
                            val stickerSnapshot = stickerDisplacement.captureCompositionSnapshot()
                            val settledListBottomPaddingDp = bottomOverlayHeightDp + stickerSnapshot.settledBottomDp
                            val density = LocalDensity.current

                            fun computePanelShiftPx(): Float = with(density) {
                                ComposerListDisplacement.computeTotalTranslationPx(
                                    ComposerPanelDisplacementSlice(
                                        heightPx = stickerSnapshot.effectiveHeightDp.toPx(),
                                        progress = stickerDisplacement.progress,
                                        isInLayout = stickerSnapshot.isInLayout,
                                        isSettledOpen = stickerSnapshot.isSettledOpen,
                                    ),
                                )
                            }

                            val currentSettledBottomDpState = rememberUpdatedState(settledListBottomPaddingDp)
                            val currentPanelShiftPxProvider = rememberUpdatedState<() -> Int>({
                                computePanelShiftPx().toInt()
                            })

                            val chatBackdropRegionSources = remember(
                                sharedRootBackdrop,
                                chatContentBackdrop,
                                listState,
                                messagesState,
                                stickerDisplacement,
                            ) {
                                GlassBackdropRegionSources(
                                    first = sharedRootBackdrop,
                                    second = chatContentBackdrop,
                                    contentKeyProvider = {
                                        val list = messagesState.value
                                        val last = list.lastOrNull()
                                        val visibleItems = listState.layoutInfo.visibleItemsInfo
                                        val bottomOff = 1 // bottom_anchor item
                                        val bottomItem = visibleItems.firstOrNull()
                                        val bottomChronoIdx = bottomItem?.index?.let {
                                            ChatListScrollMath.lazyToChronoIndex(it, list.size, bottomOff)
                                        }
                                        val bottomMsg = bottomChronoIdx?.let { list.getOrNull(it) }
                                        val topItem = visibleItems.lastOrNull()
                                        val topChronoIdx = topItem?.index?.let {
                                            ChatListScrollMath.lazyToChronoIndex(it, list.size, bottomOff)
                                        }
                                        val topMsg = topChronoIdx?.let { list.getOrNull(it) }
                                        ReproSnapshotKey(
                                            roomId = currentRoomIdState.value,
                                            rootVersion = sharedRootBackdrop.staticRecordVersion,
                                            chatWidth = chatContentBackdrop.lastRecordedSize.width,
                                            chatHeight = chatContentBackdrop.lastRecordedSize.height,
                                            firstVisibleIndex = listState.firstVisibleItemIndex,
                                            firstVisibleOffset = listState.firstVisibleItemScrollOffset,
                                            visibleItemCount = visibleItems.size,
                                            bottomMessageId = bottomMsg?.id,
                                            bottomMessageContentHash = bottomMsg?.content?.hashCode() ?: 0,
                                            bottomMessageReactionsHash = bottomMsg?.reactions?.hashCode() ?: 0,
                                            bottomMessageDeleted = bottomMsg?.deleted == true,
                                            topVisibleIndex = topItem?.index ?: -1,
                                            topVisibleOffset = topItem?.offset ?: 0,
                                            topVisibleSize = topItem?.size ?: 0,
                                            topVisibleKey = topItem?.key,
                                            topMessageId = topMsg?.id,
                                            topMessageContentHash = topMsg?.content?.hashCode() ?: 0,
                                            topMessageReactionsHash = topMsg?.reactions?.hashCode() ?: 0,
                                            topMessageDeleted = topMsg?.deleted == true,
                                            messageCount = list.size,
                                            lastMessageId = last?.id,
                                            lastMessageReactions = last?.reactions,
                                            lastMessageContentHash = last?.content?.hashCode() ?: 0,
                                            lastMessageDeleted = last?.deleted == true,
                                            mediaDecodeVersion = DesktopMediaDecodeClock.version,
                                            panelShiftPx = currentPanelShiftPxProvider.value.invoke(),
                                            settledBottomPaddingDp = currentSettledBottomDpState.value.value.toInt(),
                                            contentRevealSettled = harness.contentReveal >= 0.999f,
                                        )
                                    },
                                    bypassCacheProvider = {
                                        listState.isScrollInProgress ||
                                            harness.contentReveal < 0.999f ||
                                            stickerDisplacement.isAnimating
                                    },
                                )
                            }

                            val chatOverlayBackdrop = remember(rootBackdrop, chatContentBackdrop, isLiquid) {
                                if (!isLiquid && rootBackdrop != null) {
                                    CombinedBackdrop(rootBackdrop, chatContentBackdrop)
                                } else {
                                    rootBackdrop
                                }
                            }
                            val liquidChatOverlayBackdrop = if (isLiquid && liquidRootBackdrop != null) {
                                rememberKyantCombinedBackdrop(liquidRootBackdrop, chatContentBackdrop)
                            } else {
                                liquidRootBackdrop
                            }

                            // LAYER 1: Chat message list with ChatMessageEdgeFadeNode + chatContentBackdrop
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .chatMessageEdgeFadeAndBackdrop(
                                        topFadeHeight = topFadeHeightDp,
                                        bottomFadeHeight = bottomFadeHeightDp,
                                        backdrop = chatContentBackdrop,
                                    )
                                    .drawBehind {
                                        @Suppress("UNUSED_EXPRESSION")
                                        harness.chatBlinkTick
                                    },
                            ) {
                                val listModifier = if (useLazyColumnGraphicsLayer) {
                                    Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val p = harness.contentReveal
                                            val panelShiftY = computePanelShiftPx()
                                            alpha = p
                                            translationY = 14.dp.toPx() * (1f - p) + panelShiftY
                                        }
                                } else {
                                    Modifier.fillMaxSize()
                                }
                                LazyColumn(
                                    state = listState,
                                    reverseLayout = true,
                                    modifier = listModifier,
                                    contentPadding = PaddingValues(
                                        top = topOverlayHeightDp + 8.dp,
                                        bottom = settledListBottomPaddingDp + 10.dp,
                                    ),
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    item(key = "bottom_anchor", contentType = "bottom_anchor") {
                                        Spacer(modifier = Modifier.height(0.dp))
                                    }
                                    val msgs = harness.messages
                                    items(
                                        count = msgs.size,
                                        key = { revIdx -> msgs[msgs.lastIndex - revIdx].id },
                                    ) { revIdx ->
                                        val msg = msgs[msgs.lastIndex - revIdx]
                                        val itemMod = if (usePerItemGraphicsLayer) {
                                            Modifier
                                                .zIndex(0f)
                                                .animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)
                                                .fillMaxWidth()
                                                .graphicsLayer {
                                                    translationY = 0f
                                                    alpha = 1f
                                                    scaleX = 1f
                                                    scaleY = 1f
                                                }
                                        } else {
                                            Modifier.fillMaxWidth()
                                        }
                                        Box(
                                            modifier = itemMod
                                                .height(msg.heightDp.dp)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                                .then(
                                                    if (!msg.transparentWallpaper) {
                                                        Modifier.background(msg.color)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }

                            // LAYER 2: Top & Bottom CachedEdgeBlurOverlayNode
                            if (!isLiquid) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(topFadeHeightDp)
                                        .chatMessageEdgeBlurOverlay(
                                            contentBackdrop = chatContentBackdrop,
                                            fromTop = true,
                                            contentKeyProvider = chatBackdropRegionSources.contentKeyProvider,
                                            bypassCacheProvider = chatBackdropRegionSources.bypassCacheProvider,
                                        ),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(bottomFadeHeightDp)
                                        .chatMessageEdgeBlurOverlay(
                                            contentBackdrop = chatContentBackdrop,
                                            fromTop = false,
                                            contentKeyProvider = chatBackdropRegionSources.contentKeyProvider,
                                            bypassCacheProvider = chatBackdropRegionSources.bypassCacheProvider,
                                        ),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(topFadeHeightDp)
                                        .liquidChatMessageEdgeBlurOverlay(
                                            contentBackdrop = chatContentBackdrop,
                                            fromTop = true,
                                            contentKeyProvider = chatBackdropRegionSources.contentKeyProvider,
                                            bypassCacheProvider = chatBackdropRegionSources.bypassCacheProvider,
                                        ),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(bottomFadeHeightDp)
                                        .liquidChatMessageEdgeBlurOverlay(
                                            contentBackdrop = chatContentBackdrop,
                                            fromTop = false,
                                            contentKeyProvider = chatBackdropRegionSources.contentKeyProvider,
                                            bypassCacheProvider = chatBackdropRegionSources.bypassCacheProvider,
                                        ),
                                )
                            }

                            // LAYER 3: Floating TopBar, StickerPanel, JumpButton (non-cached), BottomComposer
                            CompositionLocalProvider(
                                LocalBackdrop provides chatOverlayBackdrop,
                                LocalLiquidBackdrop provides liquidChatOverlayBackdrop,
                                LocalGlassBackdropRegionSources provides chatBackdropRegionSources,
                            ) {
                                // Standalone floating capsule (mirrors JumpBottomButton / UnreadBanner — NO WithCachedRegionBackdrop!)
                                if (harness.showFloatingJumpPill) {
                                    GlassPanel(
                                        role = GlassPanelRole.CAPSULE,
                                        elevated = true,
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 16.dp)
                                            .size(width = 110.dp, height = 40.dp),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }

                                // StickerPanel (mirrors ChatStickerPanelHost with WarmDropletAdhesionPanelHost + graphicsLayer)
                                val stickerCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                                val stickerCoordsProvider = remember(stickerCoordsRef) { { stickerCoordsRef[0] } }
                                WithCachedRegionBackdrop(
                                    resetKey = harness.stickerResetKey,
                                    anchorRegionCoordsProvider = stickerCoordsProvider,
                                    extraBottomPaddingDp = 48.dp,
                                ) {
                                    harness.stickerCachedBackdrop =
                                        (LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop)
                                            ?: (LocalBackdrop.current as? CachedCombinedRegionBackdrop)
                                    WarmDropletAdhesionPanelHost(
                                        state = stickerDropletState,
                                        resetKey = harness.stickerResetKey,
                                        premount = false,
                                        premeasureOnMount = false,
                                        anchorPivotX = 0.08f,
                                        panelCornerRadius = 16.dp,
                                        anchorBelowGap = 8.dp,
                                        shadowBleed = 22.dp,
                                        onMeasuredHeightPx = { hPx ->
                                            stickerDisplacement.updateMeasuredHeight(with(density) { hPx.toDp() })
                                        },
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .zIndex(2f)
                                            .graphicsLayer {
                                                translationY = 0f
                                            }
                                            .padding(start = 10.dp, end = 10.dp, bottom = bottomOverlayHeightDp + 6.dp)
                                            .onPlaced { coords ->
                                                if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                                                    stickerCoordsRef[0] = coords
                                                }
                                            },
                                    ) {
                                        GlassPanel(
                                            elevated = true,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(200.dp)
                                                .drawBehind {
                                                    @Suppress("UNUSED_EXPRESSION")
                                                    harness.hoverTick
                                                },
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }

                                // TopBar (mirrors TransparentChatHeader inside Column + WithCachedRegionBackdrop)
                                val headerCoordsRef = remember(harness.roomId) { arrayOf<LayoutCoordinates?>(null) }
                                val headerCoordsProvider = remember(headerCoordsRef) { { headerCoordsRef[0] } }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .zIndex(2f)
                                        .onPlaced { coords ->
                                            if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                                                headerCoordsRef[0] = coords
                                            }
                                        },
                                ) {
                                    WithCachedRegionBackdrop(
                                        resetKey = harness.roomId,
                                        anchorRegionCoordsProvider = headerCoordsProvider,
                                    ) {
                                        harness.headerCachedBackdrop =
                                            (LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop)
                                                ?: (LocalBackdrop.current as? CachedCombinedRegionBackdrop)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                        ) {
                                            GlassPanel(
                                                role = GlassPanelRole.CAPSULE,
                                                shape = RoundedCornerShape(23.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(46.dp)
                                                    .drawBehind {
                                                        @Suppress("UNUSED_EXPRESSION")
                                                        harness.hoverTick
                                                    },
                                            ) {
                                                Box(modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                    }
                                }

                                // BottomComposer (mirrors ChatBottomOverlayHost inside Box + WithCachedRegionBackdrop)
                                val bottomCoordsRef = remember(harness.roomId) { arrayOf<LayoutCoordinates?>(null) }
                                val bottomCoordsProvider = remember(bottomCoordsRef) { { bottomCoordsRef[0] } }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .zIndex(3f)
                                        .onPlaced { coords ->
                                            if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                                                bottomCoordsRef[0] = coords
                                            }
                                        },
                                ) {
                                    WithCachedRegionBackdrop(
                                        resetKey = harness.roomId,
                                        anchorRegionCoordsProvider = bottomCoordsProvider,
                                    ) {
                                        harness.composerCachedBackdrop =
                                            (LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop)
                                                ?: (LocalBackdrop.current as? CachedCombinedRegionBackdrop)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        ) {
                                            GlassPanel(
                                                role = GlassPanelRole.CAPSULE,
                                                shape = RoundedCornerShape(25.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .drawBehind {
                                                        @Suppress("UNUSED_EXPRESSION")
                                                        harness.hoverTick
                                                    },
                                            ) {
                                                Box(modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        harness.scene = scene
        return harness
    }

    private class ChatSceneHarness(
        initialMessages: List<ReproMessage>,
        contentRevealInitial: Float,
        wallpaperColor: Int,
    ) {
        lateinit var scene: ImageComposeScene
        var listState: LazyListState? = null
        var scope: CoroutineScope? = null
        var rootBackdrop: SinglePassLayerBackdrop? = null
        var chatBackdrop: SinglePassLayerBackdrop? = null
        var headerCachedBackdrop: CachedCombinedRegionBackdrop? = null
        var composerCachedBackdrop: CachedCombinedRegionBackdrop? = null
        var stickerCachedBackdrop: CachedCombinedRegionBackdrop? = null

        var roomId by mutableLongStateOf(1L)
        var messages by mutableStateOf(initialMessages)
        var contentReveal by mutableFloatStateOf(contentRevealInitial)
        var wallpaperColor by mutableIntStateOf(wallpaperColor)
        var showStickerPanel by mutableStateOf(false)
        var stickerResetKey by mutableIntStateOf(0)
        var showFloatingJumpPill by mutableStateOf(false)
        var hoverTick by mutableIntStateOf(0)
        var chatBlinkTick by mutableIntStateOf(0)
        var nowNs: Long = 0L

        fun renderFrames(count: Int, stepNs: Long = 16_000_000L): SkiaImage {
            var img: SkiaImage? = null
            repeat(count) {
                nowNs += stepNs
                img = scene.render(nowNs)
            }
            return img!!
        }

        fun scrolledPixelsFromBottom(densityScale: Float = 1f): Int {
            val state = listState ?: return 0
            val firstIdx = state.firstVisibleItemIndex
            val firstOff = state.firstVisibleItemScrollOffset
            if (firstIdx <= 0) return firstOff
            // Lazy index 0 is bottom_anchor (0dp); indices 1..N map to messages[lastIndex..0].
            var sumPx = 0
            val msgs = messages
            for (lazyIdx in 1 until firstIdx) {
                val revIdx = lazyIdx - 1
                if (revIdx in msgs.indices) {
                    sumPx += (msgs[msgs.lastIndex - revIdx].heightDp * densityScale).toInt()
                }
            }
            return sumPx + firstOff
        }

        fun waitForScrollSettle(
            maxWaitFrames: Int = 45,
            postSettleFrames: Int = 4,
        ): SkiaImage {
            var img: SkiaImage? = null
            var waited = 0
            while (waited < maxWaitFrames && listState?.isScrollInProgress == true) {
                img = renderFrames(1)
                waited += 1
            }
            assertTrue(
                "LazyColumn scroll must settle within $maxWaitFrames frames (idx=${listState?.firstVisibleItemIndex}, off=${listState?.firstVisibleItemScrollOffset})",
                listState?.isScrollInProgress != true,
            )
            if (postSettleFrames > 0) {
                img = renderFrames(postSettleFrames)
            }
            return img ?: renderFrames(1)
        }

        fun wheelScrollUpUntilSettled(
            position: Offset,
            burstSteps: Int,
            deltaYPerStep: Float,
            minScrolledDeltaPx: Int,
            densityScale: Float = 1f,
            maxBursts: Int = 4,
            postSettleFrames: Int = 5,
            onBurstStep: ((burst: Int, step: Int, img: SkiaImage) -> Unit)? = null,
        ): SkiaImage {
            val startScrolledPx = scrolledPixelsFromBottom(densityScale)
            var img: SkiaImage? = null
            for (burst in 1..maxBursts) {
                val beforeBurstPx = scrolledPixelsFromBottom(densityScale)
                for (step in 1..burstSteps) {
                    nowNs += 16_000_000L
                    scene.sendPointerEvent(
                        eventType = PointerEventType.Scroll,
                        position = position,
                        scrollDelta = Offset(0f, deltaYPerStep),
                        timeMillis = nowNs / 1_000_000L,
                    )
                    val rendered = scene.render(nowNs)
                    img = rendered
                    onBurstStep?.invoke(burst, step, rendered)
                }
                img = waitForScrollSettle(maxWaitFrames = 45, postSettleFrames = postSettleFrames)
                val nowScrolledPx = scrolledPixelsFromBottom(densityScale)
                if (nowScrolledPx - startScrolledPx >= minScrolledDeltaPx || nowScrolledPx == beforeBurstPx) {
                    break
                }
            }
            return img!!
        }

        fun close() {
            scene.close()
        }
    }

    private fun buildScrollTestMessages(): List<ReproMessage> {
        // Chronological order (index 0 = oldest/top, index last = newest/bottom)
        // reverseLayout=true places newest at bottom (revIdx=0) and oldest at top (revIdx=last).
        // Viewport=500, bottomPadding=76, topPadding=62 -> visible height from y=0..424.
        // Each item = 100dp ->
        //   revIdx 0 (msg[11]): y = 324..424
        //   revIdx 1 (msg[10]): y = 224..324
        //   revIdx 2 (msg[9]):  y = 124..224
        //   revIdx 3 (msg[8]):  y = 24..124  <-- behind TopBar lower half & edge blur
        //   revIdx 4 (msg[7]):  y = -76..24  <-- behind TopBar upper half
        // Scrolling UP (into older messages, higher revIdx):
        //   revIdx 5..8 (msg[6..3]): BRIGHT BLUE (#2979FF)
        //   revIdx 9..11 (msg[2..0]): TRANSPARENT (reveals pure GREEN wallpaper #00C853)
        return listOf(
            ReproMessage("m0_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m1_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m2_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m3_blue", Color(0xFF2979FF), heightDp = 100),
            ReproMessage("m4_blue", Color(0xFF2979FF), heightDp = 100),
            ReproMessage("m5_blue", Color(0xFF2979FF), heightDp = 100),
            ReproMessage("m6_blue", Color(0xFF2979FF), heightDp = 100),
            ReproMessage("m7_red_top", Color(0xFFFF1744), heightDp = 100),
            ReproMessage("m8_red_top", Color(0xFFFF1744), heightDp = 100),
            ReproMessage("m9_mid_white", Color(0xFFF5F5F5), heightDp = 100),
            ReproMessage("m10_low_blue", Color(0xFF2979FF), heightDp = 100),
            ReproMessage("m11_bot_red", Color(0xFFFF1744), heightDp = 100),
        )
    }

    private fun runScenario1WheelAndProgrammaticScroll(
        style: GlassMaterialStyle,
        scrollConfigPlatform: String? = null,
    ) {
        val label = if (scrollConfigPlatform != null) "$style/$scrollConfigPlatform" else "$style"
        println("\n==================== SCENARIO 1 ($label) ====================")
        val h = buildExactChatScrollScene(
            materialStyle = style,
            densityScale = 1f,
            initialMessages = buildScrollTestMessages(),
            scrollConfigPlatform = scrollConfigPlatform,
        )
        try {
            // Initial settle frames
            var img = h.renderFrames(4)
            val initUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val initLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            val initEdge = readRegionAvgRgb(img, 100, 52, 380, 62)
            println("[$label] INIT: upper=$initUpper lower=$initLower edge=$initEdge")
            println("[$label] INIT list: firstIdx=${h.listState!!.firstVisibleItemIndex} firstOff=${h.listState!!.firstVisibleItemScrollOffset} vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }}")
            println("[$label] INIT ${dumpSinglePass("root", h.rootBackdrop)} ${dumpSinglePass("chat", h.chatBackdrop)}")
            println("[$label] INIT ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")

            assertTrue(
                "[$label] Initial TopBar upper half must show RED tint (got $initUpper)",
                initUpper.r > initUpper.b + 30.0 && initUpper.r > initUpper.g + 20.0,
            )
            assertTrue(
                "[$label] Initial TopBar lower half must show RED tint (got $initLower)",
                initLower.r > initLower.b + 30.0 && initLower.r > initLower.g + 20.0,
            )

            // --- Phase A: Mouse Wheel Scroll (PointerEventType.Scroll) ---
            // Dispatch wheel bursts (6 * -2f = -12 units/burst -> ~300px Windows, ~268px Linux, 2 bursts = 240px macOS)
            // so TopBar lands squarely on BLUE (m3..m6) across all desktop ScrollConfig scales, and wait until
            // smooth wheel scrolling fully settles (releasing MutatePriority.UserInput) before Phase B.
            img = h.wheelScrollUpUntilSettled(
                position = Offset(240f, 250f),
                burstSteps = 6,
                deltaYPerStep = -2f,
                minScrolledDeltaPx = 220,
                densityScale = 1f,
                maxBursts = 4,
                postSettleFrames = 5,
            ) { burst, step, frameImg ->
                if (step == 1 || step == 6) {
                    val u = readRegionAvgRgb(frameImg, 100, 10, 380, 24)
                    val l = readRegionAvgRgb(frameImg, 100, 28, 380, 44)
                    println("[$label] WHEEL b=$burst step=$step scrolling=${h.listState!!.isScrollInProgress} idx=${h.listState!!.firstVisibleItemIndex} off=${h.listState!!.firstVisibleItemScrollOffset} upper=$u lower=$l")
                }
            }
            val afterWheelIdx = h.listState!!.firstVisibleItemIndex
            val afterWheelOff = h.listState!!.firstVisibleItemScrollOffset
            val wheelUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val wheelLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            val wheelEdge = readRegionAvgRgb(img, 100, 52, 380, 62)
            val belowBar = readRegionAvgRgb(img, 100, 75, 380, 95)
            println("[$label] AFTER WHEEL SETTLED: idx=$afterWheelIdx off=$afterWheelOff vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} upper=$wheelUpper lower=$wheelLower edge=$wheelEdge belowBar=$belowBar ${dumpSinglePass("chat", h.chatBackdrop)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
            assertTrue(
                "[$label] Mouse wheel must actually scroll list (idx=$afterWheelIdx off=$afterWheelOff)",
                afterWheelIdx > 0 || afterWheelOff > 40,
            )
            assertTrue(
                "[$label] After wheel scroll onto BLUE, TopBar UPPER half must show BLUE with NO RED ghost (got $wheelUpper)",
                wheelUpper.b > wheelUpper.r + 30.0 && wheelUpper.b > wheelUpper.g + 20.0,
            )
            assertTrue(
                "[$label] After wheel scroll onto BLUE, TopBar LOWER half must show BLUE with NO RED ghost (got $wheelLower)",
                wheelLower.b > wheelLower.r + 30.0 && wheelLower.b > wheelLower.g + 20.0,
            )
            assertTrue(
                "[$label] After wheel scroll onto BLUE, Top EdgeBlur must show BLUE with NO RED ghost (got $wheelEdge)",
                wheelEdge.b > wheelEdge.r + 20.0,
            )

            // --- Phase B: Programmatic scrollToItem into pure GREEN wallpaper (m0..m2 transparent) ---
            h.scope!!.launch { h.listState!!.scrollToItem(9, 0) }
            for (f in 1..5) {
                img = h.renderFrames(1)
                val u = readRegionAvgRgb(img, 100, 10, 380, 24)
                val l = readRegionAvgRgb(img, 100, 28, 380, 44)
                val e = readRegionAvgRgb(img, 100, 52, 380, 62)
                println("[$label] SCROLL_TO_WP settle+$f: vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} upper=$u lower=$l edge=$e ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
            }
            val wpUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val wpLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            val wpEdge = readRegionAvgRgb(img, 100, 52, 380, 62)
            assertTrue(
                "[$label] After scrollToItem onto pure GREEN wallpaper, TopBar UPPER must be GREEN (no RED/BLUE ghost, got $wpUpper)",
                wpUpper.g > wpUpper.r + 25.0 && wpUpper.g > wpUpper.b + 25.0,
            )
            assertTrue(
                "[$label] After scrollToItem onto pure GREEN wallpaper, TopBar LOWER must be GREEN (no RED/BLUE ghost, got $wpLower)",
                wpLower.g > wpLower.r + 25.0 && wpLower.g > wpLower.b + 25.0,
            )
            assertTrue(
                "[$label] After scrollToItem onto pure GREEN wallpaper, EdgeBlur must be GREEN (got $wpEdge)",
                wpEdge.g > wpEdge.r + 25.0 && wpEdge.g > wpEdge.b + 25.0,
            )

            // --- Phase C: Programmatic animateScrollToItem back to RED (item 0) ---
            h.scope!!.launch { h.listState!!.animateScrollToItem(0, 0) }
            for (f in 1..40) {
                img = h.renderFrames(1)
                if (f == 1 || f == 10 || f == 20 || f == 40) {
                    val u = readRegionAvgRgb(img, 100, 10, 380, 24)
                    val l = readRegionAvgRgb(img, 100, 28, 380, 44)
                    println("[$label] ANIM_SCROLL f=$f scrolling=${h.listState!!.isScrollInProgress} idx=${h.listState!!.firstVisibleItemIndex} upper=$u lower=$l ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
                }
            }
            val backUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val backLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            assertTrue(
                "[$label] After animateScrollToItem back to RED, TopBar UPPER must be RED (got $backUpper)",
                backUpper.r > backUpper.g + 20.0 && backUpper.r > backUpper.b + 30.0,
            )
            assertTrue(
                "[$label] After animateScrollToItem back to RED, TopBar LOWER must be RED (got $backLower)",
                backLower.r > backLower.g + 20.0 && backLower.r > backLower.b + 30.0,
            )
        } finally {
            h.close()
        }
    }

    @Test
    fun scenario1_topBarAndEdgeBlurRealTimeRefreshAcrossWheelAndProgrammaticScroll() {
        for (style in listOf(GlassMaterialStyle.LIQUID, GlassMaterialStyle.FROSTED)) {
            runScenario1WheelAndProgrammaticScroll(style = style)
        }
    }

    @Test
    fun scenario1b_tallStickerAndHiDpiScrollBehindTopBar() {
        // Matrix probe: exact Scenario 1b across density (1.5f vs 1.0f) and LazyColumn/item graphicsLayer combos!
        val configs = listOf(
            Triple(1.5f, true, true),
            Triple(1.0f, true, true),
            Triple(1.5f, false, true),
            Triple(1.5f, true, false),
            Triple(1.5f, false, false),
        )
        val failures = mutableListOf<String>()
        for ((scale, useListGl, useItemGl) in configs) {
            val tag = "scale=$scale listGL=$useListGl itemGL=$useItemGl"
            println("\n==================== SCENARIO 1b ($tag) ====================")
            val msgs = listOf(
                ReproMessage("m0_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m1_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m2_blue", Color(0xFF2979FF), heightDp = 220),
                ReproMessage("m3_tall_red_sticker", Color(0xFFFF1744), heightDp = 260),
                ReproMessage("m4_white", Color(0xFFFFFFFF), heightDp = 200),
            )
            val h = buildExactChatScrollScene(
                materialStyle = GlassMaterialStyle.LIQUID,
                densityScale = scale,
                initialMessages = msgs,
                useLazyColumnGraphicsLayer = useListGl,
                usePerItemGraphicsLayer = useItemGl,
            )
            try {
                var img: SkiaImage? = null
                fun rect(im: SkiaImage, l: Int, t: Int, r: Int, b: Int) = readRegionAvgRgb(
                    im,
                    (l * scale).toInt(),
                    (t * scale).toInt(),
                    (r * scale).toInt(),
                    (b * scale).toInt(),
                )
                for (f in 1..4) {
                    val frameImg = h.renderFrames(1)
                    img = frameImg
                    println("[$tag] INIT+$f: upper=${rect(frameImg, 100, 10, 380, 24)} lower=${rect(frameImg, 100, 28, 380, 44)} ${dumpSinglePass("root", h.rootBackdrop)} ${dumpSinglePass("chat", h.chatBackdrop)} ${readGraphicsLayerTopRgb(h.chatBackdrop, scale)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
                }
                val initU = rect(img!!, 100, 10, 380, 24)
                assertTrue("[$tag] Initial tall RED sticker must tint TopBar (upper=$initU)", initU.r > initU.g + 20.0)

                // Scroll so tall red sticker scrolls completely out and GREEN wallpaper replaces it
                h.scope!!.launch { h.listState!!.scrollToItem(3, 180) }
                for (f in 1..5) {
                    val frameImg = h.renderFrames(1)
                    img = frameImg
                    println("[$tag] POST-SCROLL+$f: upper=${rect(frameImg, 100, 10, 380, 24)} lower=${rect(frameImg, 100, 28, 380, 44)} edge=${rect(frameImg, 100, 52, 380, 62)} below=${rect(frameImg, 100, 80, 380, 105)} vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} ${dumpSinglePass("root", h.rootBackdrop)} ${dumpSinglePass("chat", h.chatBackdrop)} ${readGraphicsLayerTopRgb(h.chatBackdrop, scale)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
                }
                val postImg = requireNotNull(img)
                val postU = rect(postImg, 100, 10, 380, 24)
                val postL = rect(postImg, 100, 28, 380, 44)
                if (!(postU.g > postU.r + 25.0 && postL.g > postL.r + 25.0)) {
                    failures.add("$tag -> FROZEN RED: upper=$postU lower=$postL")
                }
            } finally {
                h.close()
            }
        }
        assertTrue("FROZEN GLASS REPRODUCED IN:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun scenario1c_mouseWheelSettleAndPostBlinkWheelSettle() {
        println("\n==================== SCENARIO 1c (Mouse Wheel Settle + Post-Blink Wheel Settle) ====================")
        val h = buildExactChatScrollScene(
            materialStyle = GlassMaterialStyle.LIQUID,
            densityScale = 1.5f,
            initialMessages = buildScrollTestMessages(),
        )
        val scale = 1.5f
        try {
            var img = h.renderFrames(4)
            fun rect(l: Int, t: Int, r: Int, b: Int) = readRegionAvgRgb(
                img,
                (l * scale).toInt(),
                (t * scale).toInt(),
                (r * scale).toInt(),
                (b * scale).toInt(),
            )
            println("INIT: upper=${rect(100, 10, 380, 24)} ${dumpSinglePass("chat", h.chatBackdrop)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")

            // 5 idle cursor blinks advance chat.recordVersion while contentKey unchanged!
            for (i in 1..5) {
                h.chatBlinkTick += 1
                img = h.renderFrames(1)
            }
            println("POST-BLINK: ${dumpSinglePass("chat", h.chatBackdrop)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")

            // Scroll wheel burst(s) past m7_red_top onto BLUE/GREEN across all desktop ScrollConfig scales, then settle!
            img = h.wheelScrollUpUntilSettled(
                position = Offset(240f * scale, 250f * scale),
                burstSteps = 6,
                deltaYPerStep = -2f,
                minScrolledDeltaPx = (220 * scale).toInt(),
                densityScale = scale,
                maxBursts = 4,
                postSettleFrames = 5,
            )
            val settledU = rect(100, 10, 380, 24)
            val settledL = rect(100, 28, 380, 44)
            val below = rect(100, 80, 380, 105)
            println("FINAL SETTLED WHEEL: scrolling=${h.listState!!.isScrollInProgress} upper=$settledU lower=$settledL below=$below ${dumpSinglePass("chat", h.chatBackdrop)} ${readGraphicsLayerTopRgb(h.chatBackdrop, scale)} ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
            assertTrue("Settled mouse wheel TopBar UPPER must match BLUE/GREEN with NO RED ghost (upper=$settledU below=$below)", settledU.r < 60.0)
            assertTrue("Settled mouse wheel TopBar LOWER must match BLUE/GREEN with NO RED ghost (lower=$settledL below=$below)", settledL.r < 60.0)
        } finally {
            h.close()
        }
    }

    @Test
    fun scenario2_stickerPanelOpenWithDisplacementAndScrollBehindHeader() {
        println("\n==================== SCENARIO 2 (StickerPanel + Displacement + Scroll) ====================")
        // Place bright BLUE bubble right where StickerPanel top header will sit (y = 228..280)
        // Panel sits at bottom = 72dp, height = 200dp -> y = 228..428.
        // With displacement, LazyColumn shifts UP by ~206dp when StickerPanel opens!
        // So initially at y = 224..324 is m10 (BLUE), while items shifted into y=228..280 after opening are m11 (RED) / bottom padding (GREEN wallpaper)!
        val msgs = listOf(
            ReproMessage("m_wp_a", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m_wp_b", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m0_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m1_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
            ReproMessage("m2_red", Color(0xFFFF1744), heightDp = 120),
            ReproMessage("m3_red", Color(0xFFFF1744), heightDp = 120),
            ReproMessage("m4_blue_pre_open", Color(0xFF2979FF), heightDp = 120),
            ReproMessage("m5_blue_pre_open", Color(0xFF2979FF), heightDp = 120),
            ReproMessage("m6_green_wp", Color.Transparent, heightDp = 120, transparentWallpaper = true),
        )
        val h = buildExactChatScrollScene(
            materialStyle = GlassMaterialStyle.LIQUID,
            densityScale = 1f,
            wallpaperColor = 0xFF00C853.toInt(),
            initialMessages = msgs,
        )
        try {
            var img = h.renderFrames(4)
            val preBehindPanelHeader = readRegionAvgRgb(img, 100, 236, 380, 268)
            println("PRE-OPEN behind StickerPanel header (y=236..268): $preBehindPanelHeader vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }}")

            // Open StickerPanel -> triggers WarmDropletAdhesionPanelHost + ComposerListDisplacement!
            h.showStickerPanel = true
            for (f in 1..50) {
                img = h.renderFrames(1)
                if (f in listOf(1, 2, 5, 15, 30, 50)) {
                    val hdr = readRegionAvgRgb(img, 100, 236, 380, 268)
                    val topU = readRegionAvgRgb(img, 100, 10, 380, 24)
                    println("OPEN f=$f stickerHdr=$hdr topBar=$topU ${dumpCachedBackdrop("sticker", h.stickerCachedBackdrop)}")
                }
            }
            // Scroll chat while StickerPanel is open so BLUE scrolls completely out and RED (m3_red) sits behind StickerPanel header!
            // With settledBottomPadding = 282dp, offset = -120..0 sits at y = 218..338 (behind StickerPanel header y=236..268).
            // Lazy indices: 0=bottom_anchor, 1=m6_green_wp, 2=m5_blue, 3=m4_blue, 4=m3_red, 5=m2_red, 6=m1_wp, 7=m0_wp, 8=m_wp_b, 9=m_wp_a.
            h.scope!!.launch { h.listState!!.scrollToItem(5, 0) }
            for (f in 1..5) {
                img = h.renderFrames(1)
                val hdr = readRegionAvgRgb(img, 100, 236, 380, 268)
                val mid = readRegionAvgRgb(img, 100, 300, 380, 360)
                println("OPEN+SCROLL_TO_RED f=$f stickerHdr=$hdr stickerMid=$mid vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} ${dumpSinglePass("chat", h.chatBackdrop)} ${dumpCachedBackdrop("sticker", h.stickerCachedBackdrop)}")
            }
            val afterScrollHdr = readRegionAvgRgb(img, 100, 236, 380, 268)
            assertTrue(
                "StickerPanel top glass header must show RED with NO frozen GREEN/BLUE ghost after scroll ($afterScrollHdr)",
                afterScrollHdr.r > afterScrollHdr.g + 40.0 && afterScrollHdr.r > afterScrollHdr.b + 40.0,
            )

            // Also scroll to pure GREEN wallpaper (m1_wp at offset=-120..0, m0_wp at 0..120 -> y=218..338 is 100% GREEN wallpaper!)
            h.scope!!.launch { h.listState!!.scrollToItem(7, 0) }
            for (f in 1..5) {
                img = h.renderFrames(1)
                val hdr = readRegionAvgRgb(img, 100, 236, 380, 268)
                println("OPEN+SCROLL_TO_WP f=$f stickerHdr=$hdr vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} ${dumpCachedBackdrop("sticker", h.stickerCachedBackdrop)}")
            }
            val wpHdr = readRegionAvgRgb(img, 100, 236, 380, 268)
            assertTrue(
                "StickerPanel top glass header must show GREEN wallpaper with NO BLUE/RED ghost ($wpHdr)",
                wpHdr.g > wpHdr.b + 20.0 && wpHdr.g > wpHdr.r + 20.0,
            )
        } finally {
            h.close()
        }
    }

    @Test
    fun scenario3_roomSwitchMessageArrivalReactionJumpPillRoomsPaneAndPopup() {
        println("\n==================== SCENARIO 3 (Room Switch / Arrival / Reaction / Floating Pill / RoomsPane / Popup) ====================")
        // Part A: Room switch RED -> GREEN + Floating Jump Pill + Bottom Composer + TopBar + EdgeBlur
        val redRoomMsgs = (0..8).map { ReproMessage("r1_$it", Color(0xFFFF1744), heightDp = 100) }
        val greenRoomMsgs = (0..8).map { ReproMessage("r2_$it", Color(0xFF00E676), heightDp = 100) }
        val h = buildExactChatScrollScene(
            materialStyle = GlassMaterialStyle.LIQUID,
            densityScale = 1f,
            wallpaperColor = 0xFF101010.toInt(),
            initialMessages = redRoomMsgs,
        )
        h.showFloatingJumpPill = true
        try {
            var img = h.renderFrames(4)
            // Scroll up 1 item so RED messages sit behind BOTH TopBar AND BottomComposer!
            h.scope!!.launch { h.listState!!.scrollToItem(2, 0) }
            img = h.renderFrames(4)
            val r1Top = readRegionAvgRgb(img, 100, 12, 380, 42)
            val r1Comp = readRegionAvgRgb(img, 100, 448, 380, 484)
            val r1Jump = readRegionAvgRgb(img, 370, 238, 445, 262)
            val r1Edge = readRegionAvgRgb(img, 100, 52, 380, 62)
            println("ROOM1(RED): top=$r1Top comp=$r1Comp jump=$r1Jump edge=$r1Edge")
            assertTrue("Room1 TopBar must be RED ($r1Top)", r1Top.r > r1Top.g + 25.0)
            assertTrue("Room1 Composer must be RED ($r1Comp)", r1Comp.r > r1Comp.g + 25.0)
            assertTrue("Room1 Floating JumpPill must be RED ($r1Jump)", r1Jump.r > r1Jump.g + 25.0)

            // Switch to Room 2 (GREEN) — simulate real ChatPane room switch (roomId changes + messages change + contentReveal 0 -> 1)
            h.roomId = 2L
            h.messages = greenRoomMsgs
            h.contentReveal = 0f
            h.renderFrames(1)
            h.contentReveal = 0.5f
            h.renderFrames(1)
            h.contentReveal = 1f
            for (f in 1..5) {
                img = h.renderFrames(1)
                val top = readRegionAvgRgb(img, 100, 12, 380, 42)
                val comp = readRegionAvgRgb(img, 100, 448, 380, 484)
                val jump = readRegionAvgRgb(img, 370, 238, 445, 262)
                val edge = readRegionAvgRgb(img, 100, 52, 380, 62)
                println("ROOM2(GREEN) settle+$f: top=$top comp=$comp jump=$jump edge=$edge ${dumpCachedBackdrop("header", h.headerCachedBackdrop)} ${dumpCachedBackdrop("composer", h.composerCachedBackdrop)}")
            }
            val r2Top = readRegionAvgRgb(img, 100, 12, 380, 42)
            val r2Comp = readRegionAvgRgb(img, 100, 448, 380, 484)
            val r2Jump = readRegionAvgRgb(img, 370, 238, 445, 262)
            val r2Edge = readRegionAvgRgb(img, 100, 52, 380, 62)
            assertTrue("Room2 TopBar must switch 100% to GREEN ($r2Top)", r2Top.g > r2Top.r + 25.0)
            assertTrue("Room2 Composer must switch 100% to GREEN ($r2Comp)", r2Comp.g > r2Comp.r + 25.0)
            assertTrue("Room2 JumpPill must switch 100% to GREEN ($r2Jump)", r2Jump.g > r2Jump.r + 25.0)
            assertTrue("Room2 EdgeBlur must switch 100% to GREEN ($r2Edge)", r2Edge.g > r2Edge.r + 20.0)

            // Same-room reaction/edit on scrolled-up bottom visible message behind Composer (index 7 in greenRoomMsgs -> BLUE)
            h.messages = greenRoomMsgs.mapIndexed { idx, m ->
                if (idx >= 6) m.copy(color = Color(0xFF2979FF), reactions = "👍x1") else m
            }
            for (f in 1..5) {
                img = h.renderFrames(1)
                val comp = readRegionAvgRgb(img, 100, 448, 380, 484)
                println("REACTION_UPDATE+$f: comp=$comp ${dumpCachedBackdrop("composer", h.composerCachedBackdrop)}")
            }
            val reactComp = readRegionAvgRgb(img, 100, 448, 380, 484)
            assertTrue("Composer must refresh to BLUE on bottom message reaction/edit ($reactComp)", reactComp.b > reactComp.g + 20.0)
        } finally {
            h.close()
        }

        // Part B: PopupWindowAlignedBackdrop + RoomsPane static sidebar wallpaper switch
        var sceneColor by mutableStateOf(Color(0xFFFF1744))
        var popupOpen by mutableStateOf(false)
        var popupEpoch by mutableIntStateOf(0)
        var wpColor by mutableIntStateOf(0xFFFF1744.toInt())
        var popupBackdropRef: PopupWindowAlignedBackdrop? = null
        var sceneCtrlRef: WindowSceneBackdropController? = null
        val popupScene = ImageComposeScene(width = 440, height = 300, density = Density(1f)) {
            val wp = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = wpColor, secondaryColor = wpColor)
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wp,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                CompositionLocalProvider(
                    LocalWindowHibernating provides false,
                    LocalWindowDeepHibernating provides false,
                ) {
                    val liuli = LocalLiuliPalette.current
                    val sharedRoot = rememberSinglePassLayerBackdrop()
                    val windowSceneBd = rememberSinglePassLayerBackdrop()
                    val sceneCtrl = remember(windowSceneBd) { WindowSceneBackdropController(windowSceneBd) }
                    sceneCtrlRef = sceneCtrl
                    val rootCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                    val staticSnap = rememberStaticPanelWallpaperSnapshot(
                        wallpaper = wp,
                        imageBitmap = null,
                        liuli = liuli,
                        rootCoordsProvider = { rootCoordsRef[0] },
                    )
                    CompositionLocalProvider(
                        LocalLiquidRootBackdrop provides sharedRoot,
                        LocalPreBlurredPanelSnapshot provides staticSnap,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .singlePassLayerBackdrop(
                                        backdrop = sceneCtrl.backdrop,
                                        enabledProvider = { sceneCtrl.hasActivePopup },
                                    ),
                            ) {
                                WallpaperLayer(
                                    wallpaper = wp,
                                    singlePassBackdrop = sharedRoot,
                                    onRootCoordinatesChanged = { rootCoordsRef[0] = it },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Row(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                    // RoomsPane sidebar glass (GlassPanelRole.PANEL)
                                    GlassPanel(
                                        role = GlassPanelRole.PANEL,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.width(160.dp).fillMaxHeight(),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(sceneColor))
                                }
                            }
                            if (popupOpen) {
                                val popupBd = remember(popupEpoch, sceneCtrl) {
                                    PopupWindowAlignedBackdrop(
                                        delegate = sceneCtrl.backdrop,
                                        popupWindowOriginProvider = { IntOffset.Zero },
                                        minRecordVersionForCapture = sceneCtrl.backdrop.recordVersion,
                                    )
                                }
                                popupBackdropRef = popupBd
                                CompositionLocalProvider(LocalLiquidBackdrop provides popupBd) {
                                    GlassPanel(
                                        role = GlassPanelRole.POPOVER,
                                        elevated = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 30.dp)
                                            .size(width = 160.dp, height = 120.dp),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            fun step(n: Int): SkiaImage {
                var img: SkiaImage? = null
                repeat(n) {
                    nowNs += 16_000_000L
                    img = popupScene.render(nowNs)
                }
                return img!!
            }
            var img = step(4)
            val sidebarRed = readRegionAvgRgb(img, 30, 60, 140, 220)
            println("ROOMS_PANE(RED): $sidebarRed")
            assertTrue("RoomsPane sidebar must show RED wallpaper ($sidebarRed)", sidebarRed.r > sidebarRed.g + 20.0)

            // Open Popup over RED scene
            sceneCtrlRef!!.acquire()
            popupEpoch += 1
            popupOpen = true
            img = step(4)
            val popupRed = readRegionAvgRgb(img, 270, 110, 390, 190)
            println("POPUP(RED): $popupRed caps=${popupBackdropRef?.snapshotCaptureCount}")
            assertTrue("Popup over RED must show RED ($popupRed)", popupRed.r > popupRed.g + 20.0)

            // Close popup, change scene & wallpaper to GREEN, reopen popup
            popupOpen = false
            sceneCtrlRef.release()
            sceneColor = Color(0xFF00E676)
            wpColor = 0xFF00E676.toInt()
            img = step(6)
            val sidebarGreen = readRegionAvgRgb(img, 30, 60, 140, 220)
            println("ROOMS_PANE(GREEN): $sidebarGreen")
            assertTrue("RoomsPane sidebar must refresh to GREEN wallpaper ($sidebarGreen)", sidebarGreen.g > sidebarGreen.r + 20.0)

            sceneCtrlRef.acquire()
            popupEpoch += 1
            popupOpen = true
            img = step(4)
            val popupGreen = readRegionAvgRgb(img, 270, 110, 390, 190)
            println("POPUP(GREEN): $popupGreen caps=${popupBackdropRef?.snapshotCaptureCount}")
            assertTrue("Popup over GREEN must show GREEN ($popupGreen)", popupGreen.g > popupGreen.r + 20.0)
        } finally {
            popupScene.close()
        }
    }

    private fun runScenario4IdleHoverAndSubsequentScroll(scrollConfigPlatform: String? = null) {
        val tag = scrollConfigPlatform ?: "host"
        println("\n==================== SCENARIO 4 ($tag: Idle Hover / Cursor Blink + Subsequent Scroll & Switch) ====================")
        val h = buildExactChatScrollScene(
            materialStyle = GlassMaterialStyle.LIQUID,
            densityScale = 1f,
            initialMessages = buildScrollTestMessages(),
            scrollConfigPlatform = scrollConfigPlatform,
        )
        try {
            var img = h.renderFrames(4)
            val hdrBd = h.headerCachedBackdrop!!
            val compBd = h.composerCachedBackdrop!!
            val hdrCapsInit = hdrBd.snapshotCaptureCount
            val compCapsInit = compBd.snapshotCaptureCount
            println("[$tag] SETTLED INIT: hdrCaps=$hdrCapsInit compCaps=$compCapsInit ${dumpCachedBackdrop("header", hdrBd)}")

            // Simulate 12 hover redraws + 12 cursor-blink chatLayer redraws while settled
            for (i in 1..12) {
                h.hoverTick += 1
                h.chatBlinkTick += 1
                img = h.renderFrames(1)
            }
            println("[$tag] AFTER 12 IDLE/BLINK FRAMES: hdrCaps=${hdrBd.snapshotCaptureCount} compCaps=${compBd.snapshotCaptureCount} chatRecVer=${h.chatBackdrop!!.recordVersion}")
            assertEquals("[$tag] Header must NOT re-capture during idle hover/cursor blink", hdrCapsInit, hdrBd.snapshotCaptureCount)
            assertEquals("[$tag] Composer must NOT re-capture during idle hover/cursor blink", compCapsInit, compBd.snapshotCaptureCount)

            // Subsequent mouse-wheel scroll MUST STILL update 100% to BLUE/GREEN once settled
            // (scroll at least 220px past m7_red_top on all desktop ScrollConfigs: Windows/Linux/macOS)!
            img = h.wheelScrollUpUntilSettled(
                position = Offset(240f, 250f),
                burstSteps = 5,
                deltaYPerStep = -2f,
                minScrolledDeltaPx = 220,
                densityScale = 1f,
                maxBursts = 4,
                postSettleFrames = 5,
            )
            val afterScrollUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val afterScrollLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            println("[$tag] POST-IDLE SCROLL SETTLED: scrolling=${h.listState!!.isScrollInProgress} scrolledPx=${h.scrolledPixelsFromBottom(1f)} upper=$afterScrollUpper lower=$afterScrollLower ${dumpCachedBackdrop("header", hdrBd)}")
            assertTrue("[$tag] Post-idle wheel scroll TopBar UPPER must update to BLUE/GREEN with NO RED ghost ($afterScrollUpper)", afterScrollUpper.r < 60.0)
            assertTrue("[$tag] Post-idle wheel scroll TopBar LOWER must update to BLUE/GREEN with NO RED ghost ($afterScrollLower)", afterScrollLower.r < 60.0)

            // More idle ticks, then room switch to GREEN
            val capsBeforeIdle2 = hdrBd.snapshotCaptureCount
            for (i in 1..8) {
                h.hoverTick += 1
                h.chatBlinkTick += 1
                img = h.renderFrames(1)
            }
            assertEquals("[$tag] Second idle phase must NOT re-capture", capsBeforeIdle2, hdrBd.snapshotCaptureCount)

            h.roomId = 99L
            h.messages = (0..8).map { ReproMessage("g_$it", Color(0xFF00E676), heightDp = 100) }
            img = h.renderFrames(5)
            val afterSwitchUpper = readRegionAvgRgb(img, 100, 10, 380, 24)
            val afterSwitchLower = readRegionAvgRgb(img, 100, 28, 380, 44)
            println("[$tag] POST-IDLE ROOM SWITCH: upper=$afterSwitchUpper lower=$afterSwitchLower ${dumpCachedBackdrop("header", h.headerCachedBackdrop)}")
            assertTrue("[$tag] Post-idle room switch TopBar UPPER must update to GREEN ($afterSwitchUpper)", afterSwitchUpper.g > afterSwitchUpper.b + 25.0 && afterSwitchUpper.g > afterSwitchUpper.r + 25.0)
            assertTrue("[$tag] Post-idle room switch TopBar LOWER must update to GREEN ($afterSwitchLower)", afterSwitchLower.g > afterSwitchLower.b + 25.0 && afterSwitchLower.g > afterSwitchLower.r + 25.0)
        } finally {
            h.close()
        }
    }

    @Test
    fun scenario4_idleHoverAndCursorBlinkZeroStormThenSubsequentScrollAndRoomSwitch() {
        runScenario4IdleHoverAndSubsequentScroll()
    }

    @Test
    fun probe_exactFrameExecutionOrderOfFrozenSnapshot() {
        println("\n==================== FORENSIC EXECUTION ORDER PROBE ====================")
        val msgs = listOf(
            ReproMessage("m0_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
            ReproMessage("m1_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
            ReproMessage("m2_blue", Color(0xFF2979FF), heightDp = 220),
            ReproMessage("m3_tall_red_sticker", Color(0xFFFF1744), heightDp = 260),
            ReproMessage("m4_white", Color(0xFFFFFFFF), heightDp = 200),
        )
        var listStateRef: LazyListState? = null
        var scopeRef: CoroutineScope? = null
        var chatBdRef: SinglePassLayerBackdrop? = null
        var rootBdRef: SinglePassLayerBackdrop? = null
        var hdrBdRef: CachedCombinedRegionBackdrop? = null
        var frameLabel = "INIT"

        val scene = ImageComposeScene(width = 480, height = 500, density = Density(1f)) {
            val wallpaper = ChatWallpaper(
                type = ChatWallpaperType.SOLID,
                primaryColor = 0xFF00C853.toInt(),
                secondaryColor = 0xFF00C853.toInt(),
            )
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = wallpaper,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
            ) {
                CompositionLocalProvider(
                    LocalWindowHibernating provides false,
                    LocalWindowDeepHibernating provides false,
                ) {
                    val sharedRoot = rememberSinglePassLayerBackdrop()
                    rootBdRef = sharedRoot
                    CompositionLocalProvider(LocalLiquidRootBackdrop provides sharedRoot) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            WallpaperLayer(
                                wallpaper = wallpaper,
                                singlePassBackdrop = sharedRoot,
                                modifier = Modifier.fillMaxSize(),
                            )
                            val listState = rememberLazyListState()
                            val scope = rememberCoroutineScope()
                            listStateRef = listState
                            scopeRef = scope
                            val chatBd = rememberSinglePassLayerBackdrop()
                            chatBdRef = chatBd
                            val sources = remember(sharedRoot, chatBd, listState) {
                                GlassBackdropRegionSources(
                                    first = sharedRoot,
                                    second = chatBd,
                                    contentKeyProvider = {
                                        val k = "${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset}"
                                        println("  [$frameLabel] contentKeyProvider() -> $k (snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId}, chatRecVer=${chatBd.recordVersion}, chatVerified=${chatBd.lastVerifiedSnapshotId})")
                                        k
                                    },
                                    bypassCacheProvider = { listState.isScrollInProgress },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        if (frameLabel == "SCROLL+1") {
                                            println("  [$frameLabel] BEFORE_EDGE_FADE_NODE stack:\n" + Thread.currentThread().stackTrace.take(36).joinToString("\n") { "      at $it" })
                                        }
                                        println("  [$frameLabel] BEFORE_EDGE_FADE_NODE snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId} chatRecVer=${chatBd.recordVersion}")
                                    }
                                    .chatMessageEdgeFadeAndBackdrop(
                                        topFadeHeight = 66.dp,
                                        bottomFadeHeight = 78.dp,
                                        backdrop = chatBd,
                                    )
                                    .drawBehind {
                                        println("  [$frameLabel] INSIDE_EDGE_FADE_RECORD_CONTENT snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId} chatRecVer=${chatBd.recordVersion} vis=${listState.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}" }}")
                                    },
                            ) {
                                LazyColumn(
                                    state = listState,
                                    reverseLayout = true,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(top = 62.dp, bottom = 76.dp),
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    item(key = "bottom_anchor") { Spacer(modifier = Modifier.height(0.dp)) }
                                    items(count = msgs.size, key = { revIdx -> msgs[msgs.lastIndex - revIdx].id }) { revIdx ->
                                        val m = msgs[msgs.lastIndex - revIdx]
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(m.heightDp.dp)
                                                .drawBehind {
                                                    if (frameLabel == "SCROLL+1" && m.id == "m2_blue") {
                                                        println("  [$frameLabel] ITEM_DRAW(m2_blue) stack:\n" + Thread.currentThread().stackTrace.take(38).joinToString("\n") { "      at $it" })
                                                    }
                                                    println("  [$frameLabel] ITEM_DRAW id=${m.id} snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId} chatRecVer=${chatBd.recordVersion}")
                                                    if (!m.transparentWallpaper) {
                                                        drawRect(m.color)
                                                    }
                                                },
                                        )
                                    }
                                }
                            }

                            CompositionLocalProvider(LocalGlassBackdropRegionSources provides sources) {
                                val headerCoordsRef = remember { arrayOf<LayoutCoordinates?>(null) }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .zIndex(2f)
                                        .onPlaced { headerCoordsRef[0] = it },
                                ) {
                                    WithCachedRegionBackdrop(
                                        resetKey = 1L,
                                        anchorRegionCoordsProvider = { headerCoordsRef[0] },
                                    ) {
                                        val hbd = LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop
                                        hdrBdRef = hbd
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                .drawBehind {
                                                    println("  [$frameLabel] BEFORE_HEADER_GLASS snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId} chatRecVer=${chatBd.recordVersion} chatVerified=${chatBd.lastVerifiedSnapshotId} ${readGraphicsLayerTopRgb(chatBd, 1f)}")
                                                },
                                        ) {
                                            GlassPanel(
                                                role = GlassPanelRole.CAPSULE,
                                                shape = RoundedCornerShape(23.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(46.dp)
                                                    .drawBehind {
                                                        println("  [$frameLabel] INSIDE_HEADER_GLASS_CONTENT snap=${androidx.compose.runtime.snapshots.Snapshot.current.snapshotId} chatRecVer=${chatBd.recordVersion} ${dumpCachedBackdrop("hdr", hbd)}")
                                                    },
                                            ) {
                                                Box(modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            var nowNs = 0L
            for (f in 1..4) {
                frameLabel = "INIT+$f"
                println("=== RENDER $frameLabel ===")
                nowNs += 16_000_000L
                val img = scene.render(nowNs)
                println("  [$frameLabel] END: screenTop=${readRegionAvgRgb(img, 100, 10, 380, 40)} ${readGraphicsLayerTopRgb(chatBdRef, 1f)} ${dumpCachedBackdrop("hdr", hdrBdRef)}")
            }
            scopeRef!!.launch { listStateRef!!.scrollToItem(3, 180) }
            for (f in 1..3) {
                frameLabel = "SCROLL+$f"
                println("=== RENDER $frameLabel ===")
                nowNs += 16_000_000L
                val img = scene.render(nowNs)
                println("  [$frameLabel] END: screenTop=${readRegionAvgRgb(img, 100, 10, 380, 40)} ${readGraphicsLayerTopRgb(chatBdRef, 1f)} ${dumpCachedBackdrop("hdr", hdrBdRef)}")
            }
            val finalImg = scene.render(nowNs + 16_000_000L)
            val top = readRegionAvgRgb(finalImg, 100, 10, 380, 40)
            assertTrue("Probe expected GREEN after scroll, got $top", top.g > top.r + 25.0)
        } finally {
            scene.close()
        }
    }

    @Test
    fun probe_allGlassSurfacesMatrix() {
        println("\n==================== ALL GLASS SURFACES MATRIX PROBE ====================")
        val results = mutableListOf<String>()

        // 1) Isolated CachedEdgeBlurOverlayNode + Live GPU JumpButton on exact LazyColumn scrollToItem
        run {
            val msgs = listOf(
                ReproMessage("m0_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m1_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m2_blue", Color(0xFF2979FF), heightDp = 220),
                ReproMessage("m3_tall_red", Color(0xFFFF1744), heightDp = 260),
                ReproMessage("m4_white", Color(0xFFFFFFFF), heightDp = 200),
            )
            var listStateRef: LazyListState? = null
            var scopeRef: CoroutineScope? = null
            val scene = ImageComposeScene(width = 480, height = 500, density = Density(1f)) {
                val wp = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF00C853.toInt(), secondaryColor = 0xFF00C853.toInt())
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wp,
                    glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
                ) {
                    CompositionLocalProvider(LocalWindowHibernating provides false, LocalWindowDeepHibernating provides false) {
                        val rootBd = rememberSinglePassLayerBackdrop()
                        val chatBd = rememberSinglePassLayerBackdrop()
                        val listState = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        listStateRef = listState
                        scopeRef = scope
                        val liveCombined = rememberKyantCombinedBackdrop(rootBd, chatBd)
                        CompositionLocalProvider(LocalLiquidRootBackdrop provides rootBd) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                WallpaperLayer(wallpaper = wp, singlePassBackdrop = rootBd, modifier = Modifier.fillMaxSize())
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .chatMessageEdgeFadeAndBackdrop(topFadeHeight = 66.dp, bottomFadeHeight = 78.dp, backdrop = chatBd),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        reverseLayout = true,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(top = 62.dp, bottom = 76.dp),
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        item(key = "bottom_anchor") { Spacer(modifier = Modifier.height(0.dp)) }
                                        items(count = msgs.size, key = { revIdx -> msgs[msgs.lastIndex - revIdx].id }) { revIdx ->
                                            val m = msgs[msgs.lastIndex - revIdx]
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(m.heightDp.dp)
                                                    .then(if (!m.transparentWallpaper) Modifier.background(m.color) else Modifier),
                                            )
                                        }
                                    }
                                }
                                // Left half (x=0..220): Opaque black blocker + CachedEdgeBlurOverlayNode (isolated measurement!)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .size(width = 220.dp, height = 66.dp)
                                        .background(Color.Black)
                                        .liquidChatMessageEdgeBlurOverlay(
                                            contentBackdrop = chatBd,
                                            fromTop = true,
                                            contentKeyProvider = { "${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset}" },
                                            bypassCacheProvider = { listState.isScrollInProgress },
                                        ),
                                )
                                // Right half (x=250..470): LIVE GPU GlassPanel (NO WithCachedRegionBackdrop — uses rememberKyantCombinedBackdrop!)
                                CompositionLocalProvider(LocalLiquidBackdrop provides liveCombined) {
                                    GlassPanel(
                                        role = GlassPanelRole.CAPSULE,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(end = 10.dp, top = 8.dp)
                                            .size(width = 220.dp, height = 46.dp),
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                var img = scene.render(nowNs)
                repeat(3) { nowNs += 16_000_000L; img = scene.render(nowNs) }
                val edgeInit = readRegionAvgRgb(img, 40, 20, 180, 44)
                val liveInit = readRegionAvgRgb(img, 280, 14, 440, 44)
                println("[1. EdgeBlur vs LiveGPU] INIT: isolatedEdgeBlur=$edgeInit liveGpuGlass=$liveInit")

                scopeRef!!.launch { listStateRef!!.scrollToItem(3, 180) }
                repeat(5) { nowNs += 16_000_000L; img = scene.render(nowNs) }
                val edgePost = readRegionAvgRgb(img, 40, 20, 180, 44)
                val livePost = readRegionAvgRgb(img, 280, 14, 440, 44)
                println("[1. EdgeBlur vs LiveGPU] POST-SCROLL+5: isolatedEdgeBlur=$edgePost liveGpuGlass=$livePost")
                if (edgePost.r > 20.0) results.add("CachedEdgeBlurOverlayNode FROZEN STALE RED: $edgePost (expected black/0,0,0)")
                if (!(livePost.g > livePost.r + 25.0)) results.add("LiveGPU GlassPanel FAILED: $livePost")
            } finally {
                scene.close()
            }
        }

        // 2) Async DesktopMediaDecodeClock.bump() inside a LazyColumn item (image finishes decoding from RED placeholder -> GREEN bitmap)
        run {
            var decodedColor by mutableStateOf(Color(0xFFFF1744))
            var headerBdRef: CachedCombinedRegionBackdrop? = null
            val scene = ImageComposeScene(width = 480, height = 500, density = Density(1f)) {
                val wp = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF101010.toInt(), secondaryColor = 0xFF101010.toInt())
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wp,
                    glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
                ) {
                    CompositionLocalProvider(LocalWindowHibernating provides false, LocalWindowDeepHibernating provides false) {
                        val rootBd = rememberSinglePassLayerBackdrop()
                        val chatBd = rememberSinglePassLayerBackdrop()
                        val listState = rememberLazyListState()
                        val sources = remember(rootBd, chatBd, listState) {
                            GlassBackdropRegionSources(
                                first = rootBd,
                                second = chatBd,
                                contentKeyProvider = { "${listState.firstVisibleItemIndex}:${DesktopMediaDecodeClock.version}" },
                                bypassCacheProvider = { listState.isScrollInProgress },
                            )
                        }
                        CompositionLocalProvider(LocalLiquidRootBackdrop provides rootBd, LocalGlassBackdropRegionSources provides sources) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                WallpaperLayer(wallpaper = wp, singlePassBackdrop = rootBd, modifier = Modifier.fillMaxSize())
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .chatMessageEdgeFadeAndBackdrop(topFadeHeight = 66.dp, bottomFadeHeight = 78.dp, backdrop = chatBd),
                                ) {
                                    LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize()) {
                                        items(6) { idx ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(100.dp)
                                                    .graphicsLayer { alpha = 1f }
                                                    .background(decodedColor),
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().zIndex(2f)) {
                                    WithCachedRegionBackdrop(resetKey = 1L) {
                                        headerBdRef = LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop
                                        GlassPanel(
                                            role = GlassPanelRole.CAPSULE,
                                            shape = RoundedCornerShape(23.dp),
                                            modifier = Modifier.fillMaxWidth().padding(10.dp).height(46.dp),
                                        ) { Box(modifier = Modifier.fillMaxSize()) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                var img = scene.render(nowNs)
                repeat(3) { nowNs += 16_000_000L; img = scene.render(nowNs) }
                val initTop = readRegionAvgRgb(img, 100, 18, 380, 48)
                println("[2. MediaDecode inside LazyColumn] INIT: top=$initTop ${dumpCachedBackdrop("hdr", headerBdRef)}")

                // UI-thread decoded image assignment + DesktopMediaDecodeClock.bump() (exact DesktopMediaLoader pattern!)
                decodedColor = Color(0xFF00E676)
                DesktopMediaDecodeClock.bump()
                repeat(5) { nowNs += 16_000_000L; img = scene.render(nowNs) }
                val postTop = readRegionAvgRgb(img, 100, 18, 380, 48)
                val postBelow = readRegionAvgRgb(img, 100, 80, 380, 120)
                println("[2. MediaDecode inside LazyColumn] POST-BUMP+5: top=$postTop below=$postBelow ${dumpCachedBackdrop("hdr", headerBdRef)}")
                if (!(postTop.g > postTop.r + 25.0)) {
                    results.add("DesktopMediaDecodeClock inside LazyColumn FROZEN STALE RED: top=$postTop (below=$postBelow)")
                }
            } finally {
                scene.close()
            }
        }

        // 3) Single-notch mouse wheel scroll & scrollbar dispatchRawDelta crossing RED -> GREEN wallpaper behind TopBar
        run {
            val msgs = listOf(
                ReproMessage("m0_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m1_wp", Color.Transparent, heightDp = 240, transparentWallpaper = true),
                ReproMessage("m2_red", Color(0xFFFF1744), heightDp = 80),
                ReproMessage("m3_white", Color(0xFFFFFFFF), heightDp = 350),
            )
            val h = buildExactChatScrollScene(
                materialStyle = GlassMaterialStyle.LIQUID,
                densityScale = 1f,
                wallpaperColor = 0xFF00C853.toInt(),
                initialMessages = msgs,
            )
            try {
                var img = h.renderFrames(4)
                val initU = readRegionAvgRgb(img, 100, 10, 380, 24)
                val initL = readRegionAvgRgb(img, 100, 28, 380, 44)
                println("[3a. Single Wheel Notch Crossing] INIT: upper=$initU lower=$initL vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }}")
                // Mouse-wheel scroll moves m2_red (y=-6..74) down well below TopBar so m1_wp (GREEN) fills y=0..66
                // across all desktop ScrollConfig scales (Windows/Linux/macOS)!
                img = h.wheelScrollUpUntilSettled(
                    position = Offset(240f, 250f),
                    burstSteps = 3,
                    deltaYPerStep = -2.5f,
                    minScrolledDeltaPx = 140,
                    densityScale = 1f,
                    maxBursts = 3,
                    postSettleFrames = 5,
                )
                val finalU = readRegionAvgRgb(img, 100, 10, 380, 24)
                val finalL = readRegionAvgRgb(img, 100, 28, 380, 44)
                println("[3a. Single Wheel Notch] SETTLED: scrolling=${h.listState!!.isScrollInProgress} upper=$finalU lower=$finalL vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} ${dumpCachedBackdrop("hdr", h.headerCachedBackdrop)}")
                if (!(finalU.g > finalU.r + 25.0 && finalL.g > finalL.r + 25.0)) {
                    results.add("Wheel Notch Settle FROZEN RED: upper=$finalU lower=$finalL")
                }

                // 3b) Scrollbar drag (dispatchRawDelta) back to offset 0 so m2_red covers y=-6..74 (both upper & lower TopBar!)
                h.listState!!.dispatchRawDelta(-220f)
                img = h.renderFrames(4)
                val backRedU = readRegionAvgRgb(img, 100, 10, 380, 24)
                val backRedL = readRegionAvgRgb(img, 100, 28, 380, 44)
                println("[3b. Scrollbar dispatchRawDelta -> RED] upper=$backRedU lower=$backRedL vis=${h.listState!!.layoutInfo.visibleItemsInfo.map { "${it.key}@${it.offset}+${it.size}" }} ${dumpCachedBackdrop("hdr", h.headerCachedBackdrop)}")
                if (!(backRedU.r > backRedU.g + 25.0 && backRedL.r > backRedL.g + 25.0)) {
                    results.add("Scrollbar dispatchRawDelta -> RED FROZEN STALE GREEN: upper=$backRedU lower=$backRedL")
                }
            } finally {
                h.close()
            }
        }

        // 4) PopupWindowAlignedBackdrop opened on same frame as LazyColumn scrollToItem
        run {
            val msgs = listOf(
                ReproMessage("m0_green", Color(0xFF00E676), heightDp = 300),
                ReproMessage("m1_green", Color(0xFF00E676), heightDp = 300),
                ReproMessage("m2_red", Color(0xFFFF1744), heightDp = 300),
                ReproMessage("m3_red", Color(0xFFFF1744), heightDp = 300),
            )
            var listStateRef: LazyListState? = null
            var scopeRef: CoroutineScope? = null
            var popupOpen by mutableStateOf(false)
            var sceneCtrlRef: WindowSceneBackdropController? = null
            var popupBdRef: PopupWindowAlignedBackdrop? = null
            val scene = ImageComposeScene(width = 440, height = 360, density = Density(1f)) {
                val wp = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF101010.toInt(), secondaryColor = 0xFF101010.toInt())
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wp,
                    glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.LIQUID, bubbleClear = true),
                ) {
                    CompositionLocalProvider(LocalWindowHibernating provides false, LocalWindowDeepHibernating provides false) {
                        val rootBd = rememberSinglePassLayerBackdrop()
                        val sceneBd = rememberSinglePassLayerBackdrop()
                        val ctrl = remember(sceneBd) { WindowSceneBackdropController(sceneBd) }
                        sceneCtrlRef = ctrl
                        val listState = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        listStateRef = listState
                        scopeRef = scope
                        CompositionLocalProvider(LocalLiquidRootBackdrop provides rootBd) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .singlePassLayerBackdrop(backdrop = ctrl.backdrop, enabledProvider = { ctrl.hasActivePopup }),
                                ) {
                                    WallpaperLayer(wallpaper = wp, singlePassBackdrop = rootBd, modifier = Modifier.fillMaxSize())
                                    LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize()) {
                                        items(count = msgs.size, key = { revIdx -> msgs[msgs.lastIndex - revIdx].id }) { revIdx ->
                                            val m = msgs[msgs.lastIndex - revIdx]
                                            Box(modifier = Modifier.fillMaxWidth().height(m.heightDp.dp).graphicsLayer { alpha = 1f }.background(m.color))
                                        }
                                    }
                                }
                                if (popupOpen) {
                                    val popupBd = remember(ctrl) {
                                        PopupWindowAlignedBackdrop(
                                            delegate = ctrl.backdrop,
                                            popupWindowOriginProvider = { IntOffset.Zero },
                                            minRecordVersionForCapture = ctrl.backdrop.recordVersion,
                                        )
                                    }
                                    popupBdRef = popupBd
                                    CompositionLocalProvider(LocalLiquidBackdrop provides popupBd) {
                                        GlassPanel(
                                            role = GlassPanelRole.POPOVER,
                                            elevated = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.align(Alignment.Center).size(180.dp, 120.dp),
                                        ) { Box(modifier = Modifier.fillMaxSize()) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            try {
                var nowNs = 0L
                repeat(4) { nowNs += 16_000_000L; scene.render(nowNs) }
                // Scroll LazyColumn to GREEN and open Popup on the SAME frame!
                scopeRef!!.launch { listStateRef!!.scrollToItem(2, 0) }
                sceneCtrlRef!!.acquire()
                popupOpen = true
                var img = scene.render(nowNs + 16_000_000L)
                nowNs += 16_000_000L
                repeat(4) { nowNs += 16_000_000L; img = scene.render(nowNs) }
                val popupRgb = readRegionAvgRgb(img, 160, 140, 280, 220)
                val outsideRgb = readRegionAvgRgb(img, 20, 20, 80, 80)
                println("[4. PopupWindowAlignedBackdrop on scroll] popup=$popupRgb outside=$outsideRgb caps=${popupBdRef?.snapshotCaptureCount}")
                if (!(popupRgb.g > popupRgb.r + 20.0)) {
                    results.add("PopupWindowAlignedBackdrop FROZEN STALE RED: popup=$popupRgb (outside=$outsideRgb)")
                }
            } finally {
                scene.close()
            }
        }

        println("MATRIX SUMMARY FAILURES (${results.size}):\n${results.joinToString("\n")}")
        assertTrue("FROZEN GLASS MATRIX FAILURES:\n${results.joinToString("\n")}", results.isEmpty())
    }

    // ---------------------------------------------------------------------------------------------
    // SCENARIO 5: Two stacked sibling GlassPanel(CAPSULE) pills inside ONE WithCachedRegionBackdrop
    // with anchorRegionCoordsProvider = null (mirrors ChatUnreadAndMentionBannersHost).
    // Verifies defense-in-depth pendingUnionBounds convergence in <= 2 captures across 10 frames
    // with ZERO ping-pong thrash loop and 100% fresh RGB on BOTH pills (before & after scroll).
    // ---------------------------------------------------------------------------------------------
    @Test
    fun scenario5_stackedSiblingPillsWithoutAnchorRegionConvergeZeroPingPong() {
        for (style in listOf(GlassMaterialStyle.LIQUID, GlassMaterialStyle.FROSTED)) {
            println("\n==================== SCENARIO 5 ($style, 2 Stacked CAPSULE Pills, anchor=null) ====================")
            // reverseLayout = true in 480x500 viewport (bottomPadding = 0):
            //   revIdx=0 (m4_bottom_gray): 240dp -> y = 260..500
            //   revIdx=1 (m3_blue_pill2):  154dp -> y = 106..260 (strictly behind Pill #2 at y=110..146)
            //   revIdx=2 (m2_red_pill1):   106dp -> y = 0..106   (strictly behind Pill #1 at y=66..102)
            //   revIdx=3..4 (m1_wp / m0_wp): transparent GREEN wallpaper (260dp each), scrolled into view later
            val msgs = listOf(
                ReproMessage("m0_wp_green", Color.Transparent, heightDp = 260, transparentWallpaper = true),
                ReproMessage("m1_wp_green", Color.Transparent, heightDp = 260, transparentWallpaper = true),
                ReproMessage("m2_red_pill1", Color(0xFFFF1744), heightDp = 106),
                ReproMessage("m3_blue_pill2", Color(0xFF2979FF), heightDp = 154),
                ReproMessage("m4_bottom_gray", Color(0xFF222222), heightDp = 240),
            )
            var listStateRef: LazyListState? = null
            var scopeRef: CoroutineScope? = null
            var bannersBdRef: CachedCombinedRegionBackdrop? = null
            var idleRedrawTick by mutableIntStateOf(0)

            val scene = ImageComposeScene(width = 480, height = 500, density = Density(1f)) {
                val wp = ChatWallpaper(
                    type = ChatWallpaperType.SOLID,
                    primaryColor = 0xFF00C853.toInt(),
                    secondaryColor = 0xFF00C853.toInt(),
                )
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = wp,
                    glassSettings = LiuliGlassSettings(
                        materialStyle = style,
                        bubbleClear = true,
                    ),
                ) {
                    CompositionLocalProvider(
                        LocalWindowHibernating provides false,
                        LocalWindowDeepHibernating provides false,
                    ) {
                        val isLiquid = style == GlassMaterialStyle.LIQUID
                        val rootBd = rememberSinglePassLayerBackdrop()
                        val chatBd = rememberSinglePassLayerBackdrop()
                        val listState = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        listStateRef = listState
                        scopeRef = scope

                        val sources = remember(rootBd, chatBd, listState) {
                            GlassBackdropRegionSources(
                                first = rootBd,
                                second = chatBd,
                                contentKeyProvider = {
                                    "${rootBd.staticRecordVersion}:${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset}"
                                },
                                bypassCacheProvider = { listState.isScrollInProgress },
                            )
                        }
                        val fallbackBackdrop = remember(isLiquid, rootBd, chatBd) {
                            if (!isLiquid) CombinedBackdrop(rootBd, chatBd) else rootBd
                        }
                        val fallbackLiquidBackdrop = if (isLiquid) {
                            rememberKyantCombinedBackdrop(rootBd, chatBd)
                        } else {
                            rootBd
                        }

                        CompositionLocalProvider(
                            LocalRootBackdrop provides (if (!isLiquid) rootBd else null),
                            LocalLiquidRootBackdrop provides (if (isLiquid) rootBd else null),
                            LocalBackdrop provides fallbackBackdrop,
                            LocalLiquidBackdrop provides fallbackLiquidBackdrop,
                            LocalGlassBackdropRegionSources provides sources,
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                WallpaperLayer(
                                    wallpaper = wp,
                                    singlePassBackdrop = rootBd,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .chatMessageEdgeFadeAndBackdrop(
                                            topFadeHeight = 66.dp,
                                            bottomFadeHeight = 78.dp,
                                            backdrop = chatBd,
                                        ),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        reverseLayout = true,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        items(
                                            count = msgs.size,
                                            key = { revIdx -> msgs[msgs.lastIndex - revIdx].id },
                                        ) { revIdx ->
                                            val m = msgs[msgs.lastIndex - revIdx]
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(m.heightDp.dp)
                                                    .graphicsLayer { alpha = 1f }
                                                    .background(if (m.transparentWallpaper) Color.Transparent else m.color),
                                            )
                                        }
                                    }
                                }

                                // Exact ChatUnreadAndMentionBannersHost topology with anchorRegionCoordsProvider = null!
                                // Pill #1: x=328..468, y=66..102 (over RED m2_red_pill1)
                                // Pill #2: x=328..468, y=110..146 (over BLUE m3_blue_pill2; 44px below Pill #1 bottom > 24px overshootSlack)
                                WithCachedRegionBackdrop(
                                    resetKey = 1L,
                                    anchorRegionCoordsProvider = null,
                                ) {
                                    bannersBdRef =
                                        (LocalLiquidBackdrop.current as? CachedCombinedRegionBackdrop)
                                            ?: (LocalBackdrop.current as? CachedCombinedRegionBackdrop)
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 66.dp, end = 12.dp)
                                            .zIndex(2f),
                                    ) {
                                        GlassPanel(
                                            role = GlassPanelRole.CAPSULE,
                                            elevated = true,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .size(width = 140.dp, height = 36.dp)
                                                .drawBehind {
                                                    @Suppress("UNUSED_EXPRESSION")
                                                    idleRedrawTick
                                                },
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                        GlassPanel(
                                            role = GlassPanelRole.CAPSULE,
                                            elevated = true,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .size(width = 140.dp, height = 36.dp)
                                                .drawBehind {
                                                    @Suppress("UNUSED_EXPRESSION")
                                                    idleRedrawTick
                                                },
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            try {
                var nowNs = 0L
                var img = scene.render(nowNs)
                var capsAtF4 = 0
                var liveAtF4 = 0
                for (f in 1..10) {
                    nowNs += 16_000_000L
                    img = scene.render(nowNs)
                    val bd = checkNotNull(bannersBdRef) { "[$style] bannersBdRef was null" }
                    if (f == 4) {
                        capsAtF4 = bd.snapshotCaptureCount
                        liveAtF4 = bd.liveReplayCount
                    }
                    if (f in listOf(1, 2, 3, 4, 10)) {
                        val p1 = readRegionAvgRgb(img, 348, 70, 448, 92)
                        val p2 = readRegionAvgRgb(img, 348, 122, 448, 142)
                        println("[$style] INIT f=$f pill1=$p1 pill2=$p2 ${dumpCachedBackdrop("banners", bd)}")
                    }
                }

                val bd = checkNotNull(bannersBdRef) { "[$style] bannersBdRef was null" }
                val initPill1 = readRegionAvgRgb(img, 348, 70, 448, 92)
                val initPill2 = readRegionAvgRgb(img, 348, 122, 448, 142)
                assertTrue(
                    "[$style] Stacked 2-pill convergence exceeded <= 2 captures across 10 frames (ping-pong loop!): caps=${bd.snapshotCaptureCount}, ${dumpCachedBackdrop("banners", bd)}",
                    bd.snapshotCaptureCount in 1..2,
                )
                assertEquals(
                    "[$style] Stacked 2-pill captureCount kept growing between f=4 and f=10 (ping-pong loop!): f4=$capsAtF4 f10=${bd.snapshotCaptureCount}",
                    capsAtF4,
                    bd.snapshotCaptureCount,
                )
                assertEquals(
                    "[$style] Stacked 2-pill liveReplayCount kept growing between f=4 and f=10 (ping-pong loop!): f4=$liveAtF4 f10=${bd.liveReplayCount}",
                    liveAtF4,
                    bd.liveReplayCount,
                )
                val isFrosted = style == GlassMaterialStyle.FROSTED
                val redVsGMargin = if (isFrosted) 18.0 else 30.0
                val redVsBMargin = if (isFrosted) 18.0 else 20.0
                val blueVsRMargin = if (isFrosted) 20.0 else 25.0
                val blueVsGMargin = if (isFrosted) 6.0 else 20.0
                val greenVsRMargin = if (isFrosted) 20.0 else 30.0
                val greenVsBMargin = if (isFrosted) 12.0 else 20.0

                assertTrue(
                    "[$style] Pill #1 should be fresh RED over m2_red_pill1, got $initPill1",
                    initPill1.r > initPill1.g + redVsGMargin && initPill1.r > initPill1.b + redVsBMargin,
                )
                assertTrue(
                    "[$style] Pill #2 should be fresh BLUE over m3_blue_pill2, got $initPill2",
                    initPill2.b > initPill2.r + blueVsRMargin && initPill2.b > initPill2.g + blueVsGMargin,
                )
                assertTrue(
                    "[$style] Pill #1 and Pill #2 must sample distinct vertical regions (not aliased!): p1=$initPill1 p2=$initPill2",
                    initPill1.r > initPill2.r + 20.0 && initPill2.b > initPill1.b + 20.0,
                )

                // Phase B: Force 6 idle redraws on BOTH pills and assert zero extra captures / zero live fallbacks / cache hits grow!
                val capsBeforeIdle = bd.snapshotCaptureCount
                val liveBeforeIdle = bd.liveReplayCount
                val hitsBeforeIdle = bd.snapshotHitCount
                repeat(6) {
                    idleRedrawTick += 1
                    nowNs += 16_000_000L
                    img = scene.render(nowNs)
                }
                println("[$style] POST-6-IDLE-REDRAWS: ${dumpCachedBackdrop("banners", bd)}")
                assertEquals(
                    "[$style] Idle redraws across 2 stacked pills caused re-capture (ping-pong eviction!)",
                    capsBeforeIdle,
                    bd.snapshotCaptureCount,
                )
                assertEquals(
                    "[$style] Idle redraws across 2 stacked pills fell back to live GPU!",
                    liveBeforeIdle,
                    bd.liveReplayCount,
                )
                assertTrue(
                    "[$style] Expected both stacked pills to hit converged union snapshot across 6 idle redraws (hitsBefore=$hitsBeforeIdle, hitsAfter=${bd.snapshotHitCount})",
                    bd.snapshotHitCount >= hitsBeforeIdle + 10,
                )

                // Phase C: Scroll RED & BLUE out so bright GREEN wallpaper sits behind BOTH pills,
                // then assert convergence in <= 2 new captures across 10 subsequent frames & 100% fresh GREEN on BOTH pills!
                val capsBeforeScroll = bd.snapshotCaptureCount
                checkNotNull(scopeRef).launch { checkNotNull(listStateRef).scrollToItem(3, 0) }
                var scrollCapsAtF4 = 0
                var scrollLiveAtF4 = 0
                for (f in 1..10) {
                    nowNs += 16_000_000L
                    img = scene.render(nowNs)
                    if (f == 4) {
                        scrollCapsAtF4 = bd.snapshotCaptureCount
                        scrollLiveAtF4 = bd.liveReplayCount
                    }
                    if (f in listOf(1, 2, 3, 4, 10)) {
                        val p1 = readRegionAvgRgb(img, 348, 70, 448, 92)
                        val p2 = readRegionAvgRgb(img, 348, 122, 448, 142)
                        println("[$style] POST-SCROLL f=$f pill1=$p1 pill2=$p2 ${dumpCachedBackdrop("banners", bd)}")
                    }
                }
                val scrollCapsDelta = bd.snapshotCaptureCount - capsBeforeScroll
                val postPill1 = readRegionAvgRgb(img, 348, 70, 448, 92)
                val postPill2 = readRegionAvgRgb(img, 348, 122, 448, 142)
                assertTrue(
                    "[$style] Post-scroll stacked 2-pill convergence exceeded <= 2 captures (ping-pong loop!): delta=$scrollCapsDelta, ${dumpCachedBackdrop("banners", bd)}",
                    scrollCapsDelta in 1..2,
                )
                assertEquals(
                    "[$style] Post-scroll captureCount kept growing between f=4 and f=10 (ping-pong loop!)",
                    scrollCapsAtF4,
                    bd.snapshotCaptureCount,
                )
                assertEquals(
                    "[$style] Post-scroll liveReplayCount kept growing between f=4 and f=10 (ping-pong loop!)",
                    scrollLiveAtF4,
                    bd.liveReplayCount,
                )
                assertTrue(
                    "[$style] Post-scroll Pill #1 should be fresh GREEN (no RED ghost), got $postPill1 (init=$initPill1)",
                    postPill1.g > postPill1.r + greenVsRMargin && postPill1.g > postPill1.b + greenVsBMargin && postPill1.r < initPill1.r - 20.0,
                )
                assertTrue(
                    "[$style] Post-scroll Pill #2 should be fresh GREEN (no BLUE ghost), got $postPill2 (init=$initPill2)",
                    postPill2.g > postPill2.r + greenVsRMargin && postPill2.g > postPill2.b + greenVsBMargin && postPill2.b < initPill2.b - 10.0,
                )
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun scenario6_crossPlatformWheelScrollConfigsRefreshCleanly() {
        for (platform in listOf("macos", "windows", "linux")) {
            runScenario1WheelAndProgrammaticScroll(
                style = GlassMaterialStyle.LIQUID,
                scrollConfigPlatform = platform,
            )
            runScenario4IdleHoverAndSubsequentScroll(
                scrollConfigPlatform = platform,
            )
        }
    }
}
