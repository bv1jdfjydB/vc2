package com.example.ui.components

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import com.example.util.LocationFailureReason
import com.example.util.LocationFetchException
import com.example.util.TransportLocationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun CreateTransportLocationAndPhoneCard(
    tagPrefix: String,
    pickupWilaya: String,
    onPickupWilayaChange: (String) -> Unit,
    pickupAddress: String,
    onPickupAddressChange: (String) -> Unit,
    pickupLat: Double?,
    pickupLng: Double?,
    onCoordinatesChange: (Double?, Double?) -> Unit,
    destinationWilaya: String,
    onDestinationWilayaChange: (String) -> Unit,
    destinationAddress: String,
    onDestinationAddressChange: (String) -> Unit,
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    showDestinationError: Boolean,
    onSwapLocations: () -> Unit,
    destinationLat: Double? = null,
    destinationLng: Double? = null,
    onDestinationCoordinatesChange: (Double?, Double?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    var isLocatingGps by remember { mutableStateOf(false) }
    var locationNotice by remember { mutableStateOf<String?>(null) }
    var isLocationDisabledError by remember { mutableStateOf(false) }

    val pickupQuickPlaces = remember(pickupWilaya) {
        TransportLocationHelper.getTransportQuickPlaces(pickupWilaya)
    }
    val destQuickPlaces = remember(destinationWilaya) {
        TransportLocationHelper.getTransportQuickPlaces(destinationWilaya)
    }

    fun detectCurrentLocation() {
        if (isLocatingGps) return
        isLocatingGps = true
        locationNotice = null
        isLocationDisabledError = false
        scope.launch {
            val result = TransportLocationHelper.fetchCurrentLocation(context)
            isLocatingGps = false
            result.onSuccess { resolved ->
                isLocationDisabledError = false
                onCoordinatesChange(resolved.latitude, resolved.longitude)
                onPickupAddressChange(resolved.formattedAddress)
                resolved.matchedWilaya?.let { matched ->
                    onPickupWilayaChange(matched)
                }
            }.onFailure { err ->
                val fetchErr = err as? LocationFetchException
                isLocationDisabledError = fetchErr?.reason == LocationFailureReason.LOCATION_DISABLED
                val msg = fetchErr?.localizedMessage ?: strings.locationUnavailableFallback
                locationNotice = msg
                ContextCompat.getMainExecutor(context).execute {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            detectCurrentLocation()
        } else {
            isLocationDisabledError = false
            locationNotice = strings.locationPermissionNeeded
            Toast.makeText(context, strings.locationPermissionNeeded, Toast.LENGTH_SHORT).show()
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.24f)),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Create Transport Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                IndigoAccent.copy(alpha = 0.14f),
                                EmeraldPrimary.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddLocationAlt,
                            contentDescription = strings.createTransportTitle,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.createTransportTitle,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.createTransportSubtitle,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick Location Actions Row: Use My Location + Open in Maps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (TransportLocationHelper.hasLocationPermission(context)) {
                            detectCurrentLocation()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isLocatingGps,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_use_gps_button")
                ) {
                    if (isLocatingGps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLocatingGps) strings.locatingGpsLabel else strings.useCurrentLocationBtn,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val query = pickupAddress.trim().ifBlank { pickupWilaya }
                        val opened = TransportLocationHelper.openLocationInMaps(
                            context = context,
                            latitude = pickupLat,
                            longitude = pickupLng,
                            addressQuery = query
                        )
                        if (!opened) {
                            Toast.makeText(context, strings.locationUnavailableFallback, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_open_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = null,
                        tint = IndigoAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.openInMapsBtn,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = IndigoAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Animated GPS Pinned Coordinates Chip
            AnimatedVisibility(
                visible = pickupLat != null && pickupLng != null,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically()
            ) {
                val coordsText = if (pickupLat != null && pickupLng != null) {
                    String.format(Locale.US, "%.4f, %.4f", pickupLat, pickupLng)
                } else ""
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldPrimary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${tagPrefix}_gps_pinned_badge")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${strings.gpsPinnedBadge} ($coordsText)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onCoordinatesChange(null, null) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancel,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Non-blocking notice if permission denied / GPS unavailable
            AnimatedVisibility(
                visible = !locationNotice.isNullOrBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = locationNotice.orEmpty(),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (isLocationDisabledError) {
                            TextButton(
                                onClick = { TransportLocationHelper.openLocationSettings(context) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("${tagPrefix}_open_location_settings_button")
                            ) {
                                Text("تفعيل GPS", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Pickup Wilaya Chips & Quick Transport Hubs
            Text(
                text = "${strings.pickupWilayaLabel}: $pickupWilaya",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = IndigoAccent
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(transportWilayas, key = { "${tagPrefix}_pick_$it" }) { wilaya ->
                    FilterChip(
                        selected = pickupWilaya == wilaya,
                        onClick = { onPickupWilayaChange(wilaya) },
                        label = { Text(wilaya, fontSize = 11.sp) }
                    )
                }
            }

            // Quick Transport Pickup Landmarks for selected Wilaya
            Text(
                text = strings.quickPickupPlacesLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(pickupQuickPlaces, key = { idx, place -> "${tagPrefix}_pq_${idx}_${place.label}" }) { idx, place ->
                    val isChosen = pickupAddress == place.label
                    AssistChip(
                        onClick = {
                            onPickupAddressChange(place.label)
                            onCoordinatesChange(place.latitude, place.longitude)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = null,
                                tint = if (isChosen) EmeraldPrimary else IndigoAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                text = place.label.substringBefore(" •"),
                                fontSize = 11.sp,
                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("${tagPrefix}_pickup_quick_place_$idx")
                    )
                }
            }

            OutlinedTextField(
                value = pickupAddress,
                onValueChange = { raw ->
                    onPickupAddressChange(raw)
                    val parsedCoords = TransportLocationHelper.parseCoordinatesOrMapsUrl(raw)
                    if (parsedCoords != null) {
                        onCoordinatesChange(parsedCoords.first, parsedCoords.second)
                    } else if (raw.isBlank()) {
                        onCoordinatesChange(null, null)
                    }
                },
                label = { Text(strings.pickupAddressLabel) },
                placeholder = { Text("${strings.pickupAddressHint} • ${strings.pasteMapsCoordsHint}") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = EmeraldPrimary
                    )
                },
                trailingIcon = if (pickupAddress.isNotEmpty()) {
                    {
                        IconButton(onClick = {
                            onPickupAddressChange("")
                            onCoordinatesChange(null, null)
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.cancel, modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_pickup_input")
            )

            // Route Connector & Quick Swap Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )
                FilledTonalIconButton(
                    onClick = onSwapLocations,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${tagPrefix}_swap_route_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = strings.swapLocationsDesc,
                        tint = IndigoAccent
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                )
            }

            // Destination Wilaya Chips & Quick Landmarks
            Text(
                text = "${strings.destinationWilayaLabel}: $destinationWilaya",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldPrimary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(transportWilayas, key = { "${tagPrefix}_dest_$it" }) { wilaya ->
                    FilterChip(
                        selected = destinationWilaya == wilaya,
                        onClick = { onDestinationWilayaChange(wilaya) },
                        label = { Text(wilaya, fontSize = 11.sp) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(destQuickPlaces, key = { idx, place -> "${tagPrefix}_dq_${idx}_${place.label}" }) { idx, place ->
                    val isChosen = destinationAddress == place.label
                    AssistChip(
                        onClick = {
                            onDestinationAddressChange(place.label)
                            onDestinationCoordinatesChange(place.latitude, place.longitude)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                text = place.label.substringBefore(" •"),
                                fontSize = 11.sp,
                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("${tagPrefix}_dest_quick_place_$idx")
                    )
                }
            }

            OutlinedTextField(
                value = destinationAddress,
                onValueChange = { raw ->
                    onDestinationAddressChange(raw)
                    val parsedCoords = TransportLocationHelper.parseCoordinatesOrMapsUrl(raw)
                    if (parsedCoords != null) {
                        onDestinationCoordinatesChange(parsedCoords.first, parsedCoords.second)
                    } else if (raw.isBlank()) {
                        onDestinationCoordinatesChange(null, null)
                    }
                },
                label = { Text(strings.destinationAddressLabel) },
                placeholder = { Text(strings.destinationAddressHint) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                trailingIcon = if (destinationAddress.isNotEmpty()) {
                    {
                        IconButton(onClick = {
                            onDestinationAddressChange("")
                            onDestinationCoordinatesChange(null, null)
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = strings.cancel, modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                isError = showDestinationError && destinationAddress.isBlank(),
                supportingText = if (showDestinationError && destinationAddress.isBlank()) {
                    {
                        Text(
                            text = strings.enterDestinationError,
                            modifier = Modifier.testTag("${tagPrefix}_destination_error")
                        )
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_destination_input")
            )

            // Destination Coordinates Pinned Badge
            AnimatedVisibility(
                visible = destinationLat != null && destinationLng != null,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically()
            ) {
                val destCoordsText = if (destinationLat != null && destinationLng != null) {
                    String.format(Locale.US, "%.4f, %.4f", destinationLat, destinationLng)
                } else ""
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IndigoAccent.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${tagPrefix}_dest_gps_pinned_badge")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = null,
                                tint = IndigoAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${strings.destGpsPinnedBadge} ($destCoordsText)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDestinationCoordinatesChange(null, null) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.cancel,
                                tint = IndigoAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Route Preview & Destination Pin Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val center = TransportLocationHelper.getWilayaCenterCoordinates(destinationWilaya)
                        if (center != null) {
                            onDestinationCoordinatesChange(center.first, center.second)
                            if (destinationAddress.isBlank()) {
                                onDestinationAddressChange("وسط $destinationWilaya")
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_pin_dest_center_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PinDrop,
                        contentDescription = null,
                        tint = IndigoAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.pinDestinationGpsBtn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = IndigoAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val originQ = pickupAddress.trim().ifBlank { pickupWilaya }
                        val destQ = destinationAddress.trim().ifBlank { destinationWilaya }
                        val opened = TransportLocationHelper.openRouteInMaps(
                            context = context,
                            originLat = pickupLat,
                            originLng = pickupLng,
                            destLat = destinationLat,
                            destLng = destinationLng,
                            originQuery = originQ,
                            destQuery = destQ
                        )
                        if (!opened) {
                            Toast.makeText(context, strings.locationUnavailableFallback, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_preview_route_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.previewRouteInMapsBtn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Direct Contact Phone Input ("نيميروه")
            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { raw ->
                    val filtered = raw.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' || ch == '-' }
                    if (filtered.length <= 24) {
                        onPhoneNumberChange(filtered)
                    }
                },
                label = { Text(strings.contactPhoneInputLabel) },
                placeholder = { Text(strings.contactPhoneInputHint) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = null,
                        tint = IndigoAccent
                    )
                },
                trailingIcon = if (phoneNumber.count { it.isDigit() } >= 8) {
                    {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_phone_input")
            )
        }
    }
}
