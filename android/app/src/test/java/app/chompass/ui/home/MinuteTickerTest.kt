package app.chompass.ui.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A18: the Home minute ticker must stop while the screen is stopped, so a
 * backgrounded app does not re-read the store every minute.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MinuteTickerTest {
    @Test
    fun `ticker pauses while backgrounded and resumes on return`() = runTest {
        val foreground = MutableStateFlow(true)
        var ticks = 0
        val job = launch { runMinuteTicker(foreground) { ticks++ } }
        runCurrent()

        advanceTimeBy(60_001)
        runCurrent()
        assertEquals("one tick after a minute in the foreground", 1, ticks)

        foreground.value = false
        runCurrent()
        advanceTimeBy(180_000)
        runCurrent()
        assertEquals("no ticks while backgrounded", 1, ticks)

        foreground.value = true
        runCurrent()
        advanceTimeBy(60_001)
        runCurrent()
        assertEquals("ticks resume on return", 2, ticks)

        job.cancel()
    }
}
