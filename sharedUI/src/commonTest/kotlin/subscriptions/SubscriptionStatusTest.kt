package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a card of Subscriptions says under its name, and the orders of the list (docs/ui.md). */
class SubscriptionStatusTest {
    private val seen = Subscription("rss", "a", "Alpha", lastRefreshMillis = 1)

    private fun status(sub: Subscription, news: FollowNews? = null) = followStatus(SubscriptionRow.Single(sub), listOfNotNull(news?.let { sub.key to it }).toMap(), emptyList())

    @Test fun whatIsNewGoesBeforeWhatIsWrong() {
        assertEquals(FollowStatus.UpToDate, status(seen))
        assertEquals(FollowStatus.New(3), status(seen.copy(lastError = "boom"), FollowNews(3)))
        assertEquals(FollowStatus.Live, status(seen, FollowNews(3, live = true)))
    }

    @Test fun aChannelWithNothingNewSaysWhatKeepsItSo() {
        assertEquals(FollowStatus.Failed, status(seen.copy(lastError = "boom")))
        assertEquals(FollowStatus.Waiting(9), status(seen.copy(lastError = sourceLimitError(9))))
        assertEquals(FollowStatus.NoExtension, status(seen.copy(source = "gone")))
        assertEquals(FollowStatus.Unchecked, status(seen.copy(lastRefreshMillis = null)))
        assertEquals(FollowStatus.NotInInbox, status(seen.copy(showInInbox = false)))
    }

    @Test fun nothingIsSaidUntilTheNewsAndTheExtensionsAreRead() {
        assertNull(followStatus(SubscriptionRow.Single(seen), null, emptyList()))
        assertNull(followStatus(SubscriptionRow.Single(seen), emptyMap(), null))
    }

    @Test fun theOrdersPutTheAskedForFirstAndTheUnknownLast() {
        val a = seen.copy(uploadGapMillis = null, addedAtMillis = 2)
        val b = seen.copy(creatorId = "b", name = "Beta", uploadGapMillis = 9, addedAtMillis = 3)
        val c = seen.copy(creatorId = "c", name = "Gamma", uploadGapMillis = 5, addedAtMillis = 1)
        val rows = listOf(a, b, c).map { SubscriptionRow.Single(it) }
        fun names(sort: SubscriptionSort) = rows.sortedFor(sort, mapOf(b.key to FollowNews(4), c.key to FollowNews(1, live = true))).map { it.name }
        assertEquals(listOf("Alpha", "Beta", "Gamma"), names(SubscriptionSort.NAME))
        assertEquals(listOf("Gamma", "Beta", "Alpha"), names(SubscriptionSort.NEW))
        assertEquals(listOf("Beta", "Alpha", "Gamma"), names(SubscriptionSort.ADDED))
        assertEquals(listOf("Gamma", "Beta", "Alpha"), names(SubscriptionSort.FREQUENT))
    }
}
