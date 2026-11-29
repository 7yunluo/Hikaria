// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopDisplayScaleTest {

    @Test
    fun nativeDpiGuardPreventsDoubleScalingOnMacWindowsAndScaledLinux() {
        val macScaled = DesktopDisplayScale.detect(
            baseDensity = 2.0f,
            monitorHint = DisplayMonitorHint(widthPx = 1512, heightPx = 982, awtScaleX = 2.0f),
            osName = "Mac OS X",
            env = emptyMap(),
        )
        assertEquals(1.0f, macScaled.additionalUiScale, 0.001f)
        assertEquals(2.0f, macScaled.effectiveSystemScale, 0.001f)

        val windowsScaled = DesktopDisplayScale.detect(
            baseDensity = 1.5f,
            monitorHint = DisplayMonitorHint(widthPx = 1920, heightPx = 1080, awtScaleX = 1.5f),
            osName = "Windows 11",
            env = emptyMap(),
        )
        assertEquals(1.0f, windowsScaled.additionalUiScale, 0.001f)
        assertEquals(1.5f, windowsScaled.effectiveSystemScale, 0.001f)

        val linuxNativeScaled = DesktopDisplayScale.detect(
            baseDensity = 1.5f,
            monitorHint = DisplayMonitorHint(widthPx = 1920, heightPx = 1080, awtScaleX = 1.5f),
            osName = "Linux",
            env = mapOf("QT_SCALE_FACTOR" to "1.5"),
        )
        assertEquals(1.0f, linuxNativeScaled.additionalUiScale, 0.001f)
        assertEquals(1.5f, linuxNativeScaled.effectiveSystemScale, 0.001f)
    }

    @Test
    fun parseNiriOutputsMatchesPhysicalRotatedAndCompositorScaledDisplays() {
        val outputsJson = """
            {
              "DP-2": {
                "name": "DP-2",
                "modes": [
                  {"width": 3840, "height": 1600},
                  {"width": 3840, "height": 1600}
                ],
                "current_mode": 1,
                "logical": {"x": 0, "y": 0, "width": 2742, "height": 1142, "scale": 1.4, "transform": "Normal"}
              },
              "DP-1": {
                "name": "DP-1",
                "modes": [
                  {"width": 2560, "height": 1440},
                  {"width": 2560, "height": 1440}
                ],
                "current_mode": 1,
                "logical": {"x": -960, "y": 0, "width": 960, "height": 1706, "scale": 1.5, "transform": "90"}
              }
            }
        """.trimIndent()
        val focusedDp1 = """{"name": "DP-1"}"""

        val dp2Unscaled = DesktopDisplayScale.parseNiriOutputsScale(
            outputsJson = outputsJson,
            focusedOutputJson = focusedDp1,
            monitorHint = DisplayMonitorHint(":0.1", widthPx = 3840, heightPx = 1600, awtScaleX = 1.0f),
        )
        assertNotNull(dp2Unscaled)
        assertEquals(1.40f, dp2Unscaled!!.additionalUiScale, 0.001f)
        assertEquals(1.40f, dp2Unscaled.effectiveSystemScale, 0.001f)
        assertTrue(dp2Unscaled.source.contains("DP-2"))

        val dp1Rotated = DesktopDisplayScale.parseNiriOutputsScale(
            outputsJson = outputsJson,
            focusedOutputJson = focusedDp1,
            monitorHint = DisplayMonitorHint(":0.0", widthPx = 1440, heightPx = 2560, awtScaleX = 1.0f),
        )
        assertNotNull(dp1Rotated)
        assertEquals(1.50f, dp1Rotated!!.additionalUiScale, 0.001f)
        assertTrue(dp1Rotated.source.contains("DP-1"))

        val dp2CompositorScaled = DesktopDisplayScale.parseNiriOutputsScale(
            outputsJson = outputsJson,
            focusedOutputJson = focusedDp1,
            monitorHint = DisplayMonitorHint(":0.1", widthPx = 2742, heightPx = 1142, awtScaleX = 1.0f),
        )
        assertNotNull(dp2CompositorScaled)
        assertEquals(1.0f, dp2CompositorScaled!!.additionalUiScale, 0.001f)
        assertEquals(1.40f, dp2CompositorScaled.effectiveSystemScale, 0.001f)
        assertTrue(dp2CompositorScaled.source.contains("合成器已缩放"))
    }

    @Test
    fun parseHyprlandSwayAndKScreenOutputsHandleScaleAndAntiDoubleScaling() {
        val hyprJson = """
            [
              {"name": "DP-1", "width": 2560, "height": 1440, "x": 0, "y": 0, "scale": 1.25, "transform": 1, "focused": false},
              {"name": "DP-2", "width": 3840, "height": 2160, "x": 1152, "y": 0, "scale": 1.5, "transform": 0, "focused": true}
            ]
        """.trimIndent()
        val hyprPhys = DesktopDisplayScale.parseHyprlandMonitorsScale(
            hyprJson,
            DisplayMonitorHint(widthPx = 1440, heightPx = 2560),
        )
        assertEquals(1.25f, hyprPhys!!.additionalUiScale, 0.001f)

        val hyprLogical = DesktopDisplayScale.parseHyprlandMonitorsScale(
            hyprJson,
            DisplayMonitorHint(widthPx = 2560, heightPx = 1440),
        )
        assertEquals(1.0f, hyprLogical!!.additionalUiScale, 0.001f)
        assertEquals(1.5f, hyprLogical.effectiveSystemScale, 0.001f)

        val swayJson = """
            [
              {
                "name": "eDP-1",
                "active": true,
                "focused": true,
                "scale": 1.75,
                "transform": "normal",
                "rect": {"x": 0, "y": 0, "width": 1646, "height": 1029},
                "current_mode": {"width": 2880, "height": 1800}
              }
            ]
        """.trimIndent()
        val swayPhys = DesktopDisplayScale.parseSwayOutputsScale(
            swayJson,
            DisplayMonitorHint(widthPx = 2880, heightPx = 1800),
        )
        assertEquals(1.75f, swayPhys!!.additionalUiScale, 0.001f)

        val kscreenJson = """
            {
              "outputs": [
                {
                  "name": "eDP-1",
                  "enabled": true,
                  "primary": true,
                  "scale": 1.5,
                  "rotation": 1,
                  "pos": {"x": 0, "y": 0},
                  "size": {"width": 3840, "height": 2160}
                }
              ]
            }
        """.trimIndent()
        val kdePhys = DesktopDisplayScale.parseKScreenDoctorScale(
            kscreenJson,
            DisplayMonitorHint(widthPx = 3840, heightPx = 2160),
        )
        assertEquals(1.5f, kdePhys!!.additionalUiScale, 0.001f)
    }

    @Test
    fun parseXrdbGSettingsKdeConfigsAndEnvVarsNormalizeCorrectly() {
        val xrdb134 = DesktopDisplayScale.parseXrdbScale("Xft.antialias: 1\nXft.dpi:\t134\n")
        assertNotNull(xrdb134)
        assertEquals(1.40f, xrdb134!!.additionalUiScale, 0.001f)

        val xrdb144 = DesktopDisplayScale.parseXrdbScale("Xft.dpi: 144")
        assertEquals(1.50f, xrdb144!!.additionalUiScale, 0.001f)

        assertNull(DesktopDisplayScale.parseXrdbScale("Xft.dpi: 96"))

        val gnomeScaled = DesktopDisplayScale.parseGSettingsScale("uint32 2", "1.0")
        assertEquals(2.0f, gnomeScaled!!.additionalUiScale, 0.001f)

        val gnomeTextScaled = DesktopDisplayScale.parseGSettingsScale("uint32 0", "1.25")
        assertEquals(1.25f, gnomeTextScaled!!.additionalUiScale, 0.001f)
        assertNull(DesktopDisplayScale.parseGSettingsScale("uint32 0", "1.0"))

        val kdeScale = DesktopDisplayScale.parseKdeConfigScale(
            kcmFontsText = "[General]\nforceFontDPI=120\n",
            kdeGlobalsText = "[KScreen]\nScaleFactor=1.5\n",
        )
        assertEquals(1.5f, kdeScale!!.additionalUiScale, 0.001f)

        val envScale = DesktopDisplayScale.resolveScaleFromEnv(mapOf("QT_SCALE_FACTOR" to "1.4"))
        assertEquals(1.40f, envScale!!.additionalUiScale, 0.001f)

        val gdkEnvScale = DesktopDisplayScale.resolveScaleFromEnv(
            mapOf("GDK_SCALE" to "2", "GDK_DPI_SCALE" to "0.75"),
        )
        assertEquals(1.50f, gdkEnvScale!!.additionalUiScale, 0.001f)
    }

    @Test
    fun snapAndNormalizeHelpersClampAndSnapProperly() {
        assertEquals(1.40f, normalizeAutoDetectedScale(134f / 96f), 0.001f)
        assertEquals(1.25f, snapUiScale(1.262f), 0.001f)
        assertEquals(0.85f, snapUiScale(0.50f), 0.001f)
        assertEquals(2.00f, snapUiScale(2.80f), 0.001f)
    }
}
