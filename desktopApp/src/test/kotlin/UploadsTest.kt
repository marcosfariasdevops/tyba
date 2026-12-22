package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.TrayState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedPager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopNotifications
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class UploadsTest {
    private class RecordingFeed : FeedRepository {
        val refreshes = mutableListOf<Pair<RefreshMode, RefreshTrigger>>()

        override val updates: StateFlow<UpdatesState> = MutableStateFlow(UpdatesState())

        override fun items(filter: FeedFilter, limit: Int, text: String): Flow<List<FeedItem>> = emptyFlow()

        override fun pager(scope: CoroutineScope, limit: Int): FeedPager = error("unused")

        override suspend fun item(source: String, itemId: String): FeedItem? = null

        override suspend fun refresh(mode: RefreshMode, trigger: RefreshTrigger, onProgress: (RefreshProgress) -> Unit): RefreshResult = RefreshResult(0, emptyMap(), 0)

        override fun refreshLater(mode: RefreshMode, trigger: RefreshTrigger): Job? {
            refreshes += mode to trigger
            return null
        }

        override fun stopRefresh() = Unit

        override suspend fun refreshSubscription(source: String, creatorId: String): String? = null

        override val failureCauses: Flow<Map<SubKey, Throwable>> = emptyFlow()

        override fun hasFrequentChannels(): Flow<Boolean> = emptyFlow()

        override fun updateOverview(): Flow<List<SourceOverview>> = emptyFlow()

        override suspend fun channelUpdates(source: String): List<ChannelUpdate> = emptyList()

        override fun followedFamilies(): Flow<Set<FeedKind>> = emptyFlow()

        override fun subscriptionFamilies(): Flow<Map<FeedKind, Int>> = emptyFlow()

        override fun familiesByFollow(): Flow<Map<SubKey, Set<FeedKind>>> = emptyFlow()

        override fun subscriptionItemTypes(): Flow<Map<SubKey, Set<HeldType>>> = emptyFlow()

        override fun subscriptionFrequencies(): Flow<Map<SubKey, UploadFrequency>> = emptyFlow()

        override fun consumedFamilies(): Flow<Map<FeedKind, Int>> = emptyFlow()

        override fun consumedFamilies(now: () -> Long): Flow<Map<FeedKind, Int>> = emptyFlow()

        override suspend fun fetchMissingAvatars(): Int = 0

        override fun fetchMissingAvatarsLater(): Job = error("unused")

        override fun fetchAvatarsOnScreen(onScreen: List<Subscription>): Job? = null
    }

    @Test fun backgroundRefreshRunsWithNotificationsOffAndStopsWhenTurnedOff() = runTest {
        val graph = testGraph()
        graph.prefs.set(NewUploadsPref, false)
        graph.prefs.set(BackgroundRefreshPref, true)
        graph.prefs.set(BackgroundCheckPref, BackgroundCheck.HOUR_1)
        val feed = RecordingFeed()
        watchUploads(graph.prefs, feed, graph.device, backgroundScope, TrayState(), quiet = { true }, open = {})
        runCurrent()
        advanceTimeBy(60 * 60_000L)
        runCurrent()
        assertEquals(listOf(RefreshMode.SMART to RefreshTrigger.BACKGROUND), feed.refreshes)
        graph.prefs.set(BackgroundRefreshPref, false)
        runCurrent()
        advanceTimeBy(5 * 60 * 60_000L)
        runCurrent()
        assertEquals(1, feed.refreshes.size)
    }

    @Test fun changingTheBackgroundCheckIntervalReschedulesTheLoop() = runTest {
        val graph = testGraph()
        graph.prefs.set(NewUploadsPref, false)
        graph.prefs.set(BackgroundRefreshPref, true)
        graph.prefs.set(BackgroundCheckPref, BackgroundCheck.MIN_30)
        val feed = RecordingFeed()
        watchUploads(graph.prefs, feed, graph.device, backgroundScope, TrayState(), quiet = { true }, open = {})
        runCurrent()
        advanceTimeBy(30 * 60_000L)
        runCurrent()
        assertEquals(1, feed.refreshes.size)
        graph.prefs.set(BackgroundCheckPref, BackgroundCheck.HOURS_3)
        runCurrent()
        advanceTimeBy(30 * 60_000L + 1)
        runCurrent()
        assertEquals(1, feed.refreshes.size)
        advanceTimeBy(3 * 60 * 60_000L)
        runCurrent()
        assertEquals(2, feed.refreshes.size)
    }

    // why: AWT's balloons need its tray icon, which shows only while the window is hidden, and a native tray item has none
    @Test fun aSystemWithNoNotificationServicePostsFromTheAwtTrayOrNotAtAll() {
        assertEquals(DesktopNotifications.SERVICE, desktopNotifications(service = true, awtTray = false))
        assertEquals(DesktopNotifications.SERVICE, desktopNotifications(service = true, awtTray = true))
        assertEquals(DesktopNotifications.TRAY, desktopNotifications(service = false, awtTray = true))
        assertEquals(DesktopNotifications.NONE, desktopNotifications(service = false, awtTray = false))
    }

    @Test fun titlesReachGdbusAsQuotedStrings() {
        assertEquals("'[Live] it\\'s on'", gvariant("[Live] it's on"))
        assertEquals("'a\\\\b\\nc'", gvariant("a\\b\nc"))
    }

    @Test fun readsActionAndCloseSignals() {
        val sig = "/org/freedesktop/Notifications: org.freedesktop.Notifications.ActionInvoked (uint32 42, 'default')"
        assertEquals(42L to "open", parseNotificationSignal(sig))
        assertEquals(7L to "open", parseNotificationSignal("/x: org.freedesktop.Notifications.ActionInvoked (uint32 7, 'open')"))
        assertEquals(9L to null, parseNotificationSignal("/x: org.freedesktop.Notifications.NotificationClosed (uint32 9, uint32 2)"))
        assertNull(parseNotificationSignal("/x: org.freedesktop.Notifications.ActionInvoked (uint32 7, 'other')"))
    }

    @Test fun anActionOpensItsItemsOnceAndAClosedOneNothing() {
        val opened = mutableListOf<List<FeedItem>>()
        val targets = NotificationTargets { opened += it }
        val items = listOf<FeedItem>()
        targets.remember(5, items)
        targets.remember(6, items)
        targets.onLine("/x: org.freedesktop.Notifications.NotificationClosed (uint32 6, uint32 2)")
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 6, 'default')")
        assertEquals(0, opened.size)
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 5, 'default')")
        targets.onLine("/x: org.freedesktop.Notifications.ActionInvoked (uint32 5, 'default')")
        assertEquals(1, opened.size)
    }
}
