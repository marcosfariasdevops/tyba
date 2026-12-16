package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TapZoneActionsTest : UiTest() {
    private val turns = mutableListOf<Int>()
    private var bars = 0

    private fun androidx.compose.ui.test.ComposeUiTest.page() {
        setContent { TestHost(testGraph()) { Box(Modifier.fillMaxSize().tapZoneActions({ turns += it }, { bars++ }).testTag("page")) } }
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.actions() = onNodeWithTag("page").fetchSemanticsNode().config[SemanticsActions.CustomActions].associateBy { it.label }

    @Test fun theZonesAreAnnouncedAsThreeActions() = runComposeUiTest {
        page()
        assertEquals(setOf("Next page", "Previous page", "Show the bars"), actions().keys)
    }

    @Test fun nextAndPreviousTurnInReadingOrder() = runComposeUiTest {
        page()
        // why: 1 and -1 are the next and previous page of the chapter, which the reader lays out right to left when the chapter is; the actions do not flip with the direction
        assertEquals(true, actions().getValue("Next page").action())
        assertEquals(true, actions().getValue("Previous page").action())
        assertEquals(listOf(1, -1), turns)
        assertEquals(0, bars)
    }

    @Test fun showTheBarsTogglesTheChrome() = runComposeUiTest {
        page()
        assertEquals(true, actions().getValue("Show the bars").action())
        assertEquals(1, bars)
        assertEquals(emptyList(), turns)
    }
}
