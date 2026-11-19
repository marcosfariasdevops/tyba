package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.AUDIO_SETTING
import io.gitlab.marcosfariasdev.tyba.core.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class AudioSettingTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun picksOriginalThenAutomatic() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { LanguageSettings(library, SettingsSection.AUDIO) } }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_original)).performClick()
        waitUntil { runBlocking { library.prefValue(AudioLanguagePref) } == ORIGINAL_AUDIO }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_auto)).performClick()
        waitUntil { runBlocking { library.prefValue(AudioLanguagePref) } == "" }
        assertEquals("", runBlocking { library.prefValue(AudioLanguagePref) })
    }

    @Test
    fun showsPlayerPickByLanguage() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(AudioLanguagePref, "pt-BR") }
        setContent { TestHost(library) { LanguageSettings(library, SettingsSection.AUDIO) } }
        onNodeWithText(java.util.Locale.forLanguageTag("pt").getDisplayLanguage().replaceFirstChar { it.uppercase() }).assertExists()
    }
}
