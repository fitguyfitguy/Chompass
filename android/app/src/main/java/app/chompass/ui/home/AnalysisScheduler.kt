package app.chompass.ui.home

import app.chompass.models.AnalysisTicket
import app.chompass.models.QueueStatus
import app.chompass.models.QueuedAnalysis
import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.PartialFoodAnalysis
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** One run of a queue entry. Running the same entry again gets a new [generation]. */
data class AnalysisRun(val id: UUID, val generation: Int)

/**
 * Decides which queue entry may call the AI provider: one at a time, the rest
 * in line. Only entries handed to [submit] are ever started, so an entry the
 * user queued "for later" stays put until they run it.
 *
 * [AnalysisRunGate] covers the short foreground lookups (barcode, food search),
 * which may run next to an analysis.
 */
internal class AnalysisScheduler {
    private val lock = Any()
    private val waiting = ArrayDeque<UUID>()
    private var generation = 0

    /** Holds the slot until [finished], also while a cancelled call winds down. */
    private var running: AnalysisRun? = null
    private var cancelled = false

    /**
     * Asks to run [id]. Returns the run to start now, or null when it went in
     * line (at the front when [first]) or is already running or waiting.
     */
    fun submit(id: UUID, first: Boolean = false): AnalysisRun? = synchronized(lock) {
        if (isActiveLocked(id)) return null
        if (running == null) return beginLocked(id)
        if (first) waiting.addFirst(id) else waiting.addLast(id)
        null
    }

    /** True while [id] runs or waits in line. */
    fun isActive(id: UUID): Boolean = synchronized(lock) { isActiveLocked(id) }

    /** False once [run] was cancelled or is over: its replies must be dropped. */
    fun isCurrent(run: AnalysisRun): Boolean = synchronized(lock) { running == run && !cancelled }

    /**
     * Takes [id] out of the line, or makes its run stale. A cancelled run keeps
     * the slot until [finished], so two provider calls never overlap.
     */
    fun cancel(id: UUID): Unit = synchronized(lock) {
        waiting.remove(id)
        if (running?.id == id) cancelled = true
    }

    /**
     * [run] is over, no matter how: success, failure and cancel all free the
     * slot. Returns the next run to start.
     */
    fun finished(run: AnalysisRun): AnalysisRun? = synchronized(lock) {
        if (running != run) return null
        running = null
        waiting.removeFirstOrNull()?.let(::beginLocked)
    }

    private fun isActiveLocked(id: UUID) = id in waiting || (running?.id == id && !cancelled)

    private fun beginLocked(id: UUID): AnalysisRun =
        AnalysisRun(id, ++generation).also {
            running = it
            cancelled = false
        }
}

/** Day, meal slot and clock time an analysis logs to, fixed when it is started. */
data class AnalysisTarget(val date: LocalDate, val mealType: String, val time: LocalTime) {
    /** The user picked another [time] during the review; [slot] is the meal it belongs to, if known. */
    fun at(time: LocalTime, slot: String?): AnalysisTarget =
        copy(time = time.withSecond(0).withNano(0), mealType = slot ?: mealType)
}

/** What a queue entry logs to, or [now]'s slot and time on the entry's day if it never ran. */
internal fun QueuedAnalysis.target(now: AnalysisTarget): AnalysisTarget = AnalysisTarget(
    date = targetDate,
    mealType = mealType ?: now.mealType,
    time = logMinuteOfDay?.let { LocalTime.of(it / 60, it % 60) } ?: now.time,
)

/** Runs now or as soon as its turn comes. The first start fixes the meal slot and time. */
internal fun QueuedAnalysis.waiting(now: AnalysisTarget): QueuedAnalysis {
    val target = target(now)
    return copy(
        status = QueueStatus.PENDING,
        ticket = AnalysisTicket.WAITING,
        error = null,
        mealType = target.mealType,
        logMinuteOfDay = target.time.hour * 60 + target.time.minute,
        resultUnreviewed = if (ticket == AnalysisTicket.WAITING) resultUnreviewed else ticket == AnalysisTicket.READY,
    )
}

/** Finished: the result waits for the user's review. */
internal fun QueuedAnalysis.ready(result: FoodAnalysis): QueuedAnalysis =
    copy(
        status = QueueStatus.DONE,
        ticket = AnalysisTicket.READY,
        result = result,
        error = null,
        resultEntryId = UUID.randomUUID(),
        resultUnreviewed = false,
    )

/** A re-run that brought nothing leaves the earlier result as it was; null when there is none. */
private fun QueuedAnalysis.earlierResult(): QueuedAnalysis? = result?.let {
    copy(
        status = QueueStatus.DONE,
        ticket = if (resultUnreviewed) AnalysisTicket.READY else null,
        error = null,
        resultUnreviewed = false,
    )
}

/** Failed or interrupted: back to the earlier result, or runnable again and Home offers Retry. */
internal fun QueuedAnalysis.failed(message: String?): QueuedAnalysis =
    earlierResult() ?: copy(status = QueueStatus.PENDING, ticket = AnalysisTicket.FAILED, error = message)

/** Cancelled: back to the earlier result, or to an ordinary "for later" entry. */
internal fun QueuedAnalysis.held(): QueuedAnalysis =
    earlierResult() ?: copy(status = QueueStatus.PENDING, ticket = null, error = null)

/** Takes [late], stored just as its run was cancelled, out again; [before] is the entry during that run. */
internal fun QueuedAnalysis.withoutLateReply(late: FoodAnalysis, before: QueuedAnalysis): QueuedAnalysis = when {
    result != late -> this
    ticket == AnalysisTicket.READY -> before.held()
    // Already runs again.
    else -> copy(
        result = before.result,
        resultEntryId = before.resultEntryId,
        resultUnreviewed = before.resultUnreviewed,
    )
}

/** The user dealt with the result or the failure: no row on Home any more. */
internal fun QueuedAnalysis.settled(): QueuedAnalysis = copy(ticket = null)

/** Entries whose run died with the process or its screen; [live] ones still run. */
internal fun interruptedAnalyses(entries: List<QueuedAnalysis>, live: Set<UUID>): List<QueuedAnalysis> =
    entries.filter { it.ticket == AnalysisTicket.WAITING && it.id !in live }

/** The analysis that currently calls the provider, shown in the sheet or as a row on Home. */
data class ActiveAnalysis(
    val run: AnalysisRun,
    val foreground: Boolean,
    val phase: EntryAnalysisPhase? = EntryAnalysisPhase.Preparing,
    val partial: PartialFoodAnalysis? = null,
    val preview: FoodAnalysis? = null,
    /** Nutrition is parsed and only the serving units are still missing. */
    val parsed: FoodAnalysis? = null,
) {
    fun after(progress: FoodAnalysisProgress): ActiveAnalysis = when (progress) {
        is FoodAnalysisProgress.Phase -> copy(phase = progress.phase)
        is FoodAnalysisProgress.Partial -> copy(
            partial = progress.partial,
            preview = progress.partial.toPreviewAnalysis() ?: preview,
        )
        is FoodAnalysisProgress.Parsed -> copy(
            phase = if (progress.unitsPending) null else phase,
            preview = progress.analysis,
            partial = PartialFoodAnalysis.fromComplete(progress.analysis, streaming = false),
            parsed = progress.analysis.takeIf { progress.unitsPending },
        )
        // The run itself publishes the result once it is stored.
        is FoodAnalysisProgress.Complete -> this
    }
}

/** One-shot snackbar about an analysis. */
sealed class AnalysisNotice {
    data class Ready(val id: UUID, val name: String) : AnalysisNotice()

    /** [deletable] is false when an earlier result would go with the entry. */
    data class Cancelled(val id: UUID, val deletable: Boolean = true) : AnalysisNotice()

    /** A re-run failed and the earlier result is back; [reviewable] when it still waits for its review. */
    data class RerunFailed(val id: UUID, val reviewable: Boolean) : AnalysisNotice()
}

/** A status row on Home. */
internal sealed class AnalysisStatusRow {
    abstract val item: QueuedAnalysis?

    /** [started] is false while the slot is still held by a cancelled call. */
    data class Running(override val item: QueuedAnalysis?, val waiting: Int, val started: Boolean) : AnalysisStatusRow()

    /** [more] counts the other results behind this one. */
    data class Ready(override val item: QueuedAnalysis, val more: Int) : AnalysisStatusRow()

    /** [more] counts the other failures behind this one. */
    data class Failed(override val item: QueuedAnalysis, val more: Int) : AnalysisStatusRow()
}

/**
 * At most three rows: the background run, the oldest result and the oldest
 * failure. A result does not hide a failure.
 */
internal fun analysisStatusRows(entries: List<QueuedAnalysis>, active: ActiveAnalysis?): List<AnalysisStatusRow> {
    val runningId = active?.run?.id
    val oldestFirst = entries.sortedBy { it.createdAt }
    val waiting = oldestFirst.filter { it.ticket == AnalysisTicket.WAITING && it.id != runningId }
    val ready = oldestFirst.filter { it.ticket == AnalysisTicket.READY && it.id != runningId }
    val failed = oldestFirst.filter { it.ticket == AnalysisTicket.FAILED && it.id != runningId }
    return listOfNotNull(
        when {
            active != null && !active.foreground ->
                AnalysisStatusRow.Running(entries.firstOrNull { it.id == runningId }, waiting.size, started = true)
            active == null && waiting.isNotEmpty() ->
                AnalysisStatusRow.Running(waiting.first(), waiting.size - 1, started = false)
            else -> null
        },
        ready.firstOrNull()?.let { AnalysisStatusRow.Ready(it, ready.size - 1) },
        failed.firstOrNull()?.let { AnalysisStatusRow.Failed(it, failed.size - 1) },
    )
}
