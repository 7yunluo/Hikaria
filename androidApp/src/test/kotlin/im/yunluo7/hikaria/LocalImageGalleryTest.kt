// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.media.LocalGalleryImage
import im.yunluo7.hikaria.ui.media.PickerSheetDetent
import im.yunluo7.hikaria.ui.media.buildAlbumsFromImages
import im.yunluo7.hikaria.ui.media.computePinchedColumnCount
import im.yunluo7.hikaria.ui.media.filterImagesByAlbum
import im.yunluo7.hikaria.ui.media.formatVideoDuration
import im.yunluo7.hikaria.ui.media.resolveSheetSnapTarget
import im.yunluo7.hikaria.ui.media.toggleImageSelection
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
