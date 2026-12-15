package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

/** A paged list that can load its next page by itself as the user scrolls near its end. */
public enum class AutoloadList(internal val key: String) { FEED("feed"), COMMENTS("comments"), SEARCH("search"), CHANNEL("channel"), EXPLORE("explore") }

/** On (the default): the next page loads near the end. Off: a "Load more" button asks for it. */
public fun autoloadPref(list: AutoloadList): Pref<Boolean> = boolPref("autoload.${list.key}", PrefScope.SYNCED, true)

/** From this gap between calls, a source counts as under load. */
internal const val BUSY_GAP_MILLIS: Long = 2_000
