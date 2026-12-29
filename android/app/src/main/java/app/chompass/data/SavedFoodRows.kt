package app.chompass.data

import app.chompass.models.FoodEntry
import app.chompass.services.grounding.FoodSuggestion
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs

private const val USUAL_MIN_LOGS = 3
private const val USUAL_DAYS = 30L
private const val USUAL_WINDOW_MINUTES = 90
private const val DAY_MINUTES = 24 * 60

/** How far back [SavedFoodIndexEntry.recentLogs] needs to reach. */
internal val USUAL_LOOKBACK: Duration = Duration.ofDays(USUAL_DAYS)

/** The time of day to rank for: the log time picked on Home, else the clock. */
internal fun usualTimeNow(picked: LocalTime?, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
    if (picked == null) return now
    // Keep the instant at or after every log, or today's own logs would not count.
    val at = now.with(picked)
    return if (at.isBefore(now)) at.plusDays(1) else at
}

/** At least three logs in the last 30 days within 90 minutes of this time of day. */
internal fun isUsualAt(logs: List<Instant>, now: ZonedDateTime): Boolean {
    val current = now.toInstant()
    val oldest = current.minus(USUAL_LOOKBACK)
    val minute = now.hour * 60 + now.minute
    return logs.count { log ->
        if (log.isBefore(oldest) || log.isAfter(current)) return@count false
        val at = log.atZone(now.zone)
        val apart = abs(at.hour * 60 + at.minute - minute)
        minOf(apart, DAY_MINUTES - apart) <= USUAL_WINDOW_MINUTES
    } >= USUAL_MIN_LOGS
}

/** One picker row: the first food of a family in list order, and its other variants. */
internal data class SavedRowGroup<T>(val head: T, val variants: List<T> = emptyList(), val usualNow: Boolean = false) {
    val members: List<T> get() = listOf(head) + variants
}

/** Collapses variants into one row each, at the place of the family's first item. */
internal fun <T> collapseFamilies(items: List<T>, families: MealFamilies, keyOf: (T) -> String): List<SavedRowGroup<T>> =
    items.groupBy { families.idOf(keyOf(it)) }.values.map { SavedRowGroup(it.first(), it.drop(1)) }

/**
 * Moves groups usually logged around [now] to the front; both halves keep their
 * order. Logs of all variants count together: porridge every morning is a habit
 * even when the topping never repeats.
 */
internal fun <T> usualFirst(
    groups: List<SavedRowGroup<T>>,
    now: ZonedDateTime,
    logsOf: (T) -> List<Instant>,
): List<SavedRowGroup<T>> {
    val (usual, rest) = groups.map { it.copy(usualNow = isUsualAt(it.members.flatMap(logsOf), now)) }.partition { it.usualNow }
    return usual + rest
}

internal fun savedFoodFamilies(index: List<SavedFoodIndexEntry>): MealFamilies = mealFamilies(
    templates = index.map { it.template },
    links = index.mapNotNull { e -> e.variantOf?.let { e.template.favoriteKey to it } }.toMap(),
)

private fun SavedRowGroup<SavedFoodIndexEntry>.asRow(): FoodSuggestion.SavedFood =
    head.asSuggestion().copy(variants = variants.map { it.asSuggestion() }, usualNow = usualNow)

/** Add Food's Recents without a query. */
internal fun recentSavedRows(index: List<SavedFoodIndexEntry>, now: ZonedDateTime): List<FoodSuggestion.SavedFood> =
    usualFirst(
        collapseFamilies(index.sortedByDescending { it.lastLogged }, savedFoodFamilies(index)) { it.template.favoriteKey },
        now,
    ) { it.recentLogs }.map { it.asRow() }

/** Add Food's Frequent without a query; a family counts all its variants. */
internal fun frequentSavedRows(index: List<SavedFoodIndexEntry>): List<FoodSuggestion.SavedFood> {
    val sorted = index.filter { it.logCount > 0 }.sortedWith(
        compareByDescending<SavedFoodIndexEntry> { it.logCount }.thenBy { it.template.name.lowercase() },
    )
    return collapseFamilies(sorted, savedFoodFamilies(index)) { it.template.favoriteKey }
        .sortedByDescending { group -> group.members.sumOf { it.logCount } }
        .map { it.asRow() }
}

/** What Saved Meals needs besides its rows: families, and recent log times by food key. */
internal class SavedRowsContext(val families: MealFamilies, val recentLogs: Map<String, List<Instant>>)

internal fun savedRowsContext(entries: List<FoodEntry>, now: Instant): SavedRowsContext {
    val since = now.minus(USUAL_LOOKBACK)
    return SavedRowsContext(
        families = mealFamilies(recentFoodTemplates(entries, limit = Int.MAX_VALUE), variantLinks(entries)),
        recentLogs = entries.filter { !it.planned && !it.timestamp.isBefore(since) }
            .groupBy({ it.favoriteKey }, { it.timestamp }),
    )
}
