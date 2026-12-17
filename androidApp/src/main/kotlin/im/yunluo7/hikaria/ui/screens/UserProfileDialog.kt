// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import im.yunluo7.hikaria.data.AppStore
import im.yunluo7.hikaria.data.MediaCacheCategory
import im.yunluo7.hikaria.data.MediaCacheKey
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqWebAppTarget
import im.yunluo7.hikaria.model.RoomNotifyMode
import im.yunluo7.hikaria.model.UserProfile
import im.yunluo7.hikaria.model.UserProfileTarget
import im.yunluo7.hikaria.model.resolveSenderBadge
import im.yunluo7.hikaria.protocol.QqWebAppCatalog
import im.yunluo7.hikaria.ui.components.CenteredDialog
import im.yunluo7.hikaria.ui.components.ChatAvatar
import im.yunluo7.hikaria.ui.components.GroupDivider
import im.yunluo7.hikaria.ui.components.verticalScrollbar
import im.yunluo7.hikaria.ui.media.CachedMediaImage
import im.yunluo7.hikaria.ui.media.MediaLoadingSpinner
import im.yunluo7.hikaria.ui.theme.DialogSystemBarAppearance
import im.yunluo7.hikaria.ui.theme.LocalChatColors
import im.yunluo7.hikaria.ui.theme.MaterialSchemes
import im.yunluo7.hikaria.ui.theme.PaletteSeeds
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

internal const val PROFILE_DIALOG_MAX_WIDTH_DP = 490

internal fun resolveProfileDialogWidthDp(screenWidthDp: Int): Int {
    val safeScreen = screenWidthDp.coerceAtLeast(300)
    val phoneTarget = (safeScreen * 0.92f).toInt().coerceAtLeast(280)
    return minOf(PROFILE_DIALOG_MAX_WIDTH_DP, phoneTarget)
}

internal val ProfileMessageIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileMessage",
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

internal val ProfileBellIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileBell",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 22f)
            curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
            lineTo(10f, 20f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
            close()
            moveTo(18f, 16f)
            lineTo(18f, 11f)
            curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
            lineTo(13.5f, 4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
            lineTo(10.5f, 4.68f)
            curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f)
            lineTo(6f, 16f)
            lineTo(4f, 18f)
            lineTo(4f, 19f)
            lineTo(20f, 19f)
            lineTo(20f, 18f)
            lineTo(18f, 16f)
            close()
        }
    }.build()
}

internal val ProfileBellOffIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileBellOff",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 22f)
            curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
            lineTo(10f, 20f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
            close()
            moveTo(18f, 14.5f)
            lineTo(18f, 11f)
            curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f)
            lineTo(13.5f, 4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
            lineTo(10.5f, 4.68f)
            curveTo(9.86f, 4.83f, 9.28f, 5.08f, 8.76f, 5.41f)
            lineTo(18f, 14.5f)
            close()
            moveTo(4.27f, 3.45f)
            lineTo(3f, 4.72f)
            lineTo(6.2f, 7.92f)
            curveTo(6.07f, 8.58f, 6f, 9.27f, 6f, 10f)
            lineTo(6f, 16f)
            lineTo(4f, 18f)
            lineTo(4f, 19f)
            lineTo(17.28f, 19f)
            lineTo(19.28f, 21f)
            lineTo(20.55f, 19.73f)
            lineTo(4.27f, 3.45f)
            close()
        }
    }.build()
}

private val ProfileAtIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileAt",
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

internal val ProfilePokeIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfilePoke",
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

internal val ProfileEditIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileEdit",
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

internal val ProfileMoreVertIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ProfileMoreVert",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 6.5f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 3f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 6.5f)
            close()
            moveTo(12f, 13.75f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 10.25f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 13.75f)
            close()
            moveTo(12f, 21f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 17.5f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12f, 21f)
            close()
        }
    }.build()
}

internal data class ProfileTileAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun UserProfileDialog(
    target: UserProfileTarget,
    store: AppStore,
    isAlreadyInPrivateChat: Boolean = false,
    onDismiss: () -> Unit,
    onStartPrivateChat: (userId: Long, displayName: String) -> Unit,
    onMentionInGroup: ((userId: Long, displayName: String) -> Unit)? = null,
    onViewGroupMessages: ((userId: Long, displayName: String) -> Unit)? = null,
    onManageMember: ((userId: Long, displayName: String) -> Unit)? = null,
    onOpenRoomSettings: (() -> Unit)? = null,
    onOpenWebApp: ((QqWebAppTarget) -> Unit)? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val chatColors = LocalChatColors.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    var profile by remember(target.userId, target.sourceGroupId) {
        mutableStateOf(store.buildInitialUserProfile(target))
    }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRemarkDialog by remember { mutableStateOf(false) }
    var remarkInput by remember { mutableStateOf("") }
    var showAvatarPreview by remember { mutableStateOf(false) }
    var showSelfProfileEditor by remember { mutableStateOf(false) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showDeleteFriendDialog by remember { mutableStateOf(false) }
    var showInviteToGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(target.userId, target.sourceGroupId, store.isBridgeConnected) {
        profile = store.loadUserProfileDetail(target)
    }

    val existingPrivateRoom = store.rooms.firstOrNull { !it.isGroup && it.roomId == profile.userId }
    val canEditRemark = !profile.isSelf && (profile.isFriend || existingPrivateRoom != null)
    val effectiveNotificationMode = store.effectiveNotificationMode
    val notifyPriority = store.prefsState.notifyPriority.coerceIn(1, 5)
    val isPrivateMuted = existingPrivateRoom?.isMutedIn(effectiveNotificationMode, notifyPriority) == true

    fun togglePrivateMute() {
        if (effectiveNotificationMode == NotificationMode.QQ_NATIVE) {
            val nextMode = if (isPrivateMuted) RoomNotifyMode.NOTIFY else RoomNotifyMode.RECEIVE_NO_NOTIFY
            store.setRoomNotifyMode(profile.userId, nextMode)
        } else {
            val nextPriority = if (isPrivateMuted) maxOf(4, notifyPriority) else 1
            store.setRoomPriority(profile.userId, nextPriority)
        }
        Toast.makeText(
            context,
            if (isPrivateMuted) "已开启消息提醒" else "已静音该会话",
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun copyWithToast(label: String, value: String) {
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "已复制$label：$value", Toast.LENGTH_SHORT).show()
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

    val pokeRoomId = profile.sourceGroupId ?: profile.userId
    val pokeAction: () -> Unit = {
        store.sendPoke(pokeRoomId, profile.userId)
    }

    val tileActions = buildList {
        if (profile.isSelf) {
            if (store.selfAccount != null) {
                add(
                    ProfileTileAction(
                        label = "编辑资料",
                        icon = ProfileEditIcon,
                        onClick = { showSelfProfileEditor = true },
                    ),
                )
            }
            if (profile.sourceGroupId != null) {
                add(
                    ProfileTileAction(
                        label = "拍一拍",
                        icon = ProfilePokeIcon,
                        onClick = pokeAction,
                    ),
                )
            } else if (!isAlreadyInPrivateChat) {
                add(
                    ProfileTileAction(
                        label = "消息",
                        icon = ProfileMessageIcon,
                        onClick = { onStartPrivateChat(profile.userId, profile.primaryName) },
                    ),
                )
            }
            if (onViewGroupMessages != null) {
                add(
                    ProfileTileAction(
                        label = "发言",
                        icon = MiuixIcons.Messages,
                        onClick = { onViewGroupMessages(profile.userId, profile.primaryName) },
                    ),
                )
            }
            add(
                ProfileTileAction(
                    label = "复制QQ",
                    icon = MiuixIcons.Copy,
                    onClick = { copyWithToast("QQ 号", profile.userId.toString()) },
                ),
            )
        } else if (profile.sourceGroupId != null) {
            add(
                ProfileTileAction(
                    label = "消息",
                    icon = ProfileMessageIcon,
                    onClick = { onStartPrivateChat(profile.userId, profile.primaryName) },
                ),
            )
            if (onMentionInGroup != null) {
                add(
                    ProfileTileAction(
                        label = "@TA",
                        icon = ProfileAtIcon,
                        onClick = { onMentionInGroup(profile.userId, profile.primaryName) },
                    ),
                )
            }
            add(
                ProfileTileAction(
                    label = "拍一拍",
                    icon = ProfilePokeIcon,
                    onClick = pokeAction,
                ),
            )
            if (onViewGroupMessages != null) {
                add(
                    ProfileTileAction(
                        label = "发言",
                        icon = MiuixIcons.Messages,
                        onClick = { onViewGroupMessages(profile.userId, profile.primaryName) },
                    ),
                )
            }
        } else {
            add(
                ProfileTileAction(
                    label = "消息",
                    icon = ProfileMessageIcon,
                    onClick = { onStartPrivateChat(profile.userId, profile.primaryName) },
                ),
            )
            if (existingPrivateRoom != null) {
                add(
                    ProfileTileAction(
                        label = if (isPrivateMuted) "取消静音" else "静音",
                        icon = if (isPrivateMuted) ProfileBellIcon else ProfileBellOffIcon,
                        onClick = { togglePrivateMute() },
                    ),
                )
            } else {
                add(
                    ProfileTileAction(
                        label = "复制QQ",
                        icon = MiuixIcons.Copy,
                        onClick = { copyWithToast("QQ 号", profile.userId.toString()) },
                    ),
                )
            }
            add(
                ProfileTileAction(
                    label = "拍一拍",
                    icon = ProfilePokeIcon,
                    onClick = pokeAction,
                ),
            )
            if (canEditRemark) {
                add(
                    ProfileTileAction(
                        label = "备注",
                        icon = ProfileEditIcon,
                        onClick = {
                            remarkInput = profile.remark.ifBlank { profile.primaryName }
                            showRemarkDialog = true
                        },
                    ),
                )
            } else {
                add(
                    ProfileTileAction(
                        label = "复制QQ",
                        icon = MiuixIcons.Copy,
                        onClick = { copyWithToast("QQ 号", profile.userId.toString()) },
                    ),
                )
            }
        }
    }.take(4)

    val dialogWidthDp = resolveProfileDialogWidthDp(configuration.screenWidthDp).dp
    val maxHeightDp = (configuration.screenHeightDp * 0.86f).coerceAtLeast(360f).dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .width(dialogWidthDp)
                .heightIn(max = maxHeightDp)
                .clip(RoundedCornerShape(24.dp))
                .background(MiuixTheme.colorScheme.background),
        ) {
            val profileScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScrollbar(profileScrollState, compact = true)
                    .verticalScroll(profileScrollState),
            ) {
                // 顶部渐变横幅头部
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HeaderIconCircleButton(
                                icon = MiuixIcons.Back,
                                contentDescription = "返回",
                                onClick = onDismiss,
                            )
                            HeaderIconCircleButton(
                                icon = ProfileMoreVertIcon,
                                contentDescription = "更多操作",
                                onClick = { showMoreMenu = true },
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .border(2.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                                .clickable { showAvatarPreview = true },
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

                        val groupBadge = remember(profile.sourceGroupId, profile.role, profile.title) {
                            if (profile.sourceGroupId != null) {
                                resolveSenderBadge(profile.role, profile.title)
                            } else {
                                null
                            }
                        }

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
                            if (groupBadge != null) {
                                SenderBadgePill(badge = groupBadge, onDarkSurface = true)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val statusText = remember(profile) {
                            val baseStatus = when {
                                profile.online == true -> "在线"
                                profile.online == false -> "离线"
                                profile.isSelf -> "我的账号"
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
                                ProfileHeaderActionTile(
                                    label = action.label,
                                    icon = action.icon,
                                    onClick = action.onClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Rounded surface cards below header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProfileSectionCard {
                        ProfileInfoRow(
                            value = profile.userId.toString(),
                            label = "QQ 号",
                            trailingIcon = MiuixIcons.Copy,
                            onClick = { copyWithToast("QQ 号", profile.userId.toString()) },
                        )
                        if (profile.signature.isNotBlank()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.signature,
                                label = "个人简介",
                                singleLineValue = false,
                                onClick = { copyWithToast("个人简介", profile.signature) },
                            )
                        }
                        if (profile.nickname.isNotBlank()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.nickname,
                                label = "QQ 昵称",
                                onClick = { copyWithToast("QQ 昵称", profile.nickname) },
                            )
                        }
                        profile.normalizedSexLabel?.let { sexLabel ->
                            GroupDivider()
                            ProfileInfoRow(
                                value = sexLabel,
                                label = "性别",
                                onClick = null,
                            )
                        }
                        if (profile.age > 0) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = "${profile.age}岁",
                                label = "年龄",
                                onClick = null,
                            )
                        }
                        if (profile.birthday.isNotBlank()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = profile.birthday,
                                label = "生日",
                                onClick = { copyWithToast("生日", profile.birthday) },
                            )
                        }
                        val areaText = profile.cleanArea
                        if (areaText.isNotEmpty()) {
                            GroupDivider()
                            ProfileInfoRow(
                                value = areaText,
                                label = "地区",
                                onClick = { copyWithToast("地区", areaText) },
                            )
                        }
                        GroupDivider()
                        val friendStateLabel = when {
                            profile.isSelf -> "我的账号"
                            profile.isFriend -> "QQ 好友"
                            else -> "非好友"
                        }
                        ProfileInfoRow(
                            value = friendStateLabel,
                            label = "好友状态",
                            onClick = null,
                        )
                        if (profile.isLoading) {
                            GroupDivider()
                            Text(
                                text = "正在获取最新资料…",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }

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
                        ProfileSectionCard {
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
                                ProfileInfoRow(
                                    value = profile.card,
                                    label = "群名片",
                                    onClick = { copyWithToast("群名片", profile.card) },
                                )
                                GroupDivider()
                            }
                            ProfileInfoRow(
                                value = roleText,
                                label = "群身份",
                                onClick = null,
                            )
                            if (profile.level.isNotBlank()) {
                                GroupDivider()
                                ProfileInfoRow(
                                    value = "Lv.${profile.level}",
                                    label = "群等级",
                                    onClick = null,
                                )
                            }
                            if (profile.joinTime > 0L) {
                                GroupDivider()
                                ProfileInfoRow(
                                    value = formatProfileDate(profile.joinTime),
                                    label = "入群时间",
                                    onClick = null,
                                )
                            }
                            if (profile.lastSentTime > 0L) {
                                GroupDivider()
                                ProfileInfoRow(
                                    value = formatProfileDateTime(profile.lastSentTime),
                                    label = "最后发言",
                                    onClick = null,
                                )
                            }
                            if (profile.isMutedInGroup()) {
                                GroupDivider()
                                ProfileInfoRow(
                                    value = "禁言至 ${formatProfileDateTime(profile.shutupTime)}",
                                    label = "禁言状态",
                                    valueColor = chatColors.mentionAccent,
                                    onClick = null,
                                )
                            }
                        }
                    }

                    val canAddFriend = !profile.isSelf && !profile.isFriend && profile.userId > 0L
                    val canInviteOrDeleteFriend = !profile.isSelf && profile.isFriend && profile.userId > 0L
                    val showQuickActionsCard = (!profile.isSelf && !isAlreadyInPrivateChat) ||
                        canAddFriend ||
                        canInviteOrDeleteFriend ||
                        onManageMember != null ||
                        onOpenRoomSettings != null ||
                        (onOpenWebApp != null && profile.userId > 0L)
                    if (showQuickActionsCard) {
                        var hasRows = false
                        ProfileSectionCard {
                            if (canAddFriend) {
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
                                            imageVector = ProfilePokeIcon,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = { showAddFriendDialog = true },
                                )
                            }
                            if (!profile.isSelf && !isAlreadyInPrivateChat) {
                                if (hasRows) GroupDivider()
                                hasRows = true
                                BasicComponent(
                                    title = "发送私聊消息",
                                    summary = if (existingPrivateRoom != null) {
                                        "打开与 ${profile.primaryName} 的私聊会话"
                                    } else {
                                        "创建并进入与 ${profile.primaryName} 的私聊"
                                    },
                                    startAction = {
                                        Icon(
                                            imageVector = ProfileMessageIcon,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = { onStartPrivateChat(profile.userId, profile.primaryName) },
                                )
                            }
                            if (canInviteOrDeleteFriend) {
                                if (hasRows) GroupDivider()
                                hasRows = true
                                BasicComponent(
                                    title = "邀请进群",
                                    summary = "将 ${profile.primaryName} 邀请加入我的群聊",
                                    startAction = {
                                        Icon(
                                            imageVector = MiuixIcons.Messages,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = { showInviteToGroupDialog = true },
                                )
                            }
                            if (onOpenWebApp != null && profile.userId > 0L) {
                                if (hasRows) GroupDivider()
                                hasRows = true
                                BasicComponent(
                                    title = "QQ 空间",
                                    summary = if (profile.isSelf) "在内置浏览器中打开我的 QQ 空间" else "查看 ${profile.primaryName} 的 QQ 空间",
                                    startAction = {
                                        Icon(
                                            imageVector = MiuixIcons.Info,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = {
                                        onOpenWebApp(
                                            QqWebAppCatalog.qzoneUser(
                                                profile.userId,
                                                "${profile.primaryName} 的空间",
                                            ),
                                        )
                                    },
                                )
                            }
                            if (onManageMember != null) {
                                if (hasRows) GroupDivider()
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
                                    onClick = { onManageMember(profile.userId, profile.primaryName) },
                                )
                            }
                            if (onOpenRoomSettings != null) {
                                if (hasRows) GroupDivider()
                                hasRows = true
                                BasicComponent(
                                    title = "会话详情设置",
                                    summary = "置顶、提醒模式、聊天背景与图片墙",
                                    startAction = {
                                        Icon(
                                            imageVector = MiuixIcons.Info,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = onOpenRoomSettings,
                                )
                            }
                            if (canInviteOrDeleteFriend) {
                                if (hasRows) GroupDivider()
                                BasicComponent(
                                    title = "删除好友",
                                    summary = "从好友列表中移除，可选同时拉黑",
                                    titleColor = top.yukonga.miuix.kmp.basic.BasicComponentDefaults.titleColor(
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
        }
    }

    if (showMoreMenu) {
        CenteredDialog(
            show = true,
            title = profile.primaryName,
            summary = "QQ ${profile.userId}",
            onDismissRequest = { showMoreMenu = false },
        ) {
            BasicComponent(
                title = "复制 QQ 号",
                onClick = {
                    showMoreMenu = false
                    copyWithToast("QQ 号", profile.userId.toString())
                },
            )
            if (canEditRemark) {
                GroupDivider()
                BasicComponent(
                    title = "修改好友备注",
                    onClick = {
                        showMoreMenu = false
                        remarkInput = profile.remark.ifBlank { profile.primaryName }
                        showRemarkDialog = true
                    },
                )
            }
            if (!profile.isSelf && existingPrivateRoom != null) {
                GroupDivider()
                BasicComponent(
                    title = if (isPrivateMuted) "开启私聊消息提醒" else "静音该私聊会话",
                    onClick = {
                        showMoreMenu = false
                        togglePrivateMute()
                    },
                )
            }
            if (profile.isSelf && store.selfAccount != null) {
                GroupDivider()
                BasicComponent(
                    title = "编辑个人资料",
                    onClick = {
                        showMoreMenu = false
                        showSelfProfileEditor = true
                    },
                )
            }
            if (onManageMember != null && !profile.isSelf) {
                GroupDivider()
                BasicComponent(
                    title = "管理群成员",
                    onClick = {
                        showMoreMenu = false
                        onManageMember(profile.userId, profile.primaryName)
                    },
                )
            }
            if (onOpenRoomSettings != null) {
                GroupDivider()
                BasicComponent(
                    title = "会话详情设置",
                    onClick = {
                        showMoreMenu = false
                        onOpenRoomSettings()
                    },
                )
            }
            if (!profile.isSelf && !profile.isFriend && profile.userId > 0L) {
                GroupDivider()
                BasicComponent(
                    title = "添加好友",
                    onClick = {
                        showMoreMenu = false
                        showAddFriendDialog = true
                    },
                )
            }
            if (!profile.isSelf && profile.isFriend && profile.userId > 0L) {
                GroupDivider()
                BasicComponent(
                    title = "邀请进群",
                    onClick = {
                        showMoreMenu = false
                        showInviteToGroupDialog = true
                    },
                )
                GroupDivider()
                BasicComponent(
                    title = "删除好友",
                    titleColor = top.yukonga.miuix.kmp.basic.BasicComponentDefaults.titleColor(
                        color = Color(0xFFFF596A),
                    ),
                    onClick = {
                        showMoreMenu = false
                        showDeleteFriendDialog = true
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = { showMoreMenu = false },
                )
            }
        }
    }

    if (showRemarkDialog) {
        CenteredDialog(
            show = true,
            title = "修改好友备注",
            summary = "QQ ${profile.userId}",
            onDismissRequest = { showRemarkDialog = false },
        ) {
            TextField(
                value = remarkInput,
                onValueChange = { remarkInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "输入新的备注名",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "取消", onClick = { showRemarkDialog = false })
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = remarkInput.trim().isNotEmpty(),
                    onClick = {
                        val cleanRemark = remarkInput.trim()
                        store.setRoomRemark(profile.userId, cleanRemark)
                        profile = profile.copy(remark = cleanRemark)
                        showRemarkDialog = false
                    },
                )
            }
        }
    }

    if (showAvatarPreview) {
        FullScreenAvatarDialog(
            userId = profile.userId,
            displayName = profile.primaryName,
            originalUrl = profile.originalAvatarUrl,
            onDismiss = { showAvatarPreview = false },
        )
    }

    val selfAccount = store.selfAccount
    if (showSelfProfileEditor && selfAccount != null) {
        SelfProfileDialog(
            store = store,
            account = selfAccount,
            onOpenWebApp = onOpenWebApp,
            onDismiss = {
                showSelfProfileEditor = false
                store.selfProfile?.let { updatedSelf ->
                    profile = profile.copy(
                        nickname = updatedSelf.nickname.ifBlank { profile.nickname },
                        signature = updatedSelf.signature,
                    )
                }
            },
        )
    }

    if (showAddFriendDialog && !profile.isSelf && profile.userId > 0L) {
        AddFriendDialog(
            store = store,
            initialUserId = profile.userId,
            initialGroupId = profile.sourceGroupId,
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

    if (showInviteToGroupDialog && !profile.isSelf && profile.isFriend && profile.userId > 0L) {
        InviteFriendToGroupPickerDialog(
            userId = profile.userId,
            displayName = profile.primaryName,
            store = store,
            onDismiss = { showInviteToGroupDialog = false },
        )
    }
}

@Composable
internal fun HeaderIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun ProfileHeaderActionTile(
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
internal fun ProfileSectionCard(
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
internal fun ProfileInfoRow(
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

@Composable
internal fun FullScreenAvatarDialog(
    userId: Long,
    displayName: String,
    originalUrl: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        DialogSystemBarAppearance(
            darkStatusBar = true,
            darkNavigationBar = true,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val model = remember(userId, originalUrl) {
                CachedMediaImage(
                    cacheKey = MediaCacheKey.forAvatar(userId, originalUrl),
                    roomId = 0L,
                    messageId = "",
                    category = MediaCacheCategory.AVATARS,
                    url = originalUrl,
                    mimeType = "image/jpeg",
                )
            }
            var avatarLoading by remember(userId, originalUrl) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .heightIn(max = 520.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    onLoading = { avatarLoading = true },
                    onSuccess = { avatarLoading = false },
                    onError = { avatarLoading = false },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (avatarLoading) {
                    MediaLoadingSpinner(size = 42.dp)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(18.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Close,
                    contentDescription = "关闭",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal fun formatProfileDate(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("yyyy年MM月dd日", Locale.CHINA).format(Date(epochMs))
}

internal fun formatProfileDateTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(epochMs))
}
