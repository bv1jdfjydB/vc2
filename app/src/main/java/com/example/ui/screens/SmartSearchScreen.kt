package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.JobListing
import com.example.data.model.NearbyCraftsman
import com.example.data.model.PremiumTier
import com.example.data.model.ProjectListing
import com.example.data.repository.AppRepository
import com.example.ui.components.PostComment
import com.example.ui.components.PostCommentsModal
import com.example.ui.components.formatStoryTimeAgo
import com.example.ui.theme.AmberGold
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.PostMediaHelper

private enum class ExploreCategory(val label: String) {
    FOR_YOU("لأجلك"),
    REELS("ريلز"),
    POSTS("صور ومنشورات"),
    PEOPLE("حسابات"),
    BUSINESS("أعمال ومشاريع")
}

private sealed class ExploreMosaicRow {
    data class AsymmetricFive(
        val gridFour: List<SocialPostEntity>,
        val tallFeatured: SocialPostEntity,
        val tallOnEnd: Boolean
    ) : ExploreMosaicRow()

    data class UniformThree(
        val items: List<SocialPostEntity>
    ) : ExploreMosaicRow()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartSearchScreen(
    craftsmen: List<NearbyCraftsman> = emptyList(),
    projects: List<ProjectListing> = emptyList(),
    jobs: List<JobListing> = emptyList(),
    onOpenChat: (String) -> Unit,
    onBack: () -> Unit,
    posts: List<SocialPostEntity> = emptyList(),
    users: List<UserProfileEntity> = emptyList(),
    followingUserIds: Set<String> = emptySet(),
    onToggleFollowUser: (String) -> Unit = {},
    onToggleLike: (postId: String, currentIsLiked: Boolean) -> Unit = { _, _ -> },
    reels: List<SocialPostEntity> = emptyList(),
    savedPostIds: Set<String> = emptySet(),
    onToggleSavePost: (String) -> Unit = {},
    commentsMap: Map<String, List<AppRepository.StoredPostComment>> = emptyMap(),
    onAddPostComment: (postId: String, content: String) -> Unit = { _, _ -> },
    onAddPostReply: (postId: String, parentCommentId: String, replyToAuthorName: String, content: String) -> Unit = { _, _, _, _ -> },
    onToggleCommentLike: (postId: String, commentId: String) -> Unit = { _, _ -> },
    onOpenCommentsForPost: ((String) -> Unit)? = null,
    pagedPostComments: LazyPagingItems<PostComment>? = null,
    onOpenReelsTab: () -> Unit = {},
    onOpenPeerProfile: (UserProfileEntity) -> Unit = {},
    onSubmitModerationReport: (targetType: String, targetId: String, targetAuthorId: String, targetTitle: String, reason: String) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ExploreCategory.FOR_YOU) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var selectedAccountTypeFilter by remember { mutableStateOf("ALL") } // ALL, STANDARD, BUSINESS, INVESTOR
    var selectedWilayaFilter by remember { mutableStateOf("الكل") }
    var verifiedOnlyFilter by remember { mutableStateOf(false) }

    var selectedDetailPostId by remember { mutableStateOf<String?>(null) }
    var commentModalPostId by remember { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<SocialPostEntity?>(null) }

    val allExploreItems = remember(posts, reels) {
        (posts + reels)
            .distinctBy { it.id }
            .sortedByDescending { post ->
                val hasVisualMedia = post.imageUrl.isNotBlank() || post.thumbnailUrl.isNotBlank() || post.videoUrl.isNotBlank()
                val mediaBoost = if (hasVisualMedia) 10_000_000L else 0L
                mediaBoost + post.timestamp + (post.likesCount * 60_000L)
            }
    }

    val filteredExploreItems = remember(allExploreItems, searchQuery, selectedCategory, selectedWilayaFilter) {
        allExploreItems.filter { post ->
            val matchesQuery = searchQuery.isBlank() ||
                post.content.contains(searchQuery, ignoreCase = true) ||
                post.authorName.contains(searchQuery, ignoreCase = true) ||
                post.authorHandle.contains(searchQuery, ignoreCase = true) ||
                post.wilaya.contains(searchQuery, ignoreCase = true) ||
                post.professionTag.contains(searchQuery, ignoreCase = true)

            val matchesWilaya = selectedWilayaFilter == "الكل" ||
                post.wilaya.contains(selectedWilayaFilter, ignoreCase = true)

            val matchesCategory = when (selectedCategory) {
                ExploreCategory.FOR_YOU -> true
                ExploreCategory.REELS -> post.isReel || PostMediaHelper.isVideoPathString(post.videoUrl)
                ExploreCategory.POSTS -> !post.isReel
                ExploreCategory.BUSINESS -> post.isBusinessPost || post.postType == "PROJECT" || post.postType == "SERVICE_OFFER"
                ExploreCategory.PEOPLE -> false
            }
            matchesQuery && matchesWilaya && matchesCategory
        }
    }

    val filteredUsers = remember(users, searchQuery, selectedAccountTypeFilter, selectedWilayaFilter, verifiedOnlyFilter) {
        users.filter { user ->
            val matchesQuery = searchQuery.isBlank() ||
                user.name.contains(searchQuery, ignoreCase = true) ||
                user.handle.contains(searchQuery, ignoreCase = true) ||
                user.wilaya.contains(searchQuery, ignoreCase = true) ||
                user.companyName.contains(searchQuery, ignoreCase = true) ||
                user.wholesaleStoreName.contains(searchQuery, ignoreCase = true) ||
                user.bio.contains(searchQuery, ignoreCase = true)

            val matchesType = selectedAccountTypeFilter == "ALL" ||
                user.accountType.equals(selectedAccountTypeFilter, ignoreCase = true)

            val matchesWilaya = selectedWilayaFilter == "الكل" ||
                user.wilaya.contains(selectedWilayaFilter, ignoreCase = true)

            val matchesVerified = !verifiedOnlyFilter ||
                user.verificationStatus.contains("VERIFIED", ignoreCase = true)

            matchesQuery && matchesType && matchesWilaya && matchesVerified
        }
    }

    val mosaicRows = remember(filteredExploreItems) {
        buildExploreMosaicRows(filteredExploreItems)
    }

    // Back handler when inspecting a post in Instagram Explore Detail Feed
    BackHandler(enabled = selectedDetailPostId != null) {
        selectedDetailPostId = null
    }

    val activeDetailPost = selectedDetailPostId?.let { id ->
        allExploreItems.firstOrNull { it.id == id }
    }

    if (activeDetailPost != null) {
        val detailFeedItems = remember(activeDetailPost.id, filteredExploreItems) {
            listOf(activeDetailPost) + filteredExploreItems.filter { it.id != activeDetailPost.id }
        }
        val detailListState = rememberLazyListState()

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { selectedDetailPostId = null },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("explore_detail_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "العودة إلى الاستكشاف"
                                )
                            }
                            Text(
                                text = "استكشاف",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    }
                }
            }
        ) { detailPadding ->
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(detailPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = detailListState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("explore_detail_feed")
                ) {
                    items(detailFeedItems, key = { it.id }) { post ->
                        val authorAvatar = remember(post.authorId, users) {
                            users.firstOrNull { it.id == post.authorId }?.avatarUrl.orEmpty()
                        }
                        SocialPostFeedCard(
                            post = post,
                            isFollowing = followingUserIds.contains(post.authorId),
                            onToggleFollow = { onToggleFollowUser(post.authorId) },
                            onLike = { onToggleLike(post.id, post.isLiked) },
                            onOpenComments = {
                                commentModalPostId = post.id
                                onOpenCommentsForPost?.invoke(post.id)
                            },
                            onMessageAuthor = { onOpenChat(post.authorId) },
                            onReportOrBlock = { reportTarget = post },
                            onOpenReels = onOpenReelsTab,
                            authorAvatarUrl = authorAvatar,
                            showBusinessDetails = post.isBusinessPost,
                            isSaved = savedPostIds.contains(post.id),
                            onToggleSave = { onToggleSavePost(post.id) }
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .statusBarsPadding()
                ) {
                    // 1. Instagram Explore Rounded Pill Search Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF),
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        text = "بحث في LAIT PRO...",
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "بحث",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = "مسح البحث",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("explore_search_input")
                            )
                        }

                        val hasActiveAdvancedFilter = selectedAccountTypeFilter != "ALL" ||
                            selectedWilayaFilter != "الكل" ||
                            verifiedOnlyFilter
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (showAdvancedFilters || hasActiveAdvancedFilter) {
                                Color(0xFF0095F6).copy(alpha = 0.16f)
                            } else if (isDark) {
                                Color(0xFF262626)
                            } else {
                                Color(0xFFEFEFEF)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = { showAdvancedFilters = !showAdvancedFilters },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("explore_advanced_filters_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "فلاتر البحث المتقدم",
                                    tint = if (showAdvancedFilters || hasActiveAdvancedFilter) Color(0xFF0095F6) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (showAdvancedFilters) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("explore_advanced_filters_panel")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "بحث متقدم عن الأشخاص والشركات",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val accountTypes = listOf(
                                        "ALL" to "الكل",
                                        "STANDARD" to "أفراد",
                                        "BUSINESS" to "شركات",
                                        "INVESTOR" to "مستثمرون"
                                    )
                                    items(accountTypes, key = { it.first }) { (typeKey, label) ->
                                        FilterChip(
                                            selected = selectedAccountTypeFilter == typeKey,
                                            onClick = {
                                                selectedAccountTypeFilter = typeKey
                                                selectedCategory = ExploreCategory.PEOPLE
                                            },
                                            label = { Text(label, fontSize = 11.5.sp) },
                                            modifier = Modifier.testTag("filter_account_type_$typeKey")
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val wilayas = listOf("الكل", "الجزائر", "وهران", "قسنطينة", "سطيف", "البليدة", "عنابة", "بجاية")
                                    items(wilayas, key = { it }) { wil ->
                                        FilterChip(
                                            selected = selectedWilayaFilter == wil,
                                            onClick = { selectedWilayaFilter = wil },
                                            label = { Text(wil, fontSize = 11.5.sp) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("الحسابات الموثقة فقط", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    Switch(
                                        checked = verifiedOnlyFilter,
                                        onCheckedChange = {
                                            verifiedOnlyFilter = it
                                            if (it) selectedCategory = ExploreCategory.PEOPLE
                                        },
                                        modifier = Modifier.testTag("filter_verified_only_switch")
                                    )
                                }
                            }
                        }
                    }

                    // 2. Instagram Explore Category Filter Pills
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag("explore_category_chips")
                    ) {
                        items(ExploreCategory.entries, key = { it.name }) { category ->
                            val isSelected = selectedCategory == category
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else if (isDark) {
                                    Color(0xFF1F1F23)
                                } else {
                                    Color(0xFFF3F4F6)
                                },
                                border = if (isSelected) null else BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedCategory = category }
                                    .testTag("explore_chip_${category.name}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = category.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 3. Content Area: Accounts Directory OR Instagram Explore Mosaic Grid
                    if (selectedCategory == ExploreCategory.PEOPLE) {
                        if (filteredUsers.isEmpty()) {
                            ExploreEmptyPlaceholder(
                                icon = Icons.Default.Person,
                                title = "لا توجد حسابات مطابقة",
                                subtitle = "جرّب البحث باسم آخر أو ولاية أخرى"
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("explore_accounts_list")
                            ) {
                                items(filteredUsers, key = { it.id }) { user ->
                                    ExploreUserAccountRow(
                                        user = user,
                                        isFollowing = followingUserIds.contains(user.id),
                                        onToggleFollow = { onToggleFollowUser(user.id) },
                                        onOpenProfile = { onOpenPeerProfile(user) },
                                        onMessage = { onOpenChat(user.id) }
                                    )
                                }
                            }
                        }
                    } else {
                        if (filteredExploreItems.isEmpty()) {
                            ExploreEmptyPlaceholder(
                                icon = Icons.Outlined.Explore,
                                title = "لا توجد نتائج في الاستكشاف",
                                subtitle = "انشر صوراً أو ريلز جديدة أو ابحث بكلمة مختلفة"
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("explore_mosaic_grid")
                            ) {
                                if (searchQuery.isBlank() && selectedCategory == ExploreCategory.FOR_YOU && filteredUsers.isNotEmpty()) {
                                    item(key = "suggested_accounts_strip") {
                                        SuggestedAccountsCarousel(
                                            users = filteredUsers.take(10),
                                            followingUserIds = followingUserIds,
                                            onToggleFollowUser = onToggleFollowUser,
                                            onOpenProfile = onOpenPeerProfile
                                        )
                                    }
                                }

                                items(
                                    items = mosaicRows.indices.toList(),
                                    key = { idx ->
                                        when (val row = mosaicRows[idx]) {
                                            is ExploreMosaicRow.AsymmetricFive -> "asym_${row.tallFeatured.id}_$idx"
                                            is ExploreMosaicRow.UniformThree -> "row_${row.items.firstOrNull()?.id}_$idx"
                                        }
                                    }
                                ) { rowIdx ->
                                    when (val row = mosaicRows[rowIdx]) {
                                        is ExploreMosaicRow.AsymmetricFive -> {
                                            ExploreAsymmetricBlock(
                                                gridFour = row.gridFour,
                                                tallFeatured = row.tallFeatured,
                                                tallOnEnd = row.tallOnEnd,
                                                onPostClick = { post -> selectedDetailPostId = post.id }
                                            )
                                        }
                                        is ExploreMosaicRow.UniformThree -> {
                                            ExploreUniformThreeRow(
                                                posts = row.items,
                                                onPostClick = { post -> selectedDetailPostId = post.id }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Comments Bottom Sheet when browsing Explore Detail Feed
    commentModalPostId?.let { targetPostId ->
        val postCommentsList = commentsMap[targetPostId].orEmpty().map { stored ->
            PostComment(
                id = stored.id,
                authorId = stored.authorId,
                authorName = stored.authorName,
                authorAvatar = stored.authorAvatar,
                content = stored.content,
                timeAgo = formatStoryTimeAgo(stored.timestamp),
                likesCount = stored.likesCount,
                isLiked = stored.isLiked,
                parentCommentId = stored.parentCommentId,
                replyToAuthorId = stored.replyToAuthorId,
                replyToAuthorName = stored.replyToAuthorName,
                createdAt = stored.timestamp
            )
        }
        PostCommentsModal(
            postId = targetPostId,
            comments = postCommentsList,
            pagedComments = pagedPostComments,
            allUsers = users,
            onAddComment = { text -> onAddPostComment(targetPostId, text) },
            onAddReply = { parentId, replyToName, text ->
                onAddPostReply(targetPostId, parentId, replyToName, text)
            },
            onToggleCommentLike = { commentId -> onToggleCommentLike(targetPostId, commentId) },
            onDismiss = {
                commentModalPostId = null
                onOpenCommentsForPost?.invoke("")
            }
        )
    }

    // Report & Block Confirmation Dialog (wired to Firestore /moderation_reports)
    reportTarget?.let { targetPost ->
        var reportReason by remember(targetPost.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("الإبلاغ عن منشور ${targetPost.authorName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيُرسل البلاغ إلى لوحة الإدارة لمراجعة المحتوى المخالف.", fontSize = 13.sp)
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = { Text("سبب البلاغ...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reasonText = reportReason.trim().ifBlank { "محتوى غير مناسب" }
                        onSubmitModerationReport(
                            "POST",
                            targetPost.id,
                            targetPost.authorId,
                            targetPost.content.take(60).ifBlank { targetPost.authorName },
                            reasonText
                        )
                        reportTarget = null
                        Toast.makeText(context, "تم إرسال البلاغ للإدارة", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("إرسال بلاغ", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

private fun buildExploreMosaicRows(items: List<SocialPostEntity>): List<ExploreMosaicRow> {
    if (items.isEmpty()) return emptyList()
    val rows = mutableListOf<ExploreMosaicRow>()
    var index = 0
    var blockCount = 0

    while (index < items.size) {
        val remaining = items.size - index
        if (remaining >= 5) {
            val chunk = items.subList(index, index + 5)
            // Prefer putting a Reel or visual post in the tall 1x2 slot
            val tallItem = chunk.firstOrNull { it.isReel || PostMediaHelper.isVideoPathString(it.videoUrl) }
                ?: chunk.last()
            val fourItems = chunk.filter { it.id != tallItem.id }.take(4)
            rows.add(
                ExploreMosaicRow.AsymmetricFive(
                    gridFour = fourItems,
                    tallFeatured = tallItem,
                    tallOnEnd = blockCount % 2 == 0
                )
            )
            index += 5
            blockCount++
        } else {
            val rowChunk = items.subList(index, minOf(index + 3, items.size))
            rows.add(ExploreMosaicRow.UniformThree(items = rowChunk))
            index += rowChunk.size
        }
    }
    return rows
}

@Composable
private fun ExploreAsymmetricBlock(
    gridFour: List<SocialPostEntity>,
    tallFeatured: SocialPostEntity,
    tallOnEnd: Boolean,
    onPostClick: (SocialPostEntity) -> Unit
) {
    val gap = 2.dp
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cellSize = ((maxWidth - gap * 2) / 3f).coerceAtLeast(80.dp)
        val tallHeight = cellSize * 2 + gap
        val gridWidth = cellSize * 2 + gap

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            if (!tallOnEnd) {
                ExploreMosaicTile(
                    post = tallFeatured,
                    width = cellSize,
                    height = tallHeight,
                    onClick = { onPostClick(tallFeatured) }
                )
            }

            Column(
                modifier = Modifier.width(gridWidth),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    gridFour.getOrNull(0)?.let { p0 ->
                        ExploreMosaicTile(post = p0, width = cellSize, height = cellSize, onClick = { onPostClick(p0) })
                    }
                    gridFour.getOrNull(1)?.let { p1 ->
                        ExploreMosaicTile(post = p1, width = cellSize, height = cellSize, onClick = { onPostClick(p1) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    gridFour.getOrNull(2)?.let { p2 ->
                        ExploreMosaicTile(post = p2, width = cellSize, height = cellSize, onClick = { onPostClick(p2) })
                    }
                    gridFour.getOrNull(3)?.let { p3 ->
                        ExploreMosaicTile(post = p3, width = cellSize, height = cellSize, onClick = { onPostClick(p3) })
                    }
                }
            }

            if (tallOnEnd) {
                ExploreMosaicTile(
                    post = tallFeatured,
                    width = cellSize,
                    height = tallHeight,
                    onClick = { onPostClick(tallFeatured) }
                )
            }
        }
    }
}

@Composable
private fun ExploreUniformThreeRow(
    posts: List<SocialPostEntity>,
    onPostClick: (SocialPostEntity) -> Unit
) {
    val gap = 2.dp
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cellSize = ((maxWidth - gap * 2) / 3f).coerceAtLeast(80.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            posts.forEach { post ->
                ExploreMosaicTile(
                    post = post,
                    width = cellSize,
                    height = cellSize,
                    onClick = { onPostClick(post) }
                )
            }
        }
    }
}

@Composable
private fun ExploreMosaicTile(
    post: SocialPostEntity,
    width: Dp,
    height: Dp,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val hasVideo = post.isReel || PostMediaHelper.isVideoPathString(post.videoUrl)
    val initialThumb = remember(post.thumbnailUrl, post.imageUrl) {
        post.thumbnailUrl.ifBlank { post.imageUrl }
    }
    var resolvedThumb by remember(post.id, initialThumb, post.videoUrl) {
        mutableStateOf(initialThumb)
    }

    LaunchedEffect(post.id, post.videoUrl, initialThumb) {
        if (initialThumb.isBlank() && hasVideo && post.videoUrl.isNotBlank()) {
            val playable = PostMediaHelper.resolvePlayableVideoUri(context, post.videoUrl)
            if (playable.isNotBlank()) {
                val extracted = PostMediaHelper.extractVideoThumbnailDataUri(context, playable)
                if (!extracted.isNullOrBlank()) {
                    resolvedThumb = extracted
                }
            }
        }
    }

    val tilePalette = remember(post.id, isDark) {
        val palettes = listOf(
            listOf(Color(0xFF1E293B), Color(0xFF0F172A)),
            listOf(Color(0xFF312E81), Color(0xFF1E1B4B)),
            listOf(Color(0xFF064E3B), Color(0xFF022C22)),
            listOf(Color(0xFF701A75), Color(0xFF3B0764)),
            listOf(Color(0xFF7C2D12), Color(0xFF431407))
        )
        palettes[(post.id.hashCode().let { if (it < 0) -it else it }) % palettes.size]
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(if (isDark) Color(0xFF18181B) else Color(0xFFE4E4E7))
            .clickable(onClick = onClick)
            .testTag("explore_grid_tile_${post.id}")
    ) {
        if (resolvedThumb.isNotBlank() && !PostMediaHelper.isVideoPathString(resolvedThumb)) {
            SubcomposeAsyncImage(
                model = resolvedThumb,
                contentDescription = post.content.take(40),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(tilePalette))
                    )
                },
                error = {
                    ExploreTextTileFallback(post = post, palette = tilePalette)
                }
            )
        } else {
            ExploreTextTileFallback(post = post, palette = tilePalette)
        }

        // Subtle Bottom Scrim with author/likes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                    )
                )
                .padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = post.authorName,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (post.likesCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "${post.likesCount}",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Top-right Instagram Reel / Video / Business badge
        if (hasVideo || post.isBusinessPost) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            post.isReel -> Icons.Default.Movie
                            hasVideo -> Icons.Default.PlayArrow
                            else -> Icons.Default.Storefront
                        },
                        contentDescription = if (hasVideo) "فيديو" else "منشور أعمال",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExploreTextTileFallback(
    post: SocialPostEntity,
    palette: List<Color>
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(palette))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (post.content.isNotBlank()) {
            Text(
                text = post.content,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun SuggestedAccountsCarousel(
    users: List<UserProfileEntity>,
    followingUserIds: Set<String>,
    onToggleFollowUser: (String) -> Unit,
    onOpenProfile: (UserProfileEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        Text(
            text = "حسابات مقترحة لك",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(users, key = { it.id }) { user ->
                val isFollowing = followingUserIds.contains(user.id)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .width(136.dp)
                        .clickable { onOpenProfile(user) }
                        .testTag("explore_suggested_user_${user.id}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))
                                    )
                                )
                                .padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (user.avatarUrl.isNotBlank() &&
                                    (user.avatarUrl.startsWith("http") || user.avatarUrl.startsWith("data:") || user.avatarUrl.startsWith("content:") || user.avatarUrl.startsWith("file:"))
                                ) {
                                    AsyncImage(
                                        model = user.avatarUrl,
                                        contentDescription = user.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = user.name.take(1).uppercase().ifBlank { "I" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = user.name.ifBlank { "مستخدم" },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (user.verificationStatus.contains("VERIFIED")) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "موثق",
                                    tint = Color(0xFF0095F6),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Text(
                            text = user.handle.ifBlank { user.wilaya },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Button(
                            onClick = { onToggleFollowUser(user.id) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isFollowing) MaterialTheme.colorScheme.surfaceVariant else Color(0xFF0095F6),
                                contentColor = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                        ) {
                            Text(
                                text = if (isFollowing) "مُتابَع" else "متابعة",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreUserAccountRow(
    user: UserProfileEntity,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onOpenProfile: () -> Unit,
    onMessage: () -> Unit
) {
    val tier = remember(user.premiumTier) { PremiumTier.fromId(user.premiumTier) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProfile)
            .testTag("explore_user_row_${user.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(46.dp)
            ) {
                if (user.avatarUrl.isNotBlank() &&
                    (user.avatarUrl.startsWith("http") || user.avatarUrl.startsWith("data:") || user.avatarUrl.startsWith("content:") || user.avatarUrl.startsWith("file:"))
                ) {
                    AsyncImage(
                        model = user.avatarUrl,
                        contentDescription = user.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = user.name.take(1).uppercase().ifBlank { "I" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = user.name.ifBlank { "مستخدم LAIT PRO" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (user.verificationStatus.contains("VERIFIED")) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "موثق",
                            tint = Color(0xFF0095F6),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (tier != PremiumTier.FREE) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (tier == PremiumTier.PRO) AmberGold.copy(alpha = 0.22f) else Color(0xFF8B5CF6).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = tier.badgeLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = if (tier == PremiumTier.PRO) Color(0xFFB45309) else Color(0xFF8B5CF6),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = listOf(user.companyName, user.handle, user.wilaya)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }

            Button(
                onClick = onToggleFollow,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isFollowing) MaterialTheme.colorScheme.surfaceVariant else Color(0xFF0095F6),
                    contentColor = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 38.dp)
            ) {
                Text(
                    text = if (isFollowing) "مُتابَع" else "متابعة",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onMessage,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "مراسلة",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ExploreEmptyPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}
