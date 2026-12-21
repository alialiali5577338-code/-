package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object RitaNotificationHelper {
    const val CHANNEL_MESSAGES = "rita_messages"
    const val CHANNEL_CALLS = "rita_calls"
    const val CHANNEL_SECURITY = "rita_security"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notif_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "اعلان پیام‌های خصوصی جدید در ریتا"
            }

            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                context.getString(R.string.notif_channel_calls),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "اعلان تماس‌های صوتی ورودی و از دست رفته"
                enableVibration(true)
            }

            val securityChannel = NotificationChannel(
                CHANNEL_SECURITY,
                context.getString(R.string.notif_channel_security),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "هشدارهای امنیتی و اطلاعیه‌های حساب کاربری"
            }

            manager.createNotificationChannels(listOf(msgChannel, callChannel, securityChannel))
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
