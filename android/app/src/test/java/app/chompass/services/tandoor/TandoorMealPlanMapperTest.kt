package app.chompass.services.tandoor

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TandoorMealPlanMapperTest {
    private val host = "https://tandoor.example"

    @Test
    fun parseList_recipePlanUsesNestedOverviewAndMealType() {
        val plans = TandoorMealPlanMapper.parseList(
            """
            {
              "count": 1,
              "results": [{
                "id": 11,
                "title": "",
                "recipe": {"id": 42, "name": "Evening Salad"},
                "recipe_name": "Evening Salad",
                "note": "extra dressing",
                "from_date": "2026-01-05T19:00:00Z",
                "to_date": "2026-01-05T19:00:00Z",
                "meal_type": {"id": 3, "name": "Dinner", "order": 2, "time": "19:00:00", "color": "#aabbcc"},
                "meal_type_name": "Dinner"
              }]
            }
            """.trimIndent(),
        )

        val plan = plans.single()
        assertEquals(11, plan.id)
        assertEquals("Evening Salad", plan.label)
        assertEquals(42, plan.recipeId)
        assertEquals("Evening Salad", plan.recipeName)
        assertEquals("extra dressing", plan.note)
        assertEquals(LocalDate.of(2026, 1, 5), plan.fromDate)
        assertEquals(LocalTime.of(19, 0), plan.fromTime)
        assertEquals("Dinner", plan.mealTypeName)
        assertEquals(LocalTime.of(19, 0), plan.mealTypeTime)
        assertEquals(listOf(LocalDate.of(2026, 1, 5)), plan.datesIn())
    }

    @Test
    fun parseList_titleOnlyPlanKeepsTitleAsLabel() {
        val plan = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":12,"title":"Leftovers","recipe":null,"note":"from Sunday","from_date":"2026-01-06T12:00:00","to_date":"2026-01-06T12:00:00","meal_type":{"id":2,"name":"Lunch","time":null}}]}""",
        ).single()

        assertEquals("Leftovers", plan.label)
        assertNull(plan.recipeId)
        assertNull(plan.recipeName)
        assertEquals("from Sunday", plan.note)
        assertNull(plan.mealTypeTime)
    }

    @Test
    fun parseList_noteOnlyPlanUsesFirstNoteLineAsLabel() {
        val plan = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":13,"title":"","recipe":null,"note":"Takeaway night\norder by 6","from_date":"2026-01-07","meal_type_name":"Dinner"}]}""",
        ).single()

        assertEquals("Takeaway night", plan.label)
        assertEquals(LocalDate.of(2026, 1, 7), plan.fromDate)
        assertNull(plan.fromTime)
        assertEquals("Dinner", plan.mealTypeName)
    }

    @Test
    fun parseList_toleratesRecipeNameAndMealTypeNameFallbacks() {
        val plan = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":14,"title":"","recipe":{"id":7},"recipe_name":"Soup","from_date":"2026-01-08T18:30:00+09:00","meal_type":5,"meal_type_name":"Soep"}]}""",
        ).single()

        assertEquals(7, plan.recipeId)
        assertEquals("Soup", plan.recipeName)
        assertEquals("Soup", plan.label)
        assertEquals("Soep", plan.mealTypeName)
        assertEquals(LocalDate.of(2026, 1, 8), plan.fromDate)
        assertEquals(LocalTime.of(18, 30), plan.fromTime)
    }

    @Test
    fun parseList_skipsRowsWithoutIdDateOrLabel() {
        val plans = TandoorMealPlanMapper.parseList(
            """
            {"results":[
              {"title":"No Id","from_date":"2026-01-05","meal_type_name":"Dinner"},
              {"id":0,"title":"Zero","from_date":"2026-01-05","meal_type_name":"Dinner"},
              {"id":15,"title":"No Date","meal_type_name":"Dinner"},
              {"id":16,"title":"","recipe":null,"note":"","from_date":"2026-01-05","meal_type_name":"Dinner"},
              {"id":17,"title":"Kept","from_date":"2026-01-05","meal_type_name":"Dinner"}
            ]}
            """.trimIndent(),
        )

        assertEquals(listOf(17), plans.map { it.id })
    }

    @Test
    fun parseList_bareArrayAndUndecodableBodies() {
        val bare = TandoorMealPlanMapper.parseList(
            """[{"id":18,"title":"Bare","from_date":"2026-01-09","meal_type_name":"Lunch"}]""",
        )
        assertEquals(listOf("Bare"), bare.map { it.label })
        assertTrue(TandoorMealPlanMapper.parseList("not json").isEmpty())
        assertTrue(TandoorMealPlanMapper.parseList("""{"nope":[]}""").isEmpty())
    }

    @Test
    fun datesIn_expandsMultiDayAndClampsToRange() {
        val plan = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":19,"title":"Roast","from_date":"2026-01-05T12:00:00","to_date":"2026-01-08T12:00:00","meal_type_name":"Dinner"}]}""",
        ).single()

        assertEquals(
            (5..8).map { LocalDate.of(2026, 1, it) },
            plan.datesIn(),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 8)),
            plan.datesIn(LocalDate.of(2026, 1, 7)..LocalDate.of(2026, 1, 14)),
        )
        assertTrue(plan.datesIn(LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 7)).isEmpty())
    }

    @Test
    fun datesIn_missingOrEarlierToDateCoversFromDateOnly() {
        val missing = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":20,"title":"A","from_date":"2026-01-05","meal_type_name":"Lunch"}]}""",
        ).single()
        val earlier = TandoorMealPlanMapper.parseList(
            """{"results":[{"id":21,"title":"B","from_date":"2026-01-05","to_date":"2026-01-04","meal_type_name":"Lunch"}]}""",
        ).single()

        assertEquals(listOf(LocalDate.of(2026, 1, 5)), missing.datesIn())
        assertEquals(listOf(LocalDate.of(2026, 1, 5)), earlier.datesIn())
    }

    @Test
    fun entryIdFor_isStableHostScopedAndDateSpecific() {
        val monday = LocalDate.of(2026, 1, 5)
        val tuesday = LocalDate.of(2026, 1, 6)
        assertEquals(
            TandoorMealPlanMapper.entryIdFor(11, monday, host),
            TandoorMealPlanMapper.entryIdFor(11, monday, host),
        )
        assertFalse(
            TandoorMealPlanMapper.entryIdFor(11, monday, host) ==
                TandoorMealPlanMapper.entryIdFor(11, tuesday, host),
        )
        assertFalse(
            TandoorMealPlanMapper.entryIdFor(11, monday, host) ==
                TandoorMealPlanMapper.entryIdFor(11, monday, "https://other.example"),
        )
        assertFalse(
            TandoorMealPlanMapper.entryIdFor(11, monday, host) ==
                TandoorMealPlanMapper.entryIdFor(12, monday, host),
        )
        assertEquals(
            "tandoor:tandoor.example:meal-plan:11:2026-01-05",
            TandoorMealPlanMapper.entrySourceFor(11, monday, host),
        )
    }
}
