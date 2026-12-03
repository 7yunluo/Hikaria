// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun mergeRenewMessageUpdatesMarkdownButtonsCodeReplyAndId() {
        val existing = Message(
            id = "old-id",
            roomId = -1001L,
            senderId = 10000L,
            username = "Bot",
            content = "initial",
            timestamp = "12:00:00",
            time = 1000L,
            isMarkdown = false,
        )
        val partial = JSONObject(
            """
            {
              "_id": "new-id",
              "content": "# Updated Title",
              "markdown": true,
              "code": "{\"app\":\"com.example\"}",
              "button_rows": [[{"label": "Open", "url": "https://example.com"}]],
              "replyMessage": {"_id": "reply-1", "senderId": 42, "username": "Alice", "content": "hi"}
            }
            """.trimIndent(),
        )
        val merged = BridgeJsonMapper.mergeRenewMessage(existing, partial, "http://127.0.0.1:6789", selfUin = 999L)
        assertEquals("new-id", merged.id)
        assertEquals("# Updated Title", merged.content)
        assertTrue(merged.isMarkdown)
        assertEquals("{\"app\":\"com.example\"}", merged.code)
        assertEquals(1, merged.buttonRows.size)
        assertEquals("Open", merged.buttonRows[0][0].label)
        assertNotNull(merged.replyTo)
        assertEquals("reply-1", merged.replyTo?.messageId)
        assertEquals(42L, merged.replyTo?.senderId)
    }

    @Test
    fun parseRoamingStampsAcceptsObjectsAndPlainUrlStrings() {
        val arr = JSONArray()
            .put(JSONObject().put("id", 0).put("url", "https://example.com/1.png"))
            .put("https://example.com/2.png")
            .put("   ")
        val stamps = BridgeJsonMapper.parseRoamingStamps(arr)
        assertEquals(2, stamps.size)
        assertEquals("https://example.com/1.png", stamps[0].url)
        assertEquals("https://example.com/2.png", stamps[1].url)
    }
}
