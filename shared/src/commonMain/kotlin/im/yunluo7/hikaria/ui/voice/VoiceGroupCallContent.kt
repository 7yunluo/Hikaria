// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallUiState
import im.yunluo7.hikaria.model.VoiceGroupParticipant
import im.yunluo7.hikaria.model.formatCallDuration

private val GroupLeaveRed = Color(0xFFEB5545)
private val GroupSpeakEmerald = Color(0xFF17BD86)
private val GroupSpeakTeal = Color(0xFF0EA1A5)
private val GroupMutedBlue = Color(0xFF3976DC)
private val GroupMutedDeep = Color(0xFF2855B8)

/**
 * Full-screen / standalone-window group voice chat room UI shared across Android and Desktop.
 * Supports live participant tiles with speaking pulse rings, mute toggle hero button,
 * device/route selection, and non-destructive local leave.
 */
@Composable
fun VoiceGroupCallContent(
    state: VoiceCallUiState,
    onMinimizeToFloating: () -> Unit,
    onLeave: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onSelectInputDevice: ((String) -> Unit)? = null,
    onSelectOutputDevice: ((String) -> Unit)? = null,
    onRefreshDevices: (() -> Unit)? = null,
    onDismissQr: (() -> Unit)? = null,
    resolveParticipantName: (VoiceGroupParticipant) -> String = { it.name?.takeIf(String::isNotBlank) ?: it.uin.toString() },
    topContentPadding: Dp = 14.dp,
    bottomContentPadding: Dp = 30.dp,
    modifier: Modifier = Modifier,
    topBarDragModifier: Modifier = Modifier,
    qrContent: (@Composable (String) -> Unit)? = null,
    groupAvatarContent: @Composable () -> Unit,
    participantAvatarContent: @Composable (VoiceGroupParticipant) -> Unit,
) {
    var showDevicePicker by remember { mutableStateOf(false) }
    val hasDeviceList = state.inputDevices.isNotEmpty() || state.outputDevices.isNotEmpty()
    val effectiveParticipants = remember(state.participants, state.groupCallStatuses, state.groupCode) {
        val byUin = LinkedHashMap<Long, VoiceGroupParticipant>()
        for (p in state.participants) {
            if (p.uin > 0L) byUin[p.uin] = p
        }
        val previews = state.groupCallStatuses[state.groupCode]?.participantsPreview.orEmpty()
        for (p in previews) {
            if (p.uin > 0L && !byUin.containsKey(p.uin)) {
                byUin[p.uin] = p
            }
        }
        byUin.values.sortedWith(compareByDescending<VoiceGroupParticipant> { it.isSelf }.thenBy { it.uin })
    }
    val participantCount = maxOf(
        effectiveParticipants.size,
        state.groupCallStatuses[state.groupCode]?.memberCount ?: 0,
        if (state.phase == VoiceCallPhase.ACTIVE) 1 else 0,
    )

    val infinite = rememberInfiniteTransition(label = "groupCallRoom")
    val speakPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "speakPulse",
    )

    val glowColor by animateColorAsState(
        targetValue = when {
            state.phase == VoiceCallPhase.ENDED -> Color(0xFFCB4A48)
            state.phase == VoiceCallPhase.ACTIVE && !state.muted -> GroupSpeakEmerald
            else -> GroupMutedBlue
        },
        animationSpec = tween(280),
        label = "groupGlow",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101624), Color(0xFF131B2C), Color(0xFF0E1420)),
                ),
            ),
    ) {
        // Subtle ambient top radial glow matching live state
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(glowColor.copy(alpha = 0.24f), Color.Transparent),
                        radius = 780f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topContentPadding, bottom = bottomContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(topBarDragModifier)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FrostedIconChip(
                    icon = VoiceCallIcons.MinimizeFloating,
                    contentDescription = "最小化为悬浮窗",
                    onClick = onMinimizeToFloating,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        text = state.peerName.ifBlank { state.groupCode.toString() },
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VoiceSignalBars(bars = state.quality.signalBars)
                        val meta = when {
                            state.isMediaReady && state.quality.rttMs != null ->
                                "$participantCount 人参与 · ${formatCallDuration(state.elapsedSeconds)} · ${state.quality.rttMs}ms"
                            state.isMediaReady ->
                                "$participantCount 人参与 · ${formatCallDuration(state.elapsedSeconds)}"
                            state.phase == VoiceCallPhase.ACTIVE ->
                                "$participantCount 人参与 · ${state.statusText.ifBlank { "正在连接语音媒体…" }}"
                            else -> state.statusText.ifBlank { "正在连接群语音…" }
                        }
                        BasicText(
                            text = meta,
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (hasDeviceList && onSelectInputDevice != null && onSelectOutputDevice != null) {
                    FrostedIconChip(
                        icon = VoiceCallIcons.Devices,
                        contentDescription = "音频设备",
                        active = showDevicePicker,
                        onClick = {
                            if (!showDevicePicker) onRefreshDevices?.invoke()
                            showDevicePicker = !showDevicePicker
                        },
                    )
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Participant stage or fallback group wave stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state.loginQrBase64 != null && qrContent != null) {
                    val qr = state.loginQrBase64
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        qrContent(qr)
                        if (onDismissQr != null) {
                            BasicText(
                                text = "关闭",
                                style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .clickable { onDismissQr() }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }
                } else if (effectiveParticipants.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        VoiceAvatarWaves(
                            phase = state.phase,
                            audioLevel = maxOf(
                                state.quality.remoteAudioLevel,
                                if (state.muted) 0f else state.quality.localAudioLevel * 0.65f,
                            ),
                            muted = state.muted,
                            avatarSize = 128.dp,
                            avatarContent = groupAvatarContent,
                        )
                        BasicText(
                            text = if (state.phase == VoiceCallPhase.ACTIVE) {
                                "$participantCount 人正在群语音中"
                            } else {
                                state.statusText.ifBlank { "正在进入群语音…" }
                            },
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        BasicText(
                            text = "退出仅断开你的连接，不会中断其他成员通话",
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.50f),
                                fontSize = 12.sp,
                            ),
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(effectiveParticipants, key = { it.uin }) { participant ->
                            val isSpeaking = if (participant.isSelf) {
                                !state.muted && (participant.speaking || state.quality.localAudioLevel > 0.08f)
                            } else {
                                participant.speaking && !participant.muted
                            }
                            val isMuted = if (participant.isSelf) state.muted || participant.muted else participant.muted
                            ParticipantTile(
                                participant = participant,
                                displayName = resolveParticipantName(participant),
                                speaking = isSpeaking,
                                muted = isMuted,
                                pulse = speakPulse,
                                avatarContent = { participantAvatarContent(participant) },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            BasicText(
                text = "退出群语音仅断开自己，群内其他成员仍会继续通话",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom control dock: Route/Devices | Hero Speak/Mute | Leave
            val routeActive = state.audioRoute == VoiceAudioRoute.SPEAKER || state.audioRoute == VoiceAudioRoute.BLUETOOTH
            val routeIcon = when (state.audioRoute) {
                VoiceAudioRoute.BLUETOOTH -> VoiceCallIcons.Bluetooth
                VoiceAudioRoute.SPEAKER -> VoiceCallIcons.SpeakerOn
                else -> VoiceCallIcons.SpeakerOff
            }
            val routeLabel = when (state.audioRoute) {
                VoiceAudioRoute.BLUETOOTH -> "蓝牙"
                VoiceAudioRoute.SPEAKER -> "扬声器"
                VoiceAudioRoute.WIRED_HEADSET -> "耳机"
                VoiceAudioRoute.EARPIECE -> "听筒"
                VoiceAudioRoute.DEFAULT -> "音频"
            }
            val routeBg by animateColorAsState(
                targetValue = if (routeActive) Color.White else Color.White.copy(alpha = 0.14f),
                animationSpec = tween(180),
                label = "groupRouteBg",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hasDeviceList) {
                    CallRoundButton(
                        icon = routeIcon,
                        label = routeLabel,
                        containerColor = routeBg,
                        iconTint = if (routeActive) Color(0xFF1A222C) else Color.White,
                        buttonSize = 56.dp,
                        onClick = onCycleAudioRoute,
                    )
                } else {
                    CallRoundButton(
                        icon = VoiceCallIcons.Devices,
                        label = "设备",
                        containerColor = Color.White.copy(alpha = 0.14f),
                        iconTint = Color.White,
                        buttonSize = 56.dp,
                        onClick = {
                            if (!showDevicePicker) onRefreshDevices?.invoke()
                            showDevicePicker = !showDevicePicker
                        },
                    )
                }

                // Hero speak / mute button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!state.muted && state.phase == VoiceCallPhase.ACTIVE) {
                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .graphicsLayer {
                                        val s = 1f + speakPulse * 0.34f + state.quality.localAudioLevel * 0.18f
                                        scaleX = s
                                        scaleY = s
                                        alpha = (1f - speakPulse) * 0.45f
                                    }
                                    .clip(CircleShape)
                                    .background(GroupSpeakEmerald),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (state.muted) listOf(GroupMutedBlue, GroupMutedDeep)
                                        else listOf(GroupSpeakEmerald, GroupSpeakTeal),
                                    ),
                                )
                                .border(1.2.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                                .clickable(onClick = onToggleMute),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                imageVector = if (state.muted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
                                contentDescription = if (state.muted) "点击发言" else "静音",
                                colorFilter = ColorFilter.tint(Color.White),
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    BasicText(
                        text = if (state.muted) "已静音 · 点击发言" else "正在发言",
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }

                CallRoundButton(
                    icon = VoiceCallIcons.Leave,
                    label = "退出",
                    containerColor = GroupLeaveRed,
                    iconTint = Color.White,
                    buttonSize = 56.dp,
                    onClick = onLeave,
                )
            }
        }

        if (showDevicePicker && hasDeviceList && onSelectInputDevice != null && onSelectOutputDevice != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { showDevicePicker = false },
                contentAlignment = Alignment.BottomCenter,
            ) {
                AudioDevicePickerCard(
                    state = state,
                    onSelectInput = onSelectInputDevice,
                    onSelectOutput = onSelectOutputDevice,
                    onClose = { showDevicePicker = false },
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 120.dp),
                )
            }
        }
    }
}

@Composable
private fun ParticipantTile(
    participant: VoiceGroupParticipant,
    displayName: String,
    speaking: Boolean,
    muted: Boolean,
    pulse: Float,
    avatarContent: @Composable () -> Unit,
) {
    val ringColor by animateColorAsState(
        targetValue = if (speaking) GroupSpeakEmerald else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(180),
        label = "participantRing",
    )

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = if (speaking) 0.10f else 0.05f))
            .border(
                width = if (speaking) 1.5.dp else 0.75.dp,
                color = ringColor,
                shape = RoundedCornerShape(18.dp),
            )
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(66.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (speaking) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .graphicsLayer {
                            val s = 1f + pulse * 0.22f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - pulse) * 0.55f
                        }
                        .clip(CircleShape)
                        .background(GroupSpeakEmerald),
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (speaking) 2.dp else 1.dp,
                        color = if (speaking) GroupSpeakEmerald else Color.White.copy(alpha = 0.24f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                avatarContent()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (muted) Color(0xFF394256) else GroupSpeakEmerald)
                    .border(1.5.dp, Color(0xFF131B2C), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = if (muted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
                    contentDescription = if (muted) "已静音" else "发言中",
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        BasicText(
            text = if (participant.isSelf) "$displayName (我)" else displayName,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 12.sp,
                fontWeight = if (speaking) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
