package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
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
    )

    private val types = mapOf(
        SubKey("vids", "v") to ContentType.VIDEO,
        SubKey("mix", "m") to ContentType.COMIC,
        SubKey("both", "bv") to ContentType.VIDEO,
        SubKey("both", "bc") to ContentType.COMIC,
        SubKey("pod", "p") to ContentType.PODCAST,
    )

    @Test fun typeKindsOfferTheSourcesOfSubscriptionsOfTheFamily() {
        assertEquals(listOf("vids", "both"), offeredSources(FeedKind.VIDEOS, subs, types))
        assertEquals(listOf("mix", "comic", "both"), offeredSources(FeedKind.COMICS, subs, types))
        assertEquals(emptyList(), offeredSources(FeedKind.MUSIC, subs, types))
    }

    @Test fun allAndAutomaticOfferEverySourceOnce() {
        assertEquals(listOf("vids", "mix", "comic", "both", "pod"), offeredSources(FeedKind.DYNAMIC, subs, types))
        assertEquals(listOf("vids", "mix", "comic", "both", "pod"), offeredSources(FeedKind.AUTOMATIC, subs, types))
    }
}
