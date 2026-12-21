package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import kotlin.test.Test
import kotlin.test.assertEquals

class FacetSummaryTest {
    private val includeCaps = FacetCapabilities()
    private val excludeCaps = FacetCapabilities(exclude = true)

    @Test fun summaryListsIncludedBeforeExcludedByKindOrderThenLabel() {
        val mediaVideo = FacetValue(FacetKind.MEDIA, "video")
        val mediaPodcast = FacetValue(FacetKind.MEDIA, "podcast")
        val languageEnglish = FacetValue(FacetKind.LANGUAGE, "en")
        val groupNews = FacetValue(FacetKind.GROUP, "news")
        val groupMusic = FacetValue(FacetKind.GROUP, "music")
        val statusOngoing = FacetValue(FacetKind.STATUS, "ongoing")
        val labels = mapOf(
            mediaVideo to "Video",
            mediaPodcast to "Podcast",
            languageEnglish to "English",
            groupNews to "News",
            groupMusic to "Music",
            statusOngoing to "Ongoing",
        )
        val selection = FacetSelection()
            .include(mediaVideo, includeCaps)
            .include(mediaPodcast, includeCaps)
            .include(languageEnglish, includeCaps)
            .exclude(groupNews, excludeCaps)
            .exclude(groupMusic, excludeCaps)
            .exclude(statusOngoing, excludeCaps)

        val summary = selection.summary { labels.getValue(it) }

        assertEquals(
            listOf(
                FacetChip(mediaPodcast, Polarity.INCLUDE, "Podcast"),
                FacetChip(mediaVideo, Polarity.INCLUDE, "Video"),
                FacetChip(languageEnglish, Polarity.INCLUDE, "English"),
                FacetChip(groupMusic, Polarity.EXCLUDE, "Music"),
                FacetChip(groupNews, Polarity.EXCLUDE, "News"),
                FacetChip(statusOngoing, Polarity.EXCLUDE, "Ongoing"),
            ),
            summary,
        )
    }

    @Test fun summaryKeepsTheSuppliedLabelAndValueForIncludedAndExcludedChips() {
        val scoped = FacetValue(FacetKind.SOURCE_CATEGORY, "News", "rss")
        val included = FacetSelection().include(scoped, includeCaps).summary { "Category ${it.id} @ ${it.scope}" }
        assertEquals(listOf(FacetChip(scoped, Polarity.INCLUDE, "Category News @ rss")), included)

        val excluded = FacetSelection().exclude(scoped, excludeCaps).summary { "News" }
        assertEquals(listOf(FacetChip(scoped, Polarity.EXCLUDE, "News")), excluded)
    }
}
