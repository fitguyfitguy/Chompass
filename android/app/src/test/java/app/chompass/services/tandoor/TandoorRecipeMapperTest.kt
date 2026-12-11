package app.chompass.services.tandoor

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TandoorRecipeMapperTest {
    private val host = "https://tandoor.example"
    @Test
    fun fromDetail_stepsIngredientsAndNutrition() {
        val recipe = TandoorRecipeMapper.fromDetailJson(
            """
            {
              "id": 42,
              "name": "Evening Salad",
              "servings": 2,
              "nutrition": {"calories": 350, "proteins": 12, "carbohydrates": 20.5, "fats": 22},
              "steps": [
                {"ingredients": [
                  {"amount": 2, "unit": {"name": "cups"}, "food": {"name": "lettuce"}, "note": "torn"},
                  {"amount": 1, "unit": {"name": "tbsp"}, "food": {"name": "olive oil"}}
                ]}
              ]
            }
            """.trimIndent(), host,
        )!!

        assertEquals("Evening Salad", recipe.name)
        assertEquals("tandoor:tandoor.example:42", recipe.source)
        assertEquals(TandoorRecipeMapper.recipeIdForId(42, host), recipe.id)
        assertEquals(2.0, recipe.servingsPerRecipe!!, 0.001)
        val lettuce = recipe.ingredients[0]
        assertEquals("lettuce (torn)", lettuce.name)
        assertEquals("2", lettuce.amountText)
        assertEquals("cups", lettuce.unitText)
        assertEquals("olive oil", recipe.ingredients[1].name)
        assertTrue(recipe.ingredients.all { it.baseCalories == 0 })
        assertEquals(350, recipe.nutritionCalories)
        assertEquals(12.0, recipe.nutritionProtein!!, 0.001)
        assertEquals(20.5, recipe.nutritionCarbs!!, 0.001)
        assertEquals(22.0, recipe.nutritionFat!!, 0.001)
        assertEquals(350, recipe.totalCalories)
        assertTrue(recipe.logsAsNamedMeal)
    }

    @Test
    fun fromDetail_allZeroNutritionStaysNull() {
        val recipe = TandoorRecipeMapper.fromDetailJson(
            """
            {
              "id": 7,
              "name": "Plain Soup",
              "nutrition": {"calories": 0, "proteins": 0, "carbohydrates": 0, "fats": 0},
              "steps": [{"ingredients": [{"amount": 1, "food": {"name": "onion"}}]}]
            }
            """.trimIndent(), host,
        )!!

        assertNull(recipe.nutritionCalories)
        assertNull(recipe.nutritionProtein)
        assertEquals(0, recipe.totalCalories)
        assertEquals("1", recipe.ingredients.single().amountText)
        assertNull(recipe.ingredients.single().unitText)
    }

    @Test
    fun fromDetail_headersSkippedAndOriginalTextFallback() {
        val recipe = TandoorRecipeMapper.fromDetailJson(
            """
            {
              "id": 9,
              "name": "Bread",
              "steps": [{"ingredients": [
                {"is_header": true, "food": {"name": "Dough"}},
                {"no_amount": true, "food": null, "original_text": "salt to taste"},
                {"amount": 0.5, "unit": {"name": "kg"}, "food": {"name": "flour"}}
              ]}]
            }
            """.trimIndent(), host,
        )!!

        assertEquals(listOf("salt to taste", "flour"), recipe.ingredients.map { it.name })
        assertNull(recipe.ingredients[0].amountText)
        assertEquals("0.5", recipe.ingredients[1].amountText)
        assertEquals("kg", recipe.ingredients[1].unitText)
    }

    @Test
    fun fromDetail_missingIdOrNameReturnsNull() {
        assertNull(TandoorRecipeMapper.fromDetailJson("""{"name":"No Id"}""", host))
        assertNull(TandoorRecipeMapper.fromDetailJson("""{"id":0,"name":"Zero"}""", host))
        assertNull(TandoorRecipeMapper.fromDetailJson("""{"id":3,"name":"  "}""", host))
    }

    @Test
    fun recipeIdForId_isStableAndHostScoped() {
        assertEquals(TandoorRecipeMapper.recipeIdForId(42, host), TandoorRecipeMapper.recipeIdForId(42, host))
        assertFalse(TandoorRecipeMapper.recipeIdForId(42, host) == TandoorRecipeMapper.recipeIdForId(43, host))
        // The same numeric id on a second instance must not replace the first.
        assertFalse(
            TandoorRecipeMapper.recipeIdForId(42, host) ==
                TandoorRecipeMapper.recipeIdForId(42, "https://other.example"),
        )
        assertEquals("tandoor:other.example:42", TandoorRecipeMapper.sourceForId(42, "https://other.example"))
        assertFalse(
            TandoorRecipeMapper.recipeIdForId(42, host) ==
                TandoorRecipeMapper.recipeIdForId(42, "https://tandoor.example:8443"),
        )
    }

    @Test
    fun instanceKey_normalizesSpellingOfTheSameInstance() {
        assertEquals("tandoor.example", TandoorRecipeMapper.instanceKey("tandoor.example"))
        assertEquals("tandoor.example", TandoorRecipeMapper.instanceKey("https://Tandoor.Example/"))
        assertEquals("tandoor.example", TandoorRecipeMapper.instanceKey("https://tandoor.example:443/"))
        assertEquals("192.168.1.10:8000", TandoorRecipeMapper.instanceKey("http://192.168.1.10:8000/"))
        assertEquals("example.com/tandoor", TandoorRecipeMapper.instanceKey("https://example.com/tandoor/"))
    }

    @Test
    fun parseSummaryList_readsResultsSortedAndSkipsInvalid() {
        val list = TandoorRecipeMapper.parseSummaryList(
            """
            {"count":3,"results":[{"id":2,"name":"Bowl"},{"id":1,"name":"apple"},{"id":0,"name":"skip"},{"name":"no id"}]}
            """.trimIndent(),
        )
        assertEquals(listOf(1 to "apple", 2 to "Bowl"), list.map { it.id to it.name })
        assertEquals(3, TandoorRecipeMapper.pageTotalCount("""{"count":3,"results":[]}"""))
        assertNull(TandoorRecipeMapper.pageTotalCount("""{"results":[]}"""))
    }

    @Test
    fun parseIngredient_prefersFoodOverOriginalText() {
        val ingredient = TandoorRecipeMapper.parseIngredient(
            JSONObject("""{"amount":2,"unit":{"name":"g"},"food":{"name":"rice"},"original_text":"2 g rice, cooked"}"""),
        )!!
        assertEquals("rice", ingredient.name)
        assertEquals("2", ingredient.amountText)
        assertEquals("g", ingredient.unitText)
    }
}
