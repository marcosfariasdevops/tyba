package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/** What keeping a device reachable in the background needs from the platform (Android, ADR 0038); the desktop has none, so it never shows the switch. */
interface BackgroundReach {
    /** Whether the system lets the app ignore battery optimisation. */
    val batteryExempt: StateFlow<Boolean>

    /** Opens the system dialog that asks for the exemption. */
    fun requestBatteryExemption()
}

internal val LocalBackgroundReach = staticCompositionLocalOf<BackgroundReach?> { null }
