// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConfigCodec
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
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
    val dropletAnimationEnabled: Boolean = true,
    val notificationMode: NotificationMode? = null,
    val notifyPriority: Int = 3,
    val disableAtAll: Boolean = false,
    val includeMutedInUnread: Boolean = false,
    val removeGroupEmotes: Boolean = false,
    val backgroundKeepAlive: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyWhenAppForegroundOtherRoom: Boolean = true,
    val notifySystemRequests: Boolean = true,
    val showFetchMessageToast: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val hasPromptedNotificationPermission: Boolean = false,
    val hasPromptedLocalNetworkPermission: Boolean = false,
    val bridgeConfig: BridgeConfig = BridgeConfig(),
    val keepMediaPeriod: KeepMediaPeriod = KeepMediaPeriod.ONE_MONTH,
    val maxCacheSize: CacheSizeLimit = CacheSizeLimit.GB_1,
    val lastCacheCleanupMs: Long = 0L,
    val showSelfAvatarInChat: Boolean = false,
    val antiRecallEnabled: Boolean = false,
    val chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    val chatMediaPreviewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    val appFont: AppFontSelection = AppFontSelection.DEFAULT,
    val uiScale: Float = DEFAULT_UI_SCALE,
    val enterToSend: Boolean = false,
    val markdownEnabled: Boolean = true,
    val composerMarkdownEnabled: Boolean = true,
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
    val bridgeDraftSync: Boolean = true,
    val showMessageSeconds: Boolean = true,
    val composerPlaceholder: String = "",
    val panguEnabled: Boolean = false,
    val blockedWords: List<String> = emptyList(),
    val animatedEmojiEnabled: Boolean = true,
    val customMessageSummaryEnabled: Boolean = false,
    val customMessageSummary: String = "",
    val useHikariaMainTitle: Boolean = false,
    val quoteEnabled: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val aiConfig: AiConfig = AiConfig(),
) {
    val effectiveComposerPlaceholder: String =
        composerPlaceholder.trim().ifEmpty { DEFAULT_COMPOSER_PLACEHOLDER }

    val effectiveCustomMessageSummary: String? =
        if (customMessageSummaryEnabled) {
            customMessageSummary.trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

    val chatTextDisplayOptions: ChatTextDisplayOptions =
        ChatTextDisplayOptions(
            panguEnabled = panguEnabled,
            blockedWords = blockedWords,
        )

    fun effectiveWallpaperFor(roomId: Long): ChatWallpaper =
        roomChatWallpapers[roomId] ?: globalChatWallpaper
}

class AppPreferences internal constructor(
    private val globalPrefs: SharedPreferences,
    private val accountPrefs: SharedPreferences = globalPrefs,
    val accountId: String = LEGACY_ACCOUNT_ID,
) {
    init {
        require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
    }

    constructor(
        context: Context,
        accountId: String = LEGACY_ACCOUNT_ID,
    ) : this(
        globalPrefs = context.applicationContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE),
        accountPrefs = resolveAccountPrefs(context.applicationContext, accountId),
        accountId = accountId,
    )

    private val saveLock = Any()
    @Volatile
    private var lastSavedState: AppPreferencesState? = null

    fun load(): AppPreferencesState = AppPreferencesState(
        themeMode = ThemeMode.fromId(globalPrefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.id)),
        colorSource = ColorSource.fromId(globalPrefs.getString(KEY_COLOR_SOURCE, ColorSource.SYSTEM.id)),
        seedColor = globalPrefs.getInt(KEY_SEED_COLOR, PaletteSeeds.DEFAULT),
        liquidGlassEnabled = globalPrefs.getBoolean(KEY_LIQUID_GLASS, true),
        dropletAnimationEnabled = globalPrefs.getBoolean(KEY_DROPLET_ANIMATION, true),
        notificationMode = NotificationMode.fromId(accountPrefs.getString(KEY_NOTIFICATION_MODE, null)),
        notifyPriority = accountPrefs.getInt(KEY_NOTIFY_PRIORITY, 3).coerceIn(1, 5),
        disableAtAll = accountPrefs.getBoolean(KEY_DISABLE_AT_ALL, false),
        includeMutedInUnread = accountPrefs.getBoolean(KEY_INCLUDE_MUTED_IN_UNREAD, false),
        removeGroupEmotes = accountPrefs.getBoolean(KEY_REMOVE_GROUP_EMOTES, false),
        backgroundKeepAlive = globalPrefs.getBoolean(KEY_BACKGROUND_KEEP_ALIVE, true),
        notificationsEnabled = globalPrefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
        notifyWhenAppForegroundOtherRoom = globalPrefs.getBoolean(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, true),
        notifySystemRequests = accountPrefs.getBoolean(KEY_NOTIFY_SYSTEM_REQUESTS, true),
        showFetchMessageToast = globalPrefs.getBoolean(KEY_SHOW_FETCH_MESSAGE_TOAST, false),
        autoStartOnBoot = globalPrefs.getBoolean(KEY_AUTO_START_ON_BOOT, true),
        hasPromptedNotificationPermission = globalPrefs.getBoolean(KEY_HAS_PROMPTED_NOTIF_PERM, false),
        hasPromptedLocalNetworkPermission = globalPrefs.getBoolean(KEY_HAS_PROMPTED_LOCAL_NETWORK_PERM, false),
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
        chatMediaPreviewScale = sanitizeChatMediaPreviewScale(
            globalPrefs.getFloat(KEY_CHAT_MEDIA_PREVIEW_SCALE, DEFAULT_CHAT_MEDIA_PREVIEW_SCALE),
        ),
        appFont = AppFontSelection.decode(globalPrefs.getString(KEY_APP_FONT, null)),
        uiScale = globalPrefs.getFloat(KEY_UI_SCALE, DEFAULT_UI_SCALE)
            .coerceIn(MIN_UI_SCALE, MAX_UI_SCALE),
        enterToSend = globalPrefs.getBoolean(KEY_ENTER_TO_SEND, false),
        markdownEnabled = globalPrefs.getBoolean(KEY_MARKDOWN_ENABLED, true),
        composerMarkdownEnabled = globalPrefs.getBoolean(KEY_COMPOSER_MARKDOWN_ENABLED, true),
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
        bridgeDraftSync = accountPrefs.getBoolean(KEY_BRIDGE_DRAFT_SYNC, true),
        showMessageSeconds = globalPrefs.getBoolean(KEY_SHOW_MESSAGE_SECONDS, true),
        composerPlaceholder = sanitizeComposerPlaceholder(globalPrefs.getString(KEY_COMPOSER_PLACEHOLDER, "") ?: ""),
        panguEnabled = globalPrefs.getBoolean(KEY_PANGU_ENABLED, false),
        blockedWords = decodeBlockedWords(accountPrefs.getString(KEY_BLOCKED_WORDS, null)),
        animatedEmojiEnabled = globalPrefs.getBoolean(KEY_ANIMATED_EMOJI_ENABLED, true),
        customMessageSummaryEnabled = accountPrefs.getBoolean(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, false),
        customMessageSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(
            accountPrefs.getString(KEY_CUSTOM_MESSAGE_SUMMARY, "") ?: "",
        ),
        useHikariaMainTitle = globalPrefs.getBoolean(KEY_USE_HIKARIA_MAIN_TITLE, false),
        quoteEnabled = globalPrefs.getBoolean(KEY_QUOTE_ENABLED, false),
        autoCheckUpdates = globalPrefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
        aiConfig = AiConfigCodec.decodeString(globalPrefs.getString(KEY_AI_CONFIG, null)),
    ).also { loaded ->
        synchronized(saveLock) {
            lastSavedState = loaded
        }
    }

    fun save(state: AppPreferencesState) = synchronized(saveLock) {
        val prev = lastSavedState
        if (prev == state) return@synchronized

        val normFont = state.chatFontSizeSp.coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP)
        val normMediaPreviewScale = sanitizeChatMediaPreviewScale(state.chatMediaPreviewScale)
        val normScale = state.uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
        val normVoiceSpeed = normalizeVoiceSpeed(state.voicePlaybackSpeed)
        val normTwoPane = sanitizeTwoPaneLeftRatio(state.twoPaneLeftRatio)
        val normEmojiHeight = sanitizeEmojiPanelHeightDp(state.emojiPanelHeightDp)
        val normPlaceholder = sanitizeComposerPlaceholder(state.composerPlaceholder)

        var globalEditor: SharedPreferences.Editor? = null
        fun gEdit(): SharedPreferences.Editor = globalEditor ?: globalPrefs.edit().also { globalEditor = it }

        if (prev == null || prev.themeMode != state.themeMode) gEdit().putString(KEY_THEME_MODE, state.themeMode.id)
        if (prev == null || prev.colorSource != state.colorSource) gEdit().putString(KEY_COLOR_SOURCE, state.colorSource.id)
        if (prev == null || prev.seedColor != state.seedColor) gEdit().putInt(KEY_SEED_COLOR, state.seedColor)
        if (prev == null || prev.liquidGlassEnabled != state.liquidGlassEnabled) gEdit().putBoolean(KEY_LIQUID_GLASS, state.liquidGlassEnabled)
        if (prev == null || prev.dropletAnimationEnabled != state.dropletAnimationEnabled) gEdit().putBoolean(KEY_DROPLET_ANIMATION, state.dropletAnimationEnabled)
        if (prev == null || prev.backgroundKeepAlive != state.backgroundKeepAlive) gEdit().putBoolean(KEY_BACKGROUND_KEEP_ALIVE, state.backgroundKeepAlive)
        if (prev == null || prev.notificationsEnabled != state.notificationsEnabled) gEdit().putBoolean(KEY_NOTIFICATIONS_ENABLED, state.notificationsEnabled)
        if (prev == null || prev.notifyWhenAppForegroundOtherRoom != state.notifyWhenAppForegroundOtherRoom) gEdit().putBoolean(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, state.notifyWhenAppForegroundOtherRoom)
        if (prev == null || prev.showFetchMessageToast != state.showFetchMessageToast) gEdit().putBoolean(KEY_SHOW_FETCH_MESSAGE_TOAST, state.showFetchMessageToast)
        if (prev == null || prev.autoStartOnBoot != state.autoStartOnBoot) gEdit().putBoolean(KEY_AUTO_START_ON_BOOT, state.autoStartOnBoot)
        if (prev == null || prev.hasPromptedNotificationPermission != state.hasPromptedNotificationPermission) gEdit().putBoolean(KEY_HAS_PROMPTED_NOTIF_PERM, state.hasPromptedNotificationPermission)
        if (prev == null || prev.hasPromptedLocalNetworkPermission != state.hasPromptedLocalNetworkPermission) gEdit().putBoolean(KEY_HAS_PROMPTED_LOCAL_NETWORK_PERM, state.hasPromptedLocalNetworkPermission)
        if (prev == null || prev.keepMediaPeriod != state.keepMediaPeriod) gEdit().putString(KEY_KEEP_MEDIA, state.keepMediaPeriod.id)
        if (prev == null || prev.maxCacheSize != state.maxCacheSize) gEdit().putString(KEY_MAX_CACHE_SIZE, state.maxCacheSize.id)
        if (prev == null || prev.showSelfAvatarInChat != state.showSelfAvatarInChat) gEdit().putBoolean(KEY_SHOW_SELF_AVATAR_IN_CHAT, state.showSelfAvatarInChat)
        if (prev == null || prev.chatFontSizeSp != normFont) gEdit().putFloat(KEY_CHAT_FONT_SIZE_SP, normFont)
        if (prev == null || prev.chatMediaPreviewScale != normMediaPreviewScale) gEdit().putFloat(KEY_CHAT_MEDIA_PREVIEW_SCALE, normMediaPreviewScale)
        if (prev == null || prev.appFont != state.appFont) gEdit().putString(KEY_APP_FONT, state.appFont.toJson().toString())
        if (prev == null || prev.uiScale != normScale) gEdit().putFloat(KEY_UI_SCALE, normScale)
        if (prev == null || prev.enterToSend != state.enterToSend) gEdit().putBoolean(KEY_ENTER_TO_SEND, state.enterToSend)
        if (prev == null || prev.markdownEnabled != state.markdownEnabled) gEdit().putBoolean(KEY_MARKDOWN_ENABLED, state.markdownEnabled)
        if (prev == null || prev.composerMarkdownEnabled != state.composerMarkdownEnabled) {
            gEdit().putBoolean(KEY_COMPOSER_MARKDOWN_ENABLED, state.composerMarkdownEnabled)
        }
        if (prev == null || prev.voicePlaybackSpeed != normVoiceSpeed) gEdit().putFloat(KEY_VOICE_PLAYBACK_SPEED, normVoiceSpeed)
        if (prev == null || prev.loadOriginalImagesByDefault != state.loadOriginalImagesByDefault) gEdit().putBoolean(KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT, state.loadOriginalImagesByDefault)
        if (prev == null || prev.twoPaneLeftRatio != normTwoPane) gEdit().putFloat(KEY_TWO_PANE_LEFT_RATIO, normTwoPane)
        if (prev == null || prev.emojiPanelHeightDp != normEmojiHeight) gEdit().putFloat(KEY_EMOJI_PANEL_HEIGHT_DP, normEmojiHeight)
        if (prev == null || prev.emojiPanelPinned != state.emojiPanelPinned) gEdit().putBoolean(KEY_EMOJI_PANEL_PINNED, state.emojiPanelPinned)
        if (prev == null || prev.showMessageSeconds != state.showMessageSeconds) gEdit().putBoolean(KEY_SHOW_MESSAGE_SECONDS, state.showMessageSeconds)
        if (prev == null || prev.composerPlaceholder != normPlaceholder) gEdit().putString(KEY_COMPOSER_PLACEHOLDER, normPlaceholder)
        if (prev == null || prev.panguEnabled != state.panguEnabled) gEdit().putBoolean(KEY_PANGU_ENABLED, state.panguEnabled)
        if (prev == null || prev.animatedEmojiEnabled != state.animatedEmojiEnabled) gEdit().putBoolean(KEY_ANIMATED_EMOJI_ENABLED, state.animatedEmojiEnabled)
        if (prev == null || prev.dimChatWallpaperInDarkMode != state.dimChatWallpaperInDarkMode) gEdit().putBoolean(KEY_DIM_CHAT_WALLPAPER_IN_DARK_MODE, state.dimChatWallpaperInDarkMode)
        if (prev == null || prev.useHikariaMainTitle != state.useHikariaMainTitle) gEdit().putBoolean(KEY_USE_HIKARIA_MAIN_TITLE, state.useHikariaMainTitle)
        if (prev == null || prev.quoteEnabled != state.quoteEnabled) gEdit().putBoolean(KEY_QUOTE_ENABLED, state.quoteEnabled)
        if (prev == null || prev.autoCheckUpdates != state.autoCheckUpdates) gEdit().putBoolean(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
        if (prev == null || prev.aiConfig != state.aiConfig) gEdit().putString(KEY_AI_CONFIG, AiConfigCodec.encodeString(state.aiConfig))

        val samePrefsFile = accountPrefs === globalPrefs
        var accountEditor: SharedPreferences.Editor? = if (samePrefsFile) globalEditor else null
        fun aEdit(): SharedPreferences.Editor = accountEditor ?: (if (samePrefsFile) gEdit() else accountPrefs.edit()).also { accountEditor = it }

        if (prev == null || prev.notificationMode != state.notificationMode) {
            if (state.notificationMode != null) aEdit().putString(KEY_NOTIFICATION_MODE, state.notificationMode.id)
            else aEdit().remove(KEY_NOTIFICATION_MODE)
        }
        val normPriority = state.notifyPriority.coerceIn(1, 5)
        if (prev == null || prev.notifyPriority != normPriority) aEdit().putInt(KEY_NOTIFY_PRIORITY, normPriority)
        if (prev == null || prev.disableAtAll != state.disableAtAll) aEdit().putBoolean(KEY_DISABLE_AT_ALL, state.disableAtAll)
        if (prev == null || prev.includeMutedInUnread != state.includeMutedInUnread) aEdit().putBoolean(KEY_INCLUDE_MUTED_IN_UNREAD, state.includeMutedInUnread)
        if (prev == null || prev.removeGroupEmotes != state.removeGroupEmotes) aEdit().putBoolean(KEY_REMOVE_GROUP_EMOTES, state.removeGroupEmotes)
        if (prev == null || prev.notifySystemRequests != state.notifySystemRequests) aEdit().putBoolean(KEY_NOTIFY_SYSTEM_REQUESTS, state.notifySystemRequests)
        if (prev == null || prev.bridgeConfig.serverUrl != state.bridgeConfig.serverUrl) aEdit().putString(KEY_SERVER_URL, state.bridgeConfig.serverUrl)
        if (prev == null || prev.bridgeConfig.extraServerUrls != state.bridgeConfig.extraServerUrls) {
            aEdit().putString(KEY_SERVER_URLS, BridgeEndpointPolicy.encodeUrls(state.bridgeConfig.extraServerUrls))
        }
        if (prev == null || prev.bridgeConfig.pinnedServerUrl != state.bridgeConfig.pinnedServerUrl) {
            aEdit().putString(KEY_PINNED_SERVER_URL, state.bridgeConfig.pinnedServerUrl)
        }
        if (prev == null || prev.bridgeConfig.privateKey != state.bridgeConfig.privateKey) {
            aEdit().putString(KEY_PRIVATE_KEY, state.bridgeConfig.privateKey)
        }
        if (prev == null || prev.lastCacheCleanupMs != state.lastCacheCleanupMs) {
            aEdit().putLong(KEY_LAST_CACHE_CLEANUP_MS, state.lastCacheCleanupMs)
        }
        if (prev == null || prev.antiRecallEnabled != state.antiRecallEnabled) {
            aEdit().putBoolean(KEY_ANTI_RECALL_ENABLED, state.antiRecallEnabled)
        }
        if (prev == null || prev.globalChatWallpaper != state.globalChatWallpaper) {
            aEdit().putString(KEY_GLOBAL_CHAT_WALLPAPER, state.globalChatWallpaper.toJson().toString())
        }
        if (prev == null || prev.roomChatWallpapers != state.roomChatWallpapers) {
            aEdit().putString(KEY_ROOM_CHAT_WALLPAPERS, ChatWallpaper.encodeRoomMap(state.roomChatWallpapers))
        }
        if (prev == null || prev.playedVoiceIds != state.playedVoiceIds) {
            aEdit().putString(KEY_PLAYED_VOICE_IDS, encodePlayedVoiceIds(state.playedVoiceIds))
        }
        if (prev == null || prev.recentReactionKeys != state.recentReactionKeys) {
            aEdit().putString(KEY_RECENT_REACTION_KEYS, encodeRecentReactionKeys(state.recentReactionKeys))
        }
        if (prev == null || prev.bridgeStickerSync != state.bridgeStickerSync) {
            aEdit().putBoolean(KEY_BRIDGE_STICKER_SYNC, state.bridgeStickerSync)
        }
        if (prev == null || prev.bridgeDraftSync != state.bridgeDraftSync) {
            aEdit().putBoolean(KEY_BRIDGE_DRAFT_SYNC, state.bridgeDraftSync)
        }
        if (prev == null || prev.blockedWords != state.blockedWords) {
            aEdit().putString(KEY_BLOCKED_WORDS, encodeBlockedWords(state.blockedWords))
        }
        if (prev == null || prev.customMessageSummaryEnabled != state.customMessageSummaryEnabled) {
            aEdit().putBoolean(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, state.customMessageSummaryEnabled)
        }
        val normSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(state.customMessageSummary)
        if (prev == null || prev.customMessageSummary != normSummary) {
            aEdit().putString(KEY_CUSTOM_MESSAGE_SUMMARY, normSummary)
        }

        if (samePrefsFile) {
            (accountEditor ?: globalEditor)?.apply()
        } else {
            globalEditor?.apply()
            accountEditor?.apply()
        }
        lastSavedState = state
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
        synchronized(saveLock) {
            lastSavedState = lastSavedState?.copy(lastCacheCleanupMs = ts)
            accountPrefs.edit().putLong(KEY_LAST_CACHE_CLEANUP_MS, ts).apply()
        }
    }

    companion object {
        const val LEGACY_PREFS_NAME = "hikaria_prefs"

        fun forActiveAccount(context: Context): AppPreferences =
            AppPreferences(context, AndroidAccountRegistryStore(context).load().activeId)

        private fun resolveAccountPrefs(appContext: Context, accountId: String): SharedPreferences {
            require(isValidAccountId(accountId)) { "Invalid account id: $accountId" }
            return if (accountId == LEGACY_ACCOUNT_ID) {
                appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            } else {
                appContext.getSharedPreferences("hikaria_prefs_$accountId", Context.MODE_PRIVATE)
            }
        }

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_COLOR_SOURCE = "color_source"
        private const val KEY_SEED_COLOR = "seed_color"
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_DROPLET_ANIMATION = "droplet_animation_enabled"
        private const val KEY_NOTIFICATION_MODE = "notification_mode"
        private const val KEY_NOTIFY_PRIORITY = "notify_priority"
        private const val KEY_DISABLE_AT_ALL = "disable_at_all"
        private const val KEY_INCLUDE_MUTED_IN_UNREAD = "include_muted_in_unread"
        private const val KEY_REMOVE_GROUP_EMOTES = "remove_group_emotes"
        private const val KEY_BACKGROUND_KEEP_ALIVE = "background_keep_alive"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_NOTIFY_FOREGROUND_OTHER_ROOM = "notify_foreground_other_room"
        private const val KEY_NOTIFY_SYSTEM_REQUESTS = "notify_system_requests"
        private const val KEY_SHOW_FETCH_MESSAGE_TOAST = "show_fetch_message_toast"
        private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
        private const val KEY_HAS_PROMPTED_NOTIF_PERM = "has_prompted_notif_perm"
        private const val KEY_HAS_PROMPTED_LOCAL_NETWORK_PERM = "has_prompted_local_network_perm"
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
        private const val KEY_CHAT_MEDIA_PREVIEW_SCALE = "chat_media_preview_scale"
        private const val KEY_APP_FONT = "app_font"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_ENTER_TO_SEND = "enter_to_send"
        private const val KEY_MARKDOWN_ENABLED = "markdown_enabled"
        private const val KEY_COMPOSER_MARKDOWN_ENABLED = "composer_markdown_enabled"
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
        private const val KEY_BRIDGE_DRAFT_SYNC = "bridge_draft_sync"
        private const val KEY_SHOW_MESSAGE_SECONDS = "show_message_seconds"
        private const val KEY_COMPOSER_PLACEHOLDER = "composer_placeholder"
        private const val KEY_PANGU_ENABLED = "pangu_enabled"
        private const val KEY_BLOCKED_WORDS = "blocked_words"
        private const val KEY_ANIMATED_EMOJI_ENABLED = "animated_emoji_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED = "custom_message_summary_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY = "custom_message_summary"
        private const val KEY_USE_HIKARIA_MAIN_TITLE = "use_hikaria_main_title"
        private const val KEY_QUOTE_ENABLED = "quote_enabled"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_AI_CONFIG = "ai_config"
    }
}
