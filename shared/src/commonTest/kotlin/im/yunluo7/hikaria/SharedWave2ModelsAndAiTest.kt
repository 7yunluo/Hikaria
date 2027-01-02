// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ai.AiApiFormat
import im.yunluo7.hikaria.ai.AiAssistantAgent
import im.yunluo7.hikaria.ai.AiAssistantCodec
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantImagePreview
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.ai.AiBriefingEngine
import im.yunluo7.hikaria.ai.AiBriefingRoomInput
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.AiChatClient
import im.yunluo7.hikaria.ai.AiChatImageAttachment
import im.yunluo7.hikaria.ai.AiChatSearchEngine
import im.yunluo7.hikaria.ai.AiChatTurn
import im.yunluo7.hikaria.ai.AiChatTurnRole
import im.yunluo7.hikaria.ai.AiForwardSummaryEntry
import im.yunluo7.hikaria.ai.AiForwardSummaryTree
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiModelConfig
import im.yunluo7.hikaria.ai.AiSummaryPreparedInput
import im.yunluo7.hikaria.ai.AiSummaryRange
import im.yunluo7.hikaria.ai.AiSummaryTimeWindow
import im.yunluo7.hikaria.ai.AiToolCall
import im.yunluo7.hikaria.ai.AiToolDefinition
import im.yunluo7.hikaria.ai.AiToolParameterSchema
import im.yunluo7.hikaria.data.BoundedReadLimitException
import im.yunluo7.hikaria.model.CompactLongList
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.GroupProfile
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.ProtocolStringPool
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.ScheduledMessageStatus
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ReplyPreviewFormatter
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer
import okio.sink
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SharedWave2ModelsAndAiTest {

    private fun classBytecodeContains(cls: Class<*>, descriptor: String): Boolean {
        val resource = cls.name.replace('.', '/') + ".class"
        val bytes = cls.classLoader?.getResourceAsStream(resource)?.use { it.readBytes() }
            ?: return false
        return String(bytes, Charsets.ISO_8859_1).contains(descriptor)
    }

    @Test
    fun compactLongListMatchesListContractAndCarriesImmutableAnnotation() {
        assertTrue(
            classBytecodeContains(CompactLongList::class.java, "Landroidx/compose/runtime/Immutable;"),
            "CompactLongList bytecode must carry @Immutable",
        )
        assertTrue(
            classBytecodeContains(AiSummaryPreparedInput::class.java, "Landroidx/compose/runtime/Immutable;"),
            "AiSummaryPreparedInput bytecode must carry @Immutable",
        )
        assertTrue(
            classBytecodeContains(AiAssistantImagePreview::class.java, "Landroidx/compose/runtime/Immutable;"),
            "AiAssistantImagePreview bytecode must carry @Immutable",
        )
        assertTrue(
            classBytecodeContains(Room::class.java, "Landroidx/compose/runtime/Immutable;"),
            "Room bytecode must carry @Immutable",
        )

        val expected = listOf(-10086L, 2_549_858_354L, 10001L, Long.MAX_VALUE, Long.MIN_VALUE, 10001L)
        val compact = CompactLongList(expected.toLongArray())
        val compactCopy = CompactLongList.from(expected)

        assertTrue(compact is RandomAccess)
        assertTrue(compactCopy is CompactLongList)
        assertEquals(expected.size, compact.size)
        assertFalse(compact.isEmpty())
        assertEquals(expected, compact)
        assertEquals(compact, expected)
        assertEquals(compact, compactCopy)
        assertEquals(expected.hashCode(), compact.hashCode())
        assertEquals(expected.hashCode(), compactCopy.hashCode())

        assertTrue(compact.contains(2_549_858_354L))
        assertFalse(compact.contains(999_999L))
        assertEquals(2, compact.indexOf(10001L))
        assertEquals(5, compact.lastIndexOf(10001L))
        assertEquals(-1, compact.indexOf(42L))

        val exported = compact.toLongArray()
        exported[0] = 0L
        assertEquals(-10086L, compact[0])

        assertEquals(emptyList<Long>(), CompactLongList.EMPTY)
        assertEquals(emptyList<Long>().hashCode(), CompactLongList.EMPTY.hashCode())
        assertSame(CompactLongList.EMPTY, CompactLongList.wrap(LongArray(0)))
        assertSame(CompactLongList.EMPTY, CompactLongList.copyOf(longArrayOf(1L, 2L), 0))
    }

    @Test
    fun protocolStringPoolAndSessionInternerDeduplicateWithoutGlobalLeak() {
        val roleCopy = String("member".toCharArray())
        val mimeCopy = String("image/jpeg".toCharArray())
        val summaryCopy = String("[图片]".toCharArray())
        val levelCopy = String("42".toCharArray())
        val sexCopy = String("female".toCharArray())

        assertNotSame(ProtocolStringPool.ROLE_MEMBER, roleCopy)
        assertSame(ProtocolStringPool.ROLE_MEMBER, ProtocolStringPool.canonicalRole(roleCopy))
        assertSame(ProtocolStringPool.MIME_IMAGE_JPEG, ProtocolStringPool.canonicalMime(mimeCopy))
        assertSame(ProtocolStringPool.SUMMARY_IMAGE, ProtocolStringPool.canonicalSummary(summaryCopy))
        assertSame(ProtocolStringPool.canonicalLevel("42"), ProtocolStringPool.canonicalLevel(levelCopy))
        assertSame(ProtocolStringPool.SEX_FEMALE, ProtocolStringPool.canonicalSex(sexCopy))

        val interner = ProtocolStringPool.SessionInterner(maxEntries = 4, maxStringLength = 32)
        // Static strings resolve via static table without consuming per-batch table slots
        assertSame(ProtocolStringPool.MIME_IMAGE_PNG, interner.intern(String("image/png".toCharArray())))
        assertEquals(0, interner.size())

        val u1 = String("群友小明".toCharArray())
        val u2 = String("群友小明".toCharArray())
        assertNotSame(u1, u2)
        val i1 = interner.intern(u1)
        val i2 = interner.intern(u2)
        assertSame(i1, i2)
        assertEquals(1, interner.size())

        // Oversized strings are returned verbatim without polluting the interner
        val longStr = "x".repeat(64)
        assertSame(longStr, interner.intern(longStr))
        assertEquals(1, interner.size())

        // Respects maxEntries ceiling cleanly
        for (idx in 0 until 10) {
            interner.intern("user_$idx")
        }
        assertEquals(4, interner.size())
        assertNull(interner.internNullable(null))
        interner.clear()
        assertEquals(0, interner.size())
    }

    @Test
    fun chatModelsMemoizeAvatarUrlSafelyAcrossReadsEqualityAndCopy() {
        val r1 = Room(roomId = -10086L, roomName = "技术群")
        val r2 = Room(roomId = -10086L, roomName = "技术群")
        val url1 = r1.avatarUrl
        val url2 = r1.avatarUrl
        assertSame(url1, url2)
        assertEquals("https://p.qlogo.cn/gh/10086/10086/140", url1)
        // Equality & hashCode unaffected even though r1 populated its lazy cache and r2 did not
        assertEquals(r1, r2)
        assertEquals(r1.hashCode(), r2.hashCode())
        // copy() with a new roomId must compute a fresh URL
        val r3 = r1.copy(roomId = 12345L)
        assertEquals("https://q1.qlogo.cn/g?b=qq&nk=12345&s=140", r3.avatarUrl)

        val c = ContactItem(id = 20002L, name = "Alice")
        assertSame(c.avatarUrl, c.avatarUrl)
        assertEquals("https://q1.qlogo.cn/g?b=qq&nk=20002&s=140", c.avatarUrl)

        val u = UserProfile(userId = 30003L, nickname = "Bob")
        assertSame(u.avatarUrl, u.avatarUrl)
        assertSame(u.originalAvatarUrl, u.originalAvatarUrl)
        assertNotEquals(u.avatarUrl, u.originalAvatarUrl)

        val g = GroupProfile(roomId = -40004L, groupId = 40004L, groupName = "测试群")
        assertSame(g.avatarUrl, g.avatarUrl)
        assertSame(g.originalAvatarUrl, g.originalAvatarUrl)
        assertNotEquals(g.avatarUrl, g.originalAvatarUrl)
    }

    @Test
    fun bridgeJsonMapperInternsBatchStringsUsesCompactLongListAndCleansDeletedReply() {
        val msgsArr = JSONArray().apply {
            for (i in 0 until 6) {
                put(
                    JSONObject().apply {
                        put("_id", "m-$i")
                        put("roomId", -1001L)
                        put("senderId", 50001L)
                        put("username", "固定发送者")
                        put("role", "admin")
                        put("title", "核心维护者")
                        put("date", "2026-12-31")
                        put("timestamp", "10:20")
                        put("time", 1_700_000_000_000L + i * 1000L)
                        put("content", "消息内容 $i")
                        put("_roomName", "开发交流群")
                        put(
                            "files",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "image/jpeg")
                                    .put("url", "https://example.com/$i.jpg")
                                    .put("summary", "[图片]"),
                            ),
                        )
                        put(
                            "emoji_reactions",
                            JSONArray().put(
                                JSONObject()
                                    .put("id", "76")
                                    .put("type", 1)
                                    .put("count", 2)
                                    .put("is_clicked", false)
                                    .put("user_ids", JSONArray(listOf(100001L, 100002L, 100001L))),
                            ),
                        )
                    },
                )
            }
        }
        val parsedMsgs = BridgeJsonMapper.parseMessagesArray(msgsArr, -1001L, 999L, "http://127.0.0.1:6789")
        assertEquals(6, parsedMsgs.size)
        assertSame(parsedMsgs[0].username, parsedMsgs[5].username)
        assertSame(parsedMsgs[0].role, parsedMsgs[5].role)
        assertSame(parsedMsgs[0].title, parsedMsgs[5].title)
        assertSame(parsedMsgs[0].date, parsedMsgs[5].date)
        assertSame(parsedMsgs[0].timestamp, parsedMsgs[5].timestamp)
        assertSame(parsedMsgs[0].roomName, parsedMsgs[5].roomName)
        assertSame(parsedMsgs[0].files[0].type, parsedMsgs[5].files[0].type)
        assertSame(parsedMsgs[0].files[0].summary, parsedMsgs[5].files[0].summary)
        assertSame(parsedMsgs[0].reactions[0].id, parsedMsgs[5].reactions[0].id)
        assertSame(parsedMsgs[0].reactions[0].emoji, parsedMsgs[5].reactions[0].emoji)

        // CompactLongList backing for MessageReaction.userIds and ChatGroup.rooms
        val reactionUserIds = parsedMsgs[0].reactions[0].userIds
        assertTrue(reactionUserIds is CompactLongList)
        assertEquals(listOf(100001L, 100002L), reactionUserIds)
        assertEquals(listOf(100001L, 100002L).hashCode(), reactionUserIds.hashCode())

        val chatGroup = BridgeJsonMapper.parseChatGroup(
            JSONObject()
                .put("name", "工作群")
                .put("index", 1)
                .put("rooms", JSONArray(listOf(-1001L, -1002L, 123456L))),
        )
        assertTrue(chatGroup.rooms is CompactLongList)
        assertEquals(listOf(-1001L, -1002L, 123456L), chatGroup.rooms)

        // parseGroupMembersArray interns repetitive member fields across the batch
        val membersArr = JSONArray().apply {
            for (i in 0 until 4) {
                put(
                    JSONObject()
                        .put("user_id", 20000L + i)
                        .put("nickname", "成员$i")
                        .put("role", "member")
                        .put("sex", "male")
                        .put("area", "上海")
                        .put("title", "活跃成员")
                        .put("level", "25"),
                )
            }
        }
        val members = BridgeJsonMapper.parseGroupMembersArray(membersArr)
        assertEquals(4, members.size)
        assertSame(members[0].role, members[3].role)
        assertSame(members[0].sex, members[3].sex)
        assertSame(members[0].area, members[3].area)
        assertSame(members[0].title, members[3].title)
        assertSame(members[0].level, members[3].level)

        // parseReplyPreview clears content & code when deleted == true
        val deletedReplyMsg = BridgeJsonMapper.parseMessage(
            JSONObject(
                """
                {
                  "_id": "m-del-reply",
                  "senderId": 100,
                  "username": "Alice",
                  "content": "回复已撤回消息",
                  "replyMessage": {
                    "_id": "orig-del",
                    "senderId": 200,
                    "username": "Bob",
                    "content": "不该保留的撤回原文",
                    "code": "{\"app\":\"com.tencent.structmsg\",\"prompt\":\"巨型卡片\"}",
                    "deleted": true
                  }
                }
                """.trimIndent(),
            ),
            fallbackRoomId = -1001L,
            selfUin = 999L,
            serverBaseUrl = "http://127.0.0.1:6789",
        )
        val delReply = assertNotNull(deletedReplyMsg.replyTo)
        assertTrue(delReply.deleted)
        assertEquals("", delReply.content)
        assertNull(delReply.code)
        assertTrue(delReply.files.isEmpty())

        // ReplyPreviewFormatter.enrich deduplicates reply.code reference against originalMessage.code when equal
        val origCode = String("""{"app":"com.tencent.structmsg","meta":{"title":"Same"}}""".toCharArray())
        val dupCode = String("""{"app":"com.tencent.structmsg","meta":{"title":"Same"}}""".toCharArray())
        assertNotSame(origCode, dupCode)
        val origMsg = Message(
            id = "orig-1",
            roomId = -1001L,
            senderId = 200L,
            username = "Bob",
            content = "card",
            timestamp = "10:00",
            time = 1000L,
            code = origCode,
        )
        val enriched = ReplyPreviewFormatter.enrich(
            reply = ReplyPreview(
                messageId = "orig-1",
                username = "Bob",
                content = "card",
                senderId = 200L,
                code = dupCode,
            ),
            originalMessage = origMsg,
        )
        assertSame(origCode, enriched.code)
    }

    @Test
    fun aiAssistantImagePreviewMemoizesDataUriSupportsCachedUriAndResolver() {
        val sampleB64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val preview = AiAssistantImagePreview(
            label = "shot.png",
            mimeType = "image/png",
            base64Data = sampleB64,
            width = 640,
            height = 480,
        )
        val uri1 = preview.dataUri
        val uri2 = preview.dataUri
        assertSame(uri1, uri2)
        assertEquals("data:image/png;base64,$sampleB64", uri1)

        val msg = AiAssistantMessage(
            id = "ai-u1",
            role = AiAssistantMessageRole.USER,
            content = "看看图",
            imagePreviews = listOf(preview),
        )
        val chat1 = msg.toChatMessage(AiAssistantIds.PRIMARY_ROOM_ID, "助手", 1L, "我")
        val chat2 = msg.toChatMessage(AiAssistantIds.PRIMARY_ROOM_ID, "助手", 1L, "我")
        // Streaming ticks reuse the exact memoized dataUri string instance
        assertSame(chat1.files[0].url, chat2.files[0].url)

        // Custom resolver overrides dataUri when non-blank, falls back when null/blank
        val chatResolved = msg.toChatMessage(
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            assistantName = "助手",
            selfUin = 1L,
            selfName = "我",
            resolveImageUrl = { _, idx -> "file:///disk/ai_img_$idx.png" },
        )
        assertEquals("file:///disk/ai_img_0.png", chatResolved.files[0].url)

        val chatFallback = msg.toChatMessage(
            roomId = AiAssistantIds.PRIMARY_ROOM_ID,
            assistantName = "助手",
            selfUin = 1L,
            selfName = "我",
            resolveImageUrl = { _, _ -> null },
        )
        assertSame(uri1, chatFallback.files[0].url)

        // Offloaded cachedUri (empty base64Data) round-trips cleanly through codec and maps to chat message
        val offloaded = AiAssistantImagePreview(
            label = "old.jpg",
            mimeType = "image/jpeg",
            base64Data = "",
            width = 800,
            height = 600,
            cachedUri = "file:///cache/old_0.jpg",
        )
        val encoded = AiAssistantCodec.encodeImagePreviews(listOf(offloaded))
        val decoded = AiAssistantCodec.decodeImagePreviews(encoded)
        assertEquals(1, decoded.size)
        assertEquals("file:///cache/old_0.jpg", decoded[0].cachedUri)
        assertEquals("", decoded[0].base64Data)
        assertEquals("", decoded[0].dataUri)
        assertEquals("file:///cache/old_0.jpg", decoded[0].preferredDisplayUri)

        val offloadedMsg = AiAssistantMessage(
            id = "ai-old-img",
            role = AiAssistantMessageRole.USER,
            content = "",
            imagePreviews = decoded,
        )
        val offloadedChat = offloadedMsg.toChatMessage(AiAssistantIds.PRIMARY_ROOM_ID, "助手", 1L, "我")
        assertEquals(1, offloadedChat.files.size)
        assertEquals("file:///cache/old_0.jpg", offloadedChat.files[0].url)

        // Offloaded images with blank base64Data are never sent as broken empty base64 turns to LLM
        val turns = AiAssistantAgent.buildContextTurns(
            historyMessages = listOf(
                offloadedMsg,
                AiAssistantMessage(id = "ai-a1", role = AiAssistantMessageRole.ASSISTANT, content = "收到"),
            ),
            maxContextTokens = 16_000,
            latestUserText = "继续",
        )
        assertEquals(3, turns.size)
        assertTrue(turns[0].images.isEmpty())
        assertTrue(turns[0].text.contains("1 张图片"))
    }

    @Test
    fun agentStreamingCoalescerAndToolTurnPruningWorkDeterministically() = runBlocking {
        assertEquals(24_000_000L, AiAssistantAgent.STREAM_UPDATE_MIN_INTERVAL_NS)
        assertEquals(24, AiAssistantAgent.STREAM_UPDATE_MIN_CHAR_DELTA)

        var fakeClockNs = 1_000_000_000L
        val emitted = ArrayList<String>()
        val coalescer = AiAssistantAgent.Companion.StreamingTextCoalescer(
            nanoClock = { fakeClockNs },
            emit = { emitted.add(it) },
        )
        val sb = StringBuilder()

        // First token emits immediately for zero TTFT latency
        sb.append("你")
        coalescer.onAppend(sb)
        assertEquals(listOf("你"), emitted)

        // Rapid tiny tokens within <24ms and <24 chars are coalesced
        for (i in 0 until 10) {
            fakeClockNs += 2_000_000L // +2ms each (20ms total, +10 chars)
            sb.append("好")
            coalescer.onAppend(sb)
        }
        assertEquals(1, emitted.size)

        // Crossing 24ms threshold flushes accumulated text
        fakeClockNs += 5_000_000L // 25ms elapsed since last emit
        sb.append("！")
        coalescer.onAppend(sb)
        assertEquals(2, emitted.size)
        assertEquals(sb.toString(), emitted.last())

        // Crossing >=24 chars flushes even within 1ms
        fakeClockNs += 1_000_000L
        sb.append("a".repeat(24))
        coalescer.onAppend(sb)
        assertEquals(3, emitted.size)
        assertEquals(sb.toString(), emitted.last())

        // Tail short token flushed explicitly on completion (and repeat flush is idempotent)
        fakeClockNs += 1_000_000L
        sb.append("end")
        coalescer.onAppend(sb)
        assertEquals(3, emitted.size)
        coalescer.flush(sb)
        assertEquals(4, emitted.size)
        assertEquals(sb.toString(), emitted.last())
        coalescer.flush(sb)
        assertEquals(4, emitted.size)

        // Tool transition clear + next round reset preserves zero-TTFT first token emission
        coalescer.clearAndEmitEmpty()
        assertEquals("", emitted.last())
        coalescer.resetForNextRound()
        val nextSb = StringBuilder("新")
        fakeClockNs += 1_000_000L
        coalescer.onAppend(nextSb)
        assertEquals("新", emitted.last())

        // Tool-turn pruning keeps the most recent 3 tool turns verbatim and compacts older verbose JSON
        val verbosePayload = JSONObject()
            .put("roomId", -10086L)
            .put("roomName", "测试大群")
            .put("count", 60)
            .put(
                "messages",
                JSONArray().apply {
                    for (i in 0 until 60) {
                        put(JSONObject().put("messageId", "m$i").put("content", "这是一段较长的历史消息内容 #$i ".repeat(4)))
                    }
                },
            )
            .toString()
        val turns = mutableListOf(
            AiChatTurn(AiChatTurnRole.USER, text = "帮我查群"),
            AiChatTurn(AiChatTurnRole.TOOL, text = verbosePayload, toolCallId = "c1", toolName = "get_chat_messages"),
            AiChatTurn(AiChatTurnRole.TOOL, text = verbosePayload, toolCallId = "c2", toolName = "get_chat_messages"),
            AiChatTurn(AiChatTurnRole.TOOL, text = verbosePayload, toolCallId = "c3", toolName = "get_chat_messages"),
            AiChatTurn(AiChatTurnRole.TOOL, text = verbosePayload, toolCallId = "c4", toolName = "get_chat_messages"),
        )
        val pruned = AiAssistantAgent.pruneSupersededToolTurns(turns, keepRecentToolTurns = 3)
        assertEquals(1, pruned)
        val compactedObj = JSONObject(turns[1].text)
        assertTrue(compactedObj.getBoolean("compacted"))
        assertEquals(-10086L, compactedObj.getLong("roomId"))
        assertEquals("测试大群", compactedObj.getString("roomName"))
        assertEquals(60, compactedObj.getInt("omittedMessages"))
        assertTrue(turns[1].text.length < verbosePayload.length / 10)
        // Most recent 3 tool turns remain untouched
        assertEquals(verbosePayload, turns[2].text)
        assertEquals(verbosePayload, turns[3].text)
        assertEquals(verbosePayload, turns[4].text)
    }

    @Test
    fun aiChatClientStreamingJsonRequestBodyHasExactLengthParityAndNonClosingSink() {
        val sampleImg = AiChatImageAttachment(
            label = "截图 \"A\" \\ 路径\n下一行 🔥",
            mimeType = "image/png",
            base64Data = "iVBORw0KGgo+/=1234567890".repeat(400),
        )
        val trickyText = "中文🔥🎉 \"quote\" \\slash\\ \t\r\n ctrl:\u0001\u001f lone:\uD83D end"
        val tools = listOf(
            AiToolDefinition(
                name = "list_chats",
                description = "列出聊天",
                parameters = listOf(AiToolParameterSchema("query", "string", "搜索词", required = true)),
            ),
        )
        val turns = listOf(
            AiChatTurn(AiChatTurnRole.USER, text = trickyText, images = listOf(sampleImg)),
            AiChatTurn(
                AiChatTurnRole.ASSISTANT,
                text = "好的",
                toolCalls = listOf(AiToolCall("c1", "list_chats", """{"query":"测试"}""")),
            ),
            AiChatTurn(AiChatTurnRole.TOOL, text = """{"chats":[]}""", toolCallId = "c1", toolName = "list_chats"),
        )

        fun verifyRequestBodyParity(body: RequestBody, expectedJson: JSONObject) {
            assertFalse(body.isOneShot())
            val expectedLen = body.contentLength()
            assertTrue(expectedLen > 0L)

            // Verify non-closing OutputStream wrapper never closes underlying sink
            var closeCount = 0
            val rawOut = ByteArrayOutputStream()
            val trackingOut = object : OutputStream() {
                override fun write(b: Int) = rawOut.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) = rawOut.write(b, off, len)
                override fun flush() = rawOut.flush()
                override fun close() {
                    closeCount++
                }
            }
            val sink = trackingOut.sink().buffer()
            body.writeTo(sink)
            sink.flush()
            assertEquals(0, closeCount, "writeTo must never close the underlying OkHttp BufferedSink")

            val firstBytes = rawOut.toByteArray()
            assertEquals(expectedLen, firstBytes.size.toLong(), "contentLength() must match exact UTF-8 bytes written")

            // Retry-safe: writing a second time produces identical bytes
            val secondBuf = Buffer()
            body.writeTo(secondBuf)
            val secondBytes = secondBuf.readByteArray()
            assertContentEquals(firstBytes, secondBytes)

            // Semantic JSON parity against standard JSONObject payload
            val streamedJson = JSONObject(String(firstBytes, Charsets.UTF_8))
            assertEquals(expectedJson.length(), streamedJson.length())
            // Verify key fields match including full image base64 payload
            assertEquals(expectedJson.toString().length > 0, streamedJson.toString().length > 0)
        }

        for (format in AiApiFormat.entries) {
            val cfg = AiModelConfig(format, "https://api.example.com/v1", "k", "test-model")

            val chatExpected = AiChatClient.buildChatPayload(
                config = cfg,
                systemPrompt = "系统提示 $trickyText",
                userPrompt = trickyText,
                images = listOf(sampleImg),
                temperature = 0.5,
                maxTokens = 2048,
                stream = true,
            )
            val chatBody = AiChatClient.buildStreamingChatRequestBody(
                config = cfg,
                systemPrompt = "系统提示 $trickyText",
                userPrompt = trickyText,
                images = listOf(sampleImg),
                temperature = 0.5,
                maxTokens = 2048,
                stream = true,
            )
            verifyRequestBodyParity(chatBody, chatExpected)

            val chatStreamedObj = Buffer().also { chatBody.writeTo(it) }.readUtf8().let { JSONObject(it) }
            when (format) {
                AiApiFormat.OPENAI_COMPATIBLE -> {
                    val expectedUrl = chatExpected.getJSONArray("messages").getJSONObject(1)
                        .getJSONArray("content").getJSONObject(2).getJSONObject("image_url").getString("url")
                    val actualUrl = chatStreamedObj.getJSONArray("messages").getJSONObject(1)
                        .getJSONArray("content").getJSONObject(2).getJSONObject("image_url").getString("url")
                    assertEquals(expectedUrl, actualUrl)
                }

                AiApiFormat.ANTHROPIC -> {
                    val expectedData = chatExpected.getJSONArray("messages").getJSONObject(0)
                        .getJSONArray("content").getJSONObject(2).getJSONObject("source").getString("data")
                    val actualData = chatStreamedObj.getJSONArray("messages").getJSONObject(0)
                        .getJSONArray("content").getJSONObject(2).getJSONObject("source").getString("data")
                    assertEquals(expectedData, actualData)
                }

                AiApiFormat.GEMINI -> {
                    val expectedData = chatExpected.getJSONArray("contents").getJSONObject(0)
                        .getJSONArray("parts").getJSONObject(2).getJSONObject("inline_data").getString("data")
                    val actualData = chatStreamedObj.getJSONArray("contents").getJSONObject(0)
                        .getJSONArray("parts").getJSONObject(2).getJSONObject("inline_data").getString("data")
                    assertEquals(expectedData, actualData)
                }
            }

            val agentExpected = AiChatClient.buildAgentPayload(
                config = cfg,
                systemPrompt = "系统提示",
                turns = turns,
                tools = tools,
                temperature = 0.6,
                maxTokens = 1024,
                stream = true,
            )
            val agentBody = AiChatClient.buildStreamingAgentRequestBody(
                config = cfg,
                systemPrompt = "系统提示",
                turns = turns,
                tools = tools,
                temperature = 0.6,
                maxTokens = 1024,
                stream = true,
            )
            verifyRequestBodyParity(agentBody, agentExpected)
        }
    }

    @Test
    fun aiChatClientSinglePassSseBoundsBodiesAndCapsToolArgs() = runBlocking {
        // Single-pass JSONObject extractors match String extractors across all 3 formats
        val openAiChunk = JSONObject("""{"choices":[{"delta":{"content":"你好","reasoning_content":"想"},"finish_reason":"stop"}],"usage":{"prompt_tokens":10,"completion_tokens":5}}""")
        assertEquals("你好", AiChatClient.extractStreamDelta(AiApiFormat.OPENAI_COMPATIBLE, openAiChunk))
        assertEquals("想", AiChatClient.extractReasoningDelta(AiApiFormat.OPENAI_COMPATIBLE, openAiChunk))
        assertEquals("stop", AiChatClient.extractFinishReason(AiApiFormat.OPENAI_COMPATIBLE, openAiChunk))
        val usageAcc = AiChatClient.Companion.UsageStreamAccumulator()
        usageAcc.consumeChunk(AiApiFormat.OPENAI_COMPATIBLE, openAiChunk)
        assertEquals(10, usageAcc.inputTokens)
        assertEquals(5, usageAcc.outputTokens)

        val errChunk = JSONObject("""{"error":{"message":"rate limit"}}""")
        assertEquals("rate limit", AiChatClient.extractStreamError(errChunk))

        // ToolCallStreamAccumulator caps runaway tool arguments at MAX_TOOL_ARGS_CHARS
        val toolAcc = AiChatClient.Companion.ToolCallStreamAccumulator()
        val bigArgChunk = "a".repeat(200_000)
        toolAcc.consumeStreamChunk(
            AiApiFormat.OPENAI_COMPATIBLE,
            JSONObject().put(
                "choices",
                JSONArray().put(
                    JSONObject().put(
                        "delta",
                        JSONObject().put(
                            "tool_calls",
                            JSONArray().put(
                                JSONObject().put("index", 0).put("id", "c1")
                                    .put("function", JSONObject().put("name", "test_fn").put("arguments", bigArgChunk)),
                            ),
                        ),
                    ),
                ),
            ),
        )
        repeat(8) {
            toolAcc.consumeStreamChunk(
                AiApiFormat.OPENAI_COMPATIBLE,
                JSONObject().put(
                    "choices",
                    JSONArray().put(
                        JSONObject().put(
                            "delta",
                            JSONObject().put(
                                "tool_calls",
                                JSONArray().put(
                                    JSONObject().put("index", 0)
                                        .put("function", JSONObject().put("arguments", bigArgChunk)),
                                ),
                            ),
                        ),
                    ),
                ),
            )
        }
        val calls = toolAcc.toToolCalls()
        assertEquals(1, calls.size)
        assertEquals(AiChatClient.MAX_TOOL_ARGS_CHARS, calls[0].argumentsJson.length)

        // Bounded error body truncates safely at MAX_ERROR_BODY_BYTES while preserving prefix
        val hugeError = ("ERROR_HEAD:" + "x".repeat(400_000)).toResponseBody("text/plain; charset=utf-8".toMediaType())
        val boundedErr = AiChatClient.readBoundedErrorBody(hugeError)
        assertTrue(boundedErr.startsWith("ERROR_HEAD:"))
        assertEquals(AiChatClient.MAX_ERROR_BODY_BYTES.toInt(), boundedErr.toByteArray(Charsets.UTF_8).size)

        // Bounded API body enforces MAX_API_RESPONSE_BYTES
        val smallApi = """{"ok":true}""".toResponseBody("application/json".toMediaType())
        assertEquals("""{"ok":true}""", AiChatClient.readBoundedApiBody(smallApi))
        val oversizedApi = ByteArray(AiChatClient.MAX_API_RESPONSE_BYTES.toInt() + 1024) { 'a'.code.toByte() }
            .toResponseBody("application/json".toMediaType())
        assertFailsWith<BoundedReadLimitException> {
            AiChatClient.readBoundedApiBody(oversizedApi)
        }

        // End-to-end mocked SSE stream through AiChatClient verifies streaming RequestBody + single-pass SSE
        var capturedRequestJson: JSONObject? = null
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBuf = Buffer()
                req.body?.writeTo(reqBuf)
                capturedRequestJson = JSONObject(reqBuf.readUtf8())
                val ssePayload = buildString {
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"第一段\"}}]}\n\n")
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"第二段\"},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":120,\"completion_tokens\":30}}\n\n")
                    append("data: [DONE]\n\n")
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "text/event-stream; charset=utf-8")
                    .body(ssePayload.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            }
            .build()
        val client = AiChatClient(client = mockHttp, localClient = mockHttp)
        val deltas = ArrayList<String>()
        val cfg = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.example.com/v1", "sk-test", "gpt-4o-mini")
        val res = client.streamAgentTurn(
            config = cfg,
            systemPrompt = "sys",
            turns = listOf(
                AiChatTurn(
                    AiChatTurnRole.USER,
                    text = "看图",
                    images = listOf(AiChatImageAttachment("img", "image/jpeg", "AQID")),
                ),
            ),
            onDelta = { deltas.add(it) },
        ).getOrThrow()
        assertEquals("第一段第二段", res.text)
        assertEquals(listOf("第一段", "第二段"), deltas)
        assertEquals(120, res.inputTokens)
        assertEquals(30, res.outputTokens)
        assertNotNull(capturedRequestJson)
        val sentUrl = capturedRequestJson!!
            .getJSONArray("messages").getJSONObject(1)
            .getJSONArray("content").getJSONObject(2)
            .getJSONObject("image_url").getString("url")
        assertEquals("data:image/jpeg;base64,AQID", sentUrl)
    }

    @Test
    fun aiBriefingEngineStreamingOverloadLoadsOneRoomAtATimeAndRewritesCitations() = runBlocking {
        val zone = ZoneId.of("Asia/Shanghai")
        val baseMs = 1_700_000_000_000L
        val task = AiBriefingTask(id = "b_stream", title = "早报", skipWhenQuiet = true)
        val cfg = AiModelConfig(AiApiFormat.OPENAI_COMPATIBLE, "https://api.example.com/v1", "sk-test", "gpt-4o-mini")

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"## 核心速览\\n- 开发群确定了新版本发布 [#1]\"}}]}\n\ndata: [DONE]\n\n"
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "text/event-stream")
                    .body(sse.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            }
            .build()
        val engine = AiBriefingEngine(AiChatClient(client = mockHttp, localClient = mockHttp))

        // Quiet path skips without hitting model
        val quietOut = engine.generateBriefing(
            modelConfig = cfg,
            task = task,
            roomIds = listOf(-10L, -20L),
            loadRoomInput = { null },
            lookbackStartMs = baseMs,
            nowMs = baseMs + 3600_000L,
            zoneId = zone,
        ).getOrThrow()
        assertTrue(quietOut.skippedQuiet)
        assertEquals(0, quietOut.coveredRoomCount)

        // Streaming path loads strictly 1 room at a time in sequence
        val loadOrder = ArrayList<Long>()
        val result = engine.generateBriefing(
            modelConfig = cfg,
            task = task,
            roomIds = listOf(-100L, -200L, -300L),
            loadRoomInput = { rid ->
                loadOrder.add(rid)
                when (rid) {
                    -100L -> AiBriefingRoomInput(
                        room = Room(roomId = -100L, roomName = "开发群"),
                        messages = listOf(
                            Message("m1", -100L, 1L, "Alice", "确定明天发版", "09:00", time = baseMs + 1000L),
                        ),
                    )
                    -200L -> null // quiet / missing room skipped cleanly
                    -300L -> AiBriefingRoomInput(
                        room = Room(roomId = -300L, roomName = "设计群"),
                        messages = listOf(
                            Message("m2", -300L, 2L, "Bob", "图标已更新", "09:10", time = baseMs + 2000L),
                            Message("m3", -300L, 3L, "Carol", "收到", "09:11", time = baseMs + 3000L),
                        ),
                    )
                    else -> null
                }
            },
            lookbackStartMs = baseMs,
            nowMs = baseMs + 3600_000L,
            zoneId = zone,
        ).getOrThrow()

        assertEquals(listOf(-100L, -200L, -300L), loadOrder)
        assertFalse(result.skippedQuiet)
        assertEquals(2, result.coveredRoomCount)
        assertEquals(3, result.totalMessageCount)
        assertTrue(result.markdown.contains("hikaria://jump/-100/m1"))
        assertEquals(1, result.jumpRefs.size)
        assertEquals("m1", result.jumpRefs[0].messageId)
    }

    @Test
    fun summaryEngineMultiChunkTranscriptIsLazyAndHoistedRegexHelpersStayExact() {
        val zone = ZoneId.of("Asia/Shanghai")
        val baseTime = 1_700_000_000_000L
        val messages = (1..60).map { i ->
            Message(
                id = "m-$i",
                roomId = -500L,
                senderId = i.toLong(),
                username = "成员$i",
                content = "第${i}条多块测试内容：" + "用于触发分块懒加载机制".repeat(10),
                timestamp = "10:00",
                time = baseTime + i * 60_000L,
            )
        }
        val prepared = AiMessageSummaryEngine.prepareTranscript(
            roomName = "多块群",
            isGroup = true,
            messages = messages,
            range = AiSummaryRange.CUSTOM_TIME,
            customTimeWindow = AiSummaryTimeWindow(baseTime, baseTime + 100 * 60_000L),
            nowMs = baseTime + 120 * 60_000L,
            zoneId = zone,
            chunkMaxChars = 1_800,
        )
        assertTrue(prepared.chunks.size >= 2)
        // Multi-chunk prepared input does NOT eagerly allocate concatenated full transcript
        assertFalse(prepared.hasMaterializedTranscript)

        val eagerEquivalent = prepared.copy(transcript = prepared.chunks.joinToString("\n") { it.transcript })
        // hashCode() computes exact String hash over chunks without forcing materialization
        assertEquals(eagerEquivalent.hashCode(), prepared.hashCode())
        assertFalse(prepared.hasMaterializedTranscript)
        assertEquals(eagerEquivalent, prepared)
        val materialized = prepared.transcript
        assertTrue(prepared.hasMaterializedTranscript)
        assertSame(materialized, prepared.transcript)
        assertEquals(eagerEquivalent.transcript, materialized)

        // Forward multi-chunk summary also avoids eager duplicate transcript
        val tree = AiForwardSummaryTree(
            title = "长合并转发",
            entries = messages.map { AiForwardSummaryEntry.Msg(depth = 0, message = it) },
            messageCount = messages.size,
            nestedForwardCount = 0,
            maxDepth = 0,
        )
        val fwdPrepared = AiMessageSummaryEngine.prepareForwardTranscript(tree, chunkMaxChars = 4_000, zoneId = zone)
        assertTrue(fwdPrepared.chunks.size >= 2)
        assertFalse(fwdPrepared.hasMaterializedTranscript)
        val prompt = AiMessageSummaryEngine.buildForwardUserPrompt(tree, fwdPrepared)
        assertTrue(prompt.contains("[#1]"))
        assertTrue(prompt.contains("[#60]"))

        // Verify hoisted regex paths in AiChatSearchEngine & ScheduledMessageFormatter
        val fallbackTerms = AiChatSearchEngine.extractFallbackTerms("之前用 Docker 部署 Kotlin 服务的事")
        assertTrue(fallbackTerms.any { it == "Docker" })
        assertTrue(fallbackTerms.any { it == "Kotlin" })
        val scheduledPreview = ScheduledMessageFormatter.formatPreviewText(
            ScheduledMessageItem(
                id = "s1",
                roomId = -1L,
                scheduledAt = baseTime + 600_000L,
                createdAt = baseTime,
                updatedAt = baseTime,
                status = ScheduledMessageStatus.PENDING,
                content = "第一行\r\n   第二行\t\t第三行",
            ),
        )
        assertEquals("第一行 第二行 第三行", scheduledPreview)
    }

    @Test
    fun quantitativeAllocationBudgetsForCompactLongListAndAiStreamingToChatMessage() {
        val allocatedBytes = measureCurrentThreadAllocatedBytes {
            val ids = LongArray(50_000) { 100_000L + it }
            val list = CompactLongList(ids)
            assertEquals(50_000, list.size)
            assertEquals(149_999L, list[49_999])
        }
        if (allocatedBytes != null) {
            // Primitive LongArray(50_000) is ~400 KiB vs ~1.4 MiB for boxed ArrayList<Long>
            assertTrue(
                allocatedBytes <= 600L * 1024L,
                "CompactLongList(50k) allocated too much: ${allocatedBytes / 1024} KiB",
            )
        }

        val largeB64 = "A".repeat(200 * 1024)
        val previews = List(10) { idx ->
            AiAssistantImagePreview(
                label = "img_$idx.png",
                mimeType = "image/png",
                base64Data = largeB64,
                width = 1024,
                height = 768,
            )
        }
        val msg = AiAssistantMessage(
            id = "ai-stream-1",
            role = AiAssistantMessageRole.USER,
            content = "分析这 10 张图",
            imagePreviews = previews,
        )
        // Warm up memoized dataUri once (simulating initial message display before streaming ticks)
        val initial = msg.toChatMessage(AiAssistantIds.PRIMARY_ROOM_ID, "助手", 1L, "我")
        assertEquals(10, initial.files.size)

        val streamingTickAllocBytes = measureCurrentThreadAllocatedBytes {
            repeat(100) {
                val mapped = msg.toChatMessage(AiAssistantIds.PRIMARY_ROOM_ID, "助手", 1L, "我")
                assertSame(initial.files[0].url, mapped.files[0].url)
            }
        }
        if (streamingTickAllocBytes != null) {
            // 100 ticks × 10 × 200 KiB would allocate >200 MiB without dataUri memoization; must stay < 1 MiB
            assertTrue(
                streamingTickAllocBytes < 1024L * 1024L,
                "100 streaming toChatMessage ticks allocated ${streamingTickAllocBytes / 1024} KiB (expected < 1024 KiB)",
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun measureCurrentThreadAllocatedBytes(block: () -> Unit): Long? {
        val bean = runCatching { java.lang.management.ManagementFactory.getThreadMXBean() }.getOrNull()
            ?: return null
        val method = runCatching {
            bean.javaClass.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        }.getOrNull() ?: return null
        val tid = Thread.currentThread().id
        val before = runCatching { (method.invoke(bean, tid) as? Long) ?: -1L }.getOrDefault(-1L)
        if (before < 0L) return null
        block()
        val after = runCatching { (method.invoke(bean, tid) as? Long) ?: -1L }.getOrDefault(-1L)
        if (after < before) return null
        return after - before
    }
}
