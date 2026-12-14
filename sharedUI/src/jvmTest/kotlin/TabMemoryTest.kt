package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTabMemory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TabMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TabMemoryTest {
    @Test fun theSameParamsGiveTheSameValue() = runTest {
        val memory = TabMemory(backgroundScope)
        val first = memory.value("slot", 1) { Any() }
        assertSame(first, memory.value("slot", 1) { Any() })
    }

    @Test fun otherParamsReplaceTheSlotAndCancelTheOldOne() = runTest {
        val memory = TabMemory(backgroundScope)
        var oldScope: CoroutineScope? = null
        val first = memory.value("slot", 1) { s ->
            oldScope = s
            Any()
        }
        assertNotSame(first, memory.value("slot", 2) { Any() })
        assertFalse(checkNotNull(oldScope).isActive)
    }

    @Test fun aStateKeepsItsLastValueAfterItsQueryStops() = runTest {
        val memory = TabMemory(backgroundScope)
        val table = MutableStateFlow(1)
        var reads = 0
        val state = memory.state("slot", null, 0) {
            table.map {
                reads++
                it
            }
        }
        val watcher = backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(1, state.value)
        watcher.cancel()
        advanceTimeBy(6_000)
        runCurrent()
        val before = reads
        table.value = 2
        runCurrent()
        assertEquals(before, reads, "the query stops a few seconds after the tab is left")
        assertEquals(1, state.value, "and the last value stays")
        assertSame(state, memory.state("slot", null, 0) { table })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun outsideATabThereIsNoTabMemory() = runDesktopComposeUiTest {
        var composed = false
        var tab: TabMemory? = null
        setContent {
            tab = LocalTabMemory.current
            composed = true
        }
        waitForIdle()
        assertTrue(composed)
        assertNull(tab)
    }
}
