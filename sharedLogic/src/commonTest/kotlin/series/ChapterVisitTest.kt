package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val SOURCE = "test.ext"

// why: chapter 2 and 3 come from several groups and chapter 2 also in Portuguese; 4 has a spoiler in its title and 5 is members only;
// volume 2 opens with a Portuguese and an English release of chapter 10, and its chapter 12 exists in French and Portuguese only
private const val BUNDLE = """
const ch = (s, n, id, language, group, extra = {}) => ({ id, type: "comic", title: "Chapter " + n, url: "u", language, group,
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v" + s, section: s, number: n }, ...extra });
globalThis.extension = {
  series: (id) => ({ id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 }, { id: "v2", title: "Volume 2", number: 2 } ] }),
  section: (seriesId, sectionId) => sectionId === "v1"
    ? { items: [ch(1, 1, "c1a", "en", "A"), ch(1, 2, "c2a", "en", "A"), ch(1, 2, "c2b", "en", "B"), ch(1, 2, "c2pt", "pt-BR", "A"),
        ch(1, 3, "c3b", "en", "B"), ch(1, 3, "c3a", "en", "A", { creator: { id: "g", name: "Scanner Group" } }), ch(1, 4, "c4", "en", "A", { title: "Spoiler ahead" }), ch(1, 5, "c5", "en", "A", { membersOnly: true })] }
    : { items: [ch(2, 10, "c10pt", "pt-BR", "A"), ch(2, 10, "c10en", "en", "B"), ch(2, 11, "c11", "en", "A"), ch(2, 12, "c12fr", "fr", "X"), ch(2, 12, "c12pt", "pt-BR", "X")] }
};"""

class ChapterVisitTest {
    private val keys = Keys()

    private fun graph(): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = { 1_000_000L },
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
            )
            l.prefs.set(ReadingLanguagesPref, "en,pt")
        }
        return l
    }

    private fun ref(section: Int) = EntryRef("cm", "Comic", "v$section", section)

    private val volumeTwo = setOf("c10pt", "c10en", "c11", "c12fr", "c12pt")

    private fun refOf(id: String) = ref(if (id in volumeTwo) 2 else 1)

    private suspend fun TestGraph.next(from: String) = seriesRepository.readerNext(SOURCE, refOf(from), from)?.id
    private suspend fun TestGraph.previous(from: String) = seriesRepository.readerPrevious(SOURCE, refOf(from), from)?.id

    @Test fun nextLeavesTheOtherTranslationsOfTheOpenChapterBehind() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c2a", l.next("c1a"))
        assertEquals("c3a", l.next("c2a"), "not c2b or c2pt")
        assertEquals("c3a", l.next("c2pt"), "the Portuguese chapter 2 moves on to chapter 3, not to its own translations")
        l.scope.cancel()
    }

    @Test fun continueLeavesTheOtherReleasesOfTheChapterReadBehind() = runBlocking<Unit> {
        val l = graph()
        suspend fun continued(read: String, number: Double): String? {
            // why: this graph's clock stands still, so an earlier read would tie with this one
            l.history.clear()
            l.history.markWatched(PlayItem(SOURCE, read, ContentType.COMIC, "Chapter", "u", entry = refOf(read).copy(number = number)))
            return l.seriesRepository.seriesContinue(SOURCE, "cm").first()?.item?.itemId
        }
        assertEquals("c3a", continued("c2a", 2.0), "chapter 2 is read, so neither c2b nor c2pt")
        assertEquals("c11", continued("c10pt", 10.0))
        l.scope.cancel()
    }

    @Test fun nextAndPreviousStayWithTheGroupAndLanguageBeingRead() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c2b", l.previous("c3b"), "group B, as the chapter being read")
        assertEquals("c2a", l.previous("c3a"))
        assertEquals("c3b", l.next("c2b"))
        l.scope.cancel()
    }

    @Test fun aChapterWithNoReleaseInTheLanguageBeingReadFollowsTheReadingLanguageOrder() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c12pt", l.next("c11"), "Portuguese is covered by the user's pt, French is not listed")
        assertEquals("c10en", l.previous("c11"), "the English release of chapter 10, not the Portuguese one that comes first")
        l.prefs.set(ReadingLanguagesPref, "fr,en")
        assertEquals("c12fr", l.next("c11"))
        l.scope.cancel()
    }

    @Test fun nextCrossesIntoTheNextVolumeAtOneReleaseOfItsFirstChapter() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c10en", l.next("c5"), "English like the chapter being read, not the Portuguese release listed first")
        assertEquals("c5", l.previous("c10en"))
        l.scope.cancel()
    }

    @Test fun chaptersTheDistractionRulesHideAreSkippedAndStillOpenWhenChosen() = runBlocking<Unit> {
        val l = graph()
        assertEquals("c4", l.next("c3a"))
        assertEquals("c5", l.next("c4"))
        l.prefs.set(HiddenWordsPref, listOf(HiddenWord("spoiler")))
        assertEquals("c5", l.next("c3a"), "a hidden word in the chapter's title")
        l.prefs.set(HideMembersOnlyPref, true)
        assertEquals("c10en", l.next("c3a"), "members only chapters are hidden too")
        assertEquals("c3b", l.previous("c10en"), "group B, as the chapter being read")
        assertEquals("c3a", l.previous("c4"), "a hidden chapter the user opened still has neighbours")
        assertEquals("c10en", l.next("c4"))
        l.scope.cancel()
    }

    @Test fun theListPrefersAReleaseNoRuleHidesAndKeepsAChapterThatHasNoOther() {
        fun release(id: String, number: Int, title: String) = Item(id, ContentType.COMIC, title, "u", language = "en", entry = ref(1).copy(number = number.toDouble()))
        val listed = listOf(release("c1", 1, "One"), release("c2x", 2, "Spoiler"), release("c2", 2, "Two"), release("c3x", 3, "Spoiler"))
        val visit = ChapterVisit(listOf("en")) { it.title == "Spoiler" }
        assertEquals(listOf("c1", "c2", "c3x"), visit.releases(listed, "c1").map { it.id })
        assertEquals(listOf("c1", "c2x", "c3x"), visit.releases(listed, "c2x").map { it.id }, "the open chapter is listed as it is")
    }

    @Test fun aHiddenWordForChannelNamesNeverHidesAChapterByItsCreator() = runBlocking<Unit> {
        val l = graph()
        l.prefs.set(HiddenWordsPref, listOf(HiddenWord("scanner", inChannel = true)))
        assertEquals("c3a", l.next("c2a"), "only the title is matched")
        l.scope.cancel()
    }

    @Test fun skipReadPassesOverAnEntryWhoseOpenedTranslationIsFinished() = runBlocking<Unit> {
        val l = graph()
        l.history.recordPageProgress(PlayItem(SOURCE, "c2a", ContentType.COMIC, "Chapter 2", "u", entry = EntryRef("cm", "Comic", "v1", 1, 2.0)), 4, 5)
        assertEquals("c3a", l.seriesRepository.readerNext(SOURCE, ref(1), "c1a", skipRead = true)!!.id)
        assertEquals("c2a", l.seriesRepository.readerNext(SOURCE, ref(1), "c1a", skipRead = false)!!.id)
        l.scope.cancel()
    }

    @Test fun theReleasesOfAListAreTheOnesNextAndPreviousOpen() {
        fun release(number: Int, id: String, language: String, group: String, unavailable: String? = null) = Item(id, ContentType.COMIC, "Chapter $number", "u", entry = ref(1).copy(number = number.toDouble()), language = language, group = group, unavailable = unavailable)
        val listed = listOf(
            release(1, "1a", "en", "A"),
            release(1, "1b", "en", "B"),
            release(2, "2a", "en", "A"),
            release(2, "2pt", "pt-BR", "B"),
            release(2, "2b", "en", "B"),
            release(3, "3fr", "fr", "C"),
            release(3, "3pt", "pt-BR", "A"),
            release(4, "4", "en", "A", unavailable = "Licensed"),
        )
        val visit = ChapterVisit(listOf("en", "pt"))
        assertEquals(listOf("1b", "2b", "3pt"), visit.releases(listed, "1b").map { it.id })
        assertEquals(listOf("1a", "2a", "3pt"), visit.releases(listed, "1a").map { it.id })
        assertEquals(listOf("1b", "2pt", "3pt"), visit.releases(listed, "2pt").map { it.id }, "nothing in Portuguese for chapter 1, so the group decides")
        assertEquals(listOf("1a", "2a", "3pt", "4"), visit.releases(listed, "4").map { it.id }, "the open chapter stays listed")
        assertEquals(listOf("1a", "2a", "3pt"), visit.releases(listed, "elsewhere").map { it.id }, "the reading order alone")
    }

    @Test fun theEndsHaveNoNeighbour() = runBlocking<Unit> {
        val l = graph()
        assertNull(l.previous("c1a"))
        assertNull(l.next("c12pt"))
        l.scope.cancel()
    }
}
