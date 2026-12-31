package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, text translated by AI: the comments below what plays, each with the control of its own language. */
@OptIn(ExperimentalTestApi::class)
class CommentTranslationTest : UiTest() {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "A video", "u")
    private val translator = FakeDeviceTranslator(reply = { text, _ -> "$text PT" })

    private suspend fun graph(automatic: Boolean): TestGraph = testGraph().also {
        val models = FakeDeviceModels()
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
        listOf("en", "ja").forEach { language -> models.arrive(ModelPair(language, "pt")) }
        it.get<TranslationProviders>().choose(DEVICE_PROVIDER, listOf(TranslatedField.COMMENT), automatic)
    }

    private fun ComposeUiTest.show(automatic: Boolean, language: String?, vararg texts: String, change: suspend TranslationProviders.() -> Unit = {}) {
        val graph = runBlocking { graph(automatic).also { it.get<TranslationProviders>().change() } }
        setContent {
            TestHost(graph) {
                val page = rememberScrollState()
                val scope = rememberCoroutineScope()
                val threads = remember {
                    CommentThreads(scope, graph.prefs.pref(autoloadPref(AutoloadList.COMMENTS))) { Page(texts.mapIndexed { i, text -> Comment("c$i", text, CreatorRef("UC$i", "@user$i")) }) }
                }
                Column(Modifier.height(600.dp).verticalScroll(page)) {
                    CommentsBelow(threads, item, {}, page, CommentLinks(testLinkEvents(graph), testItemActions(graph).menuEvents(), {}), language = rememberCommentLanguage(item, language))
                }
            }
        }
        waitFor(texts.first())
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), 5_000)

    private fun ComposeUiTest.press(label: String) {
        waitUntilAtLeastOneExists(hasText(label) and hasClickAction(), 5_000)
        onAllNodes(hasText(label) and hasClickAction()).onFirst().performClick()
    }

    @Test fun oneIsTranslatedOnDemandAndTheOriginalIsATapAway() = runComposeUiTest {
        show(automatic = false, language = "en", "First words", "Other words")
        press("Translate with AI")
        waitFor("First words PT")
        assertEquals(listOf("First words"), translator.texts)
        press("Show original")
        waitUntilDoesNotExist(hasText("First words PT"), 5_000)
        press("Show translation")
        waitFor("First words PT")
    }

    @Test fun byThemselvesTheyAreTranslatedAsTheyShow() = runComposeUiTest {
        show(automatic = true, language = "en", "First words", "Other words", "🎉")
        waitFor("First words PT")
        waitFor("Other words PT")
        // a comment without a word has nothing to translate
        assertEquals(2, onAllNodes(hasTestTag("comment-translate")).fetchSemanticsNodes().size)
    }

    @Test fun aLanguageThatNobodySaysIsNamedOnceForAll() = runComposeUiTest {
        show(automatic = false, language = null, "First words", "Other words")
        press("Translate with AI")
        waitFor("What language is this?")
        onNodeWithTag("device-language-ja").performClick()
        waitFor("First words PT")
        press("Translate with AI")
        waitFor("Other words PT")
        assertEquals(setOf("ja"), translator.loaded.map { it.first.source }.toSet())
    }

    @Test fun oneThatCannotBeTranslatedSaysWhyAndIsTriedAgain() = runComposeUiTest {
        translator.reply = { _, _ -> null }
        show(automatic = false, language = "en", "First words")
        press("Translate with AI")
        waitFor("This device could not translate")
        translator.reply = { text, _ -> "$text PT" }
        press("Try again")
        waitFor("First words PT")
    }

    @Test fun withoutAChoiceForCommentsNothingIsOffered() = runComposeUiTest {
        show(automatic = false, language = "en", "First words") { choose(null, listOf(TranslatedField.COMMENT)) }
        waitForIdle()
        onNodeWithTag("comment-translate").assertDoesNotExist()
    }
}
