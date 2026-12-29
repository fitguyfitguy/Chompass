package app.chompass.data

import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.MealChange
import app.chompass.models.hasNutrition
import app.chompass.models.ingredientKey
import java.time.Instant

/**
 * Words that introduce toppings, in the app's languages. Must cover the
 * change_meal_name_* patterns. "+" serves languages that would inflect the
 * topping after a preposition. Web twin: CONNECTORS in meal-variants.js.
 */
private val WITH_WORDS = setOf("with", "w/", "mit", "avec", "con", "com", "met", "cu", "z", "с", "مع", "+")
private val WITHOUT_WORDS =
    setOf("without", "ohne", "sans", "sin", "senza", "sem", "zonder", "fără", "без", "bez", "(bez:", "(без:", "(बिना:", "بدون")

/** "Without" behind the food, "Porridge (berries hariç)", or in full-width brackets without spaces. */
private val WITHOUT_SUFFIX =
    Regex("""\s+\([^()]*\s(?:hariç|olmadan|제외)\)$|\s*（(?:[^（）]*なし|不含[^（）]*)）$""")
private val COPY_SUFFIX = Regex("""\s+\(\d+\)$""")

/** "Porridge with berries (2)" -> "Porridge" and "berries". No connector: the name and null. */
internal fun splitMealName(name: String): Pair<String, String?> {
    val words = name.trim().replace(COPY_SUFFIX, "").replace(WITHOUT_SUFFIX, "").split(Regex("\\s+")).filter { it.isNotEmpty() }
    val at = words.withIndex().firstOrNull { (i, word) ->
        i in 1 until words.lastIndex && word.lowercase().let { it in WITH_WORDS || it in WITHOUT_WORDS }
    }?.index ?: return words.joinToString(" ") to null
    return words.take(at).joinToString(" ") to words.drop(at + 1).joinToString(" ")
}

/** Which foods are variants of one meal. Keys are [FoodEntry.favoriteKey]. */
internal class MealFamilies(private val roots: Map<String, String> = emptyMap()) {
    fun idOf(key: String): String = roots[key] ?: key
}

private class FamilyFood(entry: FoodEntry) {
    val key = entry.favoriteKey
    val stem = ingredientKey(splitMealName(entry.name).first)
    val rows: Map<String, Int> = entry.constituents.filter { it.name.isNotBlank() }
        .groupBy { ingredientKey(it.name) }.mapValues { (_, same) -> same.sumOf { it.calories } }
    private val rowWords = rows.keys.flatMap { it.split(' ') }.toSet()

    /** Name words that are not ingredients: "porridge", but not the "chicken" of a chicken curry. */
    val dishWords = ingredientKey(entry.name.replace(COPY_SUFFIX, "")).split(' ')
        .filter { it.length >= 4 && it !in rowWords && it !in WITH_WORDS && it !in WITHOUT_WORDS }.toSet()

    /** Smaller of the two calorie shares that the shared ingredients make up. */
    fun sharedCalories(other: FamilyFood): Double {
        val shared = rows.keys.intersect(other.rows.keys)
        fun share(of: Map<String, Int>): Double {
            val all = of.values.sum()
            return if (all > 0) shared.sumOf { of.getValue(it) } / all.toDouble() else shared.size / of.size.toDouble()
        }
        return minOf(share(rows), share(other.rows))
    }
}

/**
 * Groups variants of one meal. Conservative, because a wrong merge hides a food:
 *
 *  1. an explicit [FoodEntry.variantOf] link ([links]) always groups;
 *  2. the same name before a connector ("Porridge", "Porridge with berries"),
 *     unless both breakdowns are known and mostly differ;
 *  3. a shared dish word plus at least two shared ingredients that make up most
 *     of the calories of both.
 *
 * [templates] holds one entry per [FoodEntry.favoriteKey].
 */
internal fun mealFamilies(
    templates: List<FoodEntry>,
    links: Map<String, String> = templates.mapNotNull { t -> t.variantOf?.let { t.favoriteKey to it } }.toMap(),
): MealFamilies {
    val parent = HashMap<String, String>()
    fun find(key: String): String {
        var root = key
        while (true) root = parent[root]?.takeIf { it != root } ?: break
        if (root != key) parent[key] = root
        return root
    }
    fun union(a: String, b: String) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[rb] = ra
    }
    links.forEach { (key, base) -> if (key.isNotEmpty() && base.isNotEmpty()) union(base, key) }

    val foods = templates.filter { it.favoriteKey.isNotEmpty() }.map(::FamilyFood)
    foods.filter { it.stem.length >= 3 }.groupBy { it.stem }.values.forEach { same ->
        // Compare with one representative, so near-matches cannot chain. The
        // plain meal is the best one when it exists.
        val head = same.firstOrNull { ingredientKey(it.key) == it.stem } ?: same.first()
        same.forEach { food ->
            val unknown = food.rows.isEmpty() || head.rows.isEmpty()
            if (food !== head && (unknown || food.sharedCalories(head) >= SAME_NAME_SHARE)) union(head.key, food.key)
        }
    }
    val headsByWord = HashMap<String, MutableList<FamilyFood>>()
    for (food in foods) {
        if (food.rows.size < 2) continue
        for (word in food.dishWords) {
            val heads = headsByWord.getOrPut(word) { mutableListOf() }
            val head = heads.firstOrNull {
                it.rows.keys.count { row -> row in food.rows } >= 2 && it.sharedCalories(food) >= SAME_MIX_SHARE
            }
            if (head == null) heads += food else union(head.key, food.key)
        }
    }
    return MealFamilies((parent.keys + parent.values).associateWith(::find))
}

private const val SAME_NAME_SHARE = 0.5
private const val SAME_MIX_SHARE = 0.75

/** An ingredient from an earlier variant, at its last-used amount. */
internal data class ToppingSuggestion(val row: FoodConstituent, val count: Int, val lastUsed: Instant)

/**
 * Ingredients seen in earlier entries of [source]'s family, most used first,
 * then most recent. Rows without nutrition and the family's own meals are left
 * out: neither is a topping.
 */
internal fun toppingSuggestions(
    entries: List<FoodEntry>,
    families: MealFamilies,
    source: FoodEntry,
): List<ToppingSuggestion> {
    val family = families.idOf(source.favoriteKey)
    val members = entries.filter { !it.planned && families.idOf(it.favoriteKey) == family }
    val mealNames = (members + source).flatMap { listOf(ingredientKey(it.name), ingredientKey(splitMealName(it.name).first)) }.toSet()
    val found = LinkedHashMap<String, ToppingSuggestion>()
    for (entry in members.sortedByDescending { it.timestamp }) {
        entry.constituents.filter { it.hasNutrition() }.distinctBy { ingredientKey(it.name) }.forEach { row ->
            val key = ingredientKey(row.name)
            if (key.isEmpty() || key in mealNames) return@forEach
            // Newest first: the first row seen is the last-used amount.
            val known = found[key]
            found[key] = known?.copy(count = known.count + 1) ?: ToppingSuggestion(row, 1, entry.timestamp)
        }
    }
    return found.values.sortedWith(compareByDescending<ToppingSuggestion> { it.count }.thenByDescending { it.lastUsed })
}

/** The suggestions still worth offering for the current [rows]. */
internal fun List<ToppingSuggestion>.notIn(rows: List<FoodConstituent>, limit: Int = 8): List<ToppingSuggestion> {
    val used = rows.map { ingredientKey(it.name) }.toSet()
    return filter { ingredientKey(it.row.name) !in used }.take(limit)
}

private fun namesOverlap(a: String, b: String): Boolean =
    ingredientKey(a).split(' ').any { x ->
        ingredientKey(b).split(' ').any { y ->
            x == y || minOf(x.length, y.length) >= 4 &&
                (x in y || y in x || x.commonPrefixWith(y).length >= maxOf(4, minOf(x.length, y.length) - 1))
        }
    }

/**
 * Default name of a changed meal: the base name plus its toppings. A topping
 * that is gone leaves the name as well ("Porridge with berries" minus berries
 * plus banana is "Porridge with Banana"). [with] and [without] are localized.
 */
internal fun changedMealName(
    change: MealChange,
    with: (String, String) -> String,
    without: (String, String) -> String,
): String {
    val name = change.source.name.trim()
    if (!change.changed) return name
    val before = change.originals.map { ingredientKey(it.name) }.toSet()
    val after = change.rows.map { ingredientKey(it.base.name) }.toSet()
    val added = change.rows.map { it.base.name.trim() }.filter { ingredientKey(it) !in before }
    val removed = change.originals.map { it.name.trim() }.filter { ingredientKey(it) !in after }
    val (stem, toppings) = splitMealName(name)
    val outdated = toppings != null && removed.any { namesOverlap(it, toppings) }
    val base = if (outdated) stem else name.replace(COPY_SUFFIX, "")
    val kept = if (outdated) {
        change.originals.map { it.name.trim() }.filter { ingredientKey(it) in after && namesOverlap(it, toppings.orEmpty()) }
    } else {
        emptyList()
    }
    val list = (kept + added).distinct().joinToString(", ")
    val hasConnector = !outdated && toppings != null
    return when {
        list.isNotEmpty() -> if (hasConnector) "$base, $list" else with(base, list)
        removed.isNotEmpty() && !outdated && !hasConnector -> without(base, removed.joinToString(", "))
        else -> base
    }
}

/**
 * [desired], or a numbered copy when that name belongs to another saved food.
 * Saved foods share an identity by name and the newest entry becomes the
 * template, so logging a changed mix under the original's name would replace
 * it. A name already used for the same ingredients is that variant again.
 */
internal fun freeVariantName(desired: String, change: MealChange, saved: Map<String, FoodEntry>): String {
    val name = desired.trim().ifEmpty { change.source.name.trim() }
    val originalKey = change.source.favoriteKey
    val mix = change.rows.map { ingredientKey(it.base.name) }.toSet()
    fun free(candidate: String): Boolean {
        val key = candidate.lowercase()
        if (key == originalKey) return !change.changed
        val other = saved[key] ?: return true
        val otherMix = other.constituents.map { ingredientKey(it.name) }.toSet()
        return otherMix.isNotEmpty() && otherMix == mix
    }
    if (free(name)) return name
    val stem = name.replace(COPY_SUFFIX, "")
    return generateSequence(2) { it + 1 }.map { "$stem ($it)" }.first(::free)
}
