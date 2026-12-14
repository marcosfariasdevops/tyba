package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Handoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the app shell draws from the settings and the repositories (docs/ui.md): the look, the shortcuts, the DeArrow setup the cards read,
 * the unread count on the Library icon and where the floating mini-player sits.
 */
internal data class AppUiState(
    val look: Appearance = Appearance(),
    val keymap: Keymap = Keymap.Default,
    val deArrow: DeArrowConfig? = null,
    val unreadUpdates: Int = 0,
    val miniPlayerAnchor: MiniPlayerAnchor = MiniPlayerAnchorPref.default,
)

/** The pieces of sync and playback that handoff (ADR 0007) runs over, built into a new [Handoff] for each run. */
internal class HandoffParts(val sync: SyncService, val watchTogether: WatchTogether, val controller: PlayerController, val clock: () -> Long)

/**
 * The app shell's state (docs/ui.md), over [prefs], [streams] and [updates]; App's own, not a back stack entry's, as it lives as long as the window.
 * Taking the toggles and moves as events keeps the shell's composables off the settings store.
 */
internal class AppViewModel(private val prefs: PrefStore, streams: StreamRepository, updates: UpdatesRepository, private val handoff: HandoffParts) : ViewModel() {
    // why: the stored keymap and anchor are there on the first frame (prefState), so a shortcut works and the card does not jump from the default corner
    private val keymap = prefs.prefState(ShortcutsPref)
    private val anchor = prefs.prefState(MiniPlayerAnchorPref)

    // why: each flow starts from the value the shell drew before its first answer, so one slow query does not hold back the others
    val uiState: StateFlow<AppUiState> = combine(
        prefs.appearance().onStart { emit(Appearance()) },
        keymap,
        streams.deArrowConfig().onStart { emit(null) },
        updates.unread().onStart { emit(0) },
        anchor,
    ) { look, keys, deArrow, unread, at -> AppUiState(look, keys, deArrow, unread, at) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), AppUiState(keymap = keymap.value, miniPlayerAnchor = anchor.value))

    /** Turns safe-for-work mode on or off (the shortcut). */
    fun setSfwMode(on: Boolean) {
        viewModelScope.launch { prefs.set(SfwModePref, on) }
    }

    /** Over a reader, tucks the player toolbar away or brings it back (docs/player.md). */
    fun toggleReaderTuck() {
        viewModelScope.launch {
            val now = prefs.prefValue(ReaderPlayerTuckPref)
            prefs.set(ReaderPlayerTuckPref, if (now == ReaderPlayerTuck.SHOWN) ReaderPlayerTuck.END else ReaderPlayerTuck.SHOWN)
        }
    }

    /** Snaps the floating mini-player to [to] and keeps it there. */
    fun moveMiniPlayer(to: MiniPlayerAnchor) {
        viewModelScope.launch { prefs.set(MiniPlayerAnchorPref, to) }
    }

    /** Runs handoff (ADR 0007) until cancelled, telling [onEvent] what it did. */
    // why: a fresh Handoff per run, as before: App runs it only while unlocked, and what it took up before a lock is not taken up again after
    suspend fun runHandoff(onEvent: suspend (HandoffEvent) -> Unit) = Handoff(handoff.sync, handoff.watchTogether, prefs, handoff.clock, handoff.controller).run(onEvent)

    private companion object {
        // why: the shell keeps collecting through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
