package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.CartItem
import com.example.data.model.StoreOrder
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.ui.components.TransportRideSection
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import java.util.UUID

private enum class StoreTab(val label: String) {
    PRODUCTS("المنتجات"),
    CART("السلة"),
    ORDERS("طلباتي"),
    TRANSPORT("النقل • ياسير")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    currentUser: UserProfileEntity?,
    products: List<WholesaleProductEntity>,
    cartItems: List<CartItem>,
    orders: List<StoreOrder>,
    onAddToCart: (WholesaleProductEntity, Int) -> Unit,
    onUpdateCartQuantity: (String, Int) -> Unit,
    onRemoveFromCart: (String) -> Unit,
    onCheckoutCart: (buyerPhone: String, buyerWilaya: String, shippingAddress: String, onDone: (Result<Int>) -> Unit) -> Unit,
    onPlaceSingleOrder: (product: WholesaleProductEntity, qty: Int, phone: String, wilaya: String, address: String, onDone: (Result<StoreOrder>) -> Unit) -> Unit,
    onUpdateOrderStatus: (orderId: String, newStatus: String, minCreatedAt: Long, onDone: (Result<Unit>) -> Unit) -> Unit,
    onPublishProduct: (WholesaleProductEntity, onDone: (Result<Unit>) -> Unit) -> Unit,
    onToggleSaveProduct: (String, Boolean) -> Unit,
    onContactSeller: (WholesaleProductEntity) -> Unit,
    onBack: () -> Unit,
    transportAccounts: List<TransportAccount> = emptyList(),
    myTransportAccount: TransportAccount? = null,
    myTransportRides: List<TransportRide> = emptyList(),
    openTransportRides: List<TransportRide> = emptyList(),
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onRequestTransportRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onAcceptTransportRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onUpdateTransportRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _, onDone -> onDone(Result.success(Unit)) },
    onOpenTransportChat: (UserProfileEntity) -> Unit = {},
    onOpenRideRequestScreen: (() -> Unit)? = null,
    onOpenDriverDashboardScreen: (() -> Unit)? = null,
    onSendTransportLocationToPeer: ((peer: UserProfileEntity, locationPayload: String) -> Unit)? = null,
    initialTabIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var activeTab by remember(initialTabIndex) {
        mutableStateOf(StoreTab.entries.getOrElse(initialTabIndex) { StoreTab.PRODUCTS })
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSaleType by remember { mutableStateOf("ALL") } // "ALL", "WHOLESALE", "RETAIL"
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedWilaya by remember { mutableStateOf("ALL") }

    var directOrderProduct by remember { mutableStateOf<WholesaleProductEntity?>(null) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showPublishDialog by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    val categories = remember(products) {
        listOf("ALL") + products.map { it.category.ifBlank { "GENERAL" } }.distinct()
    }
    val wilayas = remember(products) {
        listOf("ALL") + products.map { it.wilaya.ifBlank { "الجزائر" } }.distinct()
    }

    val filteredProducts = remember(products, searchQuery, selectedSaleType, selectedCategory, selectedWilaya) {
        val q = searchQuery.trim()
        products.filter { product ->
            val matchesQuery = q.isBlank() ||
                product.title.contains(q, ignoreCase = true) ||
                product.description.contains(q, ignoreCase = true) ||
                product.storeName.contains(q, ignoreCase = true) ||
                product.sellerName.contains(q, ignoreCase = true) ||
                product.wilaya.contains(q, ignoreCase = true)
            val matchesSale = selectedSaleType == "ALL" || product.saleType.equals(selectedSaleType, ignoreCase = true)
            val matchesCat = selectedCategory == "ALL" || product.category.equals(selectedCategory, ignoreCase = true)
            val matchesWilaya = selectedWilaya == "ALL" || product.wilaya.equals(selectedWilaya, ignoreCase = true)
            matchesQuery && matchesSale && matchesCat && matchesWilaya
        }
    }

    val totalCartCount = remember(cartItems) { cartItems.sumOf { it.quantity } }
    val totalCartPrice = remember(cartItems) { cartItems.sumOf { it.product.price * it.quantity } }
    val isVerifiedSeller = currentUser?.wholesaleStatus == "ACTIVATED"

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("store_screen"),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = strings.storeTitle,
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "${products.size} ${strings.storeTabProducts} • ${strings.transportHubTitle}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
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
                                .testTag("store_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    },
                    actions = {
                        if (isVerifiedSeller) {
                            IconButton(
                                onClick = { showPublishDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("store_add_product_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddBusiness,
                                    contentDescription = "إضافة منتج",
                                    tint = EmeraldPrimary
                                )
                            }
                        }
                        IconButton(
                            onClick = { activeTab = StoreTab.CART },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("store_header_cart_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (totalCartCount > 0) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                                            Text("$totalCartCount", color = Color.White)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ShoppingCart,
                                    contentDescription = "سلة المشتريات"
                                )
                            }
                        }
                    }
                )

                // Sub-Tabs (Products, Cart, Orders, Yassir Transport)
                TabRow(
                    selectedTabIndex = activeTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = activeTab == StoreTab.PRODUCTS,
                        onClick = { activeTab = StoreTab.PRODUCTS },
                        text = {
                            Text(
                                "${strings.storeTabProducts} (${filteredProducts.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("store_products_tab")
                    )
                    Tab(
                        selected = activeTab == StoreTab.CART,
                        onClick = { activeTab = StoreTab.CART },
                        text = {
                            Text(
                                "${strings.storeTabCart} ($totalCartCount)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("store_cart_tab")
                    )
                    Tab(
                        selected = activeTab == StoreTab.ORDERS,
                        onClick = { activeTab = StoreTab.ORDERS },
                        text = {
                            Text(
                                "${strings.storeTabOrders} (${orders.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("store_orders_tab")
                    )
                    Tab(
                        selected = activeTab == StoreTab.TRANSPORT,
                        onClick = { activeTab = StoreTab.TRANSPORT },
                        text = {
                            Text(
                                strings.storeTabTransport,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("store_transport_tab")
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            ) {
                when (activeTab) {
                    StoreTab.PRODUCTS -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("store_products_list")
                        ) {
                            item(key = "store_filters_header") {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("ابحث عن منتج، متجر، أو ولاية...") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        trailingIcon = {
                                            if (searchQuery.isNotBlank()) {
                                                IconButton(onClick = { searchQuery = "" }) {
                                                    Icon(Icons.Default.Clear, contentDescription = "مسح")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("store_search_input")
                                    )

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val saleOptions = listOf("ALL" to "الكل", "WHOLESALE" to "جملة", "RETAIL" to "تجزئة")
                                        items(saleOptions, key = { it.first }) { (key, label) ->
                                            FilterChip(
                                                selected = selectedSaleType == key,
                                                onClick = { selectedSaleType = key },
                                                label = { Text(label, fontSize = 12.sp) }
                                            )
                                        }
                                        items(categories.filter { it != "ALL" }, key = { "cat_$it" }) { cat ->
                                            FilterChip(
                                                selected = selectedCategory == cat,
                                                onClick = { selectedCategory = if (selectedCategory == cat) "ALL" else cat },
                                                label = { Text(cat, fontSize = 12.sp) }
                                            )
                                        }
                                        items(wilayas.filter { it != "ALL" }, key = { "wil_$it" }) { wil ->
                                            FilterChip(
                                                selected = selectedWilaya == wil,
                                                onClick = { selectedWilaya = if (selectedWilaya == wil) "ALL" else wil },
                                                label = { Text(wil, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (filteredProducts.isEmpty()) {
                                item(key = "store_empty_state") {
                                    StoreEmptyView(
                                        icon = Icons.Outlined.Storefront,
                                        title = "لا توجد منتجات مطابقة",
                                        subtitle = "جرّب تغيير الفلاتر أو البحث بكلمات أخرى"
                                    )
                                }
                            } else {
                                items(filteredProducts, key = { it.id }) { product ->
                                    StoreProductCard(
                                        product = product,
                                        onAddToCart = {
                                            onAddToCart(product, 1)
                                            Toast.makeText(context, "تمت إضافة ${product.title} للسلة", Toast.LENGTH_SHORT).show()
                                        },
                                        onOrderNow = { directOrderProduct = product },
                                        onToggleSave = { onToggleSaveProduct(product.id, product.isSaved) },
                                        onContactSeller = { onContactSeller(product) }
                                    )
                                }
                            }
                        }
                    }

                    StoreTab.CART -> {
                        if (cartItems.isEmpty()) {
                            StoreEmptyView(
                                icon = Icons.Outlined.ShoppingCart,
                                title = "سلة المشتريات فارغة",
                                subtitle = "أضف منتجات من المتجر لإتمام طلبك بسهولة"
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(cartItems, key = { it.product.id }) { item ->
                                        CartItemCard(
                                            item = item,
                                            onIncrease = { onUpdateCartQuantity(item.product.id, item.quantity + 1) },
                                            onDecrease = { onUpdateCartQuantity(item.product.id, item.quantity - 1) },
                                            onRemove = { onRemoveFromCart(item.product.id) }
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 4.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("المجموع الإجمالي ($totalCartCount قطعة)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = "${totalCartPrice.toLong()} د.ج",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Black,
                                                color = EmeraldPrimary
                                            )
                                        }
                                        Button(
                                            onClick = { showCheckoutDialog = true },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("store_checkout_button")
                                        ) {
                                            Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("تأكيد وإرسال الطلبات", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StoreTab.ORDERS -> {
                        if (orders.isEmpty()) {
                            StoreEmptyView(
                                icon = Icons.Outlined.ReceiptLong,
                                title = "لا توجد طلبات مسجلة",
                                subtitle = "ستظهر هنا طلباتك كمشتري والطلبات الواردة لمتجرك"
                            )
                        } else {
                            val myId = currentUser?.id.orEmpty()
                            LazyColumn(
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(orders, key = { it.id }) { order ->
                                    StoreOrderCard(
                                        order = order,
                                        isSeller = order.sellerId == myId,
                                        onUpdateStatus = { newStatus ->
                                            onUpdateOrderStatus(order.id, newStatus, order.createdAt) { res ->
                                                Toast.makeText(
                                                    context,
                                                    if (res.isSuccess) "تم تحديث حالة الطلب" else "تعذر التحديث",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    StoreTab.TRANSPORT -> {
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
                            onOpenChatWithUser = onOpenTransportChat,
                            onOpenRideRequestScreen = onOpenRideRequestScreen,
                            onOpenDriverDashboardScreen = onOpenDriverDashboardScreen,
                            onSendLocationToPeer = onSendTransportLocationToPeer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    // Checkout Cart Dialog
    if (showCheckoutDialog) {
        CheckoutOrderDialog(
            title = "إتمام طلب السلة ($totalCartCount قطعة)",
            subtitle = "المبلغ الإجمالي: ${totalCartPrice.toLong()} د.ج",
            defaultPhone = currentUser?.phone.orEmpty(),
            defaultWilaya = currentUser?.wilaya.orEmpty().ifBlank { "الجزائر (16)" },
            onDismiss = { showCheckoutDialog = false },
            onConfirm = { phone, wilaya, address ->
                onCheckoutCart(phone, wilaya, address) { res ->
                    showCheckoutDialog = false
                    res.onSuccess { count ->
                        activeTab = StoreTab.ORDERS
                        Toast.makeText(context, "تم إرسال $count طلب بنجاح", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "تعذر إرسال الطلب", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Direct Single Product Order Dialog
    directOrderProduct?.let { targetProduct ->
        var qty by remember(targetProduct.id) { mutableIntStateOf(1) }
        CheckoutOrderDialog(
            title = "طلب مباشر: ${targetProduct.title}",
            subtitle = "سعر الوحدة: ${targetProduct.price.toLong()} د.ج • الإجمالي: ${(targetProduct.price * qty).toLong()} د.ج",
            defaultPhone = currentUser?.phone.orEmpty(),
            defaultWilaya = currentUser?.wilaya.orEmpty().ifBlank { "الجزائر (16)" },
            quantity = qty,
            onQuantityChange = { qty = it.coerceAtLeast(1) },
            onDismiss = { directOrderProduct = null },
            onConfirm = { phone, wilaya, address ->
                onPlaceSingleOrder(targetProduct, qty, phone, wilaya, address) { res ->
                    directOrderProduct = null
                    res.onSuccess {
                        activeTab = StoreTab.ORDERS
                        Toast.makeText(context, "تم إرسال طلبك للتاجر بنجاح", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "فشل إرسال الطلب", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Publish Product Dialog (Verified Store Sellers)
    if (showPublishDialog && currentUser != null) {
        PublishStoreProductDialog(
            currentUser = currentUser,
            onDismiss = { showPublishDialog = false },
            onPublish = { newProduct ->
                onPublishProduct(newProduct) { res ->
                    showPublishDialog = false
                    Toast.makeText(
                        context,
                        if (res.isSuccess) "تم نشر المنتج في المتجر بنجاح" else (res.exceptionOrNull()?.localizedMessage ?: "تعذر النشر"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
}

@Composable
private fun StoreProductCard(
    product: WholesaleProductEntity,
    onAddToCart: () -> Unit,
    onOrderNow: () -> Unit,
    onToggleSave: () -> Unit,
    onContactSeller: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("store_product_card_${product.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(84.dp)
                ) {
                    if (product.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = product.imageUrl,
                            contentDescription = product.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Inventory2,
                                contentDescription = product.title,
                                tint = IndigoAccent,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (product.saleType == "WHOLESALE") IndigoAccent.copy(alpha = 0.14f) else EmeraldPrimary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (product.saleType == "WHOLESALE") "جملة" else "تجزئة",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (product.saleType == "WHOLESALE") IndigoAccent else EmeraldPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        IconButton(onClick = onToggleSave, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = if (product.isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "حفظ المنتج",
                                tint = if (product.isSaved) IndigoAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Text(
                        text = product.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "${product.price.toLong()} ${product.priceUnit.ifBlank { "د.ج" }}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )

                    Text(
                        text = listOf(product.storeName.ifBlank { product.sellerName }, product.wilaya)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (product.description.isNotBlank()) {
                Text(
                    text = product.description,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAddToCart,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_to_cart_${product.id}")
                ) {
                    Icon(Icons.Outlined.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("للسلة", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onOrderNow,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("order_now_${product.id}")
                ) {
                    Text("طلب الآن", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = onContactSeller,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "مراسلة البائع",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CartItemCard(
    item: CartItem,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.product.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${(item.product.price * item.quantity).toLong()} د.ج",
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onDecrease, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.RemoveCircleOutline, contentDescription = "إنقاص الكمية")
                }
                Text("${item.quantity}", fontWeight = FontWeight.Black, fontSize = 15.sp)
                IconButton(onClick = onIncrease, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = "زيادة الكمية")
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "حذف من السلة", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun StoreOrderCard(
    order: StoreOrder,
    isSeller: Boolean,
    onUpdateStatus: (String) -> Unit
) {
    val statusColor = when (order.status) {
        "CONFIRMED" -> IndigoAccent
        "SHIPPED" -> AmberGold
        "DELIVERED" -> EmeraldPrimary
        "CANCELLED" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val statusLabel = when (order.status) {
        "PENDING" -> "قيد الانتظار"
        "CONFIRMED" -> "تم التأكيد"
        "SHIPPED" -> "قيد التوصيل"
        "DELIVERED" -> "تم التسليم"
        "CANCELLED" -> "ملغى"
        else -> order.status
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("store_order_card_${order.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = order.productTitle.ifBlank { "طلب منتج" },
                    fontWeight = FontWeight.Black,
                    fontSize = 14.5.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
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
                text = "الكمية: ${order.quantity} • الإجمالي: ${order.totalPrice.toLong()} د.ج",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldPrimary
            )

            Text(
                text = if (isSeller) {
                    "المشتري: ${order.buyerName} • ${order.buyerWilaya} (${order.buyerPhone})"
                } else {
                    "البائع: ${order.sellerName} • التوصيل إلى ${order.buyerWilaya}"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (order.shippingAddress.isNotBlank()) {
                Text(
                    text = "العنوان: ${order.shippingAddress}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }

            if (isSeller && order.status !in listOf("DELIVERED", "CANCELLED")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (order.status == "PENDING") {
                        Button(
                            onClick = { onUpdateStatus("CONFIRMED") },
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                        ) {
                            Text("تأكيد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (order.status in listOf("PENDING", "CONFIRMED")) {
                        Button(
                            onClick = { onUpdateStatus("SHIPPED") },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                        ) {
                            Text("شحن", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (order.status == "SHIPPED") {
                        Button(
                            onClick = { onUpdateStatus("DELIVERED") },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                        ) {
                            Text("تم التسليم", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { onUpdateStatus("CANCELLED") },
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Text("إلغاء", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            } else if (!isSeller && order.status == "PENDING") {
                OutlinedButton(
                    onClick = { onUpdateStatus("CANCELLED") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                ) {
                    Text("إلغاء الطلب", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun CheckoutOrderDialog(
    title: String,
    subtitle: String,
    defaultPhone: String,
    defaultWilaya: String,
    quantity: Int? = null,
    onQuantityChange: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (phone: String, wilaya: String, address: String) -> Unit
) {
    var phone by remember { mutableStateOf(defaultPhone) }
    var wilaya by remember { mutableStateOf(defaultWilaya) }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, fontSize = 13.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                if (quantity != null && onQuantityChange != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("الكمية المطلوبة", fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onQuantityChange((quantity - 1).coerceAtLeast(1)) }) {
                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "تقليل")
                            }
                            Text("$quantity", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            IconButton(onClick = { onQuantityChange(quantity + 1) }) {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = "زيادة")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("رقم الهاتف") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wilaya,
                    onValueChange = { wilaya = it },
                    label = { Text("الولاية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("عنوان التوصيل التفصيلي") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(phone.trim(), wilaya.trim(), address.trim()) },
                modifier = Modifier.testTag("confirm_checkout_order_button")
            ) {
                Text("إرسال الطلب")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun PublishStoreProductDialog(
    currentUser: UserProfileEntity,
    onDismiss: () -> Unit,
    onPublish: (WholesaleProductEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var saleType by remember { mutableStateOf("RETAIL") }
    var wilaya by remember { mutableStateOf(currentUser.wilaya.ifBlank { "الجزائر (16)" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة منتج جديد للمتجر", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم المنتج") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("السعر (د.ج)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = saleType == "RETAIL",
                        onClick = { saleType = "RETAIL" },
                        label = { Text("تجزئة") }
                    )
                    FilterChip(
                        selected = saleType == "WHOLESALE",
                        onClick = { saleType = "WHOLESALE" },
                        label = { Text("جملة") }
                    )
                }
                OutlinedTextField(
                    value = wilaya,
                    onValueChange = { wilaya = it },
                    label = { Text("الولاية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف المنتج") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val price = priceText.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && price > 0.0) {
                        onPublish(
                            WholesaleProductEntity(
                                id = UUID.randomUUID().toString(),
                                title = title.trim(),
                                description = description.trim(),
                                price = price,
                                priceUnit = if (saleType == "WHOLESALE") "د.ج / وحدة جملة" else "د.ج",
                                saleType = saleType,
                                wilaya = wilaya.trim(),
                                storeName = currentUser.wholesaleStoreName.ifBlank { currentUser.companyName.ifBlank { currentUser.name } },
                                sellerId = currentUser.id,
                                sellerName = currentUser.name,
                                sellerHandle = currentUser.handle,
                                sellerAvatar = currentUser.avatarUrl,
                                sellerPhone = currentUser.phone,
                                isVerifiedStore = true
                            )
                        )
                    }
                }
            ) {
                Text("نشر المنتج")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun StoreEmptyView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp)
            )
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
