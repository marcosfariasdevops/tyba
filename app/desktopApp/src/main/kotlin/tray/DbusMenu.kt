package io.gitlab.marcosfariasdev.tyba.desktop.tray

import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.DBusMemberName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

/** One row of the tray menu; a [label] of null is a separator, and a disabled row is greyed out and ignores clicks. */
internal class MenuEntry(val id: Int, val label: String?, val enabled: Boolean = true, val onClick: () -> Unit = {})

/** A dbusmenu layout node, D-Bus `(ia{sv}av)`: id, properties, children wrapped in variants of the same type. */
@JvmSuppressWildcards
class MenuNode(
    @field:Position(0) @JvmField val id: Int,
    @field:Position(1) @JvmField val properties: Map<String, Variant<*>>,
    @field:Position(2) @JvmField val children: List<Variant<*>>,
) : Struct()

/** A two-value method reply; generic because dbus-java reads a reply's D-Bus types from the return type's arguments, not its field types. */
class Reply<A, B>(@field:Position(0) @JvmField val first: A, @field:Position(1) @JvmField val second: B) : Tuple()

/** One entry of GetGroupProperties' reply, `(ia{sv})`. */
@JvmSuppressWildcards
class ItemProperties(@field:Position(0) @JvmField val id: Int, @field:Position(1) @JvmField val properties: Map<String, Variant<*>>) : Struct()

/** One event of EventGroup, `(isvu)`. */
class MenuEvent(
    @field:Position(0) @JvmField val id: Int,
    @field:Position(1) @JvmField val eventId: String,
    @field:Position(2) @JvmField val data: Variant<*>,
    @field:Position(3) @JvmField val timestamp: UInt32,
) : Struct()

/** The com.canonical.dbusmenu methods a StatusNotifierHost calls to draw and drive the item's menu. */
@DBusInterfaceName("com.canonical.dbusmenu")
@JvmSuppressWildcards
interface DbusMenuInterface : DBusInterface {
    /** The layout revision and the node [parentId] with its children. */
    @DBusMemberName("GetLayout")
    fun getLayout(parentId: Int, recursionDepth: Int, propertyNames: List<String>): Reply<UInt32, MenuNode>

    @DBusMemberName("GetGroupProperties")
    fun getGroupProperties(ids: List<Int>, propertyNames: List<String>): List<ItemProperties>

    @DBusMemberName("GetProperty")
    fun getProperty(id: Int, name: String): Variant<*>

    @DBusMemberName("Event")
    fun event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32)

    @DBusMemberName("EventGroup")
    fun eventGroup(events: List<MenuEvent>): List<Int>

    @DBusMemberName("AboutToShow")
    fun aboutToShow(id: Int): Boolean

    /** The ids to update and the ids not found. */
    @DBusMemberName("AboutToShowGroup")
    fun aboutToShowGroup(ids: List<Int>): Reply<List<Int>, List<Int>>

    /** Sent when the layout changed: the host asks for [parent]'s children again. */
    class LayoutUpdated(path: String, val revision: UInt32, val parent: Int) : DBusSignal(path, revision, parent)
}

internal const val MENU_PATH = "/MenuBar"
private const val MENU_INTERFACE = "com.canonical.dbusmenu"
private const val NODE_SIGNATURE = "(ia{sv}av)"

/** The properties dbusmenu reads for [entry]; an underscore is doubled, since a single one marks a mnemonic. */
internal fun menuProperties(entry: MenuEntry): Map<String, Variant<*>> = when (entry.label) {
    null -> mapOf("type" to Variant("separator"))
    else -> mapOf("label" to Variant(entry.label.replace("_", "__")), "enabled" to Variant(entry.enabled), "visible" to Variant(true))
}

/** The whole menu as one dbusmenu tree: root 0 with [entries] as its children. */
internal fun menuLayout(entries: List<MenuEntry>): MenuNode = MenuNode(0, mapOf("children-display" to Variant("submenu")), entries.map { Variant(MenuNode(it.id, menuProperties(it), emptyList()), NODE_SIGNATURE) })

/** The tray menu over D-Bus: [entries] and a layout revision that [update] bumps whenever the rows change. */
internal class DbusMenu(entries: List<MenuEntry>) :
    DbusMenuInterface,
    Properties {
    private class Layout(val entries: List<MenuEntry>, val revision: Int)

    @Volatile private var layout = Layout(entries, 1)
    private val entries get() = layout.entries

    override fun getObjectPath() = MENU_PATH

    /** Replaces the rows; the new revision, or null when nothing a host would draw changed (then no LayoutUpdated is due). */
    @Synchronized
    fun update(next: List<MenuEntry>): UInt32? {
        val now = layout
        if (next.map { it.id to menuProperties(it) } == now.entries.map { it.id to menuProperties(it) }) {
            layout = Layout(next, now.revision)
            return null
        }
        layout = Layout(next, now.revision + 1)
        return UInt32(now.revision + 1L)
    }

    override fun getLayout(parentId: Int, recursionDepth: Int, propertyNames: List<String>): Reply<UInt32, MenuNode> {
        val current = layout
        val root = menuLayout(current.entries)
        val node = if (parentId == 0) root else current.entries.firstOrNull { it.id == parentId }?.let { MenuNode(it.id, menuProperties(it), emptyList()) } ?: root
        return Reply(UInt32(current.revision.toLong()), node)
    }

    override fun getGroupProperties(ids: List<Int>, propertyNames: List<String>): List<ItemProperties> = entries.filter { ids.isEmpty() || it.id in ids }.map { ItemProperties(it.id, menuProperties(it)) }

    override fun getProperty(id: Int, name: String): Variant<*> = entries.firstOrNull { it.id == id }?.let { menuProperties(it)[name] } ?: Variant("")

    override fun event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32) {
        if (eventId == "clicked") entries.firstOrNull { it.id == id }?.takeIf { it.enabled }?.onClick?.invoke()
    }

    override fun eventGroup(events: List<MenuEvent>): List<Int> {
        events.forEach { event(it.id, it.eventId, it.data, it.timestamp) }
        return events.map { it.id }.filter { id -> entries.none { it.id == id } }
    }

    override fun aboutToShow(id: Int) = false

    override fun aboutToShowGroup(ids: List<Int>): Reply<List<Int>, List<Int>> = Reply(emptyList(), emptyList())

    private fun all(): Map<String, Variant<*>> = mapOf(
        "Version" to Variant(UInt32(3)),
        "TextDirection" to Variant("ltr"),
        "Status" to Variant("normal"),
        "IconThemePath" to Variant(emptyList<String>(), "as"),
    )

    // why: D-Bus Properties.Get is generic and the caller picks A; the map holds each property with the type the interface declares
    @Suppress("UNCHECKED_CAST")
    override fun <A : Any?> Get(interfaceName: String, propertyName: String): A = all()[propertyName] as A

    override fun <A : Any?> Set(interfaceName: String, propertyName: String, value: A) = throw UnsupportedOperationException("read-only")

    override fun GetAll(interfaceName: String): Map<String, Variant<*>> = if (interfaceName == MENU_INTERFACE) all() else emptyMap()
}
