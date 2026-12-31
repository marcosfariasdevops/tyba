package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthYear
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.datetime.LocalDate
import kotlin.test.Test

/** docs/library.md: what the genre, score, year and month filters of the collection are called. */
@OptIn(ExperimentalTestApi::class)
class CollectionRuleChipsTest : UiTest() {
    private val values = listOf(
        FacetValue(FacetKind.GENRE, "slice of life"),
        FacetValue(FacetKind.SCORE, "80"),
        FacetValue(FacetKind.FINISHED_YEAR, "2026"),
        FacetValue(FacetKind.ADDED_YEAR, "2025"),
        FacetValue(FacetKind.ADDED_MONTH, THIS_MONTH),
        FacetValue(FacetKind.ADDED_MONTH, "2026-11"),
    )

    private val november = localizedMonthYear(LocalDate(2026, 11, 1))

    private fun ComposeUiTest.shows(tag: String, text: String) = onNode(hasTestTag(tag) and hasText(text)).assertExists()

    @Test fun theEditorNamesEachRuleUnderItsTitle() = runComposeUiTest(400, 1200) {
        setContent { TestHost(testGraph(), shell = testShell()) { Column { CollectionFilterPanel(values.groupBy { it.kind }, FacetSelection(), Polarity.INCLUDE, null, emptyList()) { _, _ -> } } } }
        waitUntilAtLeastOneExists(hasText("Slice of life"), 10_000)
        listOf("Genre", "Score", "Finished in", "Added in", "Month added").forEach { onNodeWithText(it).assertExists() }
        shows("collection-filter-score-80", "8 or more")
        shows("collection-filter-finished_year-2026", "2026")
        shows("collection-filter-added_year-2025", "2025")
        shows("collection-filter-added_month-$THIS_MONTH", "This month")
        shows("collection-filter-added_month-2026-11", november)
    }

    @Test fun aChipAloneSaysWhatItIsAbout() = runComposeUiTest(1200, 600) {
        val picks = FacetSelection(included = values.groupBy { it.kind }.mapValues { it.value.toSet() })
        setContent { TestHost(testGraph(), shell = testShell()) { CollectionAppliedFilters(picks, null, emptyList(), {}, {}) } }
        waitUntilAtLeastOneExists(hasText("Slice of life"), 10_000)
        listOf("Score 8 or more", "Finished in 2026", "Added in 2025", "Added this month", "Added in $november").forEach { onNodeWithText(it).assertExists() }
    }
}
