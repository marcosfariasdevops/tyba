package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_add_repo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_follows_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_import_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_install_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_library_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_restore_backup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_search_explore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_url_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_title
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** The first-run empty states (docs/ui.md): each says what is missing and offers the next step. */
@OptIn(ExperimentalTestApi::class)
class EmptyStatesTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.press(r: StringResource) {
        awaitText(s(r))
        onNodeWithText(s(r)).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.go(destination: StringResource) {
        val item = hasText(s(destination)) and hasClickAction()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(item).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(item).onFirst().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.onBrowse() = waitUntil(timeoutMillis = 15_000) { onAllNodes(hasText(s(Res.string.nav_browse)) and isSelected()).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.app(graph: TestGraph = testGraph()) = setContent { TestApp(graph, testPlayerUi(graph)) }

    private fun withASource() = testGraph().also {
        runBlocking {
            it.db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            it.db.extensions().upsertInstalled(InstalledExtension("harbor.shows", LOCAL_REPO, "Harbor Shows", "1", "{}", "", "sig", 0))
        }
    }

    @Test fun theFeedWithNoSourceOffersExtensions() = runComposeUiTest(400, 800) {
        app()
        awaitText(s(Res.string.empty_feed_no_sources_title))
        press(Res.string.empty_install_extensions)
        awaitText(s(CoreRes.string.ext_add_title))
    }

    @Test fun theFeedWithNoSourceOffersTheImportOfSubscriptions() = runComposeUiTest(400, 800) {
        app()
        press(Res.string.empty_import_subscriptions)
        awaitText(s(Setting.dataImport.title))
    }

    @Test fun theFeedWithSourcesAndNothingFollowedOffersExplore() = runComposeUiTest(400, 800) {
        app(withASource())
        awaitText(s(Res.string.empty_feed_no_follows_title))
        press(Res.string.empty_search_explore)
        onBrowse()
    }

    @Test fun exploreWithNoSourceOffersExtensions() = runComposeUiTest(400, 800) {
        app()
        go(Res.string.nav_browse)
        awaitText(s(Res.string.empty_sources_title))
        press(Res.string.empty_install_extensions)
        awaitText(s(CoreRes.string.ext_add_title))
    }

    @Test fun exploreWithNoSourceOffersARepository() = runComposeUiTest(400, 800) {
        app()
        go(Res.string.nav_browse)
        press(Res.string.empty_add_repo)
        awaitText(s(Res.string.ext_repo_url_label))
    }

    @Test fun anEmptyLibraryOffersARestore() = runComposeUiTest(400, 800) {
        app()
        go(Res.string.nav_library)
        awaitText(s(Res.string.empty_library_title))
        press(Res.string.empty_restore_backup)
        awaitText(s(Setting.dataRestore.title))
    }

    @Test fun anEmptyAllWorksPageOffersExplore() = runComposeUiTest(400, 800) {
        app()
        go(Res.string.nav_library)
        onNodeWithTag("library-tile-WORKS").performClick()
        waitForIdle()
        awaitText(s(Res.string.empty_library_title))
        press(Res.string.empty_search_explore)
        onBrowse()
    }

    @Test fun aLibraryWithSomethingPlayedIsNotCalledEmpty() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.history.recordProgress(PlayItem("x", "v", ContentType.VIDEO, "Tide Tables", "https://x/v.mp4"), 600_000, 600_000, live = false) }
        app(graph)
        go(Res.string.nav_library)
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("library-tile-WORKS").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(s(Res.string.empty_library_title)).assertDoesNotExist()
    }
}
