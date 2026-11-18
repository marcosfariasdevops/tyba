package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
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
        setContent { TestHost(library) { PlaybackSettings(library, SettingsSection.AUDIO) } }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_original)).performClick()
        waitUntil { runBlocking { library.db.settings().get(AUDIO_SETTING) } == ORIGINAL_AUDIO }
        onNodeWithText(s(Res.string.playback_audio)).performClick()
        onNodeWithText(s(Res.string.playback_audio_auto)).performClick()
        waitUntil { runBlocking { library.db.settings().get(AUDIO_SETTING) } == null }
        assertNull(runBlocking { library.db.settings().get(AUDIO_SETTING) })
    }

    @Test
    fun showsPlayerPickByLanguage() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.db.settings().put(Setting(AUDIO_SETTING, "pt-BR")) }
        setContent { TestHost(library) { PlaybackSettings(library, SettingsSection.AUDIO) } }
        onNodeWithText(java.util.Locale.forLanguageTag("pt").getDisplayLanguage().replaceFirstChar { it.uppercase() }).assertExists()
    }
}
