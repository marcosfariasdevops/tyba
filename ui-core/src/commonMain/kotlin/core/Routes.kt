package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed

/**
 * A fixed page of a top-level place (docs/ui.md): a place's own page, or a sub-page under it that keeps the place selected in the nav and that
 * reselecting the place pops. The places are the [Destination]s and Settings, each with a back stack of its own ([NavState]).
 */
@Serializable
sealed interface PlaceRoute : NavKey {
    /** The place this page is under; a place's own page is its own. */
    val root: PlaceRoot
}

/** A top-level place's own page, the bottom of its back stack. */
@Serializable
sealed interface PlaceRoot : PlaceRoute {
    override val root: PlaceRoot get() = this
}

@Serializable
data object FeedRoute : PlaceRoot

// why: under the Feed, so the nav keeps Feed selected and reselecting Feed returns to its root (#9)
@Serializable
data object SubscriptionsRoute : PlaceRoute {
    override val root: PlaceRoot get() = FeedRoute
}

@Serializable
data object GroupsRoute : PlaceRoute {
    override val root: PlaceRoot get() = FeedRoute
}

@Serializable
data object LibraryRoute : PlaceRoot

@Serializable
data object BrowseRoute : PlaceRoot

@Serializable
data object SettingsRoute : PlaceRoot

@Serializable
data object FailedSubscriptionsRoute : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

@Serializable
data object TunnelInfoRoute : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

/** Asks for the person's own Client ID of [service] (ADR 0005). */
@Serializable
data class TrackerKeyRoute(val service: TrackerService) : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

/** The Telegram account: its key, the sign-in, and the page of a connected one (docs/telegram.md). */
@Serializable
data object TelegramAccountRoute : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

/** The picker of the account's channels. */
@Serializable
data object TelegramChannelsRoute : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

/** The history of translations by AI, on the translation [entry] when it is given. */
@Serializable
data class TranslationHistoryRoute(val entry: String? = null) : PlaceRoute {
    override val root: PlaceRoot get() = SettingsRoute
}

/** Every top-level place in the nav's order; the Feed's back stack lies under whichever place shows. */
val places: List<PlaceRoot> = listOf(FeedRoute, LibraryRoute, BrowseRoute, SettingsRoute)

/** A top-level place in the navigation bar or rail. */
enum class Destination(val root: PlaceRoot) { Feed(FeedRoute), Library(LibraryRoute), Browse(BrowseRoute) }

/** Every route a back stack holds, so the stacks are saved across process death; a platform without reflection needs each one listed. */
@OptIn(ExperimentalSerializationApi::class)
val navKeys: SerializersModule = SerializersModule {
    polymorphic(NavKey::class) {
        subclassesOfSealed<PlaceRoute>()
        pushedKinds.forEach { register(it) }
    }
}

private fun <T : PushedRoute> PolymorphicModuleBuilder<NavKey>.register(kind: PushedKind<T>) = subclass(kind.type, kind.serializer)

/** The diagnostics name of the page [key] opens: a pushed kind's own name, else its place's. Never carries an id or a title. */
fun screenName(key: NavKey): String = when (key) {
    is PlaceRoute -> Destination.entries.firstOrNull { it.root == key.root }?.name?.lowercase() ?: "settings"
    else -> pushedKinds.firstOrNull { it.type.isInstance(key) }?.name ?: "page"
}
