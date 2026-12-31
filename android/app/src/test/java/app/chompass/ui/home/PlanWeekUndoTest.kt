package app.chompass.ui.home

import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import java.time.Instant
import kotlinx.coroutines.cancel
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

/** Plan week lists eaten meals too, so Undo must bring a row back the way it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class PlanWeekUndoTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private fun deleteAndUndo(entry: FoodEntry): FoodEntry {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        val container = AppContainer(app)
        runBlocking { container.foodRepository.addEntry(entry, writeHealth = false) }
        val vm = PlanWeekViewModel(container)
        // Watch the view model, not the store: DataStore finishes its writes on
        // this thread, so a blocking read here would wait for itself.
        fun await(done: () -> Boolean) {
            val deadline = System.currentTimeMillis() + 10_000
            while (!done()) {
                check(System.currentTimeMillis() < deadline) { "Plan week did not settle" }
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(10)
            }
        }
        fun rows() = vm.days.value.flatMap { it.entries }
        try {
            await { rows().isNotEmpty() }
            vm.remove(entry)
            await { vm.removedAck.value != null && rows().isEmpty() }
            vm.undoRemove(entry)
            await { rows().isNotEmpty() }
            return rows().single()
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    private fun meal(planned: Boolean) = FoodEntry(
        name = "Salad", calories = 561, protein = 39.0, carbs = 23.0, fat = 33.0,
        timestamp = Instant.now(), source = FoodSource.MANUAL, mealType = "lunch", planned = planned,
    )

    @Test
    fun `undo keeps an eaten meal eaten`() {
        assertEquals(false, deleteAndUndo(meal(planned = false)).planned)
    }

    @Test
    fun `undo keeps a planned meal planned`() {
        assertEquals(true, deleteAndUndo(meal(planned = true)).planned)
    }
}
