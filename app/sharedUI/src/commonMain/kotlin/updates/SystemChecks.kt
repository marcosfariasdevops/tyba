package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/** Whether the system lets the app refresh off the screen. */
enum class SystemRefresh {
    ALLOWED,

    /** The user can turn it on in the system's settings. */
    OFF,

    /** Nothing the user can change there allows it. */
    UNAVAILABLE,
}

/** What iOS allows of notifications and of checks in the background, which run when it likes; no other platform has one, so none shows their notes. */
interface SystemChecks {
    /** Whether the system shows the notifications; true while the user has not been asked. */
    val notificationsAllowed: StateFlow<Boolean>

    val refresh: StateFlow<SystemRefresh>

    /** Opens the system's settings of this app. */
    fun openSettings()
}

internal val LocalSystemChecks = staticCompositionLocalOf<SystemChecks?> { null }
