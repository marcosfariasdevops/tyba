package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import kotlin.test.Test
import kotlin.test.assertEquals

class OfferedSourcesTest {
    private val subs = listOf(
        Subscription("vids", "v", "Video"),
        Subscription("mix", "m", "Mixed", family = "VIDEO"),
        Subscription("comic", "c", "Comic", family = "COMIC"),
        Subscription("both", "bv", "Both video"),
        Subscription("both", "bc", "Both comic"),
        Subscription("pod", "p", "Podcast", family = "PODCAST"),
        Subscription("show", "s", "Show", family = "VIDEO", kind = SubscriptionKind.SERIES),
        Subscription("episodes", "e", "Episodes", family = "VIDEO", uploadGapMillis = DAY_MILLIS),
    )

    private val held = mapOf(
        SubKey("vids", "v") to setOf(FeedKind.VIDEOS),
        SubKey("mix", "m") to setOf(FeedKind.COMICS),
        SubKey("both", "bv") to setOf(FeedKind.VIDEOS, FeedKind.SERIES),
        SubKey("both", "bc") to setOf(FeedKind.COMICS),
        SubKey("pod", "p") to setOf(FeedKind.PODCASTS),
        SubKey("episodes", "e") to setOf(FeedKind.SERIES),
    )

    @Test fun typeKindsOfferTheSourcesOfSubscriptionsOfTheFamily() {
        assertEquals(listOf("vids", "both"), offeredSources(FeedKind.VIDEOS, subs, held))
        assertEquals(listOf("mix", "comic", "both"), offeredSources(FeedKind.COMICS, subs, held))
        assertEquals(listOf("both", "show", "episodes"), offeredSources(FeedKind.SERIES, subs, held))
        assertEquals(listOf("pod"), offeredSources(FeedKind.PODCASTS, subs, held))
        assertEquals(emptyList(), offeredSources(FeedKind.MUSIC, subs, held))
    }

    @Test fun aChannelOfEpisodesOffersItsFrequencyInTheSeriesFeed() {
        assertEquals(listOf(UploadFrequency.DAILY), offeredFrequencies(FeedKind.SERIES, subs.takeLast(1), held))
        assertEquals(emptyList(), offeredFrequencies(FeedKind.VIDEOS, subs.takeLast(1), held))
    }

    @Test fun allAndAutomaticOfferEverySourceOnce() {
        assertEquals(listOf("vids", "mix", "comic", "both", "pod", "show", "episodes"), offeredSources(FeedKind.DYNAMIC, subs, held))
        assertEquals(listOf("vids", "mix", "comic", "both", "pod", "show", "episodes"), offeredSources(FeedKind.AUTOMATIC, subs, held))
    }
}
