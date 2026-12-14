package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.ui.components.OpenRideRequestCard
import com.example.ui.components.TransportAccountRegistrationDialog
import com.example.ui.components.TransportRideTrackingCard
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverDashboardScreen(
    currentUser: UserProfileEntity?,
    myTransportAccount: TransportAccount?,
    myRides: List<TransportRide>,
    openRides: List<TransportRide>,
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit,
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit,
    onAcceptRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit,
    onUpdateRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onSwitchToRideRequest: () -> Unit,
    onBack: () -> Unit,
    onSendLocationToPeer: ((peer: UserProfileEntity, locationPayload: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val myUid = currentUser?.id.orEmpty()

    BackHandler { onBack() }

    var showRegistrationDialog by remember { mutableStateOf(false) }

    val incomingOpenRides = remember(openRides, myUid) {
        openRides.filter { it.status == "REQUESTED" && it.passengerId != myUid }
    }
    val driverRides = remember(myRides, myUid) {
        myRides.filter { it.driverId == myUid || (myUid.isBlank() && it.driverId.isNotBlank()) }
    }
    val completedDriverRides = remember(driverRides) {
        driverRides.filter { it.status == "COMPLETED" }
    }
    val totalEarningsDzd = remember(completedDriverRides) {
        completedDriverRides.sumOf { it.estimatedPriceDzd }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("driver_dashboard_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = strings.driverDashboardTitle,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = strings.driverDashboardSubtitle,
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
                            .testTag("driver_dashboard_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showRegistrationDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("driver_dashboard_register_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = strings.registerAccountBtn, tint = EmeraldPrimary)
                    }
                    TextButton(
                        onClick = onSwitchToRideRequest,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("driver_dashboard_switch_rider_btn")
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndigoAccent)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.openRideRequestBtn,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent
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
                    .testTag("driver_dashboard_lazy_list"),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (myTransportAccount?.role != "DRIVER") {
                    item(key = "driver_onboarding") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = EmeraldPrimary.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = strings.registerRoleDriver,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(42.dp)
                                )
                                Text(strings.becomeDriverTitle, fontSize = 15.5.sp, fontWeight = FontWeight.Black)
                                Text(strings.becomeDriverDesc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(
                                    onClick = { showRegistrationDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("driver_dash_become_driver_btn")
                                ) {
                                    Text(strings.becomeDriverBtn, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    item(key = "driver_online_status_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (myTransportAccount.isDriverOnline) EmeraldPrimary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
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
                                        fontSize = 14.5.sp,
                                        color = if (myTransportAccount.isDriverOnline) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${myTransportAccount.vehicleModel} • ${myTransportAccount.vehiclePlate} • ${myTransportAccount.wilaya}",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = myTransportAccount.isDriverOnline,
                                    onCheckedChange = { online -> onToggleDriverOnline(online) {} },
                                    modifier = Modifier.testTag("driver_dash_online_switch")
                                )
                            }
                        }
                    }

                    item(key = "driver_kpis_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DriverKpiTile(
                                title = strings.completedRidesStat,
                                value = maxOf(completedDriverRides.size, myTransportAccount.completedRidesCount).toString(),
                                color = IndigoAccent,
                                modifier = Modifier.weight(1f)
                            )
                            DriverKpiTile(
                                title = strings.ratingStat,
                                value = "${myTransportAccount.rating} ★",
                                color = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                            DriverKpiTile(
                                title = strings.driverRevenueStat,
                                value = "$totalEarningsDzd ${strings.currencyDzd}",
                                color = EmeraldPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item(key = "driver_open_rides_header") {
                        Text(
                            text = "${strings.availableRideRequestsTitle} (${incomingOpenRides.size})",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.5.sp
                        )
                    }

                    if (incomingOpenRides.isEmpty()) {
                        item(key = "driver_no_open_rides") {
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
                        items(incomingOpenRides, key = { "dash_open_${it.rideId}" }) { ride ->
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

                if (driverRides.isNotEmpty()) {
                    item(key = "driver_my_rides_header") {
                        Text(
                            text = "${strings.myRidesTitle} (${driverRides.size})",
                            fontWeight = FontWeight.Black,
                            fontSize = 14.5.sp
                        )
                    }
                    items(driverRides, key = { "dash_my_${it.rideId}" }) { ride ->
                        TransportRideTrackingCard(
                            ride = ride,
                            isDriver = true,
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
                                if (ride.passengerId.isNotBlank()) {
                                    onOpenChatWithUser(
                                        UserProfileEntity(
                                            id = ride.passengerId,
                                            name = ride.passengerName.ifBlank { "litpro" },
                                            phone = ride.passengerPhone,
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
                            onSendLocationToPeer = if (onSendLocationToPeer != null && ride.passengerId.isNotBlank()) {
                                { payload ->
                                    onSendLocationToPeer(
                                        UserProfileEntity(
                                            id = ride.passengerId,
                                            name = ride.passengerName.ifBlank { "litpro" },
                                            phone = ride.passengerPhone,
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
            initialRole = "DRIVER",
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

@Composable
private fun DriverKpiTile(
    title: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
