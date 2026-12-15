package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoRestore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RestoreRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.decodeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RestoreTrustTest {
    private fun key(n: Int) = Base64.encode(ByteArray(32) { (it + n).toByte() })
    private val fresh = "https://new.test/index.json"
    private val same = "https://same.test/index.json"
    private val other = "https://other.test/index.json"

    private suspend fun TestGraph.install(id: String, repo: String, userDomains: Boolean) {
        val m = manifest(userDomains = userDomains).copy(id = id)
        db.extensions().upsertInstalled(InstalledExtension(id, repo, id, m.version, lenientJson.encodeToString(m), "", ""))
    }

    /** A backup whose repos are [fresh] (new key), [same] (pinned key), [other] (pinned under another key), a bad key and local:. */
    private suspend fun source(grants: List<Grant> = emptyList()): ByteArray = testGraph().run {
        db.extensions().insertRepos(
            listOf(
                Repo(fresh, key(1)),
                Repo(same, key(2)),
                Repo(other, key(3)),
                Repo("https://bad.test/index.json", "bad"),
                Repo(LOCAL_REPO, ""),
                // why: restore must not pin a repo the add-repo flow would refuse
                Repo("http://plain.test/index.json", key(4)),
            ),
        )
        db.extensions().addGrants(grants)
        backup.export()
    }

    private suspend fun device(): TestGraph = testGraph().also {
        it.db.extensions().insertRepos(listOf(Repo(same, key(2)), Repo(other, key(9))))
    }

    @Test fun previewMarksRepos() = runTest {
        val l = device()
        val p = l.backup.previewRestore(source())
        assertEquals(
            listOf(
                RestoreRepo(fresh, fingerprint(decodeKey(key(1))), RepoRestore.NEW),
                RestoreRepo(other, fingerprint(decodeKey(key(3))), RepoRestore.OTHER_KEY),
                RestoreRepo(same, fingerprint(decodeKey(key(2))), RepoRestore.SAME_KEY),
            ),
            p.repos.sortedBy { it.url },
        )
        assertEquals(listOf(false, false, true), p.repos.sortedBy { it.url }.map { it.trustedByDefault })
        assertTrue(testGraph().backup.previewRestore(testGraph().backup.export()).repos.isEmpty())
    }

    @Test fun restoreWithDefaultsLeavesANewRepoOut() = runTest {
        val l = device()
        val m = manifest(userDomains = true).copy(id = "n.ext")
        val bytes = testGraph().run {
            db.extensions().insertRepos(listOf(Repo(fresh, key(1))))
            db.extensions().upsertInstalled(InstalledExtension("n.ext", fresh, "n.ext", m.version, lenientJson.encodeToString(m), "", ""))
            db.extensions().addGrants(listOf(Grant("n.ext", "evil.org")))
            backup.export()
        }
        val p = l.backup.previewRestore(bytes)
        assertEquals(listOf(fresh), p.repos.filter { !it.trustedByDefault }.map { it.url })
        l.backup.restore(p, trusted = p.repos.filter { it.trustedByDefault }.map { it.url }.toSet())
        assertNull(l.db.extensions().repo(fresh))
        assertNull(l.db.extensions().installed("n.ext"))
    }

    @Test fun nothingWrittenOnPreview() = runTest {
        val l = device()
        l.backup.previewRestore(source(listOf(Grant("e", "x.org"))))
        assertEquals(listOf(other to key(9), same to key(2)), l.db.extensions().listRepos().map { it.url to it.publicKey })
        assertTrue(l.db.extensions().listGrants().isEmpty())
    }

    @Test fun uncheckedRepoNotRestored() = runTest {
        val l = device()
        l.install("s.ext", same, userDomains = true)
        l.db.extensions().addGrants(listOf(Grant("s.ext", "a.org")))
        val bytes = source(listOf(Grant("s.ext", "a.org")))
        val r = l.backup.restore(l.backup.previewRestore(bytes), trusted = emptySet(), mode = RestoreMode.REPLACE)
        assertNull(l.db.extensions().repo(fresh))
        assertEquals(key(2), l.db.extensions().repo(same)!!.publicKey)
        assertEquals(key(9), l.db.extensions().repo(other)!!.publicKey)
        assertTrue(l.db.extensions().grantsOf("s.ext").isEmpty())
        assertEquals(1, r.droppedGrants)
    }

    @Test fun checkedOtherKeyReplaces() = runTest {
        val l = device()
        l.install("o.ext", other, userDomains = true)
        l.db.extensions().addGrants(listOf(Grant("o.ext", "old.org")))
        val r = l.backup.restore(l.backup.previewRestore(source(listOf(Grant("o.ext", "new.org")))), trusted = setOf(other))
        assertEquals(key(3), l.db.extensions().repo(other)!!.publicKey)
        assertNull(l.db.extensions().installed("o.ext"))
        assertEquals(listOf("new.org"), l.db.extensions().grantsOf("o.ext"))
        assertEquals(0, r.droppedGrants)
    }

    @Test fun badGrantsDroppedAndCounted() = runTest {
        val l = device()
        l.install("plain.ext", same, userDomains = false)
        l.install("open.ext", same, userDomains = true)
        l.install("untrusted.ext", other, userDomains = true)
        val bytes = source(
            listOf(
                Grant("open.ext", "bad host"),
                Grant("plain.ext", "a.org"),
                Grant("untrusted.ext", "a.org"),
                Grant("open.ext", "https://Good.Example.org:1/x"),
            ),
        )
        val r = l.backup.restore(l.backup.previewRestore(bytes))
        assertEquals(3, r.droppedGrants)
        assertEquals(listOf(Grant("open.ext", "good.example.org")), l.db.extensions().listGrants())
    }

    @Test fun pendingGrantsKept() = runTest {
        val l = device()
        val r = l.backup.restore(l.backup.previewRestore(source(listOf(Grant("later.ext", "https://A.org/x"), Grant("later.ext", "a.org")))))
        assertEquals(0, r.droppedGrants)
        assertEquals(listOf("a.org"), l.db.extensions().grantsOf("later.ext"))
    }
}
