package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.platform.UriHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenWebTest {
    private class Recorder(private val fails: Boolean = false) : UriHandler {
        val opened = mutableListOf<String>()

        override fun openUri(uri: String) {
            if (fails) error("no browser")
            opened += uri
        }
    }

    @Test fun opensAWebAddress() {
        val h = Recorder()
        assertTrue(h.openWeb("https://x/y"))
        assertEquals(listOf("https://x/y"), h.opened)
    }

    @Test fun ignoresEveryOtherScheme() {
        val h = Recorder()
        for (url in listOf("file:///x", "intent://x", "myapp://open")) assertFalse(h.openWeb(url), url)
        assertEquals(emptyList(), h.opened)
    }

    @Test fun reportsAHandlerThatThrows() {
        assertFalse(Recorder(fails = true).openWeb("https://x/y"))
    }
}
