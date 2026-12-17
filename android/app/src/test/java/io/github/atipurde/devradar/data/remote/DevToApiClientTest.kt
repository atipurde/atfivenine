package io.github.atipurde.devradar.data.remote

import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevToApiClientTest {
    @Test
    fun requestsCorrectPageAndDecodesOptionalDescription() = runBlocking {
        var requestedUrl = ""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requestedUrl = chain.request().url.toString()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(
                    """[
                        {"id":1,"title":"Kotlin","url":"https://dev.to/a","tag_list":["kotlin"],
                         "description":"A short summary","unknown_field":true},
                        {"id":2,"title":"Android","url":"https://dev.to/b"},
                        {"id":3,"title":"Web","url":"https://dev.to/c","description":null}
                    ]""".toResponseBody()
                )
                .build()
        }.build()

        val articles = DevToApiClient(client).fetchLatestArticles(page = 2)

        assertTrue(requestedUrl.contains("per_page=10"))
        assertTrue(requestedUrl.contains("page=2"))
        assertEquals(3, articles.size)
        assertEquals("A short summary", articles[0].description)
        assertEquals(listOf("kotlin"), articles[0].tags)
        assertNull(articles[1].description)
        assertTrue(articles[1].tags.isEmpty())
        assertNull(articles[2].description)
    }

    @Test(expected = IOException::class)
    fun unsuccessfulResponseBecomesNetworkError(): Unit = runBlocking {
        DevToApiClient(clientReturning(503, "Service unavailable")).fetchLatestArticles()
        Unit
    }

    @Test(expected = SerializationException::class)
    fun malformedResponseBecomesDataError(): Unit = runBlocking {
        DevToApiClient(clientReturning(200, "invalid JSON")).fetchLatestArticles()
        Unit
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidPage(): Unit = runBlocking {
        DevToApiClient(clientReturning(200, "[]")).fetchLatestArticles(page = 0)
        Unit
    }

    @Test
    fun requestsTagsPageAndIgnoresPresentationFields(): Unit = runBlocking {
        var requestedUrl: okhttp3.HttpUrl? = null
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requestedUrl = chain.request().url
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""[{"id":42,"name":"kotlin","bg_color_hex":"#000000"}]""".toResponseBody())
                .build()
        }.build()

        val tags = DevToApiClient(client).fetchTags(page = 2)

        assertEquals("/api/tags", requestedUrl?.encodedPath)
        assertEquals("2", requestedUrl?.queryParameter("page"))
        assertEquals("1000", requestedUrl?.queryParameter("per_page"))
        assertEquals(listOf(DevToTagDto(42, "kotlin")), tags)
    }

    @Test(expected = IOException::class)
    fun tagRateLimitIsReportedAsNetworkError(): Unit = runBlocking {
        DevToApiClient(clientReturning(429, "Too many requests")).fetchTags()
        Unit
    }

    @Test(expected = SerializationException::class)
    fun malformedTagResponseIsRejected(): Unit = runBlocking {
        DevToApiClient(clientReturning(200, """[{"id":1}]""")).fetchTags()
        Unit
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTagPage(): Unit = runBlocking {
        DevToApiClient(clientReturning(200, "[]")).fetchTags(page = 0)
        Unit
    }

    private fun clientReturning(code: Int, body: String): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Test response")
                .body(body.toResponseBody())
                .build()
        }.build()
}
