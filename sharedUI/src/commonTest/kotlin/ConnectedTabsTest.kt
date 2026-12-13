package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.player.ConnectedTab
import io.gitlab.marcosfariasdev.tyba.sharedui.player.ConnectedTabs
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ConnectedTabsTest {
    @Test
    fun eachButtonIsOneTabSelectedOrNotWithoutAnOnOffState() = runComposeUiTest {
        setContent {
            var picked by remember { mutableIntStateOf(0) }
            ConnectedTabs(listOf(ConnectedTab("Description", Icons.Default.Description), ConnectedTab("Comments", Icons.Default.Description)), picked, { picked = it })
        }
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val noToggle = SemanticsMatcher.keyNotDefined(SemanticsProperties.ToggleableState)
        onNodeWithContentDescription("Description").assert(tab).assert(noToggle).assertIsSelected()
        onNodeWithContentDescription("Comments").assert(tab).assert(noToggle).assertIsNotSelected().performClick()
        onNodeWithContentDescription("Comments").assertIsSelected()
        onNodeWithContentDescription("Description").assertIsNotSelected()
    }
}
