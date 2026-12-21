package com.example.data.model

data class UserProfile(
    val userId: String,
    val displayName: String,
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val phoneE164: String? = null,
    val isOnline: Boolean = false,
    val lastSeenAt: String? = null,
    val isProfileComplete: Boolean = false
)

data class DiscoveredContact(
    val userId: String,
    val phoneHash: String,
    val localContactName: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val lastSeenAt: String? = null
)

data class ConversationSummary(
    val conversationId: String,
    val peerUserId: String,
    val peerDisplayName: String,
    val peerAvatarUrl: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageAt: String = "",
    val unreadCount: Int = 0,
    val isOnline: Boolean = false
)

enum class MessageStatus { SENT, DELIVERED, READ }

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val body: String,
    val status: MessageStatus = MessageStatus.SENT,
    val createdAt: String
)

enum class CallDirection { INCOMING, OUTGOING, MISSED }

enum class CallState {
    IDLE, OUTGOING_RINGING, INCOMING_RINGING, CONNECTING, CONNECTED, RECONNECTING, ENDED, REJECTED, FAILED
}

data class CallRecord(
    val id: String,
    val peerUserId: String,
    val peerDisplayName: String,
    val peerAvatarUrl: String? = null,
    val direction: CallDirection,
    val durationSeconds: Int,
    val occurredAt: String
)

data class PrivacySettings(
    val allowContactDiscovery: Boolean = true,
    val allowExactPhoneSearch: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val notificationsEnabled: Boolean = true
)

data class BlockedUser(
    val userId: String,
    val displayName: String,
    val blockedAt: String
)

enum class ReportReason(val apiValue: String, val labelFa: String) {
    HARASSMENT("harassment", "مزاحمت یا آزار"),
    SPAM("spam", "هرزنامه یا پیام تبلیغاتی"),
    IMPERSONATION("impersonation", "جعل هویت"),
    INAPPROPRIATE("inappropriate", "محتوای نامناسب"),
    OTHER("other", "سایر موارد")
}

data class UserReport(
    val id: String,
    val reporterId: String,
    val reportedUserId: String,
    val reason: String,
    val details: String,
    val status: String,
    val createdAt: String
)

data class RitaNotification(
    val id: String,
    val title: String,
    val body: String,
    val category: String,
    val isRead: Boolean,
    val createdAt: String
)

data class Announcement(
    val id: String,
    val title: String,
    val body: String,
    val createdAt: String
)

data class AdminStats(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val suspendedUsers: Int = 0,
    val pendingReports: Int = 0,
    val totalAnnouncements: Int = 0
)

data class AdminUserRow(
    val userId: String,
    val displayName: String,
    val status: String,
    val createdAt: String
)

data class AdminAuditLog(
    val id: String,
    val action: String,
    val targetUserId: String?,
    val createdAt: String
)

sealed class UiState<out T> {
    data object Idle : UiState<Nothing>()
    data object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val messageFa: String) : UiState<Nothing>()
}
