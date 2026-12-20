// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.model.SmsVerifyChallenge
import im.yunluo7.hikaria.protocol.LoginVerifyQrClient
import im.yunluo7.hikaria.ui.components.QrCodeEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoginVerifyQrClientTest {

    @Test
    fun qrCodeEncoderEncodesLongNtVerifyUrl() {
        val longUrl = "https://accounts.qq.com/safe/verify?uin=123456789&sig=" +
            "a1b2c3d4e5f6".repeat(20) + "&is_nt=1&scene=login_verify"
        val matrix = QrCodeEncoder.encode(longUrl)
        assertNotNull(matrix)
        assertTrue(matrix.size >= 21)
        var darkCount = 0
        var lightCount = 0
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix[x, y]) darkCount++ else lightCount++
            }
        }
        assertTrue(darkCount > 0)
        assertTrue(lightCount > 0)
        assertNull(QrCodeEncoder.encode("   "))
    }

    @Test
    fun buildQqWebViewUserAgentPreservesRealWebViewVersion() {
        val realUa =
            "Mozilla/5.0 (Linux; Android 15; Xiaomi 15 Build/AQ3A; wv) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Version/4.0 Chrome/135.0.7049.38 Mobile Safari/537.36"
        val built = LoginVerifyQrClient.buildQqWebViewUserAgent(realUa)
        assertEquals("$realUa QQ/8.9.50.10650", built)

        val alreadyHasQq = "$realUa QQ/9.2.0.28325"
        assertEquals(alreadyHasQq, LoginVerifyQrClient.buildQqWebViewUserAgent(alreadyHasQq))

        val fallback = LoginVerifyQrClient.buildQqWebViewUserAgent("")
        assertTrue(fallback.contains("QQ/8.9.50.10650"))
    }

    @Test
    fun parseGuaranteeLoginInfoExtractsSigAndUin() {
        val url = "https://accounts.qq.com/safe/verify?uin=10001&amp;sig=abc%2B123%3D"
        val info = LoginVerifyQrClient.parseGuaranteeLoginInfo(url)
        assertEquals("10001", info.uin)
        assertEquals("abc+123=", info.sig)

        val fallbackInfo = LoginVerifyQrClient.parseGuaranteeLoginInfo(
            verifyUrl = "https://accounts.qq.com/safe/verify?login_sig=xyz_sig",
            fallbackUin = "20002",
        )
        assertEquals("20002", fallbackInfo.uin)
        assertEquals("xyz_sig", fallbackInfo.sig)

        assertFailsWith<IllegalArgumentException> {
            LoginVerifyQrClient.parseGuaranteeLoginInfo("https://accounts.qq.com/safe/verify?uin=10001")
        }
    }

    @Test
    fun buildGuaranteeQrUrlHandlesFullAndRelativeTokens() {
        assertEquals(
            "https://accounts.qq.com/safe/scanresult?token=1",
            LoginVerifyQrClient.buildGuaranteeQrUrl("https://accounts.qq.com/safe/scanresult?token=1", "10001"),
        )
        val wrapped = LoginVerifyQrClient.buildGuaranteeQrUrl("raw_token_value", "10001")
        assertTrue(wrapped.startsWith("https://accounts.qq.com/safe/scanresult?"))
        assertTrue(wrapped.contains("str_url=raw_token_value"))
        assertTrue(wrapped.contains("uin=10001"))
    }

    @Test
    fun buildDeviceInfoInjectionScriptValidatesJson() {
        val script = LoginVerifyQrClient.buildDeviceInfoInjectionScript("""{"guid":"abcd","subappid":"537303091"}""")
        assertTrue(script.contains("window.__INITIAL_STATE__.deviceInfo = info;"))
        assertTrue(script.contains("537303091"))
        assertEquals("", LoginVerifyQrClient.buildDeviceInfoInjectionScript("not-json"))
    }

    @Test
    fun smsVerifyChallengeDetectsNtVerifyWithEitherQueryDelimiter() {
        assertTrue(SmsVerifyChallenge(url = "https://accounts.qq.com/safe/verify?uin=1&is_nt=1").isNtVerify)
        assertTrue(SmsVerifyChallenge(url = "https://accounts.qq.com/safe/verify?is_nt=1&uin=1").isNtVerify)
        assertFalse(SmsVerifyChallenge(url = "https://accounts.qq.com/safe/verify?uin=1").isNtVerify)
    }
}
