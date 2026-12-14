package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.repository.AuthState
import com.example.ui.screens.ActiveRoomView
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.SmartSearchScreen
import com.example.ui.viewmodel.EmailVerificationUiState
import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndCleanUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun authScreenRendersCleanIzexsLoginLayoutWithoutLegacyBranding() {
        var submittedIdentifier = ""
        var submittedPassword = ""

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    onGoogleSignIn = {},
                    onPasswordSignIn = { id, pass ->
                        submittedIdentifier = id
                        submittedPassword = pass
                    },
                    onToggleTheme = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("تسجيل الدخول إلى LAIT PRO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_identifier_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_password_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_submit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("link_to_forgot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_signin_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("link_to_register")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("LAIT PRO")
            .performScrollTo()
            .assertIsDisplayed()

        // Ensure legacy branding is completely absent
        composeTestRule.onNodeWithText("Instagram", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Meta", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("by laziri", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("فيسبوك", substring = true).assertDoesNotExist()

        // Verify password sign-in callback
        composeTestRule.onNodeWithTag("login_identifier_input")
            .performScrollTo()
            .performTextInput("amine@litpro.dz")
        composeTestRule.onNodeWithTag("login_password_input")
            .performScrollTo()
            .performTextInput("secret123")
        composeTestRule.onNodeWithTag("login_submit_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("amine@litpro.dz", submittedIdentifier)
        assertEquals("secret123", submittedPassword)
    }

    @Test
    fun feedScreenEmptyStateShowsCleanSocialMessageWithoutBusinessPrompt() {
        composeTestRule.setContent {
            MaterialTheme {
                FeedScreen(
                    posts = emptyList(),
                    stories = emptyList(),
                    craftsmen = emptyList(),
                    projects = emptyList(),
                    jobs = emptyList(),
                    allUsers = emptyList(),
                    followingUserIds = emptySet(),
                    onToggleLike = { _, _ -> },
                    onOpenChatWithUser = {},
                    onSendVoiceToWorker = {},
                    onToggleFollowUser = {},
                    onBlockUser = {},
                    onToggleWorkerAvailability = {},
                    onSubmitProposal = {},
                    onApplyToJob = {},
                    onToggleSaveJob = {},
                    onCreatePost = { _, _, _, _ -> },
                    onPostStory = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onDeleteStory = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("لا توجد منشورات حالياً").assertIsDisplayed()
        composeTestRule.onNodeWithText("التبديل للأعمال", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("لا توجد منشورات أعمال", substring = true).assertDoesNotExist()
    }

    @Test
    fun smartSearchScreenShowsSocialPostsAndPeopleExploreTabs() {
        val samplePost = SocialPostEntity(
            id = "p1",
            authorId = "u1",
            authorName = "ياسمين",
            authorHandle = "@yasmine",
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = "غروب جميل في تيبازة",
            wilaya = "تيبازة",
            timestamp = System.currentTimeMillis()
        )
        val sampleUser = UserProfileEntity(
            id = "u1",
            name = "ياسمين",
            handle = "@yasmine",
            wilaya = "تيبازة"
        )

        composeTestRule.setContent {
            MaterialTheme {
                SmartSearchScreen(
                    onOpenChat = {},
                    onBack = {},
                    posts = listOf(samplePost),
                    users = listOf(sampleUser)
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("بحث في LAIT PRO...").assertIsDisplayed()
        composeTestRule.onNodeWithText("صور ومنشورات").assertIsDisplayed()
        composeTestRule.onNodeWithText("حسابات").assertIsDisplayed()
        composeTestRule.onNodeWithText("غروب جميل في تيبازة").assertIsDisplayed()
    }

    @Test
    fun authScreenEmailVerificationPanelValidatesAndSubmitsSixDigitCode() {
        var verifiedCodeSubmitted = ""
        var checkLinkClicked = false
        var cancelClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    onGoogleSignIn = {},
                    onToggleTheme = {},
                    isEmailVerificationRequired = true,
                    verificationEmail = "yasmine@litpro.dz",
                    emailVerificationState = EmailVerificationUiState.Idle,
                    onVerifyEmailCode = { verifiedCodeSubmitted = it },
                    onCheckEmailVerified = { checkLinkClicked = true },
                    onCancelEmailVerification = { cancelClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("email_verification_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_verify_code_input")
            .performScrollTo()
            .performTextInput("482910")
        composeTestRule.onNodeWithTag("verify_email_code_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("482910", verifiedCodeSubmitted)

        composeTestRule.onNodeWithTag("check_email_verified_button")
            .performScrollTo()
            .performClick()
        assertTrue(checkLinkClicked)

        composeTestRule.onNodeWithTag("cancel_email_verification_button")
            .performScrollTo()
            .performClick()
        assertTrue(cancelClicked)
    }

    @Test
    fun newAccountMessagesScreenStartsEmptyAndOpensVoiceRoomsTab() {
        val discoverablePeer = UserProfileEntity(
            id = "peer_stranger_1",
            name = "مراد بن علي",
            handle = "@mourad",
            wilaya = "وهران"
        )
        val liveRoom = VoiceRoomEntity(
            id = "room_1",
            title = "غرفة تقنية",
            topic = "Android & Kotlin",
            hostId = "peer_stranger_1",
            hostName = "مراد بن علي",
            hostAvatar = "",
            hostBadge = "BUSINESS",
            speakersCount = 1,
            listenersCount = 3,
            isLive = true,
            region = "وهران",
            pitchGoal = "مناقشة تطبيقات Android"
        )
        var joinedRoomId = ""

        composeTestRule.setContent {
            MaterialTheme {
                MessagesScreen(
                    peers = listOf(discoverablePeer),
                    onSelectPeer = {},
                    allMessages = emptyList(),
                    currentUserId = "brand_new_user",
                    onBack = {},
                    voiceRooms = listOf(liveRoom),
                    onJoinVoiceRoom = { joinedRoomId = it.id }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("messages_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithText("مراد بن علي").assertDoesNotExist()

        Shadows.shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeTestRule.onNodeWithTag("messages_voice_rooms_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("غرفة تقنية").performClick()
        composeTestRule.waitForIdle()
        assertEquals("room_1", joinedRoomId)
    }

    @Test
    fun activeRoomViewDisplaysRealHostAndNoHardcodedMockSpeakers() {
        val room = VoiceRoomEntity(
            id = "room_live_1",
            title = "نقاش مفتوح",
            topic = "التقنية",
            hostId = "host_1",
            hostName = "سارة لعمري",
            hostAvatar = "",
            hostBadge = "INVESTOR",
            speakersCount = 1,
            listenersCount = 0,
            isLive = true,
            region = "الجزائر",
            pitchGoal = "دردشة تقنية مباشرة"
        )
        composeTestRule.setContent {
            MaterialTheme {
                ActiveRoomView(
                    room = room,
                    isMicMuted = true,
                    isHandRaised = false,
                    investmentInterestCount = 0,
                    isSpeakerphoneEnabled = true,
                    isBroadcaster = false,
                    currentUserId = "user_2",
                    currentUserName = "طارق منصوري",
                    raisedHandsList = emptyList(),
                    stageSpeakersList = emptyList(),
                    remoteUsers = emptySet(),
                    roomMessagesList = emptyList(),
                    activeSpeakingUids = emptySet(),
                    speakerVolumes = emptyMap(),
                    connectionError = null,
                    onToggleMic = {},
                    onToggleSpeakerphone = {},
                    onToggleHandRaise = {},
                    onSignalInterest = {},
                    onLeaveRoom = {},
                    onAcceptHandRaise = {},
                    onLowerHand = {},
                    onSendChatMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("سارة لعمري").assertIsDisplayed()
        composeTestRule.onNodeWithText("Karim Benali").assertDoesNotExist()
        composeTestRule.onNodeWithText("Amine Khelil").assertDoesNotExist()
    }
}
