package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 10_000L

/** docs/library.md, "Same work?": saving or following a series, or adding it to a list, that looks like a saved work asks whether they are one, and joins nothing by itself (ADR 0030). */
@OptIn(ExperimentalTestApi::class)
class SameWorkTest : UiTest() {
    private val db = testDatabase()
    private val saved = WorkKey("my.server", "a")
    private val page = WorkKey("harbor.shows", "h")

    /** The page's source with its one series, over a library that holds [title] from another source. */
    private fun library(title: String = "The Tidewatch Tapes", type: ContentType = ContentType.VIDEO): TestGraph = testGraph(db).also { graph ->
        val code = """
const series = { id: "h", title: "The Tidewatch Tapes", url: "https://harbor.test/h", type: "${type.name.lowercase()}", sections: [{ id: "s1", title: "", number: 1 }] };
globalThis.extension = { async series() { return series; }, async section() { return { items: [{ id: "h-1", type: series.type, title: "Reel 1", url: "https://harbor.test/1", entry: { seriesId: "h", seriesTitle: series.title, sectionId: "s1", section: 1, number: 1 } }] }; } };"""
        val manifest = """{"id":"harbor.shows","name":"Harbor Shows","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["harbor.test"],"capabilities":["detail"]}"""
        runBlocking {
            graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("harbor.test"))
            db.tracked().upsert(TrackedWork(saved.source, saved.seriesId, type, title, "https://server.test/a", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        }
    }

    private fun TestGraph.sources() = runBlocking { get<WorkSourceRepository>().sources(saved).first().map { it.source } }

    private fun ComposeUiTest.show(graph: TestGraph, gate: ContentGate = ContentGate()) = setContent {
        val route = SeriesRoute(page.source, page.seriesId)
        TestHost(graph, shell = testShell()) { CompositionLocalProvider(LocalContentGate provides gate) { SeriesScreen(route, {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, route) }) } }
    }

    private fun ComposeUiTest.await(matcher: SemanticsMatcher) = waitUntilAtLeastOneExists(matcher, WAIT)

    private fun ComposeUiTest.save() {
        await(hasTestTag("detail-save") and isEnabled())
        onNodeWithTag("detail-save").performClick()
        await(hasText("Save") and hasClickAction() and !hasTestTag("detail-save"))
        onNode(hasText("Save") and hasClickAction() and !hasTestTag("detail-save")).performClick()
        await(hasTestTag("detail-save") and !hasText("Save"))
    }

    @Test fun savingWhatLooksLikeASavedWorkAsksAndJoinsThem() = runComposeUiTest(420, 2000) {
        val graph = library()
        show(graph)
        save()
        await(hasTestTag("same-work"))
        await(hasContentDescription("In your library, The Tidewatch Tapes, my.server"))
        await(hasContentDescription("Adding now, The Tidewatch Tapes, Harbor Shows"))
        assertEquals(emptyList(), graph.sources())
        onNodeWithTag("same-work-join").performClick()
        waitUntilDoesNotExist(hasTestTag("same-work"), WAIT)
        waitUntil(timeoutMillis = WAIT) { graph.sources() == listOf("my.server", "harbor.shows") }
        assertEquals(listOf(saved.seriesId), runBlocking { graph.tracking.works().first() }.map { it.seriesId })
    }

    @Test fun keptSeparateTheyAreTwoWorksAndNeverSuggestedAgain() = runComposeUiTest(420, 2000) {
        val graph = library()
        show(graph)
        save()
        await(hasTestTag("same-work"))
        onNodeWithTag("same-work-keep").performClick()
        waitUntilDoesNotExist(hasTestTag("same-work"), WAIT)
        waitUntil(timeoutMillis = WAIT) { runBlocking { graph.get<WorkRepository>().suggestions().first() }.isEmpty() }
        assertEquals(emptyList(), graph.sources())
        assertEquals(2, runBlocking { graph.tracking.works().first() }.size)
    }

    @Test fun followingWhatLooksLikeASavedWorkAsksToo() = runComposeUiTest(420, 2000) {
        show(library())
        await(hasTestTag("detail-follow") and isEnabled())
        onNodeWithTag("detail-follow").performClick()
        val confirm = hasText("Follow") and hasClickAction() and hasAnyAncestor(hasTestTag("subscribe-dialog"))
        await(confirm)
        onNode(confirm).performClick()
        await(hasTestTag("same-work"))
    }

    private fun ComposeUiTest.addToNewList() {
        // why: the page is laid out again once the series arrives, which would close a menu opened before it
        await(hasTestTag("detail-save") and isEnabled())
        val more = hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))
        await(more)
        onNode(more).performClick()
        await(hasText("Add to list") and hasClickAction())
        onNode(hasText("Add to list") and hasClickAction()).performClick()
        await(hasTestTag("add-to-list-name"))
        onNodeWithTag("add-to-list-name").performTextInput("Cozy")
        onNode(hasContentDescription("Create")).performClick()
        await(isToggleable() and hasText("Cozy") and isOn())
    }

    private fun ComposeUiTest.closeLists() {
        onNode(hasText("Done") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("add-to-list"), WAIT)
    }

    @Test fun addingWhatLooksLikeASavedWorkToAListAsksOnceTheListsDialogCloses() = runComposeUiTest(textDialogWidth, 2000) {
        val graph = library()
        show(graph)
        addToNewList()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
        closeLists()
        await(hasTestTag("same-work"))
        // why: it is saved and listed before the answer, and the two are apart until there is one
        assertEquals(listOf("Cozy"), runBlocking { db.tracked().get(page.source, page.seriesId) }?.tagList)
        assertEquals(emptyList(), graph.sources())
        assertEquals(1, runBlocking { graph.get<WorkRepository>().suggestions().first() }.size)
        onNodeWithTag("same-work-join").performClick()
        waitUntilDoesNotExist(hasTestTag("same-work"), WAIT)
        waitUntil(timeoutMillis = WAIT) { graph.sources() == listOf("my.server", "harbor.shows") }
    }

    @Test fun anotherWorkIsAddedToAListWithoutAQuestion() = runComposeUiTest(textDialogWidth, 2000) {
        show(library(title = "Harbor Lights"))
        addToNewList()
        closeLists()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
    }

    @Test fun aSavedFilmIsNeverAskedAbout() = runComposeUiTest(textDialogWidth, 2000) {
        val graph = library(title = "Harbor Lights")
        runBlocking { db.tracked().upsert(TrackedWork(saved.source, filmId("reel"), ContentType.VIDEO, "The Tidewatch Tapes", "https://server.test/reel", status = TrackStatus.CURRENT, addedAtMillis = 2, updatedAtMillis = 2)) }
        show(graph)
        addToNewList()
        closeLists()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
    }

    @Test fun anotherWorkIsSavedWithoutAQuestion() = runComposeUiTest(420, 2000) {
        show(library(title = "Harbor Lights"))
        save()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
    }

    @Test fun aWorkWhoseEntriesDoNotMergeIsSavedWithoutAQuestion() = runComposeUiTest(420, 2000) {
        show(library(type = ContentType.PODCAST))
        save()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
    }

    @Test fun aWorkOverTheAgeLimitIsNotNamed() = runComposeUiTest(420, 2000) {
        val graph = library()
        val entry = EntryRef(saved.seriesId, "The Tidewatch Tapes", null, null, 1.0)
        runBlocking { db.history().upsert(HistoryEntry(saved.source, "a-1", ContentType.VIDEO, "Reel 1", "https://server.test/1", lastWatchedAtMillis = 1, finished = true, contentRating = ContentRating.EROTICA, entry = entry)) }
        show(graph, ContentGate(max = ContentRating.SUGGESTIVE))
        save()
        waitForIdle()
        onNodeWithTag("same-work").assertDoesNotExist()
    }
}
