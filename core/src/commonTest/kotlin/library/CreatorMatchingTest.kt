package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CreatorMatchingTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L

    private fun item(source: String, id: String, title: String, duration: Long? = 600, at: Long? = t0, creator: String = "c-$source") =
        FeedItem(source, id, creator, "Alice", ContentType.VIDEO, title, "https://$source/$id", durationSeconds = duration, publishedAtMillis = at)

    @Test fun normalizeFoldsCaseDiacriticsPunctuationAndWhitespace() {
        assertEquals("cafe creme", normalizeText("  Café   Crème! "))
        assertEquals("ola mundo 2", normalizeText("Olá, MUNDO — #2"))
        assertEquals("a b", normalizeText("a\t\n_b"))
        assertEquals("", normalizeText("!!! ???"))
        assertEquals("naive", normalizeText("naïve"))
    }

    @Test fun similarityIsOneForEqualAndDropsWithEdits() {
        assertEquals(1.0, similarity("abc", "abc"))
        assertEquals(1.0, similarity("", ""))
        assertEquals(0.75, similarity("abcd", "abce"))
        assertEquals(0.0, similarity("abc", "xyz"))
    }

    @Test fun namesMatchWhenEqualWithoutSpacesByPrefixOrClose() {
        assertTrue(similarNames("Linus Tech Tips", "LinusTechTips"))
        assertTrue(similarNames("Ñandú Música", "nandu musica"))
        assertTrue(similarNames("Veritasium", "Veritasium (PeerTube)"))
        assertTrue(similarNames("Kurzgesagt", "Kurzgesagtt"))
        assertFalse(similarNames("TV", "TV Globo"))
        assertFalse(similarNames("Alice", "Bob"))
        assertFalse(similarNames("Veritasium", "Veritasiumextra"))
        assertFalse(similarNames("", "Alice"))
        assertFalse(similarNames("!!!", "???"))
    }

    @Test fun titlesMatchWhenNormalizedEqualOrAboveTheThreshold() {
        assertTrue(similarTitles("How Rockets Work | Part 1", "how rockets work - part 1"))
        assertTrue(similarTitles("Building a desk from scratch", "Building a desk from scratch!!"))
        assertTrue(similarTitles("Building a desk from scratch", "Building a desk from scratc"))
        assertFalse(similarTitles("Building a desk", "Building a chair"))
        assertFalse(similarTitles("Episode 10", "Episode 11 bonus"))
        assertFalse(similarTitles("Episode 10 of the long series", "Episode 11 of the long series"))
        assertTrue(similarTitles("Episode 10 of the long series", "Episode 10 of the long series!"))
        assertFalse(similarTitles("", ""))
    }

    @Test fun sameVideoNeedsTitleDurationAndDateOnAnotherSource() {
        val a = item("yt", "1", "Rockets")
        assertTrue(sameVideo(a, item("pt", "9", "rockets", duration = 602, at = t0 + 3 * day)))
        assertTrue(sameVideo(a, item("pt", "9", "rockets", duration = 598, at = t0 - 3 * day)))
        assertFalse(sameVideo(a, item("pt", "9", "rockets", duration = 603)))
        assertFalse(sameVideo(a, item("pt", "9", "rockets", at = t0 + 3 * day + 1)))
        assertFalse(sameVideo(a, item("pt", "9", "rockets", duration = null)))
        assertFalse(sameVideo(a, item("pt", "9", "rockets", at = null)))
        assertFalse(sameVideo(a, item("yt", "2", "rockets")))
        assertFalse(sameVideo(a, item("pt", "9", "boats")))
    }

    @Test fun groupsHoldOneCopyPerSource() {
        val yt = item("yt", "1", "Rockets")
        val pt = item("pt", "2", "Rockets", at = t0 + day)
        val od = item("od", "3", "Rockets", at = t0 + 2 * day)
        val ytAgain = item("yt", "4", "Rockets", at = t0 + day)
        val other = item("pt", "5", "Boats")
        val groups = matchGroups(listOf(od, other, pt, yt, ytAgain))
        assertEquals(listOf(listOf(yt, pt, od)), groups.filter { yt in it })
        assertTrue(groups.none { ytAgain in it && yt in it })
        assertTrue(groups.none { other in it })
    }

    @Test fun groupsCloseAfterTheWindow() {
        val a = item("yt", "1", "Weekly news")
        val b = item("pt", "2", "Weekly news", at = t0 + 7 * day)
        val c = item("pt", "3", "Weekly news", at = t0 + day)
        assertEquals(listOf(listOf(a, c)), matchGroups(listOf(a, b, c)))
    }

    @Test fun matchGroupsSkipsItemsWithoutDurationOrDate() {
        assertEquals(emptyList(), matchGroups(listOf(item("yt", "1", "Live", duration = null), item("pt", "2", "Live", duration = null))))
        assertEquals(emptyList(), matchGroups(listOf(item("yt", "1", "X", at = null), item("pt", "2", "X", at = null))))
    }

    @Test fun preferredCopyTakesTheOverrideThenTheOrder() {
        val yt = item("yt", "1", "A")
        val pt = item("pt", "2", "A")
        val od = item("od", "3", "A")
        assertEquals(pt, preferredCopy(listOf(yt, pt, od), listOf("pt", "yt"), null))
        assertEquals(od, preferredCopy(listOf(yt, pt, od), listOf("pt", "yt"), "od"))
        assertEquals(pt, preferredCopy(listOf(yt, pt), listOf("pt", "yt"), "od"))
        assertEquals(od, preferredCopy(listOf(yt, od), emptyList(), null))
    }

    @Test fun sourceOrderAppendsRssAndInstallOrder() {
        assertEquals(listOf(RSS_SOURCE, "yt", "pt"), sourceOrder(emptyList(), listOf("yt", "pt")))
        assertEquals(listOf("pt", RSS_SOURCE, "yt", "od"), sourceOrder(listOf("pt", RSS_SOURCE), listOf("yt", "pt", "od")))
    }

    @Test fun forCopyKeepsPositionAndFinishedOnTheCopy() {
        val e = HistoryEntry("yt", "1", ContentType.VIDEO, "A", "u", "c-yt", "Alice", null, 120_000, 600_000, 5, finished = false, partId = "p", partIndex = 1, partCount = 2, partsKind = "parts", deviceId = "d")
        val copy = item("pt", "2", "A (pt)", duration = 601)
        val r = e.forCopy(copy)
        assertEquals(ItemKey("pt", "2"), ItemKey(r.source, r.itemId))
        assertEquals(120_000, r.positionMillis)
        assertEquals(601_000, r.durationMillis)
        assertEquals("A (pt)", r.title)
        assertEquals("d", r.deviceId)
        assertNull(r.partId)
        assertEquals(5, r.lastWatchedAtMillis)
    }

    @Test fun firstCopiesDropsCopiesOfKnownOrEarlierItemsOfTheSameCreator() {
        val creatorOf = mapOf(SubKey("yt", "c-yt") to 1L, SubKey("pt", "c-pt") to 1L, SubKey("od", "c-od") to 2L)
        val known = item("yt", "1", "Rockets")
        val copyOfKnown = item("pt", "2", "Rockets", at = t0 + day)
        val newYt = item("yt", "3", "Boats", at = t0 + day)
        val newPt = item("pt", "4", "Boats", at = t0 + day)
        val otherCreator = item("od", "5", "Rockets")
        val unlinked = item("x", "6", "Rockets")
        assertEquals(listOf(newYt, otherCreator, unlinked), firstCopies(listOf(copyOfKnown, newYt, newPt, otherCreator, unlinked), listOf(known)) { creatorOf[it] })
    }

    @Test fun firstCopiesKeepsTwoUploadsOnOneSource() {
        val creatorOf = { _: SubKey -> 1L }
        val a = item("yt", "1", "Rockets")
        val b = item("yt", "2", "Rockets")
        assertEquals(listOf(a, b), firstCopies(listOf(a, b), emptyList(), creatorOf))
    }

    private val ytAlice = Subscription("yt", "c-yt", "Alice")
    private val ptAlice = Subscription("pt", "c-pt", "alice")
    private val ptBob = Subscription("pt", "c-bob", "Bob")
    private val ytAlice2 = Subscription("yt", "c-yt2", "Alice ")

    @Test fun nameCandidatesFollowTheLinkRulesAndDismissals() {
        val subs = listOf(ytAlice, ptAlice, ptBob, ytAlice2)
        assertEquals(setOf(linkPairKey(ytAlice.key, ptAlice.key), linkPairKey(ytAlice2.key, ptAlice.key)), nameCandidates(subs, MediaLinks.EMPTY, emptySet()).map { linkPairKey(it.first.key, it.second.key) }.toSet())
        val dismissed = setOf(linkPairKey(ptAlice.key, ytAlice.key))
        assertEquals(listOf(ptAlice.key to ytAlice2.key), nameCandidates(subs, MediaLinks.EMPTY, dismissed).map { it.first.key to it.second.key })
        val link = MediaLink(7, "Alice")
        val linked = mediaLinks(listOf(link), listOf(ytAlice, ptAlice).mapIndexed { i, s -> MediaLinkMember(7, s.source, SubscriptionKind.CHANNEL, s.creatorId, s.name, position = i) }, subs)
        assertEquals(setOf(linkPairKey(ytAlice2.key, ptAlice.key)), nameCandidates(subs, linked, emptySet()).map { linkPairKey(it.first.key, it.second.key) }.toSet())
    }

    @Test fun pairKeyIgnoresOrder() {
        assertEquals(linkPairKey(ytAlice.key, ptAlice.key), linkPairKey(ptAlice.key, ytAlice.key))
    }

    @Test fun suggestionNeedsThreeMatches() {
        val a = (1..3).map { item("yt", "y$it", "Video $it", at = t0 + it * day, creator = "c-yt") }
        val b = (1..3).map { item("pt", "p$it", "video $it", at = t0 + it * day + 1000, creator = "c-pt") }
        val s = suggestion(ytAlice to ptAlice, a, b)!!
        assertEquals(listOf(a[2] to b[2], a[1] to b[1], a[0] to b[0]), s.matches)
        assertNull(suggestion(ytAlice to ptAlice, a.take(2), b))
    }
}
