package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationUsageDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.time.Clock
import kotlin.time.Duration

/** The requests this device sent to translation providers, failed ones and tests included. */
public interface TranslationUsage {
    /** The requests that count toward today's limit ([AiDailyLimitPref]); it goes back to zero at midnight. */
    public val today: Flow<Int>

    /** The requests of the last [days] days with today, by provider and model, the most used first. Deleted providers keep the name they had. */
    public fun lastDays(days: Int = 30): Flow<List<ProviderUsage>>
}

/** [today] is the setting the limit is held by; the days before come from their table. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class StoredTranslationUsage(prefs: PrefStore, private val dao: TranslationUsageDao, private val clock: () -> Long) : TranslationUsage {
    override val today: Flow<Int> = prefs.pref(AiUsagePref).transformLatest { value ->
        val count = translationCount(value)
        emit(count)
        if (count > 0) {
            delay(untilMidnight())
            emit(0)
        }
    }

    // why: the first day is that of the page that opens, not of the start of the app
    override fun lastDays(days: Int): Flow<List<ProviderUsage>> = flow { emitAll(dao.since(dayOf(clock()).minus(days - 1, DateTimeUnit.DAY).toString())) }
}

private fun untilMidnight(): Duration = Clock.System.now().let { now -> dayOf(now.toEpochMilliseconds()).plus(1, DateTimeUnit.DAY).atStartOfDayIn(systemTimeZone()) - now }
