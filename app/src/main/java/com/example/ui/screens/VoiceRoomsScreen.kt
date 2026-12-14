package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.VoiceRoomEntity
import com.example.ui.components.ActivePitchRoomsList
import com.example.ui.components.AudioPermissionRationaleDialog
import com.example.ui.components.FrostedGlassBackground
import com.example.ui.components.hasAudioPermission
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRoomsScreen(
    rooms: List<VoiceRoomEntity>,
    onJoinRoom: (VoiceRoomEntity) -> Unit,
    onCreateRoom: (title: String, topic: String, pitchGoal: String, region: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }

    // Runtime Permission State
    var showPermissionRationale by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingRoomToJoin by remember { mutableStateOf<VoiceRoomEntity?>(null) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showPermissionRationale = false
            pendingAction?.invoke()
            pendingAction = null
            pendingRoomToJoin = null
        } else {
            // Keep rationale or let user continue as listener
            showPermissionRationale = true
        }
    }

    val requestVoicePermission: (action: () -> Unit, room: VoiceRoomEntity?) -> Unit = { action, room ->
        if (hasAudioPermission(context)) {
            action()
        } else {
            pendingAction = action
            pendingRoomToJoin = room
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    FrostedGlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        requestVoicePermission({ showCreateDialog = true }, null)
                    },
                    containerColor = AmberGold,
                    contentColor = Color.Black,
                    modifier = Modifier.testTag("start_pitch_room_fab")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إنشاء غرفة صوتية", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        ) { innerPadding ->
            ActivePitchRoomsList(
                rooms = rooms,
                onJoinRoom = { room ->
                    requestVoicePermission({ onJoinRoom(room) }, room)
                },
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                headerContent = {
                    Surface(
                        color = GlassSurfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = IndigoAccent)
                                Text(
                                    text = "غرف الدردشة الصوتية المباشرة • litpro",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "أنشئ غرفة أو انضم للتحدث مباشرة بالصوت الفوري عبر Agora RTC.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            )
        }

        if (showPermissionRationale) {
            AudioPermissionRationaleDialog(
                onDismiss = {
                    showPermissionRationale = false
                    pendingAction = null
                    pendingRoomToJoin = null
                },
                onRequestPermission = {
                    showPermissionRationale = false
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onContinueListenOnly = {
                    showPermissionRationale = false
                    pendingRoomToJoin?.let { onJoinRoom(it) }
                    pendingAction = null
                    pendingRoomToJoin = null
                }
            )
        }

        if (showCreateDialog) {
            CreateRoomDialog(
                onDismiss = { showCreateDialog = false },
                onCreateRoom = { title, topic, pitchGoal, region ->
                    onCreateRoom(title, topic, pitchGoal, region)
                    showCreateDialog = false
                }
            )
        }
    }
}


@Composable
fun CreateRoomDialog(
    onDismiss: () -> Unit,
    onCreateRoom: (title: String, topic: String, pitchGoal: String, region: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var pitchGoal by remember { mutableStateOf("دردشة صوتية مفتوحة") }
    var region by remember { mutableStateOf("الجزائر (16)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء غرفة صوتية مباشرة", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم الغرفة (مثال: نقاش التجارة الإلكترونية)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_voice_room_title_input")
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("موضوع الغرفة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pitchGoal,
                    onValueChange = { pitchGoal = it },
                    label = { Text("الهدف أو الوصف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("المنطقة / الولاية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onCreateRoom(title.trim(), topic.trim(), pitchGoal.trim(), region.trim())
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                modifier = Modifier.testTag("confirm_create_voice_room_button")
            ) {
                Text("بدء الغرفة الآن", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
