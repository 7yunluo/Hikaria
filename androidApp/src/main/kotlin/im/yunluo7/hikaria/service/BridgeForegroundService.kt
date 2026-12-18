// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import im.yunluo7.hikaria.HikariaApplication
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.data.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

class BridgeForegroundService : Service() {

    private var serviceScope: CoroutineScope? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val networkDebounceJob = AtomicReference<Job?>(null)
    private var startedInForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isStopping = false
        isRunning = true
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        serviceScope = scope
        registerNetworkMonitor(scope)
        startWatchdogLoop(scope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else {
            0
        }

        if (intent?.action == ACTION_STOP) {
            isStopping = true
            ensureForegroundBeforeStopping(serviceType)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val store = appStore()
        val status = if (intent != null && intent.hasExtra(EXTRA_TITLE)) {
            KeepAliveStatus(
                shouldRunService = true,
                title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name),
                subtitle = intent.getStringExtra(EXTRA_SUBTITLE)?.takeIf { it.isNotBlank() } ?: "正在保持 Bridge 实时连接",
                showReconnectAction = intent.getBooleanExtra(EXTRA_SHOW_RECONNECT, false),
            )
        } else {
            store?.currentKeepAliveStatus() ?: KeepAliveStatus(
                shouldRunService = true,
                title = getString(R.string.app_name),
                subtitle = "正在保持 Bridge 实时连接",
                showReconnectAction = false,
            )
        }

        if (!status.shouldRunService) {
            isStopping = true
            ensureForegroundBeforeStopping(serviceType)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = BridgeNotificationManager.buildStatusNotification(
            context = this,
            title = status.title,
            subtitle = status.subtitle,
            showReconnectAction = status.showReconnectAction,
        )
        val fgResult = runCatching {
            ServiceCompat.startForeground(
                this,
                BridgeNotificationManager.STATUS_NOTIFICATION_ID,
                notification,
                serviceType,
            )
        }
        if (fgResult.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        startedInForeground = true
        isStopping = false
        lastPostedStatus = status

        if (store != null && store.shouldMaintainBackgroundConnection() && !store.isBridgeConnected) {
            store.ensureConnectedFromBackground()
        }
        return START_STICKY
    }

    private fun ensureForegroundBeforeStopping(serviceType: Int) {
        if (startedInForeground) return
        val fallback = BridgeNotificationManager.buildStatusNotification(
            context = this,
            title = getString(R.string.app_name),
            subtitle = "正在停止后台保活…",
            showReconnectAction = false,
        )
        runCatching {
            ServiceCompat.startForeground(
                this,
                BridgeNotificationManager.STATUS_NOTIFICATION_ID,
                fallback,
                serviceType,
            )
            startedInForeground = true
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val store = appStore()
        if (store?.shouldMaintainBackgroundConnection() == true) {
            BridgeKeepAliveWorker.enqueuePeriodic(applicationContext)
            if (!store.isBridgeConnected) {
                BridgeKeepAliveWorker.enqueueOneShot(applicationContext)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isStopping = false
        isRunning = false
        lastPostedStatus = null
        startedInForeground = false
        networkDebounceJob.getAndSet(null)?.cancel()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        connectivityManager = null
        serviceScope?.cancel()
        serviceScope = null
        super.onDestroy()
    }

    private fun registerNetworkMonitor(scope: CoroutineScope) {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        connectivityManager = cm
        val initialCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val initialOnline = hasUsableNetwork(initialCaps)
        setNetworkAvailable(initialOnline)
        appStore()?.onNetworkStateChanged(initialOnline)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                setNetworkAvailable(true)
                val nextJob = scope.launch {
                    delay(1_500L)
                    withContext(Dispatchers.Main) {
                        appStore()?.onNetworkStateChanged(true)
                    }
                }
                networkDebounceJob.getAndSet(nextJob)?.cancel()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (!hasUsableNetwork(networkCapabilities)) return
                if (!isNetworkAvailable) {
                    setNetworkAvailable(true)
                    val nextJob = scope.launch {
                        delay(1_500L)
                        withContext(Dispatchers.Main) {
                            appStore()?.onNetworkStateChanged(true)
                        }
                    }
                    networkDebounceJob.getAndSet(nextJob)?.cancel()
                }
            }

            override fun onLost(network: Network) {
                val nextJob = scope.launch {
                    delay(600L)
                    val activeCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
                    val stillOnline = hasUsableNetwork(activeCaps)
                    setNetworkAvailable(stillOnline)
                    withContext(Dispatchers.Main) {
                        appStore()?.onNetworkStateChanged(stillOnline)
                    }
                }
                networkDebounceJob.getAndSet(nextJob)?.cancel()
            }
        }
        networkCallback = callback
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }
    }

    private fun startWatchdogLoop(scope: CoroutineScope) {
        scope.launch {
            var retryStep = 0
            while (isActive) {
                val preStore = appStore()
                when {
                    !isNetworkAvailable -> {
                        // Event-driven wait: zero periodic wakeups while offline
                        retryStep = 0
                        withTimeoutOrNull(IDLE_SANITY_INTERVAL_MS) {
                            networkAvailableFlow.first { it }
                        }
                        continue
                    }
                    preStore == null || !preStore.shouldMaintainBackgroundConnection() -> {
                        retryStep = 0
                        delay(IDLE_SANITY_INTERVAL_MS)
                        continue
                    }
                    preStore.isBridgeConnected -> {
                        // Event-driven wait: wake immediately on disconnect instead of polling every 5 minutes
                        retryStep = 0
                        withTimeoutOrNull(IDLE_SANITY_INTERVAL_MS) {
                            preStore.bridgeConnectedFlow.first { !it }
                        }
                        continue
                    }
                    else -> {
                        val backoff = WATCHDOG_RETRY_BACKOFFS_MS[retryStep.coerceAtMost(WATCHDOG_RETRY_BACKOFFS_MS.lastIndex)]
                        if (retryStep < WATCHDOG_RETRY_BACKOFFS_MS.lastIndex) retryStep++
                        // Cancel backoff immediately if Socket.IO reconnects on its own
                        val reconnected = withTimeoutOrNull(backoff) {
                            preStore.bridgeConnectedFlow.first { it }
                        }
                        if (reconnected == true) {
                            retryStep = 0
                            continue
                        }
                    }
                }
                val store = appStore() ?: continue
                if (store.shouldMaintainBackgroundConnection() && isNetworkAvailable && !store.isBridgeConnected) {
                    val wakeLock = acquireBriefWakeLockIfScreenOff()
                    try {
                        withContext(Dispatchers.Main) {
                            store.ensureConnectedFromBackground()
                        }
                        withTimeoutOrNull(8_000L) {
                            store.bridgeConnectedFlow.first { it }
                        }
                        if (store.isBridgeConnected) {
                            retryStep = 0
                        }
                    } finally {
                        if (wakeLock?.isHeld == true) {
                            runCatching { wakeLock.release() }
                        }
                    }
                }
            }
        }
    }

    private fun acquireBriefWakeLockIfScreenOff(): PowerManager.WakeLock? = runCatching {
        val pm = getSystemService(PowerManager::class.java) ?: return null
        if (pm.isInteractive) return null
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hikaria:watchdog").apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }
    }.getOrNull()

    private fun hasUsableNetwork(caps: NetworkCapabilities?): Boolean =
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun appStore(): AppStore? = (application as? HikariaApplication)?.store

    companion object {
        private const val ACTION_STOP = "im.yunluo7.hikaria.action.STOP_BRIDGE_SERVICE"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val EXTRA_SHOW_RECONNECT = "extra_show_reconnect"
        private const val IDLE_SANITY_INTERVAL_MS = 1_800_000L
        private val WATCHDOG_RETRY_BACKOFFS_MS = longArrayOf(30_000L, 60_000L, 120_000L, 300_000L)

        var isRunning by mutableStateOf(false)
            private set

        @Volatile
        private var isStopping: Boolean = false

        @Volatile
        private var lastPostedStatus: KeepAliveStatus? = null

        private val networkAvailableFlow = MutableStateFlow(true)

        @Volatile
        var isNetworkAvailable: Boolean = true
            private set

        private fun setNetworkAvailable(available: Boolean) {
            isNetworkAvailable = available
            networkAvailableFlow.value = available
        }

        internal fun shouldSkipStatusNotificationUpdate(status: KeepAliveStatus): Boolean =
            isRunning && !isStopping && lastPostedStatus == status

        fun startOrUpdate(context: Context, status: KeepAliveStatus) {
            if (!status.shouldRunService) {
                stop(context)
                return
            }
            if (isRunning && !isStopping) {
                if (lastPostedStatus == status) {
                    return
                }
                lastPostedStatus = status
                val notification = BridgeNotificationManager.buildStatusNotification(
                    context = context,
                    title = status.title,
                    subtitle = status.subtitle,
                    showReconnectAction = status.showReconnectAction,
                )
                runCatching {
                    NotificationManagerCompat.from(context).notify(
                        BridgeNotificationManager.STATUS_NOTIFICATION_ID,
                        notification,
                    )
                }
                return
            }
            isStopping = false
            val intent = Intent(context, BridgeForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, status.title)
                putExtra(EXTRA_SUBTITLE, status.subtitle)
                putExtra(EXTRA_SHOW_RECONNECT, status.showReconnectAction)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun startOrUpdate(context: Context, title: String, subtitle: String) {
            startOrUpdate(
                context,
                KeepAliveStatus(
                    shouldRunService = true,
                    title = title,
                    subtitle = subtitle,
                ),
            )
        }

        fun stop(context: Context) {
            isStopping = true
            lastPostedStatus = null
            val intent = Intent(context, BridgeForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
