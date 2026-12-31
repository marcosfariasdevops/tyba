package io.gitlab.marcosfariasdev.tyba.desktop.tray

import io.gitlab.marcosfariasdev.tyba.desktop.openSessionBus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.DBusMemberName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/** The StatusNotifierItem methods a host calls on a click or scroll. */
@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItemInterface : DBusInterface {
    @DBusMemberName("Activate")
    fun activate(x: Int, y: Int)

    @DBusMemberName("SecondaryActivate")
    fun secondaryActivate(x: Int, y: Int)

    @DBusMemberName("ContextMenu")
    fun contextMenu(x: Int, y: Int)

    @DBusMemberName("Scroll")
    fun scroll(delta: Int, orientation: String)
}

/** The watcher the panel runs; an item registers itself here to appear. */
@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcher : DBusInterface {
    @DBusMemberName("RegisterStatusNotifierItem")
    fun registerStatusNotifierItem(service: String)
}

/** The desktop's notification daemon. */
@DBusInterfaceName("org.freedesktop.Notifications")
@JvmSuppressWildcards
interface Notifications : DBusInterface {
    @DBusMemberName("Notify")
    fun notify(appName: String, replacesId: UInt32, appIcon: String, summary: String, body: String, actions: List<String>, hints: Map<String, Variant<*>>, timeout: Int): UInt32
}

/** The item's tooltip, D-Bus `(sa(iiay)ss)`: icon name, icon pixmaps, title, text. */
class ToolTip(
    @field:Position(0) @JvmField val iconName: String,
    @field:Position(1) @JvmField val iconPixmaps: List<IconPixmap>,
    @field:Position(2) @JvmField val title: String,
    @field:Position(3) @JvmField val text: String,
) : Struct()

internal const val ITEM_PATH = "/StatusNotifierItem"
private const val ITEM_INTERFACE = "org.kde.StatusNotifierItem"
private const val WATCHER = "org.kde.StatusNotifierWatcher"
private const val PIXMAPS = "a(iiay)"

/** The tray item's exported object: icon, title and tooltip, with a click calling [onActivate]. */
internal class StatusNotifierItem(private val id: String, private val title: String, private val pixmaps: List<IconPixmap>, private val onActivate: () -> Unit) :
    StatusNotifierItemInterface,
    Properties {
    override fun getObjectPath() = ITEM_PATH

    override fun activate(x: Int, y: Int) = onActivate()

    override fun secondaryActivate(x: Int, y: Int) = onActivate()

    override fun contextMenu(x: Int, y: Int) {}

    override fun scroll(delta: Int, orientation: String) {}

    private fun all(): Map<String, Variant<*>> = mapOf(
        "Category" to Variant("ApplicationStatus"),
        "Id" to Variant(id),
        "Title" to Variant(title),
        "Status" to Variant("Active"),
        "WindowId" to Variant(0),
        "IconName" to Variant(""),
        "IconPixmap" to Variant(pixmaps, PIXMAPS),
        "OverlayIconName" to Variant(""),
        "OverlayIconPixmap" to Variant(emptyList<IconPixmap>(), PIXMAPS),
        "AttentionIconName" to Variant(""),
        "AttentionIconPixmap" to Variant(emptyList<IconPixmap>(), PIXMAPS),
        "AttentionMovieName" to Variant(""),
        "ToolTip" to Variant(ToolTip("", pixmaps, title, ""), "(s${PIXMAPS}ss)"),
        // why: false, so a left click is Activate (show the window) and only a right click opens the menu
        "ItemIsMenu" to Variant(false),
        "Menu" to Variant(DBusPath(MENU_PATH), "o"),
    )

    // why: D-Bus Properties.Get is generic and the caller picks A; the map holds each property with the type the interface declares
    @Suppress("UNCHECKED_CAST")
    override fun <A : Any?> Get(interfaceName: String, propertyName: String): A = all()[propertyName] as A

    override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = throw UnsupportedOperationException("read-only")

    override fun GetAll(interfaceName: String): Map<String, Variant<*>> = if (interfaceName == ITEM_INTERFACE) all() else emptyMap()
}

/**
 * A native tray icon: a StatusNotifierItem with a dbusmenu, on its own session-bus connection. It shows while open and goes away on
 * [close], since the watcher drops an item whose bus name vanishes.
 */
class SniTray private constructor(private val connection: DBusConnection, private val menu: DbusMenu) : AutoCloseable {
    /** Replaces the menu's rows and tells the host to redraw, with LayoutUpdated; nothing is sent when the rows look the same. */
    internal fun update(entries: List<MenuEntry>) {
        val revision = menu.update(entries) ?: return
        connection.sendMessage(DbusMenuInterface.LayoutUpdated(MENU_PATH, revision, 0))
    }

    /** Posts a desktop notification over this tray's connection. */
    fun notify(summary: String, body: String) {
        connection.getRemoteObject("org.freedesktop.Notifications", "/org/freedesktop/Notifications", Notifications::class.java)
            .notify("Tyba", UInt32(0), "io.gitlab.marcosfariasdev.tyba", summary, body, emptyList(), emptyMap(), -1)
    }

    override fun close() = connection.close()

    companion object {
        /** Whether the session bus has a StatusNotifierWatcher, so a native item can show; false with no session bus. */
        fun watcherPresent(os: DesktopOs = DesktopOs.current()): Boolean = runCatching { openSessionBus(os).use { it.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java).NameHasOwner(WATCHER) } }
            .getOrDefault(false)

        /** Exports the item and its [menu] on a new connection without registering it, so nothing shows yet. */
        internal fun export(title: String, pixmaps: List<IconPixmap>, menu: List<MenuEntry>, onActivate: () -> Unit): Pair<SniTray, String> {
            val connection = openSessionBus()
            val dbusMenu = DbusMenu(menu)
            var exported = false
            try {
                connection.exportObject(ITEM_PATH, StatusNotifierItem("tyba", title, pixmaps, onActivate))
                connection.exportObject(MENU_PATH, dbusMenu)
                exported = true
            } finally {
                // why: closes the connection when the export did not finish, whatever ended it, and the failure goes on to the caller
                if (!exported) connection.close()
            }
            return SniTray(connection, dbusMenu) to connection.uniqueName
        }

        /**
         * Shows the item in the panel with [menu] as its right-click menu; a left click calls [onActivate].
         * Throws when there is no session bus or watcher, for the caller to fall back to the AWT tray.
         */
        internal fun show(title: String, pixmaps: List<IconPixmap>, menu: List<MenuEntry>, onActivate: () -> Unit): SniTray {
            val (tray, name) = export(title, pixmaps, menu, onActivate)
            var registered = false
            try {
                // why: registering by unique name (the watcher looks for /StatusNotifierItem on it) needs no --own-name in the Flatpak, and closing the connection unregisters
                tray.connection.getRemoteObject(WATCHER, "/StatusNotifierWatcher", StatusNotifierWatcher::class.java).registerStatusNotifierItem(name)
                registered = true
            } finally {
                // why: closes the tray when the registration did not finish, whatever ended it, and the failure goes on to the caller
                if (!registered) tray.close()
            }
            return tray
        }
    }
}
