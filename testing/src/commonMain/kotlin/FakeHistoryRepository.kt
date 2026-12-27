package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone

/**
 * A [HistoryRepository] over lists in memory, for the screens that read and edit History: [rows] is the history table, [devices] the device chips and
 * [stats] what Stats shows. [entries] filters and orders [rows] the way the Room repository does; the playback-side writes throw.
 */
public class FakeHistoryRepository(rows: List<HistoryEntry> = emptyList(), devices: List<DeviceChoice> = emptyList()) : HistoryRepository {
    public val rows: MutableStateFlow<List<HistoryEntry>> = MutableStateFlow(rows)
    public val devices: MutableStateFlow<List<DeviceChoice>> = MutableStateFlow(devices)
    public val stats: MutableStateFlow<WatchStats> = MutableStateFlow(WatchStats(0, 0, emptyList(), emptyList()))

    /** What every list draws on an item, by "source/itemId" ([statuses]); empty, so each item has [ItemStatus.NONE], until a test sets it. */
    public val statuses: MutableStateFlow<Map<String, ItemStatus>> = MutableStateFlow(emptyMap())

    /** The period and device of each [watchStats] call, in order. */
    public val statsAsked: MutableList<Pair<StatsPeriod, DeviceFilter>> = mutableListOf()

    override fun entries(query: String, device: DeviceFilter): Flow<List<HistoryEntry>> = rows.map { all ->
        all.filter { TextSearch(query).matches(it.title, it.entry?.seriesTitle, it.creatorName) && device.takes(it.deviceId) }.sortedByDescending { it.lastWatchedAtMillis }
    }

    override fun deviceChoices(): Flow<List<DeviceChoice>> = devices

    override fun watchStats(period: StatsPeriod, zone: TimeZone, device: DeviceFilter): Flow<WatchStats> {
        statsAsked += period to device
        return stats
    }

    override fun watched(): Flow<Map<String, HistoryEntry>> = rows.map { all -> all.associateBy { "${it.source}/${it.itemId}" } }

    override suspend fun remove(source: String, itemId: String) {
        this.rows.update { all -> all.filterNot { it.source == source && it.itemId == itemId } }
    }

    override suspend fun clear() {
        rows.value = emptyList()
    }

    override suspend fun clear(source: String) {
        rows.update { all -> all.filterNot { it.source == source } }
    }

    override fun status(source: String, itemId: String): Flow<ItemStatus> = statuses.map { it["$source/$itemId"] ?: ItemStatus.NONE }

    override fun statusNow(source: String, itemId: String): ItemStatus = statuses.value["$source/$itemId"] ?: ItemStatus.NONE

    override fun statuses(): Flow<Map<String, ItemStatus>> = statuses

    override fun statusesNow(): Map<String, ItemStatus> = statuses.value

    override suspend fun recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean): Unit = unfaked()

    override suspend fun recordPageProgress(item: PlayItem, pageIndex: Int, pageCount: Int): Unit = unfaked()

    override suspend fun resumePage(item: PlayItem): Int = unfaked()

    override suspend fun recordBookProgress(item: PlayItem, offset: Int, length: Int, atEnd: Boolean): Unit = unfaked()

    override suspend fun resumeOffset(item: PlayItem): Int = unfaked()

    override suspend fun recordPartProgress(item: PlayItem, part: PartRef, positionMillis: Long, durationMillis: Long?): Unit = unfaked()

    override suspend fun partProgress(source: String, itemId: String): Map<String, PartProgress> = unfaked()

    override fun observePartProgress(source: String, itemId: String): Flow<Map<String, PartProgress>> = unfaked()

    override suspend fun playedParts(source: String): Boolean = unfaked()

    override suspend fun resumePart(item: PlayItem, partIds: List<String>): String? = unfaked()

    override suspend fun resumePartPosition(item: PlayItem, partId: String): Long = unfaked()

    override suspend fun resumePosition(item: PlayItem): Long = unfaked()

    override suspend fun markWatched(item: PlayItem): Unit = unfaked()

    override suspend fun markWatched(items: List<PlayItem>): Unit = unfaked()

    override suspend fun markUnwatched(source: String, itemId: String): Unit = unfaked()

    override suspend fun markUnwatched(source: String, itemIds: List<String>): Unit = unfaked()

    override suspend fun prune(nowMillis: Long): Int = unfaked()

    override suspend fun recordWatch(item: PlayItem, startedAtMillis: Long, watchedMillis: Long): Unit = unfaked()

    override fun mediaLinkTotals(id: Long, period: StatsPeriod, zone: TimeZone): Flow<MediaLinkTotals> = unfaked()

    override suspend fun markPartHeard(item: PlayItem, part: Part, heard: Boolean): Unit = unfaked()

    override suspend fun adoptProgress(item: PlayItem, parts: List<Part>, remote: ListeningProgress): Boolean = unfaked()

    override suspend fun pushProgress(item: PlayItem, partId: String, positionMillis: Long, finished: Boolean): Unit = unfaked()

    // why: a screen test that reaches playback's side of history is using the wrong fake; the Room repository over testGraph() covers that
    private fun unfaked(): Nothing = throw UnsupportedOperationException("FakeHistoryRepository fakes what History's screens read and edit; use testGraph() for playback")
}
