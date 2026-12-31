@file:OptIn(BetaInteropApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.cinterop.BetaInteropApi
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toNSDate
import kotlinx.datetime.toNSTimeZone
import platform.Foundation.NSCalendar
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSDateFormatterStyle
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.numberWithInt
import platform.Foundation.precomposedStringWithCanonicalMapping
import kotlin.time.Instant

private const val DAYS_PER_WEEK = 7
private val EPOCH_DAY = LocalDate(1970, 1, 1)

private fun TextLength.style(): NSDateFormatterStyle = when (this) {
    TextLength.SHORT -> NSDateFormatterShortStyle
    TextLength.MEDIUM -> NSDateFormatterMediumStyle
}

private fun formatted(at: Instant, zone: TimeZone, configure: NSDateFormatter.() -> Unit): String = NSDateFormatter().apply {
    timeZone = zone.toNSTimeZone()
    configure()
}.stringFromDate(at.toNSDate())

public actual fun localizedDate(date: LocalDate, length: TextLength): String = formatted(date.atTime(0, 0).toInstant(TimeZone.UTC), TimeZone.UTC) {
    dateStyle = length.style()
    timeStyle = NSDateFormatterNoStyle
}

public actual fun localizedTime(time: LocalTime, length: TextLength): String = formatted(EPOCH_DAY.atTime(time).toInstant(TimeZone.UTC), TimeZone.UTC) {
    dateStyle = NSDateFormatterNoStyle
    timeStyle = length.style()
}

public actual fun localizedDateTime(at: Instant, zone: TimeZone, dateLength: TextLength, timeLength: TextLength): String = formatted(at, zone) {
    dateStyle = dateLength.style()
    timeStyle = timeLength.style()
}

public actual fun localizedInteger(n: Int): String = NSNumberFormatter.localizedStringFromNumber(NSNumber.numberWithInt(n), NSNumberFormatterDecimalStyle)

public actual fun localizedMonthYear(date: LocalDate): String = formatted(date.atTime(0, 0).toInstant(TimeZone.UTC), TimeZone.UTC) { dateFormat = "LLLL yyyy" }

public actual fun localizedMonthDay(date: LocalDate): String = formatted(date.atTime(0, 0).toInstant(TimeZone.UTC), TimeZone.UTC) { setLocalizedDateFormatFromTemplate("MMMd") }

// why: Foundation numbers Sunday 1, and ISO numbers it 7
public actual fun firstDayOfWeek(): DayOfWeek = DayOfWeek((NSCalendar.currentCalendar.firstWeekday.toInt() + DAYS_PER_WEEK - 2) % DAYS_PER_WEEK + 1)

// why: Foundation's week starts on Sunday, and ISO numbers Sunday 7
public actual fun shortDayName(day: DayOfWeek): String = NSDateFormatter().shortWeekdaySymbols[day.isoDayNumber % DAYS_PER_WEEK] as String

public actual fun shortMonthName(month: Month): String = NSDateFormatter().shortMonthSymbols[month.number - 1] as String

public actual fun decomposeNfd(text: String): String = NSString.create(string = text).decomposedStringWithCanonicalMapping

internal actual fun composeNfc(text: String): String = NSString.create(string = text).precomposedStringWithCanonicalMapping

private val DAY_NAMES = DayOfWeek.entries.map { it.name.take(3) }
private val RFC_DATE = Regex("""(?:([A-Za-z]{3}), )?(\d{1,2})([ -])([A-Za-z]{3})\3(\d{4}|\d{2}) (\d{1,2}):(\d{2})(?::(\d{2}))? (GMT|UTC|UT|Z|[+-]\d{4})""", RegexOption.IGNORE_CASE)

private fun monthOf(name: String): Int? = Month.entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.name.take(3).equals(name, ignoreCase = true) }?.number

/** The offset "+hhmm", "+hh:mm" or a name of UTC stands for; null for anything else. */
private fun offsetOf(token: String): UtcOffset? {
    if (token.uppercase() in setOf("Z", "UT", "UTC", "GMT")) return UtcOffset.ZERO
    val digits = token.drop(1).replace(":", "").takeIf { d -> token[0] in "+-" && d.length == 4 && d.all { it.isDigit() } } ?: return null
    val sign = if (token[0] == '-') -1 else 1
    return runCatching { UtcOffset(sign * digits.take(2).toInt(), sign * digits.drop(2).toInt()) }.getOrNull()
}

/** Reads `Sun, 06 Nov 1994 08:49:37 GMT` and its dashed forms; a weekday that is not the date's makes it unreadable, as in the JDK's formatter. */
private fun parseRfcMillis(text: String, dashes: Boolean): Long? {
    val (weekday, day, separator, month, year, hour, minute, second, zone) = RFC_DATE.matchEntire(text)?.destructured ?: return null
    if ((separator == "-") != dashes || (year.length == 2 && !dashes)) return null
    val offset = offsetOf(zone) ?: return null
    return runCatching {
        val fullYear = if (year.length == 2) 2000 + year.toInt() else year.toInt()
        val at = LocalDateTime(fullYear, monthOf(month) ?: return null, day.toInt(), hour.toInt(), minute.toInt(), second.ifEmpty { "0" }.toInt())
        at.takeIf { weekday.isEmpty() || DAY_NAMES[it.dayOfWeek.ordinal].equals(weekday, ignoreCase = true) }?.toInstant(offset)?.toEpochMilliseconds()
    }.getOrNull()
}

internal actual fun parseCookieExpiryMillis(text: String): Long? = parseRfcMillis(text, dashes = false) ?: parseRfcMillis(text, dashes = true)

internal actual fun parseFeedDateMillis(v: String, rfc: String, zones: Map<String, String>): Long? = parseRfcMillis(rfc, dashes = false)
    ?: Instant.parseOrNull(v)?.toEpochMilliseconds()
    ?: parseLenient(v, zones)

private val LEADING_WEEKDAY = Regex("^[A-Za-z]{3,9},\\s*")
private val TRAILING_ZONE = Regex("""\s*(Z|UTC|GMT|UT|[+-]\d{2}:?\d{2}|[A-Za-z]{2,4})$""", RegexOption.IGNORE_CASE)
private val WRITTEN_DATE = Regex("""(\d{1,2}) ([A-Za-z]+) (\d{4})(?: (\d{2}):(\d{2})(?::(\d{2}))?)?""")
private val ISO_DATE = Regex("""(\d{4})-(\d{2})-(\d{2})(?:T? ?(\d{2}):(\d{2})(?::(\d{2}))?)?""")

private fun parseLenient(raw: String, zones: Map<String, String>): Long? {
    // why: a wrong or missing weekday is common in hand-written feeds and must not drop the date
    val v = raw.replace(LEADING_WEEKDAY, "").trim()
    val zone = TRAILING_ZONE.find(v)?.takeIf { v.length > it.value.length }?.let { m ->
        val token = m.groupValues[1]
        (offsetOf(token) ?: zones[token.uppercase()]?.let(::offsetOf))?.let { it to v.substring(0, m.range.first).trim() }
    }
    val (offset, body) = zone ?: (UtcOffset.ZERO to v)
    val written = WRITTEN_DATE.matchEntire(body)?.destructured
    val (year, month, day, hour, minute, second) = when {
        written != null -> written.let { (d, m, y, h, min, s) -> listOf(y, monthOf(m)?.toString() ?: return null, d, h, min, s) }
        else -> ISO_DATE.matchEntire(body)?.groupValues?.drop(1) ?: return null
    }.map { it.ifEmpty { "0" }.toInt() }
    return runCatching { LocalDateTime(year, month, day, hour, minute, second).toInstant(offset).toEpochMilliseconds() }.getOrNull()
}

private operator fun <T> List<T>.component6(): T = get(5)

public actual fun systemTimeZone(): TimeZone = TimeZoneContext.System.currentTimeZone()
