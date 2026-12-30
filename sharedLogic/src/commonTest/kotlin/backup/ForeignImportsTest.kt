package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.zipOf
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val VIDEO_SITE = """globalThis.extension = { async resolveUrl(url) {
  if (/\/broken/.test(url)) throw new Error("broken");
  const v = /\/watch\/(\w+)/.exec(url);
  if (v) return { kind: "item", id: v[1] };
  const l = /\/list\/(\w+)/.exec(url);
  if (l) return { kind: "playlist", id: l[1] };
  const c = /\/channel\/(\w+)/.exec(url);
  return c ? { kind: "creator", id: c[1] } : null; } };"""

class ForeignImportsTest {
    private val takeout = "ID do canal,URL do canal,Título do canal\r\nUC1,http://www.youtube.com/channel/UC1,One\r\nUC2,http://www.youtube.com/channel/UC2,Two\r\n"
    private val newPipe = """{"app_version":"0.27","subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"},{"service_id":3,"url":"https://media.ccc.de/c/x","name":"X"}]}"""
    private val freeTube = """{"name":"Music","subscriptions":[{"id":"UC1","name":"One"}],"_id":"a"}"""
    private val opml = """<?xml version="1.0"?><opml version="2.0"><body><outline text="News"><outline type="rss" text="A" xmlUrl="https://a.com/rss"/></outline></body></opml>"""

    private val TestGraph.imports: ForeignImports get() = get<ForeignImports>()

    private suspend fun TestGraph.install(id: String, domain: String, code: String = VIDEO_SITE, at: Long = 1) {
        val keys = Keys()
        val repo = "https://$id.repo.test/index.json"
        db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        val manifest = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf(domain), setOf(Capability.DETAIL), audience = Audience.GENERAL))
        db.extensions().upsertInstalled(InstalledExtension(id, repo, id, "1.0.0", manifest, code, keys.sign(manifest.encodeToByteArray(), code.encodeToByteArray()), installedAtMillis = at))
    }

    private fun item(id: String, host: String = "video.test") = ForeignItem(ForeignLink("https://$host/watch/$id"), "Video $id", creator = ForeignChannel(ForeignLink("https://$host/channel/c1"), "Channel"), durationSeconds = 1000)

    private fun channel(id: String, host: String = "video.test") = ForeignChannel(ForeignLink("https://$host/channel/$id"), "Channel $id")

    private fun preview(library: ForeignLibrary) = ForeignPreview(ForeignApp.NEWPIPE, library)

    private val everything = ForeignLibrary(
        subscriptions = listOf(channel("c1"), channel("c2"), channel("x", "gone.test")),
        groups = listOf(ForeignGroup("Mine", listOf(channel("c1").link, channel("x", "gone.test").link))),
        playlists = listOf(
            ForeignPlaylist("First", listOf(ForeignListed(item("a"), 5), ForeignListed(item("b")), ForeignListed(item("z", "gone.test")))),
            ForeignPlaylist("Favorites", listOf(ForeignListed(item("a"))), builtin = BuiltinPlaylist.LIKED),
        ),
        history = listOf(ForeignWatch(item("a"), 100), ForeignWatch(item("a"), 300), ForeignWatch(item("b"), 200)),
        progress = listOf(ForeignProgress(item("a"), 400_000), ForeignProgress(item("c"), 990_000, 1_000_000, atMillis = 50)),
        unreadable = 1,
    )

    // why: a new follow is refreshed in the background, so only what the import wrote of its row is compared
    private suspend fun TestGraph.rows() = listOf(
        db.subscriptions().list().map { it.key to it.addedAtMillis },
        db.playlists().list(),
        db.playlists().listEntries(),
        db.history().list(),
        db.groups().listMembers(),
    )

    @Test fun theContentTellsTheFormatWhateverTheName() = runTest {
        val l = testGraph()
        suspend fun appOf(content: ByteArray) = (l.imports.open("download.bin", content) as? OpenedImport.Ready)?.preview?.app
        assertEquals(ForeignApp.TAKEOUT, appOf(takeout.encodeToByteArray()))
        assertEquals(ForeignApp.NEWPIPE, appOf(newPipe.encodeToByteArray()))
        assertEquals(ForeignApp.FREETUBE, appOf(freeTube.encodeToByteArray()))
        assertEquals(ForeignApp.OPML, appOf(("\uFEFF$opml").encodeToByteArray()))
        assertEquals(ForeignApp.NEWPIPE, (l.imports.open("subscriptions.csv", newPipe.encodeToByteArray()) as OpenedImport.Ready).preview.app, "the content wins over the name")
    }

    @Test fun aFileOfAnotherWayInIsToldApart() = runTest {
        val l = testGraph()
        assertEquals(OpenedImport.OwnBackup, l.imports.open("x.bin", l.backup.export()))
        assertIs<OpenedImport.Mihon>(l.imports.open("x.bin", sampleMihonBackup()))
        assertEquals(OpenedImport.Unknown, l.imports.open("notes.txt", "garbage".encodeToByteArray()))
        assertEquals(OpenedImport.Unknown, l.imports.open("x.bin", ByteArray(0)))
        assertEquals(OpenedImport.Unknown, l.imports.open("x.bin", zipOf("a.txt" to "a")))
        assertEquals(OpenedImport.Unknown, l.imports.open("x.bin", gzipOf("[1]")))
    }

    @Test fun aDamagedFileOfAKnownKindIsRejected() = runTest {
        val l = testGraph()
        val zip = testZipBytes(listOf("newpipe.db" to ByteArray(4096) { 1 }))
        for ((name, bytes) in listOf("a.zip" to zip, "a.zip" to zip.copyOf(60), "a.zip" to zipOf("a.txt" to "a"), "a.json" to "nope".encodeToByteArray(), "a.opml" to "<x/>".encodeToByteArray(), "a.tachibk" to "nope".encodeToByteArray())) {
            val o = l.imports.open(name, bytes)
            assertIs<OpenedImport.Rejected>(o, "$name: $o")
            assertTrue(o.reason.isNotBlank())
        }
    }

    @Test fun aRenamedSubscriptionFileStillImportsAtOnce() = runTest {
        val l = testGraph()
        val o = l.backup.openFile("subs.txt", newPipe.encodeToByteArray())
        assertEquals(listOf(1, 1), assertIs<ImportOutcome.Imported>(o).result.let { listOf(it.added, it.skipped) })
        assertIs<ImportOutcome.Mihon>(l.backup.openFile("backup.gz", sampleMihonBackup()))
    }

    @Test fun openingCountsEachKindAndWritesNothing() = runTest {
        val l = testGraph()
        val p = (l.imports.open("a.opml", opml.encodeToByteArray()) as OpenedImport.Ready).preview
        assertEquals(mapOf(ForeignKind.SUBSCRIPTIONS to 1), p.counts)
        assertEquals(1, p.groups)
        assertTrue(p.needs().isEmpty(), "a feed needs no extension")
        assertTrue(l.db.subscriptions().list().isEmpty())
        val all = preview(everything)
        assertEquals(mapOf(ForeignKind.SUBSCRIPTIONS to 3, ForeignKind.PLAYLISTS to 4, ForeignKind.HISTORY to 2, ForeignKind.PROGRESS to 2), all.counts)
        assertEquals(listOf(2, 1), listOf(all.playlists, all.unreadable))
    }

    @Test fun thePreviewNamesTheSitesNoExtensionServes() = runTest {
        val l = testGraph()
        l.install("video", "www.video.test")
        val hosts = LinkMapper(l.db.extensions(), l.sourceCalls).unservedHosts(everything.links(ForeignKind.entries.toSet()))
        assertEquals(setOf("gone.test"), hosts)
        val p = ForeignPreview(ForeignApp.NEWPIPE, everything, hosts)
        assertEquals(listOf(NeededSource("gone.test", 2)), p.needs())
        assertEquals(listOf(NeededSource("gone.test", 1)), p.needs(setOf(ForeignKind.PLAYLISTS)))
        assertTrue(p.needs(setOf(ForeignKind.HISTORY)).isEmpty())
    }

    @Test fun everyKindIsMergedAndReported() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        val r = l.imports.apply(preview(everything))
        assertEquals(
            mapOf(
                ForeignKind.SUBSCRIPTIONS to KindCount(2, 0, 1),
                ForeignKind.PLAYLISTS to KindCount(3, 0, 1),
                ForeignKind.HISTORY to KindCount(2, 0, 0),
                ForeignKind.PROGRESS to KindCount(2, 0, 0),
            ),
            r.counts,
        )
        assertEquals(listOf(2, 1, 1), listOf(r.playlists, r.groups, r.unreadable))
        assertEquals(
            listOf(
                SkippedImport(ForeignKind.SUBSCRIPTIONS, "Channel x", "https://gone.test/channel/x", SkipReason.NO_SOURCE),
                SkippedImport(ForeignKind.PLAYLISTS, "Video z", "https://gone.test/watch/z", SkipReason.NO_SOURCE),
            ),
            r.skipped,
        )
        assertEquals(listOf(NeededSource("gone.test", 2)), r.needs)

        assertEquals(setOf(SubKey("video", "c1"), SubKey("video", "c2")), l.db.subscriptions().list().map { it.key }.toSet())
        val lists = l.db.playlists().list().associateBy { it.name }
        val first = l.db.playlists().entries(lists.getValue("First").id)
        assertEquals(listOf(Triple("a", 0, 5L), Triple("b", 1, 1_000_000L)), first.map { Triple(it.itemId, it.position, it.addedAtMillis) })
        assertEquals("c1", first[0].creatorId)
        assertEquals(listOf("a"), l.db.playlists().entries(checkNotNull(l.db.playlists().builtin(BuiltinPlaylist.LIKED)).id).map { it.itemId })
        assertNull(lists["Favorites"])

        val a = assertNotNull(l.db.history().get("video", "a"))
        assertEquals(listOf<Any?>("Video a", 400_000L, 1_000_000L, 300L, false, null), listOf(a.title, a.positionMillis, a.durationMillis, a.lastWatchedAtMillis, a.finished, a.deviceId))
        assertEquals(200L, l.db.history().get("video", "b")?.lastWatchedAtMillis)
        val c = assertNotNull(l.db.history().get("video", "c"))
        assertEquals(50L to true, c.lastWatchedAtMillis to c.finished)
    }

    @Test fun importingTwiceChangesNothing() = runTest {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        l.install("video", "video.test")
        l.imports.apply(preview(everything))
        val before = l.rows()
        now += 60_000
        val r = l.imports.apply(preview(everything))
        assertEquals(before, l.rows())
        assertEquals(
            mapOf(
                ForeignKind.SUBSCRIPTIONS to KindCount(0, 2, 1),
                ForeignKind.PLAYLISTS to KindCount(0, 3, 1),
                ForeignKind.HISTORY to KindCount(0, 2, 0),
                ForeignKind.PROGRESS to KindCount(0, 2, 0),
            ),
            r.counts,
        )
    }

    @Test fun onlyTheTickedKindsAreImported() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        val r = l.imports.apply(preview(everything), setOf(ForeignKind.HISTORY))
        assertEquals(setOf(ForeignKind.HISTORY), r.counts.keys)
        assertTrue(l.db.subscriptions().list().isEmpty())
        assertTrue(l.db.playlists().listEntries().isEmpty())
        assertEquals(listOf("a" to 0L, "b" to 0L), l.db.history().list().map { it.itemId to it.positionMillis })
        assertTrue(l.imports.apply(preview(everything), emptySet()).counts.isEmpty())
    }

    @Test fun whatNoExtensionClaimedComesInAfterOneIsInstalled() = runTest {
        val l = testGraph()
        val p = preview(ForeignLibrary(history = listOf(ForeignWatch(item("a"), 1))))
        assertEquals(SkipReason.NO_SOURCE, l.imports.apply(p).skipped.single().reason)
        assertTrue(l.db.history().list().isEmpty())
        l.install("video", "video.test")
        assertTrue(l.imports.apply(p).skipped.isEmpty())
        assertEquals("a", l.db.history().list().single().itemId)
    }

    @Test fun aLinkTheExtensionDoesNotKnowOrFailsOnIsToldApart() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        l.install("plain", "plain.test", "globalThis.extension = { async search(q) { return { items: [] }; } };")
        fun watch(url: String) = ForeignWatch(ForeignItem(ForeignLink(url), url), 1)
        val r = l.imports.apply(
            preview(
                ForeignLibrary(history = listOf("https://video.test/about", "https://video.test/broken", "https://video.test/channel/c1", "https://plain.test/watch/a", "no link", "https://video.test/watch/a").map(::watch)),
            ),
        )
        assertEquals(
            mapOf(
                "https://video.test/about" to SkipReason.NOT_RECOGNISED,
                "https://video.test/broken" to SkipReason.FAILED,
                "https://video.test/channel/c1" to SkipReason.NOT_RECOGNISED,
                "https://plain.test/watch/a" to SkipReason.NOT_RECOGNISED,
                "no link" to SkipReason.NOT_RECOGNISED,
            ),
            r.skipped.associate { it.url to it.reason },
        )
        assertEquals(KindCount(1, 0, 5), r.counts[ForeignKind.HISTORY])
        assertTrue(r.needs.isEmpty())
    }

    @Test fun theExtensionOfTheExactHostIsAskedFirstAndTheNextOnesAfterIt() = runTest {
        val l = testGraph()
        l.install("parent", "video.test", at = 1)
        l.install("exact", "tv.video.test", "globalThis.extension = { async resolveUrl(url) { return /only/.test(url) ? { kind: \"item\", id: \"only\" } : null; } };", at = 2)
        l.imports.apply(preview(ForeignLibrary(history = listOf(ForeignWatch(item("only", "tv.video.test"), 1), ForeignWatch(item("a", "tv.video.test"), 2)))))
        assertEquals(setOf("exact" to "only", "parent" to "a"), l.db.history().list().map { it.source to it.itemId }.toSet())
    }

    @Test fun anImportAddsToTheUsersPlaylistsAndKeepsADislike() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        val mine = l.playlistRepository.createPlaylist("first")
        l.playlistRepository.addToPlaylist(mine, PlayItem("video", "b", ContentType.VIDEO, "Mine", "https://video.test/watch/b"))
        l.playlistRepository.toggleBuiltin(BuiltinPlaylist.DISLIKED, PlayItem("video", "a", ContentType.VIDEO, "Video a", "https://video.test/watch/a"))
        val r = l.imports.apply(preview(everything), setOf(ForeignKind.PLAYLISTS))
        assertEquals(listOf("b", "a"), l.db.playlists().entries(mine).map { it.itemId })
        assertEquals("Mine", l.db.playlists().entries(mine).first().title)
        assertEquals(KindCount(1, 1, 2), r.counts[ForeignKind.PLAYLISTS])
        assertEquals(1, r.playlists)
        assertEquals(listOf(SkipReason.NO_SOURCE, SkipReason.KEPT_HERE), r.skipped.map { it.reason })
        assertTrue(l.db.playlists().entries(l.playlistRepository.builtinPlaylist(BuiltinPlaylist.LIKED).id).isEmpty())
    }

    @Test fun aListThatGetsNothingNewIsNotCountedAsTouched() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        assertEquals(2, l.imports.apply(preview(everything), setOf(ForeignKind.PLAYLISTS)).playlists)
        assertEquals(0, l.imports.apply(preview(everything), setOf(ForeignKind.PLAYLISTS)).playlists)
    }

    @Test fun aBookmarkedPlaylistIsSavedOnceAndFollowsItsSource() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        fun bookmark(url: String) = ForeignBookmark(ForeignLink(url), "Theirs")
        val p = preview(ForeignLibrary(bookmarks = listOf("https://video.test/list/p1", "https://video.test/watch/a", "https://gone.test/list/p2").map(::bookmark)))
        assertEquals(3, p.counts[ForeignKind.PLAYLISTS])
        assertEquals(3, p.playlists)
        val r = l.imports.apply(p)
        assertEquals(KindCount(1, 0, 2), r.counts[ForeignKind.PLAYLISTS])
        assertEquals(1, r.playlists)
        assertEquals(listOf(SkipReason.NOT_RECOGNISED, SkipReason.NO_SOURCE), r.skipped.map { it.reason })
        val saved = assertNotNull(l.db.playlists().byRemote("video", "p1"))
        assertEquals("Theirs" to true, saved.name to saved.synced)
        assertNull(saved.syncedAtMillis, "the next round of the playlist sync loads its items")
        val again = l.imports.apply(p)
        assertEquals(KindCount(0, 1, 2) to 0, again.counts[ForeignKind.PLAYLISTS] to again.playlists)
        assertEquals(1, l.db.playlists().listSynced().size)
    }

    @Test fun aPlaylistNothingOfWhichCouldBePlacedIsNotMade() = runTest {
        val l = testGraph()
        l.imports.apply(preview(everything), setOf(ForeignKind.PLAYLISTS))
        assertTrue(l.db.playlists().list().all { it.builtin != null })
    }

    @Test fun anImportFollowsYouTubeChannelsWithoutItsExtension() = runTest {
        val l = testGraph()
        val p = (l.imports.open("a.csv", takeout.encodeToByteArray()) as OpenedImport.Ready).preview
        assertTrue(p.needs().isEmpty())
        assertEquals(KindCount(2, 0, 0), l.imports.apply(p).counts[ForeignKind.SUBSCRIPTIONS])
        assertEquals(setOf(YOUTUBE_SOURCE), l.db.subscriptions().list().map { it.source }.toSet())
    }

    private val video = PlayItem("video", "a", ContentType.VIDEO, "A", "u", durationSeconds = 1000)
    private val here = HistoryEntry("video", "a", ContentType.VIDEO, "Here", "u", positionMillis = 100_000, durationMillis = 1_000_000, lastWatchedAtMillis = 500, deviceId = "d", deviceName = "Desk")

    @Test fun aHistoryWithoutTimesKeepsItsOrderAndTheTimesHere() = runTest {
        var now = 1_000_000L
        val l = testGraph(clock = { now })
        l.install("video", "video.test")
        l.db.history().insertAll(listOf(here.copy(itemId = "b")))
        val p = preview(ForeignLibrary(history = listOf("c", "b", "a").map { ForeignWatch(item(it), null) }, progress = listOf(ForeignProgress(item("a"), 400_000))))
        l.imports.apply(p)
        val rows = l.db.history().list()
        assertEquals(listOf("c", "a", "b"), rows.sortedByDescending { it.lastWatchedAtMillis }.map { it.itemId })
        assertEquals(500L to 400_000L, rows.first { it.itemId == "b" }.lastWatchedAtMillis to rows.first { it.itemId == "a" }.positionMillis)
        now += 60_000
        assertEquals(KindCount(0, 3, 0), l.imports.apply(p).counts[ForeignKind.HISTORY])
        assertEquals(rows, l.db.history().list())
    }

    @Test fun aPlaceTheFileHasNoTimeOrOrderForGoesUnderTheHistory() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        l.db.history().insertAll(listOf(here.copy(itemId = "b")))
        val p = preview(ForeignLibrary(history = listOf(ForeignWatch(item("a"), null)), progress = listOf("c", "a", "b", "d").map { ForeignProgress(item(it), 400_000) }))
        l.imports.apply(p)
        val rows = l.db.history().list()
        assertEquals(listOf("a", "b", "c", "d"), rows.map { it.itemId }, "newest first")
        assertEquals(listOf(1_000_000L, 500L), rows.take(2).map { it.lastWatchedAtMillis })
        assertEquals(listOf(400_000L, 400_000L), rows.drop(2).map { it.positionMillis })
        l.imports.apply(p)
        assertEquals(rows, l.db.history().list())
    }

    @Test fun placesWithoutTimesGoUnderTheDatedHistoryOfTheirFile() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        l.imports.apply(preview(ForeignLibrary(history = listOf(ForeignWatch(item("a"), 300)), progress = listOf(ForeignProgress(item("c"), 400_000)))))
        assertEquals(listOf("a", "c"), l.db.history().list().map { it.itemId })
    }

    @Test fun theQueueGetsWhatItLacksAtItsEnd() = runTest {
        val l = testGraph()
        l.install("video", "video.test")
        l.queueRepository.enqueue(PlayItem("video", "b", ContentType.VIDEO, "Mine", "https://video.test/watch/b"))
        val p = preview(ForeignLibrary(queue = listOf(item("a"), item("b"), item("z", "gone.test"), item("c"))))
        assertEquals(mapOf(ForeignKind.QUEUE to 4), p.counts)
        assertEquals(KindCount(2, 1, 1), l.imports.apply(p).counts[ForeignKind.QUEUE])
        assertEquals(listOf("b" to 0, "a" to 1, "c" to 2), l.db.queue().list().map { it.itemId to it.position })
    }

    private fun place(at: Long, finished: Boolean? = null) = ForeignProgress(item("a"), at, finished = finished)

    @Test fun aLaterPlaceWinsAndAnEarlierOneOnlyFillsAnEmptyRow() {
        assertEquals(here, withProgress(here, video, place(700_000), 400, now = 900))
        assertEquals(here, withProgress(here, video, place(700_000), 500, now = 900))
        assertEquals(here, withProgress(here, video, place(700_000), null, now = 900))
        assertEquals(here.copy(positionMillis = 700_000, lastWatchedAtMillis = 600, deviceId = null, deviceName = null), withProgress(here, video, place(700_000), 600, now = 900))
        val empty = here.copy(positionMillis = 0)
        assertEquals(here.copy(positionMillis = 700_000), withProgress(empty, video, place(700_000), 400, now = 900))
        assertEquals(here.copy(positionMillis = 700_000), withProgress(empty, video, place(700_000), null, now = 900))
        val finished = empty.copy(finished = true)
        assertEquals(finished, withProgress(finished, video, place(700_000), null, now = 900))
        val inParts = empty.copy(partId = "p1")
        assertEquals(inParts, withProgress(inParts, video, place(700_000), 600, now = 900))
    }

    @Test fun aLaterPlaceAtTheStartDoesNotEraseAResumePoint() {
        assertEquals(here, withProgress(here, video, place(0), 600, now = 900))
        assertEquals(here, withProgress(here, video, place(0, finished = false), 600, now = 900))
        val finished = here.copy(positionMillis = 0, finished = true)
        assertEquals(finished, withProgress(finished, video, place(0), 600, now = 900))
        assertTrue(withProgress(here, video, place(0, finished = true), 600, now = 900).finished)
        assertEquals(600L, withProgress(here.copy(positionMillis = 0), video, place(0), 600, now = 900).lastWatchedAtMillis)
    }

    @Test fun aPlaceIsFinishedAsTheFileSaysOrByItsLength() {
        assertEquals(listOf(false, true, false, true), listOf(place(500_000), place(999_000), place(999_000, false), place(1, true)).map { withProgress(null, video, it, 1, now = 900).finished })
        assertEquals(900L, withProgress(null, video, place(1), null, now = 900).lastWatchedAtMillis)
    }

    @Test fun aLaterWatchMovesTheTimeAndKeepsThePlace() {
        assertEquals(here, withWatch(here, video, 500))
        assertEquals(here.copy(lastWatchedAtMillis = 600, deviceId = null, deviceName = null), withWatch(here, video, 600))
        assertEquals(7L, withWatch(null, video, 7).lastWatchedAtMillis)
    }

    @Test fun aFileIsReadWithinItsLimits() {
        val zip = zipOf("a/b.json" to "x".repeat(2048))
        ImportFile(zip, maxTextBytes = 1024).use { file ->
            assertEquals(setOf("a/b.json"), file.entries)
            assertEquals("", file.head)
            assertFailsWith<BackupRejected> { file.text("a/b.json") }
            assertFailsWith<IllegalArgumentException> { file.text("c.json") }
        }
        ImportFile(zip).use { assertEquals(2048, it.text("a/b.json").length) }
        assertFailsWith<BackupRejected> { ImportFile(ByteArray(2048), maxTextBytes = 1024).use { it.text() } }
        assertFailsWith<BackupRejected> { ImportFile(ByteArray(2048), maxDatabaseBytes = 1024).use { file -> file.database { it } } }
        assertFailsWith<IllegalArgumentException> { ImportFile(ByteArray(2048) { 1 }).use { file -> file.database { db -> db.prepare("SELECT * FROM x").close() } } }
        assertFailsWith<IllegalArgumentException> { ImportFile("text".encodeToByteArray()).use { it.text("a") } }
    }

    private fun listed(title: String, type: ContentType, mal: String, score: Int? = 80) = ForeignWork(
        "mal:$mal",
        ImportedWork(type, title, "", null, TrackStatus.COMPLETED, score, emptyList(), "2026-01-02", null, 1, progress = 12, total = 12, ids = mapOf("mal" to mal)),
    )

    @Test fun theWorksOfAListWaitForASourceUnlessTheyAreSaved() = runTest {
        val l = testGraph()
        l.db.tracked().upsert(TrackedWork("m", "s", ContentType.VIDEO, "Mine", status = TrackStatus.PAUSED, addedAtMillis = 1, updatedAtMillis = 1))
        l.db.externalIds().put(ExternalId(LocalKeys.tracked("m", "s"), "mal", "1", ExternalIdOrigin.USER, true, 1))
        val p = preview(ForeignLibrary(works = listOf(listed("Saved", ContentType.VIDEO, "1"), listed("New", ContentType.VIDEO, "2"), listed("Comic", ContentType.COMIC, "1"))))
        assertEquals(mapOf(ForeignKind.SERIES to 2, ForeignKind.COMICS to 1), p.counts)
        assertTrue(p.needs().isEmpty())
        val r = l.imports.apply(p)
        assertEquals(mapOf(ForeignKind.SERIES to KindCount(merged = 1, toLink = 1), ForeignKind.COMICS to KindCount(toLink = 1)), r.counts)
        assertEquals(2, r.toLink)
        assertEquals(emptyList(), r.skipped)
        val saved = assertNotNull(l.db.tracked().get("m", "s"))
        assertEquals(listOf<Any?>("Mine", TrackStatus.PAUSED, 80, "2026-01-02", 0), listOf(saved.title, saved.status, saved.score, saved.startedOn, saved.progress))
        assertEquals(setOf("New" to 12, "Comic" to 12), l.db.pendingWorks().listAll().map { it.title to it.progress }.toSet())
        assertEquals(0, l.imports.apply(p).toLink)
    }
}
