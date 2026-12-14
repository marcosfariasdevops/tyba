package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_thumbnails
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_low
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_quality_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_quality
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DataSaverSettingsTest {
    @Test
    fun downloadsAndDataHoldImagesAndMetered() = assertTrue(SettingsCategory.DATA.sections.containsAll(listOf(SettingsSection.IMAGES, SettingsSection.METERED)))

    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library, section: SettingsSection) = setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(section, {}, null, lock = null, onJoinWatch = {}) } }

    private fun ComposeUiTest.pick(tag: String, title: String, option: String) {
        onNodeWithTag(tag).performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(title)) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).performClick()
        // why: the dialog stops at its height cap, so an option can sit below the fold of its list
        onNodeWithTag("choice-list").performScrollToNode(hasText(option))
        onAllNodesWithText(option).onLast().performClick()
    }

    @Test
    fun imageQualityRowsWriteTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.IMAGES)
        ImageKind.entries.forEach { onNodeWithTag("image-quality-${it.name}").assertExists() }
        pick("image-quality-THUMBNAIL", str(Res.string.appearance_images_thumbnails), str(Res.string.appearance_quality_original))
        waitUntil { runBlocking { library.extensions.imagePrefs().first() }[ImageKind.THUMBNAIL] == ImageQuality.ORIGINAL }
    }

    @Test
    fun meteredVideoAndImagesOffWriteTheSettings() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.METERED)
        pick("metered-video", str(Res.string.datasaver_video), "360p")
        waitUntil { runBlocking { library.prefs.pref(MeteredQualityPref).first() } == Quality.Max(360) }
        onNodeWithTag("metered-images-off").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("metered-images-off")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { library.prefs.pref(MeteredImagesOffPref).first() } }
    }

    @Test
    fun defaultAudioQualityRowWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.QUALITY)
        pick("audio-quality", str(Res.string.playback_audio_quality), str(Res.string.appearance_quality_low))
        waitUntil { runBlocking { library.prefs.pref(AudioQualityPref).first() } == AudioQuality.LOW }
    }
}
