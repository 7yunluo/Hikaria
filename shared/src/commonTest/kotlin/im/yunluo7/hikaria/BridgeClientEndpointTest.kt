// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.protocol.BridgeClient
import im.yunluo7.hikaria.protocol.BridgeSocketEndpoint
import io.socket.engineio.client.EngineIOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class BridgeClientEndpointTest {

    @Test
    fun resolveSocketEndpointSplitsOriginAndSubpath() {
        assertEquals(
            BridgeSocketEndpoint(origin = "http://127.0.0.1:6789", socketPath = "/socket.io/"),
            BridgeClient.resolveSocketEndpoint("http://127.0.0.1:6789"),
        )
        assertEquals(
            BridgeSocketEndpoint(origin = "https://example.com", socketPath = "/socket.io/"),
            BridgeClient.resolveSocketEndpoint("https://example.com"),
        )
        assertEquals(
            BridgeSocketEndpoint(origin = "https://example.com", socketPath = "/bridge/socket.io/"),
            BridgeClient.resolveSocketEndpoint("https://example.com/bridge"),
        )
        assertEquals(
            BridgeSocketEndpoint(origin = "https://example.com:8443", socketPath = "/a/b/socket.io/"),
            BridgeClient.resolveSocketEndpoint("https://example.com:8443/a/b"),
        )
        assertEquals(
            BridgeSocketEndpoint(origin = "http://[::1]:6789", socketPath = "/bridge/socket.io/"),
            BridgeClient.resolveSocketEndpoint("http://[::1]:6789/bridge"),
        )
        assertNull(BridgeClient.resolveSocketEndpoint("not-a-url"))
    }

    @Test
    fun formatConnectErrorUnwrapsRootCauses() {
        assertEquals("无法连接到 Bifröst", BridgeClient.formatConnectError(null))

        val dnsErr = EngineIOException("xhr poll error", UnknownHostException("bridge.invalid"))
        assertTrue(BridgeClient.formatConnectError(dnsErr).contains("域名解析失败"))

        val tlsErr = EngineIOException("websocket error", SSLHandshakeException("PKIX path building failed"))
        assertTrue(BridgeClient.formatConnectError(tlsErr).contains("TLS"))

        val refusedErr = EngineIOException("xhr poll error", ConnectException("Connection refused"))
        assertTrue(BridgeClient.formatConnectError(refusedErr).contains("连接被拒绝"))

        val timeoutErr = EngineIOException("xhr poll error", SocketTimeoutException("timeout"))
        assertTrue(BridgeClient.formatConnectError(timeoutErr).contains("连接超时"))

        val codedErr = EngineIOException("server error").apply { code = "transport error" }
        val formatted = BridgeClient.formatConnectError(codedErr)
        assertTrue(formatted.contains("server error"))
        assertTrue(formatted.contains("transport error"))
    }
}
