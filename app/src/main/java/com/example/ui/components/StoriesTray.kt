package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.theme.*
import com.example.util.PostMediaHelper
import kotlinx.coroutines.delay

/**
 * Stories Horizontal Tray Component
 * Displays ephemeral user stories in a carousel at the top of the feed,
 * incorporating 24-hour expiration timer logic with real-time countdown.
 */
@Composable
fun StoriesTray(
    stories: List<StoryEntity>,
    onStoryClick: (index: Int) -> Unit,
    onAddStoryClick: () -> Unit,
    currentUserAvatar: String = "",
    viewedStoryIds: Set<String> = emptySet(),
    allUsers: List<UserProfileEntity> = emptyList(),
    onStoryGroupClick: ((UserStoryGroup) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    EphemeralStoriesCarousel(
        stories = stories,
        onStoryClick = onStoryClick,
        onAddStoryClick = onAddStoryClick,
        currentUserAvatar = currentUserAvatar,
        viewedStoryIds = viewedStoryIds,
        allUsers = allUsers,
        onStoryGroupClick = onStoryGroupClick,
        modifier = modifier
    )
}

/**
 * Story item housed inside a clean White Square card with real-time 24-hour expiration timer.
 */
@Composable
fun StorySquareItem(
    story: StoryEntity,
    currentTimeMillis: Long = System.currentTimeMillis(),
    isDark: Boolean,
    onClick: () -> Unit
) {
    val instaGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF58529), // Orange
                Color(0xFFDD2A7B), // Pink / Magenta
                Color(0xFF8134AF), // Purple
                Color(0xFF515BD4)  // Blue Violet
            )
        )
    }

    val elapsedText = remember(story.createdAt, currentTimeMillis) {
        formatStoryTimeAgo(story.createdAt, currentTimeMillis)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xFF1E1E22) else Color.White,
        border = BorderStroke(
            1.dp,
            if (isDark) Color(0x33FFFFFF) else Color(0xFFE5E7EB)
        ),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = Modifier
            .width(86.dp)
            .height(112.dp)
            .clickable { onClick() }
            .testTag("story_avatar_${story.id}")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)
        ) {
            Box(
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            brush = instaGradient,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isDark) Color(0xFF18181B) else Color.White,
                        modifier = Modifier
                            .size(48.dp)
                            .padding(2.dp)
                    ) {
                        val avatarUrl = story.authorAvatar.ifBlank {
                            if (!PostMediaHelper.isVideoPathString(story.mediaUrl)) story.mediaUrl else ""
                        }
                        val itemColorFilter = remember(story.filterId) {
                            StoryFilter.fromId(story.filterId).toComposeColorFilter()
                        }
                        if (avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = story.authorName,
                                contentScale = ContentScale.Crop,
                                colorFilter = itemColorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (isDark) Color(0xFF334155) else Color(0xFFCBD5E1)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = story.authorName,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    if (story.musicTitle.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = IndigoAccent,
                            border = BorderStroke(1.5.dp, if (isDark) Color(0xFF1E1E22) else Color.White),
                            modifier = Modifier
                                .size(18.dp)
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
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = story.authorName.split(" ").firstOrNull() ?: "مستخدم",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isDark) Color(0xFFFAFAFA) else Color(0xFF1F2937),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = elapsedText,
                    fontSize = 9.sp,
                    maxLines = 1,
                    color = if (isDark) Color(0xFFA1A1AA) else Color(0xFF6B7280),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Add Story Card housed inside a clean White Square card.
 */
@Composable
fun AddStorySquareItem(
    hasExistingStory: Boolean,
    currentUserAvatar: String = "",
    isDark: Boolean,
    onClick: () -> Unit
) {
    // Crisp White Square Card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xFF1E1E22) else Color.White,
        border = BorderStroke(1.dp, if (isDark) Color(0x33FFFFFF) else Color(0xFFE5E7EB)),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = Modifier
            .width(86.dp)
            .height(112.dp)
            .clickable { onClick() }
            .testTag("add_story_avatar_button")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp, start = 4.dp, end = 4.dp)
        ) {
            Box(
                contentAlignment = Alignment.BottomEnd
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color(0xFF27272A) else Color(0xFFF3F4F6),
                    border = BorderStroke(
                        1.5.dp,
                        if (hasExistingStory) Color(0xFF3B82F6) else (if (isDark) Color(0x44FFFFFF) else Color(0xFFD1D5DB))
                    ),
                    modifier = Modifier.size(52.dp)
                ) {
                    if (currentUserAvatar.isNotBlank()) {
                        AsyncImage(
                            model = currentUserAvatar,
                            contentDescription = "الملف الشخصي",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Standard Facebook / Instagram blank white user silhouette - NO letters
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isDark) Color(0xFF3F3F46) else Color(0xFFCBD5E1)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "الملف الشخصي",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                // Instagram Blue '+' Badge
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0095F6),
                    border = BorderStroke(2.dp, if (isDark) Color(0xFF1E1E22) else Color.White),
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إضافة ستوري",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "قصتي",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) Color(0xFFFAFAFA) else Color(0xFF1F2937),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
