package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRangesText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_mark_all_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_show
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

/** The uploads that notified, or would have, grouped by the refresh round that saw them; opening one marks it read. Its state is [viewModel]'s. */
@Composable
internal fun UpdatesScreen(onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, viewModel: UpdatesViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rounds = state.rounds
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, gridState)
    val unread = state.unread
    var expanded by remember { mutableStateOf(setOf<String>()) }

    val scroll = rememberBarScroll()
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(bar.title, bar.onBack, scroll = scroll) {
            BarAction(Icons.Default.DoneAll, stringResource(Res.string.updates_mark_all_read), viewModel::markAllRead, enabled = unread > 0)
        }
        val current = rounds
        val layout = gridLayout(state.density, width)
        RefreshBox(state.running, viewModel::refresh) {
            when {
                current == null -> MediaGrid(layout) { loadingSkeletons(layout, delayed = true) }

                current.isEmpty() -> GateOrEmpty(state.hiddenBy, viewModel::turnSfwOff) { EmptyState(Icons.Default.Notifications, stringResource(Res.string.updates_empty)) }

                else -> MediaGrid(layout, gridState) {
                    current.forEach { round ->
                        sectionHeader("round/${round.atMillis}", layout) { localizedDateTime(Instant.fromEpochMilliseconds(round.atMillis), TimeZone.currentSystemDefault(), TextLength.MEDIUM, TextLength.SHORT) }
                        val shown = round.cards.flatMap { card ->
                            if (card is UpdateCardUi.Group && card.key in expanded) listOf(card) + card.rows.map { UpdateCardUi.Single(it) } else listOf(card)
                        }
                        items(
                            shown,
                            key = { card ->
                                when (card) {
                                    is UpdateCardUi.Single -> "row/${card.row.entry.source}/${card.row.entry.itemId}"
                                    is UpdateCardUi.Group -> "group/${card.key}"
                                }
                            },
                            contentType = { "item" },
                        ) { card ->
                            when (card) {
                                is UpdateCardUi.Single -> {
                                    val row = card.row
                                    val e = row.entry
                                    MediaEntry(
                                        row.ui,
                                        viewModel.menu,
                                        {
                                            viewModel.markRead(e.source, e.itemId)
                                            onPlay(row.ui.item)
                                        },
                                        layout,
                                        badge = if (e.readAtMillis == null) stringResource(Res.string.updates_new) else null,
                                    )
                                }

                                is UpdateCardUi.Group -> {
                                    val first = card.rows.first()
                                    val terms = Terms.of(first.entry.type)
                                    val term = stringResource(terms.entry.titleRes())
                                    val seriesId = first.entry.entry?.seriesId.orEmpty()
                                    WorkGroupCard(
                                        WorkGroupUi(
                                            key = card.key,
                                            title = first.entry.entry?.seriesTitle?.takeIf { it.isNotBlank() } ?: first.entry.title,
                                            contentType = first.entry.type,
                                            primary = first.ui,
                                            countLine = entryCountText(terms.entry, card.rows.size),
                                            numbersLine = entryRangesText(terms, card.rows.map { it.entry.entry?.number }),
                                            expandLabel = stringResource(CoreRes.string.entries_show, term),
                                            collapseLabel = stringResource(CoreRes.string.entries_hide, term),
                                            poster = state.art.poster(first.entry.source, seriesId),
                                            cover = state.art.cover(first.entry.source, seriesId),
                                            badge = stringResource(Res.string.updates_new),
                                        ),
                                        viewModel.menu,
                                        layout,
                                        {
                                            viewModel.markRead(card.rows)
                                            onPlay(card.firstUnseen.ui.item)
                                        },
                                        card.key in expanded,
                                        { expanded = if (card.key in expanded) expanded - card.key else expanded + card.key },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
