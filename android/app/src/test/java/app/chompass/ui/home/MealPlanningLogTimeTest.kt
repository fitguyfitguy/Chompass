package app.chompass.ui.home

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealCatalog
import app.chompass.models.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class MealPlanningLogTimeTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 9, 16)
    private val now = today.atTime(19, 30, 45).atZone(zone).toInstant()
    private val catalog = MealCatalog.Default

    // plannedFor truth table

    @Test
    fun plannedFor_modeOff_alwaysFalse() {
        assertFalse(plannedFor(false, planAction = true, entryTimestamp = laterToday(), now = now))
        assertFalse(plannedFor(false, planAction = false, entryTimestamp = tomorrowStamp(), now = now))
    }

    @Test
    fun plannedFor_modeOn_planActionTrueEvenPast() {
        assertTrue(plannedFor(true, planAction = true, entryTimestamp = now.minusSeconds(3600), now = now))
        assertTrue(plannedFor(true, planAction = true, entryTimestamp = tomorrowStamp(), now = now))
    }

    @Test
    fun plannedFor_mealPrepToggle_trueEvenForPastTodayTime() {
        // #204: the explicit toggle passes planAction=true, so a past same-day
        // clock time still saves as planned prep.
        val pastToday = today.atTime(12, 0).atZone(zone).toInstant()
        assertTrue(plannedFor(true, planAction = true, entryTimestamp = pastToday, now = now))
        assertFalse(plannedFor(true, planAction = false, entryTimestamp = pastToday, now = now))
    }

    @Test
    fun plannedFor_modeOn_futureTimestampTrue() {
        assertTrue(plannedFor(true, planAction = false, entryTimestamp = tomorrowStamp(), now = now))
        assertTrue(plannedFor(true, planAction = false, entryTimestamp = laterToday(), now = now))
    }

    @Test
    fun plannedFor_modeOn_nowOrPastFalse() {
        assertFalse(plannedFor(true, planAction = false, entryTimestamp = now, now = now))
        assertFalse(
            plannedFor(
                true, planAction = false,
                entryTimestamp = today.minusDays(1).atTime(19, 30).atZone(zone).toInstant(),
                now = now,
            ),
        )
        assertFalse(
            plannedFor(
                true, planAction = false,
                entryTimestamp = today.atTime(12, 0).atZone(zone).toInstant(),
                now = now,
            ),
        )
    }

    // confirmPlannedEntry

    @Test
    fun confirm_futurePlanned_movesToTodayNowWithSlotAndClearsFlag() {
        val source = entry("Curry", tomorrow().atTime(12, 0).atZone(zone).toInstant(), MealType.LUNCH.id)
            .copy(planned = true)
        val confirmed = confirmPlannedEntry(
            source, today, now, zone,
            timesEnabled = true, catalog = catalog,
        )
        val zoned = confirmed.timestamp.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(java.time.LocalTime.of(19, 30), zoned.toLocalTime())
        assertEquals("dinner", confirmed.mealType)
        assertFalse(confirmed.planned)
        assertEquals(source.id, confirmed.id)
        assertEquals(source.name, confirmed.name)
    }

    @Test
    fun confirm_futurePlanned_timesOff_keepsTemplateSlot() {
        val source = entry("Curry", tomorrow().atTime(12, 0).atZone(zone).toInstant(), MealType.LUNCH.id)
            .copy(planned = true)
        val confirmed = confirmPlannedEntry(
            source, today, now, zone,
            timesEnabled = false, catalog = catalog,
        )
        assertEquals(MealType.LUNCH.id, confirmed.mealType)
        assertFalse(confirmed.planned)
    }

    @Test
    fun confirm_laterTodayPlanned_movesToNowWithSlotAndClearsFlag() {
        val source = entry("Curry", laterToday(), MealType.DINNER.id).copy(planned = true)
        val confirmed = confirmPlannedEntry(
            source, today, now, zone,
            timesEnabled = true, catalog = catalog,
        )
        val zoned = confirmed.timestamp.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(java.time.LocalTime.of(19, 30), zoned.toLocalTime())
        assertEquals("dinner", confirmed.mealType)
        assertFalse(confirmed.planned)
    }

    @Test
    fun confirm_todayPlanned_stampsCurrentTimeWithSlotAndClearsFlag() {
        val stamp = today.atTime(12, 0).atZone(zone).toInstant()
        val source = entry("Curry", stamp, MealType.LUNCH.id).copy(planned = true)
        val confirmed = confirmPlannedEntry(
            source, today, now, zone,
            timesEnabled = true, catalog = catalog,
        )
        val zoned = confirmed.timestamp.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(java.time.LocalTime.of(19, 30), zoned.toLocalTime())
        assertEquals("dinner", confirmed.mealType)
        assertFalse(confirmed.planned)
    }

    @Test
    fun confirm_pastPlanned_stampsCurrentTimeWithSlotAndClearsFlag() {
        val stamp = today.minusDays(1).atTime(9, 0).atZone(zone).toInstant()
        val source = entry("Curry", stamp, MealType.BREAKFAST.id).copy(planned = true)
        val confirmed = confirmPlannedEntry(
            source, today, now, zone,
            timesEnabled = true, catalog = catalog,
        )
        val zoned = confirmed.timestamp.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(java.time.LocalTime.of(19, 30), zoned.toLocalTime())
        assertEquals("dinner", confirmed.mealType)
        assertFalse(confirmed.planned)
    }

    @Test
    fun confirm_unplannedEntry_unchanged() {
        val source = entry("Curry", tomorrow().atTime(12, 0).atZone(zone).toInstant(), MealType.LUNCH.id)
        assertEquals(
            source,
            confirmPlannedEntry(
                source, today, now, zone,
                timesEnabled = true, catalog = catalog,
            ),
        )
    }

    private fun tomorrow(): LocalDate = today.plusDays(1)

    private fun tomorrowStamp(): Instant = tomorrow().atTime(12, 0).atZone(zone).toInstant()

    private fun laterToday(): Instant = today.atTime(20, 0).atZone(zone).toInstant()

    private fun entry(name: String, timestamp: Instant, mealType: String) = FoodEntry(
        id = UUID.nameUUIDFromBytes(name.toByteArray()),
        name = name,
        calories = 100,
        protein = 0.0,
        carbs = 0.0,
        fat = 0.0,
        timestamp = timestamp,
        source = FoodSource.MANUAL,
        mealType = mealType,
    )
}
