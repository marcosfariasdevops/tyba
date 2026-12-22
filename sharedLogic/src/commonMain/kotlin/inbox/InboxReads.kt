package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxGroupRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.settled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** When this event counts from: its publication, or its discovery when it has no date or one more than a day after it was first seen. */
public val InboxEvent.eventAtMillis: Long
    get() = publishedAtMillis?.takeIf { it <= firstSeenAtMillis + DAY_MILLIS } ?: firstSeenAtMillis

/** The follow this event came from. */
internal val InboxEvent.follow: SubKey get() = SubKey(subSource, subCreatorId)

// why: an event does not store whether its item is a short or members-only, so the queries of [InboxDao] apply those switches by the feed row,
// and what is left to check here is the hidden words

/** Whether [rules], the Feed's distraction rules, leave this event in the Inbox. */
internal fun InboxEvent.passes(rules: Distractions): Boolean = !rules.hides(Surface.FEED, Candidate(source, creatorId, creatorName, title, type, short = false))

private fun InboxGroupRow.passes(rules: Distractions): Boolean = !rules.hides(Surface.FEED, Candidate(source, null, entryCreator, entryTitle.orEmpty(), type, short = false))

/**
 * The parts of the pending groups as the Feed's distraction rules of [prefs] leave them, before the content gate: recording ignores those
 * rules, so an entry is back once its rule goes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TybaDatabase.pendingParts(prefs: PrefStore): Flow<List<InboxGroupRow>> = prefs.distractions().flatMapLatest { rules ->
    // why: a hidden word is matched against each title, so only then does the query give up its sums and answer entry by entry
    val perEntry = rules.filtersAfterSql(Surface.FEED)
    pendingChanges().map {
        val parts = inbox().pendingGroupParts(!rules.hideShorts, !rules.hideLives, !rules.hideMembersOnly, perEntry)
        if (perEntry) parts.filter { it.passes(rules) } else parts
    }
}

// why: a refresh round writes these two feed tables for every follow and the grouped query goes through every pending event, so their
// writes settle first; a new event, an acknowledgement or a follow's "Show in Inbox" is read at once. Only the settled flow says that the
// first read is due, so a new collector reads once
private fun TybaDatabase.pendingChanges(): Flow<Unit> = merge(
    invalidationTracker.createFlow("inbox_events", "follow_states", emitInitialState = false).map { },
    subscriptions().observeHiddenFromInbox().distinctUntilChanged().drop(1).map { },
    invalidationTracker.createFlow("feed_items", "subscriptions").settled().map { },
).conflate()
