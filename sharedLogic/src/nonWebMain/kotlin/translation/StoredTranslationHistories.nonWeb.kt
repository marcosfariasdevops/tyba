package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.caseGlob
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistoryDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest

/** [TranslationHistories] over the database; [translator] translates an entry again, and forgets the deleted ones on screen. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class StoredTranslationHistories(private val dao: TranslationHistoryDao, private val translator: MetadataTranslator) : TranslationHistories {
    override fun page(filter: TranslationFilter, order: HistoryOrder, limit: Int): Flow<HistoryPage> = dao.total().mapLatest { total ->
        val entries = dao.page(
            providerId = filter.providerId,
            field = filter.field?.id,
            model = filter.model,
            credentialAlias = filter.alias,
            keyless = filter.key == KeyFilter.None,
            titlePattern = filter.titlePattern,
            series = filter.work?.series,
            anyType = filter.work == null,
            types = filter.work?.names.orEmpty(),
            afterMillis = filter.afterMillis,
            beforeMillis = filter.beforeMillis,
            oldestFirst = order == HistoryOrder.OLDEST,
            limit = limit,
            offset = 0,
        )
        HistoryPage(entries, matching(filter), total)
    }

    override fun count(filter: TranslationFilter): Flow<Int> = dao.total().mapLatest { matching(filter) }

    override fun facets(): Flow<HistoryFacets> = dao.total().mapLatest { total ->
        val works = dao.works()
        HistoryFacets(
            providers = dao.providers(),
            models = dao.models(),
            keys = dao.credentialAliases(),
            keyless = total > 0 && dao.count(keyless = true) > 0,
            works = WorkGroup.entries.filter { group -> works.any { group.holds(it.workKind, it.workType, it.isEntry) } }.toSet(),
        )
    }

    override fun entry(id: String): Flow<TranslationHistory?> = dao.observe(id)

    override fun summary(): Flow<HistorySummary> = dao.summary()

    override suspend fun translateAgain(id: String): Retranslation = dao.byId(id)?.let { translator.translateAgain(it) } ?: Retranslation.Failed(TranslationFailure.NO_ANSWER)

    override suspend fun delete(id: String) {
        dao.delete(id)
        translator.forget(id)
    }

    override suspend fun clear() {
        dao.clear()
        translator.forget()
    }

    override suspend fun clearSavedText() = dao.clearCache()

    private suspend fun matching(filter: TranslationFilter): Int = dao.count(
        providerId = filter.providerId,
        field = filter.field?.id,
        model = filter.model,
        credentialAlias = filter.alias,
        keyless = filter.key == KeyFilter.None,
        titlePattern = filter.titlePattern,
        series = filter.work?.series,
        anyType = filter.work == null,
        types = filter.work?.names.orEmpty(),
        afterMillis = filter.afterMillis,
        beforeMillis = filter.beforeMillis,
    )
}

private val TranslationFilter.titlePattern: String? get() = text.trim().ifEmpty { null }?.let(::caseGlob)
private val TranslationFilter.alias: String? get() = (key as? KeyFilter.Named)?.alias
private val WorkGroup.names: List<String> get() = types.map { it.name }
