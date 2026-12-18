package io.github.atipurde.devradar.ui.bookmarks

import androidx.lifecycle.ViewModelStore
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun observesSavedArticlesAndTogglesTheIntendedValue() = runTest {
        val saved = MutableStateFlow(listOf(article(1)))
        val changes = mutableListOf<Pair<Long, Boolean>>()
        val vm = viewModel(saved) { article, bookmarked ->
            changes += article.id to bookmarked
            saved.value = if (bookmarked) saved.value + article else saved.value.filterNot { it.id == article.id }
        }
        advanceUntilIdle()
        assertEquals(listOf(article(1)), vm.uiState.value.articles)
        assertTrue(vm.uiState.value.canEdit)

        vm.toggleBookmark(article(1))
        advanceUntilIdle()
        vm.toggleBookmark(article(2))
        advanceUntilIdle()
        assertEquals(listOf(1L to false, 2L to true), changes)
        assertEquals(listOf(article(2)), vm.uiState.value.articles)
    }

    @Test
    fun cannotSaveUntilInitialReadCompletesAndRepeatedClicksAreIgnoredWhilePending() = runTest {
        val initial = CompletableDeferred<List<DevToArticleDto>>()
        val write = CompletableDeferred<Unit>()
        var calls = 0
        val vm = viewModel(flow { emit(initial.await()); awaitCancellation() }) { _, _ ->
            calls++
            write.await()
        }
        vm.toggleBookmark(article(1))
        runCurrent()
        assertEquals(0, calls)
        initial.complete(emptyList())
        runCurrent()

        vm.toggleBookmark(article(1))
        vm.toggleBookmark(article(1))
        runCurrent()
        assertEquals(1, calls)
        assertEquals(setOf(1L), vm.uiState.value.pendingIds)
        write.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.pendingIds.isEmpty())
    }

    @Test
    fun failedRemovalKeepsArticleAndRetryRepeatsRemoval() = runTest {
        val saved = MutableStateFlow(listOf(article(1)))
        var fail = true
        val desiredValues = mutableListOf<Boolean>()
        val vm = viewModel(saved) { _, bookmarked ->
            desiredValues += bookmarked
            if (fail) throw IOException("disk full")
            saved.value = emptyList()
        }
        advanceUntilIdle()
        vm.toggleBookmark(article(1))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.saveFailed)
        assertEquals(listOf(article(1)), vm.uiState.value.articles)
        assertTrue(vm.uiState.value.pendingIds.isEmpty())

        fail = false
        vm.retry()
        advanceUntilIdle()
        assertEquals(listOf(false, false), desiredValues)
        assertFalse(vm.uiState.value.saveFailed)
        assertTrue(vm.uiState.value.articles.isEmpty())
    }

    @Test
    fun retryDoesNotReverseAWriteThatAlreadyBecameVisible() = runTest {
        val saved = MutableStateFlow(emptyList<DevToArticleDto>())
        val values = mutableListOf<Boolean>()
        val vm = viewModel(saved) { article, bookmarked ->
            values += bookmarked
            saved.value = listOf(article)
            if (values.size == 1) throw IOException("write completion uncertain")
        }
        advanceUntilIdle()
        vm.toggleBookmark(article(1))
        advanceUntilIdle()
        assertEquals(listOf(article(1)), vm.uiState.value.articles)
        vm.retry()
        advanceUntilIdle()
        assertEquals(listOf(true, true), values)
        assertFalse(vm.uiState.value.saveFailed)
    }

    @Test
    fun storageReadFailureCanRetryAndBlocksMutations() = runTest {
        var reads = 0
        var writes = 0
        val vm = viewModel(flow {
            reads++
            if (reads == 1) throw IOException("storage unavailable")
            emit(listOf(article(1)))
            awaitCancellation()
        }) { _, _ -> writes++ }
        advanceUntilIdle()
        assertEquals(BookmarksLoadError.STORAGE, vm.uiState.value.loadError)
        vm.toggleBookmark(article(2))
        advanceUntilIdle()
        assertEquals(0, writes)

        vm.retry()
        advanceUntilIdle()
        assertEquals(2, reads)
        assertEquals(listOf(article(1)), vm.uiState.value.articles)
        assertNull(vm.uiState.value.loadError)
        assertTrue(vm.uiState.value.canEdit)
    }

    @Test
    fun unreadableDataDoesNotAllowOverwritingBookmarks() = runTest {
        var writes = 0
        val vm = viewModel(flow { throw SerializationException("invalid stored JSON") }) { _, _ -> writes++ }
        advanceUntilIdle()
        vm.toggleBookmark(article(1))
        advanceUntilIdle()
        assertEquals(BookmarksLoadError.INVALID_DATA, vm.uiState.value.loadError)
        assertFalse(vm.uiState.value.canEdit)
        assertEquals(0, writes)
    }

    @Test
    fun clearingViewModelCancelsPendingWorkWithoutReportingStorageFailure() = runTest {
        var cancelled = false
        val vm = viewModel(MutableStateFlow(emptyList())) { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        runCurrent()
        vm.toggleBookmark(article(1))
        runCurrent()
        store.clear()
        advanceUntilIdle()
        assertTrue(cancelled)
        assertFalse(vm.uiState.value.saveFailed)
    }

    private fun viewModel(
        articles: Flow<List<DevToArticleDto>>,
        write: suspend (DevToArticleDto, Boolean) -> Unit
    ) = BookmarksViewModel(articles, write).also { store.put("bookmarks", it) }

    private fun article(id: Long) = DevToArticleDto(id, "Article $id", "https://dev.to/article/$id")
}
