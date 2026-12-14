package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

/**
 * ExpiryUrgency Tier based on 24-hour remaining lifespan
 */
enum class ExpiryUrgency(
    val primaryColor: Color,
    val secondaryColor: Color,
    val labelAr: String,
    val labelEn: String
) {
    FRESH(
        primaryColor = Color(0xFF10B981), // Neon Emerald
        secondaryColor = Color(0xFF06B6D4), // Cyan
        labelAr = "حديثة (نشطة)",
        labelEn = "Fresh (Active)"
    ),
    MODERATE(
        primaryColor = Color(0xFF6366F1), // Indigo
        secondaryColor = Color(0xFF8B5CF6), // Violet
        labelAr = "منتصف الصلاحية",
        labelEn = "Mid Lifecycle"
    ),
    EXPIRING_SOON(
        primaryColor = Color(0xFFF59E0B), // Amber Gold
        secondaryColor = Color(0xFFFB923C), // Warm Orange
        labelAr = "تنتهي قريباً",
        labelEn = "Expiring Today"
    ),
    CRITICAL(
        primaryColor = Color(0xFFEF4444), // Coral Red
        secondaryColor = Color(0xFFF43F5E), // Rose
        labelAr = "حذف وشيك!",
        labelEn = "Purging Soon!"
    );

    companion object {
        fun fromRemainingHours(hours: Long): ExpiryUrgency {
            return when {
                hours >= 12 -> FRESH
                hours >= 4 -> MODERATE
                hours >= 1 -> EXPIRING_SOON
                else -> CRITICAL
            }
        }
    }
}

/**
 * EphemeralExpiryProgressIndicator
 *
 * A specialized, high-fidelity visual progress indicator designed specifically for
 * 24-hour ephemeral messages. Features:
 * - Real-time live countdown ticker (ticking every second).
 * - Segmented 24-hour lifecycle timeline (4 quarters: 6h, 12h, 18h, 24h).
 * - Dynamic color gradient shifting from Emerald (fresh) to Amber (warning) to Rose Red (critical).
 * - Animated glowing bead indicating exact current time along the 24h track.
 * - Circular micro-dial or compact bar mode.
 * - Tap-to-expand ephemeral transparency details (time sent, exact purge time, security guarantee).
 */
@Composable
fun EphemeralExpiryProgressIndicator(
    createdAt: Long,
    expiresAt: Long,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onSelfDestruct: (() -> Unit)? = null
) {
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isExpanded by remember { mutableStateOf(false) }

    // Live clock ticker updates every second to visually illustrate the countdown
    LaunchedEffect(expiresAt) {
        while (true) {
            currentTime = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val totalDurationMillis = remember(createdAt, expiresAt) {
        (expiresAt - createdAt).coerceAtLeast(1000L)
    }
    val remainingMillis = (expiresAt - currentTime).coerceAtLeast(0L)
    val progress = (remainingMillis.toFloat() / totalDurationMillis).coerceIn(0f, 1f)

    val remainingHours = remainingMillis / (3600 * 1000L)
    val remainingMins = (remainingMillis % (3600 * 1000L)) / (60 * 1000L)
    val remainingSecs = (remainingMillis % (60 * 1000L)) / 1000L

    val urgency = remember(remainingHours) {
        ExpiryUrgency.fromRemainingHours(remainingHours)
    }

    // Animated colors and pulse
    val animatedPrimaryColor by animateColorAsState(
        targetValue = urgency.primaryColor,
        animationSpec = tween(500),
        label = "expiry_primary_color"
    )
    val animatedSecondaryColor by animateColorAsState(
        targetValue = urgency.secondaryColor,
        animationSpec = tween(500),
        label = "expiry_secondary_color"
    )

    // Pulse animation for critical urgency (< 1 hour remaining)
    val infiniteTransition = rememberInfiniteTransition(label = "ephemeral_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = if (urgency == ExpiryUrgency.CRITICAL) 0.92f else 1f,
        targetValue = if (urgency == ExpiryUrgency.CRITICAL) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ephemeral_expiry_indicator")
            .semantics {
                contentDescription = "مؤشر صلاحية الرسالة: باقي ${remainingHours} ساعة و ${remainingMins} دقيقة من أصل 24 ساعة."
            }
    ) {
        // Main Visual Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) {
                    isExpanded = !isExpanded
                }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Segmented 24-Hour Progress Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                ) {
                    val width = size.width
                    val height = size.height

                    // 1. Background Inactive Track
                    drawRoundRect(
                        color = Color.Gray.copy(alpha = 0.22f),
                        size = Size(width, height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(height / 2, height / 2)
                    )

                    // 2. Active Progress Fill (Gradient)
                    val activeWidth = width * progress
                    if (activeWidth > 0) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(animatedSecondaryColor, animatedPrimaryColor)
                            ),
                            size = Size(activeWidth, height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(height / 2, height / 2)
                        )

                        // 3. Glowing Bead at head of progress
                        drawCircle(
                            color = Color.White,
                            radius = (height / 2) + 1.dp.toPx(),
                            center = Offset(activeWidth.coerceIn(height / 2, width - height / 2), height / 2)
                        )
                    }

                    // 4. Subtle 6-hour segment divider tick lines (6h, 12h, 18h)
                    val quarterWidth = width / 4f
                    for (i in 1..3) {
                        val tickX = quarterWidth * i
                        drawLine(
                            color = Color.Black.copy(alpha = 0.35f),
                            start = Offset(tickX, 0f),
                            end = Offset(tickX, height),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }
                }

                // Sub-scale labels showing 24h lifecycle marks (24h -> 18h -> 12h -> 6h -> 0h)
                if (!compact) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("24h", fontSize = 9.sp, color = Color.Gray.copy(alpha = 0.6f), fontFamily = FontFamily.Monospace)
                        Text("18h", fontSize = 9.sp, color = Color.Gray.copy(alpha = 0.5f), fontFamily = FontFamily.Monospace)
                        Text("12h", fontSize = 9.sp, color = Color.Gray.copy(alpha = 0.5f), fontFamily = FontFamily.Monospace)
                        Text("6h", fontSize = 9.sp, color = Color.Gray.copy(alpha = 0.5f), fontFamily = FontFamily.Monospace)
                        Text("0h", fontSize = 9.sp, color = animatedPrimaryColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Ephemeral Info Row: Time countdown, 24h badge, and urgency chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Urgency & Live Countdown
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.scale(if (urgency == ExpiryUrgency.CRITICAL) pulseScale else 1f)
            ) {
                // Animated hourglass or timer icon
                Icon(
                    imageVector = when (urgency) {
                        ExpiryUrgency.CRITICAL -> Icons.Filled.LocalFireDepartment
                        ExpiryUrgency.EXPIRING_SOON -> Icons.Outlined.HourglassBottom
                        ExpiryUrgency.MODERATE -> Icons.Outlined.Timelapse
                        ExpiryUrgency.FRESH -> Icons.Outlined.HourglassTop
                    },
                    contentDescription = "Ephemeral Timer",
                    tint = animatedPrimaryColor,
                    modifier = Modifier.size(13.dp)
                )

                // Human-Readable Countdown Text
                val countdownFormatted = if (remainingHours > 0) {
                    "${remainingHours}h ${remainingMins}m left"
                } else {
                    String.format(Locale.getDefault(), "%02d:%02d left", remainingMins, remainingSecs)
                }

                Text(
                    text = countdownFormatted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = animatedPrimaryColor
                )

                // Percentage Pill
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = animatedPrimaryColor.copy(alpha = 0.15f),
                    border = BorderStroke(0.5.dp, animatedPrimaryColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = animatedPrimaryColor,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            // Right side: 24h TTL Indicator & Expand toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
                    modifier = Modifier.clickable { isExpanded = !isExpanded }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "24h TTL",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.Info,
                            contentDescription = "Details",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                // Immediate self-destruct action if provided
                if (onSelfDestruct != null) {
                    IconButton(
                        onClick = onSelfDestruct,
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("ephemeral_self_destruct_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Delete Now",
                            tint = Color.Gray,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Expandable Detailed Lifespan Card
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
            val sentTimeStr = remember(createdAt) { timeFormatter.format(Date(createdAt)) }
            val expiryTimeStr = remember(expiresAt) { timeFormatter.format(Date(expiresAt)) }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, animatedPrimaryColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("ephemeral_detail_card")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = animatedPrimaryColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "دورة حياة الرسالة (24 ساعة)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Text(
                            text = urgency.labelAr,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = animatedPrimaryColor
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), thickness = 0.5.dp)

                    // Timestamps Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("أُرسلت عند", fontSize = 10.sp, color = Color.Gray)
                            Text(sentTimeStr, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("المدة الكلية", fontSize = 10.sp, color = Color.Gray)
                            Text("24 ساعة", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text("الحذف التلقائي", fontSize = 10.sp, color = Color.Gray)
                            Text(expiryTimeStr, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = animatedPrimaryColor)
                        }
                    }

                    Text(
                        text = "يتم حذف نص ومرفقات هذه الرسالة نهائياً وتلقائياً من قاعدة البيانات والخادم بمجرد انقضاء الـ 24 ساعة.",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.7f),
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}

/**
 * CircularExpiryGauge
 *
 * A compact radial circular indicator ideal for list items, profile badges,
 * or chat header summaries showing the remaining fraction of the 24-hour cycle.
 */
@Composable
fun CircularExpiryGauge(
    createdAt: Long,
    expiresAt: Long,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    strokeWidth: Dp = 3.dp
) {
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(expiresAt) {
        while (true) {
            currentTime = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val totalDurationMillis = remember(createdAt, expiresAt) {
        (expiresAt - createdAt).coerceAtLeast(1000L)
    }
    val remainingMillis = (expiresAt - currentTime).coerceAtLeast(0L)
    val progress = (remainingMillis.toFloat() / totalDurationMillis).coerceIn(0f, 1f)
    val remainingHours = remainingMillis / (3600 * 1000L)
    val urgency = remember(remainingHours) { ExpiryUrgency.fromRemainingHours(remainingHours) }

    Box(
        modifier = modifier
            .size(size)
            .testTag("circular_expiry_gauge"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = this.size.minDimension
            val radius = diameter / 2f
            val pxStroke = strokeWidth.toPx()

            // Inactive Track
            drawCircle(
                color = Color.White.copy(alpha = 0.15f),
                radius = radius - pxStroke / 2f,
                style = Stroke(width = pxStroke)
            )

            // Active Sweep Arc
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(urgency.secondaryColor, urgency.primaryColor)
                ),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = pxStroke, cap = StrokeCap.Round),
                size = Size(diameter - pxStroke, diameter - pxStroke),
                topLeft = Offset(pxStroke / 2f, pxStroke / 2f)
            )
        }

        // Center Content: Hour digit or hourglass
        if (remainingHours > 0) {
            Text(
                text = "${remainingHours}h",
                fontSize = (size.value * 0.32f).sp,
                fontWeight = FontWeight.Black,
                color = urgency.primaryColor
            )
        } else {
            Icon(
                imageVector = Icons.Default.Whatshot,
                contentDescription = null,
                tint = urgency.primaryColor,
                modifier = Modifier.size((size.value * 0.5f).dp)
            )
        }
    }
}

/**
 * EphemeralChatSessionBanner
 *
 * Prominent session banner at the top of an ephemeral conversation highlighting
 * that all messages in this room adhere to the 24-hour expiration policy.
 */
@Composable
fun EphemeralChatSessionBanner(
    modifier: Modifier = Modifier,
    onCleanUpNow: () -> Unit = {}
) {
    val infiniteTransition = rememberInfiniteTransition(label = "banner_indicator")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse),
        label = "dot_alpha"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF141416).copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ephemeral_session_banner")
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Pulsing Green / Cyan dot
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981).copy(alpha = dotAlpha))
                )

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "محادثة مشفرة مؤقتة (24h Ephemeral)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = "جميع الرسائل تُحذف تلقائياً بعد 24 ساعة من وصولها.",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }

            // Quick Purge Button
            TextButton(
                onClick = onCleanUpNow,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "تنظيف",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
