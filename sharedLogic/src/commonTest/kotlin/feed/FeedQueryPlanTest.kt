package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.useReaderConnection
import androidx.sqlite.SQLiteStatement
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FEED_WHERE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NEWEST_FIRST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_CLAUSE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_FIRST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedQueryPlanTest {
    // why: the filter flags that switch a clause off; every list parameter gets one dummy value
    private val noFilter = mapOf(
        "noGroup" to "1", "allChannels" to "1", "anyGroupSource" to "1", "anyGroupType" to "1", "anyType" to "1", "anySource" to "1",
        "showShorts" to "1", "showLives" to "1", "showMembersOnly" to "1", "anyFrequency" to "1", "showWatched" to "1", "anyText" to "1",
        "recentSinceMillis" to "NULL", "recentNowMillis" to "NULL",
    )
    private val members = noFilter + mapOf("noGroup" to "0", "allChannels" to "0")

    // why: Room rewrites the named parameters to `?` at build time; the plan is read on the same SQL with literals
    private fun bind(sql: String, flags: Map<String, String>) = Regex(":(\\w+)").replace(sql) { m ->
        when (val name = m.groupValues[1]) {
            "limit" -> "50"
            "text" -> "''"
            else -> flags[name] ?: "'x'"
        }
    }

    private suspend fun TybaDatabase.rows(sql: String, column: String): List<String> = useReaderConnection { c ->
        c.usePrepared(sql) { st: SQLiteStatement ->
            val at = (0 until st.getColumnCount()).first { st.getColumnName(it) == column }
            buildList { while (st.step()) add(st.getText(at)) }
        }
    }

    private suspend fun TybaDatabase.plan(sql: String) = rows("EXPLAIN QUERY PLAN $sql", "detail")

    private fun row(id: String, source: String, at: Long?, fetched: Long, creator: String = "c1") = FeedItem(source, id, creator, "n", ContentType.VIDEO, id, "https://x/$id", publishedAtMillis = at, fetchedAtMillis = fetched)

    @Test fun theNoFilterPageNeedsNoSortStep() = runTest {
        val db = testGraph().db
        val plan = db.plan(bind(FEED_WHERE + NEWEST_FIRST, noFilter))
        assertFalse(plan.any { "USE TEMP B-TREE FOR ORDER BY" in it }, plan.toString())
    }

    @Test fun theGroupMembersPageNeedsNoSortStepAndSearchesFeedItemsByIndex() = runTest {
        val db = testGraph().db
        val plan = db.plan(bind(FEED_WHERE + NEWEST_FIRST, members))
        assertFalse(plan.any { "USE TEMP B-TREE FOR ORDER BY" in it }, plan.toString())
        assertTrue(plan.any { "feed_items" in it && "USING" in it && "INDEX" in it }, plan.toString())
    }

    // why: the same SQL as FeedDao.observeTypeCounts, which Room compiles with no named parameters
    @Test fun theTypeCountsReadTheCoveringIndexWithoutASortStep() = runTest {
        val db = testGraph().db
        val plan = db.plan(
            "SELECT source, creatorId, type, COUNT(*) AS items, MAX(COALESCE(publishedAtMillis, fetchedAtMillis)) AS newestMillis " +
                "FROM feed_items GROUP BY source, creatorId, type",
        )
        assertTrue(plan.any { "USING COVERING INDEX index_feed_items_source_creatorId_type_publishedAtMillis_fetchedAtMillis" in it }, plan.toString())
        assertFalse(plan.any { "USE TEMP B-TREE" in it }, plan.toString())
    }

    @Test fun theRecentPageUsesThePublishedAndFirstSeenIndexes() = runTest {
        val db = testGraph().db
        val recent = noFilter + mapOf("recentSinceMillis" to "0", "recentNowMillis" to "1000000")
        val plan = db.plan(bind(FEED_WHERE + RECENT_CLAUSE + RECENT_FIRST, recent))
        assertTrue(plan.any { "USING" in it && "INDEX" in it }, plan.toString())
        assertTrue(plan.any { "index_feed_items_firstSeenAtMillis" in it }, plan.toString())
        assertTrue(plan.any { "index_feed_items_publishedAtMillis" in it }, plan.toString())
    }

    @Test fun theOrderIsTheOldOrderOnAMixOfNullsTiesAndSources() = runTest {
        val db = testGraph().db
        db.subscriptions().insertIgnore(listOf("a", "b", "c").map { Subscription(it, "c1", "n") })
        db.feed().upsertAll(
            listOf(
                row("a1", "a", 100, 5),
                row("a2", "a", 100, 5),
                row("b1", "b", 100, 5),
                row("b2", "b", 100, 9),
                row("c1", "c", 200, 1),
                row("n1", "a", null, 7),
                row("n2", "b", null, 7),
                row("n3", "a", null, 3),
                row("n4", "c", null, 3),
                row("d1", "c", 50, 8),
            ),
        )
        val old = " ORDER BY f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC, f.source, f.itemId LIMIT :limit"
        for (flags in listOf(noFilter, members)) {
            val before = db.rows(bind(FEED_WHERE + old, flags), "itemId")
            val after = db.rows(bind(FEED_WHERE + NEWEST_FIRST, flags), "itemId")
            assertEquals(before, after)
        }
        val all = db.rows(bind(FEED_WHERE + NEWEST_FIRST, noFilter), "itemId")
        assertEquals(listOf("c1", "b2", "a1", "a2", "b1", "d1", "n1", "n2", "n3", "n4"), all)
    }
}
