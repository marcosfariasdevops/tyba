package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedKindTest {
    @Test fun anEmptyFeedOffersNoKinds() {
        assertTrue(offeredKinds(emptySet()).isEmpty())
    }

    @Test fun videosAndLivesAreOneFamily() {
        assertTrue(offeredKinds(setOf(ContentType.VIDEO, ContentType.LIVE)).isEmpty())
    }

    @Test fun videosAndPodcastsOfferTheTwoGeneralKindsAndVideos() {
        assertEquals(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS), offeredKinds(setOf(ContentType.VIDEO, ContentType.PODCAST)))
    }

    @Test fun videosComicsAndMusicOfferAllKindsInOrder() {
        assertEquals(FeedKind.entries, offeredKinds(setOf(ContentType.MUSIC, ContentType.COMIC, ContentType.VIDEO)))
    }

    @Test fun podcastsAndBooksAreOneOtherFamily() {
        assertTrue(offeredKinds(setOf(ContentType.PODCAST, ContentType.BOOK)).isEmpty())
    }

    @Test fun eachContentTypeMapsToItsFamily() {
        assertEquals(
            mapOf(
                ContentType.VIDEO to FeedKind.VIDEOS,
                ContentType.LIVE to FeedKind.VIDEOS,
                ContentType.COMIC to FeedKind.COMICS,
                ContentType.MUSIC to FeedKind.MUSIC,
                ContentType.PODCAST to null,
                ContentType.BOOK to null,
                ContentType.AUDIOBOOK to null,
            ),
            ContentType.entries.associateWith { it.feedKind() },
        )
    }
}
