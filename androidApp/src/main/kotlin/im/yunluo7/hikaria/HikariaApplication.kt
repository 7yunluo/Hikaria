// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.transitionFactory
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryCodec
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AndroidAccountPaths
import im.yunluo7.hikaria.data.AndroidAccountRegistryStore
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.SharedHttpClients
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.service.BridgeKeepAliveWorker
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.media.ApngDecoder
import im.yunluo7.hikaria.ui.media.CachedMediaImageFetcher
import im.yunluo7.hikaria.ui.media.CachedMediaImageKeyer
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailFetcher
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailKeyer
import im.yunluo7.hikaria.ui.media.ResilientGifDecoder
import im.yunluo7.hikaria.ui.media.StaticOnlyCrossfadeTransitionFactory
import im.yunluo7.hikaria.ui.media.VideoPosterManager
import im.yunluo7.hikaria.ui.media.clearAnimatedEmojiCache
import im.yunluo7.hikaria.ui.media.clearQqLottieCache
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class AccountContext(
    val accountId: String,
    val paths: AndroidAccountPaths,
    val prefs: AppPreferences,
    val cacheStore: LocalCacheStore,
    val mediaCache: MediaCacheManager,
    val store: AppStore,
) {
    fun close(flushExecutor: Executor? = null) {
        store.close(flushExecutor)
    }
}

class HikariaApplication : Application(), SingletonImageLoader.Factory {

    private val contextLock = Any()
    private val cleanupExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "hikaria-bg-cleanup").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }
    private val pendingCloseFutures = java.util.concurrent.ConcurrentHashMap<String, Future<*>>()

    val registryStore: AndroidAccountRegistryStore by lazy {
        AndroidAccountRegistryStore(applicationContext)
    }

    var accountRegistry by mutableStateOf(AccountRegistryState())
        private set

    var activeAccountContext by mutableStateOf<AccountContext?>(null)
        private set

    val appPreferences: AppPreferences
        get() = ensureAccountContextInitialized().prefs

    val initialPrefsState: AppPreferencesState
        get() = ensureAccountContextInitialized().store.prefsState

    val localCacheStore: LocalCacheStore
        get() = ensureAccountContextInitialized().cacheStore

    val mediaCacheManager: MediaCacheManager
        get() = ensureAccountContextInitialized().mediaCache

    val store: AppStore
        get() = ensureAccountContextInitialized().store

    fun ensureAccountContextInitialized(): AccountContext {
        activeAccountContext?.let { return it }
        synchronized(contextLock) {
            activeAccountContext?.let { return it }
            val loaded = registryStore.load()
            accountRegistry = loaded
            val ctx = buildAccountContext(loaded.activeId)
            activeAccountContext = ctx
            return ctx
        }
    }

    private fun buildAccountContext(accountId: String): AccountContext {
        pendingCloseFutures.remove(accountId)?.let { future ->
            runCatching { future.get(3, TimeUnit.SECONDS) }
        }
        val paths = AndroidAccountPaths(applicationContext, accountId)
        val prefs = AppPreferences(applicationContext, accountId)
        val initialPrefs = prefs.load()
        val cacheStore = LocalCacheStore(applicationContext, paths.cacheDbName)
        val mediaCache = MediaCacheManager(applicationContext, cacheStore, paths.mediaCacheDir)
        val store = AppStore(
            prefs = prefs,
            appContext = applicationContext,
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            initialPrefsState = initialPrefs,
            accountId = accountId,
            accountPaths = paths,
            onAccountIdentityChanged = ::updateAccountIdentity,
        )
        return AccountContext(
            accountId = accountId,
            paths = paths,
            prefs = prefs,
            cacheStore = cacheStore,
            mediaCache = mediaCache,
            store = store,
        )
    }

    fun switchAccount(accountId: String, connectImmediately: Boolean = true): AppStore {
        synchronized(contextLock) {
            val current = ensureAccountContextInitialized()
            if (accountRegistry.find(accountId) == null) return current.store
            if (current.accountId == accountId) {
                if (connectImmediately) current.store.connectIfConfigured()
                return current.store
            }
            val wasForeground = current.store.appForegroundState
            AvatarRefreshState.clear()
            VideoPosterManager.clearMemoryCache()
            runCatching { coil3.SingletonImageLoader.get(applicationContext).memoryCache?.clear() }
            current.close { task ->
                val closingAccountId = current.accountId
                lateinit var futureTask: FutureTask<Unit>
                futureTask = FutureTask {
                    try {
                        task.run()
                    } finally {
                        pendingCloseFutures.remove(closingAccountId, futureTask)
                    }
                }
                pendingCloseFutures[closingAccountId] = futureTask
                cleanupExecutor.execute(futureTask)
            }
            val nextRegistry = accountRegistry.withActive(accountId)
            accountRegistry = nextRegistry
            registryStore.save(nextRegistry)
            val nextCtx = buildAccountContext(accountId)
            activeAccountContext = nextCtx
            if (wasForeground) {
                nextCtx.store.setAppInForeground(true)
            }
            if (connectImmediately) {
                nextCtx.store.connectIfConfigured()
            }
            nextCtx.store.syncForegroundService()
            return nextCtx.store
        }
    }

    fun addAccount(
        serverUrl: String,
        privateKey: String,
        label: String = "",
        activate: Boolean = true,
    ): AccountProfile {
        val cleanUrl = serverUrl.trim().ifEmpty { BridgeConfig.DEFAULT_BRIDGE_URL }
        val cleanKey = privateKey.trim()
        val cleanLabel = label.replace("\n", " ").trim().take(AccountRegistryState.MAX_LABEL_LENGTH)
        val profile = synchronized(contextLock) {
            ensureAccountContextInitialized()
            val newId = AccountRegistryCodec.newAccountId(accountRegistry.accounts.map { it.id })
            val newPrefs = AppPreferences(applicationContext, newId)
            val baseState = newPrefs.load()
            newPrefs.save(
                baseState.copy(
                    bridgeConfig = BridgeConfig(serverUrl = cleanUrl, privateKey = cleanKey),
                ),
            )
            val created = AccountProfile(
                id = newId,
                label = cleanLabel,
                serverUrl = cleanUrl,
                createdAtMs = System.currentTimeMillis(),
            )
            val nextRegistry = accountRegistry.withAdded(created, activate = false)
            accountRegistry = nextRegistry
            registryStore.save(nextRegistry)
            created
        }
        if (activate) {
            switchAccount(profile.id, connectImmediately = true)
        }
        return profile
    }

    fun renameAccount(accountId: String, label: String) {
        synchronized(contextLock) {
            ensureAccountContextInitialized()
            val nextRegistry = accountRegistry.withRenamed(accountId, label)
            if (nextRegistry != accountRegistry) {
                accountRegistry = nextRegistry
                registryStore.save(nextRegistry)
            }
        }
    }

    fun removeAccount(accountId: String): Boolean {
        val removed = synchronized(contextLock) {
            ensureAccountContextInitialized()
            val nextRegistry = accountRegistry.withRemoved(accountId)
            if (nextRegistry == accountRegistry) return false
            accountRegistry = nextRegistry
            registryStore.save(nextRegistry)
            true
        }
        if (removed) {
            BridgeNotificationManager.cancelAllForAccount(applicationContext, accountId)
            cleanupExecutor.execute {
                AndroidAccountPaths.deleteAccountStorage(applicationContext, accountId)
            }
        }
        return removed
    }

    private fun updateAccountIdentity(
        accountId: String,
        uin: Long,
        nick: String,
        serverUrl: String,
    ) {
        synchronized(contextLock) {
            var next = accountRegistry
                .withIdentity(accountId, uin, nick)
            if (serverUrl.isNotBlank()) {
                next = next.withServerUrl(accountId, serverUrl)
            }
            if (next != accountRegistry) {
                accountRegistry = next
                registryStore.save(next)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val initialPrefs = ensureAccountContextInitialized().store.prefsState
        val shouldScheduleKeepAlive = initialPrefs.backgroundKeepAlive &&
            initialPrefs.bridgeConfig.serverUrl.isNotBlank() &&
            Ed25519Auth.isValidPrivateKeyHex(initialPrefs.bridgeConfig.privateKey)
        val appCtx = applicationContext
        cleanupExecutor.execute {
            runCatching { BridgeNotificationManager.ensureChannels(appCtx) }
            if (shouldScheduleKeepAlive) {
                runCatching { BridgeKeepAliveWorker.enqueuePeriodic(appCtx) }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            clearAnimatedEmojiCache()
            clearQqLottieCache()
            BridgeNotificationManager.trimAvatarCache(aggressive = aggressive)
            activeAccountContext?.store?.trimInMemoryCaches(aggressive = aggressive)
            runCatching {
                val loader = coil3.SingletonImageLoader.get(this)
                val memCache = loader.memoryCache
                if (memCache != null) {
                    if (aggressive) {
                        memCache.clear()
                    } else {
                        memCache.trimToSize(memCache.maxSize / 2)
                    }
                }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val imageHttpClient = SharedHttpClients.baseClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBuilder = req.newBuilder()
                var modified = false
                if (req.header("User-Agent") == null) {
                    reqBuilder.header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
                    modified = true
                }
                if (req.header("Referer") == null) {
                    QqImageUrlPolicy.resolveImageReferer(req.url.toString())?.let { referer ->
                        reqBuilder.header("Referer", referer)
                        modified = true
                    }
                }
                chain.proceed(if (modified) reqBuilder.build() else req)
            }
            .build()
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache").toOkioPath())
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
                add(ApngDecoder.Factory())
                add(ResilientGifDecoder.Factory())
                add(AnimatedImageDecoder.Factory())
                add(CachedMediaImageKeyer())
                add(CachedMediaImageFetcher.Factory { this@HikariaApplication.mediaCacheManager })
                add(LocalVideoThumbnailKeyer())
                add(LocalVideoThumbnailFetcher.Factory(this@HikariaApplication))
            }
            .transitionFactory(StaticOnlyCrossfadeTransitionFactory)
            .build()
    }
}
