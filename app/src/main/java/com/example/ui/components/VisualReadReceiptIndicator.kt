package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.*

/**
 * Visual read receipt status derived from Firestore real-time updates.
 */
enum class ReadReceiptStatus(
    val labelAr: String,
    val labelEn: String,
    val color: Color
) {
    SENDING(
        labelAr = "جاري الإرسال...",
        labelEn = "Sending...",
        color = Color(0xFF94A3B8)
    ),
    SENT(
        labelAr = "تم الإرسال (Firestore)",
        labelEn = "Sent to Firestore",
        color = Color(0xFF94A3B8)
    ),
    DELIVERED(
        labelAr = "تم التسليم",
        labelEn = "Delivered",
        color = Color(0xFFCBD5E1)
    ),
    READ(
        labelAr = "تمت القراءة",
        labelEn = "Read",
        color = Color(0xFF00E5FF) // Vibrant Electric Cyan / Blue
    ),
    BURN_PENDING(
        labelAr = "مؤقتة (حرق بعد القراءة)",
        labelEn = "Burn on Read (Unread)",
        color = Color(0xFFFB7185)
    ),
    BURNED(
        labelAr = "تم الحرق والتدمير",
        labelEn = "Burned",
        color = Color(0xFFF43F5E)
    )
}

/**
 * VisualReadReceiptIndicator
 *
 * A modern, real-time read receipt indicator for chat message bubbles that reacts
 * dynamically to Firestore real-time status updates:
 * - Single tick (✓) for Sent
 * - Double tick (✓✓) for Delivered (Gray)
 * - Double tick (✓✓) in Glowing Electric Cyan for Read (Firestore live sync)
 * - Smooth color animation and subtle bounce when transitioning to Read
 * - Clickable to reveal complete delivery & read timestamps verified by Firestore
 */
@Composable
fun VisualReadReceiptIndicator(
    isRead: Boolean,
    readAt: Long?,
    createdAt: Long,
    isMe: Boolean,
    isBurnOnRead: Boolean = false,
    isSelfDestructed: Boolean = false,
    modifier: Modifier = Modifier,
    showTimestampText: Boolean = true,
    compact: Boolean = false,
    onSimulateRead: (() -> Unit)? = null
) {
    var showDetailsDialog by remember { mutableStateOf(false) }

    val status = remember(isRead, isBurnOnRead, isSelfDestructed) {
        when {
            isSelfDestructed -> ReadReceiptStatus.BURNED
            isBurnOnRead && !isRead -> ReadReceiptStatus.BURN_PENDING
            isRead -> ReadReceiptStatus.READ
            else -> ReadReceiptStatus.DELIVERED
        }
    }

    // Animated color transition
    val animatedColor by animateColorAsState(
        targetValue = status.color,
        animationSpec = tween(durationMillis = 400),
        label = "read_receipt_color"
    )

    // Animated scale bounce when switching to READ
    val isReadTarget = isRead
    val scaleAnim = remember { Animatable(1f) }
    LaunchedEffect(isReadTarget) {
        if (isReadTarget) {
            scaleAnim.animateTo(1.25f, animationSpec = tween(150, easing = FastOutSlowInEasing))
            scaleAnim.animateTo(1.0f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }

    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val sentTimeString = remember(createdAt) { timeFormatter.format(Date(createdAt)) }
    val readTimeString = remember(readAt) { readAt?.let { timeFormatter.format(Date(it)) } }

    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                showDetailsDialog = true
            }
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .testTag("read_receipt_indicator_${if (isRead) "read" else "delivered"}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Sent Timestamp
        if (showTimestampText) {
            Text(
                text = sentTimeString,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                fontFamily = FontFamily.Monospace
            )
        }

        // Only show ticks/status for messages sent by the user (or burn status for incoming)
        if (isMe || isBurnOnRead) {
            Box(
                modifier = Modifier
                    .scale(scaleAnim.value)
                    .semantics {
                        contentDescription = "حالة استلام الرسالة: ${status.labelAr}"
                    },
                contentAlignment = Alignment.Center
            ) {
                when (status) {
                    ReadReceiptStatus.READ -> {
                        // Double Check in Glowing Cyan
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((-6).dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Read Tick 1",
                                tint = animatedColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Read Tick 2",
                                tint = animatedColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    ReadReceiptStatus.DELIVERED -> {
                        // Double Check in Soft Slate Gray
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((-6).dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Delivered Tick 1",
                                tint = animatedColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(13.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Delivered Tick 2",
                                tint = animatedColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    ReadReceiptStatus.SENT -> {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Sent Tick",
                            tint = animatedColor.copy(alpha = 0.6f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    ReadReceiptStatus.SENDING -> {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = "Sending",
                            tint = animatedColor.copy(alpha = 0.5f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    ReadReceiptStatus.BURN_PENDING -> {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = "Burn on Read",
                            tint = animatedColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    ReadReceiptStatus.BURNED -> {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Burned",
                            tint = animatedColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            // Compact "Read" micro badge or time
            if (isRead && readTimeString != null && !compact) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = animatedColor.copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, animatedColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "قُرئت $readTimeString",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = animatedColor,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                    )
                }
            }
        }
    }

    // Modal Dialog showing complete real-time delivery status info
    if (showDetailsDialog) {
        Dialog(onDismissRequest = { showDetailsDialog = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF18181B),
                border = BorderStroke(1.dp, animatedColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("read_receipt_details_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(animatedColor.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRead) Icons.Default.DoneAll else Icons.Outlined.CloudDone,
                                    contentDescription = null,
                                    tint = animatedColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "حالة استلام الرسالة",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Firestore Real-time Sync",
                                    fontSize = 11.sp,
                                    color = animatedColor
                                )
                            }
                        }

                        IconButton(
                            onClick = { showDetailsDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.Gray,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    // Status Timeline
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 1. Sent Step
                        StatusTimelineRow(
                            icon = Icons.Default.Check,
                            title = "تم الإرسال إلى السحابة",
                            subtitle = sentTimeString,
                            active = true,
                            color = Color(0xFF94A3B8)
                        )

                        // 2. Delivered Step
                        StatusTimelineRow(
                            icon = Icons.Default.DoneAll,
                            title = "تم الاستلام في جهاز الطرف الآخر",
                            subtitle = sentTimeString,
                            active = true,
                            color = Color(0xFFCBD5E1)
                        )

                        // 3. Read Step (Live Firestore)
                        StatusTimelineRow(
                            icon = Icons.Default.Visibility,
                            title = if (isRead) "تمت القراءة بنجاح" else "بانتظار قراءة المستلم...",
                            subtitle = if (isRead && readTimeString != null) "قُرئت في $readTimeString" else "تحديث فوري عبر Real-time Snapshot",
                            active = isRead,
                            color = if (isRead) animatedColor else Color.Gray.copy(alpha = 0.4f)
                        )
                    }

                    // Firestore Live Info Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                            )
                            Text(
                                text = "تتم مزامنة إشعارات القراءة لحظياً من خلال مستمع التحديثات المباشرة لـ Cloud Firestore.",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.75f),
                                lineHeight = 15.sp
                            )
                        }
                    }

                    // Simulation Helper Button (if unread and simulator callback is available)
                    if (!isRead && onSimulateRead != null) {
                        OutlinedButton(
                            onClick = {
                                onSimulateRead()
                                showDetailsDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5FF))
                        ) {
                            Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("محاكاة قراءة الطرف الآخر (Firestore Update)", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTimelineRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (active) color.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f))
                .border(1.dp, if (active) color else Color.White.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) color else Color.Gray.copy(alpha = 0.4f),
                modifier = Modifier.size(14.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) Color.White else Color.Gray
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = if (active) color else Color.Gray.copy(alpha = 0.6f)
            )
        }
    }
}

/**
 * ConversationReadReceiptBadge
 *
 * Designed for conversation preview cards in the Messages list screen.
 * Displays whether the last message was read by peer or if unread messages are waiting.
 */
@Composable
fun ConversationReadReceiptBadge(
    isLastMessageByMe: Boolean,
    isRead: Boolean,
    readAt: Long?,
    unreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    if (isLastMessageByMe) {
        Row(
            modifier = modifier
                .testTag("conversation_read_receipt_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isRead) {
                // Double check in Neon Cyan
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-5).dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Read",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Read",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = "مقروءة",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF00E5FF)
                )
            } else {
                // Delivered in muted gray
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-5).dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Delivered",
                        tint = Color.Gray,
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Delivered",
                        tint = Color.Gray,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = "تم التسليم",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }
        }
    } else if (unreadCount > 0) {
        // Unread incoming message counter badge
        Surface(
            shape = CircleShape,
            color = Color(0xFF10B981),
            modifier = modifier.testTag("unread_count_badge")
        ) {
            Text(
                text = unreadCount.toString(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * FirestoreRealtimeSyncBanner
 *
 * Visual indicator showing that Firestore real-time status listener is active.
 */
@Composable
fun FirestoreRealtimeSyncBanner(
    modifier: Modifier = Modifier,
    onSimulateAllRead: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "firestore_sync_indicator")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "sync_dot_alpha"
    )

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.75f),
        border = BorderStroke(0.5.dp, Color(0xFF00E5FF).copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("firestore_realtime_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF00E5FF).copy(alpha = dotAlpha))
                )
                Text(
                    text = "مزامنة إشعارات القراءة نشطة (Firestore Real-time)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF00E5FF)
                )
            }

            if (onSimulateAllRead != null) {
                Text(
                    text = "محاكاة قراءة الكل",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF00E5FF).copy(alpha = 0.2f))
                        .clickable { onSimulateAllRead() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
