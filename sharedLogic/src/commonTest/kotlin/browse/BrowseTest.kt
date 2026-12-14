package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.interleave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newestFirst
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploads
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BUNDLE = """globalThis.extension = {
  async search(q, cursor) { return { items: [{ id: "v-" + q, type: "video", title: "T", url: "https://e/v", creator: { id: "ch1", name: "Chan" } }], nextCursor: cursor ? null : "p2" }; },
  async uploads(id) { if (id === "dead") throw new Error("gone"); return { items: [{ id: "u1", type: "video", title: "U1", url: "https://e/1" }] }; } };"""

private fun item(id: String) = """{ id: "$id", type: "video", title: "$id", url: "https://e/$id" }"""

private val A_BUNDLE = """globalThis.extension = { async search(q, cursor) {
  return cursor === "p2" ? { items: [${item("a3")}] } : { items: [${item("a0")}, ${item("a1")}, ${item("a2")}], nextCursor: "p2" }; } };"""
private val B_BUNDLE = """globalThis.extension = { async search(q, cursor) { return { items: [${item("b0")}] }; } };"""
private const val C_BUNDLE = """globalThis.extension = { async search(q, cursor) { throw new Error("down"); } };"""
private val VIDEO_BUNDLE = """globalThis.extension = { async search(q, cursor) { return { items: [${item("s")}, ${item("v")}] }; } };"""
private val MUSIC_BUNDLE = """globalThis.extension = { async search(q, cursor) {
  return { items: [{ id: "s", type: "music", title: "s", url: "https://m/s" }, { id: "m", type: "music", title: "m", url: "https://m/m" }] }; } };"""
private val DUP_BUNDLE = """globalThis.extension = { async search(q, cursor) { return { items: [${item("x")}, ${item("x")}] }; } };"""

private val SRC_BUNDLE = """globalThis.extension = {
  async search(q, cursor, src) { return { items: [{ id: "x", type: "video", title: q + "@" + src, url: "https://e/x" }, { id: src, type: "video", title: src, url: "https://e/" + src }], nextCursor: src === "live" ? "n" : null }; },
  async feed(cursor, section, src) { return { items: [{ id: "f", type: "video", title: "feed@" + src, url: "https://e/f" }] }; } };"""

class BrowseTest {
    private suspend fun library(vararg exts: Pair<String, String> = arrayOf("test.ext" to BUNDLE), idSpace: String? = null): Library {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        for ((id, bundle) in exts) {
            val mb = lenientJson.encodeToString(manifest().copy(id = id, idSpace = idSpace))
            l.db.extensions().upsertInstalled(
                InstalledExtension(id, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    @Test fun interleaveRoundRobin() {
        assertEquals(listOf(1, 10, 20, 2, 21, 3), interleave(listOf(listOf(1, 2, 3), listOf(10), emptyList(), listOf(20, 21))))
    }

    @Test fun newestFirstSortsByDateWithUndatedLast() {
        fun si(src: String, id: String, at: Long?) = SourcedItem(src, Item(id, if (src == "live") ContentType.LIVE else ContentType.VIDEO, id, "https://e/$id", publishedAtMillis = at))
        val lives = listOf(si("live", "l-old", 100), si("live", "l-new", 300))
        val videos = listOf(si("vid", "v-mid", 200), si("vid", "v-none", null), si("vid", "v-none2", null))
        val chart = listOf(si("chart", "c-none", null))
        assertEquals(listOf("l-new", "v-mid", "l-old", "c-none", "v-none", "v-none2"), newestFirst(listOf(lives, videos, chart)).map { it.item.id })
    }

    @Test fun searchAllMergesPagesAndFailures() = runBlocking<Unit> {
        val l = library("a.ext" to A_BUNDLE, "b.ext" to B_BUNDLE, "c.ext" to C_BUNDLE)
        val sources = listOf("a.ext", "b.ext", "c.ext")
        val page = l.browse.searchAll("q", sources)
        assertEquals(listOf("a0", "b0", "a1", "a2"), page.items.map { it.item.id })
        assertEquals(listOf("a.ext", "b.ext", "a.ext", "a.ext"), page.items.map { it.source })
        assertEquals(mapOf("a.ext" to "p2"), page.cursors)
        assertTrue("c.ext" in page.failed)

        val next = l.browse.searchAll("q", sources, page.cursors)
        assertEquals(listOf(SourcedItem("a.ext", next.items.single().item)), next.items)
        assertEquals("a3", next.items.single().item.id)
        assertEquals(emptyMap(), next.cursors)
        assertEquals(emptyMap(), next.failed)
    }

    @Test fun searchAllDeduplicates() = runBlocking<Unit> {
        val l = library("d.ext" to DUP_BUNDLE)
        assertEquals(listOf("x"), l.browse.searchAll("q", listOf("d.ext")).items.map { it.item.id })
    }

    @Test fun searchAllMergesSharedIdSpacePreferringMusic() = runBlocking<Unit> {
        val l = library("yt.ext" to VIDEO_BUNDLE, "ytm.ext" to MUSIC_BUNDLE, idSpace = "youtube")
        val page = l.browse.searchAll("q", listOf("yt.ext", "ytm.ext"))
        assertEquals(listOf("s" to "ytm.ext", "v" to "yt.ext", "m" to "ytm.ext"), page.items.map { it.item.id to it.source })
    }

    @Test fun searchAllKeepsSameIdFromSeparateIdSpaces() = runBlocking<Unit> {
        val l = library("yt.ext" to VIDEO_BUNDLE, "ytm.ext" to MUSIC_BUNDLE)
        assertEquals(listOf("s", "s", "v", "m"), l.browse.searchAll("q", listOf("yt.ext", "ytm.ext")).items.map { it.item.id })
    }

    @Test fun searchPagesAndMapsToPlayItem() = runBlocking<Unit> {
        val l = library()
        val page = l.browse.search("test.ext", "cats")
        assertEquals("p2", page.nextCursor)
        assertNull(l.browse.search("test.ext", "cats", page.nextCursor).nextCursor)
        val play = page.items.single().toPlayItem("test.ext")
        assertEquals(listOf("test.ext", "v-cats", "ch1", "Chan"), listOf(play.source, play.itemId, play.creatorId, play.creatorName))
        assertFailsWith<Exception> { l.browse.search("missing", "x") }
    }

    @Test fun subscribeFillsFeedAndKeepsExistingSettings() = runBlocking<Unit> {
        val l = library()
        l.subscriptions.subscribe("test.ext", CreatorRef("ch1", "Chan"), emptySet())
        assertEquals(listOf("u1"), l.db.feed().observe().first().map { it.itemId })
        assertNull(l.db.subscriptions().get("test.ext", "ch1")!!.lastError)

        l.db.subscriptions().setAlwaysArchive("test.ext", "ch1", 7)
        l.subscriptions.subscribe("test.ext", CreatorRef("ch1", "Renamed"), emptySet())
        assertEquals(7, l.db.subscriptions().get("test.ext", "ch1")!!.alwaysArchiveSinceMillis)

        l.subscriptions.subscribe("test.ext", CreatorRef("dead", "Dead"), emptySet())
        assertNotNull(l.db.subscriptions().get("test.ext", "dead")!!.lastError)
    }

    @Test fun searchAllCallsEachSourceWithItsId() = runBlocking<Unit> {
        val m = manifest().copy(id = "x", sources = listOf(SourceSpec("videos", "V"), SourceSpec("live", "L")))
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(m)
        l.db.extensions().upsertInstalled(InstalledExtension("x", "https://repo.test/index.json", "X", "1.0.0", mb, SRC_BUNDLE, keys.sign(mb.encodeToByteArray(), SRC_BUNDLE.encodeToByteArray())))
        val page = l.browse.searchAll("q", listOf("x#videos", "x#live"))
        // the shared id "x" shows once, under the first source
        assertEquals(listOf("q@videos" to "x#videos", "videos" to "x#videos", "live" to "x#live"), page.items.map { it.item.title to it.key })
        assertEquals(mapOf("x#live" to "n"), page.cursors)
        assertEquals(emptyList(), page.items.filter { it.sourceId == null })
        assertEquals(listOf("q@live", "live"), l.browse.searchAll("q", listOf("x#videos", "x#live"), page.cursors).items.map { it.item.title })
        assertEquals("feed@live", l.browse.sectionPage("x", "", sourceId = "live").items.single().title)
        assertEquals("live", page.items.last().item.toPlayItem("x", "live").sourceId)
        val failing = l.browse.searchAll("q", listOf("x#videos", "missing#a"))
        assertEquals(setOf("missing#a"), failing.failed.keys)
    }
}
