package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readable
import okio.Path.Companion.toPath

public data class LocalMedia(val path: String, val audioOnly: Boolean, val detail: Detail?, val subtitles: List<Subtitle>)

/** The finished download of an item, when its file is still on disk; sidecar subtitles whose file is gone are dropped. An audiobook's folder is not one file ([localAudiobook]). */
public suspend fun Library.localMedia(source: String, itemId: String): LocalMedia? {
    val e = db.downloads().get(source, itemId) ?: return null
    if (e.type.readable || e.type.downloadsChapters) return null
    val path = e.path ?: return null
    if (e.status != DownloadStatus.DONE || !path.toPath().isFile()) return null
    return LocalMedia(path, e.audioOnly, decodeDetail(e.detailJson), decodeSubtitles(e.subtitlesJson).filter { it.url.toPath().exists() })
}

/** Downloaded chapter pages in reading order as file URIs, stored sizes, no headers; null unless DONE and every file exists. */
public suspend fun Library.localPages(source: String, itemId: String): Pages? {
    val e = db.downloads().get(source, itemId) ?: return null
    val dir = e.path?.toPath() ?: return null
    if (!e.type.paged || e.status != DownloadStatus.DONE || !dir.isChapterDir()) return null
    val index = readChapterIndex(dir)?.takeIf { it.pages.isNotEmpty() } ?: return null
    val files = index.pages.map { dir / it.file }
    if (files.any { !it.isFile() }) return null
    return Pages(files.mapIndexed { i, f -> PageImage(fileUri(f), index.pages[i].width, index.pages[i].height) })
}
