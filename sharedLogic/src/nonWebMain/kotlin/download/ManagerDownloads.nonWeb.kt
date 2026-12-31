package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import kotlinx.coroutines.flow.Flow

/** [DownloadsRepository] over the app's [DownloadManager], which Koin holds one of. */
public class ManagerDownloads(private val manager: DownloadManager) : DownloadsRepository {
    override fun downloads(): Flow<List<DownloadEntry>> = manager.downloads()

    override suspend fun pause(source: String, itemId: String): Unit = manager.pause(source, itemId)

    override suspend fun resume(source: String, itemId: String): Unit = manager.resume(source, itemId)

    override suspend fun cancel(source: String, itemId: String): Unit = manager.cancel(source, itemId)

    override suspend fun delete(source: String, itemId: String): Unit = manager.delete(source, itemId)

    override suspend fun setPinned(source: String, itemId: String, pinned: Boolean): Unit = manager.setPinned(source, itemId, pinned)

    override suspend fun pauseAll(rows: List<DownloadEntry>): Unit = manager.pauseAll(rows)

    override suspend fun resumeAll(rows: List<DownloadEntry>): Unit = manager.resumeAll(rows)

    override suspend fun cancelAll(rows: List<DownloadEntry>): Unit = manager.cancelAll(rows)

    override suspend fun deleteAll(rows: List<DownloadEntry>): Unit = manager.deleteAll(rows)

    override suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = manager.readRows(rows)

    override suspend fun subtitles(source: String, itemId: String): DownloadSubtitles = manager.subtitles(source, itemId)

    override suspend fun addSubtitles(source: String, itemId: String, found: DownloadSubtitles, picked: List<Subtitle>): Int = manager.addSubtitles(source, itemId, found, picked)

    override suspend fun freeBytes(): Long? = manager.freeBytes()
}
