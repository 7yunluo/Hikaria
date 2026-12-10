// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.BridgeEndpointPolicy
import im.yunluo7.hikaria.model.BridgeConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeEndpointPolicyTest {

    @Test
    fun orderSortsReachableByLatencyThenKeepsUnknownBeforeUnreachable() {
        val endpoints = listOf("http://a", "http://b", "http://c", "http://d")
        val ordered = BridgeEndpointPolicy.order(
            endpoints = endpoints,
            latencies = mapOf("http://c" to 30L, "http://b" to 120L),
            unreachable = setOf("http://a"),
        )
        assertEquals(listOf("http://c", "http://b", "http://d", "http://a"), ordered)
    }

    @Test
    fun orderKeepsConfiguredOrderWhenNothingIsMeasured() {
        val endpoints = listOf("http://a", "http://b", "http://c")
        assertEquals(endpoints, BridgeEndpointPolicy.order(endpoints, emptyMap(), emptySet()))
    }

    @Test
    fun orderPutsPinnedEndpointFirstAndFallsBackToTheRest() {
        val endpoints = listOf("http://a", "http://b", "http://c")
        val latencies = mapOf("http://b" to 20L, "http://c" to 40L)
        val ordered = BridgeEndpointPolicy.order(endpoints, latencies, emptySet(), pinned = "http://c")
        assertEquals(listOf("http://c", "http://b", "http://a"), ordered)
    }

    @Test
    fun orderIgnoresPinnedEndpointThatIsNotConfigured() {
        val endpoints = listOf("http://a", "http://b")
        val ordered = BridgeEndpointPolicy.order(endpoints, mapOf("http://b" to 10L), emptySet(), pinned = "http://z")
        assertEquals(listOf("http://b", "http://a"), ordered)
    }

    @Test
    fun orderDropsBlankAndDuplicateEndpoints() {
        val ordered = BridgeEndpointPolicy.order(
            endpoints = listOf(" http://a ", "", "http://a", "http://b"),
            latencies = emptyMap(),
            unreachable = emptySet(),
        )
        assertEquals(listOf("http://a", "http://b"), ordered)
    }

    @Test
    fun codecRoundTripsAndToleratesBrokenInput() {
        val urls = listOf("http://a", "http://b")
        assertEquals(urls, BridgeEndpointPolicy.decodeUrls(BridgeEndpointPolicy.encodeUrls(urls)))
        assertEquals(emptyList<String>(), BridgeEndpointPolicy.decodeUrls(null))
        assertEquals(emptyList<String>(), BridgeEndpointPolicy.decodeUrls("not json"))
        assertEquals(listOf("http://a"), BridgeEndpointPolicy.decodeUrls("""["http://a","http://a"," "]"""))
    }

    @Test
    fun bridgeConfigExposesAllEndpointsAndAutoSelection() {
        val auto = BridgeConfig(serverUrl = "http://a", extraServerUrls = listOf("http://b", " http://a ", ""))
        assertEquals(listOf("http://a", "http://b"), auto.serverUrls)
        assertTrue(auto.autoSelectEndpoint)

        val pinned = auto.copy(pinnedServerUrl = "http://b")
        assertFalse(pinned.autoSelectEndpoint)

        val stale = auto.copy(pinnedServerUrl = "http://gone")
        assertTrue(stale.autoSelectEndpoint)

        assertEquals(listOf(BridgeConfig.DEFAULT_BRIDGE_URL), BridgeConfig(serverUrl = " ").serverUrls)
    }
}
