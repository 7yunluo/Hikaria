// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.data.BridgeEndpointPolicy
import im.yunluo7.hikaria.data.BridgeEndpointStatus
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

    @Test
    fun addReplaceRemoveAndValidateEndpointsPreservePinAndNormalizeUrls() {
        val initial = listOf("http://127.0.0.1:6789")

        // Reject blank, invalid, and duplicate (even with trailing slash or omitted scheme)
        assertTrue(BridgeEndpointPolicy.addEndpoint(initial, "", "   ").isFailure)
        assertTrue(BridgeEndpointPolicy.addEndpoint(initial, "", "http://").isFailure)
        assertTrue(BridgeEndpointPolicy.addEndpoint(initial, "", "127.0.0.1:6789/").isFailure)

        // Add normalizes missing scheme & trailing slash
        val added = BridgeEndpointPolicy.addEndpoint(initial, "", "example.com:8443/").getOrThrow()
        assertEquals(listOf("http://127.0.0.1:6789", "http://example.com:8443"), added.serverUrls)
        assertEquals("http://example.com:8443", added.normalizedTarget)
        assertEquals("", added.pinnedServerUrl)

        // Replace preserves pin on edited URL and rejects collision with another entry
        assertTrue(
            BridgeEndpointPolicy.replaceEndpoint(
                existingUrls = added.serverUrls,
                pinned = "http://example.com:8443",
                oldUrl = "http://example.com:8443",
                rawNewUrl = "http://127.0.0.1:6789/",
            ).isFailure,
        )
        val replaced = BridgeEndpointPolicy.replaceEndpoint(
            existingUrls = added.serverUrls,
            pinned = "http://example.com:8443",
            oldUrl = "http://example.com:8443",
            rawNewUrl = "https://bridge.example.com/",
        ).getOrThrow()
        assertEquals(listOf("http://127.0.0.1:6789", "https://bridge.example.com"), replaced.serverUrls)
        assertEquals("https://bridge.example.com", replaced.pinnedServerUrl)

        // Remove pinned URL falls back to automatic mode; cannot remove last remaining URL
        val removed = BridgeEndpointPolicy.removeEndpoint(
            existingUrls = replaced.serverUrls,
            pinned = replaced.pinnedServerUrl,
            targetUrl = "https://bridge.example.com",
        )
        assertEquals(listOf("http://127.0.0.1:6789"), removed?.serverUrls)
        assertEquals("", removed?.pinnedServerUrl)
        assertEquals(
            null,
            BridgeEndpointPolicy.removeEndpoint(removed!!.serverUrls, "", "http://127.0.0.1:6789"),
        )
    }

    @Test
    fun describeLatencyClassifiesTiersAndHandlesNormalizedKeys() {
        val latencies = mapOf("http://fast:6789" to 42L, "http://mid:6789" to 180L, "http://slow:6789" to 420L)
        val unreachable = setOf("http://dead:6789")

        val fast = BridgeEndpointPolicy.describeLatency("http://fast:6789/", latencies, unreachable, isProbing = false)
        assertEquals(BridgeEndpointStatus.GOOD, fast.status)
        assertEquals("42ms", fast.label)

        val mid = BridgeEndpointPolicy.describeLatency("http://mid:6789", latencies, unreachable, isProbing = false)
        assertEquals(BridgeEndpointStatus.MODERATE, mid.status)
        assertEquals("180ms", mid.label)

        val slow = BridgeEndpointPolicy.describeLatency("http://slow:6789", latencies, unreachable, isProbing = false)
        assertEquals(BridgeEndpointStatus.SLOW, slow.status)
        assertEquals("420ms", slow.label)

        val dead = BridgeEndpointPolicy.describeLatency("http://dead:6789", latencies, unreachable, isProbing = false)
        assertEquals(BridgeEndpointStatus.UNREACHABLE, dead.status)
        assertEquals("不可达", dead.label)

        val probing = BridgeEndpointPolicy.describeLatency("http://new:6789", latencies, unreachable, isProbing = true)
        assertEquals(BridgeEndpointStatus.PROBING, probing.status)
        assertEquals("测速中…", probing.label)

        val unknown = BridgeEndpointPolicy.describeLatency("http://new:6789", latencies, unreachable, isProbing = false)
        assertEquals(BridgeEndpointStatus.UNKNOWN, unknown.status)
        assertEquals("未测速", unknown.label)
    }

    @Test
    fun selectAutoSwitchTargetRespectsPinningHysteresisUnreachableAndAggressiveMode() {
        val wan = "https://wan.example.com"
        val lan = "http://192.168.1.10:6789"
        val endpoints = listOf(wan, lan)

        // Single endpoint, pinned mode, already best, or all unreachable never switch
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(listOf(wan), wan, mapOf(wan to 100L), emptySet()),
        )
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 120L, lan to 5L),
                unreachable = emptySet(),
                pinned = wan,
                aggressive = true,
            ),
        )
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = "$lan/",
                latencies = mapOf(wan to 120L, lan to 5L),
                unreachable = emptySet(),
            ),
        )
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = emptyMap(),
                unreachable = setOf(wan, lan),
            ),
        )

        // Unreachable current endpoint switches immediately even in passive mode
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(lan to 80L),
                unreachable = setOf(wan),
                aggressive = false,
            ),
        )

        // Standard hysteresis: >= 30ms and >= 25% faster
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 120L, lan to 85L),
                unreachable = emptySet(),
                aggressive = false,
            ),
        )
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 200L, lan to 160L),
                unreachable = emptySet(),
                aggressive = false,
            ),
        )

        // Fast-path hysteresis: >= 15ms and >= 2x faster (e.g. WAN 35ms -> LAN 3ms)
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 35L, lan to 3L),
                unreachable = emptySet(),
                aggressive = false,
            ),
        )

        // Minor jitter does not switch in passive mode
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 50L, lan to 40L),
                unreachable = emptySet(),
                aggressive = false,
            ),
        )
        assertEquals(
            null,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 12L, lan to 5L),
                unreachable = emptySet(),
                aggressive = false,
            ),
        )

        // Aggressive mode switches on any strictly lower latency
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = wan,
                latencies = mapOf(wan to 50L, lan to 40L),
                unreachable = emptySet(),
                aggressive = true,
            ),
        )

        // Empty or removed active endpoint picks the best reachable endpoint
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = "",
                latencies = mapOf(wan to 80L, lan to 10L),
                unreachable = emptySet(),
            ),
        )
        assertEquals(
            lan,
            BridgeEndpointPolicy.selectAutoSwitchTarget(
                endpoints = endpoints,
                activeEndpoint = "http://removed.example.com",
                latencies = mapOf(wan to 80L, lan to 10L),
                unreachable = emptySet(),
            ),
        )
    }
}
