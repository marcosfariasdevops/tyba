package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_TEXT
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionIdFromSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hasUnsetServerSetting
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun catItem(id: String, type: ContentType = ContentType.VIDEO) = Item(id, type, id, "https://e/$id")
private fun catSec(id: String, type: ContentType? = null) = FeedSection(id, id, type)
private fun catSource(key: String, vararg types: ContentType) = BrowseSource(key, null, key, null, setOf(Capability.FEED), types = types.toSet())

private class CatalogFx(scope: TestScope) {
    val sectionErrors = mutableMapOf<String, String>()
    val sections = mutableMapOf<String, List<FeedSection>>()
    val pages = mutableMapOf<Triple<String, String, String?>, Page<Item>>()
    val loads = mutableListOf<Triple<String, String, String?>>()
    val distractions = MutableStateFlow(Distractions())
    val stored = MutableStateFlow<List<ShelfPin>?>(null)
    val order = MutableStateFlow<List<String>>(emptyList())
    var busy: Set<String> = emptySet()
    val labels = MutableStateFlow<List<ShelfLabel>>(emptyList())
    var labelSaves = 0

    /** Sources whose sections, or whose pages, never answer. */
    val silent = mutableSetOf<String>()
    val silentPages = mutableSetOf<String>()
    val sectionLoads = mutableListOf<String>()
    val titles = MutableSharedFlow<String>()
    val unconfigured = MutableStateFlow<Set<String>>(emptySet())
    val settingsChanged = MutableSharedFlow<String>()

    /** While set, every page load waits for it. */
    var gate: CompletableDeferred<Unit>? = null
    val catalog = BrowseCatalog(
        scope.backgroundScope,
        { k ->
            sectionLoads += k
            if (k in silent) awaitCancellation()
            sectionErrors[k]?.let { error(it) } ?: sections[k] ?: error("no sections for $k")
        },
        { k, s, c ->
            loads += Triple(k, s, c)
            // why: a failure retried at once would spin forever; past a few loads the fake stops answering so such a test ends and fails
            if (k in silentPages || loads.size > 30) awaitCancellation()
            gate?.await()
            pages[Triple(k, s, c)] ?: error("no page $k/$s")
        },
        distractions,
        sourceBusy = { it in busy },
        order = order,
        pins = stored,
        savePins = { stored.value = it },
        labels = labels,
        saveLabels = {
            labelSaves++
            labels.value = it
        },
        titlesChanged = titles,
        unconfiguredExtensions = unconfigured,
        settingsChanged = settingsChanged,
    )
    val state get() = catalog.state.value!!
    fun source(key: String) = state.sources.first { it.key == key }
}

class BrowseCatalogTest {
    @Test fun nothingUntilSourcesAreShown() = runTest {
        val f = CatalogFx(this)
        runCurrent()
        assertNull(f.catalog.state.value)
    }

    @Test fun typesComeFromDeclaredSectionsAndSources() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.MUSIC), catSec("s2"))
        f.sections["b"] = listOf(catSec("t"))
        f.pages[Triple("a", "s2", null)] = Page(listOf(catItem("1", ContentType.COMIC)))
        f.catalog.show(listOf(catSource("a", ContentType.MUSIC, ContentType.COMIC), catSource("b", ContentType.VIDEO)))
        runCurrent()
        assertEquals(listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.COMIC), f.state.types)
        assertEquals(setOf(ContentType.MUSIC, ContentType.COMIC), f.source("a").types)
        assertEquals(listOf(ContentType.MUSIC, ContentType.COMIC), f.source("a").sections!!.map { it.type })
        assertEquals(ContentType.VIDEO, f.source("b").sections!!.single().type)
        assertEquals(listOf(Triple<String, String, String?>("a", "s2", null)), f.loads)
    }

    /** #1769: a Telegram channel that the person says holds something else. */
    @Test fun aSourceWhoseTypesChangeIsAskedAgain() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("new"), catSec("clips", ContentType.VIDEO))
        f.sections["b"] = listOf(catSec("b", ContentType.VIDEO))
        f.pages[Triple("a", "new", null)] = Page(listOf(catItem("1")))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        val shelf = f.catalog.shelf(ShelfPin("a", "new"))
        runCurrent()
        assertEquals(listOf("1"), shelf.value.items.map { it.item.id })
        f.sections["a"] = listOf(catSec("new"))
        f.pages[Triple("a", "new", null)] = Page(listOf(catItem("2", ContentType.COMIC)))
        // why: taken out and chosen again is the same change
        f.catalog.show(listOf(catSource("b")))
        f.catalog.show(listOf(catSource("a", ContentType.COMIC), catSource("b")))
        runCurrent()
        assertEquals(listOf("a", "b", "a"), f.sectionLoads)
        assertEquals(listOf("new" to ContentType.COMIC), f.source("a").sections!!.map { it.id to it.type })
        assertEquals(listOf("2"), shelf.value.items.map { it.item.id })
        f.catalog.show(listOf(catSource("a", ContentType.COMIC), catSource("b")))
        runCurrent()
        assertEquals(3, f.sectionLoads.size)
    }

    @Test fun anOpenFeedStartsOverWhenTheTypesChange() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s"))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1")), "p2")
        f.pages[Triple("a", "s", "p2")] = Page(listOf(catItem("2")), "p3")
        f.pages[Triple("a", "s", "p3")] = Page(listOf(catItem("3")))
        f.catalog.show(listOf(catSource("a", ContentType.VIDEO)))
        val feed = f.catalog.section("a", "s")
        runCurrent()
        feed.loadMore()
        runCurrent()
        assertEquals(listOf("1", "2"), feed.state.value.items.map { it.item.id })
        val gate = CompletableDeferred<Unit>()
        f.gate = gate
        feed.loadMore()
        runCurrent()
        f.gate = null
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("comic", ContentType.COMIC)))
        f.catalog.show(listOf(catSource("a", ContentType.COMIC)))
        runCurrent()
        assertEquals(listOf("comic"), feed.state.value.items.map { it.item.id })
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("comic"), feed.state.value.items.map { it.item.id }, "a page asked for before is no page of it")
        assertFalse(feed.state.value.loading)
    }

    @Test fun whatWasAskedBeforeTheTypesChangedIsNoAnswer() = runTest {
        val f = CatalogFx(this)
        val gate = CompletableDeferred<Unit>()
        f.gate = gate
        f.sections["a"] = listOf(catSec("s"))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("old")))
        f.catalog.show(listOf(catSource("a")))
        val shelf = f.catalog.shelf(ShelfPin("a", "s"))
        runCurrent()
        f.gate = null
        f.catalog.show(listOf(catSource("a", ContentType.COMIC)))
        runCurrent()
        assertEquals(listOf("old"), shelf.value.items.map { it.item.id })
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("late")))
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("old"), shelf.value.items.map { it.item.id })
        assertEquals(2, f.loads.size)
    }

    @Test fun anUndeclaredSectionIsTypedByItsFirstPageAndTheShelfReusesIt() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s"))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1", ContentType.PODCAST), catItem("2", ContentType.PODCAST), catItem("3")))
        f.catalog.show(listOf(catSource("a")))
        runCurrent()
        assertEquals(listOf(ContentType.PODCAST), f.state.types)
        assertEquals(setOf(ContentType.PODCAST), f.source("a").types)
        val shelf = f.catalog.shelf(ShelfPin("a", "s"))
        runCurrent()
        assertEquals(listOf("1", "2", "3"), shelf.value.items.map { it.item.id })
        assertFalse(shelf.value.loading)
        assertEquals(1, f.loads.size)
    }

    @Test fun defaultPinsAreEachSourcesFirstSection() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.VIDEO), catSec("s2", ContentType.VIDEO))
        f.sections["b"] = listOf(catSec("t", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s1"), ShelfPin("b", "t")), f.state.pins)
        assertNull(f.stored.value)
    }

    @Test fun theFirstPinEditStoresTheDefaultsPlusTheChange() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.VIDEO), catSec("s2", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a")))
        runCurrent()
        f.catalog.togglePin(ShelfPin("a", "s2"))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s1"), ShelfPin("a", "s2")), f.stored.value)
        assertEquals(f.stored.value, f.state.pins)
        f.catalog.movePin(ShelfPin("a", "s2"), -1)
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s2"), ShelfPin("a", "s1")), f.state.pins)
        f.catalog.togglePin(ShelfPin("a", "s1"))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s2")), f.state.pins)
    }

    @Test fun stalePinsLeaveTheViewButNotStorage() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.VIDEO))
        val stale = listOf(ShelfPin("a", "gone"), ShelfPin("x", "s"), ShelfPin("a", "s1"))
        f.stored.value = stale
        f.catalog.show(listOf(catSource("a")))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s1")), f.state.pins)
        assertEquals(stale, f.stored.value)
    }

    @Test fun hiddenLoadsNothingAndStillListsTheSources() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1")))
        f.distractions.value = Distractions(hideExploreFeeds = true)
        f.catalog.show(listOf(catSource("a", ContentType.VIDEO)))
        val shelf = f.catalog.shelf(ShelfPin("a", "s"))
        runCurrent()
        assertTrue(f.state.hidden)
        assertEquals(listOf("a"), f.state.sources.map { it.key })
        assertEquals(setOf(ContentType.VIDEO), f.source("a").types)
        assertEquals(listOf(ContentType.VIDEO), f.state.types)
        assertNull(f.source("a").sections)
        assertEquals(emptyList(), f.loads)
        assertFalse(shelf.value.loading)
        f.distractions.value = Distractions()
        runCurrent()
        assertFalse(f.state.hidden)
        assertEquals(listOf("1"), shelf.value.items.map { it.item.id })
    }

    @Test fun shelvesHideShortsAndLivesButCountThem() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("v"), Item("sh", ContentType.VIDEO, "sh", "u", short = true), catItem("l", ContentType.LIVE)), "p2")
        f.distractions.value = Distractions(hideShorts = true, hideLives = true)
        f.catalog.show(listOf(catSource("a")))
        val shelf = f.catalog.shelf(ShelfPin("a", "s"))
        runCurrent()
        assertEquals(listOf("v"), shelf.value.items.map { it.item.id })
        assertEquals(3, shelf.value.loaded)
        f.distractions.value = Distractions()
        runCurrent()
        assertEquals(3, shelf.value.items.size)
    }

    @Test fun aSectionFeedPagesIn() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1"), catItem("2")), "p2")
        f.pages[Triple("a", "s", "p2")] = Page(listOf(catItem("3")), "p3")
        f.pages[Triple("a", "s", "p3")] = Page(emptyList(), "p4")
        f.catalog.show(listOf(catSource("a")))
        val feed = f.catalog.section("a", "s")
        runCurrent()
        assertEquals(listOf("1", "2"), feed.state.value.items.map { it.item.id })
        assertEquals("p2", feed.state.value.cursor)
        assertEquals(2, feed.loaded.value)
        feed.loadMore()
        runCurrent()
        assertEquals(listOf("1", "2", "3"), feed.state.value.items.map { it.item.id })
        feed.loadMore()
        runCurrent()
        assertNull(feed.state.value.cursor)
        assertEquals(ListEnd.NONE, feed.end.value)
        assertEquals(listOf(null, "p2", "p3"), f.loads.map { it.third })
    }

    @Test fun aFirstPageWithARepeatedIdPublishesItOnce() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1"), catItem("1"), catItem("2")), null)
        f.catalog.show(listOf(catSource("a")))
        val feed = f.catalog.section("a", "s")
        runCurrent()
        assertEquals(listOf("1", "2"), feed.state.value.items.map { it.item.id })
    }

    @Test fun aBusySourcePausesNearEnd() = runTest {
        val f = CatalogFx(this)
        f.busy = setOf("a")
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.pages[Triple("a", "s", null)] = Page(listOf(catItem("1")), "p2")
        f.pages[Triple("a", "s", "p2")] = Page(listOf(catItem("2")))
        f.catalog.show(listOf(catSource("a")))
        val feed = f.catalog.section("a", "s")
        runCurrent()
        assertEquals(ListEnd.AUTO, feed.end.value)
        feed.nearEnd()
        assertEquals(ListEnd.BUSY, feed.end.value)
        assertEquals(1, f.loads.size)
    }

    @Test fun aSourceWhoseSectionsFailKeepsItsErrorAndTheOthersWork() = runTest {
        val f = CatalogFx(this)
        f.sections["b"] = listOf(catSec("t", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertEquals("no sections for a", f.source("a").error)
        assertNull(f.source("a").sections)
        assertNull(f.source("b").error)
        assertEquals(listOf(ShelfPin("b", "t")), f.state.pins)
    }

    @Test fun aFailedFirstPageIsAskedAgainOnlyWhenTheUserAsks() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("bad"), catSec("ok"))
        f.pages[Triple("a", "ok", null)] = Page(listOf(catItem("1")))
        f.catalog.show(listOf(catSource("a")))
        val shelf = f.catalog.shelf(ShelfPin("a", "bad"))
        runCurrent()
        assertEquals(1, f.loads.count { it.second == "bad" })
        assertEquals("no page a/bad", shelf.value.error)
        assertFalse(f.state.loading)
        assertEquals(listOf(ContentType.VIDEO), f.state.types)
        f.catalog.section("a", "bad").loadMore()
        runCurrent()
        assertEquals(2, f.loads.count { it.second == "bad" })
    }

    @Test fun aSourceThatNeverAnswersDoesNotHoldBackTheOthers() = runTest {
        val f = CatalogFx(this)
        f.silent += "slow"
        f.sections["b"] = listOf(catSec("t"))
        f.pages[Triple("b", "t", null)] = Page(listOf(catItem("1")))
        f.catalog.show(listOf(catSource("slow"), catSource("b")))
        runCurrent()
        assertTrue(f.state.loading)
        assertNull(f.source("slow").sections)
        assertEquals(listOf(ContentType.VIDEO), f.state.types)
        assertEquals(listOf(ShelfPin("b", "t")), f.state.pins)
        assertEquals(listOf("1"), f.catalog.shelf(ShelfPin("b", "t")).value.items.map { it.item.id })
    }

    @Test fun firstPagesLoadAFewAtATimeAndNoSourceTakesEverySlot() = runTest {
        val f = CatalogFx(this)
        for (s in listOf("a", "b", "c")) f.sections[s] = (1..5).map { catSec("$s$it") }
        f.silentPages += listOf("a", "b", "c")
        f.catalog.show(listOf(catSource("a"), catSource("b"), catSource("c")))
        runCurrent()
        assertEquals(CATALOG_LOADS, f.loads.size)
        assertTrue(f.loads.groupingBy { it.first }.eachCount().values.all { it <= CATALOG_LOADS_PER_SOURCE })
        assertTrue(f.state.loading)
    }

    @Test fun pinnedPagesGoBeforeThePagesThatOnlyTellATypeAndInSourceOrder() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = (1..6).map { catSec("a$it") }
        f.sections["b"] = listOf(catSec("b1"), catSec("b2"))
        f.stored.value = listOf(ShelfPin("a", "a5"), ShelfPin("b", "b2"))
        f.silentPages += listOf("a", "b")
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertEquals(listOf("a", "b"), f.sectionLoads)
        assertEquals(listOf("a5", "a1", "b2", "b1"), f.loads.map { it.second })
    }

    @Test fun sourcesListAndLoadInTheUsersSourceOrder() = runTest {
        val f = CatalogFx(this)
        f.order.value = listOf("c", "a")
        for (s in listOf("a", "b", "c")) f.sections[s] = (1..3).map { catSec("$s$it") }
        f.silentPages += listOf("a", "b", "c")
        f.catalog.show(listOf(catSource("a"), catSource("b"), catSource("c")))
        runCurrent()
        assertEquals(listOf("c", "a", "b"), f.sectionLoads)
        assertEquals(listOf("c", "a", "b"), f.state.sources.map { it.key })
        assertEquals(listOf("c1", "c2", "a1", "b1"), f.loads.map { it.second })
    }

    @Test fun theFirstSourceShowsWhatItHasWhileALaterOneNeverAnswers() = runTest {
        val f = CatalogFx(this)
        f.silentPages += "b"
        f.sections["a"] = listOf(catSec("a1"))
        f.sections["b"] = listOf(catSec("b1"))
        f.pages[Triple("a", "a1", null)] = Page(listOf(catItem("1")))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertTrue(f.state.loading)
        assertEquals(listOf(ContentType.VIDEO), f.state.types)
        assertEquals(listOf("1"), f.catalog.shelf(ShelfPin("a", "a1")).value.items.map { it.item.id })
    }

    @Test fun loadingEndsOnceEverySourceAndFirstPageHasAnswered() = runTest {
        val f = CatalogFx(this)
        f.silent += "slow"
        for (k in listOf("a", "b")) {
            f.sections[k] = listOf(catSec("s"))
            f.pages[Triple(k, "s", null)] = Page(listOf(catItem("1")))
        }
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertFalse(f.state.loading)
        f.catalog.show(listOf(catSource("a"), catSource("b"), catSource("slow")))
        runCurrent()
        assertTrue(f.state.loading)
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertFalse(f.state.loading)
    }

    @Test fun aRetriedPageGoesAfterThePagesAlreadyQueuedOfItsSource() = runTest {
        val asked = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        var failedOnce = false
        val catalog = BrowseCatalog(
            backgroundScope,
            { (1..5).map { catSec(('a' + it - 1).toString()) } },
            { _, sec, _ ->
                asked += sec
                when {
                    sec == "a" && !failedOnce -> {
                        failedOnce = true
                        error("boom")
                    }

                    sec == "a" -> Page(listOf(catItem("1")))

                    else -> {
                        gate.await()
                        Page(listOf(catItem(sec)))
                    }
                }
            },
        )
        catalog.show(listOf(catSource("x")))
        runCurrent()
        assertEquals(listOf("a", "b", "c"), asked)
        catalog.section("x", "a").loadMore()
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("a", "b", "c", "a", "d", "e"), asked)
    }

    @Test fun shownShelvesAreSavedInOrderWithTitlesAndTypes() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(FeedSection("s1", "Hot", ContentType.MUSIC))
        f.sections["b"] = listOf(FeedSection("t", "New", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertEquals(
            listOf(ShelfLabel(ShelfPin("a", "s1"), "Hot", ContentType.MUSIC), ShelfLabel(ShelfPin("b", "t"), "New", ContentType.VIDEO)),
            f.labels.value,
        )
    }

    @Test fun aTypeToldByTheFirstPageIsSavedWhenItLands() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s2"))
        f.pages[Triple("a", "s2", null)] = Page(listOf(catItem("1", ContentType.COMIC)))
        f.catalog.show(listOf(catSource("a", ContentType.COMIC, ContentType.MUSIC)))
        runCurrent()
        assertEquals(listOf(ShelfLabel(ShelfPin("a", "s2"), "s2", ContentType.COMIC)), f.labels.value)
    }

    @Test fun nothingIsSavedWhileASourceStillLoads() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.sections["slow"] = listOf(catSec("t", ContentType.VIDEO))
        f.silent += "slow"
        f.catalog.show(listOf(catSource("a"), catSource("slow")))
        runCurrent()
        assertEquals(0, f.labelSaves)
    }

    @Test fun unpinningDropsTheShelfAndUnchangedAnswersAreNotSavedAgain() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.VIDEO), catSec("s2", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a")))
        runCurrent()
        f.catalog.togglePin(ShelfPin("a", "s2"))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s1"), ShelfPin("a", "s2")), f.labels.value.map { it.pin })
        val saves = f.labelSaves
        f.catalog.movePin(ShelfPin("a", "s2"), 0)
        runCurrent()
        assertEquals(saves, f.labelSaves)
        f.catalog.togglePin(ShelfPin("a", "s1"))
        runCurrent()
        assertEquals(listOf(ShelfPin("a", "s2")), f.labels.value.map { it.pin })
    }

    @Test fun aTitlesLanguageChangeReloadsTheShownPagesOfThatSourceKeepingTheOldItemsMeanwhile() = runTest {
        val f = CatalogFx(this)
        f.sections["a#1"] = listOf(catSec("s", ContentType.VIDEO), catSec("t"))
        f.sections["b"] = listOf(catSec("u", ContentType.VIDEO))
        f.pages[Triple("a#1", "s", null)] = Page(listOf(catItem("old")))
        f.pages[Triple("a#1", "t", null)] = Page(listOf(catItem("typed")))
        f.pages[Triple("b", "u", null)] = Page(listOf(catItem("b1")))
        f.catalog.show(listOf(catSource("a#1"), catSource("b")))
        val shelf = f.catalog.shelf(ShelfPin("a#1", "s"))
        val other = f.catalog.shelf(ShelfPin("b", "u"))
        runCurrent()
        assertEquals(listOf("old"), shelf.value.items.map { it.item.id })
        f.loads.clear()
        f.pages[Triple("a#1", "s", null)] = Page(listOf(catItem("new")))
        val gate = CompletableDeferred<Unit>().also { f.gate = it }
        f.titles.emit("a")
        runCurrent()
        assertEquals(listOf("old"), shelf.value.items.map { it.item.id })
        assertFalse(shelf.value.loading)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("new"), shelf.value.items.map { it.item.id })
        assertEquals(listOf("b1"), other.value.items.map { it.item.id })
        assertEquals(listOf(Triple<String, String, String?>("a#1", "s", null)), f.loads)
    }

    @Test fun needsSetupMarksSetupErrorsAndUnconfiguredExtensions() = runTest {
        val f = CatalogFx(this)
        f.sectionErrors["a"] = "Error: Jellyfin: set the server address, user name and password in this extension's settings"
        f.sectionErrors["b"] = "HTTP 400"
        f.sectionErrors["c#1"] = "Missing config"
        f.unconfigured.value = setOf("c")
        f.catalog.show(listOf(catSource("a"), catSource("b"), catSource("c#1")))
        runCurrent()
        assertTrue(f.source("a").needsSetup)
        assertFalse(f.source("b").needsSetup)
        assertTrue(f.source("c#1").needsSetup)
        assertTrue(looksLikeSetupError("Error: plex: set your Plex token in the extension settings"))
        assertFalse(looksLikeSetupError("HTTP 503"))
    }

    @Test fun retrySourceRefetchesFailedSourceAndIgnoresSucceededOnes() = runTest {
        val f = CatalogFx(this)
        f.sectionErrors["a"] = "HTTP 500"
        f.sections["b"] = listOf(catSec("t", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a"), catSource("b")))
        runCurrent()
        assertEquals("HTTP 500", f.source("a").error)
        val loadsBefore = f.sectionLoads.size
        f.catalog.retrySource("b")
        runCurrent()
        assertEquals(loadsBefore, f.sectionLoads.size)
        f.sectionErrors.remove("a")
        f.sections["a"] = listOf(catSec("s", ContentType.VIDEO))
        f.catalog.retrySource("a")
        runCurrent()
        assertNull(f.source("a").error)
        assertFalse(f.source("a").needsSetup)
        assertEquals(listOf("s"), f.source("a").sections?.map { it.id })
    }

    @Test fun retryShelfRefetchesAFailedShelf() = runTest {
        val f = CatalogFx(this)
        f.sections["a"] = listOf(catSec("s1", ContentType.VIDEO))
        f.catalog.show(listOf(catSource("a")))
        val pin = ShelfPin("a", "s1")
        val shelf = f.catalog.shelf(pin)
        runCurrent()
        assertEquals("no page a/s1", shelf.value.error)
        f.pages[Triple("a", "s1", null)] = Page(listOf(catItem("1")))
        f.catalog.retryShelf(pin)
        runCurrent()
        assertNull(shelf.value.error)
        assertEquals(listOf("1"), shelf.value.items.map { it.item.id })
    }

    @Test fun settingsChangedReloadsFailedSourcesAndShelvesForThatExtension() = runTest {
        val f = CatalogFx(this)
        f.sectionErrors["a#1"] = "Error: set address in this extension's settings"
        f.sections["a#2"] = listOf(catSec("s", ContentType.VIDEO))
        f.sectionErrors["b"] = "HTTP 500"
        f.catalog.show(listOf(catSource("a#1"), catSource("a#2"), catSource("b")))
        val shelf = f.catalog.shelf(ShelfPin("a#2", "s"))
        runCurrent()
        assertEquals("no page a#2/s", shelf.value.error)
        f.sectionLoads.clear()
        f.sectionErrors.remove("a#1")
        f.sections["a#1"] = listOf(catSec("s1", ContentType.VIDEO))
        f.pages[Triple("a#2", "s", null)] = Page(listOf(catItem("ok")))
        f.settingsChanged.emit("a")
        runCurrent()
        assertNull(f.source("a#1").error)
        assertEquals(listOf("ok"), shelf.value.items.map { it.item.id })
        assertEquals("HTTP 500", f.source("b").error)
        assertEquals(listOf("a#1"), f.sectionLoads)
    }

    @Test fun serverSettingHelpersAndExtensionSettingsChangedFlow() = runBlocking<Unit> {
        val manifest = Manifest(
            id = "a",
            name = "A",
            version = "1.0.0",
            minApi = "2.0.0",
            audience = Audience.GENERAL,
            domains = emptyList(),
            capabilities = setOf(Capability.FEED),
            userDomains = true,
            settings = listOf(SettingSpec("server", SETTING_SERVER, "Server"), SettingSpec("user", SETTING_TEXT, "User")),
        )
        assertTrue(hasUnsetServerSetting(manifest, emptyMap()))
        assertTrue(hasUnsetServerSetting(manifest, mapOf(extensionSettingKey("a", "server") to "   ")))
        assertFalse(hasUnsetServerSetting(manifest, mapOf(extensionSettingKey("a", "server") to "https://nas.local")))
        assertEquals("foo.ext", extensionIdFromSettingKey("ext.foo.ext.setting.server"))
        assertEquals("foo.ext", extensionIdFromSettingKey("device.ext.foo.ext.secret.token"))
        assertNull(extensionIdFromSettingKey("browse.shelves"))

        val lib = testGraph()
        (lib.browse as RoomBrowseRepository).extensionSettingsChanged().test {
            expectNoEvents()
            lib.prefs.set(extensionSettingPref("a", "server"), "https://nas.local")
            assertEquals("a", awaitItem())
            lib.db.extensions().addGrants(listOf(Grant("a", "nas.local")))
            assertEquals("a", awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
