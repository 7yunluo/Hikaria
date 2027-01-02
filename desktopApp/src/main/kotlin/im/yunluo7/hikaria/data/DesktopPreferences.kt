// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiConfigCodec
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.platform.WindowsRenderBackend
import im.yunluo7.hikaria.platform.WindowsSkikoRenderGuard
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.ChatTextDisplayOptions
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.media.DEFAULT_CHAT_MEDIA_PREVIEW_SCALE
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.LIULI_DEFAULT_SEED
import im.yunluo7.hikaria.ui.theme.LeftNavMode
import im.yunluo7.hikaria.ui.theme.LiuliColorRoles
import im.yunluo7.hikaria.ui.theme.LiuliGlassSettings
import im.yunluo7.hikaria.ui.theme.SenderNameColorMode
import im.yunluo7.hikaria.ui.theme.ThemeMode
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

const val DEFAULT_CHAT_FONT_SIZE_SP = 15f
const val MIN_CHAT_FONT_SIZE_SP = 12f
const val MAX_CHAT_FONT_SIZE_SP = 22f
const val DEFAULT_UI_SCALE = 1.0f
const val MIN_UI_SCALE = 0.85f
const val MAX_UI_SCALE = 2.00f
const val DEFAULT_WINDOW_WIDTH_DP = 1180f
const val DEFAULT_WINDOW_HEIGHT_DP = 780f
const val DEFAULT_ROOMS_PANE_WIDTH_DP = 296f
const val MIN_ROOMS_PANE_WIDTH_DP = 220f
const val MAX_ROOMS_PANE_WIDTH_DP = 440f
const val DEFAULT_RIGHT_PANEL_WIDTH_DP = 252f
const val MIN_RIGHT_PANEL_WIDTH_DP = 200f
const val MAX_RIGHT_PANEL_WIDTH_DP = 360f
const val DEFAULT_EMOJI_PANEL_HEIGHT_DP = 368f
const val MIN_EMOJI_PANEL_HEIGHT_DP = 260f
const val MAX_EMOJI_PANEL_HEIGHT_DP = 620f
const val MIN_EMOJI_PANEL_WIDTH_DP = 320f
const val MAX_EMOJI_PANEL_WIDTH_DP = 3840f
const val DEFAULT_FALLBACK_EMOJI_PANEL_WIDTH_DP = 420f
const val DEFAULT_COMPOSER_PLACEHOLDER = "输入消息…"
const val MAX_COMPOSER_PLACEHOLDER_LENGTH = 60

fun sanitizeEmojiPanelHeightDp(heightDp: Float): Float =
    if (heightDp.isFinite()) heightDp.coerceIn(MIN_EMOJI_PANEL_HEIGHT_DP, MAX_EMOJI_PANEL_HEIGHT_DP)
    else DEFAULT_EMOJI_PANEL_HEIGHT_DP

fun sanitizeEmojiPanelWidthDp(widthDp: Float?): Float? =
    if (widthDp == null || !widthDp.isFinite() || widthDp <= 0f) {
        null
    } else {
        widthDp.coerceIn(MIN_EMOJI_PANEL_WIDTH_DP, MAX_EMOJI_PANEL_WIDTH_DP)
    }

enum class VideoPlaybackMode(val id: String, val label: String) {
    INTERNAL("internal", "内置视频查看器"),
    EXTERNAL("external", "外部系统播放器"),
    ;

    companion object {
        fun fromId(id: String?): VideoPlaybackMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: INTERNAL
    }
}

@Immutable
data class AppPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorSource: ColorSource = ColorSource.SYSTEM,
    val seedColor: Int = LIULI_DEFAULT_SEED,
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
    val autoStartOnBoot: Boolean = false,
    val hasPromptedNotificationPermission: Boolean = true,
    val bridgeConfig: BridgeConfig = BridgeConfig(),
    val keepMediaPeriod: KeepMediaPeriod = KeepMediaPeriod.ONE_MONTH,
    val maxCacheSize: CacheSizeLimit = CacheSizeLimit.GB_1,
    val lastCacheCleanupMs: Long = 0L,
    val showSelfAvatarInChat: Boolean = false,
    val antiRecallEnabled: Boolean = false,
    val chatFontSizeSp: Float = DEFAULT_CHAT_FONT_SIZE_SP,
    val chatMediaPreviewScale: Float = DEFAULT_CHAT_MEDIA_PREVIEW_SCALE,
    val uiScale: Float = DEFAULT_UI_SCALE,
    val followSystemUiScale: Boolean = true,
    val enterToSend: Boolean = true,
    val windowWidthDp: Float = DEFAULT_WINDOW_WIDTH_DP,
    val windowHeightDp: Float = DEFAULT_WINDOW_HEIGHT_DP,
    val globalChatWallpaper: ChatWallpaper = ChatWallpaper(),
    val roomChatWallpapers: Map<Long, ChatWallpaper> = emptyMap(),
    val titleBarMode: WindowTitleBarMode = WindowTitleBarMode.defaultForPlatform(),
    val leftNavMode: LeftNavMode = LeftNavMode.AUTO_HIDE,
    val senderNameColorMode: SenderNameColorMode = SenderNameColorMode.ANDROID_SEVEN_COLOR,
    val colorRoles: LiuliColorRoles = LiuliColorRoles(),
    val glassSettings: LiuliGlassSettings = LiuliGlassSettings(),
    val roomsPaneWidthDp: Float = DEFAULT_ROOMS_PANE_WIDTH_DP,
    val rightSidePanelWidthDp: Float = DEFAULT_RIGHT_PANEL_WIDTH_DP,
    val rightSidePanelExpanded: Boolean = true,
    val emojiPanelHeightDp: Float = DEFAULT_EMOJI_PANEL_HEIGHT_DP,
    val emojiPanelWidthDp: Float? = null,
    val emojiPanelPinned: Boolean = false,
    val closeToTray: Boolean = true,
    val markdownEnabled: Boolean = true,
    val composerMarkdownEnabled: Boolean = true,
    val voicePlaybackSpeed: Float = 1.0f,
    val playedVoiceIds: Set<String> = emptySet(),
    val loadOriginalImagesByDefault: Boolean = true,
    val videoPlaybackMode: VideoPlaybackMode = VideoPlaybackMode.INTERNAL,
    val customFfmpegPath: String = "",
    val recentReactionKeys: List<String> = emptyList(),
    val bridgeStickerSync: Boolean = false,
    val bridgeDraftSync: Boolean = true,
    val showMessageSeconds: Boolean = true,
    val composerPlaceholder: String = "",
    val panguEnabled: Boolean = false,
    val blockedWords: List<String> = emptyList(),
    val animatedEmojiEnabled: Boolean = true,
    val customMessageSummaryEnabled: Boolean = false,
    val customMessageSummary: String = "",
    val windowsRenderBackend: WindowsRenderBackend = WindowsRenderBackend.AUTO,
    val quoteEnabled: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val aiConfig: AiConfig = AiConfig(),
) {
    val effectiveComposerPlaceholder: String
        get() = composerPlaceholder.trim().ifEmpty { DEFAULT_COMPOSER_PLACEHOLDER }

    val effectiveCustomMessageSummary: String?
        get() = if (customMessageSummaryEnabled) {
            customMessageSummary.trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

    val chatTextDisplayOptions: ChatTextDisplayOptions = ChatTextDisplayOptions(
        panguEnabled = panguEnabled,
        blockedWords = blockedWords,
    )

    fun effectiveWallpaperFor(roomId: Long): ChatWallpaper =
        roomChatWallpapers[roomId] ?: globalChatWallpaper
}

class DesktopPreferences(
    private val prefsFile: File,
    private val globalPrefsFile: File = prefsFile,
) {
    private data class WrittenFileSnapshot(
        val content: String,
        val lastModified: Long,
        val length: Long,
    )

    private val ioLock = Any()
    private val isSplitMode: Boolean get() = prefsFile.absolutePath != globalPrefsFile.absolutePath
    private var lastWrittenSingle: WrittenFileSnapshot? = null
    private var lastWrittenGlobal: WrittenFileSnapshot? = null
    private var lastWrittenAccount: WrittenFileSnapshot? = null

    fun load(): AppPreferencesState = synchronized(ioLock) {
        val obj = if (!isSplitMode) {
            readJsonObjectOrNull(prefsFile) ?: return AppPreferencesState()
        } else {
            val globalObj = readJsonObjectOrNull(globalPrefsFile) ?: JSONObject()
            val accountObj = readJsonObjectOrNull(prefsFile) ?: JSONObject()
            mergeGlobalAndAccountJson(globalObj, accountObj)
        }
        return decodeState(obj)
    }

    private fun decodeState(obj: JSONObject): AppPreferencesState {
        return runCatching {
            val serverUrl = obj.optString(KEY_SERVER_URL, BridgeConfig.DEFAULT_BRIDGE_URL)
                .takeIf { it.isNotBlank() } ?: BridgeConfig.DEFAULT_BRIDGE_URL
            val privateKey = obj.optString(KEY_PRIVATE_KEY, "")
            val globalWallpaper = obj.optJSONObject(KEY_GLOBAL_CHAT_WALLPAPER)
                ?.let { ChatWallpaper.fromJson(it) }
                ?: ChatWallpaper()
            val roomWallpapers = ChatWallpaper.decodeRoomMap(obj.optString(KEY_ROOM_CHAT_WALLPAPERS, ""))

            val loadedUiScale = obj.optDouble(KEY_UI_SCALE, DEFAULT_UI_SCALE.toDouble())
                .toFloat()
                .coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
            val followSystemUiScale = if (obj.has(KEY_FOLLOW_SYSTEM_UI_SCALE)) {
                obj.optBoolean(KEY_FOLLOW_SYSTEM_UI_SCALE, true)
            } else {
                kotlin.math.abs(loadedUiScale - DEFAULT_UI_SCALE) <= 0.001f
            }

            AppPreferencesState(
                themeMode = ThemeMode.fromId(obj.optString(KEY_THEME_MODE, ThemeMode.SYSTEM.id)),
                colorSource = ColorSource.fromId(obj.optString(KEY_COLOR_SOURCE, ColorSource.SYSTEM.id)),
                seedColor = obj.optInt(KEY_SEED_COLOR, LIULI_DEFAULT_SEED),
                liquidGlassEnabled = obj.optBoolean(KEY_LIQUID_GLASS, true),
                dropletAnimationEnabled = obj.optBoolean(KEY_DROPLET_ANIMATION, true),
                notificationMode = NotificationMode.fromId(obj.optString(KEY_NOTIFICATION_MODE, "")),
                notifyPriority = obj.optInt(KEY_NOTIFY_PRIORITY, 3).coerceIn(1, 5),
                disableAtAll = obj.optBoolean(KEY_DISABLE_AT_ALL, false),
                includeMutedInUnread = obj.optBoolean(KEY_INCLUDE_MUTED_IN_UNREAD, false),
                removeGroupEmotes = obj.optBoolean(KEY_REMOVE_GROUP_EMOTES, false),
                backgroundKeepAlive = obj.optBoolean(KEY_BACKGROUND_KEEP_ALIVE, true),
                notificationsEnabled = obj.optBoolean(KEY_NOTIFICATIONS_ENABLED, true),
                notifyWhenAppForegroundOtherRoom = obj.optBoolean(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, true),
                notifySystemRequests = obj.optBoolean(KEY_NOTIFY_SYSTEM_REQUESTS, true),
                showFetchMessageToast = obj.optBoolean(KEY_SHOW_FETCH_MESSAGE_TOAST, false),
                autoStartOnBoot = obj.optBoolean(KEY_AUTO_START_ON_BOOT, false),
                hasPromptedNotificationPermission = obj.optBoolean(KEY_HAS_PROMPTED_NOTIF_PERM, true),
                bridgeConfig = BridgeConfig(
                    serverUrl = serverUrl,
                    privateKey = privateKey,
                    extraServerUrls = BridgeEndpointPolicy.decodeUrls(
                        obj.opt(KEY_SERVER_URLS)?.toString(),
                    ),
                    pinnedServerUrl = obj.optString(KEY_PINNED_SERVER_URL, ""),
                ),
                keepMediaPeriod = KeepMediaPeriod.fromId(obj.optString(KEY_KEEP_MEDIA, KeepMediaPeriod.ONE_MONTH.id)),
                maxCacheSize = CacheSizeLimit.fromId(obj.optString(KEY_MAX_CACHE_SIZE, CacheSizeLimit.GB_1.id)),
                lastCacheCleanupMs = obj.optLong(KEY_LAST_CACHE_CLEANUP_MS, 0L),
                showSelfAvatarInChat = obj.optBoolean(KEY_SHOW_SELF_AVATAR_IN_CHAT, false),
                antiRecallEnabled = obj.optBoolean(KEY_ANTI_RECALL_ENABLED, false),
                chatFontSizeSp = obj.optDouble(KEY_CHAT_FONT_SIZE_SP, DEFAULT_CHAT_FONT_SIZE_SP.toDouble())
                    .toFloat()
                    .coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP),
                chatMediaPreviewScale = sanitizeChatMediaPreviewScale(
                    obj.optDouble(
                        KEY_CHAT_MEDIA_PREVIEW_SCALE,
                        DEFAULT_CHAT_MEDIA_PREVIEW_SCALE.toDouble(),
                    ).toFloat(),
                ),
                uiScale = loadedUiScale,
                followSystemUiScale = followSystemUiScale,
                enterToSend = obj.optBoolean(KEY_ENTER_TO_SEND, true),
                windowWidthDp = obj.optDouble(KEY_WINDOW_WIDTH_DP, DEFAULT_WINDOW_WIDTH_DP.toDouble())
                    .toFloat()
                    .coerceIn(720f, 3840f),
                windowHeightDp = obj.optDouble(KEY_WINDOW_HEIGHT_DP, DEFAULT_WINDOW_HEIGHT_DP.toDouble())
                    .toFloat()
                    .coerceIn(520f, 2160f),
                globalChatWallpaper = globalWallpaper,
                roomChatWallpapers = roomWallpapers,
                titleBarMode = WindowTitleBarMode.fromId(obj.optString(KEY_TITLE_BAR_MODE)),
                leftNavMode = LeftNavMode.fromId(obj.optString(KEY_LEFT_NAV_MODE)),
                senderNameColorMode = SenderNameColorMode.fromId(obj.optString(KEY_SENDER_NAME_COLOR_MODE)),
                colorRoles = LiuliColorRoles.fromJson(obj.optJSONObject(KEY_COLOR_ROLES)),
                glassSettings = LiuliGlassSettings.fromJson(obj.optJSONObject(KEY_GLASS_SETTINGS)),
                roomsPaneWidthDp = obj.optDouble(KEY_ROOMS_PANE_WIDTH_DP, DEFAULT_ROOMS_PANE_WIDTH_DP.toDouble())
                    .toFloat()
                    .coerceIn(MIN_ROOMS_PANE_WIDTH_DP, MAX_ROOMS_PANE_WIDTH_DP),
                rightSidePanelWidthDp = obj.optDouble(KEY_RIGHT_PANEL_WIDTH_DP, DEFAULT_RIGHT_PANEL_WIDTH_DP.toDouble())
                    .toFloat()
                    .coerceIn(MIN_RIGHT_PANEL_WIDTH_DP, MAX_RIGHT_PANEL_WIDTH_DP),
                rightSidePanelExpanded = obj.optBoolean(KEY_RIGHT_PANEL_EXPANDED, true),
                emojiPanelHeightDp = sanitizeEmojiPanelHeightDp(
                    obj.optDouble(KEY_EMOJI_PANEL_HEIGHT_DP, DEFAULT_EMOJI_PANEL_HEIGHT_DP.toDouble()).toFloat(),
                ),
                emojiPanelWidthDp = if (obj.has(KEY_EMOJI_PANEL_WIDTH_DP) && !obj.isNull(KEY_EMOJI_PANEL_WIDTH_DP)) {
                    sanitizeEmojiPanelWidthDp(obj.optDouble(KEY_EMOJI_PANEL_WIDTH_DP, Double.NaN).toFloat())
                } else {
                    null
                },
                emojiPanelPinned = obj.optBoolean(KEY_EMOJI_PANEL_PINNED, false),
                closeToTray = obj.optBoolean(KEY_CLOSE_TO_TRAY, true),
                markdownEnabled = obj.optBoolean(KEY_MARKDOWN_ENABLED, true),
                composerMarkdownEnabled = obj.optBoolean(KEY_COMPOSER_MARKDOWN_ENABLED, true),
                voicePlaybackSpeed = normalizeVoiceSpeed(obj.optDouble(KEY_VOICE_PLAYBACK_SPEED, 1.0).toFloat()),
                playedVoiceIds = decodePlayedVoiceIds(obj.optJSONArray(KEY_PLAYED_VOICE_IDS)),
                loadOriginalImagesByDefault = obj.optBoolean(KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT, true),
                videoPlaybackMode = VideoPlaybackMode.fromId(obj.optString(KEY_VIDEO_PLAYBACK_MODE, null)),
                customFfmpegPath = obj.optString(KEY_CUSTOM_FFMPEG_PATH, "").trim(),
                recentReactionKeys = decodeRecentReactionKeys(obj.optJSONArray(KEY_RECENT_REACTION_KEYS)),
                bridgeStickerSync = obj.optBoolean(KEY_BRIDGE_STICKER_SYNC, false),
                bridgeDraftSync = obj.optBoolean(KEY_BRIDGE_DRAFT_SYNC, true),
                showMessageSeconds = obj.optBoolean(KEY_SHOW_MESSAGE_SECONDS, true),
                composerPlaceholder = sanitizeComposerPlaceholder(obj.optString(KEY_COMPOSER_PLACEHOLDER, "")),
                panguEnabled = obj.optBoolean(KEY_PANGU_ENABLED, false),
                blockedWords = decodeBlockedWords(obj.optJSONArray(KEY_BLOCKED_WORDS)),
                animatedEmojiEnabled = obj.optBoolean(KEY_ANIMATED_EMOJI_ENABLED, true),
                customMessageSummaryEnabled = obj.optBoolean(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, false),
                customMessageSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(
                    obj.optString(KEY_CUSTOM_MESSAGE_SUMMARY, ""),
                ),
                windowsRenderBackend = WindowsRenderBackend.fromId(
                    obj.optString(KEY_WINDOWS_RENDER_BACKEND, WindowsRenderBackend.AUTO.id),
                ),
                quoteEnabled = obj.optBoolean(KEY_QUOTE_ENABLED, false),
                autoCheckUpdates = obj.optBoolean(KEY_AUTO_CHECK_UPDATES, true),
                aiConfig = AiConfigCodec.decode(obj.optJSONObject(KEY_AI_CONFIG)),
            )
        }.getOrElse { AppPreferencesState() }
    }

    fun save(state: AppPreferencesState) = synchronized(ioLock) {
        val json = encodeState(state)
        if (!isSplitMode) {
            val serialized = json.toString(2)
            if (isUnchangedOnDisk(prefsFile, lastWrittenSingle, serialized)) return@synchronized
            writeAtomically(prefsFile, serialized)
            lastWrittenSingle = snapshotWritten(prefsFile, serialized)
            return@synchronized
        }
        val globalOut = readJsonObjectOrNull(globalPrefsFile) ?: JSONObject()
        val accountOut = JSONObject()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            if (AccountScopedPreferenceKeys.isAccountScoped(key)) {
                accountOut.put(key, value)
            } else {
                globalOut.put(key, value)
            }
        }
        if (!json.has(KEY_NOTIFICATION_MODE)) {
            accountOut.remove(KEY_NOTIFICATION_MODE)
        }
        if (!json.has(KEY_EMOJI_PANEL_WIDTH_DP)) {
            globalOut.remove(KEY_EMOJI_PANEL_WIDTH_DP)
        }
        val globalSerialized = globalOut.toString(2)
        if (!isUnchangedOnDisk(globalPrefsFile, lastWrittenGlobal, globalSerialized)) {
            writeAtomically(globalPrefsFile, globalSerialized)
            lastWrittenGlobal = snapshotWritten(globalPrefsFile, globalSerialized)
        }
        val accountSerialized = accountOut.toString(2)
        if (!isUnchangedOnDisk(prefsFile, lastWrittenAccount, accountSerialized)) {
            writeAtomically(prefsFile, accountSerialized)
            lastWrittenAccount = snapshotWritten(prefsFile, accountSerialized)
        }
    }

    fun saveLastCacheCleanupMs(ts: Long) = synchronized(ioLock) {
        if (!isSplitMode) {
            val current = load()
            save(current.copy(lastCacheCleanupMs = ts))
            return@synchronized
        }
        val accountObj = readJsonObjectOrNull(prefsFile) ?: JSONObject()
        accountObj.put(KEY_LAST_CACHE_CLEANUP_MS, ts)
        val serialized = accountObj.toString(2)
        if (!isUnchangedOnDisk(prefsFile, lastWrittenAccount, serialized)) {
            writeAtomically(prefsFile, serialized)
            lastWrittenAccount = snapshotWritten(prefsFile, serialized)
        }
    }

    private fun isUnchangedOnDisk(
        file: File,
        last: WrittenFileSnapshot?,
        serialized: String,
    ): Boolean {
        if (last == null || last.content != serialized) return false
        return file.isFile && file.lastModified() == last.lastModified && file.length() == last.length
    }

    private fun snapshotWritten(file: File, serialized: String): WrittenFileSnapshot =
        WrittenFileSnapshot(
            content = serialized,
            lastModified = file.lastModified(),
            length = file.length(),
        )

    private fun readJsonObjectOrNull(file: File): JSONObject? {
        if (!file.exists() || !file.isFile) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    private fun mergeGlobalAndAccountJson(globalObj: JSONObject, accountObj: JSONObject): JSONObject {
        AccountScopedPreferenceKeys.KEYS.forEach { globalObj.remove(it) }
        val accountKeys = accountObj.keys()
        while (accountKeys.hasNext()) {
            val key = accountKeys.next()
            if (AccountScopedPreferenceKeys.isAccountScoped(key)) {
                globalObj.put(key, accountObj.opt(key))
            }
        }
        return globalObj
    }

    private fun encodeState(state: AppPreferencesState): JSONObject = JSONObject().apply {
        put(KEY_THEME_MODE, state.themeMode.id)
        put(KEY_COLOR_SOURCE, state.colorSource.id)
        put(KEY_SEED_COLOR, state.seedColor)
        put(KEY_LIQUID_GLASS, state.liquidGlassEnabled)
        put(KEY_DROPLET_ANIMATION, state.dropletAnimationEnabled)
        state.notificationMode?.let { put(KEY_NOTIFICATION_MODE, it.id) }
        put(KEY_NOTIFY_PRIORITY, state.notifyPriority.coerceIn(1, 5))
        put(KEY_DISABLE_AT_ALL, state.disableAtAll)
        put(KEY_INCLUDE_MUTED_IN_UNREAD, state.includeMutedInUnread)
        put(KEY_REMOVE_GROUP_EMOTES, state.removeGroupEmotes)
        put(KEY_BACKGROUND_KEEP_ALIVE, state.backgroundKeepAlive)
        put(KEY_NOTIFICATIONS_ENABLED, state.notificationsEnabled)
        put(KEY_NOTIFY_FOREGROUND_OTHER_ROOM, state.notifyWhenAppForegroundOtherRoom)
        put(KEY_NOTIFY_SYSTEM_REQUESTS, state.notifySystemRequests)
        put(KEY_SHOW_FETCH_MESSAGE_TOAST, state.showFetchMessageToast)
        put(KEY_AUTO_START_ON_BOOT, state.autoStartOnBoot)
        put(KEY_HAS_PROMPTED_NOTIF_PERM, state.hasPromptedNotificationPermission)
        put(KEY_SERVER_URL, state.bridgeConfig.serverUrl)
        put(KEY_SERVER_URLS, BridgeEndpointPolicy.encodeUrls(state.bridgeConfig.extraServerUrls))
        put(KEY_PINNED_SERVER_URL, state.bridgeConfig.pinnedServerUrl)
        put(KEY_PRIVATE_KEY, state.bridgeConfig.privateKey)
        put(KEY_KEEP_MEDIA, state.keepMediaPeriod.id)
        put(KEY_MAX_CACHE_SIZE, state.maxCacheSize.id)
        put(KEY_LAST_CACHE_CLEANUP_MS, state.lastCacheCleanupMs)
        put(KEY_SHOW_SELF_AVATAR_IN_CHAT, state.showSelfAvatarInChat)
        put(KEY_ANTI_RECALL_ENABLED, state.antiRecallEnabled)
        put(KEY_CHAT_FONT_SIZE_SP, state.chatFontSizeSp.coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP).toDouble())
        put(KEY_CHAT_MEDIA_PREVIEW_SCALE, sanitizeChatMediaPreviewScale(state.chatMediaPreviewScale).toDouble())
        put(KEY_UI_SCALE, state.uiScale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE).toDouble())
        put(KEY_FOLLOW_SYSTEM_UI_SCALE, state.followSystemUiScale)
        put(KEY_ENTER_TO_SEND, state.enterToSend)
        put(KEY_WINDOW_WIDTH_DP, state.windowWidthDp.toDouble())
        put(KEY_WINDOW_HEIGHT_DP, state.windowHeightDp.toDouble())
        put(KEY_GLOBAL_CHAT_WALLPAPER, state.globalChatWallpaper.toJson())
        put(KEY_ROOM_CHAT_WALLPAPERS, ChatWallpaper.encodeRoomMap(state.roomChatWallpapers))
        put(KEY_TITLE_BAR_MODE, state.titleBarMode.id)
        put(KEY_LEFT_NAV_MODE, state.leftNavMode.id)
        put(KEY_SENDER_NAME_COLOR_MODE, state.senderNameColorMode.id)
        put(KEY_COLOR_ROLES, state.colorRoles.toJson())
        put(KEY_GLASS_SETTINGS, state.glassSettings.normalized().toJson())
        put(KEY_ROOMS_PANE_WIDTH_DP, state.roomsPaneWidthDp.coerceIn(MIN_ROOMS_PANE_WIDTH_DP, MAX_ROOMS_PANE_WIDTH_DP).toDouble())
        put(KEY_RIGHT_PANEL_WIDTH_DP, state.rightSidePanelWidthDp.coerceIn(MIN_RIGHT_PANEL_WIDTH_DP, MAX_RIGHT_PANEL_WIDTH_DP).toDouble())
        put(KEY_RIGHT_PANEL_EXPANDED, state.rightSidePanelExpanded)
        put(KEY_EMOJI_PANEL_HEIGHT_DP, sanitizeEmojiPanelHeightDp(state.emojiPanelHeightDp).toDouble())
        sanitizeEmojiPanelWidthDp(state.emojiPanelWidthDp)?.let {
            put(KEY_EMOJI_PANEL_WIDTH_DP, it.toDouble())
        }
        put(KEY_EMOJI_PANEL_PINNED, state.emojiPanelPinned)
        put(KEY_CLOSE_TO_TRAY, state.closeToTray)
        put(KEY_MARKDOWN_ENABLED, state.markdownEnabled)
        put(KEY_COMPOSER_MARKDOWN_ENABLED, state.composerMarkdownEnabled)
        put(KEY_VOICE_PLAYBACK_SPEED, normalizeVoiceSpeed(state.voicePlaybackSpeed).toDouble())
        put(KEY_PLAYED_VOICE_IDS, encodePlayedVoiceIds(state.playedVoiceIds))
        put(KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT, state.loadOriginalImagesByDefault)
        put(KEY_VIDEO_PLAYBACK_MODE, state.videoPlaybackMode.id)
        put(KEY_CUSTOM_FFMPEG_PATH, state.customFfmpegPath.trim())
        put(KEY_RECENT_REACTION_KEYS, encodeRecentReactionKeys(state.recentReactionKeys))
        put(KEY_BRIDGE_STICKER_SYNC, state.bridgeStickerSync)
        put(KEY_BRIDGE_DRAFT_SYNC, state.bridgeDraftSync)
        put(KEY_SHOW_MESSAGE_SECONDS, state.showMessageSeconds)
        put(KEY_COMPOSER_PLACEHOLDER, sanitizeComposerPlaceholder(state.composerPlaceholder))
        put(KEY_PANGU_ENABLED, state.panguEnabled)
        put(KEY_BLOCKED_WORDS, encodeBlockedWords(state.blockedWords))
        put(KEY_ANIMATED_EMOJI_ENABLED, state.animatedEmojiEnabled)
        put(KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED, state.customMessageSummaryEnabled)
        put(KEY_CUSTOM_MESSAGE_SUMMARY, BridgeJsonMapper.sanitizeCustomMessageSummary(state.customMessageSummary))
        put(KEY_WINDOWS_RENDER_BACKEND, state.windowsRenderBackend.id)
        put(KEY_QUOTE_ENABLED, state.quoteEnabled)
        put(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
        put(KEY_AI_CONFIG, AiConfigCodec.encode(state.aiConfig))
    }

    private fun normalizeVoiceSpeed(speed: Float): Float = when {
        speed >= 1.75f -> 2.0f
        speed >= 1.25f -> 1.5f
        else -> 1.0f
    }

    private fun decodePlayedVoiceIds(arr: JSONArray?): Set<String> {
        if (arr == null || arr.length() == 0) return emptySet()
        val out = LinkedHashSet<String>(arr.length())
        for (i in 0 until arr.length()) {
            val id = arr.optString(i, "").trim()
            if (id.isNotEmpty()) out.add(id)
        }
        return out
    }

    private fun encodePlayedVoiceIds(ids: Set<String>): JSONArray {
        val list = if (ids.size > 2000) ids.toList().takeLast(2000) else ids.toList()
        return JSONArray().apply { list.forEach { put(it) } }
    }

    private fun decodeRecentReactionKeys(arr: JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<String>(minOf(arr.length(), 48))
        val seen = HashSet<String>(minOf(arr.length(), 48))
        for (i in 0 until arr.length()) {
            val key = arr.optString(i, "").trim()
            if (key.isNotEmpty() && seen.add(key)) {
                out.add(key)
                if (out.size >= 48) break
            }
        }
        return out
    }

    private fun encodeRecentReactionKeys(keys: List<String>): JSONArray =
        JSONArray().apply {
            val seen = HashSet<String>(minOf(keys.size, 48))
            for (raw in keys) {
                val clean = raw.trim()
                if (clean.isNotEmpty() && seen.add(clean)) {
                    put(clean)
                    if (seen.size >= 48) break
                }
            }
        }

    private fun sanitizeComposerPlaceholder(raw: String): String =
        raw.replace("\r", "").replace("\n", "").take(MAX_COMPOSER_PLACEHOLDER_LENGTH)

    private fun decodeBlockedWords(arr: JSONArray?): List<String> {
        if (arr == null || arr.length() == 0) return emptyList()
        val raw = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            raw.add(arr.optString(i, ""))
        }
        return MessageTextPostProcessor.normalizeBlockedWords(raw)
    }

    private fun encodeBlockedWords(words: List<String>): JSONArray =
        JSONArray().apply {
            MessageTextPostProcessor.normalizeBlockedWords(words).forEach { put(it) }
        }

    private fun writeAtomically(targetFile: File, content: String) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tmpFile).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            throw t
        }
    }

    companion object {
        fun stripAccountScopedKeys(file: File) {
            if (!file.exists() || !file.isFile) return
            val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
            var changed = false
            AccountScopedPreferenceKeys.KEYS.forEach { key ->
                if (obj.has(key)) {
                    obj.remove(key)
                    changed = true
                }
            }
            if (changed) {
                DesktopPreferences(file).writeAtomically(file, obj.toString(2))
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
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_FOLLOW_SYSTEM_UI_SCALE = "follow_system_ui_scale"
        private const val KEY_ENTER_TO_SEND = "enter_to_send"
        private const val KEY_WINDOW_WIDTH_DP = "window_width_dp"
        private const val KEY_WINDOW_HEIGHT_DP = "window_height_dp"
        private const val KEY_GLOBAL_CHAT_WALLPAPER = "global_chat_wallpaper"
        private const val KEY_ROOM_CHAT_WALLPAPERS = "room_chat_wallpapers"
        private const val KEY_TITLE_BAR_MODE = "title_bar_mode"
        private const val KEY_LEFT_NAV_MODE = "left_nav_mode"
        private const val KEY_SENDER_NAME_COLOR_MODE = "sender_name_color_mode"
        private const val KEY_COLOR_ROLES = "color_roles"
        private const val KEY_GLASS_SETTINGS = "glass_settings"
        private const val KEY_ROOMS_PANE_WIDTH_DP = "rooms_pane_width_dp"
        private const val KEY_RIGHT_PANEL_WIDTH_DP = "right_panel_width_dp"
        private const val KEY_RIGHT_PANEL_EXPANDED = "right_panel_expanded"
        private const val KEY_EMOJI_PANEL_HEIGHT_DP = "emoji_panel_height_dp"
        private const val KEY_EMOJI_PANEL_WIDTH_DP = "emoji_panel_width_dp"
        private const val KEY_EMOJI_PANEL_PINNED = "emoji_panel_pinned"
        private const val KEY_CLOSE_TO_TRAY = "close_to_tray"
        private const val KEY_MARKDOWN_ENABLED = "markdown_enabled"
        private const val KEY_COMPOSER_MARKDOWN_ENABLED = "composer_markdown_enabled"
        private const val KEY_VOICE_PLAYBACK_SPEED = "voice_playback_speed"
        private const val KEY_PLAYED_VOICE_IDS = "played_voice_ids"
        private const val KEY_LOAD_ORIGINAL_IMAGES_BY_DEFAULT = "load_original_images_by_default"
        private const val KEY_VIDEO_PLAYBACK_MODE = "video_playback_mode"
        private const val KEY_CUSTOM_FFMPEG_PATH = "custom_ffmpeg_path"
        private const val KEY_RECENT_REACTION_KEYS = "recent_reaction_keys"
        private const val KEY_BRIDGE_STICKER_SYNC = "bridge_sticker_sync"
        private const val KEY_BRIDGE_DRAFT_SYNC = "bridge_draft_sync"
        private const val KEY_SHOW_MESSAGE_SECONDS = "show_message_seconds"
        private const val KEY_COMPOSER_PLACEHOLDER = "composer_placeholder"
        private const val KEY_PANGU_ENABLED = "pangu_enabled"
        private const val KEY_BLOCKED_WORDS = "blocked_words"
        private const val KEY_ANIMATED_EMOJI_ENABLED = "animated_emoji_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY_ENABLED = "custom_message_summary_enabled"
        private const val KEY_CUSTOM_MESSAGE_SUMMARY = "custom_message_summary"
        private const val KEY_WINDOWS_RENDER_BACKEND = WindowsSkikoRenderGuard.PREF_KEY_WINDOWS_RENDER_BACKEND
        private const val KEY_QUOTE_ENABLED = "quote_enabled"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_AI_CONFIG = "ai_config"
    }
}
