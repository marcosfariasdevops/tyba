package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_today
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_yesterday
import org.jetbrains.compose.resources.stringResource

/** The header of a day's rows in History and the Feed: Today, Yesterday or the date. */
@Composable
fun dayLabel(day: HistoryDay): String = when (day) {
    HistoryDay.Today -> stringResource(CoreRes.string.history_today)
    HistoryDay.Yesterday -> stringResource(CoreRes.string.history_yesterday)
    is HistoryDay.On -> localizedDate(day.date, TextLength.MEDIUM)
}
