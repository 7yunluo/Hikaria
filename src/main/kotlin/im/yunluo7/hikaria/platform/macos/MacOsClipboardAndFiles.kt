// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import im.yunluo7.hikaria.platform.ClipboardImagePayload
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.platform.NativePickResult
import org.json.JSONArray
import org.json.JSONObject
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.io.File
import java.io.FilenameFilter
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

object MacOsClipboardAndFiles {
    internal val MACOS_PASTEBOARD_MIME_PRIORITY = listOf(
        "image/gif",
        "image/png",
        "image/webp",
        "image/jpeg",
        "image/tiff",
    )

    internal fun selectPreferredMacOsImageMime(availableMimes: List<String>): String? {
        val cleaned = availableMimes.map { it.trim() }.filter { it.isNotEmpty() }
        for (preferred in MACOS_PASTEBOARD_MIME_PRIORITY) {
            val matched = cleaned.firstOrNull {
                it.substringBefore(';').trim().equals(preferred, ignoreCase = true)
            }
            if (matched != null) return matched
        }
        return null
    }

    internal fun normalizeExtensionsCsv(extensions: List<String>?): String =
        extensions.orEmpty()
            .map { it.trim().dropWhile { ch -> ch == '.' }.lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")

    internal fun parseOpenPanelResultJson(json: String?): NativePickResult {
        if (json.isNullOrBlank()) return NativePickResult.Unavailable
        return runCatching {
            val obj = JSONObject(json)
            if (obj.optBoolean("cancelled", true)) {
                return@runCatching NativePickResult.Cancelled
            }
            val arr = obj.optJSONArray("paths") ?: return@runCatching NativePickResult.Cancelled
            val files = buildList {
                for (i in 0 until arr.length()) {
                    val path = arr.optString(i, "").trim()
                    if (path.isNotEmpty()) {
                        add(File(path))
                    }
                }
            }
            if (files.isEmpty()) NativePickResult.Cancelled else NativePickResult.Selected(files)
        }.getOrDefault(NativePickResult.Unavailable)
    }

    internal fun parseSavePanelResultJson(json: String?): File? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            if (obj.optBoolean("cancelled", true)) return@runCatching null
            obj.optString("path", "").trim().takeIf { it.isNotEmpty() }?.let(::File)
        }.getOrNull()
    }

    internal fun parseClipboardFilesJson(json: String?): List<File> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            val seen = LinkedHashSet<String>()
            val result = mutableListOf<File>()
            for (i in 0 until arr.length()) {
                val path = arr.optString(i, "").trim()
                if (path.isEmpty()) continue
                val file = File(path)
                if (file.exists() && file.isFile && seen.add(file.absolutePath)) {
                    result.add(file)
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    internal fun buildFinderRevealCommand(file: File): List<String> =
        listOf("open", "-R", file.absolutePath)

    fun revealInFinder(file: File): Boolean {
        if (!MacOsNativeBridge.isMacOs()) return false
        if (MacOsNativeBridge.isAvailable() && MacOsNativeBridge.revealInFinder(file.absolutePath)) {
            return true
        }
        return runCatching {
            ProcessBuilder(buildFinderRevealCommand(file)).start()
            true
        }.getOrDefault(false)
    }

    fun pickOpenFiles(
        title: String,
        multiSelection: Boolean,
        extensions: List<String>?,
    ): List<File> {
        val extCsv = normalizeExtensionsCsv(extensions)
        if (MacOsNativeBridge.isAvailable()) {
            val json = awaitNativePanel { done ->
                MacOsNativeBridge.openPanelAsync(
                    title = title,
                    multiSelection = multiSelection,
                    directoriesOnly = false,
                    extensionsCsv = extCsv,
                    onDone = done,
                )
            }
            when (val res = parseOpenPanelResultJson(json)) {
                is NativePickResult.Selected -> return res.files
                NativePickResult.Cancelled -> return emptyList()
                NativePickResult.Unavailable -> Unit
            }
        }

        // AWT FileDialog fallback (never Swing JFileChooser on macOS)
        val allowedSet = extCsv.split(',').filter { it.isNotEmpty() }.toSet()
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
            isMultipleMode = multiSelection
            if (allowedSet.isNotEmpty()) {
                filenameFilter = FilenameFilter { _, name ->
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    ext in allowedSet
                }
            }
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
        return fallback
    }

    fun pickDirectory(title: String): File? {
        if (MacOsNativeBridge.isAvailable()) {
            val json = awaitNativePanel { done ->
                MacOsNativeBridge.openPanelAsync(
                    title = title,
                    multiSelection = false,
                    directoriesOnly = true,
                    extensionsCsv = "",
                    onDone = done,
                )
            }
            when (val res = parseOpenPanelResultJson(json)) {
                is NativePickResult.Selected -> return res.files.firstOrNull()
                NativePickResult.Cancelled -> return null
                NativePickResult.Unavailable -> Unit
            }
        }

        val prevProp = System.getProperty("apple.awt.fileDialogForDirectories")
        return try {
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
                isMultipleMode = false
                isVisible = true
            }
            val dir = dialog.directory
            val name = dialog.file
            dialog.dispose()
            if (!dir.isNullOrBlank() && !name.isNullOrBlank()) File(dir, name) else null
        } finally {
            if (prevProp == null) {
                System.clearProperty("apple.awt.fileDialogForDirectories")
            } else {
                System.setProperty("apple.awt.fileDialogForDirectories", prevProp)
            }
        }
    }

    fun pickSaveDestinationFile(defaultFileName: String): File? {
        if (MacOsNativeBridge.isAvailable()) {
            val json = awaitNativePanel { done ->
                MacOsNativeBridge.savePanelAsync(
                    title = "保存文件",
                    defaultName = defaultFileName,
                    onDone = done,
                )
            }
            val parsed = parseSavePanelResultJson(json)
            if (parsed != null) return parsed
            if (json != null) return null // Explicitly cancelled
        }

        val dialog = FileDialog(null as Frame?, "保存文件", FileDialog.SAVE).apply {
            file = defaultFileName
            isVisible = true
        }
        val dir = dialog.directory
        val name = dialog.file
        dialog.dispose()
        if (dir.isNullOrBlank() || name.isNullOrBlank()) return null
        return File(dir, name)
    }

    fun copyImageToClipboard(imageBytes: ByteArray): Boolean {
        if (!MacOsNativeBridge.isAvailable() || imageBytes.isEmpty()) return false
        val isGif = DesktopPlatform.isGifBytes(imageBytes)
        val pngBytes = DesktopPlatform.encodeImageBytesToPng(imageBytes)
        return MacOsNativeBridge.clipboardWriteImage(
            gifBytes = if (isGif) imageBytes else null,
            pngBytes = pngBytes,
        )
    }

    fun readClipboardImage(): ClipboardImagePayload? {
        if (!MacOsNativeBridge.isAvailable()) return null
        val nativeImg = MacOsNativeBridge.clipboardReadImage() ?: return null
        val finalBytes = if (nativeImg.mimeType.equals("image/tiff", ignoreCase = true)) {
            DesktopPlatform.encodeImageBytesToPng(nativeImg.bytes) ?: return null
        } else {
            nativeImg.bytes
        }
        val mime = if (nativeImg.mimeType.equals("image/tiff", ignoreCase = true)) "image/png" else nativeImg.mimeType
        return ClipboardImagePayload(
            bytes = finalBytes,
            mimeType = mime,
            extension = DesktopPlatform.extensionForImageMime(mime, finalBytes),
        )
    }

    fun readClipboardFiles(): List<File> {
        if (!MacOsNativeBridge.isAvailable()) return emptyList()
        return parseClipboardFilesJson(MacOsNativeBridge.clipboardReadFilesJson())
    }

    private fun awaitNativePanel(launcher: ((String) -> Unit) -> Boolean): String? {
        val resultRef = AtomicReference<String?>(null)
        if (SwingUtilities.isEventDispatchThread()) {
            val loop = Toolkit.getDefaultToolkit().systemEventQueue.createSecondaryLoop()
            val finished = AtomicBoolean(false)
            val started = launcher { json ->
                resultRef.set(json)
                finished.set(true)
                loop.exit()
            }
            if (!started) return null
            if (!finished.get()) {
                loop.enter()
            }
            return resultRef.get()
        }

        val latch = CountDownLatch(1)
        val started = launcher { json ->
            resultRef.set(json)
            latch.countDown()
        }
        if (!started) return null
        latch.await(10, TimeUnit.MINUTES)
        return resultRef.get()
    }
}
