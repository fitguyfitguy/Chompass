package app.chompass.services

import app.chompass.models.SupplementReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SupplementReminderPlannerTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun millis(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val today: LocalDate = LocalDate.of(2026, 12, 10)

    private fun reminder(
        name: String,
        enabled: Boolean = true,
        vararg timesMinutes: Int,
    ) = SupplementReminder(name = name, enabled = enabled, timesMinutes = timesMinutes.toList())

    @Test
    fun next_picksSoonestTimeToday() {
        val plan = SupplementReminderPlanner.next(
            listOf(reminder("Creatine", timesMinutes = intArrayOf(20 * 60, 8 * 60))),
            nowMillis = millis(today, 7, 0),
            zone = zone,
        )
        assertEquals(millis(today, 8, 0), plan?.nextFireMillis)
        assertEquals(8 * 60, plan?.minutesOfDay)
    }

    @Test
    fun next_rollsToTomorrowWhenAllTimesPassed() {
        val plan = SupplementReminderPlanner.next(
            listOf(reminder("Vitamin D", timesMinutes = intArrayOf(8 * 60))),
            nowMillis = millis(today, 9, 0),
            zone = zone,
        )
        assertEquals(millis(today.plusDays(1), 8, 0), plan?.nextFireMillis)
    }

    @Test
    fun next_skipsDisabledSupplements() {
        val plan = SupplementReminderPlanner.next(
            listOf(
                reminder("Creatine", enabled = false, timesMinutes = intArrayOf(8 * 60)),
                reminder("Vitamin D", timesMinutes = intArrayOf(21 * 60)),
            ),
            nowMillis = millis(today, 7, 0),
            zone = zone,
        )
        assertEquals(millis(today, 21, 0), plan?.nextFireMillis)
        assertEquals(21 * 60, plan?.minutesOfDay)
    }

    @Test
    fun next_nullWhenNothingEnabled() {
        assertNull(
            SupplementReminderPlanner.next(
                listOf(reminder("Creatine", enabled = false, timesMinutes = intArrayOf(8 * 60))),
                nowMillis = millis(today, 7, 0),
                zone = zone,
            ),
        )
        assertNull(SupplementReminderPlanner.next(emptyList(), millis(today, 7, 0), zone))
    }

    @Test
    fun next_ignoresBlankNamesAndEmptyTimes() {
        val plan = SupplementReminderPlanner.next(
            listOf(
                reminder("  ", timesMinutes = intArrayOf(8 * 60)),
                reminder("Omega-3", timesMinutes = intArrayOf()),
            ),
            nowMillis = millis(today, 7, 0),
            zone = zone,
        )
        assertNull(plan)
    }

    @Test
    fun dueNamesAtMinutes_listsEverySupplementDueAtThatMinute() {
        val due = SupplementReminderPlanner.dueNamesAtMinutes(
            listOf(
                reminder("Creatine", timesMinutes = intArrayOf(8 * 60)),
                reminder("Vitamin D", timesMinutes = intArrayOf(8 * 60, 21 * 60)),
                reminder("Omega-3", timesMinutes = intArrayOf(21 * 60)),
                reminder("Melatonin", enabled = false, timesMinutes = intArrayOf(8 * 60)),
            ),
            minutesOfDay = 8 * 60,
        )
        assertEquals(listOf("Creatine", "Vitamin D"), due)
    }

    @Test
    fun dueNamesAtMinutes_emptyWhenNoSupplementMatches() {
        val due = SupplementReminderPlanner.dueNamesAtMinutes(
            listOf(reminder("Creatine", timesMinutes = intArrayOf(8 * 60))),
            minutesOfDay = 9 * 60,
        )
        assertEquals(emptyList<String>(), due)
    }

    @Test
    fun dueNamesAtMinutes_matchesConfiguredMinuteWhenFireClockShifted() {
        // Late or DST-shifted fires carry the configured minutes, so a 02:30
        // supplement still posts when the alarm actually fires at 03:30.
        val due = SupplementReminderPlanner.dueNamesAtMinutes(
            listOf(reminder("Night dose", timesMinutes = intArrayOf(2 * 60 + 30))),
            minutesOfDay = 2 * 60 + 30,
        )
        assertEquals(listOf("Night dose"), due)
    }

    @Test
    fun next_fireInstantIsStrictlyAfterNow() {
        // At exactly 08:00 the next fire is tomorrow 08:00, never the instant that just passed.
        val plan = SupplementReminderPlanner.next(
            listOf(reminder("Creatine", timesMinutes = intArrayOf(8 * 60))),
            nowMillis = millis(today, 8, 0),
            zone = zone,
        )
        assertEquals(millis(today.plusDays(1), 8, 0), plan?.nextFireMillis)
    }
}
