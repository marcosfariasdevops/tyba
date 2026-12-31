package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberView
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

    private val other = seen.copy(creatorId = "b", name = "Beta")

    private fun link(vararg subs: Subscription, unfollowed: Subscription? = null): SubscriptionRow.Linked {
        fun member(s: Subscription, followed: Boolean) = MemberView(MediaLinkMember(1, s.source, s.kind, s.creatorId, s.name), s.takeIf { followed })
        return SubscriptionRow.Linked(MediaLinkView(MediaLink(1, "Link"), subs.map { member(it, true) } + listOfNotNull(unfollowed?.let { member(it, false) })))
    }

    private fun status(row: SubscriptionRow, vararg news: Pair<Subscription, FollowNews>) = followStatus(row, news.associate { (sub, own) -> sub.key to own }, emptyList())

    @Test fun aMediaLinkAddsUpWhatIsNewInItsChannels() {
        assertEquals(FollowStatus.New(5), status(link(seen, other), seen to FollowNews(2), other to FollowNews(3)))
        assertEquals(FollowStatus.Live, status(link(seen, other), seen to FollowNews(2), other to FollowNews(1, live = true)))
        assertEquals(FollowStatus.UpToDate, status(link(seen), other to FollowNews(3)))
    }

    @Test fun oneFailedChannelIsEnoughForAMediaLinkToSayIt() {
        assertEquals(FollowStatus.Failed, status(link(seen, other.copy(lastError = "boom"))))
    }

    @Test fun whatHoldsAMediaLinkBackIsSaidOnlyWhenItHoldsEveryChannel() {
        fun both(status: FollowStatus, held: Subscription.() -> Subscription) {
            assertEquals(status, status(link(seen.held(), other.held())))
            assertEquals(FollowStatus.UpToDate, status(link(seen, other.held())), "one of two: $status")
        }
        both(FollowStatus.NoExtension) { copy(source = "gone") }
        both(FollowStatus.Unchecked) { copy(lastRefreshMillis = null) }
        both(FollowStatus.NotInInbox) { copy(showInInbox = false) }
        both(FollowStatus.Waiting(9)) { copy(lastError = sourceLimitError(9)) }
        assertEquals(FollowStatus.Waiting(4), status(link(seen.copy(lastError = sourceLimitError(9)), other.copy(lastError = sourceLimitError(4)))))
    }

    @Test fun aMediaLinkCountsOnlyTheChannelsThatAreFollowed() {
        assertNull(status(link(unfollowed = seen)))
        assertEquals(FollowStatus.Unchecked, status(link(seen.copy(lastRefreshMillis = null), unfollowed = other)))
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
