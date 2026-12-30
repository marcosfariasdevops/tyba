package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A [DownloadsRepository] over a list in memory that records what the ViewModel asks of it. */
public class FakeDownloads(rows: List<DownloadEntry> = emptyList(), public var read: List<DownloadEntry> = emptyList(), public var free: Long? = null) : DownloadsRepository {
    public val rows: MutableStateFlow<List<DownloadEntry>> = MutableStateFlow(rows)
    public val calls: MutableList<String> = mutableListOf()

    /** What [subtitles] answers; while null it fails. */
    public var offered: DownloadSubtitles? = null

    override fun downloads(): Flow<List<DownloadEntry>> = rows

    override suspend fun subtitles(source: String, itemId: String): DownloadSubtitles = checkNotNull(offered) { "no subtitles here" }

    override suspend fun addSubtitles(source: String, itemId: String, found: DownloadSubtitles, picked: List<Subtitle>): Int {
        calls += "addSubtitles $itemId " + picked.joinToString { it.language }
        return picked.size
    }

    override suspend fun pause(source: String, itemId: String) {
        calls += "pause $itemId"
    }

    override suspend fun resume(source: String, itemId: String) {
        calls += "resume $itemId"
    }

    override suspend fun cancel(source: String, itemId: String) {
        calls += "cancel $itemId"
    }

    override suspend fun delete(source: String, itemId: String) {
        calls += "delete $itemId"
        rows.value = rows.value.filterNot { it.source == source && it.itemId == itemId }
    }

    override suspend fun setPinned(source: String, itemId: String, pinned: Boolean) {
        calls += "pin $itemId $pinned"
    }

    override suspend fun pauseAll(rows: List<DownloadEntry>) {
        calls += "pauseAll " + rows.joinToString { it.itemId }
    }

    override suspend fun resumeAll(rows: List<DownloadEntry>) {
        calls += "resumeAll " + rows.joinToString { it.itemId }
    }

    override suspend fun cancelAll(rows: List<DownloadEntry>) {
        calls += "cancelAll " + rows.joinToString { it.itemId }
    }

    override suspend fun deleteAll(rows: List<DownloadEntry>) {
        calls += "deleteAll " + rows.joinToString { it.itemId }
        val gone = rows.map { it.itemId }.toSet()
        this.rows.value = this.rows.value.filterNot { it.itemId in gone }
    }

    override suspend fun readRows(rows: List<DownloadEntry>): List<DownloadEntry> = read

    override suspend fun freeBytes(): Long? = free
}
