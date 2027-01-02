// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Shell32
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinUser
import im.yunluo7.hikaria.platform.macos.MacOsClipboardAndFiles
import im.yunluo7.hikaria.platform.macos.MacOsNativeBridge
import im.yunluo7.hikaria.platform.macos.MacOsThemeObserver
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.ClipboardOwner
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Image as SkiaImage

data class ClipboardImagePayload(
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String,
)

internal sealed interface NativePickResult {
    data class Selected(val files: List<File>) : NativePickResult
    data object Cancelled : NativePickResult
    data object Unavailable : NativePickResult
}

internal class LazyImageClipboardTransferable(
    payload: ByteArray,
    mime: String,
    private val decoder: (ByteArray) -> BufferedImage? = DesktopPlatform::decodeImageBytesToBufferedImage,
) : Transferable, ClipboardOwner {
    @Volatile
    private var payloadBytes: ByteArray? = payload
    private val rawFlavor = DataFlavor("$mime; class=java.io.InputStream")

    internal fun hasPayloadForTest(): Boolean = payloadBytes != null

    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor, rawFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
        flavor == DataFlavor.imageFlavor || flavor.isMimeTypeEqual(rawFlavor)

    override fun getTransferData(flavor: DataFlavor): Any {
        val current = payloadBytes ?: throw IOException("Clipboard image ownership lost")
        return when {
            flavor == DataFlavor.imageFlavor ->
                decoder(current) ?: throw IOException("Unable to decode clipboard image")
            flavor.isMimeTypeEqual(rawFlavor) -> ByteArrayInputStream(current)
            else -> throw UnsupportedFlavorException(flavor)
        }
    }

    override fun lostOwnership(clipboard: Clipboard?, contents: Transferable?) {
        payloadBytes = null
    }
}

object DesktopPlatform {

    internal const val PORTAL_FILE_CHOOSER_SCRIPT: String = """
import os
import sys
import urllib.parse
import uuid

try:
    import gi
    gi.require_version("Gio", "2.0")
    gi.require_version("GLib", "2.0")
    from gi.repository import Gio, GLib
except Exception:
    sys.exit(2)

mode = sys.argv[1] if len(sys.argv) > 1 else "open"
title = sys.argv[2] if len(sys.argv) > 2 else ""
multiple = (sys.argv[3].lower() == "true") if len(sys.argv) > 3 else False
default_name = sys.argv[4] if len(sys.argv) > 4 else ""
extensions_csv = sys.argv[5] if len(sys.argv) > 5 else ""

try:
    conn = Gio.bus_get_sync(Gio.BusType.SESSION, None)
    token = f"hikaria_{os.getpid()}_{uuid.uuid4().hex[:8]}"
    unique = conn.get_unique_name()
    if not unique:
        sys.exit(2)
    sender = unique.lstrip(":").replace(".", "_")
    expected_path = f"/org/freedesktop/portal/desktop/request/{sender}/{token}"

    loop = GLib.MainLoop()
    result_state = {"exit_code": 10, "paths": []}
    sub_ids = []

    def on_response(connection, sender_name, object_path, interface_name, signal_name, parameters, *_user_data):
        try:
            response, results = parameters.unpack()
            if response == 0:
                uris = results.get("uris", [])
                paths = []
                for uri in uris:
                    if isinstance(uri, str) and uri.startswith("file://"):
                        parsed = urllib.parse.urlparse(uri)
                        path = urllib.parse.unquote(parsed.path)
                        if path:
                            paths.append(path)
                if paths:
                    result_state["paths"] = paths
                    result_state["exit_code"] = 0
                else:
                    result_state["exit_code"] = 10
            else:
                result_state["exit_code"] = 10
        except Exception:
            result_state["exit_code"] = 2
        finally:
            if loop.is_running():
                loop.quit()

    sub_ids.append(
        conn.signal_subscribe(
            "org.freedesktop.portal.Desktop",
            "org.freedesktop.portal.Request",
            "Response",
            expected_path,
            None,
            Gio.DBusSignalFlags.NONE,
            on_response,
        )
    )

    options = {
        "handle_token": GLib.Variant("s", token),
        "modal": GLib.Variant("b", True),
    }

    if mode == "open":
        options["multiple"] = GLib.Variant("b", multiple)
        options["directory"] = GLib.Variant("b", False)
        exts = [e.strip().lstrip(".") for e in extensions_csv.split(",") if e.strip()]
        if exts:
            label = ", ".join(f"*.{e}" for e in exts)
            patterns = [(0, p) for e in exts for p in (f"*.{e.lower()}", f"*.{e.upper()}")]
            options["filters"] = GLib.Variant(
                "a(sa(us))",
                [
                    (label, patterns),
                    ("所有文件", [(0, "*")]),
                ],
            )
    elif mode == "directory":
        options["multiple"] = GLib.Variant("b", False)
        options["directory"] = GLib.Variant("b", True)
    elif mode == "save":
        if default_name:
            options["current_name"] = GLib.Variant("s", default_name)

    method = "SaveFile" if mode == "save" else "OpenFile"
    reply = conn.call_sync(
        "org.freedesktop.portal.Desktop",
        "/org/freedesktop/portal/desktop",
        "org.freedesktop.portal.FileChooser",
        method,
        GLib.Variant("(ssa{sv})", ("", title, options)),
        GLib.VariantType.new("(o)"),
        Gio.DBusCallFlags.NONE,
        -1,
        None,
    )
    (handle_path,) = reply.unpack()
    if handle_path and handle_path != expected_path:
        sub_ids.append(
            conn.signal_subscribe(
                "org.freedesktop.portal.Desktop",
                "org.freedesktop.portal.Request",
                "Response",
                handle_path,
                None,
                Gio.DBusSignalFlags.NONE,
                on_response,
            )
        )

    loop.run()
    for sid in sub_ids:
        conn.signal_unsubscribe(sid)
    for p in result_state["paths"]:
        print(p)
    sys.exit(result_state["exit_code"])
except Exception:
    sys.exit(2)
"""

    private fun isLinux(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        return os.contains("linux") || os.contains("nix")
    }

    private fun isWindows(): Boolean = isWindowsOs()

    fun isWindowsOs(osName: String = System.getProperty("os.name").orEmpty()): Boolean =
        osName.lowercase(Locale.US).contains("win")

    fun isMacOs(osName: String = System.getProperty("os.name").orEmpty()): Boolean =
        MacOsNativeBridge.isMacOs(osName)

    fun primaryModifierLabel(isMacOs: Boolean = isMacOs()): String =
        if (isMacOs) "⌘" else "Ctrl+"

    fun shortcutLabel(
        key: String,
        shift: Boolean = false,
        isMacOs: Boolean = isMacOs(),
    ): String = if (isMacOs) {
        if (shift) "⌘⇧$key" else "⌘$key"
    } else {
        if (shift) "Ctrl+Shift+$key" else "Ctrl+$key"
    }

    fun notificationBackendSummary(osName: String = System.getProperty("os.name").orEmpty()): String {
        val lower = osName.lowercase(Locale.US)
        return when {
            lower.contains("mac") || lower.contains("darwin") -> "系统通知中心"
            lower.contains("win") -> "Windows 原生通知与托盘气泡"
            else -> "Linux libnotify / 托盘弹窗"
        }
    }

    internal fun parseWindowsAppsUseLightTheme(value: Int?): Boolean? = when (value) {
        null -> null
        0 -> true
        else -> false
    }

    internal fun buildWindowsExplorerSelectCommand(file: File): List<String> =
        listOf("explorer.exe", "/select,${file.absolutePath}")

    internal fun buildWindowsFileDialogFilter(extensions: List<String>?): String? {
        val normalized = extensions
            .orEmpty()
            .map { it.trim().lstripDots().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (normalized.isEmpty()) return null
        return normalized.joinToString(";") { "*.$it" }
    }

    private fun String.lstripDots(): String = dropWhile { it == '.' }

    internal fun buildWindowsFolderPickerScript(title: String): String {
        val escapedTitle = title.replace("'", "''")
        return """
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Windows.Forms
            ${'$'}d = New-Object System.Windows.Forms.FolderBrowserDialog
            ${'$'}d.AutoUpgradeEnabled = ${'$'}true
            ${'$'}d.UseDescriptionForTitle = ${'$'}true
            ${'$'}d.Description = '$escapedTitle'
            if (${'$'}d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) {
                [Console]::Out.Write(${'$'}d.SelectedPath)
            }
        """.trimIndent()
    }

    internal fun isWaylandSession(env: Map<String, String> = System.getenv()): Boolean {
        if (!isLinux()) return false
        val waylandDisplay = env["WAYLAND_DISPLAY"]?.trim().orEmpty()
        val sessionType = env["XDG_SESSION_TYPE"]?.trim().orEmpty()
        return waylandDisplay.isNotEmpty() || sessionType.equals("wayland", ignoreCase = true)
    }

    internal fun parseClipboardFileUriList(raw: String, existingOnly: Boolean = false): List<File> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<File>()
        var isFirstNonBlankLine = true
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (isFirstNonBlankLine) {
                isFirstNonBlankLine = false
                if (line.equals("copy", ignoreCase = true) || line.equals("cut", ignoreCase = true)) {
                    continue
                }
            }
            if (line.startsWith("#")) continue
            val path = fileUriToPath(line) ?: continue
            val file = File(path)
            if (existingOnly && (!file.exists() || !file.isFile)) continue
            if (seen.add(file.absolutePath)) {
                result.add(file)
            }
        }
        return result
    }

    internal fun selectPreferredClipboardImageMime(availableMimes: List<String>): String? {
        val priority = listOf("image/gif", "image/png", "image/webp", "image/jpeg", "image/jpg", "image/bmp")
        val trimmed = availableMimes.map { it.trim() }.filter { it.isNotEmpty() }
        for (preferred in priority) {
            val matched = trimmed.firstOrNull { candidate ->
                candidate.substringBefore(';').trim().equals(preferred, ignoreCase = true)
            }
            if (matched != null) return matched
        }
        return null
    }

    internal fun isGifBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        val hdr = String(bytes, 0, 6, Charsets.US_ASCII)
        return hdr == "GIF87a" || hdr == "GIF89a"
    }

    internal fun isPngBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
    }

    internal fun extensionForImageMime(mimeType: String, bytes: ByteArray): String {
        val baseMime = mimeType.substringBefore(';').trim().lowercase(Locale.US)
        when (baseMime) {
            "image/gif" -> return "gif"
            "image/png" -> return "png"
            "image/webp" -> return "webp"
            "image/jpeg", "image/jpg" -> return "jpg"
            "image/bmp" -> return "bmp"
        }
        if (isGifBytes(bytes)) return "gif"
        if (bytes.size >= 12) {
            val riff = String(bytes, 0, 4, Charsets.US_ASCII)
            val webp = String(bytes, 8, 4, Charsets.US_ASCII)
            if (riff == "RIFF" && webp == "WEBP") return "webp"
        }
        if (isPngBytes(bytes)) return "png"
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "jpg"
        }
        return "png"
    }

    internal fun encodeImageBytesToPng(imageBytes: ByteArray): ByteArray? {
        if (imageBytes.isEmpty()) return null
        if (isPngBytes(imageBytes)) return imageBytes
        val skiaEncoded = runCatching {
            SkiaImage.makeFromEncoded(imageBytes).use { skiaImg ->
                skiaImg.encodeToData(EncodedImageFormat.PNG)?.use { data ->
                    data.bytes
                }
            }
        }.getOrNull()
        if (skiaEncoded != null && skiaEncoded.isNotEmpty()) return skiaEncoded

        return runCatching {
            val buffered = ByteArrayInputStream(imageBytes).use { ImageIO.read(it) } ?: return null
            ByteArrayOutputStream().use { baos ->
                if (!ImageIO.write(buffered, "png", baos)) return null
                baos.toByteArray().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    internal fun decodeImageBytesToBufferedImage(imageBytes: ByteArray): BufferedImage? {
        if (imageBytes.isEmpty()) return null
        val direct = runCatching {
            ByteArrayInputStream(imageBytes).use { ImageIO.read(it) }
        }.getOrNull()
        if (direct != null) return direct

        val pngBytes = encodeImageBytesToPng(imageBytes) ?: return null
        return runCatching {
            ByteArrayInputStream(pngBytes).use { ImageIO.read(it) }
        }.getOrNull()
    }

    internal fun isFileTransferableSupported(flavors: Array<DataFlavor>): Boolean =
        flavors.any { flavor ->
            flavor == DataFlavor.javaFileListFlavor ||
                flavor.isMimeTypeEqual("text/uri-list") ||
                flavor.isMimeTypeEqual("x-special/gnome-copied-files") ||
                flavor.isMimeTypeEqual("public.file-url")
        }

    internal fun extractFilesFromTransferable(transferable: Transferable): List<File> {
        if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            val files = runCatching {
                @Suppress("UNCHECKED_CAST")
                (transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                    ?.filterIsInstance<File>()
                    ?.filter { it.exists() && it.isFile }
                    .orEmpty()
            }.getOrDefault(emptyList())
            if (files.isNotEmpty()) return files
        }

        val flavors = transferable.transferDataFlavors
        for (targetMime in listOf("text/uri-list", "x-special/gnome-copied-files", "public.file-url")) {
            val candidates = flavors.filter { it.isMimeTypeEqual(targetMime) }
            for (flavor in candidates) {
                val rawText = runCatching {
                    when (val data = transferable.getTransferData(flavor)) {
                        is String -> data
                        is Reader -> data.use { it.readText() }
                        is InputStream -> data.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                        else -> null
                    }
                }.getOrNull() ?: continue
                val parsed = parseClipboardFileUriList(rawText, existingOnly = true)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun runProcessWriteBytes(cmd: List<String>, payload: ByteArray, timeoutSeconds: Long = 3L): Boolean =
        runCatching {
            val proc = ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            proc.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        }.getOrDefault(false)

    private fun runProcessCaptureBytes(cmd: List<String>, timeoutSeconds: Long = 2L): ByteArray? =
        runCatching {
            val proc = ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val stdoutFuture = CompletableFuture.supplyAsync {
                proc.inputStream.use { it.readBytes() }
            }
            val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                stdoutFuture.cancel(true)
                return null
            }
            if (proc.exitValue() != 0) {
                stdoutFuture.cancel(true)
                return null
            }
            stdoutFuture.get(1, TimeUnit.SECONDS)
        }.getOrNull()

    private fun runProcessCaptureLines(cmd: List<String>, timeoutSeconds: Long = 2L): List<String> {
        val bytes = runProcessCaptureBytes(cmd, timeoutSeconds) ?: return emptyList()
        return String(bytes, StandardCharsets.UTF_8)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    internal fun fileUriToPath(uri: String): String? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith("file:/")) return null
        val pathPart = runCatching {
            val parsed = URI(trimmed)
            parsed.rawPath
        }.getOrNull() ?: run {
            val afterScheme = if (trimmed.startsWith("file://")) {
                trimmed.removePrefix("file://")
            } else {
                trimmed.removePrefix("file:")
            }
            when {
                afterScheme.startsWith("/") -> afterScheme
                afterScheme.startsWith("localhost/") -> "/" + afterScheme.removePrefix("localhost/")
                else -> {
                    val slashIdx = afterScheme.indexOf('/')
                    if (slashIdx >= 0) afterScheme.substring(slashIdx) else null
                }
            }
        } ?: return null
        if (pathPart.isEmpty()) return null
        return runCatching {
            URLDecoder.decode(pathPart.replace("+", "%2B"), StandardCharsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    internal fun parsePortalFileLines(stdout: String): List<File> =
        stdout.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val resolved = if (line.startsWith("file://")) fileUriToPath(line) else line
                resolved?.takeIf { it.isNotEmpty() }?.let(::File)
            }
            .toList()

    internal fun buildZenityCommand(
        mode: String,
        title: String,
        multiSelection: Boolean,
        defaultFileName: String? = null,
        extensions: List<String>? = null,
    ): List<String> = buildList {
        add("zenity")
        add("--file-selection")
        add("--title=$title")
        when (mode) {
            "open" -> {
                if (multiSelection) {
                    add("--multiple")
                    add("--separator=\n")
                }
                val cleanExts = extensions.orEmpty()
                    .map { it.trim().trimStart('.') }
                    .filter { it.isNotEmpty() }
                if (cleanExts.isNotEmpty()) {
                    val label = cleanExts.joinToString(", ") { "*.$it" }
                    val patterns = cleanExts.joinToString(" ") { "*.$it" }
                    add("--file-filter=$label | $patterns")
                    add("--file-filter=所有文件 | *")
                }
            }
            "directory" -> {
                add("--directory")
            }
            "save" -> {
                add("--save")
                add("--confirm-overwrite")
                if (!defaultFileName.isNullOrBlank()) {
                    add("--filename=$defaultFileName")
                }
            }
        }
    }

    private fun pickViaPortal(
        mode: String,
        title: String,
        multiSelection: Boolean,
        defaultFileName: String? = null,
        extensions: List<String>? = null,
    ): NativePickResult = runCatching {
        val cleanExts = extensions.orEmpty()
            .map { it.trim().trimStart('.') }
            .filter { it.isNotEmpty() }
            .joinToString(",")
        val proc = ProcessBuilder(
            "python3",
            "-c",
            PORTAL_FILE_CHOOSER_SCRIPT,
            mode,
            title,
            multiSelection.toString(),
            defaultFileName.orEmpty(),
            cleanExts,
        ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val stdout = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
        when (proc.waitFor()) {
            0 -> {
                val files = parsePortalFileLines(stdout)
                if (files.isEmpty()) NativePickResult.Cancelled else NativePickResult.Selected(files)
            }
            10 -> NativePickResult.Cancelled
            else -> NativePickResult.Unavailable
        }
    }.getOrDefault(NativePickResult.Unavailable)

    private fun pickViaZenity(
        mode: String,
        title: String,
        multiSelection: Boolean,
        defaultFileName: String? = null,
        extensions: List<String>? = null,
    ): NativePickResult = runCatching {
        val pb = ProcessBuilder(
            buildZenityCommand(
                mode = mode,
                title = title,
                multiSelection = multiSelection,
                defaultFileName = defaultFileName,
                extensions = extensions,
            ),
        ).redirectError(ProcessBuilder.Redirect.DISCARD)
        pb.environment()["GTK_USE_PORTAL"] = "1"
        val proc = pb.start()
        val stdout = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
        when (proc.waitFor()) {
            0 -> {
                val files = parsePortalFileLines(stdout)
                if (files.isEmpty()) NativePickResult.Cancelled else NativePickResult.Selected(files)
            }
            1 -> NativePickResult.Cancelled
            else -> NativePickResult.Unavailable
        }
    }.getOrDefault(NativePickResult.Unavailable)

    private fun pickNativeLinux(
        mode: String,
        title: String,
        multiSelection: Boolean,
        defaultFileName: String? = null,
        extensions: List<String>? = null,
    ): NativePickResult {
        val portalResult = pickViaPortal(
            mode = mode,
            title = title,
            multiSelection = multiSelection,
            defaultFileName = defaultFileName,
            extensions = extensions,
        )
        if (portalResult !is NativePickResult.Unavailable) return portalResult
        return pickViaZenity(
            mode = mode,
            title = title,
            multiSelection = multiSelection,
            defaultFileName = defaultFileName,
            extensions = extensions,
        )
    }

    private val ALLOWED_EXTERNAL_URL_SCHEMES = setOf("http", "https", "mailto")

    internal fun isAllowedExternalUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        if (clean.any { it == '\r' || it == '\n' || it == '\u0000' }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme !in ALLOWED_EXTERNAL_URL_SCHEMES) return false
        if (scheme == "http" || scheme == "https") {
            if (uri.host.isNullOrBlank()) return false
        }
        return true
    }

    private fun openWithWindowsShell(target: String): Boolean = runCatching {
        val hInst = Shell32.INSTANCE.ShellExecute(
            null,
            "open",
            target,
            null,
            null,
            WinUser.SW_SHOWNORMAL,
        )
        (hInst?.toLong() ?: 0L) > 32L
    }.getOrDefault(false)

    fun openUrlInBrowser(url: String): Boolean {
        val clean = url.trim()
        if (!isAllowedExternalUrl(clean)) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        if (isLinux()) {
            val xdgOpened = runCatching {
                ProcessBuilder("xdg-open", clean).start()
                true
            }.getOrDefault(false)
            if (xdgOpened) return true
        }

        val awtOpened = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (awtOpened) return true

        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (os.contains("win")) {
            return openWithWindowsShell(clean)
        }
        val cmd = when {
            os.contains("linux") || os.contains("nix") -> listOf("xdg-open", clean)
            os.contains("mac") || os.contains("darwin") -> listOf("open", clean)
            else -> return false
        }
        return runCatching {
            ProcessBuilder(cmd).start()
            true
        }.getOrDefault(false)
    }

    fun openFileWithSystem(file: File): Boolean {
        if (!file.exists()) return false
        if (isLinux()) {
            val xdgOpened = runCatching {
                ProcessBuilder("xdg-open", file.absolutePath).start()
                true
            }.getOrDefault(false)
            if (xdgOpened) return true
        }

        val awtOpened = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (awtOpened) return true

        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (os.contains("win")) {
            return openWithWindowsShell(file.absolutePath)
        }
        val cmd = when {
            os.contains("linux") || os.contains("nix") -> listOf("xdg-open", file.absolutePath)
            os.contains("mac") || os.contains("darwin") -> listOf("open", file.absolutePath)
            else -> return false
        }
        return runCatching {
            ProcessBuilder(cmd).start()
            true
        }.getOrDefault(false)
    }

    fun openDirectoryInFileManager(dirOrFile: File): Boolean {
        if (isLinux() && dirOrFile.isFile) {
            val shown = runCatching {
                val escapedUri = dirOrFile.toURI().toString().replace("'", "\\'")
                val proc = ProcessBuilder(
                    "gdbus",
                    "call",
                    "--session",
                    "--dest",
                    "org.freedesktop.FileManager1",
                    "--object-path",
                    "/org/freedesktop/FileManager1",
                    "--method",
                    "org.freedesktop.FileManager1.ShowItems",
                    "['$escapedUri']",
                    "",
                ).redirectErrorStream(true).start()
                proc.waitFor(2, TimeUnit.SECONDS) && proc.exitValue() == 0
            }.getOrDefault(false)
            if (shown) return true
        }
        if (isWindows() && dirOrFile.isFile) {
            val selected = runCatching {
                ProcessBuilder(buildWindowsExplorerSelectCommand(dirOrFile)).start()
                true
            }.getOrDefault(false)
            if (selected) return true
        }
        if (isMacOs() && dirOrFile.isFile) {
            if (MacOsClipboardAndFiles.revealInFinder(dirOrFile)) return true
        }
        val target = if (dirOrFile.isDirectory) dirOrFile else (dirOrFile.parentFile ?: dirOrFile)
        return openFileWithSystem(target)
    }

    private fun pickSaveDestinationFile(defaultFileName: String): Result<File> = runCatching {
        if (isMacOs()) {
            val outFile = MacOsClipboardAndFiles.pickSaveDestinationFile(defaultFileName)
                ?: error("已取消保存")
            outFile.parentFile?.mkdirs()
            return@runCatching outFile
        }
        if (isLinux()) {
            when (
                val native = pickNativeLinux(
                    mode = "save",
                    title = "保存文件",
                    multiSelection = false,
                    defaultFileName = defaultFileName,
                    extensions = null,
                )
            ) {
                is NativePickResult.Selected -> {
                    val outFile = native.files.firstOrNull() ?: error("已取消保存")
                    outFile.parentFile?.mkdirs()
                    return@runCatching outFile
                }
                NativePickResult.Cancelled -> error("已取消保存")
                NativePickResult.Unavailable -> Unit
            }
        }

        val dialog = FileDialog(null as Frame?, "保存文件", FileDialog.SAVE).apply {
            file = defaultFileName
            isVisible = true
        }
        val dir = dialog.directory
        val name = dialog.file
        dialog.dispose()
        if (dir.isNullOrBlank() || name.isNullOrBlank()) {
            error("已取消保存")
        }
        val outFile = File(dir, name)
        outFile.parentFile?.mkdirs()
        outFile
    }

    fun saveBytesToFile(defaultFileName: String, bytes: ByteArray): Result<File> =
        pickSaveDestinationFile(defaultFileName).mapCatching { outFile ->
            outFile.writeBytes(bytes)
            outFile
        }

    fun saveFileToDestination(defaultFileName: String, sourceFile: File): Result<File> =
        pickSaveDestinationFile(defaultFileName).mapCatching { outFile ->
            sourceFile.inputStream().buffered().use { input ->
                outFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            outFile
        }

    fun pickOpenFiles(
        title: String = "选择文件",
        multiSelection: Boolean = true,
        extensions: List<String>? = null,
    ): List<File> = runCatching {
        if (isMacOs()) {
            return@runCatching MacOsClipboardAndFiles.pickOpenFiles(
                title = title,
                multiSelection = multiSelection,
                extensions = extensions,
            )
        }
        if (isLinux()) {
            when (
                val native = pickNativeLinux(
                    mode = "open",
                    title = title,
                    multiSelection = multiSelection,
                    defaultFileName = null,
                    extensions = extensions,
                )
            ) {
                is NativePickResult.Selected -> return@runCatching native.files
                NativePickResult.Cancelled -> return@runCatching emptyList()
                NativePickResult.Unavailable -> Unit
            }
        }

        if (isWindows()) {
            val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
                isMultipleMode = multiSelection
                buildWindowsFileDialogFilter(extensions)?.let { file = it }
                isVisible = true
            }
            val files = dialog.files?.toList().orEmpty()
            val fallback = if (files.isEmpty()) {
                val dir = dialog.directory
                val name = dialog.file
                if (!dir.isNullOrBlank() && !name.isNullOrBlank()) listOf(File(dir, name)) else emptyList()
            } else {
                files
            }
            dialog.dispose()
            return@runCatching fallback
        }

        val chooser = JFileChooser().apply {
            dialogTitle = title
            isMultiSelectionEnabled = multiSelection
            fileSelectionMode = JFileChooser.FILES_ONLY
            if (!extensions.isNullOrEmpty()) {
                fileFilter = FileNameExtensionFilter(
                    extensions.joinToString(", ") { "*.$it" },
                    *extensions.toTypedArray(),
                )
            }
        }
        val res = chooser.showOpenDialog(null)
        if (res != JFileChooser.APPROVE_OPTION) {
            emptyList()
        } else if (multiSelection) {
            chooser.selectedFiles?.toList().orEmpty()
        } else {
            listOfNotNull(chooser.selectedFile)
        }
    }.getOrDefault(emptyList())

    fun pickDirectory(title: String = "选择文件夹"): File? = runCatching {
        if (isMacOs()) {
            return@runCatching MacOsClipboardAndFiles.pickDirectory(title)
        }
        if (isLinux()) {
            when (
                val native = pickNativeLinux(
                    mode = "directory",
                    title = title,
                    multiSelection = false,
                    defaultFileName = null,
                    extensions = null,
                )
            ) {
                is NativePickResult.Selected -> return@runCatching native.files.firstOrNull()
                NativePickResult.Cancelled -> return@runCatching null
                NativePickResult.Unavailable -> Unit
            }
        }

        if (isWindows()) {
            val psResult = runCatching {
                val proc = ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-STA",
                    "-Command",
                    buildWindowsFolderPickerScript(title),
                ).start()
                val out = proc.inputStream.bufferedReader(StandardCharsets.UTF_8).readText().trim()
                val exit = proc.waitFor()
                if (exit == 0) {
                    val picked = out.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.isDirectory }
                    true to picked
                } else {
                    false to null
                }
            }.getOrNull()
            if (psResult != null && psResult.first) {
                return@runCatching psResult.second
            }
        }

        val chooser = JFileChooser().apply {
            dialogTitle = title
            isMultiSelectionEnabled = false
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        }
        val res = chooser.showOpenDialog(null)
        if (res == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }.getOrNull()

    fun copyTextToClipboard(text: String): Boolean = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        clipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)

    fun copyImageToClipboard(imageBytes: ByteArray): Boolean = runCatching {
        if (imageBytes.isEmpty()) return@runCatching false
        if (isMacOs()) {
            if (MacOsClipboardAndFiles.copyImageToClipboard(imageBytes)) {
                return@runCatching true
            }
        }
        val isGif = isGifBytes(imageBytes)
        val mime = if (isGif) "image/gif" else "image/png"
        val payload = if (isGif) imageBytes else (encodeImageBytesToPng(imageBytes) ?: return@runCatching false)

        if (isWaylandSession()) {
            if (runProcessWriteBytes(listOf("wl-copy", "--type", mime), payload, timeoutSeconds = 3L)) {
                return@runCatching true
            }
        }

        if (isLinux()) {
            if (runProcessWriteBytes(listOf("xclip", "-selection", "clipboard", "-t", mime, "-i"), payload, timeoutSeconds = 3L)) {
                return@runCatching true
            }
        }

        val headerValid = runCatching {
            Data.makeFromBytes(payload).use { data ->
                Codec.makeFromData(data).use { codec ->
                    codec.width > 0 && codec.height > 0
                }
            }
        }.getOrDefault(false)
        if (!headerValid) return@runCatching false

        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val transferable = LazyImageClipboardTransferable(payload = payload, mime = mime)
        clipboard.setContents(transferable, transferable)
        true
    }.getOrDefault(false)

    fun readClipboardFiles(): List<File> = runCatching<List<File>> {
        if (isMacOs()) {
            val macFiles = MacOsClipboardAndFiles.readClipboardFiles()
            if (macFiles.isNotEmpty()) return@runCatching macFiles
        }
        if (isWaylandSession()) {
            val types = runProcessCaptureLines(listOf("wl-paste", "--list-types"), timeoutSeconds = 2L)
            val uriType = listOf("text/uri-list", "x-special/gnome-copied-files").firstOrNull { target ->
                types.any { it.substringBefore(';').trim().equals(target, ignoreCase = true) }
            }
            if (uriType != null) {
                val raw = runProcessCaptureBytes(
                    listOf("wl-paste", "--no-newline", "--type", uriType),
                    timeoutSeconds = 2L,
                )?.let { String(it, StandardCharsets.UTF_8) }
                if (!raw.isNullOrBlank()) {
                    val files = parseClipboardFileUriList(raw, existingOnly = true)
                    if (files.isNotEmpty()) return@runCatching files
                }
            }
        }

        val contents = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()
        if (contents != null) {
            val awtFiles = extractFilesFromTransferable(contents)
            if (awtFiles.isNotEmpty()) return@runCatching awtFiles
        }

        if (isLinux()) {
            val targets = runProcessCaptureLines(
                listOf("xclip", "-selection", "clipboard", "-o", "-t", "TARGETS"),
                timeoutSeconds = 2L,
            )
            val uriType = listOf("text/uri-list", "x-special/gnome-copied-files").firstOrNull { target ->
                targets.any { it.substringBefore(';').trim().equals(target, ignoreCase = true) }
            }
            if (uriType != null) {
                val raw = runProcessCaptureBytes(
                    listOf("xclip", "-selection", "clipboard", "-o", "-t", uriType),
                    timeoutSeconds = 2L,
                )?.let { String(it, StandardCharsets.UTF_8) }
                if (!raw.isNullOrBlank()) {
                    val files = parseClipboardFileUriList(raw, existingOnly = true)
                    if (files.isNotEmpty()) return@runCatching files
                }
            }
        }

        emptyList()
    }.getOrDefault(emptyList())

    fun readClipboardImage(): ClipboardImagePayload? = runCatching<ClipboardImagePayload?> {
        if (isMacOs()) {
            MacOsClipboardAndFiles.readClipboardImage()?.let { return@runCatching it }
        }
        if (isWaylandSession()) {
            val types = runProcessCaptureLines(listOf("wl-paste", "--list-types"), timeoutSeconds = 2L)
            val mime = selectPreferredClipboardImageMime(types)
            if (mime != null) {
                val bytes = runProcessCaptureBytes(
                    listOf("wl-paste", "--type", mime),
                    timeoutSeconds = 5L,
                )
                if (bytes != null && bytes.isNotEmpty()) {
                    return@runCatching ClipboardImagePayload(
                        bytes = bytes,
                        mimeType = mime,
                        extension = extensionForImageMime(mime, bytes),
                    )
                }
            }
        }

        val contents = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()
        if (contents != null) {
            val streamFlavors = contents.transferDataFlavors.filter { flavor ->
                flavor.primaryType.equals("image", ignoreCase = true) &&
                    InputStream::class.java.isAssignableFrom(flavor.representationClass)
            }
            val preferredStreamMime = selectPreferredClipboardImageMime(streamFlavors.map { it.mimeType })
            if (preferredStreamMime != null) {
                val matchedFlavor = streamFlavors.firstOrNull {
                    it.mimeType.equals(preferredStreamMime, ignoreCase = true)
                } ?: streamFlavors.firstOrNull {
                    it.mimeType.substringBefore(';').trim().equals(
                        preferredStreamMime.substringBefore(';').trim(),
                        ignoreCase = true,
                    )
                }
                if (matchedFlavor != null) {
                    val bytes = runCatching {
                        (contents.getTransferData(matchedFlavor) as? InputStream)?.use { it.readBytes() }
                    }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val baseMime = matchedFlavor.mimeType.substringBefore(';').trim()
                        return@runCatching ClipboardImagePayload(
                            bytes = bytes,
                            mimeType = baseMime,
                            extension = extensionForImageMime(baseMime, bytes),
                        )
                    }
                }
            }

            if (contents.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                val awtImage = contents.getTransferData(DataFlavor.imageFlavor) as? Image
                if (awtImage != null) {
                    val w = awtImage.getWidth(null)
                    val h = awtImage.getHeight(null)
                    if (w > 0 && h > 0) {
                        val buffered = if (awtImage is BufferedImage) {
                            awtImage
                        } else {
                            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { dst ->
                                val g = dst.createGraphics()
                                g.drawImage(awtImage, 0, 0, null)
                                g.dispose()
                            }
                        }
                        val pngBytes = ByteArrayOutputStream().use { baos ->
                            ImageIO.write(buffered, "png", baos)
                            baos.toByteArray()
                        }
                        if (pngBytes.isNotEmpty()) {
                            return@runCatching ClipboardImagePayload(
                                bytes = pngBytes,
                                mimeType = "image/png",
                                extension = "png",
                            )
                        }
                    }
                }
            }
        }

        if (isLinux()) {
            val targets = runProcessCaptureLines(
                listOf("xclip", "-selection", "clipboard", "-o", "-t", "TARGETS"),
                timeoutSeconds = 2L,
            )
            val mime = selectPreferredClipboardImageMime(targets)
            if (mime != null) {
                val bytes = runProcessCaptureBytes(
                    listOf("xclip", "-selection", "clipboard", "-o", "-t", mime),
                    timeoutSeconds = 5L,
                )
                if (bytes != null && bytes.isNotEmpty()) {
                    return@runCatching ClipboardImagePayload(
                        bytes = bytes,
                        mimeType = mime,
                        extension = extensionForImageMime(mime, bytes),
                    )
                }
            }
        }

        null
    }.getOrNull()

    fun readClipboardImagePngBytes(): ByteArray? {
        val payload = readClipboardImage() ?: return null
        return if (isPngBytes(payload.bytes)) payload.bytes else encodeImageBytesToPng(payload.bytes)
    }

    @Volatile
    private var cachedSystemFontFamilies: List<String>? = null

    internal fun normalizeFontFamilyNames(rawNames: Sequence<String?>): List<String> =
        rawNames
            .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()
            .toList()

    fun listSystemFontFamilies(): List<String> {
        cachedSystemFontFamilies?.let { return it }
        // 优先使用 Skia FontMgr（Windows 下为 DirectWrite），与 Compose 渲染引擎一致且能枚举可变字体
        val skiaLoaded = runCatching {
            val fontMgr = FontMgr.default
            val count = fontMgr.familiesCount
            normalizeFontFamilyNames(
                (0 until count).asSequence().map { index -> fontMgr.getFamilyName(index) },
            )
        }.getOrDefault(emptyList())
        val loaded = skiaLoaded.ifEmpty {
            runCatching {
                normalizeFontFamilyNames(
                    java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .availableFontFamilyNames
                        .asSequence(),
                )
            }.getOrDefault(emptyList())
        }
        if (loaded.isNotEmpty()) {
            cachedSystemFontFamilies = loaded
        }
        return loaded
    }

    fun detectSystemDarkTheme(): Boolean? {
        if (isMacOs()) {
            return MacOsThemeObserver.detectDarkTheme()
        }
        if (isWindows()) {
            val raw = runCatching {
                val keyPath = "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"
                Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, keyPath, "AppsUseLightTheme")
            }.getOrNull()
            return parseWindowsAppsUseLightTheme(raw)
        }
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (!os.contains("linux") && !os.contains("nix")) {
            return null
        }

        // 1. freedesktop / GNOME xdg-desktop-portal color-scheme
        val colorScheme = runCatching {
            val proc = ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText().trim().lowercase(Locale.US)
            if (proc.waitFor() == 0) out else ""
        }.getOrDefault("")
        if (colorScheme.contains("prefer-dark")) return true
        if (colorScheme.contains("prefer-light")) return false

        // 2. GTK_THEME / gtk-theme
        val envGtk = System.getenv("GTK_THEME").orEmpty().lowercase(Locale.US)
        if (envGtk.contains("dark")) return true
        val gsettingsGtk = runCatching {
            val proc = ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "gtk-theme")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText().trim().lowercase(Locale.US)
            if (proc.waitFor() == 0) out else ""
        }.getOrDefault("")
        if (gsettingsGtk.contains("dark")) return true

        // 3. KDE Plasma kdeglobals ColorScheme
        val kdeGlobals = File(System.getProperty("user.home").orEmpty(), ".config/kdeglobals")
        if (kdeGlobals.exists() && kdeGlobals.isFile) {
            val line = runCatching {
                kdeGlobals.readLines().firstOrNull {
                    val t = it.trim()
                    t.startsWith("ColorScheme=", ignoreCase = true) ||
                        t.startsWith("LookAndFeelPackage=", ignoreCase = true)
                }?.lowercase(Locale.US).orEmpty()
            }.getOrDefault("")
            if (line.contains("dark") || line.contains("breezedark")) return true
            if (line.contains("breeze") && !line.contains("dark")) return false
        }
        return null
    }

    internal fun parseWindowsTimeFormatIs24Hour(
        shortTime: String?,
        timeFormat: String?,
        iTime: String?,
    ): Boolean? {
        for (raw in listOf(shortTime, timeFormat)) {
            val parsed = parseClockPatternHourSymbol(raw)
            if (parsed != null) return parsed
        }
        return when (iTime?.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }

    internal fun parseMacOsClockFormatIs24Hour(
        force24Hour: String?,
        force12Hour: String?,
    ): Boolean? {
        when (force24Hour?.trim()?.lowercase(Locale.US)) {
            "1", "true", "yes" -> return true
            "0", "false", "no" -> return false
        }
        when (force12Hour?.trim()?.lowercase(Locale.US)) {
            "1", "true", "yes" -> return false
            "0", "false", "no" -> return true
        }
        return null
    }

    internal fun parseGnomeClockFormatIs24Hour(raw: String?): Boolean? =
        when (raw?.trim()?.trim('\'', '"')?.lowercase(Locale.US)) {
            "24h" -> true
            "12h" -> false
            else -> null
        }

    internal fun parseJavaTimePatternIs24Hour(pattern: String?): Boolean? =
        parseClockPatternHourSymbol(pattern, includeJavaTokens = true)

    private fun parseClockPatternHourSymbol(
        pattern: String?,
        includeJavaTokens: Boolean = false,
    ): Boolean? {
        if (pattern.isNullOrBlank()) return null
        var inQuote = false
        var has24 = false
        var has12 = false
        for (ch in pattern) {
            if (ch == '\'') {
                inQuote = !inQuote
                continue
            }
            if (inQuote) continue
            when {
                ch == 'H' || (includeJavaTokens && ch == 'k') -> has24 = true
                ch == 'h' || (includeJavaTokens && (ch == 'K' || ch == 'a')) -> has12 = true
            }
        }
        return when {
            has24 -> true
            has12 -> false
            else -> null
        }
    }

    fun detectJvmLocale24HourFormat(locale: Locale = Locale.getDefault()): Boolean {
        val pattern = runCatching {
            (DateFormat.getTimeInstance(DateFormat.SHORT, locale) as? SimpleDateFormat)?.toPattern()
        }.getOrNull()
        return parseJavaTimePatternIs24Hour(pattern) ?: true
    }

    fun detectSystem24HourFormat(locale: Locale = Locale.getDefault()): Boolean {
        if (isWindows()) {
            val keyPath = "Control Panel\\International"
            val shortTime = runCatching {
                Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, keyPath, "sShortTime")
            }.getOrNull()
            parseClockPatternHourSymbol(shortTime)?.let { return it }
            val timeFormat = runCatching {
                Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, keyPath, "sTimeFormat")
            }.getOrNull()
            val iTime = if (parseClockPatternHourSymbol(timeFormat) == null) {
                runCatching {
                    Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, keyPath, "iTime")
                }.getOrNull()
            } else {
                null
            }
            val detected = parseWindowsTimeFormatIs24Hour(shortTime, timeFormat, iTime)
            if (detected != null) return detected
        } else if (isMacOs()) {
            val force24 = runProcessCaptureLines(listOf("defaults", "read", "-g", "AppleICUForce24HourTime"), timeoutSeconds = 1L)
                .firstOrNull()
            val force12 = if (force24 == null) {
                runProcessCaptureLines(listOf("defaults", "read", "-g", "AppleICUForce12HourTime"), timeoutSeconds = 1L)
                    .firstOrNull()
            } else {
                null
            }
            val detected = parseMacOsClockFormatIs24Hour(force24, force12)
            if (detected != null) return detected
        } else if (isLinux()) {
            val gnomeClock = runProcessCaptureLines(
                listOf("gsettings", "get", "org.gnome.desktop.interface", "clock-format"),
                timeoutSeconds = 1L,
            ).firstOrNull()
            val detected = parseGnomeClockFormatIs24Hour(gnomeClock)
            if (detected != null) return detected
        }
        return detectJvmLocale24HourFormat(locale)
    }

    fun guessMimeType(file: File): String {
        val probed = runCatching { Files.probeContentType(file.toPath()) }.getOrNull()
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
        if (probed != null) return probed

        return when (file.extension.lowercase(Locale.US)) {
            "png" -> "image/png"
            "jpg", "jpeg", "jfif" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "svg" -> "image/svg+xml"
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "flv" -> "video/x-flv"
            "wmv" -> "video/x-ms-wmv"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "amr" -> "audio/amr"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt", "md", "log" -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
