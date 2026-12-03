package io.github.atipurde.devradar.ui.feed

import androidx.lifecycle.ViewModelStore
import io.github.atipurde.devradar.data.remote.DevToApiClient
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadPreservesApiOrderAndRemovesDuplicateIds() = runTest {
        val requestedPages = mutableListOf<Int>()
        val articles = listOf(article(3), article(1), article(3))
        val viewModel = viewModel { page ->
            requestedPages += page
            articles
        }

        assertTrue(viewModel.uiState.value.isLoading)
        advanceUntilIdle()

        assertEquals(listOf(1), requestedPages)
        assertEquals(listOf(article(3), article(1)), viewModel.uiState.value.articles)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.hasMore)
    }

    @Test
    fun emptyResponseStopsPaginationWithoutAnError() = runTest {
        val viewModel = viewModel { emptyList() }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.articles.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.hasMore)
        assertNull(viewModel.uiState.value.refreshError)
    }

    @Test
    fun nextPageAppendsUniqueArticlesAndShortPageEndsFeed() = runTest {
        val pages = mutableListOf<Int>()
        val viewModel = viewModel { page ->
            pages += page
            if (page == 1) fullPage() else listOf(article(10), article(11))
        }
        advanceUntilIdle()
        viewModel.loadMore()
        assertTrue(viewModel.uiState.value.isLoadingMore)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), pages)
        assertEquals((1L..11L).toList(), viewModel.uiState.value.articles.map { it.id })
        assertFalse(viewModel.uiState.value.hasMore)
    }

    @Test
    fun failedInitialLoadCanRetryTheFirstPage() = runTest {
        val pages = mutableListOf<Int>()
        val viewModel = viewModel { page ->
            pages += page
            if (pages.size == 1) throw IOException("offline")
            fullPage()
        }
        advanceUntilIdle()
        assertEquals(FeedError.NETWORK, viewModel.uiState.value.refreshError)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(1, 1), pages)
        assertEquals(fullPage(), viewModel.uiState.value.articles)
        assertNull(viewModel.uiState.value.refreshError)
    }

    @Test
    fun failedAppendRetainsArticlesAndRetriesSamePage() = runTest {
        val pages = mutableListOf<Int>()
        val viewModel = viewModel { page ->
            pages += page
            when (pages.size) {
                1 -> fullPage()
                2 -> throw IOException("offline")
                else -> listOf(article(11))
            }
        }
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(fullPage(), viewModel.uiState.value.articles)
        assertEquals(FeedError.NETWORK, viewModel.uiState.value.loadMoreError)
        assertFalse(viewModel.uiState.value.isLoadingMore)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2, 2), pages)
        assertEquals(11, viewModel.uiState.value.articles.size)
        assertNull(viewModel.uiState.value.loadMoreError)
    }

    @Test
    fun failedRefreshRetainsFeedAndRequiresRefreshRetry() = runTest {
        val pages = mutableListOf<Int>()
        val viewModel = viewModel { page ->
            pages += page
            if (pages.size == 2) throw IOException("offline")
            fullPage()
        }
        advanceUntilIdle()
        viewModel.refresh()
        assertEquals(fullPage(), viewModel.uiState.value.articles)
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 1), pages)
        assertEquals(fullPage(), viewModel.uiState.value.articles)
        assertEquals(FeedError.NETWORK, viewModel.uiState.value.refreshError)

        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.refreshError)
        assertEquals(listOf(1, 1, 1), pages)
    }

    @Test
    fun successfulRefreshReplacesOldPagesAndResetsPagination() = runTest {
        val pages = mutableListOf<Int>()
        var refreshed = false
        val viewModel = viewModel { page ->
            pages += page
            if (refreshed) fullPage(101) else fullPage((page - 1) * 10L + 1)
        }
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.articles.size)

        refreshed = true
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(fullPage(101), viewModel.uiState.value.articles)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 1, 2), pages)
    }

    @Test
    fun repeatedActionsCannotStartOverlappingRequests() = runTest {
        val response = CompletableDeferred<List<DevToArticleDto>>()
        var calls = 0
        val viewModel = viewModel {
            calls++
            response.await()
        }
        runCurrent()
        viewModel.refresh()
        viewModel.loadMore()
        runCurrent()
        assertEquals(1, calls)

        response.complete(fullPage())
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(fullPage(), viewModel.uiState.value.articles)
    }

    @Test
    fun invalidResponseHasASeparateErrorState() = runTest {
        val viewModel = viewModel { throw SerializationException("invalid JSON") }
        advanceUntilIdle()

        assertEquals(FeedError.INVALID_DATA, viewModel.uiState.value.refreshError)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    private fun viewModel(fetch: suspend (Int) -> List<DevToArticleDto>): FeedViewModel =
        FeedViewModel(fetch).also { store.put("feed", it) }

    private fun fullPage(start: Long = 1) =
        List(DevToApiClient.PAGE_SIZE) { article(start + it) }

    private fun article(id: Long) = DevToArticleDto(
        id = id,
        title = "Article $id",
        url = "https://dev.to/articles/$id"
    )
}
