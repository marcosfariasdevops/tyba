package io.gitlab.marcosfariasdev.tyba.sharedlogic.time

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** A date without its year, and the week's first day, in the user's locale. */
class MonthDayTest {
    private fun <T> inLocale(tag: String, read: () -> T): T {
        val saved = Locale.getDefault()
        return try {
            Locale.setDefault(Locale.forLanguageTag(tag))
            read()
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test fun theYearGoesWithWhatJoinsIt() {
        val patterns = mapOf("MMM d, y" to "MMM d", "d 'de' MMM 'de' y" to "d 'de' MMM", "y年M月d日" to "M月d日", "d MMM y 'г'." to "d MMM", "y. MM. dd." to "MM. dd.", "dd.MM.y" to "dd.MM", "MMM d" to "MMM d", "yyyy" to "yyyy")

        assertEquals(patterns.values.toList(), patterns.keys.map(::withoutYear))
    }

    @Test fun aDayIsWrittenAsTheLocaleDoes() {
        val date = LocalDate(2026, 12, 9)

        assertEquals("Dec 9", inLocale("en-US") { localizedMonthDay(date) })
        assertEquals("12月9日", inLocale("zh-CN") { localizedMonthDay(date) })
    }

    @Test fun theWeekStartsOnTheLocalesDay() {
        assertEquals(DayOfWeek.SUNDAY, inLocale("en-US") { firstDayOfWeek() })
        assertEquals(DayOfWeek.MONDAY, inLocale("de-DE") { firstDayOfWeek() })
    }
}
