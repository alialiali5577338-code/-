package com.example.ui.screens.settings

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.config.RitaConfig
import com.example.data.model.BlockedUser
import com.example.data.model.PrivacySettings
import com.example.data.model.ReportReason
import com.example.data.model.RitaNotification
import com.example.data.model.UserProfile
import com.example.data.support.SupportHelper
import com.example.ui.components.LtrText
import com.example.ui.components.RitaAvatar
import com.example.ui.components.RitaEmptyState
import com.example.ui.components.RitaLogoMark
import com.example.ui.components.RitaPrimaryButton
import com.example.ui.components.RitaStatusBanner
import com.example.ui.components.RitaTopBar

@Composable
fun SettingsContent(
    profile: UserProfile?,
    onOpenEditProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenAbout: () -> Unit,
    onSyncContacts: () -> Unit,
    onLogout: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenEditProfile)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    RitaAvatar(displayName = profile?.displayName ?: "ر", avatarUrl = profile?.avatarUrl, size = 56.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = profile?.displayName ?: "کاربر ریتا", style = MaterialTheme.typography.titleLarge)
                        if (!profile?.phoneE164.isNullOrBlank()) {
                            LtrText(
                                text = profile!!.phoneE164!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(Icons.Default.Edit, contentDescription = "ویرایش پروفایل", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsRow(Icons.Default.Sync, "همگام‌سازی مخاطبین", onSyncContacts)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    SettingsRow(Icons.Default.PrivacyTip, "حریم خصوصی و امنیت", onOpenPrivacy)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    SettingsRow(Icons.Default.Block, "کاربران مسدودشده", onOpenBlocked)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    SettingsRow(Icons.Default.Notifications, "اعلان‌ها و اطلاعیه‌ها", onOpenNotifications)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsRow(Icons.Default.SupportAgent, "پشتیبانی ریتا", onOpenSupport)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    SettingsRow(Icons.Default.Info, "درباره ما", onOpenAbout)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onLogout,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("settings_logout_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "خروج از حساب کاربری",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<RitaNotification>,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = { RitaTopBar(title = "اعلان‌ها", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        if (notifications.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                RitaEmptyState(
                    title = "اعلان جدیدی نیست",
                    subtitle = "اعلان‌های پیام، تماس‌های از دست رفته و هشدارهای امنیتی اینجا نمایش داده می‌شوند."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                items(notifications, key = { it.id }) { n ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (n.isRead) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(text = n.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = n.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    settings: PrivacySettings,
    statusMessage: String?,
    onUpdate: (PrivacySettings) -> Unit,
    onRequestDeletion: () -> Unit,
    onBack: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("درخواست حذف حساب") },
            text = { Text("آیا مطمئن هستید که می‌خواهید درخواست حذف دائمی حساب خود را ثبت کنید؟") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onRequestDeletion()
                }) {
                    Text("ثبت درخواست", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("انصراف") }
            }
        )
    }

    Scaffold(
        topBar = { RitaTopBar(title = "حریم خصوصی و امنیت", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            if (statusMessage != null) RitaStatusBanner(message = statusMessage, isError = false)

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PrivacySwitchRow(
                        title = "کشف از طریق مخاطبین",
                        subtitle = "کسانی که شماره شما را ذخیره کرده‌اند بتوانند شما را بیابند",
                        checked = settings.allowContactDiscovery,
                        onCheckedChange = { onUpdate(settings.copy(allowContactDiscovery = it)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacySwitchRow(
                        title = "جستجو با شماره دقیق",
                        subtitle = "اجازه یافتن حساب فقط با وارد کردن شماره کامل بین‌المللی",
                        checked = settings.allowExactPhoneSearch,
                        onCheckedChange = { onUpdate(settings.copy(allowExactPhoneSearch = it)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacySwitchRow(
                        title = "نمایش وضعیت آنلاین",
                        checked = settings.showOnlineStatus,
                        onCheckedChange = { onUpdate(settings.copy(showOnlineStatus = it)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacySwitchRow(
                        title = "نمایش آخرین بازدید",
                        checked = settings.showLastSeen,
                        onCheckedChange = { onUpdate(settings.copy(showLastSeen = it)) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacySwitchRow(
                        title = "دریافت اعلان‌ها",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { onUpdate(settings.copy(notificationsEnabled = it)) }
                    )
                }
            }

            OutlinedButton(
                onClick = { confirmDelete = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text("درخواست حذف حساب کاربری", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun PrivacySwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun BlockedUsersScreen(
    blockedUsers: List<BlockedUser>,
    onUnblock: (String) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = { RitaTopBar(title = "کاربران مسدودشده", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        if (blockedUsers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                RitaEmptyState(
                    title = "هیچ کاربری مسدود نیست",
                    subtitle = "کاربران مسدودشده نمی‌توانند با شما در ریتا پیام یا تماس برقرار کنند."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding)
            ) {
                items(blockedUsers, key = { it.userId }) { u ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = u.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = u.blockedAt.take(10),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onUnblock(u.userId) }) {
                                Text("رفع مسدودی")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportUserScreen(
    peerName: String,
    isLoading: Boolean,
    errorMessage: String?,
    onSubmit: (ReportReason, String) -> Unit,
    onBack: () -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.HARASSMENT) }
    var details by remember { mutableStateOf("") }

    Scaffold(
        topBar = { RitaTopBar(title = "گزارش تخلف", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = "گزارش کاربر: ${peerName.ifBlank { "مخاطب" }}",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "گزارش شما بدون افشای محتوای سایر گفتگوهای خصوصی، برای بررسی به مدیر ارسال می‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    ReportReason.entries.forEach { reason ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedReason = reason }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            RadioButton(
                                selected = selectedReason == reason,
                                onClick = { selectedReason = reason }
                            )
                            Text(text = reason.labelFa, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = details,
                onValueChange = { details = it.take(1000) },
                label = { Text("توضیحات تکمیلی (اختیاری)") },
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("report_details_input")
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                RitaStatusBanner(message = errorMessage, isError = true)
            }

            Spacer(modifier = Modifier.height(22.dp))
            RitaPrimaryButton(
                text = "ارسال گزارش",
                isLoading = isLoading,
                onClick = { onSubmit(selectedReason, details) },
                modifier = Modifier.testTag("submit_report_button")
            )
        }
    }
}

@Composable
fun SupportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        topBar = { RitaTopBar(title = "پشتیبانی ریتا", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // Imo Support Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(text = "پشتیبانی ایمو", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LtrText(
                            text = RitaConfig.SUPPORT_IMO_NUMBER,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                SupportHelper.copyNumber(context, RitaConfig.SUPPORT_IMO_NUMBER)
                                Toast.makeText(context, "شماره ایمو کپی شد", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("copy_imo_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "کپی شماره ایمو")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    RitaPrimaryButton(
                        text = "باز کردن برنامه ایمو",
                        onClick = {
                            val opened = SupportHelper.openImoIfInstalled(context)
                            if (!opened) {
                                SupportHelper.copyNumber(context, RitaConfig.SUPPORT_IMO_NUMBER)
                                Toast.makeText(
                                    context,
                                    "برنامه ایمو نصب نیست. شماره کپی شد.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.testTag("open_imo_button")
                    )
                }
            }

            // Direct Call & WhatsApp Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(text = "تماس مستقیم و واتساپ", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LtrText(
                            text = RitaConfig.SUPPORT_DIRECT_NUMBER,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                SupportHelper.copyNumber(context, RitaConfig.SUPPORT_DIRECT_NUMBER)
                                Toast.makeText(context, "شماره پشتیبانی کپی شد", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("copy_direct_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "کپی شماره")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RitaPrimaryButton(
                            text = "تماس مستقیم",
                            onClick = { SupportHelper.openDialer(context, RitaConfig.SUPPORT_DIRECT_NUMBER) },
                            modifier = Modifier.weight(1f).testTag("direct_call_support_button")
                        )
                        OutlinedButton(
                            onClick = {
                                if (!SupportHelper.openWhatsApp(context)) {
                                    SupportHelper.copyNumber(context, RitaConfig.SUPPORT_DIRECT_NUMBER)
                                    Toast.makeText(context, "باز کردن واتساپ ممکن نشد. شماره کپی شد.", Toast.LENGTH_LONG).show()
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f).height(54.dp).testTag("whatsapp_support_button")
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("واتساپ", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutUsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { RitaTopBar(title = "درباره ما", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            RitaLogoMark(size = 88.dp)
            Spacer(modifier = Modifier.height(18.dp))
            Text(text = "نام برنامه: ریتا (RITA)", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "پیام‌رسان خصوصی، تماس صوتی و ارتباط آنلاین امن",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(28.dp))

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "سازنده برنامه",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "سازنده: ${RitaConfig.CREATOR_NAME}",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "محل معرفی سازنده",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = RitaConfig.CREATOR_LOCATION,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "نسخه ۱.۰.۰",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
