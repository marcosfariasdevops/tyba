package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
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

private fun series(source: String) = WorkSourceInfo(WorkKey(source, "s"), source, "https://$source", null, ContentType.COMIC)

private class WorkDevice(val id: String) {
    val library: TestGraph = testGraph()
    val works: WorkSourceRepository = library.get()
    val store = SyncStore(library.db)
    var cursor = 0L

    suspend fun save(source: String, vararg tags: String) = library.db.tracked().upsert(TrackedWork(source, "s", ContentType.COMIC, source, notes = "$source notes", addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList()))

    suspend fun homes(): Map<String, String> = library.db.workSources().listAll().associate { it.source to it.homeSource }

    suspend fun saved(source: String) = library.db.tracked().get(source, "s")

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
}
