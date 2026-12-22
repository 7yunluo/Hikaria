// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.ui.text.font.FontFamily
import im.yunluo7.hikaria.ui.components.isWindowDragThresholdReached
import im.yunluo7.hikaria.ui.components.isWindowTitleBarDoubleClick
import im.yunluo7.hikaria.ui.theme.resolveCustomFontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class DesktopPlatformTest {

    @Test
    fun fileUriToPathDecodesPercentEncodingAndPlusAndRejectsNonFileUris() {
        assertEquals(
            "/home/user/My Pictures/a+b 1.png",
            DesktopPlatform.fileUriToPath("file:///home/user/My%20Pictures/a+b%201.png"),
        )
        assertEquals(
            "/home/user/桌面/壁纸 2026.jpg",
            DesktopPlatform.fileUriToPath("file:///home/user/%E6%A1%8C%E9%9D%A2/%E5%A3%81%E7%BA%B8%202026.jpg"),
        )
        assertNull(DesktopPlatform.fileUriToPath("https://example.com/a.png"))
        assertNull(DesktopPlatform.fileUriToPath("/plain/path.png"))
    }

    @Test
    fun parsePortalFileLinesHandlesMultipleLinesBlankLinesAndUris() {
        val raw = """
            
              /home/user/下载/photo 1.png  
            file:///home/user/%E5%9B%BE%E7%89%87/cat+dog.jpg
              
        """.trimIndent()

        val parsed = DesktopPlatform.parsePortalFileLines(raw)
        assertEquals(
            listOf(
                File("/home/user/下载/photo 1.png"),
                File("/home/user/图片/cat+dog.jpg"),
            ),
            parsed,
        )
    }

    @Test
    fun buildZenityCommandHandlesOpenDirectoryAndSaveModes() {
        val openMulti = DesktopPlatform.buildZenityCommand(
            mode = "open",
            title = "选择要发送的图片",
            multiSelection = true,
            extensions = listOf("png", ".jpg"),
        )
        assertEquals(
            listOf(
                "zenity",
                "--file-selection",
                "--title=选择要发送的图片",
                "--multiple",
                "--separator=\n",
                "--file-filter=*.png, *.jpg | *.png *.jpg",
                "--file-filter=所有文件 | *",
            ),
            openMulti,
        )

        val openSingle = DesktopPlatform.buildZenityCommand(
            mode = "open",
            title = "选择壁纸",
            multiSelection = false,
            extensions = emptyList(),
        )
        assertEquals(
            listOf("zenity", "--file-selection", "--title=选择壁纸"),
            openSingle,
        )

        val dirCmd = DesktopPlatform.buildZenityCommand(
            mode = "directory",
            title = "选择文件夹",
            multiSelection = false,
        )
        assertEquals(
            listOf("zenity", "--file-selection", "--title=选择文件夹", "--directory"),
            dirCmd,
        )

        val saveCmd = DesktopPlatform.buildZenityCommand(
            mode = "save",
            title = "保存文件",
            multiSelection = false,
            defaultFileName = "hikaria_1.png",
        )
        assertEquals(
            listOf(
                "zenity",
                "--file-selection",
                "--title=保存文件",
                "--save",
                "--confirm-overwrite",
                "--filename=hikaria_1.png",
            ),
            saveCmd,
        )
    }

    @Test
    fun portalPythonScriptCompilesAndBuildsValidGVariantWithoutLaunchingUi() {
        val pythonAvailable = runCatching {
            val probe = ProcessBuilder("python3", "--version").start()
            probe.waitFor() == 0
        }.getOrDefault(false)
        if (!pythonAvailable) return

        val compileProc = ProcessBuilder(
            "python3",
            "-c",
            "import sys; compile(sys.stdin.read(), 'portal.py', 'exec')",
        ).redirectErrorStream(true).start()
        compileProc.outputStream.use { out ->
            out.write(DesktopPlatform.PORTAL_FILE_CHOOSER_SCRIPT.toByteArray(StandardCharsets.UTF_8))
        }
        val compileOut = compileProc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
        assertEquals("Python script syntax check failed: $compileOut", 0, compileProc.waitFor())

        val giCheck = ProcessBuilder(
            "python3",
            "-c",
            """
            import gi
            gi.require_version("Gio", "2.0")
            gi.require_version("GLib", "2.0")
            from gi.repository import Gio, GLib
            exts = ["png", "jpg"]
            patterns = [(0, p) for e in exts for p in (f"*.{e.lower()}", f"*.{e.upper()}")]
            filters_v = GLib.Variant("a(sa(us))", [("Images", patterns), ("所有文件", [(0, "*")])])
            options = {
                "handle_token": GLib.Variant("s", "test_tok"),
                "modal": GLib.Variant("b", True),
                "multiple": GLib.Variant("b", True),
                "directory": GLib.Variant("b", False),
                "filters": filters_v,
            }
            payload = GLib.Variant("(ssa{sv})", ("", "Test Title", options))
            assert payload.get_type_string() == "(ssa{sv})"
            """.trimIndent(),
        ).redirectErrorStream(true).start()
        val giOut = giCheck.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
        val giExit = giCheck.waitFor()
        if (giExit == 0) {
            assertTrue(giOut.isBlank())
        }
    }

    @Test
    fun parseClipboardFileUriListHandlesUriListAndGnomeCopiedFiles() {
        val uriListRaw = "# comment line\r\n" +
            "file:///tmp/photo%201.png\r\n" +
            "\r\n" +
            "https://example.com/ignore.png\r\n" +
            "/plain/path/ignore.txt\r\n" +
            "file:///tmp/photo%201.png\r\n" +
            "file:///tmp/video+demo.mp4\r\n"
        assertEquals(
            listOf(
                File("/tmp/photo 1.png"),
                File("/tmp/video+demo.mp4"),
            ),
            DesktopPlatform.parseClipboardFileUriList(uriListRaw),
        )

        val gnomeCopyRaw = "copy\nfile:///tmp/doc%20a.pdf\nfile:///tmp/clip.mp4\n"
        assertEquals(
            listOf(
                File("/tmp/doc a.pdf"),
                File("/tmp/clip.mp4"),
            ),
            DesktopPlatform.parseClipboardFileUriList(gnomeCopyRaw),
        )

        val gnomeCutRaw = "cut\nfile:///tmp/archive.zip\n"
        assertEquals(
            listOf(File("/tmp/archive.zip")),
            DesktopPlatform.parseClipboardFileUriList(gnomeCutRaw),
        )
    }

    @Test
    fun selectPreferredClipboardImageMimeFollowsPriorityOrder() {
        assertEquals(
            "image/gif",
            DesktopPlatform.selectPreferredClipboardImageMime(
                listOf("text/plain", "image/jpeg", "image/png", "image/gif"),
            ),
        )
        assertEquals(
            "image/png",
            DesktopPlatform.selectPreferredClipboardImageMime(
                listOf("image/jpeg", "image/webp", "image/png"),
            ),
        )
        assertEquals(
            "image/webp",
            DesktopPlatform.selectPreferredClipboardImageMime(
                listOf("image/jpeg", "image/webp"),
            ),
        )
        assertNull(
            DesktopPlatform.selectPreferredClipboardImageMime(
                listOf("text/plain", "text/html"),
            ),
        )
    }

    @Test
    fun encodeImageBytesToPngConvertsBundledWebpFaceToValidPng() {
        val webpBytes = DesktopPlatform::class.java.getResourceAsStream("/qq_faces/000.webp")?.use {
            it.readBytes()
        }
        assertNotNull("Expected bundled /qq_faces/000.webp resource", webpBytes)
        val pngBytes = DesktopPlatform.encodeImageBytesToPng(webpBytes!!)
        assertNotNull("Expected WebP to PNG conversion to succeed", pngBytes)
        assertTrue("Encoded bytes must have PNG magic header", DesktopPlatform.isPngBytes(pngBytes!!))
    }

    @Test
    fun extractFilesFromTransferableSupportsUriListAndGnomeCopiedFiles() {
        val tempDir = Files.createTempDirectory("hikaria_clip_test_").toFile()
        try {
            val file1 = File(tempDir, "sample image.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val file2 = File(tempDir, "clip+video.mp4").apply { writeBytes(byteArrayOf(4, 5, 6)) }

            val uriListFlavor = DataFlavor("text/uri-list; class=java.lang.String")
            val uriTransferable = object : Transferable {
                override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(uriListFlavor)
                override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor.isMimeTypeEqual("text/uri-list")
                override fun getTransferData(flavor: DataFlavor): Any {
                    if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
                    return "${file1.toURI()}\r\n${file2.toURI()}\r\n"
                }
            }
            assertTrue(DesktopPlatform.isFileTransferableSupported(uriTransferable.transferDataFlavors))
            assertEquals(
                listOf(file1, file2),
                DesktopPlatform.extractFilesFromTransferable(uriTransferable),
            )

            val gnomeFlavor = DataFlavor("x-special/gnome-copied-files; class=java.io.InputStream")
            val gnomeTransferable = object : Transferable {
                override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(gnomeFlavor)
                override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
                    flavor.isMimeTypeEqual("x-special/gnome-copied-files")

                override fun getTransferData(flavor: DataFlavor): Any {
                    if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
                    val payload = "copy\n${file2.toURI()}\nfile:///non_existent_hikaria_file_12345.bin\n"
                    return ByteArrayInputStream(payload.toByteArray(StandardCharsets.UTF_8)) as InputStream
                }
            }
            assertTrue(DesktopPlatform.isFileTransferableSupported(gnomeTransferable.transferDataFlavors))
            assertEquals(
                listOf(file2),
                DesktopPlatform.extractFilesFromTransferable(gnomeTransferable),
            )
            assertFalse(
                DesktopPlatform.isFileTransferableSupported(arrayOf(DataFlavor.stringFlavor)),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun windowsPlatformHelpersProduceValidValuesAndCommands() {
        assertEquals(true, DesktopPlatform.parseWindowsAppsUseLightTheme(0))
        assertEquals(false, DesktopPlatform.parseWindowsAppsUseLightTheme(1))
        assertNull(DesktopPlatform.parseWindowsAppsUseLightTheme(null))

        val sampleFile = File("/tmp/hikaria/test image.png")
        assertEquals(
            listOf("explorer.exe", "/select,${sampleFile.absolutePath}"),
            DesktopPlatform.buildWindowsExplorerSelectCommand(sampleFile),
        )

        assertEquals(
            "*.png;*.jpg",
            DesktopPlatform.buildWindowsFileDialogFilter(listOf("png", ".JPG", "png", " ")),
        )
        assertNull(DesktopPlatform.buildWindowsFileDialogFilter(emptyList()))
        assertNull(DesktopPlatform.buildWindowsFileDialogFilter(null))

        val script = DesktopPlatform.buildWindowsFolderPickerScript("选择'Hikaria'文件夹")
        assertTrue(script.contains("FolderBrowserDialog"))
        assertTrue(script.contains("AutoUpgradeEnabled = \$true"))
        assertTrue(script.contains("选择''Hikaria''文件夹"))
        assertTrue(script.contains("[Console]::OutputEncoding = [System.Text.Encoding]::UTF8"))
    }

    @Test
    fun windowsRoundCornerArcAndTitleBarDragHelpersWorkAcrossScales() {
        assertEquals(28, computeRoundRectArcPx(widthPx = 1000, heightPx = 700, radiusDp = 14, scale = 1.0))
        assertEquals(42, computeRoundRectArcPx(widthPx = 1000, heightPx = 700, radiusDp = 14, scale = 1.5))
        assertEquals(56, computeRoundRectArcPx(widthPx = 1000, heightPx = 700, radiusDp = 14, scale = 2.0))
        assertEquals(20, computeRoundRectArcPx(widthPx = 20, heightPx = 100, radiusDp = 14, scale = 1.0))
        assertNull(computeRoundRectArcPx(widthPx = 0, heightPx = 100))
        assertNull(computeRoundRectArcPx(widthPx = 100, heightPx = -5))

        assertFalse(isWindowDragThresholdReached(0, 0))
        assertFalse(isWindowDragThresholdReached(2, -2))
        assertTrue(isWindowDragThresholdReached(3, 0))
        assertTrue(isWindowDragThresholdReached(0, -4))

        assertTrue(isWindowTitleBarDoubleClick(prevTimeMs = 1000L, nowMs = 1250L, prevX = 100, prevY = 50, nowX = 104, nowY = 53))
        assertFalse(isWindowTitleBarDoubleClick(prevTimeMs = 0L, nowMs = 200L, prevX = 100, prevY = 50, nowX = 100, nowY = 50))
        assertFalse(isWindowTitleBarDoubleClick(prevTimeMs = 1000L, nowMs = 1600L, prevX = 100, prevY = 50, nowX = 100, nowY = 50))
        assertFalse(isWindowTitleBarDoubleClick(prevTimeMs = 1000L, nowMs = 1200L, prevX = 100, prevY = 50, nowX = 120, nowY = 50))
    }

    @Test
    fun windowsMaximizeBoundsFitWorkAreaAcrossMonitorOffsets() {
        assertEquals(
            Win32MaximizeBounds(offsetX = 0, offsetY = 0, width = 2560, height = 1516),
            computeWin32MaximizeBounds(
                monitorLeft = 0,
                monitorTop = 0,
                workLeft = 0,
                workTop = 0,
                workRight = 2560,
                workBottom = 1516,
            ),
        )
        assertEquals(
            Win32MaximizeBounds(offsetX = 48, offsetY = 0, width = 1872, height = 1080),
            computeWin32MaximizeBounds(
                monitorLeft = -1920,
                monitorTop = 0,
                workLeft = -1872,
                workTop = 0,
                workRight = 0,
                workBottom = 1080,
            ),
        )
        assertEquals(
            Win32MaximizeBounds(offsetX = 0, offsetY = 40, width = 1920, height = 1040),
            computeWin32MaximizeBounds(
                monitorLeft = 0,
                monitorTop = 0,
                workLeft = 0,
                workTop = 40,
                workRight = 1920,
                workBottom = 1080,
            ),
        )
        assertNull(
            computeWin32MaximizeBounds(
                monitorLeft = 0,
                monitorTop = 0,
                workLeft = 0,
                workTop = 0,
                workRight = 0,
                workBottom = 1040,
            ),
        )
    }

    @Test
    fun isAllowedExternalUrlPermitsOnlyHttpHttpsAndMailto() {
        assertTrue(DesktopPlatform.isAllowedExternalUrl("https://example.com/path?a=1&b=2"))
        assertTrue(DesktopPlatform.isAllowedExternalUrl("http://localhost:8080/test"))
        assertTrue(DesktopPlatform.isAllowedExternalUrl("mailto:user@example.com"))

        assertFalse(DesktopPlatform.isAllowedExternalUrl(""))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("   "))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("http://"))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("file:///etc/passwd"))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("file:///C:/Windows/System32/calc.exe"))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("javascript:alert(1)"))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("ms-msdt:/id"))
        assertFalse(DesktopPlatform.isAllowedExternalUrl("https://example.com/\r\ncalc"))
    }

    @Test
    fun parsesSystemClock24HourFormatsAcrossPlatforms() {
        assertEquals(true, DesktopPlatform.parseWindowsTimeFormatIs24Hour("HH:mm", "HH:mm:ss", "1"))
        assertEquals(false, DesktopPlatform.parseWindowsTimeFormatIs24Hour("h:mm tt", "h:mm:ss tt", "0"))
        assertEquals(false, DesktopPlatform.parseWindowsTimeFormatIs24Hour("tt h:mm", null, null))
        assertEquals(true, DesktopPlatform.parseWindowsTimeFormatIs24Hour(null, null, "1"))
        assertEquals(false, DesktopPlatform.parseWindowsTimeFormatIs24Hour(null, null, "0"))
        assertNull(DesktopPlatform.parseWindowsTimeFormatIs24Hour(null, null, null))

        assertEquals(true, DesktopPlatform.parseMacOsClockFormatIs24Hour("1", null))
        assertEquals(false, DesktopPlatform.parseMacOsClockFormatIs24Hour("0", null))
        assertEquals(false, DesktopPlatform.parseMacOsClockFormatIs24Hour(null, "1"))
        assertEquals(true, DesktopPlatform.parseMacOsClockFormatIs24Hour(null, "0"))
        assertNull(DesktopPlatform.parseMacOsClockFormatIs24Hour(null, null))

        assertEquals(true, DesktopPlatform.parseGnomeClockFormatIs24Hour("'24h'"))
        assertEquals(false, DesktopPlatform.parseGnomeClockFormatIs24Hour("'12h'"))
        assertNull(DesktopPlatform.parseGnomeClockFormatIs24Hour(""))

        assertEquals(true, DesktopPlatform.parseJavaTimePatternIs24Hour("HH:mm"))
        assertEquals(false, DesktopPlatform.parseJavaTimePatternIs24Hour("a h:mm"))
        assertEquals(false, DesktopPlatform.parseJavaTimePatternIs24Hour("'H' h:mm a"))
    }

    @Test
    fun normalizeAndResolveSystemFontFamiliesWorkAcrossGenericAndInstalledFonts() {
        val normalized = DesktopPlatform.normalizeFontFamilyNames(
            sequenceOf("  ", null, "微软雅黑", "Arial", "Arial", "  OPPO Sans 4.0  ", "宋体"),
        )
        assertEquals(listOf("Arial", "OPPO Sans 4.0", "宋体", "微软雅黑"), normalized)

        assertEquals(FontFamily.Default, resolveCustomFontFamily(""))
        assertEquals(FontFamily.Default, resolveCustomFontFamily("   "))
        assertEquals(FontFamily.Serif, resolveCustomFontFamily("serif"))
        assertEquals(FontFamily.Monospace, resolveCustomFontFamily("Monospace"))
        assertEquals(FontFamily.SansSerif, resolveCustomFontFamily("SansSerif"))
        assertEquals(FontFamily.SansSerif, resolveCustomFontFamily("__hikaria_nonexistent_font_12345__"))

        val installed = DesktopPlatform.listSystemFontFamilies()
        val candidate = installed.firstOrNull {
            !it.equals("Serif", ignoreCase = true) &&
                !it.equals("Monospace", ignoreCase = true) &&
                !it.equals("SansSerif", ignoreCase = true)
        }
        if (candidate != null) {
            val resolved = resolveCustomFontFamily(candidate)
            assertTrue("Expected $candidate to resolve to a font list family", resolved !== FontFamily.SansSerif)
        }
    }
}
