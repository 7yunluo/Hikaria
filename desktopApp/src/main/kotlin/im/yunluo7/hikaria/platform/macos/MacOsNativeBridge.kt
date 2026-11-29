// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal interface HikariaMacLibrary : Library {
    interface TrayClickCallback : Callback {
        fun invoke(nodeId: Int)
    }

    interface NotifActionCallback : Callback {
        fun invoke(roomId: Long, actionKind: Int)
    }

    interface NotifReplyCallback : Callback {
        fun invoke(roomId: Long, replyUtf8: Pointer?)
    }

    interface NotifAuthCallback : Callback {
        fun invoke(granted: Int)
    }

    interface FullscreenCallback : Callback {
        fun invoke(isFullscreen: Int)
    }

    interface ThemeCallback : Callback {
        fun invoke(isDark: Int)
    }

    interface PanelDoneCallback : Callback {
        fun invoke(jsonUtf8: Pointer?)
    }

    interface MicAuthCallback : Callback {
        fun invoke(granted: Int)
    }

    fun hikaria_mac_bridge_version(): Int
    fun hikaria_mac_has_bundle_id(): Int
    fun hikaria_mac_free_string(ptr: Pointer?)
    fun hikaria_mac_free_bytes(ptr: Pointer?)

    fun hikaria_mac_activate_app()
    fun hikaria_mac_hide_app()
    fun hikaria_mac_set_dock_badge(labelUtf8: String?)
    fun hikaria_mac_request_user_attention(critical: Int)

    fun hikaria_mac_tray_init(callback: TrayClickCallback?): Int
    fun hikaria_mac_tray_set_icon(
        png2x: ByteArray?,
        len2x: Int,
        png3x: ByteArray?,
        len3x: Int,
        tooltipUtf8: String?,
    ): Int

    fun hikaria_mac_tray_update_menu(menuJsonUtf8: String?): Int
    fun hikaria_mac_tray_destroy()

    fun hikaria_mac_notif_init(
        actionCb: NotifActionCallback?,
        replyCb: NotifReplyCallback?,
        authCb: NotifAuthCallback?,
    ): Int

    fun hikaria_mac_notif_request_auth()
    fun hikaria_mac_notif_send(
        idUtf8: String?,
        threadIdUtf8: String?,
        roomId: Long,
        titleUtf8: String?,
        bodyUtf8: String?,
        categoryUtf8: String?,
        attachmentsJsonUtf8: String?,
    ): Int

    fun hikaria_mac_notif_remove_by_id(idUtf8: String?)
    fun hikaria_mac_notif_remove_by_thread(threadIdUtf8: String?)

    fun hikaria_mac_window_configure(
        nsWindowPtr: Long,
        titleBarMode: Int,
        isDark: Int,
        followSystemTheme: Int,
        fullscreenCb: FullscreenCallback?,
    ): Int

    fun hikaria_mac_window_perform_zoom(nsWindowPtr: Long)
    fun hikaria_mac_window_toggle_fullscreen(nsWindowPtr: Long)
    fun hikaria_mac_window_is_fullscreen(nsWindowPtr: Long): Int

    fun hikaria_mac_is_dark_theme(): Int
    fun hikaria_mac_theme_observe(cb: ThemeCallback?): Int
    fun hikaria_mac_theme_unobserve()

    fun hikaria_mac_reveal_in_finder(pathUtf8: String?): Int
    fun hikaria_mac_clipboard_write_image(
        gifBytes: ByteArray?,
        gifLen: Int,
        pngBytes: ByteArray?,
        pngLen: Int,
    ): Int

    fun hikaria_mac_clipboard_read_image(
        outPtr: PointerByReference,
        outLen: IntByReference,
        outMime: Pointer,
        outMimeCap: Int,
    ): Int

    fun hikaria_mac_clipboard_read_files(): Pointer?
    fun hikaria_mac_open_panel_async(
        titleUtf8: String?,
        multiSelection: Int,
        directoriesOnly: Int,
        extensionsCsvUtf8: String?,
        doneCb: PanelDoneCallback?,
    )

    fun hikaria_mac_save_panel_async(
        titleUtf8: String?,
        defaultNameUtf8: String?,
        doneCb: PanelDoneCallback?,
    )

    fun hikaria_mac_mic_auth_status(): Int
    fun hikaria_mac_mic_request_access(cb: MicAuthCallback?)
    fun hikaria_mac_open_mic_settings(): Int

    fun hikaria_mac_login_item_status(): Int
    fun hikaria_mac_login_item_set(enabled: Int): Int
}

data class MacOsClipboardImageBytes(
    val bytes: ByteArray,
    val mimeType: String,
)

object MacOsNativeBridge {
    private const val DYLIB_NAME = "hikaria_macos"
    private const val DYLIB_FILENAME = "libhikaria_macos.dylib"

    // Retain active JNA callbacks strongly so GC cannot invalidate native function pointers
    private val callbackPins = ConcurrentHashMap<String, Any>()

    fun isMacOs(osName: String = System.getProperty("os.name").orEmpty()): Boolean {
        val lower = osName.lowercase(Locale.US)
        return lower.contains("mac") || lower.contains("darwin")
    }

    internal fun candidateLibraryPaths(
        composeResourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        javaLibraryPath: String? = System.getProperty("java.library.path"),
        workingDir: String? = System.getProperty("user.dir"),
    ): List<File> {
        val candidates = mutableListOf<File>()
        composeResourcesDir?.trim()?.takeIf { it.isNotEmpty() }?.let { dir ->
            candidates += File(dir, DYLIB_FILENAME)
            candidates += File(File(dir, "macos"), DYLIB_FILENAME)
        }
        javaLibraryPath?.split(File.pathSeparatorChar)?.forEach { entry ->
            val clean = entry.trim()
            if (clean.isNotEmpty()) {
                candidates += File(clean, DYLIB_FILENAME)
            }
        }
        workingDir?.trim()?.takeIf { it.isNotEmpty() }?.let { dir ->
            candidates += File(dir, "packaging/app-resources/macos/$DYLIB_FILENAME")
            candidates += File(dir, "packaging/app-resources/$DYLIB_FILENAME")
            candidates += File(dir, "native/macos/$DYLIB_FILENAME")
        }
        return candidates.distinctBy { it.absolutePath }
    }

    private val library: HikariaMacLibrary? by lazy {
        if (!isMacOs()) return@lazy null
        val existingFile = candidateLibraryPaths().firstOrNull { it.isFile && it.length() > 0L }
        val loaded = if (existingFile != null) {
            runCatching {
                Native.load(existingFile.absolutePath, HikariaMacLibrary::class.java)
            }.getOrNull()
        } else {
            null
        }
        loaded ?: runCatching {
            Native.load(DYLIB_NAME, HikariaMacLibrary::class.java)
        }.getOrNull()
    }

    fun isAvailable(): Boolean = isMacOs() && library != null

    fun hasBundleIdentifier(): Boolean {
        val lib = library ?: return false
        return runCatching { lib.hikaria_mac_has_bundle_id() != 0 }.getOrDefault(false)
    }

    fun activateApp() {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_activate_app() }
    }

    fun hideApp() {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_hide_app() }
    }

    fun setDockBadge(label: String) {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_set_dock_badge(label) }
    }

    fun requestUserAttention(critical: Boolean = false) {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_request_user_attention(if (critical) 1 else 0) }
    }

    fun trayInit(onClick: (Int) -> Unit): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.TrayClickCallback {
            override fun invoke(nodeId: Int) {
                onClick(nodeId)
            }
        }
        callbackPins["trayClick"] = cb
        return runCatching { lib.hikaria_mac_tray_init(cb) != 0 }.getOrDefault(false)
    }

    fun traySetIcon(png2x: ByteArray?, png3x: ByteArray?, tooltip: String): Boolean {
        val lib = library ?: return false
        return runCatching {
            lib.hikaria_mac_tray_set_icon(
                png2x = png2x,
                len2x = png2x?.size ?: 0,
                png3x = png3x,
                len3x = png3x?.size ?: 0,
                tooltipUtf8 = tooltip,
            ) != 0
        }.getOrDefault(false)
    }

    fun trayUpdateMenu(menuJson: String): Boolean {
        val lib = library ?: return false
        return runCatching { lib.hikaria_mac_tray_update_menu(menuJson) != 0 }.getOrDefault(false)
    }

    fun trayDestroy() {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_tray_destroy() }
        callbackPins.remove("trayClick")
    }

    fun notifInit(
        onAction: (roomId: Long, actionKind: Int) -> Unit,
        onReply: (roomId: Long, reply: String) -> Unit,
        onAuthChanged: (granted: Boolean) -> Unit,
    ): Boolean {
        val lib = library ?: return false
        if (!hasBundleIdentifier()) return false
        val actionCb = object : HikariaMacLibrary.NotifActionCallback {
            override fun invoke(roomId: Long, actionKind: Int) {
                onAction(roomId, actionKind)
            }
        }
        val replyCb = object : HikariaMacLibrary.NotifReplyCallback {
            override fun invoke(roomId: Long, replyUtf8: Pointer?) {
                val reply = replyUtf8?.getString(0, StandardCharsets.UTF_8.name()).orEmpty()
                onReply(roomId, reply)
            }
        }
        val authCb = object : HikariaMacLibrary.NotifAuthCallback {
            override fun invoke(granted: Int) {
                onAuthChanged(granted != 0)
            }
        }
        callbackPins["notifAction"] = actionCb
        callbackPins["notifReply"] = replyCb
        callbackPins["notifAuth"] = authCb
        return runCatching { lib.hikaria_mac_notif_init(actionCb, replyCb, authCb) != 0 }.getOrDefault(false)
    }

    fun notifRequestAuth() {
        val lib = library ?: return
        if (!hasBundleIdentifier()) return
        runCatching { lib.hikaria_mac_notif_request_auth() }
    }

    fun notifSend(
        id: String,
        threadId: String,
        roomId: Long,
        title: String,
        body: String,
        category: String,
        attachmentsJson: String,
    ): Boolean {
        val lib = library ?: return false
        if (!hasBundleIdentifier()) return false
        return runCatching {
            lib.hikaria_mac_notif_send(id, threadId, roomId, title, body, category, attachmentsJson) != 0
        }.getOrDefault(false)
    }

    fun notifRemoveById(id: String) {
        val lib = library ?: return
        if (!hasBundleIdentifier()) return
        runCatching { lib.hikaria_mac_notif_remove_by_id(id) }
    }

    fun notifRemoveByThread(threadId: String) {
        val lib = library ?: return
        if (!hasBundleIdentifier()) return
        runCatching { lib.hikaria_mac_notif_remove_by_thread(threadId) }
    }

    fun windowConfigure(
        nsWindowPtr: Long,
        titleBarMode: Int,
        isDark: Boolean,
        followSystemTheme: Boolean,
        onFullscreenChanged: (Boolean) -> Unit,
    ): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.FullscreenCallback {
            override fun invoke(isFullscreen: Int) {
                onFullscreenChanged(isFullscreen != 0)
            }
        }
        callbackPins["fullscreen"] = cb
        return runCatching {
            lib.hikaria_mac_window_configure(
                nsWindowPtr = nsWindowPtr,
                titleBarMode = titleBarMode,
                isDark = if (isDark) 1 else 0,
                followSystemTheme = if (followSystemTheme) 1 else 0,
                fullscreenCb = cb,
            ) != 0
        }.getOrDefault(false)
    }

    fun windowPerformZoom(nsWindowPtr: Long) {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_window_perform_zoom(nsWindowPtr) }
    }

    fun windowToggleFullscreen(nsWindowPtr: Long) {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_window_toggle_fullscreen(nsWindowPtr) }
    }

    fun isDarkTheme(): Boolean? {
        val lib = library ?: return null
        return runCatching { lib.hikaria_mac_is_dark_theme() != 0 }.getOrNull()
    }

    fun observeThemeChanges(onChanged: (Boolean) -> Unit): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.ThemeCallback {
            override fun invoke(isDark: Int) {
                onChanged(isDark != 0)
            }
        }
        callbackPins["theme"] = cb
        return runCatching { lib.hikaria_mac_theme_observe(cb) != 0 }.getOrDefault(false)
    }

    fun unobserveThemeChanges() {
        val lib = library ?: return
        runCatching { lib.hikaria_mac_theme_unobserve() }
        callbackPins.remove("theme")
    }

    fun revealInFinder(path: String): Boolean {
        val lib = library ?: return false
        return runCatching { lib.hikaria_mac_reveal_in_finder(path) != 0 }.getOrDefault(false)
    }

    fun clipboardWriteImage(gifBytes: ByteArray?, pngBytes: ByteArray?): Boolean {
        val lib = library ?: return false
        return runCatching {
            lib.hikaria_mac_clipboard_write_image(
                gifBytes = gifBytes,
                gifLen = gifBytes?.size ?: 0,
                pngBytes = pngBytes,
                pngLen = pngBytes?.size ?: 0,
            ) != 0
        }.getOrDefault(false)
    }

    fun clipboardReadImage(): MacOsClipboardImageBytes? {
        val lib = library ?: return null
        return runCatching {
            val outPtr = PointerByReference()
            val outLen = IntByReference()
            val mimeBuf = Memory(64L)
            mimeBuf.clear()
            val ok = lib.hikaria_mac_clipboard_read_image(outPtr, outLen, mimeBuf, 64)
            if (ok == 0) return@runCatching null
            val nativePtr = outPtr.value ?: return@runCatching null
            val len = outLen.value
            try {
                if (len <= 0) return@runCatching null
                val bytes = nativePtr.getByteArray(0, len)
                val mime = mimeBuf.getString(0, StandardCharsets.UTF_8.name()).ifBlank { "image/png" }
                MacOsClipboardImageBytes(bytes = bytes, mimeType = mime)
            } finally {
                lib.hikaria_mac_free_bytes(nativePtr)
            }
        }.getOrNull()
    }

    fun clipboardReadFilesJson(): String? {
        val lib = library ?: return null
        return runCatching {
            val ptr = lib.hikaria_mac_clipboard_read_files() ?: return@runCatching null
            try {
                ptr.getString(0, StandardCharsets.UTF_8.name())
            } finally {
                lib.hikaria_mac_free_string(ptr)
            }
        }.getOrNull()
    }

    fun openPanelAsync(
        title: String,
        multiSelection: Boolean,
        directoriesOnly: Boolean,
        extensionsCsv: String,
        onDone: (String) -> Unit,
    ): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.PanelDoneCallback {
            override fun invoke(jsonUtf8: Pointer?) {
                val json = jsonUtf8?.getString(0, StandardCharsets.UTF_8.name()).orEmpty()
                callbackPins.remove("openPanel")
                onDone(json)
            }
        }
        callbackPins["openPanel"] = cb
        return runCatching {
            lib.hikaria_mac_open_panel_async(
                titleUtf8 = title,
                multiSelection = if (multiSelection) 1 else 0,
                directoriesOnly = if (directoriesOnly) 1 else 0,
                extensionsCsvUtf8 = extensionsCsv,
                doneCb = cb,
            )
            true
        }.getOrElse {
            callbackPins.remove("openPanel")
            false
        }
    }

    fun savePanelAsync(
        title: String,
        defaultName: String,
        onDone: (String) -> Unit,
    ): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.PanelDoneCallback {
            override fun invoke(jsonUtf8: Pointer?) {
                val json = jsonUtf8?.getString(0, StandardCharsets.UTF_8.name()).orEmpty()
                callbackPins.remove("savePanel")
                onDone(json)
            }
        }
        callbackPins["savePanel"] = cb
        return runCatching {
            lib.hikaria_mac_save_panel_async(
                titleUtf8 = title,
                defaultNameUtf8 = defaultName,
                doneCb = cb,
            )
            true
        }.getOrElse {
            callbackPins.remove("savePanel")
            false
        }
    }

    fun micAuthStatus(): Int {
        val lib = library ?: return -1
        return runCatching { lib.hikaria_mac_mic_auth_status() }.getOrDefault(-1)
    }

    fun micRequestAccess(onResult: (Boolean) -> Unit): Boolean {
        val lib = library ?: return false
        val cb = object : HikariaMacLibrary.MicAuthCallback {
            override fun invoke(granted: Int) {
                callbackPins.remove("micAuth")
                onResult(granted != 0)
            }
        }
        callbackPins["micAuth"] = cb
        return runCatching {
            lib.hikaria_mac_mic_request_access(cb)
            true
        }.getOrElse {
            callbackPins.remove("micAuth")
            false
        }
    }

    fun openMicSettings(): Boolean {
        val lib = library ?: return false
        return runCatching { lib.hikaria_mac_open_mic_settings() != 0 }.getOrDefault(false)
    }

    fun loginItemStatus(): Int {
        val lib = library ?: return -1
        return runCatching { lib.hikaria_mac_login_item_status() }.getOrDefault(-1)
    }

    fun loginItemSet(enabled: Boolean): Int {
        val lib = library ?: return -1
        return runCatching { lib.hikaria_mac_login_item_set(if (enabled) 1 else 0) }.getOrDefault(-1)
    }
}
