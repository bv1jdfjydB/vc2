package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.example.R
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.ProfileMode
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.ui.components.DualProfileSwitcherCard
import com.example.ui.components.JobsSectionView
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationRegistry
import com.example.ui.localization.SupportedLanguage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemeManager

enum class SettingsSection {
    MENU,
    BUSINESS_HUB,
    WHOLESALE_MARKET,
    THEME_APPEARANCE,
    LANGUAGES,
    TEEN_SAFETY,
    CONNECTIVITY,
    SUPPORT,
    SECURITY,
    ABOUT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    currentUser: UserProfileEntity? = null,
    activeProfileMode: ProfileMode = ProfileMode.SOCIAL,
    onSwitchProfileMode: (ProfileMode) -> Unit = {},
    wholesaleProducts: List<WholesaleProductEntity> = emptyList(),
    onContactSeller: (UserProfileEntity) -> Unit = {},
    onRequestWholesaleActivation: (storeName: String, licenseNumber: String, phone: String, wilaya: String, onDone: (Result<UserProfileEntity>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onPublishWholesaleProduct: (WholesaleProductEntity, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onDeleteWholesaleProduct: (String) -> Unit = {},
    onToggleSaveProduct: (productId: String, currentSaved: Boolean) -> Unit = { _, _ -> },
    onOpenKycVerification: () -> Unit = {},
    voiceRooms: List<VoiceRoomEntity> = emptyList(),
    onJoinPitchRoom: (VoiceRoomEntity) -> Unit = {},
    onOpenArchitectureBlueprint: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenStore: () -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onOpenAdminModeration: () -> Unit = {},
    isAdmin: Boolean = false,
    transportAccounts: List<TransportAccount> = emptyList(),
    myTransportAccount: TransportAccount? = null,
    myTransportRides: List<TransportRide> = emptyList(),
    openTransportRides: List<TransportRide> = emptyList(),
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onRequestTransportRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onAcceptTransportRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onUpdateTransportRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _, onDone -> onDone(Result.success(Unit)) },
    onOpenRideRequest: () -> Unit = {},
    onOpenDriverDashboard: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val localizationManager = remember { LocalizationManager.getInstance(context) }
    val currentLanguage = localizationManager.currentLanguage.value
    val strings = LocalStrings.current

    var currentSection by remember { mutableStateOf(SettingsSection.MENU) }
    var languageSearchQuery by remember { mutableStateOf("") }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = currentSection != SettingsSection.MENU) {
        currentSection = SettingsSection.MENU
    }

    val filteredLanguages = remember(languageSearchQuery) {
        if (languageSearchQuery.isBlank()) {
            LocalizationRegistry.supportedLanguages
        } else {
            LocalizationRegistry.supportedLanguages.filter {
                it.nativeName.contains(languageSearchQuery, ignoreCase = true) ||
                it.englishName.contains(languageSearchQuery, ignoreCase = true) ||
                it.code.contains(languageSearchQuery, ignoreCase = true)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when (currentSection) {
                                SettingsSection.MENU -> strings.settingsMenu
                                SettingsSection.BUSINESS_HUB -> "أدوات الأعمال والملف المهني"
                                SettingsSection.WHOLESALE_MARKET -> "سوق الجملة والتجارة (B2B)"
                                SettingsSection.THEME_APPEARANCE -> "المظهر وسمات العرض (Theme & Style)"
                                SettingsSection.LANGUAGES -> strings.languagesTitle
                                SettingsSection.TEEN_SAFETY -> "إعدادات أمان المراهقين (Teen Safety)"
                                SettingsSection.CONNECTIVITY -> "حالة اتصال الإنترنت (Network)"
                                SettingsSection.SUPPORT -> stringResource(R.string.support_tab)
                                SettingsSection.SECURITY -> stringResource(R.string.security_tab)
                                SettingsSection.ABOUT -> "About LAIT PRO"
                            },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${currentLanguage.flag} ${currentLanguage.nativeName} (${currentLanguage.code.uppercase()})",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (currentSection != SettingsSection.MENU) {
                                currentSection = SettingsSection.MENU
                            } else {
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            AnimatedContent(
                targetState = currentSection,
                label = "SettingsSectionAnimation"
            ) { section ->
                when (section) {
                    SettingsSection.MENU -> {
                        // STRUCTURED MAIN MENU
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Active Language Quick Banner
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = IndigoAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.3f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { currentSection = SettingsSection.LANGUAGES }
                                    .testTag("active_language_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(currentLanguage.flag, fontSize = 28.sp)
                                        Column {
                                            Text(
                                                text = currentLanguage.nativeName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp
                                            )
                                            Text(
                                                text = "Selected Language / 20 Available",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = IndigoAccent
                                    ) {
                                        Text(
                                            text = "Change",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "General Settings / الإعدادات العامة",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )

                            // Quick Global Theme Selector Card
                            val currentThemeMode by ThemeManager.themeMode.collectAsState()
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_theme_selector_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = AmberGold.copy(alpha = 0.15f),
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = when (currentThemeMode) {
                                                            AppThemeMode.DARK -> Icons.Default.NightsStay
                                                            AppThemeMode.LIGHT -> Icons.Default.WbSunny
                                                            AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                                        },
                                                        contentDescription = null,
                                                        tint = AmberGold,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                            Column {
                                                Text(
                                                    text = "نمط المظهر (App Theme)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                                Text(
                                                    text = "التبديل الفوري بين الداكن والفاتح",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                                )
                                            }
                                        }

                                        TextButton(
                                            onClick = { currentSection = SettingsSection.THEME_APPEARANCE },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("تخصيص", fontSize = 12.sp, color = IndigoAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    // 3-Option Quick Segmented Toggle
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                            .padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AppThemeMode.values().forEach { mode ->
                                            val isSelected = currentThemeMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSelected) IndigoAccent else Color.Transparent,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        ThemeManager.setThemeMode(mode, context)
                                                        Toast.makeText(context, "${mode.titleAr} مفعل", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .testTag("quick_theme_${mode.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = when (mode) {
                                                            AppThemeMode.DARK -> Icons.Default.NightsStay
                                                            AppThemeMode.LIGHT -> Icons.Default.WbSunny
                                                            AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                                        },
                                                        contentDescription = null,
                                                        tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = when (mode) {
                                                            AppThemeMode.DARK -> "داكن"
                                                            AppThemeMode.LIGHT -> "فاتح"
                                                            AppThemeMode.SYSTEM -> "تلقائي"
                                                        },
                                                        fontSize = 11.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Menu Items
                            SettingsMenuItem(
                                icon = Icons.Outlined.Palette,
                                title = "المظهر وسمات العرض (Theme & Appearance)",
                                subtitle = "التبديل بين الوضع الداكن والفاتح ومطابقة إعدادات النظام",
                                badgeText = when (currentThemeMode) {
                                    AppThemeMode.DARK -> "Dark"
                                    AppThemeMode.LIGHT -> "Light"
                                    AppThemeMode.SYSTEM -> "Auto"
                                },
                                badgeColor = IndigoAccent,
                                onClick = { currentSection = SettingsSection.THEME_APPEARANCE },
                                testTag = "menu_item_theme"
                            )
                            SettingsMenuItem(
                                icon = Icons.Outlined.Translate,
                                title = strings.languagesTitle,
                                subtitle = strings.searchLanguagesHint,
                                badgeText = "20",
                                badgeColor = IndigoAccent,
                                onClick = { currentSection = SettingsSection.LANGUAGES },
                                testTag = "menu_item_languages"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Shield,
                                title = "إعدادات أمان المراهقين (Teen Safety)",
                                subtitle = "فلترة المحتوى، حظر رسائل الغرباء، وتحديد أوقات الاستخدام",
                                badgeText = "حماية الأبناء",
                                badgeColor = EmeraldPrimary,
                                onClick = { currentSection = SettingsSection.TEEN_SAFETY },
                                testTag = "menu_item_teen_safety"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Wifi,
                                title = "اتصال الإنترنت (Live Network Status)",
                                subtitle = "فحص الاتصال الفعلي بالشبكة ومزامنة البيانات الحية",
                                badgeText = "Direct Network",
                                badgeColor = EmeraldPrimary,
                                onClick = { currentSection = SettingsSection.CONNECTIVITY },
                                testTag = "menu_item_connectivity"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.SupportAgent,
                                title = stringResource(R.string.support_tab),
                                subtitle = "Technical assistance, help center & AI support",
                                badgeText = "Live Support",
                                badgeColor = AmberGold,
                                onClick = { currentSection = SettingsSection.SUPPORT },
                                testTag = "menu_item_support"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Lock,
                                title = stringResource(R.string.security_tab),
                                subtitle = "Authentication consent, Google sign-in & KYC security",
                                badgeColor = EmeraldPrimary,
                                onClick = { currentSection = SettingsSection.SECURITY },
                                testTag = "menu_item_security"
                            )

                            Text(
                                text = "أدوات الأعمال والسوق (Business & Market)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.BusinessCenter,
                                title = "أدوات الأعمال والملف المهني",
                                subtitle = "وضع الأعمال، توثيق الحساب (KYC)، غرف المستثمرين، وبنية النظام",
                                badgeText = if (activeProfileMode.isBusinessOrInvestor) "وضع الأعمال" else "شخصي",
                                badgeColor = if (activeProfileMode.isBusinessOrInvestor) AmberGold else IndigoAccent,
                                onClick = { currentSection = SettingsSection.BUSINESS_HUB },
                                testTag = "menu_item_business_hub"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.ShoppingBag,
                                title = "المتجر الإلكتروني وسلة الطلبات",
                                subtitle = "تصفح المنتجات، إدارة السلة، وتتبع طلبات الشراء والبيع",
                                badgeText = "المتجر",
                                badgeColor = IndigoAccent,
                                onClick = {
                                    onNavigateBack()
                                    onOpenStore()
                                },
                                testTag = "menu_item_store"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.WorkspacePremium,
                                title = "الاشتراكات وحسابات Premium",
                                subtitle = "ترقية الحساب لباقات Pro و Business VIP والمزايا الحصرية",
                                badgeText = "VIP",
                                badgeColor = AmberGold,
                                onClick = {
                                    onNavigateBack()
                                    onOpenPremium()
                                },
                                testTag = "menu_item_premium"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.AdminPanelSettings,
                                title = "لوحة الإدارة ومراقبة المحتوى",
                                subtitle = if (isAdmin) "إدارة البلاغات وحذف المحتوى المخالف" else "متابعة حالة بلاغاتك المرسلة",
                                badgeText = if (isAdmin) "مشرف" else "بلاغات",
                                badgeColor = if (isAdmin) EmeraldPrimary else IndigoAccent,
                                onClick = {
                                    onNavigateBack()
                                    onOpenAdminModeration()
                                },
                                testTag = "menu_item_admin_moderation"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Storefront,
                                title = "سوق الجملة والتجارة (B2B)",
                                subtitle = "تصفح عروض الجملة، تفعيل المتجر المهني، وقسم النقل",
                                badgeText = "الجملة",
                                badgeColor = EmeraldPrimary,
                                onClick = { currentSection = SettingsSection.WHOLESALE_MARKET },
                                testTag = "menu_item_wholesale_market"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.LocalTaxi,
                                title = strings.transportHubTitle,
                                subtitle = strings.transportHeaderUnregistered,
                                badgeText = strings.storeTabTransport,
                                badgeColor = IndigoAccent,
                                onClick = {
                                    onNavigateBack()
                                    onOpenTransport()
                                },
                                testTag = "menu_item_transport"
                            )

                            SettingsMenuItem(
                                icon = Icons.Default.DirectionsCar,
                                title = strings.rideRequestScreenTitle,
                                subtitle = strings.rideRequestScreenSubtitle,
                                badgeText = strings.openRideRequestBtn,
                                badgeColor = IndigoAccent,
                                onClick = {
                                    onNavigateBack()
                                    onOpenRideRequest()
                                },
                                testTag = "menu_item_ride_request"
                            )

                            SettingsMenuItem(
                                icon = Icons.Default.LocalShipping,
                                title = strings.driverDashboardTitle,
                                subtitle = strings.driverDashboardSubtitle,
                                badgeText = strings.openDriverDashboardBtn,
                                badgeColor = EmeraldPrimary,
                                onClick = {
                                    onNavigateBack()
                                    onOpenDriverDashboard()
                                },
                                testTag = "menu_item_driver_dashboard"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Info,
                                title = "About & Version",
                                subtitle = "LAIT PRO v1.0.0",
                                onClick = { currentSection = SettingsSection.ABOUT },
                                testTag = "menu_item_about"
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))

                            Text(
                                text = "الحساب والجلسة (Account & Session)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )

                            SettingsMenuItem(
                                icon = Icons.Default.SwapHoriz,
                                title = "تبديل الحساب / تسجيل بحساب آخر",
                                subtitle = "الانتقال إلى حساب محفوظ أو إضافة حساب جديد",
                                onClick = { showSignOutConfirm = true },
                                testTag = "settings_switch_account_button"
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSignOutConfirm = true }
                                    .testTag("settings_sign_out_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                                contentDescription = "تسجيل الخروج",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "تسجيل الخروج",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = "إنهاء الجلسة الحالية والعودة لشاشة الدخول",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsSection.BUSINESS_HUB -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                                .testTag("settings_business_hub_screen"),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DualProfileSwitcherCard(
                                user = currentUser,
                                activeMode = activeProfileMode,
                                onSwitchMode = onSwitchProfileMode
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Storefront,
                                title = "فتح سوق الجملة (Wholesale B2B)",
                                subtitle = "عروض الجملة، تفعيل المتجر التجاري، وإدارة المخزون",
                                badgeText = "${wholesaleProducts.size} منتج",
                                badgeColor = EmeraldPrimary,
                                onClick = { currentSection = SettingsSection.WHOLESALE_MARKET },
                                testTag = "business_hub_wholesale_button"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.VerifiedUser,
                                title = "توثيق حساب الأعمال (KYC)",
                                subtitle = "تقديم السجل التجاري والوثائق للحصول على شارة التوثيق",
                                badgeText = currentUser?.verificationStatus ?: "UNVERIFIED",
                                badgeColor = AmberGold,
                                onClick = {
                                    onNavigateBack()
                                    onOpenKycVerification()
                                },
                                testTag = "business_hub_kyc_button"
                            )

                            SettingsMenuItem(
                                icon = Icons.Outlined.Architecture,
                                title = "بنية النظام والأمان (Architecture)",
                                subtitle = "عرض مخطط الشبكة، التشفير، وتكامل Firestore و Room",
                                badgeColor = IndigoAccent,
                                onClick = {
                                    onNavigateBack()
                                    onOpenArchitectureBlueprint()
                                },
                                testTag = "business_hub_architecture_button"
                            )

                            if (voiceRooms.isNotEmpty()) {
                                Text(
                                    text = "غرف الأعمال والمستثمرين المباشرة",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                                LivePitchRoomsFeedCarousel(
                                    rooms = voiceRooms,
                                    onJoinRoom = { room ->
                                        onNavigateBack()
                                        onJoinPitchRoom(room)
                                    }
                                )
                            }
                        }
                    }

                    SettingsSection.WHOLESALE_MARKET -> {
                        JobsSectionView(
                            wholesaleProducts = wholesaleProducts,
                            onContactSeller = { seller ->
                                onNavigateBack()
                                onContactSeller(seller)
                            },
                            currentUser = currentUser,
                            onRequestWholesaleActivation = onRequestWholesaleActivation,
                            onPublishWholesaleProduct = onPublishWholesaleProduct,
                            onDeleteWholesaleProduct = onDeleteWholesaleProduct,
                            onToggleSaveProduct = onToggleSaveProduct,
                            onOpenKycVerification = {
                                onNavigateBack()
                                onOpenKycVerification()
                            },
                            transportAccounts = transportAccounts,
                            myTransportAccount = myTransportAccount,
                            myTransportRides = myTransportRides,
                            openTransportRides = openTransportRides,
                            onSaveTransportAccount = onSaveTransportAccount,
                            onToggleDriverOnline = onToggleDriverOnline,
                            onRequestTransportRide = onRequestTransportRide,
                            onAcceptTransportRide = onAcceptTransportRide,
                            onUpdateTransportRideStatus = onUpdateTransportRideStatus,
                            onOpenRideRequestScreen = {
                                onNavigateBack()
                                onOpenRideRequest()
                            },
                            onOpenDriverDashboardScreen = {
                                onNavigateBack()
                                onOpenDriverDashboard()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("settings_wholesale_market_screen")
                        )
                    }

                    SettingsSection.THEME_APPEARANCE -> {
                        ThemeAppearanceView(
                            onNavigateBack = { currentSection = SettingsSection.MENU }
                        )
                    }

                    SettingsSection.LANGUAGES -> {
                        // 20-LANGUAGE SELECTOR WITH SEARCH
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            OutlinedTextField(
                                value = languageSearchQuery,
                                onValueChange = { languageSearchQuery = it },
                                placeholder = { Text(strings.searchLanguagesHint) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .testTag("language_search_input"),
                                shape = RoundedCornerShape(14.dp)
                            )

                            Text(
                                text = "Select Application Language / اختر لغة التطبيق",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.padding(bottom = 10.dp)
                            )

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredLanguages) { lang ->
                                    val isSelected = lang.code == currentLanguage.code
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) IndigoAccent.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                localizationManager.setLanguage(context, lang.code)
                                                Toast.makeText(context, "${lang.flag} ${lang.nativeName}", Toast.LENGTH_SHORT).show()
                                            }
                                            .testTag("settings_lang_${lang.code}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(lang.flag, fontSize = 24.sp)
                                                Column {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(lang.nativeName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                                        if (lang.isRtl) {
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = AmberGold.copy(alpha = 0.2f)
                                                            ) {
                                                                Text("RTL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AmberGold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                                            }
                                                        }
                                                    }
                                                    Text(lang.englishName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                                }
                                            }

                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = IndigoAccent,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsSection.SUPPORT -> {
                        // TECHNICAL SUPPORT SECTION
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AmberGold.copy(alpha = 0.12f),
                                border = BorderStroke(1.5.dp, AmberGold),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Build,
                                        contentDescription = "Under Development",
                                        tint = AmberGold,
                                        modifier = Modifier.size(52.dp)
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = AmberGold
                                    ) {
                                        Text(
                                            text = stringResource(R.string.under_development_tag),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            color = Color.Black,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Text(
                                        text = stringResource(R.string.under_development_title),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = stringResource(R.string.under_development_desc),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        textAlign = TextAlign.Center,
                                        lineHeight = 19.sp
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(stringResource(R.string.temp_contact_info), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(stringResource(R.string.temp_email), fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }

                    SettingsSection.SECURITY -> {
                        // SECURITY & CONSENT SECTION
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = EmeraldPrimary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, EmeraldPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldPrimary)
                                        Text(stringResource(R.string.consent_title), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = stringResource(R.string.consent_desc),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }

                    SettingsSection.ABOUT -> {
                        // ABOUT SECTION
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color.White,
                                shadowElevation = 6.dp,
                                modifier = Modifier.size(88.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.litpro_app_icon),
                                    contentDescription = "LAIT PRO",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(22.dp))
                                )
                            }

                            Text("LAIT PRO", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("تطبيق تواصل اجتماعي بالصور والقصص والريلز", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("App Version", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        Text("1.0.0 (Build 2026)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Supported Languages", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        Text("20 Languages", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Architecture Layer", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                        Text("M3 + Jetpack Compose", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    SettingsSection.TEEN_SAFETY -> {
                        TeenSafetyScreen(
                            onNavigateBack = { currentSection = SettingsSection.MENU }
                        )
                    }

                    SettingsSection.CONNECTIVITY -> {
                        ConnectivityDiagnosticView(
                            onNavigateBack = { currentSection = SettingsSection.MENU }
                        )
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = {
                Text(
                    text = "تسجيل الخروج أو تبديل الحساب",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = "سيتم تسجيل خروجك من الجلسة الحالية لتتمكن من الدخول بحساب آخر أو إعادة تسجيل الدخول في أي وقت.",
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_settings_sign_out_button")
                ) {
                    Text("تسجيل الخروج", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
fun ConnectivityDiagnosticView(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val networkManager = remember { com.example.util.NetworkConnectivityManager.getInstance(context) }
    val isOnline by networkManager.isConnected.collectAsState()
    val connType by networkManager.connectionType.collectAsState()
    var isChecking by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = if (isOnline) EmeraldPrimary.copy(alpha = 0.15f) else Color(0xFFF43F5E).copy(alpha = 0.15f),
            modifier = Modifier.size(80.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = if (isOnline) EmeraldPrimary else Color(0xFFF43F5E),
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        Text(
            text = if (isOnline) "متصل بالإنترنت بنجاح" else "لا يوجد اتصال بالإنترنت",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = if (isOnline) "نوع الشبكة: $connType - اتصال حقيقي ومباشر" else "يرجى التحقق من تفعيل WiFi أو بيانات الهاتف",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("حالة الاتصال", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text(if (isOnline) "Online (Active)" else "Offline", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (isOnline) EmeraldPrimary else Color(0xFFF43F5E))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("نوع المحول", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text(connType, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("صلاحيات الإنترنت", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text("GRANTED (Android)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            }
        }

        Button(
            onClick = {
                networkManager.refreshConnectionStatus()
                Toast.makeText(context, if (isOnline) "تم التحقق من الاتصال: متصل" else "جاري إعادة فحص الاتصال...", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("إعادة فحص الاتصال الآن", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ThemeAppearanceView(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentThemeMode by ThemeManager.themeMode.collectAsState()
    val isHighContrast by ThemeManager.isHighContrast.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = IndigoAccent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = IndigoAccent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تخصيص المظهر وإمكانية الوصول",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "اختر السمة المفضلة لتجربة استخدام مريحة ومتناسقة عبر كامل شاشات التطبيق.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        Text(
            text = "اختر وضع السمة (Select Theme Mode)",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        // 3 Visual Theme Mode Selection Cards
        AppThemeMode.values().forEach { mode ->
            val isSelected = currentThemeMode == mode
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) IndigoAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        ThemeManager.setThemeMode(mode, context)
                        Toast.makeText(context, "${mode.titleAr} مفعل بنجاح", Toast.LENGTH_SHORT).show()
                    }
                    .testTag("theme_mode_card_${mode.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = {
                            ThemeManager.setThemeMode(mode, context)
                        },
                        colors = RadioButtonDefaults.colors(selectedColor = IndigoAccent)
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when (mode) {
                            AppThemeMode.DARK -> Color(0xFF000000)
                            AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
                            AppThemeMode.SYSTEM -> MaterialTheme.colorScheme.primaryContainer
                        },
                        border = BorderStroke(1.dp, if (mode == AppThemeMode.LIGHT) Color(0xFFE4E4E7) else Color(0xFF27272A)),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (mode) {
                                    AppThemeMode.DARK -> Icons.Default.NightsStay
                                    AppThemeMode.LIGHT -> Icons.Default.WbSunny
                                    AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                },
                                contentDescription = null,
                                tint = when (mode) {
                                    AppThemeMode.DARK -> AmberGold
                                    AppThemeMode.LIGHT -> IndigoAccent
                                    AppThemeMode.SYSTEM -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = mode.titleAr,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "(${mode.titleEn})",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        Text(
                            text = mode.descriptionAr,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        // Accessibility & High Contrast Options
        Text(
            text = "إمكانية الوصول والتباين العالي (Accessibility)",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldPrimary.copy(alpha = 0.15f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Contrast, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column {
                        Text(
                            text = "وضع التباين العالي (High Contrast)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "تعزيز حدود العناصر ووضوح النصوص لضعاف البصر",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }

                Switch(
                    checked = isHighContrast,
                    onCheckedChange = { enabled ->
                        ThemeManager.setHighContrast(enabled, context)
                        Toast.makeText(context, if (enabled) "تم تفعيل التباين العالي" else "تم إلغاء التباين العالي", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("high_contrast_switch")
                )
            }
        }

        // Live Interactive Theme Preview Card
        Text(
            text = "معاينة حية للمظهر الحالي (Live Component Preview)",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("DZ", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        Column {
                            Text("LAIT PRO Preview", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text("Live Theme Rendering", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Active Badge",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "هكذا ستظهر المنشورات، الرسائل، وغرف المحادثات الصوتية بالسمة المختارة.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("زر أساسي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("زر ثانوي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = IndigoAccent,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IndigoAccent.copy(alpha = 0.12f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = IndigoAccent)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (badgeText != null) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = badgeColor
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (badgeColor == AmberGold) Color.Black else Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
