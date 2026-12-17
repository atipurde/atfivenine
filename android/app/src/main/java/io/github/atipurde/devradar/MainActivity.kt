package io.github.atipurde.devradar

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import io.github.atipurde.devradar.ui.feed.FeedScreen
import io.github.atipurde.devradar.ui.feed.FeedViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.atipurde.devradar.ui.interests.InterestsScreen
import io.github.atipurde.devradar.ui.interests.InterestsViewModel
import io.github.atipurde.devradar.ui.interests.TagCatalogViewModel
import io.github.atipurde.devradar.ui.theme.DevRadarTheme
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryScrollableTabRow
import io.github.atipurde.devradar.ui.bookmarks.BookmarksScreen
import io.github.atipurde.devradar.ui.bookmarks.BookmarksViewModel
import androidx.compose.material3.Tab
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.atipurde.devradar.ui.trends.TrendsScreen
import io.github.atipurde.devradar.ui.trends.TrendsViewModel
import androidx.compose.runtime.remember
import io.github.atipurde.devradar.domain.relevance.RelevanceScorer
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private fun openArticle(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) {
            Toast.makeText(this, R.string.feed_open_error, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.feed_open_error, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DevRadarTheme {
                val feedViewModel: FeedViewModel = viewModel()
                val feedUiState by feedViewModel.uiState.collectAsStateWithLifecycle()
                val feedListState = rememberLazyListState()
                val bookmarksViewModel: BookmarksViewModel =
                    viewModel(factory = BookmarksViewModel.Factory)
                val bookmarksUiState by bookmarksViewModel.uiState.collectAsStateWithLifecycle()
                val bookmarksListState = rememberLazyListState()
                val interestsViewModel: InterestsViewModel = viewModel()
                val uiState by interestsViewModel.uiState.collectAsStateWithLifecycle()
                val trendsViewModel: TrendsViewModel = viewModel()
                val trendsUiState by trendsViewModel.uiState.collectAsStateWithLifecycle()
                var selectedTab by rememberSaveable { mutableStateOf(0) }
                val tagCatalogViewModel: TagCatalogViewModel =
                    viewModel(factory = TagCatalogViewModel.Factory)
                val tagCatalog by tagCatalogViewModel.uiState.collectAsStateWithLifecycle()
                val interestsListState = rememberLazyListState()
                val observedTags = remember(feedUiState.articles) {
                    feedUiState.articles.flatMap { it.tags }.toSet()
                }

                LaunchedEffect(selectedTab) {
                    if (selectedTab == 1) tagCatalogViewModel.loadIfNeeded()
                }

                LaunchedEffect(
                    selectedTab,
                    uiState.isLoading,
                    uiState.errorMessage,
                    uiState.selectedInterests
                ) {
                    if (selectedTab == 0 &&
                        !uiState.isLoading &&
                        uiState.errorMessage == null &&
                        feedUiState.selectedInterests != uiState.selectedInterests
                    ) {
                        feedViewModel.setSelectedInterests(uiState.selectedInterests)
                        feedListState.scrollToItem(0)
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        PrimaryScrollableTabRow(
                            selectedTabIndex = selectedTab,
                            edgePadding = 0.dp,
                            modifier = Modifier.statusBarsPadding()
                        ) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                text = { Text(stringResource(R.string.feed_tab)) }
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = { Text("Interessen") }
                            )
                            Tab(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                text = { Text("Trends") }
                            )
                            Tab(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                text = { Text(stringResource(R.string.bookmarks_tab)) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        val errorMessage = uiState.errorMessage

                        when {
                            selectedTab == 0 -> {
                                val articles = feedUiState.articles
                                val selectedInterests = feedUiState.selectedInterests

                                val sortedArticles = remember(articles, selectedInterests) {
                                    if (selectedInterests.isEmpty()) {
                                        articles
                                    } else {
                                        RelevanceScorer.sortByRelevance(
                                            articles = articles,
                                            selectedInterests = selectedInterests,
                                            titleOf = { it.title },
                                            tagsOf = { it.tags }
                                        )
                                    }
                                }

                                FeedScreen(
                                    uiState = feedUiState.copy(articles = sortedArticles),
                                    onRefresh = feedViewModel::refresh,
                                    onLoadMore = feedViewModel::loadMore,
                                    onOpenArticle = ::openArticle,
                                    listState = feedListState,
                                    bookmarks = bookmarksUiState,
                                    onToggleBookmark = bookmarksViewModel::toggleBookmark,
                                    onRetryBookmarks = bookmarksViewModel::retry
                                )
                            }
                            selectedTab == 3 -> {
                                BookmarksScreen(
                                    uiState = bookmarksUiState,
                                    onOpenArticle = ::openArticle,
                                    onToggleBookmark = bookmarksViewModel::toggleBookmark,
                                    onRetry = bookmarksViewModel::retry,
                                    listState = bookmarksListState
                                )
                            }
                            selectedTab == 2 -> {
                                val trendsErrorMessage = trendsUiState.errorMessage

                                when {
                                    trendsUiState.isLoading -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }

                                    trendsErrorMessage != null -> {
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(text = trendsErrorMessage)

                                            TextButton(
                                                onClick = trendsViewModel::loadTrends
                                            ) {
                                                Text(text = "Erneut versuchen")
                                            }
                                        }
                                    }

                                    else -> {
                                        TrendsScreen(trends = trendsUiState.trends)
                                    }
                                }
                            }
                            uiState.isLoading -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }

                            errorMessage != null -> {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(text = errorMessage)

                                    TextButton(
                                        onClick = interestsViewModel::loadInterests
                                    ) {
                                        Text(text = "Erneut versuchen")
                                    }
                                }
                            }

                            else -> {
                                InterestsScreen(
                                    selectedInterests = uiState.selectedInterests,
                                    customInterests = uiState.customInterests,
                                    onInterestToggle = interestsViewModel::toggleInterest,
                                    onAddCustomInterest = interestsViewModel::addCustomInterest,
                                    onRemoveCustomInterest = interestsViewModel::removeCustomInterest,
                                    catalog = tagCatalog,
                                    observedTags = observedTags,
                                    onRefreshCatalog = tagCatalogViewModel::refresh,
                                    listState = interestsListState
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}