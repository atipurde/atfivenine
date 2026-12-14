package io.github.atipurde.devradar.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.interestsDataStore by preferencesDataStore(
    name = "interests"
)

private val selectedInterestsKey = stringSetPreferencesKey("selected_interests")
private val customInterestsKey = stringSetPreferencesKey("custom_interests")

data class StoredInterests(
    val selectedInterests: Set<String>,
    val customInterests: Set<String>
)

class InterestsRepository(context: Context) {
    private val dataStore = context.applicationContext.interestsDataStore

    val interests: Flow<StoredInterests> = dataStore.data.map { preferences ->
        StoredInterests(
            selectedInterests = preferences[selectedInterestsKey] ?: emptySet(),
            customInterests = preferences[customInterestsKey] ?: emptySet()
        )
    }

    suspend fun addCustomInterest(tag: String) {
        dataStore.edit { preferences ->
            val customInterests = preferences[customInterestsKey] ?: emptySet()
            val selectedInterests = preferences[selectedInterestsKey] ?: emptySet()

            preferences[customInterestsKey] = customInterests + tag
            preferences[selectedInterestsKey] = selectedInterests + tag
        }
    }

    suspend fun removeCustomInterest(tag: String) {
        dataStore.edit { preferences ->
            val customInterests = preferences[customInterestsKey] ?: emptySet()
            val selectedInterests = preferences[selectedInterestsKey] ?: emptySet()

            if (tag in customInterests) {
                preferences[customInterestsKey] = customInterests - tag
                preferences[selectedInterestsKey] = selectedInterests - tag
            }
        }
    }

    suspend fun toggleInterest(interestId: String) {
        dataStore.edit { preferences ->
            val selected = preferences[selectedInterestsKey] ?: emptySet()

            preferences[selectedInterestsKey] = if (interestId in selected) {
                selected - interestId
            } else {
                selected + interestId
            }
        }
    }
}