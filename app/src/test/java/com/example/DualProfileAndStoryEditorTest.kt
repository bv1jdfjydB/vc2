package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.entities.StoryEntity
import com.example.data.model.ProfileMode
import com.example.ui.components.DualProfileSwitcherHeader
import com.example.ui.components.FullScreenStoryViewer
import com.example.ui.components.StoryFontStyle
import com.example.ui.components.StoryMusicOverlayWidget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DualProfileAndStoryEditorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun dualProfileSwitcherTogglesBetweenPersonalAndBusinessModes() {
        var latestMode = ProfileMode.SOCIAL

        composeTestRule.setContent {
            var currentMode by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(ProfileMode.SOCIAL)
            }
            MaterialTheme {
                DualProfileSwitcherHeader(
                    activeMode = currentMode,
                    onSwitchMode = {
                        currentMode = it
                        latestMode = it
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("dual_profile_switcher").assertIsDisplayed()
        composeTestRule.onNodeWithTag("switcher_business_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ProfileMode.BUSINESS, latestMode)

        composeTestRule.onNodeWithTag("switcher_personal_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ProfileMode.SOCIAL, latestMode)
    }

    @Test
    fun storyMusicOverlayDisplaysLyricsWithSelectedFontStyle() {
        composeTestRule.setContent {
            MaterialTheme {
                StoryMusicOverlayWidget(
                    title = "Sahra Track",
                    artist = "Izem Studio",
                    showLyrics = true,
                    lyricsText = "سطر غنائي تجريبي",
                    fontStyle = StoryFontStyle.NEON,
                    accentColor = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                    isPlaying = false
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("سطر غنائي تجريبي").assertIsDisplayed()
    }

    @Test
    fun storyViewerHidesMusicStickerWhenShowMusicStickerIsFalse() {
        val now = System.currentTimeMillis()
        val hiddenStickerStory = StoryEntity(
            id = "story_hidden_music",
            authorId = "u1",
            authorName = "Karim",
            authorAvatar = "",
            mediaUrl = "",
            caption = "قصة بصوت بالخلفية فقط",
            isBusiness = false,
            createdAt = now - 60_000L,
            expiresAt = now + 86_000_000L,
            musicTitle = "Hidden Track",
            musicArtist = "Artist",
            musicUri = "",
            showMusicSticker = false,
            showMusicLyrics = true,
            musicLyrics = "لن يظهر على الشاشة",
            fontStyleId = StoryFontStyle.EDITORIAL.id
        )

        composeTestRule.setContent {
            MaterialTheme {
                FullScreenStoryViewer(
                    stories = listOf(hiddenStickerStory),
                    initialIndex = 0,
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("viewer_music_sticker").assertDoesNotExist()
        composeTestRule.onNodeWithText("قصة بصوت بالخلفية فقط").assertIsDisplayed()
    }

    @Test
    fun settingsScreenContainsBusinessHubAndWholesaleMarket() {
        var latestMode = ProfileMode.SOCIAL
        composeTestRule.setContent {
            MaterialTheme {
                com.example.ui.screens.SettingsScreen(
                    onNavigateBack = {},
                    activeProfileMode = ProfileMode.SOCIAL,
                    onSwitchProfileMode = { latestMode = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("menu_item_business_hub")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_wholesale_market")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_item_business_hub")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_dual_switcher_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_card_business_btn").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ProfileMode.BUSINESS, latestMode)
    }

    @Test
    fun profileHeaderSwitcherTransitionsBetweenPersonalAndBusinessModes() {
        var latestMode = ProfileMode.SOCIAL

        composeTestRule.setContent {
            var currentMode by remember { mutableStateOf(ProfileMode.SOCIAL) }
            MaterialTheme {
                com.example.ui.screens.ProfileScreen(
                    user = com.example.data.local.entities.UserProfileEntity(
                        id = "u_header_test",
                        name = "كريم بن علي",
                        handle = "@karim",
                        isProfileCompleted = true
                    ),
                    activeMode = currentMode,
                    onSwitchProfileMode = { target ->
                        currentMode = target
                        latestMode = target
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("profile_header_mode_switcher").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_header_mode_summary").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("switcher_business_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ProfileMode.BUSINESS, latestMode)

        composeTestRule.onNodeWithTag("switcher_personal_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(ProfileMode.SOCIAL, latestMode)
    }
}
