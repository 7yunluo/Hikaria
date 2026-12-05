// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardMessagePlanTest {

    private fun baseMsg(
        id: String = "msg-1",
        content: String = "",
        files: List<MessageFile> = emptyList(),
        code: String? = null,
        deleted: Boolean = false,
        system: Boolean = false,
    ): Message = Message(
        id = id,
        roomId = -1001L,
        senderId = 12345L,
        username = "Tester",
        content = content,
        timestamp = "12:00:00",
        time = 1_700_000_000_000L,
        files = files,
        code = code,
        deleted = deleted,
        system = system,
    )

    @Test
    fun planForwardMessageHandlesVideoDocumentAudioStickerAndCards() {
        val videoOnly = baseMsg(
            content = "[视频]",
            files = listOf(
                MessageFile(
                    type = "video/mp4",
                    url = "https://example.com/clip.mp4",
                    name = "clip.mp4",
                    width = 720,
                    height = 1280,
                    durationSec = 8,
                ),
            ),
        )
        val videoPlan = BridgeJsonMapper.planForwardMessage(videoOnly)
        assertTrue(videoPlan.hasAnyContent)
        assertEquals("", videoPlan.textContent)
        assertEquals(1, videoPlan.videos.size)
        assertTrue(videoPlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val videoWithText = baseMsg(
            content = "快看这个视频",
            files = listOf(MessageFile(type = "video/mp4", url = "https://example.com/clip.mp4")),
        )
        val videoTextPlan = BridgeJsonMapper.planForwardMessage(videoWithText)
        assertEquals("快看这个视频", videoTextPlan.textContent)
        assertEquals(1, videoTextPlan.videos.size)

        val docSameName = baseMsg(
            content = "report.pdf",
            files = listOf(MessageFile(type = "application/pdf", name = "report.pdf", fid = "fid-pdf-1")),
        )
        val docPlan = BridgeJsonMapper.planForwardMessage(docSameName)
        assertEquals("", docPlan.textContent)
        assertEquals(1, docPlan.documents.size)
        assertTrue(docPlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val syncVoice = baseMsg(
            files = listOf(MessageFile(type = "audio/silk", url = "records/v1.slk", fid = "fid-voice-1")),
        )
        val syncVoicePlan = BridgeJsonMapper.planForwardMessage(syncVoice)
        assertEquals(1, syncVoicePlan.audios.size)
        assertFalse(syncVoicePlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val asyncVoice = baseMsg(
            files = listOf(MessageFile(type = "audio/silk", url = "records/v1.slk", fid = null)),
        )
        val asyncVoicePlan = BridgeJsonMapper.planForwardMessage(asyncVoice)
        assertTrue(asyncVoicePlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val sticker = baseMsg(
            files = listOf(MessageFile(type = "image/gif", url = "https://example.com/s.gif", isFace = true)),
        )
        val stickerPlan = BridgeJsonMapper.planForwardMessage(sticker)
        assertTrue(stickerPlan.isSticker)
        assertFalse(stickerPlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val localImage = baseMsg(
            files = listOf(MessageFile(type = "image/png", url = "file:///tmp/pic.png")),
        )
        val localImagePlan = BridgeJsonMapper.planForwardMessage(localImage)
        assertFalse(localImagePlan.isSticker)
        assertTrue(localImagePlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val multiMsgJson = """{"app":"com.tencent.multimsg","meta":{"detail":{"resid":"res-1","uniseq":"seq-9"}}}"""
        val jsonCardPlan = BridgeJsonMapper.planForwardMessage(baseMsg(content = "[聊天记录]", code = multiMsgJson))
        assertEquals("json", jsonCardPlan.cardMessageType)
        assertNotNull(jsonCardPlan.cardCode)
        val parsedJsonCard = JSONObject(jsonCardPlan.cardCode!!)
        assertEquals("""{"tsum":1,"filename":"seq-9"}""", parsedJsonCard.getString("extra"))
        assertFalse(jsonCardPlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        val xmlCardPlan = BridgeJsonMapper.planForwardMessage(
            baseMsg(content = "[XML]", code = """<msg serviceID="1"><item><title>Hello</title></item></msg>"""),
        )
        assertEquals("xml", xmlCardPlan.cardMessageType)

        val fallbackForwardPlan = BridgeJsonMapper.planForwardMessage(baseMsg(content = "[Forward: res-only-1]"))
        assertNotNull(fallbackForwardPlan.forwardCardFallback)
        assertEquals("res-only-1", fallbackForwardPlan.forwardCardFallback?.resId)
        assertTrue(fallbackForwardPlan.requiresAsyncPreparation("http://127.0.0.1:6789"))

        assertFalse(BridgeJsonMapper.planForwardMessage(baseMsg(content = "x", deleted = true)).hasAnyContent)
        assertFalse(BridgeJsonMapper.planForwardMessage(baseMsg(content = "x", system = true)).hasAnyContent)
    }

    @Test
    fun stripAtMarkupShiftsImageOrdersAndBuildForwardCopyPayloadWorks() {
        val raw = "Hi <IcaAt qq=123>Alice</IcaAt> look here"
        val origIndex = raw.indexOf(" look")
        val plan = BridgeJsonMapper.planForwardMessage(
            baseMsg(
                content = raw,
                files = listOf(MessageFile(type = "image/png", url = "https://example.com/a.png", order = origIndex)),
            ),
        )
        assertEquals("Hi @Alice look here", plan.textContent)
        assertEquals(listOf("Hi @Alice".length), plan.imageOrders)

        val payload = BridgeJsonMapper.buildForwardCopyPayload(
            roomId = 8888L,
            content = "",
            mediaItems = listOf(
                BridgeJsonMapper.ForwardMediaItem(
                    type = "image/gif",
                    b64 = "data:image/gif;base64,R0lGOD==",
                    order = 0,
                ),
            ),
            sticker = true,
        )
        assertEquals(8888L, payload.getLong("roomId"))
        assertTrue(payload.getBoolean("sticker"))
        val mediaArr = payload.getJSONArray("media")
        assertEquals(1, mediaArr.length())
        assertEquals("data:image/gif;base64,R0lGOD==", mediaArr.getJSONObject(0).getString("b64"))

        val cardPayload = BridgeJsonMapper.buildForwardCopyPayload(
            roomId = -999L,
            content = "<msg/>",
            messageType = "xml",
        )
        assertEquals("xml", cardPayload.getString("messageType"))
        assertFalse(cardPayload.has("media"))
    }

    @Test
    fun buildFakeMessagesArraySupportsCardsMixedMediaLottieAndAttachments() {
        val cardMsg = baseMsg(
            id = "c1",
            content = "[聊天记录]",
            code = """{"app":"com.tencent.multimsg","meta":{"detail":{"resid":"r1","uniseq":"u1"}}}""",
        ).copy(time = 1000L)

        val lottieMsg = baseMsg(
            id = "l1",
            content = "[QLottie: 1,178,42]",
        ).copy(time = 2000L)

        val rawMixed = "<IcaAt qq=100>Bob</IcaAt> 图前 [Face: 14] 图后"
        val splitPos = rawMixed.indexOf("[Face:")
        val mixedMsg = baseMsg(
            id = "m1",
            content = rawMixed,
            files = listOf(
                MessageFile(type = "image/png", url = "file:///tmp/local.png", order = splitPos),
            ),
        ).copy(time = 3000L)

        val videoMsg = baseMsg(
            id = "v1",
            content = "[视频]",
            files = listOf(MessageFile(type = "video/mp4", url = "https://example.com/v.mp4", name = "demo.mp4")),
        ).copy(time = 4000L)

        val voiceMsg = baseMsg(
            id = "a1",
            content = "",
            files = listOf(MessageFile(type = "audio/silk", url = "https://example.com/a.slk", durationSec = 7)),
        ).copy(time = 5000L)

        val arr = BridgeJsonMapper.buildFakeMessagesArray(
            messages = listOf(voiceMsg, videoMsg, mixedMsg, lottieMsg, cardMsg),
            resolvedLocalImageDataUris = mapOf("file:///tmp/local.png" to "data:image/png;base64,AAAA"),
        )
        assertEquals(5, arr.length())

        val cardSeg = arr.getJSONObject(0).getJSONArray("message").getJSONObject(0)
        assertEquals("json", cardSeg.getString("type"))
        assertEquals("""{"tsum":1,"filename":"u1"}""", JSONObject(cardSeg.getJSONObject("data").getString("data")).getString("extra"))

        val lottieSeg = arr.getJSONObject(1).getJSONArray("message").getJSONObject(0)
        assertEquals("face", lottieSeg.getString("type"))
        assertEquals(178, lottieSeg.getJSONObject("data").getInt("id"))
        assertEquals("1", lottieSeg.getJSONObject("data").getString("qlottie"))

        val mixedSegs = arr.getJSONObject(2).getJSONArray("message")
        assertEquals("text", mixedSegs.getJSONObject(0).getString("type"))
        assertEquals("@Bob 图前 ", mixedSegs.getJSONObject(0).getJSONObject("data").getString("text"))
        assertEquals("image", mixedSegs.getJSONObject(1).getString("type"))
        assertEquals("base64://AAAA", mixedSegs.getJSONObject(1).getJSONObject("data").getString("file"))
        assertEquals("face", mixedSegs.getJSONObject(2).getString("type"))
        assertEquals(14, mixedSegs.getJSONObject(2).getJSONObject("data").getInt("id"))
        assertEquals("text", mixedSegs.getJSONObject(3).getString("type"))
        assertEquals(" 图后", mixedSegs.getJSONObject(3).getJSONObject("data").getString("text"))

        val videoSegs = arr.getJSONObject(3).getJSONArray("message")
        assertEquals(1, videoSegs.length())
        assertEquals("[视频] demo.mp4", videoSegs.getJSONObject(0).getJSONObject("data").getString("text"))

        val voiceSegs = arr.getJSONObject(4).getJSONArray("message")
        assertEquals(1, voiceSegs.length())
        assertEquals("[语音 7″]", voiceSegs.getJSONObject(0).getJSONObject("data").getString("text"))
    }

    @Test
    fun formatForwardDialogPreviewFormatsAllMediaTypes() {
        assertEquals(
            "[视频] clip.mp4",
            MessageFormatter.formatForwardDialogPreview(
                baseMsg(files = listOf(MessageFile(type = "video/mp4", name = "clip.mp4"))),
                "",
            ),
        )
        assertEquals(
            "[语音]",
            MessageFormatter.formatForwardDialogPreview(
                baseMsg(files = listOf(MessageFile(type = "audio/silk"))),
                "",
            ),
        )
        assertEquals(
            "[表情]",
            MessageFormatter.formatForwardDialogPreview(
                baseMsg(files = listOf(MessageFile(type = "image/gif", isFace = true))),
                "",
            ),
        )
        assertEquals(
            "[图片]",
            MessageFormatter.formatForwardDialogPreview(
                baseMsg(files = listOf(MessageFile(type = "image/png"))),
                "",
            ),
        )
        assertEquals(
            "[文件] spec.pdf",
            MessageFormatter.formatForwardDialogPreview(
                baseMsg(files = listOf(MessageFile(type = "application/pdf", name = "spec.pdf"))),
                "",
            ),
        )
        assertEquals(
            "正文预览",
            MessageFormatter.formatForwardDialogPreview(baseMsg(), "  正文预览  "),
        )
        assertNull(MessageFormatter.parseForwardCard("plain", null))
    }
}
