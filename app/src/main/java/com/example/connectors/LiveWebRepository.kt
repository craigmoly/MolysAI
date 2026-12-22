package com.example.connectors

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

data class LiveWebResult(
    val title: String,
    val url: String,
    val snippet: String
)

data class LiveWebSearchResponse(
    val query: String,
    val results: List<LiveWebResult>,
    val source: String,
    val fetchedAt: String
)

data class LiveWebPage(
    val url: String,
    val title: String,
    val text: String,
    val truncated: Boolean,
    val fetchedAt: String
)

/**
 * Fetches live public web search results and webpage text through the MolysAI Worker,
 * honoring per-user Personal Connect permissions and SSRF protections.
 */
class LiveWebRepository {
    private val baseUrl: String
        get() = BuildConfig.MOLYSAI_API_BASE_URL.trim().trimEnd('/')

    private suspend fun firebaseIdToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in to access live web data.")
        return suspendCoroutine { continuation ->
            user.getIdToken(false)
                .addOnSuccessListener { result ->
                    val token = result.token
                    if (token.isNullOrBlank()) {
                        continuation.resumeWithException(IllegalStateException("Could not verify your sign-in."))
                    } else {
                        continuation.resume(token)
                    }
                }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }
    }

    private suspend fun postJson(path: String, payload: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) {
                throw IllegalStateException("The MolysAI live web service is not configured.")
            }
            val token = firebaseIdToken()
            val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val serverMessage = runCatching {
                        val obj = JSONObject(raw)
                        obj.optJSONObject("error")?.optString("message")?.takeIf(String::isNotBlank)
                            ?: obj.optString("error").takeIf(String::isNotBlank)
                    }.getOrNull()
                    throw IllegalStateException(
                        when {
                            status == 404 -> "The live MolysAI Worker doesn't have this web route yet. Deploy the updated worker script to enable live web search."
                            !serverMessage.isNullOrBlank() -> serverMessage
                            else -> "Live web request failed (HTTP $status)."
                        }
                    )
                }
                JSONObject(raw)
            } finally {
                connection.disconnect()
            }
        }

    suspend fun search(query: String, limit: Int = 5): LiveWebSearchResponse {
        val cleanQuery = query.trim().take(300)
        if (cleanQuery.isEmpty()) {
            throw IllegalArgumentException("Enter a search query.")
        }
        val json = postJson(
            "/v1/web/search",
            JSONObject()
                .put("query", cleanQuery)
                .put("limit", limit.coerceIn(1, 8))
        )
        val array = json.optJSONArray("results")
        val results = buildList {
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val url = item.optString("url").trim()
                    if (!url.startsWith("https://", ignoreCase = true)) continue
                    add(
                        LiveWebResult(
                            title = item.optString("title").ifBlank { url },
                            url = url,
                            snippet = item.optString("snippet")
                        )
                    )
                }
            }
        }
        return LiveWebSearchResponse(
            query = json.optString("query", cleanQuery),
            results = results,
            source = json.optString("source", "Web"),
            fetchedAt = json.optString("fetched_at")
        )
    }

    suspend fun openPage(url: String): LiveWebPage {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            throw IllegalArgumentException("Only public HTTPS webpages can be read.")
        }
        val json = postJson("/v1/web/open", JSONObject().put("url", cleanUrl))
        return LiveWebPage(
            url = json.optString("url", cleanUrl),
            title = json.optString("title", cleanUrl),
            text = json.optString("text"),
            truncated = json.optBoolean("truncated", false),
            fetchedAt = json.optString("fetched_at")
        )
    }

    companion object {
        private val LIVE_QUERY_REGEX = Regex(
            """\b(today|tonight|yesterday|this week|this month|this year|right now|currently|latest|recent|newest|breaking|news|headlines?|updates?|scores?|matches?|fixtures?|standings|weather|forecast|temperature|stocks?|share price|market cap|crypto|bitcoin|ethereum|exchange rate|price of|how much is|cost of|release date|who won|winner of|who is the current|current ceo|current president|prime minister|election|results|schedule|open now|near me|fact check|check online|look up|search for|2025|2026|2027)\b""",
            RegexOption.IGNORE_CASE
        )

        private val NON_WEB_TASK_PREFIX = Regex(
            """^(write|draft|compose|rewrite|summarize|summarise|translate|refactor|fix|debug|explain how to|create a|generate a)\s+(a|an|the|this|my)?\s*(poem|story|essay|email|letter|code|function|class|script|regex|app|html)\b""",
            RegexOption.IGNORE_CASE
        )

        fun shouldAutoSearch(query: String): Boolean {
            val clean = query.trim()
            if (clean.length < 8 || clean.length > 400) return false
            if ("```" in clean) return false
            if (NON_WEB_TASK_PREFIX.containsMatchIn(clean)) return false
            return LIVE_QUERY_REGEX.containsMatchIn(clean)
        }
    }
}
