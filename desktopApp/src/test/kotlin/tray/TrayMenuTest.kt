package io.gitlab.marcosfariasdev.tyba.desktop.tray

import io.gitlab.marcosfariasdev.tyba.sharedui.devices.TrayDevice
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.TrayDevices
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.TrayTexts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrayMenuTest {
    private val texts = TrayTexts("Open Tyba", "Check for uploads now", "Quit", "Devices", "Connect a device…", "Sync now")
    private val calls = mutableListOf<String>()
    private val actions = TrayActions(
        open = { calls += "open" },
        refresh = { calls += "refresh" },
        openDevices = { calls += "devices:$it" },
        pairDevice = { calls += "pair" },
        syncNow = { calls += "sync" },
        quit = { calls += "quit" },
    )

    private fun labels(entries: List<MenuEntry>) = entries.map { it.label }

    @Test fun withoutDeviceDataTheMenuIsTheOldOne() {
        assertEquals(listOf("Open Tyba", "Check for uploads now", null, "Quit"), labels(trayMenu(texts, null, actions)))
    }

    @Test fun oneLinePerPairedDeviceThenSyncNow() {
        val entries = trayMenu(texts, TrayDevices(listOf(TrayDevice("a", "Phone · Syncing…"), TrayDevice("b", "Laptop · Last seen 2 h ago")), paused = false), actions)
        assertEquals(listOf("Open Tyba", "Check for uploads now", null, "Devices", "Phone · Syncing…", "Laptop · Last seen 2 h ago", "Sync now", null, "Quit"), labels(entries))
        assertFalse(entries.first { it.label == "Devices" }.enabled, "the section title is not clickable")
        assertTrue(entries.first { it.label == "Sync now" }.enabled)
        entries.first { it.label == "Laptop · Last seen 2 h ago" }.onClick()
        entries.first { it.label == "Sync now" }.onClick()
        assertEquals(listOf("devices:b", "sync"), calls)
    }

    @Test fun noPairedDeviceOffersConnectAndNoSyncNow() {
        val entries = trayMenu(texts, TrayDevices(emptyList(), paused = false), actions)
        assertEquals(listOf("Open Tyba", "Check for uploads now", null, "Devices", "Connect a device…", "Sync now", null, "Quit"), labels(entries))
        assertFalse(entries.first { it.label == "Sync now" }.enabled)
        entries.first { it.label == "Connect a device…" }.onClick()
        assertEquals(listOf("pair"), calls)
    }

    @Test fun pausedSyncDisablesSyncNow() {
        val entries = trayMenu(texts, TrayDevices(listOf(TrayDevice("a", "Phone · Paused")), paused = true), actions)
        assertFalse(entries.first { it.label == "Sync now" }.enabled)
    }

    @Test fun rowIdsAreUnique() {
        val entries = trayMenu(texts, TrayDevices(List(5) { TrayDevice("d$it", "D$it") }, paused = false), actions)
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
    }
}
