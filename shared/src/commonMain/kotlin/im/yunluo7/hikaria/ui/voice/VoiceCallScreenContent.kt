// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.voice

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import im.yunluo7.hikaria.model.VoiceAudioRoute
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoiceCallUiState
import im.yunluo7.hikaria.model.formatCallDuration

private val CallDangerRed = Color(0xFFEB5545)
private val CallAcceptGreen = Color(0xFF2BC866)
private val ActiveButtonDarkIcon = Color(0xFF1A222C)

/**
 * Full-screen / standalone-window voice call interface shared across Android and Desktop.
 */
@Composable
fun VoiceCallScreenContent(
    state: VoiceCallUiState,
    onMinimizeToFloating: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleAudioRoute: () -> Unit,
    onSelectInputDevice: ((String) -> Unit)? = null,
    onSelectOutputDevice: ((String) -> Unit)? = null,
    onRefreshDevices: (() -> Unit)? = null,
    onDismissQr: (() -> Unit)? = null,
    avatarSize: Dp = 144.dp,
    topContentPadding: Dp = 16.dp,
    bottomContentPadding: Dp = 36.dp,
    modifier: Modifier = Modifier,
    topBarDragModifier: Modifier = Modifier,
    qrContent: (@Composable (String) -> Unit)? = null,
    avatarContent: @Composable () -> Unit,
) {
    var showDevicePicker by remember { mutableStateOf(false) }
    val hasDeviceList = state.inputDevices.isNotEmpty() || state.outputDevices.isNotEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        VoiceCallBackdrop(
            phase = state.phase,
            signalBars = state.quality.signalBars,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topContentPadding, bottom = bottomContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar with minimize-to-floating pill, status signal bars, and optional device picker trigger.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(topBarDragModifier)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FrostedIconChip(
                    icon = VoiceCallIcons.MinimizeFloating,
                    contentDescription = "最小化为悬浮窗",
                    onClick = onMinimizeToFloating,
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.22f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceSignalBars(bars = state.quality.signalBars)
                    BasicText(
                        text = buildHeaderSubtitle(state),
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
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

            Spacer(modifier = Modifier.weight(0.85f))

            VoiceAvatarWaves(
                phase = state.phase,
                audioLevel = maxOf(state.quality.remoteAudioLevel, if (state.muted) 0f else state.quality.localAudioLevel * 0.65f),
                muted = state.muted,
                avatarSize = avatarSize,
                avatarContent = avatarContent,
            )

            Spacer(modifier = Modifier.height(10.dp))

            BasicText(
                text = state.peerName.ifBlank { state.peerUin.toString() },
                style = TextStyle(
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = if (state.isMediaReady) {
                    formatCallDuration(state.elapsedSeconds)
                } else {
                    state.statusText.ifBlank {
                        if (state.phase == VoiceCallPhase.ACTIVE) "正在建立语音媒体…" else defaultPhaseText(state.phase)
                    }
                },
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "callStatusText",
            ) { label ->
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                )
            }

            if (state.muted && state.phase != VoiceCallPhase.ENDED) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Image(
                        imageVector = VoiceCallIcons.MicOff,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    BasicText(
                        text = "麦克风已静音",
                        style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }

            if (state.loginQrBase64 != null && qrContent != null) {
                Spacer(modifier = Modifier.height(16.dp))
                val qr = state.loginQrBase64
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
            }

            Spacer(modifier = Modifier.weight(1.15f))

            if (state.phase == VoiceCallPhase.RINGING) {
                IncomingActionRow(onReject = onReject, onAccept = onAccept)
            } else {
                ActiveActionRow(
                    state = state,
                    onCycleAudioRoute = onCycleAudioRoute,
                    onToggleMute = onToggleMute,
                    onHangup = onHangup,
                    showRouteButton = !hasDeviceList,
                    onOpenDevices = {
                        if (!showDevicePicker) onRefreshDevices?.invoke()
                        showDevicePicker = !showDevicePicker
                    },
                )
            }
        }

        if (showDevicePicker && hasDeviceList && onSelectInputDevice != null && onSelectOutputDevice != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { showDevicePicker = false },
                contentAlignment = Alignment.BottomCenter,
            ) {
                AudioDevicePickerCard(
                    state = state,
                    onSelectInput = {
                        onSelectInputDevice(it)
                    },
                    onSelectOutput = {
                        onSelectOutputDevice(it)
                    },
                    onClose = { showDevicePicker = false },
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 108.dp),
                )
            }
        }
    }
}

@Composable
private fun IncomingActionRow(
    onReject: () -> Unit,
    onAccept: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "incomingAcceptPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 42.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CallRoundButton(
            icon = VoiceCallIcons.Hangup,
            label = "拒接",
            containerColor = CallDangerRed,
            iconTint = Color.White,
            buttonSize = 68.dp,
            onClick = onReject,
        )

        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .graphicsLayer {
                        val s = 1f + pulse * 0.42f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - pulse) * 0.55f
                    }
                    .clip(CircleShape)
                    .background(CallAcceptGreen),
            )
            CallRoundButton(
                icon = VoiceCallIcons.Phone,
                label = "接听",
                containerColor = CallAcceptGreen,
                iconTint = Color.White,
                buttonSize = 68.dp,
                onClick = onAccept,
            )
        }
    }
}

@Composable
private fun ActiveActionRow(
    state: VoiceCallUiState,
    showRouteButton: Boolean,
    onCycleAudioRoute: () -> Unit,
    onToggleMute: () -> Unit,
    onHangup: () -> Unit,
    onOpenDevices: () -> Unit,
) {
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
        targetValue = if (routeActive) Color.White else Color.White.copy(alpha = 0.20f),
        animationSpec = tween(180),
        label = "routeBg",
    )
    val muteBg by animateColorAsState(
        targetValue = if (state.muted) Color.White else Color.White.copy(alpha = 0.20f),
        animationSpec = tween(180),
        label = "muteBg",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showRouteButton) {
            CallRoundButton(
                icon = routeIcon,
                label = routeLabel,
                containerColor = routeBg,
                iconTint = if (routeActive) ActiveButtonDarkIcon else Color.White,
                buttonSize = 60.dp,
                onClick = onCycleAudioRoute,
            )
        } else {
            CallRoundButton(
                icon = VoiceCallIcons.Devices,
                label = "设备",
                containerColor = Color.White.copy(alpha = 0.20f),
                iconTint = Color.White,
                buttonSize = 60.dp,
                onClick = onOpenDevices,
            )
        }

        CallRoundButton(
            icon = VoiceCallIcons.Hangup,
            label = if (state.phase == VoiceCallPhase.DIALING) "取消" else "挂断",
            containerColor = CallDangerRed,
            iconTint = Color.White,
            buttonSize = 64.dp,
            onClick = onHangup,
        )

        CallRoundButton(
            icon = if (state.muted) VoiceCallIcons.MicOff else VoiceCallIcons.MicOn,
            label = if (state.muted) "取消静音" else "静音",
            containerColor = muteBg,
            iconTint = if (state.muted) ActiveButtonDarkIcon else Color.White,
            buttonSize = 60.dp,
            onClick = onToggleMute,
        )
    }
}

@Composable
internal fun CallRoundButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconTint: Color,
    buttonSize: Dp,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = label,
                colorFilter = ColorFilter.tint(iconTint),
                modifier = Modifier.size(buttonSize * 0.44f),
            )
        }
        BasicText(
            text = label,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun FrostedIconChip(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (active) Color.White else Color.Black.copy(alpha = 0.22f)
    val tint = if (active) ActiveButtonDarkIcon else Color.White
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun AudioDevicePickerCard(
    state: VoiceCallUiState,
    onSelectInput: (String) -> Unit,
    onSelectOutput: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xE6181D26))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "音频设备",
                style = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            )
            Image(
                imageVector = VoiceCallIcons.Close,
                contentDescription = "关闭",
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(3.dp),
            )
        }
        if (state.inputDevices.isNotEmpty()) {
            BasicText(
                text = "麦克风",
                style = TextStyle(color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp),
            )
            state.inputDevices.forEach { device ->
                val selected = device.id == state.selectedInputId
                DeviceRowItem(
                    name = device.name,
                    selected = selected,
                    onClick = { onSelectInput(device.id) },
                )
            }
        }
        if (state.outputDevices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            BasicText(
                text = "扬声器",
                style = TextStyle(color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp),
            )
            state.outputDevices.forEach { device ->
                val selected = device.id == state.selectedOutputId
                DeviceRowItem(
                    name = device.name,
                    selected = selected,
                    onClick = { onSelectOutput(device.id) },
                )
            }
        }
    }
}

@Composable
private fun DeviceRowItem(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White.copy(alpha = 0.20f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = name,
            style = TextStyle(
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(CallAcceptGreen),
            )
        }
    }
}

private fun buildHeaderSubtitle(state: VoiceCallUiState): String {
    val rtt = state.quality.rttMs
    return when {
        state.isMediaReady && rtt != null -> "语音通话 · ${rtt}ms"
        state.isMediaReady -> "语音通话 · 测速中"
        state.phase == VoiceCallPhase.ACTIVE -> "媒体连接中…"
        state.phase == VoiceCallPhase.RINGING -> "收到来电"
        state.phase == VoiceCallPhase.CONNECTING -> "建立连接中"
        state.phase == VoiceCallPhase.DIALING -> "呼叫中"
        else -> "通话已结束"
    }
}

private fun defaultPhaseText(phase: VoiceCallPhase): String = when (phase) {
    VoiceCallPhase.DIALING -> "正在呼叫…"
    VoiceCallPhase.RINGING -> "语音来电"
    VoiceCallPhase.CONNECTING -> "正在接通…"
    VoiceCallPhase.ACTIVE -> "通话中"
    VoiceCallPhase.ENDED -> "通话已结束"
    VoiceCallPhase.IDLE -> ""
}
