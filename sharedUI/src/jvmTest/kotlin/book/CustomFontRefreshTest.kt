package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class CustomFontRefreshTest {
    private val hash = "a".repeat(64)

    @Test fun aSyncedRefBecomesReadyOnceTheFontIsImportedHere() = runComposeUiTest {
        val library = testLibrary()
        setContent {
            TestHost(library) {
                val state = rememberCustomFont("custom:$hash", library.localBooks::fontFile)
                Text(if (state is CustomFont.Ready) "ready" else "missing")
            }
        }
        onNodeWithText("missing").assertExists()
        library.localBooks.fontsDir.toFile().mkdirs()
        java.io.File(library.localBooks.fontsDir.toFile(), "$hash.font").writeBytes(byteArrayOf(0, 1, 0, 0, 0))
        notifyFontsChanged()
        waitForIdle()
        onNodeWithText("ready").assertExists()
    }
}
