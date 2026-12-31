package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkGroup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The days the history is narrowed to. */
sealed interface HistoryDates {
    /** Today and the days before it, [days] in all. */
    data class Last(val days: Int) : HistoryDates

    /** From [first] to [last], both included. */
    data class Between(val first: LocalDate, val last: LocalDate) : HistoryDates
}

/** The filters of the history as the page shows them; each part that is set narrows it. */
data class HistoryFilter(
    val query: String = "",
    val dates: HistoryDates? = null,
    val providerId: String? = null,
    val model: String? = null,
    val key: KeyFilter? = null,
    val field: TranslatedField? = null,
    val work: WorkGroup? = null,
) {
    /** What the history is asked for on the day [today]. */
    internal fun toFilter(today: LocalDate, zone: TimeZone): TranslationFilter {
        val (first, last) = when (dates) {
            null -> null to null
            is HistoryDates.Last -> today.minus(dates.days - 1, DateTimeUnit.DAY) to null
            is HistoryDates.Between -> dates.first to dates.last
        }
        return TranslationFilter(
            text = query,
            providerId = providerId,
            model = model,
            key = key,
            field = field,
            work = work,
            afterMillis = first?.atStartOfDayIn(zone)?.toEpochMilliseconds(),
            beforeMillis = last?.plus(1, DateTimeUnit.DAY)?.atStartOfDayIn(zone)?.toEpochMilliseconds()?.minus(1),
        )
    }
}
