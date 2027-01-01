// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class GroupFilesDialogTimeTest {
    private val shanghaiZone: ZoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun `formats parsed group file entries without double multiplying epoch millis`() {
        val raw = JSONArray(
            """
            [
              {
                "fid": "f-sec",
                "pid": "/",
                "name": "pkg-1.6.3-1-x86_64.pkg.tar.zst",
                "is_dir": 0,
                "size": 1024,
                "create_time": 1797720948,
                "user_id": 300446,
                "user_name": "Tester(300446)"
              },
              {
                "fid": "f-ms",
                "pid": "/",
                "name": "pkg-2.0.2-1-x86_64.pkg.tar.zst",
                "is_dir": false,
                "size": 2048,
                "create_time": 1797720948000,
                "modify_time": 1798533878000,
                "user_id": 300446,
                "user_name": "Tester(300446)"
              }
            ]
            """.trimIndent(),
        )
        val parsed = BridgeJsonMapper.parseGfsEntries(raw).associateBy { it.fid }

        assertEquals(
            "2026-12-20 06:55",
            formatGfsEntryDateText(parsed.getValue("f-sec"), shanghaiZone),
        )
        assertEquals(
            "2026-12-29 16:44",
            formatGfsEntryDateText(parsed.getValue("f-ms"), shanghaiZone),
        )
    }

    @Test
    fun `prefers modifyTime falls back to createTime and handles zero or seconds input`() {
        val withBoth = GfsEntry(
            fid = "1",
            name = "a.bin",
            createTime = 1797720948000L,
            modifyTime = 1798533878000L,
        )
        assertEquals("2026-12-29 16:44", formatGfsEntryDateText(withBoth, shanghaiZone))

        val createOnly = GfsEntry(
            fid = "2",
            name = "b.bin",
            createTime = 1797720948000L,
            modifyTime = 0L,
        )
        assertEquals("2026-12-20 06:55", formatGfsEntryDateText(createOnly, shanghaiZone))

        val rawSeconds = GfsEntry(
            fid = "3",
            name = "c.bin",
            createTime = 1797720948L,
            modifyTime = 0L,
        )
        assertEquals("2026-12-20 06:55", formatGfsEntryDateText(rawSeconds, shanghaiZone))

        val missing = GfsEntry(
            fid = "4",
            name = "d.bin",
            createTime = 0L,
            modifyTime = 0L,
        )
        assertEquals("", formatGfsEntryDateText(missing, shanghaiZone))
    }
}
