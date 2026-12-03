// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeJsonMapperPayloadTest {

    @Test
    fun buildSendMessagePayloadEncodesVideoMetadataAndOmitsAsVideoForFiles() {
        val videoPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -12345L,
            content = "",
            uploadedFile = Triple("abc123hash", "video/mp4", 3_742_890L),
            uploadedFileName = "Screenrecorder.mp4",
            asVideo = true,
            videoWidth = 720,
            videoHeight = 1280,
            videoDurationSec = 10,
        )
        val videoFileObj = videoPayload.getJSONObject("file")
        assertEquals("abc123hash", videoFileObj.getString("path"))
        assertEquals("video/mp4", videoFileObj.getString("type"))
        assertEquals(3_742_890L, videoFileObj.getLong("size"))
        assertEquals("Screenrecorder.mp4", videoFileObj.getString("name"))
        assertTrue(videoFileObj.getBoolean("asVideo"))
        assertEquals(720, videoFileObj.getInt("width"))
        assertEquals(1280, videoFileObj.getInt("height"))
        assertEquals(10, videoFileObj.getInt("duration"))

        val plainFilePayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = 731766106L,
            content = "",
            uploadedFile = Triple("def456hash", "video/mp4", 5_000_000L),
            uploadedFileName = "original.mp4",
            asVideo = false,
        )
        val plainFileObj = plainFilePayload.getJSONObject("file")
        assertEquals("original.mp4", plainFileObj.getString("name"))
        assertFalse(plainFileObj.has("asVideo"))
        assertFalse(plainFileObj.has("width"))
        assertFalse(plainFileObj.has("height"))
        assertFalse(plainFileObj.has("duration"))
    }
}
