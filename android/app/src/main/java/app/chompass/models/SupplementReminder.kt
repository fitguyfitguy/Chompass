package app.chompass.models

import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * One supplement reminder (Codeberg #201): a free-text name plus the daily
 * clock times that nudge the user to take it. Reminder-only by design. Nothing
 * is logged when it fires, so there is no intake history, dose, or streak.
 * Device-local prefs only. Never synced or exported.
 */
@Serializable
data class SupplementReminder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val enabled: Boolean = true,
    /** Minutes of day (0..1439), sorted and distinct. */
    val timesMinutes: List<Int> = listOf(DEFAULT_TIME_MINUTES),
) {
    /** Trimmed name with times clamped, sorted, and deduped. Null when unusable. */
    fun normalized(): SupplementReminder? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return null
        val cleanTimes = timesMinutes.map { it.coerceIn(0, MAX_TIME_MINUTES) }.distinct().sorted()
        if (cleanTimes.isEmpty()) return null
        return copy(name = cleanName, timesMinutes = cleanTimes)
    }

    companion object {
        const val DEFAULT_TIME_MINUTES = 8 * 60
        const val MAX_TIME_MINUTES = 23 * 60 + 59
        const val MAX_NAME_LENGTH = 40
        const val MAX_PER_USER = 8
    }
}

/** Normalizes a stored list, dropping unusable rows and capping the count. */
fun List<SupplementReminder>.normalizedSupplements(): List<SupplementReminder> =
    mapNotNull { it.normalized() }.take(SupplementReminder.MAX_PER_USER)

/** Parses the stored JSON list; corrupt storage logs the failure and reads as no reminders. */
fun parseSupplementReminders(raw: String?, json: Json): List<SupplementReminder> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        json.decodeFromString<List<SupplementReminder>>(raw)
    }.getOrElse { error ->
        Log.w("SupplementReminders", "Supplement JSON failed to parse; treating as none", error)
        emptyList()
    }.normalizedSupplements()
}

fun List<SupplementReminder>.encodeSupplementReminders(json: Json): String =
    json.encodeToString(normalizedSupplements())
