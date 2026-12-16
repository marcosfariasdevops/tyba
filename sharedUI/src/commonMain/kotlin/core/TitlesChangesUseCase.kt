package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitlesReload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.runningFold

/** A source's titles language (docs/library.md): a page of the source loads again when it changes, so it shows the new text. */
internal class TitlesChangesUseCase(private val titles: TitlesReload) {
    /** How often [source]'s titles language changed since collection began, from 0; a page keyed on the count loads again on each change. */
    fun changes(source: String): Flow<Int> = titles.changed.filter { it == source }.runningFold(0) { n, _ -> n + 1 }
}
