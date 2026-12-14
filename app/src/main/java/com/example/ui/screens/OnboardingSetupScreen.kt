package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.theme.EmeraldPrimary
import com.example.util.ProfileImageHelper
import kotlinx.coroutines.launch

enum class OnboardingStep {
    AVATAR,
    NAME,
    BIO_AND_WILAYA,
    CONTACTS_FRIENDS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingSetupScreen(
    currentUser: UserProfileEntity,
    allUsersWithPhone: List<UserProfileEntity>,
    onCompleteProfile: (name: String, handle: String, bio: String, wilaya: String, avatarUrl: String) -> Unit,
    onSendFriendRequest: (userId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var currentStep by remember { mutableStateOf(OnboardingStep.AVATAR) }

    var avatarUrl by remember { mutableStateOf(currentUser.avatarUrl) }
    var isOptimizingPhoto by remember { mutableStateOf(false) }

    var firstName by remember { mutableStateOf(currentUser.name.substringBefore(" ").ifBlank { "" }) }
    var lastName by remember { mutableStateOf(currentUser.name.substringAfter(" ", "").ifBlank { "" }) }
    var userHandle by remember {
        mutableStateOf(
            if (currentUser.handle.isNotBlank()) currentUser.handle
            else "@user_${System.currentTimeMillis().toString().takeLast(4)}"
        )
    }

    var bioText by remember { mutableStateOf(currentUser.bio) }
    var selectedWilaya by remember { mutableStateOf(currentUser.wilaya.ifBlank { "الجزائر (16)" }) }

    val sentFriendRequests = remember { mutableStateListOf<String>() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isOptimizingPhoto = true
                val fileUri = ProfileImageHelper.saveAndOptimizeProfileImage(
                    context = context,
                    sourceUri = uri,
                    userId = currentUser.id
                )
                isOptimizingPhoto = false
                if (fileUri != null) {
                    avatarUrl = fileUri
                    Toast.makeText(context, "تم حفظ الصورة بنجاح", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر معالجة الصورة", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun finishSetup() {
        val fullName = listOf(firstName.trim(), lastName.trim()).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { currentUser.name.ifBlank { "مستخدم litpro" } }
        val cleanHandle = if (userHandle.startsWith("@")) userHandle.trim() else "@${userHandle.trim()}"

        onCompleteProfile(
            fullName,
            cleanHandle,
            bioText.trim(),
            selectedWilaya,
            avatarUrl
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.litpro_app_icon),
                            contentDescription = "litpro",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Column {
                            Text(
                                text = "litpro • إعداد حسابك",
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "الخطوة ${currentStep.ordinal + 1} من 4",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val horizontalPad = if (maxWidth < 360.dp) 14.dp else 20.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 480.dp)
                    .padding(horizontal = horizontalPad, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Progress Bar (4 Segments)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(4) { index ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (index <= currentStep.ordinal) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                        )
                    }
                }

                // Dynamic Step Content (scrollable for small screens & keyboard)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    when (currentStep) {
                        OnboardingStep.AVATAR -> {
                            AvatarStepView(
                                avatarUrl = avatarUrl,
                                isOptimizing = isOptimizingPhoto,
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemovePhoto = { avatarUrl = "" }
                            )
                        }

                        OnboardingStep.NAME -> {
                            NameStepView(
                                firstName = firstName,
                                lastName = lastName,
                                handle = userHandle,
                                onFirstNameChange = {
                                    firstName = it
                                    if (userHandle.startsWith("@user_") && it.isNotBlank()) {
                                        userHandle = "@${it.trim().lowercase()}_${lastName.trim().lowercase()}".replace(" ", "_")
                                    }
                                },
                                onLastNameChange = {
                                    lastName = it
                                    if (userHandle.startsWith("@user_") && it.isNotBlank()) {
                                        userHandle = "@${firstName.trim().lowercase()}_${it.trim().lowercase()}".replace(" ", "_")
                                    }
                                },
                                onHandleChange = { userHandle = it }
                            )
                        }

                        OnboardingStep.BIO_AND_WILAYA -> {
                            BioStepView(
                                bio = bioText,
                                wilaya = selectedWilaya,
                                onBioChange = { bioText = it },
                                onWilayaChange = { selectedWilaya = it }
                            )
                        }

                        OnboardingStep.CONTACTS_FRIENDS -> {
                            ContactsFriendsStepView(
                                users = allUsersWithPhone.filter { it.id != currentUser.id },
                                sentRequests = sentFriendRequests,
                                onSendRequest = { id ->
                                    sentFriendRequests.add(id)
                                    onSendFriendRequest(id)
                                    Toast.makeText(context, "تم إرسال طلب الصداقة بنجاح", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }

                // Bottom Action Buttons: Next & Skip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            when (currentStep) {
                                OnboardingStep.AVATAR -> currentStep = OnboardingStep.NAME
                                OnboardingStep.NAME -> {
                                    if (firstName.isBlank() && lastName.isBlank()) {
                                        Toast.makeText(context, "يرجى كتابة الاسم واللقب للمتابعة", Toast.LENGTH_SHORT).show()
                                    } else {
                                        currentStep = OnboardingStep.BIO_AND_WILAYA
                                    }
                                }
                                OnboardingStep.BIO_AND_WILAYA -> currentStep = OnboardingStep.CONTACTS_FRIENDS
                                OnboardingStep.CONTACTS_FRIENDS -> finishSetup()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("onboarding_continue_button"),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = if (currentStep == OnboardingStep.CONTACTS_FRIENDS) "ابدأ الآن في litpro" else "متابعة",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    if (currentStep == OnboardingStep.AVATAR || currentStep == OnboardingStep.BIO_AND_WILAYA || currentStep == OnboardingStep.CONTACTS_FRIENDS) {
                        TextButton(
                            onClick = {
                                when (currentStep) {
                                    OnboardingStep.AVATAR -> currentStep = OnboardingStep.NAME
                                    OnboardingStep.BIO_AND_WILAYA -> currentStep = OnboardingStep.CONTACTS_FRIENDS
                                    OnboardingStep.CONTACTS_FRIENDS -> finishSetup()
                                    else -> {}
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_skip_button")
                        ) {
                            Text(
                                text = "تخطي هذه الخطوة",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarStepView(
    avatarUrl: String,
    isOptimizing: Boolean,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = "أضف صورتك الشخصية",
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "اختر صورة لملفك الشخصي على litpro، أو تخطّ هذه الخطوة حالياً.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Box(contentAlignment = Alignment.BottomEnd) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .size(124.dp)
                    .clickable { onPickPhoto() }
            ) {
                if (avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = "الصورة الشخصية",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "بدون صورة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }

                if (isOptimizing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(38.dp)
                    .clickable { onPickPhoto() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "اختيار صورة",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        FilledTonalButton(
            onClick = onPickPhoto,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("اختيار صورة من المعرض", fontWeight = FontWeight.Bold)
        }

        if (avatarUrl.isNotBlank()) {
            TextButton(
                onClick = onRemovePhoto,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إزالة الصورة", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun NameStepView(
    firstName: String,
    lastName: String,
    handle: String,
    onFirstNameChange: (String) -> Unit,
    onLastNameChange: (String) -> Unit,
    onHandleChange: (String) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = "الاسم واللقب",
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "اكتب اسمك واسم المستخدم ليتمكن أصدقاؤك من العثور عليك في litpro.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedTextField(
            value = firstName,
            onValueChange = onFirstNameChange,
            label = { Text("الاسم الأول") },
            placeholder = { Text("مثال: أمين") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = lastName,
            onValueChange = onLastNameChange,
            label = { Text("اللقب") },
            placeholder = { Text("مثال: بن علي") },
            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = handle,
            onValueChange = onHandleChange,
            label = { Text("اسم المستخدم") },
            leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
    }
}

@Composable
private fun BioStepView(
    bio: String,
    wilaya: String,
    onBioChange: (String) -> Unit,
    onWilayaChange: (String) -> Unit
) {
    val presetSuggestions = listOf(
        "تصوير ويوميات 📸",
        "سفر واكتشاف ✈️",
        "موسيقى وفن 🎵",
        "رياضة ولياقة ⚽",
        "تقنية وإبداع 💡"
    )

    val popularWilayas = listOf(
        "الجزائر (16)", "وهران (31)", "قسنطينة (25)", "سطيف (19)", "باتنة (05)",
        "تلمسان (13)", "عنابة (23)", "البليدة (09)", "بجاية (06)", "تيزي وزو (15)"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = "نبذة عنك والولاية",
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "أضف نبذة قصيرة واهتماماتك في ملفك الشخصي (اختياري).",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = bio,
            onValueChange = onBioChange,
            label = { Text("السيرة الذاتية (Bio)") },
            placeholder = { Text("اكتب نبذة قصيرة عنك...") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(presetSuggestions) { suggestion ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.clickable {
                        onBioChange(if (bio.isBlank()) suggestion else "$bio • $suggestion")
                    }
                ) {
                    Text(
                        text = suggestion,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "الولاية:",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(popularWilayas) { w ->
                val isSelected = wilaya == w
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.clickable { onWilayaChange(w) }
                ) {
                    Text(
                        text = w,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsFriendsStepView(
    users: List<UserProfileEntity>,
    sentRequests: List<String>,
    onSendRequest: (userId: String) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = "أشخاص قد تعرفهم",
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "تابع أصدقاءك على litpro لمشاهدة قصصهم ومنشوراتهم.",
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (users.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "سيتم اقتراح الأصدقاء المسجلين تلقائياً فور انضمامهم.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                users.take(6).forEach { user ->
                    val isSent = sentRequests.contains(user.id)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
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
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    val hasPhoto = !user.avatarUrl.isNullOrBlank() &&
                                        (user.avatarUrl.startsWith("http") || user.avatarUrl.startsWith("file") || user.avatarUrl.startsWith("content") || user.avatarUrl.startsWith("data:"))
                                    if (hasPhoto) {
                                        AsyncImage(
                                            model = user.avatarUrl,
                                            contentDescription = user.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = user.handle.ifBlank { user.wilaya },
                                        fontSize = 11.5.sp,
                                        color = EmeraldPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Button(
                                onClick = { if (!isSent) onSendRequest(user.id) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSent) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Text(
                                    text = if (isSent) "تمت المتابعة" else "متابعة",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSent) EmeraldPrimary else MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
