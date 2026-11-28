package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PrefsTest {
    @Test
    fun theFirstCompositionReadsTheStoredValueNotTheDefault() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(CommentsBelowPref, !CommentsBelowPref.default) }
        // why: wait for the library's own copy of the rows, so the composition below can only start from the stored value
        runBlocking { withTimeout(5_000) { library.prefState(CommentsBelowPref).first { it != CommentsBelowPref.default } } }
        val seen = mutableListOf<Boolean>()
        setContent { Recorder({ seen += it }) { rememberPref(library, CommentsBelowPref).value } }
        waitForIdle()
        assertEquals(!CommentsBelowPref.default, seen.first())
    }

    @Test
    fun aLaterWriteIsObserved() = runComposeUiTest {
        val library = testLibrary()
        var value = CommentsBelowPref.default
        setContent { value = rememberPref(library, CommentsBelowPref).value }
        waitForIdle()
        runBlocking { library.set(CommentsBelowPref, !CommentsBelowPref.default) }
        waitUntil(timeoutMillis = 15_000) { value == !CommentsBelowPref.default }
    }
}

@Composable
private fun Recorder(onRead: (Boolean) -> Unit, read: @Composable () -> Boolean) {
    onRead(read())
}
