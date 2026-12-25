package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE

/** Where an item opens: the player for time-based content, the reader for pages (docs/reader.md), the book reader for text (docs/reader.md). */
public enum class OpensIn { PLAYER, READER, BOOK }

/** What a history row's position and duration hold: milliseconds, a page index and count, or a text offset and length (docs/reader.md). */
public enum class Measure { TIME, PAGES, TEXT }

/**
 * What each content type can do, in one place: a new [ContentType] is one more row here, not an edit at every caller. Questions about a live
 * stream itself (chat, the live window, the badge) are not capabilities and stay with their callers.
 */
private class Traits(
    val resumes: Boolean,
    val measure: Measure,
    val downloadable: Boolean,
    val archivable: Boolean,
    val squareArt: Boolean,
    val portraitArt: Boolean = false,
)

private fun ContentType.traits(): Traits = when (this) {
    ContentType.VIDEO -> Traits(resumes = true, measure = Measure.TIME, downloadable = true, archivable = true, squareArt = false)

    ContentType.LIVE -> Traits(resumes = false, measure = Measure.TIME, downloadable = false, archivable = false, squareArt = false)

    ContentType.PODCAST -> Traits(resumes = true, measure = Measure.TIME, downloadable = true, archivable = true, squareArt = true)

    ContentType.MUSIC -> Traits(resumes = true, measure = Measure.TIME, downloadable = true, archivable = true, squareArt = true)

    ContentType.COMIC -> Traits(resumes = true, measure = Measure.PAGES, downloadable = true, archivable = false, squareArt = false, portraitArt = true)

    ContentType.BOOK -> Traits(resumes = true, measure = Measure.TEXT, downloadable = true, archivable = false, squareArt = false, portraitArt = true)

    // why: docs/library.md, an audiobook downloads as a folder of its chapters, by hand only: it is listened to over days, so no archive rule picks it
    ContentType.AUDIOBOOK -> Traits(resumes = true, measure = Measure.TIME, downloadable = true, archivable = false, squareArt = true)
}

/** Whether history keeps a place to come back to: a live stream has none; a comic keeps a page. */
public val ContentType.resumes: Boolean get() = traits().resumes

/** Whether position and length in a history row are a page index and a page count, not milliseconds (docs/reader.md). */
public val ContentType.paged: Boolean get() = measure == Measure.PAGES

/** What a history row of this type holds in its position and duration columns (docs/reader.md). */
public val ContentType.measure: Measure get() = traits().measure

/** Whether an item has a length in seconds: only time-based types, since a comic's length column holds its page count and a book's its text length. */
public val ContentType.hasDuration: Boolean get() = measure == Measure.TIME

/** Whether the player seeks this type by time: not a live stream, and not pages. */
public val ContentType.seeksByTime: Boolean get() = resumes && measure == Measure.TIME

/** Whether an item of this type can be saved for offline use. A comic chapter downloads as a folder of pages (ADR 0010), an audiobook as a folder of chapters (docs/library.md). */
public val ContentType.downloadable: Boolean get() = traits().downloadable

/** Whether a download of this item comes in one form, with no audio alone to pick: pages, text, audio already, or the file of a torrent as it is (docs/torrents.md). */
public val PlayItem.oneFormat: Boolean get() = type.readable || type.downloadsChapters || source == TORRENT_SOURCE

/** Whether a download of this type is a folder of every part's stream rather than the item's own stream: audiobooks (docs/library.md). */
public val ContentType.downloadsChapters: Boolean get() = this == ContentType.AUDIOBOOK

/** Whether archive rules may pick this type (ADR 0010). */
public val ContentType.archivable: Boolean get() = traits().archivable

/** Whether the art is square cover art rather than a 16:9 frame: the audio-only look. */
public val ContentType.squareArt: Boolean get() = traits().squareArt

/** Whether a series of this type shows its sections as a shelf (docs/library.md): comics, books and video; music and podcasts keep tabs. */
public val ContentType.shelved: Boolean get() = this == ContentType.COMIC || this == ContentType.BOOK || this == ContentType.VIDEO

/** Which screen opens an item of this type. */
public val ContentType.opensIn: OpensIn get() = when (measure) {
    Measure.PAGES -> OpensIn.READER
    Measure.TEXT -> OpensIn.BOOK
    Measure.TIME -> OpensIn.PLAYER
}

/** Whether an item is read in a reader rather than played: comics and books; never queued, no audio-only. */
public val ContentType.readable: Boolean get() = opensIn != OpensIn.PLAYER

/** Whether the art is a portrait cover rather than a 16:9 frame: comics and books. */
public val ContentType.portraitArt: Boolean get() = traits().portraitArt
