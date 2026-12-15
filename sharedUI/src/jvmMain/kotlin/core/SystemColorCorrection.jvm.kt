package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val REG_KEY = "HKCU\\Software\\Microsoft\\ColorFiltering"

private fun osName(): String = System.getProperty("os.name").orEmpty().lowercase()

private fun isKde(): Boolean = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().contains("KDE", ignoreCase = true)

private fun kwinrcFile(): File {
    val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.config")
    return File(config, "kwinrc")
}

internal fun parseKwinrc(text: String): OsCorrection {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
    // why: content without any section header is not a kwinrc, while an empty file means defaults (off)
    if (lines.isNotEmpty() && lines.none { it.startsWith("[") && it.endsWith("]") }) return OsCorrection.Unknown
    var section = ""
    var enabled = false
    var mode: String? = null
    for (line in lines) {
        if (line.startsWith("[") && line.endsWith("]")) {
            section = line.substring(1, line.length - 1)
            continue
        }
        val key = line.substringBefore('=').trim()
        val value = line.substringAfter('=', "").trim()
        if (section == "Plugins" && key == "colorblindnesscorrectionEnabled") enabled = value.equals("true", ignoreCase = true)
        if (section == "ColorBlindnessCorrection" && key == "Mode") mode = value
    }
    val type = when (if (mode == null) 0 else mode.toIntOrNull()) {
        0 -> OsCorrectionType.PROTANOPIA
        1 -> OsCorrectionType.DEUTERANOPIA
        2 -> OsCorrectionType.TRITANOPIA
        else -> null
    }
    return OsCorrection.Known(enabled, type, kde = true)
}

internal fun parseRegQuery(output: String, exitCode: Int): OsCorrection {
    if (exitCode != 0) {
        return if (output.contains("unable to find", ignoreCase = true)) OsCorrection.Known(false, null) else OsCorrection.Unknown
    }
    fun dword(name: String): Int? = Regex("""\b$name\s+REG_DWORD\s+0x([0-9a-fA-F]+)""").find(output)?.groupValues?.get(1)?.toIntOrNull(16)
    val active = dword("Active")
        ?: return if (output.contains("ColorFiltering", ignoreCase = true)) OsCorrection.Known(false, null) else OsCorrection.Unknown
    val type = when (dword("FilterType")) {
        4 -> OsCorrectionType.DEUTERANOPIA
        5 -> OsCorrectionType.PROTANOPIA
        6 -> OsCorrectionType.TRITANOPIA
        else -> null
    }
    return OsCorrection.Known(active == 1, type)
}

private fun runCapture(vararg command: String): Pair<Int, String>? = try {
    val p = ProcessBuilder(*command).redirectErrorStream(true).start()
    if (p.waitFor(2, TimeUnit.SECONDS)) {
        p.exitValue() to p.inputStream.bufferedReader().readText()
    } else {
        p.destroyForcibly()
        null
    }
} catch (_: IOException) {
    null
} catch (_: InterruptedException) {
    // why: the caller's thread was interrupted while it waited on the process; keep the flag and answer as for a missing tool
    Thread.currentThread().interrupt()
    null
}

private fun readSystemCorrection(): OsCorrection {
    val os = osName()
    return when {
        "win" in os -> runCapture("reg", "query", REG_KEY)?.let { (code, out) -> parseRegQuery(out, code) } ?: OsCorrection.Unknown

        "mac" in os -> OsCorrection.Unknown

        isKde() -> try {
            val file = kwinrcFile()
            parseKwinrc(if (file.exists()) file.readText() else "")
        } catch (_: IOException) {
            OsCorrection.Unknown
        }

        else -> OsCorrection.None
    }
}

@Composable
internal actual fun systemColorCorrection(ioDispatcher: CoroutineDispatcher): OsCorrection {
    var state by remember { mutableStateOf<OsCorrection>(OsCorrection.Loading) }
    val focused = LocalWindowInfo.current.isWindowFocused
    // why: the OS setting is changed in another window, so re-read whenever this one regains focus
    LaunchedEffect(focused, ioDispatcher) {
        if (focused) state = withContext(ioDispatcher) { readSystemCorrection() }
    }
    return state
}

private fun start(vararg command: String): Boolean = try {
    ProcessBuilder(*command).redirectErrorStream(true).start()
    true
} catch (_: IOException) {
    false
}

private fun openSettings(): Boolean {
    val os = osName()
    return when {
        "win" in os -> start("cmd", "/c", "start", "", "ms-settings:easeofaccess-colorfilter")
        "mac" in os -> false
        isKde() -> start("systemsettings", "kcm_access") || start("kcmshell6", "kcm_access")
        else -> false
    }
}

@Composable
internal actual fun rememberOpenSystemColorCorrection(): () -> Boolean = ::openSettings

internal actual fun isMacOs(): Boolean = "mac" in osName()
