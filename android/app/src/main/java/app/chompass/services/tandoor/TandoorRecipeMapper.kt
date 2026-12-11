package app.chompass.services.tandoor

import android.util.Log
import app.chompass.models.MealType
import app.chompass.models.Recipe
import app.chompass.models.RecipeIngredient
import app.chompass.services.ai.AiHttp
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Tandoor REST recipe JSON -> Chompass [Recipe]. Pure; no network.
 *
 * Ingredients live under `steps[].ingredients[]` and keep zero macros, as
 * with Mealie imports: the food name is split from its amount/unit when
 * Tandoor sends structured parts, otherwise the original text is kept
 * whole. Recipe-level nutrition is copied only when Tandoor sends a
 * positive number for that field, as sent. Tandoor sends an all-zero
 * nutrition object for recipes without values, and copying those zeroes
 * would shadow ingredient sums after a later edit, so an all-zero object
 * stays null. The source stamp carries the normalized instance host, so
 * the same numeric Tandoor id on a second instance does not replace the
 * first instance recipe on reimport.
 */
object TandoorRecipeMapper {
    private const val TAG = "TandoorRecipes"

    fun recipeIdForId(id: Int, baseUrl: String): UUID =
        UUID.nameUUIDFromBytes(sourceForId(id, baseUrl).toByteArray(StandardCharsets.UTF_8))

    fun sourceForId(id: Int, baseUrl: String): String =
        "${Recipe.TANDOOR_SOURCE_PREFIX}${instanceKey(baseUrl)}:$id"

    /**
     * Instance part of the source stamp: lowercased host with a non-default
     * port and any subpath, no scheme and no trailing slash. The same
     * instance spelled with or without scheme, case, or a default port
     * maps to one key, so reimport stays stable.
     */
    fun instanceKey(baseUrl: String): String {
        val normalized = AiHttp.normalizeCustomBaseUrl(baseUrl).trimEnd('/')
        if (normalized.isEmpty()) return ""
        val uri = runCatching { URI(normalized) }.getOrNull()
        val host = uri?.host?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: return normalized.substringAfter("://", normalized).trimEnd('/').lowercase()
        val isDefaultPort = (uri.scheme.equals("https", ignoreCase = true) && uri.port == 443) ||
            (uri.scheme.equals("http", ignoreCase = true) && uri.port == 80)
        val port = if (uri.port > 0 && !isDefaultPort) ":${uri.port}" else ""
        val path = uri.path?.trimEnd('/').orEmpty()
        return "$host$port$path"
    }

    fun fromDetailJson(body: String, baseUrl: String): Recipe? {
        val obj = runCatching { JSONObject(body) }
            .onFailure { e ->
                Log.w(TAG, "Undecodable recipe detail body '${body.take(120)}' — treating as missing", e)
            }
            .getOrNull() ?: return null
        return fromDetail(obj, baseUrl)
    }

    fun fromDetail(obj: JSONObject, baseUrl: String): Recipe? {
        val id = obj.intOrNull("id")?.takeIf { it > 0 } ?: return null
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return null
        val ingredients = parseIngredients(obj.optJSONArray("steps"))
        val nutrition = obj.optJSONObject("nutrition")
        val calories = nutrition.positiveNumber("calories")
        val protein = nutrition.positiveNumber("proteins")
        val carbs = nutrition.positiveNumber("carbohydrates")
        val fat = nutrition.positiveNumber("fats")
        val hasNutrition = listOf(calories, protein, carbs, fat).any { it != null }
        return Recipe(
            id = recipeIdForId(id, baseUrl),
            name = name,
            mealType = MealType.OTHER.id,
            ingredients = ingredients,
            source = sourceForId(id, baseUrl),
            nutritionCalories = if (hasNutrition) calories?.toInt() else null,
            nutritionProtein = if (hasNutrition) protein else null,
            nutritionCarbs = if (hasNutrition) carbs else null,
            nutritionFat = if (hasNutrition) fat else null,
            servingsPerRecipe = obj.positiveNumber("servings"),
        )
    }

    fun parseSummaryList(body: String): List<TandoorRecipeSummary> {
        val items: JSONArray = when {
            body.trimStart().startsWith("[") ->
                runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
            else -> {
                val root = runCatching { JSONObject(body) }
                    .onFailure { e ->
                        Log.w(TAG, "Undecodable recipe list body '${body.take(120)}' — returning no recipes", e)
                    }
                    .getOrNull() ?: return emptyList()
                root.optJSONArray("results") ?: return emptyList()
            }
        }
        val out = ArrayList<TandoorRecipeSummary>(items.length())
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val id = obj.intOrNull("id")?.takeIf { it > 0 } ?: continue
            val name = obj.str("name")?.trim().orEmpty()
            if (name.isEmpty()) continue
            out += TandoorRecipeSummary(id = id, name = name)
        }
        return out.sortedBy { it.name.lowercase() }
    }

    /** Total count from a DRF paginated list body, or null when absent. */
    internal fun pageTotalCount(body: String): Int? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!root.has("count") || root.isNull("count")) return null
        return root.optInt("count").takeIf { it >= 0 }
    }

    private fun parseIngredients(steps: JSONArray?): List<RecipeIngredient> {
        if (steps == null) return emptyList()
        val out = ArrayList<RecipeIngredient>()
        for (s in 0 until steps.length()) {
            val step = steps.optJSONObject(s) ?: continue
            val arr = step.optJSONArray("ingredients") ?: continue
            for (i in 0 until arr.length()) {
                val el = arr.optJSONObject(i) ?: continue
                if (el.optBoolean("is_header", false)) continue
                val parsed = parseIngredient(el) ?: continue
                out += parsed
            }
        }
        return out
    }

    internal fun parseIngredient(obj: JSONObject): RecipeIngredient? {
        val foodName = obj.optJSONObject("food")?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        val originalText = obj.str("original_text", "originalText")?.trim()?.takeIf { it.isNotEmpty() }
        if (foodName == null && originalText == null) return null
        if (foodName == null) return importedIngredient(originalText!!)
        val note = obj.str("note")?.trim()?.takeIf { it.isNotEmpty() }
        val name = foodName + note?.let { " ($it)" }.orEmpty()
        val amount = obj.optDouble("amount", Double.NaN).takeIf { !it.isNaN() && it != 0.0 && !obj.optBoolean("no_amount", false) }
        val unit = obj.optJSONObject("unit")?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
        return importedIngredient(
            name = name,
            amountText = amount?.let { formatQuantity(it) },
            unitText = unit,
        )
    }

    private fun importedIngredient(
        name: String,
        amountText: String? = null,
        unitText: String? = null,
    ): RecipeIngredient = RecipeIngredient(
        name = name,
        amountText = amountText,
        unitText = unitText,
        baseCalories = 0,
        baseProtein = 0.0,
        baseCarbs = 0.0,
        baseFat = 0.0,
    )

    private fun formatQuantity(value: Double): String {
        val asInt = value.toInt()
        return if (value == asInt.toDouble()) asInt.toString() else value.toString()
    }

    private fun JSONObject?.positiveNumber(vararg keys: String): Double? {
        if (this == null) return null
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val value = opt(key)
            val parsed = when (value) {
                is Number -> value.toDouble().takeIf { it.isFinite() }
                is String -> parseNutritionNumber(value)
                else -> null
            }
            if (parsed != null) return parsed.takeIf { it > 0.0 }
        }
        return null
    }

    private fun JSONObject.intOrNull(vararg keys: String): Int? {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val value = opt(key)
            return when (value) {
                is Number -> value.toInt()
                is String -> value.trim().toIntOrNull()
                else -> null
            }
        }
        return null
    }

    private fun JSONObject.str(vararg keys: String): String? {
        for (key in keys) {
            if (!has(key) || isNull(key)) continue
            val value = optString(key).trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return null
    }

    internal fun parseNutritionNumber(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val match = NUTRITION_NUMBER.find(raw.trim()) ?: return null
        return match.value.replace(',', '.').toDoubleOrNull()
    }

    private val NUTRITION_NUMBER = Regex("""-?\d+(?:[.,]\d+)?""")
}

data class TandoorRecipeSummary(
    val id: Int,
    val name: String,
)
