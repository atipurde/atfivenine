package io.github.atipurde.devradar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.atipurde.devradar.R
import io.github.atipurde.devradar.data.remote.DevToArticleDto

@Composable
fun ArticleCard(
    article: DevToArticleDto,
    isBookmarked: Boolean,
    onOpenArticle: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
    bookmarkEnabled: Boolean = true
) {
    Card(
        onClick = onOpenArticle,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = article.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                IconToggleButton(
                    checked = isBookmarked,
                    onCheckedChange = { onToggleBookmark() },
                    enabled = bookmarkEnabled
                ) {
                    Icon(
                        painter = painterResource(
                            if (isBookmarked) R.drawable.ic_bookmark_filled
                            else R.drawable.ic_bookmark_outline
                        ),
                        contentDescription = stringResource(
                            if (isBookmarked) R.string.bookmark_remove
                            else R.string.bookmark_save,
                            article.title
                        )
                    )
                }
            }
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
