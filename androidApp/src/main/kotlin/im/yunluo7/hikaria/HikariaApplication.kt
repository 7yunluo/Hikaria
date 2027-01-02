// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Handler
import android.os.Looper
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
import com.airbnb.lottie.LottieCompositionFactory
import im.yunluo7.hikaria.data.AccountProfile
import im.yunluo7.hikaria.data.AccountRegistryCodec
import im.yunluo7.hikaria.data.AccountRegistryState
import im.yunluo7.hikaria.data.AndroidAccountPaths
import im.yunluo7.hikaria.data.AndroidAccountRegistryStore
import im.yunluo7.hikaria.data.AndroidFontManager
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.data.SharedHttpClients
import im.yunluo7.hikaria.data.SharedMemoryCaches
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.service.BridgeKeepAliveWorker
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.components.clearAiAvatarCache
import im.yunluo7.hikaria.ui.components.clearWallpaperMetaCaches
import im.yunluo7.hikaria.ui.media.ApngDecoder
import im.yunluo7.hikaria.ui.media.CachedMediaImageFetcher
import im.yunluo7.hikaria.ui.media.CachedMediaImageKeyer
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailFetcher
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailKeyer
import im.yunluo7.hikaria.ui.media.ResilientGifDecoder
import im.yunluo7.hikaria.ui.media.StaticOnlyCrossfadeTransitionFactory
import im.yunluo7.hikaria.ui.media.VideoPosterManager
import im.yunluo7.hikaria.ui.media.clearAnimatedEmojiCache
import im.yunluo7.hikaria.ui.media.clearApngFrameCache
import im.yunluo7.hikaria.ui.media.clearCachedMediaMimeCache
import im.yunluo7.hikaria.ui.media.clearQqLottieCache
import im.yunluo7.hikaria.ui.media.trimAnimatedEmojiCache
import im.yunluo7.hikaria.ui.media.trimApngFrameCacheToHalf
import im.yunluo7.hikaria.ui.media.trimQqLottieCache
import im.yunluo7.hikaria.ui.screens.QqFaceThumbnailPrewarmer
import im.yunluo7.hikaria.ui.screens.trimMarkdownBlocksCache
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

internal enum class MemoryTrimTier {
    NONE,
    MODERATE,
    AGGRESSIVE,
}

private const val COIL_MEMORY_CACHE_MIN_BYTES = 8L * 1024L * 1024L
private const val COIL_MEMORY_CACHE_MAX_BYTES = 64L * 1024L * 1024L
private const val COIL_MEMORY_CACHE_HEAP_RATIO = 0.18
private const val BACKGROUND_WARM_TRIM_DELAY_MS = 30_000L
private const val BACKGROUND_DEEP_TRIM_DELAY_MS = 180_000L

internal fun resolveCoilMemoryCacheMaxBytes(maxHeapBytes: Long): Long {
    if (maxHeapBytes <= 0L) return COIL_MEMORY_CACHE_MIN_BYTES
    val scaled = (maxHeapBytes.toDouble() * COIL_MEMORY_CACHE_HEAP_RATIO).toLong()
    return scaled.coerceIn(COIL_MEMORY_CACHE_MIN_BYTES, COIL_MEMORY_CACHE_MAX_BYTES)
}

@Suppress("DEPRECATION")
internal fun resolveMemoryTrimTier(level: Int): MemoryTrimTier = when {
    level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> MemoryTrimTier.AGGRESSIVE
    level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> MemoryTrimTier.MODERATE
    else -> MemoryTrimTier.NONE
}

internal fun shouldEvictCoilMemoryCacheKey(
    memoryCacheKey: String,
    invalidatedKeys: Set<String>,
): Boolean {
    if (memoryCacheKey.isBlank() || invalidatedKeys.isEmpty()) return false
    for (invalidated in invalidatedKeys) {
        if (invalidated.isBlank()) continue
        if (memoryCacheKey == invalidated ||
            memoryCacheKey.startsWith("$invalidated:") ||
            memoryCacheKey.startsWith("$invalidated@")
        ) {
            return true
        }
    }
    return false
}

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

    @Volatile
    private var imageLoaderCreated: Boolean = false
    val isImageLoaderCreated: Boolean
        get() = imageLoaderCreated

    private val backgroundTrimHandler = Handler(Looper.getMainLooper())
    private var pendingBackgroundWarmTrim: Runnable? = null
    private var pendingBackgroundDeepTrim: Runnable? = null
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
        val mediaCache = MediaCacheManager(
            context = applicationContext,
            store = cacheStore,
            mediaRootDir = paths.mediaCacheDir,
            eagerLoadIndex = false,
            onCacheKeysInvalidated = ::evictCoilMemoryCacheKeys,
        )
        val store = AppStore(
            prefs = prefs,
            appContext = applicationContext,
            injectedCacheStore = cacheStore,
            injectedMediaCache = mediaCache,
            initialPrefsState = initialPrefs,
            accountId = accountId,
            accountPaths = paths,
            onAccountIdentityChanged = ::updateAccountIdentity,
            deferUiHydration = true,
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
            clearAiAvatarCache()
            clearApngFrameCache()
            clearAnimatedEmojiCache()
            clearQqLottieCache()
            runCatching { LottieCompositionFactory.clearCache(applicationContext) }
            clearCachedMediaMimeCache()
            clearWallpaperMetaCaches()
            trimMarkdownBlocksCache(aggressive = true)
            QqFaceThumbnailPrewarmer.clearWarmedKeys()
            AndroidFontManager.trimCaches(activeCacheKey = null, aggressive = true)
            VideoPosterManager.clearMemoryCache()
            SharedMemoryCaches.clearAll()
            evictAllIdleHttpConnectionsOffMain()
            if (imageLoaderCreated) {
                runCatching { coil3.SingletonImageLoader.get(applicationContext).memoryCache?.clear() }
            }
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
                nextCtx.store.onUiAttached()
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

    private fun evictCoilMemoryCacheKeys(invalidatedKeys: Set<String>) {
        if (!imageLoaderCreated || invalidatedKeys.isEmpty()) return
        runCatching {
            val memCache = SingletonImageLoader.get(applicationContext).memoryCache ?: return
            val keysToRemove = memCache.keys.filter { memKey ->
                shouldEvictCoilMemoryCacheKey(memKey.key, invalidatedKeys)
            }
            for (key in keysToRemove) {
                memCache.remove(key)
            }
        }
    }

    private fun evictAllIdleHttpConnectionsOffMain() {
        cleanupExecutor.execute {
            runCatching { SharedHttpClients.evictIdleConnections() }
            runCatching { SharedMemoryCaches.evictIdleHttpConnections() }
        }
    }

    fun onUiForegroundStarted(store: AppStore) {
        cancelBackgroundDeepTrim()
        store.onUiAttached()
    }

    /**
     * Schedules two-tier background memory shedding after the UI stops:
     * - Tier 1 (30s): warm trim preserving active room, room list/avatar thumbnails,
     *   sticker/stamp metadata, and SQLite mmap for zero-flash short app switches.
     * - Tier 2 (180s): deep hibernation releasing heavy caches and SQLite mmap.
     */
    fun scheduleBackgroundDeepTrim() {
        cancelBackgroundDeepTrim()
        val warmTask = Runnable {
            pendingBackgroundWarmTrim = null
            val ctx = activeAccountContext ?: return@Runnable
            if (ctx.store.appForegroundState) return@Runnable
            performBackgroundWarmTrim()
        }
        val deepTask = Runnable {
            pendingBackgroundDeepTrim = null
            val ctx = activeAccountContext ?: return@Runnable
            if (ctx.store.appForegroundState) return@Runnable
            performBackgroundDeepTrim(uiDestroyed = false, keepActiveRoomTail = false)
        }
        pendingBackgroundWarmTrim = warmTask
        pendingBackgroundDeepTrim = deepTask
        backgroundTrimHandler.postDelayed(warmTask, BACKGROUND_WARM_TRIM_DELAY_MS)
        backgroundTrimHandler.postDelayed(deepTask, BACKGROUND_DEEP_TRIM_DELAY_MS)
    }

    fun cancelBackgroundDeepTrim() {
        pendingBackgroundWarmTrim?.let { backgroundTrimHandler.removeCallbacks(it) }
        pendingBackgroundWarmTrim = null
        pendingBackgroundDeepTrim?.let { backgroundTrimHandler.removeCallbacks(it) }
        pendingBackgroundDeepTrim = null
    }

    /**
     * Tier 1 warm trim (30s in background, Activity still alive): trims heavy decode buffers
     * while retaining warm Coil LRU (25%), hot metadata/waveforms, sticker/stamp indices,
     * wallpaper/poster metadata, and SQLite mmap so returning after a brief app switch has
     * zero blank flash.
     */
    fun performBackgroundWarmTrim() {
        val ctx = activeAccountContext
        if (ctx?.store?.appForegroundState == true) return
        trimApngFrameCacheToHalf()
        trimAnimatedEmojiCache(aggressive = false)
        trimQqLottieCache(aggressive = false)
        trimMarkdownBlocksCache(aggressive = false)
        AndroidFontManager.trimCaches(
            activeCacheKey = ctx?.store?.prefsState?.appFont?.cacheKey,
            aggressive = false,
        )
        BridgeNotificationManager.trimAvatarCache(aggressive = false)
        SharedMemoryCaches.trim(aggressive = false)
        evictAllIdleHttpConnectionsOffMain()
        ctx?.store?.performBackgroundWarmTrim()
        if (imageLoaderCreated) {
            runCatching {
                val memCache = coil3.SingletonImageLoader.get(this).memoryCache
                if (memCache != null) {
                    memCache.trimToSize(memCache.maxSize / 4)
                }
            }
        }
    }

    /**
     * Tier 2 deep background/headless hibernation triggered after 180s continuous background
     * or immediately when the Activity is destroyed / task swiped away while the foreground
     * service keeps the process alive (where Android 14+ does not deliver TRIM_MEMORY_BACKGROUND).
     */
    fun performBackgroundDeepTrim(
        uiDestroyed: Boolean,
        keepActiveRoomTail: Boolean = false,
    ) {
        cancelBackgroundDeepTrim()
        val ctx = activeAccountContext
        if (!uiDestroyed && ctx?.store?.appForegroundState == true) return
        clearApngFrameCache()
        clearAnimatedEmojiCache()
        clearQqLottieCache()
        runCatching { LottieCompositionFactory.clearCache(this) }
        clearAiAvatarCache()
        clearCachedMediaMimeCache()
        clearWallpaperMetaCaches()
        if (uiDestroyed) {
            VideoPosterManager.clearMemoryCache()
        }
        QqFaceThumbnailPrewarmer.clearWarmedKeys()
        trimMarkdownBlocksCache(aggressive = true)
        AndroidFontManager.trimCaches(
            activeCacheKey = if (uiDestroyed) null else ctx?.store?.prefsState?.appFont?.cacheKey,
            aggressive = true,
        )
        BridgeNotificationManager.trimAvatarCache(aggressive = true)
        SharedMemoryCaches.trim(aggressive = true)
        evictAllIdleHttpConnectionsOffMain()
        ctx?.store?.performBackgroundDeepTrim(
            uiDestroyed = uiDestroyed,
            keepActiveRoomTail = keepActiveRoomTail,
        )
        if (imageLoaderCreated) {
            runCatching { coil3.SingletonImageLoader.get(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val tier = resolveMemoryTrimTier(level)
        if (tier == MemoryTrimTier.NONE) return
        val aggressive = tier == MemoryTrimTier.AGGRESSIVE
        if (aggressive) {
            clearApngFrameCache()
        } else {
            trimApngFrameCacheToHalf()
        }
        trimAnimatedEmojiCache(aggressive = aggressive)
        trimQqLottieCache(aggressive = aggressive)
        trimMarkdownBlocksCache(aggressive = aggressive)
        AndroidFontManager.trimCaches(
            activeCacheKey = activeAccountContext?.store?.prefsState?.appFont?.cacheKey,
            aggressive = aggressive,
        )
        BridgeNotificationManager.trimAvatarCache(aggressive = aggressive)
        SharedMemoryCaches.trim(aggressive = aggressive)
        evictAllIdleHttpConnectionsOffMain()
        if (aggressive) {
            runCatching { LottieCompositionFactory.clearCache(this) }
            clearAiAvatarCache()
            clearCachedMediaMimeCache()
            clearWallpaperMetaCaches()
            if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
                VideoPosterManager.clearMemoryCache()
            }
            QqFaceThumbnailPrewarmer.clearWarmedKeys()
        }
        activeAccountContext?.store?.trimInMemoryCaches(aggressive = aggressive)
        if (imageLoaderCreated) {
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
        imageLoaderCreated = true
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
                    .maxSizeBytes(resolveCoilMemoryCacheMaxBytes(Runtime.getRuntime().maxMemory()))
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
