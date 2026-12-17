package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_animations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_high_contrast
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AccessibilitySettingsTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun settingsSection() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { AccessibilitySettings(testSettingsModel(graph), null) } }
        onNodeWithText(s(CoreRes.string.a11y_high_contrast)).assertExists()
        onNodeWithText(s(CoreRes.string.a11y_animations)).assertExists()
        assertEquals(SettingsCategory.APPEARANCE, SettingsSection.ACCESSIBILITY.category)
    }
}
