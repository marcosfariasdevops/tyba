package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.CreatorWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.concurrent.Volatile
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val PIER = -1_001_234L - 1_000_000_000_000L
private const val TAPES = "$PIER:video:the-tidewatch-tapes"

/** #1637: the episodes and chapters of a channel are works as any other source's. */
class TelegramWorksTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-works-${Random.nextLong().toULong()}"
    private val server = FakeTelegram().apply { channels = mapOf(TelegramChannel(PIER, "Pier Nine") to TelegramChannelDetails(48_000, null)) }

    @Volatile private var now = 1_000_000L
    private val graph = testGraph(clock = { now }, telegramHost = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") })
    private val telegram: Telegram = graph.get()
    private val source: WorkSource = checkNotNull(graph.sourceCalls.works(TELEGRAM_SOURCE))
    private val pier = TelegramPick(PIER, "Pier Nine")

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun signedIn(threads: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> Unit): TestResult = runTest {
        withContext(threads) {
            withTimeout(30.seconds) {
                telegram.setKey(checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))))
                val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
                telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
                telegram.sendPhoneNumber("+5511999999999")
                telegram.checkCode(FAKE_TELEGRAM_CODE)
                signIn.await()
                telegram.pick(pier)
                block()
            }
        }
    }

    private fun video(message: Long, name: String, caption: String = "", height: Int? = null) = TelegramMedia(PIER, message, TelegramMediaKind.VIDEO, caption, name, "video/mp4", publishedAtMillis = message * 1_000, hasPicture = true, files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, 100, height)))

    private fun tapes(message: Long, season: Int, episode: Int, height: Int? = null) = video(message, "The.Tidewatch.Tapes.S0${season}E0$episode.mkv", height = height)

    private suspend fun series(id: String = TAPES): Series = graph.seriesRepository.info(TELEGRAM_SOURCE, id).let { info ->
        assertNull(info.error)
        info.series
    }

    private suspend fun section(id: String, seriesId: String = TAPES) = graph.seriesRepository.sectionEntries(TELEGRAM_SOURCE, seriesId, id).items

    private suspend fun works(until: (CreatorWorks) -> Boolean = { true }): CreatorWorks = source.works(PIER.toString()).filterNotNull().first(until)

    @Test fun episodesAreASeriesWithItsSeasonsInOrder() = signedIn {
        server.media = listOf(tapes(9, 2, 2), tapes(8, 2, 1), video(7, "First light.mp4"), tapes(6, 1, 1), tapes(5, 1, 2), video(4, "x.mp4", "Harbor Kitchen\nEpisode 3"))
        val series = series()
        assertEquals("The Tidewatch Tapes" to ContentType.VIDEO, series.title to series.type)
        assertEquals(listOf(1 to 2, 2 to 2), series.sections.map { it.number to it.entryCount })
        assertEquals("Pier Nine", series.creator?.name)
        assertEquals(listOf("$PIER:6", "$PIER:5"), section("1").map { it.id })
        val uploads = graph.channels.uploads(TELEGRAM_SOURCE, PIER.toString()).items
        assertEquals(listOf(TAPES, TAPES, null, TAPES, TAPES, "$PIER:video:harbor-kitchen"), uploads.map { it.entry?.seriesId }, "the list by date has every one of them")
    }

    @Test fun theVersionsOfAnEpisodeAreOneEntry() = signedIn {
        server.media = listOf(tapes(9, 1, 2, 720), tapes(8, 1, 1, 1080), tapes(7, 1, 1, 480))
        assertEquals(2, series().sections.single().entryCount)
        val entries = section("1").byEntry(emptyList())
        assertEquals(listOf(listOf("1080p", "480p"), listOf("720p")), entries.map { e -> e.translations.map { it.group } })
    }

    @Test fun namesThatSayNoTitleBelongToTheChannel() = signedIn {
        server.media = listOf(video(3, "", "Episode 2"), video(2, "S01E01.mp4"))
        val series = series("$PIER:video:pier-nine")
        assertEquals("Pier Nine" to 2, series.title to series.sections.single().entryCount)
    }

    @Test fun chaptersOfAComicAreGroupedByTheirVolumes() = signedIn {
        fun chapter(message: Long, name: String) = TelegramMedia(PIER, message, TelegramMediaKind.DOCUMENT, fileName = name)
        server.media = listOf(chapter(4, "Salt on the Stairs Vol. 2 Ch. 3.cbz"), chapter(3, "Salt on the Stairs Vol. 1 Ch. 2.cbz"), chapter(2, "Salt on the Stairs Vol. 1 Ch. 1.cbz"), chapter(1, "The Lamp Keeper.cbz"))
        val id = "$PIER:comic:salt-on-the-stairs"
        val series = series(id)
        assertEquals(ContentType.COMIC, series.type)
        assertEquals(listOf(1 to 2, 2 to 1), series.sections.map { it.number to it.entryCount })
        assertEquals(listOf(1.0, 2.0), section("1", id).map { it.entry?.number })
    }

    @Test fun chaptersOfOneNumberInTwoVolumesAndAWholeVolumeAreEntriesOfTheirOwn() = signedIn {
        fun file(message: Long, name: String) = TelegramMedia(PIER, message, TelegramMediaKind.DOCUMENT, fileName = name)
        server.media = listOf(file(4, "Salt on the Stairs v2 001 (2024).cbz"), file(3, "Salt on the Stairs v1 001 (2023).cbz"), file(2, "Salt on the Stairs v1.cbz"), file(1, "Salt on the Stairs Chapter 1.cbz"))
        assertEquals(listOf(null to 1, null to 1, 1 to 1, 2 to 1), series("$PIER:comic:salt-on-the-stairs").sections.map { it.number to it.entryCount })
    }

    @Test fun newChaptersOfAFollowedComicAreFoundBesideLooseOnesAndWholeVolumes() = signedIn {
        val id = "$PIER:comic:salt-on-the-stairs"
        fun file(message: Long, name: String) = TelegramMedia(PIER, message, TelegramMediaKind.DOCUMENT, fileName = "Salt on the Stairs $name.cbz")
        val old = listOf(file(1, "Volume 1"), file(2, "Chapter 9"))
        suspend fun newest(vararg more: TelegramMedia): String {
            server.media = old + more
            now += 61_000
            return section(series(id).sections.last().id, id).last().id
        }
        assertEquals("$PIER:2", newest())
        assertEquals("$PIER:4", newest(file(3, "v2 010"), file(4, "v2 011")))
        assertEquals("$PIER:5", newest(file(3, "v2 010"), file(4, "v2 011"), file(5, "Chapter 12")))
    }

    @Test fun continueGoesOnWithTheNextEpisode() = signedIn {
        server.media = listOf(tapes(9, 2, 1), tapes(8, 1, 2), tapes(7, 1, 1))
        graph.history.markWatched(section("1").first().toPlayItem(TELEGRAM_SOURCE))
        assertEquals("$PIER:8", graph.seriesRepository.entryToContinue(TELEGRAM_SOURCE, TAPES)?.itemId)
        now += 1_000
        graph.history.markWatched(section("1").last().toPlayItem(TELEGRAM_SOURCE))
        assertEquals("$PIER:9", graph.seriesRepository.entryToContinue(TELEGRAM_SOURCE, TAPES)?.itemId, "the next season follows")
        assertEquals(setOf("1"), graph.seriesRepository.sectionReads(TELEGRAM_SOURCE, TAPES).first { it.isNotEmpty() }.keys)
    }

    @Test fun aSeriesIsFollowedAndSavedAsAnyOther() = signedIn {
        server.media = listOf(tapes(9, 1, 2), tapes(8, 1, 1))
        val series = series()
        graph.seriesRepository.followSeries(TELEGRAM_SOURCE, series, emptySet())
        graph.tracking.save(graph.tracking.newWork(TELEGRAM_SOURCE, series))
        assertTrue(graph.seriesRepository.info(TELEGRAM_SOURCE, TAPES).followed)
        assertEquals(emptyMap(), graph.feed.failureCauses.first(), "its channel is chosen")
        assertEquals("The Tidewatch Tapes", assertNotNull(graph.tracking.work(TELEGRAM_SOURCE, TAPES).first { it != null }).title)
    }

    @Test fun olderMessagesAreReadWhenAskedAndAgainInTheNextRun() = signedIn {
        server.media = (1L..2_500L).map { if (it == 700L) tapes(it, 1, 1) else video(it, "Clip.mp4") } + tapes(2_600, 1, 2)
        source.read(PIER.toString())
        val first = works { it.readBackToMillis != null }
        assertEquals(listOf(1), first.works.single().sections.map { it.entryCount })
        assertTrue(!first.complete)
        source.read(PIER.toString(), further = true)
        assertEquals(listOf(2), works().works.single().sections.map { it.entryCount })
        val again = TelegramWorks(telegram, graph.ioDispatcher) { now }
        again.read(PIER.toString())
        assertEquals(2, again.series(TAPES).sections.single().entryCount, "as far as the person had it read")
        source.read(PIER.toString(), further = true)
        assertTrue(works().complete)
    }

    @Test fun aReadingThatWasCutShortGoesOnToWhereItWasGoing() = signedIn {
        server.media = (1L..2_500L).map { if (it == 700L) tapes(it, 1, 1) else video(it, "Clip.mp4") } + tapes(2_600, 1, 2)
        source.read(PIER.toString())
        source.read(PIER.toString(), further = true)
        val deepest = assertNotNull(telegram.picks.first().single().readTo)
        for (further in listOf(false, true)) {
            val again = TelegramWorks(telegram, graph.ioDispatcher) { now }
            server.listsLeft = 5
            assertFailsWith<TelegramException> { again.read(PIER.toString()) }
            assertTrue(assertNotNull(again.works(PIER.toString()).first()).readBackToMillis != null, "what came before the failure stays")
            server.listsLeft = null
            again.read(PIER.toString(), further)
            assertEquals(2, again.series(TAPES).sections.single().entryCount)
            assertTrue(assertNotNull(telegram.picks.first().single().readTo) <= deepest)
        }
    }

    @Test fun olderMessagesWhoseReadingWasCutShortAreReadAgainInTheNextRun() = signedIn {
        server.media = (1L..2_500L).map { if (it == 700L) tapes(it, 1, 1) else video(it, "Clip.mp4") } + tapes(2_600, 1, 2)
        source.read(PIER.toString())
        server.listsLeft = 5
        assertFailsWith<TelegramException> { source.read(PIER.toString(), further = true) }
        server.listsLeft = null
        source.read(PIER.toString())
        val again = TelegramWorks(telegram, graph.ioDispatcher) { now }
        again.read(PIER.toString())
        assertEquals(2, again.series(TAPES).sections.single().entryCount)
    }

    @Test fun whatIsNewJoinsAndWhatWasDeletedGoes() = signedIn {
        server.media = listOf(tapes(9, 1, 2), tapes(8, 1, 1))
        assertEquals(2, series().sections.single().entryCount)
        server.media = listOf(tapes(10, 1, 3), tapes(8, 1, 1))
        assertEquals(2, section("1").size, "not asked again within the minute")
        now += 61_000
        assertEquals(listOf(1.0, 3.0), section("1").map { it.entry?.number })
    }

    @Test fun aLongChannelKeepsItsOldPartWhenNewMessagesCome() = signedIn {
        val old = (1L..900L).map { video(it, "Clip.mp4") } + tapes(5_000, 1, 1)
        server.media = old + tapes(1_000, 1, 2)
        assertEquals(2, series().sections.single().entryCount)
        server.media += (6_000L..6_150L).map { video(it, "Clip.mp4") } + tapes(6_200, 1, 3)
        now += 61_000
        assertEquals(3, series().sections.single().entryCount)
        assertTrue(works().complete)
    }

    @Test fun thePersonCanTurnItOff() = signedIn {
        server.media = listOf(tapes(9, 1, 1))
        assertEquals(1, series().sections.size)
        telegram.pick(pier.copy(series = false))
        assertNull(source.works(PIER.toString()).first())
        assertNull(graph.channels.uploads(TELEGRAM_SOURCE, PIER.toString()).items.single().entry)
        assertNotNull(graph.seriesRepository.info(TELEGRAM_SOURCE, TAPES).error)
    }

    @Test fun aSeriesIsAsSensitiveAsItsMostSensitiveEpisode() = signedIn {
        server.media = listOf(tapes(9, 1, 1), tapes(8, 1, 2).copy(sensitive = true))
        source.read(PIER.toString())
        assertEquals(ContentRating.EROTICA, works { it.works.isNotEmpty() }.works.single().contentRating)
        assertEquals(listOf("$PIER:9"), section("1").map { it.id }, "the episode itself is hidden as in every list")
    }
}
