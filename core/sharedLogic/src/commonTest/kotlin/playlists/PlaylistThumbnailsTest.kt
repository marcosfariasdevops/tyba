package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val REPO = "https://repo.test/index.json"
private const val OK = """globalThis.extension = { async playlist(pid, cursor) { return { items: [1,2,3,4].map(n => ({ id: "i" + n, type: "video", title: "T", url: "https://e/" + n, thumbnail: "t" + n })) }; } };"""
private const val BAD = """globalThis.extension = { async playlist(pid, cursor) { throw new Error("boom"); } };"""

class PlaylistThumbnailsTest {
    private suspend fun graph(): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        for ((id, code) in listOf("ok.ext" to OK, "bad.ext" to BAD)) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
        }
        return l
    }

    private fun ref(vararg t: String) = PlaylistRef("p", "P", "https://e/p", thumbnails = t.toList())

    @Test fun refThumbnailsWinWithoutACall() = runBlocking<Unit> {
        assertEquals(listOf("a", "b", "c"), graph().playlistRepository.playlistThumbnails("missing", ref("a", "b", "c")))
    }

    @Test fun fetchesOnceAndCaches() = runBlocking<Unit> {
        val l = graph()
        assertNull(l.playlistRepository.thumbnailCache.peek("ok.ext", "p"))
        assertEquals(listOf("t1", "t2", "t3"), l.playlistRepository.playlistThumbnails("ok.ext", ref()))
        assertEquals(listOf("t1", "t2", "t3"), l.playlistRepository.thumbnailCache.peek("ok.ext", "p"))
        l.db.extensions().deleteInstalled("ok.ext")
        assertEquals(listOf("t1", "t2", "t3"), l.playlistRepository.playlistThumbnails("ok.ext", ref()))
    }

    @Test fun failureCachesEmpty() = runBlocking<Unit> {
        val l = graph()
        assertEquals(emptyList(), l.playlistRepository.playlistThumbnails("bad.ext", ref()))
        assertEquals(emptyList(), l.playlistRepository.thumbnailCache.peek("bad.ext", "p"))
    }

    @Test fun jsonDefault() {
        assertEquals(emptyList(), lenientJson.decodeFromString<PlaylistRef>("""{"id":"a","title":"A","url":"u"}""").thumbnails)
        assertEquals(listOf("x"), lenientJson.decodeFromString<PlaylistRef>("""{"id":"a","title":"A","url":"u","thumbnails":["x"]}""").thumbnails)
    }
}
