// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform.macos

import im.yunluo7.hikaria.platform.DesktopTrayMenuBuilder
import im.yunluo7.hikaria.platform.TrayAction
import im.yunluo7.hikaria.platform.TrayIconRenderer
import im.yunluo7.hikaria.platform.TrayMenuNode
import im.yunluo7.hikaria.platform.TraySnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

object MacOsTrayMenuCodec {
    data class EncodedMenu(
        val json: String,
        val actionsById: Map<Int, TrayAction>,
    )

    fun serializeMenu(nodes: List<TrayMenuNode>): EncodedMenu {
        val actions = linkedMapOf<Int, TrayAction>()

        fun encodeNodes(list: List<TrayMenuNode>): JSONArray = JSONArray().apply {
            for (node in list) {
                val obj = JSONObject()
                when (node) {
                    is TrayMenuNode.Item -> {
                        val action = node.action
                        val enabled = node.enabled && action != null
                        if (enabled) {
                            actions[node.id] = action
                        }
                        obj.put("id", node.id)
                        obj.put("type", "item")
                        obj.put("label", node.label)
                        obj.put("enabled", enabled)
                    }

                    is TrayMenuNode.Checkbox -> {
                        if (node.enabled) {
                            actions[node.id] = node.action
                        }
                        obj.put("id", node.id)
                        obj.put("type", "checkbox")
                        obj.put("label", node.label)
                        obj.put("enabled", node.enabled)
                        obj.put("checked", node.checked)
                    }

                    is TrayMenuNode.Radio -> {
                        if (node.enabled) {
                            actions[node.id] = node.action
                        }
                        obj.put("id", node.id)
                        obj.put("type", "radio")
                        obj.put("label", node.label)
                        obj.put("enabled", node.enabled)
                        obj.put("checked", node.checked)
                    }

                    is TrayMenuNode.Submenu -> {
                        val childrenArr = encodeNodes(node.children)
                        obj.put("id", node.id)
                        obj.put("type", "submenu")
                        obj.put("label", node.label)
                        obj.put("enabled", node.enabled && childrenArr.length() > 0)
                        obj.put("children", childrenArr)
                    }

                    is TrayMenuNode.Separator -> {
                        obj.put("id", node.id)
                        obj.put("type", "separator")
                    }
                }
                put(obj)
            }
        }

        return EncodedMenu(
            json = encodeNodes(nodes).toString(),
            actionsById = actions,
        )
    }

    fun formatDockBadge(totalUnread: Int): String = when {
        totalUnread <= 0 -> ""
        totalUnread > 999 -> "999+"
        else -> totalUnread.toString()
    }
}

class MacOsStatusBarTray {
    private val started = AtomicBoolean(false)

    @Volatile
    private var onAction: (TrayAction) -> Unit = {}

    @Volatile
    private var actionsById: Map<Int, TrayAction> = emptyMap()

    private var lastHasUnread: Boolean? = null
    private var lastTooltipText: String = ""
    private var lastMenuJson: String = ""
    private var lastDockBadge: String? = null

    private val normalPng2x: ByteArray by lazy { TrayIconRenderer.renderMacStatusBarPngBytes(36, hasUnread = false) }
    private val normalPng3x: ByteArray by lazy { TrayIconRenderer.renderMacStatusBarPngBytes(54, hasUnread = false) }
    private val unreadPng2x: ByteArray by lazy { TrayIconRenderer.renderMacStatusBarPngBytes(36, hasUnread = true) }
    private val unreadPng3x: ByteArray by lazy { TrayIconRenderer.renderMacStatusBarPngBytes(54, hasUnread = true) }

    fun start(
        initialSnapshot: TraySnapshot,
        onAction: (TrayAction) -> Unit,
    ): Boolean {
        if (!MacOsNativeBridge.isAvailable()) return false
        if (started.get()) return true
        this.onAction = onAction
        val ok = MacOsNativeBridge.trayInit { nodeId ->
            val action = actionsById[nodeId] ?: return@trayInit
            val handler = this.onAction
            SwingUtilities.invokeLater { handler(action) }
        }
        if (!ok) return false
        started.set(true)
        update(initialSnapshot)
        return true
    }

    fun update(snapshot: TraySnapshot) {
        if (!started.get()) return

        val hasUnread = snapshot.totalUnread > 0
        val tooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
        val tooltipText = "${tooltip.title}\n${tooltip.description}"
        if (lastHasUnread != hasUnread || lastTooltipText != tooltipText) {
            lastHasUnread = hasUnread
            lastTooltipText = tooltipText
            val png2x = if (hasUnread) unreadPng2x else normalPng2x
            val png3x = if (hasUnread) unreadPng3x else normalPng3x
            MacOsNativeBridge.traySetIcon(png2x, png3x, tooltipText)
        }

        val encoded = MacOsTrayMenuCodec.serializeMenu(DesktopTrayMenuBuilder.buildMenu(snapshot))
        actionsById = encoded.actionsById
        if (encoded.json != lastMenuJson) {
            lastMenuJson = encoded.json
            MacOsNativeBridge.trayUpdateMenu(encoded.json)
        }

        val badge = MacOsTrayMenuCodec.formatDockBadge(snapshot.totalUnread)
        if (badge != lastDockBadge) {
            lastDockBadge = badge
            MacOsNativeBridge.setDockBadge(badge)
        }
    }

    fun requestAttention(critical: Boolean = false) {
        if (!started.get()) return
        MacOsNativeBridge.requestUserAttention(critical)
    }

    fun close() {
        if (!started.compareAndSet(true, false)) return
        actionsById = emptyMap()
        lastHasUnread = null
        lastTooltipText = ""
        lastMenuJson = ""
        lastDockBadge = null
        MacOsNativeBridge.setDockBadge("")
        MacOsNativeBridge.trayDestroy()
    }
}
