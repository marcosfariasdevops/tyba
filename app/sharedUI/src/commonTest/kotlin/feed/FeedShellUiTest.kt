package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** Issue #1463: the Feed shell's Recent and Inbox buttons, quick media chips, staged filter editor, applied chips and Inbox list. */
@OptIn(ExperimentalTestApi::class)
class FeedShellUiTest : UiTest() {
    private val now = System.currentTimeMillis()

    private fun item(
        id: String,
        title: String,
        at: Long = now,
        type: ContentType = ContentType.VIDEO,
        creator: String = "c1",
        source: String = "rss",
    ) = FeedItem(source, id, creator, "Channel $creator", type, title, "u$id", publishedAtMillis = at, fetchedAtMillis = now)

    private fun seeded(vararg items: FeedItem): TestGraph = testDatabase().let { db ->
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR, family = "VIDEO"))
            db.subscriptions().upsert(Subscription("rss", "c2", "Beta", uploadGapMillis = HOUR, family = "COMIC"))
            if (items.isNotEmpty()) db.feed().upsertAll(items.toList())
        }
        lib
    }

    /** A feed with more families than a narrow row has room for. */
    private fun everyFamily(): TestGraph {
        val types = listOf(ContentType.VIDEO, ContentType.COMIC, ContentType.MUSIC, ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK)
        return seeded(*types.map { item(it.name, "${it.name} upload", type = it, creator = if (it == ContentType.COMIC) "c2" else "c1") }.toTypedArray())
    }

    private fun seededWithGroups(): Pair<TestGraph, Long> = testDatabase().let { db ->
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.prefs.set(AutoCategoryPref, true)
            lib.prefs.set(VideoCategoriesPref, true)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR, family = "VIDEO", category = "Gaming"))
            db.feed().upsertAll(listOf(item("v1", "Video upload")))
            db.itemCategories().putAll(listOf(ItemCategory("rss", "v1", "Gaming")))
        }
        val id = runBlocking { lib.groups.create("Favorites", members = listOf(SubKey("rss", "c1"))) }
        lib to id
    }

    private fun seedInboxGroup(
        lib: TestGraph,
        source: String,
        creatorId: String,
        creatorName: String,
        type: ContentType,
        ids: List<String>,
        newestAt: Long = now,
        rating: ContentRating? = null,
    ) {
        runBlocking {
            lib.db.subscriptions().upsert(Subscription(source, creatorId, creatorName, uploadGapMillis = HOUR, family = type.name))
            lib.db.followStates().upsertAll(listOf(FollowState(source, creatorId, baselineComplete = true, baselineAtMillis = newestAt - DAY)))
            lib.db.inbox().insertIgnore(
                ids.mapIndexed { index, id ->
                    InboxEvent(
                        source = source,
                        itemId = id,
                        creatorId = creatorId,
                        creatorName = creatorName,
                        type = type,
                        title = "Title $id",
                        url = "https://x/$id",
                        publishedAtMillis = newestAt - index * 1_000L,
                        contentRating = rating,
                        entryKey = "$source:$id",
                        subSource = source,
                        subCreatorId = creatorId,
                        generation = 0,
                        firstSeenAtMillis = newestAt,
                        discovery = InboxDiscovery.DATED,
                    )
                },
            )
            lib.db.feed().upsertAll(
                ids.mapIndexed { index, id ->
                    FeedItem(source, id, creatorId, creatorName, type, "Title $id", "u$id", publishedAtMillis = newestAt - index * 1_000L, fetchedAtMillis = newestAt)
                },
            )
        }
    }

    private fun ComposeUiTest.openEditor() {
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isNotEmpty() || onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.applyEditor() {
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
    }

    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    @Test fun recentInboxAndUpcomingAreAConnectedGroupWithSelectedSemantics() = runComposeUiTest {
        val lib = seeded(item("v1", "Recent video"))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-recent"))
        val choice = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        onNodeWithTag("feed-mode-recent").assertIsOn().assert(choice)
        onNodeWithTag("feed-mode-inbox").assertIsOff().assert(choice)
        onNodeWithTag("feed-mode-upcoming").assertIsOff().assert(choice)
        onNodeWithText("Recent").assertExists()
        onNodeWithText("Inbox").assertExists()
        onNodeWithText("Upcoming").assertExists()

        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-mode-inbox") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-mode-inbox").assertIsOn()
        onNodeWithTag("feed-mode-recent").assertIsOff()

        onNodeWithTag("feed-mode-recent").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-mode-recent") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Recent video", substring = true))
    }

    @Test fun inboxTabShowsThePendingGroupBadgeAndItsAccessibleLabel() = runComposeUiTest {
        val lib = seeded()
        seedInboxGroup(lib, "rss", "c1", "Video Channel", ContentType.VIDEO, listOf("ev1", "ev2"))
        seedInboxGroup(lib, "yt", "c2", "Comic Channel", ContentType.COMIC, listOf("ev3"))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        waitUntilAtLeastOneExists(hasContentDescription("Inbox, 2 groups pending"))
        onNodeWithContentDescription("Inbox, 2 groups pending").assertExists()
        onNode(hasText("2") and hasAnyAncestor(hasTestTag("feed-mode-inbox")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-mode-inbox") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-mode-inbox").assertIsOn()
    }

    @Test fun inboxTabHasNoBadgeAtZero() = runComposeUiTest {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNode(hasContentDescription("pending", substring = true)).assertDoesNotExist()
        onNodeWithText("Inbox").assertExists()
        onNode(hasText("0") and hasAnyAncestor(hasTestTag("feed-mode-inbox")), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun mediaChipsAreSingleSelectWithAllFirst() = runComposeUiTest {
        val lib = seeded(
            item("v1", "Video upload", type = ContentType.VIDEO, creator = "c1"),
            item("c1", "Comic upload", type = ContentType.COMIC, creator = "c2"),
        )
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-all"))
        waitUntilAtLeastOneExists(hasContentDescription("Video upload", substring = true))
        waitUntilAtLeastOneExists(hasContentDescription("Comic upload", substring = true))
        val all = onNodeWithTag("feed-media-all").assertIsSelected().getBoundsInRoot()
        val videos = onNodeWithTag("feed-media-VIDEOS").assertIsNotSelected().getBoundsInRoot()
        val comics = onNodeWithTag("feed-media-COMICS").assertIsNotSelected().getBoundsInRoot()
        assertTrue(all.left < videos.left, "All is the first media chip")
        assertTrue(videos.left < comics.left, "the followed families follow All in order")
        onNodeWithTag("feed-media-MUSIC").assertDoesNotExist()

        onNodeWithTag("feed-media-COMICS").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-media-COMICS") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-media-all").assertIsNotSelected()
        onNodeWithTag("feed-media-VIDEOS").assertIsNotSelected()
        waitUntil { onAllNodes(hasContentDescription("Video upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        // why: the one picked family takes its own layout, so the comic is its work's card
        waitUntilAtLeastOneExists(hasTestTag("comic-work-rss/c2"))

        onNodeWithTag("feed-media-all").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-media-all") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-media-COMICS").assertIsNotSelected()
        waitUntilAtLeastOneExists(hasContentDescription("Video upload", substring = true))
    }

    // why: 620 dp, since at 720 every chip fits in the narrower labels of the Android host
    @Test fun familiesThatDoNotFitWaitInTheMoreMenuAndAPickedOneComesIntoTheRow() = runComposeUiTest(620, 900) {
        setContent { TestHost(everyFamily(), shell = testShell(expanded = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-more"))
        onNodeWithTag("feed-media-all").assertIsSelected()
        onNodeWithTag("feed-media-AUDIOBOOKS").assertDoesNotExist()
        onNodeWithTag("feed-media-SERIES").assertDoesNotExist()
        val (closed, open) = runBlocking { getString(CoreRes.string.common_collapsed) to getString(CoreRes.string.common_expanded) }
        fun state(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)
        // why: More holds no pick, so it is a menu's button and not an unchecked filter
        onNodeWithTag("feed-media-more").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList) and hasContentDescription("More media types") and state(closed) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))

        onNodeWithTag("feed-media-more").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-media-AUDIOBOOKS"))
        onNodeWithTag("feed-media-more").assert(state(open))
        onNodeWithTag("feed-media-AUDIOBOOKS").performClick()

        waitUntil { onAllNodes(hasTestTag("feed-media-AUDIOBOOKS") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)).fetchSemanticsNodes().isNotEmpty() }
        waitUntil { onAllNodes(hasContentDescription("VIDEO upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("AUDIOBOOK upload", substring = true)).assertExists()
        onNodeWithTag("feed-media-more").assertExists()
    }

    @Test fun aPhonesSecondLineKeepsTwoFamiliesBesideMoreAndTheFilters() = runComposeUiTest(430, 844) {
        setContent { TestHost(everyFamily()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-more"))
        val videos = bounds("feed-media-VIDEOS")
        val comics = bounds("feed-media-COMICS")
        val more = onNodeWithTag("feed-media-more").assert(hasText("More")).getBoundsInRoot()
        val filters = bounds("feed-filter-action")
        assertTrue(videos.right < comics.left && comics.right < more.left, "both families are in the row, before More")
        assertTrue(more.right <= filters.left && filters.right <= 430.dp)
        assertTrue(bounds("feed-mode-recent").bottom <= videos.top, "the chips are on the line under the bar")
    }

    private fun ComposeUiTest.bounds(tag: String) = onNodeWithTag(tag).getUnclippedBoundsInRoot()

    @Test fun aPhonesBarHasItsThreePartsThenItsActions() = runComposeUiTest(390, 844) {
        setContent { TestHost(everyFamily()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-VIDEOS"))
        val inbox = bounds("feed-mode-inbox")
        val search = bounds("bar-search")
        val upcoming = bounds("feed-mode-upcoming")
        val more = onNodeWithContentDescription("More options").getUnclippedBoundsInRoot()
        assertTrue(bounds("feed-mode-recent").right < inbox.left && inbox.right < upcoming.left && upcoming.right <= search.left)
        assertTrue(search.right <= more.left && more.right <= 390.dp)
        // why: the bar has no room for it beside the three names, so it waits in the overflow
        onNodeWithContentDescription("Subscriptions").assertDoesNotExist()
        assertTrue(search.top < inbox.bottom && inbox.top < search.bottom, "one line")
    }

    @Test fun aRightToLeftBarStartsAtTheRight() = runComposeUiTest(1300, 900) {
        setContent {
            TestHost(everyFamily(), shell = testShell(rail = true)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { FeedScreen({}, onOpenSubscriptions = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-VIDEOS"))
        assertTrue(bounds("feed-mode-inbox").right < bounds("feed-mode-recent").left)
        assertTrue(bounds("feed-mode-upcoming").right < bounds("feed-mode-inbox").left)
        assertTrue(bounds("feed-media-all").right < bounds("feed-mode-upcoming").left)
        assertTrue(bounds("feed-media-VIDEOS").right < bounds("feed-media-all").left)
        assertTrue(bounds("feed-filter-action").right <= bounds("bar-search").left && bounds("bar-search").right < bounds("feed-media-VIDEOS").left)
    }

    @Test fun largeTextOnAPhoneKeepsThePickedModeWholeAndTheFiltersInReach() = runComposeUiTest(411, 891) {
        setContent {
            TestHost(everyFamily()) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) { FeedScreen({}, onOpenSubscriptions = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-all"))
        assertWhole("Recent", "feed-mode-recent")
        // why: the other two are icons there, and say their names
        onNodeWithContentDescription("Inbox").assertExists()
        assertTrue(bounds("feed-mode-upcoming").right <= bounds("bar-search").left)
        assertTrue(bounds("feed-filter-action").right <= 411.dp)
        onNodeWithContentDescription("More options").performClick()
        waitUntilAtLeastOneExists(hasText("Subscriptions"))
    }

    @Test fun aWidePaneHasTheModesTheMediaAndTheActionsOnOneLine() = runComposeUiTest(1300, 900) {
        setContent { TestHost(everyFamily(), shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-AUDIOBOOKS"))
        val line = listOf("feed-mode-recent", "feed-mode-inbox", "feed-mode-upcoming", "feed-media-all", "feed-media-AUDIOBOOKS", "bar-search", "feed-filter-action").map { bounds(it) }
        val _ = line.zipWithNext { before, after -> assertTrue(before.right <= after.left && after.top < before.bottom && before.top < after.bottom, "$before then $after") }
        onNodeWithTag("feed-media-more").assertDoesNotExist()
    }

    @Test fun theSearchWaitsBehindAnIconAndGivesTheBarBack() = runComposeUiTest(1300, 900) {
        val lib = seeded(item("v1", "Alpha upload"), item("v2", "Beta upload"))
        val keyboard = KeyboardMode()
        setContent {
            TestHost(lib, shell = testShell(rail = true)) {
                keyboard.Capture()
                FeedScreen({}, onOpenSubscriptions = {})
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Beta upload", substring = true))
        onNode(hasSetTextAction()).assertDoesNotExist()

        onNodeWithTag("bar-search").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction())
        onNode(hasSetTextAction()).assertIsFocused().performTextInput("alpha")
        waitUntil { onAllNodes(hasContentDescription("Beta upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-mode-inbox").assertDoesNotExist()
        assertTrue(onNode(hasSetTextAction()).getUnclippedBoundsInRoot().bottom <= bounds("feed-media-all").bottom, "the chips go to the line under the field")
        onNodeWithTag("feed-filter-action").assertExists()

        // why: an emptied field waits for another word
        onNodeWithContentDescription("Clear search").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Beta upload", substring = true))
        onNode(hasSetTextAction()).performTextInput("beta")
        waitUntil { onAllNodes(hasContentDescription("Alpha upload", substring = true)).fetchSemanticsNodes().isEmpty() }

        // why: only the keyboard's focus can come back to an icon; a touch leaves none there on Android
        runOnIdle { keyboard.use() }
        onNodeWithContentDescription("Close search").performSemanticsAction(SemanticsActions.OnClick)
        waitUntilAtLeastOneExists(hasContentDescription("Alpha upload", substring = true))
        onNode(hasSetTextAction()).assertDoesNotExist()
        onNodeWithTag("bar-search").assertIsFocused()
        onNodeWithTag("feed-mode-inbox").assertExists()
    }

    @Test fun backClosesTheSearchBeforeItLeavesTheFeed() = runComposeUiTest(411, 891) {
        val lib = seeded(item("v1", "Alpha upload"))
        setContent { TestHost(lib) { SystemBack { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("bar-search"))
        onNodeWithTag("bar-search").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction())
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasTestTag("bar-search"))
    }

    @Test fun theLayoutIsStagedInThePanel() = runComposeUiTest(1300, 900) {
        val lib = seeded(item("v1", "Alpha upload"))
        fun stored() = runBlocking { lib.prefs.pref(LayoutScreen.FEED.pref).first() }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        onNodeWithText("View and filters").assertExists()
        onNodeWithTag("feed-layout-list").assertIsOn()
        onNodeWithTag("feed-layout-auto").performClick()
        onNodeWithTag("feed-layout-auto").assertIsOn()
        assertEquals(FeedDensity.LIST, stored())
        onNodeWithTag("feed-filter-cancel").performClick()
        waitUntilDoesNotExist(hasTestTag("feed-filter-pane"))
        assertEquals(FeedDensity.LIST, stored())

        openEditor()
        onNodeWithTag("feed-layout-list").assertIsOn()
        onNodeWithTag("feed-layout-grid").performClick()
        applyEditor()
        waitUntil { stored()?.let { !it.list && it.columns != null } == true }

        openEditor()
        onNodeWithTag("feed-filter-reset").performClick()
        onNodeWithTag("feed-layout-auto").assertIsOn()
        applyEditor()
        waitUntil { stored() == FeedDensity.AUTO }
    }

    @Test fun theInboxsPanelHasNoLayout() = runComposeUiTest(1300, 900) {
        setContent { TestHost(everyFamily()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        onNodeWithTag("feed-layout-auto").assertExists()
        onNodeWithTag("feed-filter-cancel").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-mode-inbox").performClick()
        openEditor()
        onNodeWithTag("feed-views-action").assertExists()
        onNodeWithTag("feed-layout-auto").assertDoesNotExist()
    }

    @Test fun resetInTheInboxLeavesRecentsLayoutAsItWas() = runComposeUiTest(1300, 900) {
        val lib = everyFamily()
        runBlocking { lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST) }
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        // why: a layout staged in Recent belongs to it, and the Inbox's Apply must not write it
        onNodeWithTag("feed-layout-auto").performClick()
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilDoesNotExist(hasTestTag("feed-layout-auto"))
        onNodeWithTag("feed-filter-reset").performClick()
        applyEditor()
        waitForIdle()
        assertEquals(FeedDensity.LIST, runBlocking { lib.prefs.pref(LayoutScreen.FEED.pref).first() })
    }

    @Test fun aMediumRowNamesItsMoreChip() = runComposeUiTest(640, 900) {
        setContent { TestHost(everyFamily(), shell = testShell(expanded = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-more"))
        onNodeWithTag("feed-media-more").assert(hasText("More"))
    }

    /** #578's strip of channel avatars is gone: the Subscriptions button leads to the channels. */
    @Test fun aCompactRecentListsNoChannelsAboveItsCards() = runComposeUiTest(390, 844) {
        val lib = seeded(item("v1", "Video upload", creator = "c1"))
        setContent { TestHost(lib) { CompositionLocalProvider(LocalCompactWindow provides true) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasContentDescription("Video upload", substring = true))
        onNodeWithTag("feed-channel-strip").assertDoesNotExist()
    }

    @Test fun anEpisodeInTheMixedListIsNamedASeries() = runComposeUiTest(1300, 900) {
        val lib = seeded(item("v1", "Plain video"))
        runBlocking {
            lib.db.subscriptions().upsert(Subscription("rss", "show", "Show", family = "VIDEO", kind = SubscriptionKind.SERIES))
            lib.db.feed().upsertAll(listOf(item("e1", "Second episode", creator = "show")))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Second episode", substring = true))
        onNode(hasContentDescription("Second episode", substring = true) and hasContentDescription("Series", substring = true)).assertExists()
        onNode(hasContentDescription("Plain video", substring = true) and hasContentDescription("Series", substring = true)).assertDoesNotExist()

        onNodeWithTag("feed-media-SERIES").performClick()
        waitUntil { onAllNodes(hasContentDescription("Plain video", substring = true)).fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Second episode", substring = true))
    }

    @Test fun customMediaChipIsSelectedForAMultiFamilyDraft() = runComposeUiTest {
        val lib = seeded(
            item("v1", "Video upload", type = ContentType.VIDEO, creator = "c1"),
            item("c1", "Comic upload", type = ContentType.COMIC, creator = "c2"),
        )
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-VIDEO"))
        pickFilter("feed-filter-type-VIDEO")
        pickFilter("feed-filter-type-COMIC")
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-media-custom"))
        onNodeWithTag("feed-media-custom").assertIsSelected()
        onNodeWithTag("feed-media-all").assertIsNotSelected()
        onNodeWithTag("feed-media-VIDEOS").assertIsNotSelected()
        onNodeWithTag("feed-media-COMICS").assertIsNotSelected()
        onNodeWithText("2 types").assertExists()
    }

    @Test fun applyCommitsTheDraftAndCancelDiscardsIt() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR))
            db.subscriptions().upsert(Subscription("other", "c2", "Beta", uploadGapMillis = HOUR))
            db.feed().upsertAll(
                listOf(
                    item("v1", "Alpha upload", creator = "c1", source = "rss"),
                    item("v2", "Beta upload", creator = "c2", source = "other"),
                ),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Alpha upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Beta upload", substring = true)).assertExists()

        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-rss"))
        onNodeWithTag("feed-filter-source-rss").performScrollTo().performClick()
        onNodeWithTag("feed-filter-cancel").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Beta upload", substring = true)).assertExists()
        onNode(hasContentDescription("Alpha upload", substring = true)).assertDoesNotExist()
    }

    @Test fun backDiscardsTheDraftAndClosesTheEditor() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR))
            db.subscriptions().upsert(Subscription("other", "c2", "Beta", uploadGapMillis = HOUR))
            db.feed().upsertAll(
                listOf(
                    item("v1", "Alpha upload", creator = "c1", source = "rss"),
                    item("v2", "Beta upload", creator = "c2", source = "other"),
                ),
            )
        }
        setContent { TestHost(lib) { SystemBack { FeedScreen({}, onOpenSubscriptions = {}) } } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        runOnIdle { systemBack() }
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Alpha upload", substring = true)).assertExists()
        onNode(hasContentDescription("Beta upload", substring = true)).assertExists()
    }

    @Test fun resetClearsTheDraftAndKeepsTheEditorOpen() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR))
            db.subscriptions().upsert(Subscription("other", "c2", "Beta", uploadGapMillis = HOUR))
            db.feed().upsertAll(
                listOf(
                    item("v1", "Alpha upload", creator = "c1", source = "rss"),
                    item("v2", "Beta upload", creator = "c2", source = "other"),
                ),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        onNodeWithTag("feed-filter-reset").performClick()
        onNodeWithTag("feed-filter-apply").assertExists()
        applyEditor()
        waitUntilAtLeastOneExists(hasContentDescription("Alpha upload", substring = true))
        onNode(hasContentDescription("Beta upload", substring = true)).assertExists()
    }

    @Test fun aHiddenValueSaysNoOnItsAppliedChip() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "daily", "Daily", uploadGapMillis = HOUR, family = "VIDEO"))
            db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * DAY, family = "VIDEO"))
            db.feed().upsertAll(
                listOf(
                    item("d1", "Daily upload", creator = "daily"),
                    item("w1", "Weekly upload", creator = "weekly"),
                ),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-DAILY"))
        pickFilter("feed-filter-frequency-DAILY", Polarity.EXCLUDE)
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-frequency-DAILY"))
        onNode(hasText("No Daily") and hasAnyAncestor(hasTestTag("feed-active-frequency-DAILY")), useUnmergedTree = true).assertExists()
        waitUntil { onAllNodes(hasContentDescription("Daily upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()
    }

    @Test fun theGroupStripIsGoneAndGroupsAndCategoriesLiveInTheEditor() = runComposeUiTest {
        val (lib, groupId) = seededWithGroups()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-tag-all").assertDoesNotExist()
        onNodeWithTag("feed-tag-group-$groupId").assertDoesNotExist()
        onNodeWithTag("feed-tag-category-Gaming").assertDoesNotExist()
        onNodeWithText("All tags").assertDoesNotExist()

        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$groupId"))
        pickFilter("feed-filter-group-$groupId")
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-category-Gaming"))
        pickFilter("feed-filter-category-Gaming")
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-group-$groupId"))
        onNodeWithTag("feed-active-category-Gaming").assertExists()
        onNodeWithTag("feed-tag-group-$groupId").assertDoesNotExist()
    }

    @Test fun inboxListsACardPerWorkWithItsCountAndFirstEntries() = runComposeUiTest {
        val lib = seeded()
        seedInboxGroup(lib, "rss", "c1", "Video Channel", ContentType.VIDEO, listOf("ev1", "ev2", "ev4"))
        seedInboxGroup(lib, "yt", "c2", "Comic Channel", ContentType.COMIC, listOf("ev3"))
        val played = mutableListOf<PlayItem>()
        setContent { TestHost(lib) { FeedScreen({ played += it }, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasText("Video Channel"))
        waitUntilAtLeastOneExists(hasText("Comic Channel"))
        onNodeWithTag("feed-inbox-work-publisher/rss/c1").assertTextEquals("Video Channel", "Video · 3 new")
        onNodeWithTag("feed-inbox-work-publisher/yt/c2").assertTextEquals("Comic Channel", "Comic · 1 new")
        onNodeWithText("Title ev2").assertExists()
        onNodeWithText("Title ev3").assertExists()
        onNodeWithText("Title ev4").assertDoesNotExist()
        onNodeWithText("Title ev1").performClick()
        waitForIdle()
        assertEquals(listOf("ev1"), played.map { it.itemId })
    }

    @Test fun anInboxCardSaysWhetherItIsExpanded() = runComposeUiTest {
        val lib = seeded()
        seedInboxGroup(lib, "rss", "c1", "Video Channel", ContentType.VIDEO, listOf("ev1", "ev2", "ev3"))
        val collapsed = runBlocking { getString(CoreRes.string.common_collapsed) }
        val expanded = runBlocking { getString(CoreRes.string.common_expanded) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        val more = "feed-inbox-more-publisher/rss/c1"
        waitUntilAtLeastOneExists(hasTestTag(more))
        onNodeWithTag(more).assertTextEquals("+1 more").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed)).performClick()

        waitUntilAtLeastOneExists(hasText("Title ev3"))
        onNodeWithTag(more).assertTextEquals("Show less").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded)).performClick()

        waitUntil { onAllNodes(hasText("Title ev3")).fetchSemanticsNodes().isEmpty() }
    }

    private val adultGroup = "feed-inbox-group-publisher/rss/adult"

    private fun gatedInbox(style: SfwStyle): Pair<TestGraph, ContentGate> {
        val lib = seeded()
        seedInboxGroup(lib, "rss", "adult", "Secret Channel", ContentType.VIDEO, listOf("secret1"), rating = ContentRating.EROTICA)
        runBlocking {
            lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            lib.prefs.set(SfwStylePref, style)
            lib.prefs.set(SfwModePref, true)
        }
        return lib to ContentGate(sfwMode = true, style = style)
    }

    @Test fun aBlurredGroupAndItsEntriesAreMasked() = runComposeUiTest {
        val (lib, gate) = gatedInbox(SfwStyle.BLUR)
        seedInboxGroup(lib, "rss", "c1", "Video Channel", ContentType.VIDEO, listOf("ev1"), newestAt = now - HOUR)
        val label = runBlocking { getString(CoreRes.string.sfw_blurred) }
        setContent { TestHost(lib) { CompositionLocalProvider(LocalContentGate provides gate) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        waitUntilAtLeastOneExists(hasContentDescription("Inbox, 2 groups pending"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag(adultGroup))
        onNodeWithTag("feed-inbox-work-publisher/rss/adult").assert(hasContentDescription(label))
        onNodeWithText("Video Channel").assertExists()
        waitUntil { onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().size == 2 }
        onNodeWithTag("feed-inbox-open-publisher/rss/adult").assertContentDescriptionEquals("Watch")
        onNode(hasText("Secret", substring = true), useUnmergedTree = true).assertDoesNotExist()
        onNode(hasText("secret1", substring = true), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun anInboxTheGateEmptiesSaysSoAndOffersToTurnSfwModeOff() = runComposeUiTest {
        val (lib, gate) = gatedInbox(SfwStyle.HIDE)
        setContent { TestHost(lib) { CompositionLocalProvider(LocalContentGate provides gate) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag("gate-empty"))
        onNodeWithText("All caught up").assertDoesNotExist()
        onNodeWithTag(adultGroup).assertDoesNotExist()

        onNodeWithText("Turn off SFW mode").performClick()
        waitUntilAtLeastOneExists(hasTestTag(adultGroup))
    }

    @Test fun theInboxEditorHoldsEveryFacetButHideFinished() = runComposeUiTest {
        val (lib, groupId) = seededWithGroups()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-category-Gaming"))
        onNodeWithTag("feed-filter-hide-watched").assertExists()
        onNodeWithTag("feed-filter-cancel").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }

        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasText("All caught up"))
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$groupId"))
        onNodeWithTag("feed-filter-type-VIDEO").assertExists()
        onNodeWithTag("feed-filter-category-Gaming").assertExists()
        onNodeWithTag("feed-filter-frequency-DAILY").assertExists()
        onNodeWithTag("feed-filter-hide-watched").assertDoesNotExist()
    }

    // why: a label a row leaves too little width for is cut or breaks inside a word, and both show in its text layout
    private fun ComposeUiTest.assertWhole(text: String, within: String) {
        val results = mutableListOf<TextLayoutResult>()
        val node = onNode(hasText(text) and hasAnyAncestor(hasTestTag(within)), useUnmergedTree = true).fetchSemanticsNode()
        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        assertEquals(1, layout.lineCount, "$text in $within takes one line")
        // why: hasVisualOverflow also reports a fraction of a pixel lost to rounding the text's size, so one pixel is allowed
        val paragraph = layout.multiParagraph
        assertTrue(paragraph.maxIntrinsicWidth <= layout.size.width + 1f, "$text in $within: ${paragraph.maxIntrinsicWidth} px of text in ${layout.size.width}")
        assertTrue(paragraph.height <= layout.size.height + 1f, "$text in $within: ${paragraph.height} px of text height in ${layout.size.height}")
    }

    @Test fun aMixThatHidesATypeIsCalledCustom() = runComposeUiTest {
        val lib = seeded(item("v1", "Video upload", type = ContentType.VIDEO, creator = "c1"), item("c1", "Comic upload", type = ContentType.COMIC, creator = "c2"))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        pickFilter("feed-filter-type-COMIC", Polarity.EXCLUDE)
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-media-custom"))
        onNodeWithTag("feed-media-custom").assertIsSelected()
        onNodeWithText("Custom").assertExists()
    }

    @Test fun theEditorKeepsItsLabelsWholeOnAPhoneAtTheLargestFont() = runComposeUiTest(360, 800) {
        val lib = seeded(item("v1", "Video upload"))
        setContent { TestHost(lib) { CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { FeedScreen({}, onOpenSubscriptions = {}) } } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-AUDIOBOOK"))
        assertWhole("Cancel", "feed-filter-cancel")
        assertWhole("Reset", "feed-filter-reset")
        assertWhole("Apply", "feed-filter-apply")
        onNodeWithTag("feed-filter-type-AUDIOBOOK").performScrollTo()
        assertWhole("Audiobooks", "feed-filter-type-AUDIOBOOK")
        assertWhole("Hide", "feed-filter-tap-hide")
    }

    @Test fun inboxShowsAllCaughtUpWhenEmpty() = runComposeUiTest {
        val lib = seeded(item("v1", "Recent video"))
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasText("All caught up"))
        onNodeWithText("All caught up").assertExists()
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNode(hasContentDescription("Recent video", substring = true)).assertDoesNotExist()
    }

    @Test fun inboxScrollPositionSurvivesResizing() = runComposeUiTest(500, 900) {
        val lib = seeded()
        (0 until 30).forEach { i ->
            seedInboxGroup(lib, "src$i", "c$i", "Channel $i", ContentType.VIDEO, listOf("ev$i"), newestAt = now - i * 1_000L)
        }
        var shell by mutableStateOf(testShell())
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasText("Channel 0"))
        onNodeWithTag("feed-inbox-list").performScrollToIndex(20)
        waitForIdle()
        waitUntilAtLeastOneExists(hasText("Channel 20"))
        shell = testShell(rail = true)
        waitForIdle()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-list"))
        waitUntilAtLeastOneExists(hasText("Channel 20"))
    }

    @Test fun tabSelectionSurvivesResizing() = runComposeUiTest {
        val lib = seeded(item("v1", "Recent video"))
        var shell by mutableStateOf(testShell())
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-mode-inbox") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        shell = testShell(rail = true)
        waitForIdle()
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").assertIsOn()
        onNodeWithTag("feed-mode-recent").assertIsOff()
        waitUntilAtLeastOneExists(hasText("All caught up"))
    }
}
