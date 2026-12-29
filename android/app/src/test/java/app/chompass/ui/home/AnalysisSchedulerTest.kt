package app.chompass.ui.home

import app.chompass.models.AnalysisTicket
import app.chompass.models.QueueStatus
import app.chompass.models.QueuedAnalysis
import app.chompass.services.ai.FoodAnalysis
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisSchedulerTest {
    private val a = UUID.randomUUID()
    private val b = UUID.randomUUID()
    private val c = UUID.randomUUID()
    private val evening = AnalysisTarget(LocalDate.of(2026, 5, 4), "dinner", LocalTime.of(23, 55))
    private val nextMorning = AnalysisTarget(LocalDate.of(2026, 5, 5), "breakfast", LocalTime.of(7, 10))

    private fun entry(id: UUID = UUID.randomUUID(), second: Long = 0) =
        QueuedAnalysis(id = id, createdAt = Instant.ofEpochSecond(second), targetDate = evening.date, note = "soup")

    private fun result(name: String = "Soup") =
        FoodAnalysis(name = name, calories = 200, protein = 8.0, carbs = 20.0, fat = 9.0, servingSizeGrams = 300.0)

    @Test
    fun startWhileBusyWaitsAndRunsNext() {
        val scheduler = AnalysisScheduler()
        val first = scheduler.submit(a)!!
        assertNull(scheduler.submit(b))
        assertNull("no duplicate in line", scheduler.submit(b))
        assertNull(scheduler.submit(c))
        assertEquals(b, scheduler.finished(first)?.id)
        assertFalse(scheduler.isCurrent(first))
    }

    @Test
    fun reanalysisGoesToTheFrontOfTheLine() {
        val scheduler = AnalysisScheduler()
        val first = scheduler.submit(a)!!
        scheduler.submit(b)
        scheduler.submit(c, first = true)
        assertEquals(c, scheduler.finished(first)?.id)
    }

    @Test
    fun cancelMakesALateReplyStaleAndKeepsTheSlotUntilTheCallEnded() {
        val scheduler = AnalysisScheduler()
        val run = scheduler.submit(a)!!
        scheduler.cancel(a)
        assertFalse(scheduler.isCurrent(run))
        assertNull("one provider call at a time", scheduler.submit(b))
        assertEquals(b, scheduler.finished(run)?.id)
    }

    @Test
    fun aRunCancelledAndStartedAgainIsADifferentRun() {
        val scheduler = AnalysisScheduler()
        val old = scheduler.submit(a)!!
        scheduler.cancel(a)
        assertNull(scheduler.submit(a))
        val again = scheduler.finished(old)!!
        assertEquals(a, again.id)
        assertTrue(scheduler.isCurrent(again))
        assertFalse(scheduler.isCurrent(old))
        assertNull("a stale end does not free the slot", scheduler.finished(old))
        assertTrue(scheduler.isCurrent(again))
    }

    @Test
    fun cancellingAWaitingEntryTakesItOutOfTheLine() {
        val scheduler = AnalysisScheduler()
        val run = scheduler.submit(a)!!
        scheduler.submit(b)
        scheduler.cancel(b)
        assertTrue(scheduler.isCurrent(run))
        assertNull(scheduler.finished(run))
    }

    @Test
    fun forLaterEntriesAreNeverStarted() {
        val scheduler = AnalysisScheduler()
        val forLater = entry()
        val run = scheduler.submit(a)!!
        assertNull("only submitted entries run", scheduler.finished(run))
        assertNull(forLater.ticket)
        assertTrue(interruptedAnalyses(listOf(forLater), live = emptySet()).isEmpty())
        assertTrue(analysisStatusRows(listOf(forLater), active = null).isEmpty())
    }

    @Test
    fun failureKeepsTheEntryRunnableAndTheNextOneStarts() {
        val scheduler = AnalysisScheduler()
        val run = scheduler.submit(a)!!
        scheduler.submit(b)
        val failed = entry(a).waiting(evening).failed("No connection")
        val next = scheduler.finished(run)!!
        assertEquals(b, next.id)
        assertEquals(QueueStatus.PENDING, failed.status)
        assertEquals("soup", failed.note)
        val rows = analysisStatusRows(listOf(failed, entry(b).waiting(evening)), ActiveAnalysis(next, foreground = false))
        assertEquals(b, (rows[0] as AnalysisStatusRow.Running).item?.id)
        assertEquals(a, (rows[1] as AnalysisStatusRow.Failed).item.id)
    }

    @Test
    fun aResultDoesNotHideAFailure() {
        val failed = entry(a, second = 1).waiting(evening).failed("No connection")
        val ready = entry(b, second = 2).waiting(evening).ready(result("Bread"))
        val rows = analysisStatusRows(listOf(failed, ready), active = null)
        assertEquals(
            listOf(AnalysisStatusRow.Ready(ready, more = 0), AnalysisStatusRow.Failed(failed, more = 0)),
            rows,
        )
    }

    @Test
    fun twoResultsAreReviewedOneByOneOldestFirst() {
        val older = entry(a, second = 1).waiting(evening).ready(result("Soup"))
        val newer = entry(b, second = 2).waiting(evening).ready(result("Bread"))
        val first = analysisStatusRows(listOf(newer, older), active = null).single() as AnalysisStatusRow.Ready
        assertEquals(a, first.item.id)
        assertEquals(1, first.more)
        val second = analysisStatusRows(listOf(newer, older.settled()), active = null).single() as AnalysisStatusRow.Ready
        assertEquals(b, second.item.id)
        assertEquals(0, second.more)
    }

    @Test
    fun theForegroundRunHasNoRow() {
        val active = ActiveAnalysis(AnalysisRun(a, 1), foreground = true)
        assertTrue(analysisStatusRows(listOf(entry(a).waiting(evening)), active).isEmpty())
    }

    @Test
    fun dayAndSlotStayThoseOfTheStart() {
        val started = entry().waiting(evening)
        assertEquals(evening, started.ready(result()).target(now = nextMorning))
        // A retry the next morning is still last night's dinner.
        assertEquals(evening, started.failed("x").waiting(nextMorning).target(now = nextMorning))
    }

    @Test
    fun anEntryQueuedForLaterGetsItsSlotWhenItIsRun() {
        val run = entry().waiting(nextMorning)
        assertEquals(evening.date, run.targetDate)
        assertEquals("breakfast", run.mealType)
    }

    @Test
    fun cancelDropsAReplyThatWasJustStored() {
        val running = entry().waiting(evening)
        val held = running.ready(result()).withoutLateReply(result(), before = running)
        assertNull(held.ticket)
        assertNull(held.result)
        assertEquals(QueueStatus.PENDING, held.status)
        assertEquals("soup", held.note)
    }

    @Test
    fun onlyWaitingEntriesWithoutALiveRunWereInterrupted() {
        val dead = entry(a).waiting(evening)
        val live = entry(b).waiting(evening)
        val done = entry(c).waiting(evening).ready(result())
        assertEquals(listOf(dead), interruptedAnalyses(listOf(dead, live, done), live = setOf(b)))
        assertEquals(AnalysisTicket.READY, done.ticket)
    }

    @Test
    fun parsedNutritionWaitsForUnitsAndLocksTheSheet() {
        val active = ActiveAnalysis(AnalysisRun(a, 1), foreground = true)
            .after(FoodAnalysisProgress.Parsed(result(), unitsPending = true))
        assertNotNull(active.parsed)
        val state = HomeUiState().showing(active)
        assertTrue(state.isEntryAnalysisBusy)
        assertFalse(state.isLookupBusy)
        assertFalse(state.analysisReadyForEdit)
        val cleared = state.withoutForegroundEntry()
        assertFalse(cleared.showFoodResultSheet)
    }

    @Test
    fun aReRunThatBringsNothingLeavesTheEarlierResult() {
        val unreviewed = entry().waiting(evening).ready(result("Soup"))
        val logged = unreviewed.settled()
        for (before in listOf(unreviewed, logged)) {
            assertEquals(before, before.waiting(evening).held())
            assertEquals(before, before.waiting(evening).failed("No connection"))
            // Asked to run while it already waits.
            assertEquals(before, before.waiting(evening).waiting(evening).held())
            val running = before.waiting(evening)
            assertEquals(before, running.ready(result("Late")).withoutLateReply(result("Late"), before = running))
        }
        assertEquals("Stew", unreviewed.waiting(evening).ready(result("Stew")).result?.name)
    }

    @Test
    fun everyResultGetsItsOwnDiaryRow() {
        val first = entry().waiting(evening).ready(result())
        val second = first.settled().waiting(evening).ready(result())
        assertNotEquals(first.resultEntryId, second.resultEntryId)
    }
}
