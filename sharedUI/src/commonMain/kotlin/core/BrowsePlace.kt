package io.gitlab.marcosfariasdev.tyba.sharedui.core

/** Where Browse's content and search are: a type's home, or one source's page (docs/library.md). */
internal sealed interface BrowsePlace {
    data object Home : BrowsePlace
    data class Source(val key: String) : BrowsePlace
}

/** The keys the search asks: the one a typed key prefix chose ([only]), else every searchable source after "Search everywhere" ([widened]), else the place's own. */
internal fun searchedKeys(only: String?, widened: Boolean, place: List<String>, everything: List<String>): List<String> = only?.let(::listOf) ?: if (widened) everything else place
