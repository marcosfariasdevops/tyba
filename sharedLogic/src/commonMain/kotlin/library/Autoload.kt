package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import kotlinx.coroutines.flow.Flow

/** A paged list that can load its next page by itself as the user scrolls near its end. */
public enum class AutoloadList(internal val key: String) { FEED("feed"), COMMENTS("comments"), SEARCH("search"), CHANNEL("channel"), EXPLORE("explore") }

/** On (the default): the next page loads near the end. Off: a "Load more" button asks for it. */
public fun autoloadPref(list: AutoloadList): Pref<Boolean> = boolPref("autoload.${list.key}", PrefScope.SYNCED, true)

public fun Library.autoload(list: AutoloadList): Flow<Boolean> = pref(autoloadPref(list))

/** From this gap between calls, a source counts as under load. */
internal const val BUSY_GAP_MILLIS: Long = 2_000

/** [source] (an extension id or a source key) is refusing or pacing calls (its rate limit backed off), so lists stop loading from it by themselves. */
public fun Library.sourceBusy(source: String): Boolean {
    val ext = parseSourceKey(source).first
    return pacers.blockedFor(ext) > 0 || pacers.autoGap(ext) >= BUSY_GAP_MILLIS
}
