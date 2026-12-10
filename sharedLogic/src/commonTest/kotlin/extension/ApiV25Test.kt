package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.entryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.sectionTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Converters
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV25Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.25.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.40.0")) }
    }

    // why: the shape API 1.24.0 bundles return; no bundle has to move to the new names
    private val oldCode = """
    const ep = (n) => ({ id: "e" + n, type: "video", title: "Ep " + n, url: "https://example.org/e",
      episode: { seriesId: "show", seriesTitle: "Show", seasonId: "s1", season: 1, number: n } });
    globalThis.extension = {
      series: (id) => ({ id, title: "Show", url: "https://example.org/show",
        seasons: [{ id: "s1", title: "Season 1", number: 1, episodeCount: 2 }] }),
      season: (seriesId, seasonId, cursor) => ({ items: [ep(1), ep(2)] }),
    };
    """

    private suspend fun rt(c: String) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.24.0"), c), { error("no http") }, MemoryStore())

    @Test fun aBundleExportingSeasonStillWorks() = runTest {
        rt(oldCode).use { r ->
            assertTrue(r.hasSeries())
            assertEquals(listOf(Section("s1", "Season 1", 1, 2)), r.series("show").sections)
            val items = r.section("show", "s1").items
            assertEquals(EntryRef("show", "Show", "s1", 1, 2.0), items[1].entry)
        }
    }

    @Test fun aBundleExportingSectionIsPreferred() = runTest {
        val code = """globalThis.extension = { series: (id) => ({ id, title: "S", url: "u" }),
          season: () => ({ items: [] }), section: () => ({ items: [{ id: "n", type: "video", title: "new", url: "u" }] }) };"""
        rt(code).use { assertEquals(listOf("n"), it.section("a", "b").items.map { i -> i.id }) }
    }

    @Test fun the124JsonDecodesIntoTheNewTypes() {
        val json = """{"id":"i","type":"video","title":"t","url":"u","episode":{"seriesId":"sr","seriesTitle":"Show","seasonId":"s2","season":2,"number":5.0}}"""
        assertEquals(EntryRef("sr", "Show", "s2", 2, 5.0), lenientJson.decodeFromString(Item.serializer(), json).entry)
        val series = lenientJson.decodeFromString(
            Series.serializer(),
            """{"id":"sr","title":"Show","url":"u","seasons":[{"id":"s2","title":"Season 2","number":2,"episodeCount":3}]}""",
        )
        assertEquals(listOf(Section("s2", "Season 2", 2, 3)), series.sections)
    }

    @Test fun theNewKeysDecodeToo() {
        val json = """{"id":"i","type":"video","title":"t","url":"u","entry":{"seriesId":"sr","seriesTitle":"Show","sectionId":"v1","section":1,"number":2.0}}"""
        assertEquals(EntryRef("sr", "Show", "v1", 1, 2.0), lenientJson.decodeFromString(Item.serializer(), json).entry)
    }

    @Test fun aStoredRowWithTheOldKeysDecodesThroughTheConverter() {
        val c = Converters()
        val old = """{"seriesId":"sr","seriesTitle":"Show","seasonId":"s2","season":2,"number":5.0}"""
        val ref = EntryRef("sr", "Show", "s2", 2, 5.0)
        assertEquals(ref, c.toEntry(old))
        assertEquals(ref, c.toEntry(c.fromEntry(ref)))
        assertNull(c.toEntry("not json"))
    }

    @Test fun labelsDefaultByContentTypeAndOverrideBySeries() {
        fun s(type: ContentType, section: String? = null, entry: String? = null) = Series("i", "t", "u", type = type, sectionLabel = section, entryLabel = entry)
        assertEquals(SectionTerm.SEASON to EntryTerm.EPISODE, s(ContentType.VIDEO).let { it.sectionTerm() to it.entryTerm() })
        assertEquals(SectionTerm.SEASON to EntryTerm.EPISODE, s(ContentType.PODCAST).let { it.sectionTerm() to it.entryTerm() })
        assertEquals(SectionTerm.SEASON to EntryTerm.EPISODE, s(ContentType.LIVE).let { it.sectionTerm() to it.entryTerm() })
        assertEquals(SectionTerm.PART to EntryTerm.TRACK, s(ContentType.MUSIC).let { it.sectionTerm() to it.entryTerm() })
        val manga = s(ContentType.VIDEO, "volume", "chapter")
        assertEquals(SectionTerm.VOLUME to EntryTerm.CHAPTER, manga.sectionTerm() to manga.entryTerm())
        val unknown = s(ContentType.MUSIC, "chapter", "nonsense")
        assertEquals(SectionTerm.PART to EntryTerm.TRACK, unknown.sectionTerm() to unknown.entryTerm())
    }
}
