package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.fromSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakePeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FAKE = "@fake"
private const val EXTENSION_BUNDLE = """globalThis.extension = {
  async search(q) { return { items: [{ id: "1", type: "video", title: "extension " + q, url: "https://example.org/1" }] }; },
  async streams(id) { return { streams: [{ url: "file:///etc/passwd", kind: "progressive" }] }; } };"""

private fun video(id: String, channel: String = "one", rating: ContentRating? = null) = Item(id, ContentType.VIDEO, "clip $id", "https://fake.test/$id", creator = CreatorRef(channel, "Channel $channel"), contentRating = rating)

/** #1628: a source written in Kotlin answers through the same repositories as an extension, under an id no extension can take. */
class BuiltInSourcesTest {
    private fun fake(vararg channels: String = arrayOf("one"), items: List<Item> = listOf(video("1"), video("2"))) = FakeBuiltInSources(FAKE, channels.toList(), items)

    private suspend fun TestGraph.installExtension(id: String = "test.ext") {
        val m = lenientJson.encodeToString(manifest().copy(id = id)).encodeToByteArray()
        extensions.installUnsigned(parseUnsignedExtension(m, EXTENSION_BUNDLE.encodeToByteArray()), approved = setOf("example.org"))
    }

    // why: what a peer or an older app could have left in the database, past the install's own checks
    private suspend fun TestGraph.plantExtension(id: String, manifestId: String = id) {
        val m = lenientJson.encodeToString(manifest().copy(id = manifestId))
        db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "", 0)))
        db.extensions().upsertInstalled(InstalledExtension(id, LOCAL_REPO, "Planted", "1.0.0", m, EXTENSION_BUNDLE, "", 0))
    }

    @Test fun aBuiltInSourceIsSearchedBesideAnExtension() = runBlocking<Unit> {
        val l = testGraph(builtInSources = listOf(fake(items = listOf(video("1"), video("9", channel = "two")))))
        l.installExtension()
        val page = l.browse.searchAll("clip", listOf("test.ext", "$FAKE#one"))
        assertEquals(emptyMap(), page.failed)
        assertEquals(listOf("test.ext" to "extension clip", FAKE to "clip 1"), page.items.map { it.source to it.item.title })
        assertEquals("one", page.items.last().sourceId)
    }

    @Test fun aBuiltInSourceIsBrowsed() = runBlocking<Unit> {
        val l = testGraph(builtInSources = listOf(fake()))
        assertEquals(listOf("newest"), l.browse.sections(FAKE, "one").map { it.id })
        assertEquals(listOf("1", "2"), l.browse.sectionPage(FAKE, "newest", sourceId = "one").items.map { it.id })
        assertTrue(l.channels.supportsCreator(FAKE))
        val channel = l.channels.info(FAKE, "one")
        assertEquals("Channel one", channel.name)
        assertNull(channel.error)
        assertEquals(listOf("1", "2"), l.channels.uploads(FAKE, "one").items.map { it.id })
    }

    @Test fun aFollowedChannelOfABuiltInSourceFillsTheFeed() = runBlocking<Unit> {
        val source = fake()
        val l = testGraph(builtInSources = listOf(source))
        l.subscriptions.subscribe(FAKE, CreatorRef("one", "Channel one"), emptySet())
        assertEquals(setOf("1", "2"), l.channels.localItems(FAKE, "one").first().map { it.itemId }.toSet())
        source.items += video("3")
        assertNull(l.feed.refreshSubscription(FAKE, "one"))
        assertEquals(setOf("1", "2", "3"), l.channels.localItems(FAKE, "one").first().map { it.itemId }.toSet())
        source.items += video("4")
        assertEquals(1, l.feed.refresh(RefreshMode.ALL).refreshed)
        assertEquals(setOf("1", "2", "3", "4"), l.channels.localItems(FAKE, "one").first().map { it.itemId }.toSet())
        assertEquals(source.opened, source.closed)
    }

    @Test fun aBuiltInItemResolvesToAnAddressOnThisDevice() = runBlocking<Unit> {
        val l = testGraph(builtInSources = listOf(fake()))
        val item = video("1").toPlayItem(FAKE, "one")
        for (forDownload in listOf(false, true)) {
            val media = l.streams.resolveMedia(item, forDownload = forDownload)
            assertEquals("http://127.0.0.1:8080/1", media.streams.streams.single().url)
            assertEquals("About 1", media.detail?.description)
        }
    }

    @Test fun onlyABuiltInSourceMayHandOverAnAddressThatIsNotAWebOne() = runBlocking<Unit> {
        val file = Streams(listOf(Stream("file:///data/1", StreamKind.PROGRESSIVE)))
        assertEquals(file, file.fromSource(FAKE))
        assertEquals(file, file.fromSource("$FAKE#one"))
        for (source in listOf("test.ext", "fake", RSS_SOURCE, LOCAL_SOURCE, "")) assertFailsWith<ExtensionRejected>(source) { file.fromSource(source) }
        val l = testGraph()
        l.installExtension()
        assertFailsWith<ExtensionRejected> { l.streams.resolveMedia(video("1").toPlayItem("test.ext")) }
    }

    @Test fun theSourcesChangeWhileTheAppRuns() = runBlocking<Unit> {
        val source = fake(channels = emptyArray(), items = listOf(video("1"), video("9", channel = "two")))
        val l = testGraph(builtInSources = listOf(source))
        assertNull(l.sourceCalls.callSourceOrNull(FAKE, "one") { it.search("clip") })
        assertNull(l.sourceCalls.callSourceOrNull(FAKE) { it.search("clip") })
        assertFalse(l.channels.supportsCreator(FAKE))

        source.sources.value = listOf(source.listed("one"), source.listed("two"))
        assertEquals(listOf("9"), l.browse.search(FAKE, "clip", sourceId = "two").items.map { it.id })
        assertEquals(listOf("one", "two"), l.get<BuiltInSourceRegistry>().sources.first().map { it.sourceId })

        source.sources.value = listOf(source.listed("one"))
        val opened = source.opened
        assertEquals("extension not installed: $FAKE", assertFailsWith<ExtensionRejected> { l.browse.search(FAKE, "clip", sourceId = "two") }.message)
        assertEquals(opened, source.opened)
    }

    @Test fun aBatchRunsOverOneBuiltInRuntime() = runBlocking<Unit> {
        val source = fake()
        val l = testGraph(builtInSources = listOf(source))
        val found = mutableListOf<String>()
        val outcomes = mutableListOf<CallOutcome>()
        l.sourceCalls.forEachOfSource(FAKE, listOf("1", "2"), { _, o -> outcomes += o }) { rt, id -> found += rt.detail(id).item.title }
        assertEquals(listOf("clip 1", "clip 2"), found)
        assertEquals(listOf<CallOutcome>(CallOutcome.Ok, CallOutcome.Ok), outcomes)
        assertEquals(1 to 1, source.opened to source.closed)

        outcomes.clear()
        l.sourceCalls.forEachOfSource("@other", listOf("1"), { _, o -> outcomes += o }) { rt, id -> rt.detail(id) }
        assertEquals(listOf<CallOutcome>(CallOutcome.NotInstalled), outcomes)
    }

    @Test fun aFailedCallClosesTheRuntimeAndStaysOnThisDevice() = runBlocking<Unit> {
        val source = fake().apply { failure = IllegalStateException("http 403 blocked") }
        val peers = FakePeers()
        val l = TestGraph(testDatabase(), scope = CoroutineScope(UnconfinedTestDispatcher()), relayPeers = peers, builtInSources = listOf(source))
        assertEquals("http 403 blocked", assertFailsWith<IllegalStateException> { l.browse.search(FAKE, "clip", sourceId = "one") }.message)
        assertEquals(1 to 1, source.opened to source.closed)
        assertEquals(emptyMap(), l.sourceRelay.moved.value)
    }

    @Test fun aRouteThroughAPairedDeviceDoesNotReachABuiltInSource() = runBlocking<Unit> {
        val l = TestGraph(testDatabase(), scope = CoroutineScope(UnconfinedTestDispatcher()), relayPeers = FakePeers(), builtInSources = listOf(fake()))
        l.prefs.set(relayRoutePref(FAKE), RelayRoute.Through("peer-1"))
        assertNull(l.sourceRelay.proxyFor(FAKE))
        l.prefs.set(relayRoutePref(FAKE), RelayRoute.Through("gone"))
        assertEquals(2, l.browse.search(FAKE, "clip", sourceId = "one").items.size)
    }

    @Test fun whatABuiltInSourceDoesNotOfferIsEmptyOrRefused() = runBlocking<Unit> {
        val l = testGraph(builtInSources = listOf(fake()))
        assertFalse(l.streams.hasComments(FAKE, "one"))
        assertFalse(l.streams.hasTimedComments(FAKE, "one"))
        assertFalse(l.seriesRepository.browsesTags(FAKE))
        assertEquals(emptyList(), l.browse.suggestions("$FAKE#one", "c"))
        assertNull(l.sourceCalls.localizedText(FAKE, "1", "ja"))
        assertFailsWith<ExtensionRejected> { l.channels.remotePlaylist(FAKE, "p") }
    }

    @Test fun theAgeLimitAndTheReadingLanguagesHoldForABuiltInSource() = runBlocking<Unit> {
        val source = fake(
            items = listOf(
                video("safe"),
                video("adult", rating = ContentRating.EROTICA),
                video("english").copy(entry = EntryRef("s", "Series", number = 1.0), language = "en"),
                video("japanese").copy(entry = EntryRef("s", "Series", number = 1.0), language = "ja"),
            ),
        )
        val l = testGraph(builtInSources = listOf(source))
        l.prefs.set(ReadingLanguagesPref, "en")
        assertEquals(listOf("safe", "english"), l.browse.search(FAKE, "clip", sourceId = "one").items.map { it.id })

        source.sources.value = listOf(source.listed("one", Audience.ADULT))
        assertEquals(emptyList(), l.browse.search(FAKE, "clip", sourceId = "one").items)
        assertEquals(setOf(FAKE, "$FAKE#one"), l.gatekeeper.contentGate().first().adultSources)
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        assertEquals(listOf("safe", "adult", "english"), l.browse.search(FAKE, "clip", sourceId = "one").items.map { it.id })
    }

    @Test fun aStoredRowCountsByTheMostAdultSourceOfItsProvider() = runBlocking<Unit> {
        val source = fake(items = listOf(video("unrated"), video("rated", rating = ContentRating.SAFE)))
        source.sources.value = listOf(source.listed("one"), source.listed("other", Audience.ADULT))
        val l = testGraph(builtInSources = listOf(source))
        suspend fun shown() = l.channels.localItems(FAKE, "one").first().map { it.itemId }.toSet()
        l.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        l.subscriptions.subscribe(FAKE, CreatorRef("one", "Channel one"), emptySet())
        assertEquals(setOf("unrated", "rated"), shown())

        l.prefs.set(SfwStylePref, SfwStyle.HIDE)
        l.prefs.set(SfwModePref, true)
        assertEquals(setOf("rated"), shown())
        l.prefs.set(SfwModePref, false)
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(setOf("rated"), shown())
        assertEquals(listOf("rated"), l.channels.uploads(FAKE, "one").items.map { it.id })
    }

    @Test fun aBuiltInSourcesTitlesAreShownInALanguageTheUserReads() = runBlocking<Unit> {
        val translated = video("1").copy(title = "Translated", originalTitle = "Original", originalLanguage = "pt-BR", textLanguage = "en")
        val source = object : BuiltInSources {
            val fake = fake(items = listOf(translated))
            override val id = FAKE
            override val sources = fake.sources
            override suspend fun open(sourceId: String?): ExtensionRuntime {
                val runtime = fake.open(sourceId)
                return object : ExtensionRuntime by runtime {
                    override suspend fun posts(creatorId: String, cursor: String?) = Page(listOf(Post("p", "https://fake.test/p", video = translated), Post("q", "https://fake.test/q")))
                }
            }
        }
        val l = testGraph(builtInSources = listOf(source))
        l.prefs.set(KeptLanguagesPref, "pt-BR")
        assertEquals("Original", l.browse.sectionPage(FAKE, "newest", sourceId = "one").items.single().title)
        assertEquals("Original", l.sourceCalls.callSource(FAKE) { it.detail("1") }.item.title)
        assertEquals(listOf("Original", null), l.sourceCalls.callSource(FAKE) { it.posts("one") }.items.map { it.video?.title })
        assertEquals(setOf("en", "pt-BR"), l.sourceCalls.cachedVariants(FAKE, "1").map { it.language }.toSet())
    }

    @Test fun anExtensionCannotTakeABuiltInId() = runBlocking<Unit> {
        val l = testGraph(builtInSources = listOf(fake()))
        for (id in listOf(FAKE, "$FAKE#one", "@other")) assertFailsWith<ExtensionRejected>(id) { l.installExtension(id) }
        assertNull(l.db.extensions().installed(FAKE))
    }

    @Test fun anExtensionPlantedUnderABuiltInIdIsNeverOpened() = runBlocking<Unit> {
        val source = fake(channels = emptyArray())
        val l = testGraph(builtInSources = listOf(source))
        l.plantExtension(FAKE, manifestId = "test.ext")
        assertEquals("extension not installed: $FAKE", assertFailsWith<ExtensionRejected> { l.browse.search(FAKE, "clip") }.message)
        assertFalse(l.channels.supportsCreator(FAKE))
        assertNull(l.extensions.openRuntime(FAKE))
        assertFalse(l.extensions.hasChat(FAKE))
        assertNull(l.extensions.mergeWebViewSessionHeaders(FAKE, emptyMap(), listOf("https://example.org/")).keys.firstOrNull())
        source.sources.value = listOf(source.listed("one"))
        assertEquals(listOf("clip 1", "clip 2"), l.browse.search(FAKE, "clip").items.map { it.title })
    }

    @Test fun anExtensionCannotSpeakForABuiltInSource() = runBlocking<Unit> {
        // why: a shared id space lets an extension's result stand in for the built-in's in a merged search, and segmentSources hands it what plays
        for (name in listOf(FAKE, "$FAKE#one", LOCAL_SOURCE)) {
            assertFailsWith<ExtensionRejected>(name) { requireLoadable(manifest().copy(idSpace = name)) }
            assertFailsWith<ExtensionRejected>(name) { requireLoadable(manifest().copy(segmentSources = listOf("youtube", name))) }
        }
        requireLoadable(manifest().copy(idSpace = "youtube", segmentSources = listOf("youtube")))
    }

    @Test fun aProviderHasAnIdNoExtensionOrSiblingHas() = runBlocking<Unit> {
        for (id in listOf("fake", "test.ext", RSS_SOURCE, LOCAL_SOURCE, "@", "@fake#one", "@Fake", "@fake ")) {
            val l = testGraph(builtInSources = listOf(FakeBuiltInSources(id)))
            assertFailsWith<IllegalArgumentException>(id) { l.get<BuiltInSourceRegistry>().sources.first() }
        }
        assertFailsWith<IllegalArgumentException> { testGraph(builtInSources = listOf(fake(), fake())).get<BuiltInSourceRegistry>().sources.first() }
    }

    @Test fun aProviderListsOnlySourcesOfItsOwnId() = runBlocking<Unit> {
        val one = fake()
        val other = FakeBuiltInSources("@other", items = listOf(video("9")))
        other.sources.value = listOf(one.listed("one"), other.listed("one"))
        val l = testGraph(builtInSources = listOf(one, other))
        assertEquals(setOf("$FAKE#one", "@other#one"), l.get<BuiltInSourceRegistry>().sources.first().map { it.key }.toSet())
        assertEquals(2, l.get<BuiltInSourceRegistry>().sources.first().size)
        assertEquals(listOf("9"), l.browse.search("@other", "clip", sourceId = "one").items.map { it.id })
    }

    @Test fun onlyTheMarkMakesABuiltInId() {
        for (source in listOf(FAKE, "$FAKE#one", "@other")) assertTrue(isBuiltInSource(source), source)
        for (source in listOf("fake", "test.ext", "test.ext#one", RSS_SOURCE, LOCAL_SOURCE, "$LOCAL_SOURCE#x", "")) assertFalse(isBuiltInSource(source), source)
        assertNull(extensionIdOfSource(FAKE))
        assertEquals("test.ext", extensionIdOfSource("test.ext#one"))
    }
}
