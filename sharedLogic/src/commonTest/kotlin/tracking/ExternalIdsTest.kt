package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"
private const val UC = "UC_x5XG1OV2P6uZZ5FSM9Ttw"
private const val UC_EXT = "UCfixture0000000000000001"

// why: ch1 declares a youtube id, show a mal id; messy keys check that the host normalizes what the extension returns
private const val BUNDLE = """globalThis.extension = {
  async creator(id) { return { id, name: "Chan", url: "https://e/c", externalIds: { " YouTube ": "$UC_EXT", "bad key": "x" } }; },
  async series(id) { return { id, title: "Show", url: "https://e/s", externalIds: { MAL: " 7 " } }; },
  async uploads(id, cursor) { return { items: [] }; } };"""

class ExternalIdsTest {
    private val keys = Keys()

    // why: nothing in this step may touch the network, so both clients throw
    private suspend fun graph(): TestGraph {
        val l = testGraph(http = HttpClient(MockEngine { error("no http") }), extensionHttp = HttpFetcher { error("no http") })
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest("c.ext", "c.ext", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
        l.db.extensions().upsertInstalled(InstalledExtension("c.ext", REPO, "c.ext", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        return l
    }

    private suspend fun TestGraph.ids(key: String) = tracking.externalIds(key).first()
    private fun List<ExternalId>.brief() = map { listOf(it.scheme, it.id, it.origin, it.confirmed) }
    private val chan = Subscription(YOUTUBE_SOURCE, UC, "Chan", url = "https://www.youtube.com/channel/$UC")
    private val chanKey = LocalKeys.member(chan.memberKey)

    @Test fun setReplacesTheSchemeAsAConfirmedUserRowAndRemoveDeletesIt() = runTest {
        val l = graph()
        val k = LocalKeys.tracked("s", "1")
        assertEquals(emptyList(), l.ids(k))
        l.tracking.setExternalId(k, "mal", "1")
        l.tracking.setExternalId(k, "anilist", "2")
        l.tracking.setExternalId(k, "mal", "3")
        assertEquals(listOf(listOf("anilist", "2", ExternalIdOrigin.USER, true), listOf("mal", "3", ExternalIdOrigin.USER, true)), l.ids(k).brief())
        assertEquals(emptyList(), l.ids(LocalKeys.tracked("s", "other")))
        l.tracking.removeExternalId(k, "mal")
        assertEquals(listOf("anilist"), l.ids(k).map { it.scheme })
        l.tracking.removeExternalId(k, "missing")
    }

    @Test fun subscribingAYouTubeChannelStoresItsIdFromTheUrl() = runTest {
        val l = graph()
        l.groups.addSubscription(chan, emptySet(), emptyList())
        assertEquals(listOf(listOf("youtube", UC, ExternalIdOrigin.URL, false)), l.ids(chanKey).brief())
    }

    @Test fun aSubscriptionWithoutARecognisedUrlStoresNothing() = runTest {
        val l = graph()
        l.groups.addSubscription(Subscription(RSS_SOURCE, "http://p/feed", "Pod", url = "http://p/feed"), emptySet(), emptyList())
        assertEquals(emptyList(), l.ids(LocalKeys.member(MemberKey(RSS_SOURCE, SubscriptionKind.CHANNEL, "http://p/feed"))))
    }

    @Test fun aMediaLinkMemberStoresItsIdFromTheUrl() = runTest {
        val l = graph()
        val a = NewMember(MemberKey(YOUTUBE_SOURCE, SubscriptionKind.CHANNEL, UC), "Chan", url = "https://www.youtube.com/channel/$UC")
        val b = NewMember(MemberKey("twitch", SubscriptionKind.CHANNEL, "shroud"), "Shroud", url = "https://www.twitch.tv/Shroud")
        val c = NewMember(MemberKey("x.ext", SubscriptionKind.SERIES, "m"), "Manga", url = "https://example.org/m")
        val id = l.mediaLinkRepository.newMediaLink(a, b)
        l.mediaLinkRepository.addToMediaLink(id, c)
        assertEquals(listOf(listOf("youtube", UC, ExternalIdOrigin.URL, false)), l.ids(LocalKeys.member(a.key)).brief())
        assertEquals(listOf(listOf("twitch", "shroud", ExternalIdOrigin.URL, false)), l.ids(LocalKeys.member(b.key)).brief())
        assertEquals(emptyList(), l.ids(LocalKeys.member(c.key)))
    }

    @Test fun aMembersIdsDoNotDependOnTheLink() = runTest {
        val l = graph()
        val a = NewMember(chan.memberKey, "Chan", url = chan.url)
        val other = NewMember(MemberKey("x.ext", SubscriptionKind.SERIES, "m"), "Manga")
        l.mediaLinkRepository.newMediaLink(a, other)
        l.mediaLinkRepository.newMediaLink(a, NewMember(MemberKey("y.ext", SubscriptionKind.SERIES, "n"), "Other"))
        assertEquals(1, l.ids(chanKey).size)
    }

    @Test fun anExtensionsIdsAreStoredAsExtensionRowsAndNormalized() = runTest {
        val l = graph()
        l.db.subscriptions().upsert(Subscription("c.ext", "ch1", "Chan"))
        l.db.subscriptions().upsert(Subscription("c.ext", "show", "Show", kind = SubscriptionKind.SERIES))
        l.channels.info("c.ext", "ch1")
        l.seriesRepository.info("c.ext", "show")
        assertEquals(listOf(listOf("youtube", UC_EXT, ExternalIdOrigin.EXTENSION, false)), l.ids(LocalKeys.member(MemberKey("c.ext", SubscriptionKind.CHANNEL, "ch1"))).brief())
        assertEquals(listOf(listOf("mal", "7", ExternalIdOrigin.EXTENSION, false)), l.ids(LocalKeys.member(MemberKey("c.ext", SubscriptionKind.SERIES, "show"))).brief())
    }

    @Test fun theDetailsSweepStoresTheExtensionsIdsToo() = runTest {
        val l = graph()
        l.db.subscriptions().upsert(Subscription("c.ext", "ch1", "Chan", addedAtMillis = 1))
        l.feed.fetchMissingAvatars()
        assertEquals(listOf("youtube"), l.ids(LocalKeys.member(MemberKey("c.ext", SubscriptionKind.CHANNEL, "ch1"))).map { it.scheme })
    }

    @Test fun anExtensionRowReplacesAUrlRowOfTheSchemeAndTheUrlNeverReplacesItBack() = runTest {
        val l = graph()
        val member = MemberKey("c.ext", SubscriptionKind.CHANNEL, "ch1")
        val k = LocalKeys.member(member)
        l.groups.addSubscription(Subscription("c.ext", "ch1", "Chan", url = "https://www.youtube.com/channel/$UC"), emptySet(), emptyList())
        assertEquals(listOf(listOf("youtube", UC, ExternalIdOrigin.URL, false)), l.ids(k).brief())
        l.channels.info("c.ext", "ch1")
        assertEquals(listOf(listOf("youtube", UC_EXT, ExternalIdOrigin.EXTENSION, false)), l.ids(k).brief())
        l.mediaLinkRepository.newMediaLink(NewMember(member, "Chan", url = "https://www.youtube.com/channel/$UC"), NewMember(MemberKey("x.ext", SubscriptionKind.SERIES, "m"), "M"))
        assertEquals(listOf(listOf("youtube", UC_EXT, ExternalIdOrigin.EXTENSION, false)), l.ids(k).brief())
    }

    @Test fun aNewerUrlRowReplacesAnOlderUrlRow() = runTest {
        val l = graph()
        val member = MemberKey(YOUTUBE_SOURCE, SubscriptionKind.CHANNEL, UC)
        l.mediaLinkRepository.newMediaLink(NewMember(member, "Chan", url = "https://www.youtube.com/channel/UC_aaaaaaaaaaaaaaaaaaaaaa"), NewMember(MemberKey("x.ext", SubscriptionKind.SERIES, "m"), "M"))
        l.mediaLinkRepository.addToMediaLink(l.mediaLinkRepository.mediaLinks().first().links.single().id, NewMember(MemberKey("z.ext", SubscriptionKind.SERIES, "z"), "Z"))
        l.groups.addSubscription(chan, emptySet(), emptyList())
        assertEquals(listOf(listOf("youtube", UC, ExternalIdOrigin.URL, false)), l.ids(chanKey).brief())
    }

    @Test fun aUserRowIsNeverOverwrittenByAUrlOrAnExtension() = runTest {
        val l = graph()
        val member = MemberKey("c.ext", SubscriptionKind.CHANNEL, "ch1")
        val k = LocalKeys.member(member)
        l.tracking.setExternalId(k, "youtube", "UCmine")
        l.groups.addSubscription(Subscription("c.ext", "ch1", "Chan", url = "https://www.youtube.com/channel/$UC"), emptySet(), emptyList())
        l.channels.info("c.ext", "ch1")
        l.mediaLinkRepository.newMediaLink(NewMember(member, "Chan", url = "https://www.youtube.com/channel/$UC"), NewMember(MemberKey("x.ext", SubscriptionKind.SERIES, "m"), "M"))
        assertEquals(listOf(listOf("youtube", "UCmine", ExternalIdOrigin.USER, true)), l.ids(k).brief())
    }

    @Test fun aUserRowReplacesAnAutomaticOne() = runTest {
        val l = graph()
        l.groups.addSubscription(chan, emptySet(), emptyList())
        l.tracking.setExternalId(chanKey, "youtube", "UCmine")
        assertEquals(listOf(listOf("youtube", "UCmine", ExternalIdOrigin.USER, true)), l.ids(chanKey).brief())
    }

    @Test fun idsOfDifferentSchemesLiveSideBySide() = runTest {
        val l = graph()
        l.groups.addSubscription(chan, emptySet(), emptyList())
        l.tracking.setExternalId(chanKey, "wikidata", "Q1")
        assertEquals(listOf("wikidata", "youtube"), l.ids(chanKey).map { it.scheme })
    }

    @Test fun backupRoundTripKeepsEveryField() = runTest {
        val src = graph()
        src.groups.addSubscription(chan, emptySet(), emptyList())
        src.tracking.setExternalId(LocalKeys.tracked("s", "1"), "mal", "1")
        src.db.subscriptions().upsert(Subscription("c.ext", "ch1", "Chan"))
        src.channels.info("c.ext", "ch1")
        val dst = graph()
        dst.backup.restore(src.backup.export())
        for (k in listOf(chanKey, LocalKeys.tracked("s", "1"), LocalKeys.member(MemberKey("c.ext", SubscriptionKind.CHANNEL, "ch1")))) {
            assertTrue(src.ids(k).isNotEmpty())
            assertEquals(src.ids(k).brief(), dst.ids(k).brief(), k)
        }
    }

    @Test fun restoreReplacesWhatTheDeviceHad() = runTest {
        val src = graph()
        src.tracking.setExternalId("tracked|s|1", "mal", "1")
        val dst = graph()
        dst.tracking.setExternalId("tracked|s|2", "mal", "2")
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(emptyList(), dst.ids("tracked|s|2"))
        assertEquals(listOf("1"), dst.ids("tracked|s|1").map { it.id })
    }
}
