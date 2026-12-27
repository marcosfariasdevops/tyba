package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DraftProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderSave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val translationProviderModule: Module = module { viewModel { TranslationProviderViewModel(get()) } }

/** The saved providers, how far the [test] of a draft is, and why the last save was [refused]. A typed key goes straight to [TranslationProviders] and is never here. */
data class TranslationProviderState(val saved: List<SavedProvider> = emptyList(), val test: ProviderTest? = null, val refused: DraftProblem? = null) {
    val inUse: SavedProvider? get() = saved.firstOrNull { it.inUse }
    val testing: Boolean get() = test is ProviderTest.AskingModels || test is ProviderTest.AskingModel
}

/** The pages of the AI providers: the list, the form and its test. */
class TranslationProviderViewModel(private val providers: TranslationProviders) : ViewModel() {
    private val mutableState = MutableStateFlow(TranslationProviderState())
    val state: StateFlow<TranslationProviderState> = mutableState.asStateFlow()
    private var testing: Job? = null

    init {
        viewModelScope.launch { providers.saved.collect { saved -> mutableState.update { it.copy(saved = saved) } } }
    }

    fun save(draft: ProviderDraft) {
        viewModelScope.launch {
            when (val result = providers.save(draft)) {
                is ProviderSave.Refused -> mutableState.update { it.copy(refused = result.problem) }

                is ProviderSave.Saved -> {
                    // why: what a test said is about the draft before
                    stopTest()
                    mutableState.update { it.copy(refused = null) }
                }
            }
        }
    }

    fun delete(id: String) {
        stopTest()
        viewModelScope.launch { providers.delete(id) }
    }

    fun test(draft: ProviderDraft) {
        testing?.cancel()
        testing = viewModelScope.launch { providers.test(draft).collect { step -> mutableState.update { it.copy(test = step) } } }
    }

    /** Stops the test that runs, and forgets what the last one said. */
    fun stopTest() {
        testing?.cancel()
        mutableState.update { it.copy(test = null) }
    }

    fun dismissProblem() = mutableState.update { it.copy(refused = null) }
}
