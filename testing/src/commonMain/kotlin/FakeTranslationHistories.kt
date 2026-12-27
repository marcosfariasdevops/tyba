package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** [TranslationHistories] over a list in memory; [failure] is thrown by every flow while it is set, and [again] answers a request to translate anew. */
public class FakeTranslationHistories(entries: List<TranslationHistory> = emptyList()) : TranslationHistories {
    public val entries: MutableStateFlow<List<TranslationHistory>> = MutableStateFlow(entries)
    public val savedBytes: MutableStateFlow<Long> = MutableStateFlow(0)
    public var failure: Exception? = null
    public var again: suspend (TranslationHistory) -> Retranslation = { Retranslation.Failed(TranslationFailure.NO_ANSWER) }

    override fun page(filter: TranslationFilter, order: HistoryOrder, limit: Int): Flow<HistoryPage> = read { all ->
        val found = all.filter { it.fits(filter) }.sortedWith(compareByDescending(TranslationHistory::createdAtMillis).thenByDescending(TranslationHistory::id))
        HistoryPage((if (order == HistoryOrder.OLDEST) found.reversed() else found).take(limit), found.size, all.size)
    }

    override fun count(filter: TranslationFilter): Flow<Int> = read { all -> all.count { it.fits(filter) } }

    override fun facets(): Flow<HistoryFacets> = read { all ->
        HistoryFacets(
            providers = all.sortedBy { it.createdAtMillis }.associate { it.providerId to it.provider }.map { HistoryProvider(it.key, it.value) }.sortedBy { it.name },
            models = all.map { it.model }.distinct().sorted(),
            keys = all.mapNotNull { it.credentialAlias }.distinct().sorted(),
            keyless = all.any { it.credentialAlias == null },
            works = WorkGroup.entries.filter { group -> all.any { group.holds(it.workKind, it.workType, it.entry != null) } }.toSet(),
        )
    }

    override fun entry(id: String): Flow<TranslationHistory?> = read { all -> all.firstOrNull { it.id == id } }

    override fun summary(): Flow<HistorySummary> = combine(read { it }, savedBytes) { all, bytes -> HistorySummary(all.size, all.maxOfOrNull { it.createdAtMillis }, bytes) }

    override suspend fun translateAgain(id: String): Retranslation = entries.value.firstOrNull { it.id == id }?.let { again(it) } ?: Retranslation.Failed(TranslationFailure.NO_ANSWER)

    override suspend fun delete(id: String): Unit = entries.update { all -> all.filterNot { it.id == id } }

    override suspend fun clear() {
        entries.value = emptyList()
    }

    override suspend fun clearSavedText() {
        savedBytes.value = 0
    }

    private fun <T> read(of: (List<TranslationHistory>) -> T): Flow<T> = entries.map { all ->
        failure?.let { throw it }
        of(all)
    }
}

/** [TranslationUsage] as a test sets it. */
public class FakeTranslationUsage(today: Int = 0, days: List<ProviderUsage> = emptyList()) : TranslationUsage {
    override val today: MutableStateFlow<Int> = MutableStateFlow(today)
    public val days: MutableStateFlow<List<ProviderUsage>> = MutableStateFlow(days)

    override fun lastDays(days: Int): Flow<List<ProviderUsage>> = this.days
}

private fun TranslationHistory.fits(filter: TranslationFilter): Boolean {
    val text = filter.text.trim()
    val names = listOf(titleReference) + if (field == "title") listOf(sourceText, result) else emptyList()
    val key = filter.key
    return names.any { it.contains(text, ignoreCase = true) } &&
        (filter.providerId == null || providerId == filter.providerId) &&
        (filter.model == null || model == filter.model) &&
        (key == null || credentialAlias == (key as? KeyFilter.Named)?.alias) &&
        (filter.field == null || field == filter.field?.name?.lowercase()) &&
        filter.work.let { it == null || it.holds(workKind, workType, entry != null) } &&
        createdAtMillis in (filter.afterMillis ?: Long.MIN_VALUE)..(filter.beforeMillis ?: Long.MAX_VALUE)
}
