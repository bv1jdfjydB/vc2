package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.DailySnap
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EphemeralTimerColor
import com.example.ui.theme.IndigoAccent
import com.example.util.PostMediaHelper
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream

val DAILY_SNAP_QUICK_EMOJIS = listOf("❤️", "🔥", "😂", "😮", "👏", "👑")

data class DailySnapPersonGroup(
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val snaps: List<DailySnap>,
    val unseenSnaps: List<DailySnap>,
    val myLatestReaction: String
) {
    val hasUnseen: Boolean get() = unseenSnaps.isNotEmpty()
    val latestSnap: DailySnap get() = snaps.maxByOrNull { it.createdAt } ?: snaps.first()
}

fun partitionDailySnapsForTray(
    snaps: List<DailySnap>,
    currentUserId: String,
    nowMs: Long = System.currentTimeMillis(),
    includeViewed: Boolean = false
): Pair<List<DailySnap>, List<DailySnapPersonGroup>> {
    val active = snaps.filter { !it.isExpired(nowMs) && it.mediaUrl.isNotBlank() }
    val mySnaps = active
        .filter { currentUserId.isNotBlank() && it.authorId == currentUserId }
        .sortedBy { it.createdAt }

    val others = active
        .filter { currentUserId.isBlank() || it.authorId != currentUserId }
        .groupBy { it.authorId }
        .mapNotNull { (authorId, list) ->
            if (authorId.isBlank() || list.isEmpty()) return@mapNotNull null
            val chronological = list.sortedBy { it.createdAt }
            val latest = chronological.last()
            val unseen = chronological.filter { !it.isViewedBy(currentUserId) }
            if (!includeViewed && unseen.isEmpty()) {
                return@mapNotNull null
            }
            val latestReaction = chronological
                .map { it.reactionFor(currentUserId) }
                .lastOrNull { it.isNotBlank() }
                .orEmpty()
            DailySnapPersonGroup(
                authorId = authorId,
                authorName = latest.authorName.ifBlank { "مستخدم LAIT PRO" },
                authorAvatar = latest.authorAvatar,
                snaps = if (includeViewed) chronological else unseen,
                unseenSnaps = unseen,
                myLatestReaction = latestReaction
            )
        }
        .sortedWith(
            compareByDescending<DailySnapPersonGroup> { it.hasUnseen }
                .thenByDescending { it.latestSnap.createdAt }
        )

    return mySnaps to others
}

@Composable
fun DailySnapsSquareTray(
    dailySnaps: List<DailySnap>,
    currentUserId: String,
    currentUserAvatar: String,
    onOpenCreateSnap: () -> Unit,
    onOpenPersonSnaps: (DailySnapPersonGroup) -> Unit,
    onOpenMySnaps: (List<DailySnap>) -> Unit,
    onLockedSnapTapped: (DailySnapPersonGroup) -> Unit,
    onOpenSnapsBoard: (List<DailySnap>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val (mySnaps, personGroups) = remember(dailySnaps, currentUserId) {
        partitionDailySnapsForTray(dailySnaps, currentUserId, includeViewed = false)
    }
    val allUnseenSnaps = remember(personGroups) {
        personGroups.flatMap { it.unseenSnaps }.sortedBy { it.createdAt }
    }
    val unseenPeopleCount = remember(personGroups) {
        personGroups.count { it.hasUnseen }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp)
            .testTag("daily_snaps_tray"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.dailySnapsTitle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (allUnseenSnaps.isNotEmpty()) {
                    "${allUnseenSnaps.size} متاحة • 24س"
                } else {
                    strings.viewOnceSnapBadge
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFF512F)
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // 1. Send Daily Snap Square Card
            item(key = "send_daily_snap_card") {
                SendDailySnapSquareCard(
                    currentUserAvatar = currentUserAvatar,
                    label = strings.sendDailySnapBtn,
                    onClick = onOpenCreateSnap
                )
            }

            // 2. Daily Snaps Board Card (opens sequential view-once stream of everyone's snaps)
            item(key = "daily_snaps_board_card") {
                SnapsBoardSquareCard(
                    allUnseenSnaps = allUnseenSnaps,
                    peopleCount = unseenPeopleCount,
                    boardTitle = strings.snapsBoardTitle,
                    emptyHint = strings.snapsBoardEmptyHint,
                    onClick = { onOpenSnapsBoard(allUnseenSnaps) }
                )
            }

            // 3. Sender's Own Active Snaps Square Card (to inspect views & emoji reactions)
            if (mySnaps.isNotEmpty()) {
                item(key = "my_daily_snaps_card") {
                    MyDailySnapsSquareCard(
                        mySnaps = mySnaps,
                        currentUserAvatar = currentUserAvatar,
                        label = strings.mySnapCardLabel,
                        onClick = { onOpenMySnaps(mySnaps) }
                    )
                }
            }

            // 4. Per-Person Unseen View-Once Square Cards (auto-removed once viewed)
            items(personGroups, key = { "snap_person_${it.authorId}" }) { group ->
                PersonDailySnapSquareCard(
                    group = group,
                    tapToViewHint = strings.snapTapToViewHint,
                    viewedLockedLabel = strings.snapViewedLockedLabel,
                    onClick = {
                        if (group.hasUnseen) {
                            onOpenPersonSnaps(group)
                        } else {
                            onLockedSnapTapped(group)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SnapsBoardSquareCard(
    allUnseenSnaps: List<DailySnap>,
    peopleCount: Int,
    boardTitle: String,
    emptyHint: String,
    onClick: () -> Unit
) {
    val hasSnaps = allUnseenSnaps.isNotEmpty()
    val leadSnap = allUnseenSnaps.firstOrNull()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (hasSnaps) Color(0xFF1A1033) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (hasSnaps) 2.2.dp else 1.2.dp,
            brush = if (hasSnaps) {
                Brush.linearGradient(listOf(Color(0xFFFF512F), Color(0xFFDD2476), IndigoAccent))
            } else {
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                )
            }
        ),
        modifier = Modifier
            .size(width = 96.dp, height = 90.dp)
            .testTag("daily_snaps_board_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (hasSnaps && leadSnap?.mediaUrl?.isNotBlank() == true) {
                AsyncImage(
                    model = leadSnap.mediaUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(18.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1A1033).copy(alpha = 0.50f),
                                    Color(0xFF0C0E18).copy(alpha = 0.84f)
                                )
                            )
                        )
                )
            }

            if (hasSnaps && leadSnap != null) {
                CircularSnapCornerAvatar(
                    avatarUrl = leadSnap.authorAvatar,
                    contentDescription = leadSnap.authorName,
                    ringBrush = Brush.linearGradient(listOf(Color(0xFFFF512F), Color(0xFFDD2476))),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(28.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Whatshot,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .size(20.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasSnaps) Color(0xFFFF512F) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .testTag("daily_snaps_board_count")
            ) {
                Text(
                    text = if (hasSnaps) "${allUnseenSnaps.size}" else "0",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = if (hasSnaps) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = boardTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = if (hasSnaps) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hasSnaps) "$peopleCount أشخاص • 24س" else emptyHint,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasSnaps) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SendDailySnapSquareCard(
    currentUserAvatar: String,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(IndigoAccent, Color(0xFF0095F6), Color(0xFFFF512F))
            )
        ),
        modifier = Modifier
            .size(width = 86.dp, height = 90.dp)
            .testTag("send_daily_snap_card")
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            // Circular User Avatar + Plus badge in top corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(28.dp)
            ) {
                CircularSnapCornerAvatar(
                    avatarUrl = currentUserAvatar,
                    contentDescription = label,
                    ringBrush = Brush.linearGradient(listOf(IndigoAccent, Color(0xFF0095F6))),
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = IndigoAccent,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = IndigoAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun MyDailySnapsSquareCard(
    mySnaps: List<DailySnap>,
    currentUserAvatar: String,
    label: String,
    onClick: () -> Unit
) {
    val totalViews = remember(mySnaps) { mySnaps.sumOf { it.viewedByIds.size } }
    val latestEmoji = remember(mySnaps) {
        mySnaps.flatMap { it.reactions.values }.lastOrNull().orEmpty()
    }
    val latestMedia = mySnaps.lastOrNull()?.mediaUrl.orEmpty()

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141824),
        border = BorderStroke(2.dp, EmeraldPrimary),
        modifier = Modifier
            .size(width = 86.dp, height = 90.dp)
            .testTag("my_daily_snaps_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (latestMedia.isNotBlank()) {
                AsyncImage(
                    model = latestMedia,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            // Circular corner avatar
            CircularSnapCornerAvatar(
                avatarUrl = currentUserAvatar,
                contentDescription = label,
                ringBrush = Brush.linearGradient(listOf(EmeraldPrimary, Color(0xFF0095F6))),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(34.dp)
            )

            // Latest emoji badge in opposite top corner if any viewer reacted
            if (latestEmoji.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = latestEmoji,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "$totalViews • ${mySnaps.size}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PersonDailySnapSquareCard(
    group: DailySnapPersonGroup,
    tapToViewHint: String,
    viewedLockedLabel: String,
    onClick: () -> Unit
) {
    val isUnseen = group.hasUnseen
    val activeBorder = if (isUnseen) {
        BorderStroke(
            width = 2.4.dp,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFF512F), Color(0xFFDD2476), IndigoAccent)
            )
        )
    } else {
        BorderStroke(
            width = 1.2.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
        )
    }

    val containerBg = if (isUnseen) Color(0xFF15172B) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerBg,
        border = activeBorder,
        modifier = Modifier
            .size(width = 86.dp, height = 90.dp)
            .testTag("daily_snap_person_${group.authorId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Mystery blurred preview ONLY when unseen so view-once stays mysterious until clicked
            if (isUnseen && group.latestSnap.mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = group.latestSnap.mediaUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(20.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1A1033).copy(alpha = 0.45f),
                                    Color(0xFF0C0E18).copy(alpha = 0.80f)
                                )
                            )
                        )
                )
            }

            // Corner Circular Avatar ("في زاوية تكون دائرة")
            CircularSnapCornerAvatar(
                avatarUrl = group.authorAvatar,
                contentDescription = group.authorName,
                ringBrush = if (isUnseen) {
                    Brush.linearGradient(listOf(Color(0xFFFF512F), Color(0xFFDD2476)))
                } else {
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        )
                    )
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(30.dp)
                    .testTag("daily_snap_corner_avatar_${group.authorId}")
            )

            // Top-End badge: Unseen count pill OR user's emoji reaction if already viewed
            if (isUnseen) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFF512F),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Whatshot,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "${group.unseenSnaps.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }
            } else if (group.myLatestReaction.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = group.myLatestReaction,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            // Center state icon for viewed/locked or 1x fire indicator
            if (!isUnseen) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = viewedLockedLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                        .testTag("daily_snap_locked_${group.authorId}")
                )
            }

            // Bottom author name + status hint inside square card
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = if (isUnseen) tapToViewHint else viewedLockedLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isUnseen) Color(0xFFFFB4A2) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = group.authorName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isUnseen) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CircularSnapCornerAvatar(
    avatarUrl: String,
    contentDescription: String,
    ringBrush: Brush,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .border(width = 2.dp, brush = ringBrush, shape = CircleShape)
            .padding(2.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val hasPhoto = avatarUrl.isNotBlank() &&
            (avatarUrl.startsWith("http") ||
                avatarUrl.startsWith("file") ||
                avatarUrl.startsWith("content") ||
                avatarUrl.startsWith("data:"))
        if (hasPhoto) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun CreateDailySnapDialog(
    isSending: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmSend: (mediaUri: String, caption: String) -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    var selectedMediaUri by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedMediaUri = uri.toString()
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            saveBitmapToSnapCache(context, bitmap)?.let { fileUri ->
                selectedMediaUri = fileUri
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            cameraPreviewLauncher.launch(null)
        } else {
            Toast.makeText(context, strings.pickGalleryOption, Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("create_daily_snap_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.createDailySnapTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                    IconButton(
                        onClick = { if (!isSending) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.close)
                    }
                }

                // 1x View-Once info banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFF512F).copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, Color(0xFFFF512F).copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Whatshot,
                            contentDescription = null,
                            tint = Color(0xFFFF512F),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.snapViewOnceWarning,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Media Selection Row (Zero-permission Photo Picker + Camera)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        enabled = !isSending,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("snap_pick_gallery_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickGalleryOption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                cameraPreviewLauncher.launch(null)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !isSending,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("snap_capture_camera_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.captureCameraOption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Preview frame (Image or Video)
                val isPreviewVideo = remember(selectedMediaUri) {
                    selectedMediaUri.isNotBlank() &&
                        (PostMediaHelper.isVideoPathString(selectedMediaUri) ||
                            PostMediaHelper.isVideoUri(context, Uri.parse(selectedMediaUri)))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedMediaUri.isNotBlank() && isPreviewVideo) {
                        Media3VideoPlayer(
                            videoUri = selectedMediaUri,
                            isPlaying = true,
                            useController = false,
                            cropToFill = true,
                            isMuted = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("snap_preview_image")
                        )
                    } else if (selectedMediaUri.isNotBlank()) {
                        AsyncImage(
                            model = selectedMediaUri,
                            contentDescription = strings.createDailySnapTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("snap_preview_image")
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = strings.pickGalleryOption,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 300) caption = it },
                    placeholder = { Text(strings.snapCaptionHint, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snap_caption_input")
                )

                Button(
                    onClick = {
                        if (selectedMediaUri.isNotBlank() && !isSending) {
                            onConfirmSend(selectedMediaUri, caption)
                        }
                    },
                    enabled = selectedMediaUri.isNotBlank() && !isSending,
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("send_daily_snap_confirm_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(strings.confirmSendSnapBtn, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
fun ViewOnceDailySnapModal(
    snaps: List<DailySnap>,
    currentUserId: String,
    isOwnerPreview: Boolean,
    liveSnapsLookup: List<DailySnap> = snaps,
    onMarkSnapViewed: (snapId: String) -> Unit,
    onReactSnap: (snapId: String, emoji: String) -> Unit,
    onDeleteMySnap: (snapId: String) -> Unit,
    onDismiss: () -> Unit
) {
    if (snaps.isEmpty()) return

    val context = LocalContext.current
    val strings = LocalStrings.current
    // Snapshot the session list on open so optimistic viewedByIds updates don't yank the active slide away mid-reaction
    val sessionSnaps = remember(snaps.map { it.snapId }) { snaps }
    var currentIndex by remember { mutableIntStateOf(0) }
    var navigationDirection by remember { mutableIntStateOf(1) }
    val safeIndex = currentIndex.coerceIn(0, sessionSnaps.lastIndex)
    val baseSnap = sessionSnaps[safeIndex]
    val liveSnap = liveSnapsLookup.firstOrNull { it.snapId == baseSnap.snapId } ?: baseSnap

    val consumedIds = remember { mutableStateListOf<String>() }
    var snapProgress by remember(liveSnap.snapId) { mutableFloatStateOf(0f) }
    var videoDurationMs by remember(liveSnap.snapId) { mutableLongStateOf(0L) }
    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val isVideoSnap = remember(liveSnap.mediaUrl) {
        PostMediaHelper.isVideoPathString(liveSnap.mediaUrl)
    }

    fun markCurrentConsumed(snapId: String) {
        if (!isOwnerPreview && snapId.isNotBlank() && !consumedIds.contains(snapId)) {
            consumedIds.add(snapId)
            onMarkSnapViewed(snapId)
        }
    }

    fun advanceToNextSnap() {
        markCurrentConsumed(liveSnap.snapId)
        if (safeIndex < sessionSnaps.lastIndex) {
            navigationDirection = 1
            currentIndex = safeIndex + 1
        }
    }

    fun goToPreviousSnap() {
        if (safeIndex > 0) {
            navigationDirection = -1
            currentIndex = safeIndex - 1
        }
    }

    fun closeViewer() {
        markCurrentConsumed(liveSnap.snapId)
        onDismiss()
    }

    BackHandler {
        closeViewer()
    }

    LaunchedEffect(liveSnap.snapId, isOwnerPreview) {
        markCurrentConsumed(liveSnap.snapId)
    }

    LaunchedEffect(liveSnap.snapId) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    // Smooth frame-paced progress fill (pauses on press; waits for explicit tap/Next so view-once snaps are never missed)
    LaunchedEffect(liveSnap.snapId, isPaused, isVideoSnap, videoDurationMs) {
        val videoHandlesProgress = isVideoSnap && videoDurationMs > 0L
        if (!isPaused && !videoHandlesProgress && snapProgress < 1f) {
            val stepMs = 32L
            val totalMs = if (isVideoSnap) 10_000f else 6_500f
            val delta = stepMs / totalMs
            while (snapProgress < 1f && !isPaused) {
                delay(stepMs)
                snapProgress = (snapProgress + delta).coerceAtMost(1f)
            }
        }
    }

    DisposableEffect(liveSnap.snapId) {
        onDispose {
            markCurrentConsumed(liveSnap.snapId)
        }
    }

    val animatedSnapProgress by animateFloatAsState(
        targetValue = snapProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 60, easing = LinearEasing),
        label = "snap_active_progress"
    )

    val remainingMs = (liveSnap.expiresAt - nowMs).coerceAtLeast(0L)
    val remainingHours = remainingMs / (3600 * 1000L)
    val remainingMins = (remainingMs % (3600 * 1000L)) / (60 * 1000L)

    Dialog(
        onDismissRequest = { closeViewer() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(liveSnap.snapId, safeIndex, sessionSnaps.size) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.35f) {
                                goToPreviousSnap()
                            } else if (offset.x > size.width * 0.65f && safeIndex < sessionSnaps.lastIndex) {
                                advanceToNextSnap()
                            }
                        }
                    )
                }
                .testTag("view_once_snap_modal")
        ) {
            // Smooth Directional Transition Between Snaps (Photo & Video)
            AnimatedContent(
                targetState = liveSnap,
                contentKey = { it.snapId },
                transitionSpec = {
                    val sign = if (navigationDirection >= 0) 1 else -1
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { w -> sign * (w / 5) } +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(220))) togetherWith
                        (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { w -> -sign * (w / 5) } +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
                },
                label = "daily_snap_slide_transition",
                modifier = Modifier.fillMaxSize()
            ) { snap ->
                val snapIsVideo = PostMediaHelper.isVideoPathString(snap.mediaUrl)
                var resolvedVideoUri by remember(snap.snapId, snap.mediaUrl) {
                    mutableStateOf(
                        if (snapIsVideo && !snap.mediaUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                            snap.mediaUrl
                        } else ""
                    )
                }
                var isFirstFrameReady by remember(snap.snapId) { mutableStateOf(false) }

                LaunchedEffect(snap.snapId, snap.mediaUrl) {
                    if (snapIsVideo && snap.mediaUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                        resolvedVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, snap.mediaUrl)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (snapIsVideo && resolvedVideoUri.isNotBlank()) {
                        Media3VideoPlayer(
                            videoUri = resolvedVideoUri,
                            isPlaying = !isPaused,
                            useController = false,
                            cropToFill = false,
                            loop = true,
                            isMuted = isMuted,
                            onProgressUpdate = { posMs, durMs ->
                                if (durMs > 0L) {
                                    videoDurationMs = durMs
                                    snapProgress = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                                }
                            },
                            onFirstFrameRendered = { isFirstFrameReady = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("view_once_snap_image")
                        )
                        AnimatedVisibility(
                            visible = !isFirstFrameReady,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(200)),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else if (snapIsVideo) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("view_once_snap_image"),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        AsyncImage(
                            model = snap.mediaUrl,
                            contentDescription = snap.caption.ifBlank { snap.authorName },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("view_once_snap_image")
                        )
                    }
                }
            }

            // Pause Pill Overlay while holding finger down
            AnimatedVisibility(
                visible = isPaused,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.88f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("snap_pause_indicator")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PauseCircle,
                            contentDescription = "متوقف مؤقتاً",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "متوقف مؤقتاً",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Top Animated Segmented Progress & Author Header
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snap_viewer_segments_row"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sessionSnaps.forEachIndexed { index, _ ->
                        val segmentTarget = when {
                            index < safeIndex -> 1f
                            index == safeIndex -> animatedSnapProgress
                            else -> 0f
                        }
                        val segmentHeight by animateDpAsState(
                            targetValue = if (index == safeIndex) 4.dp else 3.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "snap_segment_height"
                        )
                        LinearProgressIndicator(
                            progress = { segmentTarget },
                            modifier = Modifier
                                .weight(1f)
                                .height(segmentHeight)
                                .clip(RoundedCornerShape(3.dp))
                                .testTag("snap_progress_segment_$index"),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.28f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        CircularSnapCornerAvatar(
                            avatarUrl = liveSnap.authorAvatar,
                            contentDescription = liveSnap.authorName,
                            ringBrush = Brush.linearGradient(listOf(Color(0xFFFF512F), Color(0xFFDD2476))),
                            modifier = Modifier.size(38.dp)
                        )
                        Column {
                            Text(
                                text = liveSnap.authorName.ifBlank { "مستخدم litpro" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${formatStoryTimeAgo(liveSnap.createdAt)} • ${strings.viewOnceSnapBadge}",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.45f),
                                    border = BorderStroke(0.5.dp, EphemeralTimerColor.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("snap_ephemeral_ttl_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HourglassBottom,
                                            contentDescription = null,
                                            tint = EphemeralTimerColor,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = if (remainingHours > 0) "${remainingHours}س" else "${remainingMins}د",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EphemeralTimerColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isVideoSnap) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("snap_audio_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = if (isMuted) "تشغيل الصوت" else "كتم الصوت",
                                    tint = Color.White
                                )
                            }
                        }
                        if (isOwnerPreview) {
                            IconButton(
                                onClick = {
                                    onDeleteMySnap(liveSnap.snapId)
                                    if (sessionSnaps.size <= 1) {
                                        onDismiss()
                                    } else if (safeIndex < sessionSnaps.lastIndex) {
                                        navigationDirection = 1
                                        currentIndex = safeIndex + 1
                                    } else {
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_my_snap_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = strings.deleteMessageBtn,
                                    tint = Color(0xFFFF6B6B)
                                )
                            }
                        }
                        IconButton(
                            onClick = { closeViewer() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_snap_viewer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.close,
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Bottom Caption + Next Button + Emoji Reaction Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (liveSnap.caption.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = liveSnap.caption,
                            fontSize = 13.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (isOwnerPreview) {
                    // Sender view: show viewer count & emoji reactions received
                    val groupedReactions = remember(liveSnap.reactions) {
                        liveSnap.reactions.values.groupingBy { it }.eachCount()
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_snap_reactions_summary")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${liveSnap.viewedByIds.size} ${strings.snapViewsCountLabel}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            if (groupedReactions.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    groupedReactions.forEach { (emoji, count) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.Black.copy(alpha = 0.45f)
                                        ) {
                                            Text(
                                                text = "$emoji $count",
                                                fontSize = 14.sp,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Viewer Emoji Reaction Bar
                    val myReaction = liveSnap.reactionFor(currentUserId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("snap_emoji_bar"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DAILY_SNAP_QUICK_EMOJIS.forEach { emoji ->
                            val isSelected = myReaction == emoji
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 1.18f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "snap_emoji_scale"
                            )
                            Surface(
                                onClick = { onReactSnap(liveSnap.snapId, emoji) },
                                shape = CircleShape,
                                color = if (isSelected) Color(0xFFFF512F).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                                border = if (isSelected) BorderStroke(1.5.dp, Color.White) else null,
                                modifier = Modifier
                                    .size(48.dp)
                                    .scale(scale)
                                    .testTag("snap_react_emoji_$emoji")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }
                        }
                    }
                }

                // Step control when author has multiple daily snaps
                if (sessionSnaps.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${safeIndex + 1} / ${sessionSnaps.size}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Button(
                            onClick = {
                                markCurrentConsumed(liveSnap.snapId)
                                if (safeIndex < sessionSnaps.lastIndex) {
                                    navigationDirection = 1
                                    currentIndex = safeIndex + 1
                                } else {
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("snap_next_button")
                        ) {
                            Icon(
                                imageVector = if (safeIndex < sessionSnaps.lastIndex) Icons.Default.Whatshot else Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (safeIndex < sessionSnaps.lastIndex) {
                                    "التالي (${safeIndex + 2} / ${sessionSnaps.size})"
                                } else {
                                    strings.close
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun saveBitmapToSnapCache(context: Context, bitmap: Bitmap): String? {
    return try {
        val dir = File(context.cacheDir, "daily_snaps_tmp").apply { mkdirs() }
        val file = File(dir, "snap_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        Uri.fromFile(file).toString()
    } catch (_: Exception) {
        null
    }
}
