package com.example.ui.components

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.local.entities.StoryEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EphemeralTimerColor
import com.example.ui.theme.IndigoAccent
import com.example.util.PostMediaHelper
import kotlinx.coroutines.delay

@Composable
fun FullScreenStoryViewer(
    stories: List<StoryEntity>,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
    onDeleteStory: (storyId: String) -> Unit = {},
    onReplyStory: (story: StoryEntity, message: String) -> Unit = { _, _ -> },
    onStoryViewed: (storyId: String) -> Unit = {}
) {
    val groupedAuthors = remember(stories) {
        groupStoriesByAuthor(
            stories = stories,
            nowMillis = Long.MIN_VALUE // preserve even just-expired story briefly so expired overlay works cleanly
        ).ifEmpty {
            stories.groupBy { it.authorId.ifBlank { it.authorName.ifBlank { it.id } } }
                .values
                .map { group ->
                    val chronological = group.sortedBy { it.createdAt }
                    val latest = chronological.last()
                    UserStoryGroup(
                        authorId = latest.authorId.ifBlank { latest.authorName },
                        authorName = latest.authorName.ifBlank { "مستخدم" },
                        authorAvatar = latest.authorAvatar,
                        stories = chronological,
                        latestCreatedAt = chronological.maxOf { it.createdAt },
                        allViewed = false
                    )
                }
        }
    }

    val initialStory = stories.getOrNull(initialIndex)
    val initialGroupIdx = remember(groupedAuthors, initialIndex) {
        if (initialStory == null) 0
        else groupedAuthors.indexOfFirst { grp -> grp.stories.any { it.id == initialStory.id } }
            .takeIf { it >= 0 } ?: 0
    }
    val initialInnerIdx = remember(groupedAuthors, initialIndex) {
        val grp = groupedAuthors.getOrNull(initialGroupIdx)
        if (grp == null || initialStory == null) 0
        else grp.stories.indexOfFirst { it.id == initialStory.id }.takeIf { it >= 0 } ?: 0
    }

    var currentGroupIndex by remember(initialGroupIdx) { mutableIntStateOf(initialGroupIdx) }
    var currentStoryIndex by remember(initialGroupIdx, initialInnerIdx) { mutableIntStateOf(initialInnerIdx) }
    var navigationDirection by remember { mutableIntStateOf(1) }

    val currentGroup = groupedAuthors.getOrNull(currentGroupIndex)
    val groupStories = currentGroup?.stories.orEmpty()
    val currentStory = groupStories.getOrNull(currentStoryIndex) ?: run {
        onDismiss()
        return
    }

    fun advanceStory() {
        navigationDirection = 1
        if (currentStoryIndex < groupStories.size - 1) {
            currentStoryIndex++
        } else if (currentGroupIndex < groupedAuthors.size - 1) {
            currentGroupIndex++
            currentStoryIndex = 0
        } else {
            onDismiss()
        }
    }

    fun previousStory() {
        navigationDirection = -1
        if (currentStoryIndex > 0) {
            currentStoryIndex--
        } else if (currentGroupIndex > 0) {
            val prevGroup = groupedAuthors[currentGroupIndex - 1]
            currentGroupIndex--
            currentStoryIndex = (prevGroup.stories.size - 1).coerceAtLeast(0)
        }
    }

    LaunchedEffect(currentStory.id) {
        onStoryViewed(currentStory.id)
    }

    val context = LocalContext.current
    var progress by remember(currentStory.id) { mutableFloatStateOf(0f) }
    var videoReportedDurationMs by remember(currentStory.id) { mutableLongStateOf(0L) }
    var isLiked by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var storyAudioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isAudioReadyPlaying by remember { mutableStateOf(false) }

    val isVideoStory = remember(currentStory.mediaUrl) {
        PostMediaHelper.isVideoPathString(currentStory.mediaUrl)
    }
    val activeFilter = remember(currentStory.filterId) { StoryFilter.fromId(currentStory.filterId) }
    val activeFontStyle = remember(currentStory.fontStyleId) { StoryFontStyle.fromId(currentStory.fontStyleId) }
    val activeColorFilter = remember(activeFilter) { activeFilter.toComposeColorFilter() }
    val activeOverlayBrush = remember(activeFilter) { activeFilter.overlayBrush() }
    val isAudioPlayableOnDevice = remember(currentStory.musicUri) {
        StoryMediaHelper.isPlayableAudioSource(currentStory.musicUri)
    }
    var storyCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    var storyMusicWidgetSize by remember { mutableStateOf(IntSize.Zero) }

    // Lifecycle-safe audio playback for the active story's song
    DisposableEffect(currentStory.id, isAudioPlayableOnDevice) {
        var player: MediaPlayer? = null
        isAudioReadyPlaying = false
        if (isAudioPlayableOnDevice && !isMuted) {
            player = StoryMediaHelper.startStoryAudioPlayer(
                context = context,
                uriOrPath = currentStory.musicUri,
                startMs = currentStory.musicStartMs,
                onPrepared = { isAudioReadyPlaying = true }
            )
            storyAudioPlayer = player
        }
        onDispose {
            isAudioReadyPlaying = false
            try {
                player?.stop()
            } catch (_: Exception) {
            }
            try {
                player?.release()
            } catch (_: Exception) {
            }
            if (storyAudioPlayer === player) {
                storyAudioPlayer = null
            }
        }
    }

    // Real-time ticking timestamp for elapsed time since posted and 24h TTL
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(currentStory.id) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    val remainingTtlMs = (currentStory.expiresAt - currentTimeMillis).coerceAtLeast(0L)
    val isExpired = remainingTtlMs <= 0L
    val postedAgoText = formatStoryTimeAgo(currentStory.createdAt, currentTimeMillis)
    val remainingHours = remainingTtlMs / (3600 * 1000L)
    val remainingMinutes = (remainingTtlMs % (3600 * 1000L)) / (60 * 1000L)

    // Frame-paced auto progress story timer (fallback for photo/text stories or before video duration arrives)
    LaunchedEffect(currentStory.id, isExpired, isPaused, isVideoStory, videoReportedDurationMs) {
        val videoHandlesProgress = isVideoStory && videoReportedDurationMs > 0L
        if (!isExpired && !isPaused && !videoHandlesProgress) {
            val stepMs = 32L
            val totalDurationMs = if (isVideoStory) 10_000f else 6_000f
            val stepFraction = stepMs / totalDurationMs
            while (progress < 1f && !isExpired && !isPaused) {
                delay(stepMs)
                progress = (progress + stepFraction).coerceAtMost(1f)
            }
            if (progress >= 1f) {
                advanceStory()
            }
        }
    }

    // Auto cleanup expired story from Room DB
    LaunchedEffect(isExpired) {
        if (isExpired) {
            onDeleteStory(currentStory.id)
        }
    }

    // Sync pause / mute / expiry state with MediaPlayer
    LaunchedEffect(isPaused, isMuted, isExpired, storyAudioPlayer) {
        val player = storyAudioPlayer ?: return@LaunchedEffect
        try {
            if (isExpired || isPaused || isMuted) {
                if (player.isPlaying) {
                    player.pause()
                    isAudioReadyPlaying = false
                }
            } else {
                if (!player.isPlaying) {
                    player.start()
                    isAudioReadyPlaying = true
                }
            }
        } catch (_: Exception) {
        }
    }

    val animatedActiveProgress by animateFloatAsState(
        targetValue = if (isExpired) 0f else progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 60, easing = LinearEasing),
        label = "story_active_segment_progress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(currentStory.id, isExpired) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (!isExpired) {
                            if (offset.x < size.width / 2) {
                                previousStory()
                            } else {
                                advanceStory()
                            }
                        }
                    }
                )
            }
    ) {
        // STORY MEDIA LAYER WITH SMOOTH DIRECTIONAL TRANSITION
        AnimatedContent(
            targetState = Triple(currentStory.id, currentGroupIndex, isExpired),
            transitionSpec = {
                val slideSign = if (navigationDirection >= 0) 1 else -1
                (fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> slideSign * (fullWidth / 5) }
                    ) +
                    scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    )) togetherWith
                    (fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            targetOffsetX = { fullWidth -> -slideSign * (fullWidth / 5) }
                        ) +
                        scaleOut(
                            targetScale = 0.97f,
                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                        ))
            },
            label = "story_slide_transition",
            modifier = Modifier.fillMaxSize()
        ) { (_, _, storyExpired) ->
            if (!storyExpired) {
                // Active Story Media Container
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { storyCanvasSize = it }
                ) {
                    var resolvedStoryVideoUri by remember(currentStory.id, currentStory.mediaUrl) {
                        mutableStateOf(
                            if (isVideoStory && !currentStory.mediaUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                                currentStory.mediaUrl
                            } else ""
                        )
                    }
                    var isVideoFirstFrameReady by remember(currentStory.id) { mutableStateOf(false) }

                    LaunchedEffect(currentStory.id, currentStory.mediaUrl) {
                        if (isVideoStory && currentStory.mediaUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                            resolvedStoryVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, currentStory.mediaUrl)
                        }
                    }

                    if (isVideoStory && resolvedStoryVideoUri.isNotBlank()) {
                        Media3VideoPlayer(
                            videoUri = resolvedStoryVideoUri,
                            isPlaying = !isPaused && !storyExpired,
                            useController = false,
                            cropToFill = true,
                            loop = false,
                            isMuted = isMuted,
                            onProgressUpdate = { posMs, durMs ->
                                if (durMs > 0L) {
                                    videoReportedDurationMs = durMs
                                    val fraction = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                                    progress = fraction
                                    if (fraction >= 0.985f && !isPaused && !storyExpired) {
                                        advanceStory()
                                    }
                                }
                            },
                            onFirstFrameRendered = { isVideoFirstFrameReady = true },
                            modifier = Modifier.fillMaxSize()
                        )
                        AnimatedVisibility(
                            visible = !isVideoFirstFrameReady,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(200)),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    } else if (currentStory.mediaUrl.isNotBlank() && !isVideoStory) {
                        // 1. Full-Bleed Story Photo with Selected Filter
                        AsyncImage(
                            model = currentStory.mediaUrl,
                            contentDescription = "Story Media",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (activeOverlayBrush != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(activeOverlayBrush)
                            )
                        }

                        // Scrim Vignette Gradients for Legibility
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.5f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.75f)
                                        )
                                    )
                                )
                        )

                        // Bottom Caption Overlay on Photo with Selected Font Style
                        if (currentStory.caption.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (activeFontStyle.hasSolidPill) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 90.dp)
                                    .fillMaxWidth()
                            ) {
                                Text(
                                    text = currentStory.caption,
                                    style = activeFontStyle.toTextStyle(
                                        accentColor = activeFilter.accentColor,
                                        fontSize = 16.sp,
                                        textColor = if (activeFontStyle.hasSolidPill) Color(0xFF0F172A) else Color.White,
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    } else if (isVideoStory) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        // 2. Monochrome Black / White Canvas for Text Stories
                        val isDarkTheme = com.example.ui.theme.LocalIsDarkTheme.current
                        val canvasColors = if (isDarkTheme) {
                            listOf(Color(0xFF000000), Color(0xFF0E0E10), Color(0xFF000000))
                        } else {
                            listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F5), Color(0xFFFFFFFF))
                        }
                        val canvasTextColor = if (isDarkTheme) Color.White else Color.Black

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(colors = canvasColors)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeOverlayBrush != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(activeOverlayBrush)
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(28.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = AmberGold.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, AmberGold)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "STORY • $postedAgoText",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = AmberGold,
                                            letterSpacing = 1.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                Text(
                                    text = currentStory.caption.ifBlank { "لحظة جديدة على LAIT PRO" },
                                    style = activeFontStyle.toTextStyle(
                                        accentColor = activeFilter.accentColor,
                                        fontSize = 22.sp,
                                        textColor = if (activeFontStyle.hasSolidPill) Color(0xFF09090B) else canvasTextColor,
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier.then(
                                        if (activeFontStyle.hasSolidPill) {
                                            Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color.White.copy(alpha = 0.92f))
                                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                                )
                            }
                        }
                    }

                    // Positioned Music / Lyrics Widget (Rendered only when showMusicSticker is true)
                    if (currentStory.musicTitle.isNotBlank() && currentStory.showMusicSticker) {
                        val viewerMusicOffset = computeNormalizedChildOffset(
                            containerSize = storyCanvasSize,
                            childSize = storyMusicWidgetSize,
                            posX = currentStory.musicPosX,
                            posY = currentStory.musicPosY
                        )
                        Box(
                            modifier = Modifier
                                .offset { viewerMusicOffset }
                                .onSizeChanged { storyMusicWidgetSize = it }
                                .widthIn(max = 290.dp)
                        ) {
                            StoryMusicOverlayWidget(
                                title = currentStory.musicTitle,
                                artist = currentStory.musicArtist,
                                showLyrics = currentStory.showMusicLyrics,
                                lyricsText = currentStory.musicLyrics,
                                fontStyle = activeFontStyle,
                                accentColor = activeFilter.accentColor,
                                isPlaying = isAudioReadyPlaying && !isPaused && !isMuted,
                                isAudioAvailableOnDevice = isAudioPlayableOnDevice,
                                modifier = Modifier.testTag("viewer_music_sticker")
                            )
                        }
                    }
                }
            } else {
                // EXPIRED STATE OVERLAY (Story Media Hidden Automatically After 24h)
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
                        )
                        .testTag("story_expired_screen"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE11D48).copy(alpha = 0.15f))
                                .border(2.dp, Color(0xFFE11D48), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockClock,
                                contentDescription = "Expired",
                                tint = Color(0xFFF43F5E),
                                modifier = Modifier.size(44.dp)
                            )
                        }

                        Text(
                            text = "انتهت صلاحية الستوري (24H TTL)",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "تم إخفاء وحذف محتوى الستوري تلقائياً بعد مرور 24 ساعة وفقاً لبروتوكول الخصوصية المؤقت (Ephemeral Storage Protocol).\n\nMedia is automatically hidden & purged from the database after 24h.",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (currentStoryIndex < groupStories.size - 1 || currentGroupIndex < groupedAuthors.size - 1) {
                                Button(
                                    onClick = { advanceStory() },
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text("الستوري التالي / Next Story")
                                }
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                            ) {
                                Text("إغلاق / Close", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Animated Pause Pill Overlay while user holds down
        AnimatedVisibility(
            visible = isPaused && !isExpired,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.88f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier.testTag("story_pause_badge")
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

        // TOP CONTROLS, SEGMENTED PROGRESS & AUTHOR GROUP HEADER
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Smooth Animated Segmented Story Progress Bar (scoped to active author's group!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_viewer_segments_row"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                groupStories.forEachIndexed { idx, _ ->
                    val targetSegmentProgress = when {
                        idx < currentStoryIndex -> 1f
                        idx == currentStoryIndex -> animatedActiveProgress
                        else -> 0f
                    }
                    val segmentHeight by animateDpAsState(
                        targetValue = if (idx == currentStoryIndex) 4.dp else 3.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "story_segment_height"
                    )

                    LinearProgressIndicator(
                        progress = { targetSegmentProgress },
                        modifier = Modifier
                            .weight(1f)
                            .height(segmentHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .testTag("story_progress_segment_$idx"),
                        color = if (isExpired) Color(0xFFF43F5E) else Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Author Header Info & Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AnimatedContent(
                    targetState = currentGroupIndex,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically { -it / 4 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically { it / 4 })
                    },
                    label = "story_author_header_transition",
                    modifier = Modifier.weight(1f)
                ) { _ ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF18181B),
                            border = BorderStroke(1.5.dp, if (isExpired) Color(0xFFF43F5E) else EphemeralTimerColor),
                            modifier = Modifier.size(38.dp)
                        ) {
                            val avatarUrl = currentStory.authorAvatar.ifBlank {
                                if (!PostMediaHelper.isVideoPathString(currentStory.mediaUrl)) currentStory.mediaUrl else ""
                            }
                            if (avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = currentStory.authorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF64748B)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = currentStory.authorName,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = currentStory.authorName,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = postedAgoText,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.testTag("story_posted_time_ago")
                                )
                                if (groupStories.size > 1) {
                                    Text(
                                        text = "${currentStoryIndex + 1}/${groupStories.size}",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("story_group_position")
                                    )
                                }
                            }

                            // Compact 24H Ephemeral Remaining Pill
                            if (!isExpired) {
                                val ttlText = if (remainingHours > 0) {
                                    "24H • متبقي ${remainingHours}س ${remainingMinutes}د"
                                } else {
                                    "24H • متبقي ${remainingMinutes}د"
                                }
                                Text(
                                    text = ttlText,
                                    color = EphemeralTimerColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("story_ephemeral_remaining_badge")
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (activeFilter != StoryFilter.NONE) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, activeFilter.accentColor.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = activeFilter.labelAr,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (isVideoStory || currentStory.musicTitle.isNotBlank() || currentStory.musicUri.isNotBlank()) {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("story_audio_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = if (isMuted) "تشغيل الصوت" else "كتم الصوت",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }

        // BOTTOM STORY REPLY & LIKE BAR (Only visible if not expired)
        if (!isExpired) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("أرسل رداً على القصة...", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.5f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedContainerColor = Color.White.copy(alpha = 0.1f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.1f)
                    ),
                    trailingIcon = {
                        if (replyText.isNotBlank()) {
                            IconButton(onClick = {
                                onReplyStory(currentStory, replyText)
                                replyText = ""
                            }) {
                                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", tint = Color.White)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                IconButton(onClick = { isLiked = !isLiked }) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like Story",
                        tint = if (isLiked) Color(0xFFED4956) else Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}
