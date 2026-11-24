package io.gitlab.marcosfariasdev.tyba.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowVisibilityTest {
    private val minimizes = MutableStateFlow(false)
    private var announcedBefore = false
    private val sent = mutableListOf<Pair<String, String>>()

    private fun visibility(native: Boolean = true, awt: Boolean = false) =
        WindowVisibility(native, awt, minimizes, { announcedBefore }, { announcedBefore = true }, { "title" to "body" })

    private suspend fun WindowVisibility.announce() = announceOnce { t, b -> sent += t to b }

    @Test fun closeWithCloseToTrayOnHidesToTheTrayAndAnnouncesOnce() = runTest {
        minimizes.value = true
        val window = visibility()
        assertEquals(CloseAction.Hide, window.requestClose())
        assertFalse(window.state.value.visible)
        assertTrue(window.state.value.trayShown)
        window.announce()
        window.announce()
        assertEquals(listOf("title" to "body"), sent)
    }

    @Test fun anAnnouncementAlreadyMadeInAnEarlierLaunchIsNotRepeated() = runTest {
        announcedBefore = true
        visibility().announce()
        assertTrue(sent.isEmpty())
    }

    @Test fun closeWithCloseToTrayOffQuits() {
        assertEquals(CloseAction.Quit, visibility().requestClose())
        assertTrue(visibility().state.value.visible)
    }

    @Test fun closeWithNoTrayMinimizesInsteadOfHiding() {
        minimizes.value = true
        val window = visibility(native = false, awt = false)
        assertEquals(CloseAction.Minimize, window.requestClose())
        assertTrue(window.state.value.visible)
    }

    @Test fun aPreferenceChangedAfterStartIsHonoured() {
        val window = visibility()
        assertEquals(CloseAction.Quit, window.requestClose())
        minimizes.value = true
        assertEquals(CloseAction.Hide, window.requestClose())
    }

    @Test fun losingTheNativeTrayWhileHiddenHandsOverToAwtWhenThereIsOne() {
        minimizes.value = true
        val window = visibility(native = true, awt = true)
        window.requestClose()
        window.nativeTrayLost()
        assertFalse(window.state.value.native)
        assertFalse(window.state.value.visible)
        assertTrue(window.state.value.trayShown)
    }

    @Test fun losingTheNativeTrayWithNoOtherBringsTheWindowBack() {
        minimizes.value = true
        val window = visibility(native = true, awt = false)
        window.requestClose()
        window.nativeTrayLost()
        assertTrue(window.state.value.visible)
        assertFalse(window.state.value.trayShown)
        assertFalse(window.state.value.trayAvailable)
        assertEquals(CloseAction.Minimize, window.requestClose())
        assertTrue(window.state.value.visible)
    }

    @Test fun aLaterCloseStillHidesWhenAwtTookOver() {
        minimizes.value = true
        val window = visibility(native = true, awt = true)
        window.nativeTrayLost()
        assertTrue(window.state.value.trayAvailable)
        assertEquals(CloseAction.Hide, window.requestClose())
    }

    @Test fun aTrayClickShowsAndANotificationAlsoRaises() {
        minimizes.value = true
        val window = visibility()
        window.requestClose()
        window.show()
        assertTrue(window.state.value.visible)
        assertEquals(0, window.state.value.raise)
        window.raise()
        assertEquals(1, window.state.value.raise)
        window.requestClose()
        window.raise()
        assertTrue(window.state.value.visible)
        assertEquals(2, window.state.value.raise)
    }

    @Test fun lookingNeedsTheWindowShownAndFocused() {
        minimizes.value = true
        val window = visibility()
        assertTrue(window.looking)
        window.focused = false
        assertFalse(window.looking)
        window.focused = true
        window.requestClose()
        assertFalse(window.looking)
    }
}
