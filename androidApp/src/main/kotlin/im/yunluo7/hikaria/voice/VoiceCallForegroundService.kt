// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.MainActivity
import im.yunluo7.hikaria.R

class VoiceCallForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val app = application as? HikariaApplication
        val controller = app?.activeAccountContext?.store?.initializedVoiceCallController
        when (intent?.action) {
            ACTION_HANGUP -> {
                controller?.hangup()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ACCEPT -> {
                controller?.accept()
                openMainUi()
            }
            ACTION_REJECT -> {
                controller?.reject()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val peerName = intent?.getStringExtra(EXTRA_PEER_NAME).orEmpty().ifBlank { "语音通话" }
        val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT).orEmpty().ifBlank { "通话进行中…" }
        val isIncoming = intent?.getBooleanExtra(EXTRA_IS_INCOMING, false) == true

        val notif = buildNotification(peerName, statusText, isIncoming)
        val hasMicPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasMicPerm) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
        return START_NOT_STICKY
    }

    private fun openMainUi() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EXPAND_VOICE_CALL, true)
        }
        runCatching { startActivity(openIntent) }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "语音通话",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "用于保持后台语音通话及来电提醒"
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(peerName: String, statusText: String, isIncoming: Boolean): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_EXPAND_VOICE_CALL, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerName)
            .setContentText(statusText)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(contentIntent)

        if (isIncoming) {
            val acceptIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, VoiceCallForegroundService::class.java).setAction(ACTION_ACCEPT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val rejectIntent = PendingIntent.getService(
                this,
                2,
                Intent(this, VoiceCallForegroundService::class.java).setAction(ACTION_REJECT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setFullScreenIntent(contentIntent, true)
            builder.addAction(0, "拒接", rejectIntent)
            builder.addAction(0, "接听", acceptIntent)
        } else {
            val hangupIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, VoiceCallForegroundService::class.java).setAction(ACTION_HANGUP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "挂断", hangupIntent)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "hikaria_voice_call"
        private const val NOTIFICATION_ID = 78901
        const val ACTION_START = "im.yunluo7.hikaria.voice.START"
        const val ACTION_STOP = "im.yunluo7.hikaria.voice.STOP"
        const val ACTION_HANGUP = "im.yunluo7.hikaria.voice.HANGUP"
        const val ACTION_ACCEPT = "im.yunluo7.hikaria.voice.ACCEPT"
        const val ACTION_REJECT = "im.yunluo7.hikaria.voice.REJECT"
        const val EXTRA_PEER_NAME = "peer_name"
        const val EXTRA_STATUS_TEXT = "status_text"
        const val EXTRA_IS_INCOMING = "is_incoming"
        const val EXTRA_EXPAND_VOICE_CALL = "expand_voice_call"

        fun sync(context: Context, active: Boolean, peerName: String = "", statusText: String = "", isIncoming: Boolean = false) {
            val appCtx = context.applicationContext
            if (!active) {
                runCatching { appCtx.stopService(Intent(appCtx, VoiceCallForegroundService::class.java)) }
                return
            }
            val intent = Intent(appCtx, VoiceCallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_STATUS_TEXT, statusText)
                putExtra(EXTRA_IS_INCOMING, isIncoming)
            }
            runCatching { ContextCompat.startForegroundService(appCtx, intent) }
        }
    }
}
