package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.testChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testFailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testSubscriptionsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The subscriptions feature's ViewModels (docs/ui.md) over the repositories of an in-memory library: what each shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    private fun <T : ViewModel> T.tracked(): T = also { made += it }

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val beta = Subscription("rss", "https://h/beta", "Beta", lastError = "boom")
    private val db = testDatabase()
    private val library = testLibrary(db)

    private suspend fun seed() {
        db.subscriptions().upsert(alpha)
        db.subscriptions().upsert(beta)
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.subscriptions(handle: SavedStateHandle = SavedStateHandle()): SubscriptionsViewModel = testSubscriptionsViewModel(library, handle).tracked().also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun subscriptionsAreNullUntilLoaded() {
        assertNull(testSubscriptionsViewModel(library).tracked().uiState.value.subscriptions)
    }

    @Test fun listsTheSubscriptions() = runTest {
        seed()
        val vm = subscriptions()
        assertEquals(setOf("Alpha", "Beta"), vm.uiState.first { it.subscriptions != null }.subscriptions.orEmpty().map { it.name }.toSet())
    }

    @Test fun theUnsubscribeQuestionIsRestoredAndConfirmingRemovesTheChannel() = runTest {
        seed()
        val handle = SavedStateHandle()
        val vm = subscriptions(handle)
        vm.askUnsubscribe(alpha)
        assertEquals("Alpha", vm.uiState.first { it.unsubFor != null }.unsubFor?.name)
        val restored = subscriptions(handle.restored())
        val asked = restored.uiState.first { it.unsubFor != null }.unsubFor
        assertEquals("Alpha", asked?.name)
        restored.unsubscribe(checkNotNull(asked))
        assertEquals(listOf("Beta"), restored.uiState.first { it.subscriptions?.size == 1 }.subscriptions.orEmpty().map { it.name })
        assertNull(restored.uiState.value.unsubFor)
    }

    @Test fun theGroupsDialogTargetIsRestored() = runTest {
        seed()
        val handle = SavedStateHandle()
        subscriptions(handle).openGroups(listOf(alpha.key), null)
        val restored = subscriptions(handle.restored())
        assertEquals(listOf(SubKey("rss", "https://h/alpha")), restored.uiState.first { it.groupsFor != null }.groupsFor)
    }

    @Test fun theMediaLinksChipIsKeptOnlyWhileALinkExists() = runTest {
        seed()
        val vm = subscriptions()
        vm.setLinksOnly(true)
        vm.uiState.first { it.subscriptions != null }
        // why: with no media link the chip is not offered, so it must not keep hiding everything
        assertTrue(!vm.uiState.value.linksOnly)
    }

    @Test fun aGroupPickIsKeptWhileTheGroupExistsAndDropsOnceItGoes() = runTest {
        seed()
        val id = library.groups.create("Music")
        val vm = subscriptions()
        vm.uiState.first { it.choices != null }
        vm.selectScope(FeedFilter(groupId = id))
        assertEquals(id, vm.uiState.first { it.scope.selection.groupId == id }.scope.selection.groupId)
        library.groups.delete(id)
        assertNull(vm.uiState.first { it.scope.selection.groupId == null }.scope.selection.groupId)
    }

    @Test fun failedSubscriptionsListsOnlyTheFailedOnes() = runTest {
        seed()
        val vm = testFailedSubscriptionsViewModel(library).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals(listOf("Beta"), vm.uiState.first { it.failed != null }.failed.orEmpty().map { it.name })
        vm.askUnsubscribe(beta)
        assertEquals("Beta", vm.uiState.first { it.unsubFor != null }.unsubFor?.name)
    }

    @Test fun groupsOpenTheEditorAndRestoreIt() = runTest {
        val handle = SavedStateHandle()
        val vm = testGroupsViewModel(library, handle).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.openEditor(null)
        assertEquals(NEW_GROUP, vm.uiState.first { it.selected != null }.selected)
        val restored = testGroupsViewModel(library, handle.restored()).tracked()
        backgroundScope.launch { restored.uiState.collect {} }
        assertEquals(NEW_GROUP, restored.uiState.first { it.selected != null }.selected)
        restored.closeEditor()
        assertNull(restored.uiState.first { it.selected == null }.selected)
    }

    @Test fun deletingAGroupClosesItsEditor() = runTest {
        val id = library.groups.create("Music")
        val vm = testGroupsViewModel(library).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.openEditor(id)
        val group = vm.uiState.first { it.grouped?.userGroups?.any { g -> g.id == id } == true }.grouped!!.userGroups.first { it.id == id }
        vm.askDelete(group)
        assertEquals(id, vm.uiState.first { it.deleting != null }.deleting?.id)
        vm.delete(group)
        assertNull(vm.uiState.first { it.selected == null && it.deleting == null }.selected)
        assertTrue(library.groups.userGroups().first().none { it.id == id })
    }

    @Test fun aChannelFollowsItsSubscriptionAndTheSavedDialogs() = runTest {
        seed()
        val route = ChannelRoute("rss", "https://h/alpha", "Alpha")
        val handle = SavedStateHandle(mapOf("source" to route.source, "creatorId" to route.creatorId, "name" to route.name, "avatar" to route.avatar))
        val vm = testChannelViewModel(library, route, handle).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals("Alpha", vm.uiState.first { it.subscription != null }.subscription?.name)
        vm.askUnsubscribe(true)
        val restored = testChannelViewModel(library, route, handle.restored()).tracked()
        backgroundScope.launch { restored.uiState.collect {} }
        assertTrue(restored.uiState.first { it.confirmUnsub }.confirmUnsub)
        restored.unsubscribe()
        assertNull(restored.uiState.first { it.subscription == null && !it.confirmUnsub }.subscription)
    }

    @Test fun theViewButtonsPickIsStoredAndShownAsTheLayout() = runTest {
        val vm = subscriptions()
        assertEquals(LayoutScreen.SUBSCRIPTIONS.default, vm.uiState.value.density)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
    }

    @Test fun theChipsChannelsAreOpenedAndClosedInTheState() = runTest {
        seed()
        val id = library.groups.create("Music")
        val vm = subscriptions()
        val group = vm.uiState.first { s -> s.choices?.groups?.any { it.id == id } == true }.choices!!.groups.first { it.id == id }
        vm.inspect(ChipInspect.UserGroup(group))
        assertEquals(ChipInspect.UserGroup(group), vm.uiState.first { it.inspecting != null }.inspecting)
        vm.inspect(ChipInspect.AutoCategory("gaming"))
        assertEquals(ChipInspect.AutoCategory("gaming"), vm.uiState.first { it.inspecting is ChipInspect.AutoCategory }.inspecting)
        vm.inspect(null)
        assertNull(vm.uiState.first { it.inspecting == null }.inspecting)
    }

    @Test fun theNotificationModeOfAChannelIsStored() = runTest {
        seed()
        val vm = subscriptions()
        vm.setNotify(alpha, NotifyMode.ALWAYS)
        assertEquals(NotifyMode.ALWAYS, vm.uiState.first { s -> s.subscriptions?.firstOrNull { it.key == alpha.key }?.notify == NotifyMode.ALWAYS }.subscriptions.orEmpty().first { it.key == alpha.key }.notify)
    }

    @Test fun theSourcesAreInTheStateOfEveryList() = runTest {
        seed()
        assertEquals(emptyList(), subscriptions().uiState.first { it.sources.installed != null }.sources.installed)
        val failed = testFailedSubscriptionsViewModel(library).tracked()
        backgroundScope.launch { failed.uiState.collect {} }
        assertEquals(emptyList(), failed.uiState.first { it.sources.installed != null }.sources.installed)
        val groups = testGroupsViewModel(library).tracked()
        backgroundScope.launch { groups.uiState.collect {} }
        assertEquals(emptyList(), groups.uiState.first { it.sources.installed != null }.sources.installed)
    }

    @Test fun aChannelPageHoldsItsTabsItsLayoutAndTheGroupsOfTheSubscribeDialog() = runTest {
        val route = ChannelRoute("rss", "https://h/alpha", "Alpha")
        val id = library.groups.create("Music")
        val vm = testChannelViewModel(library, route).tracked()
        backgroundScope.launch { vm.uiState.collect {} }
        assertNull(vm.uiState.first { it.density == LayoutScreen.CHANNEL.default }.grouped)
        vm.showSubscribe(true)
        assertTrue(vm.uiState.first { it.grouped != null }.grouped!!.userGroups.any { it.id == id })
        vm.subscribe(CreatorRef(route.creatorId, "Alpha", null), setOf(id), emptyList())
        assertEquals("Alpha", vm.uiState.first { it.subscription != null }.subscription?.name)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
    }
}
