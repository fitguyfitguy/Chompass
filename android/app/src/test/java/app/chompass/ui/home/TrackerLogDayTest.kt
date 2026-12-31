package app.chompass.ui.home

import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.MilkKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Caffeine and nicotine go to the day open on Home, like water and food. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class TrackerLogDayTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private fun waitUntil(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "timed out: $what" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    /** Runs [block] off the main thread: a store write in flight needs the main looper to finish. */
    private fun <T> offMain(block: suspend () -> T): T {
        val work = CoroutineScope(Dispatchers.IO).async { block() }
        waitUntil("store") { work.isCompleted }
        return runBlocking { work.await() }
    }

    /** Days of the nicotine log, the caffeine log and its milk, all logged with [day] open. */
    private fun loggedDays(day: LocalDate): List<LocalDate> {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        val container = AppContainer(app)
        offMain { container.prefs.fastingSession.first() }
        val vm = HomeViewModel(container)
        try {
            vm.setSelectedDate(day)
            vm.addNicotine("cigarette")
            vm.addCaffeine("coffee", mg = 95.0, milkKind = MilkKind.entries.first(), milkMl = 30)
            // Moving on right after the tap must not move the log.
            vm.setSelectedDate(LocalDate.now())
            val prefs = container.prefs
            waitUntil("logs") {
                offMain { prefs.nicotineEntries.first().isNotEmpty() && prefs.caffeineEntries.first().isNotEmpty() }
            }
            val times: List<Instant> = offMain {
                prefs.nicotineEntries.first().map { it.date } +
                    prefs.caffeineEntries.first().map { it.date } +
                    prefs.foodEntries.first().map { it.timestamp }
            }
            return times.map { it.atZone(ZoneId.systemDefault()).toLocalDate() }
        } finally {
            vm.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `a past day keeps its logs`() {
        val day = LocalDate.now().minusDays(3)
        assertEquals(listOf(day, day, day), loggedDays(day))
    }

    @Test
    fun `today stays today`() {
        val today = LocalDate.now()
        assertEquals(listOf(today, today, today), loggedDays(today))
    }
}
