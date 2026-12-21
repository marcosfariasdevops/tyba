package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Converters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toQueueEntry
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemKindRowsTest {
    private val series = PlayItem("src", "s", ContentType.VIDEO, "Series", "u", kind = ItemKind.SERIES)

    @Test fun feedItemsKeepTheSourceKind() {
        val item = Item(id = "s", type = ContentType.VIDEO, title = "Series", url = "u", kind = ItemKind.SERIES)
        assertEquals(ItemKind.SERIES, item.toFeedItem(Subscription("src", "c", "C"), 1).kind)
    }

    @Test fun everyRowWriterKeepsTheKindBackToThePlayItem() {
        assertEquals(ItemKind.SERIES, series.toQueueEntry(0).toPlayItem().kind)
        assertEquals(ItemKind.SERIES, series.toPlaylistEntry(1, 0, 1).toPlayItem().kind)
        assertEquals(ItemKind.SERIES, series.toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).toPlayItem().kind)
    }

    @Test fun backupsCarryTheKind() {
        val history = HistoryEntry("src", "s", ContentType.VIDEO, "Series", "u", lastWatchedAtMillis = 1, kind = ItemKind.SERIES)
        assertEquals(ItemKind.SERIES, history.toWire().toEntity().kind)
        val update = UpdateEntry("src", "s", "c", "C", ContentType.VIDEO, "Series", "u", roundAtMillis = 1, kind = ItemKind.SERIES)
        assertEquals(ItemKind.SERIES, update.toWire().toEntity().kind)
        assertEquals(ItemKind.SERIES, series.toQueueEntry(0).toWire().toEntity(0).kind)
        val download = series.toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1)
        assertEquals(ItemKind.SERIES, download.toWire().toEntity(DownloadStatus.DONE).itemKind)
    }

    @Test fun aPlaylistItemBackupRoundTripKeepsTheSeriesKind() {
        val entry = series.toPlaylistEntry(1, 0, 1)
        assertEquals(ItemKind.SERIES, entry.toWire().toEntity(playlistId = 1).kind)
    }

    @Test fun aBackupFromBeforeTheKindReadsAsMedia() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """{"source":"src","itemId":"s","type":"VIDEO","title":"T","url":"u","positionMillis":0,"lastWatchedAtMillis":1,"finished":false}"""
        assertEquals(ItemKind.MEDIA, json.decodeFromString(BHistory.serializer(), old).toEntity().kind)
    }

    @Test fun aStoredKindThisVersionDoesNotKnowReadsAsMedia() {
        assertEquals(ItemKind.MEDIA, Converters().toItemKind("COLLECTION"))
        assertEquals(ItemKind.SERIES, Converters().toItemKind(Converters().fromItemKind(ItemKind.SERIES)))
    }
}
