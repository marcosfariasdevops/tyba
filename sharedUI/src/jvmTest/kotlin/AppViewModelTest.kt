package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** AppViewModel over a test library (docs/ui.md): the stored settings on the first frame, and the shortcuts' and the mini-player's writes. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun viewModel(lib: TestGraph) = AppViewModel(
        lib.prefs,
        lib.streams,
        lib.updates,
        HandoffParts(lib.deviceSync, lib.watchTogether, testPlayerUi(lib).controller, lib.clock),
        lib.extensions,
        ContentGateUseCase(lib.prefs, lib.gatekeeper),
        ShellImages(lib.branding, lib.device),
    ).also { made += it }

    @Test fun theStoredAnchorIsThereBeforeAnyCollection() = runTest {
        val lib = testGraph()
        lib.prefs.set(MiniPlayerAnchorPref, MiniPlayerAnchor.TOP_LEFT)
        assertEquals(MiniPlayerAnchor.TOP_LEFT, viewModel(lib).uiState.value.miniPlayerAnchor)
    }

    @Test fun movingTheMiniPlayerKeepsItsAnchor() = runTest {
        val lib = testGraph()
        viewModel(lib).moveMiniPlayer(MiniPlayerAnchor.TOP_LEFT)
        // why: the write goes through Room off the test's thread, so wait for it to land
        lib.prefs.pref(MiniPlayerAnchorPref).first { it == MiniPlayerAnchor.TOP_LEFT }
    }

    @Test fun theShortcutTucksTheReaderPlayerAndBringsItBack() = runTest {
        val lib = testGraph()
        val vm = viewModel(lib)
        vm.toggleReaderTuck()
        lib.prefs.pref(ReaderPlayerTuckPref).first { it == ReaderPlayerTuck.END }
        vm.toggleReaderTuck()
        lib.prefs.pref(ReaderPlayerTuckPref).first { it == ReaderPlayerTuck.SHOWN }
    }

    @Test fun theStoredLanguageIsThereBeforeAnyCollection() = runTest {
        val lib = testGraph()
        lib.prefs.set(LanguagePref, "pt-BR")
        assertEquals("pt-BR", viewModel(lib).language.value)
    }

    @Test fun safeForWorkModeGatesTheFirstFrame() = runTest {
        val lib = testGraph()
        lib.prefs.set(SfwModePref, true)
        assertTrue(viewModel(lib).gate.value.sfwMode)
    }

    @Test fun theShortcutTurnsSafeForWorkModeOn() = runTest {
        val lib = testGraph()
        viewModel(lib).setSfwMode(true)
        lib.prefs.pref(SfwModePref).first { it }
    }
}
