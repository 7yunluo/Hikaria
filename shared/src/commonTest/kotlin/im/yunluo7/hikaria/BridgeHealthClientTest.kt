// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.BridgeHealthClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeHealthClientTest {

    @Test
    fun normalizeServerUrlHandlesVariousInputs() {
        assertNull(BridgeHealthClient.normalizeServerUrl("   "))
        assertNull(BridgeHealthClient.normalizeServerUrl("http://"))
        assertNull(BridgeHealthClient.normalizeServerUrl("https:///"))
        assertNull(BridgeHealthClient.normalizeServerUrl("http://my host:6789"))
        assertNull(BridgeHealthClient.normalizeServerUrl("http://host:badport"))
        assertEquals("http://10.0.0.2:6789", BridgeHealthClient.normalizeServerUrl("10.0.0.2:6789/"))
        assertEquals("http://10.0.0.2:6789", BridgeHealthClient.normalizeServerUrl("http://10.0.0.2:6789/ping"))
        assertEquals("https://bridge.example.com", BridgeHealthClient.normalizeServerUrl("https://bridge.example.com///"))
        assertEquals("http://127.0.0.1:6789", BridgeHealthClient.normalizeServerUrl("ws://127.0.0.1:6789/socket.io/"))
        assertEquals("https://bridge.example.com/sub", BridgeHealthClient.normalizeServerUrl("wss://bridge.example.com/sub/socket.io/"))
        assertEquals("https://bridge.example.com/sub", BridgeHealthClient.normalizeServerUrl("https://bridge.example.com/sub/ping/"))
        assertEquals("http://[::1]:6789/bridge", BridgeHealthClient.normalizeServerUrl("http://[::1]:6789/bridge/"))
    }

    @Test
    fun isPongResponseValidatesExpectedBridgeJson() {
        assertTrue(BridgeHealthClient.isPongResponse("""{"code":"200","status":"success","data":"pong"}"""))
        assertFalse(BridgeHealthClient.isPongResponse("""{"code":"500","status":"error","data":"fail"}"""))
        assertFalse(BridgeHealthClient.isPongResponse("ok"))
    }

    @Test
    fun isLocalAddressDetectsPrivateNetworks() {
        assertTrue(BridgeHealthClient.isLocalAddress("http://10.0.0.2:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://192.168.1.100:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://172.16.0.10:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://169.254.1.2:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://127.0.0.1:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://localhost:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://[::1]:6789"))
        assertTrue(BridgeHealthClient.isLocalAddress("http://nas.local:6789"))
        assertFalse(BridgeHealthClient.isLocalAddress("https://bridge.example.com"))
        assertFalse(BridgeHealthClient.isLocalAddress("http://172.32.0.1:6789"))
    }

    @Test
    fun loopbackAddressesAreExemptFromLocalNetworkPermission() {
        assertTrue(BridgeHealthClient.isLoopbackAddress("http://127.0.0.1:6789"))
        assertTrue(BridgeHealthClient.isLoopbackAddress("http://127.0.1.1:6789"))
        assertTrue(BridgeHealthClient.isLoopbackAddress("http://localhost:6789"))
        assertTrue(BridgeHealthClient.isLoopbackAddress("http://localhost.:6789"))
        assertTrue(BridgeHealthClient.isLoopbackAddress("http://[::1]:6789"))
        assertFalse(BridgeHealthClient.isLoopbackAddress("http://192.168.1.100:6789"))
        assertFalse(BridgeHealthClient.isLoopbackAddress("http://10.0.2.2:6789"))

        assertFalse(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://127.0.0.1:6789"))
        assertFalse(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://localhost:6789"))
        assertFalse(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://[::1]:6789"))
        assertFalse(BridgeHealthClient.requiresLocalNetworkPermissionAddress("https://bridge.example.com"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://192.168.1.100:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://10.0.0.2:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://172.16.0.10:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://169.254.1.2:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://nas.local:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://[fd00::1]:6789"))
        assertTrue(BridgeHealthClient.requiresLocalNetworkPermissionAddress("http://[fe80::1]:6789"))
    }
}
