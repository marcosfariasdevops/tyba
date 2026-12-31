package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.useReaderConnection
import androidx.sqlite.SQLiteStatement
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FEED_WHERE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NEWEST_FIRST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PENDING_ENTRY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_FIRST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_WHERE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TYPE_COUNTS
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
    )
    private val members = noFilter + mapOf("noGroup" to "0", "allChannels" to "0")

    // why: Room rewrites the named parameters to `?` at build time; the plan is read on the same SQL with literals
    private fun bind(sql: String, flags: Map<String, String>) = Regex(":(\\w+)").replace(sql) { m ->
        when (val name = m.groupValues[1]) {
            "limit" -> "50"

            "text" -> "''"

            // why: these lists come as one JSON array each
            "members", "memberCreators", "excludedGroupMembers" -> "'[\"x\"]'"

            else -> flags[name] ?: "'x'"
        }
    }

    private suspend fun rows(db: TybaDatabase, sql: String, column: String): List<String> = db.useReaderConnection { c ->
        c.usePrepared(sql) { st: SQLiteStatement ->
            val at = (0 until st.getColumnCount()).first { st.getColumnName(it) == column }
            buildList { while (st.step()) add(st.getText(at)) }
        }
    }

    private suspend fun plan(db: TybaDatabase, sql: String) = rows(db, "EXPLAIN QUERY PLAN $sql", "detail")

    private fun row(id: String, source: String, at: Long?, fetched: Long, creator: String = "c1") = FeedItem(source, id, creator, "n", ContentType.VIDEO, id, "https://x/$id", publishedAtMillis = at, fetchedAtMillis = fetched)

    @Test fun theNoFilterPageNeedsNoSortStep() = runTest {
        val db = testGraph().db
        val plan = plan(db, bind(FEED_WHERE + NEWEST_FIRST, noFilter))
        assertFalse(plan.any { "USE TEMP B-TREE FOR ORDER BY" in it }, plan.toString())
    }

    @Test fun theGroupMembersPageNeedsNoSortStepAndSearchesFeedItemsByIndex() = runTest {
        val db = testGraph().db
        val plan = plan(db, bind(FEED_WHERE + NEWEST_FIRST, members))
        assertFalse(plan.any { "USE TEMP B-TREE FOR ORDER BY" in it }, plan.toString())
        assertTrue(plan.any { "feed_items" in it && "USING" in it && "INDEX" in it }, plan.toString())
    }

    @Test fun aPageWithoutASourceKeepsTheOrderAndTheWindowOfTheirIndexes() = runTest {
        val db = testGraph().db
        val hidden = noFilter + mapOf("anyExcludedSource" to "0", "excludedSources" to "'a'", "recentSinceMillis" to "0", "recentNowMillis" to "1000000")
        val page = plan(db, bind(FEED_WHERE + NEWEST_FIRST, hidden))
        assertFalse(page.any { "USE TEMP B-TREE FOR ORDER BY" in it }, page.toString())
        val recent = plan(db, bind(RECENT_WHERE + RECENT_FIRST, hidden))
        assertTrue(recent.any { "index_feed_items_publishedAtMillis" in it }, recent.toString())
        assertTrue(recent.any { "index_feed_items_firstSeenAtMillis" in it }, recent.toString())
    }

    @Test fun theTypeCountsReadTheCoveringIndexWithoutASortStep() = runTest {
        val db = testGraph().db
        val plan = plan(db, TYPE_COUNTS)
        assertTrue(plan.any { "USING COVERING INDEX index_feed_items_source_creatorId_type_publishedAtMillis_fetchedAtMillis" in it }, plan.toString())
        assertFalse(plan.any { "USE TEMP B-TREE" in it }, plan.toString())
    }

    // why: sorting the window took 140 ms with 200,000 rows (#1995); the dated rows and, when there are many, the undated ones come in the order of their index,
    // where only rows of one time are sorted, and the two full sorts left are of a few undated rows and of the pages put together. The parameters stay
    // unbound, as Room prepares the query: with literals SQLite drops the picks that are off and can choose other indexes
    @Test fun theRecentPageReadsItsRowsInTheOrderOfTheirIndexes() = runTest {
        val plan = plan(testGraph().db, RECENT_WHERE + RECENT_FIRST)
        assertEquals(2, plan.count { "USE TEMP B-TREE FOR LAST 2 TERMS OF ORDER BY" in it }, plan.toString())
        assertEquals(2, plan.count { "USE TEMP B-TREE FOR ORDER BY" in it }, plan.toString())
        assertEquals(1, plan.count { "SEARCH f USING INDEX index_feed_items_publishedAtMillis (publishedAtMillis>? AND publishedAtMillis<?)" in it }, plan.toString())
        assertEquals(1, plan.count { "SEARCH f USING INDEX index_feed_items_publishedAtMillis (publishedAtMillis=?)" in it }, plan.toString())
        assertEquals(1, plan.count { "SEARCH f USING INDEX index_feed_items_firstSeenAtMillis (firstSeenAtMillis>?)" in it }, plan.toString())
        assertFalse(plan.any { "SCAN f USING" in it }, plan.toString())
    }

    @Test fun anInboxEntryFindsItsCopiesAndFollowsByIndex() = runTest {
        val db = testGraph().db
        val plan = plan(
            db,
            "SELECT e.* FROM inbox_events e JOIN follow_states f ON f.source = e.subSource AND f.creatorId = e.subCreatorId AND f.generation = e.generation WHERE $PENDING_ENTRY",
        )
        // why: each pending entry asks for its other copies, their follows and its subscription, so a scan of any of them would make the Inbox's cost the square of its size
        assertTrue(plan.none { Regex("""SCAN (a|fa|u|fu|o|fo|s|os)\b""").containsMatchIn(it) }, plan.toString())
        assertTrue(plan.any { "index_inbox_events_entryKey" in it }, plan.toString())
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
            val before = rows(db, bind(FEED_WHERE + old, flags), "itemId")
            val after = rows(db, bind(FEED_WHERE + NEWEST_FIRST, flags), "itemId")
            assertEquals(before, after)
        }
        val all = rows(db, bind(FEED_WHERE + NEWEST_FIRST, noFilter), "itemId")
        assertEquals(listOf("c1", "b2", "a1", "a2", "b1", "d1", "n1", "n2", "n3", "n4"), all)
    }
}
