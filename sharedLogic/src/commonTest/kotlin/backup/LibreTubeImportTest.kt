package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val A = "aaaaaaaaaaa"
private const val B = "bbbbbbbbbbb"
private const val C = "ccccccccccc"

private fun watch(id: String) = "https://www.youtube.com/watch?v=$id"

/** What the LibreTube format reads. The files are made up after the shape its users published. */
class LibreTubeImportTest {
    private fun read(text: String): Pair<ForeignApp, ForeignLibrary> = checkNotNull(readForeignFile("download.bin", text.encodeToByteArray())) { "no format knows it" }

    private val history = """"watchHistory":[
        {"videoId":"$A","title":"First","uploadDate":"2024-01-09","uploader":"One","uploaderUrl":"/channel/UC1","uploaderAvatar":"https://yt3.ggpht.com/one","thumbnailUrl":"https://i.ytimg.com/vi/$A/hq.jpg","duration":120},
        {"videoId":"$B","title":"Second","uploader":"Two","uploaderUrl":"UC2","thumbnailUrl":"https://proxy.test/vi/$B/hq.jpg?host=i.ytimg.com","duration":-1},
        {"title":"No id"}]"""

    private val backup = """{$history,
        "watchPositions":[{"videoId":"$A","position":45000},{"videoId":"$C","position":1000},{"videoId":"$B","position":0},{"position":7}],
        "searchHistory":[{"query":"cats"}],
        "localSubscriptions":[{"channelId":"UC1"},{"channelId":"UC3","name":"Three","avatar":"https://yt3.ggpht.com/three"},{"channelId":""}],
        "playlistBookmarks":[{"playlistId":"PL1","playlistName":"Theirs","uploader":"One","videos":5},{"playlistName":"No id"}],
        "localPlaylists":[
            {"playlist":{"id":1,"name":"Mine","thumbnailUrl":""},"videos":[{"id":1,"playlistId":1,"videoId":"$C","title":"Third","uploader":"One","uploaderUrl":"/channel/UC1","duration":60},{"title":"No id"}]},
            {"playlist":{"id":2,"name":"Empty"},"videos":[]}],
        "groups":[{"name":"Music","channels":["UC1","UC4"],"index":0},{"name":"","channels":["UC1"]}],
        "preferences":[{"key":"theme","value":"A"}]}"""

    @Test fun aBackupGivesAllItHolds() {
        val (app, library) = read(backup)
        assertEquals(ForeignApp.LIBRETUBE, app)
        assertEquals(listOf("UC1" to "One", "UC3" to "Three", "UC4" to "UC4"), library.subscriptions.map { (it.link.identity as SubKey).creatorId to it.name })
        assertEquals("https://yt3.ggpht.com/three", library.subscriptions[1].avatar)
        assertEquals(listOf("Music" to listOf<Any>(SubKey(YOUTUBE_SOURCE, "UC1"), SubKey(YOUTUBE_SOURCE, "UC4"))), library.groups.map { g -> g.name to g.members.map { it.identity } })
        val mine = library.playlists.single()
        assertEquals("Mine" to listOf(watch(C)), mine.name to mine.items.map { it.item.link.url })
        assertEquals(listOf("Theirs" to "https://www.youtube.com/playlist?list=PL1"), library.bookmarks.map { it.name to it.link.url })
        assertEquals(6, library.unreadable, "a video, a place, a channel, a bookmark and a playlist item without an id, and a group without a name")
    }

    @Test fun theHistoryIsInTheOrderOfTheFileAndHasNoTimes() {
        val library = read("{$history}").second
        assertEquals(listOf(watch(B), watch(A)), library.history.map { it.item.link.url }, "the last one opened is at the end of the file")
        assertTrue(library.history.all { it.atMillis == null })
        val first = library.history[1].item
        assertEquals(listOf<Any?>("First", 120L, "One", SubKey(YOUTUBE_SOURCE, "UC1"), "https://i.ytimg.com/vi/$A/hq.jpg"), listOf(first.title, first.durationSeconds, first.creator?.name, first.creator?.link?.identity, first.thumbnail))
        val second = library.history[0].item
        assertEquals(SubKey(YOUTUBE_SOURCE, "UC2"), second.creator?.link?.identity)
        assertNull(second.thumbnail, "a picture through a proxy is gone with the proxy")
        assertNull(second.durationSeconds)
    }

    @Test fun aPlaceTakesItsTitleAndLengthFromTheRestOfTheFile() {
        val places = read(backup).second.progress
        assertEquals(
            listOf(listOf<Any?>("First", 45_000L, 120_000L, null), listOf("Third", 1000L, 60_000L, null)),
            places.map { listOf(it.item.title, it.positionMillis, it.durationMillis, it.atMillis) },
        )
        val alone = read("""{"watchPositions":[{"videoId":"$A","position":45000}]}""").second.progress.single()
        assertEquals(watch(A), alone.item.title)
    }

    @Test fun aBackupOfOnlySomeKindsIsRead() {
        val groups = read("""{"watchHistory":null,"channelGroups":[{"name":"Music","channels":["UC1"]}]}""")
        assertEquals(ForeignApp.LIBRETUBE to listOf("UC1"), groups.first to groups.second.subscriptions.map { it.name })
        val old = read("""{"customInstances":[],"subscriptions":[{"url":"https://www.youtube.com/channel/UC1","name":"One"}]}""")
        assertEquals(ForeignApp.LIBRETUBE to listOf("One"), old.first to old.second.subscriptions.map { it.name })
    }

    @Test fun anEmptyListDoesNotHideTheOneUnderItsOtherName() {
        val filled = """"subscriptions":[{"url":"https://www.youtube.com/channel/UC1","name":"One"}],"channelGroups":[{"name":"Music","channels":["UC1"]}]"""
        for (empty in listOf("null", "[]")) {
            val library = read("""{"localSubscriptions":$empty,"groups":$empty,$filled}""").second
            assertEquals(listOf("One") to listOf("Music"), library.subscriptions.map { it.name } to library.groups.map { it.name }, empty)
        }
    }

    @Test fun theSubscriptionsOnlyExportIsRead() {
        val library = read("""{"app_version":"","app_version_int":0,"subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UC1","name":"One"}]}""").second
        assertEquals(listOf<Any>(SubKey(YOUTUBE_SOURCE, "UC1")), library.subscriptions.map { it.link.identity })
    }

    @Test fun aDamagedBackupIsRefused() {
        assertFailsWith<IllegalArgumentException> { read("""{"watchHistory":[{"videoId":"$A",""") }
    }
}
