package io.github.atipurde.devradar.ui.bookmarks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.atipurde.devradar.data.preferences.BookmarksRepository
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

enum class BookmarksLoadError { STORAGE, INVALID_DATA }

data class BookmarksUiState(
    val articles: List<DevToArticleDto> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: BookmarksLoadError? = null,
    val saveFailed: Boolean = false,
    val pendingIds: Set<Long> = emptySet()
) {
    val canEdit: Boolean get() = !isLoading && loadError == null
}

class BookmarksViewModel(
    private val observeBookmarks: Flow<List<DevToArticleDto>>,
    private val setBookmarked: suspend (DevToArticleDto, Boolean) -> Unit
) : ViewModel() {
    companion object {
        val Factory = viewModelFactory {
            initializer {
                val repository = BookmarksRepository(checkNotNull(this[APPLICATION_KEY]))
                BookmarksViewModel(repository.articles, repository::setBookmarked)
            }
        }
    }

    private data class Mutation(val article: DevToArticleDto, val bookmarked: Boolean)

    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState = _uiState.asStateFlow()
    private var observingJob: Job? = null
    private var failedMutation: Mutation? = null

    init {
        loadBookmarks()
    }

    private fun loadBookmarks() {
        observingJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        observingJob = viewModelScope.launch {
            try {
                observeBookmarks.collect { articles ->
                    _uiState.update {
                        it.copy(articles = articles, isLoading = false, loadError = null)
                    }
                }
            } catch (_: IOException) {
                _uiState.update { it.copy(isLoading = false, loadError = BookmarksLoadError.STORAGE) }
            } catch (_: SerializationException) {
                _uiState.update { it.copy(isLoading = false, loadError = BookmarksLoadError.INVALID_DATA) }
            }
        }
    }

    fun toggleBookmark(article: DevToArticleDto) {
        val bookmarked = _uiState.value.articles.none { it.id == article.id }
        applyMutation(Mutation(article, bookmarked))
    }

    fun retry() {
        if (_uiState.value.loadError != null) {
            loadBookmarks()
        } else {
            failedMutation?.let(::applyMutation)
        }
    }

    private fun applyMutation(mutation: Mutation) {
        val id = mutation.article.id
        val current = _uiState.value
        if (!current.canEdit || id in current.pendingIds) return
        _uiState.update { it.copy(pendingIds = it.pendingIds + id) }

        viewModelScope.launch {
            try {
                // Use the intended value, rather than toggling in storage: a retry
                // must not accidentally reverse a previously successful write.
                setBookmarked(mutation.article, mutation.bookmarked)
                if (failedMutation?.article?.id == id) {
                    failedMutation = null
                    _uiState.update { it.copy(saveFailed = false) }
                }
            } catch (_: IOException) {
                failedMutation = mutation
                _uiState.update { it.copy(saveFailed = true) }
            } catch (_: SerializationException) {
                _uiState.update { it.copy(loadError = BookmarksLoadError.INVALID_DATA) }
            } finally {
                _uiState.update { it.copy(pendingIds = it.pendingIds - id) }
            }
        }
    }
}
