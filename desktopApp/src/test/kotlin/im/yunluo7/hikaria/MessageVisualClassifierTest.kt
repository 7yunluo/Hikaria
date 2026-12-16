// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.ui.chat.MessageVisualMode
import im.yunluo7.hikaria.ui.chat.RowMediaVisualState
import im.yunluo7.hikaria.ui.chat.classifyMessageVisualMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageVisualClassifierTest {

    @Test
    fun classifiesDeclaredStickersAndPhotosAccurately() {
        val declaredFace = MessageFile(
            type = "image/jpeg",
            url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-ABCD/0",
            isFace = true,
            width = 300,
            height = 300,
        )
        assertTrue(MessageVisualClassifier.isDeclaredSticker(declaredFace))
        assertEquals(ImageVisualKind.STICKER, MessageVisualClassifier.classifyMessageFile(declaredFace))

        val bfaceSticker = MessageFile(
            type = "image/webp",
            url = "https://gxh.vip.qq.com/club/item/parcel/item/ab/abcdef0123456789/raw300.gif",
            isFace = false,
        )
        assertTrue(MessageVisualClassifier.isDeclaredSticker(bfaceSticker))
        assertEquals(ImageVisualKind.STICKER, MessageVisualClassifier.classifyMessageFile(bfaceSticker))

        val smallGifSticker = MessageFile(
            type = "image/gif",
            url = "https://example.com/meme.gif",
            width = 240,
            height = 240,
        )
        assertTrue(MessageVisualClassifier.isDeclaredSticker(smallGifSticker))
        assertEquals(ImageVisualKind.STICKER, MessageVisualClassifier.classifyMessageFile(smallGifSticker))

        val largeAnimatedPhoto = MessageFile(
            type = "image/jpeg",
            url = "https://example.com/screencast.gif",
        )
        assertEquals(
            ImageVisualKind.PHOTO,
            MessageVisualClassifier.classifyMessageFile(
                largeAnimatedPhoto,
                decodedWidth = 1280,
                decodedHeight = 720,
                isAnimated = true,
            ),
        )

        val animatedOicqMeme = MessageFile(
            type = "image/jpeg",
            url = "https://gchat.qpic.cn/download?fileid=xyz",
        )
        assertEquals(
            ImageVisualKind.STICKER,
            MessageVisualClassifier.classifyMessageFile(
                animatedOicqMeme,
                decodedWidth = 320,
                decodedHeight = 320,
                isAnimated = true,
            ),
        )

        val regularPhoto = MessageFile(
            type = "image/jpeg",
            url = "https://gchat.qpic.cn/gchatpic_new/0/0-0-PHOTO/0",
            width = 1080,
            height = 1920,
            isFace = false,
        )
        assertFalse(MessageVisualClassifier.isDeclaredSticker(regularPhoto))
        assertEquals(
            ImageVisualKind.PHOTO,
            MessageVisualClassifier.classifyMessageFile(regularPhoto, decodedWidth = 1080, decodedHeight = 1920, isAnimated = false),
        )
    }

    @Test
    fun computesPhotoAndStickerDisplayDimensions() {
        val landscape = MessageVisualClassifier.computePhotoDisplaySize(16f / 9f)
        assertEquals(260f, landscape.widthDp, 0.01f)
        assertTrue(landscape.heightDp in 96f..310f)
        assertFalse(landscape.isLongImage)

        val portrait = MessageVisualClassifier.computePhotoDisplaySize(9f / 16f)
        assertTrue(portrait.heightDp <= 310f)
        assertTrue(portrait.widthDp in 116f..260f)
        assertFalse(portrait.isLongImage)

        val longScreenshot = MessageVisualClassifier.computePhotoDisplaySize(400f / 2000f)
        assertTrue(longScreenshot.isLongImage)
        assertEquals(310f, longScreenshot.heightDp, 0.01f)
        assertEquals(88f, longScreenshot.widthDp, 0.01f)

        val tallPhoto = MessageVisualClassifier.computePhotoDisplaySize(400f / 1200f)
        assertTrue(tallPhoto.isLongImage)
        assertEquals(310f, tallPhoto.heightDp, 0.01f)
        assertEquals(103.33f, tallPhoto.widthDp, 0.05f)

        val wideBanner = MessageVisualClassifier.computePhotoDisplaySize(1500f / 400f)
        assertTrue(wideBanner.isLongImage)
        assertEquals(260f, wideBanner.widthDp, 0.01f)
        assertEquals(69.33f, wideBanner.heightDp, 0.05f)

        val fallback = MessageVisualClassifier.computePhotoDisplaySize(null)
        assertEquals(220f, fallback.widthDp, 0.01f)
        assertEquals(165f, fallback.heightDp, 0.01f)
        assertFalse(fallback.isLongImage)

        val squareSticker = MessageVisualClassifier.computeStickerDisplaySize(1f)
        assertEquals(148f, squareSticker.widthDp, 0.01f)
        assertEquals(148f, squareSticker.heightDp, 0.01f)

        val wideSticker = MessageVisualClassifier.computeStickerDisplaySize(2f)
        assertEquals(148f, wideSticker.widthDp, 0.01f)
        assertEquals(74f, wideSticker.heightDp, 0.01f)

        val tallSticker = MessageVisualClassifier.computeStickerDisplaySize(0.3f)
        assertEquals(148f, tallSticker.heightDp, 0.01f)
        assertTrue(tallSticker.widthDp >= 72f)
    }

    @Test
    fun resolvesEffectiveStickerUsingDecodedMetaCache() {
        MediaVisualMetaCache.clear()
        val animatedFile = MessageFile(
            type = "image/jpeg",
            url = "https://gchat.qpic.cn/download?fileid=sticker1",
        )
        assertFalse(MessageVisualClassifier.isDeclaredSticker(animatedFile))
        assertFalse(MessageVisualClassifier.isEffectiveSticker(animatedFile, cacheKey = "k1"))

        MediaVisualMetaCache.put(
            cacheKey = "k1",
            url = animatedFile.url,
            meta = DecodedMediaMeta(width = 300, height = 300, isAnimated = true, isSticker = true),
        )
        assertTrue(MessageVisualClassifier.isEffectiveSticker(animatedFile, cacheKey = "k1"))
        MediaVisualMetaCache.clear()
    }

    @Test
    fun rowMediaVisualStateUpdatesRatioEvenWhenMetaCachePopulatedAfterInit() {
        MediaVisualMetaCache.clear()
        try {
            val file = MessageFile(
                type = "image/jpeg",
                url = "https://gchat.qpic.cn/download?fileid=square_meme",
                width = null,
                height = null,
            )
            val state = RowMediaVisualState(roomId = -1001L, messageId = "m1", files = listOf(file))
            assertEquals(null, state.effectiveRatio(0, file))

            val cacheKey = MediaCacheKey.forMessageFile(-1001L, "m1", file)
            MediaVisualMetaCache.put(
                cacheKey = cacheKey,
                url = file.url,
                meta = DecodedMediaMeta(width = 500, height = 500, isAnimated = false, isSticker = false),
            )

            state.onMediaDecoded(0, file, width = 500, height = 500, animated = false)

            assertEquals(1.0f, state.detectedRatios[0] ?: -1f, 0.001f)
            assertEquals(1.0f, state.effectiveRatio(0, file) ?: -1f, 0.001f)
            val displaySize = MessageVisualClassifier.computePhotoDisplaySize(state.effectiveRatio(0, file))
            assertEquals(260f, displaySize.widthDp, 0.01f)
            assertEquals(260f, displaySize.heightDp, 0.01f)
        } finally {
            MediaVisualMetaCache.clear()
        }
    }

    @Test
    fun rowMediaVisualStateUpdatesStickerAndAnimatedFlagsAfterDecode() {
        MediaVisualMetaCache.clear()
        try {
            val file = MessageFile(
                type = "image/jpeg",
                url = "https://gchat.qpic.cn/download?fileid=anim_sticker",
                width = null,
                height = null,
            )
            val state = RowMediaVisualState(roomId = -1001L, messageId = "m2", files = listOf(file))
            assertFalse(state.isEffectiveSticker(0, file))
            assertFalse(state.effectiveAnimated(0, file))

            val cacheKey = MediaCacheKey.forMessageFile(-1001L, "m2", file)
            MediaVisualMetaCache.put(
                cacheKey = cacheKey,
                url = file.url,
                meta = DecodedMediaMeta(width = 300, height = 300, isAnimated = true, isSticker = true),
            )

            state.onMediaDecoded(0, file, width = 300, height = 300, animated = true)

            assertEquals(true, state.detectedStickerFlags[0])
            assertEquals(true, state.detectedAnimatedFlags[0])
            assertEquals(1.0f, state.detectedRatios[0] ?: -1f, 0.001f)
            assertTrue(state.isEffectiveSticker(0, file))
            assertTrue(state.effectiveAnimated(0, file))
        } finally {
            MediaVisualMetaCache.clear()
        }
    }

    @Test
    fun rowMediaVisualStateUsesInitialCacheWithoutRedundantStateWritesOnReentry() {
        MediaVisualMetaCache.clear()
        try {
            val file = MessageFile(
                type = "image/jpeg",
                url = "https://gchat.qpic.cn/download?fileid=cached_photo",
                width = null,
                height = null,
            )
            val cacheKey = MediaCacheKey.forMessageFile(-1001L, "m3", file)
            MediaVisualMetaCache.put(
                cacheKey = cacheKey,
                url = file.url,
                meta = DecodedMediaMeta(width = 500, height = 500, isAnimated = false, isSticker = false),
            )

            val state = RowMediaVisualState(roomId = -1001L, messageId = "m3", files = listOf(file))
            assertEquals(1.0f, state.effectiveRatio(0, file) ?: -1f, 0.001f)

            state.onMediaDecoded(0, file, width = 500, height = 500, animated = false)

            assertTrue(state.detectedRatios.isEmpty())
            assertTrue(state.detectedAnimatedFlags.isEmpty())
            assertTrue(state.detectedStickerFlags.isEmpty())
        } finally {
            MediaVisualMetaCache.clear()
        }
    }

    @Test
    fun rowMediaVisualStateDoesNotDowngradeAnimatedStickerOnTransientStaticDecode() {
        MediaVisualMetaCache.clear()
        try {
            val file = MessageFile(
                type = "image/jpeg",
                url = "https://gchat.qpic.cn/download?fileid=animated_gif_sticker",
                width = null,
                height = null,
            )
            val state = RowMediaVisualState(roomId = -1001L, messageId = "m4", files = listOf(file))
            state.onMediaDecoded(0, file, width = 320, height = 320, animated = true)
            assertTrue(state.effectiveAnimated(0, file))
            assertTrue(state.isEffectiveSticker(0, file))

            // Simulate a transient static first-frame callback while animated frames are re-decoding.
            state.onMediaDecoded(0, file, width = 320, height = 320, animated = false)
            assertTrue(state.effectiveAnimated(0, file))
            assertTrue(state.isEffectiveSticker(0, file))

            val cacheKey = MediaCacheKey.forMessageFile(-1001L, "m4", file)
            val cached = MediaVisualMetaCache.get(cacheKey, file.url)
            assertTrue(cached?.isAnimated == true)
            assertTrue(cached?.isSticker == true)
        } finally {
            MediaVisualMetaCache.clear()
        }
    }

    @Test
    fun computesVideoDisplaySizeAndClassifiesFramelessVideo() {
        val landscape = MessageVisualClassifier.computeVideoDisplaySize(16f / 9f)
        assertEquals(260f, landscape.widthDp, 0.01f)
        assertTrue(landscape.heightDp in 110f..320f)

        val portrait = MessageVisualClassifier.computeVideoDisplaySize(9f / 16f)
        assertTrue(portrait.heightDp <= 320f)
        assertTrue(portrait.widthDp in 148f..260f)

        val fallback = MessageVisualClassifier.computeVideoDisplaySize(null)
        assertEquals(240f, fallback.widthDp, 0.01f)
        assertEquals(150f, fallback.heightDp, 0.01f)

        val videoFile = MessageFile(type = "video/mp4", url = "https://example.com/clip.mp4", name = "clip.mp4")
        val videoOnlyMsg = Message(
            id = "mv1",
            roomId = -1001L,
            senderId = 1L,
            username = "Alice",
            content = "clip.mp4",
            timestamp = "10:00",
            time = 1_000L,
            files = listOf(videoFile),
        )
        assertEquals(
            MessageVisualMode.FRAMELESS_VIDEO,
            classifyMessageVisualMode(videoOnlyMsg, hasCard = false, standaloneFace = null, displayBody = "clip.mp4"),
        )

        val videoWithCaptionMsg = videoOnlyMsg.copy(id = "mv2", content = "看这个搞笑视频")
        assertEquals(
            MessageVisualMode.STANDARD_BUBBLE,
            classifyMessageVisualMode(videoWithCaptionMsg, hasCard = false, standaloneFace = null, displayBody = "看这个搞笑视频"),
        )
    }
}
