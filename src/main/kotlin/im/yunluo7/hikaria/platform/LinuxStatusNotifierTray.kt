// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.platform

import org.freedesktop.dbus.DBusMatchRule
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.DBusSigHandler
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import java.util.Locale
import javax.swing.SwingUtilities

class IconPixmapStruct(
    @field:Position(0) @JvmField val width: Int,
    @field:Position(1) @JvmField val height: Int,
    @field:Position(2) @JvmField val bytes: ByteArray,
) : Struct()

class ToolTipStruct(
    @field:Position(0) @JvmField val iconName: String,
    @field:Position(1) @JvmField val iconPixmap: List<IconPixmapStruct>,
    @field:Position(2) @JvmField val title: String,
    @field:Position(3) @JvmField val description: String,
) : Struct()

class MenuLayoutStruct(
    @field:Position(0) @JvmField val id: Int,
    @field:Position(1) @JvmField val properties: Map<String, Variant<*>>,
    @field:Position(2) @JvmField val children: List<Variant<*>>,
) : Struct()

class DBusPairTuple<A, B>(
    @field:Position(0) @JvmField val first: A,
    @field:Position(1) @JvmField val second: B,
) : Tuple()

class GroupPropertyStruct(
    @field:Position(0) @JvmField val id: Int,
    @field:Position(1) @JvmField val properties: Map<String, Variant<*>>,
) : Struct()

class EventGroupStruct(
    @field:Position(0) @JvmField val id: Int,
    @field:Position(1) @JvmField val eventId: String,
    @field:Position(2) @JvmField val data: Variant<*>,
    @field:Position(3) @JvmField val timestamp: UInt32,
) : Struct()

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItem : DBusInterface {
    fun ContextMenu(x: Int, y: Int)
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)

    class NewTitle(path: String) : DBusSignal(path)
    class NewIcon(path: String) : DBusSignal(path)
    class NewToolTip(path: String) : DBusSignal(path)
    class NewStatus(path: String, @JvmField val status: String) : DBusSignal(path, status)
}

@DBusInterfaceName("com.canonical.dbusmenu")
interface DBusMenu : DBusInterface {
    fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: List<String>): DBusPairTuple<UInt32, MenuLayoutStruct>
    fun GetGroupProperties(ids: List<Int>, propertyNames: List<String>): List<GroupPropertyStruct>
    fun GetProperty(id: Int, name: String): Variant<*>
    fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32)
    fun EventGroup(events: List<EventGroupStruct>): List<Int>
    fun AboutToShow(id: Int): Boolean
    fun AboutToShowGroup(ids: List<Int>): DBusPairTuple<List<Int>, List<Int>>

    class LayoutUpdated(
        path: String,
        @JvmField val revision: UInt32,
        @JvmField val parent: Int,
    ) : DBusSignal(path, revision, parent)
}

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcher : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

class LinuxStatusNotifierTray {
    private val lock = Any()

    @Volatile
    private var connection: DBusConnection? = null

    @Volatile
    private var serviceName: String = ""

    @Volatile
    private var onActionCallback: (TrayAction) -> Unit = {}

    private var nameOwnerHandler: AutoCloseable? = null

    private var currentSnapshot: TraySnapshot? = null
    private var revision: Long = 1L
    private var menuNodesById: Map<Int, TrayMenuNode> = emptyMap()
    private var menuActionsById: Map<Int, TrayAction> = emptyMap()
    private var menuChildrenById: Map<Int, List<Int>> = emptyMap()
    private var menuPropsById: Map<Int, Map<String, Variant<*>>> = emptyMap()
    private var currentHasUnread: Boolean = false
    private var currentTooltip: TrayTooltip = TrayTooltip("Hikaria 琉光", "Hikaria 琉光")

    private val normalPixmaps: List<IconPixmapStruct> by lazy { buildPixmaps(hasUnread = false) }
    private val unreadPixmaps: List<IconPixmapStruct> by lazy { buildPixmaps(hasUnread = true) }

    fun start(
        initialSnapshot: TraySnapshot,
        onAction: (TrayAction) -> Unit,
    ): Boolean {
        if (!isLinuxOs()) return false
        synchronized(lock) {
            if (connection != null) return true
            onActionCallback = onAction
            rebuildMenuStateLocked(initialSnapshot)
            currentHasUnread = initialSnapshot.totalUnread > 0
            currentTooltip = DesktopTrayMenuBuilder.buildTooltip(initialSnapshot)

            val conn = runCatching {
                DBusConnectionBuilder.forSessionBus().withShared(false).build()
            }.onFailure { err ->
                System.err.println("[HikariaTray] Failed to connect session D-Bus: ${err::class.java.simpleName}: ${err.message}")
            }.getOrNull() ?: return false

            return try {
                val dbusProxy = conn.getRemoteObject(
                    "org.freedesktop.DBus",
                    "/org/freedesktop/DBus",
                    DBus::class.java,
                    false,
                )
                val hasWatcher = runCatching { dbusProxy.NameHasOwner(WATCHER_SERVICE) }.getOrDefault(false)
                if (!hasWatcher) {
                    runCatching { conn.close() }
                    return false
                }

                val requestedBusName = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"
                val activeName = runCatching {
                    conn.requestBusName(requestedBusName)
                    requestedBusName
                }.getOrElse { conn.uniqueName }

                serviceName = activeName
                connection = conn

                conn.exportObject(SNI_OBJECT_PATH, StatusNotifierItemImpl())
                conn.exportObject(MENU_OBJECT_PATH, DBusMenuImpl())

                registerWithWatcher(conn, activeName)

                nameOwnerHandler = runCatching {
                    val rule = DBusMatchRule(
                        "signal",
                        "org.freedesktop.DBus",
                        "NameOwnerChanged",
                        "/org/freedesktop/DBus",
                    )
                    conn.addGenericSigHandler(rule, DBusSigHandler { sig ->
                        if (sig is DBus.NameOwnerChanged && sig.name == WATCHER_SERVICE && sig.newOwner.isNotBlank()) {
                            registerWithWatcher(conn, activeName)
                        }
                    })
                }.getOrNull()

                true
            } catch (t: Throwable) {
                System.err.println("[HikariaTray] Failed to start StatusNotifierItem: ${t::class.java.simpleName}: ${t.message}")
                close()
                false
            }
        }
    }

    fun update(snapshot: TraySnapshot) {
        val conn = connection ?: return
        var emitLayoutRev: UInt32? = null
        var emitIcon = false
        var emitTooltip = false

        synchronized(lock) {
            if (currentSnapshot == snapshot) return
            rebuildMenuStateLocked(snapshot)
            revision += 1L
            emitLayoutRev = UInt32(revision and 0xFFFFFFFFL)

            val nextHasUnread = snapshot.totalUnread > 0
            if (nextHasUnread != currentHasUnread) {
                currentHasUnread = nextHasUnread
                emitIcon = true
            }

            val nextTooltip = DesktopTrayMenuBuilder.buildTooltip(snapshot)
            if (nextTooltip != currentTooltip) {
                currentTooltip = nextTooltip
                emitTooltip = true
            }
        }

        emitLayoutRev?.let { rev ->
            runCatching {
                conn.sendMessage(DBusMenu.LayoutUpdated(MENU_OBJECT_PATH, rev, 0))
            }
        }
        if (emitIcon) {
            runCatching {
                conn.sendMessage(StatusNotifierItem.NewIcon(SNI_OBJECT_PATH))
            }
        }
        if (emitTooltip) {
            runCatching {
                conn.sendMessage(StatusNotifierItem.NewToolTip(SNI_OBJECT_PATH))
            }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching { nameOwnerHandler?.close() }
            nameOwnerHandler = null
            val conn = connection ?: return
            connection = null
            runCatching { conn.unExportObject(SNI_OBJECT_PATH) }
            runCatching { conn.unExportObject(MENU_OBJECT_PATH) }
            if (serviceName.startsWith("org.kde.StatusNotifierItem-")) {
                runCatching { conn.releaseBusName(serviceName) }
            }
            serviceName = ""
            runCatching { conn.close() }
        }
    }

    private fun registerWithWatcher(conn: DBusConnection, busName: String) {
        runCatching {
            val watcher = conn.getRemoteObject(
                WATCHER_SERVICE,
                WATCHER_PATH,
                StatusNotifierWatcher::class.java,
                false,
            )
            watcher.RegisterStatusNotifierItem(busName)
        }
    }

    private fun dispatchAction(action: TrayAction) {
        val callback = onActionCallback
        SwingUtilities.invokeLater {
            callback(action)
        }
    }

    private fun rebuildMenuStateLocked(snapshot: TraySnapshot) {
        currentSnapshot = snapshot
        val topNodes = DesktopTrayMenuBuilder.buildMenu(snapshot)
        val nodes = linkedMapOf<Int, TrayMenuNode>()
        val actions = linkedMapOf<Int, TrayAction>()
        val children = linkedMapOf<Int, List<Int>>()
        val props = linkedMapOf<Int, Map<String, Variant<*>>>()

        props[0] = mapOf(
            "children-display" to Variant("submenu"),
        )
        children[0] = topNodes.map { it.id }

        fun visit(node: TrayMenuNode) {
            nodes[node.id] = node
            props[node.id] = buildNodeProperties(node)
            when (node) {
                is TrayMenuNode.Item -> {
                    node.action?.let { actions[node.id] = it }
                }
                is TrayMenuNode.Checkbox -> {
                    actions[node.id] = node.action
                }
                is TrayMenuNode.Radio -> {
                    actions[node.id] = node.action
                }
                is TrayMenuNode.Submenu -> {
                    children[node.id] = node.children.map { it.id }
                    node.children.forEach(::visit)
                }
                is TrayMenuNode.Separator -> Unit
            }
        }

        topNodes.forEach(::visit)
        menuNodesById = nodes
        menuActionsById = actions
        menuChildrenById = children
        menuPropsById = props
    }

    private fun buildNodeProperties(node: TrayMenuNode): Map<String, Variant<*>> = when (node) {
        is TrayMenuNode.Item -> mapOf(
            "label" to Variant(DesktopTrayMenuBuilder.escapeDbusMenuLabel(node.label)),
            "enabled" to Variant(node.enabled),
            "visible" to Variant(true),
        )
        is TrayMenuNode.Checkbox -> mapOf(
            "label" to Variant(DesktopTrayMenuBuilder.escapeDbusMenuLabel(node.label)),
            "enabled" to Variant(node.enabled),
            "visible" to Variant(true),
            "toggle-type" to Variant("checkmark"),
            "toggle-state" to Variant(if (node.checked) 1 else 0),
        )
        is TrayMenuNode.Radio -> mapOf(
            "label" to Variant(DesktopTrayMenuBuilder.escapeDbusMenuLabel(node.label)),
            "enabled" to Variant(node.enabled),
            "visible" to Variant(true),
            "toggle-type" to Variant("radio"),
            "toggle-state" to Variant(if (node.checked) 1 else 0),
        )
        is TrayMenuNode.Submenu -> mapOf(
            "label" to Variant(DesktopTrayMenuBuilder.escapeDbusMenuLabel(node.label)),
            "enabled" to Variant(node.enabled),
            "visible" to Variant(true),
            "children-display" to Variant("submenu"),
        )
        is TrayMenuNode.Separator -> mapOf(
            "type" to Variant("separator"),
            "visible" to Variant(true),
        )
    }

    private fun buildLayoutStructLocked(
        nodeId: Int,
        recursionDepth: Int,
        propertyNames: List<String>,
    ): MenuLayoutStruct {
        val rawProps = menuPropsById[nodeId].orEmpty()
        val filteredProps = if (propertyNames.isEmpty()) {
            rawProps
        } else {
            val wanted = propertyNames.toHashSet()
            rawProps.filterKeys { it in wanted }
        }
        val childIds = if (recursionDepth == 0) emptyList() else menuChildrenById[nodeId].orEmpty()
        val nextDepth = if (recursionDepth < 0) -1 else recursionDepth - 1
        val childVariants = childIds.map { childId ->
            Variant(buildLayoutStructLocked(childId, nextDepth, propertyNames), MENU_LAYOUT_SIGNATURE)
        }
        return MenuLayoutStruct(
            id = nodeId,
            properties = filteredProps,
            children = childVariants,
        )
    }

    private fun buildPixmaps(hasUnread: Boolean): List<IconPixmapStruct> {
        val sizes = listOf(32, 64)
        return sizes.map { size ->
            val img = TrayIconRenderer.renderIcon(size = size, hasUnread = hasUnread)
            IconPixmapStruct(size, size, TrayIconRenderer.toArgb32Bytes(img))
        }
    }

    private fun currentSniProperties(): Map<String, Variant<*>> = synchronized(lock) {
        val pixmaps = if (currentHasUnread) unreadPixmaps else normalPixmaps
        val tip = currentTooltip
        val tooltipStruct = ToolTipStruct(
            iconName = "",
            iconPixmap = emptyList(),
            title = tip.title,
            description = tip.description,
        )
        mapOf(
            "Category" to Variant("Communications"),
            "Id" to Variant("hikaria-desktop"),
            "Title" to Variant("Hikaria 琉光"),
            "Status" to Variant("Active"),
            "WindowId" to Variant(UInt32(0L)),
            "IconName" to Variant(""),
            "IconPixmap" to Variant(pixmaps, "a(iiay)"),
            "OverlayIconName" to Variant(""),
            "OverlayIconPixmap" to Variant(emptyList<IconPixmapStruct>(), "a(iiay)"),
            "AttentionIconName" to Variant(""),
            "AttentionIconPixmap" to Variant(emptyList<IconPixmapStruct>(), "a(iiay)"),
            "AttentionMovieName" to Variant(""),
            "IconThemePath" to Variant(""),
            "ItemIsMenu" to Variant(false),
            "Menu" to Variant(DBusPath(MENU_OBJECT_PATH)),
            "ToolTip" to Variant(tooltipStruct, "(sa(iiay)ss)"),
        )
    }

    private fun currentMenuProperties(): Map<String, Variant<*>> = synchronized(lock) {
        mapOf(
            "Version" to Variant(UInt32(3L)),
            "TextDirection" to Variant("ltr"),
            "Status" to Variant("normal"),
            "IconThemePath" to Variant(emptyList<String>(), "as"),
        )
    }

    private inner class StatusNotifierItemImpl : StatusNotifierItem, Properties {
        override fun isRemote(): Boolean = false
        override fun getObjectPath(): String = SNI_OBJECT_PATH

        override fun ContextMenu(x: Int, y: Int) = Unit

        override fun Activate(x: Int, y: Int) {
            dispatchAction(TrayAction.ShowWindow)
        }

        override fun SecondaryActivate(x: Int, y: Int) {
            dispatchAction(TrayAction.ShowWindow)
        }

        override fun Scroll(delta: Int, orientation: String) = Unit

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val props = GetAll(interfaceName)
            val v = props[propertyName] ?: throw IllegalArgumentException("Unknown property $interfaceName.$propertyName")
            return v.value as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> {
            if (interfaceName.isNotBlank() && interfaceName != SNI_INTERFACE) {
                return emptyMap()
            }
            return currentSniProperties()
        }
    }

    private inner class DBusMenuImpl : DBusMenu, Properties {
        override fun isRemote(): Boolean = false
        override fun getObjectPath(): String = MENU_OBJECT_PATH

        override fun GetLayout(
            parentId: Int,
            recursionDepth: Int,
            propertyNames: List<String>,
        ): DBusPairTuple<UInt32, MenuLayoutStruct> {
            return synchronized(lock) {
                val layout = buildLayoutStructLocked(
                    nodeId = parentId,
                    recursionDepth = recursionDepth,
                    propertyNames = propertyNames,
                )
                DBusPairTuple(UInt32(revision and 0xFFFFFFFFL), layout)
            }
        }

        override fun GetGroupProperties(ids: List<Int>, propertyNames: List<String>): List<GroupPropertyStruct> {
            return synchronized(lock) {
                val wanted = propertyNames.toHashSet()
                ids.mapNotNull { id ->
                    val raw = menuPropsById[id] ?: return@mapNotNull null
                    val filtered = if (wanted.isEmpty()) raw else raw.filterKeys { it in wanted }
                    GroupPropertyStruct(id, filtered)
                }
            }
        }

        override fun GetProperty(id: Int, name: String): Variant<*> {
            return synchronized(lock) {
                menuPropsById[id]?.get(name) ?: Variant("")
            }
        }

        override fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32) {
            if (eventId != "clicked") return
            val action = synchronized(lock) { menuActionsById[id] } ?: return
            dispatchAction(action)
        }

        override fun EventGroup(events: List<EventGroupStruct>): List<Int> {
            events.forEach { ev ->
                Event(ev.id, ev.eventId, ev.data, ev.timestamp)
            }
            return emptyList()
        }

        override fun AboutToShow(id: Int): Boolean = false

        override fun AboutToShowGroup(ids: List<Int>): DBusPairTuple<List<Int>, List<Int>> =
            DBusPairTuple(emptyList(), emptyList())

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val v = GetAll(interfaceName)[propertyName]
                ?: throw IllegalArgumentException("Unknown property $interfaceName.$propertyName")
            return v.value as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> {
            if (interfaceName.isNotBlank() && interfaceName != DBUS_MENU_INTERFACE) {
                return emptyMap()
            }
            return currentMenuProperties()
        }
    }

    companion object {
        private const val WATCHER_SERVICE = "org.kde.StatusNotifierWatcher"
        private const val WATCHER_PATH = "/StatusNotifierWatcher"
        private const val SNI_INTERFACE = "org.kde.StatusNotifierItem"
        private const val DBUS_MENU_INTERFACE = "com.canonical.dbusmenu"
        private const val SNI_OBJECT_PATH = "/StatusNotifierItem"
        private const val MENU_OBJECT_PATH = "/MenuBar"
        private const val MENU_LAYOUT_SIGNATURE = "(ia{sv}av)"

        fun isLinuxOs(): Boolean {
            val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
            return os.contains("linux") || os.contains("nix")
        }
    }
}
