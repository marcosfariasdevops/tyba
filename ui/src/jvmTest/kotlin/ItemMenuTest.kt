package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ItemMenuTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun likeToggleFlipsWhenClicked() = runComposeUiTest {
        val item = PlayItem("test", "v", ContentType.VIDEO, "Title", "https://x/v", creatorName = "Chan")
        setContent { TestHost(testLibrary()) { ItemMenu(true, {}, item) } }
        onNodeWithContentDescription(s(Res.string.playlists_like)).assertIsEnabled()
        onNodeWithContentDescription(s(Res.string.playlists_dislike)).assertIsEnabled()
        onNodeWithContentDescription(s(Res.string.playlists_like)).assertIsOff().performClick()
        onNodeWithContentDescription(s(Res.string.playlists_unlike)).assertIsOn()
    }
}
