package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val stamp = LocalDateTime.Format {
    year()
    monthNumber()
    day()
    char('-')
    hour()
    minute()
    second()
}

/** "tyba-20261118-142233.png": the local time of [atMillis], digits only, so any locale gives the same name. */
public fun screenshotName(atMillis: Long, zone: TimeZone = TimeZoneContext.System.currentTimeZone()): String = "tyba-" + Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(zone).format(stamp) + ".png"

/** [screenshotName] for [atMillis], with "-1", "-2" ... before ".png" until [taken] is false, so a second shot in the same second keeps the first. */
public fun freeScreenshotName(atMillis: Long, zone: TimeZone = TimeZoneContext.System.currentTimeZone(), taken: (String) -> Boolean): String {
    val name = screenshotName(atMillis, zone)
    if (!taken(name)) return name
    return generateSequence(1) { it + 1 }.map { name.removeSuffix(".png") + "-$it.png" }.first { !taken(it) }
}
