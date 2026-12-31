package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import kotlinx.coroutines.flow.Flow

/**
 * The kinds of work the history is filtered by; a translation is of one at most. A video or live of a series, and the series itself, is under [SERIES] and not under
 * [VIDEOS], as in the rest of the app. [series] is null where a work and its entries count alike.
 */
public enum class WorkGroup(internal val types: Set<ContentType>, internal val series: Boolean? = null) {
    VIDEOS(setOf(ContentType.VIDEO, ContentType.LIVE), series = false),
    SERIES(setOf(ContentType.VIDEO, ContentType.LIVE), series = true),
    COMICS(setOf(ContentType.COMIC)),
    BOOKS(setOf(ContentType.BOOK, ContentType.AUDIOBOOK)),
    PODCASTS(setOf(ContentType.PODCAST)),
    MUSIC(setOf(ContentType.MUSIC)),
    ;

    /** Whether a [TranslationHistory] of this [workKind] and [workType] is in the group; [isEntry] is whether it has an [entry][TranslationHistory.entry]. */
    public fun holds(workKind: String, workType: ContentType?, isEntry: Boolean = false): Boolean = workType in types && (series == null || series == (isEntry || workKind == TextVariantKind.SERIES.stored))
}

/** The key a translation was made with. */
public sealed interface KeyFilter {
    public data class Named(public val alias: String) : KeyFilter

    /** Made by a provider that asks for no key. */
    public data object None : KeyFilter
}

/** What of the history to list; each part that is set narrows it. The dates are inclusive epoch milliseconds. */
public data class TranslationFilter(
    /** Part of the title, in the original language or translated; blank for any. */
    public val text: String = "",
    public val providerId: String? = null,
    /** As [TranslationHistory.model] has it. */
    public val model: String? = null,
    public val key: KeyFilter? = null,
    public val field: TranslatedField? = null,
    public val work: WorkGroup? = null,
    public val afterMillis: Long? = null,
    public val beforeMillis: Long? = null,
)

public enum class HistoryOrder { NEWEST, OLDEST }

/**
 * The first [entries] of what a filter finds; [matching] is how many it finds in all, and [total] how many translations there are. All of them count what the content gate
 * hides from a screen, so a page can show fewer than it holds, or none, with [hasMore] still true.
 */
public data class HistoryPage(public val entries: List<TranslationHistory>, public val matching: Int, public val total: Int) {
    public val hasMore: Boolean get() = entries.size < matching
}

/** What the history can be filtered by now, from the entries it holds. [keyless] is whether one was made without a key. */
public data class HistoryFacets(
    public val providers: List<HistoryProvider> = emptyList(),
    public val models: List<String> = emptyList(),
    public val keys: List<String> = emptyList(),
    public val keyless: Boolean = false,
    public val works: Set<WorkGroup> = emptySet(),
)

/** What became of translating an entry again. */
public sealed interface Retranslation {
    /** The new translation is the entry [id]; the one before stays in the history. */
    public data class Done(public val id: String) : Retranslation

    public data class Failed(public val reason: TranslationFailure) : Retranslation
}

/**
 * The translations kept on this device: each one made, with what made it, and the saved text that is shown again without a request (docs/library.md#translation-providers).
 * Every flow follows the database, so a page that shows one sees what is translated meanwhile, and ends with the error when it cannot be read; to collect it again tries
 * again. The entries carry the source and rating of their work, which a screen passes through its content gate.
 */
public interface TranslationHistories {
    /** The first [limit] entries that [filter] finds, in [order]. A list that grows asks again with a higher limit. */
    public fun page(filter: TranslationFilter = TranslationFilter(), order: HistoryOrder = HistoryOrder.NEWEST, limit: Int): Flow<HistoryPage>

    /** How many entries [filter] finds, for a filter the person has not applied yet; it counts like [HistoryPage.matching]. */
    public fun count(filter: TranslationFilter): Flow<Int>

    public fun facets(): Flow<HistoryFacets>

    /** The entry [id], also when no filter shows it; null once it is deleted. */
    public fun entry(id: String): Flow<TranslationHistory?>

    public fun summary(): Flow<HistorySummary>

    /**
     * Translates the text of the entry [id] once more with the provider its kind of text has now, and suspends until there is an answer; to cancel it stops the request. The person asked for it,
     * so the length and metered connection rules for automatic text do not hold it back; the daily limit does. The new text takes the place of the saved one wherever it shows.
     */
    public suspend fun translateAgain(id: String): Retranslation

    /** Deletes the entry [id] and its saved text. Screens that show it go back to the original at once, and translate it again only as they would a new text. */
    public suspend fun delete(id: String)

    /** [delete] for all entries. */
    public suspend fun clear()

    /** Forgets which text is saved, so each one is translated again when it shows; the entries stay. */
    public suspend fun clearSavedText()
}
