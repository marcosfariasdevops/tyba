package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a card's artwork says (docs/ui.md): the family at its bottom start, the length or LIVE at its top end, in one badge for single and grouped cards. */
@OptIn(ExperimentalTestApi::class)
class CardBadgesTest : UiTest() {
    private fun ComposeUiTest.badge(text: String) = onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()

    private fun ComposeUiTest.assertPlaced(text: String, top: Boolean, start: Boolean) {
        val art = onNodeWithTag("art").getBoundsInRoot()
        val badge = badge(text)
        assertEquals(top, badge.top - art.top < art.bottom - badge.bottom, "$text is at the top")
        assertEquals(start, badge.left - art.left < art.right - badge.right, "$text is at the start")
    }

    @Test fun theFamilyIsAtTheBottomStartAndTheLengthAtTheTopEnd() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Thumbnail(emptyList(), ContentType.PODCAST, Modifier.width(240.dp).testTag("art"), durationSeconds = 95, badge = "Podcast", aspect = CardShape.SQUARE.aspect) } }
        assertPlaced("Podcast", top = false, start = true)
        assertPlaced("1:35", top = true, start = false)
    }

    private val film = PlayItem("test", "f", ContentType.VIDEO, "Harbor lights", "https://x/f", durationSeconds = 5_340, kind = ItemKind.WORK)

    @Test fun aFilmSaysWhatItIsOnItsCoverAndHowLongUnderItsTitle() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Box(Modifier.width(176.dp).testTag("art")) { MediaCard(MediaItemUi(film), NoMenu, {}, meta = "2022") } } }
        onNodeWithText("Film", useUnmergedTree = true).assertExists()
        onNodeWithText("1:29:00", useUnmergedTree = true).assertDoesNotExist()
        onNode(hasContentDescription("Harbor lights, 2022 · 1 h 29 min, Film")).assertExists()
    }

    @Test fun aFilmInAListOfFilmsAloneLeavesTheWordToAScreenReader() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaRow(MediaItemUi(film), NoMenu, {}, kindBadge = false) } }
        onNodeWithText("Film", useUnmergedTree = true).assertDoesNotExist()
        onNode(hasContentDescription("Harbor lights, 1 h 29 min, Film")).assertExists()
    }

    @Test fun aTapOnTheYearOfAFilmOpensTheFilmAndNotWhoMadeIt() = runComposeUiTest {
        val stack = NavState()
        var tapped = 0
        val made = film.copy(creatorId = "c", creatorName = "Dockside")
        setContent {
            TestHost(testGraph(), shell = testShell(stack = stack)) {
                Column(Modifier.width(176.dp)) {
                    MediaCard(MediaItemUi(made), NoMenu, { tapped++ }, Modifier.testTag("year"), meta = "2022")
                    MediaCard(MediaItemUi(made), NoMenu, { tapped++ }, Modifier.testTag("maker"), meta = "Dockside")
                }
            }
        }
        // why: the line under the title is the last of the card
        onNodeWithTag("year").performTouchInput { click(Offset(24.dp.toPx(), height - 14.dp.toPx())) }
        waitForIdle()
        assertEquals(1, tapped)
        assertTrue(stack.channels.isEmpty())
        onNodeWithTag("maker").performTouchInput { click(Offset(24.dp.toPx(), height - 14.dp.toPx())) }
        waitForIdle()
        assertEquals(1, tapped)
        assertEquals(listOf("c"), stack.channels.map { it.creatorId })
    }

    @Test fun aLiveSaysSoWhereALengthWouldBe() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Thumbnail(emptyList(), ContentType.LIVE, Modifier.width(240.dp).testTag("art")) } }
        assertPlaced("LIVE", top = true, start = false)
    }

    @Test fun aGroupedCardHasTheSameBadgeAsASingleOne() = runComposeUiTest {
        val item = PlayItem("test", "i", ContentType.VIDEO, "Title", "https://x/i")
        val group = WorkGroupUi("k", "Work", ContentType.VIDEO, MediaItemUi(item), countLine = "2 episodes", numbersLine = "E1–2", expandLabel = "Show", collapseLabel = "Hide")
        setContent {
            TestHost(testGraph()) {
                Row {
                    Thumbnail(emptyList(), ContentType.VIDEO, Modifier.width(160.dp).testTag("art"), badge = "Single", aspect = CardShape.PORTRAIT.aspect)
                    Box(Modifier.width(176.dp)) { WorkGroupCard(group, NoMenu, GridLayout(FeedDensity.AUTO, 176.dp), {}, expanded = false, onToggleExpanded = {}) }
                }
            }
        }
        val single = badge("Single")
        val grouped = badge("Series")
        assertEquals(single.bottom - single.top, grouped.bottom - grouped.top)
        val art = onNodeWithTag("art").getBoundsInRoot()
        val cover = onNodeWithTag("card-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(single.left - art.left, grouped.left - cover.left)
        assertEquals((art.bottom - single.bottom).value, (cover.bottom - grouped.bottom).value, 0.5f)
        assertTrue(grouped.bottom < cover.bottom)
    }

    @Test fun aGroupedCardOfAFinishedEntryHasACheckInThePlaceOfABar() = runComposeUiTest {
        val item = PlayItem("test", "i", ContentType.VIDEO, "Title", "https://x/i")
        val group = WorkGroupUi("k", "Work", ContentType.VIDEO, MediaItemUi(item, status = ItemStatus(watched = true)), countLine = "2 episodes", numbersLine = "E1–2", expandLabel = "Show", collapseLabel = "Hide", progress = 1f)
        setContent { TestHost(testGraph()) { Box(Modifier.width(176.dp)) { WorkGroupCard(group, NoMenu, GridLayout(FeedDensity.AUTO, 176.dp), {}, expanded = false, onToggleExpanded = {}) } } }
        onNode(hasContentDescription("Watched"), useUnmergedTree = true).assertExists()
        onNodeWithTag("card-progress", useUnmergedTree = true).assertDoesNotExist()
    }
}
