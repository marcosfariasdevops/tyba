package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlayerDetailsFactsTest : UiTest() {
    @Test fun showsIconBeforeCategory() = runComposeUiTest {
        setContent { MaterialTheme { DetailsFacts(1200, null, "Gaming", LocalTextStyle.current, LocalContentColor.current) } }
        onNodeWithTag("details-category-icon", useUnmergedTree = true).assertExists()
        onNodeWithText("Gaming", substring = true).assertExists()
    }

    @Test fun noIconWithoutCategory() = runComposeUiTest {
        setContent { MaterialTheme { DetailsFacts(1200, null, null, LocalTextStyle.current, LocalContentColor.current) } }
        onNodeWithTag("details-category-icon", useUnmergedTree = true).assertDoesNotExist()
    }
}
