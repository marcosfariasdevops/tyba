package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionSearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_duplicate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_keys_trigger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchKeysSettingsTest : UiTest() {
    // why: installing a JS extension needs signing keys from :core:sharedLogic tests, so the sections take the sources directly
    private val sources = listOf(
        BrowseSource("a.ext", null, "Alpha", null, setOf(Capability.SEARCH)),
        BrowseSource("b.ext", null, "Beta", null, setOf(Capability.SEARCH)),
    )

    @Test
    fun triggerIsStored() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsGroup {
                    val keys by remember { sectionSearchKeys(graph).keys() }.collectAsState(SearchKeys())
                    val scope = rememberCoroutineScope()
                    SearchKeysSection(null, sources, keys) { scope.launch { graph.prefs.set(SearchTriggerPref, it) } }
                }
            }
        }
        onNodeWithText(runBlocking { getString(CoreRes.string.search_keys_trigger) }).performClick()
        onAllNodesWithText(":").onLast().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SearchTriggerPref).first() } == ":" }
    }

    @Test
    fun keyIsEditedOnTheExtensionsPage() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsGroup {
                    val keys by remember { sectionSearchKeys(graph).keys() }.collectAsState(SearchKeys())
                    val scope = rememberCoroutineScope()
                    SearchKeyRows("a.ext", sources, keys) { source, key -> scope.launch { graph.prefs.set(searchKeyPref(source), key) } }
                }
            }
        }
        onNodeWithTag("search-key-b.ext").assertDoesNotExist()
        onNodeWithTag("search-key-a.ext").performClick()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zz")
        onNodeWithText(runBlocking { getString(CoreRes.string.common_save) }).performClick()
        waitUntil { runBlocking { graph.browse.searchKeyOverrides().first() } == mapOf("a.ext" to "zz") }
    }

    @Test
    fun aKeyAnotherSourceHasIsFlagged() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(searchKeyPref("b.ext"), "zz") }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsGroup {
                    val keys by remember { sectionSearchKeys(graph).keys() }.collectAsState(SearchKeys())
                    val scope = rememberCoroutineScope()
                    SearchKeyRows("a.ext", sources, keys) { source, key -> scope.launch { graph.prefs.set(searchKeyPref(source), key) } }
                }
            }
        }
        onNodeWithTag("search-key-a.ext").performClick()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zz")
        onNodeWithText(runBlocking { getString(Res.string.search_keys_duplicate, "Beta") }).assertExists()
        assertEquals(mapOf("b.ext" to "zz"), runBlocking { graph.browse.searchKeyOverrides().first() })
    }
}
