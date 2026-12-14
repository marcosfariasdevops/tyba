package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsViewModel

/** The shared use cases of core (docs/ui.md) over [library]'s repositories, as `coreUiModule` builds them for a destination's ViewModel. */
internal class TestCore(library: Library) {
    val status = ItemStatusUseCase(library.history, library.artwork, library.queueRepository)

    // why: the menu's actions need the test player's downloads, which only the ViewModels with an item menu read
    val actions by lazy { ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, testPlayerUi(library).downloads) }
    val links = LinkTrustUseCase(library.linkResolver, library.gatekeeper)
    val gate = ContentGateUseCase(library.prefs, library.gatekeeper)
    val density = LayoutDensityUseCase(library.prefs)
    val sources = InstalledSourcesUseCase(library.extensions, library.prefs)
    val titles = TitlesChangesUseCase(library.titles)
}

/** The Subscriptions ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testSubscriptionsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): SubscriptionsViewModel {
    val core = TestCore(library)
    return SubscriptionsViewModel(library.subscriptions, library.groups, library.mediaLinkRepository, library.feed, library.titles, library.prefs, core.density, core.sources, handle)
}

/** The Groups ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testGroupsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): GroupsViewModel {
    val core = TestCore(library)
    return GroupsViewModel(library.groups, library.prefs, core.density, core.sources, handle)
}

/** The Failed subscriptions ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testFailedSubscriptionsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): FailedSubscriptionsViewModel = FailedSubscriptionsViewModel(library.subscriptions, library.feed, TestCore(library).sources, handle)

/** The Channel ViewModel of [route] over [library], as Koin builds it at the destination (docs/ui.md): Navigation puts the route's arguments in the saved state. */
internal fun testChannelViewModel(
    library: Library,
    route: ChannelRoute,
    handle: SavedStateHandle = SavedStateHandle(mapOf("source" to route.source, "creatorId" to route.creatorId, "name" to route.name, "avatar" to route.avatar)),
): ChannelViewModel {
    val core = TestCore(library)
    return ChannelViewModel(
        library.subscriptions, library.channels, library.mediaLinkRepository, library.feed, library.prefs, library.groups, library.playlistRepository,
        core.status, core.actions, core.links, core.gate, core.titles, core.density, core.sources, handle,
    )
}

/** The editor of group [groupId] (a new one when null) over [library], with a draft of its own, as Groups draws it. */
@Composable
internal fun TestGroupEditor(library: Library, groupId: Long?, onDone: () -> Unit) = TestGroupEditor(library, remember { GroupDraft(groupId) }, onDone)

/** The editor of [draft] over [library], as Groups draws it. */
@Composable
internal fun TestGroupEditor(library: Library, draft: GroupDraft, onDone: () -> Unit) {
    val grouped by remember { library.groups.grouped() }.collectAsState(null)
    val categories by remember { library.groups.channelCategories() }.collectAsState(emptyMap())
    val sources by remember { InstalledSourcesUseCase(library.extensions, library.prefs).sources() }.collectAsState(InstalledSources())
    GroupEditor(sources, grouped, categories, draft, onSave = { draft.save(library.groups) }, onDone = onDone)
}
