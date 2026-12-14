package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_original
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AudioSettingTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun picksOriginalThenAutomatic() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { SectionContent(testSettingsModel(library), SettingsSection.AUDIO, SettingsSection.AUDIO) } }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_original)).performClick()
        waitUntil { runBlocking { library.prefs.prefValue(AudioLanguagePref) } == ORIGINAL_AUDIO }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_auto)).performClick()
        waitUntil { runBlocking { library.prefs.prefValue(AudioLanguagePref) } == "" }
        assertEquals("", runBlocking { library.prefs.prefValue(AudioLanguagePref) })
    }

    @Test
    fun showsAPlayerPickOutsideTheListByItsLanguage() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(AudioLanguagePref, "en-US") }
        setContent { TestHost(library) { SectionContent(testSettingsModel(library), SettingsSection.AUDIO, SettingsSection.AUDIO) } }
        onNodeWithText("English").assertExists()
    }

    @Test
    fun showsARegionalPickAsItIs() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(AudioLanguagePref, "pt-BR") }
        setContent { TestHost(library) { SectionContent(testSettingsModel(library), SettingsSection.AUDIO, SettingsSection.AUDIO) } }
        onNodeWithText(languageEntryLabel("pt-BR")).assertExists()
    }
}
