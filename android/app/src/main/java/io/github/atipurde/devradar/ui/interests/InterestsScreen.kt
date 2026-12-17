package io.github.atipurde.devradar.ui.interests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.atipurde.devradar.R
import java.util.Locale
import kotlinx.coroutines.launch

private val suggestedInterests = mapOf(
    "android" to "Android",
    "kotlin" to "Kotlin",
    "webdev" to "Webentwicklung",
    "ai" to "Künstliche Intelligenz",
    "security" to "IT-Sicherheit",
    "cloud" to "Cloud",
    "database" to "Datenbanken",
    "devops" to "DevOps"
)

@Composable
fun InterestsScreen(
    selectedInterests: Set<String>,
    customInterests: Set<String>,
    onInterestToggle: (String) -> Unit,
    onAddCustomInterest: (String) -> Unit,
    onRemoveCustomInterest: (String) -> Unit,
    modifier: Modifier = Modifier,
    catalog: TagCatalogUiState = TagCatalogUiState(),
    observedTags: Set<String> = emptySet(),
    onRefreshCatalog: () -> Unit = {},
    listState: LazyListState = rememberLazyListState()
) {
    val scope = rememberCoroutineScope()
    var tagInput by rememberSaveable { mutableStateOf("") }
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    val query = tagInput.trim().removePrefix("#").lowercase(Locale.ROOT)
    val availableTags = remember(catalog.tags, observedTags, selectedInterests, customInterests) {
        (suggestedInterests.keys + catalog.tags + observedTags + selectedInterests + customInterests)
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
    val matchingTags = remember(availableTags, query, selectedOnly, selectedInterests) {
        availableTags.filter { tag ->
            (!selectedOnly || tag in selectedInterests) &&
                (tag.contains(query) || suggestedInterests[tag]?.contains(query, ignoreCase = true) == true)
        }
    }
    val validCustomTag = query.matches(Regex("[a-z0-9]+"))
    val canAddTag = validCustomTag && query !in availableTags

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "header") {
            Text(
                text = stringResource(R.string.interests_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = stringResource(R.string.interests_description),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = stringResource(R.string.interests_selected_count, selectedInterests.size),
                style = MaterialTheme.typography.labelLarge
            )
        }

        item(key = "search") {
            OutlinedTextField(
                value = tagInput,
                onValueChange = {
                    tagInput = it
                    scope.launch { listState.scrollToItem(0) }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.tags_search)) },
                supportingText = {
                    Text(stringResource(
                        if (query.isNotEmpty() && !validCustomTag) R.string.tags_invalid_custom
                        else R.string.tags_search_hint
                    ))
                },
                singleLine = true
            )
            if (canAddTag) {
                TextButton(
                    onClick = {
                        onAddCustomInterest(query)
                        tagInput = ""
                        scope.launch { listState.scrollToItem(0) }
                    }
                ) {
                    Text(stringResource(R.string.tags_add_custom, query))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedOnly,
                    onClick = {
                        selectedOnly = !selectedOnly
                        scope.launch { listState.scrollToItem(0) }
                    },
                    label = { Text(stringResource(R.string.tags_selected_only)) }
                )
                TextButton(onClick = onRefreshCatalog, enabled = !catalog.isLoading) {
                    Text(stringResource(R.string.tags_refresh))
                }
            }
        }

        item(key = "catalog_status") {
            Text(
                text = stringResource(R.string.tags_catalog_count, catalog.tags.size),
                style = MaterialTheme.typography.labelLarge
            )
            if (catalog.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.tags_loading))
            }
            catalog.error?.let { error ->
                Text(
                    text = stringResource(when (error) {
                        TagCatalogError.NETWORK -> R.string.tags_network_error
                        TagCatalogError.INVALID_DATA -> R.string.tags_data_error
                        TagCatalogError.CACHE -> R.string.tags_cache_error
                    }),
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = onRefreshCatalog) {
                    Text(stringResource(R.string.feed_retry))
                }
            }
            Text(
                text = stringResource(R.string.tags_catalog_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (matchingTags.isEmpty()) {
            item(key = "no_matches") {
                Text(stringResource(R.string.tags_no_matches))
            }
        }

        items(matchingTags, key = { "tag:$it" }, contentType = { "tag" }) { tag ->
            val selected = tag in selectedInterests
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .toggleable(
                            value = selected,
                            role = Role.Checkbox,
                            onValueChange = { onInterestToggle(tag) }
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = selected, onCheckedChange = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        suggestedInterests[tag]?.let { label ->
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                        Text("#$tag", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (tag in customInterests) {
                    TextButton(onClick = { onRemoveCustomInterest(tag) }) {
                        Text(stringResource(R.string.tags_remove_custom))
                    }
                }
            }
        }
    }
}
