package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entities.UserProfileEntity
import com.example.data.repository.AuthState
import com.example.data.repository.AuthValidationUtils
import com.example.data.repository.RegistrationDraft
import com.example.ui.components.POPULAR_COUNTRY_PREFIXES
import com.example.ui.components.PhoneInputFieldWithCountryCode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.viewmodel.EmailVerificationUiState
import com.example.ui.viewmodel.PasswordResetUiState

enum class AuthPanelMode {
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD,
    VERIFY_EMAIL
}

private val LitproBluePrimary = Color(0xFF0064E0)
private val LitproBlueAccent = Color(0xFF0095F6)

@Composable
fun AuthScreen(
    authState: AuthState,
    passwordResetState: PasswordResetUiState = PasswordResetUiState.Idle,
    savedAccounts: List<UserProfileEntity> = emptyList(),
    savedRegistrationDraft: RegistrationDraft? = null,
    onSaveRegistrationDraft: (RegistrationDraft) -> Unit = {},
    onPasswordSignIn: (identifier: String, password: String) -> Unit = { _, _ -> },
    onRegisterWithEmail: (
        fullName: String,
        handle: String,
        email: String,
        phone: String,
        password: String,
        wilaya: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onGoogleSignIn: () -> Unit,
    onRegisterWithGoogle: (fullName: String, handle: String, phone: String, wilaya: String) -> Unit = { _, _, _, _ -> },
    onSendPasswordReset: (email: String) -> Unit = {},
    onVerifyPasswordResetCode: (codeOrLink: String) -> Unit = {},
    onConfirmPasswordReset: (codeOrLink: String, newPassword: String) -> Unit = { _, _ -> },
    onResetPasswordState: () -> Unit = {},
    onAttemptAutoSignIn: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onToggleTheme: () -> Unit,
    isEmailVerificationRequired: Boolean = false,
    verificationEmail: String = "",
    verificationPurpose: String = "REGISTER",
    emailVerificationState: EmailVerificationUiState = EmailVerificationUiState.Idle,
    onSendEmailVerificationCode: () -> Unit = {},
    onVerifyEmailCode: (String) -> Unit = {},
    onCheckEmailVerified: () -> Unit = {},
    onCancelEmailVerification: () -> Unit = {},
    savedAccountProviders: Map<String, String> = emptyMap(),
    onRemoveSavedAccount: ((String) -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val isLoading = authState is AuthState.Loading
    val errorMessage = (authState as? AuthState.Error)?.message
    val scrollState = rememberScrollState()
    val keyboardController = LocalSoftwareKeyboardController.current

    var panelMode by remember { mutableStateOf(AuthPanelMode.LOGIN) }

    // Login state
    var loginIdentifier by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var loginPasswordVisible by remember { mutableStateOf(false) }
    var loginValidationError by remember { mutableStateOf<String?>(null) }

    // Register state (restored from saved draft)
    var fullName by remember { mutableStateOf(savedRegistrationDraft?.fullName.orEmpty()) }
    var handle by remember { mutableStateOf(savedRegistrationDraft?.handle.orEmpty()) }
    var registerEmail by remember { mutableStateOf("") }
    var registerPassword by remember { mutableStateOf("") }
    var registerPasswordVisible by remember { mutableStateOf(false) }
    val initialDraftPhone = remember { savedRegistrationDraft?.phone.orEmpty() }
    val initialMatchedPrefix = remember {
        POPULAR_COUNTRY_PREFIXES.firstOrNull { initialDraftPhone.startsWith(it.code) }
            ?: POPULAR_COUNTRY_PREFIXES.first()
    }
    var selectedPrefix by remember { mutableStateOf(initialMatchedPrefix) }
    var phoneNumber by remember {
        mutableStateOf(
            if (initialDraftPhone.startsWith(initialMatchedPrefix.code)) {
                initialDraftPhone.removePrefix(initialMatchedPrefix.code)
            } else {
                initialDraftPhone
            }
        )
    }
    var wilaya by remember {
        mutableStateOf(savedRegistrationDraft?.wilaya?.ifBlank { "الجزائر (16)" } ?: "الجزائر (16)")
    }
    var registerValidationError by remember { mutableStateOf<String?>(null) }

    // Forgot Password state
    var resetEmail by remember { mutableStateOf("") }
    var resetCodeInput by remember { mutableStateOf("") }
    var newResetPassword by remember { mutableStateOf("") }
    var confirmResetPassword by remember { mutableStateOf("") }
    var newResetPasswordVisible by remember { mutableStateOf(false) }
    var resetValidationError by remember { mutableStateOf<String?>(null) }
    var resendCooldownSeconds by remember { mutableIntStateOf(0) }

    // Email Verification state
    var verifyEmailCodeInput by remember { mutableStateOf("") }
    var verifyEmailValidationError by remember { mutableStateOf<String?>(null) }
    var verifyResendCooldownSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(isEmailVerificationRequired) {
        if (isEmailVerificationRequired) {
            panelMode = AuthPanelMode.VERIFY_EMAIL
            verifyEmailCodeInput = ""
            verifyEmailValidationError = null
        } else if (panelMode == AuthPanelMode.VERIFY_EMAIL) {
            panelMode = AuthPanelMode.LOGIN
            verifyEmailCodeInput = ""
            verifyEmailValidationError = null
            verifyResendCooldownSeconds = 0
        }
    }

    LaunchedEffect(emailVerificationState, panelMode) {
        when (emailVerificationState) {
            is EmailVerificationUiState.Sent -> verifyResendCooldownSeconds = 60
            is EmailVerificationUiState.Error,
            is EmailVerificationUiState.Idle -> {
                if (emailVerificationState is EmailVerificationUiState.Error) {
                    verifyResendCooldownSeconds = 0
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(verifyResendCooldownSeconds) {
        if (verifyResendCooldownSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            verifyResendCooldownSeconds -= 1
        }
    }

    LaunchedEffect(fullName, handle, phoneNumber, selectedPrefix, wilaya) {
        if (fullName.isNotBlank() || handle.isNotBlank() || phoneNumber.isNotBlank()) {
            val fullPhone = if (phoneNumber.isBlank()) "" else "${selectedPrefix.code}${phoneNumber.filter { it.isDigit() }}"
            onSaveRegistrationDraft(
                RegistrationDraft(
                    fullName = fullName,
                    handle = handle,
                    phone = fullPhone,
                    wilaya = wilaya
                )
            )
        }
    }

    LaunchedEffect(passwordResetState) {
        if (passwordResetState is PasswordResetUiState.Sent) {
            resendCooldownSeconds = 60
            while (resendCooldownSeconds > 0) {
                kotlinx.coroutines.delay(1000L)
                resendCooldownSeconds -= 1
            }
        } else if (passwordResetState is PasswordResetUiState.Idle) {
            resendCooldownSeconds = 0
        }
    }

    LaunchedEffect(Unit) {
        onAttemptAutoSignIn()
    }

    BackHandler(enabled = panelMode != AuthPanelMode.LOGIN) {
        if (panelMode == AuthPanelMode.VERIFY_EMAIL) {
            verifyEmailCodeInput = ""
            verifyEmailValidationError = null
            onCancelEmailVerification()
        } else {
            panelMode = AuthPanelMode.LOGIN
            loginValidationError = null
            registerValidationError = null
            resetValidationError = null
            onResetPasswordState()
        }
    }

    val screenBg = if (isDark) Color(0xFF15171A) else Color(0xFFFFFFFF)
    val fieldBg = if (isDark) Color(0xFF1E2126) else Color(0xFFF8FAFC)
    val fieldBorder = if (isDark) Color(0xFF343840) else Color(0xFFCBD5E1)
    val textPrimary = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textSecondary = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
    val secondaryBtnBg = if (isDark) Color(0xFF23262C) else Color(0xFFF1F5F9)
    val secondaryBtnBorder = if (isDark) Color(0xFF363A42) else Color(0xFFE2E8F0)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fieldBg,
        unfocusedContainerColor = fieldBg,
        focusedBorderColor = LitproBlueAccent,
        unfocusedBorderColor = fieldBorder,
        focusedTextColor = textPrimary,
        unfocusedTextColor = textPrimary,
        focusedPlaceholderColor = textSecondary,
        unfocusedPlaceholderColor = textSecondary,
        focusedLabelColor = LitproBlueAccent,
        unfocusedLabelColor = textSecondary,
        cursorColor = LitproBlueAccent
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            color = screenBg,
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                val availableHeight = maxHeight
                val availableWidth = maxWidth
                val isCompactHeight = availableHeight < 640.dp
                val horizontalPad = if (availableWidth < 360.dp) 16.dp else 22.dp

                val verticalPad = if (isCompactHeight) 6.dp else 12.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = horizontalPad, vertical = verticalPad),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .heightIn(min = availableHeight - (verticalPad * 2)),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        val backButtonBlock: @Composable () -> Unit = {
                            if (panelMode != AuthPanelMode.LOGIN) {
                                IconButton(
                                    onClick = {
                                        if (panelMode == AuthPanelMode.VERIFY_EMAIL) {
                                            verifyEmailCodeInput = ""
                                            verifyEmailValidationError = null
                                            onCancelEmailVerification()
                                        } else {
                                            panelMode = AuthPanelMode.LOGIN
                                            loginValidationError = null
                                            registerValidationError = null
                                            resetValidationError = null
                                            onDismissError()
                                            onResetPasswordState()
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("auth_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "العودة",
                                        tint = textPrimary
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.size(48.dp))
                            }
                        }

                        val themeToggleBlock: @Composable () -> Unit = {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("auth_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                    contentDescription = "تبديل المظهر",
                                    tint = if (isDark) AmberGold else textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Prominent litpro Royal Crown Logo & Wordmark
                        if (isCompactHeight) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                backButtonBlock()
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White,
                                        border = BorderStroke(
                                            width = 1.5.dp,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF00C6FF),
                                                    Color(0xFF0072FF),
                                                    Color(0xFF1D4ED8)
                                                )
                                            )
                                        ),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .testTag("auth_litpro_logo")
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.litpro_app_icon),
                                            contentDescription = "LAIT PRO",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(11.dp))
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "LAIT PRO",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp,
                                        color = textPrimary,
                                        modifier = Modifier.testTag("auth_litpro_title")
                                    )
                                }
                                themeToggleBlock()
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                backButtonBlock()
                                themeToggleBlock()
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = Color.White,
                                    border = BorderStroke(
                                        width = 1.5.dp,
                                        brush = Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF00C6FF),
                                                Color(0xFF0072FF),
                                                Color(0xFF1D4ED8)
                                            )
                                        )
                                    ),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .testTag("auth_litpro_logo")
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.litpro_app_icon),
                                        contentDescription = "LAIT PRO",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(20.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "LAIT PRO",
                                    fontSize = 25.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.6.sp,
                                    color = textPrimary,
                                    modifier = Modifier.testTag("auth_litpro_title")
                                )
                            }
                        }

                        // Error Banner (Repository / Server Errors)
                        AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .testTag("auth_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = "خطأ في تسجيل الدخول",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onDismissError) {
                                        Text("إغلاق", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = panelMode,
                            label = "auth_mode_content",
                            modifier = Modifier.fillMaxWidth()
                        ) { mode ->
                            when (mode) {
                                AuthPanelMode.LOGIN -> {
                                    val submitLogin = {
                                        keyboardController?.hide()
                                        onDismissError()
                                        when {
                                            loginIdentifier.isBlank() -> {
                                                loginValidationError = "أدخل رقم الهاتف أو اسم المستخدم أو البريد الإلكتروني"
                                            }
                                            loginPassword.isBlank() -> {
                                                loginValidationError = "أدخل كلمة السر للمتابعة"
                                            }
                                            else -> {
                                                loginValidationError = null
                                                onPasswordSignIn(loginIdentifier.trim(), loginPassword)
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
                                    ) {
                                        if (!isCompactHeight) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }

                                        Text(
                                            text = "تسجيل الدخول إلى LAIT PRO",
                                            fontSize = if (availableWidth < 360.dp) 19.sp else 21.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textPrimary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 4.dp)
                                        )

                                        OutlinedTextField(
                                            value = loginIdentifier,
                                            onValueChange = {
                                                loginIdentifier = it
                                                loginValidationError = null
                                            },
                                            placeholder = {
                                                Text(
                                                    text = "رقم الهاتف المحمول أو اسم المستخدم أو البريد الإلكتروني",
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            singleLine = true,
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Email,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("login_identifier_input")
                                        )

                                        OutlinedTextField(
                                            value = loginPassword,
                                            onValueChange = {
                                                loginPassword = it
                                                loginValidationError = null
                                            },
                                            placeholder = {
                                                Text(
                                                    text = "كلمة السر",
                                                    fontSize = 14.sp
                                                )
                                            },
                                            singleLine = true,
                                            visualTransformation = if (loginPasswordVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { loginPasswordVisible = !loginPasswordVisible },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (loginPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (loginPasswordVisible) "إخفاء كلمة السر" else "إظهار كلمة السر",
                                                        tint = textSecondary
                                                    )
                                                }
                                            },
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = { submitLogin() }
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("login_password_input")
                                        )

                                        AnimatedVisibility(visible = !loginValidationError.isNullOrBlank()) {
                                            Text(
                                                text = loginValidationError.orEmpty(),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp)
                                                    .testTag("login_validation_error")
                                            )
                                        }

                                        Button(
                                            onClick = submitLogin,
                                            enabled = !isLoading,
                                            shape = RoundedCornerShape(26.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = LitproBluePrimary,
                                                contentColor = Color.White,
                                                disabledContainerColor = LitproBluePrimary.copy(alpha = 0.6f),
                                                disabledContentColor = Color.White.copy(alpha = 0.8f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("login_submit_button")
                                        ) {
                                            if (isLoading) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    color = Color.White,
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "جاري تسجيل الدخول...",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else {
                                                Text(
                                                    text = "تسجيل الدخول",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    panelMode = AuthPanelMode.FORGOT_PASSWORD
                                                    loginValidationError = null
                                                    resetValidationError = null
                                                    onDismissError()
                                                    onResetPasswordState()
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("link_to_forgot")
                                            ) {
                                                Text(
                                                    text = "هل نسيت كلمة السر؟",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = textPrimary
                                                )
                                            }
                                        }
                                    }
                                }

                                AuthPanelMode.REGISTER -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "إنشاء حساب في LAIT PRO",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textPrimary
                                        )

                                        OutlinedTextField(
                                            value = fullName,
                                            onValueChange = {
                                                fullName = it
                                                registerValidationError = null
                                            },
                                            placeholder = { Text("الاسم الكامل *", fontSize = 13.5.sp) },
                                            singleLine = true,
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_name_input")
                                        )

                                        OutlinedTextField(
                                            value = handle,
                                            onValueChange = { input ->
                                                handle = input.replace(" ", "").lowercase()
                                                registerValidationError = null
                                            },
                                            placeholder = { Text("اسم المستخدم (@username)", fontSize = 13.5.sp) },
                                            singleLine = true,
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_handle_input")
                                        )

                                        OutlinedTextField(
                                            value = registerEmail,
                                            onValueChange = {
                                                registerEmail = it
                                                registerValidationError = null
                                            },
                                            placeholder = { Text("البريد الإلكتروني *", fontSize = 13.5.sp) },
                                            singleLine = true,
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Email,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_email_input")
                                        )

                                        PhoneInputFieldWithCountryCode(
                                            phoneNumber = phoneNumber,
                                            onPhoneNumberChange = {
                                                phoneNumber = it
                                                registerValidationError = null
                                            },
                                            selectedPrefix = selectedPrefix,
                                            onPrefixChange = { selectedPrefix = it },
                                            label = "رقم الهاتف",
                                            isRequired = false
                                        )

                                        OutlinedTextField(
                                            value = registerPassword,
                                            onValueChange = {
                                                registerPassword = it
                                                registerValidationError = null
                                            },
                                            placeholder = { Text("كلمة السر (6 أحرف فأكثر) *", fontSize = 13.5.sp) },
                                            singleLine = true,
                                            visualTransformation = if (registerPasswordVisible) {
                                                VisualTransformation.None
                                            } else {
                                                PasswordVisualTransformation()
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { registerPasswordVisible = !registerPasswordVisible },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (registerPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = "إظهار أو إخفاء كلمة السر",
                                                        tint = textSecondary
                                                    )
                                                }
                                            },
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Next
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_password_input")
                                        )

                                        OutlinedTextField(
                                            value = wilaya,
                                            onValueChange = {
                                                wilaya = it
                                                registerValidationError = null
                                            },
                                            placeholder = { Text("المدينة / الولاية", fontSize = 13.5.sp) },
                                            singleLine = true,
                                            colors = fieldColors,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("register_wilaya_input")
                                        )

                                        AnimatedVisibility(visible = !registerValidationError.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("register_validation_error")
                                            ) {
                                                Text(
                                                    text = registerValidationError.orEmpty(),
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                keyboardController?.hide()
                                                val cleanName = fullName.trim()
                                                val cleanEmail = registerEmail.trim()
                                                if (cleanName.length < 2) {
                                                    registerValidationError = "يرجى إدخال الاسم الكامل (حرفان على الأقل)"
                                                    return@Button
                                                }
                                                val emailCheck = AuthValidationUtils.validateRequiredEmail(cleanEmail)
                                                if (!emailCheck.isValid) {
                                                    registerValidationError = emailCheck.errorMessage
                                                    return@Button
                                                }
                                                if (registerPassword.length < 6) {
                                                    registerValidationError = "يجب أن تتكون كلمة السر من 6 أحرف على الأقل"
                                                    return@Button
                                                }
                                                val cleanHandle = handle.trim().let { raw ->
                                                    if (raw.isBlank()) ""
                                                    else if (raw.startsWith("@")) raw else "@$raw"
                                                }
                                                val fullPhone = if (phoneNumber.isBlank()) "" else {
                                                    "${selectedPrefix.code}${phoneNumber.filter { it.isDigit() }}"
                                                }
                                                registerValidationError = null
                                                onRegisterWithEmail(
                                                    cleanName,
                                                    cleanHandle,
                                                    cleanEmail,
                                                    fullPhone,
                                                    registerPassword,
                                                    wilaya.trim().ifBlank { "الجزائر (16)" }
                                                )
                                            },
                                            enabled = !isLoading,
                                            shape = RoundedCornerShape(26.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = LitproBluePrimary,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("register_email_submit_button")
                                        ) {
                                            Text(
                                                text = if (isLoading) "جاري إنشاء الحساب..." else "إنشاء الحساب",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val cleanName = fullName.trim()
                                                if (cleanName.length < 2) {
                                                    registerValidationError = "يرجى إدخال الاسم الكامل للمتابعة"
                                                    return@OutlinedButton
                                                }
                                                if (phoneNumber.isNotBlank()) {
                                                    val phoneResult = AuthValidationUtils.validatePhoneNumber(phoneNumber)
                                                    if (!phoneResult.isValid) {
                                                        registerValidationError = phoneResult.errorMessage
                                                        return@OutlinedButton
                                                    }
                                                }
                                                val cleanHandle = handle.trim().let { raw ->
                                                    if (raw.isBlank()) ""
                                                    else if (raw.startsWith("@")) raw else "@$raw"
                                                }
                                                val fullPhone = if (phoneNumber.isBlank()) "" else {
                                                    "${selectedPrefix.code}${phoneNumber.filter { it.isDigit() }}"
                                                }
                                                registerValidationError = null
                                                onRegisterWithGoogle(
                                                    cleanName,
                                                    cleanHandle,
                                                    fullPhone,
                                                    wilaya.trim().ifBlank { "الجزائر (16)" }
                                                )
                                            },
                                            enabled = !isLoading,
                                            shape = RoundedCornerShape(26.dp),
                                            border = BorderStroke(1.dp, secondaryBtnBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = secondaryBtnBg,
                                                contentColor = textPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("signup_submit_button")
                                        ) {
                                            GoogleBadgeIcon()
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "المتابعة بحساب Google",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                panelMode = AuthPanelMode.LOGIN
                                                registerValidationError = null
                                                onDismissError()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("link_register_to_login")
                                        ) {
                                            Text(
                                                text = "لديك حساب بالفعل؟ تسجيل الدخول",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LitproBlueAccent
                                            )
                                        }
                                    }
                                }

                                AuthPanelMode.FORGOT_PASSWORD -> {
                                    val submitResetRequest = {
                                        keyboardController?.hide()
                                        val clean = resetEmail.trim()
                                        val emailValidation = AuthValidationUtils.validateRequiredEmail(clean)
                                        if (!emailValidation.isValid) {
                                            resetValidationError = emailValidation.errorMessage
                                        } else {
                                            resetValidationError = null
                                            onSendPasswordReset(clean)
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "استعادة كلمة السر",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textPrimary
                                        )
                                        Text(
                                            text = "أدخل بريدك الإلكتروني لإرسال رمز تحقق مكون من 6 أرقام لتعيين كلمة سر جديدة بأمان داخل التطبيق.",
                                            fontSize = 12.5.sp,
                                            color = textSecondary,
                                            lineHeight = 18.sp
                                        )

                                        when (passwordResetState) {
                                            is PasswordResetUiState.ResetCompleted -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = EmeraldPrimary.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_completed_banner")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.CheckCircle,
                                                                contentDescription = "تم التغيير",
                                                                tint = EmeraldPrimary
                                                            )
                                                            Text(
                                                                text = "تم تغيير كلمة السر بنجاح! يمكنك الآن تسجيل الدخول بكلمة السر الجديدة.",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = textPrimary
                                                            )
                                                        }
                                                        Button(
                                                            onClick = {
                                                                panelMode = AuthPanelMode.LOGIN
                                                                resetValidationError = null
                                                                resetCodeInput = ""
                                                                newResetPassword = ""
                                                                confirmResetPassword = ""
                                                                onResetPasswordState()
                                                            },
                                                            shape = RoundedCornerShape(24.dp),
                                                            colors = ButtonDefaults.buttonColors(
                                                                containerColor = LitproBluePrimary,
                                                                contentColor = Color.White
                                                            ),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(48.dp)
                                                                .testTag("reset_done_login_button")
                                                        ) {
                                                            Text("تسجيل الدخول الآن", fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }

                                            is PasswordResetUiState.CodeVerified -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = EmeraldPrimary.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_code_verified_banner")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = "تم التحقق",
                                                            tint = EmeraldPrimary
                                                        )
                                                        Text(
                                                            text = "تم التحقق من الحساب: ${passwordResetState.email}. أدخل كلمة السر الجديدة.",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = textPrimary
                                                        )
                                                    }
                                                }

                                                OutlinedTextField(
                                                    value = newResetPassword,
                                                    onValueChange = {
                                                        newResetPassword = it
                                                        resetValidationError = null
                                                    },
                                                    placeholder = { Text("كلمة السر الجديدة (6 أحرف على الأقل)", fontSize = 13.5.sp) },
                                                    visualTransformation = if (newResetPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                                    trailingIcon = {
                                                        IconButton(
                                                            onClick = { newResetPasswordVisible = !newResetPasswordVisible },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (newResetPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                                contentDescription = if (newResetPasswordVisible) "إخفاء" else "إظهار"
                                                            )
                                                        }
                                                    },
                                                    colors = fieldColors,
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_new_password_input")
                                                )

                                                OutlinedTextField(
                                                    value = confirmResetPassword,
                                                    onValueChange = {
                                                        confirmResetPassword = it
                                                        resetValidationError = null
                                                    },
                                                    placeholder = { Text("تأكيد كلمة السر الجديدة", fontSize = 13.5.sp) },
                                                    visualTransformation = if (newResetPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                                    colors = fieldColors,
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_confirm_password_input")
                                                )

                                                AnimatedVisibility(visible = !resetValidationError.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("reset_validation_error")
                                                    ) {
                                                        Text(
                                                            text = resetValidationError.orEmpty(),
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                }

                                                Button(
                                                    onClick = {
                                                        keyboardController?.hide()
                                                        when {
                                                            newResetPassword.length < 6 -> {
                                                                resetValidationError = "يجب أن تتكون كلمة السر من 6 أحرف على الأقل."
                                                            }
                                                            newResetPassword != confirmResetPassword -> {
                                                                resetValidationError = "كلمتا السر غير متطابقتين."
                                                            }
                                                            else -> {
                                                                resetValidationError = null
                                                                onConfirmPasswordReset(passwordResetState.code, newResetPassword)
                                                            }
                                                        }
                                                    },
                                                    enabled = !isLoading,
                                                    shape = RoundedCornerShape(26.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = LitproBluePrimary,
                                                        contentColor = Color.White
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(50.dp)
                                                        .testTag("confirm_new_password_button")
                                                ) {
                                                    Text("حفظ كلمة السر الجديدة", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                }
                                            }

                                            else -> {
                                                OutlinedTextField(
                                                    value = resetEmail,
                                                    onValueChange = {
                                                        resetEmail = it
                                                        resetValidationError = null
                                                        if (passwordResetState !is PasswordResetUiState.Idle) {
                                                            onResetPasswordState()
                                                        }
                                                    },
                                                    placeholder = { Text("البريد الإلكتروني (name@example.com)", fontSize = 13.5.sp) },
                                                    isError = resetValidationError != null || passwordResetState is PasswordResetUiState.Error,
                                                    colors = fieldColors,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Email,
                                                        imeAction = ImeAction.Send
                                                    ),
                                                    keyboardActions = KeyboardActions(
                                                        onSend = { submitResetRequest() }
                                                    ),
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_email_input")
                                                )

                                                AnimatedVisibility(visible = !resetValidationError.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("reset_validation_error")
                                                    ) {
                                                        Text(
                                                            text = resetValidationError.orEmpty(),
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                }

                                                when (passwordResetState) {
                                                    is PasswordResetUiState.Sent -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(14.dp),
                                                            color = EmeraldPrimary.copy(alpha = 0.14f),
                                                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("reset_sent_banner")
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.padding(12.dp),
                                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.CheckCircle,
                                                                        contentDescription = "تم الإرسال",
                                                                        tint = EmeraldPrimary
                                                                    )
                                                                    Text(
                                                                        text = "تم إرسال رمز التحقق المكون من 6 أرقام إلى ${passwordResetState.email}. أدخل الرمز بالأسفل.",
                                                                        fontSize = 12.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = textPrimary
                                                                    )
                                                                }
                                                                TextButton(
                                                                    onClick = {
                                                                        resetEmail = ""
                                                                        resetValidationError = null
                                                                        onResetPasswordState()
                                                                    },
                                                                    modifier = Modifier
                                                                        .heightIn(min = 48.dp)
                                                                        .testTag("change_reset_email_button")
                                                                ) {
                                                                    Text("استخدام بريد آخر", color = LitproBlueAccent)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    is PasswordResetUiState.Error -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(14.dp),
                                                            color = MaterialTheme.colorScheme.errorContainer,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("reset_error_banner")
                                                        ) {
                                                            Text(
                                                                text = passwordResetState.message,
                                                                fontSize = 12.sp,
                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                                modifier = Modifier.padding(12.dp)
                                                            )
                                                        }
                                                    }
                                                    else -> Unit
                                                }

                                                val isSendingReset = passwordResetState is PasswordResetUiState.Sending
                                                val isCooldownActive = passwordResetState is PasswordResetUiState.Sent && resendCooldownSeconds > 0
                                                Button(
                                                    onClick = submitResetRequest,
                                                    enabled = !isSendingReset && !isLoading && !isCooldownActive,
                                                    shape = RoundedCornerShape(26.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = LitproBluePrimary,
                                                        contentColor = Color.White
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(50.dp)
                                                        .testTag("send_reset_link_button")
                                                ) {
                                                    if (isSendingReset) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            color = Color.White,
                                                            strokeWidth = 2.dp
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text("جاري المعالجة...", fontWeight = FontWeight.Bold)
                                                    } else if (isCooldownActive) {
                                                        Icon(
                                                            imageVector = Icons.Default.Schedule,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("إعادة الإرسال بعد $resendCooldownSeconds ثانية", fontWeight = FontWeight.Bold)
                                                    } else {
                                                        Text(
                                                            text = if (passwordResetState is PasswordResetUiState.Sent) {
                                                                "إعادة إرسال الرمز (6 أرقام)"
                                                            } else {
                                                                "إرسال رمز من 6 أرقام للبريد"
                                                            },
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp
                                                        )
                                                    }
                                                }

                                                // Step 2: 6-digit numeric verification code entry
                                                HorizontalDivider(color = secondaryBtnBorder.copy(alpha = 0.5f))
                                                Text(
                                                    text = "أدخل رمز التحقق المكون من 6 أرقام المرسل إلى بريدك الإلكتروني:",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = textSecondary
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                                ) {
                                                    val digits = resetCodeInput.filter { it.isDigit() }.take(6)
                                                    repeat(6) { idx ->
                                                        val charText = digits.getOrNull(idx)?.toString().orEmpty()
                                                        val isFilled = charText.isNotEmpty()
                                                        Surface(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(48.dp),
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = if (isFilled) LitproBlueAccent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                            border = BorderStroke(
                                                                1.5.dp,
                                                                if (isFilled) LitproBlueAccent else secondaryBtnBorder.copy(alpha = 0.6f)
                                                            )
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text(
                                                                    text = charText.ifEmpty { "•" },
                                                                    fontSize = 18.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (isFilled) textPrimary else textSecondary.copy(alpha = 0.5f)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                OutlinedTextField(
                                                    value = resetCodeInput,
                                                    onValueChange = { raw ->
                                                        resetCodeInput = raw.filter { it.isDigit() }.take(6)
                                                        resetValidationError = null
                                                    },
                                                    placeholder = { Text("أدخل الرمز المكون من 6 أرقام (مثال: 482910)", fontSize = 13.sp) },
                                                    colors = fieldColors,
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("reset_code_input")
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        keyboardController?.hide()
                                                        val cleanCode = resetCodeInput.filter { it.isDigit() }.take(6)
                                                        if (cleanCode.length != 6) {
                                                            resetValidationError = "يرجى إدخال رمز التحقق المكون من 6 أرقام بالكامل."
                                                        } else {
                                                            resetValidationError = null
                                                            onVerifyPasswordResetCode(cleanCode)
                                                        }
                                                    },
                                                    enabled = !isSendingReset && !isLoading,
                                                    shape = RoundedCornerShape(24.dp),
                                                    border = BorderStroke(1.dp, LitproBlueAccent),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = LitproBlueAccent
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("verify_reset_code_button")
                                                ) {
                                                    Text("تأكيد الرمز (6 أرقام) وتعيين كلمة السر", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                }
                                            }
                                        }

                                        TextButton(
                                            onClick = {
                                                panelMode = AuthPanelMode.LOGIN
                                                resetValidationError = null
                                                resetCodeInput = ""
                                                newResetPassword = ""
                                                confirmResetPassword = ""
                                                onResetPasswordState()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("link_forgot_to_login")
                                        ) {
                                            Text(
                                                text = "العودة لتسجيل الدخول",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LitproBlueAccent
                                            )
                                        }
                                    }
                                }

                                AuthPanelMode.VERIFY_EMAIL -> {
                                    val isSendingVerify = emailVerificationState is EmailVerificationUiState.Sending
                                    val isVerifyingEmail = emailVerificationState is EmailVerificationUiState.Verifying
                                    val isLoginOtpChallenge = verificationPurpose.equals("LOGIN", ignoreCase = true)
                                    val targetEmail = verificationEmail.ifBlank {
                                        registerEmail.ifBlank { loginIdentifier }
                                    }.ifBlank { "بريدك الإلكتروني" }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("email_verification_panel"),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = if (isLoginOtpChallenge) {
                                                "التحقق بخطوتين • تسجيل الدخول"
                                            } else {
                                                "تأكيد البريد الإلكتروني"
                                            },
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textPrimary
                                        )
                                        Text(
                                            text = if (isLoginOtpChallenge) {
                                                "تم إرسال رمز تحقق أمني مكون من 6 أرقام إلى $targetEmail. أدخل الرمز أدناه لتأكيد دخولك إلى LAIT PRO."
                                            } else {
                                                "أرسلنا رمز تحقق مكوناً من 6 أرقام ورابط تفعيل إلى $targetEmail. أدخل الرمز أدناه أو اضغط على رابط التفعيل في بريدك للمتابعة."
                                            },
                                            fontSize = 13.sp,
                                            color = textSecondary,
                                            lineHeight = 19.sp
                                        )

                                        when (emailVerificationState) {
                                            is EmailVerificationUiState.Sent -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = EmeraldPrimary.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("email_verify_sent_banner")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = "تم الإرسال",
                                                            tint = EmeraldPrimary
                                                        )
                                                        Text(
                                                            text = "تم إرسال رمز التأكيد ورسالة التفعيل إلى ${emailVerificationState.email}",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = textPrimary
                                                        )
                                                    }
                                                }
                                            }
                                            is EmailVerificationUiState.Error -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("email_verify_error_banner")
                                                ) {
                                                    Text(
                                                        text = emailVerificationState.message,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(12.dp)
                                                    )
                                                }
                                            }
                                            else -> Unit
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                        ) {
                                            val digits = verifyEmailCodeInput.filter { it.isDigit() }.take(6)
                                            repeat(6) { idx ->
                                                val charText = digits.getOrNull(idx)?.toString().orEmpty()
                                                val isFilled = charText.isNotEmpty()
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (isFilled) LitproBlueAccent.copy(alpha = 0.12f) else fieldBg,
                                                    border = BorderStroke(
                                                        1.5.dp,
                                                        if (isFilled) LitproBlueAccent else fieldBorder
                                                    )
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = charText.ifEmpty { "•" },
                                                            fontSize = 18.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isFilled) textPrimary else textSecondary.copy(alpha = 0.5f)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        OutlinedTextField(
                                            value = verifyEmailCodeInput,
                                            onValueChange = { raw ->
                                                verifyEmailCodeInput = raw.filter { it.isDigit() }.take(6)
                                                verifyEmailValidationError = null
                                            },
                                            placeholder = { Text("رمز التأكيد (6 أرقام)", fontSize = 13.5.sp) },
                                            colors = fieldColors,
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("email_verify_code_input")
                                        )

                                        AnimatedVisibility(visible = !verifyEmailValidationError.isNullOrBlank()) {
                                            Text(
                                                text = verifyEmailValidationError.orEmpty(),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("email_verify_validation_error")
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                keyboardController?.hide()
                                                val cleanCode = verifyEmailCodeInput.filter { it.isDigit() }.take(6)
                                                if (cleanCode.length != 6) {
                                                    verifyEmailValidationError = "يرجى إدخال رمز التأكيد المكون من 6 أرقام بالكامل."
                                                } else {
                                                    verifyEmailValidationError = null
                                                    onVerifyEmailCode(cleanCode)
                                                }
                                            },
                                            enabled = !isVerifyingEmail && !isSendingVerify,
                                            shape = RoundedCornerShape(26.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = LitproBluePrimary,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("verify_email_code_button")
                                        ) {
                                            if (isVerifyingEmail) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    color = Color.White,
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("جاري التحقق...", fontWeight = FontWeight.Bold)
                                            } else {
                                                Text("تأكيد الرمز (6 أرقام)", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                            }
                                        }

                                        if (!isLoginOtpChallenge) {
                                            OutlinedButton(
                                                onClick = {
                                                    keyboardController?.hide()
                                                    verifyEmailValidationError = null
                                                    onCheckEmailVerified()
                                                },
                                                enabled = !isVerifyingEmail && !isSendingVerify,
                                                shape = RoundedCornerShape(26.dp),
                                                border = BorderStroke(1.dp, LitproBlueAccent),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LitproBlueAccent),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("check_email_verified_button")
                                            ) {
                                                Text("لقد أكدت بريدي عبر الرابط", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                            }
                                        }

                                        TextButton(
                                            onClick = {
                                                verifyEmailValidationError = null
                                                onSendEmailVerificationCode()
                                            },
                                            enabled = !isSendingVerify && !isVerifyingEmail && verifyResendCooldownSeconds == 0,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("resend_email_verification_button")
                                        ) {
                                            Text(
                                                text = if (verifyResendCooldownSeconds > 0) {
                                                    "إعادة إرسال الرمز بعد $verifyResendCooldownSeconds ثانية"
                                                } else {
                                                    "إعادة إرسال رمز التأكيد"
                                                },
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (verifyResendCooldownSeconds > 0) textSecondary else LitproBlueAccent
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                verifyEmailCodeInput = ""
                                                verifyEmailValidationError = null
                                                onCancelEmailVerification()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("cancel_email_verification_button")
                                        ) {
                                            Text(
                                                text = "تغيير البريد الإلكتروني أو تسجيل الخروج",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom section matching the reference layout
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (isCompactHeight) 8.dp else 18.dp,
                                    bottom = 8.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
                        ) {
                            if (panelMode == AuthPanelMode.LOGIN && savedAccounts.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("saved_accounts_section"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "حساباتك المحفوظة",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = textSecondary,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    savedAccounts.take(5).forEach { account ->
                                        val isPasswordAccount = savedAccountProviders[account.id] == "PASSWORD"
                                        SavedAccountQuickCard(
                                            account = account,
                                            isPasswordAccount = isPasswordAccount,
                                            enabled = !isLoading,
                                            containerColor = secondaryBtnBg,
                                            borderColor = secondaryBtnBorder,
                                            textColor = textPrimary,
                                            subTextColor = textSecondary,
                                            onRemove = if (onRemoveSavedAccount != null) {
                                                { onRemoveSavedAccount(account.id) }
                                            } else null,
                                            onClick = {
                                                if (isPasswordAccount) {
                                                    loginIdentifier = account.email.ifBlank {
                                                        account.handle.ifBlank { account.phone }
                                                    }
                                                    loginPassword = ""
                                                    loginValidationError = "أدخل كلمة سر هذا الحساب للمتابعة"
                                                    onDismissError()
                                                } else {
                                                    onGoogleSignIn()
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            if (panelMode == AuthPanelMode.LOGIN) {
                                Button(
                                    onClick = onGoogleSignIn,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(26.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = secondaryBtnBg,
                                        contentColor = textPrimary
                                    ),
                                    border = BorderStroke(1.dp, secondaryBtnBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("google_signin_button")
                                ) {
                                    GoogleBadgeIcon()
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "تسجيل الدخول بحساب Google",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        panelMode = AuthPanelMode.REGISTER
                                        loginValidationError = null
                                        onDismissError()
                                    },
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(26.dp),
                                    border = BorderStroke(1.dp, LitproBlueAccent),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = LitproBlueAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("link_to_register")
                                ) {
                                    Text(
                                        text = "إنشاء حساب جديد",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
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

@Composable
private fun GoogleBadgeIcon() {
    Surface(
        shape = CircleShape,
        color = Color(0xFF4285F4),
        modifier = Modifier.size(20.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "G",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun SavedAccountQuickCard(
    account: UserProfileEntity,
    isPasswordAccount: Boolean = false,
    enabled: Boolean,
    containerColor: Color,
    borderColor: Color,
    textColor: Color,
    subTextColor: Color,
    onRemove: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val displayName = account.name.ifBlank { account.email.substringBefore("@").ifBlank { "حساب محفوظ" } }
    val secondaryLabel = listOfNotNull(
        account.handle.takeIf { it.isNotBlank() },
        account.email.takeIf { it.isNotBlank() } ?: account.phone.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("saved_account_card_${account.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (account.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = account.avatarUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = LitproBlueAccent.copy(alpha = 0.16f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = displayName.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = LitproBlueAccent
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = textColor
                )
                if (secondaryLabel.isNotBlank()) {
                    Text(
                        text = secondaryLabel,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = subTextColor
                    )
                }
            }

            Text(
                text = if (isPasswordAccount) "تعبئة" else "دخول",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = LitproBlueAccent
            )

            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("remove_saved_account_${account.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إزالة الحساب المحفوظ",
                        tint = subTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
