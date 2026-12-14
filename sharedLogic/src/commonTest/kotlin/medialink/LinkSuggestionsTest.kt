package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.firstCopies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.forCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.linkPairKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchGroups
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.normalizeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.preferredCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sameVideo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.similarNames
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.similarTitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.similarity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Suggested links (ADR 0006, docs/library.md): the matching rules and [MediaLinkRepository.linkSuggestions] for channel and series pairs. */
class LinkSuggestionsTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L

    private fun item(source: String, id: String, title: String, duration: Long? = 600, at: Long? = t0, creator: String = "c-$source") = FeedItem(source, id, creator, "Alice", ContentType.VIDEO, title, "https://$source/$id", durationSeconds = duration, publishedAtMillis = at)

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

    private fun series(source: String, id: String, name: String = "Frieren") = Subscription(source, id, name, kind = SubscriptionKind.SERIES)

    private fun entryItem(sub: Subscription, id: String, number: Double?, type: ContentType) = FeedItem(
        sub.source, id, sub.creatorId, sub.name, type, "Entry $id", "https://x/$id", publishedAtMillis = t0,
        entry = EntryRef(sub.creatorId, sub.name, null, null, number),
    )

    private fun videoRun(sub: Subscription, prefix: String, offsetMillis: Long = 0) = (1..3).map { i -> item(sub.source, "$prefix$i", "Talk number $i", at = t0 + i * day + offsetMillis, creator = sub.creatorId) }

    private fun pairs(found: List<LinkSuggestion>) = found.map { setOf(it.a.key, it.b.key) }.toSet()

    private suspend fun TestGraph.withChannels(vararg subs: Subscription) {
        db.subscriptions().insertIgnore(subs.toList())
        feedWrites.store(subs.flatMap { videoRun(it, "i-${it.source}-${it.creatorId}-", offsetMillis = if (it.source == "pt") 1000 else 0) })
    }

    @Test fun pairKeyIgnoresOrder() {
        assertEquals(linkPairKey(ytAlice.key, ptAlice.key), linkPairKey(ptAlice.key, ytAlice.key))
    }

    @Test fun channelPairsNeedSimilarNamesThreeMatchesAndDifferentSources() = runTest {
        val lib = testGraph()
        lib.withChannels(ytAlice, ptAlice, ptBob, ytAlice2)
        val found = lib.mediaLinkRepository.linkSuggestions().first()
        assertEquals(setOf(setOf(ytAlice.key, ptAlice.key), setOf(ytAlice2.key, ptAlice.key)), pairs(found))
        val s = found.first()
        assertEquals(linkPairKey(s.a.key, s.b.key), s.key)
        assertEquals(3, (s.evidence as SuggestionEvidence.SameVideos).matches.size)
    }

    @Test fun twoMatchingVideosAreNotEnough() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(ytAlice, ptAlice))
        lib.feedWrites.store(videoRun(ytAlice, "a").take(2) + videoRun(ptAlice, "b", 1000))
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun aChannelIsNeverPairedWithASeries() = runTest {
        val lib = testGraph()
        val show = series("pt", "s1", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(ytAlice, show))
        lib.feedWrites.store(videoRun(ytAlice, "a") + (1..3).map { entryItem(show, "e$it", it.toDouble(), ContentType.VIDEO) })
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun anAnimeAndAMangaWithTheSameTitleOnOneSourceAreSuggested() = runTest {
        val lib = testGraph()
        val anime = series("hub", "anime-1")
        val manga = series("hub", "manga-1")
        lib.db.subscriptions().insertIgnore(listOf(anime, manga))
        lib.feedWrites.store(listOf(entryItem(anime, "a1", 1.0, ContentType.VIDEO), entryItem(manga, "m1", 1.0, ContentType.COMIC)))
        val found = lib.mediaLinkRepository.linkSuggestions().first()
        assertEquals(setOf(setOf(anime.key, manga.key)), pairs(found))
        val evidence = found.single().evidence as SuggestionEvidence.SimilarTitles
        assertEquals(null, evidence.sharedNumbers)
        assertEquals(setOf(ContentType.VIDEO, ContentType.COMIC), setOf(evidence.typeA, evidence.typeB))
    }

    @Test fun twoCopiesOfOneTypeOnTwoSourcesAreSuggestedWithTheSharedNumbers() = runTest {
        val lib = testGraph()
        val a = series("src.a", "sa")
        val b = series("src.b", "sb")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.feedWrites.store(
            listOf(1.0, 2.0, 3.0).map { entryItem(a, "a${it.toInt()}", it, ContentType.COMIC) } +
                listOf(2.0, 3.0, 9.0).map { entryItem(b, "b${it.toInt()}", it, ContentType.COMIC) },
        )
        val found = lib.mediaLinkRepository.linkSuggestions().first()
        assertEquals(setOf(setOf(a.key, b.key)), pairs(found))
        assertEquals(SuggestionEvidence.SimilarTitles(2, ContentType.COMIC, ContentType.COMIC), found.single().evidence)
    }

    @Test fun sameTitleOnDifferentSourcesIsSuggestedEvenWithoutSharedNumbers() = runTest {
        val lib = testGraph()
        val a = series("src.a", "sa")
        val b = series("src.b", "sb")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.feedWrites.store(listOf(entryItem(a, "a1", 1.0, ContentType.COMIC), entryItem(b, "b7", 7.0, ContentType.COMIC)))
        assertEquals(SuggestionEvidence.SimilarTitles(0, ContentType.COMIC, ContentType.COMIC), lib.mediaLinkRepository.linkSuggestions().first().single().evidence)
    }

    @Test fun sameSourceAndSameTypeIsNotSuggested() = runTest {
        val lib = testGraph()
        val a = series("hub", "m1")
        val b = series("hub", "m2")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.feedWrites.store(listOf(entryItem(a, "a1", 1.0, ContentType.COMIC), entryItem(b, "b1", 1.0, ContentType.COMIC)))
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun differentTitlesAreNotSuggested() = runTest {
        val lib = testGraph()
        val a = series("src.a", "sa", "Frieren")
        val b = series("src.b", "sb", "One Piece")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.feedWrites.store(listOf(entryItem(a, "a1", 1.0, ContentType.COMIC), entryItem(b, "b1", 1.0, ContentType.COMIC)))
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun aSeriesWithoutItemsIsOnlyPairedAcrossSources() = runTest {
        val lib = testGraph()
        val sameSourceA = series("hub", "x1")
        val sameSourceB = series("hub", "x2")
        val other = series("src.b", "x3")
        lib.db.subscriptions().insertIgnore(listOf(sameSourceA, sameSourceB, other))
        assertEquals(
            setOf(setOf(sameSourceA.key, other.key), setOf(sameSourceB.key, other.key)),
            pairs(lib.mediaLinkRepository.linkSuggestions().first()),
        )
    }

    @Test fun aDismissedPairIsNotSuggestedAgain() = runTest {
        val lib = testGraph()
        val a = series("src.a", "sa")
        val b = series("src.b", "sb")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.feedWrites.store(listOf(entryItem(a, "a1", 1.0, ContentType.COMIC), entryItem(b, "b1", 1.0, ContentType.COMIC)))
        lib.mediaLinkRepository.dismissLinkSuggestion(lib.mediaLinkRepository.linkSuggestions().first().single())
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
        assertEquals(setOf(linkPairKey(a.key, b.key)), lib.prefs.prefValue(DismissedLinksPref))
    }

    @Test fun aPairAlreadyInOneLinkIsNotSuggestedButTwoLinksDoNotBlock() = runTest {
        val lib = testGraph()
        val a = series("src.a", "sa")
        val b = series("src.b", "sb")
        val c = series("src.c", "sc")
        lib.db.subscriptions().insertIgnore(listOf(a, b, c))
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        assertEquals(setOf(setOf(a.key, c.key), setOf(b.key, c.key)), pairs(lib.mediaLinkRepository.linkSuggestions().first()))
        val x = series("src.d", "sd")
        val y = series("src.e", "se")
        lib.db.subscriptions().insertIgnore(listOf(x, y))
        lib.mediaLinkRepository.newMediaLink(x.asMember(), c.asMember())
        lib.mediaLinkRepository.newMediaLink(y.asMember(), c.asMember())
        assertTrue(setOf(x.key, y.key) in pairs(lib.mediaLinkRepository.linkSuggestions().first()))
    }

    @Test fun moreEvidenceComesFirstThenTheNameOfA() = runTest {
        val lib = testGraph()
        val a1 = series("src.a", "a1", "Alpha")
        val a2 = series("src.b", "a2", "Alpha")
        val z1 = series("src.a", "z1", "Zeta")
        val z2 = series("src.b", "z2", "Zeta")
        lib.db.subscriptions().insertIgnore(listOf(z1, z2, a1, a2))
        lib.feedWrites.store(
            listOf(1.0, 2.0).flatMap { n -> listOf(entryItem(z1, "z1-${n.toInt()}", n, ContentType.COMIC), entryItem(z2, "z2-${n.toInt()}", n, ContentType.COMIC)) } +
                listOf(entryItem(a1, "a1-1", 1.0, ContentType.COMIC), entryItem(a2, "a2-1", 1.0, ContentType.COMIC)),
        )
        assertEquals(listOf("Zeta", "Alpha"), lib.mediaLinkRepository.linkSuggestions().first().map { it.a.name })
    }

    @Test fun aSeriesTypeIsItsFeedItemsMostCommonTypeElseNone() = runTest {
        val lib = testGraph()
        val manga = series("hub", "manga-1")
        val bare = series("hub", "empty-1")
        lib.db.subscriptions().insertIgnore(listOf(manga, bare, ytAlice))
        lib.feedWrites.store(listOf(entryItem(manga, "m1", 1.0, ContentType.COMIC), entryItem(manga, "m2", 2.0, ContentType.COMIC), entryItem(manga, "v1", 3.0, ContentType.VIDEO)))
        assertEquals(ContentType.COMIC, lib.mediaLinkRepository.seriesTypeOf(manga.memberKey))
        assertNull(lib.mediaLinkRepository.seriesTypeOf(bare.memberKey))
        assertNull(lib.mediaLinkRepository.seriesTypeOf(ytAlice.memberKey))
    }
}
