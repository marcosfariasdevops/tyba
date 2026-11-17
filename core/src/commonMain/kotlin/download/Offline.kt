package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import java.io.File

public data class LocalMedia(val path: String, val audioOnly: Boolean, val detail: Detail?, val subtitles: List<Subtitle>)

/** The finished download of an item, when its file is still on disk; sidecar subtitles whose file is gone are dropped. */
public suspend fun Library.localMedia(source: String, itemId: String): LocalMedia? {
    val e = db.downloads().get(source, itemId) ?: return null
    val path = e.path ?: return null
    if (e.status != DownloadStatus.DONE || !File(path).exists()) return null
    return LocalMedia(path, e.audioOnly, decodeDetail(e.detailJson), decodeSubtitles(e.subtitlesJson).filter { File(it.url).exists() })
}
