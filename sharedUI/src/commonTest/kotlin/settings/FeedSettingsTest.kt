package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.AlsoNewPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_also_new
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedSettingsTest : UiTest() {
    // why: closing Also new in the Feed turns it off for good, and the way back was only in the Feed's View menu
    @Test fun alsoNewIsTurnedOffAndOnFromSettings() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { FeedSection(testSettingsModel(graph), null) } }
        val row = onNode(hasText(runBlocking { getString(CoreRes.string.feed_also_new) }) and isToggleable())
        row.assertIsOn().performClick()
        waitUntil { !runBlocking { graph.prefs.prefValue(AlsoNewPref) } }
        row.performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AlsoNewPref) } }
    }
}
