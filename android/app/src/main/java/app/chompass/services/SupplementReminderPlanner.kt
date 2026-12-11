package app.chompass.services

import app.chompass.AppContainer
import app.chompass.models.SupplementReminder
import app.chompass.models.normalizedSupplements
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/**
 * Single-chain supplement reminder plan (Codeberg #201): only the next fire
 * across all enabled supplements is armed. The receiver posts the supplements
 * due from the scheduled instant up to when the alarm actually fires, so a
 * late fire still posts the slots it skipped past, then re-arms from live
 * prefs, so edits, toggles, and deletions take effect at the next fire
 * without bookkeeping per time.
 */
object SupplementReminderPlanner {
    data class Plan(
        val nextFireMillis: Long,
        /** Configured minutes of day the chain fires for; matched at fire time by value, not local clock. */
        val minutesOfDay: Int,
    )

    suspend fun next(
        container: AppContainer,
        nowMillis: Long = System.currentTimeMillis(),
    ): Plan? {
        if (!container.prefs.notificationsEnabled.first()) return null
        if (!container.notifications.canPostNotifications()) return null
        return next(container.prefs.supplementReminders.first(), nowMillis)
    }

    fun next(
        reminders: List<SupplementReminder>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Plan? {
        val enabled = reminders.normalizedSupplements().filter { it.enabled }
        var best: Long? = null
        var bestMinutes: Int? = null
        for (reminder in enabled) {
            for (minutes in reminder.timesMinutes) {
                val fire = nextDailyFireMillis(minutes / 60, minutes % 60, nowMillis, zone)
                if (best == null || fire < best) {
                    best = fire
                    bestMinutes = minutes
                }
            }
        }
        val fireAt = best ?: return null
        return Plan(fireAt, bestMinutes ?: 0)
    }

    /** Names of enabled supplements configured for [minutesOfDay], matched by value. */
    fun dueNamesAtMinutes(
        reminders: List<SupplementReminder>,
        minutesOfDay: Int,
    ): List<String> = reminders.normalizedSupplements()
        .filter { it.enabled && minutesOfDay in it.timesMinutes }
        .map { it.name }

    /**
     * Names due in [windowStartMillis]..[windowEndMillis]: every enabled supplement
     * with a configured time whose occurrence instant falls in the window. A late
     * fire therefore posts the slots it skipped past, not only the one it was armed
     * for. An end before the start (clock moved back) collapses to the scheduled
     * slot alone.
     */
    fun dueNamesBetween(
        reminders: List<SupplementReminder>,
        windowStartMillis: Long,
        windowEndMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<String> {
        val end = maxOf(windowEndMillis, windowStartMillis)
        val firstDate = Instant.ofEpochMilli(windowStartMillis).atZone(zone).toLocalDate()
        val lastDate = Instant.ofEpochMilli(end).atZone(zone).toLocalDate()
        return reminders.normalizedSupplements()
            .filter { it.enabled }
            .filter { reminder ->
                var date = firstDate
                var due = false
                while (!date.isAfter(lastDate) && !due) {
                    due = reminder.timesMinutes.any { minutes ->
                        val fire = date.atTime(minutes / 60, minutes % 60).atZone(zone)
                            .toInstant().toEpochMilli()
                        fire in windowStartMillis..end
                    }
                    date = date.plusDays(1)
                }
                due
            }
            .map { it.name }
    }

    /** Arms the next supplement fire, or cancels when nothing is enabled. */
    suspend fun rearm(container: AppContainer) {
        val plan = next(container)
        if (plan != null) {
            container.notifications.scheduleSupplementReminderAt(plan.nextFireMillis, plan.minutesOfDay)
        } else {
            container.notifications.cancelSupplementReminder()
        }
    }
}
