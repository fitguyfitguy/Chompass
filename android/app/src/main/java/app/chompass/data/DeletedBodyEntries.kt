package app.chompass.data

import app.chompass.models.BodyFatEntry
import app.chompass.models.UserProfile
import app.chompass.models.WeightEntry
import java.util.UUID

/**
 * Everything an Undo needs to put a deleted reading back exactly. Deleting the
 * newest reading also moves the profile (and may re-clamp an automatic calorie
 * target), which adding the reading back does not reverse on its own.
 */
data class DeletedWeight(
    val entry: WeightEntry,
    val profile: ProfileChange?,
    /** True when the delete removed a record Chompass had written to Health Connect. */
    val hadHealthRecord: Boolean,
)

/** Body-fat twin of [DeletedWeight]. */
data class DeletedBodyFat(
    val entry: BodyFatEntry,
    val profile: ProfileChange?,
    val hadHealthRecord: Boolean,
)

/** The profile on either side of a delete. */
data class ProfileChange(val before: UserProfile, val after: UserProfile) {
    /**
     * The profile to save on Undo, or null when [current] was changed by
     * something else since: then the caller derives it from the readings
     * instead of overwriting that change.
     */
    fun undoneFrom(current: UserProfile?): UserProfile? = before.takeIf { current == after }
}

/**
 * Whether Undo writes the reading to Health Connect. [foundOwnRecord] is the
 * lookup made before the delete. It can miss (no read access), so a reading
 * logged in the app (random id) also counts while sync is on. Readings that
 * came from Health Connect or a file have name-based ids and must not be
 * echoed back as a second record.
 */
internal fun hadHealthRecord(foundOwnRecord: Boolean, syncEnabled: Boolean, id: UUID): Boolean =
    foundOwnRecord || (syncEnabled && id.version() == 4)
