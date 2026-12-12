package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AudiobookApiTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun everyContentTypeRoundTripsLowercase() = ContentType.entries.forEach {
        val wire = json.encodeToString(ContentType.serializer(), it)
        assertEquals("\"${it.name.lowercase()}\"", wire)
        assertEquals(it, json.decodeFromString(ContentType.serializer(), wire))
    }

    @Test fun anAudiobookDecodesInAnyCaseAndAnUnknownTypeReadsAsVideo() {
        assertEquals(ContentType.AUDIOBOOK, json.decodeFromString(ContentType.serializer(), "\"AudioBook\""))
        assertEquals(ContentType.VIDEO, json.decodeFromString(ContentType.serializer(), "\"hologram\""))
    }

    @Test fun anOptionalTypeReadsAudiobookNullOrUnknown() {
        val s = OptionalContentTypeSerializer
        assertEquals(ContentType.AUDIOBOOK, json.decodeFromString(FeedSection.serializer(), """{"id":"a","title":"A","type":"audiobook"}""").type)
        assertNull(json.decodeFromString(FeedSection.serializer(), """{"id":"a","title":"A","type":null}""").type)
        assertNull(json.decodeFromString(FeedSection.serializer(), """{"id":"a","title":"A","type":"hologram"}""").type)
        assertEquals("\"audiobook\"", json.encodeToString(s, ContentType.AUDIOBOOK))
        assertEquals("null", json.encodeToString(s, null))
    }

    @Test fun progressIsACapability() {
        assertEquals("\"progress\"", json.encodeToString(Capability.serializer(), Capability.PROGRESS))
        val m = json.decodeFromString(Manifest.serializer(), """{"id":"a","name":"A","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":["progress"],"types":["audiobook"]}""")
        assertEquals(setOf(Capability.PROGRESS), m.capabilities)
        assertEquals(listOf(ContentType.AUDIOBOOK), m.types)
    }

    @Test fun narratorsDefaultToNoneAndDecodeOnItemAndDetail() {
        val bare = json.decodeFromString(Detail.serializer(), """{"item":{"id":"b","type":"audiobook","title":"B","url":"u"}}""")
        assertEquals(emptyList(), bare.narrators)
        assertEquals(emptyList(), bare.item.narrators)
        val full = json.decodeFromString(Detail.serializer(), """{"item":{"id":"b","type":"audiobook","title":"B","url":"u","narrators":["A"]},"narrators":["B","C"]}""")
        assertEquals(listOf("A"), full.item.narrators)
        assertEquals(listOf("B", "C"), full.narrators)
    }

    @Test fun listeningProgressHasDefaultsForEveryField() {
        assertEquals(ListeningProgress(null, 0.0, 0, emptyList()), json.decodeFromString(ListeningProgress.serializer(), "{}"))
        val p = ListeningProgress("c2", 12.5, 7, listOf("c1"))
        assertEquals(p, json.decodeFromString(ListeningProgress.serializer(), json.encodeToString(ListeningProgress.serializer(), p)))
    }

    @Test fun defaultTermsForEveryType() {
        val sections = mapOf(
            ContentType.VIDEO to SectionTerm.SEASON,
            ContentType.LIVE to SectionTerm.SEASON,
            ContentType.PODCAST to SectionTerm.SEASON,
            ContentType.MUSIC to SectionTerm.PART,
            ContentType.COMIC to SectionTerm.VOLUME,
            ContentType.BOOK to SectionTerm.VOLUME,
            ContentType.AUDIOBOOK to SectionTerm.VOLUME,
        )
        val entries = mapOf(
            ContentType.VIDEO to EntryTerm.EPISODE,
            ContentType.LIVE to EntryTerm.EPISODE,
            ContentType.PODCAST to EntryTerm.EPISODE,
            ContentType.MUSIC to EntryTerm.TRACK,
            ContentType.COMIC to EntryTerm.CHAPTER,
            ContentType.BOOK to EntryTerm.CHAPTER,
            ContentType.AUDIOBOOK to EntryTerm.CHAPTER,
        )
        ContentType.entries.forEach {
            assertEquals(sections.getValue(it), it.defaultSectionTerm(), "$it")
            assertEquals(entries.getValue(it), it.defaultEntryTerm(), "$it")
        }
    }

    @Test fun anAudiobookSeriesNamesItsOwnTermsOrFallsBackToTheTypes() {
        val s = Series("s", "S", "u", type = ContentType.AUDIOBOOK)
        assertEquals(SectionTerm.VOLUME to EntryTerm.CHAPTER, s.sectionTerm() to s.entryTerm())
        val named = s.copy(sectionLabel = "part", entryLabel = "track")
        assertEquals(SectionTerm.PART to EntryTerm.TRACK, named.sectionTerm() to named.entryTerm())
        val unknown = s.copy(sectionLabel = "shelf", entryLabel = "page")
        assertEquals(SectionTerm.VOLUME to EntryTerm.CHAPTER, unknown.sectionTerm() to unknown.entryTerm())
    }
}
