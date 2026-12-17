package io.github.atipurde.devradar.ui.feed

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.atipurde.devradar.ui.bookmarks.BookmarksUiState
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.atipurde.devradar.data.remote.DevToArticleDto
import io.github.atipurde.devradar.ui.theme.DevRadarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun loadingEmptyAndRetryStatesAreVisible() {
        val state = mutableStateOf(FeedUiState())
        var retries = 0
        compose.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = state.value,
                    onRefresh = { retries++ },
                    onLoadMore = {},
                    onOpenArticle = {}
                )
            }
        }
        compose.onNodeWithText("Artikel werden geladen …").assertIsDisplayed()

        compose.runOnIdle { state.value = FeedUiState(isLoading = false) }
        compose.onNodeWithText("Noch keine Artikel verfügbar.").assertIsDisplayed()

        compose.runOnIdle {
            state.value = FeedUiState(isLoading = false, refreshError = FeedError.NETWORK)
        }
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun articleClickReturnsUrlAndLoadMoreCallsItsAction() {
        var openedUrl: String? = null
        var loadMoreCalls = 0
        compose.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = FeedUiState(
                        articles = listOf(article(1)),
                        isLoading = false,
                        hasMore = true
                    ),
                    onRefresh = {},
                    onLoadMore = { loadMoreCalls++ },
                    onOpenArticle = { openedUrl = it }
                )
            }
        }

        compose.onNodeWithText("Article 1").performClick()
        compose.onNodeWithText("Mehr laden").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("https://dev.to/article/1", openedUrl)
            assertEquals(1, loadMoreCalls)
        }
    }

    @Test
    fun failedRefreshKeepsExistingArticleVisible() {
        compose.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = FeedUiState(
                        articles = listOf(article(1)),
                        isLoading = false,
                        refreshError = FeedError.NETWORK
                    ),
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenArticle = {}
                )
            }
        }

        compose.onNodeWithText("Erneut versuchen").assertIsDisplayed()
        compose.onNodeWithText("Article 1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun scrollPositionSurvivesStateRestoration() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = FeedUiState(
                        articles = (1..30).map(::article),
                        isLoading = false
                    ),
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenArticle = {}
                )
            }
        }

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Article 30"))
        compose.onNodeWithText("Article 30").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Article 30").assertIsDisplayed()
    }

    @Test
    fun bookmarkButtonChangesSavedStateWithoutOpeningTheArticle() {
        var openedUrl: String? = null
        var toggles = 0
        val bookmarks = mutableStateOf(BookmarksUiState(isLoading = false))
        compose.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = FeedUiState(articles = listOf(article(1)), isLoading = false),
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenArticle = { openedUrl = it },
                    bookmarks = bookmarks.value,
                    onToggleBookmark = { selected ->
                        toggles++
                        bookmarks.value = bookmarks.value.copy(
                            articles = if (bookmarks.value.articles.isEmpty()) listOf(selected) else emptyList()
                        )
                    }
                )
            }
        }
        compose.onNodeWithContentDescription("Lesezeichen für Article 1 speichern").performClick()
        compose.onNodeWithContentDescription("Lesezeichen für Article 1 entfernen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, toggles)
            assertEquals(null, openedUrl)
            assertEquals(listOf(article(1)), bookmarks.value.articles)
        }
        compose.onNodeWithContentDescription("Lesezeichen für Article 1 entfernen").performClick()
        compose.onNodeWithContentDescription("Lesezeichen für Article 1 speichern").assertIsDisplayed()
        compose.onNodeWithText("Article 1").performClick()
        compose.runOnIdle {
            assertEquals(2, toggles)
            assertEquals("https://dev.to/article/1", openedUrl)
        }
    }

    @Test
    fun bookmarkButtonIsDisabledWhileStorageLoads() {
        compose.setContent {
            DevRadarTheme {
                FeedScreen(
                    uiState = FeedUiState(articles = listOf(article(1)), isLoading = false),
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenArticle = {},
                    bookmarks = BookmarksUiState()
                )
            }
        }
        compose.onNodeWithContentDescription("Lesezeichen für Article 1 speichern").assertIsNotEnabled()
    }

    private fun article(id: Int) = DevToArticleDto(
        id = id.toLong(),
        title = "Article $id",
        url = "https://dev.to/article/$id",
        tags = listOf("kotlin")
    )
}
