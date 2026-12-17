package io.github.atipurde.devradar.ui.interests

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.atipurde.devradar.ui.theme.DevRadarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InterestsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun searchFindsDownloadedTagAndSelectsItsCanonicalName() {
        var selected: String? = null
        compose.setContent {
            DevRadarTheme {
                InterestsScreen(
                    selectedInterests = emptySet(),
                    customInterests = emptySet(),
                    onInterestToggle = { selected = it },
                    onAddCustomInterest = {},
                    onRemoveCustomInterest = {},
                    catalog = TagCatalogUiState(tags = listOf("rust", "kubernetes"))
                )
            }
        }
        compose.onNodeWithText("Tags suchen").performTextInput("#KUBER")
        scrollToTag("kubernetes")
        compose.onNodeWithText("#kubernetes").performClick()
        compose.runOnIdle { assertEquals("kubernetes", selected) }
    }

    @Test
    fun selectedAndObservedTagsRemainAvailableOutsideApiCatalog() {
        compose.setContent {
            DevRadarTheme {
                InterestsScreen(
                    selectedInterests = setOf("mysavedtag"),
                    customInterests = emptySet(),
                    onInterestToggle = {},
                    onAddCustomInterest = {},
                    onRemoveCustomInterest = {},
                    observedTags = setOf("fromarticle"),
                    catalog = TagCatalogUiState(tags = listOf("kotlin"))
                )
            }
        }
        compose.onNodeWithText("Tags suchen").performTextInput("fromarticle")
        scrollToTag("fromarticle")
        compose.onNodeWithText("#fromarticle").assertIsDisplayed()

        compose.onNodeWithText("Tags suchen").performScrollTo().performTextReplacement("")
        compose.onNodeWithText("Nur ausgewählte").performScrollTo().performClick()
        scrollToTag("mysavedtag")
        compose.onNodeWithText("#mysavedtag").assertIsDisplayed()
    }

    @Test
    fun customTagsCanBeAddedRemovedAndAreNotDuplicated() {
        val custom = mutableStateOf(setOf("kotlin"))
        var added: String? = null
        var removed: String? = null
        compose.setContent {
            DevRadarTheme {
                InterestsScreen(
                    selectedInterests = custom.value,
                    customInterests = custom.value,
                    onInterestToggle = {},
                    onAddCustomInterest = { added = it },
                    onRemoveCustomInterest = { removed = it },
                    catalog = TagCatalogUiState(tags = listOf("kotlin"))
                )
            }
        }
        compose.onNodeWithText("Tags suchen").performTextInput("kotlin")
        scrollToTag("kotlin")
        compose.onAllNodesWithText("#kotlin").assertCountEquals(1)
        compose.onNodeWithText("Entfernen").performClick()
        compose.runOnIdle { assertEquals("kotlin", removed) }

        compose.onNodeWithText("Tags suchen").performScrollTo().performTextReplacement("#MyNewTag")
        compose.onNodeWithText("#mynewtag als eigenen Tag hinzufügen").performClick()
        compose.runOnIdle { assertEquals("mynewtag", added) }
    }

    @Test
    fun failedCatalogRefreshKeepsOptionsUsableAndOffersRetry() {
        var retries = 0
        compose.setContent {
            DevRadarTheme {
                InterestsScreen(
                    selectedInterests = emptySet(),
                    customInterests = emptySet(),
                    onInterestToggle = {},
                    onAddCustomInterest = {},
                    onRemoveCustomInterest = {},
                    catalog = TagCatalogUiState(
                        tags = listOf("cachedtag"),
                        error = TagCatalogError.NETWORK
                    ),
                    onRefreshCatalog = { retries++ }
                )
            }
        }
        compose.onNodeWithText("Erneut versuchen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
        scrollToTag("cachedtag")
        compose.onNodeWithText("#cachedtag").assertIsDisplayed()
    }

    @Test
    fun querySurvivesStateRestoration() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            DevRadarTheme {
                InterestsScreen(
                    selectedInterests = emptySet(),
                    customInterests = emptySet(),
                    onInterestToggle = {},
                    onAddCustomInterest = {},
                    onRemoveCustomInterest = {},
                    catalog = TagCatalogUiState(tags = listOf("rust"))
                )
            }
        }
        compose.onNodeWithText("Tags suchen").performTextInput("rust")
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("rust").assertIsDisplayed()
        scrollToTag("rust")
        compose.onNodeWithText("#rust").assertIsDisplayed()
    }

    private fun scrollToTag(tag: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("#$tag"))
    }
}
