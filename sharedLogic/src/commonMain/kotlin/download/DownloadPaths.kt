package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase

/**
 * [path] with the directory root [from] replaced by [to], or null when [path] is not under [from]. The boundary after [from] must be a
 * path separator, so `/x/tyba2/file` is not under `/x/tyba`.
 */
internal fun remapUnder(path: String, from: String, to: String): String? {
    val oldRoot = from.trimEnd('/', '\\').ifEmpty { from }
    val newRoot = to.trimEnd('/', '\\').ifEmpty { to }
    if (path.length <= oldRoot.length || !path.startsWith(oldRoot)) return null
    val boundary = path[oldRoot.length]
    if (boundary != '/' && boundary != '\\') return null
    return newRoot + path.substring(oldRoot.length)
}

/**
 * Rewrites every stored download path and sidecar subtitle path under [from] to [to], in one transaction through DAO updates: the path
 * column and the URLs inside subtitlesJson. Idempotent: a second call with the same roots matches nothing.
 */
public suspend fun remapDownloadPaths(db: TybaDatabase, from: String, to: String) {
    if (from == to || from.isEmpty() || to.isEmpty()) return
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val dao = db.downloads()
            for (row in dao.list()) {
                row.path?.let { path -> remapUnder(path, from, to) }?.let { next -> dao.setPath(row.source, row.itemId, next) }
                val subtitles = row.subtitlesJson?.let { raw ->
                    val decoded = decodeSubtitles(raw)
                    val remapped = decoded.map { sub -> remapUnder(sub.url, from, to)?.let { url -> sub.copy(url = url) } ?: sub }
                    if (remapped != decoded) encodeSubtitles(remapped) else null
                }
                if (subtitles != null) dao.setSubtitlesJson(row.source, row.itemId, subtitles)
            }
        }
    }
}
