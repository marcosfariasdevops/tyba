package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.USAGE_DAYS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_address_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_address_own
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_addresses_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_pages_since
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_remove_instance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_unused_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_asked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_checks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookie_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookies
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookies_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_early
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_early_used
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_last_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_last_yesterday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_not_asked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_opened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_record
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_record_requests
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_times
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_yesterday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_since
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private val FIRST_DAY = LocalDate(2026, 5, 18)

/** Noon of the [n]th day of the tests where the device is, away from midnight and from a change of the clocks. */
private fun noon(n: Int): Long = FIRST_DAY.plus(n, DateTimeUnit.DAY).atStartOfDayIn(systemTimeZone()).plus(12.hours).toEpochMilliseconds()

/** What an extension used and the addresses it may reach, on its page in Settings (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class ExtensionUsesUiTest : UiTest() {
    private var now = noon(0)

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun p(r: PluralStringResource, n: Int) = runBlocking { getPluralString(r, n, n) }

    private fun TestGraph.uses(host: String, vararg uses: ExtensionUse) = get<ExtensionUsageRepository>().record("harbor", host, uses.toSet())

    private suspend fun TestGraph.cookies(expiresAt: List<Long?>) = prefs.set(webViewCookiesPref("harbor"), expiresAt.mapIndexed { i, at -> WebViewCookie("c$i", "v", "harbor.example", expiresAtMillis = at) })

    /** Opens the page of an extension with [capabilities] on day [today] over what [seed] did from day 0 on. */
    private fun page(
        capabilities: String = """"search","webview"""",
        today: Int = 1,
        wide: Boolean = false,
        seed: suspend TestGraph.() -> Unit = {},
        dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
        block: ComposeUiTest.(TestGraph) -> Unit,
    ) = runComposeUiTest(if (wide) 1000 else 400, 1600) {
        val graph = testFixture(newGraph = { d, _ -> coreTestGraph(db = d, clock = { now }, defaultDispatcher = dispatcher) }).graph
        runBlocking {
            val manifest = """{"id":"harbor","name":"Harbor Comics","version":"1.2.0","minApi":"2.0.0","audience":"general","userDomains":true,"domains":["harbor.example","img.harbor.example"],""" +
                """"capabilities":[$capabilities],"settings":[{"key":"server","type":"server","title":"Server"}]}"""
            graph.db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            graph.db.extensions().upsertInstalled(InstalledExtension("harbor", LOCAL_REPO, "Harbor Comics", "1.2.0", manifest, "", "", 0))
            graph.get<ExtensionUsageRepository>().startAndPrune()
            graph.seed()
        }
        now = noon(today)
        requestedExtensionPage.value = null
        setContent { TestHost(graph, shell = testShell(expanded = wide)) { SettingsPage { ExtensionSettingsScreen(SettingsSection.INSTALLED) } } }
        openInstalledExtension("Harbor Comics")
        // why: the page's own state comes from the database, on the real Main dispatcher and not the test's clock
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(Res.string.ext_addresses_title)).fetchSemanticsNodes().isNotEmpty() }
        block(graph)
    }

    private fun ComposeUiTest.waitForText(text: String, substring: Boolean = false) = waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.used(title: StringResource): SemanticsNodeInteraction = onNode(hasText(s(title)) and hasAnyAncestor(hasTestTag("ext-used")))

    private fun ComposeUiTest.address(host: String): SemanticsNodeInteraction = onNode(hasText(host) and hasAnyAncestor(hasTestTag("ext-addresses")))

    @Test fun eachUseSaysHowMuchAndWhen() = page(seed = {
        repeat(3) { uses("harbor.example", ExtensionUse.HIDDEN_PAGE) }
        now = noon(1)
        uses("img.harbor.example", ExtensionUse.HIDDEN_PAGE, ExtensionUse.INIT_SCRIPT)
        now = noon(0)
        repeat(2) { uses("harbor.example", ExtensionUse.BROWSER_CHECK) }
        cookies(listOf(null, noon(2), noon(0)))
    }) {
        waitForText(p(Res.plurals.ext_use_cookie_count, 2), substring = true)
        val today = s(Res.string.ext_use_last_today, clockTime(noon(1)))
        used(Res.string.ext_use_browser).assertTextContains("${p(Res.plurals.ext_use_opened, 4)} · $today").assertHasClickAction()
        used(Res.string.ext_use_checks).assertTextContains("${p(Res.plurals.ext_use_times, 2)} · ${s(Res.string.ext_use_last_yesterday, clockTime(noon(0)))}").assertHasNoClickAction()
        used(Res.string.ext_use_cookies).assertTextContains("${p(Res.plurals.ext_use_cookie_count, 2)} · ${s(Res.string.ext_use_cookies_here)}").assertHasClickAction()
        used(Res.string.ext_use_early).assertTextContains("${s(Res.string.ext_use_early_used)} · $today").assertHasNoClickAction()
        used(Res.string.ext_use_record).assertDoesNotExist()
        onNodeWithText(s(Res.string.ext_use_note)).assertExists()
    }

    @Test fun aWidePageShowsHowMuchAtTheEndOfTheRow() = page(wide = true, seed = { uses("harbor.example", ExtensionUse.HIDDEN_PAGE) }) {
        waitForText(p(Res.plurals.ext_use_opened, 1))
        used(Res.string.ext_use_browser).assertTextContains(p(Res.plurals.ext_use_opened, 1)).assertTextContains(s(Res.string.ext_use_last_yesterday, clockTime(noon(0))))
    }

    @Test fun whatDidNotHappenIsNotListedAsUsed() = page {
        waitForText(s(Res.string.ext_used_nothing))
        listOf(Res.string.ext_use_browser, Res.string.ext_use_checks, Res.string.ext_use_cookies, Res.string.ext_use_early).forEach { onNodeWithText(s(it)).assertDoesNotExist() }
        onNodeWithText(s(Res.string.ext_unused_title)).assertExists()
        onNodeWithText(s(Res.string.ext_use_record)).assertTextContains(s(Res.string.ext_use_not_asked)).assertHasNoClickAction()
    }

    @Test fun recordingMovesToWhatItUsedOnceAsked() = page(seed = { uses("harbor.example", ExtensionUse.HIDDEN_PAGE, ExtensionUse.INTERCEPT) }) {
        waitForText(s(Res.string.ext_use_record))
        used(Res.string.ext_use_record).assertTextContains(p(Res.plurals.ext_use_asked, 1), substring = true).assertTextContains(s(Res.string.ext_use_record_requests))
        onNodeWithText(s(Res.string.ext_unused_title)).assertDoesNotExist()
    }

    @Test fun theHeadingHasTheStartUntilAllItsDaysWereCounted() {
        val since = s(Res.string.ext_used_since, localizedDate(FIRST_DAY, TextLength.MEDIUM))
        val days = s(Res.string.ext_used_days, USAGE_DAYS)
        page(today = USAGE_DAYS - 1) {
            waitForText(since)
            onNodeWithText(days).assertDoesNotExist()
        }
        now = noon(0)
        page(today = USAGE_DAYS) {
            waitForText(days)
            onNodeWithText(since).assertDoesNotExist()
        }
    }

    @Test fun anExtensionWithoutTheHiddenBrowserHasOnlyItsAddresses() = page(capabilities = """"search"""", seed = { cookies(listOf(null)) }) {
        address("harbor.example").assertExists()
        listOf(s(Res.string.ext_used_since, localizedDate(FIRST_DAY, TextLength.MEDIUM)), s(Res.string.ext_unused_title), s(Res.string.ext_use_note), s(Res.string.ext_use_cookies)).forEach { onNodeWithText(it).assertDoesNotExist() }
    }

    @Test fun addressesSayWhoAddedThemAndOnlyTheUsersAreRemoved() = page(seed = {
        db.extensions().addGrants(listOf(Grant("harbor", "mirror.example")))
        prefs.set(extensionSettingPref("harbor", "server"), "https://nas.example:8096")
    }) { graph ->
        waitForText("nas.example")
        address("harbor.example").assertTextContains(s(Res.string.ext_address_own))
        address("mirror.example").assertTextContains(s(Res.string.ext_address_added))
        address("nas.example").assertTextContains(s(Res.string.ext_address_added))
        val remove = s(Res.string.ext_remove_instance)
        assertEquals(1, onAllNodesWithContentDescription(remove).fetchSemanticsNodes().size)
        onNodeWithContentDescription(remove).performScrollTo().performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText("mirror.example").fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList(), runBlocking { graph.db.extensions().grantsOf("harbor") })
    }

    @Test fun theHiddenBrowserListsItsHostsAndClearsTheSession() = page(seed = {
        repeat(2) { uses("harbor.example", ExtensionUse.HIDDEN_PAGE) }
        now = noon(1)
        uses("img.harbor.example", ExtensionUse.HIDDEN_PAGE)
        cookies(listOf(null))
    }) { graph ->
        waitForText(p(Res.plurals.ext_use_opened, 3), substring = true)
        used(Res.string.ext_use_browser).performScrollTo().performClick()
        onNodeWithTag("ext-hidden-browser").assertIsDisplayed()
        onNodeWithText(s(Res.string.ext_browser_pages_since, localizedDate(FIRST_DAY, TextLength.MEDIUM))).assertIsDisplayed()
        onNode(hasText(p(Res.plurals.ext_use_times, 2))).assertTextContains("harbor.example").assertTextContains(s(Res.string.ext_use_yesterday, clockTime(noon(0))))
        onNodeWithText(s(Res.string.ext_browser_scope)).assertExists()
        onNodeWithText(s(Res.string.ext_browser_clear)).performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { runBlocking { graph.prefs.prefValue(webViewCookiesPref("harbor")).isEmpty() } }
        onNodeWithTag("ext-hidden-browser").assertDoesNotExist()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(Res.string.ext_use_cookies)).fetchSemanticsNodes().isEmpty() }
        used(Res.string.ext_use_browser).assertExists()
    }

    @Test fun theCookiesOpenTheSameDialog() = page(seed = { cookies(listOf(null)) }) {
        waitForText(s(Res.string.ext_use_cookies))
        used(Res.string.ext_use_cookies).performScrollTo().performClick()
        onNodeWithTag("ext-hidden-browser").assertIsDisplayed()
        onNodeWithText(s(Res.string.ext_browser_pages_since, localizedDate(FIRST_DAY, TextLength.MEDIUM))).assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.common_close)).performClick()
        onNodeWithTag("ext-hidden-browser").assertDoesNotExist()
    }
}
