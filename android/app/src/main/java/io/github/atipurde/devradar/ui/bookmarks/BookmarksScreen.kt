package io.github.atipurde.devradar.ui.bookmarks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.atipurde.devradar.R
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import io.github.atipurde.devradar.ui.components.ArticleCard

@Composable
fun BookmarksScreen(
    uiState: BookmarksUiState,
    onOpenArticle: (String) -> Unit,
    onToggleBookmark: (DevToArticleDto) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.bookmarks_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        stringResource(R.string.bookmarks_subtitle),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (!uiState.isLoading) {
                        Text(
                            stringResource(R.string.bookmarks_count, uiState.articles.size),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
            if (uiState.isLoading) {
                item(key = "loading") {
                    Column(
                        modifier = Modifier.padding(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.bookmarks_loading))
                    }
                }
            }
            if (uiState.loadError != null || uiState.saveFailed) {
                item(key = "error") { BookmarksErrorMessage(uiState, onRetry) }
            }
            if (uiState.articles.isEmpty() && !uiState.isLoading && uiState.loadError == null) {
                item(key = "empty") { Text(stringResource(R.string.bookmarks_empty)) }
            }
            items(uiState.articles, key = { it.id }, contentType = { "article" }) { article ->
                ArticleCard(
                    article = article,
                    isBookmarked = true,
                    bookmarkEnabled = uiState.canEdit && article.id !in uiState.pendingIds,
                    onOpenArticle = { onOpenArticle(article.url) },
                    onToggleBookmark = { onToggleBookmark(article) }
                )
            }
        }
    }
}

@Composable
fun BookmarksErrorMessage(uiState: BookmarksUiState, onRetry: () -> Unit) {
    val message = when (uiState.loadError) {
        BookmarksLoadError.STORAGE -> R.string.bookmarks_load_error
        BookmarksLoadError.INVALID_DATA -> R.string.bookmarks_data_error
        null -> if (uiState.saveFailed) R.string.bookmarks_save_error else return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        TextButton(
            onClick = onRetry,
            enabled = !uiState.isLoading && uiState.pendingIds.isEmpty()
        ) {
            Text(stringResource(R.string.feed_retry))
        }
    }
}
