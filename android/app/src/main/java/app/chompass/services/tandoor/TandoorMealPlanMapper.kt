package app.chompass.services.tandoor

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * Tandoor REST meal-plan JSON -> [TandoorMealPlan]. Pure; no network.
 *
 * Shape confirmed against Tandoor 2.7.6 source (`cookbook/serializer.py`
 * MealPlanSerializer, `cookbook/models.py` MealPlan, routes in
 * `cookbook/urls.py`): GET `api/meal-plan/` returns a paginated list whose
 * rows carry `id`, `title` (blank when unset), `recipe` (nested overview
 * with `id`/`name`, or null), `recipe_name`, `note`,
 * `from_date`, `to_date` (datetimes), and `meal_type` (nested object with
 * `id`, `name`, `order`, `time`, `color`) plus `meal_type_name`. The label
 * semantics mirror Tandoor's `MealPlan.get_label`: title first, then the
 * recipe name. A plan with neither recipe nor title may carry its text in
 * `note`, so that is the last label fallback. Rows with no label at all
 * cannot become a Chompass entry and are skipped, as are rows without a
 * positive id or a decidable `from_date`.
 */
object TandoorMealPlanMapper {
    private const val TAG = "TandoorMealPlans"

    /**
     * Deterministic diary-entry id for one plan on one date, so re-import
     * finds the row already created instead of doubling it. Same
     * name-based UUID scheme as recipe import ids, scoped to the instance
     * host so two Tandoor instances never collide.
     */
    fun entryIdFor(planId: Int, date: LocalDate, baseUrl: String): UUID =
        UUID.nameUUIDFromBytes(entrySourceFor(planId, date, baseUrl).toByteArray(StandardCharsets.UTF_8))

    fun entrySourceFor(planId: Int, date: LocalDate, baseUrl: String): String =
        "tandoor:${TandoorRecipeMapper.instanceKey(baseUrl)}:meal-plan:$planId:$date"

    fun parseList(body: String): List<TandoorMealPlan> {
        val items: JSONArray = when {
            body.trimStart().startsWith("[") ->
                runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
            else -> {
                val root = runCatching { JSONObject(body) }
                    .onFailure { e ->
                        Log.w(TAG, "Undecodable meal plan list body '${body.take(120)}' — returning no plans", e)
                    }
                    .getOrNull() ?: return emptyList()
                root.optJSONArray("results") ?: return emptyList()
            }
        }
        val out = ArrayList<TandoorMealPlan>(items.length())
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            out += parsePlan(obj) ?: continue
        }
        return out
    }

    /** Row count in a list body before invalid rows are skipped. */
    fun rawListCount(body: String): Int {
        val items: JSONArray = when {
            body.trimStart().startsWith("[") ->
                runCatching { JSONArray(body) }.getOrNull() ?: return 0
            else -> {
                val root = runCatching { JSONObject(body) }.getOrNull() ?: return 0
                root.optJSONArray("results") ?: return 0
            }
        }
        return items.length()
    }

    fun parsePlan(obj: JSONObject): TandoorMealPlan? {
        val id = obj.intOrNull("id")?.takeIf { it > 0 } ?: return null
        val from = parseDateTime(obj.str("from_date")) ?: return null
        val to = parseDateTime(obj.str("to_date"))
        val recipeObj = obj.optJSONObject("recipe")
        val recipeId = recipeObj?.intOrNull("id")?.takeIf { it > 0 }
            ?: obj.intOrNull("recipe")?.takeIf { it > 0 }
        val recipeName = recipeObj?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: obj.str("recipe_name")?.trim()?.takeIf { it.isNotEmpty() }
        val title = obj.str("title")?.trim().orEmpty()
        val note = obj.str("note")?.trim().orEmpty()
        val label = title.ifEmpty { recipeName.orEmpty() }.ifEmpty { note.lineSequence().firstOrNull()?.trim().orEmpty() }
        if (label.isEmpty()) return null
        val mealTypeObj = obj.optJSONObject("meal_type")
        val mealTypeName = mealTypeObj?.str("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: obj.str("meal_type_name")?.trim()?.takeIf { it.isNotEmpty() }
        return TandoorMealPlan(
            id = id,
            title = title,
            label = label,
            recipeId = recipeId,
            recipeName = recipeName,
            note = note,
            fromDate = from.first,
            fromTime = from.second,
            toDate = to?.first,
            mealTypeName = mealTypeName.orEmpty(),
            mealTypeTime = parseTime(mealTypeObj?.str("time")),
        )
    }

    /**
     * Written calendar date and clock time of a Tandoor datetime string.
     * The instance stores datetimes, and the date a plan was written for
     * is the date in the string, so no zone conversion is applied here:
     * re-zoning could move a plan to the neighbouring day.
     */
    internal fun parseDateTime(raw: String?): Pair<LocalDate, LocalTime?>? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val date = runCatching { LocalDate.parse(text.take(10)) }.getOrNull() ?: return null
        val time = if (text.length > 10) parseTime(text.substring(11)) else null
        return date to time
    }

    internal fun parseTime(raw: String?): LocalTime? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Clock part ends at a zone designator, so cut at 'Z' or a '+' offset sign.
        val candidate = text.takeWhile { it.isDigit() || it == ':' || it == '.' }
        return runCatching { LocalTime.parse(candidate) }.getOrNull()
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
}

data class TandoorMealPlan(
    val id: Int,
    val title: String,
    /** Display label: title, else recipe name, else first line of note. */
    val label: String,
    val recipeId: Int?,
    val recipeName: String?,
    val note: String,
    val fromDate: LocalDate,
    val fromTime: LocalTime?,
    val toDate: LocalDate?,
    val mealTypeName: String,
    val mealTypeTime: LocalTime?,
) {
    /**
     * Every date the plan covers, clamped to [range] when given. A plan
     * whose span runs past the imported range only lands inside it, and a
     * missing or earlier `to_date` covers just the `from_date`.
     */
    fun datesIn(range: ClosedRange<LocalDate>? = null): List<LocalDate> {
        val end = toDate?.takeIf { !it.isBefore(fromDate) } ?: fromDate
        val start = if (range != null && fromDate.isBefore(range.start)) range.start else fromDate
        val last = if (range != null && end.isAfter(range.endInclusive)) range.endInclusive else end
        if (last.isBefore(start)) return emptyList()
        val out = ArrayList<LocalDate>()
        var day = start
        while (!day.isAfter(last)) {
            out += day
            day = day.plusDays(1)
        }
        return out
    }
}
