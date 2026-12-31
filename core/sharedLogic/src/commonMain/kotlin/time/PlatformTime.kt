package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** How much of a date or a time a localized text shows: 3/4/26 or 4 Mar 2026, 3:45 PM or 3:45:12 PM. */
public enum class TextLength { SHORT, MEDIUM }

/** [date] in the date format of the default locale. */
public expect fun localizedDate(date: LocalDate, length: TextLength): String

/** [time] in the time format of the default locale. */
public expect fun localizedTime(time: LocalTime, length: TextLength): String

/** [at] as seen in [zone], in the date and time format of the default locale. */
public expect fun localizedDateTime(at: Instant, zone: TimeZone, dateLength: TextLength, timeLength: TextLength): String

/** [n] with the digit grouping of the default locale. */
public expect fun localizedInteger(n: Int): String

/** The month and year of [date] as the default locale writes them alone ("March 2026"). */
public expect fun localizedMonthYear(date: LocalDate): String

/** [date] as the default locale writes a medium date, without its year ("Mar 4", "4 de mar."). */
public expect fun localizedMonthDay(date: LocalDate): String

/** The day the default locale starts a week on. */
public expect fun firstDayOfWeek(): DayOfWeek

/** The short name of [day] in the default locale ("Mon"). */
public expect fun shortDayName(day: DayOfWeek): String

/** The short name of [month] in the default locale ("Mar"). */
public expect fun shortMonthName(month: Month): String

/** [text] in Unicode normal form D: each accented letter becomes the letter and its combining marks. */
public expect fun decomposeNfd(text: String): String

/** [text] in Unicode normal form C: a letter and its combining marks become the one accented letter, where Unicode has it. */
internal expect fun composeNfc(text: String): String

/** The epoch milliseconds of a cookie `Expires` value (RFC 1123, or the older dashed forms), or null when it is none of them. */
internal expect fun parseCookieExpiryMillis(text: String): Long?

/**
 * The epoch milliseconds of a feed date: [rfc] is [v] with a trailing zone name from [zones] swapped for its offset. Tries RFC 1123, ISO 8601
 * with an offset or in UTC, then hand-written forms; null when none reads it.
 */
internal expect fun parseFeedDateMillis(v: String, rfc: String, zones: Map<String, String>): Long?

/** The zone the system is set to. Use this, not `TimeZoneContext.System`, which on the JVM cannot read ids such as EST (#2096). */
public expect fun systemTimeZone(): TimeZone
