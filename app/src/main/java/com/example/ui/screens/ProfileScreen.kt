package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SocialSettings
import com.example.data.UserProfile
import com.example.data.encodeAvatarToDataUri
import com.example.data.formatJoinedDate
import com.example.data.openExternalUrl
import com.example.ui.components.DeveloperCredit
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
import com.example.ui.theme.FlixoraVerifiedBlue
import com.example.viewmodel.FlixoraViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profile: UserProfile,
    isOwnProfile: Boolean,
    socialSettings: SocialSettings,
    allMembers: List<UserProfile>,
    viewModel: FlixoraViewModel,
    onOpenMemberProfile: (UserProfile) -> Unit,
    onOpenCommunity: () -> Unit = {},
    onMessageMember: (UserProfile) -> Unit = {},
    onOpenAdminPanel: () -> Unit,
    onSignOut: () -> Unit,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showEditSheet by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val targetUid = profile.uid.ifBlank { profile.docId }
    val isMemberBlocked = remember(blockedUsers, targetUid) {
        blockedUsers.any { it.blockedUid == targetUid }
    }

    val igUrl = if (profile.instagramLink.isNotBlank()) profile.instagramLink else socialSettings.instagramLink
    val tgUrl = if (profile.telegramLink.isNotBlank()) profile.telegramLink else socialSettings.telegramLink

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FlixoraBg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBackButton) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = FlixoraTextPrimary)
                    }
                }
                Text(
                    text = if (isOwnProfile) "My Profile" else "@${profile.username}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = FlixoraTextPrimary,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            if (isOwnProfile) {
                IconButton(
                    onClick = { showEditSheet = true },
                    modifier = Modifier.testTag("edit_profile_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", tint = FlixoraCyanLight)
                }
            }
        }

        // Gradient Hero Profile Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(FlixoraPurple.copy(alpha = 0.22f), FlixoraSurface)
                    )
                )
                .border(1.dp, FlixoraBorder, RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FlixoraAvatar(
                profilePic = profile.profilePic,
                contentDescription = "${profile.fullName} avatar",
                size = 102.dp,
                showRing = true
            )
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = profile.fullName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = FlixoraTextPrimary,
                    textAlign = TextAlign.Center
                )
                if (profile.hasContentAccess) {
                    VerifiedBlueTick(size = 19.dp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "@${profile.username}",
                    style = MaterialTheme.typography.titleSmall,
                    color = FlixoraCyanLight
                )
                if (profile.hasContentAccess) {
                    VerifiedBlueTick(size = 15.dp)
                }
            }
            if (profile.role == "admin") {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = FlixoraPurple.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, FlixoraCyan, RoundedCornerShape(999.dp))
                ) {
                    Text(
                        text = "GROUP LEADER",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = FlixoraCyanLight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            } else if (profile.hasContentAccess) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = FlixoraVerifiedBlue.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.border(1.dp, FlixoraVerifiedBlue, RoundedCornerShape(999.dp))
                ) {
                    Text(
                        text = "VERIFIED EDITOR",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = FlixoraVerifiedBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            if (profile.bio.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = profile.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FlixoraTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, null, tint = FlixoraTextMuted, modifier = Modifier.size(15.dp))
                Text(
                    text = "Joined ${formatJoinedDate(profile.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FlixoraTextMuted
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Message & Block controls when viewing another member's profile
        if (!isOwnProfile) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlixoraGradientButton(
                    text = "Message",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    onClick = { onMessageMember(profile) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    testTag = "profile_message_member_button"
                )
                OutlinedButton(
                    onClick = {
                        if (isMemberBlocked) {
                            viewModel.unblockMember(targetUid, profile.username)
                        } else {
                            showBlockDialog = true
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("profile_block_member_button")
                ) {
                    Icon(
                        imageVector = if (isMemberBlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                        contentDescription = null,
                        tint = if (isMemberBlocked) FlixoraSuccess else FlixoraError,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isMemberBlocked) "Unblock" else "Block",
                        color = if (isMemberBlocked) FlixoraSuccess else FlixoraError,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Official / Member Social Follow Buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Connect & Follow",
                style = MaterialTheme.typography.titleMedium,
                color = FlixoraTextPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // Follow Me on Instagram
            SocialFollowCard(
                icon = Icons.Rounded.PhotoCamera,
                title = "Follow Me on Instagram",
                subtitle = if (socialSettings.instagramLink.isNotBlank()) "Official FLIXORA & Creator Instagram" else igUrl.ifBlank { "Link not configured yet" },
                accent = Color(0xFFE1306C),
                enabled = socialSettings.instagramLink.isNotBlank() || igUrl.isNotBlank(),
                onClick = {
                    val target = if (isOwnProfile && socialSettings.instagramLink.isNotBlank()) socialSettings.instagramLink else igUrl
                    openExternalUrl(context, target, "Instagram")
                },
                testTag = "follow_instagram_button"
            )

            // Follow Me on Telegram
            SocialFollowCard(
                icon = Icons.Rounded.Send,
                title = "Follow Me on Telegram",
                subtitle = if (socialSettings.telegramLink.isNotBlank()) "Official FLIXORA Telegram Channel" else tgUrl.ifBlank { "Link not configured yet" },
                accent = FlixoraCyanLight,
                enabled = socialSettings.telegramLink.isNotBlank() || tgUrl.isNotBlank(),
                onClick = {
                    val target = if (isOwnProfile && socialSettings.telegramLink.isNotBlank()) socialSettings.telegramLink else tgUrl
                    openExternalUrl(context, target, "Telegram")
                },
                testTag = "follow_telegram_button"
            )
        }

        if (isOwnProfile) {
            Spacer(Modifier.height(18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Studio Hub Entry — visible to owner (hbpoint9@gmail.com) or delegated verified editor
                if (viewModel.isAdmin || profile.hasContentAccess) {
                    Surface(
                        color = FlixoraPurple.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                Brush.linearGradient(listOf(FlixoraPurple, FlixoraCyan)),
                                RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenAdminPanel)
                            .testTag("profile_admin_panel_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = FlixoraCyanLight, modifier = Modifier.size(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Studio Hub", style = MaterialTheme.typography.titleMedium, color = FlixoraTextPrimary)
                                Text(
                                    text = if (viewModel.isAdmin) {
                                        "Manage content, episodes, members, activity & social links"
                                    } else {
                                        "Editor Access: ${profile.permissionSummary}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlixoraTextSecondary
                                )
                            }
                        }
                    }
                }

                // Community Hub: Member Search, Group Chat & 1-to-1 Messaging
                Surface(
                    color = FlixoraSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FlixoraBorder, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenCommunity)
                        .testTag("profile_community_button")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Forum, null, tint = FlixoraCyanLight, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Community & Group Chat", style = MaterialTheme.typography.titleMedium, color = FlixoraTextPrimary)
                            Text("Search ${allMembers.size} members • Group & 1-to-1 chats", style = MaterialTheme.typography.bodySmall, color = FlixoraTextSecondary)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = FlixoraError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = FlixoraError, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        DeveloperCredit()
    }

    if (showEditSheet && isOwnProfile) {
        EditProfileBottomSheet(
            profile = profile,
            viewModel = viewModel,
            onDismiss = { showEditSheet = false }
        )
    }

    if (showBlockDialog && !isOwnProfile) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            containerColor = FlixoraSurface,
            title = { Text("Block @${profile.username}?", color = FlixoraTextPrimary) },
            text = {
                Text(
                    "They won't be able to message you privately, and their group messages will be hidden for you.",
                    color = FlixoraTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.blockMember(profile)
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
}

@Composable
private fun SocialFollowCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = FlixoraSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (enabled) accent.copy(alpha = 0.45f) else FlixoraBorder, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = FlixoraTextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FlixoraTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileBottomSheet(
    profile: UserProfile,
    viewModel: FlixoraViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val usernameAvailable by viewModel.usernameAvailable.collectAsStateWithLifecycle()

    var fullName by remember { mutableStateOf(profile.fullName) }
    var username by remember { mutableStateOf(profile.username) }
    var bio by remember { mutableStateOf(profile.bio) }
    var profilePic by remember { mutableStateOf(profile.profilePic) }
    var instagram by remember { mutableStateOf(profile.instagramLink) }
    var telegram by remember { mutableStateOf(profile.telegramLink) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeAvatarToDataUri(context, uri)?.let { profilePic = it }
                ?: viewModel.emitMessage("Could not process photo.")
        }
    }

    LaunchedEffect(username) {
        val clean = username.trim()
        if (clean.length >= 3 && !clean.equals(profile.username, ignoreCase = true)) {
            delay(350)
            viewModel.checkUsernameAvailability(clean)
        } else {
            viewModel.clearUsernameCheck()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = FlixoraCyan,
        unfocusedBorderColor = FlixoraBorder,
        focusedTextColor = FlixoraTextPrimary,
        unfocusedTextColor = FlixoraTextPrimary,
        focusedLabelColor = FlixoraCyanLight,
        unfocusedLabelColor = FlixoraTextSecondary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FlixoraSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Edit Profile", style = MaterialTheme.typography.headlineMedium, color = FlixoraTextPrimary)

            Box(
                modifier = Modifier.clickable {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                FlixoraAvatar(profilePic, "Edit avatar", size = 84.dp, showRing = true)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(FlixoraPurple),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CameraAlt, "Change photo", tint = FlixoraTextPrimary, modifier = Modifier.size(16.dp))
                }
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { if (it.length <= 80) fullName = it },
                label = { Text("Full Name") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = username,
                onValueChange = { input ->
                    val filtered = input.filter { it.isLetterOrDigit() || it == '_' || it == '.' }
                    if (filtered.length <= 30) username = filtered
                },
                label = { Text("Username") },
                leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null, tint = FlixoraPurple) },
                trailingIcon = {
                    when {
                        username.equals(profile.username, true) -> null
                        usernameAvailable == true -> Icon(Icons.Rounded.CheckCircle, null, tint = FlixoraSuccess)
                        usernameAvailable == false -> Icon(Icons.Rounded.ErrorOutline, null, tint = FlixoraError)
                        else -> null
                    }
                },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 300) bio = it },
                label = { Text("Bio") },
                minLines = 2,
                maxLines = 4,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = instagram,
                onValueChange = { instagram = it },
                label = { Text("Instagram Link") },
                leadingIcon = { Icon(Icons.Rounded.Link, null, tint = FlixoraPurple) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = telegram,
                onValueChange = { telegram = it },
                label = { Text("Telegram Link") },
                leadingIcon = { Icon(Icons.Rounded.Send, null, tint = FlixoraCyanLight) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            FlixoraGradientButton(
                text = "Save Changes",
                isLoading = isBusy,
                enabled = fullName.isNotBlank() && username.length >= 3 && (username.equals(profile.username, true) || usernameAvailable != false),
                onClick = {
                    viewModel.updateProfile(
                        existing = profile,
                        fullName = fullName,
                        username = username,
                        profilePic = profilePic,
                        bio = bio,
                        instagramLink = instagram,
                        telegramLink = telegram,
                        onSuccess = onDismiss
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "save_profile_changes_button"
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
