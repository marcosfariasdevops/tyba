package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryFacets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val translationHistoryModule: Module = module { viewModel { TranslationHistoryViewModel(get()) } }

/** The [page] of the history that [filter] finds, what it can be filtered by, and the entry [opened], which the page may not hold. */
data class TranslationHistoryState(
    val page: HistoryPage = HistoryPage(emptyList(), 0, 0),
    val facets: HistoryFacets = HistoryFacets(),
    val filter: TranslationFilter = TranslationFilter(),
    val opened: TranslationHistory? = null,
    val loading: Boolean = true,
    /** The history could not be read, or changed. */
    val failed: Boolean = false,
)

/** The history of translations. It follows the database, so what is translated meanwhile shows without a reload. */
class TranslationHistoryViewModel(private val histories: TranslationHistories) : ViewModel() {
    /** What the page shows; another [attempt] reads it again after an error. */
    private data class Ask(val filter: TranslationFilter = TranslationFilter(), val limit: Int = PAGE_SIZE, val attempt: Int = 0)

    private val ask = MutableStateFlow(Ask())
    private val opened = MutableStateFlow<String?>(null)
    private val mutableState = MutableStateFlow(TranslationHistoryState())
    val state: StateFlow<TranslationHistoryState> = mutableState.asStateFlow()

    init {
        val attempts = ask.map { it.attempt }.distinctUntilChanged()
        follow(ask, { histories.page(it.filter, limit = it.limit) }) { copy(page = it, loading = false, failed = false) }
        follow(attempts, { histories.facets() }) { copy(facets = it) }
        follow(attempts, { opened.entry() }) { copy(opened = it) }
    }

    fun setFilter(filter: TranslationFilter) {
        if (filter == state.value.filter) return
        mutableState.update { it.copy(filter = filter, page = it.page.copy(entries = emptyList()), loading = true) }
        ask.update { it.copy(filter = filter, limit = PAGE_SIZE) }
    }

    fun loadMore() {
        if (state.value.page.hasMore) ask.update { it.copy(limit = state.value.page.entries.size + PAGE_SIZE) }
    }

    /** Shows the entry [id] beside the list, or none. */
    fun open(id: String?) {
        opened.value = id
    }

    fun retry() {
        mutableState.update { it.copy(loading = true, failed = false) }
        ask.update { it.copy(attempt = it.attempt + 1) }
    }

    fun delete(id: String) = change { histories.delete(id) }

    fun clear() = change { histories.clear() }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<String?>.entry(): Flow<TranslationHistory?> = flatMapLatest { if (it == null) flowOf(null) else histories.entry(it) }

    /** Keeps the state on what [read] gives for each of [keys]; an error shows until the page is read again. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <K, T> follow(keys: Flow<K>, read: (K) -> Flow<T>, apply: TranslationHistoryState.(T) -> TranslationHistoryState) {
        viewModelScope.launch {
            keys.flatMapLatest { key ->
                read(key).map { value -> { now: TranslationHistoryState -> now.apply(value) } }.catch { emit { now -> now.copy(loading = false, failed = true) } }
            }.collect { mutableState.update(it) }
        }
    }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(failed = true) }
            }
        }
    }
}

private const val PAGE_SIZE = 50
