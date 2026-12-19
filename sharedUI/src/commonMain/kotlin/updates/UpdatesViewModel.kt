package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdateRound
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkBucket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.feedFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.groupWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** One upload of a round with the state its card draws. */
internal class UpdateRow(val entry: UpdateEntry, val ui: MediaItemUi)

/** One card of a round: a single upload or the unread entries of one work in the flow's window. */
internal sealed interface UpdateCardUi {
    val rows: List<UpdateRow>

    data class Single(val row: UpdateRow) : UpdateCardUi {
        override val rows: List<UpdateRow> get() = listOf(row)
    }

    data class Group(val key: String, override val rows: List<UpdateRow>, val firstUnseen: UpdateRow) : UpdateCardUi
}

/** The uploads one refresh round found, each with its item state. */
internal class UpdateRoundUi(val atMillis: Long, val cards: List<UpdateCardUi>) {
    val rows: List<UpdateRow> get() = cards.flatMap { it.rows }

    val unread: Int get() = rows.count { it.entry.readAtMillis == null }
}

private val updateReadingOrder: Comparator<UpdateRow> = compareBy<UpdateRow>(
    { it.entry.entry?.section ?: Int.MAX_VALUE },
    { it.entry.entry?.number ?: Double.MAX_VALUE },
    { it.entry.publishedAtMillis ?: Long.MAX_VALUE },
    { it.entry.itemId },
)

/**
 * What Updates draws (docs/ui.md): [rounds] is null until the first query answers, so the first frame is a skeleton and not "no updates"; [running] is a refresh round;
 * [density] is the layout the list shows and [hiddenBy] the setting that hides every stored row, when one does.
 */
@Immutable
internal data class UpdatesUiState(
    val rounds: List<UpdateRoundUi>? = null,
    val running: Boolean = false,
    val density: FeedDensity = LayoutScreen.HISTORY.default,
    val hiddenBy: HiddenBy? = null,
    val art: WorkArt = WorkArt.EMPTY,
) {
    val unread: Int get() = rounds?.sumOf { it.unread } ?: 0
}

private fun UpdateRound.withItems(statuses: (UpdateEntry) -> MediaItemUi) = UpdateRoundUi(atMillis, entries.map { UpdateCardUi.Single(UpdateRow(it, statuses(it))) })

/**
 * Groups unread entries of one work with the flow's window across rounds; a group sits in the round of its newest entry,
 * entries already read stay single in their round, and an emptied round is left out.
 */
internal fun groupUpdates(rounds: List<UpdateRoundUi>, subscriptions: List<Subscription>, zone: TimeZone): List<UpdateRoundUi> {
    val unread = rounds.flatMap { it.rows }.filter { it.entry.readAtMillis == null }
    val buckets = groupWorks(
        unread,
        feedFlow(subscriptions),
        zone,
        keyOf = { it.entry.workKey() },
        publishedAt = { it.entry.publishedAtMillis },
        roundAt = { it.entry.roundAtMillis },
    )
    val byItem = HashMap<Pair<String, String>, WorkBucket<UpdateRow>>()
    for (bucket in buckets) {
        for (row in bucket.entries) byItem[row.entry.source to row.entry.itemId] = bucket
    }
    val out = ArrayList<UpdateRoundUi>()
    for (round in rounds) {
        val cards = ArrayList<UpdateCardUi>()
        for (row in round.rows) {
            when (val bucket = byItem[row.entry.source to row.entry.itemId]) {
                null -> cards += UpdateCardUi.Single(row)

                is WorkBucket.Single -> cards += UpdateCardUi.Single(row)

                is WorkBucket.Group -> if (bucket.entries.first() === row) {
                    cards += UpdateCardUi.Group(
                        key = "${bucket.key.source}/${bucket.key.seriesId}/${row.entry.source}/${row.entry.itemId}",
                        rows = bucket.entries,
                        firstUnseen = bucket.entries.minWith(updateReadingOrder),
                    )
                }
            }
        }
        if (cards.isNotEmpty()) out += UpdateRoundUi(round.atMillis, cards)
    }
    return out
}

private data class UpdateChrome(
    val running: Boolean,
    val density: FeedDensity,
    val hiddenBy: HiddenBy?,
    val subscriptions: List<Subscription>,
    val art: WorkArt,
)

/** Library › Updates over [updates] and the refresh round [feed] runs (docs/ui.md). The list's scroll is the grid's own state, so nothing here needs a SavedStateHandle. */
internal class UpdatesViewModel(
    private val updates: UpdatesRepository,
    private val feed: FeedRepository,
    private val subscriptions: SubscriptionRepository,
    artwork: WorkArtUseCase,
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
    private val zone = TimeZone.currentSystemDefault()

    private val list = combine(updates.rounds(), items.statuses()) { rounds, statuses ->
        rounds.map { round -> round.withItems { statuses.of(it.toPlayItem()) } }
    }
    private val chrome = combine(
        feed.updates.map { it.running }.distinctUntilChanged(),
        density,
        gate.hiddenBy(StoredList.Updates),
        subscriptions.all(),
        artwork.observe(),
    ) { running, d, hidden, subs, art -> UpdateChrome(running, d, hidden, subs, art) }

    val uiState: StateFlow<UpdatesUiState> = combine(list, chrome) { rounds, c ->
        UpdatesUiState(groupUpdates(rounds, c.subscriptions, zone), c.running, c.density, c.hiddenBy, c.art)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), UpdatesUiState(density = density.value))

    fun markRead(source: String, itemId: String) {
        viewModelScope.launch { updates.markRead(source, itemId) }
    }

    fun markRead(rows: List<UpdateRow>) {
        viewModelScope.launch { rows.forEach { updates.markRead(it.entry.source, it.entry.itemId) } }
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
