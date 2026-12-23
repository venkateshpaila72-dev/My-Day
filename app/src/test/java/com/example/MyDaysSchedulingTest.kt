package com.example

import com.example.data.ChecklistItem
import com.example.data.ChecklistPriority
import com.example.data.DateHelpers
import com.example.data.TriggerMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MyDaysSchedulingTest {

    private fun cal(year: Int, monthOneBased: Int, day: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthOneBased - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun testChecklistTask_608WhenNowIs607_firesExactAlarmIn60SecondsAndPreAlert10MinEarlier() {
        val now = cal(2026, 12, 22, 6, 7)
        val task = ChecklistItem(
            id = "test_task_608",
            userId = "alice",
            title = "Quick morning check",
            priority = ChecklistPriority.HIGH.name,
            dueDate = "2026-12-22",
            reminderTime = "06:08",
            notifyTenMinBefore = true,
            alarmEnabled = true,
            completed = false
        )

        val time = requireNotNull(task.reminderTime)
        val alarmMillis = TriggerMath.taskAlarmMillis(task.dueDate, time, now)
        val preAlertMillis = TriggerMath.taskTenMinBeforeMillis(task.dueDate, time, now)

        assertEquals(60_000L, alarmMillis - now.timeInMillis)
        assertEquals(TriggerMath.TEN_MINUTES_MILLIS, alarmMillis - preAlertMillis)
        // Pre-alert at 05:58 is already in the past relative to 06:07, so scheduler skips it while still ringing 06:08.
        assertTrue(preAlertMillis <= now.timeInMillis)
        assertTrue(alarmMillis > now.timeInMillis)
    }

    @Test
    fun testChecklistTask_midnightWrapAroundForTenMinBefore() {
        val now = cal(2026, 12, 22, 23, 40)
        val alarmMillis = TriggerMath.taskAlarmMillis("2026-12-23", "00:05", now)
        val preAlertMillis = TriggerMath.taskTenMinBeforeMillis("2026-12-23", "00:05", now)

        val preCal = Calendar.getInstance().apply { timeInMillis = preAlertMillis }
        assertEquals(2026, preCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, preCal.get(Calendar.MONTH))
        assertEquals(22, preCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, preCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(55, preCal.get(Calendar.MINUTE))
        assertEquals(TriggerMath.TEN_MINUTES_MILLIS, alarmMillis - preAlertMillis)
    }

    @Test
    fun testChecklistTask_withoutDate_rollsToTomorrowWhenTimePassed() {
        val now = cal(2026, 12, 22, 18, 30)
        val alarmMillis = TriggerMath.taskAlarmMillis(null, "06:08", now)
        val alarmCal = Calendar.getInstance().apply { timeInMillis = alarmMillis }

        assertEquals(2026, alarmCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, alarmCal.get(Calendar.MONTH))
        assertEquals(23, alarmCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(6, alarmCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(8, alarmCal.get(Calendar.MINUTE))
    }

    @Test
    fun testBirthday_daysUntil_todayTwoDaysAndNextYearWrap() {
        val now = cal(2026, 12, 22, 9, 0)

        assertEquals(0, TriggerMath.daysUntilNextBirthday(12, 22, now))
        assertEquals(2, TriggerMath.daysUntilNextBirthday(12, 24, now))

        val nextPast = TriggerMath.nextBirthdayCalendar(12, 21, 8, 0, now)
        assertEquals(2027, nextPast.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, nextPast.get(Calendar.MONTH))
        assertEquals(21, nextPast.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun testBirthday_feb29HandledSafelyInNonLeapYear() {
        val now = cal(2026, 1, 10, 9, 0)
        val next = TriggerMath.nextBirthdayCalendar(2, 29, 7, 0, now)

        assertEquals(2026, next.get(Calendar.YEAR))
        assertEquals(Calendar.FEBRUARY, next.get(Calendar.MONTH))
        assertEquals(28, next.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, next.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, next.get(Calendar.MINUTE))
    }

    @Test
    fun testBirthday_twoDaysBeforeAndOnDayAt7AmAnd8Am() {
        val now = cal(2026, 5, 1, 9, 0)

        val twoDays7 = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.birthdayTwoDaysBeforeMillis(5, 14, 7, 0, now)
        }
        assertEquals(2026, twoDays7.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, twoDays7.get(Calendar.MONTH))
        assertEquals(12, twoDays7.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, twoDays7.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, twoDays7.get(Calendar.MINUTE))

        val onDay8 = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.birthdayOnDayMillis(5, 14, 8, 0, now)
        }
        assertEquals(2026, onDay8.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, onDay8.get(Calendar.MONTH))
        assertEquals(14, onDay8.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, onDay8.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, onDay8.get(Calendar.MINUTE))
    }

    @Test
    fun testBirthday_turningAgeWithAndWithoutYear() {
        val now = cal(2026, 12, 22, 9, 0)

        assertEquals(31, TriggerMath.turningAge(12, 25, 1995, now))
        assertEquals(32, TriggerMath.turningAge(12, 21, 1995, now))
        assertNull(TriggerMath.turningAge(12, 25, null, now))
    }

    @Test
    fun testDailyTask_nextOccurrence_skipTodayAndPassedTime() {
        val morning = cal(2026, 12, 23, 6, 30)

        // Future time today schedules today
        val todayCal = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.nextDailyOccurrenceMillis("08:00", morning, skipToday = false)
        }
        assertEquals(23, todayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, todayCal.get(Calendar.HOUR_OF_DAY))

        // skipToday = true pushes to tomorrow even though 08:00 is in the future
        val pausedCal = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.nextDailyOccurrenceMillis("08:00", morning, skipToday = true)
        }
        assertEquals(24, pausedCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, pausedCal.get(Calendar.HOUR_OF_DAY))

        // Passed time today rolls to tomorrow
        val evening = cal(2026, 12, 23, 18, 0)
        val nextCal = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.nextDailyOccurrenceMillis("08:00", evening, skipToday = false)
        }
        assertEquals(24, nextCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun testCustomAdvanceNotificationAndBirthdayDaysBefore() {
        val now = cal(2026, 5, 1, 9, 0)
        val target = cal(2026, 5, 1, 10, 0).timeInMillis
        val pre25 = TriggerMath.advanceNotificationMillis(target, 25)
        assertEquals(25L * 60_000L, target - pre25)

        val threeDaysBefore = Calendar.getInstance().apply {
            timeInMillis = TriggerMath.birthdayDaysBeforeMillis(5, 14, 3, 7, 30, now)
        }
        assertEquals(Calendar.MAY, threeDaysBefore.get(Calendar.MONTH))
        assertEquals(11, threeDaysBefore.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, threeDaysBefore.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, threeDaysBefore.get(Calendar.MINUTE))

        assertEquals("-15m", DateHelpers.formatLeadTime(15, compact = true))
        assertEquals("1 hr before", DateHelpers.formatLeadTime(60))
        assertEquals("At scheduled time", DateHelpers.formatLeadTime(0))
    }

    @Test
    fun testDailyTask_effectiveCompletedAndPausedForDate() {
        val item = ChecklistItem(
            id = "d1",
            title = "Hydrate",
            dailyTask = true,
            pausedDate = "2026-12-23",
            lastCompletedDate = "2026-12-22",
            completed = false
        )
        assertTrue(item.effectiveCompleted("2026-12-22"))
        assertFalse(item.effectiveCompleted("2026-12-23"))
        assertTrue(item.pausedForDate("2026-12-23"))
        assertFalse(item.pausedForDate("2026-12-24"))
    }
}
