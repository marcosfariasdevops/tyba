package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryFacets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.Retranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

internal val translationHistoryModule: Module = module {
    viewModel { params -> TranslationHistoryViewModel(get(), get(), get<ExtensionRepository>()::installed, get(), params.getOrNull() ?: TranslationHistoryRoute(), get(Clock)) }
}

/** The Koin parameters of the [TranslationHistoryViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
fun translationHistoryParameters(route: TranslationHistoryRoute): ParametersDefinition = { parametersOf(route) }

/** The entry [id] that is being translated again, or was not, for the reason [failure]. */
data class Again(val id: String, val failure: TranslationFailure? = null)

/** The [page] of the history that [filter] finds, what it can be filtered by, and the entry [opened], which the page may not hold. */
data class TranslationHistoryState(
    val today: LocalDate,
    val page: HistoryPage = HistoryPage(emptyList(), 0, 0),
    val facets: HistoryFacets = HistoryFacets(),
    val filter: HistoryFilter = HistoryFilter(),
    val order: HistoryOrder = HistoryOrder.NEWEST,
    /** The filters as the editor holds them while it is open; the list changes once they are applied. */
    val draft: HistoryFilter? = null,
    /** How many entries [draft] finds; null until they are counted. */
    val draftCount: Int? = null,
    /** The id of [opened], from before its entry is read. */
    val openedId: String? = null,
    val opened: TranslationHistory? = null,
    val again: Again? = null,
    /** Null until they are read, when nothing can be said of a key yet. */
    val providers: List<SavedProvider>? = null,
    val extensions: List<InstalledExtension> = emptyList(),
    val loading: Boolean = true,
    /** The history could not be read, or changed. */
    val failed: Boolean = false,
)

/** What a person does on the page of the history. */
interface TranslationHistoryEvents {
    /** Finds [query] in the titles, once the person stops typing. */
    fun search(query: String)
    fun order(order: HistoryOrder)
    fun applyFilter(filter: HistoryFilter)

    /** Opens the editor of the filters with the ones in use. */
    fun editFilters()
    fun draft(filter: HistoryFilter)
    fun applyDraft()
    fun closeFilters()
    fun loadMore()

    /** Shows the entry [id], or none. */
    fun open(id: String?)
    fun retry()
    fun delete(id: String)
    fun clear()

    /** Asks for the text of the entry [id] once more, and shows the new one if the person is still there. */
    fun translateAgain(id: String)
    fun stopTranslating()
}

/** The history of translations. It follows the database, so what is translated meanwhile shows without a reload. */
class TranslationHistoryViewModel(
    private val histories: TranslationHistories,
    providers: TranslationProviders,
    installed: () -> Flow<List<InstalledExtension>>,
    private val handle: SavedStateHandle,
    route: TranslationHistoryRoute,
    private val clock: () -> Long,
    private val zone: TimeZone = systemTimeZone(),
) : ViewModel(),
    TranslationHistoryEvents {
    /** What the page shows; another [attempt] reads it again after an error. */
    private data class Ask(val filter: TranslationFilter = TranslationFilter(), val order: HistoryOrder = HistoryOrder.NEWEST, val limit: Int = PAGE_SIZE, val attempt: Int = 0)

    private val today: LocalDate get() = localDateOf(clock(), zone)
    private val ask = MutableStateFlow(Ask())
    private val opened = MutableStateFlow((if (OPENED in handle) handle.get<String>(OPENED) else route.entry)?.ifEmpty { null })
    private val drafts = MutableStateFlow<HistoryFilter?>(null)
    private val mutableState = MutableStateFlow(TranslationHistoryState(today, openedId = opened.value))
    val state: StateFlow<TranslationHistoryState> = mutableState.asStateFlow()
    private var typing: Job? = null
    private var request: Job? = null

    init {
        val attempts = ask.map { it.attempt }.distinctUntilChanged()
        follow(ask, { histories.page(it.filter, it.order, it.limit) }) { copy(page = it, today = this@TranslationHistoryViewModel.today, loading = false, failed = false) }
        follow(attempts, { histories.facets() }) { copy(facets = it) }
        follow(combine(attempts, opened) { _, id -> id }, { it.entry() }) { found ->
            // why: an entry can be deleted while it is open, here or with the whole history
            if (found == null || found.id == openedId) copy(opened = found, openedId = found?.id) else this
        }
        follow(drafts, { draft -> if (draft == null) flowOf(null) else histories.count(draft.asked()) }) { copy(draftCount = it) }
        follow(attempts, { providers.saved }) { copy(providers = it) }
        follow(attempts, { installed() }) { copy(extensions = it) }
    }

    override fun search(query: String) {
        filterBy(state.value.filter.copy(query = query))
        typing?.cancel()
        typing = viewModelScope.launch {
            delay(TYPING_MILLIS)
            read()
        }
    }

    override fun order(order: HistoryOrder) {
        mutableState.update { it.copy(order = order) }
        read()
    }

    override fun applyFilter(filter: HistoryFilter) {
        filterBy(filter)
        read()
    }

    private fun filterBy(filter: HistoryFilter) {
        mutableState.update { it.copy(filter = filter) }
        // why: an open editor counts and applies with the search of the list, which it does not show
        state.value.draft?.let { draft(it.copy(query = filter.query)) }
    }

    override fun editFilters() = draft(state.value.filter)

    override fun draft(filter: HistoryFilter) {
        mutableState.update { it.copy(draft = filter) }
        drafts.value = filter
    }

    override fun applyDraft() {
        state.value.draft?.let(::applyFilter)
        closeFilters()
    }

    override fun closeFilters() {
        mutableState.update { it.copy(draft = null, draftCount = null) }
        drafts.value = null
    }

    override fun loadMore() {
        if (state.value.page.hasMore) ask.update { it.copy(limit = state.value.page.entries.size + PAGE_SIZE) }
    }

    override fun open(id: String?) {
        handle[OPENED] = id.orEmpty()
        mutableState.update { if (it.openedId == id) it else it.copy(openedId = id, opened = null) }
        opened.value = id
    }

    override fun retry() {
        mutableState.update { it.copy(loading = true, failed = false) }
        ask.update { it.copy(attempt = it.attempt + 1) }
    }

    override fun delete(id: String) = change {
        histories.delete(id)
        if (state.value.openedId == id) open(null)
    }

    override fun clear() = change {
        histories.clear()
        open(null)
    }

    override fun translateAgain(id: String) {
        stopTranslating()
        mutableState.update { it.copy(again = Again(id)) }
        request = viewModelScope.launch {
            val result = try {
                histories.translateAgain(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Retranslation.Failed(TranslationFailure.NO_ANSWER)
            }
            when (result) {
                is Retranslation.Done -> {
                    mutableState.update { it.copy(again = null) }
                    if (state.value.openedId == id) open(result.id)
                }

                is Retranslation.Failed -> mutableState.update { it.copy(again = Again(id, result.reason)) }
            }
        }
    }

    override fun stopTranslating() {
        request?.cancel()
        mutableState.update { it.copy(again = null) }
    }

    /** Reads the first page for the filters and the order of the state. */
    private fun read() {
        typing?.cancel()
        val now = state.value
        val next = Ask(now.filter.asked(), now.order, attempt = ask.value.attempt)
        // why: the same list with more of it read is not cut back to its first page
        if (next == ask.value.copy(limit = next.limit)) return
        mutableState.update { it.copy(loading = true) }
        ask.value = next
    }

    private fun HistoryFilter.asked(): TranslationFilter = toFilter(today, zone)

    private fun String?.entry(): Flow<TranslationHistory?> = if (this == null) flowOf(null) else histories.entry(this)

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
private const val TYPING_MILLIS = 300L
private const val OPENED = "opened"
