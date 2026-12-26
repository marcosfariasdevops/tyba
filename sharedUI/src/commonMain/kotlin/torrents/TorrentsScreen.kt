package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSharing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreateExtendedFab
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MagnetIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.bytes
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_empty_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_intro
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_intro_address
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_intro_address_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_intro_upload
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_intro_upload_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_kind_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_kind_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_kind_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_kind_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_looking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_nobody
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_not_known
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_section_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_sharing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_stop_sharing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_try_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_turn_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_unnamed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_unavailable
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Library › Torrents (docs/torrents.md): what torrents are while they are off, then the ones the user added and Add torrent. */
@Composable
internal fun TorrentsScreen(width: Dp, bar: SectionBar, viewModel: TorrentsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val nav = LocalShell.current.nav
    var adding by rememberSaveable { mutableStateOf(false) }
    val open = { id: String, title: String? -> nav.openSeries(SeriesRoute(TORRENT_SOURCE, id, title)) }
    val on = state.on && state.available
    Box(Modifier.fillMaxSize()) {
        if (on && state.any) {
            TorrentList(state, query, viewModel.events, width, bar) { open(it.id, it.title) }
        } else {
            Column(Modifier.fillMaxSize()) {
                AppBar(bar.title, bar.onBack)
                when {
                    !state.available -> EmptyState(MagnetIcon, stringResource(CoreRes.string.torrents_unavailable))

                    !on -> TorrentsIntro(viewModel.events)

                    state.shown != null -> GateOrEmpty(state.hiddenBy, viewModel.events.sfwOff) {
                        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                            TorrentNote(MagnetIcon, stringResource(Res.string.torrents_empty), stringResource(Res.string.torrents_empty_text))
                        }
                    }
                }
            }
        }
        if (on) CreateExtendedFab(stringResource(Res.string.torrents_add), { adding = true })
    }
    if (adding) AddTorrentDialog(state, viewModel.events, onAdded = open) { adding = false }
}

/** What the section shows while torrents are off: what they do and what they tell others, with the button that turns them on. */
@Composable
private fun TorrentsIntro(events: TorrentsEvents) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xl),
    verticalArrangement = Arrangement.spacedBy(Spacing.xl, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(80.dp).background(colors.primaryContainer, MaterialTheme.shapes.extraLarge), contentAlignment = Alignment.Center) { Icon(MagnetIcon, null, Modifier.size(32.dp), tint = colors.onPrimaryContainer) }
    Text(stringResource(CoreRes.string.torrents_on), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Column(Modifier.widthIn(max = INTRO)) {
        TorrentsWarning(events.settings)
        Button(events.turnOn, Modifier.padding(top = Spacing.xl).fillMaxWidth().heightIn(min = 56.dp).testTag("torrents-turn-on")) { Text(stringResource(Res.string.torrents_turn_on)) }
    }
}

private val INTRO = 440.dp

/** What the user should know before torrents are on, and the switch that keeps them behind a proxy or the tunnel. */
@Composable
internal fun TorrentsWarning(prefs: PrefStore) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
    Text(stringResource(Res.string.torrents_intro), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    Point(Icons.Default.Group, stringResource(Res.string.torrents_intro_address), stringResource(Res.string.torrents_intro_address_text))
    Point(Icons.Default.Upload, stringResource(Res.string.torrents_intro_upload), stringResource(Res.string.torrents_intro_upload_text))
    SettingsGroup { SwitchRow(Setting.torrentsRoutedOnly, prefs) }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TorrentList(state: TorrentsUiState, query: String, events: TorrentsEvents, width: Dp, bar: SectionBar, onOpen: (AddedTorrent) -> Unit) {
    val list = rememberLazyListState()
    ScrollToTopOnReselect(LibraryRoute, list)
    val scroll = rememberBarScroll(BarKind.Search, LibraryRoute)
    val search = rememberBarSearch(query, events.search)
    var removing by remember { mutableStateOf<AddedTorrent?>(null) }
    val margin = LocalGridMargin.current
    val shown = state.shown.orEmpty()
    Column(Modifier.fillMaxSize()) {
        AppBar(bar.title, bar.onBack, search = search.spec(stringResource(Res.string.torrents_section_search)), scroll = scroll)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            if (state.shelves.size > 1) ShelfChips(state, Modifier.padding(horizontal = margin), events.pick)
            if (shown.isEmpty()) {
                NoMatchState(MagnetIcon, {
                    events.search("")
                    events.pick(null)
                })
            } else {
                // why: the last row scrolls clear of the button over it
                LazyColumn(Modifier.fillMaxSize().testTag("torrents"), list, PaddingValues(start = margin, top = Spacing.sm, end = margin, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    items(shown, { it.id }) { torrent ->
                        TorrentRow(torrent, state.sharing[torrent.id], paneSizeClass(width).atLeastMedium, { onOpen(torrent) }, events) { removing = torrent }
                    }
                }
            }
        }
    }
    removing?.let { torrent -> RemoveTorrentDialog(torrent.title.orEmpty(), { events.remove(torrent.id) }) { removing = null } }
}

@Composable
private fun ShelfChips(state: TorrentsUiState, modifier: Modifier, onPick: (TorrentShelf?) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).then(modifier).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    (listOf(null) + state.shelves).forEach { shelf ->
        val label = when (shelf) {
            null -> Res.string.torrents_kind_all
            TorrentShelf.SERIES -> Res.string.torrents_kind_series
            TorrentShelf.VIDEOS -> Res.string.torrents_kind_videos
            TorrentShelf.MUSIC -> Res.string.torrents_kind_music
        }
        val picked = shelf == state.picked
        FilterChip(
            picked,
            { onPick(shelf) },
            { Text(stringResource(label)) },
            // why: exactly one is chosen, and a filter chip calls itself a checkbox
            Modifier.semantics { role = Role.RadioButton },
            leadingIcon = if (picked) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        )
    }
}

@Composable
private fun TorrentRow(torrent: AddedTorrent, sharing: TorrentSharing?, wide: Boolean, onOpen: () -> Unit, events: TorrentsEvents, onRemove: () -> Unit) {
    val shared = sharing?.let { stringResource(Res.string.torrents_sharing, localized("%.1f", it.sent), localized("%.1f", it.goal)) }
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(onOpen, Modifier.fillMaxWidth().contrastOutline(shape).testTag("torrent-row"), shape = shape, color = colors.surfaceContainer) {
        Row(Modifier.heightIn(min = 80.dp).padding(start = Spacing.md, top = Spacing.sm, end = Spacing.xs, bottom = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).background(colors.surfaceContainerHighest, MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) { Icon(MagnetIcon, null, tint = colors.onSurfaceVariant) }
            Column(Modifier.weight(1f)) {
                Text(torrent.title ?: stringResource(Res.string.torrents_unnamed), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(torrentLine(torrent), shared.takeUnless { wide }).joinToString(" · "),
                    color = when (torrent.search) {
                        TorrentSearch.LOOKING -> colors.primary
                        TorrentSearch.NOBODY, TorrentSearch.FAILED -> colors.error
                        TorrentSearch.IDLE -> colors.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (wide) Text(shared ?: stringResource(Res.string.torrents_added, relativeTime(torrent.addedAtMillis)), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            if (torrent.content == null && (torrent.search == TorrentSearch.NOBODY || torrent.search == TorrentSearch.FAILED)) {
                IconAction(Icons.Default.Refresh, stringResource(Res.string.torrents_try_again), { events.lookAgain(torrent.id) })
            }
            OverflowAction { close ->
                if (sharing != null) {
                    OverflowItem(stringResource(Res.string.torrents_stop_sharing), Icons.Default.Stop) {
                        close()
                        events.stopSharing(torrent.id)
                    }
                }
                OverflowItem(stringResource(Res.string.torrents_remove), Icons.Default.Delete) {
                    close()
                    onRemove()
                }
            }
        }
    }
}

/** What is in the torrent, or how the search for that is going. */
@Composable
private fun torrentLine(torrent: AddedTorrent): String {
    if (torrent.content == null) {
        return stringResource(
            when (torrent.search) {
                TorrentSearch.LOOKING -> Res.string.torrents_looking
                TorrentSearch.NOBODY -> Res.string.torrents_nobody
                TorrentSearch.FAILED -> Res.string.torrents_failed
                TorrentSearch.IDLE -> Res.string.torrents_not_known
            },
        )
    }
    val entries = torrent.content?.entries.orEmpty()
    val count = when (torrent.shelf) {
        TorrentShelf.SERIES -> entryCountText(EntryTerm.EPISODE, entries.size)
        TorrentShelf.MUSIC -> entryCountText(EntryTerm.TRACK, entries.size)
        TorrentShelf.VIDEOS, null -> null
    }
    return listOfNotNull(count, bytes(torrent.size)).joinToString(" · ")
}
