package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OLD_URL = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"

private const val BUNDLE = "globalThis.extension = {};"

class OfficialRepoTest {
    private fun serving(key: String): TestGraph = testGraph(
        HttpClient(MockEngine { respond(lenientJson.encodeToString(RepoIndex(key, emptyList()))) }),
    )

    private fun otherKey(): String = Base64.encode(Keys().public)

    @Test fun theUrlIsNormalAndTheKeyIsValid() {
        assertEquals(OFFICIAL_REPO_URL, normalizeRepoUrl(OFFICIAL_REPO_URL))
        assertEquals(32, decodeKey(OFFICIAL_REPO_KEY).size)
        fingerprint(decodeKey(OFFICIAL_REPO_KEY))
    }

    @Test fun seedingAddsItOnceWithThePinnedKey() = runBlocking {
        val l = testGraph()
        l.extensions.seedOfficialRepo()
        l.extensions.seedOfficialRepo()
        val repos = l.db.extensions().listRepos()
        assertEquals(1, repos.size)
        assertEquals(OFFICIAL_REPO_URL, repos[0].url)
        assertEquals(OFFICIAL_REPO_KEY, repos[0].publicKey)
    }

    @Test fun anOldGitlabRowMovesToTheNewUrlWithItsExtensions() = runBlocking {
        val l = testGraph()
        val dao = l.db.extensions()
        dao.insertRepos(listOf(Repo(OLD_URL, OFFICIAL_REPO_KEY, 42)))
        dao.upsertInstalled(InstalledExtension("ext.one", OLD_URL, "One", "1.0.0", "{}", "", "sig", 7))
        l.extensions.seedOfficialRepo()
        l.extensions.seedOfficialRepo()
        assertEquals(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, 42)), dao.listRepos())
        assertEquals(OFFICIAL_REPO_URL, dao.installed("ext.one")?.repoUrl)
        assertEquals(listOf("ext.one"), dao.installedFrom(OFFICIAL_REPO_URL).map { it.id })
    }

    @Test fun aRemovedOfficialRepoIsNotBroughtBackByTheMove() = runBlocking {
        val l = testGraph()
        l.prefs.set(OfficialRepoRemovedPref, true)
        l.extensions.seedOfficialRepo()
        assertTrue(l.db.extensions().listRepos().isEmpty())
    }

    @Test fun aFreshInstallSeedsTheNewUrl() = runBlocking {
        val l = testGraph()
        l.extensions.seedOfficialRepo()
        assertEquals(listOf("https://marcosfariasdevops.github.io/tyba-official-extensions/index.json"), l.db.extensions().listRepos().map { it.url })
    }

    @Test fun aRemovedRepoStaysRemovedUntilReAdded() = runBlocking {
        val l = testGraph()
        l.extensions.seedOfficialRepo()
        l.extensions.removeRepo(OFFICIAL_REPO_URL)
        l.extensions.seedOfficialRepo()
        assertNull(l.db.extensions().repo(OFFICIAL_REPO_URL))
        l.extensions.addOfficialRepo()
        assertNotNull(l.db.extensions().repo(OFFICIAL_REPO_URL))
        assertFalse(l.prefs.prefValue(OfficialRepoRemovedPref))
    }

    @Test fun removingAnotherRepoDoesNotSetTheFlag() = runBlocking {
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", OFFICIAL_REPO_KEY)))
        l.extensions.removeRepo("https://repo.test/index.json")
        assertFalse(l.prefs.prefValue(OfficialRepoRemovedPref))
    }

    @Test fun previewTrustsOnlyTheBuiltInKey() = runBlocking {
        val l = serving(OFFICIAL_REPO_KEY)
        val preview = l.extensions.previewRepo(OFFICIAL_REPO_URL)
        assertEquals(KeyCheck.Trusted, preview.key)
        l.extensions.trustRepo(preview)
        assertEquals(OFFICIAL_REPO_KEY, l.db.extensions().repo(OFFICIAL_REPO_URL)?.publicKey)

        assertEquals(KeyCheck.Mismatch, serving(otherKey()).extensions.previewRepo(OFFICIAL_REPO_URL).key)
    }

    @Test fun aBackupCannotPinAnotherKeyForTheOfficialUrl() = runBlocking {
        val l = testGraph()
        assertTrue(compareRepos(l.db, listOf(BRepo(OFFICIAL_REPO_URL, otherKey()))).isEmpty())
        l.extensions.seedOfficialRepo()
        l.extensions.removeRepo(OFFICIAL_REPO_URL)
        val offered = compareRepos(l.db, listOf(BRepo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY)))
        assertEquals(listOf(RepoRestore.NEW), offered.map { it.status })
    }

    private val shown = setOf("example.org", "example.net")

    @Test fun aTapApprovesTheDomainsShownOnlyInTheRepoWithTheBuiltInKey() {
        val official = Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY)
        assertEquals(shown, approvedByTap(official, null, shown))
        assertTrue(approvedByTap(Repo(OFFICIAL_REPO_URL, otherKey()), null, shown).isEmpty(), "the address alone")
        assertTrue(approvedByTap(Repo("https://repo.test/index.json", OFFICIAL_REPO_KEY), null, shown).isEmpty(), "a copy elsewhere")
        assertTrue(approvedByTap(Repo(OFFICIAL_REPO_URL, "not a key"), null, shown).isEmpty(), "a key that does not decode")
    }

    @Test fun aTapDoesNotApproveTheHiddenBrowser() {
        val m = manifest().let { it.copy(capabilities = it.capabilities + Capability.WEBVIEW) }
        val approved = approvedByTap(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY), null, m.domains.toSet())
        assertEquals(InstallResult.NeedsApproval(m, m.domains.toSet(), hiddenBrowser = true, isUpdate = false), checkInstall(null, m, OFFICIAL_REPO_URL, approved))
    }

    @Test fun aTapNeverApprovesTheDomainsOfAnUpdate() {
        val installed = InstalledExtension("test.ext", OFFICIAL_REPO_URL, "Test", "1.0.0", "{}", "", "sig")
        assertTrue(approvedByTap(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY), installed, shown).isEmpty())
    }

    /** A repo at the official address that offers [manifests], with a bundle signed by [keys]. */
    private fun offering(keys: Keys, publicKey: String, vararg manifests: Pair<String, String>): TestGraph = testGraph(
        HttpClient(
            MockEngine { req ->
                val path = req.url.encodedPath.substringAfter("/tyba-official-extensions/")
                val entries = manifests.map { (id, json) -> IndexEntry(id, "Name of $id", "1.0.0", "$id/manifest.json", "$id/index.js", keys.sign(json.encodeToByteArray(), BUNDLE.encodeToByteArray())) }
                when {
                    path == "index.json" -> respond(lenientJson.encodeToString(RepoIndex(publicKey, entries)))
                    path.endsWith("/index.js") -> respond(BUNDLE)
                    else -> respond(manifests.first { it.first == path.substringBefore('/') }.second)
                }
            },
        ),
    )

    private fun json(id: String, minApi: String = "2.0.0") = lenientJson.encodeToString(manifest(minApi = minApi).copy(id = id))

    @Test fun offersCarryTheManifestOfEachExtension() = runBlocking {
        val l = offering(Keys(), OFFICIAL_REPO_KEY, "one" to json("one"), "two" to json("two"))
        l.extensions.seedOfficialRepo()
        val offers = l.extensions.officialOffers()
        assertEquals(listOf("one", "two"), offers.offers.map { it.entry.id })
        assertEquals(listOf("example.org"), offers.offers.first().manifest.domains)
        assertEquals(0, offers.unread)
    }

    @Test fun aManifestThatIsBrokenTooNewOrOfAnotherExtensionIsCountedNotOffered() = runBlocking {
        val l = offering(Keys(), OFFICIAL_REPO_KEY, "one" to json("one"), "broken" to "{", "newer" to json("newer", minApi = "99.0.0"), "other" to json("one"))
        l.extensions.seedOfficialRepo()
        val offers = l.extensions.officialOffers()
        assertEquals(listOf("one"), offers.offers.map { it.entry.id })
        assertEquals(3, offers.unread)
    }

    @Test fun aRepoThatPresentsAnotherKeyOffersNothing() = runBlocking<Unit> {
        val l = offering(Keys(), otherKey(), "one" to json("one"))
        assertFailsWith<ExtensionRejected> { l.extensions.officialOffers() }
        l.extensions.seedOfficialRepo()
        assertFailsWith<ExtensionRejected> { l.extensions.officialOffers() }
    }

    @Test fun anotherKeyPinnedForTheOfficialAddressStillAsksToApproveDomains() = runBlocking {
        val keys = Keys()
        val public = Base64.encode(keys.public)
        val l = offering(keys, public, "test.ext" to json("test.ext"))
        l.db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, public)))
        assertFailsWith<ExtensionRejected> { l.extensions.officialOffers() }
        val entry = l.extensions.previewRepo(OFFICIAL_REPO_URL).index.extensions.single()
        assertEquals(InstallResult.NeedsApproval(manifest().copy(id = "test.ext"), setOf("example.org"), hiddenBrowser = false, isUpdate = false), l.extensions.installOfficial(entry, setOf("example.org")))
        assertNull(l.db.extensions().installed("test.ext"))
    }

    @Test fun installingFromTheOfficialRepoStillChecksTheSignature() = runBlocking<Unit> {
        val l = offering(Keys(), OFFICIAL_REPO_KEY, "test.ext" to json("test.ext"))
        l.extensions.seedOfficialRepo()
        val entry = l.extensions.officialOffers().offers.single().entry
        assertFailsWith<ExtensionRejected> { l.extensions.installOfficial(entry, setOf("example.org")) }
        assertNull(l.db.extensions().installed("test.ext"))
    }

    @Test fun aSignedManifestOfAnotherExtensionIsRefused() = runBlocking<Unit> {
        val keys = Keys()
        val public = Base64.encode(keys.public)
        val l = offering(keys, public, "named" to json("test.ext"))
        l.db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, public)))
        val entry = l.extensions.previewRepo(OFFICIAL_REPO_URL).index.extensions.single()
        assertFailsWith<ExtensionRejected> { l.extensions.installOfficial(entry, setOf("example.org")) }
        assertNull(l.db.extensions().installed("test.ext"))
    }
}
