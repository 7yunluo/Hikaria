// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import im.yunluo7.hikaria.data.ImageContainerInspector
import im.yunluo7.hikaria.data.readBoundedBytesOrThrow
import java.awt.Image
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.Reader
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import javax.imageio.ImageIO

enum class ExternalDropHintKind {
    FILES,
    IMAGE,
    TEXT,
    MIXED_OR_GENERIC,
}

sealed interface ExternalDropPayload {
    data class Files(
        val files: List<File>,
        val skippedDirectories: Int = 0,
    ) : ExternalDropPayload

    data class DirectoriesOnly(
        val count: Int,
    ) : ExternalDropPayload

    data class ImageBytes(
        val bytes: ByteArray,
        val mimeType: String,
        val extension: String,
        val suggestedName: String? = null,
    ) : ExternalDropPayload {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ImageBytes) return false
            return bytes.contentEquals(other.bytes) &&
                mimeType == other.mimeType &&
                extension == other.extension &&
                suggestedName == other.suggestedName
        }

        override fun hashCode(): Int {
            var result = bytes.contentHashCode()
            result = 31 * result + mimeType.hashCode()
            result = 31 * result + extension.hashCode()
            result = 31 * result + (suggestedName?.hashCode() ?: 0)
            return result
        }
    }

    data class RemoteImageUrl(
        val url: String,
        val fallbackText: String? = null,
    ) : ExternalDropPayload

    data class Text(
        val text: String,
    ) : ExternalDropPayload
}

object DesktopExternalDropCodec {

    private const val MAX_EXTERNAL_DROP_IMAGE_BYTES = 50L * 1024L * 1024L

    private val FILE_LIST_URI_MIMES = listOf(
        "text/uri-list",
        "x-special/gnome-copied-files",
        "public.file-url",
    )

    private val IMG_TAG_REGEX = Regex(
        pattern = """<img\b[^>]*>""",
        option = RegexOption.IGNORE_CASE,
    )

    private val IMG_SRC_ATTR_REGEX = Regex(
        pattern = """\bsrc\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        option = RegexOption.IGNORE_CASE,
    )

    private val IMG_ALT_ATTR_REGEX = Regex(
        pattern = """\balt\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        option = RegexOption.IGNORE_CASE,
    )

    private val ANCHOR_HREF_ATTR_REGEX = Regex(
        pattern = """<a\b[^>]*\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        option = RegexOption.IGNORE_CASE,
    )

    private val ANY_HTML_TAG_REGEX = Regex("""<[^>]*>""")

    private fun isPublicFileUrlFlavor(flavor: DataFlavor): Boolean =
        runCatching { flavor.isMimeTypeEqual("public.file-url") }.getOrDefault(false) ||
            flavor.humanPresentableName.equals("public.file-url", ignoreCase = true)

    fun classifyExternalDragFlavors(flavors: Array<DataFlavor>): ExternalDropHintKind? {
        if (flavors.isEmpty()) return null

        val hasExplicitFileFlavor = flavors.any { flavor ->
            flavor == DataFlavor.javaFileListFlavor ||
                flavor.isMimeTypeEqual("x-special/gnome-copied-files") ||
                isPublicFileUrlFlavor(flavor)
        }
        if (hasExplicitFileFlavor) {
            return ExternalDropHintKind.FILES
        }

        val hasImageFlavor = flavors.any { flavor ->
            flavor == DataFlavor.imageFlavor ||
                (flavor.primaryType.equals("image", ignoreCase = true) &&
                    InputStream::class.java.isAssignableFrom(flavor.representationClass))
        }
        if (hasImageFlavor) {
            return ExternalDropHintKind.IMAGE
        }

        if (flavors.any { it.isMimeTypeEqual("text/uri-list") }) {
            return ExternalDropHintKind.MIXED_OR_GENERIC
        }

        val hasTextFlavor = flavors.any { flavor ->
            flavor == DataFlavor.stringFlavor ||
                flavor.isMimeTypeEqual("text/plain") ||
                flavor.isMimeTypeEqual("text/html") ||
                flavor.primaryType.equals("text", ignoreCase = true) ||
                flavor.isFlavorTextType
        }
        if (hasTextFlavor) {
            return ExternalDropHintKind.TEXT
        }

        return null
    }

    fun isExternalDropSupported(flavors: Array<DataFlavor>): Boolean =
        classifyExternalDragFlavors(flavors) != null

    fun classifyPendingAttachmentKind(file: File, mimeType: String): Pair<Boolean, Boolean> {
        val normalized = mimeType.substringBefore(';').trim().lowercase(Locale.US)
        val ext = file.extension.lowercase(Locale.US)
        val isSvg = normalized == "image/svg+xml" || normalized.contains("svg") || ext == "svg"
        val isImage = normalized.startsWith("image/") && !isSvg
        val isVideo = normalized.startsWith("video/")
        return isImage to isVideo
    }

    fun decodeImageDataUri(dataUri: String): ExternalDropPayload.ImageBytes? {
        val trimmed = dataUri.trim()
        if (!trimmed.startsWith("data:", ignoreCase = true)) return null
        val commaIdx = trimmed.indexOf(',')
        if (commaIdx <= 5) return null
        val header = trimmed.substring(5, commaIdx)
        val rawPayload = trimmed.substring(commaIdx + 1).trim()
        if (rawPayload.isEmpty()) return null

        val headerParts = header.split(';')
        val mime = headerParts.firstOrNull()?.trim()?.lowercase(Locale.US).orEmpty()
        if (!mime.startsWith("image/") || mime == "image/svg+xml" || mime.contains("svg")) {
            return null
        }
        val isBase64 = headerParts.drop(1).any { it.trim().equals("base64", ignoreCase = true) }
        if (!isBase64) return null

        val normalizedPayload = if ('%' in rawPayload) {
            runCatching {
                URLDecoder.decode(rawPayload.replace("+", "%2B"), StandardCharsets.UTF_8)
            }.getOrDefault(rawPayload)
        } else {
            rawPayload
        }

        val bytes = runCatching {
            Base64.getMimeDecoder().decode(normalizedPayload)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null

        val probedMime = ImageContainerInspector.sniffMimeType(bytes) ?: mime
        if (probedMime == "image/svg+xml" || probedMime.contains("svg")) return null
        val ext = DesktopPlatform.extensionForImageMime(probedMime, bytes)
        return ExternalDropPayload.ImageBytes(
            bytes = bytes,
            mimeType = probedMime,
            extension = ext,
        )
    }

    fun extractStandaloneHtmlImageSrc(html: String, plainText: String?): String? {
        val fragment = unwrapHtmlFragment(html).trim()
        if (fragment.isEmpty()) return null

        val imgMatches = IMG_TAG_REGEX.findAll(fragment).toList()
        if (imgMatches.size != 1) return null

        val imgTag = imgMatches[0].value
        val rawSrc = IMG_SRC_ATTR_REGEX.find(imgTag)?.let(::extractAttrValue)?.let(::decodeHtmlEntities)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        val visibleText = decodeHtmlEntities(
            ANY_HTML_TAG_REGEX.replace(fragment, "")
                .replace("&nbsp;", " ", ignoreCase = true),
        ).trim()
        if (visibleText.isNotEmpty()) return null

        val trimmedPlain = plainText?.trim().orEmpty()
        if (trimmedPlain.isNotEmpty()) {
            val altText = IMG_ALT_ATTR_REGEX.find(imgTag)?.let(::extractAttrValue)?.let(::decodeHtmlEntities)?.trim()
            val hrefText = ANCHOR_HREF_ATTR_REGEX.find(fragment)?.let(::extractAttrValue)?.let(::decodeHtmlEntities)?.trim()
            val matchesExpectedPlain = trimmedPlain == rawSrc ||
                (altText != null && altText.isNotEmpty() && trimmedPlain == altText) ||
                (hrefText != null && hrefText.isNotEmpty() && trimmedPlain == hrefText)
            if (!matchesExpectedPlain) return null
        }

        return rawSrc
    }

    fun extractExternalDropPayload(transferable: Transferable): ExternalDropPayload? {
        // 1. Local files (javaFileListFlavor, then URI-list flavors)
        if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            val entries = runCatching {
                @Suppress("UNCHECKED_CAST")
                (transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                    ?.filterIsInstance<File>()
                    .orEmpty()
            }.getOrDefault(emptyList())
            partitionLocalEntries(entries)?.let { return it }
        }

        val flavors = transferable.transferDataFlavors
        val uriListHttpUrls = LinkedHashSet<String>()
        val uriParsedFiles = mutableListOf<File>()
        for (targetMime in FILE_LIST_URI_MIMES) {
            val matchedFlavors = flavors.filter { flavor ->
                if (targetMime == "public.file-url") isPublicFileUrlFlavor(flavor)
                else flavor.isMimeTypeEqual(targetMime)
            }
            for (flavor in matchedFlavors) {
                val raw = readTextFromFlavor(transferable, flavor) ?: continue
                uriParsedFiles.addAll(DesktopPlatform.parseClipboardFileUriList(raw, existingOnly = false))
                if (targetMime == "text/uri-list") {
                    collectHttpUrlsFromUriList(raw, uriListHttpUrls)
                }
            }
        }
        partitionLocalEntries(uriParsedFiles)?.let { return it }

        // 2. Binary image flavors
        val streamFlavors = flavors.filter { flavor ->
            flavor.primaryType.equals("image", ignoreCase = true) &&
                InputStream::class.java.isAssignableFrom(flavor.representationClass)
        }
        val preferredStreamMime = DesktopPlatform.selectPreferredClipboardImageMime(streamFlavors.map { it.mimeType })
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
                    (transferable.getTransferData(matchedFlavor) as? InputStream)?.use { input ->
                        readBoundedBytesOrThrow(input, MAX_EXTERNAL_DROP_IMAGE_BYTES, "拖入图片超过 50 MB 限制")
                    }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    val baseMime = matchedFlavor.mimeType.substringBefore(';').trim().lowercase(Locale.US)
                    val ext = DesktopPlatform.extensionForImageMime(baseMime, bytes)
                    return ExternalDropPayload.ImageBytes(
                        bytes = bytes,
                        mimeType = baseMime,
                        extension = ext,
                    )
                }
            }
        }

        if (transferable.isDataFlavorSupported(DataFlavor.imageFlavor)) {
            val awtImage = runCatching { transferable.getTransferData(DataFlavor.imageFlavor) as? Image }.getOrNull()
            if (awtImage != null) {
                val pngBytes = encodeAwtImageToPng(awtImage)
                if (pngBytes != null && pngBytes.isNotEmpty()) {
                    return ExternalDropPayload.ImageBytes(
                        bytes = pngBytes,
                        mimeType = "image/png",
                        extension = "png",
                    )
                }
            }
        }

        // Read plain text once for HTML comparison and plain-text fallback
        val plainText = readPlainTextFromTransferable(transferable, flavors)

        // 3. HTML standalone <img>
        val htmlText = flavors
            .filter { it.isMimeTypeEqual("text/html") }
            .firstNotNullOfOrNull { readTextFromFlavor(transferable, it) }
        if (!htmlText.isNullOrBlank()) {
            val imgSrc = extractStandaloneHtmlImageSrc(htmlText, plainText)
            if (imgSrc != null) {
                when {
                    imgSrc.startsWith("data:image/", ignoreCase = true) -> {
                        decodeImageDataUri(imgSrc)?.let { return it }
                    }
                    imgSrc.startsWith("file:/", ignoreCase = true) -> {
                        val path = DesktopPlatform.fileUriToPath(imgSrc)
                        val file = path?.let(::File)?.takeIf { it.exists() && it.isFile }
                        if (file != null) {
                            return ExternalDropPayload.Files(listOf(file))
                        }
                    }
                    imgSrc.startsWith("http://", ignoreCase = true) ||
                        imgSrc.startsWith("https://", ignoreCase = true) -> {
                        return ExternalDropPayload.RemoteImageUrl(
                            url = imgSrc,
                            fallbackText = plainText?.takeIf { it.isNotBlank() } ?: imgSrc,
                        )
                    }
                }
            }
        }

        // 4. Plain text / HTTP links (also handles plain-text file:// URI lists)
        val effectiveText = plainText?.takeIf { it.isNotBlank() }
            ?: uriListHttpUrls.takeIf { it.isNotEmpty() }?.joinToString("\n")
            ?: return null

        val nonBlankLines = effectiveText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (nonBlankLines.isNotEmpty() && nonBlankLines.all { it.startsWith("file:/", ignoreCase = true) }) {
            val resolved = nonBlankLines.mapNotNull { DesktopPlatform.fileUriToPath(it)?.let(::File) }
            if (resolved.size == nonBlankLines.size) {
                partitionLocalEntries(resolved)?.let { return it }
            }
        }

        return ExternalDropPayload.Text(effectiveText)
    }

    private fun partitionLocalEntries(entries: List<File>): ExternalDropPayload? {
        if (entries.isEmpty()) return null
        val seenFiles = LinkedHashSet<String>()
        val files = mutableListOf<File>()
        val seenDirs = LinkedHashSet<String>()
        for (entry in entries) {
            if (!entry.exists()) continue
            val abs = entry.absolutePath
            when {
                entry.isFile -> if (seenFiles.add(abs)) files.add(entry)
                entry.isDirectory -> seenDirs.add(abs)
            }
        }
        return when {
            files.isNotEmpty() -> ExternalDropPayload.Files(files = files, skippedDirectories = seenDirs.size)
            seenDirs.isNotEmpty() -> ExternalDropPayload.DirectoriesOnly(count = seenDirs.size)
            else -> null
        }
    }

    private fun collectHttpUrlsFromUriList(raw: String, out: MutableSet<String>) {
        var first = true
        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (first) {
                first = false
                if (line.equals("copy", ignoreCase = true) || line.equals("cut", ignoreCase = true)) continue
            }
            if (line.startsWith("#")) continue
            if (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true)) {
                out.add(line)
            }
        }
    }

    private fun readPlainTextFromTransferable(transferable: Transferable, flavors: Array<DataFlavor>): String? {
        if (transferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
            runCatching { transferable.getTransferData(DataFlavor.stringFlavor) as? String }
                .getOrNull()
                ?.trimEnd('\u0000')
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        for (flavor in flavors.filter { it.isMimeTypeEqual("text/plain") }) {
            readTextFromFlavor(transferable, flavor)
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        for (flavor in flavors.filter { it.isMimeTypeEqual("text/x-moz-url") }) {
            readTextFromFlavor(transferable, flavor)
                ?.lineSequence()
                ?.map { it.trim() }
                ?.firstOrNull { it.isNotEmpty() }
                ?.let { return it }
        }
        return null
    }

    private fun readTextFromFlavor(transferable: Transferable, flavor: DataFlavor): String? {
        val raw = runCatching {
            when (val data = transferable.getTransferData(flavor)) {
                is String -> data
                is Reader -> data.use { it.readText() }
                is InputStream -> data.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                is ByteArray -> String(data, StandardCharsets.UTF_8)
                else -> null
            }
        }.getOrNull() ?: return null
        return raw.trimEnd('\u0000')
    }

    private fun encodeAwtImageToPng(awtImage: Image): ByteArray? = runCatching {
        val w = awtImage.getWidth(null)
        val h = awtImage.getHeight(null)
        if (w <= 0 || h <= 0) return@runCatching null
        val buffered = if (awtImage is BufferedImage) {
            awtImage
        } else {
            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { dst ->
                val g = dst.createGraphics()
                g.drawImage(awtImage, 0, 0, null)
                g.dispose()
            }
        }
        ByteArrayOutputStream().use { baos ->
            if (!ImageIO.write(buffered, "png", baos)) return@runCatching null
            baos.toByteArray().takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun unwrapHtmlFragment(html: String): String {
        val startMarker = "<!--StartFragment-->"
        val endMarker = "<!--EndFragment-->"
        val startIdx = html.indexOf(startMarker, ignoreCase = true)
        if (startIdx >= 0) {
            val contentStart = startIdx + startMarker.length
            val endIdx = html.indexOf(endMarker, startIndex = contentStart, ignoreCase = true)
            if (endIdx > contentStart) {
                return html.substring(contentStart, endIdx)
            }
        }
        if (html.startsWith("Version:", ignoreCase = true)) {
            val firstTag = html.indexOf('<')
            if (firstTag >= 0) {
                return html.substring(firstTag)
            }
        }
        return html
    }

    private fun extractAttrValue(match: MatchResult): String? =
        match.groupValues.getOrNull(1)?.takeIf { match.groups[1] != null }
            ?: match.groupValues.getOrNull(2)?.takeIf { match.groups[2] != null }
            ?: match.groupValues.getOrNull(3)?.takeIf { match.groups[3] != null }

    private fun decodeHtmlEntities(text: String): String =
        text.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'", ignoreCase = true)
            .replace("&lt;", "<")
            .replace("&gt;", ">")
}
