package io.github.atipurde.devradar.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.atipurde.devradar.data.remote.DevToApiClient
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

enum class FeedError {
    NETWORK,
    INVALID_DATA
}

data class FeedUiState(
    val articles: List<DevToArticleDto> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val refreshError: FeedError? = null,
    val loadMoreError: FeedError? = null
)

class FeedViewModel(
    private val fetchArticles: suspend (Int) -> List<DevToArticleDto> =
        DevToApiClient()::fetchLatestArticles
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedUiState())
    val uiState = _uiState.asStateFlow()

    private var loadingJob: Job? = null
    private var nextPage = 1

    init {
        refresh()
    }

    fun refresh() {
        loadPage(refresh = true)
    }

    fun loadMore() {
        if (!_uiState.value.hasMore || _uiState.value.refreshError != null) return
        loadPage(refresh = false)
    }

    private fun loadPage(refresh: Boolean) {
        // Serialize requests so a refresh cannot race an older page response.
        if (loadingJob?.isActive == true) return

        val page = if (refresh) 1 else nextPage
        _uiState.update {
            it.copy(
                isLoading = refresh,
                isLoadingMore = !refresh,
                refreshError = null,
                loadMoreError = null
            )
        }

        loadingJob = viewModelScope.launch {
            try {
                val articles = fetchArticles(page)
                _uiState.update { current ->
                    // Keep API order; personalization can be applied to this list separately.
                    val combined = if (refresh) articles else current.articles + articles
                    current.copy(
                        articles = combined.distinctBy { it.id },
                        isLoading = false,
                        isLoadingMore = false,
                        hasMore = articles.size >= DevToApiClient.PAGE_SIZE
                    )
                }
                nextPage = page + 1
            } catch (exception: IOException) {
                showError(FeedError.NETWORK, refresh)
            } catch (exception: SerializationException) {
                showError(FeedError.INVALID_DATA, refresh)
            }
        }
    }

    private fun showError(error: FeedError, refresh: Boolean) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isLoadingMore = false,
                refreshError = if (refresh) error else null,
                loadMoreError = if (refresh) null else error
            )
        }
    }
}
