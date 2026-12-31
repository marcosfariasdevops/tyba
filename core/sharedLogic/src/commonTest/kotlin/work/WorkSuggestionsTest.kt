package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private fun info(source: String, name: String, type: ContentType = ContentType.COMIC) = WorkSourceInfo(WorkKey(source, "s"), name, "https://$source", null, type)

// why: names with nothing in common, so only the media link tells that they are one
private val MEMBERS = mapOf("a" to "Harbor Lights", "b" to "Porto das Luzes", "v" to "Pier Nine", "y" to "Paper Moon", "z" to "Static Station")

/** Which works the app asks about, and which it links as other formats (ADR 0030). */
class WorkSuggestionsTest {
    private val lib = testGraph(now = 100)
    private val works: WorkRepository = lib.get()
    private val sources: WorkSourceRepository = lib.get()

    private suspend fun save(source: String, title: String, type: ContentType = ContentType.COMIC, at: Long = 1, to: TestGraph = lib) = to.db.tracked().upsert(TrackedWork(source, "s", type, title, addedAtMillis = at, updatedAtMillis = at))

    private suspend fun follow(source: String, name: String) = lib.db.subscriptions().insertIgnore(listOf(Subscription(source, "s", name, kind = SubscriptionKind.SERIES)))

    private suspend fun id(localKey: String, id: String, scheme: String = "mal", origin: ExternalIdOrigin = ExternalIdOrigin.USER) = lib.db.externalIds().put(ExternalId(localKey, scheme, id, origin, true, 1))

    private fun member(source: String, type: ContentType = ContentType.COMIC) = NewMember(MemberKey(source, SubscriptionKind.SERIES, "s"), MEMBERS.getValue(source), type = type)

    private suspend fun pairs(from: TestGraph = lib) = from.get<WorkRepository>().suggestions().first().map { it.into.home.source to it.other.home.source }

    @Test fun worksWithSimilarTitlesAreSuggestedTheFirstSavedToKeep() = runTest {
        save("b", "The Tidewatch Tapes", at = 5)
        save("a", "The Tidewatch Tape", at = 9)
        save("c", "Harbor Lights")
        val found = works.suggestions().first().single()
        assertEquals(listOf("b", "a"), listOf(found.into.home.source, found.other.home.source))
        assertEquals(setOf(WorkEvidence.TITLE), found.evidence)
        assertEquals(emptyList(), lib.db.workSources().listAll(), "nothing is joined")
    }

    @Test fun aNumberInTheTitleTellsTwoWorksApart() = runTest {
        save("a", "Harbor Lights 2")
        save("b", "Harbor Lights 3")
        assertEquals(emptyList(), pairs())
    }

    @Test fun twoTitlesOfOneSourceAreTwoWorks() = runTest {
        lib.db.tracked().insertAll(listOf("x", "y").map { TrackedWork("a", it, ContentType.COMIC, "Harbor Lights", addedAtMillis = 1, updatedAtMillis = 1) })
        assertEquals(emptyList(), pairs())
    }

    @Test fun aFilmIsNeitherSuggestedNorRelated() = runTest {
        // why: a film is a video as an episode of a series is, so only what it is keeps it out
        lib.db.tracked().insertAll(listOf("a", "c").map { TrackedWork(it, filmId("v"), ContentType.VIDEO, "Harbor Lights", addedAtMillis = 1, updatedAtMillis = 1) })
        save("b", "Harbor Lights", ContentType.VIDEO)
        save("d", "Harbor Lights")
        assertEquals(emptyList(), pairs())
        assertEquals(emptyList(), works.suggestions(info("b", "Harbor Lights", ContentType.VIDEO)).first())
        assertEquals(listOf("b"), works.related(info("d", "Harbor Lights")).first().map { it.home.source }, "the series alone")
        assertNull(works.work(WorkKey("a", filmId("v"))).first())
    }

    @Test fun oneTrackerIdIsEnough() = runTest {
        save("a", "Harbor Lights")
        save("b", "Porto das Luzes")
        id(LocalKeys.tracked("a", "s"), "7")
        id(LocalKeys.member(MemberKey("b", SubscriptionKind.SERIES, "s")), "7", origin = ExternalIdOrigin.EXTENSION)
        assertEquals(setOf(WorkEvidence.CATALOGUE_ID), works.suggestions().first().single().evidence)
    }

    @Test fun theChannelTwoSeriesAreOnIsNoSign() = runTest {
        save("a", "Harbor Lights")
        save("b", "Paper Moon")
        for (source in listOf("a", "b")) id(LocalKeys.member(MemberKey(source, SubscriptionKind.SERIES, "s")), "UC1", "youtube", ExternalIdOrigin.URL)
        assertEquals(emptyList(), pairs())
    }

    @Test fun membersOfAMediaLinkAreSuggestedByTypeThoughNotFollowed() = runTest {
        val link = lib.mediaLinkRepository.newMediaLink(member("a"), member("b"))
        lib.mediaLinkRepository.addToMediaLink(link, member("v", ContentType.VIDEO))
        lib.mediaLinkRepository.addToMediaLink(link, NewMember(MemberKey("c", SubscriptionKind.CHANNEL, "s"), "Channel"))
        val found = works.suggestions().first().single()
        assertEquals(setOf("a", "b"), setOf(found.into.home.source, found.other.home.source))
        assertEquals(setOf(WorkEvidence.MEDIA_LINK), found.evidence)
        assertEquals(listOf("v"), works.related(info("a", "Harbor Lights")).first().map { it.home.source })
    }

    @Test fun strongerEvidenceComesFirst() = runTest {
        save("a", "Harbor Lights")
        save("b", "Harbor Lights")
        lib.mediaLinkRepository.newMediaLink(member("y"), member("z"))
        assertEquals(listOf(WorkEvidence.MEDIA_LINK, WorkEvidence.TITLE), works.suggestions().first().map { it.evidence.min() })
    }

    @Test fun aFollowHasTheTypeOfItsEntries() = runTest {
        save("a", "Harbor Lights")
        follow("b", "Harbor Lights")
        assertEquals(emptyList(), pairs(), "of no type known")
        lib.db.feed().upsertAll(listOf(FeedItem("b", "1", "s", "Harbor Lights", ContentType.COMIC, "Ch 1", "https://b/1")))
        assertEquals(listOf("a" to "b"), works.suggestions().first { it.isNotEmpty() }.map { it.into.home.source to it.other.home.source })
        assertEquals(ContentType.COMIC, works.work(WorkKey("b", "s")).first()?.info?.type)
    }

    @Test fun anotherFormatIsRelatedAndNeverSuggested() = runTest {
        save("a", "Harbor Lights")
        save("v", "Harbor Lights", ContentType.VIDEO)
        save("w", "Paper Moon", ContentType.VIDEO)
        // why: a tracker numbers its series and its comics apart
        id(LocalKeys.tracked("a", "s"), "7")
        id(LocalKeys.tracked("w", "s"), "7")
        assertEquals(emptyList(), pairs())
        assertEquals(listOf("v"), works.related(info("a", "Harbor Lights")).first().map { it.home.source })
        assertEquals(listOf("a"), works.related(info("v", "Harbor Lights", ContentType.VIDEO)).first().map { it.home.source })
    }

    @Test fun aSeriesNotSavedYetIsCompared() = runTest {
        save("a", "Harbor Lights")
        val found = works.suggestions(info("new", "Harbor Lights!")).first().single()
        assertEquals(listOf("a", "new"), listOf(found.into.home.source, found.other.home.source))
        assertEquals(info("new", "Harbor Lights!"), found.other.info)
        assertEquals(emptyList(), works.suggestions(info("new", "Paper Moon")).first())
    }

    @Test fun joiningASuggestionEndsIt() = runTest {
        save("a", "Harbor Lights")
        save("b", "Harbor Lights")
        val found = works.suggestions().first().single()
        sources.join(assertNotNull(found.into.info), assertNotNull(found.other.info))
        assertEquals(emptyList(), pairs())
        val work = assertNotNull(works.work(WorkKey("b", "s")).first())
        assertEquals(listOf<Any?>(WorkKey("a", "s"), listOf("a", "b"), "a"), listOf(work.home, work.sources.map { it.key.source }, work.saved?.source))
        assertNull(works.work(WorkKey("z", "s")).first())
    }

    @Test fun worksKeptSeparateAreNotSuggestedAgainWhicheverSourcesTheyHave() = runTest {
        for (source in listOf("a", "b", "c", "d")) save(source, "Harbor Lights")
        sources.join(info("a", "Harbor Lights"), info("b", "Harbor Lights"))
        works.keepSeparate(works.suggestions().first().filter { "c" in listOf(it.into.home.source, it.other.home.source) })
        assertEquals(listOf("a" to "d"), pairs())
        sources.removeSource(WorkKey("a", "s"), WorkKey("a", "s"))
        assertEquals(listOf("b" to "d"), pairs(), "the work, now under b, is still not c")
    }

    @Test fun aLinkSuggestionDismissedBeforeStaysDismissed() = runTest {
        save("a", "Harbor Lights")
        save("b", "Harbor Lights")
        val found = works.suggestions().first().single()
        lib.prefs.set(DismissedLinksPref, separateKeys(found.into, found.other).toSet())
        assertEquals(emptyList(), pairs())
    }

    @Test fun worksKeptApartAreListedAndCanBeSuggestedAgain() = runTest {
        for (source in listOf("a", "b")) save(source, "Harbor Lights")
        assertEquals(emptyList(), works.keptSeparate().first())
        works.keepSeparate(works.suggestions().first())
        val kept = works.keptSeparate().first()
        assertEquals(listOf("a" to "b"), kept.map { it.into.home.source to it.other.home.source })
        works.suggestAgain(kept)
        assertEquals(listOf("a" to "b"), pairs())
        assertEquals(emptyList(), works.keptSeparate().first())
    }

    @Test fun aDismissedLinkSuggestionCanBeSuggestedAgain() = runTest {
        for (source in listOf("a", "b")) save(source, "Harbor Lights")
        val found = works.suggestions().first().single()
        lib.prefs.set(DismissedLinksPref, separateKeys(found.into, found.other).toSet() + "other")
        works.suggestAgain(works.keptSeparate().first())
        assertEquals(listOf("a" to "b"), pairs())
        assertEquals(setOf("other"), lib.prefs.prefValue(DismissedLinksPref))
    }

    @OptIn(FlowPreview::class)
    @Test
    fun progressOfAWorkAnswersNoNewSuggestions() = runTest {
        for (source in listOf("a", "b")) save(source, "Harbor Lights")
        val answers = works.suggestions().produceIn(backgroundScope)
        assertEquals(1, answers.receive().size)
        val row = assertNotNull(lib.db.tracked().get("a", "s"))
        lib.db.tracked().upsert(row.copy(progress = 3, updatedAtMillis = 2))
        save("c", "Harbor Lights")
        assertEquals(3, answers.receive().size)
    }

    @Test fun keepingApartIsBackedUp() = runTest {
        for (source in listOf("a", "b")) save(source, "Harbor Lights")
        works.keepSeparate(works.suggestions().first())
        val restored = testGraph()
        restored.backup.restore(lib.backup.export())
        assertEquals(2, restored.db.tracked().list().size)
        assertEquals(emptyList(), pairs(restored))
    }

    @Test fun whatTwoDevicesKeepApartIsKeptOnBoth() = runTest {
        val there = testGraph(now = 200)
        val (here, away) = listOf(lib, there).mapIndexed { i, l -> SyncStore(l.db).also { it.start("d$i") } }
        for (l in listOf(lib, there)) for (source in listOf("a", "b", "c")) save(source, "Harbor Lights", to = l)
        suspend fun keep(l: TestGraph, a: String, b: String) = l.get<WorkRepository>().run { keepSeparate(suggestions().first().filter { setOf(it.into.home.source, it.other.home.source) == setOf(a, b) }) }
        keep(lib, "a", "b")
        keep(there, "b", "c")
        away.apply(here.after(0, "d1", limit = 1_000))
        here.apply(away.after(0, "d0", limit = 1_000))
        assertEquals(listOf("a" to "c"), pairs())
        assertEquals(listOf("a" to "c"), pairs(there))
    }
}
