package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_no
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_yes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_down_silent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_http_desktop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_blocked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_open
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_use
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_name
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_own
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_retry
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_connected
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_state_silent_yesterday
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_store_check
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_short
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_use
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testAppModule
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.jetbrains.compose.resources.getString
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** Settings on the page of the AI providers, over [providers]. */
@Composable
internal fun ProviderPages(graph: TestGraph, providers: TranslationProviders, wide: Boolean) {
    val shell = remember { testShell(expanded = wide, rail = wide, large = wide).apply { nav.translationFocus = TranslationFocus.Provider } }
    TestHost(graph, shell = shell, desktop = wide) {
        val player = remember { testPlayerUi(graph) }
        val koin = remember { koinApplication { modules(testAppModule(graph, player), module { single { providers } }) } }
        DisposableEffect(koin) { onDispose { koin.close() } }
        KoinIsolatedContext(koin) { SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
    }
}

@OptIn(ExperimentalTestApi::class)
class TranslationProviderScreenTest : UiTest() {
    private val home = SavedProvider("home", "Home server", "http://192.168.0.20:11434/v1", "qwen3", "Qwen3 8B", inUse = true, health = ProviderHealth(null, 0))
    private val router = SavedProvider("router", "OpenRouter", "https://openrouter.ai/api/v1", "qwen/qwen3-8b", "Qwen3 8B", external = true, key = ProviderKey("Personal reading", 2))

    private fun pages(providers: FakeTranslationProviders, wide: Boolean = false, test: suspend ComposeUiTest.() -> Unit) = runComposeUiTest(if (wide) 1280 else 390, if (wide) 800 else 844) {
        val graph = testGraph()
        setContent { ProviderPages(graph, providers, wide) }
        waitForIdle()
        test()
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    @Test fun theListSaysHowEachProviderStandsAndTheRadioAsksBeforeAnOutsideService() {
        val laptop = SavedProvider("laptop", "Work laptop", "http://10.0.0.4:1234/v1", "gemma", health = ProviderHealth(ProviderProblem.UNREACHABLE, (Clock.System.now() - 1.days).toEpochMilliseconds()))
        val providers = FakeTranslationProviders(listOf(home, router, laptop))
        pages(providers) {
            onNodeWithText(getString(SettingsRes.string.ai_provider_state_connected), useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText(getString(SettingsRes.string.ai_provider_state_silent_yesterday), useUnmergedTree = true).assertIsDisplayed()
            val radio = onNodeWithContentDescription(getString(SettingsRes.string.ai_provider_use, "OpenRouter"))
            radio.performClick()
            waitForIdle()
            onNodeWithText(getString(SettingsRes.string.ai_provider_consent_title, "openrouter.ai")).assertIsDisplayed()
            press(getString(SettingsRes.string.ai_provider_consent_no))
            assertEquals("home", providers.saved.value.single { it.inUse }.id)
            radio.performClick()
            waitForIdle()
            press(getString(SettingsRes.string.ai_provider_consent_yes))
            radio.assertIsSelected()
            assertNotNull(providers.saved.value.single { it.inUse }.allowedAtMillis)
        }
    }

    @Test fun aProviderInUseThatDoesNotAnswerIsAskedAgain() {
        val providers = FakeTranslationProviders(listOf(home.copy(health = ProviderHealth(ProviderProblem.UNREACHABLE, 0))))
        pages(providers, wide = true) {
            val title = onNodeWithText(getString(SettingsRes.string.ai_provider_down_silent, "Home server"))
            title.assertIsDisplayed()
            press(getString(SettingsRes.string.ai_provider_retry))
            assertEquals(listOf("home"), providers.retried)
            title.assertDoesNotExist()
        }
    }

    @Test fun aServerIsAddedWithAModelPickedAfterTheTest() {
        val providers = FakeTranslationProviders(listOf(router))
        providers.testing = { draft, emit -> emit(ProviderTest.Connected(listOf(ProviderModel("m1", "Model 1"), ProviderModel("m2", "Other 2")), draft.model.ifBlank { null }, 800)) }
        pages(providers) {
            press(getString(SettingsRes.string.ai_provider_add))
            press(getString(SettingsRes.string.ai_provider_own))
            val save = onNodeWithText(getString(SettingsRes.string.ai_provider_save))
            save.assertIsNotEnabled()
            onNodeWithText(getString(SettingsRes.string.ai_provider_name)).performTextInput("Home")
            onNodeWithText(getString(SettingsRes.string.ai_provider_address)).performTextInput("http://127.0.0.1:11434/v1")
            onNodeWithText(getString(SettingsRes.string.ai_provider_test_short)).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText(getString(SettingsRes.string.ai_provider_connected)).assertExists()
            onNodeWithContentDescription(getString(SettingsRes.string.ai_provider_model_open)).performScrollTo().performClick()
            waitForIdle()
            onNodeWithTag("ai-provider-model-search").performTextInput("other")
            waitForIdle()
            onNodeWithText("Model 1").assertDoesNotExist()
            press("Other 2")
            save.performScrollTo().assertIsEnabled().performClick()
            waitForIdle()
            val added = providers.saved.value.last()
            assertEquals("m2" to "Other 2", added.model to added.modelName)
            onNodeWithText("Home", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test fun aModelTheListLacksIsTyped() {
        val providers = FakeTranslationProviders(listOf(home))
        pages(providers, wide = true) {
            press("Home server")
            onNodeWithContentDescription(getString(SettingsRes.string.ai_provider_model_open)).performClick()
            waitForIdle()
            onNodeWithText(getString(SettingsRes.string.ai_provider_model_other)).assertIsSelected()
            onNodeWithTag("ai-provider-model-name").performTextInput("next-")
            press(getString(SettingsRes.string.ai_provider_model_use))
            press(getString(SettingsRes.string.ai_provider_save))
            assertEquals("next-qwen3", providers.saved.value.single().model)
        }
    }

    @Test fun savingAnOutsideServiceAsksForThePermission() {
        val providers = FakeTranslationProviders(listOf(router))
        pages(providers, wide = true) {
            press("OpenRouter")
            press(getString(SettingsRes.string.ai_provider_save))
            onNodeWithTag("ai-provider-consent").assertIsDisplayed()
            press(getString(SettingsRes.string.ai_provider_consent_yes))
            assertNotNull(providers.saved.value.single().allowedAtMillis)
            onNodeWithText(getString(SettingsRes.string.ai_provider_add)).assertIsDisplayed()
        }
    }

    @Test fun anAddressThatDoesNotAnswerIsSaidUnderItsField() {
        val providers = FakeTranslationProviders(listOf(home))
        providers.testing = { _, emit -> emit(ProviderTest.Failed(ProviderProblem.UNREACHABLE)) }
        pages(providers, wide = true) {
            press("Home server")
            press(getString(SettingsRes.string.ai_provider_test))
            onNodeWithText(getString(SettingsRes.string.ai_provider_silent_title)).assertIsDisplayed()
            onNodeWithText(getString(SettingsRes.string.ai_provider_silent_field), substring = true, useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test fun aPhoneSaysThatAServerOverPlainHttpNeedsTheDesktopApp() {
        val providers = FakeTranslationProviders(listOf(home))
        providers.testing = { _, emit -> emit(ProviderTest.Failed(ProviderProblem.UNREACHABLE)) }
        pages(providers) {
            val note = getString(SettingsRes.string.ai_provider_http_desktop)
            press("Home server")
            onNodeWithText(note, useUnmergedTree = true).assertExists()
            // what a failed test advises there is this and not to look for the server
            onNodeWithText(getString(SettingsRes.string.ai_provider_test_short)).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText(note, useUnmergedTree = true).assertExists()
            onNodeWithText(getString(SettingsRes.string.ai_provider_silent_local), useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun aPhoneSaysNothingOfPlainHttpForAnOutsideService() {
        pages(FakeTranslationProviders(listOf(router))) {
            press("OpenRouter")
            onNodeWithText(getString(SettingsRes.string.ai_provider_address), useUnmergedTree = true).assertExists()
            onNodeWithText(getString(SettingsRes.string.ai_provider_http_desktop), useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun theDesktopTakesAServerOverPlainHttp() {
        pages(FakeTranslationProviders(listOf(home)), wide = true) {
            press("Home server")
            onNodeWithText(getString(SettingsRes.string.ai_provider_http_desktop), useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun theSavedKeyIsReplacedOrRemoved() {
        val providers = FakeTranslationProviders(listOf(router))
        pages(providers, wide = true) {
            press("OpenRouter")
            onNodeWithContentDescription(getString(SettingsRes.string.ai_provider_replace)).performClick()
            waitForIdle()
            onNodeWithText(getString(SettingsRes.string.ai_provider_replace_text, "Personal reading", 2, 3)).assertIsDisplayed()
            press(getString(SettingsRes.string.ai_provider_remove_key))
            press(getString(SettingsRes.string.ai_provider_remove_key_do))
            assertEquals(false, providers.saved.value.single().key?.saved)
            onNodeWithContentDescription(getString(SettingsRes.string.ai_provider_replace)).assertDoesNotExist()
        }
    }

    @Test fun withoutTheSecureStoreTheKeyIsOffUntilItIsCheckedAgain() {
        val providers = FakeTranslationProviders(listOf(router))
        providers.storeProblem = SecretFailure.STORE_FAILED
        pages(providers) {
            press("OpenRouter")
            val blocked = getString(SettingsRes.string.ai_provider_key_blocked)
            onAllNodes(hasText(blocked), useUnmergedTree = true).fetchSemanticsNodes().also { assertEquals(true, it.isNotEmpty()) }
            providers.storeProblem = null
            press(getString(SettingsRes.string.ai_provider_store_check))
            onNodeWithText(blocked, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun aProviderIsDeletedByItsName() {
        val providers = FakeTranslationProviders(listOf(home, router))
        pages(providers) {
            press("OpenRouter")
            onNodeWithText(getString(SettingsRes.string.ai_provider_delete)).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText(getString(SettingsRes.string.ai_provider_delete_title, "OpenRouter")).assertIsDisplayed()
            press(getString(SettingsRes.string.ai_provider_delete_do))
            assertNull(providers.saved.value.firstOrNull { it.id == "router" })
            onNodeWithText("Home server", useUnmergedTree = true).assertIsDisplayed()
        }
    }
}
