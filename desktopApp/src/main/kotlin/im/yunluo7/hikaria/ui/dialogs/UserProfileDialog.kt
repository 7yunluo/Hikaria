// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.model.GroupMember
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.SenderBadge
import im.yunluo7.hikaria.model.SenderBadgeKind
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.buildQqAvatarUrl
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.platform.DesktopPlatform
import im.yunluo7.hikaria.protocol.GroupManagementPolicy
import im.yunluo7.hikaria.protocol.GroupRoleRank
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.DesktopCompactTextField
import im.yunluo7.hikaria.ui.components.DesktopVerticalScrollbarOverlay
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.LocalLiuliPalette
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import im.yunluo7.hikaria.ui.voice.VoiceCallIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

internal fun shouldShowDesktopUserProfileSendMessage(
    isSelf: Boolean,
    isAlreadyInPrivateChat: Boolean,
): Boolean = !isSelf && !isAlreadyInPrivateChat

private val DesktopProfileMessageIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DesktopProfileMessage",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 4f)
            lineTo(20f, 4f)
            quadTo(22f, 4f, 22f, 6f)
            lineTo(22f, 16f)
            quadTo(22f, 18f, 20f, 18f)
            lineTo(8.5f, 18f)
            lineTo(4f, 21.5f)
            lineTo(4f, 18f)
            quadTo(2f, 18f, 2f, 16f)
            lineTo(2f, 6f)
            quadTo(2f, 4f, 4f, 4f)
            close()
        }
    }.build()
}

private val DesktopProfileAtIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DesktopProfileAt",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(16f, 8f)
            verticalLineTo(13.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = false, 21f, 13.5f)
            verticalLineTo(12f)
            arcTo(9f, 9f, 0f, isMoreThanHalf = true, isPositiveArc = false, 16f, 20.06f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(16f, 12f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 8f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16f, 12f)
            close()
        }
    }.build()
}

private val DesktopProfilePokeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DesktopProfilePoke",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2.5f)
            lineTo(14.3f, 8.7f)
            lineTo(20.5f, 11f)
            lineTo(14.3f, 13.3f)
            lineTo(12f, 19.5f)
            lineTo(9.7f, 13.3f)
            lineTo(3.5f, 11f)
            lineTo(9.7f, 8.7f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 15.5f)
            lineTo(19.9f, 17.6f)
            lineTo(22f, 18.5f)
            lineTo(19.9f, 19.4f)
            lineTo(19f, 21.5f)
            lineTo(18.1f, 19.4f)
            lineTo(16f, 18.5f)
            lineTo(18.1f, 17.6f)
            close()
        }
    }.build()
}

private val DesktopProfileEditIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DesktopProfileEdit",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 17.25f)
            verticalLineTo(21f)
            horizontalLineTo(6.75f)
            lineTo(17.81f, 9.94f)
            lineTo(14.06f, 6.19f)
            lineTo(3f, 17.25f)
            close()
            moveTo(20.71f, 7.04f)
            curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f)
            curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f)
            lineTo(18.88f, 8.87f)
            lineTo(20.71f, 7.04f)
            close()
        }
    }.build()
}

internal data class DesktopProfileTileAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

internal fun buildDesktopUserProfileTileActions(
    isSelf: Boolean,
    hasSelfAccount: Boolean,
    hasSourceGroup: Boolean,
    isAlreadyInPrivateChat: Boolean,
    canEditRemark: Boolean,
    canOpenQzone: Boolean,
    canVoiceCall: Boolean = false,
    hasMentionInGroup: Boolean,
    hasViewGroupMessages: Boolean,
    onEditSelfProfile: () -> Unit,
    onStartPrivateChat: () -> Unit,
    onMentionInGroup: () -> Unit,
    onPoke: () -> Unit,
    onViewGroupMessages: () -> Unit,
    onEditRemark: () -> Unit,
    onOpenQzone: () -> Unit,
    onVoiceCall: () -> Unit = {},
    onCopyQq: () -> Unit,
): List<DesktopProfileTileAction> = buildList {
    if (isSelf) {
        if (hasSelfAccount) {
            add(
                DesktopProfileTileAction(
                    label = "编辑资料",
                    icon = DesktopProfileEditIcon,
                    onClick = onEditSelfProfile,
                ),
            )
        }
        if (hasSourceGroup) {
            add(
                DesktopProfileTileAction(
                    label = "拍一拍",
                    icon = DesktopProfilePokeIcon,
                    onClick = onPoke,
                ),
            )
        } else if (!isAlreadyInPrivateChat) {
            add(
                DesktopProfileTileAction(
                    label = "消息",
                    icon = DesktopProfileMessageIcon,
                    onClick = onStartPrivateChat,
                ),
            )
        }
        if (hasViewGroupMessages) {
            add(
                DesktopProfileTileAction(
                    label = "只看我发言",
                    icon = MiuixIcons.Messages,
                    onClick = onViewGroupMessages,
                ),
            )
        }
        if (canOpenQzone) {
            add(
                DesktopProfileTileAction(
                    label = "QQ 空间",
                    icon = MiuixIcons.Info,
                    onClick = onOpenQzone,
                ),
            )
        } else {
            add(
                DesktopProfileTileAction(
                    label = "复制QQ",
                    icon = MiuixIcons.Copy,
                    onClick = onCopyQq,
                ),
            )
        }
    } else if (hasSourceGroup) {
        add(
            DesktopProfileTileAction(
                label = "消息",
                icon = DesktopProfileMessageIcon,
                onClick = onStartPrivateChat,
            ),
        )
        if (hasMentionInGroup) {
            add(
                DesktopProfileTileAction(
                    label = "@TA",
                    icon = DesktopProfileAtIcon,
                    onClick = onMentionInGroup,
                ),
            )
        }
        add(
            DesktopProfileTileAction(
                label = "拍一拍",
                icon = DesktopProfilePokeIcon,
                onClick = onPoke,
            ),
        )
        if (hasViewGroupMessages) {
            add(
                DesktopProfileTileAction(
                    label = "只看他发言",
                    icon = MiuixIcons.Messages,
                    onClick = onViewGroupMessages,
                ),
            )
        }
    } else {
        if (!isAlreadyInPrivateChat) {
            add(
                DesktopProfileTileAction(
                    label = "消息",
                    icon = DesktopProfileMessageIcon,
                    onClick = onStartPrivateChat,
                ),
            )
        }
        add(
            DesktopProfileTileAction(
                label = "拍一拍",
                icon = DesktopProfilePokeIcon,
                onClick = onPoke,
            ),
        )
        if (canEditRemark) {
            add(
                DesktopProfileTileAction(
                    label = "备注",
                    icon = DesktopProfileEditIcon,
                    onClick = onEditRemark,
                ),
            )
        }
        if (canOpenQzone) {
            add(
                DesktopProfileTileAction(
                    label = "QQ 空间",
                    icon = MiuixIcons.Info,
                    onClick = onOpenQzone,
                ),
            )
        }
        if (canVoiceCall) {
            add(
                DesktopProfileTileAction(
                    label = "语音通话",
                    icon = VoiceCallIcons.Phone,
                    onClick = onVoiceCall,
                ),
            )
        }
        if (size < 3) {
            add(
                DesktopProfileTileAction(
                    label = "复制QQ",
                    icon = MiuixIcons.Copy,
                    onClick = onCopyQq,
                ),
            )
        }
    }
}.take(4)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserProfileDialog(
    target: UserProfileTarget,
    store: AppStore,
    isAlreadyInPrivateChat: Boolean = false,
    onStartPrivateChat: (userId: Long, displayName: String) -> Unit,
    onMentionInGroup: ((userId: Long, displayName: String) -> Unit)? = null,
    onViewGroupMessages: ((userId: Long, displayName: String) -> Unit)? = null,
    onManageGroupMember: ((roomId: Long, member: GroupMember) -> Unit)? = null,
    onOpenImageViewer: (urls: List<String>, initialIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val liuli = LocalLiuliPalette.current
    val chatColors = LocalChatColors.current
    val parentDensity = LocalDensity.current
    val scope = rememberCoroutineScope()

    var profile by remember(target.userId, target.sourceGroupId) {
        mutableStateOf(store.buildInitialUserProfile(target))
    }
    var showRemarkEditor by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showSelfEditor by remember { mutableStateOf(false) }
    var selfNickInput by remember { mutableStateOf("") }
    var selfSigInput by remember { mutableStateOf("") }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showDeleteFriendDialog by remember { mutableStateOf(false) }

    LaunchedEffect(target.userId, target.sourceGroupId, store.isBridgeConnected) {
        profile = store.loadUserProfileDetail(target)
        if (profile.isSelf && store.selfProfile == null && store.isBridgeConnected) {
            store.loadSelfProfile()
        }
    }

    val existingPrivateRoom = store.rooms.firstOrNull { !it.isGroup && it.roomId == profile.userId }
    val canEditRemark = !profile.isSelf && (profile.isFriend || existingPrivateRoom != null)
    val badge = remember(profile.sourceGroupId, profile.role, profile.title, store.prefsState.removeGroupEmotes) {
        if (profile.sourceGroupId != null) {
            resolveSenderBadge(
                profile.role,
                profile.title,
                hideCustomTitle = store.prefsState.removeGroupEmotes,
            )
        } else {
            null
        }
    }

    fun copyWithToast(label: String, value: String) {
        DesktopPlatform.copyTextToClipboard(value)
        store.emitLocalToast("已复制$label：$value")
    }

    val headerGradient = remember(profile.userId, chatColors.isDark) {
        val presetIdx = abs((profile.userId % PaletteSeeds.presets.size).toInt())
        val seed = PaletteSeeds.presets[presetIdx]
        val lightScheme = MaterialSchemes.tonalSpot(seed, dark = false)
        val darkScheme = MaterialSchemes.tonalSpot(seed, dark = true)
        val baseAccent = Color(lightScheme.primary)
        if (chatColors.isDark) {
            val top = lerp(Color(darkScheme.primaryContainer), Color(0xFF0E1D33), 0.35f)
            val bottom = lerp(baseAccent, Color(0xFF0A1424), 0.45f)
            listOf(top, bottom)
        } else {
            val top = lerp(baseAccent, Color(0xFF64B5F6), 0.28f)
            val bottom = lerp(baseAccent, Color(0xFF1565C0), 0.25f)
            listOf(top, bottom)
        }
    }

    val pokeRoomId = target.sourceGroupId ?: profile.userId
    val canOpenQzone = profile.userId > 0L
    val canVoiceCall = !profile.isSelf && store.supportsVoiceCall && profile.userId > 0L
    val displaySignature = if (profile.isSelf) {
        store.selfProfile?.signature?.ifBlank { profile.signature } ?: profile.signature
    } else {
        profile.signature
    }

    val tileActions = buildDesktopUserProfileTileActions(
        isSelf = profile.isSelf,
        hasSelfAccount = store.selfAccount != null,
        hasSourceGroup = profile.sourceGroupId != null,
        isAlreadyInPrivateChat = isAlreadyInPrivateChat,
        canEditRemark = canEditRemark,
        canOpenQzone = canOpenQzone,
        canVoiceCall = canVoiceCall,
        hasMentionInGroup = onMentionInGroup != null,
        hasViewGroupMessages = onViewGroupMessages != null,
        onEditSelfProfile = {
            selfNickInput = store.selfProfile?.nickname ?: profile.nickname
            selfSigInput = store.selfProfile?.signature ?: profile.signature
            showSelfEditor = true
        },
        onStartPrivateChat = {
            onStartPrivateChat(profile.userId, profile.primaryName)
            onDismiss()
        },
        onMentionInGroup = {
            onMentionInGroup?.invoke(profile.userId, profile.primaryName)
            onDismiss()
        },
        onPoke = { store.sendPoke(pokeRoomId, profile.userId) },
        onViewGroupMessages = {
            onViewGroupMessages?.invoke(profile.userId, profile.primaryName)
            onDismiss()
        },
        onEditRemark = {
            remarkInput = profile.remark.ifBlank { profile.primaryName }
            showRemarkEditor = true
        },
        onOpenQzone = {
            DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.qzoneUser(profile.userId).url)
            store.emitLocalToast("已在浏览器中打开 QQ 空间")
        },
        onVoiceCall = {
            store.startVoiceCall(profile.userId, profile.primaryName)
            onDismiss()
        },
        onCopyQq = { copyWithToast("QQ 号", profile.userId.toString()) },
    )

    val dialogShape = RoundedCornerShape(24.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalDensity provides parentDensity) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(onDismiss) {
                        detectTapGestures(onTap = { onDismiss() })
                    }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val clampedWidth = minOf(450.dp, this@BoxWithConstraints.maxWidth.coerceAtLeast(300.dp))
                val clampedMaxHeight = minOf(680.dp, this@BoxWithConstraints.maxHeight.coerceAtLeast(280.dp))

                Box(
                    modifier = Modifier
                        .width(clampedWidth)
                        .heightIn(max = clampedMaxHeight)
                        .dropShadow(
                            shape = dialogShape,
                            shadow = Shadow(
                                radius = 20.dp,
                                color = Color.Black,
                                alpha = (liuli.shadowAlpha * 1.15f).coerceIn(0.20f, 0.72f),
                            ),
                        )
                        .clip(dialogShape)
                        .background(MiuixTheme.colorScheme.background, dialogShape)
                        .border(1.dp, liuli.hairline, dialogShape)
                        .pointerInput(Unit) {
                            detectTapGestures { /* absorb clicks inside dialog */ }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                                onDismiss()
                                true
                            } else {
                                false
                            }
                        },
                ) {
                    val profileScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(profileScrollState),
                    ) {
                        // 顶部渐变横幅头部（对齐移动端资料卡）
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(headerGradient))
                                .drawBehind {
                                    val patternColor = Color.White.copy(alpha = 0.08f)
                                    val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                                    val positions = listOf(
                                        Offset(size.width * 0.12f, size.height * 0.24f) to 10.dp.toPx(),
                                        Offset(size.width * 0.86f, size.height * 0.20f) to 12.dp.toPx(),
                                        Offset(size.width * 0.22f, size.height * 0.60f) to 8.dp.toPx(),
                                        Offset(size.width * 0.78f, size.height * 0.56f) to 9.dp.toPx(),
                                        Offset(size.width * 0.08f, size.height * 0.82f) to 11.dp.toPx(),
                                        Offset(size.width * 0.92f, size.height * 0.84f) to 10.dp.toPx(),
                                    )
                                    positions.forEachIndexed { idx, (center, r) ->
                                        if (idx % 2 == 0) {
                                            drawCircle(
                                                color = patternColor,
                                                radius = r,
                                                center = center,
                                                style = stroke,
                                            )
                                        } else {
                                            val sparkle = Path().apply {
                                                moveTo(center.x, center.y - r)
                                                lineTo(center.x + r * 0.35f, center.y - r * 0.35f)
                                                lineTo(center.x + r, center.y)
                                                lineTo(center.x + r * 0.35f, center.y + r * 0.35f)
                                                lineTo(center.x, center.y + r)
                                                lineTo(center.x - r * 0.35f, center.y + r * 0.35f)
                                                lineTo(center.x - r, center.y)
                                                lineTo(center.x - r * 0.35f, center.y - r * 0.35f)
                                                close()
                                            }
                                            drawPath(path = sparkle, color = patternColor)
                                        }
                                    }
                                },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Start,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .clickable(onClick = onDismiss),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = MiuixIcons.Close,
                                            contentDescription = "关闭",
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                                        .clickable {
                                            val orig = buildQqAvatarUrl(profile.userId, original = true)
                                            if (orig.isNotBlank()) {
                                                onOpenImageViewer(listOf(orig), 0)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ChatAvatar(
                                        id = profile.userId,
                                        name = profile.primaryName,
                                        isGroup = false,
                                        size = 88.dp,
                                        online = profile.online,
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                ) {
                                    Text(
                                        text = profile.primaryName,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (badge != null) {
                                        DesktopProfileBadgePill(badge = badge)
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                val statusText = remember(profile, store.currentOnlineStatus) {
                                    val baseStatus = when {
                                        profile.isSelf -> "我的账号 · ${store.currentOnlineStatus.label}"
                                        profile.online == true -> "在线"
                                        profile.online == false -> "离线"
                                        profile.isFriend -> "QQ 好友"
                                        profile.sourceGroupId != null -> "群成员"
                                        else -> "QQ 用户"
                                    }
                                    if (profile.isMutedInGroup()) "$baseStatus · 禁言中" else baseStatus
                                }

                                Text(
                                    text = statusText,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                Spacer(modifier = Modifier.height(3.dp))

                                Text(
                                    text = "QQ: ${profile.userId}",
                                    fontSize = 12.5.sp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { copyWithToast("QQ 号", profile.userId.toString()) }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    tileActions.forEach { action ->
                                        DesktopProfileHeaderActionTile(
                                            label = action.label,
                                            icon = action.icon,
                                            onClick = action.onClick,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        // 圆角分组卡片区
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Card 1: 基本资料
                            DesktopProfileSectionCard {
                                DesktopProfileInfoRow(
                                    value = profile.userId.toString(),
                                    label = "QQ 号",
                                    trailingIcon = MiuixIcons.Copy,
                                    onClick = { copyWithToast("QQ 号", profile.userId.toString()) },
                                )
                                if (displaySignature.isNotBlank()) {
                                    DesktopProfileDivider()
                                    DesktopProfileInfoRow(
                                        value = displaySignature,
                                        label = "个人简介",
                                        singleLineValue = false,
                                        onClick = { copyWithToast("个人简介", displaySignature) },
                                    )
                                }
                                if (profile.nickname.isNotBlank()) {
                                    DesktopProfileDivider()
                                    DesktopProfileInfoRow(
                                        value = profile.nickname,
                                        label = "QQ 昵称",
                                        onClick = { copyWithToast("QQ 昵称", profile.nickname) },
                                    )
                                }
                                if (canEditRemark) {
                                    DesktopProfileDivider()
                                    DesktopProfileInfoRow(
                                        value = profile.remark.ifBlank { "未设置" },
                                        label = "好友备注",
                                        trailingIcon = DesktopProfileEditIcon,
                                        onClick = {
                                            remarkInput = profile.remark.ifBlank { profile.primaryName }
                                            showRemarkEditor = true
                                        },
                                    )
                                }
                                val demographicsRow = profile.personalDemographicsRow
                                if (demographicsRow != null) {
                                    DesktopProfileDivider()
                                    DesktopProfileInfoRow(
                                        value = demographicsRow.first,
                                        label = demographicsRow.second,
                                        onClick = { copyWithToast(demographicsRow.second, demographicsRow.first) },
                                    )
                                }
                                val areaText = profile.cleanArea
                                if (areaText.isNotEmpty()) {
                                    DesktopProfileDivider()
                                    DesktopProfileInfoRow(
                                        value = areaText,
                                        label = "地区",
                                        onClick = { copyWithToast("地区", areaText) },
                                    )
                                }
                                DesktopProfileDivider()
                                val friendStateLabel = when {
                                    profile.isSelf -> "我的账号"
                                    profile.isFriend -> "QQ 好友"
                                    else -> "非好友"
                                }
                                DesktopProfileInfoRow(
                                    value = friendStateLabel,
                                    label = "好友状态",
                                    onClick = null,
                                )
                                if (profile.isLoading) {
                                    DesktopProfileDivider()
                                    Text(
                                        text = "正在获取最新资料…",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                }
                            }

                            // Card 2: 在线状态切换（仅自己）
                            if (profile.isSelf) {
                                DesktopProfileSectionCard {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "切换在线状态",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MiuixTheme.colorScheme.primary,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            QqOnlineStatus.entries.forEach { st ->
                                                val selected = store.currentOnlineStatus == st
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (selected) MiuixTheme.colorScheme.primary
                                                            else MiuixTheme.colorScheme.surfaceContainerHigh,
                                                        )
                                                        .clickable { store.setOnlineStatus(st) }
                                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                                ) {
                                                    Text(
                                                        text = st.label,
                                                        fontSize = 12.sp,
                                                        color = if (selected) MiuixTheme.colorScheme.onPrimary
                                                        else MiuixTheme.colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Card 3: 群内资料（仅从群聊打开时）
                            if (profile.sourceGroupId != null) {
                                val groupCardHeader = profile.sourceGroupName?.takeIf { it.isNotBlank() }?.let {
                                    "在「$it」中的资料"
                                } ?: "群内资料"
                                val roleText = remember(profile.role, profile.title) {
                                    val roleLabel = when (profile.role?.trim()?.lowercase()) {
                                        "owner" -> "群主"
                                        "admin" -> "管理员"
                                        else -> "群成员"
                                    }
                                    val titleLabel = profile.title?.trim()?.takeIf { it.isNotEmpty() }
                                    if (titleLabel != null && titleLabel != roleLabel) {
                                        "$roleLabel · 头衔「$titleLabel」"
                                    } else {
                                        roleLabel
                                    }
                                }
                                DesktopProfileSectionCard {
                                    Text(
                                        text = groupCardHeader,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                    )
                                    if (profile.card.isNotBlank()) {
                                        DesktopProfileInfoRow(
                                            value = profile.card,
                                            label = "群名片",
                                            onClick = { copyWithToast("群名片", profile.card) },
                                        )
                                        DesktopProfileDivider()
                                    }
                                    DesktopProfileInfoRow(
                                        value = roleText,
                                        label = "群身份",
                                        onClick = null,
                                    )
                                    if (profile.level.isNotBlank()) {
                                        DesktopProfileDivider()
                                        DesktopProfileInfoRow(
                                            value = "Lv.${profile.level}",
                                            label = "群等级",
                                            onClick = null,
                                        )
                                    }
                                    if (profile.joinTime > 0L) {
                                        DesktopProfileDivider()
                                        DesktopProfileInfoRow(
                                            value = formatDialogEpochMsYmd(profile.joinTime),
                                            label = "入群时间",
                                            onClick = null,
                                        )
                                    }
                                    if (profile.lastSentTime > 0L) {
                                        DesktopProfileDivider()
                                        DesktopProfileInfoRow(
                                            value = formatDialogEpochMsYmdHm(profile.lastSentTime),
                                            label = "最后发言",
                                            onClick = null,
                                        )
                                    }
                                    if (profile.isMutedInGroup()) {
                                        DesktopProfileDivider()
                                        DesktopProfileInfoRow(
                                            value = "禁言至 ${formatDialogEpochMsYmdHm(profile.shutupTime)}",
                                            label = "禁言状态",
                                            valueColor = chatColors.mentionAccent,
                                            onClick = null,
                                        )
                                    }
                                }
                            }

                            // Card 4: 快捷管理操作列表
                            val gid = target.sourceGroupId
                            val managedMemberObj: Pair<Long, GroupMember>? = remember(
                                gid,
                                onManageGroupMember,
                                profile,
                                store.selfAccount,
                                store.groupMembersByRoom,
                            ) {
                                if (gid != null && gid < 0L && onManageGroupMember != null) {
                                    val members = store.groupMembersByRoom[gid].orEmpty()
                                    val memberObj = members.firstOrNull { it.userId == profile.userId } ?: GroupMember(
                                        userId = profile.userId,
                                        nickname = profile.nickname.ifBlank { profile.primaryName },
                                        card = profile.card,
                                        role = profile.role ?: "member",
                                        title = profile.title,
                                        shutupTime = profile.shutupTime,
                                    )
                                    if (profile.isSelf) {
                                        gid to memberObj
                                    } else {
                                        val selfUin = store.selfAccount?.uin ?: 0L
                                        val selfRole = GroupManagementPolicy.resolveSelfRole(members, selfUin)
                                        val targetRole = GroupRoleRank.from(memberObj.role)
                                        if (GroupManagementPolicy.canManageAnyMemberAction(selfRole, selfUin, profile.userId, targetRole)) {
                                            gid to memberObj
                                        } else {
                                            null
                                        }
                                    }
                                } else {
                                    null
                                }
                            }

                            val canAddFriend = !profile.isSelf && !profile.isFriend && profile.userId > 0L
                            val canDeleteFriend = !profile.isSelf && profile.isFriend && profile.userId > 0L
                            val showQzoneInCard = profile.sourceGroupId != null && !profile.isSelf && canOpenQzone
                            val showQuickActionsCard = profile.isSelf ||
                                canAddFriend ||
                                showQzoneInCard ||
                                managedMemberObj != null ||
                                canDeleteFriend

                            if (showQuickActionsCard) {
                                var hasRows = false
                                DesktopProfileSectionCard {
                                    if (profile.isSelf) {
                                        hasRows = true
                                        BasicComponent(
                                            title = if (store.isUpdatingSelfAvatar) "头像上传中…" else "更换头像",
                                            summary = "从本地选择新的头像图片（PNG / JPG / WebP）",
                                            enabled = !store.isUpdatingSelfAvatar,
                                            startAction = {
                                                Icon(
                                                    imageVector = DesktopProfileEditIcon,
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            },
                                            onClick = {
                                                val file = DesktopPlatform.pickOpenFiles(
                                                    title = "选择新头像图片",
                                                    multiSelection = false,
                                                    extensions = listOf("png", "jpg", "jpeg", "webp"),
                                                ).firstOrNull() ?: return@BasicComponent
                                                scope.launch {
                                                    val bytes = withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
                                                    if (bytes == null || bytes.isEmpty()) {
                                                        store.emitLocalToast("读取图片失败")
                                                    } else {
                                                        store.updateSelfAvatarBytes(bytes)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    if (canAddFriend) {
                                        if (hasRows) DesktopProfileDivider()
                                        hasRows = true
                                        BasicComponent(
                                            title = "添加好友",
                                            summary = if (profile.sourceGroupId != null) {
                                                "通过当前群聊向 ${profile.primaryName} 发送好友申请"
                                            } else {
                                                "向 ${profile.primaryName} 发送好友验证申请"
                                            },
                                            startAction = {
                                                Icon(
                                                    imageVector = DesktopProfilePokeIcon,
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            },
                                            onClick = { showAddFriendDialog = true },
                                        )
                                    }
                                    if (showQzoneInCard) {
                                        if (hasRows) DesktopProfileDivider()
                                        hasRows = true
                                        BasicComponent(
                                            title = "QQ 空间",
                                            summary = "在浏览器中查看 ${profile.primaryName} 的 QQ 空间",
                                            startAction = {
                                                Icon(
                                                    imageVector = MiuixIcons.Info,
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            },
                                            onClick = {
                                                DesktopPlatform.openUrlInBrowser(QqWebAppCatalog.qzoneUser(profile.userId).url)
                                                store.emitLocalToast("已在浏览器中打开 QQ 空间")
                                            },
                                        )
                                    }
                                    if (managedMemberObj != null && onManageGroupMember != null) {
                                        if (hasRows) DesktopProfileDivider()
                                        hasRows = true
                                        BasicComponent(
                                            title = if (profile.isSelf) "群名片与头衔设置" else "管理该群成员",
                                            summary = if (profile.isSelf) "修改我在本群的群名片或头衔" else "名片、禁言、移出、头衔与管理员",
                                            startAction = {
                                                Icon(
                                                    imageVector = MiuixIcons.Settings,
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            },
                                            onClick = {
                                                onDismiss()
                                                onManageGroupMember(managedMemberObj.first, managedMemberObj.second)
                                            },
                                        )
                                    }
                                    if (canDeleteFriend) {
                                        if (hasRows) DesktopProfileDivider()
                                        BasicComponent(
                                            title = "删除好友",
                                            summary = "从好友列表中移除，可选同时拉黑",
                                            titleColor = BasicComponentDefaults.titleColor(
                                                color = Color(0xFFFF596A),
                                            ),
                                            startAction = {
                                                Icon(
                                                    imageVector = MiuixIcons.Close,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFF596A),
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            },
                                            onClick = { showDeleteFriendDialog = true },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DesktopVerticalScrollbarOverlay(scrollState = profileScrollState)
                }
            }
        }
    }

    if (showRemarkEditor) {
        DesktopModalDialog(
            title = "修改备注",
            onDismiss = { showRemarkEditor = false },
            width = 360.dp,
            footer = {
                TextButton(text = "取消", onClick = { showRemarkEditor = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val nextRemark = remarkInput.trim()
                        store.setRoomRemark(profile.userId, nextRemark)
                        profile = profile.copy(remark = nextRemark)
                        showRemarkEditor = false
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                placeholder = "备注名",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSelfEditor) {
        DesktopModalDialog(
            title = "编辑个人资料",
            onDismiss = { showSelfEditor = false },
            width = 400.dp,
            footer = {
                TextButton(text = "取消", onClick = { showSelfEditor = false })
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    text = if (store.isUpdatingSelfProfile) "保存中…" else "保存",
                    enabled = !store.isUpdatingSelfProfile,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        store.updateSelfProfile(selfNickInput, selfSigInput) { ok ->
                            if (ok) showSelfEditor = false
                        }
                    },
                )
            },
        ) {
            DesktopCompactTextField(
                value = selfNickInput,
                onValueChange = { selfNickInput = it },
                placeholder = "昵称",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            DesktopCompactTextField(
                value = selfSigInput,
                onValueChange = { selfSigInput = it },
                placeholder = "个性签名",
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showAddFriendDialog && !profile.isSelf && profile.userId > 0L) {
        AddFriendDialog(
            store = store,
            initialUserId = profile.userId,
            initialGroupId = target.sourceGroupId,
            initialNameHint = profile.primaryName,
            onDismiss = { showAddFriendDialog = false },
        )
    }

    if (showDeleteFriendDialog && !profile.isSelf && profile.userId > 0L) {
        DeleteFriendConfirmDialog(
            userId = profile.userId,
            displayName = profile.primaryName,
            store = store,
            onDeleted = {
                profile = profile.copy(isFriend = false)
                onDismiss()
            },
            onDismiss = { showDeleteFriendDialog = false },
        )
    }
}

@Composable
private fun DesktopProfileHeaderActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DesktopProfileBadgePill(badge: SenderBadge) {
    val (bgColor, fgColor) = when (badge.kind) {
        SenderBadgeKind.OWNER -> Color(0xFFFFB74D).copy(alpha = 0.24f) to Color(0xFFFFD180)
        SenderBadgeKind.ADMIN -> Color(0xFF4DD0C1).copy(alpha = 0.22f) to Color(0xFF80EBE0)
        SenderBadgeKind.TITLE -> Color(0xFFB78AFF).copy(alpha = 0.24f) to Color(0xFFDEC9FF)
        SenderBadgeKind.ANONYMOUS -> Color.White.copy(alpha = 0.18f) to Color.White.copy(alpha = 0.90f)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badge.text,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DesktopProfileSectionCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

@Composable
private fun DesktopProfileDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(0.5.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

@Composable
private fun DesktopProfileInfoRow(
    value: String,
    label: String,
    singleLineValue: Boolean = true,
    valueColor: Color = MiuixTheme.colorScheme.onSurface,
    trailingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = valueColor,
                maxLines = if (singleLineValue) 1 else 6,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = label,
                tint = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
