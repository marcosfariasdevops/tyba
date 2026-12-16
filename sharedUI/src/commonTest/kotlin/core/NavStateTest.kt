package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import io.gitlab.marcosfariasdev.tyba.sharedui.ShellFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame

/** The composable half of the back stacks: what [rememberNavState] saves and what [rememberShownEntries] keeps apart (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class NavStateTest : UiTest() {
    private val channel = ChannelRoute("src", "c1", "Channel")

    /** A page's ViewModel, numbered in the order the pages made theirs. */
    private class PageModel(val number: Int) : ViewModel()

    private var models = 0

    /** A page that counts its taps in saved state, as a screen keeps its scroll, and shows which ViewModel it holds. */
    @Composable
    private fun Page(key: NavKey, model: PageModel = viewModel { PageModel(++models) }) {
        var taps by rememberSaveable { mutableIntStateOf(0) }
        Text("$key: $taps, model ${model.number}", Modifier.clickable { taps++ })
    }

    private fun ComposeUiTest.show(state: NavState) = setContent {
        NavDisplay(entries = rememberShownEntries(state) { key -> NavEntry(key) { Page(key) } }, onBack = state::pop)
    }

    private fun ComposeUiTest.tap(text: String) {
        onNodeWithText(text).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.showing(text: String) {
        waitForIdle()
        onNodeWithText(text).assertExists()
    }

    // why: Compose's StateRestorationTester is not implemented on Skiko (platformEncodeDecode is a TODO), so the test saves through a registry of its own
    @Test fun theStacksAndThePlaceShowingSurviveSaveAndRestore() = runComposeUiTest {
        var saved: Map<String, List<Any?>> = emptyMap()
        var showing by mutableStateOf(true)
        lateinit var registry: SaveableStateRegistry
        var state: NavState? = null
        setContent {
            // why: not key(), whose value would change every saved key; the restored content sits where the saved one did
            if (showing) {
                registry = remember { SaveableStateRegistry(saved) { true } }
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { state = rememberNavState() }
            }
        }
        val before = assertNotNull(state)
        runOnIdle {
            before.push(channel)
            before.switchTo(LibraryRoute)
            before.push(MediaLinkRoute(1, "Alice"))
        }
        runOnIdle {
            saved = registry.performSave()
            showing = false
        }
        runOnIdle { showing = true }
        runOnIdle {
            val after = assertNotNull(state)
            assertNotSame(before, after)
            assertEquals(LibraryRoute, after.current)
            assertEquals(listOf<NavKey>(FeedRoute, channel, LibraryRoute, MediaLinkRoute(1, "Alice")), after.shown)
        }
    }

    @Test fun theSameRoutePushedTwiceKeepsAStateAndAViewModelOfItsOwn() = runComposeUiTest {
        val state = NavState()
        show(state)
        state.push(channel)
        showing("$channel: 0, model 2")
        tap("$channel: 0, model 2")
        state.push(channel)
        showing("$channel: 0, model 3")
        state.pop()
        showing("$channel: 1, model 2")
    }

    @Test fun aPlaceKeepsItsPagesStateWhileAnotherShows() = runComposeUiTest {
        val state = NavState()
        show(state)
        state.switchTo(LibraryRoute)
        showing("$LibraryRoute: 0, model 2")
        tap("$LibraryRoute: 0, model 2")
        state.switchTo(BrowseRoute)
        showing("$BrowseRoute: 0, model 3")
        state.switchTo(LibraryRoute)
        showing("$LibraryRoute: 1, model 2")
    }

    @Test fun theSameRouteAtTheSameIndexInTwoPlacesKeepsAViewModelOfItsOwn() = runComposeUiTest {
        val state = NavState()
        show(state)
        state.push(channel)
        showing("$channel: 0, model 2")
        tap("$channel: 0, model 2")
        state.switchTo(LibraryRoute)
        showing("$LibraryRoute: 0, model 3")
        state.push(channel)
        showing("$channel: 0, model 4")
        state.switchTo(FeedRoute)
        showing("$channel: 1, model 2")
    }

    // why: a window crossing the rail/bar breakpoint changes App's frame around NavDisplay
    @Test fun crossingTheRailAndBarBreakpointKeepsThePagesState() = runComposeUiTest {
        val state = NavState()
        var rail by mutableStateOf(false)
        setContent {
            val entries = rememberShownEntries(state) { key -> NavEntry(key) { Page(key) } }
            ShellFrame(rail, header = { if (rail) Spacer(Modifier.height(8.dp)) else Text("Tyba") }) {
                NavDisplay(entries = entries, onBack = state::pop)
            }
        }
        showing("$FeedRoute: 0, model 1")
        tap("$FeedRoute: 0, model 1")
        rail = true
        showing("$FeedRoute: 1, model 1")
        rail = false
        showing("$FeedRoute: 1, model 1")
    }
}
