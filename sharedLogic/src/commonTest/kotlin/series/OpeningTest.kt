package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.opensIn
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

    @Test fun anAudiobookPlays() = assertEquals(Opening.Play, Opening.of(item(ContentType.AUDIOBOOK)))

    @Test fun aBookEntryOpensTheBookReader() = assertEquals(Opening.ReadBook, Opening.of(item(ContentType.BOOK)))

    @Test fun anUnavailableBookIsUnavailable() = assertEquals(Opening.Unavailable, Opening.of(item(ContentType.BOOK).copy(unavailable = "gone")))

    @Test fun aSeriesCardOpensItsPageWhateverItsType() {
        ContentType.entries.forEach {
            assertEquals(Opening.SeriesPage("s", "i", "T", "art"), Opening.of(item(it, ItemKind.SERIES)), "$it")
        }
    }

    @Test fun everyTypeHasAnOpening() = ContentType.entries.forEach {
        assertEquals(
            when (it.opensIn) {
                OpensIn.READER -> Opening.Read
                OpensIn.BOOK -> Opening.ReadBook
                OpensIn.PLAYER -> Opening.Play
            },
            Opening.of(item(it)),
        )
    }
}
