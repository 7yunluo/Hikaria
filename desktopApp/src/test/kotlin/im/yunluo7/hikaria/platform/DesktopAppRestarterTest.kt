// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Locale

class DesktopAppRestarterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun stripDeletedSuffixRemovesLinuxReinstallMarker() {
        assertEquals(
            "/opt/hikaria-desktop/bin/Hikaria",
            DesktopAppRestarter.stripDeletedSuffix("/opt/hikaria-desktop/bin/Hikaria (deleted)"),
        )
        assertEquals(
            "/usr/local/bin/hikaria",
            DesktopAppRestarter.stripDeletedSuffix("/usr/local/bin/hikaria"),
        )
    }

    @Test
    fun archReinstallPrefersWrapperLauncherAndStripsDeletedSuffixAndBlankArgs() {
        val cmdWithWrapper = DesktopAppRestarter.resolveRestartCommand(
            osName = "Linux",
            appImageEnv = null,
            jpackageAppPath = "/opt/hikaria-desktop/bin/Hikaria (deleted)",
            processCommand = "/opt/hikaria-desktop/bin/Hikaria (deleted)",
            processArgs = listOf("", "   ", "--minimized"),
            jvmInputArgs = emptyList(),
            javaHome = "/opt/hikaria-desktop/lib/runtime",
            classPath = "/opt/hikaria-desktop/lib/app/desktopApp.jar",
            sunJavaCommand = null,
            fileExists = { it == "/opt/hikaria-desktop/bin/Hikaria" },
            isExecutable = { it == "/usr/bin/hikaria" },
        )
        assertEquals(listOf("/usr/bin/hikaria", "--minimized"), cmdWithWrapper)

        val cmdDirectBinary = DesktopAppRestarter.resolveRestartCommand(
            osName = "Linux",
            appImageEnv = null,
            jpackageAppPath = "/opt/hikaria-desktop/bin/Hikaria (deleted)",
            processCommand = "/opt/hikaria-desktop/bin/Hikaria (deleted)",
            processArgs = emptyList(),
            jvmInputArgs = emptyList(),
            javaHome = "/opt/hikaria-desktop/lib/runtime",
            classPath = "/opt/hikaria-desktop/lib/app/desktopApp.jar",
            sunJavaCommand = null,
            fileExists = { it == "/opt/hikaria-desktop/bin/Hikaria" },
            isExecutable = { false },
        )
        assertEquals(listOf("/opt/hikaria-desktop/bin/Hikaria"), cmdDirectBinary)
    }

    @Test
    fun appImageResolutionTakesPriorityOnLinux() {
        val cmd = DesktopAppRestarter.resolveRestartCommand(
            osName = "Linux",
            appImageEnv = "/home/user/Apps/Hikaria.AppImage",
            jpackageAppPath = "/tmp/.mount_HikariaXYZ/usr/bin/Hikaria",
            processCommand = "/tmp/.mount_HikariaXYZ/usr/bin/Hikaria",
            processArgs = listOf("--foo"),
            jvmInputArgs = emptyList(),
            javaHome = "/tmp/.mount_HikariaXYZ/usr/lib/runtime",
            classPath = "/tmp/.mount_HikariaXYZ/usr/lib/app/desktopApp.jar",
            sunJavaCommand = null,
            fileExists = { it == "/home/user/Apps/Hikaria.AppImage" },
        )
        assertEquals(listOf("/home/user/Apps/Hikaria.AppImage", "--foo"), cmd)
    }

    @Test
    fun macOsBundleUsesOpenMinusN() {
        val cmd = DesktopAppRestarter.resolveRestartCommand(
            osName = "Mac OS X",
            appImageEnv = null,
            jpackageAppPath = "/Applications/Hikaria.app/Contents/MacOS/Hikaria",
            processCommand = "/Applications/Hikaria.app/Contents/MacOS/Hikaria",
            processArgs = emptyList(),
            jvmInputArgs = emptyList(),
            javaHome = "/Applications/Hikaria.app/Contents/runtime/Contents/Home",
            classPath = "/Applications/Hikaria.app/Contents/app/desktopApp.jar",
            sunJavaCommand = null,
            isDirectory = { it == "/Applications/Hikaria.app" },
        )
        assertEquals(listOf("open", "-n", "/Applications/Hikaria.app"), cmd)

        val cmdWithArgs = DesktopAppRestarter.resolveRestartCommand(
            osName = "Mac OS X",
            appImageEnv = null,
            jpackageAppPath = "/Applications/Hikaria.app/Contents/MacOS/Hikaria",
            processCommand = null,
            processArgs = listOf("--flag"),
            jvmInputArgs = emptyList(),
            javaHome = null,
            classPath = null,
            sunJavaCommand = null,
            isDirectory = { it == "/Applications/Hikaria.app" },
        )
        assertEquals(listOf("open", "-n", "/Applications/Hikaria.app", "--args", "--flag"), cmdWithArgs)
    }

    @Test
    fun windowsJpackageLauncherIsResolved() {
        val exe = """C:\Program Files\Hikaria\Hikaria.exe"""
        val cmd = DesktopAppRestarter.resolveRestartCommand(
            osName = "Windows 11",
            appImageEnv = null,
            jpackageAppPath = exe,
            processCommand = exe,
            processArgs = listOf("--tray"),
            jvmInputArgs = emptyList(),
            javaHome = """C:\Program Files\Hikaria\runtime""",
            classPath = """C:\Program Files\Hikaria\app\desktopApp.jar""",
            sunJavaCommand = null,
            fileExists = { it == exe },
        )
        assertEquals(listOf(exe, "--tray"), cmd)
    }

    @Test
    fun jvmDevFallbackFiltersDebugAgentAndPreservesArgs() {
        val javaBin = "/usr/lib/jvm/zulu-25/bin/java"
        val cmd = DesktopAppRestarter.resolveRestartCommand(
            osName = "Linux",
            appImageEnv = null,
            jpackageAppPath = null,
            processCommand = javaBin,
            processArgs = emptyList(),
            jvmInputArgs = listOf(
                "-Xmx2g",
                "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005",
                "-Xrunjdwp:transport=dt_socket,server=y,suspend=n",
                "-Dfoo=bar",
            ),
            javaHome = "/usr/lib/jvm/zulu-25",
            classPath = "/build/classes:/libs/a.jar",
            sunJavaCommand = "im.yunluo7.hikaria.MainKt --dev",
            fileExists = { it == javaBin },
        )
        assertEquals(
            listOf(
                javaBin,
                "-Xmx2g",
                "-Dfoo=bar",
                "-cp",
                "/build/classes:/libs/a.jar",
                "im.yunluo7.hikaria.MainKt",
                "--dev",
            ),
            cmd,
        )

        val missing = DesktopAppRestarter.resolveRestartCommand(
            osName = "Linux",
            appImageEnv = null,
            jpackageAppPath = null,
            processCommand = null,
            processArgs = emptyList(),
            jvmInputArgs = emptyList(),
            javaHome = null,
            classPath = null,
            sunJavaCommand = null,
            fileExists = { false },
        )
        assertNull(missing)
    }

    @Test
    fun buildSystemdRunLauncherCommandForwardsSessionAndImeEnvWhileFilteringTransientVars() {
        val cmd = DesktopAppRestarter.buildSystemdRunLauncherCommand(
            systemdRunPath = "/usr/bin/systemd-run",
            command = listOf("/usr/bin/hikaria", "--tray"),
            waitPid = 4321L,
            logPath = "/tmp/last-restart.log",
            unitName = "hikaria-restart-test",
            env = mapOf(
                "DISPLAY" to ":0",
                "WAYLAND_DISPLAY" to "wayland-1",
                "NIRI_SOCKET" to "/run/user/1000/niri.sock",
                "XDG_RUNTIME_DIR" to "/run/user/1000",
                "DBUS_SESSION_BUS_ADDRESS" to "unix:path=/run/user/1000/bus",
                "XMODIFIERS" to "@im=fcitx",
                "GTK_IM_MODULE" to "fcitx",
                "QT_IM_MODULE" to "fcitx",
                "LC_CTYPE" to "en_US.UTF-8",
                "LANG" to "zh_CN.UTF-8",
                "LANGUAGE" to "zh_CN.UTF-8",
                "XCURSOR_THEME" to "breeze_cursors",
                "MALLOC_ARENA_MAX" to "2",
                "XDG_ACTIVATION_TOKEN" to "stale-token",
                "DESKTOP_STARTUP_ID" to "stale-id",
                "INVOCATION_ID" to "inv-123",
                "JOURNAL_STREAM" to "12:15966",
                "SYSTEMD_EXEC_PID" to "999",
                "MANAGERPID" to "882",
                "MANAGERPIDFDID" to "36950",
                "MEMORY_PRESSURE_WATCH" to "/sys/fs/cgroup/pressure",
                "MEMORY_PRESSURE_WRITE" to "c29tZQ==",
                "NOTIFY_SOCKET" to "/run/user/1000/systemd/notify",
                "LISTEN_FDS" to "1",
                "SHLVL" to "2",
                "_" to "/usr/bin/env",
                "PWD" to "/home/user",
                "OLDPWD" to "/tmp",
                "SYSTEMD_INVOCATION_FOO" to "bar",
                "_JPACKAGE_LAUNCHER" to "6178392876183227065",
                "_JAVA_VERSION_SET" to "1",
                "_JAVA_SPLASH_FILE" to "/tmp/splash.png",
                "_JAVA_SPLASH_JAR" to "/tmp/splash.jar",
                "JAVA_MAIN_CLASS_1234" to "im.yunluo7.hikaria.MainKt",
            ),
        )
        assertEquals("/usr/bin/systemd-run", cmd[0])
        assertTrue("--user" in cmd)
        assertTrue("--no-block" in cmd)
        assertTrue("--collect" in cmd)
        assertTrue("--unit=hikaria-restart-test" in cmd)
        for (expected in listOf(
            "--setenv=DISPLAY=:0",
            "--setenv=WAYLAND_DISPLAY=wayland-1",
            "--setenv=NIRI_SOCKET=/run/user/1000/niri.sock",
            "--setenv=XDG_RUNTIME_DIR=/run/user/1000",
            "--setenv=DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/1000/bus",
            "--setenv=XMODIFIERS=@im=fcitx",
            "--setenv=GTK_IM_MODULE=fcitx",
            "--setenv=QT_IM_MODULE=fcitx",
            "--setenv=LC_CTYPE=en_US.UTF-8",
            "--setenv=LANG=zh_CN.UTF-8",
            "--setenv=LANGUAGE=zh_CN.UTF-8",
            "--setenv=XCURSOR_THEME=breeze_cursors",
            "--setenv=MALLOC_ARENA_MAX=2",
        )) {
            assertTrue("Missing $expected in $cmd", expected in cmd)
        }
        val excludedKeys = listOf(
            "XDG_ACTIVATION_TOKEN",
            "DESKTOP_STARTUP_ID",
            "INVOCATION_ID",
            "JOURNAL_STREAM",
            "SYSTEMD_EXEC_PID",
            "MANAGERPID",
            "MANAGERPIDFDID",
            "MEMORY_PRESSURE_WATCH",
            "MEMORY_PRESSURE_WRITE",
            "NOTIFY_SOCKET",
            "LISTEN_FDS",
            "SHLVL",
            "_",
            "PWD",
            "OLDPWD",
            "SYSTEMD_INVOCATION_FOO",
            "_JPACKAGE_LAUNCHER",
            "_JAVA_VERSION_SET",
            "_JAVA_SPLASH_FILE",
            "_JAVA_SPLASH_JAR",
            "JAVA_MAIN_CLASS_1234",
        )
        val setenvArgs = cmd.filter { it.startsWith("--setenv=") }
        for (excluded in excludedKeys) {
            assertTrue(
                "Unexpected $excluded forwarded in $setenvArgs",
                setenvArgs.none { it.startsWith("--setenv=$excluded=") },
            )
        }
        val sepIdx = cmd.indexOf("--")
        assertTrue(sepIdx > 0)
        assertEquals(listOf("/bin/sh", "-c"), cmd.subList(sepIdx + 1, sepIdx + 3))
        assertTrue(cmd[sepIdx + 3].contains("kill -0"))
        assertEquals(listOf("_", "4321", "/tmp/last-restart.log", "/usr/bin/hikaria", "--tray"), cmd.subList(sepIdx + 4, cmd.size))
    }

    @Test
    fun buildSystemdRunLauncherCommandFiltersAppImageMountAndUnsafeEnvValues() {
        val cmd = DesktopAppRestarter.buildSystemdRunLauncherCommand(
            systemdRunPath = "/usr/bin/systemd-run",
            command = listOf("/home/user/Hikaria.AppImage"),
            waitPid = 5678L,
            unitName = "hikaria-restart-sanitize-test",
            env = mapOf(
                "APPIMAGE" to "/home/user/Hikaria.AppImage",
                "APPDIR" to "/tmp/.mount_HikariaXYZ",
                "ARGV0" to "./Hikaria.AppImage",
                "OWD" to "/home/user",
                "LD_LIBRARY_PATH" to "/tmp/.mount_HikariaXYZ/usr/lib:/usr/local/lib",
                "XMODIFIERS" to "@im=fcitx",
                "BASH_FUNC_foo%%" to "() { echo hi; }",
                "EMPTY_VAR" to "",
                "MULTILINE_VAR" to "line1\nline2",
                "CR_VAR" to "line1\rline2",
                "NUL_VAR" to "a\u0000b",
                "OVERSIZED_VAR" to "x".repeat(5000),
            ),
        )
        val setenvArgs = cmd.filter { it.startsWith("--setenv=") }
        assertEquals(listOf("--setenv=XMODIFIERS=@im=fcitx"), setenvArgs)
    }

    @Test
    fun buildDetachedLauncherCommandHandlesLinuxSetsidFallbackMacAndWindows() {
        val linuxSetsid = DesktopAppRestarter.buildDetachedLauncherCommand(
            osName = "Linux",
            command = listOf("/usr/bin/hikaria", "--tray"),
            waitPid = 12345L,
            setsidPath = "/usr/bin/setsid",
            logPath = "/tmp/restart.log",
        )
        assertEquals("/usr/bin/setsid", linuxSetsid[0])
        assertEquals("-f", linuxSetsid[1])
        assertEquals("/bin/sh", linuxSetsid[2])
        assertEquals("-c", linuxSetsid[3])
        assertTrue(linuxSetsid[4].contains("kill -0"))
        assertEquals("_", linuxSetsid[5])
        assertEquals("12345", linuxSetsid[6])
        assertEquals("/tmp/restart.log", linuxSetsid[7])
        assertEquals("/usr/bin/hikaria", linuxSetsid[8])
        assertEquals("--tray", linuxSetsid[9])

        val linuxNoSetsid = DesktopAppRestarter.buildDetachedLauncherCommand(
            osName = "Linux",
            command = listOf("/usr/bin/hikaria"),
            waitPid = 99L,
            setsidPath = null,
            logPath = "/tmp/restart2.log",
        )
        assertEquals("/bin/sh", linuxNoSetsid[0])
        assertEquals("-c", linuxNoSetsid[1])
        assertTrue(linuxNoSetsid[2].contains("nohup /bin/sh -c"))
        assertEquals("_", linuxNoSetsid[3])
        assertTrue(linuxNoSetsid[4].contains("kill -0"))
        assertEquals("99", linuxNoSetsid[5])
        assertEquals("/tmp/restart2.log", linuxNoSetsid[6])
        assertEquals("/usr/bin/hikaria", linuxNoSetsid[7])

        val macCmd = DesktopAppRestarter.buildDetachedLauncherCommand(
            osName = "Mac OS X",
            command = listOf("open", "-n", "/Applications/Hikaria.app"),
            waitPid = 77L,
            setsidPath = "/usr/bin/setsid",
            logPath = "/tmp/mac.log",
        )
        assertEquals("/bin/sh", macCmd[0])
        assertTrue(macCmd[4].contains("kill -0"))
        assertEquals("77", macCmd[5])
        assertEquals("/tmp/mac.log", macCmd[6])
        assertEquals("open", macCmd[7])

        if (!System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")) {
            val outerSyntax = ProcessBuilder("/bin/sh", "-n", "-c", macCmd[2]).start().waitFor()
            val innerSyntax = ProcessBuilder("/bin/sh", "-n", "-c", macCmd[4]).start().waitFor()
            assertEquals(0, outerSyntax)
            assertEquals(0, innerSyntax)
        }

        val winCmd = DesktopAppRestarter.buildDetachedLauncherCommand(
            osName = "Windows 11",
            command = listOf("""C:\Program Files\Hikaria O'Brien\Hikaria.exe""", "--arg's"),
            waitPid = 888L,
            setsidPath = null,
        )
        assertEquals("powershell.exe", winCmd[0])
        assertTrue(winCmd.contains("-WindowStyle"))
        assertTrue(winCmd.contains("Hidden"))
        val script = winCmd.last()
        assertTrue(script.contains("\$p = 888"))
        assertTrue(script.contains("'C:\\Program Files\\Hikaria O''Brien\\Hikaria.exe'"))
        assertTrue(script.contains("'--arg''s'"))
    }

    @Test
    fun relaunchDetachedAfterExitExecutesDetachedCommandOnPosix() {
        val osLower = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        assumeFalse(osLower.contains("win"))

        val marker = tempFolder.newFile("restart-marker.txt").apply { delete() }
        val logFile = tempFolder.newFile("last-restart.log").apply { delete() }
        val expectedXmodifiers = System.getenv("XMODIFIERS").orEmpty()
        val expectedLcCtype = System.getenv("LC_CTYPE").orEmpty()
        val result = DesktopAppRestarter.relaunchDetachedAfterExit(
            command = listOf(
                "/bin/sh",
                "-c",
                "printf '%s\n%s\n%s\n' ok \"\${XMODIFIERS:-}\" \"\${LC_CTYPE:-}\" > \"\$1\"",
                "_",
                marker.absolutePath,
            ),
            currentPid = 999_999_999L,
            logFile = logFile,
        )
        assertTrue("Expected relaunch to succeed: ${result.exceptionOrNull()}", result.isSuccess)

        val deadline = System.currentTimeMillis() + 3000L
        while (!marker.isFile && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L)
        }
        assertTrue("Detached command did not write marker file in time; log=${logFile.takeIf { it.isFile }?.readText()}", marker.isFile)
        val lines = marker.readText().lines()
        assertEquals("ok", lines.getOrNull(0))
        if (expectedXmodifiers.isNotEmpty()) {
            assertEquals("Detached process lost XMODIFIERS; log=${logFile.readText()}", expectedXmodifiers, lines.getOrNull(1))
        }
        if (expectedLcCtype.isNotEmpty()) {
            assertEquals("Detached process lost LC_CTYPE; log=${logFile.readText()}", expectedLcCtype, lines.getOrNull(2))
        }
        assertTrue(logFile.isFile)
    }

    @Test
    fun quoteWin32ArgumentIfNeededAndWindowsLauncherPreserveSpacesAndQuotes() {
        assertEquals("--tray", DesktopAppRestarter.quoteWin32ArgumentIfNeeded("--tray"))
        assertEquals("--arg's", DesktopAppRestarter.quoteWin32ArgumentIfNeeded("--arg's"))
        assertEquals("\"\"", DesktopAppRestarter.quoteWin32ArgumentIfNeeded(""))
        assertEquals(
            "\"C:\\Program Files\\Hikaria\\app.jar\"",
            DesktopAppRestarter.quoteWin32ArgumentIfNeeded("""C:\Program Files\Hikaria\app.jar"""),
        )
        assertEquals(
            "\"C:\\My Dir\\\\\"",
            DesktopAppRestarter.quoteWin32ArgumentIfNeeded("""C:\My Dir\"""),
        )
        assertEquals(
            "\"--title=\\\"Hi There\\\"\"",
            DesktopAppRestarter.quoteWin32ArgumentIfNeeded("""--title="Hi There""""),
        )

        val winCmd = DesktopAppRestarter.buildDetachedLauncherCommand(
            osName = "Windows 11",
            command = listOf(
                """C:\Program Files\Java\bin\java.exe""",
                "-cp",
                """C:\Program Files\Hikaria O'Brien\app.jar""",
                "im.yunluo7.hikaria.MainKt",
            ),
            waitPid = 1234L,
            setsidPath = null,
        )
        val script = winCmd.last()
        assertTrue(script.contains("'\"C:\\Program Files\\Hikaria O''Brien\\app.jar\"'"))
        assertTrue(script.contains("'-cp'"))
    }
}
