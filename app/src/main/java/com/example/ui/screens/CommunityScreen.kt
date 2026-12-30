package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BlockedUser
import com.example.data.CommunityGroup
import com.example.data.DirectChat
import com.example.data.GroupMessage
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.FlixoraAvatar
import com.example.ui.components.FlixoraGradientButton
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.theme.FlixoraBg
import com.example.ui.theme.FlixoraBorder
import com.example.ui.theme.FlixoraCyan
import com.example.ui.theme.FlixoraCyanLight
import com.example.ui.theme.FlixoraError
import com.example.ui.theme.FlixoraPurple
import com.example.ui.theme.FlixoraPurpleLight
import com.example.ui.theme.FlixoraSuccess
import com.example.ui.theme.FlixoraSurface
import com.example.ui.theme.FlixoraSurfaceElevated
import com.example.ui.theme.FlixoraTextMuted
import com.example.ui.theme.FlixoraTextPrimary
import com.example.ui.theme.FlixoraTextSecondary
import com.example.viewmodel.FlixoraViewModel
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

enum class CommunityTab(val label: String) {
    MEMBERS("Members"),
    GROUP("Group Chat"),
    CHATS("Chats")
}

internal fun formatChatTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Sending..."
    val formatter = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return formatter.format(date)
}

@Composable
fun CommunityScreen(
    myProfile: UserProfile,
    allMembers: List<UserProfile>,
    viewModel: FlixoraViewModel,
    initialTab: CommunityTab = CommunityTab.MEMBERS,
    onOpenMemberProfile: (UserProfile) -> Unit,
    onOpenDirectChat: (UserProfile) -> Unit,
    onBackClick: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedIds = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val directChats by viewModel.directChatsState.collectAsStateWithLifecycle()
    val groupInfo by viewModel.communityGroupState.collectAsStateWithLifecycle()
    val groupMessagesState by viewModel.groupMessagesState.collectAsStateWithLifecycle()

    var pendingBlockTarget by remember { mutableStateOf<UserProfile?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FlixoraBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.testTag("community_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = FlixoraTextPrimary
                    )
                }
                Column {
                    Text(
                        text = "Community",
                        style = MaterialTheme.typography.headlineMedium,
                        color = FlixoraTextPrimary
                    )
                    Text(
                        text = "${allMembers.size} members • Group & Direct Chat",
                        style = MaterialTheme.typography.labelSmall,
                        color = FlixoraTextMuted
                    )
                }
            }
        }

        // 3-Tab Pill Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(FlixoraSurface)
                .border(1.dp, FlixoraBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CommunityTab.entries.forEach { tab ->
                val active = tab == selectedTab
                val bg by animateColorAsState(
                    if (active) FlixoraPurple.copy(alpha = 0.35f) else Color.Transparent,
                    label = "tabBg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = if (active) 1.dp else 0.dp,
                            color = if (active) FlixoraCyan.copy(alpha = 0.6f) else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedTab = tab }
                        .testTag("community_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) FlixoraCyanLight else FlixoraTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        when (selectedTab) {
            CommunityTab.MEMBERS -> MembersDirectoryTab(
                myUid = myProfile.uid,
                allMembers = allMembers,
                blockedUsers = blockedUsers,
                blockedIds = blockedIds,
                onMemberClick = onOpenMemberProfile,
                onChatClick = onOpenDirectChat,
                onBlockToggle = { member, isBlocked ->
                    if (isBlocked) {
                        viewModel.unblockMember(member.uid.ifBlank { member.docId }, member.username)
                    } else {
                        pendingBlockTarget = member
                    }
                }
            )
            CommunityTab.GROUP -> CommunityGroupTab(
                myProfile = myProfile,
                groupInfo = groupInfo,
                memberCount = allMembers.size,
                allMembers = allMembers,
                messagesState = groupMessagesState,
                blockedIds = blockedIds,
                isLeader = viewModel.isAdmin,
                viewModel = viewModel,
                onMemberClick = onOpenMemberProfile
            )
            CommunityTab.CHATS -> DirectChatsListTab(
                myUid = myProfile.uid,
                chats = directChats,
                allMembers = allMembers,
                blockedIds = blockedIds,
                onOpenChat = onOpenDirectChat,
                onBrowseMembers = { selectedTab = CommunityTab.MEMBERS }
            )
        }
    }

    pendingBlockTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingBlockTarget = null },
            containerColor = FlixoraSurface,
            title = { Text("Block @${target.username}?", color = FlixoraTextPrimary) },
            text = {
                Text(
                    "They will not be able to send you private messages, and their messages in the community group will be hidden for you. You can unblock them anytime.",
                    color = FlixoraTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.blockMember(target)
                        pendingBlockTarget = null
                    }
                ) {
                    Text("Block", color = FlixoraError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBlockTarget = null }) {
                    Text("Cancel", color = FlixoraTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MembersDirectoryTab(
    myUid: String,
    allMembers: List<UserProfile>,
    blockedUsers: List<BlockedUser>,
    blockedIds: Set<String>,
    onMemberClick: (UserProfile) -> Unit,
    onChatClick: (UserProfile) -> Unit,
    onBlockToggle: (UserProfile, Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showBlockedOnly by remember { mutableStateOf(false) }

    val filtered = remember(allMembers, searchQuery, showBlockedOnly, blockedIds) {
        val q = searchQuery.trim().lowercase(Locale.US)
        allMembers
            .filter { member ->
                val uid = member.uid.ifBlank { member.docId }
                val matchesBlocked = !showBlockedOnly || uid in blockedIds
                val matchesQuery = q.isEmpty() ||
                    member.fullName.lowercase(Locale.US).contains(q) ||
                    member.username.lowercase(Locale.US).contains(q) ||
                    member.usernameLower.contains(q)
                matchesBlocked && matchesQuery
            }
            .sortedWith(compareByDescending<UserProfile> { it.role == "admin" }.thenBy { it.fullName.lowercase(Locale.US) })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search members by name or @username", color = FlixoraTextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = FlixoraCyanLight) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = FlixoraTextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FlixoraCyan,
                unfocusedBorderColor = FlixoraBorder,
                focusedContainerColor = FlixoraSurface,
                unfocusedContainerColor = FlixoraSurface,
                focusedTextColor = FlixoraTextPrimary,
                unfocusedTextColor = FlixoraTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("community_member_search_input")
        )

        if (blockedUsers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (!showBlockedOnly) FlixoraPurple.copy(alpha = 0.3f) else FlixoraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, if (!showBlockedOnly) FlixoraCyan else FlixoraBorder, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showBlockedOnly = false }
                ) {
                    Text(
                        text = "All (${allMembers.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!showBlockedOnly) FlixoraCyanLight else FlixoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Surface(
                    color = if (showBlockedOnly) FlixoraError.copy(alpha = 0.25f) else FlixoraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .border(1.dp, if (showBlockedOnly) FlixoraError else FlixoraBorder, RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showBlockedOnly = true }
                ) {
                    Text(
                        text = "Blocked (${blockedUsers.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showBlockedOnly) FlixoraError else FlixoraTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Groups, null, tint = FlixoraTextMuted, modifier = Modifier.size(44.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No members match \"$searchQuery\"" else "No members found",
                        style = MaterialTheme.typography.titleMedium,
                        color = FlixoraTextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.uid.ifBlank { it.docId } }) { member ->
                    val uid = member.uid.ifBlank { member.docId }
                    val isMe = uid == myUid
                    val isBlocked = uid in blockedIds
                    val isLeader = member.role == "admin"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(FlixoraSurface)
                            .border(
                                1.dp,
                                when {
                                    isLeader -> FlixoraCyan.copy(alpha = 0.55f)
                                    isBlocked -> FlixoraError.copy(alpha = 0.45f)
                                    else -> FlixoraBorder
                                },
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { onMemberClick(member) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("community_member_${member.usernameLower}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlixoraAvatar(member.profilePic, member.fullName, size = 46.dp, showRing = isLeader)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isMe) "${member.fullName} (You)" else member.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = FlixoraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (member.hasContentAccess) {
                                    VerifiedBlueTick(size = 15.dp)
                                }
                                if (isLeader) {
                                    LeaderBadge()
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "@${member.username}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlixoraCyanLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (member.hasContentAccess) {
                                    VerifiedBlueTick(size = 13.dp)
                                }
                                if (isBlocked) {
                                    Text(
                                        text = "• Blocked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FlixoraError
                                    )
                                }
                            }
                        }

                        if (!isMe) {
                            IconButton(
                                onClick = { onChatClick(member) },
                                modifier = Modifier.testTag("chat_member_${member.usernameLower}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = "Chat with ${member.fullName}",
                                    tint = if (isBlocked) FlixoraTextMuted else FlixoraCyanLight,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { onBlockToggle(member, isBlocked) },
                                modifier = Modifier.testTag("block_member_${member.usernameLower}")
                            ) {
                                Icon(
                                    imageVector = if (isBlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                    contentDescription = if (isBlocked) "Unblock ${member.fullName}" else "Block ${member.fullName}",
                                    tint = if (isBlocked) FlixoraSuccess else FlixoraError.copy(alpha = 0.85f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityGroupTab(
    myProfile: UserProfile,
    groupInfo: CommunityGroup,
    memberCount: Int,
    allMembers: List<UserProfile>,
    messagesState: UiState<List<GroupMessage>>,
    blockedIds: Set<String>,
    isLeader: Boolean,
    viewModel: FlixoraViewModel,
    onMemberClick: (UserProfile) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var showEditGroupDialog by remember { mutableStateOf(false) }
    var pendingDeleteMsgId by remember { mutableStateOf<String?>(null) }
    val revealedBlockedMessages = remember { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val leaderMember = remember(allMembers) {
        allMembers.firstOrNull { it.role == "admin" }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Community Group Header & Leader Announcement
        Surface(
            color = FlixoraSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(FlixoraPurple.copy(alpha = 0.7f), FlixoraCyan.copy(alpha = 0.7f))),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(FlixoraPurple, FlixoraCyan))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Groups, null, tint = FlixoraTextPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = groupInfo.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = FlixoraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Leader: ${leaderMember?.fullName ?: "Ansh"} • $memberCount members",
                                style = MaterialTheme.typography.labelSmall,
                                color = FlixoraCyanLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isLeader) {
                        IconButton(
                            onClick = { showEditGroupDialog = true },
                            modifier = Modifier.testTag("edit_community_group_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit group", tint = FlixoraCyanLight, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (groupInfo.announcement.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(FlixoraPurple.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Campaign, null, tint = FlixoraCyanLight, modifier = Modifier.size(16.dp))
                        Text(
                            text = groupInfo.announcement,
                            style = MaterialTheme.typography.bodySmall,
                            color = FlixoraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Messages List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (messagesState) {
                is UiState.Loading -> CircularProgressIndicator(color = FlixoraCyanLight, modifier = Modifier.align(Alignment.Center))
                is UiState.Error -> Text(
                    text = messagesState.message,
                    color = FlixoraError,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                is UiState.Success -> {
                    if (messages.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Groups, null, tint = FlixoraTextMuted, modifier = Modifier.size(42.dp))
                            Text("Start the conversation!", style = MaterialTheme.typography.titleMedium, color = FlixoraTextPrimary)
                            Text("All FLIXORA members are in this group.", style = MaterialTheme.typography.bodySmall, color = FlixoraTextMuted)
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(messages, key = { it.messageId }) { msg ->
                                val isMine = msg.senderId == myProfile.uid
                                val isMsgFromLeader = msg.senderRole == "admin"
                                val isBlockedSender = !isMine && msg.senderId in blockedIds
                                val isRevealed = revealedBlockedMessages[msg.messageId] == true

                                if (isBlockedSender && !isRevealed) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(FlixoraSurface.copy(alpha = 0.6f))
                                            .clickable { revealedBlockedMessages[msg.messageId] = true }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.VisibilityOff, null, tint = FlixoraTextMuted, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Message from blocked member • Tap to view",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FlixoraTextMuted
                                        )
                                    }
                                } else {
                                    val senderProfile = allMembers.firstOrNull { it.uid == msg.senderId || it.docId == msg.senderId }
                                    GroupMessageBubble(
                                        message = msg,
                                        isMine = isMine,
                                        isFromLeader = isMsgFromLeader,
                                        isVerifiedEditor = senderProfile?.hasContentAccess == true,
                                        canDelete = isMine || isLeader,
                                        onSenderClick = {
                                            senderProfile?.let(onMemberClick)
                                        },
                                        onDeleteClick = { pendingDeleteMsgId = msg.messageId }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Message Composer
        ChatComposerBar(
            value = draft,
            onValueChange = { if (it.length <= 1000) draft = it },
            placeholder = "Message FLIXORA community...",
            sendTestTag = "group_send_button",
            inputTestTag = "group_message_input",
            onSend = {
                val textToSend = draft.trim()
                if (textToSend.isNotEmpty()) {
                    viewModel.sendGroupMessage(myProfile, textToSend) {
                        draft = ""
                    }
                }
            }
        )
    }

    if (showEditGroupDialog) {
        EditGroupDialog(
            current = groupInfo,
            onDismiss = { showEditGroupDialog = false },
            onSave = { name, desc, announcement ->
                viewModel.updateCommunityGroup(name, desc, announcement) {
                    showEditGroupDialog = false
                }
            }
        )
    }

    pendingDeleteMsgId?.let { msgId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMsgId = null },
            containerColor = FlixoraSurface,
            title = { Text("Delete message?", color = FlixoraTextPrimary) },
            text = { Text("This will remove the message for everyone in the group.", color = FlixoraTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteGroupMessage(msgId)
                    pendingDeleteMsgId = null
                }) {
                    Text("Delete", color = FlixoraError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMsgId = null }) {
                    Text("Cancel", color = FlixoraTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun GroupMessageBubble(
    message: GroupMessage,
    isMine: Boolean,
    isFromLeader: Boolean,
    isVerifiedEditor: Boolean,
    canDelete: Boolean,
    onSenderClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMine) {
            Box(modifier = Modifier.clickable(onClick = onSenderClick)) {
                FlixoraAvatar(message.senderAvatar, message.senderName, size = 32.dp, showRing = isFromLeader)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp
                    )
                )
                .background(
                    when {
                        isMine -> FlixoraPurple.copy(alpha = 0.34f)
                        isFromLeader -> FlixoraSurfaceElevated
                        else -> FlixoraSurface
                    }
                )
                .border(
                    1.dp,
                    when {
                        isFromLeader -> FlixoraCyan.copy(alpha = 0.65f)
                        isMine -> FlixoraPurpleLight.copy(alpha = 0.5f)
                        else -> FlixoraBorder
                    },
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isMine) "You" else message.senderName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isFromLeader) FlixoraCyanLight else FlixoraPurpleLight,
                    modifier = Modifier.clickable(enabled = !isMine, onClick = onSenderClick)
                )
                if (isVerifiedEditor) {
                    VerifiedBlueTick(size = 13.dp)
                }
                if (isFromLeader) {
                    LeaderBadge()
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = FlixoraTextPrimary
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatChatTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = FlixoraTextMuted
                )
                if (canDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete message",
                        tint = FlixoraTextMuted,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(16.dp)
                            .clickable(onClick = onDeleteClick)
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectChatsListTab(
    myUid: String,
    chats: List<DirectChat>,
    allMembers: List<UserProfile>,
    blockedIds: Set<String>,
    onOpenChat: (UserProfile) -> Unit,
    onBrowseMembers: () -> Unit
) {
    if (chats.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Chat, null, tint = FlixoraTextMuted, modifier = Modifier.size(48.dp))
                Text("No direct chats yet", style = MaterialTheme.typography.titleLarge, color = FlixoraTextPrimary)
                Text(
                    "Search FLIXORA members and start a 1-to-1 conversation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlixoraTextMuted
                )
                Spacer(Modifier.height(6.dp))
                FlixoraGradientButton(
                    text = "Browse Members",
                    onClick = onBrowseMembers,
                    modifier = Modifier.width(200.dp)
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(chats, key = { it.chatId }) { chat ->
            val otherUid = chat.participants.firstOrNull { it != myUid } ?: return@items
            val otherMember = allMembers.firstOrNull { it.uid == otherUid || it.docId == otherUid }
                ?: UserProfile(uid = otherUid, fullName = "FLIXORA Member", username = "member")
            val isBlocked = otherUid in blockedIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FlixoraSurface)
                    .border(1.dp, if (isBlocked) FlixoraError.copy(alpha = 0.4f) else FlixoraBorder, RoundedCornerShape(16.dp))
                    .clickable { onOpenChat(otherMember) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlixoraAvatar(otherMember.profilePic, otherMember.fullName, size = 48.dp, showRing = otherMember.role == "admin")
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = otherMember.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            color = FlixoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (otherMember.hasContentAccess) VerifiedBlueTick(size = 14.dp)
                        if (otherMember.role == "admin") LeaderBadge()
                    }
                    Text(
                        text = if (isBlocked) "Blocked • Tap to manage" else chat.lastMessage.ifBlank { "No messages yet" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isBlocked) FlixoraError else FlixoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatChatTime(chat.updatedAt),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = FlixoraTextMuted
                )
            }
        }
    }
}

@Composable
internal fun LeaderBadge() {
    Surface(
        color = FlixoraCyan.copy(alpha = 0.18f),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.border(0.8.dp, FlixoraCyan, RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Rounded.Star, null, tint = FlixoraCyanLight, modifier = Modifier.size(10.dp))
            Text(
                text = "LEADER",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                ),
                color = FlixoraCyanLight
            )
        }
    }
}

@Composable
internal fun ChatComposerBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    sendTestTag: String,
    inputTestTag: String,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FlixoraSurface)
            .border(width = 0.5.dp, color = FlixoraBorder)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = FlixoraTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            maxLines = 3,
            shape = RoundedCornerShape(22.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FlixoraCyan,
                unfocusedBorderColor = FlixoraBorder,
                focusedContainerColor = FlixoraBg,
                unfocusedContainerColor = FlixoraBg,
                focusedTextColor = FlixoraTextPrimary,
                unfocusedTextColor = FlixoraTextPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(inputTestTag)
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    if (value.isNotBlank()) Brush.linearGradient(listOf(FlixoraPurple, FlixoraCyan))
                    else Brush.linearGradient(listOf(FlixoraSurfaceElevated, FlixoraSurfaceElevated))
                )
                .clickable(enabled = value.isNotBlank(), onClick = onSend)
                .testTag(sendTestTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Send message",
                tint = if (value.isNotBlank()) FlixoraTextPrimary else FlixoraTextMuted,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun EditGroupDialog(
    current: CommunityGroup,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(current.name) }
    var description by remember { mutableStateOf(current.description) }
    var announcement by remember { mutableStateOf(current.announcement) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlixoraSurface,
        title = { Text("Leader Group Settings", color = FlixoraTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Group Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FlixoraCyan,
                        unfocusedBorderColor = FlixoraBorder,
                        focusedTextColor = FlixoraTextPrimary,
                        unfocusedTextColor = FlixoraTextPrimary
                    )
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 500) description = it },
                    label = { Text("Description") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FlixoraCyan,
                        unfocusedBorderColor = FlixoraBorder,
                        focusedTextColor = FlixoraTextPrimary,
                        unfocusedTextColor = FlixoraTextPrimary
                    )
                )
                OutlinedTextField(
                    value = announcement,
                    onValueChange = { if (it.length <= 500) announcement = it },
                    label = { Text("Pinned Announcement") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FlixoraCyan,
                        unfocusedBorderColor = FlixoraBorder,
                        focusedTextColor = FlixoraTextPrimary,
                        unfocusedTextColor = FlixoraTextPrimary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, description, announcement) }) {
                Text("Save", color = FlixoraCyanLight, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FlixoraTextSecondary)
            }
        }
    )
}
