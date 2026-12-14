package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.ShelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AutoloadUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryPaused
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.flow.emptyFlow

// why: the library sections' ViewModels take the shared use cases of core, which Koin builds at the destination; a test builds them over the same in-memory library

/** The item menu's actions over [library] and its fixture's downloads, as Koin builds them. */
internal fun sectionItemActions(library: Library): ItemActions = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, testPlayerUi(library).downloads)

internal fun sectionItemStatus(library: Library, history: HistoryRepository = library.history) = ItemStatusUseCase(history, library.artwork, library.queueRepository)

internal fun sectionContentGate(library: Library) = ContentGateUseCase(library.prefs, library.gatekeeper)

internal fun sectionDensity(library: Library) = LayoutDensityUseCase(library.prefs)

internal fun sectionInstalledSources(library: Library) = InstalledSourcesUseCase(library.extensions, library.prefs)

internal fun sectionSearchKeys(library: Library) = SearchKeysUseCase(library.prefs, library.browse)

internal fun sectionLinks(library: Library) = LinkTrustUseCase(library.linkResolver, library.gatekeeper)

internal fun sectionAutoload(library: Library) = AutoloadUseCase(library.channels)

internal fun sectionTitles(library: Library) = TitlesChangesUseCase(library.titles)

/** History's ViewModel over [library], as Koin builds it at the destination (docs/ui.md); [history] and [paused] stand in for the library's own when a test fakes them. */
internal fun sectionHistoryViewModel(
    library: Library,
    handle: SavedStateHandle = SavedStateHandle(),
    history: HistoryRepository = library.history,
    paused: HistoryPaused = HistoryPaused { library.prefs.pref(HistoryPausedPref) },
): HistoryViewModel = HistoryViewModel(
    history,
    paused,
    handle,
    library.prefs,
    sectionItemStatus(library, history),
    sectionInstalledSources(library),
    library.mediaLinkRepository,
    sectionDensity(library),
    sectionContentGate(library),
    sectionItemActions(library),
)

/** Browse's ViewModel over [library], as Koin builds it for App (docs/ui.md), with [handle] as its saved state. */
internal fun sectionBrowseViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = BrowseViewModel(
    library.browse,
    library.prefs,
    handle,
    sectionInstalledSources(library),
    sectionSearchKeys(library),
    sectionDensity(library),
    sectionContentGate(library),
    sectionItemStatus(library),
    library.subscriptions,
    library.groups,
    sectionItemActions(library),
)

/** What the cards of a Browse page need, over no library: a card's menu offers nothing and a tap does nothing. */
internal fun shelfEnv(
    width: Dp,
    subs: List<Subscription> = emptyList(),
    names: Map<String, String> = emptyMap(),
    icons: Map<String, ByteArray> = emptyMap(),
    density: FeedDensity = FeedDensity.AUTO,
    onSubscribe: (Pair<String, CreatorRef>) -> Unit = {},
): ShelfEnv = ShelfEnv(width, subs, names, icons, density, ItemMenuEvents({ _, _ -> emptyFlow() }, { _, _ -> emptyList() }, { _, _ -> null }), {}, ItemStatuses(), onSubscribe)

/** Settings › Extensions' ViewModel over [library], as Koin builds it (docs/ui.md), with [handle] as its saved state. */
internal fun sectionExtensionsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): ExtensionsViewModel = ExtensionsViewModel(
    library.extensions,
    handle,
    library.prefs,
    sectionInstalledSources(library),
    sectionSearchKeys(library),
    library.mediaLinkRepository,
    library.streams,
    library.deviceSync,
    library.sourceRelay,
    library.device,
)

/** [shelfEnv] whose density follows [library]'s Browse layout choice, as the page's ViewModel gives it. */
@Composable
internal fun rememberTestShelfEnv(library: Library, width: Dp): ShelfEnv = shelfEnv(width, density = rememberDensity(library.prefs, LayoutScreen.BROWSE))
