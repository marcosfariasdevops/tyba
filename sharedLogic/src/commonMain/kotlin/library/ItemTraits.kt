package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/** Where an item opens: the player for time-based content, the reader for pages (ADR 0069). */
public enum class OpensIn { PLAYER, READER }

/**
 * What each content type can do, in one place: a new [ContentType] is one more row here, not an edit at every caller. Questions about a live
 * stream itself (chat, the live window, the badge) are not capabilities and stay with their callers.
 */
private class Traits(
    val resumes: Boolean,
    val paged: Boolean,
    val downloadable: Boolean,
    val archivable: Boolean,
    val squareArt: Boolean,
)

private fun ContentType.traits(): Traits = when (this) {
    ContentType.VIDEO -> Traits(resumes = true, paged = false, downloadable = true, archivable = true, squareArt = false)
    ContentType.LIVE -> Traits(resumes = false, paged = false, downloadable = false, archivable = false, squareArt = false)
    ContentType.PODCAST -> Traits(resumes = true, paged = false, downloadable = true, archivable = true, squareArt = true)
    ContentType.MUSIC -> Traits(resumes = true, paged = false, downloadable = true, archivable = true, squareArt = true)
    ContentType.COMIC -> Traits(resumes = true, paged = true, downloadable = true, archivable = false, squareArt = false)
}

/** Whether history keeps a place to come back to: a live stream has none; a comic keeps a page. */
public val ContentType.resumes: Boolean get() = traits().resumes

/** Whether position and length in a history row are a page index and a page count, not milliseconds (ADR 0069). */
public val ContentType.paged: Boolean get() = traits().paged

/** Whether an item has a length in seconds: everything but a comic, whose length column holds its page count. */
public val ContentType.hasDuration: Boolean get() = !paged

/** Whether the player seeks this type by time: not a live stream, and not pages. */
public val ContentType.seeksByTime: Boolean get() = resumes && !paged

/** Whether an item of this type can be saved for offline use. A comic chapter downloads as a folder of pages (ADR 0079). */
public val ContentType.downloadable: Boolean get() = traits().downloadable

/** Whether archive rules may pick this type (ADR 0036). */
public val ContentType.archivable: Boolean get() = traits().archivable

/** Whether the art is square cover art rather than a 16:9 frame: the audio-only look. */
public val ContentType.squareArt: Boolean get() = traits().squareArt

/** Whether a series of this type shows its sections as a shelf (ADR 0080, 0093): comics and video; music and podcasts keep tabs. */
public val ContentType.shelved: Boolean get() = this == ContentType.COMIC || this == ContentType.VIDEO

/** Which screen opens an item of this type. */
public val ContentType.opensIn: OpensIn get() = if (paged) OpensIn.READER else OpensIn.PLAYER
