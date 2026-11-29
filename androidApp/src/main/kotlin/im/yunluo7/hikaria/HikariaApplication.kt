// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import im.yunluo7.hikaria.data.AppPreferences
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.LocalCacheStore
import im.yunluo7.hikaria.data.MediaCacheManager
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.service.BridgeKeepAliveWorker
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.ui.media.CachedMediaImageFetcher
import im.yunluo7.hikaria.ui.media.CachedMediaImageKeyer
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailFetcher
import im.yunluo7.hikaria.ui.media.LocalVideoThumbnailKeyer
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class HikariaApplication : Application(), ImageLoaderFactory {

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

    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val next = if (req.header("User-Agent") == null) {
                    req.newBuilder()
                        .header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
                        .build()
                } else {
                    req
                }
                chain.proceed(next)
            }
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .components {
                add(ImageDecoderDecoder.Factory())
                add(CachedMediaImageKeyer())
                add(CachedMediaImageFetcher.Factory(mediaCacheManager))
                add(LocalVideoThumbnailKeyer())
                add(LocalVideoThumbnailFetcher.Factory(this@HikariaApplication))
            }
            .crossfade(true)
            .build()
    }
}
