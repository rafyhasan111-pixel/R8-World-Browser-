package com.example.browser.engine

import android.util.Patterns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SearchEngineOption(
    val id: String,
    val name: String,
    val searchTemplate: String,
    val homeUrl: String
)

object SearchEngineCatalog {
    val builtInEngines = listOf(
        SearchEngineOption(
            id = "google",
            name = "Google",
            searchTemplate = "https://www.google.com/search?q=%s",
            homeUrl = "https://www.google.com"
        ),
        SearchEngineOption(
            id = "duckduckgo",
            name = "DuckDuckGo",
            searchTemplate = "https://duckduckgo.com/?q=%s",
            homeUrl = "https://duckduckgo.com"
        ),
        SearchEngineOption(
            id = "bing",
            name = "Bing",
            searchTemplate = "https://www.bing.com/search?q=%s",
            homeUrl = "https://www.bing.com"
        ),
        SearchEngineOption(
            id = "brave",
            name = "Brave Search",
            searchTemplate = "https://search.brave.com/search?q=%s",
            homeUrl = "https://search.brave.com"
        ),
        SearchEngineOption(
            id = "wikipedia",
            name = "Wikipedia",
            searchTemplate = "https://en.wikipedia.org/wiki/Special:Search?search=%s",
            homeUrl = "https://en.wikipedia.org"
        ),
        SearchEngineOption(
            id = "custom",
            name = "Custom",
            searchTemplate = "https://www.google.com/search?q=%s",
            homeUrl = "https://www.google.com"
        )
    )

    fun findById(id: String): SearchEngineOption =
        builtInEngines.firstOrNull { it.id == id } ?: builtInEngines.first()

    fun resolveInputToUrl(
        rawInput: String,
        engineId: String,
        customTemplate: String,
        httpsOnly: Boolean
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "about:blank"

        // Support @channel or t.me/ shortcuts directly
        if (trimmed.startsWith("@") && !trimmed.contains(" ") && trimmed.length > 2) {
            return "https://t.me/${trimmed.removePrefix("@")}"
        }

        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            return if (httpsOnly) {
                "https://${trimmed.substring(7)}"
            } else {
                trimmed
            }
        }
        if (trimmed.startsWith("about:", ignoreCase = true)) {
            return trimmed
        }

        val looksLikeDomain = !trimmed.contains(" ") &&
            (trimmed.contains(".") || trimmed.startsWith("localhost", ignoreCase = true)) &&
            (Patterns.WEB_URL.matcher("https://$trimmed").matches() || trimmed.startsWith("localhost"))

        if (looksLikeDomain) {
            val scheme = if (trimmed.startsWith("localhost") && !httpsOnly) "http" else "https"
            return "$scheme://$trimmed"
        }

        val engine = findById(engineId)
        val template = if (engine.id == "custom" && customTemplate.contains("%s")) {
            customTemplate
        } else {
            engine.searchTemplate
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return template.replace("%s", encoded)
    }
}

class SearchSuggestionService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    suspend fun fetchSuggestions(query: String, dataSaver: Boolean): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2 || dataSaver || clean.startsWith("http")) {
            return@withContext emptyList()
        }
        return@withContext try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val root = JSONArray(body)
                val items = root.optJSONArray(1) ?: return@use emptyList()
                buildList {
                    for (i in 0 until minOf(items.length(), 6)) {
                        val s = items.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
