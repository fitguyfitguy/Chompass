package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HourlyActiveHistoryTest {
    private val complete = List(HourlyActiveHistory.HOURS) { 0 }
    private val gappy = List(HourlyActiveHistory.HOURS) { hour -> if (hour == 3) -1 else 0 }

    @Test
    fun recentCompleteDay_isReread() {
        assertTrue(HourlyActiveHistory.needsRefresh(complete, daysAgo = 1))
        assertTrue(HourlyActiveHistory.needsRefresh(complete, daysAgo = 2))
        assertFalse(HourlyActiveHistory.needsRefresh(complete, daysAgo = 3))
    }

    @Test
    fun incompleteOlderDay_isReread() {
        assertTrue(HourlyActiveHistory.needsRefresh(gappy, daysAgo = 10))
        assertTrue(HourlyActiveHistory.needsRefresh(null, daysAgo = 10))
    }

    @Test
    fun sanitize_dropsOldMalformedAndEmptyDays() {
        val today = LocalDate.of(2026, 8, 10)
        val keep = today.minusDays(3).toString()
        val old = today.minusDays(DayTypeActiveStats.HISTORY_KEEP_DAYS.toLong() + 1).toString()
        val kept = HourlyActiveHistory.sanitize(
            mapOf(
                keep to complete,
                old to complete,
                "not-a-date" to complete,
                "2026-08-09" to List(23) { 0 },
                "2026-08-08" to HourlyActiveHistory.emptyDay(),
            ),
            today,
        )
        assertEquals(setOf(keep), kept.keys)
    }

    @Test
    fun mergeDay_replacesAValidDayAndRemovesAnAllMissingOne() {
        val today = LocalDate.of(2026, 8, 10)
        val day = today.minusDays(1)
        assertEquals(mapOf(day.toString() to complete), HourlyActiveHistory.mergeDay(emptyMap(), day, complete, today))
        val withDay = mapOf(day.toString() to complete, today.minusDays(2).toString() to complete)
        assertEquals(
            setOf(today.minusDays(2).toString()),
            HourlyActiveHistory.mergeDay(withDay, day, HourlyActiveHistory.emptyDay(), today).keys,
        )
    }

    @Test
    fun isComplete_requiresTwentyFourSampledHours() {
        assertEquals(List(24) { -1 }, HourlyActiveHistory.emptyDay())
        assertTrue(HourlyActiveHistory.isComplete(complete))
        assertFalse(HourlyActiveHistory.isComplete(null))
        assertFalse(HourlyActiveHistory.isComplete(HourlyActiveHistory.emptyDay()))
    }
}
