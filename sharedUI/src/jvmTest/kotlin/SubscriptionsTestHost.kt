package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** The shared use cases of core (docs/ui.md) over [graph]'s repositories, as `coreUiModule` builds them for a destination's ViewModel. */
internal class TestCore(graph: TestGraph) {
    val status = ItemStatusUseCase(graph.history, graph.artwork, graph.queueRepository)

    // why: the menu's actions need the test player's downloads, which only the ViewModels with an item menu read
    val actions by lazy { ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, testPlayerUi(graph).downloads) }
    val links = LinkTrustUseCase(graph.linkResolver, graph.gatekeeper)
    val gate = ContentGateUseCase(graph.prefs, graph.gatekeeper)
    val density = LayoutDensityUseCase(graph.prefs)
    val sources = InstalledSourcesUseCase(graph.extensions, graph.prefs)
    val titles = TitlesChangesUseCase(graph.titles)
}

/** The Subscriptions ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testSubscriptionsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): SubscriptionsViewModel {
    val core = TestCore(graph)
    return SubscriptionsViewModel(graph.subscriptions, graph.groups, graph.mediaLinkRepository, graph.feed, graph.titles, graph.prefs, core.density, core.sources, handle)
}

/** The Groups ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testGroupsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): GroupsViewModel {
    val core = TestCore(graph)
    return GroupsViewModel(graph.groups, graph.prefs, core.density, core.sources, handle)
}

/** The Failed subscriptions ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testFailedSubscriptionsViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): FailedSubscriptionsViewModel = FailedSubscriptionsViewModel(graph.subscriptions, graph.feed, TestCore(graph).sources, handle)

/** The Channel ViewModel of [route] over [graph], as Koin builds it at the destination (docs/ui.md): Navigation puts the route's arguments in the saved state. */
internal fun testChannelViewModel(
    graph: TestGraph,
    route: ChannelRoute,
    handle: SavedStateHandle = SavedStateHandle(mapOf("source" to route.source, "creatorId" to route.creatorId, "name" to route.name, "avatar" to route.avatar)),
): ChannelViewModel {
    val core = TestCore(graph)
    return ChannelViewModel(
        graph.subscriptions, graph.channels, graph.mediaLinkRepository, graph.feed, graph.prefs, graph.groups, graph.playlistRepository,
        core.status, core.actions, core.links, core.gate, core.titles, core.density, core.sources, handle,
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
    val sources by remember { InstalledSourcesUseCase(graph.extensions, graph.prefs).sources() }.collectAsState(InstalledSources())
    GroupEditor(sources, grouped, categories, draft, onSave = { draft.save(graph.groups) }, onDone = onDone)
}
