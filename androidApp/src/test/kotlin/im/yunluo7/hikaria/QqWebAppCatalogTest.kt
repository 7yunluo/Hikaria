// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QqWebAppCatalogTest {

    @Test
    fun buildsExactUrlsAndCookieDomainsMatchingIcalinguaPlusPlus() {
        val essence = QqWebAppCatalog.groupEssence(-123456L)
        assertEquals("https://qun.qq.com/essence/index?gc=123456", essence.url)
        assertEquals("qun.qq.com", essence.cookieDomain)
        assertNull(essence.userAgent)

        val album = QqWebAppCatalog.groupAlbum(-123456L)
        assertEquals("https://h5.qzone.qq.com/groupphoto/album?inqq=1&groupId=123456", album.url)
        assertEquals("qzone.qq.com", album.cookieDomain)

        val honor = QqWebAppCatalog.groupHonor(123456L)
        assertEquals("https://qun.qq.com/interactive/qunhonor?gc=123456", honor.url)
        assertEquals("qun.qq.com", honor.cookieDomain)

        val activeData = QqWebAppCatalog.groupActiveData(-123456L)
        assertEquals("https://qun.qq.com/m/qun/activedata/active.html?gc=123456", activeData.url)
        assertEquals("qun.qq.com", activeData.cookieDomain)

        val lucky = QqWebAppCatalog.groupLuckyWord(-123456L)
        assertEquals("https://qun.qq.com/v2/luckyword/index?qunid=123456", lucky.url)
        assertEquals("qun.qq.com", lucky.cookieDomain)

        val homework = QqWebAppCatalog.groupHomework(-123456L)
        assertEquals("https://qun.qq.com/homework/p/features/#?gid=123456", homework.url)
        assertEquals("qun.qq.com", homework.cookieDomain)
        assertEquals(QqWebAppCatalog.QQ_WEB_USER_AGENT, homework.userAgent)

        val qzone = QqWebAppCatalog.qzoneUser(987654L)
        assertEquals("https://user.qzone.qq.com/987654", qzone.url)
        assertEquals("qzone.qq.com", qzone.cookieDomain)
    }
}
