package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentFilterTest {
    private fun row(source: String, id: String, rating: ContentRating?) = FeedItem(source, id, "c", "Chan", ContentType.COMIC, id, "u", contentRating = rating)

    @Test fun anUnratedItemFromANormalSourceIsSafe() {
        assertEquals(ContentRating.SAFE, effectiveRating(null, Audience.GENERAL))
    }

    @Test fun anUnratedItemFromAnAdultSourceIsErotica() {
        assertEquals(ContentRating.EROTICA, effectiveRating(null, Audience.ADULT))
    }

    @Test fun anUnratedItemFromAMixedSourceIsSuggestive() {
        assertEquals(ContentRating.SUGGESTIVE, effectiveRating(null, Audience.MIXED))
        assertEquals(ContentRating.SAFE, effectiveRating(ContentRating.SAFE, Audience.MIXED))
    }

    @Test fun aMixedSourceFilterKeepsUnratedItemsOnlyFromSuggestiveUp() {
        val items = Json.parseToJsonElement(
            """[{"id":"mixed","type":"comic","title":"Mixed","url":"u"}]""",
        )
        val safe = ContentFilter(maxRating = ContentRating.SAFE, audience = Audience.MIXED)
        assertEquals(Json.parseToJsonElement("[]"), items.filteredBy(safe))
        assertEquals(items, items.filteredBy(safe.copy(maxRating = ContentRating.SUGGESTIVE)))
    }

    @Test fun anExplicitRatingWinsWhateverTheSource() {
        assertEquals(ContentRating.SUGGESTIVE, effectiveRating(ContentRating.SUGGESTIVE, Audience.ADULT))
        assertEquals(ContentRating.PORNOGRAPHIC, effectiveRating(ContentRating.PORNOGRAPHIC, Audience.GENERAL))
    }

    @Test fun aRatingAboveTheLimitIsAlwaysHidden() {
        for (sfw in listOf(false, true)) {
            for (style in SfwStyle.entries) {
                assertEquals(ContentVisibility.HIDE, contentVisibility(ContentRating.EROTICA, ContentRating.SUGGESTIVE, sfw, style))
                assertEquals(ContentVisibility.HIDE, contentVisibility(ContentRating.PORNOGRAPHIC, ContentRating.EROTICA, sfw, style))
            }
        }
    }

    @Test fun withSfwOffEverythingUpToTheLimitShows() {
        for (r in ContentRating.entries) {
            for (style in SfwStyle.entries) {
                assertEquals(ContentVisibility.SHOW, contentVisibility(r, ContentRating.PORNOGRAPHIC, false, style), "$r")
            }
        }
    }

    @Test fun sfwOnBlursEroticaAndPornographicInTheBlurStyle() {
        assertEquals(ContentVisibility.BLUR, contentVisibility(ContentRating.EROTICA, ContentRating.PORNOGRAPHIC, true, SfwStyle.BLUR))
        assertEquals(ContentVisibility.BLUR, contentVisibility(ContentRating.PORNOGRAPHIC, ContentRating.PORNOGRAPHIC, true, SfwStyle.BLUR))
    }

    @Test fun sfwOnHidesEroticaAndPornographicInTheHideStyle() {
        assertEquals(ContentVisibility.HIDE, contentVisibility(ContentRating.EROTICA, ContentRating.PORNOGRAPHIC, true, SfwStyle.HIDE))
        assertEquals(ContentVisibility.HIDE, contentVisibility(ContentRating.PORNOGRAPHIC, ContentRating.PORNOGRAPHIC, true, SfwStyle.HIDE))
    }

    @Test fun sfwOnStillShowsSafeAndSuggestive() {
        for (style in SfwStyle.entries) {
            assertEquals(ContentVisibility.SHOW, contentVisibility(ContentRating.SAFE, ContentRating.PORNOGRAPHIC, true, style))
            assertEquals(ContentVisibility.SHOW, contentVisibility(ContentRating.SUGGESTIVE, ContentRating.PORNOGRAPHIC, true, style))
        }
    }

    @Test fun sfwModeIsOfferedOnlyAboveSuggestive() {
        assertFalse(sfwModeOffered(ContentRating.SAFE))
        assertFalse(sfwModeOffered(ContentRating.SUGGESTIVE))
        assertTrue(sfwModeOffered(ContentRating.EROTICA))
        assertTrue(sfwModeOffered(ContentRating.PORNOGRAPHIC))
    }

    @Test fun sfwModeHidesAdultSourcesEvenWhenTheLimitAllowsThem() {
        assertTrue(adultSourcesShown(ContentRating.EROTICA, sfwMode = false))
        assertFalse(adultSourcesShown(ContentRating.EROTICA, sfwMode = true))
        assertFalse(adultSourcesShown(ContentRating.SUGGESTIVE, sfwMode = false))
    }

    @Test fun theDefaultGateShowsEverything() {
        val gate = ContentGate()
        assertEquals(ContentVisibility.SHOW, gate.visibility("s", ContentRating.PORNOGRAPHIC))
        assertEquals(ContentVisibility.SHOW, gate.visibility("s", null))
    }

    @Test fun anUnratedRowFromAnAdultSourceCountsAsErotica() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE, adultSources = setOf("adult"))
        assertEquals(ContentVisibility.HIDE, gate.visibility("adult", null))
        assertEquals(ContentVisibility.SHOW, gate.visibility("other", null))
    }

    @Test fun aMixedSourceUnratedRowCountsAsSuggestiveAndStaysClearInSfwMode() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE, mixedSources = setOf("mixed"))
        val unrated = row("mixed", "a", null)
        assertEquals(ContentVisibility.SHOW, gate.visibility(unrated))
        assertEquals(ContentVisibility.HIDE, gate.copy(max = ContentRating.SAFE).visibility(unrated))
        assertEquals(ContentVisibility.SHOW, gate.copy(sfwMode = true).visibility(unrated))
        val erotica = row("mixed", "b", ContentRating.EROTICA)
        assertEquals(ContentVisibility.BLUR, gate.copy(max = ContentRating.EROTICA, sfwMode = true).visibility(erotica))
    }

    @Test fun anExplicitRatingOnAnAdultSourceOverridesTheDefault() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE, adultSources = setOf("adult"))
        assertEquals(ContentVisibility.SHOW, gate.visibility("adult", ContentRating.SAFE))
    }

    @Test fun aGateReadsTheRatingOfARow() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE)
        assertEquals(ContentVisibility.HIDE, gate.visibility(row("s", "a", ContentRating.EROTICA)))
        assertEquals(ContentVisibility.SHOW, gate.visibility(row("s", "b", ContentRating.SAFE)))
    }

    @Test fun visibleDropsHiddenRowsAndKeepsTheOrder() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        val rows = listOf(row("s", "a", ContentRating.SAFE), row("s", "b", ContentRating.EROTICA), row("s", "c", null), row("s", "d", ContentRating.SUGGESTIVE))
        assertEquals(listOf("a", "c", "d"), gate.visible(rows).map { it.itemId })
    }

    @Test fun visibleKeepsBlurredRows() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val rows = listOf(row("s", "a", ContentRating.SAFE), row("s", "b", ContentRating.EROTICA))
        assertEquals(listOf("a", "b"), gate.visible(rows).map { it.itemId })
    }

    @Test fun sfwModeIsPerDeviceAndOffByDefault() {
        assertEquals(PrefScope.DEVICE, SfwModePref.scope)
        assertEquals(false, SfwModePref.default)
    }

    @Test fun sfwStyleIsSyncedAndBlursByDefault() {
        assertEquals(PrefScope.SYNCED, SfwStylePref.scope)
        assertEquals(SfwStyle.BLUR, SfwStylePref.default)
    }

    private fun rows(vararg ratings: ContentRating?) = ratings.mapIndexed { i, r -> row("s", "i$i", r) }

    @Test fun anEmptyListIsNotEmptiedByTheGate() {
        assertEquals(null, ContentGate(max = ContentRating.SAFE).emptiedBy(emptyList()))
    }

    @Test fun aListWithAShownItemIsNotEmptiedByTheGate() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE)
        assertEquals(null, gate.emptiedBy(rows(ContentRating.EROTICA, ContentRating.SAFE)))
    }

    @Test fun theBlurStyleNeverEmptiesAList() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        assertEquals(null, gate.emptiedBy(rows(ContentRating.EROTICA, ContentRating.PORNOGRAPHIC)))
    }

    @Test fun sfwModeInTheHideStyleEmptiesAListOfEroticaItems() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        assertEquals(HiddenBy.SFW_MODE, gate.emptiedBy(rows(ContentRating.EROTICA, ContentRating.EROTICA)))
    }

    @Test fun itemsAboveTheLimitEmptyAListByTheAgeLimit() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE)
        assertEquals(HiddenBy.AGE_LIMIT, gate.emptiedBy(rows(ContentRating.EROTICA, ContentRating.PORNOGRAPHIC)))
    }

    @Test fun aMixOfAboveLimitAndSfwHiddenItemsBlamesSfwMode() {
        val gate = ContentGate(max = ContentRating.EROTICA, sfwMode = true, style = SfwStyle.HIDE)
        assertEquals(HiddenBy.SFW_MODE, gate.emptiedBy(rows(ContentRating.PORNOGRAPHIC, ContentRating.EROTICA)))
    }

    @Test fun anUnratedItemOfAnAdultSourceCountsAsEroticaWhenBlamingSfwMode() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf("adult"))
        assertEquals(HiddenBy.SFW_MODE, gate.emptiedBy(listOf("x"), source = { "adult" }, rating = { null }))
    }

    @Test fun aChannelOfABuiltInSourceCountsByItsOwnAudience() {
        fun channel(id: String, audience: Audience) = BrowseSource("@own", id, id, null, emptySet(), audience)
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, listOf(channel("calm", Audience.GENERAL), channel("night", Audience.ADULT), BrowseSource("ext", "calm", "x", null, emptySet())))
        assertEquals(ContentRating.SAFE, gate.creatorRating("@own", "calm"))
        assertEquals(ContentRating.EROTICA, gate.creatorRating("@own", "night"))
        assertEquals(null, gate.creatorRating("@own", "gone"))
        assertEquals(null, gate.creatorRating("ext", "calm"))
    }

    @Test fun aStoredRowGoesByWhatItsChannelIsNow() {
        val night = BrowseSource("@own", "night", "night", null, emptySet(), Audience.ADULT)
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.HIDE, listOf(night))
        fun stored(source: String, rating: ContentRating) = PlayItem(source, "1", ContentType.VIDEO, "x", "https://e.org/1", creatorId = "night", contentRating = rating)
        assertEquals(ContentVisibility.HIDE, gate.visibility(stored("@own", ContentRating.SUGGESTIVE)))
        assertEquals(HiddenBy.SFW_MODE, gate.emptiedBy(listOf(stored("@own", ContentRating.SUGGESTIVE))))
        assertEquals(ContentVisibility.SHOW, gate.visibility(stored("ext", ContentRating.SUGGESTIVE)))
        // why: a message Telegram marks as sensitive stays so in a channel for everyone
        assertEquals(ContentVisibility.HIDE, gate.copy(adultSources = emptySet()).visibility(stored("@own", ContentRating.EROTICA)))
    }

    @Test fun aSeriesOfAChannelGoesByItsChannel() {
        val calm = BrowseSource("@own", "-1", "calm", null, emptySet(), Audience.GENERAL)
        val night = BrowseSource("@own", "-2", "night", null, emptySet(), Audience.ADULT)
        val gate = contentGateOf(ContentRating.SAFE, sfwMode = false, SfwStyle.HIDE, listOf(calm, night).let { it + it.byIdAlone() })
        assertEquals(ContentVisibility.HIDE, gate.visibility("@own", null, "-2:video:tapes"))
        assertEquals(ContentVisibility.HIDE, gate.visibility("@own", ContentRating.SAFE, "-2:video:tapes"), "set to adult later")
        assertEquals(ContentVisibility.SHOW, gate.visibility("@own", ContentRating.SAFE, "-1:video:tapes"), "not by what another channel is")
    }

    @Test fun theGenericOverloadReadsTheSourceAndRatingOfEachItem() {
        val gate = ContentGate(max = ContentRating.SAFE)
        assertEquals(HiddenBy.AGE_LIMIT, gate.emptiedBy(listOf(1, 2), source = { "s" }, rating = { ContentRating.EROTICA }))
        assertEquals(null, gate.emptiedBy(listOf(1, 2), source = { "s" }, rating = { ContentRating.SAFE }))
    }

    @Test fun aTorrentNobodyRatedCountsAsMixed() {
        val gate = contentGateOf(ContentRating.SAFE, false, SfwStyle.BLUR, emptyList())
        assertEquals(ContentRating.SUGGESTIVE, gate.effective(TORRENT_SOURCE, null))
        assertEquals(ContentVisibility.HIDE, gate.visibility(TORRENT_SOURCE, null))
        assertEquals(ContentVisibility.SHOW, gate.copy(max = ContentRating.SUGGESTIVE).visibility(TORRENT_SOURCE, null))
    }

    @Test fun aNotificationNamesOnlyWhatTheGateShows() {
        val erotica = row("a", "1", ContentRating.EROTICA)
        assertTrue(ContentGate().mayName(erotica))
        assertFalse(ContentGate(max = ContentRating.SUGGESTIVE).mayName(erotica))
        for (style in SfwStyle.entries) {
            assertFalse(ContentGate(sfwMode = true, style = style).mayName(erotica), "$style")
            assertTrue(ContentGate(sfwMode = true, style = style).mayName(row("a", "2", ContentRating.SAFE)))
        }
    }
}
