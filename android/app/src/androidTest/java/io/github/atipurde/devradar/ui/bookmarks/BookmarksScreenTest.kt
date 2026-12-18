package io.github.atipurde.devradar.ui.bookmarks

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.atipurde.devradar.R
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import io.github.atipurde.devradar.ui.theme.DevRadarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookmarksScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun loadingAndEmptyStatesExplainWhatToDo() {
        val state = mutableStateOf(BookmarksUiState())
        compose.setContent {
            DevRadarTheme {
                BookmarksScreen(state.value, {}, {}, {})
            }
        }
        compose.onNodeWithText("Lesezeichen werden geladen …").assertIsDisplayed()
        compose.runOnIdle { state.value = BookmarksUiState(isLoading = false) }
        compose.onNodeWithText(compose.activity.getString(R.string.bookmarks_empty)).assertIsDisplayed()
    }

    @Test
    fun savedArticleCanBeOpenedAndRemovedFromTheList() {
        var opened: String? = null
        val state = mutableStateOf(BookmarksUiState(articles = listOf(article), isLoading = false))
        compose.setContent {
            DevRadarTheme {
                BookmarksScreen(
                    uiState = state.value,
                    onOpenArticle = { opened = it },
                    onToggleBookmark = { selected ->
                        state.value = state.value.copy(articles = state.value.articles.filterNot { it.id == selected.id })
                    },
                    onRetry = {}
                )
            }
        }
        compose.onNodeWithText("Saved article").performClick()
        compose.runOnIdle { assertEquals(article.url, opened) }
        compose.onNodeWithContentDescription("Lesezeichen für Saved article entfernen").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.bookmarks_empty)).assertIsDisplayed()
        compose.onNodeWithText("0 Artikel gespeichert").assertIsDisplayed()
    }

    @Test
    fun failedReadKeepsArticleVisibleButDisablesRemovalAndOffersRetry() {
        var retries = 0
        compose.setContent {
            DevRadarTheme {
                BookmarksScreen(
                    uiState = BookmarksUiState(
                        articles = listOf(article),
                        isLoading = false,
                        loadError = BookmarksLoadError.STORAGE
                    ),
                    onOpenArticle = {},
                    onToggleBookmark = {},
                    onRetry = { retries++ }
                )
            }
        }
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.onNodeWithText("Saved article").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Lesezeichen für Saved article entfernen").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun failedSaveOffersRetryWithoutRemovingTheArticle() {
        var retries = 0
        compose.setContent {
            DevRadarTheme {
                BookmarksScreen(
                    uiState = BookmarksUiState(articles = listOf(article), isLoading = false, saveFailed = true),
                    onOpenArticle = {},
                    onToggleBookmark = {},
                    onRetry = { retries++ }
                )
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.bookmarks_save_error)).assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.onNodeWithText("Saved article").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    private val article = DevToArticleDto(1, "Saved article", "https://dev.to/saved", listOf("kotlin"))
}
