// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.LiuliContextMenuItem
import im.yunluo7.hikaria.ui.components.resolveDefaultContextMenuIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Cut
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.SelectAll

class DesktopContextMenuTest {

    @Test
    fun liuliContextMenuItemPreservesMetadataAndInvokesCallback() {
        var clicked = false
        val item = LiuliContextMenuItem(
            label = "删除",
            icon = MiuixIcons.Delete,
            isDanger = true,
            isSelected = true,
            dividerBefore = true,
            onClick = { clicked = true },
        )

        assertEquals("删除", item.label)
        assertEquals(MiuixIcons.Delete, item.icon)
        assertTrue(item.isDanger)
        assertTrue(item.isSelected)
        assertTrue(item.dividerBefore)

        item.onClick()
        assertTrue(clicked)
    }

    @Test
    fun resolveDefaultContextMenuIconMapsStandardTextActions() {
        assertEquals(MiuixIcons.Cut, resolveDefaultContextMenuIcon("Cut"))
        assertEquals(MiuixIcons.Cut, resolveDefaultContextMenuIcon("  剪切 "))
        assertEquals(MiuixIcons.Cut, resolveDefaultContextMenuIcon("剪贴"))
        assertEquals(MiuixIcons.Copy, resolveDefaultContextMenuIcon("Copy"))
        assertEquals(MiuixIcons.Copy, resolveDefaultContextMenuIcon("复制"))
        assertEquals(MiuixIcons.Paste, resolveDefaultContextMenuIcon("Paste"))
        assertEquals(MiuixIcons.Paste, resolveDefaultContextMenuIcon("粘贴"))
        assertEquals(MiuixIcons.SelectAll, resolveDefaultContextMenuIcon("Select All"))
        assertEquals(MiuixIcons.SelectAll, resolveDefaultContextMenuIcon("全选"))
        assertNull(resolveDefaultContextMenuIcon("未知操作"))
    }
}
