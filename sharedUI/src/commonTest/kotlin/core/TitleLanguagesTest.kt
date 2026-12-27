package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldTranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** ADR 0026: title languages order, originals without a source call, the menu of the title's language, more languages and session-only picks. */
@OptIn(ExperimentalTestApi::class)
class TitleLanguagesTest : UiTest() {
    private fun item(textLanguage: String? = "en", originalLanguage: String? = "ja", originalTitle: String? = "Original") = Item("v", ContentType.VIDEO, "Translated", "https://example.org/v", originalTitle = originalTitle, originalLanguage = originalLanguage, textLanguage = textLanguage)

    private fun detail(item: Item, description: String = "Translated description", originalDescription: String? = "Original description", textLanguages: List<String> = emptyList()) = Detail(item, description = description, originalDescription = originalDescription, textLanguages = textLanguages)

    private fun itemUseCase(fetcher: LocalizedTextFetcher) = TitleLanguagesUseCase(fetcher, seriesFetcher = SeriesLocalizedTextFetcher { _, _, _ -> null })

    @Test fun choicesKeepKnownKeptLanguagesThenOriginalThenSentDedupedByPrimarySubtag() {
        val useCase = itemUseCase({ _, _, _ -> null })
        val sent = item(originalLanguage = "pt", originalTitle = "Original", textLanguage = "en")
        assertEquals(listOf("pt-BR", "en"), useCase.choices("s", sent, detail(sent), listOf("pt-BR", "dead")))
        val both = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = "en")
        assertEquals(listOf("ja", "en"), useCase.choices("s", both, detail(both), listOf("ja", "en")))
    }

    @Test fun aFetchedVariantIsKnownToChoices() = runBlocking<Unit> {
        val useCase = itemUseCase({ _, _, language -> LocalizedText("T-$language", "D-$language") })
        val sent = item(originalLanguage = "pt", originalTitle = "Original", textLanguage = "en")
        useCase.choices("s", sent, detail(sent), emptyList())
        useCase.text("s", "v", "fr")
        assertEquals(listOf("fr", "pt", "en"), useCase.choices("s", sent, detail(sent), listOf("fr")))
    }

    @Test fun aCachedVariantIsKnownToChoices() = runBlocking<Unit> {
        val graph = testGraph()
        graph.db.textVariants().upsert(TextVariant("s", "v", "fr", "T", "D", 0))
        val useCase = TitleLanguagesUseCase(graph.sourceCalls)
        val sent = item(originalLanguage = "pt", originalTitle = "Original", textLanguage = "en")
        useCase.refreshVariants("s", "v", listOf("fr"))
        assertEquals(listOf("fr", "pt", "en"), useCase.choices("s", sent, detail(sent), listOf("fr")))
    }

    @Test fun textReturnsTheOriginalAndSentTextWithoutCallingTheSourceAndCallsItOtherwise() = runBlocking<Unit> {
        val calls = mutableListOf<String>()
        val useCase = itemUseCase({ _, _, language ->
            calls += language
            if (language == "xx") null else LocalizedText("T-$language", "D-$language")
        })
        val sent = item(originalLanguage = "pt", originalTitle = "Original", textLanguage = "en")
        val d = detail(sent, originalDescription = "Original description")
        useCase.choices("s", sent, d, emptyList())
        assertEquals(LocalizedText("Original", "Original description"), useCase.text("s", "v", "pt"))
        assertEquals(emptyList<String>(), calls)
        assertEquals(LocalizedText("Translated", "Translated description"), useCase.text("s", "v", "en"))
        assertEquals(emptyList<String>(), calls)
        assertEquals(LocalizedText("T-fr", "D-fr"), useCase.text("s", "v", "fr"))
        assertEquals(listOf("fr"), calls)
        assertNull(useCase.text("s", "v", "xx"))
    }

    @Test fun aPickLastsForTheSessionOnly() {
        val useCase = itemUseCase({ _, _, _ -> null })
        val key = titleLanguageKey("s", "v")
        useCase.pick(key, "ja")
        assertEquals("ja", useCase.picked(key).value)
        val recreated = itemUseCase({ _, _, _ -> null })
        assertNull(recreated.picked(key).value)
    }

    @Test fun aCardMenuNeedsTheOriginalLanguageKnown() = runBlocking<Unit> {
        val graph = testGraph()
        graph.db.textVariants().upsert(TextVariant("s", "v", "en", "Translated", "Translated description", 0))
        graph.db.textVariants().upsert(TextVariant("s", "v", "ja", "Original", "Original description", 0))
        val useCase = TitleLanguagesUseCase(graph.sourceCalls)
        val play = PlayItem("s", "v", ContentType.VIDEO, "Translated", "https://example.org/v")
        assertNull(useCase.cardMenu(play))
        useCase.choices("s", Item("v", ContentType.VIDEO, "Translated", "https://example.org/v", originalLanguage = "ja"), null, emptyList())
        assertNotNull(useCase.cardMenu(play))
    }

    @Composable
    private fun Show(graph: TestGraph, useCase: TitleLanguagesUseCase, base: Item, d: Detail, kept: List<String>) {
        TestHost(graph) {
            val state = rememberTitleLanguage(useCase, "s", "v", base, d, kept)
            Column {
                if (AiTexts().offers(state)) TranslateAction(AiTexts(), state)
                Text(state.text?.title ?: base.title, Modifier.testTag("shown-title"))
                Text(state.text?.description ?: d.description.orEmpty(), Modifier.testTag("shown-description"))
            }
        }
    }

    private fun ComposeUiTest.pick(line: String) {
        onNodeWithTag("translate-action").performClick()
        onNode(hasText(line) and hasAnyAncestor(hasTestTag("translate-menu"))).performClick()
    }

    @Test fun theMenuListsTheSourcesLanguagesAndShowsWhatItLoads() = runComposeUiTest(600, 600) {
        val graph = testGraph()
        val gate = CompletableDeferred<LocalizedText?>()
        val useCase = itemUseCase({ _, _, language -> if (language == "fr") gate.await() else null })
        val base = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = "en")
        val d = detail(base, originalDescription = "Original description", textLanguages = listOf("en", "fr", "de"))
        setContent { Show(graph, useCase, base, d, listOf("ja", "en")) }
        onNodeWithContentDescription("Title language: English, change").performClick()
        val line = hasAnyAncestor(hasTestTag("translate-menu"))
        onNode(hasText("Japanese") and hasText("Original") and line).assertExists()
        onNode(hasText("English") and hasText("From the source") and isSelected() and line).assertExists()
        onNode(hasText("German") and hasText("From the source") and line).assertExists()
        onNode(hasText("More languages")).assertDoesNotExist()
        onNode(hasText("Japanese") and line).performClick()
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Original"), 2_000)
        onNodeWithContentDescription("Title language: Japanese, change").assertExists()
        // why: the sent text needs no source call
        pick("English")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Translated"), 2_000)
        pick("French")
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithTag("translate-progress", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        gate.complete(LocalizedText("French title", "French description"))
        waitUntilAtLeastOneExists(hasText("French title"), 2_000)
        onNodeWithText("French description").assertExists()
        onAllNodesWithTag("translate-progress", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun aLongListOfLanguagesIsInMoreLanguages() = runComposeUiTest(600, 900) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, language -> if (language == "fr") LocalizedText("French title", "French description") else null })
        val base = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = "en")
        val d = detail(base, textLanguages = listOf("fr", "de", "es", "it", "ko"))
        setContent { Show(graph, useCase, base, d, listOf("ja", "en")) }
        onNodeWithTag("translate-action").performClick()
        onNodeWithText("French").assertDoesNotExist()
        onNodeWithText("More languages").performClick()
        waitUntilAtLeastOneExists(hasTestTag("language-de"), 2_000)
        onNodeWithTag("language-fr").performClick()
        waitUntilAtLeastOneExists(hasText("French title"), 2_000)
        onNodeWithTag("translate-action").performClick()
        onNode(hasText("French") and isSelected()).assertExists()
    }

    @Test fun aTextInALanguageNobodyNamesCanStillGoToTheOriginal() = runComposeUiTest(600, 600) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val base = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = null)
        setContent { Show(graph, useCase, base, detail(base), emptyList()) }
        onNodeWithContentDescription("Change the title language").assertExists()
        pick("Japanese")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Original"), 2_000)
    }

    @Test fun theSentTextInALanguageNobodyNamesCanBeGoneBackTo() = runComposeUiTest(600, 600) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val base = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = null)
        setContent { Show(graph, useCase, base, detail(base), emptyList()) }
        pick("Japanese")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Original"), 2_000)
        pick("From the source")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Translated"), 2_000)
    }

    @Test fun theOriginalCanBeReachedWhileAiAppliesToATextInALanguageNobodyNames() = runComposeUiTest(600, 600) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val base = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = null)
        // why: AI is given the original, so the language of what it was given is not that of the text on screen
        val offered = FieldTranslation(FieldStatus.OFFERED, "Original", "ja", "pt-BR")
        val ai = AiTexts(AiField(FieldKey("s", "v", TextVariantKind.ITEM, TranslatedField.TITLE), offered, "Translated", "Fixture"))
        setContent {
            TestHost(graph) {
                val state = rememberTitleLanguage(useCase, "s", "v", base, detail(base), emptyList())
                Column {
                    TranslateAction(ai, state)
                    Text(state.text?.title ?: base.title, Modifier.testTag("shown-title"))
                }
            }
        }
        onNodeWithContentDescription("Change the title language").assertExists()
        pick("Japanese")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Original"), 2_000)
    }

    @Test fun aReadLanguageWithoutARegionIsTheTagTheSourceGave() {
        val useCase = itemUseCase({ _, _, _ -> null })
        val sent = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = "pt-BR")
        assertEquals(listOf("pt-BR", "ja"), useCase.choices("s", sent, detail(sent), listOf("pt")))
    }

    @Test fun aCachedVariantOfAReadLanguageKeepsTheTagTheSourceOffers() = runBlocking<Unit> {
        val graph = testGraph()
        graph.db.textVariants().upsert(TextVariant("s", "v", "pt-BR", "T", "D", 0))
        val useCase = TitleLanguagesUseCase(graph.sourceCalls)
        val sent = item(originalLanguage = "ja", originalTitle = "Original", textLanguage = "en")
        useCase.refreshVariants("s", "v", listOf("pt-BR"))
        assertEquals(listOf("pt-BR", "ja", "en"), useCase.choices("s", sent, detail(sent, textLanguages = listOf("pt-PT", "pt-BR")), listOf("pt")))
    }

    @Test fun aFailedPickRestoresThePreviousSamePrimaryVariantAndLeavesItsText() = runComposeUiTest(600, 400) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, language ->
            if (language == "pt-BR") LocalizedText("BR title", "BR description") else null
        })
        val base = item(originalLanguage = null, originalTitle = null, textLanguage = "en")
        val d = Detail(base, description = "Base description", textLanguages = listOf("pt-BR", "pt-PT"))
        setContent { Show(graph, useCase, base, d, emptyList()) }
        waitForIdle()
        pick("Portuguese (Brazil)")
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("BR title").fetchSemanticsNodes().isNotEmpty() }
        val key = titleLanguageKey("s", "v")
        pick("Portuguese (Portugal)")
        waitUntil(timeoutMillis = 2_000) { useCase.picked(key).value == "pt-BR" }
        onNodeWithText("BR title").assertExists()
        assertEquals("pt-BR", useCase.picked(key).value)
    }

    @Test fun aMoreLanguagesPickLoadsWhenItSharesTheBasePrimarySubtag() = runComposeUiTest(600, 400) {
        val graph = testGraph()
        val calls = mutableListOf<String>()
        val useCase = itemUseCase({ _, _, language ->
            calls += language
            if (language == "pt-PT") LocalizedText("Portugal title", "Portugal description") else null
        })
        val base = item(originalLanguage = null, originalTitle = null, textLanguage = "pt-BR")
        val d = Detail(base, description = "Base description", textLanguages = listOf("pt-PT"))
        setContent { Show(graph, useCase, base, d, emptyList()) }
        waitForIdle()
        pick("Portuguese (Portugal)")
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("Portugal title").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("pt-PT"), calls)
    }

    @Test fun aCardPickShowsItsTextOnTheDetailPage() = runComposeUiTest {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val base = item()
        val d = detail(base)
        useCase.choices("s", base, d, listOf("en"))
        useCase.pickTitle(titleLanguageKey("s", "v"), "ja", "Original")
        setContent { Show(graph, useCase, base, d, listOf("en")) }
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("Original description").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("shown-title").assertTextEquals("Original")
    }

    @Test fun aCardPickThatNeedsTheSourceLoadsOnceOnTheDetailPage() = runComposeUiTest {
        val graph = testGraph()
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val useCase = itemUseCase({ _, _, language ->
            calls++
            gate.await()
            LocalizedText("T-$language", "D-$language")
        })
        val base = item()
        val d = detail(base)
        useCase.choices("s", base, d, listOf("en"))
        useCase.pickTitle(titleLanguageKey("s", "v"), "fr", "Titre")
        setContent { Show(graph, useCase, base, d, listOf("en")) }
        waitUntil(timeoutMillis = 2_000) { calls >= 1 }
        waitForIdle()
        gate.complete(Unit)
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("T-fr").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, calls)
    }

    @Test fun aCardMenuShowsTheOriginalAndTranslationAndUpdatesTheCardTitle() = runComposeUiTest(700, 900) {
        val graph = testGraph()
        runBlocking {
            graph.db.textVariants().upsert(TextVariant("s", "v", "en", "Translated", "Translated description", 0))
            graph.db.textVariants().upsert(TextVariant("s", "v", "ja", "Original", "Original description", 0))
        }
        val play = PlayItem("s", "v", ContentType.VIDEO, "Translated", "https://example.org/v")
        val base = Item("v", ContentType.VIDEO, "Translated", "https://example.org/v", originalTitle = "Original", originalLanguage = "ja", textLanguage = "en")
        setContent {
            TestHost(graph, desktop = true) {
                val useCase = LocalTitleLanguages.current
                var menu by remember { mutableStateOf(false) }
                LaunchedEffect(useCase) {
                    useCase?.refreshVariants("s", "v", listOf("ja", "en"))
                    useCase?.choices("s", base, Detail(base, description = "Translated description", originalDescription = "Original description"), emptyList())
                    menu = true
                }
                val events = remember { testItemActions(graph).menuEvents() }
                Column {
                    Text("open-menu", Modifier.testTag("open-menu").clickable { menu = true })
                    MediaCard(MediaItemUi(play), events, null)
                    ItemMenu(menu, { menu = false }, play, events)
                }
            }
        }
        waitForIdle()
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("Show original").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Show original").performClick()
        // why: the card's title is read out by its content description; its title Text has cleared semantics
        waitUntil(timeoutMillis = 2_000) { onAllNodes(hasContentDescription("Original", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("open-menu").performClick()
        waitUntil(timeoutMillis = 2_000) { onAllNodesWithText("Show translation").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Show translation").performClick()
        waitUntil(timeoutMillis = 2_000) {
            onAllNodes(hasContentDescription("Original", substring = true)).fetchSemanticsNodes().isEmpty() &&
                onAllNodes(hasContentDescription("Translated", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Composable
    private fun ShowSeries(graph: TestGraph, useCase: TitleLanguagesUseCase, series: Series, kept: List<String>) {
        TestHost(graph) {
            val state = rememberTitleLanguage(useCase, "s", series, kept)
            Column {
                if (AiTexts().offers(state)) TranslateAction(AiTexts(), state)
                Text(state.text?.title ?: series.title, Modifier.testTag("shown-title"))
                Text(state.text?.description ?: series.description.orEmpty(), Modifier.testTag("shown-description"))
            }
        }
    }

    private fun series() = Series(
        id = "m",
        title = "Translated",
        url = "https://example.org/m",
        description = "Translated description",
        originalTitle = "Original",
        originalLanguage = "ja",
        textLanguage = "en",
        originalDescription = "Original description",
        textLanguages = listOf("fr"),
    )

    @Test fun aSeriesHeaderHasTheSameMenu() = runComposeUiTest(600, 600) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val s = series()
        setContent { ShowSeries(graph, useCase, s, listOf("ja", "en")) }
        onNodeWithContentDescription("Title language: ${languageName("en")}, change").assertExists()
        pick("Japanese")
        waitUntilAtLeastOneExists(hasTestTag("shown-title") and hasText("Original"), 2_000)
        onNodeWithText("Original description").assertExists()
    }

    @Test fun aSeriesWithoutTheNewFieldsHasNoButton() = runComposeUiTest(600, 400) {
        val graph = testGraph()
        val useCase = itemUseCase({ _, _, _ -> null })
        val s = Series("m", "Plain", "https://example.org/m", description = "Plain description")
        setContent { ShowSeries(graph, useCase, s, emptyList()) }
        waitForIdle()
        onNodeWithTag("translate-action").assertDoesNotExist()
        onNodeWithTag("shown-title").assertTextEquals("Plain")
        onNodeWithTag("shown-description").assertTextEquals("Plain description")
    }
}
