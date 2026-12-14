package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.estimateTransportDistanceKm
import com.example.ui.components.transportWilayas
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class LocationFailureReason {
    PERMISSION_DENIED,
    LOCATION_DISABLED,
    UNAVAILABLE
}

class LocationFetchException(
    val reason: LocationFailureReason,
    message: String
) : Exception(message)

enum class TransportLocationPurpose(
    val id: String,
    val badgeLabelAr: String,
    val shortChipAr: String
) {
    PICKUP("PICKUP", "🚕 نقطة انطلاق للنقل", "نقطة الانطلاق"),
    MEETUP("MEETUP", "📍 نقطة التقاء السائق", "نقطة الالتقاء"),
    DROPOFF("DROPOFF", "🏁 وجهة التوصيل", "وجهة التوصيل"),
    GENERAL("GENERAL", "📌 موقع على الخريطة", "موقع عام");

    companion object {
        fun fromId(raw: String?): TransportLocationPurpose {
            if (raw.isNullOrBlank()) return GENERAL
            return entries.firstOrNull { it.id.equals(raw.trim(), ignoreCase = true) } ?: GENERAL
        }
    }
}

data class TransportQuickPlace(
    val label: String,
    val latitude: Double,
    val longitude: Double
)

data class ResolvedTransportLocation(
    val latitude: Double,
    val longitude: Double,
    val formattedAddress: String,
    val matchedWilaya: String? = null
)

data class ChatLocationPayload(
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val wilaya: String = "",
    val purpose: String = ""
) {
    val resolvedPurpose: TransportLocationPurpose
        get() = TransportLocationPurpose.fromId(purpose)
}

object TransportLocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.isLocationEnabled
            } else {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openLocationSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<ResolvedTransportLocation> {
        if (!hasLocationPermission(context)) {
            return Result.failure(
                LocationFetchException(
                    LocationFailureReason.PERMISSION_DENIED,
                    "يرجى منح صلاحية الموقع الجغرافي للمتابعة."
                )
            )
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.failure(
                LocationFetchException(
                    LocationFailureReason.UNAVAILABLE,
                    "خدمة الموقع غير متوفرة على هذا الجهاز."
                )
            )

        val immediateLastKnown = getBestLastKnownLocation(manager)
        val now = System.currentTimeMillis()
        if (immediateLastKnown == null && !isLocationEnabled(context)) {
            return Result.failure(
                LocationFetchException(
                    LocationFailureReason.LOCATION_DISABLED,
                    "خدمة تحديد الموقع (GPS) مطفأة في جهازك. فعّلها ثم أعد المحاولة."
                )
            )
        }
        val location = if (immediateLastKnown != null && (now - immediateLastKnown.time) in 0L..90_000L) {
            immediateLastKnown
        } else {
            val fused = withTimeoutOrNull(4_000L) {
                getFusedCurrentOrLastLocation(context)
            }
            fused ?: withTimeoutOrNull(5_500L) {
                getFreshOrBestLastLocation(context, manager)
            } ?: immediateLastKnown
        }

        if (location == null) {
            return if (!isLocationEnabled(context)) {
                Result.failure(
                    LocationFetchException(
                        LocationFailureReason.LOCATION_DISABLED,
                        "خدمة تحديد الموقع (GPS) مطفأة في جهازك. فعّلها ثم أعد المحاولة."
                    )
                )
            } else {
                Result.failure(
                    LocationFetchException(
                        LocationFailureReason.UNAVAILABLE,
                        "تعذر التقاط إشارة GPS حالياً. يمكنك تفعيل الموقع أو اختيار الولاية يدوياً."
                    )
                )
            }
        }

        val resolved = withContext(Dispatchers.IO) {
            reverseGeocodeLocation(context, location.latitude, location.longitude)
        }
        return Result.success(resolved)
    }

    @SuppressLint("MissingPermission")
    private suspend fun getFusedCurrentOrLastLocation(context: Context): Location? {
        val client = try {
            LocationServices.getFusedLocationProviderClient(context)
        } catch (_: Exception) {
            return null
        }

        val current = suspendCancellableCoroutine<Location?> { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            try {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
        if (current != null) return current

        return suspendCancellableCoroutine<Location?> { cont ->
            try {
                client.lastLocation
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getFreshOrBestLastLocation(
        context: Context,
        manager: LocationManager
    ): Location? {
        val lastKnown = getBestLastKnownLocation(manager)
        val now = System.currentTimeMillis()
        if (lastKnown != null && (now - lastKnown.time) in 0L..90_000L) {
            return lastKnown
        }

        val provider = when {
            safeProviderEnabled(manager, LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            safeProviderEnabled(manager, LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        } ?: return lastKnown

        val fresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    manager.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            @Suppress("DEPRECATION")
            suspendCancellableCoroutine<Location?> { cont ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(loc: Location) {
                        manager.removeUpdates(this)
                        if (cont.isActive) cont.resume(loc)
                    }

                    @Deprecated("Deprecated in Android SDK")
                    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                cont.invokeOnCancellation {
                    try {
                        manager.removeUpdates(listener)
                    } catch (_: Exception) {
                    }
                }
                try {
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        return fresh ?: lastKnown
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(manager: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (provider in providers) {
            val candidate = try {
                manager.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            } ?: continue
            if (best == null || candidate.time > best.time) {
                best = candidate
            }
        }
        return best
    }

    private fun safeProviderEnabled(manager: LocationManager, provider: String): Boolean {
        return try {
            manager.isProviderEnabled(provider)
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeLocation(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ResolvedTransportLocation {
        val coordLabel = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
        val geocoderAddress: Address? = try {
            if (!Geocoder.isPresent()) {
                null
            } else {
                val geocoder = Geocoder(context, Locale.getDefault())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    withTimeoutOrNull(2_000L) {
                        suspendCancellableCoroutine<Address?> { cont ->
                            try {
                                geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }
                            } catch (_: Exception) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    }
                } else {
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
            }
        } catch (_: Exception) {
            null
        }

        val parts = listOfNotNull(
            geocoderAddress?.thoroughfare?.takeIf { it.isNotBlank() },
            geocoderAddress?.subLocality?.takeIf { it.isNotBlank() },
            geocoderAddress?.locality?.takeIf { it.isNotBlank() },
            geocoderAddress?.adminArea?.takeIf { it.isNotBlank() }
        ).distinct()

        val formatted = if (parts.isNotEmpty()) {
            parts.joinToString("، ")
        } else {
            "GPS: $coordLabel"
        }

        val haystack = listOfNotNull(
            geocoderAddress?.adminArea,
            geocoderAddress?.locality,
            geocoderAddress?.subAdminArea,
            geocoderAddress?.getAddressLine(0)
        ).joinToString(" ")

        val matched = matchWilaya(haystack)
        return ResolvedTransportLocation(
            latitude = latitude,
            longitude = longitude,
            formattedAddress = formatted,
            matchedWilaya = matched
        )
    }

    fun matchWilaya(rawText: String): String? {
        if (rawText.isBlank()) return null
        val normalized = rawText.lowercase(Locale.ROOT)
        val specificWilayaPairs = listOf(
            "oran" to "وهران (31)",
            "وهران" to "وهران (31)",
            "constantine" to "قسنطينة (25)",
            "قسنطينة" to "قسنطينة (25)",
            "setif" to "سطيف (19)",
            "sétif" to "سطيف (19)",
            "سطيف" to "سطيف (19)",
            "annaba" to "عنابة (23)",
            "عنابة" to "عنابة (23)",
            "blida" to "البليدة (09)",
            "البليدة" to "البليدة (09)",
            "tizi ouzou" to "تيزي وزو (15)",
            "تيزي وزو" to "تيزي وزو (15)",
            "bejaia" to "بجاية (06)",
            "béjaïa" to "بجاية (06)",
            "بجاية" to "بجاية (06)",
            "tlemcen" to "تلمسان (13)",
            "تلمسان" to "تلمسان (13)",
            "batna" to "باتنة (05)",
            "باتنة" to "باتنة (05)",
            "biskra" to "بسكرة (07)",
            "بسكرة" to "بسكرة (07)",
            "ouargla" to "ورقلة (30)",
            "ورقلة" to "ورقلة (30)",
            "chlef" to "الشلف (02)",
            "الشلف" to "الشلف (02)",
            "medea" to "المدية (26)",
            "médéa" to "المدية (26)",
            "المدية" to "المدية (26)",
            "bordj bou arreridj" to "برج بوعريريج (34)",
            "برج بوعريريج" to "برج بوعريريج (34)",
            "msila" to "المسيلة (28)",
            "m'sila" to "المسيلة (28)",
            "المسيلة" to "المسيلة (28)",
            "boumerdes" to "بومرداس (35)",
            "boumerdès" to "بومرداس (35)",
            "بومرداس" to "بومرداس (35)",
            "tipaza" to "تيبازة (42)",
            "تيبازة" to "تيبازة (42)",
            "ghardaia" to "غرداية (47)",
            "ghardaïa" to "غرداية (47)",
            "غرداية" to "غرداية (47)",
            "bechar" to "بشار (08)",
            "béchar" to "بشار (08)",
            "بشار" to "بشار (08)"
        )
        specificWilayaPairs.firstOrNull { (key, _) -> normalized.contains(key) }?.let { return it.second }
        transportWilayas.firstOrNull { wilaya ->
            val clean = wilaya.substringBefore(" (").trim().lowercase(Locale.ROOT)
            clean != "الجزائر" && normalized.contains(clean)
        }?.let { return it }

        val algiersRegex = Regex("""\b(algiers|alger)\b""")
        if (algiersRegex.containsMatchIn(normalized) || normalized.contains("الجزائر")) {
            return "الجزائر (16)"
        }
        return null
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (earthRadiusKm * c).roundToInt().coerceAtLeast(1)
    }

    fun calculateBestDistanceKm(
        pickupWilaya: String,
        destinationWilaya: String,
        pickupAddress: String,
        destinationAddress: String,
        pickupLat: Double?,
        pickupLng: Double?,
        dropoffLat: Double?,
        dropoffLng: Double?
    ): Int {
        if (pickupLat != null && pickupLng != null && dropoffLat != null && dropoffLng != null) {
            return haversineKm(pickupLat, pickupLng, dropoffLat, dropoffLng)
        }
        val origin = if (pickupLat != null && pickupLng != null) {
            pickupLat to pickupLng
        } else {
            getWilayaCenterCoordinates(pickupWilaya)
        }
        val dest = if (dropoffLat != null && dropoffLng != null) {
            dropoffLat to dropoffLng
        } else {
            getWilayaCenterCoordinates(destinationWilaya)
        }
        if (origin != null && dest != null && !pickupWilaya.equals(destinationWilaya, ignoreCase = true)) {
            return haversineKm(origin.first, origin.second, dest.first, dest.second)
        }
        return estimateTransportDistanceKm(
            pickupWilaya = pickupWilaya,
            destinationWilaya = destinationWilaya,
            pickupAddress = pickupAddress,
            destinationAddress = destinationAddress
        )
    }

    private val COORD_PATTERNS = listOf(
        Regex("""geo:\s*(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})""", RegexOption.IGNORE_CASE),
        Regex("""!3d(-?\d{1,2}\.\d{3,})!4d(-?\d{1,3}\.\d{3,})"""),
        Regex("""@(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})"""),
        Regex("""[?&](?:q|query|ll|daddr|destination|saddr)=(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})""", RegexOption.IGNORE_CASE),
        Regex("""(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})""")
    )

    fun parseCoordinatesOrMapsUrl(raw: String): Pair<Double, Double>? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val decoded = try {
            Uri.decode(trimmed)
        } catch (_: Exception) {
            trimmed
        }
        for (pattern in COORD_PATTERNS) {
            val match = pattern.find(decoded) ?: continue
            val lat = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: continue
            val lng = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                return lat to lng
            }
        }
        return null
    }

    fun getTransportQuickPlaces(wilaya: String): List<TransportQuickPlace> {
        val cleanName = wilaya.substringBefore(" (").trim().ifBlank { "الجزائر" }
        val (lat, lng) = getWilayaCenterCoordinates(wilaya) ?: (36.7538 to 3.0588)
        return listOf(
            TransportQuickPlace("وسط مدينة $cleanName", lat, lng),
            TransportQuickPlace("محطة المسافرين • $cleanName", lat + 0.012, lng + 0.014),
            TransportQuickPlace("المركز الجامعي • $cleanName", lat - 0.011, lng + 0.010),
            TransportQuickPlace("المستشفى المركزي • $cleanName", lat + 0.008, lng - 0.012)
        )
    }

    fun buildMapsUri(
        latitude: Double?,
        longitude: Double?,
        addressQuery: String
    ): Uri {
        return if (latitude != null && longitude != null) {
            val encodedLabel = Uri.encode(addressQuery.ifBlank { "litpro pickup" })
            Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        } else {
            val encodedQuery = Uri.encode(addressQuery.ifBlank { "الجزائر" })
            Uri.parse("geo:0,0?q=$encodedQuery")
        }
    }

    fun buildRouteMapsUri(
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        originQuery: String,
        destQuery: String
    ): Uri {
        val originParam = if (originLat != null && originLng != null) {
            "$originLat,$originLng"
        } else {
            originQuery.trim().ifBlank { "الجزائر" }
        }
        val destParam = if (destLat != null && destLng != null) {
            "$destLat,$destLng"
        } else {
            destQuery.trim().ifBlank { originParam }
        }
        return Uri.parse(
            "https://www.google.com/maps/dir/?api=1&origin=${Uri.encode(originParam)}&destination=${Uri.encode(destParam)}&travelmode=driving"
        )
    }

    fun openLocationInMaps(
        context: Context,
        latitude: Double?,
        longitude: Double?,
        addressQuery: String
    ): Boolean {
        val geoUri = buildMapsUri(latitude, longitude, addressQuery)
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webUri = if (latitude != null && longitude != null) {
            Uri.parse("https://maps.google.com/?q=$latitude,$longitude")
        } else {
            Uri.parse("https://maps.google.com/?q=${Uri.encode(addressQuery.ifBlank { "Algeria" })}")
        }
        val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (geoIntent.resolveActivity(context.packageManager) != null) {
            try {
                context.startActivity(geoIntent)
                return true
            } catch (_: Exception) {
            }
        }
        return try {
            context.startActivity(webIntent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(geoIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openNavigationToLocation(
        context: Context,
        latitude: Double?,
        longitude: Double?,
        addressQuery: String
    ): Boolean {
        val navTarget = if (latitude != null && longitude != null) {
            "$latitude,$longitude"
        } else {
            Uri.encode(addressQuery.ifBlank { "الجزائر" })
        }
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$navTarget")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (navIntent.resolveActivity(context.packageManager) != null) {
            try {
                context.startActivity(navIntent)
                return true
            } catch (_: Exception) {
            }
        }
        return openLocationInMaps(context, latitude, longitude, addressQuery)
    }

    fun openRouteInMaps(
        context: Context,
        originLat: Double?,
        originLng: Double?,
        destLat: Double?,
        destLng: Double?,
        originQuery: String,
        destQuery: String
    ): Boolean {
        val routeUri = buildRouteMapsUri(
            originLat = originLat,
            originLng = originLng,
            destLat = destLat,
            destLng = destLng,
            originQuery = originQuery,
            destQuery = destQuery
        )
        val routeIntent = Intent(Intent.ACTION_VIEW, routeUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(routeIntent)
            true
        } catch (_: Exception) {
            openLocationInMaps(
                context = context,
                latitude = originLat ?: destLat,
                longitude = originLng ?: destLng,
                addressQuery = originQuery.ifBlank { destQuery }
            )
        }
    }

    private const val CHAT_LOCATION_PREFIX = "LOC_V1|"

    fun encodeChatLocationPayload(
        latitude: Double,
        longitude: Double,
        address: String,
        wilaya: String = "",
        purpose: String = ""
    ): String {
        val cleanAddr = address.replace("|", " ").trim().ifBlank {
            String.format(Locale.US, "GPS %.4f, %.4f", latitude, longitude)
        }.take(240)
        val cleanWilaya = wilaya.replace("|", " ").trim().take(80)
        val cleanPurpose = purpose.replace("|", " ").trim().take(32)
        return if (cleanPurpose.isBlank()) {
            String.format(
                Locale.US,
                "%s%.6f|%.6f|%s|%s",
                CHAT_LOCATION_PREFIX,
                latitude,
                longitude,
                cleanAddr,
                cleanWilaya
            )
        } else {
            String.format(
                Locale.US,
                "%s%.6f|%.6f|%s|%s|%s",
                CHAT_LOCATION_PREFIX,
                latitude,
                longitude,
                cleanAddr,
                cleanWilaya,
                cleanPurpose
            )
        }
    }

    fun parseChatLocationPayload(raw: String): ChatLocationPayload? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(CHAT_LOCATION_PREFIX)) return null
        val parts = trimmed.split("|")
        if (parts.size < 4) return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        val lng = parts[2].trim().toDoubleOrNull() ?: return null
        val address = parts[3].trim().ifBlank {
            String.format(Locale.US, "%.5f, %.5f", lat, lng)
        }
        val wilaya = parts.getOrNull(4)?.trim().orEmpty()
        val purpose = parts.getOrNull(5)?.trim().orEmpty()
        return ChatLocationPayload(
            latitude = lat,
            longitude = lng,
            address = address,
            wilaya = wilaya,
            purpose = purpose
        )
    }

    private val WILAYA_CENTER_COORDS: Map<String, Pair<Double, Double>> = mapOf(
        "الجزائر (16)" to (36.7538 to 3.0588),
        "وهران (31)" to (35.6971 to -0.6308),
        "قسنطينة (25)" to (36.3650 to 6.6147),
        "سطيف (19)" to (36.1898 to 5.4108),
        "عنابة (23)" to (36.9000 to 7.7667),
        "البليدة (09)" to (36.4700 to 2.8277),
        "تيزي وزو (15)" to (36.7118 to 4.0459),
        "بجاية (06)" to (36.7525 to 5.0556),
        "تلمسان (13)" to (34.8783 to -1.3150),
        "باتنة (05)" to (35.5559 to 6.1741),
        "بسكرة (07)" to (34.8504 to 5.7280),
        "ورقلة (30)" to (31.9493 to 5.3250),
        "الشلف (02)" to (36.1652 to 1.3345),
        "المدية (26)" to (36.2642 to 2.7539),
        "برج بوعريريج (34)" to (36.0732 to 4.7611),
        "المسيلة (28)" to (35.7058 to 4.5419),
        "بومرداس (35)" to (36.7664 to 3.4772),
        "تيبازة (42)" to (36.5897 to 2.4475),
        "غرداية (47)" to (32.4909 to 3.6735),
        "بشار (08)" to (31.6167 to -2.2167),
        "أدرار (01)" to (27.8742 to -0.2939),
        "الأغواط (03)" to (33.8000 to 2.8651),
        "أم البواقي (04)" to (35.8754 to 7.1135),
        "تمنراست (11)" to (22.7850 to 5.5228),
        "تبسة (12)" to (35.4042 to 8.1242),
        "تيارت (14)" to (35.3710 to 1.3170),
        "الجلفة (17)" to (34.6728 to 3.2630),
        "جيجل (18)" to (36.8205 to 5.7667),
        "سعيدة (20)" to (34.8303 to 0.1517),
        "سكيكدة (21)" to (36.8762 to 6.9092),
        "سيدي بلعباس (22)" to (35.1899 to -0.6308),
        "قالمة (24)" to (36.4621 to 7.4261),
        "مستغانم (27)" to (35.9311 to 0.0892),
        "معسكر (29)" to (35.3966 to 0.1403),
        "البيض (32)" to (33.6832 to 1.0193),
        "إليزي (33)" to (26.4833 to 8.4667),
        "الطارف (36)" to (36.7672 to 8.3138),
        "تندوف (37)" to (27.6711 to -8.1474),
        "تيسمسيلت (38)" to (35.6072 to 1.8108),
        "الوادي (39)" to (33.3683 to 6.8674),
        "خنشلة (40)" to (35.4358 to 7.1433),
        "سوق أهراس (41)" to (36.2864 to 7.9511),
        "ميلة (43)" to (36.4503 to 6.2644),
        "عين الدفلى (44)" to (36.2640 to 1.9679),
        "النعامة (45)" to (33.2667 to -0.3167),
        "عين تموشنت (46)" to (35.2975 to -1.1404),
        "غليزان (48)" to (35.7373 to 0.5560)
    )

    fun getWilayaCenterCoordinates(wilaya: String): Pair<Double, Double>? {
        val trimmed = wilaya.trim()
        if (trimmed.isBlank()) return null
        WILAYA_CENTER_COORDS[trimmed]?.let { return it }
        val lower = trimmed.lowercase(Locale.ROOT)
        return WILAYA_CENTER_COORDS.entries.firstOrNull { (key, _) ->
            val name = key.substringBefore(" (").trim().lowercase(Locale.ROOT)
            val code = key.substringAfter("(", "").substringBefore(")").trim()
            lower.contains(name) || (code.isNotBlank() && lower.contains("($code)"))
        }?.value
    }
}
