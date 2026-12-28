package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: the lists the user makes are the tags of the saved works, with a mark for what no work holds: a pin, and a list with nothing in it. */
class ListsTest {
    private var now = 1_000L

    private fun graph() = testGraph(clock = { now })

    private fun work(id: String, vararg lists: String, status: TrackStatus = TrackStatus.PLANNED) = TrackedWork("x", id, ContentType.VIDEO, "Work $id", status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(lists.toList())

    private suspend fun TestGraph.lists(id: String) = db.tracked().get("x", id)?.tagList

    private suspend fun TestGraph.marks(ready: (Map<String, ListMark>) -> Boolean) = tracking.listMarks().first(ready)

    @Test fun aNewListStaysWithNoWorkInIt() = runBlocking {
        val g = graph()
        assertEquals("Cozy", g.tracking.createList("  Cozy "))
        assertEquals(mapOf("Cozy" to ListMark(madeAtMillis = 1_000)), g.marks { it.isNotEmpty() })
    }

    @Test fun aNewListCalledAsOneThereIsIsThatOne() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Cozy"))
        g.tracking.createList("Films")
        assertEquals("Cozy", g.tracking.createList("COZY"))
        assertEquals("Films", g.tracking.createList("films"))
        assertEquals(setOf("Films"), g.marks { it.isNotEmpty() }.keys)
    }

    @Test fun theNamesHoldAListWithNoWorkInItToo() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "films", "Zen"))
        g.tracking.createList("Cozy")
        g.tracking.pinList("Zen", true)
        assertEquals(listOf("Cozy", "films", "Zen"), g.tracking.listNames().first { it.size > 2 })
    }

    @Test fun addingAndRemovingAWorkLeavesTheRestOfItsRow() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Films"))
        val stale = work("a")
        g.tracking.setStatus("x", "a", TrackStatus.PAUSED)
        now = 2_000
        g.tracking.setInList(stale, "Cozy", true)
        assertEquals(listOf("Films", "Cozy"), g.lists("a"))
        val row = g.db.tracked().get("x", "a")!!
        assertEquals(TrackStatus.PAUSED, row.status)
        assertEquals(2_000, row.updatedAtMillis)
        g.tracking.setInList(stale, "Films", false)
        assertEquals(listOf("Cozy"), g.lists("a"))
    }

    private suspend fun TestGraph.join(into: String, other: String) {
        fun info(id: String) = WorkSourceInfo(WorkKey("x", id), "Work $id", "", null, ContentType.VIDEO)
        assertTrue(get<WorkSourceRepository>().join(info(into), info(other)))
    }

    @Test fun aListIsOfTheWholeWorkWhicheverSourceItIsPickedFrom() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Films"))
        g.tracking.save(work("b", "Cozy"))
        g.join("a", "b")
        g.tracking.setInList(work("b"), "Zen", true)
        assertEquals(listOf("Films", "Cozy", "Zen"), g.lists("a"))
        assertEquals(listOf("Cozy"), g.lists("b"), "the row a joined source keeps for later")
        g.tracking.setInList(work("b"), "Films", false)
        assertEquals(listOf("Cozy", "Zen"), g.lists("a"))
        assertEquals(setOf("Films"), g.marks { it.isNotEmpty() }.keys, "a list that lost its last work stays")
    }

    @Test fun aListRenamedOrDeletedIsSoOnASourceTakenOutLater() = runBlocking {
        val g = graph()
        g.tracking.save(work("a"))
        g.tracking.save(work("b", "Films", "Cozy"))
        g.join("a", "b")
        g.tracking.renameTag("Films", "Cinema")
        g.tracking.deleteTag("Cozy")
        g.get<WorkSourceRepository>().removeSource(WorkKey("x", "a"), WorkKey("x", "b"))
        assertEquals(listOf("Cinema"), g.lists("a"))
        assertEquals(listOf("Cinema"), g.lists("b"))
    }

    @Test fun removingAWorkOfSeveralSourcesKeepsItsLists() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Films"))
        g.tracking.save(work("b", "Cozy"))
        g.join("a", "b")
        g.tracking.untrack("x", "b")
        assertTrue(g.db.tracked().list().isEmpty())
        assertEquals(setOf("Films", "Cozy"), g.marks { it.size > 1 }.keys)
    }

    @Test fun aWorkNotSavedYetIsSavedAsPlannedWhenAddedAndNotWhenRemoved() = runBlocking {
        val g = graph()
        g.tracking.setInList(work("new"), "Cozy", false)
        assertNull(g.db.tracked().get("x", "new"))
        g.tracking.setInList(work("new"), "Cozy", true)
        assertEquals(TrackStatus.PLANNED, g.db.tracked().get("x", "new")?.status)
        assertEquals(listOf("Cozy"), g.lists("new"))
    }

    @Test fun aListStaysWhenItsLastWorkLeavesIt() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Cozy", "Films", "Short"))
        g.tracking.save(work("b", "Films"))
        g.tracking.setInList(work("a"), "Cozy", false)
        assertEquals(setOf("Cozy"), g.marks { it.isNotEmpty() }.keys)
        g.tracking.save(work("a", "Films"))
        assertEquals(setOf("Cozy", "Short"), g.marks { it.size == 2 }.keys)
        g.tracking.untrack("x", "a")
        g.tracking.untrack("x", "b")
        assertEquals(setOf("Cozy", "Short", "Films"), g.marks { it.size == 3 }.keys)
    }

    @Test fun aPinFollowsItsListThroughARenameAndGoesWithIt() = runBlocking {
        val g = graph()
        g.tracking.save(work("a", "Cozy"))
        g.tracking.pinList("Cozy", true)
        assertTrue(g.marks { it.isNotEmpty() }.getValue("Cozy").pinned)
        g.tracking.renameTag("Cozy", "Calm")
        assertTrue(g.marks { "Calm" in it }.getValue("Calm").pinned)
        assertEquals(setOf("Calm"), g.marks { "Calm" in it }.keys)
        g.tracking.pinList("Calm", false)
        g.marks { !it.getValue("Calm").pinned }
        g.tracking.deleteTag("Calm")
        assertEquals(emptyMap(), g.marks { it.isEmpty() })
        assertEquals(emptyList(), g.lists("a"))
    }

    @Test fun renamingIntoAnotherListKeepsThePinOfEither() = runBlocking {
        val g = graph()
        g.tracking.createList("Cozy")
        g.tracking.createList("Calm")
        g.tracking.pinList("Calm", true)
        g.tracking.renameTag("Cozy", "Calm")
        assertEquals(setOf("Calm"), g.marks { it.size == 1 }.keys)
        assertTrue(g.marks { it.size == 1 }.getValue("Calm").pinned)
    }

    @Test fun aBackupBringsThePinsAndTheEmptyLists() = runBlocking {
        val src = graph()
        src.tracking.createList("Later")
        src.tracking.save(work("a", "Cozy"))
        src.tracking.pinList("Cozy", true)
        val dst = graph()
        dst.backup.restore(src.backup.export())
        assertEquals(mapOf("Later" to ListMark(madeAtMillis = 1_000), "Cozy" to ListMark(pinned = true, madeAtMillis = 1_000)), dst.marks { it.size == 2 })
    }

    @Test fun aListByRulesIsPinnedByItsViewAndTheTwoGoTogether() = runBlocking {
        val g = graph()
        val views = g.get<SavedViewRepository>()
        val id = views.create(ViewSurface.COLLECTION, "Cozy", ViewQuery())
        g.tracking.pinRules(id, true)
        assertEquals(setOf(id), g.tracking.pinnedRules().first { it.isNotEmpty() })
        assertEquals(emptyMap(), g.marks { true }, "the pin of a view is no hand-made list")
        g.tracking.pinRules(id, false)
        g.tracking.pinnedRules().first { it.isEmpty() }
        g.tracking.pinRules(id, true)
        views.delete(ViewSurface.COLLECTION, id)
        assertEquals(emptySet(), g.tracking.pinnedRules().first { it.isEmpty() })
    }
}
