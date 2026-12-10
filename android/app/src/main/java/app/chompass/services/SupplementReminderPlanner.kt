package app.chompass.services

import app.chompass.AppContainer
import app.chompass.models.SupplementReminder
import app.chompass.models.normalizedSupplements
import kotlinx.coroutines.flow.first
import java.time.ZoneId

/**
 * Single-chain supplement reminder plan (Codeberg #201): only the next fire
 * across all enabled supplements is armed. The receiver posts the supplements
 * due at that instant and re-arms from live prefs, so edits, toggles, and
 * deletions take effect at the next fire without bookkeeping per time.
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
