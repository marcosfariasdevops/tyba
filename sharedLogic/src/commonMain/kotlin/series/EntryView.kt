package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges

/** The order a volume's entries are listed in: as the source lists them or the user put them in a volume of their own, or the other way round. */
public enum class EntryOrder { READING, NEWEST_FIRST }

/**
 * What the list of a volume shows of its loaded entries (docs/library.md): the ones whose title, number or release group holds every word of
 * [query], and of those only the [unfinished], [downloaded] or [pending] (waiting in the Inbox) ones and the ones with a release in [language].
 */
public data class EntryView(
    val query: String = "",
    val order: EntryOrder = EntryOrder.READING,
    val unfinished: Boolean = false,
    val downloaded: Boolean = false,
    val pending: Boolean = false,
    val language: String? = null,
) {
    /** Entries may be left out. */
    val filters: Boolean get() = query.isNotBlank() || unfinished || downloaded || pending || language != null

    /** Entries may be left out or listed in another order, so the list of a part loaded volume is not its beginning. */
    val changes: Boolean get() = filters || order != EntryOrder.READING
}

private val BLANKS = Regex("\\s+")

/**
 * These entries as [view] shows them. An entry is one row however many releases it has: finished, downloaded or pending in one of them is enough. With a
 * language, a row opens the release in it. Entries without a number keep their place between the ones around them.
 */
public fun List<EntryTranslations>.viewed(view: EntryView, finished: (String) -> Boolean, downloaded: (String) -> Boolean, pending: (String) -> Boolean): List<EntryTranslations> {
    val words = view.query.trim().split(BLANKS).filter { it.isNotEmpty() }
    val shown = mapNotNull { e -> view.language?.let { e.openingIn(it) } ?: e.takeIf { view.language == null } }.filter { e ->
        (!view.unfinished || e.itemIds.none(finished)) &&
            (!view.downloaded || e.itemIds.any(downloaded)) &&
            (!view.pending || e.itemIds.any(pending)) &&
            words.all { word -> e.translations.any { it.holds(word) } }
    }
    return if (view.order == EntryOrder.NEWEST_FIRST) shown.asReversed() else shown
}

private fun EntryTranslations.openingIn(language: String): EntryTranslations? {
    val (first, rest) = translations.partition { it.language.equals(language, ignoreCase = true) }
    return if (first.isEmpty()) null else copy(translations = first + rest)
}

private fun Item.holds(word: String): Boolean = title.contains(word, ignoreCase = true) ||
    group?.contains(word, ignoreCase = true) == true ||
    entry?.number?.let { chapterRanges(listOf(it)).startsWith(word) } == true
