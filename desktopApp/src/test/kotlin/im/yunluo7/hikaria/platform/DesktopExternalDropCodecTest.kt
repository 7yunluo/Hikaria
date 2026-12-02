// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Base64

class DesktopExternalDropCodecTest {

    private class MapTransferable(
        private val dataByFlavor: LinkedHashMap<DataFlavor, Any>,
    ) : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> =
            dataByFlavor.keys.toTypedArray()

        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
            dataByFlavor.keys.any { it == flavor || it.isMimeTypeEqual(flavor) }

        override fun getTransferData(flavor: DataFlavor): Any {
            val direct = dataByFlavor[flavor]
            if (direct != null) return direct
            val byMime = dataByFlavor.entries.firstOrNull { it.key.isMimeTypeEqual(flavor) }?.value
            if (byMime != null) return byMime
            throw UnsupportedFlavorException(flavor)
        }
    }

    @Test
    fun classifyExternalDragFlavorsDistinguishesFilesImagesUriListsAndText() {
        assertEquals(
            ExternalDropHintKind.FILES,
            DesktopExternalDropCodec.classifyExternalDragFlavors(arrayOf(DataFlavor.javaFileListFlavor)),
        )
        assertEquals(
            ExternalDropHintKind.FILES,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("x-special/gnome-copied-files; class=java.io.InputStream")),
            ),
        )
        assertEquals(
            ExternalDropHintKind.FILES,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("application/octet-stream; class=java.lang.String", "public.file-url")),
            ),
        )
        assertEquals(
            ExternalDropHintKind.IMAGE,
            DesktopExternalDropCodec.classifyExternalDragFlavors(arrayOf(DataFlavor.imageFlavor)),
        )
        assertEquals(
            ExternalDropHintKind.IMAGE,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("image/gif; class=java.io.InputStream")),
            ),
        )
        assertEquals(
            ExternalDropHintKind.MIXED_OR_GENERIC,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("text/uri-list; class=java.lang.String")),
            ),
        )
        assertEquals(
            ExternalDropHintKind.TEXT,
            DesktopExternalDropCodec.classifyExternalDragFlavors(arrayOf(DataFlavor.stringFlavor)),
        )
        assertEquals(
            ExternalDropHintKind.TEXT,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("text/html; class=java.lang.String")),
            ),
        )
        assertEquals(
            ExternalDropHintKind.TEXT,
            DesktopExternalDropCodec.classifyExternalDragFlavors(
                arrayOf(DataFlavor("text/x-moz-url; class=java.lang.String")),
            ),
        )

        val unsupported = arrayOf(DataFlavor("application/x-custom-unknown; class=java.io.InputStream"))
        assertNull(DesktopExternalDropCodec.classifyExternalDragFlavors(unsupported))
        assertFalse(DesktopExternalDropCodec.isExternalDropSupported(unsupported))
        assertTrue(DesktopExternalDropCodec.isExternalDropSupported(arrayOf(DataFlavor.stringFlavor)))
    }

    @Test
    fun extractExternalDropPayloadPrioritizesLocalFilesOverStringFlavor() {
        val tempDir = Files.createTempDirectory("hikaria_drop_files_").toFile()
        try {
            val file1 = File(tempDir, "photo.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val transferable = MapTransferable(
                linkedMapOf(
                    DataFlavor.javaFileListFlavor to listOf(file1),
                    DataFlavor.stringFlavor to file1.absolutePath,
                ),
            )
            val payload = DesktopExternalDropCodec.extractExternalDropPayload(transferable)
            assertEquals(ExternalDropPayload.Files(files = listOf(file1), skippedDirectories = 0), payload)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun extractExternalDropPayloadHandlesDirectoriesOnlyAndMixedFilesWithDirectories() {
        val tempDir = Files.createTempDirectory("hikaria_drop_dirs_").toFile()
        try {
            val subDir = File(tempDir, "subdir").apply { mkdirs() }
            val file1 = File(tempDir, "doc.pdf").apply { writeBytes(byteArrayOf(4, 5, 6)) }

            val dirOnlyTransferable = MapTransferable(
                linkedMapOf(DataFlavor.javaFileListFlavor to listOf(subDir)),
            )
            assertEquals(
                ExternalDropPayload.DirectoriesOnly(count = 1),
                DesktopExternalDropCodec.extractExternalDropPayload(dirOnlyTransferable),
            )

            val mixedTransferable = MapTransferable(
                linkedMapOf(DataFlavor.javaFileListFlavor to listOf(subDir, file1)),
            )
            assertEquals(
                ExternalDropPayload.Files(files = listOf(file1), skippedDirectories = 1),
                DesktopExternalDropCodec.extractExternalDropPayload(mixedTransferable),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun extractExternalDropPayloadPrefersGifStreamOverPngAndImageFlavor() {
        val gifHeader = "GIF89a\u0001\u0000\u0001\u0000".toByteArray(Charsets.US_ASCII)
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)
        val buffered = BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB)

        val transferable = MapTransferable(
            linkedMapOf(
                DataFlavor.imageFlavor to buffered,
                DataFlavor("image/png; class=java.io.InputStream") to ByteArrayInputStream(pngHeader),
                DataFlavor("image/gif; class=java.io.InputStream") to ByteArrayInputStream(gifHeader),
            ),
        )
        val payload = DesktopExternalDropCodec.extractExternalDropPayload(transferable)
            as? ExternalDropPayload.ImageBytes
        assertNotNull(payload)
        assertEquals("image/gif", payload!!.mimeType)
        assertEquals("gif", payload.extension)
        assertArrayEquals(gifHeader, payload.bytes)
    }

    @Test
    fun extractExternalDropPayloadEncodesAwtImageFlavorToValidPng() {
        val buffered = BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB).apply {
            val g = createGraphics()
            g.color = Color.BLUE
            g.fillRect(0, 0, 8, 8)
            g.dispose()
        }
        val transferable = MapTransferable(
            linkedMapOf(DataFlavor.imageFlavor to buffered),
        )
        val payload = DesktopExternalDropCodec.extractExternalDropPayload(transferable)
            as? ExternalDropPayload.ImageBytes
        assertNotNull(payload)
        assertEquals("image/png", payload!!.mimeType)
        assertEquals("png", payload.extension)
        assertTrue(DesktopPlatform.isPngBytes(payload.bytes))
    }

    @Test
    fun extractExternalDropPayloadExtractsStandaloneHtmlImageAndDataUriAndFallsBackForRichHtml() {
        val cfHtml = """
            Version:0.9
            StartHTML:00000097
            <!--StartFragment--><a href="https://example.com/view?id=1"><img src="https://example.com/pic.jpg?a=1&amp;b=2" alt="cover"></a><!--EndFragment-->
        """.trimIndent()
        val htmlUrlTransferable = MapTransferable(
            linkedMapOf(
                DataFlavor("text/html; class=java.lang.String") to cfHtml,
                DataFlavor.stringFlavor to "https://example.com/view?id=1",
            ),
        )
        assertEquals(
            ExternalDropPayload.RemoteImageUrl(
                url = "https://example.com/pic.jpg?a=1&b=2",
                fallbackText = "https://example.com/view?id=1",
            ),
            DesktopExternalDropCodec.extractExternalDropPayload(htmlUrlTransferable),
        )

        val pngBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D,
        )
        val dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(pngBytes)
        val htmlDataUriTransferable = MapTransferable(
            linkedMapOf(
                DataFlavor("text/html; class=java.lang.String") to "<img src=\"$dataUri\">",
            ),
        )
        val dataPayload = DesktopExternalDropCodec.extractExternalDropPayload(htmlDataUriTransferable)
            as? ExternalDropPayload.ImageBytes
        assertNotNull(dataPayload)
        assertEquals("image/png", dataPayload!!.mimeType)
        assertEquals("png", dataPayload.extension)
        assertArrayEquals(pngBytes, dataPayload.bytes)

        val richHtmlTransferable = MapTransferable(
            linkedMapOf(
                DataFlavor("text/html; class=java.lang.String") to "<p>Hello <img src=\"https://example.com/a.png\"> world</p>",
                DataFlavor.stringFlavor to "Hello world",
            ),
        )
        assertEquals(
            ExternalDropPayload.Text("Hello world"),
            DesktopExternalDropCodec.extractExternalDropPayload(richHtmlTransferable),
        )
    }

    @Test
    fun extractExternalDropPayloadHandlesPlainTextHttpUrlsAndFileUriLines() {
        val textTransferable = MapTransferable(
            linkedMapOf(DataFlavor.stringFlavor to "hello hikaria\u0000"),
        )
        assertEquals(
            ExternalDropPayload.Text("hello hikaria"),
            DesktopExternalDropCodec.extractExternalDropPayload(textTransferable),
        )

        val httpUriTransferable = MapTransferable(
            linkedMapOf(DataFlavor("text/uri-list; class=java.lang.String") to "https://example.com/page\r\n"),
        )
        assertEquals(
            ExternalDropPayload.Text("https://example.com/page"),
            DesktopExternalDropCodec.extractExternalDropPayload(httpUriTransferable),
        )

        val mozUrlTransferable = MapTransferable(
            linkedMapOf(
                DataFlavor("text/x-moz-url; class=java.lang.String") to "https://hikaria.example.org/docs\nHikaria Docs",
            ),
        )
        assertEquals(
            ExternalDropPayload.Text("https://hikaria.example.org/docs"),
            DesktopExternalDropCodec.extractExternalDropPayload(mozUrlTransferable),
        )

        val tempDir = Files.createTempDirectory("hikaria_drop_uri_text_").toFile()
        try {
            val file1 = File(tempDir, "notes.txt").apply { writeText("abc") }
            val fileUriTextTransferable = MapTransferable(
                linkedMapOf(DataFlavor.stringFlavor to file1.toURI().toString()),
            )
            assertEquals(
                ExternalDropPayload.Files(files = listOf(file1), skippedDirectories = 0),
                DesktopExternalDropCodec.extractExternalDropPayload(fileUriTextTransferable),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun classifyPendingAttachmentKindDistinguishesImagesVideosAndGenericFiles() {
        assertEquals(true to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("a.png"), "image/png"))
        assertEquals(true to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("b.gif"), "image/gif"))
        assertEquals(true to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("c.webp"), "image/webp"))
        assertEquals(true to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("d.heic"), "image/heic"))
        assertEquals(false to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("icon.svg"), "image/svg+xml"))
        assertEquals(false to true, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("clip.mp4"), "video/mp4"))
        assertEquals(false to true, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("movie.mkv"), "video/x-matroska"))
        assertEquals(false to true, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("cam.avi"), "video/x-msvideo"))
        assertEquals(false to true, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("rec.mov"), "video/quicktime"))
        assertEquals(false to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("doc.pdf"), "application/pdf"))
        assertEquals(false to false, DesktopExternalDropCodec.classifyPendingAttachmentKind(File("pack.zip"), "application/zip"))
    }
}
