package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_channels
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_copy
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_delete
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_view_channels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testGroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionList
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.label
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_edit
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** A right click opens the item's overflow menu at the pointer (#485): the same items, and the item's own click does not fire. */
@OptIn(ExperimentalTestApi::class)
class ContextMenusTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.counts(items: List<String>) = items.map { onAllNodesWithText(it).fetchSemanticsNodes().size }

    /** [open] makes the menu appear: each of [items] is then on screen once more than before. */
    private fun ComposeUiTest.opens(items: List<String>, open: () -> Unit) {
        val before = counts(items)
        open()
        waitForIdle()
        assertEquals(before.map { it + 1 }, counts(items))
    }

    /**
     * Shows [content] twice over a library [seed]ed first: a right click on the [entry] opens [items] and [clicked] stays false, then the
     * [more] button opens the same [items].
     */
    private fun check(
        items: List<String>,
        seed: suspend (TestGraph, TybaDatabase) -> Unit,
        content: @Composable (TestGraph, NavState) -> Unit,
        ready: ComposeUiTest.() -> Unit,
        entry: ComposeUiTest.() -> SemanticsNodeInteraction,
        more: ComposeUiTest.() -> SemanticsNodeInteraction,
        width: Int = 1000,
        clicked: ComposeUiTest.(NavState) -> Boolean,
    ) {
        for (viaRightClick in listOf(true, false)) {
            runComposeUiTest(width, 2000) {
                val db = testDatabase()
                val lib = testGraph(db).also { runBlocking { seed(it, db) } }
                val stack = NavState()
                setContent { TestHost(lib, shell = testShell(stack = stack)) { content(lib, stack) } }
                ready()
                val was = clicked(stack)
                if (viaRightClick) {
                    opens(items) { entry().performMouseInput { rightClick() } }
                    assertEquals(was, clicked(stack))
                } else {
                    opens(items) { more().performClick() }
                }
            }
        }
    }

    private fun playlist(tag: String, density: FeedDensity) = check(
        listOf(s(Res.string.folders_pick), s(Res.string.playlists_rename), s(Res.string.playlists_delete)),
        { lib, _ ->
            lib.playlistRepository.createPlaylist("Road trip")
            lib.prefs.set(LayoutScreen.PLAYLISTS.pref, density)
        },
        { _, _ -> PlaylistsScreen({}, 800.dp, SectionBar("Library", null)) },
        // why: the playlist list loads on its own
        { waitUntilAtLeastOneExists(hasTestTag(tag), 10_000) },
        { onNode(hasTestTag(tag) and hasContentDescription("Road trip", substring = true)) },
        { onNode(hasContentDescription(s(CoreRes.string.common_more)) and hasAnyAncestor(hasTestTag(tag) and hasContentDescription("Road trip", substring = true))) },
        clicked = { onAllNodes(hasContentDescription(s(CoreRes.string.feed_view))).fetchSemanticsNodes().isNotEmpty() },
    )

    @Test fun aPlaylistCardOpensItsMenuOnARightClick() = playlist("playlist-card", FeedDensity.AUTO)

    @Test fun aPlaylistRowOpensItsMenuOnARightClick() = playlist("playlist-row", FeedDensity.LIST)

    private val rows = hasTestTag("group-row") or hasTestTag("group-card")

    private fun groups(items: List<String>, last: Boolean) = check(
        items,
        { lib, db ->
            lib.groups.create("Fun")
            // why: a category is a group the auto-grouping made; the grouping itself needs fetched channels, so the row is written directly
            lib.prefs.set(AutoCategoryPref, true)
            db.groups().insert(Group(name = "News", position = 9, autoCategory = "News"))
        },
        { lib, _ -> GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(lib)) },
        { waitUntilAtLeastOneExists(rows) },
        { onAllNodes(rows).let { if (last) it.onLast() else it.onFirst() } },
        { onAllNodes(hasContentDescription(s(CoreRes.string.common_more))).let { if (last) it.onLast() else it.onFirst() } },
        width = 400,
        clicked = { onAllNodes(hasTestTag("group-editor-list") or isDialog()).fetchSemanticsNodes().isNotEmpty() },
    )

    @Test fun aGroupEntryOpensItsMenuOnARightClick() = groups(listOf(s(CoreRes.string.groups_edit), s(SubscriptionsRes.string.groups_view_channels), s(SubscriptionsRes.string.groups_delete)), last = false)

    @Test fun aCategoryEntryOpensItsMenuOnARightClick() = groups(listOf(s(SubscriptionsRes.string.groups_category_copy), s(SubscriptionsRes.string.groups_category_channels)), last = true)

    @Test fun aTrackedWorkCardOpensItsStatusMenuOnARightClick() = check(
        TrackStatus.entries.map { s(it.label(ContentType.VIDEO)) },
        { lib, _ -> lib.tracking.save(TrackedWork("x", "a", ContentType.VIDEO, "Alpha", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1)) },
        { _, _ -> TrackingScreen(CollectionList(TrackStatus.CURRENT), 800.dp, SectionBar("Library", null), onPlay = {}, onTag = {}) },
        // why: the tracked list loads on its own
        { waitUntilAtLeastOneExists(hasTestTag("tracked-card"), 10_000) },
        { onNodeWithTag("tracked-card") },
        { onNode(hasContentDescription(s(CoreRes.string.common_more_options)) and hasAnyAncestor(hasTestTag("tracked-card"))) },
        clicked = { it.shown.size > 1 },
    )
}
