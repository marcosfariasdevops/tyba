package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the system's battery settings do to work in the background: nothing, [DELAYED] by battery optimisation, or [STOPPED] while the app is restricted. */
enum class BackgroundLimit { NONE, DELAYED, STOPPED }

/** The limit of an app that is or is not [exempt] from battery optimisation and [restricted] in the background, which wins. */
fun backgroundLimit(exempt: Boolean, restricted: Boolean): BackgroundLimit = when {
    restricted -> BackgroundLimit.STOPPED
    exempt -> BackgroundLimit.NONE
    else -> BackgroundLimit.DELAYED
}

/** What notifications and work in the background need from the platform (Android, ADR 0007); the desktop has none, so it never shows their rows. */
interface BackgroundReach {
    /** Whether the system lets the app ignore battery optimisation. */
    val batteryExempt: StateFlow<Boolean>

    /** Opens the system dialog that asks for the exemption. */
    fun requestBatteryExemption()

    /** Whether the app may read the Wi-Fi network's name. */
    val wifiNameAllowed: StateFlow<Boolean> get() = MutableStateFlow(true)

    /** Asks for the permission to read the Wi-Fi name (location). */
    fun requestWifiName() {}

    /** Whether the system shows the notifications of new uploads. */
    val notificationsAllowed: StateFlow<Boolean> get() = MutableStateFlow(true)

    /** Opens the system's notification settings of this app. */
    fun openNotificationSettings() {}

    /** Whether the permission to notify is missing and the system may be asked for it (Android 13+). */
    val needsNotificationPermission: Boolean get() = false

    /** Asks the system for it; true once granted. */
    suspend fun requestNotifications(): Boolean = false

    /** Settings' Allow: asks, or opens the system's settings where the system no longer asks. */
    fun allowNotifications() = openNotificationSettings()

    val backgroundLimit: StateFlow<BackgroundLimit> get() = MutableStateFlow(BackgroundLimit.NONE)

    /** Opens the system's page of this app, where a battery restriction is lifted. */
    fun openAppSettings() {}
}

internal val LocalBackgroundReach = staticCompositionLocalOf<BackgroundReach?> { null }
