package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** The page of the translations by AI that Settings shows next: the providers'. */
sealed interface TranslationFocus {
    data object Provider : TranslationFocus
}

/** Which group or auto-category [GroupsScreen] should open focused on. */
sealed interface GroupsFocus {
    data class UserGroup(val groupId: Long) : GroupsFocus
    data class AutoCategory(val category: String) : GroupsFocus
}

/**
 * Where the app is and how it moves: the selected destination, the back-stack rules for the pages pushed over it,
 * Settings as the last item of the navigation, and closing the overlays (the player, the reader) whenever a page opens.
 * Screens call it through [Shell]; App's `NavDisplay` shows [stack] and sends system back to [back].
 */
class Navigator(
    private val stack: NavState,
    private val overlays: Overlays,
    lastDestination: Destination = Destination.Feed,
    settingsSection: SettingsSection? = null,
) {
    /** The destination the user is in, or was in before Settings. */
    var lastDestination by mutableStateOf(lastDestination)
        private set
    var settingsSection by mutableStateOf(settingsSection)
    var groupsFocus by mutableStateOf<GroupsFocus?>(null)

    /** The section that the Library shows next, whatever it was left on; the Library takes it. */
    var libraryFocus by mutableStateOf<LibrarySection?>(null)

    /** The follow whose next release the Feed's Upcoming shows next; the Feed takes it. */
    var upcomingFocus by mutableStateOf<SubKey?>(null)

    /** The page of the translations that Settings opens next; Settings takes it. */
    var translationFocus by mutableStateOf<TranslationFocus?>(null)

    private val reselectedRoots = MutableSharedFlow<PlaceRoot>(extraBufferCapacity = 1)

    /** The place of a destination selected again while at its own page, for its screen to scroll to the top. */
    val reselected: SharedFlow<PlaceRoot> = reselectedRoots

    // why: a page pushed over Settings (a channel from Failed subscriptions) keeps Settings the place showing
    val inSettings: Boolean get() = stack.current == SettingsRoute
    fun highlighted(d: Destination): Boolean = d == lastDestination && !inSettings

    // why: the place showing is the destination, whatever page tops its stack; Settings keeps the destination it was opened over selected
    private fun moved() {
        Destination.entries.firstOrNull { it.root == stack.current }?.let { lastDestination = it }
    }

    fun select(d: Destination) {
        val leavingSettings = inSettings
        // why: otherwise the place would show the channel page again when it is selected next
        while (stack.top is PushedRoute) stack.pop()
        // why: leaving Settings through the nav drops the page it was on, so it opens at the page it was left on, not a sub-page
        if (leavingSettings) stack.pop()
        when {
            stack.current != d.root -> stack.switchTo(d.root)
            stack.top == d.root -> if (!leavingSettings) reselectedRoots.tryEmit(d.root)
            !leavingSettings -> stack.popToRoot()
        }
        moved()
    }

    /** Brings the Feed up from outside the app (a notification, the tray). */
    fun showFeed() = collapsing { select(Destination.Feed) }

    /** Shows Browse's own page, whose search asks the most, also when Browse was left on the page of a source. */
    fun showSearch() = showBrowseSource(null)

    fun openSettings(category: SettingsCategory? = null) {
        if (category != settingsSection?.category) settingsSection = category?.sections?.first()
        stack.switchTo(SettingsRoute)
        moved()
    }

    /** Opens Settings on [section]: its category's page, landed on the section's header (docs/ui.md). A page left open over Settings closes, as it would cover the section. */
    fun openSettings(section: SettingsSection) {
        settingsSection = section
        stack.switchTo(SettingsRoute)
        stack.popToRoot()
        moved()
    }

    /** Opens Settings on what [focus] names, over what is playing or being read. */
    fun openTranslation(focus: TranslationFocus) = collapsing {
        translationFocus = focus
        openSettings(SettingsSection.AI)
    }

    /** Opens the history of translations, on the translation [entry] when it is given; Back returns to the page that led to it. */
    fun openTranslationHistory(entry: String? = null) = open(TranslationHistoryRoute(entry), singleTop = true)

    /** The Settings entry of the bar or rail: opens Settings where it was left, or goes back from a page opened over it. */
    fun selectSettings() {
        if (inSettings) stack.popToRoot() else openSettings(settingsSection?.category)
    }

    /** Shows the Library on its Downloads. */
    fun openDownloads() = openLibrary(LibrarySection.DOWNLOADS)

    /** Shows the Library on [section]. */
    fun openLibrary(section: LibrarySection) {
        libraryFocus = section
        collapsing { select(Destination.Library) }
    }

    /** Shows the next release of [follow] in the Feed's Upcoming. */
    fun openUpcoming(follow: SubKey) {
        upcomingFocus = follow
        collapsing { select(Destination.Feed) }
    }

    /** What is over the pages now: the player, a reader or the media viewer; null while the pages show. */
    val cover: Overlay? get() = overlays.open

    fun openSubscriptions() = open(SubscriptionsRoute, singleTop = true)
    fun openGroups(focus: GroupsFocus? = null) {
        groupsFocus = focus
        open(GroupsRoute)
    }
    fun openFailedSubscriptions() = open(FailedSubscriptionsRoute, singleTop = true)
    fun openTunnelInfo() = open(TunnelInfoRoute, singleTop = true)
    fun openTrackerKey(service: TrackerService) = open(TrackerKeyRoute(service), singleTop = true)
    fun openTelegram() = open(TelegramAccountRoute, singleTop = true)
    fun openTelegramChannels() = open(TelegramChannelsRoute, singleTop = true)
    fun openChannel(r: ChannelRoute) = open(r)
    fun openSeries(r: SeriesRoute) = open(r)
    fun openFilm(r: FilmRoute) = open(r)

    /** A followed channel's page, or a followed series' (ADR 0019). */
    fun openSubscription(sub: Subscription) = if (sub.kind == SubscriptionKind.SERIES) openSeries(SeriesRoute(sub.source, sub.creatorId, sub.name, sub.avatar)) else openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar))
    fun openMediaLink(r: MediaLinkRoute) = open(r)
    fun openPlaylist(r: RemotePlaylistRoute) = open(r)
    fun openTag(r: TagRoute) = open(r)

    // why: pushed over Browse, whose destination stays selected, so Back returns to it with its scroll
    fun openBrowseSection(r: BrowseSectionRoute) = open(r)

    /** Shows the page of [source] picked from Browse's list of sources, or with null every source: it takes the place of the pages over Browse's own, so Back returns to all sources. */
    fun showBrowseSource(source: String?) = collapsing {
        // why: a place left for Browse drops its pushed pages, as when Browse is picked in the nav
        if (stack.current != BrowseRoute) select(Destination.Browse)
        val page = source?.let(::BrowseSourceRoute)
        if (stack.top != (page ?: BrowseRoute)) {
            stack.popToRoot()
            if (page != null) stack.push(page)
        }
        moved()
    }

    fun openJointMedia(r: JointMediaRoute) = open(r)
    fun openBrowseResults(r: BrowseResultsRoute) = open(r)

    /** Back on the stack: system back through `NavDisplay`, and the ← of a page. */
    fun back() {
        stack.pop()
        moved()
    }

    private fun open(page: NavKey, singleTop: Boolean = false) = collapsing {
        stack.push(page, singleTop)
        moved()
    }

    private inline fun collapsing(go: () -> Unit) {
        overlays.closeAll()
        go()
    }

    private sealed interface Forward {
        data class Page(val page: NavKey) : Forward
        data class Reopen(val overlay: Overlay) : Forward
    }
    private val forward = ArrayDeque<Forward>()

    // why: forward is only meaningful while the user is still where mouse-back left them
    private var landedOn = -1
    private var landedOverlay: Overlay? = null

    private fun stillLanded() = stack.moves == landedOn && overlays.open === landedOverlay
    private fun land() {
        landedOn = stack.moves
        landedOverlay = overlays.open
        moved()
    }

    /** The mouse's back button: [systemBack] runs the same back handlers as Esc and the ← buttons, and [mouseForward] can undo it. */
    fun mouseBack(systemBack: () -> Unit) {
        if (!stillLanded()) forward.clear()
        val wasOpen = overlays.open
        val page = stack.top
        val moves = stack.moves
        systemBack()
        when {
            wasOpen != null && wasOpen.reopenable && !wasOpen.isOpen -> forward.addLast(Forward.Reopen(wasOpen))
            stack.moves != moves -> forward.addLast(Forward.Page(page))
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

            // why: Back from a place's own page showed the Feed, so forward shows that place again, with its stack
            is Forward.Page -> if (f.page is PlaceRoot) stack.switchTo(f.page) else stack.push(f.page, singleTop = f.page is PlaceRoute)
        }
        land()
    }
}
