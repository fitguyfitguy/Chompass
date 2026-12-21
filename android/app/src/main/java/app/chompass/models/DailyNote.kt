package app.chompass.models

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

/**
 * A per-day free-text note (journaling: thoughts / progress / observations),
 * Codeberg #58a. One record per calendar day; the id derives from the date so
 * upsert-by-id == upsert-by-date and sync tombstone/revive semantics stay
 * correct for "the note for that day".
 *
 * [date] is written even by a `Json` that omits defaults, and a stored row
 * without it reads back as the day in [id]. With `LocalDate.now()` as a plain
 * default the note saved today matched that default, was stored without a
 * date, and decoded as "today" on every later day (Codeberg #131).
 */
@Serializable
data class DailyNote(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    @OptIn(ExperimentalSerializationApi::class)
    @Serializable(with = LocalDateSerializer::class)
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val date: LocalDate = dateFor(id) ?: LocalDate.now(),
    val text: String,
) {
    companion object {
        /** Upper bound on note length: keeps month bucket files small and the editor simple. */
        const val MAX_TEXT_LENGTH = 1000

        /**
         * Stable per-day id: same date always maps to the same record. The 128
         * bits are the day count since 1970-01-01 in the low 48 bits and zeros
         * elsewhere, so the PWA mirrors this with plain arithmetic (no MD5/
         * crypto needed) and both sides merge by id — a note written on two
         * devices for the same day collapses to last-write-wins.
         *
         * Wire form: `00000000-0000-0000-0000-<12 lowercase hex digits>`.
         */
        fun idFor(date: LocalDate): UUID {
            val days = date.toEpochDay() and 0x0000FFFFFFFFFFFFL
            return UUID.fromString("00000000-0000-0000-0000-" + days.toString(16).padStart(12, '0'))
        }

        /**
         * The day a per-day id from [idFor] names, or null for any other id
         * (a random one, or a date before 1970).
         */
        fun dateFor(id: UUID): LocalDate? {
            val epochDay = id.leastSignificantBits
            if (id.mostSignificantBits != 0L || epochDay < 0) return null
            return runCatching { LocalDate.ofEpochDay(epochDay) }.getOrNull()
        }
    }
}
