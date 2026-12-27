package io.gitlab.marcosfariasdev.tyba.sharedui.settings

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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_low
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_quality_original
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_thumbnails
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_video
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio_quality
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DataSaverSettingsTest : UiTest() {
    @Test
    fun downloadsAndStorageHoldImagesAndMetered() = assertTrue(SettingsCategory.DOWNLOADS.sections.containsAll(listOf(SettingsSection.IMAGES, SettingsSection.METERED)))

    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph, section: SettingsSection) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    private fun ComposeUiTest.pick(tag: String, title: String, option: String) {
        onNodeWithTag(tag).performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(title)) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).performClick()
        // why: the dialog stops at its height cap, so an option can sit below the fold of its list
        onNodeWithTag("choice-list").performScrollToNode(hasText(option))
        onAllNodesWithText(option).onLast().performClick()
    }

    @Test
    fun imageQualityRowsWriteTheSetting() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.IMAGES)
        ImageKind.entries.forEach { onNodeWithTag("image-quality-${it.name}").assertExists() }
        pick("image-quality-THUMBNAIL", str(CoreRes.string.appearance_images_thumbnails), str(SettingsRes.string.appearance_quality_original))
        waitUntil { runBlocking { graph.extensions.imagePrefs().first() }[ImageKind.THUMBNAIL] == ImageQuality.ORIGINAL }
    }

    @Test
    fun meteredVideoAndImagesOffWriteTheSettings() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.METERED)
        pick("metered-video", str(CoreRes.string.datasaver_video), "360p")
        waitUntil { runBlocking { graph.prefs.pref(MeteredQualityPref).first() } == Quality.Max(360) }
        onNodeWithTag("metered-images-off").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("metered-images-off")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { graph.prefs.pref(MeteredImagesOffPref).first() } }
    }

    @Test
    fun defaultAudioQualityRowWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.QUALITY)
        pick("audio-quality", str(CoreRes.string.playback_audio_quality), str(SettingsRes.string.appearance_quality_low))
        waitUntil { runBlocking { graph.prefs.pref(AudioQualityPref).first() } == AudioQuality.LOW }
    }
}
