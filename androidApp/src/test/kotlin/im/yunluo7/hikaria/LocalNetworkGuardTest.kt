// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import im.yunluo7.hikaria.ui.components.LocalNetworkPermissionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkGuardTest {

    @Test
    fun android16AndLowerNeverRequireAccessLocalNetworkPermission() {
        for (sdk in listOf(31, 33, 34, 35, 36)) {
            assertFalse(
                "SDK $sdk should not enforce ACCESS_LOCAL_NETWORK",
                LocalNetworkPermissionPolicy.isRuntimePermissionRequiredByOs(
                    sdkInt = sdk,
                    isDangerousRuntimePermission = true,
                ),
            )
            assertFalse(
                "SDK $sdk should not block LAN Bifröst",
                LocalNetworkPermissionPolicy.needsPermissionForUrl(
                    sdkInt = sdk,
                    isDangerousRuntimePermission = true,
                    serverUrl = "http://192.168.1.10:6789",
                    hasPermission = false,
                ),
            )
        }
    }

    @Test
    fun android17RequiresRuntimePermissionOnlyWhenSystemDefinesItAsDangerous() {
        assertTrue(
            LocalNetworkPermissionPolicy.isRuntimePermissionRequiredByOs(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.isRuntimePermissionRequiredByOs(
                sdkInt = 37,
                isDangerousRuntimePermission = false,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = false,
                serverUrl = "http://192.168.1.10:6789",
                hasPermission = false,
            ),
        )
    }

    @Test
    fun android17PermissionAppliesOnlyToNonLoopbackLanAddresses() {
        assertTrue(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://192.168.1.10:6789",
                hasPermission = false,
            ),
        )
        assertTrue(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://10.0.0.8:6789",
                hasPermission = false,
            ),
        )
        assertTrue(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://nas.local:6789",
                hasPermission = false,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://192.168.1.10:6789",
                hasPermission = true,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://127.0.0.1:6789",
                hasPermission = false,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://localhost:6789",
                hasPermission = false,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "http://[::1]:6789",
                hasPermission = false,
            ),
        )
        assertFalse(
            LocalNetworkPermissionPolicy.needsPermissionForUrl(
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                serverUrl = "https://bridge.example.com",
                hasPermission = false,
            ),
        )
    }

    @Test
    fun filterPermittedEndpointsKeepsPublicAndLoopbackWhenDeniedOnApi37() {
        val mixed = listOf(
            "http://192.168.1.10:6789",
            "http://127.0.0.1:6789",
            "https://bridge.example.com",
            "http://nas.local:6789",
        )
        assertEquals(
            mixed,
            LocalNetworkPermissionPolicy.filterPermittedEndpoints(
                endpoints = mixed,
                sdkInt = 36,
                isDangerousRuntimePermission = true,
                hasPermission = false,
            ),
        )
        assertEquals(
            listOf("http://127.0.0.1:6789", "https://bridge.example.com"),
            LocalNetworkPermissionPolicy.filterPermittedEndpoints(
                endpoints = mixed,
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                hasPermission = false,
            ),
        )
        assertEquals(
            mixed,
            LocalNetworkPermissionPolicy.filterPermittedEndpoints(
                endpoints = mixed,
                sdkInt = 37,
                isDangerousRuntimePermission = true,
                hasPermission = true,
            ),
        )
    }

    @Test
    fun settingsGuideAppearsOnlyWhenInteractiveSystemPromptWasSuppressed() {
        // First time user clicks deny -> rationale is now true -> just toast
        assertFalse(
            LocalNetworkPermissionPolicy.shouldShowSettingsGuideOnDenial(
                interactive = true,
                wasPromptedBeforeLaunch = false,
                hadRationaleBeforeLaunch = false,
                hasRationaleAfterDenial = true,
            ),
        )
        // Second time user clicks deny on system dialog -> rationale was true before -> just toast
        assertFalse(
            LocalNetworkPermissionPolicy.shouldShowSettingsGuideOnDenial(
                interactive = true,
                wasPromptedBeforeLaunch = true,
                hadRationaleBeforeLaunch = true,
                hasRationaleAfterDenial = false,
            ),
        )
        // Permanently denied: system suppressed dialog -> show Settings guide dialog
        assertTrue(
            LocalNetworkPermissionPolicy.shouldShowSettingsGuideOnDenial(
                interactive = true,
                wasPromptedBeforeLaunch = true,
                hadRationaleBeforeLaunch = false,
                hasRationaleAfterDenial = false,
            ),
        )
        // Automatic startup check should not pop modal dialog
        assertFalse(
            LocalNetworkPermissionPolicy.shouldShowSettingsGuideOnDenial(
                interactive = false,
                wasPromptedBeforeLaunch = true,
                hadRationaleBeforeLaunch = false,
                hasRationaleAfterDenial = false,
            ),
        )
    }
}
