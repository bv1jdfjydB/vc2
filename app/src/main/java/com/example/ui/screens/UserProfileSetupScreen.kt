package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import com.example.util.ProfileImageHelper
import kotlinx.coroutines.launch
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.components.KycBadgeSize
import com.example.ui.components.KycStatusBadge
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class AccountTypeChoice {
    STANDARD,
    BUSINESS_INVESTOR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileSetupScreen(
    currentProfile: UserProfileEntity?,
    onSaveProfile: (UserProfileEntity) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Pre-set avatar choices for fast selection
    val presetAvatars = listOf(
        "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=400&q=80",
        "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=400&q=80",
        "https://images.unsplash.com/photo-1573496359142-b8d87734a5a2?auto=format&fit=crop&w=400&q=80",
        "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=400&q=80",
        "https://images.unsplash.com/photo-1580489944761-15a19d654956?auto=format&fit=crop&w=400&q=80"
    )

    var selectedAccountType by remember {
        mutableStateOf(
            if (currentProfile?.accountType == "BUSINESS" || currentProfile?.accountType == "INVESTOR") {
                AccountTypeChoice.BUSINESS_INVESTOR
            } else {
                AccountTypeChoice.STANDARD
            }
        )
    }

    var selectedAvatarUrl by remember {
        mutableStateOf(
            currentProfile?.avatarUrl ?: ""
        )
    }

    var fullName by remember { mutableStateOf(currentProfile?.name ?: "") }
    var userHandle by remember { mutableStateOf(currentProfile?.handle ?: "") }
    var companyName by remember { mutableStateOf(currentProfile?.companyName ?: "") }
    var wilayaLocation by remember { mutableStateOf(currentProfile?.wilaya ?: "Algiers (16)") }
    var bioText by remember { mutableStateOf(currentProfile?.bio ?: "") }
    var customAvatarInput by remember { mutableStateOf("") }
    var showCustomUrlField by remember { mutableStateOf(false) }
    var isOptimizingPhoto by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val currentUserId = currentProfile?.id?.takeIf { it.isNotBlank() }
        ?: Firebase.auth.currentUser?.uid.orEmpty()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isOptimizingPhoto = true
                val optimizedFileUri = ProfileImageHelper.saveAndOptimizeProfileImage(
                    context = context,
                    sourceUri = uri,
                    userId = currentUserId
                )
                isOptimizingPhoto = false
                if (optimizedFileUri != null) {
                    selectedAvatarUrl = optimizedFileUri
                    Toast.makeText(context, "تم حفظ الصورة الشخصية بنجاح", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر معالجة الصورة", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isDark = LocalIsDarkTheme.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Profile & Account Setup",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Description
            Text(
                text = "Customize Your Presence",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Select your account type and add a profile picture to get started on the network.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
            )

            // --- SECTION 1: ACCOUNT TYPE SELECTION ---
            Text(
                text = "Select Account Type",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Option 1: Standard User
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedAccountType = AccountTypeChoice.STANDARD }
                        .testTag("account_type_standard"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedAccountType == AccountTypeChoice.STANDARD) {
                            IndigoAccent.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                    ),
                    border = if (selectedAccountType == AccountTypeChoice.STANDARD) {
                        BorderStroke(2.dp, IndigoAccent)
                    } else null
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (selectedAccountType == AccountTypeChoice.STANDARD) IndigoAccent else Color.Gray.copy(alpha = 0.2f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = if (selectedAccountType == AccountTypeChoice.STANDARD) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Standard User",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Individual Founder, Developer or Member",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                // Option 2: Business / Investor
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedAccountType = AccountTypeChoice.BUSINESS_INVESTOR }
                        .testTag("account_type_business"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) {
                            EmeraldPrimary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                    ),
                    border = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) {
                        BorderStroke(2.dp, EmeraldPrimary)
                    } else null
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) EmeraldPrimary else Color.Gray.copy(alpha = 0.2f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.BusinessCenter,
                                    contentDescription = null,
                                    tint = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Business / Investor",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Verified Startup, VC, or Angel Investor",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // KYC Accreditation Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "حالة توثيق الهوية (KYC)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                KycStatusBadge(
                    status = currentProfile?.verificationStatus,
                    isBusiness = selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR,
                    size = KycBadgeSize.NORMAL
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- SECTION 2: PROFILE PICTURE SELECTION ---
            Text(
                text = "Profile Picture",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )

            // Current Selected Avatar Display
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) EmeraldPrimary else IndigoAccent,
                    modifier = Modifier
                        .size(96.dp)
                        .border(
                            3.dp,
                            if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) EmeraldPrimary else IndigoAccent,
                            CircleShape
                        )
                ) {
                    val hasPhoto = selectedAvatarUrl.isNotBlank() &&
                            (selectedAvatarUrl.startsWith("http") || selectedAvatarUrl.startsWith("file") || selectedAvatarUrl.startsWith("content") || selectedAvatarUrl.startsWith("data:"))
                    if (hasPhoto) {
                        AsyncImage(
                            model = selectedAvatarUrl,
                            contentDescription = "Profile Picture Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF262626)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Profile Picture Preview",
                                tint = Color.White,
                                modifier = Modifier.size(54.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = AmberGold,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("اختيار صورة من الهاتف", fontSize = 13.sp)
                }

                if (selectedAvatarUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { selectedAvatarUrl = "" },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إزالة الصورة", fontSize = 13.sp)
                    }
                }
            }

            Text(
                text = "Choose an avatar accent color or enter a photo URL",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Preset Avatar Accent Colors Row
            val avatarColors = listOf(
                IndigoAccent,
                EmeraldPrimary,
                AmberGold,
                Color(0xFF8B5CF6), // Purple
                Color(0xFFEC4899), // Pink
                Color(0xFF06B6D4)  // Cyan
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                items(avatarColors) { color ->
                    val isSelected = color == if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) EmeraldPrimary else IndigoAccent
                    Surface(
                        shape = CircleShape,
                        color = color,
                        modifier = Modifier
                            .size(52.dp)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable {
                                selectedAvatarUrl = "color_${color.value}"
                                showCustomUrlField = false
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (fullName.isNotBlank()) fullName.take(1).uppercase() else "A",
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            TextButton(
                onClick = { showCustomUrlField = !showCustomUrlField },
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Link,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = IndigoAccent
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showCustomUrlField) "Hide Image URL Input" else "Use Custom Image URL",
                    fontSize = 12.sp,
                    color = IndigoAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            AnimatedVisibility(visible = showCustomUrlField) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customAvatarInput,
                        onValueChange = { customAvatarInput = it },
                        label = { Text("Custom Photo URL") },
                        placeholder = { Text("https://example.com/photo.jpg") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_avatar_url_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            if (customAvatarInput.isNotBlank()) {
                                selectedAvatarUrl = customAvatarInput.trim()
                                Toast.makeText(context, "Avatar URL updated", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Apply")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- SECTION 3: PERSONAL & BUSINESS DETAILS ---
            Text(
                text = "Personal Details",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            )

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_fullname_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = userHandle,
                onValueChange = { userHandle = it },
                label = { Text("Username / Handle (@handle)") },
                leadingIcon = { Icon(Icons.Outlined.AlternateEmail, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_handle_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) {
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Company / Organization Name") },
                    leadingIcon = { Icon(Icons.Outlined.Business, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_company_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = wilayaLocation,
                onValueChange = { wilayaLocation = it },
                label = { Text("Wilaya / Region") },
                leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_wilaya_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = bioText,
                onValueChange = { bioText = it },
                label = { Text("Bio / Headline") },
                placeholder = { Text("Brief introduction about your business or focus...") },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .testTag("setup_bio_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Submit Button
            Button(
                onClick = {
                    if (fullName.isBlank()) {
                        Toast.makeText(context, "Please enter your full name", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val uid = currentProfile?.id?.takeIf { it.isNotBlank() }
                        ?: Firebase.auth.currentUser?.uid.orEmpty()
                    if (uid.isBlank()) return@Button
                    val updatedAccountType = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) "BUSINESS" else "STANDARD"
                    val updatedProfile = (currentProfile ?: UserProfileEntity(id = uid)).copy(
                        id = uid,
                        name = fullName.trim(),
                        firstName = fullName.trim().substringBefore(" "),
                        lastName = fullName.trim().substringAfter(" ", ""),
                        handle = if (userHandle.startsWith("@")) userHandle.trim() else "@${userHandle.trim()}",
                        accountType = updatedAccountType,
                        verificationStatus = currentProfile?.verificationStatus ?: "UNVERIFIED",
                        wilaya = wilayaLocation.trim(),
                        companyName = companyName.trim(),
                        bio = bioText.trim(),
                        portfolioValuation = currentProfile?.portfolioValuation ?: "",
                        avatarUrl = selectedAvatarUrl,
                        isProfileCompleted = true
                    )

                    onSaveProfile(updatedProfile)
                    Toast.makeText(context, "Profile setup complete!", Toast.LENGTH_SHORT).show()
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_setup_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedAccountType == AccountTypeChoice.BUSINESS_INVESTOR) EmeraldPrimary else IndigoAccent
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Save & Complete Profile",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}
