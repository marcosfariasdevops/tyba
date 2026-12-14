package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_animations
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_high_contrast
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.AccessibilitySettings
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AccessibilitySettingsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun settingsSection() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { AccessibilitySettings(testSettingsModel(library), null) } }
        onNodeWithText(s(Res.string.a11y_high_contrast)).assertExists()
        onNodeWithText(s(Res.string.a11y_animations)).assertExists()
        assertEquals(SettingsCategory.APPEARANCE, SettingsSection.ACCESSIBILITY.category)
    }
}
