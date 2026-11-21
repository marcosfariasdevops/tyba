package io.gitlab.marcosfariasdev.tyba.desktop.tray

import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DbusMenuTest {
    private val clicks = mutableListOf<String>()
    private val entries = listOf(
        MenuEntry(1, "Open") { clicks += "open" },
        MenuEntry(2, "Re_fresh") { clicks += "refresh" },
        MenuEntry(3, null),
        MenuEntry(4, "Quit") { clicks += "quit" },
    )

    @Test fun layoutIsOpenRefreshSeparatorQuitUnderTheRoot() {
        val root = DbusMenu(entries).GetLayout(0, -1, emptyList()).second
        assertEquals(0, root.id)
        assertEquals("submenu", root.properties["children-display"]?.value)
        val children = root.children.map { it.value as MenuNode }
        assertEquals(listOf(1, 2, 3, 4), children.map { it.id })
        assertEquals(listOf("Open", "Re__fresh", null, "Quit"), children.map { it.properties["label"]?.value })
        assertEquals("separator", children[2].properties["type"]?.value)
        assertNull(children[0].properties["type"])
        root.children.forEach { assertEquals("(ia{sv}av)", it.sig) }
    }

    @Test fun aClickRunsItsRowAndOtherEventsNothing() {
        val menu = DbusMenu(entries)
        menu.Event(4, "hovered", Variant(""), UInt32(0))
        menu.Event(2, "clicked", Variant(""), UInt32(0))
        menu.Event(3, "clicked", Variant(""), UInt32(0))
        menu.Event(9, "clicked", Variant(""), UInt32(0))
        assertEquals(listOf("refresh"), clicks)
    }

    @Test fun eventGroupReportsUnknownIds() {
        assertEquals(listOf(9), DbusMenu(entries).EventGroup(listOf(MenuEvent(1, "clicked", Variant(""), UInt32(0)), MenuEvent(9, "clicked", Variant(""), UInt32(0)))))
        assertEquals(listOf("open"), clicks)
    }
}
