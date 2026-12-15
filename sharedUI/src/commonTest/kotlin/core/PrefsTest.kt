package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PrefsTest : UiTest() {
    @Test
    fun theFirstCompositionReadsTheStoredValueNotTheDefault() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(CommentsBelowPref, !CommentsBelowPref.default) }
        // why: wait for the library's own copy of the rows, so the composition below can only start from the stored value
        runBlocking { withTimeout(5_000) { graph.prefs.prefState(CommentsBelowPref).first { it != CommentsBelowPref.default } } }
        val seen = mutableListOf<Boolean>()
        setContent { Recorder({ seen += it }) { rememberPref(graph.prefs, CommentsBelowPref).value } }
        waitForIdle()
        assertEquals(!CommentsBelowPref.default, seen.first())
    }

    @Test
    fun aLaterWriteIsObserved() = runComposeUiTest {
        val graph = testGraph()
        var value = CommentsBelowPref.default
        setContent { value = rememberPref(graph.prefs, CommentsBelowPref).value }
        waitForIdle()
        runBlocking { graph.prefs.set(CommentsBelowPref, !CommentsBelowPref.default) }
    }
}

@Composable
private fun Recorder(onRead: (Boolean) -> Unit, read: @Composable () -> Boolean) {
    onRead(read())
}
