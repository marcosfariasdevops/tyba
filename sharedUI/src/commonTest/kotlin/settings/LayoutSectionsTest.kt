package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testGroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LayoutSectionsTest : UiTest() {
    private fun seeded(screen: LayoutScreen, density: FeedDensity): TestGraph = testDatabase().let { db ->
        testGraph(db).also { lib ->
            runBlocking {
                lib.playlistRepository.createPlaylist("Road trip")
                db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
                lib.groups.create("Fun")
                lib.prefs.set(screen.pref, density)
            }
        }
    }

    private fun check(screen: LayoutScreen, card: String, row: String, content: @androidx.compose.runtime.Composable (TestGraph) -> Unit) {
        for ((density, shown, hidden) in listOf(Triple(FeedDensity.LIST, row, card), Triple(FeedDensity.AUTO, card, row))) {
            runComposeUiTest {
                val lib = seeded(screen, density)
                setContent { TestHost(lib) { content(lib) } }
                onNodeWithTag(hidden).assertDoesNotExist()
            }
        }
    }

    @Test fun playlists() = check(LayoutScreen.PLAYLISTS, "playlist-card", "playlist-row") { PlaylistsScreen({}, 800.dp, SectionBar("Library", null)) }

    @Test fun subscriptions() = check(LayoutScreen.SUBSCRIPTIONS, "channel-cell", "channel-row") { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(it)) }

    @Test fun groups() = check(LayoutScreen.GROUPS, "group-card", "group-row") { GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(it)) }

    @Test fun openPlaylistHasViewButton() = runComposeUiTest {
        val lib = seeded(LayoutScreen.PLAYLISTS, FeedDensity.AUTO)
        val title = runBlocking { getString(CoreRes.string.feed_view) }
        setContent { TestHost(lib) { PlaylistsScreen({}, 800.dp, SectionBar("Library", null)) } }
        waitUntilAtLeastOneExists(hasContentDescription("Road trip", substring = true), 10_000)
        onNode(hasContentDescription("Road trip", substring = true)).performClick()
        waitForIdle()
        onNodeWithContentDescription(title).assertExists()
    }
}
