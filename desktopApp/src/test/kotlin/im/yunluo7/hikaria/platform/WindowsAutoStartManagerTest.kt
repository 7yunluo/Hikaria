// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowsAutoStartManagerTest {

    @Test
    fun formatRunCommandStripsExtendedPrefixAndQuotesPath() {
        assertEquals(
            "\"C:\\Users\\demo\\AppData\\Local\\Programs\\Hikaria\\Hikaria.exe\"",
            WindowsAutoStartManager.formatRunCommand(
                """\\?\C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe""",
            ),
        )
        assertEquals(
            "\"\\\\server\\share\\Hikaria\\Hikaria.exe\"",
            WindowsAutoStartManager.formatRunCommand(
                """\\?\UNC\server\share\Hikaria\Hikaria.exe""",
            ),
        )
        assertEquals(
            "\"C:\\Program Files\\Hikaria\\Hikaria.exe\"",
            WindowsAutoStartManager.formatRunCommand("C:/Program Files/Hikaria/Hikaria.exe"),
        )
    }

    @Test
    fun extractExecutablePathHandlesQuotedUnquotedAndArgs() {
        assertEquals(
            """C:\Program Files\Hikaria\Hikaria.exe""",
            WindowsAutoStartManager.extractExecutablePath(
                "\"C:\\Program Files\\Hikaria\\Hikaria.exe\" --tray",
            ),
        )
        assertEquals(
            """C:\Program Files\Hikaria\Hikaria.exe""",
            WindowsAutoStartManager.extractExecutablePath(
                """C:\Program Files\Hikaria\Hikaria.exe""",
            ),
        )
        assertEquals(
            """C:\Program Files\Hikaria\Hikaria.exe""",
            WindowsAutoStartManager.extractExecutablePath(
                """C:\Program Files\Hikaria\Hikaria.exe --minimized""",
            ),
        )
        assertNull(WindowsAutoStartManager.extractExecutablePath(null))
        assertNull(WindowsAutoStartManager.extractExecutablePath("   "))
        assertNull(WindowsAutoStartManager.extractExecutablePath("\"\""))
    }

    @Test
    fun startupApprovedFlagDistinguishesEnabledAndDisabledBytes() {
        assertTrue(WindowsAutoStartManager.isStartupApprovedEnabled(null))
        assertTrue(WindowsAutoStartManager.isStartupApprovedEnabled(ByteArray(0)))
        assertTrue(
            WindowsAutoStartManager.isStartupApprovedEnabled(
                WindowsAutoStartManager.STARTUP_APPROVED_ENABLED_BYTES,
            ),
        )
        assertTrue(
            WindowsAutoStartManager.isStartupApprovedEnabled(
                byteArrayOf(0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            ),
        )
        assertFalse(
            WindowsAutoStartManager.isStartupApprovedEnabled(
                byteArrayOf(0x03, 0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8),
            ),
        )
        assertFalse(
            WindowsAutoStartManager.isStartupApprovedEnabled(
                byteArrayOf(0x07, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            ),
        )
    }

    @Test
    fun evaluateStatusCoversAllStates() {
        val exe = """C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe"""
        val runCmd = "\"$exe\""

        assertEquals(
            WindowsAutoStartState.UNAVAILABLE,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = false,
                runCommand = runCmd,
                startupApprovedBytes = null,
                fileExists = { true },
            ),
        )
        assertEquals(
            WindowsAutoStartState.NOT_REGISTERED,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = true,
                runCommand = null,
                startupApprovedBytes = null,
                fileExists = { true },
            ),
        )
        assertEquals(
            WindowsAutoStartState.NOT_REGISTERED,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = true,
                runCommand = runCmd,
                startupApprovedBytes = null,
                fileExists = { false },
            ),
        )
        assertEquals(
            WindowsAutoStartState.DISABLED_BY_SYSTEM,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = true,
                runCommand = runCmd,
                startupApprovedBytes = byteArrayOf(0x03, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                fileExists = { it == exe },
            ),
        )
        assertEquals(
            WindowsAutoStartState.ENABLED,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = true,
                runCommand = runCmd,
                startupApprovedBytes = WindowsAutoStartManager.STARTUP_APPROVED_ENABLED_BYTES,
                fileExists = { it == exe },
            ),
        )
        assertEquals(
            WindowsAutoStartState.ENABLED,
            WindowsAutoStartManager.evaluateStatus(
                isSupported = true,
                runCommand = runCmd,
                startupApprovedBytes = null,
                fileExists = { it == exe },
            ),
        )
    }

    @Test
    fun resolvePackagedExecutablePathRejectsJavaAndNonWindows() {
        val packagedExe = """C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe"""
        val javaExe = """C:\Program Files\Zulu\zulu-25\bin\java.exe"""

        assertEquals(
            packagedExe,
            WindowsAutoStartManager.resolvePackagedExecutablePath(
                osName = "Windows 11",
                jpackageAppPath = packagedExe,
                processCommand = javaExe,
                fileExists = { it == packagedExe },
            ),
        )
        assertNull(
            WindowsAutoStartManager.resolvePackagedExecutablePath(
                osName = "Windows 11",
                jpackageAppPath = null,
                processCommand = javaExe,
                fileExists = { true },
            ),
        )
        assertNull(
            WindowsAutoStartManager.resolvePackagedExecutablePath(
                osName = "Linux",
                jpackageAppPath = packagedExe,
                processCommand = packagedExe,
                fileExists = { true },
            ),
        )
    }

    @Test
    fun registeredPathComparisonAndEnvExpansionWork() {
        assertFalse(
            WindowsAutoStartManager.isRegisteredPathMismatch(
                runCommand = "\"c:/users/demo/appdata/local/programs/hikaria/hikaria.exe\"",
                currentExePath = """\\?\C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe""",
            ),
        )
        assertTrue(
            WindowsAutoStartManager.isRegisteredPathMismatch(
                runCommand = "\"D:\\Old\\Hikaria\\Hikaria.exe\"",
                currentExePath = """C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe""",
            ),
        )
        assertEquals(
            "\"C:\\Users\\demo\\AppData\\Local\\Programs\\Hikaria\\Hikaria.exe\"",
            WindowsAutoStartManager.expandWindowsEnvVars(
                raw = "\"%LOCALAPPDATA%\\Programs\\Hikaria\\Hikaria.exe\"",
                env = mapOf("LocalAppData" to """C:\Users\demo\AppData\Local"""),
            ),
        )
    }

    @Test
    fun devJvmRuntimeReportsUnavailable() {
        assertFalse(WindowsAutoStartManager.isSupported())
        assertEquals(WindowsAutoStartState.UNAVAILABLE, WindowsAutoStartManager.currentStatus())
    }
}
