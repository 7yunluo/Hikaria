// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.content.Context
import android.os.Looper
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import im.yunluo7.hikaria.HikariaApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 定时 AI 早报/晚报后台兜底检查 Worker（每 15 分钟唤醒检查一次到点任务，
 * 配合前台保活协程与 Bifröst 原子租约锁确保跨端不漏发、不重发）。
 */
class AiBriefingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HikariaApplication ?: return Result.success()
        val store = app.activeAccountContext?.store ?: app.store
        if (!store.aiAssistantProfile.enabled) return Result.success()
        val hasEnabled = store.aiBriefingTasks.any { it.enabled }
        if (!hasEnabled) return Result.success()

        // 尽量等待 Bifröst 建立连接以获取跨端锁和最新消息；断网离线也可基于本地缓存兜底
        var shouldWait = false
        withContext(Dispatchers.Main) {
            if (!store.isBridgeConnected) {
                store.ensureConnectedFromBackground()
                shouldWait = true
            }
        }
        if (shouldWait) {
            withTimeoutOrNull(8_000L) {
                store.bridgeConnectedFlow.first { it }
            }
        }
        runCatching {
            store.checkAndRunDueBriefings("work_manager")
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "hikaria_ai_briefing_periodic"

        private val schedExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "hikaria-ai-briefing-wm").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }

        private fun runOffMain(block: () -> Unit) {
            val onMain = runCatching { Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper() }
                .getOrDefault(false)
            if (onMain) schedExecutor.execute(block) else block()
        }

        fun syncSchedule(context: Context, hasEnabledTasks: Boolean) {
            val appCtx = context.applicationContext
            runOffMain {
                runCatching {
                    val wm = WorkManager.getInstance(appCtx)
                    if (hasEnabledTasks) {
                        val constraints = Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build()
                        val req = PeriodicWorkRequestBuilder<AiBriefingWorker>(15, TimeUnit.MINUTES)
                            .setConstraints(constraints)
                            .build()
                        wm.enqueueUniquePeriodicWork(
                            PERIODIC_WORK_NAME,
                            ExistingPeriodicWorkPolicy.KEEP,
                            req,
                        )
                    } else {
                        wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                    }
                }
            }
        }
    }
}
