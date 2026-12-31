package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_normalize_volume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_skip_silence
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlaybackFilterSettingsTest : UiTest() {
    private val filters = runBlocking { listOf(getString(CoreRes.string.playback_skip_silence), getString(CoreRes.string.playback_normalize_volume)) }

    @Test fun aPlayerWithAudioFiltersOffersThem() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { PlaybackSection(testSettingsModel(graph), null) } }
        for (name in filters) onNode(hasText(name)).assertExists()
    }

    @Test fun aPlayerWithoutThemOffersNoSwitch() = runComposeUiTest {
        val graph = testGraph()
        val model = object : SettingsModel by testSettingsModel(graph) {
            override val offersAudioFilters = false
        }
        setContent { TestHost(graph) { PlaybackSection(model, null) } }
        for (name in filters) onNode(hasText(name)).assertDoesNotExist()
    }
}
