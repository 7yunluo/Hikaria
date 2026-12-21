// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import androidx.compose.ui.unit.dp
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DEFAULT_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_LOCAL_EMPTY
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_PACK_PREFIX
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_QQ_FACE
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_RECENT
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_SEARCH
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.LocalStickerState
import im.yunluo7.hikaria.data.LocalStickerStateCodec
import im.yunluo7.hikaria.data.MAX_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.MIN_EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.data.sanitizeEmojiPanelHeightDp
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqSuperEmojiLottiePaths
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.ui.components.GlassPillRenderMode
import im.yunluo7.hikaria.ui.components.resolveGlassPillRenderMode
import im.yunluo7.hikaria.ui.screens.AndroidEmojiPanelAnimationMode
import im.yunluo7.hikaria.ui.screens.EMOJI_PANEL_BOTTOM_PADDING_DP
import im.yunluo7.hikaria.ui.screens.EMOJI_PANEL_CORNER_RADIUS_DP
import im.yunluo7.hikaria.ui.screens.EMOJI_PANEL_HEIGHT_DP
import im.yunluo7.hikaria.ui.screens.computeEffectiveBottomPaddingDp
import im.yunluo7.hikaria.ui.screens.computeEffectiveMaxEmojiPanelHeightDp
import im.yunluo7.hikaria.ui.screens.computeEmojiPanelSlideAlpha
import im.yunluo7.hikaria.ui.screens.computeEmojiPanelSlideTranslationPx
import im.yunluo7.hikaria.ui.screens.computeStickerPanelListTranslationPx
import im.yunluo7.hikaria.ui.screens.encodeEmojiPanelTabKey
import im.yunluo7.hikaria.ui.screens.resolveAndroidEmojiPanelAnimationMode
import im.yunluo7.hikaria.ui.screens.resolveEmojiPanelPage
import im.yunluo7.hikaria.ui.screens.resolveStickerPanelBottomSpace
import im.yunluo7.hikaria.ui.screens.resolveStickerPanelProgress
import im.yunluo7.hikaria.ui.screens.shouldAnimateStickerPanelPage
import im.yunluo7.hikaria.ui.screens.shouldAutoCloseEmojiPanelAfterSend
import im.yunluo7.hikaria.ui.screens.shouldDeferStickerPanelForIme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class EmojiPanelAndSuperEmojiTest {

    private fun pack(id: String): LocalStickerPack = LocalStickerPack(
        id = id,
        name = "Pack-$id",
        createdAt = 100L,
        updatedAt = 100L,
        stickers = emptyList(),
    )

    @Test
    fun superEmojiCatalogBuildsValidQlottieAndFormatsResults() {
        assertTrue(QqFaceCatalog.superEmojiSpecs.isNotEmpty())
        assertTrue(QqFaceCatalog.isSuperEmoji(317))
        assertTrue(QqFaceCatalog.isSuperEmoji(358))
        assertFalse(QqFaceCatalog.isSuperEmoji(14))

        assertEquals("[QLottie: 7,317]", QqFaceCatalog.buildSuperEmojiMessage(317))
        assertEquals("[QLottie: 33,358,4]", QqFaceCatalog.buildSuperEmojiMessage(358, randomResult = 4))
        assertEquals("[QLottie: 34,359,2]", QqFaceCatalog.buildSuperEmojiMessage(359, randomResult = 2))
        assertNull(QqFaceCatalog.buildSuperEmojiMessage(14))

        assertEquals("6点", QqFaceCatalog.formatSuperEmojiResultLabel(358, 6))
        assertEquals("剪刀", QqFaceCatalog.formatSuperEmojiResultLabel(359, 2))
        assertEquals("石头", QqFaceCatalog.formatSuperEmojiResultLabel(359, 3))
        assertEquals("布", QqFaceCatalog.formatSuperEmojiResultLabel(359, 1))
        assertNull(QqFaceCatalog.formatSuperEmojiResultLabel(358, null))
    }

    @Test
    fun emojiPanelTabResolutionRoundTripsAndFallsBackWhenPackMissing() {
        val packs = listOf(pack("p1"), pack("p2"))

        listOf(
            EMOJI_PANEL_TAB_QQ_FACE to 0,
            EMOJI_PANEL_TAB_ROAMING to 1,
            EMOJI_PANEL_TAB_RECENT to 2,
            EMOJI_PANEL_TAB_SEARCH to 3,
            "${EMOJI_PANEL_TAB_PACK_PREFIX}p1" to 4,
            "${EMOJI_PANEL_TAB_PACK_PREFIX}p2" to 5,
        ).forEach { (key, expectedPage) ->
            val page = resolveEmojiPanelPage(key, packs)
            assertEquals(expectedPage, page)
            assertEquals(key, encodeEmojiPanelTabKey(page, packs))
        }

        assertEquals(0, resolveEmojiPanelPage("${EMOJI_PANEL_TAB_PACK_PREFIX}deleted", packs))
        assertEquals(4, resolveEmojiPanelPage(EMOJI_PANEL_TAB_LOCAL_EMPTY, emptyList()))
        assertEquals(EMOJI_PANEL_TAB_LOCAL_EMPTY, encodeEmojiPanelTabKey(4, emptyList()))
    }

    @Test
    fun localStickerStateCodecPreservesAndDefaultsLastPanelTabKey() {
        val state = LocalStickerState(
            recentFaceIds = listOf(14, 317),
            lastPanelTabKey = "${EMOJI_PANEL_TAB_PACK_PREFIX}abc",
            packOrder = listOf("abc"),
        )
        val encoded = LocalStickerStateCodec.encode(state)
        val decoded = LocalStickerStateCodec.decode(encoded)
        assertEquals("${EMOJI_PANEL_TAB_PACK_PREFIX}abc", decoded.lastPanelTabKey)
        assertEquals(listOf(14, 317), decoded.recentFaceIds)
        assertEquals(listOf("abc"), decoded.packOrder)

        val legacyDecoded = LocalStickerStateCodec.decode("""{"recentFaceIds":[14]}""")
        assertEquals(EMOJI_PANEL_TAB_QQ_FACE, legacyDecoded.lastPanelTabKey)
    }

    @Test
    fun parseStandaloneFaceContentSupportsSingleFaceAndSuperEmoji() {
        val single = MessageFormatter.parseStandaloneFaceContent("[Face: 14]")
        assertTrue(single is StandaloneFaceContent.Faces)
        assertEquals(listOf(14), (single as StandaloneFaceContent.Faces).faces.map { it.id })

        val superMsg = MessageFormatter.parseStandaloneFaceContent("[QLottie: 33, 358, 4]")
        assertTrue(superMsg is StandaloneFaceContent.SuperEmoji)
        val superEmoji = superMsg as StandaloneFaceContent.SuperEmoji
        assertEquals(358, superEmoji.faceId)
        assertEquals(33, superEmoji.packId)
        assertEquals(4, superEmoji.resultId)
    }

    @Test
    fun resolvesSuperEmojiLottiePathsAndAllBundledAssetsExist() {
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/7/7.json.gz",
                resultAssetPath = null,
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(317, null),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/33/33.json.gz",
                resultAssetPath = "qlottie/1/33/33_4.json.gz",
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(358, 4),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/34/34.json.gz",
                resultAssetPath = "qlottie/1/34/34_2.json.gz",
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(359, 2),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/40/40_1.json.gz",
                resultAssetPath = null,
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(394, 1),
        )
        assertEquals(
            QqSuperEmojiLottiePaths(
                primaryAssetPath = "qlottie/1/40/40.json.gz",
                resultAssetPath = null,
            ),
            QqFaceCatalog.resolveSuperEmojiLottiePaths(394, null),
        )
        assertNull(QqFaceCatalog.resolveSuperEmojiLottiePaths(14, null))

        val assetsRoot = listOf(File("src/main/assets"), File("app/src/main/assets"))
            .firstOrNull { it.isDirectory }
        assertNotNull("Expected Android assets directory", assetsRoot)
        assetsRoot!!

        var animatedFaces = 0
        for (faceId in QqFaceCatalog.availableAssetIds) {
            val file = File(assetsRoot, "faces/${faceId.toString().padStart(3, '0')}.webp")
            assertTrue("Missing face asset ${file.path}", file.isFile && file.length() > 0L)
            val head = file.inputStream().use { it.readNBytes(128) }
            if (String(head, Charsets.ISO_8859_1).contains("ANIM")) {
                animatedFaces += 1
            }
        }
        assertTrue("Expected most bundled QQ faces to be animated WebP, got $animatedFaces", animatedFaces > 300)

        for (spec in QqFaceCatalog.superEmojiSpecs) {
            val paths = QqFaceCatalog.resolveSuperEmojiLottiePaths(spec.faceId, null)!!
            val gzFile = File(assetsRoot, paths.primaryAssetPath)
            assertTrue("Missing qlottie asset ${gzFile.path}", gzFile.isFile && gzFile.length() > 0L)
            val json = gzFile.inputStream().use { raw ->
                GZIPInputStream(raw).use { gz -> gz.bufferedReader(Charsets.UTF_8).readText() }
            }
            assertTrue("Invalid Lottie JSON in ${gzFile.path}", json.contains("\"layers\""))
        }
    }

    @Test
    fun precomputedPickerListsAndPrewarmSelectorAreConsistent() {
        val sorted = QqFaceCatalog.sortedAvailableAssetIds
        assertEquals(QqFaceCatalog.availableAssetIds.sorted(), sorted)

        val commonSet = QqFaceCatalog.commonPickerIds.toSet()
        val superSet = QqFaceCatalog.superEmojiIds.toSet()
        val remaining = QqFaceCatalog.remainingPickerIds
        assertTrue(remaining.none { it in commonSet })
        assertTrue(remaining.none { it in superSet })
        assertEquals(QqFaceCatalog.availableAssetIds, remaining.toSet() + commonSet + superSet)

        val prewarmed = QqFaceCatalog.prewarmPickerFaceIds(
            recentFaceIds = listOf(14, -999, 14, 21),
            limit = 10,
        )
        assertEquals(10, prewarmed.size)
        assertEquals(10, prewarmed.distinct().size)
        assertEquals(14, prewarmed[0])
        assertEquals(21, prewarmed[1])
        assertTrue(prewarmed.all { it in QqFaceCatalog.availableAssetIds })
        assertTrue(QqFaceCatalog.prewarmPickerFaceIds(limit = 0).isEmpty())
    }

    @Test
    fun imeEmojiHandoffDefersPanelAndKeepsBottomPaddingStable() {
        assertFalse(shouldDeferStickerPanelForIme(imeBottomPx = 0, navBarBottomPx = 72))
        assertFalse(shouldDeferStickerPanelForIme(imeBottomPx = 72, navBarBottomPx = 72))
        assertTrue(shouldDeferStickerPanelForIme(imeBottomPx = 900, navBarBottomPx = 72))

        val navBarDp = 24.dp
        val composerOnlyExtraDp = 70.dp
        val reservedHandoffDp = (EMOJI_PANEL_HEIGHT_DP + EMOJI_PANEL_BOTTOM_PADDING_DP).dp + navBarDp

        val atImePeak = computeEffectiveBottomPaddingDp(
            extraBottomDp = composerOnlyExtraDp,
            systemInsetBottomDp = 300.dp,
            minReservedInsetBottomDp = reservedHandoffDp,
        )
        val midRetract = computeEffectiveBottomPaddingDp(
            extraBottomDp = composerOnlyExtraDp,
            systemInsetBottomDp = 150.dp,
            minReservedInsetBottomDp = reservedHandoffDp,
        )
        val afterRetract = computeEffectiveBottomPaddingDp(
            extraBottomDp = composerOnlyExtraDp,
            systemInsetBottomDp = navBarDp,
            minReservedInsetBottomDp = reservedHandoffDp,
        )
        val panelOpened = computeEffectiveBottomPaddingDp(
            extraBottomDp = composerOnlyExtraDp + (EMOJI_PANEL_HEIGHT_DP + EMOJI_PANEL_BOTTOM_PADDING_DP).dp,
            systemInsetBottomDp = navBarDp,
            minReservedInsetBottomDp = 0.dp,
        )

        assertEquals(412.dp, atImePeak)
        assertEquals(412.dp, midRetract)
        assertEquals(412.dp, afterRetract)
        assertEquals(412.dp, panelOpened)
    }

    @Test
    fun androidEmojiPanelHeightSanitizationAndViewportMaxClamp() {
        assertEquals(MIN_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(100f), 0.01f)
        assertEquals(MAX_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(999f), 0.01f)
        assertEquals(DEFAULT_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(Float.NaN), 0.01f)
        assertEquals(DEFAULT_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(Float.POSITIVE_INFINITY), 0.01f)
        assertEquals(410f, sanitizeEmojiPanelHeightDp(410f), 0.01f)

        // Typical phone (~860dp): capped around 62% -> 533.2dp (below absolute max 560dp)
        val phoneMax = computeEffectiveMaxEmojiPanelHeightDp(
            containerHeightDp = 860f,
            topReservedDp = 92f,
            composerBarDp = 64f,
            bottomInsetDp = 24f,
        )
        assertEquals(533.2f, phoneMax, 0.1f)

        // Short screen (~620dp): chrome-available = 620 - 92 - 64 - 24 - 140 = 300dp
        val shortMax = computeEffectiveMaxEmojiPanelHeightDp(
            containerHeightDp = 620f,
            topReservedDp = 92f,
            composerBarDp = 64f,
            bottomInsetDp = 24f,
        )
        assertEquals(300f, shortMax, 0.1f)

        // Large tablet (~1200dp): capped at absolute max 560dp
        val tabletMax = computeEffectiveMaxEmojiPanelHeightDp(
            containerHeightDp = 1200f,
            topReservedDp = 92f,
            composerBarDp = 64f,
            bottomInsetDp = 24f,
        )
        assertEquals(MAX_EMOJI_PANEL_HEIGHT_DP, tabletMax, 0.1f)

        // Unmeasured / tiny container falls back safely
        assertEquals(
            MAX_EMOJI_PANEL_HEIGHT_DP,
            computeEffectiveMaxEmojiPanelHeightDp(
                containerHeightDp = 0f,
                topReservedDp = 92f,
                composerBarDp = 64f,
                bottomInsetDp = 24f,
            ),
            0.1f,
        )
        assertEquals(
            MIN_EMOJI_PANEL_HEIGHT_DP,
            computeEffectiveMaxEmojiPanelHeightDp(
                containerHeightDp = 300f,
                topReservedDp = 92f,
                composerBarDp = 64f,
                bottomInsetDp = 24f,
            ),
            0.1f,
        )
    }

    @Test
    fun synchronizedStickerPanelListTranslationTracksProgressAndStopsWhenSettledOrDeferred() {
        val totalPx = 900f
        assertEquals(
            0f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 0f,
                isInLayout = true,
                isSettledOpen = false,
                syncListWithPanel = true,
            ),
            0.01f,
        )
        assertEquals(
            -450f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 0.5f,
                isInLayout = true,
                isSettledOpen = false,
                syncListWithPanel = true,
            ),
            0.01f,
        )
        assertEquals(
            -900f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 1f,
                isInLayout = true,
                isSettledOpen = false,
                syncListWithPanel = true,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 1f,
                isInLayout = true,
                isSettledOpen = true,
                syncListWithPanel = true,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 0.5f,
                isInLayout = true,
                isSettledOpen = false,
                syncListWithPanel = false,
            ),
            0.01f,
        )
        assertEquals(
            0f,
            computeStickerPanelListTranslationPx(
                panelTotalHeightPx = totalPx,
                progress = 0.5f,
                isInLayout = false,
                isSettledOpen = false,
                syncListWithPanel = true,
            ),
            0.01f,
        )
    }

    @Test
    fun resolveStickerPanelBottomSpacePreventsDoubleCountOnEmojiToKeyboardHandoff() {
        val chromeDp = 64.dp
        val panelTotalDp = 318.dp
        val navDp = 32.dp

        // 1. Emoji panel settled open (no IME)
        val openState = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = true,
            isStickerPanelSettledOpen = true,
            pendingOpenStickerPanel = false,
            pendingImeAfterStickerPanel = false,
            syncListWithStickerPanel = false,
        )
        assertEquals(382.dp, openState.settledBottomDockDp)
        assertFalse(openState.holdListSpaceForHandoff)
        assertEquals(0.dp, openState.reservedHandoffInsetDp)
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = openState.settledBottomDockDp,
                systemInsetBottomDp = navDp,
                minReservedInsetBottomDp = openState.reservedHandoffInsetDp,
            ),
        )

        // Even if a transient flag were true while settled open, mutual exclusion avoids 732dp spike
        val staleFlagWhileSettled = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = true,
            isStickerPanelSettledOpen = true,
            pendingOpenStickerPanel = false,
            pendingImeAfterStickerPanel = true,
            syncListWithStickerPanel = false,
        )
        assertFalse(staleFlagWhileSettled.holdListSpaceForHandoff)
        assertEquals(0.dp, staleFlagWhileSettled.reservedHandoffInsetDp)

        // 2. Immediately after closeStickerPanel(immediately = true) + pendingImeAfterStickerPanel = true
        val handoffState = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = false,
            isStickerPanelSettledOpen = false,
            pendingOpenStickerPanel = false,
            pendingImeAfterStickerPanel = true,
            syncListWithStickerPanel = false,
        )
        assertEquals(64.dp, handoffState.settledBottomDockDp)
        assertTrue(handoffState.holdListSpaceForHandoff)
        assertEquals(350.dp, handoffState.reservedHandoffInsetDp)
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = handoffState.settledBottomDockDp,
                systemInsetBottomDp = navDp,
                minReservedInsetBottomDp = handoffState.reservedHandoffInsetDp,
            ),
        )
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = handoffState.settledBottomDockDp,
                systemInsetBottomDp = 240.dp,
                minReservedInsetBottomDp = handoffState.reservedHandoffInsetDp,
            ),
        )
    }

    @Test
    fun resolveStickerPanelBottomSpaceHoldsSpaceAcrossKeyboardToEmojiHandoff() {
        val chromeDp = 64.dp
        val panelTotalDp = 318.dp
        val navDp = 32.dp

        // 1. IME hiding while pendingOpenStickerPanel = true
        val waitingImeHide = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = false,
            isStickerPanelSettledOpen = false,
            pendingOpenStickerPanel = true,
            pendingImeAfterStickerPanel = false,
            syncListWithStickerPanel = false,
        )
        assertTrue(waitingImeHide.holdListSpaceForHandoff)
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = waitingImeHide.settledBottomDockDp,
                systemInsetBottomDp = 120.dp,
                minReservedInsetBottomDp = waitingImeHide.reservedHandoffInsetDp,
            ),
        )

        // 2. openStickerPanelNow(syncList = false) flips pendingOpen=false, inLayout=true synchronously
        val slidingUp = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = true,
            isStickerPanelSettledOpen = false,
            pendingOpenStickerPanel = false,
            pendingImeAfterStickerPanel = false,
            syncListWithStickerPanel = false,
        )
        assertTrue(slidingUp.holdListSpaceForHandoff)
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = slidingUp.settledBottomDockDp,
                systemInsetBottomDp = navDp,
                minReservedInsetBottomDp = slidingUp.reservedHandoffInsetDp,
            ),
        )

        // 3. Animation completes -> isStickerPanelSettledOpen = true
        val settledOpen = resolveStickerPanelBottomSpace(
            composerChromeOnlyDp = chromeDp,
            stickerPanelTotalHeightDp = panelTotalDp,
            navBarBottomDp = navDp,
            isStickerPanelInLayout = true,
            isStickerPanelSettledOpen = true,
            pendingOpenStickerPanel = false,
            pendingImeAfterStickerPanel = false,
            syncListWithStickerPanel = false,
        )
        assertFalse(settledOpen.holdListSpaceForHandoff)
        assertEquals(
            414.dp,
            computeEffectiveBottomPaddingDp(
                extraBottomDp = settledOpen.settledBottomDockDp,
                systemInsetBottomDp = navDp,
                minReservedInsetBottomDp = settledOpen.reservedHandoffInsetDp,
            ),
        )
    }

    @Test
    fun emojiPanelPinDefaultsFalseAndControlsAutoClose() {
        assertFalse(AppPreferencesState().emojiPanelPinned)
        assertTrue(shouldAutoCloseEmojiPanelAfterSend(isPinned = false))
        assertFalse(shouldAutoCloseEmojiPanelAfterSend(isPinned = true))
    }

    @Test
    fun stickerPanelOnlyAnimatesActiveVisiblePage() {
        assertTrue(shouldAnimateStickerPanelPage(isPanelVisible = true, currentPage = 4, targetPage = 4))
        assertFalse(shouldAnimateStickerPanelPage(isPanelVisible = true, currentPage = 4, targetPage = 2))
        assertFalse(shouldAnimateStickerPanelPage(isPanelVisible = false, currentPage = 4, targetPage = 4))
        assertFalse(shouldAnimateStickerPanelPage(isPanelVisible = false, currentPage = 0, targetPage = 4))
    }

    @Test
    fun glassPillRenderModeSwitchesBetweenLiquidFrostedAndFallback() {
        assertEquals(
            GlassPillRenderMode.LIQUID_GLASS,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = true,
                hasBackdrop = true,
                backdropBlurSupported = true,
            ),
        )
        assertEquals(
            GlassPillRenderMode.FROSTED_GLASS,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = false,
                hasBackdrop = true,
                backdropBlurSupported = true,
            ),
        )
        assertEquals(
            GlassPillRenderMode.SOLID_FALLBACK,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = true,
                hasBackdrop = false,
                backdropBlurSupported = true,
            ),
        )
        assertEquals(
            GlassPillRenderMode.SOLID_FALLBACK,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = false,
                hasBackdrop = false,
                backdropBlurSupported = true,
            ),
        )
        assertEquals(
            GlassPillRenderMode.SOLID_FALLBACK,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = true,
                hasBackdrop = true,
                backdropBlurSupported = false,
            ),
        )
        assertEquals(
            GlassPillRenderMode.SOLID_FALLBACK,
            resolveGlassPillRenderMode(
                liquidGlassEnabled = false,
                hasBackdrop = true,
                backdropBlurSupported = false,
            ),
        )
        assertEquals(24, EMOJI_PANEL_CORNER_RADIUS_DP)
    }

    @Test
    fun androidEmojiPanelFallsBackToBottomSlideWhenDropletDisabled() {
        assertEquals(
            AndroidEmojiPanelAnimationMode.DROPLET_MORPH,
            resolveAndroidEmojiPanelAnimationMode(dropletAnimationEnabled = true),
        )
        assertEquals(
            AndroidEmojiPanelAnimationMode.BOTTOM_SLIDE,
            resolveAndroidEmojiPanelAnimationMode(dropletAnimationEnabled = false),
        )

        assertEquals(
            0.72f,
            resolveStickerPanelProgress(
                dropletAnimationEnabled = true,
                dropletProgress = 0.72f,
                slideProgress = 0.15f,
            ),
            0.001f,
        )
        assertEquals(
            0.45f,
            resolveStickerPanelProgress(
                dropletAnimationEnabled = false,
                dropletProgress = 0.90f,
                slideProgress = 0.45f,
            ),
            0.001f,
        )
        assertEquals(
            1f,
            resolveStickerPanelProgress(
                dropletAnimationEnabled = true,
                dropletProgress = 1.08f,
                slideProgress = 0f,
            ),
            0.001f,
        )

        // Slide-up geometry: starts fully tucked below bottom edge (heightPx), lands at 0f
        assertEquals(900f, computeEmojiPanelSlideTranslationPx(900f, 0f), 0.01f)
        assertEquals(450f, computeEmojiPanelSlideTranslationPx(900f, 0.5f), 0.01f)
        assertEquals(0f, computeEmojiPanelSlideTranslationPx(900f, 1f), 0.01f)
        assertEquals(0f, computeEmojiPanelSlideTranslationPx(0f, 0.3f), 0.01f)

        // Slide-up alpha ramps in early and clamps cleanly to [0, 1]
        assertEquals(0f, computeEmojiPanelSlideAlpha(0f), 0.001f)
        assertEquals(0.35f, computeEmojiPanelSlideAlpha(0.1f), 0.001f)
        assertEquals(1f, computeEmojiPanelSlideAlpha(0.5f), 0.001f)
        assertEquals(1f, computeEmojiPanelSlideAlpha(1f), 0.001f)
    }
}
