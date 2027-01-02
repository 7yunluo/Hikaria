// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.voice

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import im.yunluo7.hikaria.ui.theme.LocalAppFontFamily
import im.yunluo7.hikaria.data.VoiceCallController
import im.yunluo7.hikaria.model.VoiceCallKind
import im.yunluo7.hikaria.model.VoiceCallPhase
import im.yunluo7.hikaria.model.VoicePresentationMode
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.voice.VoiceCallScreenContent
import im.yunluo7.hikaria.ui.voice.VoiceFloatingPill
import im.yunluo7.hikaria.ui.voice.VoiceGroupCallContent
import im.yunluo7.hikaria.ui.voice.VoiceLoginQrCard
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Hosts the Android full-screen call overlay, in-app draggable floating capsule, runtime mic permission request,
 * foreground service synchronization, and one-tap system overlay permission hint.
 */
@Composable
fun AndroidVoiceCallHost(
    controller: VoiceCallController,
    resolveGroupMemberName: (groupCode: Long, uin: Long) -> String? = { _, _ -> null },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by controller.state.collectAsState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var overlayHintDismissed by remember { mutableStateOf(false) }
    var micPermissionRequestInFlight by remember { mutableStateOf(false) }
    var micPermissionRequestedKey by remember { mutableStateOf<String?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micPermissionRequestInFlight = false
        controller.onMicrophonePermissionResult(granted)
        val active = state.phase != VoiceCallPhase.IDLE && state.phase != VoiceCallPhase.ENDED
        if (granted && active) {
            val displayTitle = if (state.callKind == VoiceCallKind.GROUP) {
                "群语音 · ${state.peerName.ifBlank { state.groupCode.toString() }}"
            } else {
                state.peerName.ifBlank { state.peerUin.toString() }
            }
            VoiceCallForegroundService.sync(
                context = context,
                active = true,
                peerName = displayTitle,
                statusText = state.statusText.ifBlank { if (state.callKind == VoiceCallKind.GROUP) "群语音中" else "语音通话" },
                isIncoming = state.phase == VoiceCallPhase.RINGING,
            )
        } else if (!granted && state.phase == VoiceCallPhase.ACTIVE) {
            controller.setMuted(true)
        }
    }

    fun requestMicPermissionIfNeeded() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) return
        val callKey = "${state.callKind}:${state.groupCode}:${state.peerUin}:${state.direction}"
        if (!micPermissionRequestInFlight && micPermissionRequestedKey != callKey) {
            micPermissionRequestInFlight = true
            micPermissionRequestedKey = callKey
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.phase, state.callKind, state.peerName, state.statusText) {
        val active = state.phase != VoiceCallPhase.IDLE && state.phase != VoiceCallPhase.ENDED
        val displayTitle = if (state.callKind == VoiceCallKind.GROUP) {
            "群语音 · ${state.peerName.ifBlank { state.groupCode.toString() }}"
        } else {
            state.peerName.ifBlank { state.peerUin.toString() }
        }
        VoiceCallForegroundService.sync(
            context = context,
            active = active,
            peerName = displayTitle,
            statusText = state.statusText.ifBlank { if (state.callKind == VoiceCallKind.GROUP) "群语音中" else "语音通话" },
            isIncoming = state.phase == VoiceCallPhase.RINGING,
        )
        if (!active) {
            micPermissionRequestedKey = null
            micPermissionRequestInFlight = false
            VoiceSystemFloatingWindow.dismiss()
        }
        if (state.phase == VoiceCallPhase.DIALING || state.phase == VoiceCallPhase.CONNECTING) {
            requestMicPermissionIfNeeded()
        }
    }

    val isVisible = state.phase != VoiceCallPhase.IDLE
    val showFull = isVisible && state.presentationMode == VoicePresentationMode.FULL
    val showFloating = isVisible && state.presentationMode == VoicePresentationMode.FLOATING
    val qrRenderer: @Composable (String) -> Unit = { b64 ->
        val bmp = remember(b64) {
            runCatching {
                val bytes = Base64.decode(b64.substringAfter("base64,"), Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "语音 Sidecar 登录二维码",
                contentScale = ContentScale.Fit,
                filterQuality = if (bmp.width < 320 && bmp.height < 320) FilterQuality.None else FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BasicText(
                text = "二维码解析失败，请点击刷新",
                style = TextStyle(
                    color = Color(0xFFFFB4A9),
                    fontSize = 13.sp,
                    fontFamily = LocalAppFontFamily.current,
                ),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
    val onSaveQr: (String) -> Unit = { b64 ->
        val ok = saveVoiceQrBase64ToGallery(context, b64)
        Toast.makeText(
            context,
            if (ok) "已保存到相册，可打开 QQ 扫一扫选择相册图片" else "保存二维码失败",
            Toast.LENGTH_SHORT,
        ).show()
    }

    if (!isVisible && state.loginQrVisible) {
        Dialog(
            onDismissRequest = { controller.dismissQrOverlay() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                VoiceLoginQrCard(
                    qrBase64 = state.loginQrBase64,
                    isLoading = state.loginQrLoading,
                    errorMessage = state.loginQrError,
                    onRefresh = { controller.requestLoginQr(forceRefresh = true) },
                    onDismiss = { controller.dismissQrOverlay() },
                    onSaveQr = onSaveQr,
                    qrContent = qrRenderer,
                )
            }
        }
    }

    if (showFull) {
        BackHandler {
            controller.minimizeToFloating()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = showFull,
            enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = tween(260)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)),
        ) {
            val sysInsets = WindowInsets.systemBars.asPaddingValues()
            if (state.callKind == VoiceCallKind.GROUP) {
                VoiceGroupCallContent(
                    state = state,
                    onMinimizeToFloating = { controller.minimizeToFloating() },
                    onLeave = { controller.leaveGroupCall() },
                    onToggleMute = { controller.toggleMute() },
                    onCycleAudioRoute = { controller.cycleAudioRoute() },
                    onRefreshQr = { controller.requestLoginQr(forceRefresh = true) },
                    onDismissQr = { controller.dismissQrOverlay() },
                    onSaveQr = onSaveQr,
                    topContentPadding = sysInsets.calculateTopPadding() + 8.dp,
                    bottomContentPadding = sysInsets.calculateBottomPadding() + 28.dp,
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
                    onAccept = {
                        requestMicPermissionIfNeeded()
                        controller.accept()
                    },
                    onReject = { controller.reject() },
                    onHangup = { controller.hangup() },
                    onToggleMute = { controller.toggleMute() },
                    onCycleAudioRoute = { controller.cycleAudioRoute() },
                    onRefreshQr = { controller.requestLoginQr(forceRefresh = true) },
                    onDismissQr = { controller.dismissQrOverlay() },
                    onSaveQr = onSaveQr,
                    topContentPadding = sysInsets.calculateTopPadding() + 8.dp,
                    bottomContentPadding = sysInsets.calculateBottomPadding() + 34.dp,
                    qrContent = qrRenderer,
                ) {
                    ChatAvatar(
                        id = state.peerUin,
                        name = state.peerName.ifBlank { state.peerUin.toString() },
                        isGroup = false,
                        size = 144.dp,
                        avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                    )
                }
            }
        }

        if (showFloating) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val sysInsets = WindowInsets.systemBars.asPaddingValues()
                val marginPx = with(density) { 12.dp.toPx() }
                val pillWidthPx = with(density) { 296.dp.toPx() }
                val pillHeightPx = with(density) { 74.dp.toPx() }
                val topBoundPx = with(density) { (sysInsets.calculateTopPadding() + 12.dp).toPx() }
                val bottomBoundPx = with(density) {
                    (maxHeight - sysInsets.calculateBottomPadding() - 12.dp).toPx() - pillHeightPx
                }.coerceAtLeast(topBoundPx)
                val maxXPx = with(density) { maxWidth.toPx() - pillWidthPx - marginPx }.coerceAtLeast(marginPx)

                val offsetX = remember { Animatable(maxXPx) }
                val offsetY = remember { Animatable(topBoundPx + with(density) { 44.dp.toPx() }) }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                        .pointerInput(maxXPx, topBoundPx, bottomBoundPx) {
                            detectDragGestures(
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(marginPx, maxXPx))
                                        offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(topBoundPx, bottomBoundPx))
                                    }
                                },
                                onDragEnd = {
                                    val mid = offsetX.value + pillWidthPx / 2f
                                    val target = if (mid < (maxXPx + pillWidthPx + marginPx) / 2f) marginPx else maxXPx
                                    scope.launch {
                                        offsetX.animateTo(
                                            target,
                                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                },
                            )
                        },
                ) {
                    VoiceFloatingPill(
                        state = state,
                        onExpand = { controller.expandFromFloating() },
                        onToggleMute = { controller.toggleMute() },
                        onAccept = {
                            requestMicPermissionIfNeeded()
                            controller.accept()
                        },
                        onReject = { controller.reject() },
                        onHangup = { controller.hangup() },
                    ) {
                        val isGroup = state.callKind == VoiceCallKind.GROUP
                        ChatAvatar(
                            id = if (isGroup) -state.groupCode else state.peerUin,
                            name = state.peerName.ifBlank { if (isGroup) state.groupCode.toString() else state.peerUin.toString() },
                            isGroup = isGroup,
                            size = 42.dp,
                            avatarUrl = state.avatarUrl.takeIf { it.isNotEmpty() },
                        )
                    }
                }

                if (!VoiceSystemFloatingWindow.canDrawOverlays(context) && !overlayHintDismissed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = sysInsets.calculateBottomPadding() + 86.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD91A222C))
                            .clickable {
                                overlayHintDismissed = true
                                VoiceSystemFloatingWindow.openOverlayPermissionSettings(context)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        BasicText(
                            text = "开启悬浮窗权限以支持切后台全局悬浮",
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = LocalAppFontFamily.current,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun saveVoiceQrBase64ToGallery(context: Context, base64: String): Boolean = runCatching {
    val bytes = Base64.decode(base64.substringAfter("base64,"), Base64.DEFAULT)
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return false
    var padded: Bitmap? = null
    try {
        val quietMargin = (maxOf(decoded.width, decoded.height) / 10).coerceAtLeast(24)
        padded = Bitmap.createBitmap(
            decoded.width + quietMargin * 2,
            decoded.height + quietMargin * 2,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = AndroidCanvas(padded)
        canvas.drawColor(AndroidColor.WHITE)
        canvas.drawBitmap(decoded, quietMargin.toFloat(), quietMargin.toFloat(), null)
        val fileName = "hikaria_voice_qr_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hikaria")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            padded.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } finally {
        if (padded != null && !padded.isRecycled) padded.recycle()
        if (!decoded.isRecycled) decoded.recycle()
    }
}.getOrDefault(false)
