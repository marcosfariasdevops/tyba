package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TranslationHistoryScreenTest : UiTest() {
    private val stack = NavState()
    private val played = mutableListOf<PlayItem>()
    private val settings = mutableListOf<Setting>()
    private val saved = SavedProvider("p1", "Home server", "https://c.test/v1", "m1", key = ProviderKey("Personal", 2), translates = TranslatedField.entries.toSet())

    private fun ComposeUiTest.show(histories: FakeTranslationHistories, wide: Boolean, entry: String? = null, gate: ContentGate = ContentGate(), provider: SavedProvider = saved) {
        val graph = testGraph()
        val model = TranslationHistoryViewModel(histories, FakeTranslationProviders(listOf(provider)), { flowOf(emptyList()) }, SavedStateHandle(), TranslationHistoryRoute(entry), { NOW })
        setContent {
            TestHost(graph, shell = remember { testShell(expanded = wide, rail = wide, large = wide, stack = stack) }) {
                CompositionLocalProvider(LocalContentGate provides gate) {
                    TranslationHistoryScreen(model, {}, HistoryLinks({ played += it }, { settings += it }))
                }
            }
        }
        waitForIdle()
    }

    private fun wide(test: ComposeUiTest.() -> Unit) = runComposeUiTest(width = 1300, height = 800) { test() }

    private fun phone(test: ComposeUiTest.() -> Unit) = runComposeUiTest(width = 390, height = 800) { test() }

    @Test fun aWidePageHasTheDetailsBesideTheList() = wide {
        show(FakeTranslationHistories(List(40, ::entry)), wide = true)
        onNodeWithText("40 translations").assertIsDisplayed()
        onNodeWithText("Pick a translation to see its text and how it was made.").assertIsDisplayed()
        onNodeWithTag("history-list").performScrollToNode(hasText("Title 0"))
        onNodeWithText("Title 0").performClick()
        onNodeWithTag("history-details").assertIsDisplayed()
        onNode(hasText("Title 0") and isSelected()).assertIsDisplayed()
        onNodeWithContentDescription("Close").performClick()
        onNodeWithTag("history-details").assertDoesNotExist()
    }

    @Test fun thePhonePageOpensTheDetailsInItsPlaceAndKeepsTheList() = phone {
        show(FakeTranslationHistories(List(40, ::entry)), wide = false)
        onNodeWithTag("history-list").performScrollToNode(hasText("Title 0"))
        onNodeWithText("Title 0").performClick()
        onNodeWithTag("history-details").assertIsDisplayed()
        onNodeWithTag("history-list").assertDoesNotExist()
        onNodeWithContentDescription("Back").performClick()
        onNodeWithText("Title 0").assertIsDisplayed()
    }

    @Test fun theDetailsSayWhatIsKnownAndOpenTheWork() = wide {
        val part = EntryRef("s1", "Tides", number = 3.0)
        val histories = FakeTranslationHistories(listOf(entry(1).copy(entry = part, creatorId = "c1", creatorName = "Harbor"), entry(2).copy(workKind = "series", workType = ContentType.COMIC)))
        show(histories, wide = true, entry = "1", provider = saved.copy(key = ProviderKey("Personal", 2, saved = false)))
        listOf("Original · French", "AI translation · English", "Home server", "m1", "Personal (removed)", "v2").forEach { onNode(hasText(it) and hasAnyAncestor(hasTestTag("history-details"))).assertExists() }
        onNodeWithText("Open work").performClick()
        val item = played.single()
        assertEquals("https://c.test/w1", item.url)
        assertEquals(part, item.entry)
        assertEquals("c1" to "Harbor", item.creatorId to item.creatorName)
        onNodeWithText("Title 2").performClick()
        onNodeWithText("Open work").performClick()
        assertEquals("w2", (stack.top as SeriesRoute).seriesId)
    }

    @Test fun aWorkWithNoAddressCannotBeOpened() = wide {
        show(FakeTranslationHistories(listOf(entry(1).copy(workUrl = null))), wide = true, entry = "1")
        onNodeWithText("Open work").assertIsNotEnabled()
    }

    @Test fun aDescriptionShowsOneTextOrBoth() = wide {
        show(FakeTranslationHistories(listOf(entry(1).copy(field = "description", sourceText = "Marée basse", result = "Low tide"))), wide = true, entry = "1")
        onNodeWithText("Original").performClick()
        onNodeWithText("Marée basse").assertExists()
        onNodeWithText("Low tide").assertDoesNotExist()
        onNodeWithText("Translation").performClick()
        onNodeWithText("Marée basse").assertDoesNotExist()
        onNodeWithText("Both").performClick()
        onNodeWithText("Marée basse").assertExists()
        onNodeWithText("Low tide").assertExists()
    }

    @Test fun commentsAndSubtitlesAreCalledWhatTheyAre() = wide {
        val comment = entry(1).copy(field = "comment", sourceText = "Marée basse", result = "Low tide")
        show(FakeTranslationHistories(listOf(comment, entry(2).copy(field = "subtitle", sourceText = "Bonsoir", result = "Good evening"))), wide = true, entry = "1")
        onNodeWithText("Comment translation").assertIsDisplayed()
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Its saved text goes too. The comment shows in French until it is translated again.").assertIsDisplayed()
        onNodeWithText("Delete").performClick()
        onNodeWithText("Original 2").performClick()
        onNodeWithText("Subtitle translation").assertIsDisplayed()
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Its saved text goes too. The subtitles show in French until they are translated again.").assertIsDisplayed()
    }

    @Test fun translatingAgainCanBeStopped() = wide {
        val histories = FakeTranslationHistories(listOf(entry(1))).apply { again = { awaitCancellation() } }
        show(histories, wide = true, entry = "1")
        onNodeWithText("Translate again").performClick()
        onNodeWithText("Translating again").assertIsDisplayed()
        onNodeWithText("Stop").performClick()
        onNodeWithText("Translating again").assertDoesNotExist()
    }

    @Test fun aKindOfTextThatNobodyTranslatesIsNotTranslatedAgain() = wide {
        val histories = FakeTranslationHistories(listOf(entry(1), entry(2).copy(field = "description")))
        show(histories, wide = true, entry = "1", provider = saved.copy(translates = setOf(TranslatedField.DESCRIPTION)))
        onNodeWithText("Translate again").assertIsNotEnabled()
        onNodeWithText("Original 2").performClick()
        onNodeWithText("Translate again").assertIsEnabled()
    }

    @Test fun theFilterPaneCountsBeforeItApplies() = wide {
        show(FakeTranslationHistories(List(5) { entry(it).copy(field = if (it < 2) "description" else "title") }), wide = true)
        onNodeWithText("Any date").performClick()
        onNodeWithTag("history-filters").assertIsDisplayed()
        onNodeWithText("Descriptions").performClick()
        onNodeWithText("Show 2").assertIsDisplayed()
        onNodeWithText("5 translations").assertExists()
        onNodeWithText("Show 2").performClick()
        onNodeWithText("2 of 5 translations").assertIsDisplayed()
        onNodeWithTag("history-filters").assertDoesNotExist()
        onNodeWithContentDescription("Remove filter: Descriptions").performClick()
        onNodeWithText("5 translations").assertIsDisplayed()
    }

    @Test fun thePhoneFiltersAreASheet() = phone {
        show(FakeTranslationHistories(List(3, ::entry)), wide = false)
        onNodeWithTag("history-filter-chip").performClick()
        waitForIdle()
        onNodeWithTag("history-filter-sheet").assertExists()
        onNodeWithText("Show 3").assertExists()
    }

    @Test fun anEmptyHistoryLeadsToWhatIsTranslated() = phone {
        show(FakeTranslationHistories(), wide = false)
        onNodeWithText("No translations yet").assertIsDisplayed()
        onNodeWithText("What to translate").performClick()
        assertEquals(listOf(Setting.aiTitles), settings)
    }

    @Test fun aSearchThatFindsNothingSaysSoAndIsCleared() = phone {
        show(FakeTranslationHistories(listOf(entry(1))), wide = false)
        onNodeWithTag("history-search").performTextInput("green")
        waitUntilAtLeastOneExists(hasText("Nothing with “green”"), 5_000)
        onNodeWithText("Clear search").performClick()
        waitForIdle()
        onNodeWithText("Title 1").assertIsDisplayed()
    }

    @Test fun emptyingTheSearchKeepsItsField() = phone {
        val histories = FakeTranslationHistories(listOf(entry(1)))
        show(histories, wide = false)
        onNodeWithTag("history-search").performTextInput("green")
        waitUntilAtLeastOneExists(hasText("Nothing with “green”"), 5_000)
        mainClock.autoAdvance = false
        onNodeWithTag("history-search").performTextClearance()
        mainClock.advanceTimeByFrame()
        onNodeWithText("No translations yet").assertDoesNotExist()
        onNodeWithText("Nothing with these filters").assertDoesNotExist()
        onNodeWithTag("history-search").assertIsFocused()
        mainClock.autoAdvance = true
        waitUntilAtLeastOneExists(hasText("Title 1"), 5_000)
    }

    @Test fun anEmptyHistorySaysSoWhateverTheFilters() = wide {
        val histories = FakeTranslationHistories(listOf(entry(1)))
        show(histories, wide = true)
        onNodeWithText("Any date").performClick()
        onNodeWithText("Titles").performClick()
        onNodeWithTag("history-filter-apply").performClick()
        waitForIdle()
        histories.entries.value = emptyList()
        waitUntilAtLeastOneExists(hasText("No translations yet"), 5_000)
    }

    @Test fun theFiltersStayInReachWithEveryOneSet() = wide {
        show(FakeTranslationHistories(List(3, ::entry)), wide = true)
        onNodeWithTag("history-filter-chip").assertDoesNotExist()
        onNodeWithText("Any date").performClick()
        val editor = hasAnyAncestor(hasTestTag("history-filters"))
        listOf("30 days", "Home server", "m1", "Personal", "Videos").forEach { onNode(hasText(it) and editor).performClick() }
        onNodeWithTag("history-filter-apply").performClick()
        onNodeWithTag("history-filter-chip").performClick()
        onNodeWithTag("history-filters").assertIsDisplayed()
    }

    @Test fun anErrorIsTriedAgain() = phone {
        val histories = FakeTranslationHistories(listOf(entry(1))).apply { failure = IllegalStateException("closed") }
        show(histories, wide = false)
        onNodeWithText("The history could not be read").assertIsDisplayed()
        histories.failure = null
        onNodeWithText("Try again").performClick()
        onNodeWithText("Title 1").assertIsDisplayed()
    }

    @Test fun deletingOneAndAllAsksFirst() = wide {
        val histories = FakeTranslationHistories(List(3, ::entry))
        show(histories, wide = true, entry = "1")
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Its saved text goes too. The title shows in French until it is translated again.").assertIsDisplayed()
        onNodeWithText("Delete").performClick()
        assertEquals(listOf("0", "2"), histories.entries.value.map { it.id })
        onNodeWithTag("history-details").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        onNodeWithText("Clear the history").performClick()
        onNodeWithText("This deletes the 2 translations", substring = true).assertIsDisplayed()
        onNodeWithText("Clear all").performClick()
        assertEquals(emptyList(), histories.entries.value)
    }

    @Test fun theMenuLeadsToTheLimits() = phone {
        show(FakeTranslationHistories(listOf(entry(1))), wide = false)
        onNodeWithContentDescription("More options").performClick()
        onNodeWithText("Usage and limits").performClick()
        assertEquals(listOf(Setting.aiDailyLimit), settings)
    }

    @Test fun theGateHidesRowsAndTheirDetails() = wide {
        val adult = entry(1).copy(contentRating = ContentRating.EROTICA)
        show(FakeTranslationHistories(listOf(adult, entry(2))), wide = true, entry = "1", gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE))
        onAllNodesWithText("Title 1").assertCountEquals(0)
        onNodeWithTag("history-details").assertDoesNotExist()
        onNodeWithText("Title 2").assertIsDisplayed()
        onNodeWithText("1 translation").assertIsDisplayed()
    }

    @Test fun theGateBlursTheNamesAndTextsOfTheRest() = wide {
        show(FakeTranslationHistories(listOf(entry(1).copy(contentRating = ContentRating.EROTICA))), wide = true, entry = "1", gate = ContentGate(sfwMode = true))
        onNodeWithTag("history-details").assertIsDisplayed()
        onAllNodesWithText("Title 1").assertCountEquals(0)
        onAllNodesWithText("Original 1").assertCountEquals(0)
        onNodeWithText("Translate again").assertIsNotEnabled()
    }

    @Test fun aHistoryTheGateHidesWholeSaysWhy() = phone {
        show(FakeTranslationHistories(listOf(entry(1).copy(contentRating = ContentRating.EROTICA))), wide = false, gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE))
        onNodeWithTag("gate-empty").assertIsDisplayed()
    }

    @Test fun theListGrowsAsItIsScrolled() = phone {
        show(FakeTranslationHistories(List(120, ::entry)), wide = false)
        repeat(3) {
            onNode(hasTestTag("history-list") and hasScrollToNodeAction()).performScrollToNode(hasTestTag("history-more") or hasText("Title 0"))
            waitForIdle()
        }
        onNodeWithText("Title 0").assertExists()
    }

    private fun entry(index: Int) = TranslationHistory(
        id = index.toString(), source = "source", workId = "w$index", workKind = "item", field = "title",
        titleReference = "Original $index", sourceText = "Original $index", sourceLanguage = "fr", targetLanguage = "en",
        createdAtMillis = NOW - 100_000 + index, provider = "Home server", model = "m1", credentialAlias = "Personal",
        credentialVersion = "2", result = "Title $index", providerId = "p1", workType = ContentType.VIDEO, workUrl = "https://c.test/w$index",
    )
}

private const val NOW = 1_779_100_000_000
