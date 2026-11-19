package io.gitlab.marcosfariasdev.tyba.core.player

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)

/** "tyba-20261118-142233.png": the local time of [atMillis], digits only, so any locale gives the same name. */
public fun screenshotName(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    "tyba-" + stamp.format(Instant.ofEpochMilli(atMillis).atZone(zone)) + ".png"
