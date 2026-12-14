package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.VoiceRoomEntity
import com.example.ui.components.AudioPermissionRationaleDialog
import com.example.ui.components.FrostedGlassBackground
import com.example.ui.components.hasAudioPermission
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SpeakerUiModel(
    val id: String,
    val name: String,
    val role: String,
    val isHost: Boolean = false,
    val isPresenter: Boolean = false,
    val isInvestor: Boolean = false,
    val isSpeaking: Boolean = false,
    val isMuted: Boolean = false,
    val volumeLevel: Int = 0 // 0 to 100
)

data class FloatingReaction(
    val id: Long,
    val text: String,
    val startXFraction: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveRoomView(
    room: VoiceRoomEntity,
    isMicMuted: Boolean,
    isHandRaised: Boolean,
    investmentInterestCount: Int,
    isSpeakerphoneEnabled: Boolean = true,
    isBroadcaster: Boolean = false,
    raisedHandsList: List<String> = emptyList(),
    activeSpeakingUids: Set<Int> = emptySet(),
    speakerVolumes: Map<Int, Int> = emptyMap(),
    onToggleMic: () -> Unit,
    onToggleSpeakerphone: () -> Unit = {},
    onToggleHandRaise: () -> Unit,
    onSignalInterest: () -> Unit,
    onLeaveRoom: () -> Unit,
    onAcceptHandRaise: (userName: String) -> Unit = {},
    onLowerHand: (userName: String) -> Unit = {},
    onSendChatMessage: (message: String) -> Unit = {},
    currentUserId: String = "",
    currentUserName: String = "أنت",
    stageSpeakersList: List<Triple<String, String, Boolean>> = emptyList(),
    remoteUsers: Set<Int> = emptySet(),
    roomMessagesList: List<Pair<String, String>> = emptyList(),
    connectionError: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showChatSheet by remember { mutableStateOf(false) }
    var showRaisedHandsSheet by remember { mutableStateOf(false) }
    var showSpeakerDetailDialog by remember { mutableStateOf<SpeakerUiModel?>(null) }
    var showPermissionRationale by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Floating animated emoji reactions
    var reactions by remember { mutableStateOf<List<FloatingReaction>>(emptyList()) }

    // Chat text & real in-room messages synced from ViewModel
    var chatInput by remember { mutableStateOf("") }
    val inRoomMessages = remember(room.id, room.title, roomMessagesList) {
        val initialSystem = Triple("room_sys_${room.id}", "النظام", "انضممت إلى الغرفة الصوتية: ${room.title}")
        val synced = roomMessagesList.mapIndexed { idx, (sender, text) ->
            Triple("room_msg_$idx", sender, text)
        }
        listOf(initialSystem) + synced
    }

    // Audio Permission Launcher
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showPermissionRationale = false
            pendingAction?.invoke()
            pendingAction = null
        } else {
            showPermissionRationale = true
        }
    }

    val runWithAudioPermission: (action: () -> Unit) -> Unit = { action ->
        if (hasAudioPermission(context)) {
            action()
        } else {
            pendingAction = action
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val isCurrentUserHost = currentUserId.isNotBlank() && room.hostId == currentUserId
    val localVolume = speakerVolumes[0] ?: 0
    val isLocalSpeaking = !isMicMuted && (activeSpeakingUids.contains(0) || localVolume > 10)

    // Real speakers derived from Room Host, current user (if host or broadcaster), promoted speakers, and active Agora participants
    val speakers = remember(
        room.hostId,
        room.hostName,
        room.hostBadge,
        currentUserId,
        currentUserName,
        isCurrentUserHost,
        isMicMuted,
        isBroadcaster,
        isLocalSpeaking,
        localVolume,
        stageSpeakersList,
        remoteUsers,
        activeSpeakingUids,
        speakerVolumes
    ) {
        val list = mutableListOf<SpeakerUiModel>()
        val hostNameClean = room.hostName.ifBlank { "مضيف الغرفة" }
        val hostIsSpeaking = if (isCurrentUserHost) {
            isLocalSpeaking
        } else {
            activeSpeakingUids.any { it != 0 }
        }
        list.add(
            SpeakerUiModel(
                id = "host_${room.hostId}",
                name = hostNameClean,
                role = "المضيف • ${room.hostBadge.ifBlank { "HOST" }}",
                isHost = true,
                isSpeaking = hostIsSpeaking,
                isMuted = if (isCurrentUserHost) isMicMuted else false,
                volumeLevel = if (isCurrentUserHost) localVolume else (speakerVolumes.entries.firstOrNull { it.key != 0 }?.value ?: 0)
            )
        )

        if (!isCurrentUserHost && isBroadcaster) {
            list.add(
                SpeakerUiModel(
                    id = "sp_me",
                    name = currentUserName.ifBlank { "أنت" },
                    role = "متحدث مباشر",
                    isSpeaking = isLocalSpeaking,
                    isMuted = isMicMuted,
                    volumeLevel = localVolume
                )
            )
        }

        stageSpeakersList.forEachIndexed { idx, (spName, spRole, spMuted) ->
            if (list.none { it.name.equals(spName, ignoreCase = true) }) {
                list.add(
                    SpeakerUiModel(
                        id = "stage_$idx",
                        name = spName,
                        role = spRole.ifBlank { "متحدث" },
                        isPresenter = true,
                        isSpeaking = !spMuted && activeSpeakingUids.isNotEmpty(),
                        isMuted = spMuted
                    )
                )
            }
        }

        val remoteUidsList = remoteUsers.sorted()
        remoteUidsList.take(4).forEachIndexed { idx, uid ->
            // Skip first remote uid when someone else is host since host is represented above
            if (isCurrentUserHost || idx > 0) {
                val vol = speakerVolumes[uid] ?: 0
                val speaking = activeSpeakingUids.contains(uid) || vol > 10
                list.add(
                    SpeakerUiModel(
                        id = "rtc_$uid",
                        name = "متصل #$uid",
                        role = "مشارك مباشر",
                        isSpeaking = speaking,
                        isMuted = false,
                        volumeLevel = vol
                    )
                )
            }
        }
        list
    }

    val liveListeners = remember(remoteUsers, speakers, currentUserName, isBroadcaster, isCurrentUserHost) {
        val items = mutableListOf<String>()
        if (!isCurrentUserHost && !isBroadcaster) {
            items.add("${currentUserName.ifBlank { "أنت" }} (مستمع)")
        }
        val representedRemoteCount = speakers.count { it.id.startsWith("rtc_") } + (if (!isCurrentUserHost && remoteUsers.isNotEmpty()) 1 else 0)
        val remainingRemote = remoteUsers.sorted().drop(representedRemoteCount)
        remainingRemote.forEach { uid ->
            items.add("مستمع #$uid")
        }
        items
    }

    fun triggerReaction(label: String) {
        val reaction = FloatingReaction(
            id = System.currentTimeMillis(),
            text = label,
            startXFraction = (0.2f + Math.random().toFloat() * 0.6f)
        )
        reactions = reactions + reaction
        coroutineScope.launch {
            delay(2500)
            reactions = reactions.filter { it.id != reaction.id }
        }
    }

    FrostedGlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = room.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${room.region} • ${room.topic.ifBlank { "غرفة صوتية" }}",
                                fontSize = 11.sp,
                                color = IndigoAccent,
                                maxLines = 1
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showChatSheet = true },
                            modifier = Modifier.testTag("open_room_chat_button")
                        ) {
                            Badge(containerColor = IndigoAccent) {
                                Icon(
                                    Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "دردشة الغرفة",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Button(
                            onClick = onLeaveRoom,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("leave_room_quietly_button")
                        ) {
                            Text("مغادرة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { innerPadding ->
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 90.dp) // Space for bottom dock
                ) {
                    // 1. AGORA RTC LIVE ENGINE STATUS BANNER
                    Surface(
                        color = GlassSurfaceVariant,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Agora Connection Status
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldPrimary)
                                    )
                                    Text(
                                        text = if (connectionError.isNullOrBlank()) "Agora RTC متصل" else "تنبيه الاتصال",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (connectionError.isNullOrBlank()) EmeraldPrimary else Color(0xFFF43F5E)
                                    )
                                    Text(
                                        text = "• صوت فوري HD",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                    )
                                }

                                // Audio Route Indicator (Speakerphone / Earpiece)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSpeakerphoneEnabled) EmeraldPrimary.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, if (isSpeakerphoneEnabled) EmeraldPrimary.copy(alpha = 0.4f) else Color.Transparent),
                                    modifier = Modifier.clickable { onToggleSpeakerphone() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSpeakerphoneEnabled) Icons.Default.VolumeUp else Icons.Default.Headset,
                                            contentDescription = "تبديل مخرج الصوت",
                                            tint = if (isSpeakerphoneEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (isSpeakerphoneEnabled) "مكبر الصوت" else "السماعة",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSpeakerphoneEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (!connectionError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("voice_room_error_banner")
                                ) {
                                    Text(
                                        text = connectionError,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = AmberGold, modifier = Modifier.size(14.dp))
                                    Text(room.pitchGoal.ifBlank { "غرفة صوتية مفتوحة" }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = AmberGold.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f)),
                                    modifier = Modifier.clickable { onSignalInterest() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("تفاعل", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                                        Surface(
                                            shape = CircleShape,
                                            color = AmberGold
                                        ) {
                                            Text(
                                                text = "$investmentInterestCount",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.Black,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. RAISED HAND STATUS NOTIFICATION BANNER
                    if (isHandRaised) {
                        Surface(
                            color = AmberGold.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, AmberGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PanTool,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column {
                                        Text("Hand Raised", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AmberGold)
                                        Text("Waiting for host to bring you on stage...", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
                                    }
                                }
                                TextButton(
                                    onClick = onToggleHandRaise,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Lower Hand", fontSize = 11.sp, color = AmberGold, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 3. HOST VIEW: RAISED HANDS QUEUE BADGE
                    if (raisedHandsList.isNotEmpty()) {
                        Surface(
                            color = IndigoAccent.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { showRaisedHandsSheet = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.PanTool, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "${raisedHandsList.size} Request(s) to Speak",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IndigoAccent
                                    )
                                }
                                Text(
                                    text = "Review Queue ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoAccent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 4. ACTIVE STAGE SPEAKERS SECTION
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.SpatialAudioOff, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(14.dp))
                            Text(
                                text = "ACTIVE STAGE SPEAKERS (${speakers.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                letterSpacing = 0.8.sp
                            )
                        }

                        Text(
                            text = "Tap speaker for profile",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Speakers Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(speakers) { speaker ->
                            ActiveSpeakerCard(
                                speaker = speaker,
                                onClick = { showSpeakerDetailDialog = speaker }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // 5. AUDIENCE / LISTENERS SECTION (Real connected listeners)
                    val totalParticipants = maxOf(room.listenersCount, remoteUsers.size + 1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "المتواجدون في الغرفة ($totalParticipants)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            letterSpacing = 0.4.sp
                        )

                        Text(
                            text = "ارفع يدك للتحدث",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AmberGold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (liveListeners.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GlassSurfaceVariant,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "أنت الآن في البث الصوتي المباشر. يمكن للآخرين الانضمام والتحدث معك فورياً.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(liveListeners) { listenerName ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(GlassSurface)
                                            .border(1.dp, GlassBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = listenerName.take(1).uppercase(),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = listenerName,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. FLOATING EMOJI REACTIONS ANIMATION OVERLAY
                reactions.forEach { reaction ->
                    val infiniteTransition = rememberInfiniteTransition(label = "reaction")
                    val animatedOffsetY by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = -350f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "offsetY"
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(
                                x = (reaction.startXFraction * 300).dp,
                                y = (animatedOffsetY).dp
                            )
                    ) {
                        Text(
                            text = reaction.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // 7. BOTTOM CONTROLS DOCK (Mic, Raise Hand, Reactions, Speakerphone)
                Surface(
                    color = GlassSurfaceVariant,
                    border = BorderStroke(1.dp, GlassBorder),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(12.dp)
                    ) {
                        // Quick Reaction Bar
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val reactionLabels = listOf("إعجاب", "تشجيع", "فكرة ممتازة", "دعم المشروع")
                            items(reactionLabels) { label ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White.copy(alpha = 0.1f),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f)),
                                    modifier = Modifier.clickable { triggerReaction(label) }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // PRIMARY 1: Mute / Unmute Microphone Button (Agora RTC)
                            FloatingActionButton(
                                onClick = {
                                    if (isMicMuted) {
                                        runWithAudioPermission {
                                            onToggleMic()
                                        }
                                    } else {
                                        onToggleMic()
                                    }
                                },
                                containerColor = if (!isMicMuted) EmeraldPrimary else Color(0xFFF43F5E),
                                contentColor = Color.White,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("toggle_mic_button")
                            ) {
                                Icon(
                                    imageVector = if (!isMicMuted) Icons.Default.Mic else Icons.Default.MicOff,
                                    contentDescription = if (!isMicMuted) "Mute Microphone" else "Unmute Microphone",
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // PRIMARY 2: 'RAISE HAND' BUTTON (With Glow & Active State)
                            val infiniteHandTransition = rememberInfiniteTransition(label = "hand_pulse")
                            val handScale by infiniteHandTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = if (isHandRaised) 1.08f else 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(800, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "hand_scale"
                            )

                            Button(
                                onClick = {
                                    runWithAudioPermission {
                                        onToggleHandRaise()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isHandRaised) AmberGold else Color.White.copy(alpha = 0.12f),
                                    contentColor = if (isHandRaised) Color.Black else MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isHandRaised) AmberGold else Color.White.copy(alpha = 0.25f)
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .scale(handScale)
                                    .testTag("raise_hand_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PanTool,
                                        contentDescription = "Raise Hand",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isHandRaised) "Hand Raised" else "Raise Hand",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            // PRIMARY 3: Speakerphone / Earpiece Toggle
                            IconButton(
                                onClick = onToggleSpeakerphone,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isSpeakerphoneEnabled) EmeraldPrimary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f))
                                    .border(if (isSpeakerphoneEnabled) 1.dp else 0.dp, EmeraldPrimary, CircleShape)
                                    .testTag("toggle_speaker_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeakerphoneEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "Toggle Speakerphone",
                                    tint = if (isSpeakerphoneEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            // PRIMARY 4: Express Investment Interest
                            IconButton(
                                onClick = onSignalInterest,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(AmberGold.copy(alpha = 0.2f))
                                    .border(1.dp, AmberGold, CircleShape)
                                    .testTag("signal_interest_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MonetizationOn,
                                    contentDescription = "Signal Investment Interest",
                                    tint = AmberGold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // BOTTOM SHEET: RAISED HANDS QUEUE (Host & Speaker Moderation)
    if (showRaisedHandsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRaisedHandsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PanTool, contentDescription = null, tint = AmberGold)
                    Text("Raised Hands Queue", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }

                Text(
                    text = "Users waiting to join the Agora RTC audio stage as speakers:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (raisedHandsList.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.05f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No pending hands. Audience can click 'Raise Hand' anytime.",
                            fontSize = 12.sp,
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(raisedHandsList) { handUser ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = GlassSurfaceVariant,
                                border = BorderStroke(1.dp, GlassBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = IndigoAccent,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(handUser.take(1).uppercase(), fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                        Column {
                                            Text(handUser, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Waiting to speak", fontSize = 10.sp, color = AmberGold)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                onAcceptHandRaise(handUser)
                                                showRaisedHandsSheet = false
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("Promote to Stage", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = { onLowerHand(handUser) },
                                            shape = RoundedCornerShape(16.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Dismiss", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // BOTTOM SHEET: IN-ROOM CHAT & QUESTIONS
    if (showChatSheet) {
        val roomChatListState = rememberLazyListState()
        LaunchedEffect(inRoomMessages.size, showChatSheet) {
            if (inRoomMessages.isNotEmpty()) {
                roomChatListState.animateScrollToItem(inRoomMessages.lastIndex)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showChatSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Text("In-Room Chat & Pitch Notes", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    state = roomChatListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .testTag("room_chat_lazy_column"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = inRoomMessages,
                        key = { it.first },
                        contentType = { "ROOM_CHAT_MESSAGE" }
                    ) { (_, sender, msg) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GlassSurfaceVariant,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(sender, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = IndigoAccent)
                                Text(msg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it },
                        placeholder = { Text("Ask a question to the pitcher...", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        singleLine = true
                    )

                    IconButton(
                        onClick = {
                            if (chatInput.isNotBlank()) {
                                onSendChatMessage(chatInput.trim())
                                chatInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(IndigoAccent)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // DIALOG: SPEAKER PROFILE & QUICK CONTROLS
    showSpeakerDetailDialog?.let { speaker ->
        AlertDialog(
            onDismissRequest = { showSpeakerDetailDialog = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = if (speaker.isHost) AmberGold else IndigoAccent,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(speaker.name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = if (speaker.isHost) Color.Black else Color.White)
                        }
                    }
                    Column {
                        Text(speaker.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(speaker.role, fontSize = 11.sp, color = IndigoAccent)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Status: ${if (speaker.isSpeaking) "Speaking now (Agora HD Audio)" else if (speaker.isMuted) "Muted" else "Idle"}", fontSize = 12.sp)
                    Text("• Role: ${speaker.role}", fontSize = 12.sp)
                    Text("• Verified Angel / Startup Founder Profile", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = { showSpeakerDetailDialog = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Audio Permission Rationale Dialog
    if (showPermissionRationale) {
        AudioPermissionRationaleDialog(
            onDismiss = {
                showPermissionRationale = false
                pendingAction = null
            },
            onRequestPermission = {
                showPermissionRationale = false
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onContinueListenOnly = {
                showPermissionRationale = false
                pendingAction = null
            }
        )
    }
}

/**
 * ActiveSpeakerCard displays individual stage speakers with Agora voice activity
 * pulsing rings, volume levels, and role indicators.
 */
@Composable
fun ActiveSpeakerCard(
    speaker: SpeakerUiModel,
    onClick: () -> Unit
) {
    // Pulse animation when actively speaking via Agora SDK
    val infiniteTransition = rememberInfiniteTransition(label = "speaking_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (speaker.isSpeaking) 1.22f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onClick() }
            .testTag("speaker_card_${speaker.id}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Animated Glowing Green Ring for Active Agora Audio
            if (speaker.isSpeaking) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(EmeraldPrimary.copy(alpha = 0.35f))
                )
            }

            // Main Avatar Circle
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            speaker.isHost -> AmberGold
                            speaker.isInvestor -> Color(0xFF6366F1)
                            speaker.isPresenter -> Color(0xFF06B6D4)
                            else -> IndigoAccent
                        }
                    )
                    .border(
                        width = if (speaker.isSpeaking) 2.5.dp else 1.dp,
                        color = if (speaker.isSpeaking) EmeraldPrimary else Color.White.copy(alpha = 0.3f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = speaker.name.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = if (speaker.isHost) Color.Black else Color.White
                )
            }

            // Mic Status Pill Badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (!speaker.isMuted) EmeraldPrimary else Color(0xFFF43F5E))
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (!speaker.isMuted) Icons.Default.Mic else Icons.Default.MicOff,
                    contentDescription = if (!speaker.isMuted) "Speaking" else "Muted",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }

            // Host / Special Crown Badge
            if (speaker.isHost) {
                Surface(
                    shape = CircleShape,
                    color = AmberGold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(18.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "Host",
                            tint = Color.Black,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Speaker Name
        Text(
            text = speaker.name,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        // Speaker Role Tag
        Text(
            text = speaker.role.split("•").firstOrNull()?.trim() ?: speaker.role,
            fontSize = 10.sp,
            color = if (speaker.isHost) AmberGold else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
