// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.BridgeProtocolCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BridgeProtocolCatalogTest {
    @Test
    fun resolvesKnownAndCustomProtocols() {
        val pad9350 = BridgeProtocolCatalog.resolveSelection(66)
        assertEquals("android_pad", pad9350.category.id)
        assertEquals("9.3.50", pad9350.option?.label)
        assertEquals("Android Pad 9.3.50", BridgeProtocolCatalog.describeProtocol(66))
        assertTrue(BridgeProtocolCatalog.likelyNeedsSignApi(66))

        val phone9350 = BridgeProtocolCatalog.resolveSelection(65)
        assertEquals("android_phone", phone9350.category.id)
        assertEquals("9.3.50", phone9350.option?.label)

        val pad920 = BridgeProtocolCatalog.resolveSelection(64)
        assertEquals("android_pad", pad920.category.id)
        assertFalse(BridgeProtocolCatalog.likelyNeedsSignApi(64))

        val customApk = BridgeProtocolCatalog.resolveSelection(-1)
        assertEquals("custom", customApk.category.id)
        assertEquals(-1, customApk.option?.code)
        assertEquals("自定义 APK (-1)", BridgeProtocolCatalog.describeProtocol(-1))

        val futureCode = BridgeProtocolCatalog.resolveSelection(99)
        assertEquals("custom", futureCode.category.id)
        assertNull(futureCode.option)
        assertEquals("自定义协议号 (99)", BridgeProtocolCatalog.describeProtocol(99))
    }

    @Test
    fun validatesApkInfoJson() {
        assertNull(BridgeProtocolCatalog.validateApkInfoJson(""))
        assertNull(BridgeProtocolCatalog.validateApkInfoJson("""{"version":"9.3.50"}"""))
        assertNotNull(BridgeProtocolCatalog.validateApkInfoJson("{invalid"))
    }
}
