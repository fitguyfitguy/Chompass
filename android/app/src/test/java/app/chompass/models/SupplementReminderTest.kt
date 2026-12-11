package app.chompass.models

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SupplementReminderTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parse_blankOrMissingReadsAsNone() {
        assertEquals(emptyList<SupplementReminder>(), parseSupplementReminders(null, json))
        assertEquals(emptyList<SupplementReminder>(), parseSupplementReminders("  ", json))
    }

    @Test
    fun parse_corruptReadsAsNone() {
        assertEquals(emptyList<SupplementReminder>(), parseSupplementReminders("{not json", json))
        assertEquals(emptyList<SupplementReminder>(), parseSupplementReminders("""[{"name":1}]""", json))
    }

    @Test
    fun parse_validRoundTripsAndNormalizes() {
        val stored = listOf(
            SupplementReminder(name = " Creatine ", timesMinutes = listOf(8 * 60 + 30, 8 * 60)),
            SupplementReminder(name = " ", timesMinutes = listOf(8 * 60)),
        ).encodeSupplementReminders(json)
        val parsed = parseSupplementReminders(stored, json)
        assertEquals(1, parsed.size)
        assertEquals("Creatine", parsed[0].name)
        assertEquals(listOf(8 * 60, 8 * 60 + 30), parsed[0].timesMinutes)
    }
}
