package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class CardAvatarTest : UiTest() {
    @Test fun cardAvatarIs40DpOnSingleColumnAnd28DpOnMultiColumn() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        val item = PlayItem("s", "v", ContentType.VIDEO, "T", "https://e/v", creatorId = "c", creatorName = "Alice")
        var singleColumn by mutableStateOf(true)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                MediaCard(MediaItemUi(item), NoMenu, {}, creatorAvatar = CreatorAvatar(null), largeAvatar = singleColumn)
            }
        }
        onNodeWithTag("card-avatar", useUnmergedTree = true).assertWidthIsEqualTo(Sizes.avatar)
        singleColumn = false
        waitForIdle()
        onNodeWithTag("card-avatar", useUnmergedTree = true).assertWidthIsEqualTo(28.dp)
    }
}
