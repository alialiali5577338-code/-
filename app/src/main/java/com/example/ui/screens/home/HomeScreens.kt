package com.example.ui.screens.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.phone.PhoneNormalizer
import com.example.data.model.ConversationSummary
import com.example.ui.components.RitaAvatar
import com.example.ui.components.RitaEmptyState
import com.example.ui.components.RitaLogoMark
import com.example.ui.screens.calls.CallHistoryContent
import com.example.ui.screens.contacts.ContactsContent
import com.example.ui.screens.settings.SettingsContent
import com.example.ui.theme.AdminContainer
import com.example.ui.theme.AdminOnContainer
import com.example.ui.theme.AdminPrimary
import com.example.ui.viewmodel.HomeUiState

@Composable
fun HomeDashboardScreen(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onOpenChat: (conversationId: String, peerUserId: String, peerName: String) -> Unit,
    onStartVoiceCall: (peerUserId: String, peerName: String) -> Unit,
    onOpenExactSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenAbout: () -> Unit,
    onSyncContacts: () -> Unit,
    onToggleDiscovery: (Boolean) -> Unit,
    showAdminPanelButton: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    onLogout: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val unreadNotifCount = state.notifications.count { !it.isRead }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenProfile)
                            .padding(end = 6.dp)
                            .testTag("home_profile_shortcut")
                    ) {
                        RitaLogoMark(size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ریتا",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = state.profile?.displayName ?: "پروفایل من",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenExactSearch,
                            modifier = Modifier.testTag("home_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonSearch,
                                contentDescription = "جستجو با شماره دقیق"
                            )
                        }
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifCount > 0) {
                                        Badge { Text(unreadNotifCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "اعلان‌ها"
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            if (selectedTab == 0) Icons.Filled.Chat else Icons.Outlined.Chat,
                            contentDescription = "گفتگوها"
                        )
                    },
                    label = { Text("گفتگوها", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("nav_chats")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            if (selectedTab == 1) Icons.Filled.Contacts else Icons.Outlined.Contacts,
                            contentDescription = "مخاطبین"
                        )
                    },
                    label = { Text("مخاطبین", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("nav_contacts")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        Icon(
                            if (selectedTab == 2) Icons.Filled.Call else Icons.Outlined.Call,
                            contentDescription = "تماس‌ها"
                        )
                    },
                    label = { Text("تماس‌ها", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("nav_calls")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = {
                        Icon(
                            if (selectedTab == 3) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = "تنظیمات"
                        )
                    },
                    label = { Text("تنظیمات", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("nav_settings")
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == 0 || selectedTab == 1) {
                FloatingActionButton(
                    onClick = onOpenExactSearch,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("home_fab_new_chat")
                ) {
                    Icon(Icons.Default.PersonSearch, contentDescription = "یافتن با شماره دقیق")
                }
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (showAdminPanelButton) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AdminContainer,
                    border = BorderStroke(1.dp, AdminPrimary.copy(alpha = 0.25f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenAdminPanel)
                        .testTag("home_admin_panel_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AdminPrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = "پنل مدیریت",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "پنل مدیریت",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = AdminOnContainer
                                )
                                Text(
                                    text = "مدیریت کاربران، گزارش‌ها و اطلاعیه‌ها",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminOnContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "ورود به پنل مدیریت",
                            tint = AdminPrimary
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                0 -> ChatsHomeContent(
                    state = state,
                    onOpenChat = onOpenChat,
                    onGoContacts = { selectedTab = 1 }
                )
                1 -> ContactsContent(
                    state = state,
                    onSyncContacts = onSyncContacts,
                    onOpenExactSearch = onOpenExactSearch,
                    onOpenChat = { userId, name -> onOpenChat(userId, userId, name) },
                    onStartCall = onStartVoiceCall,
                    onToggleDiscovery = onToggleDiscovery
                )
                2 -> CallHistoryContent(
                    calls = state.callHistory,
                    onStartCall = onStartVoiceCall,
                    onRefresh = onRefresh
                )
                3 -> SettingsContent(
                    profile = state.profile,
                    onOpenEditProfile = onOpenEditProfile,
                    onOpenPrivacy = onOpenPrivacy,
                    onOpenBlocked = onOpenBlocked,
                    onOpenNotifications = onOpenNotifications,
                    onOpenSupport = onOpenSupport,
                    onOpenAbout = onOpenAbout,
                    onSyncContacts = {
                        selectedTab = 1
                        onSyncContacts()
                    },
                    onLogout = onLogout
                )
            }
            }
        }
    }
}

@Composable
private fun ChatsHomeContent(
    state: HomeUiState,
    onOpenChat: (conversationId: String, peerUserId: String, peerName: String) -> Unit,
    onGoContacts: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (state.announcements.isNotEmpty()) {
            item {
                val ann = state.announcements.first()
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = "اطلاعیه",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = ann.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = ann.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (state.conversations.isEmpty()) {
            item {
                RitaEmptyState(
                    title = "هنوز گفتگویی ندارید",
                    subtitle = "برای حفظ حریم خصوصی، فقط مخاطبین ذخیره‌شده شما پس از همگام‌سازی نمایش داده می‌شوند.",
                    illustrationRes = R.drawable.img_privacy_shield_1797791685955,
                    actionLabel = "مشاهده و همگام‌سازی مخاطبین",
                    onAction = onGoContacts
                )
            }
        } else {
            items(state.conversations, key = { it.conversationId }) { conv ->
                ConversationRow(
                    conversation = conv,
                    onClick = { onOpenChat(conv.conversationId, conv.peerUserId, conv.peerDisplayName) }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier.padding(start = 78.dp, end = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("conversation_row_${conversation.conversationId}")
    ) {
        RitaAvatar(
            displayName = conversation.peerDisplayName,
            avatarUrl = conversation.peerAvatarUrl,
            size = 52.dp,
            isOnline = conversation.isOnline
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = conversation.peerDisplayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (conversation.lastMessageAt.isNotBlank()) {
                    Text(
                        text = conversation.lastMessageAt.take(10),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = conversation.lastMessagePreview.ifBlank { "گفتگوی جدید" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (conversation.unreadCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = PhoneNormalizer.toPersianDigits(conversation.unreadCount.toString()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
