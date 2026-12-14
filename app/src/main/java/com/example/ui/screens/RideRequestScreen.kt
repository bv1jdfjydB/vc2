package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.data.model.TransportRideType
import com.example.data.model.estimateTransportDistanceKm
import com.example.data.model.estimateTransportFareDzd
import com.example.ui.components.TransportAccountRegistrationDialog
import com.example.ui.components.TransportRideTrackingCard
import com.example.ui.components.transportWilayas
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import java.util.UUID

import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.components.CreateTransportLocationAndPhoneCard
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RideRequestScreen(
    currentUser: UserProfileEntity?,
    transportAccounts: List<TransportAccount>,
    myTransportAccount: TransportAccount?,
    myRides: List<TransportRide>,
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit,
    onRequestRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit,
    onUpdateRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onSwitchToDriverDashboard: () -> Unit,
    onBack: () -> Unit,
    onSendLocationToPeer: ((peer: UserProfileEntity, locationPayload: String) -> Unit)? = null,
    prefillPickupAddress: String = "",
    prefillPickupWilaya: String = "",
    prefillPickupLat: Double? = null,
    prefillPickupLng: Double? = null,
    prefillDestinationAddress: String = "",
    prefillDestinationWilaya: String = "",
    prefillDestinationLat: Double? = null,
    prefillDestinationLng: Double? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val myUid = currentUser?.id.orEmpty()

    BackHandler { onBack() }

    var showRegistrationDialog by remember { mutableStateOf(false) }

    val defaultWilaya = remember(myTransportAccount?.wilaya, currentUser?.wilaya) {
        myTransportAccount?.wilaya?.takeIf { it.isNotBlank() }
            ?: currentUser?.wilaya?.takeIf { it.isNotBlank() }
            ?: "الجزائر (16)"
    }
    val resolvedProfilePhone = remember(myTransportAccount?.phone, currentUser?.phone) {
        myTransportAccount?.phone?.ifBlank { currentUser?.phone.orEmpty() }
            ?: currentUser?.phone.orEmpty()
    }

    var pickupWilaya by rememberSaveable {
        mutableStateOf(prefillPickupWilaya.ifBlank { defaultWilaya })
    }
    var pickupAddress by rememberSaveable { mutableStateOf(prefillPickupAddress) }
    var pickupLat by remember { mutableStateOf<Double?>(prefillPickupLat) }
    var pickupLng by remember { mutableStateOf<Double?>(prefillPickupLng) }
    var destinationWilaya by rememberSaveable {
        mutableStateOf(prefillDestinationWilaya.ifBlank { defaultWilaya })
    }
    var destinationAddress by rememberSaveable { mutableStateOf(prefillDestinationAddress) }
    var destinationLat by remember { mutableStateOf<Double?>(prefillDestinationLat) }
    var destinationLng by remember { mutableStateOf<Double?>(prefillDestinationLng) }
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
        com.example.util.TransportLocationHelper.calculateBestDistanceKm(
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
        transportAccounts.filter { it.role == "DRIVER" && it.isDriverOnline && it.userId != myUid }
    }
    val passengerRides = remember(myRides, myUid) {
        myRides.filter { it.passengerId == myUid || myUid.isBlank() }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ride_request_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = strings.rideRequestScreenTitle,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.rideRequestScreenSubtitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ride_request_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showRegistrationDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ride_request_register_button")
                    ) {
                        Icon(
                            imageVector = if (myTransportAccount == null) Icons.Default.PersonAdd else Icons.Default.Edit,
                            contentDescription = strings.registerAccountBtn,
                            tint = IndigoAccent
                        )
                    }
                    TextButton(
                        onClick = onSwitchToDriverDashboard,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ride_request_switch_driver_btn")
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.openDriverDashboardBtn,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .testTag("ride_request_lazy_list"),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "ride_request_profile_status") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = IndigoAccent.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (myTransportAccount == null) strings.transportHeaderUnregistered else "${strings.transportHeaderPassenger} • ${myTransportAccount.fullName}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.connectedDriversCount.replace("%d", onlineDrivers.size.toString()),
                                    fontSize = 11.5.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            OutlinedButton(
                                onClick = { showRegistrationDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (myTransportAccount == null) strings.registerAccountBtn else strings.myTransportProfileBtn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                item(key = "ride_pickup_section") {
                    CreateTransportLocationAndPhoneCard(
                        tagPrefix = "ride_screen",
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

                item(key = "ride_tiers_section") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(strings.selectVehicleTier, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
                                            .widthIn(min = 136.dp)
                                            .clickable { selectedRideType = rideType }
                                            .testTag("ride_screen_tier_${rideType.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                                Text(strings.onlineDriversNow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(onlineDrivers, key = { it.userId }) { driver ->
                                        val isChosen = selectedDriverId == driver.userId
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isChosen) EmeraldPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            border = BorderStroke(1.dp, if (isChosen) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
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
                                                    Text(driver.fullName.ifBlank { "litpro" }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        listOf(driver.vehicleModel, driver.wilaya).filter { it.isNotBlank() }.joinToString(" • "),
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
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = strings.chatBtn, modifier = Modifier.size(16.dp), tint = IndigoAccent)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldPrimary.copy(alpha = 0.11f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${strings.estimatedDistance}: $estimatedDistanceKm ${strings.kmUnit}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(strings.connectedDriversCount.replace("%d", onlineDrivers.size.toString()), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("$estimatedFareDzd ${strings.currencyDzd}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = EmeraldPrimary)
                                }
                            }

                            OutlinedTextField(
                                value = passengerNotes,
                                onValueChange = { passengerNotes = it },
                                label = { Text(strings.notesForDriverLabel) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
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
                                            Toast.makeText(context, err.localizedMessage ?: strings.enterDestinationError, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !isSubmittingRide,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("ride_screen_submit_button")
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
                                Text("${strings.requestRideNowBtn} — $estimatedFareDzd ${strings.currencyDzd}", fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }
                        }
                    }
                }

                if (passengerRides.isNotEmpty()) {
                    item(key = "ride_screen_my_rides_header") {
                        Text(
                            text = "${strings.myRidesTitle} (${passengerRides.size})",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.5.sp
                        )
                    }
                    items(passengerRides, key = { "rr_ride_${it.rideId}" }) { ride ->
                        TransportRideTrackingCard(
                            ride = ride,
                            isDriver = false,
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
                                if (ride.driverId.isNotBlank()) {
                                    onOpenChatWithUser(
                                        UserProfileEntity(
                                            id = ride.driverId,
                                            name = ride.driverName.ifBlank { "litpro" },
                                            phone = ride.driverPhone,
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
                            onSendLocationToPeer = if (onSendLocationToPeer != null && ride.driverId.isNotBlank()) {
                                { payload ->
                                    onSendLocationToPeer(
                                        UserProfileEntity(
                                            id = ride.driverId,
                                            name = ride.driverName.ifBlank { "litpro" },
                                            phone = ride.driverPhone,
                                            wilaya = ride.pickupWilaya
                                        ),
                                        payload
                                    )
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }

    if (showRegistrationDialog) {
        TransportAccountRegistrationDialog(
            currentUser = currentUser,
            existingAccount = myTransportAccount,
            initialRole = "PASSENGER",
            onDismiss = { showRegistrationDialog = false },
            onSave = { acc ->
                onSaveTransportAccount(acc) { res ->
                    res.onSuccess {
                        showRegistrationDialog = false
                        Toast.makeText(context, strings.save, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: strings.cancel, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}
