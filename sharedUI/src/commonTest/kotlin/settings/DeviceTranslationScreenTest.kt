package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MB = 1_000_000L

/** docs/ui.md, Settings › Artificial intelligence › This device: the download of a language in each of its states, and how this device stands among the providers. */
@OptIn(ExperimentalTestApi::class)
class DeviceTranslationScreenTest : UiTest() {
    private val models = FakeDeviceModels()
    private val translator = FakeDeviceTranslator()
    private val english = ModelPair("en", "pt")
    private val japanese = ModelPair("ja", "pt")

    private suspend fun graph(target: String = "pt-BR"): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { translator }
                },
            ),
        )
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(OtherLanguagesPref, target)
    }

    private fun ComposeUiTest.show(graph: TestGraph) {
        setContent {
            TestHost(graph, shell = testShell(expanded = false)) {
                SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        waitFor("Use AI")
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), 5_000)

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.absent(text: String) = onAllNodes(hasText(text, substring = true)).assertCountEquals(0)

    /** Opens the page while there is no provider. */
    private fun ComposeUiTest.openFirst() {
        waitFor("Where should text be translated?")
        val device = hasText("This device") and hasText("No server and no key")
        // why: the row joins the question once the device has said that it can translate
        waitUntilAtLeastOneExists(device, 5_000)
        onNode(device).performScrollTo().performClick()
        waitFor("Translates on this device")
    }

    /** Opens the page from the list of providers, where this device has a tile. */
    private fun ComposeUiTest.openSaved() {
        waitFor("TinyTranslate")
        onNode(hasText("This device") and hasText("TinyTranslate", substring = true)).performScrollTo().performClick()
        waitFor("Add provider")
        onNodeWithTag("ai-provider-device").performClick()
        waitFor("Into Portuguese (Brazil)")
    }

    @Test fun theFirstLanguageIsDownloadedAfterItsSizeIsConfirmed() = runComposeUiTest(390, 1200) {
        show(graph())
        openFirst()
        onNode(hasText("From English") and hasText("52 MB to download")).assertExists()
        onNode(hasText("From another language") and hasText("Japanese, Spanish and 3 more")).assertExists()
        press("From English")
        waitFor("Download 52 MB?")
        waitFor("Needed once to translate from English into Portuguese (Brazil). Each other language adds 10 MB.")
        press("Cancel")
        assertEquals(emptyMap(), models.downloads.value)
        press("From English")
        press("Download")
        models.progress(english, 18 * MB)
        waitFor("Downloading · 18 of 52 MB")
        models.arrive(english)
        waitUntilAtLeastOneExists(hasText("From English") and hasText("52 MB"), 5_000)
        onNodeWithTag("ai-device-add").assertExists()
        onNodeWithContentDescription("Back").performClick()
        waitFor("What to translate")
        listOf("TinyTranslate · Portuguese (Brazil)", "No daily limit on this device", "Text never leaves this device").forEach { waitFor(it) }
    }

    @Test fun aDownloadCanBeCancelled() = runComposeUiTest(390, 1200) {
        show(graph())
        openFirst()
        press("From English")
        press("Download")
        waitFor("Downloading")
        onNodeWithContentDescription("Cancel the download for English").performClick()
        waitFor("52 MB to download")
        assertEquals(emptyMap(), models.downloads.value)
    }

    @Test fun aDownloadThatStoppedSaysHowFarItGotAndGoesOn() = runComposeUiTest(390, 1200) {
        show(graph())
        openFirst()
        press("From English")
        press("Download")
        models.progress(english, 18 * MB)
        waitFor("18 of 52 MB")
        models.fail(english, ModelProblem.STOPPED)
        waitFor("The download stopped")
        waitFor("18 of 52 MB arrived. Check your connection and try again.")
        onNode(hasText("From English") and hasText("Not downloaded")).assertExists()
        onNode(hasText("Import from files") and hasClickAction()).assertExists()
        press("Try again")
        waitFor("Downloading · 0 of 52 MB")
        absent("The download stopped")
    }

    @Test fun aFileThatDoesNotMatchIsDownloadedAgain() = runComposeUiTest(390, 1200) {
        show(graph())
        openFirst()
        models.fail(english, ModelProblem.MISMATCH)
        waitFor("That file does not match")
        waitFor("It was not the file Tyba expects, so it was deleted. Nothing changed.")
        press("Download again")
        waitFor("Downloading")
    }

    @Test fun aMeteredConnectionIsSaidBeforeTheDownloadAndAskedAboutWhenItChanges() = runComposeUiTest(390, 1200) {
        val graph = graph()
        show(graph)
        openFirst()
        graph.device.metered.value = true
        press("From English")
        waitFor("This connection is metered.")
        press("Download")
        waitFor("Downloading")
        assertEquals(listOf(english), models.overMetered)
        models.fail(english, ModelProblem.METERED)
        waitFor("This connection is metered")
        press("Download anyway")
        waitFor("Downloading")
        assertEquals(listOf(english, english), models.overMetered)
    }

    @Test fun anotherLanguageIsAddedAndOneIsDeleted() = runComposeUiTest(390, 1200) {
        val graph = graph()
        models.arrive(english)
        graph.get<TranslationProviders>().choose("device")
        show(graph)
        openSaved()
        onNode(hasText("Add a language") and hasText("About 10 MB each")).performClick()
        waitForIdle()
        onNodeWithTag("language-ja").performClick()
        waitFor("Download 10 MB?")
        absent("Each other language")
        press("Download")
        models.arrive(japanese)
        waitUntilAtLeastOneExists(hasText("From Japanese") and hasText("10 MB"), 5_000)
        onNodeWithContentDescription("Delete the files for English").performClick()
        waitFor("Delete English?")
        waitFor("This frees 10 MB. Translations you already have stay.")
        press("Delete")
        waitUntilAtLeastOneExists(hasText("From Japanese") and hasText("52 MB"), 5_000)
        onNodeWithContentDescription("Delete the files for Japanese").performClick()
        waitFor("This frees 52 MB.")
        press("Delete")
        waitFor("52 MB to download")
        assertEquals(emptyMap(), models.installed.value)
    }

    @Test fun filesOfAnotherTargetCanBeDeleted() = runComposeUiTest(390, 1200) {
        val graph = graph()
        models.arrive(english)
        models.arrive(ModelPair("en", "fr"))
        graph.get<TranslationProviders>().choose("device")
        show(graph)
        openSaved()
        waitUntilAtLeastOneExists(hasText("Files that no language here uses") and hasText("10 MB"), 5_000)
        onNodeWithContentDescription("Delete the unused files").performClick()
        press("Delete")
        absent("Files that no language here uses")
    }

    @Test fun amongTheProvidersItSaysWhatItTranslatesAndWhatItLacks() = runComposeUiTest(390, 1200) {
        val graph = graph()
        val providers = graph.get<TranslationProviders>()
        providers.save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        models.arrive(english)
        show(graph)
        waitFor("Home server")
        onNode(hasText("Home server") and hasClickAction()).performScrollTo().performClick()
        waitFor("Ready. Text never leaves this device")
        onNode(hasText("This device") and hasText("Not used")).assertExists()
        providers.choose("device", listOf(TranslatedField.TITLE))
        waitUntilAtLeastOneExists(hasText("This device") and hasText("Titles"), 5_000)
        onNode(hasText("Home server") and hasText("Descriptions")).assertExists()
        // it has a tile, so the dialog does not offer it again
        press("Add provider")
        onAllNodes(hasText("No server and no key")).assertCountEquals(0)
        press("Your own server")
        onNodeWithContentDescription("Back").performClick()
        graph.prefs.set(OtherLanguagesPref, "de")
        waitFor("Needs a download for German")
    }

    @Test fun whereNoModelWritesTheLanguageThePageSaysSo() = runComposeUiTest(390, 1200) {
        show(graph(target = "ko"))
        waitFor("Where should text be translated?")
        waitUntilAtLeastOneExists(hasText("This device") and hasClickAction(), 5_000)
        onNode(hasText("This device") and hasClickAction()).performScrollTo().performClick()
        waitFor("Cannot translate into Korean")
        absent("From another language")
    }

    @Test fun aDeviceThatCannotTranslateIsNotOffered() = runComposeUiTest(390, 1200) {
        translator.available = false
        show(graph())
        waitFor("Your own server")
        absent("This device")
    }

    @Test fun usageAndPrivacySayThatNothingIsCountedOrSent() = runComposeUiTest(390, 1200) {
        val graph = graph()
        models.arrive(english)
        graph.get<TranslationProviders>().choose("device")
        show(graph)
        waitFor("Usage and limits")
        onNode(hasText("Usage and limits") and hasClickAction()).performScrollTo().performClick()
        waitFor("What it translates is not counted.")
        absent("of 200 requests today")
        onNodeWithContentDescription("Back").performClick()
        waitFor("Privacy and saved text")
        onNode(hasText("Privacy and saved text") and hasClickAction()).performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasText("This device") and hasText("Text never leaves this device"), 5_000)
    }

    @Test fun thePickerFindsALanguageByItsName() = runComposeUiTest(390, 1200) {
        val many = FakeDeviceModels(setOf("en", "ja", "es", "de", "pt", "fr", "no", "it", "nl", "pl", "ru", "tr", "uk", "vi", "zh"))
        val graph = graph()
        graph.koin.loadModules(listOf(module { single<DeviceModels> { many } }))
        show(graph)
        openFirst()
        press("From another language")
        onNodeWithTag("language-search").performTextInput("viet")
        waitForIdle()
        onNodeWithTag("language-vi").performClick()
        waitFor("Needed once to translate from Vietnamese into Portuguese (Brazil).")
        onAllNodes(hasContentDescription("Cancel the download for Vietnamese")).assertCountEquals(0)
    }
}
