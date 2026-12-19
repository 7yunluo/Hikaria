// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.media.GalleryVisibleGridItemBounds
import im.yunluo7.hikaria.ui.media.LocalGalleryImage
import im.yunluo7.hikaria.ui.media.PickerSheetDetent
import im.yunluo7.hikaria.ui.media.buildAlbumsFromImages
import im.yunluo7.hikaria.ui.media.buildGallerySnapshot
import im.yunluo7.hikaria.ui.media.computeGalleryFastScrollTarget
import im.yunluo7.hikaria.ui.media.computePickerVisibleContentHeightPx
import im.yunluo7.hikaria.ui.media.computePinchedColumnCount
import im.yunluo7.hikaria.ui.media.computeSwipeUpLiftOffsetPx
import im.yunluo7.hikaria.ui.media.filterImagesByAlbum
import im.yunluo7.hikaria.ui.media.formatGalleryDateLabel
import im.yunluo7.hikaria.ui.media.formatVideoDuration
import im.yunluo7.hikaria.ui.media.mergeGalleryMedia
import im.yunluo7.hikaria.ui.media.normalizeEpochSeconds
import im.yunluo7.hikaria.ui.media.normalizeGalleryRelativePath
import im.yunluo7.hikaria.ui.media.resolveGalleryBucketName
import im.yunluo7.hikaria.ui.media.resolveGalleryScrollIndicatorMediaIndex
import im.yunluo7.hikaria.ui.media.resolveGalleryTimestampSec
import im.yunluo7.hikaria.ui.media.resolveSheetSnapTarget
import im.yunluo7.hikaria.ui.media.shouldAbortSwipeUpSend
import im.yunluo7.hikaria.ui.media.shouldLockSwipeUpSend
import im.yunluo7.hikaria.ui.media.shouldTriggerSwipeUpSend
import im.yunluo7.hikaria.ui.media.toggleImageSelection
import im.yunluo7.hikaria.ui.media.toggleMediaSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class LocalImageGalleryTest {

    private fun sampleImage(
        id: Long,
        bucketId: Long,
        bucketName: String,
        dateAddedSec: Long,
    ): LocalGalleryImage = LocalGalleryImage(
        id = id,
        uriString = "content://media/external/images/media/$id",
        displayName = "img_$id.jpg",
        sizeBytes = 1024L * id,
        mimeType = "image/jpeg",
        bucketId = bucketId,
        bucketName = bucketName,
        dateAddedSec = dateAddedSec,
        width = 1080,
        height = 1920,
    )

    @Test
    fun buildAlbumsFromImagesGroupsAndOrdersByNewest() {
        val images = listOf(
            sampleImage(id = 1, bucketId = 10L, bucketName = "Screenshots", dateAddedSec = 300L),
            sampleImage(id = 2, bucketId = 20L, bucketName = "Camera", dateAddedSec = 200L),
            sampleImage(id = 3, bucketId = 10L, bucketName = "Screenshots", dateAddedSec = 100L),
        )

        val albums = buildAlbumsFromImages(images)
        assertEquals(3, albums.size)

        assertEquals(null, albums[0].bucketId)
        assertEquals("全部照片", albums[0].name)
        assertEquals(3, albums[0].count)
        assertEquals("content://media/external/images/media/1", albums[0].coverUriString)

        assertEquals(10L, albums[1].bucketId)
        assertEquals("Screenshots", albums[1].name)
        assertEquals(2, albums[1].count)

        assertEquals(20L, albums[2].bucketId)
        assertEquals("Camera", albums[2].name)
        assertEquals(1, albums[2].count)
    }

    @Test
    fun buildAlbumsFromEmptyListReturnsAllPhotosPlaceholder() {
        val albums = buildAlbumsFromImages(emptyList())
        assertEquals(1, albums.size)
        assertEquals(null, albums[0].bucketId)
        assertEquals("全部照片", albums[0].name)
        assertEquals(0, albums[0].count)
        assertEquals(null, albums[0].coverUriString)
    }

    @Test
    fun filterImagesByAlbumReturnsAllOrMatchingBucket() {
        val images = listOf(
            sampleImage(id = 1, bucketId = 10L, bucketName = "Screenshots", dateAddedSec = 300L),
            sampleImage(id = 2, bucketId = 20L, bucketName = "Camera", dateAddedSec = 200L),
            sampleImage(id = 3, bucketId = 10L, bucketName = "Screenshots", dateAddedSec = 100L),
        )

        assertEquals(listOf(1L, 2L, 3L), filterImagesByAlbum(images, null).map { it.id })
        assertEquals(listOf(1L, 3L), filterImagesByAlbum(images, 10L).map { it.id })
        assertEquals(emptyList<Long>(), filterImagesByAlbum(images, 99L).map { it.id })
    }

    @Test
    fun toggleImageSelectionPreservesOrderAndRespectsMaxItems() {
        var selected = emptyList<Long>()
        selected = toggleImageSelection(selected, 101L, maxItems = 2)
        selected = toggleImageSelection(selected, 202L, maxItems = 2)
        assertEquals(listOf(101L, 202L), selected)

        // Cannot exceed maxItems
        selected = toggleImageSelection(selected, 303L, maxItems = 2)
        assertEquals(listOf(101L, 202L), selected)

        // Removing first keeps order of remaining
        selected = toggleImageSelection(selected, 101L, maxItems = 2)
        assertEquals(listOf(202L), selected)

        selected = toggleImageSelection(selected, 303L, maxItems = 2)
        assertEquals(listOf(202L, 303L), selected)
    }

    @Test
    fun resolveSheetSnapTargetHandlesFlingsAndSlowDrags() {
        val half = 1100f
        val full = 2200f

        // Fast fling up always expands to full
        assertEquals(
            PickerSheetDetent.FULL,
            resolveSheetSnapTarget(currentHeightPx = 1150f, halfHeightPx = half, fullHeightPx = full, velocityY = -800f),
        )

        // Fast fling down from upper region returns to half
        assertEquals(
            PickerSheetDetent.HALF,
            resolveSheetSnapTarget(currentHeightPx = 1800f, halfHeightPx = half, fullHeightPx = full, velocityY = 800f),
        )

        // Fast fling down from near/below half dismisses
        assertEquals(
            PickerSheetDetent.DISMISS,
            resolveSheetSnapTarget(currentHeightPx = 1150f, halfHeightPx = half, fullHeightPx = full, velocityY = 800f),
        )

        // Slow drag above midpoint snaps to full
        assertEquals(
            PickerSheetDetent.FULL,
            resolveSheetSnapTarget(currentHeightPx = 1700f, halfHeightPx = half, fullHeightPx = full, velocityY = 0f),
        )

        // Slow drag below midpoint but above dismiss threshold snaps to half
        assertEquals(
            PickerSheetDetent.HALF,
            resolveSheetSnapTarget(currentHeightPx = 1400f, halfHeightPx = half, fullHeightPx = full, velocityY = 0f),
        )

        // Slow drag far below half dismisses
        assertEquals(
            PickerSheetDetent.DISMISS,
            resolveSheetSnapTarget(currentHeightPx = 500f, halfHeightPx = half, fullHeightPx = full, velocityY = 0f),
        )
    }

    @Test
    fun buildAlbumsSupportsCustomAllAlbumNameForVideos() {
        val videos = listOf(
            sampleImage(id = 1, bucketId = 10L, bucketName = "Movies", dateAddedSec = 300L).copy(
                mimeType = "video/mp4",
                durationMs = 15_000L,
                isVideo = true,
            ),
        )
        val albums = buildAlbumsFromImages(videos, allAlbumName = "全部视频")
        assertEquals(2, albums.size)
        assertEquals("全部视频", albums[0].name)
        assertEquals(1, albums[0].count)

        val emptyAlbums = buildAlbumsFromImages(emptyList(), allAlbumName = "全部视频")
        assertEquals("全部视频", emptyAlbums[0].name)
        assertEquals(0, emptyAlbums[0].count)
    }

    @Test
    fun computePinchedColumnCountScalesAndClampsBetween4And32() {
        // Pinch-in (zoom < 1f) increases column count
        assertEquals(8, computePinchedColumnCount(startColumns = 4, cumulativeZoom = 0.5f))
        assertEquals(16, computePinchedColumnCount(startColumns = 8, cumulativeZoom = 0.5f))
        assertEquals(32, computePinchedColumnCount(startColumns = 16, cumulativeZoom = 0.5f))
        assertEquals(32, computePinchedColumnCount(startColumns = 16, cumulativeZoom = 0.1f))

        // Pinch-out (zoom > 1f) decreases column count
        assertEquals(16, computePinchedColumnCount(startColumns = 32, cumulativeZoom = 2.0f))
        assertEquals(8, computePinchedColumnCount(startColumns = 16, cumulativeZoom = 2.0f))
        assertEquals(4, computePinchedColumnCount(startColumns = 8, cumulativeZoom = 2.0f))
        assertEquals(4, computePinchedColumnCount(startColumns = 4, cumulativeZoom = 3.0f))

        // Invalid zoom values safely return clamped startColumns
        assertEquals(4, computePinchedColumnCount(startColumns = 2, cumulativeZoom = 0f))
        assertEquals(12, computePinchedColumnCount(startColumns = 12, cumulativeZoom = -1f))
        assertEquals(12, computePinchedColumnCount(startColumns = 12, cumulativeZoom = Float.NaN))
    }

    @Test
    fun formatVideoDurationFormatsSecondsMinutesAndHours() {
        assertEquals("0:00", formatVideoDuration(0L))
        assertEquals("0:09", formatVideoDuration(9_500L))
        assertEquals("1:05", formatVideoDuration(65_000L))
        assertEquals("1:02:03", formatVideoDuration((3600L + 120L + 3L) * 1000L))
    }

    @Test
    fun mergeGalleryMediaSortsMixedImagesAndVideosByNewestAndAppliesLimit() {
        val images = listOf(
            sampleImage(id = 10, bucketId = 1L, bucketName = "Camera", dateAddedSec = 200L),
            sampleImage(id = 20, bucketId = 1L, bucketName = "Camera", dateAddedSec = 400L),
        )
        val videos = listOf(
            sampleImage(id = 15, bucketId = 2L, bucketName = "Movies", dateAddedSec = 300L).copy(
                uriString = "content://media/external/video/media/15",
                mimeType = "video/mp4",
                isVideo = true,
            ),
            sampleImage(id = 25, bucketId = 2L, bucketName = "Movies", dateAddedSec = 400L).copy(
                uriString = "content://media/external/video/media/25",
                mimeType = "video/mp4",
                isVideo = true,
            ),
        )

        val merged = mergeGalleryMedia(images, videos, limit = 3)
        assertEquals(listOf(25L, 20L, 15L), merged.map { it.id })
        assertEquals(listOf(true, false, true), merged.map { it.isVideo })
        assertEquals(emptyList<LocalGalleryImage>(), mergeGalleryMedia(images, videos, limit = 0))
    }

    @Test
    fun buildAlbumsFromMixedMediaSetsCoverIsVideoPerAlbum() {
        val mixed = listOf(
            sampleImage(id = 1, bucketId = 10L, bucketName = "Camera", dateAddedSec = 500L).copy(
                uriString = "content://media/external/video/media/1",
                mimeType = "video/mp4",
                isVideo = true,
            ),
            sampleImage(id = 2, bucketId = 10L, bucketName = "Camera", dateAddedSec = 300L),
            sampleImage(id = 3, bucketId = 20L, bucketName = "Screenshots", dateAddedSec = 400L),
        )

        val albums = buildAlbumsFromImages(mixed, allAlbumName = "全部媒体")
        assertEquals(3, albums.size)
        assertEquals("全部媒体", albums[0].name)
        assertTrue(albums[0].coverIsVideo)
        assertEquals(10L, albums[1].bucketId)
        assertTrue(albums[1].coverIsVideo)
        assertEquals(20L, albums[2].bucketId)
        assertFalse(albums[2].coverIsVideo)
    }

    @Test
    fun toggleMediaSelectionAvoidsIdCollisionsBetweenImageAndVideoUris() {
        val imgUri = "content://media/external/images/media/42"
        val vidUri = "content://media/external/video/media/42"

        var selected = emptyList<String>()
        selected = toggleMediaSelection(selected, imgUri, maxItems = 2)
        selected = toggleMediaSelection(selected, vidUri, maxItems = 2)
        assertEquals(listOf(imgUri, vidUri), selected)

        // Third item rejected at maxItems = 2
        selected = toggleMediaSelection(selected, "content://media/external/images/media/99", maxItems = 2)
        assertEquals(listOf(imgUri, vidUri), selected)

        // Removing image keeps video
        selected = toggleMediaSelection(selected, imgUri, maxItems = 2)
        assertEquals(listOf(vidUri), selected)
    }

    @Test
    fun swipeUpSendGestureMathHandlesDirectionsThresholdsAndFlings() {
        val slop = 16f
        // Horizontal drag aborts swipe-up
        assertTrue(shouldAbortSwipeUpSend(totalDx = 24f, totalDy = -8f, touchSlopPx = slop))
        assertFalse(shouldLockSwipeUpSend(totalDx = 24f, totalDy = -8f, touchSlopPx = slop))

        // Downward drag aborts swipe-up
        assertTrue(shouldAbortSwipeUpSend(totalDx = 2f, totalDy = 24f, touchSlopPx = slop))
        assertFalse(shouldLockSwipeUpSend(totalDx = 2f, totalDy = 24f, touchSlopPx = slop))

        // Upward vertical-biased drag locks swipe-up
        assertFalse(shouldAbortSwipeUpSend(totalDx = 6f, totalDy = -30f, touchSlopPx = slop))
        assertTrue(shouldLockSwipeUpSend(totalDx = 6f, totalDy = -30f, touchSlopPx = slop))

        // Lift offset clamps to [-maxLiftPx, 0f]
        assertEquals(0f, computeSwipeUpLiftOffsetPx(rawDy = 12f, maxLiftPx = 200f), 0.01f)
        assertEquals(-90f, computeSwipeUpLiftOffsetPx(rawDy = -90f, maxLiftPx = 200f), 0.01f)
        assertEquals(-200f, computeSwipeUpLiftOffsetPx(rawDy = -350f, maxLiftPx = 200f), 0.01f)

        // Threshold triggers on distance or quick upward fling
        assertFalse(shouldTriggerSwipeUpSend(liftOffsetPx = -60f, triggerThresholdPx = 140f, velocityYPxPerSec = -200f))
        assertTrue(shouldTriggerSwipeUpSend(liftOffsetPx = -140f, triggerThresholdPx = 140f, velocityYPxPerSec = 0f))
        assertTrue(shouldTriggerSwipeUpSend(liftOffsetPx = -70f, triggerThresholdPx = 140f, velocityYPxPerSec = -1300f))
    }

    @Test
    fun computePickerVisibleContentHeightPxStaysStableBelowHalfAndGrowsAboveHalf() {
        val half = 1000f
        val top = 160f
        val bottom = 180f
        val minContent = 300f

        // Below or at halfHeightPx, content height remains pinned to halfHeightPx - top - bottom
        val settledHalf = computePickerVisibleContentHeightPx(
            sheetHeightPx = half,
            halfHeightPx = half,
            contentTopInSheetPx = top,
            bottomBarHeightPx = bottom,
            minVisibleContentPx = minContent,
        )
        assertEquals(660f, settledHalf, 0.01f)
        assertEquals(
            settledHalf,
            computePickerVisibleContentHeightPx(
                sheetHeightPx = 0f,
                halfHeightPx = half,
                contentTopInSheetPx = top,
                bottomBarHeightPx = bottom,
                minVisibleContentPx = minContent,
            ),
            0.01f,
        )
        assertEquals(
            settledHalf,
            computePickerVisibleContentHeightPx(
                sheetHeightPx = 550f,
                halfHeightPx = half,
                contentTopInSheetPx = top,
                bottomBarHeightPx = bottom,
                minVisibleContentPx = minContent,
            ),
            0.01f,
        )

        // Above halfHeightPx, available content height grows linearly
        assertEquals(
            1160f,
            computePickerVisibleContentHeightPx(
                sheetHeightPx = 1500f,
                halfHeightPx = half,
                contentTopInSheetPx = top,
                bottomBarHeightPx = bottom,
                minVisibleContentPx = minContent,
            ),
            0.01f,
        )

        // Clamps to minVisibleContentPx when remaining space is smaller
        assertEquals(
            minContent,
            computePickerVisibleContentHeightPx(
                sheetHeightPx = 400f,
                halfHeightPx = 400f,
                contentTopInSheetPx = top,
                bottomBarHeightPx = bottom,
                minVisibleContentPx = minContent,
            ),
            0.01f,
        )
    }

    @Test
    fun mergeGalleryMediaReturnsAllItemsBeyond1000WhenUnlimited() {
        val images = (1..1500).map { idx ->
            sampleImage(
                id = idx.toLong(),
                bucketId = 1L,
                bucketName = "Camera",
                dateAddedSec = (2000 - idx).toLong(),
            )
        }
        val videos = (1..200).map { idx ->
            sampleImage(
                id = (10_000 + idx).toLong(),
                bucketId = 2L,
                bucketName = "Movies",
                dateAddedSec = (1900 - idx).toLong(),
            ).copy(
                uriString = "content://media/external/video/media/${10_000 + idx}",
                mimeType = "video/mp4",
                isVideo = true,
            )
        }

        val unlimited = mergeGalleryMedia(images, videos, limit = null)
        assertEquals(1700, unlimited.size)
        for (i in 1 until unlimited.size) {
            assertTrue(
                "Expected descending order at index $i",
                unlimited[i - 1].effectiveDateSec >= unlimited[i].effectiveDateSec,
            )
        }

        val bounded = mergeGalleryMedia(images, videos, limit = 1000)
        assertEquals(1000, bounded.size)
    }

    @Test
    fun timestampAndRelativePathHelpersNormalizeAndFallbackProperly() {
        assertEquals(0L, normalizeEpochSeconds(0L))
        assertEquals(0L, normalizeEpochSeconds(-10L))
        assertEquals(1_700_000_000L, normalizeEpochSeconds(1_700_000_000L))
        assertEquals(1_700_000_000L, normalizeEpochSeconds(1_700_000_000_500L))

        assertEquals(
            1_700_000_300L,
            resolveGalleryTimestampSec(
                dateModifiedSec = 1_700_000_300L,
                dateTakenMs = 1_700_000_200_000L,
                dateAddedSec = 1_700_000_100L,
            ),
        )
        assertEquals(
            1_700_000_200L,
            resolveGalleryTimestampSec(
                dateModifiedSec = 0L,
                dateTakenMs = 1_700_000_200_000L,
                dateAddedSec = 1_700_000_100L,
            ),
        )
        assertEquals(
            1_700_000_100L,
            resolveGalleryTimestampSec(
                dateModifiedSec = 0L,
                dateTakenMs = 0L,
                dateAddedSec = 1_700_000_100L,
            ),
        )
        assertEquals(
            0L,
            resolveGalleryTimestampSec(dateModifiedSec = 0L, dateTakenMs = 0L, dateAddedSec = 0L),
        )

        assertEquals("DCIM/Camera", normalizeGalleryRelativePath(" /DCIM/Camera/ "))
        assertEquals("", normalizeGalleryRelativePath("   "))
        assertEquals("Camera", resolveGalleryBucketName("Camera", "DCIM/Camera/"))
        assertEquals("Camera", resolveGalleryBucketName("  ", "DCIM/Camera/"))
        assertEquals("Screenshots", resolveGalleryBucketName(null, "Pictures/Screenshots/"))
        assertEquals("其他相册", resolveGalleryBucketName("", ""))
    }

    @Test
    fun buildAlbumsAndSnapshotUseEffectiveDateAndPreserveRelativePath() {
        val cameraOlder = sampleImage(
            id = 1L,
            bucketId = 10L,
            bucketName = "",
            dateAddedSec = 100L,
        ).copy(dateModifiedSec = 500L, relativePath = "DCIM/Camera")
        val cameraNewer = sampleImage(
            id = 2L,
            bucketId = 10L,
            bucketName = "Camera",
            dateAddedSec = 90L,
        ).copy(dateModifiedSec = 800L, relativePath = "DCIM/Camera")
        val screenshots = sampleImage(
            id = 3L,
            bucketId = 20L,
            bucketName = "Screenshots",
            dateAddedSec = 600L,
        ).copy(dateModifiedSec = 600L, relativePath = "Pictures/Screenshots")

        val snapshot = buildGallerySnapshot(
            listOf(cameraOlder, screenshots, cameraNewer),
            allAlbumName = "全部媒体",
        )
        assertEquals(3, snapshot.allMedia.size)
        assertEquals(3, snapshot.albums.size)
        assertEquals("全部媒体", snapshot.albums[0].name)
        assertEquals("", snapshot.albums[0].relativePath)
        assertEquals(cameraNewer.uriString, snapshot.albums[0].coverUriString)

        assertEquals(10L, snapshot.albums[1].bucketId)
        assertEquals("Camera", snapshot.albums[1].name)
        assertEquals("DCIM/Camera", snapshot.albums[1].relativePath)
        assertEquals(2, snapshot.albums[1].count)
        assertEquals(cameraNewer.uriString, snapshot.albums[1].coverUriString)

        assertEquals(20L, snapshot.albums[2].bucketId)
        assertEquals("Pictures/Screenshots", snapshot.albums[2].relativePath)
        assertEquals(listOf(cameraOlder, cameraNewer), snapshot.mediaByBucket[10L])
        assertEquals(listOf(screenshots), snapshot.mediaByBucket[20L])
        assertEquals(cameraNewer, snapshot.mediaByKey[cameraNewer.uriString])
    }

    @Test
    fun formatGalleryDateLabelFormatsRelativeAndAbsoluteDatesDeterministically() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = ZonedDateTime.of(2026, 12, 20, 15, 30, 0, 0, zone)
        val nowMs = now.toInstant().toEpochMilli()

        val todaySec = ZonedDateTime.of(2026, 12, 20, 8, 0, 0, 0, zone).toEpochSecond()
        val yesterdaySec = ZonedDateTime.of(2026, 12, 19, 23, 59, 0, 0, zone).toEpochSecond()
        val sameYearSec = ZonedDateTime.of(2026, 5, 3, 12, 0, 0, 0, zone).toEpochSecond()
        val prevYearSec = ZonedDateTime.of(2025, 11, 8, 9, 15, 0, 0, zone).toEpochSecond()

        assertEquals("今天", formatGalleryDateLabel(todaySec, nowMs = nowMs, zoneId = zone))
        assertEquals("昨天", formatGalleryDateLabel(yesterdaySec, nowMs = nowMs, zoneId = zone))
        assertEquals("5月3日", formatGalleryDateLabel(sameYearSec, nowMs = nowMs, zoneId = zone))
        assertEquals("2025年11月8日", formatGalleryDateLabel(prevYearSec, nowMs = nowMs, zoneId = zone))
        assertEquals("", formatGalleryDateLabel(0L, nowMs = nowMs, zoneId = zone))
        assertEquals("", formatGalleryDateLabel(-100L, nowMs = nowMs, zoneId = zone))
    }

    @Test
    fun resolveGalleryScrollIndicatorMediaIndexHandlesBoundsRowsAndFallback() {
        assertEquals(
            -1,
            resolveGalleryScrollIndicatorMediaIndex(
                visibleItems = emptyList(),
                thumbCenterYPx = 100f,
                cameraItemCount = 1,
                mediaCount = 0,
                scrollProgress = 0.5f,
            ),
        )
        assertEquals(
            0,
            resolveGalleryScrollIndicatorMediaIndex(
                visibleItems = listOf(GalleryVisibleGridItemBounds(gridIndex = 5, topPx = 0, heightPx = 200)),
                thumbCenterYPx = 50f,
                cameraItemCount = 1,
                mediaCount = 100,
                scrollProgress = 0f,
                canScrollBackward = false,
                canScrollForward = true,
            ),
        )
        assertEquals(
            99,
            resolveGalleryScrollIndicatorMediaIndex(
                visibleItems = listOf(GalleryVisibleGridItemBounds(gridIndex = 90, topPx = 0, heightPx = 200)),
                thumbCenterYPx = 500f,
                cameraItemCount = 1,
                mediaCount = 100,
                scrollProgress = 1f,
                canScrollBackward = true,
                canScrollForward = false,
            ),
        )

        // Camera tile at index 0 is ignored; tie on row selects smallest media index (first in row).
        val visible = listOf(
            GalleryVisibleGridItemBounds(gridIndex = 0, topPx = 0, heightPx = 200),
            GalleryVisibleGridItemBounds(gridIndex = 1, topPx = 0, heightPx = 200),
            GalleryVisibleGridItemBounds(gridIndex = 4, topPx = 204, heightPx = 200),
            GalleryVisibleGridItemBounds(gridIndex = 5, topPx = 204, heightPx = 200),
            GalleryVisibleGridItemBounds(gridIndex = 8, topPx = 408, heightPx = 200),
        )
        assertEquals(
            3,
            resolveGalleryScrollIndicatorMediaIndex(
                visibleItems = visible,
                thumbCenterYPx = 300f,
                cameraItemCount = 1,
                mediaCount = 100,
                scrollProgress = 0.25f,
            ),
        )

        // Fallback to scrollProgress when no visible media items match
        assertEquals(
            50,
            resolveGalleryScrollIndicatorMediaIndex(
                visibleItems = listOf(GalleryVisibleGridItemBounds(gridIndex = 0, topPx = 0, heightPx = 200)),
                thumbCenterYPx = 100f,
                cameraItemCount = 1,
                mediaCount = 101,
                scrollProgress = 0.5f,
            ),
        )
    }

    @Test
    fun computeGalleryFastScrollTargetHandles4And32ColumnGrids() {
        val top4 = computeGalleryFastScrollTarget(
            progress = 0f,
            totalGridItems = 2000,
            columns = 4,
            viewportHeightPx = 1000f,
            avgRowHeightPx = 200f,
        )
        assertEquals(0, top4.gridIndex)
        assertEquals(0, top4.scrollOffsetPx)

        val mid4 = computeGalleryFastScrollTarget(
            progress = 0.5f,
            totalGridItems = 2000,
            columns = 4,
            viewportHeightPx = 1000f,
            avgRowHeightPx = 200f,
        )
        // 500 total rows, 5 visible rows -> 495 scrollable rows -> exactRow = 247.5 -> row 247, offset 100
        assertEquals(247 * 4, mid4.gridIndex)
        assertEquals(100, mid4.scrollOffsetPx)

        val bottom4 = computeGalleryFastScrollTarget(
            progress = 1f,
            totalGridItems = 2000,
            columns = 4,
            viewportHeightPx = 1000f,
            avgRowHeightPx = 200f,
        )
        assertEquals(495 * 4, bottom4.gridIndex)
        assertEquals(0, bottom4.scrollOffsetPx)

        val mid32 = computeGalleryFastScrollTarget(
            progress = 0.5f,
            totalGridItems = 3200,
            columns = 32,
            viewportHeightPx = 600f,
            avgRowHeightPx = 40f,
        )
        // 100 total rows, 15 visible rows -> 85 scrollable rows -> exactRow = 42.5 -> row 42, offset 20
        assertEquals(42 * 32, mid32.gridIndex)
        assertEquals(20, mid32.scrollOffsetPx)

        val fallback = computeGalleryFastScrollTarget(
            progress = 1f,
            totalGridItems = 100,
            columns = 4,
            viewportHeightPx = 0f,
            avgRowHeightPx = 0f,
        )
        assertEquals(96, fallback.gridIndex)
        assertEquals(0, fallback.scrollOffsetPx)
    }
}
