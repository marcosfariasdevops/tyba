package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)

/** "tyba-20261118-142233.png": the local time of [atMillis], digits only, so any locale gives the same name. */
public fun screenshotName(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    "tyba-" + stamp.format(Instant.ofEpochMilli(atMillis).atZone(zone)) + ".png"

/** [screenshotName] for [atMillis], with "-1", "-2" ... before ".png" until [taken] is false, so a second shot in the same second keeps the first. */
public fun freeScreenshotName(atMillis: Long, zone: ZoneId = ZoneId.systemDefault(), taken: (String) -> Boolean): String {
    val name = screenshotName(atMillis, zone)
    if (!taken(name)) return name
    return generateSequence(1) { it + 1 }.map { name.removeSuffix(".png") + "-$it.png" }.first { !taken(it) }
}
