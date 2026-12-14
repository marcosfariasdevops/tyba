package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: a source's own titles language beats the global one, and clearing it follows the global again. */
class SourceTitlesLanguageTest {
    private val code = """globalThis.extension = { async search(q) { return { items: [{ id: contentLanguage, type: "video", title: "t", url: "https://example.org/" }] }; } };"""

    private fun manifest(id: String) = """{"id":"$id","name":"$id","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search"]}"""

    @Test fun eachSourceRunsWithItsOwnPickOrTheGlobalOne() = runBlocking<Unit> {
        val lib = testLibrary()
        listOf("a.ext", "b.ext").forEach { lib.extensions.installUnsigned(parseUnsignedExtension(manifest(it).encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org")) }
        lib.set(TitlesLanguagePref, "en")
        lib.set(sourceTitlesLanguagePref("a.ext"), ORIGINAL_TEXT)
        lib.set(sourceTitlesLanguagePref("b.ext"), "ja-ro")
        suspend fun seen(id: String) = lib.extensions.openRuntime(id)!!.use { it.search("q").items.single().id }
        assertEquals("original", seen("a.ext"))
        assertEquals("ja-ro", seen("b.ext"))
        lib.set(sourceTitlesLanguagePref("a.ext"), "")
        assertEquals("en", seen("a.ext"))
    }
}
