package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import kotlinx.coroutines.flow.Flow

/** What the Downloads section reads and does with the downloads (docs/library.md): the rows, and each action on one row or on several. */
// why: the narrowest seam over DownloadManager, so DownloadsViewModel does not take the manager (with its Library and its start-up) and a test fakes it with a list in memory
internal interface DownloadsRepository {
    fun downloads(): Flow<List<DownloadEntry>>

    suspend fun pause(source: String, itemId: String)

    suspend fun resume(source: String, itemId: String)

    suspend fun cancel(source: String, itemId: String)

    suspend fun delete(source: String, itemId: String)

    suspend fun setPinned(source: String, itemId: String, pinned: Boolean)

    suspend fun pauseAll(rows: List<DownloadEntry>)

    suspend fun resumeAll(rows: List<DownloadEntry>)

    suspend fun cancelAll(rows: List<DownloadEntry>)

    suspend fun deleteAll(rows: List<DownloadEntry>)

    /** The done rows among [rows] whose item was read to its end. */
    suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry>
}

/** [DownloadsRepository] over the app's [DownloadManager], which Koin holds one of. */
internal class ManagerDownloads(private val manager: DownloadManager) : DownloadsRepository {
    override fun downloads(): Flow<List<DownloadEntry>> = manager.downloads()

    override suspend fun pause(source: String, itemId: String) = manager.pause(source, itemId)

    override suspend fun resume(source: String, itemId: String) = manager.resume(source, itemId)

    override suspend fun cancel(source: String, itemId: String) = manager.cancel(source, itemId)

    override suspend fun delete(source: String, itemId: String) = manager.delete(source, itemId)

    override suspend fun setPinned(source: String, itemId: String, pinned: Boolean) = manager.setPinned(source, itemId, pinned)

    override suspend fun pauseAll(rows: List<DownloadEntry>) = manager.pauseAll(rows)

    override suspend fun resumeAll(rows: List<DownloadEntry>) = manager.resumeAll(rows)

    override suspend fun cancelAll(rows: List<DownloadEntry>) = manager.cancelAll(rows)

    override suspend fun deleteAll(rows: List<DownloadEntry>) = manager.deleteAll(rows)

    override suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = manager.readRows(rows)
}
