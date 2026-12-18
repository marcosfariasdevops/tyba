package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_audio_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_audio_original
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageEntryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AudioSettingTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun picksOriginalThenAutomatic() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.AUDIO, SettingsSection.AUDIO, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.playback_audio)).performClick()
        onNodeWithText(s(SettingsRes.string.playback_audio_original)).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AudioLanguagePref) } == ORIGINAL_AUDIO }
        onNodeWithText(s(CoreRes.string.playback_audio)).performClick()
        onNodeWithText(s(SettingsRes.string.playback_audio_auto)).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AudioLanguagePref) } == "" }
        assertEquals("", runBlocking { graph.prefs.prefValue(AudioLanguagePref) })
    }

    @Test
    fun showsAPlayerPickOutsideTheListByItsLanguage() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(AudioLanguagePref, "en-US") }
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.AUDIO, SettingsSection.AUDIO, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText("English").assertExists()
    }

    @Test
    fun showsARegionalPickAsItIs() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(AudioLanguagePref, "pt-BR") }
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.AUDIO, SettingsSection.AUDIO, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(languageEntryLabel("pt-BR")).assertExists()
    }
}
