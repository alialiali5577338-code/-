package com.example.ui.screens.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.phone.CountryCode
import com.example.core.phone.CountryCodes
import com.example.core.phone.PhoneNormalizer
import com.example.data.model.DiscoveredContact
import com.example.data.model.UserProfile
import com.example.ui.components.CountryCodePickerSheet
import com.example.ui.components.CountryCodeSelectorField
import com.example.ui.components.LtrText
import com.example.ui.components.RitaAvatar
import com.example.ui.components.RitaEmptyState
import com.example.ui.components.RitaPrimaryButton
import com.example.ui.components.RitaStatusBanner
import com.example.ui.components.RitaTopBar
import com.example.ui.viewmodel.HomeUiState

@Composable
fun ContactsContent(
    state: HomeUiState,
    onSyncContacts: () -> Unit,
    onOpenExactSearch: () -> Unit,
    onOpenChat: (peerUserId: String, peerName: String) -> Unit,
    onStartCall: (peerUserId: String, peerName: String) -> Unit,
    onToggleDiscovery: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val contactPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = false
            onSyncContacts()
        } else {
            permissionDeniedNote = true
        }
    }

    val requestSync = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) onSyncContacts()
        else contactPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "کشف خصوصی مخاطبین",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "شماره‌های دفترچه تلفن شما روی دستگاه به کد هش (SHA-256) تبدیل می‌شوند و فقط با حساب‌های تأییدشده مطابق مقایسه می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "اجازه کشف من از طریق مخاطبین",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Switch(
                            checked = state.privacySettings.allowContactDiscovery,
                            onCheckedChange = onToggleDiscovery,
                            modifier = Modifier.testTag("contacts_discovery_toggle")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RitaPrimaryButton(
                            text = "همگام‌سازی",
                            isLoading = state.isSyncingContacts,
                            onClick = requestSync,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_contacts_button")
                        )
                        OutlinedButton(
                            onClick = onOpenExactSearch,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("contacts_exact_search_button")
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = "جستجو دقیق")
                        }
                    }
                }
            }
        }

        if (permissionDeniedNote) {
            item {
                RitaStatusBanner(
                    message = "مجوز دسترسی به مخاطبین داده نشد. می‌توانید هر زمان دوباره تلاش کنید یا از جستجو با شماره دقیق استفاده کنید.",
                    isError = true
                )
            }
        }
        if (state.errorMessage != null) {
            item { RitaStatusBanner(message = state.errorMessage, isError = true) }
        }
        if (state.statusMessage != null) {
            item { RitaStatusBanner(message = state.statusMessage, isError = false) }
        }

        if (state.contacts.isEmpty()) {
            item {
                RitaEmptyState(
                    title = "مخاطب همگام‌سازی‌شده‌ای نیست",
                    subtitle = "ریتا هرگز لیست کامل کاربران را نمایش نمی‌دهد. برای یافتن دوستانتان، همگام‌سازی مخاطبین را بزنید یا با شماره دقیق جستجو کنید.",
                    illustrationRes = R.drawable.img_privacy_shield_1797791685955
                )
            }
        } else {
            items(state.contacts, key = { it.userId }) { contact ->
                ContactRow(
                    contact = contact,
                    onChat = { onOpenChat(contact.userId, contact.displayName) },
                    onCall = { onStartCall(contact.userId, contact.displayName) }
                )
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: DiscoveredContact,
    onChat: () -> Unit,
    onCall: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChat)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            RitaAvatar(
                displayName = contact.displayName,
                avatarUrl = contact.avatarUrl,
                size = 48.dp,
                isOnline = contact.isOnline
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = contact.displayName, style = MaterialTheme.typography.titleMedium)
                if (contact.localContactName.isNotBlank() && contact.localContactName != contact.displayName) {
                    Text(
                        text = "ذخیره‌شده با نام: ${contact.localContactName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onChat) {
                Icon(Icons.Default.Chat, contentDescription = "شروع گفتگو", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onCall) {
                Icon(Icons.Default.Call, contentDescription = "تماس صوتی", tint = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
fun ExactPhoneSearchScreen(
    state: HomeUiState,
    onSearch: (CountryCode, String) -> Unit,
    onOpenChat: (peerUserId: String, peerName: String) -> Unit,
    onStartCall: (peerUserId: String, peerName: String) -> Unit,
    onBack: () -> Unit
) {
    var selectedCountry by remember { mutableStateOf(CountryCodes.default) }
    var rawPhone by remember { mutableStateOf("") }
    var showCountrySheet by remember { mutableStateOf(false) }
    val phoneExample = remember(selectedCountry.isoCode) {
        PhoneNormalizer.getExampleMobilePlaceholder(selectedCountry)
    }

    if (showCountrySheet) {
        CountryCodePickerSheet(
            onSelect = { country ->
                selectedCountry = country
                rawPhone = PhoneNormalizer.formatNationalInput(country, rawPhone)
            },
            onDismiss = { showCountrySheet = false }
        )
    }

    Scaffold(
        topBar = { RitaTopBar(title = "جستجو با شماره دقیق", onBack = onBack) },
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
                text = "برای جلوگیری از سوءاستفاده و حفظ حریم خصوصی، لیست عمومی کاربران وجود ندارد و جستجو فقط با شماره بین‌المللی دقیق و با محدودیت نرخ انجام می‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(18.dp))
            CountryCodeSelectorField(
                selectedCountry = selectedCountry,
                onClick = { showCountrySheet = true }
            )
            Spacer(modifier = Modifier.height(14.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = rawPhone,
                    onValueChange = { rawPhone = PhoneNormalizer.formatNationalInput(selectedCountry, it) },
                    placeholder = { Text(phoneExample) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    prefix = {
                        Text(
                            text = "${selectedCountry.flagEmoji} ${selectedCountry.dialCode} ",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    supportingText = {
                        Text("مثال ${selectedCountry.nameFa}: ${selectedCountry.dialCode} $phoneExample")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exact_search_phone_input")
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            RitaPrimaryButton(
                text = "جستجو",
                isLoading = state.isLoading,
                enabled = rawPhone.isNotBlank(),
                onClick = { onSearch(selectedCountry, rawPhone) },
                modifier = Modifier.testTag("exact_search_submit_button")
            )

            if (state.errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                RitaStatusBanner(message = state.errorMessage, isError = true)
            }

            if (state.exactSearchPerformed) {
                Spacer(modifier = Modifier.height(20.dp))
                val found = state.exactSearchResult
                if (found == null) {
                    RitaStatusBanner(
                        message = "حساب قابل‌کشفی با این شماره یافت نشد (ممکن است کاربر تنظیمات حریم خصوصی را محدود کرده باشد).",
                        isError = false
                    )
                } else {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            RitaAvatar(
                                displayName = found.displayName,
                                avatarUrl = found.avatarUrl,
                                size = 56.dp,
                                isOnline = found.isOnline
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = found.displayName, style = MaterialTheme.typography.titleLarge)
                                if (found.bio.isNotBlank()) {
                                    Text(
                                        text = found.bio,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onOpenChat(found.userId, found.displayName) }) {
                                Icon(Icons.Default.Chat, contentDescription = "پیام", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onStartCall(found.userId, found.displayName) }) {
                                Icon(Icons.Default.Call, contentDescription = "تماس", tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserProfileScreen(
    profile: UserProfile?,
    onEditProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBlocked: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            RitaTopBar(
                title = "پروفایل کاربری",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEditProfile, modifier = Modifier.testTag("edit_profile_icon")) {
                        Icon(Icons.Default.Edit, contentDescription = "ویرایش پروفایل")
                    }
                }
            )
        },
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
            RitaAvatar(
                displayName = profile?.displayName ?: "کاربر ریتا",
                avatarUrl = profile?.avatarUrl,
                size = 104.dp,
                isOnline = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = profile?.displayName ?: "کاربر ریتا",
                style = MaterialTheme.typography.headlineMedium
            )
            if (!profile?.bio.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = profile!!.bio,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!profile?.phoneE164.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    LtrText(
                        text = profile!!.phoneE164!!,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(28.dp))
            RitaPrimaryButton(
                text = "ویرایش نام و تصویر پروفایل",
                onClick = onEditProfile,
                modifier = Modifier.testTag("profile_edit_button")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPrivacy)
                            .padding(18.dp)
                    ) {
                        Text("تنظیمات حریم خصوصی", style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenBlocked)
                            .padding(18.dp)
                    ) {
                        Text("کاربران مسدودشده", style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSetupScreen(
    phoneE164: String,
    initialDisplayName: String,
    initialAvatarUrl: String?,
    isLoading: Boolean,
    errorMessage: String?,
    avatarUploadFailed: Boolean,
    onSubmit: (displayName: String, bio: String, avatarUri: Uri?, skipPhotoOnFailure: Boolean) -> Unit,
    onClearError: () -> Unit
) {
    var displayName by remember(initialDisplayName) {
        mutableStateOf(
            if (initialDisplayName == "کاربر ریتا") "" else initialDisplayName
        )
    }
    var bio by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingAvatar by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            removeExistingAvatar = false
            onClearError()
        }
    }

    val previewUrl: String? = when {
        selectedUri != null -> selectedUri.toString()
        removeExistingAvatar -> null
        else -> initialAvatarUrl
    }
    val trimmedName = displayName.trim()
    val nameIsValid = trimmedName.length in 2..50

    Scaffold(
        topBar = { RitaTopBar(title = "تکمیل پروفایل", onBack = null) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = "به ریتا خوش آمدید!",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "شماره تلفن شما تأیید شد. برای شروع گفتگو، نام نمایشی خود را وارد کنید. افزودن تصویر پروفایل اختیاری است.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (phoneE164.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    LtrText(
                        text = phoneE164,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            RitaAvatar(
                displayName = trimmedName.ifBlank { "ر" },
                avatarUrl = previewUrl,
                size = 108.dp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("setup_pick_avatar_button")
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (previewUrl == null) "انتخاب تصویر (اختیاری)" else "تغییر تصویر",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (previewUrl != null) {
                    OutlinedButton(
                        onClick = {
                            selectedUri = null
                            removeExistingAvatar = true
                            onClearError()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("setup_remove_avatar_button")
                    ) {
                        Text(
                            text = "حذف",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it.take(50)
                    onClearError()
                },
                label = { Text("نام نمایشی (الزامی)") },
                placeholder = { Text("مثال: احمد محمدی") },
                supportingText = {
                    Text(
                        text = if (displayName.isNotEmpty() && !nameIsValid) {
                            "نام نمایشی باید حداقل ۲ کاراکتر باشد."
                        } else {
                            "این نام به مخاطبین شما در ریتا نمایش داده می‌شود."
                        },
                        color = if (displayName.isNotEmpty() && !nameIsValid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                isError = displayName.isNotEmpty() && !nameIsValid,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_display_name_input")
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text("درباره من (اختیاری)") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_bio_input")
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = errorMessage, isError = true)
            }

            if (avatarUploadFailed && selectedUri != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onSubmit(displayName, bio, selectedUri, false) },
                        enabled = nameIsValid && !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("setup_retry_avatar_button")
                    ) {
                        Text("تلاش مجدد آپلود", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = {
                            selectedUri = null
                            onSubmit(displayName, bio, null, true)
                        },
                        enabled = nameIsValid && !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("setup_skip_avatar_button")
                    ) {
                        Text("ادامه بدون تصویر", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            RitaPrimaryButton(
                text = "تکمیل پروفایل و ورود به ریتا",
                isLoading = isLoading,
                enabled = nameIsValid,
                onClick = { onSubmit(displayName, bio, selectedUri, false) },
                modifier = Modifier.testTag("setup_complete_button")
            )
        }
    }
}

@Composable
fun EditProfileScreen(
    profile: UserProfile?,
    isLoading: Boolean,
    errorMessage: String?,
    avatarUploadFailed: Boolean = false,
    onSave: (displayName: String, bio: String, avatarUri: Uri?, removeAvatar: Boolean, skipPhotoOnFailure: Boolean) -> Unit,
    onClearError: () -> Unit = {},
    onBack: () -> Unit
) {
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var bio by remember(profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingAvatar by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Google Play compliant!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            removeExistingAvatar = false
            onClearError()
        }
    }

    val previewUrl: String? = when {
        selectedUri != null -> selectedUri.toString()
        removeExistingAvatar -> null
        else -> profile?.avatarUrl
    }
    val nameIsValid = displayName.trim().length in 2..50

    Scaffold(
        topBar = { RitaTopBar(title = "ویرایش پروفایل", onBack = onBack) },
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
            RitaAvatar(
                displayName = displayName.ifBlank { "ر" },
                avatarUrl = previewUrl,
                size = 104.dp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("pick_avatar_button")
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (previewUrl == null) "انتخاب تصویر" else "تغییر تصویر",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (previewUrl != null) {
                    OutlinedButton(
                        onClick = {
                            selectedUri = null
                            removeExistingAvatar = true
                            onClearError()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("remove_avatar_button")
                    ) {
                        Text(
                            text = "حذف تصویر",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it.take(50)
                    onClearError()
                },
                label = { Text("نام نمایشی (قابل تغییر در هر زمان)") },
                isError = displayName.isNotEmpty() && !nameIsValid,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_display_name_input")
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text("درباره من (اختیاری)") },
                minLines = 3,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_bio_input")
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                RitaStatusBanner(message = errorMessage, isError = true)
            }

            if (avatarUploadFailed && selectedUri != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onSave(displayName, bio, selectedUri, false, false) },
                        enabled = nameIsValid && !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("retry_avatar_button")
                    ) {
                        Text("تلاش مجدد آپلود", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = {
                            selectedUri = null
                            onSave(displayName, bio, null, removeExistingAvatar, true)
                        },
                        enabled = nameIsValid && !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("skip_avatar_save_button")
                    ) {
                        Text("ذخیره بدون تصویر", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            RitaPrimaryButton(
                text = "ذخیره تغییرات",
                isLoading = isLoading,
                enabled = nameIsValid,
                onClick = { onSave(displayName, bio, selectedUri, removeExistingAvatar, false) },
                modifier = Modifier.testTag("save_profile_button")
            )
        }
    }
}
