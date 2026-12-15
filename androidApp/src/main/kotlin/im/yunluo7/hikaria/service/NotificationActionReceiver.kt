// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.RemoteInput
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.data.LEGACY_ACCOUNT_ID
import im.yunluo7.hikaria.data.isValidAccountId
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val appCtx = context.applicationContext
        val app = appCtx as? HikariaApplication ?: return
        val targetAccountId = intent.getStringExtra(BridgeNotificationManager.EXTRA_ACCOUNT_ID)
            ?.takeIf(::isValidAccountId)
            ?: LEGACY_ACCOUNT_ID
        val store = app.store

        when (intent.action) {
            ACTION_RECONNECT -> {
                val pendingResult = goAsync()
                actionScope.launch {
                    try {
                        withContext(Dispatchers.Main) {
                            store.reconnectBridgeFromBackground()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_DISMISSED -> {
                val roomId = intent.getLongExtra(BridgeNotificationManager.EXTRA_ROOM_ID, 0L)
                if (roomId != 0L) {
                    BridgeNotificationManager.handleNotificationDismissed(appCtx, roomId, targetAccountId)
                }
            }
            ACTION_MARK_READ -> {
                val roomId = intent.getLongExtra(BridgeNotificationManager.EXTRA_ROOM_ID, 0L)
                if (roomId == 0L) return
                val pendingResult = goAsync()
                actionScope.launch {
                    try {
                        if (app.accountRegistry.activeId == targetAccountId) {
                            withContext(Dispatchers.Main) {
                                store.markRoomRead(roomId)
                            }
                        }
                        BridgeNotificationManager.cancelRoomNotification(appCtx, roomId, targetAccountId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_INLINE_REPLY -> {
                val roomId = intent.getLongExtra(BridgeNotificationManager.EXTRA_ROOM_ID, 0L)
                if (roomId == 0L) return
                if (app.accountRegistry.activeId != targetAccountId) {
                    BridgeNotificationManager.repostRoomNotificationSilently(appCtx, roomId, targetAccountId)
                    return
                }
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_REPLY_TEXT)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (text.isEmpty()) {
                    BridgeNotificationManager.repostRoomNotificationSilently(appCtx, roomId, targetAccountId)
                    return
                }

                val pendingResult = goAsync()
                actionScope.launch {
                    val wakeLock = runCatching {
                        appCtx.getSystemService(PowerManager::class.java)
                            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hikaria:notif_reply")
                            ?.apply {
                                setReferenceCounted(false)
                                acquire(8_000L)
                            }
                    }.getOrNull()
                    try {
                        val initialStore = app.store
                        if (!initialStore.bridgeConnectedFlow.value) {
                            withContext(Dispatchers.Main) {
                                if (app.accountRegistry.activeId == targetAccountId) {
                                    app.store.ensureConnectedFromBackground()
                                }
                            }
                            withTimeoutOrNull(4_000L) {
                                initialStore.bridgeConnectedFlow.first { it }
                            }
                        }
                        val (accountStillActive, sent) = withContext(Dispatchers.Main) {
                            if (app.accountRegistry.activeId != targetAccountId) {
                                false to false
                            } else {
                                true to app.store.sendMessageFromNotification(roomId, text)
                            }
                        }
                        if (!accountStillActive) {
                            BridgeNotificationManager.repostRoomNotificationSilently(appCtx, roomId, targetAccountId)
                        } else if (sent) {
                            withContext(Dispatchers.Main) {
                                if (app.accountRegistry.activeId == targetAccountId) {
                                    app.store.markRoomRead(roomId)
                                }
                            }
                            BridgeNotificationManager.cancelRoomNotification(appCtx, roomId, targetAccountId)
                        } else {
                            BridgeNotificationManager.repostRoomNotificationSilently(appCtx, roomId, targetAccountId)
                            val roomName = withContext(Dispatchers.Main) {
                                if (app.accountRegistry.activeId == targetAccountId) {
                                    app.store.rooms.firstOrNull { it.roomId == roomId }?.roomName
                                } else {
                                    null
                                }
                            }
                            BridgeNotificationManager.notifyInlineReplyFailed(appCtx, roomId, roomName, targetAccountId)
                        }
                    } finally {
                        if (wakeLock?.isHeld == true) {
                            runCatching { wakeLock.release() }
                        }
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_INLINE_REPLY = "im.yunluo7.hikaria.action.NOTIFICATION_INLINE_REPLY"
        const val ACTION_MARK_READ = "im.yunluo7.hikaria.action.NOTIFICATION_MARK_READ"
        const val ACTION_RECONNECT = "im.yunluo7.hikaria.action.NOTIFICATION_RECONNECT"
        const val ACTION_DISMISSED = "im.yunluo7.hikaria.action.NOTIFICATION_DISMISSED"
        const val KEY_REPLY_TEXT = "key_notification_reply_text"

        private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
        private val actionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    }
}
