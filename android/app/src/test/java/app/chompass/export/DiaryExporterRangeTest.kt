package app.chompass.export

import app.chompass.models.FoodEntry
import app.chompass.models.WeekStartDay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DiaryExporterRangeTest {
    private val none = emptyList<FoodEntry>()
    private val custom = LocalDate.of(2026, 1, 1)

    // 2026-12-21 is a Monday, 2026-12-26 a Saturday, 2026-12-27 a Sunday.
    @Test
    fun `this week starts on the week start day`() {
        fun start(weekStartDay: WeekStartDay, today: LocalDate) =
            DiaryExporter.resolveRange(DiaryRange.THIS_WEEK, custom, custom, none, weekStartDay, today).first

        assertEquals(LocalDate.of(2026, 12, 21), start(WeekStartDay.MONDAY, LocalDate.of(2026, 12, 27)))
        assertEquals(LocalDate.of(2026, 12, 21), start(WeekStartDay.MONDAY, LocalDate.of(2026, 12, 21)))
        assertEquals(LocalDate.of(2026, 12, 27), start(WeekStartDay.SUNDAY, LocalDate.of(2026, 12, 27)))
        assertEquals(LocalDate.of(2026, 12, 20), start(WeekStartDay.SUNDAY, LocalDate.of(2026, 12, 26)))
        assertEquals(LocalDate.of(2026, 12, 26), start(WeekStartDay.SATURDAY, LocalDate.of(2026, 12, 26)))
        assertEquals(LocalDate.of(2026, 12, 19), start(WeekStartDay.SATURDAY, LocalDate.of(2026, 12, 25)))
    }

    @Test
    fun `this week ends today`() {
        val range = DiaryExporter.resolveRange(DiaryRange.THIS_WEEK, custom, custom, none, WeekStartDay.SUNDAY, LocalDate.of(2026, 12, 30))

        assertEquals(LocalDate.of(2026, 12, 27) to LocalDate.of(2026, 12, 30), range)
    }

    @Test
    fun `other ranges do not follow the week start`() {
        val today = LocalDate.of(2026, 12, 27)

        for (weekStartDay in WeekStartDay.entries) {
            assertEquals(today to today, DiaryExporter.resolveRange(DiaryRange.TODAY, custom, custom, none, weekStartDay, today))
            assertEquals(LocalDate.of(2026, 12, 1) to today, DiaryExporter.resolveRange(DiaryRange.THIS_MONTH, custom, custom, none, weekStartDay, today))
        }
        assertEquals(custom to custom, DiaryExporter.resolveRange(DiaryRange.CUSTOM, custom, custom, none, WeekStartDay.SUNDAY, today))
    }
}
