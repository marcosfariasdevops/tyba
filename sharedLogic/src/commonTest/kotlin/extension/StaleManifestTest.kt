package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.hasTimedComments
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** An extension installed under API 1.x keeps its old manifest (no audience) until it is updated; reading it must not throw. */
class StaleManifestTest {
    private val stale = InstalledExtension(
        "old.ext",
        "https://r.example/index.json",
        "Old",
        "1.0.0",
        """{"id":"old.ext","name":"Old","version":"1.0.0","minApi":"1.39.0","domains":["example.org"],"capabilities":["chat","timed-comments","segments"],"segmentSources":["old.ext"]}""",
        "globalThis.extension = {};",
        "sig",
    )

    @Test fun aStaleManifestReadsAsNone() = assertNull(stale.manifestOrNull())

    @Test fun aStaleExtensionOffersNoChatOrTimedComments() = runBlocking {
        val lib = testLibrary()
        lib.db.extensions().insertRepos(listOf(Repo(stale.repoUrl, "key")))
        lib.db.extensions().upsertInstalled(stale)
        assertFalse(lib.extensions.hasChat("old.ext"))
        assertFalse(lib.hasTimedComments("old.ext", null))
    }
}
