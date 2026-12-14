package com.example

import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.ui.components.OpenRideRequestCard
import com.example.ui.components.TransportRideSection
import com.example.ui.components.TransportRideTrackingCard
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationProvider
import com.example.ui.screens.RideRequestScreen
import com.example.util.TransportLocationHelper
import com.example.util.TransportLocationPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransportCreateUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun createTransportSupportsInlinePhoneNumberAndSavesPassengerAccount() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        val userNoPhone = UserProfileEntity(
            id = "u_new_rider",
            name = "ياسين",
            phone = "",
            wilaya = "الجزائر (16)"
        )
        var requestedRide: TransportRide? = null
        var savedAccount: TransportAccount? = null

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    TransportRideSection(
                        currentUser = userNoPhone,
                        transportAccounts = emptyList(),
                        myTransportAccount = null,
                        myRides = emptyList(),
                        openRides = emptyList(),
                        onSaveTransportAccount = { acc, onDone ->
                            savedAccount = acc
                            onDone(Result.success(acc))
                        },
                        onToggleDriverOnline = { _, onDone -> onDone(Result.success(Unit)) },
                        onRequestRide = { ride, onDone ->
                            requestedRide = ride
                            onDone(Result.success(ride))
                        },
                        onAcceptRide = { _, onDone -> onDone(Result.success(Unit)) },
                        onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                        onOpenChatWithUser = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("transport_use_gps_button"))
        composeTestRule.onNodeWithTag("transport_use_gps_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("transport_open_map_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("transport_destination_input"))
        composeTestRule.onNodeWithTag("transport_destination_input").performTextInput("وسط المدينة")

        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("transport_phone_input"))
        composeTestRule.onNodeWithTag("transport_phone_input").performTextInput("0661223344")

        composeTestRule.onNodeWithTag("transport_ride_section")
            .performScrollToNode(hasTestTag("request_ride_button"))
        composeTestRule.onNodeWithTag("request_ride_button").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(requestedRide)
        assertEquals("0661223344", requestedRide?.passengerPhone)
        assertEquals("وسط المدينة", requestedRide?.destinationAddress)
        assertEquals("0661223344", savedAccount?.phone)
    }

    @Test
    fun rideRequestScreenValidatesEmptyDestinationAndSwapsRouteWithGpsCoordinates() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        // Seed real Robolectric GPS shadow + permission so clicking "موقعي الحالي" resolves coordinates without prompt dialog
        val shadowApp = shadowOf(context)
        shadowApp.grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gpsLocation = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 36.7538
            longitude = 3.0588
            time = System.currentTimeMillis()
        }
        shadowOf(locationManager).setLastKnownLocation(LocationManager.GPS_PROVIDER, gpsLocation)

        val user = UserProfileEntity(id = "u_gps", name = "مراد", phone = "0550998877", wilaya = "الجزائر (16)")
        var submittedRide: TransportRide? = null

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    RideRequestScreen(
                        currentUser = user,
                        transportAccounts = emptyList(),
                        myTransportAccount = null,
                        myRides = emptyList(),
                        onSaveTransportAccount = { acc, onDone -> onDone(Result.success(acc)) },
                        onRequestRide = { ride, onDone ->
                            submittedRide = ride
                            onDone(Result.success(ride))
                        },
                        onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                        onOpenChatWithUser = {},
                        onSwitchToDriverDashboard = {},
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Clicking submit with empty destination does NOT submit and shows inline validation error cleanly
        composeTestRule.onNodeWithTag("ride_request_lazy_list")
            .performScrollToNode(hasTestTag("ride_screen_submit_button"))
        composeTestRule.onNodeWithTag("ride_screen_submit_button").performClick()
        composeTestRule.waitForIdle()
        assertNull(submittedRide)

        composeTestRule.onNodeWithTag("ride_request_lazy_list")
            .performScrollToIndex(1)
        composeTestRule.onNodeWithTag("ride_screen_destination_error", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // 2. Enter destination, verify swap route toggles pickup/destination cleanly, then swap back
        composeTestRule.onNodeWithTag("ride_screen_destination_input")
            .performScrollTo()
            .performTextInput("باب الزوار")
        composeTestRule.onNodeWithTag("ride_screen_swap_route_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ride_screen_swap_route_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // 3. Tap "موقعي الحالي" -> resolves 36.7538, 3.0588 cleanly and displays pinned badge
        composeTestRule.onNodeWithTag("ride_screen_use_gps_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("ride_screen_gps_pinned_badge")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("ride_screen_gps_pinned_badge")
            .performScrollTo()
            .assertIsDisplayed()

        // 4. Submit -> carries GPS coordinates and phone number
        composeTestRule.onNodeWithTag("ride_request_lazy_list")
            .performScrollToNode(hasTestTag("ride_screen_submit_button"))
        composeTestRule.onNodeWithTag("ride_screen_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(submittedRide)
        assertEquals(36.7538, submittedRide?.pickupLat ?: 0.0, 0.001)
        assertEquals(3.0588, submittedRide?.pickupLng ?: 0.0, 0.001)
        assertEquals("0550998877", submittedRide?.passengerPhone)
        assertEquals("باب الزوار", submittedRide?.destinationAddress)
    }

    @Test
    fun openRideRequestCardDisplaysMapAndPhoneQuickActions() {
        val sampleRide = TransportRide(
            rideId = "r_map_phone",
            passengerId = "p1",
            passengerName = "سفيان",
            passengerPhone = "0770123456",
            pickupWilaya = "وهران (31)",
            pickupAddress = "ساحة أول نوفمبر",
            pickupLat = 35.6971,
            pickupLng = -0.6308,
            destinationWilaya = "وهران (31)",
            destinationAddress = "السانية",
            distanceKm = 9,
            estimatedPriceDzd = 500
        )

        composeTestRule.setContent {
            MaterialTheme {
                OpenRideRequestCard(
                    ride = sampleRide,
                    onAccept = {},
                    onChatPassenger = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_ride_map_r_map_phone").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_ride_call_r_map_phone").assertIsDisplayed()
    }

    @Test
    fun transportLocationHelperMatchesWilayasAndBuildsMapsUris() {
        assertEquals("وهران (31)", TransportLocationHelper.matchWilaya("Oran, Algeria"))
        assertEquals("الجزائر (16)", TransportLocationHelper.matchWilaya("Algiers Centre"))
        assertEquals("قسنطينة (25)", TransportLocationHelper.matchWilaya("ولاية قسنطينة"))

        val coordUri = TransportLocationHelper.buildMapsUri(36.7538, 3.0588, "وسط الجزائر")
        assertTrue(coordUri.toString().startsWith("geo:36.7538,3.0588"))

        val fallbackUri = TransportLocationHelper.buildMapsUri(null, null, "محطة خروبة")
        assertTrue(fallbackUri.toString().startsWith("geo:0,0?q="))

        val routeUri = TransportLocationHelper.buildRouteMapsUri(
            originLat = 36.7538,
            originLng = 3.0588,
            destLat = 35.6971,
            destLng = -0.6308,
            originQuery = "الجزائر",
            destQuery = "وهران"
        )
        assertTrue(routeUri.toString().contains("google.com/maps/dir/"))
        assertTrue(routeUri.toString().contains("36.7538%2C3.0588"))
        assertTrue(routeUri.toString().contains("35.6971%2C-0.6308"))

        val parsedUrlCoords = TransportLocationHelper.parseCoordinatesOrMapsUrl("https://maps.google.com/?q=36.7118,4.0459")
        assertNotNull(parsedUrlCoords)
        assertEquals(36.7118, parsedUrlCoords!!.first, 0.0001)
        assertEquals(4.0459, parsedUrlCoords.second, 0.0001)

        val parsedPlainCoords = TransportLocationHelper.parseCoordinatesOrMapsUrl("35.6971, -0.6308")
        assertNotNull(parsedPlainCoords)
        assertEquals(35.6971, parsedPlainCoords!!.first, 0.0001)
        assertEquals(-0.6308, parsedPlainCoords.second, 0.0001)
    }

    @Test
    fun rideRequestScreenPinsDestinationCoordinatesPreservesOnSwapAndSubmitsDropoffCoords() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val localizationManager = LocalizationManager.getInstance(context)
        localizationManager.setLanguage(context, "ar")

        val shadowApp = shadowOf(context)
        shadowApp.grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gpsLocation = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 36.7538
            longitude = 3.0588
            time = System.currentTimeMillis()
        }
        shadowOf(locationManager).setLastKnownLocation(LocationManager.GPS_PROVIDER, gpsLocation)

        val user = UserProfileEntity(id = "u_dest_coords", name = "كريمو", phone = "0550112233", wilaya = "الجزائر (16)")
        var submittedRide: TransportRide? = null

        composeTestRule.setContent {
            LocalizationProvider(localizationManager = localizationManager) {
                MaterialTheme {
                    RideRequestScreen(
                        currentUser = user,
                        transportAccounts = emptyList(),
                        myTransportAccount = null,
                        myRides = emptyList(),
                        onSaveTransportAccount = { acc, onDone -> onDone(Result.success(acc)) },
                        onRequestRide = { ride, onDone ->
                            submittedRide = ride
                            onDone(Result.success(ride))
                        },
                        onUpdateRideStatus = { _, _, onDone -> onDone(Result.success(Unit)) },
                        onOpenChatWithUser = {},
                        onSwitchToDriverDashboard = {},
                        onBack = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // 1. Pin GPS for pickup
        composeTestRule.onNodeWithTag("ride_screen_use_gps_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("ride_screen_gps_pinned_badge")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 2. Enter Google Maps link as destination -> auto-pins destination coordinates
        composeTestRule.onNodeWithTag("ride_screen_destination_input")
            .performScrollTo()
            .performTextInput("https://maps.google.com/?q=35.6971,-0.6308")
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            composeTestRule.onAllNodesWithTag("ride_screen_dest_gps_pinned_badge")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 3. Swap twice -> both pickup & dropoff coordinates must remain preserved!
        composeTestRule.onNodeWithTag("ride_screen_swap_route_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ride_screen_swap_route_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // 4. Submit -> carries both pickupLat/Lng and dropoffLat/Lng + Haversine distance
        composeTestRule.onNodeWithTag("ride_request_lazy_list")
            .performScrollToNode(hasTestTag("ride_screen_submit_button"))
        composeTestRule.onNodeWithTag("ride_screen_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(submittedRide)
        assertEquals(36.7538, submittedRide?.pickupLat ?: 0.0, 0.001)
        assertEquals(3.0588, submittedRide?.pickupLng ?: 0.0, 0.001)
        assertEquals(35.6971, submittedRide?.dropoffLat ?: 0.0, 0.001)
        assertEquals(-0.6308, submittedRide?.dropoffLng ?: 0.0, 0.001)
        assertTrue((submittedRide?.distanceKm ?: 0) > 300)
    }

    @Test
    fun trackingCardSendsTransportLocationPayloadToPeer() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(context)
        shadowApp.grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(locationManager).setLastKnownLocation(
            LocationManager.GPS_PROVIDER,
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 36.7664
                longitude = 3.4772
                time = System.currentTimeMillis()
            }
        )

        val ride = TransportRide(
            rideId = "ride_track_1",
            passengerId = "p_1",
            passengerName = "أمين",
            driverId = "d_1",
            driverName = "سعيد",
            pickupWilaya = "بومرداس (35)",
            pickupAddress = "محطة بومرداس",
            pickupLat = 36.7664,
            pickupLng = 3.4772,
            destinationWilaya = "الجزائر (16)",
            destinationAddress = "باب الزوار",
            dropoffLat = 36.7200,
            dropoffLng = 3.1800,
            status = "ACCEPTED"
        )
        var sentPayload = ""

        composeTestRule.setContent {
            MaterialTheme {
                TransportRideTrackingCard(
                    ride = ride,
                    isDriver = true,
                    onUpdateStatus = {},
                    onChatPeer = {},
                    onDialPhone = {},
                    onSendLocationToPeer = { sentPayload = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tracking_route_ride_track_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tracking_nav_ride_track_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tracking_send_location_ride_track_1").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            sentPayload.isNotBlank()
        }
        val parsed = TransportLocationHelper.parseChatLocationPayload(sentPayload)
        assertNotNull(parsed)
        assertEquals(TransportLocationPurpose.MEETUP, parsed?.resolvedPurpose)
        assertEquals(36.7664, parsed?.latitude ?: 0.0, 0.01)
    }
}
