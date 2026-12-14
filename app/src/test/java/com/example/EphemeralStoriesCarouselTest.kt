package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.example.data.local.entities.StoryEntity
import com.example.ui.components.EphemeralStoriesCarousel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EphemeralStoriesCarouselTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun horizontalCarouselFiltersExpiredStoriesAndScrollsToLaterAvatars() {
        val now = System.currentTimeMillis()
        val stories = listOf(
            StoryEntity(
                id = "expired_1",
                authorId = "u0",
                authorName = "منتهية",
                authorAvatar = "",
                mediaUrl = "",
                caption = "Expired",
                isBusiness = false,
                createdAt = now - (26L * 3_600_000L),
                expiresAt = now - (2L * 3_600_000L)
            ),
            StoryEntity(
                id = "active_1",
                authorId = "u1",
                authorName = "كريم علي",
                authorAvatar = "https://example.com/a1.jpg",
                mediaUrl = "",
                caption = "Active 1",
                isBusiness = false,
                createdAt = now - 3_600_000L,
                expiresAt = now + (23L * 3_600_000L)
            ),
            StoryEntity(
                id = "active_2",
                authorId = "u2",
                authorName = "سارة منصور",
                authorAvatar = "https://example.com/a2.jpg",
                mediaUrl = "",
                caption = "Active 2",
                isBusiness = true,
                createdAt = now - 7_200_000L,
                expiresAt = now + (22L * 3_600_000L),
                musicTitle = "Track"
            ),
            StoryEntity(
                id = "active_3",
                authorId = "u3",
                authorName = "أمين بوعلام",
                authorAvatar = "",
                mediaUrl = "https://example.com/m3.jpg",
                caption = "Active 3",
                isBusiness = false,
                createdAt = now - 1_800_000L,
                expiresAt = now + (2L * 3_600_000L)
            ),
            StoryEntity(
                id = "active_4",
                authorId = "u4",
                authorName = "نور الهدى",
                authorAvatar = "",
                mediaUrl = "",
                caption = "Active 4",
                isBusiness = false,
                createdAt = now - 600_000L,
                expiresAt = now + (23L * 3_600_000L)
            )
        )

        var clickedOriginalIndex = -1
        var addClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralStoriesCarousel(
                    stories = stories,
                    currentUserAvatar = "https://example.com/me.jpg",
                    viewedStoryIds = setOf("active_1"),
                    onStoryClick = { clickedOriginalIndex = it },
                    onAddStoryClick = { addClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("stories_tray_container").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_story_avatar_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_avatar_expired_1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("stories_horizontal_tray")
            .performScrollToNode(hasTestTag("story_avatar_active_1"))
        composeTestRule.onNodeWithTag("story_avatar_active_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("4 قصص").assertIsDisplayed()

        composeTestRule.onNodeWithTag("stories_horizontal_tray")
            .performScrollToNode(hasTestTag("story_avatar_active_4"))
        composeTestRule.onNodeWithTag("story_avatar_active_4").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_avatar_active_4").performClick()
        assertEquals(4, clickedOriginalIndex)

        composeTestRule.onNodeWithTag("stories_horizontal_tray")
            .performScrollToNode(hasTestTag("add_story_avatar_button"))
        composeTestRule.onNodeWithTag("add_story_avatar_button").performClick()
        assertTrue(addClicked)
    }

    @Test
    fun emptyCarouselShowsAddPrompt() {
        var promptClicked = false
        composeTestRule.setContent {
            MaterialTheme {
                EphemeralStoriesCarousel(
                    stories = emptyList(),
                    onStoryClick = {},
                    onAddStoryClick = { promptClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("empty_stories_prompt").assertIsDisplayed()
        composeTestRule.onNodeWithTag("empty_stories_prompt").performClick()
        assertTrue(promptClicked)
    }

    @Test
    fun unviewedStoryShowsAnimatedGradientRingAndTransitionsToViewedOnClick() {
        val now = System.currentTimeMillis()
        val stories = listOf(
            StoryEntity(
                id = "viewed_story",
                authorId = "u1",
                authorName = "كريم علي",
                authorAvatar = "",
                mediaUrl = "",
                caption = "Viewed",
                isBusiness = false,
                createdAt = now - 3_600_000L,
                expiresAt = now + (20L * 3_600_000L)
            ),
            StoryEntity(
                id = "unviewed_story",
                authorId = "u2",
                authorName = "سارة منصور",
                authorAvatar = "",
                mediaUrl = "",
                caption = "Unviewed",
                isBusiness = true,
                createdAt = now - 1_800_000L,
                expiresAt = now + (22L * 3_600_000L)
            )
        )

        composeTestRule.setContent {
            var viewedIds by remember { mutableStateOf(setOf("viewed_story")) }
            MaterialTheme {
                EphemeralStoriesCarousel(
                    stories = stories,
                    viewedStoryIds = viewedIds,
                    onStoryClick = { index ->
                        viewedIds = viewedIds + stories[index].id
                    },
                    onAddStoryClick = {}
                )
            }
        }

        val unviewedMatcher = SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            "قصة غير مشاهدة"
        )
        val viewedMatcher = SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            "تمت المشاهدة"
        )

        composeTestRule.onNodeWithTag("story_ring_viewed_story", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(viewedMatcher)

        composeTestRule.onNodeWithTag("story_ring_unviewed_story", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(unviewedMatcher)

        composeTestRule.onNodeWithTag("story_avatar_unviewed_story").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("story_ring_unviewed_story", useUnmergedTree = true)
            .assert(viewedMatcher)
    }

    @Test
    fun storiesShowElapsedTimeSincePostedAndNoExpiryCountdownUi() {
        val now = System.currentTimeMillis()
        assertEquals("الآن", com.example.ui.components.formatStoryTimeAgo(now - 20_000L, now))
        assertEquals("منذ 15د", com.example.ui.components.formatStoryTimeAgo(now - (15L * 60_000L), now))
        assertEquals("منذ 3س", com.example.ui.components.formatStoryTimeAgo(now - (3L * 3_600_000L), now))

        val story = StoryEntity(
            id = "posted_story",
            authorId = "u1",
            authorName = "أمين",
            authorAvatar = "",
            mediaUrl = "",
            caption = "Instagram Style Story",
            isBusiness = true,
            createdAt = now - (2L * 3_600_000L),
            expiresAt = now + (22L * 3_600_000L)
        )

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralStoriesCarousel(
                    stories = listOf(story),
                    onStoryClick = {},
                    onAddStoryClick = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("story_time_ago_posted_story", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("منذ 2س", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("stories_countdown_panel").assertDoesNotExist()
        composeTestRule.onNodeWithTag("story_countdown_bar_posted_story", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun fullScreenStoryViewerDisplaysPostedTimeAgoAndNoCountdownOverlay() {
        val now = System.currentTimeMillis()
        val story = StoryEntity(
            id = "viewer_story",
            authorId = "u1",
            authorName = "سارة",
            authorAvatar = "",
            mediaUrl = "",
            caption = "قصة مع فلاتر وموسيقى",
            isBusiness = true,
            createdAt = now - (45L * 60_000L),
            expiresAt = now + (23L * 3_600_000L)
        )

        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.components.FullScreenStoryViewer(
                    stories = listOf(story),
                    initialIndex = 0,
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("story_posted_time_ago").assertIsDisplayed()
        composeTestRule.onNodeWithText("منذ 45د").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_countdown_timer_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("viewer_expiry_progress_bar").assertDoesNotExist()
    }
}
