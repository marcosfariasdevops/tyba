package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun series(source: String) = WorkSourceInfo(WorkKey(source, "s"), source, "https://$source", null, ContentType.COMIC)

// why: one clock for every device, a step further at each read, so what a test does later is later on whichever device it does it
private var ticks = 1_000_000L

private class WorkDevice(val id: String) {
    val library: TestGraph = testGraph(clock = { ++ticks })
    val works: WorkSourceRepository = library.get()
    val store = SyncStore(library.db)
    var cursor = 0L

    suspend fun save(source: String, vararg tags: String) = library.db.tracked().upsert(TrackedWork(source, "s", ContentType.COMIC, source, notes = "$source notes", addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList()))

    suspend fun homes(): Map<String, String> = library.db.workSources().listAll().associate { it.source to it.homeSource }

    /** The tags saved of the work [source] is in, as a page of any of its sources shows them; null when the work is not saved. */
    suspend fun tagsOfWork(source: String) = saved(homes().getValue(source))?.tagList

    suspend fun saved(source: String) = library.db.tracked().get(source, "s")

    // why: a log's clock takes at least a step per row, so a change of many rows runs ahead of the time and a later one elsewhere could look older

    /** Makes what is done here from now on later than all that [other] did. */
    suspend fun goAfter(other: WorkDevice) {
        val clock = checkNotNull(other.library.db.sync().state()).clock
        library.db.useWriterConnection { it.execSQL("UPDATE sync_state SET clock = MAX(clock, $clock)") }
    }

    /** Everything that syncs of the works here. */
    suspend fun state() = Triple(library.db.workSources().listAll().toSet(), library.db.tracked().list().toSet(), library.db.entryPlaces().listAll().toSet())
}

private suspend fun workDevice(id: String) = WorkDevice(id).also { it.store.start(id) }

private suspend fun pullWorks(to: WorkDevice, from: WorkDevice) {
    val page = from.store.after(to.cursor, to.id, limit = 1_000)
    to.store.apply(page)
    page.lastOrNull()?.let { to.cursor = it.seq }
}

/** Both ways until neither has anything new for the other. */
private suspend fun settle(a: WorkDevice, b: WorkDevice) {
    repeat(4) {
        pullWorks(b, a)
        pullWorks(a, b)
    }
    assertEquals(emptyList(), a.store.after(b.cursor, b.id), "a has nothing more to send")
    assertEquals(emptyList(), b.store.after(a.cursor, a.id), "b has nothing more to send")
}

/** The works of two devices that changed them apart come out the same (ADR 0030). */
class WorkSourcesSyncTest {
    @Test fun aJoinAndAPlaceTravel() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.works.join(series("x"), series("y"))
        a.works.placeEntry(EntryKey("y", "e"), "s", EntryPlace(1, 2.0))
        settle(a, b)
        assertEquals(mapOf("x" to "x", "y" to "x"), b.homes())
        assertEquals(listOf<Pair<String, Double?>>("e" to 2.0), b.library.db.entryPlaces().listAll().map { it.itemId to it.number })
        assertEquals(a.state(), b.state())
    }

    @Test fun oppositeJoinsEndInOneWork() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.save("x", "tx")
        a.save("y", "ty")
        // why: with the homes stored on both, each device rewrites only the row it moves, so the two joins point at each other
        a.works.join(series("x"), series("x2"))
        a.works.join(series("y"), series("y2"))
        settle(a, b)
        a.works.join(series("y"), series("x"))
        b.works.join(series("x"), series("y"))
        settle(a, b)
        assertEquals(mapOf("x" to "x", "x2" to "x", "y" to "x", "y2" to "x"), a.homes())
        assertEquals(a.state(), b.state())
        assertEquals(setOf("tx", "ty"), a.saved("x")?.tagList?.toSet())
        assertEquals("x notes\n\ny notes", a.saved("x")?.notes)
    }

    @Test fun theGroupsOfAFormerHomeFillTheNewOneAlikeEverywhere() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.library.db.seriesGrouping().upsert(SeriesGrouping("x", "s", 20, true, 5))
        a.library.db.externalIds().put(ExternalId("tracked|x|s", "mal", "7", ExternalIdOrigin.USER, true, 5))
        settle(a, b)
        a.works.join(series("y"), series("x"))
        b.works.join(series("z"), series("y"))
        settle(a, b)
        for (device in listOf(a, b)) {
            assertEquals(20, device.library.db.seriesGrouping().among("z", listOf("s")).singleOrNull()?.blockSize)
            assertEquals("7", device.library.db.externalIds().get("tracked|z|s", "mal")?.id)
        }
        assertEquals(a.library.db.seriesGrouping().listAll().toSet(), b.library.db.seriesGrouping().listAll().toSet())
    }

    @Test fun oppositeFirstJoinsEndInOneWork() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.works.join(series("y"), series("x"))
        b.works.join(series("x"), series("y"))
        settle(a, b)
        assertEquals(1, a.homes().values.toSet().size)
        assertEquals(a.state(), b.state())
    }

    @Test fun joinsThatFormAChainTakeTheLastHomeAndItsStateIsWhole() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.save("x", "tx")
        a.save("y", "ty")
        a.save("z", "tz")
        settle(a, b)
        a.works.join(series("y"), series("x"))
        b.works.join(series("z"), series("y"))
        settle(a, b)
        assertEquals(mapOf("x" to "z", "y" to "z", "z" to "z"), a.homes())
        assertEquals(a.state(), b.state())
        assertEquals(setOf("tx", "ty", "tz"), a.saved("z")?.tagList?.toSet())
    }

    @Test fun aSourceAddedToAHomeRemovedElsewhereStandsOnItsOwn() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.save("x", "tx")
        a.works.join(series("x"), series("y"))
        settle(a, b)
        a.works.removeSource(series("x").key, series("x").key)
        b.works.addSource(series("x"), series("z"))
        settle(a, b)
        assertEquals(mapOf("y" to "y", "z" to "z"), a.homes())
        assertEquals(a.state(), b.state())
        assertEquals(listOf("tx"), b.saved("y")?.tagList)
    }

    /** [a] and [b] with one work of [sources], saved at the first, which is its home. */
    private suspend fun shared(a: WorkDevice, b: WorkDevice, vararg sources: String) {
        a.save(sources.first(), "tag")
        for (s in sources.drop(1)) a.works.addSource(series(sources.first()), series(s))
        settle(a, b)
    }

    @Test fun aHomeRemovedWhileTheOrderChangesElsewhereLeavesTheWorkSaved() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y")
        a.works.removeSource(series("x").key, series("x").key)
        b.works.reorder(series("x").key, listOf(series("y").key, series("x").key))
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals("y", a.homes()["y"], "the order does not undo the removal")
        assertEquals(listOf("tag"), a.tagsOfWork("y"))
        assertEquals(listOf("tag"), b.tagsOfWork("y"))
    }

    @Test fun aHomeRemovedAfterTheOrderChangedElsewhereLeavesTheWorkSaved() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y", "z")
        b.works.reorder(series("x").key, listOf(series("z").key, series("y").key, series("x").key))
        a.works.removeSource(series("x").key, series("x").key)
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(a.homes()["y"], a.homes()["z"], "still one work")
        assertEquals(listOf("tag"), a.tagsOfWork("z"))
    }

    @Test fun theOtherSourcesSwappedWhileTheHomeIsRemovedLeaveTheWorkSaved() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y", "z")
        a.works.removeSource(series("x").key, series("x").key)
        b.goAfter(a)
        b.works.reorder(series("x").key, listOf(series("x").key, series("z").key, series("y").key))
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(a.homes()["y"], a.homes()["z"], "still one work")
        assertEquals(listOf("tag"), a.tagsOfWork("y"))
        assertEquals(listOf("tag"), b.tagsOfWork("z"))
        assertEquals(listOf("z", "y"), b.library.db.workSources().list("y", "s").map { it.source }, "and the new order")
    }

    @Test fun aWorkJoinedToAHomeRemovedElsewhereStaysSaved() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y")
        b.save("q", "tq")
        b.works.join(series("q"), series("r"))
        b.works.join(series("x"), series("q"))
        b.works.reorder(series("x").key, listOf("x", "y", "r", "q").map { series(it).key })
        a.works.removeSource(series("x").key, series("x").key)
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(listOf("tag"), a.tagsOfWork("y"))
        assertEquals(true, a.tagsOfWork("r")?.contains("tq"))
    }

    @Test fun aWorkTakenOffTheListsStaysOffWhileAJoinedSourceHasItsOwnRow() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.save("x", "tx")
        a.save("y", "ty")
        a.works.join(series("x"), series("y"))
        a.works.addSource(series("x"), series("z"))
        settle(a, b)
        // why: the row alone, as a device without the join would delete it; untrack clears the row of every source
        b.library.db.tracked().delete("x", "s")
        a.works.reorder(series("x").key, listOf("y", "z", "x").map { series(it).key })
        settle(a, b)
        a.library.db.tracked().upsert(checkNotNull(a.saved("y")).copy(notes = "touched"))
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(setOf("x"), a.homes().values.toSet())
        assertNull(a.saved("x"))
        assertNull(b.saved("x"))
        assertEquals(listOf("ty"), b.saved("y")?.tagList)
    }

    @Test fun aReplaceBringsTheHomesOfItsBackupToEveryDevice() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y")
        a.save("z", "tz")
        a.works.join(series("z"), series("w"))
        settle(a, b)
        val before = a.homes() to a.library.db.tracked().list().toSet()
        val backup = a.library.backup.export()
        b.works.join(series("z"), series("x"))
        settle(a, b)
        assertEquals(setOf("z"), b.homes().values.toSet())
        a.library.backup.restore(backup, RestoreMode.REPLACE)
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(before, a.homes() to a.library.db.tracked().list().toSet())
        assertEquals(listOf("tag"), b.tagsOfWork("y"))
        assertEquals(listOf("tz"), b.saved("z")?.tagList)
    }

    @Test fun aNewOrderFromBeforeAReplaceDoesNotUndoItsHomes() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        shared(a, b, "x", "y")
        val backup = a.library.backup.export()
        a.works.removeSource(series("x").key, series("x").key)
        a.works.join(series("y"), series("z"))
        settle(a, b)
        a.library.backup.restore(backup, RestoreMode.REPLACE)
        b.works.reorder(series("y").key, listOf(series("z").key, series("y").key))
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals("x", a.homes()["y"])
        assertEquals(listOf("tag"), b.tagsOfWork("y"))
    }

    @Test fun aReplaceFromBeforeAnyJoinTakesThemApartOnEveryDevice() = runTest {
        val a = workDevice("a")
        val b = workDevice("b")
        a.save("x", "tx")
        a.save("y", "ty")
        val backup = a.library.backup.export()
        a.works.join(series("x"), series("y"))
        settle(a, b)
        a.library.backup.restore(backup, RestoreMode.REPLACE)
        settle(a, b)
        assertEquals(a.state(), b.state())
        assertEquals(emptyMap(), b.homes())
        assertEquals(listOf("tx") to listOf("ty"), b.saved("x")?.tagList to b.saved("y")?.tagList)
    }
}
