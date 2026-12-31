// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.platform.MENUITEMINFOW
import im.yunluo7.hikaria.platform.MFS_CHECKED
import im.yunluo7.hikaria.platform.MFS_DEFAULT
import im.yunluo7.hikaria.platform.MFS_DISABLED
import im.yunluo7.hikaria.platform.MFS_ENABLED
import im.yunluo7.hikaria.platform.MFT_RADIOCHECK
import im.yunluo7.hikaria.platform.MFT_SEPARATOR
import im.yunluo7.hikaria.platform.MIIM_SUBMENU
import im.yunluo7.hikaria.platform.NIIF_INFO
import im.yunluo7.hikaria.platform.NIIF_LARGE_ICON
import im.yunluo7.hikaria.platform.NIIF_USER
import im.yunluo7.hikaria.platform.NOTIFYICONDATAW
import im.yunluo7.hikaria.platform.TPM_BOTTOMALIGN
import im.yunluo7.hikaria.platform.TPM_LEFTALIGN
import im.yunluo7.hikaria.platform.TPM_NONOTIFY
import im.yunluo7.hikaria.platform.TPM_RETURNCMD
import im.yunluo7.hikaria.platform.TPM_RIGHTALIGN
import im.yunluo7.hikaria.platform.TPM_RIGHTBUTTON
import im.yunluo7.hikaria.platform.TPM_TOPALIGN
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.platform.Win32MenuItemSpec
import im.yunluo7.hikaria.platform.buildWin32MenuSpecs
import im.yunluo7.hikaria.platform.copyToFixedWCharBuffer
import im.yunluo7.hikaria.platform.escapeWin32MenuLabel
import im.yunluo7.hikaria.platform.formatWin32Tooltip
import im.yunluo7.hikaria.platform.resolveBalloonInfoFlags
import im.yunluo7.hikaria.platform.resolveNotificationClickAction
import im.yunluo7.hikaria.platform.resolvePopupAlignmentFlags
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

        // includeMutedInUnread only affects in-app stats; tray must stay notification-only
        val withIncludeMuted = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = rooms,
            prefs = prefs.copy(includeMutedInUnread = true),
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.AWAY,
        )
        assertEquals(8, withIncludeMuted.totalUnread)
        assertEquals(listOf(-1007L, -1002L, -1001L), withIncludeMuted.unreadRooms.map { it.roomId })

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
        assertEquals("重启", labels[labels.size - 2])
        assertEquals("退出", labels.last())
        val restartNode = menu.filterIsInstance<TrayMenuNode.Item>().first { it.label == "重启" }
        assertEquals(TrayAction.Restart, restartNode.action)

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

        val emptyPriorityMenu = DesktopTrayMenuBuilder.buildMenu(
            DesktopTrayMenuBuilder.buildSnapshot(
                accountNick = "北原七七",
                accountUin = 762300446L,
                rooms = emptyList(),
                prefs = AppPreferencesState(notificationsEnabled = false),
                isBridgeConnected = true,
                onlineStatus = QqOnlineStatus.ONLINE,
                notificationMode = NotificationMode.PRIORITY,
            ),
        )
        val restartItemWithUnread = menu.filterIsInstance<TrayMenuNode.Item>().first { it.label == "重启" }
        val quitItemWithUnread = menu.filterIsInstance<TrayMenuNode.Item>().first { it.label == "退出" }
        val restartItemEmpty = emptyPriorityMenu.filterIsInstance<TrayMenuNode.Item>().first { it.label == "重启" }
        val quitItemEmpty = emptyPriorityMenu.filterIsInstance<TrayMenuNode.Item>().first { it.label == "退出" }
        assertEquals(restartItemWithUnread.id, restartItemEmpty.id)
        assertEquals(quitItemWithUnread.id, quitItemEmpty.id)
        assertTrue(restartItemEmpty.id != quitItemEmpty.id)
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

    @Test
    fun win32MenuLabelEscapingAndFixedWCharBuffer() {
        assertEquals("A&&B 设置", escapeWin32MenuLabel("A&B 设置"))
        assertEquals("退出", escapeWin32MenuLabel("退出"))

        val buffer = CharArray(8) { 'x' }
        copyToFixedWCharBuffer("中文托盘", buffer)
        assertEquals("中文托盘", String(buffer, 0, 4))
        assertTrue((4 until 8).all { buffer[it] == '\u0000' })

        copyToFixedWCharBuffer("一二三四五六七八九十", buffer)
        assertEquals("一二三四五六七", String(buffer, 0, 7))
        assertEquals('\u0000', buffer[7])
    }

    @Test
    fun win32TooltipFormatsAndTruncatesTo127Chars() {
        val normal = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = emptyList(),
            prefs = AppPreferencesState(),
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.ONLINE,
        )
        val normalText = formatWin32Tooltip(normal)
        assertTrue(normalText.startsWith("Hikaria 琉光\n"))
        assertTrue(normalText.length <= 127)

        val longSnapshot = normal.copy(accountLabel = "很长的昵称".repeat(60))
        val longText = formatWin32Tooltip(longSnapshot)
        assertEquals(127, longText.length)
        assertTrue(longText.endsWith("…"))
    }

    @Test
    fun win32PopupAlignmentFollowsCursorHalfAndDropDirection() {
        val common = TPM_RIGHTBUTTON or TPM_NONOTIFY or TPM_RETURNCMD
        assertEquals(
            TPM_BOTTOMALIGN or TPM_LEFTALIGN or common,
            resolvePopupAlignmentFlags(cursorY = 1050, monitorTop = 0, monitorBottom = 1080, rightDropAlignment = false),
        )
        assertEquals(
            TPM_TOPALIGN or TPM_LEFTALIGN or common,
            resolvePopupAlignmentFlags(cursorY = 10, monitorTop = 0, monitorBottom = 1080, rightDropAlignment = false),
        )
        assertEquals(
            TPM_BOTTOMALIGN or TPM_RIGHTALIGN or common,
            resolvePopupAlignmentFlags(cursorY = 1050, monitorTop = 0, monitorBottom = 1080, rightDropAlignment = true),
        )
    }

    @Test
    fun win32MenuSpecsMapAllNodeTypesAndRadioFlags() {
        val rooms = listOf(
            Room(
                roomId = -1001L,
                roomName = "A&B",
                unreadCount = 2,
                utime = 1000L,
                lastMessage = LastMessage(content = "hello"),
            ),
        )
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "北原七七",
            accountUin = 762300446L,
            rooms = rooms,
            prefs = AppPreferencesState(
                notificationsEnabled = true,
                disableAtAll = true,
                titleBarMode = WindowTitleBarMode.HOVER_CAPSULE,
            ),
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.AWAY,
        )
        val result = buildWin32MenuSpecs(DesktopTrayMenuBuilder.buildMenu(snapshot))
        val top = result.items

        fun find(label: String, list: List<Win32MenuItemSpec> = top): Win32MenuItemSpec =
            list.first { it.label == label }

        val header = top.first()
        assertEquals("北原七七 (762300446)", header.label)
        assertEquals(MFS_DISABLED, header.fState and MFS_DISABLED)
        assertFalse(header.id in result.actions)

        val open = find("打开")
        assertTrue(open.fState and MFS_DEFAULT != 0)
        assertEquals(TrayAction.ShowWindow, result.actions[open.id])

        val roomItem = find("A&&B (2)")
        assertEquals(MFS_ENABLED, roomItem.fState and MFS_DISABLED)
        assertEquals(TrayAction.OpenRoom(-1001L), result.actions[roomItem.id])
        val preview = find("hello")
        assertEquals(MFS_DISABLED, preview.fState and MFS_DISABLED)
        assertFalse(preview.id in result.actions)

        val titleBar = find("隐藏标题栏")
        assertTrue(titleBar.fState and MFS_CHECKED != 0)
        assertEquals(0, titleBar.fType and MFT_RADIOCHECK)
        assertEquals(TrayAction.SetTitleBarHidden(false), result.actions[titleBar.id])

        val notifySubmenu = find("通知设置")
        assertTrue(notifySubmenu.fMask and MIIM_SUBMENU != 0)
        assertEquals(MFS_ENABLED, notifySubmenu.fState and MFS_DISABLED)
        val disableNotif = find("禁用通知", notifySubmenu.children)
        assertEquals(0, disableNotif.fState and MFS_CHECKED)
        assertEquals(0, disableNotif.fType and MFT_RADIOCHECK)
        val disableAtAll = find("禁用全体通知", notifySubmenu.children)
        assertTrue(disableAtAll.fState and MFS_CHECKED != 0)

        val statusSubmenu = find("在线状态")
        assertEquals(6, statusSubmenu.children.size)
        assertTrue(statusSubmenu.children.all { it.fType and MFT_RADIOCHECK != 0 })
        assertTrue(find("离开", statusSubmenu.children).fState and MFS_CHECKED != 0)
        assertEquals(0, find("在线", statusSubmenu.children).fState and MFS_CHECKED)

        val separators = top.filter { it.fType == MFT_SEPARATOR }
        assertTrue(separators.size >= 2)
        assertTrue(separators.all { it.label == null && it.id !in result.actions })

        assertEquals(TrayAction.Restart, result.actions[find("重启").id])
        assertEquals(TrayAction.Quit, result.actions[find("退出").id])

        val loggedOut = buildWin32MenuSpecs(
            DesktopTrayMenuBuilder.buildMenu(
                DesktopTrayMenuBuilder.buildSnapshot(
                    accountNick = null,
                    accountUin = null,
                    rooms = emptyList(),
                    prefs = AppPreferencesState(),
                    isBridgeConnected = false,
                    onlineStatus = QqOnlineStatus.ONLINE,
                ),
            ),
        )
        val offlineStatus = loggedOut.items.first { it.label == "在线状态" }
        assertEquals(MFS_DISABLED, offlineStatus.fState and MFS_DISABLED)
        assertTrue(offlineStatus.children.all { it.fState and MFS_DISABLED == MFS_DISABLED && it.id !in loggedOut.actions })
    }

    @Test
    fun win32JnaStructSizesMatchNativeAbi() {
        val is64 = com.sun.jna.Native.POINTER_SIZE == 8
        // char[] 在 JNA 中按 wchar_t 计宽：Windows 为 2 字节，Linux 为 4 字节。
        // NOTIFYICONDATAW 共有 128 + 256 + 64 = 448 个宽字符，Windows 上应为 976 / 956 字节。
        val wcharExtra = 448 * (com.sun.jna.Native.WCHAR_SIZE - 2)
        assertEquals((if (is64) 976 else 956) + wcharExtra, NOTIFYICONDATAW().size())
        assertEquals(if (is64) 80 else 48, MENUITEMINFOW().size())
        assertEquals(NOTIFYICONDATAW().size(), NOTIFYICONDATAW().cbSize)
        assertEquals(MENUITEMINFOW().size(), MENUITEMINFOW().cbSize)
    }

    @Test
    fun win32NotificationClickOpensRoomWhenRoomIdPresent() {
        assertEquals(TrayAction.ShowWindow, resolveNotificationClickAction(0L))
        assertEquals(TrayAction.OpenRoom(-1001L), resolveNotificationClickAction(-1001L))
        assertEquals(TrayAction.OpenRoom(123456L), resolveNotificationClickAction(123456L))
    }

    @Test
    fun win32BalloonFlagsAndCircularAvatarRenderer() {
        assertEquals(NIIF_USER or NIIF_LARGE_ICON, resolveBalloonInfoFlags(true))
        assertEquals(NIIF_INFO, resolveBalloonInfoFlags(false))

        val fallback = TrayIconRenderer.renderNotificationAvatarIcon(null, size = 64)
        assertEquals(64, fallback.width)
        assertEquals(64, fallback.height)

        val tmpFile = java.io.File.createTempFile("hikaria_avatar_test_", ".png")
        try {
            val src = java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g = src.createGraphics()
            g.color = java.awt.Color(0x1D, 0x9B, 0xF0, 0xFF)
            g.fillRect(0, 0, 40, 40)
            g.dispose()
            javax.imageio.ImageIO.write(src, "png", tmpFile)

            val rendered = TrayIconRenderer.renderNotificationAvatarIcon(tmpFile.absolutePath, size = 64)
            assertEquals(64, rendered.width)
            assertEquals(64, rendered.height)
            // Corner pixel outside circle clip must be transparent
            val cornerAlpha = (rendered.getRGB(0, 0) ushr 24) and 0xFF
            assertEquals(0, cornerAlpha)
            // Center pixel must be opaque blue
            val centerArgb = rendered.getRGB(32, 32)
            assertEquals(0xFF, (centerArgb ushr 24) and 0xFF)
            assertEquals(0x1D, (centerArgb ushr 16) and 0xFF)
            assertEquals(0x9B, (centerArgb ushr 8) and 0xFF)
            assertEquals(0xF0, centerArgb and 0xFF)
        } finally {
            tmpFile.delete()
        }
    }
}
