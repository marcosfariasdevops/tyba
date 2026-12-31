package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.unreadFormatOf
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val HARBOR = -1_001_234L - 1_000_000_000_000L
private const val PRESS = -1_005_678L - 1_000_000_000_000L

/** #1632: a picked channel is browsed, searched and opened as any other source. */
class TelegramSourcesTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-sources-${Random.nextLong().toULong()}"
    private val server = FakeTelegram().apply {
        channels = mapOf(
            TelegramChannel(HARBOR, "Harbor Clips") to TelegramChannelDetails(48_000, null, about = "Boats, mostly", handle = "harborclips"),
            TelegramChannel(PRESS, "Paper Press") to TelegramChannelDetails(null, null),
        )
    }
    private val graph = testGraph(telegramHost = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") })
    private val telegram: Telegram = graph.get()
    private val harbor = TelegramPick(HARBOR, "Harbor Clips")

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(vararg picks: TelegramPick = arrayOf(harbor), threads: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        withContext(threads) {
            withTimeout(30.seconds) {
                telegram.setKey(checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))))
                val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
                telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
                telegram.sendPhoneNumber("+5511999999999")
                telegram.checkCode(FAKE_TELEGRAM_CODE)
                signIn.await()
                picks.forEach { telegram.pick(it) }
                block()
            }
        }
    }

    private fun video(message: Long, caption: String = "", fileName: String = "") = TelegramMedia(HARBOR, message, TelegramMediaKind.VIDEO, caption, fileName, "video/mp4", durationSeconds = 90, publishedAtMillis = message * 1_000, hasPicture = true)
    private fun audio(message: Long, title: String = "", performer: String = "", fileName: String = "") = TelegramMedia(HARBOR, message, TelegramMediaKind.AUDIO, fileName = fileName, title = title, performer = performer)
    private fun file(message: Long, name: String, mimeType: String = "") = TelegramMedia(HARBOR, message, TelegramMediaKind.DOCUMENT, fileName = name, mimeType = mimeType)

    private suspend fun uploads(): List<Item> = graph.channels.uploads(TELEGRAM_SOURCE, HARBOR.toString()).items

    @Test fun eachPickedChannelIsASource() = signedIn(harbor.copy(audience = Audience.GENERAL), TelegramPick(PRESS, "Paper Press", TelegramContent.COMICS, Audience.ADULT)) {
        val sources = graph.get<BuiltInSourceRegistry>().sources.first()
        assertEquals(listOf("Harbor Clips" to Audience.GENERAL, "Paper Press" to Audience.ADULT), sources.map { it.name to it.audience })
        assertEquals(setOf(ContentType.COMIC), sources.last().types)
        assertEquals(listOf("newest", "video", "audio", "document"), graph.browse.sections(TELEGRAM_SOURCE, HARBOR.toString()).map { it.id })
        assertEquals(1, graph.browse.sections(TELEGRAM_SOURCE, PRESS.toString()).size)
        telegram.signOut()
        assertEquals(emptyList(), graph.get<BuiltInSourceRegistry>().sources.first())
    }

    /** #1769: what was saved from a channel is as sensitive after a sign-out as before it. */
    @Test fun aSignOutLeavesTheRatingOfTheChannels() = signedIn(harbor.copy(audience = Audience.ADULT)) {
        telegram.signOut()
        val gate = graph.gatekeeper.contentGate().first()
        assertEquals(Audience.ADULT, gate.creatorAudience(TELEGRAM_SOURCE, HARBOR.toString()))
        assertEquals(ContentRating.EROTICA, gate.effective(TELEGRAM_SOURCE, null))
    }

    @Test fun everyKindOfFileOpensAsWhatItIs() = signedIn {
        server.media = listOf(
            video(20), audio(19), file(18, "Tide.MKV"), file(17, "waves.flac"), file(16, "log.m4b"), file(15, "log.epub"), file(14, "log.cbz"),
            file(13, "log.zip"), file(12, "log.pdf", "application/pdf"), file(11, "", "video/x-matroska"),
        )
        val items = uploads()
        assertEquals(
            listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.VIDEO, ContentType.MUSIC, ContentType.AUDIOBOOK, ContentType.BOOK, ContentType.COMIC, null, null, ContentType.VIDEO),
            items.map { item -> item.type.takeIf { item.unavailable == null } },
        )
    }

    @Test fun aComicOrAPageFormatTheAppDoesNotReadSaysWhich() = signedIn {
        server.media = listOf(file(9, "log.CBR"), file(8, "log.cb7"), file(7, "log", "application/pdf"), file(6, "log.rar"), file(5, "log", "application/vnd.comicbook+zip"))
        val items = uploads()
        assertEquals(listOf("CBR", "CB7", "PDF", null, null), items.map { item -> item.unavailable?.let(::unreadFormatOf) })
        assertEquals("", items[3].unavailable)
        assertEquals(ContentType.COMIC to null, items[4].let { it.type to it.unavailable })
    }

    @Test fun whatThePersonSaidTheChannelHoldsDecidesUnclearFiles() = signedIn(harbor.copy(content = TelegramContent.COMICS)) {
        server.media = listOf(file(2, "log.zip"), video(1))
        assertEquals(listOf(ContentType.COMIC, ContentType.VIDEO), uploads().map { it.type })
        telegram.pick(harbor.copy(content = TelegramContent.AUDIOBOOK))
        server.media = listOf(audio(3))
        assertEquals(ContentType.AUDIOBOOK, graph.browse.search(TELEGRAM_SOURCE, "", sourceId = HARBOR.toString()).items.single().type)
    }

    @Test fun aTitleComesFromTheCaptionThenTheFile() = signedIn {
        server.media = listOf(
            video(9, caption = "\n🌊\n  Low tide at dawn \nmore words"),
            video(8, fileName = "tide.mp4"),
            video(7),
            audio(6, "Fog", "The Bells", "a.mp3"),
            audio(5, "Fog"),
            audio(4, fileName = "a.mp3"),
            video(3, caption = "x".repeat(500)),
        )
        val titles = uploads().map { it.title }
        assertEquals(listOf("Low tide at dawn", "tide.mp4", "Harbor Clips #7", "The Bells - Fog", "Fog", "a.mp3"), titles.dropLast(1))
        assertTrue(titles.last().length < 130)
    }

    @Test fun anItemHasItsLinkItsPictureAndItsDate() = signedIn {
        server.media = listOf(video(7), audio(6))
        val (first, second) = uploads()
        assertEquals("$HARBOR:7", first.id)
        assertEquals("https://t.me/c/1001234/7", first.url)
        assertEquals(90, first.durationSeconds)
        assertEquals(7_000, first.publishedAtMillis)
        assertEquals(server.picture, telegram.picture(assertNotNull(first.thumbnail)))
        assertNull(second.thumbnail)
        assertNull(telegram.picture("https://example.org/a.png"))
    }

    @Test fun pagesGoOnPastTheKindsThatEnd() = signedIn {
        server.media = (1L..70L).map { if (it % 10 == 0L) audio(it) else video(it) }
        val source = HARBOR.toString()
        val found = mutableListOf<Long>()
        var cursor: String? = null
        do {
            val page = graph.channels.uploads(TELEGRAM_SOURCE, source, cursor)
            found += page.items.map { it.id.substringAfter(':').toLong() }
            cursor = page.nextCursor
        } while (cursor != null)
        assertEquals((70L downTo 1L).toList(), found)
    }

    @Test fun aChannelIsSearchedAndListedByKind() = signedIn {
        server.media = listOf(video(3, caption = "Low tide"), video(2, caption = "High tide"), audio(1, title = "Low tide"))
        val source = HARBOR.toString()
        assertEquals(listOf("Low tide", "Low tide"), graph.browse.search(TELEGRAM_SOURCE, "Low", sourceId = source).items.map { it.title })
        assertEquals(listOf("$HARBOR:1"), graph.browse.sectionPage(TELEGRAM_SOURCE, "audio", sourceId = source).items.map { it.id })
    }

    @Test fun theChannelPageSaysWhatTheChannelSays() = signedIn {
        val page = graph.channels.info(TELEGRAM_SOURCE, HARBOR.toString())
        assertNull(page.error)
        assertEquals("Harbor Clips", page.name)
        assertEquals("Boats, mostly", page.description)
    }

    @Test fun aChannelPageWithNoAnswerFailsInsteadOfWaitingForever() = signedIn {
        server.answers = false
        val short = Telegram(graph.prefs, graph.network, graph.scope, graph.get(IoDispatcher), TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") }, null, answerWait = 50.milliseconds)
        assertEquals(TelegramRefusal.NoAnswer, assertFailsWith<TelegramException> { TelegramSources(short, null, graph.scope, graph.get(IoDispatcher), graph.clock).open(null).creator(HARBOR.toString()) }.refusal)
    }

    @Test fun nothingAChannelListsIsStoredForLaterOrForAnotherDevice() = signedIn(harbor, TelegramPick(PRESS, "Paper Press")) {
        server.media = listOf(video(1, caption = "Low tide"))
        val id = HARBOR.toString()
        assertEquals("Boats, mostly", graph.channels.info(TELEGRAM_SOURCE, id).description)
        assertEquals("Low tide", graph.channels.tab(TELEGRAM_SOURCE, id, CreatorTab.VIDEOS, null).items.single().title)
        assertNull(graph.channels.cachedInfo(TELEGRAM_SOURCE, id))
        assertNull(graph.channels.cachedTab(TELEGRAM_SOURCE, id, CreatorTab.VIDEOS))
        telegram.unpick(HARBOR)
        assertEquals(SourceErrorKind.NOT_CHOSEN, graph.channels.info(TELEGRAM_SOURCE, id).lacks)
    }

    @Test fun theAudienceAndTelegramsOwnMarkRateEveryItem() = signedIn(harbor.copy(audience = Audience.GENERAL)) {
        graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        server.media = listOf(video(2), video(1).copy(sensitive = true))
        assertEquals(listOf(ContentRating.SAFE, ContentRating.EROTICA), uploads().map { it.contentRating })
        telegram.pick(harbor.copy(audience = Audience.ADULT))
        assertEquals(ContentRating.EROTICA, graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.detail("$HARBOR:2") }.item.contentRating)
    }

    @Test fun whatIsGoneSaysSo() = signedIn {
        server.media = listOf(video(1, caption = "Low tide\nand the rest"))
        assertEquals("Low tide\nand the rest", graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.detail("$HARBOR:1") }.description)
        assertFailsWith<TelegramGoneException> { graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.detail("$HARBOR:2") } }
        assertFailsWith<TelegramGoneException> { graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.detail("$PRESS:1") } }
        assertFailsWith<TelegramGoneException> { graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.detail("nonsense") } }
        server.gone = setOf(HARBOR)
        assertFailsWith<TelegramGoneException> { graph.sourceCalls.callSource(TELEGRAM_SOURCE) { it.uploads(HARBOR.toString()) } }
    }
}
