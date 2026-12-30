package app.chompass.ui.home

import android.util.Log
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.AiFeature
import app.chompass.models.AiProfile
import app.chompass.models.AnalysisTicket
import app.chompass.models.FoodSource
import app.chompass.models.QueueStatus
import app.chompass.models.QueuedAnalysis
import app.chompass.services.FoodImageComposer
import app.chompass.services.FoodPhotoSession
import app.chompass.services.ai.AiError
import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.errorDetail
import app.chompass.services.ai.userMessage
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The provider call behind a run; replaced by a fake in tests. */
internal typealias AnalyzeEntry = suspend (
    item: QueuedAnalysis,
    images: List<ByteArray>,
    profileOverride: AiProfile?,
    onProgress: (FoodAnalysisProgress) -> Unit,
) -> FoodAnalysis

/**
 * Runs AI analyses for Home through the persistent analysis queue. Photo and
 * note are stored before the provider is called and leave the queue only when
 * the user deletes them, so a failure, a cancel or a killed process loses
 * nothing. [AnalysisScheduler] decides what runs; this class does it and
 * publishes the progress into [ui].
 *
 * A run is either in the foreground (the Log sheet shows it) or in the
 * background (a row on Home does). A result found in the background is stored
 * as ready for review and never opens a sheet or logs anything itself.
 */
internal class AnalysisRunner(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val ui: MutableStateFlow<HomeUiState>,
    private val currentTarget: () -> AnalysisTarget,
    private val openDay: (LocalDate) -> Unit,
    /** Name the review starts with: a saved food keeps its name, a new one gets a free one. */
    private val reviewName: suspend (FoodAnalysis, FoodSource) -> String,
    private val analyze: AnalyzeEntry = container::analyzeQueueEntry,
) {
    private val store = container.analysisQueue
    private val scheduler = AnalysisScheduler()
    private var job: Job? = null

    /** The entry being run with its photos; null until they are loaded. */
    private var loaded: Loaded? = null
    private val writes = mutableMapOf<UUID, Job>()

    /** Original photo bytes, until the queue has its own copy of all of them. */
    private val originals = mutableMapOf<UUID, List<ByteArray>>()
    private val profileOverrides = mutableMapOf<UUID, AiProfile>()
    private val mine = mutableSetOf<UUID>()

    /** Input that could not be written. It exists only here until Retry or Discard. */
    private val unsaved = linkedMapOf<UUID, Input>()

    private class Input(
        val images: List<ByteArray>,
        val note: String?,
        val grams: Double?,
        val source: FoodSource,
        val target: AnalysisTarget,
        val singleIngredient: Boolean,
        val replaces: UUID?,
        val added: Int,
        val barcode: String?,
    )

    private class Loaded(
        val run: AnalysisRun,
        val item: QueuedAnalysis,
        val images: List<ByteArray>,
        val display: ByteArray?,
    )

    /**
     * Stores the input and analyzes it, now or once the running analysis is
     * done. [replaces] re-runs an existing entry with new input; [images] are
     * then all its photos, the last [added] of them new.
     */
    fun start(
        images: List<ByteArray>,
        note: String?,
        confirmedPortionGrams: Double?,
        source: FoodSource,
        target: AnalysisTarget,
        singleIngredient: Boolean,
        replaces: UUID? = null,
        added: Int = images.size,
        barcode: String? = null,
    ) {
        val id = replaces ?: UUID.randomUUID()
        val trimmedNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val grams = confirmedPortionGrams?.takeIf { it > 0 }
        track(id)
        originals[id] = images
        writes[id] = scope.launch {
            // The photo must reach the disk even if the screen goes away now.
            withContext(NonCancellable) {
                var files = emptyList<String>()
                runCatching {
                    val old = replaces?.let { store.item(it) }
                    val newImages = if (old != null) images.takeLast(added) else images
                    files = store.storeImages(id, newImages, strict = true)
                    val entry = (old ?: QueuedAnalysis(id = id, createdAt = Instant.now(), targetDate = target.date))
                        .copy(
                            targetDate = target.date,
                            imageFilenames = old?.imageFilenames.orEmpty() + files,
                            note = trimmedNote,
                            confirmedPortionGrams = grams,
                            singleIngredient = singleIngredient,
                            source = source,
                            barcode = barcode ?: old?.barcode,
                            // [target] counts: the user may have picked another time in the review.
                            mealType = null,
                            logMinuteOfDay = null,
                        )
                        .waiting(target)
                    store.upsert(entry)
                    // The run that starts at once still sends the originals.
                    val complete = files.size == newImages.size
                    if (complete && ui.value.activeRun?.run?.id != id) originals.remove(id)
                }.onFailure {
                    Log.w(TAG, "op=analysis phase=store failed", it)
                    store.deleteImages(files)
                    originals.remove(id)
                    unsaved[id] =
                        Input(images, trimmedNote, grams, source, target, singleIngredient, replaces, added, barcode)
                    showUnsaved()
                }
            }
        }
        val started = submit(id, foreground = true, first = replaces != null) {
            it.copy(
                pendingAnalysisImages = images,
                pendingImageBytes = images.firstOrNull(),
                pendingFoodSource = source,
                pendingTarget = target,
                pendingInputNote = trimmedNote,
                pendingInputConfirmedPortionGrams = grams,
            )
        }
        // In line behind another analysis: a review this replaces is over.
        if (!started && replaces != null) ui.update { it.withoutForegroundEntry() }
    }

    fun retryUnsaved(id: UUID) {
        val input = takeUnsaved(id) ?: return
        start(
            images = input.images,
            note = input.note,
            confirmedPortionGrams = input.grams,
            source = input.source,
            target = input.target,
            singleIngredient = input.singleIngredient,
            replaces = input.replaces,
            added = input.added,
            barcode = input.barcode,
        )
    }

    fun discardUnsaved(id: UUID) {
        takeUnsaved(id)
    }

    /** Also ends the run of the entry, which may not have noticed yet. */
    private fun takeUnsaved(id: UUID): Input? {
        val input = unsaved.remove(id)
        if (ui.value.activeRun?.run?.id == id) cancelActive(announce = false)
        scheduler.cancel(id)
        untrack(id)
        showUnsaved()
        return input
    }

    private fun showUnsaved() = ui.update { it.copy(unsavedAnalysis = unsaved.keys.firstOrNull()) }

    /** Runs a stored entry the user asked for, or puts it in line. */
    fun runStored(id: UUID, profileOverride: AiProfile? = null, foreground: Boolean = true) {
        launchSafe { runStoredNow(id, profileOverride, foreground) }
    }

    private suspend fun runStoredNow(id: UUID, profileOverride: AiProfile?, foreground: Boolean) {
        val item = store.item(id) ?: return
        if (!item.status.reRunnable || scheduler.isActive(id)) return
        track(id)
        if (profileOverride != null) profileOverrides[id] = profileOverride else profileOverrides.remove(id)
        val target = item.target(currentTarget())
        try {
            store.update(id) { it.waiting(target) }
        } catch (e: IOException) {
            Log.w(TAG, "op=analysis phase=queue failed", e)
            untrack(id)
            showStorageError(id)
            return
        }
        // The sheet opens before the photos are loaded and keeps the slot it opens with.
        val started = submit(id, foreground) {
            it.copy(
                pendingFoodSource = item.source,
                pendingTarget = target,
                pendingInputNote = item.note,
                pendingInputConfirmedPortionGrams = item.confirmedPortionGrams,
            )
        }
        if (started) ui.update { it.copy(showAnalysisQueue = false) }
    }

    /** For an entry the queue has: the failure dialog offers to run it again. */
    private fun showStorageError(id: UUID) = ui.update { state ->
        if (state.showFoodResultSheet) state
        else state.copy(
            error = container.appContext.getString(R.string.analysis_not_saved),
            errorNotFoundBarcode = null,
            errorDetail = null,
            pendingQueueEntryId = id,
        )
    }

    /** Runs every entry that waits in the queue, one after the other. */
    fun runAll() {
        val pending = ui.value.queueEntries
            .filter { it.status == QueueStatus.PENDING && it.ticket != AnalysisTicket.WAITING }
        launchSafe { pending.forEach { runStoredNow(it.id, profileOverride = null, foreground = true) } }
    }

    /** Puts the visible run in the background. False when none is visible. */
    fun sendToBackground(): Boolean {
        var moved = false
        ui.update { state ->
            val active = state.activeRun?.takeIf { it.foreground }
            moved = active != null
            if (active == null) state
            else state.withoutForegroundEntry().copy(activeRun = active.copy(foreground = false))
        }
        if (moved) container.analyzingFood.value = false
        return moved
    }

    /** Shows the background run in the Log sheet again. */
    fun reopenProgress() {
        if (ui.value.showFoodResultSheet) return
        val current = loaded?.takeIf { it.run == ui.value.activeRun?.run } ?: return
        openDay(current.item.targetDate)
        ui.update { state ->
            val active = state.activeRun?.takeIf { it.run == current.run } ?: return@update state
            state.withForegroundEntry(current).showing(active.copy(foreground = true))
        }
        container.analyzingFood.value = ui.value.activeRun?.foreground == true
    }

    /** Opens a finished result for review. */
    fun openReview(id: UUID) {
        launchSafe {
            val item = store.item(id)?.takeIf { it.ticket == AnalysisTicket.READY } ?: return@launchSafe
            val result = item.result ?: return@launchSafe
            if (isLogged(item)) return@launchSafe settle(id)
            val images = loadImages(item)
            val display = displayImage(images)
            val named = result.copy(name = reviewName(result, item.source))
            if (ui.value.showFoodResultSheet) return@launchSafe
            openDay(item.targetDate)
            ui.update { it.withReview(item, named, images, display) }
        }
    }

    /**
     * Stops the running analysis and its request. Photo and note stay in the
     * queue; a reply that still arrives belongs to a stale run and is dropped.
     */
    fun cancelActive(announce: Boolean = true) {
        val active = ui.value.activeRun ?: return
        val id = active.run.id
        scheduler.cancel(id)
        job?.cancel()
        untrack(id)
        ui.update { state ->
            val base = if (active.foreground) state.withoutForegroundEntry() else state
            base.copy(
                activeRun = null,
                queueRunningId = null,
                analysisNotice = if (announce) {
                    AnalysisNotice.Cancelled(id, deletable = state.queueEntries.none { it.id == id && it.result != null })
                } else {
                    state.analysisNotice
                },
            )
        }
        if (active.foreground) container.analyzingFood.value = false
        if (announce) hold(id)
    }

    /** Takes a waiting entry out of the line; it stays in the queue for later. */
    fun keepForLater(id: UUID) {
        if (ui.value.activeRun?.run?.id == id) return cancelActive()
        scheduler.cancel(id)
        untrack(id)
        hold(id)
    }

    private fun hold(id: UUID) {
        launchSafe {
            writes[id]?.join()
            // Run again meanwhile: the new run owns the entry.
            if (!scheduler.isActive(id)) {
                store.update(id) { if (it.ticket == AnalysisTicket.WAITING) it.held() else it }
            }
        }
    }

    /** AI features off means no more requests: the running one stops, the line is kept for later. */
    fun stopWhenAiIsOff() {
        scope.launch {
            container.prefs.aiFeaturesEnabled.distinctUntilChanged().collect { enabled ->
                if (enabled) return@collect
                val active = ui.value.activeRun?.run?.id
                mine.filter { it != active }.forEach(::keepForLater)
                if (active != null) {
                    cancelActive(announce = false)
                    hold(active)
                }
            }
        }
    }

    fun delete(id: UUID) {
        if (ui.value.activeRun?.run?.id == id) cancelActive(announce = false)
        scheduler.cancel(id)
        untrack(id)
        originals.remove(id)
        launchSafe {
            writes.remove(id)?.join()
            if (id in unsaved) takeUnsaved(id)
            store.delete(id)
        }
    }

    /** The result was logged or discarded, or the failure was seen. The entry itself stays. */
    suspend fun settle(id: UUID) {
        store.update(id) { it.settled() }
    }

    /** The user has seen the failure. An earlier result that is back keeps its row. */
    fun dismissFailure(id: UUID) = launchSafe {
        store.update(id) { if (it.ticket == AnalysisTicket.FAILED) it.settled() else it }
    }

    /** The process died, or the write failed, between logging the result and [settle]. */
    private suspend fun isLogged(item: QueuedAnalysis): Boolean =
        item.resultEntryId != null && container.foodRepository.entries.first().any { it.id == item.resultEntryId }

    fun clearNotice(notice: AnalysisNotice) {
        ui.update { if (it.analysisNotice == notice) it.copy(analysisNotice = null) else it }
    }

    /**
     * Marks analyses that died with the process as failed, so Home offers
     * Retry. They are not restarted: that could send, and bill, them twice.
     */
    fun recoverInterrupted() {
        launchSafe {
            store.ensureLoaded()
            val message = container.appContext.getString(R.string.analysis_interrupted)
            interruptedAnalyses(store.entries.value, container.liveAnalyses).forEach { entry ->
                store.update(entry.id) { it.failed(message) }
            }
            store.entries.value
                .filter { it.ticket == AnalysisTicket.READY && isLogged(it) }
                .forEach { settle(it.id) }
            importInputDraft(message)
        }
    }

    /** Input an older version kept outside the queue while it was analyzed. */
    private suspend fun importInputDraft(message: String) {
        val draft = container.prefs.pendingFoodInputDraft.first() ?: return
        val filenames = draft.resolvedImageFilenames
        if (draft.queueEntryId?.let { store.item(it) } == null) {
            val bytes = withContext(Dispatchers.IO) {
                filenames.mapNotNull { runCatching { container.imageStore.file(it).readBytes() }.getOrNull() }
            }
            val id = UUID.randomUUID()
            val stored = store.storeImages(id, bytes)
            if (bytes.isNotEmpty() && stored.isEmpty()) return
            if (stored.isNotEmpty()) {
                store.upsert(
                    QueuedAnalysis(
                        id = id,
                        createdAt = draft.createdAt,
                        targetDate = draft.targetDate,
                        imageFilenames = stored,
                        note = draft.note.trim().takeIf { it.isNotEmpty() },
                        confirmedPortionGrams = draft.confirmedPortionGrams,
                        source = draft.source,
                    ).failed(message),
                )
            }
        }
        container.prefs.setPendingFoodInputDraft(null)
        filenames.forEach { container.imageStore.delete(it) }
    }

    /**
     * The screen is gone for good and its runs with it. Another Home may be
     * open and would show them as running forever, so they are marked here;
     * [scope] is already cancelled.
     */
    fun release() {
        if (ui.value.activeRun?.foreground == true) container.analyzingFood.value = false
        val lost = mine.toSet()
        container.liveAnalyses.removeAll(lost)
        mine.clear()
        if (lost.isEmpty()) return
        val pendingWrites = lost.mapNotNull { writes[it] }
        val message = container.appContext.getString(R.string.analysis_interrupted)
        container.applicationScope.launch {
            pendingWrites.joinAll()
            lost.forEach { id ->
                runCatching {
                    store.update(id) {
                        // Live again: another Home runs it meanwhile.
                        if (it.ticket == AnalysisTicket.WAITING && id !in container.liveAnalyses) it.failed(message)
                        else it
                    }
                }.onFailure { Log.w(TAG, "op=analysis phase=release failed", it) }
            }
        }
    }

    /** A failed queue write is logged; it must not take the app down. */
    private fun launchSafe(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "op=analysis phase=queue failed", t)
            }
        }
    }

    private fun track(id: UUID) {
        mine += id
        container.liveAnalyses += id
    }

    private fun untrack(id: UUID) {
        mine -= id
        container.liveAnalyses -= id
    }

    /** Returns false when [id] went in line. [prepare] fills the sheet of a foreground run. */
    private fun submit(
        id: UUID,
        foreground: Boolean,
        first: Boolean = false,
        prepare: (HomeUiState) -> HomeUiState = { it },
    ): Boolean {
        val run = scheduler.submit(id, first) ?: return false
        // A barcode review or lookup may be open by now: do not take its place.
        begin(run, foreground && (first || !ui.value.showFoodResultSheet), prepare)
        return true
    }

    private fun begin(run: AnalysisRun, foreground: Boolean, prepare: (HomeUiState) -> HomeUiState = { it }) {
        loaded = null
        val active = ActiveAnalysis(run, foreground)
        ui.update { state ->
            val base = state.copy(activeRun = active, queueRunningId = run.id)
            if (!foreground) base
            else prepare(base.withoutForegroundEntry()).copy(pendingQueueEntryId = run.id).showing(active)
        }
        if (foreground) container.analyzingFood.value = true
        val launched = scope.launch { execute(run) }
        job = launched
        // Also fires for a run cancelled before it started.
        launched.invokeOnCompletion {
            scope.launch { scheduler.finished(run)?.let { next -> begin(next, foreground = false) } }
        }
    }

    private suspend fun execute(run: AnalysisRun) {
        val id = run.id
        val override = profileOverrides.remove(id)
        try {
            writes[id]?.join()
            if (id in unsaved) return dropUnsavedRun(run)
            val item = store.item(id) ?: throw IllegalStateException("queue entry missing")
            val images = originals[id] ?: loadImages(item)
            // From here on the queue's copy counts, so photo edits before a retry apply.
            if (item.imageFilenames.size >= images.size) originals.remove(id)
            if (images.isEmpty() && item.imageFilenames.isNotEmpty()) {
                return fail(run, container.appContext.getString(R.string.error_failed_input_missing), null)
            }
            val current = Loaded(run, item, images, displayImage(images))
            loaded = current
            ui.update { state ->
                if (state.activeRun?.run == run && state.activeRun.foreground) state.withForegroundEntry(current)
                else state
            }
            // Recorded before the call so the queue row can show "Last tried".
            val config = container.prefs.aiCallConfig(
                override,
                if (images.isNotEmpty()) AiFeature.FOOD_PHOTO else AiFeature.FOOD_TEXT,
            )
            runCatching {
                store.update(id) { queuedEntryWithAttemptRecord(it, config.profile, hasImages = images.isNotEmpty()) }
            }.onFailure { Log.w(TAG, "op=analysis phase=attempt failed", it) }
            val analysis = analyze(item, images, override) { progress ->
                ui.update { state ->
                    val active = state.activeRun?.takeIf { it.run == run } ?: return@update state
                    val next = active.after(progress)
                    if (next.foreground) state.showing(next) else state.copy(activeRun = next)
                }
            }
            succeed(current, analysis)
        } catch (e: CancellationException) {
            // A provider timeout is a cancellation too, but not the user's.
            currentCoroutineContext().ensureActive()
            fail(run, container.appContext.getString(R.string.error_analysis_failed), errorDetail(e))
        } catch (e: AiError) {
            // "Run with…" skips the fallback profile on purpose; say so.
            val suffix = override?.let {
                container.appContext.getString(R.string.queue_run_with_direct_note, it.name)
            }
            val message = listOfNotNull(e.userMessage(container.appContext).takeIf { it.isNotBlank() }, suffix)
            fail(run, message.joinToString(" "), errorDetail(e))
        } catch (e: Throwable) {
            fail(run, container.appContext.getString(R.string.error_analysis_failed), errorDetail(e))
        }
    }

    private suspend fun succeed(current: Loaded, reply: FoodAnalysis) {
        val run = current.run
        val analysis = reply.copy(barcode = current.item.barcode)
        val named = analysis.copy(name = reviewName(analysis, current.item.source))
        try {
            storeResult(run, analysis)
        } catch (e: IOException) {
            // The visible review works from memory; a background result has nowhere to wait.
            Log.w(TAG, "op=analysis phase=result failed", e)
            if (ui.value.activeRun?.foreground != true) {
                return fail(run, container.appContext.getString(R.string.analysis_not_saved), null)
            }
        }
        if (!scheduler.isCurrent(run)) return
        untrack(run.id)
        originals.remove(run.id)
        val foreground = ui.value.activeRun?.foreground == true
        if (foreground) openDay(current.item.targetDate)
        ui.update { state ->
            val done = state.copy(activeRun = null, queueRunningId = null)
            if (foreground) done.withReview(current.item, named, current.images, current.display)
            else done.copy(analysisNotice = AnalysisNotice.Ready(run.id, named.name))
        }
        if (foreground) container.analyzingFood.value = false
    }

    /** A reply whose run is cancelled while it is written is taken out again. */
    private suspend fun storeResult(run: AnalysisRun, analysis: FoodAnalysis) = withContext(NonCancellable) {
        var before: QueuedAnalysis? = null
        store.update(run.id) {
            if (!scheduler.isCurrent(run)) return@update it
            before = it
            it.ready(analysis)
        }
        val old = before
        if (old != null && !scheduler.isCurrent(run)) store.update(run.id) { it.withoutLateReply(analysis, old) }
    }

    /** The input is not on disk: nothing is sent, and the storage dialog has the photos. */
    private fun dropUnsavedRun(run: AnalysisRun) {
        if (!scheduler.isCurrent(run)) return
        untrack(run.id)
        val foreground = ui.value.activeRun?.foreground == true
        ui.update { state ->
            val done = state.copy(activeRun = null, queueRunningId = null)
            if (foreground) done.withoutForegroundEntry() else done
        }
        if (foreground) container.analyzingFood.value = false
    }

    private suspend fun fail(run: AnalysisRun, message: String, detail: String?) {
        var earlier: QueuedAnalysis? = null
        runCatching {
            store.update(run.id) {
                if (!scheduler.isCurrent(run)) return@update it
                it.failed(message).also { next -> earlier = next.takeIf { next.result != null } }
            }
        }
        if (!scheduler.isCurrent(run)) return
        untrack(run.id)
        val foreground = ui.value.activeRun?.foreground == true
        ui.update { state ->
            val done = state.copy(activeRun = null, queueRunningId = null)
            if (!foreground) {
                val kept = earlier ?: return@update done
                val reviewable = kept.ticket == AnalysisTicket.READY
                return@update done.copy(analysisNotice = AnalysisNotice.RerunFailed(run.id, reviewable))
            }
            done.withoutForegroundEntry().copy(
                error = message,
                errorNotFoundBarcode = null,
                errorDetail = detail,
                pendingQueueEntryId = run.id,
            )
        }
        if (foreground) container.analyzingFood.value = false
    }

    private suspend fun loadImages(item: QueuedAnalysis): List<ByteArray> =
        item.imageFilenames.mapNotNull { filename -> runCatching { store.loadImage(filename) }.getOrNull() }

    private suspend fun displayImage(images: List<ByteArray>): ByteArray? =
        if (images.size < 2) images.firstOrNull()
        else withContext(Dispatchers.Default) { FoodImageComposer.sideBySide(images[0], images[1]) }

    /** What the sheet already shows for [item] counts: the user may have picked another time. */
    private fun HomeUiState.shownTarget(item: QueuedAnalysis): AnalysisTarget =
        pendingTarget?.takeIf { pendingQueueEntryId == item.id } ?: item.target(currentTarget())

    private fun HomeUiState.withForegroundEntry(current: Loaded): HomeUiState = copy(
        pendingImageBytes = current.display,
        pendingAnalysisImages = current.images,
        pendingFoodSource = current.item.source,
        pendingDraftImageFilename = null,
        pendingReviewSource = null,
        pendingQueueEntryId = current.item.id,
        pendingTarget = shownTarget(current.item),
        pendingInputNote = current.item.note,
        pendingInputConfirmedPortionGrams = current.item.confirmedPortionGrams,
    )

    private fun HomeUiState.withReview(
        item: QueuedAnalysis,
        analysis: FoodAnalysis,
        images: List<ByteArray>,
        display: ByteArray?,
    ): HomeUiState = withoutForegroundEntry().copy(
        pendingAnalysis = analysis,
        pendingIdentityName = analysis.name,
        pendingImageBytes = display,
        pendingAnalysisImages = images,
        pendingFoodSource = item.source,
        pendingQueueEntryId = item.id,
        pendingTarget = shownTarget(item),
        pendingInputNote = item.note,
        pendingInputConfirmedPortionGrams = item.confirmedPortionGrams,
        pendingPortionPreConfirmed = images.isNotEmpty() && (item.confirmedPortionGrams ?: 0.0) > 0,
        error = null,
        errorNotFoundBarcode = null,
        errorDetail = null,
    )

    private companion object {
        const val TAG = "Chompass"
    }
}

/** The Log sheet's progress fields for [active]. */
internal fun HomeUiState.showing(active: ActiveAnalysis): HomeUiState = copy(
    activeRun = active,
    analyzing = active.parsed == null,
    analysisPhase = active.phase,
    analysisPartial = active.partial,
    analysisPreview = active.preview,
    inferringUnits = active.parsed != null,
    pendingAnalysis = active.parsed,
)

/** Empties the Log sheet. What it showed stays in the queue. */
internal fun HomeUiState.withoutForegroundEntry(): HomeUiState = copy(
    pendingAnalysis = null,
    pendingIdentityName = null,
    pendingImageBytes = null,
    pendingAnalysisImages = emptyList(),
    pendingFoodSource = null,
    pendingDraftImageFilename = null,
    pendingReviewSource = null,
    pendingPortionPreConfirmed = false,
    pendingQueueEntryId = null,
    pendingTarget = null,
    pendingInputNote = null,
    pendingInputConfirmedPortionGrams = null,
    analyzing = false,
    analysisPhase = null,
    analysisPreview = null,
    analysisPartial = null,
    inferringUnits = false,
    error = null,
    errorNotFoundBarcode = null,
    errorDetail = null,
)

private suspend fun AppContainer.analyzeQueueEntry(
    item: QueuedAnalysis,
    images: List<ByteArray>,
    profileOverride: AiProfile?,
    onProgress: (FoodAnalysisProgress) -> Unit,
): FoodAnalysis {
    val note = item.note?.trim()?.takeIf { it.isNotEmpty() }
    // Text-only rows must take the text path: the photo path refuses an empty
    // image list before any provider call (#136).
    if (images.isEmpty()) {
        // Never send a photo entry as text when its files are gone.
        if (note == null || item.imageFilenames.isNotEmpty()) throw AiError.InvalidResponse
        return foodAnalysis.analyzeText(note, profileOverride = profileOverride, onProgress = onProgress)
    }
    return foodAnalysis.analyzeFood(
        images.take(FoodPhotoSession.MAX_IMAGES),
        note,
        singleIngredient = item.singleIngredient,
        confirmedPortionGrams = item.confirmedPortionGrams,
        profileOverride = profileOverride,
        onProgress = onProgress,
    ).copy(customNote = note)
}
