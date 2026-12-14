package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.model.DailySnap
import com.example.data.model.GroupChat
import com.example.ui.components.ConversationReadReceiptBadge
import com.example.ui.components.CreateDailySnapDialog
import com.example.ui.components.DailySnapsSquareTray
import com.example.ui.components.ViewOnceDailySnapModal
import com.example.ui.components.formatStoryTimeAgo
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

private data class MessageThreadRow(
    val peer: UserProfileEntity,
    val latestMessage: EphemeralMessageEntity?,
    val unreadCount: Int
)

@Composable
fun MessagesScreen(
    peers: List<UserProfileEntity>,
    onSelectPeer: (UserProfileEntity) -> Unit,
    allMessages: List<EphemeralMessageEntity> = emptyList(),
    currentUserId: String = "",
    typingPeerIds: Set<String> = emptySet(),
    onSimulateAllRead: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onViewPeerProfile: (UserProfileEntity) -> Unit = {},
    onStartVideoCall: (UserProfileEntity) -> Unit = {},
    groups: List<GroupChat> = emptyList(),
    onCreateGroup: (name: String, description: String, discoverable: Boolean, ephemeral24h: Boolean) -> Unit = { _, _, _, _ -> },
    onOpenGroup: (GroupChat) -> Unit = {},
    onRequestJoinGroup: (GroupChat) -> Unit = {},
    onCancelJoinRequest: (GroupChat) -> Unit = {},
    onCleanExpiredNow: (() -> Unit)? = null,
    voiceRooms: List<VoiceRoomEntity> = emptyList(),
    onJoinVoiceRoom: (VoiceRoomEntity) -> Unit = {},
    onCreateVoiceRoom: (title: String, topic: String, pitchGoal: String, region: String) -> Unit = { _, _, _, _ -> },
    dailySnaps: List<DailySnap> = emptyList(),
    currentUserAvatar: String = "",
    onSendDailySnap: (mediaUri: String, caption: String, onDone: (Result<DailySnap>) -> Unit) -> Unit = { _, _, onDone ->
        onDone(Result.failure(IllegalStateException("Unavailable")))
    },
    onMarkDailySnapViewed: (snapId: String) -> Unit = {},
    onReactDailySnap: (snapId: String, emoji: String) -> Unit = { _, _ -> },
    onDeleteDailySnap: (snapId: String) -> Unit = {},
    currentUserHandle: String = "",
    incomingFriendRequests: List<com.example.data.model.FriendRequestItem> = emptyList(),
    onAcceptFriendRequest: (com.example.data.model.FriendRequestItem) -> Unit = {},
    onDeclineFriendRequest: (com.example.data.model.FriendRequestItem) -> Unit = {},
    onOpenAccountSwitcher: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedSectionIndex by remember { mutableIntStateOf(0) } // 0 = Direct, 1 = Groups, 2 = Voice Rooms, 3 = Requests
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showCreateDailySnapDialog by remember { mutableStateOf(false) }
    var showHeaderOptionsMenu by remember { mutableStateOf(false) }
    var isSendingDailySnap by remember { mutableStateOf(false) }
    var activeSnapViewerSession by remember { mutableStateOf<Pair<List<DailySnap>, Boolean>?>(null) }

    val discoverablePeers = remember(peers, currentUserId) {
        peers.filter { it.id.isNotBlank() && (currentUserId.isBlank() || it.id != currentUserId) }
    }

    val threadRows = remember(peers, allMessages, currentUserId, searchQuery) {
        val peerMap = peers
            .filter { it.id.isNotBlank() && (currentUserId.isBlank() || it.id != currentUserId) }
            .associateBy { it.id }
            .toMutableMap()

        // Strictly scope messages to the signed-in account so no cross-account chats can ever appear
        val accountMessages = if (currentUserId.isBlank()) {
            emptyList()
        } else {
            allMessages.filter { msg ->
                (msg.senderId == currentUserId && msg.receiverId.isNotBlank() && msg.receiverId != currentUserId) ||
                    (msg.receiverId == currentUserId && msg.senderId.isNotBlank() && msg.senderId != currentUserId)
            }
        }

        accountMessages.forEach { msg ->
            val otherId = if (msg.senderId == currentUserId) msg.receiverId else msg.senderId
            if (otherId.isNotBlank() && otherId != currentUserId && !peerMap.containsKey(otherId)) {
                val fallbackName = if (msg.senderId == otherId && msg.senderName.isNotBlank()) {
                    msg.senderName
                } else {
                    "مستخدم litpro"
                }
                peerMap[otherId] = UserProfileEntity(
                    id = otherId,
                    name = fallbackName,
                    handle = "@${otherId.take(6)}"
                )
            }
        }

        val rows = peerMap.values.map { peer ->
            val conversationMessages = accountMessages.filter { msg ->
                (msg.senderId == peer.id && msg.receiverId == currentUserId) ||
                    (msg.senderId == currentUserId && msg.receiverId == peer.id)
            }.sortedByDescending { it.createdAt }

            val latest = conversationMessages.firstOrNull()
            val unread = conversationMessages.count { msg ->
                msg.senderId == peer.id && !msg.isRead && !msg.isSelfDestructed
            }
            MessageThreadRow(
                peer = peer,
                latestMessage = latest,
                unreadCount = unread
            )
        }

        val query = searchQuery.trim()
        // Per-account isolation: show ONLY existing conversations by default; discoverable peers appear only during explicit search or New Chat picker.
        val filtered = if (query.isBlank()) {
            rows.filter { it.latestMessage != null }
        } else {
            rows.filter { row ->
                row.peer.name.contains(query, ignoreCase = true) ||
                    row.peer.handle.contains(query, ignoreCase = true) ||
                    row.peer.companyName.contains(query, ignoreCase = true) ||
                    row.peer.wilaya.contains(query, ignoreCase = true) ||
                    row.latestMessage?.content?.contains(query, ignoreCase = true) == true
            }
        }

        filtered.sortedWith(
            compareByDescending<MessageThreadRow> { it.unreadCount > 0 }
                .thenByDescending { it.latestMessage?.createdAt ?: 0L }
                .thenBy { it.peer.name }
        )
    }

    val filteredGroups = remember(groups, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) groups
        else groups.filter { g ->
            g.name.contains(q, ignoreCase = true) ||
                g.description.contains(q, ignoreCase = true) ||
                g.leaderName.contains(q, ignoreCase = true)
        }
    }
    val myGroups = remember(filteredGroups, currentUserId) {
        filteredGroups.filter { it.isMember(currentUserId) || it.leaderId == currentUserId }
    }
    val discoverableGroups = remember(filteredGroups, currentUserId) {
        filteredGroups.filter { !it.isMember(currentUserId) && it.leaderId != currentUserId }
    }
    val leaderPendingTotal = remember(groups, currentUserId) {
        groups.filter { it.leaderId == currentUserId }.sumOf { it.pendingMemberIds.size }
    }

    val totalUnread = remember(threadRows) { threadRows.sumOf { it.unreadCount } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDark) Color.Black else Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("messages_screen")
    ) {
        // Instagram DM Header: [@handle v •]  ...  [•••] [Compose]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("messages_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (onOpenAccountSwitcher != null) {
                                Modifier.clickable { onOpenAccountSwitcher() }
                            } else Modifier
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("messages_account_switcher_button")
                ) {
                    Text(
                        text = currentUserHandle.trim().removePrefix("@").ifBlank { strings.messagesTitle },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "تبديل الحساب",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    if (totalUnread > 0 || incomingFriendRequests.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    IconButton(
                        onClick = { showHeaderOptionsMenu = true },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("messages_header_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "خيارات البريد",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = showHeaderOptionsMenu,
                        onDismissRequest = { showHeaderOptionsMenu = false }
                    ) {
                        if (onSimulateAllRead != null) {
                            DropdownMenuItem(
                                text = { Text("تحديد الكل كمقروء") },
                                onClick = {
                                    onSimulateAllRead()
                                    showHeaderOptionsMenu = false
                                }
                            )
                        }
                        if (onCleanExpiredNow != null) {
                            DropdownMenuItem(
                                text = { Text(strings.cleanExpiredNow) },
                                onClick = {
                                    onCleanExpiredNow()
                                    showHeaderOptionsMenu = false
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { showNewChatDialog = true },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("messages_new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = "بدء محادثة جديدة",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
        }

        // Instagram Pill Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = strings.messagesSearchHint,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF),
                unfocusedContainerColor = if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF),
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("messages_search_input")
        )

        // Notes / Daily Snaps Top Strip & Filter Pills Strip on Direct or All Inbox Views
        val pillBgSelected = if (isDark) Color(0xFF262626) else Color(0xFFEFEFEF)
        val pillBgUnselected = Color.Transparent
        val pillBorderColor = if (isDark) Color(0xFF33333A) else Color(0xFFE2E8F0)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("messages_filter_row")
        ) {
            if (onCleanExpiredNow != null) {
                item(key = "filter_ttl_pill") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDark) Color(0xFF1F1F24) else Color(0xFFF3F4F6),
                        border = BorderStroke(1.dp, pillBorderColor),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCleanExpiredNow() }
                            .testTag("firestore_ttl_clean_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = strings.cleanExpiredNow,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            item(key = "tab_direct") {
                val isDirect = selectedSectionIndex == 0
                Box(contentAlignment = Alignment.TopEnd) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDirect) pillBgSelected else pillBgUnselected,
                        border = BorderStroke(1.dp, if (isDirect) Color.Transparent else pillBorderColor),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedSectionIndex = 0 }
                            .testTag("messages_direct_tab")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "الأساسي",
                                fontSize = 13.sp,
                                fontWeight = if (isDirect) FontWeight.Bold else FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                    if (totalUnread > 0) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFEF4444),
                            modifier = Modifier
                                .offset(x = 4.dp, y = (-4).dp)
                                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = "$totalUnread",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item(key = "tab_requests") {
                val isRequests = selectedSectionIndex == 3
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isRequests) pillBgSelected else pillBgUnselected,
                    border = BorderStroke(1.dp, if (isRequests) Color.Transparent else pillBorderColor),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedSectionIndex = 3 }
                        .testTag("messages_requests_tab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (incomingFriendRequests.isNotEmpty()) {
                                "الطلبات (${incomingFriendRequests.size})"
                            } else {
                                "الطلبات"
                            },
                            fontSize = 13.sp,
                            fontWeight = if (isRequests) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            item(key = "tab_groups") {
                val isGroups = selectedSectionIndex == 1
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isGroups) pillBgSelected else pillBgUnselected,
                    border = BorderStroke(1.dp, if (isGroups) Color.Transparent else pillBorderColor),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedSectionIndex = 1 }
                        .testTag("messages_groups_tab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = strings.groupsTab,
                            fontSize = 13.sp,
                            fontWeight = if (isGroups) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        if (leaderPendingTotal > 0) {
                            Badge(containerColor = MaterialTheme.colorScheme.error) {
                                Text("$leaderPendingTotal", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            item(key = "tab_voice_rooms") {
                val isVoiceRooms = selectedSectionIndex == 2
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isVoiceRooms) pillBgSelected else pillBgUnselected,
                    border = BorderStroke(1.dp, if (isVoiceRooms) Color.Transparent else pillBorderColor),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedSectionIndex = 2 }
                        .testTag("messages_voice_rooms_tab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "غرف صوتية",
                            fontSize = 13.sp,
                            fontWeight = if (isVoiceRooms) FontWeight.Bold else FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (selectedSectionIndex == 3) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("messages_requests_content"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (incomingFriendRequests.isEmpty()) {
                        item(key = "requests_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "لا توجد طلبات رسائل أو صداقة حالياً",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else {
                        items(incomingFriendRequests, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (req.senderAvatar.isNotBlank()) {
                                            AsyncImage(
                                                model = req.senderAvatar,
                                                contentDescription = req.senderName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Default.Person, contentDescription = null)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.senderName.ifBlank { "مستخدم litpro" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = req.senderHandle.ifBlank { "طلب صداقة ومراسلة" },
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = { onAcceptFriendRequest(req) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0095F6)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 36.dp)
                                    ) {
                                        Text("قبول", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onDeclineFriendRequest(req) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 36.dp)
                                    ) {
                                        Text("رفض", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedSectionIndex == 2) {
                VoiceRoomsScreen(
                    rooms = voiceRooms,
                    onJoinRoom = onJoinVoiceRoom,
                    onCreateRoom = onCreateVoiceRoom,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("voice_rooms_tab_content")
                )
            } else if (selectedSectionIndex == 1) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("groups_tab_content"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 36.dp)
                ) {
                    item(key = "create_group_header") {
                        Button(
                            onClick = { showCreateGroupDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("create_group_button")
                        ) {
                            Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.createGroupBtn, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (myGroups.isEmpty() && discoverableGroups.isEmpty()) {
                        item(key = "groups_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp)
                                    .testTag("groups_empty_state"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = IndigoAccent.copy(alpha = 0.12f),
                                    modifier = Modifier.size(60.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Groups,
                                            contentDescription = null,
                                            tint = IndigoAccent,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Text(strings.noGroupsTitle, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                Text(
                                    text = strings.noGroupsDesc,
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (myGroups.isNotEmpty()) {
                        item(key = "my_groups_title") {
                            Text(
                                text = "${strings.myGroupsTitle} (${myGroups.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        items(myGroups, key = { "my_grp_${it.groupId}" }) { group ->
                            val role = group.roleOf(currentUserId)
                            val isLeader = group.leaderId == currentUserId
                            Surface(
                                onClick = { onOpenGroup(group) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("group_card_${group.groupId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = IndigoAccent.copy(alpha = 0.14f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Groups,
                                                contentDescription = group.name,
                                                tint = IndigoAccent
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = group.name,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (role != null) {
                                                GroupRoleBadge(
                                                    role = role,
                                                    label = strings.groupRoleLabel(role.id)
                                                )
                                            }
                                        }
                                        Text(
                                            text = group.lastMessagePreview.ifBlank { group.description.ifBlank { strings.groupJoinedMemberHint } },
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isLeader && group.pendingMemberIds.isNotEmpty()) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                                            Text("${group.pendingMemberIds.size}", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (discoverableGroups.isNotEmpty()) {
                        item(key = "discover_groups_title") {
                            Text(
                                text = "${strings.discoverGroupsTitle} (${discoverableGroups.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black,
                                color = IndigoAccent
                            )
                        }
                        items(discoverableGroups, key = { "disc_grp_${it.groupId}" }) { group ->
                            val isPending = group.isPending(currentUserId)
                            Surface(
                                onClick = { onOpenGroup(group) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_group_card_${group.groupId}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(group.name, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                            Text(
                                                text = "${strings.roleLeader}: ${group.leaderName} • ${group.memberIds.size}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isPending) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = AmberGold.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = strings.pendingApprovalBadge,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AmberGold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (group.description.isNotBlank()) {
                                        Text(
                                            text = group.description,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isPending) {
                                            OutlinedButton(
                                                onClick = { onCancelJoinRequest(group) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("cancel_join_${group.groupId}")
                                            ) {
                                                Text(strings.cancelJoinRequestBtn, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onRequestJoinGroup(group) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("request_join_${group.groupId}")
                                            ) {
                                                Text(strings.requestJoinBtn, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag(if (threadRows.isEmpty()) "messages_direct_lazy_column" else "messages_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 28.dp)
                ) {
                    item(key = "daily_snaps_tray_header") {
                        DailySnapsSquareTray(
                            dailySnaps = dailySnaps,
                            currentUserId = currentUserId,
                            currentUserAvatar = currentUserAvatar,
                            onOpenCreateSnap = { showCreateDailySnapDialog = true },
                            onOpenPersonSnaps = { group ->
                                if (group.unseenSnaps.isNotEmpty()) {
                                    activeSnapViewerSession = group.unseenSnaps to false
                                }
                            },
                            onOpenMySnaps = { myList ->
                                if (myList.isNotEmpty()) {
                                    activeSnapViewerSession = myList to true
                                }
                            },
                            onLockedSnapTapped = {
                                android.widget.Toast.makeText(
                                    context,
                                    strings.snapViewOnceWarning,
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            onOpenSnapsBoard = { unseenQueue ->
                                if (unseenQueue.isNotEmpty()) {
                                    activeSnapViewerSession = unseenQueue to false
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        "لا توجد لقطات جديدة حالياً • تُحذف اللقطة تلقائياً بعد مشاهدتها أو مرور 24 ساعة",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }

                    if (threadRows.isEmpty()) {
                        item(key = "messages_empty_state_item") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .testTag("messages_empty_state"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = strings.messagesEmptyTitle,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = strings.messagesEmptySubtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { showNewChatDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("start_new_chat_button")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("بدء محادثة جديدة", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                    item(key = "messages_section_subheader") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (currentUserHandle.isNotBlank()) strings.messagesTitle else "المحادثات",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (totalUnread > 0) {
                                Text(
                                    text = "$totalUnread غير مقروءة",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0095F6)
                                )
                            }
                        }
                    }
                    items(threadRows, key = { it.peer.id }) { row ->
                        val peer = row.peer
                        val latestMessage = row.latestMessage
                        val unreadCount = row.unreadCount
                        val isLastMsgByMe = latestMessage != null &&
                            currentUserId.isNotBlank() &&
                            latestMessage.senderId == currentUserId
                        val hasUnreadIncoming = unreadCount > 0 ||
                            (latestMessage != null && !latestMessage.isRead && !isLastMsgByMe)

                        Surface(
                            onClick = { onSelectPeer(peer) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("conversation_card_${peer.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clickable { onViewPeerProfile(peer) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val hasPhoto = peer.avatarUrl.isNotBlank() &&
                                            (peer.avatarUrl.startsWith("http") ||
                                                peer.avatarUrl.startsWith("file") ||
                                                peer.avatarUrl.startsWith("content") ||
                                                peer.avatarUrl.startsWith("data:"))
                                        if (hasPhoto) {
                                            AsyncImage(
                                                model = peer.avatarUrl,
                                                contentDescription = peer.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = peer.name,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981))
                                            .border(2.dp, if (isDark) Color.Black else Color.White, CircleShape)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = peer.name.ifBlank { "مستخدم litpro" },
                                            fontWeight = if (hasUnreadIncoming) FontWeight.Bold else FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (peer.verificationStatus.contains("VERIFIED")) {
                                            Icon(
                                                imageVector = Icons.Default.Verified,
                                                contentDescription = "Verified",
                                                tint = Color(0xFF0095F6),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    val isPeerTyping = typingPeerIds.contains(peer.id)
                                    if (isPeerTyping) {
                                        Text(
                                            text = strings.typingNow,
                                            fontSize = 13.sp,
                                            color = Color(0xFF10B981),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("messages_typing_indicator_${peer.id}")
                                        )
                                    } else if (latestMessage != null) {
                                        val timeLabel = remember(latestMessage.createdAt) {
                                            formatStoryTimeAgo(latestMessage.createdAt)
                                        }
                                        val snippetText = remember(latestMessage, isLastMsgByMe, strings.youPrefix) {
                                            val raw = when (latestMessage.mediaType) {
                                                "IMAGE" -> {
                                                    val parts = latestMessage.content.split("|")
                                                    val cap = if (parts.size > 1 && parts[1].isNotBlank()) ": ${parts[1]}" else ""
                                                    "📷 أرسل صورة$cap"
                                                }
                                                "VIDEO" -> {
                                                    val parts = latestMessage.content.split("|")
                                                    val cap = if (parts.size > 1 && parts[1].isNotBlank()) ": ${parts[1]}" else ""
                                                    "🎥 أرسل فيديو$cap"
                                                }
                                                "VOICE" -> "🎙️ رسالة صوتية (${latestMessage.content.ifBlank { "00:15" }})"
                                                "BURN_ON_READ" -> "🔥 رسالة سريعة مؤقتة"
                                                "LOCATION" -> {
                                                    val decrypted = com.example.service.CallNotificationHelper.decryptNotificationPayload(
                                                        rawContent = latestMessage.content,
                                                        senderId = latestMessage.senderId,
                                                        receiverId = latestMessage.receiverId
                                                    ).ifBlank { latestMessage.content }
                                                    val parsedLoc = com.example.util.TransportLocationHelper.parseChatLocationPayload(decrypted)
                                                    if (parsedLoc != null) {
                                                        val prefix = when (parsedLoc.resolvedPurpose) {
                                                            com.example.util.TransportLocationPurpose.PICKUP -> "🚕 نقطة انطلاق"
                                                            com.example.util.TransportLocationPurpose.MEETUP -> "📍 نقطة التقاء"
                                                            com.example.util.TransportLocationPurpose.DROPOFF -> "🏁 وجهة توصيل"
                                                            com.example.util.TransportLocationPurpose.GENERAL -> "📍 موقع"
                                                        }
                                                        "$prefix: ${parsedLoc.address}"
                                                    } else {
                                                        "📍 موقع على الخريطة"
                                                    }
                                                }
                                                else -> com.example.service.CallNotificationHelper.decryptNotificationPayload(
                                                    rawContent = latestMessage.content,
                                                    senderId = latestMessage.senderId,
                                                    receiverId = latestMessage.receiverId
                                                ).ifBlank { latestMessage.content }
                                            }
                                            if (isLastMsgByMe) "${strings.youPrefix}$raw" else raw
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            ConversationReadReceiptBadge(
                                                isLastMessageByMe = isLastMsgByMe,
                                                isRead = latestMessage.isRead,
                                                readAt = latestMessage.readAt,
                                                unreadCount = unreadCount
                                            )
                                            Text(
                                                text = snippetText,
                                                fontSize = 13.sp,
                                                color = if (hasUnreadIncoming) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                                                },
                                                fontWeight = if (hasUnreadIncoming) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Text(
                                                text = "· $timeLabel",
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                maxLines = 1
                                            )
                                        }
                                    } else {
                                        val subtitle = listOf(peer.handle, peer.wilaya)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                            .ifBlank { strings.tapToStartChat }
                                        Text(
                                            text = subtitle,
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (hasUnreadIncoming) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF0095F6),
                                            modifier = Modifier
                                                .testTag("unread_dot_${peer.id}")
                                                .size(9.dp)
                                        ) {}
                                    }

                                    IconButton(
                                        onClick = { onViewPeerProfile(peer) },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .testTag("messages_view_profile_${peer.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AccountCircle,
                                            contentDescription = peer.name,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            modifier = Modifier.size(22.dp)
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

    if (showCreateDailySnapDialog) {
        CreateDailySnapDialog(
            isSending = isSendingDailySnap,
            onDismiss = { showCreateDailySnapDialog = false },
            onConfirmSend = { mediaUri, caption ->
                isSendingDailySnap = true
                onSendDailySnap(mediaUri, caption) { result ->
                    isSendingDailySnap = false
                    if (result.isSuccess) {
                        showCreateDailySnapDialog = false
                        android.widget.Toast.makeText(
                            context,
                            strings.snapSentSuccess,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            result.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }

    activeSnapViewerSession?.let { (sessionSnaps, isOwnerPreview) ->
        ViewOnceDailySnapModal(
            snaps = sessionSnaps,
            currentUserId = currentUserId,
            isOwnerPreview = isOwnerPreview,
            liveSnapsLookup = dailySnaps,
            onMarkSnapViewed = onMarkDailySnapViewed,
            onReactSnap = { snapId, emoji ->
                onReactDailySnap(snapId, emoji)
                android.widget.Toast.makeText(
                    context,
                    "$emoji ${strings.snapReactSentNotice}",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onDeleteMySnap = onDeleteDailySnap,
            onDismiss = { activeSnapViewerSession = null }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name, desc, discoverable, eph24h ->
                showCreateGroupDialog = false
                onCreateGroup(name, desc, discoverable, eph24h)
            }
        )
    }

    if (showNewChatDialog) {
        NewChatPickerDialog(
            peers = discoverablePeers,
            onSelectPeer = { selected ->
                showNewChatDialog = false
                onSelectPeer(selected)
            },
            onDismiss = { showNewChatDialog = false }
        )
    }
}

@Composable
private fun NewChatPickerDialog(
    peers: List<UserProfileEntity>,
    onSelectPeer: (UserProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var pickerQuery by remember { mutableStateOf("") }
    val filtered = remember(peers, pickerQuery) {
        val q = pickerQuery.trim()
        if (q.isBlank()) peers
        else peers.filter { p ->
            p.name.contains(q, ignoreCase = true) ||
                p.handle.contains(q, ignoreCase = true) ||
                p.wilaya.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("new_chat_picker_dialog"),
        title = { Text("بدء محادثة جديدة", fontWeight = FontWeight.Black, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pickerQuery,
                    onValueChange = { pickerQuery = it },
                    placeholder = { Text("ابحث بالاسم أو @المعرف...", fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_picker_search")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "لا يوجد مستخدمون متاحون حالياً لبدء محادثة.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { "picker_${it.id}" }) { peer ->
                            Surface(
                                onClick = { onSelectPeer(peer) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_chat_peer_${peer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = IndigoAccent.copy(alpha = 0.14f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = peer.name.take(1).ifBlank { "L" }.uppercase(),
                                                fontWeight = FontWeight.Bold,
                                                color = IndigoAccent
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.name.ifBlank { "مستخدم litpro" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf(peer.handle, peer.wilaya)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, discoverable: Boolean, ephemeral24h: Boolean) -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var isDiscoverable by remember { mutableStateOf(true) }
    var isEphemeral24h by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("create_group_dialog"),
        title = { Text(strings.createGroupBtn, fontWeight = FontWeight.Black, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.leaderAdmissionBanner,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = IndigoAccent
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.groupNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(strings.groupDescLabel) },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_desc_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.discoverableGroupToggle, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = isDiscoverable, onCheckedChange = { isDiscoverable = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.groupEphemeral24hLabel, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = isEphemeral24h, onCheckedChange = { isEphemeral24h = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), desc.trim(), isDiscoverable, isEphemeral24h) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("create_group_confirm_button")
            ) {
                Text(strings.save, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(strings.cancel)
            }
        }
    )
}
