package io.github.atipurde.devradar.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookmarksRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()
    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() = runBlocking {
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test
    fun articlePreviewsAndNewestFirstOrderSurviveReopeningStorage() = runBlocking {
        val file = File(temporaryFolder.root, "bookmarks.preferences_pb")
        val repository = BookmarksRepository(createStore(file))
        repository.setBookmarked(article(1), true)
        repository.setBookmarked(article(2), true)
        assertEquals(listOf(article(2), article(1)), repository.articles.first())

        scopes.last().coroutineContext[Job]!!.cancelAndJoin()
        val reopened = BookmarksRepository(createStore(file))
        assertEquals(listOf(article(2), article(1)), reopened.articles.first())
        reopened.setBookmarked(article(2), false)

        scopes.last().coroutineContext[Job]!!.cancelAndJoin()
        val reopenedAgain = BookmarksRepository(createStore(file))
        assertEquals(listOf(article(1)), reopenedAgain.articles.first())
    }

    @Test
    fun savingSameIdUpdatesPreviewWithoutDuplicatesAndRemovalUsesId() = runBlocking {
        val repository = BookmarksRepository(createStore())
        repository.setBookmarked(article(1), true)
        val newer = article(1).copy(title = "Updated title")
        repository.setBookmarked(newer, true)
        repository.setBookmarked(newer, true)
        assertEquals(listOf(newer), repository.articles.first())
        repository.setBookmarked(article(1), false)
        repository.setBookmarked(article(1), false)
        assertTrue(repository.articles.first().isEmpty())
    }

    @Test
    fun concurrentSavesDoNotLoseArticles() = runBlocking {
        val repository = BookmarksRepository(createStore())
        (1L..20L).map { id ->
            async(Dispatchers.Default) { repository.setBookmarked(article(id), true) }
        }.awaitAll()
        assertEquals((1L..20L).toSet(), repository.articles.first().map { it.id }.toSet())
    }

    @Test
    fun unreadableBookmarksAreReportedAndNeverReplacedWithAnEmptyList() = runBlocking {
        val store = createStore()
        val key = stringPreferencesKey("articles_v1")
        store.edit { it[key] = "invalid json" }
        val repository = BookmarksRepository(store)
        try {
            repository.articles.first()
            fail("Expected unreadable bookmarks to be reported")
        } catch (_: SerializationException) {
            // Expected: callers show a retry/error state instead of hiding data loss.
        }
        try {
            repository.setBookmarked(article(1), true)
            fail("Expected modification of unreadable bookmarks to fail")
        } catch (_: SerializationException) {
            assertEquals("invalid json", store.data.first()[key])
        }
    }

    private fun createStore(file: File = File(temporaryFolder.root, "bookmarks.preferences_pb")) =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it },
            produceFile = { file }
        )

    private fun article(id: Long) = DevToArticleDto(
        id = id,
        title = "Article $id",
        url = "https://dev.to/article/$id",
        tags = listOf("kotlin", "android"),
        description = "Saved preview $id"
    )
}
