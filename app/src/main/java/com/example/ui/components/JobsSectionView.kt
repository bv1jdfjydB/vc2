package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.JobListing
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// -------------------------------------------------------------
// Wholesale Stock Models & Categories
// -------------------------------------------------------------

enum class StockCategory(val titleAr: String, val icon: ImageVector) {
    ALL("الكل", Icons.Default.AllInclusive),
    SUPERETTE("سوبيرات ومواد غذائية", Icons.Default.ShoppingCart),
    PHONES("هواتف وإلكترونيات", Icons.Default.PhoneAndroid),
    CLOTHING("قش وألبسة", Icons.Default.ShoppingBag),
    ACCESSORIES("إكسسوارات وساعات", Icons.Default.Watch),
    HOME_APPLIANCES("أدوات منزلية", Icons.Default.Home),
    COSMETICS("كوزميتيك وتجميل", Icons.Default.Spa),
    SPARE_PARTS("قطع غيار ومعدات", Icons.Default.Build)
}

enum class SaleType(val titleAr: String) {
    ALL("الكل"),
    WHOLESALE("بالجملة"),
    RETAIL("بالتجزئة (فرد)"),
    BOTH("جملة وتجزئة")
}

data class WholesaleStockItem(
    val id: String,
    val title: String,
    val description: String,
    val price: Double,
    val priceUnit: String = "د.ج / كرتونة",
    val minOrderQuantity: String = "5 كراتين",
    val imageUrl: String,
    val category: StockCategory,
    val saleType: SaleType,
    val wilaya: String,
    val storeName: String,
    val sellerId: String,
    val sellerName: String,
    val sellerHandle: String = "@seller",
    val sellerAvatar: String = "",
    val sellerPhone: String = "",
    val isVerifiedStore: Boolean = true,
    val availableQuantity: String = "متوفر",
    val isSaved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun fromEntity(entity: WholesaleProductEntity): WholesaleStockItem {
            val cat = StockCategory.values().firstOrNull { it.name == entity.category } ?: StockCategory.SUPERETTE
            val sType = SaleType.values().firstOrNull { it.name == entity.saleType && it != SaleType.ALL } ?: SaleType.WHOLESALE
            return WholesaleStockItem(
                id = entity.id,
                title = entity.title,
                description = entity.description,
                price = entity.price,
                priceUnit = entity.priceUnit,
                minOrderQuantity = entity.minOrderQuantity,
                imageUrl = entity.imageUrl,
                category = cat,
                saleType = sType,
                wilaya = entity.wilaya,
                storeName = entity.storeName,
                sellerId = entity.sellerId,
                sellerName = entity.sellerName,
                sellerHandle = entity.sellerHandle,
                sellerAvatar = entity.sellerAvatar,
                sellerPhone = entity.sellerPhone,
                isVerifiedStore = entity.isVerifiedStore,
                availableQuantity = entity.availableQuantity,
                isSaved = entity.isSaved,
                createdAt = entity.createdAt
            )
        }
    }
}

val algerianWilayasList = listOf(
    "الكل",
    "الجزائر",
    "سطيف",
    "وهران",
    "قسنطينة",
    "البليدة",
    "أم البواقي",
    "باتنة",
    "تلمسان",
    "بجاية",
    "تيزي وزو",
    "عنابة",
    "المسيلة",
    "برج بوعريريج"
)

private fun formatRemainingCountdown(remainingMs: Long): String {
    if (remainingMs <= 0L) return "مفعّل الآن"
    val totalSeconds = remainingMs / 1000L
    val days = totalSeconds / 86400L
    val hours = (totalSeconds % 86400L) / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        days > 0 -> "$days يوم و $hours ساعة و $minutes دقيقة"
        hours > 0 -> "$hours ساعة و $minutes دقيقة و $seconds ثانية"
        else -> "$minutes دقيقة و $seconds ثانية"
    }
}

// -------------------------------------------------------------
// Wholesale & Stock Store Main Composable
// -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobsSectionView(
    wholesaleProducts: List<WholesaleProductEntity> = emptyList(),
    onContactSeller: (UserProfileEntity) -> Unit = {},
    currentUser: UserProfileEntity? = null,
    onRequestWholesaleActivation: (storeName: String, licenseNumber: String, phone: String, wilaya: String, onDone: (Result<UserProfileEntity>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onPublishWholesaleProduct: (WholesaleProductEntity, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onDeleteWholesaleProduct: (String) -> Unit = {},
    onToggleSaveProduct: (productId: String, currentSaved: Boolean) -> Unit = { _, _ -> },
    onOpenKycVerification: () -> Unit = {},
    jobs: List<JobListing> = emptyList(),
    onApplyToJob: (String) -> Unit = {},
    onToggleSaveJob: (String) -> Unit = {},
    transportAccounts: List<TransportAccount> = emptyList(),
    myTransportAccount: TransportAccount? = null,
    myTransportRides: List<TransportRide> = emptyList(),
    openTransportRides: List<TransportRide> = emptyList(),
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onRequestTransportRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onAcceptTransportRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onUpdateTransportRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _, onDone -> onDone(Result.success(Unit)) },
    onOpenRideRequestScreen: (() -> Unit)? = null,
    onOpenDriverDashboardScreen: (() -> Unit)? = null,
    onSendTransportLocationToPeer: ((peer: UserProfileEntity, locationPayload: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var activeMarketSection by remember { mutableStateOf("WHOLESALE") } // "WHOLESALE" or "TRANSPORT"
    val stockItems = remember(wholesaleProducts) {
        wholesaleProducts.map { WholesaleStockItem.fromEntity(it) }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(StockCategory.ALL) }
    var selectedSaleType by remember { mutableStateOf(SaleType.ALL) }
    var selectedWilaya by remember { mutableStateOf("الكل") }

    var showAddStockModal by remember { mutableStateOf(false) }
    var showActivationRequestDialog by remember { mutableStateOf(false) }
    var showPendingInfoDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current

    // Live clock ticker for the 48-hour (2-day) merchant activation countdown
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(currentUser?.wholesaleStatus, currentUser?.wholesaleActivationAt) {
        while (currentUser?.wholesaleStatus == "PENDING_REVIEW") {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val isMerchantActivated = remember(currentUser?.wholesaleStatus, currentUser?.wholesaleActivationAt, nowMillis) {
        currentUser != null && (
            currentUser.wholesaleStatus == "ACTIVATED" ||
                (currentUser.wholesaleStatus == "PENDING_REVIEW" &&
                    currentUser.wholesaleActivationAt > 0L &&
                    nowMillis >= currentUser.wholesaleActivationAt)
            )
    }
    val isPendingActivation = remember(currentUser?.wholesaleStatus, isMerchantActivated) {
        currentUser?.wholesaleStatus == "PENDING_REVIEW" && !isMerchantActivated
    }
    val remainingActivationMs = remember(currentUser?.wholesaleActivationAt, nowMillis, isPendingActivation) {
        if (isPendingActivation && currentUser != null) {
            (currentUser.wholesaleActivationAt - nowMillis).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    // Filter Logic
    val filteredStockList = remember(stockItems, searchQuery, selectedCategory, selectedSaleType, selectedWilaya) {
        stockItems.filter { item ->
            val matchesCategory = selectedCategory == StockCategory.ALL || item.category == selectedCategory
            val matchesSaleType = when (selectedSaleType) {
                SaleType.ALL -> true
                SaleType.WHOLESALE -> item.saleType == SaleType.WHOLESALE || item.saleType == SaleType.BOTH
                SaleType.RETAIL -> item.saleType == SaleType.RETAIL || item.saleType == SaleType.BOTH
                SaleType.BOTH -> item.saleType == SaleType.BOTH
            }
            val matchesWilaya = if (selectedWilaya == "الكل") true else item.wilaya.contains(selectedWilaya, ignoreCase = true)
            val matchesQuery = if (searchQuery.isBlank()) true else {
                item.title.contains(searchQuery, ignoreCase = true) ||
                    item.description.contains(searchQuery, ignoreCase = true) ||
                    item.storeName.contains(searchQuery, ignoreCase = true) ||
                    item.wilaya.contains(searchQuery, ignoreCase = true)
            }

            matchesCategory && matchesSaleType && matchesWilaya && matchesQuery
        }
    }

    fun handlePrimaryActionClick() {
        when {
            isMerchantActivated -> showAddStockModal = true
            isPendingActivation -> showPendingInfoDialog = true
            else -> showActivationRequestDialog = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 2-Mode Market Hub Switcher: Wholesale vs Yassir Transport
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isWholesale = activeMarketSection == "WHOLESALE"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isWholesale) EmeraldPrimary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { activeMarketSection = "WHOLESALE" }
                        .testTag("market_tab_wholesale")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = null,
                            tint = if (isWholesale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "سوق الجملة",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isWholesale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                val isTransport = activeMarketSection == "TRANSPORT"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isTransport) IndigoAccent else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { activeMarketSection = "TRANSPORT" }
                        .testTag("market_tab_transport")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalTaxi,
                            contentDescription = null,
                            tint = if (isTransport) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.storeTabTransport,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isTransport) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (activeMarketSection == "TRANSPORT") {
            TransportRideSection(
                currentUser = currentUser,
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myRides = myTransportRides,
                openRides = openTransportRides,
                onSaveTransportAccount = onSaveTransportAccount,
                onToggleDriverOnline = onToggleDriverOnline,
                onRequestRide = onRequestTransportRide,
                onAcceptRide = onAcceptTransportRide,
                onUpdateRideStatus = onUpdateTransportRideStatus,
                onOpenChatWithUser = onContactSeller,
                onOpenRideRequestScreen = onOpenRideRequestScreen,
                onOpenDriverDashboardScreen = onOpenDriverDashboardScreen,
                onSendLocationToPeer = onSendTransportLocationToPeer,
                modifier = Modifier.fillMaxSize()
            )
            return@Column
        }

        // Top Store Header Banner
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                            Text(
                                text = "سوق الجملة والسطوك",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "منتجات حقيقية وموثّقة من تجار مفعّلين فقط عبر 58 ولاية",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }

                    Button(
                        onClick = { handlePrimaryActionClick() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isMerchantActivated -> EmeraldPrimary
                                isPendingActivation -> AmberGold
                                else -> IndigoAccent
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wholesale_primary_action_button")
                    ) {
                        Icon(
                            imageVector = when {
                                isMerchantActivated -> Icons.Default.Add
                                isPendingActivation -> Icons.Default.HourglassTop
                                else -> Icons.Default.VerifiedUser
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                isMerchantActivated -> "إضافة منتج"
                                isPendingActivation -> "قيد التفعيل"
                                else -> "تفعيل متجر"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Merchant Activation Gate Status Card
                when {
                    isMerchantActivated -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldPrimary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wholesale_activated_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "تاجر مفعل",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                val storeTitle = currentUser?.wholesaleStoreName?.ifBlank { currentUser.companyName } ?: ""
                                Text(
                                    text = if (storeTitle.isNotBlank()) "متجرك ($storeTitle) مفعّل للنشر في سوق الجملة" else "حسابك مفعّل لنشر المنتجات في سوق الجملة",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    isPendingActivation -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberGold.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPendingInfoDialog = true }
                                .testTag("wholesale_pending_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = "قيد المراجعة",
                                    tint = AmberGold,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "طلب التفعيل قيد المراجعة — التفعيل بعد يومين (48 ساعة)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "الوقت المتبقي: ${formatRemainingCountdown(remainingActivationMs)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AmberGold
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "تفاصيل التفعيل",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IndigoAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wholesale_locked_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "يتطلب التفعيل",
                                    tint = IndigoAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "نشر المنتجات مقتصر على التجار المفعّلين فقط",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "اطلب تفعيل متجرك الآن ليتم تفعيله بعد يومين (48 ساعة) وتتمكن من نشر منتجاتك.",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                        lineHeight = 15.sp
                                    )
                                }
                                TextButton(
                                    onClick = { showActivationRequestDialog = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("request_wholesale_activation_button")
                                ) {
                                    Text("تفعيل", fontWeight = FontWeight.Black, fontSize = 12.sp, color = IndigoAccent)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن بضاعة أو اسم المتجر...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "مسح", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wholesale_search_input")
                )
            }
        }

        // Sale Type Filter Tabs (الكل / بالجملة / بالتجزئة / كلاهما)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SaleType.values().forEach { type ->
                val isSelected = selectedSaleType == type
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedSaleType = type }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = type.titleAr,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Location / Wilaya Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(algerianWilayasList) { wilaya ->
                val isSelected = selectedWilaya == wilaya
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedWilaya = wilaya },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else EmeraldPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = { Text(wilaya, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = IndigoAccent,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        // Categories Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(StockCategory.values()) { category ->
                val isSelected = selectedCategory == category
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedCategory = category },
                    leadingIcon = {
                        Icon(
                            imageVector = category.icon,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(category.titleAr, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        // Results Count Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${filteredStockList.size} منتج موثّق",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            if (selectedWilaya != "الكل" || selectedCategory != StockCategory.ALL || selectedSaleType != SaleType.ALL || searchQuery.isNotBlank()) {
                Text(
                    text = "إعادة ضبط الفلاتر",
                    fontSize = 11.sp,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        selectedCategory = StockCategory.ALL
                        selectedSaleType = SaleType.ALL
                        selectedWilaya = "الكل"
                        searchQuery = ""
                    }
                )
            }
        }

        // Main Stock Grid List or Clean Verified Empty State
        if (filteredStockList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .testTag("wholesale_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (stockItems.isEmpty()) Icons.Default.VerifiedUser else Icons.Default.Inventory2,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Text(
                        text = if (stockItems.isEmpty()) "سوق الجملة خالٍ من المنتجات المجهولة" else "لا توجد منتجات مطابقة لبحثك",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (stockItems.isEmpty()) {
                            when {
                                isMerchantActivated -> "حسابك مفعّل الآن! يمكنك إضافة أول منتج حقيقي لمتجرك ليظهر لجميع المشترين."
                                isPendingActivation -> "طلب التفعيل قيد المراجعة وسيتم فتح نشر المنتجات بعد يومين (المتبقي: ${formatRemainingCountdown(remainingActivationMs)})."
                                else -> "يظهر هنا فقط منتجات التجار المفعّلين والموثوقين. اطلب تفعيل متجرك الآن (يُفعّل بعد يومين) لتبدأ البيع."
                            }
                        } else {
                            "جرب تغيير الولاية أو الصنف أو مسح عبارة البحث."
                        },
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = { handlePrimaryActionClick() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isMerchantActivated -> EmeraldPrimary
                                isPendingActivation -> AmberGold
                                else -> IndigoAccent
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wholesale_empty_cta_button")
                    ) {
                        Text(
                            text = when {
                                isMerchantActivated -> "أضف منتجاً الآن"
                                isPendingActivation -> "عرض حالة التفعيل (48 ساعة)"
                                else -> "طلب تفعيل نشر المنتجات"
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredStockList, key = { it.id }) { item ->
                    val isOwnProduct = currentUser?.id != null && item.sellerId == currentUser.id
                    StockCard(
                        item = item,
                        isOwnProduct = isOwnProduct,
                        onContactSeller = {
                            val sellerUser = UserProfileEntity(
                                id = item.sellerId,
                                name = item.sellerName,
                                handle = item.sellerHandle,
                                companyName = item.storeName,
                                wilaya = item.wilaya,
                                avatarUrl = item.sellerAvatar,
                                accountType = "BUSINESS",
                                verificationStatus = if (item.isVerifiedStore) "VERIFIED_BUSINESS" else "UNVERIFIED",
                                bio = "تاجر معتمد في سوق الجملة والسطوك - ${item.storeName}"
                            )
                            onContactSeller(sellerUser)
                        },
                        onCallSeller = {
                            if (item.sellerPhone.isBlank()) {
                                Toast.makeText(context, "يمكنك مراسلة التاجر مباشرة عبر الدردشة.", Toast.LENGTH_SHORT).show()
                            } else {
                                val intent = Intent(Intent.ACTION_DIAL).apply {
                                    data = Uri.parse("tel:${item.sellerPhone}")
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "رقم هاتف المتجر: ${item.sellerPhone}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onToggleSave = {
                            onToggleSaveProduct(item.id, item.isSaved)
                        },
                        onDeleteProduct = {
                            onDeleteWholesaleProduct(item.id)
                            Toast.makeText(context, "تم حذف المنتج من سوق الجملة", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    // Modal: Request Wholesale Seller Activation (2-Day / 48h Rule)
    if (showActivationRequestDialog) {
        WholesaleActivationRequestDialog(
            currentUser = currentUser,
            onDismiss = { showActivationRequestDialog = false },
            onSubmitRequest = { storeName, licenseNumber, phone, wilaya, onError ->
                onRequestWholesaleActivation(storeName, licenseNumber, phone, wilaya) { result ->
                    result.onSuccess {
                        showActivationRequestDialog = false
                        Toast.makeText(
                            context,
                            "تم إرسال طلب التفعيل! سيتم تفعيل نشر المنتجات بعد يومين (48 ساعة).",
                            Toast.LENGTH_LONG
                        ).show()
                    }.onFailure { err ->
                        onError(err.localizedMessage ?: "تعذر إرسال طلب التفعيل. تحقق من اتصال الإنترنت.")
                    }
                }
            }
        )
    }

    // Modal: Pending 48-Hour Countdown Info
    if (showPendingInfoDialog && currentUser != null) {
        val activationDateFormatted = remember(currentUser.wholesaleActivationAt) {
            SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(currentUser.wholesaleActivationAt))
        }
        AlertDialog(
            onDismissRequest = { showPendingInfoDialog = false },
            icon = {
                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = AmberGold, modifier = Modifier.size(34.dp))
            },
            title = {
                Text("حساب التاجر قيد المراجعة", fontWeight = FontWeight.Black, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "حمايةً لسوق الجملة ومنع المنتجات المجهولة، يتم تفعيل ميزة نشر المنتجات بعد مرور يومين (48 ساعة) من طلب التفعيل.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberGold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("المتجر: ${currentUser.wholesaleStoreName.ifBlank { currentUser.companyName }}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Text("رقم الوثيقة التجارية: ${currentUser.wholesaleLicenseNumber}", fontSize = 12.sp)
                            Text("موعد التفعيل: $activationDateFormatted", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("الوقت المتبقي: ${formatRemainingCountdown(remainingActivationMs)}", fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = AmberGold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPendingInfoDialog = false
                        onOpenKycVerification()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent)
                ) {
                    Text("إكمال توثيق KYC")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPendingInfoDialog = false }) {
                    Text("حسناً")
                }
            }
        )
    }

    // Modal: Add Verified Wholesale Product (Only unlocked when isMerchantActivated == true)
    if (showAddStockModal && isMerchantActivated) {
        AddStockDialog(
            currentUser = currentUser,
            onDismiss = { showAddStockModal = false },
            onPublishStock = { newEntity, onError ->
                onPublishWholesaleProduct(newEntity) { result ->
                    result.onSuccess {
                        showAddStockModal = false
                        Toast.makeText(context, "تم نشر المنتج الموثّق بنجاح في سوق الجملة!", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        onError(err.localizedMessage ?: "تعذر نشر المنتج. تأكد من تفعيل حسابك واتصالك بالإنترنت.")
                    }
                }
            }
        )
    }
}

// -------------------------------------------------------------
// Wholesale Activation Request Dialog (48h Verification Gate)
// -------------------------------------------------------------

@Composable
fun WholesaleActivationRequestDialog(
    currentUser: UserProfileEntity?,
    onDismiss: () -> Unit,
    onSubmitRequest: (
        storeName: String,
        licenseNumber: String,
        phone: String,
        wilaya: String,
        onError: (String) -> Unit
    ) -> Unit
) {
    var storeName by remember { mutableStateOf(currentUser?.companyName.orEmpty()) }
    var licenseNumber by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(currentUser?.phone.orEmpty()) }
    var wilaya by remember { mutableStateOf(currentUser?.wilaya?.ifBlank { "الجزائر" } ?: "الجزائر") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = IndigoAccent)
                Text("طلب تفعيل بائع في سوق الجملة", fontSize = 15.5.sp, fontWeight = FontWeight.Black)
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = IndigoAccent.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "لضمان عدم وجود منتجات مجهولة، يتم تفعيل حساب التاجر بعد يومين (48 ساعة) من إرسال طلب التفعيل.",
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it; validationError = null },
                        label = { Text("اسم المتجر أو المؤسسة *") },
                        placeholder = { Text("مثال: مؤسسة النور للتوزيع") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_store_name_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = licenseNumber,
                        onValueChange = { licenseNumber = it; validationError = null },
                        label = { Text("رقم السجل التجاري / بطاقة التاجر أو الحرفي *") },
                        placeholder = { Text("مثال: 16B0987123") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_license_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; validationError = null },
                        label = { Text("رقم الهاتف المهني للتواصل *") },
                        placeholder = { Text("0550123456") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_phone_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = wilaya,
                        onValueChange = { wilaya = it; validationError = null },
                        label = { Text("الولاية / المقر *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activation_wilaya_input")
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationError.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanStore = storeName.trim()
                    val cleanLicense = licenseNumber.trim()
                    val cleanPhone = phone.trim()
                    val cleanWilaya = wilaya.trim()
                    when {
                        cleanStore.length < 2 -> validationError = "يرجى إدخال اسم المتجر أو المؤسسة."
                        cleanLicense.length < 3 -> validationError = "يرجى إدخال رقم السجل التجاري أو بطاقة النشاط."
                        cleanPhone.filter { it.isDigit() }.length < 6 -> validationError = "يرجى إدخال رقم هاتف صالح."
                        cleanWilaya.isEmpty() -> validationError = "يرجى تحديد الولاية."
                        else -> {
                            isSubmitting = true
                            validationError = null
                            onSubmitRequest(cleanStore, cleanLicense, cleanPhone, cleanWilaya) { msg ->
                                isSubmitting = false
                                validationError = msg
                            }
                        }
                    }
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_wholesale_activation_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("إرسال طلب التفعيل (48 ساعة)", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("إلغاء")
            }
        }
    )
}

// -------------------------------------------------------------
// Stock Item Card Component
// -------------------------------------------------------------

@Composable
fun StockCard(
    item: WholesaleStockItem,
    isOwnProduct: Boolean = false,
    onContactSeller: () -> Unit,
    onCallSeller: () -> Unit,
    onToggleSave: () -> Unit,
    onDeleteProduct: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stock_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Photo & Overlay Badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                if (item.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = item.category.icon,
                                contentDescription = item.title,
                                tint = EmeraldPrimary.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = item.category.titleAr,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                // Top Badges: Sale Type & Wilaya
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (item.saleType) {
                            SaleType.WHOLESALE -> IndigoAccent
                            SaleType.RETAIL -> AmberGold
                            SaleType.BOTH -> EmeraldPrimary
                            SaleType.ALL -> EmeraldPrimary
                        }
                    ) {
                        Text(
                            text = item.saleType.titleAr,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Text(item.wilaya, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Bottom badge: in stock quantity
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = item.availableQuantity,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title
            Text(
                text = item.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Description
            Text(
                text = item.description,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // Price & Minimum Order Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("السعر المطلوب", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "%,.0f".format(item.price),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = EmeraldPrimary
                            )
                            Text(item.priceUnit, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("أقل طلبية", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        Text(item.minOrderQuantity, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Merchant / Store Identity & Profile
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        if (item.sellerAvatar.isNotBlank()) {
                            AsyncImage(
                                model = item.sellerAvatar,
                                contentDescription = item.sellerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFFCBD5E1)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = item.sellerName,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.storeName, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.isVerifiedStore) {
                                Icon(Icons.Default.Verified, contentDescription = "متجر موثق", tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = "${item.sellerName} • ${item.wilaya}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isOwnProduct) {
                        IconButton(
                            onClick = onDeleteProduct,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_stock_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "حذف المنتج",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = onToggleSave, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (item.isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "حفظ",
                            tint = if (item.isSaved) EmeraldPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons: Contact Seller (Message) & Call
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onContactSeller,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مراسلة التاجر", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onCallSeller,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .width(96.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("اتصال", color = EmeraldPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Add Stock & Publish Product Dialog (Verified Sellers Only)
// -------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStockDialog(
    currentUser: UserProfileEntity?,
    onDismiss: () -> Unit,
    onPublishStock: (WholesaleProductEntity, onError: (String) -> Unit) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var storeName by remember {
        mutableStateOf(
            currentUser?.wholesaleStoreName?.ifBlank { currentUser.companyName }
                ?: currentUser?.companyName.orEmpty()
        )
    }
    var selectedCategory by remember { mutableStateOf(StockCategory.SUPERETTE) }
    var selectedSaleType by remember { mutableStateOf(SaleType.WHOLESALE) }
    var selectedWilaya by remember { mutableStateOf(currentUser?.wilaya?.ifBlank { "الجزائر" } ?: "الجزائر") }
    var priceText by remember { mutableStateOf("") }
    var priceUnit by remember { mutableStateOf("د.ج / كرتونة") }
    var minOrder by remember { mutableStateOf("5 كراتين") }
    var quantityAvailable by remember { mutableStateOf("متوفر في المخزن") }
    var phone by remember { mutableStateOf(currentUser?.phone.orEmpty()) }
    var description by remember { mutableStateOf("") }
    var stockImageUrl by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isPublishing by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            stockImageUrl = uri.toString()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary)
                Text("إضافة منتج موثّق في سوق الجملة", fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
            ) {
                // Stock Photo Picker
                item {
                    Text("صورة المنتج / السطوك:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("pick_wholesale_photo_box"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (stockImageUrl.isNotBlank()) {
                            AsyncImage(
                                model = stockImageUrl,
                                contentDescription = "صورة السطوك",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "إضافة صورة المنتج",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "اضغط لاختيار صورة حقيقية للمنتج من جهازك",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                // Title Input
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; validationError = null },
                        label = { Text("اسم المنتج أو السطوك *") },
                        placeholder = { Text("مثال: كراتين مواد غذائية أو هواتف") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wholesale_title_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Store Name
                item {
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it; validationError = null },
                        label = { Text("اسم المتجر أو المؤسسة *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wholesale_store_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Category Selection Chips
                item {
                    Text("الصنف التجاري:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StockCategory.values().filter { it != StockCategory.ALL }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.titleAr, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Sale Type
                item {
                    Text("نوع البيع:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(SaleType.WHOLESALE, SaleType.RETAIL, SaleType.BOTH).forEach { type ->
                            FilterChip(
                                selected = selectedSaleType == type,
                                onClick = { selectedSaleType = type },
                                label = { Text(type.titleAr, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = IndigoAccent,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Price & Price Unit
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it; validationError = null },
                            label = { Text("السعر (د.ج) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("wholesale_price_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        OutlinedTextField(
                            value = priceUnit,
                            onValueChange = { priceUnit = it },
                            label = { Text("الوحدة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }

                // Min Order & Wilaya
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = minOrder,
                            onValueChange = { minOrder = it },
                            label = { Text("أقل طلبية") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        OutlinedTextField(
                            value = selectedWilaya,
                            onValueChange = { selectedWilaya = it },
                            label = { Text("الولاية") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }

                // Available Quantity & Phone
                item {
                    OutlinedTextField(
                        value = quantityAvailable,
                        onValueChange = { quantityAvailable = it },
                        label = { Text("الكمية المتوفرة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("رقم الهاتف للتواصل *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Description
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it; validationError = null },
                        label = { Text("وصف المنتج وشروط الشحن والتسليم *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("wholesale_description_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationError.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanStore = storeName.trim()
                    val parsedPrice = priceText.trim().toDoubleOrNull()
                    val cleanDesc = description.trim()
                    when {
                        cleanTitle.length < 2 -> validationError = "يرجى إدخال اسم المنتج (حرفان على الأقل)."
                        cleanStore.isEmpty() -> validationError = "يرجى إدخال اسم المتجر."
                        parsedPrice == null || parsedPrice <= 0.0 -> validationError = "يرجى إدخال سعر صحيح أكبر من 0."
                        cleanDesc.length < 2 -> validationError = "يرجى إدخال وصف واضح للمنتج."
                        else -> {
                            isPublishing = true
                            validationError = null
                            val product = WholesaleProductEntity(
                                id = "prod_${UUID.randomUUID()}",
                                title = cleanTitle,
                                description = cleanDesc,
                                price = parsedPrice,
                                priceUnit = priceUnit.trim().ifBlank { "د.ج / قطعة" },
                                minOrderQuantity = minOrder.trim().ifBlank { "1 قطعة" },
                                imageUrl = stockImageUrl.trim(),
                                category = selectedCategory.name,
                                saleType = selectedSaleType.name,
                                wilaya = selectedWilaya.trim().ifBlank { "الجزائر" },
                                storeName = cleanStore,
                                sellerId = currentUser?.id.orEmpty(),
                                sellerName = currentUser?.name?.ifBlank { "تاجر معتمد" } ?: "تاجر معتمد",
                                sellerHandle = currentUser?.handle.orEmpty(),
                                sellerAvatar = currentUser?.avatarUrl.orEmpty(),
                                sellerPhone = phone.trim(),
                                isVerifiedStore = true,
                                availableQuantity = quantityAvailable.trim().ifBlank { "متوفر" },
                                isSaved = false,
                                createdAt = System.currentTimeMillis()
                            )
                            onPublishStock(product) { errMsg ->
                                isPublishing = false
                                validationError = errMsg
                            }
                        }
                    }
                },
                enabled = !isPublishing,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("publish_wholesale_product_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("نشر المنتج في المتجر", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPublishing) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun JobCard(
    job: JobListing,
    onApply: () -> Unit = {},
    onSave: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(job.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("${job.companyName} • ${job.wilaya}", fontSize = 11.sp, color = Color.Gray)
            Text(
                text = job.description,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}
