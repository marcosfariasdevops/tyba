package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesUnsupported
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val HARBOR = -1_001_234L - 1_000_000_000_000L

/** #1649: a channel's pictures, videos, sounds and files as one list, its albums whole. */
class TelegramChannelMediaTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-media-${Random.nextLong().toULong()}"
    private val server = FakeTelegram().apply { channels = mapOf(TelegramChannel(HARBOR, "Harbor Clips") to TelegramChannelDetails(48_000, null)) }
    private val graph = testGraph(telegramHost = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") })
    private val telegram: Telegram = graph.get()
    private val media: MediaSource = checkNotNull(graph.sourceCalls.media(TELEGRAM_SOURCE))
    private val harbor = TelegramPick(HARBOR, "Harbor Clips")

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(pick: TelegramPick = harbor, threads: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        withContext(threads) {
            withTimeout(30.seconds) {
                telegram.setKey(checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))))
                val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
                telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
                telegram.sendPhoneNumber("+5511999999999")
                telegram.checkCode(FAKE_TELEGRAM_CODE)
                signIn.await()
                telegram.pick(pick)
                block()
            }
        }
    }

    private fun sent(message: Long, kind: TelegramMediaKind, album: Long? = null, caption: String = "", fileName: String = "") = TelegramMedia(HARBOR, message, kind, caption, fileName, publishedAtMillis = message * 1_000, hasPicture = true, album = album)
    private fun picture(message: Long, album: Long? = null, caption: String = "") = sent(message, TelegramMediaKind.PICTURE, album, caption)
    private fun video(message: Long, album: Long? = null, caption: String = "") = sent(message, TelegramMediaKind.VIDEO, album, caption).copy(durationSeconds = 24)

    private suspend fun page(filter: MediaFilter = MediaFilter.ALL, oldestFirst: Boolean = false, cursor: String? = null) = media.page(HARBOR.toString(), filter, oldestFirst, cursor)

    private suspend fun everything(filter: MediaFilter = MediaFilter.ALL, oldestFirst: Boolean = false): List<MediaPost> {
        val found = mutableListOf<MediaPost>()
        var cursor: String? = null
        do {
            val page = page(filter, oldestFirst, cursor)
            found += page.posts
            cursor = page.nextCursor
        } while (cursor != null)
        return found
    }

    private fun MediaPost.messages() = pieces.map { it.id.substringAfter(':').toLong() }

    @Test fun everyKindIsInOneListByDate() = signedIn {
        server.media = listOf(sent(1, TelegramMediaKind.DOCUMENT, fileName = "tides.epub"), picture(4), video(3), sent(2, TelegramMediaKind.AUDIO, fileName = "bells.mp3"))
        assertEquals(listOf(MediaKind.PICTURE, MediaKind.VIDEO, MediaKind.AUDIO, MediaKind.FILE), page().posts.map { it.pieces.single().kind })
        assertEquals(listOf(1_000L, 2_000L, 3_000L, 4_000L), page(oldestFirst = true).posts.map { it.publishedAtMillis })
        val shown = MediaFilter.entries.associateWith { filter -> page(filter).posts.map { it.messages().single() } }
        assertEquals(mapOf(MediaFilter.ALL to listOf(4L, 3L, 2L, 1L), MediaFilter.PICTURES to listOf(4L), MediaFilter.VIDEOS to listOf(3L), MediaFilter.AUDIO to listOf(2L), MediaFilter.FILES to listOf(1L)), shown)
    }

    @Test fun onlyWhatThePlayersAndReadersOpenHasAnItem() = signedIn {
        server.media = listOf(picture(4), video(3), sent(2, TelegramMediaKind.DOCUMENT, fileName = "tides.epub"), sent(1, TelegramMediaKind.DOCUMENT, fileName = "tides.pdf"))
        val pieces = page().posts.map { it.pieces.single() }
        assertEquals(listOf(null, ContentType.VIDEO, ContentType.BOOK, null), pieces.map { it.item?.type })
        assertEquals("tides.pdf", pieces.last().title)
        assertEquals(24, pieces[1].durationSeconds)
        assertNull(pieces[1].picture)
    }

    @Test fun anAlbumIsOnePostWithItsPiecesInOrder() = signedIn {
        server.media = listOf(picture(5), video(4, album = 9), picture(3, album = 9, caption = "Friday boats"), picture(2, album = 9), picture(1))
        val posts = page().posts
        assertEquals(listOf(listOf(5L), listOf(2L, 3L, 4L), listOf(1L)), posts.map { it.messages() })
        assertEquals("Friday boats", posts[1].text)
        assertEquals("", posts[0].text)
        assertEquals("https://t.me/c/1001234/2", posts[1].url)
        assertNull(posts[1].chapter)
        assertEquals(listOf(listOf(4L)), page(MediaFilter.VIDEOS).posts.map { it.messages() })
    }

    @Test fun anAlbumIsNeverSplitBetweenTwoPages() = signedIn {
        // why: albums of seven do not end where a page does, whatever its size is
        server.media = (1L..210L).map { if (it % 3 == 0L) video(it, album = 1 + (it - 1) / 7) else picture(it, album = 1 + (it - 1) / 7) }
        val albums = (0L..29L).map { a -> (a * 7 + 1..a * 7 + 7).toList() }
        assertEquals(albums.reversed(), everything().map { it.messages() })
        assertEquals(albums, everything(oldestFirst = true).map { it.messages() })
        assertTrue(page().posts.size < albums.size)
    }

    @Test fun aPictureOpensWholeAndItsTileIsTheSmallOne() = signedIn {
        server.media = listOf(picture(1))
        val piece = page().posts.single().pieces.single()
        assertEquals(server.picture, telegram.picture(assertNotNull(piece.thumbnail)))
        assertEquals(server.wholePicture, telegram.picture(assertNotNull(piece.picture)))
        server.media = emptyList()
        assertNull(telegram.picture(assertNotNull(piece.picture)))
        assertEquals(emptyList(), page().posts)
    }

    @Test fun picturesCountByTheChannelsAudienceAndTelegramsMark() = signedIn(harbor.copy(audience = Audience.GENERAL)) {
        server.media = listOf(picture(2).copy(sensitive = true), picture(1))
        assertEquals(listOf(ContentRating.EROTICA, ContentRating.SAFE), page().posts.map { it.pieces.single().contentRating })
    }

    @Test fun thePageOpensOnTheMediaOfAChannelNobodySaidWhatItHolds() = signedIn {
        assertEquals(MediaPlace.FIRST, graph.channels.info(TELEGRAM_SOURCE, HARBOR.toString()).media)
        telegram.pick(harbor.copy(content = TelegramContent.VIDEO))
        assertEquals(MediaPlace.TAB, graph.channels.info(TELEGRAM_SOURCE, HARBOR.toString()).media)
        telegram.unpick(HARBOR)
        assertNull(media.place(HARBOR.toString()))
        assertFailsWith<TelegramNotChosenException> { page() }
    }

    @Test fun anAlbumIsAChapterInAChannelOfComics() = signedIn(harbor.copy(content = TelegramContent.COMICS)) {
        server.media = listOf(picture(5), picture(4, album = 9), picture(3, album = 9, caption = "Chapter 2"), video(2, album = 8), picture(1, album = 8))
        val id = "$HARBOR:3"
        assertEquals(listOf(null, id, null), page().posts.map { it.chapter?.id })
        val uploads = graph.channels.uploads(TELEGRAM_SOURCE, HARBOR.toString()).items
        assertEquals(listOf(id to ContentType.COMIC, "$HARBOR:2" to ContentType.VIDEO), uploads.map { it.id to it.type })
        assertEquals("Chapter 2", uploads.first().title)
        graph.sourceCalls.callSource(TELEGRAM_SOURCE) { source ->
            assertTrue(source.hasPages())
            assertEquals("Chapter 2", source.detail(id).item.title)
            val pages = source.pages(id).images.map { it.url }
            assertEquals(2, pages.size)
            assertEquals(server.wholePicture, graph.sourceCalls.picture(TELEGRAM_SOURCE, pages.first()))
            assertFailsWith<PagesUnsupported> { source.pages("$HARBOR:2") }
        }
        assertNull(graph.sourceCalls.picture(TELEGRAM_SOURCE, "https://example.org/a.png"))
    }

    @Test fun aChapterIsAsSensitiveAsAnyOfItsPages() = signedIn(harbor.copy(content = TelegramContent.COMICS, audience = Audience.GENERAL)) {
        graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        server.media = listOf(picture(2, album = 9).copy(sensitive = true), picture(1, album = 9))
        assertEquals(ContentRating.EROTICA, page().posts.single().chapter?.contentRating)
        assertEquals(ContentRating.EROTICA, graph.channels.uploads(TELEGRAM_SOURCE, HARBOR.toString()).items.single().contentRating)
    }

    @Test fun aSearchFindsAChapterByTheTextOfOneOfItsPages() = signedIn(harbor.copy(content = TelegramContent.COMICS)) {
        server.media = listOf(picture(5, album = 9), picture(4, album = 9, caption = "Chapter 2"), picture(3, album = 9), picture(2), video(1, caption = "Chapter 2 read aloud"))
        val found = graph.browse.search(TELEGRAM_SOURCE, "Chapter 2", sourceId = HARBOR.toString()).items
        assertEquals(listOf("$HARBOR:3" to "Chapter 2", "$HARBOR:1" to "Chapter 2 read aloud"), found.map { it.id to it.title })
    }

    @Test fun onlyThePicturesOfAnAlbumArePagesOfItsChapter() = signedIn(harbor.copy(content = TelegramContent.COMICS)) {
        server.media = listOf(picture(3, album = 9), video(2, album = 9), picture(1, album = 9))
        val id = "$HARBOR:1"
        assertEquals(listOf(id, id), listOf(MediaFilter.ALL, MediaFilter.PICTURES).map { page(it).posts.single().chapter?.id })
        assertNull(page(MediaFilter.VIDEOS).posts.single().chapter)
        assertEquals(listOf(id, "$HARBOR:2"), graph.channels.uploads(TELEGRAM_SOURCE, HARBOR.toString()).items.map { it.id })
        assertEquals(2, graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.pages(id) }.images.size)
    }

    @Test fun picturesAreNoUploadsOfAnyOtherChannel() = signedIn {
        server.media = listOf(picture(3), picture(2, album = 9), video(1, album = 9))
        assertEquals(listOf("$HARBOR:1"), graph.channels.uploads(TELEGRAM_SOURCE, HARBOR.toString()).items.map { it.id })
    }
}
