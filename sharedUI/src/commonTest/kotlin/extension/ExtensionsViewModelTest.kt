package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionExtensionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** ExtensionsViewModel over the in-memory library (docs/ui.md): the open page and extension live in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionsViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle(), graph: TestGraph = testGraph()): ExtensionsViewModel = sectionExtensionsViewModel(graph, handle).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    @Test fun installedIsNullUntilTheFirstQueryAnswers() {
        assertNull(sectionExtensionsViewModel(testGraph()).also { made += it }.uiState.value.installed)
    }

    @Test fun theOpenPageAndExtensionAreRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.openPage(ExtPage.REPOS)
        vm.openExtension("tube")
        val state = viewModel(handle.restored()).uiState.first { it.installed != null }
        assertEquals(ExtPage.REPOS, state.page)
        assertEquals("tube", state.openId)
    }

    @Test fun closingGoesBackToTheEntryPage() = runTest {
        val vm = viewModel()
        vm.openPage(ExtPage.ADD)
        vm.openExtension("tube")
        vm.openPage(null)
        vm.openExtension(null)
        val state = vm.uiState.first { it.installed != null }
        assertNull(state.page)
        assertNull(state.openId)
    }

    @Test fun aSecretTheStoreRefusesIsNamedWithTheReasonUntilOneIsStored() = runTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        val manifest = """{"id":"tube","name":"Tube","version":"1","minApi":"2.0.0","audience":"general","domains":[],"capabilities":[],"settings":[{"key":"password","type":"secret","title":"Password"}]}"""
        graph.db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
        graph.db.extensions().upsertInstalled(InstalledExtension("tube", "https://r/index.json", "Tube", "1", manifest, "", "sig", 0))
        val vm = viewModel(graph = graph)
        vm.openExtension("tube")
        vault.available = false
        vault.failure = SecretFailure.LOCKED
        vm.setSecret("tube", "password", "hunter2")
        assertEquals(mapOf("password" to SecretFailure.LOCKED), vm.uiState.first { it.extension?.refusedSecrets?.isNotEmpty() == true }.extension?.refusedSecrets)
        assertNull(graph.prefs.prefValue(extensionSecretPref("tube", "password")))
        vault.available = true
        vm.setSecret("tube", "password", "hunter2")
        assertEquals(setOf("password"), vm.uiState.first { it.extension?.refusedSecrets?.isEmpty() == true && it.extension.secrets.isNotEmpty() }.extension?.secrets)
        assertEquals("hunter2", graph.prefs.prefValue(extensionSecretPref("tube", "password")))
    }

    @Test fun theSearchTriggerIsStoredAndShownBack() = runTest {
        val vm = viewModel()
        vm.setSearchTrigger(":")
        assertEquals(":", vm.uiState.first { it.keys.trigger == ":" }.keys.trigger)
    }

    @Test fun theSourceOrderIsStoredAndShownBack() = runTest {
        val vm = viewModel()
        vm.setSourceOrder(listOf("b", "a"))
        // why: the order shown puts the stored sources first, then RSS and any installed source not placed yet
        val shown = vm.uiState.first { it.sourceOrder?.take(2) == listOf("b", "a") }.sourceOrder
        assertEquals(listOf("b", "a", RSS_SOURCE), shown?.take(3))
    }
}
