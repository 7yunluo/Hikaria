// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.content.Context
import android.os.Looper
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.protocol.Ed25519Auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class BridgeKeepAliveWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HikariaApplication ?: return Result.success()
        val existingStore = app.activeAccountContext?.store
        if (BridgeForegroundService.isRunning &&
            existingStore?.isBridgeConnected == true &&
            existingStore.shouldMaintainBackgroundConnection()
        ) {
            return Result.success()
        }
        val prefs = AppPreferences.forActiveAccount(applicationContext).load()
        if (!prefs.backgroundKeepAlive || !Ed25519Auth.isValidPrivateKeyHex(prefs.bridgeConfig.privateKey)) {
            return Result.success()
        }
        val store = app.store
        var shouldWaitForConnect = false
        withContext(Dispatchers.Main) {
            if (store.shouldMaintainBackgroundConnection()) {
                store.ensureConnectedFromBackground()
                store.syncForegroundService()
                shouldWaitForConnect = !store.isBridgeConnected
            }
        }
        if (shouldWaitForConnect) {
            withTimeoutOrNull(8_000L) {
                store.bridgeConnectedFlow.first { it }
            }
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "hikaria_keep_alive_periodic"
        private const val ONESHOT_WORK_NAME = "hikaria_keep_alive_oneshot"

        @Volatile
        private var periodicEnqueued = false

        private val workScheduleExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "hikaria-wm-sched").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }

        private fun runOffMain(block: () -> Unit) {
            val onMain = runCatching { Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper() }
                .getOrDefault(false)
            if (onMain) {
                workScheduleExecutor.execute(block)
            } else {
                block()
            }
        }

        fun enqueuePeriodic(context: Context) {
            if (periodicEnqueued) return
            val appCtx = context.applicationContext
            runOffMain {
                if (periodicEnqueued) return@runOffMain
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<BridgeKeepAliveWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
                runCatching {
                    WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                        PERIODIC_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request,
                    )
                    periodicEnqueued = true
                }
            }
        }

        fun enqueueOneShot(context: Context) {
            val appCtx = context.applicationContext
            runOffMain {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<BridgeKeepAliveWorker>()
                    .setConstraints(constraints)
                    .setInitialDelay(5, TimeUnit.SECONDS)
                    .build()
                runCatching {
                    WorkManager.getInstance(appCtx).enqueueUniqueWork(
                        ONESHOT_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        request,
                    )
                }
            }
        }

        fun cancel(context: Context) {
            periodicEnqueued = false
            val appCtx = context.applicationContext
            runOffMain {
                runCatching {
                    val wm = WorkManager.getInstance(appCtx)
                    wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                    wm.cancelUniqueWork(ONESHOT_WORK_NAME)
                }
            }
        }
    }
}
