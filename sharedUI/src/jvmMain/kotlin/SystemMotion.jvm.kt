package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** gsettings' answer for enable-animations as "reduced": false means reduced, null means unreadable. */
internal fun parseGnomeAnimations(output: String): Boolean? = when (output.trim()) {
    "false" -> true
    "true" -> false
    else -> null
}

@Composable
internal actual fun systemReducedMotion(): Boolean {
    var reduced by remember { mutableStateOf(false) }
    // why: the Flatpak and non-GNOME desktops may lack gsettings, so missing means "not reduced"
    LaunchedEffect(Unit) { reduced = readReducedMotion() }
    return reduced
}

private suspend fun readReducedMotion(ioDispatcher: CoroutineDispatcher = Dispatchers.IO): Boolean = withContext(ioDispatcher) {
    try {
        val p = ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "enable-animations").redirectErrorStream(true).start()
        if (p.waitFor(2, TimeUnit.SECONDS) && p.exitValue() == 0) {
            parseGnomeAnimations(p.inputStream.bufferedReader().readText()) ?: false
        } else {
            p.destroy()
            false
        }
    } catch (_: Exception) {
        false
    }
}
