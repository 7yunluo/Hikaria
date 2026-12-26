// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.ScheduledMediaKind
import im.yunluo7.hikaria.model.ScheduledMediaSummary
import im.yunluo7.hikaria.model.ScheduledMessageCodec
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.ScheduledMessageStatus
import im.yunluo7.hikaria.model.ScheduledMessagesUpdateEvent
import im.yunluo7.hikaria.model.ScheduledReplyRef
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduledMessageModelsTest {

    @Test
    fun parsesSnapshotAndAppliesUpsertAndRemoveEvents() {
        val snapshotJson = JSONObject().apply {
            put("revision", 5L)
            put("serverTime", 1_700_000_000_000L)
            put(
                "items",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("id", "sched_b")
                            put("roomId", -100L)
                            put("scheduledAt", 1_700_000_600_000L)
                            put("createdAt", 1_700_000_000_000L)
                            put("updatedAt", 1_700_000_000_000L)
                            put("status", "pending")
                            put("content", "第二条")
                            put("at", JSONArray())
                        },
                    )
                    put(
                        JSONObject().apply {
                            put("id", "sched_a")
                            put("roomId", -100L)
                            put("scheduledAt", 1_700_000_300_000L)
                            put("createdAt", 1_700_000_000_000L)
                            put("updatedAt", 1_700_000_000_000L)
                            put("status", "failed")
                            put("lastError", "网络异常")
                            put("content", "第一条 @小明")
                            put(
                                "at",
                                JSONArray().put(
                                    JSONObject().put("id", 12345L).put("text", "@小明"),
                                ),
                            )
                            put(
                                "replyMessage",
                                JSONObject()
                                    .put("_id", "msg-99")
                                    .put("username", "小明")
                                    .put("content", "原消息"),
                            )
                            put(
                                "mediaSummary",
                                JSONObject()
                                    .put("count", 2)
                                    .put("kind", "image")
                                    .put("original", true),
                            )
                        },
                    )
                },
            )
        }

        val snapshot = assertNotNull(ScheduledMessageCodec.parseSnapshot(snapshotJson))
        assertEquals(5L, snapshot.revision)
        assertEquals(listOf("sched_a", "sched_b"), snapshot.items.map { it.id })
        val first = snapshot.items[0]
        assertEquals(ScheduledMessageStatus.FAILED, first.status)
        assertEquals("网络异常", first.lastError)
        assertEquals(1, first.atMentions.size)
        assertEquals(12345L, first.atMentions[0].userId)
        assertEquals("小明", first.replyTo?.username)
        assertEquals(ScheduledMediaKind.IMAGE, first.mediaSummary?.kind)
        assertEquals(2, first.mediaSummary?.count)

        val grouped = ScheduledMessageCodec.groupByRoomSorted(snapshot.items)
        val upsertEvent = ScheduledMessageCodec.parseUpdateEvent(
            JSONObject()
                .put("action", "upsert")
                .put("revision", 6L)
                .put(
                    "item",
                    JSONObject()
                        .put("id", "sched_a")
                        .put("roomId", -100L)
                        .put("scheduledAt", 1_700_000_900_000L)
                        .put("status", "pending")
                        .put("content", "改后第一条"),
                ),
        )
        assertTrue(upsertEvent is ScheduledMessagesUpdateEvent.Upsert)
        val afterUpsert = ScheduledMessageCodec.applyUpdate(grouped, upsertEvent)
        assertEquals(listOf("sched_b", "sched_a"), afterUpsert[-100L]?.map { it.id })
        assertEquals("改后第一条", afterUpsert[-100L]?.last()?.content)

        val removeEvent = ScheduledMessageCodec.parseUpdateEvent(
            JSONObject()
                .put("action", "remove")
                .put("revision", 7L)
                .put("id", "sched_b")
                .put("roomId", -100L)
                .put("reason", "sent"),
        )
        assertTrue(removeEvent is ScheduledMessagesUpdateEvent.Remove)
        val afterRemove = ScheduledMessageCodec.applyUpdate(afterUpsert, removeEvent)
        assertEquals(listOf("sched_a"), afterRemove[-100L]?.map { it.id })
    }

    @Test
    fun formatsScheduledTimesCountdownsPreviewsAndPresets() {
        val zone = ZoneId.of("Asia/Shanghai")
        val nowMs = LocalDateTime.of(2026, 12, 26, 17, 30).atZone(zone).toInstant().toEpochMilli()
        val todayEvening = LocalDateTime.of(2026, 12, 26, 20, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrowMorning = LocalDateTime.of(2026, 12, 27, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val nextYear = LocalDateTime.of(2027, 1, 2, 8, 15).atZone(zone).toInstant().toEpochMilli()

        assertEquals("今天 20:00", ScheduledMessageFormatter.formatScheduledTime(todayEvening, nowMs, zone))
        assertEquals("明天 09:00", ScheduledMessageFormatter.formatScheduledTime(tomorrowMorning, nowMs, zone))
        assertEquals("2027年1月2日 08:15", ScheduledMessageFormatter.formatScheduledTime(nextYear, nowMs, zone))

        assertEquals("即将发送", ScheduledMessageFormatter.formatCountdown(nowMs - 1000L, nowMs))
        assertEquals("30 分钟后", ScheduledMessageFormatter.formatCountdown(nowMs + 30L * 60_000L, nowMs))
        assertEquals("2 小时 30 分钟后", ScheduledMessageFormatter.formatCountdown(todayEvening, nowMs))

        val presets = ScheduledMessageFormatter.buildQuickPresets(nowMs, zone)
        assertTrue(presets.any { it.label == "10 分钟后" })
        assertTrue(presets.any { it.label == "今晚 20:00" })
        assertTrue(presets.any { it.label == "明天 09:00" })
        assertTrue(presets.all { it.scheduledAtMs > nowMs })

        assertNotNull(ScheduledMessageFormatter.validateScheduledAt(nowMs, nowMs))
        assertNull(ScheduledMessageFormatter.validateScheduledAt(nowMs + 60_000L, nowMs))

        val item = ScheduledMessageItem(
            id = "s1",
            roomId = -1L,
            scheduledAt = todayEvening,
            createdAt = nowMs,
            updatedAt = nowMs,
            status = ScheduledMessageStatus.PENDING,
            content = "记得开会\n别迟到",
            atMentions = listOf(AtMention(userId = 1L, text = "@小明")),
            replyTo = ScheduledReplyRef(messageId = "m1", username = "张三"),
            mediaSummary = ScheduledMediaSummary(count = 1, kind = ScheduledMediaKind.IMAGE),
        )
        assertEquals("回复 张三: [图片] 记得开会 别迟到", ScheduledMessageFormatter.formatPreviewText(item))
    }
}
