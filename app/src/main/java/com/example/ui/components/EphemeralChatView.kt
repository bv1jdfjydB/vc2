package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.service.FirestoreService
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.*
import com.example.util.ChatLocationPayload
import com.example.util.LocationFailureReason
import com.example.util.LocationFetchException
import com.example.util.PostMediaHelper
import com.example.util.RecordedVoiceClip
import com.example.util.TransportLocationHelper
import com.example.util.TransportLocationPurpose
import com.example.util.VoiceMessagePlayerManager
import com.example.util.VoiceRecorderController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private data class PendingVoiceUpload(
    val messageId: String,
    val clip: RecordedVoiceClip,
    val ttlHours: Int,
    val isBurnOnRead: Boolean,
    val progress: Float = 0f,
    val isUploading: Boolean = true,
    val errorMessage: String? = null
)

private data class FullscreenMediaState(
    val messageId: String,
    val type: String,
    val url: String,
    val isBurnOnRead: Boolean,
    val expiresAt: Long,
    val isEncrypted: Boolean,
    val countdownSeconds: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EphemeralChatView(
    peer: UserProfileEntity,
    messages: List<EphemeralMessageEntity>,
    onSendMessage: (text: String, mediaType: String, ttlHours: Int, isBurnOnRead: Boolean, countdownSeconds: Int) -> Unit,
    onBack: () -> Unit,
    onSelfDestruct: (messageId: String) -> Unit,
    onReadAndBurn: (messageId: String, countdownSeconds: Int) -> Unit,
    onTriggerCleanup: () -> Unit = {},
    currentUserId: String = "",
    onMarkAsRead: (messageId: String) -> Unit = {},
    onSimulatePeerRead: (messageId: String) -> Unit = {},
    onSimulateAllRead: () -> Unit = {},
    isPeerTyping: Boolean = false,
    onTypingChanged: (Boolean) -> Unit = {},
    isOnline: Boolean = true,
    onToggleSaveMessage: (messageId: String, currentSaved: Boolean) -> Unit = { _, _ -> },
    onToggleReaction: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onOpenPeerProfile: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    onSendVoiceMessage: ((audioUrl: String, contentPayload: String, durationMs: Long, waveform: List<Int>, ttlHours: Int, isBurnOnRead: Boolean, countdownSeconds: Int, messageId: String) -> Unit)? = null,
    onQueueOfflineVoice: ((filePath: String, durationMs: Long, waveform: List<Int>, ttlHours: Int, isBurnOnRead: Boolean, countdownSeconds: Int, messageId: String) -> Unit)? = null,
    onQueueOfflineMedia: ((rawUri: String, mediaType: String, ttlHours: Int, isBurnOnRead: Boolean, countdownSeconds: Int, messageId: String) -> Unit)? = null,
    onRequestTransportWithLocation: ((ChatLocationPayload) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnTypingChanged by rememberUpdatedState(onTypingChanged)

    val voiceRecorder = remember(context) { VoiceRecorderController(context) }
    val voicePlayerManager = remember(context) { VoiceMessagePlayerManager(context) }

    val activePlayingVoiceId by voicePlayerManager.activeMessageId.collectAsStateWithLifecycle()
    val isVoicePlaying by voicePlayerManager.isPlaying.collectAsStateWithLifecycle()
    val voicePositionMs by voicePlayerManager.currentPositionMs.collectAsStateWithLifecycle()
    val voiceDurationMs by voicePlayerManager.totalDurationMs.collectAsStateWithLifecycle()
    val voicePlaybackSpeed by voicePlayerManager.playbackSpeed.collectAsStateWithLifecycle()
    val voicePlaybackError by voicePlayerManager.playbackError.collectAsStateWithLifecycle()

    DisposableEffect(peer.id) {
        onDispose {
            currentOnTypingChanged(false)
            voiceRecorder.release()
            voicePlayerManager.release()
        }
    }

    LaunchedEffect(voicePlaybackError) {
        voicePlaybackError?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isVoicePlaying, activePlayingVoiceId) {
        while (isVoicePlaying && activePlayingVoiceId != null) {
            voicePlayerManager.refreshProgress()
            delay(100L)
        }
    }

    var messageText by remember { mutableStateOf("") }
    var selectedTtlHours by remember { mutableIntStateOf(24) }
    var isBurnOnReadEnabled by remember { mutableStateOf(false) }
    var showTtlMenu by remember { mutableStateOf(false) }
    var cleanupNotice by remember { mutableStateOf<String?>(null) }

    // Media & Voice attachments
    var selectedImageUri by remember { mutableStateOf<String?>(null) }
    var selectedVideoUri by remember { mutableStateOf<String?>(null) }
    var isSendingMedia by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var voiceRecordingDurationSeconds by remember { mutableIntStateOf(0) }
    var liveWaveformSamples by remember { mutableStateOf<List<Int>>(emptyList()) }
    var dragCancelOffsetPx by remember { mutableFloatStateOf(0f) }
    var pendingVoiceUpload by remember { mutableStateOf<PendingVoiceUpload?>(null) }
    var fullscreenMediaViewer by remember { mutableStateOf<FullscreenMediaState?>(null) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showShareLocationDialog by remember { mutableStateOf(false) }
    var manualLinkUrl by remember { mutableStateOf("") }
    var manualLinkType by remember { mutableStateOf<String?>(null) }
    var selectedMessageForProperties by remember { mutableStateOf<EphemeralMessageEntity?>(null) }
    var optimisticReactions by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    val handleToggleReaction: (EphemeralMessageEntity, String) -> Unit = { targetMsg, emoji ->
        onToggleReaction(targetMsg.id, emoji)
        val myKey = currentUserId.ifBlank { "me" }
        val persistedMine = targetMsg.parsedReactions()[myKey] ?: targetMsg.parsedReactions()[currentUserId]
        val currentEffectiveMine = if (optimisticReactions.containsKey(targetMsg.id)) {
            optimisticReactions[targetMsg.id]
        } else {
            persistedMine
        }
        val nextMine = if (currentEffectiveMine == emoji) null else emoji
        optimisticReactions = optimisticReactions + (targetMsg.id to nextMine)
    }

    val conversationId = remember(currentUserId, peer.id) {
        listOf(currentUserId.ifBlank { "me" }, peer.id).sorted().joinToString("_")
    }

    fun launchVoiceUpload(pending: PendingVoiceUpload) {
        if (!isOnline && onQueueOfflineVoice != null) {
            onQueueOfflineVoice(
                pending.clip.file.absolutePath,
                pending.clip.durationMs,
                pending.clip.waveform,
                pending.ttlHours,
                pending.isBurnOnRead,
                5,
                pending.messageId
            )
            pendingVoiceUpload = null
            currentOnTypingChanged(false)
            Toast.makeText(
                context,
                "تم حفظ الرسالة الصوتية وسيتم إرسالها تلقائياً عند عودة الإنترنت",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        pendingVoiceUpload = pending.copy(isUploading = true, errorMessage = null, progress = 0f)
        coroutineScope.launch {
            val uploadRes = PostMediaHelper.uploadVoiceMessageWithFallback(
                context = context,
                file = pending.clip.file,
                conversationId = conversationId,
                messageId = pending.messageId,
                durationMs = pending.clip.durationMs,
                firestoreService = FirestoreService.getInstance(context),
                onProgress = { progress ->
                    pendingVoiceUpload = pendingVoiceUpload?.copy(progress = progress)
                }
            )
            uploadRes.onSuccess { payload ->
                if (onSendVoiceMessage != null) {
                    onSendVoiceMessage(
                        payload.audioUrl,
                        payload.contentPayload,
                        pending.clip.durationMs,
                        pending.clip.waveform,
                        pending.ttlHours,
                        pending.isBurnOnRead,
                        5,
                        pending.messageId
                    )
                } else {
                    val secsTotal = (pending.clip.durationMs / 1000L).coerceAtLeast(1L)
                    val label = String.format("%02d:%02d", secsTotal / 60L, secsTotal % 60L)
                    onSendMessage(label, "VOICE", pending.ttlHours, pending.isBurnOnRead, 5)
                }
                pending.clip.file.delete()
                pendingVoiceUpload = null
                currentOnTypingChanged(false)
            }.onFailure { err ->
                pendingVoiceUpload = pending.copy(
                    isUploading = false,
                    progress = 0f,
                    errorMessage = err.localizedMessage ?: "فشل رفع التسجيل الصوتي"
                )
            }
        }
    }

    fun stopAndUploadVoice() {
        val clipRes = voiceRecorder.stopRecording()
        isRecordingVoice = false
        dragCancelOffsetPx = 0f
        liveWaveformSamples = emptyList()
        clipRes.onSuccess { clip ->
            val msgId = UUID.randomUUID().toString()
            launchVoiceUpload(
                PendingVoiceUpload(
                    messageId = msgId,
                    clip = clip,
                    ttlHours = selectedTtlHours,
                    isBurnOnRead = isBurnOnReadEnabled
                )
            )
        }.onFailure { err ->
            Toast.makeText(
                context,
                err.localizedMessage ?: "التسجيل قصير جداً (الحد الأدنى ثانية واحدة)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun beginRealVoiceRecording() {
        val started = voiceRecorder.startRecording(
            onMaxDurationReached = {
                if (isRecordingVoice) {
                    stopAndUploadVoice()
                }
            }
        )
        started.onSuccess {
            voiceRecordingDurationSeconds = 0
            liveWaveformSamples = emptyList()
            dragCancelOffsetPx = 0f
            isRecordingVoice = true
            showEmojiPicker = false
        }.onFailure { err ->
            Toast.makeText(
                context,
                "تعذر بدء التسجيل الصوتي: ${err.localizedMessage ?: "خطأ في الميكروفون"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginRealVoiceRecording()
        } else {
            Toast.makeText(
                context,
                "يرجى السماح بصلاحية الميكروفون لتسجيل الرسائل الصوتية.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestMicAndStartRecording() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginRealVoiceRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri.toString()
            selectedVideoUri = null
            showEmojiPicker = false
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedVideoUri = uri.toString()
            selectedImageUri = null
            showEmojiPicker = false
        }
    }

    // Live MediaRecorder amplitude & duration sampler (80ms ticks, enforces 5min max)
    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            while (isRecordingVoice) {
                val elapsedMs = voiceRecorder.currentElapsedMs()
                voiceRecordingDurationSeconds = (elapsedMs / 1000L).toInt()
                val amp = voiceRecorder.sampleAmplitudePercent()
                liveWaveformSamples = (liveWaveformSamples + amp).takeLast(24)
                if (elapsedMs >= VoiceRecorderController.MAX_DURATION_MS) {
                    stopAndUploadVoice()
                    break
                }
                delay(80L)
            }
        }
    }

    val orderedMessages = remember(messages) {
        messages
            .filter { !it.isSelfDestructed }
            .distinctBy { it.id }
            .sortedBy { it.createdAt }
    }

    var isSearchVisible by remember(peer.id) { mutableStateOf(false) }
    var searchQuery by remember(peer.id) { mutableStateOf("") }
    var activeMatchIdx by remember(peer.id) { mutableIntStateOf(0) }

    val normalizedSearchQuery = remember(searchQuery) { searchQuery.trim() }
    val searchMatchedIndices = remember(orderedMessages, normalizedSearchQuery) {
        if (normalizedSearchQuery.isBlank()) {
            emptyList()
        } else {
            orderedMessages.mapIndexedNotNull { index, msg ->
                val searchable = when (msg.mediaType) {
                    "IMAGE", "VIDEO" -> msg.content.substringAfter("|", "")
                    "VOICE" -> msg.content
                    "LOCATION" -> TransportLocationHelper.parseChatLocationPayload(msg.content)
                        ?.let { "${it.address} ${it.wilaya}" }
                        ?: msg.content
                    else -> msg.content
                }
                if (searchable.contains(normalizedSearchQuery, ignoreCase = true) ||
                    msg.senderName.contains(normalizedSearchQuery, ignoreCase = true)
                ) {
                    index
                } else {
                    null
                }
            }
        }
    }

    val safeActiveMatchIdx = if (searchMatchedIndices.isEmpty()) {
        0
    } else {
        activeMatchIdx.coerceIn(0, searchMatchedIndices.lastIndex)
    }
    val focusedSearchMsgId = searchMatchedIndices.getOrNull(safeActiveMatchIdx)?.let { idx ->
        orderedMessages.getOrNull(idx)?.id
    }

    val chatListState = rememberLazyListState()
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(normalizedSearchQuery) {
        activeMatchIdx = 0
    }

    LaunchedEffect(isSearchVisible, normalizedSearchQuery, safeActiveMatchIdx, searchMatchedIndices) {
        if (isSearchVisible && searchMatchedIndices.isNotEmpty()) {
            val targetIdx = searchMatchedIndices[safeActiveMatchIdx]
            chatListState.animateScrollToItem(targetIdx)
        }
    }

    var hasCompletedInitialScroll by remember(peer.id) { mutableStateOf(false) }
    var previousLastMessageId by remember(peer.id) { mutableStateOf<String?>(null) }
    var previousMessageCount by remember(peer.id) { mutableIntStateOf(0) }

    val isAtBottom by remember {
        derivedStateOf {
            val layoutInfo = chatListState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            if (totalItems == 0) {
                true
            } else {
                val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisibleIndex >= (totalItems - 2).coerceAtLeast(0)
            }
        }
    }

    BackHandler {
        onBack()
    }

    LaunchedEffect(orderedMessages, currentUserId, peer.id) {
        orderedMessages.forEach { msg ->
            val isIncoming = msg.senderId != currentUserId && msg.senderId.isNotBlank()
            if (isIncoming && !msg.isRead && !msg.isBurnOnRead && !msg.isSelfDestructed) {
                onMarkAsRead(msg.id)
            }
        }

        val lastMsg = orderedMessages.lastOrNull()
        val lastId = lastMsg?.id
        val count = orderedMessages.size
        val totalItems = count + if (isPeerTyping) 1 else 0
        if (totalItems > 0) {
            val targetIndex = totalItems - 1
            val lastVisibleIndex = chatListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val wasNearBottom = previousMessageCount == 0 || lastVisibleIndex >= (previousMessageCount - 2).coerceAtLeast(0)
            val sentByMe = lastMsg?.senderId == currentUserId && currentUserId.isNotBlank()

            if (!hasCompletedInitialScroll) {
                chatListState.scrollToItem(targetIndex)
                hasCompletedInitialScroll = true
            } else if (lastId != previousLastMessageId || count > previousMessageCount) {
                if (sentByMe || wasNearBottom) {
                    chatListState.animateScrollToItem(targetIndex)
                }
            }
        }
        previousLastMessageId = lastId
        previousMessageCount = count
    }

    LaunchedEffect(isImeVisible, isPeerTyping) {
        val totalItems = orderedMessages.size + if (isPeerTyping) 1 else 0
        if (totalItems > 0 && (isImeVisible || (isPeerTyping && isAtBottom))) {
            chatListState.animateScrollToItem(totalItems - 1)
        }
    }

    LaunchedEffect(cleanupNotice) {
        if (cleanupNotice != null) {
            delay(3000)
            cleanupNotice = null
        }
    }

    val isDark = LocalIsDarkTheme.current
    val chatBackgroundColor = if (isDark) Color.Black else Color.White

    Scaffold(
        containerColor = chatBackgroundColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(chatBackgroundColor)) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onOpenPeerProfile() }
                            ) {
                                val hasCustomPhoto = !peer.avatarUrl.isNullOrBlank() &&
                                        (peer.avatarUrl.startsWith("http") ||
                                            peer.avatarUrl.startsWith("file") ||
                                            peer.avatarUrl.startsWith("content") ||
                                            peer.avatarUrl.startsWith("data:"))

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (LocalIsDarkTheme.current) Color(0xFF1E1E1E) else MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (hasCustomPhoto) {
                                        AsyncImage(
                                            model = peer.avatarUrl,
                                            contentDescription = peer.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        // Silhouette person icon - exactly like Facebook and Instagram (NO letters)
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                // Online presence badge
                                if (isOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    )
                                }
                            }

                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenPeerProfile() }
                                        .testTag("chat_peer_profile_button")
                                ) {
                                    Text(
                                        text = peer.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (peer.verificationStatus.contains("VERIFIED")) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = "Verified",
                                            tint = AmberGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                if (isPeerTyping) {
                                    Text(
                                        text = strings.typingNow,
                                        fontSize = 11.sp,
                                        color = Color(0xFF10B981),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("chat_header_typing_status")
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isOnline) {
                                            Text(
                                                text = "متصل 🟢",
                                                fontSize = 11.sp,
                                                color = Color(0xFF10B981),
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Text(
                                                text = "غير متصل ⚪",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = EmeraldPrimary.copy(alpha = 0.14f),
                                            border = BorderStroke(0.5.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .clickable { showTtlMenu = true }
                                                .testTag("chat_encryption_ttl_pill")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Lock,
                                                    contentDescription = "تشفير AES-GCM",
                                                    tint = EmeraldPrimary,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                                Text(
                                                    text = "مشفّر • ${selectedTtlHours}س",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    actions = {
                        // In-Chat Keyword Search Toggle
                        IconButton(
                            onClick = {
                                if (isSearchVisible) {
                                    isSearchVisible = false
                                    searchQuery = ""
                                    activeMatchIdx = 0
                                } else {
                                    isSearchVisible = true
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("chat_search_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isSearchVisible) Icons.Default.SearchOff else Icons.Default.Search,
                                contentDescription = "بحث في المحادثة",
                                tint = if (isSearchVisible) Color(0xFF0095F6) else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // 1-to-1 Video Call Shortcut
                        IconButton(
                            onClick = onStartVideoCall,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("chat_video_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "مكالمة فيديو",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Manual Cleanup Trigger
                        IconButton(
                            onClick = {
                                onTriggerCleanup()
                                cleanupNotice = strings.firestoreTtlBadge
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("manual_ttl_cleanup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = strings.cleanExpiredNow,
                                tint = EphemeralTimerColor
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showTtlMenu = true },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Options",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            DropdownMenu(
                                expanded = showTtlMenu,
                                onDismissRequest = { showTtlMenu = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("صلاحية ساعة واحدة (1h TTL)") },
                                    onClick = { selectedTtlHours = 1; showTtlMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("صلاحية 12 ساعة (12h TTL)") },
                                    onClick = { selectedTtlHours = 12; showTtlMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("صلاحية 24 ساعة (قياسي)") },
                                    onClick = { selectedTtlHours = 24; showTtlMenu = false }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                DropdownMenuItem(
                                    text = { Text(strings.cleanExpiredNow) },
                                    onClick = {
                                        onTriggerCleanup()
                                        cleanupNotice = strings.firestoreTtlBadge
                                        showTtlMenu = false
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = chatBackgroundColor
                    )
                )

                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = if (isDark) Color(0xFF141418) else Color(0xFFF6F7F9),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("chat_search_bar"),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isDark) Color(0xFF2B2B33) else Color(0xFFE2E8F0)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .size(18.dp)
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        text = "ابحث بكلمة في الرسائل...",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_search_input")
                            )

                            if (normalizedSearchQuery.isNotBlank()) {
                                val countLabel = if (searchMatchedIndices.isEmpty()) {
                                    "0 نتائج"
                                } else {
                                    "${safeActiveMatchIdx + 1}/${searchMatchedIndices.size}"
                                }
                                Text(
                                    text = countLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (searchMatchedIndices.isEmpty()) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        Color(0xFF0095F6)
                                    },
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .testTag("chat_search_count")
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (searchMatchedIndices.isNotEmpty()) {
                                        activeMatchIdx = if (safeActiveMatchIdx - 1 < 0) {
                                            searchMatchedIndices.lastIndex
                                        } else {
                                            safeActiveMatchIdx - 1
                                        }
                                    }
                                },
                                enabled = searchMatchedIndices.isNotEmpty(),
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("chat_search_prev_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "النتيجة السابقة",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (searchMatchedIndices.isNotEmpty()) {
                                        activeMatchIdx = (safeActiveMatchIdx + 1) % searchMatchedIndices.size
                                    }
                                },
                                enabled = searchMatchedIndices.isNotEmpty(),
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("chat_search_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "النتيجة التالية",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    isSearchVisible = false
                                    searchQuery = ""
                                    activeMatchIdx = 0
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("chat_search_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق البحث",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = if (isDark) Color(0xFF1F1F23) else Color(0xFFEAECEF),
                    thickness = 0.5.dp
                )
            }
        }
    ) { innerPadding ->
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                // Ephemeral & Burn Protocol Banner (only when Burn-On-Read is actively armed)
                if (isBurnOnReadEnabled) {
                    Surface(
                        color = Color(0xFFE11D48).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = Color(0xFFF43F5E),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "وضع الحذف بعد القراءة مفعّل: الرسالة القادمة ستُحذف فور قراءتها.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                // Cleanup feedback toast
                AnimatedVisibility(
                    visible = cleanupNotice != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    cleanupNotice?.let { text ->
                        Surface(
                            color = EmeraldPrimary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                                Text(text, fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Messages List (LazyColumn with stable item keys, contentTypes, and smooth scroll-to-latest)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = chatListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .align(Alignment.TopCenter)
                            .testTag("chat_messages_lazy_column"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (orderedMessages.isEmpty()) {
                            item(key = "chat_empty_state", contentType = "EMPTY_STATE") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = 24.dp)
                                        .testTag("chat_empty_state"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(60.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "ابدأ المحادثة مع ${peer.name}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "أرسل رسالة نصية، صورة، فيديو أو رسالة صوتية",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        textAlign = TextAlign.Center
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = EmeraldPrimary.copy(alpha = 0.1f),
                                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                                        modifier = Modifier.padding(top = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Shield,
                                                contentDescription = null,
                                                tint = EmeraldPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "محمية بتشفير AES-256 • حذف تلقائي بعد $selectedTtlHours ساعة",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                items = orderedMessages,
                                key = { it.id },
                                contentType = { msg ->
                                    when {
                                        msg.isBurnOnRead -> "BURN_ON_READ"
                                        else -> msg.mediaType.ifBlank { "TEXT" }
                                    }
                                }
                            ) { msg ->
                                val persistedMap = remember(msg.reactionsJson) { msg.parsedReactions() }
                                val myKey = currentUserId.ifBlank { "me" }
                                val effectiveReactions = remember(persistedMap, optimisticReactions[msg.id], myKey, currentUserId) {
                                    val merged = persistedMap.toMutableMap()
                                    if (optimisticReactions.containsKey(msg.id)) {
                                        val overrideEmoji = optimisticReactions[msg.id]
                                        if (overrideEmoji.isNullOrBlank()) {
                                            merged.remove(myKey)
                                            if (currentUserId.isNotBlank()) merged.remove(currentUserId)
                                        } else {
                                            merged[myKey] = overrideEmoji
                                        }
                                    }
                                    merged
                                }
                                val myReaction = effectiveReactions[myKey] ?: effectiveReactions[currentUserId]
                                EphemeralMessageBubble(
                                    modifier = Modifier.animateItem(),
                                    message = msg,
                                    isMe = msg.senderId == currentUserId,
                                    highlightQuery = if (isSearchVisible) normalizedSearchQuery else "",
                                    isSearchFocus = isSearchVisible && focusedSearchMsgId == msg.id,
                                    isPlayingVoice = activePlayingVoiceId == msg.id && isVoicePlaying,
                                    isActiveVoiceTrack = activePlayingVoiceId == msg.id,
                                    voicePositionMs = if (activePlayingVoiceId == msg.id) voicePositionMs else 0L,
                                    voiceDurationMs = if (activePlayingVoiceId == msg.id && voiceDurationMs > 0L) voiceDurationMs else msg.durationMs,
                                    voicePlaybackSpeed = voicePlaybackSpeed,
                                    selectedReaction = myReaction,
                                    reactionsMap = effectiveReactions,
                                    onSelectReaction = { emoji -> handleToggleReaction(msg, emoji) },
                                    onTogglePlayVoice = {
                                        val playable = msg.audioUrl.ifBlank {
                                            if (msg.content.startsWith("http") ||
                                                msg.content.startsWith("file") ||
                                                msg.content.startsWith("data:audio") ||
                                                msg.content.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX)
                                            ) {
                                                msg.content
                                            } else {
                                                ""
                                            }
                                        }
                                        voicePlayerManager.togglePlayPause(msg.id, playable, msg.durationMs)
                                    },
                                    onSeekVoice = { posMs ->
                                        voicePlayerManager.seekTo(msg.id, posMs)
                                    },
                                    onCycleVoiceSpeed = {
                                        voicePlayerManager.cycleSpeed()
                                    },
                                    onSelectVoiceSpeed = { speed ->
                                        voicePlayerManager.setSpeed(speed)
                                    },
                                    onOpenMediaViewer = { type, url ->
                                        fullscreenMediaViewer = FullscreenMediaState(
                                            messageId = msg.id,
                                            type = type,
                                            url = url,
                                            isBurnOnRead = msg.isBurnOnRead && msg.senderId != currentUserId,
                                            expiresAt = msg.expiresAt,
                                            isEncrypted = msg.isEncrypted,
                                            countdownSeconds = msg.burnCountdownSeconds.takeIf { it > 0 } ?: 8
                                        )
                                    },
                                    onOpenProperties = {
                                        selectedMessageForProperties = msg
                                    },
                                    onRequestTransportWithLocation = onRequestTransportWithLocation,
                                    onSelfDestruct = { onSelfDestruct(msg.id) },
                                    onReadAndBurn = { countdown -> onReadAndBurn(msg.id, countdown) }
                                )
                            }
                        }

                        if (isPeerTyping) {
                            item(key = "peer_typing_indicator", contentType = "TYPING_INDICATOR") {
                                AnimatedTypingIndicatorBubble(
                                    peer = peer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                        .testTag("peer_typing_bubble")
                                )
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !isAtBottom && orderedMessages.isNotEmpty(),
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 12.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                coroutineScope.launch {
                                    val totalItems = orderedMessages.size + if (isPeerTyping) 1 else 0
                                    if (totalItems > 0) {
                                        chatListState.animateScrollToItem(totalItems - 1)
                                    }
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = CircleShape,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scroll_to_latest_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "الانتقال إلى أحدث رسالة"
                            )
                        }
                    }
                }

                // Attached Image/Video Preview Banner
                AnimatedVisibility(
                    visible = selectedImageUri != null || selectedVideoUri != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = GlassSurfaceVariant,
                        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (selectedImageUri != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        AsyncImage(
                                            model = selectedImageUri,
                                            contentDescription = "صورة مرفقة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Column {
                                        Text("صورة جاهزة للإرسال", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text("اكتب تعليقاً واضغط إرسال", fontSize = 10.sp, color = Color.Gray)
                                    }
                                } else if (selectedVideoUri != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF6366F1).copy(alpha = 0.2f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Videocam, contentDescription = null, tint = IndigoAccent)
                                        }
                                    }
                                    Column {
                                        Text("فيديو جاهز للإرسال", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text("فيديو مرفق للمحادثة", fontSize = 10.sp, color = Color.Gray)
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = isBurnOnReadEnabled,
                                    onClick = { isBurnOnReadEnabled = !isBurnOnReadEnabled },
                                    label = {
                                        Text(
                                            text = if (isBurnOnReadEnabled) "مشاهدة مرة واحدة" else "24س مؤقت",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isBurnOnReadEnabled) Icons.Filled.LocalFireDepartment else Icons.Outlined.Timer,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("attachment_burn_toggle")
                                )

                                IconButton(
                                    onClick = {
                                        selectedImageUri = null
                                        selectedVideoUri = null
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "إلغاء المرفق", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Active Burn on Read Indicator Badge
                AnimatedVisibility(
                    visible = isBurnOnReadEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = Color(0xFFE11D48).copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, Color(0xFFE11D48)),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = Color(0xFFF43F5E),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "وضع القراءة الواحدة والتدمير الفوري مفعل (View-Once)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF43F5E)
                                )
                            }
                            TextButton(
                                onClick = { isBurnOnReadEnabled = false },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("إلغاء", fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                }

                // Pending Voice Message Upload Progress / Retry Banner
                pendingVoiceUpload?.let { upload ->
                    Surface(
                        color = if (upload.errorMessage != null) Color(0xFFEF4444).copy(alpha = 0.14f) else EmeraldPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(
                            1.dp,
                            if (upload.errorMessage != null) Color(0xFFEF4444).copy(alpha = 0.5f) else EmeraldPrimary.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("pending_voice_upload_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = upload.errorMessage
                                        ?: "جاري رفع الرسالة الصوتية... ${(upload.progress * 100).toInt()}%",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (upload.errorMessage != null) Color(0xFFEF4444) else EmeraldPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (upload.errorMessage != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = { launchVoiceUpload(upload) },
                                            modifier = Modifier.testTag("pending_voice_retry_button")
                                        ) {
                                            Text("إعادة المحاولة", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        IconButton(
                                            onClick = {
                                                upload.clip.file.delete()
                                                pendingVoiceUpload = null
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("pending_voice_discard_button")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "حذف التسجيل", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            if (upload.isUploading) {
                                LinearProgressIndicator(
                                    progress = { upload.progress.coerceIn(0.05f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                }

                // Dynamic Input Bar (Instagram DM style neutral pill composer)
                Surface(
                    color = if (isDark) Color(0xFF1A1A1E) else Color(0xFFF3F4F6),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isRecordingVoice -> EmeraldPrimary
                            isBurnOnReadEnabled -> Color(0xFFE11D48)
                            isDark -> Color(0xFF2C2C32)
                            else -> Color(0xFFE2E8F0)
                        }
                    ),
                    shape = RoundedCornerShape(
                        topStart = if (isBurnOnReadEnabled || selectedImageUri != null || selectedVideoUri != null) 0.dp else 26.dp,
                        topEnd = if (isBurnOnReadEnabled || selectedImageUri != null || selectedVideoUri != null) 0.dp else 26.dp,
                        bottomStart = 26.dp,
                        bottomEnd = 26.dp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (isRecordingVoice) {
                        // Real MediaRecorder Active Bar with live maxAmplitude waveform & slide-to-cancel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(isRecordingVoice) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = { dragCancelOffsetPx = 0f },
                                        onDragCancel = { dragCancelOffsetPx = 0f },
                                        onHorizontalDrag = { _, dragAmount ->
                                            dragCancelOffsetPx += dragAmount
                                            if (abs(dragCancelOffsetPx) > 140f && isRecordingVoice) {
                                                voiceRecorder.cancelRecording()
                                                isRecordingVoice = false
                                                liveWaveformSamples = emptyList()
                                                dragCancelOffsetPx = 0f
                                                Toast
                                                    .makeText(context, "تم إلغاء التسجيل الصوتي", Toast.LENGTH_SHORT)
                                                    .show()
                                            }
                                        }
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
                                val recAlpha by infiniteTransition.animateFloat(
                                    initialValue = 0.3f,
                                    targetValue = 1.0f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(500, easing = LinearEasing),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "rec_alpha"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444).copy(alpha = recAlpha))
                                )

                                val mins = voiceRecordingDurationSeconds / 60
                                val secs = voiceRecordingDurationSeconds % 60
                                Text(
                                    text = String.format("%02d:%02d", mins, secs),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = "◀ اسحب للإلغاء",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Live Amplitude Waveform Bars
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .padding(horizontal = 8.dp)
                            ) {
                                val bars = if (liveWaveformSamples.isEmpty()) List(12) { 12 } else liveWaveformSamples.takeLast(14)
                                bars.forEach { pct ->
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight((pct / 100f).coerceIn(0.15f, 1f))
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(EmeraldPrimary)
                                    )
                                }
                            }

                            // Controls: Cancel vs Stop & Upload Vocal
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        voiceRecorder.cancelRecording()
                                        isRecordingVoice = false
                                        liveWaveformSamples = emptyList()
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("cancel_voice_recording_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "إلغاء التسجيل",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldPrimary,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable { stopAndUploadVoice() }
                                        .testTag("send_voice_recording_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "إرسال التسجيل الصوتي",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Standard Composing Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // 1. Attachment Button (+)
                            IconButton(
                                onClick = { showAttachDialog = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "إضافة صورة أو فيديو أو موقع",
                                    tint = if (selectedImageUri != null || selectedVideoUri != null) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // 1b. Quick GPS Location Pin Button
                            IconButton(
                                onClick = { showShareLocationDialog = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("chat_share_location_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = "إرسال موقعي الجغرافي",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // 2. Emoji Button (😃)
                            IconButton(
                                onClick = { showEmojiPicker = !showEmojiPicker },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mood,
                                    contentDescription = "إيموجي",
                                    tint = if (showEmojiPicker) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // 3. Burn-On-Read Button (🔥)
                            FilledIconToggleButton(
                                checked = isBurnOnReadEnabled,
                                onCheckedChange = { isBurnOnReadEnabled = it },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("burn_on_read_toggle_button"),
                                colors = IconButtonDefaults.filledIconToggleButtonColors(
                                    checkedContainerColor = Color(0xFFE11D48),
                                    checkedContentColor = Color.White,
                                    containerColor = Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isBurnOnReadEnabled) Icons.Filled.LocalFireDepartment else Icons.Outlined.LocalFireDepartment,
                                    contentDescription = "Burn On Read",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // 4. Text Input Field
                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { updated ->
                                    messageText = updated
                                    currentOnTypingChanged(updated.isNotBlank())
                                },
                                placeholder = {
                                    Text(
                                        text = when {
                                            selectedImageUri != null -> "تعليق مع الصورة..."
                                            selectedVideoUri != null -> "تعليق مع الفيديو..."
                                            isBurnOnReadEnabled -> "رسالة تحذف فور القراءة..."
                                            else -> "اكتب رسالة..."
                                        },
                                        color = if (isBurnOnReadEnabled) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 13.sp
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_input_field"),
                                shape = RoundedCornerShape(22.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (isBurnOnReadEnabled) Color(0xFFE11D48) else IndigoAccent,
                                    unfocusedBorderColor = if (isBurnOnReadEnabled) Color(0xFFE11D48).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                maxLines = 4
                            )

                            // 5. Send OR Record Vocal Button
                            val hasContentToSend = messageText.isNotBlank() || selectedImageUri != null || selectedVideoUri != null
                            if (hasContentToSend || isSendingMedia) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isBurnOnReadEnabled) Color(0xFFE11D48) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable(enabled = !isSendingMedia) {
                                            val captionText = messageText.trim()
                                            when {
                                                selectedImageUri != null -> {
                                                    val rawImg = selectedImageUri!!
                                                    coroutineScope.launch {
                                                        isSendingMedia = true
                                                        val convId = listOf(currentUserId, peer.id).sorted().joinToString("_")
                                                        val uploadedResult = PostMediaHelper.compressAndUploadChatMedia(
                                                            context = context,
                                                            rawMediaUri = rawImg,
                                                            conversationId = convId,
                                                            isVideoHint = false
                                                        )
                                                        uploadedResult.fold(
                                                            onSuccess = { remoteUrl ->
                                                                val finalContent = if (captionText.isNotBlank()) "$remoteUrl|$captionText" else remoteUrl
                                                                onSendMessage(finalContent, "IMAGE", selectedTtlHours, isBurnOnReadEnabled, 5)
                                                                selectedImageUri = null
                                                                messageText = ""
                                                                currentOnTypingChanged(false)
                                                                showEmojiPicker = false
                                                            },
                                                            onFailure = { err ->
                                                                if (onQueueOfflineMedia != null) {
                                                                    onQueueOfflineMedia(
                                                                        rawImg,
                                                                        "IMAGE",
                                                                        selectedTtlHours,
                                                                        isBurnOnReadEnabled,
                                                                        5,
                                                                        UUID.randomUUID().toString()
                                                                    )
                                                                    selectedImageUri = null
                                                                    messageText = ""
                                                                    currentOnTypingChanged(false)
                                                                    showEmojiPicker = false
                                                                    Toast.makeText(
                                                                        context,
                                                                        "تم حفظ الصورة وسيتم إرسالها عند استقرار الاتصال",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                } else {
                                                                    Toast.makeText(
                                                                        context,
                                                                        err.localizedMessage ?: "تعذر رفع الصورة إلى السحابة",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                }
                                                            }
                                                        )
                                                        isSendingMedia = false
                                                    }
                                                }
                                                selectedVideoUri != null -> {
                                                    val rawVid = selectedVideoUri!!
                                                    coroutineScope.launch {
                                                        isSendingMedia = true
                                                        val convId = listOf(currentUserId, peer.id).sorted().joinToString("_")
                                                        val uploadedResult = PostMediaHelper.compressAndUploadChatMedia(
                                                            context = context,
                                                            rawMediaUri = rawVid,
                                                            conversationId = convId,
                                                            isVideoHint = true
                                                        )
                                                        uploadedResult.fold(
                                                            onSuccess = { uploadedUrl ->
                                                                val finalContent = if (captionText.isNotBlank()) "$uploadedUrl|$captionText" else uploadedUrl
                                                                onSendMessage(finalContent, "VIDEO", selectedTtlHours, isBurnOnReadEnabled, 5)
                                                                selectedVideoUri = null
                                                                messageText = ""
                                                                currentOnTypingChanged(false)
                                                                showEmojiPicker = false
                                                            },
                                                            onFailure = { err ->
                                                                if (onQueueOfflineMedia != null) {
                                                                    onQueueOfflineMedia(
                                                                        rawVid,
                                                                        "VIDEO",
                                                                        selectedTtlHours,
                                                                        isBurnOnReadEnabled,
                                                                        5,
                                                                        UUID.randomUUID().toString()
                                                                    )
                                                                    selectedVideoUri = null
                                                                    messageText = ""
                                                                    currentOnTypingChanged(false)
                                                                    showEmojiPicker = false
                                                                    Toast.makeText(
                                                                        context,
                                                                        "تم حفظ الفيديو وسيتم إرساله عند استقرار الاتصال",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                } else {
                                                                    Toast.makeText(
                                                                        context,
                                                                        err.localizedMessage ?: "تعذر ضغط ورفع الفيديو إلى السحابة",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                }
                                                            }
                                                        )
                                                        isSendingMedia = false
                                                    }
                                                }
                                                else -> {
                                                    onSendMessage(
                                                        captionText,
                                                        if (isBurnOnReadEnabled) "BURN_ON_READ" else "TEXT",
                                                        selectedTtlHours,
                                                        isBurnOnReadEnabled,
                                                        5
                                                    )
                                                    messageText = ""
                                                    currentOnTypingChanged(false)
                                                    showEmojiPicker = false
                                                }
                                            }
                                        }
                                        .testTag("send_ephemeral_message_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isSendingMedia) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "إرسال",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Microphone button for vocal recording
                                Surface(
                                    shape = CircleShape,
                                    color = IndigoAccent.copy(alpha = 0.15f),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable { requestMicAndStartRecording() }
                                        .testTag("start_voice_recording_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Mic,
                                            contentDescription = "تسجيل صوتي (فوكال)",
                                            tint = IndigoAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Categorized Emoji Picker Drawer
                if (showEmojiPicker) {
                    EmojiPickerDrawer(
                        onSelectEmoji = { emoji ->
                            val updated = messageText + emoji
                            messageText = updated
                            currentOnTypingChanged(updated.isNotBlank())
                        },
                        onBackspace = {
                            if (messageText.isNotEmpty()) {
                                val updated = messageText.dropLast(1)
                                messageText = updated
                                currentOnTypingChanged(updated.isNotBlank())
                            }
                        },
                        onClose = { showEmojiPicker = false }
                    )
                }
            }
        }

    // Attachment Options Dialog
    if (showAttachDialog) {
        AlertDialog(
            onDismissRequest = { showAttachDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = EmeraldPrimary)
                    Text("إرفاق وسائط بالمحادثة", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Option 1: Pick Image from gallery
                    FilledTonalButton(
                        onClick = {
                            showAttachDialog = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختيار صورة من المعرض")
                    }

                    // Option 2: Pick Video from gallery
                    FilledTonalButton(
                        onClick = {
                            showAttachDialog = false
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختيار فيديو من المعرض")
                    }

                    // Option 0: Share GPS Location & Maps
                    Button(
                        onClick = {
                            showAttachDialog = false
                            showShareLocationDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("attach_current_location_button")
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إرسال موقعي الحالي (الخرائط)", fontWeight = FontWeight.Bold)
                    }

                    // Option 3: Voice Note / Vocal
                    FilledTonalButton(
                        onClick = {
                            showAttachDialog = false
                            requestMicAndStartRecording()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = IndigoAccent.copy(alpha = 0.18f),
                            contentColor = IndigoAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تسجيل رسالة صوتية (فوكال)")
                    }

                    // Option 4: Quick Demo Presets (for instant testing in emulator)
                    HorizontalDivider(color = GlassBorder, modifier = Modifier.padding(vertical = 2.dp))
                    Text("نماذج جاهزة للاختبار الفوري:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedImageUri = "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=800&q=80"
                                selectedVideoUri = null
                                showAttachDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("صورة منتج", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                selectedVideoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
                                selectedImageUri = null
                                showAttachDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("فيديو تجريبي", fontSize = 11.sp)
                        }
                    }

                    // Option 5: Direct URL
                    OutlinedButton(
                        onClick = {
                            showAttachDialog = false
                            manualLinkType = "IMAGE"
                            manualLinkUrl = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إدخال رابط صورة أو فيديو مباشر", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAttachDialog = false }) { Text("إلغاء") }
            }
        )
    }

    // Manual Link Input Dialog
    if (manualLinkType != null) {
        AlertDialog(
            onDismissRequest = { manualLinkType = null },
            title = { Text("إدخال رابط الوسائط", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أدخل رابط صورة (jpg/png) أو فيديو (mp4):", fontSize = 12.sp, color = Color.Gray)
                    OutlinedTextField(
                        value = manualLinkUrl,
                        onValueChange = { manualLinkUrl = it },
                        placeholder = { Text("https://example.com/media.jpg") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (manualLinkUrl.isNotBlank()) {
                            if (manualLinkUrl.endsWith(".mp4") || manualLinkUrl.contains("video")) {
                                selectedVideoUri = manualLinkUrl.trim()
                            } else {
                                selectedImageUri = manualLinkUrl.trim()
                            }
                            manualLinkType = null
                        }
                    }
                ) { Text("إرفاق") }
            },
            dismissButton = {
                TextButton(onClick = { manualLinkType = null }) { Text("إلغاء") }
            }
        )
    }

    if (showShareLocationDialog) {
        ShareChatLocationDialog(
            initialWilaya = peer.wilaya.ifBlank { "الجزائر (16)" },
            onDismiss = { showShareLocationDialog = false },
            onSendLocation = { lat, lng, address, wilaya, purpose ->
                val payload = TransportLocationHelper.encodeChatLocationPayload(
                    latitude = lat,
                    longitude = lng,
                    address = address,
                    wilaya = wilaya,
                    purpose = purpose
                )
                onSendMessage(payload, "LOCATION", selectedTtlHours, isBurnOnReadEnabled, 5)
                showShareLocationDialog = false
                Toast.makeText(context, "تم إرسال الموقع في الدردشة", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Fullscreen Auto-Expiring Media Viewer Dialog
    fullscreenMediaViewer?.let { mediaState ->
        var viewerBurnRemaining by remember(mediaState.messageId) { mutableIntStateOf(mediaState.countdownSeconds) }
        LaunchedEffect(mediaState.messageId, mediaState.isBurnOnRead) {
            if (mediaState.isBurnOnRead) {
                while (viewerBurnRemaining > 0) {
                    delay(1000L)
                    viewerBurnRemaining--
                }
                onSelfDestruct(mediaState.messageId)
                fullscreenMediaViewer = null
            }
        }

        val closeViewer: () -> Unit = {
            if (mediaState.isBurnOnRead) {
                onSelfDestruct(mediaState.messageId)
            }
            fullscreenMediaViewer = null
        }

        Dialog(onDismissRequest = closeViewer) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0F172A),
                border = BorderStroke(
                    1.dp,
                    if (mediaState.isBurnOnRead) Color(0xFFF43F5E).copy(alpha = 0.6f) else EmeraldPrimary.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .testTag("fullscreen_expiring_media_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (mediaState.type == "IMAGE") Icons.Default.Image else Icons.Default.Videocam,
                                contentDescription = null,
                                tint = if (mediaState.isBurnOnRead) Color(0xFFF43F5E) else EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = if (mediaState.type == "IMAGE") "صورة مشفرة مؤقتة" else "فيديو مشفر مؤقت",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (mediaState.isBurnOnRead) {
                                        "تُحذف نهائياً خلال $viewerBurnRemaining ث"
                                    } else {
                                        val remH = ((mediaState.expiresAt - System.currentTimeMillis()).coerceAtLeast(0L) / 3_600_000L)
                                        "AES-GCM • ينتهي تلقائياً خلال ${remH.coerceAtLeast(1)}س"
                                    },
                                    color = if (mediaState.isBurnOnRead) Color(0xFFFCA5A5) else EmeraldPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(
                            onClick = closeViewer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }

                    if (mediaState.isBurnOnRead) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (viewerBurnRemaining.toFloat() / mediaState.countdownSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                            color = Color(0xFFF43F5E),
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (mediaState.type == "IMAGE") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 380.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            SubcomposeAsyncImage(
                                model = mediaState.url,
                                contentDescription = "Full Image View",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                                loading = {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = Color(0xFF3797F0))
                                    }
                                },
                                error = {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.BrokenImage, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(40.dp))
                                    }
                                }
                            )
                        }
                    } else {
                        var resolvedViewerVideoUri by remember(mediaState.url) { mutableStateOf("") }
                        var isResolvingViewerVideo by remember(mediaState.url) { mutableStateOf(true) }
                        LaunchedEffect(mediaState.url) {
                            isResolvingViewerVideo = true
                            resolvedViewerVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, mediaState.url)
                            isResolvingViewerVideo = false
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0A0A0D)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isResolvingViewerVideo -> {
                                    CircularProgressIndicator(color = Color(0xFF3797F0))
                                }
                                resolvedViewerVideoUri.isBlank() -> {
                                    Text(
                                        text = "تعذر تحميل الفيديو",
                                        color = Color.White.copy(alpha = 0.75f),
                                        fontSize = 13.sp
                                    )
                                }
                                else -> {
                                    Media3VideoPlayer(
                                        videoUri = resolvedViewerVideoUri,
                                        isPlaying = true,
                                        useController = true,
                                        cropToFill = false,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Properties Bottom Sheet (خصائص الرسالة: Remaining Time, Read Receipt, Reactions, Save, Delete)
    selectedMessageForProperties?.let { targetMsg ->
        val latestMsg = orderedMessages.firstOrNull { it.id == targetMsg.id } ?: targetMsg
        val myKey = currentUserId.ifBlank { "me" }
        val latestMyReaction = if (optimisticReactions.containsKey(latestMsg.id)) {
            optimisticReactions[latestMsg.id]
        } else {
            latestMsg.parsedReactions()[myKey] ?: latestMsg.parsedReactions()[currentUserId]
        }
        MessagePropertiesSheet(
            message = latestMsg,
            isMe = latestMsg.senderId == currentUserId,
            currentReaction = latestMyReaction,
            onSelectReaction = { emoji ->
                handleToggleReaction(latestMsg, emoji)
            },
            onSimulatePeerRead = { onSimulatePeerRead(latestMsg.id) },
            onToggleSave = {
                onToggleSaveMessage(latestMsg.id, latestMsg.isSaved)
                selectedMessageForProperties = latestMsg.copy(isSaved = !latestMsg.isSaved)
            },
            onDeleteMessage = {
                onSelfDestruct(latestMsg.id)
                selectedMessageForProperties = null
            },
            onDismiss = { selectedMessageForProperties = null }
        )
    }
}

private fun isOnlyEmojis(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 16) return false
    val nonEmoji = trimmed.filterNot { char ->
        Character.isWhitespace(char) || Character.isSurrogate(char) || char.code > 0x2000
    }
    return nonEmoji.isEmpty()
}

private fun buildHighlightedMessageText(
    text: String,
    query: String,
    isFocused: Boolean
): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val highlightBg = if (isFocused) Color(0xFFFACC15) else Color(0xFFFDE68A)
    return buildAnnotatedString {
        var cursor = 0
        val lowerText = text.lowercase()
        val lowerQuery = query.lowercase()
        while (cursor < text.length) {
            val idx = lowerText.indexOf(lowerQuery, startIndex = cursor)
            if (idx < 0) {
                append(text.substring(cursor))
                break
            }
            if (idx > cursor) {
                append(text.substring(cursor, idx))
            }
            withStyle(
                SpanStyle(
                    background = highlightBg,
                    color = Color(0xFF111827),
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(text.substring(idx, idx + query.length))
            }
            cursor = idx + query.length
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EphemeralMessageBubble(
    message: EphemeralMessageEntity,
    isMe: Boolean,
    highlightQuery: String = "",
    isSearchFocus: Boolean = false,
    isPlayingVoice: Boolean = false,
    isActiveVoiceTrack: Boolean = false,
    voicePositionMs: Long = 0L,
    voiceDurationMs: Long = 0L,
    voicePlaybackSpeed: Float = 1.0f,
    selectedReaction: String? = null,
    reactionsMap: Map<String, String> = emptyMap(),
    onSelectReaction: (String) -> Unit = {},
    onTogglePlayVoice: () -> Unit = {},
    onSeekVoice: (Long) -> Unit = {},
    onCycleVoiceSpeed: () -> Unit = {},
    onSelectVoiceSpeed: (Float) -> Unit = {},
    onOpenMediaViewer: (type: String, url: String) -> Unit = { _, _ -> },
    onOpenProperties: () -> Unit = {},
    onRequestTransportWithLocation: ((ChatLocationPayload) -> Unit)? = null,
    onSelfDestruct: () -> Unit,
    onReadAndBurn: (countdownSeconds: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val density = LocalDensity.current
    var showReactionPopup by remember(message.id) { mutableStateOf(false) }
    var isRevealed by remember(message.id) { mutableStateOf(isMe || message.isRead) }
    var burnCountdown by remember(message.id) { mutableIntStateOf(message.burnCountdownSeconds.takeIf { it > 0 } ?: 5) }

    // Auto-purge 24h expired messages cleanly while active
    LaunchedEffect(message.id, message.expiresAt, message.isSaved) {
        if (!message.isSaved && !message.isBurnOnRead && message.expiresAt > 0L) {
            val remaining = message.expiresAt - System.currentTimeMillis()
            if (remaining <= 0L) {
                onSelfDestruct()
            } else if (remaining <= 60_000L) {
                delay(remaining)
                onSelfDestruct()
            }
        }
    }

    // Start auto-destruction countdown once revealed for Burn-On-Read messages
    LaunchedEffect(message.id, isRevealed) {
        if (message.isBurnOnRead && isRevealed) {
            onReadAndBurn(burnCountdown)
            while (burnCountdown > 0) {
                delay(1000)
                burnCountdown--
            }
            onSelfDestruct()
        }
    }

    val bubbleContainerColor = when {
        message.isBurnOnRead -> Color(0xFFBE123C)
        isMe -> Color(0xFF3797F0)
        isDark -> Color(0xFF262626)
        else -> Color(0xFFEFEFEF)
    }
    val bubbleContentColor = when {
        message.isBurnOnRead || isMe -> Color.White
        isDark -> Color.White
        else -> Color(0xFF111827)
    }
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isMe) 20.dp else 6.dp,
        bottomEnd = if (isMe) 6.dp else 20.dp
    )

    val sentTimeStr = remember(message.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
    }
    val remainingMillis = (message.expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
    val remainingHours = (remainingMillis / 3_600_000L)
    val remainingMins = ((remainingMillis % 3_600_000L) / 60_000L)
    val compactTtlLabel = when {
        message.isBurnOnRead -> "حذف فوري"
        message.isSaved -> "محفوظ"
        remainingHours >= 1L -> "${remainingHours}س"
        else -> "${remainingMins.coerceAtLeast(1L)}د"
    }

    val displayReactions = remember(reactionsMap, selectedReaction) {
        if (reactionsMap.isNotEmpty()) {
            reactionsMap.values.groupingBy { it }.eachCount()
        } else if (!selectedReaction.isNullOrBlank()) {
            mapOf(selectedReaction to 1)
        } else {
            emptyMap()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Box {
            if (showReactionPopup) {
                val popupOffsetY = with(density) { (-62).dp.roundToPx() }
                Popup(
                    alignment = if (isMe) Alignment.TopEnd else Alignment.TopStart,
                    offset = IntOffset(0, popupOffsetY),
                    onDismissRequest = { showReactionPopup = false },
                    properties = PopupProperties(focusable = true)
                ) {
                    MessageReactionPickerPopup(
                        messageId = message.id,
                        selectedEmoji = selectedReaction,
                        onSelectEmoji = { emoji ->
                            onSelectReaction(emoji)
                            showReactionPopup = false
                        },
                        onOpenMoreOptions = {
                            showReactionPopup = false
                            onOpenProperties()
                        }
                    )
                }
            }

            val isSearchMatch = highlightQuery.isNotBlank() &&
                message.content.contains(highlightQuery, ignoreCase = true)
            Surface(
                shape = bubbleShape,
                color = bubbleContainerColor,
                border = when {
                    isSearchFocus -> BorderStroke(2.dp, Color(0xFFFACC15))
                    isSearchMatch -> BorderStroke(1.2.dp, Color(0xFFFACC15).copy(alpha = 0.7f))
                    message.isBurnOnRead -> BorderStroke(1.dp, Color(0xFFF43F5E).copy(alpha = 0.65f))
                    message.isEncrypted -> BorderStroke(
                        0.75.dp,
                        if (isMe) Color.White.copy(alpha = 0.22f) else EmeraldPrimary.copy(alpha = 0.22f)
                    )
                    else -> null
                },
                modifier = Modifier
                    .widthIn(max = 270.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = { onOpenProperties() },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showReactionPopup = true
                        }
                    )
                    .testTag("message_bubble_${message.id}")
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = if (message.mediaType == "IMAGE" || message.mediaType == "VIDEO") 6.dp else 13.dp,
                        vertical = if (message.mediaType == "IMAGE" || message.mediaType == "VIDEO") 6.dp else 8.dp
                    )
                ) {
                    if (message.isBurnOnRead) {
                        Row(
                            modifier = Modifier.padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = Color(0xFFFECDD3),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isRevealed) "حذف ذاتي: $burnCountdown ث" else "رسالة سرية (View-Once)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFECDD3)
                            )
                        }
                    }

                    if (message.isBurnOnRead && !isRevealed && !isMe) {
                        val isHiddenMedia = message.mediaType == "IMAGE" || message.mediaType == "VIDEO"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = when (message.mediaType) {
                                        "IMAGE" -> Icons.Default.Photo
                                        "VIDEO" -> Icons.Default.Videocam
                                        else -> Icons.Outlined.VisibilityOff
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = when (message.mediaType) {
                                        "IMAGE" -> "صورة مشفرة مؤقتة\nتُحذف تلقائياً بعد الفتح"
                                        "VIDEO" -> "فيديو مشفر مؤقت\nيُحذف تلقائياً بعد المشاهدة"
                                        else -> "رسالة سرية محميّة\nاضغط للكشف والقراءة"
                                    },
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    color = Color.White
                                )
                                Button(
                                    onClick = {
                                        isRevealed = true
                                        if (isHiddenMedia) {
                                            val rawUrl = message.content.split("|").firstOrNull().orEmpty()
                                            if (rawUrl.isNotBlank()) {
                                                onOpenMediaViewer(message.mediaType, rawUrl)
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFFBE123C)
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("reveal_burn_message_button")
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHiddenMedia) "فتح الوسائط" else "كشف الرسالة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        when (message.mediaType) {
                            "IMAGE" -> {
                                val parts = message.content.split("|")
                                val imageUrl = parts.firstOrNull().orEmpty()
                                val caption = if (parts.size > 1) parts[1] else null

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .widthIn(min = 180.dp, max = 250.dp)
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .combinedClickable(
                                                onClick = { onOpenMediaViewer("IMAGE", imageUrl) },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    showReactionPopup = true
                                                }
                                            )
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = imageUrl,
                                            contentDescription = "صورة مرفقة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                                }
                                            },
                                            error = {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Image, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(28.dp))
                                                }
                                            }
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.62f),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .testTag("expiring_media_badge_${message.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (message.isBurnOnRead) Icons.Filled.LocalFireDepartment else Icons.Outlined.Timer,
                                                    contentDescription = null,
                                                    tint = if (message.isBurnOnRead) Color(0xFFFCA5A5) else Color(0xFF34D399),
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = compactTtlLabel,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                    if (!caption.isNullOrBlank()) {
                                        Text(
                                            text = buildHighlightedMessageText(caption, highlightQuery, isSearchFocus),
                                            fontSize = 13.5.sp,
                                            color = bubbleContentColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            "VIDEO" -> {
                                val context = LocalContext.current
                                val parts = message.content.split("|")
                                val videoUrl = parts.firstOrNull().orEmpty()
                                val caption = if (parts.size > 1) parts[1] else null
                                var videoThumb by remember(videoUrl) { mutableStateOf("") }

                                LaunchedEffect(videoUrl) {
                                    if (videoUrl.isNotBlank()) {
                                        if (videoUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                                            PostMediaHelper.resolvePlayableVideoUri(context, videoUrl)
                                        }
                                        videoThumb = PostMediaHelper.extractVideoThumbnailDataUri(context, videoUrl)
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .widthIn(min = 180.dp, max = 250.dp)
                                            .height(155.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isDark) Color(0xFF18181B) else Color(0xFFD1D5DB))
                                            .combinedClickable(
                                                onClick = { onOpenMediaViewer("VIDEO", videoUrl) },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    showReactionPopup = true
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (videoThumb.isNotBlank()) {
                                            SubcomposeAsyncImage(
                                                model = videoThumb,
                                                contentDescription = "معاينة الفيديو",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.6f),
                                            modifier = Modifier.size(46.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = "تشغيل الفيديو",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.62f),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .testTag("expiring_media_badge_${message.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (message.isBurnOnRead) Icons.Filled.LocalFireDepartment else Icons.Outlined.Timer,
                                                    contentDescription = null,
                                                    tint = if (message.isBurnOnRead) Color(0xFFFCA5A5) else Color(0xFF34D399),
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = compactTtlLabel,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                    if (!caption.isNullOrBlank()) {
                                        Text(
                                            text = buildHighlightedMessageText(caption, highlightQuery, isSearchFocus),
                                            fontSize = 13.5.sp,
                                            color = bubbleContentColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            "VOICE" -> {
                                val waveformBars = remember(message.waveform) {
                                    message.parsedWaveform().ifEmpty {
                                        List(24) { i -> 25 + ((i * 19) % 55) }
                                    }
                                }
                                val totalMs = voiceDurationMs.coerceAtLeast(1000L)
                                val currentMs = if (isActiveVoiceTrack) voicePositionMs.coerceIn(0L, totalMs) else 0L
                                val progressFraction = (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .widthIn(min = 205.dp, max = 260.dp)
                                        .padding(vertical = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isMe) Color.White.copy(alpha = 0.22f) else Color(0xFF3797F0),
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clickable { onTogglePlayVoice() }
                                                .testTag("voice_play_pause_button_${message.id}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = if (isPlayingVoice) "إيقاف مؤقت" else "تشغيل الصوت",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(22.dp)
                                            ) {
                                                waveformBars.take(24).forEachIndexed { idx, pct ->
                                                    val barFraction = idx.toFloat() / waveformBars.take(24).size.coerceAtLeast(1)
                                                    val isPlayedBar = isActiveVoiceTrack && barFraction <= progressFraction
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight((pct / 100f).coerceIn(0.18f, 1f))
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(
                                                                if (isPlayedBar) bubbleContentColor
                                                                else bubbleContentColor.copy(alpha = 0.42f)
                                                            )
                                                    )
                                                }
                                            }

                                            Slider(
                                                value = currentMs.toFloat(),
                                                onValueChange = { nextPos -> onSeekVoice(nextPos.toLong()) },
                                                valueRange = 0f..totalMs.toFloat(),
                                                enabled = isActiveVoiceTrack,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = bubbleContentColor,
                                                    activeTrackColor = bubbleContentColor,
                                                    inactiveTrackColor = bubbleContentColor.copy(alpha = 0.25f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(20.dp)
                                                    .testTag("voice_seek_slider_${message.id}")
                                            )
                                        }

                                        val speedLabel = VoiceMessagePlayerManager.formatSpeedLabel(voicePlaybackSpeed)
                                        val isBoostedSpeed = voicePlaybackSpeed > 1.05f
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isBoostedSpeed) {
                                                if (isMe) Color.White else Color(0xFF3797F0)
                                            } else {
                                                bubbleContentColor.copy(alpha = 0.16f)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (isBoostedSpeed) bubbleContentColor.copy(alpha = 0.5f)
                                                else bubbleContentColor.copy(alpha = 0.24f)
                                            ),
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 40.dp, minHeight = 28.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { onCycleVoiceSpeed() }
                                                .testTag("voice_speed_button_${message.id}")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = speedLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = when {
                                                        isBoostedSpeed && isMe -> Color(0xFF1D4ED8)
                                                        isBoostedSpeed -> Color.White
                                                        else -> bubbleContentColor
                                                    },
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val totalSecs = (totalMs / 1000L).coerceAtLeast(1L)
                                        val posSecs = (currentMs / 1000L)
                                        val timeLabel = if (isActiveVoiceTrack) {
                                            String.format("%02d:%02d / %02d:%02d", posSecs / 60, posSecs % 60, totalSecs / 60, totalSecs % 60)
                                        } else {
                                            message.content.ifBlank { String.format("%02d:%02d", totalSecs / 60, totalSecs % 60) }
                                        }
                                        Text(
                                            text = timeLabel,
                                            fontSize = 10.5.sp,
                                            color = bubbleContentColor.copy(alpha = 0.84f),
                                            fontWeight = FontWeight.Medium
                                        )

                                        if (isActiveVoiceTrack) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.testTag("voice_speed_chips_${message.id}")
                                            ) {
                                                VoiceMessagePlayerManager.SPEED_STEPS.forEach { step ->
                                                    val stepLabel = VoiceMessagePlayerManager.formatSpeedLabel(step)
                                                    val isSelectedStep = kotlin.math.abs(voicePlaybackSpeed - step) < 0.05f
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = if (isSelectedStep) {
                                                            if (isMe) Color.White else Color(0xFF3797F0)
                                                        } else {
                                                            bubbleContentColor.copy(alpha = 0.12f)
                                                        },
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .clickable { onSelectVoiceSpeed(step) }
                                                            .testTag("voice_speed_chip_${message.id}_${stepLabel.replace('.', '_')}")
                                                    ) {
                                                        Text(
                                                            text = stepLabel,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = if (isSelectedStep) FontWeight.Black else FontWeight.SemiBold,
                                                            color = when {
                                                                isSelectedStep && isMe -> Color(0xFF1D4ED8)
                                                                isSelectedStep -> Color.White
                                                                else -> bubbleContentColor.copy(alpha = 0.85f)
                                                            },
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            "LOCATION" -> {
                                val clipboardManager = LocalClipboardManager.current
                                val parsedLoc = remember(message.content) {
                                    TransportLocationHelper.parseChatLocationPayload(message.content)
                                }
                                val locAddress = parsedLoc?.address?.ifBlank { "موقع مشترك على الخريطة" }
                                    ?: "موقع مشترك على الخريطة"
                                val locWilaya = parsedLoc?.wilaya.orEmpty()
                                val locPurpose = parsedLoc?.resolvedPurpose ?: TransportLocationPurpose.GENERAL
                                val coordsLabel = if (parsedLoc != null) {
                                    String.format(Locale.US, "%.4f, %.4f", parsedLoc.latitude, parsedLoc.longitude)
                                } else {
                                    ""
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .widthIn(min = 225.dp, max = 285.dp)
                                        .testTag("chat_location_card_${message.id}")
                                ) {
                                    if (locPurpose != TransportLocationPurpose.GENERAL) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isMe) Color.White.copy(alpha = 0.22f) else IndigoAccent.copy(alpha = 0.14f),
                                            modifier = Modifier.testTag("chat_location_purpose_badge_${message.id}")
                                        ) {
                                            Text(
                                                text = locPurpose.badgeLabelAr,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isMe) Color.White else IndigoAccent,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isMe) {
                                            Color.White.copy(alpha = 0.16f)
                                        } else {
                                            EmeraldPrimary.copy(alpha = 0.12f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isMe) Color.White.copy(alpha = 0.28f) else EmeraldPrimary.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isMe) Color.White else EmeraldPrimary,
                                                modifier = Modifier.size(38.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.LocationOn,
                                                        contentDescription = "موقع جغرافي",
                                                        tint = if (isMe) Color(0xFF1D4ED8) else Color.White,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = locAddress,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = bubbleContentColor,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val subText = listOfNotNull(
                                                    locWilaya.takeIf { it.isNotBlank() },
                                                    coordsLabel.takeIf { it.isNotBlank() }
                                                ).joinToString(" • ")
                                                if (subText.isNotBlank()) {
                                                    Text(
                                                        text = subText,
                                                        fontSize = 10.5.sp,
                                                        color = bubbleContentColor.copy(alpha = 0.78f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val opened = TransportLocationHelper.openLocationInMaps(
                                                context = context,
                                                latitude = parsedLoc?.latitude,
                                                longitude = parsedLoc?.longitude,
                                                addressQuery = locAddress
                                            )
                                            if (!opened) {
                                                Toast.makeText(
                                                    context,
                                                    "تعذر فتح تطبيق الخرائط على هذا الجهاز",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isMe) Color.White else EmeraldPrimary,
                                            contentColor = if (isMe) Color(0xFF1D4ED8) else Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("chat_open_location_maps_${message.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Map,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "فتح في الخرائط",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val opened = TransportLocationHelper.openNavigationToLocation(
                                                    context = context,
                                                    latitude = parsedLoc?.latitude,
                                                    longitude = parsedLoc?.longitude,
                                                    addressQuery = locAddress
                                                )
                                                if (!opened) {
                                                    Toast.makeText(
                                                        context,
                                                        "تعذر تشغيل التوجيه على هذا الجهاز",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (isMe) Color.White else EmeraldPrimary
                                            ),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isMe) Color.White.copy(alpha = 0.45f) else EmeraldPrimary.copy(alpha = 0.45f)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("chat_nav_location_${message.id}")
                                        ) {
                                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("توجيه GPS", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }

                                        if (coordsLabel.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val mapsLink = if (parsedLoc != null) {
                                                        "https://maps.google.com/?q=${parsedLoc.latitude},${parsedLoc.longitude}"
                                                    } else coordsLabel
                                                    clipboardManager.setText(AnnotatedString(mapsLink))
                                                    Toast.makeText(context, "تم نسخ رابط الموقع", Toast.LENGTH_SHORT).show()
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = bubbleContentColor
                                                ),
                                                border = BorderStroke(
                                                    1.dp,
                                                    bubbleContentColor.copy(alpha = 0.35f)
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .weight(0.9f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("chat_copy_location_${message.id}")
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("نسخ", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }

                                    if (onRequestTransportWithLocation != null && parsedLoc != null) {
                                        OutlinedButton(
                                            onClick = { onRequestTransportWithLocation(parsedLoc) },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isMe) Color.White.copy(alpha = 0.14f) else IndigoAccent.copy(alpha = 0.1f),
                                                contentColor = if (isMe) Color.White else IndigoAccent
                                            ),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isMe) Color.White.copy(alpha = 0.45f) else IndigoAccent.copy(alpha = 0.4f)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("chat_request_ride_from_location_${message.id}")
                                        ) {
                                            Icon(Icons.Default.LocalTaxi, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("طلب نقل لهذا الموقع", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            else -> {
                                val isPureEmoji = remember(message.content) { isOnlyEmojis(message.content) }
                                if (isPureEmoji) {
                                    Text(
                                        text = buildHighlightedMessageText(message.content, highlightQuery, isSearchFocus),
                                        fontSize = 30.sp,
                                        lineHeight = 36.sp
                                    )
                                } else {
                                    Text(
                                        text = buildHighlightedMessageText(message.content, highlightQuery, isSearchFocus),
                                        fontSize = 14.5.sp,
                                        lineHeight = 20.sp,
                                        color = bubbleContentColor
                                    )
                                }
                            }
                        }
                    }

                    if (message.isSaved && !message.isBurnOnRead) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .padding(horizontal = if (message.mediaType == "IMAGE" || message.mediaType == "VIDEO") 6.dp else 0.dp)
                                .testTag("saved_message_badge_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = "رسالة محفوظة",
                                tint = bubbleContentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "محفوظة",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = bubbleContentColor.copy(alpha = 0.85f)
                            )
                        }
                    }

                    // Compact E2EE Lock + Ephemeral TTL + Read Status Footer
                    Row(
                        modifier = Modifier
                            .padding(
                                top = 4.dp,
                                start = if (message.mediaType == "IMAGE" || message.mediaType == "VIDEO") 6.dp else 0.dp,
                                end = if (message.mediaType == "IMAGE" || message.mediaType == "VIDEO") 6.dp else 0.dp
                            )
                            .testTag("bubble_meta_${message.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (message.isEncrypted) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "رسالة مشفرة",
                                tint = bubbleContentColor.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .size(10.dp)
                                    .testTag("bubble_encrypted_icon_${message.id}")
                            )
                        }
                        Text(
                            text = "$sentTimeStr • $compactTtlLabel",
                            fontSize = 9.5.sp,
                            color = bubbleContentColor.copy(alpha = 0.68f),
                            fontWeight = FontWeight.Medium
                        )
                        if (isMe) {
                            Icon(
                                imageVector = if (message.isRead) Icons.Default.DoneAll else Icons.Default.Done,
                                contentDescription = if (message.isRead) "تمت القراءة" else "تم الإرسال",
                                tint = if (message.isRead) Color(0xFFA7F3D0) else bubbleContentColor.copy(alpha = 0.68f),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    // Keep compact burn countdown bar ONLY when Burn-On-Read is actively burning
                    if (message.isBurnOnRead && isRevealed) {
                        val burnProgress = (burnCountdown / (message.burnCountdownSeconds.takeIf { it > 0 } ?: 5).toFloat()).coerceIn(0f, 1f)
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { burnProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            }

            // Persisted Emoji Reaction Pill Badge at bubble corner
            if (displayReactions.isNotEmpty()) {
                val reactionSummary = displayReactions.entries.joinToString(" ") { (emoji, count) ->
                    if (count > 1) "$emoji $count" else emoji
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDark) Color(0xFF27272A) else Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(if (isMe) Alignment.BottomStart else Alignment.BottomEnd)
                        .offset(x = if (isMe) (-6).dp else 6.dp, y = 10.dp)
                        .clickable { showReactionPopup = true }
                        .testTag("message_reaction_badge_${message.id}")
                ) {
                    Text(
                        text = reactionSummary,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Inline Quick Emoji Reaction Bar for Voice Notes in Chat
        if (message.mediaType == "VOICE" && (!message.isBurnOnRead || isRevealed || isMe)) {
            val inlineEmojis = remember { listOf("❤️", "👍", "😂", "🔥", "😮", "😢") }
            val topGap = if (displayReactions.isNotEmpty()) 14.dp else 5.dp
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isDark) Color(0xFF1F1F24) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier
                    .padding(top = topGap)
                    .testTag("voice_inline_reactions_${message.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    inlineEmojis.forEach { emoji ->
                        val isSelected = selectedReaction == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent,
                            border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onSelectReaction(emoji) }
                                .testTag("voice_inline_reaction_${message.id}_$emoji")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 15.sp)
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { showReactionPopup = true }
                            .testTag("voice_inline_more_${message.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "المزيد من التفاعلات",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageReactionPickerPopup(
    messageId: String,
    selectedEmoji: String?,
    onSelectEmoji: (String) -> Unit,
    onOpenMoreOptions: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val quickEmojis = remember { listOf("❤️", "😂", "😮", "😢", "🙏", "👍") }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (isDark) Color(0xFF1F1F23) else Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(horizontal = 6.dp)
            .testTag("reaction_popup_$messageId")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            quickEmojis.forEach { emoji ->
                val isSelected = selectedEmoji == emoji
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) Color(0xFF3797F0).copy(alpha = 0.22f) else Color.Transparent,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onSelectEmoji(emoji) }
                        .testTag("reaction_popup_emoji_${messageId}_$emoji")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = emoji, fontSize = 21.sp)
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onOpenMoreOptions() }
                    .testTag("reaction_popup_more_$messageId")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "خصائص الرسالة",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagePropertiesSheet(
    message: EphemeralMessageEntity,
    isMe: Boolean,
    currentReaction: String?,
    onSelectReaction: (String) -> Unit,
    onSimulatePeerRead: () -> Unit,
    onToggleSave: () -> Unit = {},
    onDeleteMessage: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { SimpleDateFormat("HH:mm • yyyy/MM/dd", Locale.getDefault()) }
    val sentTimeFormatted = remember(message.createdAt) { timeFormatter.format(Date(message.createdAt)) }
    val expiryTimeFormatted = remember(message.expiresAt) { timeFormatter.format(Date(message.expiresAt)) }

    val remainingMillis = (message.expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
    val remHours = remainingMillis / (3600 * 1000L)
    val remMins = (remainingMillis % (3600 * 1000L)) / (60 * 1000L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("message_properties_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = Color(0xFF3797F0),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "خصائص الرسالة",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            // Quick Emoji Reactions Row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("❤️", "👍", "😂", "🔥", "👏").forEach { emoji ->
                        val isSelected = currentReaction == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) Color(0xFF3797F0).copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .size(44.dp)
                                .clickable {
                                    onSelectReaction(emoji)
                                    onDismiss()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
            }

            // Message Timing & Read Status Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "وقت الإرسال",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = sentTimeFormatted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حالة القراءة",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        VisualReadReceiptIndicator(
                            isRead = message.isRead,
                            readAt = message.readAt,
                            createdAt = message.createdAt,
                            isMe = isMe,
                            isBurnOnRead = message.isBurnOnRead,
                            isSelfDestructed = message.isSelfDestructed,
                            compact = false,
                            onSimulateRead = if (isMe && !message.isRead) onSimulatePeerRead else null
                        )
                    }
                }
            }

            // Ephemeral Expiry Remaining Hours Section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الوقت المتبقي للرسالة",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (message.isSaved && !message.isBurnOnRead) {
                                "محفوظة في المحادثة — لن تُحذف تلقائياً"
                            } else if (remHours > 0) {
                                "متبقي ${remHours} ساعة و ${remMins} دقيقة"
                            } else {
                                "متبقي ${remMins} دقيقة"
                            },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (message.isSaved && !message.isBurnOnRead) Color(0xFF10B981) else Color(0xFF3797F0)
                        )
                    }

                    if (!message.isSaved || message.isBurnOnRead) {
                        Text(
                            text = "تاريخ الحذف التلقائي: $expiryTimeFormatted",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        EphemeralExpiryProgressIndicator(
                            createdAt = message.createdAt,
                            expiresAt = message.expiresAt,
                            compact = false,
                            onSelfDestruct = onDeleteMessage
                        )
                    }
                }
            }

            if (!message.isBurnOnRead) {
                OutlinedButton(
                    onClick = onToggleSave,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (message.isSaved) Color(0xFF10B981).copy(alpha = 0.12f) else Color.Transparent,
                        contentColor = if (message.isSaved) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (message.isSaved) Color(0xFF10B981).copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_message_btn_${message.id}")
                ) {
                    Icon(
                        imageVector = if (message.isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (message.isSaved) "إلغاء حفظ الرسالة (محفوظة)" else "حفظ الرسالة (تبقى بعد 24 ساعة)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            // Instant Delete Action
            Button(
                onClick = onDeleteMessage,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFEF4444).copy(alpha = 0.14f),
                    contentColor = Color(0xFFEF4444)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("delete_message_btn_${message.id}")
            ) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("حذف الرسالة نهائياً الآن", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun AnimatedTypingIndicatorBubble(
    peer: UserProfileEntity,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val infiniteTransition = rememberInfiniteTransition(label = "peer_typing_dots")
    val dotOffsets = listOf(0, 140, 280).map { delayMs ->
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = -4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, delayMillis = delayMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "typing_dot_offset_$delayMs"
        )
    }
    val dotAlphas = listOf(0, 140, 280).map { delayMs ->
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, delayMillis = delayMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "typing_dot_alpha_$delayMs"
        )
    }

    val hasCustomPhoto = peer.avatarUrl.isNotBlank() &&
        (peer.avatarUrl.startsWith("http") ||
            peer.avatarUrl.startsWith("file") ||
            peer.avatarUrl.startsWith("content") ||
            peer.avatarUrl.startsWith("data:"))

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCustomPhoto) {
                AsyncImage(
                    model = peer.avatarUrl,
                    contentDescription = "${peer.name} يكتب الآن",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "${peer.name} يكتب الآن",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp),
            color = if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { index ->
                    val yOffset = dotOffsets[index].value
                    val alpha = dotAlphas[index].value
                    Box(
                        modifier = Modifier
                            .offset(y = yOffset.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareChatLocationDialog(
    initialWilaya: String,
    onDismiss: () -> Unit,
    onSendLocation: (latitude: Double, longitude: Double, address: String, wilaya: String, purpose: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasLocationPermission by remember {
        mutableStateOf(TransportLocationHelper.hasLocationPermission(context))
    }
    var selectedWilaya by remember(initialWilaya) {
        mutableStateOf(
            initialWilaya.takeIf { it.isNotBlank() } ?: transportWilayas.first()
        )
    }
    var selectedPurpose by remember { mutableStateOf(TransportLocationPurpose.PICKUP) }
    val initialFallbackCoords = remember(selectedWilaya) {
        TransportLocationHelper.getWilayaCenterCoordinates(selectedWilaya) ?: (36.7538 to 3.0588)
    }
    var resolvedLatitude by remember { mutableStateOf<Double?>(null) }
    var resolvedLongitude by remember { mutableStateOf<Double?>(null) }
    var addressNote by remember { mutableStateOf("") }
    var isFetchingGps by remember { mutableStateOf(false) }
    var failureReason by remember { mutableStateOf<LocationFailureReason?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val quickPlaces = remember(selectedWilaya) {
        TransportLocationHelper.getTransportQuickPlaces(selectedWilaya)
    }
    val parsedPastedCoords = remember(addressNote) {
        TransportLocationHelper.parseCoordinatesOrMapsUrl(addressNote)
    }

    fun triggerGpsFetch() {
        if (!TransportLocationHelper.hasLocationPermission(context)) {
            hasLocationPermission = false
            failureReason = LocationFailureReason.PERMISSION_DENIED
            statusMessage = "يرجى السماح بصلاحية الموقع لتحديد إحداثيات GPS الدقيقة."
            return
        }
        hasLocationPermission = true
        scope.launch {
            isFetchingGps = true
            failureReason = null
            statusMessage = "جاري التقاط إحداثيات GPS بدقة..."
            val result = TransportLocationHelper.fetchCurrentLocation(context)
            isFetchingGps = false
            result.onSuccess { resolved ->
                resolvedLatitude = resolved.latitude
                resolvedLongitude = resolved.longitude
                if (!resolved.matchedWilaya.isNullOrBlank()) {
                    selectedWilaya = resolved.matchedWilaya
                }
                if (addressNote.isBlank() || addressNote.startsWith("GPS:")) {
                    addressNote = resolved.formattedAddress
                }
                failureReason = null
                statusMessage = String.format(
                    Locale.US,
                    "تم تحديد موقعك بدقة (%.4f, %.4f)",
                    resolved.latitude,
                    resolved.longitude
                )
            }.onFailure { err ->
                val fetchErr = err as? LocationFetchException
                failureReason = fetchErr?.reason ?: LocationFailureReason.UNAVAILABLE
                statusMessage = err.message ?: "تعذر التقاط إشارة GPS حالياً."
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            TransportLocationHelper.hasLocationPermission(context)
        hasLocationPermission = granted
        if (granted) {
            triggerGpsFetch()
        } else {
            failureReason = LocationFailureReason.PERMISSION_DENIED
            statusMessage = "لم يتم منح صلاحية الموقع. يمكنك اختيار الولاية أو نقطة نقل يدوياً."
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            triggerGpsFetch()
        } else {
            statusMessage = "اضغط على تحديد موقعي عبر GPS أو اختر الولاية لإرسال موقع النقل على الخريطة."
        }
    }

    val effectiveCoords = remember(resolvedLatitude, resolvedLongitude, selectedWilaya) {
        val lat = resolvedLatitude
        val lng = resolvedLongitude
        if (lat != null && lng != null) {
            lat to lng
        } else {
            TransportLocationHelper.getWilayaCenterCoordinates(selectedWilaya) ?: initialFallbackCoords
        }
    }
    val usingExactGps = resolvedLatitude != null && resolvedLongitude != null
    val effectiveAddress = addressNote.trim().ifBlank {
        if (usingExactGps) {
            "${selectedPurpose.shortChipAr} • $selectedWilaya"
        } else {
            "مركز $selectedWilaya"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .testTag("chat_share_location_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = "مشاركة الموقع للنقل",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "إرسال موقع النقل عبر الخرائط",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (usingExactGps) "إحداثيات GPS نشطة • ${selectedPurpose.shortChipAr}" else "تحديد عبر GPS أو نقطة نقل",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_share_location_dialog")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }

                // Transport Purpose Selector
                Text(
                    text = "نوع الموقع المرسل:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(TransportLocationPurpose.entries, key = { it.id }) { purpose ->
                        val isChosen = selectedPurpose == purpose
                        FilterChip(
                            selected = isChosen,
                            onClick = { selectedPurpose = purpose },
                            label = {
                                Text(
                                    text = purpose.shortChipAr,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("chat_location_purpose_${purpose.id}")
                        )
                    }
                }

                // GPS Status & Actions Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (failureReason == LocationFailureReason.LOCATION_DISABLED) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else if (usingExactGps) {
                        EmeraldPrimary.copy(alpha = 0.10f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (failureReason == LocationFailureReason.LOCATION_DISABLED) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                        } else if (usingExactGps) {
                            EmeraldPrimary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isFetchingGps) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = EmeraldPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = if (usingExactGps) Icons.Default.MyLocation else Icons.Default.GpsNotFixed,
                                    contentDescription = null,
                                    tint = if (usingExactGps) EmeraldPrimary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = statusMessage ?: "جاري فحص حالة الموقع...",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasLocationPermission) {
                                Button(
                                    onClick = {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("grant_chat_location_permission_button")
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تحديد موقعي GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { triggerGpsFetch() },
                                    enabled = !isFetchingGps,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("refresh_location_gps_button")
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isFetchingGps) "جاري الالتقاط..." else "تحديث GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (failureReason == LocationFailureReason.LOCATION_DISABLED) {
                                Button(
                                    onClick = {
                                        TransportLocationHelper.openLocationSettings(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_open_location_settings_button")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تفعيل GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Manual Wilaya Selection
                Text(
                    text = "الولاية المرتبطة بالموقع:",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(transportWilayas, key = { it }) { wilaya ->
                        val isSelected = selectedWilaya == wilaya
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedWilaya = wilaya
                                if (!usingExactGps) {
                                    TransportLocationHelper.getWilayaCenterCoordinates(wilaya)?.let { (lat, lng) ->
                                        statusMessage = String.format(
                                            Locale.US,
                                            "تم ربط الموقع بمركز %s (%.4f, %.4f)",
                                            wilaya,
                                            lat,
                                            lng
                                        )
                                    }
                                }
                            },
                            label = {
                                Text(
                                    text = wilaya,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("chat_location_wilaya_chip_$wilaya")
                        )
                    }
                }

                // Quick Transport Hub Presets for Wilaya
                Text(
                    text = "معالم نقل سريعة:",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(quickPlaces, key = { idx, place -> "chat_qp_${idx}_${place.label}" }) { idx, place ->
                        AssistChip(
                            onClick = {
                                addressNote = place.label
                                resolvedLatitude = place.latitude
                                resolvedLongitude = place.longitude
                                statusMessage = String.format(
                                    Locale.US,
                                    "تم اختيار %s (%.4f, %.4f)",
                                    place.label,
                                    place.latitude,
                                    place.longitude
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.DirectionsBus, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldPrimary)
                            },
                            label = {
                                Text(place.label.substringBefore(" •"), fontSize = 11.5.sp)
                            },
                            modifier = Modifier.testTag("chat_location_quick_place_$idx")
                        )
                    }
                }

                OutlinedTextField(
                    value = addressNote,
                    onValueChange = { addressNote = it },
                    label = { Text("تفاصيل العنوان أو لصق رابط خرائط جوجل") },
                    placeholder = { Text("مثال: محطة الخروبة أو رابط Google Maps") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_location_note_input")
                )

                AnimatedVisibility(visible = parsedPastedCoords != null) {
                    parsedPastedCoords?.let { (pLat, pLng) ->
                        OutlinedButton(
                            onClick = {
                                resolvedLatitude = pLat
                                resolvedLongitude = pLng
                                statusMessage = String.format(
                                    Locale.US,
                                    "تم تثبيت الإحداثيات من الرابط (%.4f, %.4f)",
                                    pLat,
                                    pLng
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("chat_extract_coords_button")
                        ) {
                            Icon(Icons.Default.PinDrop, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = String.format(Locale.US, "اعتماد الإحداثيات (%.4f, %.4f)", pLat, pLng),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoAccent
                            )
                        }
                    }
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "الإحداثيات الجاهزة للإرسال: %.5f, %.5f",
                        effectiveCoords.first,
                        effectiveCoords.second
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val opened = TransportLocationHelper.openLocationInMaps(
                                context = context,
                                latitude = effectiveCoords.first,
                                longitude = effectiveCoords.second,
                                addressQuery = effectiveAddress
                            )
                            if (!opened) {
                                Toast.makeText(context, "تعذر فتح تطبيق الخرائط على هذا الجهاز", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_location_maps_button")
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("معاينة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val pasted = parsedPastedCoords
                            val finalLat = if (resolvedLatitude != null) effectiveCoords.first else (pasted?.first ?: effectiveCoords.first)
                            val finalLng = if (resolvedLongitude != null) effectiveCoords.second else (pasted?.second ?: effectiveCoords.second)
                            onSendLocation(
                                finalLat,
                                finalLng,
                                effectiveAddress,
                                selectedWilaya,
                                selectedPurpose.id
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_send_location_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إرسال موقع النقل", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


