package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class CustomFontRefreshTest : UiTest() {
    private val hash = "a".repeat(64)

    @Test fun aSyncedRefBecomesReadyOnceTheFontIsImportedHere() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val state = rememberCustomFont("custom:$hash", graph.localBooks::fontFile)
                Text(if (state is CustomFont.Ready) "ready" else "missing")
            }
        }
        onNodeWithText("missing").assertExists()
        val fs = systemFileSystem()
        fs.createDirectories(graph.localBooks.fontsDir)
        fs.write(graph.localBooks.fontsDir / "$hash.font") { write(byteArrayOf(0, 1, 0, 0, 0)) }
        notifyFontsChanged()
        waitForIdle()
        onNodeWithText("ready").assertExists()
    }
}
