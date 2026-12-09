package app.chompass.services

import org.junit.After
import org.junit.Before
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import java.time.ZonedDateTime

/**
 * The daily fast-start clock anchor (docs/local/PLAN_FASTING_TRACKER.md §7d):
 * nextFastingStartMillis is shared by the auto-start alarm, the start nudge,
 * and the Home bar, so all three must agree on "when the fast starts".
 */
class FastingStartTimeTest {
    private val previousTz: TimeZone = TimeZone.getDefault()

    @Before
    fun pinBerlin() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
    }

    @After
    fun restoreTz() {
        TimeZone.setDefault(previousTz)
    }

    private fun at(iso: String): Long = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    @Test
    fun nextStart_isTodayWhenNowIsBeforeIt() = runBlocking {
        // 19:00 Europe/Berlin on a day, start time 20:00 → today 20:00.
        val now = at("2026-08-24T19:00:00+02:00")
        val next = nextFastingStartMillis(20, 0, now)
        val zoned = Instant.ofEpochMilli(next).atZone(ZoneId.of("Europe/Berlin"))
        assertEquals("2026-08-24", zoned.toLocalDate().toString())
        assertEquals(20, zoned.hour)
    }

    @Test
    fun nextStart_isTomorrowWhenNowIsPastIt() = runBlocking {
        val now = at("2026-08-24T21:00:00+02:00")
        val next = nextFastingStartMillis(20, 0, now)
        val zoned = Instant.ofEpochMilli(next).atZone(ZoneId.of("Europe/Berlin"))
        assertEquals("2026-08-25", zoned.toLocalDate().toString())
        assertEquals(20, zoned.hour)
    }

    @Test
    fun nextStart_honorsMinutes() = runBlocking {
        val now = at("2026-08-24T07:30:00+02:00")
        val next = nextFastingStartMillis(8, 15, now)
        val zoned = Instant.ofEpochMilli(next).atZone(ZoneId.of("Europe/Berlin"))
        assertEquals(8, zoned.hour)
        assertEquals(15, zoned.minute)
    }

    @Test
    fun nextStart_isNotTomorrowExactlyAtTheBoundary() = runBlocking {
        // At exactly 20:00 the start is "now" (returned as today); callers
        // treat >= now as due.
        val now = at("2026-08-24T20:00:00+02:00")
        val next = nextFastingStartMillis(20, 0, now)
        val zoned = Instant.ofEpochMilli(next).atZone(ZoneId.of("Europe/Berlin"))
        assertEquals("2026-08-24", zoned.toLocalDate().toString())
        assertEquals(now, next)
    }

    @Test
    fun nextStart_staysAtTheWallClockTimeAcrossDstFallBack() = runBlocking {
        // Berlin leaves DST on 2026-10-25 (25-hour day).
        val next = nextFastingStartMillis(20, 0, at("2026-10-24T21:00:00+02:00"))
        assertEquals(at("2026-10-25T20:00:00+01:00"), next)
    }

    @Test
    fun nextStart_staysAtTheWallClockTimeAcrossDstSpringForward() = runBlocking {
        // Berlin enters DST on 2026-03-29 (23-hour day).
        val next = nextFastingStartMillis(20, 0, at("2026-03-28T21:00:00+01:00"))
        assertEquals(at("2026-03-29T20:00:00+02:00"), next)
    }
}
