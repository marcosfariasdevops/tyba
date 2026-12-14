package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_yesterday
import org.jetbrains.compose.resources.stringResource

/** The header of a day's rows in History and the Feed: Today, Yesterday or the date. */
@Composable
internal fun dayLabel(day: HistoryDay): String = when (day) {
    HistoryDay.Today -> stringResource(Res.string.history_today)
    HistoryDay.Yesterday -> stringResource(Res.string.history_yesterday)
    is HistoryDay.On -> localizedDate(day.date, TextLength.MEDIUM)
}
