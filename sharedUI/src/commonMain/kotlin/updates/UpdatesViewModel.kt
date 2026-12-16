package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdateRound
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One upload of a round with the state its card draws. */
internal class UpdateRow(val entry: UpdateEntry, val ui: MediaItemUi)

/** The uploads one refresh round found, each with its item state. */
internal class UpdateRoundUi(val atMillis: Long, val rows: List<UpdateRow>)

/**
 * What Updates draws (docs/ui.md): [rounds] is null until the first query answers, so the first frame is a skeleton and not "no updates"; [running] is a refresh round;
 * [density] is the layout the list shows and [hiddenBy] the setting that hides every stored row, when one does.
 */
internal data class UpdatesUiState(
    val rounds: List<UpdateRoundUi>? = null,
    val running: Boolean = false,
    val density: FeedDensity = LayoutScreen.HISTORY.default,
    val hiddenBy: HiddenBy? = null,
) {
    val unread: Int get() = rounds?.sumOf { round -> round.rows.count { it.entry.readAtMillis == null } } ?: 0
}

private fun UpdateRound.withItems(statuses: (UpdateEntry) -> MediaItemUi) = UpdateRoundUi(atMillis, entries.map { UpdateRow(it, statuses(it)) })

/** Library › Updates over [updates] and the refresh round [feed] runs (docs/ui.md). The list's scroll is the grid's own state, so nothing here needs a SavedStateHandle. */
internal class UpdatesViewModel(
    private val updates: UpdatesRepository,
    private val feed: FeedRepository,
    private val prefs: PrefStore,
    items: ItemStatusUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
) : ViewModel() {
    /** What an item's menu does on the cards. */
    val menu: ItemMenuEvents = actions.menuEvents()

    // why: Updates shares History's layout (docs/ui.md), so the View button there sets both
    private val density = layout.density(LayoutScreen.HISTORY)

    val uiState: StateFlow<UpdatesUiState> = combine(
        combine(updates.rounds(), items.statuses()) { rounds, statuses -> rounds.map { round -> round.withItems { statuses.of(it.toPlayItem()) } } },
        feed.updates.map { it.running }.distinctUntilChanged(),
        density,
        gate.hiddenBy(StoredList.Updates),
    ) { rounds, running, d, hidden -> UpdatesUiState(rounds, running, d, hidden) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), UpdatesUiState(density = density.value))

    fun markRead(source: String, itemId: String) {
        viewModelScope.launch { updates.markRead(source, itemId) }
    }

    fun markAllRead() {
        viewModelScope.launch { updates.markAllRead() }
    }

    /** A smart refresh round, unless one runs. */
    fun refresh() {
        feed.refreshLater()
    }

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private companion object {
        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
