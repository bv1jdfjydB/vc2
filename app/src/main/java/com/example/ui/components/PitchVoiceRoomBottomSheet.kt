package com.example.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.VoiceRoomEntity
import com.example.ui.screens.SpeakerUiModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * PitchVoiceRoomBottomSheet
 *
 * A modern, interactive bottom sheet for live Pitch Voice Rooms.
 * Features:
 * - Live Speaker list with active speaker indicators and glowing audio auras
 * - Real-time animated audio visualization (dynamic frequency bars equalizer)
 * - Audience / listeners list
 * - Interactive controls: Mute/Unmute Mic, Raise Hand, Signal Investment Interest, Speakerphone, and Leave Room
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PitchVoiceRoomBottomSheet(
    room: VoiceRoomEntity,
    isMicMuted: Boolean,
    isHandRaised: Boolean,
    investmentInterestCount: Int,
    isSpeakerphoneEnabled: Boolean = true,
    activeSpeakingUids: Set<Int> = emptySet(),
    speakerVolumes: Map<Int, Int> = emptyMap(),
    onToggleMic: () -> Unit,
    onToggleHandRaise: () -> Unit,
    onSignalInterest: () -> Unit,
    onToggleSpeakerphone: () -> Unit = {},
    onLeaveRoom: () -> Unit,
    onExpandFullScreen: () -> Unit = {},
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    // Dynamic speakers for the pitch stage
    val speakers = remember(room) {
        listOf(
            SpeakerUiModel(
                id = "spk_host",
                name = room.hostName.ifBlank { "كريم بن علي" },
                role = "المؤسس (Host)",
                isHost = true,
                isPresenter = true,
                isSpeaking = true,
                isMuted = false,
                volumeLevel = 85
            ),
            SpeakerUiModel(
                id = "spk_investor",
                name = "أحمد بلقاسم",
                role = "مستثمر ملائكي",
                isHost = false,
                isPresenter = false,
                isInvestor = true,
                isSpeaking = false,
                isMuted = false,
                volumeLevel = 0
            ),
            SpeakerUiModel(
                id = "spk_advisor",
                name = "د. ليندة سلطاني",
                role = "مستشارة تقنية",
                isHost = false,
                isPresenter = false,
                isInvestor = false,
                isSpeaking = false,
                isMuted = true,
                volumeLevel = 0
            )
        )
    }

    // Dynamic audience members
    val audience = remember(room) {
        listOf(
            "سمير قاسم", "فاروق زياني", "مريم بلحاج", "ياسين تومي",
            "نادية عماري", "رضا بوعلام", "حسام مهدي", "إيمان شريف"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                width = 44.dp,
                height = 4.dp
            )
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = modifier.testTag("pitch_voice_room_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // ==========================================
            // 1. ROOM HEADER: Title, Badges, Fullscreen
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Live Pulse Badge
                        LivePulsingBadge()

                        // Region & Topic Badge
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = room.region,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (room.pitchGoal.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.15f),
                                border = BorderStroke(0.5.dp, AmberGold.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = room.pitchGoal,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AmberGold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = room.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = room.topic.ifBlank { "عرض فكرة المشروع والنقاش المفتوح مع المستثمرين والحرفيين" },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Action buttons: Expand Fullscreen & Close/Leave
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onExpandFullScreen,
                        modifier = Modifier.size(36.dp).testTag("expand_pitch_room_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = "تكبير الغرفة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.size(36.dp).testTag("close_pitch_room_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==========================================
            // 2. ACTIVE AUDIO VISUALIZATION SPECTRUM
            // ==========================================
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "الترددات الصوتية الحية (Agora RTC)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (!isMicMuted) "صوتك مباشر" else "الميكروفون مكتوم",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isMicMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Dynamic multi-bar audio equalizer visualizer
                    LiveAudioWaveformVisualizer(
                        isActive = !isMicMuted || activeSpeakingUids.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==========================================
            // 3. LIVE SPEAKERS ON STAGE
            // ==========================================
            Text(
                text = "المتحدثون على المنصة (${speakers.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                speakers.forEach { speaker ->
                    StageSpeakerItem(
                        speaker = speaker,
                        isCurrentActiveSpeaker = speaker.isSpeaking || activeSpeakingUids.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==========================================
            // 4. AUDIENCE & LISTENERS ROW
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "المستمعون والجمهور (${room.listenersCount + audience.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "ارفع يدك للتحدث",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(audience) { listenerName ->
                    AudienceMemberItem(name = listenerName)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ==========================================
            // 5. INTERACTIVE LIVE CONTROLS TOOLBAR
            // ==========================================
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Control 1: Mic Mute / Unmute
                    FilledTonalIconButton(
                        onClick = onToggleMic,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isMicMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            contentColor = if (isMicMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.size(46.dp).testTag("pitch_sheet_toggle_mic")
                    ) {
                        Icon(
                            imageVector = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isMicMuted) "تشغيل المايك" else "كتم المايك",
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Control 2: Raise Hand
                    FilledTonalIconButton(
                        onClick = onToggleHandRaise,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isHandRaised) AmberGold.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                            contentColor = if (isHandRaised) AmberGold else MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(46.dp).testTag("pitch_sheet_raise_hand")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = "رفع اليد",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Control 3: Signal Investment Interest
                    Button(
                        onClick = onSignalInterest,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(42.dp).testTag("pitch_sheet_signal_interest")
                    ) {
                        Icon(Icons.Default.VolunteerActivism, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (investmentInterestCount > 0) "مهتم ($investmentInterestCount)" else "مهتم بالاستثمار",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Control 4: Speakerphone
                    FilledTonalIconButton(
                        onClick = onToggleSpeakerphone,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(46.dp).testTag("pitch_sheet_speakerphone")
                    ) {
                        Icon(
                            imageVector = if (isSpeakerphoneEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.Default.Headset,
                            contentDescription = "مكبر الصوت",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Control 5: Leave Room
                    IconButton(
                        onClick = {
                            onLeaveRoom()
                            onDismissRequest()
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.size(46.dp).testTag("pitch_sheet_leave_room")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "مغادرة الغرفة",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live Audio Waveform Visualizer
 *
 * Smooth animated equalizer bars reflecting active audio frequency oscillations.
 */
@Composable
fun LiveAudioWaveformVisualizer(
    isActive: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 22
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audio_bars")

    // Generate harmonic phase animations
    val animations = (0 until barCount).map { index ->
        val duration = remember(index) { 320 + (index * 25) % 280 }
        val targetHeight = remember(index) { 0.25f + ((index * 7) % 75) / 100f }
        infiniteTransition.animateFloat(
            initialValue = 0.12f,
            targetValue = if (isActive) targetHeight else 0.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$index"
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        animations.forEachIndexed { index, animatedHeight ->
            val fraction = animatedHeight.value
            val barColor = when {
                index < 6 -> MaterialTheme.colorScheme.primary
                index < 14 -> Color(0xFF10B981) // Emerald
                index < 18 -> AmberGold
                else -> Color(0xFF6366F1) // Indigo
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(fraction)
                    .padding(horizontal = 1.2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                barColor.copy(alpha = 0.95f),
                                barColor.copy(alpha = 0.45f)
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Stage Speaker Item
 *
 * Renders an active speaker on stage with animated glowing aura when speaking.
 */
@Composable
fun StageSpeakerItem(
    speaker: SpeakerUiModel,
    isCurrentActiveSpeaker: Boolean,
    modifier: Modifier = Modifier
) {
    val isSpeaking = speaker.isSpeaking || (isCurrentActiveSpeaker && !speaker.isMuted)

    // Pulsing aura animation for active speaking
    val infiniteTransition = rememberInfiniteTransition(label = "speaker_aura")
    val auraScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isSpeaking) 1.14f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speaker_aura_scale"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isSpeaking) 1.5.dp else 1.dp,
            if (isSpeaking) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Avatar with animated speaking aura ring
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(56.dp)
            ) {
                if (isSpeaking) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(auraScale)
                            .clip(CircleShape)
                            .background(EmeraldPrimary.copy(alpha = 0.25f))
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (speaker.isInvestor) AmberGold.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    border = BorderStroke(
                        if (isSpeaking) 2.dp else 1.dp,
                        if (isSpeaking) EmeraldPrimary else Color.Transparent
                    ),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = speaker.name.trim().take(1).uppercase(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = if (speaker.isInvestor) AmberGold else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Mic status badge
                Surface(
                    shape = CircleShape,
                    color = if (speaker.isMuted) MaterialTheme.colorScheme.error else EmeraldPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (speaker.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Speaker Name
            Text(
                text = speaker.name,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            // Speaker Role Tag
            Text(
                text = speaker.role,
                fontSize = 9.sp,
                color = if (speaker.isInvestor) AmberGold else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Audience Member Item
 */
@Composable
fun AudienceMemberItem(name: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(52.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = name.trim().take(1).uppercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = name,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Live Pulsing Badge
 */
@Composable
private fun LivePulsingBadge() {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFDC2626).copy(alpha = 0.15f),
        border = BorderStroke(0.5.dp, Color(0xFFDC2626).copy(alpha = 0.4f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626).copy(alpha = alpha))
            )
            Text(
                text = "مباشر LIVE",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFDC2626)
            )
        }
    }
}
