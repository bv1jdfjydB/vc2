package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.entities.KycSubmissionEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.FriendRequestItem
import com.example.data.model.FriendSuggestion
import com.example.data.model.PremiumTier
import com.example.data.model.ProfileMode
import com.example.ui.components.DualProfileSwitcherCard
import com.example.ui.components.DualProfileSwitcherHeader
import com.example.ui.components.FriendSuggestionsSection
import com.example.ui.components.Media3VideoPlayer
import com.example.ui.theme.*
import com.example.util.PostMediaHelper
import com.example.util.ProfileImageHelper
import kotlinx.coroutines.launch

enum class InstagramProfileTab {
    POSTS,
    REPOSTS,
    SAVED
}

@Composable
fun ProfileScreen(
    user: UserProfileEntity?,
    allPosts: List<SocialPostEntity> = emptyList(),
    savedPostIds: Set<String> = emptySet(),
    followingUserIds: Set<String> = emptySet(),
    followersUserIds: Set<String> = emptySet(),
    allUsers: List<UserProfileEntity> = emptyList(),
    savedAccounts: List<UserProfileEntity> = emptyList(),
    onToggleFollowUser: (String) -> Unit = {},
    onToggleSavePost: (String) -> Unit = {},
    onToggleLike: (postId: String, currentIsLiked: Boolean) -> Unit = { _, _ -> },
    onUpdateProfile: (UserProfileEntity) -> Unit = {},
    onUpdateAvatar: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    friendSuggestions: List<FriendSuggestion> = emptyList(),
    onAddFriend: (String) -> Unit = {},
    onDismissFriendSuggestion: (String) -> Unit = {},
    onToggleMode: () -> Unit = {},
    onOpenArchitectureBlueprint: () -> Unit = {},
    onOpenProfileSetup: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSetProfileMode: ((Boolean) -> Unit)? = null,
    latestKyc: KycSubmissionEntity? = null,
    onOpenKycVerification: () -> Unit = {},
    activeMode: ProfileMode = ProfileMode.SOCIAL,
    onSwitchProfileMode: (ProfileMode) -> Unit = {},
    incomingFriendRequests: List<FriendRequestItem> = emptyList(),
    sentFriendRequests: List<FriendRequestItem> = emptyList(),
    onAcceptFriendRequest: (FriendRequestItem) -> Unit = {},
    onDeclineFriendRequest: (FriendRequestItem) -> Unit = {},
    onCancelFriendRequest: (String) -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onRemoveSavedAccount: ((String) -> Unit)? = null,
    onQuickSwitchAccount: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val systemInDark = isSystemInDarkTheme()

    var selectedTab by remember { mutableStateOf(InstagramProfileTab.POSTS) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePhotoDialog by remember { mutableStateOf(false) }
    var showFriendSuggestions by remember { mutableStateOf(false) }
    var showFollowersModal by remember { mutableStateOf(false) }
    var showFollowingModal by remember { mutableStateOf(false) }
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }

    var isProcessingPhoto by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val currentUserId = user?.id.orEmpty()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessingPhoto = true
                val optimizedFileUri = ProfileImageHelper.saveAndOptimizeProfileImage(
                    context = context,
                    sourceUri = uri,
                    userId = currentUserId
                )
                isProcessingPhoto = false
                if (optimizedFileUri != null) {
                    onUpdateAvatar(optimizedFileUri)
                    Toast.makeText(context, "تم حفظ وتحديث الصورة الشخصية بنجاح", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر معالجة الصورة، يرجى المحاولة مجدداً", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isBusinessAccount = user?.accountType == "BUSINESS" || user?.accountType == "INVESTOR"

    // Posts categorized like Instagram
    val userOwnPosts = remember(allPosts, currentUserId) {
        allPosts.filter { it.authorId == currentUserId && it.postType != "REPOST" }
    }
    val repostPosts = remember(allPosts, currentUserId) {
        allPosts.filter { it.postType == "REPOST" || it.content.startsWith("إعادة نشر") }
    }
    val savedPosts = remember(allPosts, savedPostIds) {
        allPosts.filter { savedPostIds.contains(it.id) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // ==========================================
            // TOP BAR: Handle / Username & Settings
            // ==========================================
            item(key = "profile_top_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAccountSwitcherSheet = true }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 4.dp)
                            .testTag("profile_account_switcher_button")
                    ) {
                        Text(
                            text = user?.handle?.ifBlank { "@litpro_user" } ?: "@litpro_user",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "تبديل الحساب",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Quick theme toggle
                        IconButton(
                            onClick = { ThemeManager.toggleTheme(context, systemInDark) },
                            modifier = Modifier.size(48.dp).testTag("profile_theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                contentDescription = "Theme",
                                tint = if (isDark) AmberGold else EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Settings Icon
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(48.dp).testTag("profile_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "الإعدادات",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Sign Out Icon
                        IconButton(
                            onClick = { showSignOutConfirmDialog = true },
                            modifier = Modifier.size(48.dp).testTag("profile_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "تسجيل الخروج",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // ==========================================
            // INSTAGRAM-STYLE PROFILE HEADER
            // ==========================================
            item(key = "profile_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    // Row 1: Avatar on left (with camera overlay) + Stats on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Avatar with spring-animated mode ring (Personal vs Business)
                        val isBusinessHeaderMode = activeMode.isBusinessOrInvestor
                        val ringStartColor by animateColorAsState(
                            targetValue = if (isBusinessHeaderMode) AmberGold else Color(0xFFF58529),
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "profile_ring_start"
                        )
                        val ringMidColor by animateColorAsState(
                            targetValue = if (isBusinessHeaderMode) Color(0xFFF59E0B) else Color(0xFFDD2A7B),
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "profile_ring_mid"
                        )
                        val ringEndColor by animateColorAsState(
                            targetValue = if (isBusinessHeaderMode) EmeraldPrimary else Color(0xFF8134AF),
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "profile_ring_end"
                        )
                        Box(contentAlignment = Alignment.BottomEnd) {
                            val hasCustomPhoto = !user?.avatarUrl.isNullOrBlank() &&
                                    (user?.avatarUrl?.startsWith("http") == true ||
                                     user?.avatarUrl?.startsWith("content") == true ||
                                     user?.avatarUrl?.startsWith("file") == true ||
                                     user?.avatarUrl?.startsWith("data:") == true)

                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                ringStartColor,
                                                ringMidColor,
                                                ringEndColor
                                            )
                                        )
                                    )
                                    .padding(2.5.dp)
                                    .clickable { showChangePhotoDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDark) Color(0xFF1E1E1E) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (hasCustomPhoto) {
                                        AsyncImage(
                                            model = user?.avatarUrl,
                                            contentDescription = user?.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        // Silhouette person icon - exactly like Instagram & Facebook (NO initial letters)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(if (isDark) Color(0xFF262626) else Color(0xFFCBD5E1)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = "بدون صورة شخصية",
                                                tint = if (isDark) Color(0xFFE4E4E7) else Color.White,
                                                modifier = Modifier.size(48.dp)
                                            )
                                        }
                                    }
                                }

                                if (isProcessingPhoto) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }

                            // Camera button overlay
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .size(26.dp)
                                    .clickable { showChangePhotoDialog = true }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = "تغيير الصورة",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }

                        // Stats: Posts, Followers, Following (Instagram layout)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InstagramStatColumn(
                                count = "${userOwnPosts.size}",
                                label = "المنشورات",
                                onClick = { selectedTab = InstagramProfileTab.POSTS }
                            )
                            InstagramStatColumn(
                                count = "${followersUserIds.size}",
                                label = "المتابعون",
                                onClick = { showFollowersModal = true }
                            )
                            InstagramStatColumn(
                                count = "${followingUserIds.size}",
                                label = "يتابع",
                                onClick = { showFollowingModal = true }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Name
                    Text(
                        text = user?.name ?: "Karim Benali",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    // Bio
                    val bioText = user?.bio?.ifBlank { "مهتم بالتكنولوجيا ومشاركة التجارب والمشاريع في الجزائر" }
                        ?: "مهتم بالتكنولوجيا ومشاركة التجارب والمشاريع في الجزائر"
                    Text(
                        text = bioText,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                    )

                    // Location & Premium tier badges
                    val userTier = remember(user?.premiumTier) { PremiumTier.fromId(user?.premiumTier) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = user?.wilaya ?: "الجزائر (16)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (userTier == PremiumTier.FREE) IndigoAccent.copy(alpha = 0.12f) else AmberGold.copy(alpha = 0.22f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenPremium() }
                                .testTag("profile_premium_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "الباقة المميزة",
                                    tint = if (userTier == PremiumTier.FREE) IndigoAccent else Color(0xFFB45309),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (userTier == PremiumTier.FREE) "ترقية إلى Premium" else userTier.badgeLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (userTier == PremiumTier.FREE) IndigoAccent else Color(0xFFB45309)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Header Profile Mode Switcher + Spring Transition Identity Context
                    DualProfileSwitcherHeader(
                        activeMode = activeMode,
                        onSwitchMode = onSwitchProfileMode,
                        horizontalPadding = 0.dp,
                        modifier = Modifier.testTag("profile_header_mode_switcher")
                    )

                    AnimatedContent(
                        targetState = activeMode.isBusinessOrInvestor,
                        transitionSpec = {
                            val direction = if (targetState) 1 else -1
                            (slideInHorizontally(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) { width -> direction * (width / 5) } + fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { width -> -direction * (width / 5) } + fadeOut(tween(140))) using
                                SizeTransform(clip = false)
                        },
                        label = "profile_header_mode_transition"
                    ) { businessActive ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (businessActive) AmberGold.copy(alpha = 0.12f) else IndigoAccent.copy(alpha = 0.10f),
                            border = BorderStroke(
                                1.dp,
                                if (businessActive) AmberGold.copy(alpha = 0.35f) else IndigoAccent.copy(alpha = 0.30f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .testTag("profile_header_mode_summary")
                        ) {
                            Text(
                                text = if (businessActive) {
                                    "وضع الأعمال نشط • عرض المشاريع، الصفقات وسوق الجملة"
                                } else {
                                    "الوضع الشخصي نشط • عرض المنشورات الاجتماعية واليوميات"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Instagram-Style Action Buttons: [تعديل الملف الشخصي] [مشاركة الملف] [اقتراحات]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showEditProfileDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تعديل الملف الشخصي", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                val handle = user?.handle?.ifBlank { "@karim_algiers" } ?: "@karim_algiers"
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Profile Link", "https://litpro.app/$handle")
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "تم نسخ رابط ملفك الشخصي بنجاح", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("share_profile_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("مشاركة الملف", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedIconButton(
                            onClick = { showFriendSuggestions = !showFriendSuggestions },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (showFriendSuggestions) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                                contentDescription = "اقتراحات الأصدقاء",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Incoming & Sent Friend Requests Section
            if (incomingFriendRequests.isNotEmpty() || sentFriendRequests.any { it.status == "PENDING" }) {
                item(key = "friend_requests_section") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("friend_requests_section")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (incomingFriendRequests.isNotEmpty()) {
                                Text(
                                    text = "طلبات الصداقة الواردة (${incomingFriendRequests.size})",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                incomingFriendRequests.forEach { req ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = req.senderName.ifBlank { "مستخدم litpro" },
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (req.senderHandle.isNotBlank()) {
                                                Text(
                                                    text = req.senderHandle,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = { onAcceptFriendRequest(req) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .testTag("accept_friend_request_${req.id}")
                                        ) {
                                            Text("قبول", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { onDeclineFriendRequest(req) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .testTag("decline_friend_request_${req.id}")
                                        ) {
                                            Text("رفض", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            val pendingSent = sentFriendRequests.filter { it.status == "PENDING" }
                            if (pendingSent.isNotEmpty()) {
                                Text(
                                    text = "طلبات صداقة مرسلة (${pendingSent.size})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                pendingSent.forEach { req ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = req.receiverName.ifBlank { "مستخدم litpro" },
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        TextButton(onClick = { onCancelFriendRequest(req.id) }) {
                                            Text("إلغاء الطلب", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Friend Suggestions Section (Expandable / Toggled)
            if (showFriendSuggestions && friendSuggestions.isNotEmpty()) {
                item(key = "friend_suggestions_tray") {
                    FriendSuggestionsSection(
                        suggestions = friendSuggestions,
                        onAddFriend = onAddFriend,
                        onDismissSuggestion = onDismissFriendSuggestion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    )
                }
            }

            // ==========================================
            // INSTAGRAM-STYLE TABS: منشورات | ريبوست | المحفوظات
            // ==========================================
            item(key = "instagram_tabs") {
                TabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Tab(
                        selected = selectedTab == InstagramProfileTab.POSTS,
                        onClick = { selectedTab = InstagramProfileTab.POSTS },
                        icon = { Icon(Icons.Default.GridOn, contentDescription = "منشورات", modifier = Modifier.size(20.dp)) },
                        text = { Text("المنشورات (${userOwnPosts.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == InstagramProfileTab.REPOSTS,
                        onClick = { selectedTab = InstagramProfileTab.REPOSTS },
                        icon = { Icon(Icons.Default.Repeat, contentDescription = "ريبوست", modifier = Modifier.size(20.dp)) },
                        text = { Text("ريبوست (${repostPosts.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == InstagramProfileTab.SAVED,
                        onClick = { selectedTab = InstagramProfileTab.SAVED },
                        icon = { Icon(Icons.Default.BookmarkBorder, contentDescription = "المحفوظات", modifier = Modifier.size(20.dp)) },
                        text = { Text("المحفوظات (${savedPosts.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            // ==========================================
            // TAB CONTENT
            // ==========================================
            when (selectedTab) {
                InstagramProfileTab.POSTS -> {
                    if (userOwnPosts.isEmpty()) {
                        item(key = "empty_user_posts") {
                            EmptyProfileSectionView(
                                icon = Icons.Outlined.PhotoCamera,
                                title = "لا توجد منشورات بعد",
                                subtitle = "عندما تقوم بنشر منشورات جديدة ستظهر هنا في ملفك الشخصي."
                            )
                        }
                    } else {
                        items(userOwnPosts, key = { it.id }) { post ->
                            InstagramPostItemCard(
                                post = post,
                                isSaved = savedPostIds.contains(post.id),
                                onToggleLike = { onToggleLike(post.id, post.isLiked) },
                                onToggleSave = { onToggleSavePost(post.id) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                InstagramProfileTab.REPOSTS -> {
                    if (repostPosts.isEmpty()) {
                        item(key = "empty_reposts") {
                            EmptyProfileSectionView(
                                icon = Icons.Outlined.Repeat,
                                title = "لا توجد منشورات معاد نشرها",
                                subtitle = "يمكنك إعادة نشر الريلز والمنشورات المميزة من الخلاصة لتظهر في هذا القسم."
                            )
                        }
                    } else {
                        items(repostPosts, key = { it.id }) { post ->
                            InstagramPostItemCard(
                                post = post,
                                isSaved = savedPostIds.contains(post.id),
                                onToggleLike = { onToggleLike(post.id, post.isLiked) },
                                onToggleSave = { onToggleSavePost(post.id) },
                                isRepost = true,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                InstagramProfileTab.SAVED -> {
                    if (savedPosts.isEmpty()) {
                        item(key = "empty_saved") {
                            EmptyProfileSectionView(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "لم تقم بحفظ أي منشور بعد",
                                subtitle = "اضغط على أيقونة الحفظ في أي منشور لحفظه والرجوع إليه هنا في أي وقت."
                            )
                        }
                    } else {
                        items(savedPosts, key = { it.id }) { post ->
                            InstagramPostItemCard(
                                post = post,
                                isSaved = true,
                                onToggleLike = { onToggleLike(post.id, post.isLiked) },
                                onToggleSave = { onToggleSavePost(post.id) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // ==========================================
    // INSTAGRAM-STYLE EDIT PROFILE DIALOG
    // ==========================================
    if (showEditProfileDialog) {
        EditProfileModal(
            currentUser = user,
            onDismiss = { showEditProfileDialog = false },
            onSave = { updated ->
                onUpdateProfile(updated)
                showEditProfileDialog = false
                Toast.makeText(context, "تم حفظ وتحديث بيانات الملف الشخصي بنجاح", Toast.LENGTH_SHORT).show()
            },
            onChangePhoto = {
                showEditProfileDialog = false
                showChangePhotoDialog = true
            }
        )
    }

    // ==========================================
    // CHANGE PHOTO DIALOG
    // ==========================================
    if (showChangePhotoDialog) {
        ChangePhotoModal(
            currentAvatar = user?.avatarUrl,
            onDismiss = { showChangePhotoDialog = false },
            onPickFromGallery = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                showChangePhotoDialog = false
            },
            onSaveUrl = { url ->
                onUpdateAvatar(url)
                showChangePhotoDialog = false
                Toast.makeText(context, "تم تحديث الصورة الشخصية", Toast.LENGTH_SHORT).show()
            },
            onRemovePhoto = {
                onUpdateAvatar("")
                showChangePhotoDialog = false
                Toast.makeText(context, "تمت إزالة الصورة الشخصية", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ==========================================
    // FOLLOWERS MODAL (المتابعون)
    // ==========================================
    if (showFollowersModal) {
        FollowersListModal(
            followersUserIds = followersUserIds,
            allUsers = allUsers,
            followingUserIds = followingUserIds,
            onToggleFollow = onToggleFollowUser,
            onDismiss = { showFollowersModal = false }
        )
    }

    // ==========================================
    // FOLLOWING MODAL (يتابع)
    // ==========================================
    if (showFollowingModal) {
        FollowingListModal(
            followingUserIds = followingUserIds,
            allUsers = allUsers,
            onUnfollow = onToggleFollowUser,
            onDismiss = { showFollowingModal = false }
        )
    }

    if (showAccountSwitcherSheet) {
        AccountSwitcherSheet(
            currentUser = user,
            savedAccounts = savedAccounts,
            onSwitchOrAddAccount = {
                if (onQuickSwitchAccount != null) onQuickSwitchAccount() else showSignOutConfirmDialog = true
            },
            onSignOut = { showSignOutConfirmDialog = true },
            onRemoveSavedAccount = onRemoveSavedAccount,
            onDismiss = { showAccountSwitcherSheet = false }
        )
    }

    if (showSignOutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmDialog = false },
            title = {
                Text(
                    text = "تسجيل الخروج أو تبديل الحساب",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = "هل تريد تسجيل الخروج من هذا الحساب أو التبديل إلى حساب آخر؟ يمكنك العودة في أي وقت.",
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirmDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_profile_sign_out_button")
                ) {
                    Text("تسجيل الخروج", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirmDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

// -------------------------------------------------------------
// INSTAGRAM STAT COLUMN
// -------------------------------------------------------------
@Composable
private fun InstagramStatColumn(
    count: String,
    label: String,
    onClick: () -> Unit = {}
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = count,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
    }
}

// -------------------------------------------------------------
// FOLLOWERS LIST MODAL
// -------------------------------------------------------------
@Composable
private fun FollowersListModal(
    followersUserIds: Set<String>,
    allUsers: List<UserProfileEntity>,
    followingUserIds: Set<String>,
    onToggleFollow: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val followersUsers = remember(followersUserIds, allUsers) {
        allUsers.filter { followersUserIds.contains(it.id) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المتابعون (${followersUserIds.size})",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                    modifier = Modifier.padding(vertical = 10.dp)
                )

                if (followersUserIds.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "لا يوجد متابعون حالياً (0)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "عندما يتابعك مستخدمون آخرون ستظهر حساباتهم في هذه القائمة.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(followersUsers, key = { it.id }) { u ->
                            val isFollowingBack = followingUserIds.contains(u.id)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = u.name.take(1).uppercase(),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = u.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = u.handle,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onToggleFollow(u.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(
                                        text = if (isFollowingBack) "مُتابَع" else "رد المتابعة",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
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

// -------------------------------------------------------------
// FOLLOWING LIST MODAL
// -------------------------------------------------------------
@Composable
private fun FollowingListModal(
    followingUserIds: Set<String>,
    allUsers: List<UserProfileEntity>,
    onUnfollow: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val followedUsers = remember(followingUserIds, allUsers) {
        allUsers.filter { followingUserIds.contains(it.id) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "قائمة من تتابعهم (${followingUserIds.size})",
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                    modifier = Modifier.padding(vertical = 10.dp)
                )

                if (followingUserIds.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "أنت لا تتابع أحداً بعد (0)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "تصفح الحرفيين، الشركات، وأصحاب المشاريع واضغط 'متابعة' لمتابعة تحديثاتهم.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(followedUsers, key = { it.id }) { u ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = u.name.take(1).uppercase(),
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = u.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = u.handle,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onUnfollow(u.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("إلغاء المتابعة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// INSTAGRAM POST CARD (Posts / Reposts / Saved)
// -------------------------------------------------------------
@Composable
private fun InstagramPostItemCard(
    post: SocialPostEntity,
    isSaved: Boolean,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    isRepost: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val cardBg = if (isDark) Color(0xFF1E1E22) else Color.White
    val primaryTextColor = MaterialTheme.colorScheme.onSurface
    val mutedTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, if (isDark) Color(0xFF3F3F46) else Color(0xFFE5E7EB)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (isRepost) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = "ريبوست",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "تمت إعادة النشر",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                }
            }

            // Author Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = post.authorName.take(1).uppercase(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = primaryTextColor
                            )
                        }
                    }

                    Column {
                        Text(
                            text = post.authorName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = primaryTextColor
                        )
                        Text(
                            text = "${post.authorHandle} • ${post.wilaya}",
                            fontSize = 11.sp,
                            color = mutedTextColor
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = primaryTextColor.copy(alpha = 0.08f)
                ) {
                    Text(
                        text = post.professionTag.ifBlank { "عام" },
                        fontSize = 10.sp,
                        color = primaryTextColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Post Content Text
            Text(
                text = post.content,
                fontSize = 13.sp,
                color = primaryTextColor,
                lineHeight = 19.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp)
            )

            // Post Media (Photo or Video with Thumbnail & Playback)
            val hasVideo = post.videoUrl.isNotBlank() ||
                PostMediaHelper.isVideoSource(post.imageUrl, post.videoUrl, post.postType)
            val playableVideoUrl = post.videoUrl.ifBlank { if (hasVideo) post.imageUrl else "" }
            val baseThumb = post.thumbnailUrl.ifBlank { if (!hasVideo) post.imageUrl else "" }
            var extractedThumb by remember(playableVideoUrl) { mutableStateOf("") }
            LaunchedEffect(playableVideoUrl, baseThumb) {
                if (hasVideo && playableVideoUrl.isNotBlank()) {
                    if (playableVideoUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                        PostMediaHelper.resolvePlayableVideoUri(context, playableVideoUrl)
                    }
                    if (baseThumb.isBlank()) {
                        extractedThumb = PostMediaHelper.extractVideoThumbnailDataUri(context, playableVideoUrl)
                    }
                }
            }
            val displayMedia = baseThumb.ifBlank { extractedThumb.ifBlank { post.imageUrl } }
            var isPlayingVideo by remember(post.id) { mutableStateOf(false) }

            if (displayMedia.isNotBlank() || playableVideoUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlayingVideo && playableVideoUrl.isNotBlank()) {
                        var resolvedVideoUri by remember(playableVideoUrl) { mutableStateOf("") }
                        var isResolvingVideo by remember(playableVideoUrl) { mutableStateOf(true) }
                        LaunchedEffect(playableVideoUrl) {
                            isResolvingVideo = true
                            resolvedVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, playableVideoUrl)
                            isResolvingVideo = false
                            if (resolvedVideoUri.isBlank()) isPlayingVideo = false
                        }
                        if (isResolvingVideo) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        } else if (resolvedVideoUri.isNotBlank()) {
                            Media3VideoPlayer(
                                videoUri = resolvedVideoUri,
                                isPlaying = true,
                                useController = true,
                                cropToFill = false,
                                onPlaybackError = { isPlayingVideo = false },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        SubcomposeAsyncImage(
                            model = displayMedia,
                            contentDescription = post.content.take(30),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (hasVideo && playableVideoUrl.isNotBlank()) {
                                        Modifier.clickable { isPlayingVideo = true }
                                    } else {
                                        Modifier
                                    }
                                ),
                            loading = {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                                }
                            },
                            error = {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (hasVideo) Icons.Default.Videocam else Icons.Outlined.Image,
                                        contentDescription = null,
                                        tint = mutedTextColor,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        )
                        if (hasVideo && playableVideoUrl.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .size(46.dp)
                                    .clickable { isPlayingVideo = true }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "تشغيل", tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Actions: Like, Comment, Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Like button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onToggleLike() }
                    ) {
                        Icon(
                            imageVector = if (post.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "إعجاب",
                            tint = if (post.isLiked) Color(0xFFFF2D55) else primaryTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${post.likesCount}",
                            fontSize = 12.sp,
                            color = primaryTextColor
                        )
                    }

                    // Comments button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "تعليقات",
                            tint = primaryTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${post.commentsCount}",
                            fontSize = 12.sp,
                            color = primaryTextColor
                        )
                    }
                }

                // Bookmark / Save button
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "حفظ",
                        tint = if (isSaved) Color(0xFF0095F6) else primaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    currentUser: UserProfileEntity?,
    savedAccounts: List<UserProfileEntity>,
    onSwitchOrAddAccount: () -> Unit,
    onSignOut: () -> Unit,
    onRemoveSavedAccount: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accountsToShow = remember(currentUser, savedAccounts) {
        val list = mutableListOf<UserProfileEntity>()
        if (currentUser != null) list.add(currentUser)
        savedAccounts.forEach { acc ->
            if (list.none { it.id == acc.id }) list.add(acc)
        }
        list
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("account_switcher_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الحسابات وتبديل الجلسة",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            accountsToShow.forEach { acc ->
                val isCurrent = acc.id == currentUser?.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            if (!isCurrent) onSwitchOrAddAccount()
                        }
                        .testTag("account_switcher_item_${acc.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val hasPhoto = acc.avatarUrl.isNotBlank() &&
                            (acc.avatarUrl.startsWith("http") ||
                                acc.avatarUrl.startsWith("content") ||
                                acc.avatarUrl.startsWith("file") ||
                                acc.avatarUrl.startsWith("data:"))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasPhoto) {
                                AsyncImage(
                                    model = acc.avatarUrl,
                                    contentDescription = acc.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = acc.name,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.name.ifBlank { "مستخدم litpro" },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = acc.handle.ifBlank { acc.email },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "الحساب النشط",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "تبديل",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (onRemoveSavedAccount != null) {
                                    IconButton(
                                        onClick = { onRemoveSavedAccount(acc.id) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("account_switcher_remove_${acc.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "إزالة الحساب من هذا الجهاز",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSwitchOrAddAccount()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("switch_account_action_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("إضافة حساب أو تسجيل الدخول بحساب آخر", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Button(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("account_switcher_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("تسجيل الخروج", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

// -------------------------------------------------------------
// EMPTY SECTION VIEW
// -------------------------------------------------------------
@Composable
private fun EmptyProfileSectionView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )
    }
}

// -------------------------------------------------------------
// INSTAGRAM-STYLE EDIT PROFILE MODAL
// -------------------------------------------------------------
@Composable
private fun EditProfileModal(
    currentUser: UserProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (UserProfileEntity) -> Unit,
    onChangePhoto: () -> Unit
) {
    var name by remember { mutableStateOf(currentUser?.name ?: "") }
    var handle by remember { mutableStateOf(currentUser?.handle ?: "@litpro_user") }
    var bio by remember { mutableStateOf(currentUser?.bio ?: "") }
    var wilaya by remember { mutableStateOf(currentUser?.wilaya ?: "الجزائر (16)") }
    var isBusiness by remember {
        mutableStateOf(currentUser?.accountType == "BUSINESS" || currentUser?.accountType == "INVESTOR")
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("إلغاء", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = "تعديل الملف الشخصي",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            val base = currentUser ?: return@Button
                            val cleanHandle = if (handle.trim().startsWith("@")) handle.trim() else "@${handle.trim()}"
                            val updated = base.copy(
                                name = name.trim().ifBlank { base.name.ifBlank { "مستخدم litpro" } },
                                handle = cleanHandle,
                                bio = bio.trim(),
                                wilaya = wilaya,
                                accountType = if (isBusiness) "BUSINESS" else "STANDARD"
                            )
                            onSave(updated)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("حفظ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                // Avatar and Change Photo trigger
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(68.dp)
                    ) {
                        val hasCustomPhoto = !currentUser?.avatarUrl.isNullOrBlank() &&
                                (currentUser?.avatarUrl?.startsWith("http") == true || 
                                 currentUser?.avatarUrl?.startsWith("content") == true || 
                                 currentUser?.avatarUrl?.startsWith("file") == true ||
                                 currentUser?.avatarUrl?.startsWith("data:") == true)
                        if (hasCustomPhoto) {
                            AsyncImage(
                                model = currentUser?.avatarUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val isDarkMode = LocalIsDarkTheme.current
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (isDarkMode) Color(0xFF262626) else Color(0xFFCBD5E1)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (isDarkMode) Color(0xFFE4E4E7) else Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }

                    TextButton(onClick = onChangePhoto) {
                        Text("تغيير صورة الملف الشخصي", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Name field
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("الاسم الكامل") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Handle field
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("اسم المستخدم (المعرف)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Bio field
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("السيرة الذاتية (Bio)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Account Type Switch: Business Badge setting
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("حساب أعمال (شارة الأعمال)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = "تظهر شارة 'أعمال' في ملفك الشخصي ومنشوراتك",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isBusiness,
                            onCheckedChange = { isBusiness = it }
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// CHANGE PHOTO MODAL
// -------------------------------------------------------------
@Composable
private fun ChangePhotoModal(
    currentAvatar: String?,
    onDismiss: () -> Unit,
    onPickFromGallery: () -> Unit,
    onSaveUrl: (String) -> Unit,
    onRemovePhoto: () -> Unit
) {
    var isUrlMode by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isUrlMode) "إدخال رابط الصورة" else "تعديل الصورة الشخصية",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isUrlMode) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = { Text("https://example.com/photo.jpg") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "اختر صورة من هاتفك أو أدخل رابط صورة، أو يمكنك إزالة الصورة ليكون الحساب بدون صورة.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )

                    FilledTonalButton(
                        onClick = onPickFromGallery,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختيار صورة من المعرض")
                    }

                    OutlinedButton(
                        onClick = { isUrlMode = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إدخال رابط صورة")
                    }

                    if (!currentAvatar.isNullOrBlank()) {
                        TextButton(
                            onClick = onRemovePhoto,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إزالة الصورة (بدون صورة)", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isUrlMode) {
                Button(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            onSaveUrl(urlInput.trim())
                        }
                    }
                ) {
                    Text("حفظ")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
