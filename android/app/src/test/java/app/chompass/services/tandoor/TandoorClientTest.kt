package app.chompass.services.tandoor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TandoorClientTest {
    @Test
    fun listUrl_paginatesWithTrailingSlash() {
        val url = TandoorClient.listUrl("tandoor.home.arpa", page = 2)
        assertTrue(url.startsWith("https://tandoor.home.arpa/api/recipe/?"))
        assertTrue(url.contains("page=2"))
        assertTrue(url.contains("page_size=100"))
    }

    @Test
    fun detailUrl_usesIdPathWithTrailingSlash() {
        assertEquals(
            "https://tandoor.example/api/recipe/42/",
            TandoorClient.detailUrl("https://tandoor.example/", 42),
        )
    }

    @Test
    fun listUrl_keepsExplicitHttp() {
        val url = TandoorClient.listUrl("http://192.168.1.10:8000")
        assertTrue(url.startsWith("http://192.168.1.10:8000/api/recipe/?"))
    }

    @Test
    fun authHeader_sendsBearerAndStripsPastedScheme() {
        assertEquals("Bearer abc", TandoorClient.authHeader("abc"))
        assertEquals("Bearer abc", TandoorClient.authHeader("Bearer abc"))
        assertEquals("Bearer abc", TandoorClient.authHeader("bearer abc"))
        assertEquals("Bearer abc", TandoorClient.authHeader("Token abc"))
    }

    @Test
    fun mealPlanListUrl_filtersByDateRangeWithTrailingSlash() {
        val url = TandoorClient.mealPlanListUrl(
            "https://tandoor.example/",
            java.time.LocalDate.of(2026, 1, 5),
            page = 2,
        )
        assertEquals(
            "https://tandoor.example/api/meal-plan/?from_date=2026-01-05&page=2&page_size=100",
            url,
        )
    }

}
