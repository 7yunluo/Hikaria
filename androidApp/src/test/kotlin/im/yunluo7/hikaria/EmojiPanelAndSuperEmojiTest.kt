// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_LOCAL_EMPTY
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_PACK_PREFIX
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_QQ_FACE
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_RECENT
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_ROAMING
import im.yunluo7.hikaria.data.EMOJI_PANEL_TAB_SEARCH
import im.yunluo7.hikaria.data.LocalStickerPack
import im.yunluo7.hikaria.data.LocalStickerState
import im.yunluo7.hikaria.data.LocalStickerStateCodec
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.QqFaceCatalog
import im.yunluo7.hikaria.protocol.QqSuperEmojiLottiePaths
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.ui.screens.encodeEmojiPanelTabKey
import im.yunluo7.hikaria.ui.screens.resolveEmojiPanelPage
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
}
