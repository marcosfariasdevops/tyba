package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeenDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.filterHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HistoryDevicesTest {
    private fun item(id: String) = PlayItem("rss", id, ContentType.VIDEO, "T$id", "http://$id", "c", "C")
    private fun entry(id: String, device: String?, at: Long = 1, name: String? = device?.uppercase()) = HistoryEntry("rss", id, ContentType.VIDEO, "T$id", "u", lastWatchedAtMillis = at, deviceId = device, deviceName = name)
    private fun session(id: String, device: String?, start: Long = 1, name: String? = device?.uppercase()) = WatchSession("rss", id, ContentType.VIDEO, "T$id", "c", "C", start, start + 20_000, 20_000, device, name)

    @Test fun everyRecordCarriesThisDevice() = runTest {
        val lib = testGraph(clock = { 1_000_000 }, syncHost = SyncHost(deviceName = "Desk"))
        val me = lib.deviceSync.identity().id
        lib.history.recordProgress(item("a"), 20_000, 100_000, live = false)
        lib.history.recordPartProgress(item("b"), PartRef("p1", 1, 2, "parts"), 5_000, 10_000)
        lib.history.markWatched(item("c"))
        lib.history.recordWatch(item("a"), 1_000, 20_000)
        assertEquals(listOf(me to "Desk"), lib.db.history().list().map { it.deviceId to it.deviceName }.distinct())
        assertEquals(3, lib.db.history().list().size)
        assertEquals(me to "Desk", lib.db.watchSessions().list().single().let { it.deviceId to it.deviceName })
    }

    @Test fun anItemShowsUnderEveryDeviceThatWatchedIt() {
        val entries = listOf(entry("both", "b"), entry("onA", "a"), entry("old", null), entry("oldThenA", null))
        val sessions = listOf(ItemDevice("rss", "both", "a"), ItemDevice("rss", "both", "b"), ItemDevice("rss", "oldThenA", "a"))
        fun ids(f: DeviceFilter) = filterHistory(entries, sessions, f).map { it.itemId }
        assertEquals(listOf("both", "onA", "old", "oldThenA"), ids(DeviceFilter.All))
        assertEquals(listOf("both", "onA", "oldThenA"), ids(DeviceFilter.On("a")))
        assertEquals(listOf("both"), ids(DeviceFilter.On("b")))
        assertEquals(listOf("old"), ids(DeviceFilter.Unknown))
    }

    @Test fun chipsListThisDevicePairedRemovedThenUnknown() {
        assertEquals(emptyList(), deviceChoices("me", emptyList(), listOf(SeenDevice("me", "Me", 1), SeenDevice(null, null, 1))))
        assertEquals(emptyList(), deviceChoices("me", listOf("me" to "Me"), emptyList()))
        val chips = deviceChoices(
            "me",
            listOf("me" to "Me", "p" to "Phone"),
            listOf(SeenDevice("gone", "Old tablet", 5), SeenDevice("me", "Me", 9), SeenDevice(null, null, 1), SeenDevice("p", "Phone before rename", 3)),
        )
        assertEquals(
            listOf(
                DeviceChoice(DeviceFilter.On("me"), null, thisDevice = true),
                DeviceChoice(DeviceFilter.On("p"), "Phone"),
                DeviceChoice(DeviceFilter.On("gone"), "Old tablet"),
                DeviceChoice(DeviceFilter.Unknown, null),
            ),
            chips,
        )
        assertEquals(listOf(DeviceFilter.On("me"), DeviceFilter.On("gone")), deviceChoices("me", emptyList(), listOf(SeenDevice("gone", "Tab", 1))).map { it.filter })
    }

    @Test fun historyStatsAndChipsFilterByDevice() = runTest {
        val lib = testGraph(clock = { 10_000_000 })
        val me = lib.deviceSync.identity().id
        lib.db.sync().putDevice(SyncDevice("p", "Phone", "cert", 1))
        lib.db.history().insertAll(listOf(entry("mine", me, 3), entry("phone", "p", 2), entry("tablet", "t", 1, "Tablet"), entry("old", null, 0)))
        lib.db.watchSessions().insertAll(listOf(session("mine", me), session("phone", "p"), session("mine", "p", 2), session("old", null)))
        assertEquals(listOf("mine", "phone", "tablet", "old"), lib.history.entries().first().map { it.itemId })
        assertEquals(listOf("mine", "phone"), lib.history.entries(device = DeviceFilter.On("p")).first().map { it.itemId })
        assertEquals(listOf("mine"), lib.history.entries(device = DeviceFilter.On(me)).first().map { it.itemId })
        assertEquals(listOf("old"), lib.history.entries(device = DeviceFilter.Unknown).first().map { it.itemId })
        assertEquals(80_000, lib.history.watchStats(StatsPeriod.ALL).first().watchedMillis)
        assertEquals(40_000, lib.history.watchStats(StatsPeriod.ALL, device = DeviceFilter.On("p")).first().watchedMillis)
        assertEquals(20_000, lib.history.watchStats(StatsPeriod.ALL, device = DeviceFilter.Unknown).first().watchedMillis)
        val chips = lib.history.deviceChoices().first()
        assertEquals(listOf(DeviceFilter.On(me), DeviceFilter.On("p"), DeviceFilter.On("t"), DeviceFilter.Unknown), chips.map { it.filter })
        assertEquals("Tablet", chips[2].name)
    }

    @Test fun aBackupWithoutDevicesRestoresWithNoDevice() = runTest {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use {
            it.write(
                (
                    """{"version":5,"createdAtMillis":0,"sections":["HISTORY"],"tables":{""" +
                        """"history":[{"source":"rss","itemId":"i","type":"VIDEO","title":"t","url":"u","lastWatchedAtMillis":5}],""" +
                        """"watchSessions":[{"source":"rss","itemId":"i","type":"VIDEO","title":"t","startedAtMillis":1,"endedAtMillis":2,"watchedMillis":20000}]}}"""
                    ).encodeToByteArray(),
            )
        }
        val lib = testGraph()
        lib.backup.restore(out.toByteArray())
        assertEquals(listOf<String?>(null), lib.db.history().list().map { it.deviceId })
        assertEquals(listOf<String?>(null), lib.db.watchSessions().list().map { it.deviceId })
        assertTrue(lib.history.entries(device = DeviceFilter.Unknown).first().isNotEmpty())
    }
}
