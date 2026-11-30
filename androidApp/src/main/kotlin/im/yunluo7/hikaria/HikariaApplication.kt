// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.service.BridgeKeepAliveWorker
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.ui.media.ApngDecoder
import im.yunluo7.hikaria.ui.media.CachedMediaImageFetcher
import im.yunluo7.hikaria.ui.media.CachedMediaImageKeyer
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailFetcher
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailKeyer
import im.yunluo7.hikaria.ui.media.ResilientGifDecoder
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit

class HikariaApplication : Application(), SingletonImageLoader.Factory {

    val appPreferences: AppPreferences by lazy {
        AppPreferences(applicationContext)
    }

    val initialPrefsState: AppPreferencesState by lazy {
        appPreferences.load()
    }

    val localCacheStore: LocalCacheStore by lazy {
        LocalCacheStore(applicationContext)
    }

    val mediaCacheManager: MediaCacheManager by lazy {
        MediaCacheManager(applicationContext, localCacheStore)
    }

    val store: AppStore by lazy {
        AppStore(
            prefs = appPreferences,
            appContext = applicationContext,
            injectedCacheStore = localCacheStore,
            injectedMediaCache = mediaCacheManager,
            initialPrefsState = initialPrefsState,
        )
    }

    override fun onCreate() {
        super.onCreate()
        BridgeNotificationManager.ensureChannels(this)
        val initialPrefs = initialPrefsState
        if (initialPrefs.backgroundKeepAlive &&
            initialPrefs.bridgeConfig.serverUrl.isNotBlank() &&
            Ed25519Auth.isValidPrivateKeyHex(initialPrefs.bridgeConfig.privateKey)
        ) {
            BridgeKeepAliveWorker.enqueuePeriodic(this)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val imageHttpClient = OkHttpClient.Builder()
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
                add(CachedMediaImageFetcher.Factory(mediaCacheManager))
                add(LocalVideoThumbnailKeyer())
                add(LocalVideoThumbnailFetcher.Factory(this@HikariaApplication))
            }
            .crossfade(true)
            .build()
    }
}
