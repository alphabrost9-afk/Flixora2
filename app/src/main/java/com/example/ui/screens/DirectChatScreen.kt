package com.example.ui.screens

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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DirectMessage
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.components.FlixoraAvatar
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
import com.example.ui.theme.FlixoraTextMuted
import com.example.ui.theme.FlixoraTextPrimary
import com.example.ui.theme.FlixoraTextSecondary
import com.example.viewmodel.FlixoraViewModel

@Composable
fun DirectChatScreen(
    myProfile: UserProfile,
    otherMember: UserProfile,
    viewModel: FlixoraViewModel,
    onOpenProfile: (UserProfile) -> Unit,
    onBackClick: () -> Unit
) {
    val otherUid = otherMember.uid.ifBlank { otherMember.docId }
    val messagesFlow = remember(otherUid) { viewModel.observeDirectMessages(otherUid) }
    val blockedByOtherFlow = remember(otherUid) { viewModel.observeIsBlockedBy(otherUid) }

    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val isBlockedByOther by blockedByOtherFlow.collectAsStateWithLifecycle(initialValue = false)
    val myBlockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val iBlockedOther = remember(myBlockedUsers, otherUid) {
        myBlockedUsers.any { it.blockedUid == otherUid }
    }

    var draft by remember { mutableStateOf("") }
    var showBlockDialog by remember { mutableStateOf(false) }
    var pendingDeleteMsgId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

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
                .background(FlixoraSurface)
                .border(width = 0.5.dp, color = FlixoraBorder)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("direct_chat_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = FlixoraTextPrimary
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenProfile(otherMember) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlixoraAvatar(otherMember.profilePic, otherMember.fullName, size = 40.dp, showRing = otherMember.role == "admin")
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = otherMember.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            color = FlixoraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (otherMember.hasContentAccess) VerifiedBlueTick(size = 15.dp)
                        if (otherMember.role == "admin") LeaderBadge()
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "@${otherMember.username}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FlixoraCyanLight
                        )
                        if (otherMember.hasContentAccess) VerifiedBlueTick(size = 13.dp)
                    }
                }
            }
            IconButton(
                onClick = {
                    if (iBlockedOther) {
                        viewModel.unblockMember(otherUid, otherMember.username)
                    } else {
                        showBlockDialog = true
                    }
                },
                modifier = Modifier.testTag("direct_chat_block_button")
            ) {
                Icon(
                    imageVector = if (iBlockedOther) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                    contentDescription = if (iBlockedOther) "Unblock member" else "Block member",
                    tint = if (iBlockedOther) FlixoraSuccess else FlixoraError
                )
            }
        }

        // Message List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val state = messagesState) {
                is UiState.Loading -> CircularProgressIndicator(color = FlixoraCyanLight, modifier = Modifier.align(Alignment.Center))
                is UiState.Error -> Text(
                    text = state.message,
                    color = FlixoraError,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Say hi to ${otherMember.fullName}!",
                                style = MaterialTheme.typography.titleMedium,
                                color = FlixoraTextPrimary
                            )
                            Text(
                                text = "Start your private FLIXORA chat below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlixoraTextMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.data, key = { it.messageId }) { msg ->
                                DirectMessageBubble(
                                    message = msg,
                                    isMine = msg.senderId == myProfile.uid,
                                    canDelete = msg.senderId == myProfile.uid || viewModel.isAdmin,
                                    onDeleteClick = { pendingDeleteMsgId = msg.messageId }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Blocked State Banner OR Message Composer
        when {
            iBlockedOther -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FlixoraSurface)
                        .border(0.5.dp, FlixoraBorder)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "You blocked @${otherMember.username}",
                        style = MaterialTheme.typography.titleSmall,
                        color = FlixoraError
                    )
                    OutlinedButton(
                        onClick = { viewModel.unblockMember(otherUid, otherMember.username) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("unblock_in_chat_button")
                    ) {
                        Text("Unblock to Chat", color = FlixoraSuccess)
                    }
                }
            }
            isBlockedByOther -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FlixoraSurface)
                        .border(0.5.dp, FlixoraBorder)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "You can no longer send messages to this member.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FlixoraTextMuted
                    )
                }
            }
            else -> {
                ChatComposerBar(
                    value = draft,
                    onValueChange = { if (it.length <= 1000) draft = it },
                    placeholder = "Message @${otherMember.username}...",
                    sendTestTag = "direct_send_button",
                    inputTestTag = "direct_message_input",
                    onSend = {
                        val textToSend = draft.trim()
                        if (textToSend.isNotEmpty()) {
                            viewModel.sendDirectMessage(myProfile, otherUid, textToSend) {
                                draft = ""
                            }
                        }
                    }
                )
            }
        }
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            containerColor = FlixoraSurface,
            title = { Text("Block @${otherMember.username}?", color = FlixoraTextPrimary) },
            text = {
                Text(
                    "Once blocked, neither of you can send direct messages until you unblock them.",
                    color = FlixoraTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.blockMember(otherMember)
                    showBlockDialog = false
                }) {
                    Text("Block", color = FlixoraError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancel", color = FlixoraTextSecondary)
                }
            }
        )
    }

    pendingDeleteMsgId?.let { msgId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMsgId = null },
            containerColor = FlixoraSurface,
            title = { Text("Delete message?", color = FlixoraTextPrimary) },
            text = { Text("This message will be permanently deleted.", color = FlixoraTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDirectMessage(otherUid, msgId)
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
private fun DirectMessageBubble(
    message: DirectMessage,
    isMine: Boolean,
    canDelete: Boolean,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp
                    )
                )
                .background(if (isMine) FlixoraPurple.copy(alpha = 0.34f) else FlixoraSurface)
                .border(
                    1.dp,
                    if (isMine) FlixoraPurpleLight.copy(alpha = 0.5f) else FlixoraBorder,
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 16.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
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
