package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.AppNotification
import com.example.data.model.FriendRequestItem
import com.example.data.model.NotificationType
import com.example.data.model.ProfileMode
import com.example.data.repository.AuthState
import com.example.service.LitproBackgroundSyncService
import com.example.ui.components.*
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationProvider
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val localizationManager = remember { LocalizationManager.getInstance(context) }

            LocalizationProvider(localizationManager = localizationManager) {
                BizConnectThemeManager {
                    val authState by viewModel.authState.collectAsStateWithLifecycle()
                    val passwordResetState by viewModel.passwordResetState.collectAsStateWithLifecycle()
                    val isEmailVerificationPending by viewModel.isEmailVerificationPending.collectAsStateWithLifecycle()
                    val emailVerificationPurpose by viewModel.emailVerificationPurpose.collectAsStateWithLifecycle()
                    val emailVerificationState by viewModel.emailVerificationState.collectAsStateWithLifecycle()
                    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
                    val savedAccountProviders by viewModel.savedAccountProviders.collectAsStateWithLifecycle()
                    val savedDraft by viewModel.savedRegistrationDraft.collectAsStateWithLifecycle()
                    val firebaseUser by viewModel.currentFirebaseUserFlow
                        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
                    val systemInDark = isSystemInDarkTheme()

                    if (firebaseUser == null || isEmailVerificationPending) {
                        AuthScreen(
                            authState = authState,
                            passwordResetState = passwordResetState,
                            savedAccounts = savedAccounts,
                            savedAccountProviders = savedAccountProviders,
                            onRemoveSavedAccount = { uid -> viewModel.removeSavedAccount(uid) },
                            savedRegistrationDraft = savedDraft,
                            onSaveRegistrationDraft = { draft -> viewModel.updateRegistrationDraft(draft) },
                            onPasswordSignIn = { identifier, password ->
                                viewModel.signInWithIdentifierAndPassword(identifier, password)
                            },
                            onRegisterWithEmail = { name, handle, email, phone, password, wilaya ->
                                viewModel.registerWithEmailAndPassword(name, handle, email, phone, password, wilaya)
                            },
                            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                            onRegisterWithGoogle = { name, handle, phone, wilaya ->
                                viewModel.registerWithGoogle(context, name, handle, phone, wilaya)
                            },
                            onSendPasswordReset = { email ->
                                viewModel.sendPasswordResetEmail(email)
                            },
                            onVerifyPasswordResetCode = { code ->
                                viewModel.verifyPasswordResetCode(code)
                            },
                            onConfirmPasswordReset = { code, newPassword ->
                                viewModel.confirmPasswordReset(code, newPassword)
                            },
                            onResetPasswordState = { viewModel.resetPasswordResetState() },
                            onAttemptAutoSignIn = { viewModel.attemptAutoSignIn(context) },
                            onDismissError = { viewModel.clearAuthError() },
                            onToggleTheme = { viewModel.toggleTheme(systemInDark) },
                            isEmailVerificationRequired = isEmailVerificationPending,
                            verificationEmail = firebaseUser?.email.orEmpty(),
                            verificationPurpose = emailVerificationPurpose,
                            emailVerificationState = emailVerificationState,
                            onSendEmailVerificationCode = { viewModel.sendEmailVerificationCode() },
                            onVerifyEmailCode = { code -> viewModel.verifyEmailCode(code) },
                            onCheckEmailVerified = { viewModel.checkEmailVerification() },
                            onCancelEmailVerification = { viewModel.cancelEmailVerification(context) }
                        )
                    } else {
                        val uid = firebaseUser!!.uid
                        LaunchedEffect(uid) {
                            viewModel.handleNotificationIntent(intent)
                        }
                        key(uid) {
                            BizConnectApp(viewModel = viewModel, currentUserId = uid)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleNotificationIntent(intent)
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            viewModel.releaseCallResourcesOnAppKill()
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BizConnectApp(
    viewModel: MainViewModel,
    currentUserId: String
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val voiceRooms by viewModel.voiceRooms.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
    val isHandRaised by viewModel.isHandRaised.collectAsStateWithLifecycle()
    val isSpeakerphoneEnabled by viewModel.isSpeakerphoneEnabled.collectAsStateWithLifecycle()
    val investmentSignalsCount by viewModel.investmentSignalsCount.collectAsStateWithLifecycle()
    val isBroadcaster by viewModel.isBroadcaster.collectAsStateWithLifecycle()
    val raisedHandsList by viewModel.raisedHands.collectAsStateWithLifecycle()
    val stageSpeakersList by viewModel.stageSpeakers.collectAsStateWithLifecycle()
    val roomMessagesList by viewModel.roomMessages.collectAsStateWithLifecycle()
    val voiceRoomRemoteUsers by viewModel.voiceRoomRemoteUsers.collectAsStateWithLifecycle()
    val voiceRoomError by viewModel.voiceRoomError.collectAsStateWithLifecycle()
    val activeSpeakingUids by viewModel.activeSpeakingUids.collectAsStateWithLifecycle()
    val speakerVolumes by viewModel.speakerVolumes.collectAsStateWithLifecycle()

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingOperationsCount by viewModel.pendingOperationsCount.collectAsStateWithLifecycle()
    val connectionType by viewModel.connectionType.collectAsStateWithLifecycle()
    val isPeerTyping by viewModel.isPeerTyping.collectAsStateWithLifecycle()
    val typingPeerIds by viewModel.typingPeerIds.collectAsStateWithLifecycle()

    val selectedPeer by viewModel.selectedPeer.collectAsStateWithLifecycle()
    val currentMessages by viewModel.currentConversation.collectAsStateWithLifecycle()
    val allActiveMessages by viewModel.allActiveMessages.collectAsStateWithLifecycle()

    val allPosts by viewModel.allPosts.collectAsStateWithLifecycle()
    val pagedFeedPosts = viewModel.pagedFeedPosts.collectAsLazyPagingItems()
    val pagedPostComments = viewModel.pagedPostComments.collectAsLazyPagingItems()
    val reels by viewModel.reels.collectAsStateWithLifecycle()
    val postComments by viewModel.postComments.collectAsStateWithLifecycle()
    val contextFilteredPosts by viewModel.contextFilteredPosts.collectAsStateWithLifecycle()
    val contextFilteredStories by viewModel.contextFilteredStories.collectAsStateWithLifecycle()
    val activeProfileMode by viewModel.activeProfileMode.collectAsStateWithLifecycle()
    val feedContextModeOnly by viewModel.feedContextModeOnly.collectAsStateWithLifecycle()
    val latestKyc by viewModel.latestKyc.collectAsStateWithLifecycle()

    // New domain entities
    val craftsmen by viewModel.craftsmen.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val wholesaleProducts by viewModel.wholesaleProducts.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val followingUserIds by viewModel.followingUserIds.collectAsStateWithLifecycle()
    val followersUserIds by viewModel.followersUserIds.collectAsStateWithLifecycle()
    val friendSuggestions by viewModel.friendSuggestions.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val incomingFriendRequests by viewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val sentFriendRequests by viewModel.sentFriendRequests.collectAsStateWithLifecycle()
    val activeVideoCall by viewModel.activeVideoCall.collectAsStateWithLifecycle()
    val incomingVideoCall by viewModel.incomingVideoCall.collectAsStateWithLifecycle()
    val isCallMicMuted by viewModel.isCallMicMuted.collectAsStateWithLifecycle()
    val isCallCameraOn by viewModel.isCallCameraOn.collectAsStateWithLifecycle()
    val remoteVideoUid by viewModel.remoteVideoUid.collectAsStateWithLifecycle()
    val isRemoteVideoEnabled by viewModel.isRemoteVideoEnabled.collectAsStateWithLifecycle()
    val videoCallError by viewModel.videoCallError.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val storeOrders by viewModel.storeOrders.collectAsStateWithLifecycle()
    val userSubscription by viewModel.userSubscription.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val moderationReports by viewModel.moderationReports.collectAsStateWithLifecycle()
    val transportAccounts by viewModel.transportAccounts.collectAsStateWithLifecycle()
    val myTransportAccount by viewModel.myTransportAccount.collectAsStateWithLifecycle()
    val myTransportRides by viewModel.myTransportRides.collectAsStateWithLifecycle()
    val openTransportRides by viewModel.openTransportRides.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val activeGroup by viewModel.activeGroup.collectAsStateWithLifecycle()
    val activeGroupMessages by viewModel.activeGroupMessages.collectAsStateWithLifecycle()
    val dailySnaps by viewModel.dailySnaps.collectAsStateWithLifecycle()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val systemInDark = isSystemInDarkTheme()
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val strings = LocalStrings.current

    var showCreateModal by remember { mutableStateOf(false) }
    var createModalInitialType by remember { mutableStateOf(CreateContentType.SELECT) }
    var selectedReelPostIdForComments by remember { mutableStateOf<String?>(null) }
    var showCreateStoryFromModal by remember { mutableStateOf(false) }
    var showArchitectureBlueprint by remember { mutableStateOf(false) }
    var showProfileSetup by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showInboxAccountSwitcherSheet by remember { mutableStateOf(false) }
    var showInboxSignOutConfirm by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    val openNotificationsSheetEvent by viewModel.openNotificationsSheetEvent.collectAsStateWithLifecycle()
    LaunchedEffect(openNotificationsSheetEvent) {
        if (openNotificationsSheetEvent) {
            showNotificationsSheet = true
            viewModel.consumeOpenNotificationsSheetEvent()
        }
    }
    var showKycVerification by remember { mutableStateOf(false) }
    var showStoreScreen by remember { mutableStateOf(false) }
    var storeInitialTabIndex by remember { mutableIntStateOf(0) }
    var showRideRequestScreen by remember { mutableStateOf(false) }
    var ridePrefillLocation by remember { mutableStateOf<com.example.util.ChatLocationPayload?>(null) }
    var showDriverDashboardScreen by remember { mutableStateOf(false) }
    var showPremiumScreen by remember { mutableStateOf(false) }
    var showAdminModerationScreen by remember { mutableStateOf(false) }
    var inspectedPeerProfile by remember { mutableStateOf<UserProfileEntity?>(null) }
    val openPeerProfileEvent by viewModel.openPeerProfileEvent.collectAsStateWithLifecycle()
    LaunchedEffect(openPeerProfileEvent) {
        openPeerProfileEvent?.let { visitor ->
            inspectedPeerProfile = visitor
            viewModel.consumeOpenPeerProfileEvent()
        }
    }
    var activePitchRoomForSheet by remember { mutableStateOf<com.example.data.local.entities.VoiceRoomEntity?>(null) }
    var activeMessageBanner by remember { mutableStateOf<AppNotification?>(null) }
    val seenBannerNotificationIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(notifications, selectedPeer, selectedTab) {
        val newestUnread = notifications.firstOrNull { notif ->
            !notif.isRead &&
                notif.type == NotificationType.NEW_MESSAGE &&
                !seenBannerNotificationIds.contains(notif.id) &&
                selectedPeer?.id != notif.relatedUserId
        }
        if (newestUnread != null) {
            seenBannerNotificationIds.add(newestUnread.id)
            activeMessageBanner = newestUnread
        }
    }

    LaunchedEffect(activeMessageBanner) {
        if (activeMessageBanner != null) {
            delay(4500L)
            activeMessageBanner = null
        }
    }

    val cryptoError by com.example.util.CryptoEncryptionManager.lastError.collectAsStateWithLifecycle()
    LaunchedEffect(cryptoError) {
        cryptoError?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
            com.example.util.CryptoEncryptionManager.clearLastError()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            LitproBackgroundSyncService.start(context, currentUserId)
        }
    }

    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        LitproBackgroundSyncService.start(context, currentUserId)
    }

    val peers = remember(allUsers, currentUserId) {
        allUsers.filter { it.id != currentUserId }
    }

    if (currentUser == null) {
        var showRecoveryActions by remember(currentUserId) { mutableStateOf(false) }
        LaunchedEffect(currentUserId) {
            delay(4500L)
            showRecoveryActions = true
        }
        FrostedGlassBackground {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.litpro_app_icon),
                        contentDescription = "LAIT PRO",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Text(
                        text = "LAIT PRO",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    CircularProgressIndicator(color = IndigoAccent)
                    Text(
                        text = "جاري تجهيز حسابك...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    if (showRecoveryActions) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { viewModel.retryProfileSync() },
                                modifier = Modifier.testTag("loading_retry_sync_button")
                            ) {
                                Text("إعادة المحاولة")
                            }
                            OutlinedButton(
                                onClick = { viewModel.signOut(context) },
                                modifier = Modifier.testTag("loading_sign_out_button")
                            ) {
                                Text("تسجيل الخروج")
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (!currentUser!!.isProfileCompleted) {
        OnboardingSetupScreen(
            currentUser = currentUser!!,
            allUsersWithPhone = allUsers.filter { it.id != currentUserId && it.phone.isNotBlank() },
            onCompleteProfile = { name, handle, bio, wilaya, avatarUrl ->
                viewModel.completeOnboarding(name, handle, bio, wilaya, avatarUrl)
            },
            onSendFriendRequest = { userId ->
                viewModel.sendFriendRequest(userId)
            }
        )
        return
    }

    if (showProfileSetup) {
        UserProfileSetupScreen(
            currentProfile = currentUser,
            onSaveProfile = { updated -> viewModel.updateUserProfile(updated) },
            onBack = { showProfileSetup = false }
        )
        return
    }

    if (showKycVerification) {
        KycVerificationScreen(
            user = currentUser,
            latestKyc = latestKyc,
            onSubmitKyc = { entityType, regNum, taxId, docUri ->
                viewModel.submitKycDocument(entityType, regNum, taxId, docUri)
                showKycVerification = false
            },
            onNavigateBack = { showKycVerification = false }
        )
        return
    }

    BackHandler(
        enabled = activeRoom == null &&
            activeGroup == null &&
            selectedPeer == null &&
            !showRideRequestScreen &&
            !showDriverDashboardScreen &&
            selectedTab != 0
    ) {
        viewModel.selectedTab.value = 0
    }

    val showConnectivityBanner = !isOnline || pendingOperationsCount > 0

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        ConnectivityStatusBanner(
            isOnline = isOnline,
            pendingCount = pendingOperationsCount,
            onRetrySync = {
                viewModel.refreshInternetConnection()
                viewModel.triggerPendingSyncNow()
            }
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
    Scaffold(
        topBar = {
            if (activeRoom == null &&
                activeGroup == null &&
                selectedPeer == null &&
                !showRideRequestScreen &&
                !showDriverDashboardScreen &&
                selectedTab == 0
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!showConnectivityBanner) Modifier.statusBarsPadding() else Modifier)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Start: Quick Create (+) matching Instagram feed top-start action
                        IconButton(
                            onClick = {
                                createModalInitialType = CreateContentType.SELECT
                                showCreateModal = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("topbar_create_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = strings.navCreate,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(27.dp)
                            )
                        }

                        // Center: Royal Crown & Chat Bubble litpro brand mark
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                val nextMode = if (activeProfileMode.isBusinessOrInvestor) {
                                    ProfileMode.SOCIAL
                                } else {
                                    ProfileMode.BUSINESS
                                }
                                viewModel.switchProfileMode(nextMode)
                            }
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.litpro_app_icon),
                                contentDescription = "LAIT PRO",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(7.dp))
                            )
                            Text(
                                text = "LAIT PRO",
                                fontWeight = FontWeight.Black,
                                fontSize = 21.sp,
                                letterSpacing = (-0.5).sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Trailing Action Icons: Store, Notifications, Theme, Settings
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            // E-Commerce Store & Yassir Transport Shortcut
                            val cartCount = remember(cartItems) { cartItems.sumOf { it.quantity } }
                            IconButton(
                                onClick = {
                                    storeInitialTabIndex = 0
                                    showStoreScreen = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("topbar_store_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (cartCount > 0) {
                                            Badge(
                                                containerColor = EmeraldPrimary,
                                                contentColor = Color.White
                                            ) {
                                                Text("$cartCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ShoppingBag,
                                        contentDescription = strings.marketsShortcut,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            // Notifications (Heart / Activity + Incoming Friend Requests)
                            IconButton(
                                onClick = { showNotificationsSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("notifications_bell_button")
                            ) {
                                val unreadCount = notifications.count { !it.isRead } + incomingFriendRequests.size
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = Color.White
                                            ) {
                                                Text("$unreadCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = "الإشعارات",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            // Theme Toggle (Day / Night)
                            IconButton(
                                onClick = {
                                    viewModel.toggleTheme(systemInDark)
                                    val willBeDark = !isDark
                                    android.widget.Toast.makeText(
                                        context,
                                        if (willBeDark) strings.darkModeOn else strings.lightModeOn,
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                    contentDescription = "Theme Mode",
                                    tint = if (isDark) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // Settings (contains Business tools, Wholesale, Theme, Languages...)
                            IconButton(
                                onClick = { showSettingsDialog = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = strings.settingsMenu,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    DualProfileSwitcherHeader(
                        activeMode = activeProfileMode,
                        onSwitchMode = { targetMode ->
                            viewModel.switchProfileMode(targetMode)
                        },
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    val headerDividerColor by animateColorAsState(
                        targetValue = if (activeProfileMode.isBusinessOrInvestor) {
                            AmberGold.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                        },
                        animationSpec = androidx.compose.animation.core.spring(
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                        ),
                        label = "header_divider_color"
                    )
                    HorizontalDivider(color = headerDividerColor)
                }
            }
        },
        bottomBar = {
            if (activeRoom == null &&
                activeGroup == null &&
                selectedPeer == null &&
                !showRideRequestScreen &&
                !showDriverDashboardScreen
            ) {
                val totalUnreadCount = remember(allActiveMessages, currentUser, currentUserId) {
                    val myId = currentUser?.id ?: currentUserId
                    allActiveMessages.count { it.receiverId == myId && !it.isRead && !it.isSelfDestructed }
                }
                val profileHasDot = incomingFriendRequests.isNotEmpty() || notifications.any { !it.isRead }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        // 1. Home Feed
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { viewModel.selectedTab.value = 0 },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.Home else Icons.Outlined.Home,
                                    contentDescription = strings.navHome,
                                    modifier = Modifier.size(26.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = strings.navHome,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                indicatorColor = Color.Transparent
                            )
                        )

                        // 2. Reels
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { viewModel.selectedTab.value = 1 },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == 1) Icons.Default.Movie else Icons.Outlined.Movie,
                                    contentDescription = strings.navReels,
                                    modifier = Modifier.size(26.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = strings.navReels,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                indicatorColor = Color.Transparent
                            )
                        )

                        // 3. Direct Messages (Paper-Plane with Unread Badge)
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { viewModel.selectedTab.value = 2 },
                            modifier = Modifier.testTag("messages_tab_button"),
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (totalUnreadCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = Color.White
                                            ) {
                                                Text("$totalUnreadCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == 2) {
                                            Icons.AutoMirrored.Filled.Send
                                        } else {
                                            Icons.AutoMirrored.Outlined.Send
                                        },
                                        contentDescription = strings.messagesTitle,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = strings.messagesTitle,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                indicatorColor = Color.Transparent
                            )
                        )

                        // 4. Search / Explore
                        NavigationBarItem(
                            selected = selectedTab == 4,
                            onClick = { viewModel.selectedTab.value = 4 },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == 4) Icons.Default.Search else Icons.Outlined.Search,
                                    contentDescription = strings.navExplore,
                                    modifier = Modifier.size(26.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = strings.navExplore,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selectedTab == 4) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                indicatorColor = Color.Transparent
                            )
                        )

                        // 5. Profile (Circular Avatar with Red Notification Dot)
                        NavigationBarItem(
                            selected = selectedTab == 3,
                            onClick = { viewModel.selectedTab.value = 3 },
                            icon = {
                                val myAvatar = currentUser?.avatarUrl.orEmpty()
                                val hasAvatarPhoto = myAvatar.isNotBlank() &&
                                    (myAvatar.startsWith("http") ||
                                        myAvatar.startsWith("content") ||
                                        myAvatar.startsWith("file") ||
                                        myAvatar.startsWith("data:"))
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (selectedTab == 3) {
                                                    Modifier.background(MaterialTheme.colorScheme.onSurface)
                                                        .padding(1.5.dp)
                                                        .clip(CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (hasAvatarPhoto) {
                                            AsyncImage(
                                                model = myAvatar,
                                                contentDescription = strings.navProfile,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (selectedTab == 3) {
                                                    Icons.Default.AccountCircle
                                                } else {
                                                    Icons.Outlined.AccountCircle
                                                },
                                                contentDescription = strings.navProfile,
                                                modifier = Modifier.size(25.dp)
                                            )
                                        }
                                    }
                                    if (profileHasDot) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = strings.navProfile,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when {
                // View 1: Active Voice Pitch Room
                activeRoom != null -> {
                    ActiveRoomView(
                        room = activeRoom!!,
                        isMicMuted = isMicMuted,
                        isHandRaised = isHandRaised,
                        investmentInterestCount = investmentSignalsCount,
                        isSpeakerphoneEnabled = isSpeakerphoneEnabled,
                        isBroadcaster = isBroadcaster,
                        currentUserId = currentUser?.id ?: currentUserId,
                        currentUserName = currentUser?.name.orEmpty().ifBlank { "أنت" },
                        raisedHandsList = raisedHandsList,
                        stageSpeakersList = stageSpeakersList,
                        remoteUsers = voiceRoomRemoteUsers,
                        roomMessagesList = roomMessagesList,
                        activeSpeakingUids = activeSpeakingUids,
                        speakerVolumes = speakerVolumes,
                        connectionError = voiceRoomError,
                        onToggleMic = { viewModel.toggleMic() },
                        onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
                        onToggleHandRaise = { viewModel.toggleHandRaise() },
                        onSignalInterest = { viewModel.signalInvestmentInterest() },
                        onLeaveRoom = { viewModel.leaveVoiceRoom() },
                        onAcceptHandRaise = { user -> viewModel.acceptRaisedHand(user) },
                        onLowerHand = { user -> viewModel.lowerHandForUser(user) },
                        onSendChatMessage = { msg -> viewModel.sendRoomMessage(msg) }
                    )
                }

                // View 2: Active Ephemeral Chat View
                selectedPeer != null -> {
                    EphemeralChatView(
                        peer = selectedPeer!!,
                        messages = currentMessages,
                        onSendMessage = { text, mediaType, ttlHours, isBurnOnRead, countdownSeconds ->
                            viewModel.sendEphemeralMessage(text, mediaType, ttlHours, isBurnOnRead, countdownSeconds)
                        },
                        onBack = { viewModel.selectedPeer.value = null },
                        onSelfDestruct = { msgId ->
                            viewModel.markMessageSelfDestructed(msgId)
                        },
                        onReadAndBurn = { msgId, countdownSeconds ->
                            viewModel.readAndBurnMessage(msgId, countdownSeconds)
                        },
                        onTriggerCleanup = {
                            viewModel.triggerManualCleanup()
                        },
                        currentUserId = currentUser?.id ?: currentUserId,
                        onMarkAsRead = { msgId ->
                            viewModel.markMessageAsRead(msgId)
                        },
                        onSimulatePeerRead = { msgId ->
                            viewModel.simulatePeerRead(msgId)
                        },
                        onSimulateAllRead = {
                            viewModel.simulateAllReadForCurrentPeer()
                        },
                        isPeerTyping = isPeerTyping == selectedPeer?.id,
                        onTypingChanged = { typing ->
                            selectedPeer?.id?.let { peerId ->
                                viewModel.updateOutgoingTypingStatus(peerId, typing)
                            }
                        },
                        isOnline = isOnline,
                        onToggleSaveMessage = { msgId, currentSaved ->
                            viewModel.toggleSaveMessage(msgId, currentSaved)
                        },
                        onToggleReaction = { msgId, emoji ->
                            viewModel.toggleMessageReaction(msgId, emoji)
                        },
                        onOpenPeerProfile = {
                            inspectedPeerProfile = selectedPeer
                        },
                        onStartVideoCall = {
                            selectedPeer?.let { peer -> viewModel.startVideoCall(peer) }
                        },
                        onSendVoiceMessage = { audioUrl, contentPayload, durationMs, waveform, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            val secsTotal = (durationMs / 1000L).coerceAtLeast(1L)
                            val label = String.format("%02d:%02d", secsTotal / 60L, secsTotal % 60L)
                            val finalContent = contentPayload.ifBlank { label }
                            viewModel.sendEphemeralMessage(
                                content = finalContent,
                                mediaType = "VOICE",
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                burnCountdownSeconds = countdownSeconds,
                                audioUrl = audioUrl,
                                durationMs = durationMs,
                                waveform = waveform,
                                messageId = msgId
                            )
                        },
                        onQueueOfflineVoice = { filePath, durationMs, waveform, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            viewModel.queuePendingVoiceMessage(
                                filePath = filePath,
                                durationMs = durationMs,
                                waveform = waveform,
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                countdownSeconds = countdownSeconds,
                                messageId = msgId
                            )
                        },
                        onQueueOfflineMedia = { rawUri, mediaType, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            viewModel.queuePendingChatMedia(
                                rawUri = rawUri,
                                mediaType = mediaType,
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                countdownSeconds = countdownSeconds,
                                messageId = msgId
                            )
                        },
                        onRequestTransportWithLocation = { locPayload ->
                            viewModel.selectedPeer.value = null
                            ridePrefillLocation = locPayload
                            showRideRequestScreen = true
                        }
                    )
                }

                // View 3: App Screens
                else -> {
                    when (selectedTab) {
                        0 -> FeedScreen(
                            posts = contextFilteredPosts,
                            stories = contextFilteredStories,
                            craftsmen = craftsmen,
                            projects = projects,
                            jobs = jobs,
                            allUsers = allUsers,
                            followingUserIds = followingUserIds,
                            voiceRooms = voiceRooms,
                            onJoinPitchRoom = { room -> activePitchRoomForSheet = room },
                            friendSuggestions = friendSuggestions,
                            onAddFriend = { userId -> viewModel.toggleFriendRequest(userId) },
                            onDismissFriendSuggestion = { userId -> viewModel.dismissFriendSuggestion(userId) },
                            onToggleLike = { id, liked -> viewModel.togglePostLike(id, liked) },
                            onOpenChatWithUser = { peer -> viewModel.openEphemeralChat(peer) },
                            onSendVoiceToWorker = { worker ->
                                val user = allUsers.find { it.id == worker.id } ?: UserProfileEntity(
                                    id = worker.id,
                                    name = worker.name,
                                    handle = "@${worker.name.replace(" ", "_")}",
                                    avatarUrl = worker.avatarUrl
                                )
                                viewModel.openEphemeralChat(user)
                            },
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            onBlockUser = { userId -> viewModel.blockUser(userId) },
                            onToggleWorkerAvailability = { workerId -> viewModel.toggleWorkerAvailability(workerId) },
                            onSubmitProposal = { projId -> viewModel.submitProposal(projId) },
                            onApplyToJob = { jobId -> viewModel.applyToJob(jobId) },
                            onToggleSaveJob = { jobId -> viewModel.toggleSaveJob(jobId) },
                            onCreatePost = { content, isBusiness, valu, wilaya ->
                                viewModel.createNewPost(content, isBusiness, valu, wilaya)
                            },
                            onPostStory = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId ->
                                viewModel.postStory(
                                    caption = caption,
                                    mediaUrl = mediaUrl,
                                    isBusiness = isBusiness,
                                    ttlHours = ttlHours,
                                    filterId = filterId,
                                    musicTitle = musicTitle,
                                    musicArtist = musicArtist,
                                    musicUri = musicUri,
                                    musicStartMs = musicStartMs,
                                    showMusicSticker = showMusicSticker,
                                    showMusicLyrics = showMusicLyrics,
                                    musicLyrics = musicLyrics,
                                    musicPosX = musicPosX,
                                    musicPosY = musicPosY,
                                    fontStyleId = fontStyleId
                                )
                            },
                            onPostStoryWithResult = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId, onResult ->
                                viewModel.postStory(
                                    caption = caption,
                                    mediaUrl = mediaUrl,
                                    isBusiness = isBusiness,
                                    ttlHours = ttlHours,
                                    filterId = filterId,
                                    musicTitle = musicTitle,
                                    musicArtist = musicArtist,
                                    musicUri = musicUri,
                                    musicStartMs = musicStartMs,
                                    showMusicSticker = showMusicSticker,
                                    showMusicLyrics = showMusicLyrics,
                                    musicLyrics = musicLyrics,
                                    musicPosX = musicPosX,
                                    musicPosY = musicPosY,
                                    fontStyleId = fontStyleId,
                                    onResult = onResult
                                )
                            },
                            onDeleteStory = { storyId ->
                                viewModel.deleteStory(storyId)
                            },
                            onRepostReel = { reel, quote ->
                                viewModel.repostReel(
                                    authorName = reel.authorName,
                                    authorHandle = reel.authorHandle,
                                    reelDesc = reel.description,
                                    videoCoverUrl = reel.videoCoverUrl,
                                    quoteNote = quote
                                )
                            },
                            currentUserAvatar = currentUser?.avatarUrl.orEmpty(),
                            activeProfileMode = activeProfileMode,
                            isModeFilterActive = feedContextModeOnly,
                            onToggleModeFilter = { modeOnly -> viewModel.setFeedContextModeOnly(modeOnly) },
                            onSwitchProfileMode = { mode -> viewModel.switchProfileMode(mode) },
                            reels = reels,
                            commentsMap = postComments,
                            onAddPostComment = { postId, text -> viewModel.addPostComment(postId, text) },
                            onAddPostReply = { postId, parentId, replyToName, text ->
                                viewModel.addPostComment(postId, text, parentId, replyToName)
                            },
                            onToggleCommentLike = { postId, commentId -> viewModel.toggleCommentLike(postId, commentId) },
                            onCreateReelClick = {
                                createModalInitialType = CreateContentType.REEL
                                showCreateModal = true
                            },
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            onOpenPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onSubmitModerationReport = { type, id, authorId, title, reason ->
                                viewModel.submitModerationReport(type, id, authorId, title, reason)
                            },
                            pagedPosts = pagedFeedPosts,
                            onRefreshFeed = { viewModel.refreshFeedPosts() },
                            onOpenCommentsForPost = { postId ->
                                if (postId.isBlank()) viewModel.closeComments() else viewModel.openCommentsForPost(postId)
                            },
                            pagedPostComments = pagedPostComments
                        )

                        1 -> ReelsFeedView(
                            onOpenChatWithUser = { peer -> viewModel.openEphemeralChat(peer) },
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            followingUserIds = followingUserIds,
                            reels = reels,
                            allUsers = allUsers,
                            onCreateReelClick = {
                                createModalInitialType = CreateContentType.REEL
                                showCreateModal = true
                            },
                            onToggleLike = { postId, liked -> viewModel.togglePostLike(postId, liked) },
                            onOpenComments = { postId ->
                                selectedReelPostIdForComments = postId
                                viewModel.openCommentsForPost(postId)
                            },
                            onRepostReel = { reel, quote ->
                                viewModel.repostReel(
                                    authorName = reel.authorName,
                                    authorHandle = reel.authorHandle,
                                    reelDesc = reel.description,
                                    videoCoverUrl = reel.videoCoverUrl,
                                    quoteNote = quote
                                )
                            },
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            onOpenPeerProfile = { peer -> inspectedPeerProfile = peer },
                            modifier = Modifier.fillMaxSize()
                        )

                        2 -> MessagesScreen(
                            peers = peers,
                            onSelectPeer = { peer -> viewModel.openEphemeralChat(peer) },
                            allMessages = allActiveMessages,
                            currentUserId = currentUser?.id ?: currentUserId,
                            typingPeerIds = typingPeerIds,
                            onSimulateAllRead = {
                                val myId = currentUser?.id ?: currentUserId
                                allActiveMessages.filter { it.senderId == myId && !it.isRead }.forEach { msg ->
                                    viewModel.markMessageAsRead(msg.id)
                                }
                            },
                            onBack = { viewModel.selectedTab.value = 0 },
                            onViewPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onStartVideoCall = { peer -> viewModel.startVideoCall(peer) },
                            groups = groups,
                            onCreateGroup = { name, desc, discoverable, eph24h ->
                                viewModel.createGroup(name, desc, discoverable, eph24h) { res ->
                                    android.widget.Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.groupCreatedNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onOpenGroup = { group -> viewModel.openGroup(group) },
                            onRequestJoinGroup = { group ->
                                viewModel.requestJoinGroup(group) { res ->
                                    android.widget.Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.groupPendingNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onCancelJoinRequest = { group -> viewModel.cancelJoinGroupRequest(group) },
                            voiceRooms = voiceRooms,
                            onJoinVoiceRoom = { room -> viewModel.joinVoiceRoom(room) },
                            onCreateVoiceRoom = { title, topic, goal, region ->
                                viewModel.createNewVoiceRoom(title, topic, goal, region)
                            },
                            onCleanExpiredNow = {
                                viewModel.triggerManualCleanup { purgedCount ->
                                    android.widget.Toast.makeText(
                                        context,
                                        String.format(strings.firestorePurgedNotice, purgedCount),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            dailySnaps = dailySnaps,
                            currentUserAvatar = currentUser?.avatarUrl.orEmpty(),
                            onSendDailySnap = { mediaUri, caption, onDone ->
                                viewModel.sendDailySnap(mediaUri, caption, onDone)
                            },
                            onMarkDailySnapViewed = { snapId ->
                                viewModel.markDailySnapViewed(snapId)
                            },
                            onReactDailySnap = { snapId, emoji ->
                                viewModel.reactToDailySnap(snapId, emoji) { res ->
                                    if (res.isFailure) {
                                        android.widget.Toast.makeText(
                                            context,
                                            res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onDeleteDailySnap = { snapId ->
                                viewModel.deleteDailySnap(snapId)
                            },
                            currentUserHandle = currentUser?.handle.orEmpty(),
                            incomingFriendRequests = incomingFriendRequests,
                            onAcceptFriendRequest = { req -> viewModel.acceptFriendRequest(req) },
                            onDeclineFriendRequest = { req -> viewModel.declineFriendRequest(req) },
                            onOpenAccountSwitcher = { showInboxAccountSwitcherSheet = true }
                        )

                        3 -> ProfileScreen(
                            user = currentUser,
                            allPosts = allPosts,
                            savedPostIds = savedPostIds,
                            followingUserIds = followingUserIds,
                            followersUserIds = followersUserIds,
                            allUsers = allUsers,
                            savedAccounts = savedAccounts,
                            onToggleFollowUser = { id -> viewModel.toggleFollowUser(id) },
                            onToggleSavePost = { id -> viewModel.toggleSavePost(id) },
                            onToggleLike = { id, liked -> viewModel.togglePostLike(id, liked) },
                            onUpdateProfile = { updated -> viewModel.updateUserProfile(updated) },
                            onUpdateAvatar = { url ->
                                currentUser?.id?.let { uid -> viewModel.updateAvatarUrl(uid, url) }
                            },
                            friendSuggestions = friendSuggestions,
                            onAddFriend = { id -> viewModel.toggleFriendRequest(id) },
                            onDismissFriendSuggestion = { id -> viewModel.dismissFriendSuggestion(id) },
                            onToggleMode = { viewModel.toggleDualMode() },
                            onOpenArchitectureBlueprint = { showArchitectureBlueprint = true },
                            onOpenProfileSetup = { showProfileSetup = true },
                            onOpenSettings = { showSettingsDialog = true },
                            onSignOut = { viewModel.signOut(context) },
                            onSetProfileMode = { isProf ->
                                viewModel.switchProfileMode(if (isProf) ProfileMode.BUSINESS else ProfileMode.SOCIAL)
                            },
                            latestKyc = latestKyc,
                            onOpenKycVerification = { showKycVerification = true },
                            activeMode = activeProfileMode,
                            onSwitchProfileMode = { mode -> viewModel.switchProfileMode(mode) },
                            incomingFriendRequests = incomingFriendRequests,
                            sentFriendRequests = sentFriendRequests,
                            onAcceptFriendRequest = { req -> viewModel.acceptFriendRequest(req) },
                            onDeclineFriendRequest = { req -> viewModel.declineFriendRequest(req) },
                            onCancelFriendRequest = { reqId -> viewModel.cancelFriendRequest(reqId) },
                            onOpenPremium = { showPremiumScreen = true },
                            onRemoveSavedAccount = { uid -> viewModel.removeSavedAccount(uid) }
                        )

                        4 -> SmartSearchScreen(
                            craftsmen = craftsmen,
                            projects = projects,
                            jobs = jobs,
                            onOpenChat = { id ->
                                val user = allUsers.find { it.id == id } ?: UserProfileEntity(id = id, name = "مستخدم LAIT PRO")
                                viewModel.openEphemeralChat(user)
                            },
                            onBack = { viewModel.selectedTab.value = 0 },
                            posts = allPosts,
                            users = peers,
                            followingUserIds = followingUserIds,
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            onToggleLike = { postId, liked -> viewModel.togglePostLike(postId, liked) },
                            reels = reels,
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            commentsMap = postComments,
                            onAddPostComment = { postId, text -> viewModel.addPostComment(postId, text) },
                            onAddPostReply = { postId, parentId, replyToName, text ->
                                viewModel.addPostComment(postId, text, parentId, replyToName)
                            },
                            onToggleCommentLike = { postId, commentId -> viewModel.toggleCommentLike(postId, commentId) },
                            onOpenCommentsForPost = { postId ->
                                if (postId.isBlank()) viewModel.closeComments() else viewModel.openCommentsForPost(postId)
                            },
                            pagedPostComments = pagedPostComments,
                            onOpenReelsTab = { viewModel.selectedTab.value = 1 },
                            onOpenPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onSubmitModerationReport = { type, id, authorId, title, reason ->
                                viewModel.submitModerationReport(type, id, authorId, title, reason)
                            }
                        )
                    }
                }
            }
            // Instagram-Style Floating Incoming Message Banner
            androidx.compose.animation.AnimatedVisibility(
                visible = activeMessageBanner != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                activeMessageBanner?.let { banner ->
                    val bannerSender = allUsers.firstOrNull { it.id == banner.relatedUserId }
                    val bannerAvatar = bannerSender?.avatarUrl?.takeIf { it.isNotBlank() } ?: banner.senderAvatar
                    val bannerName = bannerSender?.name?.takeIf { it.isNotBlank() } ?: banner.title
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, Color(0xFF0095F6).copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .clickable {
                                viewModel.markNotificationRead(banner.id)
                                val senderId = banner.relatedUserId
                                if (senderId.isNotBlank()) {
                                    val peer = bannerSender ?: UserProfileEntity(
                                        id = senderId,
                                        name = bannerName,
                                        avatarUrl = bannerAvatar
                                    )
                                    viewModel.openEphemeralChat(peer)
                                }
                                activeMessageBanner = null
                            }
                            .testTag("in_app_message_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0095F6).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bannerAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = bannerAvatar,
                                        contentDescription = bannerName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = bannerName,
                                        tint = Color(0xFF0095F6),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bannerName,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = banner.message,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { activeMessageBanner = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق التنبيه",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    } // end Scaffold weight Box
    } // end main Column

    // Full-screen feature overlays (Store, Premium, Admin Moderation)
    if (showStoreScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            StoreScreen(
                currentUser = currentUser,
                products = wholesaleProducts,
                cartItems = cartItems,
                orders = storeOrders,
                onAddToCart = { product, qty -> viewModel.addToCart(product, qty) },
                onUpdateCartQuantity = { productId, qty -> viewModel.updateCartQuantity(productId, qty) },
                onRemoveFromCart = { productId -> viewModel.removeFromCart(productId) },
                onCheckoutCart = { phone, wilaya, address, onDone ->
                    viewModel.placeOrdersFromCart(phone, wilaya, address, onDone)
                },
                onPlaceSingleOrder = { product, qty, phone, wilaya, address, onDone ->
                    viewModel.placeSingleProductOrder(product, qty, phone, wilaya, address, onDone)
                },
                onUpdateOrderStatus = { orderId, newStatus, minCreatedAt, onDone ->
                    viewModel.updateOrderStatus(orderId, newStatus, minCreatedAt, onDone)
                },
                onPublishProduct = { product, onDone ->
                    viewModel.publishWholesaleProduct(product, onDone)
                },
                onToggleSaveProduct = { productId, currentSaved ->
                    viewModel.toggleWholesaleProductSaved(productId, currentSaved)
                },
                onContactSeller = { product ->
                    val seller = allUsers.firstOrNull { it.id == product.sellerId } ?: UserProfileEntity(
                        id = product.sellerId.ifBlank { "seller_${product.id}" },
                        name = product.sellerName.ifBlank { product.storeName },
                        handle = product.sellerHandle,
                        avatarUrl = product.sellerAvatar,
                        wilaya = product.wilaya
                    )
                    showStoreScreen = false
                    viewModel.openEphemeralChat(seller)
                },
                onBack = { showStoreScreen = false },
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myTransportRides = myTransportRides,
                openTransportRides = openTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onToggleDriverOnline = { online, onDone ->
                    viewModel.toggleDriverOnline(online, onDone)
                },
                onRequestTransportRide = { ride, onDone ->
                    viewModel.requestTransportRide(ride, onDone)
                },
                onAcceptTransportRide = { ride, onDone ->
                    viewModel.acceptTransportRide(ride, onDone)
                },
                onUpdateTransportRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenTransportChat = { peer ->
                    showStoreScreen = false
                    viewModel.openEphemeralChat(peer)
                },
                onOpenRideRequestScreen = {
                    showStoreScreen = false
                    ridePrefillLocation = null
                    showRideRequestScreen = true
                },
                onOpenDriverDashboardScreen = {
                    showStoreScreen = false
                    showDriverDashboardScreen = true
                },
                onSendTransportLocationToPeer = { peer, locationPayload ->
                    showStoreScreen = false
                    viewModel.sendLocationMessageToPeer(peer, locationPayload, openChatAfterSend = true)
                },
                initialTabIndex = storeInitialTabIndex
            )
        }
    }

    if (showRideRequestScreen) {
        val prefill = ridePrefillLocation
        val isDropoffPrefill = prefill?.resolvedPurpose == com.example.util.TransportLocationPurpose.DROPOFF
        Surface(modifier = Modifier.fillMaxSize()) {
            RideRequestScreen(
                currentUser = currentUser,
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myRides = myTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onRequestRide = { ride, onDone ->
                    viewModel.requestTransportRide(ride, onDone)
                },
                onUpdateRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenChatWithUser = { peer ->
                    showRideRequestScreen = false
                    ridePrefillLocation = null
                    viewModel.openEphemeralChat(peer)
                },
                onSwitchToDriverDashboard = {
                    showRideRequestScreen = false
                    ridePrefillLocation = null
                    showDriverDashboardScreen = true
                },
                onBack = {
                    showRideRequestScreen = false
                    ridePrefillLocation = null
                },
                onSendLocationToPeer = { peer, locationPayload ->
                    showRideRequestScreen = false
                    ridePrefillLocation = null
                    viewModel.sendLocationMessageToPeer(peer, locationPayload, openChatAfterSend = true)
                },
                prefillPickupAddress = if (!isDropoffPrefill) prefill?.address.orEmpty() else "",
                prefillPickupWilaya = if (!isDropoffPrefill) prefill?.wilaya.orEmpty() else "",
                prefillPickupLat = if (!isDropoffPrefill) prefill?.latitude else null,
                prefillPickupLng = if (!isDropoffPrefill) prefill?.longitude else null,
                prefillDestinationAddress = if (isDropoffPrefill) prefill?.address.orEmpty() else "",
                prefillDestinationWilaya = if (isDropoffPrefill) prefill?.wilaya.orEmpty() else "",
                prefillDestinationLat = if (isDropoffPrefill) prefill?.latitude else null,
                prefillDestinationLng = if (isDropoffPrefill) prefill?.longitude else null
            )
        }
    }

    if (showDriverDashboardScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            DriverDashboardScreen(
                currentUser = currentUser,
                myTransportAccount = myTransportAccount,
                myRides = myTransportRides,
                openRides = openTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onToggleDriverOnline = { online, onDone ->
                    viewModel.toggleDriverOnline(online, onDone)
                },
                onAcceptRide = { ride, onDone ->
                    viewModel.acceptTransportRide(ride, onDone)
                },
                onUpdateRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenChatWithUser = { peer ->
                    showDriverDashboardScreen = false
                    viewModel.openEphemeralChat(peer)
                },
                onSwitchToRideRequest = {
                    showDriverDashboardScreen = false
                    ridePrefillLocation = null
                    showRideRequestScreen = true
                },
                onBack = { showDriverDashboardScreen = false },
                onSendLocationToPeer = { peer, locationPayload ->
                    showDriverDashboardScreen = false
                    viewModel.sendLocationMessageToPeer(peer, locationPayload, openChatAfterSend = true)
                }
            )
        }
    }

    activeGroup?.let { group ->
        Surface(modifier = Modifier.fillMaxSize()) {
            GroupChatScreen(
                group = group,
                messages = activeGroupMessages,
                currentUserId = currentUser?.id ?: currentUserId,
                availableUsers = allUsers,
                onSendMessage = { content, onDone ->
                    viewModel.sendGroupMessage(group, content, onDone)
                },
                onDeleteMessage = { msgId ->
                    viewModel.deleteGroupMessage(group.groupId, msgId)
                },
                onAddMember = { targetUser, onDone ->
                    viewModel.addGroupMember(group, targetUser, onDone)
                },
                onAdmitMember = { targetUid, targetName, onDone ->
                    viewModel.admitGroupMember(group, targetUid, targetName, onDone)
                },
                onRejectJoinRequest = { targetUid, onDone ->
                    viewModel.rejectGroupJoinRequest(group, targetUid, onDone)
                },
                onAssignMemberRole = { targetUid, role, onDone ->
                    viewModel.updateGroupMemberRole(group, targetUid, role, onDone)
                },
                onRemoveOrLeaveMember = { targetUid, onDone ->
                    viewModel.removeOrLeaveGroupMember(group, targetUid, onDone)
                },
                onRequestJoin = { onDone ->
                    viewModel.requestJoinGroup(group, onDone)
                },
                onCancelJoinRequest = { onDone ->
                    viewModel.cancelJoinGroupRequest(group, onDone)
                },
                onBack = { viewModel.closeGroup() }
            )
        }
    }

    if (showPremiumScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            PremiumSubscriptionsScreen(
                currentUser = currentUser,
                subscription = userSubscription,
                onSubscribe = { tier, onDone -> viewModel.subscribeToPlan(tier, onDone) },
                onCancelSubscription = { onDone -> viewModel.cancelSubscription(onDone) },
                onBack = { showPremiumScreen = false }
            )
        }
    }

    if (showAdminModerationScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AdminModerationScreen(
                isAdmin = isAdmin,
                reports = moderationReports,
                onResolveReport = { reportId, status, notes, minCreatedAt, onDone ->
                    viewModel.resolveModerationReport(reportId, status, notes, minCreatedAt, onDone)
                },
                onDeletePost = { postId, reportId, minCreatedAt, onDone ->
                    viewModel.adminDeletePost(postId, reportId, minCreatedAt, onDone)
                },
                onBack = { showAdminModerationScreen = false }
            )
        }
    }

    // Incoming 1-to-1 Video Call Banner (Top Overlay)
    IncomingVideoCallBanner(
        call = if (activeVideoCall == null) incomingVideoCall else null,
        onAccept = { call -> viewModel.acceptVideoCall(call) },
        onDecline = { call -> viewModel.declineVideoCall(call) },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
    )

    // Active 1-to-1 Video Call Overlay (Highest Z-Layer)
    activeVideoCall?.let { call ->
        ActiveVideoCallOverlay(
            call = call,
            currentUserId = currentUser?.id ?: currentUserId,
            isMicMuted = isCallMicMuted,
            isCameraOn = isCallCameraOn,
            isSpeakerEnabled = isSpeakerphoneEnabled,
            remoteVideoUid = remoteVideoUid,
            isRemoteVideoEnabled = isRemoteVideoEnabled,
            callError = videoCallError,
            onPermissionsGrantedReadyToJoin = { readyCall ->
                viewModel.joinVideoCallWithPermissions(readyCall)
            },
            onBindLocalVideo = { textureView ->
                viewModel.voiceRoomService.setupLocalVideo(textureView)
            },
            onBindRemoteVideo = { uid, surfaceView ->
                viewModel.voiceRoomService.setupRemoteVideo(uid, surfaceView)
            },
            onSwitchCamera = { viewModel.switchCallCamera() },
            onToggleMic = { viewModel.toggleCallMic() },
            onToggleCamera = { viewModel.toggleCallCamera() },
            onToggleSpeaker = { viewModel.toggleSpeakerphone() },
            onEndCall = { viewModel.endVideoCall() }
        )
    }
    } // end root Box

    // Modal Create Content Dialog
    if (showCreateModal) {
        CreateContentModal(
            allUsers = allUsers,
            currentUserId = currentUser?.id ?: currentUserId,
            onDismiss = {
                showCreateModal = false
                createModalInitialType = CreateContentType.SELECT
            },
            initialType = createModalInitialType,
            onCreatePost = { caption, imageUrl, videoUrl, thumbnailUrl, wilaya ->
                viewModel.createNewPost(
                    content = caption,
                    isBusiness = false,
                    valuation = "",
                    wilaya = wilaya,
                    postType = "GENERAL",
                    imageUrl = imageUrl,
                    videoUrl = videoUrl,
                    thumbnailUrl = thumbnailUrl
                )
            },
            onCreateReel = { caption, mediaUrl, thumbnailUrl, audioTitle ->
                viewModel.createReel(
                    caption = caption,
                    mediaUrl = mediaUrl,
                    audioTitle = audioTitle,
                    thumbnailUrl = thumbnailUrl
                )
                viewModel.selectedTab.value = 1
            },
            onOpenStoryStudio = {
                showCreateModal = false
                createModalInitialType = CreateContentType.SELECT
                showCreateStoryFromModal = true
            },
            onCreateStory = { mediaUrl, caption ->
                viewModel.postStory(caption = caption, mediaUrl = mediaUrl, isBusiness = false, ttlHours = 24)
            },
            onCreateVoicePost = { content, durationSec, prof, wilaya, audioUrl ->
                viewModel.createNewPost(
                    content = content,
                    isBusiness = false,
                    valuation = "",
                    wilaya = wilaya,
                    postType = "VOICE_POST",
                    isVoicePost = true,
                    voiceDurationSec = durationSec,
                    professionTag = prof,
                    audioUrl = audioUrl
                )
            }
        )
    }

    // Comments Sheet triggered from Reels Tab or Notification
    if (selectedReelPostIdForComments != null) {
        val targetPostId = selectedReelPostIdForComments!!
        val reelCommentsList = postComments[targetPostId].orEmpty().map { stored ->
            PostComment(
                id = stored.id,
                authorId = stored.authorId,
                authorName = stored.authorName,
                authorAvatar = stored.authorAvatar,
                content = stored.content,
                timeAgo = formatStoryTimeAgo(stored.timestamp),
                likesCount = stored.likesCount,
                isLiked = stored.isLiked,
                parentCommentId = stored.parentCommentId,
                replyToAuthorId = stored.replyToAuthorId,
                replyToAuthorName = stored.replyToAuthorName,
                createdAt = stored.timestamp
            )
        }
        PostCommentsModal(
            postId = targetPostId,
            comments = reelCommentsList,
            pagedComments = pagedPostComments,
            allUsers = allUsers,
            currentUserId = currentUser?.id ?: currentUserId,
            onAddComment = { text -> viewModel.addPostComment(targetPostId, text) },
            onAddReply = { parentId, replyToName, text ->
                viewModel.addPostComment(targetPostId, text, parentId, replyToName)
            },
            onToggleCommentLike = { commentId -> viewModel.toggleCommentLike(targetPostId, commentId) },
            onOpenUserProfile = { peer -> inspectedPeerProfile = peer },
            onDismiss = {
                selectedReelPostIdForComments = null
                viewModel.closeComments()
            }
        )
    }

    if (showCreateStoryFromModal) {
        CreateStoryDialog(
            defaultIsBusiness = activeProfileMode.isBusinessOrInvestor,
            onDismiss = { showCreateStoryFromModal = false },
            onPostStory = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId ->
                viewModel.postStory(
                    caption = caption,
                    mediaUrl = mediaUrl,
                    isBusiness = isBusiness,
                    ttlHours = ttlHours,
                    filterId = filterId,
                    musicTitle = musicTitle,
                    musicArtist = musicArtist,
                    musicUri = musicUri,
                    musicStartMs = musicStartMs,
                    showMusicSticker = showMusicSticker,
                    showMusicLyrics = showMusicLyrics,
                    musicLyrics = musicLyrics,
                    musicPosX = musicPosX,
                    musicPosY = musicPosY,
                    fontStyleId = fontStyleId
                )
                showCreateStoryFromModal = false
            },
            onPostStoryWithResult = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId, onResult ->
                viewModel.postStory(
                    caption = caption,
                    mediaUrl = mediaUrl,
                    isBusiness = isBusiness,
                    ttlHours = ttlHours,
                    filterId = filterId,
                    musicTitle = musicTitle,
                    musicArtist = musicArtist,
                    musicUri = musicUri,
                    musicStartMs = musicStartMs,
                    showMusicSticker = showMusicSticker,
                    showMusicLyrics = showMusicLyrics,
                    musicLyrics = musicLyrics,
                    musicPosX = musicPosX,
                    musicPosY = musicPosY,
                    fontStyleId = fontStyleId,
                    onResult = onResult
                )
            }
        )
    }

    // Pitch Voice Room Bottom Sheet
    activePitchRoomForSheet?.let { room ->
        PitchVoiceRoomBottomSheet(
            room = room,
            isMicMuted = isMicMuted,
            isHandRaised = isHandRaised,
            investmentInterestCount = investmentSignalsCount,
            isSpeakerphoneEnabled = isSpeakerphoneEnabled,
            activeSpeakingUids = activeSpeakingUids,
            speakerVolumes = speakerVolumes,
            onToggleMic = { viewModel.toggleMic() },
            onToggleHandRaise = { viewModel.toggleHandRaise() },
            onSignalInterest = { viewModel.signalInvestmentInterest() },
            onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
            onLeaveRoom = {
                viewModel.leaveVoiceRoom()
                activePitchRoomForSheet = null
            },
            onExpandFullScreen = {
                viewModel.joinVoiceRoom(room)
                activePitchRoomForSheet = null
            },
            onDismissRequest = { activePitchRoomForSheet = null }
        )
    }

    // Notifications Bottom Sheet (with Incoming Friend Requests)
    if (showNotificationsSheet) {
        NotificationsModal(
            notifications = notifications,
            allUsers = allUsers,
            incomingFriendRequests = incomingFriendRequests,
            onAcceptFriendRequest = { req -> viewModel.acceptFriendRequest(req) },
            onDeclineFriendRequest = { req -> viewModel.declineFriendRequest(req) },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onOpenPeerProfile = { peer ->
                showNotificationsSheet = false
                inspectedPeerProfile = peer
            },
            onOpenChatWithUser = { peer ->
                showNotificationsSheet = false
                viewModel.openEphemeralChat(peer)
            },
            onNotificationClick = { notif ->
                viewModel.markNotificationRead(notif.id)
                showNotificationsSheet = false
                when {
                    notif.relatedPostId.isNotBlank() -> {
                        selectedReelPostIdForComments = notif.relatedPostId
                        viewModel.openCommentsForPost(notif.relatedPostId)
                    }
                    notif.type == NotificationType.GROUP_ADDED && notif.relatedGroupId.isNotBlank() -> {
                        groups.firstOrNull { it.groupId == notif.relatedGroupId }?.let { targetGroup ->
                            viewModel.openGroup(targetGroup)
                        }
                    }
                    notif.type == NotificationType.PROFILE_VISIT && notif.relatedUserId.isNotBlank() -> {
                        val visitor = allUsers.firstOrNull { it.id == notif.relatedUserId } ?: UserProfileEntity(
                            id = notif.relatedUserId,
                            name = notif.title.ifBlank { "مستخدم LAIT PRO" },
                            avatarUrl = notif.senderAvatar
                        )
                        inspectedPeerProfile = visitor
                    }
                    notif.relatedUserId.isNotBlank() -> {
                        val sender = allUsers.firstOrNull { it.id == notif.relatedUserId } ?: UserProfileEntity(
                            id = notif.relatedUserId,
                            name = notif.title.ifBlank { "مستخدم LAIT PRO" },
                            avatarUrl = notif.senderAvatar
                        )
                        viewModel.openEphemeralChat(sender)
                    }
                }
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    // Peer Profile Bottom Sheet (inspect any user from Chat, Messages, Feed, Explore)
    inspectedPeerProfile?.let { peerToInspect ->
        val latestPeer = allUsers.firstOrNull { it.id == peerToInspect.id } ?: peerToInspect
        val meId = currentUser?.id ?: currentUserId
        LaunchedEffect(latestPeer.id, meId) {
            if (latestPeer.id.isNotBlank() && latestPeer.id != meId) {
                viewModel.recordProfileVisit(latestPeer)
            }
        }
        val peerPosts = remember(allPosts, latestPeer.id) {
            allPosts.filter { it.authorId == latestPeer.id }
        }
        val matchingSentReq = sentFriendRequests.firstOrNull { it.receiverId == latestPeer.id }
        val matchingIncomingReq = incomingFriendRequests.firstOrNull { it.senderId == latestPeer.id }
        PeerProfileSheet(
            peer = latestPeer,
            currentUserId = meId,
            peerPosts = peerPosts,
            isFollowing = followingUserIds.contains(latestPeer.id),
            isFriendRequested = matchingSentReq?.status == "PENDING",
            isFriendAccepted = matchingSentReq?.status == "ACCEPTED" || matchingIncomingReq?.status == "ACCEPTED",
            onToggleFollow = { viewModel.toggleFollowUser(latestPeer.id) },
            onSendOrCancelFriendRequest = { viewModel.toggleFriendRequest(latestPeer.id) },
            onOpenChat = { viewModel.openEphemeralChat(latestPeer) },
            onStartVideoCall = { viewModel.startVideoCall(latestPeer) },
            onReportUser = { reason ->
                viewModel.submitModerationReport(
                    targetType = "USER",
                    targetId = latestPeer.id,
                    targetAuthorId = latestPeer.id,
                    targetTitle = latestPeer.name,
                    reason = reason
                )
            },
            onBlockUser = { viewModel.blockUser(latestPeer.id) },
            onDismiss = { inspectedPeerProfile = null }
        )
    }

    if (showArchitectureBlueprint) {
        SystemArchitectureDialog(
            onDismiss = { showArchitectureBlueprint = false }
        )
    }

    if (showSettingsDialog) {
        SettingsAndSupportDialog(
            onDismiss = { showSettingsDialog = false },
            currentUser = currentUser,
            activeProfileMode = activeProfileMode,
            onSwitchProfileMode = { targetMode ->
                viewModel.switchProfileMode(targetMode)
                android.widget.Toast.makeText(
                    context,
                    if (targetMode.isBusinessOrInvestor) "تم التبديل إلى وضع الأعمال" else "تم التبديل إلى الوضع الشخصي",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            wholesaleProducts = wholesaleProducts,
            onContactSeller = { seller -> viewModel.openEphemeralChat(seller) },
            onRequestWholesaleActivation = { storeName, licenseNum, phone, wilaya, onDone ->
                viewModel.requestWholesaleActivation(storeName, licenseNum, phone, wilaya, onDone)
            },
            onPublishWholesaleProduct = { product, onDone ->
                viewModel.publishWholesaleProduct(product, onDone)
            },
            onDeleteWholesaleProduct = { productId ->
                viewModel.deleteWholesaleProduct(productId)
            },
            onToggleSaveProduct = { productId, currentSaved ->
                viewModel.toggleWholesaleProductSaved(productId, currentSaved)
            },
            onOpenKycVerification = { showKycVerification = true },
            voiceRooms = voiceRooms,
            onJoinPitchRoom = { room -> activePitchRoomForSheet = room },
            onOpenArchitectureBlueprint = { showArchitectureBlueprint = true },
            onSignOut = { viewModel.signOut(context) },
            onOpenStore = {
                storeInitialTabIndex = 0
                showStoreScreen = true
            },
            onOpenTransport = {
                storeInitialTabIndex = 3
                showStoreScreen = true
            },
            onOpenPremium = { showPremiumScreen = true },
            onOpenAdminModeration = { showAdminModerationScreen = true },
            isAdmin = isAdmin,
            transportAccounts = transportAccounts,
            myTransportAccount = myTransportAccount,
            myTransportRides = myTransportRides,
            openTransportRides = openTransportRides,
            onSaveTransportAccount = { account, onDone ->
                viewModel.saveTransportAccount(account, onDone)
            },
            onToggleDriverOnline = { online, onDone ->
                viewModel.toggleDriverOnline(online, onDone)
            },
            onRequestTransportRide = { ride, onDone ->
                viewModel.requestTransportRide(ride, onDone)
            },
            onAcceptTransportRide = { ride, onDone ->
                viewModel.acceptTransportRide(ride, onDone)
            },
            onUpdateTransportRideStatus = { ride, newStatus, onDone ->
                viewModel.updateTransportRideStatus(ride, newStatus, onDone)
            },
            onOpenRideRequest = {
                showRideRequestScreen = true
            },
            onOpenDriverDashboard = {
                showDriverDashboardScreen = true
            }
        )
    }

    if (showInboxAccountSwitcherSheet) {
        AccountSwitcherSheet(
            currentUser = currentUser,
            savedAccounts = savedAccounts,
            onSwitchOrAddAccount = { showInboxSignOutConfirm = true },
            onSignOut = { showInboxSignOutConfirm = true },
            onRemoveSavedAccount = { uid -> viewModel.removeSavedAccount(uid) },
            onDismiss = { showInboxAccountSwitcherSheet = false }
        )
    }

    if (showInboxSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showInboxSignOutConfirm = false },
            title = { Text("تأكيد تبديل الحساب", fontWeight = FontWeight.Black) },
            text = {
                Text(
                    text = "سيتم تسجيل خروجك من الجلسة الحالية لتتمكن من الدخول إلى حساب آخر مسجل على هذا الجهاز.",
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showInboxSignOutConfirm = false
                        viewModel.signOut(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("متابعة", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInboxSignOutConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

private enum class NotificationFilterTab(val tag: String, val label: String) {
    ALL("notif_filter_all", "الكل"),
    VISITORS("notif_filter_visitors", "زوار الملف"),
    ACTIVITY("notif_filter_activity", "التفاعلات"),
    MESSAGES("notif_filter_messages", "الرسائل")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsModal(
    notifications: List<AppNotification>,
    allUsers: List<UserProfileEntity> = emptyList(),
    incomingFriendRequests: List<FriendRequestItem> = emptyList(),
    onAcceptFriendRequest: (FriendRequestItem) -> Unit = {},
    onDeclineFriendRequest: (FriendRequestItem) -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    onOpenPeerProfile: (UserProfileEntity) -> Unit = {},
    onOpenChatWithUser: (UserProfileEntity) -> Unit = {},
    onNotificationClick: (AppNotification) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFilter by remember { mutableStateOf(NotificationFilterTab.ALL) }

    val visitorNotifs = remember(notifications) {
        notifications.filter { it.type == NotificationType.PROFILE_VISIT }
    }
    val uniqueVisitorCount = remember(visitorNotifs) {
        visitorNotifs.map { it.relatedUserId.ifBlank { it.title } }.distinct().size
    }
    val filteredNotifications = remember(notifications, selectedFilter) {
        when (selectedFilter) {
            NotificationFilterTab.ALL -> notifications
            NotificationFilterTab.VISITORS -> notifications.filter { it.type == NotificationType.PROFILE_VISIT }
            NotificationFilterTab.ACTIVITY -> notifications.filter {
                it.type == NotificationType.POST_LIKE ||
                    it.type == NotificationType.VOICE_COMMENT ||
                    it.type == NotificationType.MENTION ||
                    it.type == NotificationType.GROUP_ADDED
            }
            NotificationFilterTab.MESSAGES -> notifications.filter {
                it.type == NotificationType.NEW_MESSAGE || it.type == NotificationType.VIDEO_CALL
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.80f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag("notifications_modal")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "الإشعارات",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val unreadCount = notifications.count { !it.isRead } + incomingFriendRequests.size
                    if (unreadCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF0095F6).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$unreadCount جديد",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0095F6),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (notifications.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Text(
                                text = "تحديد الكل كمقروء",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0095F6)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(NotificationFilterTab.entries, key = { it.name }) { tab ->
                    val count = when (tab) {
                        NotificationFilterTab.ALL -> notifications.size
                        NotificationFilterTab.VISITORS -> visitorNotifs.size
                        NotificationFilterTab.ACTIVITY -> notifications.count {
                            it.type == NotificationType.POST_LIKE ||
                                it.type == NotificationType.VOICE_COMMENT ||
                                it.type == NotificationType.MENTION ||
                                it.type == NotificationType.GROUP_ADDED
                        }
                        NotificationFilterTab.MESSAGES -> notifications.count {
                            it.type == NotificationType.NEW_MESSAGE || it.type == NotificationType.VIDEO_CALL
                        }
                    }
                    val isSelected = selectedFilter == tab
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = tab },
                        label = {
                            Text(
                                text = if (count > 0 && tab != NotificationFilterTab.ALL) "${tab.label} ($count)" else tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = if (tab == NotificationFilterTab.VISITORS) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag(tab.tag)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("notifications_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp)
            ) {
                if (selectedFilter == NotificationFilterTab.VISITORS ||
                    (selectedFilter == NotificationFilterTab.ALL && visitorNotifs.isNotEmpty())
                ) {
                    item(key = "profile_visitors_summary") {
                        val latestVisitor = visitorNotifs.firstOrNull()
                        val latestVisitorName = latestVisitor?.let { firstVisit ->
                            allUsers.firstOrNull { it.id == firstVisit.relatedUserId }?.name
                                ?.takeIf { it.isNotBlank() }
                                ?: firstVisit.title
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF0EA5E9).copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFilter = NotificationFilterTab.VISITORS }
                                .testTag("profile_visitors_summary_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF0EA5E9),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Visibility,
                                            contentDescription = "زوار الملف الشخصي",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "زوار ملفك الشخصي • ${visitorNotifs.size} زيارة ($uniqueVisitorCount شخص)",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (!latestVisitorName.isNullOrBlank() && latestVisitor != null) {
                                            "آخر زيارة من: $latestVisitorName • ${latestVisitor.timeAgo}"
                                        } else {
                                            "سيظهر هنا كل من يفتح ويشاهد ملفك الشخصي"
                                        },
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedFilter == NotificationFilterTab.ALL && incomingFriendRequests.isNotEmpty()) {
                    item(key = "notif_friend_requests_header") {
                        Text(
                            text = "طلبات الصداقة (${incomingFriendRequests.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    items(incomingFriendRequests, key = { "freq_${it.id}" }) { req ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IndigoAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.senderName.ifBlank { "مستخدم LAIT PRO" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "أرسل لك طلب صداقة",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onAcceptFriendRequest(req) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("قبول", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onDeclineFriendRequest(req) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("رفض", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                val showRequestsInCurrentTab = selectedFilter == NotificationFilterTab.ALL && incomingFriendRequests.isNotEmpty()
                if (filteredNotifications.isEmpty() && !showRequestsInCurrentTab) {
                    item(key = "notifications_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 42.dp)
                                .testTag("notifications_empty_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedFilter == NotificationFilterTab.VISITORS) {
                                    Icons.Default.Visibility
                                } else {
                                    Icons.Outlined.Notifications
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = if (selectedFilter == NotificationFilterTab.VISITORS) {
                                    "لم يزر أحد ملفك الشخصي بعد"
                                } else {
                                    "لا توجد إشعارات حالياً"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (selectedFilter == NotificationFilterTab.VISITORS) {
                                    "عندما يزور أي مستخدم ملفك الشخصي سيظهر اسمه وتوقيت الزيارة هنا"
                                } else {
                                    "ستظهر هنا تنبيهات الرسائل الجديدة والتفاعلات"
                                },
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else {
                    items(filteredNotifications, key = { it.id }) { notif ->
                        val liveUser = allUsers.firstOrNull { it.id == notif.relatedUserId }
                        val resolvedVisitor = liveUser ?: UserProfileEntity(
                            id = notif.relatedUserId,
                            name = notif.title.ifBlank { "مستخدم LAIT PRO" },
                            avatarUrl = notif.senderAvatar
                        )
                        val displayName = liveUser?.name?.takeIf { it.isNotBlank() } ?: notif.title
                        val avatarUrl = liveUser?.avatarUrl?.takeIf { it.isNotBlank() } ?: notif.senderAvatar
                        val isVisitorNotif = notif.type == NotificationType.PROFILE_VISIT

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (notif.isRead) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                            } else {
                                Color(0xFF0095F6).copy(alpha = 0.09f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (notif.isRead) {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                } else {
                                    Color(0xFF0095F6).copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNotificationClick(notif) }
                                .testTag("notification_row_${notif.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val (badgeIcon, badgeColor) = when (notif.type) {
                                        NotificationType.POST_LIKE -> Icons.Default.Favorite to Color(0xFFE11D48)
                                        NotificationType.VOICE_COMMENT -> Icons.Default.ChatBubble to Color(0xFF0095F6)
                                        NotificationType.MENTION -> Icons.Default.AlternateEmail to Color(0xFF7C3AED)
                                        NotificationType.PROFILE_VISIT -> Icons.Default.Visibility to Color(0xFF0EA5E9)
                                        NotificationType.GROUP_ADDED -> Icons.Default.GroupAdd to Color(0xFF10B981)
                                        NotificationType.NEW_MESSAGE -> Icons.AutoMirrored.Filled.Send to Color(0xFF2563EB)
                                        else -> Icons.Default.Notifications to Color(0xFF64748B)
                                    }
                                    Box(modifier = Modifier.size(48.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF0095F6).copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val hasPhoto = avatarUrl.isNotBlank() &&
                                                (avatarUrl.startsWith("http") ||
                                                    avatarUrl.startsWith("file") ||
                                                    avatarUrl.startsWith("content") ||
                                                    avatarUrl.startsWith("data:"))
                                            if (hasPhoto) {
                                                AsyncImage(
                                                    model = avatarUrl,
                                                    contentDescription = displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = displayName,
                                                    tint = Color(0xFF0095F6),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = badgeColor,
                                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                                            modifier = Modifier
                                                .size(20.dp)
                                                .align(Alignment.BottomEnd)
                                                .testTag("notification_type_badge_${notif.id}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = badgeIcon,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Text(
                                                    text = displayName,
                                                    fontWeight = if (notif.isRead) FontWeight.Bold else FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (liveUser?.verificationStatus?.contains("VERIFIED") == true) {
                                                    Icon(
                                                        imageVector = Icons.Default.Verified,
                                                        contentDescription = "موثق",
                                                        tint = Color(0xFF0EA5E9),
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = notif.timeAgo,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                            )
                                        }
                                        if (isVisitorNotif && liveUser != null && (liveUser.handle.isNotBlank() || liveUser.wilaya.isNotBlank())) {
                                            Text(
                                                text = listOfNotNull(
                                                    liveUser.handle.takeIf { it.isNotBlank() }?.let { "@${it.trimStart('@')}" },
                                                    liveUser.wilaya.takeIf { it.isNotBlank() }
                                                ).joinToString(" • "),
                                                fontSize = 11.sp,
                                                color = Color(0xFF0EA5E9),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = notif.message,
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }

                                    if (!notif.isRead) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF0095F6))
                                        )
                                    }
                                }

                                if (isVisitorNotif && notif.relatedUserId.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onOpenPeerProfile(resolvedVisitor)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("visitor_profile_btn_${notif.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("عرض الملف", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                onOpenChatWithUser(resolvedVisitor)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("visitor_chat_btn_${notif.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("مراسلة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
