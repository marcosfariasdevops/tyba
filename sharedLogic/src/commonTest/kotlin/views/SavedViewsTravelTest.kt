package io.gitlab.marcosfariasdev.tyba.sharedlogic.views

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Saved views through a backup and through sync. */
class SavedViewsTravelTest {
    private fun views(graph: TestGraph): SavedViewRepository = graph.get()

    private suspend fun TestGraph.saved(count: Int) = views(this).views(ViewSurface.FEED).first { it.size == count }

    /** Gives [to] what [from] logged after [after], and returns where it stopped. */
    private suspend fun pull(to: SyncStore, from: SyncStore, toId: String, after: Long = 0): Long {
        val changes = from.after(after, toId)
        to.apply(changes)
        return changes.lastOrNull()?.seq ?: after
    }

    @Test fun aBackupBringsTheViewsTheirOrderAndTheOneTheListOpensWith() = runTest {
        var now = 0L
        val src = testGraph(clock = { ++now })
        val a = views(src).create(ViewSurface.FEED, "A", ViewQuery(listOf(ViewFacet("MEDIA", "VIDEOS")), mode = "INBOX"))
        val b = views(src).create(ViewSurface.FEED, "B", ViewQuery())
        views(src).reorder(ViewSurface.FEED, listOf(b, a))
        views(src).setStartView(ViewSurface.FEED, a)
        val saved = views(src).views(ViewSurface.FEED).first { l -> l.map { it.id } == listOf(b, a) }
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        views(dst).views(ViewSurface.FEED).first { it == saved }
        assertEquals(a, views(dst).startView(ViewSurface.FEED).first { it != null })
    }

    @Test fun aHiddenSourceTravelsInABackupAndThroughSyncInTheFormEveryVersionReads() = runTest {
        val src = testGraph()
        val hidden = ViewFacet("SOURCE", "rss", excluded = true, name = "RSS")
        val id = views(src).create(ViewSurface.FEED, "No RSS", ViewQuery(listOf(ViewFacet("SOURCE", "yt"), hidden), mode = "RECENT"))
        // why: a version that cannot hide a source tells of a view it cannot show whole, so the form stays the first one
        assertTrue("\"form\":1" in assertNotNull(src.db.settings().get("view.feed.$id")))
        val saved = src.saved(1).single()

        val restored = testGraph()
        restored.backup.restore(src.backup.export())
        assertEquals(saved, restored.saved(1).single())

        val synced = testGraph()
        // why: the store logs what is written after it starts, so the view is saved again under it
        val from = SyncStore(src.db).also { it.start("a") }
        views(src).rename(ViewSurface.FEED, id, "Without RSS")
        pull(SyncStore(synced.db).also { it.start("b") }, from, "b")
        assertEquals(saved.copy(name = "Without RSS"), synced.saved(1).single())
    }

    @Test fun aMergeKeepsTheLocalViewsAndAReplaceTakesTheBackups() = runTest {
        val src = testGraph()
        views(src).create(ViewSurface.FEED, "Backup", ViewQuery())
        val bytes = src.backup.export()
        val dst = testGraph()
        views(dst).create(ViewSurface.FEED, "Local", ViewQuery())
        dst.backup.restore(bytes)
        assertEquals(setOf("Local", "Backup"), dst.saved(2).map { it.name }.toSet())
        dst.backup.restore(bytes, RestoreMode.REPLACE)
        assertEquals(listOf("Backup"), dst.saved(1).map { it.name })
    }

    /** A restored group has a new id, so its name is what a view finds it by: the file holds the name the group has now. */
    @Test fun aBackupNamesTheGroupsOfItsViewsAsTheyAreCalledNow() = runTest {
        val src = testGraph()
        val id = src.db.groups().insert(Group(name = "News", position = 0))
        val pick = ViewFacet(GROUP_FACET, "$id", name = "News")
        val gone = ViewFacet(GROUP_FACET, "1", excluded = true, name = "Old")
        views(src).create(ViewSurface.FEED, "A", ViewQuery(listOf(pick, gone)))
        src.db.groups().update(listOf(Group(id, "World", 0)))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        assertEquals(listOf(pick.copy(name = "World"), gone), dst.saved(1).single().query.facets)
        assertEquals(listOf(pick, gone), src.saved(1).single().query.facets)
    }

    @Test fun aBackupWithoutTheSettingsSectionHoldsNoView() = runTest {
        val src = testGraph()
        val id = views(src).create(ViewSurface.FEED, "A", ViewQuery())
        val dst = testGraph()
        dst.backup.restore(src.backup.export(setOf(BackupSection.TITLES)))
        assertNull(dst.db.settings().get("view.feed.$id"))
    }

    @Test fun eachViewSyncsAloneAndADeletedOneStaysDeleted() = runTest {
        val a = testGraph()
        val b = testGraph()
        val storeA = SyncStore(a.db).also { it.start("a") }
        val storeB = SyncStore(b.db).also { it.start("b") }
        val first = views(a).create(ViewSurface.FEED, "First", ViewQuery())
        val second = views(a).create(ViewSurface.FEED, "Second", ViewQuery())
        views(a).setStartView(ViewSurface.FEED, first)
        val seen = pull(storeB, storeA, "b")
        assertEquals(setOf("First", "Second"), b.saved(2).map { it.name }.toSet())
        assertNull(b.db.settings().get("device.ui.startView.feed"))

        views(a).rename(ViewSurface.FEED, first, "First here")
        views(b).update(ViewSurface.FEED, second, ViewQuery(mode = "INBOX"))
        pull(storeB, storeA, "b", seen)
        val back = pull(storeA, storeB, "a")
        val both = views(a).views(ViewSurface.FEED).first { l -> l.any { it.query.mode == "INBOX" } }
        assertEquals(mapOf(first to "First here", second to "Second"), both.associate { it.id to it.name })

        views(b).delete(ViewSurface.FEED, second)
        pull(storeA, storeB, "a", back)
        assertEquals(listOf(first), a.saved(1).map { it.id })
    }
}
