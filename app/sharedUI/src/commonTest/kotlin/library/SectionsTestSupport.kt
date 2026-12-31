package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadsRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManagerDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.ShelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.SubscribeRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.DownloadsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryPaused
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.player.UpNextUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow

// why: the library sections' ViewModels take the shared use cases of core, which Koin builds at the destination; a test builds them over the same in-memory library

/** The item menu's actions over [graph] and its fixture's downloads, as Koin builds them. */
internal fun sectionItemActions(graph: TestGraph): ItemActions = testItemActions(graph)

internal fun sectionItemStatus(graph: TestGraph, history: HistoryRepository = graph.history) = ItemStatusUseCase(history, graph.artwork, graph.queueRepository)

internal fun sectionContentGate(graph: TestGraph) = ContentGateUseCase(graph.prefs, graph.gatekeeper)

/** What the user keeps of each type of media in [graph], with the downloads of its own database. */
internal fun sectionKeptMedia(graph: TestGraph, downloads: DownloadsRepository = ManagerDownloads(fixtureOf(graph).downloads), default: CoroutineDispatcher = Dispatchers.Unconfined) = KeptMediaUseCase(graph.playlistRepository, downloads, graph.history, graph.subscriptions, default)

internal fun sectionDensity(graph: TestGraph) = LayoutDensityUseCase(graph.prefs)

internal fun sectionInstalledSources(graph: TestGraph) = InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get())

internal fun sectionSearchKeys(graph: TestGraph) = SearchKeysUseCase(graph.prefs, graph.browse)

internal fun sectionLinks(graph: TestGraph) = LinkTrustUseCase(graph.linkResolver, graph.gatekeeper)

internal fun sectionUpNext(graph: TestGraph) = UpNextUseCase(graph.channels)

internal fun sectionTitles(graph: TestGraph) = TitlesChangesUseCase(graph.titles)

/** History's ViewModel over [graph], as Koin builds it at the destination (docs/ui.md); [history] and [paused] stand in for the library's own when a test fakes them, and its work is done inline by [default]. */
internal fun sectionHistoryViewModel(
    graph: TestGraph,
    handle: SavedStateHandle = SavedStateHandle(),
    history: HistoryRepository = graph.history,
    paused: HistoryPaused = HistoryPaused { graph.prefs.pref(HistoryPausedPref) },
    default: CoroutineDispatcher = Dispatchers.Unconfined,
): HistoryViewModel = HistoryViewModel(
    history,
    paused,
    handle,
    graph.prefs,
    sectionItemStatus(graph, history),
    sectionInstalledSources(graph),
    graph.mediaLinkRepository,
    sectionDensity(graph),
    sectionContentGate(graph),
    sectionItemActions(graph),
    WorkArtUseCase(graph.subscriptions, graph.artwork),
    default,
)

/** Downloads' ViewModel over [graph] and the downloads of [repo], as Koin builds it at the destination (docs/ui.md), with its work done inline by [default]. */
internal fun sectionDownloadsViewModel(
    graph: TestGraph,
    repo: DownloadsRepository,
    handle: SavedStateHandle = SavedStateHandle(),
    default: CoroutineDispatcher = Dispatchers.Unconfined,
): DownloadsViewModel = DownloadsViewModel(
    repo,
    { graph.prefs.pref(ArchiveCapPref) },
    handle,
    graph.prefs,
    sectionItemStatus(graph),
    sectionInstalledSources(graph),
    sectionDensity(graph),
    sectionContentGate(graph),
    sectionItemActions(graph),
    graph.get(),
    default,
)

/** Browse's ViewModel over [graph], as Koin builds it for App (docs/ui.md), with [handle] as its saved state. */
internal fun sectionBrowseViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = BrowseViewModel(
    graph.browse,
    graph.prefs,
    handle,
    sectionInstalledSources(graph),
    sectionSearchKeys(graph),
    sectionDensity(graph),
    sectionContentGate(graph),
    sectionItemStatus(graph),
    graph.subscriptions,
    graph.groups,
    sectionItemActions(graph),
    graph.channels,
    graph.inbox,
    sectionLinks(graph),
)

/** What the cards of a Browse page need, over no library: a card's menu offers nothing and a tap does nothing. */
internal fun shelfEnv(
    width: Dp,
    subs: List<Subscription> = emptyList(),
    names: Map<String, String> = emptyMap(),
    icons: Map<String, ByteArray> = emptyMap(),
    density: FeedDensity = FeedDensity.AUTO,
    prefs: PrefStore? = null,
    languages: Map<String, List<String>> = emptyMap(),
    // why: last, so the tests' trailing lambda stays the subscribe action
    onSubscribe: (SubscribeRequest) -> Unit = {},
): ShelfEnv = ShelfEnv(width, subs, names, icons, density, ItemMenuEvents({ _, _ -> emptyFlow() }, { _, _ -> emptyList() }, { _, _ -> null }, { _, _ -> }), {}, ItemStatuses(), onSubscribe, prefs, languages)

/** Settings › Sources & extensions' ViewModel over [graph], as Koin builds it (docs/ui.md), with [handle] as its saved state. */
internal fun sectionExtensionsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): ExtensionsViewModel = ExtensionsViewModel(
    graph.extensions,
    handle,
    graph.prefs,
    sectionInstalledSources(graph),
    sectionSearchKeys(graph),
    graph.mediaLinkRepository,
    graph.streams,
    graph.deviceSync,
    graph.sourceRelay,
    graph.device,
    graph.get(),
    graph.clock,
)

/** [shelfEnv] whose density follows [graph]'s Browse layout choice, as the page's ViewModel gives it. */
@Composable
internal fun rememberTestShelfEnv(graph: TestGraph, width: Dp): ShelfEnv = shelfEnv(width, density = rememberDensity(graph.prefs, LayoutScreen.BROWSE), prefs = graph.prefs)
