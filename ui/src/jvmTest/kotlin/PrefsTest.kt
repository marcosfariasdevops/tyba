package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.core.library.prefsLoaded
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PrefsTest {
    @Test
    fun theFirstCompositionReadsTheStoredValueNotTheDefault() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(CommentsBelowPref, !CommentsBelowPref.default) }
        waitUntil(timeoutMillis = 5_000) { library.prefsLoaded }
        val seen = mutableListOf<Boolean>()
        setContent { Recorder(seen) { rememberPref(library, CommentsBelowPref).value } }
        waitForIdle()
        assertEquals(!CommentsBelowPref.default, seen.first())
    }
}

@Composable
private fun Recorder(seen: MutableList<Boolean>, read: @Composable () -> Boolean) { seen += read() }
