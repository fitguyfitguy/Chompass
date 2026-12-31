package app.chompass.ui.home

import app.chompass.models.FoodEntry
import app.chompass.services.grounding.FoodSuggestion
import java.time.Instant

/**
 * Foods picked in the Add Food sheet's select mode. Holds the rows themselves,
 * not positions or keys: switching tabs or searching replaces the list on
 * screen, and a picked food must outlive the list it was picked from.
 */
data class FoodSelection(
    val active: Boolean = false,
    /** In the order they were tapped; the first one is the base when combining. */
    val items: List<FoodSuggestion> = emptyList(),
    /** The picks are open in the Change sheet. Cancelling there returns to select mode. */
    val combining: Boolean = false,
) {
    val count: Int get() = items.size
    val calories: Int get() = items.sumOf(::suggestionCalories)
    val canLog: Boolean get() = items.isNotEmpty()
    val canCombine: Boolean get() = items.size >= 2

    operator fun contains(food: FoodSuggestion): Boolean = items.any { it.key == food.key }

    fun start(): FoodSelection = copy(active = true)

    /** Adds [food], or removes it when a row with the same food key is already picked. */
    fun toggle(food: FoodSuggestion): FoodSelection = when {
        !active || !food.isSelectable -> this
        food in this -> copy(items = items.filterNot { it.key == food.key })
        else -> copy(items = items + food)
    }

    /**
     * One new diary entry per pick, each at its saved amount. [mealFor] maps the
     * meal a food was saved under to the slot it is logged in.
     */
    fun toEntries(timestamp: Instant, planned: Boolean, mealFor: (String) -> String): List<FoodEntry> =
        items.mapNotNull { food ->
            when (food) {
                is FoodSuggestion.SavedFood ->
                    food.template.duplicatedForLogging(timestamp, mealFor(food.template.mealType))
                is FoodSuggestion.SavedRecipe ->
                    food.recipe.toNamedMealEntry(timestamp, mealFor(food.recipe.mealType))
                is FoodSuggestion.DatabaseHit -> null
            }?.copy(planned = planned)
        }

    /** The picks as whole meals, base first, for the Change sheet. */
    fun toMeals(now: Instant): List<FoodEntry> = items.mapNotNull { it.toMeal(now) }
}

/** A saved food or recipe as one meal. Null for a database hit, which needs a review first. */
internal fun FoodSuggestion.toMeal(now: Instant): FoodEntry? = when (this) {
    is FoodSuggestion.SavedFood -> template
    is FoodSuggestion.SavedRecipe -> recipe.toNamedMealEntry(now)
    is FoodSuggestion.DatabaseHit -> null
}

/**
 * Database hits stay out: their portion is a label serving or a flat 100 g, not
 * an amount the user ever confirmed, so they always go through the review sheet.
 */
internal val FoodSuggestion.isSelectable: Boolean get() = this !is FoodSuggestion.DatabaseHit
