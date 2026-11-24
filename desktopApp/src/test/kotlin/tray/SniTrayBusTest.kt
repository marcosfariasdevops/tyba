package io.gitlab.marcosfariasdev.tyba.desktop.tray

import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusSigHandler
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Exports the item on the real session bus (without registering it, so no icon appears) and reads it back with busctl; skips with no bus or busctl. */
class SniTrayBusTest {
    private fun busctl(vararg args: String): String? = runCatching {
        val p = ProcessBuilder("busctl", "--user", *args).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        if (p.waitFor() == 0) out else "error: $out"
    }.getOrNull()

    @Test fun updatingTheMenuBumpsTheRevisionAndSendsLayoutUpdated() {
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrEmpty() || busctl("--version")?.startsWith("error") != false) return println("skipped: no session bus or busctl")
        val svg = checkNotNull(javaClass.getResourceAsStream("/tyba.svg")).readBytes()
        val (tray, name) = SniTray.export("Tyba", trayPixmaps(svg), listOf(MenuEntry(1, "Open"), MenuEntry(4, "Quit"))) {}
        val listener = DBusConnectionBuilder.forSessionBus().withShared(false).build()
        val revisions = LinkedBlockingQueue<Long>()
        listener.addSigHandler(DbusMenuInterface.LayoutUpdated::class.java, DBusSigHandler<DbusMenuInterface.LayoutUpdated> { revisions.add(it.revision.toLong()) })
        try {
            tray.use {
                it.update(listOf(MenuEntry(1, "Open"), MenuEntry(10, "Devices", enabled = false), MenuEntry(100, "Phone Syncing"), MenuEntry(4, "Quit")))
                assertEquals(2L, revisions.poll(5, TimeUnit.SECONDS), "LayoutUpdated carries the new revision")
                val layout = busctl("call", "--", name, MENU_PATH, "com.canonical.dbusmenu", "GetLayout", "iias", "0", "-1", "0").orEmpty()
                assertTrue(layout.startsWith("u(ia{sv}av) 2 0 "), "GetLayout: $layout")
                assertTrue("\"Phone Syncing\"" in layout, "GetLayout: $layout")
                it.update(listOf(MenuEntry(1, "Open"), MenuEntry(10, "Devices", enabled = false), MenuEntry(100, "Phone Syncing"), MenuEntry(4, "Quit")))
                assertNull(revisions.poll(500, TimeUnit.MILLISECONDS), "no change, no signal")
            }
        } finally {
            listener.close()
        }
    }

    @Test fun itemAndMenuAnswerOverTheBus() {
        if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrEmpty() || busctl("--version")?.startsWith("error") != false) return println("skipped: no session bus or busctl")
        val svg = checkNotNull(javaClass.getResourceAsStream("/tyba.svg")).readBytes()
        val menu = listOf(MenuEntry(1, "Open"), MenuEntry(2, "Refresh"), MenuEntry(3, null), MenuEntry(4, "Quit"))
        val (tray, name) = SniTray.export("Tyba", trayPixmaps(svg), menu) {}
        tray.use {
            val title = busctl("get-property", name, ITEM_PATH, "org.kde.StatusNotifierItem", "Title")
            assertTrue(title == "s \"Tyba\"\n", "Title: $title")
            val pixmaps = busctl("get-property", name, ITEM_PATH, "org.kde.StatusNotifierItem", "IconPixmap").orEmpty()
            assertTrue(pixmaps.startsWith("a(iiay) 6 16 16 1024 "), "IconPixmap: ${pixmaps.take(40)}")
            val tooltip = busctl("get-property", name, ITEM_PATH, "org.kde.StatusNotifierItem", "ToolTip").orEmpty()
            assertTrue(tooltip.startsWith("(sa(iiay)ss) \"\" 6 "), "ToolTip: ${tooltip.take(40)}")
            assertTrue(busctl("get-property", name, ITEM_PATH, "org.kde.StatusNotifierItem", "Menu") == "o \"/MenuBar\"\n")
            val layout = busctl("call", "--", name, MENU_PATH, "com.canonical.dbusmenu", "GetLayout", "iias", "0", "-1", "0").orEmpty()
            assertTrue(layout.startsWith("u(ia{sv}av) 1 0 "), "GetLayout: $layout")
            listOf("\"Open\"", "\"Refresh\"", "\"separator\"", "\"Quit\"").forEach { assertTrue(it in layout, "$it missing in $layout") }
            assertTrue(busctl("get-property", name, MENU_PATH, "com.canonical.dbusmenu", "Version") == "u 3\n")
        }
    }
}
