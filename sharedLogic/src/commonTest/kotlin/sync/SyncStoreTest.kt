package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.builtinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deletePlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Device(val id: String) {
    val library: Library = testLibrary()
    val store = SyncStore(library.db)
    val cursors = mutableMapOf<String, Long>()
}

private suspend fun device(id: String) = Device(id).also { it.store.start(id) }

/** Everything [from] has that [to] has not seen, in pages as a session sends them. */
private suspend fun pull(to: Device, from: Device): Applied {
    val all = mutableListOf<Change>()
    while (true) {
        val page = from.store.after(to.cursors[from.id] ?: 0, to.id, limit = 3)
        if (page.isEmpty()) break
        all += page
        to.cursors[from.id] = page.last().seq
    }
    return to.store.apply(all)
}

private suspend fun both(a: Device, b: Device) {
    pull(b, a)
    pull(a, b)
}

private fun sub(id: String, name: String = id) = Subscription("yt", id, name)

private fun item(id: String) = PlayItem("yt", id, ContentType.VIDEO, "Title $id", "https://x/$id")

class SyncStoreTest {
    @Test fun aRowTravelsAndALaterEditWins() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1", "First"))
        pull(b, a)
        assertEquals("First", b.library.db.subscriptions().get("yt", "c1")?.name)

        b.library.db.subscriptions().upsert(sub("c1", "Renamed on b"))
        pull(a, b)
        assertEquals("Renamed on b", a.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun deleteTravelsAndCascades() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        a.library.db.feed().upsertAll(listOf(FeedItem("yt", "v1", "c1", "c1", ContentType.VIDEO, "V", "u", fetchedAtMillis = 5)))
        pull(b, a)
        assertEquals(1, b.library.db.feed().list().size)

        a.library.db.subscriptions().delete("yt", "c1")
        pull(b, a)
        assertNull(b.library.db.subscriptions().get("yt", "c1"))
        assertEquals(0, b.library.db.feed().list().size)
    }

    @Test fun deviceSettingsStay() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val synced = boolPref("feed.hideWatched", PrefScope.SYNCED, false)
        val local = boolPref("device.window.max", PrefScope.DEVICE, false)
        a.library.set(synced, true)
        a.library.set(local, true)
        pull(b, a)
        assertTrue(b.library.prefValue(synced))
        assertEquals(false, b.library.prefValue(local))
    }

    @Test fun concurrentEditsConverge() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1", "from a"))
        b.library.db.subscriptions().upsert(sub("c1", "from b"))
        both(a, b)
        both(a, b)
        assertEquals(a.library.db.subscriptions().get("yt", "c1")?.name, b.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun changesTravelThroughAThirdDevice() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val c = device("c")
        a.library.db.subscriptions().upsert(sub("c1"))
        pull(b, a)
        pull(c, b)
        assertEquals("c1", c.library.db.subscriptions().get("yt", "c1")?.name)
    }

    @Test fun rewritingTheSameRowLogsNothing() = runBlocking<Unit> {
        val a = device("a")
        a.library.db.subscriptions().upsert(sub("c1"))
        val seq = a.store.lastSeq()
        a.library.db.subscriptions().upsert(sub("c1"))
        assertEquals(seq, a.store.lastSeq())
    }

    @Test fun rowsFromBeforeSyncAreSeeded() = runBlocking<Unit> {
        val a = Device("a")
        a.library.db.subscriptions().upsert(sub("old"))
        a.store.start("a")
        val b = device("b")
        pull(b, a)
        assertEquals("old", b.library.db.subscriptions().get("yt", "old")?.name)
    }

    @Test fun builtinPlaylistsMerge() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.addToPlaylist(a.library.builtinPlaylist(BuiltinPlaylist.LIKED).id, item("v1"))
        b.library.addToPlaylist(b.library.builtinPlaylist(BuiltinPlaylist.LIKED).id, item("v2"))
        both(a, b)
        for (d in listOf(a, b)) {
            val liked = d.library.db.playlists().list().filter { it.builtin == BuiltinPlaylist.LIKED }
            assertEquals(1, liked.size)
            assertEquals(setOf("v1", "v2"), d.library.db.playlists().entries(liked.single().id).map { it.itemId }.toSet())
        }
    }

    @Test fun anEntryAddedToAPlaylistDeletedElsewhereGoes() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        val id = a.library.createPlaylist("Mix")
        pull(b, a)
        b.library.deletePlaylist(id)
        a.library.addToPlaylist(id, item("v1"))
        both(a, b)
        both(a, b)
        for (d in listOf(a, b)) {
            assertNull(d.library.db.playlists().get(id))
            assertEquals(0, d.library.db.playlists().entries(id).size)
        }
    }

    @Test fun anExtensionNeedsTheSignatureOfItsPinnedRepo() = runBlocking<Unit> {
        val keys = Keys()
        val m = Json.encodeToString(manifest()).encodeToByteArray()
        val code = "globalThis.extension = {}".encodeToByteArray()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(InstalledExtension("good", "https://repo", "G", "1", m.decodeToString(), code.decodeToString(), keys.sign(m, code)))
        a.library.db.extensions().upsertInstalled(InstalledExtension("forged", "https://repo", "F", "1", m.decodeToString(), "evil()", keys.sign(m, code)))
        val r = pull(b, a)
        assertEquals(listOf("good"), b.library.db.extensions().installedFrom("https://repo").map { it.id })
        assertEquals(1, r.rejected)
    }

    @Test fun aPeerCannotReplaceOrDeleteAManualInstall() = runBlocking<Unit> {
        val keys = Keys()
        val m = Json.encodeToString(manifest()).encodeToByteArray()
        val code = "globalThis.extension = {}".encodeToByteArray()
        val a = device("a")
        val b = device("b")
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(keys.public))))
        a.library.db.extensions().upsertInstalled(InstalledExtension("test.ext", "https://repo", "T", "1", m.decodeToString(), code.decodeToString(), keys.sign(m, code)))
        b.library.installUnsigned(parseUnsignedExtension(m, code), approved = setOf("example.org"))
        val r = pull(b, a)
        assertEquals("local:", b.library.db.extensions().installed("test.ext")?.repoUrl)
        assertEquals(1, r.rejected)
        val d = b.store.apply(listOf(Change("extensions", """["test.ext"]""", 6, "a", true, null)))
        assertEquals(1, d.rejected)
        assertEquals("local:", b.library.db.extensions().installed("test.ext")?.repoUrl)
    }

    @Test fun aRepoWithAnotherKeyIsNotTaken() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        b.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(Keys().public))))
        val pinned = b.library.db.extensions().repo("https://repo")?.publicKey
        a.library.db.extensions().insertRepos(listOf(Repo("https://repo", Base64.encode(Keys().public))))
        pull(b, a)
        assertEquals(pinned, b.library.db.extensions().repo("https://repo")?.publicKey)
    }

    @Test fun aRowWhoseKeyDiffersFromItsClaimedKeyIsRejected() = runBlocking<Unit> {
        val b = device("b")
        val local = boolPref("device.sync.relay", PrefScope.DEVICE, false)
        b.library.db.extensions().insertRepos(listOf(Repo("https://repo", "pinned")))
        val r = b.store.apply(
            listOf(
                Change("settings", """["theme"]""", 5, "a", false, """{"key":"device.sync.relay","value":"true"}"""),
                Change("repos", """["https://evil/x"]""", 5, "a", false, """{"url":"https://repo","publicKey":"other","addedAtMillis":0}"""),
            )
        )
        assertEquals(2, r.rejected)
        assertEquals(false, b.library.prefValue(local))
        assertEquals("pinned", b.library.db.extensions().repo("https://repo")?.publicKey)
    }

    @Test fun aChangeTimedFarInTheFutureIsRejected() = runBlocking<Unit> {
        val b = device("b")
        val before = b.store.lastSeq()
        val r = b.store.apply(listOf(Change("subscriptions", """["yt","c1"]""", Long.MAX_VALUE, "a", false, """{"source":"yt","channelId":"c1","name":"N"}""")))
        assertEquals(1, r.rejected)
        assertEquals(before, b.store.lastSeq())
        assertNull(b.library.db.subscriptions().get("yt", "c1"))
    }

    @Test fun aChangeNeverComesBackAsNewer() = runBlocking<Unit> {
        val a = device("a")
        val b = device("b")
        a.library.db.subscriptions().upsert(sub("c1"))
        pull(b, a)
        val r = pull(a, b)
        assertEquals(0, r.applied)
    }
}
