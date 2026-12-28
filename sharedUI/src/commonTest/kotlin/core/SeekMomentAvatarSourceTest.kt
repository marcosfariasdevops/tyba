package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class SeekMomentAvatarSourceTest : UiTest() {
    private val captured = concurrentSet<ImageRequest>()

    // why: the fake loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @AfterTest fun resetLoader() {
        SingletonImageLoader.reset()
    }

    @Test fun hoveringAMomentTagsCommentAvatarsWithTheItemSource() = runComposeUiTest {
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).components {
                add(
                    Interceptor { chain ->
                        captured += chain.request
                        ErrorResult(null, chain.request, IllegalStateException("captured"))
                    },
                )
            }.build()
        }
        val comments = listOf(Comment("a", "best part 0:50", CreatorRef("UC1", "@alice", avatar = "https://example.org/a.png")))
        setContent {
            TestHost(testGraph()) {
                SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(400.dp), comments = comments, source = "test.ext#main")
            }
        }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(center) }
        waitUntil(timeoutMillis = 5_000L) { runCatching { onNodeWithTag("seek-moment").assertExists() }.isSuccess }
        waitUntil(timeoutMillis = 5_000L) { captured.any { it.data == "https://example.org/a.png" } }
        val avatar = captured.first { it.data == "https://example.org/a.png" }
        assertEquals("test.ext", avatar.getExtra(ExtensionImageId))
    }
}
