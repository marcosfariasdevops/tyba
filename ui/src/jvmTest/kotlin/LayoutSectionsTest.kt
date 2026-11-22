package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.ui.resources.Res
import io.gitlab.marcosfariasdev.tyba.ui.resources.layout_title
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class LayoutSectionsTest {
    private fun seeded(screen: LayoutScreen, density: FeedDensity): Library = testDatabase().let { db -> testLibrary(db).also { lib ->
        runBlocking {
            lib.createPlaylist("Road trip")
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            lib.createGroup("Fun")
            lib.setDensity(screen, density)
        }
    } }

    private fun check(screen: LayoutScreen, card: String, row: String, content: @androidx.compose.runtime.Composable (Library) -> Unit) {
        for ((density, shown, hidden) in listOf(Triple(FeedDensity.LIST, row, card), Triple(FeedDensity.AUTO, card, row))) runComposeUiTest {
            val lib = seeded(screen, density)
            setContent { TestHost(lib) { content(lib) } }
            waitForIdle()
            assert(onAllNodesWithTag(shown).fetchSemanticsNodes().isNotEmpty())
            onNodeWithTag(hidden).assertDoesNotExist()
        }
    }

    @Test fun playlists() = check(LayoutScreen.PLAYLISTS, "playlist-card", "playlist-row") { PlaylistsSection(it, {}, 800.dp, SectionBar("Library", null)) }
    @Test fun subscriptions() = check(LayoutScreen.SUBSCRIPTIONS, "channel-cell", "channel-row") { SubscriptionsScreen(it, onManageGroups = {}, onBack = {}) }
    @Test fun groups() = check(LayoutScreen.GROUPS, "group-card", "group-row") { GroupsScreen(it, onEdit = {}, onBack = {}) }

    @Test fun openPlaylistHasLayoutButton() = runComposeUiTest {
        val lib = seeded(LayoutScreen.PLAYLISTS, FeedDensity.AUTO)
        val title = runBlocking { getString(Res.string.layout_title) }
        setContent { TestHost(lib) { PlaylistsSection(lib, {}, 800.dp, SectionBar("Library", null)) } }
        waitForIdle()
        onNode(hasContentDescription("Road trip", substring = true)).performClick()
        waitForIdle()
        onNodeWithContentDescription(title).assertExists()
    }
}
