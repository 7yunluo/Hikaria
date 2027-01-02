// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ImageVisualKind
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import im.yunluo7.hikaria.protocol.RoomPreviewReconciler
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun parseAndMergeRenewMessageHandleRevealState() {
        val parsed = BridgeJsonMapper.parseMessage(
            JSONObject()
                .put("_id", "m-reveal")
                .put("roomId", -1001L)
                .put("senderId", 42L)
                .put("username", "Alice")
                .put("content", "撤回前文本")
                .put("deleted", true)
                .put("reveal", true),
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertTrue(parsed.deleted)
        assertTrue(parsed.reveal)

        val active = parsed.copy(deleted = false, reveal = true)
        val newlyRecalled = BridgeJsonMapper.mergeRenewMessage(
            active,
            JSONObject().put("deleted", true),
            "http://127.0.0.1:6789",
        )
        assertTrue(newlyRecalled.deleted)
        assertFalse(newlyRecalled.reveal)

        val explicitlyRevealed = BridgeJsonMapper.mergeRenewMessage(
            newlyRecalled,
            JSONObject().put("reveal", true),
            "http://127.0.0.1:6789",
        )
        assertTrue(explicitlyRevealed.reveal)

        val keptRevealed = BridgeJsonMapper.mergeRenewMessage(
            explicitlyRevealed,
            JSONObject().put("deleted", true),
            "http://127.0.0.1:6789",
        )
        assertTrue(keptRevealed.reveal)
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

    @Test
    fun buildPayloadsAttachCustomImageSummaryOnlyToImagesAndSanitize() {
        val rawSummary = "[自定义外显]\r\n${"x".repeat(80)}"
        val expectedSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(rawSummary).trim()
        assertEquals(BridgeJsonMapper.MAX_CUSTOM_MESSAGE_SUMMARY_LENGTH, expectedSummary.length)

        val imgPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:image/png;base64,AA==" to "image/png"),
            sticker = true,
            imageSummary = rawSummary,
        )
        assertEquals(expectedSummary, imgPayload.getString("imageSummary"))
        assertEquals(expectedSummary, imgPayload.getJSONArray("media").getJSONObject(0).getString("summary"))

        val audioPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:audio/wav;base64,AA==" to "audio/wav"),
            imageSummary = "[外显]",
        )
        assertFalse(audioPayload.has("imageSummary"))
        assertFalse(audioPayload.getJSONArray("media").getJSONObject(0).has("summary"))

        val blankPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaUrls = listOf("https://example.com/1.png" to "image/png"),
            imageSummary = "   \n  ",
        )
        assertFalse(blankPayload.has("imageSummary"))
        assertFalse(blankPayload.getJSONArray("media").getJSONObject(0).has("summary"))

        val fwdImage = BridgeJsonMapper.buildForwardCopyPayload(
            roomId = -200L,
            content = "",
            mediaItems = listOf(BridgeJsonMapper.ForwardMediaItem(type = "image/jpeg", url = "https://example.com/a.jpg")),
            imageSummary = " [转发外显] ",
        )
        assertEquals("[转发外显]", fwdImage.getString("imageSummary"))
        assertEquals("[转发外显]", fwdImage.getJSONArray("media").getJSONObject(0).getString("summary"))

        val fwdCard = BridgeJsonMapper.buildForwardCopyPayload(
            roomId = -200L,
            content = "{\"app\":\"com.example\"}",
            messageType = "json",
            imageSummary = "[转发外显]",
        )
        assertFalse(fwdCard.has("imageSummary"))

        val plusOneImg = Message(
            id = "m1",
            roomId = -300L,
            senderId = 10L,
            username = "Alice",
            content = "",
            timestamp = "12:00",
            time = 1000L,
            files = listOf(MessageFile(type = "image/png", url = "https://example.com/s.png", isFace = true)),
        )
        val plusOnePayload = BridgeJsonMapper.buildPlusOnePayload(-300L, plusOneImg, imageSummary = "[复读外显]")
        assertEquals("[复读外显]", plusOnePayload.getString("imageSummary"))
        assertEquals("[复读外显]", plusOnePayload.getJSONArray("media").getJSONObject(0).getString("summary"))
    }

    @Test
    fun parseMessageFileAndPreviewFormattersPreserveCustomSummary() {
        val rawMsg = JSONObject(
            """
            {
              "_id": "m-sum-1",
              "senderId": 12345,
              "username": "Alice",
              "content": "",
              "timestamp": "23:00:00",
              "time": 1796569200000,
              "files": [
                {"type": "image/jpeg", "url": "https://example.com/cat.jpg", "summary": "我是小猫", "isFace": false}
              ]
            }
            """.trimIndent(),
        )
        val msg = BridgeJsonMapper.parseMessage(
            obj = rawMsg,
            fallbackRoomId = -100L,
            selfUin = 1L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("我是小猫", msg.files[0].summary)
        assertEquals("我是小猫", RoomPreviewReconciler.formatMessagePreview(msg))
        assertEquals("我是小猫", MessageFormatter.formatForwardDialogPreview(msg, ""))

        val replyCustom = ReplyPreviewFormatter.resolve(ReplyPreview.fromMessage(msg))
        assertEquals("我是小猫", replyCustom.text)

        val defaultTagReply = ReplyPreviewFormatter.resolve(
            ReplyPreview(
                messageId = "m-sum-2",
                username = "Bob",
                content = "",
                files = listOf(MessageFile(type = "image/jpeg", url = "https://example.com/a.jpg", summary = "[图片]")),
            ),
        )
        assertEquals("图片", defaultTagReply.text)
    }

    @Test
    fun parseMessageDistinguishesQqPhotoAndAnimatedStickerFields() {
        val stickerVariants = listOf(
            """{"type":"image/jpeg","url":"https://example.com/1.jpg","picSubType":1}""",
            """{"type":"image/jpeg","url":"https://example.com/2.jpg","subType":1}""",
            """{"type":"image/jpeg","url":"https://example.com/3.jpg","sub_type":"1"}""",
            """{"type":"image/jpeg","url":"https://example.com/4.jpg","asFace":true}""",
            """{"type":"image/png","url":"https://example.com/5.png","summary":"[动画表情]","isFace":false}""",
            """{"type":"image/jpeg","url":"https://example.com/6.jpg","emoji_id":"987654"}""",
            """{"type":"image/png","url":"https://example.com/7.png","pic_sub_type":13}""",
        )
        stickerVariants.forEachIndexed { idx, fileJson ->
            val raw = JSONObject(
                """
                {
                  "_id": "m-sticker-$idx",
                  "senderId": 10001,
                  "username": "Peer",
                  "content": "",
                  "timestamp": "10:00:00",
                  "time": 1796569200000,
                  "files": [$fileJson]
                }
                """.trimIndent(),
            )
            val parsed = BridgeJsonMapper.parseMessage(raw, -100L, 1L, "http://127.0.0.1:6789")
            val file = parsed.files.single()
            assertTrue("Expected variant #$idx to parse as sticker: $fileJson", file.isFace)
            assertTrue("Expected variant #$idx to classify as declared sticker", MessageVisualClassifier.isDeclaredSticker(file))
            assertEquals(ImageVisualKind.STICKER, MessageVisualClassifier.classifyMessageFile(file, 400, 400, isAnimated = false))
        }

        // Message-level sticker flag or [动画表情] placeholder content propagates to single image file.
        val msgLevelSticker = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-msg-sticker",
                  "senderId": 1,
                  "username": "我",
                  "content": "[动画表情]",
                  "timestamp": "10:01:00",
                  "time": 1796569260000,
                  "files": [{"type":"image/png","url":"https://example.com/self.png"}]
                }
                """.trimIndent(),
            ),
            -100L,
            1L,
            "http://127.0.0.1:6789",
        )
        assertTrue(msgLevelSticker.files.single().isFace)
        assertEquals(MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER, msgLevelSticker.files.single().picSubType)

        // Explicit QQ normal photo (picSubType=0 or summary="[图片]") stays PHOTO even if small WebP or GIF.
        val explicitQqPhoto = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-qq-photo",
                  "senderId": 10002,
                  "username": "Peer",
                  "content": "",
                  "timestamp": "10:02:00",
                  "time": 1796569320000,
                  "files": [{"type":"image/webp","url":"https://example.com/p.webp","width":320,"height":320,"picSubType":0,"summary":"[图片]"}]
                }
                """.trimIndent(),
            ),
            -100L,
            1L,
            "http://127.0.0.1:6789",
        )
        val photoFile = explicitQqPhoto.files.single()
        assertFalse(photoFile.isFace)
        assertEquals(MessageVisualClassifier.QQ_PIC_SUB_TYPE_NORMAL, photoFile.picSubType)
        assertTrue(MessageVisualClassifier.isExplicitQqPhoto(photoFile))
        assertFalse(MessageVisualClassifier.isDeclaredSticker(photoFile))
        assertEquals(ImageVisualKind.PHOTO, MessageVisualClassifier.classifyMessageFile(photoFile, 320, 320, isAnimated = true))

        // Outgoing sticker payloads include per-media QQ sticker flags; normal photo payloads omit them.
        val outSticker = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:image/png;base64,AA==" to "image/png"),
            sticker = true,
        )
        val outStickerMedia = outSticker.getJSONArray("media").getJSONObject(0)
        assertTrue(outSticker.getBoolean("sticker"))
        assertTrue(outStickerMedia.getBoolean("asface"))
        assertTrue(outStickerMedia.getBoolean("isFace"))
        assertEquals(1, outStickerMedia.getInt("sub_type"))
        assertEquals(1, outStickerMedia.getInt("picSubType"))

        val outPhoto = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:image/jpeg;base64,AA==" to "image/jpeg"),
            sticker = false,
        )
        val outPhotoMedia = outPhoto.getJSONArray("media").getJSONObject(0)
        assertFalse(outPhoto.has("sticker"))
        assertFalse(outPhotoMedia.has("asface"))
        assertFalse(outPhotoMedia.has("isFace"))
        assertFalse(outPhotoMedia.has("original"))

        val outOriginalPhoto = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:image/jpeg;base64,AA==" to "image/jpeg"),
            sticker = false,
            originalImage = true,
        )
        assertTrue(outOriginalPhoto.getJSONArray("media").getJSONObject(0).getBoolean("original"))

        val outStickerWithOriginal = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:image/png;base64,AA==" to "image/png"),
            sticker = true,
            originalImage = true,
        )
        assertFalse(outStickerWithOriginal.getJSONArray("media").getJSONObject(0).has("original"))

        val outAudioWithOriginal = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -100L,
            content = "",
            mediaBase64 = listOf("data:audio/wav;base64,AA==" to "audio/wav"),
            originalImage = true,
        )
        assertFalse(outAudioWithOriginal.getJSONArray("media").getJSONObject(0).has("original"))
    }

    @Test
    fun buildPlusOnePayloadExtractsMentionsAndShiftsImageOrder() {
        val rawText = "<IcaAt qq=123>@Alice</IcaAt> 看这张图"
        val rawImageOrder = rawText.length
        val mentionMsg = Message(
            id = "m-at-1",
            roomId = -300L,
            senderId = 10L,
            username = "Bob",
            content = rawText,
            timestamp = "12:00",
            time = 1000L,
            files = listOf(
                MessageFile(
                    type = "image/jpeg",
                    url = "https://example.com/pic.jpg",
                    order = rawImageOrder,
                ),
            ),
        )
        val payload = BridgeJsonMapper.buildPlusOnePayload(-300L, mentionMsg)
        assertEquals("@Alice 看这张图", payload.getString("content"))
        val atArr = payload.getJSONArray("at")
        assertEquals(1, atArr.length())
        assertEquals(123L, atArr.getJSONObject(0).getLong("id"))
        assertEquals("@Alice", atArr.getJSONObject(0).getString("text"))
        assertEquals("@Alice 看这张图".length, payload.getJSONArray("media").getJSONObject(0).getInt("order"))

        val legacyAllMsg = Message(
            id = "m-at-2",
            roomId = -300L,
            senderId = 10L,
            username = "Bob",
            content = "<IcalinguaAt qq=all>%E5%85%A8%E4%BD%93%E6%88%90%E5%91%98</IcalinguaAt> 收到",
            timestamp = "12:01",
            time = 1001L,
        )
        val legacyPayload = BridgeJsonMapper.buildPlusOnePayload(-300L, legacyAllMsg)
        assertEquals("@全体成员 收到", legacyPayload.getString("content"))
        val legacyAtArr = legacyPayload.getJSONArray("at")
        assertEquals(1, legacyAtArr.length())
        assertEquals("all", legacyAtArr.getJSONObject(0).getString("id"))
        assertEquals("@全体成员", legacyAtArr.getJSONObject(0).getString("text"))
    }

    @Test
    fun buildLoginPayloadIncludesForceRefreshQrOnlyWhenRequested() {
        val form = BridgeLoginForm(username = "12345678", password = "", protocol = 64)
        val pollPayload = BridgeJsonMapper.buildLoginPayload(form)
        assertFalse(pollPayload.has("forceRefreshQr"))
        assertEquals("", pollPayload.getString("password"))

        val explicitFalse = BridgeJsonMapper.buildLoginPayload(form, forceRefreshQr = false)
        assertFalse(explicitFalse.has("forceRefreshQr"))

        val refreshPayload = BridgeJsonMapper.buildLoginPayload(form, forceRefreshQr = true)
        assertTrue(refreshPayload.getBoolean("forceRefreshQr"))
    }

    @Test
    fun parsesAndBuildsHikariaMiraiPrivateProtocolPayloads() {
        val incomingObj = JSONObject(
            """
            {
              "_id": "m-hikaria-1",
              "senderId": 10001,
              "username": "Alice",
              "content": "标题\n加粗文字",
              "timestamp": "12:00:00",
              "time": 1700000000000,
              "mirai": {
                "hikaria": {
                  "v": 1,
                  "markdown": "# 标题\n**加粗文字**"
                }
              }
            }
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseMessage(
            obj = incomingObj,
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("标题\n加粗文字", parsed.content)
        assertFalse(parsed.isMarkdown)
        assertEquals("# 标题\n**加粗文字**", parsed.hikariaMarkdown)

        // Alias `hikari` is also accepted on receive
        val aliasObj = JSONObject(
            """
            {
              "_id": "m-hikaria-2",
              "senderId": 10001,
              "username": "Alice",
              "content": "hello",
              "timestamp": "12:01:00",
              "time": 1700000001000,
              "mirai": {
                "hikari": {
                  "v": 1,
                  "markdown": "`hello`"
                }
              }
            }
            """.trimIndent(),
        )
        val parsedAlias = BridgeJsonMapper.parseMessage(
            obj = aliasObj,
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("`hello`", parsedAlias.hikariaMarkdown)

        // Unknown mirai payloads are ignored safely without touching content
        val unknownMirai = JSONObject(
            """
            {
              "_id": "m-unknown-mirai",
              "senderId": 10001,
              "username": "Alice",
              "content": "纯文本",
              "timestamp": "12:02:00",
              "time": 1700000002000,
              "mirai": {
                "other": {"foo": "bar"}
              }
            }
            """.trimIndent(),
        )
        val parsedUnknown = BridgeJsonMapper.parseMessage(
            obj = unknownMirai,
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("纯文本", parsedUnknown.content)
        assertEquals(null, parsedUnknown.hikariaMarkdown)

        // Outgoing sendMessage payload embeds `hikaria` object when provided
        val sendPayload = BridgeJsonMapper.buildSendMessagePayload(
            roomId = -1001L,
            content = "标题\n加粗文字",
            hikariaMarkdown = "# 标题\n**加粗文字**",
        )
        assertEquals("标题\n加粗文字", sendPayload.getString("content"))
        val hikariaObj = sendPayload.getJSONObject("hikaria")
        assertEquals(1, hikariaObj.getInt("v"))
        assertEquals("# 标题\n**加粗文字**", hikariaObj.getString("markdown"))

        // +1 repeat preserves hikaria payload when bridge supports private protocol and falls back to raw markdown otherwise
        val plusOneSupported = BridgeJsonMapper.buildPlusOnePayload(
            roomId = -1001L,
            message = parsed,
            supportsHikariaPrivateProtocol = true,
        )
        assertEquals("标题\n加粗文字", plusOneSupported.getString("content"))
        assertEquals("# 标题\n**加粗文字**", plusOneSupported.getJSONObject("hikaria").getString("markdown"))

        val plusOneLegacy = BridgeJsonMapper.buildPlusOnePayload(
            roomId = -1001L,
            message = parsed,
            supportsHikariaPrivateProtocol = false,
        )
        assertEquals("# 标题\n**加粗文字**", plusOneLegacy.getString("content"))
        assertFalse(plusOneLegacy.has("hikaria"))
    }

    @Test
    fun parseMessageResolvesForwardAvatarSourcesAndMasksPlaceholderSender() {
        val maskedId = im.yunluo7.hikaria.model.QQ_FORWARD_MASKED_SENDER_ID
        assertEquals("", im.yunluo7.hikaria.model.buildQqAvatarUrl(maskedId))

        // head_img 优先于 mirai.eqq.avatarUrl，并把 http://q.qlogo.cn 升级为 https://
        val fromHeadImg = BridgeJsonMapper.parseMessage(
            obj = JSONObject(
                """
                {
                  "_id": "fwd-1",
                  "senderId": $maskedId,
                  "username": "甲",
                  "content": "hi",
                  "timestamp": "12:00:00",
                  "time": 1700000000000,
                  "head_img": "http://q.qlogo.cn/headimg_dl?dst_uin=12345&amp;spec=640",
                  "mirai": {"eqq": {"avatarUrl": "https://example.com/fallback.png"}}
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 0L,
            selfUin = maskedId,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertFalse(fromHeadImg.isSelf)
        assertFalse(fromHeadImg.hasRealSenderId)
        assertEquals(
            "https://q.qlogo.cn/headimg_dl?dst_uin=12345&spec=640",
            fromHeadImg.senderAvatarUrl,
        )
        assertEquals(
            "https://q.qlogo.cn/headimg_dl?dst_uin=12345&spec=640",
            fromHeadImg.resolveSenderAvatarUrl(),
        )

        // mirai.eqq.avatarUrl 兜底
        val fromMirai = BridgeJsonMapper.parseMessage(
            obj = JSONObject(
                """
                {
                  "_id": "fwd-2",
                  "senderId": 0,
                  "username": "乙",
                  "content": "hi",
                  "timestamp": "12:00:01",
                  "time": 1700000001000,
                  "mirai": {"eqq": {"avatarUrl": "https://thirdqq.qlogo.cn/ek_qqapp/b/100"}}
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 0L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("https://thirdqq.qlogo.cn/ek_qqapp/b/100", fromMirai.senderAvatarUrl)

        // avatar_url 兜底
        val fromAvatarUrl = BridgeJsonMapper.parseMessage(
            obj = JSONObject(
                """
                {
                  "_id": "fwd-3",
                  "senderId": 0,
                  "username": "丙",
                  "content": "hi",
                  "timestamp": "12:00:02",
                  "time": 1700000002000,
                  "avatar_url": "//q1.qlogo.cn/g?b=qq&nk=10001&s=140"
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 0L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals("https://q1.qlogo.cn/g?b=qq&nk=10001&s=140", fromAvatarUrl.senderAvatarUrl)

        // 兼容旧版 Milky 将头像 URL 写入 senderId 字段
        val fromLegacyMilky = BridgeJsonMapper.parseMessage(
            obj = JSONObject(
                """
                {
                  "_id": "fwd-4",
                  "senderId": "https://thirdqq.qlogo.cn/ek_qqapp/legacy/100",
                  "username": "丁",
                  "content": "hi",
                  "timestamp": "12:00:03",
                  "time": 1700000003000
                }
                """.trimIndent(),
            ),
            fallbackRoomId = 0L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        assertEquals(0L, fromLegacyMilky.senderId)
        assertEquals("https://thirdqq.qlogo.cn/ek_qqapp/legacy/100", fromLegacyMilky.senderAvatarUrl)
    }

    @Test
    fun parseMessageParsesClientMsgIdWithSnakeCaseFallbackAndBlankNormalization() {
        val basePayload = """
            {
              "_id": "srv-cmsg-1",
              "senderId": 10001,
              "username": "我",
              "content": "hello",
              "timestamp": "12:00:00",
              "time": 1700000000000
            }
        """.trimIndent()

        // 1. camelCase clientMsgId (trimmed) takes priority
        val camelObj = JSONObject(basePayload)
            .put("clientMsgId", "  pending-sess-1001  ")
            .put("client_msg_id", "pending-snake-ignored")
        val camelMsg = BridgeJsonMapper.parseMessage(camelObj, -1001L, 10001L, "http://127.0.0.1:6789")
        assertEquals("pending-sess-1001", camelMsg.clientMsgId)

        // 2. snake_case fallback when camelCase is missing, blank, or JSONObject.NULL
        val snakeOnly = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload).put("client_msg_id", "  pending-snake-2002 "),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertEquals("pending-snake-2002", snakeOnly.clientMsgId)

        val blankCamelFallback = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload).put("clientMsgId", "   ").put("client_msg_id", "pending-snake-3003"),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertEquals("pending-snake-3003", blankCamelFallback.clientMsgId)

        val nullCamelFallback = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload).put("clientMsgId", JSONObject.NULL).put("client_msg_id", "pending-snake-4004"),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertEquals("pending-snake-4004", nullCamelFallback.clientMsgId)

        // 3. Missing, blank, JSONObject.NULL, or literal "null" normalizes to null
        val missingMsg = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertNull(missingMsg.clientMsgId)

        val blankBothMsg = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload).put("clientMsgId", "   ").put("client_msg_id", ""),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertNull(blankBothMsg.clientMsgId)

        val nullBothMsg = BridgeJsonMapper.parseMessage(
            JSONObject(basePayload).put("clientMsgId", JSONObject.NULL).put("client_msg_id", "null"),
            -1001L,
            10001L,
            "http://127.0.0.1:6789",
        )
        assertNull(nullBothMsg.clientMsgId)
    }
}
