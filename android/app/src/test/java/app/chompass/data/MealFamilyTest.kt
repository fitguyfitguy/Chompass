package app.chompass.data

import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.MealChange
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MealFamilyTest {
    private fun row(name: String, kcal: Int = 100, grams: Double = 50.0) =
        FoodConstituent(name = name, calories = kcal, protein = 1.0, carbs = 1.0, fat = 1.0, servingSizeGrams = grams)

    private fun meal(name: String, vararg rows: FoodConstituent, day: Int = 1, variantOf: String? = null, planned: Boolean = false) =
        FoodEntry(
            name = name, calories = rows.sumOf { it.calories }, protein = 1.0, carbs = 1.0, fat = 1.0,
            source = FoodSource.MANUAL, constituents = rows.toList(), variantOf = variantOf, planned = planned,
            timestamp = Instant.parse("2026-12-01T08:00:00Z").plusSeconds(86_400L * day),
        )

    private fun together(a: FoodEntry, b: FoodEntry): Boolean {
        val f = mealFamilies(listOf(a, b))
        return f.idOf(a.favoriteKey) == f.idOf(b.favoriteKey)
    }

    // -- grouping

    @Test
    fun `an explicit link groups whatever the names are`() {
        assertEquals(true, together(meal("Porridge"), meal("Monday breakfast", variantOf = "porridge")))
    }

    @Test
    fun `the same name before a connector groups`() {
        assertEquals(true, together(meal("Porridge"), meal("Porridge with berries")))
        assertEquals(true, together(meal("Porridge mit Beeren"), meal("porridge mit Banane")))
        assertEquals(true, together(meal("Porridge ohne Zucker"), meal("Porridge")))
        assertEquals(true, together(meal("Porridge (2)"), meal("Porridge")))
    }

    @Test
    fun `the same name does not group when the breakdowns mostly differ`() {
        assertEquals(
            false,
            together(
                meal("Salad with tuna", row("Tuna", 300), row("Lettuce", 20)),
                meal("Salad with pasta", row("Pasta", 400), row("Lettuce", 20)),
            ),
        )
    }

    @Test
    fun `different foods stay apart`() {
        assertEquals(false, together(meal("Rice"), meal("Rice pudding")))
        assertEquals(false, together(meal("Apple"), meal("Apple pie")))
        assertEquals(false, together(meal("Bread with cheese"), meal("Toast with cheese")))
    }

    @Test
    fun `older AI names group on a shared dish word and mostly the same ingredients`() {
        val oats = row("Oats", 200)
        val milk = row("Milk", 120)
        assertEquals(
            true,
            together(
                meal("Creamy berry porridge", oats, milk, row("Berries", 40)),
                meal("Banana porridge", oats, milk, row("Banana", 90)),
            ),
        )
        // The word they share is an ingredient, not a dish.
        val chicken = row("Chicken", 300)
        val rice = row("Rice", 250)
        assertEquals(false, together(meal("Chicken curry", chicken, rice), meal("Chicken bowl", chicken, rice)))
        // One shared ingredient is not enough.
        assertEquals(false, together(meal("Berry porridge", oats), meal("Nut porridge", oats)))
    }

    // -- topping suggestions

    @Test
    fun `toppings come from the family, by count then recency, at the last amount`() {
        val oats = row("Oats", 200)
        val history = listOf(
            meal("Porridge with banana", oats, row("Banana", 90, 100.0), day = 1),
            meal("Porridge with banana", oats, row("Banana", 108, 120.0), day = 4),
            meal("Porridge with nuts", oats, row("Nuts", 150), day = 3),
            meal("Porridge with apple", oats, row("Apple", 60), day = 2),
            meal("Pizza", row("Cheese", 300), day = 5),
        )
        val source = meal("Porridge with berries", oats, row("Berries", 40), day = 6)
        val all = toppingSuggestions(history + source, mealFamilies(history + source), source)
        val offered = all.notIn(source.constituents)
        assertEquals(listOf("Banana", "Nuts", "Apple"), offered.map { it.row.name })
        assertEquals(120.0, offered.first().row.servingSizeGrams, 0.0)
        // Once removed, a row of the meal itself is offered again.
        assertEquals(true, all.notIn(listOf(oats)).any { it.row.name == "Berries" })
    }

    @Test
    fun `plans are not topping history`() {
        val oats = row("Oats", 200)
        val source = meal("Porridge", oats)
        val plan = meal("Porridge with banana", oats, row("Banana"), planned = true)
        assertEquals(emptyList<ToppingSuggestion>(), toppingSuggestions(listOf(plan), mealFamilies(listOf(source, plan)), source).notIn(source.constituents))
    }

    // -- names

    @Test
    fun splitMealName_coversLocalizedPatterns() {
        for (name in listOf("Porridge con Banana", "Porridge avec Banana", "Porridge + Banana", "Porridge met Banana")) {
            assertEquals(name, "Porridge" to "Banana", splitMealName(name))
        }
        assertEquals("Porridge", splitMealName("Porridge (bez: Banana)").first)
        assertEquals("Porridge", splitMealName("Porridge (Banana hariç)").first)
        assertEquals("C+ Drink" to null, splitMealName("C+ Drink"))
    }

    @Test
    fun splitMealName_coversThePatternsOfEveryLanguagePack() {
        val packs = java.io.File("src/main/res").listFiles { dir -> dir.resolve("strings.xml").exists() }!!
        assertTrue("found ${packs.size} packs", packs.size >= 17)
        for (pack in packs) {
            val xml = pack.resolve("strings.xml").readText()
            for (key in listOf("change_meal_name_with", "change_meal_name_without")) {
                val pattern = Regex("""<string name="$key">(.*?)</string>""").find(xml)?.groupValues?.get(1)
                assertNotNull("${pack.name} $key", pattern)
                assertEquals("${pack.name} $key", "Porridge", splitMealName(pattern!!.format("Porridge", "Red berries")).first)
            }
        }
    }

    private fun nameOf(change: MealChange) = changedMealName(change, "%s with %s"::format, "%s without %s"::format)

    @Test
    fun `the default name follows the toppings`() {
        val base = MealChange.of(meal("Porridge with berries", row("Oats"), row("Blueberries")))
        assertEquals("Porridge with berries", nameOf(base))
        assertEquals("Porridge with Banana", nameOf(base.remove(1).add(row("Banana"))))
        assertEquals("Porridge", nameOf(base.remove(1)))
        assertEquals("Porridge with berries, Banana", nameOf(base.add(row("Banana"))))
        val plain = MealChange.of(meal("Porridge", row("Oats"), row("Milk")))
        assertEquals("Porridge with Banana", nameOf(plain.add(row("Banana"))))
        assertEquals("Porridge without Milk", nameOf(plain.remove(1)))
    }

    @Test
    fun `a changed mix never takes the name of the original or of another food`() {
        val source = meal("Porridge", row("Oats"))
        val change = MealChange.of(source).add(row("Banana"))
        assertEquals("Porridge (2)", freeVariantName("Porridge", change, mapOf("porridge" to source)))
        val other = meal("Porridge with Banana", row("Tofu"))
        assertEquals("Porridge with Banana (2)", freeVariantName("Porridge with Banana", change, mapOf(other.favoriteKey to other)))
        assertEquals("Porridge", freeVariantName("Porridge", MealChange.of(source), mapOf("porridge" to source)))
    }

    @Test
    fun `the same variant again keeps its name`() {
        val source = meal("Porridge", row("Oats"))
        val again = meal("Porridge with Banana", row("oats", 150), row("Banana", 70))
        val change = MealChange.of(source).add(row("Banana"))
        assertEquals("Porridge with Banana", freeVariantName("Porridge with Banana", change, mapOf(again.favoriteKey to again)))
    }

    @Test
    fun `logging a change leaves the saved template of the original alone`() {
        val source = meal("Porridge", row("Oats", 200))
        val change = MealChange.of(source).add(row("Banana", 90))
        val name = freeVariantName("Porridge", change, mapOf(source.favoriteKey to source))
        val logged = change.toEntry(name)
        val index = buildSavedFoodIndex(listOf(source, logged), emptyList())
        assertNotEquals(source.favoriteKey, logged.favoriteKey)
        assertEquals(200, index.first { it.template.favoriteKey == "porridge" }.template.calories)
    }
}
