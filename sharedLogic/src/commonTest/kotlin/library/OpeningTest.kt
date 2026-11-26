package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import kotlin.test.Test
import kotlin.test.assertEquals

class OpeningTest {
    private fun item(type: ContentType, kind: ItemKind = ItemKind.MEDIA) = PlayItem("s", "i", type, "T", "u", thumbnail = "art", kind = kind)

    @Test fun timeBasedTypesPlay() {
        listOf(ContentType.VIDEO, ContentType.LIVE, ContentType.PODCAST, ContentType.MUSIC).forEach {
            assertEquals(Opening.Play, Opening.of(item(it)), "$it")
        }
    }

    @Test fun aComicChapterIsRead() = assertEquals(Opening.Read, Opening.of(item(ContentType.COMIC)))

    @Test fun aSeriesCardOpensItsPageWhateverItsType() {
        ContentType.entries.forEach {
            assertEquals(Opening.SeriesPage("s", "i", "T", "art"), Opening.of(item(it, ItemKind.SERIES)), "$it")
        }
    }

    @Test fun everyTypeHasAnOpening() = ContentType.entries.forEach {
        assertEquals(if (it.opensIn == OpensIn.READER) Opening.Read else Opening.Play, Opening.of(item(it)))
    }
}
