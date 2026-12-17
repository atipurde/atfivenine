package io.github.atipurde.devradar.data.remote

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class ArticlePage(
    val articles: List<DevToArticleDto>,
    val hasMore: Boolean
)

class DevToApiClient(
    private val client: OkHttpClient = OkHttpClient()
) {
    companion object {
        const val PAGE_SIZE = 10
        const val TAG_PAGE_SIZE = 1000
    }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun fetchLatestArticles(page: Int = 1): List<DevToArticleDto> {
        require(page > 0) { "Page must be positive" }

        return fetchArticles(
            "https://dev.to/api/articles/latest?per_page=$PAGE_SIZE&page=$page"
        )
    }

    suspend fun fetchArticlesForTags(
        tags: Set<String>,
        page: Int = 1
    ): ArticlePage {
        require(page > 0) { "Page must be positive" }
        require(tags.isNotEmpty()) { "At least one tag is required" }

        val pages = tags.sorted().map { tag ->
            val url = "https://dev.to/api/articles".toHttpUrl()
                .newBuilder()
                .addQueryParameter("tag", tag)
                .addQueryParameter("per_page", PAGE_SIZE.toString())
                .addQueryParameter("page", page.toString())
                .build()

            fetchArticles(url.toString())
        }

        return ArticlePage(
            articles = pages.flatten().distinctBy { it.id },
            hasMore = pages.any { it.size >= PAGE_SIZE }
        )
    }

    suspend fun fetchTags(page: Int = 1): List<DevToTagDto> {
        require(page > 0) { "Page must be positive" }
        return fetch("https://dev.to/api/tags?per_page=$TAG_PAGE_SIZE&page=$page")
    }

    private suspend fun fetchArticles(url: String): List<DevToArticleDto> = fetch(url)

    private suspend inline fun <reified T> fetch(url: String): T {
        return withContext(Dispatchers.IO) {

            val request = Request.Builder()
                .url(url)
                .build()

            client.newCall(request).execute().use { response ->

                if (!response.isSuccessful) {
                    throw IOException(
                        "API-Fehler: HTTP ${response.code}"
                    )
                }

                val responseBody = response.body?.string()
                    ?: throw IOException("Leere API-Antwort")

                json.decodeFromString<T>(
                    responseBody
                )
            }
        }
    }
}