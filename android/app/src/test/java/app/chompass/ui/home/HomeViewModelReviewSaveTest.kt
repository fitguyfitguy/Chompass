package app.chompass.ui.home

import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.AnalysisTicket
import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.QueuedAnalysis
import app.chompass.services.ai.ConstituentReconcile
import app.chompass.services.ai.FoodAnalysis
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Saving a review through the real Home view model, queue and diary. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class HomeViewModelReviewSaveTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private lateinit var container: AppContainer
    private lateinit var vm: HomeViewModel

    private fun part(name: String) =
        FoodConstituent(name = name, calories = 100, protein = 5.0, carbs = 10.0, fat = 3.0, servingSizeGrams = 100.0)

    private val meal = FoodAnalysis(
        name = "Plate", calories = 300, protein = 15.0, carbs = 30.0, fat = 9.0, servingSizeGrams = 300.0,
        constituents = listOf(part("rice"), part("chicken"), part("sauce")),
    )

    private fun ready() = QueuedAnalysis(
        id = UUID.randomUUID(), createdAt = Instant.now(), targetDate = LocalDate.now(), note = "plate",
        mealType = "dinner", logMinuteOfDay = 19 * 60,
    ).ready(meal)

    @Before
    fun setUp() {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        container = AppContainer(app)
        runBlocking { container.prefs.fastingSession.first() }
        vm = HomeViewModel(container)
    }

    @After
    fun tearDown() = vm.viewModelScope.cancel()

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            check(System.currentTimeMillis() < deadline) { "timed out: $what" }
            Thread.sleep(5)
        }
    }

    /** Off the main thread: the view model may hold the queue lock and need the looper to go on. */
    private fun <T> io(block: suspend () -> T): T {
        val result = CoroutineScope(Dispatchers.IO).async { block() }
        waitFor("io") { result.isCompleted }
        return runBlocking { result.await() }
    }

    private fun diary(): List<FoodEntry> = io { container.foodRepository.entries.first() }

    private fun review(item: QueuedAnalysis) {
        io { container.analysisQueue.upsert(item) }
        vm.reviewAnalysis(item.id)
        waitFor("review") { vm.ui.value.pendingAnalysis != null }
    }

    private fun save(edited: FoodAnalysis = meal) {
        vm.saveAnalysis(mealType = "dinner", editedAnalysis = edited)
        waitFor("saved") { vm.ui.value.pendingAnalysis == null && !vm.ui.value.saving }
    }

    @Test
    fun `result logged before the queue settled is not logged twice`() {
        val item = ready()
        review(item)
        save()
        assertEquals(listOf(item.resultEntryId), diary().map { it.id })

        // Killed before settle: the entry still says "ready to review".
        io { container.analysisQueue.upsert(item) }
        vm.reviewAnalysis(item.id)
        waitFor("settled") { container.analysisQueue.entries.value.single().ticket == null }
        assertEquals("no second review", null, vm.ui.value.pendingAnalysis)
        assertEquals(1, diary().size)
    }

    @Test
    fun `second save of an open review updates the row`() {
        val item = ready()
        review(item)
        val row = FoodEntry(
            id = item.resultEntryId!!, name = "Plate", calories = 300, protein = 15.0, carbs = 30.0, fat = 9.0,
            timestamp = Instant.now(), source = FoodSource.SNAP_FOOD,
        )
        io { container.foodRepository.addEntry(row, writeHealth = false) }
        save(meal.copy(calories = 250))
        assertEquals(250, diary().single().calories)
    }

    @Test
    fun `a new result of the same entry is a new meal`() {
        val item = ready()
        review(item)
        save()
        review(item.settled().waiting(AnalysisTarget(LocalDate.now(), "dinner", LocalTime.NOON)).ready(meal))
        save()
        assertEquals(2, diary().size)
        assertTrue(container.analysisQueue.entries.value.none { it.ticket == AnalysisTicket.READY })
    }

    @Test
    fun `time picked in a queue review is in the state a rotated sheet reads`() {
        review(ready())
        vm.setReviewLogTime(LocalTime.of(8, 15, 30))
        assertEquals(LocalTime.of(8, 15), vm.ui.value.pendingTarget?.time)
        assertEquals(LocalTime.of(8, 15), vm.ui.value.logTimeOverride)
    }

    private fun reviewSaved(saved: FoodEntry) {
        vm.reviewSavedMeal(saved)
        waitFor("review") { vm.ui.value.pendingReviewSource != null }
    }

    private fun savedFood(name: String, outdated: Boolean = false): FoodEntry {
        val id = UUID.randomUUID()
        val image = container.imageStore.file("$id.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
        return FoodEntry(
            id = id, name = name, calories = 300, protein = 15.0, carbs = 30.0, fat = 9.0,
            timestamp = Instant.now().minusSeconds(3600), source = FoodSource.SNAP_FOOD, imageFilename = image.name, servingSizeGrams = 300.0,
            constituents = meal.constituents, variantOf = "base plate", photoOutdated = outdated,
        ).also { io { container.foodRepository.addEntry(it, writeHealth = false) } }
    }

    @Test
    fun `removed ingredient marks the photo, another portion does not`() {
        val saved = savedFood("Plate")
        reviewSaved(saved)
        save(meal.copy(constituents = meal.constituents.dropLast(1)))
        val without = diary().single { it.id != saved.id }
        assertTrue(without.photoOutdated)
        assertFalse(photoMatchesIngredients(without, without.constituents))
        assertEquals("base plate", without.variantOf)

        val other = savedFood("Other plate")
        reviewSaved(other)
        save(meal.copy(name = "Other plate", constituents = ConstituentReconcile.scaleAll(meal.constituents, 0.5)))
        assertFalse(diary().single { it.name == "Other plate" && it.id != other.id }.photoOutdated)
    }

    @Test
    fun `library save keeps the mark and the link`() {
        val saved = savedFood("Plate", outdated = true)
        reviewSaved(saved)
        vm.saveAnalysisToLibrary(template = saved, editedAnalysis = meal)
        waitFor("saved") { vm.ui.value.pendingAnalysis == null && !vm.ui.value.saving }
        val row = diary().single()
        assertTrue(row.photoOutdated)
        assertEquals("base plate", row.variantOf)
    }
}
