// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import androidx.compose.runtime.Immutable
import im.yunluo7.hikaria.data.AppPreferencesState
import im.yunluo7.hikaria.model.NotificationMode
import im.yunluo7.hikaria.model.QqOnlineStatus
import im.yunluo7.hikaria.model.Room
import im.yunluo7.hikaria.protocol.MessageFormatter
import im.yunluo7.hikaria.protocol.MessageTextPostProcessor
import im.yunluo7.hikaria.ui.theme.WindowTitleBarMode
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.Canvas as SkiaCanvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode

@Immutable
data class TrayUnreadRoom(
    val roomId: Long,
    val roomName: String,
    val unreadCount: Int,
    val previewText: String,
    val utime: Long,
)

@Immutable
data class TraySnapshot(
    val accountLabel: String,
    val totalUnread: Int,
    val unreadRooms: List<TrayUnreadRoom>,
    val notificationsEnabled: Boolean,
    val disableAtAll: Boolean,
    val titleBarHidden: Boolean,
    val isBridgeConnected: Boolean,
    val onlineStatus: QqOnlineStatus,
    val notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    val notifyPriority: Int = 3,
)

@Immutable
data class TrayTooltip(
    val title: String,
    val description: String,
)

sealed interface TrayAction {
    data object ShowWindow : TrayAction
    data class OpenRoom(val roomId: Long) : TrayAction
    data object MarkAllRead : TrayAction
    data object OpenSettings : TrayAction
    data class SetNotificationsEnabled(val enabled: Boolean) : TrayAction
    data class SetDisableAtAll(val disabled: Boolean) : TrayAction
    data class SetNotifyPriority(val priority: Int) : TrayAction
    data class SetTitleBarHidden(val hidden: Boolean) : TrayAction
    data class SetOnlineStatus(val status: QqOnlineStatus) : TrayAction
    data object Restart : TrayAction
    data object Quit : TrayAction
}

sealed interface TrayMenuNode {
    val id: Int

    data class Item(
        override val id: Int,
        val label: String,
        val enabled: Boolean = true,
        val action: TrayAction? = null,
    ) : TrayMenuNode

    data class Checkbox(
        override val id: Int,
        val label: String,
        val checked: Boolean,
        val enabled: Boolean = true,
        val action: TrayAction,
    ) : TrayMenuNode

    data class Radio(
        override val id: Int,
        val label: String,
        val checked: Boolean,
        val enabled: Boolean = true,
        val action: TrayAction,
    ) : TrayMenuNode

    data class Submenu(
        override val id: Int,
        val label: String,
        val enabled: Boolean = true,
        val children: List<TrayMenuNode>,
    ) : TrayMenuNode

    data class Separator(
        override val id: Int,
    ) : TrayMenuNode
}

object DesktopTrayMenuBuilder {
    private const val MAX_UNREAD_ROOMS_IN_TRAY = 12
    private const val MAX_PREVIEW_CHARS = 25

    // 固定项使用常量 ID，避免未读会话或通知状态变化导致菜单 ID 漂移错位
    private const val ID_ACCOUNT = 1
    private const val ID_OPEN = 2
    private const val ID_SEP_TOP = 3
    private const val ID_MARK_ALL_READ = 4
    private const val ID_SEP_UNREAD = 5
    private const val ID_SETTINGS = 6
    private const val ID_NOTIFY_SUBMENU = 7
    private const val ID_PRIORITY_SUBMENU = 8
    private const val ID_PRIORITY_BASE = 10
    private const val ID_DISABLE_NOTIF = 20
    private const val ID_DISABLE_AT_ALL = 21
    private const val ID_HIDE_TITLEBAR = 22
    private const val ID_STATUS_SUBMENU = 23
    private const val ID_STATUS_BASE = 30
    private const val ID_SEP_BOTTOM = 40
    private const val ID_RESTART = 41
    private const val ID_QUIT = 42
    private const val ID_UNREAD_ROOM_BASE = 1000

    private val TRAY_ONLINE_STATUS_ORDER = listOf(
        QqOnlineStatus.ONLINE,
        QqOnlineStatus.AWAY,
        QqOnlineStatus.INVISIBLE,
        QqOnlineStatus.BUSY,
        QqOnlineStatus.Q_ME,
        QqOnlineStatus.DND,
    )

    fun buildSnapshot(
        accountNick: String?,
        accountUin: Long?,
        rooms: List<Room>,
        prefs: AppPreferencesState,
        isBridgeConnected: Boolean,
        onlineStatus: QqOnlineStatus,
        notificationMode: NotificationMode = NotificationMode.QQ_NATIVE,
    ): TraySnapshot {
        val accountLabel = if (accountUin != null && accountUin > 0L) {
            val nick = accountNick.orEmpty().ifBlank { accountUin.toString() }
            "$nick ($accountUin)"
        } else {
            "Hikaria 琉光（未登录）"
        }

        var totalUnread = 0
        val topRooms = ArrayList<Room>(MAX_UNREAD_ROOMS_IN_TRAY + 1)
        for (room in rooms) {
            if (!DesktopNotificationPolicy.shouldIncludeRoomInTray(room, prefs, notificationMode)) continue
            totalUnread += room.unreadCount
            var insertIdx = topRooms.size
            while (insertIdx > 0 && room.utime > topRooms[insertIdx - 1].utime) {
                insertIdx--
            }
            if (insertIdx < MAX_UNREAD_ROOMS_IN_TRAY) {
                topRooms.add(insertIdx, room)
                if (topRooms.size > MAX_UNREAD_ROOMS_IN_TRAY) {
                    topRooms.removeAt(MAX_UNREAD_ROOMS_IN_TRAY)
                }
            }
        }
        val textDisplayOptions = prefs.chatTextDisplayOptions
        val unreadRooms = if (topRooms.isEmpty()) {
            emptyList()
        } else {
            topRooms.map { room ->
                val rawPreview = MessageTextPostProcessor.processPlainPreviewText(
                    MessageFormatter.toPlainPreviewText(
                        content = room.lastMessage.content,
                        code = null,
                        isMarkdown = false,
                    ),
                    textDisplayOptions,
                ).replace('\n', ' ').trim()
                val preview = if (rawPreview.length > MAX_PREVIEW_CHARS) {
                    "${rawPreview.take(MAX_PREVIEW_CHARS)}..."
                } else {
                    rawPreview
                }
                TrayUnreadRoom(
                    roomId = room.roomId,
                    roomName = room.roomName.ifBlank { room.roomId.toString() },
                    unreadCount = room.unreadCount,
                    previewText = preview,
                    utime = room.utime,
                )
            }
        }

        return TraySnapshot(
            accountLabel = accountLabel,
            totalUnread = totalUnread,
            unreadRooms = unreadRooms,
            notificationsEnabled = prefs.notificationsEnabled,
            disableAtAll = prefs.disableAtAll,
            titleBarHidden = prefs.titleBarMode != WindowTitleBarMode.NATIVE,
            isBridgeConnected = isBridgeConnected,
            onlineStatus = onlineStatus,
            notificationMode = notificationMode,
            notifyPriority = prefs.notifyPriority.coerceIn(1, 5),
        )
    }

    fun buildTooltip(snapshot: TraySnapshot): TrayTooltip {
        val lines = buildList {
            add(snapshot.accountLabel)
            if (snapshot.notificationMode == NotificationMode.PRIORITY) {
                add("通知优先级: ${snapshot.notifyPriority}")
            }
            if (snapshot.totalUnread > 0) {
                add("未读消息: ${snapshot.totalUnread}")
            }
            if (!snapshot.notificationsEnabled) {
                add("桌面通知: 已禁用")
            }
        }
        return TrayTooltip(
            title = "Hikaria 琉光",
            description = lines.joinToString("\n"),
        )
    }

    fun buildMenu(snapshot: TraySnapshot): List<TrayMenuNode> {
        return buildList {
            add(
                TrayMenuNode.Item(
                    id = ID_ACCOUNT,
                    label = snapshot.accountLabel,
                    enabled = false,
                ),
            )
            add(
                TrayMenuNode.Item(
                    id = ID_OPEN,
                    label = "打开",
                    action = TrayAction.ShowWindow,
                ),
            )
            add(TrayMenuNode.Separator(id = ID_SEP_TOP))

            if (snapshot.unreadRooms.isNotEmpty()) {
                snapshot.unreadRooms.forEachIndexed { index, room ->
                    val roomNodeId = ID_UNREAD_ROOM_BASE + index * 2
                    add(
                        TrayMenuNode.Item(
                            id = roomNodeId,
                            label = "${room.roomName} (${room.unreadCount})",
                            action = TrayAction.OpenRoom(room.roomId),
                        ),
                    )
                    if (room.previewText.isNotBlank()) {
                        add(
                            TrayMenuNode.Item(
                                id = roomNodeId + 1,
                                label = room.previewText,
                                enabled = false,
                            ),
                        )
                    }
                }
                add(
                    TrayMenuNode.Item(
                        id = ID_MARK_ALL_READ,
                        label = "全部已读",
                        action = TrayAction.MarkAllRead,
                    ),
                )
                add(TrayMenuNode.Separator(id = ID_SEP_UNREAD))
            }

            add(
                TrayMenuNode.Item(
                    id = ID_SETTINGS,
                    label = "设置",
                    action = TrayAction.OpenSettings,
                ),
            )

            val notifyChildren = buildList {
                if (snapshot.notificationMode == NotificationMode.PRIORITY) {
                    val priorityChildren = (1..5).map { level ->
                        TrayMenuNode.Radio(
                            id = ID_PRIORITY_BASE + level,
                            label = level.toString(),
                            checked = snapshot.notifyPriority == level,
                            action = TrayAction.SetNotifyPriority(level),
                        )
                    }
                    add(
                        TrayMenuNode.Submenu(
                            id = ID_PRIORITY_SUBMENU,
                            label = "通知优先级",
                            children = priorityChildren,
                        ),
                    )
                }
                add(
                    TrayMenuNode.Checkbox(
                        id = ID_DISABLE_NOTIF,
                        label = "禁用通知",
                        checked = !snapshot.notificationsEnabled,
                        action = TrayAction.SetNotificationsEnabled(!snapshot.notificationsEnabled),
                    ),
                )
                if (snapshot.notificationsEnabled) {
                    add(
                        TrayMenuNode.Checkbox(
                            id = ID_DISABLE_AT_ALL,
                            label = "禁用全体通知",
                            checked = snapshot.disableAtAll,
                            action = TrayAction.SetDisableAtAll(!snapshot.disableAtAll),
                        ),
                    )
                }
            }
            add(
                TrayMenuNode.Submenu(
                    id = ID_NOTIFY_SUBMENU,
                    label = "通知设置",
                    children = notifyChildren,
                ),
            )

            add(
                TrayMenuNode.Checkbox(
                    id = ID_HIDE_TITLEBAR,
                    label = "隐藏标题栏",
                    checked = snapshot.titleBarHidden,
                    action = TrayAction.SetTitleBarHidden(!snapshot.titleBarHidden),
                ),
            )

            val statusChildren = TRAY_ONLINE_STATUS_ORDER.mapIndexed { index, status ->
                TrayMenuNode.Radio(
                    id = ID_STATUS_BASE + index,
                    label = status.label,
                    checked = snapshot.onlineStatus == status,
                    enabled = snapshot.isBridgeConnected,
                    action = TrayAction.SetOnlineStatus(status),
                )
            }
            add(
                TrayMenuNode.Submenu(
                    id = ID_STATUS_SUBMENU,
                    label = "在线状态",
                    enabled = snapshot.isBridgeConnected,
                    children = statusChildren,
                ),
            )

            add(TrayMenuNode.Separator(id = ID_SEP_BOTTOM))
            add(
                TrayMenuNode.Item(
                    id = ID_RESTART,
                    label = "重启",
                    action = TrayAction.Restart,
                ),
            )
            add(
                TrayMenuNode.Item(
                    id = ID_QUIT,
                    label = "退出",
                    action = TrayAction.Quit,
                ),
            )
        }
    }

    fun escapeDbusMenuLabel(label: String): String = label.replace("_", "__")
}

object TrayIconRenderer {
    private const val ICON_RESOURCE_PATH = "/icons/hikaria.png"
    private const val MAX_RENDERED_ICON_CACHE_ENTRIES = 8
    private const val MAX_NOTIFICATION_AVATAR_BYTES = 8L * 1024L * 1024L

    private val baseImage: BufferedImage by lazy {
        val loaded = runCatching {
            TrayIconRenderer::class.java.getResourceAsStream(ICON_RESOURCE_PATH)?.use { stream ->
                ImageIO.read(stream)
            }
        }.getOrNull()
        loaded ?: createFallbackIcon()
    }

    private val iconCacheLock = Any()
    private val renderedIconCache = object : LinkedHashMap<Long, BufferedImage>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, BufferedImage>?): Boolean =
            size > MAX_RENDERED_ICON_CACHE_ENTRIES
    }

    fun clearCache() {
        synchronized(iconCacheLock) {
            renderedIconCache.clear()
        }
    }

    internal fun cachedIconCountForTest(): Int = synchronized(iconCacheLock) { renderedIconCache.size }

    fun renderIcon(size: Int = 32, hasUnread: Boolean = false): BufferedImage {
        val targetSize = size.coerceAtLeast(16)
        val cacheKey = (targetSize.toLong() shl 1) or (if (hasUnread) 1L else 0L)
        synchronized(iconCacheLock) {
            renderedIconCache[cacheKey]?.let { return it }
        }
        val out = BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_ARGB)
        val g: Graphics2D = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.drawImage(baseImage, 0, 0, targetSize, targetSize, null)

            if (hasUnread) {
                val dotDiameter = (targetSize * 0.36).coerceAtLeast(6.0)
                val margin = (targetSize * 0.04).coerceAtLeast(1.0)
                val x = targetSize - dotDiameter - margin
                val y = targetSize - dotDiameter - margin
                val dot = Ellipse2D.Double(x, y, dotDiameter, dotDiameter)
                g.color = AwtColor(0xFF, 0x3B, 0x30, 0xFF)
                g.fill(dot)
                g.color = AwtColor(0xFF, 0xFF, 0xFF, 0xE6)
                g.stroke = BasicStroke((targetSize * 0.05f).coerceAtLeast(1.0f))
                g.draw(dot)
            }
        } finally {
            g.dispose()
        }
        synchronized(iconCacheLock) {
            renderedIconCache[cacheKey] = out
        }
        return out
    }

    private fun decodeDownsampledSquareAvatarViaSkia(bytes: ByteArray, targetSize: Int): BufferedImage? = runCatching {
        SkiaImage.makeFromEncoded(bytes).use { srcImg ->
            val srcW = srcImg.width
            val srcH = srcImg.height
            if (srcW <= 0 || srcH <= 0) return@runCatching null
            val crop = minOf(srcW, srcH)
            val sx = ((srcW - crop) / 2).toFloat()
            val sy = ((srcH - crop) / 2).toFloat()
            val info = ImageInfo.makeN32Premul(targetSize, targetSize)
            val bmp = SkiaBitmap().apply { allocPixels(info) }
            try {
                val canvas = SkiaCanvas(bmp)
                val paint = SkiaPaint().apply { isAntiAlias = true }
                try {
                    canvas.clear(0)
                    canvas.drawImageRect(
                        image = srcImg,
                        src = SkiaRect.makeXYWH(sx, sy, crop.toFloat(), crop.toFloat()),
                        dst = SkiaRect.makeWH(targetSize.toFloat(), targetSize.toFloat()),
                        samplingMode = SamplingMode.MITCHELL,
                        paint = paint,
                        strict = false,
                    )
                } finally {
                    paint.close()
                    canvas.close()
                }
                val dstInfo = ImageInfo(targetSize, targetSize, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
                val bgra = bmp.readPixels(dstInfo, targetSize * 4) ?: return@runCatching null
                val argb = IntArray(targetSize * targetSize)
                var byteIdx = 0
                for (i in argb.indices) {
                    val b = bgra[byteIdx++].toInt() and 0xFF
                    val gCh = bgra[byteIdx++].toInt() and 0xFF
                    val r = bgra[byteIdx++].toInt() and 0xFF
                    val a = bgra[byteIdx++].toInt() and 0xFF
                    argb[i] = (a shl 24) or (r shl 16) or (gCh shl 8) or b
                }
                val square = BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_ARGB)
                square.setRGB(0, 0, targetSize, targetSize, argb, 0, targetSize)
                square
            } finally {
                bmp.close()
            }
        }
    }.getOrNull()

    fun renderNotificationAvatarIcon(iconPath: String?, size: Int = 96): BufferedImage {
        val targetSize = size.coerceAtLeast(32)
        val decoded = iconPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isFile && it.length() in 1L..MAX_NOTIFICATION_AVATAR_BYTES }
            ?.let { file ->
                val rawBytes = runCatching { file.readBytes() }.getOrNull() ?: return@let null
                decodeDownsampledSquareAvatarViaSkia(rawBytes, targetSize)
                    ?: runCatching { DesktopPlatform.decodeImageBytesToBufferedImage(rawBytes) }.getOrNull()
            }
            ?.takeIf { it.width > 0 && it.height > 0 }
            ?: return renderIcon(size = targetSize, hasUnread = false)

        val crop = minOf(decoded.width, decoded.height)
        val sx = (decoded.width - crop) / 2
        val sy = (decoded.height - crop) / 2
        val out = BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_ARGB)
        val g: Graphics2D = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.composite = AlphaComposite.SrcOver
            g.clip = Ellipse2D.Double(0.0, 0.0, targetSize.toDouble(), targetSize.toDouble())
            g.drawImage(
                decoded,
                0,
                0,
                targetSize,
                targetSize,
                sx,
                sy,
                sx + crop,
                sy + crop,
                null,
            )
        } finally {
            g.dispose()
        }
        return out
    }

    fun toArgb32Bytes(image: BufferedImage): ByteArray {
        val w = image.width
        val h = image.height
        val pixels = IntArray(w * h)
        image.getRGB(0, 0, w, h, pixels, 0, w)
        val bytes = ByteArray(w * h * 4)
        var offset = 0
        for (argb in pixels) {
            bytes[offset++] = ((argb ushr 24) and 0xFF).toByte()
            bytes[offset++] = ((argb ushr 16) and 0xFF).toByte()
            bytes[offset++] = ((argb ushr 8) and 0xFF).toByte()
            bytes[offset++] = (argb and 0xFF).toByte()
        }
        return bytes
    }

    fun renderMacStatusBarPngBytes(sizePx: Int = 36, hasUnread: Boolean = false): ByteArray {
        val img = renderIcon(size = sizePx.coerceAtLeast(18), hasUnread = hasUnread)
        return ByteArrayOutputStream().use { baos ->
            ImageIO.write(img, "png", baos)
            baos.toByteArray()
        }
    }

    private fun createFallbackIcon(): BufferedImage {
        val img = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = AwtColor(0x1D, 0x9B, 0xF0, 0xFF)
            g.fillRoundRect(4, 4, 56, 56, 16, 16)
        } finally {
            g.dispose()
        }
        return img
    }
}
