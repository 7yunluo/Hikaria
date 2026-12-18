// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import im.yunluo7.hikaria.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

const val DEFAULT_CHAT_FONT_SIZE_SP = 15f
const val MIN_CHAT_FONT_SIZE_SP = 12f
const val MAX_CHAT_FONT_SIZE_SP = 22f
const val DEFAULT_UI_SCALE = 1.0f
const val MIN_UI_SCALE = 0.85f
const val MAX_UI_SCALE = 1.20f
const val DEFAULT_TWO_PANE_LEFT_RATIO = 0.425f
const val MIN_TWO_PANE_LEFT_RATIO = 0.28f
const val MAX_TWO_PANE_LEFT_RATIO = 0.52f
const val DEFAULT_EMOJI_PANEL_HEIGHT_DP = 310f
const val MIN_EMOJI_PANEL_HEIGHT_DP = 220f
const val MAX_EMOJI_PANEL_HEIGHT_DP = 560f
const val DEFAULT_COMPOSER_PLACEHOLDER = "输入消息…"
const val MAX_COMPOSER_PLACEHOLDER_LENGTH = 60

fun sanitizeTwoPaneLeftRatio(ratio: Float): Float =
    if (ratio.isFinite()) ratio.coerceIn(MIN_TWO_PANE_LEFT_RATIO, MAX_TWO_PANE_LEFT_RATIO)
    else DEFAULT_TWO_PANE_LEFT_RATIO

fun sanitizeEmojiPanelHeightDp(heightDp: Float): Float =
    if (heightDp.isFinite()) heightDp.coerceIn(MIN_EMOJI_PANEL_HEIGHT_DP, MAX_EMOJI_PANEL_HEIGHT_DP)
    else DEFAULT_EMOJI_PANEL_HEIGHT_DP

@Immutable
data class AppPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorSource: ColorSource = ColorSource.SYSTEM,
    val seedColor: Int = PaletteSeeds.DEFAULT,
    val liquidGlassEnabled: Boolean = true,
    val notificationMode: NotificationMode? = null,
    val notifyPriority: Int = 3,
    val disableAtAll: Boolean = false,
    val removeGroupEmotes: Boolean = false,
    val backgroundKeepAlive: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyWhenAppForegroundOtherRoom: Boolean = true,
    val notifySystemRequests: Boolean = true,
    val showFetchMessageToast: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val hasPromptedNotificationPermission: Boolean = false,
    val bridgeConfig: BridgeConfig = BridgeConfig(),
    val keepMediaPeriod: KeepMediaPeriod = KeepMediaPeriod.ONE_MONTH,
    val maxCacheSize: CacheSizeLimit = CacheSizeLimit.GB_1,
    val lastCacheCleanupMs: Long = 0L,
    val showSelfAvatarInChat: Boolean = false,
    val antiRecallEnabled: Boolean = false,
    val chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    val uiScale: Float = DEFAULT_UI_SCALE,
    val enterToSend: Boolean = false,
    val globalChatWallpaper: ChatWallpaper = ChatWallpaper(),
    val roomChatWallpapers: Map<Long, ChatWallpaper> = emptyMap(),
    val dimChatWallpaperInDarkMode: Boolean = true,
    val voicePlaybackSpeed: Float = 1.0f,
    val playedVoiceIds: Set<String> = emptySet(),
    val loadOriginalImagesByDefault: Boolean = false,
    val recentReactionKeys: List<String> = emptyList(),
    val twoPaneLeftRatio: Float = DEFAULT_TWO_PANE_LEFT_RATIO,
    val emojiPanelHeightDp: Float = DEFAULT_EMOJI_PANEL_HEIGHT_DP,
    val emojiPanelPinned: Boolean = false,
    val bridgeStickerSync: Boolean = false,
    val showMessageSeconds: Boolean = true,
    val composerPlaceholder: String = "",
    val panguEnabled: Boolean = false,
    val blockedWords: List<String> = emptyList(),
    val animatedEmojiEnabled: Boolean = true,
    val customMessageSummaryEnabled: Boolean = false,
    val customMessageSummary: String = "",
) {
    val effectiveComposerPlaceholder: String
        get() = composerPlaceholder.trim().ifEmpty { DEFAULT_COMPOSER_PLACEHOLDER }

    val effectiveCustomMessageSummary: String?
        get() = if (customMessageSummaryEnabled) {
            customMessageSummary.trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

    val chatTextDisplayOptions: ChatTextDisplayOptions
        get() = ChatTextDisplayOptions(
            panguEnabled = panguEnabled,
            blockedWords = blockedWords,
        )

    fun effectiveWallpaperFor(roomId: Long): ChatWallpaper =
        roomChatWallpapers[roomId] ?: globalChatWallpaper
}

class AppPreferences(
    context: Context,
    val accountId: String = LEGACY_ACCOUNT_ID,
) {
    init {
        require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
    }

    private val appContext = context.applicationContext
    private val globalPrefs: SharedPreferences =
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    private val accountPrefs: SharedPreferences =
        if (accountId == LEGACY_ACCOUNT_ID) {
            globalPrefs
        } else {
            appContext.getSharedPreferences("hikaria_prefs_$accountId", Context.MODE_PRIVATE)
        }

    fun load(): AppPreferencesState = AppPreferencesState(
        themeMode = ThemeMode.fromId(globalPrefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.id)),
        colorSource = ColorSource.fromId(globalPrefs.getString(KEY_COLOR_SOURCE, ColorSource.SYSTEM.id)),
        seedColor = globalPrefs.getInt(KEY_SEED_COLOR, PaletteSeeds.DEFAULT),
        liquidGlassEnabled = globalPrefs.getBoolean(KEY_LIQUID_GLASS, true),
        notificationMode = NotificationMode.fromId(accountPrefs.getString(KEY_NOTIFICATION_MODE, null)),
        notifyPriority = accountPrefs.getInt(KEY_NOTIFY_PRIORITY, 3).coerceIn(1, 5),
        disableAtAll = accountPrefs.getBoolean(KEY_DISABLE_AT_ALL, false),
        removeGroupEmotes = accountPrefs.getBoolean(KEY_REMOVE_GROUP_EMOTES, false),
        backgroundKeepAlive = globalPrefs.getBoolean(KEY_BACKGROUND_KEEP_ALIVE, true),
        notificationsEnabled = globalPrefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
        notifyWhenAppForegroundOtherRoom = globalPrefs.getBoolean(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, true),
        notifySystemRequests = accountPrefs.getBoolean(KEY_NOTIFY_SYSTEM_REQUESTS, true),
        showFetchMessageToast = globalPrefs.getBoolean(KEY_SHOW_FETCH_MESSAGE_TOAST, false),
        autoStartOnBoot = globalPrefs.getBoolean(KEY_AUTO_START_ON_BOOT, true),
        hasPromptedNotificationPermission = globalPrefs.getBoolean(KEY_HAS_PROMPTED_NOTIF_PERM, false),
        bridgeConfig = BridgeConfig(
            serverUrl = accountPrefs.getString(KEY_SERVER_URL, BridgeConfig.DEFAULT_BRIDGE_URL)
                ?.takeIf { it.isNotBlank() } ?: BridgeConfig.DEFAULT_BRIDGE_URL,
            privateKey = accountPrefs.getString(KEY_PRIVATE_KEY, "") ?: "",
            extraServerUrls = BridgeEndpointPolicy.decodeUrls(accountPrefs.getString(KEY_SERVER_URLS, null)),
            pinnedServerUrl = accountPrefs.getString(KEY_PINNED_SERVER_URL, "") ?: "",
        ),
        keepMediaPeriod = KeepMediaPeriod.fromId(globalPrefs.getString(KEY_KEEP_MEDIA, KeepMediaPeriod.ONE_MONTH.id)),
        maxCacheSize = CacheSizeLimit.fromId(globalPrefs.getString(KEY_MAX_CACHE_SIZE, CacheSizeLimit.GB_1.id)),
        lastCacheCleanupMs = accountPrefs.getLong(KEY_LAST_CACHE_CLEANUP_MS, 0L),
        showSelfAvatarInChat = globalPrefs.getBoolean(KEY_SHOW_SELF_AVATAR_IN_CHAT, false),
        antiRecallEnabled = accountPrefs.getBoolean(KEY_ANTI_RECALL_ENABLED, false),
        chatFontSizeSp = globalPrefs.getFloat(KEY_CHAT_FONT_SIZE_SP, DEFAULT_CHAT_FONT_SIZE_SP)
            .coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP),
        uiScale = globalPrefs.getFloat(KEY_UI_SCALE, DEFAULT_UI_SCALE)
            .coerceIn(MIN_UI_SCALE, MAX_UI_SCALE),
        enterToSend = globalPrefs.getBoolean(KEY_ENTER_TO_SEND, false),
        globalChatWallpaper = accountPrefs.getString(KEY_GLOBAL_CHAT_WALLPAPER, null)
            ?.takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { ChatWallpaper.fromJson(JSONObject(raw)) }.getOrNull() }
            ?: ChatWallpaper(),
        roomChatWallpapers = ChatWallpaper.decodeRoomMap(accountPrefs.getString(KEY_ROOM_CHAT_WALLPAPERS, null)),
        dimChatWallpaperInDarkMode = globalPrefs.getBoolean(KEY_DIM_CHAT_WALLPAPER_IN_DARK_MODE, true),
        voicePlaybackSpeed = normalizeVoiceSpeed(globalPrefs.getFloat(KEY_VOICE_PLAYBACK_SPEED, 1.0f)),
        playedVoiceIds = decodePlayedVoiceIds(accountPrefs.getString(KEY_PLAYED_VOICE_IDS, null)),
        loadOriginalImagesByDefault = globalPrefs.getBoolean(KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT, false),
        recentReactionKeys = decodeRecentReactionKeys(accountPrefs.getString(KEY_RECENT_REACTION_KEYS, null)),
        twoPaneLeftRatio = sanitizeTwoPaneLeftRatio(
            globalPrefs.getFloat(KEY_TWO_PANE_LEFT_RATIO, DEFAULT_TWO_PANE_LEFT_RATIO),
        ),
        emojiPanelHeightDp = sanitizeEmojiPanelHeightDp(
            globalPrefs.getFloat(KEY_EMOJI_PANEL_HEIGHT_DP, DEFAULT_EMOJI_PANEL_HEIGHT_DP),
        ),
        emojiPanelPinned = globalPrefs.getBoolean(KEY_EMOJI_PANEL_PINNED, false),
        bridgeStickerSync = accountPrefs.getBoolean(KEY_BRIDGE_STICKER_SYNC, false),
        showMessageSeconds = globalPrefs.getBoolean(KEY_SHOW_MESSAGE_SECONDS, true),
        composerPlaceholder = sanitizeComposerPlaceholder(globalPrefs.getString(KEY_COMPOSER_PLACEHOLDER, "") ?: ""),
        panguEnabled = globalPrefs.getBoolean(KEY_PANGU_ENABLED, false),
        blockedWords = decodeBlockedWords(accountPrefs.getString(KEY_BLOCKED_WORDS, null)),
        animatedEmojiEnabled = globalPrefs.getBoolean(KEY_ANIMATED_EMOJI_ENABLED, true),
        customMessageSummaryEnabled = accountPrefs.getBoolean(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, false),
        customMessageSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(
            accountPrefs.getString(KEY_CUSTOM_MESSAGE_SUMMARY, "") ?: "",
        ),
    )

    fun save(state: AppPreferencesState) {
        globalPrefs.edit()
            .putString(KEY_THEME_MODE, state.themeMode.id)
            .putString(KEY_COLOR_SOURCE, state.colorSource.id)
            .putInt(KEY_SEED_COLOR, state.seedColor)
            .putBoolean(KEY_LIQUID_GLASS, state.liquidGlassEnabled)
            .putBoolean(KEY_BACKGROUND_KEEP_ALIVE, state.backgroundKeepAlive)
            .putBoolean(KEY_NOTIFICATIONS_ENABLED, state.notificationsEnabled)
            .putBoolean(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, state.notifyWhenAppForegroundOtherRoom)
            .putBoolean(KEY_SHOW_FETCH_MESSAGE_TOAST, state.showFetchMessageToast)
            .putBoolean(KEY_AUTO_START_ON_BOOT, state.autoStartOnBoot)
            .putBoolean(KEY_HAS_PROMPTED_NOTIF_PERM, state.hasPromptedNotificationPermission)
            .putString(KEY_KEEP_MEDIA, state.keepMediaPeriod.id)
            .putString(KEY_MAX_CACHE_SIZE, state.maxCacheSize.id)
            .putBoolean(KEY_SHOW_SELF_AVATAR_IN_CHAT, state.showSelfAvatarInChat)
            .putFloat(KEY_CHAT_FONT_SIZE_SP, state.chatFontSizeSp.coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP))
            .putFloat(KEY_UI_SCALE, state.uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE))
            .putBoolean(KEY_ENTER_TO_SEND, state.enterToSend)
            .putFloat(KEY_VOICE_PLAYBACK_SPEED, normalizeVoiceSpeed(state.voicePlaybackSpeed))
            .putBoolean(KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT, state.loadOriginalImagesByDefault)
            .putFloat(KEY_TWO_PANE_LEFT_RATIO, sanitizeTwoPaneLeftRatio(state.twoPaneLeftRatio))
            .putFloat(KEY_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(state.emojiPanelHeightDp))
            .putBoolean(KEY_EMOJI_PANEL_PINNED, state.emojiPanelPinned)
            .putBoolean(KEY_SHOW_MESSAGE_SECONDS, state.showMessageSeconds)
            .putString(KEY_COMPOSER_PLACEHOLDER, sanitizeComposerPlaceholder(state.composerPlaceholder))
            .putBoolean(KEY_PANGU_ENABLED, state.panguEnabled)
            .putBoolean(KEY_ANIMATED_EMOJI_ENABLED, state.animatedEmojiEnabled)
            .putBoolean(KEY_DIM_CHAT_WALLPAPER_IN_DARK_MODE, state.dimChatWallpaperInDarkMode)
            .apply()

        accountPrefs.edit()
            .apply {
                if (state.notificationMode != null) putString(KEY_NOTIFICATION_MODE, state.notificationMode.id)
                else remove(KEY_NOTIFICATION_MODE)
            }
            .putInt(KEY_NOTIFY_PRIORITY, state.notifyPriority.coerceIn(1, 5))
            .putBoolean(KEY_DISABLE_AT_ALL, state.disableAtAll)
            .putBoolean(KEY_REMOVE_GROUP_EMOTES, state.removeGroupEmotes)
            .putBoolean(KEY_NOTIFY_SYSTEM_REQUESTS, state.notifySystemRequests)
            .putString(KEY_SERVER_URL, state.bridgeConfig.serverUrl)
            .putString(KEY_SERVER_URLS, BridgeEndpointPolicy.encodeUrls(state.bridgeConfig.extraServerUrls))
            .putString(KEY_PINNED_SERVER_URL, state.bridgeConfig.pinnedServerUrl)
            .putString(KEY_PRIVATE_KEY, state.bridgeConfig.privateKey)
            .putLong(KEY_LAST_CACHE_CLEANUP_MS, state.lastCacheCleanupMs)
            .putBoolean(KEY_ANTI_RECALL_ENABLED, state.antiRecallEnabled)
            .putString(KEY_GLOBAL_CHAT_WALLPAPER, state.globalChatWallpaper.toJson().toString())
            .putString(KEY_ROOM_CHAT_WALLPAPERS, ChatWallpaper.encodeRoomMap(state.roomChatWallpapers))
            .putString(KEY_PLAYED_VOICE_IDS, encodePlayedVoiceIds(state.playedVoiceIds))
            .putString(KEY_RECENT_REACTION_KEYS, encodeRecentReactionKeys(state.recentReactionKeys))
            .putBoolean(KEY_BRIDGE_STICKER_SYNC, state.bridgeStickerSync)
            .putString(KEY_BLOCKED_WORDS, encodeBlockedWords(state.blockedWords))
            .putBoolean(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, state.customMessageSummaryEnabled)
            .putString(
                KEY_CUSTOM_MESSAGE_SUMMARY,
                BridgeJsonMapper.sanitizeCustomMessageSummary(state.customMessageSummary),
            )
            .apply()
    }

    private fun normalizeVoiceSpeed(speed: Float): Float = when {
        speed >= 1.75f -> 2.0f
        speed >= 1.25f -> 1.5f
        else -> 1.0f
    }

    private fun decodePlayedVoiceIds(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val out = LinkedHashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "").trim()
                if (id.isNotEmpty()) out.add(id)
            }
            out
        }.getOrDefault(emptySet())
    }

    private fun encodePlayedVoiceIds(ids: Set<String>): String {
        val list = if (ids.size > 2000) ids.toList().takeLast(2000) else ids.toList()
        return JSONArray().apply { list.forEach { put(it) } }.toString()
    }

    private fun decodeRecentReactionKeys(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<String>(minOf(arr.length(), 48))
            val seen = HashSet<String>(minOf(arr.length(), 48))
            for (i in 0 until arr.length()) {
                val key = arr.optString(i, "").trim()
                if (key.isNotEmpty() && seen.add(key)) {
                    out.add(key)
                    if (out.size >= 48) break
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun encodeRecentReactionKeys(keys: List<String>): String {
        val arr = JSONArray()
        val seen = HashSet<String>(minOf(keys.size, 48))
        for (raw in keys) {
            val clean = raw.trim()
            if (clean.isNotEmpty() && seen.add(clean)) {
                arr.put(clean)
                if (seen.size >= 48) break
            }
        }
        return arr.toString()
    }

    private fun sanitizeComposerPlaceholder(raw: String): String =
        raw.replace("\r", "").replace("\n", "").take(MAX_COMPOSER_PLACEHOLDER_LENGTH)

    private fun decodeBlockedWords(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                list.add(arr.optString(i, ""))
            }
            MessageTextPostProcessor.normalizeBlockedWords(list)
        }.getOrDefault(emptyList())
    }

    private fun encodeBlockedWords(words: List<String>): String =
        JSONArray().apply {
            MessageTextPostProcessor.normalizeBlockedWords(words).forEach { put(it) }
        }.toString()

    fun saveLastCacheCleanupMs(ts: Long) {
        accountPrefs.edit().putLong(KEY_LAST_CACHE_CLEANUP_MS, ts).apply()
    }

    companion object {
        const val LEGACY_PREFS_NAME = "hikaria_prefs"

        fun forActiveAccount(context: Context): AppPreferences =
            AppPreferences(context, AndroidAccountRegistryStore(context).load().activeId)

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_COLOR_SOURCE = "color_source"
        private const val KEY_SEED_COLOR = "seed_color"
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_NOTIFICATION_MODE = "notification_mode"
        private const val KEY_NOTIFY_PRIORITY = "notify_priority"
        private const val KEY_DISABLE_AT_ALL = "disable_at_all"
        private const val KEY_REMOVE_GROUP_EMOTES = "remove_group_emotes"
        private const val KEY_BACKGROUND_KEEP_ALIVE = "background_keep_alive"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_NOTIFY_FOREGROUND_OTHER_ROOM = "notify_foreground_other_room"
        private const val KEY_NOTIFY_SYSTEM_REQUESTS = "notify_system_requests"
        private const val KEY_SHOW_FETCH_MESSAGE_TOAST = "show_fetch_message_toast"
        private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
        private const val KEY_HAS_PROMPTED_NOTIF_PERM = "has_prompted_notif_perm"
        private const val KEY_SERVER_URL = "bridge_server_url"
        private const val KEY_SERVER_URLS = "bridge_server_urls"
        private const val KEY_PINNED_SERVER_URL = "bridge_pinned_server_url"
        private const val KEY_PRIVATE_KEY = "bridge_private_key"
        private const val KEY_KEEP_MEDIA = "cache_keep_media"
        private const val KEY_MAX_CACHE_SIZE = "cache_max_size"
        private const val KEY_LAST_CACHE_CLEANUP_MS = "cache_last_cleanup_ms"
        private const val KEY_SHOW_SELF_AVATAR_IN_CHAT = "show_self_avatar_in_chat"
        private const val KEY_ANTI_RECALL_ENABLED = "anti_recall_enabled"
        private const val KEY_CHAT_FONT_SIZE_SP = "chat_font_size_sp"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_ENTER_TO_SEND = "enter_to_send"
        private const val KEY_GLOBAL_CHAT_WALLPAPER = "global_chat_wallpaper"
        private const val KEY_ROOM_CHAT_WALLPAPERS = "room_chat_wallpapers"
        private const val KEY_DIM_CHAT_WALLPAPER_IN_DARK_MODE = "dim_chat_wallpaper_in_dark_mode"
        private const val KEY_VOICE_PLAYBACK_SPEED = "voice_playback_speed"
        private const val KEY_PLAYED_VOICE_IDS = "played_voice_ids"
        private const val KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT = "load_original_images_by_default"
        private const val KEY_RECENT_REACTION_KEYS = "recent_reaction_keys"
        private const val KEY_TWO_PANE_LEFT_RATIO = "two_pane_left_ratio"
        private const val KEY_EMOJI_PANEL_HEIGHT_DP = "emoji_panel_height_dp"
        private const val KEY_EMOJI_PANEL_PINNED = "emoji_panel_pinned"
        private const val KEY_BRIDGE_STICKER_SYNC = "bridge_sticker_sync"
        private const val KEY_SHOW_MESSAGE_SECONDS = "show_message_seconds"
        private const val KEY_COMPOSER_PLACEHOLDER = "composer_placeholder"
        private const val KEY_PANGU_ENABLED = "pangu_enabled"
        private const val KEY_BLOCKED_WORDS = "blocked_words"
        private const val KEY_ANIMATED_EMOJI_ENABLED = "animated_emoji_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED = "custom_message_summary_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY = "custom_message_summary"
    }
}
