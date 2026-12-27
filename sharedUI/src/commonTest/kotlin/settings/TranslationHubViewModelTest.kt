package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationHubViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun theSectionSumsUpItsPagesAndChangesConsentAndSavedText() = runTest {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, inUse = true)
        val providers = FakeTranslationProviders(listOf(service), clock = { 7 })
        val histories = FakeTranslationHistories().apply { savedBytes.value = 9 }
        val usage = ProviderUsage("p", "Router", "m1", 3)
        val model = TranslationHubViewModel(providers, histories, FakeTranslationUsage(2, listOf(usage)))
        assertNull(model.state.value, "a page must not start as if there were no provider")
        assertEquals(TranslationHubState(listOf(service), HistorySummary(savedBytes = 9), 2, listOf(usage)), model.state.filterNotNull().first())
        model.allow("p", true)
        model.clearSavedText()
        val changed = model.state.filterNotNull().first { it.inUse?.ready == true && it.history.savedBytes == 0L }
        assertEquals(7, changed.inUse?.allowedAtMillis)
    }

    @Test fun aHistoryThatCannotBeReadLeavesTheRestOfTheSection() = runTest {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", inUse = true)
        val histories = FakeTranslationHistories().apply { failure = IllegalStateException("closed") }
        val model = TranslationHubViewModel(FakeTranslationProviders(listOf(service)), histories, FakeTranslationUsage(2))
        assertEquals(TranslationHubState(listOf(service), today = 2), model.state.filterNotNull().first())
    }
}
