package io.github.atipurde.devradar.ui.interests

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.atipurde.devradar.data.preferences.CachedTagCatalog
import io.github.atipurde.devradar.data.preferences.TagCatalogRepository
import io.github.atipurde.devradar.data.remote.DevToApiClient
import io.github.atipurde.devradar.data.remote.DevToTagDto
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

enum class TagCatalogError { NETWORK, INVALID_DATA, CACHE }

data class TagCatalogUiState(
    val tags: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val error: TagCatalogError? = null
)

class TagCatalogViewModel(
    private val fetchTags: suspend (Int) -> List<DevToTagDto> = DevToApiClient()::fetchTags,
    private val readCache: suspend () -> CachedTagCatalog = { CachedTagCatalog() },
    private val writeCache: suspend (CachedTagCatalog) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    companion object {
        private const val CACHE_MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L

        val Factory = viewModelFactory {
            initializer {
                val repository = TagCatalogRepository(checkNotNull(this[APPLICATION_KEY]))
                TagCatalogViewModel(
                    readCache = repository::read,
                    writeCache = repository::write
                )
            }
        }
    }

    private val _uiState = MutableStateFlow(TagCatalogUiState())
    val uiState = _uiState.asStateFlow()
    private var loadingJob: Job? = null
    private var cacheLoaded = false
    private var updatedAtMillis = 0L

    fun loadIfNeeded() = load(forceRefresh = false)

    fun refresh() = load(forceRefresh = true)

    private fun load(forceRefresh: Boolean) {
        if (loadingJob?.isActive == true) return
        // Tab changes should not retry a failing request automatically.
        if (!forceRefresh && _uiState.value.error != null) return

        _uiState.update { it.copy(isLoading = true, error = null) }
        loadingJob = viewModelScope.launch {
            if (!cacheLoaded) {
                try {
                    val cache = readCache()
                    updatedAtMillis = cache.updatedAtMillis
                    _uiState.update { it.copy(tags = cache.tags.sorted()) }
                } catch (_: IOException) {
                    // A missing/unreadable cache must not prevent a network refresh.
                }
                cacheLoaded = true
            }

            val age = now() - updatedAtMillis
            if (!forceRefresh && updatedAtMillis > 0 && age in 0 until CACHE_MAX_AGE_MILLIS) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }

            val collected = linkedSetOf<String>()
            val seenIds = mutableSetOf<Long>()
            try {
                var page = 1
                do {
                    val tags = fetchTags(page)
                    ensureActive()
                    val newIds = tags.count { seenIds.add(it.id) }
                    val hasMore = tags.size >= DevToApiClient.TAG_PAGE_SIZE
                    if (hasMore && newIds == 0) {
                        throw SerializationException("Repeated tag page")
                    }
                    collected += tags.map { it.name.trim().lowercase(Locale.ROOT) }
                        .filter { it.isNotEmpty() }

                    // Keep the old snapshot usable while subsequent pages are loading.
                    _uiState.update {
                        it.copy(tags = (it.tags + collected).distinct().sorted())
                    }
                    page++
                    if (hasMore) delay(1000)
                } while (hasMore)

                val snapshot = CachedTagCatalog(collected.toSet(), now())
                // Preserve discoveries from an older snapshot; tags can disappear from
                // DEV.to's curated catalog while still being valid article filters.
                val completeSnapshot = snapshot.copy(tags = _uiState.value.tags.toSet())
                try {
                    writeCache(completeSnapshot)
                    updatedAtMillis = completeSnapshot.updatedAtMillis
                    _uiState.update { it.copy(isLoading = false) }
                } catch (_: IOException) {
                    _uiState.update { it.copy(isLoading = false, error = TagCatalogError.CACHE) }
                }
            } catch (_: IOException) {
                ensureActive()
                _uiState.update { it.copy(isLoading = false, error = TagCatalogError.NETWORK) }
            } catch (_: SerializationException) {
                ensureActive()
                _uiState.update { it.copy(isLoading = false, error = TagCatalogError.INVALID_DATA) }
            }
        }
    }
}
