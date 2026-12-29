package app.chompass.data

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedFoodRowsTest {
    private val now = ZonedDateTime.of(2026, 12, 29, 8, 0, 0, 0, ZoneId.of("Europe/Berlin"))

    private fun at(daysAgo: Long, hour: Int, minute: Int = 0) =
        now.minusDays(daysAgo).withHour(hour).withMinute(minute).toInstant()

    private fun log(name: String, daysAgo: Long, hour: Int, planned: Boolean = false, variantOf: String? = null) = FoodEntry(
        name = name, calories = 100, protein = 1.0, carbs = 1.0, fat = 1.0, source = FoodSource.MANUAL,
        timestamp = at(daysAgo, hour), planned = planned, variantOf = variantOf,
    )

    private fun index(vararg entries: FoodEntry) = buildSavedFoodIndex(entries.toList(), emptyList(), now = now.toInstant())

    @Test
    fun `three logs within 90 minutes in 30 days make a food usual`() {
        assertTrue(isUsualAt(listOf(at(1, 7), at(5, 8), at(9, 9, 30)), now))
        assertFalse(isUsualAt(listOf(at(1, 7), at(5, 8)), now))
        assertFalse(isUsualAt(listOf(at(1, 7), at(5, 8), at(9, 9, 31)), now))
        assertFalse(isUsualAt(listOf(at(1, 7), at(5, 8), at(31, 8)), now))
    }

    @Test
    fun `the window wraps around midnight`() {
        val late = now.withHour(23).withMinute(45)
        assertTrue(isUsualAt(listOf(at(1, 0, 30), at(2, 23), at(3, 23, 30)), late))
    }

    @Test
    fun `usual foods lead and everything else keeps its order`() {
        val rows = recentSavedRows(
            index(
                log("Pizza", 0, 7), log("Soup", 1, 19),
                log("Toast", 2, 8), log("Toast", 3, 8), log("Toast", 4, 8),
                log("Cake", 5, 15),
            ),
            now,
        )
        assertEquals(listOf("Toast", "Pizza", "Soup", "Cake"), rows.map { it.name })
        assertEquals(listOf(true, false, false, false), rows.map { it.usualNow })
    }

    @Test
    fun `a daily meal with changing toppings is one usual row`() {
        val rows = recentSavedRows(
            index(
                log("Soup", 0, 7),
                log("Porridge with nuts", 1, 8),
                log("Porridge with banana", 2, 8),
                log("Sunday bowl", 3, 8, variantOf = "porridge with nuts"),
            ),
            now,
        )
        assertEquals(listOf("Porridge with nuts", "Soup"), rows.map { it.name })
        assertTrue(rows[0].usualNow)
        assertEquals(listOf("Porridge with banana", "Sunday bowl"), rows[0].variants.map { it.name })
    }

    @Test
    fun `plans are no evidence for the time of day`() {
        val rows = recentSavedRows(
            index(log("Soup", 0, 7), log("Toast", 1, 8, planned = true), log("Toast", 2, 8), log("Toast", 3, 8)),
            now,
        )
        assertEquals(listOf("Soup", "Toast"), rows.map { it.name })
    }

    @Test
    fun `frequent counts a family together`() {
        val rows = frequentSavedRows(
            index(
                log("Soup", 1, 12), log("Soup", 2, 12),
                log("Porridge with nuts", 1, 8), log("Porridge with banana", 2, 8), log("Porridge", 3, 8),
            ),
        )
        assertEquals(2, rows.size)
        assertTrue(rows[0].name.startsWith("Porridge"))
        assertEquals(2, rows[0].variants.size)
    }

    @Test
    fun `an earlier picked log time still counts the logs of today`() {
        val picked = usualTimeNow(LocalTime.of(7, 0), now)
        assertTrue(isUsualAt(listOf(at(0, 7, 30), at(1, 7), at(2, 7)), picked))
    }
}
