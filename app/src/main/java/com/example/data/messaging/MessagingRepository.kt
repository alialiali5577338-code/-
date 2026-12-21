package com.example.data.messaging

import com.example.core.network.ApiResult
import com.example.core.network.ArianetHttpClient
import com.example.core.network.ArianetRealtimeClient
import com.example.core.security.EncryptedSessionStore
import com.example.data.model.Announcement
import com.example.data.model.CallDirection
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConversationSummary
import com.example.data.model.MessageStatus
import com.example.data.model.ReportReason
import com.example.data.model.RitaNotification
import org.json.JSONObject
import java.util.UUID

class MessagingRepository(
    private val http: ArianetHttpClient,
    private val realtime: ArianetRealtimeClient,
    private val sessionStore: EncryptedSessionStore
) {
    suspend fun fetchConversations(): ApiResult<List<ConversationSummary>> {
        val session = sessionStore.getSession() ?: return ApiResult.Success(emptyList())
        val path = "/rest/v1/conversation_members?user_id=eq.${session.userId}&select=conversation_id,unread_count,conversations(id,last_message_preview,last_message_at)"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<ConversationSummary>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val conv = o.optJSONObject("conversations")
                    val convId = o.optString("conversation_id")
                    list.add(
                        ConversationSummary(
                            conversationId = convId,
                            peerUserId = o.optString("peer_user_id", convId),
                            peerDisplayName = o.optString("peer_display_name", "گفتگوی خصوصی"),
                            lastMessagePreview = conv?.optString("last_message_preview").orEmpty(),
                            lastMessageAt = conv?.optString("last_message_at").orEmpty(),
                            unreadCount = o.optInt("unread_count", 0)
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchMessages(conversationId: String): ApiResult<List<ChatMessage>> {
        val path = "/rest/v1/messages?conversation_id=eq.$conversationId&order=created_at.asc&limit=100"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<ChatMessage>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        ChatMessage(
                            id = o.optString("id"),
                            conversationId = o.optString("conversation_id"),
                            senderId = o.optString("sender_id"),
                            body = o.optString("body"),
                            status = when (o.optString("status")) {
                                "read" -> MessageStatus.READ
                                "delivered" -> MessageStatus.DELIVERED
                                else -> MessageStatus.SENT
                            },
                            createdAt = o.optString("created_at")
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun sendMessage(conversationId: String, body: String): ApiResult<ChatMessage> {
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد حساب شوید.")
        val clean = body.trim()
        if (clean.isEmpty()) return ApiResult.Error("متن پیام نمی‌تواند خالی باشد.")

        val payload = JSONObject()
            .put("conversation_id", conversationId)
            .put("sender_id", session.userId)
            .put("body", clean)
            .put("status", "sent")

        return when (val res = http.postJson("/rest/v1/messages", payload, preferHeader = "return=representation")) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val o = if (arr.length() > 0) arr.getJSONObject(0) else JSONObject()
                val msg = ChatMessage(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    conversationId = conversationId,
                    senderId = session.userId,
                    body = clean,
                    status = MessageStatus.SENT,
                    createdAt = o.optString("created_at")
                )
                realtime.broadcast(
                    topic = "chat:$conversationId",
                    eventName = "new_message",
                    payload = JSONObject()
                        .put("id", msg.id)
                        .put("conversation_id", msg.conversationId)
                        .put("sender_id", msg.senderId)
                        .put("body", msg.body)
                        .put("created_at", msg.createdAt)
                )
                ApiResult.Success(msg)
            }
            is ApiResult.Error -> res
        }
    }

    fun subscribeToConversation(conversationId: String) {
        realtime.connect()
        realtime.joinChannel("chat:$conversationId")
    }

    suspend fun submitReport(
        reportedUserId: String,
        reason: ReportReason,
        details: String
    ): ApiResult<Unit> {
        val session = sessionStore.getSession() ?: return ApiResult.Error("ابتدا وارد حساب شوید.")
        val payload = JSONObject()
            .put("reporter_id", session.userId)
            .put("reported_user_id", reportedUserId)
            .put("reason", reason.apiValue)
            .put("details", details.trim().take(1000))
        return when (val res = http.postJson("/rest/v1/user_reports", payload)) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchCallHistory(): ApiResult<List<CallRecord>> {
        val session = sessionStore.getSession() ?: return ApiResult.Success(emptyList())
        val path = "/rest/v1/call_history?owner_user_id=eq.${session.userId}&order=occurred_at.desc&limit=50"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<CallRecord>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        CallRecord(
                            id = o.optString("id"),
                            peerUserId = o.optString("peer_user_id"),
                            peerDisplayName = o.optString("peer_display_name", "مخاطب ریتا"),
                            direction = when (o.optString("direction")) {
                                "incoming" -> CallDirection.INCOMING
                                "missed" -> CallDirection.MISSED
                                else -> CallDirection.OUTGOING
                            },
                            durationSeconds = o.optInt("duration_seconds", 0),
                            occurredAt = o.optString("occurred_at")
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchNotifications(): ApiResult<List<RitaNotification>> {
        val session = sessionStore.getSession() ?: return ApiResult.Success(emptyList())
        val path = "/rest/v1/notifications?user_id=eq.${session.userId}&order=created_at.desc&limit=50"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<RitaNotification>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        RitaNotification(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            category = o.optString("category"),
                            isRead = o.optBoolean("is_read", false),
                            createdAt = o.optString("created_at")
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun fetchAnnouncements(): ApiResult<List<Announcement>> {
        val path = "/rest/v1/announcements?order=created_at.desc&limit=20"
        return when (val res = http.getJson(path)) {
            is ApiResult.Success -> {
                val arr = http.parseJsonArrayOrEmpty(res.data)
                val list = mutableListOf<Announcement>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        Announcement(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            createdAt = o.optString("created_at")
                        )
                    )
                }
                ApiResult.Success(list)
            }
            is ApiResult.Error -> res
        }
    }
}
