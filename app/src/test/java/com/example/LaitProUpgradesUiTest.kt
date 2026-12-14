package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.AppNotification
import com.example.data.model.NotificationType
import com.example.data.repository.AuthState
import com.example.ui.components.EphemeralChatView
import com.example.ui.screens.AuthScreen
import com.example.ui.viewmodel.EmailVerificationUiState
import com.example.util.TransportLocationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LaitProUpgradesUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun authScreenLoginOtpChallengeShowsTwoStepHeadingAndSubmitsSixDigitCode() {
        var submittedCode = ""

        composeTestRule.setContent {
            MaterialTheme {
                AuthScreen(
                    authState = AuthState.Unauthenticated,
                    onGoogleSignIn = {},
                    onToggleTheme = {},
                    isEmailVerificationRequired = true,
                    verificationEmail = "amine@laitpro.dz",
                    verificationPurpose = "LOGIN",
                    emailVerificationState = EmailVerificationUiState.Sent("amine@laitpro.dz"),
                    onVerifyEmailCode = { submittedCode = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("email_verification_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("التحقق بخطوتين • تسجيل الدخول").assertIsDisplayed()
        composeTestRule.onNodeWithTag("email_verify_sent_banner").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("check_email_verified_button").assertCountEquals(0)

        composeTestRule.onNodeWithTag("email_verify_code_input")
            .performScrollTo()
            .performTextInput("935104")
        composeTestRule.onNodeWithTag("verify_email_code_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("935104", submittedCode)
    }

    @Test
    fun notificationsModalFiltersProfileVisitorsAndTriggersProfileAndChatActions() {
        val visitorUser = UserProfileEntity(
            id = "u_visitor",
            name = "مريم بلقاسم",
            handle = "@meriem_dz",
            wilaya = "وهران (31)",
            verificationStatus = "VERIFIED"
        )
        val otherUser = UserProfileEntity(
            id = "u_liker",
            name = "يوسف",
            handle = "@youcef",
            wilaya = "الجزائر (16)"
        )
        val notifications = listOf(
            AppNotification(
                id = "n_like_1",
                title = "يوسف",
                message = "أعجب بمنشورك",
                timeAgo = "الآن",
                type = NotificationType.POST_LIKE,
                relatedUserId = "u_liker"
            ),
            AppNotification(
                id = "n_visit_1",
                title = "مريم بلقاسم",
                message = "زارت ملفك الشخصي (@meriem_dz • وهران (31))",
                timeAgo = "منذ دقيقة",
                type = NotificationType.PROFILE_VISIT,
                relatedUserId = "u_visitor"
            )
        )

        var openedProfileUserId = ""
        var openedChatUserId = ""

        composeTestRule.setContent {
            MaterialTheme {
                NotificationsModal(
                    notifications = notifications,
                    allUsers = listOf(visitorUser, otherUser),
                    onOpenPeerProfile = { openedProfileUserId = it.id },
                    onOpenChatWithUser = { openedChatUserId = it.id },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_visitors_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notif_filter_visitors").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithTag("notification_row_n_like_1").assertCountEquals(0)
        composeTestRule.onNodeWithTag("notifications_list")
            .performScrollToNode(hasTestTag("notification_row_n_visit_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notification_row_n_visit_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("@meriem_dz • وهران (31)", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("visitor_profile_btn_n_visit_1", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("u_visitor", openedProfileUserId)

        composeTestRule.onNodeWithTag("visitor_chat_btn_n_visit_1", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("u_visitor", openedChatUserId)
    }

    @Test
    fun transportLocationHelperEncodesParsesAndResolvesWilayaCenterCoords() {
        val payload = TransportLocationHelper.encodeChatLocationPayload(
            latitude = 35.6971,
            longitude = -0.6308,
            address = "وسط مدينة وهران",
            wilaya = "وهران (31)"
        )
        val parsed = TransportLocationHelper.parseChatLocationPayload(payload)
        assertNotNull(parsed)
        assertEquals(35.6971, parsed!!.latitude, 0.001)
        assertEquals(-0.6308, parsed.longitude, 0.001)
        assertEquals("وسط مدينة وهران", parsed.address)
        assertEquals("وهران (31)", parsed.wilaya)

        val oranCoords = TransportLocationHelper.getWilayaCenterCoordinates("وهران (31)")
        assertNotNull(oranCoords)
        assertEquals(35.6971, oranCoords!!.first, 0.01)

        val constantineCoords = TransportLocationHelper.getWilayaCenterCoordinates("قسنطينة")
        assertNotNull(constantineCoords)
        assertEquals(36.3650, constantineCoords!!.first, 0.01)
    }

    @Test
    fun ephemeralChatViewRendersLocationCardAndSendsLocationViaDialog() {
        val peer = UserProfileEntity(
            id = "peer_1",
            name = "أمين بن يحيى",
            handle = "@amine",
            wilaya = "الجزائر (16)"
        )
        val now = System.currentTimeMillis()
        val existingLocMsg = EphemeralMessageEntity(
            id = "loc_1",
            senderId = "peer_1",
            senderName = "أمين بن يحيى",
            receiverId = "me",
            content = TransportLocationHelper.encodeChatLocationPayload(
                latitude = 36.7538,
                longitude = 3.0588,
                address = "ساحة أول ماي، الجزائر",
                wilaya = "الجزائر (16)"
            ),
            mediaType = "LOCATION",
            createdAt = now - 5_000L,
            expiresAt = now + 86_400_000L
        )

        var sentContent = ""
        var sentType = ""

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(existingLocMsg),
                    currentUserId = "me",
                    onSendMessage = { text, mediaType, _, _, _ ->
                        sentContent = text
                        sentType = mediaType
                    },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_location_card_loc_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("ساحة أول ماي، الجزائر", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_open_location_maps_loc_1", useUnmergedTree = true).assertIsDisplayed()

        // Open location sharing dialog via dedicated chat bar button
        composeTestRule.onNodeWithTag("chat_share_location_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_share_location_dialog").assertIsDisplayed()

        // Select Oran Wilaya & add custom landmark note
        composeTestRule.onNodeWithTag("chat_location_wilaya_chip_وهران (31)")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("chat_location_note_input")
            .performScrollTo()
            .performTextInput("قرب ميناء وهران")
        composeTestRule.onNodeWithTag("confirm_send_location_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("LOCATION", sentType)
        val parsedSent = TransportLocationHelper.parseChatLocationPayload(sentContent)
        assertNotNull(parsedSent)
        assertEquals("وهران (31)", parsedSent!!.wilaya)
        assertTrue(parsedSent.address.contains("قرب ميناء وهران"))
        assertEquals(35.6971, parsedSent.latitude, 0.01)
    }

    @Test
    fun transportLocationHelperBuildsMapsUriAndDetectsDisabledGpsImmediately() = kotlinx.coroutines.runBlocking {
        val exactUri = TransportLocationHelper.buildMapsUri(36.7538, 3.0588, "الجزائر الوسطى")
        assertEquals("geo", exactUri.scheme)
        assertTrue(exactUri.toString().contains("36.7538,3.0588"))

        val app = org.robolectric.RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        org.robolectric.Shadows.shadowOf(lm).setLocationEnabled(false)

        val res = TransportLocationHelper.fetchCurrentLocation(app)
        assertTrue(res.isFailure)
        val err = res.exceptionOrNull() as? com.example.util.LocationFetchException
        assertNotNull(err)
        assertEquals(com.example.util.LocationFailureReason.LOCATION_DISABLED, err!!.reason)
    }

    @Test
    fun chatLocationPayloadEncodesTransportPurposeAndOpensTransportRequestFromBubble() {
        val encodedPickup = TransportLocationHelper.encodeChatLocationPayload(
            latitude = 36.7538,
            longitude = 3.0588,
            address = "محطة المسافرين الخروبة",
            wilaya = "الجزائر (16)",
            purpose = com.example.util.TransportLocationPurpose.PICKUP.id
        )
        val parsed = TransportLocationHelper.parseChatLocationPayload(encodedPickup)
        assertNotNull(parsed)
        assertEquals(com.example.util.TransportLocationPurpose.PICKUP, parsed!!.resolvedPurpose)
        assertEquals("محطة المسافرين الخروبة", parsed.address)

        val peer = UserProfileEntity(id = "driver_1", name = "السائق كريم", handle = "@karim", wilaya = "الجزائر (16)")
        val now = System.currentTimeMillis()
        val locMsg = EphemeralMessageEntity(
            id = "loc_transport_1",
            senderId = "driver_1",
            senderName = "السائق كريم",
            receiverId = "me",
            content = encodedPickup,
            mediaType = "LOCATION",
            createdAt = now - 2_000L,
            expiresAt = now + 86_400_000L
        )
        var requestedPayload: com.example.util.ChatLocationPayload? = null
        var sentPayload = ""

        composeTestRule.setContent {
            MaterialTheme {
                EphemeralChatView(
                    peer = peer,
                    messages = listOf(locMsg),
                    currentUserId = "me",
                    onSendMessage = { text, _, _, _, _ -> sentPayload = text },
                    onBack = {},
                    onSelfDestruct = {},
                    onReadAndBurn = { _, _ -> },
                    onRequestTransportWithLocation = { requestedPayload = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_location_purpose_badge_loc_transport_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_nav_location_loc_transport_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_request_ride_from_location_loc_transport_1", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertNotNull(requestedPayload)
        assertEquals(36.7538, requestedPayload!!.latitude, 0.001)
        assertEquals(com.example.util.TransportLocationPurpose.PICKUP, requestedPayload!!.resolvedPurpose)

        // Open Share Location Dialog, select DROPOFF purpose and quick transport hub
        composeTestRule.onNodeWithTag("chat_share_location_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_location_purpose_DROPOFF").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("chat_location_quick_place_1").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("confirm_send_location_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val sentParsed = TransportLocationHelper.parseChatLocationPayload(sentPayload)
        assertNotNull(sentParsed)
        assertEquals(com.example.util.TransportLocationPurpose.DROPOFF, sentParsed!!.resolvedPurpose)
    }
}
