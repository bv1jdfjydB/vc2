package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.SocialPostEntity
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.VoiceMessagePlayerManager
import kotlinx.coroutines.delay

@Composable
fun VoicePostCard(
    post: SocialPostEntity,
    onLike: () -> Unit,
    onOpenVoiceComments: () -> Unit,
    onShare: () -> Unit,
    playerManager: VoiceMessagePlayerManager? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ownedPlayerManager = remember(context, playerManager) {
        if (playerManager == null) VoiceMessagePlayerManager(context) else null
    }
    if (ownedPlayerManager != null) {
        DisposableEffect(ownedPlayerManager) {
            onDispose { ownedPlayerManager.release() }
        }
    }
    val activeManager = playerManager ?: ownedPlayerManager!!

    val activeMessageId by activeManager.activeMessageId.collectAsState()
    val globalIsPlaying by activeManager.isPlaying.collectAsState()
    val globalPositionMs by activeManager.currentPositionMs.collectAsState()
    val globalDurationMs by activeManager.totalDurationMs.collectAsState()
    val playbackSpeed by activeManager.playbackSpeed.collectAsState()
    val playbackError by activeManager.playbackError.collectAsState()

    val isCurrentPost = activeMessageId == post.id
    val isPlaying = isCurrentPost && globalIsPlaying
    val fallbackDurationMs = (if (post.voiceDurationSeconds > 0) post.voiceDurationSeconds else 1) * 1000L
    val totalDurationMs = if (isCurrentPost && globalDurationMs > 0L) globalDurationMs else fallbackDurationMs
    val currentPositionMs = if (isCurrentPost) globalPositionMs.coerceIn(0L, totalDurationMs.coerceAtLeast(1L)) else 0L
    val hasAudioSource = post.audioUrl.isNotBlank()

    if (ownedPlayerManager != null) {
        LaunchedEffect(isCurrentPost, isPlaying) {
            while (isCurrentPost && isPlaying) {
                ownedPlayerManager.refreshProgress()
                delay(120L)
            }
        }
    }

    val currentSeconds = (currentPositionMs / 1000L).toInt()
    val totalSeconds = (totalDurationMs / 1000L).toInt().coerceAtLeast(post.voiceDurationSeconds)
    val progressFraction = if (totalDurationMs > 0L) {
        (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val isDark = LocalIsDarkTheme.current
    val cardBgColor = if (isDark) Color(0xFF18181B) else Color.White
    val cardBorderColor = if (isDark) Color(0xFF2E2E32) else Color(0xFFE4E4E7)
    val cardTextColor = if (isDark) Color.White else Color(0xFF09090B)
    val cardSecondaryTextColor = if (isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
    val cardMutedTextColor = if (isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)

    fun formatMmSs(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBgColor,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_post_card_${post.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "منشور صوتي",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(post.authorName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cardTextColor)
                            Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF0095F6), modifier = Modifier.size(15.dp))
                        }
                        Text(post.wilaya, fontSize = 11.sp, color = cardMutedTextColor)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Text(
                            text = "منشور صوتي",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = post.content,
                fontSize = 14.sp,
                color = cardSecondaryTextColor,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFF4F4F5),
                border = BorderStroke(1.dp, cardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (hasAudioSource) {
                                    activeManager.togglePlayPause(
                                        messageId = post.id,
                                        audioUrl = post.audioUrl,
                                        fallbackDurationMs = fallbackDurationMs
                                    )
                                }
                            },
                            enabled = hasAudioSource,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasAudioSource) MaterialTheme.colorScheme.primary
                                    else cardMutedTextColor.copy(alpha = 0.35f)
                                )
                                .testTag("voice_post_play_button_${post.id}")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل المقطع الصوتي",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(24) { index ->
                                    val barPos = index.toFloat() / 24f
                                    val isActive = hasAudioSource && barPos <= progressFraction
                                    val baseHeight = 8 + ((index * 7 + post.id.hashCode().let { kotlin.math.abs(it) }) % 18)
                                    val barHeight = (if (isPlaying) baseHeight + 4 else baseHeight).dp
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(barHeight)
                                            .clip(CircleShape)
                                            .background(
                                                if (isActive) MaterialTheme.colorScheme.primary
                                                else cardMutedTextColor.copy(alpha = 0.35f)
                                            )
                                    )
                                }
                            }

                            if (hasAudioSource) {
                                Slider(
                                    value = progressFraction,
                                    onValueChange = { fraction ->
                                        if (isCurrentPost && totalDurationMs > 0L) {
                                            activeManager.seekTo(post.id, (fraction * totalDurationMs).toLong())
                                        }
                                    },
                                    enabled = isCurrentPost,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp)
                                )
                            } else {
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatMmSs(currentSeconds),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (hasAudioSource) {
                                    TextButton(
                                        onClick = { activeManager.cycleSpeed() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 32.dp)
                                    ) {
                                        val speedLabel = when (playbackSpeed) {
                                            1.5f -> "1.5x"
                                            2.0f -> "2x"
                                            else -> "1x"
                                        }
                                        Text(
                                            text = speedLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = formatMmSs(totalSeconds),
                                    fontSize = 11.sp,
                                    color = cardMutedTextColor
                                )
                            }
                        }
                    }

                    if (!hasAudioSource) {
                        Text(
                            text = "ملف الصوت غير متوفر لهذا المنشور",
                            fontSize = 11.sp,
                            color = cardMutedTextColor,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    } else if (isCurrentPost && !playbackError.isNullOrBlank()) {
                        Text(
                            text = playbackError!!,
                            fontSize = 11.sp,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onLike() }
                        .padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = if (post.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "إعجاب",
                        tint = if (post.isLiked) Color(0xFFEF4444) else cardTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${post.likesCount}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cardTextColor)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onOpenVoiceComments() }
                        .padding(horizontal = 6.dp)
                        .testTag("voice_post_comments_button_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "التعليقات",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "التعليقات (${post.commentsCount})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "مشاركة",
                        tint = cardTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
