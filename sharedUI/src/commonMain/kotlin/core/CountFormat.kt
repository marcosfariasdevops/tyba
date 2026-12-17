package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedInteger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_hours
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

internal fun count(n: Int): String = localizedInteger(n)

internal fun clockTime(millis: Long): String = localizedTime(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).time, TextLength.SHORT)

internal fun compactCount(n: Long): String {
    val (div, unit) = when {
        n >= 1_000_000_000 -> 1_000_000_000L to "B"
        n >= 1_000_000 -> 1_000_000L to "M"
        n >= 1_000 -> 1_000L to "K"
        else -> return n.toString()
    }
    val tenths = n / (div / 10)
    return if (tenths % 10 == 0L) "${tenths / 10}$unit" else "${tenths / 10}.${tenths % 10}$unit"
}

@Composable
internal fun span(millis: Long): String = if (millis >= DAY) {
    stringResource(Res.string.updates_days, ((millis + DAY / 2) / DAY).toInt())
} else {
    stringResource(Res.string.updates_hours, ((millis + HOUR / 2) / HOUR).toInt().coerceAtLeast(1))
}
