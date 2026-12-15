package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.writeOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.youtubeChannelFromFeedUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.alphanumeric
import io.kotest.property.arbitrary.az
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OpmlPropertyTest {
    private val slugs = Arb.string(1..12, Codepoint.az())

    @Test fun exportedFeedsParseBackWithTheirTitles() = runTest {
        checkAll(props(100), Arb.list(Arb.string(1..30), 1..6), slugs) { names, slug ->
            val subs = names.mapIndexed { i, name -> Subscription(RSS_SOURCE, "https://$slug$i.example/rss", name.trim().ifEmpty { "x" }, url = "https://$slug$i.example") }
            val out = parseOpml(writeOpml(subs, emptyList()) { emptyList() })
            assertEquals(subs.map { it.creatorId }, out.feeds.map { it.xmlUrl })
            assertEquals(subs.map { it.name }, out.feeds.map { it.title })
            assertEquals(subs.map { it.url }, out.feeds.map { it.htmlUrl })
        }
    }

    @Test fun aYoutubeChannelIdSurvivesItsFeedUrl() = runTest {
        checkAll(props(), Arb.string(1..24, Codepoint.alphanumeric())) { id ->
            assertEquals(id, youtubeChannelFromFeedUrl("https://www.youtube.com/feeds/videos.xml?channel_id=$id"))
        }
    }

    @Test fun anyTextEitherParsesOrIsRejectedAsNotOpml() = runTest {
        checkAll(props(), Arb.string()) { raw ->
            val r = runCatching { parseOpml(raw) }
            r.exceptionOrNull()?.let { assertEquals(IllegalArgumentException::class, it::class, raw) }
        }
    }

    @Test fun aUrlOnAnotherHostIsNeverAYoutubeChannel() = runTest {
        checkAll(props(), Arb.string(1..12, Codepoint.az())) { host ->
            assertNull(youtubeChannelFromFeedUrl("https://$host.example/feeds/videos.xml?channel_id=UC1"))
        }
    }
}
