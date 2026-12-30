package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md, text translated on this device: what the page of a work asks before it, about the language and about the download. */
@OptIn(ExperimentalTestApi::class)
class DeviceTranslationQuestionTest : UiTest() {
    private val models = FakeDeviceModels()
    private val translator = FakeDeviceTranslator(reply = { text, _ -> "$text PT" })
    private val english = ModelPair("en", "pt")
    private val japanese = ModelPair("ja", "pt")

    /** A source that says its texts are in [language], or does not say. */
    private fun code(language: String?): String {
        val stated = language?.let { """, textLanguage: "$it"""" }.orEmpty()
        return """
globalThis.extension = {
  async series(id) { return { id, title: "Lighthouse", url: "https://c.test/m", type: "comic", sectionLabel: "volume", description: "Two keepers"$stated,
    sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: [ { id: "c1", type: "comic", title: "First night", url: "https://c.test/1"$stated,
    entry: { seriesId: "m", seriesTitle: "Lighthouse", sectionId: "v1", section: 1, number: 1 } } ] }; } };"""
    }

    private suspend fun graph(language: String?, vararg here: ModelPair): TestGraph = testFixture(newGraph = { db, clock -> coreTestGraph(db = db, clock = clock) }).graph.also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { translator }
                },
            ),
        )
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
        here.forEach(models::arrive)
        it.get<TranslationProviders>().choose("device")
        val manifest = """{"id":"c.ext","name":"Harbor","version":"1.0.0","minApi":"2.2.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        it.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code(language).encodeToByteArray()), approved = setOf("c.test"))
    }

    private fun ComposeUiTest.showSeries(graph: TestGraph) {
        setContent { TestHost(graph, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasTestTag("translate-action"), 10_000)
    }

    private fun ComposeUiTest.pick(line: String) {
        onNodeWithTag("translate-action").performClick()
        onNode(hasText(line) and hasAnyAncestor(hasTestTag("translate-menu"))).performClick()
    }

    private fun ComposeUiTest.waitForTitle(text: String) = waitUntilAtLeastOneExists(hasTestTag("detail-title") and hasText(text), 10_000)

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), 5_000)

    @Test fun aSourceThatNamesNoLanguageHasThePersonNameIt() = runComposeUiTest(420, 2000) {
        val graph = graph(language = null, english, japanese)
        showSeries(graph)
        pick("Translate with AI")
        waitFor("What language is this?")
        waitFor("Your source did not say, and this device can't tell by itself.")
        onNodeWithTag("device-language-en").assertIsSelected()
        onNode(hasTestTag("device-language-other") and hasText("Another language") and hasText("10 MB to download")).assertExists()
        assertEquals(emptyList(), translator.texts)
        onNodeWithTag("device-language-ja").performClick()
        waitForTitle("Lighthouse PT")
        // the titles in its list follow, in the language named once
        waitUntilAtLeastOneExists(hasContentDescription("First night PT", substring = true), 10_000)
        assertEquals(setOf("ja"), translator.loaded.map { it.first.source }.toSet())
        assertEquals("ja", graph.db.translationHistory().page(field = "title", limit = 10, offset = 0).first { it.workId == "m" }.sourceLanguage)
        onAllNodes(hasTestTag("device-language")).assertCountEquals(0)
    }

    @Test fun anotherLanguageIsDownloadedAndThenTranslated() = runComposeUiTest(420, 2000) {
        showSeries(graph(language = null, english))
        pick("Translate with AI")
        waitFor("What language is this?")
        onNodeWithTag("device-language-other").performClick()
        waitForIdle()
        onNodeWithTag("language-ja").performClick()
        waitFor("Download 10 MB?")
        onNode(hasText("Download") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasTestTag("translate-action") and hasContentDescription("Translating, options"), 5_000)
        models.arrive(japanese)
        waitForTitle("Lighthouse PT")
    }

    @Test fun aLanguageThatIsNotHereIsDownloadedFirst() = runComposeUiTest(420, 2000) {
        showSeries(graph(language = "ja", english))
        waitForTitle("Lighthouse")
        pick("Translate with AI")
        waitFor("Needed once to translate from Japanese into Portuguese (Brazil).")
        onNode(hasText("Cancel") and hasClickAction()).performClick()
        assertEquals(emptyMap(), models.downloads.value)
        pick("Translate with AI")
        onNode(hasText("Download") and hasClickAction()).performClick()
        models.fail(japanese, ModelProblem.STOPPED)
        waitUntilAtLeastOneExists(hasTestTag("translate-action") and hasContentDescription("Not translated, see why"), 5_000)
        onNodeWithTag("translate-action").performClick()
        waitFor("This device does not have that language")
        onNode(hasText("Try again") and hasClickAction()).performClick()
        waitFor("Download 10 MB?")
        onNode(hasText("Download") and hasClickAction()).performClick()
        models.arrive(japanese)
        waitForTitle("Lighthouse PT")
        waitUntilAtLeastOneExists(hasContentDescription("First night PT", substring = true), 10_000)
    }

    @Test fun theLanguageNamedHoldsForTheListWhenTheDownloadIsTriedAgain() = runComposeUiTest(420, 2000) {
        showSeries(graph(language = null, english))
        pick("Translate with AI")
        waitFor("What language is this?")
        onNodeWithTag("device-language-other").performClick()
        waitForIdle()
        onNodeWithTag("language-ja").performClick()
        waitFor("Download 10 MB?")
        onNode(hasText("Download") and hasClickAction()).performClick()
        models.fail(japanese, ModelProblem.STOPPED)
        waitUntilAtLeastOneExists(hasTestTag("translate-action") and hasContentDescription("Not translated, see why"), 5_000)
        pick("Try again")
        waitFor("Download 10 MB?")
        onNode(hasText("Download") and hasClickAction()).performClick()
        models.arrive(japanese)
        waitForTitle("Lighthouse PT")
        waitUntilAtLeastOneExists(hasContentDescription("First night PT", substring = true), 10_000)
    }

    @Test fun aDownloadThatRunsAlreadyIsNotAskedFor() = runComposeUiTest(420, 2000) {
        showSeries(graph(language = "ja", english))
        waitForTitle("Lighthouse")
        models.download(japanese)
        pick("Translate with AI")
        waitUntilAtLeastOneExists(hasTestTag("translate-action") and hasContentDescription("Translating, options"), 5_000)
        onAllNodes(hasText("Download 10 MB?")).assertCountEquals(0)
        models.arrive(japanese)
        waitForTitle("Lighthouse PT")
    }

    @Test fun theTranslationNamesThisDevice() = runComposeUiTest(420, 2000) {
        showSeries(graph(language = "en", english))
        waitForTitle("Lighthouse PT")
        pick("About this translation")
        listOf("This device", "TinyTranslate").forEach { onNode(hasText(it) and hasAnyAncestor(hasTestTag("about-translation"))).assertExists() }
    }
}
