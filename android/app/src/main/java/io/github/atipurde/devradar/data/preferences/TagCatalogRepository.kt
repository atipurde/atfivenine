package io.github.atipurde.devradar.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.tagCatalogDataStore by preferencesDataStore(name = "tag_catalog")
private val tagsKey = stringSetPreferencesKey("tags")
private val updatedAtKey = longPreferencesKey("updated_at")

data class CachedTagCatalog(
    val tags: Set<String> = emptySet(),
    val updatedAtMillis: Long = 0
)

class TagCatalogRepository(context: Context) {
    private val dataStore = context.applicationContext.tagCatalogDataStore

    suspend fun read(): CachedTagCatalog {
        val preferences = dataStore.data.first()
        return CachedTagCatalog(
            tags = preferences[tagsKey] ?: emptySet(),
            updatedAtMillis = preferences[updatedAtKey] ?: 0
        )
    }

    // Only a completed scan replaces the cache, so an interrupted download keeps
    // the previous catalog available on the next app start.
    suspend fun write(catalog: CachedTagCatalog) {
        dataStore.edit { preferences ->
            preferences[tagsKey] = catalog.tags
            preferences[updatedAtKey] = catalog.updatedAtMillis
        }
    }
}
