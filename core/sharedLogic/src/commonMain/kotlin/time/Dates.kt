package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The calendar day of [millis] (epoch milliseconds) in [zone]. */
public fun localDateOf(millis: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
