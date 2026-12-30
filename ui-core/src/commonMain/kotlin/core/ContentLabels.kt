package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.film_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_audiobook
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_book
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_comic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_podcast
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import org.jetbrains.compose.resources.StringResource

// why: shared by many screens, so they stay out of the Feed's package

fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> CoreRes.string.type_video
    ContentType.LIVE -> CoreRes.string.type_live
    ContentType.PODCAST -> CoreRes.string.type_podcast
    ContentType.MUSIC -> CoreRes.string.type_music
    ContentType.COMIC -> CoreRes.string.type_comic
    ContentType.BOOK -> CoreRes.string.type_book
    ContentType.AUDIOBOOK -> CoreRes.string.type_audiobook
}

/** What one item of this media family is called, on a badge beside its [itemIcon]. */
val FeedKind.itemLabel: StringResource get() = if (this == FeedKind.FILMS) CoreRes.string.film_badge else types.firstOrNull()?.let(::typeLabel) ?: CoreRes.string.series_badge

/** A badge's number, capped so it stays a badge. */
fun badgeText(count: Int): String = if (count > 99) "99+" else "$count"

fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) localized("%d:%02d:%02d", h, m, sec) else localized("%d:%02d", m, sec)
}
