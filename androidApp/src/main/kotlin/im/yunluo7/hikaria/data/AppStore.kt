// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import im.yunluo7.hikaria.ai.AiAssistantAgent
import im.yunluo7.hikaria.ai.AiAssistantDisplayStyle
import im.yunluo7.hikaria.ai.AiAssistantFileAttachment
import im.yunluo7.hikaria.ai.AiAssistantIds
import im.yunluo7.hikaria.ai.AiAssistantImagePreview
import im.yunluo7.hikaria.ai.AiAssistantMessage
import im.yunluo7.hikaria.ai.AiAssistantMessageRole
import im.yunluo7.hikaria.ai.AiAssistantProfile
import im.yunluo7.hikaria.ai.AiAssistantRuntimeNotification
import im.yunluo7.hikaria.ai.AiAssistantRuntimeStateSnapshot
import im.yunluo7.hikaria.ai.AiTerminalCommandRecord
import im.yunluo7.hikaria.ai.AiTerminalState
import im.yunluo7.hikaria.ai.AiWorkspaceEntry
import im.yunluo7.hikaria.ai.AiWorkspaceSummary
import im.yunluo7.hikaria.ai.AiWorkspaceUpdateEvent
import im.yunluo7.hikaria.ai.AiFollowUpMode
import im.yunluo7.hikaria.ai.AiPendingFollowUp
import im.yunluo7.hikaria.ai.AiServerSearchProgress
import im.yunluo7.hikaria.ai.AiAssistantSyncEvent
import im.yunluo7.hikaria.ai.AiAssistantSyncSnapshot
import im.yunluo7.hikaria.ai.AiAssistantToolHost
import im.yunluo7.hikaria.ai.AiBriefingEngine
import im.yunluo7.hikaria.ai.AiBriefingRoomInput
import im.yunluo7.hikaria.ai.AiBriefingSchedulePolicy
import im.yunluo7.hikaria.ai.AiBriefingScopeMode
import im.yunluo7.hikaria.ai.AiBriefingTask
import im.yunluo7.hikaria.ai.DEFAULT_AI_BRIEFING_PRESETS
import im.yunluo7.hikaria.service.AiBriefingWorker
import im.yunluo7.hikaria.ai.AiChatClient
import im.yunluo7.hikaria.ai.AiChatImageAttachment
import im.yunluo7.hikaria.ai.AiChatSearchEngine
import im.yunluo7.hikaria.ai.AiChatSearchPhase
import im.yunluo7.hikaria.ai.AiChatSearchState
import im.yunluo7.hikaria.ai.AiConfig
import im.yunluo7.hikaria.ai.AiForwardSummaryEntry
import im.yunluo7.hikaria.ai.AiForwardSummaryKey
import im.yunluo7.hikaria.ai.AiForwardSummaryRequest
import im.yunluo7.hikaria.ai.AiForwardSummaryState
import im.yunluo7.hikaria.ai.AiForwardSummaryTree
import im.yunluo7.hikaria.ai.AiMessageJumpRef
import im.yunluo7.hikaria.ai.AiMessageSummaryEngine
import im.yunluo7.hikaria.ai.AiModelSlot
import im.yunluo7.hikaria.ai.AiMultiSearchBatchResult
import im.yunluo7.hikaria.ai.AiSearchClusterCandidate
import im.yunluo7.hikaria.ai.AiSummaryChunk
import im.yunluo7.hikaria.ai.AiSummaryDetailLevel
import im.yunluo7.hikaria.ai.AiSummaryImageCandidate
import im.yunluo7.hikaria.ai.AiSummaryLoadedSource
import im.yunluo7.hikaria.ai.AiSummaryRange
import im.yunluo7.hikaria.ai.AiSummaryRoomState
import im.yunluo7.hikaria.ai.AiSummaryTaskPhase
import im.yunluo7.hikaria.ai.AiSummaryTimeCodec
import im.yunluo7.hikaria.ai.AiSummaryTimeWindow
import im.yunluo7.hikaria.ai.AiSummaryUnreadContext
import im.yunluo7.hikaria.ai.AiToolSearchOutput
import im.yunluo7.hikaria.ai.AiToolSummaryOutput
import im.yunluo7.hikaria.ai.AiToolTraceItem
import im.yunluo7.hikaria.ai.AiToolTraceStatus
import im.yunluo7.hikaria.R
import im.yunluo7.hikaria.model.AtMention
import im.yunluo7.hikaria.model.BridgeConfig
import im.yunluo7.hikaria.model.BridgeLoginForm
import im.yunluo7.hikaria.model.BridgeNotifyEvent
import im.yunluo7.hikaria.model.BridgeServerUpdateApplyResult
import im.yunluo7.hikaria.model.BridgeServerUpdateInfo
import im.yunluo7.hikaria.model.BridgeServerUpdateLog
import im.yunluo7.hikaria.model.BridgeServerUpdateUiState
import im.yunluo7.hikaria.model.BridgeSessionState
import im.yunluo7.hikaria.model.BridgeUpdateChannel
import im.yunluo7.hikaria.model.ChatGroup
import im.yunluo7.hikaria.model.ConnectionState
import im.yunluo7.hikaria.data.BridgeEndpointPolicy
import im.yunluo7.hikaria.data.ContactAlphabetIndex
import im.yunluo7.hikaria.data.GroupFileUploadStatus
import im.yunluo7.hikaria.data.GroupFileUploadTask
import im.yunluo7.hikaria.data.MAX_CONCURRENT_GROUP_FILE_UPLOADS
import im.yunluo7.hikaria.data.copyStreamToFileWithSha256
import im.yunluo7.hikaria.data.shouldEmitGroupFileUploadProgress
import im.yunluo7.hikaria.model.ContactItem
import im.yunluo7.hikaria.model.DeviceVerifyChallenge
import im.yunluo7.hikaria.model.FileUploadProgress
import im.yunluo7.hikaria.model.ForwardCardInfo
import im.yunluo7.hikaria.model.GfsEntry
import im.yunluo7.hikaria.model.GroupAlbumPage
import im.yunluo7.hikaria.model.GroupAlbumPhoto
import im.yunluo7.hikaria.model.GroupAlbumPhotoPage
import im.yunluo7.hikaria.model.GroupAnnouncement
import im.yunluo7.hikaria.model.GroupAnnouncementDraft
import im.yunluo7.hikaria.model.GroupAnnouncementPage
import im.yunluo7.hikaria.model.GroupEssenceMessage
import im.yunluo7.hikaria.model.GroupEssencePage
import im.yunluo7.hikaria.model.GroupHonorBoard
import im.yunluo7.hikaria.model.GroupHonorCategory
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.GroupProfile
import im.yunluo7.hikaria.model.HistorySyncProgress
import im.yunluo7.hikaria.model.IgnoredChat
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.MessageReaction
import im.yunluo7.hikaria.model.MessageReactionUsersResult
import im.yunluo7.hikaria.model.MessageSearchCursor
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.OnlineAccountInfo
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.ReplyPreview
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomHistoryFetchProgress
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.ScheduledMessageCodec
import im.yunluo7.hikaria.model.ScheduledMessageFormatter
import im.yunluo7.hikaria.model.ScheduledMessageItem
import im.yunluo7.hikaria.model.ScheduledMessagesUpdateEvent
import im.yunluo7.hikaria.model.SelfProfile
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.model.SliderCaptchaChallenge
import im.yunluo7.hikaria.model.SmsVerifyChallenge
import im.yunluo7.hikaria.model.StickerItem
import im.yunluo7.hikaria.model.SystemRequest
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceGroupCallStatus
import im.yunluo7.hikaria.model.VoiceIncomingCall
import im.yunluo7.hikaria.model.VoiceParticipantsEvent
import im.yunluo7.hikaria.model.VoiceSidecarStatus
import im.yunluo7.hikaria.model.VoiceSignalMessage
import im.yunluo7.hikaria.model.VoiceStateEvent
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.voice.AndroidVoiceCallEngine
import im.yunluo7.hikaria.protocol.AddFriendValidation
import im.yunluo7.hikaria.ui.components.filterEndpointsWithLocalNetworkPermission
import im.yunluo7.hikaria.ui.media.sanitizeChatMediaPreviewScale
import im.yunluo7.hikaria.protocol.BridgeCallbacks
import im.yunluo7.hikaria.protocol.BridgeClient
import im.yunluo7.hikaria.protocol.BridgeSendAck
import im.yunluo7.hikaria.protocol.BridgeSendAckStatus
import im.yunluo7.hikaria.protocol.BridgeSendStatus
import im.yunluo7.hikaria.protocol.BridgeSendStatusResult
import im.yunluo7.hikaria.protocol.ChatCalendarDaySummary
import im.yunluo7.hikaria.protocol.ChatCalendarLoadResult
import im.yunluo7.hikaria.protocol.ChatCalendarPolicy
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.BridgeJsonMapper
import im.yunluo7.hikaria.protocol.CloudHistoryFetchMode
import im.yunluo7.hikaria.protocol.CloudHistoryPolicy
import im.yunluo7.hikaria.protocol.DecodedMediaMeta
import im.yunluo7.hikaria.protocol.Ed25519Auth
import im.yunluo7.hikaria.protocol.GfsClient
import im.yunluo7.hikaria.protocol.GroupAlbumClient
import im.yunluo7.hikaria.protocol.GroupAnnouncementApiException
import im.yunluo7.hikaria.protocol.GroupAnnouncementClient
import im.yunluo7.hikaria.protocol.GroupEssenceClient
import im.yunluo7.hikaria.protocol.GroupEssenceIndex
import im.yunluo7.hikaria.protocol.GroupHonorClient
import im.yunluo7.hikaria.protocol.GroupInviteBatchResult
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.SocialActionPolicy
import im.yunluo7.hikaria.protocol.GroupMentionPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.GroupWebApiException
import im.yunluo7.hikaria.protocol.MediaContentHashCache
import im.yunluo7.hikaria.protocol.MediaVisualMetaCache
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageIdMatcher
import im.yunluo7.hikaria.protocol.MessageMarkdownParser
import im.yunluo7.hikaria.protocol.MessageRepeatPolicy
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.protocol.MessageVisualClassifier
import im.yunluo7.hikaria.protocol.RecallInfoFormatter
import im.yunluo7.hikaria.protocol.OutgoingMediaPolicy
import im.yunluo7.hikaria.protocol.QqImageUrlPolicy
import im.yunluo7.hikaria.protocol.QqReactionCatalog
import im.yunluo7.hikaria.protocol.ReactionChoice
import im.yunluo7.hikaria.protocol.RoomPreviewReconciler
import im.yunluo7.hikaria.protocol.VoiceAnalysisResult
import im.yunluo7.hikaria.protocol.VoiceMetadataCache
import im.yunluo7.hikaria.protocol.VoicePlaybackSpeed
import im.yunluo7.hikaria.service.BridgeForegroundService
import im.yunluo7.hikaria.service.BridgeKeepAliveWorker
import im.yunluo7.hikaria.service.BridgeNotificationManager
import im.yunluo7.hikaria.service.KeepAlivePolicy
import im.yunluo7.hikaria.service.KeepAliveStatus
import im.yunluo7.hikaria.ui.components.AvatarRefreshState
import im.yunluo7.hikaria.ui.media.OutgoingImageOptimizer
import im.yunluo7.hikaria.ui.media.OutgoingVideoOptimizer
import im.yunluo7.hikaria.ui.media.PreparedOutgoingVideo
import im.yunluo7.hikaria.ui.media.VideoPosterManager
import im.yunluo7.hikaria.ui.theme.ColorSource
import im.yunluo7.hikaria.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.Proxy
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class AppTab(val label: String, val title: String) {
    ROOMS("消息", "消息"),
    CONTACTS("联系人", "联系人"),
    SETTINGS("设置", "Hikaria 设置"),
}

@Stable
@OptIn(ExperimentalCoroutinesApi::class)
class AppStore(
    private val prefs: AppPreferences? = null,
    healthClient: BridgeHealthClient? = null,
    private val appContext: Context? = null,
    private val injectedCacheStore: LocalCacheStore? = null,
    private val injectedMediaCache: MediaCacheManager? = null,
    initialPrefsState: AppPreferencesState? = null,
    val accountId: String = LEGACY_ACCOUNT_ID,
    private val accountPaths: AndroidAccountPaths? = null,
    private val onAccountIdentityChanged: ((accountId: String, uin: Long, nick: String, serverUrl: String) -> Unit)? = null,
    private val mainDispatcher: ((() -> Unit) -> Unit)? = null,
    private val deferUiHydration: Boolean = false,
) {
    var prefsState by mutableStateOf(initialPrefsState ?: prefs?.load() ?: AppPreferencesState())
        private set

    var playedVoiceIds by mutableStateOf(prefsState.playedVoiceIds)
        private set

    var rawMarkdownMessageKeys by mutableStateOf<Set<String>>(emptySet())
        private set

    fun rawMarkdownMessageKey(roomId: Long, messageId: String): String = "$roomId:$messageId"

    fun isMessageShowingRawMarkdown(roomId: Long, messageId: String): Boolean =
        rawMarkdownMessageKey(roomId, messageId) in rawMarkdownMessageKeys

    fun toggleMessageRawMarkdown(roomId: Long, messageId: String) {
        val key = rawMarkdownMessageKey(roomId, messageId)
        rawMarkdownMessageKeys = if (key in rawMarkdownMessageKeys) {
            rawMarkdownMessageKeys - key
        } else {
            rawMarkdownMessageKeys + key
        }
    }

    var rooms by mutableStateOf<List<Room>>(emptyList())
        private set

    var chatGroups by mutableStateOf<List<ChatGroup>>(emptyList())
        private set

    var messagesByRoom by mutableStateOf<Map<Long, List<Message>>>(emptyMap())
        private set

    var contacts by mutableStateOf<List<ContactItem>>(emptyList())
        private set

    private class ContactLookupCache(
        val source: List<ContactItem>,
        val remarksByUserId: Map<Long, String>,
        val contactsById: Map<Long, ContactItem>,
    )

    @Volatile
    private var contactLookupCache = ContactLookupCache(emptyList(), emptyMap(), emptyMap())

    private fun resolveContactLookup(): ContactLookupCache {
        val current = contacts
        val cached = contactLookupCache
        if (cached.source === current) return cached
        val built = ContactLookupCache(
            source = current,
            remarksByUserId = UserSearchMatcher.buildRemarkByUserId(current),
            contactsById = UserSearchMatcher.buildContactById(current),
        )
        contactLookupCache = built
        return built
    }

    private class RoomLookupCache(
        val source: List<Room>,
        val indexById: HashMap<Long, Int>,
        val roomById: HashMap<Long, Room>,
    )

    @Volatile
    private var roomLookupCache = RoomLookupCache(emptyList(), HashMap(0), HashMap(0))

    private fun resolveRoomLookup(): RoomLookupCache {
        val current = rooms
        val cached = roomLookupCache
        if (cached.source === current) return cached
        val size = current.size
        val idxMap = HashMap<Long, Int>(size * 2 + 1)
        val byId = HashMap<Long, Room>(size * 2 + 1)
        for (i in 0 until size) {
            val room = current[i]
            idxMap.putIfAbsent(room.roomId, i)
            byId.putIfAbsent(room.roomId, room)
        }
        val built = RoomLookupCache(current, idxMap, byId)
        roomLookupCache = built
        return built
    }

    fun roomById(roomId: Long): Room? = resolveRoomLookup().roomById[roomId]

    private fun roomIndexOf(roomId: Long): Int = resolveRoomLookup().indexById[roomId] ?: -1

    private fun updateSingleRoom(
        roomId: Long,
        persist: Boolean = true,
        transform: (Room) -> Room,
    ): Boolean {
        val idx = roomIndexOf(roomId)
        if (idx < 0) return false
        val currentRooms = rooms
        val existing = currentRooms[idx]
        val updated = transform(existing)
        if (updated == existing) return false
        val nextRooms = ArrayList<Room>(currentRooms.size).apply {
            addAll(currentRooms)
            set(idx, updated)
        }
        rooms = nextRooms
        if (persist) {
            persistRooms(nextRooms)
        }
        return true
    }

    private class RoomMessagesIndex(
        val source: List<Message>,
        val indexById: HashMap<String, Int>,
        val privateDedupByKey: HashMap<String, MutableList<Int>>?,
    )

    private val roomMessagesIndexCache = ConcurrentHashMap<Long, RoomMessagesIndex>()

    private fun resolveRoomMessagesIndex(roomId: Long, list: List<Message>): RoomMessagesIndex {
        val cached = roomMessagesIndexCache[roomId]
        if (cached != null && cached.source === list) return cached
        val size = list.size
        val indexById = HashMap<String, Int>(size * 2 + 1)
        var privateDedup: HashMap<String, MutableList<Int>>? = null
        val checkPrivateSig = roomId > 0L
        for (i in 0 until size) {
            val id = list[i].id
            if (id.isNotEmpty()) {
                indexById.putIfAbsent(id, i)
                if (checkPrivateSig) {
                    val sig = MessageIdMatcher.privateDedupSignature(id)
                    if (sig != null) {
                        val map = privateDedup ?: HashMap<String, MutableList<Int>>().also { privateDedup = it }
                        map.getOrPut(sig.key) { ArrayList(2) }.add(i)
                    }
                }
            }
        }
        val built = RoomMessagesIndex(list, indexById, privateDedup)
        roomMessagesIndexCache[roomId] = built
        return built
    }

    private fun findMessageIndexExact(roomId: Long, list: List<Message>, messageId: String): Int {
        if (list.isEmpty() || messageId.isEmpty()) return -1
        return resolveRoomMessagesIndex(roomId, list).indexById[messageId] ?: -1
    }

    private fun findDuplicateMessageIndex(roomId: Long, list: List<Message>, messageId: String): Int {
        if (list.isEmpty() || messageId.isBlank()) return -1
        val idx = resolveRoomMessagesIndex(roomId, list)
        idx.indexById[messageId]?.let { return it }
        val sig = MessageIdMatcher.privateDedupSignature(messageId) ?: return -1
        val candidates = idx.privateDedupByKey?.get(sig.key) ?: return -1
        for (pos in candidates) {
            if (pos in list.indices && MessageIdMatcher.isDuplicateMessageId(list[pos].id, messageId)) {
                return pos
            }
        }
        return -1
    }

    private fun replaceSingleMessage(
        roomId: Long,
        messageId: String,
        transform: (Message) -> Message,
    ): Message? {
        val current = messagesByRoom[roomId] ?: return null
        val idx = findMessageIndexExact(roomId, current, messageId)
        if (idx < 0) return null
        val existing = current[idx]
        val updated = transform(existing)
        if (updated == existing) return null
        val nextList = ArrayList<Message>(current.size).apply {
            addAll(current)
            set(idx, updated)
        }
        val cachedIdx = roomMessagesIndexCache[roomId]
        if (cachedIdx != null && cachedIdx.source === current && updated.id == existing.id) {
            roomMessagesIndexCache[roomId] = RoomMessagesIndex(nextList, cachedIdx.indexById, cachedIdx.privateDedupByKey)
        }
        messagesByRoom = messagesByRoom + (roomId to nextList)
        return updated
    }

    private fun updatePendingVideoProgressThrottled(pendingId: String, stage: String, rawRatio: Float) {
        val ratio = rawRatio.coerceIn(0f, 1f)
        val prev = pendingVideoProgress[pendingId]
        if (prev != null &&
            prev.first == stage &&
            ratio > 0f &&
            ratio < 1f &&
            kotlin.math.abs(ratio - prev.second) < PROGRESS_EMIT_MIN_DELTA
        ) {
            return
        }
        pendingVideoProgress = pendingVideoProgress + (pendingId to (stage to ratio))
    }

    private fun updatePendingFileProgressThrottled(pendingId: String, rawRatio: Float?) {
        val ratio = rawRatio?.coerceIn(0f, 1f)
        if (pendingFileProgress.containsKey(pendingId)) {
            val prev = pendingFileProgress[pendingId]
            if (prev == ratio) return
            if (prev != null &&
                ratio != null &&
                ratio > 0f &&
                ratio < 1f &&
                kotlin.math.abs(ratio - prev) < PROGRESS_EMIT_MIN_DELTA
            ) {
                return
            }
        }
        pendingFileProgress = pendingFileProgress + (pendingId to ratio)
    }

    private fun updateFileDownloadProgressThrottled(cacheKey: String, rawRatio: Float) {
        val prev = fileDownloadProgress[cacheKey] ?: return
        val ratio = rawRatio.coerceIn(0f, 1f)
        if (ratio > 0f && ratio < 1f && kotlin.math.abs(ratio - prev) < PROGRESS_EMIT_MIN_DELTA) {
            return
        }
        fileDownloadProgress = fileDownloadProgress + (cacheKey to ratio)
    }

    private fun recordAppendedMessageIndex(
        roomId: Long,
        previousList: List<Message>,
        nextList: List<Message>,
        appended: Message,
    ) {
        val cached = roomMessagesIndexCache[roomId]
        val isPureTailAppend = cached != null &&
            cached.source === previousList &&
            nextList.size == previousList.size + 1 &&
            nextList.lastOrNull() === appended &&
            (previousList.isEmpty() ||
                (MessageWindowReducer.MESSAGE_ORDER.compare(appended, previousList.last()) >= 0 &&
                    nextList[previousList.lastIndex] === previousList[previousList.lastIndex] &&
                    nextList[0] === previousList[0]))
        if (isPureTailAppend) {
            val newPos = nextList.lastIndex
            if (appended.id.isNotEmpty()) {
                cached.indexById.putIfAbsent(appended.id, newPos)
                if (roomId > 0L) {
                    val sig = MessageIdMatcher.privateDedupSignature(appended.id)
                    if (sig != null) {
                        val map = cached.privateDedupByKey
                            ?: HashMap<String, MutableList<Int>>().also {
                                roomMessagesIndexCache[roomId] = RoomMessagesIndex(nextList, cached.indexById, it)
                            }
                        map.getOrPut(sig.key) { ArrayList(2) }.add(newPos)
                        if (cached.privateDedupByKey != null) {
                            roomMessagesIndexCache[roomId] = RoomMessagesIndex(nextList, cached.indexById, cached.privateDedupByKey)
                        }
                        return
                    }
                }
            }
            roomMessagesIndexCache[roomId] = RoomMessagesIndex(nextList, cached.indexById, cached.privateDedupByKey)
        } else {
            roomMessagesIndexCache.remove(roomId)
        }
    }

    private class GroupMembersLookup(
        val source: List<GroupMember>,
        val byUserId: HashMap<Long, GroupMember>,
        val indexByUserId: HashMap<Long, Int>,
    )

    private val groupMembersLookupCache = ConcurrentHashMap<Long, GroupMembersLookup>()

    private fun resolveGroupMembersLookup(roomId: Long, members: List<GroupMember>): GroupMembersLookup {
        val cached = groupMembersLookupCache[roomId]
        if (cached != null && cached.source === members) return cached
        val byId = HashMap<Long, GroupMember>(members.size * 2 + 1)
        val idxById = HashMap<Long, Int>(members.size * 2 + 1)
        for (i in members.indices) {
            val m = members[i]
            byId[m.userId] = m
            idxById[m.userId] = i
        }
        val built = GroupMembersLookup(members, byId, idxById)
        groupMembersLookupCache[roomId] = built
        return built
    }

    private class FilteredRoomsCache(
        val roomsRef: List<Room>,
        val groupsRef: List<ChatGroup>,
        val contactsRef: List<ContactItem>,
        val filter: String,
        val query: String,
        val mode: NotificationMode,
        val notifyPriority: Int,
        val includeMutedInUnread: Boolean,
        val result: List<Room>,
    )

    private class FirstFilteredRoomCache(
        val roomsRef: List<Room>,
        val groupsRef: List<ChatGroup>,
        val contactsRef: List<ContactItem>,
        val filter: String,
        val query: String,
        val mode: NotificationMode,
        val notifyPriority: Int,
        val includeMutedInUnread: Boolean,
        val result: Long?,
    )

    private class GroupAssistantCache(
        val roomsRef: List<Room>,
        val mode: NotificationMode,
        val result: List<Room>,
    )

    private class UnreadCountCache(
        val roomsRef: List<Room>,
        val mode: NotificationMode,
        val notifyPriority: Int,
        val includeMutedInUnread: Boolean,
        val count: Int,
    )

    private class NotifyUnreadSessionCache(
        val roomsRef: List<Room>,
        val mode: NotificationMode,
        val threshold: Int,
        val includeMutedInUnread: Boolean,
        val count: Int,
    )

    @Volatile
    private var filteredRoomsCache: FilteredRoomsCache? = null
    @Volatile
    private var firstFilteredRoomCache: FirstFilteredRoomCache? = null
    @Volatile
    private var groupAssistantCache: GroupAssistantCache? = null
    @Volatile
    private var totalUnreadCountCache: UnreadCountCache? = null
    @Volatile
    private var notifyUnreadSessionCache: NotifyUnreadSessionCache? = null

    private fun topRoomIdsByUtime(source: List<Room>, limit: Int): List<Long> {
        if (source.isEmpty() || limit <= 0) return emptyList()
        if (source.size <= limit) return source.map { it.roomId }
        val top = ArrayList<Room>(limit)
        var minIdx = 0
        var minUtime = Long.MAX_VALUE
        for (room in source) {
            if (top.size < limit) {
                top.add(room)
                if (room.utime < minUtime) {
                    minUtime = room.utime
                    minIdx = top.lastIndex
                }
            } else if (room.utime > minUtime) {
                top[minIdx] = room
                var nextMin = Long.MAX_VALUE
                var nextIdx = 0
                for (i in 0 until top.size) {
                    val u = top[i].utime
                    if (u < nextMin) {
                        nextMin = u
                        nextIdx = i
                    }
                }
                minUtime = nextMin
                minIdx = nextIdx
            }
        }
        top.sortByDescending { it.utime }
        return top.map { it.roomId }
    }

    val friendRemarksByUserId: Map<Long, String>
        get() = resolveContactLookup().remarksByUserId

    val contactsById: Map<Long, ContactItem>
        get() = resolveContactLookup().contactsById

    fun remarkForUser(userId: Long): String = friendRemarksByUserId[userId].orEmpty()

    var selectedTab by mutableStateOf(AppTab.ROOMS)
        private set

    var selectedRoomId by mutableStateOf<Long?>(null)
        private set

    var selectedFilter by mutableStateOf("全部")
        private set

    var roomQuery by mutableStateOf("")
        private set

    var contactQuery by mutableStateOf("")
        private set

    var replyingTo by mutableStateOf<Message?>(null)
        private set

    var connectionState by mutableStateOf<ConnectionState>(ConnectionState.Idle)
        private set

    var endpointLatencies by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    var endpointUnreachable by mutableStateOf<Set<String>>(emptySet())
        private set

    var isProbingEndpoints by mutableStateOf(false)
        private set

    var activeEndpoint by mutableStateOf("")
        private set

    private val _bridgeConnectedFlow = MutableStateFlow(false)
    val bridgeConnectedFlow: StateFlow<Boolean> = _bridgeConnectedFlow.asStateFlow()

    private val _sessionState = mutableStateOf<BridgeSessionState>(BridgeSessionState.Disconnected)
    var sessionState: BridgeSessionState
        get() = _sessionState.value
        private set(value) {
            _sessionState.value = value
            _bridgeConnectedFlow.value = value is BridgeSessionState.Connected
        }

    var lastKnownAccount by mutableStateOf<OnlineAccountInfo?>(null)
        private set

    var isInitialCacheLoading by mutableStateOf(false)
        private set

    val selfAccount: OnlineAccountInfo?
        get() = (sessionState as? BridgeSessionState.Connected)?.account
            ?: lastKnownAccount

    val canSetMessageReaction: Boolean
        get() = (sessionState as? BridgeSessionState.Connected)?.account?.canSetMessageReaction ?: false

    var showLoginDialog by mutableStateOf(false)
        private set

    private var lastKnownSetupForm by mutableStateOf<BridgeLoginForm?>(null)

    var manualLoginDialogState by mutableStateOf<BridgeSessionState.NeedSetup?>(null)
        private set

    val activeLoginDialogState: BridgeSessionState.NeedSetup?
        get() = (sessionState as? BridgeSessionState.NeedSetup) ?: manualLoginDialogState

    var fetchingCloudHistoryRoomIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var stoppingCloudHistoryRoomIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var historySyncProgress by mutableStateOf<HistorySyncProgress?>(null)
        private set

    var isStoppingHistorySync by mutableStateOf(false)
        private set

    var roomHistoryProgressByRoom by mutableStateOf<Map<Long, RoomHistoryFetchProgress>>(emptyMap())
        private set

    var supportsBridgeHistorySyncProgress by mutableStateOf(false)
        private set

    var messageWindowsByRoom by mutableStateOf<Map<Long, RoomMessageWindow>>(emptyMap())
        private set

    var groupMembersByRoom by mutableStateOf<Map<Long, List<GroupMember>>>(emptyMap())
        private set

    var loadingGroupMemberRoomIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var groupEssenceIndexByRoom by mutableStateOf<Map<Long, GroupEssenceIndex>>(emptyMap())
        private set

    var fileUploadProgress by mutableStateOf<FileUploadProgress?>(null)
        private set

    var pendingVideoProgress by mutableStateOf<Map<String, Pair<String, Float>>>(emptyMap())
        private set

    var pendingFileProgress by mutableStateOf<Map<String, Float?>>(emptyMap())
        private set

    var groupFileUploadTasks by mutableStateOf<List<GroupFileUploadTask>>(emptyList())
        private set

    private val _groupFileUploadCompleted = MutableSharedFlow<Pair<Long, String>>(extraBufferCapacity = 32)
    val groupFileUploadCompleted = _groupFileUploadCompleted.asSharedFlow()

    private val groupFileUploadSemaphore = Semaphore(MAX_CONCURRENT_GROUP_FILE_UPLOADS)
    private val groupFileUploadJobs = ConcurrentHashMap<String, Job>()
    private val groupFileUploadUris = ConcurrentHashMap<String, Uri>()
    private val groupFileUploadProgressClock = ConcurrentHashMap<String, Pair<Long, Float>>()
    private val groupFileUploadTempCleaned = AtomicBoolean(false)

    var remoteSearchResults by mutableStateOf<List<Message>?>(null)
        private set

    var isSearchingRemote by mutableStateOf(false)
        private set

    var remoteSearchHasMore by mutableStateOf(false)
        private set

    var globalSearchResults by mutableStateOf<List<Message>>(emptyList())
        private set

    var isGlobalSearching by mutableStateOf(false)
        private set

    var globalSearchHasMore by mutableStateOf(false)
        private set

    var globalSearchQuery by mutableStateOf("")
        private set

    var chatListSearchMessageGroups by mutableStateOf<List<RoomMessageSearchGroup>>(emptyList())
        private set

    var isChatListSearchingMessages by mutableStateOf(false)
        private set

    var isChatListLoadingMoreGroups by mutableStateOf(false)
        private set

    var chatListSearchMessagesHasMore by mutableStateOf(false)
        private set

    private var chatListSearchSessionToken: Long = 0L
    private var chatListSearchJob: Job? = null
    private var chatListSearchGlobalRawMessages: List<Message> = emptyList()
    private var chatListSearchGlobalExhausted: Boolean = false
    private val chatListSearchRoomOverrides: MutableMap<Long, RoomMessageCountSummary> = LinkedHashMap()
    private val chatListSearchRoomMessagesCache: MutableMap<Long, List<Message>> = LinkedHashMap()
    private var chatListSearchActiveKey: String = ""
    private var chatListSearchKeyword: String = ""
    private var chatListSearchSenderId: Long? = null
    private var chatListSearchStartTime: Long? = null
    private var chatListSearchEndTime: Long? = null

    var pendingJumpTarget by mutableStateOf<Pair<Long, String>?>(null)
        private set

    var appForegroundState by mutableStateOf(false)
        private set

    var roamingStamps by mutableStateOf<List<StickerItem>>(emptyList())
        private set

    var isLoadingStamps by mutableStateOf(false)
        private set

    var stickerSearchResults by mutableStateOf<List<StickerItem>>(emptyList())
        private set

    var isSearchingStickers by mutableStateOf(false)
        private set

    var localStickerIndex by mutableStateOf(LocalStickerIndex())
        private set

    var isImportingStickers by mutableStateOf(false)
        private set

    var supportsBridgeStickerSync by mutableStateOf(false)
        private set

    var isSyncingStickers by mutableStateOf(false)
        private set

    var supportsBridgeDraftSync by mutableStateOf(false)
        private set

    var supportsBridgeScheduledMessages by mutableStateOf(false)
        private set

    var supportsBridgeSendMessageDedup by mutableStateOf(false)
        private set

    var scheduledMessagesByRoom by mutableStateOf<Map<Long, List<ScheduledMessageItem>>>(emptyMap())
        private set

    private var scheduledMessagesRefreshJob: Job? = null

    fun scheduledMessagesFor(roomId: Long): List<ScheduledMessageItem> =
        scheduledMessagesByRoom[roomId].orEmpty()

    var supportsVoiceCall by mutableStateOf(false)
        private set

    internal var serverUpdateClockMs: () -> Long = { System.currentTimeMillis() }
    internal var serverUpdateReconnectTickIntervalMs: Long = SERVER_UPDATE_RECONNECT_TICK_MS
    internal var serverUpdateReconnectTimeoutMs: Long = BridgeUpdateTracker.DEFAULT_RECONNECT_TIMEOUT_MS
    internal var serverUpdateFetchOverride: (suspend () -> Result<BridgeServerUpdateInfo>)? = null
    internal var serverUpdateCheckOverride: (suspend (Boolean) -> Result<BridgeServerUpdateInfo>)? = null
    internal var serverUpdateConfigOverride: (suspend (Boolean?, Int?, Int?, BridgeUpdateChannel?) -> Result<BridgeServerUpdateInfo>)? = null
    internal var serverUpdateApplyOverride: (suspend (String?, String?) -> Result<BridgeServerUpdateApplyResult>)? = null
    internal var serverUpdateLogOverride: (suspend (String?, Int) -> Result<BridgeServerUpdateLog>)? = null

    private val serverUpdateTracker = BridgeUpdateTracker(clock = { serverUpdateClockMs() })
    private val serverUpdateResetEpoch = AtomicLong(0L)
    private var serverUpdateReconnectTickJob: Job? = null
    private var serverUpdateFetchJob: Job? = null
    private var serverUpdateFetchIsReconnect: Boolean = false
    private var serverUpdateCheckJob: Job? = null
    private var serverUpdateConfigJob: Job? = null
    private var serverUpdateApplyJob: Job? = null

    val serverUpdateState: BridgeServerUpdateUiState
        get() = serverUpdateTracker.state

    val supportsServerUpdate: Boolean
        get() = serverUpdateTracker.state.supported

    val hasServerUpdateAvailable: Boolean
        get() = serverUpdateTracker.state.hasAvailableUpdate

    private var androidVoiceCallEngine: AndroidVoiceCallEngine? = null

    private val voiceCallControllerLazy = lazy {
        val ctx = appContext ?: return@lazy null
        val engine = AndroidVoiceCallEngine(ctx).also { androidVoiceCallEngine = it }
        VoiceCallController(
            scope = ioScope,
            transport = bridgeClient.createVoiceSignalingTransport(),
            mediaEngine = engine,
        )
    }

    val voiceCallController: VoiceCallController?
        get() = voiceCallControllerLazy.value

    val initializedVoiceCallController: VoiceCallController?
        get() = if (voiceCallControllerLazy.isInitialized()) voiceCallControllerLazy.value else null

    fun startVoiceCall(peerUin: Long, peerName: String) {
        if (!supportsVoiceCall || peerUin <= 0L) return
        voiceCallController?.dial(
            peerUin = peerUin,
            peerName = peerName,
            avatarUrl = buildQqAvatarUrl(peerUin),
        )
    }

    fun joinGroupVoiceCall(roomId: Long, roomName: String, startMuted: Boolean = false) {
        if (!supportsVoiceCall || roomId >= 0L) return
        val groupCode = -roomId
        voiceCallController?.joinGroupCall(
            groupCode = groupCode,
            groupName = roomName,
            avatarUrl = buildQqAvatarUrl(roomId),
            startMuted = startMuted,
        )
    }

    fun switchToGroupVoiceCall(roomId: Long, roomName: String, startMuted: Boolean = false) {
        if (!supportsVoiceCall || roomId >= 0L) return
        val groupCode = -roomId
        voiceCallController?.switchToGroupCall(
            groupCode = groupCode,
            groupName = roomName,
            avatarUrl = buildQqAvatarUrl(roomId),
            startMuted = startMuted,
        )
    }

    var isSyncingDrafts by mutableStateOf(false)
        private set

    var selfProfile by mutableStateOf<SelfProfile?>(null)
        private set

    var isLoadingSelfProfile by mutableStateOf(false)
        private set

    var isUpdatingSelfProfile by mutableStateOf(false)
        private set

    var isUpdatingSelfAvatar by mutableStateOf(false)
        private set

    var qqOfflineReason by mutableStateOf<String?>(null)
        private set

    var isReLoggingInQq by mutableStateOf(false)
        private set

    var draftByRoom by mutableStateOf<Map<Long, String>>(emptyMap())
        private set

    var draftRecordsByRoom by mutableStateOf<Map<Long, LocalDraftRecord>>(emptyMap())
        private set

    var draftExternalRevisionByRoom by mutableStateOf<Map<Long, Long>>(emptyMap())
        private set

    var systemRequests by mutableStateOf<List<SystemRequest>>(emptyList())
        private set

    var isLoadingSystemRequests by mutableStateOf(false)
        private set

    var handlingSystemRequestFlags by mutableStateOf<Set<String>>(emptySet())
        private set

    var currentOnlineStatus by mutableStateOf(QqOnlineStatus.ONLINE)
        private set

    var roomEntryUnreadByRoom by mutableStateOf<Map<Long, Pair<Int, String?>>>(emptyMap())
        private set

    var roomEntryMentionByRoom by mutableStateOf<Map<Long, RoomEntryMentionSeed>>(emptyMap())
        private set

    var deferredMentionsByRoom by mutableStateOf<Map<Long, List<PendingMentionItem>>>(emptyMap())
        private set

    private var roomEntryMentionSeq: Long = 0L

    var pendingShare by mutableStateOf<PendingSharePayload?>(null)
        private set

    var ignoredChats by mutableStateOf<List<IgnoredChat>>(emptyList())
        private set

    var isLoadingIgnoredChats by mutableStateOf(false)
        private set

    var isSyncingNotificationSettings by mutableStateOf(false)
        private set

    var bridgeNotificationCapabilitiesKnown by mutableStateOf(false)
        private set

    var supportsBridgeNotifyMode by mutableStateOf(false)
        private set

    var supportsBridgeNotificationSync by mutableStateOf(false)
        private set

    val canSwitchNotificationMode: Boolean
        get() = !bridgeNotificationCapabilitiesKnown || supportsBridgeNotifyMode

    val canSyncNotificationSettings: Boolean
        get() = effectiveNotificationMode == NotificationMode.QQ_NATIVE &&
            (!bridgeNotificationCapabilitiesKnown || supportsBridgeNotificationSync)

    val effectiveNotificationMode: NotificationMode
        get() {
            if (bridgeNotificationCapabilitiesKnown && !supportsBridgeNotifyMode) {
                return NotificationMode.PRIORITY
            }
            prefsState.notificationMode?.let { return it }
            return if (bridgeNotificationCapabilitiesKnown) {
                if (supportsBridgeNotificationSync) NotificationMode.QQ_NATIVE else NotificationMode.PRIORITY
            } else {
                NotificationMode.QQ_NATIVE
            }
        }

    var isRefreshingRooms by mutableStateOf(false)
        private set

    var cacheRevision by mutableStateOf(0)
        private set

    var fileDownloadProgress by mutableStateOf<Map<String, Float>>(emptyMap())
        private set

    var storageUsage by mutableStateOf<StorageUsageSummary?>(null)
        private set

    var isCalculatingStorage by mutableStateOf(false)
        private set

    var isNetworkAvailable by mutableStateOf(true)
        private set

    var isOnWifi by mutableStateOf(BridgeForegroundService.isWifiActive(appContext))
        private set

    var pendingOpenSystemRequests by mutableStateOf(false)
        private set
    var notificationNavSeq by mutableIntStateOf(0)
        private set

    val isBridgeConnected: Boolean
        get() = bridgeClient.isConnected

    val currentBridgeBaseUrl: String
        get() = bridgeClient.currentBaseUrl.ifBlank {
            activeEndpoint.ifBlank { prefsState.bridgeConfig.serverUrl }.trim().trimEnd('/')
        }

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents = _toastEvents.asSharedFlow()

    private sealed interface PendingOutgoingPayload {
        data class Text(
            val content: String,
            val mentions: List<AtMention>,
        ) : PendingOutgoingPayload

        data class Image(
            val mimeType: String,
            val caption: String,
            val mentions: List<AtMention>,
            val pendingCacheKey: String? = null,
            val localFilePath: String? = null,
            val bytes: ByteArray? = null,
            val asSticker: Boolean = false,
            val sendOriginal: Boolean = false,
        ) : PendingOutgoingPayload

        data class Sticker(val stickerUrl: String) : PendingOutgoingPayload

        data class Voice(
            val mimeType: String,
            val durationMs: Long,
            val waveform: List<Int>,
            val pendingCacheKey: String? = null,
            val localFilePath: String? = null,
            val bytes: ByteArray? = null,
        ) : PendingOutgoingPayload

        data class Repeat(val sourceMessage: Message) : PendingOutgoingPayload

        data class Video(
            val uri: Uri? = null,
            val displayName: String,
            val mimeType: String,
            val sendOriginal: Boolean,
            val pendingCacheKey: String? = null,
            val localFilePath: String? = null,
            val posterFilePath: String? = null,
            val durationMs: Long = 0L,
            val width: Int = 0,
            val height: Int = 0,
            val caption: String = "",
            val mentions: List<AtMention> = emptyList(),
        ) : PendingOutgoingPayload

        data class File(
            val fileName: String,
            val mimeType: String,
            val fileSize: Long? = null,
            val uri: Uri? = null,
            val bytes: ByteArray? = null,
            val pendingCacheKey: String? = null,
        ) : PendingOutgoingPayload
    }

    private data class PendingImageUriTask(
        val pendingId: String,
        val attemptToken: Long,
        val uri: Uri,
        val initialMime: String,
        val caption: String,
        val mentions: List<AtMention>,
        val replyMsg: Message?,
        val cleanupFile: File?,
        val sendOriginal: Boolean = false,
    )

    @Volatile
    private var lastForegroundStickerRefreshMs: Long = 0L

    private var openRoomPostJob: Job? = null
    private var lastTrimmedAtMs: Long = 0L

    private val roomLoadedAtMs = HashMap<Long, Long>()
    private val roomLastVisitedSeq = HashMap<Long, Long>()
    private var roomVisitCounter = 0L
    private val avatarRefreshedAtMs = ConcurrentHashMap<Long, Long>()
    private val groupMembersRefreshedAtMs = ConcurrentHashMap<Long, Long>()
    private val avatarRefreshSemaphore = Semaphore(4)
    private val groupMembersLoadingRooms = mutableSetOf<Long>()
    private val groupEssenceLoadingRooms = ConcurrentHashMap.newKeySet<Long>()
    private val groupEssenceMutationEpoch = ConcurrentHashMap<Long, Long>()
    private val groupMemberCounts = mutableMapOf<Long, Int>()
    private val pendingOutgoingMeta = ConcurrentHashMap<String, PendingOutgoingPayload>()
    private val pendingUploadHashes = PendingUploadHashTracker()
    internal var outgoingClockMsForTest: () -> Long = System::currentTimeMillis
    private val outgoingSendTracker = OutgoingSendTracker(clockMs = { outgoingClockMsForTest() })
    private val pendingSendJobs = ConcurrentHashMap<String, Job>()
    private val pendingTimeoutJobs = ConcurrentHashMap<String, Job>()
    private val fallbackRenewTimestamp = mutableMapOf<String, Long>()
    private val deferredIncomingByRoom = mutableMapOf<Long, MutableList<Message>>()
    private val liveTailCacheByRoom = mutableMapOf<Long, List<Message>>()

    private data class PendingCloudHistoryFetch(
        val requestedLimit: Int,
        val mode: CloudHistoryFetchMode,
        val anchorMessageId: String,
        val timeoutJob: Job,
    )

    private data class PendingNotifyRecord(
        val event: BridgeNotifyEvent,
        val fallbackJob: Job,
    )

    internal data class PendingVideoTask(
        val pendingId: String,
        val uri: Uri?,
        val uriString: String,
        val displayName: String,
        val mimeType: String,
        val declaredSize: Long,
        val width: Int,
        val height: Int,
        val durationMs: Long,
    )

    private val pendingCloudHistoryByRoom = mutableMapOf<Long, PendingCloudHistoryFetch>()
    private val activeRoomCloudFetchJobs = mutableMapOf<Long, Job>()
    private var activeHistorySyncJob: Job? = null
    private var historySyncCancelTimeoutJob: Job? = null
    private var suppressHistorySyncProgressUntilInactive = false
    internal var historySyncStopper: (() -> Boolean)? = null
    internal var roomHistoryStopper: ((Long) -> Boolean)? = null
    private val pendingNotifyByRoom = mutableMapOf<Long, ArrayDeque<PendingNotifyRecord>>()
    private val reactionStateLock = Any()
    private val inFlightReactionKeys = mutableSetOf<String>()
    private val reactionServerEpochByMessage = mutableMapOf<String, Long>()
    private val reactionServerEpochByRoom = mutableMapOf<Long, Long>()
    internal var messageReactionSender: (suspend (Long, String, String, Int, Boolean) -> Result<Unit>)? = null
    internal var messageReactionUsersFetcher: (suspend (Long, String, String, Int) -> Result<MessageReactionUsersResult>)? = null
    internal var videoTaskPreparer: (suspend (PendingVideoTask, Boolean, (String, Float) -> Unit) -> Result<PreparedOutgoingVideo>)? = null
    internal var videoChunkSender: (suspend (Long, String, File, String, Boolean, Int?, Int?, Int?, (Float) -> Unit) -> Result<Unit>)? = null
    private var manuallyDisconnected = false
    private var endpointConnectJob: Job? = null
    private var endpointReevaluateJob: Job? = null
    private var endpointMonitorJob: Job? = null
    private var endpointMonitorIntervalMs: Long = 0L
    private var endpointProbeSeq = 0
    private var fallbackEndpoints: List<String> = emptyList()
    private var socketConnectedInAttempt = false
    private var lastEndpointProbeAtMs: Long = 0L
    private var lastAutoEndpointSwitchAtMs: Long = 0L
    private var lastOnlineNetworkSignature: Long? = null
    internal var bridgeConnectedOverrideForTest: Boolean? = null
    internal var textMessageSenderForTest: ((Long, String, Message?, List<AtMention>, (() -> Unit)?) -> Boolean)? = null
    internal var stickerMessageSenderForTest: ((Long, String, Message?, String?, (() -> Unit)?) -> Boolean)? = null
    internal var plusOneMessageSenderForTest: ((Long, Message, String?, (() -> Unit)?) -> Boolean)? = null
    internal var imageMessageSenderForTest: (suspend (Long, ByteArray, String, String, Message?, List<AtMention>, Boolean, String?, Boolean, ((String) -> Unit)?, (() -> Unit)?) -> Result<Unit>)? = null
    internal var fetchMessagesForRetryOverrideForTest: (suspend (Long) -> Result<List<Message>>)? = null
    internal var querySendStatusForRetryOverrideForTest: (suspend (String) -> Result<BridgeSendStatusResult>)? = null
    @Volatile
    internal var lastSentClientMsgIdForTest: String? = null
    internal var pendingTimeoutMsOverrideForTest: Long? = null
    internal var retryStallGraceMsOverrideForTest: Long? = null
    internal var endpointProbeOverride: (suspend (List<String>) -> Map<String, BridgePingResult>)? = null
    internal var endpointConnectHandlerForTest: ((String) -> Unit)? = null
    internal var endpointClockMs: () -> Long = System::currentTimeMillis
    internal var endpointMonitorForegroundIntervalMs: Long = ENDPOINT_MONITOR_FOREGROUND_INTERVAL_MS
    internal var endpointMonitorBackgroundIntervalMs: Long = ENDPOINT_MONITOR_BACKGROUND_INTERVAL_MS
    private var remoteSearchSessionToken = 0L
    private var globalSearchSessionToken = 0L
    private val nextMessageSeq = AtomicInteger(1000)
    private val stableMessageKeyAliases = LinkedHashMap<String, String>()
    private val pendingCreatedAtMs = ConcurrentHashMap<String, Long>()
    private val roomMessageRemovalInterceptors =
        LinkedHashMap<Long, MutableList<(Long, List<String>, Message?, () -> Unit) -> Boolean>>()
    private val pendingSelfRecalls = LinkedHashMap<Pair<Long, String>, Long>()
    private val recentSelfAutoRemoveRemote = LinkedHashMap<Pair<Long, String>, Long>()
    private val selfRecallTrackTtlMs = 20_000L
    private val selfRecallTrackMax = 128
    private val reEditableRecalledMax = 64

    var reEditableRecalledByNoticeId by mutableStateOf<Map<String, Message>>(emptyMap())
        private set

    fun reEditableRecalledMessageFor(noticeId: String): Message? =
        reEditableRecalledByNoticeId[noticeId]

    private fun recordReEditableRecalledMessage(noticeId: String, original: Message) {
        if (noticeId.isBlank()) return
        if (!RecallInfoFormatter.canReEditOriginalMessage(original, currentSelfUin())) return
        val next = LinkedHashMap<String, Message>(reEditableRecalledByNoticeId)
        next.remove(noticeId)
        next[noticeId] = original.copy(deleted = false, reactions = emptyList())
        while (next.size > reEditableRecalledMax) {
            val oldest = next.keys.firstOrNull() ?: break
            next.remove(oldest)
        }
        reEditableRecalledByNoticeId = next
    }

    private fun pruneReEditableRecalledMessages(removedIds: Collection<String>) {
        if (reEditableRecalledByNoticeId.isEmpty() || removedIds.isEmpty()) return
        val removedSet = removedIds.toSet()
        if (reEditableRecalledByNoticeId.keys.any { it in removedSet }) {
            reEditableRecalledByNoticeId = reEditableRecalledByNoticeId - removedSet
        }
    }

    fun registerMessageRemovalInterceptor(
        roomId: Long,
        interceptor: (targetRoomId: Long, messageIds: List<String>, replacementMessage: Message?, onCommit: () -> Unit) -> Boolean,
    ): () -> Unit {
        val list = roomMessageRemovalInterceptors.getOrPut(roomId) { mutableListOf() }
        list.add(interceptor)
        var removed = false
        return {
            if (!removed) {
                removed = true
                roomMessageRemovalInterceptors[roomId]?.let { current ->
                    current.remove(interceptor)
                    if (current.isEmpty()) {
                        roomMessageRemovalInterceptors.remove(roomId)
                    }
                }
            }
        }
    }

    fun registerMessageRemovalInterceptor(
        roomId: Long,
        interceptor: (targetRoomId: Long, messageIds: List<String>, onCommit: () -> Unit) -> Boolean,
    ): () -> Unit = registerMessageRemovalInterceptor(roomId) { targetRoomId, messageIds, _, onCommit ->
        interceptor(targetRoomId, messageIds, onCommit)
    }

    internal fun requestAnimatedRemoveMessages(
        roomId: Long,
        messageIds: List<String>,
        replacementMessage: Message? = null,
        onCommit: () -> Unit,
    ) {
        var committed = false
        val commitOnce: () -> Unit = {
            if (!committed) {
                committed = true
                onCommit()
            }
        }
        val normalizedIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (normalizedIds.isEmpty()) {
            commitOnce()
            return
        }
        val candidateRooms = if (roomId != 0L) {
            listOf(roomId)
        } else {
            roomMessageRemovalInterceptors.keys.filter { rid ->
                messagesByRoom[rid].orEmpty().any { msg ->
                    normalizedIds.any { id -> MessageIdMatcher.isDuplicateMessageId(msg.id, id) }
                }
            }
        }
        for (rid in candidateRooms) {
            val interceptors = roomMessageRemovalInterceptors[rid]?.asReversed()?.toList().orEmpty()
            for (interceptor in interceptors) {
                if (interceptor(rid, normalizedIds, replacementMessage, commitOnce)) {
                    return
                }
            }
        }
        commitOnce()
    }

    private fun currentSelfUin(): Long = selfAccount?.uin ?: 0L

    private fun pruneSelfRecallMap(map: LinkedHashMap<Pair<Long, String>, Long>, now: Long) {
        val iter = map.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.value >= selfRecallTrackTtlMs) {
                iter.remove()
            }
        }
        while (map.size > selfRecallTrackMax) {
            val firstKey = map.keys.firstOrNull() ?: break
            map.remove(firstKey)
        }
    }

    private fun recordPendingSelfRecall(roomId: Long, messageId: String) {
        val trimmed = messageId.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        pruneSelfRecallMap(pendingSelfRecalls, now)
        pendingSelfRecalls.remove(roomId to trimmed)
        pendingSelfRecalls[roomId to trimmed] = now
        pruneSelfRecallMap(pendingSelfRecalls, now)
    }

    private fun matchesPendingSelfRecall(roomId: Long, messageId: String): Boolean {
        val trimmed = messageId.trim()
        if (trimmed.isEmpty()) return false
        pruneSelfRecallMap(pendingSelfRecalls, System.currentTimeMillis())
        return pendingSelfRecalls.keys.any { (entryRoomId, entryMsgId) ->
            entryRoomId == roomId && MessageIdMatcher.isDuplicateMessageId(entryMsgId, trimmed)
        }
    }

    private fun clearPendingSelfRecall(roomId: Long, messageIds: List<String>) {
        val normalized = messageIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (normalized.isEmpty()) return
        val iter = pendingSelfRecalls.entries.iterator()
        while (iter.hasNext()) {
            val (entryRoomId, entryMsgId) = iter.next().key
            if ((roomId == 0L || entryRoomId == roomId) &&
                normalized.any { id -> MessageIdMatcher.isDuplicateMessageId(entryMsgId, id) }
            ) {
                iter.remove()
            }
        }
    }

    private fun recordAndFilterRecentSelfAutoRemoveRemote(roomId: Long, messageIds: List<String>): List<String> {
        val now = System.currentTimeMillis()
        pruneSelfRecallMap(recentSelfAutoRemoveRemote, now)
        val fresh = ArrayList<String>(messageIds.size)
        for (raw in messageIds) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val alreadyRecent = recentSelfAutoRemoveRemote.keys.any { (entryRoomId, entryMsgId) ->
                entryRoomId == roomId && MessageIdMatcher.isDuplicateMessageId(entryMsgId, trimmed)
            }
            if (!alreadyRecent) {
                fresh.add(trimmed)
                recentSelfAutoRemoveRemote[roomId to trimmed] = now
            }
        }
        pruneSelfRecallMap(recentSelfAutoRemoveRemote, now)
        return fresh
    }

    private fun isSelfAutoRemoveCandidateOnDelete(roomId: Long, message: Message, selfUin: Long): Boolean {
        if (message.system) return false
        if (matchesPendingSelfRecall(roomId, message.id)) return true
        val isOwn = message.isSelf || (selfUin > 0L && message.senderId == selfUin)
        return isOwn && roomId > 0L
    }

    private fun findFirstMatchingMessageInRoom(roomId: Long, messageIds: List<String>): Message? {
        fun matchesAny(candidateId: String): Boolean =
            candidateId.isNotBlank() && messageIds.any { MessageIdMatcher.isDuplicateMessageId(candidateId, it) }
        messagesByRoom[roomId]?.firstOrNull { matchesAny(it.id) }?.let { return it }
        deferredIncomingByRoom[roomId]?.firstOrNull { matchesAny(it.id) }?.let { return it }
        liveTailCacheByRoom[roomId]?.firstOrNull { matchesAny(it.id) }?.let { return it }
        return null
    }

    private fun autoRemoveSelfRecalledMessages(
        roomId: Long,
        messageIds: List<String>,
        requestRemoteDelete: Boolean,
    ) {
        val normalizedIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (normalizedIds.isEmpty()) return
        val original = findFirstMatchingMessageInRoom(roomId, normalizedIds)
        val replacement = original?.let {
            RecallInfoFormatter.buildSelfRecallNoticeMessage(roomId, it, currentSelfUin())
        }
        val freshRemoteIds = if (requestRemoteDelete) {
            recordAndFilterRecentSelfAutoRemoveRemote(roomId, normalizedIds)
        } else {
            emptyList()
        }
        requestAnimatedRemoveMessages(roomId, normalizedIds, replacement) {
            clearPendingSelfRecall(roomId, normalizedIds)
            applyRemoveMessages(roomId, normalizedIds, replacement)
        }
        if (freshRemoteIds.isNotEmpty() && isEndpointSocketConnected()) {
            ioScope.launch {
                bridgeClient.removeMessages(roomId, freshRemoteIds)
            }
        }
    }

    fun pendingCreatedAtMs(messageId: String): Long? = pendingCreatedAtMs[messageId]

    internal fun nextOptimisticBaseTime(
        roomId: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val maxInRoom = messagesByRoom[roomId].orEmpty().maxOfOrNull { it.time } ?: 0L
        val roomUtime = roomById(roomId)?.utime ?: 0L
        val floorTime = maxOf(maxInRoom, roomUtime)
        return if (nowMs > floorTime) nowMs else floorTime + 1L
    }

    private fun appendOptimisticMessages(roomId: Long, optimistic: List<Message>) {
        if (optimistic.isEmpty()) return
        val nowWallMs = System.currentTimeMillis()
        for (msg in optimistic) {
            if (msg.id.startsWith("pending-")) {
                pendingCreatedAtMs.putIfAbsent(msg.id, nowWallMs)
            }
        }
        val current = messagesByRoom[roomId].orEmpty()
        val next = if (current.isEmpty() ||
            MessageWindowReducer.MESSAGE_ORDER.compare(optimistic.first(), current.last()) >= 0
        ) {
            current + optimistic
        } else {
            MessageWindowReducer.sortAndDedupe(current + optimistic)
        }
        messagesByRoom = messagesByRoom + (roomId to next)
    }

    private fun isBridgeReadyForOutgoing(): Boolean = bridgeConnectedOverrideForTest ?: bridgeClient.isAuthenticated

    private fun registerAndStartPendingJob(pendingId: String, job: Job): Boolean {
        pendingSendJobs.put(pendingId, job)?.cancel()
        if (!pendingOutgoingMeta.containsKey(pendingId)) {
            pendingSendJobs.remove(pendingId, job)
            job.cancel()
            return false
        }
        job.invokeOnCompletion {
            pendingSendJobs.remove(pendingId, job)
        }
        job.start()
        return true
    }

    private fun cleanupSettledPendingTracking(pendingId: String) {
        pendingCreatedAtMs.remove(pendingId)
        outgoingSendTracker.remove(pendingId)
        pendingSendJobs.remove(pendingId)?.cancel()
        pendingTimeoutJobs.remove(pendingId)?.cancel()
        removePendingUploadHashesFor(pendingId)
        if (pendingVideoProgress.containsKey(pendingId)) {
            pendingVideoProgress = pendingVideoProgress - pendingId
        }
        if (pendingFileProgress.containsKey(pendingId)) {
            pendingFileProgress = pendingFileProgress - pendingId
        }
    }

    private fun handleBridgeSendAck(
        roomId: Long,
        pendingId: String,
        attemptToken: Long,
        ack: BridgeSendAck,
    ) {
        onMain {
            if (!pendingOutgoingMeta.containsKey(pendingId)) return@onMain
            if (!outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)) return@onMain
            when (ack.status) {
                BridgeSendAckStatus.IN_FLIGHT -> {
                    outgoingSendTracker.markStillInFlightOnBridge(pendingId, attemptToken)
                    updatePendingStatus(roomId, pendingId, SendStatus.SENDING)
                    schedulePendingTimeout(
                        roomId,
                        pendingId,
                        IN_FLIGHT_BRIDGE_WAIT_MS,
                        attemptToken = attemptToken,
                    )
                    emitToast("消息仍在服务端排队发送中，请稍候")
                }
                BridgeSendAckStatus.ALREADY_SENT -> {
                    ioScope.launch {
                        val res = fetchMessagesForRetryOverrideForTest?.invoke(roomId)
                            ?: bridgeClient.fetchMessages(roomId, timeoutMs = 8_000L)
                        val fetched = res.getOrNull() ?: return@launch
                        if (fetched.isNotEmpty()) {
                            onMain { reconcileFetchedMessagesIntoRoom(roomId, fetched) }
                        }
                    }
                }
                BridgeSendAckStatus.FAILED -> {
                    handleSendMessageFailed(
                        roomId = roomId,
                        fileHash = null,
                        error = ack.error.orEmpty(),
                        clientMsgId = pendingId,
                    )
                }
                BridgeSendAckStatus.ACCEPTED,
                BridgeSendAckStatus.UNKNOWN -> Unit
            }
        }
    }

    private fun resumeWaitingForInFlightBridgeSend(
        roomId: Long,
        pendingId: String,
        attemptToken: Long,
    ) {
        onMain {
            if (!pendingOutgoingMeta.containsKey(pendingId)) return@onMain
            if (!outgoingSendTracker.markStillInFlightOnBridge(pendingId, attemptToken)) return@onMain
            pendingVideoProgress = pendingVideoProgress - pendingId
            pendingFileProgress = pendingFileProgress - pendingId
            updatePendingStatus(roomId, pendingId, SendStatus.SENDING)
            schedulePendingTimeout(
                roomId,
                pendingId,
                IN_FLIGHT_BRIDGE_WAIT_MS,
                attemptToken = attemptToken,
            )
            emitToast("消息仍在服务端排队发送中，请稍候")
        }
    }

    private fun prepareOutgoingHikariaMarkdown(
        text: String,
        mentions: List<AtMention>,
    ): MessageMarkdownParser.OutgoingHikariaMarkdownPayload? {
        val formattedWithMentions = MessageFormatter.formatOutgoingWithMentions(text, mentions)
        return MessageMarkdownParser.buildOutgoingHikariaMarkdown(
            rawContent = formattedWithMentions,
            supportsPrivateProtocol = bridgeClient.supportsHikariaPrivateProtocolCapability,
        )
    }

    private fun sendTextViaBridge(
        roomId: Long,
        content: String,
        replyTo: Message?,
        atMentions: List<AtMention>,
        clientMsgId: String? = null,
        hikariaMarkdown: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        lastSentClientMsgIdForTest = clientMsgId
        return textMessageSenderForTest?.invoke(roomId, content, replyTo, atMentions, onRejected)
            ?: bridgeClient.sendTextMessage(
                roomId = roomId,
                content = content,
                replyTo = replyTo,
                atMentions = atMentions,
                clientMsgId = clientMsgId,
                hikariaMarkdown = hikariaMarkdown,
                onAck = onAck,
                onRejected = onRejected,
            )
    }

    private fun sendStickerViaBridge(
        roomId: Long,
        stickerUrl: String,
        replyTo: Message?,
        imageSummary: String?,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        lastSentClientMsgIdForTest = clientMsgId
        return stickerMessageSenderForTest?.invoke(roomId, stickerUrl, replyTo, imageSummary, onRejected)
            ?: bridgeClient.sendStickerMessage(
                roomId = roomId,
                stickerUrl = stickerUrl,
                replyTo = replyTo,
                imageSummary = imageSummary,
                clientMsgId = clientMsgId,
                onAck = onAck,
                onRejected = onRejected,
            )
    }

    private fun sendPlusOneViaBridge(
        roomId: Long,
        message: Message,
        imageSummary: String?,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onRejected: (() -> Unit)? = null,
    ): Boolean {
        lastSentClientMsgIdForTest = clientMsgId
        return plusOneMessageSenderForTest?.invoke(roomId, message, imageSummary, onRejected)
            ?: bridgeClient.sendPlusOneMessage(
                roomId = roomId,
                message = message,
                imageSummary = imageSummary,
                clientMsgId = clientMsgId,
                onAck = onAck,
                onRejected = onRejected,
            )
    }

    private suspend fun sendImageViaBridge(
        roomId: Long,
        imageBytes: ByteArray,
        mimeType: String,
        caption: String,
        replyTo: Message?,
        atMentions: List<AtMention>,
        sticker: Boolean = false,
        imageSummary: String? = null,
        original: Boolean = false,
        clientMsgId: String? = null,
        onAck: ((BridgeSendAck) -> Unit)? = null,
        onFileHashReady: ((String) -> Unit)? = null,
        onHttpPostStarted: (() -> Unit)? = null,
    ): Result<Unit> {
        lastSentClientMsgIdForTest = clientMsgId
        val outgoingMd = if (!sticker && caption.isNotBlank()) {
            prepareOutgoingHikariaMarkdown(caption, atMentions)
        } else {
            null
        }
        return imageMessageSenderForTest?.invoke(
            roomId,
            imageBytes,
            mimeType,
            outgoingMd?.fallbackContent ?: caption,
            replyTo,
            atMentions,
            sticker,
            imageSummary,
            original,
            onFileHashReady,
            onHttpPostStarted,
        ) ?: bridgeClient.sendImageMessage(
            roomId = roomId,
            imageBytes = imageBytes,
            mimeType = mimeType,
            caption = outgoingMd?.fallbackContent ?: caption,
            replyTo = replyTo,
            atMentions = atMentions,
            sticker = sticker,
            imageSummary = imageSummary,
            original = original,
            clientMsgId = clientMsgId,
            hikariaMarkdown = outgoingMd?.hikariaMarkdown,
            onAck = onAck,
            onFileHashReady = onFileHashReady,
            onHttpPostStarted = onHttpPostStarted,
        )
    }

    private fun onVolatileEmitRejected(
        roomId: Long,
        pendingId: String,
        attemptToken: Long,
        toastMsg: String,
    ) {
        onMain {
            if (!pendingOutgoingMeta.containsKey(pendingId)) return@onMain
            if (!outgoingSendTracker.markRejectedBeforeDispatch(pendingId, attemptToken)) return@onMain
            pendingTimeoutJobs.remove(pendingId)?.cancel()
            removePendingUploadHashesFor(pendingId)
            markPendingFailed(roomId, pendingId)
            emitToast(toastMsg)
        }
    }

    private enum class RetryVerificationOutcome {
        PROCEED_TO_SEND,
        ALREADY_SETTLED,
        STILL_IN_FLIGHT,
        LINK_UNAVAILABLE,
    }

    private fun reconcileFetchedMessagesIntoRoom(roomId: Long, fetched: List<Message>) {
        if (fetched.isEmpty()) return
        val existing = messagesByRoom[roomId].orEmpty()
        val merged = mergeFetchedInitialMessages(roomId, existing, fetched)
        messagesByRoom = messagesByRoom + (roomId to merged)
        reconcileRoomPreviewFromMessages(roomId, merged)
        persistRoomMessages(roomId, fetched)
    }

    private suspend fun verifyAmbiguousPendingBeforeRetry(
        roomId: Long,
        pendingId: String,
        attemptToken: Long,
    ): RetryVerificationOutcome {
        suspend fun fetchAndReconcile(): Pair<Result<List<Message>>, Long> {
            val startMs = System.currentTimeMillis()
            val res = fetchMessagesForRetryOverrideForTest?.invoke(roomId)
                ?: bridgeClient.fetchMessages(roomId, timeoutMs = 8_000L)
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            if (res.isSuccess) {
                val fetched = res.getOrThrow()
                val applied = CompletableDeferred<Unit>()
                onMain {
                    try {
                        if (fetched.isNotEmpty()) {
                            reconcileFetchedMessagesIntoRoom(roomId, fetched)
                        }
                    } finally {
                        applied.complete(Unit)
                    }
                }
                applied.await()
            }
            return res to elapsedMs
        }

        if (!currentCoroutineContext().isActive ||
            !pendingOutgoingMeta.containsKey(pendingId) ||
            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
        ) {
            return RetryVerificationOutcome.ALREADY_SETTLED
        }

        val canQueryDedupStatus = querySendStatusForRetryOverrideForTest != null ||
            supportsBridgeSendMessageDedup ||
            bridgeClient.supportsSendMessageDedupCapability
        if (canQueryDedupStatus) {
            val statusRes = querySendStatusForRetryOverrideForTest?.invoke(pendingId)
                ?: bridgeClient.querySendMessageStatus(pendingId)
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return RetryVerificationOutcome.ALREADY_SETTLED
            }
            if (statusRes.isFailure) {
                return RetryVerificationOutcome.LINK_UNAVAILABLE
            }
            when (statusRes.getOrThrow().status) {
                BridgeSendStatus.IN_FLIGHT -> return RetryVerificationOutcome.STILL_IN_FLIGHT
                BridgeSendStatus.SENT -> {
                    fetchAndReconcile()
                    if (!pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return RetryVerificationOutcome.ALREADY_SETTLED
                    }
                    // Bridge confirmed this clientMsgId already went out, even if the echo hasn't
                    // materialized in local history yet — keep waiting rather than sending a duplicate.
                    return RetryVerificationOutcome.STILL_IN_FLIGHT
                }
                BridgeSendStatus.FAILED -> return RetryVerificationOutcome.PROCEED_TO_SEND
                BridgeSendStatus.UNKNOWN -> Unit
            }
        }

        val (firstRes, firstElapsedMs) = fetchAndReconcile()
        if (!pendingOutgoingMeta.containsKey(pendingId) ||
            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
        ) {
            return RetryVerificationOutcome.ALREADY_SETTLED
        }
        if (firstRes.isFailure) {
            return RetryVerificationOutcome.LINK_UNAVAILABLE
        }
        val stallThresholdMs = retryStallGraceMsOverrideForTest ?: 1_500L
        if (stallThresholdMs > 0L && firstElapsedMs >= stallThresholdMs) {
            delay(stallThresholdMs)
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return RetryVerificationOutcome.ALREADY_SETTLED
            }
            val (secondRes, _) = fetchAndReconcile()
            if (!pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return RetryVerificationOutcome.ALREADY_SETTLED
            }
            if (secondRes.isFailure) {
                return RetryVerificationOutcome.LINK_UNAVAILABLE
            }
        }
        return RetryVerificationOutcome.PROCEED_TO_SEND
    }

    private fun reconcileAmbiguousPendingRoomsOnReconnect() {
        val roomsToCheck = outgoingSendTracker.roomsWithAmbiguousPending()
        if (roomsToCheck.isEmpty()) return
        val selected = selectedRoomId
        for (rid in roomsToCheck) {
            if (rid == selected) continue
            ioScope.launch {
                val res = fetchMessagesForRetryOverrideForTest?.invoke(rid)
                    ?: bridgeClient.fetchMessages(rid, timeoutMs = 10_000L)
                val fetched = res.getOrNull() ?: return@launch
                if (fetched.isEmpty()) return@launch
                onMain {
                    reconcileFetchedMessagesIntoRoom(rid, fetched)
                }
            }
        }
    }

    /** 乐观消息被服务端回显替换后仍沿用原 pending key，避免 LazyColumn key 切换导致动画闪烁。 */
    fun stableMessageKey(message: Message): String =
        stableMessageKeyAliases[message.id] ?: message.id

    private fun recordStableMessageKeyAlias(pendingId: String, resolvedId: String) {
        if (pendingId.isBlank() || resolvedId.isBlank() || pendingId == resolvedId) return
        val canonical = stableMessageKeyAliases[pendingId] ?: pendingId
        stableMessageKeyAliases[resolvedId] = canonical
        while (stableMessageKeyAliases.size > 256) {
            val firstKey = stableMessageKeyAliases.keys.firstOrNull() ?: break
            stableMessageKeyAliases.remove(firstKey)
        }
    }
    @Volatile
    private var closed = false
    private var qrPollJob: Job? = null
    private var loginSubmitTimeoutJob: Job? = null
    private var authWaitTimeoutJob: Job? = null
    private var bridgeDisableIdLogin: Boolean? = null
    private var hasReceivedLiveSnapshot = false
    private val resolvedPaths: AndroidAccountPaths? = accountPaths ?: appContext?.let { AndroidAccountPaths(it, accountId) }
    val wallpapersDir: File? get() = resolvedPaths?.wallpapersDir
    private val mainHandler: Handler? by lazy {
        if (prefs != null) Handler(Looper.getMainLooper()) else null
    }
    private val ioScopeLazy = lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
    private val ioScope: CoroutineScope
        get() = ioScopeLazy.value
    private val kvWriteDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val stickerWriteDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val healthClient: BridgeHealthClient by lazy {
        healthClient ?: BridgeHealthClient(
            client = SharedHttpClients.baseClient.newBuilder()
                .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .build(),
            localClient = SharedHttpClients.baseClient.newBuilder()
                .proxy(java.net.Proxy.NO_PROXY)
                .connectTimeout(2, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(2500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .callTimeout(3500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    private val sharedStickerHttpClient: OkHttpClient
        get() = SharedHttpClients.baseClient
    private val localStickerHttpClient: OkHttpClient
        get() = SharedHttpClients.localQuickClient
    @Volatile
    private var latestRoomsSnapshot: List<Room> = emptyList()
    @Volatile
    private var latestContactsSnapshot: List<ContactItem> = emptyList()
    @Volatile
    private var latestDraftsSnapshot: Map<Long, String> = emptyMap()
    @Volatile
    private var latestDraftRecordsSnapshot: Map<Long, LocalDraftRecord> = emptyMap()
    @Volatile
    private var draftRecordsDirtyForPersist: Boolean = false
    @Volatile
    private var latestPrefsSnapshot: AppPreferencesState = prefsState
    private var roomsPersistJob: Job? = null
    private var contactsPersistJob: Job? = null
    private var draftsPersistJob: Job? = null
    private var prefsPersistJob: Job? = null
    private val pendingMessagePersistLock = Any()
    private val pendingMessagePersistByRoom = HashMap<Long, LinkedHashMap<String, Message>>()
    private var messagePersistFlushJob: Job? = null
    private var messagePersistFirstPendingAtMs: Long = 0L
    internal sealed interface QueuedBridgeEvent {
        data class UpdateRoom(val room: Room, val markRead: Boolean) : QueuedBridgeEvent
        data class AddMessage(val roomId: Long, val message: Message) : QueuedBridgeEvent
        data class NotifyEvent(val event: BridgeNotifyEvent) : QueuedBridgeEvent
        data class Action(val run: () -> Unit) : QueuedBridgeEvent
    }

    private val pendingBridgeEvents = ConcurrentLinkedQueue<QueuedBridgeEvent>()
    private val bridgeEventDrainScheduled = AtomicBoolean(false)
    private val cacheStoreLazy = lazy {
        injectedCacheStore ?: resolvedPaths?.let { paths ->
            appContext?.let { ctx -> LocalCacheStore(ctx, paths.cacheDbName) }
        }
    }
    private val cacheStore: LocalCacheStore?
        get() = cacheStoreLazy.value
    private val mediaCacheLazy = lazy {
        val instance = injectedMediaCache ?: if (appContext != null && cacheStore != null && resolvedPaths != null) {
            MediaCacheManager(appContext, cacheStore!!, resolvedPaths.mediaCacheDir)
        } else {
            null
        }
        instance?.also(::attachMediaCacheCallbacks)
    }
    val mediaCache: MediaCacheManager?
        get() = mediaCacheLazy.value
    private val localStickerLibraryLazy = lazy {
        resolvedPaths?.let { paths ->
            LocalStickerLibrary(
                rootDir = paths.stickersDir,
                stateFile = paths.stickerStateFile,
                legacyRootDir = paths.legacyStickersDir,
            )
        }
    }
    val localStickerLibrary: LocalStickerLibrary?
        get() = localStickerLibraryLazy.value
    private val stickerSyncCoordinator: StickerSyncCoordinator? by lazy {
        val lib = localStickerLibrary
        val paths = resolvedPaths
        if (lib != null && paths != null) {
            // 同步基线放在内部 filesDir/accountFilesDir，避免写入外置表情包目录触发外部同步冲突
            StickerSyncCoordinator(
                lib.rootDirectory,
                paths.stickerSyncBaselineFile,
            )
        } else {
            null
        }
    }
    private var stickerSyncDebounceJob: Job? = null
    @Volatile
    private var pendingStickerResync = false
    private var draftSyncReconcileJob: Job? = null
    private val draftPushJobs = HashMap<Long, Job>()
    private val recentlyClearedDraftByRoom = HashMap<Long, RecentlyClearedDraft>()
    @Volatile
    private var pendingDraftResync = false
    @Volatile
    private var uiHydrated: Boolean = !deferUiHydration
    @Volatile
    private var uiBackgroundTrimmed: Boolean = false
    private val uiHydrationLock = Any()
    private val phase1StartupRooms = CompletableDeferred<List<Room>>()
    private val backgroundTrimIoJob = AtomicReference<Job?>(null)

    init {
        injectedMediaCache?.let(::attachMediaCacheCallbacks)
        val initPrefs = prefsState
        val store = cacheStore
        if (store != null && Ed25519Auth.isValidPrivateKeyHex(initPrefs.bridgeConfig.privateKey)) {
            isInitialCacheLoading = true
            ioScope.launch {
                var resolvedPhase1Rooms: List<Room> = emptyList()
                try {
                    // Phase 1: fast room list + chat groups + drafts + contacts so first frame & notifications have metadata
                    val fast = runCatching { store.loadFastStartupSnapshot() }.getOrNull()
                    resolvedPhase1Rooms = fast?.rooms.orEmpty()
                    val aiSnapshot = runCatching { store.loadAiAssistantSnapshot() }.getOrNull()
                    val cachedContacts = runCatching { store.loadContacts() }.getOrDefault(emptyList())
                    val prebuiltContactCache = if (cachedContacts.isNotEmpty()) {
                        ContactLookupCache(
                            source = cachedContacts,
                            remarksByUserId = UserSearchMatcher.buildRemarkByUserId(cachedContacts),
                            contactsById = UserSearchMatcher.buildContactById(cachedContacts),
                        )
                    } else {
                        null
                    }
                    onMain {
                        isInitialCacheLoading = false
                        if (aiSnapshot != null) {
                            applyAiAssistantSnapshotLocked(aiSnapshot, mergeOnly = false)
                        }
                        if (fast != null) {
                            if (!hasReceivedLiveSnapshot) {
                                if (fast.rooms.isNotEmpty()) {
                                    rooms = mergeVirtualAiAssistantRoom(fast.rooms)
                                } else {
                                    syncVirtualAiAssistantRoomAndMessages()
                                }
                                if (fast.chatGroups.isNotEmpty()) {
                                    chatGroups = fast.chatGroups
                                }
                            }
                            val hydratedDraftRecords = when {
                                fast.draftRecords.isNotEmpty() -> fast.draftRecords
                                fast.drafts.isNotEmpty() -> ChatDraftCodec.migrateLegacyDrafts(fast.drafts)
                                else -> emptyMap()
                            }
                            if (hydratedDraftRecords.isNotEmpty() && draftRecordsByRoom.isEmpty() && draftByRoom.isEmpty()) {
                                draftRecordsByRoom = hydratedDraftRecords
                                latestDraftRecordsSnapshot = hydratedDraftRecords
                                val plainDrafts = ChatDraftCodec.toPlainDraftTextMap(hydratedDraftRecords)
                                if (plainDrafts.isNotEmpty()) {
                                    draftByRoom = plainDrafts
                                    latestDraftsSnapshot = plainDrafts
                                }
                                selectedRoomId?.let { activeRoom ->
                                    if (replyingTo == null) {
                                        replyingTo = resolveDraftReplyMessage(activeRoom, hydratedDraftRecords[activeRoom]?.replyTo)
                                    }
                                }
                                bumpExternalDraftRevisions(hydratedDraftRecords.keys)
                            }
                        }
                        if (!hasReceivedLiveSnapshot && cachedContacts.isNotEmpty() && contacts.isEmpty()) {
                            if (prebuiltContactCache != null) {
                                contactLookupCache = prebuiltContactCache
                            }
                            contacts = cachedContacts
                        }
                    }
                } finally {
                    phase1StartupRooms.complete(resolvedPhase1Rooms)
                }
                // Phase 2 (messages + stamps) runs immediately unless deferred for headless cold starts.
                if (!deferUiHydration) {
                    hydrateSecondaryMessagesAndStamps(
                        store = store,
                        knownRooms = resolvedPhase1Rooms,
                        includeContacts = false,
                    )
                }
            }
        } else {
            phase1StartupRooms.complete(emptyList())
        }
        val now = System.currentTimeMillis()
        if ((injectedMediaCache != null || (appContext != null && resolvedPaths != null)) &&
            now - initPrefs.lastCacheCleanupMs >= CACHE_CLEANUP_INTERVAL_MS
        ) {
            val keepPeriod = initPrefs.keepMediaPeriod
            val maxCache = initPrefs.maxCacheSize
            ioScope.launch {
                // Defer cache retention walk (and lazy MediaCacheManager init) past cold startup critical path
                delay(STARTUP_CACHE_CLEANUP_DELAY_MS)
                val mediaMgr = mediaCache ?: return@launch
                val runAt = System.currentTimeMillis()
                mediaMgr.enforcePolicy(keepPeriod, maxCache, runAt)
                prefs?.saveLastCacheCleanupMs(runAt)
                onMain {
                    prefsState = prefsState.copy(lastCacheCleanupMs = runAt)
                }
            }
        }
        if (resolvedPaths != null && !deferUiHydration) {
            // Avoid calling localStickerLibrary / externalMediaDirs IPC synchronously on cold startup
            scheduleInitialLocalStickerLoad(delayMs = STARTUP_STICKER_INDEX_DELAY_MS)
        }
        startAiBriefingSchedulerLoop()
    }

    private suspend fun hydrateSecondaryMessagesAndStamps(
        store: LocalCacheStore,
        knownRooms: List<Room>,
        includeContacts: Boolean = false,
    ) {
        val priorityRoom = selectedRoomId
        val secondary = runCatching {
            store.loadSecondaryStartupSnapshot(
                rooms = knownRooms,
                priorityRoomId = priorityRoom,
                includeContacts = includeContacts && contacts.isEmpty(),
                includeMessages = true,
                includeStamps = true,
            )
        }.getOrNull() ?: return
        val sortedMessages = if (secondary.messagesByRoom.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                LinkedHashMap<Long, List<Message>>(secondary.messagesByRoom.size).apply {
                    secondary.messagesByRoom.forEach { (rid, msgs) ->
                        put(rid, MessageWindowReducer.sortAndDedupe(msgs))
                    }
                }
            }
        } else {
            emptyMap()
        }
        val prebuiltContactCache = if (secondary.contacts.isNotEmpty()) {
            ContactLookupCache(
                source = secondary.contacts,
                remarksByUserId = UserSearchMatcher.buildRemarkByUserId(secondary.contacts),
                contactsById = UserSearchMatcher.buildContactById(secondary.contacts),
            )
        } else {
            null
        }
        onMain {
            if (!hasReceivedLiveSnapshot) {
                if (secondary.contacts.isNotEmpty() && contacts.isEmpty()) {
                    if (prebuiltContactCache != null) {
                        contactLookupCache = prebuiltContactCache
                    }
                    contacts = secondary.contacts
                }
                if (sortedMessages.isNotEmpty()) {
                    val merged = LinkedHashMap(messagesByRoom)
                    var anyAdded = false
                    sortedMessages.forEach { (rid, msgs) ->
                        if (!merged.containsKey(rid)) {
                            merged[rid] = msgs
                            anyAdded = true
                        }
                    }
                    if (anyAdded) {
                        messagesByRoom = merged
                    }
                }
            }
            if (secondary.roamingStamps.isNotEmpty() && roamingStamps.isEmpty()) {
                roamingStamps = secondary.roamingStamps
            }
        }
    }

    private fun scheduleInitialLocalStickerLoad(delayMs: Long) {
        lastForegroundStickerRefreshMs = System.currentTimeMillis()
        ioScope.launch(stickerWriteDispatcher) {
            if (delayMs > 0L) delay(delayMs)
            val stickerLib = localStickerLibrary ?: return@launch
            val loaded = runCatching { stickerLib.loadIndex() }.getOrNull() ?: return@launch
            onMain {
                if (localStickerIndex != loaded) {
                    localStickerIndex = loaded
                }
            }
        }
    }

    /**
     * Called when [im.yunluo7.hikaria.MainActivity] attaches/resumes UI.
     * Cancels any in-flight background trim IO job, synchronously advances the
     * SQLite mmap & media-index lifecycle epochs, restores SQLite mmap, warms the
     * media index off-main, awaits Phase 1 before running deferred Phase 2 UI
     * hydration on headless-started processes, and rehydrates active room/sticker
     * state if a background deep trim unloaded them.
     */
    fun onUiAttached() {
        if (closed) return
        backgroundTrimIoJob.getAndSet(null)?.cancel()
        val storeForRestore = if (cacheStoreLazy.isInitialized()) cacheStoreLazy.value else injectedCacheStore
        val fgMmapEpoch = storeForRestore?.markForegroundActive()
        val mediaMgr = mediaCache
        val fgMediaEpoch = mediaMgr?.markForegroundWarmRequested()
        if (storeForRestore != null || mediaMgr != null) {
            // Chain SQLite mmap restore BEFORE media index full scan so warm scan runs with mmap active.
            ioScope.launch {
                storeForRestore?.restoreMmapSize(expectedMmapEpoch = fgMmapEpoch)
                mediaMgr?.warmIndexBlockingIfCurrent(expectedEpoch = fgMediaEpoch)
            }
        }

        val shouldRunInitialUiHydration = synchronized(uiHydrationLock) {
            if (!uiHydrated) {
                uiHydrated = true
                true
            } else {
                false
            }
        }
        if (shouldRunInitialUiHydration) {
            val storeRef = cacheStore
            if (storeRef != null && Ed25519Auth.isValidPrivateKeyHex(prefsState.bridgeConfig.privateKey)) {
                ioScope.launch {
                    val resolvedRooms = phase1StartupRooms.await().ifEmpty { rooms }
                    hydrateSecondaryMessagesAndStamps(
                        store = storeRef,
                        knownRooms = resolvedRooms,
                        includeContacts = false,
                    )
                }
            }
            if (resolvedPaths != null) {
                scheduleInitialLocalStickerLoad(delayMs = 0L)
            }
            return
        }

        if (uiBackgroundTrimmed) {
            uiBackgroundTrimmed = false
            onMain {
                if (closed) return@onMain
                val activeId = selectedRoomId
                if (activeId != null) {
                    val currentActiveMsgs = messagesByRoom[activeId]
                    if (currentActiveMsgs.isNullOrEmpty() || currentActiveMsgs.size <= ACTIVE_ROOM_RECLAIM_TAIL_MESSAGES) {
                        if (AiAssistantIds.isAiAssistantRoom(activeId)) {
                            syncVirtualAiAssistantRoomAndMessages()
                        } else {
                            val storeRef = cacheStore
                            if (storeRef != null) {
                                val openGen = windowStateFor(activeId).generation
                                ioScope.launch {
                                    val cached = runCatching { storeRef.loadRecentMessages(activeId, 60) }
                                        .getOrDefault(emptyList())
                                    if (cached.isNotEmpty()) {
                                        val sorted = withContext(Dispatchers.Default) {
                                            MessageWindowReducer.sortAndDedupe(cached)
                                        }
                                        onMain {
                                            val win = windowStateFor(activeId)
                                            if (win.generation == openGen && !win.hasMoreNewer && !win.isJumping) {
                                                val existing = messagesByRoom[activeId].orEmpty()
                                                messagesByRoom = messagesByRoom + (
                                                    activeId to if (existing.isEmpty()) sorted
                                                    else MessageWindowReducer.sortAndDedupe(sorted + existing)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (activeId < 0L && groupMembersByRoom[activeId].isNullOrEmpty() && sessionState is BridgeSessionState.Connected) {
                        loadGroupMembersIfNeeded(activeId)
                    }
                }
                if (roamingStamps.isEmpty()) {
                    val storeRef = cacheStore
                    if (storeRef != null) {
                        ioScope.launch {
                            val cachedStamps = runCatching { storeRef.loadRoamingStamps() }.getOrDefault(emptyList())
                            if (cachedStamps.isNotEmpty()) {
                                onMain {
                                    if (roamingStamps.isEmpty()) {
                                        roamingStamps = cachedStamps
                                    }
                                }
                            }
                        }
                    }
                }
                if (resolvedPaths != null &&
                    localStickerIndex.packs.isEmpty() &&
                    localStickerIndex.recentStickers.isEmpty() &&
                    localStickerIndex.recentFaceIds.isEmpty()
                ) {
                    refreshLocalStickers()
                }
            }
        }
    }

    private val bridgeClientLazy = lazy {
        BridgeClient(
            object : BridgeCallbacks {
                override fun onConnecting() = onMain {
                    bridgeDisableIdLogin = null
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    sessionState = BridgeSessionState.Connecting
                    syncForegroundService()
                }

                override fun onSocketConnected() = onMain {
                    socketConnectedInAttempt = true
                    fallbackEndpoints = emptyList()
                    if (activeEndpoint.isNotBlank()) {
                        endpointUnreachable = endpointUnreachable - activeEndpoint
                    }
                    syncEndpointMonitorLoop()
                }

                override fun onAuthenticating(protocolVersion: String) = onMain {
                    sessionState = BridgeSessionState.Authenticating(protocolVersion)
                }

                override fun onAuthSucceeded(disableIdLogin: Boolean?) = onMain {
                    bridgeDisableIdLogin = disableIdLogin
                    startAuthWaitTimeout()
                }

                override fun onNeedSetup(savedForm: BridgeLoginForm) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    isInitialCacheLoading = false
                    lastKnownSetupForm = savedForm
                    manualLoginDialogState = null
                    sessionState = BridgeSessionState.NeedSetup(
                        savedForm = savedForm,
                        disableIdLogin = bridgeDisableIdLogin == true,
                    )
                    showLoginDialog = true
                    if (bridgeDisableIdLogin == null) {
                        syncDisabledFeaturesFromBridge()
                    }
                }

                override fun onQrCodeReceived(dataUri: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    isReLoggingInQq = false
                    var targetForm = BridgeLoginForm()
                    applyLoginDialogUpdate { current ->
                        targetForm = current.savedForm
                        current.copy(
                            qrCodeBase64 = dataUri,
                            sliderChallenge = null,
                            deviceVerifyChallenge = null,
                            smsChallenge = null,
                            errorMessage = null,
                            isSubmitting = false,
                        )
                    }
                    showLoginDialog = true
                    startQrPolling(targetForm)
                }

                override fun onSliderCaptcha(url: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    isReLoggingInQq = false
                    applyLoginDialogUpdate { current ->
                        current.copy(
                            sliderChallenge = SliderCaptchaChallenge(url),
                            errorMessage = null,
                            isSubmitting = false,
                        )
                    }
                    showLoginDialog = true
                }

                override fun onDeviceVerify(url: String, deviceJson: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    isReLoggingInQq = false
                    applyLoginDialogUpdate { current ->
                        current.copy(
                            deviceVerifyChallenge = DeviceVerifyChallenge(url, deviceJson),
                            errorMessage = null,
                            isSubmitting = false,
                        )
                    }
                    showLoginDialog = true
                }

                override fun onSmsVerifyRequired(phone: String, url: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    isReLoggingInQq = false
                    applyLoginDialogUpdate { current ->
                        current.copy(
                            smsChallenge = SmsVerifyChallenge(phone = phone, url = url),
                            errorMessage = null,
                            isSubmitting = false,
                        )
                    }
                    showLoginDialog = true
                }

                override fun onLoginError(message: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    isReLoggingInQq = false
                    applyLoginDialogUpdate { current ->
                        current.copy(
                            errorMessage = message,
                            isSubmitting = false,
                        )
                    }
                    showLoginDialog = true
                    emitToast(message)
                }

                override fun onOnlineData(
                    account: OnlineAccountInfo,
                    bridgeVersion: String,
                    protocolVersion: String,
                    searchCursor: Boolean,
                    historyCursor: Boolean,
                ) = onMain {
                    if (sessionState is BridgeSessionState.NeedSetup && !account.online) {
                        return@onMain
                    }
                    val editingManualLogin = manualLoginDialogState?.let {
                        !it.isSubmitting &&
                            it.qrCodeBase64 == null &&
                            it.sliderChallenge == null &&
                            it.deviceVerifyChallenge == null &&
                            it.smsChallenge == null
                    } == true
                    cachedCookiesByDomain.clear()
                    groupMembersRefreshedAtMs.clear()
                    groupMembersLoadingRooms.clear()
                    if (loadingGroupMemberRoomIds.isNotEmpty()) {
                        loadingGroupMemberRoomIds = emptySet()
                    }
                    if (groupEssenceIndexByRoom.isNotEmpty()) {
                        groupEssenceIndexByRoom = emptyMap()
                    }
                    groupEssenceLoadingRooms.clear()
                    groupEssenceMutationEpoch.clear()
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    isReLoggingInQq = false
                    if (account.online) {
                        qqOfflineReason = null
                    }
                    hasReceivedLiveSnapshot = true
                    isInitialCacheLoading = false
                    if (!editingManualLogin && (account.online || manualLoginDialogState == null)) {
                        stopQrPolling()
                        showLoginDialog = false
                        manualLoginDialogState = null
                    }
                    sessionState = BridgeSessionState.Connected(
                        account = account,
                        bridgeVersion = bridgeVersion,
                        protocolVersion = protocolVersion,
                        searchCursor = searchCursor,
                        historyCursor = historyCursor,
                        commitSha = bridgeClient.currentBridgeCommitSha,
                        shortSha = bridgeClient.currentBridgeShortSha,
                        branch = bridgeClient.currentBridgeBranch,
                        deploymentMode = bridgeClient.currentBridgeDeploymentMode,
                    )
                    if (bridgeClient.supportsServerUpdate &&
                        (serverUpdateState.info == null || serverUpdateState.isAwaitingReconnectAfterRestart)
                    ) {
                        refreshServerUpdateInfo(isReconnect = serverUpdateState.isAwaitingReconnectAfterRestart)
                    }
                    lastKnownAccount = account
                    onAccountIdentityChanged?.invoke(
                        accountId,
                        account.uin,
                        account.nick,
                        activeEndpoint.ifBlank { prefsState.bridgeConfig.serverUrl },
                    )
                    connectionState = ConnectionState.Reachable(0L, "已登录 ${account.nick} (${account.uin})")
                    syncForegroundService()
                    syncEndpointMonitorLoop()
                    if (account.uin > 0L) {
                        scheduleAvatarRefresh(listOf(account.uin))
                    }
                    supportsBridgeStickerSync = bridgeClient.supportsStickerSync
                    supportsBridgeDraftSync = bridgeClient.supportsDraftSync
                    supportsBridgeScheduledMessages = bridgeClient.supportsScheduledMessages
                    supportsBridgeHistorySyncProgress = bridgeClient.supportsHistorySyncProgressCapability
                    supportsBridgeSendMessageDedup = bridgeClient.supportsSendMessageDedupCapability
                    if (prefsState.bridgeStickerSync && supportsBridgeStickerSync) {
                        scheduleStickerSync(300L)
                    }
                    if (prefsState.bridgeDraftSync && supportsBridgeDraftSync) {
                        scheduleDraftReconcile(200L)
                    }
                    if (supportsBridgeScheduledMessages) {
                        refreshScheduledMessages()
                    }
                    refreshContactsFromBridge()
                    refreshSystemRequests()
                    reloadSelectedRoomIfTailAttached()
                    reconcileAmbiguousPendingRoomsOnReconnect()
                    syncAccountConfigFromBridgeIfNeeded(account.uin)
                }

                override fun onSetAllRooms(rooms: List<Room>) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        hasReceivedLiveSnapshot = true
                        isInitialCacheLoading = false
                        val existingById = resolveRoomLookup().roomById
                        val enriched = ArrayList<Room>(rooms.size)
                        for (r in rooms) {
                            val normalized = if (!r.isGroup && (r.mention != MentionType.NONE || r.atMessageId != null)) {
                                r.copy(mention = MentionType.NONE, atMessageId = null)
                            } else {
                                r
                            }
                            enriched.add(enrichRoomMemberCount(normalized, existingById[normalized.roomId]))
                        }
                        val mergedRooms = mergeVirtualAiAssistantRoom(enriched)
                        if (mergedRooms != this@AppStore.rooms) {
                            this@AppStore.rooms = mergedRooms
                            persistRooms(mergedRooms)
                        }
                        val topIds = buildList(26) {
                            selfAccount?.uin?.takeIf { it > 0L }?.let(::add)
                            addAll(topRoomIdsByUtime(enriched, 25))
                        }
                        scheduleAvatarRefresh(topIds)
                        selectedRoomId?.let { rid ->
                            val freshRoom = roomById(rid)
                            val latestLocalTime = messagesByRoom[rid].orEmpty()
                                .lastOrNull { !it.id.startsWith("pending-") }
                                ?.time ?: 0L
                            val win = windowStateFor(rid)
                            if (freshRoom != null &&
                                freshRoom.utime > latestLocalTime &&
                                !win.hasMoreNewer &&
                                !win.isJumping &&
                                !win.isInitialLoading
                            ) {
                                loadInitialMessages(rid)
                            }
                        }
                    },
                )

                override fun onUpdateRoom(room: Room, markRead: Boolean) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.UpdateRoom(room, markRead),
                )

                override fun onSetAllChatGroups(groups: List<ChatGroup>) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        hasReceivedLiveSnapshot = true
                        if (chatGroups != groups) {
                            chatGroups = groups
                            persistChatGroups(groups)
                        }
                    },
                )

                override fun onAddMessage(roomId: Long, message: Message) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.AddMessage(roomId, message),
                )

                override fun onSetMessages(roomId: Long, messages: List<Message>) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        applySetMessages(roomId, messages)
                    },
                )

                override fun onDeleteMessage(messageId: String) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        applyDeleteMessage(messageId)
                    },
                )

                override fun onRemoveMessages(
                    roomId: Long,
                    messageIds: List<String>,
                    replacementMessage: Message?,
                ) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        requestAnimatedRemoveMessages(roomId, messageIds, replacementMessage) {
                            clearPendingSelfRecall(roomId, messageIds)
                            applyRemoveMessages(roomId, messageIds, replacementMessage)
                        }
                    },
                )

                override fun onRenewMessage(roomId: Long, messageId: String, partialObj: JSONObject) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        applyRenewMessage(roomId, messageId, partialObj)
                    },
                )

                override fun onRenewMessageUrl(messageId: String, url: String) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        val normalizedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(url, bridgeClient.currentBaseUrl)
                        var matchedRooms: MutableList<Long>? = null
                        for ((rid, list) in messagesByRoom) {
                            val idx = findMessageIndexExact(rid, list, messageId)
                            if (idx >= 0 && list[idx].files.isNotEmpty()) {
                                (matchedRooms ?: ArrayList<Long>(1).also { matchedRooms = it }).add(rid)
                            }
                        }
                        matchedRooms?.forEach { rid ->
                            applyRenewedUrlToMessage(rid, messageId, normalizedUrl)
                        }
                    },
                )

                override fun onSyncRead(roomId: Long) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        applySyncRead(roomId)
                    },
                )

                override fun onOnlineStateChanged(online: Boolean, offlineReason: String?) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        val cur = sessionState
                        val wasOffline = cur is BridgeSessionState.Connected && !cur.account.online
                        if (cur is BridgeSessionState.Connected) {
                            sessionState = cur.copy(account = cur.account.copy(online = online))
                        }
                        isReLoggingInQq = false
                        if (online) {
                            qqOfflineReason = null
                            if (wasOffline) {
                                emitToast("QQ 已重新上线")
                                reloadSelectedRoomIfTailAttached()
                                if (!supportsBridgeHistorySyncProgress && bridgeClient.isConnected) {
                                    bridgeClient.fetch7DaysHistory()
                                }
                            }
                        } else {
                            val cleanReason = offlineReason?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
                            if (cleanReason != null) {
                                qqOfflineReason = cleanReason
                                emitToast(cleanReason)
                            }
                        }
                        syncForegroundService()
                    },
                )

                override fun onServerNotice(text: String, isError: Boolean) = onMain {
                    val trimmed = text.trim()
                    val isLegacyFetchNotice = trimmed == "开始拉取消息" ||
                        trimmed == "历史消息获取完成" ||
                        trimmed.startsWith("历史消息同步完成") ||
                        FETCH_MESSAGE_NOTICE_REGEX.containsMatchIn(trimmed)
                    if (!isError &&
                        supportsBridgeHistorySyncProgress &&
                        isLegacyFetchNotice &&
                        (activeHistorySyncJob?.isActive == true || activeRoomCloudFetchJobs.isNotEmpty() || isRefreshingRooms)
                    ) {
                        return@onMain
                    }
                    if (shouldShowServerNotice(text, isError, prefsState.showFetchMessageToast)) {
                        emitToast(text)
                    }
                }

                override fun onSendMessageFailed(
                    roomId: Long,
                    fileHash: String?,
                    error: String,
                    clientMsgId: String?,
                ) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        handleSendMessageFailed(roomId, fileHash, error, clientMsgId)
                    },
                )

                override fun onSystemRequestReceived(request: SystemRequest) = onMain {
                    systemRequests = listOf(request) + systemRequests.filterNot { it.flag == request.flag }
                    appContext?.let { ctx ->
                        BridgeNotificationManager.notifySystemRequest(ctx, request, prefsState, accountId)
                    }
                }

                override fun onNotifyEvent(event: BridgeNotifyEvent) = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.NotifyEvent(event),
                )

                override fun onNotifyMessage(title: String, message: String) = onMain {
                    appContext?.let { ctx ->
                        val resolvedTitle = title.ifBlank { ctx.getString(R.string.app_name) }
                        BridgeNotificationManager.notifyServerAlert(ctx, resolvedTitle, message, prefsState)
                    }
                }

                override fun onNotificationCapabilitiesChanged(
                    supportsNotifyMode: Boolean,
                    supportsNotificationSync: Boolean,
                ) = onMain {
                    bridgeNotificationCapabilitiesKnown = true
                    supportsBridgeNotifyMode = supportsNotifyMode
                    supportsBridgeNotificationSync = supportsNotificationSync
                }

                override fun onReconnecting(attempt: Int) = onMain {
                    handleBridgeReconnecting(attempt)
                }

                override fun onAuthFailed(reason: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    sessionState = BridgeSessionState.AuthFailed(reason)
                    syncEndpointMonitorLoop()
                    syncForegroundService()
                    emitToast(reason)
                }

                override fun onConnectionError(reason: String) = onMain {
                    cancelAuthWaitTimeout()
                    cancelLoginSubmitTimeout()
                    stopQrPolling()
                    if (sessionState !is BridgeSessionState.AuthFailed) {
                        sessionState = BridgeSessionState.Error(reason)
                        syncForegroundService()
                    }
                    if (!socketConnectedInAttempt && !serverUpdateTracker.shouldPauseEndpointOptimization) {
                        tryNextEndpoint()
                    }
                }

                override fun onStickerSyncCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeStickerSync = supported
                }

                override fun onDraftSyncCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeDraftSync = supported
                }

                override fun onScheduledMessagesCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeScheduledMessages = supported
                    if (supported) {
                        refreshScheduledMessages()
                    }
                }

                override fun onScheduledMessagesUpdated(event: ScheduledMessagesUpdateEvent) = onMain {
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(scheduledMessagesByRoom, event)
                }

                override fun onAiAssistantSyncCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeAiAssistantSync = supported
                    if (supported) {
                        pullAiAssistantSyncSnapshot()
                    }
                }

                override fun onAiAssistantSyncUpdated(event: AiAssistantSyncEvent) = onMain {
                    applyRemoteAiAssistantSyncEvent(event)
                }

                override fun onAiRuntimeCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeAiRuntime = supported
                    syncAndroidBriefingWorkerSchedule()
                    if (supported) {
                        syncBridgeAiRuntimeOnConnect()
                    }
                }

                override fun onAiWorkspaceCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeAiWorkspace = supported
                    if (supported) {
                        refreshAiWorkspace(silent = true)
                    } else {
                        aiWorkspaceSummary = null
                    }
                }

                override fun onAiWorkspaceUpdated(event: AiWorkspaceUpdateEvent) = onMain {
                    if (event.assistantId == aiAssistantProfile.assistantId) {
                        refreshAiWorkspace(silent = true)
                    }
                }

                override fun onAiWorkspaceTerminalCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeAiWorkspaceTerminal = supported
                    if (supported) {
                        refreshAiWorkspaceTerminal(silent = true)
                    } else {
                        aiWorkspaceTerminalState = null
                    }
                }

                override fun onAiWorkspaceTerminalUpdated(state: AiTerminalState) = onMain {
                    if (state.assistantId == aiAssistantProfile.assistantId) {
                        val prev = aiWorkspaceTerminalState
                        aiWorkspaceTerminalState = state.copy(
                            shell = state.shell.ifBlank { prev?.shell ?: "bash" },
                            availableTools = state.availableTools.ifEmpty { prev?.availableTools.orEmpty() },
                        )
                    }
                }

                override fun onAiConfigUpdated(config: AiConfig) = onMain {
                    val clean = config.sanitized()
                    if (clean != prefsState.aiConfig.sanitized()) {
                        updatePrefs { it.copy(aiConfig = clean) }
                    }
                }

                override fun onAiAssistantRuntimeStateUpdated(state: AiAssistantRuntimeStateSnapshot) = onMain {
                    applyServerAiAssistantRuntimeState(state)
                }

                override fun onAiAssistantNotificationReceived(notification: AiAssistantRuntimeNotification) = onMain {
                    handleServerAiAssistantNotification(notification)
                }

                override fun onAiSummaryStateUpdated(state: AiSummaryRoomState) = onMain {
                    applyServerAiSummaryState(state)
                }

                override fun onAiForwardSummaryStateUpdated(state: AiForwardSummaryState) = onMain {
                    applyServerAiForwardSummaryState(state)
                }

                override fun onAiSearchProgressUpdated(progress: AiServerSearchProgress) = onMain {
                    applyServerAiSearchProgress(progress)
                }

                override fun onHistorySyncCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeHistorySyncProgress = supported
                }

                override fun onSendMessageDedupCapabilityChanged(supported: Boolean) = onMain {
                    supportsBridgeSendMessageDedup = supported
                }

                override fun onHistorySyncProgress(progress: HistorySyncProgress) = onMain {
                    applyHistorySyncProgress(progress)
                }

                override fun onRoomHistoryProgress(progress: RoomHistoryFetchProgress) = onMain {
                    applyRoomHistoryProgress(progress)
                }

                override fun onStickerSyncUpdated(revision: Long) = onMain {
                    if (prefsState.bridgeStickerSync && supportsBridgeStickerSync) {
                        scheduleStickerSync(200L)
                    }
                }

                override fun onDraftSyncUpdated(event: DraftSyncUpdateEvent) = onMain {
                    applyRemoteDraftUpdate(event)
                }

                override fun onVoiceCallCapabilityChanged(supported: Boolean) = onMain {
                    supportsVoiceCall = supported
                    if (supported) {
                        voiceCallController?.refreshStatus()
                        voiceCallController?.refreshGroupStatuses()
                    }
                }

                override fun onVoiceStatusUpdated(status: VoiceSidecarStatus) = onMain {
                    voiceCallController?.updateSidecarStatus(status)
                }

                override fun onVoiceIncomingCall(incoming: VoiceIncomingCall) = onMain {
                    val room = rooms.firstOrNull { it.roomId == incoming.peerUin && !it.isGroup }
                    val resolvedName = room?.roomName?.takeIf { it.isNotBlank() } ?: incoming.peerName
                    voiceCallController?.onIncoming(
                        incoming = incoming,
                        resolvedName = resolvedName,
                        resolvedAvatar = buildQqAvatarUrl(incoming.peerUin),
                    )
                }

                override fun onVoiceStateChanged(event: VoiceStateEvent) = onMain {
                    voiceCallController?.onStateChanged(event)
                }

                override fun onVoiceSignalReceived(signal: VoiceSignalMessage) = onMain {
                    voiceCallController?.onSignal(signal)
                }

                override fun onVoiceGroupStatusesUpdated(statuses: List<VoiceGroupCallStatus>) = onMain {
                    voiceCallController?.onGroupStatusesSync(statuses)
                }

                override fun onVoiceGroupCallStatusUpdated(status: VoiceGroupCallStatus) = onMain {
                    voiceCallController?.onGroupCallStatusUpdated(status)
                }

                override fun onVoiceParticipantsUpdated(event: VoiceParticipantsEvent) = onMain {
                    voiceCallController?.onParticipantsUpdated(event)
                }

                override fun onServerUpdateCapabilityChanged(supported: Boolean) = onMain {
                    handleServerUpdateCapabilityChanged(supported)
                }

                override fun onServerUpdateStatus(info: BridgeServerUpdateInfo) = onMain {
                    handleServerUpdateStatusPush(info)
                }

                override fun onDisconnected() = enqueueOrderedBridgeEvent(
                    QueuedBridgeEvent.Action {
                        cachedCookiesByDomain.clear()
                        groupMembersRefreshedAtMs.clear()
                        groupMembersLoadingRooms.clear()
                        if (loadingGroupMemberRoomIds.isNotEmpty()) {
                            loadingGroupMemberRoomIds = emptySet()
                        }
                        if (groupEssenceIndexByRoom.isNotEmpty()) {
                            groupEssenceIndexByRoom = emptyMap()
                        }
                        groupEssenceLoadingRooms.clear()
                        groupEssenceMutationEpoch.clear()
                        clearAllCloudHistoryFetches()
                        roomLoadedAtMs.clear()
                        selfProfile = null
                        qqOfflineReason = null
                        isReLoggingInQq = false
                        supportsBridgeStickerSync = false
                        supportsBridgeDraftSync = false
                        supportsBridgeScheduledMessages = false
                        supportsBridgeHistorySyncProgress = false
                        supportsBridgeSendMessageDedup = false
                        supportsBridgeAiAssistantSync = false
                        supportsBridgeAiRuntime = false
                        supportsBridgeAiWorkspace = false
                        aiWorkspaceSummary = null
                        supportsBridgeAiWorkspaceTerminal = false
                        aiWorkspaceTerminalState = null
                        scheduledMessagesRefreshJob?.cancel()
                        scheduledMessagesRefreshJob = null
                        stickerSyncDebounceJob?.cancel()
                        stickerSyncDebounceJob = null
                        draftSyncReconcileJob?.cancel()
                        draftSyncReconcileJob = null
                        draftPushJobs.values.forEach { it.cancel() }
                        draftPushJobs.clear()
                        bridgeNotificationCapabilitiesKnown = false
                        supportsBridgeNotifyMode = false
                        supportsBridgeNotificationSync = false
                        stopQrPolling()
                        cancelAuthWaitTimeout()
                        cancelLoginSubmitTimeout()
                        val curManual = manualLoginDialogState
                        manualLoginDialogState = if (curManual?.isSubmitting == true) {
                            curManual.copy(isSubmitting = false, errorMessage = "与 Bifröst 的连接已断开")
                        } else {
                            null
                        }
                        if (sessionState !is BridgeSessionState.AuthFailed) {
                            sessionState = BridgeSessionState.Disconnected
                        }
                        supportsVoiceCall = false
                        initializedVoiceCallController?.onBridgeDisconnected()
                        handleServerUpdateDisconnected()
                        syncEndpointMonitorLoop()
                        syncForegroundService()
                    },
                )
            },
        ).apply {
            messageSanitizer = { msg -> mediaCache?.sanitizeMessage(msg) ?: msg }
        }
    }

    private val bridgeClient: BridgeClient
        get() = bridgeClientLazy.value

    private fun shouldCoalesceOnMainLooper(): Boolean {
        if (closed || mainDispatcher != null) return false
        val h = mainHandler ?: return false
        return Looper.myLooper() != h.looper
    }

    private fun enqueueOrderedBridgeEvent(event: QueuedBridgeEvent) {
        if (closed) return
        if (shouldCoalesceOnMainLooper()) {
            pendingBridgeEvents.add(event)
            if (bridgeEventDrainScheduled.compareAndSet(false, true)) {
                mainHandler?.post { drainPendingBridgeEvents() }
            }
        } else {
            onMain {
                if (pendingBridgeEvents.isNotEmpty()) {
                    drainPendingBridgeEvents()
                }
                processOrderedBridgeEvents(listOf(event))
            }
        }
    }

    internal fun enqueueBridgeEventsForTest(events: List<QueuedBridgeEvent>) {
        events.forEach { pendingBridgeEvents.add(it) }
    }

    internal fun pendingNotifyCountForTest(roomId: Long): Int =
        pendingNotifyByRoom[roomId]?.size ?: 0

    internal fun applyDeleteMessage(messageId: String) {
        if (messageId.isBlank()) return
        val selfUin = currentSelfUin()
        val autoRemoveByRoom = LinkedHashMap<Long, MutableSet<String>>()
        val touchedMessages = mutableListOf<Pair<Long, Message>>()
        var nextMap: LinkedHashMap<Long, List<Message>>? = null
        for ((rid, list) in messagesByRoom) {
            val matchIdx = findDuplicateMessageIndex(rid, list, messageId)
            if (matchIdx < 0) continue
            val target = list[matchIdx]
            if (isSelfAutoRemoveCandidateOnDelete(rid, target, selfUin)) {
                autoRemoveByRoom.getOrPut(rid) { LinkedHashSet() }.add(target.id)
                continue
            }
            if (target.deleted && target.reactions.isEmpty()) continue
            val updatedMsg = target.copy(
                deleted = true,
                reveal = if (target.deleted) target.reveal else false,
                reactions = emptyList(),
            )
            val nextList = ArrayList<Message>(list.size).apply {
                addAll(list)
                set(matchIdx, updatedMsg)
            }
            if (nextMap == null) {
                nextMap = LinkedHashMap(messagesByRoom)
            }
            nextMap[rid] = nextList
            touchedMessages.add(rid to updatedMsg)
        }
        deferredIncomingByRoom.forEach { (rid, buf) ->
            buf.forEach { msg ->
                if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId) &&
                    isSelfAutoRemoveCandidateOnDelete(rid, msg, selfUin)
                ) {
                    autoRemoveByRoom.getOrPut(rid) { LinkedHashSet() }.add(msg.id)
                }
            }
        }
        liveTailCacheByRoom.forEach { (rid, tail) ->
            tail.forEach { msg ->
                if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId) &&
                    isSelfAutoRemoveCandidateOnDelete(rid, msg, selfUin)
                ) {
                    autoRemoveByRoom.getOrPut(rid) { LinkedHashSet() }.add(msg.id)
                }
            }
        }
        if (nextMap != null) {
            messagesByRoom = nextMap
        }
        applyDeletedToBufferedMessages(deferredIncomingByRoom, messageId, autoRemoveByRoom.keys)
        applyDeletedToCachedTail(liveTailCacheByRoom, messageId, autoRemoveByRoom.keys)
        if (autoRemoveByRoom.isEmpty()) {
            removeDeferredMentionById(messageId)
        }
        touchedMessages.forEach { (rid, msg) ->
            bumpReactionMessageEpoch(rid, messageId)
            persistRoomMessages(rid, listOf(msg))
        }
        if (touchedMessages.isNotEmpty() || autoRemoveByRoom.isEmpty()) {
            appContext?.let { BridgeNotificationManager.handleRecalledMessage(it, messageId, accountId) }
        }
        autoRemoveByRoom.forEach { (rid, ids) ->
            autoRemoveSelfRecalledMessages(rid, ids.toList(), requestRemoteDelete = true)
        }
    }

    internal fun applySyncRead(roomId: Long) {
        appContext?.let { BridgeNotificationManager.cancelRoomNotification(it, roomId, accountId) }
        updateSingleRoom(roomId) { room ->
            if (room.unreadCount == 0 && room.mention == MentionType.NONE && room.atMessageId == null) {
                room
            } else {
                room.copy(unreadCount = 0, mention = MentionType.NONE, atMessageId = null)
            }
        }
    }

    internal fun drainPendingBridgeEvents() {
        while (true) {
            bridgeEventDrainScheduled.set(false)
            if (closed) {
                pendingBridgeEvents.clear()
                return
            }
            val drained = ArrayList<QueuedBridgeEvent>()
            while (true) {
                val item = pendingBridgeEvents.poll() ?: break
                drained.add(item)
            }
            if (drained.isEmpty()) return
            processOrderedBridgeEvents(drained)
            if (pendingBridgeEvents.isEmpty() || !bridgeEventDrainScheduled.compareAndSet(false, true)) {
                return
            }
        }
    }

    private fun processOrderedBridgeEvents(events: List<QueuedBridgeEvent>) {
        var i = 0
        val n = events.size
        while (i < n && !closed) {
            when (val ev = events[i]) {
                is QueuedBridgeEvent.UpdateRoom -> {
                    var j = i + 1
                    while (j < n && events[j] is QueuedBridgeEvent.UpdateRoom) {
                        j++
                    }
                    if (j - i == 1) {
                        applyRoomUpdate(ev.room, ev.markRead)
                    } else {
                        applyRoomUpdateBatch(events, i, j)
                    }
                    i = j
                }
                is QueuedBridgeEvent.AddMessage, is QueuedBridgeEvent.NotifyEvent -> {
                    var j = i
                    var addCount = 0
                    while (j < n && (events[j] is QueuedBridgeEvent.AddMessage || events[j] is QueuedBridgeEvent.NotifyEvent)) {
                        if (events[j] is QueuedBridgeEvent.AddMessage) addCount++
                        j++
                    }
                    if (addCount <= 1) {
                        for (k in i until j) {
                            when (val item = events[k]) {
                                is QueuedBridgeEvent.NotifyEvent -> enqueuePendingNotify(item.event)
                                is QueuedBridgeEvent.AddMessage -> handleIncomingMessage(item.roomId, item.message)
                                else -> Unit
                            }
                        }
                    } else {
                        applyAddMessageAndNotifyBatch(events, i, j)
                    }
                    i = j
                }
                is QueuedBridgeEvent.Action -> {
                    ev.run()
                    i++
                }
            }
        }
    }

    private fun applyRoomUpdateBatch(events: List<QueuedBridgeEvent>, startInclusive: Int, endExclusive: Int) {
        hasReceivedLiveSnapshot = true
        val working = ArrayList(rooms)
        val indexById = HashMap<Long, Int>(working.size * 2 + (endExclusive - startInclusive))
        for (i in working.indices) {
            indexById.putIfAbsent(working[i].roomId, i)
        }
        var anyChanged = false
        for (k in startInclusive until endExclusive) {
            val ev = events[k] as QueuedBridgeEvent.UpdateRoom
            val room = ev.room
            val markRead = ev.markRead
            val idx = indexById[room.roomId] ?: -1
            val existing = if (idx >= 0) working[idx] else null
            val normalizedRoom = if (!room.isGroup && (room.mention != MentionType.NONE || room.atMessageId != null)) {
                room.copy(mention = MentionType.NONE, atMessageId = null)
            } else {
                room
            }
            var nextRoom = enrichRoomMemberCount(normalizedRoom, existing)
            if (markRead &&
                appForegroundState &&
                nextRoom.roomId == selectedRoomId &&
                (nextRoom.unreadCount > 0 || nextRoom.mention != MentionType.NONE)
            ) {
                bridgeClient.clearRoomUnread(nextRoom.roomId)
                nextRoom = nextRoom.copy(unreadCount = 0, mention = MentionType.NONE, atMessageId = null)
            }
            if (existing != null && nextRoom == existing) continue
            anyChanged = true
            if (idx >= 0) {
                working[idx] = nextRoom
            } else {
                working.add(0, nextRoom)
                for (i in working.indices) {
                    indexById[working[i].roomId] = i
                }
            }
        }
        if (anyChanged) {
            rooms = working
            persistRooms(working)
        }
    }

    private fun applyAddMessageAndNotifyBatch(events: List<QueuedBridgeEvent>, startInclusive: Int, endExclusive: Int) {
        // Apply burst messages & interleaved notify events in strict FIFO order while coalescing state writes
        var workingMessagesMap: LinkedHashMap<Long, List<Message>>? = null
        var workingRooms: ArrayList<Room>? = null
        var workingRoomIndex: HashMap<Long, Int>? = null
        var persistRoomsNeeded = false
        val persistMessagesByRoom = LinkedHashMap<Long, MutableList<Message>>()
        var latestSelectedReadId: String? = null

        for (k in startInclusive until endExclusive) {
            when (val item = events[k]) {
                is QueuedBridgeEvent.NotifyEvent -> {
                    enqueuePendingNotify(item.event)
                }
                is QueuedBridgeEvent.AddMessage -> {
                    val roomId = item.roomId
                    val message = item.message
                    val curWin = windowStateFor(roomId)
                    val existing = (workingMessagesMap?.get(roomId) ?: messagesByRoom[roomId]).orEmpty()
                    val deferred = deferredIncomingByRoom[roomId].orEmpty()
                    val cachedTail = liveTailCacheByRoom[roomId].orEmpty()
                    val existingIdx = findDuplicateMessageIndex(roomId, existing, message.id)
                    val existingMatch = if (existingIdx >= 0) existing[existingIdx] else null
                    val isNewInWindow = existingMatch == null
                    val isNewInDeferred = deferred.none { MessageIdMatcher.isDuplicateMessageId(it.id, message.id) }
                    val isNewInTail = cachedTail.none { MessageIdMatcher.isDuplicateMessageId(it.id, message.id) }
                    val isNew = if (curWin.hasMoreNewer) (isNewInDeferred && isNewInTail) else isNewInWindow

                    var displayMsg = message
                    if (curWin.hasMoreNewer) {
                        if (isNewInDeferred && isNewInTail) {
                            val buf = deferredIncomingByRoom.getOrPut(roomId) { mutableListOf() }
                            buf.add(message)
                            if (buf.size > MAX_DEFERRED_INCOMING_PER_ROOM) {
                                buf.removeAt(0)
                            }
                            if (liveTailCacheByRoom.containsKey(roomId)) {
                                val nextTail = reconcileIncomingMessage(
                                    roomId = roomId,
                                    existing = cachedTail,
                                    message = message,
                                    knownNotInExisting = isNewInTail,
                                )
                                liveTailCacheByRoom[roomId] = nextTail
                                displayMsg = nextTail.lastOrNull { it.id == message.id } ?: message
                            }
                            if (!message.isSelf && !message.system && !message.deleted) {
                                updateWindow(roomId) { it.copy(deferredIncomingCount = it.deferredIncomingCount + 1) }
                            }
                            recordDeferredMentionIfNeeded(roomId, message)
                        }
                        persistMessagesByRoom.getOrPut(roomId) { ArrayList() }.add(displayMsg)
                    } else if (isNewInWindow) {
                        val reconciled = reconcileIncomingMessage(
                            roomId = roomId,
                            existing = existing,
                            message = message,
                            knownNotInExisting = true,
                        )
                        val nextList = trimLiveRoomMessages(roomId = roomId, list = reconciled)
                        val map = workingMessagesMap ?: LinkedHashMap(messagesByRoom).also { workingMessagesMap = it }
                        map[roomId] = nextList
                        val persisted = nextList.lastOrNull { it.id == message.id } ?: message
                        recordAppendedMessageIndex(roomId, existing, nextList, persisted)
                        displayMsg = persisted
                        persistMessagesByRoom.getOrPut(roomId) { ArrayList() }.add(persisted)
                    } else if (existingMatch.id != message.id) {
                        if (MessageWindowReducer.chooseCanonicalDuplicate(existingMatch, message) === message) {
                            val nextList = trimLiveRoomMessages(roomId, MessageWindowReducer.sortAndDedupe(existing + message))
                            val map = workingMessagesMap ?: LinkedHashMap(messagesByRoom).also { workingMessagesMap = it }
                            map[roomId] = nextList
                            roomMessagesIndexCache.remove(roomId)
                            val persisted = nextList.lastOrNull { it.id == message.id } ?: message
                            aliasUpdatedMessageMediaCache(roomId, existingMatch, persisted)
                            displayMsg = persisted
                            persistMessagesByRoom.getOrPut(roomId) { ArrayList() }.add(persisted)
                        }
                    }

                    if (isNew) {
                        val rIdx = workingRoomIndex?.get(roomId) ?: roomIndexOf(roomId)
                        if (rIdx >= 0) {
                            val currentRoom = if (workingRooms != null) workingRooms[rIdx] else rooms[rIdx]
                            if (displayMsg.time >= currentRoom.utime) {
                                val nextRoom = buildUpdatedRoomPreviewForIncoming(currentRoom, displayMsg)
                                if (nextRoom != currentRoom) {
                                    if (workingRooms == null) {
                                        workingRooms = ArrayList(rooms)
                                        workingRoomIndex = HashMap(resolveRoomLookup().indexById)
                                    }
                                    workingRooms[rIdx] = nextRoom
                                    persistRoomsNeeded = true
                                }
                            }
                        }
                        val roomObj = if (workingRooms != null && rIdx >= 0) workingRooms[rIdx] else roomById(roomId)
                        dispatchIncomingNotification(roomId, message, roomObj)
                    }
                    handleIncomingEssenceNoticeIfNeeded(roomId, message)
                    if (appForegroundState && roomId == selectedRoomId && !curWin.hasMoreNewer && message.id.isNotBlank()) {
                        latestSelectedReadId = message.id
                    }
                }
                else -> Unit
            }
        }

        if (workingMessagesMap != null) {
            messagesByRoom = workingMessagesMap
        }
        if (workingRooms != null && persistRoomsNeeded) {
            rooms = workingRooms
            persistRooms(workingRooms)
        }
        for ((rid, list) in persistMessagesByRoom) {
            persistRoomMessages(rid, list)
        }
        if (latestSelectedReadId != null) {
            bridgeClient.reportRead(latestSelectedReadId)
        }
    }

    internal fun handleIncomingMessage(roomId: Long, message: Message) {
        val curWin = windowStateFor(roomId)
        val existing = messagesByRoom[roomId].orEmpty()
        val deferred = deferredIncomingByRoom[roomId].orEmpty()
        val cachedTail = liveTailCacheByRoom[roomId].orEmpty()
        val existingIdx = findDuplicateMessageIndex(roomId, existing, message.id)
        val existingMatch = if (existingIdx >= 0) existing[existingIdx] else null
        val isNewInWindow = existingMatch == null
        val isNewInDeferred = deferred.none { MessageIdMatcher.isDuplicateMessageId(it.id, message.id) }
        val isNewInTail = cachedTail.none { MessageIdMatcher.isDuplicateMessageId(it.id, message.id) }
        val isNew = if (curWin.hasMoreNewer) (isNewInDeferred && isNewInTail) else isNewInWindow

        var displayMsg = message
        if (curWin.hasMoreNewer) {
            if (isNewInDeferred && isNewInTail) {
                val buf = deferredIncomingByRoom.getOrPut(roomId) { mutableListOf() }
                buf.add(message)
                if (buf.size > MAX_DEFERRED_INCOMING_PER_ROOM) {
                    buf.removeAt(0)
                }
                if (liveTailCacheByRoom.containsKey(roomId)) {
                    val nextTail = reconcileIncomingMessage(
                        roomId = roomId,
                        existing = cachedTail,
                        message = message,
                        knownNotInExisting = isNewInTail,
                    )
                    liveTailCacheByRoom[roomId] = nextTail
                    displayMsg = nextTail.lastOrNull { it.id == message.id } ?: message
                }
                if (!message.isSelf && !message.system && !message.deleted) {
                    updateWindow(roomId) { it.copy(deferredIncomingCount = it.deferredIncomingCount + 1) }
                }
                recordDeferredMentionIfNeeded(roomId, message)
            }
            persistRoomMessages(roomId, listOf(displayMsg))
        } else if (isNewInWindow) {
            val nextList = trimLiveRoomMessages(
                roomId = roomId,
                list = reconcileIncomingMessage(
                    roomId = roomId,
                    existing = existing,
                    message = message,
                    knownNotInExisting = true,
                ),
            )
            messagesByRoom = messagesByRoom + (roomId to nextList)
            val persisted = nextList.lastOrNull { it.id == message.id } ?: message
            recordAppendedMessageIndex(roomId, existing, nextList, persisted)
            displayMsg = persisted
            persistRoomMessages(roomId, listOf(persisted))
        } else if (existingMatch.id != message.id) {
            if (MessageWindowReducer.chooseCanonicalDuplicate(existingMatch, message) === message) {
                val nextList = trimLiveRoomMessages(roomId, MessageWindowReducer.sortAndDedupe(existing + message))
                messagesByRoom = messagesByRoom + (roomId to nextList)
                roomMessagesIndexCache.remove(roomId)
                val persisted = nextList.lastOrNull { it.id == message.id } ?: message
                aliasUpdatedMessageMediaCache(roomId, existingMatch, persisted)
                displayMsg = persisted
                persistRoomMessages(roomId, listOf(persisted))
            }
        }

        if (isNew) {
            updateSingleRoom(roomId) { currentRoom ->
                if (displayMsg.time >= currentRoom.utime) {
                    buildUpdatedRoomPreviewForIncoming(currentRoom, displayMsg)
                } else {
                    currentRoom
                }
            }
            dispatchIncomingNotification(roomId, message, roomById(roomId))
        }
        handleIncomingEssenceNoticeIfNeeded(roomId, message)
        if (appForegroundState && roomId == selectedRoomId && !curWin.hasMoreNewer && message.id.isNotBlank()) {
            bridgeClient.reportRead(message.id)
        }
    }

    private fun buildUpdatedRoomPreviewForIncoming(currentRoom: Room, displayMsg: Message): Room {
        val preview = MessageFormatter.toPlainPreviewText(displayMsg.content, displayMsg.code, isMarkdown = displayMsg.isMarkdown)
            .ifBlank {
                val first = displayMsg.files.firstOrNull()
                when {
                    first?.isImage == true -> MessageFormatter.formatImageFilesPreview(displayMsg.files.filter { it.isImage })
                    first?.isVideo == true -> "[视频]"
                    first?.isAudio == true -> "[语音]"
                    first != null -> "[文件] ${first.name.orEmpty()}".trim()
                    else -> ""
                }
            }
        return currentRoom.copy(
            utime = maxOf(currentRoom.utime, displayMsg.time),
            lastMessage = currentRoom.lastMessage.copy(
                content = preview,
                timestamp = displayMsg.timestamp.take(5).ifBlank { currentRoom.lastMessage.timestamp },
                username = when {
                    displayMsg.system -> ""
                    displayMsg.isSelf -> "您"
                    else -> MessageFormatter.localizeLastMessageUsername(displayMsg.username)
                },
                userId = displayMsg.senderId.takeIf { it != 0L },
            ),
        )
    }

    private fun dispatchIncomingNotification(roomId: Long, message: Message, roomObj: Room?) {
        val pendingNotify = consumePendingNotify(roomId)
        val effectiveMention = if (roomId < 0L) {
            pendingNotify?.mention?.takeIf { it != MentionType.NONE } ?: message.mention
        } else {
            MentionType.NONE
        }
        val effectivePriority = pendingNotify?.priority ?: roomObj?.priority
        val effectiveNotifyMode = pendingNotify?.notifyMode ?: roomObj?.effectiveNotifyMode
        val viewingSameRoom = appForegroundState && selectedRoomId == roomId
        appContext?.let { ctx ->
            BridgeNotificationManager.notifyIncomingMessage(
                context = ctx,
                room = roomObj,
                message = message,
                prefs = prefsState,
                isForegroundViewingRoom = viewingSameRoom,
                messageMention = effectiveMention,
                effectivePriority = effectivePriority,
                effectiveNotifyMode = effectiveNotifyMode,
                isAppForeground = appForegroundState,
                selfName = selfAccount?.nick?.ifBlank { "我" } ?: "我",
                selfUin = selfAccount?.uin ?: 0L,
                notificationMode = effectiveNotificationMode,
                accountId = accountId,
            )
        }
    }

    private fun handleIncomingEssenceNoticeIfNeeded(roomId: Long, message: Message) {
        if (roomId < 0L && message.system && message.id.trim().startsWith("essence-", ignoreCase = true)) {
            val notice = GroupManagementPolicy.parseEssenceNoticeMessage(message)
            if (notice != null) {
                groupEssenceMutationEpoch[roomId] = (groupEssenceMutationEpoch[roomId] ?: 0L) + 1L
                groupEssenceIndexByRoom = groupEssenceIndexByRoom + (
                    roomId to GroupManagementPolicy.applyEssenceMutation(
                        existing = groupEssenceIndexByRoom[roomId],
                        roomId = roomId,
                        messageId = "",
                        isSet = notice.isSet,
                        msgSeq = notice.msgSeq,
                    )
                )
            } else if (groupEssenceIndexByRoom.containsKey(roomId)) {
                ensureGroupEssenceIndexLoaded(roomId, force = true)
            }
        }
    }

    fun connectIfConfigured() {
        if (manuallyDisconnected ||
            bridgeClient.isConnected ||
            sessionState is BridgeSessionState.Connecting ||
            sessionState is BridgeSessionState.Authenticating
        ) {
            return
        }
        val cfg = prefsState.bridgeConfig
        if (cfg.serverUrl.isNotBlank() && Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey)) {
            connectBridge()
        }
    }

    fun syncRoomsAndHistory() {
        if (isRefreshingRooms) return
        val cfg = prefsState.bridgeConfig
        if (cfg.privateKey.isBlank()) {
            emitToast("请先配置 Bifröst 连接信息")
            return
        }
        if (!bridgeClient.isConnected) {
            connectBridge()
            emitToast("正在重连 Bifröst 并同步会话…")
            return
        }
        isRefreshingRooms = true
        suppressHistorySyncProgressUntilInactive = false
        isStoppingHistorySync = false
        historySyncCancelTimeoutJob?.cancel()
        historySyncCancelTimeoutJob = null
        refreshContactsFromBridge()
        val activeRoomId = selectedRoomId
        activeRoomId?.let { rid ->
            val win = windowStateFor(rid)
            if (!win.hasMoreNewer && !win.isJumping) {
                loadInitialMessages(rid)
            }
        }
        val roomIdsToRefresh = (
            listOfNotNull(activeRoomId) +
                rooms.sortedWith(compareByDescending<Room> { it.isPinned }.thenByDescending { it.utime })
                    .take(15)
                    .map { it.roomId }
            ).distinct()
        val useProgressSync = supportsBridgeHistorySyncProgress
        if (useProgressSync) {
            activeHistorySyncJob?.cancel()
            activeHistorySyncJob = ioScope.launch {
                val startedAt = System.currentTimeMillis()
                try {
                    val syncRes = bridgeClient.fetch7DaysHistoryWithAck(
                        priorityRoomId = activeRoomId,
                        reason = "manual",
                    )
                    val remaining = 350L - (System.currentTimeMillis() - startedAt)
                    if (remaining > 0L) delay(remaining)
                    onMain {
                        historySyncCancelTimeoutJob?.cancel()
                        historySyncCancelTimeoutJob = null
                        isStoppingHistorySync = false
                        suppressHistorySyncProgressUntilInactive = false
                        isRefreshingRooms = false
                        historySyncProgress = null
                        syncRes.onSuccess { ack ->
                            if (!ack.ok) {
                                val errText = ack.error?.takeIf { it.isNotBlank() }
                                emitToast(errText ?: "同步历史消息失败")
                            } else if (ack.stopped) {
                                if (ack.syncedMessages > 0 || ack.updatedRooms > 0) {
                                    reloadSelectedRoomIfTailAttached()
                                }
                                emitToast(
                                    if (ack.syncedMessages > 0) {
                                        "已停止同步历史，已保存 ${ack.syncedMessages} 条新消息"
                                    } else {
                                        "已停止同步历史"
                                    },
                                )
                            } else {
                                if (ack.syncedMessages > 0) {
                                    reloadSelectedRoomIfTailAttached()
                                    emitToast("同步完成：更新 ${ack.updatedRooms} 个会话，新增 ${ack.syncedMessages} 条消息")
                                } else if (ack.updatedRooms > 0) {
                                    reloadSelectedRoomIfTailAttached()
                                    emitToast("刷新完成，已同步会话未读状态")
                                } else {
                                    emitToast("刷新完成，近期会话已是最新")
                                }
                            }
                        }.onFailure { err ->
                            emitToast(err.message ?: "同步近期历史消息失败")
                        }
                    }
                } finally {
                    onMain {
                        historySyncCancelTimeoutJob?.cancel()
                        historySyncCancelTimeoutJob = null
                        if (isStoppingHistorySync) isStoppingHistorySync = false
                        if (isRefreshingRooms) isRefreshingRooms = false
                        if (historySyncProgress?.active == true) historySyncProgress = null
                    }
                }
            }
            return
        }

        bridgeClient.fetch7DaysHistory()
        ioScope.launch {
            val startedAt = System.currentTimeMillis()
            try {
                if (roomIdsToRefresh.isNotEmpty()) {
                    val sem = Semaphore(4)
                    val refreshedList = coroutineScope {
                        roomIdsToRefresh.map { rid ->
                            async {
                                sem.withPermit {
                                    bridgeClient.fetchRoom(rid)
                                }
                            }
                        }.mapNotNull { it.await() }
                    }
                    val refreshed = refreshedList
                        .filter { it.roomId != 0L }
                        .associateBy { it.roomId }
                    if (refreshed.isNotEmpty()) {
                        onMain {
                            val updatedRooms = rooms.map { existing ->
                                val fresh = refreshed[existing.roomId] ?: return@map existing
                                enrichRoomMemberCount(fresh, existing)
                            }
                            rooms = updatedRooms
                            persistRooms(updatedRooms)
                        }
                    }
                }
                val remaining = 500L - (System.currentTimeMillis() - startedAt)
                if (remaining > 0L) delay(remaining)
                onMain {
                    emitToast("已请求同步近期会话与历史消息")
                }
            } finally {
                onMain { isRefreshingRooms = false }
            }
        }
    }

    fun connectBridge() {
        val cfg = prefsState.bridgeConfig
        val cleanKey = Ed25519Auth.normalizePrivateKeyHex(cfg.privateKey)
        if (cleanKey.isBlank()) {
            emitToast("请先在设置中配置 Ed25519 私钥")
            return
        }
        if (!Ed25519Auth.isValidPrivateKeyHex(cleanKey)) {
            val reason = "Ed25519 私钥格式无效（需要 64 位 Hex）"
            sessionState = BridgeSessionState.AuthFailed(reason)
            syncForegroundService()
            emitToast(reason)
            return
        }
        manuallyDisconnected = false
        endpointConnectJob?.cancel()
        endpointReevaluateJob?.cancel()
        endpointReevaluateJob = null
        val endpoints = cfg.serverUrls
        if (endpoints.size <= 1) {
            fallbackEndpoints = emptyList()
            isProbingEndpoints = false
            startEndpointConnect(endpoints.first())
            syncEndpointMonitorLoop()
            syncForegroundService()
            return
        }
        val pinned = cfg.pinnedServerUrl.trim().takeIf { it.isNotEmpty() && it in endpoints }
        if (pinned != null) {
            val ordered = BridgeEndpointPolicy.order(endpoints, endpointLatencies, endpointUnreachable, pinned)
            fallbackEndpoints = ordered.drop(1)
            startEndpointConnect(pinned)
            syncEndpointMonitorLoop()
            syncForegroundService()
            val probeTargets = filterEndpointsForSilentProbe(endpoints)
            if (probeTargets.isNotEmpty()) {
                ioScope.launch { probeBridgeEndpoints(probeTargets) }
            }
            return
        }
        val probeTargets = filterEndpointsForSilentProbe(endpoints).ifEmpty { endpoints }
        bridgeClient.disconnect()
        sessionState = BridgeSessionState.Connecting
        isProbingEndpoints = true
        syncEndpointMonitorLoop()
        syncForegroundService()
        val seq = ++endpointProbeSeq
        endpointConnectJob = ioScope.launch {
            val ordered = probeEndpoints(probeTargets)
            onMain {
                if (seq == endpointProbeSeq) isProbingEndpoints = false
                if (manuallyDisconnected) return@onMain
                fallbackEndpoints = ordered.drop(1)
                startEndpointConnect(ordered.firstOrNull() ?: return@onMain)
                syncEndpointMonitorLoop()
                syncForegroundService()
            }
        }
    }

    private fun isEndpointSocketConnected(): Boolean = bridgeConnectedOverrideForTest ?: bridgeClient.isConnected

    private suspend fun pingAllEndpoints(endpoints: List<String>): Map<String, BridgePingResult> =
        endpointProbeOverride?.invoke(endpoints) ?: healthClient.pingAll(endpoints)

    private fun filterEndpointsForSilentProbe(endpoints: List<String>): List<String> {
        if (endpointProbeOverride != null) return endpoints
        val ctx = appContext ?: return endpoints
        return filterEndpointsWithLocalNetworkPermission(ctx, endpoints)
    }

    private fun hasActiveVoiceCall(): Boolean {
        if (!voiceCallControllerLazy.isInitialized()) return false
        val phase = voiceCallControllerLazy.value?.state?.value?.phase ?: return false
        return phase == VoiceCallPhase.DIALING ||
            phase == VoiceCallPhase.RINGING ||
            phase == VoiceCallPhase.CONNECTING ||
            phase == VoiceCallPhase.ACTIVE
    }

    private fun canSafelyOptimizeLiveEndpoint(force: Boolean): Boolean {
        if (serverUpdateTracker.shouldPauseEndpointOptimization) return false
        if (hasActiveVoiceCall()) return false
        if (sessionState is BridgeSessionState.NeedSetup || showLoginDialog || manualLoginDialogState != null) {
            return false
        }
        if (!force && (pendingOutgoingMeta.isNotEmpty() || isSyncingStickers || isRefreshingRooms)) {
            return false
        }
        return true
    }

    private fun shouldRunEndpointMonitor(): Boolean {
        val cfg = prefsState.bridgeConfig
        return !closed &&
            !manuallyDisconnected &&
            cfg.autoSelectEndpoint &&
            cfg.serverUrls.size > 1 &&
            Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey) &&
            sessionState !is BridgeSessionState.AuthFailed &&
            (isEndpointSocketConnected() || sessionState is BridgeSessionState.Connected)
    }

    private fun syncEndpointMonitorLoop() {
        if (!shouldRunEndpointMonitor()) {
            endpointMonitorJob?.cancel()
            endpointMonitorJob = null
            endpointMonitorIntervalMs = 0L
            return
        }
        val intervalMs = if (appForegroundState) {
            endpointMonitorForegroundIntervalMs
        } else {
            endpointMonitorBackgroundIntervalMs
        }.coerceAtLeast(10L)
        if (endpointMonitorJob?.isActive == true && endpointMonitorIntervalMs == intervalMs) return
        endpointMonitorJob?.cancel()
        endpointMonitorIntervalMs = intervalMs
        endpointMonitorJob = ioScope.launch {
            while (isActive) {
                delay(intervalMs)
                if (!shouldRunEndpointMonitor()) break
                reevaluateBridgeEndpoint(force = false, aggressive = false)
            }
        }
    }

    private fun scheduleAutoEndpointEvaluation(force: Boolean, aggressive: Boolean) {
        val cfg = prefsState.bridgeConfig
        if (closed ||
            manuallyDisconnected ||
            serverUpdateTracker.shouldPauseEndpointOptimization ||
            !cfg.autoSelectEndpoint ||
            cfg.serverUrls.size <= 1 ||
            !Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey) ||
            sessionState is BridgeSessionState.AuthFailed
        ) {
            return
        }
        if (!force) {
            if (isProbingEndpoints || endpointReevaluateJob?.isActive == true) return
            if (endpointClockMs() - lastEndpointProbeAtMs < ENDPOINT_PROBE_MIN_INTERVAL_MS) return
        } else {
            endpointReevaluateJob?.cancel()
        }
        endpointReevaluateJob = ioScope.launch {
            reevaluateBridgeEndpoint(force = force, aggressive = aggressive)
        }
    }

    /** 静默重测所有可探测候选地址，在不断开当前连接的前提下按策略择优切换。 */
    internal suspend fun reevaluateBridgeEndpoint(
        force: Boolean = false,
        aggressive: Boolean = false,
    ): Boolean {
        val cfg = prefsState.bridgeConfig
        if (closed ||
            manuallyDisconnected ||
            serverUpdateTracker.shouldPauseEndpointOptimization ||
            !cfg.autoSelectEndpoint ||
            cfg.serverUrls.size <= 1 ||
            !Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey) ||
            sessionState is BridgeSessionState.AuthFailed
        ) {
            return false
        }
        val probeTargets = filterEndpointsForSilentProbe(cfg.serverUrls)
        if (probeTargets.size < 2) return false
        val currentActive = activeEndpoint.trim()
        val currentNorm = BridgeEndpointPolicy.normalizeUrl(currentActive)
        val activeProbed = currentActive.isEmpty() || probeTargets.any { ep ->
            ep.trim() == currentActive || (currentNorm != null && BridgeEndpointPolicy.normalizeUrl(ep) == currentNorm)
        }
        if (!activeProbed) return false

        val seq = ++endpointProbeSeq
        lastEndpointProbeAtMs = endpointClockMs()
        val results = pingAllEndpoints(probeTargets)
        val probedLatencies = results.filterValues { it.ok }.mapValues { it.value.latencyMs }
        val probedUnreachable = results.filterValues { !it.ok }.keys
        val switched = CompletableDeferred<Boolean>()
        onMain {
            val done = runCatching {
                val liveCfg = prefsState.bridgeConfig
                if (closed ||
                    manuallyDisconnected ||
                    serverUpdateTracker.shouldPauseEndpointOptimization ||
                    seq != endpointProbeSeq ||
                    !liveCfg.autoSelectEndpoint ||
                    liveCfg.serverUrls != cfg.serverUrls ||
                    sessionState is BridgeSessionState.AuthFailed
                ) {
                    return@runCatching false
                }
                val probedSet = probeTargets.toSet()
                val nextLatencies = endpointLatencies
                    .filterKeys { it in liveCfg.serverUrls && it !in probedSet } + probedLatencies
                val nextUnreachable = endpointUnreachable
                    .filterTo(mutableSetOf()) { it in liveCfg.serverUrls && it !in probedSet }
                nextUnreachable.addAll(probedUnreachable)
                endpointLatencies = nextLatencies
                endpointUnreachable = nextUnreachable
                lastEndpointProbeAtMs = endpointClockMs()
                val ordered = BridgeEndpointPolicy.order(probeTargets, nextLatencies, nextUnreachable, pinned = "")
                maybeApplyAutoSwitch(
                    endpoints = probeTargets,
                    latencies = nextLatencies,
                    unreachable = nextUnreachable,
                    ordered = ordered,
                    force = force,
                    aggressive = aggressive,
                )
            }.getOrDefault(false)
            switched.complete(done)
        }
        return switched.await()
    }

    private fun maybeApplyAutoSwitch(
        endpoints: List<String>,
        latencies: Map<String, Long>,
        unreachable: Set<String>,
        ordered: List<String>,
        force: Boolean,
        aggressive: Boolean,
    ): Boolean {
        val cfg = prefsState.bridgeConfig
        if (serverUpdateTracker.shouldPauseEndpointOptimization) return false
        val target = BridgeEndpointPolicy.selectAutoSwitchTarget(
            endpoints = endpoints,
            activeEndpoint = activeEndpoint,
            latencies = latencies,
            unreachable = unreachable,
            pinned = cfg.pinnedServerUrl,
            aggressive = aggressive,
        ) ?: return false
        val current = activeEndpoint.trim()
        val currentNorm = BridgeEndpointPolicy.normalizeUrl(current)
        val currentLatency = latencies[current] ?: currentNorm?.let { latencies[it] }
        val currentInEndpoints = current.isNotEmpty() && endpoints.any { ep ->
            ep.trim() == current || (currentNorm != null && BridgeEndpointPolicy.normalizeUrl(ep) == currentNorm)
        }
        val currentUnreachable = current.isEmpty() ||
            !currentInEndpoints ||
            current in unreachable ||
            (currentNorm != null && currentNorm in unreachable) ||
            currentLatency == null
        if (!currentUnreachable) {
            if (!canSafelyOptimizeLiveEndpoint(force)) return false
            if (!force && endpointClockMs() - lastAutoEndpointSwitchAtMs < AUTO_SWITCH_COOLDOWN_MS) {
                return false
            }
        } else if (hasActiveVoiceCall() && isEndpointSocketConnected()) {
            return false
        }
        endpointConnectJob?.cancel()
        endpointConnectJob = null
        fallbackEndpoints = ordered.filter { it != target }
        lastAutoEndpointSwitchAtMs = endpointClockMs()
        startEndpointConnect(target)
        syncEndpointMonitorLoop()
        syncForegroundService()
        return true
    }

    private fun startEndpointConnect(url: String) {
        socketConnectedInAttempt = false
        activeEndpoint = url
        val testHandler = endpointConnectHandlerForTest
        if (testHandler != null) {
            testHandler(url)
        } else {
            bridgeClient.connect(url, Ed25519Auth.normalizePrivateKeyHex(prefsState.bridgeConfig.privateKey))
        }
    }

    /** 当前地址连不通时切到下一个候选地址。 */
    private fun tryNextEndpoint() {
        if (manuallyDisconnected || closed) return
        val next = fallbackEndpoints.firstOrNull() ?: return
        fallbackEndpoints = fallbackEndpoints.drop(1)
        if (activeEndpoint.isNotBlank()) {
            endpointUnreachable = endpointUnreachable + activeEndpoint
        }
        startEndpointConnect(next)
        syncForegroundService()
    }

    /** 候选地址都试过一轮后重新测速挑选。 */
    private fun restartEndpointSelection() {
        if (manuallyDisconnected || closed) return
        if (prefsState.bridgeConfig.serverUrls.size <= 1) return
        connectBridge()
    }

    /** 探测候选地址并返回连接顺序。 */
    private suspend fun probeEndpoints(endpoints: List<String>): List<String> {
        val pinned = prefsState.bridgeConfig.pinnedServerUrl
        val results = pingAllEndpoints(endpoints)
        val latencies = results.filterValues { it.ok }.mapValues { it.value.latencyMs }
        val unreachable = results.filterValues { !it.ok }.keys
        onMain {
            endpointLatencies = latencies
            endpointUnreachable = unreachable
            lastEndpointProbeAtMs = endpointClockMs()
        }
        return BridgeEndpointPolicy.order(endpoints, latencies, unreachable, pinned)
    }

    /** 探测全部候选地址的延迟。 */
    suspend fun probeBridgeEndpoints(urls: List<String> = prefsState.bridgeConfig.serverUrls) {
        if (isProbingEndpoints) return
        val endpoints = filterEndpointsForSilentProbe(
            urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        )
        if (endpoints.isEmpty()) return
        isProbingEndpoints = true
        val seq = ++endpointProbeSeq
        try {
            probeEndpoints(endpoints)
        } finally {
            onMain { if (seq == endpointProbeSeq) isProbingEndpoints = false }
        }
    }

    /** 手动指定连接地址；传空串表示恢复自动挑选。 */
    fun selectBridgeEndpoint(url: String) {
        val cfg = prefsState.bridgeConfig
        val pinned = url.trim().takeIf { it.isNotEmpty() && it in cfg.serverUrls }.orEmpty()
        val canConnect = !manuallyDisconnected &&
            sessionState !is BridgeSessionState.AuthFailed &&
            Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey)
        if (pinned == cfg.pinnedServerUrl) {
            if (pinned.isEmpty() && canConnect && cfg.serverUrls.size > 1) {
                if (isEndpointSocketConnected()) {
                    scheduleAutoEndpointEvaluation(force = true, aggressive = true)
                } else {
                    connectBridge()
                }
            }
            return
        }
        updatePrefs { it.copy(bridgeConfig = it.bridgeConfig.copy(pinnedServerUrl = pinned)) }
        syncEndpointMonitorLoop()
        if (canConnect) {
            connectBridge()
        }
    }

    fun disconnectBridge() {
        manuallyDisconnected = true
        endpointConnectJob?.cancel()
        endpointConnectJob = null
        endpointReevaluateJob?.cancel()
        endpointReevaluateJob = null
        endpointMonitorJob?.cancel()
        endpointMonitorJob = null
        endpointMonitorIntervalMs = 0L
        endpointProbeSeq++
        isProbingEndpoints = false
        fallbackEndpoints = emptyList()
        activeEndpoint = ""
        cachedCookiesByDomain.clear()
        groupMembersRefreshedAtMs.clear()
        groupMembersLoadingRooms.clear()
        loadingGroupMemberRoomIds = emptySet()
        groupEssenceIndexByRoom = emptyMap()
        groupEssenceLoadingRooms.clear()
        groupEssenceMutationEpoch.clear()
        stopQrPolling()
        cancelAuthWaitTimeout()
        cancelLoginSubmitTimeout()
        bridgeDisableIdLogin = null
        clearAllPendingNotifies()
        clearAllCloudHistoryFetches()
        pendingSendJobs.values.forEach { it.cancel() }
        pendingSendJobs.clear()
        pendingTimeoutJobs.values.forEach { it.cancel() }
        pendingTimeoutJobs.clear()
        outgoingSendTracker.clear()
        supportsBridgeScheduledMessages = false
        scheduledMessagesRefreshJob?.cancel()
        scheduledMessagesRefreshJob = null
        scheduledMessagesByRoom = emptyMap()
        supportsBridgeHistorySyncProgress = false
        resetServerUpdateState()
        bridgeClient.disconnect()
        sessionState = BridgeSessionState.Disconnected
        lastKnownAccount = null
        lastKnownSetupForm = null
        manualLoginDialogState = null
        selfProfile = null
        qqOfflineReason = null
        isReLoggingInQq = false
        showLoginDialog = false
        syncForegroundService()
    }

    internal fun handleBridgeReconnecting(attempt: Int) {
        if (sessionState !is BridgeSessionState.Connected && sessionState !is BridgeSessionState.AuthFailed) {
            sessionState = BridgeSessionState.Connecting
            syncForegroundService()
        }
        if (serverUpdateTracker.shouldPauseEndpointOptimization) {
            return
        }
        if (attempt >= FALLBACK_RECONNECT_ATTEMPTS) {
            if (fallbackEndpoints.isNotEmpty()) {
                tryNextEndpoint()
            } else {
                restartEndpointSelection()
            }
        }
    }

    internal fun handleServerUpdateCapabilityChanged(supported: Boolean) {
        val prevAwaiting = serverUpdateTracker.state.isAwaitingReconnectAfterRestart
        val next = serverUpdateTracker.onCapabilityChanged(supported)
        if (!supported) {
            stopServerUpdateReconnectTicker()
            if (prevAwaiting && next.lastActionNotice.isNotBlank()) {
                emitToast(next.lastActionNotice)
            }
        } else {
            refreshServerUpdateInfo(isReconnect = true)
        }
    }

    internal fun handleServerUpdateStatusPush(info: BridgeServerUpdateInfo) {
        val prevNotice = serverUpdateTracker.state.lastActionNotice
        val next = serverUpdateTracker.onServerPushStatus(info)
        if (!next.isAwaitingReconnectAfterRestart) {
            stopServerUpdateReconnectTicker()
        }
        if (next.lastActionNotice.isNotBlank() && next.lastActionNotice != prevNotice) {
            emitToast(next.lastActionNotice)
        }
    }

    internal fun handleServerUpdateDisconnected() {
        serverUpdateFetchJob?.cancel()
        serverUpdateFetchJob = null
        serverUpdateFetchIsReconnect = false
        serverUpdateCheckJob?.cancel()
        serverUpdateCheckJob = null
        serverUpdateConfigJob?.cancel()
        serverUpdateConfigJob = null
        val next = serverUpdateTracker.onDisconnected()
        if (next.isAwaitingReconnectAfterRestart) {
            startServerUpdateReconnectTicker()
        } else {
            stopServerUpdateReconnectTicker()
        }
    }

    private fun startServerUpdateReconnectTicker() {
        if (closed || serverUpdateReconnectTickJob?.isActive == true) return
        serverUpdateReconnectTickJob = ioScope.launch {
            while (isActive) {
                delay(serverUpdateReconnectTickIntervalMs.coerceAtLeast(10L))
                val shouldContinue = CompletableDeferred<Boolean>()
                onMain {
                    val keepGoing = runCatching {
                        if (closed || !serverUpdateTracker.state.isAwaitingReconnectAfterRestart) {
                            false
                        } else {
                            val wasTimedOut = serverUpdateTracker.state.reconnectTimedOut
                            val next = serverUpdateTracker.onReconnectWaitTick(
                                timeoutMs = serverUpdateReconnectTimeoutMs,
                            )
                            if (!wasTimedOut && next.reconnectTimedOut) {
                                emitToast("等待 Bifröst 重启超时，若新版本启动异常将自动回滚")
                            }
                            next.isAwaitingReconnectAfterRestart && !next.reconnectTimedOut
                        }
                    }.getOrDefault(false)
                    shouldContinue.complete(keepGoing)
                }
                if (!shouldContinue.await()) break
            }
            onMain {
                serverUpdateReconnectTickJob = null
            }
        }
    }

    private fun stopServerUpdateReconnectTicker() {
        serverUpdateReconnectTickJob?.cancel()
        serverUpdateReconnectTickJob = null
    }

    private fun resetServerUpdateState() {
        serverUpdateResetEpoch.incrementAndGet()
        serverUpdateFetchJob?.cancel()
        serverUpdateFetchJob = null
        serverUpdateFetchIsReconnect = false
        serverUpdateCheckJob?.cancel()
        serverUpdateCheckJob = null
        serverUpdateConfigJob?.cancel()
        serverUpdateConfigJob = null
        serverUpdateApplyJob?.cancel()
        serverUpdateApplyJob = null
        stopServerUpdateReconnectTicker()
        serverUpdateTracker.reset()
    }

    fun refreshServerUpdateInfo(isReconnect: Boolean = false) {
        if (closed || manuallyDisconnected) return
        if (serverUpdateFetchJob?.isActive == true) {
            if (!isReconnect || serverUpdateFetchIsReconnect) return
            serverUpdateFetchJob?.cancel()
        }
        val epoch = serverUpdateResetEpoch.get()
        serverUpdateFetchIsReconnect = isReconnect
        onMain {
            if (!closed && !manuallyDisconnected && serverUpdateResetEpoch.get() == epoch) {
                serverUpdateTracker.onLoadInfoStarted()
            }
        }
        var launchedJob: Job? = null
        launchedJob = ioScope.launch(start = CoroutineStart.LAZY) {
            val myJob = launchedJob
            try {
                val res = serverUpdateFetchOverride?.invoke() ?: bridgeClient.fetchServerUpdateInfo()
                onMain {
                    if (closed ||
                        manuallyDisconnected ||
                        serverUpdateResetEpoch.get() != epoch ||
                        myJob?.isCancelled == true ||
                        serverUpdateFetchJob !== myJob
                    ) {
                        return@onMain
                    }
                    res.onSuccess { info ->
                        val prevNotice = serverUpdateTracker.state.lastActionNotice
                        val next = if (isReconnect) {
                            serverUpdateTracker.onReconnected(supported = true, freshInfo = info)
                        } else {
                            serverUpdateTracker.onInfoLoaded(info)
                        }
                        if (!next.isAwaitingReconnectAfterRestart) {
                            stopServerUpdateReconnectTicker()
                        }
                        if (next.lastActionNotice.isNotBlank() && next.lastActionNotice != prevNotice) {
                            emitToast(next.lastActionNotice)
                        }
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            serverUpdateTracker.onLoadInfoFailed(err.message ?: "获取 Bifröst 更新信息失败")
                        }
                    }
                }
            } finally {
                onMain {
                    if (serverUpdateFetchJob === myJob) {
                        serverUpdateFetchJob = null
                        serverUpdateFetchIsReconnect = false
                    }
                }
            }
        }
        serverUpdateFetchJob = launchedJob
        launchedJob.start()
    }

    fun checkServerUpdate(force: Boolean = true) {
        if (closed || manuallyDisconnected || serverUpdateCheckJob?.isActive == true) return
        val epoch = serverUpdateResetEpoch.get()
        onMain {
            if (!closed && !manuallyDisconnected && serverUpdateResetEpoch.get() == epoch) {
                serverUpdateTracker.onCheckStarted()
            }
        }
        var launchedJob: Job? = null
        launchedJob = ioScope.launch(start = CoroutineStart.LAZY) {
            val myJob = launchedJob
            try {
                val res = serverUpdateCheckOverride?.invoke(force) ?: bridgeClient.checkServerUpdate(force = force)
                onMain {
                    if (closed ||
                        manuallyDisconnected ||
                        serverUpdateResetEpoch.get() != epoch ||
                        myJob?.isCancelled == true ||
                        serverUpdateCheckJob !== myJob
                    ) {
                        return@onMain
                    }
                    res.onSuccess { info ->
                        serverUpdateTracker.onCheckCompleted(info)
                        val checkErr = info.check.error
                        if (force && checkErr.isNotBlank()) {
                            emitToast("检查服务端更新失败：$checkErr")
                        }
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            val msg = err.message ?: "检查 Bifröst 更新失败"
                            serverUpdateTracker.onCheckFailed(msg)
                            emitToast(msg)
                        }
                    }
                }
            } finally {
                onMain {
                    if (serverUpdateCheckJob === myJob) {
                        serverUpdateCheckJob = null
                    }
                }
            }
        }
        serverUpdateCheckJob = launchedJob
        launchedJob.start()
    }

    fun saveServerUpdateConfig(
        autoCheckEnabled: Boolean? = null,
        checkIntervalHours: Int? = null,
        checkIntervalMinutes: Int? = null,
        channel: BridgeUpdateChannel? = null,
    ) {
        if (closed || manuallyDisconnected) return
        serverUpdateConfigJob?.cancel()
        val epoch = serverUpdateResetEpoch.get()
        onMain {
            if (!closed && !manuallyDisconnected && serverUpdateResetEpoch.get() == epoch) {
                serverUpdateTracker.onConfigSaveStarted()
            }
        }
        var launchedJob: Job? = null
        launchedJob = ioScope.launch(start = CoroutineStart.LAZY) {
            val myJob = launchedJob
            try {
                val res = serverUpdateConfigOverride?.invoke(
                    autoCheckEnabled,
                    checkIntervalHours,
                    checkIntervalMinutes,
                    channel,
                )
                    ?: bridgeClient.saveServerUpdateConfig(
                        autoCheckEnabled = autoCheckEnabled,
                        checkIntervalHours = checkIntervalHours,
                        checkIntervalMinutes = checkIntervalMinutes,
                        channel = channel,
                    )
                onMain {
                    if (closed ||
                        manuallyDisconnected ||
                        serverUpdateResetEpoch.get() != epoch ||
                        myJob?.isCancelled == true ||
                        serverUpdateConfigJob !== myJob
                    ) {
                        return@onMain
                    }
                    res.onSuccess { info ->
                        serverUpdateTracker.onConfigSaveCompleted(info)
                        emitToast("已保存 Bifröst 更新设置")
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            val msg = err.message ?: "保存 Bifröst 更新设置失败"
                            serverUpdateTracker.onConfigSaveFailed(msg)
                            emitToast(msg)
                        }
                    }
                }
            } finally {
                onMain {
                    if (serverUpdateConfigJob === myJob) {
                        serverUpdateConfigJob = null
                    }
                }
            }
        }
        serverUpdateConfigJob = launchedJob
        launchedJob.start()
    }

    fun applyServerUpdate(
        targetCommitSha: String? = null,
        targetVersion: String? = null,
    ) {
        if (closed || manuallyDisconnected || serverUpdateApplyJob?.isActive == true || serverUpdateTracker.isUpdateInFlight) {
            return
        }
        val epoch = serverUpdateResetEpoch.get()
        onMain {
            if (!closed && !manuallyDisconnected && serverUpdateResetEpoch.get() == epoch) {
                serverUpdateTracker.onApplyStarted()
            }
        }
        var launchedJob: Job? = null
        launchedJob = ioScope.launch(start = CoroutineStart.LAZY) {
            val myJob = launchedJob
            try {
                val res = serverUpdateApplyOverride?.invoke(targetCommitSha, targetVersion)
                    ?: bridgeClient.applyServerUpdate(
                        targetCommitSha = targetCommitSha,
                        targetVersion = targetVersion,
                    )
                onMain {
                    if (closed ||
                        manuallyDisconnected ||
                        serverUpdateResetEpoch.get() != epoch ||
                        myJob?.isCancelled == true ||
                        serverUpdateApplyJob !== myJob
                    ) {
                        return@onMain
                    }
                    res.onSuccess { applyResult ->
                        val next = serverUpdateTracker.onApplyAccepted(applyResult)
                        if (next.isAwaitingReconnectAfterRestart) {
                            startServerUpdateReconnectTicker()
                        }
                    }.onFailure { err ->
                        if (err !is CancellationException) {
                            val msg = err.message ?: "启动 Bifröst 更新失败"
                            val next = serverUpdateTracker.onApplyFailed(msg)
                            if (!next.isAwaitingReconnectAfterRestart && next.transientError.isNotBlank()) {
                                emitToast(next.transientError)
                            }
                        }
                    }
                }
            } finally {
                onMain {
                    if (serverUpdateApplyJob === myJob) {
                        serverUpdateApplyJob = null
                    }
                }
            }
        }
        serverUpdateApplyJob = launchedJob
        launchedJob.start()
    }

    suspend fun fetchServerUpdateLog(
        updateId: String? = null,
        maxLines: Int = 200,
    ): Result<BridgeServerUpdateLog> {
        if (closed) return Result.failure(IllegalStateException("会话已关闭"))
        return serverUpdateLogOverride?.invoke(updateId, maxLines)
            ?: bridgeClient.fetchServerUpdateLog(updateId = updateId, maxLines = maxLines)
    }

    fun clearServerUpdateFeedback() = onMain {
        serverUpdateTracker.clearTransientMessages()
    }

    private fun currentSetupStateOrDefault(): BridgeSessionState.NeedSetup {
        val existing = sessionState as? BridgeSessionState.NeedSetup
        if (existing != null) return existing
        manualLoginDialogState?.let { return it }
        val knownUin = (lastKnownAccount?.uin ?: 0L).takeIf { it > 0L }?.toString().orEmpty()
        val baseForm = lastKnownSetupForm?.let { form ->
            if (form.username.isBlank() && knownUin.isNotBlank()) form.copy(username = knownUin) else form
        } ?: BridgeLoginForm(username = knownUin)
        return BridgeSessionState.NeedSetup(savedForm = baseForm, disableIdLogin = bridgeDisableIdLogin == true)
    }

    private fun applyLoginDialogUpdate(transform: (BridgeSessionState.NeedSetup) -> BridgeSessionState.NeedSetup) {
        val current = activeLoginDialogState ?: currentSetupStateOrDefault()
        val updated = transform(current)
        if (sessionState is BridgeSessionState.NeedSetup) {
            sessionState = updated
            manualLoginDialogState = null
        } else {
            manualLoginDialogState = updated
        }
    }

    private fun startAuthWaitTimeout(timeoutMs: Long = 15_000L) {
        authWaitTimeoutJob?.cancel()
        authWaitTimeoutJob = ioScope.launch {
            delay(timeoutMs)
            onMain {
                if (sessionState is BridgeSessionState.Authenticating) {
                    val reason = "鉴权已通过，但 Bifröst 长时间未返回会话状态，请重试或检查服务端日志"
                    bridgeClient.disconnect()
                    sessionState = BridgeSessionState.Error(reason)
                    syncForegroundService()
                    emitToast(reason)
                }
            }
        }
    }

    private fun cancelAuthWaitTimeout() {
        authWaitTimeoutJob?.cancel()
        authWaitTimeoutJob = null
    }

    private fun startLoginSubmitTimeout(
        timeoutMs: Long = 25_000L,
        timeoutMessage: String = "Bifröst 长时间未响应登录请求，请检查网络或刷新重试",
    ) {
        loginSubmitTimeoutJob?.cancel()
        loginSubmitTimeoutJob = ioScope.launch {
            delay(timeoutMs)
            onMain {
                val cur = activeLoginDialogState ?: return@onMain
                if (cur.isSubmitting) {
                    applyLoginDialogUpdate { it.copy(isSubmitting = false, errorMessage = timeoutMessage) }
                    emitToast(timeoutMessage)
                }
            }
        }
    }

    private fun cancelLoginSubmitTimeout() {
        loginSubmitTimeoutJob?.cancel()
        loginSubmitTimeoutJob = null
    }

    private fun syncDisabledFeaturesFromBridge() {
        if (!bridgeClient.isConnected) return
        ioScope.launch {
            val features = bridgeClient.fetchDisabledFeatures()
            val disableIdLogin = features.any { it.equals("IdLogin", ignoreCase = true) }
            onMain {
                bridgeDisableIdLogin = disableIdLogin
                if (disableIdLogin) {
                    val curNeedSetup = sessionState as? BridgeSessionState.NeedSetup
                    if (curNeedSetup != null && !curNeedSetup.disableIdLogin) {
                        sessionState = curNeedSetup.copy(disableIdLogin = true)
                    }
                    val curManual = manualLoginDialogState
                    if (curManual != null && !curManual.disableIdLogin) {
                        manualLoginDialogState = curManual.copy(disableIdLogin = true)
                    }
                }
            }
        }
    }

    private fun syncAccountConfigFromBridgeIfNeeded(expectedUin: Long = 0L, force: Boolean = false) {
        if (!bridgeClient.isConnected) return
        val cached = lastKnownSetupForm
        if (!force && cached != null && (expectedUin <= 0L || cached.username == expectedUin.toString())) {
            return
        }
        ioScope.launch {
            val fetched = bridgeClient.fetchAccountConfig() ?: return@launch
            onMain {
                lastKnownSetupForm = fetched
                val curNeedSetup = sessionState as? BridgeSessionState.NeedSetup
                if (curNeedSetup != null && !curNeedSetup.isSubmitting && curNeedSetup.qrCodeBase64 == null) {
                    sessionState = curNeedSetup.copy(savedForm = fetched)
                }
                val curManual = manualLoginDialogState
                if (curManual != null && !curManual.isSubmitting && curManual.qrCodeBase64 == null) {
                    manualLoginDialogState = curManual.copy(savedForm = fetched)
                }
            }
        }
    }

    fun reLoginQq() {
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，请先连接 Bifröst")
            return
        }
        if (isReLoggingInQq) return
        isReLoggingInQq = true
        bridgeClient.reLogin()
        emitToast("正在尝试重新登录 QQ…")
        ioScope.launch {
            delay(15_000L)
            onMain {
                if (isReLoggingInQq) {
                    isReLoggingInQq = false
                }
            }
        }
    }

    fun openLoginDialog() {
        when (sessionState) {
            is BridgeSessionState.NeedSetup -> {
                manualLoginDialogState = null
                showLoginDialog = true
                syncAccountConfigFromBridgeIfNeeded(force = lastKnownSetupForm == null)
            }
            is BridgeSessionState.Connected -> {
                manualLoginDialogState = currentSetupStateOrDefault()
                showLoginDialog = true
                syncAccountConfigFromBridgeIfNeeded(force = true)
            }
            else -> Unit
        }
    }

    fun dismissLoginDialog() {
        stopQrPolling()
        cancelLoginSubmitTimeout()
        showLoginDialog = false
        manualLoginDialogState = null
    }

    fun submitBridgeLogin(form: BridgeLoginForm) {
        val current = activeLoginDialogState ?: currentSetupStateOrDefault()
        val disableIdLogin = current.disableIdLogin || bridgeDisableIdLogin == true
        if (!bridgeClient.isConnected) {
            applyLoginDialogUpdate {
                it.copy(
                    errorMessage = "Bifröst 未连接，请先连接服务器",
                    isSubmitting = false,
                )
            }
            emitToast("Bifröst 未连接，请先连接服务器")
            return
        }
        val cleanUsername = form.username.trim()
        if (!disableIdLogin) {
            val uin = cleanUsername.toLongOrNull()
            if (uin == null || uin <= 0L) {
                applyLoginDialogUpdate {
                    it.copy(
                        errorMessage = "请输入有效的纯数字 QQ 号",
                        isSubmitting = false,
                    )
                }
                emitToast("请输入有效的纯数字 QQ 号")
                return
            }
        }
        val cleanForm = form.copy(username = cleanUsername)
        val isQrRequest = !disableIdLogin && cleanForm.password.isEmpty()
        stopQrPolling()
        lastKnownSetupForm = cleanForm
        applyLoginDialogUpdate {
            it.copy(
                savedForm = cleanForm,
                qrCodeBase64 = if (isQrRequest) null else it.qrCodeBase64,
                sliderChallenge = null,
                deviceVerifyChallenge = null,
                smsChallenge = null,
                errorMessage = null,
                isSubmitting = true,
                disableIdLogin = disableIdLogin,
            )
        }
        val emitted = bridgeClient.submitLogin(cleanForm, forceRefreshQr = isQrRequest)
        if (!emitted) {
            applyLoginDialogUpdate {
                it.copy(
                    errorMessage = "Bifröst 连接已断开，请重试",
                    isSubmitting = false,
                )
            }
            return
        }
        startLoginSubmitTimeout(
            timeoutMessage = if (isQrRequest) {
                "获取二维码超时，请检查 Bifröst 日志或重试"
            } else {
                "登录请求超时，请检查 Bifröst 状态或重试"
            },
        )
    }

    fun confirmQrScanned() {
        val current = activeLoginDialogState ?: return
        if (!bridgeClient.isConnected) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 未连接，请重新连接后重试", isSubmitting = false) }
            return
        }
        if (!bridgeClient.submitLogin(current.savedForm.copy(password = ""), forceRefreshQr = false)) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
        }
    }

    fun submitSliderTicket(ticket: String) {
        val clean = ticket.trim()
        if (clean.isEmpty()) {
            emitToast("滑块凭据为空")
            return
        }
        applyLoginDialogUpdate { it.copy(sliderChallenge = null, isSubmitting = true, errorMessage = null) }
        if (!bridgeClient.submitSliderTicket(clean)) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
            return
        }
        startLoginSubmitTimeout()
    }

    fun cancelSliderChallenge() {
        cancelLoginSubmitTimeout()
        activeLoginDialogState ?: return
        applyLoginDialogUpdate { it.copy(sliderChallenge = null, isSubmitting = false) }
    }

    fun completeDeviceVerify() {
        activeLoginDialogState ?: return
        applyLoginDialogUpdate { it.copy(deviceVerifyChallenge = null, isSubmitting = true, errorMessage = null) }
        if (!bridgeClient.submitVerifyReLogin()) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
            return
        }
        startLoginSubmitTimeout()
    }

    fun sendSmsCode() {
        if (!bridgeClient.requestSmsCode()) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
        }
    }

    fun submitSmsCode(code: String) {
        if (code.trim().isEmpty()) {
            emitToast("请输入验证码")
            return
        }
        applyLoginDialogUpdate { it.copy(isSubmitting = true, errorMessage = null) }
        if (!bridgeClient.submitSmsCode(code)) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
            return
        }
        startLoginSubmitTimeout()
    }

    fun completeNtOrUrlVerify() {
        activeLoginDialogState ?: return
        applyLoginDialogUpdate { it.copy(smsChallenge = null, isSubmitting = true, errorMessage = null) }
        if (!bridgeClient.reLogin()) {
            applyLoginDialogUpdate { it.copy(errorMessage = "Bifröst 连接已断开，请重试", isSubmitting = false) }
            return
        }
        startLoginSubmitTimeout()
    }

    fun randomDevice(rawUin: String) {
        val uin = rawUin.trim().toLongOrNull()
        if (uin == null || uin <= 0L) {
            emitToast("请先输入有效的 QQ 号")
            return
        }
        bridgeClient.randomDevice(uin)
        emitToast("已尝试重新生成设备信息")
    }

    private fun startQrPolling(form: BridgeLoginForm) {
        qrPollJob?.cancel()
        qrPollJob = ioScope.launch {
            while (isActive) {
                delay(5_000L)
                onMain {
                    val cur = activeLoginDialogState
                    if (cur != null && !cur.qrCodeBase64.isNullOrBlank() && bridgeClient.isConnected) {
                        if (!bridgeClient.submitLogin(form.copy(password = ""), forceRefreshQr = false)) {
                            stopQrPolling()
                        }
                    } else {
                        stopQrPolling()
                    }
                }
            }
        }
    }

    private fun stopQrPolling() {
        qrPollJob?.cancel()
        qrPollJob = null
    }

    fun selectTab(tab: AppTab) {
        selectedTab = tab
    }

    fun openRoom(roomId: Long) {
        roomLastVisitedSeq[roomId] = ++roomVisitCounter
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            val previousRoomId = selectedRoomId
            if (previousRoomId != null && previousRoomId != roomId && !AiAssistantIds.isAiAssistantRoom(previousRoomId)) {
                flushPendingDraftSync(previousRoomId)
            }
            selectedRoomId = roomId
            evictInactiveRoomsIfNeeded(maxRooms = MAX_FOREGROUND_IN_MEMORY_ROOMS)
            replyingTo = null
            clearRemoteSearch()
            pendingJumpTarget = null
            markRoomRead(roomId)
            syncVirtualAiAssistantRoomAndMessages()
            return
        }
        val previousRoomId = selectedRoomId
        if (previousRoomId != null && previousRoomId != roomId) {
            if (AiAssistantIds.isAiAssistantRoom(previousRoomId)) {
                markAiAssistantReadUpToLatest(pushRemote = true)
            } else {
                flushPendingDraftSync(previousRoomId)
            }
        }
        selectedRoomId = roomId
        evictInactiveRoomsIfNeeded(maxRooms = MAX_FOREGROUND_IN_MEMORY_ROOMS)
        if (AiAssistantIds.isAiAssistantRoom(previousRoomId)) {
            syncVirtualAiAssistantRoomAndMessages()
        }
        replyingTo = resolveDraftReplyMessage(roomId)
        clearRemoteSearch()
        if (pendingJumpTarget?.first != roomId) {
            pendingJumpTarget = null
        }
        val hasJumpForThisRoom = pendingJumpTarget?.first == roomId
        if (!hasJumpForThisRoom && windowStateFor(roomId).hasMoreNewer) {
            val restoredTail = liveTailCacheByRoom.remove(roomId).orEmpty()
            val deferred = deferredIncomingByRoom.remove(roomId).orEmpty()
            clearDeferredMentions(roomId)
            if (restoredTail.isNotEmpty() || deferred.isNotEmpty()) {
                val merged = MessageWindowReducer.sortAndDedupe(restoredTail + deferred)
                messagesByRoom = messagesByRoom + (roomId to merged)
            }
            updateWindow(roomId) {
                it.copy(
                    hasMoreNewer = false,
                    deferredIncomingCount = 0,
                    isLoadingOlder = false,
                    isLoadingNewer = false,
                    olderLoadError = null,
                    newerLoadError = null,
                    generation = it.generation + 1L,
                )
            }
        }
        val priorRoom = roomById(roomId)
        val priorUnread = priorRoom?.unreadCount ?: 0
        if (priorRoom != null &&
            priorRoom.isGroup &&
            (priorRoom.effectiveMention != MentionType.NONE || !priorRoom.atMessageId.isNullOrBlank() || priorUnread > 0)
        ) {
            roomEntryMentionByRoom = roomEntryMentionByRoom + (
                roomId to RoomEntryMentionSeed(
                    mentionType = priorRoom.effectiveMention,
                    atMessageId = priorRoom.atMessageId?.takeIf { it.isNotBlank() },
                    priorUnreadCount = priorUnread,
                    sessionToken = ++roomEntryMentionSeq,
                )
            )
        } else if (roomEntryMentionByRoom.containsKey(roomId)) {
            roomEntryMentionByRoom = roomEntryMentionByRoom - roomId
        }
        if (priorUnread > 0) {
            roomEntryUnreadByRoom = roomEntryUnreadByRoom + (roomId to (priorUnread to null))
            if (bridgeClient.isConnected) {
                ioScope.launch {
                    val targetId = bridgeClient.resolveUnreadTargetMessageId(roomId, priorUnread)
                    if (!targetId.isNullOrBlank()) {
                        onMain {
                            val currentEntry = roomEntryUnreadByRoom[roomId]
                            if (currentEntry != null) {
                                roomEntryUnreadByRoom = roomEntryUnreadByRoom + (roomId to (currentEntry.first to targetId))
                            }
                        }
                    }
                }
            }
        } else if (roomEntryUnreadByRoom.containsKey(roomId)) {
            roomEntryUnreadByRoom = roomEntryUnreadByRoom - roomId
        }
        appContext?.let { BridgeNotificationManager.cancelRoomNotification(it, roomId, accountId) }
        markRoomRead(roomId)
        val openGen = windowStateFor(roomId).generation
        val localStore = cacheStore
        val deferInitialFetchToLocalCache = localStore != null && messagesByRoom[roomId].isNullOrEmpty() && !hasJumpForThisRoom
        val fetchedFromEmptyLocalCache = AtomicBoolean(false)
        if (deferInitialFetchToLocalCache && localStore != null) {
            ioScope.launch {
                val cached = localStore.loadRecentMessages(roomId, 60)
                if (cached.isNotEmpty()) {
                    val sortedCached = MessageWindowReducer.sortAndDedupe(cached)
                    onMain {
                        val win = windowStateFor(roomId)
                        if (win.generation != openGen || win.hasMoreNewer || win.isJumping) return@onMain
                        val existing = messagesByRoom[roomId].orEmpty()
                        if (existing.isEmpty()) {
                            messagesByRoom = messagesByRoom + (roomId to sortedCached)
                        } else {
                            messagesByRoom = messagesByRoom + (roomId to MessageWindowReducer.sortAndDedupe(sortedCached + existing))
                        }
                    }
                } else {
                    onMain {
                        if (selectedRoomId != roomId || sessionState !is BridgeSessionState.Connected) return@onMain
                        val win = windowStateFor(roomId)
                        if (win.generation == openGen &&
                            !win.hasMoreNewer &&
                            !win.isJumping &&
                            messagesByRoom[roomId].isNullOrEmpty()
                        ) {
                            fetchedFromEmptyLocalCache.set(true)
                            loadInitialMessages(roomId)
                        }
                    }
                }
            }
        }
        openRoomPostJob?.cancel()
        openRoomPostJob = null
        if (sessionState is BridgeSessionState.Connected) {
            val loadedAt = roomLoadedAtMs[roomId]
            val hasCachedMessages = !messagesByRoom[roomId].isNullOrEmpty()
            val canSkipInitialFetch = !hasJumpForThisRoom &&
                loadedAt != null &&
                System.currentTimeMillis() - loadedAt < ROOM_REFETCH_SKIP_MS &&
                hasCachedMessages &&
                !windowStateFor(roomId).hasMoreNewer &&
                bridgeClient.isConnected
            if (canSkipInitialFetch && appForegroundState) {
                messagesByRoom[roomId]
                    ?.lastOrNull { !it.id.startsWith("pending-") && it.id.isNotBlank() }
                    ?.let { last -> bridgeClient.reportRead(last.id) }
            }
            val shouldFetchInitialNow = !canSkipInitialFetch &&
                !hasJumpForThisRoom &&
                !hasCachedMessages &&
                !deferInitialFetchToLocalCache
            if (shouldFetchInitialNow) {
                loadInitialMessages(roomId)
            }
            openRoomPostJob = ioScope.launch {
                delay(300L)
                onMain {
                    if (selectedRoomId != roomId) return@onMain
                    val curWin = windowStateFor(roomId)
                    if (!canSkipInitialFetch &&
                        !hasJumpForThisRoom &&
                        !shouldFetchInitialNow &&
                        !fetchedFromEmptyLocalCache.get() &&
                        !curWin.hasMoreNewer &&
                        !curWin.isJumping
                    ) {
                        loadInitialMessages(roomId)
                    } else {
                        loadGroupMetaAfterOpen(roomId, loadMembers = false)
                    }
                    refreshRoomProfilesOnOpen(roomId)
                }
            }
        }
    }

    private fun loadGroupMetaAfterOpen(roomId: Long, loadMembers: Boolean = true) {
        if (roomId >= 0L || selectedRoomId != roomId) return
        if (sessionState !is BridgeSessionState.Connected) return
        if (loadMembers) {
            loadGroupMembersIfNeeded(roomId)
        }
        val existingMembers = groupMembersByRoom[roomId]
        if (!existingMembers.isNullOrEmpty() &&
            GroupManagementPolicy.resolveSelfRole(existingMembers, selfAccount?.uin ?: 0L).rank >= GroupRoleRank.ADMIN.rank
        ) {
            ensureGroupEssenceIndexLoaded(roomId)
        }
        val curRoom = roomById(roomId)
        if (curRoom != null && curRoom.memberCount <= 0) {
            ioScope.launch {
                val count = bridgeClient.fetchGroupMemberCount(-roomId)
                if (count != null && count > 0) {
                    onMain { applyGroupMemberCounts(mapOf(roomId to count)) }
                }
            }
        }
    }

    fun openRoomFromNotification(roomId: Long) {
        if (roomId == 0L) return
        selectedTab = AppTab.ROOMS
        notificationNavSeq += 1
        openRoom(roomId)
    }

    fun openSystemRequestsFromNotification() {
        closeRoom()
        selectedTab = AppTab.CONTACTS
        pendingOpenSystemRequests = true
        notificationNavSeq += 1
        refreshSystemRequests()
    }

    fun consumePendingOpenSystemRequests(): Boolean {
        if (!pendingOpenSystemRequests) return false
        pendingOpenSystemRequests = false
        return true
    }

    fun setAppInForeground(foreground: Boolean) {
        appForegroundState = foreground
        bridgeClient.setBackgroundMode(!foreground)
        if (foreground) {
            selectedRoomId?.let { id ->
                appContext?.let { BridgeNotificationManager.cancelRoomNotification(it, id, accountId) }
                val activeRoom = roomById(id)
                if (activeRoom != null &&
                    activeRoom.isGroup &&
                    (activeRoom.effectiveMention != MentionType.NONE || !activeRoom.atMessageId.isNullOrBlank())
                ) {
                    roomEntryMentionByRoom = roomEntryMentionByRoom + (
                        id to RoomEntryMentionSeed(
                            mentionType = activeRoom.effectiveMention,
                            atMessageId = activeRoom.atMessageId?.takeIf { it.isNotBlank() },
                            priorUnreadCount = activeRoom.unreadCount,
                            sessionToken = ++roomEntryMentionSeq,
                        )
                    )
                }
                markRoomRead(id)
                if (!AiAssistantIds.isAiAssistantRoom(id) && !windowStateFor(id).hasMoreNewer && bridgeClient.isConnected) {
                    messagesByRoom[id]?.lastOrNull { !it.id.startsWith("pending-") && it.id.isNotBlank() }?.let { last ->
                        bridgeClient.reportRead(last.id)
                    }
                }
            }
            connectIfConfigured()
            syncEndpointMonitorLoop()
            if (isEndpointSocketConnected() &&
                prefsState.bridgeConfig.autoSelectEndpoint &&
                prefsState.bridgeConfig.serverUrls.size > 1
            ) {
                scheduleAutoEndpointEvaluation(force = false, aggressive = false)
            }
            syncForegroundService()
            val now = System.currentTimeMillis()
            if (now - lastForegroundStickerRefreshMs >= STICKER_FOREGROUND_COOLDOWN_MS) {
                lastForegroundStickerRefreshMs = now
                refreshLocalStickers()
                if (prefsState.bridgeStickerSync && isBridgeConnected && supportsBridgeStickerSync) {
                    scheduleStickerSync(300L)
                }
            }
            if (prefsState.bridgeDraftSync && isBridgeConnected && supportsBridgeDraftSync) {
                scheduleDraftReconcile(250L)
            }
        } else {
            syncEndpointMonitorLoop()
            flushPendingDraftSync()
        }
    }

    private fun hasPendingOutgoingMessages(list: List<Message>): Boolean =
        list.any { it.id.startsWith("pending-") && it.sendStatus != SendStatus.SENT }

    private fun pendingPersistRoomIdsSnapshot(): Set<Long> = synchronized(pendingMessagePersistLock) {
        if (pendingMessagePersistByRoom.isEmpty()) {
            emptySet()
        } else {
            pendingMessagePersistByRoom.entries
                .filter { it.value.isNotEmpty() }
                .mapTo(HashSet()) { it.key }
        }
    }

    private fun evictInactiveRoomsIfNeeded(
        maxRooms: Int,
        inactiveKeepMessages: Int = BACKGROUND_ROOM_KEEP_MESSAGES,
        trimRetainedInactive: Boolean = false,
        preserveSelectedRoom: Boolean = true,
        activeRoomKeepTail: Int? = null,
    ) {
        val currentMap = messagesByRoom
        if (currentMap.isEmpty()) return
        val activeId = if (preserveSelectedRoom) selectedRoomId else null
        val shouldEvictRooms = if (maxRooms <= 0) currentMap.isNotEmpty() else currentMap.size > maxRooms
        if (!shouldEvictRooms && !trimRetainedInactive) return

        val evictedRoomIds = if (maxRooms <= 0) {
            val protectedRooms = pendingPersistRoomIdsSnapshot()
            buildSet<Long>(currentMap.size) {
                for ((rid, list) in currentMap) {
                    if (rid == activeId) continue
                    if (rid in protectedRooms) continue
                    if (hasPendingOutgoingMessages(list)) continue
                    add(rid)
                }
            }
        } else if (shouldEvictRooms) {
            val recencyOrder = buildList<Long>(currentMap.size) {
                currentMap.keys
                    .asSequence()
                    .filter { (roomLastVisitedSeq[it] ?: 0L) > 0L }
                    .sortedByDescending { roomLastVisitedSeq[it] ?: 0L }
                    .forEach { add(it) }
                topRoomIdsByUtime(rooms, maxRooms).forEach { rid ->
                    if (currentMap.containsKey(rid)) add(rid)
                }
            }
            MessageWindowReducer.selectInactiveRoomsToEvict(
                messagesByRoom = currentMap,
                selectedRoomId = activeId,
                maxRetainedRooms = maxRooms,
                roomRecencyOrder = recencyOrder,
                protectedRoomIds = pendingPersistRoomIdsSnapshot(),
            )
        } else {
            emptySet()
        }

        val trimmedMap = LinkedHashMap<Long, List<Message>>(
            (currentMap.size - evictedRoomIds.size).coerceAtLeast(0),
        )
        var nextWindows = messageWindowsByRoom
        var windowsChanged = false
        var mapChanged = false
        for ((rid, list) in currentMap) {
            val retain = rid !in evictedRoomIds
            if (retain) {
                val keepList = when {
                    rid == activeId -> {
                        if (activeRoomKeepTail != null &&
                            !hasPendingOutgoingMessages(list) &&
                            !windowStateFor(rid).hasMoreNewer &&
                            list.size > activeRoomKeepTail
                        ) {
                            list.takeLast(activeRoomKeepTail)
                        } else {
                            list
                        }
                    }
                    AiAssistantIds.isAiAssistantRoom(rid) -> list
                    !trimRetainedInactive -> list
                    hasPendingOutgoingMessages(list) -> list
                    windowStateFor(rid).hasMoreNewer -> list
                    list.size > inactiveKeepMessages -> list.takeLast(inactiveKeepMessages)
                    else -> list
                }
                if (keepList !== list) {
                    mapChanged = true
                }
                trimmedMap[rid] = keepList
            } else {
                mapChanged = true
                // Atomically clean all per-room state (including detached window caches) so reopen reloads cleanly from SQLite.
                liveTailCacheByRoom.remove(rid)
                deferredIncomingByRoom.remove(rid)
                roomMessagesIndexCache.remove(rid)
                roomLoadedAtMs.remove(rid)
                clearDeferredMentions(rid)
                if (nextWindows.containsKey(rid)) {
                    nextWindows = nextWindows - rid
                    windowsChanged = true
                }
            }
        }
        if (windowsChanged) {
            messageWindowsByRoom = nextWindows
        }
        if (mapChanged) {
            messagesByRoom = trimmedMap
        }
        roomMessagesIndexCache.keys.retainAll(messagesByRoom.keys)
    }

    internal fun hasDetachedLiveTailForTest(roomId: Long): Boolean =
        liveTailCacheByRoom.containsKey(roomId)

    internal fun hasDeferredIncomingForTest(roomId: Long): Boolean =
        deferredIncomingByRoom.containsKey(roomId)

    internal fun hasRoomIndexCacheForTest(roomId: Long): Boolean =
        roomMessagesIndexCache.containsKey(roomId)

    fun trimInMemoryCaches(aggressive: Boolean) {
        trimInMemoryCachesInternal(
            aggressive = aggressive,
            warmBackground = false,
            deepBackground = false,
            uiDestroyed = false,
            keepActiveRoomTail = false,
        )
    }

    /**
     * Tier 1 warm background trim (30s after UI stops): caps retained rooms to 3 (40 msgs/room),
     * keeps `roamingStamps`/`localStickerIndex`/`PRAGMA mmap_size` warm, and runs `PRAGMA shrink_memory`
     * off-main so brief app switches resume without blank flashes.
     */
    fun performBackgroundWarmTrim() {
        trimInMemoryCachesInternal(
            aggressive = true,
            warmBackground = true,
            deepBackground = false,
            uiDestroyed = false,
            keepActiveRoomTail = false,
        )
    }

    /**
     * Tier 2 deep background/headless memory shedding triggered 180s after UI stops or immediately
     * when the Activity is destroyed / task swiped away while FGS keeps the process alive.
     * When [keepActiveRoomTail] is true (OS Activity reclaim with an open room), retains the last
     * [ACTIVE_ROOM_RECLAIM_TAIL_MESSAGES] messages (~60 KB) of `selectedRoomId` to avoid blank chat flash.
     */
    fun performBackgroundDeepTrim(
        uiDestroyed: Boolean,
        keepActiveRoomTail: Boolean = false,
    ) {
        trimInMemoryCachesInternal(
            aggressive = true,
            warmBackground = false,
            deepBackground = true,
            uiDestroyed = uiDestroyed,
            keepActiveRoomTail = keepActiveRoomTail,
        )
    }

    private fun trimInMemoryCachesInternal(
        aggressive: Boolean,
        warmBackground: Boolean,
        deepBackground: Boolean,
        uiDestroyed: Boolean,
        keepActiveRoomTail: Boolean,
    ) {
        onMain {
            if (closed) return@onMain
            if ((warmBackground || deepBackground) && !uiDestroyed && appForegroundState) return@onMain
            if (deepBackground) {
                uiBackgroundTrimmed = true
            }
            val preserveSelected = !uiDestroyed || keepActiveRoomTail
            val activeId = if (preserveSelected) selectedRoomId else null
            val maxRooms = when {
                uiDestroyed -> 0
                deepBackground -> 1
                warmBackground -> 3
                aggressive -> 3
                else -> 10
            }
            val inactiveKeepMsgs = if (aggressive) {
                BACKGROUND_ROOM_KEEP_MESSAGES_AGGRESSIVE
            } else {
                BACKGROUND_ROOM_KEEP_MESSAGES
            }
            evictInactiveRoomsIfNeeded(
                maxRooms = maxRooms,
                inactiveKeepMessages = inactiveKeepMsgs,
                trimRetainedInactive = true,
                preserveSelectedRoom = preserveSelected,
                activeRoomKeepTail = if (uiDestroyed && keepActiveRoomTail) ACTIVE_ROOM_RECLAIM_TAIL_MESSAGES else null,
            )

            val maxGroupMemberRooms = when {
                uiDestroyed -> 0
                aggressive -> if (activeId != null && activeId < 0L) 1 else 0
                else -> 4
            }
            if (groupMembersByRoom.size > maxGroupMemberRooms) {
                if (maxGroupMemberRooms == 0) {
                    groupMembersByRoom = emptyMap()
                    groupMembersLookupCache.clear()
                } else {
                    val keepGroupIds = LinkedHashSet<Long>(maxGroupMemberRooms)
                    if (activeId != null && activeId < 0L) keepGroupIds.add(activeId)
                    val kept = LinkedHashMap<Long, List<GroupMember>>(maxGroupMemberRooms)
                    for (gid in keepGroupIds) {
                        groupMembersByRoom[gid]?.let { kept[gid] = it }
                    }
                    for ((gid, members) in groupMembersByRoom) {
                        if (kept.size >= maxGroupMemberRooms) break
                        kept.putIfAbsent(gid, members)
                    }
                    groupMembersByRoom = kept
                    groupMembersLookupCache.keys.retainAll(kept.keys)
                }
            }

            if (groupEssenceIndexByRoom.isNotEmpty()) {
                val activeEssence = activeId?.let { groupEssenceIndexByRoom[it] }
                if (!uiDestroyed && activeEssence != null && activeId != null) {
                    if (groupEssenceIndexByRoom.size > 1) {
                        groupEssenceIndexByRoom = mapOf(activeId to activeEssence)
                    }
                } else if (aggressive) {
                    groupEssenceIndexByRoom = emptyMap()
                }
            }

            if (aggressive) {
                if ((uiDestroyed || roomQuery.isBlank()) &&
                    (chatListSearchMessageGroups.isNotEmpty() ||
                        chatListSearchGlobalRawMessages.isNotEmpty() ||
                        chatListSearchRoomMessagesCache.isNotEmpty())
                ) {
                    clearChatListMessageSearch()
                }
                if ((uiDestroyed || globalSearchQuery.isBlank()) && globalSearchResults.isNotEmpty()) {
                    clearGlobalSearch()
                }
                if ((uiDestroyed || activeId == null) && remoteSearchResults != null) {
                    clearRemoteSearch()
                }
                if (stickerSearchResults.isNotEmpty()) {
                    stickerSearchResults = emptyList()
                }
                if (deepBackground) {
                    if (roamingStamps.isNotEmpty()) {
                        roamingStamps = emptyList()
                    }
                    if (localStickerIndex.packs.isNotEmpty() ||
                        localStickerIndex.recentStickers.isNotEmpty() ||
                        localStickerIndex.recentFaceIds.isNotEmpty()
                    ) {
                        localStickerIndex = LocalStickerIndex()
                    }
                }
                if (!warmBackground && localStickerLibraryLazy.isInitialized()) {
                    localStickerLibraryLazy.value?.clearInMemoryCache()
                }
                if (aiSummaryStatesByRoom.isNotEmpty()) {
                    val keptSummaries = aiSummaryStatesByRoom.filter { (rid, state) ->
                        state.isRunning || (!uiDestroyed && (rid in openAiSummaryDialogRooms || state.shouldShowStatusBanner))
                    }
                    if (keptSummaries.size != aiSummaryStatesByRoom.size) {
                        aiSummaryStatesByRoom = keptSummaries
                    }
                }
                if (aiForwardSummaryStatesByKey.isNotEmpty()) {
                    val activeForwardKey = activeForwardSummaryDialog?.let { AiForwardSummaryKey.of(it.card) }
                    val keptForwards = aiForwardSummaryStatesByKey.filter { (key, state) ->
                        state.isRunning ||
                            (!uiDestroyed && (key in openAiForwardSummaryKeys || state.shouldShowStatusBanner || key == activeForwardKey))
                    }
                    if (keptForwards.size != aiForwardSummaryStatesByKey.size) {
                        aiForwardSummaryStatesByKey = keptForwards
                    }
                }
                if ((!aiChatSearchMode || uiDestroyed) &&
                    !aiChatSearchState.isRunning &&
                    (aiChatSearchState.matches.isNotEmpty() ||
                        aiChatSearchState.summary.isNotBlank() ||
                        aiChatSearchState.query.isNotBlank())
                ) {
                    aiChatSearchState = AiChatSearchState()
                }
                if (aiWorkspaceTerminalState != null &&
                    aiWorkspaceTerminalState?.running != true &&
                    (deepBackground || activeId == null || !AiAssistantIds.isAiAssistantRoom(activeId))
                ) {
                    aiWorkspaceTerminalState = null
                }
                if (uiDestroyed && !aiWorkspaceLoading && aiWorkspaceUploadingCount == 0 && aiWorkspaceSummary != null) {
                    aiWorkspaceSummary = null
                }
                scheduleAiAssistantImageOffload()
                if (reactionServerEpochByMessage.size > 128) {
                    reactionServerEpochByMessage.clear()
                }
                reactionServerEpochByRoom.keys.retainAll(messagesByRoom.keys)
                if (avatarRefreshedAtMs.size > 128) {
                    avatarRefreshedAtMs.clear()
                }
                groupMembersRefreshedAtMs.keys.retainAll(groupMembersByRoom.keys)
                roomLastVisitedSeq.keys.retainAll(messagesByRoom.keys)
                if (!warmBackground) {
                    cachedCookiesByDomain.clear()
                }
                fallbackRenewTimestamp.clear()
            }

            val mediaMgr = if (mediaCacheLazy.isInitialized()) mediaCacheLazy.value else injectedMediaCache
            val storeRef = if (cacheStoreLazy.isInitialized()) cacheStoreLazy.value else injectedCacheStore
            val expectedMediaEpoch = mediaMgr?.currentIndexLifecycleEpoch()
            val expectedMmapEpoch = storeRef?.currentMmapEpoch()
            if (mediaMgr != null && !uiDestroyed) {
                mediaMgr.trimTransientCaches(aggressive = aggressive && !warmBackground)
            }
            val needsBgIo = (uiDestroyed && mediaMgr != null) || storeRef != null
            if (needsBgIo && ioScopeLazy.isInitialized()) {
                val trimJob = ioScopeLazy.value.launch {
                    if (uiDestroyed && mediaMgr != null) {
                        mediaMgr.unloadIndexForBackground(expectedEpoch = expectedMediaEpoch)
                    }
                    storeRef?.shrinkMemory(
                        releaseMmap = deepBackground,
                        expectedMmapEpoch = if (deepBackground) expectedMmapEpoch else null,
                    )
                }
                backgroundTrimIoJob.getAndSet(trimJob)?.cancel()
            }
            androidVoiceCallEngine?.trimMemory(aggressive = aggressive && !warmBackground)
            if (aggressive && bridgeClientLazy.isInitialized()) {
                val client = bridgeClientLazy.value
                if (ioScopeLazy.isInitialized()) {
                    ioScopeLazy.value.launch { runCatching { client.evictIdleConnections() } }
                } else {
                    runCatching { client.evictIdleConnections() }
                }
            }
        }
    }

    fun closeRoom() {
        val closingRoomId = selectedRoomId
        if (closingRoomId != null) {
            if (AiAssistantIds.isAiAssistantRoom(closingRoomId)) {
                markAiAssistantReadUpToLatest(pushRemote = true)
            } else {
                flushPendingDraftSync(closingRoomId)
            }
        }
        selectedRoomId = null
        replyingTo = null
        clearRemoteSearch()
        if (AiAssistantIds.isAiAssistantRoom(closingRoomId)) {
            syncVirtualAiAssistantRoomAndMessages()
        }
    }

    fun openRoomAndJumpToMessage(
        roomId: Long,
        messageId: String,
        roomNameHint: String? = null,
    ) {
        if (roomId == 0L || messageId.isBlank()) return
        if (roomById(roomId) == null) {
            val resolvedName = roomNameHint?.takeIf { it.isNotBlank() }
                ?: contactsById[roomId]?.name?.takeIf { it.isNotBlank() }
                ?: if (roomId < 0L) "群聊 ${kotlin.math.abs(roomId)}" else "QQ $roomId"
            val created = Room(
                roomId = roomId,
                roomName = resolvedName,
                utime = 0L,
            )
            rooms = rooms + created
        }
        pendingJumpTarget = roomId to messageId
        selectedTab = AppTab.ROOMS
        openRoom(roomId)
    }

    fun consumePendingJumpTarget(roomId: Long): String? {
        val target = pendingJumpTarget ?: return null
        if (target.first != roomId) return null
        pendingJumpTarget = null
        return target.second
    }

    fun openContact(contact: ContactItem) {
        if (roomById(contact.id) == null) {
            val created = Room(
                roomId = contact.id,
                roomName = contact.name,
                utime = System.currentTimeMillis(),
                memberCount = contact.memberCount,
                online = contact.online,
                lastMessage = LastMessage(content = "开始新的会话", timestamp = "刚刚"),
            )
            rooms = listOf(created) + rooms
            persistRooms(rooms)
            if (sessionState is BridgeSessionState.Connected) {
                bridgeClient.addRoom(created)
            }
        }
        selectedTab = AppTab.ROOMS
        openRoom(contact.id)
    }

    fun openPrivateChat(userId: Long, fallbackName: String = "") {
        if (userId <= 0L) return
        if (roomById(userId) == null) {
            val contact = contactsById[userId]?.takeUnless { it.isGroup }
            val resolvedName = contact?.name?.takeIf { it.isNotBlank() }
                ?: fallbackName.trim().ifBlank { userId.toString() }
            val created = Room(
                roomId = userId,
                roomName = resolvedName,
                utime = System.currentTimeMillis(),
                online = contact?.online,
                lastMessage = LastMessage(content = "开始新的会话", timestamp = "刚刚"),
            )
            rooms = listOf(created) + rooms
            persistRooms(rooms)
            if (sessionState is BridgeSessionState.Connected) {
                bridgeClient.addRoom(created)
            }
        }
        selectedTab = AppTab.ROOMS
        openRoom(userId)
    }

    fun selectFilter(filter: String) {
        if (selectedFilter != filter) {
            selectedFilter = filter
        }
    }

    fun updateRoomQuery(query: String) {
        if (roomQuery != query) {
            roomQuery = query
        }
    }

    fun updateContactQuery(query: String) {
        if (contactQuery != query) {
            contactQuery = query
        }
    }

    fun startReply(message: Message?) {
        if (replyingTo != message) {
            replyingTo = message
        }
        val targetRoomId = message?.roomId ?: selectedRoomId ?: return
        val nextReply = message?.let(DraftReplyRef::fromMessage)
        val existing = draftRecordsByRoom[targetRoomId]
        val currentReply = existing?.takeIf { it.isActive }?.replyTo
        if (currentReply != nextReply) {
            mutateLocalDraft(
                roomId = targetRoomId,
                text = existing?.takeIf { it.isActive }?.text.orEmpty(),
                replyTo = nextReply,
                mentions = existing?.takeIf { it.isActive }?.atMentions.orEmpty(),
                immediateSync = false,
            )
        }
    }

    fun draftFor(roomId: Long): String = draftByRoom[roomId].orEmpty()

    fun draftRecordFor(roomId: Long): LocalDraftRecord? =
        draftRecordsByRoom[roomId]?.takeIf { it.isActive }

    fun draftMentionsFor(roomId: Long): List<AtMention> =
        draftRecordFor(roomId)?.atMentions.orEmpty()

    fun externalDraftRevisionFor(roomId: Long): Long =
        draftExternalRevisionByRoom[roomId] ?: 0L

    fun recentlyClearedDraftFor(roomId: Long): RecentlyClearedDraft? =
        recentlyClearedDraftByRoom[roomId]

    fun updateDraft(roomId: Long, text: String) {
        if (roomId == 0L) return
        if (text.isNotEmpty()) {
            val cleared = recentlyClearedDraftByRoom[roomId]
            if (cleared != null && text.trim() != cleared.text.trim()) {
                recentlyClearedDraftByRoom.remove(roomId)
            }
        }
        val currentText = draftByRoom[roomId].orEmpty()
        val existing = draftRecordsByRoom[roomId]
        if (currentText == text && (text.isNotEmpty() || existing == null || !existing.isActive || existing.replyTo != null)) {
            return
        }
        mutateLocalDraft(
            roomId = roomId,
            text = text,
            replyTo = existing?.takeIf { it.isActive }?.replyTo,
            mentions = existing?.takeIf { it.isActive }?.atMentions.orEmpty(),
            immediateSync = false,
        )
    }

    fun updateDraftMentions(roomId: Long, mentions: List<AtMention>) {
        if (roomId == 0L) return
        val existing = draftRecordsByRoom[roomId]?.takeIf { it.isActive } ?: return
        val normalized = ChatDraftCodec.normalizeMentions(existing.text, mentions)
        if (existing.atMentions == normalized) return
        mutateLocalDraft(
            roomId = roomId,
            text = existing.text,
            replyTo = existing.replyTo,
            mentions = normalized,
            immediateSync = false,
        )
    }

    fun clearDraftForSentMessage(roomId: Long, clearText: Boolean = true, clearReply: Boolean = true) {
        clearDraftAfterSend(roomId, clearText = clearText, clearReply = clearReply)
    }

    private fun clearDraftAfterSend(roomId: Long, clearText: Boolean, clearReply: Boolean) {
        if (roomId == 0L) return
        val existing = draftRecordsByRoom[roomId]?.takeIf { it.isActive }
        val clearedText = if (clearText) {
            existing?.text?.ifEmpty { draftByRoom[roomId].orEmpty() } ?: draftByRoom[roomId].orEmpty()
        } else {
            ""
        }
        val nowMs = System.currentTimeMillis()
        val clearedUpdatedAt = maxOf(nowMs, (existing?.updatedAt ?: 0L) + 1L)
        if (clearText) {
            draftPushJobs.remove(roomId)?.cancel()
            if (clearedText.isNotBlank()) {
                recentlyClearedDraftByRoom[roomId] = RecentlyClearedDraft(
                    text = clearedText,
                    clearedAtMs = nowMs,
                    updatedAt = clearedUpdatedAt,
                )
            }
        }
        if (existing == null) {
            if (clearText) {
                updatePlainDraftMapForRoom(roomId, "")
                bumpExternalDraftRevisions(listOf(roomId))
            }
            return
        }
        val nextText = if (clearText) "" else existing.text
        val nextReply = if (clearReply) null else existing.replyTo
        val nextMentions = if (clearText) emptyList() else existing.atMentions
        mutateLocalDraft(
            roomId = roomId,
            text = nextText,
            replyTo = nextReply,
            mentions = nextMentions,
            immediateSync = true,
        )
        if (clearText) {
            bumpExternalDraftRevisions(listOf(roomId))
        }
    }

    private fun resolveDraftReplyMessage(
        roomId: Long,
        replyRef: DraftReplyRef? = draftRecordFor(roomId)?.replyTo,
    ): Message? {
        val ref = replyRef ?: return null
        val cached = messagesByRoom[roomId]?.firstOrNull { it.id == ref.messageId }
        return cached ?: ref.toPlaceholderMessage(roomId)
    }

    private fun currentDraftBridgeKey(): String =
        normalizeBridgeSyncKey(
            bridgeClient.currentBaseUrl.ifBlank {
                activeEndpoint.ifBlank { prefsState.bridgeConfig.serverUrl }
            },
        )

    private fun bumpExternalDraftRevisions(roomIds: Collection<Long>) {
        if (roomIds.isEmpty()) return
        val next = LinkedHashMap<Long, Long>(draftExternalRevisionByRoom.size + roomIds.size).apply {
            putAll(draftExternalRevisionByRoom)
            for (rid in roomIds) {
                put(rid, (this[rid] ?: 0L) + 1L)
            }
        }
        draftExternalRevisionByRoom = next
    }

    private fun updatePlainDraftMapForRoom(roomId: Long, text: String) {
        val current = draftByRoom[roomId].orEmpty()
        if (current == text) return
        val next = if (text.isEmpty()) {
            draftByRoom - roomId
        } else {
            draftByRoom + (roomId to text)
        }
        draftByRoom = next
        latestDraftsSnapshot = next
    }

    private fun mutateLocalDraft(
        roomId: Long,
        text: String,
        replyTo: DraftReplyRef?,
        mentions: List<AtMention>,
        immediateSync: Boolean,
    ) {
        val existing = draftRecordsByRoom[roomId]
        val wasActive = existing?.isActive == true
        val cleanMentions = ChatDraftCodec.normalizeMentions(text, mentions)
        val isNowEmpty = text.isEmpty() && replyTo == null
        if (isNowEmpty && !wasActive) {
            updatePlainDraftMapForRoom(roomId, "")
            return
        }
        if (!isNowEmpty &&
            wasActive &&
            existing.text == text &&
            existing.replyTo == replyTo &&
            existing.atMentions == cleanMentions
        ) {
            return
        }
        val nextTs = maxOf(System.currentTimeMillis(), (existing?.updatedAt ?: 0L) + 1L)
        val nextRecords = if (isNowEmpty) {
            if (existing != null && (existing.syncedBridgeKey.isNotEmpty() || existing.dirty || (prefsState.bridgeDraftSync && supportsBridgeDraftSync))) {
                draftRecordsByRoom + (
                    roomId to LocalDraftRecord(
                        roomId = roomId,
                        text = "",
                        replyTo = null,
                        atMentions = emptyList(),
                        updatedAt = nextTs,
                        deleted = true,
                        dirty = true,
                        syncedBridgeKey = existing.syncedBridgeKey,
                    )
                )
            } else {
                draftRecordsByRoom - roomId
            }
        } else {
            draftRecordsByRoom + (
                roomId to LocalDraftRecord(
                    roomId = roomId,
                    text = text,
                    replyTo = replyTo,
                    atMentions = cleanMentions,
                    updatedAt = nextTs,
                    deleted = false,
                    dirty = true,
                    syncedBridgeKey = existing?.syncedBridgeKey.orEmpty(),
                )
            )
        }
        draftRecordsByRoom = nextRecords
        updatePlainDraftMapForRoom(roomId, if (isNowEmpty) "" else text)
        persistDraftRecords(nextRecords)

        if (prefsState.bridgeDraftSync && isBridgeConnected && supportsBridgeDraftSync) {
            scheduleDraftPush(
                roomId = roomId,
                delayMs = if (immediateSync) 0L else DRAFT_SYNC_DEBOUNCE_MS,
                force = true,
            )
        }
    }

    fun setBridgeDraftSyncEnabled(enabled: Boolean) {
        if (prefsState.bridgeDraftSync == enabled) return
        updatePrefs { it.copy(bridgeDraftSync = enabled) }
        if (enabled) {
            if (isBridgeConnected && supportsBridgeDraftSync) {
                scheduleDraftReconcile(100L)
            }
        } else {
            draftSyncReconcileJob?.cancel()
            draftSyncReconcileJob = null
            draftPushJobs.values.forEach { it.cancel() }
            draftPushJobs.clear()
        }
    }

    fun scheduleDraftReconcile(delayMs: Long = 200L) {
        if (!prefsState.bridgeDraftSync || !isBridgeConnected || !supportsBridgeDraftSync) return
        draftSyncReconcileJob?.cancel()
        draftSyncReconcileJob = ioScope.launch {
            if (delayMs > 0L) delay(delayMs)
            onMain {
                syncDraftsWithBridge(manual = false)
            }
        }
    }

    fun flushPendingDraftSync(roomId: Long? = null) {
        if (!prefsState.bridgeDraftSync || !isBridgeConnected || !supportsBridgeDraftSync) return
        if (roomId != null) {
            val rec = draftRecordsByRoom[roomId]
            if (rec != null && rec.dirty) {
                scheduleDraftPush(roomId = roomId, delayMs = 0L, force = true)
            }
            return
        }
        for ((rid, rec) in draftRecordsByRoom) {
            if (rec.dirty) {
                scheduleDraftPush(roomId = rid, delayMs = 0L, force = true)
            }
        }
    }

    private fun scheduleDraftPush(roomId: Long, delayMs: Long, force: Boolean) {
        draftPushJobs.remove(roomId)?.cancel()
        val job = ioScope.launch {
            if (delayMs > 0L) delay(delayMs)
            val snapshotRecord = latestDraftRecordsSnapshot[roomId] ?: return@launch
            if (!snapshotRecord.dirty) return@launch
            if (!prefsState.bridgeDraftSync || !bridgeClient.isConnected || !bridgeClient.supportsDraftSync) {
                return@launch
            }
            val bridgeKey = currentDraftBridgeKey()
            val sentUpdatedAt = snapshotRecord.updatedAt
            val res = bridgeClient.pushDraft(snapshotRecord.toChatDraft(), force = force)
            onMain {
                if (draftPushJobs[roomId] === coroutineContext[Job]) {
                    draftPushJobs.remove(roomId)
                }
                val setResult = res.getOrNull() ?: return@onMain
                val current = draftRecordsByRoom[roomId] ?: return@onMain
                if (current.updatedAt != sentUpdatedAt) {
                    return@onMain
                }
                if (setResult.applied || current.hasSameContentAs(setResult.record)) {
                    val nextRecords = if (setResult.record.isEmpty) {
                        draftRecordsByRoom - roomId
                    } else {
                        draftRecordsByRoom + (roomId to setResult.record.toSyncedLocalRecord(bridgeKey))
                    }
                    if (nextRecords != draftRecordsByRoom) {
                        draftRecordsByRoom = nextRecords
                        persistDraftRecords(nextRecords)
                    }
                } else {
                    applyRemoteDraftUpdate(
                        DraftSyncUpdateEvent(
                            revision = setResult.revision,
                            record = setResult.record,
                        ),
                    )
                }
            }
        }
        draftPushJobs[roomId] = job
    }

    fun syncDraftsWithBridge(manual: Boolean = false) {
        if (!prefsState.bridgeDraftSync && !manual) return
        if (!isBridgeConnected || !supportsBridgeDraftSync) {
            if (manual) emitToast("当前 Bifröst 不支持或未连接草稿同步")
            return
        }
        if (isSyncingDrafts) {
            pendingDraftResync = true
            return
        }
        isSyncingDrafts = true
        ioScope.launch {
            var lastError: String? = null
            try {
                do {
                    pendingDraftResync = false
                    if (!prefsState.bridgeDraftSync || !bridgeClient.isConnected || !bridgeClient.supportsDraftSync) {
                        break
                    }
                    val bridgeKey = currentDraftBridgeKey()
                    val snapshotRes = bridgeClient.fetchAllDrafts()
                    val snapshot = snapshotRes.getOrElse { err ->
                        lastError = err.message ?: "获取云端草稿失败"
                        break
                    }
                    val uploads = CompletableDeferred<List<ChatDraft>>()
                    onMain {
                        val currentLocal = draftRecordsByRoom
                        val plan = reconcileDraftSync(currentLocal, snapshot.drafts, bridgeKey)
                        val nextRecords = LinkedHashMap<Long, LocalDraftRecord>(currentLocal)
                        val externallyChanged = ArrayList<Long>()

                        for (rid in plan.removeLocalRoomIds) {
                            val prev = nextRecords.remove(rid)
                            if (prev != null && prev.isActive) {
                                externallyChanged.add(rid)
                                draftPushJobs.remove(rid)?.cancel()
                            }
                        }
                        val nowSyncMs = System.currentTimeMillis()
                        for ((rid, rec) in plan.applyLocal) {
                            if (rec.isActive && shouldSuppressStaleRemoteDraftAfterSend(
                                    recentlyCleared = recentlyClearedDraftByRoom[rid],
                                    remoteText = rec.text,
                                    remoteUpdatedAt = rec.updatedAt,
                                    nowMs = nowSyncMs,
                                )
                            ) {
                                continue
                            }
                            val prev = nextRecords[rid]
                            if (prev != null && prev.dirty && prev.updatedAt > rec.updatedAt) {
                                continue
                            }
                            nextRecords[rid] = rec
                            if (prev == null || !prev.hasSameContentAs(rec)) {
                                externallyChanged.add(rid)
                                draftPushJobs.remove(rid)?.cancel()
                            }
                        }

                        if (nextRecords != currentLocal) {
                            draftRecordsByRoom = nextRecords
                            val nextPlain = ChatDraftCodec.toPlainDraftTextMap(nextRecords)
                            if (nextPlain != draftByRoom) {
                                draftByRoom = nextPlain
                                latestDraftsSnapshot = nextPlain
                            }
                            persistDraftRecords(nextRecords)
                        }
                        if (externallyChanged.isNotEmpty()) {
                            bumpExternalDraftRevisions(externallyChanged)
                            val openId = selectedRoomId
                            if (openId != null && openId in externallyChanged) {
                                replyingTo = resolveDraftReplyMessage(openId, nextRecords[openId]?.replyTo)
                            }
                        }
                        uploads.complete(plan.uploadToRemote)
                    }

                    val toUpload = uploads.await()
                    for (draft in toUpload) {
                        if (!prefsState.bridgeDraftSync || !bridgeClient.isConnected || !bridgeClient.supportsDraftSync) {
                            break
                        }
                        val pushRes = bridgeClient.pushDraft(draft, force = false)
                        val setResult = pushRes.getOrNull() ?: continue
                        onMain {
                            val current = draftRecordsByRoom[draft.roomId] ?: return@onMain
                            if (current.updatedAt != draft.updatedAt) return@onMain
                            if (setResult.applied || current.hasSameContentAs(setResult.record)) {
                                val nextRecords = if (setResult.record.isEmpty) {
                                    draftRecordsByRoom - draft.roomId
                                } else {
                                    draftRecordsByRoom + (draft.roomId to setResult.record.toSyncedLocalRecord(bridgeKey))
                                }
                                if (nextRecords != draftRecordsByRoom) {
                                    draftRecordsByRoom = nextRecords
                                    persistDraftRecords(nextRecords)
                                }
                            } else {
                                applyRemoteDraftUpdate(
                                    DraftSyncUpdateEvent(
                                        revision = setResult.revision,
                                        record = setResult.record,
                                    ),
                                )
                            }
                        }
                    }
                } while (pendingDraftResync && !closed)
            } finally {
                onMain {
                    isSyncingDrafts = false
                    if (manual) {
                        if (lastError != null) {
                            emitToast("草稿同步失败：$lastError")
                        } else {
                            emitToast("草稿同步完成")
                        }
                    }
                }
            }
        }
    }

    internal fun applyRemoteDraftUpdate(event: DraftSyncUpdateEvent) {
        if (!prefsState.bridgeDraftSync) return
        val bridgeKey = currentDraftBridgeKey()
        if (event.clearedAll) {
            val nextRecords = LinkedHashMap<Long, LocalDraftRecord>(draftRecordsByRoom)
            val changedRooms = ArrayList<Long>()
            val iter = nextRecords.entries.iterator()
            while (iter.hasNext()) {
                val (rid, local) = iter.next()
                if (!local.dirty || local.updatedAt <= event.updatedAt) {
                    if (local.isActive) {
                        changedRooms.add(rid)
                    }
                    draftPushJobs.remove(rid)?.cancel()
                    iter.remove()
                }
            }
            if (nextRecords != draftRecordsByRoom) {
                draftRecordsByRoom = nextRecords
                val nextPlain = ChatDraftCodec.toPlainDraftTextMap(nextRecords)
                if (nextPlain != draftByRoom) {
                    draftByRoom = nextPlain
                    latestDraftsSnapshot = nextPlain
                }
                persistDraftRecords(nextRecords)
            }
            if (changedRooms.isNotEmpty()) {
                bumpExternalDraftRevisions(changedRooms)
                val openId = selectedRoomId
                if (openId != null && openId in changedRooms) {
                    replyingTo = null
                }
            }
            return
        }

        val record = event.record ?: return
        val roomId = record.roomId
        val local = draftRecordsByRoom[roomId]
        if (!record.isEmpty && shouldSuppressStaleRemoteDraftAfterSend(
                recentlyCleared = recentlyClearedDraftByRoom[roomId],
                remoteText = record.text,
                remoteUpdatedAt = record.updatedAt,
                nowMs = System.currentTimeMillis(),
            )
        ) {
            return
        }
        if (local != null && local.dirty && !record.isEmpty) {
            if (record.updatedAt < local.updatedAt) return
            if (roomId == selectedRoomId && draftPushJobs[roomId]?.isActive == true) return
        }

        if (local != null && local.hasSameContentAs(record)) {
            val nextRecords = if (record.isEmpty) {
                draftRecordsByRoom - roomId
            } else {
                draftRecordsByRoom + (
                    roomId to record.toSyncedLocalRecord(
                        bridgeKey = bridgeKey,
                        updatedAt = maxOf(local.updatedAt, record.updatedAt),
                    )
                )
            }
            if (nextRecords != draftRecordsByRoom) {
                draftRecordsByRoom = nextRecords
                persistDraftRecords(nextRecords)
            }
            return
        }

        draftPushJobs.remove(roomId)?.cancel()
        val nextRecords = if (record.isEmpty) {
            draftRecordsByRoom - roomId
        } else {
            draftRecordsByRoom + (roomId to record.toSyncedLocalRecord(bridgeKey))
        }
        draftRecordsByRoom = nextRecords
        updatePlainDraftMapForRoom(roomId, if (record.isEmpty) "" else record.text)
        persistDraftRecords(nextRecords)
        bumpExternalDraftRevisions(listOf(roomId))
        if (selectedRoomId == roomId) {
            replyingTo = if (record.isEmpty) null else resolveDraftReplyMessage(roomId, record.replyTo)
        }
    }

    suspend fun resolveUnreadTargetMessageId(roomId: Long, unreadCount: Int): String? {
        if (!bridgeClient.isConnected || unreadCount <= 0) return null
        return bridgeClient.resolveUnreadTargetMessageId(roomId, unreadCount)
    }

    fun windowStateFor(roomId: Long): RoomMessageWindow =
        messageWindowsByRoom[roomId] ?: RoomMessageWindow(hasMoreOlder = true)

    private fun updateWindow(roomId: Long, transform: (RoomMessageWindow) -> RoomMessageWindow) {
        val current = messageWindowsByRoom[roomId] ?: RoomMessageWindow(hasMoreOlder = true)
        val next = transform(current)
        if (next == current) return
        messageWindowsByRoom = messageWindowsByRoom + (roomId to next)
    }

    private fun applyDeletedToBufferedMessages(
        buffers: MutableMap<Long, MutableList<Message>>,
        messageId: String,
        excludedRoomIds: Set<Long> = emptySet(),
    ) {
        buffers.forEach { (rid, buf) ->
            if (rid in excludedRoomIds) return@forEach
            for (i in buf.indices) {
                val msg = buf[i]
                if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId)) {
                    buf[i] = msg.copy(
                        deleted = true,
                        reveal = if (msg.deleted) msg.reveal else false,
                        reactions = emptyList(),
                    )
                }
            }
        }
    }

    private fun applyDeletedToCachedTail(
        cache: MutableMap<Long, List<Message>>,
        messageId: String,
        excludedRoomIds: Set<Long> = emptySet(),
    ) {
        for ((rid, list) in cache.entries.toList()) {
            if (rid in excludedRoomIds) continue
            var changed = false
            val updated = list.map { msg ->
                if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId)) {
                    changed = true
                    msg.copy(
                        deleted = true,
                        reveal = if (msg.deleted) msg.reveal else false,
                        reactions = emptyList(),
                    )
                } else {
                    msg
                }
            }
            if (changed) cache[rid] = updated
        }
    }

    private fun reattachToLiveTailForOutgoing(roomId: Long) {
        val win = windowStateFor(roomId)
        if (!win.hasMoreNewer) return
        val existingPending = messagesByRoom[roomId].orEmpty().filter { it.id.startsWith("pending-") }
        val cachedTail = liveTailCacheByRoom.remove(roomId).orEmpty()
        val deferred = deferredIncomingByRoom.remove(roomId).orEmpty()
        clearDeferredMentions(roomId)
        val restored = MessageWindowReducer.sortAndDedupe(cachedTail + deferred + existingPending)
        if (restored.isNotEmpty()) {
            messagesByRoom = messagesByRoom + (roomId to restored)
        }
        updateWindow(roomId) {
            it.copy(
                hasMoreNewer = false,
                deferredIncomingCount = 0,
                isLoadingOlder = false,
                isLoadingNewer = false,
                olderLoadError = null,
                newerLoadError = null,
                generation = it.generation + 1L,
            )
        }
        if (restored.isEmpty() && bridgeClient.isConnected) {
            loadInitialMessages(roomId)
        }
    }

    suspend fun loadMessagesAround(roomId: Long, messageId: String): Boolean {
        val initialList = messagesByRoom[roomId].orEmpty()
        if (initialList.any { MessageIdMatcher.isEquivalent(it.id, messageId) }) return true

        val reqGenDeferred = CompletableDeferred<Long>()
        onMain {
            if (selectedRoomId == roomId) {
                openRoomPostJob?.cancel()
                openRoomPostJob = null
            }
            val nextGen = windowStateFor(roomId).generation + 1L
            updateWindow(roomId) {
                it.copy(
                    isJumping = true,
                    isLoadingOlder = false,
                    isLoadingNewer = false,
                    olderLoadError = null,
                    newerLoadError = null,
                    generation = nextGen,
                )
            }
            reqGenDeferred.complete(nextGen)
        }
        val reqGen = reqGenDeferred.await()

        val online = bridgeClient.isConnected
        val aroundResult: Result<List<Message>> = if (online) {
            bridgeClient.fetchMessagesAround(
                roomId = roomId,
                messageId = messageId,
                before = MessageWindowReducer.JUMP_AROUND_BEFORE,
                after = MessageWindowReducer.JUMP_AROUND_AFTER,
            )
        } else {
            val localAround = withContext(Dispatchers.IO) {
                cacheStore?.loadMessagesAround(
                    roomId = roomId,
                    messageId = messageId,
                    before = MessageWindowReducer.JUMP_AROUND_BEFORE,
                    after = MessageWindowReducer.JUMP_AROUND_AFTER,
                ).orEmpty()
            }
            Result.success(localAround)
        }

        var found = false
        aroundResult.onSuccess { around ->
            val snapshotDeferred = CompletableDeferred<Pair<Triple<List<Message>, RoomMessageWindow, Set<String>>, List<Message>>?>()
            onMain {
                val curWin = windowStateFor(roomId)
                if (curWin.generation != reqGen) {
                    snapshotDeferred.complete(null)
                    return@onMain
                }
                val current = messagesByRoom[roomId].orEmpty()
                if (!curWin.hasMoreNewer && current.isNotEmpty()) {
                    val existingTail = liveTailCacheByRoom[roomId].orEmpty()
                    liveTailCacheByRoom[roomId] = MessageWindowReducer.sortAndDedupe(existingTail + current)
                        .filterNot { it.id.startsWith("pending-") }
                        .takeLast(40)
                }
                val liveTailSnapshot = buildList {
                    addAll(liveTailCacheByRoom[roomId].orEmpty())
                    addAll(deferredIncomingByRoom[roomId].orEmpty())
                }
                val knownLiveTailIds = buildSet {
                    liveTailSnapshot.forEach { if (it.id.isNotBlank()) add(it.id) }
                    if (!curWin.hasMoreNewer) {
                        current.forEach { if (it.id.isNotBlank() && !it.id.startsWith("pending-")) add(it.id) }
                    }
                }
                snapshotDeferred.complete(Triple(current, curWin, knownLiveTailIds) to liveTailSnapshot)
            }
            val snapshot = snapshotDeferred.await()
            if (snapshot == null) {
                found = false
            } else {
                val (triple, liveTailSnapshot) = snapshot
                val (current, curWin, knownLiveTailIds) = triple
                val res = withContext(Dispatchers.Default) {
                    MessageWindowReducer.applyAroundWindow(
                        current = current,
                        currentWindow = curWin,
                        aroundPage = around,
                        targetMessageId = messageId,
                        beforeRequested = MessageWindowReducer.JUMP_AROUND_BEFORE,
                        afterRequested = MessageWindowReducer.JUMP_AROUND_AFTER,
                        knownLiveTailIds = knownLiveTailIds,
                        isAuthoritativeRemote = online,
                        liveTailSnapshot = liveTailSnapshot,
                    )
                }
                val done = CompletableDeferred<Boolean>()
                onMain {
                    val latestWin = windowStateFor(roomId)
                    if (latestWin.generation != reqGen) {
                        done.complete(false)
                        return@onMain
                    }
                    if (res.targetFound) {
                        messagesByRoom = messagesByRoom + (roomId to res.messages)
                        if (online && around.isNotEmpty()) {
                            persistRoomMessages(roomId, around)
                        }
                        if (!res.hasMoreNewer) {
                            deferredIncomingByRoom.remove(roomId)
                            liveTailCacheByRoom.remove(roomId)
                            clearDeferredMentions(roomId)
                        }
                        updateWindow(roomId) {
                            it.copy(
                                isJumping = false,
                                isLoadingOlder = false,
                                isLoadingNewer = false,
                                olderLoadError = null,
                                newerLoadError = null,
                                hasMoreOlder = res.hasMoreOlder,
                                hasMoreNewer = res.hasMoreNewer,
                                generation = it.generation + 1L,
                                deferredIncomingCount = if (res.hasMoreNewer) it.deferredIncomingCount else 0,
                            )
                        }
                    } else {
                        updateWindow(roomId) { it.copy(isJumping = false) }
                    }
                    done.complete(res.targetFound)
                }
                found = done.await()
            }
        }.onFailure { err ->
            onMain {
                val curWin = windowStateFor(roomId)
                if (curWin.generation == reqGen) {
                    updateWindow(roomId) { it.copy(isJumping = false) }
                    emitToast(err.message ?: "定位云端消息失败")
                }
            }
        }
        return found
    }

    suspend fun returnToLatest(roomId: Long): Boolean {
        if (!windowStateFor(roomId).hasMoreNewer) return true
        val immediateDeferred = CompletableDeferred<Pair<Long, Boolean>>()
        onMain {
            val nextGen = windowStateFor(roomId).generation + 1L
            val cachedTail = liveTailCacheByRoom[roomId].orEmpty()
            val deferred = deferredIncomingByRoom[roomId].orEmpty()
            if (cachedTail.isNotEmpty() || deferred.isNotEmpty()) {
                val instant = MessageWindowReducer.sortAndDedupe(cachedTail + deferred)
                messagesByRoom = messagesByRoom + (roomId to instant)
                liveTailCacheByRoom.remove(roomId)
                deferredIncomingByRoom.remove(roomId)
                clearDeferredMentions(roomId)
                updateWindow(roomId) {
                    it.copy(
                        isJumping = false,
                        hasMoreNewer = false,
                        hasMoreOlder = it.hasMoreOlder || instant.size >= MessageWindowReducer.BRIDGE_PAGE_SIZE,
                        isLoadingOlder = false,
                        isLoadingNewer = false,
                        olderLoadError = null,
                        newerLoadError = null,
                        deferredIncomingCount = 0,
                        generation = nextGen,
                    )
                }
                immediateDeferred.complete(nextGen to true)
            } else {
                updateWindow(roomId) {
                    it.copy(
                        isJumping = true,
                        isLoadingOlder = false,
                        isLoadingNewer = false,
                        olderLoadError = null,
                        newerLoadError = null,
                        generation = nextGen,
                    )
                }
                immediateDeferred.complete(nextGen to false)
            }
        }
        val (reqGen, restoredImmediately) = immediateDeferred.await()

        if (restoredImmediately) {
            if (bridgeClient.isConnected) {
                ioScope.launch {
                    val res = bridgeClient.fetchMessages(roomId)
                    res.onSuccess { fetched ->
                        if (fetched.isEmpty()) return@onSuccess
                        onMain {
                            val curWin = windowStateFor(roomId)
                            if (curWin.generation != reqGen || curWin.hasMoreNewer) return@onMain
                            val current = messagesByRoom[roomId].orEmpty()
                            val merged = mergeFetchedInitialMessages(roomId, current, fetched)
                            messagesByRoom = messagesByRoom + (roomId to merged)
                            persistRoomMessages(roomId, fetched)
                            updateWindow(roomId) {
                                it.copy(hasMoreOlder = fetched.size >= MessageWindowReducer.BRIDGE_PAGE_SIZE)
                            }
                            if (appForegroundState) {
                                fetched.lastOrNull()?.let { last ->
                                    if (last.id.isNotBlank()) bridgeClient.reportRead(last.id)
                                }
                            }
                        }
                    }
                }
            }
            return true
        }

        if (bridgeClient.isConnected) {
            val res = bridgeClient.fetchMessages(roomId)
            val done = CompletableDeferred<Boolean>()
            onMain {
                if (windowStateFor(roomId).generation != reqGen) {
                    done.complete(false)
                    return@onMain
                }
                res.onSuccess { fetched ->
                    val deferred = deferredIncomingByRoom.remove(roomId).orEmpty()
                    val cachedTail = liveTailCacheByRoom.remove(roomId).orEmpty()
                    clearDeferredMentions(roomId)
                    val merged = if (fetched.isNotEmpty()) {
                        val base = mergeFetchedInitialMessages(roomId, cachedTail, fetched)
                        MessageWindowReducer.sortAndDedupe(base + deferred)
                    } else {
                        MessageWindowReducer.sortAndDedupe(cachedTail + deferred)
                    }
                    if (merged.isNotEmpty()) {
                        messagesByRoom = messagesByRoom + (roomId to merged)
                    }
                    if (fetched.isNotEmpty()) {
                        persistRoomMessages(roomId, fetched)
                    }
                    updateWindow(roomId) {
                        it.copy(
                            isJumping = false,
                            hasMoreNewer = false,
                            hasMoreOlder = fetched.size >= MessageWindowReducer.BRIDGE_PAGE_SIZE,
                            deferredIncomingCount = 0,
                        )
                    }
                    if (appForegroundState) {
                        fetched.lastOrNull()?.let { last ->
                            if (last.id.isNotBlank()) bridgeClient.reportRead(last.id)
                        }
                    }
                    done.complete(true)
                }.onFailure { err ->
                    val deferred = deferredIncomingByRoom.remove(roomId).orEmpty()
                    val cachedTail = liveTailCacheByRoom.remove(roomId).orEmpty()
                    clearDeferredMentions(roomId)
                    val fallback = MessageWindowReducer.sortAndDedupe(cachedTail + deferred)
                    if (fallback.isNotEmpty()) {
                        messagesByRoom = messagesByRoom + (roomId to fallback)
                    }
                    updateWindow(roomId) {
                        it.copy(
                            isJumping = false,
                            hasMoreNewer = false,
                            deferredIncomingCount = 0,
                        )
                    }
                    emitToast(err.message ?: "返回最新消息失败")
                    done.complete(true)
                }
            }
            return done.await()
        }

        val cachedTailEmpty = liveTailCacheByRoom[roomId].isNullOrEmpty()
        val localRecent = if (cachedTailEmpty) {
            withContext(Dispatchers.IO) { cacheStore?.loadRecentMessages(roomId, 60).orEmpty() }
        } else {
            emptyList()
        }
        val done = CompletableDeferred<Boolean>()
        onMain {
            if (windowStateFor(roomId).generation != reqGen) {
                done.complete(false)
                return@onMain
            }
            val deferred = deferredIncomingByRoom.remove(roomId).orEmpty()
            val cachedTail = liveTailCacheByRoom.remove(roomId).orEmpty()
            clearDeferredMentions(roomId)
            val merged = MessageWindowReducer.sortAndDedupe(
                (if (cachedTail.isNotEmpty()) cachedTail else localRecent) + deferred,
            )
            if (merged.isNotEmpty()) {
                messagesByRoom = messagesByRoom + (roomId to merged)
            }
            updateWindow(roomId) {
                it.copy(
                    isJumping = false,
                    hasMoreNewer = false,
                    hasMoreOlder = true,
                    deferredIncomingCount = 0,
                )
            }
            done.complete(true)
        }
        return done.await()
    }

    fun filteredRooms(): List<Room> {
        val curRooms = rooms
        val curGroups = chatGroups
        val curContacts = contacts
        val curFilter = selectedFilter
        val rawQuery = roomQuery
        val mode = effectiveNotificationMode
        val threshold = prefsState.notifyPriority.coerceIn(1, 5)
        val includeMutedInUnread = prefsState.includeMutedInUnread
        val cached = filteredRoomsCache
        if (cached != null &&
            cached.roomsRef === curRooms &&
            cached.groupsRef === curGroups &&
            cached.contactsRef === curContacts &&
            cached.filter == curFilter &&
            cached.query == rawQuery &&
            cached.mode == mode &&
            cached.notifyPriority == threshold &&
            cached.includeMutedInUnread == includeMutedInUnread
        ) {
            return cached.result
        }
        val q = rawQuery.trim().lowercase()
        val group = if (curFilter != "全部" && curFilter != "未读" && curFilter != "群聊" && curFilter != "私聊") {
            curGroups.firstOrNull { it.name == curFilter }
        } else {
            null
        }
        val groupRoomSet = group?.rooms?.toHashSet()
        val lookup = resolveContactLookup()
        val hideAssistantInFlatList = mode == NotificationMode.QQ_NATIVE &&
            q.isEmpty() &&
            (curFilter == "全部" || curFilter == "未读")
        val filtered = ArrayList<Room>(curRooms.size)
        for (room in curRooms) {
            if (hideAssistantInFlatList && room.isInGroupAssistantIn(mode) && !room.isPinned) {
                continue
            }
            val matchesFilter = when {
                curFilter == "全部" -> true
                curFilter == "未读" -> room.isCountedAsUnreadIn(
                    mode = mode,
                    notifyPriority = threshold,
                    includeMutedInUnread = includeMutedInUnread,
                    requireUnreadCount = false,
                )
                curFilter == "群聊" -> room.isGroup
                curFilter == "私聊" -> !room.isGroup
                group != null -> (group.includeAllPersonal && !room.isGroup) || (groupRoomSet != null && room.roomId in groupRoomSet)
                else -> true
            }
            if (!matchesFilter) continue
            val matchesQuery = q.isEmpty() ||
                UserSearchMatcher.matchesRoom(
                    room = room,
                    query = q,
                    contact = lookup.contactsById[room.roomId],
                    remarkByUserId = lookup.remarksByUserId,
                )
            if (matchesQuery) {
                filtered.add(room)
            }
        }
        filtered.sortWith(ROOM_DISPLAY_ORDER)
        filteredRoomsCache = FilteredRoomsCache(
            roomsRef = curRooms,
            groupsRef = curGroups,
            contactsRef = curContacts,
            filter = curFilter,
            query = rawQuery,
            mode = mode,
            notifyPriority = threshold,
            includeMutedInUnread = includeMutedInUnread,
            result = filtered,
        )
        return filtered
    }

    fun firstFilteredRoomId(): Long? {
        val curRooms = rooms
        val curGroups = chatGroups
        val curContacts = contacts
        val curFilter = selectedFilter
        val rawQuery = roomQuery
        val mode = effectiveNotificationMode
        val threshold = prefsState.notifyPriority.coerceIn(1, 5)
        val includeMutedInUnread = prefsState.includeMutedInUnread
        val fullCached = filteredRoomsCache
        if (fullCached != null &&
            fullCached.roomsRef === curRooms &&
            fullCached.groupsRef === curGroups &&
            fullCached.contactsRef === curContacts &&
            fullCached.filter == curFilter &&
            fullCached.query == rawQuery &&
            fullCached.mode == mode &&
            fullCached.notifyPriority == threshold &&
            fullCached.includeMutedInUnread == includeMutedInUnread
        ) {
            return fullCached.result.firstOrNull()?.roomId
        }
        val cached = firstFilteredRoomCache
        if (cached != null &&
            cached.roomsRef === curRooms &&
            cached.groupsRef === curGroups &&
            cached.contactsRef === curContacts &&
            cached.filter == curFilter &&
            cached.query == rawQuery &&
            cached.mode == mode &&
            cached.notifyPriority == threshold &&
            cached.includeMutedInUnread == includeMutedInUnread
        ) {
            return cached.result
        }
        val q = rawQuery.trim().lowercase()
        val group = if (curFilter != "全部" && curFilter != "未读" && curFilter != "群聊" && curFilter != "私聊") {
            curGroups.firstOrNull { it.name == curFilter }
        } else {
            null
        }
        val groupRoomSet = group?.rooms?.toHashSet()
        val lookup = resolveContactLookup()
        val hideAssistantInFlatList = mode == NotificationMode.QQ_NATIVE &&
            q.isEmpty() &&
            (curFilter == "全部" || curFilter == "未读")
        var bestRoom: Room? = null
        for (room in curRooms) {
            if (hideAssistantInFlatList && room.isInGroupAssistantIn(mode) && !room.isPinned) {
                continue
            }
            val matchesFilter = when {
                curFilter == "全部" -> true
                curFilter == "未读" -> room.isCountedAsUnreadIn(
                    mode = mode,
                    notifyPriority = threshold,
                    includeMutedInUnread = includeMutedInUnread,
                    requireUnreadCount = false,
                )
                curFilter == "群聊" -> room.isGroup
                curFilter == "私聊" -> !room.isGroup
                group != null -> (group.includeAllPersonal && !room.isGroup) || (groupRoomSet != null && room.roomId in groupRoomSet)
                else -> true
            }
            if (!matchesFilter) continue
            val matchesQuery = q.isEmpty() ||
                UserSearchMatcher.matchesRoom(
                    room = room,
                    query = q,
                    contact = lookup.contactsById[room.roomId],
                    remarkByUserId = lookup.remarksByUserId,
                )
            if (!matchesQuery) continue
            val cur = bestRoom
            if (cur == null ||
                (room.isPinned && !cur.isPinned) ||
                (room.isPinned == cur.isPinned && room.utime > cur.utime)
            ) {
                bestRoom = room
            }
        }
        val bestId = bestRoom?.roomId
        firstFilteredRoomCache = FirstFilteredRoomCache(
            roomsRef = curRooms,
            groupsRef = curGroups,
            contactsRef = curContacts,
            filter = curFilter,
            query = rawQuery,
            mode = mode,
            notifyPriority = threshold,
            includeMutedInUnread = includeMutedInUnread,
            result = bestId,
        )
        return bestId
    }

    fun groupAssistantRooms(): List<Room> {
        val mode = effectiveNotificationMode
        if (mode != NotificationMode.QQ_NATIVE) return emptyList()
        val curRooms = rooms
        val cached = groupAssistantCache
        if (cached != null && cached.roomsRef === curRooms && cached.mode == mode) {
            return cached.result
        }
        val result = ArrayList<Room>()
        for (room in curRooms) {
            if (room.isInGroupAssistantIn(mode)) {
                result.add(room)
            }
        }
        result.sortWith(ROOM_DISPLAY_ORDER)
        groupAssistantCache = GroupAssistantCache(curRooms, mode, result)
        return result
    }

    fun messagesFor(roomId: Long): List<Message> = messagesByRoom[roomId].orEmpty()

    fun totalUnreadCount(): Int {
        val curRooms = rooms
        val mode = effectiveNotificationMode
        val threshold = prefsState.notifyPriority.coerceIn(1, 5)
        val includeMutedInUnread = prefsState.includeMutedInUnread
        val cached = totalUnreadCountCache
        if (cached != null &&
            cached.roomsRef === curRooms &&
            cached.mode == mode &&
            cached.notifyPriority == threshold &&
            cached.includeMutedInUnread == includeMutedInUnread
        ) {
            return cached.count
        }
        var sum = 0
        for (room in curRooms) {
            if (room.isCountedAsUnreadIn(
                    mode = mode,
                    notifyPriority = threshold,
                    includeMutedInUnread = includeMutedInUnread,
                    requireUnreadCount = true,
                )
            ) {
                sum += room.unreadCount
            }
        }
        totalUnreadCountCache = UnreadCountCache(
            roomsRef = curRooms,
            mode = mode,
            notifyPriority = threshold,
            includeMutedInUnread = includeMutedInUnread,
            count = sum,
        )
        return sum
    }

    /** 底部“聊天”标签未读气泡计数：遵循「统计免打扰会话的未读」设置。 */
    fun notifyUnreadSessionCount(): Int {
        val curRooms = rooms
        val mode = effectiveNotificationMode
        val threshold = prefsState.notifyPriority.coerceIn(1, 5)
        val includeMutedInUnread = prefsState.includeMutedInUnread
        val cached = notifyUnreadSessionCache
        if (cached != null &&
            cached.roomsRef === curRooms &&
            cached.mode == mode &&
            cached.threshold == threshold &&
            cached.includeMutedInUnread == includeMutedInUnread
        ) {
            return cached.count
        }
        var count = 0
        for (room in curRooms) {
            if (room.isCountedAsUnreadIn(
                    mode = mode,
                    notifyPriority = threshold,
                    includeMutedInUnread = includeMutedInUnread,
                    requireUnreadCount = true,
                )
            ) {
                count++
            }
        }
        notifyUnreadSessionCache = NotifyUnreadSessionCache(
            roomsRef = curRooms,
            mode = mode,
            threshold = threshold,
            includeMutedInUnread = includeMutedInUnread,
            count = count,
        )
        return count
    }

    fun loadInitialMessages(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            syncVirtualAiAssistantRoomAndMessages()
            return
        }
        val curWin = windowStateFor(roomId)
        if (curWin.isInitialLoading || curWin.hasMoreNewer || curWin.isJumping) return
        val reqGen = curWin.generation
        val activeRoomId = selectedRoomId
        updateWindow(roomId) { it.copy(isInitialLoading = true, olderLoadError = null) }
        ioScope.launch {
            var result = bridgeClient.fetchMessages(roomId)
            if (result.isFailure && bridgeClient.isConnected && activeRoomId == roomId) {
                result = bridgeClient.fetchMessages(roomId)
            }
            onMain {
                val latestWin = windowStateFor(roomId)
                if (latestWin.generation != reqGen) {
                    if (latestWin.isInitialLoading) {
                        updateWindow(roomId) { it.copy(isInitialLoading = false) }
                    }
                    loadGroupMetaAfterOpen(roomId)
                    return@onMain
                }
                result.onSuccess { fetched ->
                    roomLoadedAtMs[roomId] = System.currentTimeMillis()
                    val existing = messagesByRoom[roomId].orEmpty()
                    val merged = mergeFetchedInitialMessages(roomId, existing, fetched)
                    deferredIncomingByRoom.remove(roomId)
                    liveTailCacheByRoom.remove(roomId)
                    clearDeferredMentions(roomId)
                    messagesByRoom = messagesByRoom + (roomId to merged)
                    reconcileRoomPreviewFromMessages(roomId, merged)
                    persistRoomMessages(roomId, fetched)
                    val prevHasMoreOlder = latestWin.hasMoreOlder
                    updateWindow(roomId) {
                        it.copy(
                            isInitialLoading = false,
                            hasMoreOlder = fetched.size >= MessageWindowReducer.BRIDGE_PAGE_SIZE ||
                                (merged.size > fetched.size && prevHasMoreOlder),
                            hasMoreNewer = false,
                            deferredIncomingCount = 0,
                            olderLoadError = null,
                            newerLoadError = null,
                        )
                    }
                    if (appForegroundState) {
                        fetched.lastOrNull()?.let { last ->
                            if (last.id.isNotBlank()) bridgeClient.reportRead(last.id)
                        }
                    }
                }.onFailure { err ->
                    updateWindow(roomId) { it.copy(isInitialLoading = false) }
                    if (selectedRoomId == roomId) {
                        emitToast(err.message ?: "拉取消息失败")
                    }
                }
                loadGroupMetaAfterOpen(roomId)
            }
        }
    }

    fun loadOlderMessages(
        roomId: Long,
        viewportNewestChronoIndex: Int? = null,
        forceRetry: Boolean = false,
    ) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return
        val win = windowStateFor(roomId)
        if (win.isLoadingOlder || win.isJumping || !win.hasMoreOlder) return
        if (!forceRetry && win.olderLoadError != null) return
        val current = messagesByRoom[roomId].orEmpty()
        val earliest = current.firstOrNull { !it.id.startsWith("pending-") }
            ?: current.firstOrNull()
            ?: return
        val reqGen = win.generation
        updateWindow(roomId) { it.copy(isLoadingOlder = true, olderLoadError = null) }
        ioScope.launch {
            val online = bridgeClient.isConnected
            val result: Result<List<Message>> = if (online) {
                bridgeClient.fetchMessages(roomId, beforeTime = earliest.time, beforeId = earliest.id)
            } else {
                val existingIds = current.mapTo(HashSet()) { it.id }
                val localOlder = cacheStore?.loadMessagesBefore(
                    roomId = roomId,
                    beforeTime = earliest.time,
                    excludeIds = existingIds,
                    limit = MessageWindowReducer.LOCAL_PAGE_SIZE,
                    beforeId = earliest.id,
                ).orEmpty()
                Result.success(localOlder)
            }
            onMain {
                val latestWin = windowStateFor(roomId)
                if (latestWin.generation != reqGen) return@onMain
                result.onSuccess { older ->
                    val latestCurrent = messagesByRoom[roomId].orEmpty()
                    val mergeRes = MessageWindowReducer.mergeOlderPage(
                        current = latestCurrent,
                        olderPage = older,
                        viewportNewestChronoIndex = viewportNewestChronoIndex,
                    )
                    if (mergeRes.trimmedNewerCount > 0 &&
                        liveTailCacheByRoom[roomId].isNullOrEmpty() &&
                        !latestWin.hasMoreNewer
                    ) {
                        liveTailCacheByRoom[roomId] = latestCurrent
                            .filterNot { it.id.startsWith("pending-") }
                            .takeLast(40)
                    }
                    messagesByRoom = messagesByRoom + (roomId to mergeRes.messages)
                    if (online && older.isNotEmpty()) {
                        persistRoomMessages(roomId, older)
                    }
                    val expectedSize = if (online) {
                        MessageWindowReducer.BRIDGE_PAGE_SIZE
                    } else {
                        MessageWindowReducer.LOCAL_PAGE_SIZE
                    }
                    val stillHasOlder = mergeRes.addedCount > 0 && older.size >= expectedSize
                    updateWindow(roomId) {
                        it.copy(
                            isLoadingOlder = false,
                            hasMoreOlder = stillHasOlder,
                            hasMoreNewer = it.hasMoreNewer || mergeRes.trimmedNewerCount > 0,
                            olderLoadError = null,
                        )
                    }
                }.onFailure { err ->
                    val msg = err.message ?: "加载更早消息失败"
                    updateWindow(roomId) {
                        it.copy(isLoadingOlder = false, olderLoadError = msg)
                    }
                    if (forceRetry) {
                        emitToast(msg)
                    }
                }
            }
        }
    }

    fun loadNewerMessages(
        roomId: Long,
        viewportOldestChronoIndex: Int? = null,
        forceRetry: Boolean = false,
    ) {
        val win = windowStateFor(roomId)
        if (win.isLoadingNewer || win.isJumping || !win.hasMoreNewer) return
        if (!forceRetry && win.newerLoadError != null) return
        val current = messagesByRoom[roomId].orEmpty()
        val latest = current.lastOrNull { !it.id.startsWith("pending-") }
            ?: current.lastOrNull()
            ?: return
        val reqGen = win.generation
        updateWindow(roomId) { it.copy(isLoadingNewer = true, newerLoadError = null) }
        ioScope.launch {
            val online = bridgeClient.isConnected
            val result: Result<List<Message>> = if (online) {
                bridgeClient.fetchMessages(roomId, afterTime = latest.time, afterId = latest.id)
            } else {
                val existingIds = current.mapTo(HashSet()) { it.id }
                val localNewer = cacheStore?.loadMessagesAfter(
                    roomId = roomId,
                    afterTime = latest.time,
                    afterId = latest.id,
                    excludeIds = existingIds,
                    limit = MessageWindowReducer.LOCAL_PAGE_SIZE,
                ).orEmpty()
                Result.success(localNewer)
            }
            onMain {
                val latestWin = windowStateFor(roomId)
                if (latestWin.generation != reqGen) return@onMain
                result.onSuccess { newer ->
                    val expectedSize = if (online) {
                        MessageWindowReducer.BRIDGE_PAGE_SIZE
                    } else {
                        MessageWindowReducer.LOCAL_PAGE_SIZE
                    }
                    val isEndOfNewer = newer.size < expectedSize
                    val deferred = deferredIncomingByRoom[roomId].orEmpty().toList()
                    val liveTail = liveTailCacheByRoom[roomId].orEmpty()
                    val mergeRes = MessageWindowReducer.mergeNewerPage(
                        current = messagesByRoom[roomId].orEmpty(),
                        newerPage = newer,
                        deferredIncoming = deferred,
                        liveTailSnapshot = liveTail,
                        isEndOfNewer = isEndOfNewer,
                        viewportOldestChronoIndex = viewportOldestChronoIndex,
                    )
                    messagesByRoom = messagesByRoom + (roomId to mergeRes.messages)
                    reconcileRoomPreviewFromMessages(roomId, mergeRes.messages)
                    if (online && newer.isNotEmpty()) {
                        persistRoomMessages(roomId, newer)
                    }
                    val reachedTail = mergeRes.reachedLiveTail || mergeRes.addedCount == 0
                    if (reachedTail) {
                        deferredIncomingByRoom.remove(roomId)
                        liveTailCacheByRoom.remove(roomId)
                        clearDeferredMentions(roomId)
                    }
                    updateWindow(roomId) {
                        it.copy(
                            isLoadingNewer = false,
                            hasMoreNewer = !reachedTail,
                            deferredIncomingCount = if (reachedTail) 0 else it.deferredIncomingCount,
                            hasMoreOlder = it.hasMoreOlder || mergeRes.trimmedOlderCount > 0,
                            newerLoadError = null,
                        )
                    }
                }.onFailure { err ->
                    val msg = err.message ?: "加载更新消息失败"
                    updateWindow(roomId) {
                        it.copy(isLoadingNewer = false, newerLoadError = msg)
                    }
                    if (forceRetry) {
                        emitToast(msg)
                    }
                }
            }
        }
    }

    private fun reloadSelectedRoomIfTailAttached() {
        val rid = selectedRoomId ?: return
        val win = windowStateFor(rid)
        if (win.hasMoreNewer || win.isJumping || win.isInitialLoading) return
        loadInitialMessages(rid)
    }

    internal fun reconcileRoomPreviewFromMessages(roomId: Long, messages: List<Message>) {
        if (messages.isEmpty()) return
        updateSingleRoom(roomId) { existing ->
            RoomPreviewReconciler.reconcileRoomWithMessages(existing, messages)
        }
    }

    internal fun applyHistorySyncProgress(progress: HistorySyncProgress) {
        if (progress.active) {
            if (suppressHistorySyncProgressUntilInactive) return
            if (progress.syncedMessages > 0 && historySyncProgress != progress) {
                historySyncProgress = progress
            }
        } else {
            val wasStopping = isStoppingHistorySync
            val hadActiveManualJob = activeHistorySyncJob?.isActive == true
            historySyncCancelTimeoutJob?.cancel()
            historySyncCancelTimeoutJob = null
            suppressHistorySyncProgressUntilInactive = false
            if (isStoppingHistorySync) isStoppingHistorySync = false
            if (historySyncProgress != null) {
                historySyncProgress = null
            }
            if (isRefreshingRooms) isRefreshingRooms = false
            if (progress.phase == "done" || progress.phase == "stopped") {
                val rid = selectedRoomId
                if (rid != null) {
                    val roomUtime = roomById(rid)?.utime ?: 0L
                    val latestLoaded = messagesByRoom[rid].orEmpty()
                        .lastOrNull { !it.id.startsWith("pending-") }
                        ?.time ?: 0L
                    if (roomUtime > latestLoaded) {
                        reloadSelectedRoomIfTailAttached()
                    }
                }
            }
            if (progress.phase == "stopped" && wasStopping && !hadActiveManualJob) {
                emitToast(
                    if (progress.syncedMessages > 0) {
                        "已停止同步历史，已保存 ${progress.syncedMessages} 条新消息"
                    } else {
                        "已停止同步历史"
                    },
                )
            }
        }
    }

    fun stopHistorySync() {
        if (!isRefreshingRooms && historySyncProgress?.active != true) return
        if (isStoppingHistorySync) return
        val sent = historySyncStopper?.invoke() ?: bridgeClient.stopHistorySync()
        if (!sent) {
            historySyncCancelTimeoutJob?.cancel()
            historySyncCancelTimeoutJob = null
            activeHistorySyncJob?.cancel()
            activeHistorySyncJob = null
            isRefreshingRooms = false
            historySyncProgress = null
            isStoppingHistorySync = false
            suppressHistorySyncProgressUntilInactive = false
            emitToast("已取消同步历史")
            return
        }
        isStoppingHistorySync = true
        emitToast("正在取消同步历史…")
        historySyncCancelTimeoutJob?.cancel()
        historySyncCancelTimeoutJob = ioScope.launch {
            delay(4_000L)
            onMain {
                if (isStoppingHistorySync) {
                    historySyncCancelTimeoutJob = null
                    activeHistorySyncJob?.cancel()
                    activeHistorySyncJob = null
                    isRefreshingRooms = false
                    historySyncProgress = null
                    isStoppingHistorySync = false
                    suppressHistorySyncProgressUntilInactive = true
                    emitToast("已取消本次历史同步")
                }
            }
        }
    }

    internal fun applyRoomHistoryProgress(progress: RoomHistoryFetchProgress) {
        val rid = progress.roomId
        if (rid == 0L) return
        if (progress.active) {
            if (progress.fetchedCount > 0) {
                if (roomHistoryProgressByRoom[rid] != progress) {
                    roomHistoryProgressByRoom = roomHistoryProgressByRoom + (rid to progress)
                }
                if (rid !in fetchingCloudHistoryRoomIds) {
                    fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds + rid
                }
            }
        } else {
            val wasStopping = rid in stoppingCloudHistoryRoomIds
            val hadLocalJob = activeRoomCloudFetchJobs.containsKey(rid)
            if (roomHistoryProgressByRoom.containsKey(rid)) {
                roomHistoryProgressByRoom = roomHistoryProgressByRoom - rid
            }
            if (wasStopping) {
                stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds - rid
            }
            if (!pendingCloudHistoryByRoom.containsKey(rid) && !hadLocalJob && rid in fetchingCloudHistoryRoomIds) {
                fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds - rid
            }
            if (progress.phase == "stopped" && wasStopping && !hadLocalJob) {
                emitToast(
                    if (progress.fetchedCount > 0) "已停止拉取，已保存 ${progress.fetchedCount} 条新消息"
                    else "已停止拉取历史",
                )
            }
        }
    }

    private fun clearCloudHistoryFetch(roomId: Long) {
        pendingCloudHistoryByRoom.remove(roomId)?.timeoutJob?.cancel()
        activeRoomCloudFetchJobs.remove(roomId)?.cancel()
        if (roomHistoryProgressByRoom.containsKey(roomId)) {
            roomHistoryProgressByRoom = roomHistoryProgressByRoom - roomId
        }
        if (roomId in stoppingCloudHistoryRoomIds) {
            stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds - roomId
        }
        if (roomId in fetchingCloudHistoryRoomIds) {
            fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds - roomId
        }
    }

    private fun clearAllCloudHistoryFetches() {
        pendingCloudHistoryByRoom.values.forEach { it.timeoutJob.cancel() }
        pendingCloudHistoryByRoom.clear()
        activeRoomCloudFetchJobs.values.forEach { it.cancel() }
        activeRoomCloudFetchJobs.clear()
        activeHistorySyncJob?.cancel()
        activeHistorySyncJob = null
        historySyncCancelTimeoutJob?.cancel()
        historySyncCancelTimeoutJob = null
        suppressHistorySyncProgressUntilInactive = false
        if (isStoppingHistorySync) isStoppingHistorySync = false
        if (historySyncProgress != null) historySyncProgress = null
        if (isRefreshingRooms) isRefreshingRooms = false
        if (roomHistoryProgressByRoom.isNotEmpty()) roomHistoryProgressByRoom = emptyMap()
        if (stoppingCloudHistoryRoomIds.isNotEmpty()) stoppingCloudHistoryRoomIds = emptySet()
        if (fetchingCloudHistoryRoomIds.isNotEmpty()) {
            fetchingCloudHistoryRoomIds = emptySet()
        }
    }

    internal fun registerPendingCloudHistoryFetch(
        roomId: Long,
        requestedLimit: Int,
        mode: CloudHistoryFetchMode,
        anchorMessageId: String,
    ) {
        pendingCloudHistoryByRoom.remove(roomId)?.timeoutJob?.cancel()
        val timeoutJob = ioScope.launch {
            delay(60_000L)
            onMain {
                if (pendingCloudHistoryByRoom.containsKey(roomId)) {
                    clearCloudHistoryFetch(roomId)
                }
            }
        }
        pendingCloudHistoryByRoom[roomId] = PendingCloudHistoryFetch(
            requestedLimit = requestedLimit,
            mode = mode,
            anchorMessageId = anchorMessageId,
            timeoutJob = timeoutJob,
        )
        fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds + roomId
    }

    internal fun applyRoomUpdate(room: Room, markRead: Boolean) {
        hasReceivedLiveSnapshot = true
        val idx = roomIndexOf(room.roomId)
        val normalizedRoom = if (!room.isGroup && (room.mention != MentionType.NONE || room.atMessageId != null)) {
            room.copy(mention = MentionType.NONE, atMessageId = null)
        } else {
            room
        }
        var nextRoom = enrichRoomMemberCount(normalizedRoom, if (idx >= 0) rooms[idx] else null)
        if (markRead &&
            appForegroundState &&
            nextRoom.roomId == selectedRoomId &&
            (nextRoom.unreadCount > 0 || nextRoom.mention != MentionType.NONE)
        ) {
            bridgeClient.clearRoomUnread(nextRoom.roomId)
            nextRoom = nextRoom.copy(unreadCount = 0, mention = MentionType.NONE, atMessageId = null)
        }
        if (idx >= 0 && nextRoom == rooms[idx]) return
        val updatedRooms = if (idx == -1) {
            ArrayList<Room>(rooms.size + 1).apply {
                add(nextRoom)
                addAll(rooms)
            }
        } else {
            ArrayList<Room>(rooms.size).apply {
                addAll(rooms)
                set(idx, nextRoom)
            }
        }
        rooms = updatedRooms
        persistRooms(updatedRooms)
    }

    internal fun seedStateForTest(
        rooms: List<Room> = this.rooms,
        chatGroups: List<ChatGroup> = this.chatGroups,
        contacts: List<ContactItem> = this.contacts,
        messagesByRoom: Map<Long, List<Message>> = this.messagesByRoom,
        lastKnownAccount: OnlineAccountInfo? = this.lastKnownAccount,
        groupMembersByRoom: Map<Long, List<GroupMember>> = this.groupMembersByRoom,
        selfProfile: SelfProfile? = this.selfProfile,
    ) {
        this.rooms = rooms
        this.chatGroups = chatGroups
        this.contacts = contacts
        this.messagesByRoom = messagesByRoom
        this.lastKnownAccount = lastKnownAccount
        this.groupMembersByRoom = groupMembersByRoom
        this.selfProfile = selfProfile
    }

    internal fun seedTransientCachesForTest(
        roamingStamps: List<StickerItem> = this.roamingStamps,
        localStickerIndex: LocalStickerIndex = this.localStickerIndex,
        aiSummaryStatesByRoom: Map<Long, AiSummaryRoomState> = this.aiSummaryStatesByRoom,
        aiChatSearchState: AiChatSearchState = this.aiChatSearchState,
        aiWorkspaceTerminalState: AiTerminalState? = this.aiWorkspaceTerminalState,
    ) {
        this.roamingStamps = roamingStamps
        this.localStickerIndex = localStickerIndex
        this.aiSummaryStatesByRoom = aiSummaryStatesByRoom
        this.aiChatSearchState = aiChatSearchState
        this.aiWorkspaceTerminalState = aiWorkspaceTerminalState
    }

    internal fun setSessionStateForTest(next: BridgeSessionState) {
        sessionState = next
    }

    internal fun seedDetachedWindowForTest(
        roomId: Long,
        windowMessages: List<Message>,
        liveTail: List<Message>,
        deferred: List<Message> = emptyList(),
    ) {
        messagesByRoom = messagesByRoom + (roomId to windowMessages)
        liveTailCacheByRoom[roomId] = liveTail
        clearDeferredMentions(roomId)
        if (deferred.isNotEmpty()) {
            deferredIncomingByRoom[roomId] = deferred.toMutableList()
            deferred.forEach { recordDeferredMentionIfNeeded(roomId, it) }
        } else {
            deferredIncomingByRoom.remove(roomId)
        }
        updateWindow(roomId) {
            it.copy(
                hasMoreOlder = true,
                hasMoreNewer = true,
                deferredIncomingCount = deferred.count { m -> !m.isSelf && !m.system && !m.deleted },
            )
        }
    }

    internal fun setWindowJumpingForTest(roomId: Long, jumping: Boolean) {
        updateWindow(roomId) { it.copy(isJumping = jumping) }
    }

    internal fun liveTailCacheForTest(roomId: Long): List<Message> =
        liveTailCacheByRoom[roomId].orEmpty()

    internal fun applyRenewMessage(roomId: Long, messageId: String, partialObj: JSONObject) {
        if (partialObj.has("emoji_reactions")) {
            bumpReactionMessageEpoch(roomId, messageId)
        }
        val baseUrl = bridgeClient.currentBaseUrl
        val selfUin = currentSelfUin()
        fun isSelfRecallRenew(msg: Message, merged: Message): Boolean {
            if (!merged.deleted || msg.system) return false
            val parsedRecall = RecallInfoFormatter.parse(merged.recallInfo)
            val isExplicitSelfRecall = RecallInfoFormatter.isRecalledBySelf(msg, merged.recallInfo, selfUin)
            val hasExplicitOtherOperator = parsedRecall != null &&
                parsedRecall.rawPlainText == null &&
                !parsedRecall.operatorQq.isNullOrBlank() &&
                !isExplicitSelfRecall
            return isExplicitSelfRecall || (!hasExplicitOtherOperator && matchesPendingSelfRecall(roomId, msg.id))
        }
        val autoRemoveIds = LinkedHashSet<String>()
        val current = messagesByRoom[roomId]
        if (current != null) {
            val matchIdx = findDuplicateMessageIndex(roomId, current, messageId)
            if (matchIdx >= 0) {
                val msg = current[matchIdx]
                val merged = BridgeJsonMapper.mergeRenewMessage(msg, partialObj, baseUrl)
                if (isSelfRecallRenew(msg, merged)) {
                    autoRemoveIds.add(msg.id)
                }
            }
        }
        deferredIncomingByRoom[roomId]?.forEach { msg ->
            if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId)) {
                val merged = BridgeJsonMapper.mergeRenewMessage(msg, partialObj, baseUrl)
                if (isSelfRecallRenew(msg, merged)) {
                    autoRemoveIds.add(msg.id)
                }
            }
        }
        liveTailCacheByRoom[roomId]?.forEach { msg ->
            if (MessageIdMatcher.isDuplicateMessageId(msg.id, messageId)) {
                val merged = BridgeJsonMapper.mergeRenewMessage(msg, partialObj, baseUrl)
                if (isSelfRecallRenew(msg, merged)) {
                    autoRemoveIds.add(msg.id)
                }
            }
        }
        if (autoRemoveIds.isNotEmpty()) {
            autoRemoveSelfRecalledMessages(roomId, autoRemoveIds.toList(), requestRemoteDelete = true)
            return
        }
        var newlyRecalled = false
        if (current != null) {
            val matchIdx = findDuplicateMessageIndex(roomId, current, messageId)
            if (matchIdx >= 0) {
                val msg = current[matchIdx]
                val merged = BridgeJsonMapper.mergeRenewMessage(msg, partialObj, baseUrl)
                if (merged != msg) {
                    if (!msg.deleted && merged.deleted) newlyRecalled = true
                    aliasUpdatedMessageMediaCache(roomId, msg, merged)
                    val updated = ArrayList<Message>(current.size).apply {
                        addAll(current)
                        set(matchIdx, merged)
                    }
                    messagesByRoom = messagesByRoom + (roomId to updated)
                    persistRoomMessages(roomId, listOf(merged))
                }
            }
        }
        deferredIncomingByRoom[roomId]?.let { buf ->
            for (i in buf.indices) {
                if (buf[i].id == messageId) {
                    val prev = buf[i]
                    val merged = BridgeJsonMapper.mergeRenewMessage(prev, partialObj, baseUrl)
                    if (!prev.deleted && merged.deleted) newlyRecalled = true
                    if (merged != prev) {
                        aliasUpdatedMessageMediaCache(roomId, prev, merged)
                    }
                    buf[i] = merged
                }
            }
        }
        liveTailCacheByRoom[roomId]?.let { tail ->
            liveTailCacheByRoom[roomId] = tail.map { msg ->
                if (msg.id != messageId) {
                    msg
                } else {
                    val merged = BridgeJsonMapper.mergeRenewMessage(msg, partialObj, baseUrl)
                    if (!msg.deleted && merged.deleted) newlyRecalled = true
                    if (merged != msg) {
                        aliasUpdatedMessageMediaCache(roomId, msg, merged)
                    }
                    merged
                }
            }
        }
        if (newlyRecalled) {
            removeDeferredMentionById(messageId, roomId)
            appContext?.let { BridgeNotificationManager.handleRecalledMessage(it, messageId, accountId) }
        }
    }

    internal fun applySetMessages(roomId: Long, messages: List<Message>) {
        hasReceivedLiveSnapshot = true
        val pendingFetch = pendingCloudHistoryByRoom.remove(roomId)
        pendingFetch?.timeoutJob?.cancel()
        if (roomId in fetchingCloudHistoryRoomIds && !activeRoomCloudFetchJobs.containsKey(roomId)) {
            fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds - roomId
            stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds - roomId
            roomHistoryProgressByRoom = roomHistoryProgressByRoom - roomId
        }
        val existingAll = messagesByRoom[roomId].orEmpty()
        val existingReal = existingAll.filterNot { it.id.startsWith("pending-") }
        val existingRealById = existingReal.associateBy { it.id }
        val normalized = MessageWindowReducer.sortAndDedupe(messages).map { msg ->
            val existing = existingRealById[msg.id]
                ?: existingReal.firstOrNull { MessageIdMatcher.isDuplicateMessageId(it.id, msg.id) }
            if (existing != null) {
                val merged = RecallInfoFormatter.preserveRevealedState(
                    incoming = MessageVisualClassifier.preserveRichFileMetadata(msg, existing),
                    existing = existing,
                )
                if (merged != existing) {
                    aliasUpdatedMessageMediaCache(roomId, existing, merged)
                }
                merged
            } else {
                msg
            }
        }
        persistRoomMessages(roomId, normalized)
        roomLoadedAtMs[roomId] = System.currentTimeMillis()
        val curWin = windowStateFor(roomId)
        if (curWin.hasMoreNewer || curWin.isJumping) {
            val existingTail = liveTailCacheByRoom[roomId].orEmpty()
            val deferred = deferredIncomingByRoom[roomId].orEmpty()
            val refreshedTail = MessageWindowReducer.sortAndDedupe(existingTail + normalized + deferred)
                .filterNot { it.id.startsWith("pending-") }
                .takeLast(40)
            if (refreshedTail.isNotEmpty()) {
                liveTailCacheByRoom[roomId] = refreshedTail
                reconcileRoomPreviewFromMessages(roomId, refreshedTail)
            }
            if (pendingFetch != null && !curWin.isJumping) {
                updateWindow(roomId) {
                    it.copy(hasMoreOlder = true, olderLoadError = null)
                }
                loadOlderMessages(roomId, forceRetry = true)
            }
        } else {
            val existingPending = existingAll.filter { it.id.startsWith("pending-") }
            deferredIncomingByRoom.remove(roomId)
            liveTailCacheByRoom.remove(roomId)
            clearDeferredMentions(roomId)
            val baseReal = if (existingReal.size > normalized.size) {
                MessageWindowReducer.sortAndDedupe(existingReal + normalized)
            } else {
                normalized
            }
            val merged = if (existingPending.isEmpty()) {
                baseReal
            } else {
                val byId = LinkedHashMap<String, Message>(baseReal.size)
                baseReal.forEach { byId[it.id] = it }
                val existingRealIds = existingReal.mapTo(HashSet()) { it.id }
                val matchedNormalizedIds = HashSet<String>()
                val matchedPendingToReal = HashMap<String, Message>()
                for (m in existingPending) {
                    if (m.sendStatus != SendStatus.SENDING) continue
                    val matchedMsg = normalized.firstOrNull { f ->
                        f.isSelf &&
                            f.id !in matchedNormalizedIds &&
                            existingRealIds.none { MessageIdMatcher.isDuplicateMessageId(it, f.id) } &&
                            matchesPendingMessage(m, f)
                    }
                    if (matchedMsg != null) {
                        matchedNormalizedIds.add(matchedMsg.id)
                        matchedPendingToReal[m.id] = matchedMsg
                    }
                }
                for (m in existingPending) {
                    if (m.sendStatus != SendStatus.FAILED || m.id in matchedPendingToReal) continue
                    val matchedMsg = normalized.firstOrNull { f ->
                        f.isSelf &&
                            f.id !in matchedNormalizedIds &&
                            existingRealIds.none { MessageIdMatcher.isDuplicateMessageId(it, f.id) } &&
                            outgoingSendTracker.canMatchFailedEcho(m.id, f, isLiveAddMessage = false) &&
                            matchesPendingMessage(m, f)
                    }
                    if (matchedMsg != null) {
                        matchedNormalizedIds.add(matchedMsg.id)
                        matchedPendingToReal[m.id] = matchedMsg
                    }
                }
                val pendingToKeep = existingPending.filter { m ->
                    val matchedMsg = matchedPendingToReal[m.id]
                    if (matchedMsg != null) {
                        val removedMeta = pendingOutgoingMeta.remove(m.id)
                        outgoingSendTracker.recordClaimedServerMessageId(roomId, matchedMsg.id)
                        cleanupSettledPendingTracking(m.id)
                        val enriched = enrichIncomingFromPending(roomId, m, removedMeta, matchedMsg)
                        recordStableMessageKeyAlias(m.id, enriched.id)
                        byId[enriched.id] = enriched
                        aliasPendingImageCacheIfPresent(roomId, removedMeta, enriched)
                        false
                    } else {
                        true
                    }
                }
                var nextPendingFloor = byId.values.maxOfOrNull { it.time } ?: 0L
                val normalizedPending = pendingToKeep.map { m ->
                    if (m.sendStatus == SendStatus.SENDING && m.time <= nextPendingFloor) {
                        nextPendingFloor += 1L
                        m.copy(time = nextPendingFloor)
                    } else {
                        if (m.time > nextPendingFloor) nextPendingFloor = m.time
                        m
                    }
                }
                MessageWindowReducer.sortAndDedupe(byId.values.toList() + normalizedPending)
            }
            messagesByRoom = messagesByRoom + (roomId to merged)
            reconcileRoomPreviewFromMessages(roomId, merged)
            if (pendingFetch != null) {
                val hasMore = CloudHistoryPolicy.resolveBackfillHasMoreOlder(
                    receivedCount = normalized.size,
                    requestedLimit = pendingFetch.requestedLimit,
                ) || (existingReal.size > normalized.size && curWin.hasMoreOlder)
                updateWindow(roomId) {
                    RoomMessageWindow(
                        hasMoreOlder = hasMore,
                        hasMoreNewer = false,
                        generation = it.generation + 1L,
                    )
                }
                if (!supportsBridgeHistorySyncProgress) {
                    val existingIds = existingReal.mapTo(HashSet()) { it.id }
                    val addedCount = merged.count { it.id !in existingIds }
                    emitToast(
                        if (addedCount > 0) "已补拉 $addedCount 条消息"
                        else if (pendingFetch.mode == CloudHistoryFetchMode.LATEST) "当前已是最新，无漏收消息"
                        else "未找到更多云端历史消息",
                    )
                }
            } else {
                bumpReactionRoomEpoch(roomId)
                val hasMore = merged.size >= MessageWindowReducer.BRIDGE_PAGE_SIZE ||
                    (existingReal.size > normalized.size && curWin.hasMoreOlder)
                updateWindow(roomId) {
                    RoomMessageWindow(
                        hasMoreOlder = hasMore,
                        hasMoreNewer = false,
                        generation = it.generation + 1L,
                    )
                }
            }
        }
    }

    fun stopRoomCloudHistory(roomId: Long) {
        if (roomId == 0L) return
        if (roomId !in fetchingCloudHistoryRoomIds && !roomHistoryProgressByRoom.containsKey(roomId)) return
        if (roomId in stoppingCloudHistoryRoomIds) return
        val sent = roomHistoryStopper?.invoke(roomId) ?: bridgeClient.stopFetchingHistory(roomId)
        val trackRemoteStop = supportsBridgeHistorySyncProgress || roomHistoryProgressByRoom.containsKey(roomId)
        if (!sent || !trackRemoteStop) {
            clearCloudHistoryFetch(roomId)
            emitToast("已停止拉取历史")
            return
        }
        stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds + roomId
        emitToast("正在停止拉取…")
    }

    fun fetchRoomCloudHistory(
        roomId: Long,
        mode: CloudHistoryFetchMode = CloudHistoryFetchMode.LATEST,
        anchorMessageId: String? = null,
    ): Boolean {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return false
        if (!bridgeClient.isConnected) {
            emitToast("请先连接 Bifröst")
            return false
        }
        if (roomId in fetchingCloudHistoryRoomIds) {
            emitToast("该会话正在补拉云端历史，请稍候")
            return false
        }
        val currentMessages = messagesByRoom[roomId].orEmpty()
        val resolvedAnchor = when (mode) {
            CloudHistoryFetchMode.LATEST -> CloudHistoryPolicy.buildLatestHistoryAnchor(roomId)
            CloudHistoryFetchMode.OLDER_FROM_EARLIEST ->
                CloudHistoryPolicy.selectOldestAnchorMessageId(currentMessages)
                    ?: CloudHistoryPolicy.buildLatestHistoryAnchor(roomId)
            CloudHistoryFetchMode.FROM_MESSAGE -> {
                val validId = anchorMessageId?.takeIf { CloudHistoryPolicy.isValidCloudAnchorMessageId(it) }
                if (validId == null) {
                    emitToast("该消息不支持作为补拉起点")
                    return false
                }
                validId
            }
        }
        if (resolvedAnchor.isBlank()) {
            emitToast("无法确定补拉起点")
            return false
        }
        val loadedCount = CloudHistoryPolicy.computeBridgeLoadedCount(currentMessages)
        val requestedLimit = loadedCount + CloudHistoryPolicy.BRIDGE_FETCH_EXTRA_COUNT

        if (supportsBridgeHistorySyncProgress) {
            stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds - roomId
            fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds + roomId
            val job = ioScope.launch {
                val res = bridgeClient.fetchHistoryWithAck(resolvedAnchor, roomId, loadedCount)
                onMain {
                    activeRoomCloudFetchJobs.remove(roomId)
                    roomHistoryProgressByRoom = roomHistoryProgressByRoom - roomId
                    stoppingCloudHistoryRoomIds = stoppingCloudHistoryRoomIds - roomId
                    fetchingCloudHistoryRoomIds = fetchingCloudHistoryRoomIds - roomId
                    res.onSuccess { ack ->
                        if (!ack.ok) {
                            val errText = ack.error?.takeIf { it.isNotBlank() }
                            emitToast(errText ?: "拉取云端历史消息失败")
                        } else if (ack.stopped) {
                            emitToast(
                                if (ack.fetchedCount > 0) "已停止拉取，已保存 ${ack.fetchedCount} 条新消息"
                                else "已停止拉取历史",
                            )
                        } else if (ack.fetchedCount > 0) {
                            emitToast("已补拉 ${ack.fetchedCount} 条新消息")
                        } else {
                            emitToast(
                                if (mode == CloudHistoryFetchMode.LATEST) "当前已是最新，无漏收消息"
                                else "未找到更早的云端历史消息",
                            )
                        }
                    }.onFailure { err ->
                        emitToast(err.message ?: "拉取云端历史消息失败")
                    }
                }
            }
            activeRoomCloudFetchJobs[roomId] = job
            return true
        }

        if (!bridgeClient.fetchHistory(resolvedAnchor, roomId, loadedCount)) {
            emitToast("请先连接 Bifröst")
            return false
        }
        registerPendingCloudHistoryFetch(
            roomId = roomId,
            requestedLimit = requestedLimit,
            mode = mode,
            anchorMessageId = resolvedAnchor,
        )
        return true
    }

    fun sendMessage(
        roomId: Long,
        rawContent: String,
        mentions: List<AtMention> = emptyList(),
    ): Boolean = sendMessageReturningPendingId(roomId, rawContent, mentions) != null

    fun refreshScheduledMessages(roomId: Long? = null) {
        if (!bridgeClient.isConnected || !supportsBridgeScheduledMessages) return
        scheduledMessagesRefreshJob?.cancel()
        scheduledMessagesRefreshJob = ioScope.launch {
            bridgeClient.fetchScheduledMessages(roomId).onSuccess { snapshot ->
                onMain {
                    if (roomId != null && roomId != 0L) {
                        val next = LinkedHashMap(scheduledMessagesByRoom)
                        if (snapshot.items.isEmpty()) {
                            next.remove(roomId)
                        } else {
                            next[roomId] = snapshot.items
                        }
                        scheduledMessagesByRoom = next
                    } else {
                        scheduledMessagesByRoom = ScheduledMessageCodec.groupByRoomSorted(snapshot.items)
                    }
                }
            }
        }
    }

    fun scheduleTextMessage(
        roomId: Long,
        rawContent: String,
        scheduledAt: Long,
        mentions: List<AtMention> = emptyList(),
        onResult: ((Result<ScheduledMessageItem>) -> Unit)? = null,
    ) {
        val text = rawContent.trim()
        if (text.isEmpty()) {
            onResult?.invoke(Result.failure(IllegalArgumentException("消息内容不能为空")))
            return
        }
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法定时发送")
            onResult?.invoke(Result.failure(IllegalStateException("Bifröst 未连接")))
            return
        }
        if (!supportsBridgeScheduledMessages) {
            emitToast("当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge")
            onResult?.invoke(Result.failure(IllegalStateException("当前 Bifröst 服务端暂不支持定时发送")))
            return
        }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions

        ioScope.launch {
            val res = bridgeClient.scheduleTextMessage(
                roomId = roomId,
                scheduledAt = scheduledAt,
                content = text,
                replyTo = replyMsg,
                atMentions = activeMentions,
            )
            onMain {
                res.onSuccess { item ->
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                        scheduledMessagesByRoom,
                        ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                    )
                    replyingTo = null
                    clearDraftAfterSend(roomId, clearText = true, clearReply = true)
                    emitToast("已定时于 ${ScheduledMessageFormatter.formatScheduledTime(item.scheduledAt)} 发送")
                }.onFailure { err ->
                    emitToast(err.message ?: "定时发送设置失败")
                }
                onResult?.invoke(res)
            }
        }
    }

    fun scheduleImageUris(
        roomId: Long,
        uris: List<Uri>,
        scheduledAt: Long,
        caption: String = "",
        mentions: List<AtMention> = emptyList(),
        cleanupFiles: List<File?> = emptyList(),
        sendOriginal: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null,
    ) {
        if (uris.isEmpty()) {
            cleanupFiles.forEach { it?.delete() }
            onDone?.invoke(false)
            return
        }
        if (!bridgeClient.isConnected) {
            cleanupFiles.forEach { it?.delete() }
            emitToast("Bifröst 未连接，无法定时发送图片")
            onDone?.invoke(false)
            return
        }
        if (!supportsBridgeScheduledMessages) {
            cleanupFiles.forEach { it?.delete() }
            emitToast("当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge")
            onDone?.invoke(false)
            return
        }
        val resolver = appContext?.contentResolver
        if (resolver == null) {
            cleanupFiles.forEach { it?.delete() }
            emitToast("无法读取本地图片")
            onDone?.invoke(false)
            return
        }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val trimmedCaption = caption.trim()
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions
        val customSummary = prefsState.effectiveCustomMessageSummary

        ioScope.launch {
            var successCount = 0
            var firstError: String? = null
            var lastScheduledAt = scheduledAt
            uris.forEachIndexed { idx, uri ->
                val cleanupFile = cleanupFiles.getOrNull(idx)
                val initialMime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().ifBlank { "image/jpeg" }
                val declaredSize = if (sendOriginal) {
                    runCatching {
                        resolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
                        }
                    }.getOrNull()?.takeIf { it > 0L }
                } else {
                    null
                }
                val overOriginalLimit = sendOriginal &&
                    declaredSize != null &&
                    declaredSize > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
                var effectiveSendOriginal = sendOriginal && !overOriginalLimit
                val prepared = try {
                    val ctx = appContext
                    if (ctx != null) {
                        OutgoingImageOptimizer.prepareFromUri(
                            context = ctx,
                            uri = uri,
                            mimeType = initialMime,
                            sendOriginal = effectiveSendOriginal,
                        )
                    } else {
                        runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }
                            .getOrNull()
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { raw ->
                                val over = sendOriginal && raw.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
                                effectiveSendOriginal = sendOriginal && !over
                                OutgoingImageOptimizer.prepare(
                                    rawBytes = raw,
                                    mimeType = initialMime,
                                    sendOriginal = effectiveSendOriginal,
                                )
                            }
                    }
                } finally {
                    cleanupFile?.delete()
                }
                if (prepared == null || prepared.bytes.isEmpty()) {
                    if (firstError == null) firstError = "无法读取图片内容"
                    return@forEachIndexed
                }
                val itemCaption = if (idx == 0) trimmedCaption else ""
                val itemMentions = if (itemCaption.isNotEmpty()) activeMentions else emptyList()
                val itemReply = if (idx == 0) replyMsg else null
                val targetTime = scheduledAt + idx * 500L
                val res = bridgeClient.scheduleImageMessage(
                    roomId = roomId,
                    scheduledAt = targetTime,
                    imageBytes = prepared.bytes,
                    mimeType = prepared.mimeType,
                    caption = itemCaption,
                    replyTo = itemReply,
                    atMentions = itemMentions,
                    imageSummary = customSummary,
                    original = effectiveSendOriginal,
                )
                res.onSuccess { item ->
                    successCount += 1
                    lastScheduledAt = item.scheduledAt
                    onMain {
                        scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                            scheduledMessagesByRoom,
                            ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                        )
                    }
                }.onFailure { err ->
                    if (firstError == null) firstError = err.message ?: "定时发送图片失败"
                }
            }
            onMain {
                if (successCount > 0) {
                    replyingTo = null
                    clearDraftAfterSend(roomId, clearText = trimmedCaption.isNotEmpty(), clearReply = true)
                    val label = ScheduledMessageFormatter.formatScheduledTime(lastScheduledAt)
                    emitToast(
                        if (successCount == uris.size) "已定时于 $label 发送"
                        else "已定时 $successCount/${uris.size} 张图片：${firstError.orEmpty()}",
                    )
                    onDone?.invoke(true)
                } else {
                    emitToast(firstError ?: "定时发送图片失败")
                    onDone?.invoke(false)
                }
            }
        }
    }

    fun scheduleVideoUris(
        roomId: Long,
        uris: List<Uri>,
        scheduledAt: Long,
        caption: String = "",
        mentions: List<AtMention> = emptyList(),
        sendOriginal: Boolean = false,
        onDone: ((Boolean) -> Unit)? = null,
    ) {
        if (uris.isEmpty()) {
            onDone?.invoke(false)
            return
        }
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法定时发送视频")
            onDone?.invoke(false)
            return
        }
        if (!supportsBridgeScheduledMessages) {
            emitToast("当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge")
            onDone?.invoke(false)
            return
        }
        val appCtx = appContext
        val resolver = appCtx?.contentResolver
        if (appCtx == null || resolver == null) {
            emitToast("无法读取系统视频文件")
            onDone?.invoke(false)
            return
        }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val trimmedCaption = caption.trim()
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions

        ioScope.launch {
            var successCount = 0
            var firstError: String? = null
            uris.forEachIndexed { idx, uri ->
                var displayName = "video_${System.currentTimeMillis()}"
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                        }
                    }
                }
                val rawMime = runCatching { resolver.getType(uri) }.getOrNull()
                val mimeType = OutgoingMediaPolicy.normalizeVideoMimeType(rawMime, displayName)
                val effectiveName = OutgoingMediaPolicy.ensureVideoFileName(displayName, mimeType)

                val preparedRes = OutgoingVideoOptimizer.prepareVideoForUpload(
                    context = appCtx,
                    uri = uri,
                    displayName = effectiveName,
                    rawMime = mimeType,
                    sendOriginal = sendOriginal,
                    onStageProgress = { _, _ -> },
                )
                val prepared = preparedRes.getOrElse { err ->
                    if (firstError == null) firstError = err.message ?: "视频准备失败"
                    return@forEachIndexed
                }
                try {
                    val durationSec = if (prepared.durationMs > 0L) {
                        ((prepared.durationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
                    } else {
                        null
                    }
                    val res = bridgeClient.scheduleChunkedFileMessage(
                        roomId = roomId,
                        scheduledAt = scheduledAt + idx * 500L,
                        fileName = prepared.fileName,
                        file = prepared.file,
                        mimeType = prepared.mimeType,
                        asVideo = true,
                        videoWidth = prepared.width.takeIf { it > 0 },
                        videoHeight = prepared.height.takeIf { it > 0 },
                        videoDurationSec = durationSec,
                    )
                    res.onSuccess { item ->
                        successCount += 1
                        onMain {
                            scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                                scheduledMessagesByRoom,
                                ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                            )
                        }
                    }.onFailure { err ->
                        if (firstError == null) firstError = err.message ?: "定时发送视频失败"
                    }
                } finally {
                    prepared.cleanupTempFiles.forEach { runCatching { it.delete() } }
                }
            }
            if (trimmedCaption.isNotEmpty() && successCount > 0) {
                bridgeClient.scheduleTextMessage(
                    roomId = roomId,
                    scheduledAt = scheduledAt + uris.size * 500L,
                    content = trimmedCaption,
                    replyTo = replyMsg,
                    atMentions = activeMentions,
                ).onSuccess { item ->
                    onMain {
                        scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                            scheduledMessagesByRoom,
                            ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                        )
                    }
                }
            }
            onMain {
                if (successCount > 0) {
                    replyingTo = null
                    clearDraftAfterSend(roomId, clearText = trimmedCaption.isNotEmpty(), clearReply = true)
                    val label = ScheduledMessageFormatter.formatScheduledTime(scheduledAt)
                    emitToast("已定时于 $label 发送")
                    onDone?.invoke(true)
                } else {
                    emitToast(firstError ?: "定时发送视频失败")
                    onDone?.invoke(false)
                }
            }
        }
    }

    fun scheduleAudioMessage(
        roomId: Long,
        audioBytes: ByteArray,
        mimeType: String,
        scheduledAt: Long,
        onDone: ((Boolean) -> Unit)? = null,
    ) {
        if (audioBytes.isEmpty()) {
            onDone?.invoke(false)
            return
        }
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法定时发送语音")
            onDone?.invoke(false)
            return
        }
        if (!supportsBridgeScheduledMessages) {
            emitToast("当前 Bifröst 服务端暂不支持定时发送，请更新 Bridge")
            onDone?.invoke(false)
            return
        }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        ioScope.launch {
            val res = bridgeClient.scheduleAudioMessage(
                roomId = roomId,
                scheduledAt = scheduledAt,
                audioBytes = audioBytes,
                mimeType = mimeType,
                replyTo = replyMsg,
            )
            onMain {
                res.onSuccess { item ->
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                        scheduledMessagesByRoom,
                        ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                    )
                    replyingTo = null
                    clearDraftAfterSend(roomId, clearText = false, clearReply = true)
                    emitToast("已定时于 ${ScheduledMessageFormatter.formatScheduledTime(item.scheduledAt)} 发送语音")
                    onDone?.invoke(true)
                }.onFailure { err ->
                    emitToast(err.message ?: "定时发送语音失败")
                    onDone?.invoke(false)
                }
            }
        }
    }

    fun updateScheduledMessage(
        id: String,
        scheduledAt: Long? = null,
        content: String? = null,
        atMentions: List<AtMention>? = null,
        onResult: ((Result<ScheduledMessageItem>) -> Unit)? = null,
    ) {
        if (!bridgeClient.isConnected || !supportsBridgeScheduledMessages) {
            emitToast("Bifröst 未连接，无法修改定时消息")
            onResult?.invoke(Result.failure(IllegalStateException("Bifröst 未连接")))
            return
        }
        ioScope.launch {
            val res = bridgeClient.updateScheduledMessage(
                id = id,
                scheduledAt = scheduledAt,
                content = content,
                atMentions = atMentions,
            )
            onMain {
                res.onSuccess { item ->
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                        scheduledMessagesByRoom,
                        ScheduledMessagesUpdateEvent.Upsert(revision = 0L, item = item),
                    )
                    emitToast("已更新定时消息")
                }.onFailure { err ->
                    emitToast(err.message ?: "修改定时消息失败")
                }
                onResult?.invoke(res)
            }
        }
    }

    fun cancelScheduledMessage(
        id: String,
        roomId: Long,
        onResult: ((Result<Unit>) -> Unit)? = null,
    ) {
        if (!bridgeClient.isConnected || !supportsBridgeScheduledMessages) {
            emitToast("Bifröst 未连接，无法取消定时消息")
            onResult?.invoke(Result.failure(IllegalStateException("Bifröst 未连接")))
            return
        }
        ioScope.launch {
            val res = bridgeClient.cancelScheduledMessage(id)
            onMain {
                res.onSuccess {
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                        scheduledMessagesByRoom,
                        ScheduledMessagesUpdateEvent.Remove(
                            revision = 0L,
                            id = id,
                            roomId = roomId,
                            reason = "cancelled",
                        ),
                    )
                    emitToast("已取消定时发送")
                }.onFailure { err ->
                    emitToast(err.message ?: "取消定时消息失败")
                }
                onResult?.invoke(res)
            }
        }
    }

    fun sendScheduledMessageNow(
        id: String,
        roomId: Long,
        onResult: ((Result<Unit>) -> Unit)? = null,
    ) {
        if (!bridgeClient.isConnected || !supportsBridgeScheduledMessages) {
            emitToast("Bifröst 未连接，无法立即发送")
            onResult?.invoke(Result.failure(IllegalStateException("Bifröst 未连接")))
            return
        }
        ioScope.launch {
            val res = bridgeClient.sendScheduledMessageNow(id)
            onMain {
                res.onSuccess {
                    scheduledMessagesByRoom = ScheduledMessageCodec.applyUpdate(
                        scheduledMessagesByRoom,
                        ScheduledMessagesUpdateEvent.Remove(
                            revision = 0L,
                            id = id,
                            roomId = roomId,
                            reason = "sent",
                        ),
                    )
                    emitToast("已立即发送")
                }.onFailure { err ->
                    emitToast(err.message ?: "立即发送失败")
                }
                onResult?.invoke(res)
            }
        }
    }

    fun sendMessageReturningPendingId(
        roomId: Long,
        rawContent: String,
        mentions: List<AtMention> = emptyList(),
    ): String? {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            val sentId = sendAiAssistantMessage(rawContent)
            if (sentId != null) {
                replyingTo = null
                clearDraftAfterSend(roomId, clearText = true, clearReply = true)
            }
            return sentId
        }
        val text = rawContent.trim()
        if (text.isEmpty()) return null
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val activeMentions = if (prefsState.disableAtAll) {
            mentions.filterNot { it.isAll }
        } else {
            mentions
        }

        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val reply = replyMsg?.let { ReplyPreview.fromMessage(it) }
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Text(text, activeMentions)
        val isConnectedNow = isBridgeReadyForOutgoing()
        val outgoingMd = if (isConnectedNow) {
            prepareOutgoingHikariaMarkdown(text, activeMentions)
        } else {
            null
        }
        val wireContent = outgoingMd?.fallbackContent ?: text
        val sentOk = if (isConnectedNow) {
            sendTextViaBridge(
                roomId = roomId,
                content = wireContent,
                replyTo = replyMsg,
                atMentions = activeMentions,
                clientMsgId = pendingId,
                hikariaMarkdown = outgoingMd?.hikariaMarkdown,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onRejected = {
                    onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，消息发送失败")
                },
            )
        } else {
            false
        }
        if (sentOk) {
            outgoingSendTracker.markDispatched(pendingId, attemptToken)
        } else {
            outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
        }
        val optimisticContent = MessageFormatter.formatOutgoingWithMentions(wireContent, activeMentions)
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = optimisticContent,
            hikariaMarkdown = outgoingMd?.hikariaMarkdown,
            timestamp = timestamp,
            time = now,
            isSelf = true,
            replyTo = reply,
            sendStatus = if (sentOk) SendStatus.SENDING else SendStatus.FAILED,
        )
        appendOptimisticMessages(roomId, listOf(pendingMsg))
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = true, clearReply = true)
        if (sentOk) {
            schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
        } else {
            emitToast(if (isConnectedNow) "发送失败，可点击重试" else "Bifröst 未连接，消息发送失败")
        }
        return pendingId
    }

    internal fun reconcileIncomingMessage(
        roomId: Long,
        existing: List<Message>,
        message: Message,
        knownNotInExisting: Boolean = false,
    ): List<Message> {
        var resolvedMessage = message
        val baseList = if (message.isSelf) {
            val alreadySettled = !knownNotInExisting && existing.any {
                !it.id.startsWith("pending-") && MessageIdMatcher.isDuplicateMessageId(it.id, message.id)
            }
            val idxToDrop = if (alreadySettled) {
                -1
            } else {
                val sendingIdx = existing.indexOfFirst {
                    it.id.startsWith("pending-") &&
                        it.sendStatus == SendStatus.SENDING &&
                        matchesPendingMessage(it, message)
                }
                if (sendingIdx >= 0) {
                    sendingIdx
                } else {
                    existing.indexOfFirst {
                        it.id.startsWith("pending-") &&
                            it.sendStatus == SendStatus.FAILED &&
                            outgoingSendTracker.canMatchFailedEcho(it.id, message, isLiveAddMessage = true) &&
                            matchesPendingMessage(it, message)
                    }
                }
            }
            if (idxToDrop >= 0) {
                val dropped = existing[idxToDrop]
                val removedMeta = pendingOutgoingMeta.remove(dropped.id)
                outgoingSendTracker.recordClaimedServerMessageId(roomId, message.id)
                cleanupSettledPendingTracking(dropped.id)
                resolvedMessage = enrichIncomingFromPending(roomId, dropped, removedMeta, message)
                recordStableMessageKeyAlias(dropped.id, resolvedMessage.id)
                aliasPendingImageCacheIfPresent(roomId, removedMeta, resolvedMessage)
                existing.filterIndexed { i, _ -> i != idxToDrop }
            } else {
                existing
            }
        } else {
            existing
        }
        if (baseList.isEmpty() ||
            ((knownNotInExisting || baseList.none { MessageIdMatcher.isDuplicateMessageId(it.id, resolvedMessage.id) }) &&
                MessageWindowReducer.MESSAGE_ORDER.compare(resolvedMessage, baseList.last()) >= 0)
        ) {
            return baseList + resolvedMessage
        }
        return MessageWindowReducer.sortAndDedupe(baseList + resolvedMessage)
    }

    private fun trimLiveRoomMessages(roomId: Long, list: List<Message>): List<Message> {
        val isSelected = selectedRoomId == roomId
        return if (!isSelected && list.size > BACKGROUND_ROOM_TRIM_THRESHOLD) {
            list.takeLast(BACKGROUND_ROOM_KEEP_MESSAGES)
        } else if (isSelected && list.size > ACTIVE_LIVE_TAIL_TRIM_THRESHOLD) {
            list.takeLast(MessageWindowReducer.MAX_WINDOW_MESSAGES)
        } else {
            list
        }
    }

    internal fun mergeFetchedInitialMessages(
        roomId: Long,
        existing: List<Message>,
        fetched: List<Message>,
    ): List<Message> {
        val byId = LinkedHashMap<String, Message>()
        val existingSettled = existing.filterNot { it.id.startsWith("pending-") }
        val existingSettledById = existingSettled.associateBy { it.id }
        val fetchedIds = fetched.mapTo(HashSet()) { it.id }
        val keepExistingSettled = existingSettled.isNotEmpty() &&
            (fetched.isEmpty() || existingSettled.any { it.id in fetchedIds })
        if (keepExistingSettled) {
            existingSettled.forEach { byId[it.id] = it }
        }
        fetched.forEach { incomingMsg ->
            val prev = byId[incomingMsg.id]
                ?: existingSettledById[incomingMsg.id]
                ?: existingSettled.firstOrNull { MessageIdMatcher.isDuplicateMessageId(it.id, incomingMsg.id) }
            val merged = if (prev != null) {
                RecallInfoFormatter.preserveRevealedState(
                    incoming = MessageVisualClassifier.preserveRichFileMetadata(incomingMsg, prev),
                    existing = prev,
                )
            } else {
                incomingMsg
            }
            if (prev != null && merged != prev) {
                aliasUpdatedMessageMediaCache(roomId, prev, merged)
            }
            byId[incomingMsg.id] = merged
        }
        val existingSettledIds = existingSettled.mapTo(HashSet()) { it.id }
        val existingPending = existing.filter { it.id.startsWith("pending-") }
        val matchedFetchedIds = HashSet<String>()
        val matchedPendingToReal = HashMap<String, Message>()
        for (m in existingPending) {
            if (m.sendStatus != SendStatus.SENDING) continue
            val matchedMsg = fetched.firstOrNull { f ->
                f.isSelf &&
                    f.id !in matchedFetchedIds &&
                    existingSettledIds.none { MessageIdMatcher.isDuplicateMessageId(it, f.id) } &&
                    matchesPendingMessage(m, f)
            }
            if (matchedMsg != null) {
                matchedFetchedIds.add(matchedMsg.id)
                matchedPendingToReal[m.id] = matchedMsg
            }
        }
        for (m in existingPending) {
            if (m.sendStatus != SendStatus.FAILED || m.id in matchedPendingToReal) continue
            val matchedMsg = fetched.firstOrNull { f ->
                f.isSelf &&
                    f.id !in matchedFetchedIds &&
                    existingSettledIds.none { MessageIdMatcher.isDuplicateMessageId(it, f.id) } &&
                    outgoingSendTracker.canMatchFailedEcho(m.id, f, isLiveAddMessage = false) &&
                    matchesPendingMessage(m, f)
            }
            if (matchedMsg != null) {
                matchedFetchedIds.add(matchedMsg.id)
                matchedPendingToReal[m.id] = matchedMsg
            }
        }
        val pendingToKeep = existingPending.filter { m ->
            val matchedMsg = matchedPendingToReal[m.id]
            if (matchedMsg != null) {
                val removedMeta = pendingOutgoingMeta.remove(m.id)
                outgoingSendTracker.recordClaimedServerMessageId(roomId, matchedMsg.id)
                cleanupSettledPendingTracking(m.id)
                val enriched = enrichIncomingFromPending(roomId, m, removedMeta, matchedMsg)
                recordStableMessageKeyAlias(m.id, enriched.id)
                byId[enriched.id] = enriched
                aliasPendingImageCacheIfPresent(roomId, removedMeta, enriched)
                false
            } else {
                true
            }
        }
        var nextPendingFloor = byId.values.maxOfOrNull { it.time } ?: 0L
        val normalizedPending = pendingToKeep.map { m ->
            if (m.sendStatus == SendStatus.SENDING && m.time <= nextPendingFloor) {
                nextPendingFloor += 1L
                m.copy(time = nextPendingFloor)
            } else {
                if (m.time > nextPendingFloor) nextPendingFloor = m.time
                m
            }
        }
        return MessageWindowReducer.sortAndDedupe(byId.values.toList() + normalizedPending)
    }

    private fun enrichIncomingFromPending(
        roomId: Long,
        pending: Message,
        meta: PendingOutgoingPayload?,
        incoming: Message,
    ): Message {
        if (incoming.files.isEmpty() || pending.files.isEmpty()) return incoming
        val pendingWasSticker = meta is PendingOutgoingPayload.Sticker ||
            pending.files.all { it.isImage && MessageVisualClassifier.isDeclaredSticker(it) }
        val updatedFiles = incoming.files.mapIndexed { idx, realFile ->
            if (realFile.isAudio) {
                val pendingFile = pending.files.getOrNull(idx) ?: pending.files.firstOrNull { it.isAudio }
                val voiceMeta = meta as? PendingOutgoingPayload.Voice
                val pendingKey = voiceMeta?.pendingCacheKey
                    ?: pendingFile?.let { MediaCacheKey.forMessageFile(roomId, pending.id, it) }
                val cachedVoice = VoiceMetadataCache.get(pendingKey, pendingFile?.url)
                val mergedDurationSec = realFile.durationSec
                    ?: pendingFile?.durationSec
                    ?: voiceMeta?.durationMs?.takeIf { it > 0L }?.let { ((it + 500L) / 1000L).toInt().coerceAtLeast(1) }
                    ?: cachedVoice?.durationMs?.takeIf { it > 0L }?.let { ((it + 500L) / 1000L).toInt().coerceAtLeast(1) }
                val mergedWaveform = realFile.waveform.ifEmpty {
                    pendingFile?.waveform.orEmpty().ifEmpty {
                        voiceMeta?.waveform.orEmpty().ifEmpty { cachedVoice?.waveform.orEmpty() }
                    }
                }
                val enrichedVoice = realFile.copy(
                    durationSec = mergedDurationSec,
                    waveform = mergedWaveform,
                )
                val realKey = MediaCacheKey.forMessageFile(roomId, incoming.id, enrichedVoice)
                VoiceMetadataCache.alias(pendingKey, pendingFile?.url, realKey, enrichedVoice.url)
                val finalDurationMs = voiceMeta?.durationMs?.takeIf { it > 0L }
                    ?: cachedVoice?.durationMs?.takeIf { it > 0L }
                    ?: (mergedDurationSec?.toLong()?.times(1000L) ?: 0L)
                if (finalDurationMs > 0L || mergedWaveform.isNotEmpty()) {
                    VoiceMetadataCache.put(
                        cacheKey = realKey,
                        url = enrichedVoice.url,
                        result = VoiceAnalysisResult(finalDurationMs, mergedWaveform),
                    )
                }
                return@mapIndexed enrichedVoice
            }
            if (realFile.isVideo) {
                val pendingFile = pending.files.getOrNull(idx) ?: pending.files.firstOrNull { it.isVideo }
                val videoMeta = meta as? PendingOutgoingPayload.Video
                val pendingKey = videoMeta?.pendingCacheKey
                    ?: pendingFile?.let { MediaCacheKey.forMessageFile(roomId, pending.id, it) }
                val cachedVisual = MediaVisualMetaCache.get(pendingKey, pendingFile?.url)
                val mergedWidth = realFile.width?.takeIf { it > 0 }
                    ?: pendingFile?.width?.takeIf { it > 0 }
                    ?: videoMeta?.width?.takeIf { it > 0 }
                    ?: cachedVisual?.width
                val mergedHeight = realFile.height?.takeIf { it > 0 }
                    ?: pendingFile?.height?.takeIf { it > 0 }
                    ?: videoMeta?.height?.takeIf { it > 0 }
                    ?: cachedVisual?.height
                val mergedDurationSec = realFile.durationSec
                    ?: pendingFile?.durationSec
                    ?: videoMeta?.durationMs?.takeIf { it > 0L }?.let { ((it + 500L) / 1000L).toInt().coerceAtLeast(1) }
                val enrichedVideo = realFile.copy(
                    width = mergedWidth,
                    height = mergedHeight,
                    durationSec = mergedDurationSec,
                    size = realFile.size ?: pendingFile?.size,
                )
                val realKey = MediaCacheKey.forMessageFile(roomId, incoming.id, enrichedVideo)
                if (pendingKey != null) {
                    val aliasedPoster = VideoPosterManager.aliasCachedPoster(
                        fromVideoKey = pendingKey,
                        toVideoKey = realKey,
                        roomId = roomId,
                        messageId = incoming.id,
                        mediaCache = mediaCache,
                        sourceUrl = enrichedVideo.url,
                    )
                    if (!aliasedPoster) {
                        val mgr = mediaCache
                        if (mgr != null) {
                            val fromPosterKey = MediaCacheKey.videoPosterKeyFor(pendingKey)
                            val toPosterKey = MediaCacheKey.videoPosterKeyFor(realKey)
                            if (!mgr.isCached(toPosterKey)) {
                                ioScope.launch {
                                    if (mgr.aliasCachedEntry(fromPosterKey, toPosterKey, roomId, incoming.id, "")) {
                                        onMain { cacheRevision += 1 }
                                    }
                                }
                            }
                        }
                    }
                }
                if (mergedWidth != null && mergedHeight != null) {
                    MediaVisualMetaCache.put(
                        cacheKey = realKey,
                        url = enrichedVideo.url,
                        meta = DecodedMediaMeta(
                            width = mergedWidth,
                            height = mergedHeight,
                            isAnimated = false,
                            isSticker = false,
                            durationMs = videoMeta?.durationMs ?: cachedVisual?.durationMs ?: ((mergedDurationSec ?: 0) * 1000L),
                        ),
                    )
                }
                return@mapIndexed enrichedVideo
            }
            if (!realFile.isImage) return@mapIndexed realFile
            val pendingFile = pending.files.getOrNull(idx) ?: pending.files.firstOrNull { it.isImage }
            val pendingKey = pendingFile?.let { MediaCacheKey.forMessageFile(roomId, pending.id, it) }
            val imgMetaKey = (meta as? PendingOutgoingPayload.Image)?.pendingCacheKey ?: pendingKey
            val cachedMeta = MediaVisualMetaCache.get(imgMetaKey, pendingFile?.url)
            val mergedIsFace = realFile.isFace ||
                (pendingFile?.isFace == true) ||
                pendingWasSticker ||
                (cachedMeta?.isSticker == true)
            val mergedPicSubType = when {
                MessageVisualClassifier.isStickerPicSubType(realFile.picSubType) -> realFile.picSubType
                mergedIsFace -> MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER
                realFile.picSubType != null -> realFile.picSubType
                pendingFile?.picSubType != null -> pendingFile.picSubType
                else -> null
            }
            val mergedWidth = realFile.width?.takeIf { it > 0 }
                ?: pendingFile?.width?.takeIf { it > 0 }
                ?: cachedMeta?.width
            val mergedHeight = realFile.height?.takeIf { it > 0 }
                ?: pendingFile?.height?.takeIf { it > 0 }
                ?: cachedMeta?.height
            val enrichedFile = realFile.copy(
                isFace = mergedIsFace,
                picSubType = mergedPicSubType,
                summary = realFile.summary?.takeIf { it.isNotBlank() } ?: pendingFile?.summary?.takeIf { it.isNotBlank() },
                width = mergedWidth,
                height = mergedHeight,
            )
            val realKey = MediaCacheKey.forMessageFile(roomId, incoming.id, enrichedFile)
            MediaVisualMetaCache.alias(imgMetaKey, pendingFile?.url, realKey, enrichedFile.url)
            if (mergedWidth != null && mergedHeight != null && (cachedMeta != null || mergedIsFace)) {
                MediaVisualMetaCache.put(
                    cacheKey = realKey,
                    url = enrichedFile.url,
                    meta = DecodedMediaMeta(
                        width = mergedWidth,
                        height = mergedHeight,
                        isAnimated = cachedMeta?.isAnimated ?: false,
                        isSticker = mergedIsFace || (cachedMeta?.isSticker == true),
                    ),
                )
            }
            enrichedFile
        }
        return incoming.copy(files = updatedFiles)
    }

    internal fun matchIncomingFileForVideoEcho(
        incomingMessage: Message,
        expectedFileName: String?,
    ): MessageFile? {
        incomingMessage.files.firstOrNull { it.isVideo }?.let { return it }
        val cleanExpected = expectedFileName?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanExpected != null) {
            incomingMessage.files.firstOrNull {
                !it.isImage && it.name?.trim().equals(cleanExpected, ignoreCase = true)
            }?.let { return it }
        }
        incomingMessage.files.firstOrNull {
            !it.isImage && MediaCacheKey.isLikelyVideoFileName(it.name)
        }?.let { return it }
        return incomingMessage.files.singleOrNull { !it.isImage && !it.isAudio }
    }

    private fun aliasCacheKeyWithFallback(
        mgr: MediaCacheManager,
        fromKey: String,
        toKey: String,
        roomId: Long,
        messageId: String,
        sourceUrl: String,
    ) {
        if (fromKey.isBlank() || toKey.isBlank()) return
        if (mgr.aliasCachedEntryInMemory(
                fromKey = fromKey,
                toKey = toKey,
                roomId = roomId,
                messageId = messageId,
                sourceUrl = sourceUrl,
            )
        ) {
            onMain { cacheRevision += 1 }
            return
        }
        if (MediaCacheKey.isPendingCacheKey(fromKey) && mgr.isCached(toKey)) {
            return
        }
        ioScope.launch {
            if (mgr.aliasCachedEntry(
                    fromKey = fromKey,
                    toKey = toKey,
                    roomId = roomId,
                    messageId = messageId,
                    sourceUrl = sourceUrl,
                )
            ) {
                onMain { cacheRevision += 1 }
            }
        }
    }

    private fun aliasUpdatedMessageMediaCache(
        roomId: Long,
        oldMessage: Message,
        newMessage: Message,
    ) {
        if (oldMessage.files.isEmpty() || newMessage.files.isEmpty()) return
        val mgr = mediaCache ?: return
        val idChanged = oldMessage.id != newMessage.id
        val oldCount = oldMessage.files.size
        val newCount = newMessage.files.size
        for (idx in newMessage.files.indices) {
            val newFile = newMessage.files[idx]
            if (newFile.isImage) continue
            val oldFile = oldMessage.files.getOrNull(idx)?.takeIf { !it.isImage }
                ?: newFile.name?.trim()?.takeIf { it.isNotEmpty() }?.let { targetName ->
                    oldMessage.files.firstOrNull {
                        !it.isImage && it.name?.trim().equals(targetName, ignoreCase = true)
                    }
                }
                ?: if (oldCount == 1 && newCount == 1) {
                    oldMessage.files.firstOrNull { !it.isImage }
                } else {
                    null
                }
                ?: continue
            val oldKey = MediaCacheKey.forMessageFile(roomId, oldMessage.id, oldFile)
            val newKey = MediaCacheKey.forMessageFile(roomId, newMessage.id, newFile)
            val urlChanged = oldFile.url != newFile.url &&
                (newFile.url.startsWith("http://", ignoreCase = true) ||
                    newFile.url.startsWith("https://", ignoreCase = true))
            if (oldKey == newKey && !idChanged && !urlChanged) continue
            aliasCacheKeyWithFallback(
                mgr = mgr,
                fromKey = oldKey,
                toKey = newKey,
                roomId = roomId,
                messageId = newMessage.id,
                sourceUrl = newFile.url,
            )
            if (oldFile.isVideo || newFile.isVideo) {
                val aliasedPoster = VideoPosterManager.aliasCachedPoster(
                    fromVideoKey = oldKey,
                    toVideoKey = newKey,
                    roomId = roomId,
                    messageId = newMessage.id,
                    mediaCache = mgr,
                    sourceUrl = newFile.url,
                )
                if (!aliasedPoster) {
                    val fromPosterKey = MediaCacheKey.videoPosterKeyFor(oldKey)
                    val toPosterKey = MediaCacheKey.videoPosterKeyFor(newKey)
                    ioScope.launch {
                        if (mgr.aliasCachedEntry(fromPosterKey, toPosterKey, roomId, newMessage.id, "")) {
                            onMain { cacheRevision += 1 }
                        }
                    }
                } else {
                    onMain { cacheRevision += 1 }
                }
            }
        }
    }

    private fun aliasPendingImageCacheIfPresent(
        roomId: Long,
        meta: PendingOutgoingPayload?,
        incomingMessage: Message,
    ) {
        if (meta is PendingOutgoingPayload.Repeat) {
            val incomingImages = incomingMessage.files.filter { it.isImage }
            if (incomingImages.isEmpty()) return
            val sourceImages = meta.sourceMessage.files.filter { it.isImage }
            if (sourceImages.isEmpty()) return
            val srcRoomId = meta.sourceMessage.roomId.takeIf { it != 0L } ?: roomId
            val pairs = incomingImages.mapIndexedNotNull { idx, incImg ->
                val srcImg = sourceImages.getOrNull(idx) ?: sourceImages.firstOrNull() ?: return@mapIndexedNotNull null
                val fromKey = MediaCacheKey.forMessageFile(srcRoomId, meta.sourceMessage.id, srcImg)
                val targetKey = MediaCacheKey.forMessageFile(roomId, incomingMessage.id, incImg)
                MediaContentHashCache.alias(fromKey, srcImg.url, targetKey, incImg.url)
                Triple(fromKey, srcImg.url, targetKey to incImg.url)
            }
            val mgr = mediaCache
            if (mgr != null && pairs.isNotEmpty()) {
                ioScope.launch {
                    for ((fromKey, srcUrl, targetPair) in pairs) {
                        mgr.ensureImageContentHashIndexed(fromKey, srcUrl)
                        MediaContentHashCache.alias(fromKey, srcUrl, targetPair.first, targetPair.second)
                        mgr.aliasCachedEntry(
                            fromKey = fromKey,
                            toKey = targetPair.first,
                            roomId = roomId,
                            messageId = incomingMessage.id,
                            sourceUrl = targetPair.second,
                        )
                    }
                }
            }
            return
        }
        val mgr = mediaCache ?: return
        if (meta is PendingOutgoingPayload.Voice) {
            val fromKey = meta.pendingCacheKey ?: return
            val realAudio = incomingMessage.files.firstOrNull { it.isAudio } ?: return
            val toKey = MediaCacheKey.forMessageFile(roomId, incomingMessage.id, realAudio)
            aliasCacheKeyWithFallback(
                mgr = mgr,
                fromKey = fromKey,
                toKey = toKey,
                roomId = roomId,
                messageId = incomingMessage.id,
                sourceUrl = realAudio.url,
            )
            return
        }
        if (meta is PendingOutgoingPayload.Video) {
            val fromKey = meta.pendingCacheKey ?: return
            val realVideo = matchIncomingFileForVideoEcho(incomingMessage, meta.displayName) ?: return
            val toKey = MediaCacheKey.forMessageFile(roomId, incomingMessage.id, realVideo)
            aliasCacheKeyWithFallback(
                mgr = mgr,
                fromKey = fromKey,
                toKey = toKey,
                roomId = roomId,
                messageId = incomingMessage.id,
                sourceUrl = realVideo.url,
            )
            val fromPosterKey = MediaCacheKey.videoPosterKeyFor(fromKey)
            val toPosterKey = MediaCacheKey.videoPosterKeyFor(toKey)
            val posterAliased = VideoPosterManager.aliasCachedPoster(
                fromVideoKey = fromKey,
                toVideoKey = toKey,
                roomId = roomId,
                messageId = incomingMessage.id,
                mediaCache = mgr,
                sourceUrl = realVideo.url,
            )
            if (posterAliased) {
                onMain { cacheRevision += 1 }
            } else if (!mgr.isCached(toPosterKey)) {
                ioScope.launch {
                    if (mgr.aliasCachedEntry(fromPosterKey, toPosterKey, roomId, incomingMessage.id, "")) {
                        onMain { cacheRevision += 1 }
                    }
                }
            }
            return
        }
        if (meta is PendingOutgoingPayload.File) {
            val fromKey = meta.pendingCacheKey ?: return
            val realFile = matchIncomingFileForVideoEcho(incomingMessage, meta.fileName) ?: return
            val toKey = MediaCacheKey.forMessageFile(roomId, incomingMessage.id, realFile)
            aliasCacheKeyWithFallback(
                mgr = mgr,
                fromKey = fromKey,
                toKey = toKey,
                roomId = roomId,
                messageId = incomingMessage.id,
                sourceUrl = realFile.url,
            )
            return
        }
        val realImg = incomingMessage.files.firstOrNull { it.isImage } ?: return
        val toKey = MediaCacheKey.forMessageFile(roomId, incomingMessage.id, realImg)
        when (meta) {
            is PendingOutgoingPayload.Image -> {
                val fromKey = meta.pendingCacheKey ?: return
                aliasCacheKeyWithFallback(
                    mgr = mgr,
                    fromKey = fromKey,
                    toKey = toKey,
                    roomId = roomId,
                    messageId = incomingMessage.id,
                    sourceUrl = realImg.url,
                )
            }
            is PendingOutgoingPayload.Sticker -> {
                ioScope.launch {
                    val cachedSticker = mgr.getCachedFileByUrl(meta.stickerUrl, touchAccess = false)
                    if (cachedSticker != null) {
                        mgr.aliasCachedEntry(
                            fromKey = MediaCacheKey.forUrl(meta.stickerUrl),
                            toKey = toKey,
                            roomId = roomId,
                            messageId = incomingMessage.id,
                            sourceUrl = realImg.url,
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    private fun matchesPendingMessage(pending: Message, incoming: Message): Boolean =
        when (val meta = pendingOutgoingMeta[pending.id]) {
            is PendingOutgoingPayload.Image -> {
                val incomingHikariaMd = incoming.hikariaMarkdown
                if (!incoming.files.any { it.isImage }) {
                    false
                } else if (meta.caption.isBlank() && incoming.content.isBlank()) {
                    true
                } else {
                    MessageFormatter.matchesPendingOutgoing(
                        pendingContent = meta.caption,
                        incomingContent = incoming.content,
                        sentMentions = meta.mentions,
                    ) || (!incomingHikariaMd.isNullOrBlank() && MessageFormatter.matchesPendingOutgoing(
                        pendingContent = meta.caption,
                        incomingContent = incomingHikariaMd,
                        sentMentions = meta.mentions,
                    ))
                }
            }
            is PendingOutgoingPayload.Sticker -> incoming.files.any { it.isImage }
            is PendingOutgoingPayload.Voice -> incoming.files.any { it.isAudio }
            is PendingOutgoingPayload.Video -> incoming.files.any {
                val incomingName = it.name
                it.isVideo || (!incomingName.isNullOrBlank() && incomingName.equals(meta.displayName, ignoreCase = true))
            }
            is PendingOutgoingPayload.File -> incoming.files.any { f ->
                val incomingName = f.name
                val incomingSize = f.size
                !f.isImage && !f.isAudio && (
                    (!incomingName.isNullOrBlank() && incomingName.equals(meta.fileName, ignoreCase = true)) ||
                        (meta.fileSize != null && meta.fileSize > 0L && incomingSize == meta.fileSize)
                    )
            }
            is PendingOutgoingPayload.Repeat -> matchesFallbackPending(pending, incoming)
            is PendingOutgoingPayload.Text -> {
                val incomingHikariaMd = incoming.hikariaMarkdown
                MessageFormatter.matchesPendingOutgoing(
                    pendingContent = meta.content,
                    incomingContent = incoming.content,
                    sentMentions = meta.mentions,
                ) || MessageFormatter.matchesPendingOutgoing(
                    pendingContent = pending.content,
                    incomingContent = incoming.content,
                    sentMentions = meta.mentions,
                ) || (!incomingHikariaMd.isNullOrBlank() && MessageFormatter.matchesPendingOutgoing(
                    pendingContent = meta.content,
                    incomingContent = incomingHikariaMd,
                    sentMentions = meta.mentions,
                ))
            }
            null -> matchesFallbackPending(pending, incoming)
        }

    private fun matchesFallbackPending(pending: Message, incoming: Message): Boolean {
        if (pending.files.any { it.isImage }) {
            if (!incoming.files.any { it.isImage }) return false
            val pendingCaption = MessageRepeatPolicy.effectiveMediaCaption(pending)
            val incomingCaption = MessageRepeatPolicy.effectiveMediaCaption(incoming)
            if (pendingCaption.isBlank() && incomingCaption.isBlank()) return true
            return MessageFormatter.matchesPendingOutgoing(pendingCaption, incomingCaption, emptyList())
        }
        if (pending.files.any { it.isAudio }) {
            return incoming.files.any { it.isAudio }
        }
        if (pending.files.any { it.isVideo }) {
            val pendingName = pending.files.firstOrNull { it.isVideo }?.name
            return incoming.files.any {
                it.isVideo || (!pendingName.isNullOrBlank() && it.name.equals(pendingName, ignoreCase = true))
            }
        }
        val pendingFile = pending.files.firstOrNull { !it.isImage && !it.isAudio && !it.isVideo }
        if (pendingFile != null) {
            val pendingName = pendingFile.name
            val pendingSize = pendingFile.size
            return incoming.files.any { f ->
                val incomingName = f.name
                val incomingSize = f.size
                !f.isImage && !f.isAudio && (
                    (!pendingName.isNullOrBlank() && !incomingName.isNullOrBlank() && incomingName.equals(pendingName, ignoreCase = true)) ||
                        (pendingSize != null && pendingSize > 0L && incomingSize == pendingSize)
                    )
            }
        }
        if (!pending.code.isNullOrBlank()) {
            return !incoming.code.isNullOrBlank() || incoming.content.trim() == pending.content.trim()
        }
        return MessageFormatter.matchesPendingOutgoing(
            pendingContent = pending.content,
            incomingContent = incoming.content,
            sentMentions = emptyList(),
        )
    }

    fun retryPendingMessage(roomId: Long, pendingId: String) {
        reattachToLiveTailForOutgoing(roomId)
        val current = messagesByRoom[roomId].orEmpty()
        val pendingMsg = current.firstOrNull { it.id == pendingId } ?: return
        if (pendingMsg.sendStatus != SendStatus.FAILED) return
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法重试发送")
            return
        }
        val ticket = outgoingSendTracker.beginRetry(roomId, pendingId, current) ?: return
        val attemptToken = ticket.attemptToken
        val needsServerVerification = ticket.needsServerVerification
        pendingTimeoutJobs.remove(pendingId)?.cancel()
        pendingSendJobs.remove(pendingId)?.cancel()
        // Synchronously transition to SENDING before any emit or coroutine launch to prevent double-tap races.
        updatePendingStatus(roomId, pendingId, SendStatus.SENDING)
        val replyMsg = pendingMsg.replyTo?.let { rp ->
            current.firstOrNull { it.id == rp.messageId }
                ?: Message(
                    id = rp.messageId,
                    roomId = roomId,
                    senderId = rp.senderId ?: 0L,
                    username = rp.username,
                    content = rp.content,
                    timestamp = "",
                    time = 0L,
                    files = rp.files,
                    deleted = rp.deleted,
                    code = rp.code,
                )
        }
        suspend fun abortOnLinkUnavailable() {
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId)) return@onMain
                if (!outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)) return@onMain
                pendingVideoProgress = pendingVideoProgress - pendingId
                pendingFileProgress = pendingFileProgress - pendingId
                markPendingFailed(roomId, pendingId)
                emitToast("网络连接不稳定，请稍后重试")
            }
        }
        when (val meta = pendingOutgoingMeta[pendingId]) {
            is PendingOutgoingPayload.Image -> {
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    val bytes = meta.bytes ?: meta.localFilePath?.let { path ->
                        runCatching { File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
                    }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    if (bytes == null) {
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            ) {
                                markPendingFailed(roomId, pendingId)
                                emitToast("原图片缓存已失效，请重新选择发送")
                            }
                        }
                        return@launch
                    }
                    val res = sendImageViaBridge(
                        roomId = roomId,
                        imageBytes = bytes,
                        mimeType = meta.mimeType,
                        caption = meta.caption,
                        replyTo = replyMsg,
                        atMentions = meta.mentions,
                        sticker = meta.asSticker,
                        imageSummary = prefsState.effectiveCustomMessageSummary,
                        original = meta.sendOriginal,
                        clientMsgId = pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                        onHttpPostStarted = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                    )
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            return@onMain
                        }
                        res.onSuccess {
                            schedulePendingTimeout(
                                roomId,
                                pendingId,
                                OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                                    byteSize = bytes.size.toLong(),
                                    isVideo = false,
                                    isOriginal = meta.sendOriginal,
                                ),
                                attemptToken = attemptToken,
                            )
                        }.onFailure { err ->
                            removePendingUploadHashesFor(pendingId)
                            if (outgoingSendTracker.hasDispatchedCurrentAttempt(pendingId)) {
                                outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)
                            } else {
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            }
                            markPendingFailed(roomId, pendingId)
                            emitToast(err.message ?: "图片重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.Sticker -> {
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    val sentOk = sendStickerViaBridge(
                        roomId = roomId,
                        stickerUrl = meta.stickerUrl,
                        replyTo = replyMsg,
                        imageSummary = prefsState.effectiveCustomMessageSummary,
                        clientMsgId = pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onRejected = {
                            onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，表情重试发送失败")
                        },
                    )
                    if (sentOk) {
                        outgoingSendTracker.markDispatched(pendingId, attemptToken)
                    }
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            return@onMain
                        }
                        if (sentOk) {
                            schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                        } else {
                            outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            markPendingFailed(roomId, pendingId)
                            emitToast("表情重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.Voice -> {
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    val bytes = meta.bytes
                        ?: meta.localFilePath?.let { path ->
                            runCatching { File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
                        }
                        ?: meta.pendingCacheKey?.let { key ->
                            mediaCache?.getCachedFile(key, touchAccess = false)
                                ?.let { f -> runCatching { f.readBytes() }.getOrNull() }
                        }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    if (bytes == null || bytes.isEmpty()) {
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            ) {
                                markPendingFailed(roomId, pendingId)
                                emitToast("语音缓存已失效，无法重试发送")
                            }
                        }
                        return@launch
                    }
                    val res = bridgeClient.sendAudioMessage(
                        roomId = roomId,
                        audioBytes = bytes,
                        mimeType = meta.mimeType,
                        replyTo = replyMsg,
                        clientMsgId = pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                        onHttpPostStarted = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                    )
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            return@onMain
                        }
                        res.onSuccess {
                            schedulePendingTimeout(roomId, pendingId, 35_000L, attemptToken = attemptToken)
                        }.onFailure { err ->
                            removePendingUploadHashesFor(pendingId)
                            if (outgoingSendTracker.hasDispatchedCurrentAttempt(pendingId)) {
                                outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)
                            } else {
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            }
                            markPendingFailed(roomId, pendingId)
                            emitToast(err.message ?: "语音重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.Repeat -> {
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    val sentOk = sendPlusOneViaBridge(
                        roomId = roomId,
                        message = meta.sourceMessage,
                        imageSummary = prefsState.effectiveCustomMessageSummary,
                        clientMsgId = pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onRejected = {
                            onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，复读重试发送失败")
                        },
                    )
                    if (sentOk) {
                        outgoingSendTracker.markDispatched(pendingId, attemptToken)
                    }
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            return@onMain
                        }
                        if (sentOk) {
                            schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                        } else {
                            outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            markPendingFailed(roomId, pendingId)
                            emitToast("复读重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.Video -> {
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    val existingLocal = meta.localFilePath
                        ?.let(::File)
                        ?.takeIf { it.exists() && it.length() > 0L }
                        ?: meta.pendingCacheKey?.let { key ->
                            mediaCache?.getCachedFile(key, touchAccess = false)
                        }
                    var cleanupFiles: List<File> = emptyList()
                    var cachedVideoForCleanup: File? = null
                    var effectiveMeta = meta
                    val uploadFile: File?
                    val uploadName: String
                    val uploadMime: String
                    if (existingLocal != null) {
                        val ensuredCacheKey = meta.pendingCacheKey ?: "pending_video:$pendingId"
                        if (meta.pendingCacheKey == null) {
                            val cachedExisting = runCatching {
                                mediaCache?.putFile(
                                    cacheKey = ensuredCacheKey,
                                    roomId = roomId,
                                    messageId = pendingId,
                                    category = MediaCacheCategory.VIDEOS,
                                    sourceFile = existingLocal,
                                    suggestedName = meta.displayName,
                                    mimeType = meta.mimeType,
                                )
                            }.getOrNull()
                            if (cachedExisting != null && outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)) {
                                val nextMeta = meta.copy(
                                    pendingCacheKey = ensuredCacheKey,
                                    localFilePath = cachedExisting.absolutePath,
                                )
                                if (pendingOutgoingMeta.computeIfPresent(pendingId) { _, _ -> nextMeta } != null) {
                                    effectiveMeta = nextMeta
                                }
                            }
                            uploadFile = cachedExisting ?: existingLocal
                        } else {
                            uploadFile = existingLocal
                        }
                        uploadName = effectiveMeta.displayName
                        uploadMime = effectiveMeta.mimeType
                    } else if (meta.uri != null && appContext != null) {
                        val preparedRes = OutgoingVideoOptimizer.prepareVideoForUpload(
                            context = appContext,
                            uri = meta.uri,
                            displayName = meta.displayName,
                            rawMime = meta.mimeType,
                            sendOriginal = meta.sendOriginal,
                            onStageProgress = { stage, ratio ->
                                onMain {
                                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                    ) {
                                        updatePendingVideoProgressThrottled(pendingId, stage, ratio)
                                    }
                                }
                            },
                        )
                        val prepared = preparedRes.getOrElse { err ->
                            onMain {
                                if (pendingOutgoingMeta.containsKey(pendingId) &&
                                    outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                                ) {
                                    pendingVideoProgress = pendingVideoProgress - pendingId
                                    markPendingFailed(roomId, pendingId)
                                    emitToast(err.message ?: "视频重试准备失败")
                                }
                            }
                            return@launch
                        }
                        cleanupFiles = prepared.cleanupTempFiles
                        val pendingCacheKey = meta.pendingCacheKey ?: "pending_video:$pendingId"
                        val cachedVideo = runCatching {
                            mediaCache?.putFile(
                                cacheKey = pendingCacheKey,
                                roomId = roomId,
                                messageId = pendingId,
                                category = MediaCacheCategory.VIDEOS,
                                sourceFile = prepared.file,
                                suggestedName = prepared.fileName,
                                mimeType = prepared.mimeType,
                            )
                        }.getOrNull()
                        val cachedPoster = prepared.posterFile?.let { pFile ->
                            runCatching {
                                mediaCache?.putFile(
                                    cacheKey = MediaCacheKey.videoPosterKeyFor(pendingCacheKey),
                                    roomId = roomId,
                                    messageId = pendingId,
                                    category = MediaCacheCategory.VIDEOS,
                                    sourceFile = pFile,
                                    suggestedName = "poster_$pendingId.jpg",
                                    mimeType = "image/jpeg",
                                )
                            }.getOrNull()
                        }
                        cachedVideoForCleanup = cachedVideo
                        val cachedVideoUrl = cachedVideo?.let { "file://${it.absolutePath}" }
                        if (prepared.width > 0 && prepared.height > 0) {
                            MediaVisualMetaCache.put(
                                cacheKey = pendingCacheKey,
                                url = cachedVideoUrl,
                                meta = DecodedMediaMeta(
                                    width = prepared.width,
                                    height = prepared.height,
                                    isAnimated = false,
                                    isSticker = false,
                                    durationMs = prepared.durationMs,
                                ),
                            )
                        }
                        val nextPayload = meta.copy(
                            displayName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            pendingCacheKey = pendingCacheKey.takeIf { cachedVideo != null },
                            localFilePath = cachedVideo?.absolutePath ?: meta.localFilePath,
                            posterFilePath = cachedPoster?.absolutePath ?: meta.posterFilePath,
                            durationMs = prepared.durationMs.takeIf { it > 0L } ?: meta.durationMs,
                            width = prepared.width.takeIf { it > 0 } ?: meta.width,
                            height = prepared.height.takeIf { it > 0 } ?: meta.height,
                        )
                        val stillPending = outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken) &&
                            pendingOutgoingMeta.computeIfPresent(pendingId) { _, _ -> nextPayload } != null
                        if (!stillPending || !currentCoroutineContext().isActive) {
                            cleanupFiles.forEach { runCatching { it.delete() } }
                            return@launch
                        }
                        effectiveMeta = nextPayload
                        uploadFile = cachedVideo ?: prepared.file
                        uploadName = prepared.fileName
                        uploadMime = prepared.mimeType
                        val preparedDurationSec = effectiveMeta.durationMs.takeIf { it > 0L }
                            ?.let { ((it + 500L) / 1000L).toInt().coerceAtLeast(1) }
                        val uploadFileLen = uploadFile.length().takeIf { it > 0L }
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                            ) {
                                replaceSingleMessage(roomId, pendingId) { m ->
                                    val prevUrl = m.files.firstOrNull()?.url.orEmpty()
                                    m.copy(
                                        files = listOf(
                                            MessageFile(
                                                type = uploadMime,
                                                url = cachedVideoUrl ?: prevUrl,
                                                size = uploadFileLen,
                                                name = uploadName,
                                                durationSec = preparedDurationSec,
                                                width = effectiveMeta.width.takeIf { it > 0 },
                                                height = effectiveMeta.height.takeIf { it > 0 },
                                            ),
                                        ),
                                    )
                                }
                                cacheRevision += 1
                            }
                        }
                    } else {
                        uploadFile = null
                        uploadName = meta.displayName
                        uploadMime = meta.mimeType
                    }

                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        cleanupFiles.forEach { runCatching { it.delete() } }
                        return@launch
                    }
                    if (uploadFile == null || !uploadFile.exists()) {
                        cleanupFiles.forEach { runCatching { it.delete() } }
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            ) {
                                pendingVideoProgress = pendingVideoProgress - pendingId
                                markPendingFailed(roomId, pendingId)
                                emitToast("视频缓存已失效，请重新选择发送")
                            }
                        }
                        return@launch
                    }

                    val durationSec = if (effectiveMeta.durationMs > 0L) {
                        ((effectiveMeta.durationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
                    } else {
                        null
                    }
                    val sendAsNativeVideo = !effectiveMeta.sendOriginal && uploadMime.equals("video/mp4", ignoreCase = true)
                    val res = try {
                        val customSender = videoChunkSender
                        if (customSender != null) {
                            customSender(
                                roomId,
                                uploadName,
                                uploadFile,
                                uploadMime,
                                sendAsNativeVideo,
                                effectiveMeta.width.takeIf { it > 0 },
                                effectiveMeta.height.takeIf { it > 0 },
                                durationSec,
                            ) { ratio ->
                                onMain {
                                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                    ) {
                                        updatePendingVideoProgressThrottled(pendingId, "上传中", ratio)
                                    }
                                }
                            }.also { r ->
                                if (r.isSuccess) {
                                    outgoingSendTracker.markDispatched(pendingId, attemptToken)
                                }
                            }
                        } else {
                            bridgeClient.sendChunkedFileMessage(
                                roomId = roomId,
                                fileName = uploadName,
                                file = uploadFile,
                                mimeType = uploadMime,
                                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                                asVideo = sendAsNativeVideo,
                                videoWidth = effectiveMeta.width.takeIf { it > 0 },
                                videoHeight = effectiveMeta.height.takeIf { it > 0 },
                                videoDurationSec = durationSec,
                                onCacheHit = {
                                    onMain {
                                        if (pendingOutgoingMeta.containsKey(pendingId) &&
                                            outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                        ) {
                                            updatePendingVideoProgressThrottled(pendingId, "秒传中", 1f)
                                        }
                                    }
                                },
                                clientMsgId = pendingId,
                                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                                onSendMessageDispatched = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                            ) { ratio ->
                                onMain {
                                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                    ) {
                                        updatePendingVideoProgressThrottled(pendingId, "上传中", ratio)
                                    }
                                }
                            }
                        }
                    } finally {
                        if (cachedVideoForCleanup != null) {
                            cleanupFiles.forEach { runCatching { it.delete() } }
                        } else {
                            cleanupFiles
                                .filter { it.absolutePath != uploadFile.absolutePath }
                                .forEach { runCatching { it.delete() } }
                        }
                    }
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            if (!pendingOutgoingMeta.containsKey(pendingId)) {
                                pendingVideoProgress = pendingVideoProgress - pendingId
                            }
                            return@onMain
                        }
                        pendingVideoProgress = pendingVideoProgress - pendingId
                        res.onSuccess {
                            schedulePendingTimeout(
                                roomId,
                                pendingId,
                                OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                                    byteSize = uploadFile.length(),
                                    isVideo = true,
                                    isOriginal = meta.sendOriginal,
                                ),
                                attemptToken = attemptToken,
                            )
                        }.onFailure { err ->
                            removePendingUploadHashesFor(pendingId)
                            outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            markPendingFailed(roomId, pendingId)
                            emitToast(err.message ?: "视频重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.File -> {
                val resolvedAppContext = appContext
                pendingFileProgress = pendingFileProgress + (pendingId to 0f)
                val job = ioScope.launch(start = CoroutineStart.LAZY) {
                    if (needsServerVerification) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                    }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    val res = when {
                        meta.bytes != null -> {
                            bridgeClient.sendChunkedFileMessage(
                                roomId = roomId,
                                fileName = meta.fileName,
                                fileBytes = meta.bytes,
                                mimeType = meta.mimeType,
                                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                                onCacheHit = {
                                    onMain {
                                        if (pendingOutgoingMeta.containsKey(pendingId) &&
                                            outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                        ) {
                                            updatePendingFileProgressThrottled(pendingId, null)
                                        }
                                    }
                                },
                                clientMsgId = pendingId,
                                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                                onSendMessageDispatched = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                            ) { ratio ->
                                onMain {
                                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                    ) {
                                        updatePendingFileProgressThrottled(pendingId, ratio)
                                    }
                                }
                            }
                        }
                        meta.uri != null && resolvedAppContext != null -> {
                            val resolver = resolvedAppContext.contentResolver
                            val cacheDir = File(resolvedAppContext.cacheDir, "outgoing_file").apply { mkdirs() }
                            val tempFile = File(cacheDir, "retry_file_${System.nanoTime()}.bin")
                            try {
                                val copyRes = runCatching {
                                    resolver.openInputStream(meta.uri)?.use { stream ->
                                        copyBoundedStreamToFile(
                                            stream,
                                            tempFile,
                                            OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES,
                                            "移动端暂限上传 100 MB 以内文件",
                                        )
                                    } ?: error("无法读取文件内容")
                                }
                                if (copyRes.isFailure) {
                                    Result.failure(copyRes.exceptionOrNull() ?: IllegalStateException("读取文件失败"))
                                } else {
                                    bridgeClient.sendChunkedFileMessage(
                                        roomId = roomId,
                                        fileName = meta.fileName,
                                        file = tempFile,
                                        mimeType = meta.mimeType,
                                        onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                                        onCacheHit = {
                                            onMain {
                                                if (pendingOutgoingMeta.containsKey(pendingId) &&
                                                    outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                                ) {
                                                    updatePendingFileProgressThrottled(pendingId, null)
                                                }
                                            }
                                        },
                                        clientMsgId = pendingId,
                                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                                        onSendMessageDispatched = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                                    ) { ratio ->
                                        onMain {
                                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                                outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                            ) {
                                                updatePendingFileProgressThrottled(pendingId, ratio)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                runCatching { tempFile.delete() }
                            }
                        }
                        else -> Result.failure(IllegalStateException("原文件缓存已失效，请重新选择发送"))
                    }
                    onMain {
                        if (!pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            if (!pendingOutgoingMeta.containsKey(pendingId)) {
                                pendingFileProgress = pendingFileProgress - pendingId
                            }
                            return@onMain
                        }
                        res.onSuccess {
                            pendingFileProgress = pendingFileProgress + (pendingId to null)
                            schedulePendingTimeout(roomId, pendingId, 60_000L, attemptToken = attemptToken)
                        }.onFailure { err ->
                            removePendingUploadHashesFor(pendingId)
                            outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                            pendingFileProgress = pendingFileProgress - pendingId
                            markPendingFailed(roomId, pendingId)
                            emitToast(err.message ?: "文件重试发送失败")
                        }
                    }
                }
                registerAndStartPendingJob(pendingId, job)
            }
            is PendingOutgoingPayload.Text, null -> {
                val (text, mentions) = if (meta is PendingOutgoingPayload.Text) {
                    meta.content to meta.mentions
                } else {
                    MessageFormatter.replaceFacesAndMentionsPlain(pendingMsg.content) to emptyList()
                }
                if (needsServerVerification) {
                    val job = ioScope.launch(start = CoroutineStart.LAZY) {
                        when (verifyAmbiguousPendingBeforeRetry(roomId, pendingId, attemptToken)) {
                            RetryVerificationOutcome.ALREADY_SETTLED -> return@launch
                            RetryVerificationOutcome.STILL_IN_FLIGHT -> {
                                resumeWaitingForInFlightBridgeSend(roomId, pendingId, attemptToken)
                                return@launch
                            }
                            RetryVerificationOutcome.LINK_UNAVAILABLE -> {
                                abortOnLinkUnavailable()
                                return@launch
                            }
                            RetryVerificationOutcome.PROCEED_TO_SEND -> Unit
                        }
                        if (!currentCoroutineContext().isActive ||
                            !pendingOutgoingMeta.containsKey(pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            return@launch
                        }
                        val retryMd = prepareOutgoingHikariaMarkdown(text, mentions)
                        val sentOk = sendTextViaBridge(
                            roomId = roomId,
                            content = retryMd?.fallbackContent ?: text,
                            replyTo = replyMsg,
                            atMentions = mentions,
                            clientMsgId = pendingId,
                            hikariaMarkdown = retryMd?.hikariaMarkdown,
                            onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                            onRejected = {
                                onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，重试发送失败")
                            },
                        )
                        if (sentOk) {
                            outgoingSendTracker.markDispatched(pendingId, attemptToken)
                        }
                        onMain {
                            if (!pendingOutgoingMeta.containsKey(pendingId) ||
                                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                            ) {
                                return@onMain
                            }
                            if (sentOk) {
                                schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                            } else {
                                outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                                markPendingFailed(roomId, pendingId)
                                emitToast("重试发送失败")
                            }
                        }
                    }
                    registerAndStartPendingJob(pendingId, job)
                } else {
                    val retryMd = prepareOutgoingHikariaMarkdown(text, mentions)
                    val sentOk = sendTextViaBridge(
                        roomId = roomId,
                        content = retryMd?.fallbackContent ?: text,
                        replyTo = replyMsg,
                        atMentions = mentions,
                        clientMsgId = pendingId,
                        hikariaMarkdown = retryMd?.hikariaMarkdown,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onRejected = {
                            onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，重试发送失败")
                        },
                    )
                    if (sentOk) {
                        outgoingSendTracker.markDispatched(pendingId, attemptToken)
                        schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                    } else {
                        outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                        markPendingFailed(roomId, pendingId)
                        emitToast("重试发送失败")
                    }
                }
            }
        }
    }

    fun deletePendingMessage(roomId: Long, pendingId: String) {
        pendingOutgoingMeta.remove(pendingId)
        cleanupSettledPendingTracking(pendingId)
        val current = messagesByRoom[roomId] ?: return
        messagesByRoom = messagesByRoom + (roomId to current.filterNot { it.id == pendingId })
    }

    private fun removePendingUploadHashesFor(pendingId: String) {
        pendingUploadHashes.removeByPendingId(pendingId)
    }

    internal fun registerPendingUploadHash(fileHash: String, roomId: Long, pendingId: String) {
        pendingUploadHashes.register(fileHash, roomId, pendingId)
    }

    internal fun handleSendMessageFailed(
        roomId: Long,
        fileHash: String?,
        @Suppress("UNUSED_PARAMETER") error: String,
        clientMsgId: String? = null,
    ) {
        val cleanClientMsgId = clientMsgId?.trim()?.takeIf { it.isNotEmpty() }
        val matchedByClientId = cleanClientMsgId != null && (
            pendingOutgoingMeta.containsKey(cleanClientMsgId) ||
                messagesByRoom[roomId].orEmpty().any { it.id == cleanClientMsgId }
            )
        val hasExplicitHash = !fileHash.isNullOrBlank()
        val mapped = pendingUploadHashes.consume(roomId, fileHash)
        val targetPendingId = when {
            matchedByClientId -> cleanClientMsgId
            mapped != null -> mapped
            !hasExplicitHash && cleanClientMsgId == null -> {
                messagesByRoom[roomId].orEmpty().firstOrNull { msg ->
                    msg.id.startsWith("pending-") &&
                        msg.isSelf &&
                        msg.sendStatus == SendStatus.SENDING &&
                        msg.files.any { !it.isImage && !it.isAudio } &&
                        outgoingSendTracker.hasDispatchedCurrentAttempt(msg.id)
                }?.id
            }
            else -> null
        } ?: return
        if (outgoingSendTracker.isUndispatchedRetryInFlight(targetPendingId)) {
            if (mapped != null && !fileHash.isNullOrBlank()) {
                pendingUploadHashes.register(fileHash, roomId, targetPendingId)
            }
            return
        }
        outgoingSendTracker.markExplicitServerFailure(
            targetPendingId,
            authoritativeClientMsgId = matchedByClientId,
        )
        pendingSendJobs.remove(targetPendingId)?.cancel()
        removePendingUploadHashesFor(targetPendingId)
        pendingTimeoutJobs.remove(targetPendingId)?.cancel()
        if (pendingVideoProgress.containsKey(targetPendingId)) {
            pendingVideoProgress = pendingVideoProgress - targetPendingId
        }
        if (pendingFileProgress.containsKey(targetPendingId)) {
            pendingFileProgress = pendingFileProgress - targetPendingId
        }
        markPendingFailed(roomId, targetPendingId)
    }

    private fun updatePendingStatus(roomId: Long, pendingId: String, status: SendStatus) {
        val current = messagesByRoom[roomId] ?: return
        val idx = findMessageIndexExact(roomId, current, pendingId)
        if (idx < 0) return
        val target = current[idx]
        val retryTime = if (status == SendStatus.SENDING) {
            pendingCreatedAtMs[pendingId] = System.currentTimeMillis()
            nextOptimisticBaseTime(roomId)
        } else {
            null
        }
        val failedFloorTime = if (status == SendStatus.FAILED) {
            var maxT = 0L
            for (m in current) {
                if (m.id != pendingId && !MessageWindowReducer.isActivelySendingPending(m) && m.time > maxT) {
                    maxT = m.time
                }
            }
            maxT
        } else {
            0L
        }
        val nextTime = when {
            retryTime != null -> retryTime
            status == SendStatus.FAILED && target.time <= failedFloorTime -> failedFloorTime + 1L
            else -> target.time
        }
        if (target.sendStatus == status && target.time == nextTime) return
        val updatedMsg = target.copy(sendStatus = status, time = nextTime)
        val updated = ArrayList<Message>(current.size).apply {
            addAll(current)
            set(idx, updatedMsg)
        }
        val finalList = if (target.time == nextTime) {
            val cachedIdx = roomMessagesIndexCache[roomId]
            if (cachedIdx != null && cachedIdx.source === current) {
                roomMessagesIndexCache[roomId] = RoomMessagesIndex(updated, cachedIdx.indexById, cachedIdx.privateDedupByKey)
            }
            updated
        } else {
            MessageWindowReducer.sortAndDedupe(updated)
        }
        messagesByRoom = messagesByRoom + (roomId to finalList)
    }

    private fun markPendingFailed(roomId: Long, pendingId: String) {
        updatePendingStatus(roomId, pendingId, SendStatus.FAILED)
    }

    private fun schedulePendingTimeout(
        roomId: Long,
        pendingId: String,
        timeoutMs: Long = DEFAULT_PENDING_SEND_TIMEOUT_MS,
        attemptToken: Long? = null,
    ) {
        val effectiveTimeoutMs = pendingTimeoutMsOverrideForTest ?: timeoutMs
        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            delay(effectiveTimeoutMs)
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId)) return@onMain
                if (attemptToken != null && !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)) {
                    return@onMain
                }
                val list = messagesByRoom[roomId] ?: return@onMain
                if (list.any { it.id == pendingId && it.sendStatus == SendStatus.SENDING }) {
                    if (attemptToken != null && !outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)) {
                        return@onMain
                    }
                    pendingSendJobs.remove(pendingId)?.cancel()
                    removePendingUploadHashesFor(pendingId)
                    if (pendingVideoProgress.containsKey(pendingId)) {
                        pendingVideoProgress = pendingVideoProgress - pendingId
                    }
                    if (pendingFileProgress.containsKey(pendingId)) {
                        pendingFileProgress = pendingFileProgress - pendingId
                    }
                    markPendingFailed(roomId, pendingId)
                }
            }
        }
        pendingTimeoutJobs.put(pendingId, job)?.cancel()
        if (!pendingOutgoingMeta.containsKey(pendingId) ||
            (attemptToken != null && !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken))
        ) {
            pendingTimeoutJobs.remove(pendingId, job)
            job.cancel()
            return
        }
        job.invokeOnCompletion {
            pendingTimeoutJobs.remove(pendingId, job)
        }
        job.start()
    }

    private fun resolveForwardTargets(targets: List<Pair<Long, String>>): List<Pair<Long, String>> {
        if (targets.isEmpty()) return emptyList()
        val seen = HashSet<Long>(targets.size)
        return buildList(targets.size) {
            for ((roomId, name) in targets) {
                if (!AiAssistantIds.isAiAssistantRoom(roomId) && seen.add(roomId)) {
                    add(roomId to ensureTargetRoomExists(roomId, name))
                }
            }
        }
    }

    private fun formatForwardTargetLabel(resolvedTargets: List<Pair<Long, String>>): String =
        if (resolvedTargets.size == 1) resolvedTargets.first().second else "${resolvedTargets.size} 个会话"

    private fun isHttpAssetUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun sendForwardPlanSync(
        plan: BridgeJsonMapper.ForwardMessagePlan,
        resolvedTargets: List<Pair<Long, String>>,
    ): Boolean {
        val cardCode = plan.cardCode
        if (!cardCode.isNullOrBlank()) {
            var anyOk = false
            for ((targetId, _) in resolvedTargets) {
                if (bridgeClient.sendForwardCopy(targetId, cardCode, emptyList(), messageType = plan.cardMessageType)) {
                    anyOk = true
                }
            }
            return anyOk
        }
        if (plan.audios.isNotEmpty()) {
            var anyOk = false
            for (audio in plan.audios) {
                val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(audio.url, currentBridgeBaseUrl, audio.type)
                val audioFid = audio.fid?.takeIf { it.isNotBlank() }
                val mediaItem = BridgeJsonMapper.ForwardMediaItem(
                    type = audio.type.ifBlank { "audio/silk" },
                    url = resolvedUrl,
                    fid = audioFid,
                )
                for ((targetId, _) in resolvedTargets) {
                    if (bridgeClient.sendForwardCopy(targetId, "", listOf(mediaItem))) {
                        anyOk = true
                    }
                }
            }
            if (plan.textContent.isNotEmpty()) {
                for ((targetId, _) in resolvedTargets) {
                    if (bridgeClient.sendForwardCopy(targetId, plan.textContent, mediaItems = emptyList())) {
                        anyOk = true
                    }
                }
            }
            return anyOk
        }
        val mediaItems = plan.images.mapIndexed { idx, img ->
            val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(img.url, currentBridgeBaseUrl, img.type)
            BridgeJsonMapper.ForwardMediaItem(
                type = img.type,
                url = resolvedUrl,
                order = plan.imageOrders.getOrNull(idx),
            )
        }
        var anyOk = false
        for ((targetId, _) in resolvedTargets) {
            if (bridgeClient.sendForwardCopy(
                    targetRoomId = targetId,
                    content = plan.textContent,
                    mediaItems = mediaItems,
                    sticker = plan.isSticker,
                    imageSummary = prefsState.effectiveCustomMessageSummary,
                )
            ) {
                anyOk = true
            }
        }
        return anyOk
    }

    private suspend fun readLocalOrCachedImageDataUri(
        roomId: Long,
        messageId: String,
        img: MessageFile,
    ): String? {
        val resolved = BridgeJsonMapper.resolveBridgeAssetUrl(img.url, currentBridgeBaseUrl, img.type)
        if (resolved.startsWith("data:", ignoreCase = true)) return resolved
        val mime = img.type.ifBlank { "image/jpeg" }
        val maxBytes = OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES.toLong()
        val bytes: ByteArray? = withContext(Dispatchers.IO) {
            when {
                resolved.startsWith("file://", ignoreCase = true) -> {
                    val path = Uri.parse(resolved).path ?: resolved.removePrefix("file://")
                    val localFile = File(path)
                    if (localFile.exists() && localFile.isFile && localFile.length() in 1L..maxBytes) {
                        runCatching { localFile.readBytes() }.getOrNull()
                    } else {
                        null
                    }
                }
                resolved.startsWith("content://", ignoreCase = true) -> {
                    val ctx = appContext
                    if (ctx != null) {
                        runCatching {
                            ctx.contentResolver.openInputStream(Uri.parse(resolved))?.use { stream ->
                                readBoundedBytesOrThrow(stream, maxBytes, "图片体积超过限制")
                            }
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                else -> {
                    val mediaMgr = mediaCache
                    val key = MediaCacheKey.forMessageFile(roomId, messageId, img)
                    val cached = mediaMgr?.getCachedOriginalFile(key, resolved, touchAccess = true)
                    if (cached != null && cached.exists() && cached.isFile && cached.length() in 1L..maxBytes) {
                        runCatching { cached.readBytes() }.getOrNull()
                    } else {
                        null
                    }
                }
            }
        }
        if (bytes == null || bytes.isEmpty()) return null
        return "data:$mime;base64," + Base64.getEncoder().encodeToString(bytes)
    }

    private suspend fun resolveLocalImageDataUrisForForward(messages: List<Message>): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (msg in messages) {
            for (file in msg.files) {
                if (!file.isImage) continue
                val url = file.url
                if (url.isBlank() || result.containsKey(url)) continue
                val resolved = BridgeJsonMapper.resolveBridgeAssetUrl(url, currentBridgeBaseUrl, file.type)
                if (resolved.startsWith("file://", ignoreCase = true) ||
                    resolved.startsWith("content://", ignoreCase = true)
                ) {
                    val dataUri = readLocalOrCachedImageDataUri(msg.roomId, msg.id, file)
                    if (!dataUri.isNullOrBlank()) {
                        result[url] = dataUri
                    }
                }
            }
        }
        return result
    }

    private suspend fun resolveForwardImageItem(
        msg: Message,
        img: MessageFile,
        order: Int?,
    ): BridgeJsonMapper.ForwardMediaItem? {
        val resolved = BridgeJsonMapper.resolveBridgeAssetUrl(img.url, currentBridgeBaseUrl, img.type)
        if (resolved.startsWith("data:", ignoreCase = true)) {
            return BridgeJsonMapper.ForwardMediaItem(type = img.type, b64 = resolved, order = order)
        }
        if (isHttpAssetUrl(resolved)) {
            return BridgeJsonMapper.ForwardMediaItem(type = img.type, url = resolved, order = order)
        }
        val dataUri = readLocalOrCachedImageDataUri(msg.roomId, msg.id, img)
        if (!dataUri.isNullOrBlank()) {
            return BridgeJsonMapper.ForwardMediaItem(type = img.type, b64 = dataUri, order = order)
        }
        if (msg.id.isNotBlank() && !msg.id.startsWith("pending-")) {
            val freshUrl = bridgeClient.fetchMsgNewUrl(msg.id).getOrNull()?.takeIf { isHttpAssetUrl(it) }
            if (freshUrl != null) {
                return BridgeJsonMapper.ForwardMediaItem(type = img.type, url = freshUrl, order = order)
            }
        }
        return null
    }

    private suspend fun resolveForwardAudioItem(
        msg: Message,
        audio: MessageFile,
    ): BridgeJsonMapper.ForwardMediaItem? {
        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(audio.url, currentBridgeBaseUrl, audio.type)
        val httpUrl = resolvedUrl.takeIf { isHttpAssetUrl(it) }.orEmpty()
        val fid = audio.fid?.takeIf { it.isNotBlank() }
        var cachedFile = ensureVoiceFileCached(msg.roomId, msg.id, audio)
        if (cachedFile == null && httpUrl.isBlank() && msg.id.isNotBlank() && !msg.id.startsWith("pending-")) {
            val freshUrl = bridgeClient.fetchMsgNewUrl(msg.id).getOrNull()?.takeIf { isHttpAssetUrl(it) }
            if (freshUrl != null) {
                cachedFile = ensureVoiceFileCached(msg.roomId, msg.id, audio.copy(url = freshUrl))
            }
        }
        val mime = audio.type.ifBlank { "audio/silk" }
        val dataUri = cachedFile?.takeIf {
            it.exists() && it.isFile && it.length() in 1L..OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES.toLong()
        }?.let { localFile ->
            val bytes = withContext(Dispatchers.IO) { runCatching { localFile.readBytes() }.getOrNull() }
            if (bytes != null && bytes.isNotEmpty()) {
                "data:$mime;base64," + Base64.getEncoder().encodeToString(bytes)
            } else {
                null
            }
        }
        if (dataUri == null && fid == null && httpUrl.isBlank()) return null
        return BridgeJsonMapper.ForwardMediaItem(
            type = mime,
            url = httpUrl,
            b64 = dataUri,
            fid = fid,
        )
    }

    suspend fun refreshRemoteMediaUrl(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        previousUrl: String? = null,
        persistToMessage: Boolean = true,
    ): String? {
        if (!bridgeClient.isConnected) return null
        val workspaceRelPath = AiAssistantIds.parseWorkspaceFilePath(file.fid)
        if (workspaceRelPath != null) {
            return bridgeClient.getAiWorkspaceDownloadUrl(
                assistantId = aiAssistantProfile.assistantId,
                path = workspaceRelPath,
            ).getOrNull()
        }
        val normalizedPrevious = previousUrl?.trim()?.takeIf { it.isNotEmpty() }?.let {
            BridgeJsonMapper.resolveBridgeAssetUrl(it, currentBridgeBaseUrl, file.type)
        }
        fun acceptCandidate(raw: String?): String? {
            val resolved = raw?.trim()?.takeIf { it.isNotEmpty() }?.let {
                BridgeJsonMapper.resolveBridgeAssetUrl(it, currentBridgeBaseUrl, file.type)
            } ?: return null
            if (!isHttpAssetUrl(resolved)) return null
            if (BridgeJsonMapper.isMissingNtDownloadRkey(resolved)) return null
            return resolved
        }

        val fid = file.fid?.takeIf { it.isNotBlank() }
        val canByMsgId = messageId.isNotBlank() && !messageId.startsWith("pending-")
        var sameUrlFallback: String? = null

        suspend fun pickPreferred(fetch: suspend () -> String?): String? {
            val candidate = acceptCandidate(fetch()) ?: return null
            if (normalizedPrevious == null || candidate != normalizedPrevious) {
                return candidate
            }
            if (sameUrlFallback == null) sameUrlFallback = candidate
            return null
        }

        val resolved = if (file.isVideo) {
            (if (canByMsgId) pickPreferred { bridgeClient.fetchMsgNewUrl(messageId).getOrNull() } else null)
                ?: run {
                    val ntVideoId = BridgeJsonMapper.extractNtFileId(file.url)
                        ?: fid?.takeIf { !it.startsWith("protobuf://", ignoreCase = true) }
                    if (!ntVideoId.isNullOrBlank()) {
                        val urlAppId = BridgeJsonMapper.extractNtAppId(file.url)
                        val videoAppId = if (BridgeJsonMapper.isNtVideoAppId(urlAppId)) {
                            urlAppId!!
                        } else if (roomId > 0L) {
                            "1413"
                        } else {
                            "1415"
                        }
                        pickPreferred { bridgeClient.fetchNtPicUrl(ntVideoId, videoAppId).getOrNull() }
                    } else {
                        null
                    }
                }
                ?: if (fid != null && !fid.startsWith("protobuf://", ignoreCase = true) && roomId != 0L) {
                    pickPreferred {
                        if (roomId < 0L) {
                            bridgeClient.fetchGroupFileUrl(-roomId, fid).getOrNull()
                        } else {
                            bridgeClient.fetchPrivateFileUrl(fid).getOrNull()
                        }
                    }
                } else {
                    null
                }
        } else {
            (if (fid != null && roomId != 0L) {
                pickPreferred {
                    if (roomId < 0L) {
                        bridgeClient.fetchGroupFileUrl(-roomId, fid).getOrNull()
                    } else {
                        bridgeClient.fetchPrivateFileUrl(fid).getOrNull()
                    }
                }
            } else {
                null
            }) ?: if (canByMsgId) pickPreferred { bridgeClient.fetchMsgNewUrl(messageId).getOrNull() } else null
        } ?: if (normalizedPrevious == null) sameUrlFallback else null

        if (resolved != null && persistToMessage && roomId != 0L && canByMsgId) {
            onMain {
                val roomMsgs = messagesByRoom[roomId]
                val msgIdx = if (roomMsgs != null) findMessageIndexExact(roomId, roomMsgs, messageId) else -1
                val fileIdx = roomMsgs?.getOrNull(msgIdx)
                    ?.files
                    ?.indexOfFirst { it == file || (file.order != null && it.order == file.order) || (!fid.isNullOrBlank() && it.fid == fid) }
                    ?.takeIf { it >= 0 }
                applyRenewedUrlToMessage(roomId, messageId, resolved, fileIdx)
            }
        }
        return resolved
    }

    private suspend fun resolveFreshRemoteAttachmentUrl(
        msg: Message,
        file: MessageFile,
    ): String? = refreshRemoteMediaUrl(
        roomId = msg.roomId,
        messageId = msg.id,
        file = file,
        previousUrl = file.url.takeIf { it.isNotBlank() },
        persistToMessage = false,
    ) ?: refreshRemoteMediaUrl(
        roomId = msg.roomId,
        messageId = msg.id,
        file = file,
        previousUrl = null,
        persistToMessage = false,
    )

    private fun downloadUrlToTempFile(url: String, fileNameHint: String): Result<File> = runCatching {
        val dir = resolvedPaths?.mediaCacheDir?.let { File(it, "forward_tmp") }
            ?: appContext?.cacheDir?.let { File(it, "forward_tmp") }
            ?: File(System.getProperty("java.io.tmpdir"), "hikaria_forward_tmp")
        dir.mkdirs()
        val safeName = fileNameHint.replace(Regex("""[^A-Za-z0-9._-]"""), "_").takeLast(64).ifBlank { "media.bin" }
        val tempFile = File.createTempFile("fwd_", "_$safeName", dir)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MediaCacheManager.BROWSER_USER_AGENT)
            .build()
        sharedStickerHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                tempFile.delete()
                throw IllegalStateException("下载失败 (HTTP ${resp.code})")
            }
            val body = resp.body ?: run {
                tempFile.delete()
                throw IllegalStateException("下载响应体为空")
            }
            body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
        if (tempFile.length() <= 0L) {
            tempFile.delete()
            throw IllegalStateException("下载的文件为空")
        }
        tempFile
    }

    private suspend fun withPreparedForwardAttachmentFile(
        msg: Message,
        file: MessageFile,
        block: suspend (File) -> Result<Int>,
    ): Result<Int> {
        val resolvedInitial = BridgeJsonMapper.resolveBridgeAssetUrl(file.url, currentBridgeBaseUrl, file.type)
        if (resolvedInitial.startsWith("file://", ignoreCase = true)) {
            val path = Uri.parse(resolvedInitial).path ?: resolvedInitial.removePrefix("file://")
            val localFile = File(path)
            if (localFile.exists() && localFile.isFile && localFile.length() > 0L) {
                return block(localFile)
            }
        }
        if (resolvedInitial.startsWith("content://", ignoreCase = true)) {
            val ctx = appContext
            if (ctx != null) {
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(ctx.cacheDir, "forward_tmp").apply { mkdirs() }
                        val rawName = file.name?.trim().orEmpty().ifBlank { "forward_media" }
                        val safeName = rawName.replace(Regex("""[^A-Za-z0-9._-]"""), "_").takeLast(64)
                        val tmp = File.createTempFile("fwd_uri_", "_$safeName", dir)
                        ctx.contentResolver.openInputStream(Uri.parse(resolvedInitial))?.use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                        } ?: run {
                            tmp.delete()
                            throw IllegalStateException("无法读取本地媒体文件")
                        }
                        if (tmp.length() <= 0L) {
                            tmp.delete()
                            throw IllegalStateException("本地媒体文件为空")
                        }
                        tmp
                    }
                }
                val tmpFile = copied.getOrNull()
                if (tmpFile != null) {
                    return try {
                        block(tmpFile)
                    } finally {
                        withContext(Dispatchers.IO) { tmpFile.delete() }
                    }
                }
            }
        }

        val mediaMgr = mediaCache
        val primaryKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, file)
        val cached = withContext(Dispatchers.IO) {
            if (file.isImage) {
                mediaMgr?.getCachedOriginalFile(primaryKey, resolvedInitial, touchAccess = true)
                    ?.takeIf { it.exists() && it.isFile && it.length() > 0L }
                    ?: if (resolvedInitial != file.url) {
                        mediaMgr?.getCachedFile(
                            MediaCacheKey.forMessageFile(msg.roomId, msg.id, file.copy(url = resolvedInitial)),
                            touchAccess = true,
                        )?.takeIf { it.exists() && it.isFile && it.length() > 0L }
                    } else {
                        null
                    }
            } else {
                mediaMgr?.getCachedFileForMessageFile(
                    roomId = msg.roomId,
                    messageId = msg.id,
                    file = file,
                    resolvedUrl = resolvedInitial,
                    touchAccess = true,
                )?.takeIf { it.exists() && it.isFile && it.length() > 0L }
            }
        }
        if (cached != null) {
            return block(cached)
        }

        val initialHttpUrl = resolvedInitial.takeIf { isHttpAssetUrl(it) }
        val resolvedUrl = initialHttpUrl ?: resolveFreshRemoteAttachmentUrl(msg, file)
            ?: return Result.failure(
                IllegalStateException(if (file.isVideo) "暂无可用的视频下载链接" else "暂无可用的文件下载链接"),
            )

        val category = if (file.isVideo) MediaCacheCategory.VIDEOS else MediaCacheCategory.FILES
        val suggestedName = file.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (file.isVideo) "video_${System.currentTimeMillis()}.mp4" else "file_${System.currentTimeMillis()}"
        if (mediaMgr != null) {
            var activeUrl = resolvedUrl
            var activeKey = MediaCacheKey.forMessageFile(
                msg.roomId,
                msg.id,
                if (activeUrl != file.url) file.copy(url = activeUrl) else file,
            )
            var dlRes = mediaMgr.downloadAndCache(
                cacheKey = activeKey,
                roomId = msg.roomId,
                messageId = msg.id,
                category = category,
                url = activeUrl,
                suggestedName = suggestedName,
                mimeType = file.type,
            )
            if (dlRes.isFailure && initialHttpUrl != null) {
                val refreshed = resolveFreshRemoteAttachmentUrl(msg, file)
                if (!refreshed.isNullOrBlank() && refreshed != activeUrl) {
                    activeUrl = refreshed
                    val fileIdx = msg.files.indexOfFirst { it == file }.takeIf { it >= 0 }
                    onMain { applyRenewedUrlToMessage(msg.roomId, msg.id, refreshed, fileIdx) }
                    activeKey = MediaCacheKey.forMessageFile(msg.roomId, msg.id, file.copy(url = refreshed))
                    dlRes = mediaMgr.downloadAndCache(
                        cacheKey = activeKey,
                        roomId = msg.roomId,
                        messageId = msg.id,
                        category = category,
                        url = refreshed,
                        suggestedName = suggestedName,
                        mimeType = file.type,
                    )
                }
            }
            val downloaded = dlRes.getOrElse { return Result.failure(it) }
            onMain { cacheRevision += 1 }
            return block(downloaded)
        }

        var tempRes = withContext(Dispatchers.IO) { downloadUrlToTempFile(resolvedUrl, suggestedName) }
        if (tempRes.isFailure && initialHttpUrl != null) {
            val refreshed = resolveFreshRemoteAttachmentUrl(msg, file)
            if (!refreshed.isNullOrBlank() && refreshed != resolvedUrl) {
                tempRes = withContext(Dispatchers.IO) { downloadUrlToTempFile(refreshed, suggestedName) }
            }
        }
        val tempFile = tempRes.getOrElse { return Result.failure(it) }
        return try {
            block(tempFile)
        } finally {
            withContext(Dispatchers.IO) { tempFile.delete() }
        }
    }

    private suspend fun forwardAttachmentFileToRooms(
        msg: Message,
        file: MessageFile,
        resolvedTargets: List<Pair<Long, String>>,
    ): Result<Int> = withPreparedForwardAttachmentFile(msg, file) { localFile ->
        val rawName = file.name?.trim().orEmpty()
        val fileName = when {
            rawName.isNotEmpty() -> if (file.isVideo && '.' !in rawName) "$rawName.mp4" else rawName
            file.isVideo -> "video_${System.currentTimeMillis()}.mp4"
            else -> localFile.name.ifBlank { "file_${System.currentTimeMillis()}" }
        }
        val mimeType = file.type.trim().ifBlank {
            if (file.isVideo) "video/mp4" else "application/octet-stream"
        }
        val aiTargets = resolvedTargets.filter { AiAssistantIds.isAiAssistantRoom(it.first) }
        val qqTargets = resolvedTargets.filterNot { AiAssistantIds.isAiAssistantRoom(it.first) }
        var sentTargets = 0
        if (aiTargets.isNotEmpty()) {
            val maxBytes = 25L * 1024L * 1024L
            if (localFile.length() > maxBytes) {
                if (qqTargets.isEmpty()) {
                    return@withPreparedForwardAttachmentFile Result.failure(
                        IllegalStateException("转发至 AI 助手的文件不能超过 25 MB"),
                    )
                }
            } else if (supportsBridgeAiWorkspace && supportsBridgeAiRuntime) {
                val bytes = runCatching { localFile.readBytes() }.getOrNull()
                if (bytes != null) {
                    val uploaded = bridgeClient.uploadAiWorkspaceFile(
                        assistantId = aiAssistantProfile.assistantId,
                        fileName = fileName,
                        bytes = bytes,
                        mimeType = mimeType,
                        dir = "inbox",
                    ).getOrNull()
                    if (uploaded != null) {
                        val sendRes = bridgeClient.sendAiAssistantRuntimeMessage(
                            text = "",
                            images = emptyList(),
                            files = listOf(uploaded),
                        )
                        if (sendRes.isSuccess) {
                            sentTargets += aiTargets.size
                        }
                    }
                }
            }
        }
        if (qqTargets.isNotEmpty()) {
            val fileHash = bridgeClient.uploadFileForForward(fileName, localFile).getOrElse {
                if (sentTargets > 0) return@withPreparedForwardAttachmentFile Result.success(sentTargets)
                return@withPreparedForwardAttachmentFile Result.failure(it)
            }
            for ((targetRoomId, _) in qqTargets) {
                val ok = bridgeClient.emitUploadedFileMessage(
                    targetRoomId = targetRoomId,
                    fileHash = fileHash,
                    fileName = fileName,
                    fileSize = localFile.length(),
                    mimeType = mimeType,
                    asVideo = file.isVideo,
                    videoWidth = file.width,
                    videoHeight = file.height,
                    videoDurationSec = file.durationSec,
                )
                if (ok) sentTargets += 1
            }
        }
        if (sentTargets > 0) {
            Result.success(sentTargets)
        } else {
            Result.failure(IllegalStateException("Bifröst 连接已断开，发送失败"))
        }
    }

    private suspend fun forwardPlanAsyncToRooms(
        msg: Message,
        plan: BridgeJsonMapper.ForwardMessagePlan,
        resolvedTargets: List<Pair<Long, String>>,
    ): Result<Boolean> {
        val cardCode = plan.cardCode
        if (!cardCode.isNullOrBlank()) {
            var anyOk = false
            for ((targetId, _) in resolvedTargets) {
                if (bridgeClient.sendForwardCopy(targetId, cardCode, emptyList(), messageType = plan.cardMessageType)) {
                    anyOk = true
                }
            }
            return Result.success(anyOk)
        }

        val forwardCard = plan.forwardCardFallback
        if (forwardCard != null) {
            var fetched = bridgeClient.fetchForwardMessages(forwardCard.resId, forwardCard.fileName)
            val needsFallback = (fetched.isFailure || MessageFormatter.isForwardErrorResult(fetched.getOrNull().orEmpty())) &&
                forwardCard.fallbackResId.isNotBlank() &&
                forwardCard.fallbackResId != forwardCard.resId
            if (needsFallback) {
                fetched = bridgeClient.fetchForwardMessages(forwardCard.fallbackResId, "MultiMsg")
            }
            val forwardMsgs = fetched.getOrNull()?.takeIf {
                it.isNotEmpty() && !MessageFormatter.isForwardErrorResult(it)
            } ?: return Result.failure(fetched.exceptionOrNull() ?: IllegalStateException("合并转发消息加载失败"))
            val localImageMap = resolveLocalImageDataUrisForForward(forwardMsgs)
            val originGroupId = if (msg.roomId < 0L) -msg.roomId else null
            var anyOk = false
            for ((targetId, _) in resolvedTargets) {
                val ok = bridgeClient.makeForward(
                    messages = forwardMsgs,
                    isTargetDm = targetId > 0L,
                    originGroupId = originGroupId,
                    targetRoomId = targetId,
                    resolvedLocalImageDataUris = localImageMap,
                )
                if (ok) anyOk = true
            }
            return Result.success(anyOk)
        }

        var anySent = false
        var lastError: Throwable? = null

        val aiTargets = resolvedTargets.filter { AiAssistantIds.isAiAssistantRoom(it.first) }
        val qqTargets = resolvedTargets.filterNot { AiAssistantIds.isAiAssistantRoom(it.first) }

        if (plan.images.isNotEmpty()) {
            if (aiTargets.isNotEmpty()) {
                val aiAttachments = ArrayList<AiChatImageAttachment>()
                for ((idx, img) in plan.images.take(6).withIndex()) {
                    withPreparedForwardAttachmentFile(msg, img) { localFile ->
                        val encoded = encodeFileAsVisionJpegWithSizeAndroid(
                            sourceFile = localFile,
                            maxDimensionPx = 1536,
                            quality = 84,
                        )
                        if (encoded != null) {
                            aiAttachments.add(
                                AiChatImageAttachment(
                                    label = img.name?.take(40)?.ifBlank { null } ?: "图片 ${idx + 1}",
                                    mimeType = "image/jpeg",
                                    base64Data = Base64.getEncoder().encodeToString(encoded.first),
                                    width = encoded.second,
                                    height = encoded.third,
                                ),
                            )
                        }
                        Result.success(1)
                    }
                }
                if (aiAttachments.isNotEmpty() || plan.textContent.isNotEmpty()) {
                    onMain {
                        sendAiAssistantMessage(
                            rawText = plan.textContent.trim(),
                            images = aiAttachments,
                        )
                    }
                    anySent = true
                }
            }
            if (qqTargets.isNotEmpty()) {
                val resolvedMedia = buildList {
                    plan.images.forEachIndexed { idx, img ->
                        val item = resolveForwardImageItem(msg, img, plan.imageOrders.getOrNull(idx))
                        if (item != null) add(item)
                    }
                }
                if (resolvedMedia.isNotEmpty() || plan.textContent.isNotEmpty()) {
                    for ((targetId, _) in qqTargets) {
                        if (bridgeClient.sendForwardCopy(
                                targetRoomId = targetId,
                                content = plan.textContent,
                                mediaItems = resolvedMedia,
                                sticker = plan.isSticker && resolvedMedia.isNotEmpty(),
                                imageSummary = prefsState.effectiveCustomMessageSummary,
                            )
                        ) {
                            anySent = true
                        }
                    }
                } else if (!anySent) {
                    lastError = IllegalStateException("图片加载失败，无法转发")
                }
            }
        }

        for (audio in plan.audios) {
            val audioItem = resolveForwardAudioItem(msg, audio)
            if (audioItem != null) {
                for ((targetId, _) in resolvedTargets) {
                    if (bridgeClient.sendForwardCopy(targetId, "", listOf(audioItem))) {
                        anySent = true
                    }
                }
            } else {
                lastError = IllegalStateException("语音读取失败，无法转发")
            }
        }

        for (video in plan.videos) {
            forwardAttachmentFileToRooms(msg, video, resolvedTargets)
                .onSuccess { anySent = true }
                .onFailure { lastError = it }
        }

        for (doc in plan.documents) {
            forwardAttachmentFileToRooms(msg, doc, resolvedTargets)
                .onSuccess { anySent = true }
                .onFailure { lastError = it }
        }

        if (plan.images.isEmpty() && plan.textContent.isNotEmpty()) {
            if (aiTargets.isNotEmpty()) {
                onMain { sendAiAssistantMessage(rawText = plan.textContent.trim()) }
                anySent = true
            }
            for ((targetId, _) in qqTargets) {
                if (bridgeClient.sendForwardCopy(targetId, plan.textContent, mediaItems = emptyList())) {
                    anySent = true
                }
            }
        }

        return if (anySent) {
            Result.success(true)
        } else {
            Result.failure(lastError ?: IllegalStateException("转发失败"))
        }
    }

    fun forwardMessageToRooms(
        message: Message,
        targets: List<Pair<Long, String>>,
    ): Boolean = forwardMessagesIndividuallyToRooms(listOf(message), targets)

    fun forwardMessageToRoom(
        message: Message,
        targetRoomId: Long,
        targetRoomName: String? = null,
    ): Boolean = forwardMessageToRooms(message, listOf(targetRoomId to targetRoomName.orEmpty()))

    fun forwardMessagesIndividuallyToRooms(
        messages: List<Message>,
        targets: List<Pair<Long, String>>,
    ): Boolean {
        val sorted = messages.filterNot { it.system || it.deleted }.sortedBy { it.time }
        if (sorted.isEmpty()) {
            emitToast("请选择要转发的消息")
            return false
        }
        val resolvedTargets = resolveForwardTargets(targets)
        if (resolvedTargets.isEmpty()) {
            emitToast("请选择转发目标")
            return false
        }
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法转发消息")
            return false
        }
        val planned = sorted.mapNotNull { msg ->
            val plan = BridgeJsonMapper.planForwardMessage(msg)
            if (plan.hasAnyContent) msg to plan else null
        }
        if (planned.isEmpty()) {
            emitToast(if (sorted.size == 1) "该消息暂无可转发的内容" else "所选消息暂无可转发的内容")
            return false
        }
        val targetLabel = formatForwardTargetLabel(resolvedTargets)
        val hasAiTarget = resolvedTargets.any { AiAssistantIds.isAiAssistantRoom(it.first) }
        val needsAsync = hasAiTarget || planned.any { (_, plan) -> plan.requiresAsyncPreparation(currentBridgeBaseUrl) }
        if (!needsAsync) {
            var sentCount = 0
            for ((_, plan) in planned) {
                if (sendForwardPlanSync(plan, resolvedTargets)) {
                    sentCount += 1
                }
            }
            when {
                sentCount == sorted.size && sentCount == 1 -> emitToast("已转发至 $targetLabel")
                sentCount == sorted.size -> emitToast("已逐条转发 $sentCount 条消息至 $targetLabel")
                sentCount > 0 -> emitToast("已逐条转发 $sentCount/${sorted.size} 条消息至 $targetLabel")
                else -> emitToast("转发失败")
            }
            return sentCount > 0
        }

        val hasHeavyAttachment = planned.any { (_, p) -> p.videos.isNotEmpty() || p.documents.isNotEmpty() }
        emitToast(if (hasHeavyAttachment) "正在准备转发媒体或文件…" else "正在准备转发消息…")
        ioScope.launch {
            var sentCount = 0
            var lastErrorMsg: String? = null
            for ((msg, plan) in planned) {
                val res = forwardPlanAsyncToRooms(msg, plan, resolvedTargets)
                if (res.getOrDefault(false)) {
                    sentCount += 1
                } else {
                    lastErrorMsg = res.exceptionOrNull()?.message
                }
            }
            onMain {
                when {
                    sentCount == sorted.size && sentCount == 1 -> emitToast("已转发至 $targetLabel")
                    sentCount == sorted.size -> emitToast("已逐条转发 $sentCount 条消息至 $targetLabel")
                    sentCount > 0 -> emitToast("已逐条转发 $sentCount/${sorted.size} 条消息至 $targetLabel")
                    else -> emitToast(lastErrorMsg?.takeIf { it.isNotBlank() } ?: "转发失败")
                }
            }
        }
        return true
    }

    fun forwardMessagesIndividually(
        messages: List<Message>,
        targetRoomId: Long,
        targetRoomName: String? = null,
    ): Boolean = forwardMessagesIndividuallyToRooms(messages, listOf(targetRoomId to targetRoomName.orEmpty()))

    fun dismissRoomUnreadBanner(roomId: Long) {
        if (roomEntryUnreadByRoom.containsKey(roomId)) {
            roomEntryUnreadByRoom = roomEntryUnreadByRoom - roomId
        }
    }

    fun dismissRoomEntryMention(roomId: Long) {
        if (roomEntryMentionByRoom.containsKey(roomId)) {
            roomEntryMentionByRoom = roomEntryMentionByRoom - roomId
        }
    }

    private fun clearDeferredMentions(roomId: Long) {
        if (deferredMentionsByRoom.containsKey(roomId)) {
            deferredMentionsByRoom = deferredMentionsByRoom - roomId
        }
    }

    private fun recordDeferredMentionIfNeeded(roomId: Long, message: Message) {
        val detected = MessageMentionDetector.detectForUser(message, selfAccount?.uin ?: 0L)
        if (detected == MentionType.NONE) return
        val existing = deferredMentionsByRoom[roomId].orEmpty()
        if (existing.any { MessageIdMatcher.isEquivalent(it.messageId, message.id) }) return
        val item = PendingMentionItem(
            messageId = message.id,
            mentionType = detected,
            time = message.time,
            fromNewerIncoming = true,
        )
        deferredMentionsByRoom = deferredMentionsByRoom + (roomId to (existing + item))
    }

    private fun removeDeferredMentionById(messageId: String, roomId: Long? = null) {
        if (messageId.isBlank() || deferredMentionsByRoom.isEmpty()) return
        val next = LinkedHashMap<Long, List<PendingMentionItem>>(deferredMentionsByRoom.size)
        var changed = false
        for ((rid, list) in deferredMentionsByRoom) {
            if (roomId != null && rid != roomId) {
                next[rid] = list
                continue
            }
            val filtered = list.filterNot {
                MessageIdMatcher.isEquivalent(it.messageId, messageId) ||
                    MessageIdMatcher.isDuplicateMessageId(it.messageId, messageId)
            }
            if (filtered.size != list.size) {
                changed = true
                if (filtered.isNotEmpty()) next[rid] = filtered
            } else {
                next[rid] = list
            }
        }
        if (changed) {
            deferredMentionsByRoom = next
        }
    }

    fun markMessageUnreadFrom(roomId: Long, messageId: String) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return
        if (messageId.isBlank()) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法标为未读")
            return
        }
        ioScope.launch {
            val count = bridgeClient.markMessageUnread(roomId, messageId)
            onMain {
                if (count > 0) {
                    val nextRooms = rooms.map { room ->
                        if (room.roomId == roomId) {
                            room.copy(unreadCount = count, mention = MentionType.NONE, atMessageId = null)
                        } else {
                            room
                        }
                    }
                    rooms = nextRooms
                    persistRooms(nextRooms)
                    roomEntryUnreadByRoom = roomEntryUnreadByRoom + (roomId to (count to messageId))
                    emitToast("已从该消息起标为未读 ($count)")
                } else {
                    emitToast("未找到对应未读位置")
                }
            }
        }
    }

    fun forwardMessagesMergedToRooms(
        messages: List<Message>,
        originRoomId: Long,
        targets: List<Pair<Long, String>>,
    ): Boolean {
        if (AiAssistantIds.isAiAssistantRoom(originRoomId)) {
            emitToast("AI 助手消息暂不支持合并转发，请使用逐条转发")
            return false
        }
        val sorted = messages.filterNot { it.system || it.deleted }.sortedBy { it.time }
        if (sorted.isEmpty()) {
            emitToast("请选择要合并转发的消息")
            return false
        }
        val resolvedTargets = resolveForwardTargets(targets)
        if (resolvedTargets.isEmpty()) {
            emitToast("请选择转发目标")
            return false
        }
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法合并转发")
            return false
        }
        val originGroupId = if (originRoomId < 0L) -originRoomId else null
        val targetLabel = formatForwardTargetLabel(resolvedTargets)
        val hasLocalImages = sorted.any { msg ->
            msg.files.any { f ->
                if (!f.isImage) return@any false
                val resolved = BridgeJsonMapper.resolveBridgeAssetUrl(f.url, currentBridgeBaseUrl, f.type)
                resolved.startsWith("file://", ignoreCase = true) ||
                    resolved.startsWith("content://", ignoreCase = true)
            }
        }
        if (hasLocalImages) {
            emitToast("正在准备合并转发…")
            ioScope.launch {
                val localImageMap = resolveLocalImageDataUrisForForward(sorted)
                var sentTargets = 0
                for ((targetRoomId, _) in resolvedTargets) {
                    val ok = bridgeClient.makeForward(
                        messages = sorted,
                        isTargetDm = targetRoomId > 0L,
                        originGroupId = originGroupId,
                        targetRoomId = targetRoomId,
                        resolvedLocalImageDataUris = localImageMap,
                    )
                    if (ok) sentTargets += 1
                }
                onMain {
                    emitToast(
                        when {
                            sentTargets == resolvedTargets.size -> "已合并转发至 $targetLabel"
                            sentTargets > 0 -> "已合并转发至 $sentTargets/${resolvedTargets.size} 个会话"
                            else -> "合并转发失败"
                        },
                    )
                }
            }
            return true
        }
        var sentTargets = 0
        for ((targetRoomId, _) in resolvedTargets) {
            val ok = bridgeClient.makeForward(
                messages = sorted,
                isTargetDm = targetRoomId > 0L,
                originGroupId = originGroupId,
                targetRoomId = targetRoomId,
            )
            if (ok) sentTargets += 1
        }
        emitToast(
            when {
                sentTargets == resolvedTargets.size -> "已合并转发至 $targetLabel"
                sentTargets > 0 -> "已合并转发至 $sentTargets/${resolvedTargets.size} 个会话"
                else -> "合并转发失败"
            },
        )
        return sentTargets > 0
    }

    fun forwardMessagesMerged(
        messages: List<Message>,
        originRoomId: Long,
        targetRoomId: Long,
        targetRoomName: String? = null,
    ): Boolean = forwardMessagesMergedToRooms(messages, originRoomId, listOf(targetRoomId to targetRoomName.orEmpty()))

    suspend fun fetchRoomImageMessages(roomId: Long, offset: Int = 0): Result<List<Message>> {
        val store = cacheStore
        if (!bridgeClient.isConnected) {
            if (store != null) {
                val local = withContext(Dispatchers.IO) {
                    store.loadImageMessagesLocal(roomId, offset, 20)
                }
                return Result.success(local)
            }
        }
        val res = bridgeClient.fetchImageMessages(roomId, offset)
        return res.map { fetched ->
            if (fetched.isEmpty()) return@map fetched
            val inMemoryById = messagesByRoom[roomId].orEmpty().associateBy { it.id }
            val localById = if (store != null) {
                withContext(Dispatchers.IO) {
                    store.loadMessagesByIdsLocal(roomId, fetched.map { it.id })
                }
            } else {
                emptyMap()
            }
            fetched.map { msg ->
                val withDb = localById[msg.id]?.let {
                    RecallInfoFormatter.preserveRevealedState(
                        incoming = MessageVisualClassifier.preserveRichFileMetadata(msg, it),
                        existing = it,
                    )
                } ?: msg
                inMemoryById[msg.id]?.let {
                    RecallInfoFormatter.preserveRevealedState(
                        incoming = MessageVisualClassifier.preserveRichFileMetadata(withDb, it),
                        existing = it,
                    )
                } ?: withDb
            }
        }
    }

    fun markMessageFileAsSticker(
        roomId: Long,
        message: Message,
        file: MessageFile,
        decodedWidth: Int? = null,
        decodedHeight: Int? = null,
    ) {
        if (message.id.isBlank() || message.id.startsWith("pending-")) return
        val effectiveRoomId = message.roomId.takeIf { it != 0L } ?: roomId
        val targetNtId = BridgeJsonMapper.extractNtFileId(file.url)
        fun upgradeFiles(files: List<MessageFile>): Pair<List<MessageFile>, Boolean> {
            var changed = false
            val updated = files.map { f ->
                val isMatch = f.isImage && (
                    (!file.fid.isNullOrBlank() && f.fid == file.fid) ||
                        (targetNtId != null && BridgeJsonMapper.extractNtFileId(f.url) == targetNtId) ||
                        (f.url == file.url && f.order == file.order)
                    )
                if (!isMatch) {
                    f
                } else {
                    val nextWidth = f.width?.takeIf { it > 0 } ?: decodedWidth?.takeIf { it > 0 }
                    val nextHeight = f.height?.takeIf { it > 0 } ?: decodedHeight?.takeIf { it > 0 }
                    val nextPicSubType = f.picSubType?.takeIf { MessageVisualClassifier.isStickerPicSubType(it) }
                        ?: MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER
                    if (f.isFace && f.picSubType == nextPicSubType && f.width == nextWidth && f.height == nextHeight) {
                        f
                    } else {
                        changed = true
                        f.copy(
                            isFace = true,
                            picSubType = nextPicSubType,
                            width = nextWidth,
                            height = nextHeight,
                        )
                    }
                }
            }
            return updated to changed
        }

        val updatedForDb = replaceSingleMessage(effectiveRoomId, message.id) { m ->
            val (nextFiles, changed) = upgradeFiles(m.files)
            if (changed) m.copy(files = nextFiles) else m
        }
        val toPersist = updatedForDb ?: run {
            val (nextFiles, changed) = upgradeFiles(message.files)
            if (changed) message.copy(files = nextFiles) else null
        }
        if (toPersist != null) {
            persistRoomMessages(effectiveRoomId, listOf(toPersist))
        }
    }

    suspend fun fetchRoomMessagesBySender(roomId: Long, senderId: Long, offset: Int = 0): Result<List<Message>> {
        if (!bridgeClient.isConnected) {
            val store = cacheStore
            if (store != null) {
                val local = withContext(Dispatchers.IO) {
                    store.loadMessagesBySenderLocal(roomId, senderId, offset, 20)
                }
                return Result.success(local)
            }
        }
        return bridgeClient.fetchMessagesBySender(roomId, senderId, offset)
    }

    suspend fun loadLocalMessageCalendarSnapshot(roomId: Long): List<ChatCalendarDaySummary> {
        val inMemorySnapshot = messagesByRoom[roomId].orEmpty()
        val store = cacheStore
        return withContext(Dispatchers.IO) {
            val dbDays = store?.loadMessageCalendarDaysLocal(roomId).orEmpty()
            val memDays = ChatCalendarPolicy.summarizeMessages(inMemorySnapshot)
            ChatCalendarPolicy.mergeDaySummaries(primary = dbDays, secondary = memDays, preferPrimaryCounts = false)
        }
    }

    suspend fun fetchRoomMessageCalendar(roomId: Long): ChatCalendarLoadResult {
        val localBaseline = loadLocalMessageCalendarSnapshot(roomId)
        val inMemoryDays = withContext(Dispatchers.Default) {
            ChatCalendarPolicy.summarizeMessages(messagesByRoom[roomId].orEmpty())
        }
        if (!bridgeClient.isConnected) {
            return ChatCalendarLoadResult(
                days = localBaseline,
                isAuthoritative = true,
            )
        }
        if (bridgeClient.supportsMessageCalendarCapability) {
            val res = bridgeClient.fetchMessageCalendar(roomId, ChatDateFormatter.currentTzOffsetMinutes())
            return res.fold(
                onSuccess = { remoteDays ->
                    val merged = ChatCalendarPolicy.mergeDaySummaries(
                        primary = remoteDays,
                        secondary = inMemoryDays,
                        preferPrimaryCounts = true,
                    )
                    ChatCalendarLoadResult(
                        days = merged,
                        isAuthoritative = true,
                    )
                },
                onFailure = { err ->
                    ChatCalendarLoadResult(
                        days = localBaseline,
                        isAuthoritative = false,
                        error = err.message ?: "加载云端日期索引失败",
                    )
                },
            )
        }
        // Fallback for older Bridges without `messageCalendar`: enrich local cache with recent room media pages.
        val mediaMessages = ArrayList<Message>(60)
        for (offset in listOf(0, 30)) {
            val page = bridgeClient.fetchImageMessages(roomId, offset).getOrNull().orEmpty()
            if (page.isEmpty()) break
            mediaMessages.addAll(page)
            if (page.size < 20) break
        }
        val mediaDays = withContext(Dispatchers.Default) {
            ChatCalendarPolicy.summarizeMessages(mediaMessages)
        }
        val combined = ChatCalendarPolicy.mergeDaySummaries(
            primary = localBaseline,
            secondary = mediaDays,
            preferPrimaryCounts = false,
        )
        return ChatCalendarLoadResult(
            days = combined,
            isAuthoritative = false,
        )
    }

    suspend fun resolveFirstMessageIdForDate(
        roomId: Long,
        targetEpochDay: Long,
        knownFirstMessageId: String? = null,
    ): String? {
        if (!knownFirstMessageId.isNullOrBlank()) return knownFirstMessageId
        val inMemoryMatch = ChatCalendarPolicy.resolveInMemoryDateJumpMessageId(
            messages = messagesByRoom[roomId].orEmpty(),
            targetEpochDay = targetEpochDay,
        )
        if (inMemoryMatch != null) return inMemoryMatch
        val (startMs, endMs) = ChatDateFormatter.dayBoundsMs(targetEpochDay)
        if (bridgeClient.isConnected) {
            val started = bridgeClient.fetchMessagesStartingAt(roomId, startMs).getOrNull().orEmpty()
            val directMatch = started
                .filter { !it.deleted && it.id.isNotBlank() && it.time in startMs..endMs }
                .minWithOrNull(compareBy<Message> { it.time }.thenBy { it.id })
            if (directMatch != null) return directMatch.id

            val searched = bridgeClient.searchMessagesRemote(
                roomId = roomId,
                keyword = "",
                startTime = startMs,
                endTime = endMs,
            ).getOrNull().orEmpty()
            val searchMatch = searched
                .filter { !it.deleted && it.id.isNotBlank() && it.time in startMs..endMs }
                .minWithOrNull(compareBy<Message> { it.time }.thenBy { it.id })
            if (searchMatch != null) return searchMatch.id
        }
        return withContext(Dispatchers.IO) {
            cacheStore?.findFirstMessageIdInRangeLocal(roomId, startMs, endMs)
        }
    }

    fun updatePendingShare(payload: PendingSharePayload?) {
        pendingShare = payload
    }

    fun dispatchPendingShareToRoom(
        context: Context,
        targetRoomId: Long,
        targetRoomName: String? = null,
    ) {
        dispatchPendingShareToRooms(context, listOf(targetRoomId to targetRoomName.orEmpty()))
    }

    fun dispatchPendingShareToRooms(
        context: Context,
        targets: List<Pair<Long, String>>,
    ) {
        val payload = pendingShare ?: return
        val resolvedTargets = resolveForwardTargets(targets)
        if (resolvedTargets.isEmpty()) {
            emitToast("请选择发送目标")
            return
        }
        pendingShare = null
        selectedTab = AppTab.ROOMS
        openRoom(resolvedTargets.first().first)

        val text = payload.text?.trim().orEmpty()
        if (text.isNotEmpty() && payload.items.isEmpty()) {
            for ((targetRoomId, _) in resolvedTargets) {
                sendMessage(targetRoomId, text)
            }
            return
        }
        if (payload.items.isEmpty()) return

        if (!bridgeClient.isConnected) {
            if (text.isNotEmpty()) {
                for ((targetRoomId, _) in resolvedTargets) {
                    sendMessage(targetRoomId, text)
                }
            }
            emitToast("Bifröst 未连接，无法发送分享的媒体或文件")
            return
        }

        val resolver = context.applicationContext.contentResolver
        val videoItems = payload.items.filter {
            !it.mimeType.startsWith("image/", ignoreCase = true) &&
                MediaCacheKey.isLikelyVideoAttachment(it.mimeType, it.displayName)
        }
        val otherItems = payload.items.filterNot {
            !it.mimeType.startsWith("image/", ignoreCase = true) &&
                MediaCacheKey.isLikelyVideoAttachment(it.mimeType, it.displayName)
        }
        if (videoItems.isNotEmpty()) {
            val videoUris = videoItems.map { it.uri }
            val videoCaption = if (otherItems.isEmpty()) text else ""
            for ((targetRoomId, _) in resolvedTargets) {
                sendVideoUris(
                    roomId = targetRoomId,
                    uris = videoUris,
                    caption = videoCaption,
                    sendOriginal = false,
                )
            }
        }
        if (otherItems.isEmpty()) {
            return
        }
        ioScope.launch {
            var captionSent = false
            for (item in otherItems) {
                if (item.mimeType.startsWith("image/")) {
                    val readRes = runCatching {
                        resolver.openInputStream(item.uri)?.use { stream ->
                            readBoundedBytesOrThrow(
                                stream,
                                OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES.toLong(),
                                "${item.displayName} 超过 28 MB 图片限制，已跳过",
                            )
                        }
                    }
                    val tooLargeErr = readRes.exceptionOrNull() as? BoundedReadLimitException
                    if (tooLargeErr != null) {
                        onMain { emitToast(tooLargeErr.message ?: "${item.displayName} 过大，已跳过") }
                        continue
                    }
                    val bytes = readRes.getOrNull()
                    if (bytes == null) {
                        onMain { emitToast("读取 ${item.displayName} 失败") }
                        continue
                    }
                    val prepared = OutgoingImageOptimizer.prepare(
                        rawBytes = bytes,
                        mimeType = item.mimeType,
                        sendOriginal = true,
                    )
                    val caption = if (!captionSent && text.isNotEmpty()) {
                        captionSent = true
                        text
                    } else {
                        ""
                    }
                    for ((targetRoomId, _) in resolvedTargets) {
                        if (AiAssistantIds.isAiAssistantRoom(targetRoomId)) {
                            val encoded = encodeBytesAsVisionJpegWithSizeAndroid(
                                rawBytes = prepared.bytes,
                                maxDimensionPx = 1536,
                                quality = 84,
                            )
                            if (encoded != null) {
                                val att = AiChatImageAttachment(
                                    label = item.displayName.take(40).ifBlank { "图片" },
                                    mimeType = "image/jpeg",
                                    base64Data = Base64.getEncoder().encodeToString(encoded.first),
                                    width = encoded.second,
                                    height = encoded.third,
                                )
                                onMain { sendAiAssistantMessage(rawText = caption, images = listOf(att)) }
                            } else {
                                onMain { emitToast("无法处理分享图片：${item.displayName}") }
                            }
                            continue
                        }
                        bridgeClient.sendImageMessage(
                            roomId = targetRoomId,
                            imageBytes = prepared.bytes,
                            mimeType = prepared.mimeType,
                            caption = caption,
                            replyTo = null,
                            atMentions = emptyList(),
                            imageSummary = prefsState.effectiveCustomMessageSummary,
                            original = prepared.bytes.size <= OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES,
                        )
                            .onFailure { err -> onMain { emitToast(err.message ?: "分享图片发送失败") } }
                    }
                } else {
                    onMain {
                        for ((targetRoomId, _) in resolvedTargets) {
                            sendFileUri(
                                roomId = targetRoomId,
                                uri = item.uri,
                                fileName = item.displayName,
                                mimeType = item.mimeType.ifBlank { "application/octet-stream" },
                            )
                        }
                    }
                }
            }
            if (!captionSent && text.isNotEmpty()) {
                onMain {
                    for ((targetRoomId, _) in resolvedTargets) {
                        sendMessage(targetRoomId, text)
                    }
                }
            }
        }
    }

    private fun ensureTargetRoomExists(targetRoomId: Long, fallbackName: String?): String {
        val existing = roomById(targetRoomId)
        if (existing != null) return existing.roomName
        val contact = resolveContactLookup().contactsById[targetRoomId]
        val name = fallbackName?.takeIf { it.isNotBlank() }
            ?: contact?.name?.takeIf { it.isNotBlank() }
            ?: targetRoomId.toString()
        val created = Room(
            roomId = targetRoomId,
            roomName = name,
            utime = System.currentTimeMillis(),
            memberCount = contact?.memberCount ?: 0,
            online = contact?.online,
            lastMessage = LastMessage(content = "开始新的会话", timestamp = "刚刚"),
        )
        rooms = listOf(created) + rooms
        persistRooms(rooms)
        if (bridgeClient.isConnected) {
            bridgeClient.addRoom(created)
        }
        return name
    }

    fun sendImageUris(
        roomId: Long,
        uris: List<Uri>,
        caption: String = "",
        mentions: List<AtMention> = emptyList(),
        cleanupFiles: List<File?> = emptyList(),
        sendOriginal: Boolean = false,
    ) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            val resolver = appContext?.contentResolver
            if (uris.isEmpty() || resolver == null) {
                cleanupFiles.forEach { it?.delete() }
                return
            }
            val effectiveCaption = caption.trim().ifBlank {
                val draft = draftFor(roomId).trim()
                if (draft.isNotEmpty()) clearDraftAfterSend(roomId, clearText = true, clearReply = true)
                draft
            }
            ioScope.launch {
                val attachments = ArrayList<AiChatImageAttachment>()
                val tmpDir = appContext?.cacheDir
                try {
                    for ((idx, uri) in uris.take(6).withIndex()) {
                        val tmpFile = File.createTempFile("ai_img_", ".tmp", tmpDir)
                        try {
                            resolver.openInputStream(uri)?.use { input ->
                                tmpFile.outputStream().use { output -> input.copyTo(output) }
                            }
                            val encoded = encodeFileAsVisionJpegWithSizeAndroid(
                                sourceFile = tmpFile,
                                maxDimensionPx = 1536,
                                quality = 84,
                            ) ?: continue
                            attachments.add(
                                AiChatImageAttachment(
                                    label = "图片 ${idx + 1}",
                                    mimeType = "image/jpeg",
                                    base64Data = Base64.getEncoder().encodeToString(encoded.first),
                                    width = encoded.second,
                                    height = encoded.third,
                                ),
                            )
                        } finally {
                            tmpFile.delete()
                        }
                    }
                } finally {
                    cleanupFiles.forEach { it?.delete() }
                }
                onMain {
                    if (attachments.isEmpty()) {
                        emitToast("无法读取所选图片")
                    } else {
                        sendAiAssistantMessage(
                            rawText = effectiveCaption,
                            images = attachments,
                        )
                    }
                }
            }
            return
        }
        if (uris.isEmpty()) {
            cleanupFiles.forEach { it?.delete() }
            return
        }
        if (!isBridgeReadyForOutgoing()) {
            cleanupFiles.forEach { it?.delete() }
            emitToast("Bifröst 未连接，无法发送图片")
            return
        }
        val resolver = appContext?.contentResolver
        if (resolver == null) {
            cleanupFiles.forEach { it?.delete() }
            emitToast("无法访问系统图库")
            return
        }

        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val trimmedCaption = caption.trim()
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = trimmedCaption.isNotEmpty(), clearReply = true)

        ioScope.launch {
            val probedList = uris.mapIndexed { idx, uri ->
                val initialMime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().ifBlank { "image/jpeg" }
                val bounds = OutgoingImageOptimizer.probeBounds(resolver, uri)
                if (bounds != null) {
                    MediaVisualMetaCache.put(
                        cacheKey = null,
                        url = uri.toString(),
                        meta = DecodedMediaMeta(
                            width = bounds.first,
                            height = bounds.second,
                            isAnimated = initialMime.equals("image/gif", ignoreCase = true),
                            isSticker = false,
                        ),
                    )
                }
                Triple(uri, initialMime, bounds)
            }

            val tasks = mutableListOf<PendingImageUriTask>()
            onMain {
                reattachToLiveTailForOutgoing(roomId)
                val existingSnapshot = messagesByRoom[roomId].orEmpty()
                val now = nextOptimisticBaseTime(roomId)
                val timestamp = formatHourMinute(now)
                val optimisticMessages = mutableListOf<Message>()
                probedList.forEachIndexed { idx, (uri, initialMime, bounds) ->
                    val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
                    val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
                    val itemCaption = if (idx == 0) trimmedCaption else ""
                    val itemMentions = if (itemCaption.isNotEmpty()) activeMentions else emptyList()
                    val itemReply = if (idx == 0) replyMsg else null
                    val optimisticBody = if (itemCaption.isNotEmpty()) {
                        MessageFormatter.formatOutgoingWithMentions(itemCaption, itemMentions)
                    } else {
                        ""
                    }
                    val replyPreview = itemReply?.let { ReplyPreview.fromMessage(it) }
                    val pendingMsg = Message(
                        id = pendingId,
                        roomId = roomId,
                        senderId = selfAccount?.uin ?: 0L,
                        username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
                        content = optimisticBody,
                        timestamp = timestamp,
                        time = now + idx,
                        isSelf = true,
                        files = listOf(
                            MessageFile(
                                type = initialMime,
                                url = uri.toString(),
                                width = bounds?.first,
                                height = bounds?.second,
                                picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_NORMAL,
                                summary = prefsState.effectiveCustomMessageSummary,
                            ),
                        ),
                        replyTo = replyPreview,
                        sendStatus = SendStatus.SENDING,
                    )
                    pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Image(
                        mimeType = initialMime,
                        caption = itemCaption,
                        mentions = itemMentions,
                        sendOriginal = sendOriginal,
                    )
                    optimisticMessages.add(pendingMsg)
                    tasks.add(
                        PendingImageUriTask(
                            pendingId = pendingId,
                            attemptToken = attemptToken,
                            uri = uri,
                            initialMime = initialMime,
                            caption = itemCaption,
                            mentions = itemMentions,
                            replyMsg = itemReply,
                            cleanupFile = cleanupFiles.getOrNull(idx),
                            sendOriginal = sendOriginal,
                        ),
                    )
                }
                appendOptimisticMessages(roomId, optimisticMessages)

                ioScope.launch {
                    for (task in tasks) {
                        if (!pendingOutgoingMeta.containsKey(task.pendingId) ||
                            !outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                        ) {
                            task.cleanupFile?.delete()
                            continue
                        }
                        val itemJob = ioScope.launch(start = CoroutineStart.LAZY) {
                            val declaredSize = if (task.sendOriginal) {
                                runCatching {
                                    resolver.openAssetFileDescriptor(task.uri, "r")?.use { it.length }
                                }.getOrNull()?.takeIf { it > 0L }
                            } else {
                                null
                            }
                            val overOriginalLimit = task.sendOriginal &&
                                declaredSize != null &&
                                declaredSize > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
                            if (overOriginalLimit) {
                                onMain { emitToast("原图超过 28 MB，已自动压缩发送") }
                            }
                            var effectiveSendOriginal = task.sendOriginal && !overOriginalLimit
                            val prepared = try {
                                val ctx = appContext
                                if (ctx != null) {
                                    OutgoingImageOptimizer.prepareFromUri(
                                        context = ctx,
                                        uri = task.uri,
                                        mimeType = task.initialMime,
                                        sendOriginal = effectiveSendOriginal,
                                    )
                                } else {
                                    runCatching { resolver.openInputStream(task.uri)?.use { it.readBytes() } }
                                        .getOrNull()
                                        ?.takeIf { it.isNotEmpty() }
                                        ?.let { raw ->
                                            val over = task.sendOriginal && raw.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES
                                            if (over && !overOriginalLimit) {
                                                onMain { emitToast("原图超过 28 MB，已自动压缩发送") }
                                            }
                                            effectiveSendOriginal = task.sendOriginal && !over
                                            OutgoingImageOptimizer.prepare(
                                                rawBytes = raw,
                                                mimeType = task.initialMime,
                                                sendOriginal = effectiveSendOriginal,
                                            )
                                        }
                                }
                            } finally {
                                task.cleanupFile?.delete()
                            }
                            if (!currentCoroutineContext().isActive ||
                                !pendingOutgoingMeta.containsKey(task.pendingId) ||
                                !outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                            ) {
                                return@launch
                            }
                            if (prepared == null || prepared.bytes.isEmpty()) {
                                onMain {
                                    if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                                        outgoingSendTracker.markLocalFailure(task.pendingId, task.attemptToken)
                                    ) {
                                        markPendingFailed(roomId, task.pendingId)
                                        emitToast("无法读取图片内容")
                                    }
                                }
                                return@launch
                            }
                            if (effectiveSendOriginal && prepared.bytes.size > OutgoingMediaPolicy.ORIGINAL_IMAGE_MAX_BYTES) {
                                effectiveSendOriginal = false
                            }
                            if (!currentCoroutineContext().isActive ||
                                !pendingOutgoingMeta.containsKey(task.pendingId) ||
                                !outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                            ) {
                                return@launch
                            }
                            val pendingCacheKey = "pending_img:${task.pendingId}"
                            val cachedFile = mediaCache?.putBytes(
                                cacheKey = pendingCacheKey,
                                roomId = roomId,
                                messageId = task.pendingId,
                                category = MediaCacheCategory.PHOTOS,
                                bytes = prepared.bytes,
                                suggestedName = null,
                                mimeType = prepared.mimeType,
                            )
                            val cachedUrl = cachedFile?.let { "file://${it.absolutePath}" }
                            val isAnimatedPrepared = ImageContainerInspector.isAnimatedImageBytes(prepared.bytes) ||
                                ImageContainerInspector.isAnimatedMime(prepared.mimeType)
                            if (prepared.width != null && prepared.height != null) {
                                val meta = DecodedMediaMeta(
                                    width = prepared.width,
                                    height = prepared.height,
                                    isAnimated = isAnimatedPrepared,
                                    isSticker = false,
                                )
                                MediaVisualMetaCache.put(pendingCacheKey, cachedUrl, meta)
                                MediaVisualMetaCache.put(null, task.uri.toString(), meta)
                            }
                            val nextPayload = PendingOutgoingPayload.Image(
                                mimeType = prepared.mimeType,
                                caption = task.caption,
                                mentions = task.mentions,
                                pendingCacheKey = pendingCacheKey.takeIf { cachedFile != null },
                                localFilePath = cachedFile?.absolutePath,
                                bytes = if (cachedFile == null) prepared.bytes else null,
                                sendOriginal = effectiveSendOriginal,
                            )
                            val stillPending = outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken) &&
                                pendingOutgoingMeta.computeIfPresent(task.pendingId) { _, _ -> nextPayload } != null
                            if (!stillPending) {
                                return@launch
                            }
                            onMain {
                                if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                                    outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                                ) {
                                    val roomMsgs = messagesByRoom[roomId]
                                    if (roomMsgs != null) {
                                        messagesByRoom = messagesByRoom + (
                                            roomId to roomMsgs.map { m ->
                                                if (m.id == task.pendingId) {
                                                    m.copy(
                                                        files = listOf(
                                                            MessageFile(
                                                                type = prepared.mimeType,
                                                                url = cachedUrl ?: task.uri.toString(),
                                                                width = prepared.width ?: m.files.firstOrNull()?.width,
                                                                height = prepared.height ?: m.files.firstOrNull()?.height,
                                                                summary = prefsState.effectiveCustomMessageSummary,
                                                            ),
                                                        ),
                                                    )
                                                } else {
                                                    m
                                                }
                                            }
                                            )
                                    }
                                }
                            }
                            if (!currentCoroutineContext().isActive ||
                                !pendingOutgoingMeta.containsKey(task.pendingId) ||
                                !outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                            ) {
                                return@launch
                            }
                            val result = sendImageViaBridge(
                                roomId = roomId,
                                imageBytes = prepared.bytes,
                                mimeType = prepared.mimeType,
                                caption = task.caption,
                                replyTo = task.replyMsg,
                                atMentions = task.mentions,
                                imageSummary = prefsState.effectiveCustomMessageSummary,
                                original = effectiveSendOriginal,
                                clientMsgId = task.pendingId,
                                onAck = { ack -> handleBridgeSendAck(roomId, task.pendingId, task.attemptToken, ack) },
                                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, task.pendingId) },
                                onHttpPostStarted = { outgoingSendTracker.markDispatched(task.pendingId, task.attemptToken) },
                            )
                            onMain {
                                if (!pendingOutgoingMeta.containsKey(task.pendingId) ||
                                    !outgoingSendTracker.isCurrentAttempt(task.pendingId, task.attemptToken)
                                ) {
                                    return@onMain
                                }
                                result.onSuccess {
                                    schedulePendingTimeout(
                                        roomId,
                                        task.pendingId,
                                        OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                                            byteSize = prepared.bytes.size.toLong(),
                                            isVideo = false,
                                            isOriginal = effectiveSendOriginal,
                                        ),
                                        attemptToken = task.attemptToken,
                                    )
                                }.onFailure { err ->
                                    removePendingUploadHashesFor(task.pendingId)
                                    if (outgoingSendTracker.hasDispatchedCurrentAttempt(task.pendingId)) {
                                        outgoingSendTracker.markAmbiguousFailure(task.pendingId, task.attemptToken)
                                    } else {
                                        outgoingSendTracker.markLocalFailure(task.pendingId, task.attemptToken)
                                    }
                                    markPendingFailed(roomId, task.pendingId)
                                    emitToast(err.message ?: "图片发送失败")
                                }
                            }
                        }
                        if (registerAndStartPendingJob(task.pendingId, itemJob)) {
                            itemJob.join()
                        } else {
                            task.cleanupFile?.delete()
                        }
                    }
                }
            }
        }
    }

    fun sendImage(
        roomId: Long,
        imageBytes: ByteArray,
        mimeType: String,
        caption: String = "",
        mentions: List<AtMention> = emptyList(),
        asSticker: Boolean = false,
    ) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            val effectiveCaption = caption.trim().ifBlank {
                val draft = draftFor(roomId).trim()
                if (draft.isNotEmpty()) clearDraftAfterSend(roomId, clearText = true, clearReply = true)
                draft
            }
            ioScope.launch {
                val encoded = encodeBytesAsVisionJpegWithSizeAndroid(
                    rawBytes = imageBytes,
                    maxDimensionPx = 1536,
                    quality = 84,
                )
                onMain {
                    if (encoded == null) {
                        emitToast("无法读取图片数据")
                    } else {
                        sendAiAssistantMessage(
                            rawText = effectiveCaption,
                            images = listOf(
                                AiChatImageAttachment(
                                    label = "图片",
                                    mimeType = "image/jpeg",
                                    base64Data = Base64.getEncoder().encodeToString(encoded.first),
                                    width = encoded.second,
                                    height = encoded.third,
                                ),
                            ),
                        )
                    }
                }
            }
            return
        }
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法发送图片")
            return
        }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val trimmedCaption = caption.trim()
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val optimisticBody = if (trimmedCaption.isNotEmpty()) {
            MessageFormatter.formatOutgoingWithMentions(trimmedCaption, activeMentions)
        } else {
            ""
        }
        val replyPreview = replyMsg?.let { ReplyPreview.fromMessage(it) }
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = optimisticBody,
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = mimeType.ifBlank { if (asSticker) "image/png" else "image/jpeg" },
                    isFace = asSticker,
                    picSubType = if (asSticker) {
                        MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER
                    } else {
                        MessageVisualClassifier.QQ_PIC_SUB_TYPE_NORMAL
                    },
                    summary = prefsState.effectiveCustomMessageSummary,
                ),
            ),
            replyTo = replyPreview,
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Image(
            mimeType = mimeType,
            caption = trimmedCaption,
            mentions = activeMentions,
            bytes = imageBytes,
            asSticker = asSticker,
        )
        appendOptimisticMessages(roomId, listOf(pendingMsg))
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = trimmedCaption.isNotEmpty(), clearReply = true)

        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val outBytes: ByteArray
            val outMime: String
            val outW: Int?
            val outH: Int?
            if (asSticker) {
                val probedBounds = OutgoingImageOptimizer.probeBoundsFromBytes(imageBytes)
                outBytes = imageBytes
                outMime = ImageContainerInspector.sniffMimeType(imageBytes) ?: mimeType.ifBlank { "image/png" }
                outW = probedBounds?.first
                outH = probedBounds?.second
            } else {
                val prepared = OutgoingImageOptimizer.prepare(imageBytes, mimeType)
                outBytes = prepared.bytes
                outMime = prepared.mimeType
                outW = prepared.width
                outH = prepared.height
            }
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val pendingCacheKey = "pending_img:$pendingId"
            val cachedFile = mediaCache?.putBytes(
                cacheKey = pendingCacheKey,
                roomId = roomId,
                messageId = pendingId,
                category = if (asSticker) MediaCacheCategory.STICKERS else MediaCacheCategory.PHOTOS,
                bytes = outBytes,
                suggestedName = null,
                mimeType = outMime,
            )
            val nextPayload = PendingOutgoingPayload.Image(
                mimeType = outMime,
                caption = trimmedCaption,
                mentions = activeMentions,
                pendingCacheKey = pendingCacheKey.takeIf { cachedFile != null },
                localFilePath = cachedFile?.absolutePath,
                bytes = if (cachedFile == null) outBytes else null,
                asSticker = asSticker,
            )
            if (!outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken) ||
                pendingOutgoingMeta.computeIfPresent(pendingId) { _, _ -> nextPayload } == null
            ) {
                return@launch
            }
            onMain {
                if (pendingOutgoingMeta.containsKey(pendingId) &&
                    outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    replaceSingleMessage(roomId, pendingId) { m ->
                        m.copy(
                            files = listOf(
                                MessageFile(
                                    type = outMime,
                                    url = cachedFile?.let { "file://${it.absolutePath}" }.orEmpty(),
                                    width = outW,
                                    height = outH,
                                    isFace = asSticker,
                                    picSubType = if (asSticker) {
                                        MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER
                                    } else {
                                        MessageVisualClassifier.QQ_PIC_SUB_TYPE_NORMAL
                                    },
                                    summary = prefsState.effectiveCustomMessageSummary,
                                ),
                            ),
                        )
                    }
                }
            }
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val result = sendImageViaBridge(
                roomId = roomId,
                imageBytes = outBytes,
                mimeType = outMime,
                caption = trimmedCaption,
                replyTo = replyMsg,
                atMentions = activeMentions,
                sticker = asSticker,
                imageSummary = prefsState.effectiveCustomMessageSummary,
                clientMsgId = pendingId,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                onHttpPostStarted = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
            )
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    return@onMain
                }
                result.onSuccess {
                    schedulePendingTimeout(
                        roomId,
                        pendingId,
                        OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                            byteSize = outBytes.size.toLong(),
                            isVideo = false,
                            isOriginal = false,
                        ),
                        attemptToken = attemptToken,
                    )
                }.onFailure { err ->
                    removePendingUploadHashesFor(pendingId)
                    if (outgoingSendTracker.hasDispatchedCurrentAttempt(pendingId)) {
                        outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)
                    } else {
                        outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    }
                    markPendingFailed(roomId, pendingId)
                    emitToast(err.message ?: if (asSticker) "表情发送失败" else "图片发送失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, job)
    }

    fun sendVoice(
        roomId: Long,
        audioBytes: ByteArray,
        mimeType: String = "audio/wav",
        durationMs: Long = 0L,
        waveform: List<Int> = emptyList(),
    ) {
        sendVoiceReturningPendingId(roomId, audioBytes, mimeType, durationMs, waveform)
    }

    fun sendVoiceReturningPendingId(
        roomId: Long,
        audioBytes: ByteArray,
        mimeType: String = "audio/wav",
        durationMs: Long = 0L,
        waveform: List<Int> = emptyList(),
    ): String? {
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法发送语音")
            return null
        }
        if (audioBytes.isEmpty()) return null
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val durationSec = if (durationMs > 0L) ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(1) else null
        val pendingCacheKey = "pending_voice:$pendingId"
        val replyPreview = replyMsg?.let { ReplyPreview.fromMessage(it) }
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = "",
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = mimeType.ifBlank { "audio/wav" },
                    durationSec = durationSec,
                    waveform = waveform,
                ),
            ),
            replyTo = replyPreview,
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Voice(
            mimeType = mimeType,
            durationMs = durationMs,
            waveform = waveform,
            pendingCacheKey = pendingCacheKey,
            bytes = audioBytes,
        )
        appendOptimisticMessages(roomId, listOf(pendingMsg))
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = false, clearReply = true)

        val voiceJob = ioScope.launch(start = CoroutineStart.LAZY) {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val cachedFile = mediaCache?.putBytes(
                cacheKey = pendingCacheKey,
                roomId = roomId,
                messageId = pendingId,
                category = MediaCacheCategory.VOICE,
                bytes = audioBytes,
                suggestedName = "voice_$pendingId.wav",
                mimeType = mimeType,
            )
            val localUrl = cachedFile?.let { "file://${it.absolutePath}" }.orEmpty()
            if (durationMs > 0L || waveform.isNotEmpty()) {
                VoiceMetadataCache.put(
                    cacheKey = pendingCacheKey,
                    url = localUrl,
                    result = VoiceAnalysisResult(durationMs, waveform),
                )
            }
            val nextPayload = PendingOutgoingPayload.Voice(
                mimeType = mimeType,
                durationMs = durationMs,
                waveform = waveform,
                pendingCacheKey = pendingCacheKey.takeIf { cachedFile != null },
                localFilePath = cachedFile?.absolutePath,
                bytes = if (cachedFile == null) audioBytes else null,
            )
            if (!outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken) ||
                pendingOutgoingMeta.computeIfPresent(pendingId) { _, _ -> nextPayload } == null
            ) {
                return@launch
            }
            onMain {
                if (pendingOutgoingMeta.containsKey(pendingId) &&
                    outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken) &&
                    localUrl.isNotEmpty()
                ) {
                    replaceSingleMessage(roomId, pendingId) { m ->
                        m.copy(
                            files = m.files.map { f ->
                                f.copy(url = localUrl)
                            },
                        )
                    }
                }
            }
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val result = bridgeClient.sendAudioMessage(
                roomId = roomId,
                audioBytes = audioBytes,
                mimeType = mimeType,
                replyTo = replyMsg,
                clientMsgId = pendingId,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                onHttpPostStarted = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
            )
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    return@onMain
                }
                result.onSuccess {
                    schedulePendingTimeout(roomId, pendingId, 35_000L, attemptToken = attemptToken)
                }.onFailure { err ->
                    removePendingUploadHashesFor(pendingId)
                    if (outgoingSendTracker.hasDispatchedCurrentAttempt(pendingId)) {
                        outgoingSendTracker.markAmbiguousFailure(pendingId, attemptToken)
                    } else {
                        outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    }
                    markPendingFailed(roomId, pendingId)
                    emitToast(err.message ?: "语音发送失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, voiceJob)
        return pendingId
    }

    fun sendFile(
        roomId: Long,
        fileName: String,
        fileBytes: ByteArray,
        mimeType: String = "application/octet-stream",
    ) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            sendAiAssistantFileBytes(fileName = fileName, fileBytes = fileBytes, mimeType = mimeType)
            return
        }
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法上传文件")
            return
        }
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val fileSize = fileBytes.size.toLong().takeIf { it > 0L }
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = "",
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = mimeType,
                    url = "",
                    size = fileSize,
                    name = fileName,
                ),
            ),
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.File(
            fileName = fileName,
            mimeType = mimeType,
            fileSize = fileSize,
            bytes = fileBytes,
        )
        pendingFileProgress = pendingFileProgress + (pendingId to 0f)
        appendOptimisticMessages(roomId, listOf(pendingMsg))

        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            if (MediaCacheKey.isLikelyVideoAttachment(mimeType, fileName)) {
                val pendingCacheKey = "pending_file:$pendingId"
                val cached = runCatching {
                    mediaCache?.putBytes(
                        cacheKey = pendingCacheKey,
                        roomId = roomId,
                        messageId = pendingId,
                        category = MediaCacheCategory.VIDEOS,
                        bytes = fileBytes,
                        suggestedName = fileName,
                        mimeType = OutgoingMediaPolicy.normalizeVideoMimeType(mimeType, fileName),
                    )
                }.getOrNull()
                if (cached != null && outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)) {
                    pendingOutgoingMeta.computeIfPresent(pendingId) { _, existing ->
                        (existing as? PendingOutgoingPayload.File)?.copy(pendingCacheKey = pendingCacheKey) ?: existing
                    }
                }
            }
            val result = bridgeClient.sendChunkedFileMessage(
                roomId = roomId,
                fileName = fileName,
                fileBytes = fileBytes,
                mimeType = mimeType,
                onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                onCacheHit = {
                    onMain {
                        if (pendingOutgoingMeta.containsKey(pendingId) &&
                            outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                        ) {
                            updatePendingFileProgressThrottled(pendingId, null)
                        }
                    }
                },
                clientMsgId = pendingId,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onSendMessageDispatched = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
            ) { ratio ->
                onMain {
                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        updatePendingFileProgressThrottled(pendingId, ratio)
                    }
                }
            }
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    if (!pendingOutgoingMeta.containsKey(pendingId)) {
                        pendingFileProgress = pendingFileProgress - pendingId
                    }
                    return@onMain
                }
                result.onSuccess {
                    pendingFileProgress = pendingFileProgress + (pendingId to null)
                    schedulePendingTimeout(roomId, pendingId, 60_000L, attemptToken = attemptToken)
                }.onFailure { err ->
                    removePendingUploadHashesFor(pendingId)
                    outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    pendingFileProgress = pendingFileProgress - pendingId
                    markPendingFailed(roomId, pendingId)
                    emitToast(err.message ?: "文件上传失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, job)
    }

    fun sendFileUri(
        roomId: Long,
        uri: Uri,
        fileName: String,
        mimeType: String = "application/octet-stream",
    ) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            sendAiAssistantFileUri(uri = uri, fileName = fileName, mimeType = mimeType)
            return
        }
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法上传文件")
            return
        }
        val appCtx = appContext ?: run {
            emitToast("无法访问系统文件")
            return
        }
        val resolver = appCtx.contentResolver
        val effectiveMime = mimeType.ifBlank {
            runCatching { resolver.getType(uri) }.getOrNull().orEmpty().ifBlank { "application/octet-stream" }
        }
        if (MediaCacheKey.isLikelyVideoAttachment(effectiveMime, fileName)) {
            sendVideoUris(roomId, listOf(uri), sendOriginal = false)
            return
        }
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = "",
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = effectiveMime,
                    url = "",
                    size = null,
                    name = fileName,
                ),
            ),
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.File(
            fileName = fileName,
            mimeType = effectiveMime,
            fileSize = null,
            uri = uri,
        )
        pendingFileProgress = pendingFileProgress + (pendingId to 0f)
        appendOptimisticMessages(roomId, listOf(pendingMsg))

        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val queriedSize = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx).takeIf { it > 0L } else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (queriedSize != null) {
                onMain {
                    if (pendingOutgoingMeta.containsKey(pendingId) &&
                        outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.File(
                            fileName = fileName,
                            mimeType = effectiveMime,
                            fileSize = queriedSize,
                            uri = uri,
                        )
                        replaceSingleMessage(roomId, pendingId) { m ->
                            m.copy(files = m.files.map { f -> f.copy(size = queriedSize) })
                        }
                    }
                }
            }
            val cacheDir = File(appCtx.cacheDir, "outgoing_file").apply { mkdirs() }
            val tempFile = File(cacheDir, "file_${System.nanoTime()}.bin")
            val result = try {
                val copyRes = runCatching {
                    resolver.openInputStream(uri)?.use { stream ->
                        copyBoundedStreamToFile(
                            stream,
                            tempFile,
                            OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES,
                            "移动端暂限上传 100 MB 以内文件",
                        )
                    } ?: error("无法读取文件内容")
                }
                if (copyRes.isFailure) {
                    Result.failure(copyRes.exceptionOrNull() ?: IllegalStateException("读取文件失败"))
                } else {
                    val actualSize = tempFile.length().takeIf { it > 0L }
                    if (queriedSize == null && actualSize != null) {
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                            ) {
                                pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.File(
                                    fileName = fileName,
                                    mimeType = effectiveMime,
                                    fileSize = actualSize,
                                    uri = uri,
                                )
                                replaceSingleMessage(roomId, pendingId) { m ->
                                    m.copy(files = m.files.map { f -> f.copy(size = actualSize) })
                                }
                            }
                        }
                    }
                    if (!currentCoroutineContext().isActive ||
                        !pendingOutgoingMeta.containsKey(pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                    ) {
                        return@launch
                    }
                    bridgeClient.sendChunkedFileMessage(
                        roomId = roomId,
                        fileName = fileName,
                        file = tempFile,
                        mimeType = effectiveMime,
                        onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, pendingId) },
                        onCacheHit = {
                            onMain {
                                if (pendingOutgoingMeta.containsKey(pendingId) &&
                                    outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                                ) {
                                    updatePendingFileProgressThrottled(pendingId, null)
                                }
                            }
                        },
                        clientMsgId = pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                        onSendMessageDispatched = { outgoingSendTracker.markDispatched(pendingId, attemptToken) },
                    ) { ratio ->
                        onMain {
                            if (pendingOutgoingMeta.containsKey(pendingId) &&
                                outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                            ) {
                                updatePendingFileProgressThrottled(pendingId, ratio)
                            }
                        }
                    }
                }
            } finally {
                runCatching { tempFile.delete() }
            }
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    if (!pendingOutgoingMeta.containsKey(pendingId)) {
                        pendingFileProgress = pendingFileProgress - pendingId
                    }
                    return@onMain
                }
                result.onSuccess {
                    pendingFileProgress = pendingFileProgress + (pendingId to null)
                    schedulePendingTimeout(roomId, pendingId, 60_000L, attemptToken = attemptToken)
                }.onFailure { err ->
                    removePendingUploadHashesFor(pendingId)
                    outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    pendingFileProgress = pendingFileProgress - pendingId
                    markPendingFailed(roomId, pendingId)
                    emitToast(err.message ?: "文件上传失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, job)
    }

    fun sendVideoUris(
        roomId: Long,
        uris: List<Uri>,
        caption: String = "",
        mentions: List<AtMention> = emptyList(),
        sendOriginal: Boolean = false,
    ) {
        if (uris.isEmpty()) return
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法发送视频")
            return
        }
        val appCtx = appContext
        val resolver = appCtx?.contentResolver
        if (appCtx == null || resolver == null) {
            emitToast("无法读取系统视频文件")
            return
        }

        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        val trimmedCaption = caption.trim()
        val activeMentions = if (prefsState.disableAtAll) mentions.filterNot { it.isAll } else mentions
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = trimmedCaption.isNotEmpty(), clearReply = true)

        ioScope.launch {
            val maxAllowedBytes = if (sendOriginal) {
                OutgoingMediaPolicy.MAX_VIDEO_UPLOAD_BYTES
            } else {
                OutgoingMediaPolicy.MAX_COMPRESS_INPUT_VIDEO_BYTES
            }
            val tasks = mutableListOf<PendingVideoTask>()
            for (uri in uris) {
                var displayName = "video_${System.currentTimeMillis()}"
                var declaredSize = 0L
                runCatching {
                    resolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                declaredSize = cursor.getLong(sizeIdx)
                            }
                        }
                    }
                }

                val rawMime = runCatching { resolver.getType(uri) }.getOrNull()
                val mimeType = OutgoingMediaPolicy.normalizeVideoMimeType(rawMime, displayName)
                val effectiveName = OutgoingMediaPolicy.ensureVideoFileName(displayName, mimeType)

                if (declaredSize > maxAllowedBytes) {
                    val limitLabel = if (sendOriginal) "100 MB 原视频上限" else "500 MB 压缩上限"
                    onMain { emitToast("$effectiveName 超过 $limitLabel，已跳过") }
                    continue
                }

                val meta = OutgoingImageOptimizer.probeVideoMeta(appCtx, uri)
                meta.thumbnail?.recycle()
                val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
                if (meta.width > 0 && meta.height > 0) {
                    MediaVisualMetaCache.put(
                        cacheKey = "pending_video:$pendingId",
                        url = uri.toString(),
                        meta = DecodedMediaMeta(
                            width = meta.width,
                            height = meta.height,
                            isAnimated = false,
                            isSticker = false,
                            durationMs = meta.durationMs,
                        ),
                    )
                }
                tasks.add(
                    PendingVideoTask(
                        pendingId = pendingId,
                        uri = uri,
                        uriString = uri.toString(),
                        displayName = effectiveName,
                        mimeType = mimeType,
                        declaredSize = declaredSize,
                        width = meta.width,
                        height = meta.height,
                        durationMs = meta.durationMs,
                    ),
                )
            }

            if (tasks.isEmpty()) return@launch

            enqueueAndProcessVideoTasks(
                roomId = roomId,
                tasks = tasks,
                replyMsg = replyMsg,
                trimmedCaption = trimmedCaption,
                activeMentions = activeMentions,
                sendOriginal = sendOriginal,
                selfAccount = selfAccount,
            )
        }
    }

    internal fun enqueueAndProcessVideoTasks(
        roomId: Long,
        tasks: List<PendingVideoTask>,
        replyMsg: Message? = null,
        trimmedCaption: String = "",
        activeMentions: List<AtMention> = emptyList(),
        sendOriginal: Boolean = false,
        selfAccount: OnlineAccountInfo? = (sessionState as? BridgeSessionState.Connected)?.account,
        now: Long? = null,
        timestamp: String? = null,
    ) {
        if (tasks.isEmpty()) return
        onMain {
            reattachToLiveTailForOutgoing(roomId)
            val existingSnapshot = messagesByRoom[roomId].orEmpty()
            val effectiveNow = now ?: nextOptimisticBaseTime(roomId)
            val effectiveTimestamp = timestamp ?: formatHourMinute(effectiveNow)
            val scheduledTasks = ArrayList<Pair<PendingVideoTask, Long>>(tasks.size)
            val optimisticMessages = tasks.mapIndexed { idx, task ->
                val attemptToken = outgoingSendTracker.registerInitial(roomId, task.pendingId, existingSnapshot)
                scheduledTasks.add(task to attemptToken)
                val durationSec = if (task.durationMs > 0L) {
                    ((task.durationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
                } else {
                    null
                }
                pendingOutgoingMeta[task.pendingId] = PendingOutgoingPayload.Video(
                    uri = task.uri,
                    displayName = task.displayName,
                    mimeType = task.mimeType,
                    sendOriginal = sendOriginal,
                    durationMs = task.durationMs,
                    width = task.width,
                    height = task.height,
                )
                pendingVideoProgress = pendingVideoProgress + (
                    task.pendingId to ((if (sendOriginal) "准备中" else "待压缩") to 0f)
                    )
                Message(
                    id = task.pendingId,
                    roomId = roomId,
                    senderId = selfAccount?.uin ?: 0L,
                    username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
                    content = "",
                    timestamp = effectiveTimestamp,
                    time = effectiveNow + idx,
                    isSelf = true,
                    files = listOf(
                        MessageFile(
                            type = task.mimeType,
                            url = task.uriString,
                            size = task.declaredSize.takeIf { it > 0L },
                            name = task.displayName,
                            durationSec = durationSec,
                            width = task.width.takeIf { it > 0 },
                            height = task.height.takeIf { it > 0 },
                        ),
                    ),
                    replyTo = if (idx == 0) replyMsg?.let { ReplyPreview.fromMessage(it) } else null,
                    sendStatus = SendStatus.SENDING,
                )
            }
            appendOptimisticMessages(roomId, optimisticMessages)
            if (trimmedCaption.isNotEmpty()) {
                sendMessage(roomId, trimmedCaption, activeMentions)
            }

            ioScope.launch {
                for ((task, attemptToken) in scheduledTasks) {
                    if (!pendingOutgoingMeta.containsKey(task.pendingId) ||
                        !outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                    ) {
                        continue
                    }
                    val itemJob = ioScope.launch(start = CoroutineStart.LAZY) {
                        processSingleVideoTask(roomId, task, sendOriginal, attemptToken)
                    }
                    if (registerAndStartPendingJob(task.pendingId, itemJob)) {
                        itemJob.join()
                    }
                }
            }
        }
    }

    private suspend fun processSingleVideoTask(
        roomId: Long,
        task: PendingVideoTask,
        sendOriginal: Boolean,
        attemptToken: Long,
    ) {
        var cleanupTempFiles: List<File> = emptyList()
        try {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(task.pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
            ) {
                onMain {
                    if (!pendingOutgoingMeta.containsKey(task.pendingId)) {
                        pendingVideoProgress = pendingVideoProgress - task.pendingId
                    }
                }
                return
            }

            val onStageProgress: (String, Float) -> Unit = { stage, ratio ->
                onMain {
                    if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                        outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                    ) {
                        updatePendingVideoProgressThrottled(task.pendingId, stage, ratio)
                    }
                }
            }

            val preparer = videoTaskPreparer
            val preparedRes = if (preparer != null) {
                preparer(task, sendOriginal, onStageProgress)
            } else {
                val ctx = appContext
                val uri = task.uri
                if (ctx == null || uri == null) {
                    Result.failure(IllegalStateException("无法读取系统视频文件"))
                } else {
                    OutgoingVideoOptimizer.prepareVideoForUpload(
                        context = ctx,
                        uri = uri,
                        displayName = task.displayName,
                        rawMime = task.mimeType,
                        sendOriginal = sendOriginal,
                        onStageProgress = onStageProgress,
                    )
                }
            }

            val prepared = preparedRes.getOrElse { err ->
                onMain {
                    if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                        outgoingSendTracker.markLocalFailure(task.pendingId, attemptToken)
                    ) {
                        pendingVideoProgress = pendingVideoProgress - task.pendingId
                        markPendingFailed(roomId, task.pendingId)
                        emitToast(err.message ?: "视频准备失败")
                    }
                }
                return
            }
            cleanupTempFiles = prepared.cleanupTempFiles
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(task.pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
            ) {
                cleanupTempFiles.forEach { runCatching { it.delete() } }
                cleanupTempFiles = emptyList()
                return
            }

            val pendingCacheKey = "pending_video:${task.pendingId}"
            val cachedVideo = runCatching {
                mediaCache?.putFile(
                    cacheKey = pendingCacheKey,
                    roomId = roomId,
                    messageId = task.pendingId,
                    category = MediaCacheCategory.VIDEOS,
                    sourceFile = prepared.file,
                    suggestedName = prepared.fileName,
                    mimeType = prepared.mimeType,
                )
            }.getOrNull()
            val cachedPoster = prepared.posterFile?.let { pFile ->
                runCatching {
                    mediaCache?.putFile(
                        cacheKey = MediaCacheKey.videoPosterKeyFor(pendingCacheKey),
                        roomId = roomId,
                        messageId = task.pendingId,
                        category = MediaCacheCategory.VIDEOS,
                        sourceFile = pFile,
                        suggestedName = "poster_${task.pendingId}.jpg",
                        mimeType = "image/jpeg",
                    )
                }.getOrNull()
            }
            val uploadFile = cachedVideo ?: prepared.file
            val cachedVideoUrl = cachedVideo?.let { "file://${it.absolutePath}" }
            if (prepared.width > 0 && prepared.height > 0) {
                MediaVisualMetaCache.put(
                    cacheKey = pendingCacheKey,
                    url = cachedVideoUrl,
                    meta = DecodedMediaMeta(
                        width = prepared.width,
                        height = prepared.height,
                        isAnimated = false,
                        isSticker = false,
                        durationMs = prepared.durationMs,
                    ),
                )
            }

            val durationSec = if (prepared.durationMs > 0L) {
                ((prepared.durationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
            } else {
                null
            }

            val nextPayload = PendingOutgoingPayload.Video(
                uri = task.uri,
                displayName = prepared.fileName,
                mimeType = prepared.mimeType,
                sendOriginal = sendOriginal,
                pendingCacheKey = pendingCacheKey.takeIf { cachedVideo != null },
                localFilePath = cachedVideo?.absolutePath,
                posterFilePath = cachedPoster?.absolutePath,
                durationMs = prepared.durationMs,
                width = prepared.width,
                height = prepared.height,
            )
            val stillPending = outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken) &&
                pendingOutgoingMeta.computeIfPresent(task.pendingId) { _, _ -> nextPayload } != null
            val uploadFileLength = uploadFile.length().takeIf { it > 0L }
            onMain {
                if (stillPending &&
                    pendingOutgoingMeta.containsKey(task.pendingId) &&
                    outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                ) {
                    replaceSingleMessage(roomId, task.pendingId) { m ->
                        m.copy(
                            files = listOf(
                                MessageFile(
                                    type = prepared.mimeType,
                                    url = cachedVideoUrl ?: task.uriString,
                                    size = uploadFileLength,
                                    name = prepared.fileName,
                                    durationSec = durationSec,
                                    width = prepared.width.takeIf { it > 0 },
                                    height = prepared.height.takeIf { it > 0 },
                                ),
                            ),
                        )
                    }
                    cacheRevision += 1
                    updatePendingVideoProgressThrottled(task.pendingId, "上传中", 0f)
                } else if (!pendingOutgoingMeta.containsKey(task.pendingId)) {
                    pendingVideoProgress = pendingVideoProgress - task.pendingId
                }
            }
            if (!stillPending || !currentCoroutineContext().isActive) {
                cleanupTempFiles.forEach { runCatching { it.delete() } }
                cleanupTempFiles = emptyList()
                return
            }

            val sendAsNativeVideo = !sendOriginal && prepared.mimeType.equals("video/mp4", ignoreCase = true)
            val onUploadProgress: (Float) -> Unit = { ratio ->
                onMain {
                    if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                        outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                    ) {
                        updatePendingVideoProgressThrottled(task.pendingId, "上传中", ratio)
                    }
                }
            }
            val uploadRes = try {
                val customSender = videoChunkSender
                if (customSender != null) {
                    customSender(
                        roomId,
                        prepared.fileName,
                        uploadFile,
                        prepared.mimeType,
                        sendAsNativeVideo,
                        prepared.width.takeIf { it > 0 },
                        prepared.height.takeIf { it > 0 },
                        durationSec,
                        onUploadProgress,
                    ).also { r ->
                        if (r.isSuccess) {
                            outgoingSendTracker.markDispatched(task.pendingId, attemptToken)
                        }
                    }
                } else {
                    bridgeClient.sendChunkedFileMessage(
                        roomId = roomId,
                        fileName = prepared.fileName,
                        file = uploadFile,
                        mimeType = prepared.mimeType,
                        onFileHashReady = { hash -> registerPendingUploadHash(hash, roomId, task.pendingId) },
                        asVideo = sendAsNativeVideo,
                        videoWidth = prepared.width.takeIf { it > 0 },
                        videoHeight = prepared.height.takeIf { it > 0 },
                        videoDurationSec = durationSec,
                        onCacheHit = {
                            onMain {
                                if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                                    outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                                ) {
                                    pendingVideoProgress = pendingVideoProgress + (task.pendingId to ("秒传中" to 1f))
                                }
                            }
                        },
                        clientMsgId = task.pendingId,
                        onAck = { ack -> handleBridgeSendAck(roomId, task.pendingId, attemptToken, ack) },
                        onSendMessageDispatched = { outgoingSendTracker.markDispatched(task.pendingId, attemptToken) },
                        onProgress = onUploadProgress,
                    )
                }
            } finally {
                if (cachedVideo != null) {
                    cleanupTempFiles.forEach { runCatching { it.delete() } }
                } else {
                    cleanupTempFiles
                        .filter { it.absolutePath != uploadFile.absolutePath }
                        .forEach { runCatching { it.delete() } }
                }
                cleanupTempFiles = emptyList()
            }

            onMain {
                if (!pendingOutgoingMeta.containsKey(task.pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                ) {
                    if (!pendingOutgoingMeta.containsKey(task.pendingId)) {
                        pendingVideoProgress = pendingVideoProgress - task.pendingId
                    }
                    return@onMain
                }
                pendingVideoProgress = pendingVideoProgress - task.pendingId
                uploadRes.onSuccess {
                    schedulePendingTimeout(
                        roomId,
                        task.pendingId,
                        OutgoingMediaPolicy.computePendingUploadTimeoutMs(
                            byteSize = uploadFile.length(),
                            isVideo = true,
                            isOriginal = sendOriginal,
                        ),
                        attemptToken = attemptToken,
                    )
                }.onFailure { err ->
                    removePendingUploadHashesFor(task.pendingId)
                    outgoingSendTracker.markLocalFailure(task.pendingId, attemptToken)
                    markPendingFailed(roomId, task.pendingId)
                    emitToast(err.message ?: "视频上传失败")
                }
            }
        } catch (ce: CancellationException) {
            cleanupTempFiles.forEach { runCatching { it.delete() } }
            onMain {
                if (!pendingOutgoingMeta.containsKey(task.pendingId) ||
                    outgoingSendTracker.isCurrentAttempt(task.pendingId, attemptToken)
                ) {
                    pendingVideoProgress = pendingVideoProgress - task.pendingId
                }
            }
            throw ce
        } catch (t: Throwable) {
            cleanupTempFiles.forEach { runCatching { it.delete() } }
            onMain {
                if (pendingOutgoingMeta.containsKey(task.pendingId) &&
                    outgoingSendTracker.markLocalFailure(task.pendingId, attemptToken)
                ) {
                    pendingVideoProgress = pendingVideoProgress - task.pendingId
                    removePendingUploadHashesFor(task.pendingId)
                    markPendingFailed(roomId, task.pendingId)
                    emitToast(t.message ?: "视频发送失败")
                }
            }
        }
    }

    fun loadGroupMembersIfNeeded(
        roomId: Long,
        forceIfStale: Boolean = false,
        force: Boolean = false,
        silent: Boolean = false,
    ) {
        if (roomId >= 0L) return
        if (!bridgeClient.isConnected) {
            if (force && !silent) emitToast("Bifröst 未连接，无法刷新群成员")
            return
        }
        val expectedCount = maxOf(
            roomById(roomId)?.memberCount ?: 0,
            groupMemberCounts[roomId] ?: 0,
        )
        val lastLoaded = groupMembersRefreshedAtMs[roomId] ?: 0L
        val nowMs = System.currentTimeMillis()
        if (
            !GroupMentionPolicy.shouldFetchGroupMembers(
                cachedMembers = groupMembersByRoom[roomId],
                lastFullLoadedAtMs = lastLoaded,
                expectedMemberCount = expectedCount,
                nowMs = nowMs,
                cooldownMs = GROUP_MEMBERS_REFRESH_COOLDOWN_MS,
                forceIfStale = forceIfStale,
                force = force,
            )
        ) {
            return
        }
        if (!groupMembersLoadingRooms.add(roomId)) return
        loadingGroupMemberRoomIds = loadingGroupMemberRoomIds + roomId
        ioScope.launch {
            var members: List<GroupMember> = emptyList()
            try {
                members = bridgeClient.fetchGroupMembers(-roomId)
            } finally {
                onMain {
                    groupMembersLoadingRooms.remove(roomId)
                    loadingGroupMemberRoomIds = loadingGroupMemberRoomIds - roomId
                    if (members.isNotEmpty()) {
                        val merged = GroupMentionPolicy.mergeFetchedMembers(
                            existing = groupMembersByRoom[roomId],
                            fetched = members,
                            expectedMemberCount = expectedCount,
                            force = force,
                        )
                        groupMembersRefreshedAtMs[roomId] = System.currentTimeMillis()
                        val updatedGroups = groupMembersByRoom + (roomId to merged)
                        groupMembersByRoom = if (updatedGroups.size > MAX_CACHED_GROUP_MEMBER_ROOMS) {
                            val activeId = selectedRoomId
                            val trimmed = LinkedHashMap<Long, List<GroupMember>>(MAX_CACHED_GROUP_MEMBER_ROOMS)
                            if (activeId != null && activeId < 0L) {
                                updatedGroups[activeId]?.let { trimmed[activeId] = it }
                            }
                            updatedGroups[roomId]?.let { trimmed[roomId] = it }
                            for ((gid, list) in updatedGroups.entries.reversed()) {
                                if (trimmed.size >= MAX_CACHED_GROUP_MEMBER_ROOMS) break
                                trimmed.putIfAbsent(gid, list)
                            }
                            trimmed
                        } else {
                            updatedGroups
                        }
                        if (force || merged.size >= expectedCount) {
                            applyGroupMemberCounts(mapOf(roomId to merged.size))
                        }
                        if (GroupManagementPolicy.resolveSelfRole(merged, selfAccount?.uin ?: 0L).rank >= GroupRoleRank.ADMIN.rank) {
                            ensureGroupEssenceIndexLoaded(roomId)
                        }
                    }
                    if (force && !silent) {
                        emitToast(if (members.isNotEmpty()) "已刷新群成员 (${members.size})" else "刷新群成员失败")
                    }
                }
            }
        }
    }

    private fun attachMediaCacheCallbacks(cache: MediaCacheManager) {
        cache.ntPicUrlRefresher = { fileId, appid ->
            if (!bridgeClient.isConnected) {
                null
            } else {
                bridgeClient.fetchNtPicUrl(fileId, appid).getOrNull()
            }
        }
        cache.onMediaUrlRefreshed = { roomId, messageId, oldUrl, newUrl ->
            if (roomId != 0L && messageId.isNotBlank() && newUrl.isNotBlank() && oldUrl != newUrl) {
                onMain {
                    var previousMsg: Message? = null
                    val updatedMsg = replaceSingleMessage(roomId, messageId) { item ->
                        var itemChanged = false
                        val updatedFiles = if (item.files.any { it.url == oldUrl }) {
                            itemChanged = true
                            item.files.map { f -> if (f.url == oldUrl) f.copy(url = newUrl) else f }
                        } else {
                            item.files
                        }
                        val itemReply = item.replyTo
                        val updatedReply = if (itemReply != null && itemReply.files.any { it.url == oldUrl }) {
                            itemChanged = true
                            itemReply.copy(
                                files = itemReply.files.map { f ->
                                    if (f.url == oldUrl) f.copy(url = newUrl) else f
                                },
                            )
                        } else {
                            itemReply
                        }
                        if (itemChanged) {
                            previousMsg = item
                            item.copy(files = updatedFiles, replyTo = updatedReply)
                        } else {
                            item
                        }
                    }
                    if (updatedMsg != null) {
                        previousMsg?.let { aliasUpdatedMessageMediaCache(roomId, it, updatedMsg) }
                        persistRoomMessages(roomId, listOf(updatedMsg))
                    }
                }
            }
        }
    }

    internal fun applyRenewedUrlToMessage(
        roomId: Long,
        messageId: String,
        newUrl: String,
        fileIndex: Int? = null,
    ) {
        if (newUrl.isBlank()) return
        var previousMsg: Message? = null
        val updatedMsg = replaceSingleMessage(roomId, messageId) { msg ->
            if (msg.files.isEmpty()) {
                msg
            } else {
                var msgChanged = false
                val updatedFiles = msg.files.mapIndexed { idx, f ->
                    if ((fileIndex == null || idx == fileIndex) && f.url != newUrl) {
                        msgChanged = true
                        f.copy(url = newUrl)
                    } else {
                        f
                    }
                }
                if (msgChanged) {
                    previousMsg = msg
                    msg.copy(files = updatedFiles)
                } else {
                    msg
                }
            }
        }
        if (updatedMsg != null) {
            previousMsg?.let { aliasUpdatedMessageMediaCache(roomId, it, updatedMsg) }
            cacheRevision += 1
            persistRoomMessages(roomId, listOf(updatedMsg))
        }
    }

    fun resolveFileDownloadUrl(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        onResolved: (String) -> Unit,
    ) {
        val workspaceRelPath = AiAssistantIds.parseWorkspaceFilePath(file.fid)
        if (workspaceRelPath != null) {
            if (!bridgeClient.isConnected) {
                emitToast("Bifröst 未连接，无法下载工作区文件")
                return
            }
            ioScope.launch {
                val res = bridgeClient.getAiWorkspaceDownloadUrl(
                    assistantId = aiAssistantProfile.assistantId,
                    path = workspaceRelPath,
                )
                onMain {
                    res.onSuccess { url -> onResolved(url) }
                        .onFailure { err -> emitToast(err.message ?: "获取工作区文件下载链接失败") }
                }
            }
            return
        }
        val initial = BridgeJsonMapper.resolveBridgeAssetUrl(file.url, currentBridgeBaseUrl, file.type)
        val isUsableDirectUri = isHttpAssetUrl(initial) ||
            initial.startsWith("file://", ignoreCase = true) ||
            initial.startsWith("content://", ignoreCase = true)
        if (isUsableDirectUri && !BridgeJsonMapper.isMissingNtDownloadRkey(initial)) {
            onResolved(initial)
            return
        }
        val fid = file.fid?.takeIf { it.isNotBlank() }
        val canFallbackByMsgId = messageId.isNotBlank() && !messageId.startsWith("pending-")
        if (bridgeClient.isConnected) {
            ioScope.launch {
                if (file.isVideo) {
                    val refreshed = refreshRemoteMediaUrl(
                        roomId = roomId,
                        messageId = messageId,
                        file = file,
                        previousUrl = null,
                        persistToMessage = true,
                    )
                    if (!refreshed.isNullOrBlank()) {
                        onMain { onResolved(refreshed) }
                    } else {
                        onMain { emitToast("获取视频链接失败") }
                    }
                    return@launch
                }
                val primaryRes = when {
                    roomId < 0L && fid != null -> bridgeClient.fetchGroupFileUrl(-roomId, fid)
                    roomId > 0L && fid != null -> bridgeClient.fetchPrivateFileUrl(fid)
                    else -> null
                }
                val primaryUrl = primaryRes?.getOrNull()
                if (!primaryUrl.isNullOrBlank()) {
                    onMain {
                        val roomMsgs = messagesByRoom[roomId]
                        val msgIdx = if (roomMsgs != null) findMessageIndexExact(roomId, roomMsgs, messageId) else -1
                        val fileIdx = roomMsgs?.getOrNull(msgIdx)
                            ?.files
                            ?.indexOfFirst { it == file }
                            ?.takeIf { it >= 0 }
                        applyRenewedUrlToMessage(roomId, messageId, primaryUrl, fileIdx)
                        onResolved(primaryUrl)
                    }
                    return@launch
                }
                if (canFallbackByMsgId) {
                    val fallbackRes = bridgeClient.fetchMsgNewUrl(messageId)
                    val fallbackUrl = fallbackRes.getOrNull()
                    if (!fallbackUrl.isNullOrBlank()) {
                        onMain {
                            val roomMsgs = messagesByRoom[roomId]
                            val msgIdx = if (roomMsgs != null) findMessageIndexExact(roomId, roomMsgs, messageId) else -1
                            val fileIdx = roomMsgs?.getOrNull(msgIdx)
                                ?.files
                                ?.indexOfFirst { it == file }
                                ?.takeIf { it >= 0 }
                            applyRenewedUrlToMessage(roomId, messageId, fallbackUrl, fileIdx)
                            onResolved(fallbackUrl)
                        }
                        return@launch
                    }
                    val errMsg = primaryRes?.exceptionOrNull()?.message
                        ?: fallbackRes.exceptionOrNull()?.message
                        ?: "获取文件链接失败"
                    onMain { emitToast(errMsg) }
                } else {
                    val errMsg = primaryRes?.exceptionOrNull()?.message ?: "该文件暂无可下载链接"
                    onMain { emitToast(errMsg) }
                }
            }
            return
        }
        emitToast(if (file.isVideo) "该视频暂无可下载链接" else "该文件暂无可下载链接")
    }

    fun renewMessage(roomId: Long, message: Message) {
        if (!CloudHistoryPolicy.isValidCloudAnchorMessageId(message.id)) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法刷新消息")
            return
        }
        bridgeClient.requestRenewMessage(roomId, message)

        if (message.files.isEmpty()) return
        val now = System.currentTimeMillis()
        val lastAt = fallbackRenewTimestamp[message.id] ?: 0L
        if (now - lastAt < 10_000L) return
        pruneFallbackRenewTimestamps(now)
        fallbackRenewTimestamp[message.id] = now

        ioScope.launch {
            val defaultAppId = if (roomId > 0L) "1406" else "1407"
            val ntFiles = message.files.mapIndexedNotNull { idx, f ->
                if (!f.isImage) {
                    null
                } else {
                    BridgeJsonMapper.extractNtPicParams(f.url, defaultAppId = defaultAppId)?.let { params ->
                        idx to params
                    }
                }
            }
            if (ntFiles.isNotEmpty()) {
                var anyNtUpdated = false
                for ((idx, params) in ntFiles) {
                    val ntUrl = bridgeClient.fetchNtPicUrl(params.fileId, params.appid).getOrNull()
                    if (!ntUrl.isNullOrBlank() && !BridgeJsonMapper.isMissingNtDownloadRkey(ntUrl)) {
                        anyNtUpdated = true
                        onMain {
                            applyRenewedUrlToMessage(roomId, message.id, ntUrl, idx)
                        }
                    }
                }
                if (anyNtUpdated) return@launch
            }
            val firstVideo = message.files.firstOrNull { it.isVideo }
            if (firstVideo != null) {
                refreshRemoteMediaUrl(
                    roomId = roomId,
                    messageId = message.id,
                    file = firstVideo,
                    previousUrl = firstVideo.url.takeIf { it.isNotBlank() },
                    persistToMessage = true,
                )
                return@launch
            }
            if (message.files.any { it.url.isBlank() || it.isImage || it.isAudio || it.isVideo || !it.fid.isNullOrBlank() }) {
                val newUrl = bridgeClient.fetchMsgNewUrl(message.id).getOrNull()
                if (!newUrl.isNullOrBlank()) {
                    onMain {
                        applyRenewedUrlToMessage(roomId, message.id, newUrl, fileIndex = 0)
                    }
                }
            }
        }
    }

    fun renewReplyImage(roomId: Long, messageId: String) {
        if (!bridgeClient.isConnected) return
        if (messageId.isBlank() || messageId.startsWith("pending-")) return
        val throttleKey = "reply:$messageId"
        val now = System.currentTimeMillis()
        val lastAt = fallbackRenewTimestamp[throttleKey] ?: 0L
        if (now - lastAt < 10_000L) return
        pruneFallbackRenewTimestamps(now)
        fallbackRenewTimestamp[throttleKey] = now

        val roomMsgs = messagesByRoom[roomId] ?: return
        val msgIdx = findMessageIndexExact(roomId, roomMsgs, messageId)
        val msg = if (msgIdx >= 0) roomMsgs[msgIdx] else return
        val reply = msg.replyTo ?: return
        val imgIdx = reply.files.indexOfFirst { it.isImage }
        if (imgIdx < 0) return

        ioScope.launch {
            val targetFile = reply.files[imgIdx]
            val defaultAppId = if (roomId > 0L) "1406" else "1407"
            val ntParams = BridgeJsonMapper.extractNtPicParams(targetFile.url, defaultAppId = defaultAppId)
            val ntUrl = if (ntParams != null) {
                bridgeClient.fetchNtPicUrl(ntParams.fileId, ntParams.appid).getOrNull()
            } else {
                null
            }
            val newUrl = ntUrl?.takeIf { it.isNotBlank() }
                ?: if (reply.messageId.isNotBlank() && !reply.messageId.startsWith("pending-")) {
                    bridgeClient.fetchMsgNewUrl(reply.messageId).getOrNull()
                } else {
                    null
                }
            if (newUrl.isNullOrBlank() || newUrl == targetFile.url) return@launch
            onMain {
                val updatedMsg = replaceSingleMessage(roomId, messageId) { item ->
                    val itemReply = item.replyTo
                    if (itemReply == null || imgIdx !in itemReply.files.indices || itemReply.files[imgIdx].url == newUrl) {
                        item
                    } else {
                        val updatedReplyFiles = itemReply.files.toMutableList().apply {
                            this[imgIdx] = this[imgIdx].copy(url = newUrl)
                        }
                        item.copy(replyTo = itemReply.copy(files = updatedReplyFiles))
                    }
                }
                if (updatedMsg != null) {
                    cacheRevision += 1
                    persistRoomMessages(roomId, listOf(updatedMsg))
                }
            }
        }
    }

    private fun pruneFallbackRenewTimestamps(nowMs: Long) {
        if (fallbackRenewTimestamp.size <= 500) return
        val cutoff = nowMs - 60_000L
        fallbackRenewTimestamp.entries.removeIf { it.value < cutoff }
    }

    fun searchMessagesRemote(
        roomId: Long,
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
        loadMore: Boolean = false,
        silentEmptyToast: Boolean = false,
    ) {
        val q = keyword.trim()
        if (q.isEmpty() && senderId == null && startTime == null && endTime == null) {
            clearRemoteSearch()
            return
        }
        val current = if (loadMore) remoteSearchResults.orEmpty() else emptyList()
        if (!loadMore) {
            remoteSearchResults = null
            remoteSearchHasMore = false
        }
        val sessionToken = ++remoteSearchSessionToken
        if (!bridgeClient.isConnected) {
            val store = cacheStore
            if (store == null) {
                remoteSearchResults = if (loadMore) current else emptyList()
                remoteSearchHasMore = false
                isSearchingRemote = false
                return
            }
            isSearchingRemote = true
            ioScope.launch {
                val list = store.searchMessagesLocal(
                    roomId = roomId,
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                    limit = 20,
                    offset = current.size,
                )
                onMain {
                    if (sessionToken != remoteSearchSessionToken) return@onMain
                    isSearchingRemote = false
                    val merged = mergeSearchPages(current, list)
                    remoteSearchResults = merged
                    remoteSearchHasMore = list.size >= 20
                    if (!loadMore && !silentEmptyToast) {
                        emitToast(
                            if (merged.isEmpty()) "本地缓存未找到匹配消息"
                            else "离线模式：已在本地缓存中找到 ${merged.size} 条结果",
                        )
                    }
                }
            }
            return
        }
        val last = current.lastOrNull()
        val cursor = if (loadMore && last != null && last.time != 0L) {
            MessageSearchCursor(
                time = last.time,
                id = last.id,
                roomId = if (last.roomId != 0L) last.roomId else roomId,
                offset = current.size,
            )
        } else {
            null
        }
        isSearchingRemote = true
        ioScope.launch {
            val res = bridgeClient.searchMessagesRemote(
                roomId = roomId,
                keyword = q,
                cursor = cursor,
                offset = if (loadMore) current.size else 0,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
            )
            onMain {
                if (sessionToken != remoteSearchSessionToken) return@onMain
                isSearchingRemote = false
                res.onSuccess { list ->
                    val merged = mergeSearchPages(current, list)
                    remoteSearchResults = merged
                    remoteSearchHasMore = list.size >= 20
                    if (!loadMore && !silentEmptyToast && merged.isEmpty()) emitToast("云端未找到匹配消息")
                }.onFailure { err ->
                    emitToast(err.message ?: "云端搜索失败")
                }
            }
        }
    }

    fun clearRemoteSearch() {
        remoteSearchSessionToken++
        remoteSearchResults = null
        remoteSearchHasMore = false
        isSearchingRemote = false
    }

    fun searchMessagesGlobal(
        keyword: String,
        roomId: Long = 0L,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
        loadMore: Boolean = false,
        silentEmptyToast: Boolean = false,
    ) {
        val q = keyword.trim()
        if (q.isEmpty() && senderId == null && startTime == null && endTime == null) {
            clearGlobalSearch()
            return
        }
        globalSearchQuery = q
        val current = if (loadMore) globalSearchResults else emptyList()
        if (!loadMore) {
            globalSearchResults = emptyList()
            globalSearchHasMore = false
        }
        val sessionToken = ++globalSearchSessionToken

        if (!bridgeClient.isConnected) {
            val store = cacheStore
            if (store == null) {
                globalSearchResults = current
                globalSearchHasMore = false
                isGlobalSearching = false
                return
            }
            isGlobalSearching = true
            ioScope.launch {
                val list = store.searchMessagesLocal(
                    roomId = roomId,
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                    limit = 20,
                    offset = current.size,
                )
                onMain {
                    if (sessionToken != globalSearchSessionToken) return@onMain
                    isGlobalSearching = false
                    globalSearchResults = mergeSearchPages(current, list)
                    globalSearchHasMore = list.size >= 20
                    if (!loadMore && !silentEmptyToast && globalSearchResults.isEmpty()) {
                        emitToast("本地缓存未找到匹配消息")
                    }
                }
            }
            return
        }

        val last = current.lastOrNull()
        val cursorRoom = if (roomId != 0L) roomId else (last?.roomId ?: 0L)
        val cursor = if (loadMore && last != null && last.time != 0L && cursorRoom != 0L) {
            MessageSearchCursor(
                time = last.time,
                id = last.id,
                roomId = cursorRoom,
                offset = current.size,
            )
        } else {
            null
        }
        isGlobalSearching = true
        ioScope.launch {
            val res = bridgeClient.searchMessagesRemote(
                roomId = roomId,
                keyword = q,
                cursor = cursor,
                offset = if (loadMore) current.size else 0,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
            )
            onMain {
                if (sessionToken != globalSearchSessionToken) return@onMain
                isGlobalSearching = false
                res.onSuccess { list ->
                    globalSearchResults = mergeSearchPages(current, list)
                    globalSearchHasMore = list.size >= 20
                    if (!loadMore && !silentEmptyToast && globalSearchResults.isEmpty()) {
                        emitToast("云端未找到匹配消息")
                    }
                }.onFailure { err ->
                    emitToast(err.message ?: "全局搜索失败")
                }
            }
        }
    }

    fun clearGlobalSearch() {
        globalSearchSessionToken++
        globalSearchResults = emptyList()
        globalSearchHasMore = false
        globalSearchQuery = ""
        isGlobalSearching = false
    }

    fun clearChatListMessageSearch() {
        chatListSearchSessionToken++
        chatListSearchJob?.cancel()
        chatListSearchJob = null
        chatListSearchGlobalRawMessages = emptyList()
        chatListSearchGlobalExhausted = false
        chatListSearchRoomOverrides.clear()
        chatListSearchRoomMessagesCache.clear()
        chatListSearchActiveKey = ""
        chatListSearchKeyword = ""
        chatListSearchSenderId = null
        chatListSearchStartTime = null
        chatListSearchEndTime = null
        chatListSearchMessageGroups = emptyList()
        isChatListSearchingMessages = false
        isChatListLoadingMoreGroups = false
        chatListSearchMessagesHasMore = false
    }

    private fun buildChatListSearchKey(
        keyword: String,
        senderId: Long?,
        startTime: Long?,
        endTime: Long?,
    ): String = "${keyword.trim()}|${senderId ?: ""}|${startTime ?: ""}|${endTime ?: ""}"

    private fun publishChatListSearchGroupsOnMain() {
        val mergedMessages = ArrayList<Message>(chatListSearchGlobalRawMessages.size + 64)
        mergedMessages.addAll(chatListSearchGlobalRawMessages)
        for (cachedRoomMsgs in chatListSearchRoomMessagesCache.values) {
            mergedMessages.addAll(cachedRoomMsgs)
        }
        chatListSearchMessageGroups = RoomListSearchEngine.groupMessagesByRoom(
            messages = mergedMessages,
            rooms = rooms,
            contacts = contacts,
            roomCountOverrides = LinkedHashMap(chatListSearchRoomOverrides),
            globalExhausted = chatListSearchGlobalExhausted,
        )
    }

    fun searchChatListMessagesGrouped(
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
    ) {
        val q = keyword.trim()
        if (q.isEmpty() && senderId == null && startTime == null && endTime == null) {
            clearChatListMessageSearch()
            return
        }
        val token = ++chatListSearchSessionToken
        chatListSearchJob?.cancel()
        chatListSearchGlobalRawMessages = emptyList()
        chatListSearchGlobalExhausted = false
        chatListSearchRoomOverrides.clear()
        chatListSearchRoomMessagesCache.clear()
        chatListSearchKeyword = q
        chatListSearchSenderId = senderId
        chatListSearchStartTime = startTime
        chatListSearchEndTime = endTime
        chatListSearchActiveKey = buildChatListSearchKey(q, senderId, startTime, endTime)
        chatListSearchMessageGroups = emptyList()
        isChatListSearchingMessages = true
        isChatListLoadingMoreGroups = false
        chatListSearchMessagesHasMore = false

        if (!bridgeClient.isConnected) {
            val store = cacheStore
            if (store == null) {
                isChatListSearchingMessages = false
                return
            }
            chatListSearchJob = ioScope.launch {
                val summaries = store.searchMessageRoomSummariesLocal(
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                )
                onMain {
                    if (token != chatListSearchSessionToken) return@onMain
                    chatListSearchRoomOverrides.clear()
                    for (s in summaries) {
                        chatListSearchRoomOverrides[s.roomId] = s
                    }
                    chatListSearchGlobalExhausted = true
                    chatListSearchMessagesHasMore = false
                    isChatListSearchingMessages = false
                    publishChatListSearchGroupsOnMain()
                }
            }
            return
        }

        chatListSearchJob = ioScope.launch {
            runChatListGlobalScanAndRoomCounts(
                token = token,
                keyword = q,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
                initialRaw = emptyList(),
                maxGlobalPages = 15,
                isLoadMore = false,
            )
        }
    }

    fun loadMoreChatListMessageGroups() {
        if (isChatListSearchingMessages || isChatListLoadingMoreGroups || !chatListSearchMessagesHasMore) return
        if (!bridgeClient.isConnected) return
        val q = chatListSearchKeyword
        val senderId = chatListSearchSenderId
        val startTime = chatListSearchStartTime
        val endTime = chatListSearchEndTime
        if (q.isEmpty() && senderId == null && startTime == null && endTime == null) return
        val token = chatListSearchSessionToken
        val currentRaw = chatListSearchGlobalRawMessages
        isChatListLoadingMoreGroups = true
        chatListSearchJob = ioScope.launch {
            runChatListGlobalScanAndRoomCounts(
                token = token,
                keyword = q,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
                initialRaw = currentRaw,
                maxGlobalPages = 15,
                isLoadMore = true,
            )
        }
    }

    private suspend fun runChatListGlobalScanAndRoomCounts(
        token: Long,
        keyword: String,
        senderId: Long?,
        startTime: Long?,
        endTime: Long?,
        initialRaw: List<Message>,
        maxGlobalPages: Int,
        isLoadMore: Boolean,
    ) {
        var accumulated = initialRaw
        var pagesFetched = 0
        var exhausted = false
        while (pagesFetched < maxGlobalPages) {
            if (token != chatListSearchSessionToken) return
            val last = accumulated.lastOrNull()
            val cursor = if (last != null && last.time != 0L && last.roomId != 0L) {
                MessageSearchCursor(
                    time = last.time,
                    id = last.id,
                    roomId = last.roomId,
                    offset = accumulated.size,
                )
            } else {
                null
            }
            val res = bridgeClient.searchMessagesRemote(
                roomId = 0L,
                keyword = keyword,
                cursor = cursor,
                offset = accumulated.size,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
            )
            val page = res.getOrNull()
            if (page == null) {
                onMain {
                    if (token != chatListSearchSessionToken) return@onMain
                    isChatListSearchingMessages = false
                    isChatListLoadingMoreGroups = false
                }
                return
            }
            val prevSize = accumulated.size
            accumulated = mergeSearchPages(accumulated, page)
            pagesFetched++
            exhausted = page.size < 20 || accumulated.size == prevSize
            val snapshotAcc = accumulated
            val snapshotExhausted = exhausted
            onMain {
                if (token != chatListSearchSessionToken) return@onMain
                chatListSearchGlobalRawMessages = snapshotAcc
                chatListSearchGlobalExhausted = snapshotExhausted
                chatListSearchMessagesHasMore = !snapshotExhausted
                isChatListSearchingMessages = false
                publishChatListSearchGroupsOnMain()
            }
            if (exhausted) break
        }

        if (!exhausted) {
            val roomIdsToCount = LinkedHashSet<Long>()
            for (msg in accumulated) {
                if (msg.roomId != 0L) roomIdsToCount.add(msg.roomId)
            }
            for (rid in roomIdsToCount) {
                if (token != chatListSearchSessionToken) return
                val alreadyCounted = withContext(Dispatchers.Main) {
                    chatListSearchRoomOverrides.containsKey(rid)
                }
                if (alreadyCounted) continue
                val detail = scanRoomMessagesRemote(
                    roomId = rid,
                    keyword = keyword,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                    maxPages = 50,
                ) ?: continue
                onMain {
                    if (token != chatListSearchSessionToken) return@onMain
                    chatListSearchRoomMessagesCache[rid] = detail.messages
                    chatListSearchRoomOverrides[rid] = RoomMessageCountSummary(
                        roomId = rid,
                        totalCount = detail.totalCount,
                        latestTime = detail.messages.firstOrNull()?.time ?: 0L,
                        latestMessage = detail.messages.firstOrNull(),
                        isExact = detail.isCountExact,
                    )
                    publishChatListSearchGroupsOnMain()
                }
            }
        }

        if (isLoadMore) {
            onMain {
                if (token != chatListSearchSessionToken) return@onMain
                isChatListLoadingMoreGroups = false
            }
        }
    }

    private suspend fun scanRoomMessagesRemote(
        roomId: Long,
        keyword: String,
        senderId: Long?,
        startTime: Long?,
        endTime: Long?,
        maxPages: Int = 50,
    ): RoomSearchDetailSnapshot? {
        var collected = emptyList<Message>()
        var fetchedOffset = 0
        var lastPageTail: Message? = null
        var exhausted = false
        for (pageIdx in 0 until maxPages) {
            val cursor = lastPageTail?.takeIf { it.time != 0L }?.let {
                MessageSearchCursor(
                    time = it.time,
                    id = it.id,
                    roomId = roomId,
                    offset = fetchedOffset,
                )
            }
            val res = bridgeClient.searchMessagesRemote(
                roomId = roomId,
                keyword = keyword,
                cursor = cursor,
                offset = fetchedOffset,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
            )
            val page = res.getOrNull() ?: return if (collected.isEmpty()) null else RoomSearchDetailSnapshot(
                messages = collected,
                totalCount = collected.size,
                isCountExact = false,
                hasMoreRemote = false,
                fetchedOffset = fetchedOffset,
                lastFetchedMessage = lastPageTail,
            )
            val prevSize = collected.size
            collected = RoomListSearchEngine.mergeRoomMessages(collected, page)
            fetchedOffset += page.size
            if (page.isNotEmpty()) {
                lastPageTail = page.last()
            }
            if (page.size < 20 || collected.size == prevSize) {
                exhausted = true
                break
            }
        }
        return RoomSearchDetailSnapshot(
            messages = collected,
            totalCount = collected.size,
            isCountExact = exhausted,
            hasMoreRemote = !exhausted,
            fetchedOffset = fetchedOffset,
            lastFetchedMessage = lastPageTail,
        )
    }

    /**
     * Resolves the true total count and initial message set for a single conversation in the
     * secondary chat-history search dialog without mutating [globalSearchResults].
     */
    suspend fun resolveRoomSearchMessagesDetail(
        roomId: Long,
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
        fallbackInitialMessages: List<Message> = emptyList(),
    ): RoomSearchDetailSnapshot {
        val q = keyword.trim()
        if (roomId == 0L || (q.isEmpty() && senderId == null && startTime == null && endTime == null)) {
            return RoomSearchDetailSnapshot(
                messages = emptyList(),
                totalCount = 0,
                isCountExact = true,
                hasMoreRemote = false,
                fetchedOffset = 0,
            )
        }
        val queryKey = buildChatListSearchKey(q, senderId, startTime, endTime)
        if (!bridgeClient.isConnected) {
            return withContext(Dispatchers.IO) {
                val store = cacheStore ?: return@withContext RoomSearchDetailSnapshot(
                    messages = fallbackInitialMessages,
                    totalCount = fallbackInitialMessages.size,
                    isCountExact = true,
                    hasMoreRemote = false,
                    fetchedOffset = fallbackInitialMessages.size,
                    lastFetchedMessage = fallbackInitialMessages.lastOrNull(),
                )
                val total = store.countMessagesLocal(
                    roomId = roomId,
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                )
                val page0 = store.searchMessagesLocal(
                    roomId = roomId,
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                    limit = 20,
                    offset = 0,
                )
                val merged = RoomListSearchEngine.mergeRoomMessages(page0, fallbackInitialMessages)
                val resolvedTotal = maxOf(total, merged.size)
                RoomSearchDetailSnapshot(
                    messages = merged,
                    totalCount = resolvedTotal,
                    isCountExact = true,
                    hasMoreRemote = page0.size >= 20 && merged.size < resolvedTotal,
                    fetchedOffset = page0.size,
                    lastFetchedMessage = page0.lastOrNull(),
                )
            }
        }

        val cachedHit = withContext(Dispatchers.Main) {
            if (chatListSearchActiveKey == queryKey) {
                val override = chatListSearchRoomOverrides[roomId]
                val cachedMsgs = chatListSearchRoomMessagesCache[roomId]
                if (override != null && cachedMsgs != null) {
                    RoomSearchDetailSnapshot(
                        messages = cachedMsgs,
                        totalCount = maxOf(override.totalCount, cachedMsgs.size),
                        isCountExact = override.isExact,
                        hasMoreRemote = !override.isExact,
                        fetchedOffset = cachedMsgs.size,
                        lastFetchedMessage = cachedMsgs.lastOrNull(),
                    )
                } else if (chatListSearchGlobalExhausted && fallbackInitialMessages.isNotEmpty()) {
                    RoomSearchDetailSnapshot(
                        messages = fallbackInitialMessages,
                        totalCount = fallbackInitialMessages.size,
                        isCountExact = true,
                        hasMoreRemote = false,
                        fetchedOffset = fallbackInitialMessages.size,
                        lastFetchedMessage = fallbackInitialMessages.lastOrNull(),
                    )
                } else {
                    null
                }
            } else {
                null
            }
        }
        if (cachedHit != null) return cachedHit

        val scanned = withContext(Dispatchers.IO) {
            scanRoomMessagesRemote(
                roomId = roomId,
                keyword = q,
                senderId = senderId,
                startTime = startTime,
                endTime = endTime,
                maxPages = 50,
            )
        } ?: return RoomSearchDetailSnapshot(
            messages = fallbackInitialMessages,
            totalCount = fallbackInitialMessages.size,
            isCountExact = false,
            hasMoreRemote = false,
            fetchedOffset = fallbackInitialMessages.size,
            lastFetchedMessage = fallbackInitialMessages.lastOrNull(),
        )

        val merged = RoomListSearchEngine.mergeRoomMessages(scanned.messages, fallbackInitialMessages)
        val finalSnapshot = scanned.copy(
            messages = merged,
            totalCount = maxOf(scanned.totalCount, merged.size),
        )
        onMain {
            if (chatListSearchActiveKey == queryKey) {
                chatListSearchRoomMessagesCache[roomId] = finalSnapshot.messages
                chatListSearchRoomOverrides[roomId] = RoomMessageCountSummary(
                    roomId = roomId,
                    totalCount = finalSnapshot.totalCount,
                    latestTime = finalSnapshot.messages.firstOrNull()?.time ?: 0L,
                    latestMessage = finalSnapshot.messages.firstOrNull(),
                    isExact = finalSnapshot.isCountExact,
                )
                publishChatListSearchGroupsOnMain()
            }
        }
        return finalSnapshot
    }

    /**
     * Fetches a page of search results scoped to a single conversation without mutating
     * [globalSearchResults] or [remoteSearchResults]. Used by the chat-list search room detail dialog.
     */
    suspend fun fetchRoomSearchMessagesPage(
        roomId: Long,
        keyword: String,
        senderId: Long? = null,
        startTime: Long? = null,
        endTime: Long? = null,
        cursor: MessageSearchCursor? = null,
        offset: Int = 0,
    ): Result<Pair<List<Message>, Boolean>> {
        val q = keyword.trim()
        if (roomId == 0L || (q.isEmpty() && senderId == null && startTime == null && endTime == null)) {
            return Result.success(emptyList<Message>() to false)
        }
        return withContext(Dispatchers.IO) {
            if (!bridgeClient.isConnected) {
                val store = cacheStore ?: return@withContext Result.success(emptyList<Message>() to false)
                val list = store.searchMessagesLocal(
                    roomId = roomId,
                    keyword = q,
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                    limit = 20,
                    offset = offset.coerceAtLeast(0),
                )
                Result.success(list to (list.size >= 20))
            } else {
                bridgeClient.searchMessagesRemote(
                    roomId = roomId,
                    keyword = q,
                    cursor = cursor,
                    offset = offset.coerceAtLeast(0),
                    senderId = senderId,
                    startTime = startTime,
                    endTime = endTime,
                ).map { list -> list to (list.size >= 20) }
            }
        }
    }

    private fun mergeSearchPages(existing: List<Message>, incoming: List<Message>): List<Message> =
        mergeUniqueSearchPages(existing, incoming)

    private fun filterMessagesInMemory(
        source: List<Message>,
        keyword: String,
        senderId: Long?,
        startTime: Long?,
        endTime: Long?,
    ): List<Message> {
        val lower = keyword.lowercase()
        val remarkMap = friendRemarksByUserId
        return source.filter { msg ->
            val matchKw = lower.isEmpty() ||
                msg.content.lowercase().contains(lower) ||
                UserSearchMatcher.matchesSenderQuery(
                    senderId = msg.senderId,
                    senderName = msg.username,
                    query = lower,
                    remarkByUserId = remarkMap,
                    allowPinyin = false,
                )
            val matchSender = senderId == null || msg.senderId == senderId
            val matchStart = startTime == null || msg.time >= startTime
            val matchEnd = endTime == null || msg.time <= endTime
            matchKw && matchSender && matchStart && matchEnd
        }.sortedByDescending { it.time }
    }

    fun toggleReaction(roomId: Long, messageId: String, emoji: String) {
        val list = messagesByRoom[roomId] ?: return
        val idx = findMessageIndexExact(roomId, list, messageId)
        val targetMsg = if (idx >= 0) list[idx] else return
        val existing = targetMsg.reactions.firstOrNull { it.emoji == emoji }
        val (reactionId, reactionType) = existing?.let { it.id to it.type } ?: mapEmojiToQqReaction(emoji)
        toggleReactionInternal(roomId, messageId, reactionId, reactionType, existing?.emoji ?: emoji)
    }

    fun toggleReaction(roomId: Long, messageId: String, choice: ReactionChoice) {
        toggleReactionInternal(roomId, messageId, choice.id, choice.type, choice.displayText)
    }

    fun toggleReaction(roomId: Long, messageId: String, reaction: MessageReaction) {
        toggleReactionInternal(roomId, messageId, reaction.id, reaction.type, reaction.emoji)
    }

    private fun currentReactionEpoch(roomId: Long, messageId: String): Long = synchronized(reactionStateLock) {
        (reactionServerEpochByRoom[roomId] ?: 0L) + (reactionServerEpochByMessage["$roomId:$messageId"] ?: 0L)
    }

    private fun bumpReactionMessageEpoch(roomId: Long, messageId: String) {
        synchronized(reactionStateLock) {
            val key = "$roomId:$messageId"
            reactionServerEpochByMessage[key] = (reactionServerEpochByMessage[key] ?: 0L) + 1L
        }
    }

    private fun bumpReactionRoomEpoch(roomId: Long) {
        synchronized(reactionStateLock) {
            reactionServerEpochByRoom[roomId] = (reactionServerEpochByRoom[roomId] ?: 0L) + 1L
            val prefix = "$roomId:"
            val it = reactionServerEpochByMessage.keys.iterator()
            while (it.hasNext()) {
                if (it.next().startsWith(prefix)) it.remove()
            }
        }
    }

    private fun toggleReactionInternal(
        roomId: Long,
        messageId: String,
        reactionId: String,
        reactionType: Int,
        displayEmoji: String,
    ) {
        if (roomId >= 0L) {
            emitToast("仅群聊消息支持表情回应")
            return
        }
        val list = messagesByRoom[roomId] ?: return
        val targetIdx = findMessageIndexExact(roomId, list, messageId)
        val targetMsg = if (targetIdx >= 0) list[targetIdx] else return
        if (targetMsg.deleted || targetMsg.system) return

        val remoteSender = messageReactionSender
        val shouldSendRemote = remoteSender != null || bridgeClient.isConnected
        if (shouldSendRemote) {
            if (remoteSender == null && !canSetMessageReaction) {
                emitToast("当前 Bifröst 适配器不支持表情回应")
                return
            }
            if (targetMsg.sendStatus != SendStatus.SENT) {
                emitToast("消息尚未发送完成，暂不支持表情回应")
                return
            }
        }

        val existing = targetMsg.reactions.firstOrNull { it.id == reactionId && it.type == reactionType }
        val setFlag = existing?.isClicked != true
        val inFlightKey = "$roomId:$messageId:$reactionType:$reactionId"
        if (shouldSendRemote) {
            val acquired = synchronized(reactionStateLock) {
                inFlightReactionKeys.add(inFlightKey)
            }
            if (!acquired) return
        }

        val selfUin = currentSelfUin()
        replaceSingleMessage(roomId, messageId) { msg ->
            msg.copy(
                reactions = applyOptimisticReactionToggle(
                    reactions = msg.reactions,
                    reactionId = reactionId,
                    reactionType = reactionType,
                    displayEmoji = displayEmoji,
                    setFlag = setFlag,
                    selfUin = selfUin,
                ),
            )
        }

        if (!shouldSendRemote) {
            if (setFlag) {
                recordRecentReaction(reactionId, reactionType)
            }
            return
        }

        val epochAtStart = currentReactionEpoch(roomId, messageId)
        ioScope.launch {
            val res = try {
                remoteSender?.invoke(roomId, messageId, reactionId, reactionType, setFlag)
                    ?: bridgeClient.setMessageReaction(roomId, messageId, reactionId, reactionType, setFlag)
            } catch (t: Throwable) {
                Result.failure(t)
            }
            onMain {
                synchronized(reactionStateLock) {
                    inFlightReactionKeys.remove(inFlightKey)
                }
                res.onSuccess {
                    if (setFlag) {
                        recordRecentReaction(reactionId, reactionType)
                    }
                }.onFailure { err ->
                    if (currentReactionEpoch(roomId, messageId) == epochAtStart) {
                        replaceSingleMessage(roomId, messageId) { msg ->
                            if (msg.deleted || msg.system) {
                                msg
                            } else {
                                msg.copy(
                                    reactions = applyOptimisticReactionToggle(
                                        reactions = msg.reactions,
                                        reactionId = reactionId,
                                        reactionType = reactionType,
                                        displayEmoji = displayEmoji,
                                        setFlag = !setFlag,
                                        selfUin = selfUin,
                                    ),
                                )
                            }
                        }
                    }
                    emitToast(err.message ?: "表情回应失败")
                }
            }
        }
    }

    private fun recordRecentReaction(reactionId: String, reactionType: Int) {
        val next = QqReactionCatalog.recordRecentKey(prefsState.recentReactionKeys, reactionId, reactionType)
        if (next != prefsState.recentReactionKeys) {
            updatePrefs { it.copy(recentReactionKeys = next) }
        }
    }

    suspend fun fetchMessageReactionUsers(
        roomId: Long,
        messageId: String,
        reaction: MessageReaction,
    ): MessageReactionUsersResult {
        if (roomId < 0L && groupMembersByRoom[roomId].isNullOrEmpty()) {
            loadGroupMembersIfNeeded(roomId)
        }
        val remoteFetcher = messageReactionUsersFetcher
        val res = try {
            if (remoteFetcher != null) {
                remoteFetcher(roomId, messageId, reaction.id, reaction.type)
            } else {
                withContext(Dispatchers.IO) {
                    bridgeClient.getMessageReactionUsers(roomId, messageId, reaction.id, reaction.type)
                }
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
        return res.getOrElse { err ->
            MessageReactionUsersResult(
                source = "cache",
                error = err.message ?: "获取回应成员失败",
            )
        }.also { result ->
            if (result.users.isNotEmpty()) {
                val discoveredIds = result.users.mapNotNull { it.userId.takeIf { id -> id > 0L } }
                if (discoveredIds.isNotEmpty()) {
                    onMain {
                        replaceSingleMessage(roomId, messageId) { msg ->
                            val idx = msg.reactions.indexOfFirst { it.id == reaction.id && it.type == reaction.type }
                            if (idx < 0) {
                                msg
                            } else {
                                val current = msg.reactions[idx]
                                val merged = LinkedHashSet<Long>(current.userIds.size + discoveredIds.size)
                                merged.addAll(current.userIds)
                                merged.addAll(discoveredIds)
                                if (merged.size == current.userIds.size) {
                                    msg
                                } else {
                                    val nextReactions = msg.reactions.toMutableList()
                                    nextReactions[idx] = current.copy(userIds = merged.toList())
                                    msg.copy(reactions = nextReactions)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun recallMessage(roomId: Long, messageId: String) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return
        val trimmedId = messageId.trim()
        if (trimmedId.isEmpty()) return
        if (trimmedId.startsWith("pending-")) {
            requestAnimatedRemoveMessages(roomId, listOf(trimmedId)) {
                deletePendingMessage(roomId, trimmedId)
            }
            return
        }
        val target = messagesByRoom[roomId]?.firstOrNull { MessageIdMatcher.isDuplicateMessageId(it.id, trimmedId) }
        if (isEndpointSocketConnected()) {
            if (target == null || (!target.deleted && !target.system)) {
                recordPendingSelfRecall(roomId, target?.id ?: trimmedId)
            }
            bridgeClient.deleteMessage(roomId, trimmedId)
            return
        }
        if (target == null || target.deleted || target.system) return
        val notice = RecallInfoFormatter.buildSelfRecallNoticeMessage(roomId, target, currentSelfUin())
        requestAnimatedRemoveMessages(roomId, listOf(target.id), notice) {
            applyRemoveMessages(roomId, listOf(target.id), notice)
        }
    }

    fun revealMessage(roomId: Long, messageId: String) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return
        val trimmedId = messageId.trim()
        if (trimmedId.isEmpty() || trimmedId.startsWith("pending-")) return
        var canonicalId: String? = null
        var updatedForDb: Message? = null
        val current = messagesByRoom[roomId]
        if (current != null) {
            val matchIdx = findDuplicateMessageIndex(roomId, current, trimmedId)
            if (matchIdx >= 0) {
                val msg = current[matchIdx]
                canonicalId = msg.id
                if (msg.deleted && !msg.system && !msg.reveal && RecallInfoFormatter.hasPreservedContent(msg)) {
                    val revealed = msg.copy(reveal = true)
                    val nextList = ArrayList<Message>(current.size).apply {
                        addAll(current)
                        set(matchIdx, revealed)
                    }
                    messagesByRoom = messagesByRoom + (roomId to nextList)
                    updatedForDb = revealed
                }
            }
        }
        deferredIncomingByRoom[roomId]?.let { buf ->
            for (i in buf.indices) {
                val msg = buf[i]
                if (!MessageIdMatcher.isDuplicateMessageId(msg.id, trimmedId)) continue
                if (canonicalId == null) canonicalId = msg.id
                if (msg.deleted && !msg.system && !msg.reveal && RecallInfoFormatter.hasPreservedContent(msg)) {
                    val revealed = msg.copy(reveal = true)
                    buf[i] = revealed
                    if (updatedForDb == null) updatedForDb = revealed
                }
            }
        }
        liveTailCacheByRoom[roomId]?.let { tail ->
            var changed = false
            val nextTail = tail.map { msg ->
                if (!MessageIdMatcher.isDuplicateMessageId(msg.id, trimmedId)) {
                    msg
                } else {
                    if (canonicalId == null) canonicalId = msg.id
                    if (msg.deleted && !msg.system && !msg.reveal && RecallInfoFormatter.hasPreservedContent(msg)) {
                        changed = true
                        msg.copy(reveal = true).also { if (updatedForDb == null) updatedForDb = it }
                    } else {
                        msg
                    }
                }
            }
            if (changed) {
                liveTailCacheByRoom[roomId] = nextTail
            }
        }
        updatedForDb?.let { revealed ->
            persistRoomMessages(roomId, listOf(revealed))
        }
        canonicalId?.let { id ->
            bridgeClient.revealMessage(roomId, id)
        }
    }

    fun removeMessages(roomId: Long, messageIds: List<String>) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            val ids = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (ids.isEmpty()) return
            val idSet = ids.toHashSet()
            onMain {
                if (aiAssistantStreamingMessageId in idSet) {
                    stopAiAssistantGeneration()
                }
                val aid = aiAssistantProfile.assistantId
                aiAssistantMessages = aiAssistantMessages.filterNot { it.id in idSet }
                syncVirtualAiAssistantRoomAndMessages()
                persistAiAssistantLocalSnapshot()
                if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                    ioScope.launch { bridgeClient.deleteAiAssistantMessages(aid, ids, clearAll = false) }
                }
            }
            return
        }
        val normalizedIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (normalizedIds.isEmpty()) return
        val pendingIds = normalizedIds.filter { it.startsWith("pending-") }
        val serverIds = normalizedIds.filterNot { it.startsWith("pending-") }
        pendingIds.forEach { deletePendingMessage(roomId, it) }
        if (serverIds.isEmpty()) return

        applyRemoveMessages(roomId, serverIds)
        if (bridgeClient.isConnected) {
            ioScope.launch {
                val res = bridgeClient.removeMessages(roomId, serverIds)
                res.onFailure { err ->
                    onMain { emitToast(err.message ?: "删除消息失败") }
                }
            }
        }
    }

    internal fun applyRemoveMessages(
        roomId: Long,
        messageIds: List<String>,
        replacementMessage: Message? = null,
    ) {
        val targetIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targetIds.isEmpty()) return

        fun matchesAny(candidateId: String): Boolean =
            candidateId.isNotBlank() && targetIds.any { MessageIdMatcher.isDuplicateMessageId(candidateId, it) }

        val candidateRoomIds = if (roomId != 0L) {
            listOf(roomId)
        } else {
            (messagesByRoom.keys + deferredIncomingByRoom.keys + liveTailCacheByRoom.keys).distinct()
        }

        if (replacementMessage != null) {
            for (rid in candidateRoomIds) {
                val original = findFirstMatchingMessageInRoom(rid, targetIds)
                if (original != null) {
                    recordReEditableRecalledMessage(replacementMessage.id, original)
                    break
                }
            }
        }

        val removedByRoom = LinkedHashMap<Long, MutableSet<String>>()
        val nextMap = LinkedHashMap<Long, List<Message>>(messagesByRoom)
        var anyMapChanged = false
        var updatedRoomsList = rooms
        var roomsChanged = false
        var replacementTargetRoomId = if (roomId != 0L) roomId else 0L

        for (rid in candidateRoomIds) {
            val currentList = nextMap[rid]
            val removedIdsInRoom = removedByRoom.getOrPut(rid) { LinkedHashSet() }
            if (currentList != null) {
                val prevLast = currentList.lastOrNull()
                val kept = ArrayList<Message>(currentList.size)
                for (msg in currentList) {
                    if (matchesAny(msg.id)) {
                        removedIdsInRoom.add(msg.id)
                    } else {
                        kept.add(msg)
                    }
                }
                val isReplacementRoom = replacementMessage != null &&
                    ((roomId != 0L && rid == roomId) || (roomId == 0L && removedIdsInRoom.isNotEmpty()))
                val shouldInsertReplacement = isReplacementRoom &&
                    replacementMessage != null &&
                    (removedIdsInRoom.isNotEmpty() ||
                        (!windowStateFor(rid).hasMoreNewer && kept.none { it.id == replacementMessage.id }))
                if (removedIdsInRoom.isNotEmpty() || shouldInsertReplacement) {
                    if (isReplacementRoom && replacementTargetRoomId == 0L) {
                        replacementTargetRoomId = rid
                    }
                    val finalKept = if (shouldInsertReplacement && replacementMessage != null) {
                        MessageWindowReducer.sortAndDedupe(kept + replacementMessage)
                    } else {
                        kept
                    }
                    anyMapChanged = true
                    nextMap[rid] = finalKept
                    if (prevLast != null && prevLast.id in removedIdsInRoom && !windowStateFor(rid).hasMoreNewer) {
                        val roomIdx = if (!roomsChanged) {
                            roomIndexOf(rid)
                        } else {
                            updatedRoomsList.indexOfFirst { it.roomId == rid }
                        }
                        if (roomIdx >= 0) {
                            val currentRoom = updatedRoomsList[roomIdx]
                            val nextLast = finalKept.lastOrNull()
                            val nextSummary = buildLastMessageFromMessage(nextLast)
                            updatedRoomsList = updatedRoomsList.toMutableList().apply {
                                set(roomIdx, currentRoom.copy(lastMessage = nextSummary))
                            }
                            roomsChanged = true
                        }
                    }
                }
            }
            val hadRemovedInMain = removedIdsInRoom.isNotEmpty()
            deferredIncomingByRoom[rid]?.let { buf ->
                val beforeSize = buf.size
                buf.removeAll { msg ->
                    val hit = matchesAny(msg.id)
                    if (hit) removedIdsInRoom.add(msg.id)
                    hit
                }
                val removedInBuf = buf.size != beforeSize
                val isReplacementRoom = replacementMessage != null &&
                    ((roomId != 0L && rid == roomId) || (roomId == 0L && removedIdsInRoom.isNotEmpty()))
                if (removedInBuf && isReplacementRoom && !hadRemovedInMain &&
                    replacementMessage != null && buf.none { it.id == replacementMessage.id }
                ) {
                    buf.add(replacementMessage)
                    if (replacementTargetRoomId == 0L) replacementTargetRoomId = rid
                }
                if (buf.isEmpty()) {
                    deferredIncomingByRoom.remove(rid)
                }
            }
            liveTailCacheByRoom[rid]?.let { tail ->
                val filtered = tail.filterNot { msg ->
                    val hit = matchesAny(msg.id)
                    if (hit) removedIdsInRoom.add(msg.id)
                    hit
                }
                if (filtered.size != tail.size) {
                    val isReplacementRoom = replacementMessage != null &&
                        ((roomId != 0L && rid == roomId) || (roomId == 0L && removedIdsInRoom.isNotEmpty()))
                    liveTailCacheByRoom[rid] = if (isReplacementRoom && replacementMessage != null) {
                        if (replacementTargetRoomId == 0L) replacementTargetRoomId = rid
                        MessageWindowReducer.sortAndDedupe(filtered + replacementMessage)
                    } else {
                        filtered
                    }
                }
            }
        }

        if (anyMapChanged) {
            messagesByRoom = nextMap
        }
        val allRemovedIds = LinkedHashSet<String>(targetIds)
        removedByRoom.values.forEach { allRemovedIds.addAll(it) }
        pruneReEditableRecalledMessages(allRemovedIds)
        synchronized(pendingMessagePersistLock) {
            for (rid in candidateRoomIds) {
                val roomBuf = pendingMessagePersistByRoom[rid] ?: continue
                val idsForRoom = (removedByRoom[rid].orEmpty() + targetIds).distinct()
                val iter = roomBuf.entries.iterator()
                while (iter.hasNext()) {
                    val key = iter.next().key
                    if (idsForRoom.any { id -> MessageIdMatcher.isDuplicateMessageId(key, id) }) {
                        iter.remove()
                    }
                }
                if (roomBuf.isEmpty()) pendingMessagePersistByRoom.remove(rid)
            }
        }
        targetIds.forEach { targetId ->
            removeDeferredMentionById(targetId, if (roomId != 0L) roomId else null)
        }
        if (roomsChanged) {
            rooms = updatedRoomsList
            persistRooms(updatedRoomsList)
        }
        targetIds.forEach { targetId ->
            appContext?.let { BridgeNotificationManager.handleRecalledMessage(it, targetId, accountId) }
        }
        val cache = cacheStore
        if (cache != null) {
            val deletionMap = LinkedHashMap<Long, List<String>>()
            for (rid in candidateRoomIds) {
                val idsForRoom = (removedByRoom[rid].orEmpty() + targetIds).distinct()
                if (idsForRoom.isNotEmpty()) deletionMap[rid] = idsForRoom
            }
            if (deletionMap.isNotEmpty()) {
                val persistReplacementRoomId = replacementTargetRoomId
                ioScope.launch {
                    for ((rid, ids) in deletionMap) {
                        cache.deleteRoomMessages(rid, ids)
                    }
                    if (replacementMessage != null && persistReplacementRoomId != 0L) {
                        persistRoomMessages(persistReplacementRoomId, listOf(replacementMessage))
                    }
                }
            } else if (replacementMessage != null && replacementTargetRoomId != 0L) {
                persistRoomMessages(replacementTargetRoomId, listOf(replacementMessage))
            }
        }
    }

    private fun buildLastMessageFromMessage(message: Message?): LastMessage {
        if (message == null) return LastMessage()
        val preview = if (message.deleted) {
            "[已撤回的消息]"
        } else {
            val plain = MessageFormatter.toPlainPreviewText(message.content, message.code, message.isMarkdown).trim()
            if (plain.isNotEmpty()) {
                plain
            } else {
                val first = message.files.firstOrNull()
                when {
                    first?.isImage == true -> MessageFormatter.formatImageFilesPreview(message.files.filter { it.isImage })
                    first?.isVideo == true -> "[视频]"
                    first?.isAudio == true -> "[语音]"
                    first != null -> "[文件] ${first.name.orEmpty()}".trim()
                    else -> ""
                }
            }
        }
        return LastMessage(
            content = preview,
            timestamp = message.timestamp.take(5),
            username = when {
                message.system -> ""
                message.isSelf -> "您"
                else -> MessageFormatter.localizeLastMessageUsername(message.username)
            },
            userId = message.senderId.takeIf { it != 0L },
        )
    }

    fun repeatMessage(roomId: Long, message: Message): Boolean {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            emitToast("AI 助手会话暂不支持复读")
            return false
        }
        if (!BridgeJsonMapper.canRepeatMessage(message)) {
            emitToast("该消息暂不支持复读")
            return false
        }
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法复读消息")
            return false
        }
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val customSummary = prefsState.effectiveCustomMessageSummary
        val effectiveSrcRoomId = message.roomId.takeIf { it != 0L } ?: roomId
        val normalizedSourceFiles = message.files.map { f ->
            if (!f.isImage) {
                f
            } else {
                val isStickerFile = MessageVisualClassifier.isMessageFileSticker(
                    message,
                    f,
                    MediaCacheKey.forMessageFile(effectiveSrcRoomId, message.id, f),
                )
                if (isStickerFile && !f.isFace) {
                    f.copy(
                        isFace = true,
                        picSubType = f.picSubType?.takeIf { MessageVisualClassifier.isStickerPicSubType(it) }
                            ?: MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                    )
                } else {
                    f
                }
            }
        }
        val normalizedSourceMessage = if (normalizedSourceFiles != message.files) {
            message.copy(files = normalizedSourceFiles)
        } else {
            message
        }
        val pendingFiles = if (customSummary != null) {
            normalizedSourceFiles.map { f -> if (f.isImage) f.copy(summary = customSummary) else f }
        } else {
            normalizedSourceFiles
        }
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = message.content,
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = pendingFiles,
            replyTo = message.replyTo,
            code = message.code,
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Repeat(normalizedSourceMessage)
        val repeatHashPairs = normalizedSourceFiles.mapIndexedNotNull { idx, srcFile ->
            if (!srcFile.isImage) return@mapIndexedNotNull null
            val pendingFile = pendingFiles.getOrNull(idx) ?: return@mapIndexedNotNull null
            val srcKey = MediaCacheKey.forMessageFile(effectiveSrcRoomId, message.id, srcFile)
            val pendingKey = MediaCacheKey.forMessageFile(roomId, pendingId, pendingFile)
            MediaContentHashCache.alias(srcKey, srcFile.url, pendingKey, pendingFile.url)
            Triple(srcKey, srcFile.url, pendingKey to pendingFile.url)
        }
        appendOptimisticMessages(roomId, listOf(pendingMsg))

        val repeatJob = ioScope.launch(start = CoroutineStart.LAZY) {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val mgr = mediaCache
            if (mgr != null && repeatHashPairs.isNotEmpty()) {
                for ((srcKey, srcUrl, pendingTarget) in repeatHashPairs) {
                    mgr.ensureImageContentHashIndexed(srcKey, srcUrl)
                    MediaContentHashCache.alias(srcKey, srcUrl, pendingTarget.first, pendingTarget.second)
                }
            }
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val ok = sendPlusOneViaBridge(
                roomId = roomId,
                message = normalizedSourceMessage,
                imageSummary = prefsState.effectiveCustomMessageSummary,
                clientMsgId = pendingId,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onRejected = {
                    onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，复读发送失败")
                },
            )
            if (ok) {
                outgoingSendTracker.markDispatched(pendingId, attemptToken)
            }
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    return@onMain
                }
                if (ok) {
                    schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                } else {
                    outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    markPendingFailed(roomId, pendingId)
                    emitToast("复读发送失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, repeatJob)
        return true
    }

    fun togglePinRoom(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            updateAiAssistantProfile { it.copy(pinned = !it.pinned) }
            return
        }
        val current = roomById(roomId) ?: return
        val nextPin = !current.isPinned
        updateSingleRoom(roomId) { it.copy(index = if (nextPin) 1 else 0) }
        if (bridgeClient.isConnected) {
            bridgeClient.pinRoom(roomId, nextPin)
        }
    }

    fun markRoomRead(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            markAiAssistantReadUpToLatest(pushRemote = true)
            return
        }
        val existing = roomById(roomId) ?: return
        if (existing.unreadCount <= 0 && existing.mention == MentionType.NONE) return
        val changed = updateSingleRoom(roomId) { room ->
            if (room.unreadCount > 0 || room.mention != MentionType.NONE) {
                room.copy(unreadCount = 0, mention = MentionType.NONE, atMessageId = null)
            } else {
                room
            }
        }
        if (changed && bridgeClient.isConnected) {
            bridgeClient.clearRoomUnread(roomId)
        }
    }

    fun markRoomUnread(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) return
        var targetCount = 1
        updateSingleRoom(roomId) { room ->
            targetCount = maxOf(room.unreadCount, 1)
            room.copy(unreadCount = targetCount)
        }
        if (bridgeClient.isConnected) {
            bridgeClient.markRoomUnread(roomId, targetCount)
        }
    }

    fun setRoomPriority(roomId: Long, priority: Int) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            updateAiAssistantProfile { it.copy(muted = priority <= 2) }
            return
        }
        val clamped = priority.coerceIn(1, 5)
        updateSingleRoom(roomId) { it.copy(priority = clamped) }
        if (bridgeClient.isConnected) {
            bridgeClient.setRoomPriority(roomId, clamped)
        }
    }

    fun setRoomNotifyMode(roomId: Long, mode: RoomNotifyMode) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            updateAiAssistantProfile { it.copy(muted = mode.isMuted) }
            return
        }
        val normalized = mode.normalizeForRoom(roomId < 0L)
        val mappedPriority = normalized.toLegacyPriority(roomId < 0L)
        updateSingleRoom(roomId) { it.copy(notifyMode = normalized, priority = mappedPriority) }
        if (bridgeClient.isConnected) {
            bridgeClient.setRoomNotifyMode(roomId, normalized)
        }
    }

    fun syncNotificationSettings() {
        if (!bridgeClient.isConnected || isSyncingNotificationSettings) return
        isSyncingNotificationSettings = true
        ioScope.launch {
            val result = bridgeClient.syncNotificationSettings()
            onMain {
                isSyncingNotificationSettings = false
                result.onSuccess { syncResult ->
                    emitToast(syncResult.toSummaryToast())
                }.onFailure { err ->
                    emitToast(err.message ?: "同步 QQ 通知设置失败")
                }
            }
        }
    }

    fun refreshSystemRequests(showErrorToast: Boolean = false) {
        if (!bridgeClient.isConnected || isLoadingSystemRequests) return
        isLoadingSystemRequests = true
        ioScope.launch {
            val result = bridgeClient.fetchSystemRequests()
            onMain {
                isLoadingSystemRequests = false
                result.onSuccess { list ->
                    systemRequests = list
                }.onFailure { err ->
                    if (showErrorToast) emitToast(err.message ?: "获取验证消息失败")
                }
            }
        }
    }

    fun handleSystemRequest(request: SystemRequest, accept: Boolean) {
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法处理验证消息")
            return
        }
        if (request.flag in handlingSystemRequestFlags) return
        handlingSystemRequestFlags = handlingSystemRequestFlags + request.flag

        ioScope.launch {
            val ack = bridgeClient.handleSystemRequest(request.requestType, request.flag, accept)
            if (ack != null && !ack.ok) {
                onMain {
                    handlingSystemRequestFlags = handlingSystemRequestFlags - request.flag
                    val detail = ack.error?.takeIf { it.isNotBlank() }
                    emitToast(if (detail != null) "审批失败：$detail" else "审批失败，请前往官方 QQ 处理")
                }
                return@launch
            }

            delay(if (ack?.ok == true) 600L else 1_200L)
            val refreshRes = bridgeClient.fetchSystemRequests()
            onMain {
                handlingSystemRequestFlags = handlingSystemRequestFlags - request.flag
                refreshRes.onSuccess { freshList ->
                    systemRequests = freshList
                    if (freshList.any { it.flag == request.flag }) {
                        emitToast("审批未生效（可能触发 QQ 风控或已过滤，请前往官方 QQ 处理）")
                    } else {
                        emitToast(if (accept) "已同意申请" else "已拒绝申请")
                    }
                }.onFailure {
                    if (ack?.ok == true) {
                        systemRequests = systemRequests.filterNot { it.flag == request.flag }
                        emitToast(if (accept) "已同意申请" else "已拒绝申请")
                    } else {
                        emitToast("已提交处理，请稍后点刷新确认结果")
                    }
                }
            }
        }
    }

    fun setOnlineStatus(status: QqOnlineStatus) {
        currentOnlineStatus = status
        if (bridgeClient.isConnected) {
            bridgeClient.setOnlineStatus(status.code)
        }
        emitToast("已切换状态为「${status.label}」")
    }

    fun buildInitialUserProfile(target: UserProfileTarget): UserProfile {
        val selfUin = selfAccount?.uin ?: 0L
        val isSelf = selfUin > 0L && target.userId == selfUin
        val contactsById = resolveContactLookup().contactsById
        val contact = contactsById[target.userId]?.takeIf { !it.isGroup }
        val privateRoom = roomById(target.userId)?.takeIf { !it.isGroup }
        val sourceGroupId = target.sourceGroupId?.takeIf { it < 0L }
        val sourceGroupName = sourceGroupId?.let { gid ->
            roomById(gid)?.roomName ?: contactsById[gid]?.name
        }
        val groupMember = sourceGroupId?.let { gid ->
            val members = groupMembersByRoom[gid] ?: return@let null
            resolveGroupMembersLookup(gid, members).byUserId[target.userId]
        }
        val contactNick = contact?.let { BridgeJsonMapper.extractNicknameFromContact(it) }.orEmpty()
        val selfNick = if (isSelf) {
            selfProfile?.nickname?.takeIf { it.isNotBlank() } ?: selfAccount?.nick.orEmpty()
        } else {
            ""
        }
        val cleanHint = target.nameHint.trim()
        val nickname = groupMember?.nickname?.takeIf { it.isNotBlank() }
            ?: selfNick.ifBlank {
                contactNick.ifBlank {
                    if (contact?.remark.isNullOrBlank()) cleanHint else ""
                }
            }
        val remark = contact?.remark?.takeIf { it.isNotBlank() }
            ?: privateRoom?.roomName?.takeIf {
                it.isNotBlank() && it != nickname && it != target.userId.toString()
            }
            ?: ""
        val signature = if (isSelf) selfProfile?.signature.orEmpty() else ""
        val online = if (isSelf) selfAccount?.online else (privateRoom?.online ?: contact?.online)
        return UserProfile(
            userId = target.userId,
            nickname = nickname,
            remark = remark,
            card = groupMember?.card.orEmpty(),
            sex = groupMember?.sex.orEmpty(),
            age = groupMember?.age ?: 0,
            area = groupMember?.area.orEmpty(),
            signature = signature,
            level = groupMember?.level.orEmpty(),
            role = groupMember?.role ?: target.roleHint,
            title = groupMember?.title?.takeIf { it.isNotBlank() } ?: target.titleHint?.takeIf { it.isNotBlank() },
            joinTime = groupMember?.joinTime ?: 0L,
            lastSentTime = groupMember?.lastSentTime ?: 0L,
            shutupTime = groupMember?.shutupTime ?: 0L,
            online = online,
            isFriend = contact != null,
            isSelf = isSelf,
            sourceGroupId = sourceGroupId,
            sourceGroupName = sourceGroupName,
            isLoading = bridgeClient.isConnected,
        )
    }

    suspend fun loadUserProfileDetail(target: UserProfileTarget): UserProfile {
        val initial = buildInitialUserProfile(target)
        if (AiAssistantIds.isAiAssistantRoom(target.userId)) {
            return initial.copy(isLoading = false)
        }
        scheduleAvatarRefresh(listOf(target.userId))
        if (!bridgeClient.isConnected || target.userId <= 0L) {
            return initial.copy(isLoading = false)
        }
        val (userProfileDetail, friendDetail, memberDetail, selfDetail) = withContext(Dispatchers.IO) {
            coroutineScope {
                val userProfileDeferred = async {
                    runCatching { bridgeClient.fetchUserProfile(target.userId) }.getOrNull()
                }
                val friendDeferred = async {
                    runCatching { bridgeClient.fetchFriendProfile(target.userId) }.getOrNull()
                }
                val memberDeferred = async {
                    val gid = target.sourceGroupId?.takeIf { it < 0L }
                    if (gid != null) {
                        runCatching {
                            bridgeClient.fetchGroupMemberInfo(-gid, target.userId, noCache = true)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                val selfDeferred = async {
                    if (initial.isSelf) {
                        runCatching { bridgeClient.fetchSelfProfile().getOrNull() }.getOrNull()
                    } else {
                        null
                    }
                }
                listOf(
                    userProfileDeferred.await(),
                    friendDeferred.await(),
                    memberDeferred.await(),
                    selfDeferred.await(),
                )
            }
        }
        val typedUserProfile = userProfileDetail as? UserProfile
        val typedFriend = friendDetail as? UserProfile
        val typedMember = memberDetail as? GroupMember
        val typedSelf = selfDetail as? SelfProfile
        withContext(Dispatchers.Main) {
            val gid = target.sourceGroupId?.takeIf { it < 0L }
            if (typedMember != null && gid != null) {
                val existingList = groupMembersByRoom[gid].orEmpty()
                val idx = resolveGroupMembersLookup(gid, existingList).indexByUserId[typedMember.userId] ?: -1
                val updatedList = if (idx >= 0) {
                    existingList.toMutableList().apply { set(idx, typedMember) }
                } else {
                    existingList + typedMember
                }
                groupMembersByRoom = groupMembersByRoom + (gid to updatedList)
            }
            if (typedSelf != null) {
                selfProfile = typedSelf
                if (typedSelf.nickname.isNotBlank()) {
                    updateSelfNicknameIfChanged(typedSelf.nickname)
                }
            }
        }
        val combinedFriendOrProfile = when {
            typedUserProfile != null && typedFriend != null -> mergeUserProfile(
                base = typedFriend,
                friend = typedUserProfile,
                member = null,
                self = null,
            ).copy(
                isFriend = typedUserProfile.isFriend || typedFriend.isFriend,
                online = typedFriend.online ?: typedUserProfile.online,
            )
            else -> typedUserProfile ?: typedFriend
        }
        return mergeUserProfile(initial, combinedFriendOrProfile, typedMember, typedSelf).copy(isLoading = false)
    }

    fun buildInitialGroupProfile(roomId: Long, nameHint: String = ""): GroupProfile {
        val normalizedRoomId = if (roomId > 0L) -roomId else roomId
        val rawGroupId = kotlin.math.abs(normalizedRoomId)
        val room = roomById(normalizedRoomId)
        val contact = resolveContactLookup().contactsById[normalizedRoomId]
        val members = groupMembersByRoom[normalizedRoomId].orEmpty()
        val remark = contact?.remark?.takeIf { it.isNotBlank() }.orEmpty()
        val groupName = room?.roomName?.takeIf { it.isNotBlank() }
            ?: contact?.name?.takeIf { it.isNotBlank() }
            ?: nameHint.trim()
        val memberCount = maxOf(
            room?.memberCount ?: 0,
            contact?.memberCount ?: 0,
            groupMemberCounts[normalizedRoomId] ?: 0,
            members.size,
        )
        val ownerId = members.firstOrNull { it.role.equals("owner", ignoreCase = true) }?.userId ?: 0L
        return GroupProfile(
            roomId = normalizedRoomId,
            groupId = rawGroupId,
            groupName = groupName,
            remark = remark,
            memberCount = memberCount,
            ownerId = ownerId,
            isLoading = bridgeClient.isConnected,
        )
    }

    suspend fun loadGroupProfileDetail(roomId: Long, nameHint: String = ""): GroupProfile {
        val initial = buildInitialGroupProfile(roomId, nameHint)
        scheduleAvatarRefresh(listOf(initial.roomId))
        if (!bridgeClient.isConnected || initial.groupId <= 0L) {
            return initial.copy(isLoading = false)
        }
        loadGroupMembersIfNeeded(initial.roomId)
        val remote = withContext(Dispatchers.IO) {
            runCatching { bridgeClient.fetchGroupProfile(initial.groupId) }.getOrNull()
        }
        val merged = GroupProfile(
            roomId = initial.roomId,
            groupId = initial.groupId,
            groupName = remote?.groupName?.takeIf { it.isNotBlank() } ?: initial.groupName,
            remark = remote?.remark?.takeIf { it.isNotBlank() } ?: initial.remark,
            memberCount = maxOf(remote?.memberCount ?: 0, initial.memberCount),
            maxMemberCount = maxOf(remote?.maxMemberCount ?: 0, initial.maxMemberCount),
            activeMemberCount = maxOf(remote?.activeMemberCount ?: 0, initial.activeMemberCount),
            ownerId = remote?.ownerId?.takeIf { it > 0L } ?: initial.ownerId,
            grade = remote?.grade?.takeIf { it > 0 } ?: initial.grade,
            createTime = remote?.createTime?.takeIf { it > 0L } ?: initial.createTime,
            shutupTimeWhole = remote?.shutupTimeWhole ?: initial.shutupTimeWhole,
            shutupTimeMe = remote?.shutupTimeMe ?: initial.shutupTimeMe,
            isLoading = false,
        )
        onMain {
            if (merged.memberCount > 0) {
                groupMemberCounts[initial.roomId] = merged.memberCount
            }
        }
        return merged
    }

    fun loadSelfProfile() {
        val connected = sessionState as? BridgeSessionState.Connected ?: return
        if (!bridgeClient.isConnected || isLoadingSelfProfile) return
        isLoadingSelfProfile = true
        ioScope.launch {
            val res = bridgeClient.fetchSelfProfile()
            onMain {
                isLoadingSelfProfile = false
                res.onSuccess { profile ->
                    selfProfile = profile
                    if (profile.nickname.isNotBlank()) {
                        updateSelfNicknameIfChanged(profile.nickname)
                    }
                }.onFailure { err ->
                    if (selfProfile == null) {
                        selfProfile = SelfProfile(
                            uin = connected.account.uin,
                            nickname = connected.account.nick,
                            signature = "",
                        )
                    }
                    emitToast(err.message ?: "获取个人资料失败")
                }
            }
        }
    }

    fun updateSelfProfile(
        nickname: String,
        signature: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        val connected = sessionState as? BridgeSessionState.Connected
        if (connected == null || !bridgeClient.isConnected) {
            emitToast("Bifröst 未连接")
            onDone(false)
            return
        }
        val cleanNick = nickname.trim()
        if (cleanNick.isEmpty()) {
            emitToast("昵称不能为空")
            onDone(false)
            return
        }
        if (isUpdatingSelfProfile) return

        val prevNick = (selfProfile?.nickname ?: connected.account.nick).trim()
        val prevSig = selfProfile?.signature ?: ""
        val nickChanged = cleanNick != prevNick
        val sigChanged = signature != prevSig
        if (!nickChanged && !sigChanged) {
            onDone(true)
            return
        }

        isUpdatingSelfProfile = true
        ioScope.launch {
            var nickOk = true
            var sigOk = true
            var errorMsg: String? = null

            if (nickChanged) {
                val r = bridgeClient.setSelfNickname(cleanNick)
                r.onFailure { err ->
                    nickOk = false
                    errorMsg = err.message ?: "修改昵称失败"
                }
            }
            if (sigChanged) {
                val r = bridgeClient.setSelfSignature(signature)
                r.onFailure { err ->
                    sigOk = false
                    if (errorMsg == null) errorMsg = err.message ?: "修改个性签名失败"
                }
            }

            onMain {
                isUpdatingSelfProfile = false
                val nextNick = if (nickOk) cleanNick else prevNick
                val nextSig = if (sigOk) signature else prevSig
                selfProfile = SelfProfile(
                    uin = connected.account.uin,
                    nickname = nextNick,
                    signature = nextSig,
                )
                if (nickOk && nickChanged) {
                    updateSelfNicknameIfChanged(cleanNick)
                }
                val allOk = nickOk && sigOk
                if (allOk) {
                    emitToast("个人资料已更新")
                } else {
                    emitToast(errorMsg ?: "个人资料更新失败")
                }
                onDone(allOk)
            }
        }
    }

    fun updateSelfAvatarBytes(
        bytes: ByteArray,
        onDone: (Boolean) -> Unit = {},
    ) {
        val connected = sessionState as? BridgeSessionState.Connected
        if (connected == null || !bridgeClient.isConnected) {
            emitToast("Bifröst 未连接")
            onDone(false)
            return
        }
        if (bytes.isEmpty()) {
            emitToast("头像图片为空")
            onDone(false)
            return
        }
        if (isUpdatingSelfAvatar) return

        val selfUin = connected.account.uin
        isUpdatingSelfAvatar = true
        ioScope.launch {
            uploadAndApplySelfAvatar(selfUin, bytes, onDone)
        }
    }

    fun updateSelfAvatar(
        context: Context,
        uri: Uri,
        onDone: (Boolean) -> Unit = {},
    ) {
        val connected = sessionState as? BridgeSessionState.Connected
        if (connected == null || !bridgeClient.isConnected) {
            emitToast("Bifröst 未连接")
            onDone(false)
            return
        }
        if (isUpdatingSelfAvatar) return

        val selfUin = connected.account.uin
        isUpdatingSelfAvatar = true
        ioScope.launch {
            val prepared = OutgoingImageOptimizer.prepareAvatarImage(context, uri)
            val bytes = prepared.getOrElse { err ->
                onMain {
                    isUpdatingSelfAvatar = false
                    emitToast(err.message ?: "读取头像图片失败")
                    onDone(false)
                }
                return@launch
            }
            uploadAndApplySelfAvatar(selfUin, bytes, onDone)
        }
    }

    private suspend fun uploadAndApplySelfAvatar(
        selfUin: Long,
        bytes: ByteArray,
        onDone: (Boolean) -> Unit,
    ) {
        val res = bridgeClient.setSelfAvatar("avatar.jpg", bytes)
        if (res.isSuccess) {
            val avatarUrl = buildQqAvatarUrl(selfUin)
            mediaCache?.saveAvatarBytes(selfUin, avatarUrl, bytes)
            BridgeNotificationManager.evictAvatar(avatarUrl)
            onMain {
                isUpdatingSelfAvatar = false
                AvatarRefreshState.bump(selfUin)
                emitToast("头像已更新")
                onDone(true)
            }
        } else {
            val errMsg = res.exceptionOrNull()?.message ?: "设置头像失败"
            onMain {
                isUpdatingSelfAvatar = false
                emitToast(errMsg)
                onDone(false)
            }
        }
    }

    fun createChatGroup(
        name: String,
        includeAllPersonal: Boolean = false,
        roomIds: List<Long> = emptyList(),
    ): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) {
            emitToast("分组名称不能为空")
            return false
        }
        if (chatGroups.any { it.name == clean }) {
            emitToast("已存在同名分组「$clean」")
            return false
        }
        val group = ChatGroup(
            name = clean,
            index = chatGroups.size,
            rooms = roomIds.distinct(),
            includeAllPersonal = includeAllPersonal,
        )
        val updated = chatGroups + group
        chatGroups = updated
        persistChatGroups(updated)
        if (bridgeClient.isConnected) {
            bridgeClient.addChatGroup(group)
        }
        emitToast("已创建分组「$clean」")
        return true
    }

    fun updateChatGroup(
        originalName: String,
        newName: String,
        includeAllPersonal: Boolean,
        roomIds: List<Long>,
    ): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) {
            emitToast("分组名称不能为空")
            return false
        }
        val target = chatGroups.firstOrNull { it.name == originalName } ?: return false
        if (clean != originalName && chatGroups.any { it.name == clean }) {
            emitToast("已存在同名分组「$clean」")
            return false
        }
        val updatedGroup = target.copy(
            name = clean,
            rooms = roomIds.distinct(),
            includeAllPersonal = includeAllPersonal,
        )
        val updatedList = chatGroups.map { if (it.name == originalName) updatedGroup else it }
        chatGroups = updatedList
        if (selectedFilter == originalName) {
            selectedFilter = clean
        }
        persistChatGroups(updatedList)
        if (bridgeClient.isConnected) {
            bridgeClient.updateChatGroup(originalName, updatedGroup)
        }
        return true
    }

    fun toggleRoomInChatGroup(groupName: String, roomId: Long) {
        val group = chatGroups.firstOrNull { it.name == groupName } ?: return
        val nextRooms = if (roomId in group.rooms) {
            group.rooms.filterNot { it == roomId }
        } else {
            group.rooms + roomId
        }
        updateChatGroup(
            originalName = group.name,
            newName = group.name,
            includeAllPersonal = group.includeAllPersonal,
            roomIds = nextRooms,
        )
    }

    fun deleteChatGroup(name: String) {
        val updatedList = chatGroups.filterNot { it.name == name }
        chatGroups = updatedList
        if (selectedFilter == name) {
            selectedFilter = "全部"
        }
        persistChatGroups(updatedList)
        if (bridgeClient.isConnected) {
            bridgeClient.removeChatGroup(name)
        }
        emitToast("已删除分组「$name」")
    }

    fun setThemeMode(mode: ThemeMode) = updatePrefs { it.copy(themeMode = mode) }
    fun setColorSource(source: ColorSource) = updatePrefs { it.copy(colorSource = source) }
    fun setSeedColor(seed: Int) = updatePrefs { it.copy(seedColor = seed, colorSource = ColorSource.CUSTOM) }
    fun setLiquidGlassEnabled(enabled: Boolean) = updatePrefs { it.copy(liquidGlassEnabled = enabled) }
    fun setDropletAnimationEnabled(enabled: Boolean) = updatePrefs { it.copy(dropletAnimationEnabled = enabled) }
    fun setNotificationMode(mode: NotificationMode) = updatePrefs { it.copy(notificationMode = mode) }
    fun setNotifyPriority(priority: Int) = updatePrefs { it.copy(notifyPriority = priority.coerceIn(1, 5)) }
    fun setDisableAtAll(disabled: Boolean) = updatePrefs { it.copy(disableAtAll = disabled) }
    fun setIncludeMutedInUnread(enabled: Boolean) = updatePrefs { it.copy(includeMutedInUnread = enabled) }
    fun setRemoveGroupEmotes(enabled: Boolean) = updatePrefs { it.copy(removeGroupEmotes = enabled) }
    fun setShowSelfAvatarInChat(enabled: Boolean) = updatePrefs { it.copy(showSelfAvatarInChat = enabled) }
    fun setShowMessageSeconds(enabled: Boolean) = updatePrefs { it.copy(showMessageSeconds = enabled) }
    fun setComposerPlaceholder(text: String) = updatePrefs {
        it.copy(
            composerPlaceholder = text
                .replace("\r", "")
                .replace("\n", "")
                .take(MAX_COMPOSER_PLACEHOLDER_LENGTH),
        )
    }
    fun setPanguEnabled(enabled: Boolean) = updatePrefs { it.copy(panguEnabled = enabled) }
    fun setAnimatedEmojiEnabled(enabled: Boolean) = updatePrefs { it.copy(animatedEmojiEnabled = enabled) }
    fun setCustomMessageSummaryEnabled(enabled: Boolean) = updatePrefs {
        it.copy(customMessageSummaryEnabled = enabled)
    }
    fun setCustomMessageSummary(text: String) = updatePrefs {
        it.copy(customMessageSummary = BridgeJsonMapper.sanitizeCustomMessageSummary(text))
    }
    fun setUseHikariaMainTitle(enabled: Boolean) = updatePrefs {
        it.copy(useHikariaMainTitle = enabled)
    }
    fun addBlockedWord(rawWord: String): Boolean {
        val clean = rawWord.replace("\r", "").replace("\n", "").trim()
        if (clean.isEmpty()) return false
        var added = false
        updatePrefs { current ->
            val next = MessageTextPostProcessor.normalizeBlockedWords(current.blockedWords + clean)
            added = next.size > current.blockedWords.size
            if (added) current.copy(blockedWords = next) else current
        }
        return added
    }
    fun removeBlockedWord(word: String) = updatePrefs { current ->
        current.copy(blockedWords = current.blockedWords.filterNot { it.equals(word, ignoreCase = true) })
    }
    fun clearBlockedWords() = updatePrefs { it.copy(blockedWords = emptyList()) }
    fun setBlockedWords(words: List<String>) = updatePrefs {
        it.copy(blockedWords = MessageTextPostProcessor.normalizeBlockedWords(words))
    }
    fun setAntiRecallEnabled(enabled: Boolean) = updatePrefs { it.copy(antiRecallEnabled = enabled) }
    fun setQuoteEnabled(enabled: Boolean) = updatePrefs { it.copy(quoteEnabled = enabled) }
    fun setAutoCheckUpdates(enabled: Boolean) = updatePrefs { it.copy(autoCheckUpdates = enabled) }
    fun setAiConfig(config: AiConfig) {
        val clean = config.sanitized()
        updatePrefs { it.copy(aiConfig = clean) }
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch {
                bridgeClient.saveBridgeAiConfig(clean).onFailure { err ->
                    onMain { emitToast("同步 AI 配置到 Bifröst 失败：${err.message ?: "未知错误"}") }
                }
            }
        }
    }

    suspend fun testAiModelConfig(config: im.yunluo7.hikaria.ai.AiModelConfig): im.yunluo7.hikaria.ai.AiConnectionTestResult =
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            bridgeClient.testBridgeAiModelConfig(config)
        } else {
            aiChatClient.testConnection(config)
        }

    suspend fun fetchAiModelList(config: im.yunluo7.hikaria.ai.AiModelConfig): Result<List<String>> =
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            bridgeClient.fetchBridgeAiModels(config)
        } else {
            aiChatClient.fetchAvailableModels(config)
        }

    suspend fun testAiWebSearch(
        webSearch: im.yunluo7.hikaria.ai.AiWebSearchConfig,
        query: String = "",
    ): im.yunluo7.hikaria.ai.AiWebSearchTestResult =
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            bridgeClient.testBridgeAiWebSearch(webSearch, query)
        } else {
            im.yunluo7.hikaria.ai.AiWebSearchTestResult(
                ok = false,
                message = "请先连接 Bifröst 服务端后再测试联网搜索",
            )
        }

    private val aiChatClientLazy = lazy { AiChatClient() }
    val aiChatClient: AiChatClient
        get() = aiChatClientLazy.value
    private val aiAssistantAgent: AiAssistantAgent by lazy { AiAssistantAgent(aiChatClient) }
    private val aiBriefingEngine: AiBriefingEngine by lazy { AiBriefingEngine(aiChatClient) }

    internal fun isAiChatClientInitializedForTest(): Boolean = aiChatClientLazy.isInitialized()

    var aiBriefingRunningTaskIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var aiBriefingProgressByTaskId by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private val aiBriefingDeviceId: String by lazy { "android-${accountId.take(12)}" }
    @Volatile
    private var aiBriefingSchedulerStarted: Boolean = false

    var supportsBridgeAiAssistantSync by mutableStateOf(false)
        private set
    var supportsBridgeAiRuntime by mutableStateOf(false)
        private set
    var supportsBridgeAiWorkspace by mutableStateOf(false)
        private set
    var aiWorkspaceSummary by mutableStateOf<AiWorkspaceSummary?>(null)
        private set
    var aiWorkspaceLoading by mutableStateOf(false)
        private set
    var aiWorkspaceUploadingCount by mutableIntStateOf(0)
        private set
    var supportsBridgeAiWorkspaceTerminal by mutableStateOf(false)
        private set
    var aiWorkspaceTerminalState by mutableStateOf<AiTerminalState?>(null)
        private set
    var aiWorkspaceTerminalLoading by mutableStateOf(false)
        private set
    private var activeServerAiSearchId: String? = null
    var aiAssistantProfile by mutableStateOf(AiAssistantProfile())
        private set
    var aiAssistantMessages by mutableStateOf<List<AiAssistantMessage>>(emptyList())
        private set
    var aiAssistantMessagesById by mutableStateOf<Map<String, AiAssistantMessage>>(emptyMap())
        private set
    var aiBriefingTasks by mutableStateOf<List<AiBriefingTask>>(emptyList())
        private set
    var aiAssistantGenerating by mutableStateOf(false)
        private set
    var aiAssistantStreamingMessageId by mutableStateOf<String?>(null)
        private set
    var aiAssistantActiveToolTraces by mutableStateOf<List<AiToolTraceItem>>(emptyList())
        private set
    var aiAssistantStatusHint by mutableStateOf("")
        private set
    var aiAssistantQueuedMessages by mutableStateOf<List<AiPendingFollowUp>>(emptyList())
        private set
    var aiAssistantPendingSteerMessages by mutableStateOf<List<AiPendingFollowUp>>(emptyList())
        private set
    private val aiAssistantSteerQueueLock = Any()
    private val aiAssistantSteerInbox = ArrayDeque<AiPendingFollowUp>()
    @Volatile
    private var aiAssistantExecutingTools: Boolean = false
    private var aiAssistantRevision: Long = 0L
    private var aiAssistantGenSeq: Long = 0L
    private var aiAssistantGenerationJob: Job? = null

    fun setAiAssistantFollowUpMode(mode: AiFollowUpMode) {
        updateAiAssistantProfile(pushRemote = true) { it.copy(followUpMode = mode) }
    }

    fun setAiAssistantDisplayStyle(style: AiAssistantDisplayStyle) {
        updateAiAssistantProfile(pushRemote = true) { it.copy(displayStyle = style) }
    }

    fun removeQueuedAiAssistantMessage(id: String) {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.performAiAssistantQueueAction("remove", id) }
            return
        }
        onMain {
            aiAssistantQueuedMessages = aiAssistantQueuedMessages.filterNot { it.id == id }
        }
    }

    fun clearQueuedAiAssistantMessages() {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.performAiAssistantQueueAction("clear") }
            return
        }
        onMain {
            aiAssistantQueuedMessages = emptyList()
        }
    }

    fun promoteQueuedAiAssistantMessageToSteer(id: String) {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.performAiAssistantQueueAction("promote_steer", id) }
            return
        }
        onMain {
            val target = aiAssistantQueuedMessages.firstOrNull { it.id == id } ?: return@onMain
            aiAssistantQueuedMessages = aiAssistantQueuedMessages.filterNot { it.id == id }
            steerAiAssistantNow(target.text, target.images)
        }
    }

    fun sendNextQueuedAiAssistantMessageNow() {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.performAiAssistantQueueAction("send_next") }
            return
        }
        onMain {
            if (aiAssistantGenerating) return@onMain
            val next = aiAssistantQueuedMessages.firstOrNull() ?: return@onMain
            aiAssistantQueuedMessages = aiAssistantQueuedMessages.drop(1)
            dispatchAiAssistantTurn(next.text, next.images)
        }
    }

    private fun syncBridgeAiRuntimeOnConnect() {
        if (!bridgeClient.isConnected || !supportsBridgeAiRuntime) return
        ioScope.launch {
            bridgeClient.fetchBridgeAiConfig().onSuccess { remoteCfg ->
                onMain {
                    val localCfg = prefsState.aiConfig.sanitized()
                    if (remoteCfg.isConfigured || remoteCfg.hasAnyConfiguredProvider) {
                        if (remoteCfg != localCfg) {
                            updatePrefs { it.copy(aiConfig = remoteCfg) }
                        }
                    } else if (localCfg.isConfigured || localCfg.hasAnyConfiguredProvider) {
                        ioScope.launch { bridgeClient.saveBridgeAiConfig(localCfg) }
                    }
                }
            }
            bridgeClient.fetchAiAssistantRuntimeState().onSuccess { st ->
                onMain { applyServerAiAssistantRuntimeState(st) }
            }
            bridgeClient.fetchBridgeAiSummaryStates().onSuccess { list ->
                onMain {
                    list.forEach { applyServerAiSummaryState(it, isInitialPull = true) }
                }
            }
            bridgeClient.fetchBridgeAiForwardSummaryStates().onSuccess { list ->
                onMain {
                    list.forEach { applyServerAiForwardSummaryState(it, isInitialPull = true) }
                }
            }
        }
    }

    private fun applyServerAiAssistantRuntimeState(state: AiAssistantRuntimeStateSnapshot) {
        aiAssistantGenerating = state.generating
        aiAssistantStreamingMessageId = state.streamingMessageId
        aiAssistantStatusHint = state.statusHint
        aiAssistantActiveToolTraces = state.toolTraces
        aiAssistantQueuedMessages = state.queuedMessages
        aiAssistantPendingSteerMessages = state.pendingSteerMessages
        aiBriefingRunningTaskIds = state.runningBriefingTaskIds
        aiBriefingProgressByTaskId = state.briefingProgressByTaskId

        val streamId = state.streamingMessageId
        if (state.generating && !streamId.isNullOrBlank()) {
            val existing = aiAssistantMessages.firstOrNull { it.id == streamId }
            val createdAt = state.streamingCreatedAt.takeIf { it > 0L }
                ?: existing?.createdAt
                ?: System.currentTimeMillis()
            val streamingMsg = (existing ?: AiAssistantMessage(
                id = streamId,
                assistantId = aiAssistantProfile.assistantId,
                role = AiAssistantMessageRole.ASSISTANT,
                content = "",
                modelLabel = state.streamingModelLabel,
                createdAt = createdAt,
                updatedAt = createdAt,
            )).copy(
                content = state.streamingContent,
                toolTraces = state.toolTraces,
                modelLabel = state.streamingModelLabel.ifBlank { existing?.modelLabel.orEmpty() },
                createdAt = createdAt,
                updatedAt = createdAt,
                isStreaming = true,
            )
            val withoutStale = aiAssistantMessages.filterNot { it.id == streamId || it.isStreaming }
            aiAssistantMessages = (withoutStale + streamingMsg)
                .sortedWith(compareBy<AiAssistantMessage> { it.createdAt }.thenBy { it.id })
            syncVirtualAiAssistantRoomAndMessages()
        } else if (!state.generating && aiAssistantMessages.any { it.isStreaming }) {
            var hadUnfinalizedNonEmpty = false
            aiAssistantMessages = aiAssistantMessages.mapNotNull { msg ->
                if (!msg.isStreaming) {
                    msg
                } else if (msg.content.isNotBlank() || msg.toolTraces.isNotEmpty()) {
                    hadUnfinalizedNonEmpty = true
                    msg.copy(isStreaming = false)
                } else {
                    null
                }
            }
            syncVirtualAiAssistantRoomAndMessages()
            if (hadUnfinalizedNonEmpty) {
                pullAiAssistantSyncSnapshot()
            }
        }
    }

    private fun handleServerAiAssistantNotification(notification: AiAssistantRuntimeNotification) {
        val virtualRoom = roomById(notification.roomId) ?: roomById(aiAssistantProfile.roomId)
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val viewingAi = selectedRoomId == aiAssistantProfile.roomId
        val syntheticMsg = Message(
            id = notification.messageId.ifBlank { "ai_notif_${notification.createdAt}" },
            roomId = aiAssistantProfile.roomId,
            senderId = aiAssistantProfile.roomId,
            username = notification.title.ifBlank { aiAssistantProfile.name },
            content = notification.preview.ifBlank { "收到 AI 助手新消息" },
            timestamp = "",
            time = notification.createdAt,
        )
        appContext?.let { ctx ->
            BridgeNotificationManager.notifyIncomingMessage(
                context = ctx,
                room = virtualRoom,
                message = syntheticMsg,
                prefs = prefsState,
                isForegroundViewingRoom = viewingAi && appForegroundState,
                messageMention = MentionType.NONE,
                effectivePriority = if (aiAssistantProfile.muted) 1 else 5,
                effectiveNotifyMode = if (aiAssistantProfile.muted) RoomNotifyMode.RECEIVE_NO_NOTIFY else RoomNotifyMode.NOTIFY,
                isAppForeground = appForegroundState,
                notificationMode = effectiveNotificationMode,
                selfUin = selfAccount?.uin ?: 0L,
                accountId = accountId,
            )
        }
        if (!viewingAi && appForegroundState && notification.preview.isNotBlank()) {
            emitToast("✦ ${notification.preview}")
        }
    }

    private fun applyServerAiSummaryState(serverState: AiSummaryRoomState, isInitialPull: Boolean = false) {
        val roomId = serverState.roomId
        val prev = aiSummaryStatesByRoom[roomId]
        val isBackground = roomId !in openAiSummaryDialogRooms
        val justFinished = !isInitialPull &&
            (prev?.isRunning == true) &&
            (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        val nextUnseen = when {
            !isBackground -> false
            justFinished -> true
            else -> prev?.hasUnseenCompletion == true && (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        }
        val nextNotice = when {
            !isBackground -> false
            justFinished -> true
            else -> prev?.hasRoomListNotice == true && (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        }
        val resolvedRoomName = serverState.roomName.ifBlank { prev?.roomName ?: roomById(roomId)?.roomName.orEmpty() }
        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
            roomId to serverState.copy(
                roomName = resolvedRoomName,
                hasUnseenCompletion = nextUnseen,
                hasRoomListNotice = nextNotice,
            )
            )
        if (justFinished && isBackground) {
            if (serverState.phase == AiSummaryTaskPhase.COMPLETED) {
                emitToast("「$resolvedRoomName」消息总结已完成")
            } else if (!serverState.errorMessage.isNullOrBlank()) {
                emitToast("「$resolvedRoomName」${serverState.errorMessage}")
            }
        }
    }

    private fun applyServerAiForwardSummaryState(
        serverState: AiForwardSummaryState,
        isInitialPull: Boolean = false,
    ) {
        val key = serverState.summaryKey
        val prev = aiForwardSummaryStatesByKey[key]
        val isBackground = key !in openAiForwardSummaryKeys
        val justFinished = !isInitialPull &&
            (prev?.isRunning == true) &&
            (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        val nextUnseen = when {
            !isBackground -> false
            justFinished -> true
            else -> prev?.hasUnseenCompletion == true &&
                (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        }
        val nextNotice = when {
            !isBackground -> false
            justFinished -> true
            else -> prev?.hasRoomListNotice == true &&
                (serverState.phase == AiSummaryTaskPhase.COMPLETED || serverState.phase == AiSummaryTaskPhase.FAILED)
        }
        val resolvedTitle = serverState.title.ifBlank { prev?.title ?: "聊天记录" }
        aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
            key to serverState.copy(
                title = resolvedTitle,
                hasUnseenCompletion = nextUnseen,
                hasRoomListNotice = nextNotice,
            )
            )
        if (justFinished && isBackground) {
            if (serverState.phase == AiSummaryTaskPhase.COMPLETED) {
                emitToast("「$resolvedTitle」合并转发总结已完成")
            } else if (!serverState.errorMessage.isNullOrBlank()) {
                emitToast("「$resolvedTitle」${serverState.errorMessage}")
            }
        }
    }

    private fun applyServerAiSearchProgress(progress: AiServerSearchProgress) {
        if (progress.searchId != activeServerAiSearchId) return
        aiChatSearchState = aiChatSearchState.copy(
            query = progress.query.ifBlank { aiChatSearchState.query },
            phase = progress.phase,
            statusDetail = progress.statusDetail,
            intent = progress.intent.ifBlank { aiChatSearchState.intent },
            keywords = if (progress.keywords.isNotEmpty()) progress.keywords else aiChatSearchState.keywords,
            candidateClusterCount = if (progress.candidateClusterCount > 0 || progress.phase == AiChatSearchPhase.COMPLETED) {
                progress.candidateClusterCount
            } else {
                aiChatSearchState.candidateClusterCount
            },
            totalHitCount = if (progress.totalHitCount > 0 || progress.phase == AiChatSearchPhase.COMPLETED) {
                progress.totalHitCount
            } else {
                aiChatSearchState.totalHitCount
            },
            searchSourceLabel = progress.searchSourceLabel.ifBlank { aiChatSearchState.searchSourceLabel },
            summary = if (progress.summary.isNotBlank() || progress.phase == AiChatSearchPhase.COMPLETED) {
                progress.summary
            } else {
                aiChatSearchState.summary
            },
            matches = if (progress.matches.isNotEmpty() || progress.phase == AiChatSearchPhase.COMPLETED) {
                progress.matches
            } else {
                aiChatSearchState.matches
            },
            errorMessage = progress.errorMessage,
        )
    }

    fun aiAssistantMessageById(id: String): AiAssistantMessage? = aiAssistantMessagesById[id]

    private fun latestCompletedAiAssistantMessageTime(): Long =
        aiAssistantMessages.asSequence()
            .filter { !it.deleted && !it.isStreaming }
            .maxOfOrNull { it.createdAt }
            ?: 0L

    private fun markAiAssistantReadUpToLatest(pushRemote: Boolean = true) {
        val latestTs = latestCompletedAiAssistantMessageTime()
        if (latestTs > aiAssistantProfile.lastReadTime) {
            updateAiAssistantProfile(pushRemote = pushRemote) {
                it.copy(lastReadTime = maxOf(it.lastReadTime, latestTs))
            }
        } else {
            syncVirtualAiAssistantRoomAndMessages()
        }
    }

    fun aiAssistantUnreadCount(): Int {
        val profile = aiAssistantProfile
        if (!profile.enabled) return 0
        if (selectedRoomId == profile.roomId) return 0
        return aiAssistantMessages.count {
            !it.deleted &&
                !it.isStreaming &&
                it.role != AiAssistantMessageRole.USER &&
                it.role != AiAssistantMessageRole.DIVIDER &&
                it.createdAt > profile.lastReadTime
        }
    }

    fun setAiAssistantEnabled(enabled: Boolean) {
        updateAiAssistantProfile(pushRemote = true) { it.copy(enabled = enabled) }
    }

    fun openAiAssistantRoom() {
        onMain {
            if (!aiAssistantProfile.enabled) {
                updateAiAssistantProfile { it.copy(enabled = true) }
            }
            openRoom(aiAssistantProfile.roomId)
        }
    }

    fun handleAiJumpUrl(url: String): Boolean {
        val parsed = AiAssistantIds.parseJumpUrl(url) ?: return false
        openRoomAndJumpToMessage(parsed.first, parsed.second)
        return true
    }

    private fun mergeVirtualAiAssistantRoom(sourceRooms: List<Room>): List<Room> {
        val withoutVirtual = sourceRooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) }
        val profile = aiAssistantProfile
        if (!profile.enabled) return withoutVirtual
        val activeMsgs = aiAssistantMessages.filter { !it.deleted }
        val latest = activeMsgs.lastOrNull()
        val unread = if (selectedRoomId == profile.roomId) {
            0
        } else {
            activeMsgs.count {
                !it.isStreaming &&
                    it.role != AiAssistantMessageRole.USER &&
                    it.role != AiAssistantMessageRole.DIVIDER &&
                    it.createdAt > profile.lastReadTime
            }
        }
        val virtualRoom = profile.toVirtualRoom(latestMessage = latest, unreadCount = unread)
        return listOf(virtualRoom) + withoutVirtual
    }

    internal var aiImageCacheDirForTest: File? = null
    private val aiImageIoDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val aiHistoryEpoch = AtomicLong(0L)
    private val aiImageOffloadJob = AtomicReference<Job?>(null)
    private val aiImageOffloadRunning = AtomicBoolean(false)
    private val aiImageOffloadPending = AtomicBoolean(false)

    private fun resolveAiImageCacheDir(): File? =
        aiImageCacheDirForTest ?: appContext?.let { File(File(it.cacheDir, "ai_assistant_images"), accountId) }

    private fun computeKeepInMemoryAiImageTurnIds(messages: List<AiAssistantMessage>): Set<String> {
        val kept = HashSet<String>(AI_ASSISTANT_IN_MEMORY_IMAGE_TURN_LIMIT * 2)
        for (i in messages.lastIndex downTo 0) {
            val msg = messages[i]
            if (msg.deleted || msg.imagePreviews.isEmpty()) continue
            kept.add(msg.id)
            if (kept.size >= AI_ASSISTANT_IN_MEMORY_IMAGE_TURN_LIMIT) break
        }
        return kept
    }

    private fun needsAiAssistantImageOffload(messages: List<AiAssistantMessage>): Boolean {
        val keepBase64Ids = computeKeepInMemoryAiImageTurnIds(messages)
        for (msg in messages) {
            if (msg.deleted || msg.imagePreviews.isEmpty()) continue
            val shouldClearBase64 = msg.id !in keepBase64Ids
            for (img in msg.imagePreviews) {
                if (img.base64Data.isBlank()) continue
                if (img.cachedUri.isBlank() || shouldClearBase64) return true
            }
        }
        return false
    }

    private fun writeAiPreviewToCacheFile(
        cacheDir: File,
        messageId: String,
        previewIndex: Int,
        preview: AiAssistantImagePreview,
    ): String? {
        val existingUri = preview.cachedUri.trim()
        if (existingUri.startsWith("file:", ignoreCase = true)) {
            val existingFile = runCatching { File(java.net.URI(existingUri)) }.getOrNull()
            if (existingFile != null && existingFile.isFile && existingFile.length() > 0L) {
                return existingUri
            }
        }
        val raw = preview.base64Data.trim()
        if (raw.isEmpty()) return null
        val payload = if (raw.startsWith("data:", ignoreCase = true)) {
            raw.substringAfter("base64,", "").trim()
        } else {
            raw
        }
        if (payload.isEmpty()) return null
        val ext = when (preview.normalizedMimeType.lowercase(Locale.ROOT)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val digestHex = runCatching {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            md.update(messageId.toByteArray(Charsets.UTF_8))
            md.update(':'.code.toByte())
            md.update(previewIndex.toString().toByteArray(Charsets.UTF_8))
            md.update(':'.code.toByte())
            md.update(payload.length.toString().toByteArray(Charsets.UTF_8))
            md.update(':'.code.toByte())
            md.update(payload.take(128).toByteArray(Charsets.UTF_8))
            md.digest().take(12).joinToString("") { "%02x".format(it) }
        }.getOrNull() ?: return null
        if (!cacheDir.exists() && !cacheDir.mkdirs() && !cacheDir.isDirectory) return null
        val target = File(cacheDir, "ai_img_${digestHex}.$ext")
        if (target.isFile && target.length() > 0L) {
            return target.toURI().toString()
        }
        val decodedBytes = runCatching {
            val cleaned = payload.replace("\n", "").replace("\r", "").replace(" ", "")
            Base64.getDecoder().decode(cleaned)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        val tmp = File(cacheDir, "ai_img_${digestHex}_${UUID.randomUUID().toString().take(8)}.tmp")
        return try {
            tmp.outputStream().use { it.write(decodedBytes) }
            if (!tmp.renameTo(target)) {
                if (target.isFile && target.length() > 0L) {
                    runCatching { tmp.delete() }
                } else {
                    tmp.copyTo(target, overwrite = true)
                    runCatching { tmp.delete() }
                }
            }
            if (target.isFile && target.length() > 0L) target.toURI().toString() else null
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            null
        }
    }

    internal fun prepareAiMessageForRemoteSync(
        msg: AiAssistantMessage,
        reloadOffloadedFromDisk: Boolean,
    ): AiAssistantMessage {
        if (msg.imagePreviews.isEmpty()) return msg
        var changed = false
        val sanitizedPreviews = msg.imagePreviews.map { img ->
            val resolvedBase64 = if (reloadOffloadedFromDisk && img.base64Data.isBlank() && img.cachedUri.isNotBlank()) {
                readAiPreviewBase64FromDisk(img)
            } else {
                img.base64Data
            }
            if (img.cachedUri.isNotEmpty() || resolvedBase64 != img.base64Data) {
                changed = true
                img.copy(base64Data = resolvedBase64, cachedUri = "")
            } else {
                img
            }
        }
        return if (changed) msg.copy(imagePreviews = sanitizedPreviews) else msg
    }

    private fun readAiPreviewBase64FromDisk(preview: AiAssistantImagePreview): String {
        if (preview.base64Data.isNotBlank()) return preview.base64Data
        val uriStr = preview.cachedUri.trim()
        if (!uriStr.startsWith("file:", ignoreCase = true)) return ""
        return runCatching {
            val file = File(java.net.URI(uriStr))
            if (!file.isFile || file.length() <= 0L || file.length() > AI_OFFLOAD_IMAGE_MAX_BYTES) {
                return@runCatching ""
            }
            Base64.getEncoder().encodeToString(file.readBytes())
        }.getOrDefault("")
    }

    private fun scheduleAiAssistantImageOffload() {
        if (closed) return
        val cacheDir = resolveAiImageCacheDir() ?: return
        if (!needsAiAssistantImageOffload(aiAssistantMessages)) return
        aiImageOffloadPending.set(true)
        if (!aiImageOffloadRunning.compareAndSet(false, true)) return
        val job = ioScope.launch(aiImageIoDispatcher) {
            try {
                while (!closed && aiImageOffloadPending.getAndSet(false)) {
                    val runEpoch = aiHistoryEpoch.get()
                    val snapshot = aiAssistantMessages
                    if (!needsAiAssistantImageOffload(snapshot)) continue
                    offloadAiAssistantImagesNowInternal(cacheDir, snapshot, runEpoch)
                }
            } finally {
                aiImageOffloadRunning.set(false)
                if (!closed && aiImageOffloadPending.get()) {
                    onMain { scheduleAiAssistantImageOffload() }
                }
            }
        }
        aiImageOffloadJob.set(job)
    }

    internal fun seedAiAssistantMessagesForTest(messages: List<AiAssistantMessage>) {
        aiAssistantMessages = messages
        syncVirtualAiAssistantRoomAndMessages()
    }

    internal suspend fun offloadAiAssistantImagesNowForTest(): Boolean {
        val cacheDir = resolveAiImageCacheDir() ?: return false
        return offloadAiAssistantImagesNowInternal(cacheDir, aiAssistantMessages, aiHistoryEpoch.get())
    }

    private suspend fun offloadAiAssistantImagesNowInternal(
        cacheDir: File,
        snapshot: List<AiAssistantMessage>,
        expectedHistoryEpoch: Long,
    ): Boolean {
        val resolvedUrisByMsg = HashMap<String, Map<Int, String>>()
        for (msg in snapshot) {
            if (!currentCoroutineContext().isActive || closed || aiHistoryEpoch.get() != expectedHistoryEpoch) {
                return false
            }
            if (msg.deleted || msg.imagePreviews.isEmpty()) continue
            var perMsg: MutableMap<Int, String>? = null
            msg.imagePreviews.forEachIndexed { idx, preview ->
                if (preview.base64Data.isBlank()) return@forEachIndexed
                val uri = writeAiPreviewToCacheFile(cacheDir, msg.id, idx, preview)
                if (!uri.isNullOrBlank()) {
                    if (perMsg == null) perMsg = HashMap(msg.imagePreviews.size)
                    perMsg!![idx] = uri
                }
            }
            if (perMsg != null) {
                resolvedUrisByMsg[msg.id] = perMsg!!
            }
        }
        if (resolvedUrisByMsg.isEmpty() || closed || aiHistoryEpoch.get() != expectedHistoryEpoch) {
            return false
        }
        val commitDeferred = CompletableDeferred<Boolean>()
        onMain {
            try {
                if (closed || aiHistoryEpoch.get() != expectedHistoryEpoch) {
                    commitDeferred.complete(false)
                    return@onMain
                }
                val current = aiAssistantMessages
                val keepBase64Ids = computeKeepInMemoryAiImageTurnIds(current)
                var changed = false
                val updated = current.map { msg ->
                    val uriMap = resolvedUrisByMsg[msg.id] ?: return@map msg
                    if (msg.imagePreviews.isEmpty()) return@map msg
                    val clearBase64 = msg.id !in keepBase64Ids
                    var msgModified = false
                    val nextPreviews = msg.imagePreviews.mapIndexed { idx, img ->
                        val diskUri = uriMap[idx] ?: img.cachedUri
                        val nextBase64 = if (clearBase64 && diskUri.isNotBlank()) "" else img.base64Data
                        if (diskUri != img.cachedUri || nextBase64 != img.base64Data) {
                            msgModified = true
                            img.copy(base64Data = nextBase64, cachedUri = diskUri)
                        } else {
                            img
                        }
                    }
                    if (msgModified) {
                        changed = true
                        msg.copy(imagePreviews = nextPreviews)
                    } else {
                        msg
                    }
                }
                if (changed) {
                    aiAssistantMessages = updated
                    syncVirtualAiAssistantRoomAndMessages()
                    persistAiAssistantLocalSnapshot()
                }
                commitDeferred.complete(changed)
            } catch (_: Throwable) {
                commitDeferred.complete(false)
            }
        }
        return commitDeferred.await()
    }

    private fun pruneUnreferencedAiImageCacheFiles() {
        val cacheDir = resolveAiImageCacheDir() ?: return
        val pruneEpoch = aiHistoryEpoch.get()
        ioScope.launch(aiImageIoDispatcher) {
            runCatching {
                if (closed || aiHistoryEpoch.get() != pruneEpoch || !cacheDir.isDirectory) return@runCatching
                val activeMessages = aiAssistantMessages
                val referencedNames = HashSet<String>()
                for (msg in activeMessages) {
                    if (msg.deleted) continue
                    for (img in msg.imagePreviews) {
                        val uriStr = img.cachedUri.trim()
                        if (uriStr.startsWith("file:", ignoreCase = true)) {
                            runCatching { File(java.net.URI(uriStr)).name }.getOrNull()?.let(referencedNames::add)
                        }
                    }
                }
                cacheDir.listFiles()?.forEach { f ->
                    if (f.isFile && !f.name.endsWith(".tmp") && f.name !in referencedNames) {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun syncVirtualAiAssistantRoomAndMessages() {
        val profile = aiAssistantProfile
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val selfUin = selfAccount?.uin ?: 0L
        val selfName = selfAccount?.nick?.takeIf { it.isNotBlank() } ?: "我"
        val activeMsgs = aiAssistantMessages.filter { !it.deleted }
        aiAssistantMessagesById = activeMsgs.associateBy { it.id }
        val chatMessages = activeMsgs.map { msg ->
            msg.toChatMessage(
                roomId = profile.roomId,
                assistantName = profile.name,
                selfUin = selfUin,
                selfName = selfName,
                resolveImageUrl = { img, _ -> img.preferredDisplayUri },
            )
        }
        messagesByRoom = messagesByRoom + (profile.roomId to chatMessages)
        rooms = mergeVirtualAiAssistantRoom(rooms)
    }

    private fun persistAiAssistantLocalSnapshot() {
        val localStore = cacheStore ?: return
        val snapshot = AiAssistantSyncSnapshot(
            revision = aiAssistantRevision,
            serverTime = System.currentTimeMillis(),
            profiles = listOf(aiAssistantProfile),
            messagesByAssistant = mapOf(aiAssistantProfile.assistantId to aiAssistantMessages),
            briefingTasks = aiBriefingTasks,
        )
        ioScope.launch {
            localStore.saveAiAssistantSnapshot(snapshot)
        }
    }

    private fun applyAiAssistantSnapshotLocked(
        snapshot: AiAssistantSyncSnapshot,
        mergeOnly: Boolean,
    ) {
        if (snapshot.revision > aiAssistantRevision) {
            aiAssistantRevision = snapshot.revision
        }
        val remoteProfile = snapshot.profiles.firstOrNull { it.assistantId == AiAssistantIds.PRIMARY_ASSISTANT_ID }
            ?: snapshot.profiles.firstOrNull()
        if (remoteProfile != null) {
            if (!mergeOnly || remoteProfile.updatedAt >= aiAssistantProfile.updatedAt) {
                aiAssistantProfile = remoteProfile.copy(
                    lastReadTime = maxOf(aiAssistantProfile.lastReadTime, remoteProfile.lastReadTime),
                ).sanitized()
            } else if (remoteProfile.lastReadTime > aiAssistantProfile.lastReadTime) {
                aiAssistantProfile = aiAssistantProfile.copy(
                    lastReadTime = remoteProfile.lastReadTime,
                )
            }
        }
        val remoteMsgs = snapshot.messagesByAssistant[aiAssistantProfile.assistantId].orEmpty()
        if (!mergeOnly) {
            aiAssistantMessages = remoteMsgs
                .filterNot { it.deleted }
                .sortedWith(compareBy<AiAssistantMessage> { it.createdAt }.thenBy { it.id })
        } else if (remoteMsgs.isNotEmpty()) {
            val byId = LinkedHashMap<String, AiAssistantMessage>()
            aiAssistantMessages.filterNot { it.deleted }.forEach { byId[it.id] = it }
            remoteMsgs.filterNot { it.deleted }.forEach { remote ->
                val cur = byId[remote.id]
                if (cur == null || cur.isStreaming || remote.updatedAt >= cur.updatedAt) {
                    byId[remote.id] = remote.copy(isStreaming = false)
                }
            }
            aiAssistantMessages = byId.values.sortedWith(compareBy<AiAssistantMessage> { it.createdAt }.thenBy { it.id })
        }
        if (snapshot.briefingTasks.isNotEmpty() || !mergeOnly) {
            aiBriefingTasks = snapshot.briefingTasks
        }
        if (!aiAssistantProfile.enabled) {
            stopAiAssistantGeneration()
            if (selectedRoomId == aiAssistantProfile.roomId) {
                selectedRoomId = null
            }
        } else if (selectedRoomId == aiAssistantProfile.roomId && appForegroundState) {
            val latestTs = latestCompletedAiAssistantMessageTime()
            if (latestTs > aiAssistantProfile.lastReadTime) {
                updateAiAssistantProfile(pushRemote = true) {
                    it.copy(lastReadTime = maxOf(it.lastReadTime, latestTs))
                }
                return
            }
        }
        syncVirtualAiAssistantRoomAndMessages()
        scheduleAiAssistantImageOffload()
    }

    private fun pullAiAssistantSyncSnapshot() {
        if (!bridgeClient.isConnected || !supportsBridgeAiAssistantSync) return
        ioScope.launch {
            bridgeClient.fetchAiAssistantSnapshot().onSuccess { remote ->
                onMain {
                    val hadLocalOnly = remote.profiles.isEmpty() &&
                        (aiAssistantProfile.updatedAt > 0L || aiAssistantMessages.isNotEmpty())
                    if (hadLocalOnly) {
                        val localProfile = aiAssistantProfile
                        val localMsgs = aiAssistantMessages.filterNot { it.deleted || it.isStreaming }
                        val localTasks = aiBriefingTasks
                        ioScope.launch {
                            bridgeClient.upsertAiAssistantProfile(localProfile)
                            localMsgs.forEach {
                                bridgeClient.upsertAiAssistantMessage(
                                    prepareAiMessageForRemoteSync(it, reloadOffloadedFromDisk = true),
                                )
                            }
                            localTasks.forEach { bridgeClient.upsertAiBriefingTask(it) }
                        }
                    } else {
                        val remoteProfile = remote.profiles.firstOrNull {
                            it.assistantId == AiAssistantIds.PRIMARY_ASSISTANT_ID
                        } ?: remote.profiles.firstOrNull()
                        val localProfileNewer = aiAssistantProfile.updatedAt > 0L &&
                            (remoteProfile == null || aiAssistantProfile.updatedAt > remoteProfile.updatedAt)
                        val localProfileToPush = if (localProfileNewer) aiAssistantProfile else null
                        applyAiAssistantSnapshotLocked(remote, mergeOnly = true)
                        persistAiAssistantLocalSnapshot()
                        syncAndroidBriefingWorkerSchedule()
                        if (localProfileToPush != null) {
                            ioScope.launch {
                                bridgeClient.upsertAiAssistantProfile(localProfileToPush)
                            }
                        }
                        if (aiAssistantProfile.enabled) {
                            ioScope.launch {
                                delay(800L)
                                checkAndRunDueBriefings("sync_pull")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyRemoteAiAssistantSyncEvent(event: AiAssistantSyncEvent) {
        if (event.revision > aiAssistantRevision) {
            aiAssistantRevision = event.revision
        }
        when (event) {
            is AiAssistantSyncEvent.ProfileUpserted -> {
                if (event.profile.assistantId == aiAssistantProfile.assistantId) {
                    if (event.profile.updatedAt >= aiAssistantProfile.updatedAt) {
                        val nextProfile = event.profile.copy(
                            lastReadTime = maxOf(aiAssistantProfile.lastReadTime, event.profile.lastReadTime),
                        ).sanitized()
                        aiAssistantProfile = nextProfile
                        if (!nextProfile.enabled) {
                            stopAiAssistantGeneration()
                            if (selectedRoomId == nextProfile.roomId) {
                                selectedRoomId = null
                            }
                        }
                        syncVirtualAiAssistantRoomAndMessages()
                        persistAiAssistantLocalSnapshot()
                        syncAndroidBriefingWorkerSchedule()
                    } else if (event.profile.lastReadTime > aiAssistantProfile.lastReadTime) {
                        aiAssistantProfile = aiAssistantProfile.copy(
                            lastReadTime = event.profile.lastReadTime,
                        )
                        syncVirtualAiAssistantRoomAndMessages()
                        persistAiAssistantLocalSnapshot()
                    }
                }
            }

            is AiAssistantSyncEvent.MessageUpserted -> {
                if (event.assistantId != aiAssistantProfile.assistantId) return
                val next = aiAssistantMessages.toMutableList()
                val idx = next.indexOfFirst { it.id == event.message.id }
                if (event.message.deleted) {
                    if (idx >= 0) next.removeAt(idx)
                } else if (idx >= 0) {
                    if (next[idx].isStreaming || event.message.updatedAt >= next[idx].updatedAt) {
                        next[idx] = event.message.copy(isStreaming = false)
                    }
                } else {
                    next.add(event.message.copy(isStreaming = false))
                }
                aiAssistantMessages = next.sortedWith(compareBy<AiAssistantMessage> { it.createdAt }.thenBy { it.id })
                if (!event.message.deleted &&
                    selectedRoomId == aiAssistantProfile.roomId &&
                    appForegroundState &&
                    event.message.createdAt > aiAssistantProfile.lastReadTime
                ) {
                    markAiAssistantReadUpToLatest(pushRemote = true)
                } else {
                    syncVirtualAiAssistantRoomAndMessages()
                    persistAiAssistantLocalSnapshot()
                }
            }

            is AiAssistantSyncEvent.MessagesDeleted -> {
                if (event.assistantId != aiAssistantProfile.assistantId) return
                aiAssistantMessages = if (event.clearAll) {
                    emptyList()
                } else {
                    val dropSet = event.messageIds.toHashSet()
                    aiAssistantMessages.filterNot { it.id in dropSet }
                }
                syncVirtualAiAssistantRoomAndMessages()
                persistAiAssistantLocalSnapshot()
            }

            is AiAssistantSyncEvent.BriefingTaskUpserted -> {
                val next = aiBriefingTasks.filterNot { it.id == event.task.id } + event.task
                aiBriefingTasks = next.sortedWith(compareBy<AiBriefingTask> { it.hour }.thenBy { it.minute }.thenBy { it.id })
                persistAiAssistantLocalSnapshot()
                syncAndroidBriefingWorkerSchedule()
            }

            is AiAssistantSyncEvent.BriefingTaskDeleted -> {
                aiBriefingTasks = aiBriefingTasks.filterNot { it.id == event.taskId }
                persistAiAssistantLocalSnapshot()
                syncAndroidBriefingWorkerSchedule()
            }
        }
    }

    fun updateAiAssistantProfile(
        pushRemote: Boolean = true,
        transform: (AiAssistantProfile) -> AiAssistantProfile,
    ) {
        onMain {
            val now = maxOf(System.currentTimeMillis(), aiAssistantProfile.updatedAt + 1L)
            val updated = transform(aiAssistantProfile).copy(updatedAt = now).sanitized()
            aiAssistantProfile = updated
            if (!updated.enabled) {
                stopAiAssistantGeneration()
                if (selectedRoomId == updated.roomId) {
                    selectedRoomId = null
                }
            }
            syncVirtualAiAssistantRoomAndMessages()
            persistAiAssistantLocalSnapshot()
            syncAndroidBriefingWorkerSchedule()
            if (pushRemote && bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch {
                    bridgeClient.upsertAiAssistantProfile(updated).onSuccess { serverProfile ->
                        onMain {
                            if (aiAssistantProfile.updatedAt == updated.updatedAt &&
                                serverProfile.updatedAt > aiAssistantProfile.updatedAt
                            ) {
                                val synced = serverProfile.copy(
                                    lastReadTime = maxOf(aiAssistantProfile.lastReadTime, serverProfile.lastReadTime),
                                ).sanitized()
                                aiAssistantProfile = synced
                                if (!synced.enabled) {
                                    stopAiAssistantGeneration()
                                    if (selectedRoomId == synced.roomId) {
                                        selectedRoomId = null
                                    }
                                }
                                syncVirtualAiAssistantRoomAndMessages()
                                persistAiAssistantLocalSnapshot()
                                syncAndroidBriefingWorkerSchedule()
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateAiAssistantAvatarFromUri(uri: Uri, onDone: (Boolean) -> Unit = {}) {
        val resolver = appContext?.contentResolver
        if (resolver == null) {
            onDone(false)
            return
        }
        ioScope.launch {
            val tmpFile = File.createTempFile("ai_avatar_", ".tmp", appContext?.cacheDir)
            val bytes = try {
                resolver.openInputStream(uri)?.use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output) }
                }
                encodeFileAsVisionJpegAndroid(tmpFile, maxDimensionPx = 256, quality = 82)
            } finally {
                tmpFile.delete()
            }
            onMain {
                if (bytes == null || bytes.isEmpty()) {
                    emitToast("无法读取或压缩所选头像图片")
                    onDone(false)
                } else {
                    val b64 = Base64.getEncoder().encodeToString(bytes)
                    updateAiAssistantProfile { it.copy(avatarBase64 = b64) }
                    emitToast("已更新 AI 助手头像")
                    onDone(true)
                }
            }
        }
    }

    fun clearAiAssistantAvatar() {
        updateAiAssistantProfile { it.copy(avatarBase64 = "") }
        emitToast("已恢复默认 AI 助手头像")
    }

    fun toggleAiAssistantExcludedRoom(roomId: Long) {
        if (roomId == 0L || AiAssistantIds.isAiAssistantRoom(roomId)) return
        updateAiAssistantProfile { profile ->
            val next = if (roomId in profile.excludedRoomIds) {
                profile.excludedRoomIds.filterNot { it == roomId }
            } else {
                profile.excludedRoomIds + roomId
            }
            profile.copy(excludedRoomIds = next)
        }
    }

    fun insertAiAssistantContextDivider() {
        onMain {
            val now = System.currentTimeMillis()
            val divider = AiAssistantMessage(
                id = "ai_div_${now}_${(Math.random() * 10000).toInt()}",
                assistantId = aiAssistantProfile.assistantId,
                role = AiAssistantMessageRole.DIVIDER,
                content = "已开启新对话，以上记录不再带入上下文",
                createdAt = now,
                updatedAt = now,
            )
            aiAssistantMessages = aiAssistantMessages + divider
            syncVirtualAiAssistantRoomAndMessages()
            persistAiAssistantLocalSnapshot()
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch { bridgeClient.upsertAiAssistantMessage(divider) }
            }
        }
    }

    fun deleteAiAssistantMessage(messageId: String) {
        onMain {
            if (aiAssistantStreamingMessageId == messageId) {
                stopAiAssistantGeneration()
            }
            val aid = aiAssistantProfile.assistantId
            val nextMessages = aiAssistantMessages.filterNot { it.id == messageId }
            aiAssistantMessages = nextMessages
            syncVirtualAiAssistantRoomAndMessages()
            persistAiAssistantLocalSnapshot()
            pruneUnreferencedAiImageCacheFiles()
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch { bridgeClient.deleteAiAssistantMessages(aid, listOf(messageId), clearAll = false) }
            }
        }
    }

    fun clearAiAssistantHistory() {
        onMain {
            stopAiAssistantGeneration()
            val clearEpoch = aiHistoryEpoch.incrementAndGet()
            aiImageOffloadPending.set(false)
            aiImageOffloadJob.getAndSet(null)?.cancel()
            aiAssistantQueuedMessages = emptyList()
            val aid = aiAssistantProfile.assistantId
            aiAssistantMessages = emptyList()
            syncVirtualAiAssistantRoomAndMessages()
            persistAiAssistantLocalSnapshot()
            val cacheDir = resolveAiImageCacheDir()
            if (cacheDir != null) {
                ioScope.launch(aiImageIoDispatcher) {
                    if (aiHistoryEpoch.get() == clearEpoch) {
                        runCatching { cacheDir.deleteRecursively() }
                    }
                }
            }
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch { bridgeClient.deleteAiAssistantMessages(aid, emptyList(), clearAll = true) }
            }
            emitToast("已清空 AI 助手聊天记录")
        }
    }

    fun stopAiAssistantGeneration() {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.stopAiAssistantRuntimeGeneration() }
            return
        }
        onMain {
            aiAssistantGenSeq += 1L
            aiAssistantGenerationJob?.cancel()
            aiAssistantGenerationJob = null
            aiAssistantExecutingTools = false
            synchronized(aiAssistantSteerQueueLock) { aiAssistantSteerInbox.clear() }
            aiAssistantPendingSteerMessages = emptyList()
            val streamingId = aiAssistantStreamingMessageId
            aiAssistantGenerating = false
            aiAssistantStreamingMessageId = null
            aiAssistantStatusHint = ""
            aiAssistantActiveToolTraces = emptyList()
            if (streamingId != null) {
                val now = System.currentTimeMillis()
                var finalized: AiAssistantMessage? = null
                val target = aiAssistantMessages.firstOrNull { it.id == streamingId }
                if (target != null && target.content.isBlank() && target.toolTraces.isEmpty()) {
                    aiAssistantMessages = aiAssistantMessages.filterNot { it.id == streamingId }
                } else {
                    aiAssistantMessages = aiAssistantMessages.map { msg ->
                        if (msg.id == streamingId) {
                            val nextMsg = msg.copy(
                                content = msg.content.ifBlank { "（已停止生成）" },
                                isStreaming = false,
                                updatedAt = now,
                            )
                            finalized = nextMsg
                            nextMsg
                        } else {
                            msg
                        }
                    }
                }
                syncVirtualAiAssistantRoomAndMessages()
                persistAiAssistantLocalSnapshot()
                finalized?.let { msg ->
                    if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                        ioScope.launch { bridgeClient.upsertAiAssistantMessage(msg) }
                    }
                }
            }
        }
    }

    fun refreshAiWorkspace(silent: Boolean = false) {
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspace) {
            if (!silent) emitToast("当前 Bifröst 暂不支持 AI 云端工作区")
            return
        }
        aiWorkspaceLoading = true
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.listAiWorkspaceFiles(assistantId = aid)
            onMain {
                aiWorkspaceLoading = false
                res.onSuccess { summary ->
                    aiWorkspaceSummary = summary
                }.onFailure { err ->
                    if (!silent) emitToast(err.message ?: "刷新 AI 工作区失败")
                }
            }
        }
    }

    fun deleteAiWorkspaceFile(path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspace) {
            emitToast("Bifröst 未连接，无法删除工作区文件")
            return
        }
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.deleteAiWorkspaceFile(assistantId = aid, path = clean)
            onMain {
                res.onSuccess {
                    emitToast("已删除工作区文件")
                    refreshAiWorkspace(silent = true)
                }.onFailure { err ->
                    emitToast(err.message ?: "删除工作区文件失败")
                }
            }
        }
    }

    fun clearAiWorkspace() {
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspace) {
            emitToast("Bifröst 未连接，无法清空工作区")
            return
        }
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.clearAiWorkspace(assistantId = aid)
            onMain {
                res.onSuccess { count ->
                    emitToast(if (count > 0) "已清空工作区（共清理 $count 个文件）" else "工作区已是空的")
                    refreshAiWorkspace(silent = true)
                }.onFailure { err ->
                    emitToast(err.message ?: "清空工作区失败")
                }
            }
        }
    }

    fun refreshAiWorkspaceTerminal(silent: Boolean = false) {
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspaceTerminal) {
            if (!silent) emitToast("当前 Bifröst 暂不支持工作区终端")
            return
        }
        aiWorkspaceTerminalLoading = true
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.getAiWorkspaceTerminalHistory(assistantId = aid)
            onMain {
                aiWorkspaceTerminalLoading = false
                res.onSuccess { state ->
                    aiWorkspaceTerminalState = state
                }.onFailure { err ->
                    if (!silent) emitToast(err.message ?: "拉取终端记录失败")
                }
            }
        }
    }

    fun execAiWorkspaceTerminalCommand(
        command: String,
        cwd: String = "",
        onComplete: ((Result<AiTerminalCommandRecord>) -> Unit)? = null,
    ) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspaceTerminal) {
            val err = IllegalStateException("当前 Bifröst 暂不支持工作区终端")
            emitToast(err.message!!)
            onComplete?.invoke(Result.failure(err))
            return
        }
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.execAiWorkspaceTerminalCommand(
                command = clean,
                cwd = cwd,
                assistantId = aid,
            )
            onMain {
                res.onFailure { err ->
                    emitToast(err.message ?: "终端执行失败")
                }
                refreshAiWorkspace(silent = true)
                onComplete?.invoke(res)
            }
        }
    }

    fun killAiWorkspaceTerminalCommand() {
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspaceTerminal) return
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.killAiWorkspaceTerminalCommand(assistantId = aid)
            onMain {
                res.onSuccess { killed ->
                    if (killed) emitToast("已中止正在运行的终端命令")
                }.onFailure { err ->
                    emitToast(err.message ?: "中止命令失败")
                }
            }
        }
    }

    fun clearAiWorkspaceTerminalHistory() {
        if (!bridgeClient.isConnected || !supportsBridgeAiWorkspaceTerminal) return
        val aid = aiAssistantProfile.assistantId
        ioScope.launch {
            val res = bridgeClient.clearAiWorkspaceTerminalHistory(assistantId = aid)
            onMain {
                res.onSuccess { state ->
                    aiWorkspaceTerminalState = state
                    emitToast("已清空终端记录")
                }.onFailure { err ->
                    emitToast(err.message ?: "清空终端记录失败")
                }
            }
        }
    }

    fun openAiWorkspaceFile(
        entry: AiWorkspaceEntry,
        onReady: (File, String) -> Unit,
    ) {
        if (entry.isDir) return
        val fakeFile = MessageFile(
            type = entry.mimeType.ifBlank { "application/octet-stream" },
            url = "",
            size = entry.size.takeIf { it > 0L },
            name = entry.name,
            fid = AiAssistantIds.buildWorkspaceFileFid(entry.path),
        )
        downloadAndOpenFile(
            roomId = aiAssistantProfile.roomId,
            messageId = "aiws_${entry.updatedAt}_${entry.size}",
            file = fakeFile,
            onReady = onReady,
        )
    }

    fun sendAiAssistantFileBytes(
        fileName: String,
        fileBytes: ByteArray,
        mimeType: String = "application/octet-stream",
        caption: String = "",
    ) {
        if (!bridgeClient.isConnected || !supportsBridgeAiRuntime || !supportsBridgeAiWorkspace) {
            emitToast("发送文件给 AI 助手需要连接到最新版 Bifröst 服务端")
            return
        }
        val maxBytes = 25 * 1024 * 1024
        if (fileBytes.isEmpty()) {
            emitToast("无法发送空文件：$fileName")
            return
        }
        if (fileBytes.size > maxBytes) {
            emitToast("AI 工作区单文件不能超过 25 MB：$fileName")
            return
        }
        val roomId = aiAssistantProfile.roomId
        val effectiveCaption = caption.trim().ifBlank {
            val draft = draftFor(roomId).trim()
            if (draft.isNotEmpty()) clearDraftAfterSend(roomId, clearText = true, clearReply = true)
            draft
        }
        val aid = aiAssistantProfile.assistantId
        aiWorkspaceUploadingCount += 1
        ioScope.launch {
            try {
                val uploaded = bridgeClient.uploadAiWorkspaceFile(
                    assistantId = aid,
                    fileName = fileName,
                    bytes = fileBytes,
                    mimeType = mimeType,
                    dir = "inbox",
                ).getOrElse { err ->
                    onMain { emitToast(err.message ?: "上传文件到 AI 工作区失败") }
                    return@launch
                }
                bridgeClient.sendAiAssistantRuntimeMessage(
                    text = effectiveCaption,
                    images = emptyList(),
                    files = listOf(uploaded),
                ).onFailure { err ->
                    onMain { emitToast(err.message ?: "发送文件消息失败") }
                }
                onMain { refreshAiWorkspace(silent = true) }
            } finally {
                onMain { aiWorkspaceUploadingCount = (aiWorkspaceUploadingCount - 1).coerceAtLeast(0) }
            }
        }
    }

    fun sendAiAssistantFileUri(
        uri: Uri,
        fileName: String,
        mimeType: String = "application/octet-stream",
        caption: String = "",
    ) {
        if (!bridgeClient.isConnected || !supportsBridgeAiRuntime || !supportsBridgeAiWorkspace) {
            emitToast("发送文件给 AI 助手需要连接到最新版 Bifröst 服务端")
            return
        }
        val appCtx = appContext ?: run {
            emitToast("无法访问系统文件")
            return
        }
        val resolver = appCtx.contentResolver
        val effectiveMime = mimeType.ifBlank {
            runCatching { resolver.getType(uri) }.getOrNull().orEmpty().ifBlank { "application/octet-stream" }
        }
        val roomId = aiAssistantProfile.roomId
        val effectiveCaption = caption.trim().ifBlank {
            val draft = draftFor(roomId).trim()
            if (draft.isNotEmpty()) clearDraftAfterSend(roomId, clearText = true, clearReply = true)
            draft
        }
        val aid = aiAssistantProfile.assistantId
        aiWorkspaceUploadingCount += 1
        ioScope.launch {
            try {
                val bytes = runCatching {
                    resolver.openInputStream(uri)?.use { stream ->
                        readBoundedBytesOrThrow(stream, 25L * 1024L * 1024L, "AI 工作区单文件不能超过 25 MB")
                    } ?: throw IllegalStateException("无法读取所选文件")
                }.getOrElse { err ->
                    onMain { emitToast(err.message ?: "读取文件失败") }
                    return@launch
                }
                if (bytes.isEmpty()) {
                    onMain { emitToast("无法发送空文件：$fileName") }
                    return@launch
                }
                val uploaded = bridgeClient.uploadAiWorkspaceFile(
                    assistantId = aid,
                    fileName = fileName,
                    bytes = bytes,
                    mimeType = effectiveMime,
                    dir = "inbox",
                ).getOrElse { err ->
                    onMain { emitToast(err.message ?: "上传文件到 AI 工作区失败") }
                    return@launch
                }
                bridgeClient.sendAiAssistantRuntimeMessage(
                    text = effectiveCaption,
                    images = emptyList(),
                    files = listOf(uploaded),
                ).onFailure { err ->
                    onMain { emitToast(err.message ?: "发送文件消息失败") }
                }
                onMain { refreshAiWorkspace(silent = true) }
            } finally {
                onMain { aiWorkspaceUploadingCount = (aiWorkspaceUploadingCount - 1).coerceAtLeast(0) }
            }
        }
    }

    fun sendAiAssistantMessage(
        rawText: String,
        images: List<AiChatImageAttachment> = emptyList(),
        files: List<AiAssistantFileAttachment> = emptyList(),
    ): String? {
        val text = rawText.trim()
        if (text.isEmpty() && images.isEmpty() && files.isEmpty()) return null
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch {
                bridgeClient.sendAiAssistantRuntimeMessage(text, images, files).onFailure { err ->
                    onMain { emitToast(err.message ?: "发送 AI 助手消息失败") }
                }
            }
            return "bridge_sent_${System.currentTimeMillis()}"
        }
        if (files.isNotEmpty()) {
            emitToast("发送文件给 AI 助手需要连接到支持云端工作区的 Bifröst 服务端")
            return null
        }
        if (images.isEmpty() && (text.equals("/new", ignoreCase = true) || text == "/新对话" || text.equals("/clear", ignoreCase = true))) {
            if (aiAssistantGenerating) stopAiAssistantGeneration()
            insertAiAssistantContextDivider()
            return "divider"
        }
        val profile = aiAssistantProfile
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.CHAT, profile.preferredModelId)
        val modelConfig = resolvedProfile?.config?.sanitized()
        if (modelConfig == null || !modelConfig.isConfigured) {
            emitToast("请先前往「设置 → AI」填写 API 信息")
            return null
        }

        if (aiAssistantGenerating) {
            val pending = AiPendingFollowUp(
                id = "ai_q_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
                text = text,
                images = images,
                createdAt = System.currentTimeMillis(),
            )
            return when (profile.followUpMode) {
                AiFollowUpMode.QUEUE -> {
                    onMain {
                        aiAssistantQueuedMessages = aiAssistantQueuedMessages + pending
                    }
                    pending.id
                }

                AiFollowUpMode.STEER -> {
                    onMain {
                        steerAiAssistantNow(text, images)
                    }
                    pending.id
                }
            }
        }

        return dispatchAiAssistantTurn(text, images)
    }

    private fun steerAiAssistantNow(
        text: String,
        images: List<AiChatImageAttachment> = emptyList(),
    ) {
        if (!aiAssistantGenerating) {
            dispatchAiAssistantTurn(text, images)
            return
        }
        if (aiAssistantExecutingTools) {
            val steerItem = AiPendingFollowUp(
                id = "ai_s_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
                text = text,
                images = images,
                createdAt = System.currentTimeMillis(),
            )
            synchronized(aiAssistantSteerQueueLock) {
                aiAssistantSteerInbox.addLast(steerItem)
            }
            aiAssistantPendingSteerMessages = aiAssistantPendingSteerMessages + steerItem
            aiAssistantStatusHint = "已收到插话引导，当前工具完成后注入…"
            return
        }

        val oldStreamingId = aiAssistantStreamingMessageId
        aiAssistantGenSeq += 1L
        aiAssistantGenerationJob?.cancel()
        aiAssistantGenerationJob = null
        aiAssistantGenerating = false
        aiAssistantStreamingMessageId = null
        aiAssistantActiveToolTraces = emptyList()
        aiAssistantStatusHint = ""
        synchronized(aiAssistantSteerQueueLock) { aiAssistantSteerInbox.clear() }
        aiAssistantPendingSteerMessages = emptyList()
        if (oldStreamingId != null) {
            val now = System.currentTimeMillis()
            val oldMsg = aiAssistantMessages.firstOrNull { it.id == oldStreamingId }
            var finalizedOld: AiAssistantMessage? = null
            if (oldMsg != null && oldMsg.content.isBlank()) {
                aiAssistantMessages = aiAssistantMessages.filterNot { it.id == oldStreamingId }
            } else if (oldMsg != null) {
                val doneOld = oldMsg.copy(isStreaming = false, updatedAt = now)
                finalizedOld = doneOld
                aiAssistantMessages = aiAssistantMessages.map { if (it.id == oldStreamingId) doneOld else it }
            }
            finalizedOld?.let { msg ->
                if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                    ioScope.launch { bridgeClient.upsertAiAssistantMessage(msg) }
                }
            }
        }
        dispatchAiAssistantTurn(text, images)
    }

    private fun dispatchAiAssistantTurn(
        text: String,
        images: List<AiChatImageAttachment> = emptyList(),
    ): String? {
        val profile = aiAssistantProfile
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.CHAT, profile.preferredModelId)
        val modelConfig = resolvedProfile?.config?.sanitized()
        if (modelConfig == null || !modelConfig.isConfigured) {
            emitToast("请先前往「设置 → AI」填写 API 信息")
            return null
        }

        val now = System.currentTimeMillis()
        val userMsgId = "ai_u_${now}_${(Math.random() * 10000).toInt()}"
        val assistantMsgId = "ai_a_${now + 1}_${(Math.random() * 10000).toInt()}"
        val previewItems = images.take(6).map { img ->
            AiAssistantImagePreview(
                label = img.label,
                mimeType = img.mimeType,
                base64Data = img.base64Data,
                width = img.width,
                height = img.height,
            )
        }
        val userMessage = AiAssistantMessage(
            id = userMsgId,
            assistantId = profile.assistantId,
            role = AiAssistantMessageRole.USER,
            content = text,
            imagePreviews = previewItems,
            createdAt = now,
            updatedAt = now,
        )
        val historyBeforeUser = aiAssistantMessages.filter { !it.deleted && !it.isStreaming }
        val placeholderReply = AiAssistantMessage(
            id = assistantMsgId,
            assistantId = profile.assistantId,
            role = AiAssistantMessageRole.ASSISTANT,
            content = "",
            modelLabel = resolvedProfile.displayName,
            createdAt = now + 1L,
            updatedAt = now + 1L,
            isStreaming = true,
        )

        onMain {
            aiAssistantGenSeq += 1L
            val seq = aiAssistantGenSeq
            aiAssistantGenerationJob?.cancel()
            aiAssistantExecutingTools = false
            synchronized(aiAssistantSteerQueueLock) { aiAssistantSteerInbox.clear() }
            aiAssistantPendingSteerMessages = emptyList()
            aiAssistantMessages = aiAssistantMessages + userMessage + placeholderReply
            aiAssistantGenerating = true
            aiAssistantStreamingMessageId = assistantMsgId
            aiAssistantActiveToolTraces = emptyList()
            aiAssistantStatusHint = "正在思考…"
            aiAssistantProfile = aiAssistantProfile.copy(lastReadTime = maxOf(aiAssistantProfile.lastReadTime, now + 1L))
            syncVirtualAiAssistantRoomAndMessages()
            persistAiAssistantLocalSnapshot()
            scheduleAiAssistantImageOffload()
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch {
                    bridgeClient.upsertAiAssistantMessage(
                        prepareAiMessageForRemoteSync(userMessage, reloadOffloadedFromDisk = false),
                    )
                }
            }

            launchAiAssistantAgentJob(
                seq = seq,
                assistantMsgId = assistantMsgId,
                modelConfig = modelConfig,
                modelLabel = resolvedProfile.displayName,
                profile = profile,
                historyBeforeUser = historyBeforeUser,
                userText = text.ifBlank { "请分析我发送的图片" },
                userImages = images,
            )
        }
        return userMsgId
    }

    fun regenerateAiAssistantReply(assistantMessageId: String) {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch {
                bridgeClient.regenerateAiAssistantRuntimeReply(assistantMessageId).onFailure { err ->
                    onMain { emitToast(err.message ?: "重新生成失败") }
                }
            }
            return
        }
        val currentList = aiAssistantMessages
        val targetMsg = currentList.firstOrNull { it.id == assistantMessageId } ?: return
        if (targetMsg.role == AiAssistantMessageRole.BRIEFING) {
            val task = aiBriefingTasks.firstOrNull { it.id == targetMsg.briefingTaskId }
            if (task == null) {
                emitToast("原定时简报任务已删除，无法重新生成")
                return
            }
            if (task.id in aiBriefingRunningTaskIds) {
                emitToast("「${task.title}」正在生成中…")
                return
            }
            val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.BRIEFING)
            if (resolvedProfile == null || !resolvedProfile.isConfigured) {
                emitToast("请先前往「设置 → AI」填写 API 信息")
                return
            }
            emitToast("正在重新生成「${task.title}」…")
            ioScope.launch {
                executeBriefingTaskInternal(
                    task = task,
                    slotKey = "",
                    isScheduled = false,
                    replaceMessageId = assistantMessageId,
                )
            }
            return
        }
        val idx = currentList.indexOfFirst { it.id == assistantMessageId && it.role == AiAssistantMessageRole.ASSISTANT }
        if (idx <= 0) return
        val userIdx = (idx - 1 downTo 0).firstOrNull { currentList[it].role == AiAssistantMessageRole.USER } ?: return
        val userMsg = currentList[userIdx]
        val profile = aiAssistantProfile
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.CHAT, profile.preferredModelId)
        val modelConfig = resolvedProfile?.config?.sanitized()
        if (modelConfig == null || !modelConfig.isConfigured) {
            emitToast("请先前往「设置 → AI」填写 API 信息")
            return
        }
        val historyBeforeUser = currentList.subList(0, userIdx).filter { !it.deleted && !it.isStreaming }
        val needsDiskReload = userMsg.imagePreviews.any { it.base64Data.isBlank() && it.cachedUri.isNotBlank() }

        fun dispatchRegenerate(resolvedImages: List<AiChatImageAttachment>) {
            onMain {
                aiAssistantGenSeq += 1L
                val seq = aiAssistantGenSeq
                aiAssistantGenerationJob?.cancel()
                val now = System.currentTimeMillis()
                aiAssistantMessages = aiAssistantMessages.map { msg ->
                    if (msg.id == assistantMessageId) {
                        msg.copy(
                            content = "",
                            reasoningSummary = "",
                            toolTraces = emptyList(),
                            jumpRefs = emptyList(),
                            modelLabel = resolvedProfile.displayName,
                            inputTokens = 0,
                            outputTokens = 0,
                            contextUsedTokens = 0,
                            contextLimitTokens = 0,
                            tokensPerSecond = 0.0,
                            updatedAt = now,
                            isStreaming = true,
                        )
                    } else {
                        msg
                    }
                }
                aiAssistantGenerating = true
                aiAssistantStreamingMessageId = assistantMessageId
                aiAssistantActiveToolTraces = emptyList()
                aiAssistantStatusHint = "正在重新生成…"
                syncVirtualAiAssistantRoomAndMessages()

                launchAiAssistantAgentJob(
                    seq = seq,
                    assistantMsgId = assistantMessageId,
                    modelConfig = modelConfig,
                    modelLabel = resolvedProfile.displayName,
                    profile = profile,
                    historyBeforeUser = historyBeforeUser,
                    userText = userMsg.content,
                    userImages = resolvedImages,
                )
            }
        }

        if (needsDiskReload) {
            ioScope.launch {
                val hydrated = userMsg.imagePreviews.mapNotNull { preview ->
                    val b64 = readAiPreviewBase64FromDisk(preview)
                    if (b64.isBlank()) null else AiChatImageAttachment(
                        label = preview.label,
                        mimeType = preview.mimeType,
                        base64Data = b64,
                    )
                }
                dispatchRegenerate(hydrated)
            }
        } else {
            val images = userMsg.imagePreviews.mapNotNull {
                if (it.base64Data.isBlank()) null else AiChatImageAttachment(
                    label = it.label,
                    mimeType = it.mimeType,
                    base64Data = it.base64Data,
                )
            }
            dispatchRegenerate(images)
        }
    }

    fun runAiAssistantQuickSummary(
        targetRoomId: Long,
        rangePreset: String = "last_24h",
        focus: String = "",
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    ) {
        val targetRoom = roomById(targetRoomId) ?: return
        val rangeLabel = when (rangePreset) {
            "unread" -> "未读开始"
            "today" -> "今天"
            "this_week" -> "本周"
            else -> "近 24 小时"
        }
        val detailLabel = if (detailLevel == AiSummaryDetailLevel.DETAILED) "详细" else "精简"
        val prompt = buildString {
            append("请帮我用「").append(detailLabel).append("」模式总结「")
            append(targetRoom.roomName).append("」（room_id=").append(targetRoom.roomId)
            append("）").append(rangeLabel).append("的聊天记录，并附上关键消息的跳转链接。")
            if (focus.isNotBlank()) {
                append("重点关注：").append(focus.trim())
            }
        }
        openAiAssistantRoom()
        sendAiAssistantMessage(prompt)
    }

    fun runAiAssistantQuickSearch(
        query: String,
        targetRoomIds: List<Long> = emptyList(),
    ) {
        val q = query.trim()
        if (q.isEmpty()) return
        val scopeDesc = if (targetRoomIds.isEmpty()) {
            ""
        } else {
            val names = targetRoomIds.mapNotNull { roomById(it)?.let { r -> "${r.roomName}(room_id=${r.roomId})" } }
            if (names.isNotEmpty()) "（限定在 ${names.joinToString("、")} 中搜索）" else ""
        }
        openAiAssistantRoom()
        sendAiAssistantMessage("请帮我模糊检索聊天记录里关于「$q」的内容$scopeDesc，列出相关事件并附上原文跳转链接。")
    }

    // =========================================================================
    // 定时 AI 早报 / 晚报 / 自定义简报调度与执行
    // =========================================================================

    private fun syncAndroidBriefingWorkerSchedule() {
        val ctx = appContext ?: return
        // 当 Bifröst 服务端支持 24×7 AI 运行时，手机端不再调度后台 WorkManager 定时唤醒
        val shouldScheduleLocal = !supportsBridgeAiRuntime &&
            aiAssistantProfile.enabled &&
            aiBriefingTasks.any { it.enabled }
        AiBriefingWorker.syncSchedule(ctx, shouldScheduleLocal)
    }

    private fun startAiBriefingSchedulerLoop() {
        if (aiBriefingSchedulerStarted) return
        aiBriefingSchedulerStarted = true
        ioScope.launch {
            delay(10_000L)
            syncAndroidBriefingWorkerSchedule()
            while (true) {
                runCatching { checkAndRunDueBriefings("android_timer") }
                delay(30_000L)
            }
        }
    }

    fun saveAiBriefingTask(task: AiBriefingTask) {
        onMain {
            val now = System.currentTimeMillis()
            val clean = task.copy(
                id = task.id.trim().ifEmpty { "brief_${now}_${(Math.random() * 1000).toInt()}" },
                assistantId = aiAssistantProfile.assistantId,
                title = task.title.trim().take(64).ifEmpty { "AI 简报" },
                hour = task.hour.coerceIn(0, 23),
                minute = task.minute.coerceIn(0, 59),
                daysOfWeek = task.daysOfWeek.filter { it in 1..7 }.distinct().sorted(),
                roomIds = task.roomIds.filter { it != 0L && !AiAssistantIds.isAiAssistantRoom(it) }.distinct(),
                catchUpHours = task.catchUpHours.coerceIn(0, 72),
                updatedAt = now,
            )
            val next = (aiBriefingTasks.filterNot { it.id == clean.id } + clean)
                .sortedWith(compareBy<AiBriefingTask> { it.hour }.thenBy { it.minute }.thenBy { it.id })
            aiBriefingTasks = next
            persistAiAssistantLocalSnapshot()
            syncAndroidBriefingWorkerSchedule()
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch { bridgeClient.upsertAiBriefingTask(clean) }
            }
            emitToast("已保存定时简报「${clean.title}」(${clean.formattedTime})")
        }
    }

    fun createPresetAiBriefingTask(presetId: String) {
        val preset = DEFAULT_AI_BRIEFING_PRESETS.firstOrNull { it.id == presetId } ?: DEFAULT_AI_BRIEFING_PRESETS.first()
        val now = System.currentTimeMillis()
        val task = AiBriefingTask(
            id = "brief_${preset.id}_$now",
            assistantId = aiAssistantProfile.assistantId,
            title = preset.title,
            enabled = true,
            hour = preset.hour,
            minute = preset.minute,
            daysOfWeek = preset.daysOfWeek,
            scopeMode = AiBriefingScopeMode.UNMUTED_ROOMS,
            lookbackMode = preset.lookbackMode,
            detailLevel = preset.detailLevel,
            customFocus = preset.customFocus,
            skipWhenQuiet = true,
            catchUpHours = 6,
            updatedAt = now,
        )
        saveAiBriefingTask(task)
    }

    fun toggleAiBriefingTaskEnabled(taskId: String, enabled: Boolean) {
        val existing = aiBriefingTasks.firstOrNull { it.id == taskId } ?: return
        saveAiBriefingTask(existing.copy(enabled = enabled))
    }

    fun deleteAiBriefingTask(taskId: String) {
        onMain {
            val target = aiBriefingTasks.firstOrNull { it.id == taskId } ?: return@onMain
            aiBriefingTasks = aiBriefingTasks.filterNot { it.id == taskId }
            persistAiAssistantLocalSnapshot()
            syncAndroidBriefingWorkerSchedule()
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                ioScope.launch { bridgeClient.deleteAiBriefingTask(taskId) }
            }
            emitToast("已删除定时简报「${target.title}」")
        }
    }

    fun triggerAiBriefingNow(taskId: String, openAssistant: Boolean = false) {
        val task = aiBriefingTasks.firstOrNull { it.id == taskId } ?: return
        if (taskId in aiBriefingRunningTaskIds) {
            emitToast("「${task.title}」正在生成中…")
            return
        }
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            if (openAssistant) openAiAssistantRoom()
            ioScope.launch {
                bridgeClient.triggerAiBriefingOnBridge(taskId).onFailure { err ->
                    onMain { emitToast(err.message ?: "触发简报失败") }
                }
            }
            return
        }
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.BRIEFING)
        if (resolvedProfile == null || !resolvedProfile.isConfigured) {
            emitToast("请先在「设置 → AI」填写 API 信息")
            return
        }
        if (openAssistant) openAiAssistantRoom()
        ioScope.launch {
            executeBriefingTaskInternal(
                task = task,
                slotKey = "",
                isScheduled = false,
            )
        }
    }

    suspend fun checkAndRunDueBriefings(triggerSource: String = "timer") {
        if (supportsBridgeAiRuntime) return
        if (!aiAssistantProfile.enabled) return
        val tasksSnapshot = aiBriefingTasks.filter { it.enabled }
        if (tasksSnapshot.isEmpty()) return
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.BRIEFING)
        if (resolvedProfile == null || !resolvedProfile.isConfigured) return

        val nowMs = System.currentTimeMillis()
        for (task in tasksSnapshot) {
            if (task.id in aiBriefingRunningTaskIds) continue
            val due = AiBriefingSchedulePolicy.findDueSlot(task, nowMs = nowMs) ?: continue
            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                val claim = bridgeClient.claimAiBriefingRun(
                    taskId = task.id,
                    slotKey = due.slotKey,
                    deviceId = aiBriefingDeviceId,
                ).getOrNull()
                if (claim != null && !claim.granted) {
                    if (claim.completed) {
                        onMain {
                            aiBriefingTasks = aiBriefingTasks.map {
                                if (it.id == task.id) it.copy(lastRunSlotKey = due.slotKey) else it
                            }
                            persistAiAssistantLocalSnapshot()
                        }
                    }
                    continue
                }
            }
            executeBriefingTaskInternal(
                task = task,
                slotKey = due.slotKey,
                isScheduled = true,
            )
        }
    }

    private suspend fun executeBriefingTaskInternal(
        task: AiBriefingTask,
        slotKey: String,
        isScheduled: Boolean,
        replaceMessageId: String? = null,
    ) {
        if (isScheduled && !aiAssistantProfile.enabled) return
        val resolvedProfile = prefsState.aiConfig.resolveProfile(AiModelSlot.BRIEFING) ?: return
        val modelConfig = resolvedProfile.config.sanitized()
        if (!modelConfig.isConfigured) return

        val nowMs = System.currentTimeMillis()
        val lookbackStartMs = AiBriefingSchedulePolicy.computeLookbackStartMs(task, nowMs = nowMs)
        val excludedIds = aiAssistantProfile.excludedRoomIds.toSet()
        val targetRooms = AiBriefingSchedulePolicy.resolveTargetRooms(
            task = task,
            allRooms = rooms,
            excludedRoomIds = excludedIds,
            lookbackStartMs = lookbackStartMs,
        )

        onMain {
            aiBriefingRunningTaskIds = aiBriefingRunningTaskIds + task.id
            aiBriefingProgressByTaskId = aiBriefingProgressByTaskId + (task.id to "正在收集 ${targetRooms.size} 个会话的新消息…")
        }

        try {
            if (targetRooms.isEmpty()) {
                val statusMsg = if (task.scopeMode == AiBriefingScopeMode.SELECTED_ROOMS) {
                    "尚未选择要纳入简报的聊天"
                } else {
                    "暂无符合条件的活跃聊天"
                }
                finalizeBriefingState(
                    task = task,
                    slotKey = slotKey,
                    status = if (isScheduled && task.skipWhenQuiet) "skipped" else "error",
                    error = if (isScheduled && task.skipWhenQuiet) "" else statusMsg,
                    coveredUntilMs = if (isScheduled) nowMs else task.lastCoveredUntilMs,
                    isScheduled = isScheduled,
                )
                if (!isScheduled) onMain { emitToast("「${task.title}」：$statusMsg") }
                return
            }

            val window = AiSummaryTimeWindow(startEpochMs = lookbackStartMs, endEpochMs = nowMs)
            val targetRoomById = targetRooms.associateBy { it.roomId }
            val targetRoomIndexById = targetRooms.withIndex().associate { (i, r) -> r.roomId to i }
            val result = aiBriefingEngine.generateBriefing(
                modelConfig = modelConfig,
                task = task,
                roomIds = targetRooms.map { it.roomId },
                loadRoomInput = { targetRoomId ->
                    val targetRoom = targetRoomById[targetRoomId] ?: return@generateBriefing null
                    val pos = (targetRoomIndexById[targetRoomId] ?: 0) + 1
                    onMain {
                        aiBriefingProgressByTaskId = aiBriefingProgressByTaskId + (
                            task.id to "收集「${targetRoom.roomName}」（$pos/${targetRooms.size}）…"
                            )
                    }
                    val loaded = runCatching {
                        loadMessagesForAiSummary(
                            roomId = targetRoom.roomId,
                            range = AiSummaryRange.CUSTOM_TIME,
                            customTimeWindow = window,
                        )
                    }.getOrNull()
                    val msgs = loaded?.messages.orEmpty()
                    if (msgs.isEmpty()) null else AiBriefingRoomInput(room = targetRoom, messages = msgs)
                },
                lookbackStartMs = lookbackStartMs,
                nowMs = nowMs,
                onProgress = { statusText ->
                    onMain {
                        aiBriefingProgressByTaskId = aiBriefingProgressByTaskId + (task.id to statusText)
                    }
                },
            )

            result.onSuccess { output ->
                val finishNow = System.currentTimeMillis()
                if (output.skippedQuiet) {
                    finalizeBriefingState(
                        task = task,
                        slotKey = slotKey,
                        status = "skipped",
                        error = "",
                        coveredUntilMs = finishNow,
                        isScheduled = isScheduled,
                    )
                    if (!isScheduled) {
                        onMain { emitToast("「${task.title}」本时段暂无新消息，已静默跳过") }
                    }
                    return@onSuccess
                }

                if (isScheduled && !aiAssistantProfile.enabled) {
                    finalizeBriefingState(
                        task = task,
                        slotKey = slotKey,
                        status = "skipped",
                        error = "",
                        coveredUntilMs = task.lastCoveredUntilMs,
                        isScheduled = isScheduled,
                    )
                    return@onSuccess
                }

                val existingReplaced = replaceMessageId?.let { rid ->
                    aiAssistantMessages.firstOrNull { it.id == rid }
                }
                val briefingMsg = AiAssistantMessage(
                    id = existingReplaced?.id ?: "ai_brief_${finishNow}_${(Math.random() * 10000).toInt()}",
                    assistantId = aiAssistantProfile.assistantId,
                    role = AiAssistantMessageRole.BRIEFING,
                    content = output.markdown,
                    jumpRefs = output.jumpRefs,
                    briefingTaskId = task.id,
                    briefingTitle = task.title,
                    modelLabel = resolvedProfile.displayName,
                    inputTokens = output.inputTokens,
                    outputTokens = output.outputTokens,
                    contextUsedTokens = output.inputTokens + output.outputTokens,
                    contextLimitTokens = aiAssistantProfile.maxContextTokens,
                    tokensPerSecond = output.tokensPerSecond,
                    createdAt = existingReplaced?.createdAt ?: finishNow,
                    updatedAt = finishNow,
                )
                onMain {
                    if (!isScheduled && !aiAssistantProfile.enabled) {
                        aiAssistantProfile = aiAssistantProfile.copy(
                            enabled = true,
                            updatedAt = maxOf(finishNow, aiAssistantProfile.updatedAt + 1L),
                        )
                    }
                    aiAssistantMessages = if (existingReplaced != null) {
                        aiAssistantMessages.map { if (it.id == existingReplaced.id) briefingMsg else it }
                    } else {
                        aiAssistantMessages + briefingMsg
                    }
                    if (selectedRoomId == aiAssistantProfile.roomId && appForegroundState) {
                        aiAssistantProfile = aiAssistantProfile.copy(
                            lastReadTime = maxOf(aiAssistantProfile.lastReadTime, finishNow),
                        )
                    }
                    syncVirtualAiAssistantRoomAndMessages()
                    val virtualRoom = roomById(aiAssistantProfile.roomId)
                    val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
                    val selfName = selfAccount?.nick?.takeIf { it.isNotBlank() } ?: "我"
                    val chatMsg = briefingMsg.toChatMessage(
                        roomId = aiAssistantProfile.roomId,
                        assistantName = aiAssistantProfile.name,
                        selfUin = selfAccount?.uin ?: 0L,
                        selfName = selfName,
                    ).copy(
                        content = "📰 ${task.title}已送达（涵盖 ${output.coveredRoomCount} 个会话，共 ${output.totalMessageCount} 条新消息）",
                    )
                    val viewingAi = selectedRoomId == aiAssistantProfile.roomId
                    appContext?.let { ctx ->
                        BridgeNotificationManager.notifyIncomingMessage(
                            context = ctx,
                            room = virtualRoom,
                            message = chatMsg,
                            prefs = prefsState,
                            isForegroundViewingRoom = viewingAi && appForegroundState,
                            messageMention = MentionType.NONE,
                            effectivePriority = if (aiAssistantProfile.muted) 1 else 5,
                            effectiveNotifyMode = if (aiAssistantProfile.muted) RoomNotifyMode.RECEIVE_NO_NOTIFY else RoomNotifyMode.NOTIFY,
                            isAppForeground = appForegroundState,
                            selfName = selfName,
                            notificationMode = effectiveNotificationMode,
                            selfUin = selfAccount?.uin ?: 0L,
                            accountId = accountId,
                        )
                    }
                    if (!viewingAi && appForegroundState) {
                        emitToast("✦ 「${task.title}」已生成并送达 ${aiAssistantProfile.name}")
                    }
                }
                if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                    bridgeClient.upsertAiAssistantMessage(briefingMsg)
                }
                finalizeBriefingState(
                    task = task,
                    slotKey = slotKey,
                    status = "success",
                    error = "",
                    coveredUntilMs = finishNow,
                    isScheduled = isScheduled,
                )
            }.onFailure { err ->
                val errMsg = err.message?.takeIf { it.isNotBlank() } ?: "简报生成失败"
                finalizeBriefingState(
                    task = task,
                    slotKey = slotKey,
                    status = "error",
                    error = errMsg,
                    coveredUntilMs = task.lastCoveredUntilMs,
                    isScheduled = isScheduled,
                )
                if (!isScheduled) onMain { emitToast("「${task.title}」生成失败：$errMsg") }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val errMsg = t.message?.takeIf { it.isNotBlank() } ?: "简报执行异常"
            finalizeBriefingState(
                task = task,
                slotKey = slotKey,
                status = "error",
                error = errMsg,
                coveredUntilMs = task.lastCoveredUntilMs,
                isScheduled = isScheduled,
            )
        } finally {
            onMain {
                aiBriefingRunningTaskIds = aiBriefingRunningTaskIds - task.id
                aiBriefingProgressByTaskId = aiBriefingProgressByTaskId - task.id
            }
        }
    }

    private suspend fun finalizeBriefingState(
        task: AiBriefingTask,
        slotKey: String,
        status: String,
        error: String,
        coveredUntilMs: Long,
        isScheduled: Boolean,
    ) {
        val now = System.currentTimeMillis()
        var updatedTask: AiBriefingTask? = null
        onMain {
            aiBriefingTasks = aiBriefingTasks.map { cur ->
                if (cur.id == task.id) {
                    val next = cur.copy(
                        lastStatus = status,
                        lastError = if (status == "error") error.take(240) else "",
                        lastRunAt = now,
                        lastRunSlotKey = if (status != "error" && slotKey.isNotBlank()) slotKey else cur.lastRunSlotKey,
                        lastCoveredUntilMs = if (status != "error" && coveredUntilMs > 0L) {
                            maxOf(cur.lastCoveredUntilMs, coveredUntilMs)
                        } else {
                            cur.lastCoveredUntilMs
                        },
                        updatedAt = now,
                    )
                    updatedTask = next
                    next
                } else {
                    cur
                }
            }
            persistAiAssistantLocalSnapshot()
        }
        if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
            if (isScheduled && slotKey.isNotBlank()) {
                bridgeClient.finishAiBriefingRun(
                    taskId = task.id,
                    slotKey = slotKey,
                    deviceId = aiBriefingDeviceId,
                    status = status,
                    coveredUntilMs = coveredUntilMs,
                    error = error,
                )
            } else {
                updatedTask?.let { bridgeClient.upsertAiBriefingTask(it) }
            }
        }
    }

    private fun launchAiAssistantAgentJob(
        seq: Long,
        assistantMsgId: String,
        modelConfig: im.yunluo7.hikaria.ai.AiModelConfig,
        modelLabel: String,
        profile: AiAssistantProfile,
        historyBeforeUser: List<AiAssistantMessage>,
        userText: String,
        userImages: List<AiChatImageAttachment>,
    ) {
        aiAssistantGenerationJob = ioScope.launch {
            fun isCurrent(): Boolean = aiAssistantGenSeq == seq
            try {
                val runResult = aiAssistantAgent.runConversation(
                    modelConfig = modelConfig,
                    profile = profile,
                    historyMessages = historyBeforeUser,
                    userText = userText,
                    userImages = userImages,
                    toolHost = buildAiAssistantToolHost(),
                    onTextUpdate = { textSnapshot ->
                        onMain {
                            if (!isCurrent()) return@onMain
                            aiAssistantStatusHint = if (textSnapshot.isNotBlank()) "正在回复…" else "正在整理结果…"
                            aiAssistantMessages = aiAssistantMessages.map { msg ->
                                if (msg.id == assistantMsgId) msg.copy(content = textSnapshot) else msg
                            }
                            syncVirtualAiAssistantRoomAndMessages()
                        }
                    },
                    onReasoningUpdate = {
                        onMain {
                            if (!isCurrent()) return@onMain
                            if (aiAssistantStatusHint == "正在思考…" || aiAssistantStatusHint.isBlank()) {
                                aiAssistantStatusHint = "正在深度思考…"
                            }
                        }
                    },
                    onToolTracesUpdate = { traces ->
                        onMain {
                            if (!isCurrent()) return@onMain
                            aiAssistantActiveToolTraces = traces
                            val running = traces.lastOrNull { it.status == AiToolTraceStatus.RUNNING }
                            aiAssistantStatusHint = running?.label?.let { "正在$it…" } ?: "正在整理工具结果…"
                            aiAssistantMessages = aiAssistantMessages.map { msg ->
                                if (msg.id == assistantMsgId) msg.copy(toolTraces = traces) else msg
                            }
                            syncVirtualAiAssistantRoomAndMessages()
                        }
                    },
                    drainSteerMessages = {
                        synchronized(aiAssistantSteerQueueLock) {
                            if (aiAssistantSteerInbox.isEmpty()) {
                                emptyList()
                            } else {
                                val drained = ArrayList<AiPendingFollowUp>(aiAssistantSteerInbox.size)
                                while (aiAssistantSteerInbox.isNotEmpty()) {
                                    drained.add(aiAssistantSteerInbox.removeFirst())
                                }
                                drained
                            }
                        }
                    },
                    onSteerInjected = { steeredItems ->
                        onMain {
                            if (!isCurrent()) return@onMain
                            val dropIds = steeredItems.map { it.id }.toHashSet()
                            aiAssistantPendingSteerMessages = aiAssistantPendingSteerMessages.filterNot { it.id in dropIds }
                            val baseNow = System.currentTimeMillis()
                            val newUserMsgs = steeredItems.mapIndexed { idx, item ->
                                val ts = baseNow + idx.toLong()
                                AiAssistantMessage(
                                    id = "ai_u_steer_${ts}_${(Math.random() * 10000).toInt()}",
                                    assistantId = profile.assistantId,
                                    role = AiAssistantMessageRole.USER,
                                    content = item.text.ifBlank { "[图片]" },
                                    imagePreviews = item.images.take(4).map { img ->
                                        AiAssistantImagePreview(img.label, img.mimeType, img.base64Data)
                                    },
                                    createdAt = ts,
                                    updatedAt = ts,
                                )
                            }
                            val replyTs = baseNow + steeredItems.size.toLong() + 1L
                            val list = aiAssistantMessages.toMutableList()
                            val streamIdx = list.indexOfFirst { it.id == assistantMsgId }
                            if (streamIdx >= 0) {
                                val shifted = list[streamIdx].copy(createdAt = replyTs, updatedAt = replyTs)
                                list[streamIdx] = shifted
                                list.addAll(streamIdx, newUserMsgs)
                            } else {
                                list.addAll(newUserMsgs)
                            }
                            aiAssistantMessages = list
                            aiAssistantStatusHint = "已吸收插话引导，继续思考…"
                            syncVirtualAiAssistantRoomAndMessages()
                            persistAiAssistantLocalSnapshot()
                            scheduleAiAssistantImageOffload()
                            if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                                ioScope.launch {
                                    newUserMsgs.forEach {
                                        bridgeClient.upsertAiAssistantMessage(
                                            prepareAiMessageForRemoteSync(it, reloadOffloadedFromDisk = false),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    onPhaseChanged = { executingTools ->
                        aiAssistantExecutingTools = executingTools
                    },
                )
                onMain {
                    if (!isCurrent()) return@onMain
                    val finishNow = System.currentTimeMillis()
                    var finalMessage: AiAssistantMessage? = null
                    runResult.onSuccess { res ->
                        aiAssistantMessages = aiAssistantMessages.map { msg ->
                            if (msg.id == assistantMsgId) {
                                val nextMsg = msg.copy(
                                    content = res.text,
                                    reasoningSummary = res.reasoningText,
                                    toolTraces = res.toolTraces,
                                    jumpRefs = res.jumpRefs,
                                    modelLabel = modelLabel,
                                    inputTokens = res.inputTokens,
                                    outputTokens = res.outputTokens,
                                    contextUsedTokens = res.contextUsedTokens,
                                    contextLimitTokens = res.contextLimitTokens,
                                    tokensPerSecond = res.tokensPerSecond,
                                    updatedAt = finishNow,
                                    isStreaming = false,
                                )
                                finalMessage = nextMsg
                                nextMsg
                            } else {
                                msg
                            }
                        }
                    }.onFailure { err ->
                        val errText = err.message?.takeIf { it.isNotBlank() } ?: "生成失败，请检查 AI 模型配置"
                        aiAssistantMessages = aiAssistantMessages.map { msg ->
                            if (msg.id == assistantMsgId) {
                                val nextMsg = msg.copy(
                                    content = "⚠️ 回复失败：$errText",
                                    updatedAt = finishNow,
                                    isStreaming = false,
                                )
                                finalMessage = nextMsg
                                nextMsg
                            } else {
                                msg
                            }
                        }
                    }
                    aiAssistantExecutingTools = false
                    aiAssistantGenerating = false
                    aiAssistantStreamingMessageId = null
                    aiAssistantStatusHint = ""
                    aiAssistantActiveToolTraces = emptyList()
                    synchronized(aiAssistantSteerQueueLock) { aiAssistantSteerInbox.clear() }
                    aiAssistantPendingSteerMessages = emptyList()
                    if (selectedRoomId == aiAssistantProfile.roomId) {
                        aiAssistantProfile = aiAssistantProfile.copy(
                            lastReadTime = maxOf(aiAssistantProfile.lastReadTime, finishNow),
                        )
                    }
                    syncVirtualAiAssistantRoomAndMessages()
                    persistAiAssistantLocalSnapshot()
                    finalMessage?.let { msg ->
                        if (bridgeClient.isConnected && supportsBridgeAiAssistantSync) {
                            ioScope.launch { bridgeClient.upsertAiAssistantMessage(msg) }
                        }
                    }
                    val nextQueued = aiAssistantQueuedMessages.firstOrNull()
                    if (nextQueued != null && aiAssistantProfile.enabled) {
                        aiAssistantQueuedMessages = aiAssistantQueuedMessages.drop(1)
                        dispatchAiAssistantTurn(nextQueued.text, nextQueued.images)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun buildAiAssistantToolHost(): AiAssistantToolHost = object : AiAssistantToolHost {
        override fun listVisibleRooms(excludedRoomIds: Set<Long>): List<Room> =
            rooms.filter { !AiAssistantIds.isAiAssistantRoom(it.roomId) && it.roomId !in excludedRoomIds }

        override suspend fun loadRoomMessages(
            roomId: Long,
            startTimeMs: Long?,
            endTimeMs: Long?,
            limit: Int,
        ): List<Message> {
            val localStore = cacheStore
            val fromDb = if (localStore != null) {
                if (startTimeMs != null) {
                    localStore.loadMessagesInRange(roomId, startTimeMs, endTimeMs)
                } else {
                    localStore.loadRecentMessages(roomId, limit)
                }
            } else {
                emptyList()
            }
            val inMem = messagesByRoom[roomId].orEmpty().filter { msg ->
                !msg.deleted &&
                    (startTimeMs == null || msg.time >= startTimeMs) &&
                    (endTimeMs == null || msg.time <= endTimeMs)
            }
            var combined = MessageWindowReducer.sortAndDedupe(fromDb + inMem).filterNot { it.deleted }
            if (combined.isEmpty() && bridgeClient.isConnected) {
                val remote = bridgeClient.fetchMessages(roomId).getOrNull().orEmpty()
                combined = MessageWindowReducer.sortAndDedupe(remote).filter { msg ->
                    !msg.deleted &&
                        (startTimeMs == null || msg.time >= startTimeMs) &&
                        (endTimeMs == null || msg.time <= endTimeMs)
                }
            }
            return combined.takeLast(limit)
        }

        override suspend fun summarizeRoom(
            roomId: Long,
            rangePreset: String,
            startTimeMs: Long?,
            endTimeMs: Long?,
            focus: String,
            detailLevel: AiSummaryDetailLevel,
        ): Result<AiToolSummaryOutput> = runCatching {
            val room = roomById(roomId) ?: error("找不到会话 $roomId")
            val summaryModel = prefsState.aiConfig.resolveModel(AiModelSlot.SUMMARY).sanitized()
            if (!summaryModel.isConfigured) error("尚未配置消息总结模型")
            val range = when (rangePreset) {
                "unread" -> AiSummaryRange.FROM_UNREAD
                "today" -> AiSummaryRange.TODAY
                "this_week", "last_7d" -> AiSummaryRange.THIS_WEEK
                else -> AiSummaryRange.LAST_24_HOURS
            }
            val loaded = loadMessagesForAiSummary(roomId = roomId, range = range)
            val prepared = AiMessageSummaryEngine.prepareTranscript(
                roomName = room.roomName,
                isGroup = room.isGroup,
                messages = loaded.messages,
                range = range,
                unreadContext = loaded.unreadContext,
                customTimeWindow = loaded.customTimeWindow,
            )
            if (prepared.refs.isEmpty()) {
                return@runCatching AiToolSummaryOutput(
                    roomId = roomId,
                    roomName = room.roomName,
                    messageCount = 0,
                    rangeLabel = range.label,
                    summaryMarkdown = "该时间范围内暂无可总结的消息。",
                )
            }
            val finalPrompt = if (prepared.chunks.size <= 1) {
                AiMessageSummaryEngine.buildUserPrompt(prepared = prepared, focusHint = focus)
            } else {
                val mapSys = AiMessageSummaryEngine.buildChunkMapSystemPrompt(detailLevel)
                val chunkOutputs = prepared.chunks.map { chunk ->
                    val chunkText = aiChatClient.streamChatCompletion(
                        config = summaryModel,
                        systemPrompt = mapSys,
                        userPrompt = AiMessageSummaryEngine.buildChunkMapUserPrompt(prepared, chunk, focus),
                        onDelta = {},
                    ).getOrThrow()
                    chunk to chunkText
                }
                AiMessageSummaryEngine.buildMergeReduceUserPrompt(prepared, chunkOutputs, focus, detailLevel)
            }
            val rawMd = aiChatClient.streamChatCompletion(
                config = summaryModel,
                systemPrompt = AiMessageSummaryEngine.buildSystemPrompt(detailLevel),
                userPrompt = finalPrompt,
                onDelta = {},
            ).getOrThrow()

            val jumpRefs = ArrayList<AiMessageJumpRef>()
            val linkedMd = Regex("\\[#(\\d+)]").replace(rawMd) { m ->
                val idx = m.groupValues[1].toIntOrNull()
                val ref = idx?.let { prepared.refByIndex[it] }
                if (ref != null) {
                    val jumpUrl = AiAssistantIds.buildJumpUrl(roomId, ref.messageId)
                    jumpRefs.add(
                        AiMessageJumpRef(
                            roomId = roomId,
                            roomName = room.roomName,
                            messageId = ref.messageId,
                            label = "${room.roomName} · ${ref.senderName}",
                            preview = ref.snippet.take(80),
                        ),
                    )
                    "[${room.roomName}·#$idx]($jumpUrl)"
                } else {
                    m.value
                }
            }
            AiToolSummaryOutput(
                roomId = roomId,
                roomName = room.roomName,
                messageCount = prepared.refs.size,
                rangeLabel = prepared.timeSpanLabel.ifBlank { range.label },
                summaryMarkdown = linkedMd,
                jumpRefs = jumpRefs.distinctBy { "${it.roomId}:${it.messageId}" },
            )
        }

        override suspend fun searchHistory(
            query: String,
            roomIds: List<Long>,
        ): Result<AiToolSearchOutput> = runCatching {
            val searchModel = prefsState.aiConfig.resolveModel(AiModelSlot.SEARCH).sanitized()
            if (!searchModel.isConfigured) error("尚未配置 AI 检索模型")
            val excluded = aiAssistantProfile.excludedRoomIds.toSet()
            val visibleRooms = rooms.filter { !AiAssistantIds.isAiAssistantRoom(it.roomId) && it.roomId !in excluded }
            val roomLookup = visibleRooms.associateBy { it.roomId }
            val pinned = roomIds.filter { it in roomLookup }.distinct().take(6)

            val planRaw = aiChatClient.streamChatCompletion(
                config = searchModel,
                systemPrompt = AiChatSearchEngine.buildPlanSystemPrompt(),
                userPrompt = AiChatSearchEngine.buildPlanUserPrompt(query, visibleRooms, pinned),
                temperature = 0.15,
                maxTokens = null,
                onDelta = {},
            ).getOrThrow()
            val plan = AiChatSearchEngine.parseQueryPlan(planRaw, query, roomLookup.keys)
            val effectiveRoomIds = if (pinned.isNotEmpty()) pinned else plan.roomIds
            val senderIds = resolveSenderIdsForAiSearch(plan.senderHints, contacts, visibleRooms)
            var batch = recallAiSearchClusters(
                keywords = plan.keywords,
                roomIds = effectiveRoomIds,
                senderIds = senderIds,
                startTime = plan.startTimeMs,
                endTime = plan.endTimeMs,
                roomLookup = roomLookup,
            )
            if (batch.clusters.isEmpty()) {
                val retryKws = (plan.broadKeywords + AiChatSearchEngine.extractFallbackTerms(query) + plan.keywords)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .take(12)
                if (retryKws.isNotEmpty()) {
                    batch = recallAiSearchClusters(
                        keywords = retryKws,
                        roomIds = pinned,
                        senderIds = emptyList(),
                        startTime = null,
                        endTime = null,
                        roomLookup = roomLookup,
                    )
                }
            }
            if (batch.clusters.isEmpty()) {
                return@runCatching AiToolSearchOutput(query = query, hits = emptyList(), note = "未检索到匹配的聊天记录")
            }
            val rerankInput = AiChatSearchEngine.prepareRerankContext(batch.clusters, roomLookup)
            val rerankRaw = aiChatClient.streamChatCompletion(
                config = searchModel,
                systemPrompt = AiChatSearchEngine.buildRerankSystemPrompt(),
                userPrompt = AiChatSearchEngine.buildRerankUserPrompt(query, plan, rerankInput),
                temperature = 0.2,
                maxTokens = null,
                onDelta = {},
            ).getOrThrow()
            val outcome = AiChatSearchEngine.parseRerankResult(rerankRaw, rerankInput)
            AiToolSearchOutput(query = query, hits = outcome.matches, note = outcome.summary)
        }

        override suspend fun loadMessageContext(
            roomId: Long,
            messageId: String,
            before: Int,
            after: Int,
        ): List<Message> {
            val remote = if (bridgeClient.isConnected) {
                bridgeClient.fetchMessagesAround(roomId, messageId, before, after).getOrNull().orEmpty()
            } else {
                emptyList()
            }
            if (remote.isNotEmpty()) return remote
            val localStore = cacheStore ?: return emptyList()
            return localStore.loadMessagesAround(roomId, messageId, before, after)
        }
    }
    var aiChatSearchMode by mutableStateOf(false)
        private set
    var aiChatSearchTargetRoomIds by mutableStateOf<List<Long>>(emptyList())
        private set
    var aiChatSearchState by mutableStateOf(AiChatSearchState())
        private set
    private var aiChatSearchJob: Job? = null
    private var aiChatSearchSeq: Long = 0L

    fun updateAiChatSearchMode(enabled: Boolean) {
        onMain {
            if (aiChatSearchMode == enabled) return@onMain
            aiChatSearchMode = enabled
            if (enabled) {
                clearChatListMessageSearch()
            } else {
                aiChatSearchSeq += 1L
                aiChatSearchJob?.cancel()
                aiChatSearchJob = null
                aiChatSearchTargetRoomIds = emptyList()
                aiChatSearchState = AiChatSearchState()
            }
        }
    }

    fun toggleAiChatSearchMode() = updateAiChatSearchMode(!aiChatSearchMode)

    fun toggleAiChatSearchTargetRoom(roomId: Long) {
        if (roomId == 0L) return
        onMain {
            aiChatSearchTargetRoomIds = if (roomId in aiChatSearchTargetRoomIds) {
                aiChatSearchTargetRoomIds.filterNot { it == roomId }
            } else {
                (aiChatSearchTargetRoomIds + roomId).distinct().take(6)
            }
        }
    }

    fun clearAiChatSearchTargetRooms() {
        onMain {
            if (aiChatSearchTargetRoomIds.isNotEmpty()) {
                aiChatSearchTargetRoomIds = emptyList()
            }
        }
    }

    fun updateAiChatSearchTargetRooms(roomIds: List<Long>) {
        onMain {
            aiChatSearchTargetRoomIds = roomIds.filter { it != 0L }.distinct().take(6)
        }
    }

    fun stopAiChatSearch() {
        onMain {
            val serverId = activeServerAiSearchId
            activeServerAiSearchId = null
            if (serverId != null && bridgeClient.isConnected && supportsBridgeAiRuntime) {
                bridgeClient.stopAiSearchOnBridge(serverId)
            }
            aiChatSearchSeq += 1L
            aiChatSearchJob?.cancel()
            aiChatSearchJob = null
            if (aiChatSearchState.isRunning) {
                aiChatSearchState = aiChatSearchState.copy(
                    phase = if (aiChatSearchState.matches.isNotEmpty()) AiChatSearchPhase.COMPLETED else AiChatSearchPhase.IDLE,
                    statusDetail = "",
                )
            }
        }
    }

    fun clearAiChatSearch() {
        onMain {
            val serverId = activeServerAiSearchId
            activeServerAiSearchId = null
            if (serverId != null && bridgeClient.isConnected && supportsBridgeAiRuntime) {
                bridgeClient.stopAiSearchOnBridge(serverId)
            }
            aiChatSearchSeq += 1L
            aiChatSearchJob?.cancel()
            aiChatSearchJob = null
            aiChatSearchState = AiChatSearchState()
        }
    }

    fun runAiChatSearch(rawQuery: String = roomQuery) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return
        val pinnedRoomIds = aiChatSearchTargetRoomIds.filter { it != 0L && !AiAssistantIds.isAiAssistantRoom(it) }.distinct().take(6)
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            onMain {
                activeServerAiSearchId?.let { bridgeClient.stopAiSearchOnBridge(it) }
                val searchId = "s_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}"
                activeServerAiSearchId = searchId
                aiChatSearchSeq += 1L
                aiChatSearchJob?.cancel()
                aiChatSearchState = AiChatSearchState(
                    query = q,
                    phase = AiChatSearchPhase.PLANNING,
                    statusDetail = "正在 Bifröst 服务端理解描述并拆解搜索线索…",
                    targetRoomIds = pinnedRoomIds,
                )
                aiChatSearchJob = ioScope.launch {
                    bridgeClient.runAiSearchOnBridge(searchId, q, pinnedRoomIds).fold(
                        onSuccess = { finalProg ->
                            onMain { applyServerAiSearchProgress(finalProg) }
                        },
                        onFailure = { err ->
                            onMain {
                                if (activeServerAiSearchId != searchId) return@onMain
                                aiChatSearchState = aiChatSearchState.copy(
                                    phase = AiChatSearchPhase.FAILED,
                                    statusDetail = "",
                                    errorMessage = err.message ?: "AI 检索失败",
                                )
                            }
                        },
                    )
                }
            }
            return
        }
        val modelConfig = prefsState.aiConfig.resolveModel(AiModelSlot.SEARCH).sanitized()
        if (!modelConfig.isConfigured) {
            onMain {
                aiChatSearchState = AiChatSearchState(
                    query = q,
                    phase = AiChatSearchPhase.FAILED,
                    errorMessage = "尚未配置 AI 接口，请先前往「设置 → AI」填写 API 信息",
                )
            }
            return
        }

        val roomsSnapshot = rooms.filterNot { AiAssistantIds.isAiAssistantRoom(it.roomId) }
        val contactsSnapshot = contacts
        val roomLookup = roomsSnapshot.associateBy { it.roomId }

        onMain {
            val seq = ++aiChatSearchSeq
            aiChatSearchJob?.cancel()
            aiChatSearchState = AiChatSearchState(
                query = q,
                phase = AiChatSearchPhase.PLANNING,
                statusDetail = "正在理解描述并拆解搜索线索…",
                targetRoomIds = pinnedRoomIds,
            )
            aiChatSearchJob = ioScope.launch {
                fun isCurrent(): Boolean = aiChatSearchSeq == seq
                try {
                    val planRaw = aiChatClient.streamChatCompletion(
                        config = modelConfig,
                        systemPrompt = AiChatSearchEngine.buildPlanSystemPrompt(),
                        userPrompt = AiChatSearchEngine.buildPlanUserPrompt(q, roomsSnapshot, pinnedRoomIds),
                        temperature = 0.15,
                        maxTokens = null,
                        onDelta = {},
                    ).getOrElse { err -> throw err }

                    val plan = AiChatSearchEngine.parseQueryPlan(
                        rawResponse = planRaw,
                        originalQuery = q,
                        knownRoomIds = roomLookup.keys,
                    )
                    val effectiveRoomIds = if (pinnedRoomIds.isNotEmpty()) pinnedRoomIds else plan.roomIds
                    val resolvedSenderIds = resolveSenderIdsForAiSearch(plan.senderHints, contactsSnapshot, roomsSnapshot)

                    onMain {
                        if (!isCurrent()) return@onMain
                        val previewKws = plan.keywords.take(4).joinToString(" / ")
                        aiChatSearchState = aiChatSearchState.copy(
                            phase = AiChatSearchPhase.RECALLING,
                            intent = plan.intent,
                            keywords = plan.keywords,
                            statusDetail = if (previewKws.isNotBlank()) {
                                "正在检索「$previewKws」等线索…"
                            } else {
                                "正在检索相关聊天记录…"
                            },
                        )
                    }

                    var batch = recallAiSearchClusters(
                        keywords = plan.keywords,
                        roomIds = effectiveRoomIds,
                        senderIds = resolvedSenderIds,
                        startTime = plan.startTimeMs,
                        endTime = plan.endTimeMs,
                        roomLookup = roomLookup,
                    )

                    if (batch.clusters.isEmpty()) {
                        val broadTerms = (plan.broadKeywords + AiChatSearchEngine.extractFallbackTerms(q))
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { it.lowercase() }
                            .take(12)
                        val hadNarrowFilters = (pinnedRoomIds.isEmpty() && plan.roomIds.isNotEmpty()) ||
                            resolvedSenderIds.isNotEmpty() ||
                            plan.startTimeMs != null || plan.endTimeMs != null
                        if (broadTerms.isNotEmpty() || hadNarrowFilters) {
                            val retryKws = (broadTerms + plan.keywords).distinctBy { it.lowercase() }.take(12)
                            onMain {
                                if (!isCurrent()) return@onMain
                                aiChatSearchState = aiChatSearchState.copy(
                                    keywords = retryKws,
                                    statusDetail = "首轮未命中，正在放宽线索二次检索…",
                                )
                            }
                            batch = recallAiSearchClusters(
                                keywords = retryKws,
                                roomIds = pinnedRoomIds,
                                senderIds = emptyList(),
                                startTime = null,
                                endTime = null,
                                roomLookup = roomLookup,
                            )
                        }
                    }

                    if (batch.clusters.isEmpty()) {
                        onMain {
                            if (!isCurrent()) return@onMain
                            aiChatSearchState = aiChatSearchState.copy(
                                phase = AiChatSearchPhase.COMPLETED,
                                statusDetail = "",
                                summary = "未检索到相关聊天片段，可以换个更贴近当时聊法或补充具体对象的描述再试试。",
                                matches = emptyList(),
                                candidateClusterCount = 0,
                                totalHitCount = 0,
                                searchSourceLabel = batch.sourceLabel,
                                errorMessage = null,
                            )
                        }
                        return@launch
                    }

                    onMain {
                        if (!isCurrent()) return@onMain
                        aiChatSearchState = aiChatSearchState.copy(
                            phase = AiChatSearchPhase.RERANKING,
                            candidateClusterCount = batch.clusters.size,
                            totalHitCount = batch.totalHits,
                            searchSourceLabel = batch.sourceLabel,
                            statusDetail = "已召回 ${batch.clusters.size} 段候选对话（${batch.totalHits} 条命中），AI 正在语义精排…",
                        )
                    }

                    val rerankInput = AiChatSearchEngine.prepareRerankContext(
                        clusters = batch.clusters,
                        roomLookup = roomLookup,
                    )
                    val rerankRaw = aiChatClient.streamChatCompletion(
                        config = modelConfig,
                        systemPrompt = AiChatSearchEngine.buildRerankSystemPrompt(),
                        userPrompt = AiChatSearchEngine.buildRerankUserPrompt(q, plan, rerankInput),
                        temperature = 0.2,
                        maxTokens = null,
                        onDelta = {},
                    ).getOrElse { err -> throw err }

                    val outcome = AiChatSearchEngine.parseRerankResult(rerankRaw, rerankInput)
                    onMain {
                        if (!isCurrent()) return@onMain
                        aiChatSearchState = aiChatSearchState.copy(
                            phase = AiChatSearchPhase.COMPLETED,
                            statusDetail = "",
                            summary = outcome.summary,
                            matches = outcome.matches,
                            errorMessage = null,
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    val msg = t.message?.takeIf { it.isNotBlank() } ?: "AI 检索失败"
                    onMain {
                        if (!isCurrent()) return@onMain
                        aiChatSearchState = aiChatSearchState.copy(
                            phase = AiChatSearchPhase.FAILED,
                            statusDetail = "",
                            errorMessage = msg,
                        )
                    }
                }
            }
        }
    }

    private fun resolveSenderIdsForAiSearch(
        hints: List<String>,
        contactsSnapshot: List<ContactItem>,
        roomsSnapshot: List<Room>,
    ): List<Long> {
        if (hints.isEmpty()) return emptyList()
        val out = LinkedHashSet<Long>()
        for (rawHint in hints) {
            val h = rawHint.trim()
            if (h.isEmpty()) continue
            h.toLongOrNull()?.takeIf { it > 0L }?.let {
                out.add(it)
                continue
            }
            for (c in contactsSnapshot) {
                if (c.isGroup || c.id <= 0L) continue
                if (c.name.contains(h, ignoreCase = true) || c.remark.contains(h, ignoreCase = true)) {
                    out.add(c.id)
                    if (out.size >= 4) return out.toList()
                }
            }
            for (r in roomsSnapshot) {
                if (r.isGroup || r.roomId <= 0L) continue
                if (r.roomName.contains(h, ignoreCase = true)) {
                    out.add(r.roomId)
                    if (out.size >= 4) return out.toList()
                }
            }
        }
        return out.take(4)
    }

    private suspend fun recallAiSearchClusters(
        keywords: List<String>,
        roomIds: List<Long>,
        senderIds: List<Long>,
        startTime: Long?,
        endTime: Long?,
        roomLookup: Map<Long, Room>,
    ): AiMultiSearchBatchResult {
        if (bridgeClient.isConnected && bridgeClient.supportsMultiKeywordSearch()) {
            val remote = bridgeClient.searchMessagesMulti(
                keywords = keywords,
                roomIds = roomIds,
                senderIds = senderIds,
                startTime = startTime,
                endTime = endTime,
                perKeywordLimit = if (roomIds.isNotEmpty()) 55 else 40,
                maxClusters = 16,
                contextBefore = 3,
                contextAfter = 3,
            ).getOrNull()
            if (remote != null) return remote
        }

        val startedAt = System.currentTimeMillis()
        val hitsByKeyword = LinkedHashMap<String, MutableList<Message>>()
        val terms = keywords.ifEmpty { listOf("") }.take(12)
        val targetRooms = if (roomIds.isNotEmpty()) roomIds.take(4) else listOf(0L)
        val targetSender = senderIds.firstOrNull()

        val localDb = cacheStore
        if (localDb != null) {
            for (term in terms) {
                currentCoroutineContext().ensureActive()
                val bucket = hitsByKeyword.getOrPut(term) { ArrayList() }
                for (rid in targetRooms) {
                    val found = localDb.searchMessagesLocal(
                        roomId = rid,
                        keyword = term,
                        senderId = targetSender,
                        startTime = startTime,
                        endTime = endTime,
                        limit = 35,
                    )
                    bucket.addAll(found)
                }
            }
        }

        var usedRemoteFallback = false
        if (bridgeClient.isConnected) {
            for (term in terms.take(4)) {
                currentCoroutineContext().ensureActive()
                val bucket = hitsByKeyword.getOrPut(term) { ArrayList() }
                for (rid in targetRooms.take(2)) {
                    val remoteHits = bridgeClient.searchMessagesRemote(
                        roomId = rid,
                        keyword = term,
                        offset = 0,
                        senderId = targetSender,
                        startTime = startTime,
                        endTime = endTime,
                    ).getOrNull().orEmpty()
                    if (remoteHits.isNotEmpty()) {
                        usedRemoteFallback = true
                        bucket.addAll(remoteHits)
                    }
                }
            }
        }

        val rawClusters = AiChatSearchEngine.clusterLocalMessages(
            hitsByKeyword = hitsByKeyword,
            roomLookup = roomLookup,
            maxClusters = 14,
        )
        val expanded = ArrayList<AiSearchClusterCandidate>(rawClusters.size)
        for ((idx, cluster) in rawClusters.withIndex()) {
            currentCoroutineContext().ensureActive()
            var contextMsgs = localDb?.loadMessagesAround(
                roomId = cluster.roomId,
                messageId = cluster.anchorMessageId,
                before = 3,
                after = 3,
            ).orEmpty()
            if (contextMsgs.size <= 1 && bridgeClient.isConnected && idx < 6) {
                val remoteAround = bridgeClient.fetchMessagesAround(
                    roomId = cluster.roomId,
                    messageId = cluster.anchorMessageId,
                    before = 3,
                    after = 3,
                ).getOrNull().orEmpty()
                if (remoteAround.isNotEmpty()) contextMsgs = remoteAround
            }
            val merged = MessageWindowReducer.sortAndDedupe(contextMsgs + cluster.messages).take(12)
            expanded.add(cluster.copy(messages = merged.ifEmpty { cluster.messages }))
        }

        val totalUniqueHits = hitsByKeyword.values.flatten().map { "${it.roomId}:${it.id}" }.toSet().size
        return AiMultiSearchBatchResult(
            indexReady = false,
            totalHits = totalUniqueHits,
            elapsedMs = System.currentTimeMillis() - startedAt,
            clusters = expanded,
            sourceLabel = if (usedRemoteFallback) "本地缓存 + 云端兼容检索" else "本地聊天缓存",
        )
    }

    var aiSummaryStatesByRoom by mutableStateOf<Map<Long, AiSummaryRoomState>>(emptyMap())
        private set
    var pendingOpenAiSummaryRoomId by mutableStateOf<Long?>(null)
        private set
    private val aiSummaryJobsByRoom = HashMap<Long, Job>()
    private val aiSummaryRunSeqByRoom = HashMap<Long, Long>()
    private val openAiSummaryDialogRooms = HashSet<Long>()

    var aiForwardSummaryStatesByKey by mutableStateOf<Map<String, AiForwardSummaryState>>(emptyMap())
        private set
    var activeForwardSummaryDialog by mutableStateOf<AiForwardSummaryRequest?>(null)
        private set
    private val aiForwardSummaryJobsByKey = HashMap<String, Job>()
    private val aiForwardSummaryRunSeqByKey = HashMap<String, Long>()
    private val openAiForwardSummaryKeys = HashSet<String>()

    fun aiForwardSummaryStateFor(summaryKey: String): AiForwardSummaryState? = aiForwardSummaryStatesByKey[summaryKey]

    fun aiForwardSummaryStateFor(card: ForwardCardInfo): AiForwardSummaryState? =
        aiForwardSummaryStatesByKey[AiForwardSummaryKey.of(card)]

    fun activeBackgroundForwardSummaryForRoom(roomId: Long): AiForwardSummaryState? {
        val visible = aiForwardSummaryStatesByKey.values.filter { state ->
            state.shouldShowStatusBanner && state.summaryKey !in openAiForwardSummaryKeys
        }
        return visible
            .filter { it.sourceRoomId == roomId }
            .maxByOrNull { it.updatedAtMs }
            ?: visible.maxByOrNull { it.updatedAtMs }
    }

    fun openAiForwardSummaryDialog(
        card: ForwardCardInfo,
        sourceRoomId: Long = 0L,
        sourceRoomName: String = "",
        autoStart: Boolean = false,
    ) {
        onMain {
            val resolvedRoomName = sourceRoomName.ifBlank {
                if (sourceRoomId != 0L) roomById(sourceRoomId)?.roomName.orEmpty() else ""
            }
            activeForwardSummaryDialog = AiForwardSummaryRequest(
                card = card,
                sourceRoomId = sourceRoomId,
                sourceRoomName = resolvedRoomName,
                autoStart = autoStart,
            )
            val key = AiForwardSummaryKey.of(card)
            dismissAiForwardSummaryRoomListNotice(key)
        }
    }

    fun closeAiForwardSummaryDialog() {
        onMain {
            activeForwardSummaryDialog = null
        }
    }

    fun setAiForwardSummaryDialogVisible(summaryKey: String, visible: Boolean) {
        onMain {
            if (visible) {
                openAiForwardSummaryKeys.add(summaryKey)
                val existing = aiForwardSummaryStatesByKey[summaryKey]
                if (existing != null && (existing.hasUnseenCompletion || existing.hasRoomListNotice)) {
                    aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                        summaryKey to existing.copy(
                            hasUnseenCompletion = false,
                            hasRoomListNotice = false,
                        )
                        )
                }
            } else {
                openAiForwardSummaryKeys.remove(summaryKey)
            }
        }
    }

    fun dismissAiForwardSummaryBanner(summaryKey: String) {
        onMain {
            val existing = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
            if (existing.hasUnseenCompletion || existing.hasRoomListNotice) {
                aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                    summaryKey to existing.copy(
                        hasUnseenCompletion = false,
                        hasRoomListNotice = false,
                    )
                    )
            }
        }
    }

    fun dismissAiForwardSummaryRoomListNotice(summaryKey: String) {
        onMain {
            val existing = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
            if (existing.hasRoomListNotice) {
                aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                    summaryKey to existing.copy(hasRoomListNotice = false)
                    )
            }
        }
    }

    fun stopAiForwardSummary(summaryKey: String) {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.stopAiForwardSummaryOnBridge(summaryKey) }
            return
        }
        onMain {
            aiForwardSummaryRunSeqByKey[summaryKey] = (aiForwardSummaryRunSeqByKey[summaryKey] ?: 0L) + 1L
            aiForwardSummaryJobsByKey.remove(summaryKey)?.cancel()
            val current = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
            if (current.isRunning) {
                val nextPhase = if (current.hasContent) AiSummaryTaskPhase.STOPPED else AiSummaryTaskPhase.IDLE
                aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                    summaryKey to current.copy(
                        phase = nextPhase,
                        statusDetail = "",
                        hasUnseenCompletion = false,
                        hasRoomListNotice = false,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    )
            }
        }
    }

    fun startAiForwardSummary(
        card: ForwardCardInfo,
        sourceRoomId: Long = 0L,
        sourceRoomName: String = "",
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
        includeImages: Boolean = false,
        focusHint: String = "",
    ) {
        val cleanResId = card.resId.trim()
        if (cleanResId.isEmpty()) {
            emitToast("无效的合并转发标识")
            return
        }
        val cleanCard = card.copy(
            resId = cleanResId,
            fileName = card.fileName.trim().ifEmpty { "MultiMsg" },
            title = card.title.trim().ifEmpty { "聊天记录" },
        )
        val summaryKey = AiForwardSummaryKey.of(cleanCard)
        val cleanFocus = focusHint.trim()
        val resolvedRoomName = sourceRoomName.ifBlank {
            if (sourceRoomId != 0L) roomById(sourceRoomId)?.roomName.orEmpty() else ""
        }

        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch {
                bridgeClient.startAiForwardSummaryOnBridge(
                    card = cleanCard,
                    sourceRoomId = sourceRoomId,
                    sourceRoomName = resolvedRoomName,
                    detailLevel = detailLevel,
                    includeImages = includeImages,
                    focusHint = cleanFocus,
                ).onFailure { err ->
                    onMain { emitToast(err.message ?: "启动合并转发总结失败") }
                }
            }
            return
        }

        val modelConfig = prefsState.aiConfig.resolveModel(AiModelSlot.SUMMARY).sanitized()
        if (!modelConfig.isConfigured) {
            emitToast("请先前往「设置 → AI」填写 API 信息")
            return
        }

        onMain {
            val seq = (aiForwardSummaryRunSeqByKey[summaryKey] ?: 0L) + 1L
            aiForwardSummaryRunSeqByKey[summaryKey] = seq
            aiForwardSummaryJobsByKey.remove(summaryKey)?.cancel()
            aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                summaryKey to AiForwardSummaryState(
                    summaryKey = summaryKey,
                    resId = cleanCard.resId,
                    fileName = cleanCard.fileName,
                    nestedFileName = cleanCard.nestedFileName,
                    fallbackResId = cleanCard.fallbackResId,
                    title = cleanCard.title,
                    sourceRoomId = sourceRoomId,
                    sourceRoomName = resolvedRoomName,
                    detailLevel = detailLevel,
                    includeImages = includeImages,
                    focusHint = cleanFocus,
                    modelName = modelConfig.model,
                    phase = AiSummaryTaskPhase.COLLECTING,
                    statusDetail = "正在递归展开合并转发内容…",
                    updatedAtMs = System.currentTimeMillis(),
                )
                )

            val job = ioScope.launch {
                fun isCurrentRun(): Boolean = aiForwardSummaryRunSeqByKey[summaryKey] == seq
                fun updateStatus(detail: String, msgCount: Int? = null, nestedCnt: Int? = null, depth: Int? = null) {
                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                        aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                            summaryKey to prev.copy(
                                statusDetail = detail,
                                messageCount = msgCount ?: prev.messageCount,
                                nestedForwardCount = nestedCnt ?: prev.nestedForwardCount,
                                maxDepth = depth ?: prev.maxDepth,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }
                }
                try {
                    val tree = loadForwardTreeRecursively(cleanCard) { cnt, nested, depth ->
                        val note = if (nested > 0) " · $nested 个嵌套转发" else ""
                        updateStatus("正在展开合并转发（已收集 $cnt 条$note）…", cnt, nested, depth)
                    }
                    val prepared = AiMessageSummaryEngine.prepareForwardTranscript(tree)
                    if (prepared.refs.isEmpty()) {
                        onMain {
                            if (!isCurrentRun()) return@onMain
                            val isBg = summaryKey !in openAiForwardSummaryKeys
                            val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                            aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                                summaryKey to prev.copy(
                                    phase = AiSummaryTaskPhase.FAILED,
                                    statusDetail = "",
                                    errorMessage = "合并转发消息为空或已过期，无法总结",
                                    hasUnseenCompletion = isBg,
                                    hasRoomListNotice = isBg,
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                                )
                        }
                        return@launch
                    }

                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                        aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                            summaryKey to prev.copy(
                                phase = AiSummaryTaskPhase.STREAMING,
                                statusDetail = "已展开 ${prepared.refs.size} 条转发消息，正在生成总结…",
                                messageCount = prepared.refs.size,
                                nestedForwardCount = tree.nestedForwardCount,
                                maxDepth = tree.maxDepth,
                                timeSpanLabel = prepared.timeSpanLabel,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }

                    val images = if (includeImages && prepared.imageCandidates.isNotEmpty()) {
                        updateStatus("正在准备转发内的图片…")
                        loadVisionAttachmentsForAiSummary(
                            candidates = prepared.imageCandidates,
                            maxImages = AiMessageSummaryEngine.MAX_IMAGES_SINGLE_PASS,
                            onProgress = { done, total -> updateStatus("正在准备转发内的图片（$done/$total）…") },
                        )
                    } else {
                        emptyList()
                    }

                    val sysPrompt = AiMessageSummaryEngine.buildForwardSystemPrompt(
                        detailLevel = detailLevel,
                        nestedForwardCount = tree.nestedForwardCount,
                        maxDepth = tree.maxDepth,
                    )
                    val userPrompt = AiMessageSummaryEngine.buildForwardUserPrompt(
                        tree = tree,
                        prepared = prepared,
                        focusHint = cleanFocus,
                        attachedImageCount = images.size,
                    )
                    val buf = StringBuilder()
                    var lastEmitNanos = 0L
                    val result = aiChatClient.streamChatCompletion(
                        config = modelConfig,
                        systemPrompt = sysPrompt,
                        userPrompt = userPrompt,
                        images = images,
                        onDelta = { delta ->
                            buf.append(delta)
                            val nowNanos = System.nanoTime()
                            if (nowNanos - lastEmitNanos >= 65_000_000L) {
                                lastEmitNanos = nowNanos
                                val snap = buf.toString()
                                onMain {
                                    if (!isCurrentRun()) return@onMain
                                    val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                                    if (prev.phase == AiSummaryTaskPhase.STREAMING) {
                                        aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                                            summaryKey to prev.copy(
                                                rawMarkdown = snap,
                                                attachedImageCount = images.size,
                                                updatedAtMs = System.currentTimeMillis(),
                                            )
                                            )
                                    }
                                }
                            }
                        },
                    )
                    result.fold(
                        onSuccess = { finalText ->
                            onMain {
                                if (!isCurrentRun()) return@onMain
                                val isBg = summaryKey !in openAiForwardSummaryKeys
                                val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                                aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                                    summaryKey to prev.copy(
                                        phase = AiSummaryTaskPhase.COMPLETED,
                                        statusDetail = "",
                                        rawMarkdown = finalText,
                                        attachedImageCount = images.size,
                                        errorMessage = null,
                                        hasUnseenCompletion = isBg,
                                        hasRoomListNotice = isBg,
                                        updatedAtMs = System.currentTimeMillis(),
                                    )
                                    )
                                if (isBg) emitToast("「${cleanCard.title}」合并转发总结已完成")
                            }
                        },
                        onFailure = { err ->
                            onMain {
                                if (!isCurrentRun()) return@onMain
                                val isBg = summaryKey !in openAiForwardSummaryKeys
                                val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                                aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                                    summaryKey to prev.copy(
                                        phase = AiSummaryTaskPhase.FAILED,
                                        statusDetail = "",
                                        errorMessage = err.message ?: "合并转发总结失败",
                                        hasUnseenCompletion = isBg,
                                        hasRoomListNotice = isBg,
                                        updatedAtMs = System.currentTimeMillis(),
                                    )
                                    )
                            }
                        },
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val isBg = summaryKey !in openAiForwardSummaryKeys
                        val prev = aiForwardSummaryStatesByKey[summaryKey] ?: return@onMain
                        aiForwardSummaryStatesByKey = aiForwardSummaryStatesByKey + (
                            summaryKey to prev.copy(
                                phase = AiSummaryTaskPhase.FAILED,
                                statusDetail = "",
                                errorMessage = t.message ?: "合并转发总结失败",
                                hasUnseenCompletion = isBg,
                                hasRoomListNotice = isBg,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }
                } finally {
                    onMain {
                        if (isCurrentRun()) aiForwardSummaryJobsByKey.remove(summaryKey)
                    }
                }
            }
            aiForwardSummaryJobsByKey[summaryKey] = job
        }
    }

    private suspend fun loadForwardTreeRecursively(
        rootCard: ForwardCardInfo,
        onProgress: (messageCount: Int, nestedCount: Int, maxDepth: Int) -> Unit,
    ): AiForwardSummaryTree {
        val visited = HashSet<String>()
        val entries = ArrayList<AiForwardSummaryEntry>()
        var nodeFetches = 0
        var messageCount = 0
        var nestedCount = 0
        var maxDepthReached = 0

        suspend fun fetchWithFallback(card: ForwardCardInfo): Pair<List<Message>, String> {
            val primary = fetchForwardMessages(card.resId, card.fileName).getOrNull().orEmpty()
            if (primary.isNotEmpty() && !MessageFormatter.isForwardErrorResult(primary)) {
                return primary to card.resId
            }
            val hasNestedFb = card.fallbackResId.isNotBlank() &&
                (card.fallbackResId != card.resId || card.fileName != "MultiMsg")
            if (hasNestedFb) {
                val fb = fetchForwardMessages(card.fallbackResId, "MultiMsg").getOrNull().orEmpty()
                if (fb.isNotEmpty() && !MessageFormatter.isForwardErrorResult(fb)) {
                    return fb to card.fallbackResId
                }
            } else if (card.fileName == "MultiMsg" && card.nestedFileName.isNotBlank() && card.nestedFileName != "MultiMsg") {
                val fb = fetchForwardMessages(card.resId, card.nestedFileName).getOrNull().orEmpty()
                if (fb.isNotEmpty() && !MessageFormatter.isForwardErrorResult(fb)) {
                    return fb to card.resId
                }
            }
            return emptyList<Message>() to card.resId
        }

        suspend fun walk(card: ForwardCardInfo, depth: Int): Boolean {
            if (messageCount >= 20_000 || nodeFetches >= 120) return false
            val key = "${card.resId.trim()}|${card.fileName.trim().ifEmpty { "MultiMsg" }}|${card.fallbackResId.trim()}"
            if (card.resId.isBlank() || !visited.add(key)) return false
            nodeFetches++
            val (msgs, resolvedResId) = fetchWithFallback(card)
            if (msgs.isEmpty()) return false
            if (depth > maxDepthReached) maxDepthReached = depth
            val parentCard = card.copy(resId = resolvedResId)
            for (msg in msgs) {
                if (msg.deleted || msg.system || messageCount >= 20_000) continue
                val child = MessageFormatter.parseForwardCard(msg.content, msg.code)
                if (child != null) {
                    val sender = msg.username.trim().ifEmpty { msg.senderId.toString() }
                    val tMs = if (msg.time in 1L..9_999_999_999L) msg.time * 1000L else msg.time
                    if (depth >= 8) {
                        entries.add(
                            AiForwardSummaryEntry.UnexpandedForward(
                                depth = depth + 1,
                                title = child.title,
                                senderName = sender,
                                timeMs = tMs,
                                reason = "已达最大嵌套深度（8 层）",
                            ),
                        )
                        continue
                    }
                    val resolvedChild = MessageFormatter.resolveNestedForwardCard(parentCard, child)
                    val startIdx = entries.size
                    entries.add(AiForwardSummaryEntry.SectionStart(depth + 1, child.title, sender, tMs))
                    val expanded = walk(resolvedChild, depth + 1)
                    if (expanded) {
                        nestedCount++
                        entries.add(AiForwardSummaryEntry.SectionEnd(depth + 1, child.title))
                        onProgress(messageCount, nestedCount, maxDepthReached)
                    } else {
                        while (entries.size > startIdx) entries.removeAt(entries.lastIndex)
                        entries.add(
                            AiForwardSummaryEntry.UnexpandedForward(
                                depth = depth + 1,
                                title = child.title,
                                senderName = sender,
                                timeMs = tMs,
                                reason = "嵌套转发内容为空、已过期或存在循环引用",
                            ),
                        )
                    }
                    continue
                }
                entries.add(AiForwardSummaryEntry.Msg(depth, msg))
                messageCount++
                if (messageCount % 25 == 0) onProgress(messageCount, nestedCount, maxDepthReached)
            }
            onProgress(messageCount, nestedCount, maxDepthReached)
            return true
        }

        walk(rootCard, 0)
        return AiForwardSummaryTree(
            title = rootCard.title.ifBlank { "聊天记录" },
            entries = entries,
            messageCount = messageCount,
            nestedForwardCount = nestedCount,
            maxDepth = maxDepthReached,
        )
    }

    fun aiSummaryStateFor(roomId: Long): AiSummaryRoomState? = aiSummaryStatesByRoom[roomId]

    fun requestOpenAiSummaryDialog(roomId: Long) {
        onMain {
            pendingOpenAiSummaryRoomId = roomId
        }
    }

    fun consumePendingOpenAiSummaryRoomId(roomId: Long) {
        onMain {
            if (pendingOpenAiSummaryRoomId == roomId) {
                pendingOpenAiSummaryRoomId = null
            }
        }
    }

    fun setAiSummaryDialogVisible(roomId: Long, visible: Boolean) {
        onMain {
            if (visible) {
                openAiSummaryDialogRooms.add(roomId)
                val existing = aiSummaryStatesByRoom[roomId]
                if (existing != null && (existing.hasUnseenCompletion || existing.hasRoomListNotice)) {
                    aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                        roomId to existing.copy(
                            hasUnseenCompletion = false,
                            hasRoomListNotice = false,
                        )
                        )
                }
            } else {
                openAiSummaryDialogRooms.remove(roomId)
            }
        }
    }

    fun dismissAiSummaryBanner(roomId: Long) {
        onMain {
            val existing = aiSummaryStatesByRoom[roomId] ?: return@onMain
            if (existing.hasUnseenCompletion || existing.hasRoomListNotice) {
                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                    roomId to existing.copy(
                        hasUnseenCompletion = false,
                        hasRoomListNotice = false,
                    )
                    )
            }
        }
    }

    fun dismissAiSummaryRoomListNotice(roomId: Long) {
        onMain {
            val existing = aiSummaryStatesByRoom[roomId] ?: return@onMain
            if (existing.hasRoomListNotice) {
                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (roomId to existing.copy(hasRoomListNotice = false))
            }
        }
    }

    fun stopAiSummary(roomId: Long) {
        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            ioScope.launch { bridgeClient.stopAiSummaryOnBridge(roomId) }
            return
        }
        onMain {
            aiSummaryRunSeqByRoom[roomId] = (aiSummaryRunSeqByRoom[roomId] ?: 0L) + 1L
            aiSummaryJobsByRoom.remove(roomId)?.cancel()
            val current = aiSummaryStatesByRoom[roomId] ?: return@onMain
            if (current.isRunning) {
                val nextPhase = if (current.hasContent) AiSummaryTaskPhase.STOPPED else AiSummaryTaskPhase.IDLE
                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                    roomId to current.copy(
                        phase = nextPhase,
                        hasUnseenCompletion = false,
                        hasRoomListNotice = false,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    )
            }
        }
    }

    fun startAiSummary(
        room: Room,
        range: AiSummaryRange,
        detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
        includeImages: Boolean = false,
        focusHint: String = "",
        customStartText: String = "",
        customEndText: String = "",
    ) {
        val customWindow: AiSummaryTimeWindow? = if (range == AiSummaryRange.CUSTOM_TIME) {
            AiSummaryTimeCodec.parseWindow(customStartText, customEndText).getOrElse { err ->
                emitToast(err.message ?: "时间范围格式无效")
                return
            }
        } else {
            null
        }
        val roomId = room.roomId
        val roomLabel = room.roomName.ifBlank { "当前会话" }
        val cleanFocus = focusHint.trim()
        val cleanCustomStart = customStartText.trim()
        val cleanCustomEnd = customEndText.trim()

        if (bridgeClient.isConnected && supportsBridgeAiRuntime) {
            val unreadCtx = if (range == AiSummaryRange.FROM_UNREAD) aiSummaryUnreadContextFor(roomId) else null
            ioScope.launch {
                bridgeClient.startAiSummaryOnBridge(
                    roomId = roomId,
                    roomName = roomLabel,
                    range = range,
                    detailLevel = detailLevel,
                    includeImages = includeImages,
                    focusHint = cleanFocus,
                    customStartMs = customWindow?.startEpochMs,
                    customEndMs = customWindow?.endEpochMs,
                    customStartText = cleanCustomStart,
                    customEndText = cleanCustomEnd,
                    unreadCount = unreadCtx?.unreadCount,
                    unreadAnchorMessageId = unreadCtx?.anchorMessageId,
                ).onFailure { err ->
                    onMain { emitToast(err.message ?: "启动服务端消息总结失败") }
                }
            }
            return
        }

        val modelConfig = prefsState.aiConfig.resolveModel(AiModelSlot.SUMMARY).sanitized()
        if (!modelConfig.isConfigured) {
            emitToast("请先前往「设置 → AI」填写 API 信息")
            return
        }

        onMain {
            val seq = (aiSummaryRunSeqByRoom[roomId] ?: 0L) + 1L
            aiSummaryRunSeqByRoom[roomId] = seq
            aiSummaryJobsByRoom.remove(roomId)?.cancel()

            aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                roomId to AiSummaryRoomState(
                    roomId = roomId,
                    roomName = roomLabel,
                    range = range,
                    detailLevel = detailLevel,
                    includeImages = includeImages,
                    focusHint = cleanFocus,
                    customStartText = cleanCustomStart,
                    customEndText = cleanCustomEnd,
                    modelName = modelConfig.model,
                    phase = AiSummaryTaskPhase.COLLECTING,
                    statusDetail = "正在收集「${range.label}」消息…",
                    rawMarkdown = "",
                    refByIndex = emptyMap(),
                    messageCount = 0,
                    attachedImageCount = 0,
                    timeSpanLabel = "",
                    errorMessage = null,
                    hasUnseenCompletion = false,
                    hasRoomListNotice = false,
                    updatedAtMs = System.currentTimeMillis(),
                )
                )

            val job = ioScope.launch {
                fun isCurrentRun(): Boolean = aiSummaryRunSeqByRoom[roomId] == seq
                fun updateStatusDetail(detail: String) {
                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                            roomId to prev.copy(
                                statusDetail = detail,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }
                }
                var sentVisionImages = false
                fun enrichError(rawMsg: String): String =
                    if (sentVisionImages && (rawMsg.contains("HTTP 400") || rawMsg.contains("HTTP 422"))) {
                        "$rawMsg（当前模型可能不支持图片输入，可关闭「带图」或更换多模态模型）"
                    } else {
                        rawMsg
                    }
                fun updateAttachedImagesCount(count: Int) {
                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                            roomId to prev.copy(
                                attachedImageCount = count,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }
                }
                try {
                    var lastCollectEmitMs = 0L
                    val loadedSource = loadMessagesForAiSummary(
                        roomId = roomId,
                        range = range,
                        customTimeWindow = customWindow,
                        onCollectedCount = { count ->
                            val now = System.currentTimeMillis()
                            if (now - lastCollectEmitMs >= 180L) {
                                lastCollectEmitMs = now
                                updateStatusDetail("正在收集「${range.label}」消息（已收集 $count 条）…")
                            }
                        },
                    )
                    val prepared = AiMessageSummaryEngine.prepareTranscript(
                        roomName = room.roomName,
                        isGroup = room.isGroup,
                        messages = loadedSource.messages,
                        range = range,
                        unreadContext = loadedSource.unreadContext,
                        customTimeWindow = loadedSource.customTimeWindow,
                    )
                    if (prepared.refs.isEmpty()) {
                        val emptyMsg = AiMessageSummaryEngine.emptyHint(
                            range = range,
                            hasUnread = loadedSource.unreadContext?.hasUnread == true,
                        )
                        onMain {
                            if (!isCurrentRun()) return@onMain
                            val isBackground = roomId !in openAiSummaryDialogRooms
                            val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                            aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                                roomId to prev.copy(
                                    phase = AiSummaryTaskPhase.FAILED,
                                    statusDetail = "",
                                    errorMessage = emptyMsg,
                                    hasUnseenCompletion = isBackground,
                                    hasRoomListNotice = isBackground,
                                    updatedAtMs = System.currentTimeMillis(),
                                )
                                )
                            if (isBackground) {
                                emitToast("「$roomLabel」$emptyMsg")
                            }
                        }
                        return@launch
                    }

                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                        val initialDetail = if (prepared.chunks.size > 1) {
                            "共 ${prepared.refs.size} 条消息，分 ${prepared.chunks.size} 段整理中（第 1/${prepared.chunks.size} 段）…"
                        } else {
                            "已收集 ${prepared.refs.size} 条消息，正在生成总结…"
                        }
                        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                            roomId to prev.copy(
                                phase = AiSummaryTaskPhase.STREAMING,
                                statusDetail = initialDetail,
                                refByIndex = prepared.refByIndex,
                                messageCount = prepared.refs.size,
                                timeSpanLabel = prepared.timeSpanLabel,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                    }

                    var totalAttachedImages = 0
                    val singlePassImages: List<AiChatImageAttachment>
                    val finalUserPrompt: String = if (prepared.chunks.size <= 1) {
                        singlePassImages = if (includeImages && prepared.imageCandidates.isNotEmpty()) {
                            updateStatusDetail("正在准备聊天图片…")
                            loadVisionAttachmentsForAiSummary(
                                candidates = prepared.imageCandidates,
                                maxImages = AiMessageSummaryEngine.MAX_IMAGES_SINGLE_PASS,
                                onProgress = { done, total ->
                                    updateStatusDetail("正在准备聊天图片（$done/$total）…")
                                },
                            )
                        } else {
                            emptyList()
                        }
                        if (singlePassImages.isNotEmpty()) {
                            sentVisionImages = true
                            totalAttachedImages = singlePassImages.size
                            updateAttachedImagesCount(totalAttachedImages)
                            updateStatusDetail("已收集 ${prepared.refs.size} 条消息与 $totalAttachedImages 张图片，正在生成总结…")
                        }
                        AiMessageSummaryEngine.buildUserPrompt(
                            prepared = prepared,
                            focusHint = cleanFocus,
                            attachedImageCount = singlePassImages.size,
                        )
                    } else {
                        singlePassImages = emptyList()
                        val mapSystemPrompt = AiMessageSummaryEngine.buildChunkMapSystemPrompt(detailLevel)
                        val chunkSummaries = ArrayList<Pair<AiSummaryChunk, String>>(prepared.chunks.size)
                        for (chunk in prepared.chunks) {
                            currentCoroutineContext().ensureActive()
                            val chunkImages = if (includeImages && chunk.imageCandidates.isNotEmpty()) {
                                updateStatusDetail(
                                    "第 ${chunk.chunkIndex}/${chunk.totalChunks} 段准备图片…",
                                )
                                loadVisionAttachmentsForAiSummary(
                                    candidates = chunk.imageCandidates,
                                    maxImages = AiMessageSummaryEngine.MAX_IMAGES_PER_CHUNK,
                                    onProgress = { done, total ->
                                        updateStatusDetail(
                                            "第 ${chunk.chunkIndex}/${chunk.totalChunks} 段准备图片（$done/$total）…",
                                        )
                                    },
                                )
                            } else {
                                emptyList()
                            }
                            if (chunkImages.isNotEmpty()) {
                                sentVisionImages = true
                                totalAttachedImages += chunkImages.size
                                updateAttachedImagesCount(totalAttachedImages)
                            }
                            updateStatusDetail(
                                if (chunkImages.isNotEmpty()) {
                                    "分段整理中（第 ${chunk.chunkIndex}/${chunk.totalChunks} 段 · 含 ${chunkImages.size} 张图）…"
                                } else {
                                    "分段整理中（第 ${chunk.chunkIndex}/${chunk.totalChunks} 段 · 共 ${prepared.refs.size} 条）…"
                                },
                            )
                            val chunkRes = aiChatClient.streamChatCompletion(
                                config = modelConfig,
                                systemPrompt = mapSystemPrompt,
                                userPrompt = AiMessageSummaryEngine.buildChunkMapUserPrompt(
                                    prepared = prepared,
                                    chunk = chunk,
                                    focusHint = cleanFocus,
                                    attachedImageCount = chunkImages.size,
                                ),
                                images = chunkImages,
                                onDelta = {},
                            )
                            val chunkText = chunkRes.getOrElse { err ->
                                throw err
                            }
                            chunkSummaries.add(chunk to chunkText)
                        }
                        updateStatusDetail("正在汇总 ${prepared.chunks.size} 段要点（共 ${prepared.refs.size} 条）…")
                        AiMessageSummaryEngine.buildMergeReduceUserPrompt(
                            prepared = prepared,
                            chunkSummaries = chunkSummaries,
                            focusHint = cleanFocus,
                            detailLevel = detailLevel,
                        )
                    }

                    val systemPrompt = AiMessageSummaryEngine.buildSystemPrompt(detailLevel)
                    val streamBuffer = StringBuilder()
                    var lastEmitNanos = 0L

                    val result = aiChatClient.streamChatCompletion(
                        config = modelConfig,
                        systemPrompt = systemPrompt,
                        userPrompt = finalUserPrompt,
                        images = singlePassImages,
                        onDelta = { delta ->
                            streamBuffer.append(delta)
                            val nowNanos = System.nanoTime()
                            if (nowNanos - lastEmitNanos >= 65_000_000L) {
                                lastEmitNanos = nowNanos
                                val snapshotText = streamBuffer.toString()
                                onMain {
                                    if (!isCurrentRun()) return@onMain
                                    val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                                    if (prev.phase == AiSummaryTaskPhase.STREAMING) {
                                        val streamingLabel = if (totalAttachedImages > 0) {
                                            "正在生成总结（共 ${prepared.refs.size} 条 · $totalAttachedImages 张图）…"
                                        } else {
                                            "正在生成总结（共 ${prepared.refs.size} 条）…"
                                        }
                                        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                                            roomId to prev.copy(
                                                rawMarkdown = snapshotText,
                                                statusDetail = streamingLabel,
                                                updatedAtMs = System.currentTimeMillis(),
                                            )
                                            )
                                    }
                                }
                            }
                        },
                    )

                    result.fold(
                        onSuccess = { finalText ->
                            onMain {
                                if (!isCurrentRun()) return@onMain
                                val isBackground = roomId !in openAiSummaryDialogRooms
                                val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                                    roomId to prev.copy(
                                        phase = AiSummaryTaskPhase.COMPLETED,
                                        statusDetail = "",
                                        rawMarkdown = finalText,
                                        errorMessage = null,
                                        hasUnseenCompletion = isBackground,
                                        hasRoomListNotice = isBackground,
                                        updatedAtMs = System.currentTimeMillis(),
                                    )
                                    )
                                if (isBackground) {
                                    emitToast("「$roomLabel」消息总结已完成")
                                }
                            }
                        },
                        onFailure = { err ->
                            val msg = enrichError(err.message ?: "生成总结失败")
                            val partial = streamBuffer.toString().trim()
                            onMain {
                                if (!isCurrentRun()) return@onMain
                                val isBackground = roomId !in openAiSummaryDialogRooms
                                val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                                    roomId to prev.copy(
                                        phase = AiSummaryTaskPhase.FAILED,
                                        statusDetail = "",
                                        rawMarkdown = partial.ifBlank { prev.rawMarkdown },
                                        errorMessage = msg,
                                        hasUnseenCompletion = isBackground,
                                        hasRoomListNotice = isBackground,
                                        updatedAtMs = System.currentTimeMillis(),
                                    )
                                    )
                                if (isBackground) {
                                    emitToast("「$roomLabel」消息总结失败：$msg")
                                }
                            }
                        },
                    )
                } catch (ce: CancellationException) {
                    val partial = aiSummaryStatesByRoom[roomId]?.rawMarkdown.orEmpty()
                    onMain {
                        if (aiSummaryRunSeqByRoom[roomId] == seq) {
                            val prev = aiSummaryStatesByRoom[roomId]
                            if (prev != null && prev.isRunning) {
                                val nextPhase = if (partial.isNotBlank()) AiSummaryTaskPhase.STOPPED else AiSummaryTaskPhase.IDLE
                                aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                                    roomId to prev.copy(
                                        phase = nextPhase,
                                        statusDetail = "",
                                        hasUnseenCompletion = false,
                                        hasRoomListNotice = false,
                                        updatedAtMs = System.currentTimeMillis(),
                                    )
                                    )
                            }
                        }
                    }
                    throw ce
                } catch (t: Throwable) {
                    val msg = enrichError(t.message ?: "生成总结失败")
                    onMain {
                        if (!isCurrentRun()) return@onMain
                        val isBackground = roomId !in openAiSummaryDialogRooms
                        val prev = aiSummaryStatesByRoom[roomId] ?: return@onMain
                        aiSummaryStatesByRoom = aiSummaryStatesByRoom + (
                            roomId to prev.copy(
                                phase = AiSummaryTaskPhase.FAILED,
                                statusDetail = "",
                                errorMessage = msg,
                                hasUnseenCompletion = isBackground,
                                hasRoomListNotice = isBackground,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                            )
                        if (isBackground) {
                            emitToast("「$roomLabel」消息总结失败：$msg")
                        }
                    }
                } finally {
                    onMain {
                        if (aiSummaryRunSeqByRoom[roomId] == seq) {
                            aiSummaryJobsByRoom.remove(roomId)
                        }
                    }
                }
            }
            aiSummaryJobsByRoom[roomId] = job
        }
    }

    private suspend fun loadVisionAttachmentsForAiSummary(
        candidates: List<AiSummaryImageCandidate>,
        maxImages: Int,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<AiChatImageAttachment> = withContext(Dispatchers.IO) {
        val selected = AiMessageSummaryEngine.selectImageCandidatesForRequest(candidates, maxImages)
        if (selected.isEmpty()) return@withContext emptyList()
        val mediaMgr = mediaCache
        val attachments = ArrayList<AiChatImageAttachment>(selected.size)
        val seenKeys = HashSet<String>(selected.size)
        var totalBytes = 0
        var processed = 0
        val total = selected.size
        for (cand in selected) {
            currentCoroutineContext().ensureActive()
            processed++
            onProgress(processed, total)
            val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
                rawUrl = cand.file.url,
                serverBaseUrl = currentBridgeBaseUrl,
                mimeType = cand.file.type,
            ).trim()
            if (resolvedUrl.isEmpty() || resolvedUrl.equals("decoding", ignoreCase = true)) continue
            if (!seenKeys.add(resolvedUrl)) continue

            val localFile: File? = when {
                resolvedUrl.startsWith("file://", ignoreCase = true) -> {
                    File(resolvedUrl.removePrefix("file://")).takeIf { it.exists() && it.isFile && it.length() > 0L }
                }

                mediaMgr != null -> {
                    val resolvedFile = if (resolvedUrl != cand.file.url) cand.file.copy(url = resolvedUrl) else cand.file
                    val cached = mediaMgr.getCachedFileForMessageFile(
                        roomId = cand.roomId,
                        messageId = cand.messageId,
                        file = resolvedFile,
                        resolvedUrl = resolvedUrl,
                        touchAccess = false,
                    ) ?: if (resolvedFile !== cand.file) {
                        mediaMgr.getCachedFileForMessageFile(
                            roomId = cand.roomId,
                            messageId = cand.messageId,
                            file = cand.file,
                            resolvedUrl = resolvedUrl,
                            touchAccess = false,
                        )
                    } else {
                        null
                    }
                    cached ?: run {
                        val cacheKey = MediaCacheKey.forMessageFile(cand.roomId, cand.messageId, resolvedFile)
                        mediaMgr.downloadAndCache(
                            cacheKey = cacheKey,
                            roomId = cand.roomId,
                            messageId = cand.messageId,
                            category = MediaCacheCategory.PHOTOS,
                            url = resolvedUrl,
                            suggestedName = cand.file.name,
                            mimeType = cand.file.type,
                            preferThumbnail = true,
                        ).getOrNull()
                    }
                }

                else -> null
            }
            if (localFile == null || !localFile.exists() || localFile.length() <= 0L) continue
            val jpegBytes = encodeFileAsVisionJpegAndroid(
                sourceFile = localFile,
                maxDimensionPx = 768,
                quality = 78,
            ) ?: continue
            if (jpegBytes.isEmpty()) continue
            if (attachments.isNotEmpty() && totalBytes + jpegBytes.size > AiMessageSummaryEngine.MAX_IMAGE_PAYLOAD_BYTES_PER_REQUEST) {
                break
            }
            totalBytes += jpegBytes.size
            attachments.add(
                AiChatImageAttachment(
                    label = AiMessageSummaryEngine.buildImageAttachmentLabel(cand),
                    mimeType = "image/jpeg",
                    base64Data = Base64.getEncoder().encodeToString(jpegBytes),
                ),
            )
        }
        attachments
    }

    private fun encodeBitmapAsVisionJpegWithSizeAndroid(
        decoded: Bitmap,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxOutputBytes: Int = 680_000,
    ): Triple<ByteArray, Int, Int>? {
        val w = decoded.width
        val h = decoded.height
        if (w <= 0 || h <= 0) return null
        val longest = maxOf(w, h)
        var cap = maxDimensionPx.coerceAtLeast(256)
        var q = quality.coerceIn(50, 95)
        repeat(3) {
            val (targetW, targetH) = if (longest > cap) {
                val scale = cap.toFloat() / longest.toFloat()
                (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
            } else {
                w to h
            }
            val flattened = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val bytes = try {
                val canvas = Canvas(flattened)
                canvas.drawColor(AndroidColor.WHITE)
                val srcRect = android.graphics.Rect(0, 0, w, h)
                val dstRect = android.graphics.Rect(0, 0, targetW, targetH)
                val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(decoded, srcRect, dstRect, paint)
                val baos = ByteArrayOutputStream(32 * 1024)
                if (!flattened.compress(Bitmap.CompressFormat.JPEG, q, baos)) null else baos.toByteArray()
            } finally {
                flattened.recycle()
            } ?: return null
            if (bytes.size <= maxOutputBytes || cap <= 768) {
                return Triple(bytes, targetW, targetH)
            }
            cap = (cap * 3 / 4).coerceAtLeast(768)
            q = (q - 8).coerceAtLeast(68)
        }
        return null
    }

    private fun encodeBytesAsVisionJpegWithSizeAndroid(
        rawBytes: ByteArray,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
    ): Triple<ByteArray, Int, Int>? = runCatching {
        if (rawBytes.isEmpty()) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        var sampleSize = 1
        while (maxOf(srcW / sampleSize, srcH / sampleSize) > maxDimensionPx * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
        try {
            encodeBitmapAsVisionJpegWithSizeAndroid(decoded, maxDimensionPx, quality)
        } finally {
            decoded.recycle()
        }
    }.getOrNull()

    private fun encodeFileAsVisionJpegWithSizeAndroid(
        sourceFile: File,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxSourceBytes: Long = 20L * 1024L * 1024L,
    ): Triple<ByteArray, Int, Int>? = runCatching {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        val len = sourceFile.length()
        if (len <= 0L || len > maxSourceBytes) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while (maxOf(srcW / sampleSize, srcH / sampleSize) > maxDimensionPx * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null
        try {
            encodeBitmapAsVisionJpegWithSizeAndroid(decoded, maxDimensionPx, quality)
        } finally {
            decoded.recycle()
        }
    }.getOrNull()

    private fun encodeFileAsVisionJpegAndroid(
        sourceFile: File,
        maxDimensionPx: Int = 1536,
        quality: Int = 84,
        maxSourceBytes: Long = 20L * 1024L * 1024L,
    ): ByteArray? = encodeFileAsVisionJpegWithSizeAndroid(
        sourceFile = sourceFile,
        maxDimensionPx = maxDimensionPx,
        quality = quality,
        maxSourceBytes = maxSourceBytes,
    )?.first

    fun aiSummaryUnreadContextFor(roomId: Long): AiSummaryUnreadContext? {
        val entry = roomEntryUnreadByRoom[roomId]
        if (entry != null && entry.first > 0) {
            return AiSummaryUnreadContext(
                unreadCount = entry.first,
                anchorMessageId = entry.second?.takeIf { it.isNotBlank() },
            )
        }
        val liveUnread = rooms.firstOrNull { it.roomId == roomId }?.unreadCount ?: 0
        return if (liveUnread > 0) AiSummaryUnreadContext(unreadCount = liveUnread) else null
    }

    suspend fun loadMessagesForAiSummary(
        roomId: Long,
        range: AiSummaryRange,
        customTimeWindow: AiSummaryTimeWindow? = null,
        onCollectedCount: (Int) -> Unit = {},
    ): AiSummaryLoadedSource {
        var unreadCtx = aiSummaryUnreadContextFor(roomId)
        if (range == AiSummaryRange.FROM_UNREAD) {
            val activeUnread = unreadCtx ?: return AiSummaryLoadedSource(emptyList(), null, null)
            if (activeUnread.anchorMessageId.isNullOrBlank() && bridgeClient.isConnected) {
                val resolvedId = bridgeClient.resolveUnreadTargetMessageId(roomId, activeUnread.unreadCount)
                if (!resolvedId.isNullOrBlank()) {
                    unreadCtx = activeUnread.copy(anchorMessageId = resolvedId)
                }
            }
        }

        val nowMs = System.currentTimeMillis()
        val cutoffMs = AiMessageSummaryEngine.computeCutoffEpochMs(
            range = range,
            nowMs = nowMs,
            customTimeWindow = customTimeWindow,
        )
        val memoryMsgs = messagesByRoom[roomId].orEmpty()
        val tailMsgs = liveTailCacheByRoom[roomId].orEmpty()
        val localMsgs = withContext(Dispatchers.IO) {
            val storeRef = cacheStore ?: return@withContext emptyList()
            when (range) {
                AiSummaryRange.FROM_UNREAD -> {
                    val anchorId = unreadCtx?.anchorMessageId.orEmpty()
                    val byAnchor = if (anchorId.isNotBlank()) {
                        storeRef.loadMessagesSinceMessageId(roomId, anchorId)
                    } else {
                        null
                    }
                    byAnchor ?: storeRef.loadRecentMessages(
                        roomId = roomId,
                        limit = maxOf((unreadCtx?.unreadCount ?: 0) + 100, 200),
                    )
                }

                AiSummaryRange.TODAY,
                AiSummaryRange.LAST_24_HOURS,
                AiSummaryRange.THIS_WEEK,
                -> storeRef.loadMessagesInRange(roomId, cutoffMs ?: 0L, null)

                AiSummaryRange.CUSTOM_TIME -> {
                    val win = customTimeWindow
                    if (win != null && win.isValid) {
                        storeRef.loadMessagesInRange(roomId, win.startEpochMs, win.endEpochMs)
                    } else {
                        emptyList()
                    }
                }
            }
        }
        var merged = MessageWindowReducer.sortAndDedupe(memoryMsgs + tailMsgs + localMsgs)

        fun isRealMessage(m: Message): Boolean =
            !m.system && !m.deleted && m.id.isNotBlank() && !m.id.startsWith("pending-")

        fun countTargetMessages(list: List<Message>): Int = when (range) {
            AiSummaryRange.FROM_UNREAD -> list.count(::isRealMessage)
            AiSummaryRange.TODAY,
            AiSummaryRange.LAST_24_HOURS,
            AiSummaryRange.THIS_WEEK,
            -> {
                val bound = cutoffMs ?: Long.MIN_VALUE
                list.count { isRealMessage(it) && it.time >= bound }
            }

            AiSummaryRange.CUSTOM_TIME -> {
                val win = customTimeWindow
                if (win == null || !win.isValid) 0 else list.count { isRealMessage(it) && it.time in win.startEpochMs..win.endEpochMs }
            }
        }

        onCollectedCount(countTargetMessages(merged))

        if (bridgeClient.isConnected) {
            if (range == AiSummaryRange.CUSTOM_TIME) {
                val win = customTimeWindow
                if (win != null && win.isValid) {
                    var forwardCursorTime: Long? = null
                    var forwardCursorId: String? = null
                    var firstPage = true
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val fetched = if (firstPage) {
                            firstPage = false
                            bridgeClient.fetchMessagesStartingAt(roomId, win.startEpochMs).getOrNull().orEmpty()
                        } else {
                            bridgeClient.fetchMessages(
                                roomId = roomId,
                                afterTime = forwardCursorTime,
                                afterId = forwardCursorId,
                            ).getOrNull().orEmpty()
                        }
                        if (fetched.isEmpty()) break
                        val sortedPage = MessageWindowReducer.sortAndDedupe(fetched)
                        val newest = sortedPage.lastOrNull { it.id.isNotBlank() && !it.id.startsWith("pending-") }
                            ?: break
                        if (forwardCursorTime != null &&
                            (newest.time < forwardCursorTime ||
                                (newest.time == forwardCursorTime && newest.id == forwardCursorId))
                        ) {
                            break
                        }
                        merged = MessageWindowReducer.sortAndDedupe(merged + sortedPage)
                        onCollectedCount(countTargetMessages(merged))
                        if (newest.time > win.endEpochMs) break
                        forwardCursorTime = newest.time
                        forwardCursorId = newest.id
                    }
                }
            } else {
                var lastOldestTime: Long? = null
                var lastOldestId: String? = null
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val needsMore = when (range) {
                        AiSummaryRange.FROM_UNREAD -> {
                            val ctx = unreadCtx ?: break
                            val anchorId = ctx.anchorMessageId
                            if (!anchorId.isNullOrBlank()) {
                                merged.none { MessageIdMatcher.isEquivalent(it.id, anchorId) }
                            } else {
                                merged.count(::isRealMessage) < ctx.unreadCount
                            }
                        }

                        AiSummaryRange.TODAY,
                        AiSummaryRange.LAST_24_HOURS,
                        AiSummaryRange.THIS_WEEK,
                        -> {
                            val bound = cutoffMs ?: Long.MIN_VALUE
                            merged.isEmpty() || merged.first().time > bound
                        }

                        AiSummaryRange.CUSTOM_TIME -> false
                    }
                    if (!needsMore) break
                    val oldest = merged.firstOrNull { !it.id.startsWith("pending-") && it.id.isNotBlank() }
                    if (oldest != null && oldest.time == lastOldestTime && oldest.id == lastOldestId) {
                        break
                    }
                    lastOldestTime = oldest?.time
                    lastOldestId = oldest?.id
                    val fetched = bridgeClient.fetchMessages(
                        roomId = roomId,
                        beforeTime = oldest?.time,
                        beforeId = oldest?.id,
                    ).getOrNull().orEmpty()
                    if (fetched.isEmpty()) break
                    val next = MessageWindowReducer.sortAndDedupe(fetched + merged)
                    if (next.size <= merged.size) break
                    merged = next
                    onCollectedCount(countTargetMessages(merged))
                }
            }
        }
        return AiSummaryLoadedSource(
            messages = merged,
            unreadContext = unreadCtx,
            customTimeWindow = customTimeWindow,
        )
    }
    fun setChatFontSizeSp(sizeSp: Float) = updatePrefs {
        it.copy(chatFontSizeSp = sizeSp.coerceIn(MIN_CHAT_FONT_SIZE_SP, MAX_CHAT_FONT_SIZE_SP))
    }

    fun setChatMediaPreviewScale(scale: Float) {
        val sanitized = sanitizeChatMediaPreviewScale(scale)
        if (kotlin.math.abs(prefsState.chatMediaPreviewScale - sanitized) < 0.001f) return
        updatePrefs { it.copy(chatMediaPreviewScale = sanitized) }
    }

    fun setAppFont(selection: AppFontSelection) = updatePrefs {
        it.copy(appFont = selection)
    }

    fun setUiScale(scale: Float) = updatePrefs {
        it.copy(uiScale = scale.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE))
    }

    fun setTwoPaneLeftRatio(ratio: Float) = updatePrefs {
        it.copy(twoPaneLeftRatio = sanitizeTwoPaneLeftRatio(ratio))
    }

    fun setEmojiPanelHeightDp(heightDp: Float) {
        val sanitized = sanitizeEmojiPanelHeightDp(heightDp)
        if (kotlin.math.abs(prefsState.emojiPanelHeightDp - sanitized) < 0.5f) return
        updatePrefs { it.copy(emojiPanelHeightDp = sanitized) }
    }

    fun setEmojiPanelPinned(pinned: Boolean) {
        if (prefsState.emojiPanelPinned == pinned) return
        updatePrefs { it.copy(emojiPanelPinned = pinned) }
    }

    fun toggleEmojiPanelPinned() {
        setEmojiPanelPinned(!prefsState.emojiPanelPinned)
    }

    fun setEnterToSend(enabled: Boolean) = updatePrefs { it.copy(enterToSend = enabled) }
    fun setMarkdownEnabled(enabled: Boolean) = updatePrefs { it.copy(markdownEnabled = enabled) }
    fun setComposerMarkdownEnabled(enabled: Boolean) = updatePrefs { it.copy(composerMarkdownEnabled = enabled) }
    fun setLoadOriginalImagesByDefault(enabled: Boolean) = updatePrefs {
        it.copy(loadOriginalImagesByDefault = enabled)
    }

    fun setVoicePlaybackSpeed(speed: Float) {
        val normalized = VoicePlaybackSpeed.fromRate(speed).rate
        updatePrefs { it.copy(voicePlaybackSpeed = normalized) }
    }

    fun isVoicePlayed(messageId: String): Boolean {
        if (messageId.isBlank()) return true
        return messageId in playedVoiceIds
    }

    fun markVoicePlayed(messageId: String) {
        if (messageId.isBlank() || messageId in playedVoiceIds) return
        val updated = LinkedHashSet(playedVoiceIds)
        updated.add(messageId)
        val trimmed = if (updated.size > 2000) {
            updated.toList().takeLast(2000).toSet()
        } else {
            updated
        }
        playedVoiceIds = trimmed
        val toSave = latestPrefsSnapshot.copy(playedVoiceIds = trimmed)
        latestPrefsSnapshot = toSave
        prefsPersistJob?.cancel()
        prefsPersistJob = ioScope.launch(kvWriteDispatcher) {
            delay(250L)
            prefs?.save(latestPrefsSnapshot)
        }
    }

    suspend fun ensureVoiceFileCached(
        roomId: Long,
        messageId: String,
        file: MessageFile,
    ): File? {
        val resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(
            rawUrl = file.url,
            serverBaseUrl = currentBridgeBaseUrl,
            mimeType = file.type,
        )
        if (resolvedUrl.equals("decoding", ignoreCase = true)) return null
        if (resolvedUrl.startsWith("file://", ignoreCase = true)) {
            val localFile = File(resolvedUrl.removePrefix("file://"))
            if (localFile.exists() && localFile.isFile && localFile.length() > 0L) {
                return localFile
            }
        }
        val mediaMgr = mediaCache ?: return null
        val resolvedFile = if (resolvedUrl != file.url) file.copy(url = resolvedUrl) else file
        val primaryKey = MediaCacheKey.forMessageFile(roomId, messageId, resolvedFile)
        mediaMgr.getCachedFile(primaryKey, touchAccess = true)?.let { return it }
        if (resolvedFile !== file) {
            val legacyKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
            mediaMgr.getCachedFile(legacyKey, touchAccess = true)?.let { return it }
        }
        if (resolvedUrl.isBlank()) return null
        val downloaded = mediaMgr.downloadAndCache(
            cacheKey = primaryKey,
            roomId = roomId,
            messageId = messageId,
            category = MediaCacheCategory.VOICE,
            url = resolvedUrl,
            suggestedName = file.name,
            mimeType = file.type,
        )
        val resultFile = downloaded.getOrNull()
        if (resultFile != null) {
            onMain { cacheRevision += 1 }
        }
        return resultFile
    }

    fun setDimChatWallpaperInDarkMode(enabled: Boolean) =
        updatePrefs { it.copy(dimChatWallpaperInDarkMode = enabled) }

    fun setGlobalChatWallpaper(wallpaper: ChatWallpaper, clearRoomOverrides: Boolean = false) {
        updatePrefs { current ->
            current.copy(
                globalChatWallpaper = wallpaper,
                roomChatWallpapers = if (clearRoomOverrides) emptyMap() else current.roomChatWallpapers,
            )
        }
        pruneUnusedWallpapers()
    }

    fun setRoomChatWallpaper(roomId: Long, wallpaper: ChatWallpaper?) {
        updatePrefs { current ->
            val updated = current.roomChatWallpapers.toMutableMap()
            if (wallpaper == null) {
                updated.remove(roomId)
            } else {
                updated[roomId] = wallpaper
            }
            current.copy(roomChatWallpapers = updated)
        }
        pruneUnusedWallpapers()
    }

    private fun pruneUnusedWallpapers() {
        val dir = resolvedPaths?.wallpapersDir ?: return
        val snapshot = prefsState
        val activePaths = buildSet {
            snapshot.globalChatWallpaper.imagePath?.takeIf { it.isNotBlank() }?.let(::add)
            snapshot.globalChatWallpaper.sourceImagePath?.takeIf { it.isNotBlank() }?.let(::add)
            snapshot.roomChatWallpapers.values.forEach { wp ->
                wp.imagePath?.takeIf { it.isNotBlank() }?.let(::add)
                wp.sourceImagePath?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        ioScope.launch {
            ChatWallpaperStorage.pruneUnused(dir, activePaths)
        }
    }
    fun setBackgroundKeepAlive(enabled: Boolean) {
        updatePrefs { it.copy(backgroundKeepAlive = enabled) }
        syncForegroundService()
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        updatePrefs { it.copy(notificationsEnabled = enabled) }
        if (!enabled) {
            clearAllPendingNotifies()
        }
    }

    fun setNotifyWhenAppForegroundOtherRoom(enabled: Boolean) =
        updatePrefs { it.copy(notifyWhenAppForegroundOtherRoom = enabled) }

    fun setNotifySystemRequests(enabled: Boolean) =
        updatePrefs { it.copy(notifySystemRequests = enabled) }

    fun setShowFetchMessageToast(enabled: Boolean) =
        updatePrefs { it.copy(showFetchMessageToast = enabled) }

    fun setAutoStartOnBoot(enabled: Boolean) =
        updatePrefs { it.copy(autoStartOnBoot = enabled) }

    fun markNotificationPermissionPrompted() =
        updatePrefs { it.copy(hasPromptedNotificationPermission = true) }

    fun markLocalNetworkPermissionPrompted() =
        updatePrefs { it.copy(hasPromptedLocalNetworkPermission = true) }

    fun onNotificationPermissionChanged(granted: Boolean) {
        syncForegroundService()
        if (!granted) {
            emitToast("未授予通知权限，后台消息提醒与状态栏保活通知可能无法显示")
        }
    }

    fun shouldMaintainBackgroundConnection(): Boolean =
        prefsState.backgroundKeepAlive &&
            !manuallyDisconnected &&
            prefsState.bridgeConfig.serverUrl.isNotBlank() &&
            Ed25519Auth.isValidPrivateKeyHex(prefsState.bridgeConfig.privateKey) &&
            sessionState !is BridgeSessionState.AuthFailed

    fun currentKeepAliveStatus(): KeepAliveStatus = KeepAlivePolicy.resolveStatus(
        keepAliveEnabled = prefsState.backgroundKeepAlive,
        hasValidConfig = prefsState.bridgeConfig.serverUrl.isNotBlank() &&
            Ed25519Auth.isValidPrivateKeyHex(prefsState.bridgeConfig.privateKey),
        manuallyDisconnected = manuallyDisconnected,
        sessionState = sessionState,
        isNetworkAvailable = isNetworkAvailable,
        appName = appContext?.getString(R.string.app_name) ?: "Hikaria",
    )

    fun onNetworkStateChanged(
        available: Boolean,
        networkSignature: Long? = null,
        isWifi: Boolean? = null,
    ) = onMain {
        val availabilityChanged = isNetworkAvailable != available
        isNetworkAvailable = available
        if (!available) {
            isOnWifi = false
        } else if (isWifi != null) {
            isOnWifi = isWifi
        }
        val validSig = networkSignature?.takeIf { it != 0L }
        val prevOnlineSig = lastOnlineNetworkSignature
        val networkChanged = available && validSig != null && prevOnlineSig != null && prevOnlineSig != validSig
        val recoveredFromOffline = availabilityChanged && available
        if (available && validSig != null) {
            lastOnlineNetworkSignature = validSig
        }
        val cfg = prefsState.bridgeConfig
        val canAutoManage = !manuallyDisconnected &&
            cfg.serverUrl.isNotBlank() &&
            Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey) &&
            sessionState !is BridgeSessionState.AuthFailed
        val hasMultiAuto = cfg.autoSelectEndpoint && cfg.serverUrls.size > 1
        if (available && (networkChanged || recoveredFromOffline) && canAutoManage && hasMultiAuto) {
            if (isEndpointSocketConnected()) {
                scheduleAutoEndpointEvaluation(force = true, aggressive = false)
            } else {
                connectBridge()
            }
        } else if (available && shouldMaintainBackgroundConnection() && !isEndpointSocketConnected()) {
            ensureConnectedFromBackground()
        }
        if (availabilityChanged) {
            syncForegroundService()
        }
    }

    fun ensureConnectedFromBackground() = onMain {
        if (!shouldMaintainBackgroundConnection() || isEndpointSocketConnected()) return@onMain
        if (sessionState is BridgeSessionState.Connecting || sessionState is BridgeSessionState.Authenticating) {
            return@onMain
        }
        val cfg = prefsState.bridgeConfig
        if (cfg.autoSelectEndpoint && cfg.serverUrls.size > 1) {
            connectBridge()
        } else if (bridgeClient.hasActiveSocket) {
            sessionState = BridgeSessionState.Connecting
            bridgeClient.reconnectIfDisconnected()
            syncForegroundService()
        } else {
            connectBridge()
        }
    }

    fun reconnectBridgeFromBackground() = onMain {
        manuallyDisconnected = false
        val cfg = prefsState.bridgeConfig
        if (cfg.serverUrl.isBlank() || !Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey)) return@onMain
        connectBridge()
    }

    fun sendMessageFromNotification(roomId: Long, rawContent: String): Boolean {
        val text = rawContent.trim()
        if (text.isEmpty() || !isBridgeReadyForOutgoing() || sessionState !is BridgeSessionState.Connected) return false
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val self = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Text(text, emptyList())
        val outgoingMd = prepareOutgoingHikariaMarkdown(text, emptyList())
        val wireContent = outgoingMd?.fallbackContent ?: text
        val sentOk = sendTextViaBridge(
            roomId = roomId,
            content = wireContent,
            replyTo = null,
            atMentions = emptyList(),
            clientMsgId = pendingId,
            hikariaMarkdown = outgoingMd?.hikariaMarkdown,
            onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
            onRejected = {
                onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，消息发送失败")
            },
        )
        if (!sentOk) {
            pendingOutgoingMeta.remove(pendingId)
            outgoingSendTracker.remove(pendingId)
            return false
        }
        outgoingSendTracker.markDispatched(pendingId, attemptToken)
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = self?.uin ?: 0L,
            username = self?.nick?.ifBlank { "我" } ?: "我",
            content = wireContent,
            hikariaMarkdown = outgoingMd?.hikariaMarkdown,
            timestamp = timestamp,
            time = now,
            isSelf = true,
            sendStatus = SendStatus.SENDING,
        )
        appendOptimisticMessages(roomId, listOf(pendingMsg))
        schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
        return true
    }

    fun loadRoamingStamps(forceRefresh: Boolean = false) {
        if (!bridgeClient.isConnected || isLoadingStamps) return
        if (!forceRefresh && roamingStamps.isNotEmpty()) return
        isLoadingStamps = true
        ioScope.launch {
            val res = bridgeClient.fetchRoamingStamps(forceRefresh)
            onMain {
                isLoadingStamps = false
                res.onSuccess {
                    roamingStamps = it
                    persistRoamingStamps(it)
                }.onFailure { err -> emitToast(err.message ?: "获取收藏表情失败") }
            }
        }
    }

    fun searchStickers(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty() || !bridgeClient.isConnected) {
            stickerSearchResults = emptyList()
            return
        }
        isSearchingStickers = true
        ioScope.launch {
            val res = bridgeClient.searchEmoticons(clean)
            onMain {
                isSearchingStickers = false
                res.onSuccess { (items, _) ->
                    stickerSearchResults = items
                    if (items.isEmpty()) emitToast("未搜索到相关表情")
                }.onFailure { err ->
                    emitToast(err.message ?: "搜索表情失败")
                }
            }
        }
    }

    fun sendSticker(roomId: Long, stickerUrl: String, thumbnailUrl: String = stickerUrl): Boolean {
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法发送表情")
            return false
        }
        val cleanThumb = thumbnailUrl.ifBlank { stickerUrl }
        val replyMsg = replyingTo?.takeIf { it.roomId == roomId }
        reattachToLiveTailForOutgoing(roomId)
        val existingSnapshot = messagesByRoom[roomId].orEmpty()
        val now = nextOptimisticBaseTime(roomId)
        val timestamp = formatHourMinute(now)
        val selfAccount = (sessionState as? BridgeSessionState.Connected)?.account
        val pendingId = "pending-${nextMessageSeq.incrementAndGet()}"
        val attemptToken = outgoingSendTracker.registerInitial(roomId, pendingId, existingSnapshot)
        val replyPreview = replyMsg?.let { ReplyPreview.fromMessage(it) }
        val cachedMeta = MediaVisualMetaCache.get(null, stickerUrl)
        val pendingMsg = Message(
            id = pendingId,
            roomId = roomId,
            senderId = selfAccount?.uin ?: 0L,
            username = selfAccount?.nick?.ifBlank { "我" } ?: "我",
            content = "",
            timestamp = timestamp,
            time = now,
            isSelf = true,
            files = listOf(
                MessageFile(
                    type = QqImageUrlPolicy.inferImageMimeFromUrl(stickerUrl, fallback = "image/png"),
                    url = stickerUrl,
                    width = cachedMeta?.width,
                    height = cachedMeta?.height,
                    isFace = true,
                    picSubType = MessageVisualClassifier.QQ_PIC_SUB_TYPE_STICKER,
                    summary = prefsState.effectiveCustomMessageSummary,
                ),
            ),
            replyTo = replyPreview,
            sendStatus = SendStatus.SENDING,
        )
        pendingOutgoingMeta[pendingId] = PendingOutgoingPayload.Sticker(stickerUrl)
        appendOptimisticMessages(roomId, listOf(pendingMsg))
        replyingTo = null
        clearDraftAfterSend(roomId, clearText = false, clearReply = true)

        val stickerJob = ioScope.launch(start = CoroutineStart.LAZY) {
            if (!currentCoroutineContext().isActive ||
                !pendingOutgoingMeta.containsKey(pendingId) ||
                !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
            ) {
                return@launch
            }
            val sentOk = sendStickerViaBridge(
                roomId = roomId,
                stickerUrl = stickerUrl,
                replyTo = replyMsg,
                imageSummary = prefsState.effectiveCustomMessageSummary,
                clientMsgId = pendingId,
                onAck = { ack -> handleBridgeSendAck(roomId, pendingId, attemptToken, ack) },
                onRejected = {
                    onVolatileEmitRejected(roomId, pendingId, attemptToken, "Bifröst 连接已断开，表情发送失败")
                },
            )
            if (sentOk) {
                outgoingSendTracker.markDispatched(pendingId, attemptToken)
            }
            onMain {
                if (!pendingOutgoingMeta.containsKey(pendingId) ||
                    !outgoingSendTracker.isCurrentAttempt(pendingId, attemptToken)
                ) {
                    return@onMain
                }
                if (sentOk) {
                    schedulePendingTimeout(roomId, pendingId, attemptToken = attemptToken)
                } else {
                    outgoingSendTracker.markLocalFailure(pendingId, attemptToken)
                    markPendingFailed(roomId, pendingId)
                    emitToast("表情发送失败")
                }
            }
        }
        registerAndStartPendingJob(pendingId, stickerJob)
        recordRecentRemoteSticker(stickerUrl, cleanThumb)
        return true
    }

    fun resolveLocalStickerFile(packId: String, fileName: String): File? =
        localStickerLibrary?.stickerFile(packId, fileName)

    fun refreshLocalStickers() {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val loaded = runCatching { lib.loadIndex() }.getOrNull() ?: return@launch
            onMain {
                if (localStickerIndex != loaded) {
                    localStickerIndex = loaded
                }
            }
        }
    }

    fun recordRecentQqFace(faceId: Int) {
        localStickerIndex = localStickerIndex.copy(
            recentFaceIds = recordRecentFaceId(localStickerIndex.recentFaceIds, faceId),
        )
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.recordRecentFace(faceId)
            onMain { localStickerIndex = updated }
        }
    }

    fun recordRecentRemoteSticker(url: String, thumbnailUrl: String = url) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanThumb = thumbnailUrl.trim().ifBlank { cleanUrl }
        val optimistic = RecentStickerEntry.Remote(
            url = cleanUrl,
            thumbnailUrl = cleanThumb,
            usedAt = System.currentTimeMillis(),
        )
        localStickerIndex = localStickerIndex.copy(
            recentStickers = recordRecentStickerEntry(localStickerIndex.recentStickers, optimistic),
        )
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.recordRecentRemoteSticker(cleanUrl, cleanThumb)
            onMain { localStickerIndex = updated }
        }
    }

    fun recordRecentLocalSticker(packId: String, entry: LocalStickerEntry) {
        val optimistic = RecentStickerEntry.Local(
            packId = packId,
            stickerId = entry.id,
            fileName = entry.fileName,
            mimeType = entry.mimeType,
            usedAt = System.currentTimeMillis(),
        )
        localStickerIndex = localStickerIndex.copy(
            recentStickers = recordRecentStickerEntry(localStickerIndex.recentStickers, optimistic),
        )
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.recordRecentLocalSticker(packId, entry)
            onMain { localStickerIndex = updated }
        }
    }

    fun removeRecentSticker(key: String) {
        val lib = localStickerLibrary ?: return
        localStickerIndex = localStickerIndex.copy(
            recentStickers = localStickerIndex.recentStickers.filterNot { it.key == key },
        )
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.removeRecentSticker(key)
            onMain { localStickerIndex = updated }
        }
    }

    fun clearRecentStickers() {
        val lib = localStickerLibrary ?: return
        localStickerIndex = localStickerIndex.copy(recentStickers = emptyList())
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.clearRecentStickers()
            onMain {
                localStickerIndex = updated
                emitToast("已清空最近使用")
            }
        }
    }

    fun updateLastEmojiPanelTab(tabKey: String) {
        val clean = tabKey.trim().ifBlank { EMOJI_PANEL_TAB_QQ_FACE }
        if (localStickerIndex.lastPanelTabKey == clean) return
        localStickerIndex = localStickerIndex.copy(lastPanelTabKey = clean)
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            lib.updateLastPanelTab(clean)
        }
    }

    fun setBridgeStickerSyncEnabled(enabled: Boolean) {
        if (prefsState.bridgeStickerSync == enabled) return
        updatePrefs { it.copy(bridgeStickerSync = enabled) }
        if (enabled && isBridgeConnected && supportsBridgeStickerSync) {
            scheduleStickerSync(100L)
        }
    }

    fun scheduleStickerSync(delayMs: Long = 800L) {
        if (!prefsState.bridgeStickerSync || !isBridgeConnected || !supportsBridgeStickerSync) return
        stickerSyncDebounceJob?.cancel()
        stickerSyncDebounceJob = ioScope.launch {
            delay(delayMs)
            onMain {
                syncLocalStickersWithBridge(manual = false)
            }
        }
    }

    fun syncLocalStickersWithBridge(manual: Boolean = false) {
        val lib = localStickerLibrary ?: return
        val coordinator = stickerSyncCoordinator ?: return
        if (!isBridgeConnected || !supportsBridgeStickerSync) {
            if (manual) emitToast("当前 Bifröst 不支持或未连接表情同步")
            return
        }
        if (isSyncingStickers) {
            pendingStickerResync = true
            return
        }
        isSyncingStickers = true
        ioScope.launch(stickerWriteDispatcher) {
            var finalResult = StickerSyncResult(ok = false, error = "未执行同步")
            try {
                do {
                    pendingStickerResync = false
                    val url = bridgeClient.currentBaseUrl
                    if (url.isBlank() || !bridgeClient.isConnected || !bridgeClient.supportsStickerSync) {
                        finalResult = StickerSyncResult(ok = false, error = "Bifröst 连接已断开")
                        break
                    }
                    finalResult = coordinator.syncOnce(url, bridgeClient.stickerSyncTransport())
                    val loaded = runCatching { lib.loadIndex() }.getOrNull()
                    if (loaded != null) {
                        onMain { localStickerIndex = loaded }
                    }
                } while (pendingStickerResync && prefsState.bridgeStickerSync && bridgeClient.isConnected)
            } finally {
                onMain {
                    isSyncingStickers = false
                    if (manual) {
                        if (!finalResult.ok) {
                            emitToast("表情包同步失败：${finalResult.error ?: "未知错误"}")
                        } else {
                            val parts = listOfNotNull(
                                finalResult.uploaded.takeIf { it > 0 }?.let { "上传 $it" },
                                finalResult.downloaded.takeIf { it > 0 }?.let { "下载 $it" },
                                finalResult.deletedLocal.takeIf { it > 0 }?.let { "删除本地 $it" },
                                finalResult.deletedRemote.takeIf { it > 0 }?.let { "删除远端 $it" },
                            )
                            emitToast(
                                if (parts.isNotEmpty()) "表情包同步完成（${parts.joinToString("，")}）" else "表情包已是最新",
                            )
                        }
                    }
                }
            }
        }
    }

    fun importLocalStickerUris(
        uris: List<Uri>,
        targetPackId: String? = null,
        newPackName: String? = null,
        onComplete: ((String) -> Unit)? = null,
    ) {
        val ctx = appContext ?: return
        val lib = localStickerLibrary ?: return
        if (uris.isEmpty() || isImportingStickers) return
        isImportingStickers = true
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching {
                lib.importImagesFromUris(
                    contentResolver = ctx.contentResolver,
                    uris = uris,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                )
            }
            onMain {
                isImportingStickers = false
                res.onSuccess { imported ->
                    localStickerIndex = imported.index
                    val msg = if (imported.importedCount > 0) {
                        "已导入 ${imported.importedCount} 张表情到「${imported.pack.name}」"
                    } else {
                        "未找到可导入的图片文件"
                    }
                    emitToast(msg)
                    onComplete?.invoke(msg)
                    if (imported.importedCount > 0) scheduleStickerSync()
                }.onFailure { err ->
                    val msg = err.message ?: "导入图片失败"
                    emitToast(msg)
                    onComplete?.invoke(msg)
                }
            }
        }
    }

    fun importLocalStickerZip(
        zipUri: Uri,
        targetPackId: String? = null,
        newPackName: String? = null,
        onComplete: ((String) -> Unit)? = null,
    ) {
        val ctx = appContext ?: return
        val lib = localStickerLibrary ?: return
        if (isImportingStickers) return
        isImportingStickers = true
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching {
                lib.importFromZipUri(
                    contentResolver = ctx.contentResolver,
                    zipUri = zipUri,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                )
            }
            onMain {
                isImportingStickers = false
                res.onSuccess { imported ->
                    localStickerIndex = imported.index
                    val msg = if (imported.importedCount > 0) {
                        "已从 ZIP 导入 ${imported.importedCount} 张表情到「${imported.pack.name}」"
                    } else {
                        "ZIP 包内未发现可用表情图片"
                    }
                    emitToast(msg)
                    onComplete?.invoke(msg)
                    if (imported.importedCount > 0) scheduleStickerSync()
                }.onFailure { err ->
                    val msg = err.message ?: "导入 ZIP 表情包失败"
                    emitToast(msg)
                    onComplete?.invoke(msg)
                }
            }
        }
    }

    fun importLocalStickerFolder(
        treeUri: Uri,
        targetPackId: String? = null,
        newPackName: String? = null,
        onComplete: ((String) -> Unit)? = null,
    ) {
        val ctx = appContext ?: return
        val lib = localStickerLibrary ?: return
        if (isImportingStickers) return
        isImportingStickers = true
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching {
                lib.importFromDirectoryTreeUri(
                    contentResolver = ctx.contentResolver,
                    treeUri = treeUri,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                )
            }
            onMain {
                isImportingStickers = false
                res.onSuccess { imported ->
                    localStickerIndex = imported.index
                    val msg = if (imported.importedCount > 0) {
                        "已从文件夹导入 ${imported.importedCount} 张表情到「${imported.pack.name}」"
                    } else {
                        "文件夹内未发现可用的表情图片"
                    }
                    emitToast(msg)
                    onComplete?.invoke(msg)
                    if (imported.importedCount > 0) scheduleStickerSync()
                }.onFailure { err ->
                    val msg = err.message ?: "导入文件夹失败"
                    emitToast(msg)
                    onComplete?.invoke(msg)
                }
            }
        }
    }

    fun renameLocalStickerPack(packId: String, newName: String) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching { lib.renamePack(packId, newName) }
            onMain {
                res.onSuccess { updated ->
                    localStickerIndex = updated
                    emitToast("已重命名表情包")
                    scheduleStickerSync()
                }.onFailure { err ->
                    emitToast(err.message ?: "重命名表情包失败")
                }
            }
        }
    }

    fun moveLocalStickerPack(packId: String, delta: Int) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val updated = lib.movePack(packId, delta)
            onMain { localStickerIndex = updated }
        }
    }

    fun deleteLocalStickerPack(packId: String) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching { lib.deletePack(packId) }
            onMain {
                res.onSuccess { updated ->
                    localStickerIndex = updated
                    emitToast("已删除本地表情包")
                    scheduleStickerSync()
                }.onFailure { err ->
                    emitToast(err.message ?: "删除本地表情包失败")
                }
            }
        }
    }

    fun deleteLocalSticker(packId: String, stickerId: String) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching { lib.deleteSticker(packId, stickerId) }
            onMain {
                res.onSuccess { updated ->
                    localStickerIndex = updated
                    emitToast("已移出表情")
                    scheduleStickerSync()
                }.onFailure { err ->
                    emitToast(err.message ?: "移出表情失败")
                }
            }
        }
    }

    fun saveImageToLocalStickers(
        bytes: ByteArray,
        fileNameHint: String? = null,
        mimeType: String? = null,
        targetPackId: String? = null,
        newPackName: String? = null,
        prepend: Boolean = false,
    ) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching {
                lib.saveBytesToPack(
                    bytes = bytes,
                    fileNameHint = fileNameHint,
                    mimeType = mimeType,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                    prepend = prepend,
                )
            }
            onMain {
                res.onSuccess { (updatedIndex, entry) ->
                    localStickerIndex = updatedIndex
                    val savedPack = updatedIndex.packs.firstOrNull { pack ->
                        pack.stickers.any { it.id == entry.id }
                    }
                    emitToast(
                        if (savedPack != null) "已保存到「${savedPack.name}」" else "已保存到本地表情库",
                    )
                    scheduleStickerSync()
                }.onFailure { err ->
                    emitToast(err.message ?: "保存表情失败")
                }
            }
        }
    }

    fun saveRemoteImageToLocalStickers(
        url: String,
        fileNameHint: String? = null,
        cachedFile: File? = null,
        targetPackId: String? = null,
        newPackName: String? = null,
        prepend: Boolean = false,
    ) {
        val lib = localStickerLibrary ?: return
        ioScope.launch(stickerWriteDispatcher) {
            val res = runCatching {
                val (bytes, mime) = if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                    if (cachedFile.length() > 15L * 1024L * 1024L) {
                        error("表情文件超过 15 MB 限制")
                    }
                    cachedFile.readBytes() to guessStickerMimeType(cachedFile.name)
                } else {
                    require(url.isNotBlank()) { "表情链接为空" }
                    val client = if (BridgeHealthClient.isLocalAddress(url)) {
                        localStickerHttpClient
                    } else {
                        sharedStickerHttpClient
                    }
                    val request = Request.Builder().url(url).get().build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("下载表情失败 (HTTP ${response.code})")
                        val body = response.body ?: error("表情内容为空")
                        val bodyBytes = body.byteStream().use { stream ->
                            readBoundedBytesOrThrow(stream, 15L * 1024L * 1024L, "表情文件超过 15 MB 限制")
                        }
                        val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
                        bodyBytes to contentType
                    }
                }
                lib.saveBytesToPack(
                    bytes = bytes,
                    fileNameHint = fileNameHint,
                    mimeType = mime,
                    targetPackId = targetPackId,
                    newPackName = newPackName,
                    prepend = prepend,
                )
            }
            onMain {
                res.onSuccess { (updatedIndex, entry) ->
                    localStickerIndex = updatedIndex
                    val savedPack = updatedIndex.packs.firstOrNull { pack ->
                        pack.stickers.any { it.id == entry.id }
                    }
                    emitToast(
                        if (savedPack != null) "已保存到「${savedPack.name}」" else "已保存到本地表情库",
                    )
                    scheduleStickerSync()
                }.onFailure { err ->
                    emitToast(err.message ?: "保存到本地表情库失败")
                }
            }
        }
    }

    fun sendLocalSticker(roomId: Long, packId: String, entry: LocalStickerEntry): Boolean {
        if (!isBridgeReadyForOutgoing()) {
            emitToast("Bifröst 未连接，无法发送表情")
            return false
        }
        val file = localStickerLibrary?.stickerFile(packId, entry.fileName)
        if (file == null) {
            emitToast("本地表情文件不存在")
            return false
        }
        ioScope.launch {
            val exists = file.exists()
            val bytes = if (exists) runCatching { file.readBytes() }.getOrNull() else null
            onMain {
                if (!exists) {
                    emitToast("本地表情文件不存在")
                } else if (bytes == null || bytes.isEmpty()) {
                    emitToast("无法读取本地表情文件")
                } else {
                    sendImage(roomId = roomId, imageBytes = bytes, mimeType = entry.mimeType, asSticker = true)
                    recordRecentLocalSticker(packId, entry)
                }
            }
        }
        return true
    }

    suspend fun fetchForwardMessages(resId: String, fileName: String = "MultiMsg"): Result<List<Message>> {
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接"))
        }
        return bridgeClient.fetchForwardMessages(resId, fileName)
    }

    fun syncForegroundService() {
        val ctx = appContext ?: return
        val status = currentKeepAliveStatus()
        if (status.shouldRunService) {
            BridgeForegroundService.startOrUpdate(ctx, status)
            BridgeKeepAliveWorker.enqueuePeriodic(ctx)
        } else {
            BridgeForegroundService.stop(ctx)
            BridgeKeepAliveWorker.cancel(ctx)
        }
    }

    private fun enqueuePendingNotify(event: BridgeNotifyEvent) {
        val job = ioScope.launch {
            delay(800L)
            onMain {
                val queue = pendingNotifyByRoom[event.roomId] ?: return@onMain
                val idx = queue.indexOfFirst { it.event == event }
                if (idx >= 0) {
                    queue.removeAt(idx)
                    if (queue.isEmpty()) pendingNotifyByRoom.remove(event.roomId)
                    val viewingSameRoom = appForegroundState && selectedRoomId == event.roomId
                    appContext?.let { ctx ->
                        BridgeNotificationManager.notifyFromBridgeEvent(
                            context = ctx,
                            event = event,
                            room = roomById(event.roomId),
                            prefs = prefsState,
                            isForegroundViewingRoom = viewingSameRoom,
                            isAppForeground = appForegroundState,
                            selfName = selfAccount?.nick?.ifBlank { "我" } ?: "我",
                            selfUin = selfAccount?.uin ?: 0L,
                            notificationMode = effectiveNotificationMode,
                            accountId = accountId,
                        )
                    }
                }
            }
        }
        pendingNotifyByRoom.getOrPut(event.roomId) { ArrayDeque() }.addLast(PendingNotifyRecord(event, job))
    }

    private fun consumePendingNotify(roomId: Long): BridgeNotifyEvent? {
        val queue = pendingNotifyByRoom[roomId] ?: return null
        val record = queue.removeFirstOrNull()
        if (queue.isEmpty()) pendingNotifyByRoom.remove(roomId)
        record?.fallbackJob?.cancel()
        return record?.event
    }

    private fun clearAllPendingNotifies() {
        pendingNotifyByRoom.values.forEach { queue ->
            queue.forEach { it.fallbackJob.cancel() }
        }
        pendingNotifyByRoom.clear()
    }

    fun addBridgeEndpoint(rawUrl: String): Result<String> {
        val cfg = prefsState.bridgeConfig
        val mutation = BridgeEndpointPolicy.addEndpoint(cfg.serverUrls, cfg.pinnedServerUrl, rawUrl)
            .getOrElse { return Result.failure(it) }
        val shouldReconnect = activeEndpoint.isNotBlank() &&
            (sessionState is BridgeSessionState.Error || sessionState is BridgeSessionState.AuthFailed)
        applyBridgeEndpointMutation(mutation, reconnectIfActiveChanged = shouldReconnect, affectedOldUrl = null)
        if (!shouldReconnect) {
            if (mutation.pinnedServerUrl.isEmpty() &&
                mutation.serverUrls.size > 1 &&
                !manuallyDisconnected &&
                Ed25519Auth.isValidPrivateKeyHex(prefsState.bridgeConfig.privateKey) &&
                activeEndpoint.isNotBlank()
            ) {
                scheduleAutoEndpointEvaluation(force = true, aggressive = false)
            } else {
                ioScope.launch { probeBridgeEndpoints(mutation.serverUrls) }
            }
        }
        return Result.success(mutation.normalizedTarget)
    }

    fun replaceBridgeEndpoint(oldUrl: String, newRawUrl: String): Result<String> {
        val cfg = prefsState.bridgeConfig
        val mutation = BridgeEndpointPolicy.replaceEndpoint(cfg.serverUrls, cfg.pinnedServerUrl, oldUrl, newRawUrl)
            .getOrElse { return Result.failure(it) }
        val shouldReconnect = oldUrl.trim() == activeEndpoint ||
            (mutation.pinnedServerUrl == mutation.normalizedTarget && activeEndpoint.isNotBlank())
        applyBridgeEndpointMutation(mutation, reconnectIfActiveChanged = shouldReconnect, affectedOldUrl = oldUrl.trim())
        if (!shouldReconnect) {
            if (mutation.pinnedServerUrl.isEmpty() &&
                mutation.serverUrls.size > 1 &&
                !manuallyDisconnected &&
                Ed25519Auth.isValidPrivateKeyHex(prefsState.bridgeConfig.privateKey) &&
                activeEndpoint.isNotBlank()
            ) {
                scheduleAutoEndpointEvaluation(force = true, aggressive = false)
            } else {
                ioScope.launch { probeBridgeEndpoints(mutation.serverUrls) }
            }
        }
        return Result.success(mutation.normalizedTarget)
    }

    fun removeBridgeEndpoint(url: String): Boolean {
        val cfg = prefsState.bridgeConfig
        val mutation = BridgeEndpointPolicy.removeEndpoint(cfg.serverUrls, cfg.pinnedServerUrl, url)
            ?: return false
        val shouldReconnect = url.trim() == activeEndpoint
        applyBridgeEndpointMutation(mutation, reconnectIfActiveChanged = shouldReconnect, affectedOldUrl = url.trim())
        return true
    }

    fun updateBridgePrivateKey(privateKey: String, autoConnect: Boolean = true) {
        val cfg = prefsState.bridgeConfig
        updateBridgeEndpoints(
            serverUrls = cfg.serverUrls,
            pinnedServerUrl = cfg.pinnedServerUrl,
            privateKey = privateKey,
            autoConnect = autoConnect,
        )
    }

    private fun applyBridgeEndpointMutation(
        mutation: BridgeEndpointMutation,
        reconnectIfActiveChanged: Boolean,
        affectedOldUrl: String?,
    ) {
        val cfg = prefsState.bridgeConfig
        val cleanUrls = mutation.serverUrls
        updatePrefs {
            it.copy(
                bridgeConfig = cfg.copy(
                    serverUrl = cleanUrls.first(),
                    extraServerUrls = cleanUrls.drop(1),
                    pinnedServerUrl = mutation.pinnedServerUrl,
                ),
            )
        }
        endpointLatencies = endpointLatencies.filterKeys { it in cleanUrls && it != affectedOldUrl }
        endpointUnreachable = endpointUnreachable.filterTo(mutableSetOf()) { it in cleanUrls && it != affectedOldUrl }
        syncEndpointMonitorLoop()
        onAccountIdentityChanged?.invoke(
            accountId,
            selfAccount?.uin ?: 0L,
            selfAccount?.nick.orEmpty(),
            cleanUrls.first(),
        )
        connectionState = ConnectionState.Idle
        if (reconnectIfActiveChanged &&
            !manuallyDisconnected &&
            Ed25519Auth.isValidPrivateKeyHex(cfg.privateKey)
        ) {
            connectBridge()
        }
    }

    fun updateBridgeEndpoints(
        serverUrls: List<String>,
        pinnedServerUrl: String,
        privateKey: String,
        autoConnect: Boolean = true,
    ) {
        val cleanUrls = serverUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { listOf(BridgeConfig.DEFAULT_BRIDGE_URL) }
        val cleanPinned = pinnedServerUrl.trim().takeIf { it in cleanUrls }.orEmpty()
        val cleanKey = Ed25519Auth.normalizePrivateKeyHex(privateKey)
        updatePrefs {
            it.copy(
                bridgeConfig = BridgeConfig(
                    serverUrl = cleanUrls.first(),
                    privateKey = cleanKey,
                    extraServerUrls = cleanUrls.drop(1),
                    pinnedServerUrl = cleanPinned,
                ),
            )
        }
        endpointLatencies = endpointLatencies.filterKeys { it in cleanUrls }
        endpointUnreachable = endpointUnreachable.filterTo(mutableSetOf()) { it in cleanUrls }
        onAccountIdentityChanged?.invoke(
            accountId,
            selfAccount?.uin ?: 0L,
            selfAccount?.nick.orEmpty(),
            cleanUrls.first(),
        )
        connectionState = ConnectionState.Idle
        if (!Ed25519Auth.isValidPrivateKeyHex(cleanKey)) {
            disconnectBridge()
        } else if (autoConnect) {
            connectBridge()
        } else {
            syncEndpointMonitorLoop()
        }
    }

    suspend fun testBridgeConnection() {
        endpointReevaluateJob?.cancel()
        endpointReevaluateJob = null
        connectionState = ConnectionState.Testing
        isProbingEndpoints = true
        val seq = ++endpointProbeSeq
        val endpoints = prefsState.bridgeConfig.serverUrls
        val probeTargets = filterEndpointsForSilentProbe(endpoints).ifEmpty { endpoints }
        try {
            val results = pingAllEndpoints(probeTargets)
            val latencies = results.filterValues { it.ok }.mapValues { it.value.latencyMs }
            val unreachable = results.filterValues { !it.ok }.keys
            val done = CompletableDeferred<Unit>()
            onMain {
                runCatching {
                    val liveCfg = prefsState.bridgeConfig
                    if (seq == endpointProbeSeq && !closed) {
                        endpointLatencies = latencies
                        endpointUnreachable = unreachable
                        lastEndpointProbeAtMs = endpointClockMs()
                        val ordered = BridgeEndpointPolicy.order(
                            probeTargets,
                            latencies,
                            unreachable,
                            liveCfg.pinnedServerUrl,
                        )
                        val best = ordered.firstOrNull()?.let { results[it] }
                        connectionState = when {
                            best == null -> ConnectionState.Unreachable("没有可用的 Bifröst 地址")
                            best.ok -> ConnectionState.Reachable(best.latencyMs, best.message)
                            else -> ConnectionState.Unreachable(best.message)
                        }
                        if (!manuallyDisconnected &&
                            liveCfg.autoSelectEndpoint &&
                            endpoints.size > 1 &&
                            liveCfg.serverUrls == endpoints &&
                            activeEndpoint.isNotBlank() &&
                            Ed25519Auth.isValidPrivateKeyHex(liveCfg.privateKey) &&
                            sessionState !is BridgeSessionState.AuthFailed
                        ) {
                            maybeApplyAutoSwitch(
                                endpoints = endpoints,
                                latencies = latencies,
                                unreachable = unreachable,
                                ordered = ordered,
                                force = true,
                                aggressive = true,
                            )
                        }
                    }
                }
                done.complete(Unit)
            }
            done.await()
        } finally {
            onMain { if (seq == endpointProbeSeq) isProbingEndpoints = false }
        }
    }

    private fun refreshRoomProfilesOnOpen(roomId: Long) {
        if (!bridgeClient.isConnected) return
        val selfUin = selfAccount?.uin ?: 0L
        val avatarIds = buildList {
            if (selfUin > 0L) add(selfUin)
            add(roomId)
            if (roomId < 0L) {
                messagesByRoom[roomId]
                    .orEmpty()
                    .asReversed()
                    .asSequence()
                    .map { it.senderId }
                    .filter { it > 0L }
                    .distinct()
                    .take(15)
                    .forEach(::add)
            }
        }
        scheduleAvatarRefresh(avatarIds)

        if (roomId < 0L) {
            loadGroupMembersIfNeeded(roomId, forceIfStale = true)
            ioScope.launch {
                val freshGroup = bridgeClient.fetchGroupInfo(-roomId) ?: return@launch
                onMain {
                    applySingleContactUpdate(freshGroup)
                }
            }
        } else if (roomId > 0L) {
            ioScope.launch {
                val freshFriend = bridgeClient.fetchFriendInfo(roomId) ?: return@launch
                onMain {
                    applySingleContactUpdate(freshFriend)
                }
            }
        }
    }

    private fun scheduleAvatarRefresh(entityIds: Collection<Long>, force: Boolean = false) {
        val cache = mediaCache ?: return
        val now = System.currentTimeMillis()
        val targets = entityIds
            .asSequence()
            .filter { it != 0L }
            .distinct()
            .filter { id ->
                if (force) return@filter true
                val last = avatarRefreshedAtMs[id] ?: 0L
                now - last >= AVATAR_REFRESH_COOLDOWN_MS
            }
            .toList()
        if (targets.isEmpty()) return
        for (id in targets) {
            avatarRefreshedAtMs[id] = now
            ioScope.launch {
                avatarRefreshSemaphore.withPermit {
                    val url = buildQqAvatarUrl(id)
                    val changed = cache.refreshAvatar(id, url)
                    if (changed) {
                        BridgeNotificationManager.evictAvatar(url)
                        onMain {
                            AvatarRefreshState.bump(id)
                        }
                    }
                }
            }
        }
    }

    internal fun applyContactNamesToRooms(friends: List<ContactItem>, groups: List<ContactItem>) {
        val byId = HashMap<Long, ContactItem>(friends.size + groups.size)
        for (f in friends) byId[f.id] = f
        for (g in groups) byId[g.id] = g
        if (byId.isEmpty()) return

        var changed = false
        val nextRooms = rooms.map { room ->
            val contact = byId[room.roomId] ?: return@map room
            val freshName = contact.name.trim()
            var updated = room
            if (freshName.isNotBlank() && freshName != room.roomName) {
                updated = updated.copy(roomName = freshName)
                changed = true
            }
            if (room.isGroup && contact.memberCount > 0 && contact.memberCount != updated.memberCount) {
                groupMemberCounts[room.roomId] = contact.memberCount
                updated = updated.copy(memberCount = contact.memberCount)
                changed = true
            }
            updated
        }
        if (changed) {
            rooms = nextRooms
            persistRooms(nextRooms)
        }
    }

    private fun applySingleContactUpdate(contact: ContactItem) {
        val freshName = contact.name.trim()
        if (freshName.isNotBlank()) {
            updateSingleRoom(contact.id) { room ->
                var updated = room
                if (freshName != room.roomName) {
                    updated = updated.copy(roomName = freshName)
                }
                if (room.isGroup && contact.memberCount > 0 && contact.memberCount != updated.memberCount) {
                    groupMemberCounts[room.roomId] = contact.memberCount
                    updated = updated.copy(memberCount = contact.memberCount)
                }
                updated
            }
        }

        val existingIdx = contacts.indexOfFirst { it.id == contact.id }
        if (existingIdx >= 0 && contacts[existingIdx] != contact) {
            val nextContacts = contacts.toMutableList().apply { set(existingIdx, contact) }
            contacts = nextContacts
            persistContacts(nextContacts)
        }
    }

    private fun updateSelfNicknameIfChanged(newNick: String) {
        val clean = newNick.trim()
        if (clean.isBlank()) return
        val connected = sessionState as? BridgeSessionState.Connected ?: return
        if (connected.account.nick == clean) return
        val updatedAccount = connected.account.copy(nick = clean)
        sessionState = connected.copy(account = updatedAccount)
        lastKnownAccount = updatedAccount
        onAccountIdentityChanged?.invoke(
            accountId,
            updatedAccount.uin,
            updatedAccount.nick,
            prefsState.bridgeConfig.serverUrl,
        )
    }

    private fun refreshContactsFromBridge() {
        val selfUin = selfAccount?.uin ?: 0L
        ioScope.launch {
            val friends = bridgeClient.fetchFriends()
            val groups = bridgeClient.fetchGroups()
            val selfContact = if (selfUin > 0L) {
                friends.firstOrNull { it.id == selfUin } ?: bridgeClient.fetchFriendInfo(selfUin)
            } else {
                null
            }
            val combined = if (friends.isNotEmpty() || groups.isNotEmpty()) {
                ContactAlphabetIndex.sortContacts(friends) + ContactAlphabetIndex.sortContacts(groups)
            } else {
                null
            }
            onMain {
                if (combined != null) {
                    contacts = combined
                    persistContacts(combined)
                    applyContactNamesToRooms(friends, groups)
                }
                if (selfContact != null) {
                    updateSelfNicknameIfChanged(selfContact.name)
                }
                val refreshIds = buildList(26) {
                    if (selfUin > 0L) add(selfUin)
                    addAll(topRoomIdsByUtime(rooms, 25))
                }
                scheduleAvatarRefresh(refreshIds)
            }
        }
    }

    private fun enrichRoomMemberCount(room: Room, existing: Room? = null): Room {
        if (!room.isGroup) return room
        val count = maxOf(room.memberCount, groupMemberCounts[room.roomId] ?: 0, existing?.memberCount ?: 0)
        if (count > 0) {
            groupMemberCounts[room.roomId] = count
        }
        return if (count != room.memberCount) room.copy(memberCount = count) else room
    }

    private fun applyGroupMemberCounts(counts: Map<Long, Int>) {
        counts.forEach { (rid, c) ->
            if (c > (groupMemberCounts[rid] ?: 0)) {
                groupMemberCounts[rid] = c
            }
        }
        var changed = false
        val nextRooms = rooms.map { room ->
            val target = groupMemberCounts[room.roomId]
            if (room.isGroup && target != null && target > room.memberCount) {
                changed = true
                room.copy(memberCount = target)
            } else {
                room
            }
        }
        if (changed) {
            rooms = nextRooms
            persistRooms(nextRooms)
        }
    }

    fun clearLocalCache() {
        clearLocalDatabase()
    }

    fun clearLocalDatabase() {
        val store = cacheStore ?: return
        val roomSnapshot = rooms
        ioScope.launch {
            store.clearChatDatabase()
            val updated = mediaCache?.computeStorageUsage(roomSnapshot)
            onMain {
                if (updated != null) storageUsage = updated
                emitToast("已清理本地消息数据库")
            }
        }
    }

    fun setKeepMediaPeriod(period: KeepMediaPeriod) {
        updatePrefs { it.copy(keepMediaPeriod = period) }
        val mediaMgr = mediaCache ?: return
        val maxSize = prefsState.maxCacheSize
        val roomSnapshot = rooms
        ioScope.launch {
            mediaMgr.enforcePolicy(period, maxSize)
            val updated = mediaMgr.computeStorageUsage(roomSnapshot)
            onMain {
                cacheRevision += 1
                storageUsage = updated
            }
        }
    }

    fun setMaxCacheSize(limit: CacheSizeLimit) {
        updatePrefs { it.copy(maxCacheSize = limit) }
        val mediaMgr = mediaCache ?: return
        val keepPeriod = prefsState.keepMediaPeriod
        val roomSnapshot = rooms
        ioScope.launch {
            mediaMgr.enforcePolicy(keepPeriod, limit)
            val updated = mediaMgr.computeStorageUsage(roomSnapshot)
            onMain {
                cacheRevision += 1
                storageUsage = updated
            }
        }
    }

    fun refreshStorageUsage() {
        val mediaMgr = mediaCache ?: return
        if (isCalculatingStorage) return
        isCalculatingStorage = true
        val roomSnapshot = rooms
        ioScope.launch {
            val summary = mediaMgr.computeStorageUsage(roomSnapshot)
            onMain {
                storageUsage = summary
                isCalculatingStorage = false
            }
        }
    }

    fun clearMediaCacheByCategories(categories: Set<MediaCacheCategory>) {
        if (categories.isEmpty()) return
        val mediaMgr = mediaCache ?: return
        val roomSnapshot = rooms
        ioScope.launch {
            mediaMgr.clearCategories(categories)
            val summary = mediaMgr.computeStorageUsage(roomSnapshot)
            onMain {
                cacheRevision += 1
                storageUsage = summary
                emitToast("已清理所选缓存")
            }
        }
    }

    fun clearRoomMediaCache(roomId: Long, categories: Set<MediaCacheCategory>? = null) {
        val mediaMgr = mediaCache ?: return
        val roomSnapshot = rooms
        ioScope.launch {
            mediaMgr.clearRoomCache(roomId, categories)
            val summary = mediaMgr.computeStorageUsage(roomSnapshot)
            onMain {
                cacheRevision += 1
                storageUsage = summary
                emitToast("已清理该会话缓存")
            }
        }
    }

    fun downloadAndOpenFile(
        roomId: Long,
        messageId: String,
        file: MessageFile,
        onReady: (File, String) -> Unit,
    ) {
        val mediaMgr = mediaCache
        if (mediaMgr == null) {
            emitToast("缓存管理器不可用")
            return
        }
        val cacheKey = MediaCacheKey.forMessageFile(roomId, messageId, file)
        ioScope.launch {
            val cached = mediaMgr.getCachedFileForMessageFile(
                roomId = roomId,
                messageId = messageId,
                file = file,
                resolvedUrl = BridgeJsonMapper.resolveBridgeAssetUrl(file.url, currentBridgeBaseUrl, file.type),
                touchAccess = true,
            ) ?: mediaMgr.getCachedFile(cacheKey, touchAccess = true)
            if (cached != null) {
                onMain { onReady(cached, file.type) }
                return@launch
            }
            onMain {
                resolveFileDownloadUrl(roomId, messageId, file) { resolvedUrl ->
                    if (fileDownloadProgress.containsKey(cacheKey)) {
                        emitToast("正在下载该文件，请稍候…")
                        return@resolveFileDownloadUrl
                    }
                    fileDownloadProgress = fileDownloadProgress + (cacheKey to 0f)
                    ioScope.launch {
                        val effectiveFile = if (resolvedUrl != file.url) file.copy(url = resolvedUrl) else file
                        var refreshedUrl: String? = null
                        val res = mediaMgr.downloadAndCache(
                            cacheKey = cacheKey,
                            roomId = roomId,
                            messageId = messageId,
                            category = MediaCacheKey.categoryForFile(file),
                            url = resolvedUrl,
                            suggestedName = file.name,
                            mimeType = file.type,
                            refreshUrlOnFailure = { failedUrl, _ ->
                                refreshRemoteMediaUrl(
                                    roomId = roomId,
                                    messageId = messageId,
                                    file = effectiveFile,
                                    previousUrl = failedUrl,
                                    persistToMessage = false,
                                )?.also { refreshedUrl = it }
                            },
                            onProgress = { ratio ->
                                onMain {
                                    updateFileDownloadProgressThrottled(cacheKey, ratio)
                                }
                            },
                        )
                        val finalRefreshed = refreshedUrl
                        if (res.isSuccess && !finalRefreshed.isNullOrBlank()) {
                            val refreshedKey = MediaCacheKey.forMessageFile(roomId, messageId, effectiveFile.copy(url = finalRefreshed))
                            if (refreshedKey != cacheKey) {
                                mediaMgr.aliasCachedEntry(
                                    fromKey = cacheKey,
                                    toKey = refreshedKey,
                                    roomId = roomId,
                                    messageId = messageId,
                                    sourceUrl = finalRefreshed,
                                )
                            }
                        }
                        onMain {
                            fileDownloadProgress = fileDownloadProgress - cacheKey
                            res.onSuccess { downloaded ->
                                if (!finalRefreshed.isNullOrBlank() && roomId != 0L && messageId.isNotBlank() && !messageId.startsWith("pending-")) {
                                    val roomMsgs = messagesByRoom[roomId]
                                    val msgIdx = if (roomMsgs != null) findMessageIndexExact(roomId, roomMsgs, messageId) else -1
                                    val fid = file.fid?.takeIf { it.isNotBlank() }
                                    val fileIdx = roomMsgs?.getOrNull(msgIdx)
                                        ?.files
                                        ?.indexOfFirst { it == file || it == effectiveFile || (file.order != null && it.order == file.order) || (!fid.isNullOrBlank() && it.fid == fid) }
                                        ?.takeIf { it >= 0 }
                                    applyRenewedUrlToMessage(roomId, messageId, finalRefreshed, fileIdx)
                                }
                                cacheRevision += 1
                                onReady(downloaded, file.type)
                            }.onFailure { err ->
                                emitToast(err.message ?: "下载文件失败")
                            }
                        }
                    }
                }
            }
        }
    }

    fun sendPoke(roomId: Long, userId: Long) {
        if (roomId == 0L || userId <= 0L) return
        if (AiAssistantIds.isAiAssistantRoom(roomId) || AiAssistantIds.isAiAssistantRoom(userId)) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法拍一拍")
            return
        }
        val selfUin = (sessionState as? BridgeSessionState.Connected)?.account?.uin ?: 0L
        val isSelfTarget = selfUin > 0L && userId == selfUin
        if (roomId < 0L) {
            bridgeClient.sendGroupPoke(-roomId, userId)
        } else {
            bridgeClient.sendGroupPoke(roomId, if (isSelfTarget) selfUin else roomId)
        }
        emitToast(if (isSelfTarget) "已拍一拍自己" else "已拍一拍对方")
    }

    fun sendGroupPoke(roomId: Long, userId: Long) = sendPoke(roomId, userId)

    fun sendGroupSign(roomId: Long) {
        if (roomId >= 0L) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法群打卡")
            return
        }
        bridgeClient.sendGroupSign(-roomId)
        emitToast("已提交群打卡")
    }

    fun setGroupNick(roomId: Long, nick: String) {
        val clean = nick.trim()
        if (roomId >= 0L || clean.isEmpty()) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法修改群昵称")
            return
        }
        bridgeClient.setGroupNick(-roomId, clean)
        emitToast("已更新群昵称")
    }

    private val groupAnnouncementClient: GroupAnnouncementClient by lazy {
        GroupAnnouncementClient(SharedHttpClients.groupApiClient)
    }
    private val groupEssenceClient: GroupEssenceClient by lazy {
        GroupEssenceClient(SharedHttpClients.groupApiClient)
    }
    private val groupAlbumClient: GroupAlbumClient by lazy {
        GroupAlbumClient(SharedHttpClients.groupApiClient)
    }
    private val groupHonorClient: GroupHonorClient by lazy {
        GroupHonorClient(SharedHttpClients.groupApiClient)
    }

    private val cachedCookiesByDomain = ConcurrentHashMap<String, Pair<String, Long>>()

    suspend fun fetchCookiesForDomain(
        domain: String,
        forceRefresh: Boolean = false,
    ): Result<String> {
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法获取登录凭证"))
        }
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedCookiesByDomain[domain]
            if (cached != null && now - cached.second < 300_000L && cached.first.isNotBlank()) {
                return Result.success(cached.first)
            }
        } else {
            cachedCookiesByDomain.remove(domain)
        }
        val fresh = bridgeClient.fetchCookies(domain).getOrElse {
            return Result.failure(it)
        }
        cachedCookiesByDomain[domain] = fresh to now
        return Result.success(fresh)
    }

    private suspend fun <T> withDomainCookies(
        domain: String,
        action: suspend (cookies: String, bkn: Long) -> Result<T>,
    ): Result<T> {
        val cookies = fetchCookiesForDomain(domain, forceRefresh = false).getOrElse {
            return Result.failure(it)
        }
        val bkn = GroupAnnouncementClient.computeBknFromCookies(cookies, selfAccount?.bkn ?: 0L)
        val firstResult = action(cookies, bkn)
        val err = firstResult.exceptionOrNull()
        val shouldRetry = (err is GroupAnnouncementApiException && (err.ec == 1 || err.ec == 4)) ||
            (err is GroupWebApiException && err.isAuthError)
        if (shouldRetry) {
            val refreshed = fetchCookiesForDomain(domain, forceRefresh = true).getOrElse {
                return firstResult
            }
            val refreshedBkn = GroupAnnouncementClient.computeBknFromCookies(refreshed, selfAccount?.bkn ?: 0L)
            return action(refreshed, refreshedBkn)
        }
        return firstResult
    }

    private suspend fun <T> withQunCookies(
        action: suspend (cookies: String, bkn: Long) -> Result<T>,
    ): Result<T> = withDomainCookies("qun.qq.com", action)

    suspend fun fetchGroupAnnouncements(
        roomId: Long,
        startIndex: Int = -1,
        pageSize: Int = 20,
    ): Result<GroupAnnouncementPage> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持查看群聊公告"))
        }
        val groupId = kotlin.math.abs(roomId)
        val res = withQunCookies { cookies, bkn ->
            groupAnnouncementClient.listAnnouncements(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                startIndex = startIndex,
                pageSize = pageSize,
            )
        }
        return res.map { page ->
            val members = groupMembersByRoom[roomId].orEmpty()
            val memberById = resolveGroupMembersLookup(roomId, members).byUserId
            val selfUin = selfAccount?.uin ?: 0L
            val selfRole = memberById[selfUin]?.role?.lowercase().orEmpty()
            val memberIsAdmin = selfRole == "owner" || selfRole == "admin"
            val enriched = page.items.map { item ->
                val resolvedName = item.senderName.ifBlank {
                    memberById[item.senderUin]?.displayName.orEmpty()
                }.ifBlank {
                    if (item.senderUin != 0L) item.senderUin.toString() else ""
                }
                if (resolvedName != item.senderName) item.copy(senderName = resolvedName) else item
            }
            page.copy(
                items = enriched,
                canEdit = page.canEdit || (page.role <= 0 && memberIsAdmin),
            )
        }
    }

    suspend fun saveGroupAnnouncement(
        roomId: Long,
        draft: GroupAnnouncementDraft,
        original: GroupAnnouncement? = null,
    ): Result<String?> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持在群聊中发布公告"))
        }
        val groupId = kotlin.math.abs(roomId)
        return withQunCookies { cookies, bkn ->
            groupAnnouncementClient.saveAnnouncement(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                draft = draft,
                original = original,
            )
        }
    }

    suspend fun setGroupAnnouncementPinned(
        roomId: Long,
        fid: String,
        pinned: Boolean,
    ): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持操作群聊公告"))
        }
        val groupId = kotlin.math.abs(roomId)
        return withQunCookies { cookies, bkn ->
            groupAnnouncementClient.setPinned(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                fid = fid,
                pinned = pinned,
            )
        }
    }

    suspend fun deleteGroupAnnouncement(
        roomId: Long,
        fid: String,
    ): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持删除群聊公告"))
        }
        val groupId = kotlin.math.abs(roomId)
        return withQunCookies { cookies, bkn ->
            groupAnnouncementClient.deleteAnnouncement(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                fid = fid,
            )
        }
    }

    suspend fun confirmGroupAnnouncementRead(
        roomId: Long,
        fid: String,
    ): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持确认群聊公告"))
        }
        val groupId = kotlin.math.abs(roomId)
        return withQunCookies { cookies, bkn ->
            groupAnnouncementClient.confirmRead(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                fid = fid,
            )
        }
    }

    fun ensureGroupEssenceIndexLoaded(
        roomId: Long,
        force: Boolean = false,
    ) {
        if (roomId >= 0L || !bridgeClient.isConnected) return
        val cached = groupEssenceIndexByRoom[roomId]
        val now = System.currentTimeMillis()
        if (!force && cached != null) {
            if (cached.isComplete && !cached.failed && now - cached.loadedAtMs < GROUP_ESSENCE_INDEX_TTL_MS) return
            if (cached.failed && now - cached.loadedAtMs < GROUP_ESSENCE_INDEX_FAIL_COOLDOWN_MS) return
        }
        if (!groupEssenceLoadingRooms.add(roomId)) return
        val startEpoch = groupEssenceMutationEpoch[roomId] ?: 0L
        ioScope.launch {
            val collected = mutableListOf<GroupEssenceMessage>()
            var completedAll = false
            var failedFirstPage = false
            var currentPage = 0
            try {
                for (pageIdx in 0 until GROUP_ESSENCE_INDEX_MAX_PAGES) {
                    val res = fetchGroupEssenceMessages(
                        roomId = roomId,
                        pageStart = currentPage,
                        pageLimit = 50,
                        syncIndex = false,
                    )
                    val page = res.getOrNull()
                    if (page == null) {
                        if (pageIdx == 0) {
                            failedFirstPage = true
                        } else {
                            completedAll = false
                        }
                        break
                    }
                    collected.addAll(page.items)
                    val nextPage = page.nextPageStart
                    if (!page.hasMore || nextPage == null) {
                        completedAll = true
                        break
                    }
                    currentPage = nextPage
                }
            } catch (_: Throwable) {
                if (collected.isEmpty()) failedFirstPage = true
            }
            onMain {
                groupEssenceLoadingRooms.remove(roomId)
                val finishedAt = System.currentTimeMillis()
                if (failedFirstPage) {
                    val prev = groupEssenceIndexByRoom[roomId] ?: GroupEssenceIndex()
                    groupEssenceIndexByRoom = groupEssenceIndexByRoom + (
                        roomId to prev.copy(
                            isComplete = false,
                            failed = true,
                            loadedAtMs = finishedAt,
                        )
                    )
                } else {
                    val currentEpoch = groupEssenceMutationEpoch[roomId] ?: 0L
                    if (currentEpoch == startEpoch) {
                        groupEssenceIndexByRoom = groupEssenceIndexByRoom + (
                            roomId to GroupManagementPolicy.buildEssenceIndex(
                                items = collected,
                                isComplete = completedAll,
                                loadedAtMs = finishedAt,
                            )
                        )
                    } else if (!force) {
                        ensureGroupEssenceIndexLoaded(roomId, force = true)
                    }
                }
            }
        }
    }

    suspend fun fetchGroupEssenceMessages(
        roomId: Long,
        pageStart: Int = 0,
        pageLimit: Int = 20,
        syncIndex: Boolean = true,
    ): Result<GroupEssencePage> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持查看群精华消息"))
        }
        val groupId = kotlin.math.abs(roomId)
        val webRes = withQunCookies { cookies, bkn ->
            groupEssenceClient.listEssenceMessages(
                groupId = groupId,
                cookies = cookies,
                bkn = bkn,
                pageStart = pageStart,
                pageLimit = pageLimit,
            )
        }
        val baseResult = if (webRes.isSuccess) {
            webRes
        } else {
            val bridgeRes = bridgeClient.fetchGroupEssenceMessages(groupId, pageStart, pageLimit)
            if (bridgeRes.isSuccess) {
                val (arr, isEnd) = bridgeRes.getOrThrow()
                Result.success(
                    GroupEssenceClient.parseBridgeEssenceResponse(
                        messages = arr,
                        isEnd = isEnd,
                        pageIndex = pageStart,
                        pageSize = pageLimit,
                    ),
                )
            } else {
                webRes
            }
        }
        val mapped = baseResult.map { page ->
            val members = groupMembersByRoom[roomId].orEmpty()
            val memberById = resolveGroupMembersLookup(roomId, members).byUserId
            val selfUin = selfAccount?.uin ?: 0L
            val selfRole = memberById[selfUin]?.role?.lowercase().orEmpty()
            val isAdmin = selfRole == "owner" || selfRole == "admin"
            val enriched = page.items.map { item ->
                val resolvedSender = item.senderNick.ifBlank {
                    memberById[item.senderUin]?.displayName.orEmpty()
                }.ifBlank {
                    if (item.senderUin > 0L) item.senderUin.toString() else ""
                }
                val resolvedOp = item.addDigestNick.ifBlank {
                    memberById[item.addDigestUin]?.displayName.orEmpty()
                }.ifBlank {
                    if (item.addDigestUin > 0L) item.addDigestUin.toString() else ""
                }
                item.copy(
                    senderNick = resolvedSender,
                    addDigestNick = resolvedOp,
                    canRemove = item.canRemove || isAdmin,
                )
            }
            page.copy(
                items = enriched,
                canManage = page.canManage || isAdmin,
            )
        }
        if (syncIndex && pageStart == 0) {
            mapped.onSuccess { page ->
                if (!page.hasMore) {
                    onMain {
                        groupEssenceIndexByRoom = groupEssenceIndexByRoom + (
                            roomId to GroupManagementPolicy.buildEssenceIndex(
                                items = page.items,
                                isComplete = true,
                                loadedAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                }
            }
        }
        return mapped
    }

    suspend fun setGroupEssence(
        roomId: Long,
        messageId: String,
        isSet: Boolean,
        msgSeq: Long? = null,
        msgRandom: Long? = null,
    ): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持操作群精华消息"))
        }
        val groupId = kotlin.math.abs(roomId)
        val bridgeRes = bridgeClient.setGroupEssence(
            groupId = groupId,
            messageId = messageId,
            isSet = isSet,
            msgSeq = msgSeq,
            msgRandom = msgRandom,
        )
        val finalRes = if (bridgeRes.isFailure && !isSet && msgSeq != null && msgSeq > 0L) {
            withQunCookies { cookies, bkn ->
                groupEssenceClient.cancelDigest(
                    groupId = groupId,
                    cookies = cookies,
                    bkn = bkn,
                    msgSeq = msgSeq,
                    msgRandom = msgRandom ?: 0L,
                )
            }
        } else {
            bridgeRes
        }
        finalRes.onSuccess {
            groupEssenceMutationEpoch[roomId] = (groupEssenceMutationEpoch[roomId] ?: 0L) + 1L
            onMain {
                val roomMsgs = messagesByRoom[roomId]
                val matchedIdx = if (roomMsgs != null) findMessageIndexExact(roomId, roomMsgs, messageId) else -1
                val matchedMsg = if (matchedIdx >= 0) roomMsgs?.get(matchedIdx) else null
                groupEssenceIndexByRoom = groupEssenceIndexByRoom + (
                    roomId to GroupManagementPolicy.applyEssenceMutation(
                        existing = groupEssenceIndexByRoom[roomId],
                        roomId = roomId,
                        messageId = messageId,
                        isSet = isSet,
                        msgSeq = msgSeq,
                        senderId = matchedMsg?.senderId,
                        senderTimeSec = matchedMsg?.time?.takeIf { it > 0L }?.div(1000L),
                    )
                )
            }
            emitToast(if (isSet) "已设为精华消息" else "已移出精华消息")
        }.onFailure { err ->
            emitToast(err.message ?: if (isSet) "设置精华消息失败" else "移出精华消息失败")
        }
        return finalRes
    }

    suspend fun fetchGroupAlbums(
        roomId: Long,
        start: Int = 0,
        num: Int = 40,
    ): Result<GroupAlbumPage> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持查看群相册"))
        }
        val groupId = kotlin.math.abs(roomId)
        val selfUin = selfAccount?.uin ?: 0L
        return withDomainCookies("qzone.qq.com") { cookies, _ ->
            groupAlbumClient.listAlbums(
                groupId = groupId,
                cookies = cookies,
                uin = selfUin,
                start = start,
                num = num,
            )
        }
    }

    suspend fun fetchGroupAlbumPhotos(
        roomId: Long,
        albumId: String,
        start: Int = 0,
        num: Int = 60,
        attachInfo: String = "",
    ): Result<GroupAlbumPhotoPage> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持查看群相册"))
        }
        val groupId = kotlin.math.abs(roomId)
        val selfUin = selfAccount?.uin ?: 0L
        return withDomainCookies("qzone.qq.com") { cookies, _ ->
            groupAlbumClient.listPhotos(
                groupId = groupId,
                albumId = albumId,
                cookies = cookies,
                uin = selfUin,
                start = start,
                num = num,
                attachInfo = attachInfo,
            )
        }
    }

    suspend fun createGroupAlbum(
        roomId: Long,
        name: String,
        description: String = "",
    ): Result<String?> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持在群聊中创建相册"))
        }
        val groupId = kotlin.math.abs(roomId)
        val selfUin = selfAccount?.uin ?: 0L
        return withDomainCookies("qzone.qq.com") { cookies, _ ->
            groupAlbumClient.createAlbum(
                groupId = groupId,
                cookies = cookies,
                uin = selfUin,
                name = name,
                description = description,
            )
        }
    }

    suspend fun deleteGroupAlbumPhoto(
        roomId: Long,
        albumId: String,
        photo: GroupAlbumPhoto,
    ): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持删除群相册照片"))
        }
        val groupId = kotlin.math.abs(roomId)
        val selfUin = selfAccount?.uin ?: 0L
        return withDomainCookies("qzone.qq.com") { cookies, _ ->
            groupAlbumClient.deletePhoto(
                groupId = groupId,
                albumId = albumId,
                photo = photo,
                cookies = cookies,
                uin = selfUin,
            )
        }
    }

    suspend fun fetchGroupHonor(
        roomId: Long,
        category: GroupHonorCategory,
    ): Result<GroupHonorBoard> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持查看群荣誉"))
        }
        val groupId = kotlin.math.abs(roomId)
        val webRes = withQunCookies { cookies, _ ->
            groupHonorClient.fetchHonorCategory(
                groupId = groupId,
                cookies = cookies,
                category = category,
            )
        }
        val baseResult = if (webRes.isSuccess) {
            webRes
        } else {
            val bridgeRes = bridgeClient.fetchGroupHonorInfo(groupId, "all")
            if (bridgeRes.isSuccess) {
                Result.success(GroupHonorClient.parseOnebotHonorJson(bridgeRes.getOrThrow(), category))
            } else {
                webRes
            }
        }
        return baseResult.map { board ->
            val members = groupMembersByRoom[roomId].orEmpty()
            val memberById = resolveGroupMembersLookup(roomId, members).byUserId
            fun enrich(m: im.yunluo7.hikaria.model.GroupHonorMember): im.yunluo7.hikaria.model.GroupHonorMember {
                val cachedName = memberById[m.userId]?.displayName.orEmpty()
                val resolvedName = if (m.nickname.isBlank() || m.nickname == m.userId.toString()) {
                    cachedName.ifBlank { m.nickname }
                } else {
                    m.nickname
                }
                val resolvedAvatar = m.avatarUrl.ifBlank { buildQqAvatarUrl(m.userId) }
                return m.copy(nickname = resolvedName, avatarUrl = resolvedAvatar)
            }
            board.copy(
                currentTalkative = board.currentTalkative?.let { enrich(it) },
                members = board.members.map { enrich(it) },
            )
        }
    }

    suspend fun openGfsClient(groupId: Long): Result<GfsClient> {
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法访问群文件"))
        }
        val token = bridgeClient.requestGfsToken(groupId).getOrElse {
            return Result.failure(it)
        }
        val gfsClient = GfsClient()
        val conn = gfsClient.connect(currentBridgeBaseUrl, token)
        return if (conn.isSuccess) {
            Result.success(gfsClient)
        } else {
            gfsClient.disconnect()
            Result.failure(conn.exceptionOrNull() ?: IllegalStateException("连接群文件服务失败"))
        }
    }

    suspend fun uploadGroupFile(
        groupId: Long,
        pid: String,
        fileName: String,
        file: File,
        precomputedSha256: String? = null,
        onCommitStart: (() -> Unit)? = null,
        onProgress: (Float) -> Unit,
    ): Result<Unit> {
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法上传群文件"))
        }
        return bridgeClient.uploadGroupFile(
            groupId = groupId,
            pid = pid,
            fileName = fileName,
            file = file,
            precomputedSha256 = precomputedSha256,
            onCommitStart = onCommitStart,
            onProgress = onProgress,
        )
    }

    fun enqueueGroupFileUploads(
        groupId: Long,
        pid: String,
        uris: List<Uri>,
    ) {
        if (uris.isEmpty()) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法上传群文件")
            return
        }
        val ctx = appContext ?: run {
            emitToast("当前环境不支持读取本地文件")
            return
        }
        val targetPid = pid.ifBlank { "/" }
        val now = System.currentTimeMillis()
        val newTasks = ArrayList<Pair<GroupFileUploadTask, Uri>>(uris.size)
        for (uri in uris) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val taskId = UUID.randomUUID().toString()
            val fallbackName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "待上传文件"
            val task = GroupFileUploadTask(
                taskId = taskId,
                groupId = groupId,
                roomId = -groupId,
                pid = targetPid,
                fileName = fallbackName,
                fileSize = 0L,
                progress = 0f,
                status = GroupFileUploadStatus.QUEUED,
                createdAtMs = now,
                canRetry = true,
                attemptId = 1,
            )
            groupFileUploadUris[taskId] = uri
            newTasks.add(task to uri)
        }
        onMain {
            groupFileUploadTasks = groupFileUploadTasks + newTasks.map { it.first }
        }
        emitToast(
            if (newTasks.size == 1) "已加入群文件后台上传"
            else "已加入 ${newTasks.size} 个群文件后台上传",
        )
        for ((task, uri) in newTasks) {
            launchGroupFileUpload(task.taskId, groupId, targetPid, uri, task.attemptId)
        }
    }

    fun cancelGroupFileUpload(taskId: String) {
        groupFileUploadJobs.remove(taskId)?.cancel()
        groupFileUploadProgressClock.remove(taskId)
        val now = System.currentTimeMillis()
        val canRetry = groupFileUploadUris.containsKey(taskId)
        onMain {
            groupFileUploadTasks = groupFileUploadTasks.map { task ->
                if (task.taskId == taskId && task.isActive) {
                    task.copy(
                        status = GroupFileUploadStatus.CANCELLED,
                        finishedAtMs = now,
                        canRetry = canRetry,
                    )
                } else {
                    task
                }
            }
        }
    }

    fun retryGroupFileUpload(taskId: String) {
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法上传群文件")
            return
        }
        val uri = groupFileUploadUris[taskId] ?: run {
            emitToast("原文件引用已失效，请重新选择上传")
            return
        }
        onMain {
            val existing = groupFileUploadTasks.firstOrNull { it.taskId == taskId } ?: return@onMain
            if (existing.isActive) return@onMain
            val nextAttempt = existing.attemptId + 1
            groupFileUploadTasks = groupFileUploadTasks.map { task ->
                if (task.taskId == taskId) {
                    task.copy(
                        status = GroupFileUploadStatus.QUEUED,
                        progress = 0f,
                        errorMessage = null,
                        finishedAtMs = null,
                        canRetry = true,
                        attemptId = nextAttempt,
                    )
                } else {
                    task
                }
            }
            groupFileUploadProgressClock.remove(taskId)
            launchGroupFileUpload(taskId, existing.groupId, existing.pid, uri, nextAttempt)
        }
    }

    fun removeGroupFileUploadTask(taskId: String) {
        groupFileUploadJobs.remove(taskId)?.cancel()
        groupFileUploadUris.remove(taskId)
        groupFileUploadProgressClock.remove(taskId)
        onMain {
            groupFileUploadTasks = groupFileUploadTasks.filterNot { it.taskId == taskId }
        }
    }

    fun clearFinishedGroupFileUploads(groupId: Long? = null) {
        onMain {
            val removedIds = groupFileUploadTasks
                .filter { it.isFinished && (groupId == null || it.groupId == groupId) }
                .map { it.taskId }
                .toSet()
            if (removedIds.isEmpty()) return@onMain
            removedIds.forEach { id ->
                groupFileUploadUris.remove(id)
                groupFileUploadProgressClock.remove(id)
            }
            groupFileUploadTasks = groupFileUploadTasks.filterNot { it.taskId in removedIds }
        }
    }

    private fun updateGroupFileUploadTask(
        taskId: String,
        attemptId: Int,
        allowFinishedOverride: Boolean = false,
        transform: (GroupFileUploadTask) -> GroupFileUploadTask,
    ) {
        onMain {
            val current = groupFileUploadTasks
            val idx = current.indexOfFirst { it.taskId == taskId }
            if (idx < 0) return@onMain
            val existing = current[idx]
            if (existing.attemptId != attemptId) return@onMain
            if (!allowFinishedOverride && existing.isFinished) return@onMain
            val updated = transform(existing)
            if (updated == existing) return@onMain
            val copy = current.toMutableList()
            copy[idx] = updated
            groupFileUploadTasks = copy
        }
    }

    private fun resolveGroupFileNameAndSize(
        resolver: android.content.ContentResolver,
        uri: Uri,
    ): Pair<String, Long> {
        var name = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "upload_${System.currentTimeMillis()}"
        var size = 0L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    private fun launchGroupFileUpload(
        taskId: String,
        groupId: Long,
        pid: String,
        uri: Uri,
        attemptId: Int,
    ) {
        val ctx = appContext ?: return
        groupFileUploadJobs.remove(taskId)?.cancel()
        val job = ioScope.launch {
            var effectiveName = "待上传文件"
            val stagingDir = File(ctx.cacheDir, "gfs_upload").apply { mkdirs() }
            if (groupFileUploadTempCleaned.compareAndSet(false, true)) {
                runCatching {
                    stagingDir.listFiles()?.forEach { orphan ->
                        if (orphan.isFile &&
                            orphan.name.startsWith("gfs_") &&
                            groupFileUploadJobs.keys.none { id -> orphan.name.startsWith("gfs_${id}_") }
                        ) {
                            orphan.delete()
                        }
                    }
                }
            }
            val tempFile = File(stagingDir, "gfs_${taskId}_${attemptId}.bin")
            try {
                val (resolvedName, declaredSize) = resolveGroupFileNameAndSize(ctx.contentResolver, uri)
                effectiveName = resolvedName
                updateGroupFileUploadTask(taskId, attemptId) { task ->
                    task.copy(fileName = resolvedName, fileSize = declaredSize)
                }

                groupFileUploadSemaphore.withPermit {
                    val coroutineCtx = currentCoroutineContext()
                    coroutineCtx.ensureActive()
                    if (!bridgeClient.isConnected) {
                        throw IllegalStateException("Bifröst 未连接，无法上传群文件")
                    }
                    groupFileUploadProgressClock.remove(taskId)
                    updateGroupFileUploadTask(taskId, attemptId) { task ->
                        task.copy(
                            status = GroupFileUploadStatus.PREPARING,
                            progress = 0f,
                            errorMessage = null,
                        )
                    }

                    val (actualSize, sha256) = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                        copyStreamToFileWithSha256(stream, tempFile) { copiedBytes ->
                            coroutineCtx.ensureActive()
                            if (declaredSize > 0L) {
                                val ratio = (copiedBytes.toDouble() / declaredSize.toDouble()).toFloat().coerceIn(0f, 1f)
                                val now = System.currentTimeMillis()
                                val prev = groupFileUploadProgressClock[taskId]
                                if (shouldEmitGroupFileUploadProgress(prev?.second ?: -1f, prev?.first ?: 0L, ratio, now)) {
                                    groupFileUploadProgressClock[taskId] = now to ratio
                                    updateGroupFileUploadTask(taskId, attemptId) { task ->
                                        if (task.status == GroupFileUploadStatus.PREPARING) {
                                            task.copy(progress = ratio)
                                        } else {
                                            task
                                        }
                                    }
                                }
                            }
                        }
                    } ?: throw IllegalStateException("无法读取文件内容，权限可能已失效，请重新选择上传")

                    coroutineCtx.ensureActive()
                    groupFileUploadProgressClock.remove(taskId)
                    updateGroupFileUploadTask(taskId, attemptId) { task ->
                        task.copy(
                            fileName = effectiveName,
                            fileSize = actualSize,
                            status = GroupFileUploadStatus.UPLOADING,
                            progress = 0f,
                        )
                    }

                    val res = bridgeClient.uploadGroupFile(
                        groupId = groupId,
                        pid = pid,
                        fileName = effectiveName,
                        file = tempFile,
                        precomputedSha256 = sha256,
                        onCommitStart = {
                            updateGroupFileUploadTask(taskId, attemptId) { task ->
                                task.copy(
                                    status = GroupFileUploadStatus.COMMITTING,
                                    progress = 1f,
                                )
                            }
                        },
                        onProgress = { ratio ->
                            val clamped = ratio.coerceIn(0f, 1f)
                            val now = System.currentTimeMillis()
                            val prev = groupFileUploadProgressClock[taskId]
                            if (shouldEmitGroupFileUploadProgress(prev?.second ?: -1f, prev?.first ?: 0L, clamped, now)) {
                                groupFileUploadProgressClock[taskId] = now to clamped
                                updateGroupFileUploadTask(taskId, attemptId) { task ->
                                    if (task.status == GroupFileUploadStatus.UPLOADING) {
                                        task.copy(progress = clamped)
                                    } else {
                                        task
                                    }
                                }
                            }
                        },
                    )
                    res.getOrThrow()

                    val doneAt = System.currentTimeMillis()
                    groupFileUploadUris.remove(taskId)
                    groupFileUploadProgressClock.remove(taskId)
                    updateGroupFileUploadTask(taskId, attemptId, allowFinishedOverride = false) { task ->
                        task.copy(
                            status = GroupFileUploadStatus.SUCCEEDED,
                            progress = 1f,
                            errorMessage = null,
                            finishedAtMs = doneAt,
                            canRetry = false,
                        )
                    }
                    _groupFileUploadCompleted.tryEmit(groupId to pid)
                    emitToast("已上传群文件：$effectiveName")
                }
            } catch (ce: CancellationException) {
                groupFileUploadProgressClock.remove(taskId)
                updateGroupFileUploadTask(taskId, attemptId) { task ->
                    task.copy(
                        status = GroupFileUploadStatus.CANCELLED,
                        finishedAtMs = System.currentTimeMillis(),
                        canRetry = groupFileUploadUris.containsKey(taskId),
                    )
                }
                throw ce
            } catch (t: Throwable) {
                groupFileUploadProgressClock.remove(taskId)
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "上传群文件失败"
                updateGroupFileUploadTask(taskId, attemptId) { task ->
                    task.copy(
                        status = GroupFileUploadStatus.FAILED,
                        errorMessage = msg,
                        finishedAtMs = System.currentTimeMillis(),
                        canRetry = groupFileUploadUris.containsKey(taskId),
                    )
                }
                emitToast("上传群文件失败：$effectiveName")
            } finally {
                runCatching { tempFile.delete() }
                groupFileUploadJobs.remove(taskId, currentCoroutineContext()[Job])
            }
        }
        groupFileUploadJobs[taskId] = job
    }

    fun downloadGfsFile(
        roomId: Long,
        entry: GfsEntry,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
        onComplete: (Result<File>) -> Unit,
    ) {
        val mediaMgr = mediaCache
        if (mediaMgr == null) {
            onComplete(Result.failure(IllegalStateException("缓存管理器不可用")))
            return
        }
        val cacheKey = "gfs_${roomId}_${entry.fid}"
        ioScope.launch {
            val res = mediaMgr.downloadAndCache(
                cacheKey = cacheKey,
                roomId = roomId,
                messageId = "gfs_${entry.fid}",
                category = MediaCacheCategory.FILES,
                url = downloadUrl,
                suggestedName = entry.name,
                mimeType = "application/octet-stream",
                onProgress = { ratio -> onMain { onProgress(ratio) } },
            )
            onMain {
                if (res.isSuccess) {
                    cacheRevision += 1
                }
                onComplete(res)
            }
        }
    }

    fun removeRoom(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            setAiAssistantEnabled(false)
            return
        }
        rooms = rooms.filterNot { it.roomId == roomId }
        if (selectedRoomId == roomId) {
            closeRoom()
        }
        persistRooms(rooms)
        if (bridgeClient.isConnected) {
            bridgeClient.removeChat(roomId)
        }
    }

    fun setRoomRemark(roomId: Long, remark: String) {
        val clean = remark.trim()
        if (clean.isEmpty()) {
            emitToast("备注名称不能为空")
            return
        }
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            updateAiAssistantProfile { it.copy(name = clean) }
            emitToast("已更新助手名称为「$clean」")
            return
        }
        updateSingleRoom(roomId) { it.copy(roomName = clean) }
        var contactsChanged = false
        val nextContacts = contacts.map { contact ->
            if (contact.id == roomId) {
                contactsChanged = true
                contact.copy(name = clean, remark = clean)
            } else {
                contact
            }
        }
        if (contactsChanged) {
            contacts = nextContacts
            persistContacts(nextContacts)
        }
        if (bridgeClient.isConnected) {
            if (roomId < 0L) {
                bridgeClient.setGroupRemark(-roomId, clean)
            } else {
                bridgeClient.setFriendRemark(roomId, clean)
            }
        }
        emitToast("已更新备注为「$clean」")
    }

    private fun updateCachedGroupMember(
        roomId: Long,
        userId: Long,
        transform: (GroupMember) -> GroupMember,
    ) {
        val current = groupMembersByRoom[roomId] ?: return
        val idx = resolveGroupMembersLookup(roomId, current).indexByUserId[userId] ?: return
        val existing = current[idx]
        val next = transform(existing)
        if (next == existing) return
        val updated = ArrayList<GroupMember>(current.size).apply {
            addAll(current)
            set(idx, next)
        }
        groupMembersByRoom = groupMembersByRoom + (roomId to updated)
    }

    suspend fun setGroupMemberCard(roomId: Long, userId: Long, card: String): Result<Unit> {
        if (roomId >= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群或成员参数"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法修改群名片"))
        }
        val clean = card.trim()
        val res = bridgeClient.setGroupCard(-roomId, userId, clean)
        res.onSuccess {
            onMain {
                updateCachedGroupMember(roomId, userId) { it.copy(card = clean) }
                emitToast(if (clean.isEmpty()) "已清空群名片" else "已更新群名片")
                loadGroupMembersIfNeeded(roomId, force = true, silent = true)
            }
        }
        return res
    }

    suspend fun muteGroupMember(roomId: Long, userId: Long, durationSec: Int): Result<Unit> {
        if (roomId >= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群或成员参数"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法执行禁言操作"))
        }
        val safeSec = durationSec.coerceIn(0, GroupManagementPolicy.MAX_MUTE_DURATION_SEC)
        val res = bridgeClient.setGroupBanAsync(-roomId, userId, safeSec)
        res.onSuccess {
            val nextShutupMs = if (safeSec <= 0) 0L else System.currentTimeMillis() + safeSec * 1000L
            onMain {
                updateCachedGroupMember(roomId, userId) { it.copy(shutupTime = nextShutupMs) }
                emitToast(
                    if (safeSec <= 0) "已解除禁言"
                    else "已禁言 ${GroupManagementPolicy.formatMuteDuration(safeSec)}",
                )
                loadGroupMembersIfNeeded(roomId, force = true, silent = true)
            }
        }
        return res
    }

    suspend fun setGroupWholeMute(roomId: Long, enable: Boolean): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持群聊全员禁言"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法操作全员禁言"))
        }
        val res = bridgeClient.setGroupBanAsync(-roomId, 0L, if (enable) 1 else 0)
        res.onSuccess {
            onMain {
                emitToast(if (enable) "已开启全员禁言" else "已关闭全员禁言")
            }
        }
        return res
    }

    suspend fun kickGroupMemberWithOption(
        roomId: Long,
        userId: Long,
        rejectAddRequest: Boolean = false,
    ): Result<Unit> {
        if (roomId >= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群或成员参数"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法移出成员"))
        }
        val res = bridgeClient.setGroupKickAsync(-roomId, userId, rejectAddRequest)
        res.onSuccess {
            onMain {
                val currentMembers = groupMembersByRoom[roomId]
                if (currentMembers != null) {
                    val filtered = currentMembers.filterNot { it.userId == userId }
                    groupMembersByRoom = groupMembersByRoom + (roomId to filtered)
                    applyGroupMemberCounts(mapOf(roomId to filtered.size))
                }
                emitToast(if (rejectAddRequest) "已移出群聊并拒绝再次申请" else "已移出群聊")
            }
        }
        return res
    }

    suspend fun setGroupMemberAdmin(roomId: Long, userId: Long, enable: Boolean): Result<Unit> {
        if (roomId >= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群或成员参数"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法设置管理员"))
        }
        val res = bridgeClient.setGroupAdmin(-roomId, userId, enable)
        res.onSuccess {
            onMain {
                updateCachedGroupMember(roomId, userId) {
                    it.copy(role = if (enable) "admin" else "member")
                }
                emitToast(if (enable) "已设为管理员" else "已取消管理员")
                loadGroupMembersIfNeeded(roomId, force = true, silent = true)
            }
        }
        return res
    }

    suspend fun setGroupMemberSpecialTitle(roomId: Long, userId: Long, title: String): Result<Unit> {
        if (roomId >= 0L || userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的群或成员参数"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法设置专属头衔"))
        }
        val clean = title.trim()
        val res = bridgeClient.setGroupSpecialTitle(-roomId, userId, clean)
        res.onSuccess {
            onMain {
                updateCachedGroupMember(roomId, userId) {
                    it.copy(title = clean.ifBlank { null })
                }
                emitToast(if (clean.isEmpty()) "已清除专属头衔" else "已授予头衔「$clean」")
                loadGroupMembersIfNeeded(roomId, force = true, silent = true)
            }
        }
        return res
    }

    suspend fun setGroupName(roomId: Long, newName: String): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持修改群聊名称"))
        }
        val clean = newName.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("群名称不能为空"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法修改群名称"))
        }
        val res = bridgeClient.setGroupName(-roomId, clean)
        res.onSuccess {
            onMain {
                updateSingleRoom(roomId) { it.copy(roomName = clean) }
                var contactsChanged = false
                val nextContacts = contacts.map { contact ->
                    if (contact.id == roomId) {
                        contactsChanged = true
                        contact.copy(name = clean)
                    } else {
                        contact
                    }
                }
                if (contactsChanged) {
                    contacts = nextContacts
                    persistContacts(nextContacts)
                }
                emitToast("已修改群名称为「$clean」")
            }
        }
        return res
    }

    suspend fun leaveOrDismissGroup(roomId: Long, isDismiss: Boolean = false): Result<Unit> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持群聊操作"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法退出或解散群聊"))
        }
        val res = bridgeClient.setGroupLeaveAsync(-roomId, isDismiss)
        res.onSuccess {
            onMain {
                val nextRooms = rooms.filterNot { it.roomId == roomId }
                rooms = nextRooms
                if (selectedRoomId == roomId) {
                    closeRoom()
                }
                persistRooms(nextRooms)
                emitToast(if (isDismiss) "已解散群聊" else "已退出群聊")
            }
        }
        return res
    }

    suspend fun lookupUserProfileByQq(rawQq: String): Result<UserProfile> {
        val uin = SocialActionPolicy.parseValidQqNumber(rawQq)
            ?: return Result.failure(IllegalArgumentException("请输入有效的 QQ 号（5-13 位数字）"))
        val target = UserProfileTarget(userId = uin)
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法查询用户资料"))
        }
        val profile = loadUserProfileDetail(target)
        return Result.success(profile)
    }

    suspend fun addFriend(
        userId: Long,
        groupId: Long = 0L,
        comment: String = "",
    ): Result<Unit> {
        val selfUin = selfAccount?.uin ?: 0L
        val existingFriendIds = contacts.asSequence().filter { !it.isGroup && it.id > 0L }.map { it.id }.toSet()
        val validated = when (
            val check = SocialActionPolicy.validateAddFriendRequest(
                targetUin = userId,
                selfUin = selfUin,
                existingFriendIds = existingFriendIds,
                groupId = groupId,
                comment = comment,
            )
        ) {
            is AddFriendValidation.Invalid -> return Result.failure(IllegalArgumentException(check.reason))
            is AddFriendValidation.Valid -> check
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法发送好友申请"))
        }
        val res = bridgeClient.addFriend(
            userId = validated.userId,
            groupId = validated.groupId,
            comment = validated.comment,
        )
        res.onSuccess {
            onMain {
                emitToast("已发送好友申请")
                refreshContactsFromBridge()
            }
        }
        return res
    }

    suspend fun deleteFriend(
        userId: Long,
        block: Boolean = false,
    ): Result<Unit> {
        if (userId <= 0L) {
            return Result.failure(IllegalArgumentException("无效的好友 QQ 号"))
        }
        val selfUin = selfAccount?.uin ?: 0L
        if (selfUin > 0L && userId == selfUin) {
            return Result.failure(IllegalArgumentException("不能删除自己的账号"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法删除好友"))
        }
        val res = bridgeClient.deleteFriend(userId = userId, block = block)
        res.onSuccess {
            onMain {
                val nextContacts = contacts.filterNot { !it.isGroup && it.id == userId }
                if (nextContacts.size != contacts.size) {
                    contacts = nextContacts
                    persistContacts(nextContacts)
                }
                val nextRooms = rooms.filterNot { !it.isGroup && it.roomId == userId }
                if (nextRooms.size != rooms.size) {
                    rooms = nextRooms
                    persistRooms(nextRooms)
                }
                if (selectedRoomId == userId) {
                    closeRoom()
                }
                emitToast(if (block) "已删除好友并拉黑" else "已删除好友")
                refreshContactsFromBridge()
            }
        }
        return res
    }

    suspend fun inviteFriendsToGroup(
        roomId: Long,
        userIds: List<Long>,
    ): Result<GroupInviteBatchResult> {
        if (roomId >= 0L) {
            return Result.failure(IllegalArgumentException("仅支持邀请好友加入群聊"))
        }
        val distinctIds = userIds.filter { it > 0L }.distinct()
        if (distinctIds.isEmpty()) {
            return Result.failure(IllegalArgumentException("请至少选择一位好友"))
        }
        if (!bridgeClient.isConnected) {
            return Result.failure(IllegalStateException("Bifröst 未连接，无法邀请好友进群"))
        }
        val rawGroupId = kotlin.math.abs(roomId)
        val existingMemberIds = groupMembersByRoom[roomId].orEmpty().map { it.userId }.toSet()
        val nameByUserId = contacts
            .asSequence()
            .filter { !it.isGroup && it.id > 0L }
            .associate { it.id to it.name }

        val succeeded = mutableListOf<Long>()
        val skipped = mutableListOf<Long>()
        val failed = LinkedHashMap<Long, String>()

        for (uid in distinctIds) {
            if (uid in existingMemberIds) {
                skipped += uid
                continue
            }
            val singleRes = bridgeClient.inviteFriendToGroup(groupId = rawGroupId, userId = uid)
            singleRes.onSuccess {
                succeeded += uid
            }.onFailure { err ->
                failed[uid] = err.message ?: "邀请失败"
            }
            if (distinctIds.size > 1) {
                delay(180L)
            }
        }

        val batchResult = GroupInviteBatchResult(
            succeededIds = succeeded,
            failedByUserId = failed,
            skippedAlreadyInGroupIds = skipped,
        )
        val summary = SocialActionPolicy.formatBatchInviteSummary(batchResult, nameByUserId)
        onMain {
            emitToast(summary)
            if (succeeded.isNotEmpty()) {
                loadGroupMembersIfNeeded(roomId, force = true, silent = true)
            }
        }
        return Result.success(batchResult)
    }

    fun banGroupMember(roomId: Long, userId: Long, durationSec: Int) {
        if (roomId >= 0L || userId <= 0L) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法执行群管理操作")
            return
        }
        ioScope.launch {
            muteGroupMember(roomId, userId, durationSec).onFailure { err ->
                onMain { emitToast(err.message ?: "禁言操作失败") }
            }
        }
    }

    fun kickGroupMember(roomId: Long, userId: Long) {
        if (roomId >= 0L || userId <= 0L) return
        if (!bridgeClient.isConnected) {
            emitToast("Bifröst 未连接，无法移出成员")
            return
        }
        ioScope.launch {
            kickGroupMemberWithOption(roomId, userId, rejectAddRequest = false).onFailure { err ->
                onMain { emitToast(err.message ?: "移出成员失败") }
            }
        }
    }

    fun leaveGroup(roomId: Long) {
        if (roomId >= 0L) return
        if (!bridgeClient.isConnected) {
            val nextRooms = rooms.filterNot { it.roomId == roomId }
            rooms = nextRooms
            if (selectedRoomId == roomId) closeRoom()
            persistRooms(nextRooms)
            emitToast("已退出群聊")
            return
        }
        ioScope.launch {
            leaveOrDismissGroup(roomId, isDismiss = false).onFailure { err ->
                onMain { emitToast(err.message ?: "退出群聊失败") }
            }
        }
    }

    fun ignoreRoom(roomId: Long) {
        if (AiAssistantIds.isAiAssistantRoom(roomId)) {
            setAiAssistantEnabled(false)
            return
        }
        val targetName = roomById(roomId)?.roomName ?: roomId.toString()
        val nextRooms = rooms.filterNot { it.roomId == roomId }
        rooms = nextRooms
        if (selectedRoomId == roomId) {
            closeRoom()
        }
        persistRooms(nextRooms)
        if (ignoredChats.none { it.id == roomId }) {
            ignoredChats = listOf(IgnoredChat(id = roomId, name = targetName)) + ignoredChats
        }
        if (bridgeClient.isConnected) {
            bridgeClient.ignoreChat(roomId, targetName)
        }
        emitToast("已忽略会话「$targetName」")
    }

    fun refreshIgnoredChats(showErrorToast: Boolean = false) {
        if (!bridgeClient.isConnected || isLoadingIgnoredChats) return
        isLoadingIgnoredChats = true
        ioScope.launch {
            val res = bridgeClient.fetchIgnoredChats()
            onMain {
                isLoadingIgnoredChats = false
                res.onSuccess { list ->
                    ignoredChats = list
                }.onFailure { err ->
                    if (showErrorToast) emitToast(err.message ?: "获取忽略名单失败")
                }
            }
        }
    }

    fun unignoreChat(roomId: Long) {
        ignoredChats = ignoredChats.filterNot { it.id == roomId }
        if (bridgeClient.isConnected) {
            bridgeClient.removeIgnoredChat(roomId)
        }
        emitToast("已取消忽略该会话")
    }

    private fun persistRooms(snapshot: List<Room>) {
        latestRoomsSnapshot = snapshot
        val store = cacheStore ?: return
        roomsPersistJob?.cancel()
        roomsPersistJob = ioScope.launch(kvWriteDispatcher) {
            delay(250L)
            store.saveRooms(latestRoomsSnapshot)
        }
    }

    private fun persistChatGroups(snapshot: List<ChatGroup>) {
        val store = cacheStore ?: return
        ioScope.launch(kvWriteDispatcher) { store.saveChatGroups(snapshot) }
    }

    private fun persistContacts(snapshot: List<ContactItem>) {
        latestContactsSnapshot = snapshot
        val store = cacheStore ?: return
        contactsPersistJob?.cancel()
        contactsPersistJob = ioScope.launch(kvWriteDispatcher) {
            delay(300L)
            store.saveContacts(latestContactsSnapshot)
        }
    }

    private fun persistRoomMessages(roomId: Long, snapshot: List<Message>) {
        if (snapshot.isEmpty()) return
        val store = cacheStore ?: return
        val now = System.currentTimeMillis()
        synchronized(pendingMessagePersistLock) {
            val roomBuf = pendingMessagePersistByRoom.getOrPut(roomId) { LinkedHashMap() }
            for (msg in snapshot) {
                val key = msg.id.ifBlank { "${msg.time}:${msg.senderId}:${msg.content.hashCode()}" }
                roomBuf[key] = msg
            }
            if (messagePersistFirstPendingAtMs == 0L) {
                messagePersistFirstPendingAtMs = now
            }
            val elapsed = now - messagePersistFirstPendingAtMs
            val waitMs = if (elapsed >= MESSAGE_PERSIST_MAX_WAIT_MS) {
                0L
            } else {
                minOf(MESSAGE_PERSIST_DEBOUNCE_MS, MESSAGE_PERSIST_MAX_WAIT_MS - elapsed)
            }
            messagePersistFlushJob?.cancel()
            messagePersistFlushJob = ioScope.launch(kvWriteDispatcher) {
                if (waitMs > 0L) delay(waitMs)
                val batchByRoom = synchronized(pendingMessagePersistLock) {
                    messagePersistFlushJob = null
                    messagePersistFirstPendingAtMs = 0L
                    if (pendingMessagePersistByRoom.isEmpty()) {
                        emptyMap()
                    } else {
                        val drained = LinkedHashMap<Long, List<Message>>(pendingMessagePersistByRoom.size)
                        pendingMessagePersistByRoom.forEach { (rid, map) ->
                            if (map.isNotEmpty()) drained[rid] = map.values.toList()
                        }
                        pendingMessagePersistByRoom.clear()
                        drained
                    }
                }
                if (batchByRoom.isNotEmpty()) {
                    store.upsertMessagesBatch(batchByRoom)
                }
            }
        }
    }

    private fun persistDraftRecords(snapshot: Map<Long, LocalDraftRecord>) {
        latestDraftRecordsSnapshot = snapshot
        latestDraftsSnapshot = ChatDraftCodec.toPlainDraftTextMap(snapshot)
        draftRecordsDirtyForPersist = true
        val store = cacheStore ?: return
        draftsPersistJob?.cancel()
        draftsPersistJob = ioScope.launch(kvWriteDispatcher) {
            delay(350L)
            store.saveDraftRecords(latestDraftRecordsSnapshot)
            draftRecordsDirtyForPersist = false
        }
    }

    private fun persistRoamingStamps(snapshot: List<StickerItem>) {
        val store = cacheStore ?: return
        ioScope.launch(kvWriteDispatcher) { store.saveRoamingStamps(snapshot) }
    }

    private fun mapEmojiToQqReaction(emoji: String): Pair<String, Int> = when (emoji) {
        "👍" -> "76" to 1
        "❤️" -> "66" to 1
        "🎉" -> "175" to 1
        "🔥" -> "181" to 1
        "😂" -> "128514" to 2
        else -> {
            val cp = Character.codePointAt(emoji, 0)
            cp.toString() to 2
        }
    }

    private fun updatePrefs(transform: (AppPreferencesState) -> AppPreferencesState) {
        val base = if (prefsState.playedVoiceIds === playedVoiceIds) {
            prefsState
        } else {
            prefsState.copy(playedVoiceIds = playedVoiceIds)
        }
        val next = transform(base)
        if (next == base) return
        prefsState = next
        if (next.playedVoiceIds != playedVoiceIds) {
            playedVoiceIds = next.playedVoiceIds
        }
        latestPrefsSnapshot = next
        prefsPersistJob?.cancel()
        prefsPersistJob = ioScope.launch(kvWriteDispatcher) {
            prefs?.save(latestPrefsSnapshot)
        }
    }

    private fun onMain(block: () -> Unit) {
        if (closed) return
        val wrapped = {
            if (!closed) block()
        }
        val dispatcher = mainDispatcher
        if (dispatcher != null) {
            dispatcher(wrapped)
            return
        }
        val h = mainHandler
        if (h == null || Looper.myLooper() == Looper.getMainLooper()) {
            wrapped()
        } else {
            h.post(wrapped)
        }
    }

    fun close(flushExecutor: java.util.concurrent.Executor? = null) {
        if (closed) return
        closed = true
        endpointConnectJob?.cancel()
        endpointConnectJob = null
        endpointReevaluateJob?.cancel()
        endpointReevaluateJob = null
        endpointMonitorJob?.cancel()
        endpointMonitorJob = null
        endpointMonitorIntervalMs = 0L
        stopQrPolling()
        cancelAuthWaitTimeout()
        cancelLoginSubmitTimeout()
        roomsPersistJob?.cancel()
        contactsPersistJob?.cancel()
        draftsPersistJob?.cancel()
        prefsPersistJob?.cancel()
        stickerSyncDebounceJob?.cancel()
        draftSyncReconcileJob?.cancel()
        draftPushJobs.values.forEach { it.cancel() }
        draftPushJobs.clear()
        openRoomPostJob?.cancel()
        pendingBridgeEvents.clear()
        roomMessagesIndexCache.clear()
        groupMembersLookupCache.clear()
        roomLastVisitedSeq.clear()
        cachedCookiesByDomain.clear()
        fallbackRenewTimestamp.clear()
        if (voiceCallControllerLazy.isInitialized()) {
            voiceCallControllerLazy.value?.close()
        } else {
            androidVoiceCallEngine?.release()
        }
        androidVoiceCallEngine = null
        val pendingMessages = synchronized(pendingMessagePersistLock) {
            messagePersistFlushJob?.cancel()
            messagePersistFlushJob = null
            messagePersistFirstPendingAtMs = 0L
            val drained = LinkedHashMap<Long, List<Message>>(pendingMessagePersistByRoom.size)
            pendingMessagePersistByRoom.forEach { (rid, map) ->
                if (map.isNotEmpty()) drained[rid] = map.values.toList()
            }
            pendingMessagePersistByRoom.clear()
            drained
        }
        val prefsToFlush = latestPrefsSnapshot
        val roomsToFlush = latestRoomsSnapshot
        val contactsToFlush = latestContactsSnapshot
        val draftsToFlush = latestDraftsSnapshot
        val draftRecordsToFlush = if (draftRecordsDirtyForPersist) latestDraftRecordsSnapshot else null
        if (prefsState.bridgeDraftSync && bridgeClient.isConnected && bridgeClient.supportsDraftSync) {
            latestDraftRecordsSnapshot.values.forEach { rec ->
                if (rec.dirty) {
                    bridgeClient.pushDraftBestEffort(rec.toChatDraft(), force = true)
                }
            }
        }
        stopQrPolling()
        cancelAuthWaitTimeout()
        cancelLoginSubmitTimeout()
        bridgeDisableIdLogin = null
        clearAllPendingNotifies()
        clearAllCloudHistoryFetches()
        pendingSendJobs.values.forEach { it.cancel() }
        pendingSendJobs.clear()
        pendingTimeoutJobs.values.forEach { it.cancel() }
        pendingTimeoutJobs.clear()
        outgoingSendTracker.clear()
        supportsBridgeScheduledMessages = false
        scheduledMessagesRefreshJob?.cancel()
        scheduledMessagesRefreshJob = null
        scheduledMessagesByRoom = emptyMap()
        supportsBridgeHistorySyncProgress = false
        supportsBridgeDraftSync = false
        resetServerUpdateState()
        _bridgeConnectedFlow.value = false
        backgroundTrimIoJob.getAndSet(null)?.cancel()
        aiImageOffloadPending.set(false)
        aiImageOffloadJob.getAndSet(null)?.cancel()
        if (bridgeClientLazy.isInitialized()) {
            bridgeClientLazy.value.close()
        }
        if (ioScopeLazy.isInitialized()) {
            ioScopeLazy.value.cancel()
        }
        val flushAndCloseBlock = Runnable {
            runCatching { prefs?.save(prefsToFlush) }
            if (cacheStoreLazy.isInitialized()) {
                cacheStoreLazy.value?.let { store ->
                    if (contactsToFlush.isNotEmpty()) {
                        runCatching { store.saveContacts(contactsToFlush) }
                    }
                    runCatching {
                        store.flushCloseBatch(
                            rooms = roomsToFlush,
                            drafts = draftsToFlush,
                            messagesByRoom = pendingMessages,
                            draftRecords = draftRecordsToFlush,
                        )
                    }
                }
            }
            if (mediaCacheLazy.isInitialized()) {
                mediaCacheLazy.value?.close()
            } else {
                injectedMediaCache?.close()
            }
            if (cacheStoreLazy.isInitialized()) {
                cacheStoreLazy.value?.close()
            } else {
                injectedCacheStore?.close()
            }
        }
        if (flushExecutor != null) {
            flushExecutor.execute(flushAndCloseBlock)
        } else {
            flushAndCloseBlock.run()
        }
    }

    private fun emitToast(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    private companion object {
        const val CACHE_CLEANUP_INTERVAL_MS = 6L * 3600_000L
        const val STARTUP_CACHE_CLEANUP_DELAY_MS = 15_000L
        const val STARTUP_STICKER_INDEX_DELAY_MS = 350L
        const val MESSAGE_PERSIST_DEBOUNCE_MS = 300L
        const val MESSAGE_PERSIST_MAX_WAIT_MS = 1_500L
        const val PROGRESS_EMIT_MIN_DELTA = 0.02f
        const val ROOM_REFETCH_SKIP_MS = 10L * 60_000L
        const val AVATAR_REFRESH_COOLDOWN_MS = 5L * 60_000L
        const val GROUP_MEMBERS_REFRESH_COOLDOWN_MS = 2L * 60_000L
        const val GROUP_ESSENCE_INDEX_TTL_MS = 300_000L
        const val GROUP_ESSENCE_INDEX_FAIL_COOLDOWN_MS = 30_000L
        const val GROUP_ESSENCE_INDEX_MAX_PAGES = 10
        const val MAX_FOREGROUND_IN_MEMORY_ROOMS = 14
        const val BACKGROUND_ROOM_TRIM_THRESHOLD = 100
        const val BACKGROUND_ROOM_KEEP_MESSAGES = 80
        const val BACKGROUND_ROOM_KEEP_MESSAGES_AGGRESSIVE = 40
        const val ACTIVE_ROOM_RECLAIM_TAIL_MESSAGES = 25
        const val ACTIVE_LIVE_TAIL_TRIM_THRESHOLD = 400
        const val STICKER_FOREGROUND_COOLDOWN_MS = 3L * 60_000L
        const val MAX_CACHED_GROUP_MEMBER_ROOMS = 8
        const val MAX_DEFERRED_INCOMING_PER_ROOM = 200
        const val FALLBACK_RECONNECT_ATTEMPTS = 2
        const val SERVER_UPDATE_RECONNECT_TICK_MS = 1_500L
        const val ENDPOINT_MONITOR_FOREGROUND_INTERVAL_MS = 45_000L
        const val ENDPOINT_MONITOR_BACKGROUND_INTERVAL_MS = 180_000L
        const val ENDPOINT_PROBE_MIN_INTERVAL_MS = 15_000L
        const val AUTO_SWITCH_COOLDOWN_MS = 60_000L
        const val DEFAULT_PENDING_SEND_TIMEOUT_MS = 20_000L
        const val IN_FLIGHT_BRIDGE_WAIT_MS = 25_000L
        const val AI_ASSISTANT_IN_MEMORY_IMAGE_TURN_LIMIT = 2
        const val AI_OFFLOAD_IMAGE_MAX_BYTES = 20L * 1024L * 1024L

        val ROOM_DISPLAY_ORDER: Comparator<Room> = compareByDescending<Room> { it.isPinned }
            .thenByDescending { it.utime }

        private val HOUR_MINUTE_FORMAT: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        }

        fun formatHourMinute(epochMs: Long): String =
            HOUR_MINUTE_FORMAT.get()!!.format(Date(epochMs))
    }
}

private fun cleanProfileText(raw: String): String {
    val trimmed = raw.trim()
    val lower = trimmed.lowercase()
    return if (trimmed.isEmpty() || lower == "unknown" || lower == "null") "" else trimmed
}

internal fun mergeUserProfile(
    base: UserProfile,
    friend: UserProfile?,
    member: GroupMember?,
    self: SelfProfile?,
): UserProfile = base.copy(
    nickname = friend?.nickname?.takeIf { it.isNotBlank() }
        ?: member?.nickname?.takeIf { it.isNotBlank() }
        ?: self?.nickname?.takeIf { it.isNotBlank() }
        ?: base.nickname,
    remark = friend?.remark?.takeIf { it.isNotBlank() } ?: base.remark,
    card = member?.card?.takeIf { it.isNotBlank() } ?: base.card,
    sex = friend?.sex?.let(::cleanProfileText)?.takeIf { it.isNotEmpty() }
        ?: member?.sex?.let(::cleanProfileText)?.takeIf { it.isNotEmpty() }
        ?: cleanProfileText(base.sex),
    age = friend?.age?.takeIf { it > 0 }
        ?: member?.age?.takeIf { it > 0 }
        ?: base.age,
    birthday = friend?.birthday?.takeIf { it.isNotBlank() } ?: base.birthday,
    area = friend?.area?.let(::cleanProfileText)?.takeIf { it.isNotEmpty() }
        ?: member?.area?.let(::cleanProfileText)?.takeIf { it.isNotEmpty() }
        ?: cleanProfileText(base.area),
    signature = self?.signature?.takeIf { it.isNotBlank() }
        ?: friend?.signature?.takeIf { it.isNotBlank() }
        ?: base.signature,
    level = if (member != null) member.level.trim() else base.level,
    role = member?.role?.takeIf { it.isNotBlank() } ?: base.role,
    title = member?.title?.takeIf { it.isNotBlank() } ?: base.title,
    joinTime = member?.joinTime?.takeIf { it > 0L } ?: base.joinTime,
    lastSentTime = member?.lastSentTime?.takeIf { it > 0L } ?: base.lastSentTime,
    shutupTime = member?.shutupTime?.takeIf { it > 0L } ?: base.shutupTime,
    online = friend?.online ?: base.online,
    isFriend = base.isFriend || (friend?.isFriend == true),
)

private val FETCH_MESSAGE_NOTICE_REGEX = Regex("""已拉取\s*\d+\s*条消息""")
private val SILENT_SEND_STATUS_NOTICES = setOf(
    "视频发送中",
    "视频发送成功",
    "文件上传中",
    "文件上传成功",
    "图片发送中",
    "图片发送成功",
    "图片上传中",
    "图片上传成功",
)

internal fun shouldShowServerNotice(
    text: String,
    isError: Boolean,
    showFetchMessageToast: Boolean,
): Boolean {
    if (isError) return true
    val trimmed = text.trim()
    if (trimmed in SILENT_SEND_STATUS_NOTICES) return false
    if (showFetchMessageToast) return true
    if (trimmed == "开始拉取消息") return false
    return !FETCH_MESSAGE_NOTICE_REGEX.containsMatchIn(trimmed)
}

internal fun canReactToMessage(
    isGroup: Boolean,
    message: Message,
    canSetMessageReaction: Boolean = true,
): Boolean = isGroup &&
    canSetMessageReaction &&
    !message.deleted &&
    !message.system &&
    message.sendStatus == SendStatus.SENT

private fun applyOptimisticReactionToggle(
    reactions: List<MessageReaction>,
    reactionId: String,
    reactionType: Int,
    displayEmoji: String,
    setFlag: Boolean,
    selfUin: Long = 0L,
): List<MessageReaction> {
    val existing = reactions.firstOrNull { it.id == reactionId && it.type == reactionType }
    return if (setFlag) {
        if (existing == null) {
            reactions + MessageReaction(
                id = reactionId,
                type = reactionType,
                emoji = displayEmoji,
                count = 1,
                isClicked = true,
                userIds = if (selfUin > 0L) listOf(selfUin) else emptyList(),
            )
        } else if (existing.isClicked) {
            reactions
        } else {
            val nextUserIds = if (selfUin > 0L && selfUin !in existing.userIds) {
                existing.userIds + selfUin
            } else {
                existing.userIds
            }
            reactions.map {
                if (it.id == reactionId && it.type == reactionType) {
                    it.copy(count = it.count + 1, isClicked = true, userIds = nextUserIds)
                } else {
                    it
                }
            }
        }
    } else {
        if (existing == null || !existing.isClicked) {
            reactions
        } else if (existing.count <= 1) {
            reactions.filterNot { it.id == reactionId && it.type == reactionType }
        } else {
            val nextUserIds = if (selfUin > 0L) existing.userIds.filterNot { it == selfUin } else existing.userIds
            reactions.map {
                if (it.id == reactionId && it.type == reactionType) {
                    it.copy(count = it.count - 1, isClicked = false, userIds = nextUserIds)
                } else {
                    it
                }
            }
        }
    }
}

internal fun mergeUniqueSearchPages(existing: List<Message>, incoming: List<Message>): List<Message> {
    if (existing.isEmpty() && incoming.isEmpty()) return emptyList()
    val seen = HashSet<Pair<Long, String>>(existing.size + incoming.size)
    val result = ArrayList<Message>(existing.size + incoming.size)
    for (msg in existing) {
        if (msg.id.isBlank() || seen.add(msg.roomId to msg.id)) {
            result.add(msg)
        }
    }
    for (msg in incoming) {
        if (msg.id.isBlank() || seen.add(msg.roomId to msg.id)) {
            result.add(msg)
        }
    }
    return result
}
