package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeedState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val translationHubModule: Module = module { viewModel { TranslationHubViewModel(get(), get(), get(), get()) } }

/** What the AI section and its own pages sum up: the providers, the history, the requests of today and of the last 30 days, and what a test of this device said. */
data class TranslationHubState(val providers: List<SavedProvider> = emptyList(), val history: HistorySummary = HistorySummary(), val today: Int = 0, val usage: List<ProviderUsage> = emptyList(), val speed: DeviceSpeedState = DeviceSpeedState()) {
    /** The providers that translate something. */
    val translating: List<SavedProvider> get() = providers.filter { it.inUse }

    /** The providers that text goes to: those that translate, and the server that turns a sentence into a list. */
    val asked: List<SavedProvider> get() = providers.filter { it.inUse || it.assists }

    /** Whether all that is translated is translated on this device, which counts nothing. */
    val onlyHere: Boolean get() = translating.isNotEmpty() && translating.all { it.device != null }
}

/** The AI section of Settings, with its pages for what is translated, usage and privacy. */
class TranslationHubViewModel(private val providers: TranslationProviders, private val histories: TranslationHistories, usage: TranslationUsage, private val speed: DeviceSpeed) : ViewModel() {
    // why: what cannot be read counts as nothing until the page opens again, and the settings beside it stay in use
    private val history = histories.summary().catch { emit(HistorySummary()) }
    private val days = usage.lastDays().catch { emit(emptyList()) }

    /** Null until everything it sums up was read, so the page does not start as if there were no provider. */
    val state: StateFlow<TranslationHubState?> = combine(providers.saved, history, usage.today, days, speed.state, ::TranslationHubState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Allows text to go to the outside service [id], or takes that back. */
    fun allow(id: String, allowed: Boolean) {
        viewModelScope.launch { providers.allow(id, allowed) }
    }

    /** Has the provider [id], or nobody for null, translate [fields] as they show when [automatic], else on demand; [allow] first lets text go to it. */
    fun choose(id: String?, fields: Collection<TranslatedField>, automatic: Boolean, allow: Boolean = false) {
        viewModelScope.launch {
            if (allow && id != null) providers.allow(id, true)
            providers.choose(id, fields, automatic)
        }
    }

    /** Finds out how long this device takes for the subtitles of an episode. */
    fun testDevice() = speed.test()

    fun clearSavedText() {
        viewModelScope.launch { histories.clearSavedText() }
    }
}
