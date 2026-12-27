package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder

/** A connection to the D-Bus session bus for the caller alone, who closes it. Throws where there is none. */
internal fun openSessionBus(os: DesktopOs = DesktopOs.current()): DBusConnection {
    // why: on macOS dbus-java looks the computer's name up and then tries a socket nobody made for 10 s before it gives up (#2027), and what
    // the app asks of the bus, the tray and the portals, is on neither macOS nor Windows
    check(os != DesktopOs.MACOS && os != DesktopOs.WINDOWS) { "$os has no session bus" }
    // why: a private connection, since FileKit's portal dialogs share the default one and close() would cut theirs
    return DBusConnectionBuilder.forSessionBus().withShared(false).build()
}
