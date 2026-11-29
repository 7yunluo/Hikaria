// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopTrayTest {

    @Test
    fun snapshotAndMenuReflectAccountUnreadRoomsAndSettings() {
        val rooms = listOf(
            Room(
                roomId = -1001L,
                roomName = "Older_Group",
                unreadCount = 2,
                utime = 1000L,
                lastMessage = LastMessage(content = "短消息"),
            ),
            Room(
                roomId = -1002L,
                roomName = "Newer Group",
                unreadCount = 5,
                utime = 2000L,
                lastMessage = LastMessage(content = "123456789012345678901234567890"),
            ),
            Room(
                roomId = -1003L,
                roomName = "Blocked Group",
                unreadCount = 9,
                notifyMode = RoomNotifyMode.BLOCK,
                mention = MentionType.ME,
                utime = 3000L,
                lastMessage = LastMessage(content = "should be excluded"),
            ),
            Room(
                roomId = -1004L,
                roomName = "Muted Group",
                unreadCount = 4,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                mention = MentionType.NONE,
                utime = 3500L,
                lastMessage = LastMessage(content = "muted unread"),
            ),
            Room(
                roomId = -1005L,
                roomName = "Assistant Group",
                unreadCount = 6,
                notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
                mention = MentionType.NONE,
                utime = 3600L,
                lastMessage = LastMessage(content = "assistant unread"),
            ),
            Room(
                roomId = -1006L,
                roomName = "Muted AtAll Group",
                unreadCount = 3,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                mention = MentionType.ALL,
                utime = 3700L,
                lastMessage = LastMessage(content = "@全体成员 公告"),
            ),
            Room(
                roomId = -1007L,
                roomName = "Muted AtMe Group",
                unreadCount = 1,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                mention = MentionType.ME,
                utime = 3800L,
                lastMessage = LastMessage(content = "@你 看一下"),
            ),
            Room(
                roomId = 2001L,
                roomName = "Read Friend",
                unreadCount = 0,
                utime = 4000L,
            ),
        )
        val prefs = AppPreferencesState(
            notificationsEnabled = true,
            disableAtAll = true,
            titleBarMode = WindowTitleBarMode.HOVER_CAPSULE,
        )

        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = rooms,
            prefs = prefs,
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.AWAY,
        )

        assertEquals("北原七七 (762300446)", snapshot.accountLabel)
        assertEquals(8, snapshot.totalUnread)
        assertEquals(listOf(-1007L, -1002L, -1001L), snapshot.unreadRooms.map { it.roomId })
        assertEquals("@你 看一下", snapshot.unreadRooms[0].previewText)
        assertEquals("1234567890123456789012345...", snapshot.unreadRooms[1].previewText)
        assertEquals("短消息", snapshot.unreadRooms[2].previewText)
        assertTrue(snapshot.titleBarHidden)

        // When disableAtAll = false, muted/assistant rooms with @all are included in tray
        val atAllIncluded = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = rooms,
            prefs = prefs.copy(disableAtAll = false),
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.AWAY,
        )
        assertEquals(11, atAllIncluded.totalUnread)
        assertEquals(listOf(-1007L, -1006L, -1002L, -1001L), atAllIncluded.unreadRooms.map { it.roomId })

        val menu = DesktopTrayMenuBuilder.buildMenu(snapshot)
        val labels = menu.mapNotNull {
            when (it) {
                is TrayMenuNode.Item -> it.label
                is TrayMenuNode.Checkbox -> it.label
                is TrayMenuNode.Radio -> it.label
                is TrayMenuNode.Submenu -> it.label
                is TrayMenuNode.Separator -> null
            }
        }
        assertEquals("北原七七 (762300446)", labels[0])
        assertEquals("打开", labels[1])
        assertTrue("Muted AtMe Group (1)" in labels)
        assertTrue("Newer Group (5)" in labels)
        assertTrue("1234567890123456789012345..." in labels)
        assertTrue("Older_Group (2)" in labels)
        assertFalse("Muted Group (4)" in labels)
        assertFalse("Assistant Group (6)" in labels)
        assertFalse("Muted AtAll Group (3)" in labels)
        assertFalse("Blocked Group (9)" in labels)
        assertTrue("全部已读" in labels)
        assertTrue("设置" in labels)
        assertTrue("通知设置" in labels)
        assertTrue("隐藏标题栏" in labels)
        assertTrue("在线状态" in labels)
        assertEquals("退出", labels.last())

        val titleBarNode = menu.filterIsInstance<TrayMenuNode.Checkbox>().first { it.label == "隐藏标题栏" }
        assertTrue(titleBarNode.checked)
        assertEquals(TrayAction.SetTitleBarHidden(false), titleBarNode.action)

        val notifySubmenu = menu.filterIsInstance<TrayMenuNode.Submenu>().first { it.label == "通知设置" }
        assertNull(notifySubmenu.children.filterIsInstance<TrayMenuNode.Submenu>().firstOrNull { it.label == "通知优先级" })

        val disableNotif = notifySubmenu.children.filterIsInstance<TrayMenuNode.Checkbox>().first { it.label == "禁用通知" }
        assertFalse(disableNotif.checked)
        assertEquals(TrayAction.SetNotificationsEnabled(false), disableNotif.action)

        val disableAtAll = notifySubmenu.children.filterIsInstance<TrayMenuNode.Checkbox>().first { it.label == "禁用全体通知" }
        assertTrue(disableAtAll.checked)
        assertEquals(TrayAction.SetDisableAtAll(false), disableAtAll.action)

        val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
        assertFalse(tooltip.description.contains("通知优先级"))
        assertTrue(tooltip.description.contains("未读消息: 8"))

        val statusSubmenu = menu.filterIsInstance<TrayMenuNode.Submenu>().first { it.label == "在线状态" }
        assertTrue(statusSubmenu.enabled)
        val statusRadios = statusSubmenu.children.filterIsInstance<TrayMenuNode.Radio>()
        assertEquals(6, statusRadios.size)
        assertTrue(statusRadios.first { it.label == "离开" }.checked)
        assertFalse(statusRadios.first { it.label == "在线" }.checked)
    }

    @Test
    fun mutedOnlyUnreadRoomsAreHiddenFromTrayMenuAndBadge() {
        val rooms = listOf(
            Room(
                roomId = -2001L,
                roomName = "DND Group",
                unreadCount = 17,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                mention = MentionType.NONE,
                utime = 1000L,
                lastMessage = LastMessage(content = "noisy chat"),
            ),
            Room(
                roomId = -2002L,
                roomName = "Assistant Group",
                unreadCount = 26,
                notifyMode = RoomNotifyMode.GROUP_ASSISTANT,
                mention = MentionType.ALL,
                utime = 2000L,
                lastMessage = LastMessage(content = "@全体成员"),
            ),
            Room(
                roomId = -2003L,
                roomName = "Blocked Group",
                unreadCount = 5,
                notifyMode = RoomNotifyMode.BLOCK,
                mention = MentionType.ME,
                utime = 3000L,
                lastMessage = LastMessage(content = "blocked"),
            ),
            Room(
                roomId = 3001L,
                roomName = "Muted Friend",
                unreadCount = 2,
                notifyMode = RoomNotifyMode.RECEIVE_NO_NOTIFY,
                mention = MentionType.NONE,
                utime = 4000L,
                lastMessage = LastMessage(content = "dm"),
            ),
        )
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = rooms,
            prefs = AppPreferencesState(notificationsEnabled = true, disableAtAll = true),
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.ONLINE,
        )

        assertEquals(0, snapshot.totalUnread)
        assertTrue(snapshot.unreadRooms.isEmpty())
        val menu = DesktopTrayMenuBuilder.buildMenu(snapshot)
        assertNull(menu.filterIsInstance<TrayMenuNode.Item>().firstOrNull { it.label == "全部已读" })
        val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
        assertFalse(tooltip.description.contains("未读消息"))
        assertFalse(tooltip.description.contains("通知优先级"))
    }

    @Test
    fun loggedOutAndNotificationsDisabledMenuOmitsUnreadAndAtAllOption() {
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = null,
            accountUin = null,
            rooms = emptyList(),
            prefs = AppPreferencesState(
                notificationsEnabled = false,
                titleBarMode = WindowTitleBarMode.NATIVE,
            ),
            isBridgeConnected = false,
            onlineStatus = QqOnlineStatus.ONLINE,
        )

        assertEquals("Hikaria 琉光（未登录）", snapshot.accountLabel)
        assertEquals(0, snapshot.totalUnread)
        assertFalse(snapshot.titleBarHidden)

        val menu = DesktopTrayMenuBuilder.buildMenu(snapshot)
        assertNull(menu.filterIsInstance<TrayMenuNode.Item>().firstOrNull { it.label == "全部已读" })

        val notifySubmenu = menu.filterIsInstance<TrayMenuNode.Submenu>().first { it.label == "通知设置" }
        val disableNotif = notifySubmenu.children.filterIsInstance<TrayMenuNode.Checkbox>().first { it.label == "禁用通知" }
        assertTrue(disableNotif.checked)
        assertEquals(TrayAction.SetNotificationsEnabled(true), disableNotif.action)
        assertNull(notifySubmenu.children.filterIsInstance<TrayMenuNode.Checkbox>().firstOrNull { it.label == "禁用全体通知" })

        val statusSubmenu = menu.filterIsInstance<TrayMenuNode.Submenu>().first { it.label == "在线状态" }
        assertFalse(statusSubmenu.enabled)
        val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
        assertTrue(tooltip.description.contains("桌面通知: 已禁用"))
        assertFalse(tooltip.description.contains("通知优先级"))
    }

    @Test
    fun escapeDbusMenuLabelDoublesUnderscores() {
        assertEquals("a__b__c", DesktopTrayMenuBuilder.escapeDbusMenuLabel("a_b_c"))
    }

    @Test
    fun trayIconRendererProducesDistinctUnreadBadgeBytes() {
        val normalImg = TrayIconRenderer.renderIcon(size = 32, hasUnread = false)
        val unreadImg = TrayIconRenderer.renderIcon(size = 32, hasUnread = true)

        val normalBytes = TrayIconRenderer.toArgb32Bytes(normalImg)
        val unreadBytes = TrayIconRenderer.toArgb32Bytes(unreadImg)

        assertEquals(32 * 32 * 4, normalBytes.size)
        assertEquals(32 * 32 * 4, unreadBytes.size)
        assertFalse(normalBytes.contentEquals(unreadBytes))
    }
}
