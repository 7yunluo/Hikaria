// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.protocol.Ed25519Auth
import java.io.File

/** Android 端按账号隔离的目录与文件名解析。 */
class AndroidAccountPaths(
    context: Context,
    val accountId: String = LEGACY_ACCOUNT_ID,
) {
    init {
        require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
    }

    private val appContext: Context = context.applicationContext

    val isLegacy: Boolean get() = accountId == LEGACY_ACCOUNT_ID

    val prefsName: String
        get() = if (isLegacy) AppPreferences.LEGACY_PREFS_NAME else "hikaria_prefs_$accountId"

    val cacheDbName: String
        get() = if (isLegacy) LocalCacheStore.DB_NAME else "hikaria_cache_$accountId.db"

    val mediaCacheDir: File by lazy {
        if (isLegacy) {
            File(appContext.cacheDir, "media_cache")
        } else {
            val target = File(appContext.cacheDir, "media_cache_accounts/$accountId")
            val legacySibling = File(appContext.cacheDir, "media_cache_$accountId")
            if (legacySibling.exists() && !target.exists()) {
                target.parentFile?.mkdirs()
                runCatching { legacySibling.renameTo(target) }
            }
            target
        }
    }

    val accountFilesDir: File by lazy {
        if (isLegacy) appContext.filesDir else File(appContext.filesDir, "accounts/$accountId")
    }

    val wallpapersDir: File by lazy {
        File(accountFilesDir, "wallpapers")
    }

    val stickersDir: File by lazy {
        if (isLegacy) resolveAndroidStickersDir(appContext) else File(accountFilesDir, "local_stickers")
    }

    val legacyStickersDir: File? by lazy {
        if (isLegacy) File(appContext.filesDir, "local_stickers") else null
    }

    val stickerStateFile: File by lazy {
        File(accountFilesDir, "local_sticker_state.json")
    }

    val stickerSyncBaselineFile: File by lazy {
        File(accountFilesDir, "local_sticker_sync_baseline.json")
    }

    companion object {
        fun deleteAccountStorage(context: Context, accountId: String) {
            require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
            val appCtx = context.applicationContext
            val paths = AndroidAccountPaths(appCtx, accountId)
            runCatching { appCtx.deleteDatabase(paths.cacheDbName) }
            runCatching { paths.mediaCacheDir.deleteRecursively() }
            if (!paths.isLegacy) {
                runCatching { File(appCtx.cacheDir, "media_cache_$accountId").deleteRecursively() }
                runCatching { paths.accountFilesDir.deleteRecursively() }
                runCatching { appCtx.deleteSharedPreferences(paths.prefsName) }
            } else {
                runCatching { paths.wallpapersDir.deleteRecursively() }
                runCatching { paths.stickerStateFile.delete() }
                runCatching { paths.stickerSyncBaselineFile.delete() }
                val legacyPrefs = appCtx.getSharedPreferences(AppPreferences.LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                legacyPrefs.edit().apply {
                    AccountScopedPreferenceKeys.KEYS.forEach { remove(it) }
                }.apply()
            }
        }
    }
}

/** Android 端账号注册表持久化存储（SharedPreferences `hikaria_registry`）。 */
class AndroidAccountRegistryStore(
    context: Context,
) {
    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(REGISTRY_PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private var cachedRawJson: String? = null
    private var cachedState: AccountRegistryState? = null

    fun load(): AccountRegistryState = synchronized(lock) {
        val raw = prefs.getString(KEY_REGISTRY_JSON, null)
        if (!raw.isNullOrBlank()) {
            val cached = cachedState
            if (cached != null && cachedRawJson == raw) {
                return@synchronized cached
            }
            val decoded = AccountRegistryCodec.decode(raw)
            cachedRawJson = raw
            cachedState = decoded
            return@synchronized decoded
        }
        val legacyPrefs = appContext.getSharedPreferences(AppPreferences.LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val legacyUrl = legacyPrefs.getString("bridge_server_url", null)?.trim().orEmpty()
        val legacyKey = legacyPrefs.getString("bridge_private_key", null).orEmpty()
        val shouldSeedUrl = legacyUrl.isNotBlank() &&
            (legacyUrl != BridgeConfig.DEFAULT_BRIDGE_URL || Ed25519Auth.isValidPrivateKeyHex(legacyKey))
        val initial = AccountRegistryState().let { base ->
            if (shouldSeedUrl) base.withServerUrl(LEGACY_ACCOUNT_ID, legacyUrl) else base
        }
        save(initial)
        initial
    }

    fun save(state: AccountRegistryState) = synchronized(lock) {
        val encoded = AccountRegistryCodec.encode(state)
        if (cachedRawJson == encoded && cachedState == state) return@synchronized
        cachedRawJson = encoded
        cachedState = state
        prefs.edit().putString(KEY_REGISTRY_JSON, encoded).apply()
    }

    private companion object {
        const val REGISTRY_PREFS_NAME = "hikaria_registry"
        const val KEY_REGISTRY_JSON = "registry_json"
    }
}
