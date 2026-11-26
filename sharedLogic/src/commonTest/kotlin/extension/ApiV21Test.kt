package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV21Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.21.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    @Test fun commentSortsNeedApi121() {
        requireLoadable(manifest(minApi = "1.21.0").copy(commentSorts = listOf("top", "newest")))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.20.0").copy(commentSorts = listOf("top"))) }
    }

    @Test fun aSourceListOverridesTheManifestsAndUnknownIdsAreDropped() {
        val m = manifest(minApi = "1.21.0").copy(
            commentSorts = listOf("top", "newest", "spicy"),
            sources = listOf(SourceSpec("a", "A"), SourceSpec("b", "B", commentSorts = listOf("newest")), SourceSpec("c", "C", commentSorts = emptyList())),
        )
        assertEquals(listOf(CommentSort.TOP, CommentSort.NEWEST), m.commentSortsOf("a"))
        assertEquals(listOf(CommentSort.NEWEST), m.commentSortsOf("b"))
        assertEquals(emptyList(), m.commentSortsOf("c"))
    }

    private val code = "globalThis.extension = { comments: (id, cursor, sort, source) => ({ items: [{ id: \"c\", text: id + \"|\" + cursor + \"|\" + sort + \"|\" + source }] }) };"
    private val oldCode = "globalThis.extension = { comments: (id, cursor, source) => ({ items: [{ id: \"c\", text: id + \"|\" + cursor + \"|\" + source }] }) };"

    private suspend fun rt(c: String, sorts: List<String>, sources: List<SourceSpec> = emptyList(), sourceId: String? = null) =
        ExtensionRuntime.load(
            VerifiedExtension(manifest(minApi = "1.21.0").copy(commentSorts = sorts, sources = sources), c),
            { error("no http") },
            MemoryStore(),
            sourceId = sourceId,
        )

    @Test fun theChosenOrderIsPassedBeforeTheSource() = runTest {
        rt(code, listOf("top", "newest"), listOf(SourceSpec("main", "Main"))).use {
            assertEquals(listOf(CommentSort.TOP, CommentSort.NEWEST), it.commentSorts())
            assertEquals("v|null|newest|main", it.comments("v", null, CommentSort.NEWEST)!!.items.single().text)
            assertEquals("v|p2|null|main", it.comments("v", "p2")!!.items.single().text)
        }
    }

    @Test fun anExtensionWithoutOrdersGetsNoSortArgument() = runTest {
        rt(oldCode, emptyList(), listOf(SourceSpec("main", "Main"))).use {
            assertEquals(emptyList(), it.commentSorts())
            assertEquals("v|null|main", it.comments("v", null, CommentSort.NEWEST)!!.items.single().text)
        }
    }
}
