package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** docs/library.md, "Age ratings": what a follow counts as. A series counts by its stored rating, everything else by its source's default. */
class FollowGateTest {
    private val graph = testGraph()
    private val work = Subscription("mix", "w", "Work", kind = SubscriptionKind.SERIES)
    private val channel = Subscription("mix", "c", "Channel")
    private val blur = ContentGate(sfwMode = true, mixedSources = setOf("mix"), storedMixedSources = setOf("mix"))

    private suspend fun store(source: String, id: String, rating: ContentRating? = ContentRating.EROTICA) = graph.sourceCalls.write(CacheEntry.series(source, id), Series(id, id, "u", contentRating = rating))

    private suspend fun ratings() = graph.gatekeeper.followGate().first { it.followRatings != null }.followRatings

    @Test fun aSeriesCountsByItsStoredRating() = runBlocking {
        graph.db.subscriptions().insertIgnore(listOf(work, work.copy(creatorId = "unrated"), channel))
        store("mix", "w")
        store("mix", "unrated", null)
        store("mix", "stranger")
        assertEquals(mapOf(SubKey("mix", "w") to ContentRating.EROTICA), ratings())
        val gate = blur.copy(followRatings = ratings())
        assertEquals(ContentVisibility.BLUR, gate.visibility(work))
        assertEquals(ContentVisibility.HIDE, gate.copy(style = SfwStyle.HIDE).visibility(work))
        assertEquals(ContentVisibility.SHOW, gate.copy(sfwMode = false).visibility(work))
    }

    @Test fun anUnratedChannelOfAMixedSourceStillShows() {
        assertEquals(ContentVisibility.SHOW, blur.visibility(channel))
        assertEquals(ContentVisibility.BLUR, blur.copy(storedAdultSources = setOf("mix"), adultSources = setOf("mix")).visibility(channel))
    }

    @Test fun aFollowIsJudgedTheSameOnALivePage() {
        val page = ContentGate(sfwMode = true, style = SfwStyle.HIDE, storedAdultSources = setOf("named")).livePage()
        val named = channel.copy(source = "named")
        assertEquals(ContentVisibility.SHOW, page.visibility("named", null, stored = true))
        assertEquals(ContentVisibility.HIDE, page.visibility(named))
        assertEquals(HiddenBy.SFW_MODE, page.followsHiddenBy(listOf(MemberKey("named", SubscriptionKind.CHANNEL, "c"))))
    }

    @Test fun theAgeLimitHidesAFollowWithSfwModeOff() = assertEquals(ContentVisibility.HIDE, ContentGate(max = ContentRating.SUGGESTIVE, followRatings = mapOf(SubKey("mix", "w") to ContentRating.EROTICA)).visibility(work))

    @Test fun aSeriesIsMaskedWhileTheRatingsAreRead() {
        val reading = blur.copy(followRatings = null)
        assertEquals(ContentVisibility.BLUR, reading.visibility(work))
        assertEquals(ContentVisibility.SHOW, reading.visibility(channel))
        assertEquals(ContentVisibility.SHOW, reading.copy(sfwMode = false).visibility(work))
    }

    @Test fun theMemberOfAMediaLinkNobodyFollowsHasItsRatingToo() = runBlocking {
        val member = MemberKey("mix", SubscriptionKind.SERIES, "w")
        graph.mediaLinkRepository.newMediaLink(NewMember(member, "Work"), NewMember(MemberKey("mix", SubscriptionKind.CHANNEL, "c"), "Channel"))
        store("mix", "w")
        assertEquals(ContentVisibility.BLUR, blur.copy(followRatings = ratings()).visibility(member))
    }

    @Test fun pruningKeepsTheSeriesOfFollowsAndMembers() = runBlocking<Unit> {
        graph.db.subscriptions().insertIgnore(listOf(work))
        graph.mediaLinkRepository.newMediaLink(NewMember(MemberKey("mix", SubscriptionKind.SERIES, "m"), "M"), NewMember(MemberKey("mix", SubscriptionKind.CHANNEL, "c"), "C"))
        listOf("w", "m", "stranger").forEach { store("mix", it) }
        graph.db.channelCache().deleteFetchedBefore(Long.MAX_VALUE)
        assertEquals(setOf(SubKey("mix", "w"), SubKey("mix", "m")), ratings()?.keys)
        assertNotNull(graph.sourceCalls.read(CacheEntry.series("mix", "w")))
        assertNull(graph.sourceCalls.read(CacheEntry.series("mix", "stranger")))
    }
}
