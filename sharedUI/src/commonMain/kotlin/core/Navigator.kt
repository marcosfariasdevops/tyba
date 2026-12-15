package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

internal object Routes {
    const val FEED = "feed"

    // why: under the feed's route, so the nav keeps Feed selected and reselecting Feed returns to its root (#9)
    const val SUBSCRIPTIONS = "feed/subscriptions"
    const val GROUPS = "feed/subscriptions/groups"
    const val LIBRARY = "library"
    const val BROWSE = "browse"
    const val SETTINGS = "settings"
    const val FAILED_SUBSCRIPTIONS = "settings/failed"
    const val TUNNEL_INFO = "settings/tunnel"
}

/** A top-level place in the navigation bar or rail. */
internal enum class Destination(val route: String) { Feed(Routes.FEED), Library(Routes.LIBRARY), Browse(Routes.BROWSE) }

/** Which group or auto-category [GroupsScreen] should open focused on. */
internal sealed interface GroupsFocus {
    data class UserGroup(val groupId: Long) : GroupsFocus
    data class AutoCategory(val category: String) : GroupsFocus
}

/** The back stack the [Navigator] drives: `NavController` in the app, a list in tests. A route is a [String] or a typed route object. */
internal interface NavStack {
    /** The top entry's route, or null while the stack is empty. */
    val top: Any?

    /** Tells two entries with the same route apart, so a page reopened under it counts as a new one. */
    val topId: Any?
    fun navigate(route: Any, singleTop: Boolean = false)
    fun pop()

    /** Pops down to [route], keeping it. */
    fun popTo(route: String)

    /** Goes to the top-level [route]: saves what is above the start destination and brings back what [route] held when it was left. */
    fun switchTo(route: String)
}

/**
 * Where the app is and how it moves: the selected destination, the back-stack rules for the pages pushed over it,
 * Settings as the last item of the navigation, and closing the overlays (the player, the reader) whenever a page opens.
 * Screens call it through [Shell]; whatever moves the stack without it (system back) is reported with [onStackChanged].
 */
internal class Navigator(
    private val stack: NavStack,
    private val overlays: Overlays,
    lastDestination: Destination = Destination.Feed,
    settingsSection: SettingsSection? = null,
) {
    /** The destination the user is in, or was in before Settings. */
    var lastDestination by mutableStateOf(lastDestination)
        private set
    var settingsSection by mutableStateOf(settingsSection)
    var groupsFocus by mutableStateOf<GroupsFocus?>(null)
    private var here by mutableStateOf(stack.top)

    private val reselectedRoutes = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** The route of a destination selected again while at its root, for its screen to scroll to the top. */
    val reselected: SharedFlow<String> = reselectedRoutes

    val inSettings: Boolean get() = here == Routes.SETTINGS || here == Routes.FAILED_SUBSCRIPTIONS || here == Routes.TUNNEL_INFO
    val atBrowse: Boolean get() = here == Routes.BROWSE
    fun highlighted(d: Destination): Boolean = d == lastDestination && !inSettings

    fun onStackChanged() {
        val top = stack.top
        here = top
        if (top is String) Destination.entries.firstOrNull { top == it.route || top.startsWith(it.route + "/") }?.let { lastDestination = it }
    }

    fun select(d: Destination) {
        val leavingSettings = inSettings
        // why: otherwise restoreState would bring a channel page back when switching destinations
        while (stack.top is PushedRoute) stack.pop()
        // why: leaving Settings through the nav drops it from the stack, or it would be saved and restored as part of the destination under it
        if (leavingSettings) stack.pop()
        val at = stack.top as? String
        when {
            at == d.route -> if (!leavingSettings) reselectedRoutes.tryEmit(d.route)
            at?.startsWith(d.route + "/") == true -> if (!leavingSettings) stack.popTo(d.route)
            else -> stack.switchTo(d.route)
        }
        onStackChanged()
    }

    /** Brings the Feed up from outside the app (a notification, the tray). */
    fun showFeed() = collapsing { select(Destination.Feed) }

    /** Shows search results in Browse, unless they are already on screen. */
    fun showSearch() {
        if (!atBrowse) select(Destination.Browse)
    }

    fun openSettings(category: SettingsCategory? = null) {
        if (category != settingsSection?.category) settingsSection = category?.sections?.first()
        stack.switchTo(Routes.SETTINGS)
        onStackChanged()
    }

    /** Opens Settings on [section]: its category's page, landed on the section's header (docs/ui.md). */
    fun openSettings(section: SettingsSection) {
        settingsSection = section
        stack.switchTo(Routes.SETTINGS)
        onStackChanged()
    }

    /** The Settings entry of the bar or rail: opens Settings where it was left. */
    fun selectSettings() {
        if (!inSettings) openSettings(settingsSection?.category)
    }

    fun openSubscriptions() = open(Routes.SUBSCRIPTIONS, singleTop = true)
    fun openGroups(focus: GroupsFocus? = null) {
        groupsFocus = focus
        open(Routes.GROUPS)
    }
    fun openFailedSubscriptions() = open(Routes.FAILED_SUBSCRIPTIONS, singleTop = true)
    fun openTunnelInfo() = open(Routes.TUNNEL_INFO, singleTop = true)
    fun openChannel(r: ChannelRoute) = open(r)
    fun openSeries(r: SeriesRoute) = open(r)

    /** A followed channel's page, or a followed series' (ADR 0019). */
    fun openSubscription(sub: Subscription) = if (sub.kind == SubscriptionKind.SERIES) openSeries(SeriesRoute(sub.source, sub.creatorId, sub.name, sub.avatar)) else openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar))
    fun openMediaLink(r: MediaLinkRoute) = open(r)
    fun openPlaylist(r: RemotePlaylistRoute) = open(r)
    fun openTag(r: TagRoute) = open(r)

    // why: pushed over Browse, whose destination stays selected, so Back returns to it with its scroll
    fun openBrowseSource(r: BrowseSourceRoute) = open(r)
    fun openBrowseSection(r: BrowseSectionRoute) = open(r)
    fun openBrowseResults(r: BrowseResultsRoute) = open(r)

    fun back() {
        stack.pop()
        onStackChanged()
    }

    private fun open(route: Any, singleTop: Boolean = false) = collapsing {
        stack.navigate(route, singleTop)
        onStackChanged()
    }

    private inline fun collapsing(go: () -> Unit) {
        overlays.closeAll()
        go()
    }

    private sealed interface Forward {
        data class Page(val route: Any) : Forward
        data class Reopen(val overlay: Overlay) : Forward
    }
    private val forward = ArrayDeque<Forward>()

    // why: forward is only meaningful while the user is still where mouse-back left them
    private var landedOn: Any? = null
    private var landedOverlay: Overlay? = null

    private fun stillLanded() = stack.topId == landedOn && overlays.open === landedOverlay
    private fun land() {
        landedOn = stack.topId
        landedOverlay = overlays.open
        onStackChanged()
    }

    /** The mouse's back button: [systemBack] runs the same back handlers as Esc and the ← buttons, and [mouseForward] can undo it. */
    fun mouseBack(systemBack: () -> Unit) {
        if (!stillLanded()) forward.clear()
        val wasOpen = overlays.open
        val route = stack.top
        val id = stack.topId
        systemBack()
        when {
            wasOpen != null && wasOpen.reopenable && !wasOpen.isOpen -> forward.addLast(Forward.Reopen(wasOpen))
            id != null && stack.topId != id && route != null -> forward.addLast(Forward.Page(route))
        }
        land()
    }

    /** The mouse's forward button: reopens what [mouseBack] closed, as long as nothing else was opened since. */
    fun mouseForward() {
        if (!stillLanded()) {
            forward.clear()
            return
        }
        when (val f = forward.removeLastOrNull() ?: return) {
            is Forward.Reopen -> f.overlay.reopen()
            is Forward.Page -> stack.navigate(f.route, singleTop = f.route is String)
        }
        land()
    }
}
