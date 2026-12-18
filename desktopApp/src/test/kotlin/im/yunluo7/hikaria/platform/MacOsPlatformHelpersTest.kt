// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.input.key.Key
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.DesktopPreferences
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.platform.macos.MacOsClipboardAndFiles
import im.yunluo7.hikaria.platform.macos.MacOsKeyboardPolicy
import im.yunluo7.hikaria.platform.macos.MacOsLoginItemState
import im.yunluo7.hikaria.platform.macos.MacOsMicAuthStatus
import im.yunluo7.hikaria.platform.macos.MacOsNotificationBackend
import im.yunluo7.hikaria.platform.macos.MacOsThemeObserver
import im.yunluo7.hikaria.platform.macos.MacOsTrayMenuCodec
import im.yunluo7.hikaria.platform.macos.MacOsWindowIntegration
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MacOsPlatformHelpersTest {

    @Test
    fun trayMenuCodecSerializesAllNodeTypesAndDockBadge() {
        val prefs = AppPreferencesState(
            notificationMode = NotificationMode.PRIORITY,
            notifyPriority = 3,
            notificationsEnabled = true,
            disableAtAll = false,
            titleBarMode = WindowTitleBarMode.NATIVE,
        )
        val snapshot = DesktopTrayMenuBuilder.buildSnapshot(
            accountNick = "琉光",
            accountUin = 10001L,
            rooms = listOf(
                Room(roomId = -2001L, roomName = "测试群", unreadCount = 5, utime = 100L, priority = 4),
            ),
            prefs = prefs,
            isBridgeConnected = true,
            onlineStatus = QqOnlineStatus.ONLINE,
            notificationMode = NotificationMode.PRIORITY,
        )
        val nodes = DesktopTrayMenuBuilder.buildMenu(snapshot)
        val encoded = MacOsTrayMenuCodec.serializeMenu(nodes)
        val arr = JSONArray(encoded.json)
        assertTrue(arr.length() >= 8)

        val types = buildList {
            for (i in 0 until arr.length()) {
                add(arr.getJSONObject(i).getString("type"))
            }
        }
        assertTrue("item" in types)
        assertTrue("checkbox" in types)
        assertTrue("submenu" in types)
        assertTrue("separator" in types)

        val notifySub = (0 until arr.length())
            .map { arr.getJSONObject(it) }
            .first { it.optString("type") == "submenu" && it.optString("label") == "通知设置" }
        val prioritySub = notifySub.getJSONArray("children").getJSONObject(0)
        assertEquals("通知优先级", prioritySub.getString("label"))
        val radios = prioritySub.getJSONArray("children")
        assertEquals(5, radios.length())
        assertEquals("radio", radios.getJSONObject(0).getString("type"))
        assertTrue(radios.getJSONObject(2).getBoolean("checked"))
        assertFalse(radios.getJSONObject(0).getBoolean("checked"))

        assertTrue(encoded.actionsById.values.any { it is TrayAction.SetNotifyPriority && it.priority == 5 })
        assertTrue(encoded.actionsById.values.any { it is TrayAction.SetOnlineStatus })
        assertTrue(encoded.actionsById.values.any { it == TrayAction.Quit })

        assertEquals("", MacOsTrayMenuCodec.formatDockBadge(0))
        assertEquals("5", MacOsTrayMenuCodec.formatDockBadge(5))
        assertEquals("999", MacOsTrayMenuCodec.formatDockBadge(999))
        assertEquals("999+", MacOsTrayMenuCodec.formatDockBadge(1200))
    }

    @Test
    fun desktopPathsResolveMacOsLibraryDirsAndPreserveSymlinks() {
        val tempHome = Files.createTempDirectory("hikaria-mac-home").toFile()
        try {
            val paths = DesktopPaths.default(osName = "Mac OS X", userHome = tempHome.absolutePath)
            assertEquals(
                File(tempHome, "Library/Application Support/hikaria-desktop").absolutePath,
                paths.configDir.absolutePath,
            )
            assertEquals(
                File(tempHome, "Library/Application Support/hikaria-desktop").absolutePath,
                paths.dataDir.absolutePath,
            )
            assertEquals(
                File(tempHome, "Library/Caches/hikaria-desktop").absolutePath,
                paths.cacheDir.absolutePath,
            )

            val externalStickers = Files.createTempDirectory("hikaria-ext-stickers").toFile()
            try {
                paths.dataDir.mkdirs()
                val symlinkCreated = runCatching {
                    Files.createSymbolicLink(paths.stickersDir.toPath(), externalStickers.toPath())
                    true
                }.getOrDefault(false)
                if (symlinkCreated) {
                    paths.ensureDirectories()
                    assertTrue(Files.isSymbolicLink(paths.stickersDir.toPath()))
                } else {
                    org.junit.Assume.assumeTrue(
                        "Unprivileged symbolic link creation is unavailable on this host",
                        System.getProperty("os.name").orEmpty().lowercase().contains("win"),
                    )
                    paths.ensureDirectories()
                    assertTrue(paths.stickersDir.isDirectory)
                }
            } finally {
                externalStickers.deleteRecursively()
            }
        } finally {
            tempHome.deleteRecursively()
        }
    }

    @Test
    fun displayScaleUsesNativeDpiForMacOsRetinaAndExternalMonitors() {
        val retina = DesktopDisplayScale.detect(
            baseDensity = 2.0f,
            monitorHint = DisplayMonitorHint(widthPx = 1512, heightPx = 982, awtScaleX = 2.0f),
            osName = "Mac OS X",
        )
        assertEquals(1.0f, retina.additionalUiScale, 0.001f)
        assertEquals(2.0f, retina.effectiveSystemScale, 0.001f)

        val external = DesktopDisplayScale.detect(
            baseDensity = 1.0f,
            monitorHint = DisplayMonitorHint(widthPx = 1920, heightPx = 1080, awtScaleX = 1.0f),
            osName = "Mac OS X",
        )
        assertEquals(1.0f, external.additionalUiScale, 0.001f)
        assertEquals(1.0f, external.effectiveSystemScale, 0.001f)
    }

    @Test
    fun keyboardPolicyProtectsMacCmdTabAndFormatsPlatformLabels() {
        // macOS: Cmd+Tab (Meta+Tab) MUST NOT be intercepted; Ctrl+Tab switches rooms
        assertFalse(MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs = true, isCtrlPressed = false, isMetaPressed = true))
        assertFalse(MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs = true, isCtrlPressed = true, isMetaPressed = true))
        assertTrue(MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs = true, isCtrlPressed = true, isMetaPressed = false))

        // Linux/Windows: Ctrl+Tab or Meta+Tab allowed
        assertTrue(MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs = false, isCtrlPressed = true, isMetaPressed = false))
        assertTrue(MacOsKeyboardPolicy.shouldSwitchRoomWithTab(isMacOs = false, isCtrlPressed = false, isMetaPressed = true))

        assertTrue(MacOsKeyboardPolicy.isMacCloseWindowShortcut(true, isMetaPressed = true, isCtrlPressed = false, isAltPressed = false, key = Key.W))
        assertTrue(MacOsKeyboardPolicy.isMacMinimizeWindowShortcut(true, isMetaPressed = true, isCtrlPressed = false, isAltPressed = false, key = Key.M))
        assertTrue(MacOsKeyboardPolicy.isMacHideAppShortcut(true, isMetaPressed = true, isCtrlPressed = false, isAltPressed = false, key = Key.H))
        assertTrue(MacOsKeyboardPolicy.isMacFullscreenShortcut(true, isMetaPressed = true, isCtrlPressed = true, isShiftPressed = false, key = Key.F))

        assertEquals("⌘", DesktopPlatform.primaryModifierLabel(isMacOs = true))
        assertEquals("Ctrl+", DesktopPlatform.primaryModifierLabel(isMacOs = false))
        assertEquals("⌘F", DesktopPlatform.shortcutLabel("F", shift = false, isMacOs = true))
        assertEquals("⌘⇧F", DesktopPlatform.shortcutLabel("F", shift = true, isMacOs = true))
        assertEquals("Ctrl+Shift+F", DesktopPlatform.shortcutLabel("F", shift = true, isMacOs = false))
        assertEquals("系统通知中心", DesktopPlatform.notificationBackendSummary("Mac OS X"))
    }

    @Test
    fun clipboardAndFilesHelpersPrioritizeFormatsAndParsePanelJson() {
        assertEquals(
            "image/gif",
            MacOsClipboardAndFiles.selectPreferredMacOsImageMime(listOf("image/tiff", "image/png", "image/gif")),
        )
        assertEquals(
            "image/png",
            MacOsClipboardAndFiles.selectPreferredMacOsImageMime(listOf("image/tiff", "image/jpeg", "image/png")),
        )
        assertEquals(
            "image/tiff",
            MacOsClipboardAndFiles.selectPreferredMacOsImageMime(listOf("image/tiff")),
        )

        assertEquals("png,jpg,gif", MacOsClipboardAndFiles.normalizeExtensionsCsv(listOf(".PNG", "jpg", "png", " .gif ")))

        val openSelected = MacOsClipboardAndFiles.parseOpenPanelResultJson(
            """{"cancelled":false,"paths":["/Users/tester/a.png","/Users/tester/b.gif"]}""",
        ) as NativePickResult.Selected
        assertEquals(listOf(File("/Users/tester/a.png"), File("/Users/tester/b.gif")), openSelected.files)
        assertEquals(
            NativePickResult.Cancelled,
            MacOsClipboardAndFiles.parseOpenPanelResultJson("""{"cancelled":true,"paths":[]}"""),
        )

        assertEquals(
            File("/Users/tester/out.png"),
            MacOsClipboardAndFiles.parseSavePanelResultJson("""{"cancelled":false,"path":"/Users/tester/out.png"}"""),
        )
        assertNull(MacOsClipboardAndFiles.parseSavePanelResultJson("""{"cancelled":true,"path":""}"""))

        val tmpFile = Files.createTempFile("hikaria-clip-", ".png").toFile()
        val tmpDir = Files.createTempDirectory("hikaria-clip-dir-").toFile()
        try {
            val parsedFiles = MacOsClipboardAndFiles.parseClipboardFilesJson(
                JSONArray(listOf(tmpFile.absolutePath, tmpFile.absolutePath, tmpDir.absolutePath, "/non/existent/file.txt")).toString(),
            )
            assertEquals(listOf(tmpFile), parsedFiles)
            assertEquals(listOf("open", "-R", tmpFile.absolutePath), MacOsClipboardAndFiles.buildFinderRevealCommand(tmpFile))
        } finally {
            tmpFile.delete()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun notificationAndThemeAndPermissionHelpersWorkCorrectly() {
        assertEquals("msg_m123", MacOsNotificationBackend.buildMessageNotificationId("m123"))
        assertEquals("room_-1001", MacOsNotificationBackend.buildRoomThreadId(-1001L))
        assertEquals("""hello \"world\" line1 line2""", MacOsNotificationBackend.escapeAppleScriptString("hello \"world\"\nline1\rline2"))
        val osaCmd = MacOsNotificationBackend.buildOsascriptNotificationCommand("""Title "A"""", "Line1\nLine2")
        assertEquals("osascript", osaCmd[0])
        assertEquals("-e", osaCmd[1])
        assertTrue(osaCmd[2].contains("""\"A\""""))

        assertTrue(MacOsThemeObserver.parseMacOsInterfaceStyleOutput("Dark\n"))
        assertFalse(MacOsThemeObserver.parseMacOsInterfaceStyleOutput("Light"))
        assertFalse(MacOsThemeObserver.parseMacOsInterfaceStyleOutput(null))

        assertEquals(MacOsMicAuthStatus.NOT_DETERMINED, MacOsMicAuthStatus.fromNativeCode(0))
        assertEquals(MacOsMicAuthStatus.DENIED, MacOsMicAuthStatus.fromNativeCode(2))
        assertEquals(MacOsMicAuthStatus.AUTHORIZED, MacOsMicAuthStatus.fromNativeCode(3))
        assertEquals(MacOsLoginItemState.ENABLED, MacOsLoginItemState.fromNativeCode(1))
        assertEquals(MacOsLoginItemState.REQUIRES_APPROVAL, MacOsLoginItemState.fromNativeCode(2))
    }

    @Test
    fun windowIntegrationResolvesTrafficLightInsetsAndPlatformDefaults() {
        assertEquals(WindowTitleBarMode.NATIVE, WindowTitleBarMode.defaultForPlatform(isMacOs = true))
        assertEquals(WindowTitleBarMode.HOVER_CAPSULE, WindowTitleBarMode.defaultForPlatform(isMacOs = false))
        assertEquals("融合透明标题栏（macOS 默认）", WindowTitleBarMode.NATIVE.displayLabel(isMacOs = true))

        val macFused = MacOsWindowIntegration.resolveTrafficLightSafeInsets(
            isMacOs = true,
            titleBarMode = WindowTitleBarMode.NATIVE,
            isFullscreen = false,
        )
        assertTrue(macFused.isFusedTitleBar)
        assertEquals(30, macFused.topRowPaddingDp)
        assertEquals(30, macFused.trafficLightDragStripDp)

        val macFullscreen = MacOsWindowIntegration.resolveTrafficLightSafeInsets(
            isMacOs = true,
            titleBarMode = WindowTitleBarMode.NATIVE,
            isFullscreen = true,
        )
        assertTrue(macFullscreen.isFusedTitleBar)
        assertEquals(8, macFullscreen.topRowPaddingDp)
        assertEquals(0, macFullscreen.trafficLightDragStripDp)

        val macFrameless = MacOsWindowIntegration.resolveTrafficLightSafeInsets(
            isMacOs = true,
            titleBarMode = WindowTitleBarMode.HOVER_CAPSULE,
            isFullscreen = false,
        )
        assertFalse(macFrameless.isFusedTitleBar)
        assertEquals(8, macFrameless.topRowPaddingDp)
    }

    @Test
    fun voiceEngineUsesAvfoundationAndAfplayOnMacOs() {
        val captureCmd = DesktopVoiceRecorder().let {
            DesktopVoiceRecorder::class.java
            null
        }
        assertNull(captureCmd)

        val recorder = DesktopVoiceRecorder()
        val macCapture = recorder.buildExternalCaptureCommand(
            osName = "Mac OS X",
            findExecutable = { bin ->
                when (bin) {
                    "parecord" -> "/usr/bin/parecord" // must not be picked on macOS
                    "ffmpeg" -> "/opt/homebrew/bin/ffmpeg"
                    else -> null
                }
            },
        )
        assertNotNull(macCapture)
        assertEquals("/opt/homebrew/bin/ffmpeg", macCapture!![0])
        assertTrue("-f" in macCapture && "avfoundation" in macCapture && ":default" in macCapture)
        assertFalse("pulse" in macCapture)

        val dummyAudio = File("/tmp/voice_test.ogg")
        val afplayFallback = DesktopVoicePlaybackController.resolveExternalAudioCommand(
            file = dummyAudio,
            osName = "Mac OS X",
            findExecutable = { bin -> if (bin == "afplay") "/usr/bin/afplay" else null },
        )
        assertEquals(listOf("/usr/bin/afplay", dummyAudio.absolutePath), afplayFallback)

        val linuxPlay = DesktopVoicePlaybackController.resolveExternalAudioCommand(
            file = dummyAudio,
            osName = "Linux",
            findExecutable = { bin -> if (bin == "paplay") "/usr/bin/paplay" else null },
        )
        assertEquals(listOf("/usr/bin/paplay", dummyAudio.absolutePath), linuxPlay)
    }

    @Test
    fun videoEngineFindsMacOsExecutablesByPriorityAndPersistsCustomPath() {
        val tmpRoot = Files.createTempDirectory("hikaria-ffmpeg-probe").toFile()
        try {
            val resDir = File(tmpRoot, "resources")
            val resBin = File(resDir, "bin").apply { mkdirs() }
            val extraHomebrew = File(tmpRoot, "homebrew").apply { mkdirs() }
            val customFfmpeg = File(tmpRoot, "custom-dir/ffmpeg").apply {
                parentFile.mkdirs()
                writeText("#!/bin/sh\n")
                setExecutable(true)
            }
            val resFfmpeg = File(resBin, "ffmpeg").apply {
                writeText("#!/bin/sh\n")
                setExecutable(true)
            }
            val brewFfmpeg = File(extraHomebrew, "ffmpeg").apply {
                writeText("#!/bin/sh\n")
                setExecutable(true)
            }

            // 1. Custom path wins over everything
            assertEquals(
                customFfmpeg.absolutePath,
                DesktopVideoEngine.findExecutableInPaths(
                    bin = "ffmpeg",
                    osName = "Mac OS X",
                    customPath = customFfmpeg.absolutePath,
                    appResourcesDir = resDir.absolutePath,
                    systemDirs = listOf(extraHomebrew.absolutePath),
                    pathLookup = { null },
                ),
            )

            // 2. Bundled resources/bin wins over system paths
            assertEquals(
                resFfmpeg.absolutePath,
                DesktopVideoEngine.findExecutableInPaths(
                    bin = "ffmpeg",
                    osName = "Mac OS X",
                    customPath = null,
                    appResourcesDir = resDir.absolutePath,
                    systemDirs = listOf(extraHomebrew.absolutePath),
                    pathLookup = { null },
                ),
            )

            // 3. System dir fallback works when resources/bin missing
            resFfmpeg.delete()
            assertEquals(
                brewFfmpeg.absolutePath,
                DesktopVideoEngine.findExecutableInPaths(
                    bin = "ffmpeg",
                    osName = "Mac OS X",
                    customPath = null,
                    appResourcesDir = resDir.absolutePath,
                    systemDirs = listOf(extraHomebrew.absolutePath),
                    pathLookup = { null },
                ),
            )

            // 4. DesktopPreferences persists customFfmpegPath
            val prefsFile = File(tmpRoot, "prefs.json")
            val prefs = DesktopPreferences(prefsFile)
            prefs.save(AppPreferencesState(customFfmpegPath = customFfmpeg.absolutePath))
            assertEquals(customFfmpeg.absolutePath, prefs.load().customFfmpegPath)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun macOsNotificationBackendRebindsCallbacksAcrossAccountSwitches() {
        val firstCalls = mutableListOf<String>()
        val secondCalls = mutableListOf<String>()

        MacOsNotificationBackend.init(
            onOpenRoom = { firstCalls += "open:$it" },
            onMarkRoomRead = { firstCalls += "read:$it" },
            onReplyRoom = { r, t -> firstCalls += "reply:$r:$t" },
            onPermissionChanged = { firstCalls += "perm:$it" },
        )
        MacOsNotificationBackend.init(
            onOpenRoom = { secondCalls += "open:$it" },
            onMarkRoomRead = { secondCalls += "read:$it" },
            onReplyRoom = { r, t -> secondCalls += "reply:$r:$t" },
            onPermissionChanged = { secondCalls += "perm:$it" },
        )

        MacOsNotificationBackend.handleNativeAction(roomId = -1001L, actionKind = 0)
        MacOsNotificationBackend.handleNativeAction(roomId = -1001L, actionKind = 1)
        MacOsNotificationBackend.handleNativeReply(roomId = -1001L, reply = "  hi  ")
        MacOsNotificationBackend.handleNativeAuthChanged(granted = true)
        javax.swing.SwingUtilities.invokeAndWait {}

        assertTrue("Stale first-account callbacks must not fire: $firstCalls", firstCalls.isEmpty())
        assertEquals(
            listOf("open:-1001", "read:-1001", "reply:-1001:hi", "perm:true"),
            secondCalls,
        )
    }
}
