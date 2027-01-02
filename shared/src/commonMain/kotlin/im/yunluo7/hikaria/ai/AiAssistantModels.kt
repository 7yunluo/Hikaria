// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ai

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.model.LastMessage
import im.yunluo7.hikaria.model.MentionType
import im.yunluo7.hikaria.model.Message
import im.yunluo7.hikaria.model.MessageFile
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.SendStatus
import im.yunluo7.hikaria.protocol.ChatDateFormatter
import im.yunluo7.hikaria.protocol.MessageFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

object AiAssistantIds {
    const val PRIMARY_ASSISTANT_ID = "primary"
    const val ROOM_ID_BASE = 900_000_000_000_000L
    const val ROOM_ID_MAX = 900_000_000_999_999L
    const val PRIMARY_ROOM_ID = 900_000_000_000_001L
    const val JUMP_LINK_SCHEME = "hikaria://jump/"
    const val WORKSPACE_FID_PREFIX = "aiws:"

    fun isAiAssistantRoom(roomId: Long?): Boolean =
        roomId != null && roomId in ROOM_ID_BASE..ROOM_ID_MAX

    fun buildWorkspaceFileFid(relPath: String): String {
        val clean = relPath.replace('\\', '/').trimStart('/').trim()
        return "$WORKSPACE_FID_PREFIX$clean"
    }

    fun parseWorkspaceFilePath(fid: String?): String? {
        if (fid.isNullOrBlank()) return null
        if (!fid.startsWith(WORKSPACE_FID_PREFIX)) return null
        val path = fid.substring(WORKSPACE_FID_PREFIX.length).replace('\\', '/').trimStart('/').trim()
        return path.takeIf { it.isNotEmpty() && !it.contains("..") }
    }

    fun buildJumpUrl(roomId: Long, messageId: String): String {
        val encoded = URLEncoder.encode(messageId.trim(), "UTF-8").replace("+", "%20")
        return "$JUMP_LINK_SCHEME$roomId/$encoded"
    }

    fun parseJumpUrl(url: String): Pair<Long, String>? {
        val trimmed = url.trim()
        if (!trimmed.startsWith(JUMP_LINK_SCHEME, ignoreCase = true)) return null
        val rest = trimmed.substring(JUMP_LINK_SCHEME.length)
        val slashIdx = rest.indexOf('/')
        if (slashIdx <= 0 || slashIdx >= rest.lastIndex) return null
        val roomId = rest.substring(0, slashIdx).toLongOrNull() ?: return null
        if (roomId == 0L || isAiAssistantRoom(roomId)) return null
        val rawMsgId = rest.substring(slashIdx + 1)
        val msgId = runCatching { URLDecoder.decode(rawMsgId, "UTF-8") }.getOrDefault(rawMsgId).trim()
        if (msgId.isEmpty()) return null
        return roomId to msgId
    }
}

enum class AiToolTraceStatus(val wireValue: String) {
    RUNNING("running"),
    DONE("done"),
    ERROR("error"),
    ;

    companion object {
        fun fromWire(raw: String?): AiToolTraceStatus = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "running" -> RUNNING
            "error" -> ERROR
            else -> DONE
        }
    }
}

@Immutable
data class AiToolTraceItem(
    val id: String,
    val toolName: String,
    val label: String,
    val status: AiToolTraceStatus = AiToolTraceStatus.DONE,
    val summary: String = "",
    val durationMs: Long = 0L,
)

@Immutable
data class AiMessageJumpRef(
    val roomId: Long,
    val roomName: String = "",
    val messageId: String,
    val label: String = "",
    val preview: String = "",
)

@Immutable
data class AiAssistantImagePreview(
    val label: String = "",
    val mimeType: String = "image/jpeg",
    val base64Data: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val cachedUri: String = "",
) {
    @Transient
    private var cachedDataUri: String? = null

    val normalizedMimeType: String
        get() = mimeType.trim().takeIf { it.startsWith("image/", ignoreCase = true) } ?: "image/jpeg"

    /**
     * Canonical `data:<mime>;base64,<data>` URI memoized lazily per instance so repeated
     * `toChatMessage()` mapping during streaming ticks never re-allocates large base64 strings.
     */
    val dataUri: String
        get() {
            cachedDataUri?.let { return it }
            val b64 = base64Data.trim()
            if (b64.isEmpty()) return ""
            val built = "data:$normalizedMimeType;base64,$b64"
            cachedDataUri = built
            return built
        }

    /**
     * Best available display URI: prefers non-blank [cachedUri] (e.g. disk `file://...`)
     * when present, otherwise returns memoized [dataUri].
     */
    val preferredDisplayUri: String
        get() = cachedUri.trim().ifEmpty { dataUri }
}

@Immutable
data class AiAssistantFileAttachment(
    val path: String,
    val name: String,
    val size: Long = 0L,
    val mimeType: String = "application/octet-stream",
)

@Immutable
data class AiWorkspaceEntry(
    val path: String,
    val name: String,
    val isDir: Boolean = false,
    val size: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val updatedAt: Long = 0L,
    val category: String = "text",
)

@Immutable
data class AiWorkspaceSummary(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val totalFiles: Int = 0,
    val totalBytes: Long = 0L,
    val maxBytes: Long = 500L * 1024L * 1024L,
    val entries: List<AiWorkspaceEntry> = emptyList(),
)

@Immutable
data class AiWorkspaceUpdateEvent(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
)

@Immutable
data class AiTerminalCommandRecord(
    val id: String,
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val command: String,
    val cwd: String = "",
    val shell: String = "bash",
    val source: String = "assistant",
    val status: String = "done",
    val exitCode: Int? = null,
    val stdout: String = "",
    val stderr: String = "",
    val truncated: Boolean = false,
    val startedAt: Long = 0L,
    val finishedAt: Long = 0L,
    val durationMs: Long = 0L,
)

@Immutable
data class AiTerminalState(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val shell: String = "bash",
    val availableTools: List<String> = emptyList(),
    val running: Boolean = false,
    val runningCommandId: String? = null,
    val records: List<AiTerminalCommandRecord> = emptyList(),
)

fun formatAiWorkspaceFileSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> "${String.format(Locale.US, "%.1f", safe / 1024.0)} KB"
        else -> "${String.format(Locale.US, "%.2f", safe / (1024.0 * 1024.0))} MB"
    }
}

enum class AiAssistantMessageRole(val wireValue: String) {
    USER("user"),
    ASSISTANT("assistant"),
    DIVIDER("divider"),
    BRIEFING("briefing"),
    ;

    companion object {
        fun fromWire(raw: String?): AiAssistantMessageRole = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "user" -> USER
            "divider" -> DIVIDER
            "briefing" -> BRIEFING
            else -> ASSISTANT
        }
    }
}

const val DEFAULT_AI_PERSONA_ID = "default"
const val DEFAULT_AI_TEMPERATURE = 0.6
const val DEFAULT_AI_CONTEXT_TOKENS = 16_000
const val MIN_AI_CONTEXT_TOKENS = 1_000
const val MAX_AI_CONTEXT_TOKENS = 512_000

enum class AiFollowUpMode(val wireValue: String, val label: String) {
    QUEUE("queue", "排队发送"),
    STEER("steer", "插话引导"),
    ;

    companion object {
        fun fromWire(raw: String?): AiFollowUpMode = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "steer", "interrupt", "immediate" -> STEER
            else -> QUEUE
        }
    }
}

enum class AiAssistantDisplayStyle(val wireValue: String, val label: String) {
    BUBBLE("bubble", "气泡模式"),
    FULLSCREEN("fullscreen", "全屏显示"),
    ;

    companion object {
        fun fromWire(raw: String?): AiAssistantDisplayStyle = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "fullscreen", "full", "document", "immersive" -> FULLSCREEN
            else -> BUBBLE
        }
    }
}

@Immutable
data class AiPendingFollowUp(
    val id: String,
    val text: String,
    val images: List<AiChatImageAttachment> = emptyList(),
    val fileCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val previewText: String
        get() = text.trim().ifBlank {
            when {
                fileCount > 0 -> "[$fileCount 个文件]"
                images.isNotEmpty() -> "[${images.size} 张图片]"
                else -> ""
            }
        }
}

@Immutable
data class AiAssistantPersonaPreset(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val systemPrompt: String,
    val temperature: Double = DEFAULT_AI_TEMPERATURE,
    val maxContextTokens: Int = DEFAULT_AI_CONTEXT_TOKENS,
) {
    fun sanitized(): AiAssistantPersonaPreset {
        val cleanTemp = (if (temperature.isFinite()) temperature else DEFAULT_AI_TEMPERATURE).coerceIn(0.0, 2.0)
        return copy(
            id = id.trim().take(64).ifEmpty { "persona_${System.currentTimeMillis()}" },
            title = title.trim().take(32).ifEmpty { "自定义人设" },
            subtitle = subtitle.trim().take(120),
            systemPrompt = systemPrompt.take(16_000),
            temperature = kotlin.math.round(cleanTemp * 100.0) / 100.0,
            maxContextTokens = maxContextTokens.coerceIn(MIN_AI_CONTEXT_TOKENS, MAX_AI_CONTEXT_TOKENS),
        )
    }
}

val DEFAULT_AI_ASSISTANT_PERSONA_PRESET = AiAssistantPersonaPreset(
    id = DEFAULT_AI_PERSONA_ID,
    title = "默认助手",
    subtitle = "内置 AI 聊天与站内情报助手",
    systemPrompt = "你是内置在 Hikaria 聊天客户端中的私人 AI 助手。风格简洁清晰、条理分明，擅长帮用户梳理群聊动态、精准检索历史聊天记录并回答各类问题。引用聊天记录时保持客观准确，不编造未出现的内容。",
    temperature = DEFAULT_AI_TEMPERATURE,
    maxContextTokens = DEFAULT_AI_CONTEXT_TOKENS,
)

val DEFAULT_AI_ASSISTANT_PERSONA_PRESETS: List<AiAssistantPersonaPreset> = listOf(
    DEFAULT_AI_ASSISTANT_PERSONA_PRESET,
)

fun formatAiTemperature(value: Double): String {
    val safe = (if (value.isFinite()) value else DEFAULT_AI_TEMPERATURE).coerceIn(0.0, 2.0)
    val rounded = kotlin.math.round(safe * 100.0) / 100.0
    val raw = String.format(Locale.US, "%.2f", rounded)
    return if (raw.endsWith("0")) raw.dropLast(1) else raw
}

fun formatCompactTokenCount(tokens: Int): String {
    val n = tokens.coerceAtLeast(0)
    return when {
        n < 1_000 -> n.toString()
        n < 100_000 -> {
            if (n % 1_000 == 0) "${n / 1_000}k"
            else "${String.format(Locale.US, "%.1f", n / 1000.0).removeSuffix(".0")}k"
        }
        else -> "${n / 1_000}k"
    }
}

fun formatTokensPerSecond(tps: Double): String {
    val safe = if (tps.isFinite() && tps > 0.0) tps else return ""
    return if (safe >= 100.0) {
        "${kotlin.math.round(safe).toInt()} t/s"
    } else {
        "${String.format(Locale.US, "%.1f", safe)} t/s"
    }
}

@Immutable
data class AiAssistantProfile(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val roomId: Long = AiAssistantIds.PRIMARY_ROOM_ID,
    val enabled: Boolean = true,
    val name: String = "Hikaria 助手",
    val subtitle: String = "内置 AI 聊天与站内情报助手",
    val avatarBase64: String = "",
    val systemPrompt: String = DEFAULT_AI_ASSISTANT_PERSONA_PRESET.systemPrompt,
    val temperature: Double = DEFAULT_AI_TEMPERATURE,
    val maxContextTokens: Int = DEFAULT_AI_CONTEXT_TOKENS,
    val maxContextMessages: Int = 20,
    val customPersonas: List<AiAssistantPersonaPreset> = emptyList(),
    val followUpMode: AiFollowUpMode = AiFollowUpMode.QUEUE,
    val displayStyle: AiAssistantDisplayStyle = AiAssistantDisplayStyle.BUBBLE,
    val pinned: Boolean = true,
    val muted: Boolean = false,
    val allowListChatsTool: Boolean = true,
    val allowReadMessagesTool: Boolean = true,
    val allowSearchHistoryTool: Boolean = true,
    val allowSummarizeTool: Boolean = true,
    val allowWorkspaceFilesTool: Boolean = true,
    val allowWorkspaceShellTool: Boolean = true,
    val allowWebSearchTool: Boolean = true,
    val excludedRoomIds: List<Long> = emptyList(),
    val preferredModelId: String = "",
    val lastReadTime: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun toVirtualRoom(
        latestMessage: AiAssistantMessage?,
        unreadCount: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Room {
        val effectiveUtime = latestMessage?.createdAt ?: updatedAt.takeIf { it > 0L } ?: nowMs
        val previewText = when {
            latestMessage == null -> subtitle.ifBlank { "点击开始与 $name 对话" }
            latestMessage.role == AiAssistantMessageRole.DIVIDER -> "—— 已开启新对话 ——"
            latestMessage.role == AiAssistantMessageRole.BRIEFING ->
                "📰 ${latestMessage.briefingTitle.ifBlank { "AI 简报" }}：${flattenMarkdownPreview(latestMessage.content)}"
            latestMessage.content.isNotBlank() -> {
                val flat = flattenMarkdownPreview(latestMessage.content)
                if (latestMessage.imagePreviews.isNotEmpty()) "[图片] $flat" else flat
            }
            latestMessage.fileAttachments.isNotEmpty() -> {
                val first = latestMessage.fileAttachments.first().name
                if (latestMessage.fileAttachments.size == 1) "[文件] $first"
                else "[${latestMessage.fileAttachments.size} 个文件] $first"
            }
            latestMessage.imagePreviews.isNotEmpty() -> {
                if (latestMessage.imagePreviews.size == 1) "[图片]"
                else "[${latestMessage.imagePreviews.size} 张图片]"
            }
            else -> ""
        }
        val tsLabel = if (latestMessage != null) {
            MessageFormatter.formatRoomListTimestamp(utime = latestMessage.createdAt, nowEpochMs = nowMs)
        } else {
            ""
        }
        return Room(
            roomId = roomId,
            roomName = name.ifBlank { "Hikaria 助手" },
            index = if (pinned) 9999 else 0,
            unreadCount = unreadCount.coerceAtLeast(0),
            priority = if (muted) 1 else 5,
            notifyMode = if (muted) RoomNotifyMode.RECEIVE_NO_NOTIFY else RoomNotifyMode.NOTIFY,
            utime = effectiveUtime,
            mention = MentionType.NONE,
            lastMessage = LastMessage(
                content = previewText.take(120),
                timestamp = tsLabel,
                username = if (latestMessage?.role == AiAssistantMessageRole.USER) "我" else name,
            ),
            online = true,
        )
    }

    fun sanitized(): AiAssistantProfile {
        val cleanTemp = (if (temperature.isFinite()) temperature else DEFAULT_AI_TEMPERATURE).coerceIn(0.0, 2.0)
        val seenPersonaIds = HashSet<String>()
        val cleanPersonas = buildList {
            for (preset in customPersonas) {
                if (size >= 30) break
                val cleanPreset = preset.sanitized()
                if (cleanPreset.id == DEFAULT_AI_PERSONA_ID) continue
                if (!seenPersonaIds.add(cleanPreset.id)) continue
                add(cleanPreset)
            }
        }
        return copy(
            assistantId = assistantId.trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            roomId = if (AiAssistantIds.isAiAssistantRoom(roomId)) roomId else AiAssistantIds.PRIMARY_ROOM_ID,
            name = name.trim().take(48).ifEmpty { "Hikaria 助手" },
            subtitle = subtitle.trim().take(120),
            avatarBase64 = avatarBase64.trim().take(360_000),
            systemPrompt = systemPrompt.take(16_000),
            temperature = kotlin.math.round(cleanTemp * 100.0) / 100.0,
            maxContextTokens = maxContextTokens.coerceIn(MIN_AI_CONTEXT_TOKENS, MAX_AI_CONTEXT_TOKENS),
            maxContextMessages = maxContextMessages.coerceIn(4, 80),
            customPersonas = cleanPersonas,
            excludedRoomIds = excludedRoomIds.filter { it != 0L && !AiAssistantIds.isAiAssistantRoom(it) }.distinct().take(500),
            preferredModelId = preferredModelId.trim().take(128),
        )
    }

    companion object {
        private val PREVIEW_JUMP_LINK_REGEX = Regex("\\[([^\\]]+)]\\(hikaria://jump/[^)]+\\)")
        private val PREVIEW_MD_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
        private val PREVIEW_MD_PUNCT_REGEX = Regex("[#*`>_~]+")
        private val PREVIEW_WHITESPACE_REGEX = Regex("\\s+")

        private fun flattenMarkdownPreview(raw: String): String = raw
            .replace(PREVIEW_JUMP_LINK_REGEX, "[$1]")
            .replace(PREVIEW_MD_LINK_REGEX, "$1")
            .replace(PREVIEW_MD_PUNCT_REGEX, " ")
            .replace(PREVIEW_WHITESPACE_REGEX, " ")
            .trim()
    }
}

@Immutable
data class AiAssistantMessage(
    val id: String,
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val role: AiAssistantMessageRole,
    val content: String,
    val reasoningSummary: String = "",
    val toolTraces: List<AiToolTraceItem> = emptyList(),
    val jumpRefs: List<AiMessageJumpRef> = emptyList(),
    val imagePreviews: List<AiAssistantImagePreview> = emptyList(),
    val fileAttachments: List<AiAssistantFileAttachment> = emptyList(),
    val briefingTaskId: String = "",
    val briefingTitle: String = "",
    val modelLabel: String = "",
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val contextUsedTokens: Int = 0,
    val contextLimitTokens: Int = 0,
    val tokensPerSecond: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val deleted: Boolean = false,
    val isStreaming: Boolean = false,
) {
    @JvmOverloads
    fun toChatMessage(
        roomId: Long,
        assistantName: String,
        selfUin: Long,
        selfName: String,
        nowMs: Long = System.currentTimeMillis(),
        resolveImageUrl: ((AiAssistantImagePreview, Int) -> String?)? = null,
    ): Message {
        val isDivider = role == AiAssistantMessageRole.DIVIDER
        val isUser = role == AiAssistantMessageRole.USER
        val displayContent = when {
            isDivider -> content.ifBlank { "已开启新对话，以上消息不再作为上下文" }
            isStreaming && content.isBlank() -> "正在思考…"
            else -> content
        }
        val mappedImages = if (imagePreviews.isEmpty()) {
            emptyList()
        } else {
            imagePreviews.mapIndexedNotNull { idx, img ->
                val resolvedUrl = resolveImageUrl?.invoke(img, idx)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: img.preferredDisplayUri
                if (resolvedUrl.isEmpty()) return@mapIndexedNotNull null
                val safeMime = img.normalizedMimeType
                val ext = when (safeMime.lowercase(Locale.ROOT)) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    "image/gif" -> "gif"
                    else -> "jpg"
                }
                MessageFile(
                    type = safeMime,
                    url = resolvedUrl,
                    order = idx,
                    name = img.label.trim().takeIf { it.isNotEmpty() } ?: "image_${idx + 1}.$ext",
                    width = img.width.takeIf { it > 0 },
                    height = img.height.takeIf { it > 0 },
                    isFace = false,
                )
            }
        }
        val mappedFiles = if (fileAttachments.isEmpty()) {
            emptyList()
        } else {
            fileAttachments.mapIndexed { idx, att ->
                val rawMime = att.mimeType.trim().lowercase(Locale.ROOT)
                val cardType = if (
                    rawMime.isEmpty() ||
                    rawMime.startsWith("image/") ||
                    rawMime.startsWith("audio/") ||
                    rawMime.startsWith("video/")
                ) {
                    "application/octet-stream"
                } else {
                    att.mimeType.trim()
                }
                MessageFile(
                    type = cardType,
                    url = "",
                    order = mappedImages.size + idx,
                    size = att.size.takeIf { it > 0L },
                    name = att.name.ifBlank { att.path.substringAfterLast('/') },
                    fid = AiAssistantIds.buildWorkspaceFileFid(att.path),
                )
            }
        }
        val allFiles = when {
            mappedImages.isEmpty() && mappedFiles.isEmpty() -> emptyList()
            mappedImages.isEmpty() -> mappedFiles
            mappedFiles.isEmpty() -> mappedImages
            else -> mappedImages + mappedFiles
        }
        return Message(
            id = id,
            roomId = roomId,
            senderId = if (isUser) selfUin else roomId,
            username = if (isUser) selfName.ifBlank { "我" } else assistantName.ifBlank { "Hikaria 助手" },
            content = displayContent,
            timestamp = MessageFormatter.formatMessageTimestamp("", createdAt, showSeconds = false),
            date = ChatDateFormatter.formatChatDayLabel(createdAt, nowMs = nowMs),
            time = createdAt,
            files = allFiles,
            isSelf = isUser,
            system = isDivider,
            isMarkdown = !isUser && !isDivider,
            sendStatus = if (isStreaming) SendStatus.SENDING else SendStatus.SENT,
        )
    }
}

enum class AiBriefingScopeMode(val wireValue: String, val label: String) {
    SELECTED_ROOMS("selected_rooms", "指定聊天"),
    PINNED_ROOMS("pinned_rooms", "全部置顶聊天"),
    UNMUTED_ROOMS("unmuted_rooms", "全部未静音聊天"),
    ALL_ACTIVE("all_active", "全部活跃聊天"),
    ;

    companion object {
        fun fromWire(raw: String?): AiBriefingScopeMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: SELECTED_ROOMS
    }
}

enum class AiBriefingLookbackMode(val wireValue: String, val label: String) {
    SINCE_LAST("since_last", "自上次简报以来"),
    LAST_12H("last_12h", "近 12 小时"),
    LAST_24H("last_24h", "近 24 小时"),
    TODAY("today", "当天"),
    LAST_7D("last_7d", "近 7 天"),
    ;

    companion object {
        fun fromWire(raw: String?): AiBriefingLookbackMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: SINCE_LAST
    }
}

@Immutable
data class AiBriefingTask(
    val id: String,
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val title: String = "AI 早报",
    val enabled: Boolean = true,
    val hour: Int = 8,
    val minute: Int = 30,
    val daysOfWeek: List<Int> = emptyList(), // 1=Mon..7=Sun; empty=每天
    val scopeMode: AiBriefingScopeMode = AiBriefingScopeMode.SELECTED_ROOMS,
    val roomIds: List<Long> = emptyList(),
    val lookbackMode: AiBriefingLookbackMode = AiBriefingLookbackMode.SINCE_LAST,
    val detailLevel: AiSummaryDetailLevel = AiSummaryDetailLevel.CONCISE,
    val includeImages: Boolean = false,
    val customFocus: String = "",
    val skipWhenQuiet: Boolean = true,
    val catchUpHours: Int = 6,
    val lastRunSlotKey: String = "",
    val lastCoveredUntilMs: Long = 0L,
    val lastRunAt: Long = 0L,
    val lastStatus: String = "",
    val lastError: String = "",
    val updatedAt: Long = 0L,
) {
    val formattedTime: String
        get() = String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}

@Immutable
data class AiAssistantSyncSnapshot(
    val revision: Long = 0L,
    val serverTime: Long = 0L,
    val profiles: List<AiAssistantProfile> = emptyList(),
    val messagesByAssistant: Map<String, List<AiAssistantMessage>> = emptyMap(),
    val briefingTasks: List<AiBriefingTask> = emptyList(),
)

sealed class AiAssistantSyncEvent {
    abstract val revision: Long

    data class ProfileUpserted(
        override val revision: Long,
        val profile: AiAssistantProfile,
    ) : AiAssistantSyncEvent()

    data class MessageUpserted(
        override val revision: Long,
        val assistantId: String,
        val message: AiAssistantMessage,
    ) : AiAssistantSyncEvent()

    data class MessagesDeleted(
        override val revision: Long,
        val assistantId: String,
        val messageIds: List<String>,
        val clearAll: Boolean,
        val updatedAt: Long,
    ) : AiAssistantSyncEvent()

    data class BriefingTaskUpserted(
        override val revision: Long,
        val task: AiBriefingTask,
    ) : AiAssistantSyncEvent()

    data class BriefingTaskDeleted(
        override val revision: Long,
        val taskId: String,
        val updatedAt: Long,
    ) : AiAssistantSyncEvent()
}

@Immutable
data class AiBriefingClaimResult(
    val granted: Boolean,
    val ownerDeviceId: String = "",
    val completed: Boolean = false,
)

@Immutable
data class AiAssistantRuntimeStateSnapshot(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val generating: Boolean = false,
    val streamingMessageId: String? = null,
    val streamingContent: String = "",
    val streamingModelLabel: String = "",
    val streamingCreatedAt: Long = 0L,
    val statusHint: String = "",
    val toolTraces: List<AiToolTraceItem> = emptyList(),
    val queuedMessages: List<AiPendingFollowUp> = emptyList(),
    val pendingSteerMessages: List<AiPendingFollowUp> = emptyList(),
    val runningBriefingTaskIds: Set<String> = emptySet(),
    val briefingProgressByTaskId: Map<String, String> = emptyMap(),
)

@Immutable
data class AiAssistantRuntimeNotification(
    val assistantId: String = AiAssistantIds.PRIMARY_ASSISTANT_ID,
    val roomId: Long = AiAssistantIds.PRIMARY_ROOM_ID,
    val messageId: String = "",
    val title: String = "",
    val preview: String = "",
    val briefingTaskId: String = "",
    val createdAt: Long = 0L,
)

@Immutable
data class AiServerSearchProgress(
    val searchId: String,
    val query: String,
    val phase: AiChatSearchPhase,
    val statusDetail: String = "",
    val intent: String = "",
    val keywords: List<String> = emptyList(),
    val candidateClusterCount: Int = 0,
    val totalHitCount: Int = 0,
    val searchSourceLabel: String = "Bifröst 全文索引",
    val summary: String = "",
    val matches: List<AiSearchMatchItem> = emptyList(),
    val errorMessage: String? = null,
)

object AiAssistantCodec {

    fun encodeProfile(profile: AiAssistantProfile): JSONObject {
        val clean = profile.sanitized()
        return JSONObject().apply {
            put("assistantId", clean.assistantId)
            put("roomId", clean.roomId)
            put("enabled", clean.enabled)
            put("name", clean.name)
            put("subtitle", clean.subtitle)
            put("avatarBase64", clean.avatarBase64)
            put("systemPrompt", clean.systemPrompt)
            put("temperature", clean.temperature)
            put("maxContextTokens", clean.maxContextTokens)
            put("maxContextMessages", clean.maxContextMessages)
            put("followUpMode", clean.followUpMode.wireValue)
            put("displayStyle", clean.displayStyle.wireValue)
            put(
                "customPersonas",
                JSONArray().apply {
                    clean.customPersonas.forEach { preset ->
                        put(
                            JSONObject().apply {
                                put("id", preset.id)
                                put("title", preset.title)
                                put("subtitle", preset.subtitle)
                                put("systemPrompt", preset.systemPrompt)
                                put("temperature", preset.temperature)
                                put("maxContextTokens", preset.maxContextTokens)
                            },
                        )
                    }
                },
            )
            put("pinned", clean.pinned)
            put("muted", clean.muted)
            put("allowListChatsTool", clean.allowListChatsTool)
            put("allowReadMessagesTool", clean.allowReadMessagesTool)
            put("allowSearchHistoryTool", clean.allowSearchHistoryTool)
            put("allowSummarizeTool", clean.allowSummarizeTool)
            put("allowWorkspaceFilesTool", clean.allowWorkspaceFilesTool)
            put("allowWorkspaceShellTool", clean.allowWorkspaceShellTool)
            put("allowWebSearchTool", clean.allowWebSearchTool)
            put("excludedRoomIds", JSONArray().apply { clean.excludedRoomIds.forEach { put(it) } })
            put("preferredModelId", clean.preferredModelId)
            put("lastReadTime", clean.lastReadTime)
            put("updatedAt", clean.updatedAt)
        }
    }

    fun decodeProfile(obj: JSONObject?): AiAssistantProfile? {
        if (obj == null) return null
        val assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID).trim()
            .ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID }
        val excluded = buildList {
            val arr = obj.optJSONArray("excludedRoomIds")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val rid = arr.optLong(i, 0L)
                    if (rid != 0L) add(rid)
                }
            }
        }
        val customPersonas = buildList {
            val arr = obj.optJSONArray("customPersonas")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val pObj = arr.optJSONObject(i) ?: continue
                    val id = pObj.optString("id", "").trim()
                    val title = pObj.optString("title", "").trim()
                    if (id.isEmpty() || title.isEmpty()) continue
                    add(
                        AiAssistantPersonaPreset(
                            id = id,
                            title = title,
                            subtitle = pObj.optString("subtitle", ""),
                            systemPrompt = pObj.optString("systemPrompt", ""),
                            temperature = pObj.optDouble("temperature", DEFAULT_AI_TEMPERATURE),
                            maxContextTokens = pObj.optInt("maxContextTokens", DEFAULT_AI_CONTEXT_TOKENS),
                        ),
                    )
                }
            }
        }
        return AiAssistantProfile(
            assistantId = assistantId,
            roomId = obj.optLong("roomId", AiAssistantIds.PRIMARY_ROOM_ID),
            enabled = obj.optBoolean("enabled", true),
            name = obj.optString("name", "Hikaria 助手"),
            subtitle = obj.optString("subtitle", "内置 AI 聊天与站内情报助手"),
            avatarBase64 = obj.optString("avatarBase64", ""),
            systemPrompt = obj.optString("systemPrompt", DEFAULT_AI_ASSISTANT_PERSONA_PRESET.systemPrompt),
            temperature = obj.optDouble("temperature", DEFAULT_AI_TEMPERATURE),
            maxContextTokens = obj.optInt("maxContextTokens", DEFAULT_AI_CONTEXT_TOKENS),
            maxContextMessages = obj.optInt("maxContextMessages", 20),
            customPersonas = customPersonas,
            followUpMode = AiFollowUpMode.fromWire(obj.optString("followUpMode", "queue")),
            displayStyle = AiAssistantDisplayStyle.fromWire(obj.optString("displayStyle", "bubble")),
            pinned = obj.optBoolean("pinned", true),
            muted = obj.optBoolean("muted", false),
            allowListChatsTool = obj.optBoolean("allowListChatsTool", true),
            allowReadMessagesTool = obj.optBoolean("allowReadMessagesTool", true),
            allowSearchHistoryTool = obj.optBoolean("allowSearchHistoryTool", true),
            allowSummarizeTool = obj.optBoolean("allowSummarizeTool", true),
            allowWorkspaceFilesTool = obj.optBoolean("allowWorkspaceFilesTool", true),
            allowWorkspaceShellTool = obj.optBoolean("allowWorkspaceShellTool", true),
            allowWebSearchTool = obj.optBoolean("allowWebSearchTool", true),
            excludedRoomIds = excluded,
            preferredModelId = obj.optString("preferredModelId", ""),
            lastReadTime = obj.optLong("lastReadTime", 0L),
            updatedAt = obj.optLong("updatedAt", 0L),
        ).sanitized()
    }

    fun encodeMessage(msg: AiAssistantMessage): JSONObject = JSONObject().apply {
        put("id", msg.id)
        put("assistantId", msg.assistantId)
        put("role", msg.role.wireValue)
        put("content", msg.content)
        put("reasoningSummary", msg.reasoningSummary)
        put("toolTraces", encodeToolTraces(msg.toolTraces))
        put("jumpRefs", encodeJumpRefs(msg.jumpRefs))
        put("imagePreviews", encodeImagePreviews(msg.imagePreviews))
        put("fileAttachments", encodeFileAttachments(msg.fileAttachments))
        put("briefingTaskId", msg.briefingTaskId)
        put("briefingTitle", msg.briefingTitle)
        put("modelLabel", msg.modelLabel)
        put("inputTokens", msg.inputTokens.coerceAtLeast(0))
        put("outputTokens", msg.outputTokens.coerceAtLeast(0))
        put("contextUsedTokens", msg.contextUsedTokens.coerceAtLeast(0))
        put("contextLimitTokens", msg.contextLimitTokens.coerceAtLeast(0))
        put("tokensPerSecond", if (msg.tokensPerSecond.isFinite() && msg.tokensPerSecond > 0.0) kotlin.math.round(msg.tokensPerSecond * 10.0) / 10.0 else 0.0)
        put("createdAt", msg.createdAt)
        put("updatedAt", msg.updatedAt)
        put("deleted", msg.deleted)
    }

    fun decodeMessage(obj: JSONObject?): AiAssistantMessage? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) return null
        val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
        return AiAssistantMessage(
            id = id,
            assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            role = AiAssistantMessageRole.fromWire(obj.optString("role", "assistant")),
            content = obj.optString("content", ""),
            reasoningSummary = obj.optString("reasoningSummary", ""),
            toolTraces = decodeToolTraces(obj.optJSONArray("toolTraces")),
            jumpRefs = decodeJumpRefs(obj.optJSONArray("jumpRefs")),
            imagePreviews = decodeImagePreviews(obj.optJSONArray("imagePreviews")),
            fileAttachments = decodeFileAttachments(obj.optJSONArray("fileAttachments")),
            briefingTaskId = obj.optString("briefingTaskId", ""),
            briefingTitle = obj.optString("briefingTitle", ""),
            modelLabel = obj.optString("modelLabel", ""),
            inputTokens = obj.optInt("inputTokens", 0).coerceAtLeast(0),
            outputTokens = obj.optInt("outputTokens", 0).coerceAtLeast(0),
            contextUsedTokens = obj.optInt("contextUsedTokens", 0).coerceAtLeast(0),
            contextLimitTokens = obj.optInt("contextLimitTokens", 0).coerceAtLeast(0),
            tokensPerSecond = obj.optDouble("tokensPerSecond", 0.0).let { if (it.isFinite() && it > 0.0) it else 0.0 },
            createdAt = createdAt,
            updatedAt = obj.optLong("updatedAt", createdAt),
            deleted = obj.optBoolean("deleted", false),
            isStreaming = false,
        )
    }

    fun encodeToolTraces(items: List<AiToolTraceItem>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(
                JSONObject().apply {
                    put("id", item.id)
                    put("toolName", item.toolName)
                    put("label", item.label)
                    put("status", item.status.wireValue)
                    put("summary", item.summary)
                    put("durationMs", item.durationMs)
                },
            )
        }
    }

    fun decodeToolTraces(arr: JSONArray?): List<AiToolTraceItem> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    AiToolTraceItem(
                        id = obj.optString("id", "t_${i + 1}"),
                        toolName = obj.optString("toolName", ""),
                        label = obj.optString("label", ""),
                        status = AiToolTraceStatus.fromWire(obj.optString("status", "done")),
                        summary = obj.optString("summary", ""),
                        durationMs = obj.optLong("durationMs", 0L),
                    ),
                )
            }
        }
    }

    fun encodeJumpRefs(items: List<AiMessageJumpRef>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(
                JSONObject().apply {
                    put("roomId", item.roomId)
                    put("roomName", item.roomName)
                    put("messageId", item.messageId)
                    put("label", item.label)
                    put("preview", item.preview)
                },
            )
        }
    }

    fun decodeJumpRefs(arr: JSONArray?): List<AiMessageJumpRef> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val roomId = obj.optLong("roomId", 0L)
                val msgId = obj.optString("messageId", "").trim()
                if (roomId == 0L || msgId.isEmpty()) continue
                add(
                    AiMessageJumpRef(
                        roomId = roomId,
                        roomName = obj.optString("roomName", ""),
                        messageId = msgId,
                        label = obj.optString("label", ""),
                        preview = obj.optString("preview", ""),
                    ),
                )
            }
        }
    }

    fun encodeImagePreviews(items: List<AiAssistantImagePreview>): JSONArray = JSONArray().apply {
        items.take(6).forEach { item ->
            put(
                JSONObject().apply {
                    put("label", item.label)
                    put("mimeType", item.mimeType)
                    put("base64Data", item.base64Data)
                    if (item.width > 0) put("width", item.width)
                    if (item.height > 0) put("height", item.height)
                    val cleanCachedUri = item.cachedUri.trim()
                    if (cleanCachedUri.isNotEmpty()) put("cachedUri", cleanCachedUri)
                },
            )
        }
    }

    fun decodeImagePreviews(arr: JSONArray?): List<AiAssistantImagePreview> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val b64 = obj.optString("base64Data", "").trim()
                val cachedUri = obj.optString("cachedUri", "").trim()
                if (b64.isEmpty() && cachedUri.isEmpty()) continue
                add(
                    AiAssistantImagePreview(
                        label = obj.optString("label", ""),
                        mimeType = obj.optString("mimeType", "image/jpeg").ifBlank { "image/jpeg" },
                        base64Data = b64,
                        width = obj.optInt("width", 0).coerceAtLeast(0),
                        height = obj.optInt("height", 0).coerceAtLeast(0),
                        cachedUri = cachedUri,
                    ),
                )
            }
        }
    }

    fun encodeFileAttachments(items: List<AiAssistantFileAttachment>): JSONArray = JSONArray().apply {
        items.take(12).forEach { item ->
            put(
                JSONObject().apply {
                    put("path", item.path)
                    put("name", item.name)
                    put("size", item.size.coerceAtLeast(0L))
                    put("mimeType", item.mimeType.ifBlank { "application/octet-stream" })
                },
            )
        }
    }

    fun decodeFileAttachment(obj: JSONObject?): AiAssistantFileAttachment? {
        if (obj == null) return null
        val relPath = obj.optString("path", "").replace('\\', '/').trimStart('/').trim()
        if (relPath.isEmpty() || relPath.contains("..")) return null
        val fallbackName = relPath.substringAfterLast('/')
        val name = obj.optString("name", fallbackName).trim().ifEmpty { fallbackName }
        return AiAssistantFileAttachment(
            path = relPath,
            name = name,
            size = obj.optLong("size", 0L).coerceAtLeast(0L),
            mimeType = obj.optString("mimeType", "application/octet-stream").trim()
                .ifEmpty { "application/octet-stream" },
        )
    }

    fun decodeFileAttachments(arr: JSONArray?): List<AiAssistantFileAttachment> {
        if (arr == null || arr.length() == 0) return emptyList()
        val seen = HashSet<String>()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val item = decodeFileAttachment(arr.optJSONObject(i)) ?: continue
                if (seen.add(item.path)) add(item)
            }
        }
    }

    fun decodeWorkspaceSummary(obj: JSONObject?): AiWorkspaceSummary {
        if (obj == null) return AiWorkspaceSummary()
        val entries = buildList {
            val arr = obj.optJSONArray("entries")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val relPath = e.optString("path", "").replace('\\', '/').trimStart('/').trim()
                    if (relPath.isEmpty()) continue
                    val name = e.optString("name", relPath.substringAfterLast('/')).trim()
                        .ifEmpty { relPath.substringAfterLast('/') }
                    add(
                        AiWorkspaceEntry(
                            path = relPath,
                            name = name,
                            isDir = e.optString("kind", "file").equals("dir", ignoreCase = true),
                            size = e.optLong("size", 0L).coerceAtLeast(0L),
                            mimeType = e.optString("mimeType", "application/octet-stream"),
                            updatedAt = e.optLong("updatedAt", 0L),
                            category = e.optString("category", "text"),
                        ),
                    )
                }
            }
        }
        return AiWorkspaceSummary(
            assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            totalFiles = obj.optInt("totalFiles", entries.count { !it.isDir }).coerceAtLeast(0),
            totalBytes = obj.optLong("totalBytes", 0L).coerceAtLeast(0L),
            maxBytes = obj.optLong("maxBytes", 500L * 1024L * 1024L).coerceAtLeast(1L),
            entries = entries,
        )
    }

    fun decodeTerminalCommandRecord(obj: JSONObject?): AiTerminalCommandRecord? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        val command = obj.optString("command", "")
        if (id.isEmpty() && command.isEmpty()) return null
        val exitCode = if (obj.has("exitCode") && !obj.isNull("exitCode")) obj.optInt("exitCode") else null
        val rawStdout = obj.optString("stdout", "")
        val rawStderr = obj.optString("stderr", "")
        val cappedStdout = if (rawStdout.length > MAX_TERMINAL_OUTPUT_CHARS) rawStdout.takeLast(MAX_TERMINAL_OUTPUT_CHARS) else rawStdout
        val cappedStderr = if (rawStderr.length > MAX_TERMINAL_OUTPUT_CHARS) rawStderr.takeLast(MAX_TERMINAL_OUTPUT_CHARS) else rawStderr
        val wasTruncated = obj.optBoolean("truncated", false) ||
            rawStdout.length > MAX_TERMINAL_OUTPUT_CHARS ||
            rawStderr.length > MAX_TERMINAL_OUTPUT_CHARS
        return AiTerminalCommandRecord(
            id = id.ifEmpty { "term_${obj.optLong("startedAt", System.currentTimeMillis())}" },
            assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            command = command,
            cwd = obj.optString("cwd", "").trim(),
            shell = obj.optString("shell", "bash").trim().ifEmpty { "bash" },
            source = obj.optString("source", "assistant").trim().ifEmpty { "assistant" },
            status = obj.optString("status", "done").trim().ifEmpty { "done" },
            exitCode = exitCode,
            stdout = cappedStdout,
            stderr = cappedStderr,
            truncated = wasTruncated,
            startedAt = obj.optLong("startedAt", 0L),
            finishedAt = obj.optLong("finishedAt", 0L),
            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
        )
    }

    private const val MAX_TERMINAL_OUTPUT_CHARS = 128_000

    fun decodeTerminalState(
        obj: JSONObject?,
        previous: AiTerminalState? = null,
    ): AiTerminalState {
        if (obj == null) return previous ?: AiTerminalState()
        val tools = buildList {
            val arr = obj.optJSONArray("availableTools")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.optString(i, "").trim()
                    if (t.isNotEmpty()) add(t)
                }
            } else if (previous != null) {
                addAll(previous.availableTools)
            }
        }
        val records = buildList {
            val arr = obj.optJSONArray("records")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    decodeTerminalCommandRecord(arr.optJSONObject(i))?.let { add(it) }
                }
            }
        }
        val shell = obj.optString("shell", "").trim().ifEmpty { previous?.shell ?: "bash" }
        val runningCmdId = if (obj.has("runningCommandId") && !obj.isNull("runningCommandId")) {
            obj.optString("runningCommandId", "").trim().ifEmpty { null }
        } else {
            records.lastOrNull { it.status == "running" }?.id
        }
        return AiTerminalState(
            assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            shell = shell,
            availableTools = tools,
            running = obj.optBoolean("running", records.any { it.status == "running" }),
            runningCommandId = runningCmdId,
            records = records,
        )
    }

    fun encodeBriefingTask(task: AiBriefingTask): JSONObject = JSONObject().apply {
        put("id", task.id)
        put("assistantId", task.assistantId)
        put("title", task.title)
        put("enabled", task.enabled)
        put("hour", task.hour.coerceIn(0, 23))
        put("minute", task.minute.coerceIn(0, 59))
        put("daysOfWeek", JSONArray().apply { task.daysOfWeek.forEach { put(it) } })
        put("scopeMode", task.scopeMode.wireValue)
        put("roomIds", JSONArray().apply { task.roomIds.forEach { put(it) } })
        put("lookbackMode", task.lookbackMode.wireValue)
        put("detailLevel", if (task.detailLevel == AiSummaryDetailLevel.DETAILED) "detailed" else "concise")
        put("includeImages", task.includeImages)
        put("customFocus", task.customFocus)
        put("skipWhenQuiet", task.skipWhenQuiet)
        put("catchUpHours", task.catchUpHours)
        put("lastRunSlotKey", task.lastRunSlotKey)
        put("lastCoveredUntilMs", task.lastCoveredUntilMs)
        put("lastRunAt", task.lastRunAt)
        put("lastStatus", task.lastStatus)
        put("lastError", task.lastError)
        put("updatedAt", task.updatedAt)
    }

    fun decodeBriefingTask(obj: JSONObject?): AiBriefingTask? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) return null
        val days = buildList {
            val arr = obj.optJSONArray("daysOfWeek")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val d = arr.optInt(i, 0)
                    if (d in 1..7) add(d)
                }
            }
        }.distinct().sorted()
        val roomIds = buildList {
            val arr = obj.optJSONArray("roomIds")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val rid = arr.optLong(i, 0L)
                    if (rid != 0L) add(rid)
                }
            }
        }.distinct()
        return AiBriefingTask(
            id = id,
            assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID)
                .trim().ifEmpty { AiAssistantIds.PRIMARY_ASSISTANT_ID },
            title = obj.optString("title", "AI 简报").trim().ifEmpty { "AI 简报" },
            enabled = obj.optBoolean("enabled", true),
            hour = obj.optInt("hour", 8).coerceIn(0, 23),
            minute = obj.optInt("minute", 30).coerceIn(0, 59),
            daysOfWeek = days,
            scopeMode = AiBriefingScopeMode.fromWire(obj.optString("scopeMode", "selected_rooms")),
            roomIds = roomIds,
            lookbackMode = AiBriefingLookbackMode.fromWire(obj.optString("lookbackMode", "since_last")),
            detailLevel = if (obj.optString("detailLevel", "concise").equals("detailed", ignoreCase = true)) {
                AiSummaryDetailLevel.DETAILED
            } else {
                AiSummaryDetailLevel.CONCISE
            },
            includeImages = obj.optBoolean("includeImages", false),
            customFocus = obj.optString("customFocus", ""),
            skipWhenQuiet = obj.optBoolean("skipWhenQuiet", true),
            catchUpHours = obj.optInt("catchUpHours", 6).coerceIn(0, 72),
            lastRunSlotKey = obj.optString("lastRunSlotKey", ""),
            lastCoveredUntilMs = obj.optLong("lastCoveredUntilMs", 0L),
            lastRunAt = obj.optLong("lastRunAt", 0L),
            lastStatus = obj.optString("lastStatus", ""),
            lastError = obj.optString("lastError", ""),
            updatedAt = obj.optLong("updatedAt", 0L),
        )
    }

    fun encodeSnapshot(snapshot: AiAssistantSyncSnapshot): JSONObject = JSONObject().apply {
        put("revision", snapshot.revision)
        put("serverTime", snapshot.serverTime)
        put(
            "profiles",
            JSONArray().apply { snapshot.profiles.forEach { put(encodeProfile(it)) } },
        )
        put(
            "messagesByAssistant",
            JSONObject().apply {
                snapshot.messagesByAssistant.forEach { (aid, list) ->
                    put(aid, JSONArray().apply { list.forEach { put(encodeMessage(it)) } })
                }
            },
        )
        put(
            "briefingTasks",
            JSONArray().apply { snapshot.briefingTasks.forEach { put(encodeBriefingTask(it)) } },
        )
    }

    fun decodeSnapshot(obj: JSONObject?): AiAssistantSyncSnapshot {
        if (obj == null) return AiAssistantSyncSnapshot()
        val profiles = buildList {
            val arr = obj.optJSONArray("profiles")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    decodeProfile(arr.optJSONObject(i))?.let { add(it) }
                }
            }
        }
        val messagesMap = LinkedHashMap<String, List<AiAssistantMessage>>()
        val msgsObj = obj.optJSONObject("messagesByAssistant")
        if (msgsObj != null) {
            val keys = msgsObj.keys()
            while (keys.hasNext()) {
                val aid = keys.next()
                val arr = msgsObj.optJSONArray(aid) ?: continue
                val list = buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        decodeMessage(arr.optJSONObject(i))?.takeIf { !it.deleted }?.let { add(it) }
                    }
                }.sortedWith(compareBy<AiAssistantMessage> { it.createdAt }.thenBy { it.id })
                messagesMap[aid] = list
            }
        }
        val tasks = buildList {
            val arr = obj.optJSONArray("briefingTasks")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    decodeBriefingTask(arr.optJSONObject(i))?.let { add(it) }
                }
            }
        }
        return AiAssistantSyncSnapshot(
            revision = obj.optLong("revision", 0L),
            serverTime = obj.optLong("serverTime", 0L),
            profiles = profiles,
            messagesByAssistant = messagesMap,
            briefingTasks = tasks,
        )
    }

    fun decodeSyncEvent(obj: JSONObject?): AiAssistantSyncEvent? {
        if (obj == null) return null
        val revision = obj.optLong("revision", 0L)
        return when (obj.optString("type", "").trim()) {
            "profile" -> decodeProfile(obj.optJSONObject("profile"))?.let {
                AiAssistantSyncEvent.ProfileUpserted(revision, it)
            }
            "message" -> decodeMessage(obj.optJSONObject("message"))?.let {
                AiAssistantSyncEvent.MessageUpserted(
                    revision = revision,
                    assistantId = obj.optString("assistantId", it.assistantId),
                    message = it,
                )
            }
            "messages_deleted" -> {
                val ids = buildList {
                    val arr = obj.optJSONArray("messageIds")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i, "").trim()
                            if (id.isNotEmpty()) add(id)
                        }
                    }
                }
                AiAssistantSyncEvent.MessagesDeleted(
                    revision = revision,
                    assistantId = obj.optString("assistantId", AiAssistantIds.PRIMARY_ASSISTANT_ID),
                    messageIds = ids,
                    clearAll = obj.optBoolean("clearAll", false),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
            "briefing_task" -> decodeBriefingTask(obj.optJSONObject("task"))?.let {
                AiAssistantSyncEvent.BriefingTaskUpserted(revision, it)
            }
            "briefing_task_deleted" -> {
                val tid = obj.optString("taskId", "").trim()
                if (tid.isEmpty()) null
                else AiAssistantSyncEvent.BriefingTaskDeleted(
                    revision = revision,
                    taskId = tid,
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
            else -> null
        }
    }
}
