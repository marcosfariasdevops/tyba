package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeysUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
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
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** MediaLinkPickerViewModel (ADR 0006, docs/ui.md) over the in-memory repositories of testLibrary(). */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaLinkPickerViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun made(library: Library) = MediaLinkPickerViewModel(
        library.mediaLinkRepository,
        library.subscriptions,
        library.browse,
        InstalledSourcesUseCase(library.extensions, library.prefs),
        SearchKeysUseCase(library.prefs, library.browse),
    ).also { made += it }

    private fun TestScope.viewModel(library: Library) = made(library).also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun theLinksAndSubscriptionsAreNullUntilLoaded() {
        val vm = made(testLibrary())
        assertNull(vm.uiState.value.links)
        assertNull(vm.uiState.value.subscriptions)
    }

    @Test fun anEmptyLibraryOffersNoLinksAndNoSubscriptions() = runTest {
        val state = viewModel(testLibrary()).uiState.first { it.links != null }
        assertTrue(state.links?.links.orEmpty().isEmpty())
        assertEquals(emptyList(), state.subscriptions)
    }

    @Test fun aChannelOrATypedSeriesKeepsItsType() = runTest {
        val events = viewModel(testLibrary()).events
        val channel = NewMember(MemberKey("s", SubscriptionKind.CHANNEL, "c"), "C")
        assertSame(channel, events.typed(channel))
        val series = NewMember(MemberKey("s", SubscriptionKind.SERIES, "w"), "W", type = ContentType.COMIC)
        assertSame(series, events.typed(series))
    }

    @Test fun twoMembersMakeAMediaLink() = runTest {
        val library = testLibrary()
        val vm = viewModel(library)
        val a = NewMember(MemberKey("s", SubscriptionKind.CHANNEL, "a"), "A")
        val b = NewMember(MemberKey("t", SubscriptionKind.CHANNEL, "b"), "B")
        val id = vm.events.newLink(a, b)
        val link = vm.uiState.first { s -> s.links?.links.orEmpty().any { it.id == id } }.links?.links.orEmpty().single()
        assertEquals(setOf(a.key, b.key), link.keys.toSet())
    }
}
