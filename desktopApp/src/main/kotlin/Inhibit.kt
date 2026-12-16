package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.awake
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

@DBusInterfaceName("org.freedesktop.portal.Inhibit")
@Suppress("FunctionName")
interface InhibitPortal : DBusInterface {
    fun Inhibit(window: String, flags: UInt32, options: Map<String, Variant<*>>): DBusPath
}

@DBusInterfaceName("org.freedesktop.portal.Request")
@Suppress("FunctionName")
interface PortalRequest : DBusInterface {
    fun Close()
}

private const val PORTAL = "org.freedesktop.portal.Desktop"
private const val SUSPEND = 4L
private const val IDLE = 8L

internal fun inhibitFlags(awake: Awake): Long = when (awake) {
    Awake.NONE -> 0
    Awake.SYSTEM -> SUSPEND
    Awake.SCREEN -> SUSPEND or IDLE
}

// why: the XDG Inhibit portal answers inside the Flatpak sandbox and on GNOME and KDE alike; the inhibition lasts until its request is closed
internal fun inhibitWhilePlaying(controller: PlayerController, prefs: PrefStore, device: DeviceState, scope: CoroutineScope, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    scope.launch(ioDispatcher) {
        val bus: DBusConnection = runCatching { DBusConnectionBuilder.forSessionBus().withShared(false).build() }.getOrNull() ?: return@launch
        var held: DBusPath? = null
        controller.awake(prefs, device).collect { awake ->
            held?.let { path -> runCatching { bus.getRemoteObject(PORTAL, path.path, PortalRequest::class.java).Close() } }
            held = null
            val flags = inhibitFlags(awake)
            if (flags != 0L) {
                held = runCatching {
                    bus.getRemoteObject(PORTAL, "/org/freedesktop/portal/desktop", InhibitPortal::class.java)
                        .Inhibit("", UInt32(flags), mapOf("reason" to Variant("Playing media")))
                }.getOrNull()
            }
        }
    }
}
