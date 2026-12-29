package app.chompass.models

import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID
import kotlin.math.roundToInt

/**
 * One ingredient in a [Recipe]. Nutrition is stored "at 1x" (base*) plus a
 * user-editable [quantityScale] multiplier, so scaling one ingredient never
 * loses the original values it was added with.
 */
@Serializable
data class RecipeIngredient(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val emoji: String? = null,
    /** Culinary amount from the source import (e.g. "50"), display-only. */
    val amountText: String? = null,
    /** Culinary unit from the source import (e.g. "g"), display-only. */
    val unitText: String? = null,
    val baseCalories: Int,
    val baseProtein: Double,
    val baseCarbs: Double,
    val baseFat: Double,
    val quantityScale: Double = 1.0,
    val baseSugar: Double? = null,
    val baseAddedSugar: Double? = null,
    val baseFiber: Double? = null,
    val baseSaturatedFat: Double? = null,
    val baseMonounsaturatedFat: Double? = null,
    val basePolyunsaturatedFat: Double? = null,
    val baseCholesterol: Double? = null,
    val baseSodium: Double? = null,
    val basePotassium: Double? = null,
    val baseTransFat: Double? = null,
    val baseCalcium: Double? = null,
    val baseIron: Double? = null,
    val baseMagnesium: Double? = null,
    val baseZinc: Double? = null,
    val baseVitaminA: Double? = null,
    val baseVitaminC: Double? = null,
    val baseVitaminD: Double? = null,
    val baseVitaminB12: Double? = null,
    val baseVitaminE: Double? = null,
    val baseVitaminK: Double? = null,
    val baseFolate: Double? = null,
    val baseOmega3: Double? = null,
    val baseCaffeine: Double? = null,
    /** Weight at 1x when known. Local only: the recipe wire does not carry it. */
    val baseGrams: Double? = null,
) {
    /** Weight at the current [quantityScale]; null when it was never recorded. */
    val grams: Double? get() = baseGrams?.takeIf { it > 0 }?.times(quantityScale)
    val calories: Int get() = (baseCalories * quantityScale).roundToInt()
    val protein: Double get() = baseProtein * quantityScale
    val carbs: Double get() = baseCarbs * quantityScale
    val fat: Double get() = baseFat * quantityScale
    val sugar: Double? get() = baseSugar?.times(quantityScale)
    val addedSugar: Double? get() = baseAddedSugar?.times(quantityScale)
    val fiber: Double? get() = baseFiber?.times(quantityScale)
    val saturatedFat: Double? get() = baseSaturatedFat?.times(quantityScale)
    val monounsaturatedFat: Double? get() = baseMonounsaturatedFat?.times(quantityScale)
    val polyunsaturatedFat: Double? get() = basePolyunsaturatedFat?.times(quantityScale)
    val cholesterol: Double? get() = baseCholesterol?.times(quantityScale)
    val sodium: Double? get() = baseSodium?.times(quantityScale)
    val potassium: Double? get() = basePotassium?.times(quantityScale)
    val transFat: Double? get() = baseTransFat?.times(quantityScale)
    val calcium: Double? get() = baseCalcium?.times(quantityScale)
    val iron: Double? get() = baseIron?.times(quantityScale)
    val magnesium: Double? get() = baseMagnesium?.times(quantityScale)
    val zinc: Double? get() = baseZinc?.times(quantityScale)
    val vitaminA: Double? get() = baseVitaminA?.times(quantityScale)
    val vitaminC: Double? get() = baseVitaminC?.times(quantityScale)
    val vitaminD: Double? get() = baseVitaminD?.times(quantityScale)
    val vitaminB12: Double? get() = baseVitaminB12?.times(quantityScale)
    val vitaminE: Double? get() = baseVitaminE?.times(quantityScale)
    val vitaminK: Double? get() = baseVitaminK?.times(quantityScale)
    val folate: Double? get() = baseFolate?.times(quantityScale)
    val omega3: Double? get() = baseOmega3?.times(quantityScale)
    val caffeine: Double? get() = baseCaffeine?.times(quantityScale)

    /** Every optional nutrient at the current [quantityScale]. */
    val micros: MicronutrientValues
        get() = MicronutrientValues.from(toFillCandidate()).scaled(quantityScale, round1 = false)

    /** Converts an already-resolved [FoodEntry] snapshot into a fresh ingredient at 1x scale. */
    companion object {
        fun fromFoodEntry(entry: FoodEntry): RecipeIngredient = RecipeIngredient(
            name = entry.name,
            emoji = entry.emoji,
            baseCalories = entry.calories,
            baseProtein = entry.protein,
            baseCarbs = entry.carbs,
            baseFat = entry.fat,
            baseSugar = entry.sugar,
            baseAddedSugar = entry.addedSugar,
            baseFiber = entry.fiber,
            baseSaturatedFat = entry.saturatedFat,
            baseMonounsaturatedFat = entry.monounsaturatedFat,
            basePolyunsaturatedFat = entry.polyunsaturatedFat,
            baseCholesterol = entry.cholesterol,
            baseSodium = entry.sodium,
            basePotassium = entry.potassium,
            baseTransFat = entry.transFat,
            baseCalcium = entry.calcium,
            baseIron = entry.iron,
            baseMagnesium = entry.magnesium,
            baseZinc = entry.zinc,
            baseVitaminA = entry.vitaminA,
            baseVitaminC = entry.vitaminC,
            baseVitaminD = entry.vitaminD,
            baseVitaminB12 = entry.vitaminB12,
            baseVitaminE = entry.vitaminE,
            baseVitaminK = entry.vitaminK,
            baseFolate = entry.folate,
            baseOmega3 = entry.omega3,
            baseCaffeine = entry.caffeine,
            baseGrams = entry.portionGrams(),
        )
    }

    /**
     * FoodEntry view of this ingredient's base (1x) values, for the fill-missing
     * scan and prompt ([app.chompass.models.gapReport] / `FoodAnalysisService.fillEntry`
     * both speak FoodEntry). No serving info: the fill merge must run at factor 1.0
     * so written values land 1x and [filledFrom] can map them straight back.
     */
    fun toFillCandidate(): FoodEntry = FoodEntry(
        name = name,
        calories = baseCalories,
        protein = baseProtein,
        carbs = baseCarbs,
        fat = baseFat,
        emoji = emoji,
        source = FoodSource.MANUAL,
        sugar = baseSugar,
        addedSugar = baseAddedSugar,
        fiber = baseFiber,
        saturatedFat = baseSaturatedFat,
        monounsaturatedFat = baseMonounsaturatedFat,
        polyunsaturatedFat = basePolyunsaturatedFat,
        cholesterol = baseCholesterol,
        sodium = baseSodium,
        potassium = basePotassium,
        transFat = baseTransFat,
        calcium = baseCalcium,
        iron = baseIron,
        magnesium = baseMagnesium,
        zinc = baseZinc,
        vitaminA = baseVitaminA,
        vitaminC = baseVitaminC,
        vitaminD = baseVitaminD,
        vitaminB12 = baseVitaminB12,
        vitaminE = baseVitaminE,
        vitaminK = baseVitaminK,
        folate = baseFolate,
        omega3 = baseOmega3,
        caffeine = baseCaffeine,
    )

    /**
     * Maps a fill-merged candidate back onto this ingredient's base (1x)
     * fields. Safe by construction: the fill merge writes only missing
     * (zero / null) values, so id, name, emoji, and [quantityScale] are
     * preserved and known values pass through unchanged.
     */
    fun filledFrom(entry: FoodEntry): RecipeIngredient = copy(
        baseCalories = entry.calories,
        baseProtein = entry.protein,
        baseCarbs = entry.carbs,
        baseFat = entry.fat,
        baseSugar = entry.sugar,
        baseAddedSugar = entry.addedSugar,
        baseFiber = entry.fiber,
        baseSaturatedFat = entry.saturatedFat,
        baseMonounsaturatedFat = entry.monounsaturatedFat,
        basePolyunsaturatedFat = entry.polyunsaturatedFat,
        baseCholesterol = entry.cholesterol,
        baseSodium = entry.sodium,
        basePotassium = entry.potassium,
        baseTransFat = entry.transFat,
        baseCalcium = entry.calcium,
        baseIron = entry.iron,
        baseMagnesium = entry.magnesium,
        baseZinc = entry.zinc,
        baseVitaminA = entry.vitaminA,
        baseVitaminC = entry.vitaminC,
        baseVitaminD = entry.vitaminD,
        baseVitaminB12 = entry.vitaminB12,
        baseVitaminE = entry.vitaminE,
        baseVitaminK = entry.vitaminK,
        baseFolate = entry.folate,
        baseOmega3 = entry.omega3,
        baseCaffeine = entry.caffeine,
    )
}

/** A named, ordered collection of independently scalable [RecipeIngredient]s — a composable saved meal. */
@Serializable
data class Recipe(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val emoji: String? = null,
    val mealType: String = MealType.OTHER.id,
    val ingredients: List<RecipeIngredient> = emptyList(),
    @Serializable(with = InstantSerializer::class)
    val createdAt: Instant = Instant.now(),
    /** Import stamp, e.g. `mealie:<slug>` or `tandoor:<host>:<id>`. Null for hand-built recipes. */
    val source: String? = null,
    val nutritionCalories: Int? = null,
    val nutritionProtein: Double? = null,
    val nutritionCarbs: Double? = null,
    val nutritionFat: Double? = null,
    val nutritionFiber: Double? = null,
    val nutritionSugar: Double? = null,
    val nutritionSodium: Double? = null,
    /** Servings the source recipe declared (Mealie `recipeServings`); display-only. */
    val servingsPerRecipe: Double? = null,
    /** Cooking notes and instructions (free text). Null when the recipe has none. */
    val notes: String? = null,
) {
    val totalCalories: Int get() = nutritionCalories ?: ingredients.sumOf { it.calories }
    val totalProtein: Double get() = nutritionProtein ?: ingredients.sumOf { it.protein }
    val totalCarbs: Double get() = nutritionCarbs ?: ingredients.sumOf { it.carbs }
    val totalFat: Double get() = nutritionFat ?: ingredients.sumOf { it.fat }

    /** Sums a nullable per-ingredient nutrient — null only if every ingredient omitted it. */
    private fun sumOptional(selector: (RecipeIngredient) -> Double?): Double? {
        if (ingredients.none { selector(it) != null }) return null
        return ingredients.sumOf { selector(it) ?: 0.0 }
    }

    val totalSugar: Double? get() = nutritionSugar ?: sumOptional { it.sugar }
    val totalFiber: Double? get() = nutritionFiber ?: sumOptional { it.fiber }
    val totalSodium: Double? get() = nutritionSodium ?: sumOptional { it.sodium }

    /** All optional nutrients; one is null only if every ingredient omitted it. */
    val totalMicros: MicronutrientValues
        get() = MicronutrientField.entries
            .fold(MicronutrientValues()) { acc, field -> acc.with(field, sumOptional { it.micros[field] }) }
            .copy(sugar = totalSugar, fiber = totalFiber, sodium = totalSodium)

    /**
     * Copy with [editedIngredients] in place, shifting each recipe-level
     * nutrition override by what the edit changed. Imported recipes carry
     * source overrides that shadow the ingredient sums, so without the shift
     * ingredient edits would not move the totals at all. Fill-missing writes
     * measured values into the original ingredients without changing their
     * scales, and that measurement alone must not shift the override or the
     * source totals would be double counted. Null overrides stay null and
     * Removing an original ingredient subtracts its stored base values,
     * which for a previously filled ingredient are the filled ones.
     * keep falling back to the ingredient sums.
     */
    fun withIngredients(editedIngredients: List<RecipeIngredient>): Recipe {
        val editedById = editedIngredients.associateBy { it.id }
        val originalIds = ingredients.map { it.id }.toSet()
        fun deltaFor(base: (RecipeIngredient) -> Double): Double {
            var delta = 0.0
            for (original in ingredients) {
                val now = editedById[original.id]
                if (now == null) {
                    delta -= base(original) * original.quantityScale
                } else {
                    delta += base(now) * (now.quantityScale - original.quantityScale)
                }
            }
            for (added in editedIngredients) {
                if (added.id !in originalIds) {
                    delta += base(added) * added.quantityScale
                }
            }
            return delta
        }
        fun shifted(override: Double?, base: (RecipeIngredient) -> Double): Double? =
            override?.let { it + deltaFor(base) }
        return copy(
            ingredients = editedIngredients,
            nutritionCalories = nutritionCalories?.let { it + deltaFor { ing -> ing.baseCalories.toDouble() }.roundToInt() },
            nutritionProtein = shifted(nutritionProtein) { it.baseProtein },
            nutritionCarbs = shifted(nutritionCarbs) { it.baseCarbs },
            nutritionFat = shifted(nutritionFat) { it.baseFat },
            nutritionFiber = shifted(nutritionFiber) { it.baseFiber ?: 0.0 },
            nutritionSugar = shifted(nutritionSugar) { it.baseSugar ?: 0.0 },
            nutritionSodium = shifted(nutritionSodium) { it.baseSodium ?: 0.0 },
        )
    }

    /**
     * Every recipe logs as one named diary row — hand-built included.
     * [MEALIE_SOURCE_PREFIX] stays as import identity only, not a
     * logging-mode flag.
     */
    val logsAsNamedMeal: Boolean get() = true

    /**
     * Weight of one ingredient, or null. An imported "50 g" counts only when the
     * recipe is one serving: otherwise the amount belongs to the whole pot.
     */
    private fun knownGrams(ingredient: RecipeIngredient): Double? {
        ingredient.grams?.let { return it }
        if (servingsPerRecipe != null && servingsPerRecipe != 1.0) return null
        val perUnit = when (ingredient.unitText?.trim()?.lowercase()) {
            "g", "gram", "grams", "gramm" -> 1.0
            "kg", "kilogram", "kilograms", "kilogramm" -> 1000.0
            else -> return null
        }
        val amount = ingredient.amountText?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return null
        return (amount * perUnit * ingredient.quantityScale).takeIf { it > 0 }
    }

    fun toNamedMealEntry(logDate: Instant, mealType: String = this.mealType): FoodEntry {
        val constituents = ingredients.map { ing ->
            FoodConstituent(
                name = ing.name,
                calories = ing.calories,
                protein = ing.protein,
                carbs = ing.carbs,
                fat = ing.fat,
                // 0 g means "weight unknown" (see commitConstituentDisplayEdit).
                servingSizeGrams = knownGrams(ing) ?: 0.0,
                emoji = ing.emoji,
                sugar = ing.sugar,
                addedSugar = ing.addedSugar,
                fiber = ing.fiber,
                saturatedFat = ing.saturatedFat,
                monounsaturatedFat = ing.monounsaturatedFat,
                polyunsaturatedFat = ing.polyunsaturatedFat,
                cholesterol = ing.cholesterol,
                sodium = ing.sodium,
                potassium = ing.potassium,
                transFat = ing.transFat,
                calcium = ing.calcium,
                iron = ing.iron,
                magnesium = ing.magnesium,
                zinc = ing.zinc,
                vitaminA = ing.vitaminA,
                vitaminC = ing.vitaminC,
                vitaminD = ing.vitaminD,
                vitaminB12 = ing.vitaminB12,
                vitaminE = ing.vitaminE,
                vitaminK = ing.vitaminK,
                folate = ing.folate,
                omega3 = ing.omega3,
                caffeine = ing.caffeine,
            )
        }
        val entry = FoodEntry(
            name = name,
            calories = totalCalories,
            protein = totalProtein,
            carbs = totalCarbs,
            fat = totalFat,
            timestamp = logDate,
            emoji = emoji,
            source = FoodSource.MANUAL,
            mealType = mealType,
            recipeLogId = null,
            servingSizeGrams = constituents.takeIf { rows -> rows.isNotEmpty() && rows.all { it.servingSizeGrams > 0 } }
                ?.sumOf { it.servingSizeGrams },
            constituents = constituents,
        )
        return totalMicros.applyTo(entry)
    }

    companion object {
        /**
         * Unsaved recipe with one ingredient per diary entry, each at its logged
         * amount. The meal type is kept only when every entry shares it.
         */
        fun fromDiaryEntries(entries: List<FoodEntry>): Recipe = Recipe(
            name = "",
            mealType = entries.map { it.mealType }.distinct().singleOrNull() ?: MealType.OTHER.id,
            ingredients = entries.map(RecipeIngredient::fromFoodEntry),
        )

        const val MEALIE_SOURCE_PREFIX = "mealie:"
        const val TANDOOR_SOURCE_PREFIX = "tandoor:"
    }
}
