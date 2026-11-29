// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.InlineCommandAction
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.RichCardInfo
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.protocol.FormattedSegment
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.StandaloneFaceContent
import im.yunluo7.hikaria.service.BridgeNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageFormatterTest {

    @Test
    fun decodesIcaAtXmlEntitiesAndLegacyAtUrlEncoding() {
        val decoded = MessageFormatter.replaceFacesAndMentionsPlain(
            "你好 <IcaAt qq=123>Alice &amp; Bob</IcaAt> 和 <IcalinguaAt qq=456>%40Carol%20%26%20Co</IcalinguaAt> [Face: 14] [QLottie: 1,178,2]",
        )
        assertEquals("你好 @Alice & Bob 和 @Carol & Co [微笑] [斜眼笑]", decoded)
    }

    @Test
    fun parsesJsonAndXmlForwardCards() {
        val jsonCode = """{"meta":{"detail":{"resid":"res-json-1","uniseq":"MultiMsgJson","source":"群聊的聊天记录","news":[{"text":"Alice: hello"},{"text":"Bob: world"}],"summary":"查看2条转发消息"}}}"""
        val jsonCard = MessageFormatter.parseForwardCard("[Forward: res-json-1]", jsonCode)
        assertNotNull(jsonCard)
        assertEquals("res-json-1", jsonCard!!.resId)
        assertEquals("MultiMsg", jsonCard.fileName)
        assertEquals("MultiMsgJson", jsonCard.nestedFileName)
        assertEquals("群聊的聊天记录", jsonCard.title)
        assertEquals(listOf("Alice: hello", "Bob: world"), jsonCard.previewLines)
        assertEquals("查看2条转发消息", jsonCard.footer)

        val xmlCode = """<msg m_resid="res-xml-2" m_fileName="file-2" brief="[聊天记录]"><item><title>技术交流群</title><title>张三: 收到</title><summary>共 1 条</summary></item></msg>"""
        val xmlCard = MessageFormatter.parseForwardCard("[NestedForward: file-2]", xmlCode)
        assertNotNull(xmlCard)
        assertEquals("res-xml-2", xmlCard!!.resId)
        assertEquals("MultiMsg", xmlCard.fileName)
        assertEquals("file-2", xmlCard.nestedFileName)
        assertEquals("技术交流群", xmlCard.title)
        assertEquals(listOf("张三: 收到"), xmlCard.previewLines)
        assertEquals("共 1 条", xmlCard.footer)
    }

    @Test
    fun formatsPlainPreviewAndTokenizesRichText() {
        assertEquals("[群聊的聊天记录]", MessageFormatter.toPlainPreviewText("[Forward: r1]", """{"meta":{"detail":{"resid":"r1","source":"群聊的聊天记录"}}}"""))

        val segments = MessageFormatter.tokenizeRichText("请问 <IcaAt qq=100>小A</IcaAt> 看一下 [Face: 14] https://example.com/a?x=1，谢谢")
        assertEquals(7, segments.size)
        assertEquals(FormattedSegment.Plain("请问 "), segments[0])
        assertEquals(FormattedSegment.Mention(100L, "@小A"), segments[1])
        assertEquals(FormattedSegment.Plain(" 看一下 "), segments[2])
        assertEquals(FormattedSegment.Face(14, "微笑"), segments[3])
        assertEquals(FormattedSegment.Plain(" "), segments[4])
        assertEquals(FormattedSegment.Link("https://example.com/a?x=1"), segments[5])
        assertEquals(FormattedSegment.Plain("，谢谢"), segments[6])
    }

    @Test
    fun evaluatesNotificationPolicyRules() {
        val prefs = AppPreferencesState(disableAtAll = true)
        val mutedRoom = Room(roomId = -1L, roomName = "免打扰群", priority = 1, notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY)
        val notifyRoom = Room(roomId = -2L, roomName = "提醒群", priority = 3, notifyMode = RoomNotifyMode.NOTIFY)
        val blockedRoom = Room(roomId = -3L, roomName = "屏蔽群", priority = 1, notifyMode = RoomNotifyMode.BLOCK, mention = MentionType.ME)
        val mentionMeRoom = Room(roomId = -1L, roomName = "免打扰群", priority = 1, notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY, mention = MentionType.ME)
        val mentionAllRoom = Room(roomId = -1L, roomName = "群助手群", priority = 1, notifyMode = RoomNotifyMode.GROUP_ASSISTANT, mention = MentionType.ALL)

        val otherMsg = Message(id = "1", roomId = -1L, senderId = 88L, username = "Alice", content = "hi", timestamp = "12:00", time = 1L, isSelf = false)
        val selfMsg = otherMsg.copy(isSelf = true)

        assertFalse(BridgeNotificationManager.shouldNotifyIncomingMessage(notifyRoom, selfMsg, prefs, isForegroundViewingRoom = false))
        assertFalse(BridgeNotificationManager.shouldNotifyIncomingMessage(notifyRoom, otherMsg, prefs, isForegroundViewingRoom = true))
        assertFalse(BridgeNotificationManager.shouldNotifyIncomingMessage(mutedRoom, otherMsg, prefs, isForegroundViewingRoom = false))
        assertFalse(BridgeNotificationManager.shouldNotifyIncomingMessage(blockedRoom, otherMsg, prefs, isForegroundViewingRoom = false))
        assertTrue(BridgeNotificationManager.shouldNotifyIncomingMessage(notifyRoom, otherMsg, prefs, isForegroundViewingRoom = false))
        assertTrue(BridgeNotificationManager.shouldNotifyIncomingMessage(mentionMeRoom, otherMsg, prefs, isForegroundViewingRoom = false))
        assertFalse(BridgeNotificationManager.shouldNotifyIncomingMessage(mentionAllRoom, otherMsg, prefs, isForegroundViewingRoom = false))
        assertTrue(
            BridgeNotificationManager.shouldNotifyIncomingMessage(
                mentionAllRoom,
                otherMsg,
                prefs.copy(disableAtAll = false),
                isForegroundViewingRoom = false,
            ),
        )
    }

    @Test
    fun parsesStandaloneFacesAndSuperEmojis() {
        val superEmoji = MessageFormatter.parseStandaloneFaceContent("[QLottie: 1,178,2]")
        assertEquals(
            StandaloneFaceContent.SuperEmoji(
                faceId = 178,
                label = "斜眼笑",
                packId = 1,
                resultId = 2,
            ),
            superEmoji,
        )

        val singleFace = MessageFormatter.parseStandaloneFaceContent("[Face: 14]")
        assertEquals(
            StandaloneFaceContent.Faces(listOf(FormattedSegment.Face(14, "微笑"))),
            singleFace,
        )

        val threeFaces = MessageFormatter.parseStandaloneFaceContent("[Face: 14] [Face: 179] [Face: 66]")
        assertTrue(threeFaces is StandaloneFaceContent.Faces)
        assertEquals(3, (threeFaces as StandaloneFaceContent.Faces).faces.size)

        assertNull(MessageFormatter.parseStandaloneFaceContent("[Face: 14][Face: 179][Face: 66][Face: 76]"))
        assertNull(MessageFormatter.parseStandaloneFaceContent("你好 [Face: 14]"))
        assertNull(MessageFormatter.parseStandaloneFaceContent("[Face: 999999]"))
    }

    @Test
    fun formatsOutgoingMentionsAndParsesAllAndQuotedAttributes() {
        val mentions = listOf(
            AtMention(userId = null, text = "@全体成员", isAll = true),
            AtMention(userId = 1001L, text = "@Alice", isAll = false),
            AtMention(userId = 1002L, text = "@Alice & Bob <Admin>", isAll = false),
        )
        val formatted = MessageFormatter.formatOutgoingWithMentions(
            "@全体成员 请 @Alice & Bob <Admin> 和 @Alice 查看",
            mentions,
        )
        assertEquals(
            "<IcaAt qq=all>@全体成员</IcaAt> 请 <IcaAt qq=1002>@Alice &amp; Bob &lt;Admin&gt;</IcaAt> 和 <IcaAt qq=1001>@Alice</IcaAt> 查看",
            formatted,
        )

        val plainAll = MessageFormatter.replaceFacesAndMentionsPlain("""<IcaAt qq="all">@全体成员</IcaAt> 通知 <IcaAt qq='1002'>@Alice &amp; Bob &lt;Admin&gt;</IcaAt>""")
        assertEquals("@全体成员 通知 @Alice & Bob <Admin>", plainAll)

        val segments = MessageFormatter.tokenizeRichText("""<IcaAt qq="all">@全体成员</IcaAt> hi""")
        assertEquals(
            listOf(
                FormattedSegment.Mention(0L, "@全体成员"),
                FormattedSegment.Plain(" hi"),
            ),
            segments,
        )
    }

    @Test
    fun matchesPendingOutgoingMentionsAndNormalizesVariants() {
        val alice = AtMention(userId = 123456L, text = "@北原李依", isAll = false)
        val bob = AtMention(userId = 654321L, text = "@Bob", isAll = false)
        val all = AtMention(userId = null, text = "@全体成员", isAll = true)

        // Plain pending vs <IcaAt> with and without leading @
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@北原李依",
                incomingContent = "<IcaAt qq=123456>北原李依</IcaAt>",
                sentMentions = listOf(alice),
            ),
        )
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@北原李依",
                incomingContent = "<IcaAt qq=123456>@北原李依</IcaAt>",
                sentMentions = listOf(alice),
            ),
        )

        // Whitespace adjusted around mention
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@北原李依你好",
                incomingContent = "<IcaAt qq=123456>北原李依</IcaAt> 你好",
                sentMentions = listOf(alice),
            ),
        )

        // Group card changed on server side while userId matches
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@北原李依 晚安",
                incomingContent = "<IcaAt qq=123456>小依</IcaAt> 晚安",
                sentMentions = listOf(alice),
            ),
        )

        // @全体成员 with qq=all or qq=0
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@全体成员 开会",
                incomingContent = "<IcaAt qq=all>@全体成员</IcaAt> 开会",
                sentMentions = listOf(all),
            ),
        )
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@全体成员 开会",
                incomingContent = "<IcaAt qq=0>全体成员</IcaAt> 开会",
                sentMentions = listOf(all),
            ),
        )

        // Legacy tag, XML entities, and Face spacing
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@A & B [Face:14]",
                incomingContent = "<IcalinguaAt qq=777>A%20%26%20B</IcalinguaAt> [Face: 14]",
                sentMentions = listOf(AtMention(userId = 777L, text = "@A & B")),
            ),
        )
        assertTrue(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@A & B",
                incomingContent = "<IcaAt qq=777>@A &amp; B</IcaAt>",
                sentMentions = listOf(AtMention(userId = 777L, text = "@A & B")),
            ),
        )

        // Negative cases: different user ID or different text must not match
        assertFalse(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@北原李依",
                incomingContent = "<IcaAt qq=654321>小依</IcaAt>",
                sentMentions = listOf(alice),
            ),
        )
        assertFalse(
            MessageFormatter.matchesPendingOutgoing(
                pendingContent = "@Bob 你好",
                incomingContent = "<IcaAt qq=654321>Bob</IcaAt> 再见",
                sentMentions = listOf(bob),
            ),
        )
    }

    @Test
    fun parsesRichJsonXmlCardsAndInlineCommandsWithoutStealingForwardCards() {
        // Forward cards must NOT parse as RichCardInfo
        val forwardJson = """{"meta":{"detail":{"resid":"res-1","source":"聊天记录"}}}"""
        assertNull(MessageFormatter.parseRichCard("[Forward: res-1]", forwardJson))

        // Miniapp detail_1 card (Bilibili style)
        val miniappCode = """
            {
              "app": "com.tencent.miniapp_01",
              "prompt": "[QQ小程序] 哔哩哔哩",
              "meta": {
                "detail_1": {
                  "title": "哔哩哔哩",
                  "desc": "【科普】Linux 内核调度解析",
                  "icon": "//i0.hdslb.com/icon.png",
                  "preview": "https://i0.hdslb.com/cover.jpg",
                  "qqdocurl": "https://b23.tv/abc123"
                }
              }
            }
        """.trimIndent()
        val miniCard = MessageFormatter.parseRichCard("[QQ小程序]", miniappCode)
        assertEquals(
            RichCardInfo(
                appLabel = "哔哩哔哩",
                title = "【科普】Linux 内核调度解析",
                desc = "",
                previewUrl = "https://i0.hdslb.com/cover.jpg",
                jumpUrl = "https://b23.tv/abc123",
                iconUrl = "https://i0.hdslb.com/icon.png",
                sourceTag = "哔哩哔哩",
            ),
            miniCard,
        )
        assertEquals("[哔哩哔哩] 【科普】Linux 内核调度解析", MessageFormatter.toPlainPreviewText("[QQ小程序]", miniappCode))

        // Structmsg news card
        val newsCode = """
            {
              "app": "com.tencent.structmsg",
              "meta": {
                "news": {
                  "tag": "知乎",
                  "title": "Kotlin 协程原理",
                  "desc": "状态机与挂起函数详解",
                  "jumpUrl": "https://zhuanlan.zhihu.com/p/123",
                  "preview": "https://pic.zhihu.com/p.png"
                }
              }
            }
        """.trimIndent()
        val newsCard = MessageFormatter.parseRichCard("[链接]", newsCode)
        assertNotNull(newsCard)
        assertEquals("知乎", newsCard!!.sourceTag)
        assertEquals("Kotlin 协程原理", newsCard.title)
        assertEquals("状态机与挂起函数详解", newsCard.desc)
        assertEquals("https://zhuanlan.zhihu.com/p/123", newsCard.jumpUrl)

        // XML card
        val xmlCardCode = """<msg url="https://example.com/post" brief="[分享]"><item><title>技术周报</title><summary>本周精选</summary></item><picture cover="//cdn.example.com/c.png"/><source name="RSS" icon="https://example.com/ico.png"/></msg>"""
        val xmlCard = MessageFormatter.parseRichCard("", xmlCardCode)
        assertNotNull(xmlCard)
        assertEquals("RSS", xmlCard!!.sourceTag)
        assertEquals("技术周报", xmlCard.title)
        assertEquals("本周精选", xmlCard.desc)
        assertEquals("https://example.com/post", xmlCard.jumpUrl)
        assertEquals("https://cdn.example.com/c.png", xmlCard.previewUrl)

        // Inline command parsing
        assertEquals(
            InlineCommandAction(command = "/ping 8.8.8.8", reply = true),
            MessageFormatter.parseInlineCommandUrl("mqqapi://aio/inlinecmd?command=%2Fping%208.8.8.8&reply=true"),
        )
        assertNull(MessageFormatter.parseInlineCommandUrl("https://example.com/path"))
        val pretty = MessageFormatter.formatCardSourcePretty("""{"a":1,"b":{"c":2}}""")
        assertTrue(pretty.contains("\n"))
        assertTrue(pretty.contains("\"b\""))
    }

    @Test
    fun fastPathsPreserveSemanticsForPlainAndSpecialStrings() {
        assertEquals("plain message", MessageFormatter.decodeXmlEntities("plain message"))
        assertEquals("a & b", MessageFormatter.decodeXmlEntities("a & b"))
        assertEquals("a & b <c> \"d\" 'e'", MessageFormatter.decodeXmlEntities("a &amp; b &lt;c&gt; &quot;d&quot; &apos;e&apos;"))

        assertEquals("hello plain world", MessageFormatter.replaceFacesAndMentionsPlain("hello plain world"))

        assertNull(MessageFormatter.parseStandaloneFaceContent("plain text"))
        assertEquals(
            StandaloneFaceContent.Faces(listOf(FormattedSegment.Face(1, "撇嘴"))),
            MessageFormatter.parseStandaloneFaceContent("[Face: 1]"),
        )
        assertNull(MessageFormatter.parseStandaloneFaceContent("[Face: 1] hi"))

        assertNull(MessageFormatter.parseForwardCard("plain text", null))
        assertNull(MessageFormatter.parseRichCard("plain text", null))

        assertEquals(
            listOf(FormattedSegment.Plain("hello plain world")),
            MessageFormatter.tokenizeRichText("hello plain world"),
        )
        val urlSegments = MessageFormatter.tokenizeRichText("visit https://example.com/a now")
        assertEquals(
            listOf(
                FormattedSegment.Plain("visit "),
                FormattedSegment.Link("https://example.com/a"),
                FormattedSegment.Plain(" now"),
            ),
            urlSegments,
        )
    }

    @Test
    fun parsesForwardCardWithMultiMsgTopLevelAndResolvesNestedForward() {
        val jsonForward = """
            {
              "meta": {
                "detail": {
                  "resid": "res-top-1",
                  "uniseq": "741234567890",
                  "source": "群聊的聊天记录",
                  "news": [{"text": "Alice: hi"}],
                  "summary": "查看1条转发消息"
                }
              }
            }
        """.trimIndent()
        val topJson = MessageFormatter.parseForwardCard("[Forward: res-top-1]", jsonForward)
        assertNotNull(topJson)
        assertEquals("res-top-1", topJson!!.resId)
        assertEquals("MultiMsg", topJson.fileName)
        assertEquals("741234567890", topJson.nestedFileName)
        assertEquals("res-top-1", topJson.fallbackResId)

        val xmlForward = """<msg m_resid="xml-res-1" m_fileName="sub-file-99" brief="[聊天记录]"><title>群聊</title><summary>查看2条</summary></msg>"""
        val topXml = MessageFormatter.parseForwardCard("[Forward: xml-res-1]", xmlForward)
        assertNotNull(topXml)
        assertEquals("xml-res-1", topXml!!.resId)
        assertEquals("MultiMsg", topXml.fileName)
        assertEquals("sub-file-99", topXml.nestedFileName)

        // Nested forward with uniseq/[NestedForward:] uses parent resId + nestedFileName + fallbackResId
        val nestedWithFile = MessageFormatter.parseForwardCard("[NestedForward: inner-seq]", """{"meta":{"detail":{"resid":"own-nested-res","uniseq":"inner-seq","source":"嵌套"}}}""")!!
        val resolvedNested = MessageFormatter.resolveNestedForwardCard(topJson, nestedWithFile)
        assertEquals("res-top-1", resolvedNested.resId)
        assertEquals("inner-seq", resolvedNested.fileName)
        assertEquals("own-nested-res", resolvedNested.fallbackResId)

        // Nested forward without nestedFileName falls back to MultiMsg with its own resId
        val nestedDirect = ForwardCardInfo(resId = "direct-res", fileName = "MultiMsg", nestedFileName = "", title = "子记录")
        val resolvedDirect = MessageFormatter.resolveNestedForwardCard(topJson, nestedDirect)
        assertEquals("direct-res", resolvedDirect.resId)
        assertEquals("MultiMsg", resolvedDirect.fileName)
        assertEquals("", resolvedDirect.fallbackResId)

        // Synthetic Bridge error message detection
        val errorMsg = Message(
            id = "0",
            roomId = 0L,
            senderId = 0L,
            username = "错误",
            content = "wrong fileName",
            timestamp = "12:56:21",
            time = 0L,
        )
        assertTrue(MessageFormatter.isForwardErrorResult(listOf(errorMsg)))
        val normalMsg = Message(
            id = "1",
            roomId = 0L,
            senderId = 12345L,
            username = "Alice",
            content = "hello",
            timestamp = "12:56:22",
            time = 1000L,
        )
        assertFalse(MessageFormatter.isForwardErrorResult(listOf(normalMsg)))
    }

    @Test
    fun localizesPreviewPlaceholdersAndSelfUsername() {
        assertEquals("您", MessageFormatter.localizeLastMessageUsername("You"))
        assertEquals("您", MessageFormatter.localizeLastMessageUsername(" you "))
        assertEquals("Alice", MessageFormatter.localizeLastMessageUsername("Alice"))

        assertEquals("[图片]", MessageFormatter.toPlainPreviewText("[Image]"))
        assertEquals("[表情]可爱", MessageFormatter.toPlainPreviewText("[Sticker]可爱"))
        assertEquals("[视频]", MessageFormatter.toPlainPreviewText("[Video]"))
        assertEquals("[语音]", MessageFormatter.toPlainPreviewText("[Audio]"))
        assertEquals("[文件]a.pdf", MessageFormatter.toPlainPreviewText("[File]a.pdf"))
        assertEquals("[合并转发]", MessageFormatter.toPlainPreviewText("[Forward multiple messages]"))
        assertEquals("[分享]Kiss me <3", MessageFormatter.toPlainPreviewText("[JSON][分享]Kiss me <3"))
        assertEquals("[卡片] 分享内容", MessageFormatter.toPlainPreviewText("[JSON]分享内容"))
        assertEquals("[卡片消息]", MessageFormatter.toPlainPreviewText("[JSON]"))
        assertEquals("[卡片消息]", MessageFormatter.toPlainPreviewText("[XML]"))
        assertEquals("[微笑]", MessageFormatter.toPlainPreviewText("[sFace: 微笑(14)]"))
    }

    @Test
    fun parsesMusicJsonCardAndFiltersRedundantTextAndCoverFiles() {
        val musicCode = """
            {
              "app": "com.tencent.music.lua",
              "prompt": "[分享]Kiss me <3",
              "meta": {
                "music": {
                  "tag": "网易云音乐",
                  "tagIcon": "//p.qpic.cn/music_icon.png",
                  "title": "Kiss me <3",
                  "desc": "arciana/nxwzat/uzumxki",
                  "preview": "p1.music.126.net/cover/123.jpg",
                  "jumpUrl": "https://y.music.163.com/m/song?id=1914849898&fx-wxqd=&app_version=9.5.90"
                }
              }
            }
        """.trimIndent()
        val rawBody = "[JSON][分享]Kiss me <3\n\nhttps://y.music.163.com/m/song?id=1914849898&fx-wxqd=&app_version=9.5.90"

        val card = MessageFormatter.parseRichCard(rawBody, musicCode)
        assertNotNull(card)
        assertEquals("网易云音乐", card!!.sourceTag)
        assertEquals("Kiss me <3", card.title)
        assertEquals("arciana/nxwzat/uzumxki", card.desc)
        assertEquals("https://p.qpic.cn/music_icon.png", card.iconUrl)
        assertEquals("https://p1.music.126.net/cover/123.jpg", card.previewUrl)
        assertEquals(
            "https://y.music.163.com/m/song?id=1914849898&fx-wxqd=&app_version=9.5.90",
            card.jumpUrl,
        )

        assertTrue(MessageFormatter.isRedundantCardContent(rawBody, card, musicCode))
        assertFalse(MessageFormatter.isRedundantCardContent("推荐听这首\nhttps://y.music.163.com/m/song?id=1914849898", card, musicCode))
        assertEquals("[网易云音乐] Kiss me <3", MessageFormatter.toPlainPreviewText(rawBody, musicCode))

        val duplicateCover = MessageFile(type = "image/jpeg", url = "http://p1.music.126.net/cover/123.jpg")
        val extraPhoto = MessageFile(type = "image/jpeg", url = "https://p1.music.126.net/album/other.jpg")
        val filtered = MessageFormatter.filterRedundantCardFiles(listOf(duplicateCover, extraPhoto), card)
        assertEquals(listOf(extraPhoto), filtered)
    }

    @Test
    fun extractsEditableTextAndMentionsWhilePreservingFaces() {
        val raw = """<IcaAt qq=12345>@Alice &amp; Bob</IcaAt> 你好 [Face: 12] <IcaAt qq=all>全体成员</IcaAt> <IcalinguaAt qq=999>%E5%B0%8F%E6%98%8E</IcalinguaAt> <IcaAt qq=12345>@Alice &amp; Bob</IcaAt>"""
        val (editable, mentions) = MessageFormatter.extractEditableTextAndMentions(raw)
        assertEquals("@Alice & Bob 你好 [Face: 12] @全体成员 @小明 @Alice & Bob", editable)
        assertEquals(
            listOf(
                AtMention(userId = 12345L, text = "@Alice & Bob", isAll = false),
                AtMention(userId = null, text = "@全体成员", isAll = true),
                AtMention(userId = 999L, text = "@小明", isAll = false),
            ),
            mentions,
        )
    }

    @Test
    fun formatMessageTimestampHandlesSecondsToggleAndEpochUnits() {
        val zone = java.time.ZoneOffset.UTC
        val epochSec = 1_700_000_045L // 2023-11-14T22:14:05Z
        val epochMs = epochSec * 1000L

        assertEquals("17:22:31", MessageFormatter.formatMessageTimestamp("17:22:31", 0L, showSeconds = true, zoneId = zone))
        assertEquals("17:22", MessageFormatter.formatMessageTimestamp("17:22:31", 0L, showSeconds = false, zoneId = zone))

        assertEquals("22:14:05", MessageFormatter.formatMessageTimestamp("22:14", epochMs, showSeconds = true, zoneId = zone))
        assertEquals("22:14:05", MessageFormatter.formatMessageTimestamp("22:14", epochSec, showSeconds = true, zoneId = zone))
        assertEquals("22:14", MessageFormatter.formatMessageTimestamp("22:14", epochMs, showSeconds = false, zoneId = zone))

        assertEquals("22:14:05", MessageFormatter.formatMessageTimestamp("", epochMs, showSeconds = true, zoneId = zone))
        assertEquals("22:14", MessageFormatter.formatMessageTimestamp("", epochMs, showSeconds = false, zoneId = zone))

        assertEquals("17:22", MessageFormatter.formatMessageTimestamp("17:22", 0L, showSeconds = true, zoneId = zone))
        assertEquals("刚刚", MessageFormatter.formatMessageTimestamp("刚刚", 0L, showSeconds = true, zoneId = zone))
    }
}
