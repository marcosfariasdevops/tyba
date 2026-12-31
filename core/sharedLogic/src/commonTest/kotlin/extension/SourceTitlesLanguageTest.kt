package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: a source's own titles language beats the global one, and clearing it follows the global again. */
class SourceTitlesLanguageTest {
    private val code = """globalThis.extension = { async search(q) { return { items: [{ id: contentLanguage, type: "video", title: JSON.stringify(keptLanguages), url: "https://example.org/" }] }; } };"""

    private fun manifest(id: String) = """{"id":"$id","name":"$id","version":"1.0.0","minApi":"2.1.0","audience":"general","domains":["example.org"],"capabilities":["search"]}"""

    @Test fun eachSourceRunsWithItsOwnPickOrTheGlobalOne() = runBlocking<Unit> {
        val lib = testGraph()
        listOf("a.ext", "b.ext").forEach { lib.extensions.installUnsigned(parseUnsignedExtension(manifest(it).encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org")) }
        lib.prefs.set(TitlesLanguagePref, "en")
        lib.prefs.set(sourceTitlesLanguagePref("a.ext"), ORIGINAL_TEXT)
        lib.prefs.set(sourceTitlesLanguagePref("b.ext"), "ja-ro")
        suspend fun seen(id: String) = lib.extensions.openRuntime(id)!!.use { it.search("q").items.single().id }
        assertEquals("original", seen("a.ext"))
        assertEquals("ja-ro", seen("b.ext"))
        lib.prefs.set(sourceTitlesLanguagePref("a.ext"), "")
        assertEquals("en", seen("a.ext"))
    }

    @Test fun otherLanguagesOverrideTheLegacyPickAndTheKeptListIsSent() = runBlocking<Unit> {
        val lib = testGraph()
        lib.extensions.installUnsigned(parseUnsignedExtension(manifest("a.ext").encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        lib.prefs.set(TitlesLanguagePref, ORIGINAL_TEXT)
        lib.prefs.set(KeptLanguagesPref, " pt-BR, , ja ")
        suspend fun item() = lib.extensions.openRuntime("a.ext")!!.use { it.search("q").items.single() }
        assertEquals("original", item().id)
        assertEquals("""["pt-BR","ja"]""", item().title)
        lib.prefs.set(OtherLanguagesPref, "ja-ro")
        assertEquals("ja-ro", item().id)
        lib.prefs.set(OtherLanguagesPref, "")
        lib.prefs.set(TitlesLanguagePref, APP_LANGUAGE)
        assertEquals(deviceLanguageTag(), item().id)
        lib.prefs.set(sourceTitlesLanguagePref("a.ext"), "en")
        assertEquals("en", item().id)
    }
}
