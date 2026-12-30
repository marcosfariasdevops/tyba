package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.desktop.awake.AWAKE_REASON
import io.gitlab.marcosfariasdev.tyba.desktop.awake.SleepBlocker
import io.gitlab.marcosfariasdev.tyba.desktop.awake.sleepBlocker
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
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

// why: dbus-java takes the D-Bus method name from the Kotlin name, and the portal's is Inhibit
@DBusInterfaceName("org.freedesktop.portal.Inhibit")
@Suppress("FunctionName")
interface InhibitPortal : DBusInterface {
    fun Inhibit(window: String, flags: UInt32, options: Map<String, Variant<*>>): DBusPath
}

// why: dbus-java takes the D-Bus method name from the Kotlin name, and the portal's is Close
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
internal fun <T : Any> portalSleepBlocker(inhibit: (flags: Long) -> T, close: (T) -> Unit): SleepBlocker {
    var held: T? = null
    return SleepBlocker { awake ->
        val _ = held?.let { request -> runCatching { close(request) } }
        val flags = inhibitFlags(awake)
        held = if (flags == 0L) null else runCatching { inhibit(flags) }.getOrNull()
    }
}

/** The portal on the session bus, or null without one. */
internal fun openSessionPortal(): SleepBlocker? {
    val bus: DBusConnection = runCatching { openSessionBus() }.getOrNull() ?: return null
    return portalSleepBlocker(
        inhibit = { flags ->
            bus.getRemoteObject(PORTAL, "/org/freedesktop/portal/desktop", InhibitPortal::class.java)
                .Inhibit("", UInt32(flags), mapOf("reason" to Variant(AWAKE_REASON)))
        },
        close = { path -> bus.getRemoteObject(PORTAL, path.path, PortalRequest::class.java).Close() },
    )
}

internal fun inhibitWhilePlaying(controller: PlayerController, prefs: PrefStore, device: DeviceState, scope: CoroutineScope, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    scope.launch(ioDispatcher) {
        val blocker = sleepBlocker() ?: return@launch
        controller.awake(prefs, device).collect(blocker::hold)
    }
}
