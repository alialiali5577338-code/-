package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.phone.PhoneNormalizer
import com.example.data.model.AdminUserRow
import com.example.ui.components.LtrText
import com.example.ui.components.RitaPrimaryButton
import com.example.ui.components.RitaStatusBanner
import com.example.ui.components.RitaTopBar
import com.example.ui.theme.AdminContainer
import com.example.ui.theme.AdminOnContainer
import com.example.ui.theme.AdminPrimary
import com.example.ui.theme.RitaDanger
import com.example.ui.theme.RitaOnlineGreen
import com.example.ui.viewmodel.AdminDashboardState

@Composable
fun AdminDashboardScreen(
    state: AdminDashboardState,
    onRefresh: () -> Unit,
    onSearchUsers: (String) -> Unit,
    onToggleUserStatus: (AdminUserRow) -> Unit,
    onResolveReport: (reportId: String, status: String) -> Unit,
    onPublishAnnouncement: (title: String, body: String) -> Unit,
    onChangePassword: (current: String, newPass: String, confirm: String, onCleared: () -> Unit) -> Unit,
    onRequestPhoneChange: (currentPassword: String, newPhone: String) -> Unit,
    onVerifyPhoneChange: (otpCode: String, onCleared: () -> Unit) -> Unit,
    onResetPhoneChange: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onBack: (() -> Unit)? = null,
    onLogout: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "آمار",
        "کاربران",
        "گزارش‌ها",
        "اطلاعیه",
        "گزارش کار",
        "تغییر رمز عبور مدیر",
        "تغییر شماره مدیر"
    )

    Scaffold(
        topBar = {
            RitaTopBar(
                title = "پنل مدیریت ریتا",
                onBack = onBack,
                containerColor = AdminPrimary,
                contentColor = Color.White,
                actions = {
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("admin_refresh_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "به‌روزرسانی", tint = Color.White)
                    }
                    IconButton(onClick = onOpenChangePassword, modifier = Modifier.testTag("admin_password_nav")) {
                        Icon(Icons.Default.Key, contentDescription = "تغییر رمز عبور مدیر", tint = Color.White)
                    }
                    IconButton(onClick = onLogout, modifier = Modifier.testTag("admin_logout_button")) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "خروج", tint = Color.White)
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Explicit privacy boundary banner
            Surface(color = AdminContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = AdminPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حریم خصوصی تضمین‌شده: مدیر هیچ دسترسی به پیام‌های خصوصی، تماس‌ها، رمزها، کدهای OTP یا مخاطبین کاربران ندارد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminOnContainer
                    )
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(text = title, style = MaterialTheme.typography.labelMedium) },
                        modifier = when (index) {
                            5 -> Modifier.testTag("admin_change_password_tab")
                            6 -> Modifier.testTag("admin_change_phone_tab")
                            else -> Modifier
                        }
                    )
                }
            }

            if (state.errorMessage != null) {
                RitaStatusBanner(
                    message = state.errorMessage,
                    isError = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (state.statusMessage != null) {
                RitaStatusBanner(
                    message = state.statusMessage,
                    isError = false,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when (selectedTab) {
                0 -> AdminStatsTab(state)
                1 -> AdminUsersTab(state, onSearchUsers, onToggleUserStatus)
                2 -> AdminReportsTab(state, onResolveReport)
                3 -> AdminAnnouncementTab(state.isLoading, onPublishAnnouncement)
                4 -> AdminAuditLogsTab(state)
                5 -> AdminChangePasswordForm(
                    isLoading = state.isLoading,
                    onSubmit = onChangePassword
                )
                6 -> AdminChangePhoneForm(
                    state = state,
                    onRequestOtp = onRequestPhoneChange,
                    onVerifyOtp = onVerifyPhoneChange,
                    onReset = onResetPhoneChange
                )
            }
        }
    }
}

@Composable
private fun AdminStatsTab(state: AdminDashboardState) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        StatCard("کل کاربران ثبت‌نام‌شده", state.stats.totalUsers, AdminPrimary)
        StatCard("کاربران فعال", state.stats.activeUsers, RitaOnlineGreen)
        StatCard("حساب‌های مسدودشده", state.stats.suspendedUsers, RitaDanger)
        StatCard("گزارش‌های در انتظار بررسی", state.stats.pendingReports, MaterialTheme.colorScheme.tertiary)
        StatCard("اطلاعیه‌های منتشرشده", state.stats.totalAnnouncements, MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun StatCard(label: String, value: Int, accent: Color) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(20.dp).fillMaxWidth()
        ) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            Text(
                text = PhoneNormalizer.toPersianDigits(value.toString()),
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun AdminUsersTab(
    state: AdminDashboardState,
    onSearch: (String) -> Unit,
    onToggleStatus: (AdminUserRow) -> Unit
) {
    var query by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("جستجو بر اساس نام یا شناسه...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onSearch(query) }) { Text("جستجو") }
        }
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.users, key = { it.userId }) { user ->
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(14.dp).fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = user.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "وضعیت: ${if (user.status == "suspended") "مسدود" else "فعال"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (user.status == "suspended") RitaDanger else RitaOnlineGreen
                            )
                        }
                        TextButton(onClick = { onToggleStatus(user) }) {
                            Text(
                                text = if (user.status == "suspended") "رفع مسدودی" else "مسدودسازی",
                                color = if (user.status == "suspended") RitaOnlineGreen else RitaDanger
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminReportsTab(
    state: AdminDashboardState,
    onResolve: (String, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.reports, key = { it.id }) { report ->
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(text = "دلیل: ${report.reason}", style = MaterialTheme.typography.titleMedium)
                    if (report.details.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = report.details, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "وضعیت: ${report.status}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (report.status == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = { onResolve(report.id, "resolved") }) { Text("تأیید و رسیدگی") }
                            TextButton(onClick = { onResolve(report.id, "dismissed") }) { Text("رد گزارش") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAnnouncementTab(
    isLoading: Boolean,
    onPublish: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("انتشار اطلاعیه عمومی", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("عنوان اطلاعیه") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("admin_announcement_title")
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text("متن اطلاعیه") },
            minLines = 4,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("admin_announcement_body")
        )
        Spacer(modifier = Modifier.height(18.dp))
        RitaPrimaryButton(
            text = "انتشار برای همه کاربران",
            containerColor = AdminPrimary,
            isLoading = isLoading,
            enabled = title.trim().length >= 3 && body.trim().length >= 5,
            onClick = {
                onPublish(title, body)
                title = ""
                body = ""
            },
            modifier = Modifier.testTag("admin_announcement_publish_button")
        )
    }
}

@Composable
private fun AdminAuditLogsTab(state: AdminDashboardState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.auditLogs, key = { it.id }) { log ->
            Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(text = log.action, style = MaterialTheme.typography.titleSmall, color = AdminPrimary)
                    Text(
                        text = log.createdAt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminChangePasswordForm(
    isLoading: Boolean,
    onSubmit: (current: String, newPass: String, confirm: String, onCleared: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var current by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    val minLengthOk = newPass.length >= 10
    val matches = confirm.isNotEmpty() && newPass == confirm

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(
            text = "تغییر رمز عبور مدیر",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "برای تغییر رمز عبور مدیر، رمز فعلی در سرور بررسی می‌شود و رمز عبور جدید (حداقل ۱۰ کاراکتر) به صورت هش‌شده ذخیره خواهد شد.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))
        OutlinedTextField(
            value = current,
            onValueChange = { current = it },
            label = { Text("رمز عبور فعلی") },
            trailingIcon = {
                IconButton(onClick = { showCurrent = !showCurrent }) {
                    Icon(
                        imageVector = if (showCurrent) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "نمایش رمز"
                    )
                }
            },
            visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_current_password")
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = newPass,
            onValueChange = { newPass = it },
            label = { Text("رمز عبور جدید (حداقل ۱۰ کاراکتر)") },
            trailingIcon = {
                IconButton(onClick = { showNew = !showNew }) {
                    Icon(
                        imageVector = if (showNew) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "نمایش رمز"
                    )
                }
            },
            isError = newPass.isNotEmpty() && !minLengthOk,
            supportingText = {
                if (newPass.isNotEmpty() && !minLengthOk) {
                    Text("رمز عبور جدید باید حداقل ۱۰ کاراکتر باشد.", color = MaterialTheme.colorScheme.error)
                }
            },
            visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_new_password")
        )
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedTextField(
            value = confirm,
            onValueChange = { confirm = it },
            label = { Text("تکرار رمز عبور جدید") },
            trailingIcon = {
                IconButton(onClick = { showConfirm = !showConfirm }) {
                    Icon(
                        imageVector = if (showConfirm) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "نمایش رمز"
                    )
                }
            },
            isError = confirm.isNotEmpty() && !matches,
            supportingText = {
                if (confirm.isNotEmpty() && !matches) {
                    Text("تکرار رمز عبور با رمز جدید یکسان نیست.", color = MaterialTheme.colorScheme.error)
                }
            },
            visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_confirm_password")
        )
        Spacer(modifier = Modifier.height(22.dp))
        RitaPrimaryButton(
            text = "به‌روزرسانی رمز عبور",
            containerColor = AdminPrimary,
            isLoading = isLoading,
            enabled = current.isNotBlank() && minLengthOk && matches,
            onClick = {
                onSubmit(current, newPass, confirm) {
                    current = ""
                    newPass = ""
                    confirm = ""
                }
            },
            modifier = Modifier.testTag("admin_change_password_submit")
        )
    }
}

@Composable
private fun AdminChangePhoneForm(
    state: AdminDashboardState,
    onRequestOtp: (currentPassword: String, newPhone: String) -> Unit,
    onVerifyOtp: (otpCode: String, onCleared: () -> Unit) -> Unit,
    onReset: () -> Unit
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(
            text = "تغییر شماره مدیر",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "برای تغییر شماره ورود مدیر، ابتدا رمز عبور فعلی در سرور بررسی و سپس کد تأیید پیامکی به شماره جدید ارسال می‌شود. تنها پس از تأیید کد، شماره جدید جایگزین خواهد شد.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(text = "شماره فعلی مدیر", style = MaterialTheme.typography.labelLarge)
                LtrText(
                    text = state.currentAdminPhone,
                    style = MaterialTheme.typography.titleMedium,
                    color = AdminPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (!state.phoneChangeOtpSent) {
            OutlinedTextField(
                value = currentPassword,
                onValueChange = { currentPassword = it },
                label = { Text("رمز عبور فعلی مدیر") },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "نمایش رمز"
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_phone_change_current_password")
            )

            Spacer(modifier = Modifier.height(14.dp))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = newPhone,
                    onValueChange = { newPhone = PhoneNormalizer.toLatinDigits(it) },
                    label = { Text("شماره جدید مدیر") },
                    placeholder = { Text("09123456789") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_phone_change_new_phone")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            RitaPrimaryButton(
                text = "دریافت کد تأیید پیامکی",
                containerColor = AdminPrimary,
                isLoading = state.isLoading,
                enabled = currentPassword.isNotBlank() && newPhone.trim().length >= 10,
                onClick = { onRequestOtp(currentPassword, newPhone) },
                modifier = Modifier.testTag("admin_phone_change_request_otp")
            )
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AdminContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "کد ارسال‌شده به شماره جدید",
                        style = MaterialTheme.typography.labelLarge,
                        color = AdminOnContainer
                    )
                    LtrText(
                        text = state.pendingNewAdminPhone,
                        style = MaterialTheme.typography.titleMedium,
                        color = AdminPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = otpCode,
                    onValueChange = {
                        otpCode = PhoneNormalizer.toLatinDigits(it).filter { ch -> ch.isDigit() }.take(6)
                    },
                    label = { Text("کد تأیید ۶ رقمی") },
                    leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_phone_change_otp_input")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            RitaPrimaryButton(
                text = "تأیید و ثبت شماره جدید",
                containerColor = AdminPrimary,
                isLoading = state.isLoading,
                enabled = otpCode.length == 6,
                onClick = {
                    onVerifyOtp(otpCode) {
                        currentPassword = ""
                        newPhone = ""
                        otpCode = ""
                    }
                },
                modifier = Modifier.testTag("admin_phone_change_verify_button")
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = {
                    otpCode = ""
                    onReset()
                },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("admin_phone_change_cancel_button")
            ) {
                Text("ویرایش شماره / لغو")
            }
        }
    }
}

@Composable
fun AdminPasswordChangeScreen(
    state: AdminDashboardState,
    onChangePassword: (current: String, newPass: String, confirm: String) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            RitaTopBar(
                title = "تغییر رمز عبور مدیر",
                onBack = onBack,
                containerColor = AdminPrimary,
                contentColor = Color.White
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.errorMessage != null) {
                RitaStatusBanner(
                    message = state.errorMessage,
                    isError = true,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            if (state.statusMessage != null) {
                RitaStatusBanner(
                    message = state.statusMessage,
                    isError = false,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            AdminChangePasswordForm(
                isLoading = state.isLoading,
                onSubmit = { current, newPass, confirm, _ ->
                    onChangePassword(current, newPass, confirm)
                }
            )
        }
    }
}
