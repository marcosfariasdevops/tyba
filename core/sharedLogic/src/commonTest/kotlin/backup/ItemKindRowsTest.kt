package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Converters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.toFeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toQueueEntry
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemKindRowsTest {
    private val marked = listOf(ItemKind.SERIES, ItemKind.WORK)

    private fun card(kind: ItemKind) = PlayItem("src", "s", ContentType.VIDEO, "Card", "u", kind = kind)

    @Test fun feedItemsKeepTheSourceKind() = marked.forEach { kind ->
        val item = Item(id = "s", type = ContentType.VIDEO, title = "Card", url = "u", kind = kind)
        assertEquals(kind, item.toFeedItem(Subscription("src", "c", "C"), 1).kind)
    }

    @Test fun everyRowWriterKeepsTheKindBackToThePlayItem() = marked.forEach { kind ->
        assertEquals(kind, card(kind).toQueueEntry(0).toPlayItem().kind)
        assertEquals(kind, card(kind).toPlaylistEntry(1, 0, 1).toPlayItem().kind)
        assertEquals(kind, card(kind).toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).toPlayItem().kind)
    }

    @Test fun backupsCarryTheKind() = marked.forEach { kind ->
        val history = HistoryEntry("src", "s", ContentType.VIDEO, "Card", "u", lastWatchedAtMillis = 1, kind = kind)
        assertEquals(kind, history.toWire().toEntity().kind)
        assertEquals(kind, inboxEvent("s").copy(kind = kind).toWire().toEntity().kind)
        assertEquals(kind, card(kind).toQueueEntry(0).toWire().toEntity(0).kind)
        val download = card(kind).toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1)
        assertEquals(kind, download.toWire().toEntity(DownloadStatus.DONE).itemKind)
    }

    @Test fun aPlaylistItemBackupRoundTripKeepsTheKind() = marked.forEach { kind ->
        val entry = card(kind).toPlaylistEntry(1, 0, 1)
        assertEquals(kind, entry.toWire().toEntity(playlistId = 1).kind)
    }

    @Test fun aBackupFromBeforeTheKindReadsAsMedia() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """{"source":"src","itemId":"s","type":"VIDEO","title":"T","url":"u","positionMillis":0,"lastWatchedAtMillis":1,"finished":false}"""
        assertEquals(ItemKind.MEDIA, json.decodeFromString(BHistory.serializer(), old).toEntity().kind)
    }

    @Test fun aStoredKindThisVersionDoesNotKnowReadsAsMedia() {
        assertEquals(ItemKind.MEDIA, Converters().toItemKind("COLLECTION"))
        ItemKind.entries.forEach { assertEquals(it, Converters().toItemKind(Converters().fromItemKind(it))) }
    }
}
