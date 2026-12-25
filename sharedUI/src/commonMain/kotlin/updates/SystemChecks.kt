package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/** What iOS allows of notifications and of checks in the background, which run when it likes; no other platform has one, so none shows their notes. */
interface SystemChecks {
    /** Whether the system shows the notifications; true while the user has not been asked. */
    val notificationsAllowed: StateFlow<Boolean>

    /** Whether the system lets the app refresh off the screen. */
    val refreshAllowed: StateFlow<Boolean>

    /** Opens the system's settings of this app. */
    fun openSettings()
}

internal val LocalSystemChecks = staticCompositionLocalOf<SystemChecks?> { null }
