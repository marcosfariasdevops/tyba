package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists

/** What the filter editor's switch is set to before a tap ([to]), then a tap on the [chip], whose tag starts with the one of its list ("feed-filter-type-VIDEO"). */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.pickFilter(chip: String, to: Polarity = Polarity.INCLUDE) {
    tapsSet(chip.substringBefore("-filter-"), to)
    waitUntilAtLeastOneExists(hasTestTag(chip), 10_000)
    onNodeWithTag(chip).performScrollTo().performClick()
}

/** Sets the switch of the open editor of the list [tag], so that a tap shows only or hides. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.tapsSet(tag: String, to: Polarity) {
    val side = "$tag-filter-tap-${if (to == Polarity.INCLUDE) "show" else "hide"}"
    waitUntilAtLeastOneExists(hasTestTag(side), 10_000)
    onNodeWithTag(side).performClick()
}

/** Whether the [chip] says in words that its value is held at [polarity], or by nothing (null). */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.filterHolds(chip: String, polarity: Polarity?): Boolean {
    val said = onAllNodesWithTag(chip).fetchSemanticsNodes().single().config.getOrNull(SemanticsProperties.StateDescription)
    return said == when (polarity) {
        Polarity.INCLUDE -> "Shown"
        Polarity.EXCLUDE -> "Hidden"
        null -> null
    }
}
