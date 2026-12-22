// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.protocol.Ed25519Auth

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val prefs = AppPreferences.forActiveAccount(context).load()
        if (!prefs.backgroundKeepAlive || !prefs.autoStartOnBoot) return
        if (prefs.bridgeConfig.serverUrl.isBlank() || !Ed25519Auth.isValidPrivateKeyHex(prefs.bridgeConfig.privateKey)) {
            return
        }

        BridgeKeepAliveWorker.enqueuePeriodic(context)
        BridgeKeepAliveWorker.enqueueOneShot(context)
        val app = context.applicationContext as? HikariaApplication
        if (app != null) {
            val store = app.store
            BridgeForegroundService.startOrUpdate(context, store.currentKeepAliveStatus())
            store.connectIfConfigured()
        } else {
            BridgeForegroundService.startOrUpdate(
                context,
                context.getString(R.string.app_name),
                "正在恢复 Bifröst 实时连接…",
            )
        }
    }
}
