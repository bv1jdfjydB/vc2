package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import coil.compose.AsyncImage
import com.example.data.local.entities.StoryEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EphemeralTimerColor
import com.example.ui.theme.LiveGreen
import kotlinx.coroutines.delay

/**
 * Ephemeral media item model supporting both video and image stories with 24-hour expiration TTL.
 */
data class ProfileEphemeralStory(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val mediaUrl: String,
    val mediaType: EphemeralMediaType, // IMAGE or VIDEO
    val caption: String,
    val isBusiness: Boolean,
    val createdAt: Long,
    val expiresAt: Long,
    val locationBadge: String = "الجزائر",
    val audioTrackName: String = "صوت الستوري الأصلي",
    val initialLikes: Int = 18,
    val initialViews: Int = 142
)

enum class EphemeralMediaType {
    IMAGE,
    VIDEO
}

/**
 * Default ephemeral stories for user profiles showcasing ephemeral images & simulated video clips.
 */
fun generateDefaultProfileStories(
    userId: String,
    userName: String,
    userAvatar: String,
    isBusinessUser: Boolean = false
): List<ProfileEphemeralStory> {
    val now = System.currentTimeMillis()
    return listOf(
        ProfileEphemeralStory(
            id = "story_ephem_1",
            authorId = userId,
            authorName = userName,
            authorAvatar = userAvatar.ifBlank { "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d" },
            mediaUrl = "https://images.unsplash.com/photo-1541888946425-d0fbb18086f6",
            mediaType = EphemeralMediaType.IMAGE,
            caption = "تحديث من موقع العمل بالورشة اليوم. تقدم ملحوظ في تسليم المشروع قبل الموعد!",
            isBusiness = isBusinessUser,
            createdAt = now - (2 * 3600 * 1000L),
            expiresAt = now + (22 * 3600 * 1000L),
            locationBadge = "الجزائر (16) - حيدرة",
            audioTrackName = "ورشة العمل المباشرة",
            initialLikes = 34,
            initialViews = 245
        ),
        ProfileEphemeralStory(
            id = "story_ephem_2",
            authorId = userId,
            authorName = userName,
            authorAvatar = userAvatar.ifBlank { "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d" },
            mediaUrl = "https://images.unsplash.com/photo-1621905251189-08b45d6a269e",
            mediaType = EphemeralMediaType.VIDEO,
            caption = "فيديو حصري: اختبار تيار الأحمال ونظام الأمان الذكي قبل الإغلاق النهائي.",
            isBusiness = isBusinessUser,
            createdAt = now - (6 * 3600 * 1000L),
            expiresAt = now + (18 * 3600 * 1000L),
            locationBadge = "باب الزوار",
            audioTrackName = "موسيقى تقنية",
            initialLikes = 58,
            initialViews = 412
        ),
        ProfileEphemeralStory(
            id = "story_ephem_3",
            authorId = userId,
            authorName = userName,
            authorAvatar = userAvatar.ifBlank { "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d" },
            mediaUrl = "https://images.unsplash.com/photo-1513694203232-719a280e022f",
            mediaType = EphemeralMediaType.IMAGE,
            caption = "جلسة تصميم الديكور الداخلي مع الزبون. ما رأيكم في درجات الإضاءة الدافئة؟",
            isBusiness = isBusinessUser,
            createdAt = now - (14 * 3600 * 1000L),
            expiresAt = now + (10 * 3600 * 1000L),
            locationBadge = "البليدة (09)",
            audioTrackName = "موسيقى هادئة",
            initialLikes = 92,
            initialViews = 620
        ),
        ProfileEphemeralStory(
            id = "story_ephem_4",
            authorId = userId,
            authorName = userName,
            authorAvatar = userAvatar.ifBlank { "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d" },
            mediaUrl = "https://images.unsplash.com/photo-1581092160607-ee22621dd758",
            mediaType = EphemeralMediaType.VIDEO,
            caption = "كواليس العمل اليومية - التنسيق مع فريق الترصيص والتدفئة المركزية.",
            isBusiness = isBusinessUser,
            createdAt = now - (20 * 3600 * 1000L),
            expiresAt = now + (4 * 3600 * 1000L),
            locationBadge = "وهران (31)",
            audioTrackName = "أصوات الورشة الأصلية",
            initialLikes = 115,
            initialViews = 780
        )
    )
}

/**
 * Swipeable Vertical Stories Component for User Profiles.
 * Enables users to swipe vertically between ephemeral stories (photos & videos)
 * with a live 24-hour expiration countdown, auto-advance, paused hold, reactions, and reply flow.
 */
@Composable
fun SwipeableVerticalStoriesViewer(
    stories: List<ProfileEphemeralStory>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
    onDeleteStory: (String) -> Unit = {},
    onReplyStory: (ProfileEphemeralStory, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    if (stories.isEmpty()) {
        onDismiss()
        return
    }

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, stories.size - 1),
        pageCount = { stories.size }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("vertical_stories_viewer_pager")
    ) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { index -> stories[index].id }
        ) { pageIndex ->
            val story = stories[pageIndex]
            val isCurrentPage = pagerState.currentPage == pageIndex

            SingleVerticalStoryPage(
                story = story,
                isActive = isCurrentPage,
                onClose = onDismiss,
                onNextStory = {
                    if (pageIndex < stories.size - 1) {
                        // next page
                    } else {
                        onDismiss()
                    }
                },
                onDeleteStory = { onDeleteStory(story.id) },
                onReplyStory = { text -> onReplyStory(story, text) }
            )
        }

        // Swipe down / Close button at top corner
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .align(Alignment.TopEnd)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "إغلاق الستوري",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        // Vertical Swipe Indicator Hint at right edge
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "اسحب\nللأعلى",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                lineHeight = 11.sp
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Individual Page in the Vertical Stories Carousel.
 */
@Composable
private fun SingleVerticalStoryPage(
    story: ProfileEphemeralStory,
    isActive: Boolean,
    onClose: () -> Unit,
    onNextStory: () -> Unit,
    onDeleteStory: () -> Unit,
    onReplyStory: (String) -> Unit
) {
    val context = LocalContext.current
    var isPaused by remember { mutableStateOf(false) }
    var progress by remember(isActive, story.id) { mutableFloatStateOf(0f) }
    var videoReportedDurationMs by remember(story.id) { mutableLongStateOf(0L) }
    var isLiked by remember { mutableStateOf(false) }
    var likesCount by remember { mutableIntStateOf(story.initialLikes) }
    var showHeartAnimation by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    // Live remaining countdown ticker
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(story.id) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    val remainingMillis = (story.expiresAt - currentTimeMillis).coerceAtLeast(0L)
    val isExpired = remainingMillis <= 0L
    val remainingHours = remainingMillis / (3600 * 1000L)
    val remainingMinutes = (remainingMillis % (3600 * 1000L)) / (60 * 1000L)
    val remainingSeconds = (remainingMillis % (60 * 1000L)) / 1000L

    // Heart pop-up animation on double-tap
    val heartScale by animateFloatAsState(
        targetValue = if (showHeartAnimation) 1.5f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "heartScale"
    )

    // Smooth frame-paced auto-progress (fallback when not driven directly by Media3 video duration)
    LaunchedEffect(isActive, isPaused, isExpired, story.mediaType, videoReportedDurationMs) {
        val videoHandlesProgress = story.mediaType == EphemeralMediaType.VIDEO && videoReportedDurationMs > 0L
        if (isActive && !isPaused && !isExpired && !videoHandlesProgress) {
            val stepMs = 35L
            val delta = stepMs / 7_000f
            while (progress < 1f && isActive && !isPaused && !isExpired) {
                delay(stepMs)
                progress = (progress + delta).coerceAtMost(1f)
            }
            if (progress >= 1f) {
                onNextStory()
            }
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = if (isExpired) 0f else progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 70, easing = LinearEasing),
        label = "vertical_story_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isActive) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onDoubleTap = {
                        if (!isLiked) {
                            isLiked = true
                            likesCount += 1
                        }
                        showHeartAnimation = true
                    },
                    onTap = {
                        // tap right or left
                    }
                )
            }
    ) {
        // 1. Ephemeral Media with Smooth Active/Expired Transition
        AnimatedContent(
            targetState = isExpired,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            },
            label = "vertical_story_expiry_transition",
            modifier = Modifier.fillMaxSize()
        ) { expiredState ->
            if (!expiredState) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (story.mediaType == EphemeralMediaType.VIDEO && story.mediaUrl.isNotBlank()) {
                        var resolvedVideoUri by remember(story.id, story.mediaUrl) {
                            mutableStateOf(
                                if (!story.mediaUrl.startsWith(com.example.util.PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                                    story.mediaUrl
                                } else ""
                            )
                        }
                        var isFirstFrameReady by remember(story.id) { mutableStateOf(false) }

                        LaunchedEffect(story.id, story.mediaUrl) {
                            if (story.mediaUrl.startsWith(com.example.util.PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                                resolvedVideoUri = com.example.util.PostMediaHelper.resolvePlayableVideoUri(context, story.mediaUrl)
                            }
                        }

                        if (resolvedVideoUri.isNotBlank()) {
                            Media3VideoPlayer(
                                videoUri = resolvedVideoUri,
                                isPlaying = isActive && !isPaused,
                                useController = false,
                                cropToFill = true,
                                loop = false,
                                onProgressUpdate = { posMs, durMs ->
                                    if (durMs > 0L) {
                                        videoReportedDurationMs = durMs
                                        val fraction = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                                        progress = fraction
                                        if (fraction >= 0.985f && isActive && !isPaused) {
                                            onNextStory()
                                        }
                                    }
                                },
                                onFirstFrameRendered = { isFirstFrameReady = true },
                                modifier = Modifier.fillMaxSize()
                            )
                            AnimatedVisibility(
                                visible = !isFirstFrameReady,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(200)),
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                            }
                        } else {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    } else {
                        AsyncImage(
                            model = story.mediaUrl,
                            contentDescription = story.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Animated Pause Pill when user holds finger down
                    AnimatedVisibility(
                        visible = isPaused,
                        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.88f),
                        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.88f),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PauseCircle,
                                    contentDescription = "تم الإيقاف مؤقتاً",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "تم الإيقاف مؤقتاً",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                // Expired 24h overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF450A0A),
                                    Color(0xFF18181B),
                                    Color(0xFF000000)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE11D48).copy(alpha = 0.2f))
                                .border(2.dp, Color(0xFFE11D48), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = null,
                                tint = Color(0xFFF43F5E),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Text(
                            text = "انتهت صلاحية هذا المحتوى المؤقت",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "تمت إزالة وسائط الستوري تلقائياً بعد مرور 24 ساعة للحفاظ على الخصوصية والمساحة.",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onClose,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text("الرجوع للملف الشخصي")
                        }
                    }
                }
            }
        }

        // Dark Gradients for contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.65f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.4f),
                            Color.Black.copy(alpha = 0.92f)
                        ),
                        startY = 0f,
                        endY = Float.POSITIVE_INFINITY
                    )
                )
        )

        // Double-tap Big Heart Pop
        if (heartScale > 0.05f) {
            LaunchedEffect(showHeartAnimation) {
                if (showHeartAnimation) {
                    delay(750)
                    showHeartAnimation = false
                }
            }
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF2D55),
                    modifier = Modifier.size(100.dp * heartScale)
                )
            }
        }

        // ==========================================
        // TOP SECTION: PROGRESS & AUTHOR & 24H TTL
        // ==========================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // Smooth animated progress bar
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = if (isExpired) Color(0xFFF43F5E) else Color.White,
                trackColor = Color.White.copy(alpha = 0.25f)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Author Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (story.authorAvatar.isNotBlank()) {
                        AsyncImage(
                            model = story.authorAvatar,
                            contentDescription = story.authorName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (story.isBusiness) AmberGold else LiveGreen, CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFCBD5E1))
                                .border(2.dp, if (story.isBusiness) AmberGold else LiveGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = story.authorName,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = story.authorName,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            if (story.isBusiness) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = AmberGold
                                ) {
                                    Text(
                                        text = "BUSINESS",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.Black,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        // Location & Live Media Type
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = story.locationBadge,
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                            Text("•", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp)
                            Text(
                                text = if (story.mediaType == EphemeralMediaType.VIDEO) "فيديو مؤقت" else "صورة",
                                color = EmeraldPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Delete or Options button
                IconButton(
                    onClick = {
                        onDeleteStory()
                        Toast.makeText(context, "تم حذف الستوري المؤقتة", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "خيارات الستوري",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Ephemeral 24H TTL Pill Badge
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isExpired) Color(0xFFE11D48).copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, if (isExpired) Color(0xFFF43F5E) else EphemeralTimerColor.copy(alpha = 0.6f)),
                modifier = Modifier.align(Alignment.Start)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isExpired) Icons.Filled.Lock else Icons.Default.HourglassBottom,
                        contentDescription = null,
                        tint = if (isExpired) Color(0xFFF43F5E) else EphemeralTimerColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isExpired) "انتهت الصلاحية (24 ساعة)" else "مؤقت 24H: متبقي ${remainingHours}س ${remainingMinutes}د ${remainingSeconds}ث",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isExpired) Color(0xFFF43F5E) else EphemeralTimerColor
                    )
                }
            }
        }

        // ==========================================
        // BOTTOM SECTION: CAPTION, STATS, ACTIONS
        // ==========================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Caption Box
            if (story.caption.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.4f),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = story.caption,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Audio track tag
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = story.audioTrackName,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${story.initialViews} مشاهدة",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )
            }

            // Reply & Reaction Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("أرسل ردك على الستوري...", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.5f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedContainerColor = Color.White.copy(alpha = 0.12f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.12f)
                    ),
                    trailingIcon = {
                        if (replyText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    onReplyStory(replyText)
                                    Toast.makeText(context, "تم إرسال ردك الخاص على الستوري", Toast.LENGTH_SHORT).show()
                                    replyText = ""
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = EmeraldPrimary)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                // Like / Heart button
                IconButton(
                    onClick = {
                        isLiked = !isLiked
                        likesCount += if (isLiked) 1 else -1
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "إعجاب",
                        tint = if (isLiked) Color(0xFFFF2D55) else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Share button
                IconButton(
                    onClick = {
                        Toast.makeText(context, "تم نسخ رابط الستوري المؤقتة", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "مشاركة",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
