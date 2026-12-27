package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationUsageDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The requests this device sent to translation providers, failed ones and tests included. */
public interface TranslationUsage {
    /** The requests that count toward today's limit ([AiDailyLimitPref]); it goes back to zero at midnight. */
    public val today: Flow<Int>

    /** The requests of the last [days] days with today, by provider and model, the most used first. Deleted providers keep the name they had. */
    public fun lastDays(days: Int = 30): Flow<List<ProviderUsage>>
}

/** [today] is the setting the limit is held by; the days before come from their table. */
internal class StoredTranslationUsage(prefs: PrefStore, private val dao: TranslationUsageDao, private val clock: () -> Long) : TranslationUsage {
    override val today: Flow<Int> = prefs.pref(AiUsagePref).map(::translationCount)

    override fun lastDays(days: Int): Flow<List<ProviderUsage>> = dao.since(day().minus(days - 1, DateTimeUnit.DAY).toString())

    private fun day(): LocalDate = Instant.fromEpochMilliseconds(clock()).toLocalDateTime(systemTimeZone()).date
}
