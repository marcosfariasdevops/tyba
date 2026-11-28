package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeyOverrides
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_duplicate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_trigger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchKeysSettingsTest {
    // why: installing a JS extension needs signing keys from :sharedLogic tests, so the sections take the sources directly
    private val sources = listOf(
        BrowseSource("a.ext", null, "Alpha", null, setOf(Capability.SEARCH)),
        BrowseSource("b.ext", null, "Beta", null, setOf(Capability.SEARCH)),
    )

    @Test
    fun triggerIsStored() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsGroup { SearchKeysSection(library, null, sources) } } }
        onNodeWithText(runBlocking { getString(Res.string.search_keys_trigger) }).performClick()
        onAllNodesWithText(":").onLast().performClick()
        waitUntil { runBlocking { library.pref(SearchTriggerPref).first() } == ":" }
    }

    @Test
    fun keyIsEditedOnTheExtensionsPage() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsGroup { SearchKeyRows(library, "a.ext", sources) } } }
        onNodeWithTag("search-key-b.ext").assertDoesNotExist()
        onNodeWithTag("search-key-a.ext").performClick()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zz")
        onNodeWithText(runBlocking { getString(Res.string.common_save) }).performClick()
        waitUntil { runBlocking { library.searchKeyOverrides().first() } == mapOf("a.ext" to "zz") }
    }

    @Test
    fun aKeyAnotherSourceHasIsFlagged() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(searchKeyPref("b.ext"), "zz") }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsGroup { SearchKeyRows(library, "a.ext", sources) } } }
        onNodeWithTag("search-key-a.ext").performClick()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zz")
        onNodeWithText(runBlocking { getString(Res.string.search_keys_duplicate, "Beta") }).assertExists()
        assertEquals(mapOf("b.ext" to "zz"), runBlocking { library.searchKeyOverrides().first() })
    }
}
