package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV28Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.28.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "2.0.0")) }
    }

    private suspend fun rt(code: String, filter: ContentFilter = ContentFilter(), m: Manifest = manifest(minApi = "1.28.0")) = ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore(), filter = filter)

    private fun item(id: String, extra: String = "") = "{ id: \"$id\", type: \"comic\", title: \"$id\", url: \"https://example.org/$id\"$extra }"

    private val entry = ", entry: { seriesId: \"w\", seriesTitle: \"W\", number: 1 }"

    @Test fun itemsAndSeriesCarryLanguageGroupAndRating() = runTest {
        val c1 = item("c1", ", language: \"pt-BR\", group: \"Scans BR\", contentRating: \"suggestive\"")
        val code = "globalThis.extension = { search: () => ({ items: [$c1] }), series: (id) => ({ id, title: \"W\", url: \"u\", languages: [\"ja\", \"en\", \"pt-BR\"], contentRating: \"erotica\" }) };"
        rt(code).use { r ->
            val c = r.search("q").items.single()
            assertEquals("pt-BR", c.language)
            assertEquals("Scans BR", c.group)
            assertEquals(ContentRating.SUGGESTIVE, c.contentRating)
            val w = r.series("w")
            assertEquals(listOf("ja", "en", "pt-BR"), w.languages)
            assertEquals(ContentRating.EROTICA, w.contentRating)
        }
    }

    @Test fun anOlderExtensionLeavesThemUnset() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [${item("a")}] }) };").use { r ->
            val a = r.search("q").items.single()
            assertNull(a.language)
            assertNull(a.group)
            assertNull(a.contentRating)
        }
    }

    @Test fun anUnknownRatingReadsAsTheStrictest() {
        assertEquals(ContentRating.PORNOGRAPHIC, lenientJson.decodeFromString<ContentRating>("\"gore\""))
        assertEquals("\"safe\"", lenientJson.encodeToString(ContentRating.SAFE))
    }

    @Test fun extensionsReadReadingLanguagesAndAllowedRatings() = runTest {
        val code = "globalThis.extension = { search: () => ({ items: [{ id: readingLanguages.join(\",\") + \"|\" + contentRatings.join(\",\"), type: \"video\", title: \"t\", url: \"u\" }] }) };"
        rt(code, ContentFilter(maxRating = ContentRating.SUGGESTIVE, readingLanguages = listOf("pt", "en"))).use { r ->
            assertEquals("pt,en|safe,suggestive", r.search("q").items.single().id)
        }
    }

    @Test fun itemsAboveTheAgeRatingAreDropped() = runTest {
        val items = listOf(
            item("safe", ", contentRating: \"safe\""),
            item("unrated"),
            item("ero", ", contentRating: \"erotica\""),
            item("unknown", ", contentRating: \"gore\""),
        ).joinToString()
        val code = "globalThis.extension = { search: () => ({ items: [$items] }) };"
        rt(code, ContentFilter(maxRating = ContentRating.SUGGESTIVE)).use { r -> assertEquals(listOf("safe", "unrated"), r.search("q").items.map { it.id }) }
        rt(code, ContentFilter(maxRating = ContentRating.EROTICA)).use { r -> assertEquals(listOf("safe", "unrated", "ero"), r.search("q").items.map { it.id }) }
        rt(code).use { r -> assertEquals(4, r.search("q").items.size) }
    }

    @Test fun anUnratedItemOfAnAdultSourceCountsAsErotica() = runTest {
        val code = "globalThis.extension = { search: () => ({ items: [${item("unrated")}, ${item("safe", ", contentRating: \"safe\"")}] }) };"
        rt(code, ContentFilter(maxRating = ContentRating.SUGGESTIVE, audience = Audience.ADULT)).use { r -> assertEquals(listOf("safe"), r.search("q").items.map { it.id }) }
        rt(code, ContentFilter(maxRating = ContentRating.EROTICA, audience = Audience.ADULT)).use { r -> assertEquals(2, r.search("q").items.size) }
    }

    @Test fun relatedItemsAreFilteredButTheAskedDetailIsNot() = runTest {
        val porn = ", contentRating: \"pornographic\""
        val code = "globalThis.extension = { detail: (id) => ({ item: ${item("d", porn)}, related: [${item("r", porn)}] }) };"
        rt(code, ContentFilter(maxRating = ContentRating.SAFE)).use { r ->
            val d = r.detail("d")
            assertEquals("d", d.item.id)
            assertEquals(emptyList(), d.related)
        }
    }

    @Test fun entriesInOtherLanguagesAreDropped() = runTest {
        val items = listOf(
            item("en", "$entry, language: \"en\""),
            item("ptbr", "$entry, language: \"pt-br\""),
            item("es", "$entry, language: \"es-la\""),
            item("none", entry),
            item("work", ", language: \"es\""),
        ).joinToString()
        val code = "globalThis.extension = { section: () => ({ items: [$items] }) };"
        rt(code, ContentFilter(readingLanguages = listOf("pt", "en"))).use { r ->
            assertEquals(listOf("en", "ptbr", "none", "work"), r.section("w", "v1").items.map { it.id })
        }
        rt(code).use { r -> assertEquals(5, r.section("w", "v1").items.size) }
    }

    @Test fun aRegionalPickKeepsOnlyItsRegion() = runTest {
        val items = listOf(
            item("pt", "$entry, language: \"pt-PT\""),
            item("ptbr", "$entry, language: \"pt-br\""),
            item("esla", "$entry, language: \"es-la\""),
            item("es", "$entry, language: \"es\""),
        ).joinToString()
        val code = "globalThis.extension = { section: () => ({ items: [$items] }) };"
        rt(code, ContentFilter(readingLanguages = listOf("pt-PT", "es-419"))).use { r ->
            assertEquals(listOf("pt", "esla"), r.section("w", "v1").items.map { it.id })
        }
    }

    @Test fun readingLanguagesDefaultToTheAppLanguageThenEnglish() {
        assertEquals(listOf("pt", "en"), readingLanguagesFor("", "pt-BR"))
        assertEquals(listOf("en"), readingLanguagesFor("", "en-US"))
        assertEquals(listOf("ja", "en"), readingLanguagesFor("ja, en ,ja", "pt-BR"))
    }

    @Test fun aPickWithoutRegionCoversItsRegions() {
        assertTrue(languageCovers("pt", "pt-BR"))
        assertTrue(languageCovers("pt-BR", "pt-br"))
        assertTrue(languageCovers("zh", "zh_HK"))
        assertFalse(languageCovers("pt-BR", "pt"))
        assertFalse(languageCovers("pt", "ptx"))
        // why: MangaDex tags Latin American Spanish es-la, the picker offers it as es-419
        assertTrue(languageCovers("es-419", "es-la"))
        assertTrue(languageCovers("es-la", "es-419"))
        assertFalse(languageCovers("es-419", "es"))
    }

    @Test fun ratingsAndBelow() {
        assertEquals(listOf(ContentRating.SAFE), ContentRating.SAFE.andBelow())
        assertEquals(ContentRating.entries, ContentRating.PORNOGRAPHIC.andBelow())
        assertFalse(adultSourcesShown(ContentRating.SUGGESTIVE))
        assertTrue(adultSourcesShown(ContentRating.EROTICA))
    }

    @Test fun aSourceFlagOverridesTheManifest() {
        val m = manifest(minApi = "1.28.0").copy(
            nsfw = true,
            languages = listOf("en"),
            sources = listOf(SourceSpec("sfw", "Safe", nsfw = false, languages = listOf("ja")), SourceSpec("rest", "Rest")),
        )
        assertEquals(Audience.GENERAL, m.audienceOf("sfw"))
        assertEquals(Audience.ADULT, m.audienceOf("rest"))
        assertEquals(Audience.ADULT, m.audienceOf(null))
        assertEquals(listOf("ja"), m.languagesOf("sfw"))
        assertEquals(listOf("en"), m.languagesOf("rest"))
    }

    @Test fun browseSourcesCarryTheAdultFlag() {
        val m = manifest(minApi = "1.28.0").copy(sources = listOf(SourceSpec("a", "A", nsfw = true), SourceSpec("b", "B")))
        val ext = InstalledExtension(id = "test.ext", name = "Test", version = "1.0.0", repoUrl = "", manifest = lenientJson.encodeToString(m), code = "", signature = "")
        assertEquals(listOf(true, false), ext.browseSources().map { it.adult })
    }
}
