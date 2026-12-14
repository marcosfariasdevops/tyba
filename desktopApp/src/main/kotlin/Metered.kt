package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

private val GET_METERED = listOf(
    "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop",
    "--method", "org.freedesktop.portal.NetworkMonitor.GetMetered",
)

// why: the XDG network portal answers inside the Flatpak sandbox too, where NetworkManager's system bus is not reachable
internal fun portalSaysMetered(): Boolean = runCatching {
    val p = ProcessBuilder(GET_METERED).redirectErrorStream(true).start()
    if (!p.waitFor(5, TimeUnit.SECONDS)) {
        p.destroy()
        return@runCatching false
    }
    p.inputStream.bufferedReader().readText().trim() == "(true,)"
}.getOrDefault(false)

// shortcut: polls every 30 s instead of subscribing to the portal's "changed" signal; upgrade if a switch must apply sooner
internal fun trackMetered(device: DeviceState, scope: CoroutineScope, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    scope.launch(ioDispatcher) {
        while (true) {
            device.metered.value = portalSaysMetered()
            delay(30.seconds)
        }
    }
}
