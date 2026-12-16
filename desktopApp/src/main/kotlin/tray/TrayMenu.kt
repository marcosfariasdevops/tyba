package io.gitlab.marcosfariasdev.tyba.desktop.tray

import io.gitlab.marcosfariasdev.tyba.sharedui.devices.TrayDevices
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.TrayTexts

/** What the tray's rows do; [openDevices] gets the clicked device's id, or null for the Devices page as such. */
internal class TrayActions(
    val open: () -> Unit,
    val refresh: () -> Unit,
    val openDevices: (deviceId: String?) -> Unit,
    val pairDevice: () -> Unit,
    val syncNow: () -> Unit,
    val quit: () -> Unit,
)

internal const val ID_OPEN = 1
internal const val ID_REFRESH = 2
internal const val ID_QUIT = 4
internal const val ID_DEVICES = 10
internal const val ID_CONNECT = 11
internal const val ID_SYNC_NOW = 12
internal const val ID_FIRST_DEVICE = 100

/** The tray menu: Open, the uploads check, the Devices section ([devices] null while unknown: left out), Quit. */
internal fun trayMenu(texts: TrayTexts, devices: TrayDevices?, actions: TrayActions): List<MenuEntry> = buildList {
    add(MenuEntry(ID_OPEN, texts.open, onClick = actions.open))
    add(MenuEntry(ID_REFRESH, texts.refresh, onClick = actions.refresh))
    add(MenuEntry(3, null))
    if (devices != null) {
        add(MenuEntry(ID_DEVICES, texts.devices, enabled = false))
        devices.devices.forEachIndexed { i, d -> add(MenuEntry(ID_FIRST_DEVICE + i, d.line) { actions.openDevices(d.id) }) }
        if (devices.devices.isEmpty()) add(MenuEntry(ID_CONNECT, texts.connectDevice, onClick = actions.pairDevice))
        add(MenuEntry(ID_SYNC_NOW, texts.syncNow, enabled = devices.devices.isNotEmpty() && !devices.paused, onClick = actions.syncNow))
        add(MenuEntry(13, null))
    }
    add(MenuEntry(ID_QUIT, texts.quit, onClick = actions.quit))
}
