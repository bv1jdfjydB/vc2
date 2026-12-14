package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.delay

fun formatStoryTimeAgo(
    createdAt: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val elapsedMillis = (nowMillis - createdAt).coerceAtLeast(0L)
    val elapsedMinutes = elapsedMillis / 60_000L
    val elapsedHours = elapsedMillis / 3_600_000L
    val elapsedDays = elapsedMillis / 86_400_000L
    return when {
        elapsedMinutes < 1L -> "الآن"
        elapsedMinutes < 60L -> "منذ ${elapsedMinutes}د"
        elapsedHours < 24L -> "منذ ${elapsedHours}س"
        else -> "منذ ${elapsedDays}ي"
    }
}

data class UserStoryGroup(
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val stories: List<StoryEntity>,
    val latestCreatedAt: Long,
    val allViewed: Boolean
)

fun groupStoriesByAuthor(
    stories: List<StoryEntity>,
    allUsers: List<UserProfileEntity> = emptyList(),
    viewedStoryIds: Set<String> = emptySet(),
    nowMillis: Long = System.currentTimeMillis()
): List<UserStoryGroup> {
    val active = stories.mapNotNull { story ->
        if (story.expiresAt > nowMillis) {
            val liveUser = allUsers.firstOrNull { it.id == story.authorId }
            if (liveUser != null) {
                story.copy(
                    authorName = liveUser.name.takeIf { it.isNotBlank() } ?: story.authorName,
                    authorAvatar = liveUser.avatarUrl.takeIf { it.isNotBlank() } ?: story.authorAvatar
                )
            } else {
                story
            }
        } else null
    }
    if (active.isEmpty()) return emptyList()

    return active
        .groupBy { story -> story.authorId.ifBlank { story.authorName.ifBlank { story.id } } }
        .values
        .map { groupList ->
            val chronological = groupList.sortedBy { it.createdAt }
            val latest = chronological.last()
            val firstWithAvatar = chronological.lastOrNull { it.authorAvatar.isNotBlank() } ?: latest
            UserStoryGroup(
                authorId = latest.authorId.ifBlank { latest.authorName },
                authorName = latest.authorName.ifBlank { "مستخدم" },
                authorAvatar = firstWithAvatar.authorAvatar,
                stories = chronological,
                latestCreatedAt = chronological.maxOf { it.createdAt },
                allViewed = chronological.all { viewedStoryIds.contains(it.id) }
            )
        }
        .sortedWith(
            compareBy<UserStoryGroup> { it.allViewed }
                .thenByDescending { it.latestCreatedAt }
        )
}

/**
 * Horizontal scrollable Instagram-style stories carousel with grouped user rings,
 * animated gradient rings for unviewed stories, Coil circular image loading, and
 * elapsed time since each user's latest story was posted.
 */
@Composable
fun EphemeralStoriesCarousel(
    stories: List<StoryEntity>,
    onStoryClick: (index: Int) -> Unit,
    onAddStoryClick: () -> Unit,
    currentUserAvatar: String = "",
    viewedStoryIds: Set<String> = emptySet(),
    allUsers: List<UserProfileEntity> = emptyList(),
    onStoryGroupClick: ((UserStoryGroup) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            currentTimeMillis = System.currentTimeMillis()
        }
    }

    val storyGroups = remember(stories, allUsers, viewedStoryIds, currentTimeMillis) {
        groupStoriesByAuthor(
            stories = stories,
            allUsers = allUsers,
            viewedStoryIds = viewedStoryIds,
            nowMillis = currentTimeMillis
        )
    }

    val isAppDark = LocalIsDarkTheme.current
    val trayBgColor = if (isAppDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val trayTextColor = if (isAppDark) Color.White else Color.Black
    val trayBorderColor = if (isAppDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
    val badgeBgColor = if (isAppDark) Color(0xFF18181B) else Color(0xFFF4F4F5)

    val listState = rememberLazyListState()
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    Surface(
        color = trayBgColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stories_tray_container")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            if (storyGroups.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "القصص",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = trayTextColor.copy(alpha = 0.8f)
                    )
                    val totalCount = storyGroups.sumOf { it.stories.size }
                    Text(
                        text = if (storyGroups.size == totalCount) "${storyGroups.size} قصص" else "${storyGroups.size} أشخاص • $totalCount قصص",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = trayTextColor.copy(alpha = 0.55f)
                    )
                }
            }

            // Horizontal Scrollable Circular Avatar Stories Row (One Ring Per User)
            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stories_horizontal_tray")
            ) {
                item(key = "add_story_item") {
                    AddStoryCircularOutlineItem(
                        currentUserAvatar = currentUserAvatar,
                        hasActiveStory = storyGroups.any { group ->
                            group.authorName.contains("You", ignoreCase = true) ||
                                group.authorName.contains("Karim", ignoreCase = true)
                        },
                        onClick = onAddStoryClick
                    )
                }

                items(
                    items = storyGroups,
                    key = { group -> group.authorId }
                ) { group ->
                    val targetStory = group.stories.firstOrNull { !viewedStoryIds.contains(it.id) }
                        ?: group.stories.first()
                    val representativeLatest = group.stories.last()
                    val rawIndex = stories.indexOfFirst { it.id == targetStory.id }.takeIf { it >= 0 } ?: 0
                    EphemeralStoryCircularAvatarItem(
                        story = representativeLatest,
                        storyCount = group.stories.size,
                        currentTimeMillis = currentTimeMillis,
                        isViewed = group.allViewed,
                        onClick = {
                            if (onStoryGroupClick != null) {
                                onStoryGroupClick(group)
                            } else {
                                onStoryClick(rawIndex)
                            }
                        }
                    )
                }

                if (storyGroups.isEmpty()) {
                    item(key = "empty_story_prompt") {
                        EmptyStoryCirclePrompt(onClick = onAddStoryClick)
                    }
                }
            }
        }
    }
}

@Composable
fun EphemeralStoryCircularAvatarItem(
    story: StoryEntity,
    currentTimeMillis: Long = System.currentTimeMillis(),
    isViewed: Boolean = false,
    storyCount: Int = 1,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val postedAgoLabel = formatStoryTimeAgo(story.createdAt, currentTimeMillis)
    val firstAuthorName = story.authorName.trim().split(" ").firstOrNull().orEmpty().ifBlank { "مستخدم" }
    val avatarUrl = story.authorAvatar.ifBlank { story.mediaUrl }
    val colorFilter = remember(story.filterId, story.authorAvatar) {
        if (story.authorAvatar.isBlank() && story.mediaUrl.isNotBlank()) {
            StoryFilter.fromId(story.filterId).toComposeColorFilter()
        } else {
            null
        }
    }
    val viewedStatusLabel = if (isViewed) "تمت المشاهدة" else "قصة غير مشاهدة"

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(76.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = "قصة ${story.authorName} - $viewedStatusLabel - $postedAgoLabel"
                stateDescription = viewedStatusLabel
            }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("story_avatar_${story.id}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .testTag("story_group_${story.authorId.ifBlank { story.id }}")
        ) {
            AnimatedStoryAvatarRing(
                isViewed = isViewed,
                isBusiness = false,
                ttlFraction = 1f,
                ringSize = 68.dp,
                avatarSize = 56.dp,
                ringTestTag = "story_ring_${story.id}"
            ) {
                CoilCircularStoryAvatar(
                    imageUrl = avatarUrl,
                    contentDescription = story.authorName,
                    size = 56.dp,
                    colorFilter = colorFilter
                )
            }

            if (storyCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0095F6),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .size(21.dp)
                        .align(Alignment.BottomEnd)
                        .testTag("story_group_count_${story.authorId.ifBlank { story.id }}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "$storyCount",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }
            } else if (story.musicTitle.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = IndigoAccent,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopEnd)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "أغنية مرفقة",
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = firstAuthorName,
            fontSize = 11.5.sp,
            fontWeight = if (isViewed) FontWeight.Medium else FontWeight.Bold,
            color = if (isViewed) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Text(
            text = postedAgoLabel,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("story_time_ago_${story.id}")
        )
    }
}

/**
 * Circular avatar ring with a smoothly rotating multi-stop sweep gradient and soft
 * breathing halo when a story is unviewed, transitioning cleanly to a thin muted outline
 * once viewed.
 */
@Composable
fun AnimatedStoryAvatarRing(
    isViewed: Boolean,
    isBusiness: Boolean = false,
    ttlFraction: Float = 1f,
    ringSize: Dp = 68.dp,
    avatarSize: Dp = 55.dp,
    ringTestTag: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val socialGradient = remember {
        Brush.sweepGradient(
            colors = listOf(
                Color(0xFFF58529),
                Color(0xFFDD2A7B),
                Color(0xFF9333EA),
                Color(0xFF38BDF8),
                Color(0xFFF58529)
            )
        )
    }
    val businessGradient = remember {
        Brush.sweepGradient(
            colors = listOf(
                EmeraldPrimary,
                AmberGold,
                IndigoAccent,
                Color(0xFF14B8A6),
                EmeraldPrimary
            )
        )
    }

    val ringStrokeDp by animateDpAsState(
        targetValue = if (isViewed) 1.75.dp else 3.2.dp,
        animationSpec = tween(durationMillis = 280),
        label = "story_ring_stroke_width"
    )
    val activeRingAlpha by animateFloatAsState(
        targetValue = if (isViewed) 0f else 1f,
        animationSpec = tween(durationMillis = 280),
        label = "story_ring_active_alpha"
    )

    val rotationDegrees: Float
    val haloAlpha: Float
    val pulseScale: Float

    if (!isViewed) {
        val infiniteTransition = rememberInfiniteTransition(label = "unviewed_story_ring_transition")
        val animatedRotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "story_ring_rotation"
        )
        val animatedGlow by infiniteTransition.animateFloat(
            initialValue = 0.16f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "story_ring_glow"
        )
        val animatedScale by infiniteTransition.animateFloat(
            initialValue = 0.99f,
            targetValue = 1.025f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "story_ring_pulse_scale"
        )
        rotationDegrees = animatedRotation
        haloAlpha = animatedGlow
        pulseScale = animatedScale
    } else {
        rotationDegrees = 0f
        haloAlpha = 0f
        pulseScale = 1f
    }

    val viewedOutlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isViewed) 0.55f else 0.22f)
    val gradientBrush = if (isBusiness) businessGradient else socialGradient
    val clampedTtlSweep = 360f * ttlFraction.coerceIn(0.05f, 1f)
    val separatorSize = (avatarSize + 5.dp).coerceAtMost(ringSize - 8.dp)

    Box(
        modifier = modifier
            .size(ringSize)
            .then(if (ringTestTag != null) Modifier.testTag(ringTestTag) else Modifier)
            .semantics {
                stateDescription = if (isViewed) "تمت المشاهدة" else "قصة غير مشاهدة"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
        ) {
            val strokePx = ringStrokeDp.toPx()

            // Base track ring (also serves as the calm viewed border)
            drawArc(
                color = if (isViewed) viewedOutlineColor else trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx)
            )

            if (activeRingAlpha > 0.01f) {
                rotate(degrees = rotationDegrees) {
                    // Soft ambient gradient halo around unviewed circular avatar
                    drawArc(
                        brush = gradientBrush,
                        startAngle = -90f,
                        sweepAngle = clampedTtlSweep,
                        useCenter = false,
                        alpha = haloAlpha * activeRingAlpha,
                        style = Stroke(width = strokePx * 2.15f, cap = StrokeCap.Round)
                    )
                    // Primary crisp animated gradient ring
                    drawArc(
                        brush = gradientBrush,
                        startAngle = -90f,
                        sweepAngle = clampedTtlSweep,
                        useCenter = false,
                        alpha = activeRingAlpha,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Clean circular separator gap framing the avatar
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(separatorSize)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    }
}

@Composable
private fun AddStoryCircularOutlineItem(
    currentUserAvatar: String,
    hasActiveStory: Boolean,
    onClick: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = if (hasActiveStory) primaryColor else MaterialTheme.colorScheme.outlineVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(78.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = "إضافة قصة جديدة"
            }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("add_story_avatar_button")
    ) {
        Box(
            modifier = Modifier.size(width = 72.dp, height = 74.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .align(Alignment.TopCenter),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = outlineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            pathEffect = if (hasActiveStory) {
                                null
                            } else {
                                PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            }
                        )
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CoilCircularStoryAvatar(
                            imageUrl = currentUserAvatar,
                            contentDescription = "صورتك الشخصية",
                            size = 55.dp
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.BottomEnd)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إضافة قصة",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "قصتي",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EmptyStoryCirclePrompt(onClick: () -> Unit) {
    val outlineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(86.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("empty_stories_prompt")
    ) {
        Box(
            modifier = Modifier.size(width = 72.dp, height = 74.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier.size(68.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = outlineColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AutoStories,
                            contentDescription = "ابدأ أول قصة",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "أضف قصة",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Circular avatar loader powered by Coil's SubcomposeAsyncImage with crossfade,
 * animated loading shimmer, and clean silhouette fallback on empty/failed URLs.
 */
@Composable
fun CoilCircularStoryAvatar(
    imageUrl: String,
    contentDescription: String,
    size: Dp,
    colorFilter: ColorFilter? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    if (imageUrl.isBlank()) {
        StoryAvatarFallbackCircle(
            contentDescription = contentDescription,
            size = size,
            modifier = modifier
        )
        return
    }

    val request = remember(context, imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        colorFilter = colorFilter,
        loading = {
            StoryAvatarLoadingPulse(size = size)
        },
        error = {
            StoryAvatarFallbackCircle(
                contentDescription = contentDescription,
                size = size
            )
        },
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    )
}

@Composable
private fun StoryAvatarLoadingPulse(size: Dp) {
    val infiniteTransition = rememberInfiniteTransition(label = "story_avatar_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "story_avatar_pulse_alpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulseAlpha))
    )
}

@Composable
private fun StoryAvatarFallbackCircle(
    contentDescription: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}
