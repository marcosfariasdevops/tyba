package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FindKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinksMigration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RefreshLease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.builtinPlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.categoryGroupId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.remotePlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.rule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.SeenDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testPath
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

private fun fileAt(version: Int, seed: SQLiteConnection.() -> Unit): Path {
    val schema = Json.parseToJsonElement(testPath("schemas/io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase/$version.json").readText())
        .jsonObject.getValue("database").jsonObject
    val file = tempFile("tyba-v$version", ".db", exists = false)
    BundledSQLiteDriver().open(file.toString()).apply {
        for (e in schema.getValue("entities").jsonArray) {
            val o = e.jsonObject
            val table = o.getValue("tableName").jsonPrimitive.content
            execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            o["indices"]?.jsonArray?.forEach { execSQL(it.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
        }
        schema.getValue("setupQueries").jsonArray.forEach { execSQL(it.jsonPrimitive.content) }
        seed()
        execSQL("PRAGMA user_version = $version")
        close()
    }
    return file
}

private fun rowsAt(file: Path, sql: String): List<List<String?>> {
    val connection = BundledSQLiteDriver().open(file.toString())
    try {
        val statement = connection.prepare(sql)
        try {
            val rows = mutableListOf<List<String?>>()
            while (statement.step()) rows += (0 until statement.getColumnCount()).map { if (statement.isNull(it)) null else statement.getText(it) }
            return rows
        } finally {
            statement.close()
        }
    } finally {
        connection.close()
    }
}

/** A saved comic with all that is kept of it, waiting progress and two copies of a chapter matched in a media link, in a database from before works had sources. */
private fun SQLiteConnection.seedSavedComic() {
    execSQL("INSERT INTO tracked (source, seriesId, type, title, url, status, progress, repeats, notes, addedAtMillis, updatedAtMillis, tags) VALUES ('m', 's', 'COMIC', 'T', 'u', 'CURRENT', 3, 0, 'n', 1, 2, 'x')")
    execSQL("INSERT INTO custom_volumes (source, seriesId, id, title, position, itemIds, updatedAtMillis) VALUES ('m', 's', 'v', 'Vol', 0, '[]', 1)")
    execSQL("INSERT INTO series_grouping (source, seriesId, blockSize, overSource, updatedAtMillis) VALUES ('m', 's', 20, 1, 1)")
    execSQL("INSERT INTO pending_progress (source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis) VALUES ('m', 's', '/1', 1.0, 'Ch 1', 1, 0, 1)")
    execSQL("INSERT INTO media_links (id, name, createdAtMillis) VALUES (7, 'L', 0)")
    for (s in listOf("m", "n")) {
        execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('$s', 's', 'S', 1)")
        execSQL("INSERT INTO feed_items (source, itemId, type, title, url, creatorId, creatorName, fetchedAtMillis) VALUES ('$s', '$s-1', 'COMIC', 'Ch 1', 'u', 's', 'S', 1)")
        execSQL("INSERT INTO feed_matches (source, itemId, linkId, groupKey, preferred, preferredSource, preferredItemId) VALUES ('$s', '$s-1', 7, '7:m', ${if (s == "m") 1 else 0}, 'm', 'm-1')")
    }
}

private suspend fun assertSavedComicKept(db: TybaDatabase) {
    assertEquals(listOf<Any?>(1.0, null), db.pendingProgress().list().single().let { listOf(it.number, it.section) })
    assertEquals(setOf("m" to true, "n" to false), db.matches().list().filter { it.linkId == 7L && it.groupKey == "7:m" }.map { it.source to it.preferred }.toSet())
    val work = db.tracked().list().single()
    assertEquals(listOf<Any>("T", 3, "n", "x"), listOf(work.title, work.progress, work.notes, work.tags))
    assertEquals(listOf("Vol"), db.customVolumes().listAll().map { it.title })
    assertEquals(listOf(20), db.seriesGrouping().listAll().map { it.blockSize })
    // why: a series without a row is a work with one source, so none is made for the ones already saved
    assertEquals(emptyList(), db.workSources().listAll())
    assertEquals(emptyList(), db.entryPlaces().listAll())
    val source = WorkSource("m", "s", "m", "s", 0, "T", "u", null, ContentType.COMIC, 5)
    db.workSources().upsertAll(listOf(source))
    assertEquals(listOf(source), db.workSources().listAll())
}

class MigrationTest {
    @Test fun v58CreatesEmptyTranslationHistoryWithoutLosingExistingData() = runBlocking<Unit> {
        val file = fileAt(58) {
            execSQL("INSERT INTO settings (`key`, value) VALUES ('migration-test', 'kept')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals(emptyList(), db.translationHistory().page(limit = 10, offset = 0))
        } finally {
            db.close()
        }
        assertEquals(listOf(listOf("kept")), rowsAt(file, "SELECT value FROM settings WHERE `key` = 'migration-test'"))
        // what the history keeps of the provider and of the work, and the requests of a day by provider and model
        val work = listOf("contentRating", "creatorId", "creatorName", "episode", "providerId", "workCover", "workType", "workUrl")
        assertEquals(work, rowsAt(file, "SELECT name FROM pragma_table_info('translation_history') ORDER BY name").map { it.single() }.filter { it in work })
        assertEquals(listOf("day", "model", "provider", "providerId", "requests"), rowsAt(file, "SELECT name FROM pragma_table_info('translation_usage') ORDER BY name").map { it.single() })
        assertEquals(listOf("day", "providerId", "model"), rowsAt(file, "SELECT name FROM pragma_table_info('translation_usage') WHERE pk > 0 ORDER BY pk").map { it.single() })
        file.deleteQuietly()
    }

    @Test fun v47KeepsHighlightsAndLeavesExistingNotesEmpty() = runBlocking<Unit> {
        val file = fileAt(47) {
            execSQL("INSERT INTO book_highlights (id, source, itemId, startOffset, endOffset, quote, color) VALUES ('id', 'books', 'a', 1, 5, 'text', 'GREEN')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val row = BookHighlight("id", "books", "a", 1, 5, "text", BookHighlightColor.GREEN)
            assertEquals(listOf(row), db.bookHighlights().list())
            db.bookHighlights().setNote(row.id, "A note")
            assertEquals(listOf(row.copy(note = "A note")), db.bookHighlights().list())
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v46AddsBookHighlightsAndKeepsReadingProgress() = runBlocking<Unit> {
        val file = fileAt(46) {
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('books', 'a', 'BOOK', 'A', 'u', 5, 2, 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals(5L, db.history().list().single().positionMillis)
            val row = BookHighlight("id", "books", "a", 1, 5, "text", BookHighlightColor.GREEN)
            db.bookHighlights().insert(row)
            assertEquals(listOf(row), db.bookHighlights().list())
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    // why: builds a real v1 file from the exported schema, so the auto-migrations run on existing users' data
    @Test fun v1To2KeepsData() = runBlocking<Unit> {
        val file = fileAt(1) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf("A"), db.subscriptions().list().map { it.name })
        db.history().upsert(HistoryEntry("rss", "i", ContentType.PODCAST, "t", "u", lastWatchedAtMillis = 2))
        assertEquals(1, db.history().list().size)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v2To3KeepsData() = runBlocking<Unit> {
        val file = fileAt(2) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'i', 'PODCAST', 't', 'u', 5, 2, 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf<Long?>(null), db.subscriptions().list().map { it.alwaysArchiveSinceMillis })
        assertEquals(1, db.history().list().size)
        db.downloads().upsert(DownloadEntry("rss", "i", ContentType.PODCAST, "t", "u", kind = DownloadKind.ARCHIVE, createdAtMillis = 3))
        assertEquals(DownloadStatus.QUEUED, db.downloads().get("rss", "i")?.status)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v4To5KeepsData() = runBlocking<Unit> {
        val file = fileAt(4) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'https://a/feed', 'A', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'i', 'https://a/feed', 'A', 'PODCAST', 't', 'u', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf(false), db.feed().observe().first().map { it.membersOnly })
        val entry = ChannelCacheEntry("rss", "https://a/feed", "creator", "{}", 7)
        db.channelCache().put(entry)
        assertEquals(entry, db.channelCache().get("rss", "https://a/feed", "creator"))
        db.close()
        file.deleteQuietly()
    }

    @Test fun v5To6KeepsData() = runBlocking<Unit> {
        val file = fileAt(5) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('youtube', 'UCa', 'A', 1)")
            execSQL("INSERT INTO user_groups (name, position, types, sources, allChannels) VALUES ('G', 0, '', '', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf(null), db.subscriptions().list().map { it.category })
        assertEquals(listOf(null), db.groups().list().map { it.autoCategory })
        db.close()
        file.deleteQuietly()
    }

    @Test fun v6To7AddsItemCategories() = runBlocking<Unit> {
        val file = fileAt(6) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, category) VALUES ('youtube', 'UCa', 'A', 1, 'Music')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf("Music"), db.subscriptions().list().map { it.category })
        db.itemCategories().put(ItemCategory("youtube", "v", "Gaming"))
        assertEquals("Gaming", db.itemCategories().get("youtube", "v"))
        db.close()
        file.deleteQuietly()
    }

    @Test fun v8To9KeepsHistoryAndAddsPartProgress() = runBlocking<Unit> {
        val file = fileAt(8) {
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'i', 'VIDEO', 't', 'u', 5, 2, 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val row = db.history().get("rss", "i")!!
        assertEquals(listOf(null, null, null, null), listOf(row.partId, row.partIndex, row.partCount, row.partsKind))
        db.partProgress().upsert(PartProgress("rss", "i", "p1", 7, 9, false, 3))
        assertEquals(7L, db.partProgress().get("rss", "i", "p1")?.positionMillis)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v9To10KeepsPlaylists() = runBlocking<Unit> {
        val file = fileAt(9) {
            execSQL("INSERT INTO playlists (id, name, createdAtMillis, remoteSource, remoteId, syncedAtMillis) VALUES (1, 'P', 1, 'yt', 'PL1', 2)")
            execSQL("INSERT INTO playlist_items (playlistId, source, itemId, type, title, url, position, addedAtMillis) VALUES (1, 'yt', 'v', 'VIDEO', 't', 'u', 0, 3)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        // why: database 20 moves ids (ADR 0007); a synced playlist's id comes from its source and remote id
        val p = db.playlists().get(remotePlaylistId("yt", "PL1"))!!
        assertEquals(listOf(null, null, null), listOf(p.remoteCreatorId, p.remoteCreatorName, p.remoteCreatorAvatar))
        assertEquals(1, db.playlists().entries(p.id).size)
        db.playlists().setRemoteCreator(p.id, "UC1", "Chan", "https://a")
        assertEquals("https://a", db.playlists().get(p.id)!!.remoteCreatorAvatar)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v10To11KeepsQueueWithNoPointer() = runBlocking<Unit> {
        val file = fileAt(10) {
            execSQL("INSERT INTO queue (id, position, source, itemId, type, title, url) VALUES (1, 0, 'rss', 'a', 'VIDEO', 't', 'u')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val rows = db.queue().list()
        assertEquals(listOf("a"), rows.map { it.itemId })
        assertEquals(false, rows.single().current)
        db.queue().setCurrent(rows.single().id)
        assertEquals(true, db.queue().list().single().current)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v12To13KeepsPlaylistsAsPlainOnes() = runBlocking<Unit> {
        val file = fileAt(12) {
            execSQL("INSERT INTO playlists (id, name, createdAtMillis) VALUES (1, 'Mix', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val p = db.playlists().list().single()
        assertEquals(false, p.smart)
        val folder = db.playlists().insertFolder(PlaylistFolder(name = "F"))
        db.playlists().insertFolderMembers(listOf(PlaylistFolderMember(folder, p.id)))
        assertEquals(1, db.playlists().listFolderMembers().size)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v20To21KeepsGroupsAsChosenLists() = runBlocking<Unit> {
        val file = fileAt(20) {
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels) VALUES (5, 'G', 0, '', '', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals("", db.groups().get(5)!!.ruleText)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v21To22TurnsNameTermsIntoANameRule() = runBlocking<Unit> {
        val file = fileAt(21) {
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels, nameTerms) VALUES (5, 'Lo-fi', 0, '', '', 0, 'lofi,chill')")
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels, nameTerms) VALUES (6, 'Picked', 1, '', '', 0, '')")
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('yt', 'c', 'Chill beats', 1)")
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('yt', 'd', 'Other', 1)")
            execSQL("INSERT INTO group_members (groupId, source, creatorId) VALUES (6, 'yt', 'd')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val lofi = db.groups().get(5)!!
        assertEquals(GroupRule(setOf(RuleField.NAME), "lofi,chill"), lofi.rule)
        assertEquals(null, db.groups().get(6)!!.rule)
        assertEquals(listOf(GroupMember(6, "yt", "d")), db.groups().membersOf(6))
        assertEquals(null, db.subscriptions().get("yt", "c")!!.description)
        assertEquals("", db.subscriptions().get("yt", "c")!!.tags)
        assertEquals(emptyList(), db.groups().listBans())
        db.close()
        file.deleteQuietly()
    }

    // why: Room chains the auto-migrations, so a file from before #90 (22) and one from after it (23) both reach 24
    @Test fun v22And23To24KeepHistoryWithNoDevice() = runBlocking<Unit> {
        for (version in listOf(22, 23)) {
            val file = fileAt(version) {
                execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'i', 'VIDEO', 't', 'u', 5, 2, 0)")
                execSQL("INSERT INTO watch_sessions (source, itemId, type, title, startedAtMillis, endedAtMillis, watchedMillis) VALUES ('rss', 'i', 'VIDEO', 't', 1, 2, 20000)")
            }
            val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
            assertEquals(null to null, db.history().get("rss", "i")!!.let { it.deviceId to it.deviceName }, "from $version")
            assertEquals(null to null, db.watchSessions().list().single().let { it.deviceId to it.deviceName }, "from $version")
            assertEquals(listOf(SeenDevice(null, null, 2)), db.history().observeDevices().first(), "from $version")
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v25To26KeepsGroupsWithNoExclusionsAndDeletingOneCascades() = runBlocking<Unit> {
        val file = fileAt(25) {
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels, ruleFields, ruleText) VALUES (5, 'Chill', 0, '', '', 0, 'NAME', 'lofi')")
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels) VALUES (6, 'Study', 1, '', '', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        assertEquals(listOf(5L, 6L), db.groups().list().map { it.id })
        assertEquals(emptyList(), db.groups().listExclusions())
        db.groups().addExclusions(listOf(GroupExclusion(5, 6)))
        db.groups().delete(6)
        assertEquals(emptyList(), db.groups().listExclusions())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v27To28GivesListRowsTheEpisodeOfTheirItem() = runBlocking<Unit> {
        val ref = """{"seriesId":"sr","seriesTitle":"Show","seasonId":"s2","season":2,"number":5.0}"""
        val file = fileAt(27) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, notify, tags, kind) VALUES ('pt', 'sr', 'Show', 1, 1, '', 'SERIES')")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis, membersOnly, short, episode) VALUES ('pt', 'e25', 'sr', 'Show', 'VIDEO', 't', 'u', 1, 0, 0, '$ref')")
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished, episode) VALUES ('pt', 'e24', 'VIDEO', 't', 'u', 0, 1, 1, '$ref')")
            execSQL("INSERT INTO queue (position, source, itemId, type, title, url) VALUES (0, 'pt', 'e25', 'VIDEO', 't', 'u')")
            execSQL("INSERT INTO queue (position, source, itemId, type, title, url) VALUES (1, 'yt', 'plain', 'VIDEO', 't', 'u')")
            execSQL("INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis) VALUES ('pt', 'e25', 'sr', 'Show', 'VIDEO', 't', 'u', 1)")
            execSQL("INSERT INTO playlists (id, name, createdAtMillis) VALUES (1, 'Mix', 1)")
            execSQL("INSERT INTO playlist_items (playlistId, source, itemId, type, title, url, position, addedAtMillis) VALUES (1, 'pt', 'e24', 'VIDEO', 't', 'u', 0, 1)")
            execSQL("INSERT INTO downloads (source, itemId, type, title, url, kind, status, audioOnly, pinned, sizeBytes, downloadedBytes, attempts, retryAtMillis, createdAtMillis) VALUES ('pt', 'e24', 'VIDEO', 't', 'u', 'MANUAL', 'DONE', 0, 0, 0, 0, 0, 0, 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val queue = db.queue().list().associateBy { it.itemId }
        assertEquals(5.0, queue.getValue("e25").entry?.number)
        assertEquals(null, queue.getValue("plain").entry)
        assertEquals("sr", db.inbox().list().single().entry?.seriesId)
        assertEquals("sr", db.playlists().entries(1).single().entry?.seriesId)
        assertEquals("sr", db.downloads().get("pt", "e24")?.entry?.seriesId)
        db.close()
        file.deleteQuietly()
    }

    // why: the manual part of 29 to 30 reaches the database through the shared builder step, so this opens the file as the app does
    @Test fun v29To30MovesLinkedCreatorsIntoMediaLinks() = runBlocking<Unit> {
        val file = fileAt(29) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, url, avatar, addedAtMillis, kind) VALUES ('youtube', 'UCa', 'Alice YT', 'https://yt/a', 'yt-av', 1, 'CHANNEL')")
            execSQL("INSERT INTO subscriptions (source, creatorId, name, url, avatar, addedAtMillis, kind) VALUES ('peertube', 'alice@pt', 'Alice PT', NULL, NULL, 2, 'CHANNEL')")
            execSQL("INSERT INTO subscriptions (source, creatorId, name, url, avatar, addedAtMillis, kind) VALUES ('rss', 'http://b', 'Blog', 'http://b', 'b-av', 3, 'CHANNEL')")
            execSQL("INSERT INTO linked_creators (id, name, avatarSource, avatarCreatorId, createdAtMillis, preferredSource) VALUES (7, 'Alice', 'peertube', 'alice@pt', 11, 'peertube')")
            execSQL("INSERT INTO linked_creators (id, name, avatarSource, avatarCreatorId, createdAtMillis, preferredSource) VALUES (8, 'Blogger', NULL, NULL, 12, NULL)")
            execSQL("INSERT INTO linked_members (linkId, source, creatorId, position) VALUES (7, 'youtube', 'UCa', 0)")
            execSQL("INSERT INTO linked_members (linkId, source, creatorId, position) VALUES (7, 'peertube', 'alice@pt', 1)")
            execSQL("INSERT INTO linked_members (linkId, source, creatorId, position) VALUES (8, 'rss', 'http://b', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(3, db.subscriptions().list().size)
        db.close()
        fun query(sql: String): List<List<String?>> {
            val c = BundledSQLiteDriver().open(file.toString())
            try {
                val st = c.prepare(sql)
                try {
                    val rows = mutableListOf<List<String?>>()
                    while (st.step()) rows += (0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) }
                    return rows
                } finally {
                    st.close()
                }
            } finally {
                c.close()
            }
        }
        assertEquals(
            listOf(listOf("7", "Alice", "peertube", "CHANNEL", "alice@pt", "11", "peertube"), listOf("8", "Blogger", null, null, null, "12", null)),
            query("SELECT id, name, avatarSource, avatarKind, avatarRefId, createdAtMillis, preferredSource FROM media_links ORDER BY id"),
        )
        assertEquals(
            listOf(
                listOf("7", "youtube", "CHANNEL", "UCa", "Alice YT", "yt-av", "https://yt/a", null, "0"),
                listOf("7", "peertube", "CHANNEL", "alice@pt", "Alice PT", null, null, null, "1"),
                listOf("8", "rss", "CHANNEL", "http://b", "Blog", "b-av", "http://b", null, "0"),
            ),
            query("SELECT linkId, source, kind, refId, name, avatar, url, type, position FROM media_link_members ORDER BY linkId, position"),
        )
        assertEquals(emptyList(), query("SELECT name FROM sqlite_master WHERE name IN ('linked_creators', 'linked_members')"))
        assertEquals(listOf(listOf("3")), query("SELECT COUNT(*) FROM subscriptions"))
        file.deleteQuietly()
    }

    @Test fun v19To20GivesIdsUniqueAcrossDevices() = runBlocking<Unit> {
        val file = fileAt(19) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('yt', 'c', 'C', 1)")
            execSQL("INSERT INTO playlists (id, name, createdAtMillis) VALUES (1, 'Mix', 1)")
            execSQL("INSERT INTO playlists (id, name, builtin, createdAtMillis) VALUES (2, 'Watch later', 'WATCH_LATER', 1)")
            execSQL("INSERT INTO playlists (id, name, createdAtMillis, remoteSource, remoteId) VALUES (3, 'Remote', 1, 'yt', 'PL1')")
            execSQL("INSERT INTO playlist_items (playlistId, source, itemId, type, title, url, position, addedAtMillis) VALUES (1, 'yt', 'v', 'VIDEO', 't', 'u', 0, 1)")
            execSQL("INSERT INTO playlist_folders (id, name, createdAtMillis) VALUES (1, 'F', 1)")
            execSQL("INSERT INTO playlist_folder_members (folderId, playlistId) VALUES (1, 1)")
            execSQL("INSERT INTO user_groups (id, name, position, types, sources, allChannels, autoCategory) VALUES (1, 'Music', 0, '', '', 0, 'Music')")
            execSQL("INSERT INTO group_members (groupId, source, creatorId) VALUES (1, 'yt', 'c')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        val byName = db.playlists().list().associateBy { it.name }
        assertEquals(builtinPlaylistId(BuiltinPlaylist.WATCH_LATER), byName.getValue("Watch later").id)
        assertEquals(remotePlaylistId("yt", "PL1"), byName.getValue("Remote").id)
        val mix = byName.getValue("Mix").id
        assertTrue(mix >= 1L shl 32)
        assertEquals(listOf("v"), db.playlists().entries(mix).map { it.itemId })
        assertEquals(listOf(mix), db.playlists().listFolderMembers().map { it.playlistId })
        val group = db.groups().list().single()
        assertEquals(categoryGroupId("Music"), group.id)
        assertEquals(1, db.groups().membersOf(group.id).size)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v34To35AddsTheImportTables() = runBlocking<Unit> {
        val file = fileAt(34) {}
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val p = PendingProgress("pt", "sr", "/c/1", 1.0, "t", true, 0, 5)
        val r = TrackerRecord("pt", "sr", "mal", "9", null, "t", "u", 1, 8.0, 3.0, 10, null, null, 6)
        db.pendingProgress().insertAll(listOf(p))
        db.trackerRecords().upsertAll(listOf(r))
        assertEquals(listOf(p), db.pendingProgress().list())
        assertEquals(listOf(r), db.trackerRecords().list())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v36To37KeepsSizes() = runBlocking<Unit> {
        val file = fileAt(36) {
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss','i','PODCAST','t','u',0,2,0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(emptyList(), db.history().list().single().thumbnails)
        val sizes = listOf(SizedImage("a", 320), SizedImage("b", 1280))
        db.history().upsert(db.history().list().single().copy(thumbnails = sizes))
        assertEquals(sizes, db.history().list().single().thumbnails)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v37To38AddsTheRefreshLease() = runBlocking<Unit> {
        val file = fileAt(37) {}
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(null, db.refreshLease().get())
        val lease = RefreshLease(0, "d", 1, 2, 3)
        db.refreshLease().put(lease)
        assertEquals(lease, db.refreshLease().get())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v38To39KeepsSyncState() = runBlocking<Unit> {
        val file = fileAt(38) {
            execSQL("INSERT INTO sync_state (id, device, clock, applying) VALUES (0, 'dev', 42, 0)")
            for (i in 1..7) {
                // why: database 56 seeds each follow baseline at its last refresh, so an old refresh keeps the clock comparable
                execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, lastRefreshMillis) VALUES ('yt', 'c$i', 'C$i', 1, 5)")
                execSQL("INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) VALUES ('subscriptions', '[\"yt\",\"c$i\"]', 1, 'dev', 0, $i, '{}')")
            }
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val state = checkNotNull(db.sync().state())
        assertEquals("dev", state.device)
        // why: a log entry that only lacks keys is renumbered at open, never re-stamped, so the clock stays
        assertEquals(42L, state.clock)
        assertTrue(state.lastSeq >= 7)
        val store = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore(db)
        store.start("dev")
        val before = store.lastSeq()
        db.subscriptions().upsert(Subscription("yt", "next", "Next"))
        assertEquals(before + 1, store.lastSeq())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v39To40KeepsTheFeed() = runBlocking<Unit> {
        val ids = listOf("a" to 100L, "b" to 300L, "c" to 300L, "d" to 200L, "e" to null, "f" to null)
        val file = fileAt(39) {
            for (s in 0..1) execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('s$s', 'c', 'C', 1)")
            for ((i, p) in ids.withIndex()) {
                val published = p.second?.toString() ?: "NULL"
                execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis, publishedAtMillis) VALUES ('s${i % 2}', '${p.first}', 'c', 'C', 'VIDEO', 't', 'u', ${10 - i}, $published)")
            }
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val rows = db.feed().observe().first()
        assertEquals(listOf("b", "c", "d", "a", "e", "f"), rows.map { it.itemId })
        db.close()
        file.deleteQuietly()
    }

    @Test fun v40To41AddsSyncRemovals() = runBlocking<Unit> {
        val file = fileAt(40) {
            execSQL("INSERT INTO sync_devices (id, name, certificate, addedAtMillis) VALUES ('d', 'Phone', 'c', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(listOf("d"), db.sync().devices().map { it.id })
        assertEquals(emptyList(), db.sync().removals())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v41To42AddsSeriesGrouping() = runBlocking<Unit> {
        val file = fileAt(41) {
            execSQL("INSERT INTO custom_volumes (source, seriesId, id, title, position, itemIds, updatedAtMillis) VALUES ('rss', 's', 'v', 'Vol', 0, '[]', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(listOf("v"), db.customVolumes().listAll().map { it.id })
        assertEquals(emptyList(), db.seriesGrouping().listAll())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v31To32GivesDownloadsNoPagesYet() = runBlocking<Unit> {
        val file = fileAt(31) {
            execSQL("INSERT INTO downloads (source, itemId, type, title, url, kind, status, audioOnly, pinned, sizeBytes, downloadedBytes, attempts, retryAtMillis, createdAtMillis) VALUES ('pt', 'e1', 'VIDEO', 't', 'u', 'MANUAL', 'DONE', 0, 0, 5, 5, 0, 0, 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val row = db.downloads().get("pt", "e1")!!
        assertEquals(DownloadStatus.DONE, row.status)
        assertEquals(5, row.sizeBytes)
        assertEquals(0, row.pagesDone)
        assertEquals(null, row.pageCount)
        db.downloads().upsert(row.copy(itemId = "ch", type = ContentType.COMIC, pagesDone = 2, pageCount = 9))
        assertEquals(2 to 9, db.downloads().get("pt", "ch")!!.let { it.pagesDone to it.pageCount })
        db.close()
        file.deleteQuietly()
    }

    @Test fun v42To43AddsCreatorsWithAnEmptyDefault() = runBlocking<Unit> {
        val file = fileAt(42) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'i', 'c', 'C', 'VIDEO', 't', 'u', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val item = db.feed().observe().first().single()
        assertEquals("i", item.itemId)
        assertEquals(emptyList(), item.creators)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v45To46AddsStoredThumbnails() = runBlocking<Unit> {
        val file = fileAt(45) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        db.storedThumbnails().upsertAll(listOf(StoredThumbnail("rss", "i", "a", byteArrayOf(1, 2), 3)))
        assertEquals(listOf("a"), db.storedThumbnails().observe("rss", "i").first().map { it.variantId })
        db.close()
        file.deleteQuietly()
    }

    @Test fun v44To45AddsPinnedThumbnails() = runBlocking<Unit> {
        val file = fileAt(44) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        db.pinnedThumbnails().upsert(PinnedThumbnail("rss", "i", "a", byteArrayOf(1, 2), 3))
        assertEquals("a", db.pinnedThumbnails().observe("rss", "i").first()?.variantId)
        db.pinnedThumbnails().delete("rss", "i")
        assertEquals(null, db.pinnedThumbnails().observe("rss", "i").first())
        db.close()
        file.deleteQuietly()
    }

    @Test fun v52To53AddsFamilyAndKeepsTheGap() = runBlocking<Unit> {
        val file = fileAt(52) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, uploadGapMillis) VALUES ('rss', 'c', 'C', 1, 86400000)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val sub = db.subscriptions().list().single()
            assertEquals("C", sub.name)
            assertEquals(86_400_000L, sub.uploadGapMillis)
            assertNull(sub.family)
            db.subscriptions().setUploadGap("rss", "c", 86_400_000L, "MUSIC")
            assertEquals("MUSIC", db.subscriptions().get("rss", "c")?.family)
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v51To52AddsTextVariantsAndKeepsData() = runBlocking<Unit> {
        val file = fileAt(51) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        assertEquals(listOf("C"), db.subscriptions().list().map { it.name })
        val row = TextVariant("a.ext", "v", "pt-BR", "Original", "Descrição", 5)
        db.textVariants().upsert(row)
        assertEquals(row, db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR"))
        db.close()
        file.deleteQuietly()
    }

    @Test fun v53To54KeepsTextVariantsAsItems() = runBlocking<Unit> {
        val file = fileAt(53) {
            execSQL(
                "INSERT INTO text_variants (source, itemId, language, title, description, fetchedAtMillis) " +
                    "VALUES ('a.ext', 'v', 'pt-BR', 'Original', 'Descrição', 5)",
            )
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val row = TextVariant("a.ext", "v", "pt-BR", "Original", "Descrição", 5, TextVariantKind.ITEM)
            assertEquals(row, db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR"))
            val kind = db.useReaderConnection { c ->
                c.usePrepared("SELECT kind FROM text_variants WHERE source = 'a.ext' AND itemId = 'v'") { st ->
                    st.step()
                    st.getText(0)
                }
            }
            assertEquals("item", kind)
            val series = row.copy(itemId = "s", kind = TextVariantKind.SERIES)
            db.textVariants().upsert(series)
            assertEquals(series, db.textVariants().get("a.ext", TextVariantKind.SERIES, "s", "pt-BR"))
            assertNull(db.textVariants().get("a.ext", TextVariantKind.ITEM, "s", "pt-BR"))
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v43To44AddsThumbnailVariantsWithAnEmptyDefault() = runBlocking<Unit> {
        val file = fileAt(43) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'i', 'c', 'C', 'VIDEO', 't', 'u', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val item = db.feed().observe().first().single()
        assertEquals(emptyList(), item.thumbnailVariants)
        db.close()
        file.deleteQuietly()
    }

    @Test fun v50To51IndexesFeedItemsBySourceCreatorTypeAndTimesAndKeepsTheRows() = runBlocking<Unit> {
        val file = fileAt(50) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'i', 'c', 'C', 'VIDEO', 't', 'u', 0)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'j', 'c', 'C', 'MUSIC', 't', 'u', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals(listOf("i", "j"), db.feed().observe().first().map { it.itemId }.sorted())
            val columns = db.useReaderConnection { c ->
                c.usePrepared("SELECT name FROM pragma_index_info('index_feed_items_source_creatorId_type_publishedAtMillis_fetchedAtMillis') ORDER BY seqno") { st ->
                    buildList { while (st.step()) add(st.getText(0)) }
                }
            }
            assertEquals(listOf("source", "creatorId", "type", "publishedAtMillis", "fetchedAtMillis"), columns)
            val old = db.useReaderConnection { c ->
                c.usePrepared("SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_feed_items_source_creatorId'") { st ->
                    buildList { while (st.step()) add(st.getText(0)) }
                }
            }
            assertEquals(emptyList(), old)
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v54To55GivesExistingRowsMediaKind() = runBlocking<Unit> {
        val file = fileAt(54) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'f', 'c', 'C', 'VIDEO', 't', 'u', 0)")
            execSQL("INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis) VALUES ('rss', 'up', 'c', 'C', 'VIDEO', 't', 'u', 1)")
            execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'h', 'VIDEO', 't', 'u', 0, 1, 0)")
            execSQL("INSERT INTO downloads (source, itemId, type, title, url, kind, status, audioOnly, pinned, sizeBytes, downloadedBytes, attempts, retryAtMillis, createdAtMillis) VALUES ('rss', 'd', 'VIDEO', 't', 'u', 'MANUAL', 'DONE', 0, 0, 0, 0, 0, 0, 1)")
            execSQL("INSERT INTO queue (position, source, itemId, type, title, url) VALUES (0, 'rss', 'q', 'VIDEO', 't', 'u')")
            execSQL("INSERT INTO playlists (id, name, createdAtMillis) VALUES (1, 'P', 1)")
            execSQL("INSERT INTO playlist_items (playlistId, source, itemId, type, title, url, position, addedAtMillis) VALUES (1, 'rss', 'p', 'VIDEO', 't', 'u', 0, 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals(ItemKind.MEDIA, db.feed().observe().first().single().kind)
            assertEquals(ItemKind.MEDIA, db.inbox().list().single().kind)
            assertEquals(ItemKind.MEDIA, db.history().list().single().kind)
            assertEquals(ItemKind.MEDIA, db.downloads().get("rss", "d")?.itemKind)
            assertEquals(ItemKind.MEDIA, db.queue().list().single().kind)
            assertEquals(ItemKind.MEDIA, db.playlists().entries(1).single().kind)
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v49To50AddsAReleaseKindThatRoundTrips() = runBlocking<Unit> {
        val file = fileAt(49) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'c', 'C', 1)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'i', 'c', 'C', 'MUSIC', 't', 'u', 0)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val item = db.feed().observe().first().single()
            assertNull(item.releaseKind)
            db.feed().upsertAll(listOf(item.copy(releaseKind = ReleaseKind.ALBUM)))
            assertEquals(ReleaseKind.ALBUM, db.feed().observe().first().single().releaseKind)
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v54To56AddsFirstSeenFollowBaselinesAndInboxEvents() = runBlocking<Unit> {
        val file = fileAt(54) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, lastRefreshMillis) VALUES ('rss', 'refreshed', 'Refreshed', 1, 1000)")
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis) VALUES ('rss', 'plain', 'Plain', 2)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'older', 'refreshed', 'Refreshed', 'VIDEO', 'Older', 'http://older', 1234)")
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, fetchedAtMillis) VALUES ('rss', 'newer', 'plain', 'Plain', 'PODCAST', 'Newer', 'http://newer', 5678)")
            execSQL("INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis, readAtMillis) VALUES ('rss', 'u-read', 'refreshed', 'Refreshed', 'VIDEO', 'Read', 'http://u-read', 11, 22)")
            execSQL("INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis, readAtMillis) VALUES ('rss', 'u-unread', 'plain', 'Plain', 'PODCAST', 'Unread', 'http://u-unread', 33, NULL)")
            execSQL(
                "INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis, readAtMillis, episode) " +
                    "VALUES ('manga', 'u-chapter', 'show', 'Show', 'COMIC', 'Ch 12', 'http://u-chapter', 44, NULL, " +
                    "'{\"seriesId\":\"series-1\",\"seriesTitle\":\"Show\",\"sectionId\":\"s1\",\"section\":1,\"number\":12.0}')",
            )
        }
        val before = Clock.System.now().toEpochMilliseconds()
        var after = before
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val feed = db.feed().observe().first().associateBy { it.itemId }
            after = Clock.System.now().toEpochMilliseconds()
            assertEquals(1234L, feed.getValue("older").firstSeenAtMillis)
            assertEquals(5678L, feed.getValue("newer").firstSeenAtMillis)
            assertEquals(0L, FeedItem("rss", "new", "plain", "Plain", ContentType.VIDEO, "New", "http://new").firstSeenAtMillis)
        } finally {
            db.close()
        }
        try {
            val follow = rowsAt(file, "SELECT source, creatorId, generation, baselineComplete, baselineAtMillis FROM follow_states ORDER BY creatorId")
            assertEquals(listOf(listOf("rss", "plain", "0", "1"), listOf("rss", "refreshed", "0", "1")), follow.map { it.take(4) })
            assertEquals("1000", follow.first { it[1] == "refreshed" }[4])
            assertEquals(listOf(listOf<String?>("1")), rowsAt(file, "SELECT DISTINCT showInInbox FROM subscriptions"))
            val baseline = checkNotNull(follow.first { it[1] == "plain" }[4]?.toLongOrNull())
            assertTrue(baseline in before..after, "plain follow baseline $baseline is outside $before..$after")

            val inbox = rowsAt(
                file,
                "SELECT source, itemId, creatorId, creatorName, type, title, url, firstSeenAtMillis, discovery, ackAtMillis, ackOrigin, entryKey, subSource, subCreatorId, generation, kind " +
                    "FROM inbox_events ORDER BY itemId",
            )
            val expected: List<List<String?>> = listOf(
                listOf("manga", "u-chapter", "show", "Show", "COMIC", "Ch 12", "http://u-chapter", "44", "LEGACY", null, null, "manga:series-1:s1/1:12.0", "manga", "show", "0", "MEDIA"),
                listOf("rss", "u-read", "refreshed", "Refreshed", "VIDEO", "Read", "http://u-read", "11", "LEGACY", "22", "LEGACY", "rss:u-read", "rss", "refreshed", "0", "MEDIA"),
                listOf("rss", "u-unread", "plain", "Plain", "PODCAST", "Unread", "http://u-unread", "33", "LEGACY", null, null, "rss:u-unread", "rss", "plain", "0", "MEDIA"),
            )
            assertEquals(expected, inbox)
            val indexColumns = rowsAt(file, "SELECT name FROM pragma_index_list('inbox_events')").map { it.single()!! }.associateWith { name ->
                rowsAt(file, "SELECT name FROM pragma_index_info('$name') ORDER BY seqno").map { it.single()!! }
            }
            assertTrue(indexColumns.values.any { it == listOf("ackAtMillis", "subSource", "subCreatorId") }, "missing ack/sub indexes: $indexColumns")
            assertTrue(indexColumns.values.any { it == listOf("entryKey") }, "missing entryKey index: $indexColumns")
        } finally {
            file.deleteQuietly()
        }
    }

    @Test fun v56To57DropsTheUpdatesTableAndItsSyncLogAndKeepsTheInbox() = runBlocking<Unit> {
        val file = fileAt(56) {
            execSQL("INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis) VALUES ('rss', 'u', 'c', 'C', 'VIDEO', 't', 'u', 1)")
            execSQL(
                "INSERT INTO inbox_events (source, itemId, creatorId, creatorName, type, title, url, entryKey, subSource, subCreatorId, generation, firstSeenAtMillis, discovery) " +
                    "VALUES ('rss', 'u', 'c', 'C', 'VIDEO', 't', 'u', 'rss:u', 'rss', 'c', 0, 1, 'LEGACY')",
            )
            execSQL("INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) VALUES ('updates', '[\"rss\",\"u\"]', 1, 'a', 0, 1, '{}')")
            execSQL("INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) VALUES ('inbox_events', '[\"rss\",\"u\"]', 1, 'a', 0, 2, '{}')")
        }
        // why: without the app's open callback, so what is left of the sync log is the migration's doing
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).addMigrations(MediaLinksMigration).setDriver(BundledSQLiteDriver()).build()
        try {
            assertEquals(listOf("u"), db.inbox().list().map { it.itemId })
        } finally {
            db.close()
        }
        try {
            assertEquals(emptyList(), rowsAt(file, "SELECT name FROM sqlite_master WHERE tbl_name = 'updates'"))
            assertEquals(listOf(listOf<String?>("inbox_events")), rowsAt(file, "SELECT tbl FROM sync_log"))
        } finally {
            file.deleteQuietly()
        }
    }

    @Test fun v57To58AddsTheTorrentsAndKeepsTheHistory() = runBlocking<Unit> {
        val file = fileAt(57) { execSQL("INSERT INTO history (source, itemId, type, title, url, positionMillis, lastWatchedAtMillis, finished) VALUES ('rss', 'i', 'VIDEO', 't', 'u', 7, 9, 0)") }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals(listOf("i" to 7L), db.history().list().map { it.itemId to it.positionMillis })
            assertEquals(0, db.torrents().count().first())
            db.torrents().add(TorrentRow("aa", "magnet:?xt=urn:btih:aa", byteArrayOf(1), "Harbor Lights", null, 5))
            db.torrents().setFiles("aa", "[]")
            val row = assertNotNull(db.torrents().get("aa"))
            assertEquals(listOf("magnet:?xt=urn:btih:aa", "Harbor Lights", "[]", null), listOf(row.magnet, row.name, row.files, row.frame))
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun aNewTranslationOfAMigratedChapterAddsNoEvent() = runBlocking<Unit> {
        val file = fileAt(54) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, lastRefreshMillis, kind) VALUES ('manga', 'show', 'Show', 1, 100, 'SERIES')")
            execSQL(
                "INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis, readAtMillis, episode) " +
                    "VALUES ('manga', 'u-chapter', 'show', 'Show', 'COMIC', 'Ch 12', 'http://u-chapter', 44, NULL, " +
                    "'{\"seriesId\":\"series-1\",\"seriesTitle\":\"Show\",\"sectionId\":\"s1\",\"section\":1,\"number\":12.0}')",
            )
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val lib = testGraph(db = db, clock = { 200L })
        try {
            val sub = assertNotNull(db.subscriptions().get("manga", "show"))
            val entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 12.0)
            val translation = FeedItem(
                "manga", "u-chapter-pt", "show", "Show", ContentType.COMIC, "Ch 12 PT", "https://x/u-chapter-pt",
                publishedAtMillis = 150L, entry = entry,
            )
            RefreshWrites(lib.koin.get()).run {
                add(sub, listOf(translation), null)
                flush()
            }

            assertEquals(listOf("u-chapter"), db.inbox().list().map { it.itemId })
            assertEquals("manga:series-1:s1/1:12.0", db.inbox().list().single().entryKey)
        } finally {
            lib.stop()
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun consumingAMigratedChapterResolvesItsEvent() = runBlocking<Unit> {
        val file = fileAt(54) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, addedAtMillis, lastRefreshMillis, kind) VALUES ('manga', 'show', 'Show', 1, 100, 'SERIES')")
            execSQL(
                "INSERT INTO updates (source, itemId, creatorId, creatorName, type, title, url, roundAtMillis, readAtMillis, episode) " +
                    "VALUES ('manga', 'u-chapter', 'show', 'Show', 'COMIC', 'Ch 12', 'http://u-chapter', 44, NULL, " +
                    "'{\"seriesId\":\"series-1\",\"seriesTitle\":\"Show\",\"sectionId\":\"s1\",\"section\":1,\"number\":12.0}')",
            )
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        val lib = testGraph(db = db, clock = { 200L })
        try {
            val entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 12.0)
            lib.history.recordProgress(
                PlayItem("manga", "u-chapter", ContentType.COMIC, "Ch 12", "http://u-chapter", entry = entry),
                positionMillis = 1,
                durationMillis = 20,
                live = false,
            )

            val event = db.inbox().list().single()
            assertNotNull(event.ackAtMillis)
            assertEquals(InboxAckOrigin.CONSUMED, event.ackOrigin)
        } finally {
            lib.stop()
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v59To60AddsWorkSourcesAndKeepsWhatIsSavedAndTranslated() = runBlocking<Unit> {
        val file = fileAt(59) {
            seedSavedComic()
            execSQL(
                "INSERT INTO translation_history (id, source, workId, workKind, field, titleReference, sourceText, sourceLanguage, targetLanguage, createdAtMillis, provider, model, result, providerId) " +
                    "VALUES ('h', 'm', 's', 'series', 'title', 'T', 'T', 'ja', 'en', 3, 'P', 'model', 'Harbor', 'p')",
            )
            execSQL("INSERT INTO translation_cache (cacheKey, historyId) VALUES ('k', 'h')")
            execSQL("INSERT INTO translation_usage (day, providerId, provider, model, requests) VALUES ('2026-05-18', 'p', 'P', 'model', 4)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertSavedComicKept(db)
            assertEquals("Harbor", db.translationHistory().cached("k")?.result)
            assertEquals(listOf(4), db.translationUsage().since("2026-05-18").first().map { it.requests })
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    // why: 0.21.0 has version 58, so its users get both changes in one start
    @Test fun v58To60AddsTranslationsAndWorkSourcesAndKeepsWhatIsSaved() = runBlocking<Unit> {
        val file = fileAt(58) { seedSavedComic() }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertSavedComicKept(db)
            assertEquals(0, db.translationHistory().count())
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v60To61SeedsTheReleaseDatesOfWhatTheFeedHolds() = runBlocking<Unit> {
        val file = fileAt(60) {
            execSQL("INSERT INTO subscriptions (source, creatorId, name, url, addedAtMillis) VALUES ('m', 's', 'S', 'u', 1)")
            val day = 86_400_000L
            for (n in 1..30) {
                execSQL(
                    "INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, publishedAtMillis, fetchedAtMillis, episode) " +
                        "VALUES ('m', 'c$n', 's', 'S', 'COMIC', 'Ch $n', 'u', ${n * day}, 1, '{\"seriesId\":\"s\",\"section\":2,\"number\":$n.0}')",
                )
            }
            execSQL("INSERT INTO feed_items (source, itemId, creatorId, creatorName, type, title, url, publishedAtMillis, fetchedAtMillis) VALUES ('m', 'undated', 's', 'S', 'COMIC', 'X', 'u', NULL, 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val dates = db.releaseDates().of("m", "s").sortedBy { it.publishedAtMillis }
            assertEquals((7..30).map { "c$it" }, dates.map { it.itemId })
            assertEquals(ReleaseDate("m", "s", "c30", 30 * 86_400_000L, 30.0, 2), dates.last())
            val sub = assertNotNull(db.subscriptions().get("m", "s"))
            assertTrue(sub.showInUpcoming)
            assertNull(sub.ongoing)
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }

    @Test fun v61To62AddsTheUsageOfExtensionsAndKeepsTheInstalledOnes() = runBlocking<Unit> {
        val file = fileAt(61) {
            execSQL("INSERT INTO repos (url, publicKey, addedAtMillis) VALUES ('r', 'k', 1)")
            execSQL("INSERT INTO extensions (id, repoUrl, name, version, manifest, code, signature, installedAtMillis) VALUES ('e', 'r', 'E', '1.0.0', '{}', 'code', 's', 1)")
            execSQL("INSERT INTO extension_store (extensionId, `key`, value) VALUES ('e', 'k', 'v')")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals("code", db.extensions().installed("e")?.code)
            assertEquals(listOf("k"), db.extensions().storeKeys("e"))
        } finally {
            db.close()
        }
        assertEquals(emptyList(), rowsAt(file, "SELECT * FROM extension_usage"))
        assertEquals(listOf("extensionId", "day", "kind", "host"), rowsAt(file, "SELECT name FROM pragma_table_info('extension_usage') WHERE pk > 0 ORDER BY pk").map { it.single() })
        file.deleteQuietly()
    }

    @Test fun v62To63AddsTheListOfWorksWithoutASourceAndKeepsTheSavedOnes() = runBlocking<Unit> {
        val file = fileAt(62) {
            execSQL("INSERT INTO tracked (source, seriesId, type, title, url, status, progress, repeats, notes, addedAtMillis, updatedAtMillis, tags) VALUES ('m', 's', 'COMIC', 'T', 'u', 'CURRENT', 3, 0, 'n', 1, 2, 'x')")
            execSQL("INSERT INTO pending_progress (source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis) VALUES ('m', 's', '/1', 1.0, 'Ch 1', 1, 0, 1)")
        }
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            assertEquals("T", db.tracked().get("m", "s")?.title)
            assertEquals(listOf("/1"), db.pendingProgress().list().map { it.chapterUrl })
            assertEquals(emptyList(), db.pendingWorks().listAll())
            val work = PendingWork("w", "Mihon", ContentType.COMIC, "W", addedAtMillis = 1, updatedAtMillis = 1)
            db.pendingWorks().upsertAll(listOf(work))
            db.pendingFinds().insertAll(listOf(PendingFind("w", "m")))
            assertEquals(listOf(work), db.pendingWorks().listAll())
            assertEquals(listOf(FindKey("w", "m")), db.pendingFinds().asked())
        } finally {
            db.close()
            file.deleteQuietly()
        }
    }
}
