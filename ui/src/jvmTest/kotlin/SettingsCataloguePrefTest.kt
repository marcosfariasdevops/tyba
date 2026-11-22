package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.prefState
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.player.SkipSilencePref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
    fun theGenericSwitchShowsTheStoredValueOnItsFirstFrameAndToggleWritesIt() = runComposeUiTest {
        val library = testLibrary()
        runBlocking {
            library.set(SkipSilencePref, true)
            library.prefState(SkipSilencePref).first { it }
        }
        setContent { TestHost(library) { SwitchRow(Setting.playbackSkipSilence, library) } }
        onNode(isToggleable()).assertIsOn()
        onNode(isToggleable()).performClick()
        waitUntil { !runBlocking { library.pref(SkipSilencePref).first() } }
        onNode(isToggleable()).assertIsOff()
    }
}
