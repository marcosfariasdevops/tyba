package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm

/**
 * How an item opens, decided in one place (ADR 0019, docs/reader.md): every surface that opens an item asks [of] and the app runs the answer,
 * so a new kind of item is one more case here and not an edit at every caller.
 */
public sealed interface Opening {
    /** The player loads the item. */
    public data object Play : Opening

    /** The reader opens the chapter on its saved page. */
    public data object Read : Opening

    /** The book reader opens the entry at its saved offset (docs/reader.md). */
    public data object ReadBook : Opening

    /** The page of the series the card stands for; nothing plays. */
    public data class SeriesPage(val source: String, val seriesId: String, val title: String, val poster: String?) : Opening

    /** The source lists the item but cannot open it (API 1.29.0); the app tells why and opens nothing. */
    public data object Unavailable : Opening

    public companion object {
        /** What opening [item] does. */
        public fun of(item: PlayItem): Opening = when {
            item.unavailable != null -> Unavailable
            item.kind == ItemKind.SERIES -> SeriesPage(item.source, item.itemId, item.title, item.thumbnail)
            item.type.opensIn == OpensIn.READER -> Read
            item.type.opensIn == OpensIn.BOOK -> ReadBook
            else -> Play
        }
    }
}

/**
 * The card of this item opens the page of the film it stands for and not the film itself, which plays from there. Only a tap on a card asks: whatever
 * goes on with a film (Continue, the queue, history, a playlist) plays it, as [Opening.of] says.
 */
public val PlayItem.opensFilmPage: Boolean get() = isMarkedFilm && isFilm && unavailable == null
