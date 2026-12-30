@file:JvmName("PlatformTimePlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import kotlinx.datetime.toJavaZoneId
import kotlinx.datetime.toKotlinTimeZone
import java.text.Normalizer
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.time.Instant
import java.time.LocalDate as JavaLocalDate
import java.time.LocalDateTime as JavaLocalDateTime

private fun TextLength.style() = when (this) {
    TextLength.SHORT -> FormatStyle.SHORT
    TextLength.MEDIUM -> FormatStyle.MEDIUM
}

public actual fun localizedDate(date: LocalDate, length: TextLength): String = DateTimeFormatter.ofLocalizedDate(length.style()).format(date.toJavaLocalDate())

public actual fun localizedTime(time: LocalTime, length: TextLength): String = DateTimeFormatter.ofLocalizedTime(length.style()).format(time.toJavaLocalTime())

public actual fun localizedDateTime(at: Instant, zone: TimeZone, dateLength: TextLength, timeLength: TextLength): String = DateTimeFormatter.ofLocalizedDateTime(dateLength.style(), timeLength.style()).format(java.time.Instant.ofEpochMilli(at.toEpochMilliseconds()).atZone(zone.toJavaZoneId()))

public actual fun localizedInteger(n: Int): String = NumberFormat.getIntegerInstance().format(n)

public actual fun localizedMonthYear(date: LocalDate): String = DateTimeFormatter.ofPattern("LLLL yyyy").format(date.toJavaLocalDate())

public actual fun localizedMonthDay(date: LocalDate): String {
    val locale = Locale.getDefault()
    val medium = DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.MEDIUM, null, IsoChronology.INSTANCE, locale)
    return DateTimeFormatter.ofPattern(withoutYear(medium), locale).format(date.toJavaLocalDate())
}

/** The date [pattern] without its year and what joins the year to the rest: "d 'de' MMM 'de' y" is "d 'de' MMM". */
internal fun withoutYear(pattern: String): String {
    var quoted = false
    // why: a quoted word is text, whatever letters it has
    val fields = pattern.indices.filter { i ->
        if (pattern[i] == '\'') quoted = !quoted
        !quoted && pattern[i].isAsciiLetter()
    }
    val years = fields.filter { pattern[it] == 'y' || pattern[it] == 'u' }
    val year = years.firstOrNull() ?: return pattern
    val before = fields.lastOrNull { it < year }
    val after = fields.firstOrNull { it > years.last() }
    return when {
        before == null -> pattern.substring(after ?: return pattern)
        after == null -> pattern.substring(0, before + 1)
        else -> pattern.substring(0, before + 1) + pattern.substring(years.last() + 1)
    }
}

private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

public actual fun firstDayOfWeek(): DayOfWeek = DayOfWeek(WeekFields.of(Locale.getDefault()).firstDayOfWeek.value)

public actual fun shortDayName(day: DayOfWeek): String = java.time.DayOfWeek.of(day.isoDayNumber).getDisplayName(TextStyle.SHORT, Locale.getDefault())

public actual fun shortMonthName(month: Month): String = java.time.Month.of(month.number).getDisplayName(TextStyle.SHORT, Locale.getDefault())

public actual fun decomposeNfd(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)

internal actual fun composeNfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

private val COOKIE_EXPIRES_DASH = DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .appendPattern("EEE, dd-MMM-yyyy HH:mm:ss zzz")
    .toFormatter(Locale.US)

private val COOKIE_EXPIRES_TWO_DIGIT = DateTimeFormatterBuilder()
    .parseCaseInsensitive()
    .appendPattern("EEE, dd-MMM-yy HH:mm:ss zzz")
    .toFormatter(Locale.US)

internal actual fun parseCookieExpiryMillis(text: String): Long? {
    for (fmt in listOf(DateTimeFormatter.RFC_1123_DATE_TIME, COOKIE_EXPIRES_DASH, COOKIE_EXPIRES_TWO_DIGIT)) {
        val parsed = runCatching { ZonedDateTime.parse(text, fmt).toInstant().toEpochMilli() }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

internal actual fun parseFeedDateMillis(v: String, rfc: String, zones: Map<String, String>): Long? = runCatching { ZonedDateTime.parse(rfc, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
    ?: runCatching { OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()
    ?: runCatching { java.time.Instant.parse(v).toEpochMilli() }.getOrNull()
    ?: parseLenient(v, zones)

private val lenientDateTime: DateTimeFormatter = DateTimeFormatterBuilder().parseCaseInsensitive()
    .appendPattern("d ").appendPattern("[MMMM][MMM]").appendPattern(" yyyy HH:mm[:ss]")
    .toFormatter(Locale.ENGLISH)
private val lenientDate: DateTimeFormatter = DateTimeFormatterBuilder().parseCaseInsensitive()
    .appendPattern("d ").appendPattern("[MMMM][MMM]").appendPattern(" yyyy")
    .toFormatter(Locale.ENGLISH)
private val isoLocal: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd['T'][' ']HH:mm[:ss]", Locale.ROOT)
private val trailingZone = Regex("""\s*(Z|UTC|GMT|UT|[+-]\d{2}:?\d{2}|[A-Za-z]{2,4})$""", RegexOption.IGNORE_CASE)

private fun zoneOffset(token: String, zones: Map<String, String>): ZoneOffset? = when {
    token.uppercase() in setOf("Z", "UT", "UTC", "GMT") -> ZoneOffset.UTC
    token[0] == '+' || token[0] == '-' -> runCatching { ZoneOffset.of(if (token.length == 5) token.substring(0, 3) + ":" + token.substring(3) else token) }.getOrNull()
    else -> zones[token.uppercase()]?.let { ZoneOffset.of(it.substring(0, 3) + ":" + it.substring(3)) }
}

private fun parseLenient(raw: String, zones: Map<String, String>): Long? {
    // why: a wrong or missing weekday is common in hand-written feeds and must not drop the date
    val v = raw.replace(Regex("^[A-Za-z]{3,9},\\s*"), "").trim()
    val zone = trailingZone.find(v)?.takeIf { v.length > it.value.length }?.let { m -> zoneOffset(m.groupValues[1], zones)?.let { it to v.substring(0, m.range.first).trim() } }
    val (offset, body) = zone ?: (ZoneOffset.UTC to v)
    return runCatching { JavaLocalDateTime.parse(body, lenientDateTime).toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { JavaLocalDateTime.parse(body, isoLocal).toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { JavaLocalDate.parse(body, lenientDate).atStartOfDay().toInstant(offset).toEpochMilli() }.getOrNull()
        ?: runCatching { JavaLocalDate.parse(body).atStartOfDay().toInstant(offset).toEpochMilli() }.getOrNull()
}

// why: ZoneId.systemDefault() knows the three-letter ids java.util.TimeZone can hold; kotlinx-datetime 0.9 passes the id to ZoneId.of
public actual fun systemTimeZone(): TimeZone = ZoneId.systemDefault().toKotlinTimeZone()
