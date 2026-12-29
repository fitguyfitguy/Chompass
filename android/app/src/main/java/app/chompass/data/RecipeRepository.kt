package app.chompass.data

import app.chompass.models.FoodEntry
import app.chompass.models.Recipe
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * CRUD + logging for [Recipe] (composable multi-ingredient saved meals).
 * A parallel entity to single-item Favorites in [FoodRepository] — recipes
 * are never favorited/duplicated through that path, and logging a recipe
 * writes one named [app.chompass.models.FoodEntry] (with constituents) via
 * [FoodRepository.addEntry] so bucket persistence, Health Connect sync, and
 * the first-log review prompt all keep working unchanged.
 */
class RecipeRepository(
    private val prefs: PreferencesStore,
    private val foodRepository: FoodRepository,
    private val sync: app.chompass.sync.SyncRepository? = null,
) {
    val recipes: Flow<List<Recipe>> = prefs.recipes

    suspend fun saveRecipe(recipe: Recipe) {
        prefs.editListPref(Keys.RECIPES, Recipe.serializer()) { current ->
            val next = current.toMutableList()
            val idx = next.indexOfFirst { it.id == recipe.id }
            if (idx >= 0) next[idx] = recipe else next.add(recipe)
            next
        }
        sync?.touch(recipe.id, "recipe")
    }

    /** Upsert by id. Used by Mealie and Tandoor re-import so sources replace instead of duplicating. */
    suspend fun upsertRecipes(incoming: List<Recipe>) {
        if (incoming.isEmpty()) return
        prefs.editListPref(Keys.RECIPES, Recipe.serializer()) { current ->
            val next = current.toMutableList()
            for (recipe in incoming) {
                val idx = next.indexOfFirst { it.id == recipe.id }
                if (idx >= 0) next[idx] = recipe else next.add(recipe)
            }
            next
        }
        for (recipe in incoming) sync?.touch(recipe.id, "recipe")
    }

    /** Returns the position the recipe had (-1 when it was not stored), for [restoreRecipe]. */
    suspend fun deleteRecipe(recipe: Recipe): Int {
        var index = -1
        prefs.editListPref(Keys.RECIPES, Recipe.serializer()) { current ->
            index = current.indexOfFirst { it.id == recipe.id }
            current.filterNot { it.id == recipe.id }
        }
        sync?.tombstone(recipe.id, "recipe")
        return index
    }

    /**
     * Undo of [deleteRecipe]: the same recipe back at [index]. Does nothing for
     * a negative index (nothing was deleted) or when the id is stored again.
     */
    suspend fun restoreRecipe(recipe: Recipe, index: Int) {
        if (index < 0) return
        prefs.editListPref(Keys.RECIPES, Recipe.serializer()) { current ->
            if (current.any { it.id == recipe.id }) {
                current
            } else {
                current.toMutableList().apply { add(index.coerceAtMost(size), recipe) }
            }
        }
        sync?.touch(recipe.id, "recipe")
    }

    suspend fun moveRecipe(from: Int, to: Int) {
        prefs.editListPref(Keys.RECIPES, Recipe.serializer()) { current ->
            val list = current.toMutableList()
            if (from !in list.indices) return@editListPref list
            val item = list.removeAt(from)
            list.add(to.coerceIn(0, list.size), item)
            list
        }
    }

    /**
     * Logs a recipe as one named [app.chompass.models.FoodEntry] with its
     * constituents — every recipe does ([Recipe.logsAsNamedMeal] is always
     * true, hand-built included); `source` stays as import identity.
     *
     * Health Connect mirroring is the caller's job via
     * [FoodRepository.mirrorEntryToHealth] in the background after the sheet
     * dismisses (same contract as `addEntry(writeHealth = false)`).
     */
    suspend fun logRecipe(
        recipe: Recipe,
        logDate: Instant,
        mealType: String = recipe.mealType,
        planned: Boolean = false,
    ): List<FoodEntry> {
        val entry = recipe.toNamedMealEntry(logDate, mealType).copy(planned = planned)
        foodRepository.addEntries(listOf(entry), writeHealth = false)
        return listOf(entry)
    }
}
