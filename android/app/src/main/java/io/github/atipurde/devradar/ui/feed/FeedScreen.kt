package io.github.atipurde.devradar.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.atipurde.devradar.R
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import io.github.atipurde.devradar.ui.theme.DevRadarTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: FeedUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenArticle: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        PullToRefreshBox(
            isRefreshing = uiState.isLoading && uiState.articles.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.feed_title),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = stringResource(R.string.feed_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onRefresh,
                            enabled = !uiState.isLoading && !uiState.isLoadingMore
                        ) {
                            Text(stringResource(R.string.feed_refresh))
                        }
                    }
                }

                if (uiState.articles.isEmpty()) {
                    item(key = "status") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            when {
                                uiState.isLoading -> {
                                    CircularProgressIndicator()
                                    Text(stringResource(R.string.feed_loading))
                                }

                                uiState.refreshError != null -> {
                                    FeedErrorMessage(uiState.refreshError, onRefresh)
                                }

                                else -> Text(stringResource(R.string.feed_empty))
                            }
                        }
                    }
                } else {
                    if (uiState.refreshError != null) {
                        item(key = "refresh_error") {
                            FeedErrorMessage(uiState.refreshError, onRefresh)
                        }
                    }
                    items(
                        items = uiState.articles,
                        key = { it.id },
                        contentType = { "article" }
                    ) { article ->
                        ArticleCard(article = article, onClick = { onOpenArticle(article.url) })
                    }
                    item(key = "footer") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                uiState.isLoadingMore -> CircularProgressIndicator()
                                uiState.loadMoreError != null ->
                                    FeedErrorMessage(uiState.loadMoreError, onLoadMore)

                                uiState.hasMore -> TextButton(
                                    onClick = onLoadMore,
                                    enabled = !uiState.isLoading && uiState.refreshError == null
                                ) {
                                    Text(stringResource(R.string.feed_load_more))
                                }

                                else -> Text(
                                    text = stringResource(R.string.feed_end),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleCard(article: DevToArticleDto, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = article.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            article.description?.takeIf { it.isNotBlank() }?.let { description ->
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (article.tags.isNotEmpty()) {
                Text(
                    text = article.tags.joinToString("  ") { "#$it" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = stringResource(R.string.feed_open_article),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun FeedErrorMessage(error: FeedError, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(
                when (error) {
                    FeedError.NETWORK -> R.string.feed_network_error
                    FeedError.INVALID_DATA -> R.string.feed_data_error
                }
            ),
            color = MaterialTheme.colorScheme.error
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.feed_retry))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FeedScreenPreview() {
    DevRadarTheme {
        FeedScreen(
            uiState = FeedUiState(
                articles = listOf(
                    DevToArticleDto(
                        id = 1,
                        title = "Was gibt es Neues in Kotlin?",
                        url = "https://dev.to",
                        tags = listOf("kotlin", "android"),
                        description = "Neue Werkzeuge und praktische Tipps für deinen Android-Alltag."
                    )
                ),
                isLoading = false,
                hasMore = true
            ),
            onRefresh = {},
            onLoadMore = {},
            onOpenArticle = {}
        )
    }
}