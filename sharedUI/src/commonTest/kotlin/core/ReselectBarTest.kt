package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test

/** Selecting the open place again takes its list to the top, where the bar that scrolled away with the list has to be too. */
@OptIn(ExperimentalTestApi::class)
class ReselectBarTest : UiTest() {
    @Test fun theBarThatScrolledAwayReturnsWhenItsPlaceIsSelectedAgain() = runComposeUiTest(700, 900) {
        val shell = testShell(stack = NavState().apply { switchTo(LibraryRoute) })
        setContent {
            TestHost(testGraph(), shell = shell) {
                val scroll = rememberBarScroll(place = LibraryRoute)
                Column(Modifier.fillMaxSize()) {
                    AppBar("Shelf", scroll = scroll)
                    LazyColumn(Modifier.fillMaxSize().barScroll(scroll).testTag("list")) { items(200) { Text("item $it") } }
                }
            }
        }
        onNodeWithText("Shelf").assertIsDisplayed()
        onNodeWithTag("list").performTouchInput { swipeUp() }
        waitForIdle()
        onNodeWithText("Shelf").assertIsNotDisplayed()
        shell.nav.select(Destination.Library)
        waitForIdle()
        onNodeWithText("Shelf").assertIsDisplayed()
    }
}
