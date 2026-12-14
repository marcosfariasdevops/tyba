package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsCataloguePrefTest {
    @Test
    fun noTwoEntriesEditTheSamePref() {
        val keys = Setting.all.mapNotNull { it.pref?.key }
        assertTrue(keys.isNotEmpty())
        assertEquals(keys.distinct(), keys, "entries sharing a pref key: ${keys.groupBy { it }.filterValues { it.size > 1 }.keys}")
    }

    @Test
    fun noEntryTextIsAFormatString() = runBlocking {
        val formats = Setting.all.flatMap { listOfNotNull(it.title, it.hint, it.searchHint, it.help) }.distinct()
            .filter { Regex("%\\d*\\$?[sd]").containsMatchIn(getString(it)) }.map { it.key }
        assertEquals(emptyList(), formats, "settings rows show these strings without their arguments")
    }

    @Test
    fun theGenericSwitchShowsTheStoredValueOnItsFirstFrameAndToggleWritesIt() = runComposeUiTest {
        val library = testLibrary()
        runBlocking {
            library.prefs.set(SkipSilencePref, true)
            library.prefs.prefState(SkipSilencePref).first { it }
        }
        setContent { TestHost(library) { SwitchRow(Setting.playbackSkipSilence, library.prefs) } }
        onNode(isToggleable()).assertIsOn()
        onNode(isToggleable()).performClick()
        waitUntil { !runBlocking { library.prefs.pref(SkipSilencePref).first() } }
        onNode(isToggleable()).assertIsOff()
    }
}
