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
internal fun portalSaysMetered(): Boolean = gdbusAnswer(GET_METERED)?.trim() == "(true,)"

/** What the gdbus [command] prints, or null when it fails, takes over 5 s or is not installed. */
internal fun gdbusAnswer(command: List<String>): String? = runCatching {
    val p = ProcessBuilder(command).redirectErrorStream(true).start()
    if (!p.waitFor(5, TimeUnit.SECONDS)) {
        p.destroy()
        return@runCatching null
    }
    p.inputStream.bufferedReader().readText().takeIf { p.exitValue() == 0 }
}.getOrNull()

// shortcut: polls every 30 s instead of subscribing to the portal's "changed" signal; upgrade if a switch must apply sooner
internal fun trackMetered(device: DeviceState, scope: CoroutineScope, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    scope.launch(ioDispatcher) {
        while (true) {
            device.metered.value = portalSaysMetered()
            delay(30.seconds)
        }
    }
}
