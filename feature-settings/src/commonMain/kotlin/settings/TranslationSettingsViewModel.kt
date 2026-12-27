package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistoryDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationConfiguration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationEndpoint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Filters apply to the attribution saved with each generation. Dates are inclusive epoch milliseconds. */
data class TranslationHistoryFilter(
    val title: String? = null,
    val provider: String? = null,
    val field: String? = null,
    val model: String? = null,
    val credentialAlias: String? = null,
    val afterMillis: Long? = null,
    val beforeMillis: Long? = null,
)

enum class TranslationConnectionStatus { NotTested, Success, Failed, LimitReached }
enum class TranslationSettingsError { Configuration, History }

data class TranslationSettingsState(
    val configuration: TranslationConfiguration? = null,
    val history: List<TranslationHistory> = emptyList(),
    /** The translation a link opened, which the loaded part of [history] may not hold. */
    val linked: TranslationHistory? = null,
    val filter: TranslationHistoryFilter = TranslationHistoryFilter(),
    val providers: List<String> = emptyList(),
    val models: List<String> = emptyList(),
    val credentialAliases: List<String> = emptyList(),
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val testing: Boolean = false,
    val connection: TranslationConnectionStatus = TranslationConnectionStatus.NotTested,
    val error: TranslationSettingsError? = null,
)

/** The credential is passed directly to the provider and is never included in the exposed state. */
class TranslationSettingsViewModel(private val provider: TranslationProvider, private val history: TranslationHistoryDao) : ViewModel() {
    private val mutableState = MutableStateFlow(TranslationSettingsState())
    val state: StateFlow<TranslationSettingsState> = mutableState.asStateFlow()
    private val mutex = Mutex()

    init {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.Configuration) {
                    mutableState.update { it.copy(configuration = provider.configuration()) }
                }
                refreshHistory()
            }
        }
    }

    fun configure(endpoint: TranslationEndpoint, alias: String?, token: String?) {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.Configuration) {
                    provider.configure(endpoint, alias, token)
                    mutableState.update { it.copy(configuration = provider.configuration(), connection = TranslationConnectionStatus.NotTested) }
                }
            }
        }
    }

    fun disable() {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.Configuration) {
                    provider.disable()
                    mutableState.update { it.copy(configuration = null, connection = TranslationConnectionStatus.NotTested) }
                }
            }
        }
    }

    // why: outside the mutex, so the history stays usable while the provider takes its time to answer
    fun testConnection() {
        if (state.value.testing) return
        mutableState.update { it.copy(testing = true, connection = TranslationConnectionStatus.NotTested) }
        viewModelScope.launch {
            val tested = state.value.configuration
            val status = try {
                when {
                    provider.overLimit(TEST_TEXT.length) -> TranslationConnectionStatus.LimitReached
                    provider.translate(TranslationRequest(TEST_TEXT, "en", "fr")) == null -> TranslationConnectionStatus.Failed
                    else -> TranslationConnectionStatus.Success
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                TranslationConnectionStatus.Failed
            }
            mutableState.update { it.copy(testing = false, connection = if (it.configuration == tested) status else TranslationConnectionStatus.NotTested) }
        }
    }

    /** Reads the history again, for the page that shows it: translations are made elsewhere. */
    fun reload() {
        viewModelScope.launch { mutex.withLock { refreshHistory() } }
    }

    fun setFilter(filter: TranslationHistoryFilter) {
        viewModelScope.launch {
            mutex.withLock {
                mutableState.update { it.copy(filter = filter, history = emptyList(), hasMore = false) }
                refreshHistory()
            }
        }
    }

    fun loadMore() {
        viewModelScope.launch {
            mutex.withLock {
                if (state.value.hasMore) loadHistory(append = true)
            }
        }
    }

    /** Reads the translation [id] that a link opened, and the history with it. */
    fun open(id: String) {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.History) {
                    val entry = history.byId(id)
                    mutableState.update { it.copy(linked = entry) }
                    refreshHistory()
                }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.History) {
                    history.delete(id)
                    refreshHistory()
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            mutex.withLock {
                runOperation(TranslationSettingsError.History) {
                    history.clear()
                    refreshHistory()
                }
            }
        }
    }

    fun dismissError() {
        mutableState.update { it.copy(error = null) }
    }

    private suspend fun refreshHistory() = loadHistory(append = false)

    private suspend fun loadHistory(append: Boolean) {
        mutableState.update { it.copy(loading = true) }
        try {
            runOperation(TranslationSettingsError.History) {
                val current = state.value
                val filter = current.filter
                val offset = if (append) current.history.size else 0
                // why: reading again keeps as many rows as were loaded, so an open entry stays in the list
                val size = if (append) PAGE_SIZE else current.history.size.coerceAtLeast(PAGE_SIZE)
                val page = history.page(
                    title = filter.title?.takeIf { it.isNotBlank() },
                    provider = filter.provider?.takeIf { it.isNotBlank() },
                    field = filter.field?.takeIf { it.isNotBlank() },
                    model = filter.model?.takeIf { it.isNotBlank() },
                    credentialAlias = filter.credentialAlias?.takeIf { it.isNotBlank() },
                    afterMillis = filter.afterMillis,
                    beforeMillis = filter.beforeMillis,
                    limit = size + 1,
                    offset = offset,
                )
                mutableState.update { it.copy(history = (if (append) current.history else emptyList()) + page.take(size), hasMore = page.size > size) }
                if (!append) {
                    val providers = history.providers()
                    val models = history.models()
                    val aliases = history.credentialAliases()
                    mutableState.update { it.copy(providers = providers, models = models, credentialAliases = aliases) }
                }
            }
        } finally {
            mutableState.update { it.copy(loading = false) }
        }
    }

    private suspend fun runOperation(error: TranslationSettingsError, block: suspend () -> Unit) {
        try {
            mutableState.update { it.copy(error = null) }
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.update { it.copy(error = error) }
        }
    }
}

private const val PAGE_SIZE = 50
private const val TEST_TEXT = "Hello"
