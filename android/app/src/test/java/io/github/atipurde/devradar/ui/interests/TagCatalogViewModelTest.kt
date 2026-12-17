package io.github.atipurde.devradar.ui.interests

import androidx.lifecycle.ViewModelStore
import io.github.atipurde.devradar.data.preferences.CachedTagCatalog
import io.github.atipurde.devradar.data.remote.DevToApiClient
import io.github.atipurde.devradar.data.remote.DevToTagDto
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
class TagCatalogViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()
    private val now = 200_000_000L

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun freshCacheAvoidsNetworkButCanBeRefreshedManually() = runTest {
        var requests = 0
        val vm = viewModel(
            read = { CachedTagCatalog(setOf("cached"), now - 1000) },
            fetch = { requests++; listOf(tag(1, "new")) }
        )
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(listOf("cached"), vm.uiState.value.tags)
        assertEquals(0, requests)
        assertFalse(vm.uiState.value.isLoading)

        vm.refresh()
        advanceUntilIdle()
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(1, requests)
        assertEquals(listOf("cached", "new"), vm.uiState.value.tags)
    }

    @Test
    fun scansEveryPageAndCachesDeduplicatedNamesOnlyAfterCompletion() = runTest {
        val pages = mutableListOf<Int>()
        var saved: CachedTagCatalog? = null
        val vm = viewModel(
            write = { saved = it },
            fetch = { page ->
                pages += page
                if (page == 1) fullPage() else listOf(tag(1, "TAG1"), tag(1001, " kotlin "))
            }
        )
        vm.loadIfNeeded()
        runCurrent()
        assertEquals(1000, vm.uiState.value.tags.size)
        assertTrue(vm.uiState.value.isLoading)
        assertNull(saved)

        advanceUntilIdle()
        assertEquals(listOf(1, 2), pages)
        assertEquals(1001, vm.uiState.value.tags.size)
        assertTrue("kotlin" in vm.uiState.value.tags)
        assertEquals(vm.uiState.value.tags.toSet(), saved?.tags)
        assertEquals(now, saved?.updatedAtMillis)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun exactPageSizeRequiresAnEmptyFinalPage() = runTest {
        val pages = mutableListOf<Int>()
        val vm = viewModel(fetch = { page ->
            pages += page
            if (page == 1) fullPage() else emptyList()
        })
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(listOf(1, 2), pages)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun failedLaterPageKeepsCachedAndPartialTagsWithoutOverwritingCache() = runTest {
        var fail = true
        var writes = 0
        val pages = mutableListOf<Int>()
        val vm = viewModel(
            read = { CachedTagCatalog(setOf("cached"), 1) },
            write = { writes++ },
            fetch = { page ->
                pages += page
                if (page == 1) fullPage()
                else if (fail) throw IOException("offline")
                else listOf(tag(1001, "last"))
            }
        )
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(TagCatalogError.NETWORK, vm.uiState.value.error)
        assertEquals(1001, vm.uiState.value.tags.size)
        assertEquals(0, writes)
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(listOf(1, 2), pages)

        fail = false
        vm.refresh()
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 1, 2), pages)
        assertEquals(1, writes)
        assertTrue(vm.uiState.value.tags.containsAll(listOf("cached", "last")))
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun expiredCacheRefreshesAndEmptyCatalogFinishes() = runTest {
        var requests = 0
        val vm = viewModel(
            read = { CachedTagCatalog(setOf("older"), now - 86_400_000L) },
            fetch = { requests++; emptyList() }
        )
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(1, requests)
        assertEquals(listOf("older"), vm.uiState.value.tags)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun cacheReadFailureStillAllowsLoadingFromNetwork() = runTest {
        val vm = viewModel(
            read = { throw IOException("unreadable cache") },
            fetch = { listOf(tag(1, "kotlin")) }
        )
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(listOf("kotlin"), vm.uiState.value.tags)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun cacheWriteFailureKeepsDownloadedTagsAndReportsStorageError() = runTest {
        val vm = viewModel(
            write = { throw IOException("disk full") },
            fetch = { listOf(tag(1, "kotlin")) }
        )
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(listOf("kotlin"), vm.uiState.value.tags)
        assertEquals(TagCatalogError.CACHE, vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun invalidDataAndRepeatedPagesDoNotMarkCacheAsComplete() = runTest {
        var writes = 0
        val vm = viewModel(write = { writes++ }, fetch = { fullPage() })
        vm.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(TagCatalogError.INVALID_DATA, vm.uiState.value.error)
        assertEquals(0, writes)

        val invalid = viewModel(fetch = { throw SerializationException("missing name") })
        invalid.loadIfNeeded()
        advanceUntilIdle()
        assertEquals(TagCatalogError.INVALID_DATA, invalid.uiState.value.error)
    }

    @Test
    fun repeatedActionsDoNotStartConcurrentScans() = runTest {
        val result = CompletableDeferred<List<DevToTagDto>>()
        var requests = 0
        val vm = viewModel(fetch = { requests++; result.await() })
        vm.loadIfNeeded()
        runCurrent()
        vm.refresh()
        vm.loadIfNeeded()
        runCurrent()
        assertEquals(1, requests)

        result.complete(emptyList())
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun clearingViewModelCancelsScanWithoutPersistingPartialResults() = runTest {
        var writes = 0
        var cancelled = false
        val vm = viewModel(write = { writes++ }, fetch = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        })
        vm.loadIfNeeded()
        runCurrent()
        store.clear()
        advanceUntilIdle()
        assertTrue(cancelled)
        assertEquals(0, writes)
        assertNull(vm.uiState.value.error)
    }

    private fun viewModel(
        read: suspend () -> CachedTagCatalog = { CachedTagCatalog() },
        write: suspend (CachedTagCatalog) -> Unit = {},
        fetch: suspend (Int) -> List<DevToTagDto>
    ) = TagCatalogViewModel(
        fetchTags = fetch,
        readCache = read,
        writeCache = write,
        now = { now }
    ).also { store.put("tags", it) }

    private fun fullPage() = List(DevToApiClient.TAG_PAGE_SIZE) { tag(it + 1, "tag${it + 1}") }
    private fun tag(id: Int, name: String) = DevToTagDto(id.toLong(), name)
}
