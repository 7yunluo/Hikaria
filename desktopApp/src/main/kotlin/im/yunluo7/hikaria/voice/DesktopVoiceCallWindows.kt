// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoicePresentationMode
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.voice.VoiceCallScreenContent
import im.yunluo7.hikaria.ui.voice.VoiceFloatingPill
import im.yunluo7.hikaria.ui.voice.VoiceGroupCallContent
import im.yunluo7.hikaria.ui.voice.VoiceLoginQrCard
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import org.jetbrains.skia.Image as SkiaImage

private val StandaloneCallShape = RoundedCornerShape(22.dp)

/**
 * Hosts Desktop standalone call window and always-on-top transparent draggable mini floating capsule window.
 */
@Composable
fun ApplicationScope.DesktopVoiceCallWindows(
    controller: VoiceCallController,
    resolveGroupMemberName: (groupCode: Long, uin: Long) -> String? = { _, _ -> null },
) {
    val state by controller.state.collectAsState()
    val qrRenderer: @Composable (String) -> Unit = { b64 ->
        val bitmap = remember(b64) {
            runCatching {
                val raw = Base64.getDecoder().decode(b64.substringAfter("base64,"))
                SkiaImage.makeFromEncoded(raw).use { it.toComposeImageBitmap() }
            }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "语音 Sidecar 登录二维码",
                contentScale = ContentScale.Fit,
                filterQuality = if (bitmap.width < 320 && bitmap.height < 320) FilterQuality.None else FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BasicText(
                text = "二维码解析失败，请点击刷新",
                style = TextStyle(color = Color(0xFFFFB4A9), fontSize = 13.sp),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
    val onSaveQr: (String) -> Unit = { b64 ->
        runCatching {
            val raw = Base64.getDecoder().decode(b64.substringAfter("base64,"))
            val paddedBytes = runCatching {
                val decoded = ImageIO.read(ByteArrayInputStream(raw)) ?: return@runCatching raw
                val margin = (maxOf(decoded.width, decoded.height) / 10).coerceAtLeast(24)
                val outImg = BufferedImage(
                    decoded.width + margin * 2,
                    decoded.height + margin * 2,
                    BufferedImage.TYPE_INT_ARGB,
                )
                val g = outImg.createGraphics()
                g.color = java.awt.Color.WHITE
                g.fillRect(0, 0, outImg.width, outImg.height)
                g.drawImage(decoded, margin, margin, null)
                g.dispose()
                ByteArrayOutputStream().use { baos ->
                    ImageIO.write(outImg, "png", baos)
                    baos.toByteArray()
                }
            }.getOrDefault(raw)
            DesktopPlatform.saveBytesToFile("hikaria_voice_qr_${System.currentTimeMillis()}.png", paddedBytes)
        }
    }

    if (state.phase == VoiceCallPhase.IDLE) {
        if (state.loginQrVisible) {
            val qrWindowState = rememberWindowState(
                size = DpSize(width = 420.dp, height = 516.dp),
                position = WindowPosition(Alignment.Center),
            )
            Window(
                onCloseRequest = { controller.dismissQrOverlay() },
                state = qrWindowState,
                undecorated = true,
                transparent = true,
                resizable = false,
                alwaysOnTop = true,
                title = "语音 Sidecar 登录",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    WindowDraggableArea {
                        VoiceLoginQrCard(
                            qrBase64 = state.loginQrBase64,
                            isLoading = state.loginQrLoading,
                            errorMessage = state.loginQrError,
                            onRefresh = { controller.requestLoginQr(forceRefresh = true) },
                            onDismiss = { controller.dismissQrOverlay() },
                            onSaveQr = onSaveQr,
                            qrContent = qrRenderer,
                            modifier = Modifier.shadow(16.dp, RoundedCornerShape(22.dp)),
                        )
                    }
                }
            }
        }
        return
    }

    val isGroup = state.callKind == VoiceCallKind.GROUP
    val fullWindowState = rememberWindowState(
        size = if (isGroup) DpSize(width = 436.dp, height = 624.dp) else DpSize(width = 396.dp, height = 604.dp),
        position = WindowPosition(Alignment.Center),
    )
    val floatingWindowState = rememberWindowState(
        size = DpSize(width = 320.dp, height = 98.dp),
        position = WindowPosition(Alignment.TopEnd),
    )

    if (state.presentationMode == VoicePresentationMode.FULL) {
        Window(
            onCloseRequest = { controller.minimizeToFloating() },
            state = fullWindowState,
            undecorated = true,
            transparent = true,
            resizable = false,
            title = if (isGroup) "Hikaria 群语音通话" else "Hikaria 语音通话",
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .shadow(18.dp, StandaloneCallShape)
                    .clip(StandaloneCallShape)
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.36f),
                                Color.White.copy(alpha = 0.10f),
                            ),
                        ),
                        shape = StandaloneCallShape,
                    ),
            ) {
                WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
                    if (isGroup) {
                        VoiceGroupCallContent(
                            state = state,
                            onMinimizeToFloating = { controller.minimizeToFloating() },
                            onLeave = { controller.leaveGroupCall() },
                            onToggleMute = { controller.toggleMute() },
                            onCycleAudioRoute = { controller.cycleAudioRoute() },
                            onSelectInputDevice = { controller.selectInputDevice(it) },
                            onSelectOutputDevice = { controller.selectOutputDevice(it) },
                            onRefreshDevices = { controller.refreshAudioDevices() },
                            onRefreshQr = { controller.requestLoginQr(forceRefresh = true) },
                            onDismissQr = { controller.dismissQrOverlay() },
                            onSaveQr = onSaveQr,
                            topContentPadding = 12.dp,
                            bottomContentPadding = 26.dp,
                            qrContent = qrRenderer,
                            groupAvatarContent = {
                                ChatAvatar(
                                    id = -state.groupCode,
                                    name = state.peerName.ifBlank { state.groupCode.toString() },
                                    isGroup = true,
                                    size = 128.dp,
                                    avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                                )
                            },
                            participantAvatarContent = { participant ->
                                val resolvedName = resolveGroupMemberName(state.groupCode, participant.uin)
                                    ?.takeIf(String::isNotBlank)
                                    ?: participant.name?.takeIf(String::isNotBlank)
                                    ?: participant.uin.toString()
                                ChatAvatar(
                                    id = participant.uin,
                                    name = resolvedName,
                                    isGroup = false,
                                    size = 56.dp,
                                    avatarUrl = buildQqAvatarUrl(participant.uin),
                                )
                            },
                            resolveParticipantName = { participant ->
                                resolveGroupMemberName(state.groupCode, participant.uin)
                                    ?.takeIf(String::isNotBlank)
                                    ?: participant.name?.takeIf(String::isNotBlank)
                                    ?: participant.uin.toString()
                            },
                        )
                    } else {
                        VoiceCallScreenContent(
                            state = state,
                            onMinimizeToFloating = { controller.minimizeToFloating() },
                            onAccept = { controller.accept() },
                            onReject = { controller.reject() },
                            onHangup = { controller.hangup() },
                            onToggleMute = { controller.toggleMute() },
                            onCycleAudioRoute = { controller.cycleAudioRoute() },
                            onSelectInputDevice = { controller.selectInputDevice(it) },
                            onSelectOutputDevice = { controller.selectOutputDevice(it) },
                            onRefreshDevices = { controller.refreshAudioDevices() },
                            onRefreshQr = { controller.requestLoginQr(forceRefresh = true) },
                            onDismissQr = { controller.dismissQrOverlay() },
                            onSaveQr = onSaveQr,
                            avatarSize = 152.dp,
                            topContentPadding = 12.dp,
                            bottomContentPadding = 32.dp,
                            qrContent = qrRenderer,
                        ) {
                            ChatAvatar(
                                id = state.peerUin,
                                name = state.peerName.ifBlank { state.peerUin.toString() },
                                isGroup = false,
                                size = 152.dp,
                                avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.presentationMode == VoicePresentationMode.FLOATING) {
        Window(
            onCloseRequest = { controller.expandFromFloating() },
            state = floatingWindowState,
            undecorated = true,
            transparent = true,
            alwaysOnTop = true,
            resizable = false,
            focusable = true,
            title = "Hikaria 通话悬浮窗",
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                WindowDraggableArea {
                    VoiceFloatingPill(
                        state = state,
                        onExpand = { controller.expandFromFloating() },
                        onToggleMute = { controller.toggleMute() },
                        onAccept = { controller.accept() },
                        onReject = { controller.reject() },
                        onHangup = { controller.hangup() },
                    ) {
                        ChatAvatar(
                            id = if (isGroup) -state.groupCode else state.peerUin,
                            name = state.peerName.ifBlank { if (isGroup) state.groupCode.toString() else state.peerUin.toString() },
                            isGroup = isGroup,
                            size = 42.dp,
                            avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                        )
                    }
                }
            }
        }
    }
}
