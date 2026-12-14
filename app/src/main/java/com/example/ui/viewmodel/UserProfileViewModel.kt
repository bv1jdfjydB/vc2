package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.ProfileMode
import com.example.data.model.UserProfile
import com.example.data.model.VerificationBadgeStatus
import com.example.data.repository.AppRepository
import com.example.service.FirestoreService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * UI State for the Hybrid User Profile (Social <-> Business/Investor Modes)
 */
data class ProfileUiState(
    val isLoading: Boolean = false,
    val profile: UserProfile = UserProfile(),
    val activeMode: ProfileMode = ProfileMode.SOCIAL,
    val isSwitchingMode: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
) {
    val isBusinessMode: Boolean
        get() = activeMode.isBusinessOrInvestor

    val isInvestorMode: Boolean
        get() = activeMode == ProfileMode.INVESTOR

    val isVerified: Boolean
        get() = profile.verificationStatus.isVerified
}

/**
 * ViewModel dedicated to User Profile management and mode switching
 * between Social networking and Business/Investor identities.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    val repository = AppRepository(
        userDao = database.userDao(),
        messageDao = database.messageDao(),
        voiceRoomDao = database.voiceRoomDao(),
        socialFeedDao = database.socialFeedDao(),
        kycDao = database.kycDao(),
        wholesaleProductDao = database.wholesaleProductDao(),
        firestoreService = FirestoreService.getInstance(application),
        savedPostDao = database.savedPostDao()
    )

    private val _activeMode = MutableStateFlow(ProfileMode.SOCIAL)
    val activeMode: StateFlow<ProfileMode> = _activeMode.asStateFlow()

    private val _isSwitchingMode = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val authUidFlow = callbackFlow {
        val auth = Firebase.auth
        trySend(auth.currentUser?.uid)
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    // Reactive Profile entity from Room Database scoped to authenticated uid
    private val userEntityFlow = authUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null) else repository.getUser(uid)
    }

    // Combined UI State Flow
    val uiState: StateFlow<ProfileUiState> = combine(
        userEntityFlow,
        _activeMode,
        _isSwitchingMode,
        _statusMessage,
        _errorMessage
    ) { entity, mode, isSwitching, statusMsg, errorMsg ->
        val userProfile = UserProfile.fromEntity(entity, preferredMode = mode)
        ProfileUiState(
            isLoading = entity == null,
            profile = userProfile,
            activeMode = mode,
            isSwitchingMode = isSwitching,
            successMessage = statusMsg,
            errorMessage = errorMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProfileUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            userEntityFlow.collect { entity ->
                if (entity != null) {
                    when (entity.accountType.uppercase()) {
                        "INVESTOR" -> _activeMode.value = ProfileMode.INVESTOR
                        "BUSINESS" -> _activeMode.value = ProfileMode.BUSINESS
                        else -> _activeMode.value = ProfileMode.SOCIAL
                    }
                }
            }
        }
    }

    /**
     * Switch directly to a specific Profile Mode (SOCIAL, BUSINESS, or INVESTOR)
     */
    fun switchMode(targetMode: ProfileMode) {
        if (_activeMode.value == targetMode) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        _isSwitchingMode.value = true
        _activeMode.value = targetMode

        viewModelScope.launch {
            try {
                val current = uiState.value.profile.copy(id = uid)
                val newAccountType = when (targetMode) {
                    ProfileMode.SOCIAL -> "STANDARD"
                    ProfileMode.BUSINESS -> "BUSINESS"
                    ProfileMode.INVESTOR -> "INVESTOR"
                }
                val updated = current.toEntity().copy(id = uid, accountType = newAccountType)
                repository.saveUser(updated)
                _statusMessage.value = "Switched to ${targetMode.label}"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to switch mode: ${e.localizedMessage}"
            } finally {
                _isSwitchingMode.value = false
            }
        }
    }

    /**
     * Toggle seamlessly between Social Mode and Business Mode
     */
    fun toggleMode() {
        val current = _activeMode.value
        val nextMode = if (current.isBusinessOrInvestor) ProfileMode.SOCIAL else ProfileMode.BUSINESS
        switchMode(nextMode)
    }

    /**
     * Update Social Identity details (Bio, Handle, Name, Location, Avatar)
     */
    fun updateSocialProfile(
        name: String,
        handle: String,
        bio: String,
        wilaya: String,
        avatarUrl: String
    ) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                val current = uiState.value.profile
                val updated = current.copy(
                    id = uid,
                    socialProfile = current.socialProfile.copy(
                        name = name,
                        handle = handle,
                        bio = bio,
                        wilaya = wilaya,
                        avatarUrl = avatarUrl
                    )
                )
                repository.saveUser(updated.toEntity())
                _statusMessage.value = "Social Profile Updated"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save profile: ${e.localizedMessage}"
            }
        }
    }

    /**
     * Update Business / Startup details (Company Name, Headline, Sector, Valuation, Stage)
     */
    fun updateBusinessProfile(
        companyName: String,
        headline: String,
        sector: String,
        valuation: String,
        stage: String = "Seed Stage",
        website: String = "https://startup.dz"
    ) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                val current = uiState.value.profile
                val updated = current.copy(
                    id = uid,
                    businessProfile = current.businessProfile.copy(
                        companyName = companyName,
                        headline = headline,
                        sector = sector,
                        portfolioValuation = valuation,
                        startupStage = stage,
                        websiteUrl = website
                    )
                )
                repository.saveUser(updated.toEntity())
                _statusMessage.value = "Business Profile Updated"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to update business profile: ${e.localizedMessage}"
            }
        }
    }

    /**
     * Persist an entire UserProfile object to the database
     */
    fun saveProfile(profile: UserProfile) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                repository.saveUser(profile.copy(id = uid).toEntity())
                _statusMessage.value = "Profile saved successfully"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save profile: ${e.localizedMessage}"
            }
        }
    }

    /**
     * Update verification badge status (KYC approval)
     */
    fun updateVerificationStatus(status: VerificationBadgeStatus) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                repository.updateVerificationStatus(uid, status.name)
                _statusMessage.value = "Verification status updated: ${status.name}"
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage
            }
        }
    }

    /**
     * Clear active status or error message
     */
    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }
}
