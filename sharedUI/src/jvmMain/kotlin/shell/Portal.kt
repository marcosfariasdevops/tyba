package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The desktop's appearance as the portal reports it: [accent] null = none; [colorScheme] 0 none, 1 dark, 2 light. */
internal data class PortalAppearance(val accent: Color? = null, val colorScheme: Int = 0)

private const val NAMESPACE = "org.freedesktop.appearance"
private val SCHEME_RE = Regex("""uint32\s+(\d+)""")
private val ACCENT_RE = Regex("""\(\s*([-\d.eE]+)\s*,\s*([-\d.eE]+)\s*,\s*([-\d.eE]+)\s*\)""")
private val CHANGED_RE = Regex("""SettingChanged\s*\(\s*'([^']*)'\s*,\s*'([^']*)'\s*,\s*(.*?)\s*\)\s*$""")

internal fun parseColorScheme(output: String): Int? = SCHEME_RE.find(output)?.groupValues?.get(1)?.toIntOrNull()

internal fun parseAccent(output: String): Color? {
    val m = ACCENT_RE.find(output) ?: return null
    val (r, g, b) = m.groupValues.drop(1).map { it.toFloatOrNull() ?: return null }
    return if (listOf(r, g, b).all { it in 0f..1f }) Color(r, g, b) else null
}

internal fun parseSettingChanged(line: String): Pair<String, String>? {
    val m = CHANGED_RE.find(line) ?: return null
    return if (m.groupValues[1] == NAMESPACE) m.groupValues[2] to m.groupValues[3] else null
}

private val PORTAL = listOf("--session", "--dest", "org.freedesktop.portal.Desktop", "--object-path", "/org/freedesktop/portal/desktop")

private fun gdbus(args: List<String>): String? = try {
    val p = ProcessBuilder(listOf("gdbus") + args).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
        p.inputStream.bufferedReader().readText()
    } else {
        p.destroy()
        null
    }
} catch (_: IOException) {
    null
} catch (_: InterruptedException) {
    // why: the caller's thread was interrupted while it waited on the process; keep the flag and answer as for a missing tool
    Thread.currentThread().interrupt()
    null
}

private fun readOne(key: String): String? {
    fun call(method: String) = gdbus(listOf("call") + PORTAL + listOf("--method", "org.freedesktop.portal.Settings.$method", NAMESPACE, key))
    return call("ReadOne") ?: call("Read")
}

internal fun readPortalAppearance(): PortalAppearance = PortalAppearance(
    accent = readOne("accent-color")?.let(::parseAccent),
    colorScheme = readOne("color-scheme")?.let(::parseColorScheme) ?: 0,
)

// why: gdbus from the runtime instead of a DBus library (docs/platforms.md); start-up read plus the signal, so an accent change shows without a restart
internal fun portalAppearance(ioDispatcher: CoroutineDispatcher = Dispatchers.IO): Flow<PortalAppearance> = callbackFlow {
    var current = readPortalAppearance()
    send(current)
    val process = try {
        ProcessBuilder(listOf("gdbus", "monitor") + PORTAL).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    } catch (_: IOException) {
        null
    }
    if (process != null) {
        launch(ioDispatcher) {
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        if (!isActive) break
                        val (key, value) = parseSettingChanged(line) ?: continue
                        current = when (key) {
                            "color-scheme" -> current.copy(colorScheme = parseColorScheme(value) ?: 0)
                            "accent-color" -> current.copy(accent = parseAccent(value))
                            else -> continue
                        }
                        send(current)
                    }
                }
            } catch (_: IOException) {
                // why: destroying the process when the flow ends closes the pipe being read, which reads as an IOException; a cancellation is not caught
            }
        }
    }
    awaitClose { process?.destroy() }
}.distinctUntilChanged().flowOn(ioDispatcher)
