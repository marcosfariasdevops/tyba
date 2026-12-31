package io.gitlab.marcosfariasdev.tyba

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.MAX_TORRENT_FILE_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import okio.ByteString
import okio.buffer
import okio.source

/** The `.torrent` file another app shared as [uri]. Its app writes what is read here, so anything it does wrong only makes a file that cannot be opened. */
internal fun ContentResolver.torrentFile(uri: Uri): TorrentRequest.File {
    // why: Android throws here whatever the other app threw, and its message can name the file (ADR 0028)
    val name = runCatchingExceptions { query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { row -> if (row.moveToFirst()) row.getString(0) else null } }.getOrNull()
    return TorrentRequest.File(name ?: ".torrent", runCatchingExceptions { bytesOf(uri) }.getOrNull())
}

private fun ContentResolver.bytesOf(uri: Uri): ByteString? = openInputStream(uri)?.source()?.buffer()?.use { file ->
    // why: the size an app states can be wrong, so no more than the limit is read whatever it says
    if (file.request(MAX_TORRENT_FILE_BYTES + 1L)) null else file.readByteString()
}
