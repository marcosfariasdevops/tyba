package io.gitlab.marcosfariasdev.tyba.desktop.shots

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput

// why: App builds its own Navigator inside :app:sharedUI, out of a shot's reach, so a shot moves through the app by what the user sees

/** Virtual time: transitions and menu animations finish without wall-clock sleeps. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.settle(ms: Long = 600) {
    mainClock.advanceTimeBy(ms)
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.tap(matcher: SemanticsMatcher, unmerged: Boolean, index: Int = 0) {
    waitUntil(timeoutMillis = 5_000) { onAllNodes(matcher, useUnmergedTree = unmerged).fetchSemanticsNodes().size > index }
    // why: a phone's settings list runs past the screen; a click outside it does nothing
    val _ = runCatching { onAllNodes(matcher, useUnmergedTree = unmerged)[index].performScrollTo() }
    onAllNodes(matcher, useUnmergedTree = unmerged)[index].performClick()
    onAllNodes(isRoot()).onFirst().performMouseInput {
        moveTo(center)
        exit()
    }
    settle()
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.click(text: String, substring: Boolean = false) = tap(hasText(text, substring = substring) and hasClickAction(), false)

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.clickDesc(d: String) = tap(hasContentDescription(d), true)

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.expectText(t: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty() }

/** A media card has no text node; its title sits in the merged content description. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.expectCard(name: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription(name, substring = true)).fetchSemanticsNodes().isNotEmpty() }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.card(name: String) = tap(hasContentDescription(name, substring = true) and hasClickAction(), false)

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.type(text: String, submit: Boolean = false) {
    onAllNodes(hasSetTextAction()).onLast().performTextInput(text)
    if (submit) onAllNodes(hasSetTextAction()).onLast().performImeAction()
    settle()
}

/** A settings category is one scrolling page of sections, on every size. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.scrollToText(t: String) {
    val lists = onAllNodes(hasScrollAction())
    // why: a media card has no text node, its title is in its merged content description
    val target = hasText(t) or hasContentDescription(t, substring = true)
    val scrolled = lists.fetchSemanticsNodes().indices.reversed().any { runCatching { lists[it].performScrollToNode(target) }.isSuccess }
    check(scrolled) { "no scrollable holds \"$t\"" }
}

/** Subscriptions opens from the Feed's top bar (#9): from its overflow on a phone, a button on wider layouts. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openSubscriptions() {
    val button = (hasText("Subscriptions") or hasContentDescription("Subscriptions")) and hasClickAction()
    waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("More options")).fetchSemanticsNodes().isNotEmpty() }
    if (onAllNodes(button).fetchSemanticsNodes().isEmpty()) clickDesc("More options")
    tap(button, false)
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openGroups() {
    openSubscriptions()
    onNodeWithTag("subs-more").performClick()
    click("Manage groups")
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.library(section: String) {
    click("Library")
    waitForIdle()
    // why: on one pane Library can open on the start section picked in Settings, with the section list one Back away (#107)
    if (onAllNodes(hasTestTag("library-list-pane")).fetchSemanticsNodes().isEmpty()) clickDesc("Back")
    click(section)
}

/** History's statistics, from the overflow menu. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.historyStats() {
    library("History")
    // why: beside the section list, that list's own overflow comes first
    onAllNodes(hasContentDescription("More options")).onLast().performClick()
    click("Stats")
}

/** Settings is a gear in a phone's top bar and a pinned rail item elsewhere; [page] is a tile of [category]'s page. [label], [category] and [page] are in the app's language. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.settings(category: String? = null, label: String = "Settings", page: String? = null) {
    if (onAllNodes(hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) clickDesc(label) else click(label)
    if (category != null) click(category)
    if (page != null) click(page)
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.channel(tab: String? = null) {
    openSubscriptions()
    click("Fake Channel")
    if (tab != null) click(tab)
}

/** Searches Browse; the fixture's results for "cats" belong to the unsubscribed fc-shorts creator. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.search(query: String = "cats") {
    click("Browse")
    type(query, submit = true)
}

/** Browse, a source, then one of its sections, a chip on the source's page. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.browseSection(source: String, section: String) {
    click("Browse")
    click(source)
    pickChip(section)
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openMoreChips() {
    onAllNodes(hasTestTag("chips-more")).onFirst().performClick()
    settle()
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.pickChip(t: String) {
    if (onAllNodes(hasText(t) and hasClickAction()).fetchSemanticsNodes().isEmpty()) openMoreChips()
    click(t)
}

/** A playlist card's text is cleared for its merged description, so cards are found by description. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.playlist(name: String) {
    val card = hasContentDescription(name, substring = true) and hasClickAction()
    waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Liked", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    onAllNodes(hasScrollAction()).onLast().performScrollToNode(card)
    tap(card, false)
}
