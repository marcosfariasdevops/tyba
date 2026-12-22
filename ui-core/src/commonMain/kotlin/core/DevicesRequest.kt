package io.gitlab.marcosfariasdev.tyba.sharedui.core

/** What the tray asks the window to show: Settings › Devices, sync & backup, on [deviceId]'s page when set, with the pair dialog open for [pair]. */
data class DevicesRequest(val deviceId: String? = null, val pair: Boolean = false)
