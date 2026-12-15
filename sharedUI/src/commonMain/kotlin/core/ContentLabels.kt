package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_audiobook
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_podcast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_video
import org.jetbrains.compose.resources.StringResource

// why: shared by many screens, so they stay out of the Feed's package

internal fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.type_video
    ContentType.LIVE -> Res.string.type_live
    ContentType.PODCAST -> Res.string.type_podcast
    ContentType.MUSIC -> Res.string.type_music
    ContentType.COMIC -> Res.string.type_comic
    ContentType.BOOK -> Res.string.type_book
    ContentType.AUDIOBOOK -> Res.string.type_audiobook
}

internal fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

internal fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) localized("%d:%02d:%02d", h, m, sec) else localized("%d:%02d", m, sec)
}
