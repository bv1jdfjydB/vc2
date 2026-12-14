package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.SurfaceView
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.VideoCallSession
import kotlinx.coroutines.delay

@Composable
fun IncomingVideoCallBanner(
    call: VideoCallSession?,
    onAccept: (VideoCallSession) -> Unit,
    onDecline: (VideoCallSession) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = call != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        call?.let { incoming ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF111827),
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("incoming_video_call_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (incoming.callerAvatar.isNotBlank()) {
                            AsyncImage(
                                model = incoming.callerAvatar,
                                contentDescription = incoming.callerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "مكالمة فيديو واردة",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = incoming.callerName.ifBlank { "مستخدم litpro" },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "مكالمة فيديو واردة 📹",
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = { onDecline(incoming) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .testTag("decline_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "رفض المكالمة",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { onAccept(incoming) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                            .testTag("accept_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "قبول المكالمة",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveVideoCallOverlay(
    call: VideoCallSession,
    currentUserId: String,
    isMicMuted: Boolean,
    isCameraOn: Boolean,
    isSpeakerEnabled: Boolean,
    remoteVideoUid: Int? = null,
    isRemoteVideoEnabled: Boolean = false,
    callError: String? = null,
    onPermissionsGrantedReadyToJoin: (VideoCallSession) -> Unit = {},
    onBindLocalVideo: (TextureView?) -> Unit = {},
    onBindRemoteVideo: (Int, SurfaceView?) -> Unit = { _, _ -> },
    onSwitchCamera: () -> Unit = {},
    onToggleMic: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    val context = LocalContext.current

    var elapsedSeconds by remember(call.callId, call.status) { mutableIntStateOf(0) }
    var permissionDeniedExplicitly by remember(call.callId) { mutableStateOf(false) }

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camGranted = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasPermissions = camGranted && micGranted
        permissionDeniedExplicitly = !(camGranted && micGranted)
    }

    LaunchedEffect(call.callId) {
        if (!hasPermissions) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    LaunchedEffect(call.callId, hasPermissions, call.status) {
        if (hasPermissions && call.status in setOf("RINGING", "CONNECTED")) {
            onPermissionsGrantedReadyToJoin(call)
        }
    }

    LaunchedEffect(call.status, call.callId) {
        if (call.status == "CONNECTED") {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    BackHandler {
        onEndCall()
    }

    val isCaller = call.callerId == currentUserId
    val peerName = if (isCaller) call.calleeName else call.callerName
    val peerAvatar = if (isCaller) call.calleeAvatar else call.callerAvatar
    val isPeerMicMuted = if (isCaller) call.calleeMicMuted else call.callerMicMuted
    val isPeerCameraOn = if (isCaller) call.calleeCameraOn else call.callerCameraOn
    val showRemoteVideo = call.status != "MISSED" &&
        remoteVideoUid != null &&
        isRemoteVideoEnabled &&
        isPeerCameraOn

    val durationFormatted = remember(elapsedSeconds) {
        val m = elapsedSeconds / 60
        val s = elapsedSeconds % 60
        "%02d:%02d".format(m, s)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF090D16), Color(0xFF111827), Color(0xFF030712))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("video_call_screen")
    ) {
        // 1. Full-screen Remote Video SurfaceView (rendered exclusively by Agora RTC)
        val activeRemoteUid = remoteVideoUid
        if (showRemoteVideo) {
            key(activeRemoteUid) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx)
                    },
                    update = { surfaceView ->
                        onBindRemoteVideo(activeRemoteUid!!, surfaceView)
                    },
                    onRelease = {
                        onBindRemoteVideo(activeRemoteUid!!, null)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("remote_video_view")
                )
            }
            // Subtle top & bottom scrim for legibility over live video
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
            )
        }

        // 2. Peer Avatar Stage (shown when remote video is off, connecting, or missed) OR Top Call Header
        if (!showRemoteVideo) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .border(
                            3.dp,
                            if (call.status == "MISSED") Color(0xFFEF4444).copy(alpha = 0.8f)
                            else Color(0xFF10B981).copy(alpha = 0.7f),
                            CircleShape
                        )
                        .background(Color(0xFF1F2937)),
                    contentAlignment = Alignment.Center
                ) {
                    if (peerAvatar.isNotBlank()) {
                        AsyncImage(
                            model = peerAvatar,
                            contentDescription = peerName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = peerName,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = peerName.ifBlank { "مستخدم litpro" },
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (call.status) {
                        "CONNECTED" -> "متصل • $durationFormatted"
                        "RINGING" -> if (isCaller) "جاري الاتصال والرنين..." else "جاري الانضمام للمكالمة..."
                        "MISSED" -> "مكالمة فائتة — لم يتم الرد"
                        else -> "انتهت المكالمة"
                    },
                    color = when (call.status) {
                        "CONNECTED" -> Color(0xFF10B981)
                        "MISSED" -> Color(0xFFEF4444)
                        else -> Color(0xFFFBBF24)
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = if (isPeerMicMuted) "ميكروفون الطرف الآخر مكتوم 🔇" else "صوت مباشر 🎙️",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = if (isPeerCameraOn) "الكاميرا مفعلة 📹" else "الكاميرا مغلقة",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!hasPermissions) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("video_call_permission_rationale")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (permissionDeniedExplicitly) {
                                    "تم رفض صلاحية الكاميرا أو الميكروفون. لا يمكن الاتصال بالقناة حتى يتم منح الصلاحيات."
                                } else {
                                    "يرجى منح صلاحية الكاميرا والميكروفون قبل بدء مكالمة الفيديو"
                                },
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        permissionLauncher.launch(
                                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0095F6)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("منح الصلاحيات", fontWeight = FontWeight.Bold)
                                }
                                if (permissionDeniedExplicitly) {
                                    OutlinedButton(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("الإعدادات", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!callError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFB91C1C).copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = callError,
                                color = Color.White,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            if (hasPermissions && call.status in setOf("RINGING", "CONNECTED")) {
                                TextButton(onClick = { onPermissionsGrantedReadyToJoin(call) }) {
                                    Text("إعادة المحاولة", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Top-Start overlay badge when live remote video is active
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
            ) {
                Text(
                    text = peerName.ifBlank { "مستخدم litpro" },
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "متصل • $durationFormatted",
                    color = Color(0xFF10B981),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (isPeerMicMuted) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "ميكروفون الطرف الآخر مكتوم 🔇",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // 3. Local Agora Picture-in-Picture TextureView (Top-End) — Agora owns camera exclusively
        if (hasPermissions && isCameraOn && call.status != "MISSED") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                shadowElevation = 8.dp,
                color = Color.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(width = 118.dp, height = 166.dp)
                    .testTag("local_video_preview")
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx)
                    },
                    update = { textureView ->
                        onBindLocalVideo(textureView)
                    },
                    onRelease = {
                        onBindLocalVideo(null)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 4. Bottom Controls Bar
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF1F2937).copy(alpha = 0.92f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleMic,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (isMicMuted) Color(0xFFEF4444) else Color.White.copy(alpha = 0.14f))
                        .testTag("video_call_mute_button")
                ) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isMicMuted) "إلغاء كتم الميكروفون" else "كتم الميكروفون",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = onToggleCamera,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (!isCameraOn) Color(0xFFEF4444) else Color.White.copy(alpha = 0.14f))
                        .testTag("video_call_camera_button")
                ) {
                    Icon(
                        imageVector = if (isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = if (isCameraOn) "إيقاف الكاميرا" else "تشغيل الكاميرا",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = onSwitchCamera,
                    enabled = isCameraOn && hasPermissions,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .testTag("video_call_flip_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "تبديل الكاميرا",
                        tint = if (isCameraOn && hasPermissions) Color.White else Color.White.copy(alpha = 0.4f)
                    )
                }

                IconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerEnabled) Color(0xFF0095F6) else Color.White.copy(alpha = 0.14f))
                        .testTag("video_call_speaker_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "مكبر الصوت",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .testTag("end_video_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "إنهاء المكالمة",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
