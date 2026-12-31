package io.gitlab.marcosfariasdev.tyba.desktop.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import okio.IOException

/** The program that opens the settings of the microphone; null where the system has none. */
internal fun microphoneSettings(os: DesktopOs): List<String>? = when (os) {
    DesktopOs.MACOS -> listOf("open", "x-apple.systempreferences:com.apple.preference.security?Privacy_Microphone")
    DesktopOs.WINDOWS -> listOf("explorer.exe", "ms-settings:privacy-microphone")
    DesktopOs.LINUX, DesktopOs.OTHER -> null
}

/** A desktop asks by itself, when the microphone opens, or not at all, so there is nothing to [request]. */
internal class DesktopMicrophoneAccess(private val os: DesktopOs = DesktopOs.current()) : MicrophoneAccess {
    override suspend fun request(): Boolean = false

    override fun openSettings() {
        val command = microphoneSettings(os) ?: return
        try {
            ProcessBuilder(command).start()
        } catch (_: IOException) {
            // why: the dialog this comes from already says where to allow it
            return
        }
    }
}
