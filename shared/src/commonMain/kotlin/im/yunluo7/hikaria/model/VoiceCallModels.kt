// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.model

import org.json.JSONArray
import org.json.JSONObject

enum class VoiceCallPhase {
    IDLE,
    DIALING,
    RINGING,
    CONNECTING,
    ACTIVE,
    ENDED;

    companion object {
        fun fromWire(value: String?): VoiceCallPhase = when (value?.lowercase()) {
            "dialing" -> DIALING
            "ringing" -> RINGING
            "connecting" -> CONNECTING
            "active" -> ACTIVE
            "ended" -> ENDED
            else -> IDLE
        }
    }
}

enum class VoiceCallDirection {
    OUTGOING,
    INCOMING,
}

enum class VoiceCallKind {
    C2C,
    GROUP;

    companion object {
        fun fromWire(value: String?): VoiceCallKind = when (value?.lowercase()) {
            "group" -> GROUP
            else -> C2C
        }
    }
}

data class VoiceGroupParticipant(
    val uin: Long,
    val uid: String? = null,
    val name: String? = null,
    val muted: Boolean = false,
    val speaking: Boolean = false,
    val isSelf: Boolean = false,
)

data class VoiceGroupCallStatus(
    val groupCode: Long,
    val active: Boolean,
    val memberCount: Int,
    val mediaType: String = "audio",
    val participantsPreview: List<VoiceGroupParticipant> = emptyList(),
    val updatedAt: Long = 0L,
)

data class VoiceParticipantsEvent(
    val callId: String,
    val groupCode: Long,
    val participants: List<VoiceGroupParticipant>,
)

enum class VoiceAudioRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET,
    DEFAULT,
}

enum class VoicePresentationMode {
    HIDDEN,
    FULL,
    FLOATING,
}

data class VoiceIceServer(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

data class VoiceAudioDevice(
    val id: String,
    val name: String,
    val isDefault: Boolean = false,
)

data class VoiceSidecarStatus(
    val enabled: Boolean = false,
    val connected: Boolean = false,
    val ntqqLoggedIn: Boolean = false,
    val selfUin: Long? = null,
    val callState: VoiceCallPhase = VoiceCallPhase.IDLE,
    val muted: Boolean = false,
    val ownerSocketId: String? = null,
    val groupCallStatuses: List<VoiceGroupCallStatus> = emptyList(),
)

data class VoiceIncomingCall(
    val callId: String,
    val peerUin: Long,
    val peerName: String? = null,
    val timestamp: Long = 0L,
)

data class VoiceStateEvent(
    val callId: String,
    val peerUin: Long,
    val peerName: String? = null,
    val state: VoiceCallPhase,
    val reason: String? = null,
    val ownerSocketId: String? = null,
    val handledElsewhere: Boolean = false,
    val callKind: VoiceCallKind = VoiceCallKind.C2C,
    val groupCode: Long = 0L,
    val groupName: String? = null,
)

data class VoiceSignalMessage(
    val callId: String,
    val type: String,
    val sdp: String? = null,
    val candidate: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val iceConnectionState: String? = null,
    val connectionState: String? = null,
    val error: String? = null,
)

data class VoiceCallQuality(
    val signalBars: Int = 1,
    val rttMs: Int? = null,
    val iceState: String = "new",
    val remoteAudioLevel: Float = 0f,
    val localAudioLevel: Float = 0f,
    val txPackets: Long = 0L,
    val rxPackets: Long = 0L,
) {
    val isMediaConnected: Boolean
        get() = iceState == "connected" || iceState == "completed"
}

data class VoiceCallUiState(
    val phase: VoiceCallPhase = VoiceCallPhase.IDLE,
    val callKind: VoiceCallKind = VoiceCallKind.C2C,
    val direction: VoiceCallDirection = VoiceCallDirection.OUTGOING,
    val callId: String = "",
    val peerUin: Long = 0L,
    val groupCode: Long = 0L,
    val peerName: String = "",
    val avatarUrl: String = "",
    val connectedAtMs: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val muted: Boolean = false,
    val audioRoute: VoiceAudioRoute = VoiceAudioRoute.DEFAULT,
    val availableRoutes: List<VoiceAudioRoute> = emptyList(),
    val inputDevices: List<VoiceAudioDevice> = emptyList(),
    val outputDevices: List<VoiceAudioDevice> = emptyList(),
    val selectedInputId: String? = null,
    val selectedOutputId: String? = null,
    val presentationMode: VoicePresentationMode = VoicePresentationMode.HIDDEN,
    val quality: VoiceCallQuality = VoiceCallQuality(),
    val statusText: String = "",
    val errorMessage: String? = null,
    val sidecarStatus: VoiceSidecarStatus = VoiceSidecarStatus(),
    val loginQrBase64: String? = null,
    val loginQrVisible: Boolean = false,
    val loginQrLoading: Boolean = false,
    val loginQrError: String? = null,
    val participants: List<VoiceGroupParticipant> = emptyList(),
    val groupCallStatuses: Map<Long, VoiceGroupCallStatus> = emptyMap(),
) {
    val isMediaReady: Boolean
        get() = phase == VoiceCallPhase.ACTIVE && quality.isMediaConnected && connectedAtMs > 0L
}

fun formatCallDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hrs > 0L) {
        "${hrs}:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    }
}

object VoiceCallJsonCodec {
    fun parseParticipants(array: JSONArray?): List<VoiceGroupParticipant> {
        if (array == null) return emptyList()
        val out = ArrayList<VoiceGroupParticipant>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val uin = obj.optLong("uin", 0L)
            if (uin <= 0L) continue
            out.add(
                VoiceGroupParticipant(
                    uin = uin,
                    uid = obj.optString("uid", "").takeIf { it.isNotEmpty() },
                    name = obj.optString("name", "").takeIf { it.isNotEmpty() },
                    muted = obj.optBoolean("muted", false),
                    speaking = obj.optBoolean("speaking", false),
                    isSelf = obj.optBoolean("isSelf", false),
                ),
            )
        }
        return out
    }

    fun parseGroupCallStatus(obj: JSONObject?): VoiceGroupCallStatus? {
        if (obj == null) return null
        val groupCode = obj.optLong("groupCode", 0L)
        if (groupCode <= 0L) return null
        val memberCount = obj.optInt("memberCount", 0).coerceAtLeast(0)
        val active = obj.optBoolean("active", memberCount > 0) && memberCount > 0
        return VoiceGroupCallStatus(
            groupCode = groupCode,
            active = active,
            memberCount = if (active) memberCount else 0,
            mediaType = obj.optString("mediaType", "audio").ifBlank { "audio" },
            participantsPreview = if (active) parseParticipants(obj.optJSONArray("participantsPreview")) else emptyList(),
            updatedAt = obj.optLong("updatedAt", 0L),
        )
    }

    fun parseGroupCallStatuses(array: JSONArray?): List<VoiceGroupCallStatus> {
        if (array == null) return emptyList()
        val out = ArrayList<VoiceGroupCallStatus>(array.length())
        for (i in 0 until array.length()) {
            val parsed = parseGroupCallStatus(array.optJSONObject(i)) ?: continue
            if (parsed.active && parsed.memberCount > 0) {
                out.add(parsed)
            }
        }
        return out
    }

    fun parseParticipantsEvent(obj: JSONObject?): VoiceParticipantsEvent? {
        if (obj == null) return null
        val groupCode = obj.optLong("groupCode", 0L)
        return VoiceParticipantsEvent(
            callId = obj.optString("callId", ""),
            groupCode = groupCode,
            participants = parseParticipants(obj.optJSONArray("participants")),
        )
    }

    fun parseStatus(obj: JSONObject?): VoiceSidecarStatus {
        if (obj == null) return VoiceSidecarStatus()
        val uin = if (obj.has("selfUin") && !obj.isNull("selfUin")) obj.optLong("selfUin", 0L).takeIf { it > 0L } else null
        return VoiceSidecarStatus(
            enabled = obj.optBoolean("enabled", false),
            connected = obj.optBoolean("connected", false),
            ntqqLoggedIn = obj.optBoolean("ntqqLoggedIn", false),
            selfUin = uin,
            callState = VoiceCallPhase.fromWire(obj.optString("callState", "idle")),
            muted = obj.optBoolean("muted", false),
            ownerSocketId = obj.optString("ownerSocketId", "").takeIf { it.isNotEmpty() },
            groupCallStatuses = parseGroupCallStatuses(obj.optJSONArray("groupCallStatuses")),
        )
    }

    fun parseIncoming(obj: JSONObject?): VoiceIncomingCall? {
        if (obj == null) return null
        val peerUin = obj.optLong("peerUin", 0L)
        if (peerUin <= 0L) return null
        return VoiceIncomingCall(
            callId = obj.optString("callId", ""),
            peerUin = peerUin,
            peerName = obj.optString("peerName", "").takeIf { it.isNotEmpty() },
            timestamp = obj.optLong("timestamp", 0L),
        )
    }

    fun parseStateEvent(obj: JSONObject?, selfSocketId: String? = null): VoiceStateEvent? {
        if (obj == null) return null
        val owner = obj.optString("ownerSocketId", "").takeIf { it.isNotEmpty() }
        val state = VoiceCallPhase.fromWire(obj.optString("state", "idle"))
        val handledElsewhere = owner != null &&
            selfSocketId != null &&
            owner != selfSocketId &&
            (state == VoiceCallPhase.CONNECTING || state == VoiceCallPhase.ACTIVE || state == VoiceCallPhase.ENDED)
        return VoiceStateEvent(
            callId = obj.optString("callId", ""),
            peerUin = obj.optLong("peerUin", 0L),
            peerName = obj.optString("peerName", "").takeIf { it.isNotEmpty() },
            state = state,
            reason = obj.optString("reason", "").takeIf { it.isNotEmpty() },
            ownerSocketId = owner,
            handledElsewhere = handledElsewhere,
            callKind = VoiceCallKind.fromWire(obj.optString("callType", "c2c")),
            groupCode = obj.optLong("groupCode", 0L),
            groupName = obj.optString("groupName", "").takeIf { it.isNotEmpty() },
        )
    }

    fun parseIceServers(array: JSONArray?): List<VoiceIceServer> {
        if (array == null) return emptyList()
        val result = ArrayList<VoiceIceServer>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val urls = ArrayList<String>()
            val rawUrls = item.opt("urls")
            when (rawUrls) {
                is String -> if (rawUrls.isNotBlank()) urls.add(rawUrls.trim())
                is JSONArray -> {
                    for (j in 0 until rawUrls.length()) {
                        val u = rawUrls.optString(j, "").trim()
                        if (u.isNotEmpty()) urls.add(u)
                    }
                }
            }
            if (urls.isNotEmpty()) {
                result.add(
                    VoiceIceServer(
                        urls = urls,
                        username = item.optString("username", "").takeIf { it.isNotEmpty() },
                        credential = item.optString("credential", "").takeIf { it.isNotEmpty() },
                    ),
                )
            }
        }
        return result
    }

    fun parseSignal(obj: JSONObject?): VoiceSignalMessage? {
        if (obj == null) return null
        val type = obj.optString("type", "")
        if (type.isEmpty()) return null
        val candObj = obj.optJSONObject("candidate")
        return VoiceSignalMessage(
            callId = obj.optString("callId", ""),
            type = type,
            sdp = obj.optString("sdp", "").takeIf { it.isNotEmpty() },
            candidate = candObj?.optString("candidate", "")?.takeIf { it.isNotEmpty() }
                ?: obj.optString("candidate", "").takeIf { it.isNotEmpty() },
            sdpMid = candObj?.optString("sdpMid", "")?.takeIf { it.isNotEmpty() },
            sdpMLineIndex = if (candObj != null && candObj.has("sdpMLineIndex") && !candObj.isNull("sdpMLineIndex")) {
                candObj.optInt("sdpMLineIndex", 0)
            } else {
                null
            },
            iceConnectionState = obj.optString("iceConnectionState", "").takeIf { it.isNotEmpty() },
            connectionState = obj.optString("connectionState", "").takeIf { it.isNotEmpty() },
            error = obj.optString("error", "").takeIf { it.isNotEmpty() },
        )
    }

    fun encodeSignal(signal: VoiceSignalMessage): JSONObject = JSONObject().apply {
        put("callId", signal.callId)
        put("type", signal.type)
        if (!signal.sdp.isNullOrEmpty()) {
            put("sdp", signal.sdp)
        }
        if (!signal.candidate.isNullOrEmpty()) {
            put(
                "candidate",
                JSONObject().apply {
                    put("candidate", signal.candidate)
                    if (signal.sdpMid != null) put("sdpMid", signal.sdpMid)
                    if (signal.sdpMLineIndex != null) put("sdpMLineIndex", signal.sdpMLineIndex)
                },
            )
        }
    }
}
