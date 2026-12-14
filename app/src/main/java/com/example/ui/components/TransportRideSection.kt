package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.data.model.TransportRideType
import com.example.data.model.estimateTransportDistanceKm
import com.example.data.model.estimateTransportFareDzd
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import com.example.util.TransportLocationHelper
import com.example.util.TransportLocationPurpose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

val transportWilayas = listOf(
    "الجزائر (16)",
    "وهران (31)",
    "قسنطينة (25)",
    "سطيف (19)",
    "عنابة (23)",
    "البليدة (09)",
    "تيزي وزو (15)",
    "بجاية (06)",
    "تلمسان (13)",
    "باتنة (05)",
    "بسكرة (07)",
    "ورقلة (30)",
    "الشلف (02)",
    "المدية (26)",
    "برج بوعريريج (34)",
    "المسيلة (28)",
    "بومرداس (35)",
    "تيبازة (42)",
    "غرداية (47)",
    "بشار (08)"
)

@Composable
fun TransportRideSection(
    currentUser: UserProfileEntity?,
    transportAccounts: List<TransportAccount>,
    myTransportAccount: TransportAccount?,
    myRides: List<TransportRide>,
    openRides: List<TransportRide>,
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit,
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit,
    onRequestRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit,
    onAcceptRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit,
    onUpdateRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onOpenRideRequestScreen: (() -> Unit)? = null,
    onOpenDriverDashboardScreen: (() -> Unit)? = null,
    onSendLocationToPeer: ((peer: UserProfileEntity, locationPayload: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val myUid = currentUser?.id.orEmpty()

    var showRegistrationDialog by remember { mutableStateOf(false) }
    var preselectedRegistrationRole by remember { mutableStateOf("PASSENGER") }

    var activeMode by remember(myTransportAccount?.role) {
        mutableStateOf(if (myTransportAccount?.role == "DRIVER") "DRIVER" else "PASSENGER")
    }

    val defaultWilaya = remember(myTransportAccount?.wilaya, currentUser?.wilaya) {
        myTransportAccount?.wilaya?.takeIf { it.isNotBlank() }
            ?: currentUser?.wilaya?.takeIf { it.isNotBlank() }
            ?: "الجزائر (16)"
    }
    val resolvedProfilePhone = remember(myTransportAccount?.phone, currentUser?.phone) {
        myTransportAccount?.phone?.ifBlank { currentUser?.phone.orEmpty() }
            ?: currentUser?.phone.orEmpty()
    }

    var pickupWilaya by rememberSaveable { mutableStateOf(defaultWilaya) }
    var pickupAddress by rememberSaveable { mutableStateOf("") }
    var pickupLat by remember { mutableStateOf<Double?>(null) }
    var pickupLng by remember { mutableStateOf<Double?>(null) }
    var destinationWilaya by rememberSaveable { mutableStateOf(defaultWilaya) }
    var destinationAddress by rememberSaveable { mutableStateOf("") }
    var destinationLat by remember { mutableStateOf<Double?>(null) }
    var destinationLng by remember { mutableStateOf<Double?>(null) }
    var phoneNumber by rememberSaveable { mutableStateOf(resolvedProfilePhone) }
    var selectedRideType by remember { mutableStateOf(TransportRideType.ECONOMY) }
    var passengerNotes by rememberSaveable { mutableStateOf("") }
    var selectedDriverId by remember { mutableStateOf<String?>(null) }
    var isSubmittingRide by remember { mutableStateOf(false) }
    var showDestinationError by remember { mutableStateOf(false) }

    LaunchedEffect(resolvedProfilePhone) {
        if (phoneNumber.isBlank() && resolvedProfilePhone.isNotBlank()) {
            phoneNumber = resolvedProfilePhone
        }
    }
    LaunchedEffect(isSubmittingRide) {
        if (isSubmittingRide) {
            delay(12_000L)
            isSubmittingRide = false
        }
    }

    val estimatedDistanceKm = remember(
        pickupWilaya,
        destinationWilaya,
        pickupAddress,
        destinationAddress,
        pickupLat,
        pickupLng,
        destinationLat,
        destinationLng
    ) {
        TransportLocationHelper.calculateBestDistanceKm(
            pickupWilaya = pickupWilaya,
            destinationWilaya = destinationWilaya,
            pickupAddress = pickupAddress,
            destinationAddress = destinationAddress,
            pickupLat = pickupLat,
            pickupLng = pickupLng,
            dropoffLat = destinationLat,
            dropoffLng = destinationLng
        )
    }
    val estimatedFareDzd = remember(estimatedDistanceKm, selectedRideType) {
        estimateTransportFareDzd(estimatedDistanceKm, selectedRideType)
    }

    val onlineDrivers = remember(transportAccounts, myUid) {
        transportAccounts.filter { acc ->
            acc.role == "DRIVER" && acc.isDriverOnline && acc.userId != myUid
        }
    }
    val incomingOpenRides = remember(openRides, myUid) {
        openRides.filter { ride ->
            ride.status == "REQUESTED" && ride.passengerId != myUid
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("transport_ride_section"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header & Registration Banner
        item(key = "transport_header") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.35f)),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = IndigoAccent.copy(alpha = 0.14f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalTaxi,
                                        contentDescription = "النقل والتوصيل",
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = strings.transportHubTitle,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (myTransportAccount == null) {
                                        strings.transportHeaderUnregistered
                                    } else if (myTransportAccount.role == "DRIVER") {
                                        "${strings.transportHeaderDriver} • ${myTransportAccount.vehicleModel.ifBlank { "🚗" }} (${myTransportAccount.wilaya})"
                                    } else {
                                        "${strings.transportHeaderPassenger} • ${myTransportAccount.fullName}"
                                    },
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                preselectedRegistrationRole = myTransportAccount?.role ?: "PASSENGER"
                                showRegistrationDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("transport_register_button")
                        ) {
                            Icon(
                                imageVector = if (myTransportAccount == null) Icons.Default.PersonAdd else Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (myTransportAccount == null) strings.registerAccountBtn else strings.myTransportProfileBtn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (onOpenRideRequestScreen != null || onOpenDriverDashboardScreen != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenRideRequestScreen != null) {
                                OutlinedButton(
                                    onClick = onOpenRideRequestScreen,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("open_ride_request_screen_btn")
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(15.dp), tint = IndigoAccent)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.openRideRequestBtn, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (onOpenDriverDashboardScreen != null) {
                                OutlinedButton(
                                    onClick = onOpenDriverDashboardScreen,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("open_driver_dashboard_screen_btn")
                                ) {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldPrimary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.openDriverDashboardBtn, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    // Mode Toggle: Passenger ("وين تحوس تروح") vs Driver Portal
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isPassengerMode = activeMode == "PASSENGER"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isPassengerMode) IndigoAccent else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { activeMode = "PASSENGER" }
                                .testTag("transport_mode_passenger")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = if (isPassengerMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.modePassengerBtn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isPassengerMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        val isDriverMode = activeMode == "DRIVER"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDriverMode) EmeraldPrimary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { activeMode = "DRIVER" }
                                .testTag("transport_mode_driver")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = if (isDriverMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (incomingOpenRides.isNotEmpty()) "${strings.modeDriverBtn} (${incomingOpenRides.size})" else strings.modeDriverBtn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDriverMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Main Mode Content: Passenger Booking OR Driver Portal
        if (activeMode == "PASSENGER") {
            item(key = "passenger_create_transport_card") {
                CreateTransportLocationAndPhoneCard(
                    tagPrefix = "transport",
                    pickupWilaya = pickupWilaya,
                    onPickupWilayaChange = { pickupWilaya = it },
                    pickupAddress = pickupAddress,
                    onPickupAddressChange = { pickupAddress = it },
                    pickupLat = pickupLat,
                    pickupLng = pickupLng,
                    onCoordinatesChange = { lat, lng ->
                        pickupLat = lat
                        pickupLng = lng
                    },
                    destinationWilaya = destinationWilaya,
                    onDestinationWilayaChange = { destinationWilaya = it },
                    destinationAddress = destinationAddress,
                    onDestinationAddressChange = {
                        destinationAddress = it
                        if (it.isNotBlank()) showDestinationError = false
                    },
                    destinationLat = destinationLat,
                    destinationLng = destinationLng,
                    onDestinationCoordinatesChange = { lat, lng ->
                        destinationLat = lat
                        destinationLng = lng
                    },
                    phoneNumber = phoneNumber,
                    onPhoneNumberChange = { phoneNumber = it },
                    showDestinationError = showDestinationError,
                    onSwapLocations = {
                        val oldWilaya = pickupWilaya
                        val oldAddr = pickupAddress
                        val oldLat = pickupLat
                        val oldLng = pickupLng
                        pickupWilaya = destinationWilaya
                        pickupAddress = destinationAddress
                        pickupLat = destinationLat
                        pickupLng = destinationLng
                        destinationWilaya = oldWilaya
                        destinationAddress = oldAddr
                        destinationLat = oldLat
                        destinationLng = oldLng
                    }
                )
            }

            item(key = "passenger_ride_types_card") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.selectVehicleTier,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TransportRideType.entries, key = { it.id }) { rideType ->
                                val isSelected = selectedRideType == rideType
                                val typeFare = estimateTransportFareDzd(estimatedDistanceKm, rideType)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) IndigoAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier
                                        .widthIn(min = 132.dp)
                                        .clickable { selectedRideType = rideType }
                                        .testTag("ride_type_${rideType.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = strings.rideTypeTitle(rideType),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "$typeFare ${strings.currencyDzd}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                        Text(
                                            text = strings.rideTypeSubtitle(rideType),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (onlineDrivers.isNotEmpty()) {
                            Text(
                                text = strings.onlineDriversNow,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(onlineDrivers, key = { it.userId }) { driver ->
                                    val isChosen = selectedDriverId == driver.userId
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isChosen) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isChosen) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                        ),
                                        modifier = Modifier.clickable {
                                            selectedDriverId = if (isChosen) null else driver.userId
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column {
                                                Text(
                                                    text = driver.fullName.ifBlank { "سائق litpro" },
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = listOf(driver.vehicleModel, driver.wilaya)
                                                        .filter { it.isNotBlank() }
                                                        .joinToString(" • "),
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    onOpenChatWithUser(
                                                        UserProfileEntity(
                                                            id = driver.userId,
                                                            name = driver.fullName,
                                                            handle = driver.handle,
                                                            avatarUrl = driver.avatarUrl,
                                                            wilaya = driver.wilaya,
                                                            phone = driver.phone
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                                    contentDescription = "مراسلة السائق",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = IndigoAccent
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "passenger_dispatch_card") {
                Surface(
                    shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp, topStart = 12.dp, topEnd = 12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Fare & Distance Summary Bar
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldPrimary.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_fare_estimate")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${strings.estimatedDistance}: $estimatedDistanceKm ${strings.kmUnit}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = strings.connectedDriversCount.replace("%d", onlineDrivers.size.toString()),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$estimatedFareDzd ${strings.currencyDzd}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = passengerNotes,
                            onValueChange = { passengerNotes = it },
                            label = { Text(strings.notesForDriverLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_notes_input")
                        )

                        Button(
                            onClick = {
                                val cleanDest = destinationAddress.trim()
                                if (cleanDest.isBlank()) {
                                    showDestinationError = true
                                    Toast.makeText(context, strings.enterDestinationError, Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                showDestinationError = false
                                isSubmittingRide = true
                                val chosenDriver = onlineDrivers.firstOrNull { it.userId == selectedDriverId }
                                val cleanPhone = phoneNumber.trim()
                                    .ifBlank { resolvedProfilePhone }
                                val newRide = TransportRide(
                                    rideId = UUID.randomUUID().toString(),
                                    passengerId = myUid,
                                    passengerName = myTransportAccount?.fullName?.ifBlank { currentUser?.name.orEmpty() }
                                        ?: currentUser?.name.orEmpty().ifBlank { "litpro" },
                                    passengerPhone = cleanPhone,
                                    driverId = chosenDriver?.userId.orEmpty(),
                                    driverName = chosenDriver?.fullName.orEmpty(),
                                    driverPhone = chosenDriver?.phone.orEmpty(),
                                    vehicleInfo = if (chosenDriver != null) {
                                        listOf(chosenDriver.vehicleModel, chosenDriver.vehicleColor, chosenDriver.vehiclePlate)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                    } else "",
                                    pickupWilaya = pickupWilaya,
                                    pickupAddress = pickupAddress.trim().ifBlank { pickupWilaya },
                                    pickupLat = pickupLat,
                                    pickupLng = pickupLng,
                                    destinationWilaya = destinationWilaya,
                                    destinationAddress = cleanDest,
                                    dropoffLat = destinationLat,
                                    dropoffLng = destinationLng,
                                    rideType = selectedRideType.id,
                                    distanceKm = estimatedDistanceKm,
                                    estimatedPriceDzd = estimatedFareDzd,
                                    passengerNotes = passengerNotes.trim(),
                                    status = "REQUESTED"
                                )
                                // Auto-register or sync passenger phone on first ride submission
                                if (myTransportAccount == null && myUid.isNotBlank()) {
                                    onSaveTransportAccount(
                                        TransportAccount(
                                            userId = myUid,
                                            fullName = currentUser?.name.orEmpty().ifBlank { "litpro" },
                                            handle = currentUser?.handle.orEmpty(),
                                            avatarUrl = currentUser?.avatarUrl.orEmpty(),
                                            phone = cleanPhone,
                                            wilaya = pickupWilaya,
                                            role = "PASSENGER"
                                        )
                                    ) {}
                                } else if (myTransportAccount != null && myTransportAccount.phone.isBlank() && cleanPhone.isNotBlank()) {
                                    onSaveTransportAccount(myTransportAccount.copy(phone = cleanPhone)) {}
                                }
                                onRequestRide(newRide) { res ->
                                    isSubmittingRide = false
                                    res.onSuccess {
                                        destinationAddress = ""
                                        destinationLat = null
                                        destinationLng = null
                                        passengerNotes = ""
                                        Toast.makeText(context, strings.rideRequestedSuccess, Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.localizedMessage ?: strings.enterDestinationError,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            enabled = !isSubmittingRide,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("request_ride_button")
                        ) {
                            if (isSubmittingRide) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Default.LocalTaxi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = "${strings.requestRideNowBtn} — $estimatedFareDzd ${strings.currencyDzd}",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        } else {
            // DRIVER PORTAL MODE
            item(key = "driver_portal_header") {
                if (myTransportAccount?.role != "DRIVER") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = EmeraldPrimary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = strings.registerRoleDriver,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = strings.becomeDriverTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = strings.becomeDriverDesc,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    preselectedRegistrationRole = "DRIVER"
                                    showRegistrationDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("become_driver_cta_button")
                            ) {
                                Text(strings.becomeDriverBtn, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (myTransportAccount.isDriverOnline) EmeraldPrimary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (myTransportAccount.isDriverOnline) strings.driverOnlineBanner else strings.driverOfflineBanner,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    color = if (myTransportAccount.isDriverOnline) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${myTransportAccount.vehicleModel} • ${myTransportAccount.vehiclePlate}",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = myTransportAccount.isDriverOnline,
                                onCheckedChange = { online ->
                                    onToggleDriverOnline(online) {}
                                },
                                modifier = Modifier.testTag("driver_online_switch")
                            )
                        }
                    }
                }
            }

            if (myTransportAccount?.role == "DRIVER") {
                item(key = "open_rides_title") {
                    Text(
                        text = "${strings.availableRideRequestsTitle} (${incomingOpenRides.size})",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                }

                if (incomingOpenRides.isEmpty()) {
                    item(key = "no_open_rides") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.noOpenRidesNotice,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(incomingOpenRides, key = { "open_${it.rideId}" }) { ride ->
                        OpenRideRequestCard(
                            ride = ride,
                            onAccept = {
                                onAcceptRide(ride) { res ->
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.rideAcceptedNotice
                                        else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onChatPassenger = {
                                onOpenChatWithUser(
                                    UserProfileEntity(
                                        id = ride.passengerId,
                                        name = ride.passengerName.ifBlank { "litpro" },
                                        phone = ride.passengerPhone,
                                        wilaya = ride.pickupWilaya
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }

        // 3. My Active & Past Rides
        if (myRides.isNotEmpty()) {
            item(key = "my_rides_header") {
                Text(
                    text = "${strings.myRidesTitle} (${myRides.size})",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.5.sp
                )
            }
            items(myRides, key = { "my_ride_${it.rideId}" }) { ride ->
                TransportRideTrackingCard(
                    ride = ride,
                    isDriver = ride.driverId == myUid,
                    onUpdateStatus = { newStatus ->
                        onUpdateRideStatus(ride, newStatus) { res ->
                            Toast.makeText(
                                context,
                                if (res.isSuccess) strings.rideStatusLabel(newStatus) else strings.cancel,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onChatPeer = {
                        val isDrv = ride.driverId == myUid
                        val targetId = if (isDrv) ride.passengerId else ride.driverId
                        val targetName = if (isDrv) ride.passengerName else ride.driverName
                        val targetPhone = if (isDrv) ride.passengerPhone else ride.driverPhone
                        if (targetId.isNotBlank()) {
                            onOpenChatWithUser(
                                UserProfileEntity(
                                    id = targetId,
                                    name = targetName.ifBlank { "litpro" },
                                    phone = targetPhone,
                                    wilaya = ride.pickupWilaya
                                )
                            )
                        }
                    },
                    onDialPhone = { phone ->
                        try {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                        } catch (_: Exception) {
                            Toast.makeText(context, phone, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSendLocationToPeer = if (onSendLocationToPeer != null) {
                        { payload ->
                            val isDrv = ride.driverId == myUid
                            val targetId = if (isDrv) ride.passengerId else ride.driverId
                            val targetName = if (isDrv) ride.passengerName else ride.driverName
                            val targetPhone = if (isDrv) ride.passengerPhone else ride.driverPhone
                            if (targetId.isNotBlank()) {
                                onSendLocationToPeer(
                                    UserProfileEntity(
                                        id = targetId,
                                        name = targetName.ifBlank { "litpro" },
                                        phone = targetPhone,
                                        wilaya = ride.pickupWilaya
                                    ),
                                    payload
                                )
                            }
                        }
                    } else null
                )
            }
        }
    }

    if (showRegistrationDialog) {
        TransportAccountRegistrationDialog(
            currentUser = currentUser,
            existingAccount = myTransportAccount,
            initialRole = preselectedRegistrationRole,
            onDismiss = { showRegistrationDialog = false },
            onSave = { acc ->
                onSaveTransportAccount(acc) { res ->
                    res.onSuccess {
                        showRegistrationDialog = false
                        activeMode = it.role
                        Toast.makeText(context, strings.save, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: strings.cancel, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
fun OpenRideRequestCard(
    ride: TransportRide,
    onAccept: () -> Unit,
    onChatPassenger: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val typeTitle = strings.rideTypeTitle(TransportRideType.fromId(ride.rideType))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_ride_card_${ride.rideId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ride.passengerName.ifBlank { "litpro" },
                    fontWeight = FontWeight.Black,
                    fontSize = 14.5.sp
                )
                Surface(shape = RoundedCornerShape(999.dp), color = EmeraldPrimary.copy(alpha = 0.14f)) {
                    Text(
                        text = "${ride.estimatedPriceDzd} ${strings.currencyDzd}",
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "${ride.pickupAddress} (${ride.pickupWilaya})",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "→ ${ride.destinationAddress} (${ride.destinationWilaya})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = IndigoAccent
            )
            Text(
                text = "$typeTitle • ${ride.distanceKm} ${strings.kmUnit}" +
                    if (ride.passengerPhone.isNotBlank()) " • ${ride.passengerPhone}" else "",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("accept_ride_${ride.rideId}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.acceptRideBtn, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                IconButton(
                    onClick = {
                        TransportLocationHelper.openLocationInMaps(
                            context = context,
                            latitude = ride.pickupLat,
                            longitude = ride.pickupLng,
                            addressQuery = "${ride.pickupAddress}, ${ride.pickupWilaya}"
                        )
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldPrimary.copy(alpha = 0.14f))
                        .testTag("open_ride_map_${ride.rideId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = strings.openInMapsBtn,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        TransportLocationHelper.openRouteInMaps(
                            context = context,
                            originLat = ride.pickupLat,
                            originLng = ride.pickupLng,
                            destLat = ride.dropoffLat,
                            destLng = ride.dropoffLng,
                            originQuery = "${ride.pickupAddress}, ${ride.pickupWilaya}",
                            destQuery = "${ride.destinationAddress}, ${ride.destinationWilaya}"
                        )
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(IndigoAccent.copy(alpha = 0.12f))
                        .testTag("open_ride_route_${ride.rideId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = strings.openTripRouteBtn,
                        tint = IndigoAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (ride.passengerPhone.isNotBlank()) {
                    IconButton(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${ride.passengerPhone}")))
                            } catch (_: Exception) {
                                Toast.makeText(context, ride.passengerPhone, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(IndigoAccent.copy(alpha = 0.14f))
                            .testTag("open_ride_call_${ride.rideId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = strings.callBtn,
                            tint = IndigoAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onChatPassenger,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = strings.chatBtn, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun TransportRideTrackingCard(
    ride: TransportRide,
    isDriver: Boolean,
    onUpdateStatus: (String) -> Unit,
    onChatPeer: () -> Unit,
    onDialPhone: (String) -> Unit,
    onSendLocationToPeer: ((locationPayload: String) -> Unit)? = null
) {
    val strings = LocalStrings.current
    val statusLabel = strings.rideStatusLabel(ride.status)
    val statusColor = when (ride.status) {
        "ACCEPTED" -> IndigoAccent
        "ARRIVED" -> AmberGold
        "IN_PROGRESS" -> EmeraldPrimary
        "COMPLETED" -> EmeraldPrimary
        "CANCELLED" -> MaterialTheme.colorScheme.error
        else -> AmberGold
    }
    val peerPhone = if (isDriver) ride.passengerPhone else ride.driverPhone
    val hasPeer = if (isDriver) ride.passengerId.isNotBlank() else ride.driverId.isNotBlank()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_ride_card_${ride.rideId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${ride.pickupWilaya} → ${ride.destinationWilaya}",
                    fontWeight = FontWeight.Black,
                    fontSize = 13.5.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(shape = RoundedCornerShape(999.dp), color = statusColor.copy(alpha = 0.14f)) {
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = ride.pickupAddress,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = ride.destinationAddress,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "${strings.rideTypeTitle(TransportRideType.fromId(ride.rideType))} • ${ride.distanceKm} ${strings.kmUnit} • ${ride.estimatedPriceDzd} ${strings.currencyDzd}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldPrimary
            )

            if (!isDriver && ride.driverName.isNotBlank()) {
                Text(
                    text = "${strings.registerRoleDriver}: ${ride.driverName}" + if (ride.vehicleInfo.isNotBlank()) " (${ride.vehicleInfo})" else "",
                    fontSize = 12.sp,
                    color = IndigoAccent,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (isDriver && ride.passengerName.isNotBlank()) {
                Text(
                    text = "${strings.registerRolePassenger}: ${ride.passengerName}",
                    fontSize = 12.sp,
                    color = IndigoAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDriver && ride.status == "ACCEPTED") {
                    Button(
                        onClick = { onUpdateStatus("ARRIVED") },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ride_arrived_${ride.rideId}")
                    ) {
                        Text(strings.arrivedBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (isDriver && ride.status == "ARRIVED") {
                    Button(
                        onClick = { onUpdateStatus("IN_PROGRESS") },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ride_start_${ride.rideId}")
                    ) {
                        Text(strings.startTripBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (isDriver && ride.status == "IN_PROGRESS") {
                    Button(
                        onClick = { onUpdateStatus("COMPLETED") },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ride_complete_${ride.rideId}")
                    ) {
                        Text(strings.completeTripBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (ride.status in setOf("REQUESTED", "ACCEPTED")) {
                    OutlinedButton(
                        onClick = { onUpdateStatus("CANCELLED") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ride_cancel_${ride.rideId}")
                    ) {
                        Text(strings.cancelRideBtn, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (hasPeer) {
                    IconButton(
                        onClick = onChatPeer,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("ride_chat_${ride.rideId}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = strings.chatBtn,
                            tint = IndigoAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (peerPhone.isNotBlank()) {
                    IconButton(
                        onClick = { onDialPhone(peerPhone) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmeraldPrimary.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = strings.callBtn,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                val trackingContext = LocalContext.current
                IconButton(
                    onClick = {
                        TransportLocationHelper.openLocationInMaps(
                            context = trackingContext,
                            latitude = ride.pickupLat,
                            longitude = ride.pickupLng,
                            addressQuery = "${ride.pickupAddress}, ${ride.pickupWilaya}"
                        )
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(IndigoAccent.copy(alpha = 0.12f))
                        .testTag("tracking_map_${ride.rideId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = strings.openInMapsBtn,
                        tint = IndigoAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Dedicated Transport Location & Navigation Actions Row
            val trackCtx = LocalContext.current
            val trackScope = rememberCoroutineScope()
            var isSendingLoc by remember { mutableStateOf(false) }

            fun dispatchRideLocationToPeer() {
                if (onSendLocationToPeer == null || isSendingLoc) return
                trackScope.launch {
                    isSendingLoc = true
                    val gpsResult = if (TransportLocationHelper.hasLocationPermission(trackCtx)) {
                        TransportLocationHelper.fetchCurrentLocation(trackCtx)
                    } else {
                        Result.failure(IllegalStateException("no_perm"))
                    }
                    isSendingLoc = false
                    val purpose = if (isDriver) TransportLocationPurpose.MEETUP else TransportLocationPurpose.PICKUP
                    val payload = gpsResult.getOrNull()?.let { loc ->
                        TransportLocationHelper.encodeChatLocationPayload(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            address = "${loc.formattedAddress} (${ride.pickupAddress} → ${ride.destinationAddress})",
                            wilaya = loc.matchedWilaya ?: ride.pickupWilaya,
                            purpose = purpose.id
                        )
                    } ?: run {
                        val fallbackCoords = if (!isDriver && ride.pickupLat != null && ride.pickupLng != null) {
                            ride.pickupLat to ride.pickupLng
                        } else {
                            TransportLocationHelper.getWilayaCenterCoordinates(ride.pickupWilaya) ?: (36.7538 to 3.0588)
                        }
                        val addr = if (isDriver) {
                            "موقع السائق • ${ride.pickupAddress}"
                        } else {
                            "نقطة الانطلاق: ${ride.pickupAddress}"
                        }
                        TransportLocationHelper.encodeChatLocationPayload(
                            latitude = fallbackCoords.first,
                            longitude = fallbackCoords.second,
                            address = addr,
                            wilaya = ride.pickupWilaya,
                            purpose = purpose.id
                        )
                    }
                    onSendLocationToPeer(payload)
                    ContextCompat.getMainExecutor(trackCtx).execute {
                        Toast.makeText(trackCtx, "تم إرسال موقعك في دردشة الرحلة", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val rideLocPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                dispatchRideLocationToPeer()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        TransportLocationHelper.openRouteInMaps(
                            context = trackCtx,
                            originLat = ride.pickupLat,
                            originLng = ride.pickupLng,
                            destLat = ride.dropoffLat,
                            destLng = ride.dropoffLng,
                            originQuery = "${ride.pickupAddress}, ${ride.pickupWilaya}",
                            destQuery = "${ride.destinationAddress}, ${ride.destinationWilaya}"
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tracking_route_${ride.rideId}")
                ) {
                    Icon(Icons.Default.Directions, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.openTripRouteBtn,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = IndigoAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val navigateToDestination = ride.status == "IN_PROGRESS" || !isDriver
                        val targetLat = if (navigateToDestination) ride.dropoffLat else ride.pickupLat
                        val targetLng = if (navigateToDestination) ride.dropoffLng else ride.pickupLng
                        val targetQuery = if (navigateToDestination) {
                            "${ride.destinationAddress}, ${ride.destinationWilaya}"
                        } else {
                            "${ride.pickupAddress}, ${ride.pickupWilaya}"
                        }
                        TransportLocationHelper.openNavigationToLocation(
                            context = trackCtx,
                            latitude = targetLat,
                            longitude = targetLng,
                            addressQuery = targetQuery
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tracking_nav_${ride.rideId}")
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.navigateNowBtn,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (hasPeer && onSendLocationToPeer != null) {
                    Button(
                        onClick = {
                            if (TransportLocationHelper.hasLocationPermission(trackCtx)) {
                                dispatchRideLocationToPeer()
                            } else {
                                rideLocPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = !isSendingLoc,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("tracking_send_location_${ride.rideId}")
                    ) {
                        if (isSendingLoc) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.ShareLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.sendMyRideLocationBtn,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransportAccountRegistrationDialog(
    currentUser: UserProfileEntity?,
    existingAccount: TransportAccount?,
    initialRole: String = "PASSENGER",
    onDismiss: () -> Unit,
    onSave: (TransportAccount) -> Unit
) {
    val strings = LocalStrings.current
    var role by remember { mutableStateOf(existingAccount?.role ?: initialRole) }
    var fullName by remember { mutableStateOf(existingAccount?.fullName ?: currentUser?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existingAccount?.phone ?: currentUser?.phone.orEmpty()) }
    var wilaya by remember { mutableStateOf(existingAccount?.wilaya ?: currentUser?.wilaya?.ifBlank { "الجزائر (16)" } ?: "الجزائر (16)") }
    var vehicleModel by remember { mutableStateOf(existingAccount?.vehicleModel.orEmpty()) }
    var vehiclePlate by remember { mutableStateOf(existingAccount?.vehiclePlate.orEmpty()) }
    var vehicleColor by remember { mutableStateOf(existingAccount?.vehicleColor.orEmpty()) }
    var vehicleType by remember { mutableStateOf(existingAccount?.vehicleType ?: "ECONOMY") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = strings.registerAccountBtn,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp
            )
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = role == "PASSENGER",
                            onClick = { role = "PASSENGER"; errorMessage = null },
                            label = { Text(strings.registerRolePassenger) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reg_role_passenger")
                        )
                        FilterChip(
                            selected = role == "DRIVER",
                            onClick = { role = "DRIVER"; errorMessage = null },
                            label = { Text(strings.registerRoleDriver) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reg_role_driver")
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it; errorMessage = null },
                        label = { Text(strings.fullNameLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_name_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; errorMessage = null },
                        label = { Text(strings.phoneLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_phone_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = wilaya,
                        onValueChange = { wilaya = it },
                        label = { Text(strings.wilayaLabel) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reg_wilaya_input")
                    )
                }

                if (role == "DRIVER") {
                    item {
                        OutlinedTextField(
                            value = vehicleModel,
                            onValueChange = { vehicleModel = it; errorMessage = null },
                            label = { Text(strings.vehicleModelLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reg_vehicle_model_input")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = vehiclePlate,
                            onValueChange = { vehiclePlate = it; errorMessage = null },
                            label = { Text(strings.vehiclePlateLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reg_vehicle_plate_input")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = vehicleColor,
                            onValueChange = { vehicleColor = it },
                            label = { Text(strings.vehicleColorLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TransportRideType.entries, key = { it.id }) { tier ->
                                FilterChip(
                                    selected = vehicleType == tier.id,
                                    onClick = { vehicleType = tier.id },
                                    label = { Text(strings.rideTypeTitle(tier), fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    item {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = fullName.trim()
                    val cleanPhone = phone.trim()
                    if (cleanName.isBlank() || cleanPhone.isBlank()) {
                        errorMessage = "${strings.fullNameLabel} / ${strings.phoneLabel}"
                        return@Button
                    }
                    if (role == "DRIVER" && (vehicleModel.isBlank() || vehiclePlate.isBlank())) {
                        errorMessage = "${strings.vehicleModelLabel} / ${strings.vehiclePlateLabel}"
                        return@Button
                    }
                    onSave(
                        TransportAccount(
                            userId = currentUser?.id.orEmpty(),
                            fullName = cleanName,
                            handle = currentUser?.handle.orEmpty(),
                            avatarUrl = currentUser?.avatarUrl.orEmpty(),
                            phone = cleanPhone,
                            wilaya = wilaya.trim().ifBlank { "الجزائر (16)" },
                            role = role,
                            vehicleModel = vehicleModel.trim(),
                            vehiclePlate = vehiclePlate.trim(),
                            vehicleColor = vehicleColor.trim(),
                            vehicleType = vehicleType,
                            seatsCount = if (vehicleType == "XL") 7 else 4,
                            isDriverOnline = existingAccount?.isDriverOnline ?: (role == "DRIVER"),
                            isRegistered = true,
                            createdAt = existingAccount?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reg_submit_button")
            ) {
                Text(strings.saveAccountBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(strings.cancel)
            }
        }
    )
}
