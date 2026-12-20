// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.platform.DesktopLoginVerifyBrowser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLoginVerifyBrowserTest {

    @Test
    fun extractChromeVersionParsesBrowserHeaders() {
        assertEquals("134.0.6998.89", DesktopLoginVerifyBrowser.extractChromeVersion("Chrome/134.0.6998.89"))
        assertEquals("134.0.3124.72", DesktopLoginVerifyBrowser.extractChromeVersion("Edg/134.0.3124.72"))
        assertEquals("133.0.6943.53", DesktopLoginVerifyBrowser.extractChromeVersion("Chromium/133.0.6943.53"))
        assertEquals("131.0.0.0", DesktopLoginVerifyBrowser.extractChromeVersion(""))
    }

    @Test
    fun buildUserAgentOverrideParamsMatchesMobileQqMetadata() {
        val params = DesktopLoginVerifyBrowser.buildUserAgentOverrideParams("135.0.7049.42")
        val ua = params.getString("userAgent")
        assertTrue(ua.contains("Chrome/135.0.7049.42"))
        assertTrue(ua.contains("QQ/8.9.50.10650"))
        assertEquals("Linux armv8l", params.getString("platform"))

        val meta = params.getJSONObject("userAgentMetadata")
        assertEquals("Android", meta.getString("platform"))
        assertTrue(meta.getBoolean("mobile"))
        assertEquals("135", meta.getJSONArray("brands").getJSONObject(0).getString("version"))
        assertEquals("135.0.7049.42", meta.getJSONArray("fullVersionList").getJSONObject(0).getString("version"))
    }

    @Test
    fun extractCaptchaCallbackUrlMatchesAllSupportedCdpEvents() {
        val callback = "jsbridge://captcha/onVerifyCAPTCHA?p=%7B%22ticket%22%3A%22t1%22%2C%22randstr%22%3A%22%40abc%22%7D"

        assertEquals(
            callback,
            DesktopLoginVerifyBrowser.extractCaptchaCallbackUrl(
                "Page.frameRequestedNavigation",
                JSONObject().put("url", callback),
            ),
        )
        assertEquals(
            callback,
            DesktopLoginVerifyBrowser.extractCaptchaCallbackUrl(
                "Page.frameNavigated",
                JSONObject().put("frame", JSONObject().put("url", callback)),
            ),
        )
        assertEquals(
            callback,
            DesktopLoginVerifyBrowser.extractCaptchaCallbackUrl(
                "Network.requestWillBeSent",
                JSONObject().put("request", JSONObject().put("url", callback)),
            ),
        )
        assertNull(
            DesktopLoginVerifyBrowser.extractCaptchaCallbackUrl(
                "Network.requestWillBeSent",
                JSONObject().put("request", JSONObject().put("url", "https://ssl.captcha.qq.com/cap")),
            ),
        )
    }
}
