package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.words
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsCataloguePrefTest : UiTest() {
    @Test
    fun noTwoEntriesEditTheSamePref() {
        val keys = Setting.all.mapNotNull { it.pref?.key }
        assertTrue(keys.isNotEmpty())
        assertEquals(keys.distinct(), keys, "entries sharing a pref key: ${keys.groupBy { it }.filterValues { it.size > 1 }.keys}")
    }

    @Test
    fun noEntryTextIsAFormatString() = runBlocking {
        val formats = Setting.all.flatMap { listOfNotNull(it.title, it.hint, it.searchHint, it.help, it.words, it.note, it.section.words) }.distinct()
            .filter { Regex("%\\d*\\$?[sd]").containsMatchIn(getString(it)) }.map { it.key }
        assertEquals(emptyList(), formats, "settings rows show these strings without their arguments")
    }

    @Test
    fun theGenericSwitchShowsTheStoredValueOnItsFirstFrameAndToggleWritesIt() = runComposeUiTest {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(SkipSilencePref, true)
            graph.prefs.prefState(SkipSilencePref).first { it }
        }
        setContent { TestHost(graph) { SwitchRow(Setting.playbackSkipSilence, graph.prefs) } }
        onNode(isToggleable()).assertIsOn()
        onNode(isToggleable()).performClick()
        waitUntil { !runBlocking { graph.prefs.pref(SkipSilencePref).first() } }
        onNode(isToggleable()).assertIsOff()
    }
}
