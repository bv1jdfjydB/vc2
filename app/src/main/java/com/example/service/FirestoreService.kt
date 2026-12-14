package com.example.service

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.ActivityNotification
import com.example.data.model.DailySnap
import com.example.data.model.FriendRequestItem
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupRole
import com.example.data.model.ModerationReport
import com.example.data.model.PremiumTier
import com.example.data.model.StoreOrder
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.data.model.UserSubscription
import com.example.data.model.VideoCallSession
import com.example.ui.components.PostComment
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.util.Date
import java.util.UUID

data class FirestoreReadReceiptEvent(
    val messageId: String,
    val isRead: Boolean,
    val readAt: Long?
)

sealed class PrivateProfileFetchResult {
    data class Found(val profile: UserProfileEntity) : PrivateProfileFetchResult()
    object NotFound : PrivateProfileFetchResult()
    data class Error(val exception: Exception) : PrivateProfileFetchResult()
}

data class FirestorePageResult<T>(
    val items: List<T>,
    val lastDocument: DocumentSnapshot?
)

data class AgoraTokenPayload(
    val token: String,
    val appId: String,
    val channelId: String,
    val uid: Int,
    val expiresAtMs: Long
)

/**
 * Online Cloud Firestore Service for izem.
 * Uses the provisioned named Enterprise Firestore database ID from R.string.firestore_database_id,
 * enables persistent local cache across restarts, gates all queries/writes behind Firebase Auth,
 * uses FieldValue.serverTimestamp(), and matches firestore.rules & firebase-blueprint.json 1:1.
 */
class FirestoreService private constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ).apply {
            try {
                firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            } catch (_: Exception) {
                // Settings already configured on this Firestore instance
            }
        }
    )

    private val backgroundCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _realtimeStatusUpdates = MutableSharedFlow<FirestoreReadReceiptEvent>(
        replay = 1,
        extraBufferCapacity = 64
    )
    val realtimeStatusUpdates: SharedFlow<FirestoreReadReceiptEvent> = _realtimeStatusUpdates.asSharedFlow()

    // ==========================================
    // USER PROFILES (Private PII + Public Directory)
    // ==========================================

    suspend fun saveUserProfile(profile: UserProfileEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before saving profile."))
        if (profile.id != uid) {
            return Result.failure(IllegalStateException("Refusing cross-user profile write for ${profile.id}."))
        }

        val privatePath = "$COLLECTION_USERS/$uid"
        val publicPath = "$COLLECTION_PUBLIC_PROFILES/$uid"

        val validAccountType = when (profile.accountType.uppercase()) {
            "BUSINESS", "INVESTOR" -> profile.accountType.uppercase()
            else -> "STANDARD"
        }
        val validVerification = when (profile.verificationStatus.uppercase()) {
            "PENDING_KYC", "VERIFIED_BUSINESS", "VERIFIED_INVESTOR" -> profile.verificationStatus.uppercase()
            else -> "UNVERIFIED"
        }

        val validWholesaleStatus = when (profile.wholesaleStatus.uppercase()) {
            "PENDING_REVIEW", "ACTIVATED" -> profile.wholesaleStatus.uppercase()
            else -> "NONE"
        }
        val validPremiumTier = when (profile.premiumTier.uppercase()) {
            "PRO", "BUSINESS_VIP" -> profile.premiumTier.uppercase()
            else -> "FREE"
        }

        return try {
            // 1. Private /users/{uid} write (Create vs Update preserves userId & createdAt)
            val privateDocRef = db.collection(COLLECTION_USERS).document(uid)
            val privateExists = privateDocRef.get().await().exists()
            if (!privateExists) {
                val createPrivateData = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", profile.name.take(120))
                    put("firstName", profile.firstName.take(80))
                    put("lastName", profile.lastName.take(80))
                    put("handle", profile.handle.take(80))
                    put("accountType", validAccountType)
                    put("verificationStatus", validVerification)
                    put("wilaya", profile.wilaya.take(100))
                    put("companyName", profile.companyName.take(150))
                    put("bio", profile.bio.take(600))
                    put("portfolioValuation", profile.portfolioValuation.take(80))
                    put("avatarUrl", profile.avatarUrl.take(350000))
                    put("phone", profile.phone.take(40))
                    put("email", profile.email.take(160))
                    put("isProfileCompleted", profile.isProfileCompleted)
                    put("wholesaleStatus", "NONE")
                    put("wholesaleRequestedAt", 0L)
                    put("wholesaleActivationAt", 0L)
                    put("wholesaleStoreName", profile.wholesaleStoreName.take(150))
                    put("wholesaleLicenseNumber", profile.wholesaleLicenseNumber.take(80))
                    put("premiumTier", validPremiumTier)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                privateDocRef.set(createPrivateData).await()
            } else {
                val updatePrivateData = mapOf<String, Any>(
                    "name" to profile.name.take(120),
                    "firstName" to profile.firstName.take(80),
                    "lastName" to profile.lastName.take(80),
                    "handle" to profile.handle.take(80),
                    "accountType" to validAccountType,
                    "verificationStatus" to validVerification,
                    "wilaya" to profile.wilaya.take(100),
                    "companyName" to profile.companyName.take(150),
                    "bio" to profile.bio.take(600),
                    "portfolioValuation" to profile.portfolioValuation.take(80),
                    "avatarUrl" to profile.avatarUrl.take(350000),
                    "phone" to profile.phone.take(40),
                    "email" to profile.email.take(160),
                    "isProfileCompleted" to profile.isProfileCompleted,
                    "wholesaleStatus" to validWholesaleStatus,
                    "wholesaleRequestedAt" to profile.wholesaleRequestedAt.coerceAtLeast(0L),
                    "wholesaleActivationAt" to profile.wholesaleActivationAt.coerceAtLeast(0L),
                    "wholesaleStoreName" to profile.wholesaleStoreName.take(150),
                    "wholesaleLicenseNumber" to profile.wholesaleLicenseNumber.take(80),
                    "premiumTier" to validPremiumTier,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                privateDocRef.update(updatePrivateData).await()
            }

            // 2. Public /public_profiles/{uid} write (Excludes PII: email, phone, licenseNumber)
            val publicDocRef = db.collection(COLLECTION_PUBLIC_PROFILES).document(uid)
            val publicExists = publicDocRef.get().await().exists()
            if (!publicExists) {
                val createPublicData = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", profile.name.take(120))
                    put("handle", profile.handle.take(80))
                    put("accountType", validAccountType)
                    put("verificationStatus", validVerification)
                    put("wilaya", profile.wilaya.take(100))
                    put("companyName", profile.companyName.take(150))
                    put("bio", profile.bio.take(600))
                    put("portfolioValuation", profile.portfolioValuation.take(80))
                    put("avatarUrl", profile.avatarUrl.take(350000))
                    put("isProfileCompleted", profile.isProfileCompleted)
                    put("discoverable", true)
                    put("wholesaleStatus", "NONE")
                    put("wholesaleRequestedAt", 0L)
                    put("wholesaleActivationAt", 0L)
                    put("wholesaleStoreName", profile.wholesaleStoreName.take(150))
                    put("premiumTier", validPremiumTier)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                publicDocRef.set(createPublicData).await()
            } else {
                val updatePublicData = mapOf<String, Any>(
                    "name" to profile.name.take(120),
                    "handle" to profile.handle.take(80),
                    "accountType" to validAccountType,
                    "verificationStatus" to validVerification,
                    "wilaya" to profile.wilaya.take(100),
                    "companyName" to profile.companyName.take(150),
                    "bio" to profile.bio.take(600),
                    "portfolioValuation" to profile.portfolioValuation.take(80),
                    "avatarUrl" to profile.avatarUrl.take(350000),
                    "isProfileCompleted" to profile.isProfileCompleted,
                    "discoverable" to true,
                    "wholesaleStatus" to validWholesaleStatus,
                    "wholesaleRequestedAt" to profile.wholesaleRequestedAt.coerceAtLeast(0L),
                    "wholesaleActivationAt" to profile.wholesaleActivationAt.coerceAtLeast(0L),
                    "wholesaleStoreName" to profile.wholesaleStoreName.take(150),
                    "premiumTier" to validPremiumTier,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                publicDocRef.update(updatePublicData).await()
            }

            Log.d(TAG, "Saved private & public profile to Firestore: $uid")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$privatePath / $publicPath")
            Result.failure(e)
        }
    }

    suspend fun updateFcmToken(token: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in."))
        val cleanToken = token.trim().take(512)
        if (cleanToken.isBlank()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$uid"
        return try {
            val docRef = db.collection(COLLECTION_USERS).document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchPrivateUserProfileResult(userId: String): PrivateProfileFetchResult {
        val uid = auth.currentUser?.uid
            ?: return PrivateProfileFetchResult.Error(IllegalStateException("User is not signed in."))
        if (uid != userId) {
            return PrivateProfileFetchResult.Error(IllegalStateException("Cross-user private profile read denied."))
        }
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val snap = db.collection(COLLECTION_USERS).document(userId).get().await()
            if (snap.exists()) {
                PrivateProfileFetchResult.Found(
                    mapDocumentToUserProfile(snap.id, snap.data ?: emptyMap())
                )
            } else if (snap.metadata.isFromCache) {
                PrivateProfileFetchResult.Error(
                    IllegalStateException("Offline cache miss for $path; skipping destructive reset.")
                )
            } else {
                PrivateProfileFetchResult.NotFound
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            PrivateProfileFetchResult.Error(e)
        }
    }

    suspend fun getPrivateUserProfile(userId: String): UserProfileEntity? {
        return (fetchPrivateUserProfileResult(userId) as? PrivateProfileFetchResult.Found)?.profile
    }

    fun observeUserProfile(userId: String): Flow<UserProfileEntity?> {
        val uid = auth.currentUser?.uid ?: return flowOf(null)
        if (uid != userId) return flowOf(null)
        val path = "$COLLECTION_USERS/$userId"

        return db.collection(COLLECTION_USERS)
            .document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    mapDocumentToUserProfile(snapshot.id, snapshot.data ?: emptyMap())
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, path)
                emit(null)
            }
    }

    /**
     * Real-time stream of discoverable public user profiles (/public_profiles).
     * Query includes whereEqualTo("discoverable", true) to match firestore.rules list rule.
     */
    fun observeAllUsers(): Flow<List<UserProfileEntity>> {
        if (auth.currentUser == null) return flowOf(emptyList())

        return db.collection(COLLECTION_PUBLIC_PROFILES)
            .whereEqualTo("discoverable", true)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.map { doc ->
                    mapDocumentToUserProfile(doc.id, doc.data ?: emptyMap())
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_PUBLIC_PROFILES)
                emit(emptyList())
            }
    }

    private fun mapDocumentToUserProfile(docId: String, data: Map<String, Any>): UserProfileEntity {
        return UserProfileEntity(
            id = docId,
            name = data["name"] as? String ?: "",
            handle = data["handle"] as? String ?: "",
            accountType = data["accountType"] as? String ?: "STANDARD",
            verificationStatus = data["verificationStatus"] as? String ?: "UNVERIFIED",
            wilaya = data["wilaya"] as? String ?: "",
            companyName = data["companyName"] as? String ?: "",
            bio = data["bio"] as? String ?: "",
            portfolioValuation = data["portfolioValuation"] as? String ?: "",
            avatarUrl = data["avatarUrl"] as? String ?: "",
            phone = data["phone"] as? String ?: "",
            email = data["email"] as? String ?: "",
            firstName = data["firstName"] as? String ?: "",
            lastName = data["lastName"] as? String ?: "",
            isProfileCompleted = data["isProfileCompleted"] as? Boolean ?: false,
            wholesaleStatus = data["wholesaleStatus"] as? String ?: "NONE",
            wholesaleRequestedAt = (data["wholesaleRequestedAt"] as? Number)?.toLong() ?: 0L,
            wholesaleActivationAt = (data["wholesaleActivationAt"] as? Number)?.toLong() ?: 0L,
            wholesaleStoreName = data["wholesaleStoreName"] as? String ?: "",
            wholesaleLicenseNumber = data["wholesaleLicenseNumber"] as? String ?: "",
            premiumTier = data["premiumTier"] as? String ?: "FREE"
        )
    }

    // ==========================================
    // EPHEMERAL ENCRYPTED CHAT MESSAGES
    // ==========================================

    suspend fun sendMessage(message: EphemeralMessageEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before sending messages."))

        val path = "$COLLECTION_MESSAGES/${message.id}"
        val validMediaType = when (message.mediaType.uppercase()) {
            "TEXT", "VOICE", "IMAGE", "VIDEO", "BURN_ON_READ", "LOCATION" -> message.mediaType.uppercase()
            else -> "TEXT"
        }

        val resolvedExpiresAt = maxOf(message.expiresAt, message.createdAt)
        val data = buildMap<String, Any> {
            put("senderId", uid)
            put("senderName", message.senderName.take(120))
            put("receiverId", message.receiverId.take(128))
            put("content", message.content.take(850000))
            put("mediaType", validMediaType)
            put("createdAt", message.createdAt)
            put("expiresAt", resolvedExpiresAt)
            put("isRead", message.isRead)
            message.readAt?.let { put("readAt", it) }
            put("isSelfDestructed", message.isSelfDestructed)
            put("isBurnOnRead", message.isBurnOnRead)
            put("isSaved", message.isSaved)
            val parsedReactions = message.parsedReactions()
            if (parsedReactions.isNotEmpty()) {
                put("reactions", parsedReactions)
            }
            if (message.audioUrl.isNotBlank()) {
                put("audioUrl", message.audioUrl.take(2048))
            }
            if (message.durationMs > 0L) {
                put("durationMs", message.durationMs.coerceIn(1L, 300_000L))
            }
            val waveformList = message.parsedWaveform()
            if (waveformList.isNotEmpty()) {
                put("waveform", waveformList)
            }
            put("burnCountdownSeconds", message.burnCountdownSeconds.coerceIn(1, 300))
            put("participants", listOf(uid, message.receiverId.take(128)))
            if (!message.isSaved) {
                put("ttlExpireAt", Timestamp(Date(resolvedExpiresAt)))
            }
            put("serverCreatedAt", FieldValue.serverTimestamp())
        }

        return try {
            db.collection(COLLECTION_MESSAGES)
                .document(message.id)
                .set(data)
                .await()
            Log.d(TAG, "Message sent to Firestore: ${message.id}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Real-time stream of all active messages involving the authenticated user.
     * Scoped by whereArrayContains("participants", userId) to match firestore.rules.
     */
    fun observeAllUserMessages(userId: String): Flow<List<EphemeralMessageEntity>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())

        return db.collection(COLLECTION_MESSAGES)
            .whereArrayContains("participants", uid)
            .snapshots()
            .map { snapshots ->
                val now = System.currentTimeMillis()
                val expiredRefs = mutableListOf<DocumentReference>()
                val activeMessages = snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val isMsgRead = data["isRead"] as? Boolean ?: false
                    if (isMsgRead) {
                        val readAt = (data["readAt"] as? Number)?.toLong()
                        _realtimeStatusUpdates.tryEmit(FirestoreReadReceiptEvent(doc.id, true, readAt))
                    }
                    val mapped = mapDocumentToMessage(doc.id, data)
                    val isExpired24h = !mapped.isSaved &&
                        (mapped.expiresAt <= now || (now - mapped.createdAt) >= MESSAGE_MAX_AGE_MS)
                    if (mapped.isSelfDestructed || isExpired24h) {
                        expiredRefs.add(doc.reference)
                        null
                    } else {
                        mapped
                    }
                }.sortedBy { it.createdAt }

                if (expiredRefs.isNotEmpty()) {
                    backgroundCleanupScope.launch {
                        deleteDocumentReferencesInBatches(expiredRefs)
                    }
                }
                activeMessages
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_MESSAGES)
                emit(emptyList())
            }
    }

    /**
     * Actively deletes expired 24-hour (and self-destructed) unsaved messages from Firestore.
     */
    suspend fun purgeExpiredFirestoreMessages(
        userId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Int> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        if (uid != userId) return Result.success(0)

        return try {
            val snapshots = db.collection(COLLECTION_MESSAGES)
                .whereArrayContains("participants", uid)
                .get()
                .await()
            val expiredRefs = snapshots.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val mapped = mapDocumentToMessage(doc.id, data)
                val isExpired24h = !mapped.isSaved &&
                    (mapped.expiresAt <= nowMs || (nowMs - mapped.createdAt) >= MESSAGE_MAX_AGE_MS)
                val isBurnExpired = !mapped.isSaved &&
                    mapped.isBurnOnRead &&
                    mapped.isRead &&
                    mapped.readAt != null &&
                    (nowMs - mapped.readAt) >= (mapped.burnCountdownSeconds * 1000L)
                if (mapped.isSelfDestructed || isExpired24h || isBurnExpired) doc.reference else null
            }
            val deletedCount = deleteDocumentReferencesInBatches(expiredRefs)
            if (deletedCount > 0) {
                Log.d(TAG, "Auto-deleted $deletedCount expired 24h message(s) from Firestore")
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, COLLECTION_MESSAGES)
            Result.failure(e)
        }
    }

    private suspend fun deleteDocumentReferencesInBatches(refs: List<DocumentReference>): Int {
        if (refs.isEmpty()) return 0
        var deletedTotal = 0
        for (chunk in refs.chunked(450)) {
            try {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
                deletedTotal += chunk.size
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed batch delete of ${chunk.size} expired Firestore docs: ${e.message}")
            }
        }
        return deletedTotal
    }

    /**
     * One-shot fetch of discoverable public user profiles for 10-second periodic sync.
     */
    suspend fun fetchDiscoverablePublicUsers(): List<UserProfileEntity> {
        if (auth.currentUser == null) return emptyList()
        return try {
            val snapshots = db.collection(COLLECTION_PUBLIC_PROFILES)
                .whereEqualTo("discoverable", true)
                .get()
                .await()
            snapshots.documents.map { doc ->
                mapDocumentToUserProfile(doc.id, doc.data ?: emptyMap())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic public users refresh failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * One-shot fetch of active messages involving the authenticated user for 10-second periodic sync.
     * Also sweeps expired 24h messages out of Firestore automatically.
     */
    suspend fun fetchAllUserMessagesOnce(userId: String): List<EphemeralMessageEntity> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        if (uid != userId) return emptyList()
        return try {
            val now = System.currentTimeMillis()
            val snapshots = db.collection(COLLECTION_MESSAGES)
                .whereArrayContains("participants", uid)
                .get()
                .await()
            val expiredRefs = mutableListOf<DocumentReference>()
            val active = snapshots.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val mapped = mapDocumentToMessage(doc.id, data)
                val isExpired24h = !mapped.isSaved &&
                    (mapped.expiresAt <= now || (now - mapped.createdAt) >= MESSAGE_MAX_AGE_MS)
                if (mapped.isSelfDestructed || isExpired24h) {
                    expiredRefs.add(doc.reference)
                    null
                } else {
                    mapped
                }
            }.sortedBy { it.createdAt }
            if (expiredRefs.isNotEmpty()) {
                deleteDocumentReferencesInBatches(expiredRefs)
            }
            active
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic messages refresh failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchUnreadIncomingMessagesOnce(userId: String): List<EphemeralMessageEntity> {
        return fetchAllUserMessagesOnce(userId).filter { msg ->
            msg.receiverId == userId && !msg.isRead && !msg.isSelfDestructed
        }
    }

    fun observeConversation(userId: String, peerId: String): Flow<List<EphemeralMessageEntity>> {
        return observeAllUserMessages(userId).map { allMessages ->
            allMessages.filter { msg ->
                (msg.senderId == userId && msg.receiverId == peerId) ||
                    (msg.senderId == peerId && msg.receiverId == userId)
            }.sortedBy { it.createdAt }
        }
    }

    suspend fun updateMessageReadStatus(messageId: String, readTime: Long): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        _realtimeStatusUpdates.tryEmit(FirestoreReadReceiptEvent(messageId, true, readTime))
        val path = "$COLLECTION_MESSAGES/$messageId"

        return try {
            db.collection(COLLECTION_MESSAGES)
                .document(messageId)
                .update(
                    mapOf(
                        "isRead" to true,
                        "readAt" to readTime
                    )
                )
                .await()
            Log.d(TAG, "Message read receipt updated in Firestore: $messageId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessageSelfDestructed(messageId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_MESSAGES/$messageId"
        return try {
            db.collection(COLLECTION_MESSAGES)
                .document(messageId)
                .update("isSelfDestructed", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessageSavedStatus(messageId: String, isSaved: Boolean): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_MESSAGES/$messageId"
        return try {
            val updates = if (isSaved) {
                mapOf<String, Any>(
                    "isSaved" to true,
                    "ttlExpireAt" to FieldValue.delete()
                )
            } else {
                mapOf<String, Any>(
                    "isSaved" to false,
                    "ttlExpireAt" to Timestamp(Date(System.currentTimeMillis() + MESSAGE_MAX_AGE_MS))
                )
            }
            db.collection(COLLECTION_MESSAGES)
                .document(messageId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessageReaction(messageId: String, emoji: String?): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_MESSAGES/$messageId"
        val cleanEmoji = emoji?.trim()?.take(16)?.takeIf { it.isNotBlank() }
        val updateValue: Any = cleanEmoji ?: FieldValue.delete()
        return try {
            db.collection(COLLECTION_MESSAGES)
                .document(messageId)
                .update(mapOf("reactions.$uid" to updateValue))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ==========================================
    // REAL-TIME CHAT TYPING INDICATORS
    // ==========================================

    suspend fun setTypingStatus(receiverId: String, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before updating typing status."))
        val targetId = receiverId.trim().take(128)
        if (targetId.isBlank() || targetId == uid) {
            return Result.success(Unit)
        }

        val safeSender = uid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val safeReceiver = targetId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docId = "${safeSender}_to_${safeReceiver}".take(128)
        val path = "$COLLECTION_TYPING_STATUS/$docId"

        val data = mapOf<String, Any>(
            "senderId" to uid,
            "receiverId" to targetId,
            "isTyping" to isTyping,
            "updatedAtMs" to System.currentTimeMillis().coerceAtLeast(1L),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_TYPING_STATUS)
                .document(docId)
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeIncomingTypingPeers(userId: String): Flow<Map<String, Long>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyMap())
        if (uid != userId) return flowOf(emptyMap())

        return db.collection(COLLECTION_TYPING_STATUS)
            .whereEqualTo("receiverId", uid)
            .snapshots()
            .map { snapshots ->
                buildMap<String, Long> {
                    snapshots.documents.forEach { doc ->
                        val data = doc.data ?: return@forEach
                        val senderId = data["senderId"] as? String ?: return@forEach
                        val active = data["isTyping"] as? Boolean ?: false
                        val updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L
                        if (active && senderId.isNotBlank() && senderId != uid) {
                            put(senderId, updatedAtMs)
                        }
                    }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_TYPING_STATUS)
                emit(emptyMap())
            }
    }

    private fun mapDocumentToMessage(docId: String, data: Map<String, Any>): EphemeralMessageEntity {
        val reactionsMap = (data["reactions"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
            val keyStr = k as? String
            val valStr = v as? String
            if (!keyStr.isNullOrBlank() && !valStr.isNullOrBlank()) keyStr to valStr else null
        }?.toMap().orEmpty()
        val waveformList = (data["waveform"] as? List<*>)?.mapNotNull {
            (it as? Number)?.toInt()?.coerceIn(5, 100)
        }.orEmpty()

        return EphemeralMessageEntity(
            id = docId,
            senderId = data["senderId"] as? String ?: "",
            senderName = data["senderName"] as? String ?: "",
            receiverId = data["receiverId"] as? String ?: "",
            content = data["content"] as? String ?: "",
            mediaType = data["mediaType"] as? String ?: "TEXT",
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (System.currentTimeMillis() + 86400000L),
            isRead = data["isRead"] as? Boolean ?: false,
            readAt = (data["readAt"] as? Number)?.toLong(),
            isSelfDestructed = data["isSelfDestructed"] as? Boolean ?: false,
            isBurnOnRead = data["isBurnOnRead"] as? Boolean ?: false,
            burnCountdownSeconds = (data["burnCountdownSeconds"] as? Number)?.toInt() ?: 5,
            isSaved = data["isSaved"] as? Boolean ?: false,
            reactionsJson = EphemeralMessageEntity.serializeReactionsJson(reactionsMap),
            audioUrl = data["audioUrl"] as? String ?: "",
            durationMs = (data["durationMs"] as? Number)?.toLong() ?: 0L,
            waveform = EphemeralMessageEntity.serializeWaveformJson(waveformList)
        )
    }

    // ==========================================
    // SOCIAL & BUSINESS POSTS
    // ==========================================

    suspend fun savePost(post: SocialPostEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before posting."))

        val path = "$COLLECTION_POSTS/${post.id}"
        val resolvedMediaType = when {
            post.isReel || post.postType == "REEL" -> "REEL"
            post.videoUrl.isNotBlank() -> "VIDEO"
            post.imageUrl.isNotBlank() -> "IMAGE"
            post.isVoicePost -> "VOICE"
            else -> "TEXT"
        }
        val data = mapOf<String, Any>(
            "authorId" to uid,
            "authorName" to post.authorName.ifBlank { "مستخدم litpro" }.take(120),
            "authorHandle" to post.authorHandle.take(80),
            "authorType" to post.authorType.take(40),
            "authorVerification" to post.authorVerification.take(40),
            "content" to post.content.ifBlank { " " }.take(5000),
            "imageUrl" to post.imageUrl.take(750000),
            "videoUrl" to post.videoUrl.take(1500),
            "thumbnailUrl" to post.thumbnailUrl.take(750000),
            "audioUrl" to post.audioUrl.take(750000),
            "mediaType" to resolvedMediaType.take(40),
            "isBusinessPost" to post.isBusinessPost,
            "investmentTarget" to post.investmentTarget.take(100),
            "wilaya" to post.wilaya.take(100),
            "likesCount" to post.likesCount.coerceAtLeast(0),
            "commentsCount" to post.commentsCount.coerceAtLeast(0),
            "sharesCount" to post.sharesCount.coerceAtLeast(0),
            "timestamp" to post.timestamp.coerceAtLeast(1L),
            "postType" to post.postType.take(40),
            "isVoicePost" to post.isVoicePost,
            "voiceDurationSeconds" to post.voiceDurationSeconds.coerceIn(0, 3600),
            "priceOrBudget" to post.priceOrBudget.take(100),
            "professionTag" to post.professionTag.take(100),
            "isWorkerAvailable" to post.isWorkerAvailable,
            "rating" to post.rating.toDouble().coerceIn(0.0, 5.0),
            "reviewsCount" to post.reviewsCount.coerceAtLeast(0),
            "visibility" to "PUBLIC",
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_POSTS)
                .document(post.id)
                .set(data)
                .await()
            Log.d(TAG, "Post saved to Firestore: ${post.id}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePostLikes(postId: String, newLikesCount: Int): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_POSTS/$postId"
        return try {
            db.collection(COLLECTION_POSTS)
                .document(postId)
                .update("likesCount", newLikesCount.coerceAtLeast(0))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observePosts(): Flow<List<SocialPostEntity>> {
        if (auth.currentUser == null) return flowOf(emptyList())

        return db.collection(COLLECTION_POSTS)
            .whereEqualTo("visibility", "PUBLIC")
            .snapshots()
            .map { snapshots ->
                snapshots.documents.map { doc ->
                    mapDocumentToPost(doc.id, doc.data ?: emptyMap())
                }.sortedByDescending { it.timestamp }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_POSTS)
                emit(emptyList())
            }
    }

    private fun mapDocumentToPost(docId: String, data: Map<String, Any>): SocialPostEntity {
        val parsedPostType = data["postType"] as? String ?: "GENERAL"
        val parsedImageUrl = data["imageUrl"] as? String ?: ""
        val parsedVideoUrl = data["videoUrl"] as? String ?: ""
        val parsedThumbUrl = data["thumbnailUrl"] as? String ?: ""
        val isReelPost = parsedPostType == "REEL"
        val resolvedVideoUrl = parsedVideoUrl.ifBlank {
            if (isReelPost && !parsedImageUrl.startsWith("data:image/", ignoreCase = true)) parsedImageUrl else ""
        }
        val resolvedThumbUrl = parsedThumbUrl.ifBlank {
            parsedImageUrl.ifBlank { "" }
        }
        return SocialPostEntity(
            id = docId,
            authorId = data["authorId"] as? String ?: "",
            authorName = data["authorName"] as? String ?: "",
            authorHandle = data["authorHandle"] as? String ?: "",
            authorType = data["authorType"] as? String ?: "STANDARD",
            authorVerification = data["authorVerification"] as? String ?: "UNVERIFIED",
            content = data["content"] as? String ?: "",
            imageUrl = parsedImageUrl.ifBlank { resolvedThumbUrl },
            videoUrl = resolvedVideoUrl,
            thumbnailUrl = resolvedThumbUrl,
            isReel = isReelPost,
            isBusinessPost = data["isBusinessPost"] as? Boolean ?: false,
            investmentTarget = data["investmentTarget"] as? String ?: "",
            wilaya = data["wilaya"] as? String ?: "",
            likesCount = (data["likesCount"] as? Number)?.toInt() ?: 0,
            commentsCount = (data["commentsCount"] as? Number)?.toInt() ?: 0,
            sharesCount = (data["sharesCount"] as? Number)?.toInt() ?: 0,
            isLiked = false,
            timestamp = (data["timestamp"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            postType = parsedPostType,
            isVoicePost = data["isVoicePost"] as? Boolean ?: false,
            voiceDurationSeconds = (data["voiceDurationSeconds"] as? Number)?.toInt() ?: 0,
            priceOrBudget = data["priceOrBudget"] as? String ?: "",
            professionTag = data["professionTag"] as? String ?: "",
            isWorkerAvailable = data["isWorkerAvailable"] as? Boolean ?: true,
            rating = (data["rating"] as? Number)?.toFloat() ?: 5.0f,
            reviewsCount = (data["reviewsCount"] as? Number)?.toInt() ?: 0,
            audioUrl = data["audioUrl"] as? String ?: ""
        )
    }

    suspend fun fetchPublicPostsOnce(limitCount: Long = 40L): List<SocialPostEntity> {
        if (auth.currentUser == null) return emptyList()
        return try {
            val snapshots = try {
                db.collection(COLLECTION_POSTS)
                    .whereEqualTo("visibility", "PUBLIC")
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(limitCount)
                    .get()
                    .await()
            } catch (orderedErr: FirebaseFirestoreException) {
                if (orderedErr.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    db.collection(COLLECTION_POSTS)
                        .whereEqualTo("visibility", "PUBLIC")
                        .limit(limitCount)
                        .get()
                        .await()
                } else {
                    throw orderedErr
                }
            }
            snapshots.documents.map { doc ->
                mapDocumentToPost(doc.id, doc.data ?: emptyMap())
            }.sortedByDescending { it.timestamp }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COLLECTION_POSTS)
            emptyList()
        }
    }

    /**
     * Seeds initial public community posts into the free Cloud Firestore database ONLY if `social_posts`
     * currently has zero public documents, so newly created deployments show real online feed content immediately.
     */
    suspend fun seedFreeStarterPublicPostsIfEmpty(author: UserProfileEntity): List<SocialPostEntity> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        return try {
            val existingCheck = db.collection(COLLECTION_POSTS)
                .whereEqualTo("visibility", "PUBLIC")
                .limit(1)
                .get()
                .await()
            if (!existingCheck.isEmpty) {
                return emptyList()
            }

            val baseTime = System.currentTimeMillis()
            val safeName = author.name.ifBlank { "فريق litpro" }.take(120)
            val safeHandle = author.handle.ifBlank { "@litpro_dz" }.take(80)
            val safeWilaya = author.wilaya.ifBlank { "الجزائر (16)" }.take(100)

            val starterPosts = listOf(
                SocialPostEntity(
                    id = "litpro_starter_post_1",
                    authorId = uid,
                    authorName = safeName,
                    authorHandle = safeHandle,
                    authorType = "COMPANY",
                    authorVerification = "VERIFIED",
                    content = "مرحباً بكم في منصة litpro 🌐 تم ربط منشورات التطبيق بقاعدة بيانات سحابية مجانية عبر الإنترنت لعرض وتبادل المنشورات والتجارة والخدمات فوراً.",
                    isBusinessPost = true,
                    investmentTarget = "تواصل وتجارة حرة",
                    wilaya = safeWilaya,
                    likesCount = 18,
                    commentsCount = 2,
                    sharesCount = 4,
                    timestamp = baseTime - 60_000L,
                    postType = "GENERAL",
                    professionTag = "مجتمع litpro"
                ),
                SocialPostEntity(
                    id = "litpro_starter_post_2",
                    authorId = uid,
                    authorName = safeName,
                    authorHandle = safeHandle,
                    authorType = "CRAFTSMAN",
                    authorVerification = "VERIFIED",
                    content = "خدمة تركيب الطاقة الشمسية والأنظمة الذكية للمنازل والمحلات مع ضمان كامل وتدخل سريع في جميع الولايات.",
                    isBusinessPost = false,
                    wilaya = "وهران (31)",
                    likesCount = 12,
                    commentsCount = 1,
                    sharesCount = 2,
                    timestamp = baseTime - 300_000L,
                    postType = "SERVICE_OFFER",
                    priceOrBudget = "35,000 دج",
                    professionTag = "كهرباء وطاقة"
                ),
                SocialPostEntity(
                    id = "litpro_starter_post_3",
                    authorId = uid,
                    authorName = safeName,
                    authorHandle = safeHandle,
                    authorType = "INVESTOR",
                    authorVerification = "VERIFIED",
                    content = "فرصة شراكة تجارية لتوزيع المنتجات الإلكترونية ومعدات التجارة بين الجزائر العاصمة وسطيف وقسنطينة.",
                    isBusinessPost = true,
                    investmentTarget = "850,000 دج",
                    wilaya = "سطيف (19)",
                    likesCount = 24,
                    commentsCount = 3,
                    sharesCount = 5,
                    timestamp = baseTime - 900_000L,
                    postType = "PROJECT",
                    priceOrBudget = "850,000 دج",
                    professionTag = "تجارة واستثمار"
                )
            )

            starterPosts.forEach { post ->
                savePost(post)
            }
            starterPosts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Starter public posts check/seed skipped: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchPostsPage(
        pageSize: Int = 15,
        lastDocument: DocumentSnapshot? = null
    ): FirestorePageResult<SocialPostEntity> {
        if (auth.currentUser == null) return FirestorePageResult(emptyList(), null)
        return try {
            var query: Query = db.collection(COLLECTION_POSTS)
                .whereEqualTo("visibility", "PUBLIC")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(pageSize.toLong())
            if (lastDocument != null) {
                query = query.startAfter(lastDocument)
            }
            val snap = query.get().await()
            val items = snap.documents.map { doc ->
                mapDocumentToPost(doc.id, doc.data ?: emptyMap())
            }
            val nextCursor = if (snap.documents.size >= pageSize) snap.documents.lastOrNull() else null
            FirestorePageResult(items = items, lastDocument = nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            // Composite index (visibility + timestamp DESC) might not be built yet: fall back cleanly without crashing
            if (e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                if (lastDocument != null) {
                    return FirestorePageResult(emptyList(), null)
                }
                val fallbackSnap = db.collection(COLLECTION_POSTS)
                    .whereEqualTo("visibility", "PUBLIC")
                    .limit(60L)
                    .get()
                    .await()
                val sorted = fallbackSnap.documents.map { doc ->
                    mapDocumentToPost(doc.id, doc.data ?: emptyMap())
                }.sortedByDescending { it.timestamp }
                return FirestorePageResult(items = sorted, lastDocument = null)
            }
            handleFirestoreError(e, OperationType.LIST, COLLECTION_POSTS)
            throw e
        }
    }

    suspend fun savePostComment(postId: String, comment: PostComment): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول للتعليق."))
        val safePostId = postId.trim().take(128)
        val safeCommentId = comment.id.trim().take(128)
        if (safePostId.isBlank() || safeCommentId.isBlank()) {
            return Result.failure(IllegalArgumentException("معرف المنشور أو التعليق غير صالح."))
        }
        val path = "$COLLECTION_POSTS/$safePostId/$SUBCOLLECTION_COMMENTS/$safeCommentId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val payload = buildMap<String, Any> {
            put("commentId", safeCommentId)
            put("postId", safePostId)
            put("authorId", uid)
            put("authorName", comment.authorName.ifBlank { "مستخدم litpro" }.take(120))
            put("authorAvatar", comment.authorAvatar.take(350000))
            put("content", comment.content.trim().ifBlank { " " }.take(1000))
            put("likedByIds", emptyList<String>())
            put("createdAt", now)
            put("serverCreatedAt", FieldValue.serverTimestamp())
            val safeParentId = comment.parentCommentId.trim().take(128)
            if (safeParentId.isNotBlank()) {
                put("parentCommentId", safeParentId)
            }
            val safeReplyAuthorId = comment.replyToAuthorId.trim().take(128)
            if (safeReplyAuthorId.isNotBlank()) {
                put("replyToAuthorId", safeReplyAuthorId)
            }
            val safeReplyAuthorName = comment.replyToAuthorName.trim().take(120)
            if (safeReplyAuthorName.isNotBlank()) {
                put("replyToAuthorName", safeReplyAuthorName)
            }
        }
        return try {
            db.collection(COLLECTION_POSTS)
                .document(safePostId)
                .collection(SUBCOLLECTION_COMMENTS)
                .document(safeCommentId)
                .set(payload)
                .await()
            try {
                db.collection(COLLECTION_POSTS)
                    .document(safePostId)
                    .update("commentsCount", FieldValue.increment(1L))
                    .await()
            } catch (_: Exception) {
                // Post might be local/un-synced yet; comment itself succeeded
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePostCommentLike(
        postId: String,
        commentId: String,
        currentlyLiked: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_POSTS/$postId/$SUBCOLLECTION_COMMENTS/$commentId"
        return try {
            db.collection(COLLECTION_POSTS)
                .document(postId)
                .collection(SUBCOLLECTION_COMMENTS)
                .document(commentId)
                .update(
                    "likedByIds",
                    if (currentlyLiked) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun mapDocumentToPostComment(docId: String, data: Map<String, Any>, uid: String): PostComment {
        val likedBy = (data["likedByIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
        return PostComment(
            id = docId,
            authorId = data["authorId"] as? String ?: "",
            authorName = data["authorName"] as? String ?: "مستخدم litpro",
            authorAvatar = data["authorAvatar"] as? String ?: "",
            content = data["content"] as? String ?: "",
            timeAgo = formatCommentAge(createdAt),
            likesCount = likedBy.size,
            isLiked = uid in likedBy,
            parentCommentId = data["parentCommentId"] as? String ?: "",
            replyToAuthorId = data["replyToAuthorId"] as? String ?: "",
            replyToAuthorName = data["replyToAuthorName"] as? String ?: "",
            createdAt = createdAt
        )
    }

    fun observePostComments(postId: String): Flow<List<PostComment>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        val safePostId = postId.trim().take(128)
        if (safePostId.isBlank()) return flowOf(emptyList())
        val path = "$COLLECTION_POSTS/$safePostId/$SUBCOLLECTION_COMMENTS"
        return db.collection(COLLECTION_POSTS)
            .document(safePostId)
            .collection(SUBCOLLECTION_COMMENTS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100L)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.data?.let { mapDocumentToPostComment(doc.id, it, uid) }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    suspend fun fetchPostCommentsPage(
        postId: String,
        pageSize: Int = 20,
        lastDocument: DocumentSnapshot? = null
    ): FirestorePageResult<PostComment> {
        val uid = auth.currentUser?.uid
        if (uid == null || postId.isBlank()) return FirestorePageResult(emptyList(), null)
        val path = "$COLLECTION_POSTS/$postId/$SUBCOLLECTION_COMMENTS"
        return try {
            var query: Query = db.collection(COLLECTION_POSTS)
                .document(postId)
                .collection(SUBCOLLECTION_COMMENTS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(pageSize.toLong())
            if (lastDocument != null) {
                query = query.startAfter(lastDocument)
            }
            val snap = query.get().await()
            val items = snap.documents.mapNotNull { doc ->
                doc.data?.let { mapDocumentToPostComment(doc.id, it, uid) }
            }
            val nextCursor = if (snap.documents.size >= pageSize) snap.documents.lastOrNull() else null
            FirestorePageResult(items = items, lastDocument = nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    private fun formatCommentAge(createdAtMs: Long): String {
        val diffMin = ((System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L)) / 60_000L
        return when {
            diffMin < 1L -> "الآن"
            diffMin < 60L -> "منذ ${diffMin}د"
            diffMin < 1440L -> "منذ ${diffMin / 60L}س"
            else -> "منذ ${diffMin / 1440L}ي"
        }
    }

    // ==========================================
    // OWNER SAVED / BOOKMARKED POSTS
    // ==========================================

    suspend fun savePostBookmark(postId: String, savedAt: Long = System.currentTimeMillis()): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before saving posts."))
        val safePostId = postId.trim().take(128)
        if (safePostId.isBlank()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_SAVED_POSTS/$safePostId"

        val data = mapOf<String, Any>(
            "userId" to uid,
            "postId" to safePostId,
            "savedAt" to savedAt.coerceAtLeast(1L),
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED_POSTS)
                .document(safePostId)
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removePostBookmark(postId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safePostId = postId.trim().take(128)
        if (safePostId.isBlank()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$uid/$SUBCOLLECTION_SAVED_POSTS/$safePostId"

        return try {
            db.collection(COLLECTION_USERS)
                .document(uid)
                .collection(SUBCOLLECTION_SAVED_POSTS)
                .document(safePostId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeSavedPostIds(userId: String): Flow<Set<String>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptySet())
        if (uid != userId) return flowOf(emptySet())

        return db.collection(COLLECTION_USERS)
            .document(uid)
            .collection(SUBCOLLECTION_SAVED_POSTS)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    (doc.data?.get("postId") as? String)?.takeIf { it.isNotBlank() } ?: doc.id
                }.toSet()
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "$COLLECTION_USERS/$uid/$SUBCOLLECTION_SAVED_POSTS")
                emit(emptySet())
            }
    }

    // ==========================================
    // 24-HOUR EPHEMERAL STORIES
    // ==========================================

    suspend fun saveStory(story: StoryEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before posting stories."))

        val path = "$COLLECTION_STORIES/${story.id}"
        val validExpiresAt = maxOf(story.expiresAt, story.createdAt + 60_000L)

        val data = mapOf<String, Any>(
            "authorId" to uid,
            "authorName" to story.authorName.ifBlank { "مستخدم litpro" }.take(120),
            "authorAvatar" to story.authorAvatar.take(350000),
            "mediaUrl" to story.mediaUrl.take(750000),
            "caption" to story.caption.take(1000),
            "isBusiness" to story.isBusiness,
            "createdAt" to story.createdAt.coerceAtLeast(1L),
            "expiresAt" to validExpiresAt,
            "durationHours" to 24,
            "mediaType" to if (story.mediaUrl.isNotBlank()) "CAMERA_PHOTO" else "TEXT_STORY",
            "filterId" to story.filterId.ifBlank { "NONE" }.take(40),
            "musicTitle" to story.musicTitle.take(160),
            "musicArtist" to story.musicArtist.take(120),
            "musicUri" to story.musicUri.take(1500),
            "musicStartMs" to story.musicStartMs.coerceIn(0L, 7_200_000L),
            "showMusicSticker" to story.showMusicSticker,
            "showMusicLyrics" to story.showMusicLyrics,
            "musicLyrics" to story.musicLyrics.take(1500),
            "musicPosX" to story.musicPosX.toDouble().coerceIn(0.05, 0.95),
            "musicPosY" to story.musicPosY.toDouble().coerceIn(0.05, 0.95),
            "fontStyleId" to story.fontStyleId.ifBlank { "CLASSIC" }.take(40),
            "status" to "ACTIVE",
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_STORIES)
                .document(story.id)
                .set(data)
                .await()
            Log.d(TAG, "Story saved to Firestore: ${story.id}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveStories(): Flow<List<StoryEntity>> {
        if (auth.currentUser == null) return flowOf(emptyList())

        return db.collection(COLLECTION_STORIES)
            .whereEqualTo("status", "ACTIVE")
            .snapshots()
            .map { snapshots ->
                val now = System.currentTimeMillis()
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val createdAt = (data["createdAt"] as? Number)?.toLong() ?: now
                    val expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (createdAt + 86_400_000L)
                    if (expiresAt <= now || (now - createdAt) >= 86_400_000L) {
                        return@mapNotNull null
                    }
                    StoryEntity(
                        id = doc.id,
                        authorId = data["authorId"] as? String ?: "",
                        authorName = data["authorName"] as? String ?: "",
                        authorAvatar = data["authorAvatar"] as? String ?: "",
                        mediaUrl = data["mediaUrl"] as? String ?: "",
                        caption = data["caption"] as? String ?: "",
                        isBusiness = data["isBusiness"] as? Boolean ?: true,
                        createdAt = createdAt,
                        expiresAt = expiresAt,
                        filterId = data["filterId"] as? String ?: "NONE",
                        musicTitle = data["musicTitle"] as? String ?: "",
                        musicArtist = data["musicArtist"] as? String ?: "",
                        musicUri = data["musicUri"] as? String ?: "",
                        musicStartMs = (data["musicStartMs"] as? Number)?.toLong() ?: 0L,
                        showMusicSticker = data["showMusicSticker"] as? Boolean ?: true,
                        showMusicLyrics = data["showMusicLyrics"] as? Boolean ?: false,
                        musicLyrics = data["musicLyrics"] as? String ?: "",
                        musicPosX = (data["musicPosX"] as? Number)?.toFloat()?.coerceIn(0.05f, 0.95f) ?: 0.5f,
                        musicPosY = (data["musicPosY"] as? Number)?.toFloat()?.coerceIn(0.05f, 0.95f) ?: 0.78f,
                        fontStyleId = data["fontStyleId"] as? String ?: "CLASSIC"
                    )
                }.sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_STORIES)
                emit(emptyList())
            }
    }

    suspend fun fetchActiveStoriesOnce(): List<StoryEntity> {
        if (auth.currentUser == null) return emptyList()
        return try {
            val now = System.currentTimeMillis()
            val snapshots = db.collection(COLLECTION_STORIES)
                .whereEqualTo("status", "ACTIVE")
                .get()
                .await()
            snapshots.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val createdAt = (data["createdAt"] as? Number)?.toLong() ?: now
                val expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (createdAt + 86_400_000L)
                if (expiresAt <= now || (now - createdAt) >= 86_400_000L) {
                    return@mapNotNull null
                }
                StoryEntity(
                    id = doc.id,
                    authorId = data["authorId"] as? String ?: "",
                    authorName = data["authorName"] as? String ?: "",
                    authorAvatar = data["authorAvatar"] as? String ?: "",
                    mediaUrl = data["mediaUrl"] as? String ?: "",
                    caption = data["caption"] as? String ?: "",
                    isBusiness = data["isBusiness"] as? Boolean ?: true,
                    createdAt = createdAt,
                    expiresAt = expiresAt,
                    filterId = data["filterId"] as? String ?: "NONE",
                    musicTitle = data["musicTitle"] as? String ?: "",
                    musicArtist = data["musicArtist"] as? String ?: "",
                    musicUri = data["musicUri"] as? String ?: "",
                    musicStartMs = (data["musicStartMs"] as? Number)?.toLong() ?: 0L,
                    showMusicSticker = data["showMusicSticker"] as? Boolean ?: true,
                    showMusicLyrics = data["showMusicLyrics"] as? Boolean ?: false,
                    musicLyrics = data["musicLyrics"] as? String ?: "",
                    musicPosX = (data["musicPosX"] as? Number)?.toFloat()?.coerceIn(0.05f, 0.95f) ?: 0.5f,
                    musicPosY = (data["musicPosY"] as? Number)?.toFloat()?.coerceIn(0.05f, 0.95f) ?: 0.78f,
                    fontStyleId = data["fontStyleId"] as? String ?: "CLASSIC"
                )
            }.sortedByDescending { it.createdAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic active stories refresh failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_STORIES/$storyId"
        return try {
            db.collection(COLLECTION_STORIES)
                .document(storyId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==========================================
    // VIEW-ONCE 24-HOUR DAILY SNAPS (MESSAGES TRAY)
    // ==========================================

    suspend fun createDailySnap(snap: DailySnap): Result<DailySnap> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before sending a daily snap."))

        val cleanMedia = snap.mediaUrl.trim()
        if (cleanMedia.isBlank()) {
            return Result.failure(IllegalArgumentException("Daily snap image cannot be empty."))
        }

        val resolvedId = snap.snapId.takeIf {
            it.isNotBlank() && Regex("^[a-zA-Z0-9_\\-]+$").matches(it)
        } ?: "snap_${java.util.UUID.randomUUID().toString().replace("-", "").take(20)}"

        val now = snap.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        val expiresAt = maxOf(snap.expiresAt, now + 86_400_000L)
        val path = "$COLLECTION_DAILY_SNAPS/$resolvedId"

        val normalized = snap.copy(
            snapId = resolvedId,
            authorId = uid,
            authorName = snap.authorName.ifBlank { "مستخدم litpro" }.take(120),
            authorAvatar = snap.authorAvatar.take(350000),
            mediaUrl = cleanMedia.take(750000),
            caption = snap.caption.trim().take(300),
            viewedByIds = emptyList(),
            reactions = emptyMap(),
            createdAt = now,
            expiresAt = expiresAt,
            status = "ACTIVE"
        )

        val payload = hashMapOf<String, Any>(
            "snapId" to normalized.snapId,
            "authorId" to normalized.authorId,
            "authorName" to normalized.authorName,
            "authorAvatar" to normalized.authorAvatar,
            "mediaUrl" to normalized.mediaUrl,
            "caption" to normalized.caption,
            "viewedByIds" to emptyList<String>(),
            "reactions" to emptyMap<String, String>(),
            "createdAt" to normalized.createdAt,
            "expiresAt" to normalized.expiresAt,
            "status" to "ACTIVE",
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_DAILY_SNAPS)
                .document(resolvedId)
                .set(payload)
                .await()
            Log.d(TAG, "DailySnap saved to Firestore: $resolvedId")
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveDailySnaps(): Flow<List<DailySnap>> {
        val currentUid = auth.currentUser?.uid ?: return flowOf(emptyList())

        return db.collection(COLLECTION_DAILY_SNAPS)
            .whereEqualTo("status", "ACTIVE")
            .snapshots()
            .map { snapshots ->
                val now = System.currentTimeMillis()
                val expiredOwnRefs = mutableListOf<DocumentReference>()
                val activeList = snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val createdAt = (data["createdAt"] as? Number)?.toLong() ?: now
                    val expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (createdAt + 86_400_000L)
                    val authorId = data["authorId"] as? String ?: ""
                    if (expiresAt <= now || (now - createdAt) >= 86_400_000L) {
                        if (authorId == currentUid) {
                            expiredOwnRefs.add(doc.reference)
                        }
                        return@mapNotNull null
                    }
                    val viewed = (data["viewedByIds"] as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?: emptyList()
                    val reactionMap = (data["reactions"] as? Map<*, *>)
                        ?.entries
                        ?.mapNotNull { (k, v) ->
                            val key = k as? String
                            val value = v as? String
                            if (!key.isNullOrBlank() && !value.isNullOrBlank()) key to value else null
                        }
                        ?.toMap()
                        ?: emptyMap()
                    DailySnap(
                        snapId = (data["snapId"] as? String)?.ifBlank { doc.id } ?: doc.id,
                        authorId = authorId,
                        authorName = data["authorName"] as? String ?: "",
                        authorAvatar = data["authorAvatar"] as? String ?: "",
                        mediaUrl = data["mediaUrl"] as? String ?: "",
                        caption = data["caption"] as? String ?: "",
                        viewedByIds = viewed,
                        reactions = reactionMap,
                        createdAt = createdAt,
                        expiresAt = expiresAt,
                        status = data["status"] as? String ?: "ACTIVE"
                    )
                }.sortedByDescending { it.createdAt }

                if (expiredOwnRefs.isNotEmpty()) {
                    backgroundCleanupScope.launch {
                        deleteDocumentReferencesInBatches(expiredOwnRefs)
                    }
                }
                activeList
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_DAILY_SNAPS)
                emit(emptyList())
            }
    }

    suspend fun markDailySnapViewed(snapId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        if (snapId.isBlank()) return Result.failure(IllegalArgumentException("Invalid snapId"))

        val path = "$COLLECTION_DAILY_SNAPS/$snapId"
        return try {
            db.collection(COLLECTION_DAILY_SNAPS)
                .document(snapId)
                .update("viewedByIds", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reactToDailySnap(snapId: String, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val cleanEmoji = emoji.trim().take(16)
        if (snapId.isBlank() || cleanEmoji.isBlank()) {
            return Result.failure(IllegalArgumentException("Snap reaction requires valid snapId and emoji."))
        }

        val path = "$COLLECTION_DAILY_SNAPS/$snapId"
        return try {
            db.collection(COLLECTION_DAILY_SNAPS)
                .document(snapId)
                .update("reactions.$uid", cleanEmoji)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDailySnap(snapId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        if (snapId.isBlank()) return Result.failure(IllegalArgumentException("Invalid snapId"))

        val path = "$COLLECTION_DAILY_SNAPS/$snapId"
        return try {
            db.collection(COLLECTION_DAILY_SNAPS)
                .document(snapId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==========================================
    // LIVE VOICE ROOMS
    // ==========================================

    suspend fun saveVoiceRoom(room: VoiceRoomEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before creating a room."))

        val path = "$COLLECTION_VOICE_ROOMS/${room.id}"
        val data = mapOf<String, Any>(
            "title" to room.title.ifBlank { "غرفة صوتية" }.take(200),
            "topic" to room.topic.take(200),
            "hostId" to uid,
            "hostName" to room.hostName.ifBlank { "مضيف" }.take(120),
            "hostAvatar" to room.hostAvatar.take(350000),
            "hostBadge" to room.hostBadge.take(40),
            "speakersCount" to room.speakersCount.coerceAtLeast(1),
            "listenersCount" to room.listenersCount.coerceAtLeast(0),
            "isLive" to true,
            "region" to room.region.take(100),
            "pitchGoal" to room.pitchGoal.take(200),
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_VOICE_ROOMS)
                .document(room.id)
                .set(data)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceRoomCounts(roomId: String, speakersCount: Int, listenersCount: Int): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))

        val path = "$COLLECTION_VOICE_ROOMS/$roomId"
        return try {
            db.collection(COLLECTION_VOICE_ROOMS)
                .document(roomId)
                .update(
                    mapOf(
                        "speakersCount" to speakersCount.coerceAtLeast(0),
                        "listenersCount" to listenersCount.coerceAtLeast(0)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeVoiceRooms(): Flow<List<VoiceRoomEntity>> {
        if (auth.currentUser == null) return flowOf(emptyList())

        return db.collection(COLLECTION_VOICE_ROOMS)
            .whereEqualTo("isLive", true)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.map { doc ->
                    val data = doc.data ?: emptyMap()
                    VoiceRoomEntity(
                        id = doc.id,
                        title = data["title"] as? String ?: "",
                        topic = data["topic"] as? String ?: "",
                        hostId = data["hostId"] as? String ?: "",
                        hostName = data["hostName"] as? String ?: "",
                        hostAvatar = data["hostAvatar"] as? String ?: "",
                        hostBadge = data["hostBadge"] as? String ?: "BUSINESS",
                        speakersCount = (data["speakersCount"] as? Number)?.toInt() ?: 1,
                        listenersCount = (data["listenersCount"] as? Number)?.toInt() ?: 0,
                        isLive = data["isLive"] as? Boolean ?: true,
                        region = data["region"] as? String ?: "",
                        pitchGoal = data["pitchGoal"] as? String ?: ""
                    )
                }.sortedByDescending { it.listenersCount }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_VOICE_ROOMS)
                emit(emptyList())
            }
    }

    // ==========================================
    // WHOLESALE MARKETPLACE PRODUCTS (Verified Sellers Only)
    // ==========================================

    suspend fun saveWholesaleProduct(product: WholesaleProductEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))

        val path = "$COLLECTION_WHOLESALE_PRODUCTS/${product.id}"
        val validSaleType = when (product.saleType.uppercase()) {
            "WHOLESALE", "RETAIL", "BOTH" -> product.saleType.uppercase()
            else -> "WHOLESALE"
        }

        val data = mapOf<String, Any>(
            "sellerId" to uid,
            "sellerName" to product.sellerName.ifBlank { "تاجر معتمد" }.take(120),
            "sellerHandle" to product.sellerHandle.take(80),
            "sellerAvatar" to product.sellerAvatar.take(350000),
            "sellerPhone" to product.sellerPhone.take(40),
            "storeName" to product.storeName.ifBlank { "متجر معتمد" }.take(150),
            "title" to product.title.trim().take(200),
            "description" to product.description.trim().take(3000),
            "price" to product.price.coerceAtLeast(1.0),
            "priceUnit" to product.priceUnit.ifBlank { "د.ج / قطعة" }.take(60),
            "minOrderQuantity" to product.minOrderQuantity.ifBlank { "1 قطعة" }.take(80),
            "imageUrl" to product.imageUrl.take(1500),
            "category" to product.category.ifBlank { "SUPERETTE" }.take(50),
            "saleType" to validSaleType,
            "wilaya" to product.wilaya.ifBlank { "الجزائر" }.take(100),
            "availableQuantity" to product.availableQuantity.ifBlank { "متوفر" }.take(100),
            "isVerifiedStore" to true,
            "createdAt" to product.createdAt.coerceAtLeast(1L),
            "status" to "ACTIVE",
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            db.collection(COLLECTION_WHOLESALE_PRODUCTS)
                .document(product.id)
                .set(data)
                .await()
            Log.d(TAG, "Wholesale product saved to Firestore: ${product.id}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWholesaleProduct(productId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))

        val path = "$COLLECTION_WHOLESALE_PRODUCTS/$productId"
        return try {
            db.collection(COLLECTION_WHOLESALE_PRODUCTS)
                .document(productId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeWholesaleProducts(): Flow<List<WholesaleProductEntity>> {
        if (auth.currentUser == null) return flowOf(emptyList())

        return db.collection(COLLECTION_WHOLESALE_PRODUCTS)
            .whereEqualTo("status", "ACTIVE")
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    WholesaleProductEntity(
                        id = doc.id,
                        title = data["title"] as? String ?: "",
                        description = data["description"] as? String ?: "",
                        price = (data["price"] as? Number)?.toDouble() ?: 0.0,
                        priceUnit = data["priceUnit"] as? String ?: "د.ج",
                        minOrderQuantity = data["minOrderQuantity"] as? String ?: "",
                        imageUrl = data["imageUrl"] as? String ?: "",
                        category = data["category"] as? String ?: "SUPERETTE",
                        saleType = data["saleType"] as? String ?: "WHOLESALE",
                        wilaya = data["wilaya"] as? String ?: "الجزائر",
                        storeName = data["storeName"] as? String ?: "",
                        sellerId = data["sellerId"] as? String ?: "",
                        sellerName = data["sellerName"] as? String ?: "",
                        sellerHandle = data["sellerHandle"] as? String ?: "",
                        sellerAvatar = data["sellerAvatar"] as? String ?: "",
                        sellerPhone = data["sellerPhone"] as? String ?: "",
                        isVerifiedStore = data["isVerifiedStore"] as? Boolean ?: true,
                        availableQuantity = data["availableQuantity"] as? String ?: "متوفر",
                        isSaved = false,
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                }.sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_WHOLESALE_PRODUCTS)
                emit(emptyList())
            }
    }

    // ==========================================
    // CROSS-DEVICE VIDEO & REEL MEDIA CHUNKS
    // ==========================================

    suspend fun uploadMediaChunk(
        mediaId: String,
        chunkIndex: Int,
        totalChunks: Int,
        mimeType: String,
        encodedData: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لرفع الفيديو."))
        val safeMediaId = mediaId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        val chunkId = "${safeMediaId}_$chunkIndex".take(128)
        val path = "$COLLECTION_MEDIA_CHUNKS/$chunkId"
        val payload = mapOf<String, Any>(
            "ownerId" to uid,
            "mediaId" to safeMediaId,
            "chunkIndex" to chunkIndex,
            "totalChunks" to totalChunks,
            "mimeType" to mimeType.take(80),
            "data" to encodedData.take(450000),
            "createdAt" to System.currentTimeMillis().coerceAtLeast(1L),
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection(COLLECTION_MEDIA_CHUNKS)
                .document(chunkId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun downloadMediaBlobBytes(mediaId: String): ByteArray? {
        if (auth.currentUser == null) return null
        val safeMediaId = mediaId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        if (safeMediaId.isBlank()) return null
        return try {
            val snapshots = db.collection(COLLECTION_MEDIA_CHUNKS)
                .whereEqualTo("mediaId", safeMediaId)
                .get()
                .await()
            if (snapshots.isEmpty) return null
            val sortedDocs = snapshots.documents.sortedBy {
                (it.data?.get("chunkIndex") as? Number)?.toInt() ?: 0
            }
            val expectedTotal = (sortedDocs.firstOrNull()?.data?.get("totalChunks") as? Number)?.toInt() ?: sortedDocs.size
            if (sortedDocs.size < expectedTotal) {
                Log.w(TAG, "Incomplete media chunks for $safeMediaId (${sortedDocs.size}/$expectedTotal)")
                return null
            }
            val output = ByteArrayOutputStream()
            sortedDocs.forEach { doc ->
                val encoded = doc.data?.get("data") as? String ?: return null
                output.write(Base64.decode(encoded, Base64.NO_WRAP))
            }
            output.toByteArray()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed downloading media chunks for $safeMediaId", e)
            null
        }
    }

    // ==========================================
    // FOLLOWS & FRIEND REQUESTS
    // ==========================================

    private fun sanitizeDocId(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(58)

    suspend fun followUser(targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (targetUserId.isBlank() || targetUserId == uid) return Result.success(Unit)
        val docId = "${sanitizeDocId(uid)}__${sanitizeDocId(targetUserId)}".take(128)
        val path = "$COLLECTION_FOLLOWS/$docId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val payload = mapOf<String, Any>(
            "followerId" to uid,
            "targetUserId" to targetUserId.take(128),
            "createdAt" to now,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            val docRef = db.collection(COLLECTION_FOLLOWS).document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(Unit)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (targetUserId.isBlank()) return Result.success(Unit)
        val docId = "${sanitizeDocId(uid)}__${sanitizeDocId(targetUserId)}".take(128)
        val path = "$COLLECTION_FOLLOWS/$docId"
        return try {
            db.collection(COLLECTION_FOLLOWS).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeFollowingIds(userId: String): Flow<Set<String>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptySet())
        if (uid != userId) return flowOf(emptySet())
        return db.collection(COLLECTION_FOLLOWS)
            .whereEqualTo("followerId", uid)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { it.data?.get("targetUserId") as? String }.toSet()
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_FOLLOWS)
                emit(emptySet())
            }
    }

    fun observeFollowerIds(userId: String): Flow<Set<String>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptySet())
        if (uid != userId) return flowOf(emptySet())
        return db.collection(COLLECTION_FOLLOWS)
            .whereEqualTo("targetUserId", uid)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { it.data?.get("followerId") as? String }.toSet()
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_FOLLOWS)
                emit(emptySet())
            }
    }

    suspend fun fetchFollowingIdsOnce(userId: String): Set<String>? {
        val uid = auth.currentUser?.uid ?: return null
        if (uid != userId) return null
        return try {
            val snapshots = db.collection(COLLECTION_FOLLOWS)
                .whereEqualTo("followerId", uid)
                .get()
                .await()
            snapshots.documents.mapNotNull { it.data?.get("targetUserId") as? String }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic following refresh failed: ${e.message}")
            null
        }
    }

    suspend fun fetchFollowerIdsOnce(userId: String): Set<String>? {
        val uid = auth.currentUser?.uid ?: return null
        if (uid != userId) return null
        return try {
            val snapshots = db.collection(COLLECTION_FOLLOWS)
                .whereEqualTo("targetUserId", uid)
                .get()
                .await()
            snapshots.documents.mapNotNull { it.data?.get("followerId") as? String }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic followers refresh failed: ${e.message}")
            null
        }
    }

    suspend fun sendFriendRequest(sender: UserProfileEntity, receiver: UserProfileEntity): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (receiver.id.isBlank() || receiver.id == uid) return Result.success(Unit)
        val docId = "${sanitizeDocId(uid)}__${sanitizeDocId(receiver.id)}".take(128)
        val path = "$COLLECTION_FRIEND_REQUESTS/$docId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val payload = mapOf<String, Any>(
            "senderId" to uid,
            "receiverId" to receiver.id.take(128),
            "senderName" to sender.name.ifBlank { "مستخدم litpro" }.take(120),
            "senderHandle" to sender.handle.take(80),
            "senderAvatar" to sender.avatarUrl.take(350000),
            "receiverName" to receiver.name.ifBlank { "مستخدم litpro" }.take(120),
            "receiverAvatar" to receiver.avatarUrl.take(350000),
            "status" to "PENDING",
            "createdAt" to now,
            "updatedAt" to now,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            val docRef = db.collection(COLLECTION_FRIEND_REQUESTS).document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val existingStatus = existing.getString("status").orEmpty()
                if (existingStatus == "DECLINED") {
                    docRef.update(
                        mapOf(
                            "status" to "PENDING",
                            "updatedAt" to now
                        )
                    ).await()
                }
                return Result.success(Unit)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(requestId: String, accept: Boolean): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_FRIEND_REQUESTS/$requestId"
        val nextStatus = if (accept) "ACCEPTED" else "DECLINED"
        return try {
            db.collection(COLLECTION_FRIEND_REQUESTS)
                .document(requestId)
                .update(
                    mapOf(
                        "status" to nextStatus,
                        "updatedAt" to System.currentTimeMillis().coerceAtLeast(1L)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_FRIEND_REQUESTS/$requestId"
        return try {
            db.collection(COLLECTION_FRIEND_REQUESTS).document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun mapFriendRequest(docId: String, data: Map<String, Any>): FriendRequestItem {
        return FriendRequestItem(
            id = docId,
            senderId = data["senderId"] as? String ?: "",
            receiverId = data["receiverId"] as? String ?: "",
            senderName = data["senderName"] as? String ?: "",
            senderHandle = data["senderHandle"] as? String ?: "",
            senderAvatar = data["senderAvatar"] as? String ?: "",
            receiverName = data["receiverName"] as? String ?: "",
            receiverAvatar = data["receiverAvatar"] as? String ?: "",
            status = data["status"] as? String ?: "PENDING",
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }

    fun observeIncomingFriendRequests(userId: String): Flow<List<FriendRequestItem>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        return db.collection(COLLECTION_FRIEND_REQUESTS)
            .whereEqualTo("receiverId", uid)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    doc.data?.let { mapFriendRequest(doc.id, it) }
                }.sortedByDescending { it.updatedAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_FRIEND_REQUESTS)
                emit(emptyList())
            }
    }

    fun observeSentFriendRequests(userId: String): Flow<List<FriendRequestItem>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        return db.collection(COLLECTION_FRIEND_REQUESTS)
            .whereEqualTo("senderId", uid)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    doc.data?.let { mapFriendRequest(doc.id, it) }
                }.sortedByDescending { it.updatedAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_FRIEND_REQUESTS)
                emit(emptyList())
            }
    }

    suspend fun fetchIncomingFriendRequestsOnce(userId: String): List<FriendRequestItem>? {
        val uid = auth.currentUser?.uid ?: return null
        if (uid != userId) return null
        return try {
            val snapshots = db.collection(COLLECTION_FRIEND_REQUESTS)
                .whereEqualTo("receiverId", uid)
                .get()
                .await()
            snapshots.documents.mapNotNull { doc ->
                doc.data?.let { mapFriendRequest(doc.id, it) }
            }.sortedByDescending { it.updatedAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic incoming friend requests refresh failed: ${e.message}")
            null
        }
    }

    suspend fun fetchSentFriendRequestsOnce(userId: String): List<FriendRequestItem>? {
        val uid = auth.currentUser?.uid ?: return null
        if (uid != userId) return null
        return try {
            val snapshots = db.collection(COLLECTION_FRIEND_REQUESTS)
                .whereEqualTo("senderId", uid)
                .get()
                .await()
            snapshots.documents.mapNotNull { doc ->
                doc.data?.let { mapFriendRequest(doc.id, it) }
            }.sortedByDescending { it.updatedAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Periodic sent friend requests refresh failed: ${e.message}")
            null
        }
    }

    // ==========================================
    // 1-TO-1 VIDEO CALL SIGNALING & AGORA TOKENS
    // ==========================================

    suspend fun fetchAgoraRtcToken(
        channelId: String,
        callId: String? = null,
        uid: Int
    ): Result<AgoraTokenPayload> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val cleanChannel = channelId.trim()
        if (cleanChannel.isBlank()) {
            return Result.failure(IllegalArgumentException("معرف القناة غير صالح."))
        }
        return try {
            val payload = hashMapOf<String, Any>(
                "channelId" to cleanChannel,
                "uid" to uid
            )
            if (!callId.isNullOrBlank()) {
                payload["callId"] = callId.trim()
            }
            val result = Firebase.functions
                .getHttpsCallable("generateAgoraRtcToken")
                .call(payload)
                .await()
            val data = result.data as? Map<*, *>
                ?: return Result.failure(IllegalStateException("استجابة غير صالحة من خادم التوكن."))
            val token = (data["token"] as? String)?.trim().orEmpty()
            if (token.isBlank()) {
                return Result.failure(IllegalStateException("لم يرجع الخادم رمز Agora RTC صالحاً."))
            }
            val appId = ((data["appId"] as? String)?.trim().orEmpty())
                .ifBlank {
                    BuildConfig.AGORA_APP_ID.trim().takeIf { it != "MY_AGORA_APP_ID" }.orEmpty()
                }
            val resolvedUid = (data["uid"] as? Number)?.toInt() ?: uid
            val expiresAtMs = (data["expiresAtMs"] as? Number)?.toLong()
                ?: (System.currentTimeMillis() + 3600_000L)
            Result.success(
                AgoraTokenPayload(
                    token = token,
                    appId = appId,
                    channelId = cleanChannel,
                    uid = resolvedUid,
                    expiresAtMs = expiresAtMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "fetchAgoraRtcToken failed for channel=$cleanChannel", e)
            Result.failure(e)
        }
    }

    suspend fun startVideoCall(
        caller: UserProfileEntity,
        callee: UserProfileEntity
    ): Result<VideoCallSession> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (callee.id.isBlank() || callee.id == uid) {
            return Result.failure(IllegalArgumentException("مستخدم غير صالح للمكالمة."))
        }
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val channelId = "vc_${callId.take(20)}"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val session = VideoCallSession(
            callId = callId,
            callerId = uid,
            callerName = caller.name.ifBlank { "مستخدم litpro" }.take(120),
            callerAvatar = caller.avatarUrl.take(350000),
            calleeId = callee.id.take(128),
            calleeName = callee.name.ifBlank { "مستخدم litpro" }.take(120),
            calleeAvatar = callee.avatarUrl.take(350000),
            channelId = channelId,
            participants = listOf(uid, callee.id.take(128)),
            status = "RINGING",
            callerMicMuted = false,
            callerCameraOn = true,
            calleeMicMuted = false,
            calleeCameraOn = true,
            createdAt = now,
            updatedAt = now
        )
        val payload = mapOf<String, Any>(
            "callId" to session.callId,
            "callerId" to session.callerId,
            "callerName" to session.callerName,
            "callerAvatar" to session.callerAvatar,
            "calleeId" to session.calleeId,
            "calleeName" to session.calleeName,
            "calleeAvatar" to session.calleeAvatar,
            "channelId" to session.channelId,
            "participants" to session.participants,
            "status" to session.status,
            "callerMicMuted" to session.callerMicMuted,
            "callerCameraOn" to session.callerCameraOn,
            "calleeMicMuted" to session.calleeMicMuted,
            "calleeCameraOn" to session.calleeCameraOn,
            "createdAt" to session.createdAt,
            "updatedAt" to session.updatedAt,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        val path = "$COLLECTION_VIDEO_CALLS/$callId"
        return try {
            db.collection(COLLECTION_VIDEO_CALLS).document(callId).set(payload).await()
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVideoCallState(
        callId: String,
        status: String? = null,
        micMuted: Boolean? = null,
        cameraOn: Boolean? = null,
        isCaller: Boolean = true,
        minTimestamp: Long = 1L
    ): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (callId.isBlank()) return Result.success(Unit)
        val path = "$COLLECTION_VIDEO_CALLS/$callId"
        val updates = buildMap<String, Any> {
            status?.let { put("status", it) }
            micMuted?.let { put(if (isCaller) "callerMicMuted" else "calleeMicMuted", it) }
            cameraOn?.let { put(if (isCaller) "callerCameraOn" else "calleeCameraOn", it) }
            put("updatedAt", maxOf(System.currentTimeMillis(), minTimestamp))
        }
        return try {
            db.collection(COLLECTION_VIDEO_CALLS).document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeVideoCalls(userId: String): Flow<List<VideoCallSession>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        return db.collection(COLLECTION_VIDEO_CALLS)
            .whereArrayContains("participants", uid)
            .snapshots()
            .map { snapshots ->
                val cutoff = System.currentTimeMillis() - 60L * 60L * 1000L
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    if (updatedAt < cutoff) return@mapNotNull null
                    VideoCallSession(
                        callId = doc.id,
                        callerId = data["callerId"] as? String ?: "",
                        callerName = data["callerName"] as? String ?: "",
                        callerAvatar = data["callerAvatar"] as? String ?: "",
                        calleeId = data["calleeId"] as? String ?: "",
                        calleeName = data["calleeName"] as? String ?: "",
                        calleeAvatar = data["calleeAvatar"] as? String ?: "",
                        channelId = data["channelId"] as? String ?: doc.id,
                        participants = (data["participants"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                        status = data["status"] as? String ?: "ENDED",
                        callerMicMuted = data["callerMicMuted"] as? Boolean ?: false,
                        callerCameraOn = data["callerCameraOn"] as? Boolean ?: true,
                        calleeMicMuted = data["calleeMicMuted"] as? Boolean ?: false,
                        calleeCameraOn = data["calleeCameraOn"] as? Boolean ?: true,
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: updatedAt,
                        updatedAt = updatedAt
                    )
                }.sortedByDescending { it.updatedAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_VIDEO_CALLS)
                emit(emptyList())
            }
    }

    suspend fun fetchPendingFriendRequestsOnce(userId: String): List<FriendRequestItem> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        if (uid != userId) return emptyList()
        return try {
            val snapshots = db.collection(COLLECTION_FRIEND_REQUESTS)
                .whereEqualTo("receiverId", uid)
                .whereEqualTo("status", "PENDING")
                .get()
                .await()
            snapshots.documents.mapNotNull { doc ->
                doc.data?.let { mapFriendRequest(doc.id, it) }
            }.sortedByDescending { it.updatedAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "One-shot pending friend requests fetch failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchRingingVideoCallsOnce(userId: String): List<VideoCallSession> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        if (uid != userId) return emptyList()
        return try {
            val cutoff = System.currentTimeMillis() - 90_000L
            val snapshots = db.collection(COLLECTION_VIDEO_CALLS)
                .whereArrayContains("participants", uid)
                .whereEqualTo("status", "RINGING")
                .get()
                .await()
            snapshots.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val calleeId = data["calleeId"] as? String ?: ""
                if (calleeId != uid) return@mapNotNull null
                val updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                if (updatedAt > 0L && updatedAt < cutoff) return@mapNotNull null
                VideoCallSession(
                    callId = doc.id,
                    callerId = data["callerId"] as? String ?: "",
                    callerName = data["callerName"] as? String ?: "",
                    callerAvatar = data["callerAvatar"] as? String ?: "",
                    calleeId = calleeId,
                    calleeName = data["calleeName"] as? String ?: "",
                    calleeAvatar = data["calleeAvatar"] as? String ?: "",
                    channelId = data["channelId"] as? String ?: doc.id,
                    participants = (data["participants"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                    status = data["status"] as? String ?: "RINGING",
                    callerMicMuted = data["callerMicMuted"] as? Boolean ?: false,
                    callerCameraOn = data["callerCameraOn"] as? Boolean ?: true,
                    calleeMicMuted = data["calleeMicMuted"] as? Boolean ?: false,
                    calleeCameraOn = data["calleeCameraOn"] as? Boolean ?: true,
                    createdAt = (data["createdAt"] as? Number)?.toLong() ?: updatedAt,
                    updatedAt = updatedAt
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "One-shot ringing calls fetch failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchVideoCallStatusOnce(callId: String): String? {
        if (auth.currentUser == null || callId.isBlank()) return null
        return try {
            val snap = db.collection(COLLECTION_VIDEO_CALLS).document(callId).get().await()
            if (snap.exists()) snap.getString("status") else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "One-shot call status fetch failed for $callId: ${e.message}")
            null
        }
    }

    // ==========================================
    // IN-APP E-COMMERCE STORE ORDERS
    // ==========================================

    suspend fun placeStoreOrder(order: StoreOrder): Result<StoreOrder> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val orderId = order.id.ifBlank { "ord_${UUID.randomUUID().toString().replace("-", "").take(24)}" }
        val sellerId = order.sellerId.ifBlank { uid }.take(128)
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val safeQty = order.quantity.coerceIn(1, 10000)
        val safeUnit = order.unitPrice.coerceAtLeast(1.0)
        val safeTotal = (safeUnit * safeQty).coerceAtLeast(1.0)
        val resolved = order.copy(
            id = orderId,
            buyerId = uid,
            buyerName = order.buyerName.ifBlank { "مشتري litpro" }.take(120),
            buyerPhone = order.buyerPhone.trim().ifBlank { "0550000000" }.take(40),
            buyerWilaya = order.buyerWilaya.ifBlank { "الجزائر (16)" }.take(100),
            shippingAddress = order.shippingAddress.take(300),
            sellerId = sellerId,
            sellerName = order.sellerName.ifBlank { "متجر litpro" }.take(120),
            productId = order.productId.take(128),
            productTitle = order.productTitle.ifBlank { "منتج" }.take(200),
            unitPrice = safeUnit,
            quantity = safeQty,
            totalPrice = safeTotal,
            status = "PENDING",
            participants = listOf(uid, sellerId),
            createdAt = now,
            updatedAt = now
        )
        val payload = mapOf<String, Any>(
            "buyerId" to resolved.buyerId,
            "buyerName" to resolved.buyerName,
            "buyerPhone" to resolved.buyerPhone,
            "buyerWilaya" to resolved.buyerWilaya,
            "shippingAddress" to resolved.shippingAddress,
            "sellerId" to resolved.sellerId,
            "sellerName" to resolved.sellerName,
            "productId" to resolved.productId,
            "productTitle" to resolved.productTitle,
            "unitPrice" to resolved.unitPrice,
            "quantity" to resolved.quantity,
            "totalPrice" to resolved.totalPrice,
            "status" to resolved.status,
            "participants" to resolved.participants,
            "createdAt" to resolved.createdAt,
            "updatedAt" to resolved.updatedAt,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        val path = "$COLLECTION_STORE_ORDERS/$orderId"
        return try {
            db.collection(COLLECTION_STORE_ORDERS).document(orderId).set(payload).await()
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStoreOrderStatus(orderId: String, newStatus: String, minCreatedAt: Long = 1L): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_STORE_ORDERS/$orderId"
        return try {
            db.collection(COLLECTION_STORE_ORDERS)
                .document(orderId)
                .update(
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to maxOf(System.currentTimeMillis(), minCreatedAt)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeUserOrders(userId: String): Flow<List<StoreOrder>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        return db.collection(COLLECTION_STORE_ORDERS)
            .whereArrayContains("participants", uid)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    StoreOrder(
                        id = doc.id,
                        buyerId = data["buyerId"] as? String ?: "",
                        buyerName = data["buyerName"] as? String ?: "",
                        buyerPhone = data["buyerPhone"] as? String ?: "",
                        buyerWilaya = data["buyerWilaya"] as? String ?: "",
                        shippingAddress = data["shippingAddress"] as? String ?: "",
                        sellerId = data["sellerId"] as? String ?: "",
                        sellerName = data["sellerName"] as? String ?: "",
                        productId = data["productId"] as? String ?: "",
                        productTitle = data["productTitle"] as? String ?: "",
                        unitPrice = (data["unitPrice"] as? Number)?.toDouble() ?: 0.0,
                        quantity = (data["quantity"] as? Number)?.toInt() ?: 1,
                        totalPrice = (data["totalPrice"] as? Number)?.toDouble() ?: 0.0,
                        status = data["status"] as? String ?: "PENDING",
                        participants = (data["participants"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
                        updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_STORE_ORDERS)
                emit(emptyList())
            }
    }

    // ==========================================
    // PREMIUM SUBSCRIPTIONS
    // ==========================================

    suspend fun saveSubscription(tier: PremiumTier, autoRenew: Boolean = true): Result<UserSubscription> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_SUBSCRIPTIONS/$uid"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val expiresAt = now + 30L * 86_400_000L
        val sub = UserSubscription(
            userId = uid,
            planId = tier.id,
            planTitle = tier.titleAr,
            priceDzd = tier.priceDzd,
            status = "ACTIVE",
            autoRenew = autoRenew,
            startedAt = now,
            expiresAt = expiresAt,
            updatedAt = now
        )
        return try {
            val docRef = db.collection(COLLECTION_SUBSCRIPTIONS).document(uid)
            val exists = docRef.get().await().exists()
            if (!exists) {
                val createPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "planId" to sub.planId,
                    "planTitle" to sub.planTitle,
                    "priceDzd" to sub.priceDzd,
                    "status" to "ACTIVE",
                    "autoRenew" to autoRenew,
                    "startedAt" to sub.startedAt,
                    "expiresAt" to sub.expiresAt,
                    "updatedAt" to sub.updatedAt,
                    "serverCreatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf<String, Any>(
                    "planId" to sub.planId,
                    "planTitle" to sub.planTitle,
                    "priceDzd" to sub.priceDzd,
                    "status" to "ACTIVE",
                    "autoRenew" to autoRenew,
                    "startedAt" to sub.startedAt,
                    "expiresAt" to sub.expiresAt,
                    "updatedAt" to sub.updatedAt
                )
                docRef.update(updatePayload).await()
            }
            // Reflect tier on private and public profiles
            runCatching {
                db.collection(COLLECTION_USERS).document(uid).update(
                    mapOf("premiumTier" to tier.id, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            runCatching {
                db.collection(COLLECTION_PUBLIC_PROFILES).document(uid).update(
                    mapOf("premiumTier" to tier.id, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(sub)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelSubscription(): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_SUBSCRIPTIONS/$uid"
        return try {
            val docRef = db.collection(COLLECTION_SUBSCRIPTIONS).document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val startedAt = (snap.data?.get("startedAt") as? Number)?.toLong() ?: 1L
                val now = maxOf(System.currentTimeMillis(), startedAt)
                docRef.update(
                    mapOf(
                        "status" to "CANCELLED",
                        "autoRenew" to false,
                        "updatedAt" to now
                    )
                ).await()
            }
            runCatching {
                db.collection(COLLECTION_USERS).document(uid).update(
                    mapOf("premiumTier" to "FREE", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            runCatching {
                db.collection(COLLECTION_PUBLIC_PROFILES).document(uid).update(
                    mapOf("premiumTier" to "FREE", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSubscription(userId: String): Flow<UserSubscription?> {
        val uid = auth.currentUser?.uid ?: return flowOf(null)
        if (uid != userId) return flowOf(null)
        return db.collection(COLLECTION_SUBSCRIPTIONS)
            .document(uid)
            .snapshots()
            .map { doc ->
                if (!doc.exists()) return@map null
                val data = doc.data ?: return@map null
                UserSubscription(
                    userId = doc.id,
                    planId = data["planId"] as? String ?: "FREE",
                    planTitle = data["planTitle"] as? String ?: PremiumTier.FREE.titleAr,
                    priceDzd = (data["priceDzd"] as? Number)?.toInt() ?: 0,
                    status = data["status"] as? String ?: "ACTIVE",
                    autoRenew = data["autoRenew"] as? Boolean ?: true,
                    startedAt = (data["startedAt"] as? Number)?.toLong() ?: 0L,
                    expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L,
                    updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, "$COLLECTION_SUBSCRIPTIONS/$uid")
                emit(null)
            }
    }

    // ==========================================
    // ADMIN ROLE CHECK & CONTENT MODERATION DASHBOARD
    // ==========================================

    suspend fun checkIsAdmin(userId: String): Boolean {
        val user = auth.currentUser ?: return false
        if (user.uid != userId) return false
        return try {
            val tokenResult = user.getIdToken(false).await()
            tokenResult.claims["admin"] == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun submitModerationReport(
        reporterName: String,
        targetType: String,
        targetId: String,
        targetAuthorId: String = "",
        targetTitle: String = "",
        reason: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول للإبلاغ."))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val path = "$COLLECTION_MODERATION_REPORTS/$reportId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val validType = when (targetType.uppercase()) {
            "USER", "PRODUCT" -> targetType.uppercase()
            else -> "POST"
        }
        val payload = mapOf<String, Any>(
            "reporterId" to uid,
            "reporterName" to reporterName.ifBlank { "مستخدم litpro" }.take(120),
            "targetType" to validType,
            "targetId" to targetId.ifBlank { "unknown" }.take(128),
            "targetAuthorId" to targetAuthorId.take(128),
            "targetTitle" to targetTitle.take(200),
            "reason" to reason.trim().ifBlank { "مخالفة محتوى" }.take(500),
            "status" to "OPEN",
            "adminNotes" to "",
            "createdAt" to now,
            "updatedAt" to now,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection(COLLECTION_MODERATION_REPORTS).document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeModerationReports(userId: String, isAdmin: Boolean): Flow<List<ModerationReport>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        val query = if (isAdmin) {
            db.collection(COLLECTION_MODERATION_REPORTS)
        } else {
            db.collection(COLLECTION_MODERATION_REPORTS).whereEqualTo("reporterId", uid)
        }
        return query.snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    ModerationReport(
                        id = doc.id,
                        reporterId = data["reporterId"] as? String ?: "",
                        reporterName = data["reporterName"] as? String ?: "",
                        targetType = data["targetType"] as? String ?: "POST",
                        targetId = data["targetId"] as? String ?: "",
                        targetAuthorId = data["targetAuthorId"] as? String ?: "",
                        targetTitle = data["targetTitle"] as? String ?: "",
                        reason = data["reason"] as? String ?: "",
                        status = data["status"] as? String ?: "OPEN",
                        adminNotes = data["adminNotes"] as? String ?: "",
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
                        updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    )
                }.sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_MODERATION_REPORTS)
                emit(emptyList())
            }
    }

    suspend fun updateModerationReport(
        reportId: String,
        status: String,
        adminNotes: String,
        minCreatedAt: Long = 1L
    ): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_MODERATION_REPORTS/$reportId"
        return try {
            db.collection(COLLECTION_MODERATION_REPORTS)
                .document(reportId)
                .update(
                    mapOf(
                        "status" to status,
                        "adminNotes" to adminNotes.take(500),
                        "updatedAt" to maxOf(System.currentTimeMillis(), minCreatedAt)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePostAsAdmin(postId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_POSTS/$postId"
        return try {
            db.collection(COLLECTION_POSTS).document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ==========================================
    // YASSIR-STYLE TRANSPORT MARKETPLACE (ACCOUNTS & RIDES)
    // ==========================================

    suspend fun saveTransportAccount(account: TransportAccount): Result<TransportAccount> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لحفظ حساب النقل."))
        val path = "$COLLECTION_TRANSPORT_ACCOUNTS/$uid"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val validRole = if (account.role.uppercase() == "DRIVER") "DRIVER" else "PASSENGER"
        val validVehicleType = when (account.vehicleType.uppercase()) {
            "COMFORT", "XL", "INTERCITY" -> account.vehicleType.uppercase()
            else -> "ECONOMY"
        }
        val seats = account.seatsCount.coerceIn(1, 8)
        return try {
            val docRef = db.collection(COLLECTION_TRANSPORT_ACCOUNTS).document(uid)
            val snap = docRef.get().await()
            val prevCreatedAt = (snap.data?.get("createdAt") as? Number)?.toLong() ?: now
            val safeUpdatedAt = maxOf(now, prevCreatedAt)
            val resolved = account.copy(
                userId = uid,
                fullName = account.fullName.trim().ifBlank { "مستخدم litpro" }.take(120),
                handle = account.handle.trim().take(80),
                avatarUrl = account.avatarUrl.take(350_000),
                phone = account.phone.trim().take(40),
                wilaya = account.wilaya.trim().ifBlank { "الجزائر (16)" }.take(100),
                role = validRole,
                vehicleModel = account.vehicleModel.trim().take(120),
                vehiclePlate = account.vehiclePlate.trim().take(40),
                vehicleColor = account.vehicleColor.trim().take(40),
                vehicleType = validVehicleType,
                seatsCount = seats,
                isRegistered = true,
                createdAt = prevCreatedAt,
                updatedAt = safeUpdatedAt
            )
            if (!snap.exists()) {
                val createPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "fullName" to resolved.fullName,
                    "handle" to resolved.handle,
                    "avatarUrl" to resolved.avatarUrl,
                    "phone" to resolved.phone,
                    "wilaya" to resolved.wilaya,
                    "role" to resolved.role,
                    "vehicleModel" to resolved.vehicleModel,
                    "vehiclePlate" to resolved.vehiclePlate,
                    "vehicleColor" to resolved.vehicleColor,
                    "vehicleType" to resolved.vehicleType,
                    "seatsCount" to resolved.seatsCount,
                    "isDriverOnline" to resolved.isDriverOnline,
                    "isRegistered" to true,
                    "rating" to resolved.rating.coerceIn(0.0, 5.0),
                    "completedRidesCount" to resolved.completedRidesCount.coerceAtLeast(0),
                    "createdAt" to resolved.createdAt,
                    "updatedAt" to resolved.updatedAt,
                    "serverCreatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf<String, Any>(
                    "fullName" to resolved.fullName,
                    "handle" to resolved.handle,
                    "avatarUrl" to resolved.avatarUrl,
                    "phone" to resolved.phone,
                    "wilaya" to resolved.wilaya,
                    "role" to resolved.role,
                    "vehicleModel" to resolved.vehicleModel,
                    "vehiclePlate" to resolved.vehiclePlate,
                    "vehicleColor" to resolved.vehicleColor,
                    "vehicleType" to resolved.vehicleType,
                    "seatsCount" to resolved.seatsCount,
                    "isDriverOnline" to resolved.isDriverOnline,
                    "isRegistered" to true,
                    "updatedAt" to resolved.updatedAt
                )
                docRef.update(updatePayload).await()
            }
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setDriverOnlineStatus(isOnline: Boolean, minCreatedAt: Long = 1L): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_TRANSPORT_ACCOUNTS/$uid"
        return try {
            val docRef = db.collection(COLLECTION_TRANSPORT_ACCOUNTS).document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("سجّل حساب السائق أولاً."))
            }
            val created = (snap.data?.get("createdAt") as? Number)?.toLong() ?: minCreatedAt
            docRef.update(
                mapOf(
                    "isDriverOnline" to isOnline,
                    "updatedAt" to maxOf(System.currentTimeMillis(), created)
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeTransportAccounts(): Flow<List<TransportAccount>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        return db.collection(COLLECTION_TRANSPORT_ACCOUNTS)
            .snapshots()
            .map { snapshots ->
                snapshots.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    TransportAccount(
                        userId = data["userId"] as? String ?: doc.id,
                        fullName = data["fullName"] as? String ?: "",
                        handle = data["handle"] as? String ?: "",
                        avatarUrl = data["avatarUrl"] as? String ?: "",
                        phone = data["phone"] as? String ?: "",
                        wilaya = data["wilaya"] as? String ?: "الجزائر (16)",
                        role = data["role"] as? String ?: "PASSENGER",
                        vehicleModel = data["vehicleModel"] as? String ?: "",
                        vehiclePlate = data["vehiclePlate"] as? String ?: "",
                        vehicleColor = data["vehicleColor"] as? String ?: "",
                        vehicleType = data["vehicleType"] as? String ?: "ECONOMY",
                        seatsCount = (data["seatsCount"] as? Number)?.toInt() ?: 4,
                        isDriverOnline = data["isDriverOnline"] as? Boolean ?: false,
                        isRegistered = data["isRegistered"] as? Boolean ?: true,
                        rating = (data["rating"] as? Number)?.toDouble() ?: 5.0,
                        completedRidesCount = (data["completedRidesCount"] as? Number)?.toInt() ?: 0,
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
                        updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
                    )
                }.sortedByDescending { it.isDriverOnline }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_TRANSPORT_ACCOUNTS)
                emit(emptyList())
            }
    }

    suspend fun requestTransportRide(ride: TransportRide): Result<TransportRide> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لطلب رحلة."))
        val rideId = "ride_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val path = "$COLLECTION_TRANSPORT_RIDES/$rideId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val validType = when (ride.rideType.uppercase()) {
            "COMFORT", "XL", "INTERCITY" -> ride.rideType.uppercase()
            else -> "ECONOMY"
        }
        val pickupAddr = ride.pickupAddress.trim().ifBlank { "نقطة الانطلاق" }.take(250)
        val destAddr = ride.destinationAddress.trim().ifBlank { "الوجهة المطلوبة" }.take(250)
        val resolved = ride.copy(
            rideId = rideId,
            passengerId = uid,
            passengerName = ride.passengerName.trim().ifBlank { "راكب litpro" }.take(120),
            passengerPhone = ride.passengerPhone.trim().take(40),
            driverId = ride.driverId.takeIf { it.isNotBlank() && it != uid }.orEmpty().take(128),
            driverName = "",
            driverPhone = "",
            vehicleInfo = "",
            pickupWilaya = ride.pickupWilaya.trim().ifBlank { "الجزائر (16)" }.take(100),
            pickupAddress = if (pickupAddr.length < 2) "$pickupAddr ." else pickupAddr,
            destinationWilaya = ride.destinationWilaya.trim().ifBlank { "الجزائر (16)" }.take(100),
            destinationAddress = if (destAddr.length < 2) "$destAddr ." else destAddr,
            rideType = validType,
            distanceKm = ride.distanceKm.coerceIn(1, 3000),
            estimatedPriceDzd = ride.estimatedPriceDzd.coerceAtLeast(150),
            passengerNotes = ride.passengerNotes.trim().take(300),
            status = "REQUESTED",
            createdAt = now,
            updatedAt = now
        )
        val payload = mutableMapOf<String, Any>(
            "rideId" to resolved.rideId,
            "passengerId" to resolved.passengerId,
            "passengerName" to resolved.passengerName,
            "passengerPhone" to resolved.passengerPhone,
            "driverId" to resolved.driverId,
            "driverName" to "",
            "driverPhone" to "",
            "vehicleInfo" to "",
            "pickupWilaya" to resolved.pickupWilaya,
            "pickupAddress" to resolved.pickupAddress,
            "destinationWilaya" to resolved.destinationWilaya,
            "destinationAddress" to resolved.destinationAddress,
            "rideType" to resolved.rideType,
            "distanceKm" to resolved.distanceKm,
            "estimatedPriceDzd" to resolved.estimatedPriceDzd,
            "passengerNotes" to resolved.passengerNotes,
            "status" to "REQUESTED",
            "createdAt" to resolved.createdAt,
            "updatedAt" to resolved.updatedAt,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        ).apply {
            resolved.pickupLat?.let { put("pickupLat", it) }
            resolved.pickupLng?.let { put("pickupLng", it) }
            resolved.dropoffLat?.let { put("dropoffLat", it) }
            resolved.dropoffLng?.let { put("dropoffLng", it) }
        }
        return try {
            db.collection(COLLECTION_TRANSPORT_RIDES).document(rideId).set(payload).await()
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptTransportRide(
        rideId: String,
        driverAccount: TransportAccount,
        minCreatedAt: Long = 1L
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لقبول الرحلة."))
        val path = "$COLLECTION_TRANSPORT_RIDES/$rideId"
        val vehicleSummary = listOf(driverAccount.vehicleModel, driverAccount.vehiclePlate)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "سيارة ${driverAccount.vehicleType}" }
            .take(160)
        return try {
            db.collection(COLLECTION_TRANSPORT_RIDES)
                .document(rideId)
                .update(
                    mapOf(
                        "driverId" to uid,
                        "driverName" to driverAccount.fullName.ifBlank { "سائق litpro" }.take(120),
                        "driverPhone" to driverAccount.phone.take(40),
                        "vehicleInfo" to vehicleSummary,
                        "status" to "ACCEPTED",
                        "updatedAt" to maxOf(System.currentTimeMillis(), minCreatedAt)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTransportRideStatus(
        rideId: String,
        newStatus: String,
        minCreatedAt: Long = 1L
    ): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_TRANSPORT_RIDES/$rideId"
        return try {
            db.collection(COLLECTION_TRANSPORT_RIDES)
                .document(rideId)
                .update(
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to maxOf(System.currentTimeMillis(), minCreatedAt)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun mapDocToTransportRide(docId: String, data: Map<String, Any>): TransportRide {
        return TransportRide(
            rideId = data["rideId"] as? String ?: docId,
            passengerId = data["passengerId"] as? String ?: "",
            passengerName = data["passengerName"] as? String ?: "",
            passengerPhone = data["passengerPhone"] as? String ?: "",
            driverId = data["driverId"] as? String ?: "",
            driverName = data["driverName"] as? String ?: "",
            driverPhone = data["driverPhone"] as? String ?: "",
            vehicleInfo = data["vehicleInfo"] as? String ?: "",
            pickupWilaya = data["pickupWilaya"] as? String ?: "الجزائر (16)",
            pickupAddress = data["pickupAddress"] as? String ?: "",
            pickupLat = (data["pickupLat"] as? Number)?.toDouble(),
            pickupLng = (data["pickupLng"] as? Number)?.toDouble(),
            destinationWilaya = data["destinationWilaya"] as? String ?: "الجزائر (16)",
            destinationAddress = data["destinationAddress"] as? String ?: "",
            dropoffLat = (data["dropoffLat"] as? Number)?.toDouble(),
            dropoffLng = (data["dropoffLng"] as? Number)?.toDouble(),
            rideType = data["rideType"] as? String ?: "ECONOMY",
            distanceKm = (data["distanceKm"] as? Number)?.toInt() ?: 8,
            estimatedPriceDzd = (data["estimatedPriceDzd"] as? Number)?.toInt() ?: 350,
            passengerNotes = data["passengerNotes"] as? String ?: "",
            status = data["status"] as? String ?: "REQUESTED",
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    fun observeUserTransportRides(userId: String): Flow<List<TransportRide>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())
        val passengerFlow = db.collection(COLLECTION_TRANSPORT_RIDES)
            .whereEqualTo("passengerId", uid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { d -> d.data?.let { mapDocToTransportRide(d.id, it) } } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_TRANSPORT_RIDES)
                emit(emptyList())
            }
        val driverFlow = db.collection(COLLECTION_TRANSPORT_RIDES)
            .whereEqualTo("driverId", uid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { d -> d.data?.let { mapDocToTransportRide(d.id, it) } } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_TRANSPORT_RIDES)
                emit(emptyList())
            }
        return combine(passengerFlow, driverFlow) { asPassenger, asDriver ->
            (asPassenger + asDriver)
                .distinctBy { it.rideId }
                .sortedByDescending { it.createdAt }
        }
    }

    fun observeOpenTransportRides(): Flow<List<TransportRide>> {
        if (auth.currentUser == null) return flowOf(emptyList())
        return db.collection(COLLECTION_TRANSPORT_RIDES)
            .whereEqualTo("status", "REQUESTED")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { d -> d.data?.let { mapDocToTransportRide(d.id, it) } }
                    .sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_TRANSPORT_RIDES)
                emit(emptyList())
            }
    }

    // ==========================================
    // COMMUNITY GROUPS (LEADER ADMISSION + ADMIN / DEPUTY ADMIN ROLES)
    // ==========================================

    suspend fun createGroup(
        name: String,
        description: String,
        leaderName: String,
        isDiscoverable: Boolean = true,
        ephemeral24hEnabled: Boolean = true
    ): Result<GroupChat> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول لإنشاء جروب."))
        val safeName = name.trim().take(120)
        if (safeName.length < 2) {
            return Result.failure(IllegalArgumentException("يجب أن يكون اسم الجروب حرفين على الأقل."))
        }
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val path = "$COLLECTION_GROUPS/$groupId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val cleanLeaderName = leaderName.trim().ifBlank { "قائد الجروب" }.take(120)
        val payload = mapOf<String, Any>(
            "groupId" to groupId,
            "name" to safeName,
            "description" to description.trim().take(600),
            "leaderId" to uid,
            "leaderName" to cleanLeaderName,
            "adminIds" to emptyList<String>(),
            "deputyAdminIds" to emptyList<String>(),
            "memberIds" to listOf(uid),
            "pendingMemberIds" to emptyList<String>(),
            "memberNames" to mapOf(uid to cleanLeaderName),
            "pendingMemberNames" to emptyMap<String, String>(),
            "isDiscoverable" to isDiscoverable,
            "ephemeral24hEnabled" to ephemeral24hEnabled,
            "lastMessagePreview" to "",
            "lastMessageAt" to now,
            "createdAt" to now,
            "updatedAt" to now,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection(COLLECTION_GROUPS).document(groupId).set(payload).await()
            Result.success(
                GroupChat(
                    groupId = groupId,
                    name = safeName,
                    description = description.trim().take(600),
                    leaderId = uid,
                    leaderName = cleanLeaderName,
                    adminIds = emptyList(),
                    deputyAdminIds = emptyList(),
                    memberIds = listOf(uid),
                    pendingMemberIds = emptyList(),
                    memberNames = mapOf(uid to cleanLeaderName),
                    pendingMemberNames = emptyMap(),
                    isDiscoverable = isDiscoverable,
                    ephemeral24hEnabled = ephemeral24hEnabled,
                    lastMessagePreview = "",
                    lastMessageAt = now,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun mapDocToGroupChat(docId: String, data: Map<String, Any>): GroupChat {
        val memberIds = (data["memberIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val adminIds = (data["adminIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val deputyAdminIds = (data["deputyAdminIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val pendingMemberIds = (data["pendingMemberIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val memberNames = (data["memberNames"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
            val ks = k as? String
            val vs = v as? String
            if (!ks.isNullOrBlank() && !vs.isNullOrBlank()) ks to vs else null
        }?.toMap().orEmpty()
        val pendingNames = (data["pendingMemberNames"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
            val ks = k as? String
            val vs = v as? String
            if (!ks.isNullOrBlank() && !vs.isNullOrBlank()) ks to vs else null
        }?.toMap().orEmpty()

        return GroupChat(
            groupId = data["groupId"] as? String ?: docId,
            name = data["name"] as? String ?: "",
            description = data["description"] as? String ?: "",
            leaderId = data["leaderId"] as? String ?: "",
            leaderName = data["leaderName"] as? String ?: "",
            adminIds = adminIds,
            deputyAdminIds = deputyAdminIds,
            memberIds = memberIds,
            pendingMemberIds = pendingMemberIds,
            memberNames = memberNames,
            pendingMemberNames = pendingNames,
            isDiscoverable = data["isDiscoverable"] as? Boolean ?: true,
            ephemeral24hEnabled = data["ephemeral24hEnabled"] as? Boolean ?: true,
            lastMessagePreview = data["lastMessagePreview"] as? String ?: "",
            lastMessageAt = (data["lastMessageAt"] as? Number)?.toLong() ?: 0L,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    fun observeGroups(userId: String): Flow<List<GroupChat>> {
        val uid = auth.currentUser?.uid ?: return flowOf(emptyList())
        if (uid != userId) return flowOf(emptyList())

        val discoverableFlow = db.collection(COLLECTION_GROUPS)
            .whereEqualTo("isDiscoverable", true)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { d -> d.data?.let { mapDocToGroupChat(d.id, it) } } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_GROUPS)
                emit(emptyList())
            }

        val myMemberFlow = db.collection(COLLECTION_GROUPS)
            .whereArrayContains("memberIds", uid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { d -> d.data?.let { mapDocToGroupChat(d.id, it) } } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_GROUPS)
                emit(emptyList())
            }

        val myPendingFlow = db.collection(COLLECTION_GROUPS)
            .whereArrayContains("pendingMemberIds", uid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { d -> d.data?.let { mapDocToGroupChat(d.id, it) } } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, COLLECTION_GROUPS)
                emit(emptyList())
            }

        return combine(discoverableFlow, myMemberFlow, myPendingFlow) { disc, mine, pend ->
            (mine + pend + disc)
                .distinctBy { it.groupId }
                .sortedByDescending { it.lastMessageAt }
        }
    }

    suspend fun requestJoinGroup(group: GroupChat, applicantName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (group.isMember(uid)) return Result.success(Unit)
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        val nextPending = (group.pendingMemberIds + uid).distinct()
        val nextPendingNames = group.pendingMemberNames.toMutableMap().apply {
            put(uid, applicantName.trim().ifBlank { "عضو" }.take(120))
        }
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "pendingMemberIds" to nextPending,
                    "pendingMemberNames" to nextPendingNames,
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelJoinGroupRequest(group: GroupChat): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        val nextPending = group.pendingMemberIds.filter { it != uid }
        val nextPendingNames = group.pendingMemberNames.filterKeys { it != uid }
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "pendingMemberIds" to nextPending,
                    "pendingMemberNames" to nextPendingNames,
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Exclusively executed by the Group Leader ("قائد الجروب هو لي يدخل").
     */
    suspend fun admitGroupMember(
        group: GroupChat,
        targetUserId: String,
        targetUserName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (group.leaderId != uid) {
            return Result.failure(IllegalStateException("قائد الجروب فقط يمكنه إدخال الأعضاء الجدد."))
        }
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        val nextMembers = (group.memberIds + targetUserId).distinct()
        val nextPending = group.pendingMemberIds.filter { it != targetUserId }
        val nextMemberNames = group.memberNames.toMutableMap().apply {
            put(targetUserId, targetUserName.ifBlank { group.pendingMemberNames[targetUserId].orEmpty().ifBlank { "عضو" } }.take(120))
        }
        val nextPendingNames = group.pendingMemberNames.filterKeys { it != targetUserId }
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "memberIds" to nextMembers,
                    "pendingMemberIds" to nextPending,
                    "memberNames" to nextMemberNames,
                    "pendingMemberNames" to nextPendingNames,
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectGroupJoinRequest(group: GroupChat, targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (group.leaderId != uid) {
            return Result.failure(IllegalStateException("قائد الجروب فقط يمكنه رفض طلبات الدخول."))
        }
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "pendingMemberIds" to group.pendingMemberIds.filter { it != targetUserId },
                    "pendingMemberNames" to group.pendingMemberNames.filterKeys { it != targetUserId },
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupMemberRole(
        group: GroupChat,
        targetUserId: String,
        role: GroupRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (group.leaderId != uid) {
            return Result.failure(IllegalStateException("قائد الجروب فقط يحدد الأدمين ونائب الأدمين."))
        }
        if (targetUserId == group.leaderId || !group.memberIds.contains(targetUserId)) {
            return Result.success(Unit)
        }
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        val nextAdmins = group.adminIds.filter { it != targetUserId }.toMutableList()
        val nextDeputies = group.deputyAdminIds.filter { it != targetUserId }.toMutableList()
        when (role) {
            GroupRole.ADMIN -> nextAdmins.add(targetUserId)
            GroupRole.DEPUTY_ADMIN -> nextDeputies.add(targetUserId)
            else -> {}
        }
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "adminIds" to nextAdmins.distinct(),
                    "deputyAdminIds" to nextDeputies.distinct(),
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeOrLeaveGroupMember(group: GroupChat, targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (targetUserId == group.leaderId) {
            return Result.failure(IllegalStateException("لا يمكن إزالة قائد الجروب."))
        }
        if (uid != group.leaderId && uid != targetUserId) {
            return Result.failure(IllegalStateException("غير مصرح لك بإخراج هذا العضو."))
        }
        val path = "$COLLECTION_GROUPS/${group.groupId}"
        val now = maxOf(System.currentTimeMillis(), group.createdAt)
        return try {
            db.collection(COLLECTION_GROUPS).document(group.groupId).update(
                mapOf(
                    "memberIds" to group.memberIds.filter { it != targetUserId },
                    "adminIds" to group.adminIds.filter { it != targetUserId },
                    "deputyAdminIds" to group.deputyAdminIds.filter { it != targetUserId },
                    "memberNames" to group.memberNames.filterKeys { it != targetUserId },
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessage>> {
        if (auth.currentUser == null || groupId.isBlank()) return flowOf(emptyList())
        return db.collection(COLLECTION_GROUPS)
            .document(groupId)
            .collection(SUBCOLLECTION_GROUP_MESSAGES)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                val expiredRefs = mutableListOf<DocumentReference>()
                val active = snap.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val createdAt = (data["createdAt"] as? Number)?.toLong() ?: now
                    val expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (createdAt + MESSAGE_MAX_AGE_MS)
                    if (expiresAt <= now) {
                        expiredRefs.add(doc.reference)
                        null
                    } else {
                        GroupMessage(
                            messageId = data["messageId"] as? String ?: doc.id,
                            groupId = data["groupId"] as? String ?: groupId,
                            senderId = data["senderId"] as? String ?: "",
                            senderName = data["senderName"] as? String ?: "",
                            senderRole = data["senderRole"] as? String ?: GroupRole.MEMBER.id,
                            content = data["content"] as? String ?: "",
                            createdAt = createdAt,
                            expiresAt = expiresAt
                        )
                    }
                }.sortedBy { it.createdAt }
                if (expiredRefs.isNotEmpty()) {
                    backgroundCleanupScope.launch {
                        deleteDocumentReferencesInBatches(expiredRefs)
                    }
                }
                active
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(error, OperationType.LIST, "$COLLECTION_GROUPS/$groupId/$SUBCOLLECTION_GROUP_MESSAGES")
                emit(emptyList())
            }
    }

    suspend fun sendGroupMessage(
        group: GroupChat,
        senderName: String,
        content: String,
        ttlHours: Int = 24
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        if (!group.isMember(uid)) {
            return Result.failure(IllegalStateException("قائد الجروب يجب أن يوافق على دخولك أولاً."))
        }
        val cleanContent = content.trim().take(5000)
        if (cleanContent.isBlank()) return Result.success(Unit)
        val msgId = "gm_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val expiresAt = if (group.ephemeral24hEnabled) {
            now + (ttlHours.coerceIn(1, 24) * 3600_000L)
        } else {
            now + (365L * 24L * 3600_000L)
        }
        val senderRole = (group.roleOf(uid) ?: GroupRole.MEMBER).id
        val msgPayload = buildMap<String, Any> {
            put("messageId", msgId)
            put("groupId", group.groupId)
            put("senderId", uid)
            put("senderName", senderName.trim().ifBlank { "عضو" }.take(120))
            put("senderRole", senderRole)
            put("content", cleanContent)
            put("createdAt", now)
            put("expiresAt", expiresAt)
            if (group.ephemeral24hEnabled) {
                put("ttlExpireAt", Timestamp(Date(expiresAt)))
            }
            put("serverCreatedAt", FieldValue.serverTimestamp())
        }
        val msgPath = "$COLLECTION_GROUPS/${group.groupId}/$SUBCOLLECTION_GROUP_MESSAGES/$msgId"
        return try {
            db.collection(COLLECTION_GROUPS)
                .document(group.groupId)
                .collection(SUBCOLLECTION_GROUP_MESSAGES)
                .document(msgId)
                .set(msgPayload)
                .await()
            db.collection(COLLECTION_GROUPS)
                .document(group.groupId)
                .update(
                    mapOf(
                        "lastMessagePreview" to cleanContent.take(300),
                        "lastMessageAt" to maxOf(now, group.createdAt),
                        "updatedAt" to maxOf(now, group.createdAt)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupMessage(groupId: String, messageId: String): Result<Unit> {
        auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val path = "$COLLECTION_GROUPS/$groupId/$SUBCOLLECTION_GROUP_MESSAGES/$messageId"
        return try {
            db.collection(COLLECTION_GROUPS)
                .document(groupId)
                .collection(SUBCOLLECTION_GROUP_MESSAGES)
                .document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // 22. Real-Time Social Activity Notifications (Likes, Comments, Replies, Mentions, Profile Visits, Group Additions)
    suspend fun createActivityNotification(
        targetUserId: String,
        actorName: String,
        actorHandle: String = "",
        actorAvatar: String = "",
        type: String,
        message: String,
        relatedPostId: String = "",
        relatedCommentId: String = "",
        relatedGroupId: String = "",
        relatedGroupName: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        val cleanTargetId = targetUserId.trim().take(128)
        if (cleanTargetId.isBlank() || cleanTargetId == uid) {
            return Result.success(Unit)
        }
        val cleanType = type.trim().uppercase()
        if (cleanType !in setOf("POST_LIKE", "POST_COMMENT", "COMMENT_REPLY", "MENTION", "PROFILE_VISIT", "GROUP_ADDED")) {
            return Result.failure(IllegalArgumentException("نوع إشعار غير صالح: $cleanType"))
        }
        val notifId = "act_${UUID.randomUUID()}"
        val path = "$COLLECTION_ACTIVITY_NOTIFICATIONS/$notifId"
        val now = System.currentTimeMillis().coerceAtLeast(1L)
        val payload = linkedMapOf<String, Any>(
            "notificationId" to notifId,
            "targetUserId" to cleanTargetId,
            "actorId" to uid,
            "actorName" to actorName.trim().ifBlank { "مستخدم LAIT PRO" }.take(120),
            "type" to cleanType,
            "message" to message.trim().ifBlank { "إشعار نشاط جديد" }.take(300),
            "isRead" to false,
            "createdAt" to now,
            "serverCreatedAt" to FieldValue.serverTimestamp()
        ).apply {
            val cleanHandle = actorHandle.trim().take(80)
            if (cleanHandle.isNotBlank()) put("actorHandle", cleanHandle)
            val cleanAvatar = actorAvatar.trim()
            if (cleanAvatar.isNotBlank() && cleanAvatar.length <= 350_000) put("actorAvatar", cleanAvatar)
            val cleanPostId = relatedPostId.trim().take(128)
            if (cleanPostId.isNotBlank()) put("relatedPostId", cleanPostId)
            val cleanCommentId = relatedCommentId.trim().take(128)
            if (cleanCommentId.isNotBlank()) put("relatedCommentId", cleanCommentId)
            val cleanGroupId = relatedGroupId.trim().take(128)
            if (cleanGroupId.isNotBlank()) put("relatedGroupId", cleanGroupId)
            val cleanGroupName = relatedGroupName.trim().take(120)
            if (cleanGroupName.isNotBlank()) put("relatedGroupName", cleanGroupName)
        }
        return try {
            db.collection(COLLECTION_ACTIVITY_NOTIFICATIONS)
                .document(notifId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeActivityNotifications(userId: String): Flow<List<ActivityNotification>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection(COLLECTION_ACTIVITY_NOTIFICATIONS)
            .whereEqualTo("targetUserId", userId)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@mapNotNull null
                    ActivityNotification(
                        notificationId = (data["notificationId"] as? String)?.ifBlank { doc.id } ?: doc.id,
                        targetUserId = data["targetUserId"] as? String ?: "",
                        actorId = data["actorId"] as? String ?: "",
                        actorName = data["actorName"] as? String ?: "",
                        actorHandle = data["actorHandle"] as? String ?: "",
                        actorAvatar = data["actorAvatar"] as? String ?: "",
                        type = data["type"] as? String ?: "POST_LIKE",
                        message = data["message"] as? String ?: "",
                        relatedPostId = data["relatedPostId"] as? String ?: "",
                        relatedCommentId = data["relatedCommentId"] as? String ?: "",
                        relatedGroupId = data["relatedGroupId"] as? String ?: "",
                        relatedGroupName = data["relatedGroupName"] as? String ?: "",
                        isRead = data["isRead"] as? Boolean ?: false,
                        createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                }.sortedByDescending { it.createdAt }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, COLLECTION_ACTIVITY_NOTIFICATIONS)
                emit(emptyList())
            }
    }

    suspend fun fetchUnreadActivityNotificationsOnce(userId: String): List<ActivityNotification> {
        if (userId.isBlank() || auth.currentUser == null) return emptyList()
        return try {
            val snap = db.collection(COLLECTION_ACTIVITY_NOTIFICATIONS)
                .whereEqualTo("targetUserId", userId)
                .limit(50)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@mapNotNull null
                val isRead = data["isRead"] as? Boolean ?: false
                if (isRead) return@mapNotNull null
                ActivityNotification(
                    notificationId = (data["notificationId"] as? String)?.ifBlank { doc.id } ?: doc.id,
                    targetUserId = data["targetUserId"] as? String ?: "",
                    actorId = data["actorId"] as? String ?: "",
                    actorName = data["actorName"] as? String ?: "",
                    actorHandle = data["actorHandle"] as? String ?: "",
                    actorAvatar = data["actorAvatar"] as? String ?: "",
                    type = data["type"] as? String ?: "POST_LIKE",
                    message = data["message"] as? String ?: "",
                    relatedPostId = data["relatedPostId"] as? String ?: "",
                    relatedCommentId = data["relatedCommentId"] as? String ?: "",
                    relatedGroupId = data["relatedGroupId"] as? String ?: "",
                    relatedGroupName = data["relatedGroupName"] as? String ?: "",
                    isRead = false,
                    createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                )
            }.sortedByDescending { it.createdAt }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Unread activity notifications fetch skipped: ${e.message}")
            emptyList()
        }
    }

    suspend fun markActivityNotificationRead(notificationId: String): Result<Unit> {
        val cleanId = notificationId.trim()
        if (cleanId.isBlank() || auth.currentUser == null) return Result.success(Unit)
        val path = "$COLLECTION_ACTIVITY_NOTIFICATIONS/$cleanId"
        return try {
            db.collection(COLLECTION_ACTIVITY_NOTIFICATIONS)
                .document(cleanId)
                .update("isRead", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllActivityNotificationsRead(userId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid != userId) return Result.success(Unit)
        return try {
            val unreadSnap = db.collection(COLLECTION_ACTIVITY_NOTIFICATIONS)
                .whereEqualTo("targetUserId", uid)
                .limit(100)
                .get()
                .await()
            val unreadDocs = unreadSnap.documents.filter { it.getBoolean("isRead") != true }
            if (unreadDocs.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unreadDocs.forEach { doc ->
                batch.update(doc.reference, "isRead", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "FirestoreService"
        private const val MESSAGE_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_PUBLIC_PROFILES = "public_profiles"
        private const val COLLECTION_WHOLESALE_PRODUCTS = "wholesale_products"
        private const val COLLECTION_MESSAGES = "messages"
        private const val COLLECTION_POSTS = "social_posts"
        private const val COLLECTION_STORIES = "stories"
        private const val COLLECTION_DAILY_SNAPS = "daily_snaps"
        private const val COLLECTION_VOICE_ROOMS = "voice_rooms"
        private const val COLLECTION_TYPING_STATUS = "typing_status"
        private const val COLLECTION_MEDIA_CHUNKS = "media_chunks"
        private const val COLLECTION_FOLLOWS = "follows"
        private const val COLLECTION_FRIEND_REQUESTS = "friend_requests"
        private const val COLLECTION_VIDEO_CALLS = "video_calls"
        private const val COLLECTION_STORE_ORDERS = "store_orders"
        private const val COLLECTION_SUBSCRIPTIONS = "subscriptions"
        private const val COLLECTION_MODERATION_REPORTS = "moderation_reports"
        private const val COLLECTION_ADMINS = "admins"
        private const val COLLECTION_TRANSPORT_ACCOUNTS = "transport_accounts"
        private const val COLLECTION_TRANSPORT_RIDES = "transport_rides"
        private const val COLLECTION_GROUPS = "groups"
        private const val COLLECTION_ACTIVITY_NOTIFICATIONS = "activity_notifications"
        private const val SUBCOLLECTION_GROUP_MESSAGES = "messages"
        private const val SUBCOLLECTION_SAVED_POSTS = "saved_posts"
        private const val SUBCOLLECTION_COMMENTS = "comments"

        @Volatile
        private var INSTANCE: FirestoreService? = null

        fun getInstance(context: Context): FirestoreService {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: FirestoreService(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
