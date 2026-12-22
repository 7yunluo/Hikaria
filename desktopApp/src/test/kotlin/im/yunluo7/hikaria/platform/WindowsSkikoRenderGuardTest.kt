// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WindowsSkikoRenderGuardTest {

    @Test
    fun win32DisplayDeviceWStructMatchesNativeSize() {
        assumeTrue(
            "DISPLAY_DEVICEW native size check applies only on Windows",
            System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true),
        )
        val struct = Win32DisplayDeviceW()
        // sizeof(DISPLAY_DEVICEW) = 4 + 32*2 + 128*2 + 4 + 128*2 + 128*2 = 840 bytes
        assertEquals(840, struct.size())
        assertEquals(840, struct.cb)
    }

    @Test
    fun autoModeSwitchesToOpenGlOnlyWhenVirtualDisplayIsAttached() {
        val attachedVirtual = listOf(
            WindowsDisplayAdapterInfo("""\\.\DISPLAY1""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
            WindowsDisplayAdapterInfo("""\\.\DISPLAY16""", "PICO Virtual Display", attachedToDesktop = true),
        )
        val resolvedAttached = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.AUTO,
            adapters = attachedVirtual,
        )
        assertEquals("OPENGL", resolvedAttached.renderApi)
        assertNull(resolvedAttached.vsyncEnabled)
        assertTrue(resolvedAttached.reason.contains("PICO Virtual Display"))

        val detachedVirtual = listOf(
            WindowsDisplayAdapterInfo("""\\.\DISPLAY1""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
            WindowsDisplayAdapterInfo("""\\.\DISPLAY6""", "GameViewer Virtual Display Adapter", attachedToDesktop = false),
        )
        val resolvedDetached = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.AUTO,
            adapters = detachedVirtual,
        )
        assertNull(resolvedDetached.renderApi)
        assertNull(resolvedDetached.vsyncEnabled)
        assertTrue(resolvedDetached.effectiveBackendLabel.contains("Direct3D 12"))
    }

    @Test
    fun gpuResourceCacheLimitDefaultsTo256MForHardwareBackends() {
        assertEquals(
            WindowsSkikoRenderGuard.DEFAULT_WINDOWS_GPU_RESOURCE_CACHE_LIMIT,
            WindowsSkikoRenderGuard.resolveDefaultGpuResourceCacheLimit(existingProp = null, renderApi = null),
        )
        assertEquals(
            WindowsSkikoRenderGuard.DEFAULT_WINDOWS_GPU_RESOURCE_CACHE_LIMIT,
            WindowsSkikoRenderGuard.resolveDefaultGpuResourceCacheLimit(existingProp = "  ", renderApi = "DIRECT3D"),
        )
        assertEquals(
            WindowsSkikoRenderGuard.DEFAULT_WINDOWS_GPU_RESOURCE_CACHE_LIMIT,
            WindowsSkikoRenderGuard.resolveDefaultGpuResourceCacheLimit(existingProp = null, renderApi = "OPENGL"),
        )
        assertNull(
            WindowsSkikoRenderGuard.resolveDefaultGpuResourceCacheLimit(existingProp = "512M", renderApi = null),
        )
        assertNull(
            WindowsSkikoRenderGuard.resolveDefaultGpuResourceCacheLimit(existingProp = null, renderApi = "SOFTWARE_FAST"),
        )
    }

    @Test
    fun autoModeSwitchesToOpenGlWhenMultipleDistinctPhysicalAdaptersAreAttached() {
        val multiGpu = listOf(
            WindowsDisplayAdapterInfo("""\\.\DISPLAY1""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
            WindowsDisplayAdapterInfo("""\\.\DISPLAY2""", "NVIDIA GeForce RTX 4070", attachedToDesktop = true),
        )
        val resolved = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.AUTO,
            adapters = multiGpu,
        )
        assertEquals("OPENGL", resolved.renderApi)
        assertNull(resolved.vsyncEnabled)
        assertTrue(resolved.reason.contains("多显卡"))
    }

    @Test
    fun autoModeKeepsDefaultDirect3DOnSinglePhysicalGpuSetup() {
        val singleGpuMultiMonitor = listOf(
            WindowsDisplayAdapterInfo("""\\.\DISPLAY1""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
            WindowsDisplayAdapterInfo("""\\.\DISPLAY2""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
            WindowsDisplayAdapterInfo("""\\.\DISPLAY3""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = false),
        )
        val resolved = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.AUTO,
            adapters = singleGpuMultiMonitor,
        )
        assertNull(resolved.renderApi)
        assertNull(resolved.vsyncEnabled)
        assertFalse(WindowsSkikoRenderGuard.isVirtualDisplayAdapterName("AMD Radeon(TM) 880M Graphics"))
    }

    @Test
    fun explicitModesAndExternalOverridesWorkAsExpected() {
        val singleGpu = listOf(
            WindowsDisplayAdapterInfo("""\\.\DISPLAY1""", "AMD Radeon(TM) 880M Graphics", attachedToDesktop = true),
        )

        val d3dNoVsync = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.DIRECT3D_NO_VSYNC,
            adapters = singleGpu,
        )
        assertEquals("DIRECT3D", d3dNoVsync.renderApi)
        assertEquals(false, d3dNoVsync.vsyncEnabled)

        val d3dDefault = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.DIRECT3D,
            adapters = singleGpu,
        )
        assertEquals("DIRECT3D", d3dDefault.renderApi)
        assertEquals(true, d3dDefault.vsyncEnabled)

        val software = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.SOFTWARE,
            adapters = singleGpu,
        )
        assertEquals("SOFTWARE_FAST", software.renderApi)
        assertNull(software.vsyncEnabled)

        val external = WindowsSkikoRenderGuard.resolveConfig(
            preferred = WindowsRenderBackend.OPENGL,
            adapters = singleGpu,
            existingRenderApiProp = "SOFTWARE_COMPAT",
        )
        assertNull(external.renderApi)
        assertNull(external.vsyncEnabled)
        assertTrue(external.effectiveBackendLabel.contains("SOFTWARE_COMPAT"))
    }

    @Test
    fun preferenceRoundTripsAndReadsPreLaunchBackend() {
        val dir = Files.createTempDirectory("hikaria-win-render-prefs").toFile()
        try {
            val globalFile = File(dir, "preferences.json")
            val accountFile = File(dir, "preferences-acc1.json")
            val prefs = DesktopPreferences(prefsFile = accountFile, globalPrefsFile = globalFile)

            assertEquals(WindowsRenderBackend.AUTO, WindowsSkikoRenderGuard.readPreferredBackend(globalFile))

            prefs.save(AppPreferencesState(windowsRenderBackend = WindowsRenderBackend.DIRECT3D_NO_VSYNC))
            assertEquals(WindowsRenderBackend.DIRECT3D_NO_VSYNC, prefs.load().windowsRenderBackend)
            assertEquals(WindowsRenderBackend.DIRECT3D_NO_VSYNC, WindowsSkikoRenderGuard.readPreferredBackend(globalFile))
        } finally {
            dir.deleteRecursively()
        }
    }
}
