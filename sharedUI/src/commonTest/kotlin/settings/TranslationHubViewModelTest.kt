package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationHubViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun theSectionSumsUpItsPagesAndChangesConsentAndSavedText() = runTest {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, translates = TranslatedField.entries.toSet())
        val providers = FakeTranslationProviders(listOf(service), clock = { 7 })
        val histories = FakeTranslationHistories().apply { savedBytes.value = 9 }
        val usage = ProviderUsage("p", "Router", "m1", 3)
        val model = TranslationHubViewModel(providers, histories, FakeTranslationUsage(2, listOf(usage)), FakeDeviceSpeed())
        assertNull(model.state.value, "a page must not start as if there were no provider")
        assertEquals(TranslationHubState(listOf(service), HistorySummary(savedBytes = 9), 2, listOf(usage)), model.state.filterNotNull().first())
        model.allow("p", true)
        model.clearSavedText()
        val changed = model.state.filterNotNull().first { it.translating.singleOrNull()?.ready == true && it.history.savedBytes == 0L }
        assertEquals(7, changed.translating.single().allowedAtMillis)
    }

    @Test fun aServiceIsAllowedBeforeItTranslatesWhatItIsChosenFor() = runTest {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true)
        val providers = FakeTranslationProviders(listOf(service), clock = { 7 })
        val model = TranslationHubViewModel(providers, FakeTranslationHistories(), FakeTranslationUsage(0), FakeDeviceSpeed())
        model.choose("p", listOf(TranslatedField.TITLE), automatic = false, allow = true)
        assertEquals(service.copy(allowedAtMillis = 7, translates = setOf(TranslatedField.TITLE)), providers.saved.value.single())
        assertEquals(mapOf(TranslatedField.TITLE to false), providers.automatics.toMap())
        model.choose(null, listOf(TranslatedField.TITLE), automatic = false)
        assertEquals(emptySet(), providers.saved.value.single().translates)
    }

    @Test fun onlyHereIsWhileThisDeviceAloneTranslates() {
        val here = SavedProvider("device", "This device", "", "TinyTranslate", translates = setOf(TranslatedField.TITLE), device = OnDevice("pt-BR", DeviceFiles.READY))
        val home = SavedProvider("p", "Home", "http://127.0.0.1/v1", "m1")
        assertTrue(TranslationHubState(listOf(here, home)).onlyHere)
        assertFalse(TranslationHubState(listOf(here, home.copy(translates = setOf(TranslatedField.DESCRIPTION)))).onlyHere)
        assertFalse(TranslationHubState(listOf(home)).onlyHere)
    }

    @Test fun aTestOfThisDeviceIsPartOfTheSection() = runTest {
        val speed = FakeDeviceSpeed()
        val model = TranslationHubViewModel(FakeTranslationProviders(), FakeTranslationHistories(), FakeTranslationUsage(0), speed)
        model.testDevice()
        assertTrue(model.state.filterNotNull().first { it.speed.runs }.speed.runs)
        speed.state.value = DeviceSpeedState(episode = 20.seconds)
        assertEquals(20.seconds, model.state.filterNotNull().first { !it.speed.runs }.speed.episode)
    }

    @Test fun aHistoryThatCannotBeReadLeavesTheRestOfTheSection() = runTest {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", translates = TranslatedField.entries.toSet())
        val histories = FakeTranslationHistories().apply { failure = IllegalStateException("closed") }
        val model = TranslationHubViewModel(FakeTranslationProviders(listOf(service)), histories, FakeTranslationUsage(2), FakeDeviceSpeed())
        assertEquals(TranslationHubState(listOf(service), today = 2), model.state.filterNotNull().first())
    }
}
