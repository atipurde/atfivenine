package io.github.atipurde.devradar.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.bookmarksDataStore by preferencesDataStore(name = "bookmarks")
private val articlesKey = stringPreferencesKey("articles_v1")

class BookmarksRepository(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.bookmarksDataStore)

    private val json = Json { ignoreUnknownKeys = true }

    val articles: Flow<List<DevToArticleDto>> = dataStore.data
        .map { preferences -> decode(preferences[articlesKey]) }
        .flowOn(Dispatchers.IO)

    // Store article previews as well as IDs so bookmarks remain visible without
    // refetching the feed. DataStore serializes read/modify/write transactions.
    suspend fun setBookmarked(article: DevToArticleDto, bookmarked: Boolean) {
        dataStore.edit { preferences ->
            val remaining = decode(preferences[articlesKey]).filterNot { it.id == article.id }
            val updated = if (bookmarked) listOf(article) + remaining else remaining
            preferences[articlesKey] = json.encodeToString(updated)
        }
    }

    private fun decode(value: String?): List<DevToArticleDto> =
        value?.let { json.decodeFromString<List<DevToArticleDto>>(it).distinctBy { it.id } }
            ?: emptyList()
}
