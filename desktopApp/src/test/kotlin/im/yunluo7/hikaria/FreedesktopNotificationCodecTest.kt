// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.platform.FreedesktopNotificationCodec
import im.yunluo7.hikaria.platform.FreedesktopNotificationSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreedesktopNotificationCodecTest {

    @Test
    fun encodeAndUnescapeGVariantStringHandlesSpecialCharactersAndUnicode() {
        val raw = "It's a test\\path\n第二行\t表情🍜"
        val encoded = FreedesktopNotificationCodec.encodeGVariantString(raw)
        assertTrue(encoded.startsWith("'") && encoded.endsWith("'"))
        val inner = encoded.substring(1, encoded.length - 1)
        assertEquals(raw, FreedesktopNotificationCodec.unescapeGVariantString(inner))
    }

    @Test
    fun buildNotifyCommandArgsProducesIcalinguaAlignedPayload() {
        val args = FreedesktopNotificationCodec.buildNotifyCommandArgs(
            appName = "Hikaria 琉光",
            iconPath = "/tmp/avatars/12345.jpg",
            summary = "月之嗦面🍜",
            body = "溪染: [图片]",
            actions = listOf("default" to "", "read" to "标为已读", "inline-reply" to "回复..."),
            category = "im.received",
            desktopEntry = "hikaria",
            urgency = 1,
            replyPlaceholder = "发送到 月之嗦面🍜",
            replySubmitLabel = "发送",
            imageUrlUri = "file:///tmp/photo.jpg",
            timeoutMs = 5000,
        )

        assertEquals("gdbus", args[0])
        assertEquals("org.freedesktop.Notifications.Notify", args[8])
        assertEquals("'Hikaria 琉光'", args[9])
        assertEquals("0", args[10])
        assertEquals("'/tmp/avatars/12345.jpg'", args[11])
        assertEquals("'月之嗦面🍜'", args[12])
        assertEquals("'溪染: [图片]'", args[13])
        assertEquals("['default', '', 'read', '标为已读', 'inline-reply', '回复...']", args[14])
        assertTrue(args[15].contains("'category': <'im.received'>"))
        assertTrue(args[15].contains("'desktop-entry': <'hikaria'>"))
        assertTrue(args[15].contains("'urgency': <byte 1>"))
        assertTrue(args[15].contains("'x-kde-reply-placeholder-text': <'发送到 月之嗦面🍜'>"))
        assertTrue(args[15].contains("'x-kde-reply-submit-button-text': <'发送'>"))
        assertTrue(args[15].contains("'x-kde-urls': <['file:///tmp/photo.jpg']>"))
        assertEquals("5000", args[16])
    }

    @Test
    fun parseNotifyReturnIdAndMonitorSignalsWork() {
        assertEquals(42L, FreedesktopNotificationCodec.parseNotifyReturnId("(uint32 42,)"))
        assertEquals(9L, FreedesktopNotificationCodec.parseNotifyReturnId("(9,)"))

        assertEquals(
            FreedesktopNotificationSignal.ActionInvoked(42L, "read"),
            FreedesktopNotificationCodec.parseMonitorSignalLine(
                "/org/freedesktop/Notifications: org.freedesktop.Notifications.ActionInvoked (uint32 42, 'read')",
            ),
        )
        assertEquals(
            FreedesktopNotificationSignal.NotificationReplied(42L, "收到\\'啦\n第二行"),
            FreedesktopNotificationCodec.parseMonitorSignalLine(
                "/org/freedesktop/Notifications: org.freedesktop.Notifications.NotificationReplied (42, '收到\\\\\\'啦\\n第二行')",
            ),
        )
        assertEquals(
            FreedesktopNotificationSignal.NotificationClosed(42L, 2),
            FreedesktopNotificationCodec.parseMonitorSignalLine(
                "/org/freedesktop/Notifications: org.freedesktop.Notifications.NotificationClosed (uint32 42, uint32 2)",
            ),
        )
    }
}
