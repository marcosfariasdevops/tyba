package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import kotlinx.coroutines.flow.Flow

/** What the Downloads section reads and does with the downloads (docs/library.md): the rows, and each action on one row or on several. */
// why: the narrowest seam over DownloadManager, so DownloadsViewModel does not take the manager (with its graph parts and its start-up) and a test fakes it with a
// list in memory; it sits here, so the fake lives in :testing with the others
public interface DownloadsRepository {
    public fun downloads(): Flow<List<DownloadEntry>>

    public suspend fun pause(source: String, itemId: String)

    public suspend fun resume(source: String, itemId: String)

    public suspend fun cancel(source: String, itemId: String)

    public suspend fun delete(source: String, itemId: String)

    public suspend fun setPinned(source: String, itemId: String, pinned: Boolean)

    public suspend fun pauseAll(rows: List<DownloadEntry>)

    public suspend fun resumeAll(rows: List<DownloadEntry>)

    public suspend fun cancelAll(rows: List<DownloadEntry>)

    public suspend fun deleteAll(rows: List<DownloadEntry>)

    /** The done rows among [rows] whose item was read to its end. */
    public suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry>

    /** What the source of a finished download lists beside the subtitles kept with it; throws when the source cannot be asked. */
    public suspend fun subtitles(source: String, itemId: String): DownloadSubtitles

    /** Fetches [picked] of [found] beside a finished download and answers how many arrived. */
    public suspend fun addSubtitles(source: String, itemId: String, found: DownloadSubtitles, picked: List<Subtitle>): Int

    /** What is still free where the downloads go, in bytes; null when the system does not say. */
    public suspend fun freeBytes(): Long?
}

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
