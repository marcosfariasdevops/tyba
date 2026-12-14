package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What keeping a device reachable in the background needs from the platform (Android, ADR 0007); the desktop has none, so it never shows the switch. */
interface BackgroundReach {
    /** Whether the system lets the app ignore battery optimisation. */
    val batteryExempt: StateFlow<Boolean>

    /** Opens the system dialog that asks for the exemption. */
    fun requestBatteryExemption()

    /** Whether the app may read the Wi-Fi network's name. */
    val wifiNameAllowed: StateFlow<Boolean> get() = MutableStateFlow(true)

    /** Asks for the permission to read the Wi-Fi name (location). */
    fun requestWifiName() {}
}

internal val LocalBackgroundReach = staticCompositionLocalOf<BackgroundReach?> { null }
