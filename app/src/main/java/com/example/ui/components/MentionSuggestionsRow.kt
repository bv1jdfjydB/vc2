package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.util.MentionParser

@Composable
fun MentionSuggestionsRow(
    text: String,
    users: List<UserProfileEntity>,
    forceShowAll: Boolean = false,
    currentUserId: String = "",
    tagPrefix: String = "mention",
    onSelectUser: (UserProfileEntity) -> Unit
) {
    val activeQuery = remember(text) { MentionParser.activeMentionQuery(text) }
    val shouldShow = forceShowAll || activeQuery != null
    val filteredUsers = remember(users, activeQuery, currentUserId, shouldShow) {
        if (!shouldShow) emptyList()
        else {
            val q = activeQuery.orEmpty().trim().lowercase()
            users
                .filter { u -> u.id.isNotBlank() && u.id != currentUserId }
                .filter { u ->
                    if (q.isBlank()) true
                    else {
                        u.name.lowercase().contains(q) ||
                            u.handle.trimStart('@').lowercase().contains(q)
                    }
                }
                .distinctBy { it.id }
                .take(12)
        }
    }

    if (!shouldShow || filteredUsers.isEmpty()) return

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_mention_suggestions")
    ) {
        items(filteredUsers, key = { it.id }) { user ->
            val tagText = MentionParser.mentionTagForUser(user)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelectUser(user) }
                    .testTag("${tagPrefix}_mention_chip_${user.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val hasPhoto = user.avatarUrl.isNotBlank() &&
                            (user.avatarUrl.startsWith("http") ||
                                user.avatarUrl.startsWith("file") ||
                                user.avatarUrl.startsWith("content") ||
                                user.avatarUrl.startsWith("data:"))
                        if (hasPhoto) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = user.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = user.name.ifBlank { tagText },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tagText,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MentionTriggerIconButton(
    isExpanded: Boolean,
    tagPrefix: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("${tagPrefix}_mention_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.AlternateEmail,
                contentDescription = "الإشارة لصديق (@)",
                tint = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
