package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md: a new list by rules that the user describes in a sentence, which the provider of AI translation turns into the rules of the dialog. */
@OptIn(ExperimentalTestApi::class)
class DescribeListTest : UiTest() {
    private val sent = mutableListOf<String>()

    /** What the model answers; null for an error of the provider. */
    private var reply: String? = null

    private val http = HttpClient(MockEngine) {
        followRedirects = false
        engine {
            addHandler { request ->
                sent += request.body.toByteArray().decodeToString()
                reply?.let { respond("""{"choices":[{"message":{"content":${JsonPrimitive(it)}}}]}""") } ?: respond("", HttpStatusCode.InternalServerError)
            }
        }
    }

    private fun library(ai: Boolean = true, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TestGraph = testFixture(newGraph = { db, clock -> coreTestGraph(http, db = db, clock = clock, defaultDispatcher = dispatcher) }).graph.also { graph ->
        runBlocking {
            graph.tracking.save(TrackedWork("x", "a", ContentType.VIDEO, "Alpha", addedAtMillis = 1, updatedAtMillis = 1).withTags(listOf("Cozy", "Night")))
            graph.tracking.save(TrackedWork("x", "b", ContentType.COMIC, "Beta", addedAtMillis = 1, updatedAtMillis = 1).withTags(listOf("Cozy")))
            graph.prefs.set(AiEnabledPref, ai)
            graph.get<TranslationProviders>().save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        }
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)

    private fun ComposeUiTest.openRules(graph: TestGraph) {
        setContent { TestHost(graph, shell = testShell()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        val entry = hasText("My lists") and hasAnyAncestor(hasTestTag("library-list-pane"))
        waitFor(entry and hasText("2"))
        onNode(entry).performClick()
        waitFor(hasTestTag("list-card"))
        onNodeWithTag("create-fab").performClick()
        onNode(hasSetTextAction()).performTextInput("Calm nights")
        onNodeWithTag("new-list-rules").performClick()
        waitFor(hasTestTag("rule-WORK_TAG"))
    }

    private fun ComposeUiTest.describe(sentence: String) {
        waitFor(hasTestTag("list-describe"))
        onNodeWithTag("list-describe").performClick()
        onNodeWithTag("list-ask").assertIsNotEnabled()
        onNodeWithTag("list-sentence").performTextInput(sentence)
        onNodeWithTag("list-ask").performClick()
    }

    @Test fun aSentenceFillsTheRulesWhichAreCreatedOnlyWhenTheUserSaysSo() = runComposeUiTest(textDialogWidth, 2000) {
        reply = """{"media":["SERIES","COMICS"],"tags":["cozy"],"other":["by Ana"]}"""
        val graph = library()
        openRules(graph)
        describe("cozy shows and comics by Ana")
        waitFor(hasText("Matches 2 works"))
        onNode(hasTestTag("rule-MEDIA") and hasText("Series, Comics")).assertExists()
        onNode(hasTestTag("rule-WORK_TAG") and hasText("Cozy")).assertExists()
        onNode(hasText("Left out, as no rule or value here fits: by Ana")).assertExists()
        onNode(hasText("A field with several values takes the works that have any of them.")).assertExists()
        val views = graph.get<SavedViewRepository>().views(ViewSurface.COLLECTION)
        assertEquals(emptyList(), runBlocking { views.first() })
        onNode(hasText("Create")).assertIsEnabled().performClick()
        waitFor(hasText("By rules:", substring = true))
        val facets = runBlocking { views.first { it.isNotEmpty() } }.single().query.facets
        assertEquals(setOf(ViewFacet(FacetKind.MEDIA.name, "SERIES"), ViewFacet(FacetKind.MEDIA.name, "COMICS"), ViewFacet(FacetKind.WORK_TAG.name, "Cozy")), facets.toSet())
        val request = sent.single()
        assertTrue("cozy shows and comics by Ana" in request)
        for (own in listOf("Alpha", "Beta", "Cozy", "Night", "Calm nights")) assertFalse(own in request, own)
    }

    @Test fun aSentenceThatFailsStaysToBeChangedAndTheRulesAreAsTheyWere() = runComposeUiTest(textDialogWidth, 2000) {
        openRules(library())
        onNodeWithTag("rule-WORK_TAG").performClick()
        waitFor(hasTestTag("rule-tag-Night"))
        onNodeWithTag("rule-tag-Night").performClick()
        describe("something calm")
        waitFor(hasText("Home server does not answer"))
        onNode(hasText("Create")).assertIsNotEnabled()
        reply = """{"other":["something calm"]}"""
        onNodeWithTag("list-ask").performClick()
        waitFor(hasText("No rule fits this sentence. Try other words."))
        onNode(hasTestTag("list-sentence") and hasText("something calm")).assertExists()
        onNodeWithTag("list-by-hand").performClick()
        waitFor(hasTestTag("rule-WORK_TAG") and hasText("Night"))
        onNode(hasText("Create")).assertIsEnabled()
    }

    @Test fun withoutAiTheDialogDoesNotOfferIt() = runComposeUiTest(textDialogWidth, 2000) {
        openRules(library(ai = false))
        onNodeWithTag("list-describe").assertDoesNotExist()
    }
}
