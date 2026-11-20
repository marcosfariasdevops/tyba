package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultAudioQuality
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DataSaverSettingsTest {
    @Test
    fun categoryHoldsImagesMeteredAndAutoload() = assertEquals(listOf(SettingsSection.IMAGES, SettingsSection.METERED, SettingsSection.AUTOLOAD), SettingsCategory.DATA_SAVER.sections)

    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library, section: SettingsSection) =
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, section, {}, null) } }

    private fun ComposeUiTest.pick(tag: String, title: String, option: String) {
        onNodeWithTag(tag).performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(title)) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).performClick()
        onAllNodesWithText(option).onLast().performClick()
    }

    @Test
    fun imageQualityRowsWriteTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.IMAGES)
        ImageKind.entries.forEach { onNodeWithTag("image-quality-${it.name}").assertExists() }
        pick("image-quality-THUMBNAIL", str(Res.string.appearance_images_thumbnails), str(Res.string.appearance_quality_original))
        waitUntil { runBlocking { library.imagePrefs().first() }[ImageKind.THUMBNAIL] == ImageQuality.ORIGINAL }
    }

    @Test
    fun meteredVideoAndImagesOffWriteTheSettings() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.METERED)
        pick("metered-video", str(Res.string.datasaver_video), "360p")
        waitUntil { runBlocking { library.pref(MeteredQualityPref).first() } == Quality.Max(360) }
        onNodeWithTag("metered-images-off").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("metered-images-off")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { library.pref(MeteredImagesOffPref).first() } }
    }

    @Test
    fun defaultAudioQualityRowWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.QUALITY)
        pick("audio-quality", str(Res.string.playback_audio_quality), str(Res.string.appearance_quality_low))
        waitUntil { runBlocking { library.defaultAudioQuality().first() } == AudioQuality.LOW }
    }
}
