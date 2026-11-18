package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.Animations
import io.gitlab.marcosfariasdev.tyba.core.library.animations
import io.gitlab.marcosfariasdev.tyba.core.library.highContrast
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AccessibilitySettingsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun settingsSection() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { AccessibilitySettings(library, null) } }
        onNodeWithText(s(Res.string.a11y_high_contrast)).assertExists()
        onNodeWithText(s(Res.string.a11y_animations)).assertExists()
        assertEquals(listOf(SettingsSection.ACCESSIBILITY), SettingsCategory.ACCESSIBILITY.sections)
    }
}
