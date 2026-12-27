package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

class PrefStateTest {
    @Test fun theStoredValueIsTheFirstOneOnceTheRowsAreLoaded() = runBlocking {
        val l = testGraph()
        l.prefs.set(CommentsBelowPref, !CommentsBelowPref.default)
        withTimeout(5_000) { while (!l.prefs.prefsLoaded) kotlinx.coroutines.delay(10) }
        assertEquals(!CommentsBelowPref.default, l.prefs.prefState(CommentsBelowPref).value)
    }

    @Test fun aLaterWriteIsObserved() = runBlocking {
        val l = testGraph()
        val state = l.prefs.prefState(CommentsBelowPref)
        assertEquals(CommentsBelowPref.default, state.value)
        l.prefs.set(CommentsBelowPref, !CommentsBelowPref.default)
        assertEquals(!CommentsBelowPref.default, withTimeout(5_000) { state.first { it != CommentsBelowPref.default } })
    }
}
