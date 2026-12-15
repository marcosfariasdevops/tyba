package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.subscriptionRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.subscriptionsOnScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubscriptionRowsTest {
    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "alice pt")
    private val rss = Subscription(RSS_SOURCE, "http://alice", "Alice's blog")
    private val bob = Subscription(YOUTUBE_SOURCE, "UCb", "bob")
    private val all = listOf(yt, pt, rss, bob)

    private fun member(link: MediaLink, key: MemberKey, pos: Int) = MediaLinkMember(link.id, key.source, key.kind, key.refId, key.refId, position = pos)
    private fun link(id: Long, name: String, vararg keys: MemberKey, at: Long = id) = MediaLink(id = id, name = name, createdAtMillis = at).let { l ->
        l to keys.mapIndexed { i, k -> member(l, k, i) }
    }

    private fun links(subs: List<Subscription>, vararg built: Pair<MediaLink, List<MediaLinkMember>>) = mediaLinks(built.map { it.first }, built.flatMap { it.second }, subs)

    private val ghost = MemberKey("manga.ext", SubscriptionKind.SERIES, "m")

    @Test fun aSubscriptionInTwoLinksHasNoSingleRowAndBothLinkRowsShow() {
        val l = links(all, link(1, "Zed", yt.memberKey, pt.memberKey), link(2, "Alice cut", yt.memberKey, rss.memberKey))
        val rows = subscriptionRows(all, l)
        assertEquals(listOf("Alice cut", "bob", "Zed"), rows.map { it.name })
        assertEquals(listOf(2L, 1L), rows.filterIsInstance<SubscriptionRow.Linked>().map { it.link.id })
        assertEquals(listOf(bob), rows.filterIsInstance<SubscriptionRow.Single>().map { it.subscription })
    }

    @Test fun rowsAreSortedByNameIgnoringCase() {
        val rows = subscriptionRows(all, links(all, link(1, "alpha", yt.memberKey, pt.memberKey)))
        assertEquals(listOf("alpha", "Alice's blog", "bob").sortedBy { it.lowercase() }, rows.map { it.name })
    }

    @Test fun aLinkPassesAFilterWhenAnyMemberPasses() {
        val l = links(all, link(1, "Alice", yt.memberKey, pt.memberKey), link(2, "Other", rss.memberKey, ghost))
        val rows = subscriptionRows(listOf(pt), l)
        assertEquals(listOf("Alice"), rows.map { it.name })
        assertTrue(rows.single() is SubscriptionRow.Linked)
        assertEquals(emptyList(), subscriptionRows(listOf(bob), l).filterIsInstance<SubscriptionRow.Linked>())
        assertEquals(listOf("Other"), subscriptionRows(listOf(rss), l).map { it.name })
    }

    @Test fun unfilteredAlsoListsLinksWithNoFollowedMember() {
        val l = links(listOf(bob), link(1, "Nobody", pt.memberKey, ghost))
        assertEquals(listOf("bob"), subscriptionRows(listOf(bob), l).map { it.name })
        assertEquals(listOf("bob", "Nobody").sortedBy { it.lowercase() }, subscriptionRows(listOf(bob), l, unfiltered = true).map { it.name })
        assertEquals(listOf("Nobody"), subscriptionRows(emptyList(), l, unfiltered = true).map { it.name })
    }

    @Test fun rowKeys() {
        val l = links(all, link(7, "Alice", yt.memberKey, pt.memberKey))
        val rows = subscriptionRows(all, l)
        assertEquals("link" + Char(0) + 7, rows.first { it is SubscriptionRow.Linked }.key)
        assertEquals(bob.source + Char(0) + bob.creatorId, rows.first { it is SubscriptionRow.Single && it.subscription == bob }.key)
    }

    @Test fun onScreenFlattensRowsAndALinkContributesItsFollowedMembers() {
        val l = links(all, link(1, "Alice", yt.memberKey, pt.memberKey, ghost))
        val rows = subscriptionRows(all, l)
        val linked = rows.filterIsInstance<SubscriptionRow.Linked>().single()
        val single = rows.filterIsInstance<SubscriptionRow.Single>().first()
        val keys = setOf<Any?>(single.key, linked.key, "suggested")
        assertEquals(rss, single.subscription)
        assertEquals(listOf(yt, pt, rss), subscriptionsOnScreen(rows, keys))
        assertEquals(listOf(yt, pt), subscriptionsOnScreen(listOf(linked), keys))
        assertEquals(emptyList(), subscriptionsOnScreen(rows, emptySet()))
    }
}
