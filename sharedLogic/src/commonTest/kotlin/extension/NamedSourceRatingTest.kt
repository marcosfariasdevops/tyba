package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals

private const val EXT = "test.ext"
private const val REPO = "https://repo.test/index.json"

/** #1739: a stored row keeps only the extension's id, whichever of its named sources listed it. */
class NamedSourceRatingTest {
    private val item = Item("i", ContentType.VIDEO, "Clip", "https://example.org/i")

    private fun row(rating: ContentRating? = null) = HistoryEntry(EXT, "i", ContentType.VIDEO, "Clip", "https://example.org/i", lastWatchedAtMillis = 1, contentRating = rating)

    private suspend fun graph(other: Audience = Audience.ADULT, rating: ContentRating? = null): TestGraph = testGraph().also { l ->
        val manifest = Manifest(
            EXT,
            "Test",
            "1.0.0",
            "2.0.0",
            listOf("example.org"),
            setOf(Capability.FEED),
            audience = Audience.GENERAL,
            sources = listOf(SourceSpec("calm", "Calm"), SourceSpec("other", "Other", audience = other)),
        )
        l.db.extensions().insertRepos(listOf(Repo(REPO, "key")))
        l.db.extensions().upsertInstalled(InstalledExtension(EXT, REPO, manifest.name, manifest.version, lenientJson.encodeToString(manifest), "", "sig"))
        l.db.history().insertAll(listOf(row(rating)))
    }

    private suspend fun TestGraph.gate() = gatekeeper.contentGate().first()

    private suspend fun TestGraph.historyIds() = history.entries().first().map { it.itemId }

    private suspend fun TestGraph.sfw(style: SfwStyle) {
        prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        prefs.set(SfwStylePref, style)
        prefs.set(SfwModePref, true)
    }

    @Test fun anUnratedStoredRowIsHiddenWithTheLimitAtSuggestive() = runBlocking<Unit> {
        val l = graph()
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(emptyList(), l.historyIds())
        assertEquals(HiddenBy.AGE_LIMIT, l.gatekeeper.hiddenBy(StoredList.History).first())
        l.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        assertEquals(listOf("i"), l.historyIds())
    }

    @Test fun sfwModeHidesAnUnratedStoredRow() = runBlocking<Unit> {
        val l = graph()
        l.sfw(SfwStyle.HIDE)
        assertEquals(emptyList(), l.historyIds())
    }

    @Test fun sfwModeBlursAnUnratedStoredRow() = runBlocking<Unit> {
        val l = graph()
        l.sfw(SfwStyle.BLUR)
        assertEquals(ContentVisibility.BLUR, l.gate().visibility(row()))
    }

    @Test fun aStoredRowWithItsOwnRatingKeepsIt() = runBlocking<Unit> {
        val l = graph(rating = ContentRating.SAFE)
        l.sfw(SfwStyle.HIDE)
        assertEquals(listOf("i"), l.historyIds())
    }

    @Test fun aMixedSourceMakesAnUnratedStoredRowSuggestive() = runBlocking<Unit> {
        val l = graph(Audience.MIXED)
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(listOf("i"), l.historyIds())
        l.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        assertEquals(emptyList(), l.historyIds())
    }

    @Test fun whatIsListedOrPlayingGoesByItsNamedSource() = runBlocking<Unit> {
        val l = graph()
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        val gate = l.gate()
        assertEquals(ContentVisibility.SHOW, gate.visibility(item.toPlayItem(EXT, "calm")))
        assertEquals(ContentVisibility.HIDE, gate.visibility(item.toPlayItem(EXT, "other")))
        assertEquals(null, gate.emptiedBy(listOf(item.toPlayItem(EXT, "calm"))))
        assertEquals("$EXT#calm", SourcedItem(EXT, item, "calm").gateSource)
        assertEquals(EXT, SourcedItem(EXT, item).gateSource)
    }

    @Test fun anItemOfABuiltInSourceGoesByItsIdAndItsCreator() {
        assertEquals("@own", SourcedItem("@own", item, "-1").gateSource)
        assertEquals("@own", item.toPlayItem("@own", "-1").gateSource)
    }
}
