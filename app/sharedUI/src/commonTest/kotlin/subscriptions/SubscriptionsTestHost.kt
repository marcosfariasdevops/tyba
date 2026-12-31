package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

/** The shared use cases of core (docs/ui.md) over [graph]'s repositories, as `coreUiModule` builds them for a destination's ViewModel. */
internal class TestCore(graph: TestGraph) {
    val status = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

    // why: the menu's actions need the test player's downloads, which only the ViewModels with an item menu read
    val actions by lazy { ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, testPlayerUi(graph).downloads, graph.tracking) }
    val links = LinkTrustUseCase(graph.linkResolver, graph.gatekeeper)
    val gate = ContentGateUseCase(graph.prefs, graph.gatekeeper)
    val density = LayoutDensityUseCase(graph.prefs)
    val sources = InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get())
    val titles = TitlesChangesUseCase(graph.titles)
}

/** The Subscriptions ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state; [subscriptions] and [mediaLinks] stand in for the stored ones, and its work is done inline by [default]. */
internal fun testSubscriptionsViewModel(
    graph: TestGraph,
    handle: SavedStateHandle = SavedStateHandle(),
    subscriptions: SubscriptionRepository = graph.subscriptions,
    default: CoroutineDispatcher = Dispatchers.Unconfined,
    mediaLinks: MediaLinkRepository = graph.mediaLinkRepository,
): SubscriptionsViewModel {
    val core = TestCore(graph)
    return SubscriptionsViewModel(subscriptions, graph.groups, mediaLinks, graph.feed, graph.inbox, graph.titles, graph.prefs, core.density, core.sources, handle, default)
}

/** [graph]'s media links with [found] as the suggested ones, so a test says when they arrive. */
internal fun suggesting(graph: TestGraph, found: Flow<List<LinkSuggestion>>): MediaLinkRepository = object : MediaLinkRepository by graph.mediaLinkRepository {
    override fun linkSuggestions() = found
}

/** The Groups ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testGroupsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): GroupsViewModel {
    val core = TestCore(graph)
    return GroupsViewModel(graph.groups, graph.prefs, core.density, core.sources, handle)
}

/** The Failed subscriptions ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testFailedSubscriptionsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): FailedSubscriptionsViewModel = FailedSubscriptionsViewModel(graph.subscriptions, graph.feed, TestCore(graph).sources, handle)

/** The Channel ViewModel of [route] over [graph], as Koin builds it at the destination (docs/ui.md): the route is its Koin parameter, [handle] its entry's saved state. */
internal fun testChannelViewModel(
    graph: TestGraph,
    route: ChannelRoute,
    handle: SavedStateHandle = SavedStateHandle(),
): ChannelViewModel {
    val core = TestCore(graph)
    return ChannelViewModel(
        graph.subscriptions, graph.channels, graph.mediaLinkRepository, graph.feed, graph.prefs, graph.groups, graph.playlistRepository,
        core.status, core.actions, core.links, core.gate, core.titles, core.density, core.sources, graph.get(), route, handle,
    )
}

/** The editor of group [groupId] (a new one when null) over [graph], with a draft of its own, as Groups draws it. */
@Composable
internal fun TestGroupEditor(graph: TestGraph, groupId: Long?, onDone: () -> Unit) = TestGroupEditor(graph, remember { GroupDraft(groupId) }, onDone)

/** The editor of [draft] over [graph], as Groups draws it. */
@Composable
internal fun TestGroupEditor(graph: TestGraph, draft: GroupDraft, onDone: () -> Unit) {
    val grouped by remember { graph.groups.grouped() }.collectAsState(null)
    val categories by remember { graph.groups.channelCategories() }.collectAsState(emptyMap())
    val sources by remember { InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get()).sources() }.collectAsState(InstalledSources())
    GroupEditor(sources, grouped, categories, draft, onSave = { draft.save(graph.groups) }, onDone = onDone)
}
