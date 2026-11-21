package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlin.reflect.KMutableProperty0

internal object Routes {
    const val FEED = "feed"
    // why: under the feed's route, so the nav keeps Feed selected and reselecting Feed returns to its root (#9)
    const val SUBSCRIPTIONS = "feed/subscriptions"
    const val GROUPS = "feed/subscriptions/groups"
    const val GROUP_EDITOR = "feed/subscriptions/groups/edit"
    const val LIBRARY = "library"
    const val BROWSE = "browse"
    const val SETTINGS = "settings"
    const val FAILED_SUBSCRIPTIONS = "settings/failed"
}

/** A top-level place in the nav bar, rail or header. */
internal enum class Destination(val route: String) { Feed(Routes.FEED), Library(Routes.LIBRARY), Browse(Routes.BROWSE) }

internal enum class NavLayout { BOTTOM, RAIL, TOP }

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
 * where Settings goes per [layout], and collapsing the expanded player whenever a page opens.
 * Screens call it through [Shell]; whatever moves the stack without it (system back) is reported with [onStackChanged].
 */
internal class Navigator(
    private val stack: NavStack,
    private val playerExpanded: KMutableProperty0<Boolean>,
    lastDestination: Destination = Destination.Feed,
    settingsSection: SettingsSection? = null,
    editedGroup: Long? = null,
) {
    var layout: NavLayout = NavLayout.BOTTOM

    /** The destination the user is in, or was in before Settings. */
    var lastDestination by mutableStateOf(lastDestination)
        private set
    var settingsSection by mutableStateOf(settingsSection)
    /** The group the group editor shows; null for a new one. */
    var editedGroup by mutableStateOf(editedGroup)
        private set
    private var here by mutableStateOf(stack.top)

    private val reselectedRoutes = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** The route of a destination selected again while at its root, for its screen to scroll to the top. */
    val reselected: SharedFlow<String> = reselectedRoutes

    val inSettings: Boolean get() = here == Routes.SETTINGS || here == Routes.FAILED_SUBSCRIPTIONS
    val atBrowse: Boolean get() = here == Routes.BROWSE
    /** Settings pages show a back button unless Settings is a rail destination of its own. */
    val settingsHasBack: Boolean get() = layout != NavLayout.RAIL

    // why: Settings on a phone is pushed over a destination, and the bottom bar keeps showing which one
    fun highlighted(d: Destination): Boolean = d == lastDestination && (layout == NavLayout.BOTTOM || !inSettings)

    fun onStackChanged() {
        val top = stack.top
        here = top
        if (top is String) Destination.entries.firstOrNull { top == it.route || top.startsWith(it.route + "/") }?.let { lastDestination = it }
    }

    fun select(d: Destination) {
        val leavingSettings = inSettings
        // why: otherwise restoreState would bring a channel page back when switching destinations
        while (stack.top.let { it is ChannelRoute || it is CreatorRoute || it is RemotePlaylistRoute }) stack.pop()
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
    fun showSearch() { if (!atBrowse) select(Destination.Browse) }

    fun openSettings(category: SettingsCategory? = null) {
        if (category != settingsSection?.category) settingsSection = category?.sections?.first()
        if (layout == NavLayout.RAIL) stack.switchTo(Routes.SETTINGS) else stack.navigate(Routes.SETTINGS, singleTop = true)
        onStackChanged()
    }

    /** The Settings entry of the rail or header: opens Settings where it was left. */
    fun selectSettings() { if (!inSettings) openSettings(settingsSection?.category) }

    fun openSubscriptions() = open(Routes.SUBSCRIPTIONS, singleTop = true)
    fun openGroups() = open(Routes.GROUPS)
    fun editGroup(id: Long?) { editedGroup = id; open(Routes.GROUP_EDITOR) }
    fun openFailedSubscriptions() = open(Routes.FAILED_SUBSCRIPTIONS, singleTop = true)
    fun openChannel(r: ChannelRoute) = open(r)
    fun openCreator(r: CreatorRoute) = open(r)
    fun openPlaylist(r: RemotePlaylistRoute) = open(r)

    fun back() { stack.pop(); onStackChanged() }

    private fun open(route: Any, singleTop: Boolean = false) = collapsing { stack.navigate(route, singleTop); onStackChanged() }

    private inline fun collapsing(go: () -> Unit) { playerExpanded.set(false); go() }

    private sealed interface Forward {
        data class Page(val route: Any) : Forward
        data object Player : Forward
    }
    private val forward = ArrayDeque<Forward>()
    // why: forward is only meaningful while the user is still where mouse-back left them
    private var landedOn: Any? = null
    private var landedExpanded = false

    private fun stillLanded() = stack.topId == landedOn && playerExpanded.get() == landedExpanded
    private fun land() { landedOn = stack.topId; landedExpanded = playerExpanded.get(); onStackChanged() }

    /** The mouse's back button: [systemBack] runs the same back handlers as Esc and the ← buttons, and [mouseForward] can undo it. */
    fun mouseBack(systemBack: () -> Unit) {
        if (!stillLanded()) forward.clear()
        val wasExpanded = playerExpanded.get()
        val route = stack.top
        val id = stack.topId
        systemBack()
        when {
            wasExpanded && !playerExpanded.get() -> forward.addLast(Forward.Player)
            id != null && stack.topId != id && route != null -> forward.addLast(Forward.Page(route))
        }
        land()
    }

    /** The mouse's forward button: reopens what [mouseBack] closed, as long as nothing else was opened since. */
    fun mouseForward() {
        if (!stillLanded()) { forward.clear(); return }
        when (val f = forward.removeLastOrNull() ?: return) {
            Forward.Player -> playerExpanded.set(true)
            is Forward.Page -> stack.navigate(f.route, singleTop = f.route is String)
        }
        land()
    }
}
