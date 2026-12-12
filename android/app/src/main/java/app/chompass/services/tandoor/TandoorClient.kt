package app.chompass.services.tandoor

import app.chompass.models.Recipe
import app.chompass.services.ai.AiHttp
import app.chompass.services.ai.FoodAnalysisService
import app.chompass.services.ai.LocalEndpointTrust
import app.chompass.services.ai.RetryPolicy
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Tandoor REST client. Bearer access token, user-CA trust, same cleartext
 * gate as Custom AI and Mealie. Redirects stay off: an unauthenticated
 * Tandoor request redirects to the HTML login page, and following it would
 * turn a bad token into a silent empty list instead of an error.
 */
object TandoorClient {
    private const val PAGE_SIZE = 100

    fun listUrl(baseUrl: String, page: Int = 1): String {
        val root = rootUrl(baseUrl)
        return root.toHttpUrl().newBuilder()
            .addPathSegment("api")
            .addPathSegment("recipe")
            .addPathSegment("")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("page_size", PAGE_SIZE.toString())
            .build()
            .toString()
    }

    fun detailUrl(baseUrl: String, id: Int): String {
        val root = rootUrl(baseUrl)
        return root.toHttpUrl().newBuilder()
            .addPathSegment("api")
            .addPathSegment("recipe")
            .addPathSegment(id.toString())
            .addPathSegment("")
            .build()
            .toString()
    }

    suspend fun listRecipes(
        baseUrl: String,
        token: String,
        allowInsecureHttp: Boolean,
        client: OkHttpClient = FoodAnalysisService.defaultClient,
    ): List<TandoorRecipeSummary> {
        val byId = LinkedHashMap<Int, TandoorRecipeSummary>()
        var page = 1
        var total: Int? = null
        while (true) {
            val body = get(listUrl(baseUrl, page), token, allowInsecureHttp, client)
            if (total == null) total = TandoorRecipeMapper.pageTotalCount(body)
            val summaries = TandoorRecipeMapper.parseSummaryList(body)
            if (summaries.isEmpty()) break
            var added = 0
            for (summary in summaries) {
                if (byId.put(summary.id, summary) == null) added++
            }
            if (added == 0) break
            if (total != null && byId.size >= total) break
            if (summaries.size < PAGE_SIZE) break
            page++
        }
        return byId.values.sortedBy { it.name.lowercase() }
    }

    // No to_date parameter on purpose: the server filters plans on their
    // own to_date, so sending the range end would drop a plan that starts
    // inside the range and ends after it. The caller filters the overlap.
    fun mealPlanListUrl(baseUrl: String, fromDate: LocalDate, page: Int = 1): String {
        val root = rootUrl(baseUrl)
        return root.toHttpUrl().newBuilder()
            .addPathSegment("api")
            .addPathSegment("meal-plan")
            .addPathSegment("")
            .addQueryParameter("from_date", fromDate.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("page_size", PAGE_SIZE.toString())
            .build()
            .toString()
    }

    suspend fun listMealPlans(
        baseUrl: String,
        token: String,
        allowInsecureHttp: Boolean,
        fromDate: LocalDate,
        toDate: LocalDate,
        client: OkHttpClient = FoodAnalysisService.defaultClient,
    ): List<TandoorMealPlan> {
        val range = fromDate..toDate
        val byId = LinkedHashMap<Int, TandoorMealPlan>()
        var page = 1
        var total: Int? = null
        var rawFetched = 0
        while (true) {
            val body = get(mealPlanListUrl(baseUrl, fromDate, page), token, allowInsecureHttp, client)
            if (total == null) total = TandoorRecipeMapper.pageTotalCount(body)
            val rawCount = TandoorMealPlanMapper.rawListCount(body)
            if (rawCount == 0) break
            rawFetched += rawCount
            val plans = TandoorMealPlanMapper.parseList(body)
            var added = 0
            for (plan in plans) {
                if (byId.put(plan.id, plan) == null) added++
            }
            if (added == 0) break
            if (total != null && rawFetched >= total) break
            if (rawCount < PAGE_SIZE) break
            page++
        }
        return byId.values
            .filter { it.datesIn(range).isNotEmpty() }
            .sortedWith(compareBy({ it.fromDate }, { it.mealTypeName.lowercase() }, { it.label.lowercase() }))
    }

    suspend fun getRecipe(
        baseUrl: String,
        token: String,
        id: Int,
        allowInsecureHttp: Boolean,
        client: OkHttpClient = FoodAnalysisService.defaultClient,
    ): Recipe? {
        val body = get(detailUrl(baseUrl, id), token, allowInsecureHttp, client)
        return TandoorRecipeMapper.fromDetailJson(body, baseUrl)
    }

    internal fun authHeader(token: String): String {
        val sanitized = AiHttp.sanitizeApiKey(token)
            ?: throw IllegalArgumentException("Tandoor token is blank")
        val bare = when {
            sanitized.startsWith("Bearer ", ignoreCase = true) -> sanitized.substring(7).trim()
            sanitized.startsWith("Token ", ignoreCase = true) -> sanitized.substring(6).trim()
            else -> sanitized
        }
        if (bare.isEmpty()) throw IllegalArgumentException("Tandoor token is blank")
        return "Bearer $bare"
    }

    private fun rootUrl(baseUrl: String): String =
        AiHttp.normalizeCustomBaseUrl(baseUrl).trimEnd('/')

    private suspend fun get(
        url: String,
        token: String,
        allowInsecureHttp: Boolean,
        base: OkHttpClient,
    ): String {
        AiHttp.assertCleartextAllowed(url, allowInsecureHttp)
        val http = LocalEndpointTrust.withUserCaTrust(
            base.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build(),
        )
        val authorization = authHeader(token)
        return RetryPolicy.execute {
            http.newCall(
                Request.Builder()
                    .url(url)
                    .header("Authorization", authorization)
                    .get()
                    .build(),
            )
        }
    }
}
