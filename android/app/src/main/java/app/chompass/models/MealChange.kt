package app.chompass.models

import app.chompass.services.ai.FoodAnalysis
import app.chompass.services.ai.toFoodEntry
import kotlin.math.abs
import kotlin.math.roundToInt

/** True when the row carries any energy or macros. */
internal fun FoodConstituent.hasNutrition(): Boolean = calories > 0 || protein > 0 || carbs > 0 || fat > 0

/** Comparable ingredient name: lowercase words, no punctuation. */
internal fun ingredientKey(name: String): String =
    name.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ')
        .filter { it.isNotEmpty() }.joinToString(" ")

/** One whole food as a single ingredient row, at its logged amount. 0 g when the weight is unknown. */
internal fun FoodEntry.toConstituent(): FoodConstituent = MicronutrientValues.from(this).applyTo(
    FoodConstituent(
        name = name,
        calories = calories,
        protein = protein,
        carbs = carbs,
        fat = fat,
        servingSizeGrams = portionGrams() ?: 0.0,
        emoji = emoji,
        // A stored quantity describes the old total and would pin later scaling.
        servingUnitOptions = servingUnitOptions.map { it.copy(quantity = null) },
        selectedServingUnit = selectedServingUnit,
        selectedServingQuantity = selectedServingQuantity,
    ),
)

/**
 * Rows to edit for [meal]. A food without a breakdown becomes row 1 itself, so
 * an added ingredient adds to the meal instead of replacing it. The same holds
 * for imported recipes whose rows carry no nutrition at all: their totals exist
 * only on the meal.
 */
internal fun seedBaseRow(rows: List<FoodConstituent>, meal: FoodEntry): List<FoodConstituent> {
    val base = meal.toConstituent()
    return when {
        rows.isEmpty() -> listOf(base)
        rows.none { it.hasNutrition() } && base.hasNutrition() -> listOf(
            // The other rows own the weight, so this one leaves it unknown.
            base.copy(servingSizeGrams = 0.0, selectedServingUnit = null, selectedServingQuantity = null),
        ) + rows
        else -> rows
    }
}

/**
 * One row of a meal being changed. [current] is always computed from [base], so
 * typing "1", "12", "120" never compounds. [amount] counts [unit]s, or portions
 * of the row as saved when its weight is unknown.
 */
internal data class MealChangeRow(
    val id: Int,
    val base: FoodConstituent,
    val amount: Double,
    val isOriginal: Boolean,
) {
    val weightKnown: Boolean get() = base.servingSizeGrams > 0
    val unit: ServingUnitOption
        get() = ServingUnitOption.optionMatching(
            ServingUnitOption.initialUnitId(base.selectedServingUnit ?: ServingUnitOption.grams.unit, base.servingUnitOptions),
            base.servingUnitOptions,
        )

    val current: FoodConstituent
        get() {
            val raw = if (weightKnown) amount * unit.gramsPerUnit / base.servingSizeGrams else amount
            if (abs(raw - 1.0) < 1e-9) return base
            val scaled = base.scaled(raw)
            return if (weightKnown) {
                scaled.copy(selectedServingUnit = unit.unit, selectedServingQuantity = amount)
            } else {
                scaled
            }
        }

    companion object {
        fun of(id: Int, base: FoodConstituent, isOriginal: Boolean): MealChangeRow {
            val row = MealChangeRow(id, base, 1.0, isOriginal)
            return if (row.weightKnown) row.copy(amount = base.servingSizeGrams / row.unit.gramsPerUnit) else row
        }
    }
}

/**
 * A saved meal being changed before it is logged. Pure and immutable: [source]
 * is never written back, and [toEntry] yields a new variant.
 */
internal data class MealChange(
    val source: FoodEntry,
    val originals: List<FoodConstituent>,
    val rows: List<MealChangeRow>,
) {
    val canLog: Boolean get() = rows.isNotEmpty()

    /** True once an ingredient or amount differs from the saved meal. */
    val changed: Boolean
        get() = rows.size != originals.size || rows.any { !it.isOriginal || it.current != it.base }

    fun add(food: FoodConstituent): MealChange = copy(rows = rows + MealChangeRow.of(nextId(), food, isOriginal = false))

    fun remove(id: Int): MealChange = copy(rows = rows.filterNot { it.id == id })

    fun setAmount(id: Int, amount: Double): MealChange =
        if (amount <= 0) this else copy(rows = rows.map { if (it.id == id) it.copy(amount = amount) else it })

    private fun nextId(): Int = maxOf(rows.maxOfOrNull { it.id } ?: -1, originals.lastIndex) + 1

    /**
     * The changed meal under [name], as a new entry. An unchanged mix keeps every
     * field of [source]. A changed one drops what described the old mix: photo,
     * note, product and database identity, and meal-level units. Never a plan:
     * a template that was planned is still logged as eaten.
     */
    fun toEntry(name: String): FoodEntry {
        val variantOf = if (name.trim().lowercase() == source.favoriteKey) source.variantOf else source.variantOf ?: source.favoriteKey
        if (!changed) return source.copy(name = name, variantOf = variantOf, planned = false)
        val current = rows.map { it.current }
        return totalMicros().applyTo(
            FoodEntry(
                name = name,
                calories = total(source.calories.toDouble()) { it.calories.toDouble() }.roundToInt(),
                protein = round1(total(source.protein) { it.protein }),
                carbs = round1(total(source.carbs) { it.carbs }),
                fat = round1(total(source.fat) { it.fat }),
                emoji = source.emoji,
                source = source.source,
                mealType = source.mealType,
                // One unknown weight makes the sum meaningless; keep the saved one.
                servingSizeGrams = if (current.any { it.servingSizeGrams <= 0 }) {
                    source.servingSizeGrams
                } else {
                    round1(current.sumOf { it.servingSizeGrams })
                },
                constituents = current,
                microsCompositionSignature = microsCompositionSignature(current),
                variantOf = variantOf,
            ),
        )
    }

    /**
     * Meal value after the change: the rows, plus whatever part of the saved
     * total its rows never explained (recipe-level nutrition, hand-corrected
     * totals, nutrients only known for the whole meal). That part shrinks and
     * grows with the original rows.
     */
    private fun total(meal: Double, of: (FoodConstituent) -> Double): Double {
        val unexplained = meal - originals.sumOf(of)
        return (unexplained * originalShare() + rows.sumOf { of(it.current) }).coerceAtLeast(0.0)
    }

    private fun originalShare(): Double {
        val left = rows.filter { it.isOriginal }
        val before = originals.sumOf { it.calories }
        return when {
            left.isEmpty() -> 0.0
            before > 0 -> left.sumOf { it.current.calories } / before.toDouble()
            else -> 1.0
        }
    }

    private fun totalMicros(): MicronutrientValues {
        val meal = MicronutrientValues.from(source)
        val before = originals.map { MicronutrientValues.from(it) }
        val now = rows.map { MicronutrientValues.from(it.current) }
        val share = originalShare()
        return MicronutrientField.entries.fold(MicronutrientValues()) { acc, field ->
            val rowsNow = now.mapNotNull { it[field] }
            val known = meal[field]
            val value = when {
                known != null ->
                    ((known - before.sumOf { it[field] ?: 0.0 }) * share + rowsNow.sum()).coerceAtLeast(0.0)
                rowsNow.isNotEmpty() -> rowsNow.sum()
                else -> null
            }
            acc.with(field, value?.let(::round1))
        }
    }

    /**
     * Applies an AI-changed mix as row edits. Rows the AI returned unchanged keep
     * their saved values, so an estimate never drifts foods the user did not
     * mention.
     */
    fun withAiResult(analysis: FoodAnalysis): MealChange {
        val answer = analysis.constituents.filter { it.name.isNotBlank() }
            .ifEmpty { listOf(analysis.toFoodEntry(source.source, source.mealType).toConstituent()) }
        val open = rows.toMutableList()
        var id = nextId()
        val next = answer.map { ai ->
            val match = open.firstOrNull { ingredientKey(it.base.name) == ingredientKey(ai.name) }
            if (match != null) open.remove(match)
            match?.adjustedTo(ai) ?: MealChangeRow.of(id++, ai, isOriginal = false)
        }
        return copy(rows = next)
    }

    /** This row at the amount [ai] gives it; null when only the AI row has usable values. */
    private fun MealChangeRow.adjustedTo(ai: FoodConstituent): MealChangeRow? {
        val now = current
        if (!now.hasNutrition() && ai.hasNutrition()) return null
        val ratio = when {
            weightKnown && ai.servingSizeGrams > 0 -> ai.servingSizeGrams / now.servingSizeGrams
            !weightKnown && now.calories > 0 && ai.calories > 0 -> ai.calories / now.calories.toDouble()
            else -> 1.0
        }
        // Estimates wobble; only a real difference is a change of amount.
        return if (abs(ratio - 1.0) <= 0.1) this else copy(amount = amount * ratio)
    }

    companion object {
        fun of(source: FoodEntry): MealChange {
            val originals = seedBaseRow(source.constituents.filter { it.name.isNotBlank() }, source)
            return MealChange(source, originals, originals.mapIndexed { i, row -> MealChangeRow.of(i, row, isOriginal = true) })
        }

        private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0
    }
}
