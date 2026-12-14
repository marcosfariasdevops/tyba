package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseInlineError
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseIssue
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.CatalogView
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.ShelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.SourcePageBody
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.TypeHome
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.cleanErrorMessage
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.typeFailedSources
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** Unit and UI tests for Browse error formatting, grouping, setup actions, and type filtering. */
@OptIn(ExperimentalTestApi::class)
class BrowseErrorsTest {
    private val rssErr = "Error: RSS: add the address of a podcast feed in this extension's settings\n" +
        "    at configuredFeeds (rss.js:187:63)\n    at feeds (rss.js:268:42)\n    at <anonymous> (prelude.js:33:47)\n    at <eval> (call.js:1:17)"
    private val jellyfinErr = "Error: Jellyfin: set the server address, user name and password in this extension's settings\n" +
        "    at config (jellyfin.js:48:59)\n    at feeds (jellyfin.js:191:21)\n    at <eval> (call.js:1:17)"
    private val opdsErr = "Error: OPDS: set the catalog address in this extension's settings\n" +
        "    at config (opds.js:237:34)\n    at <eval> (call.js:1:17)"
    private val plexErr = "Error: plex: set your Plex token in the extension settings\n" +
        "    at target (plex.js:35:32)\n    at <eval> (call.js:1:17)"
    private val networkErr = "TypeError: Network request failed\n    at fetchFeed (ext.js:12:4)\n    at <eval> (call.js:1:17)"

    @Test fun cleanErrorMessageDropsStacksJsPrefixesAndRedundantSourceNames() {
        assertEquals(
            "RSS: add the address of a podcast feed in this extension's settings",
            cleanErrorMessage(rssErr, "Podcast feeds"),
        )
        assertEquals(
            "Set the server address, user name and password in this extension's settings",
            cleanErrorMessage(jellyfinErr, "Jellyfin"),
        )
        assertEquals(
            "Set the catalog address in this extension's settings",
            cleanErrorMessage(opdsErr, "OPDS catalog"),
        )
        assertEquals(
            "Set your Plex token in the extension settings",
            cleanErrorMessage(plexErr, "Plex"),
        )
        assertEquals("Network request failed", cleanErrorMessage(networkErr))
        assertEquals("HTTP 400", cleanErrorMessage("HTTP 400", "Beta"))
        assertEquals("at foo (bar.js:1:2)", cleanErrorMessage("    at foo (bar.js:1:2)"))
    }

    @Test fun typeFailedSourcesFiltersByActiveTypeAndKeepsUntyped() {
        val okVideo = CatalogSource("ok", setOf(ContentType.VIDEO), listOf(CatalogSection("s", "S", ContentType.VIDEO)), null)
        val badVideo = CatalogSource("v", setOf(ContentType.VIDEO), null, "HTTP 500")
        val badBook = CatalogSource("b", setOf(ContentType.BOOK), null, "HTTP 500")
        val badUntyped = CatalogSource("u", emptySet(), null, "timeout")
        val result = typeFailedSources(ContentType.VIDEO, listOf(okVideo, badVideo, badBook, badUntyped))
        assertEquals(listOf("v", "u"), result.map { it.key })
    }

    @Test fun singleSetupIssueShowsCleanedMessageAndOpensSettings() = runDesktopComposeUiTest(400, 800) {
        val opened = mutableListOf<String>()
        val issue = BrowseIssue("jellyfin", "Jellyfin", null, jellyfinErr, needsSetup = true)
        setContent {
            TestHost(testLibrary()) {
                BrowseSourceNotices(listOf(issue), onOpenSettings = { opened += it })
            }
        }
        onNodeWithTag("browse-setup-card").assertExists()
        onNodeWithText("Jellyfin").assertExists()
        onNodeWithText("Set the server address, user name and password in this extension's settings").assertExists()
        onNode(hasText("jellyfin.js", substring = true)).assertDoesNotExist()
        onNodeWithTag("browse-setup-action-jellyfin").performClick()
        assertEquals(listOf("jellyfin"), opened)
    }

    @Test fun multipleSetupIssuesCollapseByDefaultAndExpandOnClick() = runDesktopComposeUiTest(400, 800) {
        val opened = mutableListOf<String>()
        val issues = listOf(
            BrowseIssue("jellyfin", "Jellyfin", null, jellyfinErr, needsSetup = true),
            BrowseIssue("plex", "Plex", null, plexErr, needsSetup = true),
        )
        setContent {
            TestHost(testLibrary()) {
                BrowseSourceNotices(issues, onOpenSettings = { opened += it })
            }
        }
        onNodeWithText("2 sources need setup").assertExists()
        onNodeWithText("Jellyfin, Plex").assertExists()
        onNodeWithTag("browse-setup-action-jellyfin").assertDoesNotExist()
        onNodeWithTag("browse-setup-header").performClick()
        waitForIdle()
        onNodeWithTag("browse-setup-action-jellyfin").assertExists()
        onNodeWithTag("browse-setup-action-plex").performClick()
        assertEquals(listOf("plex"), opened)
    }

    @Test fun singleErrorIssueHidesStackUntilDetailsAndRetries() = runDesktopComposeUiTest(400, 800) {
        val retried = mutableListOf<String>()
        val issue = BrowseIssue("ext", "Example", null, networkErr, needsSetup = false)
        setContent {
            TestHost(testLibrary()) {
                BrowseSourceNotices(listOf(issue), onOpenSettings = {}, onRetry = { retried += it })
            }
        }
        onNodeWithTag("browse-error-card").assertExists()
        onNodeWithText("Could not load Example").assertExists()
        onNodeWithText("Network request failed").assertExists()
        onNode(hasText("ext.js:12:4", substring = true)).assertDoesNotExist()
        onNodeWithTag("browse-error-retry-ext").performClick()
        assertEquals(listOf("ext"), retried)
        onNodeWithTag("browse-error-details-ext").performClick()
        onNodeWithTag("browse-error-dialog").assertExists()
        onNodeWithTag("browse-error-copy").assertExists()
        onNode(hasText("ext.js:12:4", substring = true)).assertExists()
    }

    @Test fun multipleErrorIssuesCollapseRetryAllAndExpand() = runDesktopComposeUiTest(400, 800) {
        val retried = mutableListOf<String>()
        val issues = listOf(
            BrowseIssue("a", "Alpha", null, "HTTP 500", needsSetup = false),
            BrowseIssue("b", "Beta", null, networkErr, needsSetup = false),
        )
        setContent {
            TestHost(testLibrary()) {
                BrowseSourceNotices(issues, onOpenSettings = {}, onRetry = { retried += it })
            }
        }
        onNodeWithText("2 sources could not load").assertExists()
        onNodeWithText("Alpha, Beta").assertExists()
        onNodeWithTag("browse-error-details-a").assertDoesNotExist()
        onNodeWithTag("browse-error-retry-all").performClick()
        assertEquals(listOf("a", "b"), retried)
        onNodeWithTag("browse-error-header").performClick()
        waitForIdle()
        onNodeWithTag("browse-error-details-a").assertExists()
        onNodeWithTag("browse-error-details-b").assertExists()
    }

    @Test fun browseInlineErrorCoversSetupAndFailureModes() = runDesktopComposeUiTest(400, 800) {
        var setupClicks = 0
        var retryClicks = 0
        setContent {
            TestHost(testLibrary()) {
                Column {
                    BrowseInlineError(
                        plexErr,
                        sourceName = "Plex",
                        needsSetup = true,
                        onOpenSettings = { setupClicks++ },
                        tag = "inline-setup",
                    )
                    BrowseInlineError(
                        networkErr,
                        sourceName = "Beta",
                        needsSetup = false,
                        onRetry = { retryClicks++ },
                        tag = "inline-error",
                    )
                }
            }
        }
        onNodeWithTag("inline-setup-setup").performClick()
        assertEquals(1, setupClicks)
        onNodeWithText("Could not load Beta").assertExists()
        onNodeWithTag("inline-error-retry").performClick()
        assertEquals(1, retryClicks)
        onNodeWithTag("inline-error-details").performClick()
        onNodeWithTag("inline-error-dialog").assertExists()
    }

    @Test fun typeHomeFiltersNoticesByTypeAndMarksFailedSourceTiles() = runDesktopComposeUiTest(400, 800) {
        val videoSetup = CatalogSource("jellyfin", setOf(ContentType.VIDEO), null, jellyfinErr, needsSetup = true)
        val videoFailed = CatalogSource("broken", setOf(ContentType.VIDEO), null, "HTTP 502", needsSetup = false)
        val bookSetup = CatalogSource("opds", setOf(ContentType.BOOK), null, opdsErr, needsSetup = true)
        val untypedFailed = CatalogSource("untyped", emptySet(), null, "Error: timeout", needsSetup = false)
        val view = CatalogView(
            CatalogState(listOf(videoSetup, videoFailed, bookSetup, untypedFailed), listOf(ContentType.VIDEO, ContentType.BOOK), emptyList(), hidden = false),
            { MutableStateFlow(FeedState(loading = false)) },
            {},
            { _, _ -> },
        )
        val env = shelfEnv(400.dp, emptyList(), mapOf("jellyfin" to "Jellyfin", "broken" to "Broken", "opds" to "OPDS catalog", "untyped" to "Untyped"), emptyMap(), FeedDensity.AUTO) {}
        setContent {
            TestHost(testLibrary()) {
                TypeHome(view, ContentType.VIDEO, rememberLazyGridState(), env, {}, {})
            }
        }
        onNodeWithText("Needs setup").assertExists()
        onNodeWithText("Could not load").assertExists()
        onNodeWithText("2 sources could not load").assertExists()
        onNodeWithText("Broken, Untyped").assertExists()
        onNodeWithText("OPDS catalog").assertDoesNotExist()
    }

    @Test fun sourcePageBodyRendersSetupAndRetryErrorCards() = runDesktopComposeUiTest(400, 800) {
        val retried = mutableListOf<String>()
        val setupSource = CatalogSource("jellyfin", setOf(ContentType.VIDEO), null, jellyfinErr, needsSetup = true)
        val failedSource = CatalogSource("broken", setOf(ContentType.VIDEO), null, networkErr, needsSetup = false)
        val view = CatalogView(
            CatalogState(listOf(setupSource, failedSource), listOf(ContentType.VIDEO), emptyList(), hidden = false),
            { MutableStateFlow(FeedState(loading = false)) },
            {},
            { _, _ -> },
            retrySource = { retried += it },
        )
        val env = shelfEnv(400.dp, emptyList(), mapOf("jellyfin" to "Jellyfin", "broken" to "Broken"), emptyMap(), FeedDensity.AUTO) {}
        var source by mutableStateOf(setupSource)
        setContent {
            TestHost(testLibrary()) {
                SourcePageBody(view, source, rememberLazyGridState(), env) {}
            }
        }
        onNodeWithTag("source-error-jellyfin-setup").assertExists()
        onNodeWithText("Set the server address, user name and password in this extension's settings").assertExists()
        source = failedSource
        waitForIdle()
        onNodeWithTag("source-error-broken-retry").performClick()
        assertEquals(listOf("broken"), retried)
        onNodeWithTag("source-error-broken-details").performClick()
        onNodeWithTag("source-error-broken-dialog").assertExists()
    }
}
