package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationUsage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val translationHubModule: Module = module { viewModel { TranslationHubViewModel(get(), get(), get()) } }

/** What the AI section and its own pages sum up: the providers, the history, the requests of today and of the last 30 days. */
data class TranslationHubState(val providers: List<SavedProvider> = emptyList(), val history: HistorySummary = HistorySummary(), val today: Int = 0, val usage: List<ProviderUsage> = emptyList()) {
    val inUse: SavedProvider? get() = providers.firstOrNull { it.inUse }
}

/** The AI section of Settings, with its pages for what is translated, usage and privacy. */
class TranslationHubViewModel(private val providers: TranslationProviders, private val histories: TranslationHistories, usage: TranslationUsage) : ViewModel() {
    // why: what cannot be read counts as nothing until the page opens again, and the settings beside it stay in use
    private val history = histories.summary().catch { emit(HistorySummary()) }
    private val days = usage.lastDays().catch { emit(emptyList()) }

    /** Null until everything it sums up was read, so the page does not start as if there were no provider. */
    val state: StateFlow<TranslationHubState?> = combine(providers.saved, history, usage.today, days, ::TranslationHubState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Allows text to go to the outside service [id], or takes that back. */
    fun allow(id: String, allowed: Boolean) {
        viewModelScope.launch { providers.allow(id, allowed) }
    }

    fun clearSavedText() {
        viewModelScope.launch { histories.clearSavedText() }
    }
}
