package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the mini players, the media session and the lock screen ask before they name what plays (docs/ui.md, "SFW toggle"). */
class PlayingGateTest {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "T", "https://e/v")
    private fun detail(rating: ContentRating?) = Detail(Item("v", ContentType.VIDEO, "T", "https://e/v", contentRating = rating))

    @Test fun whatTheGateBlursOrHidesIsNotNamed() {
        val rated = NowPlaying(item.copy(contentRating = ContentRating.EROTICA))
        assertTrue(ContentGate().mayName(rated))
        for (style in SfwStyle.entries) {
            assertFalse(ContentGate(sfwMode = true, style = style).mayName(rated), "$style")
            assertTrue(ContentGate(sfwMode = true, style = style).mayName(NowPlaying(item)), "$style")
        }
        assertFalse(ContentGate(max = ContentRating.SUGGESTIVE).mayName(rated))
    }

    @Test fun theStricterOfTheItemsAndItsDetailsRatingCounts() {
        val gate = ContentGate(sfwMode = true)
        assertFalse(gate.mayName(NowPlaying(item, detail = detail(ContentRating.EROTICA))))
        assertFalse(gate.mayName(NowPlaying(item.copy(contentRating = ContentRating.EROTICA), detail = detail(ContentRating.SAFE))))
        assertTrue(gate.mayName(NowPlaying(item, detail = detail(ContentRating.SAFE))))
    }

    @Test fun anUnratedItemOfAnAdultSourceIsNotNamed() {
        assertFalse(ContentGate(sfwMode = true, adultSources = setOf("s")).mayName(NowPlaying(item)))
    }

    @Test fun theSourceAnEngineLoadsKeepsTheItemWithTheRatingItIsJudgedBy() {
        val streams = Streams(listOf(Stream("https://e/v.mp4", StreamKind.PROGRESSIVE)))
        val prefs = PlaybackPrefs(DEFAULT_QUALITY, AudioQuality.HIGH, null, false, false, null, "", 1f)
        val plan = plan(item, ResolvedMedia(detail(ContentRating.EROTICA), streams, null, null), prefs, "en", 0)
        assertEquals(item.copy(contentRating = ContentRating.EROTICA), plan.source.item)
    }
}
