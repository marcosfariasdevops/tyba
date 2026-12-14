package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OLD_URL = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"

class OfficialRepoTest {
    private fun serving(key: String): Library = testLibrary(
        HttpClient(MockEngine { respond(lenientJson.encodeToString(RepoIndex(key, emptyList()))) }),
    )

    private fun otherKey(): String = Base64.encode(Keys().public)

    @Test fun theUrlIsNormalAndTheKeyIsValid() {
        assertEquals(OFFICIAL_REPO_URL, normalizeRepoUrl(OFFICIAL_REPO_URL))
        assertEquals(32, decodeKey(OFFICIAL_REPO_KEY).size)
        fingerprint(decodeKey(OFFICIAL_REPO_KEY))
    }

    @Test fun seedingAddsItOnceWithThePinnedKey() = runBlocking {
        val l = testLibrary()
        l.extensions.seedOfficialRepo()
        l.extensions.seedOfficialRepo()
        val repos = l.db.extensions().listRepos()
        assertEquals(1, repos.size)
        assertEquals(OFFICIAL_REPO_URL, repos[0].url)
        assertEquals(OFFICIAL_REPO_KEY, repos[0].publicKey)
    }

    @Test fun anOldGitlabRowMovesToTheNewUrlWithItsExtensions() = runBlocking {
        val l = testLibrary()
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
        val l = testLibrary()
        l.set(OfficialRepoRemovedPref, true)
        l.extensions.seedOfficialRepo()
        assertTrue(l.db.extensions().listRepos().isEmpty())
    }

    @Test fun aFreshInstallSeedsTheNewUrl() = runBlocking {
        val l = testLibrary()
        l.extensions.seedOfficialRepo()
        assertEquals(listOf("https://marcosfariasdevops.github.io/tyba-official-extensions/index.json"), l.db.extensions().listRepos().map { it.url })
    }

    @Test fun aRemovedRepoStaysRemovedUntilReAdded() = runBlocking {
        val l = testLibrary()
        l.extensions.seedOfficialRepo()
        l.extensions.removeRepo(OFFICIAL_REPO_URL)
        l.extensions.seedOfficialRepo()
        assertNull(l.db.extensions().repo(OFFICIAL_REPO_URL))
        l.extensions.addOfficialRepo()
        assertNotNull(l.db.extensions().repo(OFFICIAL_REPO_URL))
        assertFalse(l.prefValue(OfficialRepoRemovedPref))
    }

    @Test fun removingAnotherRepoDoesNotSetTheFlag() = runBlocking {
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", OFFICIAL_REPO_KEY)))
        l.extensions.removeRepo("https://repo.test/index.json")
        assertFalse(l.prefValue(OfficialRepoRemovedPref))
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
        val l = testLibrary()
        assertTrue(l.db.compareRepos(listOf(BRepo(OFFICIAL_REPO_URL, otherKey()))).isEmpty())
        l.extensions.seedOfficialRepo()
        l.extensions.removeRepo(OFFICIAL_REPO_URL)
        val offered = l.db.compareRepos(listOf(BRepo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY)))
        assertEquals(listOf(RepoRestore.NEW), offered.map { it.status })
    }
}
