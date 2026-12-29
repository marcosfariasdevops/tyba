package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ReviewRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.SyncReviewNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.AppliedChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedRecoveryNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.appliedLabels
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddMemberScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SuggestedLinksDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.SmartEditorStart
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.SmartPlaylistEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.SmartPlaylistEditorViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.HiddenWordsSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.RemovedPage
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestGroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testFailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testGroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.ChannelsList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, "SFW toggle": every list of follows goes through the gate. Blur keeps the row and says its name nowhere, also not to a screen reader; Hide leaves it out and says how many rows it left out. */
@OptIn(ExperimentalTestApi::class)
class SfwFollowsTest : UiTest() {
    private val adult = Subscription("hub", "secret", "Secret work", avatar = "https://h/secret.jpg", lastError = "boom", kind = SubscriptionKind.SERIES)
    private val plain = Subscription("hub", "open", "Open channel", lastError = "boom")
    private val other = Subscription("other", "too", "Open too")
    private val db = testDatabase()
    private val graph = testGraph(db)
    private val ratings = mapOf(adult.key to ContentRating.EROTICA)
    private var gate by mutableStateOf(ContentGate(followRatings = ratings))

    private val secret = hasText("Secret", substring = true) or hasContentDescription("Secret", substring = true)
    private val dots = hasText("••••", substring = true)
    private val note = hasTestTag("gate-left-out")

    private fun ComposeUiTest.count(matcher: SemanticsMatcher) = onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) = waitUntil(timeoutMillis = 30_000) { count(matcher) > 0 }

    private fun follow(vararg subs: Subscription) = runBlocking { db.subscriptions().insertIgnore(subs.toList()) }

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) { CompositionLocalProvider(LocalContentGate provides gate) { Column { content() } } }
    }

    /** Draws [content], [reach]es its list and sees that with SFW mode off it names the follow and leaves nothing out; then turns SFW mode on in [style]. */
    private fun ComposeUiTest.under(style: SfwStyle, reach: ComposeUiTest.() -> Unit, content: @Composable () -> Unit) {
        follow(adult, plain, other)
        show(content)
        reach()
        waitForNode(secret)
        assertEquals(0, count(note), "SFW mode is off")
        gate = sfw(style)
        waitForIdle()
        assertEquals(0, count(secret), "the follow is named")
    }

    private fun sfw(style: SfwStyle) = ContentGate(sfwMode = true, style = style, adultSources = setOf("adult"), storedAdultSources = setOf("adult"), followRatings = ratings)

    private fun masks(reach: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) = runComposeUiTest(1000, 2400) {
        under(SfwStyle.BLUR, reach, content)
        waitForNode(dots)
        assertEquals(0, count(note), "a blurred row stays")
    }

    private fun leavesOut(reach: ComposeUiTest.() -> Unit = {}, content: @Composable () -> Unit) = runComposeUiTest(1000, 2400) {
        under(SfwStyle.HIDE, reach, content)
        waitForNode(note)
        assertEquals(0, count(dots), "a hidden row is still there")
        onNodeWithText("1 entry is hidden by SFW mode or the age limit.", useUnmergedTree = true).assertExists()
    }

    private fun link(): Unit = runBlocking {
        follow(adult, plain)
        graph.mediaLinkRepository.newMediaLink(adult.asMember(), plain.asMember())
    }

    private fun grouped(): Long = runBlocking {
        follow(adult, plain)
        graph.groups.create("Mine", members = listOf(adult.key, plain.key))
    }

    private val subscriptions: @Composable () -> Unit = { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = remember { testSubscriptionsViewModel(graph) }) }

    @Test fun subscriptionsMask() = masks(content = subscriptions)

    @Test fun subscriptionsLeaveOut() = leavesOut(content = subscriptions)

    @Test fun aMediaLinkIsMaskedForOneOfItsMembers() {
        link()
        masks(content = subscriptions)
    }

    @Test fun aListOnlyOfHiddenFollowsSaysWhy() = runComposeUiTest(1000, 900) {
        follow(adult)
        gate = sfw(SfwStyle.HIDE)
        show(subscriptions)
        waitForNode(hasTestTag("gate-empty"))
    }

    private val failed: @Composable () -> Unit = { FailedSubscriptionsScreen({}, remember { testFailedSubscriptionsViewModel(graph) }) }

    @Test fun failedSubscriptionsMask() = masks(content = failed)

    @Test fun failedSubscriptionsLeaveOut() = leavesOut(content = failed)

    private val groups: @Composable () -> Unit = { GroupsScreen(onBack = {}, viewModel = remember { testGroupsViewModel(graph) }) }

    @Test fun aGroupCountsOnlyTheChannelsItShows() = runComposeUiTest(1000, 900) {
        grouped()
        show(groups)
        waitForNode(hasText("2 channels", substring = true))
        gate = sfw(SfwStyle.HIDE)
        waitForNode(hasText("1 channel"))
        assertEquals(0, count(hasText("2 channels", substring = true)))
    }

    private val editor: @Composable () -> Unit = { TestGroupEditor(graph, remember { GroupDraft(null) }, onDone = {}) }

    @Test fun theGroupEditorMasks() = masks(content = editor)

    @Test fun theGroupEditorLeavesOut() = leavesOut(content = editor)

    @Test fun savingAGroupKeepsTheMembersTheGateHides() = runComposeUiTest(1000, 1600) {
        val id = grouped()
        gate = sfw(SfwStyle.HIDE)
        val draft = GroupDraft(id)
        show { TestGroupEditor(graph, draft, onDone = {}) }
        waitForNode(note)
        runBlocking { draft.save(graph.groups) }
        assertEquals(setOf(adult.key, plain.key), runBlocking { graph.groups.grouped().first() }.members.filter { it.groupId == id }.map { SubKey(it.source, it.creatorId) }.toSet())
    }

    private val chips: @Composable () -> Unit = {
        val grouped by remember { graph.groups.grouped() }.collectAsState(null)
        grouped?.groups?.firstOrNull()?.let { ChipChannelsDialog(grouped, emptyMap(), ChipInspect.UserGroup(it), onDismiss = {}, onManage = {}) }
    }

    @Test fun theChannelsOfAChipMask() {
        grouped()
        masks(content = chips)
    }

    @Test fun theChannelsOfAChipLeaveOut() {
        grouped()
        leavesOut(content = chips)
    }

    private val recovery: @Composable () -> Unit = {
        FeedRecoveryNotices(listOf(adult, plain).associate { it.key to TunnelDownException("down") }, listOf(adult, plain), { _, _ -> }, graph.extensions, graph.device)
    }

    @Test fun theFeedsFailureNoticesMask() = masks(content = recovery)

    @Test fun theFeedsFailureNoticesLeaveOut() = leavesOut(content = recovery)

    private val choices: @Composable () -> Unit = {
        appliedLabels(listOf(AppliedChoice.Channel("hub/${adult.creatorId}"), AppliedChoice.Channel("hub/${plain.creatorId}")), emptyList(), emptyList(), listOf(adult, plain)).forEach { Text(it) }
    }

    @Test fun theFeedsChipsMask() = masks(content = choices)

    // why: the chip is the only way to take its choice back
    @Test fun theFeedKeepsTheChipOfAHiddenFollowMasked() = runComposeUiTest {
        under(SfwStyle.HIDE, {}, choices)
        waitForNode(dots)
    }

    private val smart: @Composable () -> Unit = {
        SmartPlaylistEditor(null, {}, {}, remember { SmartPlaylistEditorViewModel(graph.playlistRepository, graph.groups, SavedStateHandle(), SmartEditorStart(null)).apply { setAllChannels(false) } })
    }

    @Test fun theSmartPlaylistEditorMasks() = masks(content = smart)

    @Test fun theSmartPlaylistEditorLeavesOut() = leavesOut(content = smart)

    private val linkPicker: @Composable () -> Unit = { AddToMediaLinkScreen(other.asMember(), wide = true) {} }

    @Test fun theMediaLinkPickerMasksALink() {
        link()
        masks(content = linkPicker)
    }

    @Test fun theMediaLinkPickerLeavesALinkOutOnceEveryMemberIsHidden() {
        val twin = Subscription("adult", "twin", "Secret twin")
        follow(adult, twin)
        runBlocking { graph.mediaLinkRepository.newMediaLink(adult.asMember(), twin.asMember()) }
        leavesOut(content = linkPicker)
    }

    @Test fun aNewMediaLinkOfABlurredFollowNamesItNowhereAlsoNotInItsSearch() = runComposeUiTest(1000, 1200) {
        follow(adult, plain, other)
        gate = sfw(SfwStyle.BLUR)
        show { AddToMediaLinkScreen(adult.asMember(), wide = true) {} }
        waitForNode(hasTestTag("link-picker-new"))
        onNodeWithTag("link-picker-new").performClick()
        waitForNode(hasTestTag("link-picker-search"))
        waitForIdle()
        assertEquals(0, count(secret))
    }

    private val addMember: @Composable () -> Unit = {
        AddMemberScreen(MediaLinkView(MediaLink(1, "", createdAtMillis = 1), listOf(MemberView(MediaLinkMember(1, "x", SubscriptionKind.CHANNEL, "y", "y"), null))), wide = true) {}
    }

    @Test fun addingAMemberMasksTheFollows() = masks(content = addMember)

    @Test fun addingAMemberLeavesFollowsOut() = leavesOut(content = addMember)

    // why: the page's gate is live, and a follow of an extension with a named adult source is only known as adult by its stored id
    @Test fun addingAMemberFromAMediaLinksPageJudgesTheFollowsAsStored() = runComposeUiTest(1000, 1200) {
        follow(Subscription("named", "s", "Secret channel"), plain)
        gate = ContentGate(sfwMode = true, storedAdultSources = setOf("named")).livePage()
        show(addMember)
        waitForNode(dots)
        assertEquals(0, count(secret))
        gate = gate.copy(style = SfwStyle.HIDE)
        waitForNode(note)
        assertEquals(0, count(secret) + count(dots))
    }

    @Test fun aSearchResultIsJudgedByItsOwnRatingAsAMember() {
        val work = Item("w", ContentType.COMIC, "Secret work", "u", contentRating = ContentRating.EROTICA, kind = ItemKind.SERIES)
        val video = Item("v", ContentType.VIDEO, "V", "u", creator = CreatorRef("c", "Secret maker"), contentRating = ContentRating.EROTICA)
        listOf(work, video).forEach { item ->
            val member = checkNotNull(SourcedItem("hub", item).asMember())
            assertEquals(member.name, ContentGate().nameOf(member))
            assertEquals(member.name.masked(), sfw(SfwStyle.BLUR).nameOf(member))
            assertEquals(ContentVisibility.HIDE, sfw(SfwStyle.HIDE).visibility(member.key, member.rating))
        }
    }

    private val suggestions: @Composable () -> Unit = {
        val episode = FeedItem("other", "e", "open", "Open channel", ContentType.VIDEO, "Secret episode", "u")
        val same = LinkSuggestion(adult, plain.copy(source = "other", name = "Secret twin"), SuggestionEvidence.SameVideos(listOf(episode to episode)))
        SuggestedLinksDialog(listOf(same, LinkSuggestion(plain, other, SuggestionEvidence.SimilarTitles(null))), InstalledSources(), {}, {})
    }

    private val openMatches: ComposeUiTest.() -> Unit = {
        waitForNode(hasText("Show", substring = true))
        onAllNodesWithText("Show", substring = true).onFirst().performClick()
        waitForNode(hasText("Secret episode", substring = true))
    }

    @Test fun suggestedLinksMaskBothSidesAndTheirMatches() = masks(openMatches, suggestions)

    @Test fun suggestedLinksLeaveOut() = leavesOut(openMatches, suggestions)

    private val cadences: @Composable () -> Unit = { remember { testSettingsModel(graph) }.let { ChannelsList("hub", "Hub", it::channelUpdates, it::now) {} } }

    @Test fun theChannelsOfASourcesUpdatesMask() = masks(content = cadences)

    @Test fun theChannelsOfASourcesUpdatesLeaveOut() = leavesOut(content = cadences)

    private val review: @Composable () -> Unit = {
        val rows = listOf(
            ReviewRow(SyncType.SUBSCRIPTIONS, RowKey("subscriptions", "1"), "me", "Secret work", "hub", null, "secret"),
            ReviewRow(SyncType.SUBSCRIPTIONS, RowKey("subscriptions", "2"), "me", "Open channel", "hub", null, "open"),
            ReviewRow(SyncType.SUBSCRIPTIONS, RowKey("user_groups", "3"), "me", "My group"),
        )
        SyncReviewNotices(rows, { it }, {}, {})
    }

    private val openReview: ComposeUiTest.() -> Unit = { onNodeWithTag("sync-review-open-subscriptions").performClick() }

    @Test fun theSyncReviewMasks() = masks(openReview, review)

    @Test fun theSyncReviewLeavesOut() = leavesOut(openReview, review)

    private val hiddenChannels: @Composable () -> Unit = { SettingsPage { HiddenWordsSettings(remember { testSettingsModel(graph) }) } }

    private fun hideChannels() = runBlocking { graph.prefs.set(HiddenChannelsPref, listOf(HiddenChannel("adult", "s", "Secret channel"), HiddenChannel("hub", "open", "Open channel"))) }

    @Test fun hiddenChannelsMask() {
        hideChannels()
        masks(content = hiddenChannels)
    }

    @Test fun hiddenChannelsLeaveOut() {
        hideChannels()
        leavesOut(content = hiddenChannels)
    }

    private val removed: @Composable () -> Unit = { RemovedPage(remember { testSettingsModel(graph) }) {} }

    private fun removeDownloads() = runBlocking {
        graph.prefs.set(RemovedDownloadsPref, listOf(RemovedDownload("hub", "1", "Secret video", "Secret maker", 1, contentRating = ContentRating.EROTICA), RemovedDownload("hub", "2", "Open video", "Open channel", 2)))
    }

    @Test fun removedDownloadsMask() {
        removeDownloads()
        masks(content = removed)
    }

    @Test fun removedDownloadsLeaveOut() {
        removeDownloads()
        leavesOut(content = removed)
    }
}
