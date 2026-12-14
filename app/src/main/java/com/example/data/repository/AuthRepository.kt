package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

import com.example.data.local.entities.UserProfileEntity
import org.json.JSONArray
import org.json.JSONObject

sealed class AuthState {
    object Loading : AuthState()
    object Unauthenticated : AuthState()
    data class Authenticated(
        val userId: String,
        val displayName: String,
        val emailOrPhone: String,
        val authProvider: String,
        val photoUrl: String? = null
    ) : AuthState()
    data class Error(val message: String) : AuthState()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class AuthRepository(private val context: Context) {

    private val firebaseAuth: FirebaseAuth = Firebase.auth

    private val sessionPrefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_AUTH_SESSION, Context.MODE_PRIVATE)
    }

    private val _deviceSavedAccounts = MutableStateFlow<List<UserProfileEntity>>(emptyList())
    val deviceSavedAccounts: StateFlow<List<UserProfileEntity>> = _deviceSavedAccounts.asStateFlow()

    private val _deviceAccountProviders = MutableStateFlow<Map<String, String>>(emptyMap())
    val deviceAccountProviders: StateFlow<Map<String, String>> = _deviceAccountProviders.asStateFlow()

    private val _authState = MutableStateFlow<AuthState>(
        firebaseAuth.currentUser?.toAuthState() ?: AuthState.Unauthenticated
    )
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _isEmailVerificationRequired = MutableStateFlow(
        requiresEmailVerification(firebaseAuth.currentUser)
    )
    val isEmailVerificationRequired: StateFlow<Boolean> = _isEmailVerificationRequired.asStateFlow()

    private val _lastEmailVerificationDispatchError = MutableStateFlow<String?>(null)
    val lastEmailVerificationDispatchError: StateFlow<String?> = _lastEmailVerificationDispatchError.asStateFlow()

    @Volatile
    private var pendingEmailOtpChallenge: Boolean = false
    @Volatile
    private var pendingLoginOtpUid: String? = null

    private val _verificationChallengePurpose = MutableStateFlow("REGISTER")
    val verificationChallengePurpose: StateFlow<String> = _verificationChallengePurpose.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        _authState.value = user?.toAuthState() ?: AuthState.Unauthenticated
        _isEmailVerificationRequired.value = requiresEmailVerification(user)
        if (user != null) {
            recordDeviceFirebaseUser(user)
        }
    }

    init {
        val persistedPendingUid = sessionPrefs.getString(KEY_PENDING_LOGIN_OTP_UID, null)?.trim()
        val currentUser = firebaseAuth.currentUser
        if (!persistedPendingUid.isNullOrBlank() && currentUser != null && currentUser.uid == persistedPendingUid) {
            pendingLoginOtpUid = persistedPendingUid
            pendingEmailOtpChallenge = true
            _verificationChallengePurpose.value = "LOGIN"
        } else if (!persistedPendingUid.isNullOrBlank()) {
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
        }
        _isEmailVerificationRequired.value = requiresEmailVerification(currentUser)
        refreshSavedDeviceAccountsFromPrefs()
        currentUser?.let { recordDeviceFirebaseUser(it) }
        firebaseAuth.addAuthStateListener(authListener)
    }

    fun cleanup() {
        firebaseAuth.removeAuthStateListener(authListener)
    }

    private fun refreshSavedDeviceAccountsFromPrefs() {
        val raw = sessionPrefs.getString(KEY_DEVICE_OWNED_ACCOUNTS, "").orEmpty()
        if (raw.isBlank()) {
            _deviceSavedAccounts.value = emptyList()
            _deviceAccountProviders.value = emptyMap()
            return
        }
        val list = mutableListOf<UserProfileEntity>()
        val providers = linkedMapOf<String, String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                val profile = UserProfileEntity(
                    id = id,
                    name = obj.optString("name"),
                    handle = obj.optString("handle"),
                    email = obj.optString("email"),
                    phone = obj.optString("phone"),
                    avatarUrl = obj.optString("avatarUrl"),
                    accountType = obj.optString("accountType").ifBlank { "STANDARD" },
                    verificationStatus = obj.optString("verificationStatus").ifBlank { "UNVERIFIED" },
                    wilaya = obj.optString("wilaya").ifBlank { "الجزائر (16)" },
                    isProfileCompleted = obj.optBoolean("isProfileCompleted", true),
                    lastSyncedAt = obj.optLong("lastSyncedAt", System.currentTimeMillis())
                )
                list.add(profile)
                val prov = obj.optString("authProvider").trim()
                if (prov.isNotBlank()) {
                    providers[id] = prov
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing device saved accounts: ${e.message}")
        }
        _deviceSavedAccounts.value = list
        _deviceAccountProviders.value = providers
    }

    private fun persistDeviceAccounts(
        accounts: List<UserProfileEntity>,
        providers: Map<String, String>
    ) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            val obj = JSONObject()
                .put("id", acc.id)
                .put("name", acc.name)
                .put("handle", acc.handle)
                .put("email", acc.email)
                .put("phone", acc.phone)
                .put("avatarUrl", acc.avatarUrl)
                .put("accountType", acc.accountType)
                .put("verificationStatus", acc.verificationStatus)
                .put("wilaya", acc.wilaya)
                .put("isProfileCompleted", acc.isProfileCompleted)
                .put("lastSyncedAt", acc.lastSyncedAt)
                .put("authProvider", providers[acc.id].orEmpty())
            arr.put(obj)
        }
        sessionPrefs.edit().putString(KEY_DEVICE_OWNED_ACCOUNTS, arr.toString()).apply()
        _deviceSavedAccounts.value = accounts
        _deviceAccountProviders.value = providers
    }

    private fun resolveProviderForFirebaseUser(user: FirebaseUser, hint: String? = null): String {
        if (!hint.isNullOrBlank()) return hint
        val ids = user.providerData.map { it.providerId }
        return when {
            ids.contains("google.com") -> "GOOGLE"
            ids.contains("password") -> "PASSWORD"
            else -> "GOOGLE"
        }
    }

    fun recordDeviceFirebaseUser(user: FirebaseUser, providerHint: String? = null) {
        val uid = user.uid.trim()
        if (uid.isBlank()) return
        val provider = resolveProviderForFirebaseUser(user, providerHint)
        val existing = _deviceSavedAccounts.value.firstOrNull { it.id == uid }
        val fallbackName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "مستخدم litpro"
        val profile = UserProfileEntity(
            id = uid,
            name = existing?.name?.takeIf { it.isNotBlank() } ?: fallbackName,
            handle = existing?.handle?.takeIf { it.isNotBlank() }
                ?: "@${user.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: uid.take(6)}",
            email = user.email?.takeIf { it.isNotBlank() } ?: existing?.email.orEmpty(),
            phone = user.phoneNumber?.takeIf { it.isNotBlank() } ?: existing?.phone.orEmpty(),
            avatarUrl = existing?.avatarUrl?.takeIf { it.isNotBlank() } ?: user.photoUrl?.toString().orEmpty(),
            accountType = existing?.accountType?.takeIf { it.isNotBlank() } ?: "STANDARD",
            verificationStatus = existing?.verificationStatus?.takeIf { it.isNotBlank() } ?: "UNVERIFIED",
            wilaya = existing?.wilaya?.takeIf { it.isNotBlank() } ?: "الجزائر (16)",
            isProfileCompleted = existing?.isProfileCompleted ?: false,
            lastSyncedAt = System.currentTimeMillis()
        )
        recordDeviceSignedInAccount(profile, provider)
    }

    fun recordDeviceSignedInAccount(profile: UserProfileEntity, authProvider: String? = null) {
        val uid = profile.id.trim()
        if (uid.isBlank()) return
        val current = _deviceSavedAccounts.value.toMutableList()
        val existing = current.firstOrNull { it.id == uid }
        val merged = UserProfileEntity(
            id = uid,
            name = profile.name.ifBlank { existing?.name.orEmpty() },
            handle = profile.handle.ifBlank { existing?.handle.orEmpty() },
            email = profile.email.ifBlank { existing?.email.orEmpty() },
            phone = profile.phone.ifBlank { existing?.phone.orEmpty() },
            avatarUrl = profile.avatarUrl.ifBlank { existing?.avatarUrl.orEmpty() },
            accountType = profile.accountType.ifBlank { existing?.accountType ?: "STANDARD" },
            verificationStatus = profile.verificationStatus.ifBlank { existing?.verificationStatus ?: "UNVERIFIED" },
            wilaya = profile.wilaya.ifBlank { existing?.wilaya ?: "الجزائر (16)" },
            isProfileCompleted = profile.isProfileCompleted || (existing?.isProfileCompleted == true),
            lastSyncedAt = System.currentTimeMillis()
        )
        current.removeAll { it.id == uid }
        current.add(0, merged)
        val trimmed = current.take(8)
        val providers = _deviceAccountProviders.value.toMutableMap()
        if (!authProvider.isNullOrBlank()) {
            providers[uid] = authProvider
        }
        persistDeviceAccounts(trimmed, providers)
    }

    fun removeSavedDeviceAccount(uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val nextAccounts = _deviceSavedAccounts.value.filterNot { it.id == cleanUid }
        val nextProviders = _deviceAccountProviders.value.toMutableMap().apply { remove(cleanUid) }
        persistDeviceAccounts(nextAccounts, nextProviders)
    }

    fun requiresEmailVerification(user: FirebaseUser?): Boolean {
        if (user == null) return false
        val providers = user.providerData.map { it.providerId }
        val usesGoogle = providers.contains("google.com")
        if (usesGoogle) return false
        val usesPassword = providers.contains("password") || !user.email.isNullOrBlank()
        if (!usesPassword) return false
        return !user.isEmailVerified || pendingEmailOtpChallenge || pendingLoginOtpUid == user.uid
    }

    fun refreshEmailVerificationState() {
        _isEmailVerificationRequired.value = requiresEmailVerification(firebaseAuth.currentUser)
    }

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        trySend(firebaseAuth.currentUser)
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose {
            firebaseAuth.removeAuthStateListener(listener)
        }
    }

    fun saveRegistrationDraft(draft: RegistrationDraft) {
        sessionPrefs.edit()
            .putString(KEY_DRAFT_NAME, draft.fullName.trim())
            .putString(KEY_DRAFT_HANDLE, draft.handle.trim())
            .putString(KEY_DRAFT_PHONE, draft.phone.trim())
            .putString(KEY_DRAFT_WILAYA, draft.wilaya.trim())
            .apply()
    }

    fun getSavedRegistrationDraft(): RegistrationDraft? {
        val name = sessionPrefs.getString(KEY_DRAFT_NAME, "").orEmpty()
        val handle = sessionPrefs.getString(KEY_DRAFT_HANDLE, "").orEmpty()
        val phone = sessionPrefs.getString(KEY_DRAFT_PHONE, "").orEmpty()
        val wilaya = sessionPrefs.getString(KEY_DRAFT_WILAYA, "").orEmpty()
        if (name.isBlank() && handle.isBlank() && phone.isBlank() && wilaya.isBlank()) {
            return null
        }
        return RegistrationDraft(
            fullName = name,
            handle = handle,
            phone = phone,
            wilaya = wilaya.ifBlank { "الجزائر (16)" }
        )
    }

    fun clearRegistrationDraft() {
        sessionPrefs.edit()
            .remove(KEY_DRAFT_NAME)
            .remove(KEY_DRAFT_HANDLE)
            .remove(KEY_DRAFT_PHONE)
            .remove(KEY_DRAFT_WILAYA)
            .apply()
    }

    private fun FirebaseUser.toAuthState(provider: String = "GOOGLE"): AuthState.Authenticated {
        return AuthState.Authenticated(
            userId = uid,
            displayName = displayName?.takeIf { it.isNotBlank() }
                ?: email?.substringBefore("@")
                ?: "مستخدم litpro",
            emailOrPhone = email ?: phoneNumber ?: "",
            authProvider = provider,
            photoUrl = photoUrl?.toString()
        )
    }

    fun setAuthError(message: String) {
        _authState.value = AuthState.Error(message)
    }

    fun clearError() {
        if (_authState.value is AuthState.Error) {
            _authState.value = firebaseAuth.currentUser?.toAuthState() ?: AuthState.Unauthenticated
        }
    }

    /**
     * Silent auto sign-in attempt on cold start for previously authorized Google accounts.
     */
    suspend fun attemptAutoSignIn(activityContext: Context) {
        if (firebaseAuth.currentUser != null) {
            _authState.value = firebaseAuth.currentUser!!.toAuthState()
            return
        }
        val clientId = try {
            activityContext.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            Log.w(TAG, "default_web_client_id missing during auto sign-in check: ${e.message}")
            return
        }
        if (clientId.isBlank()) return

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        try {
            val credentialManager = CredentialManager.create(activityContext)
            val result = credentialManager.getCredential(
                context = activityContext.findActivity() ?: activityContext,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
                authResult.user?.let { user ->
                    _authState.value = user.toAuthState()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized credential for silent auto sign-in: ${e.message}")
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent auto sign-in skipped: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in failed: ${e.message}")
        }
    }

    /**
     * Interactive Google Sign-In via Jetpack Credential Manager (GetSignInWithGoogleOption).
     */
    suspend fun signInWithGoogle(activityContext: Context): Result<AuthState.Authenticated> {
        val clientId = try {
            activityContext.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            val msg = "إعدادات تسجيل الدخول عبر Google غير متوفرة حالياً."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalStateException(msg, e))
        }

        if (clientId.isBlank()) {
            val msg = "معرف عميل Google غير مضبوط."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalStateException(msg))
        }

        pendingEmailOtpChallenge = false
        pendingLoginOtpUid = null
        sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
        _verificationChallengePurpose.value = "REGISTER"
        _authState.value = AuthState.Loading

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val hostContext = activityContext.findActivity() ?: activityContext
            val result = credentialManager.getCredential(
                context = hostContext,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                    ?: throw IllegalStateException("تعذر استرجاع بيانات الحساب بعد تسجيل الدخول.")
                val authenticated = user.toAuthState()
                recordDeviceFirebaseUser(user, "GOOGLE")
                _isEmailVerificationRequired.value = requiresEmailVerification(user)
                _authState.value = authenticated
                Result.success(authenticated)
            } else {
                val msg = "نوع بيانات الاعتماد غير مدعوم."
                _authState.value = AuthState.Error(msg)
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            _authState.value = AuthState.Unauthenticated
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "فشل تسجيل الدخول عبر Google. تحقق من اتصال الإنترنت وحاول مجدداً."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        }
    }

    /**
     * Sign in using email and password via Firebase Auth.
     */
    suspend fun signInWithEmailAndPassword(
        email: String,
        password: String
    ): Result<AuthState.Authenticated> {
        val cleanEmail = email.trim()
        val emailCheck = AuthValidationUtils.validateRequiredEmail(cleanEmail)
        if (!emailCheck.isValid) {
            val msg = emailCheck.errorMessage ?: "يرجى إدخال بريد إلكتروني صالح."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalArgumentException(msg))
        }
        if (password.isEmpty()) {
            val msg = "يرجى إدخال كلمة السر."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalArgumentException(msg))
        }

        pendingEmailOtpChallenge = true
        pendingLoginOtpUid = null
        _verificationChallengePurpose.value = "LOGIN"
        _authState.value = AuthState.Loading
        return try {
            val authResult = firebaseAuth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user
                ?: throw IllegalStateException("تعذر استرجاع بيانات الحساب بعد تسجيل الدخول.")
            val usesGoogle = user.providerData.any { it.providerId == "google.com" }
            if (usesGoogle) {
                pendingEmailOtpChallenge = false
                pendingLoginOtpUid = null
                sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
                _verificationChallengePurpose.value = "REGISTER"
            } else {
                pendingLoginOtpUid = user.uid
                pendingEmailOtpChallenge = true
                sessionPrefs.edit().putString(KEY_PENDING_LOGIN_OTP_UID, user.uid).apply()
                _verificationChallengePurpose.value = "LOGIN"
                _isEmailVerificationRequired.value = true
                dispatchVerificationCodeToUser(
                    user = user,
                    purpose = "LOGIN",
                    forceSend = true,
                    sendFallbackLinkIfUnverified = !user.isEmailVerified
                )
            }
            val authenticated = user.toAuthState(provider = "PASSWORD")
            recordDeviceFirebaseUser(user, "PASSWORD")
            _isEmailVerificationRequired.value = requiresEmailVerification(user)
            _authState.value = authenticated
            Result.success(authenticated)
        } catch (e: CancellationException) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            val msg = "لا يوجد حساب مسجل بهذا البريد الإلكتروني."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            val msg = "كلمة السر أو البريد الإلكتروني غير صحيح."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseTooManyRequestsException) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            val msg = "تم تجاوز عدد المحاولات المسموح به. يرجى الانتظار قليلاً ثم المحاولة."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseNetworkException) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            val msg = "تعذر الاتصال بالإنترنت. تحقق من الشبكة وحاول مجدداً."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: Exception) {
            pendingEmailOtpChallenge = false
            pendingLoginOtpUid = null
            sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
            Log.e(TAG, "Email sign-in failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "فشل تسجيل الدخول. تحقق من البيانات وحاول مجدداً."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        }
    }

    /**
     * Create a new account using email and password via Firebase Auth.
     */
    suspend fun registerWithEmailAndPassword(
        fullName: String,
        email: String,
        password: String
    ): Result<AuthState.Authenticated> {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        val emailCheck = AuthValidationUtils.validateRequiredEmail(cleanEmail)
        if (!emailCheck.isValid) {
            val msg = emailCheck.errorMessage ?: "يرجى إدخال بريد إلكتروني صالح."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalArgumentException(msg))
        }
        if (password.length < 6) {
            val msg = "يجب أن تتكون كلمة السر من 6 أحرف على الأقل."
            _authState.value = AuthState.Error(msg)
            return Result.failure(IllegalArgumentException(msg))
        }

        pendingEmailOtpChallenge = false
        pendingLoginOtpUid = null
        sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
        _verificationChallengePurpose.value = "REGISTER"
        _authState.value = AuthState.Loading
        return try {
            val authResult = firebaseAuth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user
                ?: throw IllegalStateException("تعذر إنشاء الحساب في الخادم.")
            if (cleanName.isNotBlank()) {
                try {
                    val profileUpdates = userProfileChangeRequest {
                        displayName = cleanName
                    }
                    user.updateProfile(profileUpdates).await()
                } catch (_: Exception) {}
            }
            dispatchVerificationCodeToUser(
                user = user,
                purpose = "REGISTER",
                forceSend = false,
                sendFallbackLinkIfUnverified = true
            )
            val authenticated = user.toAuthState(provider = "PASSWORD").copy(
                displayName = cleanName.ifBlank { user.displayName ?: cleanEmail.substringBefore("@") }
            )
            recordDeviceFirebaseUser(user, "PASSWORD")
            _isEmailVerificationRequired.value = requiresEmailVerification(user)
            _authState.value = authenticated
            Result.success(authenticated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            val msg = "هذا البريد الإلكتروني مسجل مسبقاً. يمكنك تسجيل الدخول مباشرة."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseAuthWeakPasswordException) {
            val msg = "كلمة السر ضعيفة جداً. اختر كلمة سر أقوى (6 أحرف فأكثر)."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            val msg = "صيغة البريد الإلكتروني غير صحيحة."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: FirebaseNetworkException) {
            val msg = "تعذر الاتصال بالإنترنت. تحقق من الشبكة وحاول مجدداً."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Email registration failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "تعذر إنشاء الحساب. حاول مجدداً."
            _authState.value = AuthState.Error(msg)
            Result.failure(e)
        }
    }

    private suspend fun dispatchVerificationCodeToUser(
        user: FirebaseUser,
        purpose: String,
        forceSend: Boolean,
        sendFallbackLinkIfUnverified: Boolean
    ): Pair<Boolean, String?> {
        _lastEmailVerificationDispatchError.value = null
        var codeSent = false
        var linkSent = false
        var lastErrorMsg: String? = null
        try {
            val callableResult = Firebase.functions
                .getHttpsCallable("sendEmailVerificationCode")
                .call(mapOf("purpose" to purpose, "forceSend" to forceSend))
                .await()
            val payload = callableResult.getData() as? Map<*, *>
            val deliveryChannel = payload?.get("deliveryChannel")?.toString().orEmpty()
            val alreadyVerified = payload?.get("alreadyVerified") as? Boolean ?: false
            if ((!forceSend && alreadyVerified) ||
                (deliveryChannel.isNotBlank() && deliveryChannel != "STORED_HASH_ONLY")
            ) {
                codeSent = true
            } else {
                lastErrorMsg = "تعذر تسليم رمز التحقق المكون من 6 أرقام عبر مزود البريد؛ اضغط على إعادة الإرسال."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            lastErrorMsg = e.message?.takeIf { it.isNotBlank() } ?: e.localizedMessage
            Log.w(TAG, "Callable 6-digit verification code failed (${e.code}): ${e.message}")
        } catch (e: Exception) {
            lastErrorMsg = e.localizedMessage
            Log.w(TAG, "Callable 6-digit email verification code skipped: ${e.message}")
        }

        if (sendFallbackLinkIfUnverified && !user.isEmailVerified) {
            try {
                firebaseAuth.useAppLanguage()
                user.sendEmailVerification().await()
                linkSent = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (lastErrorMsg.isNullOrBlank()) lastErrorMsg = e.localizedMessage
                Log.w(TAG, "Firebase verification email dispatch skipped: ${e.message}")
            }
        }

        if (!codeSent) {
            _lastEmailVerificationDispatchError.value = lastErrorMsg?.takeIf { it.isNotBlank() }
                ?: if (linkSent) {
                    "تم إرسال رابط التفعيل لبريدك الإلكتروني، لكن تعذر إرسال رمز الـ 6 أرقام تلقائياً. يمكنك التفعيل بالرابط أو الضغط على إعادة الإرسال."
                } else {
                    "تعذر إرسال رمز التحقق المكون من 6 أرقام تلقائياً. اضغط على إعادة الإرسال."
                }
        }
        if (codeSent || linkSent) {
            recordAttemptTimestamp("${KEY_EMAIL_VERIFY_SEND_PREFIX}${user.uid}", System.currentTimeMillis())
        }
        return codeSent to _lastEmailVerificationDispatchError.value
    }

    private fun readAttemptTimestamps(prefKey: String, nowMs: Long): List<Long> {
        val raw = sessionPrefs.getString(prefKey, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { nowMs - it < RESET_RATE_WINDOW_MS }
    }

    private fun recordAttemptTimestamp(prefKey: String, nowMs: Long) {
        val updated = (readAttemptTimestamps(prefKey, nowMs) + nowMs).takeLast(10)
        sessionPrefs.edit()
            .putString(prefKey, updated.joinToString(","))
            .apply()
    }

    private fun checkLocalSendRateLimit(cleanEmail: String, nowMs: Long = System.currentTimeMillis()): String? {
        val emailKey = "${KEY_RESET_SEND_PREFIX}${cleanEmail.lowercase()}"
        val recent = readAttemptTimestamps(emailKey, nowMs)
        val lastSentAt = recent.maxOrNull() ?: 0L
        if (lastSentAt > 0L && nowMs - lastSentAt < RESET_MIN_COOLDOWN_MS) {
            val waitSeconds = ((RESET_MIN_COOLDOWN_MS - (nowMs - lastSentAt)) / 1000L).coerceAtLeast(1L)
            return "يرجى الانتظار $waitSeconds ثانية قبل إعادة إرسال رمز الاستعادة."
        }
        if (recent.size >= MAX_RESET_SEND_PER_WINDOW) {
            val oldest = recent.minOrNull() ?: nowMs
            val waitMinutes = (((RESET_RATE_WINDOW_MS - (nowMs - oldest)) / 60_000L) + 1L).coerceAtLeast(1L)
            return "تم تجاوز الحد الأقصى لطلبات الاستعادة (3 محاولات). يرجى المحاولة بعد $waitMinutes دقيقة."
        }
        return null
    }

    private fun checkLocalVerifyRateLimit(scopeKey: String, nowMs: Long = System.currentTimeMillis()): String? {
        val key = "${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}"
        val recent = readAttemptTimestamps(key, nowMs)
        if (recent.size >= MAX_RESET_VERIFY_PER_WINDOW) {
            val oldest = recent.minOrNull() ?: nowMs
            val waitMinutes = (((RESET_RATE_WINDOW_MS - (nowMs - oldest)) / 60_000L) + 1L).coerceAtLeast(1L)
            return "تم إيقاف التحقق مؤقتاً بسبب كثرة المحاولات الخاطئة. يرجى المحاولة بعد $waitMinutes دقيقة."
        }
        return null
    }

    private suspend fun enforceServerRateLimit(email: String, action: String): Result<Unit> {
        return try {
            Firebase.functions
                .getHttpsCallable("checkPasswordResetRateLimit")
                .call(mapOf("email" to email.trim().lowercase(), "action" to action))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            if (e.code == FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED) {
                Result.failure(
                    IllegalStateException(
                        e.message?.takeIf { it.isNotBlank() }
                            ?: "تم تجاوز الحد المسموح لطلبات استعادة كلمة المرور. حاول لاحقاً.",
                        e
                    )
                )
            } else {
                // Cloud Function not deployed in local/preview environment: local + Firebase Auth limits still enforce
                Log.d(TAG, "Server OTP rate check skipped (${e.code}): ${e.message}")
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Server OTP rate check unavailable offline: ${e.message}")
            Result.success(Unit)
        }
    }

    /**
     * Send password reset email via Firebase Auth to the user's registered address,
     * protected by local persisted + server sliding-window rate limiting.
     */
    suspend fun sendPasswordResetEmail(email: String): Result<String> {
        val cleanEmail = email.trim()
        val validation = AuthValidationUtils.validateRequiredEmail(cleanEmail)
        if (!validation.isValid) {
            return Result.failure(
                IllegalArgumentException(
                    validation.errorMessage ?: "يرجى إدخال بريد إلكتروني صالح."
                )
            )
        }
        val now = System.currentTimeMillis()
        checkLocalSendRateLimit(cleanEmail, now)?.let { rateError ->
            return Result.failure(IllegalStateException(rateError))
        }
        val serverCheck = enforceServerRateLimit(cleanEmail, "SEND")
        if (serverCheck.isFailure) {
            return Result.failure(serverCheck.exceptionOrNull()!!)
        }
        return try {
            firebaseAuth.useAppLanguage()
            firebaseAuth.sendPasswordResetEmail(cleanEmail).await()
            recordAttemptTimestamp("${KEY_RESET_SEND_PREFIX}${cleanEmail.lowercase()}", System.currentTimeMillis())
            Result.success(cleanEmail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            recordAttemptTimestamp("${KEY_RESET_SEND_PREFIX}${cleanEmail.lowercase()}", System.currentTimeMillis())
            Log.w(TAG, "Password reset user not found for $cleanEmail: ${e.message}")
            Result.failure(
                IllegalStateException(
                    "لا يوجد حساب مسجل بهذا البريد الإلكتروني. يمكنك إنشاء حساب جديد أو الدخول عبر Google.",
                    e
                )
            )
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Password reset invalid email $cleanEmail: ${e.message}")
            Result.failure(
                IllegalArgumentException("صيغة البريد الإلكتروني غير صحيحة. يرجى التحقق والمحاولة مجدداً.", e)
            )
        } catch (e: FirebaseTooManyRequestsException) {
            recordAttemptTimestamp("${KEY_RESET_SEND_PREFIX}${cleanEmail.lowercase()}", System.currentTimeMillis())
            Log.w(TAG, "Password reset rate limited for $cleanEmail: ${e.message}")
            Result.failure(
                IllegalStateException("تم إرسال عدة طلبات خلال وقت قصير. يرجى الانتظار قليلاً ثم المحاولة مجدداً.", e)
            )
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Password reset network failure for $cleanEmail: ${e.message}")
            Result.failure(
                IllegalStateException("تعذر الاتصال بالشبكة. تحقق من اتصال الإنترنت وحاول مجدداً.", e)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed for $cleanEmail: ${e.message}")
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "تعذر إرسال رمز الاستعادة المكون من 6 أرقام. تأكد من البريد الإلكتروني وحاول مجدداً."
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private fun normalizeSixDigitCode(rawInput: String): String {
        return rawInput.filter { it.isDigit() }.take(6)
    }

    suspend fun verifyPasswordResetActionCode(codeInput: String, emailHint: String = ""): Result<String> {
        val cleanCode = normalizeSixDigitCode(codeInput)
        if (cleanCode.length != 6) {
            return Result.failure(
                IllegalArgumentException("يرجى إدخال رمز التحقق المكون من 6 أرقام المرسل إلى بريدك الإلكتروني.")
            )
        }
        val scopeKey = emailHint.trim().ifBlank { "global_otp_verify" }
        val now = System.currentTimeMillis()
        checkLocalVerifyRateLimit(scopeKey, now)?.let { rateError ->
            return Result.failure(IllegalStateException(rateError))
        }
        val serverCheck = enforceServerRateLimit(scopeKey, "VERIFY")
        if (serverCheck.isFailure) {
            return Result.failure(serverCheck.exceptionOrNull()!!)
        }
        return try {
            val associatedEmail = firebaseAuth.verifyPasswordResetCode(cleanCode).await()
            sessionPrefs.edit().remove("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}").apply()
            Result.success(associatedEmail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            recordAttemptTimestamp("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}", System.currentTimeMillis())
            Result.failure(
                IllegalArgumentException("الرمز المكون من 6 أرقام غير صالح أو منتهي الصلاحية. اطلب رمزاً جديداً.", e)
            )
        } catch (e: FirebaseTooManyRequestsException) {
            recordAttemptTimestamp("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}", System.currentTimeMillis())
            Result.failure(
                IllegalStateException("تم تجاوز الحد المسموح لمحاولات التحقق. يرجى الانتظار قليلاً.", e)
            )
        } catch (e: FirebaseNetworkException) {
            Result.failure(
                IllegalStateException("تعذر الاتصال بالإنترنت. تحقق من الشبكة وحاول مجدداً.", e)
            )
        } catch (e: Exception) {
            recordAttemptTimestamp("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}", System.currentTimeMillis())
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "تعذر التحقق من الرمز المكون من 6 أرقام. تأكد من إدخاله بشكل صحيح."
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun confirmPasswordResetWithCode(codeInput: String, newPassword: String, emailHint: String = ""): Result<Unit> {
        val cleanCode = normalizeSixDigitCode(codeInput)
        if (cleanCode.length != 6) {
            return Result.failure(
                IllegalArgumentException("يرجى إدخال رمز التحقق المكون من 6 أرقام المرسل إلى بريدك الإلكتروني.")
            )
        }
        if (newPassword.length < 6) {
            return Result.failure(
                IllegalArgumentException("يجب أن تتكون كلمة السر الجديدة من 6 أحرف على الأقل.")
            )
        }
        val scopeKey = emailHint.trim().ifBlank { "global_otp_verify" }
        checkLocalVerifyRateLimit(scopeKey)?.let { rateError ->
            return Result.failure(IllegalStateException(rateError))
        }
        return try {
            firebaseAuth.confirmPasswordReset(cleanCode, newPassword).await()
            sessionPrefs.edit().remove("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}").apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthWeakPasswordException) {
            Result.failure(
                IllegalArgumentException("كلمة السر الجديدة ضعيفة جداً. اختر 6 أحرف فأكثر.", e)
            )
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            recordAttemptTimestamp("${KEY_RESET_VERIFY_PREFIX}${scopeKey.lowercase()}", System.currentTimeMillis())
            Result.failure(
                IllegalArgumentException("الرمز المكون من 6 أرقام غير صالح أو منتهي الصلاحية.", e)
            )
        } catch (e: FirebaseNetworkException) {
            Result.failure(
                IllegalStateException("تعذر الاتصال بالشبكة. تحقق من اتصال الإنترنت وحاول مجدداً.", e)
            )
        } catch (e: Exception) {
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "تعذر تحديث كلمة السر. حاول طلب رمز استعادة جديد."
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun sendEmailVerification(): Result<String> {
        val user = firebaseAuth.currentUser
            ?: return Result.failure(IllegalStateException("لا توجد جلسة مستخدم نشطة."))
        val email = user.email.orEmpty().ifBlank {
            return Result.failure(IllegalStateException("لا يوجد بريد إلكتروني مرتبط بهذا الحساب."))
        }
        val key = "${KEY_EMAIL_VERIFY_SEND_PREFIX}${user.uid}"
        val now = System.currentTimeMillis()
        val recent = readAttemptTimestamps(key, now)
        val lastSent = recent.maxOrNull() ?: 0L
        if (lastSent > 0L && now - lastSent < RESET_MIN_COOLDOWN_MS) {
            val waitSec = ((RESET_MIN_COOLDOWN_MS - (now - lastSent)) / 1000L).coerceAtLeast(1L)
            return Result.failure(IllegalStateException("يرجى الانتظار $waitSec ثانية قبل إعادة إرسال رمز التحقق."))
        }
        val purpose = if (pendingLoginOtpUid == user.uid || _verificationChallengePurpose.value == "LOGIN") "LOGIN" else "REGISTER"
        val forceSend = purpose == "LOGIN"
        val (codeSent, dispatchError) = dispatchVerificationCodeToUser(
            user = user,
            purpose = purpose,
            forceSend = forceSend,
            sendFallbackLinkIfUnverified = !user.isEmailVerified
        )
        return if (codeSent) {
            Result.success(email)
        } else {
            Result.failure(
                IllegalStateException(
                    dispatchError?.takeIf { it.isNotBlank() }
                        ?: "تعذر إرسال رمز التحقق إلى بريدك الإلكتروني حالياً."
                )
            )
        }
    }

    suspend fun verifyEmailWithSixDigitCode(codeInput: String): Result<Boolean> {
        val user = firebaseAuth.currentUser
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول أولاً."))
        val cleanCode = normalizeSixDigitCode(codeInput)
        if (cleanCode.length != 6) {
            return Result.failure(IllegalArgumentException("يرجى إدخال رمز تأكيد مكون من 6 أرقام."))
        }
        return try {
            val verifyRes = Firebase.functions
                .getHttpsCallable("verifyEmailVerificationCode")
                .call(mapOf("code" to cleanCode))
                .await()
            val payload = verifyRes.getData() as? Map<*, *>
            val serverVerified = payload?.get("verified") as? Boolean == true
            runCatching { user.reload().await() }
            val refreshedUser = firebaseAuth.currentUser
            val verified = (refreshedUser?.isEmailVerified == true) || serverVerified
            if (verified) {
                pendingEmailOtpChallenge = false
                pendingLoginOtpUid = null
                sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
                _verificationChallengePurpose.value = "REGISTER"
                _lastEmailVerificationDispatchError.value = null
                _isEmailVerificationRequired.value = if (refreshedUser != null) {
                    val providers = refreshedUser.providerData.map { it.providerId }
                    val isGoogle = providers.contains("google.com")
                    !isGoogle && pendingEmailOtpChallenge
                } else {
                    false
                }
                refreshedUser?.let { _authState.value = it.toAuthState(provider = "PASSWORD") }
                Result.success(true)
            } else {
                _isEmailVerificationRequired.value = requiresEmailVerification(refreshedUser)
                Result.failure(IllegalStateException("لم يكتمل تأكيد البريد بعد. اضغط على رابط التفعيل أو حاول مجدداً."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFunctionsException) {
            val msg = e.message?.takeIf { it.isNotBlank() }
                ?: "الرمز غير صحيح أو منتهي الصلاحية."
            Result.failure(IllegalStateException(msg, e))
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "تعذر التحقق من الرمز. تأكد من إدخال الرمز المكون من 6 أرقام.",
                    e
                )
            )
        }
    }

    suspend fun checkEmailVerifiedStatus(): Result<Boolean> {
        val user = firebaseAuth.currentUser
            ?: return Result.failure(IllegalStateException("يرجى تسجيل الدخول أولاً."))
        if (pendingLoginOtpUid == user.uid && _verificationChallengePurpose.value == "LOGIN") {
            _isEmailVerificationRequired.value = true
            return Result.failure(
                IllegalStateException("لأمان حسابك، يجب إدخال رمز التحقق المكون من 6 أرقام المرسل إلى بريدك الإلكتروني لإتمام الدخول.")
            )
        }
        return try {
            user.reload().await()
            val refreshedUser = firebaseAuth.currentUser
            val verified = refreshedUser?.isEmailVerified == true
            _isEmailVerificationRequired.value = requiresEmailVerification(refreshedUser)
            if (verified) {
                refreshedUser?.let { _authState.value = it.toAuthState(provider = "PASSWORD") }
            }
            Result.success(verified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.localizedMessage?.takeIf { it.isNotBlank() } ?: "تعذر التحقق من حالة البريد الإلكتروني.",
                    e
                )
            )
        }
    }

    /**
     * Clears Credential Manager state and signs out from Firebase Auth inside NonCancellable.
     */
    suspend fun signOut(activityContext: Context = context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(activityContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                pendingEmailOtpChallenge = false
                pendingLoginOtpUid = null
                sessionPrefs.edit().remove(KEY_PENDING_LOGIN_OTP_UID).apply()
                _verificationChallengePurpose.value = "REGISTER"
                firebaseAuth.signOut()
                _lastEmailVerificationDispatchError.value = null
                _isEmailVerificationRequired.value = false
                _authState.value = AuthState.Unauthenticated
            }
        }
    }

    companion object {
        private const val TAG = "AuthRepository"
        private const val PREFS_AUTH_SESSION = "auth_session_prefs"
        private const val KEY_DEVICE_OWNED_ACCOUNTS = "device_owned_accounts_json"
        private const val KEY_PENDING_LOGIN_OTP_UID = "pending_login_otp_uid"
        private const val KEY_DRAFT_NAME = "draft_full_name"
        private const val KEY_DRAFT_HANDLE = "draft_handle"
        private const val KEY_DRAFT_PHONE = "draft_phone"
        private const val KEY_DRAFT_WILAYA = "draft_wilaya"
        private const val KEY_RESET_SEND_PREFIX = "otp_reset_send_"
        private const val KEY_RESET_VERIFY_PREFIX = "otp_reset_verify_"
        private const val KEY_EMAIL_VERIFY_SEND_PREFIX = "email_verify_send_"
        private const val RESET_MIN_COOLDOWN_MS = 60_000L
        private const val RESET_RATE_WINDOW_MS = 15L * 60L * 1000L
        private const val MAX_RESET_SEND_PER_WINDOW = 3
        private const val MAX_RESET_VERIFY_PER_WINDOW = 5
    }
}

data class RegistrationDraft(
    val fullName: String,
    val handle: String,
    val phone: String,
    val wilaya: String
)
