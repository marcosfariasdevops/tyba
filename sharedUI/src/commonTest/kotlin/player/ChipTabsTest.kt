package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material.icons.filled.Description
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ChipTabsTest : UiTest() {
    @Test
    fun eachChipIsOneTabSelectedOrNotWithoutAnOnOffState() = runComposeUiTest {
        setContent {
            var picked by remember { mutableIntStateOf(0) }
            ChipTabs(listOf(ChipTab("Description"), ChipTab("Comments")), picked, { picked = it })
        }
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val noToggle = SemanticsMatcher.keyNotDefined(SemanticsProperties.ToggleableState)
        onNodeWithContentDescription("Description").assert(tab).assert(noToggle).assertIsSelected()
        onNodeWithContentDescription("Comments").assert(tab).assert(noToggle).assertIsNotSelected().performClick()
        onNodeWithContentDescription("Comments").assertIsSelected()
        onNodeWithContentDescription("Description").assertIsNotSelected()
    }

    @Test
    fun aRowWiderThanItsPlaceStartsAtTheSelectedChip() = runComposeUiTest(300, 200) {
        val names = List(8) { "Section $it" }
        setContent { ChipTabs(names.map { ChipTab(it) }, 7, {}) }
        waitForIdle()
        onNodeWithContentDescription("Section 7").assertIsDisplayed()
        onNodeWithContentDescription("Section 0").assertIsNotDisplayed()
    }
}
