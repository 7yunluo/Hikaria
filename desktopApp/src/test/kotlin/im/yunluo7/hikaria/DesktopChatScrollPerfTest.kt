// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalPlatformPrefetchScheduler
import androidx.compose.ui.platform.PlatformPrefetchRequest
import androidx.compose.ui.platform.PlatformPrefetchRequestScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop as rememberKyantCombinedBackdrop
import im.yunluo7.hikaria.data.ChatWallpaper
import im.yunluo7.hikaria.data.ChatWallpaperType
import im.yunluo7.hikaria.platform.DesktopPrefetchScheduler
import im.yunluo7.hikaria.ui.chat.ChatListScrollMath
import im.yunluo7.hikaria.ui.chat.ChatScrollMotionState
import im.yunluo7.hikaria.ui.chat.LocalChatScrollMotion
import im.yunluo7.hikaria.ui.chat.chatBubbleSurface
import im.yunluo7.hikaria.ui.components.ChatBubbleShape
import im.yunluo7.hikaria.ui.liquid.CombinedBackdrop
import im.yunluo7.hikaria.ui.liquid.GlassPanel
import im.yunluo7.hikaria.ui.liquid.GlassPanelRole
import im.yunluo7.hikaria.ui.liquid.LocalBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalLiquidRootBackdrop
import im.yunluo7.hikaria.ui.liquid.LocalRootBackdrop
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.chatMessageEdgeFadeAndBackdrop
import im.yunluo7.hikaria.ui.liquid.liquidChatMessageEdgeBlurOverlay
import im.yunluo7.hikaria.ui.liquid.rememberSinglePassLayerBackdrop
import im.yunluo7.hikaria.ui.liquid.singlePassLayerBackdrop
import im.yunluo7.hikaria.ui.theme.GlassMaterialStyle
import im.yunluo7.hikaria.ui.theme.HikariaDesktopTheme
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.ThemeMode
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.basic.Text
import java.util.concurrent.atomic.AtomicInteger

@OptIn(InternalComposeUiApi::class)
class DesktopChatScrollPerfTest {

    @Test
    fun desktopPrefetchSchedulerExecutesHighPriorityBeforeLowPriorityAndRespectsBudget() {
        var nowNs = 0L
        val posted = ArrayDeque<() -> Unit>()
        val order = mutableListOf<String>()
        val scheduler = DesktopPrefetchScheduler(
            baseSliceBudgetNanos = 5_000_000L,
            maxSliceBudgetNanos = 12_000_000L,
            nanoTimeProvider = { nowNs },
            hasPendingInputProvider = { false },
            postDrain = { task -> posted.addLast(task) },
        )

        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    order.add("low-1")
                    nowNs += 3_000_000L
                    return false
                }
            },
        )
        scheduler.scheduleHighPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    order.add("high-1")
                    nowNs += 3_000_000L
                    return false
                }
            },
        )
        scheduler.scheduleHighPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    order.add("high-2")
                    nowNs += 3_000_000L
                    return false
                }
            },
        )

        assertEquals(1, posted.size)
        // First slice has 5ms budget: runs high-1 (3ms) and high-2 (3ms, finishes after budget), then yields before low-1.
        posted.removeFirst().invoke()
        assertEquals(listOf("high-1", "high-2"), order)
        assertEquals(1, scheduler.pendingCount())
        assertEquals(1, posted.size)

        // Second slice drains low-1.
        posted.removeFirst().invoke()
        assertEquals(listOf("high-1", "high-2", "low-1"), order)
        assertEquals(0, scheduler.pendingCount())
        assertTrue(posted.isEmpty())
    }

    @Test
    fun desktopPrefetchSchedulerYieldsLowPriorityWhileInputIsPending() {
        var nowNs = 0L
        var inputPending = true
        val posted = ArrayDeque<() -> Unit>()
        var executed = 0
        val scheduler = DesktopPrefetchScheduler(
            baseSliceBudgetNanos = 5_000_000L,
            nanoTimeProvider = { nowNs },
            hasPendingInputProvider = { inputPending },
            postDrain = { task -> posted.addLast(task) },
        )

        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    executed += 1
                    nowNs += 1_000_000L
                    return false
                }
            },
        )

        posted.removeFirst().invoke()
        assertEquals(0, executed)
        assertEquals(1, scheduler.pendingCount())
        assertEquals(1, posted.size)

        inputPending = false
        posted.removeFirst().invoke()
        assertEquals(1, executed)
        assertEquals(0, scheduler.pendingCount())
    }

    @Test
    fun desktopPrefetchSchedulerAdaptsSliceBudgetToPreventHeavyRequestStarvation() {
        var nowNs = 0L
        val posted = ArrayDeque<() -> Unit>()
        var completed = false
        var seenBudgets = mutableListOf<Long>()
        val scheduler = DesktopPrefetchScheduler(
            baseSliceBudgetNanos = 4_000_000L,
            maxSliceBudgetNanos = 12_000_000L,
            nanoTimeProvider = { nowNs },
            hasPendingInputProvider = { false },
            postDrain = { task -> posted.addLast(task) },
        )

        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    val avail = availableTimeNanos()
                    seenBudgets.add(avail)
                    if (avail < 7_000_000L) {
                        nowNs += 10_000L // simulate immediate skip because avail < EMA
                        return true
                    }
                    nowNs += 7_000_000L
                    completed = true
                    return false
                }
            },
        )

        // Slice 1: 4ms budget -> skipped, adaptive budget doubles to 8ms
        posted.removeFirst().invoke()
        assertFalse(completed)
        assertEquals(1, posted.size)

        // Slice 2: 8ms budget >= 7ms -> completes
        posted.removeFirst().invoke()
        assertTrue(completed)
        assertEquals(0, scheduler.pendingCount())
        assertTrue("Expected adapted budget >= 7ms, seen=$seenBudgets", seenBudgets.last() >= 7_000_000L)
    }

    @Test
    fun desktopPrefetchSchedulerBreaksColdStartEmaStarvationAndDropsStuckRequests() {
        var nowNs = 0L
        val posted = ArrayDeque<() -> Unit>()
        var heavyCompleted = false
        val scheduler = DesktopPrefetchScheduler(
            baseSliceBudgetNanos = 5_000_000L,
            maxSliceBudgetNanos = 14_000_000L,
            nanoTimeProvider = { nowNs },
            hasPendingInputProvider = { false },
            postDrain = { task -> posted.addLast(task) },
        )

        // Simulates a cold-JIT Compose item whose EMA is 30ms (> maxSliceBudgetNanos 14ms).
        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    if (availableTimeNanos() <= 30_000_000L) {
                        nowNs += 10_000L
                        return true
                    }
                    nowNs += 1_000_000L
                    heavyCompleted = true
                    return false
                }
            },
        )
        // Also enqueue a pathological request that always returns true with zero elapsed work.
        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    nowNs += 1_000L
                    return true
                }
            },
        )

        var slices = 0
        while (posted.isNotEmpty() && slices < 32) {
            slices += 1
            posted.removeFirst().invoke()
        }
        assertTrue("Cold-start EMA request must complete via single-step progress probe", heavyCompleted)
        assertEquals("Pathological stuck request must be dropped rather than spinning forever", 0, scheduler.pendingCount())
        assertTrue("Expected queue to drain in far fewer than 32 slices, got $slices", slices < 16)
    }

    @Test
    fun desktopPrefetchSchedulerDisposeClearsQueueAndIgnoresSubsequentRequests() {
        val posted = ArrayDeque<() -> Unit>()
        var executed = 0
        val scheduler = DesktopPrefetchScheduler(
            postDrain = { task -> posted.addLast(task) },
        )
        scheduler.scheduleHighPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    executed += 1
                    return false
                }
            },
        )
        assertEquals(1, scheduler.pendingCount())
        scheduler.dispose()
        assertEquals(0, scheduler.pendingCount())
        while (posted.isNotEmpty()) {
            posted.removeFirst().invoke()
        }
        scheduler.scheduleLowPriorityPrefetch(
            object : PlatformPrefetchRequest {
                override fun PlatformPrefetchRequestScope.execute(): Boolean {
                    executed += 1
                    return false
                }
            },
        )
        assertEquals(0, executed)
        assertEquals(0, scheduler.pendingCount())
    }

    @Test
    fun singlePassLayerBackdropRecordsStaticContentOnceAndReRecordsOnKeyChange() {
        val drawCount = AtomicInteger(0)
        var staticKey by mutableIntStateOf(1)
        var ticker by mutableIntStateOf(0)
        val scene = ImageComposeScene(
            width = 320,
            height = 200,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                wallpaper = ChatWallpaper(type = ChatWallpaperType.SOLID, primaryColor = 0xFF1A2B3C.toInt()),
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.FROSTED),
            ) {
                val rootBackdrop = rememberSinglePassLayerBackdrop()
                CompositionLocalProvider(LocalRootBackdrop provides rootBackdrop) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(rootBackdrop, staticContentKey = staticKey)
                                .drawBehind {
                                    drawCount.incrementAndGet()
                                    drawRect(Color(0xFF203040))
                                },
                        )
                        GlassPanel(
                            role = GlassPanelRole.CAPSULE,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp),
                        ) {
                            Text(text = "tick=$ticker", modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }
        try {
            scene.render(0L)
            val afterFirstFrame = drawCount.get()
            assertEquals("Static backdrop should draw child exactly once on initial frame", 1, afterFirstFrame)

            // Trigger overlay redraws across multiple frames without changing staticKey
            ticker = 1
            scene.render(16_000_000L)
            ticker = 2
            scene.render(32_000_000L)
            assertEquals(
                "Static backdrop should reuse cached GraphicsLayer while key and size are unchanged",
                1,
                drawCount.get(),
            )

            // Updating staticKey must invalidate and re-record exactly once
            staticKey = 2
            scene.render(48_000_000L)
            assertEquals(
                "Static backdrop should re-record exactly once when staticContentKey changes",
                2,
                drawCount.get(),
            )
        } finally {
            scene.close()
        }
    }

    @Test
    fun singlePassLayerBackdropDynamicContentDrawsStrictlyOncePerFrame() {
        val drawCount = AtomicInteger(0)
        var tick by mutableIntStateOf(0)
        val scene = ImageComposeScene(
            width = 320,
            height = 200,
            density = Density(1f),
        ) {
            HikariaDesktopTheme(
                themeMode = ThemeMode.DARK,
                liquidGlassEnabled = true,
                glassSettings = LiuliGlassSettings(materialStyle = GlassMaterialStyle.FROSTED),
            ) {
                val backdrop = rememberSinglePassLayerBackdrop()
                CompositionLocalProvider(LocalRootBackdrop provides backdrop) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .singlePassLayerBackdrop(backdrop)
                                .drawBehind {
                                    @Suppress("UNUSED_VARIABLE")
                                    val t = tick
                                    drawCount.incrementAndGet()
                                    drawRect(Color(0xFF1F2D3D))
                                },
                        )
                        GlassPanel(
                            role = GlassPanelRole.CAPSULE,
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Text(text = "overlay $tick", modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }
        try {
            scene.render(0L)
            assertEquals(1, drawCount.get())
            tick = 1
            scene.render(16_000_000L)
            assertEquals(2, drawCount.get())
            tick = 2
            scene.render(32_000_000L)
            assertEquals(3, drawCount.get())
        } finally {
            scene.close()
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun chatMessageEdgeFadeAndBackdropWithCacheWindowRendersFrostedAndLiquidHeadlessly() {
        for (style in listOf(GlassMaterialStyle.FROSTED, GlassMaterialStyle.LIQUID)) {
            val posted = ArrayDeque<() -> Unit>()
            val scheduler = DesktopPrefetchScheduler(
                hasPendingInputProvider = { false },
                postDrain = { posted.addLast(it) },
            )
            val listState = LazyListState(
                cacheWindow = LazyLayoutCacheWindow(
                    aheadFraction = 0.55f,
                    behindFraction = 0.40f,
                ),
            )
            val scrollMotion = ChatScrollMotionState()
            val scene = ImageComposeScene(
                width = 480,
                height = 640,
                density = Density(1f),
            ) {
                HikariaDesktopTheme(
                    themeMode = ThemeMode.DARK,
                    liquidGlassEnabled = true,
                    wallpaper = ChatWallpaper(
                        type = ChatWallpaperType.GRADIENT,
                        primaryColor = 0xFF1B345E.toInt(),
                        secondaryColor = 0xFF3E1F47.toInt(),
                    ),
                    glassSettings = LiuliGlassSettings(materialStyle = style, bubbleClear = true),
                ) {
                    val rootBackdrop = rememberSinglePassLayerBackdrop()
                    val chatBackdrop = rememberSinglePassLayerBackdrop()
                    val combinedFrosted = CombinedBackdrop(rootBackdrop, chatBackdrop)
                    val combinedLiquid = rememberKyantCombinedBackdrop(rootBackdrop, chatBackdrop)

                    CompositionLocalProvider(
                        LocalPlatformPrefetchScheduler provides scheduler,
                        LocalRootBackdrop provides if (style == GlassMaterialStyle.FROSTED) rootBackdrop else null,
                        LocalLiquidRootBackdrop provides if (style == GlassMaterialStyle.LIQUID) rootBackdrop else null,
                        LocalChatScrollMotion provides scrollMotion,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .singlePassLayerBackdrop(rootBackdrop, staticContentKey = style)
                                    .background(Color(0xFF182438)),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .chatMessageEdgeFadeAndBackdrop(
                                        topFadeHeight = 64.dp,
                                        bottomFadeHeight = 72.dp,
                                        backdrop = chatBackdrop,
                                    ),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    reverseLayout = true,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(count = 60, key = { it }) { idx ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                                .chatBubbleSurface(
                                                    shape = ChatBubbleShape(
                                                        isSelf = idx % 2 == 0,
                                                        isTopNear = false,
                                                        isBottomNear = false,
                                                        hasTail = true,
                                                    ),
                                                    backgroundColor = Color(0xFF283546),
                                                    borderColor = Color.White.copy(alpha = 0.12f),
                                                    borderWidth = 0.6.dp,
                                                    clipContent = idx % 3 == 0,
                                                )
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                        ) {
                                            Text(text = "Message #$idx")
                                        }
                                    }
                                }
                            }
                            if (style == GlassMaterialStyle.FROSTED) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .chatMessageEdgeBlurOverlay(chatBackdrop, fromTop = true),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .liquidChatMessageEdgeBlurOverlay(chatBackdrop, fromTop = true),
                                )
                            }
                            CompositionLocalProvider(
                                LocalBackdrop provides if (style == GlassMaterialStyle.FROSTED) combinedFrosted else null,
                                LocalLiquidBackdrop provides if (style == GlassMaterialStyle.LIQUID) combinedLiquid else null,
                            ) {
                                GlassPanel(
                                    role = GlassPanelRole.CAPSULE,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 8.dp),
                                ) {
                                    Text(text = "Header $style", modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
            try {
                scene.render(0L)
                // Scroll down the reverseLayout list and drain scheduled prefetch work
                listState.dispatchRawDelta(-220f)
                scene.render(16_000_000L)
                var slices = 0
                while (posted.isNotEmpty() && slices < 128) {
                    slices += 1
                    posted.removeFirst().invoke()
                }
                assertTrue("Prefetch queue should drain cleanly without spinning (slices=$slices)", posted.isEmpty())
                val img = scene.render(32_000_000L)
                val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                assertTrue("Expected non-empty rendered PNG for $style", (png?.size ?: 0) > 1000)
                assertTrue("Expected visible items after scroll", listState.layoutInfo.visibleItemsInfo.isNotEmpty())
            } finally {
                scheduler.dispose()
                scene.close()
            }
        }
    }

    @Test
    fun chatBubbleSurfaceRendersCleanVectorBorderWithoutTailMarginCrescent() {
        val bgColor = Color(0xFF101010)
        val bubbleFill = Color(0xFF242E39)
        val borderColor = Color(0xFFFF0000)
        val shapes = listOf(
            "incoming-top" to ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = true, hasTail = false),
            "incoming-mid" to ChatBubbleShape(isSelf = false, isTopNear = true, isBottomNear = true, hasTail = false),
            "incoming-tail" to ChatBubbleShape(isSelf = false, isTopNear = false, isBottomNear = false, hasTail = true),
        )
        for (clipContent in listOf(true, false)) {
            for ((label, shape) in shapes) {
                val bitmap = renderChatBubbleSurface(
                    shape = shape,
                    bgColor = bgColor,
                    fillColor = bubbleFill,
                    borderColor = borderColor,
                    clipContent = clipContent,
                )
                val midY = 36
                // Left tail margin [0..9] must stay pure background (no crescent artifact).
                for (x in 0..9) {
                    assertRgbEquals("$label(clip=$clipContent) left margin x=$x", 0x10, 0x10, 0x10, bitmap.getColor(x, midY))
                }
                // Left body edge around x=11..14 must carry red border.
                val leftRed = (11..14).maxOf { (bitmap.getColor(it, midY) ushr 16) and 0xFF }
                assertTrue("$label(clip=$clipContent) expected left border red > 180, got $leftRed", leftRed > 180)
                // Interior near right edge [184..194] must stay pure fill (no tailWidth-wide crescent).
                for (x in 184..194) {
                    assertRgbEquals("$label(clip=$clipContent) interior x=$x", 0x24, 0x2E, 0x39, bitmap.getColor(x, midY))
                }
                // Right body edge around x=197..199 must carry red border.
                val rightRed = (197..199).maxOf { (bitmap.getColor(it, midY) ushr 16) and 0xFF }
                assertTrue("$label(clip=$clipContent) expected right border red > 180, got $rightRed", rightRed > 180)
            }
        }
    }

    @Test
    fun chatScrollMotionStateTracksActivitySettlesAndResumesAwaiters() = runBlocking {
        var nowMs = 1_000L
        val motion = ChatScrollMotionState(
            settleDelayMs = 160L,
            nanoTimeProvider = { nowMs * 1_000_000L },
        )
        assertFalse(motion.isScrollingNow)

        motion.onScrollActivity()
        assertTrue(motion.isScrollingNow)
        assertEquals(160L, motion.checkAndComputeRemainingSettleMs())

        val waiter = async { motion.awaitSettled() }
        nowMs += 100L
        assertEquals(60L, motion.checkAndComputeRemainingSettleMs())
        assertTrue(motion.isScrollingNow)
        assertFalse(waiter.isCompleted)

        // While drag/fling is active, settle timer must not clear scrolling.
        motion.onScrollInProgressChanged(true)
        nowMs += 500L
        assertEquals(160L, motion.checkAndComputeRemainingSettleMs())
        assertTrue(motion.isScrollingNow)

        // After drag/fling ends and settleDelayMs elapses, scrolling settles and waiter completes.
        motion.onScrollInProgressChanged(false)
        motion.onScrollActivity()
        nowMs += 160L
        assertEquals(0L, motion.checkAndComputeRemainingSettleMs())
        assertFalse(motion.isScrollingNow)
        waiter.await()
        assertTrue(waiter.isCompleted)
    }

    @Test
    fun visibleItemFastPathMatchesChronoBoundsWithAnchorAndLoadRows() {
        fun fakeItem(idx: Int): LazyListItemInfo = object : LazyListItemInfo {
            override val index: Int = idx
            override val key: Any = idx
            override val offset: Int = idx * 40
            override val size: Int = 40
        }
        // bottomOffset = 2 (bottom_anchor=0, load_newer=1), messageCount = 10 -> message lazy indices 2..11, load_older=12
        val items = listOf(fakeItem(0), fakeItem(1), fakeItem(2), fakeItem(5), fakeItem(11), fakeItem(12))
        assertEquals(9, ChatListScrollMath.computeNewestVisibleChronoIndexFromItems(items, messageCount = 10, bottomOffset = 2))
        assertEquals(0, ChatListScrollMath.computeOldestVisibleChronoIndexFromItems(items, messageCount = 10, bottomOffset = 2))

        // Only non-message rows visible
        val nonMessageItems = listOf(fakeItem(0), fakeItem(1), fakeItem(12))
        assertEquals(-1, ChatListScrollMath.computeNewestVisibleChronoIndexFromItems(nonMessageItems, messageCount = 10, bottomOffset = 2))
        assertEquals(-1, ChatListScrollMath.computeOldestVisibleChronoIndexFromItems(nonMessageItems, messageCount = 10, bottomOffset = 2))
    }

    private fun renderChatBubbleSurface(
        shape: ChatBubbleShape,
        bgColor: Color,
        fillColor: Color,
        borderColor: Color,
        clipContent: Boolean,
    ): Bitmap {
        val scene = ImageComposeScene(
            width = 200,
            height = 72,
            density = Density(2f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 100.dp, height = 36.dp)
                        .chatBubbleSurface(
                            shape = shape,
                            backgroundColor = fillColor,
                            borderColor = borderColor,
                            borderWidth = 1.dp,
                            clipContent = clipContent,
                        ),
                )
            }
        }
        return try {
            scene.render(0L)
            val image = scene.render(16_000_000L)
            val bitmap = Bitmap()
            bitmap.allocPixels(ImageInfo(200, 72, ColorType.N32, ColorAlphaType.PREMUL))
            check(image.readPixels(bitmap, 0, 0)) { "Failed to read rendered pixels" }
            bitmap
        } finally {
            scene.close()
        }
    }

    private fun assertRgbEquals(label: String, expectedR: Int, expectedG: Int, expectedB: Int, actualArgb: Int) {
        val r = (actualArgb ushr 16) and 0xFF
        val g = (actualArgb ushr 8) and 0xFF
        val b = actualArgb and 0xFF
        assertEquals(
            "$label RGB mismatch: expected=($expectedR,$expectedG,$expectedB) actual=($r,$g,$b)",
            (expectedR shl 16) or (expectedG shl 8) or expectedB,
            actualArgb and 0x00FFFFFF,
        )
    }
}
