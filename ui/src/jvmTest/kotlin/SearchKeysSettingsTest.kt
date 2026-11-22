package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeyOverrides
import io.gitlab.marcosfariasdev.tyba.core.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchKeysSettingsTest {
    // why: installing a JS extension needs signing keys from :core tests, so the section takes the sources directly
    private val sources = listOf(
        BrowseSource("a.ext", null, "Alpha", null, setOf(Capability.SEARCH)),
        BrowseSource("b.ext", null, "Beta", null, setOf(Capability.SEARCH)),
    )

    @Test
    fun triggerAndKeyAreStored() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SearchKeysSection(library, SettingsSection.SEARCH_KEYS, sources) } }
        onNode(hasClickAction() and hasText(runBlocking { getString(Res.string.search_keys_trigger) }).not() and hasAnyDescendant(hasText("!")), useUnmergedTree = true).performClick()
        onAllNodesWithText(":").onLast().performClick()
        waitUntil { runBlocking { library.pref(SearchTriggerPref).first() } == ":" }
        onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("search-key-a.ext")), useUnmergedTree = true).performTextInput("zz")
        waitUntil { runBlocking { library.searchKeyOverrides().first() } == mapOf("a.ext" to "zz") }
        assertEquals(":", runBlocking { library.pref(SearchTriggerPref).first() })
    }
}
