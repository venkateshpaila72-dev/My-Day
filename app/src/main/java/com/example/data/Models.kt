package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ReminderCategory(val label: String) {
    PERSONAL("Personal"),
    WORK("Work"),
    HEALTH("Health"),
    ERRANDS("Errands");

    companion object {
        fun fromRaw(raw: String?): ReminderCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class ChecklistPriority(val label: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High");

    companion object {
        fun fromRaw(raw: String?): ChecklistPriority =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

@Keep
@IgnoreExtraProperties
data class Reminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val date: String = DateHelpers.todayIso(),
    val time: String = "09:00",
    val notes: String = "",
    val category: String = ReminderCategory.PERSONAL.name,
    val notificationEnabled: Boolean = true,
    val notifyMinutesBefore: Long = 10L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ReminderCategory get() = ReminderCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class Alarm(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val hour: Long = 7L,
    val minute: Long = 0L,
    val repeatDays: List<Long> = emptyList(),
    val active: Boolean = true,
    val gentleChime: Boolean = true,
    val vibrate: Boolean = true,
    val notifyMinutesBefore: Long = 10L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChecklistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val priority: String = ChecklistPriority.NORMAL.name,
    val dueDate: String? = null,
    val reminderTime: String? = null,
    val notifyTenMinBefore: Boolean = true,
    val notifyMinutesBefore: Long = 10L,
    val dailyTask: Boolean = false,
    val pausedDate: String? = null,
    val lastCompletedDate: String? = null,
    val alarmEnabled: Boolean = false,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: ChecklistPriority get() = ChecklistPriority.fromRaw(priority)

    fun effectiveCompleted(todayIso: String = DateHelpers.todayIso()): Boolean =
        if (dailyTask) lastCompletedDate == todayIso else completed

    fun pausedForDate(todayIso: String = DateHelpers.todayIso()): Boolean =
        dailyTask && pausedDate == todayIso
}

@Keep
@IgnoreExtraProperties
data class Birthday(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personName: String = "",
    val birthMonth: Long = 1L,
    val birthDay: Long = 1L,
    val birthYear: Long? = null,
    val relationship: String = "",
    val notes: String = "",
    val notifyHour: Long = 8L,
    val notifyMinute: Long = 0L,
    val notifyTwoDaysBefore: Boolean = true,
    val notifyDaysBefore: Long = 2L,
    val notifyOnDay: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DateHelpers {
    private val isoPattern = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val timePattern = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

    fun isValidIsoDate(value: String): Boolean = isoPattern.matches(value)
    fun isValidTime24(value: String): Boolean = timePattern.matches(value)

    fun todayIso(): String = formatIso(Calendar.getInstance())

    fun formatIso(cal: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

    fun parseIso(iso: String): Calendar {
        val cal = Calendar.getInstance()
        val parsed = try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)
        } catch (_: Exception) {
            null
        }
        if (parsed != null) {
            cal.time = parsed
        }
        return cal
    }

    fun addDays(iso: String, days: Int): String {
        val cal = parseIso(iso)
        cal.add(Calendar.DAY_OF_YEAR, days)
        return formatIso(cal)
    }

    fun shiftMonth(iso: String, monthsDelta: Int): String {
        val cal = parseIso(iso)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthsDelta)
        return formatIso(cal)
    }

    fun yearMonthPair(iso: String): Pair<Int, Int> {
        val cal = parseIso(iso)
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun isoForYearMonth(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased.coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return formatIso(cal)
    }

    fun monthGridDays(iso: String): List<String?> {
        val cal = parseIso(iso).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val firstIsoDay = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val leadingBlanks = firstIsoDay - 1
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = ArrayList<String?>(leadingBlanks + daysInMonth + 7)
        repeat(leadingBlanks) { cells.add(null) }
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            cells.add(formatIso(cal))
        }
        while (cells.size % 7 != 0) {
            cells.add(null)
        }
        return cells
    }

    fun displayFullDate(iso: String): String {
        val cal = parseIso(iso)
        return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
    }

    fun displayMonthYear(iso: String): String {
        val cal = parseIso(iso)
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun displayMonthDay(monthOneBased: Int, day: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2024) // leap year so Feb 29 renders accurately
            set(Calendar.MONTH, (monthOneBased - 1).coerceIn(0, 11))
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
        }
        return SimpleDateFormat("MMMM d", Locale.getDefault()).format(cal.time)
    }

    fun displayShortDate(iso: String): String {
        val today = todayIso()
        val tomorrow = addDays(today, 1)
        val yesterday = addDays(today, -1)
        return when (iso) {
            today -> "Today"
            tomorrow -> "Tomorrow"
            yesterday -> "Yesterday"
            else -> {
                val cal = parseIso(iso)
                SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(cal.time)
            }
        }
    }

    fun displayChecklistDayHeader(iso: String?): String {
        if (iso.isNullOrBlank()) return "Anytime"
        val today = todayIso()
        val tomorrow = addDays(today, 1)
        val yesterday = addDays(today, -1)
        return when {
            iso == today -> "Today · ${SimpleDateFormat("MMM d", Locale.getDefault()).format(parseIso(iso).time)}"
            iso == tomorrow -> "Tomorrow · ${SimpleDateFormat("MMM d", Locale.getDefault()).format(parseIso(iso).time)}"
            iso == yesterday -> "Yesterday · ${SimpleDateFormat("MMM d", Locale.getDefault()).format(parseIso(iso).time)}"
            else -> SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(parseIso(iso).time)
        }
    }

    fun isPastDate(iso: String): Boolean = iso < todayIso()

    fun weekdayLabel(iso: String): String {
        val cal = parseIso(iso)
        return SimpleDateFormat("EEE", Locale.getDefault()).format(cal.time).take(3)
    }

    fun dayOfMonth(iso: String): Int = parseIso(iso).get(Calendar.DAY_OF_MONTH)

    fun weekDaysStarting(centerIso: String): List<String> {
        val cal = parseIso(centerIso)
        cal.add(Calendar.DAY_OF_YEAR, -2)
        return List(7) { offset ->
            val day = cal.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, offset)
            formatIso(day)
        }
    }

    fun formatTime24(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formatTime12(time24: String): String {
        val parts = time24.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return time24
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return time24
        return formatTime12(h, m)
    }

    fun formatTime12(hour: Int, minute: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
        }
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
    }

    fun formatLeadTime(minutes: Int, compact: Boolean = false): String {
        val m = minutes.coerceIn(0, 1440)
        return when {
            m == 0 -> if (compact) "At time" else "At scheduled time"
            m % 1440 == 0 -> {
                val d = m / 1440
                if (compact) "-${d}d" else "$d day before"
            }
            m % 60 == 0 -> {
                val h = m / 60
                if (compact) "-${h}h" else if (h == 1) "1 hr before" else "$h hrs before"
            }
            m > 60 -> {
                val h = m / 60
                val rem = m % 60
                if (compact) "-${h}h${rem}m" else "${h}h ${rem}m before"
            }
            else -> if (compact) "-${m}m" else "$m min before"
        }
    }

    fun timeDigits(hour: Int, minute: Int): Pair<String, String> {
        val hour12 = when (val h = hour % 12) {
            0 -> 12
            else -> h
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format(Locale.getDefault(), "%d:%02d", hour12, minute.coerceIn(0, 59)) to amPm
    }

    fun parseTime24(time24: String): Pair<Int, Int> {
        val parts = time24.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h to m
    }

    fun greetingForNow(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 5 -> "Peaceful night"
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            hour < 21 -> "Good evening"
            else -> "Wind down"
        }
    }

    fun dayLabel(dayIso: Long): String = when (dayIso.toInt()) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "T"
        5 -> "F"
        6 -> "S"
        7 -> "S"
        else -> ""
    }

    fun repeatSummary(days: List<Long>): String {
        val sorted = days.map { it.toInt() }.filter { it in 1..7 }.distinct().sorted()
        return when {
            sorted.isEmpty() -> "Once"
            sorted == listOf(1, 2, 3, 4, 5, 6, 7) -> "Every day"
            sorted == listOf(1, 2, 3, 4, 5) -> "Weekdays"
            sorted == listOf(6, 7) -> "Weekends"
            else -> {
                val names = mapOf(
                    1 to "Mon", 2 to "Tue", 3 to "Wed",
                    4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun"
                )
                sorted.mapNotNull { names[it] }.joinToString(", ")
            }
        }
    }

    fun nextAlarmCountdown(hour: Int, minute: Int, repeatDays: List<Long>): String {
        val nextMillis = nextAlarmTriggerMillis(hour, minute, repeatDays)
        val diffMinutes = ((nextMillis - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
        val days = diffMinutes / (60 * 24)
        val hours = (diffMinutes % (60 * 24)) / 60
        val mins = diffMinutes % 60
        return when {
            days > 0 -> "in ${days}d ${hours}h"
            hours > 0 -> "in ${hours}h ${mins}m"
            else -> "in ${mins}m"
        }
    }

    fun nextAlarmTriggerMillis(
        hour: Int,
        minute: Int,
        repeatDays: List<Long>,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val candidate = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val activeIsoDays = repeatDays.map { it.toInt() }.filter { it in 1..7 }.toSet()
        if (activeIsoDays.isEmpty()) {
            if (!candidate.after(now)) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }
        for (offset in 0..7) {
            val check = candidate.clone() as Calendar
            check.add(Calendar.DAY_OF_YEAR, offset)
            val isoDay = calendarDayToIso(check.get(Calendar.DAY_OF_WEEK))
            if (isoDay in activeIsoDays && check.after(now)) {
                return check.timeInMillis
            }
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    private fun calendarDayToIso(calDay: Int): Int = when (calDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}

/**
 * Pure date/time trigger computation shared between AlarmScheduler and JVM unit tests.
 */
object TriggerMath {
    const val TEN_MINUTES_MILLIS = 10L * 60L * 1000L

    /** Returns exact epoch millis for a task's target [dateIso] + [time24], or today if date omitted. */
    fun taskAlarmMillis(
        dateIso: String?,
        time24: String,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val (hour, minute) = DateHelpers.parseTime24(time24)
        val effectiveDate = dateIso?.takeIf { DateHelpers.isValidIsoDate(it) }
            ?: DateHelpers.formatIso(now)
        val cal = DateHelpers.parseIso(effectiveDate).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // If no explicit date was chosen and time already passed today, move to tomorrow.
        if (dateIso.isNullOrBlank() && !cal.after(now)) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /** Returns exact epoch millis for the advance notification fired [minutesBefore] target millis. */
    fun advanceNotificationMillis(targetMillis: Long, minutesBefore: Int): Long =
        targetMillis - (minutesBefore.coerceIn(0, 1440).toLong() * 60_000L)

    /** Returns the next daily occurrence epoch millis at [time24]. If [skipToday], always targets tomorrow. */
    fun nextDailyOccurrenceMillis(
        time24: String,
        now: Calendar = Calendar.getInstance(),
        skipToday: Boolean = false
    ): Long {
        val (hour, minute) = DateHelpers.parseTime24(time24)
        val cal = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (skipToday || !cal.after(now)) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /** Returns epoch millis for the gentle notification fired 10 minutes before [taskAlarmMillis]. */
    fun taskTenMinBeforeMillis(
        dateIso: String?,
        time24: String,
        now: Calendar = Calendar.getInstance()
    ): Long = taskAlarmMillis(dateIso, time24, now) - TEN_MINUTES_MILLIS

    /** Resolves the next calendar occurrence of a birthday (handles Feb 29 safely in non-leap years). */
    fun nextBirthdayCalendar(
        birthMonth: Int,
        birthDay: Int,
        notifyHour: Int = 8,
        notifyMinute: Int = 0,
        now: Calendar = Calendar.getInstance(),
        includePastToday: Boolean = true
    ): Calendar {
        val startYear = now.get(Calendar.YEAR)
        val candidate = buildSafeDate(startYear, birthMonth, birthDay, notifyHour, notifyMinute)
        val todayStart = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val candStart = (candidate.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val isBeforeToday = candStart.before(todayStart)
        val passedToday = !includePastToday && !candidate.after(now)
        return if (isBeforeToday || passedToday) {
            buildSafeDate(startYear + 1, birthMonth, birthDay, notifyHour, notifyMinute)
        } else {
            candidate
        }
    }

    private fun buildSafeDate(
        year: Int,
        monthOneBased: Int,
        day: Int,
        hour: Int,
        minute: Int
    ): Calendar = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, (monthOneBased - 1).coerceIn(0, 11))
        val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
        set(Calendar.DAY_OF_MONTH, day.coerceIn(1, maxDay))
        set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    fun daysUntilNextBirthday(
        birthMonth: Int,
        birthDay: Int,
        now: Calendar = Calendar.getInstance()
    ): Int {
        val next = nextBirthdayCalendar(birthMonth, birthDay, 0, 0, now, includePastToday = true)
        val todayStart = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = next.timeInMillis - todayStart.timeInMillis
        return (diffMs / (24L * 60L * 60L * 1000L)).toInt().coerceAtLeast(0)
    }

    fun turningAge(
        birthMonth: Int,
        birthDay: Int,
        birthYear: Int?,
        now: Calendar = Calendar.getInstance()
    ): Int? {
        if (birthYear == null || birthYear < 1900) return null
        val next = nextBirthdayCalendar(birthMonth, birthDay, 0, 0, now, includePastToday = true)
        return (next.get(Calendar.YEAR) - birthYear).takeIf { it > 0 }
    }

    /** Returns the next future trigger millis for the "[daysBefore] days before birthday" notification. */
    fun birthdayDaysBeforeMillis(
        birthMonth: Int,
        birthDay: Int,
        daysBefore: Int,
        notifyHour: Int,
        notifyMinute: Int,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val safeDays = daysBefore.coerceIn(0, 30)
        val bday = nextBirthdayCalendar(birthMonth, birthDay, notifyHour, notifyMinute, now, includePastToday = true)
        bday.add(Calendar.DAY_OF_YEAR, -safeDays)
        if (!bday.after(now)) {
            val nextYear = nextBirthdayCalendar(
                birthMonth, birthDay, notifyHour, notifyMinute,
                (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, safeDays + 1) },
                includePastToday = true
            )
            nextYear.add(Calendar.DAY_OF_YEAR, -safeDays)
            return nextYear.timeInMillis
        }
        return bday.timeInMillis
    }

    /** Returns the next future trigger millis for the "2 days before birthday" notification. */
    fun birthdayTwoDaysBeforeMillis(
        birthMonth: Int,
        birthDay: Int,
        notifyHour: Int,
        notifyMinute: Int,
        now: Calendar = Calendar.getInstance()
    ): Long = birthdayDaysBeforeMillis(birthMonth, birthDay, 2, notifyHour, notifyMinute, now)

    /** Returns the next future trigger millis for the "On birthday day" notification. */
    fun birthdayOnDayMillis(
        birthMonth: Int,
        birthDay: Int,
        notifyHour: Int,
        notifyMinute: Int,
        now: Calendar = Calendar.getInstance()
    ): Long = nextBirthdayCalendar(
        birthMonth = birthMonth,
        birthDay = birthDay,
        notifyHour = notifyHour,
        notifyMinute = notifyMinute,
        now = now,
        includePastToday = false
    ).timeInMillis
}
