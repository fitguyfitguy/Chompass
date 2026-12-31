package app.chompass.ui.home

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealCatalog
import app.chompass.models.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

class FoodLogTimeTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 8, 31)
    private val now = today.atTime(19, 30, 45).atZone(zone).toInstant()

    @Test
    fun todayWithoutOverride_keepsNowIncludingSeconds() {
        assertEquals(now, timestampForLogging(today, now, zone, timeOverride = null))
    }

    @Test
    fun todayWithOverride_usesThatClockOnToday() {
        val stamped = timestampForLogging(today, now, zone, LocalTime.of(13, 0))
        val zoned = stamped.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(LocalTime.of(13, 0), zoned.toLocalTime())
    }

    @Test
    fun pastDayWithoutOverride_keepsWallClockTimeOfDay() {
        val yesterday = today.minusDays(1)
        val stamped = timestampForLogging(yesterday, now, zone, timeOverride = null)
        val zoned = stamped.atZone(zone)
        assertEquals(yesterday, zoned.toLocalDate())
        assertEquals(LocalTime.of(19, 30, 45), zoned.toLocalTime())
    }

    @Test
    fun pastDayWithOverride_usesOverrideClock() {
        val yesterday = today.minusDays(1)
        val stamped = timestampForLogging(yesterday, now, zone, LocalTime.of(13, 5, 59))
        val zoned = stamped.atZone(zone)
        assertEquals(yesterday, zoned.toLocalDate())
        assertEquals(LocalTime.of(13, 5), zoned.toLocalTime())
    }

    @Test
    fun futureDayWithoutOverride_keepsWallClockOnThatDate() {
        val tomorrow = today.plusDays(1)
        val stamped = timestampForLogging(tomorrow, now, zone, timeOverride = null)
        val zoned = stamped.atZone(zone)
        assertEquals(tomorrow, zoned.toLocalDate())
        assertEquals(LocalTime.of(19, 30, 45), zoned.toLocalTime())
    }

    @Test
    fun canAdvanceDiaryDay_allowsEightWeeksThenStops() {
        assertTrue(canAdvanceDiaryDay(today, today))
        assertTrue(canAdvanceDiaryDay(today.plusWeeks(8).minusDays(1), today))
        assertTrue(!canAdvanceDiaryDay(today.plusWeeks(8), today))
    }

    @Test
    fun mealId_followsCatalogAtOverride() {
        val catalog = MealCatalog.Default
        assertEquals("lunch", mealIdForLogging(catalog, LocalTime.of(13, 0), LocalTime.of(19, 30)))
        assertEquals("dinner", mealIdForLogging(catalog, timeOverride = null, nowTime = LocalTime.of(19, 30)))
        assertEquals("breakfast", mealIdForLogging(catalog, LocalTime.of(8, 0), LocalTime.of(19, 30)))
    }

    // Paste at original times, onto another day: the Original branch keeps the
    // source clock and meal slot (ignores the session override).
    @Test
    fun pasteOriginalTimes_anotherDay_keepsSourceClock() {
        val source = Instant.parse("2026-08-20T08:30:15Z")
        val target = today.plusDays(3)
        val stamped = pasteTimestamp(
            PasteTime.Original,
            target,
            sourceTimestamp = source,
            now = now,
            zone = zone,
            logTimeOverride = LocalTime.of(13, 0),
        )
        val zoned = stamped.atZone(zone)
        assertEquals(target, zoned.toLocalDate())
        assertEquals(LocalTime.of(8, 30, 15), zoned.toLocalTime())
        assertEquals(
            MealType.BREAKFAST.id,
            pasteMealType(
                PasteTime.Original,
                sourceMealType = MealType.BREAKFAST.id,
                timesEnabled = true,
                catalog = MealCatalog.Default,
                logTimeOverride = null,
                nowTime = LocalTime.of(19, 30),
            ),
        )
    }

    // "Tomorrow" paste at original times resolves to the next local date.
    @Test
    fun pasteTomorrow_isNextLocalDate() {
        val tomorrow = today.plusDays(1)
        val source = Instant.parse("2026-08-20T08:30:15Z")
        val stamped = pasteTimestamp(
            PasteTime.Original,
            tomorrow,
            sourceTimestamp = source,
            now = now,
            zone = zone,
            logTimeOverride = null,
        )
        assertEquals(tomorrow, stamped.atZone(zone).toLocalDate())
    }

    // Current-time paste with a session clock override uses that clock, not now.
    @Test
    fun pasteCurrentTime_usesSessionOverride() {
        val override = LocalTime.of(13, 0)
        val stamped = pasteTimestamp(
            PasteTime.Logging,
            today,
            sourceTimestamp = Instant.parse("2026-08-20T08:30:15Z"),
            now = now,
            zone = zone,
            logTimeOverride = override,
        )
        val zoned = stamped.atZone(zone)
        assertEquals(today, zoned.toLocalDate())
        assertEquals(override, zoned.toLocalTime())
    }

    // Current-time paste re-slots the meal to the logging clock; the
    // original-times path keeps the source meal id.
    @Test
    fun pasteMealId_reslottedOnlyAtCurrentTime() {
        val catalog = MealCatalog.Default
        val sourceMeal = MealType.BREAKFAST.id
        val currentTime = LocalTime.of(19, 30)
        // Logging with times on re-slots to the current clock.
        assertEquals(
            "dinner",
            pasteMealType(PasteTime.Logging, sourceMeal, timesEnabled = true, catalog, logTimeOverride = null, currentTime),
        )
        // Logging with times off keeps the source slot.
        assertEquals(
            sourceMeal,
            pasteMealType(PasteTime.Logging, sourceMeal, timesEnabled = false, catalog, logTimeOverride = null, currentTime),
        )
        // Original always keeps the source slot, even with times on.
        assertEquals(
            sourceMeal,
            pasteMealType(PasteTime.Original, sourceMeal, timesEnabled = true, catalog, logTimeOverride = null, currentTime),
        )
    }

    @Test
    fun loggingSlotFor_keepsTemplateWhenTimesOff() {
        val catalog = MealCatalog.Default
        assertEquals(
            "dinner",
            loggingSlotFor("dinner", timesEnabled = false, catalog, LocalTime.of(8, 0), LocalTime.of(19, 30)),
        )
        assertEquals(
            "breakfast",
            loggingSlotFor("dinner", timesEnabled = true, catalog, LocalTime.of(8, 0), LocalTime.of(19, 30)),
        )
    }

    @Test
    fun suggestedSlotFor_otherWhenTimesOff() {
        val catalog = MealCatalog.Default
        assertEquals(MealType.OTHER.id, suggestedSlotFor(timesEnabled = false, catalog, LocalTime.of(13, 0)))
        assertEquals("lunch", suggestedSlotFor(timesEnabled = true, catalog, LocalTime.of(13, 0)))
    }

    @Test
    fun reviewSlotFor_savedMealFollowsClockWhenTimesOn() {
        val catalog = MealCatalog.Default
        assertEquals(
            "breakfast",
            reviewSlotFor("dinner", timesEnabled = true, catalog, null, LocalTime.of(8, 0)),
        )
        assertEquals(
            "dinner",
            reviewSlotFor("dinner", timesEnabled = false, catalog, null, LocalTime.of(8, 0)),
        )
    }

    @Test
    fun reviewSlotFor_freshAnalysisUsesSuggested() {
        val catalog = MealCatalog.Default
        assertEquals(
            "lunch",
            reviewSlotFor(null, timesEnabled = true, catalog, null, LocalTime.of(13, 0)),
        )
        assertEquals(
            MealType.OTHER.id,
            reviewSlotFor(null, timesEnabled = false, catalog, null, LocalTime.of(13, 0)),
        )
    }

    @Test
    fun siblings_sameMealSameDay_excludesSelfAndOtherSlots() {
        val lunch = Instant.parse("2026-08-31T13:00:00Z")
        val later = Instant.parse("2026-08-31T19:00:00Z")
        val a = entry("a", lunch, MealType.LUNCH.id)
        val b = entry("b", Instant.parse("2026-08-31T13:05:00Z"), MealType.LUNCH.id)
        val dinner = entry("c", later, MealType.DINNER.id)
        val otherDay = entry("d", Instant.parse("2026-08-30T13:00:00Z"), MealType.LUNCH.id)
        val siblings = siblingEntriesForTimeApply(listOf(a, b, dinner, otherDay), a, zone)
        assertEquals(listOf(b.id), siblings.map { it.id })
        assertTrue(siblingEntriesForTimeApply(listOf(a), a, zone).isEmpty())
    }

    @Test
    fun reviewLogTimeAfterOverride_appliesOverrideWhenUntouched() {
        val current = LocalTime.of(11, 0)
        val override = LocalTime.of(13, 0, 30)
        assertEquals(
            LocalTime.of(13, 0),
            reviewLogTimeAfterOverride(current, override, touched = false),
        )
    }

    @Test
    fun reviewLogTimeAfterOverride_keepsPickerWhenTouched() {
        val current = LocalTime.of(11, 0)
        val override = LocalTime.of(13, 0)
        assertEquals(
            current,
            reviewLogTimeAfterOverride(current, override, touched = true),
        )
    }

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

    @Test
    fun selectedDayAfterMidnight_followsTodayButKeepsAPickedDay() {
        val yesterday = java.time.LocalDate.of(2026, 12, 31)
        val today = yesterday.plusDays(1)
        org.junit.Assert.assertEquals(today, selectedDayAfterMidnight(yesterday, yesterday, today))
        val picked = yesterday.minusDays(3)
        org.junit.Assert.assertEquals(picked, selectedDayAfterMidnight(picked, yesterday, today))
        org.junit.Assert.assertEquals(today, selectedDayAfterMidnight(today, today, today))
    }

    @Test
    fun copyDays_reachIntoTheNextYear() {
        assertEquals(2027, copyDayYears(LocalDate.of(2026, 12, 31)).last)
        assertEquals(2026, copyDayYears(LocalDate.of(2026, 6, 1)).last)
    }
}
