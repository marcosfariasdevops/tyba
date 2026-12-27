package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val SP = TimeZoneContext.System.get("America/Sao_Paulo")
private val UTC = TimeZoneContext.System.get("UTC")
private const val MIN = 60_000L

private fun at(zone: TimeZone, month: Int, day: Int, hour: Int, minute: Int = 0): Long = LocalDateTime(2026, month, day, hour, minute).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

// why: 2026-03-03 is a Tuesday
private val TUESDAYS = listOf(3 to 3, 3 to 10, 3 to 17, 3 to 24, 3 to 31, 4 to 7)
private val SLOT = WeeklySlot(DayOfWeek.TUESDAY, 18 * 60)
private val S = at(UTC, 3, 3, 18)

class WeeklySlotTest {
    @Test fun sixTuesdaysAroundSixPmAreASlot() {
        val offsets = listOf(-40, 40, 0, 20, -20, 0)
        val times = TUESDAYS.zip(offsets).map { (d, o) -> at(SP, d.first, d.second, 18) + o * MIN }
        assertEquals(WeeklySlot(DayOfWeek.TUESDAY, 18 * 60), weeklySlot(times, SP))
    }

    @Test fun fourOfSixOnTheSameWeekdayIsASlotButThreeIsNot() {
        val tue = TUESDAYS.take(4).map { at(SP, it.first, it.second, 18) }
        val other = listOf(at(SP, 4, 8, 9), at(SP, 4, 10, 21))
        assertEquals(DayOfWeek.TUESDAY, weeklySlot(tue + other, SP)?.day)
        val three = TUESDAYS.take(3).map { at(SP, it.first, it.second, 18) } + listOf(at(SP, 4, 6, 9), at(SP, 4, 8, 9), at(SP, 4, 10, 21))
        assertNull(weeklySlot(three, SP))
    }

    @Test fun theSameWeekdayFourHoursApartIsNoSlot() {
        val times = TUESDAYS.mapIndexed { i, d -> at(SP, d.first, d.second, if (i % 2 == 0) 10 else 14) }
        assertNull(weeklySlot(times, SP))
    }

    @Test fun theZoneChangesTheWeekdayAndMinute() {
        val times = TUESDAYS.map { at(SP, it.first, it.second, 23, 30) }
        assertEquals(WeeklySlot(DayOfWeek.TUESDAY, 23 * 60 + 30), weeklySlot(times, SP))
        assertEquals(WeeklySlot(DayOfWeek.WEDNESDAY, 2 * 60 + 30), weeklySlot(times, UTC))
    }

    @Test fun fewerThanFourUploadsIsNoSlot() = assertNull(weeklySlot(listOf(S, S + 7 * DAY_MILLIS, S + 14 * DAY_MILLIS), UTC))

    @Test fun neverCheckedIsDueNow() = assertEquals(0L, nextSlotCheckAt(null, null, SLOT, UTC))

    @Test fun aCheckBeforeTheWindowWaitsForTheFirstWindowCheck() = assertEquals(S + 30 * MIN, nextSlotCheckAt(S - 3 * HOUR_MILLIS, S - 7 * DAY_MILLIS, SLOT, UTC))

    @Test fun insideTheWindowWithNoUploadTheNextHourlyStepIsDue() {
        assertEquals(S + 90 * MIN, nextSlotCheckAt(S + 30 * MIN, S - 7 * DAY_MILLIS, SLOT, UTC))
        assertEquals(S + 5 * HOUR_MILLIS + 30 * MIN, nextSlotCheckAt(S + 4 * HOUR_MILLIS + 40 * MIN, S - 7 * DAY_MILLIS, SLOT, UTC))
    }

    @Test fun anUploadThatLandedEndsTheWindowAndTheSafetyCheckComesNext() = assertEquals(S + 3 * DAY_MILLIS + 12 * HOUR_MILLIS, nextSlotCheckAt(S + 30 * MIN, S + 10 * MIN, SLOT, UTC))

    @Test fun aMissedWindowAlsoFallsBackToTheSafetyCheck() = assertEquals(S + 3 * DAY_MILLIS + 12 * HOUR_MILLIS, nextSlotCheckAt(S + 5 * HOUR_MILLIS + 30 * MIN, S - 7 * DAY_MILLIS, SLOT, UTC))

    @Test fun afterTheSafetyCheckTheNextWindowIsDue() = assertEquals(S + 7 * DAY_MILLIS + 30 * MIN, nextSlotCheckAt(S + 3 * DAY_MILLIS + 12 * HOUR_MILLIS, S + 10 * MIN, SLOT, UTC))

    @Test fun aDstChangeWeekKeepsSixPmLocal() {
        val ny = TimeZoneContext.System.get("America/New_York")
        val lastCheck = LocalDateTime(2026, 3, 8, 12, 0).toInstant(ny, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
        val upload = LocalDateTime(2026, 3, 3, 18, 5).toInstant(ny, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
        assertEquals(LocalDateTime(2026, 3, 10, 18, 30).toInstant(ny, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(), nextSlotCheckAt(lastCheck, upload, SLOT, ny))
    }

    // why: New York skips 02:00 to 03:00 on 2026-03-08 and repeats 01:00 to 02:00 on 2026-11-01; the expected instants are written
    // with their offset, so they do not depend on how the zone resolves a local time
    @Test fun aSlotTheClockSkipsMovesForwardByTheGap() {
        val ny = TimeZoneContext.System.get("America/New_York")
        val lastCheck = LocalDateTime(2026, 3, 7, 12, 0).toInstant(UtcOffset(-5)).toEpochMilliseconds()
        val expected = LocalDateTime(2026, 3, 8, 4, 0).toInstant(UtcOffset(-4)).toEpochMilliseconds()
        assertEquals(expected, nextSlotCheckAt(lastCheck, null, WeeklySlot(DayOfWeek.SUNDAY, 2 * 60 + 30), ny))
    }

    @Test fun aSlotTheClockRepeatsTakesTheFirstPass() {
        val ny = TimeZoneContext.System.get("America/New_York")
        val lastCheck = LocalDateTime(2026, 10, 31, 12, 0).toInstant(UtcOffset(-4)).toEpochMilliseconds()
        val expected = LocalDateTime(2026, 11, 1, 2, 0).toInstant(UtcOffset(-4)).toEpochMilliseconds()
        assertEquals(expected, nextSlotCheckAt(lastCheck, null, WeeklySlot(DayOfWeek.SUNDAY, 60 + 30), ny))
    }

    private fun slotSub(lastCheck: Long) = Subscription("a", "c", "c", lastRefreshMillis = lastCheck)

    private fun plan(lastCheck: Long, lastUpload: Long, now: Long) = planRound(
        listOf(slotSub(lastCheck)),
        mapOf(SubKey("a", "c") to ChannelSignals(cadence = UploadCadence(7 * DAY_MILLIS, lastUpload), slot = SLOT)),
        now,
        RefreshMode.SMART,
        smart = true,
        zone = UTC,
    )

    @Test fun planRoundLeavesASlotChannelOutBetweenWindows() {
        val p = plan(S + 2 * HOUR_MILLIS, S + 10 * MIN, S + DAY_MILLIS + 5 * HOUR_MILLIS)
        assertEquals(0, p.due.size)
        assertEquals(1, p.skipped)
    }

    @Test fun planRoundTakesASlotChannelInsideItsWindow() = assertEquals(1, plan(S + 30 * MIN, S - 7 * DAY_MILLIS, S + 90 * MIN).due.size)
}
