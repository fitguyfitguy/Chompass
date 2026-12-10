package app.chompass.data

import app.chompass.models.SupplementReminder
import app.chompass.models.encodeSupplementReminders
import app.chompass.models.parseSupplementReminders
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Supplement reminders (Codeberg #201): device-local JSON pref. Reminder-only
 * config (names, on/off, times). Not synced, not exported, no intake records.
 */
internal val PreferencesStore.supplementRemindersImpl: Flow<List<SupplementReminder>>
    get() = stringPref(Keys.SUPPLEMENT_REMINDERS)
        .map { parseSupplementReminders(it, json) }

internal suspend fun PreferencesStore.setSupplementRemindersImpl(
    reminders: List<SupplementReminder>,
) = setStringPref(Keys.SUPPLEMENT_REMINDERS, reminders.encodeSupplementReminders(json))
