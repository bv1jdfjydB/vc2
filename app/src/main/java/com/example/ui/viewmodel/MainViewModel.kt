package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.work.WorkInfo
import com.example.data.paging.FirestoreCommentsPagingSource
import com.example.data.paging.FirestorePostsPagingSource
import com.example.service.CallLifecycleService
import com.example.service.CallNotificationHelper
import com.example.service.LitproBackgroundSyncService
import com.example.data.local.AppDatabase
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.KycSubmissionEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.AppNotification
import com.example.data.model.CartItem
import com.example.data.model.DailySnap
import com.example.data.model.FriendRequestItem
import com.example.data.model.FriendSuggestion
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupRole
import com.example.data.model.JobListing
import com.example.data.model.JobType
import com.example.data.model.ModerationReport
import com.example.data.model.NearbyCraftsman
import com.example.data.model.PortfolioItem
import com.example.data.model.PremiumTier
import com.example.data.model.ProfileMode
import com.example.data.model.ProjectListing
import com.example.data.model.StoreOrder
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.data.model.UserProfile
import com.example.data.model.UserSubscription
import com.example.data.model.VideoCallSession
import com.example.data.model.WorkerReview
import com.example.data.repository.AppRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthState
import com.example.data.repository.RegistrationDraft
import com.example.service.FcmTokenSyncHelper
import com.example.service.FirestoreService
import com.example.service.PrivateProfileFetchResult
import com.example.service.VoiceRoomService
import com.example.util.MentionParser
import com.example.ui.components.PostComment
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemeManager
import com.example.util.NetworkConnectivityManager
import com.example.util.PostMediaHelper
import com.example.util.TeenSafetyConfig
import com.example.util.TeenSafetyManager
import com.example.worker.EphemeralCleanupScheduler
import com.example.worker.EphemeralMessageCleanupWorker
import com.example.worker.PendingSyncScheduler
import com.example.worker.PendingSyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed class PasswordResetUiState {
    object Idle : PasswordResetUiState()
    object Sending : PasswordResetUiState()
    data class Sent(val email: String) : PasswordResetUiState()
    data class CodeVerified(val email: String, val code: String) : PasswordResetUiState()
    object ResetCompleted : PasswordResetUiState()
    data class Error(val message: String) : PasswordResetUiState()
}

sealed class EmailVerificationUiState {
    object Idle : EmailVerificationUiState()
    object Sending : EmailVerificationUiState()
    object Verifying : EmailVerificationUiState()
    data class Sent(val email: String) : EmailVerificationUiState()
    object Verified : EmailVerificationUiState()
    data class Error(val message: String) : EmailVerificationUiState()
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application)
    private val firestoreService = FirestoreService.getInstance(application)

    val repository = AppRepository(
        userDao = database.userDao(),
        messageDao = database.messageDao(),
        voiceRoomDao = database.voiceRoomDao(),
        socialFeedDao = database.socialFeedDao(),
        kycDao = database.kycDao(),
        wholesaleProductDao = database.wholesaleProductDao(),
        firestoreService = firestoreService,
        savedPostDao = database.savedPostDao(),
        pendingOperationDao = database.pendingOperationDao(),
        appContext = application
    )

    // Real Network Connectivity Manager
    private val networkConnectivityManager = NetworkConnectivityManager.getInstance(application)
    val isOnline: StateFlow<Boolean> = networkConnectivityManager.isConnected
    val connectionType: StateFlow<String> = networkConnectivityManager.connectionType
    val pendingOperationsCount: StateFlow<Int> = repository.observePendingOperationsCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun refreshInternetConnection() {
        networkConnectivityManager.refreshConnectionStatus()
    }

    // Teen Safety & Minor Protection Manager
    private val teenSafetyManager = TeenSafetyManager.getInstance(application)
    val teenSafetyConfig: StateFlow<TeenSafetyConfig> = teenSafetyManager.config

    fun updateTeenSafety(config: TeenSafetyConfig) {
        teenSafetyManager.updateConfig(config)
    }

    fun toggleTeenMode(enabled: Boolean) {
        teenSafetyManager.setTeenMode(enabled)
    }

    val authRepository = AuthRepository(application.applicationContext ?: application)
    val authState: StateFlow<AuthState> = authRepository.authState
    val currentFirebaseUserFlow: Flow<FirebaseUser?> = authRepository.authStateFlow()

    private val _authenticatedUid = MutableStateFlow<String?>(Firebase.auth.currentUser?.uid)
    val authenticatedUid: StateFlow<String?> = _authenticatedUid.asStateFlow()

    private var firestoreSyncJob: Job? = null
    private var conversationSyncJob: Job? = null
    private var pendingRegistrationDraft: RegistrationDraft? = authRepository.getSavedRegistrationDraft()

    private val _savedRegistrationDraft = MutableStateFlow(pendingRegistrationDraft)
    val savedRegistrationDraft: StateFlow<RegistrationDraft?> = _savedRegistrationDraft.asStateFlow()

    val savedAccounts: StateFlow<List<UserProfileEntity>> = combine(
        authRepository.deviceSavedAccounts,
        repository.getAllUsers()
    ) { deviceAccounts, roomUsers ->
        val roomById = roomUsers.associateBy { it.id }
        deviceAccounts.map { devAcc ->
            val fresh = roomById[devAcc.id]
            if (fresh != null) {
                devAcc.copy(
                    name = fresh.name.ifBlank { devAcc.name },
                    handle = fresh.handle.ifBlank { devAcc.handle },
                    email = fresh.email.ifBlank { devAcc.email },
                    phone = fresh.phone.ifBlank { devAcc.phone },
                    avatarUrl = fresh.avatarUrl.ifBlank { devAcc.avatarUrl },
                    accountType = fresh.accountType.ifBlank { devAcc.accountType },
                    verificationStatus = fresh.verificationStatus.ifBlank { devAcc.verificationStatus },
                    wilaya = fresh.wilaya.ifBlank { devAcc.wilaya },
                    isProfileCompleted = fresh.isProfileCompleted || devAcc.isProfileCompleted
                )
            } else {
                devAcc
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedAccountProviders: StateFlow<Map<String, String>> = authRepository.deviceAccountProviders

    fun removeSavedAccount(uid: String) {
        authRepository.removeSavedDeviceAccount(uid)
    }

    private val _passwordResetState = MutableStateFlow<PasswordResetUiState>(PasswordResetUiState.Idle)
    val passwordResetState: StateFlow<PasswordResetUiState> = _passwordResetState.asStateFlow()

    val isEmailVerificationPending: StateFlow<Boolean> = authRepository.isEmailVerificationRequired
    val emailVerificationPurpose: StateFlow<String> = authRepository.verificationChallengePurpose

    private val _emailVerificationState = MutableStateFlow<EmailVerificationUiState>(EmailVerificationUiState.Idle)
    val emailVerificationState: StateFlow<EmailVerificationUiState> = _emailVerificationState.asStateFlow()

    fun updateRegistrationDraft(draft: RegistrationDraft) {
        pendingRegistrationDraft = draft
        _savedRegistrationDraft.value = draft
        authRepository.saveRegistrationDraft(draft)
    }

    fun signInWithGoogle(activityContext: Context) {
        pendingRegistrationDraft = null
        _emailVerificationState.value = EmailVerificationUiState.Idle
        viewModelScope.launch {
            authRepository.signInWithGoogle(activityContext)
        }
    }

    fun registerWithGoogle(
        activityContext: Context,
        fullName: String,
        handle: String,
        phone: String,
        wilaya: String
    ) {
        val draft = RegistrationDraft(
            fullName = fullName.trim(),
            handle = handle.trim(),
            phone = phone.trim(),
            wilaya = wilaya.trim()
        )
        pendingRegistrationDraft = draft
        _savedRegistrationDraft.value = draft
        authRepository.saveRegistrationDraft(draft)
        _emailVerificationState.value = EmailVerificationUiState.Idle
        viewModelScope.launch {
            val result = authRepository.signInWithGoogle(activityContext)
            if (result.isFailure) {
                pendingRegistrationDraft = authRepository.getSavedRegistrationDraft()
            }
        }
    }

    fun signInWithIdentifierAndPassword(identifier: String, password: String) {
        val cleanIdentifier = identifier.trim()
        if (cleanIdentifier.isBlank()) {
            authRepository.setAuthError("يرجى إدخال رقم الهاتف أو اسم المستخدم أو البريد الإلكتروني.")
            return
        }
        if (password.isBlank()) {
            authRepository.setAuthError("يرجى إدخال كلمة السر.")
            return
        }
        pendingRegistrationDraft = null
        viewModelScope.launch {
            val isEmail = cleanIdentifier.contains("@") && cleanIdentifier.contains(".")
            val resolvedEmail = if (isEmail) {
                cleanIdentifier
            } else {
                val normId = cleanIdentifier.trimStart('@').lowercase()
                val deviceMatched = authRepository.deviceSavedAccounts.value.firstOrNull { acc ->
                    acc.handle.trimStart('@').equals(normId, ignoreCase = true) ||
                        acc.phone.trim() == cleanIdentifier ||
                        acc.email.equals(cleanIdentifier, ignoreCase = true)
                }
                val matchedUser = deviceMatched
                    ?: repository.userDao.getUserByHandleOnce(cleanIdentifier)
                    ?: repository.userDao.getUserByHandleOnce("@$normId")
                    ?: repository.userDao.getUserByPhoneOnce(cleanIdentifier)
                matchedUser?.email?.trim().orEmpty()
            }

            if (resolvedEmail.isBlank()) {
                _emailVerificationState.value = EmailVerificationUiState.Idle
                authRepository.setAuthError(
                    "لم يتم العثور على بريد إلكتروني مرتبط بهذا المعرف محلياً. أدخل البريد الإلكتروني أو سجّل الدخول بحساب Google."
                )
                return@launch
            }

            _emailVerificationState.value = EmailVerificationUiState.Sending
            val result = authRepository.signInWithEmailAndPassword(resolvedEmail, password)
            if (result.isFailure) {
                _emailVerificationState.value = EmailVerificationUiState.Idle
            } else {
                val dispatchErr = authRepository.lastEmailVerificationDispatchError.value
                _emailVerificationState.value = if (!dispatchErr.isNullOrBlank()) {
                    EmailVerificationUiState.Error(dispatchErr)
                } else {
                    EmailVerificationUiState.Sent(resolvedEmail)
                }
            }
        }
    }

    fun registerWithEmailAndPassword(
        fullName: String,
        handle: String,
        email: String,
        phone: String,
        password: String,
        wilaya: String
    ) {
        val draft = RegistrationDraft(
            fullName = fullName.trim(),
            handle = handle.trim(),
            phone = phone.trim(),
            wilaya = wilaya.trim()
        )
        pendingRegistrationDraft = draft
        _savedRegistrationDraft.value = draft
        authRepository.saveRegistrationDraft(draft)
        _emailVerificationState.value = EmailVerificationUiState.Sending
        viewModelScope.launch {
            val result = authRepository.registerWithEmailAndPassword(fullName, email, password)
            if (result.isFailure) {
                pendingRegistrationDraft = authRepository.getSavedRegistrationDraft()
                _emailVerificationState.value = EmailVerificationUiState.Idle
            } else {
                val dispatchErr = authRepository.lastEmailVerificationDispatchError.value
                _emailVerificationState.value = if (!dispatchErr.isNullOrBlank()) {
                    EmailVerificationUiState.Error(dispatchErr)
                } else {
                    EmailVerificationUiState.Sent(email.trim())
                }
            }
        }
    }

    fun sendPasswordResetEmail(email: String) {
        if (_passwordResetState.value is PasswordResetUiState.Sending) return
        _passwordResetState.value = PasswordResetUiState.Sending
        viewModelScope.launch {
            val result = authRepository.sendPasswordResetEmail(email)
            _passwordResetState.value = result.fold(
                onSuccess = { sentEmail -> PasswordResetUiState.Sent(sentEmail) },
                onFailure = { err ->
                    PasswordResetUiState.Error(
                        err.localizedMessage ?: "تعذر إرسال رمز استعادة كلمة المرور المكون من 6 أرقام"
                    )
                }
            )
        }
    }

    fun verifyPasswordResetCode(codeInput: String) {
        if (_passwordResetState.value is PasswordResetUiState.Sending) return
        _passwordResetState.value = PasswordResetUiState.Sending
        viewModelScope.launch {
            val result = authRepository.verifyPasswordResetActionCode(codeInput)
            _passwordResetState.value = result.fold(
                onSuccess = { verifiedEmail ->
                    PasswordResetUiState.CodeVerified(verifiedEmail, codeInput.filter { it.isDigit() }.take(6))
                },
                onFailure = { err ->
                    PasswordResetUiState.Error(
                        err.localizedMessage ?: "الرمز المكون من 6 أرقام غير صالح"
                    )
                }
            )
        }
    }

    fun confirmPasswordReset(codeOrLink: String, newPassword: String) {
        if (_passwordResetState.value is PasswordResetUiState.Sending) return
        _passwordResetState.value = PasswordResetUiState.Sending
        viewModelScope.launch {
            val result = authRepository.confirmPasswordResetWithCode(codeOrLink, newPassword)
            _passwordResetState.value = result.fold(
                onSuccess = { PasswordResetUiState.ResetCompleted },
                onFailure = { err ->
                    PasswordResetUiState.Error(
                        err.localizedMessage ?: "تعذر تحديث كلمة المرور"
                    )
                }
            )
        }
    }

    fun resetPasswordResetState() {
        _passwordResetState.value = PasswordResetUiState.Idle
    }

    fun sendEmailVerificationCode() {
        if (_emailVerificationState.value is EmailVerificationUiState.Sending) return
        _emailVerificationState.value = EmailVerificationUiState.Sending
        viewModelScope.launch {
            val result = authRepository.sendEmailVerification()
            _emailVerificationState.value = result.fold(
                onSuccess = { sentEmail -> EmailVerificationUiState.Sent(sentEmail) },
                onFailure = { err ->
                    EmailVerificationUiState.Error(
                        err.localizedMessage ?: "تعذر إرسال رمز تأكيد البريد الإلكتروني."
                    )
                }
            )
        }
    }

    fun verifyEmailCode(codeInput: String) {
        if (_emailVerificationState.value is EmailVerificationUiState.Verifying) return
        _emailVerificationState.value = EmailVerificationUiState.Verifying
        viewModelScope.launch {
            val result = authRepository.verifyEmailWithSixDigitCode(codeInput)
            _emailVerificationState.value = result.fold(
                onSuccess = { verified ->
                    if (verified) EmailVerificationUiState.Verified
                    else EmailVerificationUiState.Error("لم يتم تأكيد البريد الإلكتروني بعد.")
                },
                onFailure = { err ->
                    EmailVerificationUiState.Error(
                        err.localizedMessage ?: "رمز التأكيد غير صحيح أو منتهي الصلاحية."
                    )
                }
            )
        }
    }

    fun checkEmailVerification() {
        if (_emailVerificationState.value is EmailVerificationUiState.Verifying) return
        _emailVerificationState.value = EmailVerificationUiState.Verifying
        viewModelScope.launch {
            val result = authRepository.checkEmailVerifiedStatus()
            _emailVerificationState.value = result.fold(
                onSuccess = { verified ->
                    if (verified) {
                        EmailVerificationUiState.Verified
                    } else {
                        EmailVerificationUiState.Error(
                            "لم يتم تأكيد البريد الإلكتروني بعد. افتح الرسالة في بريدك أو أدخل الرمز المكون من 6 أرقام."
                        )
                    }
                },
                onFailure = { err ->
                    EmailVerificationUiState.Error(
                        err.localizedMessage ?: "تعذر التحقق من حالة البريد الإلكتروني."
                    )
                }
            )
        }
    }

    fun cancelEmailVerification(activityContext: Context = getApplication()) {
        _emailVerificationState.value = EmailVerificationUiState.Idle
        signOut(activityContext)
    }

    fun attemptAutoSignIn(activityContext: Context) {
        viewModelScope.launch {
            authRepository.attemptAutoSignIn(activityContext)
        }
    }

    fun clearAuthError() {
        authRepository.clearError()
    }

    fun signOut(activityContext: Context = getApplication()) {
        viewModelScope.launch {
            // Clear outgoing typing status and cancel all Firestore snapshot listeners BEFORE Firebase.auth.signOut()
            typingIdleJob?.cancel()
            typingIdleJob = null
            if (lastTypingState && !lastTypingPeerId.isNullOrBlank()) {
                val peerId = lastTypingPeerId!!
                lastTypingState = false
                lastTypingSentAt = 0L
                lastTypingPeerId = null
                try {
                    firestoreService.setTypingStatus(peerId, false)
                } catch (_: Exception) {}
            }
            _typingPeersTimestamps.value = emptyMap()
            conversationSyncJob?.cancel()
            conversationSyncJob = null
            firestoreSyncJob?.cancel()
            firestoreSyncJob = null
            LitproBackgroundSyncService.stop(getApplication())
            voiceRoomService.setTokenRefreshHandler(null)
            voiceRoomService.leaveChannel()
            _authenticatedUid.value = null
            selectedPeer.value = null
            selectedTab.value = 0
            lastPurgeCount.value = 0
            activeRoom.value = null
            isMicMuted.value = true
            isHandRaised.value = false
            raisedHands.value = emptyList()
            stageSpeakers.value = emptyList()
            roomMessages.value = emptyList()
            _voiceRoomError.value = null
            _activeVideoCall.value = null
            _incomingVideoCall.value = null
            _storeOrders.value = emptyList()
            _userSubscription.value = null
            _isAdmin.value = false
            _moderationReports.value = emptyList()
            _transportAccounts.value = emptyList()
            _myTransportRides.value = emptyList()
            _openTransportRides.value = emptyList()
            _groups.value = emptyList()
            _activeGroupId.value = null
            _dailySnaps.value = emptyList()
            _locallyViewedSnapIds.value = emptySet()
            _localSnapReactions.value = emptyMap()
            _passwordResetState.value = PasswordResetUiState.Idle
            _emailVerificationState.value = EmailVerificationUiState.Idle
            sentLikeNotificationPostIds.clear()
            lastProfileVisitSentAtMs.clear()
            repository.clearSessionStateOnSignOut()
            repository.clearLocalMessagesOnSignOut()
            authRepository.signOut(activityContext)
        }
    }

    fun toggleTheme(systemInDark: Boolean = false) {
        ThemeManager.toggleTheme(getApplication(), systemInDark)
    }

    fun setThemeMode(mode: AppThemeMode) {
        ThemeManager.setThemeMode(mode, getApplication())
    }

    val lastPurgeCount = MutableStateFlow(0)
    val ttlCleanupStatus = MutableStateFlow("24h TTL WorkManager: Active")

    // Active Voice Room Session State (Agora Voice Stage)
    val voiceRoomService = VoiceRoomService.getInstance(application)
    val activeRoom = MutableStateFlow<VoiceRoomEntity?>(null)
    val isMicMuted = MutableStateFlow(true)
    val isHandRaised = MutableStateFlow(false)
    val raisedHands = MutableStateFlow<List<String>>(emptyList())
    val stageSpeakers = MutableStateFlow<List<Triple<String, String, Boolean>>>(emptyList())
    val roomMessages = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val investmentSignalsCount = MutableStateFlow(0)
    val isSpeakerphoneEnabled: StateFlow<Boolean> = voiceRoomService.isSpeakerphoneEnabled
    val activeSpeakingUids: StateFlow<Set<Int>> = voiceRoomService.activeSpeakingUids
    val speakerVolumes: StateFlow<Map<Int, Int>> = voiceRoomService.speakerVolumes
    val isBroadcaster: StateFlow<Boolean> = voiceRoomService.isBroadcaster
    val voiceRoomRemoteUsers: StateFlow<Set<Int>> = voiceRoomService.remoteUsers
    private val _voiceRoomError = MutableStateFlow<String?>(null)
    val voiceRoomError: StateFlow<String?> = combine(
        _voiceRoomError,
        voiceRoomService.lastError
    ) { localErr, serviceErr ->
        localErr ?: serviceErr
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Active Chat State
    val selectedPeer = MutableStateFlow<UserProfileEntity?>(null)
    private val _typingPeersTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    private var typingIdleJob: Job? = null
    private var lastTypingSentAt: Long = 0L
    private var lastTypingPeerId: String? = null
    private var lastTypingState: Boolean = false

    private fun applyDraftToProfile(
        base: UserProfileEntity,
        draft: RegistrationDraft?
    ): UserProfileEntity {
        if (draft == null) return base
        val updatedName = draft.fullName.ifBlank { base.name }
        val rawHandle = draft.handle.ifBlank { base.handle }
        val cleanHandle = when {
            rawHandle.isBlank() -> base.handle
            rawHandle.startsWith("@") -> rawHandle
            else -> "@$rawHandle"
        }
        return base.copy(
            name = updatedName,
            firstName = updatedName.substringBefore(" ").trim().ifBlank { base.firstName },
            lastName = updatedName.substringAfter(" ", "").trim().ifBlank { base.lastName },
            handle = cleanHandle,
            phone = draft.phone.ifBlank { base.phone },
            wilaya = draft.wilaya.ifBlank { base.wilaya },
            lastSyncedAt = System.currentTimeMillis()
        )
    }

    private fun buildFallbackProfile(
        firebaseUser: FirebaseUser,
        draft: RegistrationDraft?
    ): UserProfileEntity {
        val uid = firebaseUser.uid
        val fullName = draft?.fullName?.takeIf { it.isNotBlank() }
            ?: firebaseUser.displayName?.takeIf { it.isNotBlank() }
            ?: firebaseUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "مستخدم litpro"
        val rawHandle = draft?.handle?.takeIf { it.isNotBlank() }
            ?: (firebaseUser.email?.substringBefore("@")
                ?: fullName.lowercase().replace(Regex("[^a-z0-9_]"), ""))
                .ifBlank { "litpro_${uid.take(6)}" }
        val cleanHandle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
        return UserProfileEntity(
            id = uid,
            name = fullName,
            firstName = fullName.substringBefore(" ").trim(),
            lastName = fullName.substringAfter(" ", "").trim(),
            handle = cleanHandle,
            accountType = "STANDARD",
            verificationStatus = "UNVERIFIED",
            wilaya = draft?.wilaya?.takeIf { it.isNotBlank() } ?: "الجزائر (16)",
            bio = "",
            avatarUrl = firebaseUser.photoUrl?.toString().orEmpty(),
            email = firebaseUser.email.orEmpty(),
            phone = draft?.phone?.takeIf { it.isNotBlank() } ?: firebaseUser.phoneNumber.orEmpty(),
            isProfileCompleted = false,
            lastSyncedAt = System.currentTimeMillis()
        )
    }

    fun retryProfileSync() {
        val firebaseUser = Firebase.auth.currentUser ?: return
        _authenticatedUid.value = firebaseUser.uid
        startAuthenticatedFirestoreSync(firebaseUser)
    }

    private fun startAuthenticatedFirestoreSync(firebaseUser: FirebaseUser) {
        firestoreSyncJob?.cancel()
        val uid = firebaseUser.uid

        firestoreSyncJob = viewModelScope.launch {
            // 1. Ensure a local Room profile exists immediately so UI never blocks on an infinite spinner
            try {
                val draft = pendingRegistrationDraft ?: authRepository.getSavedRegistrationDraft()
                val localExisting = repository.userDao.getUserByIdOnce(uid)

                if (localExisting == null) {
                    repository.userDao.insertUser(buildFallbackProfile(firebaseUser, draft))
                } else if (draft != null) {
                    repository.userDao.insertUser(applyDraftToProfile(localExisting, draft))
                }

                val currentLocal = repository.userDao.getUserByIdOnce(uid) ?: localExisting
                val fetchResult = withTimeoutOrNull(8_000L) {
                    firestoreService.fetchPrivateUserProfileResult(uid)
                } ?: PrivateProfileFetchResult.Error(java.util.concurrent.TimeoutException("انتهت مهلة الاتصال بالخادم"))

                when (fetchResult) {
                    is PrivateProfileFetchResult.Found -> {
                        val mergedWithLocal = AppRepository.mergeAccountsPreservingData(
                            local = currentLocal,
                            remote = fetchResult.profile,
                            isRemotePublicOnly = false
                        )
                        val finalProfile = applyDraftToProfile(mergedWithLocal, draft).copy(
                            email = mergedWithLocal.email.ifBlank { firebaseUser.email.orEmpty() },
                            lastSyncedAt = System.currentTimeMillis()
                        )
                        repository.userDao.insertUser(finalProfile)
                        authRepository.recordDeviceSignedInAccount(finalProfile)
                        if (draft != null || (currentLocal != null && currentLocal.isProfileCompleted && !fetchResult.profile.isProfileCompleted)) {
                            firestoreService.saveUserProfile(finalProfile)
                        }
                        pendingRegistrationDraft = null
                        _savedRegistrationDraft.value = null
                        authRepository.clearRegistrationDraft()
                    }

                    is PrivateProfileFetchResult.NotFound -> {
                        val toPersist = if (currentLocal != null) {
                            applyDraftToProfile(currentLocal, draft).copy(
                                email = currentLocal.email.ifBlank { firebaseUser.email.orEmpty() },
                                lastSyncedAt = System.currentTimeMillis()
                            )
                        } else {
                            buildFallbackProfile(firebaseUser, draft)
                        }
                        repository.userDao.insertUser(toPersist)
                        authRepository.recordDeviceSignedInAccount(toPersist)
                        firestoreService.saveUserProfile(toPersist)
                        pendingRegistrationDraft = null
                        _savedRegistrationDraft.value = null
                        authRepository.clearRegistrationDraft()
                    }

                    is PrivateProfileFetchResult.Error -> {
                        // Offline or transient Firestore failure: preserve local Room account cleanly
                        if (currentLocal != null) {
                            val preserved = applyDraftToProfile(currentLocal, draft).copy(
                                lastSyncedAt = System.currentTimeMillis()
                            )
                            repository.userDao.insertUser(preserved)
                        } else {
                            repository.userDao.insertUser(buildFallbackProfile(firebaseUser, draft))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("MainViewModel", "Failed initial user profile sync: ${e.message}")
            }

            // 2. Private Owner Profile Listener (non-destructive merge preserves local completion/fields)
            launch {
                firestoreService.observeUserProfile(uid).collect { privateProfile ->
                    if (privateProfile != null) {
                        val localExisting = repository.userDao.getUserByIdOnce(uid)
                        val merged = AppRepository.mergeAccountsPreservingData(
                            local = localExisting,
                            remote = privateProfile,
                            isRemotePublicOnly = false
                        )
                        repository.userDao.insertUser(merged)
                        authRepository.recordDeviceSignedInAccount(merged)
                        if (merged.wholesaleStatus == "PENDING_REVIEW" &&
                            merged.wholesaleActivationAt > 0L &&
                            System.currentTimeMillis() >= merged.wholesaleActivationAt
                        ) {
                            repository.finalizeWholesaleActivationIfReady(merged)
                        }
                    }
                }
            }

            // 3. Discoverable Public Users Directory Listener (preserves PII/completion of locally saved accounts)
            launch {
                firestoreService.observeAllUsers().collect { remoteUsers ->
                    remoteUsers.forEach { remote ->
                        if (remote.id != uid) {
                            val existingLocal = repository.userDao.getUserByIdOnce(remote.id)
                            val merged = AppRepository.mergeAccountsPreservingData(
                                local = existingLocal,
                                remote = remote,
                                isRemotePublicOnly = true
                            )
                            repository.userDao.insertUser(merged)
                        }
                    }
                }
            }

            // 4. Online Public Social & Business Feed Listener + One-shot Free Firestore Seeding/Fetch
            launch {
                try {
                    val meNow = repository.userDao.getUserByIdOnce(uid)
                        ?: UserProfileEntity(id = uid, name = "فريق litpro", handle = "@litpro_dz")
                    val seeded = firestoreService.seedFreeStarterPublicPostsIfEmpty(meNow)
                    if (seeded.isNotEmpty()) {
                        repository.socialFeedDao.insertPosts(seeded)
                    }
                    repository.refreshPublicPosts()
                    feedRefreshSignal.value += 1
                } catch (e: Exception) {
                    Log.w("MainViewModel", "Starter public posts sync error: ${e.message}")
                }
            }
            launch {
                FcmTokenSyncHelper.syncTokenIfEligible(getApplication(), uid)
            }
            launch {
                firestoreService.observePosts().collect { remotePosts ->
                    if (remotePosts.isNotEmpty()) {
                        val mergedPosts = remotePosts.map { remote ->
                            val existing = repository.socialFeedDao.getPostById(remote.id)
                            if (existing != null) {
                                remote.copy(
                                    isLiked = existing.isLiked,
                                    videoUrl = remote.videoUrl.ifBlank { existing.videoUrl },
                                    imageUrl = remote.imageUrl.ifBlank { existing.imageUrl },
                                    thumbnailUrl = remote.thumbnailUrl.ifBlank { existing.thumbnailUrl },
                                    audioUrl = remote.audioUrl.ifBlank { existing.audioUrl }
                                )
                            } else {
                                remote
                            }
                        }
                        repository.socialFeedDao.insertPosts(mergedPosts)
                        feedRefreshSignal.value += 1
                    }
                }
            }

            // 5. Online 24-Hour Ephemeral Stories Listener
            launch {
                firestoreService.observeActiveStories().collect { remoteStories ->
                    repository.syncRemoteStories(remoteStories)
                }
            }

            // 6. Online Encrypted Ephemeral Messages Listener
            launch {
                firestoreService.observeAllUserMessages(uid).collect { remoteMessages ->
                    if (remoteMessages.isNotEmpty()) {
                        repository.messageDao.insertMessages(remoteMessages)
                    }
                }
            }

            // 7. Online Live Voice Rooms Listener
            launch {
                firestoreService.observeVoiceRooms().collect { remoteRooms ->
                    if (remoteRooms.isNotEmpty()) {
                        repository.voiceRoomDao.insertRooms(remoteRooms)
                    }
                }
            }

            // 8. Online Verified Wholesale Marketplace Products Listener
            launch {
                firestoreService.observeWholesaleProducts().collect { remoteProducts ->
                    val existingLocal = repository.wholesaleProductDao.observeAllProducts().firstOrNull().orEmpty()
                    val savedIds = existingLocal.filter { it.isSaved }.map { it.id }.toSet()
                    repository.wholesaleProductDao.clearAllProducts()
                    if (remoteProducts.isNotEmpty()) {
                        val merged = remoteProducts.map { prod ->
                            prod.copy(isSaved = savedIds.contains(prod.id))
                        }
                        repository.wholesaleProductDao.insertProducts(merged)
                    }
                }
            }

            // 9. Periodic 10-Second Profile, Story, Friend & Message Sync
            launch {
                while (isActive) {
                    delay(10_000L)
                    repository.refreshPublicUsersAndMessages(uid)
                }
            }

            // 10. Real-time Incoming Chat Typing Indicators
            launch {
                firestoreService.observeIncomingTypingPeers(uid).collect { activeTypingMap ->
                    _typingPeersTimestamps.value = activeTypingMap
                }
            }

            // 11. Real-time Owner Saved / Bookmarked Posts Sync
            launch {
                firestoreService.observeSavedPostIds(uid).collect { remoteSavedIds ->
                    repository.syncSavedPostIds(uid, remoteSavedIds)
                }
            }

            // 12. Real-time Follows & Followers Sync
            launch {
                firestoreService.observeFollowingIds(uid).collect { following ->
                    repository.syncFollowingIds(following)
                }
            }
            launch {
                firestoreService.observeFollowerIds(uid).collect { followers ->
                    repository.syncFollowersIds(followers)
                }
            }

            // 13. Real-time Friend Requests Sync
            launch {
                firestoreService.observeIncomingFriendRequests(uid).collect { incoming ->
                    repository.syncIncomingFriendRequests(incoming)
                }
            }
            launch {
                firestoreService.observeSentFriendRequests(uid).collect { sent ->
                    repository.syncSentFriendRequests(sent)
                }
            }

            // 14. Real-time 1-to-1 Video Calls Signaling Sync
            launch {
                firestoreService.observeVideoCalls(uid).collect { calls ->
                    val currentActive = _activeVideoCall.value
                    if (currentActive != null) {
                        val updated = calls.firstOrNull { it.callId == currentActive.callId }
                        if (updated == null || updated.status in setOf("DECLINED", "ENDED")) {
                            ringTimeoutJob?.cancel()
                            ringTimeoutJob = null
                            joinedVideoCallId = null
                            joinInProgressCallId = null
                            CallLifecycleService.stop(getApplication())
                            voiceRoomService.destroy()
                            _activeVideoCall.value = null
                        } else if (updated.status == "MISSED") {
                            ringTimeoutJob?.cancel()
                            ringTimeoutJob = null
                            joinedVideoCallId = null
                            joinInProgressCallId = null
                            CallLifecycleService.stop(getApplication())
                            voiceRoomService.destroy()
                            _activeVideoCall.value = updated
                        } else {
                            if (updated.status == "CONNECTED") {
                                ringTimeoutJob?.cancel()
                                ringTimeoutJob = null
                            }
                            _activeVideoCall.value = updated
                        }
                    }
                    val incomingRinging = calls.firstOrNull {
                        it.calleeId == uid && it.status == "RINGING" && _activeVideoCall.value?.callId != it.callId
                    }
                    _incomingVideoCall.value = incomingRinging
                }
            }

            // 15. Real-time In-App Store Orders Sync
            launch {
                firestoreService.observeUserOrders(uid).collect { orders ->
                    _storeOrders.value = orders
                }
            }

            // 16. Real-time Premium Subscription Sync
            launch {
                firestoreService.observeSubscription(uid).collect { sub ->
                    _userSubscription.value = sub
                }
            }

            // 17. Server-Provisioned Admin Check & Content Moderation Reports Sync
            launch {
                val adminStatus = firestoreService.checkIsAdmin(uid)
                _isAdmin.value = adminStatus
                firestoreService.observeModerationReports(uid, adminStatus).collect { reports ->
                    _moderationReports.value = reports
                }
            }

            // 18. Yassir-Style Transport Accounts & Live Rides Sync
            launch {
                firestoreService.observeTransportAccounts().collect { accounts ->
                    _transportAccounts.value = accounts
                }
            }
            launch {
                firestoreService.observeUserTransportRides(uid).collect { rides ->
                    _myTransportRides.value = rides
                }
            }
            launch {
                firestoreService.observeOpenTransportRides().collect { openRides ->
                    _openTransportRides.value = openRides
                }
            }

            // 19. Community Groups Sync (Leader admission + Admin & Deputy Admin hierarchy)
            launch {
                repository.observeGroups(uid).collect { syncedGroups ->
                    _groups.value = syncedGroups
                }
            }

            // 20. View-Once 24h Daily Snaps Sync (Messages Tray + Emoji Reactions)
            launch {
                repository.observeActiveDailySnaps().collect { syncedSnaps ->
                    _dailySnaps.value = syncedSnaps
                }
            }

            // 21. Real-Time Social Activity Notifications (Likes, Comments, Replies, @Mentions, Profile Visits, Group Additions)
            launch {
                var baselineLoaded = false
                repository.observeActivityNotifications(uid).collect { remoteActivities ->
                    repository.syncRemoteActivityNotifications(uid, remoteActivities)
                    val recentCutoff = System.currentTimeMillis() - 15L * 60_000L
                    remoteActivities.forEach { item ->
                        val isFreshUnread = !item.isRead &&
                            item.targetUserId == uid &&
                            item.actorId != uid &&
                            (baselineLoaded || item.createdAt >= recentCutoff)
                        if (isFreshUnread &&
                            CallNotificationHelper.markEventNotifiedIfNew(getApplication(), "act_${item.notificationId}")
                        ) {
                            CallNotificationHelper.showGenericNotification(
                                context = getApplication(),
                                eventId = item.notificationId,
                                title = item.actorName.ifBlank { "LAIT PRO" },
                                body = item.message
                            )
                        }
                    }
                    baselineLoaded = true
                }
            }
        }
    }

    override fun onCleared() {
        releaseCallResourcesOnAppKill()
        super.onCleared()
        typingIdleJob?.cancel()
        conversationSyncJob?.cancel()
        firestoreSyncJob?.cancel()
        authRepository.cleanup()
    }

    fun triggerManualCleanup(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            try {
                EphemeralCleanupScheduler.schedulePeriodicCleanup(getApplication())
                EphemeralCleanupScheduler.triggerImmediateCleanup(getApplication())
            } catch (_: Exception) {}
            val uid = _authenticatedUid.value.orEmpty()
            val purgedMessages = repository.purgeExpiredMessages(uid)
            val purgedStories = repository.purgeExpiredStories()
            val total = purgedMessages + purgedStories
            lastPurgeCount.value = total
            ttlCleanupStatus.value = if (total > 0) {
                "Cleaned $total expired item(s)"
            } else {
                "24h WorkManager active (0 expired)"
            }
            onDone(total)
        }
    }

    val currentUser: StateFlow<UserProfileEntity?> = _authenticatedUid.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null) else repository.getUser(uid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _activeProfileModeOverride = MutableStateFlow<ProfileMode?>(null)
    val feedContextModeOnly = MutableStateFlow(false)
    private val feedRefreshSignal = MutableStateFlow(0)
    private val commentsRefreshSignal = MutableStateFlow(0)
    private val _activeCommentsPostId = MutableStateFlow<String?>(null)

    val pagedFeedPosts: Flow<PagingData<SocialPostEntity>> = combine(
        _authenticatedUid,
        feedRefreshSignal
    ) { uid, _ -> uid }.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) {
            flowOf(PagingData.empty())
        } else {
            Pager(
                config = PagingConfig(pageSize = 15, enablePlaceholders = false),
                pagingSourceFactory = { FirestorePostsPagingSource(firestoreService) }
            ).flow
        }
    }.cachedIn(viewModelScope)

    val pagedPostComments: Flow<PagingData<PostComment>> = combine(
        _activeCommentsPostId,
        commentsRefreshSignal
    ) { postId, _ -> postId }.flatMapLatest { postId ->
        if (postId.isNullOrBlank()) {
            flowOf(PagingData.empty())
        } else {
            Pager(
                config = PagingConfig(pageSize = 20, enablePlaceholders = false),
                pagingSourceFactory = { FirestoreCommentsPagingSource(firestoreService, postId) }
            ).flow
        }
    }.cachedIn(viewModelScope)

    fun refreshFeedPosts() {
        viewModelScope.launch {
            if (isOnline.value) {
                val uid = _authenticatedUid.value
                if (!uid.isNullOrBlank()) {
                    val meNow = currentUser.value ?: UserProfileEntity(id = uid, name = "فريق litpro")
                    val seeded = firestoreService.seedFreeStarterPublicPostsIfEmpty(meNow)
                    if (seeded.isNotEmpty()) {
                        repository.socialFeedDao.insertPosts(seeded)
                    }
                }
                repository.refreshPublicPosts()
            }
            feedRefreshSignal.value += 1
        }
    }

    fun openCommentsForPost(postId: String) {
        _activeCommentsPostId.value = postId.takeIf { it.isNotBlank() }
    }

    fun closeComments() {
        _activeCommentsPostId.value = null
    }

    val activeProfileMode: StateFlow<ProfileMode> = combine(
        currentUser,
        _activeProfileModeOverride
    ) { user, overrideMode ->
        overrideMode ?: when (user?.accountType) {
            "BUSINESS" -> ProfileMode.BUSINESS
            "INVESTOR" -> ProfileMode.INVESTOR
            else -> ProfileMode.SOCIAL
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileMode.SOCIAL)

    val currentUserProfile: StateFlow<UserProfile> = combine(
        currentUser,
        activeProfileMode
    ) { entity, mode ->
        UserProfile.fromEntity(entity, preferredMode = mode)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfile())

    val allUsers: StateFlow<List<UserProfileEntity>> = repository.getAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceRooms: StateFlow<List<VoiceRoomEntity>> = repository.voiceRooms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPosts: StateFlow<List<SocialPostEntity>> = repository.allPosts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reels: StateFlow<List<SocialPostEntity>> = allPosts
        .map { posts -> posts.filter { it.isReel || it.postType == "REEL" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val postComments: StateFlow<Map<String, List<AppRepository.StoredPostComment>>> = repository.postComments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // 24h lifespan reactive story feed: automatically drops stories older than 24 hours from UI
    val activeStories: StateFlow<List<StoryEntity>> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(10000L)
        }
    }.flatMapLatest { now ->
        repository.activeStories(now)
    }.map { stories ->
        val now = System.currentTimeMillis()
        stories.filter { story ->
            story.expiresAt > now && (now - story.createdAt) < (24 * 3600 * 1000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val contextFilteredPosts: StateFlow<List<SocialPostEntity>> = combine(
        allPosts,
        activeProfileMode,
        feedContextModeOnly
    ) { posts, mode, modeFilterActive ->
        if (!modeFilterActive) {
            posts
        } else if (mode.isBusinessOrInvestor) {
            posts.filter { post ->
                post.isBusinessPost ||
                    post.postType in setOf("PROJECT", "SERVICE", "SERVICE_OFFER", "VOICE_POST")
            }
        } else {
            posts.filter { post ->
                !post.isBusinessPost ||
                    post.postType in setOf("GENERAL", "REEL", "REPOST", "REQUEST")
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val contextFilteredStories: StateFlow<List<StoryEntity>> = combine(
        activeStories,
        activeProfileMode,
        _authenticatedUid,
        repository.incomingFriendRequests,
        repository.sentFriendRequests,
        repository.followingUserIds,
        repository.followersUserIds,
        repository.blockedUserIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val stories = values[0] as List<StoryEntity>
        val mode = values[1] as ProfileMode
        val myUid = values[2] as String?
        @Suppress("UNCHECKED_CAST")
        val incomingReqs = values[3] as List<FriendRequestItem>
        @Suppress("UNCHECKED_CAST")
        val sentReqs = values[4] as List<FriendRequestItem>
        @Suppress("UNCHECKED_CAST")
        val following = values[5] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val followers = values[6] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[7] as Set<String>

        val friendIds = computeMutualFriendIds(
            myUid = myUid,
            incomingFriendRequests = incomingReqs,
            sentFriendRequests = sentReqs,
            followingIds = following,
            followersIds = followers,
            blockedIds = blocked
        )
        filterStoriesForFriends(
            stories = stories,
            friendIds = friendIds,
            targetBusiness = mode.isBusinessOrInvestor
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestKyc: StateFlow<KycSubmissionEntity?> = _authenticatedUid.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null) else repository.getLatestKyc(uid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val craftsmen: StateFlow<List<NearbyCraftsman>> = repository.craftsmen
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectListing>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val jobs: StateFlow<List<JobListing>> = repository.jobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wholesaleProducts: StateFlow<List<WholesaleProductEntity>> = repository.wholesaleProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun requestWholesaleActivation(
        storeName: String,
        licenseNumber: String,
        phone: String,
        wilaya: String,
        onResult: (Result<UserProfileEntity>) -> Unit = {}
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val result = repository.requestWholesaleActivation(me, storeName, licenseNumber, phone, wilaya)
            onResult(result)
        }
    }

    fun publishWholesaleProduct(
        product: WholesaleProductEntity,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val me = currentUser.value
        val now = System.currentTimeMillis()
        val isActivated = me != null && (
            me.wholesaleStatus == "ACTIVATED" ||
                (me.wholesaleStatus == "PENDING_REVIEW" && me.wholesaleActivationAt > 0L && now >= me.wholesaleActivationAt)
            )
        if (!isActivated) {
            onResult(Result.failure(IllegalStateException("يجب تفعيل حساب التاجر (يستغرق يومين بعد الطلب) قبل نشر أي منتج في سوق الجملة.")))
            return
        }
        viewModelScope.launch {
            if (me!!.wholesaleStatus == "PENDING_REVIEW") {
                repository.finalizeWholesaleActivationIfReady(me)
            }
            val signedProduct = product.copy(
                sellerId = me.id,
                sellerName = me.name.ifBlank { product.sellerName },
                sellerHandle = me.handle.ifBlank { product.sellerHandle },
                sellerAvatar = me.avatarUrl,
                isVerifiedStore = true
            )
            val result = repository.publishWholesaleProduct(signedProduct)
            onResult(result)
        }
    }

    fun deleteWholesaleProduct(productId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteWholesaleProduct(productId)
            onResult(result)
        }
    }

    fun toggleWholesaleProductSaved(productId: String, currentSaved: Boolean) {
        viewModelScope.launch {
            repository.toggleWholesaleProductSaved(productId, currentSaved)
        }
    }

    val reviews: StateFlow<List<WorkerReview>> = repository.reviews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val portfolioItems: StateFlow<List<PortfolioItem>> = repository.portfolioItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<AppNotification>> = repository.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun markNotificationRead(id: String) {
        repository.markNotificationRead(id)
        if (id.startsWith("act_")) {
            viewModelScope.launch {
                repository.markRemoteActivityNotificationRead(id)
            }
        }
    }

    fun markAllNotificationsRead() {
        repository.markAllNotificationsRead()
        val uid = _authenticatedUid.value
        if (!uid.isNullOrBlank()) {
            viewModelScope.launch {
                repository.markAllRemoteActivityNotificationsRead(uid)
            }
        }
    }

    val followingUserIds: StateFlow<Set<String>> = repository.followingUserIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val followersUserIds: StateFlow<Set<String>> = repository.followersUserIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val incomingFriendRequests: StateFlow<List<FriendRequestItem>> = repository.incomingFriendRequests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sentFriendRequests: StateFlow<List<FriendRequestItem>> = repository.sentFriendRequests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedUserIds: StateFlow<Set<String>> = repository.blockedUserIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // Dynamic online friend suggestions built from real discoverable users in Firestore
    val friendSuggestions: StateFlow<List<FriendSuggestion>> = combine(
        repository.getAllUsers(),
        _authenticatedUid,
        followingUserIds,
        sentFriendRequests,
        blockedUserIds,
        repository.dismissedSuggestionIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val users = values[0] as List<UserProfileEntity>
        val myUid = values[1] as String?
        @Suppress("UNCHECKED_CAST")
        val following = values[2] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val sentReqs = values[3] as List<FriendRequestItem>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[4] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val dismissed = values[5] as Set<String>

        val pendingOrAcceptedIds = sentReqs.associateBy { it.receiverId }
        users.filter { u ->
            u.id != myUid &&
                u.id.isNotBlank() &&
                !blocked.contains(u.id) &&
                !dismissed.contains(u.id) &&
                !following.contains(u.id) &&
                pendingOrAcceptedIds[u.id]?.status != "ACCEPTED" &&
                pendingOrAcceptedIds[u.id]?.status != "DECLINED"
        }.take(20).map { u ->
            val req = pendingOrAcceptedIds[u.id]
            FriendSuggestion(
                id = u.id,
                name = u.name.ifBlank { "مستخدم litpro" },
                handle = u.handle.ifBlank { "@litpro_${u.id.take(5)}" },
                headline = u.companyName.ifBlank { u.bio.ifBlank { "عضو على شبكة litpro" } },
                wilaya = u.wilaya.ifBlank { "الجزائر (16)" },
                mutualFriendsCount = 0,
                avatarUrl = u.avatarUrl,
                isFriendRequested = req?.status == "PENDING",
                isFollowing = following.contains(u.id)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggleFriendRequest(userId: String) {
        val me = currentUser.value ?: return
        val existingSent = sentFriendRequests.value.firstOrNull { it.receiverId == userId }
        viewModelScope.launch {
            if (existingSent != null && existingSent.status == "PENDING") {
                repository.cancelFriendRequest(existingSent.id)
            } else {
                val target = allUsers.value.firstOrNull { it.id == userId }
                    ?: UserProfileEntity(id = userId, name = "مستخدم litpro")
                repository.sendFriendRequest(me, target)
            }
        }
    }

    fun acceptFriendRequest(request: FriendRequestItem, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.respondToFriendRequest(request, accept = true)
            onResult(res)
        }
    }

    fun declineFriendRequest(request: FriendRequestItem, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.respondToFriendRequest(request, accept = false)
            onResult(res)
        }
    }

    fun cancelFriendRequest(requestId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.cancelFriendRequest(requestId)
            onResult(res)
        }
    }

    fun dismissFriendSuggestion(userId: String) {
        repository.dismissFriendSuggestion(userId)
    }

    // 1-to-1 Video Calls State & Actions
    private val _activeVideoCall = MutableStateFlow<VideoCallSession?>(null)
    val activeVideoCall: StateFlow<VideoCallSession?> = _activeVideoCall.asStateFlow()

    private val _incomingVideoCall = MutableStateFlow<VideoCallSession?>(null)
    val incomingVideoCall: StateFlow<VideoCallSession?> = _incomingVideoCall.asStateFlow()

    private val _isCallMicMuted = MutableStateFlow(false)
    val isCallMicMuted: StateFlow<Boolean> = _isCallMicMuted.asStateFlow()

    private val _isCallCameraOn = MutableStateFlow(true)
    val isCallCameraOn: StateFlow<Boolean> = _isCallCameraOn.asStateFlow()

    private val _videoCallError = MutableStateFlow<String?>(null)
    val videoCallError: StateFlow<String?> = _videoCallError.asStateFlow()

    val remoteVideoUid: StateFlow<Int?> = voiceRoomService.remoteVideoUid
    val isRemoteVideoEnabled: StateFlow<Boolean> = voiceRoomService.isRemoteVideoEnabled

    private var ringTimeoutJob: Job? = null
    private var joinedVideoCallId: String? = null
    private var joinInProgressCallId: String? = null

    // In-App E-Commerce Store Cart & Orders
    val cartItems: StateFlow<List<CartItem>> = repository.cartItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storeOrders = MutableStateFlow<List<StoreOrder>>(emptyList())
    val storeOrders: StateFlow<List<StoreOrder>> = _storeOrders.asStateFlow()

    // Premium Subscriptions
    private val _userSubscription = MutableStateFlow<UserSubscription?>(null)
    val userSubscription: StateFlow<UserSubscription?> = _userSubscription.asStateFlow()

    // Admin & Content Moderation
    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _moderationReports = MutableStateFlow<List<ModerationReport>>(emptyList())
    val moderationReports: StateFlow<List<ModerationReport>> = _moderationReports.asStateFlow()

    // Yassir-Style Transport & Ride-Hailing
    private val _transportAccounts = MutableStateFlow<List<TransportAccount>>(emptyList())
    val transportAccounts: StateFlow<List<TransportAccount>> = _transportAccounts.asStateFlow()

    val myTransportAccount: StateFlow<TransportAccount?> = combine(
        _authenticatedUid,
        _transportAccounts
    ) { uid, accounts ->
        if (uid.isNullOrBlank()) null else accounts.firstOrNull { it.userId == uid }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _myTransportRides = MutableStateFlow<List<TransportRide>>(emptyList())
    val myTransportRides: StateFlow<List<TransportRide>> = _myTransportRides.asStateFlow()

    private val _openTransportRides = MutableStateFlow<List<TransportRide>>(emptyList())
    val openTransportRides: StateFlow<List<TransportRide>> = _openTransportRides.asStateFlow()

    // Community Groups & Hierarchy
    private val _groups = MutableStateFlow<List<GroupChat>>(emptyList())
    val groups: StateFlow<List<GroupChat>> = _groups.asStateFlow()

    private val _activeGroupId = MutableStateFlow<String?>(null)
    val activeGroup: StateFlow<GroupChat?> = combine(
        _activeGroupId,
        _groups
    ) { activeId, list ->
        if (activeId.isNullOrBlank()) null else list.firstOrNull { it.groupId == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeGroupMessages: StateFlow<List<GroupMessage>> = combine(
        _authenticatedUid,
        _activeGroupId
    ) { uid, gid -> uid to gid }.flatMapLatest { (uid, gid) ->
        if (uid.isNullOrBlank() || gid.isNullOrBlank()) flowOf(emptyList())
        else repository.observeGroupMessages(gid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // View-Once 24h Daily Snaps
    private val _dailySnaps = MutableStateFlow<List<DailySnap>>(emptyList())
    private val _locallyViewedSnapIds = MutableStateFlow<Set<String>>(emptySet())
    private val _localSnapReactions = MutableStateFlow<Map<String, String>>(emptyMap())

    val dailySnaps: StateFlow<List<DailySnap>> = combine(
        _dailySnaps,
        _locallyViewedSnapIds,
        _localSnapReactions,
        _authenticatedUid
    ) { remoteSnaps, localViewed, localReactions, uid ->
        val now = System.currentTimeMillis()
        remoteSnaps
            .filter { !it.isExpired(now) }
            .map { snap ->
                val mergedViewed = if (!uid.isNullOrBlank() && localViewed.contains(snap.snapId) && !snap.viewedByIds.contains(uid)) {
                    snap.viewedByIds + uid
                } else {
                    snap.viewedByIds
                }
                val optimisticEmoji = localReactions[snap.snapId]
                val mergedReactions = if (!uid.isNullOrBlank() && !optimisticEmoji.isNullOrBlank()) {
                    snap.reactions + (uid to optimisticEmoji)
                } else {
                    snap.reactions
                }
                snap.copy(viewedByIds = mergedViewed, reactions = mergedReactions)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedPostIds: StateFlow<Set<String>> = _authenticatedUid.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptySet()) else repository.observeSavedPostIds(uid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun toggleSavePost(postId: String) {
        val uid = _authenticatedUid.value ?: return
        if (postId.isBlank()) return
        viewModelScope.launch {
            repository.toggleSavedPost(uid, postId)
        }
    }

    fun updateAvatarUrl(userId: String, avatarUrl: String) {
        viewModelScope.launch {
            repository.updateAvatarUrl(userId, avatarUrl)
            repository.userDao.getUserByIdOnce(userId)?.let { updated ->
                authRepository.recordDeviceSignedInAccount(updated)
            }
        }
    }

    // UI Navigation State: 0: Home, 1: Jobs & Projects, 2: Messages, 3: Profile, 4: Search
    val selectedTab = MutableStateFlow(0)
    val homeSubTab = MutableStateFlow("ALL")

    val searchQuery = MutableStateFlow("")
    val searchProfessionFilter = MutableStateFlow("الكل")
    val searchWilayaFilter = MutableStateFlow("كل الولايات (58 ولاية)")

    val allActiveMessages: StateFlow<List<EphemeralMessageEntity>> = _authenticatedUid
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(emptyList())
            else repository.getUserMessageHistory(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentConversation: StateFlow<List<EphemeralMessageEntity>> = combine(
        _authenticatedUid,
        selectedPeer
    ) { uid, peer -> uid to peer }.flatMapLatest { (uid, peer) ->
        if (uid.isNullOrBlank() || peer == null) flowOf(emptyList())
        else repository.getMessages(uid, peer.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val typingPeerIds: StateFlow<Set<String>> = _typingPeersTimestamps.flatMapLatest { activeMap ->
        if (activeMap.isEmpty()) {
            flowOf(emptySet())
        } else {
            flow {
                while (true) {
                    val now = System.currentTimeMillis()
                    val fresh = activeMap.filterValues { updatedAt ->
                        updatedAt <= 0L || (now - updatedAt) < TYPING_STALE_TIMEOUT_MS
                    }.keys
                    emit(fresh)
                    if (fresh.isEmpty()) break
                    delay(2000L)
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val isPeerTyping: StateFlow<String?> = combine(
        typingPeerIds,
        selectedPeer
    ) { typingIds, peer ->
        if (peer != null && typingIds.contains(peer.id)) peer.id else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val sentLikeNotificationPostIds = mutableSetOf<String>()
    private val lastProfileVisitSentAtMs = mutableMapOf<String, Long>()

    init {
        viewModelScope.launch {
            repository.seedDatabaseIfEmpty()
            repository.purgeExpiredMessages()
            repository.purgeExpiredStories()
        }

        // Strict Auth-Gated & Email-Verification-Gated Real-Time Cloud Firestore Sync Lifecycle
        viewModelScope.launch {
            combine(
                authRepository.authStateFlow(),
                authRepository.isEmailVerificationRequired
            ) { firebaseUser, verificationRequired ->
                firebaseUser to verificationRequired
            }.collect { (firebaseUser, verificationRequired) ->
                if (firebaseUser == null || verificationRequired) {
                    typingIdleJob?.cancel()
                    typingIdleJob = null
                    _typingPeersTimestamps.value = emptyMap()
                    conversationSyncJob?.cancel()
                    conversationSyncJob = null
                    firestoreSyncJob?.cancel()
                    firestoreSyncJob = null
                    LitproBackgroundSyncService.stop(getApplication())
                    if (firebaseUser == null) {
                        _authenticatedUid.value = null
                        selectedPeer.value = null
                        selectedTab.value = 0
                        lastPurgeCount.value = 0
                        activeRoom.value = null
                        isMicMuted.value = true
                        isHandRaised.value = false
                        raisedHands.value = emptyList()
                        stageSpeakers.value = emptyList()
                        roomMessages.value = emptyList()
                        _voiceRoomError.value = null
                        _activeVideoCall.value = null
                        _incomingVideoCall.value = null
                        _storeOrders.value = emptyList()
                        _userSubscription.value = null
                        _isAdmin.value = false
                        _moderationReports.value = emptyList()
                        _transportAccounts.value = emptyList()
                        _myTransportRides.value = emptyList()
                        _openTransportRides.value = emptyList()
                        _groups.value = emptyList()
                        _activeGroupId.value = null
                        _dailySnaps.value = emptyList()
                        _locallyViewedSnapIds.value = emptySet()
                        _localSnapReactions.value = emptyMap()
                        sentLikeNotificationPostIds.clear()
                        lastProfileVisitSentAtMs.clear()
                        repository.clearSessionStateOnSignOut()
                    }
                } else {
                    val previousUid = _authenticatedUid.value
                    if (previousUid != firebaseUser.uid || firestoreSyncJob?.isActive != true) {
                        if (previousUid != null && previousUid != firebaseUser.uid) {
                            typingIdleJob?.cancel()
                            typingIdleJob = null
                            _typingPeersTimestamps.value = emptyMap()
                            conversationSyncJob?.cancel()
                            conversationSyncJob = null
                            selectedPeer.value = null
                            selectedTab.value = 0
                            lastPurgeCount.value = 0
                            activeRoom.value = null
                            isMicMuted.value = true
                            isHandRaised.value = false
                            raisedHands.value = emptyList()
                            stageSpeakers.value = emptyList()
                            roomMessages.value = emptyList()
                            _voiceRoomError.value = null
                            _activeVideoCall.value = null
                            _incomingVideoCall.value = null
                            _storeOrders.value = emptyList()
                            _userSubscription.value = null
                            _isAdmin.value = false
                            _moderationReports.value = emptyList()
                            _transportAccounts.value = emptyList()
                            _myTransportRides.value = emptyList()
                            _openTransportRides.value = emptyList()
                            _groups.value = emptyList()
                            _activeGroupId.value = null
                            _dailySnaps.value = emptyList()
                            _locallyViewedSnapIds.value = emptySet()
                            _localSnapReactions.value = emptyMap()
                            sentLikeNotificationPostIds.clear()
                            lastProfileVisitSentAtMs.clear()
                            repository.clearSessionStateOnSignOut()
                        }
                        repository.isolateMessagesForUser(firebaseUser.uid)
                        _authenticatedUid.value = firebaseUser.uid
                        startAuthenticatedFirestoreSync(firebaseUser)
                        com.example.worker.BackgroundNotificationScheduler.triggerImmediateSync(getApplication())
                    }
                }
            }
        }

        // Real-time Firestore Read Receipt Listener
        viewModelScope.launch {
            repository.realtimeReadReceiptUpdates.collect { event ->
                if (event.isRead && _authenticatedUid.value != null) {
                    val readTime = event.readAt ?: System.currentTimeMillis()
                    repository.messageDao.markAsRead(event.messageId, readTime)
                }
            }
        }

        // Real-time Instagram-style Message & Reaction Notification Sync
        viewModelScope.launch {
            combine(
                allActiveMessages,
                allUsers,
                _authenticatedUid
            ) { messages, users, uid ->
                Triple(uid, messages, users)
            }.collect { (uid, messages, users) ->
                if (!uid.isNullOrBlank()) {
                    repository.syncMessageNotifications(uid, messages, users)
                }
            }
        }

        // Real-time Daily Snap Reaction Notification Sync
        viewModelScope.launch {
            combine(
                _dailySnaps,
                allUsers,
                _authenticatedUid
            ) { snaps, users, uid ->
                Triple(uid, snaps, users)
            }.collect { (uid, snaps, users) ->
                if (!uid.isNullOrBlank()) {
                    repository.syncDailySnapReactionNotifications(uid, snaps, users)
                }
            }
        }

        // Real-time New Follower Notification Sync
        viewModelScope.launch {
            combine(
                repository.followersUserIds,
                allUsers,
                _authenticatedUid
            ) { followers, users, uid ->
                Triple(uid, followers, users)
            }.collect { (uid, followers, users) ->
                if (!uid.isNullOrBlank()) {
                    repository.syncFollowerNotifications(uid, followers, users)
                }
            }
        }

        // Real-time Comments & Threaded Replies Sync for currently opened post
        viewModelScope.launch {
            combine(
                _authenticatedUid,
                _activeCommentsPostId
            ) { uid, postId -> uid to postId }
                .flatMapLatest { (uid, postId) ->
                    if (uid.isNullOrBlank() || postId.isNullOrBlank()) {
                        flowOf<Pair<String, List<PostComment>>?>(null)
                    } else {
                        firestoreService.observePostComments(postId)
                            .map { remoteComments -> postId to remoteComments }
                    }
                }
                .collect { payload ->
                    if (payload != null) {
                        val (postId, remoteComments) = payload
                        repository.syncRemotePostComments(postId, remoteComments)
                        val uid = _authenticatedUid.value.orEmpty()
                        val postAuthorId = allPosts.value.firstOrNull { it.id == postId }?.authorId.orEmpty()
                        repository.notifyIncomingCommentsIfOwnPost(uid, postAuthorId, postId, remoteComments)
                    }
                }
        }

        // Periodic background cleanup routine for 24h expired messages & stories
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val uid = _authenticatedUid.value.orEmpty()
                    val purgedMessages = repository.purgeExpiredMessages(uid)
                    val purgedStories = repository.purgeExpiredStories()
                    val totalPurged = purgedMessages + purgedStories
                    if (totalPurged > 0) {
                        lastPurgeCount.value = totalPurged
                        ttlCleanupStatus.value = "Purged $totalPurged expired item(s)"
                    }
                    currentUser.value?.let { user ->
                        if (user.wholesaleStatus == "PENDING_REVIEW" &&
                            user.wholesaleActivationAt > 0L &&
                            System.currentTimeMillis() >= user.wholesaleActivationAt
                        ) {
                            repository.finalizeWholesaleActivationIfReady(user)
                        }
                    }
                } catch (_: Exception) {}
                delay(15000)
            }
        }

        // Observe WorkManager immediate cleanup completion results
        viewModelScope.launch {
            try {
                EphemeralCleanupScheduler.observeImmediateWorkInfos(getApplication())
                    .collect { infos ->
                        val succeeded = infos.firstOrNull { it.state == WorkInfo.State.SUCCEEDED }
                        if (succeeded != null) {
                            val totalDeleted = succeeded.outputData.getInt(
                                EphemeralMessageCleanupWorker.KEY_TOTAL_DELETED_COUNT,
                                0
                            )
                            if (totalDeleted > 0) {
                                lastPurgeCount.value = totalDeleted
                                ttlCleanupStatus.value = "WorkManager purged $totalDeleted expired item(s)"
                            }
                        }
                    }
            } catch (_: Exception) {}
        }

        // Auto-drain offline Room pending_operations whenever network connectivity is restored
        viewModelScope.launch {
            combine(isOnline, pendingOperationsCount) { online, count -> online to count }
                .collect { (online, count) ->
                    if (online && count > 0) {
                        PendingSyncScheduler.enqueue(getApplication())
                    }
                }
        }
    }

    fun triggerPendingSyncNow() {
        if (isOnline.value) {
            PendingSyncScheduler.enqueue(getApplication())
        }
    }

    private val _openNotificationsSheetEvent = MutableStateFlow(false)
    val openNotificationsSheetEvent: StateFlow<Boolean> = _openNotificationsSheetEvent.asStateFlow()

    fun consumeOpenNotificationsSheetEvent() {
        _openNotificationsSheetEvent.value = false
    }

    private val _openPeerProfileEvent = MutableStateFlow<UserProfileEntity?>(null)
    val openPeerProfileEvent: StateFlow<UserProfileEntity?> = _openPeerProfileEvent.asStateFlow()

    fun consumeOpenPeerProfileEvent() {
        _openPeerProfileEvent.value = null
    }

    fun handleNotificationIntent(intent: Intent?) {
        val action = intent?.getStringExtra(CallNotificationHelper.EXTRA_NOTIFICATION_ACTION) ?: return
        when (action) {
            CallNotificationHelper.ACTION_OPEN_NOTIFICATIONS -> {
                _openNotificationsSheetEvent.value = true
            }
            CallNotificationHelper.ACTION_OPEN_PEER_PROFILE -> {
                val visitorId = intent.getStringExtra(CallNotificationHelper.EXTRA_VISITOR_ID)
                    ?.takeIf { it.isNotBlank() }
                    ?: intent.getStringExtra(CallNotificationHelper.EXTRA_SENDER_ID).orEmpty()
                val visitorName = intent.getStringExtra(CallNotificationHelper.EXTRA_VISITOR_NAME)
                    ?.takeIf { it.isNotBlank() }
                    ?: intent.getStringExtra(CallNotificationHelper.EXTRA_SENDER_NAME).orEmpty()
                val visitorAvatar = intent.getStringExtra(CallNotificationHelper.EXTRA_VISITOR_AVATAR).orEmpty()
                val notifId = intent.getStringExtra(CallNotificationHelper.EXTRA_NOTIFICATION_ID).orEmpty()
                if (notifId.isNotBlank()) {
                    viewModelScope.launch {
                        runCatching { firestoreService.markActivityNotificationRead(notifId) }
                    }
                }
                if (visitorId.isNotBlank()) {
                    val peer = allUsers.value.firstOrNull { it.id == visitorId }
                        ?: UserProfileEntity(
                            id = visitorId,
                            name = visitorName.ifBlank { "مستخدم LAIT PRO" },
                            avatarUrl = visitorAvatar
                        )
                    _openPeerProfileEvent.value = peer
                } else {
                    _openNotificationsSheetEvent.value = true
                }
            }
            CallNotificationHelper.ACTION_OPEN_CHAT -> {
                val senderId = intent.getStringExtra(CallNotificationHelper.EXTRA_SENDER_ID).orEmpty()
                val senderName = intent.getStringExtra(CallNotificationHelper.EXTRA_SENDER_NAME).orEmpty()
                if (senderId.isNotBlank()) {
                    val peer = allUsers.value.firstOrNull { it.id == senderId }
                        ?: UserProfileEntity(id = senderId, name = senderName.ifBlank { "مستخدم litpro" })
                    openEphemeralChat(peer)
                }
            }
            CallNotificationHelper.ACTION_OPEN_CALL,
            CallNotificationHelper.ACTION_ANSWER_CALL -> {
                val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID).orEmpty()
                val channelId = intent.getStringExtra(CallNotificationHelper.EXTRA_CHANNEL_ID).orEmpty()
                val callerId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALLER_ID).orEmpty()
                val callerName = intent.getStringExtra(CallNotificationHelper.EXTRA_CALLER_NAME).orEmpty()
                val callerAvatar = intent.getStringExtra(CallNotificationHelper.EXTRA_CALLER_AVATAR).orEmpty()
                val me = currentUser.value
                val uid = _authenticatedUid.value ?: me?.id ?: return
                if (callId.isNotBlank() && channelId.isNotBlank()) {
                    CallNotificationHelper.dismissIncomingCallNotification(getApplication(), callId)
                    val session = VideoCallSession(
                        callId = callId,
                        callerId = callerId,
                        callerName = callerName.ifBlank { "مستخدم litpro" },
                        callerAvatar = callerAvatar,
                        calleeId = uid,
                        calleeName = me?.name ?: "أنا",
                        channelId = channelId,
                        participants = listOf(callerId, uid),
                        status = "RINGING",
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                    if (action == CallNotificationHelper.ACTION_ANSWER_CALL) {
                        acceptVideoCall(session)
                    } else {
                        _incomingVideoCall.value = session
                    }
                }
            }
        }
        intent.removeExtra(CallNotificationHelper.EXTRA_NOTIFICATION_ACTION)
    }

    fun setFeedContextModeOnly(modeOnly: Boolean) {
        feedContextModeOnly.value = modeOnly
    }

    fun toggleDualMode() {
        val nextMode = if (activeProfileMode.value.isBusinessOrInvestor) ProfileMode.SOCIAL else ProfileMode.BUSINESS
        switchProfileMode(nextMode)
    }

    fun switchProfileMode(targetMode: ProfileMode) {
        _activeProfileModeOverride.value = targetMode
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val newType = when (targetMode) {
                ProfileMode.SOCIAL -> "STANDARD"
                ProfileMode.BUSINESS -> "BUSINESS"
                ProfileMode.INVESTOR -> "INVESTOR"
            }
            val updatedUser = user.copy(accountType = newType)
            repository.saveUser(updatedUser)
        }
    }

    fun openEphemeralChat(peer: UserProfileEntity) {
        val meId = _authenticatedUid.value ?: return
        if (peer.id.isBlank() || peer.id == meId) return
        val resolvedPeer = allUsers.value.firstOrNull { it.id == peer.id } ?: peer
        selectedPeer.value = resolvedPeer

        viewModelScope.launch {
            allActiveMessages.value
                .filter { it.senderId == resolvedPeer.id && it.receiverId == meId && !it.isRead }
                .forEach { msg ->
                    repository.markNotificationRead("msg_notif_${msg.id}")
                    if (!msg.isBurnOnRead) {
                        repository.markMessageAsRead(msg.id)
                    }
                }
        }

        conversationSyncJob?.cancel()
        conversationSyncJob = viewModelScope.launch {
            launch {
                repository.refreshPublicUsersAndMessages(meId)
            }
            firestoreService.observeConversation(meId, resolvedPeer.id).collect { remoteMsgs ->
                if (remoteMsgs.isNotEmpty()) {
                    repository.messageDao.insertMessages(remoteMsgs)
                }
                remoteMsgs.forEach { msg ->
                    if (msg.senderId == resolvedPeer.id && msg.receiverId == meId && !msg.isRead) {
                        repository.markNotificationRead("msg_notif_${msg.id}")
                        if (!msg.isBurnOnRead) {
                            repository.markMessageAsRead(msg.id)
                        }
                    }
                }
            }
        }
    }

    fun updateOutgoingTypingStatus(peerId: String, isTyping: Boolean) {
        val meId = _authenticatedUid.value ?: return
        if (peerId.isBlank() || peerId == meId) return

        typingIdleJob?.cancel()
        typingIdleJob = null

        if (!isTyping) {
            if (lastTypingState && lastTypingPeerId == peerId) {
                lastTypingState = false
                lastTypingSentAt = 0L
                lastTypingPeerId = null
                viewModelScope.launch {
                    firestoreService.setTypingStatus(peerId, false)
                }
            }
            return
        }

        val now = System.currentTimeMillis()
        val shouldSendTrue = lastTypingPeerId != peerId ||
            !lastTypingState ||
            (now - lastTypingSentAt) >= TYPING_HEARTBEAT_INTERVAL_MS

        if (shouldSendTrue) {
            lastTypingPeerId = peerId
            lastTypingState = true
            lastTypingSentAt = now
            viewModelScope.launch {
                firestoreService.setTypingStatus(peerId, true)
            }
        }

        typingIdleJob = viewModelScope.launch {
            delay(TYPING_IDLE_DEBOUNCE_MS)
            if (lastTypingState && lastTypingPeerId == peerId) {
                lastTypingState = false
                lastTypingSentAt = 0L
                lastTypingPeerId = null
                firestoreService.setTypingStatus(peerId, false)
            }
        }
    }

    fun sendEphemeralMessage(
        content: String,
        mediaType: String = "TEXT",
        ttlHours: Int = 24,
        isBurnOnRead: Boolean = false,
        burnCountdownSeconds: Int = 5,
        audioUrl: String = "",
        durationMs: Long = 0L,
        waveform: List<Int> = emptyList(),
        messageId: String = UUID.randomUUID().toString()
    ) {
        val peer = selectedPeer.value ?: return
        val meId = _authenticatedUid.value ?: return
        val meName = currentUser.value?.name?.ifBlank { "مستخدم litpro" } ?: "مستخدم litpro"

        updateOutgoingTypingStatus(peer.id, false)

        viewModelScope.launch {
            try {
                repository.sendMessage(
                    senderId = meId,
                    senderName = meName,
                    receiverId = peer.id,
                    content = content,
                    mediaType = mediaType,
                    ttlHours = ttlHours,
                    isBurnOnRead = isBurnOnRead,
                    burnCountdownSeconds = burnCountdownSeconds,
                    audioUrl = audioUrl,
                    durationMs = durationMs,
                    waveform = waveform,
                    messageId = messageId
                )
            } catch (e: com.example.util.CryptoSecurityException) {
                com.example.util.CryptoEncryptionManager.reportError(
                    e.localizedMessage ?: "فشل تشفير الرسالة محلياً — تعذر الإرسال"
                )
            }
        }
    }

    fun queuePendingVoiceMessage(
        filePath: String,
        durationMs: Long,
        waveform: List<Int>,
        ttlHours: Int = 24,
        isBurnOnRead: Boolean = false,
        countdownSeconds: Int = 5,
        messageId: String = UUID.randomUUID().toString()
    ) {
        val peer = selectedPeer.value ?: return
        val meId = _authenticatedUid.value ?: return
        val meName = currentUser.value?.name?.ifBlank { "مستخدم litpro" } ?: "مستخدم litpro"
        viewModelScope.launch {
            repository.queueOfflineVoiceMessage(
                messageId = messageId,
                senderId = meId,
                senderName = meName,
                receiverId = peer.id,
                filePath = filePath,
                durationMs = durationMs,
                waveform = waveform,
                ttlHours = ttlHours,
                isBurnOnRead = isBurnOnRead,
                countdownSeconds = countdownSeconds
            )
        }
    }

    fun queuePendingChatMedia(
        rawUri: String,
        mediaType: String,
        ttlHours: Int = 24,
        isBurnOnRead: Boolean = false,
        countdownSeconds: Int = 5,
        messageId: String = UUID.randomUUID().toString()
    ) {
        val peer = selectedPeer.value ?: return
        val meId = _authenticatedUid.value ?: return
        val meName = currentUser.value?.name?.ifBlank { "مستخدم litpro" } ?: "مستخدم litpro"
        viewModelScope.launch {
            repository.queueOfflineChatMedia(
                messageId = messageId,
                senderId = meId,
                senderName = meName,
                receiverId = peer.id,
                rawUri = rawUri,
                mediaType = mediaType,
                ttlHours = ttlHours,
                isBurnOnRead = isBurnOnRead,
                countdownSeconds = countdownSeconds
            )
        }
    }

    fun toggleSaveMessage(messageId: String, currentSaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSaveMessage(messageId, currentSaved)
        }
    }

    fun toggleMessageReaction(messageId: String, emoji: String) {
        val uid = _authenticatedUid.value ?: return
        if (messageId.isBlank() || emoji.isBlank()) return
        viewModelScope.launch {
            repository.toggleMessageReaction(messageId, uid, emoji)
        }
    }

    fun markMessageSelfDestructed(messageId: String) {
        viewModelScope.launch {
            repository.markSelfDestructed(messageId)
        }
    }

    fun markMessageAsRead(messageId: String) {
        viewModelScope.launch {
            repository.markMessageAsRead(messageId)
        }
    }

    fun simulatePeerRead(messageId: String) {
        viewModelScope.launch {
            repository.markMessageAsRead(messageId)
        }
    }

    fun simulateAllReadForCurrentPeer() {
        val meId = _authenticatedUid.value ?: return
        viewModelScope.launch {
            val unreadSent = currentConversation.value.filter { it.senderId == meId && !it.isRead }
            unreadSent.forEach { msg ->
                repository.markMessageAsRead(msg.id)
            }
        }
    }

    fun readAndBurnMessage(messageId: String, countdownSeconds: Int = 5) {
        viewModelScope.launch {
            repository.markMessageAsRead(messageId)
            delay(countdownSeconds * 1000L)
            repository.markSelfDestructed(messageId)
        }
    }

    fun joinVoiceRoom(room: VoiceRoomEntity) {
        activeRoom.value = room
        _voiceRoomError.value = null
        val amHost = !room.hostId.isNullOrBlank() && room.hostId == _authenticatedUid.value
        val localUid = ((_authenticatedUid.value ?: room.id).hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
        viewModelScope.launch {
            repository.joinVoiceRoom(room.id)
            voiceRoomService.setTokenRefreshHandler { channel ->
                viewModelScope.launch {
                    firestoreService.fetchAgoraRtcToken(
                        channelId = channel,
                        callId = null,
                        uid = localUid
                    ).onSuccess { refreshed ->
                        voiceRoomService.renewToken(refreshed.token)
                    }
                }
            }
            val tokenRes = firestoreService.fetchAgoraRtcToken(
                channelId = room.id,
                callId = null,
                uid = localUid
            )
            tokenRes.onSuccess { payload ->
                val joined = voiceRoomService.joinChannel(
                    channelId = room.id,
                    token = payload.token,
                    uid = payload.uid.takeIf { it > 0 } ?: localUid,
                    isBroadcaster = amHost,
                    appId = payload.appId,
                    enableVideoMode = false
                )
                if (!joined) {
                    _voiceRoomError.value = voiceRoomService.lastError.value
                        ?: "تعذر الاتصال بالغرفة الصوتية عبر Agora."
                }
            }.onFailure { err ->
                Log.w("MainViewModel", "Voice room Agora token fetch failed: ${err.message}")
                _voiceRoomError.value = err.localizedMessage
                    ?: "تعذر جلب رمز الأمان للغرفة الصوتية. تأكد من اتصالك بالإنترنت."
            }
            isMicMuted.value = voiceRoomService.isMuted.value
        }
    }

    fun leaveVoiceRoom() {
        val room = activeRoom.value ?: return
        viewModelScope.launch {
            repository.leaveVoiceRoom(room.id)
            voiceRoomService.setTokenRefreshHandler(null)
            voiceRoomService.leaveChannel()
            activeRoom.value = null
            isMicMuted.value = true
            isHandRaised.value = false
            raisedHands.value = emptyList()
            stageSpeakers.value = emptyList()
            roomMessages.value = emptyList()
            _voiceRoomError.value = null
        }
    }

    fun sendRoomMessage(message: String) {
        val cleanMsg = message.trim()
        if (cleanMsg.isBlank()) return
        val myName = currentUser.value?.name?.ifBlank { "أنت" } ?: "أنت"
        roomMessages.value = roomMessages.value + (myName to cleanMsg)
    }

    fun signalInvestmentInterest() {
        investmentSignalsCount.value += 1
    }

    fun toggleMic() {
        if (!voiceRoomService.isBroadcaster.value) {
            voiceRoomService.setClientRole(isBroadcaster = true)
            voiceRoomService.setMuted(false)
            isMicMuted.value = false
        } else {
            val newMute = voiceRoomService.toggleMute()
            isMicMuted.value = newMute
        }
    }

    fun toggleSpeakerphone() {
        voiceRoomService.toggleSpeakerphone()
    }

    fun toggleHandRaise() {
        val newHand = !isHandRaised.value
        isHandRaised.value = newHand
        val myName = currentUser.value?.name ?: "You"
        if (newHand) {
            if (!raisedHands.value.contains(myName)) {
                raisedHands.value = raisedHands.value + myName
            }
        } else {
            raisedHands.value = raisedHands.value - myName
        }
    }

    fun acceptRaisedHand(userName: String) {
        raisedHands.value = raisedHands.value - userName
        voiceRoomService.setClientRole(isBroadcaster = true)
        val current = stageSpeakers.value.toMutableList()
        if (current.none { it.first == userName }) {
            current.add(Triple(userName, "متحدث ضيف", false))
            stageSpeakers.value = current
        }
    }

    fun lowerHandForUser(userName: String) {
        raisedHands.value = raisedHands.value - userName
        if (userName == (currentUser.value?.name ?: "You")) {
            isHandRaised.value = false
        }
    }

    fun togglePostLike(postId: String, currentIsLiked: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleLike(postId, currentIsLiked)
            val me = currentUser.value
            if (!currentIsLiked && result.isSuccess && me != null) {
                val post = repository.socialFeedDao.getPostById(postId)
                if (post != null &&
                    post.authorId.isNotBlank() &&
                    post.authorId != me.id &&
                    sentLikeNotificationPostIds.add(postId)
                ) {
                    val snippet = post.content.trim().take(50)
                    val msg = if (snippet.isNotBlank()) {
                        "أعجب بمنشورك: $snippet"
                    } else {
                        "سجّل إعجابه بمنشورك"
                    }
                    repository.sendActivityNotification(
                        targetUserId = post.authorId,
                        actor = me,
                        type = "POST_LIKE",
                        message = msg,
                        relatedPostId = postId
                    )
                }
            }
        }
    }

    fun repostReel(
        authorName: String,
        authorHandle: String,
        reelDesc: String,
        videoCoverUrl: String,
        quoteNote: String? = null
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val contentText = if (!quoteNote.isNullOrBlank()) {
                "إعادة نشر ريل من @$authorHandle:\n\"$quoteNote\"\n\nالأصل: $reelDesc"
            } else {
                "إعادة نشر ريل من @$authorHandle:\n$reelDesc"
            }
            val createdPost = repository.createPost(
                authorId = me.id,
                authorName = me.name,
                authorHandle = me.handle,
                content = contentText,
                isBusiness = activeProfileMode.value.isBusinessOrInvestor,
                targetValuation = "",
                wilaya = me.wilaya,
                postType = "REPOST",
                isVoicePost = false,
                voiceDurationSeconds = 0,
                priceOrBudget = "",
                professionTag = "ريلز",
                isWorkerAvailable = false,
                imageUrl = videoCoverUrl
            )
            notifyMentionedUsersInText(
                text = quoteNote.orEmpty().ifBlank { contentText },
                actor = me,
                messagePrefix = "أشار إليك في إعادة نشر",
                relatedPostId = createdPost.id
            )
        }
    }

    fun createReel(
        caption: String,
        mediaUrl: String,
        audioTitle: String = "",
        wilaya: String = "",
        thumbnailUrl: String = ""
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val trimmed = mediaUrl.trim()
            if (!isOnline.value) {
                val staged = PostMediaHelper.preparePostMedia(getApplication(), trimmed)
                repository.createReel(
                    authorId = me.id,
                    authorName = me.name,
                    authorHandle = me.handle,
                    caption = caption,
                    mediaUrl = staged.videoUrl.ifBlank { staged.imageUrl.ifBlank { trimmed } },
                    audioTitle = audioTitle,
                    wilaya = wilaya.ifBlank { me.wilaya },
                    thumbnailUrl = staged.thumbnailUrl.ifBlank { thumbnailUrl }
                )
                return@launch
            }
            var uploadedRemotely = false
            val uploaded = if (trimmed.isNotBlank()) {
                PostMediaHelper.compressAndUploadPostMedia(
                    context = getApplication(),
                    rawMediaUri = trimmed
                ).onSuccess {
                    uploadedRemotely = true
                }.getOrElse {
                    PostMediaHelper.preparePostMedia(getApplication(), trimmed)
                }
            } else {
                null
            }
            val finalVideo = if (uploadedRemotely) {
                uploaded?.videoUrl?.ifBlank { uploaded.imageUrl }.orEmpty()
            } else {
                uploaded?.videoUrl?.ifBlank { uploaded.imageUrl }.orEmpty().ifBlank { trimmed }
            }
            val finalThumb = if (uploadedRemotely) {
                uploaded?.thumbnailUrl.orEmpty()
            } else {
                uploaded?.thumbnailUrl.orEmpty().ifBlank { thumbnailUrl }
            }
            repository.createReel(
                authorId = me.id,
                authorName = me.name,
                authorHandle = me.handle,
                caption = caption,
                mediaUrl = finalVideo,
                audioTitle = audioTitle,
                wilaya = wilaya.ifBlank { me.wilaya },
                thumbnailUrl = finalThumb
            )
            notifyMentionedUsersInText(
                text = caption,
                actor = me,
                messagePrefix = "أشار إليك في ريلز"
            )
            feedRefreshSignal.value += 1
        }
    }

    fun addPostComment(
        postId: String,
        content: String,
        parentCommentId: String = "",
        replyToAuthorName: String = ""
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val cleanContent = content.trim()
            if (cleanContent.isBlank()) return@launch
            val cleanParentId = parentCommentId.trim()
            val targetComment = if (cleanParentId.isNotBlank()) {
                postComments.value[postId].orEmpty().firstOrNull { it.id == cleanParentId }
            } else {
                null
            }
            val resolvedRootId = when {
                cleanParentId.isBlank() -> ""
                targetComment != null && targetComment.parentCommentId.isNotBlank() -> targetComment.parentCommentId
                else -> cleanParentId
            }
            val resolvedReplyAuthorId = targetComment?.authorId.orEmpty()
            val resolvedReplyAuthorName = replyToAuthorName.trim()
                .ifBlank { targetComment?.authorName.orEmpty() }
            repository.addCommentToPost(
                postId = postId,
                authorId = me.id,
                authorName = me.name.ifBlank { "مستخدم litpro" },
                authorAvatar = me.avatarUrl,
                content = cleanContent,
                parentCommentId = resolvedRootId,
                replyToAuthorId = resolvedReplyAuthorId,
                replyToAuthorName = resolvedReplyAuthorName
            )
            commentsRefreshSignal.value += 1

            val notifiedTargets = mutableSetOf(me.id)
            val mentionedUsers = MentionParser.extractMentionedUsers(
                text = cleanContent,
                users = allUsers.value,
                excludeUserIds = notifiedTargets
            )
            mentionedUsers.forEach { target ->
                if (notifiedTargets.add(target.id)) {
                    repository.sendActivityNotification(
                        targetUserId = target.id,
                        actor = me,
                        type = "MENTION",
                        message = "أشار إليك في تعليق: ${cleanContent.take(70)}",
                        relatedPostId = postId
                    )
                }
            }
            if (resolvedReplyAuthorId.isNotBlank() && notifiedTargets.add(resolvedReplyAuthorId)) {
                repository.sendActivityNotification(
                    targetUserId = resolvedReplyAuthorId,
                    actor = me,
                    type = "COMMENT_REPLY",
                    message = "رد على تعليقك: ${cleanContent.take(70)}",
                    relatedPostId = postId
                )
            }
            val post = repository.socialFeedDao.getPostById(postId)
            if (post != null && post.authorId.isNotBlank() && notifiedTargets.add(post.authorId)) {
                repository.sendActivityNotification(
                    targetUserId = post.authorId,
                    actor = me,
                    type = "POST_COMMENT",
                    message = "علّق على منشورك: ${cleanContent.take(70)}",
                    relatedPostId = postId
                )
            }
        }
    }

    fun toggleCommentLike(postId: String, commentId: String, fallbackCurrentlyLiked: Boolean = false) {
        val prevLiked = repository.toggleCommentLike(
            postId = postId,
            commentId = commentId,
            fallbackCurrentlyLiked = fallbackCurrentlyLiked
        ) ?: fallbackCurrentlyLiked
        viewModelScope.launch {
            firestoreService.togglePostCommentLike(postId, commentId, prevLiked)
        }
    }

    fun createNewPost(
        content: String,
        isBusiness: Boolean,
        valuation: String,
        wilaya: String,
        postType: String = "GENERAL",
        isVoicePost: Boolean = false,
        voiceDurationSec: Int = 0,
        priceOrBudget: String = "",
        professionTag: String = "",
        imageUrl: String = "",
        videoUrl: String = "",
        thumbnailUrl: String = "",
        audioUrl: String = ""
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val rawMedia = videoUrl.ifBlank { imageUrl }.trim()
            var uploadedRemotely = false
            val uploaded = if (rawMedia.isNotBlank() && isOnline.value) {
                PostMediaHelper.compressAndUploadPostMedia(
                    context = getApplication(),
                    rawMediaUri = rawMedia
                ).onSuccess {
                    uploadedRemotely = true
                }.getOrElse {
                    PostMediaHelper.preparePostMedia(getApplication(), rawMedia)
                }
            } else if (rawMedia.isNotBlank()) {
                PostMediaHelper.preparePostMedia(getApplication(), rawMedia)
            } else {
                null
            }
            val finalVideo = if (uploadedRemotely) {
                uploaded?.videoUrl.orEmpty()
            } else {
                uploaded?.videoUrl.orEmpty().ifBlank { videoUrl }
            }
            val finalImage = if (uploadedRemotely) {
                uploaded?.imageUrl.orEmpty()
            } else {
                uploaded?.imageUrl.orEmpty().ifBlank { imageUrl }
            }
            val finalThumb = if (uploadedRemotely) {
                uploaded?.thumbnailUrl.orEmpty()
            } else {
                uploaded?.thumbnailUrl.orEmpty().ifBlank { thumbnailUrl }
            }

            val cleanAudioInput = audioUrl.trim()
            val finalAudio = if (isVoicePost && cleanAudioInput.isNotBlank() && isOnline.value &&
                !cleanAudioInput.startsWith("http://", ignoreCase = true) &&
                !cleanAudioInput.startsWith("https://", ignoreCase = true) &&
                !cleanAudioInput.startsWith("data:audio/", ignoreCase = true) &&
                !cleanAudioInput.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)
            ) {
                val parsedAudioPath = android.net.Uri.parse(cleanAudioInput).path ?: cleanAudioInput
                val audioFile = java.io.File(parsedAudioPath)
                if (audioFile.exists() && audioFile.length() > 0L) {
                    PostMediaHelper.uploadVoicePostWithFallback(
                        context = getApplication(),
                        file = audioFile,
                        postId = "voice_${System.currentTimeMillis()}",
                        durationSeconds = voiceDurationSec
                    ).getOrElse { cleanAudioInput }
                } else {
                    cleanAudioInput
                }
            } else {
                cleanAudioInput
            }

            val createdPost = repository.createPost(
                authorId = me.id,
                authorName = me.name,
                authorHandle = me.handle,
                content = content,
                isBusiness = isBusiness,
                targetValuation = valuation,
                wilaya = wilaya,
                postType = postType,
                isVoicePost = isVoicePost,
                voiceDurationSeconds = voiceDurationSec,
                priceOrBudget = priceOrBudget,
                professionTag = professionTag,
                isWorkerAvailable = true,
                imageUrl = finalImage,
                videoUrl = finalVideo,
                thumbnailUrl = finalThumb,
                audioUrl = finalAudio
            )
            notifyMentionedUsersInText(
                text = content,
                actor = me,
                messagePrefix = "أشار إليك في منشور",
                relatedPostId = createdPost.id
            )
            feedRefreshSignal.value += 1
        }
    }

    fun createProject(
        title: String,
        requiredProfession: String,
        description: String,
        budgetRangeDzd: String,
        wilaya: String,
        deadlineDays: Int,
        isUrgent: Boolean = false,
        hasVoiceBrief: Boolean = false
    ) {
        val me = currentUser.value ?: return
        val project = ProjectListing(
            title = title,
            clientName = me.name,
            clientCompany = me.companyName.ifBlank { me.name },
            clientAvatar = me.avatarUrl,
            requiredProfession = requiredProfession,
            description = description,
            budgetRangeDzd = budgetRangeDzd,
            wilaya = wilaya,
            deadlineDays = deadlineDays,
            isUrgent = isUrgent,
            hasVoiceBrief = hasVoiceBrief,
            voiceBriefDurationSec = if (hasVoiceBrief) 28 else 0
        )
        repository.addProject(project)
    }

    fun createJob(
        title: String,
        jobType: JobType,
        wilaya: String,
        salaryDzd: String,
        experienceRequired: String,
        description: String,
        requirements: List<String>
    ) {
        val me = currentUser.value ?: return
        val job = JobListing(
            title = title,
            companyName = me.companyName.ifBlank { me.name },
            companyAvatar = me.avatarUrl,
            jobType = jobType,
            wilaya = wilaya,
            salaryDzd = salaryDzd,
            experienceRequired = experienceRequired,
            description = description,
            requirements = requirements
        )
        repository.addJob(job)
    }

    fun applyToJob(jobId: String) {
        repository.applyToJob(jobId)
    }

    fun toggleSaveJob(jobId: String) {
        repository.toggleSaveJob(jobId)
    }

    fun submitProposal(projectId: String) {
        repository.submitProposal(projectId)
    }

    fun toggleWorkerAvailability(workerId: String) {
        repository.toggleWorkerAvailability(workerId)
    }

    fun toggleFollowUser(userId: String) {
        viewModelScope.launch {
            repository.toggleFollowUser(userId)
        }
    }

    fun blockUser(userId: String) {
        repository.blockUser(userId)
    }

    // 1-to-1 Video Call Actions
    fun startVideoCall(peer: UserProfileEntity, onResult: (Result<VideoCallSession>) -> Unit = {}) {
        val me = currentUser.value ?: return
        if (peer.id.isBlank() || peer.id == me.id) return
        viewModelScope.launch {
            ringTimeoutJob?.cancel()
            joinedVideoCallId = null
            joinInProgressCallId = null
            _videoCallError.value = null
            _isCallMicMuted.value = false
            _isCallCameraOn.value = true
            val res = firestoreService.startVideoCall(caller = me, callee = peer)
            res.onSuccess { session ->
                _activeVideoCall.value = session
                CallLifecycleService.start(getApplication())
                ringTimeoutJob = viewModelScope.launch {
                    delay(RING_TIMEOUT_MS)
                    val current = _activeVideoCall.value
                    if (current?.callId == session.callId && current.status == "RINGING") {
                        joinedVideoCallId = null
                        joinInProgressCallId = null
                        CallLifecycleService.stop(getApplication())
                        voiceRoomService.destroy()
                        _activeVideoCall.value = current.copy(status = "MISSED", updatedAt = System.currentTimeMillis())
                        firestoreService.updateVideoCallState(
                            callId = session.callId,
                            status = "MISSED",
                            isCaller = true,
                            minTimestamp = session.createdAt
                        )
                        delay(MISSED_DISPLAY_MS)
                        if (_activeVideoCall.value?.callId == session.callId && _activeVideoCall.value?.status == "MISSED") {
                            _activeVideoCall.value = null
                        }
                    }
                }
            }
            onResult(res)
        }
    }

    fun acceptVideoCall(call: VideoCallSession) {
        if (_authenticatedUid.value == null) return
        ringTimeoutJob?.cancel()
        joinedVideoCallId = null
        joinInProgressCallId = null
        _videoCallError.value = null
        _incomingVideoCall.value = null
        _isCallMicMuted.value = false
        _isCallCameraOn.value = true
        _activeVideoCall.value = call
        CallLifecycleService.start(getApplication())
    }

    fun joinVideoCallWithPermissions(call: VideoCallSession) {
        val meId = _authenticatedUid.value ?: return
        if (call.status !in setOf("RINGING", "CONNECTED")) return
        if (joinedVideoCallId == call.callId || joinInProgressCallId == call.callId) return

        val appCtx = getApplication<Application>()
        val hasCamera = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val hasMic = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera || !hasMic) {
            _videoCallError.value = "يلزم منح صلاحية الكاميرا والميكروفون قبل بدء الاتصال."
            return
        }

        joinInProgressCallId = call.callId
        _videoCallError.value = null
        val localUid = (meId.hashCode() and 0x7FFFFFFF).coerceAtLeast(101)

        viewModelScope.launch {
            val tokenRes = firestoreService.fetchAgoraRtcToken(
                channelId = call.channelId,
                callId = call.callId,
                uid = localUid
            )
            tokenRes.onSuccess { payload ->
                voiceRoomService.setTokenRefreshHandler { channel ->
                    viewModelScope.launch {
                        firestoreService.fetchAgoraRtcToken(channelId = channel, callId = call.callId, uid = localUid)
                            .onSuccess { fresh -> voiceRoomService.renewToken(fresh.token) }
                    }
                }
                val joined = voiceRoomService.joinChannel(
                    channelId = call.channelId,
                    token = payload.token,
                    uid = payload.uid.takeIf { it > 0 } ?: localUid,
                    isBroadcaster = true,
                    appId = payload.appId,
                    enableVideoMode = true
                )
                if (joined) {
                    joinedVideoCallId = call.callId
                    voiceRoomService.setMuted(_isCallMicMuted.value)
                    voiceRoomService.enableLocalVideo(_isCallCameraOn.value)
                    voiceRoomService.muteLocalVideoStream(!_isCallCameraOn.value)
                    voiceRoomService.setEnableSpeakerphone(true)
                    if (call.calleeId == meId && call.status == "RINGING") {
                        _activeVideoCall.value = call.copy(status = "CONNECTED", updatedAt = System.currentTimeMillis())
                        firestoreService.updateVideoCallState(
                            callId = call.callId,
                            status = "CONNECTED",
                            micMuted = _isCallMicMuted.value,
                            cameraOn = _isCallCameraOn.value,
                            isCaller = false,
                            minTimestamp = call.createdAt
                        )
                    }
                } else {
                    _videoCallError.value = voiceRoomService.lastError.value
                        ?: "تعذر الانضمام لقناة الفيديو في Agora."
                }
            }.onFailure { err ->
                _videoCallError.value = err.localizedMessage
                    ?: "تعذر جلب رمز الأمان للمكالمة من الخادم."
            }
            if (joinInProgressCallId == call.callId) {
                joinInProgressCallId = null
            }
        }
    }

    fun declineVideoCall(call: VideoCallSession) {
        _incomingVideoCall.value = null
        ringTimeoutJob?.cancel()
        joinedVideoCallId = null
        joinInProgressCallId = null
        CallLifecycleService.stop(getApplication())
        voiceRoomService.destroy()
        viewModelScope.launch {
            firestoreService.updateVideoCallState(
                callId = call.callId,
                status = "DECLINED",
                isCaller = (call.callerId == _authenticatedUid.value),
                minTimestamp = call.createdAt
            )
        }
    }

    fun endVideoCall() {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        val call = _activeVideoCall.value ?: _incomingVideoCall.value
        val meId = _authenticatedUid.value
        _activeVideoCall.value = null
        _incomingVideoCall.value = null
        _videoCallError.value = null
        joinedVideoCallId = null
        joinInProgressCallId = null
        CallLifecycleService.stop(getApplication())
        voiceRoomService.destroy()
        if (call != null && call.status !in setOf("MISSED", "DECLINED", "ENDED")) {
            viewModelScope.launch {
                firestoreService.updateVideoCallState(
                    callId = call.callId,
                    status = "ENDED",
                    isCaller = (call.callerId == meId),
                    minTimestamp = call.createdAt
                )
            }
        }
    }

    fun toggleCallMic() {
        val nextMuted = !_isCallMicMuted.value
        _isCallMicMuted.value = nextMuted
        voiceRoomService.setMuted(nextMuted)
        val call = _activeVideoCall.value ?: return
        val isCaller = call.callerId == _authenticatedUid.value
        viewModelScope.launch {
            firestoreService.updateVideoCallState(
                callId = call.callId,
                micMuted = nextMuted,
                isCaller = isCaller,
                minTimestamp = call.createdAt
            )
        }
    }

    fun toggleCallCamera() {
        val nextCamera = !_isCallCameraOn.value
        _isCallCameraOn.value = nextCamera
        voiceRoomService.enableLocalVideo(nextCamera)
        voiceRoomService.muteLocalVideoStream(!nextCamera)
        val call = _activeVideoCall.value ?: return
        val isCaller = call.callerId == _authenticatedUid.value
        viewModelScope.launch {
            firestoreService.updateVideoCallState(
                callId = call.callId,
                cameraOn = nextCamera,
                isCaller = isCaller,
                minTimestamp = call.createdAt
            )
        }
    }

    fun switchCallCamera() {
        voiceRoomService.switchCamera()
    }

    fun releaseCallResourcesOnAppKill() {
        endVideoCall()
        voiceRoomService.destroy()
    }

    // Store Cart & Orders Actions
    fun addToCart(product: WholesaleProductEntity, quantity: Int = 1) {
        repository.addToCart(product, quantity)
    }

    fun updateCartQuantity(productId: String, quantity: Int) {
        repository.updateCartQuantity(productId, quantity)
    }

    fun removeFromCart(productId: String) {
        repository.removeFromCart(productId)
    }

    fun placeOrdersFromCart(
        buyerPhone: String,
        buyerWilaya: String,
        shippingAddress: String,
        onResult: (Result<Int>) -> Unit = {}
    ) {
        val me = currentUser.value ?: return
        val items = cartItems.value
        if (items.isEmpty()) {
            onResult(Result.failure(IllegalStateException("السلة فارغة.")))
            return
        }
        viewModelScope.launch {
            var successCount = 0
            var lastError: Throwable? = null
            items.forEach { item ->
                val order = StoreOrder(
                    buyerId = me.id,
                    buyerName = me.name.ifBlank { "مشتري litpro" },
                    buyerPhone = buyerPhone.ifBlank { me.phone.ifBlank { "0550000000" } },
                    buyerWilaya = buyerWilaya.ifBlank { me.wilaya.ifBlank { "الجزائر (16)" } },
                    shippingAddress = shippingAddress,
                    sellerId = item.product.sellerId.ifBlank { me.id },
                    sellerName = item.product.storeName.ifBlank { item.product.sellerName },
                    productId = item.product.id,
                    productTitle = item.product.title,
                    unitPrice = item.product.price.coerceAtLeast(1.0),
                    quantity = item.quantity,
                    totalPrice = item.product.price.coerceAtLeast(1.0) * item.quantity
                )
                val res = repository.placeStoreOrder(order)
                if (res.isSuccess) successCount++ else lastError = res.exceptionOrNull()
            }
            if (successCount > 0) {
                repository.clearCart()
                onResult(Result.success(successCount))
            } else {
                onResult(Result.failure(lastError ?: IllegalStateException("تعذر إتمام الطلب")))
            }
        }
    }

    fun placeSingleProductOrder(
        product: WholesaleProductEntity,
        quantity: Int,
        buyerPhone: String,
        buyerWilaya: String,
        shippingAddress: String,
        onResult: (Result<StoreOrder>) -> Unit = {}
    ) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val order = StoreOrder(
                buyerId = me.id,
                buyerName = me.name.ifBlank { "مشتري litpro" },
                buyerPhone = buyerPhone.ifBlank { me.phone.ifBlank { "0550000000" } },
                buyerWilaya = buyerWilaya.ifBlank { me.wilaya.ifBlank { "الجزائر (16)" } },
                shippingAddress = shippingAddress,
                sellerId = product.sellerId.ifBlank { me.id },
                sellerName = product.storeName.ifBlank { product.sellerName },
                productId = product.id,
                productTitle = product.title,
                unitPrice = product.price.coerceAtLeast(1.0),
                quantity = quantity.coerceAtLeast(1),
                totalPrice = product.price.coerceAtLeast(1.0) * quantity.coerceAtLeast(1)
            )
            onResult(repository.placeStoreOrder(order))
        }
    }

    fun updateOrderStatus(
        orderId: String,
        newStatus: String,
        minCreatedAt: Long,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onResult(repository.updateStoreOrderStatus(orderId, newStatus, minCreatedAt))
        }
    }

    // Premium Subscription Actions
    fun subscribeToPlan(tier: PremiumTier, onResult: (Result<UserSubscription>) -> Unit = {}) {
        val uid = _authenticatedUid.value ?: return
        viewModelScope.launch {
            val res = repository.subscribeToPlan(uid, tier)
            res.onSuccess { sub -> _userSubscription.value = sub }
            onResult(res)
        }
    }

    fun cancelSubscription(onResult: (Result<Unit>) -> Unit = {}) {
        val uid = _authenticatedUid.value ?: return
        viewModelScope.launch {
            val res = repository.cancelSubscription(uid)
            onResult(res)
        }
    }

    // Content Moderation & Admin Actions
    fun submitModerationReport(
        targetType: String,
        targetId: String,
        targetAuthorId: String = "",
        targetTitle: String = "",
        reason: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val meName = currentUser.value?.name?.ifBlank { "مستخدم litpro" } ?: "مستخدم litpro"
        viewModelScope.launch {
            val res = repository.submitModerationReport(
                reporterName = meName,
                targetType = targetType,
                targetId = targetId,
                targetAuthorId = targetAuthorId,
                targetTitle = targetTitle,
                reason = reason
            )
            onResult(res)
        }
    }

    fun resolveModerationReport(
        reportId: String,
        status: String,
        adminNotes: String,
        minCreatedAt: Long,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onResult(repository.updateModerationReport(reportId, status, adminNotes, minCreatedAt))
        }
    }

    fun adminDeletePost(
        postId: String,
        reportId: String? = null,
        minCreatedAt: Long = 1L,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val delRes = repository.deletePostAsAdmin(postId)
            if (delRes.isSuccess && !reportId.isNullOrBlank()) {
                repository.updateModerationReport(
                    reportId = reportId,
                    status = "ACTION_TAKEN",
                    adminNotes = "تم حذف المنشور المخالف من لوحة الإدارة",
                    minCreatedAt = minCreatedAt
                )
            }
            onResult(delRes)
        }
    }

    fun addReview(review: WorkerReview) {
        repository.addReview(review)
    }

    fun addPortfolioItem(item: PortfolioItem) {
        repository.addPortfolioItem(item)
    }

    fun createNewVoiceRoom(title: String, topic: String, pitchGoal: String, region: String) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            repository.createVoiceRoom(
                title = title,
                topic = topic,
                hostId = me.id,
                hostName = me.name,
                hostAvatar = me.avatarUrl,
                pitchGoal = pitchGoal,
                region = region
            )
        }
    }

    fun submitKycDocument(entityType: String, regNum: String, taxId: String, docUri: String) {
        val me = currentUser.value ?: return
        val submission = KycSubmissionEntity(
            id = UUID.randomUUID().toString(),
            userId = me.id,
            entityType = entityType,
            registrationNumber = regNum,
            taxId = taxId,
            idDocumentUri = docUri,
            status = "PENDING_KYC",
            submittedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.kycDao.insertKyc(submission)
            repository.updateVerificationStatus(me.id, "VERIFIED_BUSINESS")
        }
    }

    fun updateUserProfile(profile: UserProfileEntity) {
        val uid = _authenticatedUid.value ?: return
        viewModelScope.launch {
            val safeProfile = profile.copy(id = uid)
            repository.saveUser(safeProfile)
            authRepository.recordDeviceSignedInAccount(safeProfile)
        }
    }

    fun completeOnboarding(
        name: String,
        handle: String,
        bio: String,
        wilaya: String,
        avatarUrl: String
    ) {
        val uid = _authenticatedUid.value ?: return
        viewModelScope.launch {
            val existing = currentUser.value ?: repository.userDao.getUserById(uid).firstOrNull()
                ?: UserProfileEntity(id = uid)
            val firstName = name.substringBefore(" ").trim()
            val lastName = name.substringAfter(" ", "").trim()
            val cleanHandle = if (handle.trim().startsWith("@")) handle.trim() else "@${handle.trim()}"
            val updated = existing.copy(
                id = uid,
                name = name.trim().ifBlank { existing.name.ifBlank { "مستخدم litpro" } },
                firstName = firstName,
                lastName = lastName,
                handle = cleanHandle,
                bio = bio.trim(),
                wilaya = wilaya,
                avatarUrl = avatarUrl,
                isProfileCompleted = true
            )
            repository.saveUser(updated)
            authRepository.recordDeviceSignedInAccount(updated)
        }
    }

    fun sendFriendRequest(userId: String) {
        val me = currentUser.value ?: return
        viewModelScope.launch {
            val target = allUsers.value.firstOrNull { it.id == userId }
                ?: UserProfileEntity(id = userId, name = "مستخدم litpro")
            repository.sendFriendRequest(me, target)
            repository.followUserIfNeeded(userId)
        }
    }

    fun postStory(
        caption: String,
        mediaUrl: String = "",
        isBusiness: Boolean = activeProfileMode.value.isBusinessOrInvestor,
        ttlHours: Int = 24,
        filterId: String = "NONE",
        musicTitle: String = "",
        musicArtist: String = "",
        musicUri: String = "",
        musicStartMs: Long = 0L,
        showMusicSticker: Boolean = true,
        showMusicLyrics: Boolean = false,
        musicLyrics: String = "",
        musicPosX: Float = 0.5f,
        musicPosY: Float = 0.78f,
        fontStyleId: String = "CLASSIC",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val firebaseUser = Firebase.auth.currentUser
        val me = currentUser.value
        val authorId = me?.id?.ifBlank { null } ?: _authenticatedUid.value ?: firebaseUser?.uid
        if (authorId.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً لنشر القصة.")))
            return
        }
        val authorName = me?.name?.ifBlank { null }
            ?: firebaseUser?.displayName?.ifBlank { null }
            ?: "مستخدم litpro"
        val authorAvatar = me?.avatarUrl?.ifBlank { null }
            ?: firebaseUser?.photoUrl?.toString().orEmpty()

        viewModelScope.launch {
            try {
                val storyId = UUID.randomUUID().toString()
                val trimmedMedia = mediaUrl.trim()
                val portableStoryMedia = if (trimmedMedia.isNotBlank()) {
                    PostMediaHelper.compressAndUploadStoryMedia(
                        context = getApplication(),
                        rawMediaUri = trimmedMedia,
                        storyId = storyId
                    ).getOrElse {
                        trimmedMedia
                    }
                } else {
                    ""
                }
                val result = repository.createStory(
                    authorId = authorId,
                    authorName = authorName,
                    authorAvatar = authorAvatar,
                    caption = caption,
                    mediaUrl = portableStoryMedia,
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
                    storyId = storyId
                )
                if (result.isSuccess && caption.isNotBlank()) {
                    val actorProfile = me ?: UserProfileEntity(
                        id = authorId,
                        name = authorName,
                        avatarUrl = authorAvatar
                    )
                    notifyMentionedUsersInText(
                        text = caption,
                        actor = actorProfile,
                        messagePrefix = "أشار إليك في قصة"
                    )
                }
                onResult(result)
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            repository.deleteStory(storyId)
        }
    }

    fun sendDailySnap(
        rawMediaUri: String,
        caption: String = "",
        onResult: (Result<DailySnap>) -> Unit = {}
    ) {
        val me = currentUser.value
        val uid = _authenticatedUid.value ?: me?.id
        if (uid.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً.")))
            return
        }
        val trimmedMedia = rawMediaUri.trim()
        if (trimmedMedia.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("اختر صورة أو التقط لقطة أولاً.")))
            return
        }
        viewModelScope.launch {
            val snapId = "snap_${java.util.UUID.randomUUID().toString().replace("-", "").take(20)}"
            val mediaResult = PostMediaHelper.compressAndUploadDailySnapImage(
                context = getApplication(),
                rawMediaUri = trimmedMedia,
                snapId = snapId
            )
            val portableMedia = mediaResult.getOrElse { err ->
                onResult(Result.failure(err))
                return@launch
            }
            val now = System.currentTimeMillis()
            val draft = DailySnap(
                snapId = snapId,
                authorId = uid,
                authorName = me?.name?.ifBlank { "مستخدم LAIT PRO" } ?: "مستخدم LAIT PRO",
                authorAvatar = me?.avatarUrl.orEmpty(),
                mediaUrl = portableMedia,
                caption = caption.trim().take(300),
                viewedByIds = emptyList(),
                reactions = emptyMap(),
                createdAt = now,
                expiresAt = now + 86_400_000L,
                status = "ACTIVE"
            )
            val result = repository.createDailySnap(draft)
            result.onSuccess { saved ->
                _dailySnaps.value = (listOf(saved) + _dailySnaps.value).distinctBy { it.snapId }
            }
            onResult(result)
        }
    }

    fun markDailySnapViewed(snapId: String) {
        if (snapId.isBlank()) return
        _locallyViewedSnapIds.value = _locallyViewedSnapIds.value + snapId
        viewModelScope.launch {
            repository.markDailySnapViewed(snapId)
        }
    }

    fun reactToDailySnap(
        snapId: String,
        emoji: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val cleanEmoji = emoji.trim().take(16)
        if (snapId.isBlank() || cleanEmoji.isBlank()) return
        _localSnapReactions.value = _localSnapReactions.value + (snapId to cleanEmoji)
        viewModelScope.launch {
            onResult(repository.reactToDailySnap(snapId, cleanEmoji))
        }
    }

    fun deleteDailySnap(snapId: String) {
        if (snapId.isBlank()) return
        _dailySnaps.value = _dailySnaps.value.filterNot { it.snapId == snapId }
        viewModelScope.launch {
            repository.deleteDailySnap(snapId)
        }
    }

    fun saveTransportAccount(
        account: TransportAccount,
        onDone: (Result<TransportAccount>) -> Unit = {}
    ) {
        val me = currentUser.value
        val uid = _authenticatedUid.value ?: me?.id
        if (uid.isNullOrBlank()) {
            onDone(Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً.")))
            return
        }
        viewModelScope.launch {
            val enriched = account.copy(
                userId = uid,
                fullName = account.fullName.ifBlank { me?.name.orEmpty().ifBlank { "مستخدم litpro" } },
                handle = account.handle.ifBlank { me?.handle.orEmpty() },
                avatarUrl = account.avatarUrl.ifBlank { me?.avatarUrl.orEmpty() },
                phone = account.phone.ifBlank { me?.phone.orEmpty() },
                wilaya = account.wilaya.ifBlank { me?.wilaya.orEmpty().ifBlank { "الجزائر (16)" } }
            )
            onDone(repository.saveTransportAccount(enriched))
        }
    }

    fun toggleDriverOnline(isOnline: Boolean, onDone: (Result<Unit>) -> Unit = {}) {
        val currentAcc = myTransportAccount.value
        if (currentAcc == null) {
            onDone(Result.failure(IllegalStateException("سجّل حساب السائق أولاً.")))
            return
        }
        viewModelScope.launch {
            onDone(repository.setDriverOnlineStatus(isOnline, currentAcc.createdAt))
        }
    }

    fun requestTransportRide(
        ride: TransportRide,
        onDone: (Result<TransportRide>) -> Unit = {}
    ) {
        val me = currentUser.value
        val uid = _authenticatedUid.value ?: me?.id
        if (uid.isNullOrBlank()) {
            onDone(Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً.")))
            return
        }
        val transportAcc = myTransportAccount.value
        viewModelScope.launch {
            val resolvedPhone = ride.passengerPhone.trim()
                .ifBlank { transportAcc?.phone?.ifBlank { me?.phone.orEmpty() } ?: me?.phone.orEmpty() }
            val resolved = ride.copy(
                passengerId = uid,
                passengerName = ride.passengerName.trim()
                    .ifBlank { transportAcc?.fullName?.ifBlank { me?.name.orEmpty() } ?: me?.name.orEmpty().ifBlank { "راكب litpro" } },
                passengerPhone = resolvedPhone
            )
            onDone(repository.requestTransportRide(resolved))
        }
    }

    fun acceptTransportRide(
        ride: TransportRide,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        val driverAcc = myTransportAccount.value
        if (driverAcc == null || driverAcc.role != "DRIVER") {
            onDone(Result.failure(IllegalStateException("سجّل حسابك كسائق لقبول الرحلات.")))
            return
        }
        viewModelScope.launch {
            onDone(repository.acceptTransportRide(ride.rideId, driverAcc, ride.createdAt))
        }
    }

    fun updateTransportRideStatus(
        ride: TransportRide,
        newStatus: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onDone(repository.updateTransportRideStatus(ride.rideId, newStatus, ride.createdAt))
        }
    }

    fun sendLocationMessageToPeer(
        peer: UserProfileEntity,
        locationPayload: String,
        openChatAfterSend: Boolean = true
    ) {
        val meId = _authenticatedUid.value ?: return
        if (peer.id.isBlank() || peer.id == meId || locationPayload.isBlank()) return
        val meName = currentUser.value?.name?.ifBlank { "مستخدم litpro" } ?: "مستخدم litpro"
        viewModelScope.launch {
            try {
                repository.sendMessage(
                    senderId = meId,
                    senderName = meName,
                    receiverId = peer.id,
                    content = locationPayload,
                    mediaType = "LOCATION",
                    ttlHours = 24,
                    isBurnOnRead = false,
                    burnCountdownSeconds = 5
                )
            } catch (e: com.example.util.CryptoSecurityException) {
                com.example.util.CryptoEncryptionManager.reportError(
                    e.localizedMessage ?: "فشل تشفير رسالة الموقع"
                )
            }
        }
        if (openChatAfterSend) {
            openEphemeralChat(peer)
        }
    }

    // Group Chat & Leader / Admin / Deputy Admin Actions
    fun createGroup(
        name: String,
        description: String,
        isDiscoverable: Boolean = true,
        ephemeral24hEnabled: Boolean = true,
        onDone: (Result<GroupChat>) -> Unit = {}
    ) {
        val me = currentUser.value
        val leaderName = me?.name?.ifBlank { "قائد الجروب" } ?: "قائد الجروب"
        viewModelScope.launch {
            val res = repository.createGroup(
                name = name,
                description = description,
                leaderName = leaderName,
                isDiscoverable = isDiscoverable,
                ephemeral24hEnabled = ephemeral24hEnabled
            )
            res.onSuccess { created ->
                _groups.value = (listOf(created) + _groups.value).distinctBy { it.groupId }
                _activeGroupId.value = created.groupId
            }
            onDone(res)
        }
    }

    fun openGroup(group: GroupChat) {
        _activeGroupId.value = group.groupId
    }

    fun closeGroup() {
        _activeGroupId.value = null
    }

    fun requestJoinGroup(group: GroupChat, onDone: (Result<Unit>) -> Unit = {}) {
        val applicantName = currentUser.value?.name?.ifBlank { "عضو" } ?: "عضو"
        viewModelScope.launch {
            onDone(repository.requestJoinGroup(group, applicantName))
        }
    }

    fun cancelJoinGroupRequest(group: GroupChat, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onDone(repository.cancelJoinGroupRequest(group))
        }
    }

    fun admitGroupMember(
        group: GroupChat,
        targetUserId: String,
        targetUserName: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.admitGroupMember(group, targetUserId, targetUserName)
            val me = currentUser.value
            if (res.isSuccess && me != null && targetUserId != me.id) {
                repository.sendActivityNotification(
                    targetUserId = targetUserId,
                    actor = me,
                    type = "GROUP_ADDED",
                    message = "أضافك إلى مجموعة: ${group.name}",
                    relatedGroupId = group.groupId,
                    relatedGroupName = group.name
                )
            }
            onDone(res)
        }
    }

    fun addGroupMember(
        group: GroupChat,
        targetUser: UserProfileEntity,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        admitGroupMember(
            group = group,
            targetUserId = targetUser.id,
            targetUserName = targetUser.name.ifBlank { "عضو" },
            onDone = onDone
        )
    }

    fun recordProfileVisit(peer: UserProfileEntity) {
        val uid = _authenticatedUid.value
            ?: currentUser.value?.id
            ?: com.google.firebase.Firebase.auth.currentUser?.uid
            ?: return
        val fbUser = com.google.firebase.Firebase.auth.currentUser
        val me = currentUser.value
            ?: allUsers.value.firstOrNull { it.id == uid }
            ?: UserProfileEntity(
                id = uid,
                name = fbUser?.displayName?.takeIf { it.isNotBlank() }
                    ?: fbUser?.email?.substringBefore("@")
                    ?: "مستخدم LAIT PRO",
                email = fbUser?.email.orEmpty(),
                avatarUrl = fbUser?.photoUrl?.toString().orEmpty()
            )
        if (peer.id.isBlank() || peer.id == me.id) return
        val now = System.currentTimeMillis()
        val pairKey = "${me.id}__${peer.id}"
        val lastMemoryVisit = lastProfileVisitSentAtMs[pairKey] ?: 0L
        if (now - lastMemoryVisit < PROFILE_VISIT_COOLDOWN_MS) return

        val prefs = getApplication<Application>().getSharedPreferences(PREFS_ACTIVITY_COOLDOWN, Context.MODE_PRIVATE)
        val lastPersistedVisit = prefs.getLong(pairKey, 0L)
        if (now - lastPersistedVisit < PROFILE_VISIT_COOLDOWN_MS) {
            lastProfileVisitSentAtMs[pairKey] = lastPersistedVisit
            return
        }

        lastProfileVisitSentAtMs[pairKey] = now
        prefs.edit().putLong(pairKey, now).apply()
        val visitorContext = buildList {
            if (me.handle.isNotBlank()) add("@${me.handle.trimStart('@')}")
            if (me.wilaya.isNotBlank()) add(me.wilaya)
        }.joinToString(" • ")
        val visitMsg = if (visitorContext.isNotBlank()) {
            "قام بزيارة ملفك الشخصي ($visitorContext)"
        } else {
            "قام بزيارة ملفك الشخصي"
        }
        viewModelScope.launch {
            repository.sendActivityNotification(
                targetUserId = peer.id,
                actor = me,
                type = "PROFILE_VISIT",
                message = visitMsg
            )
        }
    }

    private suspend fun notifyMentionedUsersInText(
        text: String,
        actor: UserProfileEntity,
        messagePrefix: String,
        relatedPostId: String = ""
    ) {
        val mentioned = MentionParser.extractMentionedUsers(
            text = text,
            users = allUsers.value,
            excludeUserIds = setOf(actor.id)
        )
        if (mentioned.isEmpty()) return
        val snippet = text.trim().take(65)
        val msg = if (snippet.isNotBlank()) "$messagePrefix: $snippet" else messagePrefix
        mentioned.forEach { target ->
            repository.sendActivityNotification(
                targetUserId = target.id,
                actor = actor,
                type = "MENTION",
                message = msg,
                relatedPostId = relatedPostId
            )
        }
    }

    fun rejectGroupJoinRequest(
        group: GroupChat,
        targetUserId: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onDone(repository.rejectGroupJoinRequest(group, targetUserId))
        }
    }

    fun updateGroupMemberRole(
        group: GroupChat,
        targetUserId: String,
        role: GroupRole,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onDone(repository.updateGroupMemberRole(group, targetUserId, role))
        }
    }

    fun removeOrLeaveGroupMember(
        group: GroupChat,
        targetUserId: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        val meId = _authenticatedUid.value
        viewModelScope.launch {
            val res = repository.removeOrLeaveGroupMember(group, targetUserId)
            if (res.isSuccess && targetUserId == meId && _activeGroupId.value == group.groupId) {
                _activeGroupId.value = null
            }
            onDone(res)
        }
    }

    fun sendGroupMessage(
        group: GroupChat,
        content: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        val senderName = currentUser.value?.name?.ifBlank { "عضو" } ?: "عضو"
        viewModelScope.launch {
            onDone(repository.sendGroupMessage(group, senderName, content, ttlHours = 24))
        }
    }

    fun deleteGroupMessage(
        groupId: String,
        messageId: String,
        onDone: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onDone(repository.deleteGroupMessage(groupId, messageId))
        }
    }

    companion object {
        private const val TYPING_IDLE_DEBOUNCE_MS = 3500L
        private const val TYPING_HEARTBEAT_INTERVAL_MS = 4000L
        private const val TYPING_STALE_TIMEOUT_MS = 10_000L
        private const val RING_TIMEOUT_MS = 30_000L
        private const val MISSED_DISPLAY_MS = 3_000L
        private const val PROFILE_VISIT_COOLDOWN_MS = 2L * 60_000L
        private const val PREFS_ACTIVITY_COOLDOWN = "laitpro_activity_cooldowns"
    }
}

fun computeMutualFriendIds(
    myUid: String?,
    incomingFriendRequests: List<FriendRequestItem>,
    sentFriendRequests: List<FriendRequestItem>,
    followingIds: Set<String>,
    followersIds: Set<String>,
    blockedIds: Set<String>
): Set<String> {
    val cleanBlocked = blockedIds.filter { it.isNotBlank() }.toSet()
    val acceptedIncoming = incomingFriendRequests
        .asSequence()
        .filter { it.status.equals("ACCEPTED", ignoreCase = true) && it.senderId.isNotBlank() }
        .map { it.senderId }
        .toSet()
    val acceptedSent = sentFriendRequests
        .asSequence()
        .filter { it.status.equals("ACCEPTED", ignoreCase = true) && it.receiverId.isNotBlank() }
        .map { it.receiverId }
        .toSet()
    val mutualFollows = followingIds
        .asSequence()
        .filter { it.isNotBlank() && followersIds.contains(it) }
        .toSet()

    val result = HashSet<String>()
    if (!myUid.isNullOrBlank()) result.add(myUid)
    result.addAll(acceptedIncoming)
    result.addAll(acceptedSent)
    result.addAll(mutualFollows)
    result.removeAll(cleanBlocked)
    return result
}

fun filterStoriesForFriends(
    stories: List<StoryEntity>,
    friendIds: Set<String>,
    targetBusiness: Boolean
): List<StoryEntity> {
    if (friendIds.isEmpty()) return emptyList()
    return stories
        .filter { story -> story.authorId.isNotBlank() && friendIds.contains(story.authorId) }
        .sortedWith(
            compareByDescending<StoryEntity> { it.isBusiness == targetBusiness }
                .thenByDescending { it.createdAt }
        )
}
