package app.chompass.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import app.chompass.models.AnalysisTicket
import app.chompass.models.FoodSource
import app.chompass.models.QueueStatus
import app.chompass.models.QueuedAnalysis
import app.chompass.services.ai.AiError
import app.chompass.services.ai.FoodAnalysis
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

/** The runner against the real queue store, with the provider call faked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class AnalysisRunnerTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    private lateinit var container: AppContainer
    private lateinit var scope: CoroutineScope
    private lateinit var runner: AnalysisRunner
    private val ui = MutableStateFlow(HomeUiState())
    private val calls = mutableListOf<Call>()
    private var target = AnalysisTarget(LocalDate.of(2026, 5, 4), "dinner", LocalTime.of(23, 55))
    private var openedDay: LocalDate? = null

    private class Call(val note: String?, val reply: CompletableDeferred<FoodAnalysis>)

    @Before
    fun setUp() {
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        container = AppContainer(app)
        runner = newRunner()
    }

    private fun newRunner(): AnalysisRunner {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        container.analysisQueue.entries.onEach { entries -> ui.update { it.copy(queueEntries = entries) } }.launchIn(scope)
        return AnalysisRunner(
            container = container,
            scope = scope,
            ui = ui,
            currentTarget = { target },
            openDay = { openedDay = it },
            reviewName = { analysis, _ -> analysis.name },
            analyze = { item, _, _, _ ->
                val call = Call(item.note, CompletableDeferred())
                calls += call
                // Ignores the cancel, like a provider reply already on its way.
                withContext(NonCancellable) { call.reply.await() }
            },
        )
    }

    @After
    fun tearDown() {
        calls.forEach { it.reply.cancel() }
        scope.cancel()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            check(System.currentTimeMillis() < deadline) { "timed out: $what" }
            Thread.sleep(5)
        }
    }

    private fun start(note: String) =
        runner.start(emptyList(), note, null, FoodSource.TEXT_INPUT, target, singleIngredient = false)

    private fun entry(note: String) = ui.value.queueEntries.single { it.note == note }

    private fun result(name: String) =
        FoodAnalysis(name = name, calories = 200, protein = 8.0, carbs = 20.0, fat = 9.0, servingSizeGrams = 300.0)

    @Test
    fun `a photographed label is stored under the scanned code`() {
        runner.start(
            emptyList(),
            "label",
            null,
            FoodSource.TEXT_INPUT,
            target,
            singleIngredient = false,
            barcode = "4006381333931",
        )
        waitFor("call") { calls.size == 1 }
        calls.single().reply.complete(result("Rice"))
        waitFor("review") { ui.value.pendingAnalysis != null }
        assertEquals("4006381333931", ui.value.pendingAnalysis?.barcode)
        assertEquals("4006381333931", entry("label").result?.barcode)
    }

    @Test
    fun `background result waits for review and keeps the day it was started on`() {
        start("soup")
        assertTrue("sheet opens at once", ui.value.showFoodResultSheet)
        waitFor("call") { calls.size == 1 }
        assertTrue(runner.sendToBackground())
        assertFalse(ui.value.showFoodResultSheet)
        assertFalse("tabs are back", container.analyzingFood.value)

        // Midnight passes and Home moves on while the provider works.
        target = AnalysisTarget(LocalDate.of(2026, 5, 5), "breakfast", LocalTime.of(0, 5))
        calls[0].reply.complete(result("Soup"))
        waitFor("ready") { ui.value.analysisNotice is AnalysisNotice.Ready }
        assertFalse("no sheet over the user's work", ui.value.showFoodResultSheet)
        assertNull(openedDay)

        runner.openReview(entry("soup").id)
        waitFor("review") { ui.value.analysisReadyForEdit }
        assertEquals("Soup", ui.value.pendingAnalysis?.name)
        assertEquals(LocalDate.of(2026, 5, 4), openedDay)
        assertEquals("dinner", ui.value.pendingTarget?.mealType)
        assertEquals(LocalTime.of(23, 55), ui.value.pendingTarget?.time)
        assertEquals("still unreviewed", AnalysisTicket.READY, entry("soup").ticket)
    }

    @Test
    fun `second analysis waits, failure starts the next, results queue up`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        runner.sendToBackground()
        start("bread")
        start("cake")
        waitFor("stored") { ui.value.queueEntries.size == 3 }
        assertEquals("one call at a time", 1, calls.size)
        assertFalse(ui.value.showFoodResultSheet)

        calls[0].reply.completeExceptionally(AiError.InvalidResponse)
        waitFor("bread runs") { calls.size == 2 }
        assertEquals("bread", calls[1].note)
        waitFor("soup failed") { entry("soup").ticket == AnalysisTicket.FAILED }
        assertNull("no dialog for a background failure", ui.value.error)

        calls[1].reply.complete(result("Bread"))
        waitFor("cake runs") { calls.size == 3 }
        calls[2].reply.complete(result("Cake"))
        waitFor("two results") { ui.value.queueEntries.count { it.ticket == AnalysisTicket.READY } == 2 }
        assertNull(ui.value.activeRun)
    }

    @Test
    fun `late reply of a cancelled run never appears`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        runner.cancelActive()
        assertFalse(ui.value.showFoodResultSheet)
        assertTrue(ui.value.analysisNotice is AnalysisNotice.Cancelled)
        waitFor("held") { entry("soup").ticket == null }

        start("bread")
        calls[0].reply.complete(result("Late soup"))
        waitFor("bread runs") { calls.size == 2 }
        val soup = entry("soup")
        assertEquals(QueueStatus.PENDING, soup.status)
        assertNull(soup.ticket)
        assertNull(soup.result)
        assertNull(ui.value.pendingAnalysis)
    }

    @Test
    fun `entry queued for later is left alone and runs on request`() {
        val later = QueuedAnalysis(id = UUID.randomUUID(), createdAt = Instant.now(), targetDate = target.date, note = "later")
        runBlocking { container.analysisQueue.upsert(later) }
        start("soup")
        waitFor("call") { calls.size == 1 }
        calls[0].reply.complete(result("Soup"))
        waitFor("review") { ui.value.analysisReadyForEdit }
        waitFor("idle") { ui.value.activeRun == null }
        assertEquals(1, calls.size)
        assertNull(entry("later").ticket)

        ui.update { it.withoutForegroundEntry() }
        runner.runStored(later.id)
        waitFor("runs") { calls.size == 2 }
        assertEquals("later", calls[1].note)
    }

    @Test
    fun `run lost with its screen is offered again, a finished result survives`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        calls[0].reply.complete(result("Soup"))
        waitFor("review") { ui.value.analysisReadyForEdit }
        ui.update { it.withoutForegroundEntry() }
        start("bread")
        waitFor("second call") { calls.size == 2 }

        scope.cancel()
        runner.release()
        ui.value = HomeUiState()
        runner = newRunner()
        runner.recoverInterrupted()
        waitFor("recovered") { ui.value.queueEntries.any { it.ticket == AnalysisTicket.FAILED } }
        assertEquals(AnalysisTicket.FAILED, entry("bread").ticket)
        assertEquals(AnalysisTicket.READY, entry("soup").ticket)
        assertEquals("nothing is sent again on its own", 2, calls.size)
    }

    @Test
    fun `foreground failure shows the dialog and retry runs the same entry`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        calls[0].reply.completeExceptionally(AiError.InvalidResponse)
        waitFor("dialog") { ui.value.error != null }
        assertEquals(entry("soup").id, ui.value.pendingQueueEntryId)
        runner.runStored(entry("soup").id)
        waitFor("retry") { calls.size == 2 }
        assertNull(ui.value.error)
        assertEquals(1, ui.value.queueEntries.size)
    }

    private fun photo(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    @Test
    fun `cancelled photo stays in the queue and an added photo keeps the first`() {
        runner.start(listOf(photo(Color.RED)), "lunch", null, FoodSource.SNAP_FOOD, target, singleIngredient = false)
        waitFor("call") { calls.size == 1 }
        runner.cancelActive()
        waitFor("held") { entry("lunch").ticket == null }
        val first = entry("lunch").imageFilenames.single()

        val added = runBlocking { container.analysisQueue.storeImages(entry("lunch").id, listOf(photo(Color.BLUE))) }
        assertTrue(added.single() != first)
        assertTrue(runBlocking { container.analysisQueue.loadImage(first) }!!.isNotEmpty())
    }

    /** Leaves an unreviewed result behind, as after closing the review. */
    private fun finished(note: String): QueuedAnalysis {
        start(note)
        waitFor("call") { calls.size == 1 }
        calls[0].reply.complete(result("Soup"))
        waitFor("review") { ui.value.analysisReadyForEdit && ui.value.activeRun == null }
        return entry(note)
    }

    private fun reanalyze(id: UUID, note: String) = runner.start(
        emptyList(), note, null, FoodSource.TEXT_INPUT, target, singleIngredient = false, replaces = id, added = 0,
    )

    @Test
    fun `cancelled re-analysis brings the earlier result back`() {
        val before = finished("soup")
        reanalyze(before.id, "soup with bread")
        waitFor("second call") { calls.size == 2 }
        runner.cancelActive()
        assertEquals(AnalysisNotice.Cancelled(before.id, deletable = false), ui.value.analysisNotice)
        waitFor("restored") { entry("soup with bread").ticket == AnalysisTicket.READY }
        calls[1].reply.complete(result("Late"))
        waitFor("slot free") { runner.openReview(before.id); ui.value.analysisReadyForEdit }
        assertEquals("Soup", ui.value.pendingAnalysis?.name)
        assertEquals("Soup", entry("soup with bread").result?.name)
    }

    @Test
    fun `failed re-analysis brings the earlier result back`() {
        val before = finished("soup")
        reanalyze(before.id, "soup")
        waitFor("second call") { calls.size == 2 }
        calls[1].reply.completeExceptionally(AiError.InvalidResponse)
        waitFor("dialog") { ui.value.error != null }
        runner.dismissFailure(before.id)
        ui.update { it.withoutForegroundEntry() }
        waitFor("restored") { entry("soup") == before.copy(lastAttemptProfile = entry("soup").lastAttemptProfile, lastAttemptModel = entry("soup").lastAttemptModel) }

        runner.runStored(before.id, foreground = false)
        waitFor("third call") { calls.size == 3 }
        calls[2].reply.completeExceptionally(AiError.InvalidResponse)
        waitFor("notice") { ui.value.analysisNotice == AnalysisNotice.RerunFailed(before.id, reviewable = true) }
        assertEquals(AnalysisTicket.READY, entry("soup").ticket)
    }

    @Test
    fun `sheet of a stored run opens with the slot it was started in`() {
        val stored = QueuedAnalysis(
            id = UUID.randomUUID(), createdAt = Instant.now(), targetDate = target.date, note = "lunch",
            mealType = "lunch", logMinuteOfDay = 12 * 60 + 30,
        )
        runBlocking { container.analysisQueue.upsert(stored) }
        val slots = mutableListOf<String?>()
        ui.onEach { if (it.showFoodResultSheet) slots += it.pendingTarget?.mealType }.launchIn(scope)
        runner.runStored(stored.id)
        waitFor("call") { calls.size == 1 }
        assertEquals("every state of the open sheet", listOf("lunch"), slots.distinct())
    }

    @Test
    fun `time picked during the run stays for the review and a re-analysis`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        ui.update { it.copy(pendingTarget = it.pendingTarget?.at(LocalTime.of(8, 15), "breakfast")) }
        calls[0].reply.complete(result("Soup"))
        waitFor("review") { ui.value.analysisReadyForEdit && ui.value.activeRun == null }
        val picked = ui.value.pendingTarget!!
        assertEquals(AnalysisTarget(target.date, "breakfast", LocalTime.of(8, 15)), picked)

        runner.start(emptyList(), "soup", null, FoodSource.TEXT_INPUT, picked, false, replaces = entry("soup").id, added = 0)
        waitFor("second call") { calls.size == 2 }
        assertEquals("breakfast", entry("soup").mealType)
        assertEquals(8 * 60 + 15, entry("soup").logMinuteOfDay)
    }

    @Test
    fun `closing Home during a run frees the tab bar and marks its line for another Home`() {
        start("soup")
        waitFor("call") { calls.size == 1 }
        runner.start(emptyList(), "bread", null, FoodSource.TEXT_INPUT, target, singleIngredient = false)
        waitFor("stored") { ui.value.queueEntries.size == 2 }
        assertTrue(container.analyzingFood.value)
        scope.cancel()
        runner.release()
        assertFalse(container.analyzingFood.value)
        waitFor("marked") { container.analysisQueue.entries.value.all { it.ticket == AnalysisTicket.FAILED } }
    }

    private fun blockWrites(blocked: Boolean) {
        // A directory in place of the temp file makes every queue write fail.
        val tmp = File(container.appContext.filesDir, "chompass-analysis-queue.json.tmp")
        if (blocked) assertTrue(tmp.mkdirs()) else assertTrue(tmp.delete())
    }

    @Test
    fun `input that cannot be stored is not sent and Retry still has it`() {
        blockWrites(true)
        runner.start(listOf(photo(Color.RED)), "lunch", 250.0, FoodSource.SNAP_FOOD, target, singleIngredient = false)
        waitFor("storage dialog") { ui.value.unsavedAnalysis != null && ui.value.activeRun == null }
        assertFalse(ui.value.showFoodResultSheet)
        assertFalse(container.analyzingFood.value)
        assertNull("not the dialog that says it was saved", ui.value.error)
        assertEquals(0, calls.size)

        runner.retryUnsaved(ui.value.unsavedAnalysis!!)
        waitFor("still full") { ui.value.unsavedAnalysis != null && ui.value.activeRun == null }
        blockWrites(false)
        runner.retryUnsaved(ui.value.unsavedAnalysis!!)
        waitFor("call") { calls.size == 1 }
        assertNull(ui.value.unsavedAnalysis)
        assertEquals("lunch", calls[0].note)
        assertEquals(1, entry("lunch").imageFilenames.size)
        assertEquals(250.0, entry("lunch").confirmedPortionGrams!!, 0.0)
    }

    @Test
    fun `stored entry reports full storage instead of doing nothing`() {
        val later = QueuedAnalysis(id = UUID.randomUUID(), createdAt = Instant.now(), targetDate = target.date, note = "later")
        runBlocking { container.analysisQueue.upsert(later) }
        blockWrites(true)
        runner.runStored(later.id)
        waitFor("dialog") { ui.value.error != null }
        assertEquals(later.id, ui.value.pendingQueueEntryId)
        assertEquals(0, calls.size)
        blockWrites(false)
        runner.runStored(later.id)
        waitFor("call") { calls.size == 1 }
    }

    @Test
    fun `switching AI off stops the run and the line`() {
        runner.stopWhenAiIsOff()
        start("soup")
        waitFor("call") { calls.size == 1 }
        start("bread")
        waitFor("stored") { ui.value.queueEntries.size == 2 }
        runBlocking { container.prefs.setAiFeaturesEnabled(false) }
        waitFor("stopped") { ui.value.activeRun == null && ui.value.queueEntries.all { it.ticket == null } }
        calls[0].reply.complete(result("Late"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the line does not move on", 1, calls.size)
        assertFalse(container.analyzingFood.value)
        assertTrue(ui.value.queueEntries.all { it.status == QueueStatus.PENDING && it.result == null })
    }
}
