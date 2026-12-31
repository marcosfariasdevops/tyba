package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toQueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.wireJson
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemRowTest {
    private val entry = EntryRef("series-1", "Series", "s1", 2, 3.0)
    private val item = PlayItem("rss", "i1", ContentType.VIDEO, "T", "http://u", "c1", "Chan", "http://t", 90, entry = entry)

    @Test fun everyRowRoundTripsItsItemFields() {
        val rows = listOf<Pair<String, ItemRow>>(
            "feed" to FeedItem("rss", "i1", "c1", "Chan", ContentType.VIDEO, "T", "http://u", "http://t", 90, entry = entry),
            "inbox" to InboxEvent("rss", "i1", "c1", "Chan", ContentType.VIDEO, "T", "http://u", "http://t", 90, entry = entry, entryKey = "k", subSource = "rss", subCreatorId = "c1", generation = 0, firstSeenAtMillis = 1, discovery = InboxDiscovery.DATED),
            "history" to HistoryEntry("rss", "i1", ContentType.VIDEO, "T", "http://u", "c1", "Chan", "http://t", durationMillis = 90_000, lastWatchedAtMillis = 1, entry = entry),
            "queue" to item.toQueueEntry(0),
            "playlist" to item.toPlaylistEntry(1, 0, 1),
            "download" to item.toDownloadEntry(DownloadKind.MANUAL, false, null, 1),
            "wire" to item.toWire(),
        )
        for ((name, row) in rows) assertEquals(item, row.toPlayItem(), name)
    }

    @Test fun anItemKeepsItsKindOnItsWayToAnotherDevice() = ItemKind.entries.forEach { kind ->
        val sent = wireJson.encodeToString(WireItem.serializer(), item.copy(kind = kind).toWire())
        assertEquals(kind, wireJson.decodeFromString(WireItem.serializer(), sent).toPlayItem().kind)
    }

    @Test fun anItemFromADeviceThatSendsNoKindIsMedia() {
        val sent = """{"source":"rss","itemId":"i1","type":"VIDEO","title":"T","url":"http://u"}"""
        assertEquals(ItemKind.MEDIA, wireJson.decodeFromString(WireItem.serializer(), sent).toPlayItem().kind)
    }

    @Test fun aComicHistoryRowHasNoDuration() {
        val row = HistoryEntry("rss", "i1", ContentType.COMIC, "T", "http://u", durationMillis = 12, lastWatchedAtMillis = 1)
        assertEquals(null, row.toPlayItem().durationSeconds)
    }
}
