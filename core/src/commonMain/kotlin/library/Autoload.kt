package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow

/** A paged list that can load its next page by itself as the user scrolls near its end. */
public enum class AutoloadList(internal val key: String) { FEED("feed"), COMMENTS("comments"), SEARCH("search"), CHANNEL("channel"), EXPLORE("explore") }

/** On (the default): the next page loads near the end. Off: a "Load more" button asks for it. */
public fun autoloadPref(list: AutoloadList): Pref<Boolean> = boolPref("autoload.${list.key}", true)

public fun Library.autoload(list: AutoloadList): Flow<Boolean> = pref(autoloadPref(list))
