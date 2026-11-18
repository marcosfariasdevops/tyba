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
class AccessibilityDialogTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun dialogWritesSettings() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { AccessibilityDialog(library) {} } }
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText(s(Res.string.a11y_title))).assertExists()
        onNodeWithText(s(Res.string.a11y_high_contrast)).performClick()
        waitUntil { runBlocking { library.highContrast().first() } }
        onNodeWithText(s(Res.string.a11y_animations_off)).performClick()
        waitUntil { runBlocking { library.animations().first() } == Animations.OFF }
        onNodeWithText(s(Res.string.a11y_animations_off)).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).assertIsOn()
        onNodeWithText(s(Res.string.a11y_animations_system)).performClick()
        waitUntil { runBlocking { library.animations().first() } == Animations.SYSTEM }
    }

    @Test
    fun buttonOnTopLevelBarsOnly() = runComposeUiTest {
        val library = testLibrary()
        val shell = testShell(rail = false)
        setContent { TestHost(library, shell = shell) { AppBar("x") } }
        onNodeWithContentDescription(s(Res.string.a11y_open)).performClick()
        assertTrue(shell.accessibilityOpen)
    }

    @Test
    fun noButtonOnSubScreen() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(rail = false)) { AppBar("x", onBack = {}) } }
        onNodeWithContentDescription(s(Res.string.a11y_open)).assertDoesNotExist()
    }

    @Test
    fun settingsSection() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { AccessibilitySettings(library, null) } }
        onNodeWithText(s(Res.string.a11y_high_contrast)).assertExists()
        onNodeWithText(s(Res.string.a11y_animations)).assertExists()
        assertEquals(listOf(SettingsSection.ACCESSIBILITY), SettingsCategory.ACCESSIBILITY.sections)
    }
}
