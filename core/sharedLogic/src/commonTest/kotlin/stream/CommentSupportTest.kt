package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentSupportTest {
    private val withComments = "globalThis.extension = { comments() { return { items: [] }; } };"

    private suspend fun graph(): TestGraph {
        val l = testGraph()
        val keys = Keys()
        val repo = "https://repo.test/index.json"
        l.db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(
            Manifest("src", "src", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL, commentSorts = listOf("top", "newest")),
        )
        l.db.extensions().upsertInstalled(
            InstalledExtension("src", repo, "src", "1.0.0", mb, withComments, keys.sign(mb.encodeToByteArray(), withComments.encodeToByteArray()), installedAtMillis = 10L),
        )
        return l
    }

    @Test fun aSourceThatAnswersSaysWhatItHas() = runBlocking<Unit> {
        val streams = graph().streams
        assertTrue(streams.hasComments("src", null))
        assertEquals(listOf(CommentSort.TOP, CommentSort.NEWEST), streams.commentSorts("src", null))
    }

    @Test fun aSourceThatIsNotInstalledHasNoComments() = runBlocking<Unit> {
        val streams = graph().streams
        assertFalse(streams.hasComments("gone", null))
        assertEquals(emptyList(), streams.commentSorts("gone", null))
    }

    @Test fun aCancelledCallerGetsNoAnswerFromHasComments() = runBlocking<Unit> {
        val streams = graph().streams
        var answered = false
        val job = launch {
            cancel()
            streams.hasComments("src", null)
            answered = true
        }
        job.join()
        assertFalse(answered)
    }

    @Test fun aCancelledCallerGetsNoAnswerFromCommentSorts() = runBlocking<Unit> {
        val streams = graph().streams
        var answered = false
        val job = launch {
            cancel()
            streams.commentSorts("src", null)
            answered = true
        }
        job.join()
        assertFalse(answered)
    }
}
