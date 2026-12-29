package app.chompass.ui.home

import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.microsCompositionSignature
import app.chompass.models.microsStaleFor
import app.chompass.services.ai.FoodAnalysis

/** What an edit sheet asks the AI to redo. [entry] is the draft as Save would commit it. */
sealed interface ReprocessRequest {
    val entry: FoodEntry

    /** New totals for the edited ingredient mix. No photo, no note. */
    data class Recalculate(override val entry: FoodEntry) : ReprocessRequest

    /** Full re-read with the note; with the photo only while it still shows this meal. */
    data class Reanalyze(override val entry: FoodEntry, val usePhoto: Boolean) : ReprocessRequest
}

/**
 * Whether the meal photo still shows [rows]. Once the user changed the
 * ingredients, now or in an earlier edit (the stored mix signature differs, or
 * the entry is marked), the photo would bring the old meal back. A photo picked
 * in this edit replaces the old one and counts as current.
 */
internal fun photoMatchesIngredients(
    saved: FoodEntry,
    rows: List<FoodConstituent>,
    imageFilename: String? = saved.imageFilename,
): Boolean = imageFilename != saved.imageFilename ||
    !saved.photoOutdated && rows == saved.constituents && !microsStaleFor(saved.microsCompositionSignature, rows)

/**
 * Whether a reviewed food is saved with a photo that no longer shows it: the
 * photo was marked before, or the user changed the ingredients of [reviewed]
 * into [rows]. Another portion of the same mix does not count.
 */
internal fun reviewedPhotoOutdated(
    imageFilename: String?,
    source: FoodEntry?,
    reviewed: FoodAnalysis?,
    rows: List<FoodConstituent>,
): Boolean = imageFilename != null && (
    source?.photoOutdated == true && source.imageFilename == imageFilename ||
        reviewed != null && microsCompositionSignature(reviewed.constituents) != microsCompositionSignature(rows)
    )

/** Link to the base meal of a reviewed saved food, unless it is now saved as that meal. */
internal fun reviewedVariantOf(source: FoodEntry?, name: String): String? =
    source?.variantOf?.takeIf { it != name.trim().lowercase() }
