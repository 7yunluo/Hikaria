// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.key
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.PendingShareItem
import im.yunluo7.hikaria.data.PendingSharePayload
import im.yunluo7.hikaria.data.isValidAccountId
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.voice.VoiceCallForegroundService
import im.yunluo7.hikaria.voice.VoiceSystemFloatingWindow
import im.yunluo7.hikaria.ui.media.AnimatedDrawableLifecycle
import im.yunluo7.hikaria.ui.screens.MainScreen
import im.yunluo7.hikaria.ui.theme.HikariaTheme
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.applyWindowSystemBarAppearance

class MainActivity : ComponentActivity() {

    private val app: HikariaApplication
        get() = application as HikariaApplication

    private val currentStore: AppStore
        get() = app.store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialCtx = app.ensureAccountContextInitialized()
        val initialPrefs = initialCtx.store.prefsState
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDark = when (initialPrefs.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
        window.setBackgroundDrawable(ColorDrawable(if (initialDark) Color.BLACK else Color.WHITE))
        applyWindowSystemBarAppearance(
            window = window,
            darkStatusBar = initialDark,
            darkNavigationBar = initialDark,
            edgeToEdge = true,
        )

        handleIncomingIntent(intent)

        setContent {
            val activeCtx = app.activeAccountContext ?: app.ensureAccountContextInitialized()
            val store = activeCtx.store
            val prefs = store.prefsState
            HikariaTheme(
                themeMode = prefs.themeMode,
                colorSource = prefs.colorSource,
                seedColor = prefs.seedColor,
                liquidGlassEnabled = prefs.liquidGlassEnabled,
                dropletAnimationEnabled = prefs.dropletAnimationEnabled,
                uiScale = prefs.uiScale,
                chatFontSizeSp = prefs.chatFontSizeSp,
                showMessageSeconds = prefs.showMessageSeconds,
                chatTextDisplayOptions = prefs.chatTextDisplayOptions,
                loadOriginalImagesByDefault = prefs.loadOriginalImagesByDefault,
                animatedEmojiEnabled = prefs.animatedEmojiEnabled,
                dimChatWallpaperInDarkMode = prefs.dimChatWallpaperInDarkMode,
            ) {
                key(activeCtx.accountId) {
                    MainScreen(store = store)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AnimatedDrawableLifecycle.setAppResumed(true)
        val registryActiveId = app.registryStore.load().activeId
        val activeCtx = app.activeAccountContext ?: app.ensureAccountContextInitialized()
        val store = if (activeCtx.accountId != registryActiveId && app.accountRegistry.find(registryActiveId) != null) {
            app.switchAccount(registryActiveId, connectImmediately = true)
        } else {
            activeCtx.store
        }
        store.setAppInForeground(true)
        VoiceSystemFloatingWindow.dismiss()
        if (intent?.getBooleanExtra(VoiceCallForegroundService.EXTRA_EXPAND_VOICE_CALL, false) == true) {
            store.voiceCallController?.expandFromFloating()
            intent.removeExtra(VoiceCallForegroundService.EXTRA_EXPAND_VOICE_CALL)
        }
    }

    override fun onStop() {
        AnimatedDrawableLifecycle.setAppResumed(false)
        currentStore.setAppInForeground(false)
        val vc = currentStore.voiceCallController
        val phase = vc?.state?.value?.phase
        if (vc != null &&
            (phase == VoiceCallPhase.DIALING ||
                phase == VoiceCallPhase.RINGING ||
                phase == VoiceCallPhase.CONNECTING ||
                phase == VoiceCallPhase.ACTIVE) &&
            VoiceSystemFloatingWindow.canDrawOverlays(this)
        ) {
            VoiceSystemFloatingWindow.show(this, vc)
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        handleNotificationIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val parsedUri = BridgeNotificationManager.parseShortcutUri(intent.dataString)
        val extraAccountId = intent.getStringExtra(BridgeNotificationManager.EXTRA_ACCOUNT_ID)
            ?.takeIf(::isValidAccountId)
        val targetAccountId = extraAccountId ?: parsedUri?.first
        if (targetAccountId != null &&
            targetAccountId != app.accountRegistry.activeId &&
            app.accountRegistry.find(targetAccountId) != null
        ) {
            app.switchAccount(targetAccountId, connectImmediately = true)
        }

        val store = currentStore
        if (intent.getBooleanExtra(VoiceCallForegroundService.EXTRA_EXPAND_VOICE_CALL, false)) {
            store.voiceCallController?.expandFromFloating()
            intent.removeExtra(VoiceCallForegroundService.EXTRA_EXPAND_VOICE_CALL)
        }
        if (intent.getBooleanExtra(BridgeNotificationManager.EXTRA_OPEN_SYSTEM_REQUESTS, false)) {
            store.openSystemRequestsFromNotification()
            intent.removeExtra(BridgeNotificationManager.EXTRA_OPEN_SYSTEM_REQUESTS)
        }
        val extraRoomId = if (intent.hasExtra(BridgeNotificationManager.EXTRA_ROOM_ID)) {
            intent.getLongExtra(BridgeNotificationManager.EXTRA_ROOM_ID, 0L)
        } else {
            0L
        }
        val roomId = if (extraRoomId != 0L) {
            extraRoomId
        } else {
            parsedUri?.second ?: 0L
        }
        if (roomId != 0L) {
            store.openRoomFromNotification(roomId)
            intent.removeExtra(BridgeNotificationManager.EXTRA_ROOM_ID)
            intent.removeExtra(BridgeNotificationManager.EXTRA_ACCOUNT_ID)
            if (parsedUri != null) {
                intent.data = null
            }
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
                val streamUri = readStreamUri(intent)
                val items = streamUri?.let { listOf(buildShareItem(it, intent.type)) }.orEmpty()
                if (text != null || items.isNotEmpty()) {
                    currentStore.updatePendingShare(PendingSharePayload(text = text, items = items))
                }
                intent.action = Intent.ACTION_MAIN
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
                val uris = readStreamUris(intent)
                val items = uris.map { buildShareItem(it, intent.type) }
                if (text != null || items.isNotEmpty()) {
                    currentStore.updatePendingShare(PendingSharePayload(text = text, items = items))
                }
                intent.action = Intent.ACTION_MAIN
            }
        }
    }

    private fun buildShareItem(uri: Uri, fallbackMime: String?): PendingShareItem {
        val mime = contentResolver.getType(uri) ?: fallbackMime ?: "application/octet-stream"
        var name = "分享文件"
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) name = cursor.getString(col) ?: name
                }
            }
        }
        return PendingShareItem(uri = uri, mimeType = mime, displayName = name)
    }

    @Suppress("DEPRECATION")
    private fun readStreamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    @Suppress("DEPRECATION")
    private fun readStreamUris(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
}
