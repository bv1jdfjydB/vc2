package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.util.MentionParser
import kotlinx.coroutines.launch

data class PostComment(
    val id: String,
    val authorName: String,
    val authorRole: String = "",
    val authorAvatar: String = "",
    val content: String,
    val timeAgo: String = "الآن",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val isCraftsman: Boolean = false,
    val authorId: String = "",
    val parentCommentId: String = "",
    val replyToAuthorId: String = "",
    val replyToAuthorName: String = "",
    val createdAt: Long = 0L
)

private data class CommentThreadGroup(
    val root: PostComment,
    val replies: List<PostComment>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostCommentsModal(
    postId: String,
    comments: List<PostComment> = emptyList(),
    pagedComments: LazyPagingItems<PostComment>? = null,
    onAddComment: ((String) -> Unit)? = null,
    onAddReply: ((parentCommentId: String, replyToAuthorName: String, content: String) -> Unit)? = null,
    onToggleCommentLike: ((String) -> Unit)? = null,
    allUsers: List<UserProfileEntity> = emptyList(),
    currentUserId: String = "",
    onOpenUserProfile: ((UserProfileEntity) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var newCommentText by remember { mutableStateOf("") }
    var showMentionStrip by remember { mutableStateOf(false) }
    var replyTarget by remember(postId) { mutableStateOf<PostComment?>(null) }
    var collapsedThreadIds by remember(postId) { mutableStateOf<Set<String>>(emptySet()) }

    // Fallback session list only when caller doesn't pass persistent callbacks
    val localFallbackComments = remember(postId) { mutableStateListOf<PostComment>() }
    val remotePagedItems = pagedComments?.itemSnapshotList?.items.orEmpty()
    val usesPersistentStore = onAddComment != null || onAddReply != null
    val displayedComments = remember(comments, remotePagedItems, localFallbackComments.size, usesPersistentStore) {
        if (!usesPersistentStore) {
            (localFallbackComments.toList() + comments).distinctBy { it.id }
        } else {
            val localMap = comments.associateBy { it.id }
            val mergedRemote = remotePagedItems.map { remote ->
                localMap[remote.id]?.let { local ->
                    remote.copy(
                        likesCount = maxOf(remote.likesCount, local.likesCount),
                        isLiked = local.isLiked,
                        parentCommentId = local.parentCommentId.ifBlank { remote.parentCommentId },
                        replyToAuthorId = local.replyToAuthorId.ifBlank { remote.replyToAuthorId },
                        replyToAuthorName = local.replyToAuthorName.ifBlank { remote.replyToAuthorName }
                    )
                } ?: remote
            }
            val remoteIds = mergedRemote.map { it.id }.toSet()
            val extraLocal = comments.filterNot { remoteIds.contains(it.id) }
            (extraLocal + mergedRemote).distinctBy { it.id }
        }
    }

    val threadedGroups = remember(displayedComments) {
        val byId = displayedComments.associateBy { it.id }
        fun resolveRootId(comment: PostComment): String {
            var current = comment
            val visited = HashSet<String>()
            while (current.parentCommentId.isNotBlank() && visited.add(current.id)) {
                val parent = byId[current.parentCommentId] ?: break
                current = parent
            }
            return current.id
        }

        val topLevel = displayedComments.filter { c ->
            c.parentCommentId.isBlank() || !byId.containsKey(c.parentCommentId)
        }
        val topLevelIds = topLevel.map { it.id }.toSet()
        val repliesByRoot = displayedComments
            .filter { c -> c.parentCommentId.isNotBlank() && byId.containsKey(c.parentCommentId) }
            .groupBy { reply ->
                val resolved = resolveRootId(reply)
                if (topLevelIds.contains(resolved)) resolved else reply.parentCommentId
            }

        topLevel.map { root ->
            val threadReplies = repliesByRoot[root.id]
                .orEmpty()
                .sortedWith(compareBy<PostComment> { it.createdAt }.thenBy { it.id })
            CommentThreadGroup(root = root, replies = threadReplies)
        }
    }

    fun handleToggleLike(comment: PostComment) {
        if (onToggleCommentLike != null) {
            onToggleCommentLike(comment.id)
        } else {
            val idx = localFallbackComments.indexOfFirst { it.id == comment.id }
            if (idx != -1) {
                val current = localFallbackComments[idx]
                val newLiked = !current.isLiked
                val newCount = if (newLiked) current.likesCount + 1 else maxOf(0, current.likesCount - 1)
                localFallbackComments[idx] = current.copy(isLiked = newLiked, likesCount = newCount)
            }
        }
    }

    fun resolveRootIdForTarget(target: PostComment): String {
        val byId = displayedComments.associateBy { it.id }
        var current = target
        val visited = HashSet<String>()
        while (current.parentCommentId.isNotBlank() && visited.add(current.id)) {
            val parent = byId[current.parentCommentId] ?: break
            current = parent
        }
        return current.id
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .testTag("post_comments_modal")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "التعليقات (${displayedComments.size})",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            // Scrollable Comments & Threaded Replies List
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("comments_lazy_column")
            ) {
                if (displayedComments.isEmpty()) {
                    item(key = "comments_empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp)
                                .testTag("comments_empty_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "لا توجد تعليقات بعد",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "كن أول من يضيف تعليقاً على هذا المنشور",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else {
                    threadedGroups.forEach { group ->
                        val isCollapsed = collapsedThreadIds.contains(group.root.id)
                        item(key = group.root.id) {
                            PostCommentRow(
                                comment = group.root,
                                isReply = group.root.parentCommentId.isNotBlank(),
                                repliesCount = group.replies.size,
                                areRepliesExpanded = !isCollapsed,
                                onToggleReplies = if (group.replies.isNotEmpty()) {
                                    {
                                        collapsedThreadIds = if (isCollapsed) {
                                            collapsedThreadIds - group.root.id
                                        } else {
                                            collapsedThreadIds + group.root.id
                                        }
                                    }
                                } else null,
                                onReplyClick = { replyTarget = group.root },
                                onToggleLike = { handleToggleLike(group.root) },
                                onAuthorClick = if (onOpenUserProfile != null && group.root.authorId.isNotBlank()) {
                                    {
                                        val user = allUsers.firstOrNull { it.id == group.root.authorId } ?: UserProfileEntity(
                                            id = group.root.authorId,
                                            name = group.root.authorName,
                                            avatarUrl = group.root.authorAvatar
                                        )
                                        onOpenUserProfile(user)
                                    }
                                } else null
                            )
                        }
                        if (group.replies.isNotEmpty() && !isCollapsed) {
                            items(group.replies, key = { "reply_${it.id}" }) { reply ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 26.dp)
                                        .testTag("comment_reply_wrapper_${reply.id}")
                                ) {
                                    PostCommentRow(
                                        comment = reply,
                                        isReply = true,
                                        repliesCount = 0,
                                        areRepliesExpanded = true,
                                        onToggleReplies = null,
                                        onReplyClick = { replyTarget = reply },
                                        onToggleLike = { handleToggleLike(reply) },
                                        onAuthorClick = if (onOpenUserProfile != null && reply.authorId.isNotBlank()) {
                                            {
                                                val user = allUsers.firstOrNull { it.id == reply.authorId } ?: UserProfileEntity(
                                                    id = reply.authorId,
                                                    name = reply.authorName,
                                                    avatarUrl = reply.authorAvatar
                                                )
                                                onOpenUserProfile(user)
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }

                    when (val appendState = pagedComments?.loadState?.append) {
                        is LoadState.Loading -> {
                            item(key = "comments_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "comments_paging_error_${appendState.error.message.hashCode()}") {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TextButton(onClick = { pagedComments?.retry() }) {
                                        Text("إعادة تحميل التعليقات", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(6.dp))

            // Active Reply Target Banner
            AnimatedVisibility(visible = replyTarget != null) {
                replyTarget?.let { target ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .testTag("replying_to_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "جاري الرد على ${target.authorName}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { replyTarget = null },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("cancel_reply_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إلغاء الرد",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (allUsers.isNotEmpty()) {
                MentionSuggestionsRow(
                    text = newCommentText,
                    users = allUsers,
                    forceShowAll = showMentionStrip,
                    currentUserId = currentUserId,
                    tagPrefix = "comment",
                    onSelectUser = { user ->
                        newCommentText = MentionParser.applyMentionSelection(newCommentText, user)
                        showMentionStrip = false
                    }
                )
            }

            // Bottom Written Text Input Bar
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (allUsers.isNotEmpty()) {
                        MentionTriggerIconButton(
                            isExpanded = showMentionStrip,
                            tagPrefix = "comment",
                            onClick = { showMentionStrip = !showMentionStrip }
                        )
                    }
                    TextField(
                        value = newCommentText,
                        onValueChange = { newCommentText = it },
                        placeholder = {
                            Text(
                                text = replyTarget?.let { "اكتب ردك على ${it.authorName}..." } ?: "اكتب تعليقك أو أشر بـ @...",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_input_field"),
                        singleLine = false,
                        maxLines = 3
                    )

                    IconButton(
                        onClick = {
                            val trimmed = newCommentText.trim()
                            if (trimmed.isNotBlank()) {
                                val target = replyTarget
                                if (target != null) {
                                    val rootParentId = resolveRootIdForTarget(target)
                                    collapsedThreadIds = collapsedThreadIds - rootParentId
                                    when {
                                        onAddReply != null -> {
                                            onAddReply(rootParentId, target.authorName, trimmed)
                                        }
                                        onAddComment != null -> {
                                            onAddComment("@${target.authorName} $trimmed")
                                        }
                                        else -> {
                                            localFallbackComments.add(
                                                PostComment(
                                                    id = "${System.currentTimeMillis()}_${localFallbackComments.size}",
                                                    authorName = "أنت",
                                                    content = trimmed,
                                                    timeAgo = "الآن",
                                                    parentCommentId = rootParentId,
                                                    replyToAuthorName = target.authorName,
                                                    createdAt = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    }
                                    replyTarget = null
                                    Toast.makeText(context, "تم نشر ردك بنجاح", Toast.LENGTH_SHORT).show()
                                } else {
                                    if (onAddComment != null) {
                                        onAddComment(trimmed)
                                    } else {
                                        localFallbackComments.add(
                                            0,
                                            PostComment(
                                                id = "${System.currentTimeMillis()}_${localFallbackComments.size}",
                                                authorName = "أنت",
                                                content = trimmed,
                                                timeAgo = "الآن",
                                                createdAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                    scope.launch {
                                        listState.animateScrollToItem(0)
                                    }
                                    Toast.makeText(context, "تم نشر تعليقك بنجاح", Toast.LENGTH_SHORT).show()
                                }
                                newCommentText = ""
                            }
                        },
                        enabled = newCommentText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (newCommentText.isNotBlank()) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            )
                            .testTag("send_comment_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "إرسال التعليق",
                            tint = if (newCommentText.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// Backward-compatible alias
@Composable
fun VoiceCommentsModal(
    postId: String,
    onDismiss: () -> Unit
) {
    PostCommentsModal(postId = postId, onDismiss = onDismiss)
}

@Composable
private fun PostCommentRow(
    comment: PostComment,
    isReply: Boolean = false,
    repliesCount: Int = 0,
    areRepliesExpanded: Boolean = true,
    onToggleReplies: (() -> Unit)? = null,
    onReplyClick: () -> Unit,
    onToggleLike: () -> Unit,
    onAuthorClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isReply) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            1.dp,
            if (isReply) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comment_row_${comment.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isReply) 10.dp else 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isReply) 30.dp else 36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .then(
                        if (onAuthorClick != null) Modifier.clickable { onAuthorClick() } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                val hasAvatar = comment.authorAvatar.isNotBlank() &&
                    (comment.authorAvatar.startsWith("http") ||
                        comment.authorAvatar.startsWith("file") ||
                        comment.authorAvatar.startsWith("content") ||
                        comment.authorAvatar.startsWith("data:"))
                if (hasAvatar) {
                    AsyncImage(
                        model = comment.authorAvatar,
                        contentDescription = comment.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = comment.authorName,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(if (isReply) 16.dp else 20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = comment.authorName,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isReply) 12.5.sp else 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = if (onAuthorClick != null) {
                            Modifier.clickable { onAuthorClick() }
                        } else Modifier
                    )
                    Text(
                        text = "• ${comment.timeAgo}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }

                if (comment.replyToAuthorName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Text(
                            text = "رد على ${comment.replyToAuthorName}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = comment.content,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onReplyClick() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("reply_comment_button_${comment.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = "رد على التعليق",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "رد",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (repliesCount > 0 && onToggleReplies != null) {
                        Text(
                            text = if (areRepliesExpanded) "إخفاء الردود ($repliesCount)" else "عرض الردود ($repliesCount)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleReplies() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("toggle_replies_button_${comment.id}")
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleLike() }
                    .padding(4.dp)
                    .testTag("like_comment_button_${comment.id}")
            ) {
                Icon(
                    imageVector = if (comment.isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "إعجاب بالتعليق",
                    tint = if (comment.isLiked) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
                if (comment.likesCount > 0) {
                    Text(
                        text = "${comment.likesCount}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}
