// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.VOICE_SAMPLE_RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.sin

class DesktopPlatformPerfTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun desktopImageProcessorProbesHeaderBoundsAndReencodesOversizedImage() {
        val pngFile = File(tempFolder.root, "sample_120x80.png")
        val img = BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB).apply {
            createGraphics().apply {
                color = Color(0x22, 0x88, 0xEE)
                fillRect(0, 0, 120, 80)
                dispose()
            }
        }
        ImageIO.write(img, "png", pngFile)

        val bounds = DesktopImageProcessor.probeBounds(pngFile)
        assertEquals(120 to 80, bounds)

        val rawBytes = pngFile.readBytes()
        val passthrough = DesktopImageProcessor.prepare(rawBytes, "image/png", sendOriginal = false)
        assertEquals(120, passthrough.width)
        assertEquals(80, passthrough.height)
        assertSame("Small PNG passthrough should not copy bytes", rawBytes, passthrough.bytes)

        // 大图缩放编码路径（覆盖单次解码 + SkData 释放）
        val big = BufferedImage(2600, 1300, BufferedImage.TYPE_INT_RGB)
        val bigBytes = ByteArrayOutputStream().use { baos ->
            ImageIO.write(big, "png", baos)
            baos.toByteArray()
        }
        val compressed = DesktopImageProcessor.prepare(bigBytes, "image/png", sendOriginal = false)
        assertEquals("image/jpeg", compressed.mimeType)
        assertNotNull(compressed.width)
        assertNotNull(compressed.height)
        assertTrue(maxOf(compressed.width!!, compressed.height!!) <= 2048)
    }

    @Test
    fun desktopTrayMenuBuilderSelectsTop12SinglePassAndCachesIcons() {
        val rooms = (1..500).map { i ->
            Room(
                roomId = i.toLong(),
                roomName = "好友 $i",
                unreadCount = (i % 5) + 1,
                utime = 1_700_000_000_000L + i * 1000L,
                lastMessage = LastMessage(content = "preview $i", timestamp = "09:00"),
            )
        }
        val prefs = AppPreferencesState(notificationsEnabled = true)
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "Tester",
            accountUin = 10001L,
            rooms = rooms,
            prefs = prefs,
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.ONLINE,
            notificationMode = NotificationMode.QQ_NATIVE,
        )
        assertEquals(rooms.sumOf { it.unreadCount }, snapshot.totalUnread)
        assertEquals(12, snapshot.unreadRooms.size)
        assertEquals((500L downTo 489L).toList(), snapshot.unreadRooms.map { it.roomId })

        val iconNormal1 = TrayIconRenderer.renderIcon(size = 32, hasUnread = false)
        val iconNormal2 = TrayIconRenderer.renderIcon(size = 32, hasUnread = false)
        val iconUnread = TrayIconRenderer.renderIcon(size = 32, hasUnread = true)
        assertSame("Identical tray icon request must reuse cached BufferedImage", iconNormal1, iconNormal2)
        assertNotSame(iconNormal1, iconUnread)
    }

    @Test
    fun desktopVideoPosterPeekDoesNotPerformBlockingDiskDecode() {
        val dbFile = File(tempFolder.root, "poster_cache.db")
        val cacheDir = File(tempFolder.root, "poster_media")
        val store = LocalCacheStore(dbFile)
        val mgr = MediaCacheManager(cacheDir, store)
        try {
            val file = MessageFile(type = "video/mp4", url = "https://cdn.example.invalid/clip.mp4", name = "clip.mp4")
            val videoKey = MediaCacheKey.forMessageFile(-555L, "vid_msg_1", file)
            val posterKey = MediaCacheKey.videoPosterKeyFor(videoKey)

            val jpgBytes = ByteArrayOutputStream().use { baos ->
                ImageIO.write(BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB), "jpg", baos)
                baos.toByteArray()
            }
            mgr.putBytes(
                cacheKey = posterKey,
                roomId = -555L,
                messageId = "vid_msg_1",
                category = MediaCacheCategory.VIDEOS,
                sourceUrl = "",
                bytes = jpgBytes,
                suggestedName = "poster.jpg",
                mimeType = "image/jpeg",
            )

            // 磁盘上已有封面，但内存未预热时 peekCachedPoster 必须 O(1) 返回 null（不阻塞 UI 线程解码磁盘 JPEG）
            val peeked = DesktopVideoPosterManager.peekCachedPoster(mgr, -555L, "vid_msg_1", file)
            assertNull(peeked)
        } finally {
            mgr.close()
            store.close()
        }
    }

    @Test
    fun pcmTimeStretcherFastFloatCorrelationMaintainsAudioDuration() {
        val sampleCount = VOICE_SAMPLE_RATE * 2 // 2 seconds
        val input = ShortArray(sampleCount) { i ->
            (sin(2.0 * PI * 440.0 * i / VOICE_SAMPLE_RATE) * 16000.0).toInt().toShort()
        }
        val stretched = PcmTimeStretcher.stretch(input, speed = 1.5f, sampleRate = VOICE_SAMPLE_RATE)
        assertTrue(stretched.size in (sampleCount / 2)..sampleCount)
        assertTrue(stretched.any { it != 0.toShort() })
    }

    @Test
    fun desktopPlatformCachesSystemFontFamilies() {
        val first = DesktopPlatform.listSystemFontFamilies()
        val second = DesktopPlatform.listSystemFontFamilies()
        if (first.isNotEmpty()) {
            assertSame("System font family list should be cached across calls", first, second)
        }
        assertEquals(first, first.distinct().sorted())
    }
}
