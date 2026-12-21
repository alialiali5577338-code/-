package com.example.ui.screens.calls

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.phone.PhoneNormalizer
import com.example.data.calls.ActiveCallUi
import com.example.data.model.CallDirection
import com.example.data.model.CallRecord
import com.example.data.model.CallState
import com.example.ui.components.LtrText
import com.example.ui.components.RitaAvatar
import com.example.ui.components.RitaEmptyState
import com.example.ui.theme.RitaDanger
import com.example.ui.theme.RitaOnlineGreen
import com.example.ui.theme.RitaTealDark
import com.example.ui.theme.RitaTealPrimary

@Composable
fun CallHistoryContent(
    calls: List<CallRecord>,
    onStartCall: (peerUserId: String, peerName: String) -> Unit,
    onRefresh: () -> Unit
) {
    if (calls.isEmpty()) {
        RitaEmptyState(
            title = "سابقه تماسی ثبت نشده",
            subtitle = "تماس‌های صوتی ورودی، خروجی و از دست رفته شما با حفظ حریم خصوصی در اینجا نمایش داده می‌شوند.",
            actionLabel = "به‌روزرسانی",
            onAction = onRefresh
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(calls, key = { it.id }) { call ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onStartCall(call.peerUserId, call.peerDisplayName) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    RitaAvatar(displayName = call.peerDisplayName, avatarUrl = call.peerAvatarUrl, size = 48.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = call.peerDisplayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val (icon, tint, label) = when (call.direction) {
                                CallDirection.INCOMING -> Triple(Icons.AutoMirrored.Filled.CallReceived, RitaOnlineGreen, "ورودی")
                                CallDirection.OUTGOING -> Triple(Icons.AutoMirrored.Filled.CallMade, MaterialTheme.colorScheme.primary, "خروجی")
                                CallDirection.MISSED -> Triple(Icons.AutoMirrored.Filled.CallMissed, RitaDanger, "از دست رفته")
                            }
                            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$label • ${formatDuration(call.durationSeconds)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (call.direction == CallDirection.MISSED) RitaDanger
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onStartCall(call.peerUserId, call.peerDisplayName) }) {
                        Icon(Icons.Default.Call, contentDescription = "تماس مجدد", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceCallScreen(
    call: ActiveCallUi,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    val stateLabel = when (call.state) {
        CallState.OUTGOING_RINGING -> "در حال زنگ خوردن..."
        CallState.INCOMING_RINGING -> "تماس ورودی..."
        CallState.CONNECTING -> "در حال اتصال صوتی..."
        CallState.CONNECTED -> "متصل"
        CallState.RECONNECTING -> "در حال اتصال مجدد..."
        CallState.ENDED -> "تماس پایان یافت"
        CallState.REJECTED -> "تماس رد شد"
        CallState.FAILED -> "اتصال برقرار نشد"
        CallState.IDLE -> ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RitaTealPrimary, RitaTealDark)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 48.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "تماس صوتی امن WebRTC",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(36.dp))
                RitaAvatar(displayName = call.peerName.ifBlank { "م" }, size = 112.dp)
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = call.peerName.ifBlank { "مخاطب ریتا" },
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
                if (call.state == CallState.CONNECTED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LtrText(
                        text = formatDurationRaw(call.durationSeconds),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
                if (call.statusNoteFa.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = call.statusNoteFa,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallActionCircle(
                        icon = if (call.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (call.isMuted) "بی‌صدا" else "میکروفون",
                        bgColor = if (call.isMuted) Color.White else Color.White.copy(alpha = 0.2f),
                        iconTint = if (call.isMuted) RitaTealDark else Color.White,
                        onClick = onToggleMute,
                        tag = "call_mute_button"
                    )
                    CallActionCircle(
                        icon = if (call.isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        label = "بلندگو",
                        bgColor = if (call.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.2f),
                        iconTint = if (call.isSpeakerOn) RitaTealDark else Color.White,
                        onClick = onToggleSpeaker,
                        tag = "call_speaker_button"
                    )
                    CallActionCircle(
                        icon = Icons.Default.VideocamOff,
                        label = "به‌زودی",
                        bgColor = Color.White.copy(alpha = 0.1f),
                        iconTint = Color.White.copy(alpha = 0.45f),
                        onClick = {},
                        enabled = false,
                        tag = "call_video_disabled"
                    )
                }
                Spacer(modifier = Modifier.height(36.dp))
                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(RitaDanger)
                        .testTag("call_end_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "پایان تماس",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun IncomingVoiceCallScreen(
    callerName: String,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RitaTealDark, Color(0xFF062C2E))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(32.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 56.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "تماس صوتی ورودی",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(32.dp))
                RitaAvatar(displayName = callerName, size = 120.dp)
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = callerName,
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onReject,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(RitaDanger)
                            .testTag("incoming_reject_button")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "رد تماس", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("رد کردن", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAccept,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(RitaOnlineGreen)
                            .testTag("incoming_accept_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "پاسخ", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("پاسخ دادن", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun CallActionCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bgColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(bgColor)
                .testTag(tag)
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

private fun formatDurationRaw(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "بدون مکالمه"
    return PhoneNormalizer.toPersianDigits(formatDurationRaw(seconds))
}
